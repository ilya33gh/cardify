package com.cardify.app.barcode

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.camera.core.ImageProxy
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.EnumMap

class ZxingBarcodeDecoder : BarcodeDecoder {

    private val qrAnd2DFormats = listOf(
        BarcodeFormat.QR_CODE,
        BarcodeFormat.DATA_MATRIX,
        BarcodeFormat.AZTEC,
        BarcodeFormat.PDF_417
    )

    private val oneDFormats = listOf(
        BarcodeFormat.EAN_13,
        BarcodeFormat.EAN_8,
        BarcodeFormat.UPC_A,
        BarcodeFormat.UPC_E,
        BarcodeFormat.CODE_128,
        BarcodeFormat.CODE_39,
        BarcodeFormat.CODE_93,
        BarcodeFormat.CODABAR,
        BarcodeFormat.ITF
    )

    private val supportedFormats = qrAnd2DFormats + oneDFormats

    private fun createReader(formats: List<BarcodeFormat> = supportedFormats): MultiFormatReader {
        val hints = EnumMap<DecodeHintType, Any>(DecodeHintType::class.java).apply {
            put(DecodeHintType.TRY_HARDER, true)
            put(DecodeHintType.POSSIBLE_FORMATS, formats)
            put(DecodeHintType.CHARACTER_SET, "UTF-8")
        }
        return MultiFormatReader().apply { setHints(hints) }
    }

    override fun processImageProxyAsync(
        imageProxy: ImageProxy,
        autoClose: Boolean,
        onResult: (ScannedBarcodeResult?) -> Unit
    ) {
        try {
            val result = decodeImageProxy(imageProxy)
            onResult(result)
        } catch (_: Exception) {
            onResult(null)
        } finally {
            if (autoClose) {
                imageProxy.close()
            }
        }
    }

    override suspend fun processImageProxy(imageProxy: ImageProxy): ScannedBarcodeResult? = withContext(Dispatchers.Default) {
        try {
            decodeImageProxy(imageProxy)
        } catch (_: Exception) {
            null
        } finally {
            imageProxy.close()
        }
    }

    private fun decodeImageProxy(imageProxy: ImageProxy): ScannedBarcodeResult? {
        val rotation = imageProxy.imageInfo.rotationDegrees
        val bitmap = imageProxy.toBitmap()
        val rotatedBitmap = if (rotation != 0) {
            val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, false)
        } else {
            bitmap
        }
        return decodeBitmapInternal(rotatedBitmap)
    }

    override suspend fun processUri(context: Context, uri: Uri): ScannedBarcodeResult? = withContext(Dispatchers.IO) {
        try {
            val inputStream = context.contentResolver.openInputStream(uri) ?: return@withContext null
            val bitmap = BitmapFactory.decodeStream(inputStream)
            inputStream.close()
            if (bitmap != null) {
                processBitmap(bitmap)
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    override suspend fun processBitmap(bitmap: Bitmap): ScannedBarcodeResult? = withContext(Dispatchers.Default) {
        val maxDim = maxOf(bitmap.width, bitmap.height)
        val workingBitmap = if (maxDim > 1800) {
            val scale = 1800f / maxDim
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt(),
                (bitmap.height * scale).toInt(),
                true
            )
        } else {
            bitmap
        }

        // 1. Try default orientation
        var result = decodeBitmapInternal(workingBitmap)
        if (result != null) return@withContext result

        // 2. Try rotated 90 degrees
        try {
            val matrix90 = Matrix().apply { postRotate(90f) }
            val rotated90 = Bitmap.createBitmap(workingBitmap, 0, 0, workingBitmap.width, workingBitmap.height, matrix90, false)
            result = decodeBitmapInternal(rotated90)
            if (result != null) return@withContext result
        } catch (_: Throwable) {}

        // 3. Try rotated 270 degrees
        try {
            val matrix270 = Matrix().apply { postRotate(270f) }
            val rotated270 = Bitmap.createBitmap(workingBitmap, 0, 0, workingBitmap.width, workingBitmap.height, matrix270, false)
            result = decodeBitmapInternal(rotated270)
            if (result != null) return@withContext result
        } catch (_: Throwable) {}

        // 4. Try original bitmap if scaled
        if (workingBitmap !== bitmap) {
            result = decodeBitmapInternal(bitmap)
            if (result != null) return@withContext result
        }

        null
    }

    private fun decodeBitmapInternal(bitmap: Bitmap): ScannedBarcodeResult? {
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        val source = RGBLuminanceSource(width, height, pixels)

        // Prioritize 2D formats
        val result2D = tryDecodeWithFormats(source, qrAnd2DFormats)
        if (result2D != null) return result2D

        // Then try 1D formats
        return tryDecodeWithFormats(source, oneDFormats)
    }

    private fun tryDecodeWithFormats(
        source: RGBLuminanceSource,
        formats: List<BarcodeFormat>
    ): ScannedBarcodeResult? {
        val reader = createReader(formats)

        // 1. HybridBinarizer
        try {
            val binaryBitmap = BinaryBitmap(HybridBinarizer(source))
            val zxingResult = reader.decodeWithState(binaryBitmap)
            return toScannedBarcodeResult(zxingResult)
        } catch (_: Exception) {
            reader.reset()
        }

        // 2. GlobalHistogramBinarizer
        try {
            val binaryBitmap = BinaryBitmap(GlobalHistogramBinarizer(source))
            val zxingResult = reader.decodeWithState(binaryBitmap)
            return toScannedBarcodeResult(zxingResult)
        } catch (_: Exception) {
            reader.reset()
        }

        // 3. Inverted
        try {
            val binaryBitmap = BinaryBitmap(HybridBinarizer(source.invert()))
            val zxingResult = reader.decodeWithState(binaryBitmap)
            return toScannedBarcodeResult(zxingResult)
        } catch (_: Exception) {
            reader.reset()
        }

        return null
    }

    private fun toScannedBarcodeResult(zxingResult: com.google.zxing.Result): ScannedBarcodeResult {
        val format = BarcodeGenerator.mapFromZXingFormat(zxingResult.barcodeFormat)
        val points = zxingResult.resultPoints
        val rect = if (!points.isNullOrEmpty()) {
            val minX = points.minOf { it.x }.toInt()
            val maxX = points.maxOf { it.x }.toInt()
            val minY = points.minOf { it.y }.toInt()
            val maxY = points.maxOf { it.y }.toInt()
            val w = maxOf(2, maxX - minX)
            val h = maxOf(2, maxY - minY)
            val padY = if (h < w / 4) w / 4 else 4
            android.graphics.Rect(minX - 4, minY - padY, maxX + 4, maxY + padY)
        } else null
        return ScannedBarcodeResult(zxingResult.text, format, rect)
    }
}
