package com.cardify.app.barcode

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageProxy
import com.cardify.app.data.local.entities.BarcodeFormatEnum
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

class MlKitBarcodeDecoder : BarcodeDecoder {

    private val scannerOptions = BarcodeScannerOptions.Builder()
        .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
        .build()

    private val scanner = BarcodeScanning.getClient(scannerOptions)

    @OptIn(ExperimentalGetImage::class)
    override fun processImageProxyAsync(
        imageProxy: ImageProxy,
        autoClose: Boolean,
        onResult: (ScannedBarcodeResult?) -> Unit
    ) {
        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            if (autoClose) imageProxy.close()
            onResult(null)
            return
        }

        val image = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
        scanner.process(image)
            .addOnSuccessListener { barcodes ->
                val result = barcodes.firstOrNull()?.let { toScannedResult(it) }
                onResult(result)
            }
            .addOnFailureListener {
                onResult(null)
            }
            .addOnCompleteListener {
                if (autoClose) {
                    imageProxy.close()
                }
            }
    }

    @OptIn(ExperimentalGetImage::class)
    override suspend fun processImageProxy(imageProxy: ImageProxy): ScannedBarcodeResult? = withContext(Dispatchers.Default) {
        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            imageProxy.close()
            return@withContext null
        }

        val image = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
        suspendCancellableCoroutine { continuation ->
            scanner.process(image)
                .addOnSuccessListener { barcodes ->
                    val result = barcodes.firstOrNull()?.let { toScannedResult(it) }
                    continuation.resume(result)
                }
                .addOnFailureListener {
                    continuation.resume(null)
                }
                .addOnCompleteListener {
                    imageProxy.close()
                }
        }
    }

    override suspend fun processUri(context: Context, uri: Uri): ScannedBarcodeResult? = withContext(Dispatchers.IO) {
        try {
            val image = InputImage.fromFilePath(context, uri)
            suspendCancellableCoroutine<ScannedBarcodeResult?> { continuation ->
                scanner.process(image)
                    .addOnSuccessListener { barcodes ->
                        val result = barcodes.firstOrNull()?.let { toScannedResult(it) }
                        continuation.resume(result)
                    }
                    .addOnFailureListener {
                        continuation.resume(null)
                    }
            }
        } catch (_: Exception) {
            null
        }
    }

    override suspend fun processBitmap(bitmap: Bitmap): ScannedBarcodeResult? = withContext(Dispatchers.Default) {
        // 1. Scale down if huge (e.g. 12MP/50MP full camera photo) to prevent ML Kit memory/resolution issues
        val maxDim = maxOf(bitmap.width, bitmap.height)
        val workingBitmap = if (maxDim > 1600) {
            val scale = 1600f / maxDim
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt(),
                (bitmap.height * scale).toInt(),
                true
            )
        } else {
            bitmap
        }

        // 2. Try all 4 cardinal orientations (0, 90, 180, 270 degrees)
        for (rotation in intArrayOf(0, 90, 180, 270)) {
            val result = decodeMlKitImage(workingBitmap, rotation)
            if (result != null) return@withContext result
        }

        // 3. If scaled down and didn't find barcode, try original full-resolution bitmap
        if (workingBitmap !== bitmap) {
            for (rotation in intArrayOf(0, 90)) {
                val result = decodeMlKitImage(bitmap, rotation)
                if (result != null) return@withContext result
            }
        }

        // 4. Try center crop of the card area (typical card viewfinder area)
        try {
            val cropW = (bitmap.width * 0.85f).toInt()
            val cropH = (bitmap.height * 0.70f).toInt()
            val cropX = ((bitmap.width - cropW) / 2).coerceAtLeast(0)
            val cropY = ((bitmap.height - cropH) / 2).coerceAtLeast(0)
            if (cropW > 100 && cropH > 100 && (cropW != bitmap.width || cropH != bitmap.height)) {
                val cropped = Bitmap.createBitmap(bitmap, cropX, cropY, cropW, cropH)
                val result = decodeMlKitImage(cropped, 0)
                if (result != null) return@withContext result
            }
        } catch (_: Throwable) {}

        null
    }

    private suspend fun decodeMlKitImage(bitmap: Bitmap, rotationDegrees: Int): ScannedBarcodeResult? {
        return try {
            val image = InputImage.fromBitmap(bitmap, rotationDegrees)
            suspendCancellableCoroutine { continuation ->
                scanner.process(image)
                    .addOnSuccessListener { barcodes ->
                        val result = barcodes.firstOrNull()?.let { toScannedResult(it) }
                        continuation.resume(result)
                    }
                    .addOnFailureListener {
                        continuation.resume(null)
                    }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun toScannedResult(barcode: Barcode): ScannedBarcodeResult? {
        val rawValue = barcode.rawValue ?: barcode.displayValue ?: return null
        if (rawValue.isBlank()) return null
        val format = mapMlKitFormat(barcode.format)
        return ScannedBarcodeResult(
            rawValue = rawValue,
            format = format,
            boundingBox = barcode.boundingBox
        )
    }

    private fun mapMlKitFormat(format: Int): BarcodeFormatEnum = when (format) {
        Barcode.FORMAT_QR_CODE -> BarcodeFormatEnum.QR_CODE
        Barcode.FORMAT_DATA_MATRIX -> BarcodeFormatEnum.DATA_MATRIX
        Barcode.FORMAT_AZTEC -> BarcodeFormatEnum.AZTEC
        Barcode.FORMAT_PDF417 -> BarcodeFormatEnum.PDF_417
        Barcode.FORMAT_EAN_13 -> BarcodeFormatEnum.EAN_13
        Barcode.FORMAT_EAN_8 -> BarcodeFormatEnum.EAN_8
        Barcode.FORMAT_UPC_A -> BarcodeFormatEnum.UPC_A
        Barcode.FORMAT_UPC_E -> BarcodeFormatEnum.UPC_E
        Barcode.FORMAT_CODE_128 -> BarcodeFormatEnum.CODE_128
        Barcode.FORMAT_CODE_39 -> BarcodeFormatEnum.CODE_39
        Barcode.FORMAT_CODE_93 -> BarcodeFormatEnum.CODE_93
        Barcode.FORMAT_CODABAR -> BarcodeFormatEnum.CODABAR
        Barcode.FORMAT_ITF -> BarcodeFormatEnum.ITF
        else -> BarcodeFormatEnum.CODE_128
    }
}
