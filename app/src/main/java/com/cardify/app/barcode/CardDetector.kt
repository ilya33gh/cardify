package com.cardify.app.barcode

import android.graphics.Rect
import androidx.camera.core.ImageProxy
import kotlin.math.abs
import kotlin.math.max

/**
 * Normalized card bounding box within the rotated camera viewport (can extend slightly outside 0..1 when card is at border).
 */
data class CardBounds(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val confidence: Float = 1f,
    val hasBarcode: Boolean = false,
    val barcodeRect: Rect? = null
) {
    val right: Float get() = left + width
    val bottom: Float get() = top + height
    val centerX: Float get() = left + width / 2f
    val centerY: Float get() = top + height / 2f

    /**
     * Accurately maps normalized camera coordinates into screen coordinates,
     * accounting for PreviewView's ScaleType.FILL_CENTER aspect-ratio cropping.
     * Preserves positions when partially off-screen for an authentic Augmented Reality experience.
     */
    fun toScreenBounds(
        screenWidth: Float,
        screenHeight: Float,
        camRotatedWidth: Int,
        camRotatedHeight: Int
    ): CardBounds {
        if (screenWidth <= 0f || screenHeight <= 0f || camRotatedWidth <= 0 || camRotatedHeight <= 0) {
            return this
        }
        val camAspect = camRotatedWidth.toFloat() / camRotatedHeight.toFloat()
        val screenAspect = screenWidth / screenHeight

        return if (screenAspect < camAspect) {
            // Screen is narrower/taller than camera preview: horizontal sides of camera are cropped
            val renderedWidth = screenHeight * camAspect
            val cropX = (renderedWidth - screenWidth) / 2f
            val screenLeft = (left * renderedWidth - cropX) / screenWidth
            val screenW = (width * renderedWidth) / screenWidth
            copy(
                left = screenLeft,
                top = top,
                width = screenW,
                height = height
            )
        } else {
            // Screen is wider than camera preview: top and bottom sides of camera are cropped
            val renderedHeight = screenWidth / camAspect
            val cropY = (renderedHeight - screenHeight) / 2f
            val screenTop = (top * renderedHeight - cropY) / screenHeight
            val screenH = (height * renderedHeight) / screenHeight
            copy(
                left = left,
                top = screenTop,
                width = width,
                height = screenH
            )
        }
    }
}

/**
 * Interface for real-time card bounds detection across flavors.
 */
interface CardBoundsDetector {
    fun processFrame(
        imageProxy: ImageProxy,
        barcodeResult: ScannedBarcodeResult?,
        autoClose: Boolean,
        onResult: (CardBounds?) -> Unit
    )
    fun reset()
}

/**
 * Lightweight downsampled luminance data captured from ImageProxy before it gets closed.
 */
class LuminanceSample(
    val grid: Array<IntArray>,
    val width: Int,
    val height: Int,
    val rotW: Int,
    val rotH: Int
)

/**
 * High-performance real-time card edge and contour detector for Augmented Reality overlay.
 * Tracks cards anywhere in frame: close-up, distant/far away, or partially at the screen edges.
 */
class CardDetector {

    companion object {
        const val SAMPLE_WIDTH = 64
        const val SAMPLE_HEIGHT = 96
        const val CARD_ASPECT_RATIO = 1.586f // ISO/IEC 7810 ID-1 standard (85.60 mm × 53.98 mm)
    }

    private val smoother = CardEdgeSmoother()

    /**
     * Fast luminance subsampling (<0.2 ms) executed directly on camera thread while ImageProxy is open.
     */
    fun sampleLuminance(imageProxy: ImageProxy): LuminanceSample? {
        return try {
            val planes = imageProxy.planes
            if (planes.isEmpty()) return null
            val yPlane = planes[0]
            val yBuffer = yPlane.buffer
            val rowStride = yPlane.rowStride
            val pixelStride = yPlane.pixelStride
            val sw = imageProxy.width
            val sh = imageProxy.height
            val rotation = imageProxy.imageInfo.rotationDegrees

            val rotW = if (rotation == 90 || rotation == 270) sh else sw
            val rotH = if (rotation == 90 || rotation == 270) sw else sh

            val grid = Array(SAMPLE_HEIGHT) { IntArray(SAMPLE_WIDTH) }
            val cap = yBuffer.capacity()

            for (gy in 0 until SAMPLE_HEIGHT) {
                val ny = gy.toFloat() / (SAMPLE_HEIGHT - 1)
                for (gx in 0 until SAMPLE_WIDTH) {
                    val nx = gx.toFloat() / (SAMPLE_WIDTH - 1)
                    val (sx, sy) = when (rotation) {
                        90 -> Pair((ny * (sw - 1)).toInt(), ((1f - nx) * (sh - 1)).toInt())
                        270 -> Pair(((1f - ny) * (sw - 1)).toInt(), (nx * (sh - 1)).toInt())
                        180 -> Pair(((1f - nx) * (sw - 1)).toInt(), ((1f - ny) * (sh - 1)).toInt())
                        else -> Pair((nx * (sw - 1)).toInt(), (ny * (sh - 1)).toInt())
                    }
                    val offset = sy * rowStride + sx * pixelStride
                    if (offset in 0 until cap) {
                        grid[gy][gx] = yBuffer.get(offset).toInt() and 0xFF
                    }
                }
            }

            LuminanceSample(grid, SAMPLE_WIDTH, SAMPLE_HEIGHT, rotW, rotH)
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Detects card bounds from pre-sampled luminance, incorporating barcode position if found.
     */
    fun detectFromSample(
        sample: LuminanceSample?,
        barcodeRect: Rect?,
        rotW: Int,
        rotH: Int
    ): CardBounds? {
        val detected = detectInternal(sample, barcodeRect, rotW, rotH)
        return smoother.update(detected)
    }

    fun reset() {
        smoother.reset()
    }

    private fun detectInternal(
        sample: LuminanceSample?,
        barcodeRect: Rect?,
        rotW: Int,
        rotH: Int
    ): CardBounds? {
        val aspectAdjustment = if (rotH > 0) rotW.toFloat() / rotH.toFloat() else 0.5625f

        // 1. If barcode is detected, construct an accurate AR card box around it
        var barcodeAnchor: CardBounds? = null
        if (barcodeRect != null && rotW > 0 && rotH > 0) {
            val bcNormLeft = barcodeRect.left.toFloat() / rotW
            val bcNormTop = barcodeRect.top.toFloat() / rotH
            val bcNormRight = barcodeRect.right.toFloat() / rotW
            val bcNormBottom = barcodeRect.bottom.toFloat() / rotH

            val bcWidth = bcNormRight - bcNormLeft
            val bcHeight = bcNormBottom - bcNormTop
            val bcCenterX = (bcNormLeft + bcNormRight) / 2f
            val bcCenterY = (bcNormTop + bcNormBottom) / 2f

            if (bcWidth > 0.02f && bcHeight > 0.01f) {
                // Allows distant cards (small barcode) up to close-up cards
                val estimatedCardWidth = (bcWidth * 1.68f).coerceIn(0.18f, 0.98f)
                val estimatedCardHeight = (estimatedCardWidth / CARD_ASPECT_RATIO) * aspectAdjustment
                
                // Barcode is usually centered horizontally and slightly below the vertical center (~54%)
                val cardLeft = bcCenterX - estimatedCardWidth / 2f
                val cardTop = bcCenterY - estimatedCardHeight * 0.54f

                barcodeAnchor = CardBounds(
                    left = cardLeft,
                    top = cardTop,
                    width = estimatedCardWidth,
                    height = estimatedCardHeight,
                    confidence = 0.98f,
                    hasBarcode = true,
                    barcodeRect = barcodeRect
                )
            }
        }

        if (sample == null) {
            return barcodeAnchor
        }

        // 2. Compute horizontal and vertical gradients on the 64x96 grid
        val grid = sample.grid
        val gh = sample.height
        val gw = sample.width

        val gradH = Array(gh) { IntArray(gw) } // horizontal difference (detects vertical edges)
        val gradV = Array(gh) { IntArray(gw) } // vertical difference (detects horizontal edges)
        var totalGrad = 0L

        for (y in 1 until gh - 1) {
            for (x in 1 until gw - 1) {
                val dx = abs(grid[y][x + 1] - grid[y][x - 1])
                val dy = abs(grid[y + 1][x] - grid[y - 1][x])
                gradH[y][x] = dx
                gradV[y][x] = dy
                totalGrad += (dx + dy)
            }
        }

        val avgGrad = (totalGrad / (gw * gh)).toInt()
        // If scene is monochrome / low-contrast (plain wall, desk, dark room), no card can exist without barcode
        if (avgGrad < 9 && barcodeAnchor == null) {
            return null
        }
        val threshold = max(18, avgGrad * 12 / 10)

        // 3. 1D Edge Projections across the entire frame
        val vLineProj = IntArray(gw)
        for (x in 0 until gw) {
            var sum = 0
            for (y in 2 until gh - 2) {
                if (gradH[y][x] >= threshold) sum += gradH[y][x]
            }
            vLineProj[x] = sum
        }

        val hLineProj = IntArray(gh)
        for (y in 0 until gh) {
            var sum = 0
            for (x in 2 until gw - 2) {
                if (gradV[y][x] >= threshold) sum += gradV[y][x]
            }
            hLineProj[y] = sum
        }

        // 4. Find edge peaks across the ENTIRE frame (supports cards anywhere: edges, corners, far away)
        val vPeaks = findPeaksAcrossAll(vLineProj, minDistance = (gw * 0.12f).toInt(), threshold = threshold * 4, maxCount = 8)
        val hPeaks = findPeaksAcrossAll(hLineProj, minDistance = (gh * 0.08f).toInt(), threshold = threshold * 4, maxCount = 8)

        // 5. Score candidate boxes anywhere in the image
        var bestBox: CardBounds? = null
        var bestScore = 0f

        for (i in vPeaks.indices) {
            for (j in (i + 1) until vPeaks.size) {
                val x1 = vPeaks[i]
                val x2 = vPeaks[j]
                val normW = (x2 - x1).toFloat() / gw
                // Support realistic card sizes (28% to 92% width)
                if (normW < 0.28f || normW > 0.92f) continue

                val expectedNormH = (normW / CARD_ASPECT_RATIO) * aspectAdjustment

                for (k in hPeaks.indices) {
                    for (m in (k + 1) until hPeaks.size) {
                        val y1 = hPeaks[k]
                        val y2 = hPeaks[m]
                        val normH = (y2 - y1).toFloat() / gh

                        // Must strictly match ID-1 card aspect ratio (+-18% without barcode, +-30% with barcode)
                        val maxTolerance = if (barcodeAnchor != null) 0.30f else 0.18f
                        val heightDiff = abs(normH - expectedNormH) / expectedNormH
                        if (heightDiff > maxTolerance) continue

                        val topEdge = averageAlongH(gradV, y1, x1, x2)
                        val bottomEdge = averageAlongH(gradV, y2, x1, x2)
                        val leftEdge = averageAlongV(gradH, x1, y1, y2)
                        val rightEdge = averageAlongV(gradH, x2, y1, y2)

                        // All 4 edges must have real continuous contrast (at least 18 gradient levels)
                        val minEdge = minOf(topEdge, bottomEdge, leftEdge, rightEdge)
                        if (barcodeAnchor == null && (minEdge < 18f || minEdge < avgGrad * 0.85f)) continue

                        val borderAvg = (topEdge + bottomEdge + leftEdge + rightEdge) / 4f

                        var score = borderAvg / max(1f, avgGrad.toFloat())
                        score *= (1f - heightDiff)

                        // If candidate contains the detected barcode, huge bonus
                        if (barcodeAnchor != null) {
                            val normLeft = x1.toFloat() / gw
                            val normTop = y1.toFloat() / gh
                            val normRight = x2.toFloat() / gw
                            val normBottom = y2.toFloat() / gh

                            val containsBarcode = normLeft <= barcodeAnchor.centerX &&
                                    normRight >= barcodeAnchor.centerX &&
                                    normTop <= barcodeAnchor.centerY &&
                                    normBottom >= barcodeAnchor.centerY

                            if (containsBarcode) {
                                score += 3.0f
                            }
                        }

                        if (score > bestScore) {
                            bestScore = score
                            bestBox = CardBounds(
                                left = x1.toFloat() / gw,
                                top = y1.toFloat() / gh,
                                width = normW,
                                height = normH,
                                confidence = (score / 3.0f).coerceIn(0.4f, 1f),
                                hasBarcode = barcodeAnchor != null,
                                barcodeRect = barcodeRect
                            )
                        }
                    }
                }
            }
        }

        // Return edge-detected card if confident, otherwise barcode anchor if available
        val requiredScore = if (barcodeAnchor != null) 1.5f else 3.5f
        return if (bestBox != null && bestScore >= requiredScore) {
            bestBox
        } else {
            barcodeAnchor
        }
    }

    private fun findPeaksAcrossAll(
        proj: IntArray,
        minDistance: Int,
        threshold: Int,
        maxCount: Int
    ): List<Int> {
        val peaks = mutableListOf<Pair<Int, Int>>()
        for (i in 1 until proj.size - 1) {
            val v = proj[i]
            if (v >= threshold && v >= proj[i - 1] && v >= proj[i + 1]) {
                peaks.add(Pair(i, v))
            }
        }
        peaks.sortByDescending { it.second }

        val selected = mutableListOf<Int>()
        for (p in peaks) {
            if (selected.none { abs(it - p.first) < minDistance }) {
                selected.add(p.first)
                if (selected.size >= maxCount) break
            }
        }
        selected.sort()
        return selected
    }

    private fun averageAlongH(grad: Array<IntArray>, y: Int, x1: Int, x2: Int): Float {
        if (y !in grad.indices) return 0f
        var sum = 0
        var count = 0
        for (x in x1..x2) {
            if (x in grad[y].indices) {
                sum += grad[y][x]
                count++
            }
        }
        return if (count > 0) sum.toFloat() / count else 0f
    }

    private fun averageAlongV(grad: Array<IntArray>, x: Int, y1: Int, y2: Int): Float {
        var sum = 0
        var count = 0
        for (y in y1..y2) {
            if (y in grad.indices && x in grad[y].indices) {
                sum += grad[y][x]
                count++
            }
        }
        return if (count > 0) sum.toFloat() / count else 0f
    }
}

/**
 * Adaptive smoothing filter for Augmented Reality:
 * Reacts instantly during motion to eliminate lag,
 * stabilizes smoothly when stationary to eliminate jitter,
 * and requires multi-frame confirmation before locking on unverified candidates.
 */
class CardEdgeSmoother(
    private val confirmationFrames: Int = 2,
    private val decayFrames: Int = 6
) {
    private var smoothed: CardBounds? = null
    private var consecutiveDetections = 0
    private var framesWithoutDetection = 0

    fun update(detected: CardBounds?): CardBounds? {
        if (detected != null) {
            framesWithoutDetection = 0

            // If ground-truth barcode is detected, immediately accept without confirmation delay
            if (detected.hasBarcode) {
                consecutiveDetections = confirmationFrames
                smoothed = blend(smoothed, detected)
                return smoothed
            }

            // Without barcode: require 2 consecutive frames to confirm physical card presence.
            // Completely eliminates 1-frame camera noise spikes on monochrome/plain backgrounds.
            consecutiveDetections++
            if (consecutiveDetections < confirmationFrames && smoothed == null) {
                return null
            }

            smoothed = blend(smoothed, detected)
            return smoothed
        } else {
            consecutiveDetections = 0
            framesWithoutDetection++
            if (framesWithoutDetection >= decayFrames) {
                smoothed = null
            }
            return smoothed
        }
    }

    private fun blend(prev: CardBounds?, detected: CardBounds): CardBounds {
        if (prev == null) return detected
        val dx = abs(detected.centerX - prev.centerX)
        val dy = abs(detected.centerY - prev.centerY)
        val dw = abs(detected.width - prev.width)
        val delta = maxOf(dx, dy, dw)

        val factor = when {
            delta > 0.08f -> 0.88f // Instant reaction during fast movement
            delta > 0.02f -> 0.65f // Smooth follow
            else -> 0.35f          // Stable hold when stationary
        }

        return CardBounds(
            left = prev.left + (detected.left - prev.left) * factor,
            top = prev.top + (detected.top - prev.top) * factor,
            width = prev.width + (detected.width - prev.width) * factor,
            height = prev.height + (detected.height - prev.height) * factor,
            confidence = detected.confidence,
            hasBarcode = detected.hasBarcode,
            barcodeRect = detected.barcodeRect
        )
    }

    fun reset() {
        smoothed = null
        consecutiveDetections = 0
        framesWithoutDetection = 0
    }
}
