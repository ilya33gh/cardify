package com.cardify.app.barcode

import androidx.camera.core.ImageProxy

/**
 * Pure-Kotlin computer vision card detector for F-Droid distribution.
 * 100% FOSS compliant, 0 MB footprint.
 */
class CvCardDetector : CardBoundsDetector {

    private val cardDetector = CardDetector()
    private val smoother = CardEdgeSmoother(decayFrames = 8)

    override fun processFrame(
        imageProxy: ImageProxy,
        barcodeResult: ScannedBarcodeResult?,
        autoClose: Boolean,
        onResult: (CardBounds?) -> Unit
    ) {
        try {
            val rotation = imageProxy.imageInfo.rotationDegrees
            val rotW = if (rotation == 90 || rotation == 270) imageProxy.height else imageProxy.width
            val rotH = if (rotation == 90 || rotation == 270) imageProxy.width else imageProxy.height

            val lumSample = cardDetector.sampleLuminance(imageProxy)
            val detected = cardDetector.detectFromSample(lumSample, barcodeResult?.boundingBox, rotW, rotH)
            val smoothed = smoother.update(detected)
            onResult(smoothed)
        } catch (_: Throwable) {
            val smoothed = smoother.update(null)
            onResult(smoothed)
        } finally {
            if (autoClose) {
                try { imageProxy.close() } catch (_: Throwable) {}
            }
        }
    }

    override fun reset() {
        smoother.reset()
        cardDetector.reset()
    }
}
