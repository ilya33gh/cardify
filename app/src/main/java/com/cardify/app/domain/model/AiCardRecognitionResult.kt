package com.cardify.app.domain.model

/**
 * Result of AI recognition for loyalty and discount cards.
 */
data class AiCardRecognitionResult(
    val title: String? = null,
    val categoryName: String? = null,
    val colorHex: String? = null,
    val cardNumber: String? = null,
    val notes: String? = null,
    val rawJson: String? = null
)