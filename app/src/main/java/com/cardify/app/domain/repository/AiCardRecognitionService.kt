package com.cardify.app.domain.repository

import android.graphics.Bitmap
import com.cardify.app.domain.model.AiCardRecognitionResult

interface AiCardRecognitionService {
    suspend fun recognizeCard(
        frontImage: Bitmap,
        backImage: Bitmap? = null,
        existingCategories: List<String> = emptyList()
    ): Result<AiCardRecognitionResult>

    suspend fun recognizeCardFromBytes(
        frontJpegBytes: ByteArray,
        backJpegBytes: ByteArray? = null,
        existingCategories: List<String> = emptyList()
    ): Result<AiCardRecognitionResult>
}