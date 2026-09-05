package com.cardify.app.barcode

import android.graphics.Rect
import androidx.camera.core.ImageProxy
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Normalized card bounding box within the rotated camera viewport (0f..1f range).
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
                left = screenLeft.coerceIn(0f, 1f),
                top = top.coerceIn(0f, 1f),
                width = screenW.coerceIn(0.05f, 1f),
                height = height.coerceIn(0.05f, 1f)
            )
        } else {
            // Screen is wider than camera preview: top and bottom sides of camera are cropped
            val renderedHeight = screenWidth / camAspect
            val cropY = (renderedHeight - screenHeight) / 2f
            val screenTop = (top * renderedHeight - cropY) / screenHeight
            val screenH = (height * renderedHeight) / screenHeight
            copy(
                left = left.coerceIn(0f, 1f),
                top = screenTop.coerceIn(0f, 1f),
                width = width.coerceIn(0.05f, 1f),
                height = screenH.coerceIn(0.05f, 1f)
            )
        }
    }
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
 * High-performance real-time card edge and contour detector.
 * Analyzes subsampled camera luminance frames to locate standard ID-1 loyalty cards (aspect ratio ~1.586).
 * Anchors and refines bounds when a barcode is present.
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
        // 1. If barcode is detected, calculate an anchor card box
        var barcodeAnchor: CardBounds? = null
        if (barcodeRect != null && rotW > 0 && rotH > 0) {
            val bcNormLeft = (barcodeRect.left.toFloat() / rotW).coerceIn(0f, 1f)
            val bcNormTop = (barcodeRect.top.toFloat() / rotH).coerceIn(0f, 1f)
            val bcNormRight = (barcodeRect.right.toFloat() / rotW).coerceIn(0f, 1f)
            val bcNormBottom = (barcodeRect.bottom.toFloat() / rotH).coerceIn(0f, 1f)

            val bcWidth = bcNormRight - bcNormLeft
            val bcHeight = bcNormBottom - bcNormTop
            val bcCenterX = (bcNormLeft + bcNormRight) / 2f
            val bcCenterY = (bcNormTop + bcNormBottom) / 2f

            if (bcWidth > 0.05f && bcHeight > 0.02f) {
                // Loyalty card barcode typically spans 40%-75% of card width
                val estimatedCardWidth = (bcWidth * 1.55f).coerceIn(0.60f, 0.92f)
                val estimatedCardHeight = (estimatedCardWidth / CARD_ASPECT_RATIO) * (rotW.toFloat() / rotH.toFloat())
                val cardLeft = (bcCenterX - estimatedCardWidth / 2f).coerceIn(0.04f, 1f - estimatedCardWidth)
                // Barcode is usually centered horizontally, and slightly below middle vertically
                val cardTop = (bcCenterY - estimatedCardHeight * 0.52f).coerceIn(0.10f, 1f - estimatedCardHeight)

                barcodeAnchor = CardBounds(
                    left = cardLeft,
                    top = cardTop,
                    width = estimatedCardWidth,
                    height = estimatedCardHeight,
                    confidence = 0.92f,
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
        val threshold = max(14, avgGrad * 12 / 10)

        // 3. 1D Edge Projections
        val vLineProj = IntArray(gw)
        val yMin = (gh * 0.18f).toInt()
        val yMax = (gh * 0.82f).toInt()
        for (x in 0 until gw) {
            var sum = 0
            for (y in yMin..yMax) {
                if (gradH[y][x] >= threshold) sum += gradH[y][x]
            }
            vLineProj[x] = sum
        }

        val hLineProj = IntArray(gh)
        val xMin = (gw * 0.08f).toInt()
        val xMax = (gw * 0.92f).toInt()
        for (y in 0 until gh) {
            var sum = 0
            for (x in xMin..xMax) {
                if (gradV[y][x] >= threshold) sum += gradV[y][x]
            }
            hLineProj[y] = sum
        }

        // 4. Find candidate edge peaks
        val leftCandidates = findPeaks(vLineProj, (gw * 0.04f).toInt(), (gw * 0.35f).toInt(), 3)
        val rightCandidates = findPeaks(vLineProj, (gw * 0.65f).toInt(), (gw * 0.96f).toInt(), 3)
        val topCandidates = findPeaks(hLineProj, (gh * 0.14f).toInt(), (gh * 0.45f).toInt(), 3)
        val bottomCandidates = findPeaks(hLineProj, (gh * 0.55f).toInt(), (gh * 0.86f).toInt(), 3)

        // 5. Score candidate boxes
        var bestBox: CardBounds? = null
        var bestScore = 0f

        val aspectAdjustment = rotW.toFloat() / rotH.toFloat()

        for (x1 in leftCandidates) {
            for (x2 in rightCandidates) {
                val normW = (x2 - x1).toFloat() / gw
                if (normW < 0.45f || normW > 0.94f) continue

                for (y1 in topCandidates) {
                    for (y2 in bottomCandidates) {
                        val normH = (y2 - y1).toFloat() / gh
                        if (normH < 0.20f || normH > 0.65f) continue

                        // Physical aspect ratio of box
                        val boxAspect = (normW / normH) * aspectAdjustment
                        val aspectDiff = abs(boxAspect - CARD_ASPECT_RATIO)
                        if (aspectDiff > 0.40f) continue

                        // Border strength score
                        val topEdge = averageAlongH(gradV, y1, x1, x2)
                        val bottomEdge = averageAlongH(gradV, y2, x1, x2)
                        val leftEdge = averageAlongV(gradH, x1, y1, y2)
                        val rightEdge = averageAlongV(gradH, x2, y1, y2)
                        val borderAvg = (topEdge + bottomEdge + leftEdge + rightEdge) / 4f

                        var score = borderAvg / max(1f, avgGrad.toFloat())
                        score *= (1f - aspectDiff / 0.5f)

                        // If barcode is inside, give a strong bonus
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
                                score += 2.0f
                            }
                        }

                        if (score > bestScore) {
                            bestScore = score
                            bestBox = CardBounds(
                                left = x1.toFloat() / gw,
                                top = y1.toFloat() / gh,
                                width = normW,
                                height = normH,
                                confidence = (score / 3.5f).coerceIn(0.4f, 1f),
                                hasBarcode = barcodeAnchor != null,
                                barcodeRect = barcodeRect
                            )
                        }
                    }
                }
            }
        }

        // Return edge-detected card if confident, otherwise barcode anchor if available
        return if (bestBox != null && bestScore >= 1.2f) {
            bestBox
        } else {
            barcodeAnchor
        }
    }

    private fun findPeaks(proj: IntArray, start: Int, end: Int, maxCount: Int): List<Int> {
        val s = start.coerceIn(0, proj.size - 1)
        val e = end.coerceIn(0, proj.size - 1)
        if (s >= e) return emptyList()

        val indexed = mutableListOf<Pair<Int, Int>>()
        for (i in s..e) {
            indexed.add(Pair(i, proj[i]))
        }
        indexed.sortByDescending { it.second }
        return indexed.take(maxCount).map { it.first }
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
 * Exponential moving average (EMA) filter to smoothly glide the viewfinder frame
 * without jitter or abrupt jumping.
 */
class CardEdgeSmoother(
    private val smoothingFactor: Float = 0.35f,
    private val decayFrames: Int = 10
) {
    private var smoothed: CardBounds? = null
    private var framesWithoutDetection = 0

    fun update(detected: CardBounds?): CardBounds? {
        if (detected != null) {
            framesWithoutDetection = 0
            val prev = smoothed
            smoothed = if (prev == null) {
                detected
            } else {
                CardBounds(
                    left = prev.left + (detected.left - prev.left) * smoothingFactor,
                    top = prev.top + (detected.top - prev.top) * smoothingFactor,
                    width = prev.width + (detected.width - prev.width) * smoothingFactor,
                    height = prev.height + (detected.height - prev.height) * smoothingFactor,
                    confidence = detected.confidence,
                    hasBarcode = detected.hasBarcode,
                    barcodeRect = detected.barcodeRect
                )
            }
        } else {
            framesWithoutDetection++
            if (framesWithoutDetection > decayFrames) {
                smoothed = null
            }
        }
        return smoothed
    }

    fun reset() {
        smoothed = null
        framesWithoutDetection = 0
    }
}
