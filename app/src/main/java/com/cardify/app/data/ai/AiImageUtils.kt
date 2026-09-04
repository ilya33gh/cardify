package com.cardify.app.data.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.util.Base64
import java.io.ByteArrayOutputStream
import kotlin.math.max

object AiImageUtils {
    private const val MAX_IMAGE_DIMENSION = 1024
    private const val JPEG_QUALITY = 82

    /**
     * Resizes bitmap to fit within MAX_IMAGE_DIMENSION while maintaining aspect ratio,
     * and compresses it to a JPEG ByteArray.
     */
    fun compressBitmapToJpeg(bitmap: Bitmap): ByteArray {
        val width = bitmap.width
        val height = bitmap.height
        val maxDimension = max(width, height)

        val scaledBitmap = if (maxDimension > MAX_IMAGE_DIMENSION) {
            val scale = MAX_IMAGE_DIMENSION.toFloat() / maxDimension
            val matrix = Matrix().apply { postScale(scale, scale) }
            Bitmap.createBitmap(bitmap, 0, 0, width, height, matrix, true)
        } else {
            bitmap
        }

        val outputStream = ByteArrayOutputStream()
        scaledBitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, outputStream)
        return outputStream.toByteArray()
    }

    /**
     * Optimizes already encoded JPEG byte array, scaling it down if exceeds MAX_IMAGE_DIMENSION.
     */
    fun optimizeJpegBytes(jpegBytes: ByteArray): ByteArray {
        val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size, boundsOptions)

        val maxDim = max(boundsOptions.outWidth, boundsOptions.outHeight)
        if (maxDim <= MAX_IMAGE_DIMENSION && jpegBytes.size < 500 * 1024) {
            return jpegBytes
        }

        var sampleSize = 1
        while (maxDim / sampleSize > MAX_IMAGE_DIMENSION * 2) {
            sampleSize *= 2
        }

        val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val bitmap = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size, decodeOptions) ?: return jpegBytes
        return compressBitmapToJpeg(bitmap)
    }

    /**
     * Encodes byte array to Base64 string for JSON payload without newlines.
     */
    fun toBase64(bytes: ByteArray): String {
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }
}