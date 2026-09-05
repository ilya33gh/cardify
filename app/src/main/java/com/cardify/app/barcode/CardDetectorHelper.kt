package com.cardify.app.barcode

/**
 * Unified helper providing flavor-specific real-time card boundary detector:
 * - Google distribution: Google ML Kit Object Detection & Tracking (on-device neural network)
 * - F-Droid distribution: Pure-Kotlin smart computer vision with continuity check (100% FOSS compliant)
 */
object CardDetectorHelper {
    fun createDetector(): CardBoundsDetector = CardDetectorProvider.createDetector()
}
