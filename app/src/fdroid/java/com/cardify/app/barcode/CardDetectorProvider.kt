package com.cardify.app.barcode

object CardDetectorProvider {
    fun createDetector(): CardBoundsDetector = CvCardDetector()
}
