package com.cardify.app.barcode

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.camera.core.ImageProxy

interface BarcodeDecoder {
    fun processImageProxyAsync(
        imageProxy: ImageProxy,
        onResult: (ScannedBarcodeResult?) -> Unit
    ) {
        processImageProxyAsync(imageProxy, true, onResult)
    }

    fun processImageProxyAsync(
        imageProxy: ImageProxy,
        autoClose: Boolean,
        onResult: (ScannedBarcodeResult?) -> Unit
    )

    suspend fun processImageProxy(imageProxy: ImageProxy): ScannedBarcodeResult?

    suspend fun processUri(context: Context, uri: Uri): ScannedBarcodeResult?

    suspend fun processBitmap(bitmap: Bitmap): ScannedBarcodeResult?
}
