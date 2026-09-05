package com.cardify.app.barcode

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.camera.core.ImageProxy
import com.cardify.app.data.local.entities.BarcodeFormatEnum

data class ScannedBarcodeResult(
    val rawValue: String,
    val format: BarcodeFormatEnum,
    val boundingBox: android.graphics.Rect? = null
)

/**
 * Unified barcode scanner helper that delegates to the active flavor's decoder:
 * - Google distribution: Google ML Kit (blazing fast, high-accuracy machine learning vision)
 * - F-Droid distribution: ZXing (100% FOSS compliant)
 */
object BarcodeScannerHelper : BarcodeDecoder {

    private val delegate: BarcodeDecoder
        get() = BarcodeDecoderProvider.decoder

    override fun processImageProxyAsync(
        imageProxy: ImageProxy,
        onResult: (ScannedBarcodeResult?) -> Unit
    ) {
        delegate.processImageProxyAsync(imageProxy, true, onResult)
    }

    override fun processImageProxyAsync(
        imageProxy: ImageProxy,
        autoClose: Boolean,
        onResult: (ScannedBarcodeResult?) -> Unit
    ) {
        delegate.processImageProxyAsync(imageProxy, autoClose, onResult)
    }

    override suspend fun processImageProxy(imageProxy: ImageProxy): ScannedBarcodeResult? {
        return delegate.processImageProxy(imageProxy)
    }

    override suspend fun processUri(context: Context, uri: Uri): ScannedBarcodeResult? {
        return delegate.processUri(context, uri)
    }

    override suspend fun processBitmap(bitmap: Bitmap): ScannedBarcodeResult? {
        return delegate.processBitmap(bitmap)
    }
}
