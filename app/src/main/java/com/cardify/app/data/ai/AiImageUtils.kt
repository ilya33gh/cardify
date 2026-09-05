package com.cardify.app.data.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.util.Base64
import java.io.ByteArrayOutputStream
import kotlin.math.max

object AiImageUtils {
    private const val MAX_IMAGE_DIMENSION = 1024
    private const val TOKEN_SAVER_MAX_IMAGE_DIMENSION = 512
    private const val JPEG_QUALITY = 82
    private const val TOKEN_SAVER_JPEG_QUALITY = 74

    /**
     * Resizes bitmap to fit within MAX_IMAGE_DIMENSION (or TOKEN_SAVER_MAX_IMAGE_DIMENSION in token saver mode)
     * while maintaining aspect ratio, and compresses it to a JPEG ByteArray.
     * In Gemini Vision, images <= 512px consume only 1 tile (258 tokens) instead of multiple tiles (1000+ tokens).
     */
    fun compressBitmapToJpeg(
        bitmap: Bitmap,
        isTokenSaver: Boolean = false
    ): ByteArray {
        val maxDimensionLimit = if (isTokenSaver) TOKEN_SAVER_MAX_IMAGE_DIMENSION else MAX_IMAGE_DIMENSION
        val quality = if (isTokenSaver) TOKEN_SAVER_JPEG_QUALITY else JPEG_QUALITY
        val width = bitmap.width
        val height = bitmap.height
        val maxDimension = max(width, height)

        val scaledBitmap = if (maxDimension > maxDimensionLimit) {
            val scale = maxDimensionLimit.toFloat() / maxDimension
            val matrix = Matrix().apply { postScale(scale, scale) }
            Bitmap.createBitmap(bitmap, 0, 0, width, height, matrix, true)
        } else {
            bitmap
        }

        val outputStream = ByteArrayOutputStream()
        scaledBitmap.compress(Bitmap.CompressFormat.JPEG, quality, outputStream)
        return outputStream.toByteArray()
    }

    /**
     * Optimizes already encoded JPEG byte array, scaling it down if exceeds MAX_IMAGE_DIMENSION
     * (or TOKEN_SAVER_MAX_IMAGE_DIMENSION).
     */
    fun optimizeJpegBytes(
        jpegBytes: ByteArray,
        isTokenSaver: Boolean = false
    ): ByteArray {
        val maxDimensionLimit = if (isTokenSaver) TOKEN_SAVER_MAX_IMAGE_DIMENSION else MAX_IMAGE_DIMENSION
        val maxByteThreshold = if (isTokenSaver) 180 * 1024 else 500 * 1024

        val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size, boundsOptions)

        val maxDim = max(boundsOptions.outWidth, boundsOptions.outHeight)
        if (maxDim <= maxDimensionLimit && jpegBytes.size < maxByteThreshold) {
            return jpegBytes
        }

        var sampleSize = 1
        while (maxDim / sampleSize > maxDimensionLimit * 2) {
            sampleSize *= 2
        }

        val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val bitmap = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size, decodeOptions) ?: return jpegBytes
        return compressBitmapToJpeg(bitmap, isTokenSaver)
    }

    /**
     * Encodes byte array to Base64 string for JSON payload without newlines.
     */
    fun toBase64(bytes: ByteArray): String {
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }
}