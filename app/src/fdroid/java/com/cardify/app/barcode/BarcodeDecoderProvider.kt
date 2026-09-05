package com.cardify.app.barcode

object BarcodeDecoderProvider {
    val decoder: BarcodeDecoder = ZxingBarcodeDecoder()
}
