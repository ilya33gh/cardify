package com.cardify.app.ui.screens.aicapture

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.cardify.app.barcode.BarcodeScannerHelper
import com.cardify.app.barcode.ScannedBarcodeResult
import com.cardify.app.data.ai.GeminiCardRecognitionClient
import com.cardify.app.data.repository.CategoryRepository
import com.cardify.app.domain.model.AiCardRecognitionResult
import com.cardify.app.domain.repository.AiCardRecognitionService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

enum class AiCaptureStep {
    FRONT,
    BACK,
    ANALYZING
}

data class AiCardCaptureUiState(
    val step: AiCaptureStep = AiCaptureStep.FRONT,
    val frontBitmap: Bitmap? = null,
    val backBitmap: Bitmap? = null,
    val scannedBarcode: ScannedBarcodeResult? = null,
    val isTorchOn: Boolean = false,
    val isAnalyzing: Boolean = false,
    val errorMessage: String? = null
)

sealed interface AiCaptureNavigationEvent {
    data class OnRecognitionSuccess(
        val result: AiCardRecognitionResult,
        val barcodeValue: String?,
        val barcodeFormat: String?
    ) : AiCaptureNavigationEvent
    data class OnContinueManual(
        val barcodeValue: String?,
        val barcodeFormat: String?
    ) : AiCaptureNavigationEvent
    data object OnNavigateBack : AiCaptureNavigationEvent
    data class ShowToast(val message: String) : AiCaptureNavigationEvent
}

class AiCardCaptureViewModel(
    private val categoryRepository: CategoryRepository,
    private val recognitionService: AiCardRecognitionService = GeminiCardRecognitionClient()
) : ViewModel() {

    private val _uiState = MutableStateFlow(AiCardCaptureUiState())
    val uiState: StateFlow<AiCardCaptureUiState> = _uiState.asStateFlow()

    private val _navigationEvents = MutableSharedFlow<AiCaptureNavigationEvent>()
    val navigationEvents: SharedFlow<AiCaptureNavigationEvent> = _navigationEvents.asSharedFlow()

    private var analysisJob: Job? = null

    fun toggleTorch() {
        _uiState.value = _uiState.value.copy(isTorchOn = !_uiState.value.isTorchOn)
    }

    fun onFrontCaptured(bitmap: Bitmap) {
        _uiState.value = _uiState.value.copy(
            frontBitmap = bitmap,
            step = AiCaptureStep.BACK,
            errorMessage = null
        )
    }

    fun onBackCaptured(bitmap: Bitmap) {
        _uiState.value = _uiState.value.copy(
            backBitmap = bitmap,
            step = AiCaptureStep.ANALYZING,
            errorMessage = null
        )
        startAnalysis()
    }

    fun onBarcodeDetected(result: ScannedBarcodeResult) {
        if (_uiState.value.scannedBarcode?.rawValue != result.rawValue) {
            _uiState.value = _uiState.value.copy(scannedBarcode = result)
        }
    }

    fun skipBackSide() {
        _uiState.value = _uiState.value.copy(
            backBitmap = null,
            step = AiCaptureStep.ANALYZING,
            errorMessage = null
        )
        startAnalysis()
    }

    fun processGalleryImage(context: Context, uri: Uri) {
        viewModelScope.launch {
            try {
                val inputStream = context.contentResolver.openInputStream(uri) ?: return@launch
                val bitmap = BitmapFactory.decodeStream(inputStream)
                inputStream.close()

                if (bitmap != null) {
                    when (_uiState.value.step) {
                        AiCaptureStep.FRONT -> onFrontCaptured(bitmap)
                        AiCaptureStep.BACK -> onBackCaptured(bitmap)
                        AiCaptureStep.ANALYZING -> Unit
                    }
                }
            } catch (e: Exception) {
                val isRu = java.util.Locale.getDefault().language == "ru"
                _navigationEvents.emit(AiCaptureNavigationEvent.ShowToast(if (isRu) "Не удалось загрузить фото" else "Failed to load photo"))
            }
        }
    }

    fun resetToFront() {
        analysisJob?.cancel()
        _uiState.value = _uiState.value.copy(
            step = AiCaptureStep.FRONT,
            frontBitmap = null,
            backBitmap = null,
            scannedBarcode = null,
            isAnalyzing = false,
            errorMessage = null
        )
    }

    fun cancelAnalysis() {
        analysisJob?.cancel()
        _uiState.value = _uiState.value.copy(
            step = AiCaptureStep.FRONT,
            frontBitmap = null,
            backBitmap = null,
            scannedBarcode = null,
            isAnalyzing = false,
            errorMessage = null
        )
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(
            isAnalyzing = false,
            step = AiCaptureStep.FRONT,
            errorMessage = null
        )
    }

    fun retryAnalysis() {
        _uiState.value = _uiState.value.copy(
            step = AiCaptureStep.ANALYZING,
            isAnalyzing = false,
            errorMessage = null
        )
        startAnalysis()
    }

    fun continueManually() {
        val barcode = _uiState.value.scannedBarcode
        viewModelScope.launch {
            _navigationEvents.emit(
                AiCaptureNavigationEvent.OnContinueManual(
                    barcodeValue = barcode?.rawValue,
                    barcodeFormat = barcode?.format?.name
                )
            )
        }
    }

    private fun startAnalysis() {
        val front = _uiState.value.frontBitmap
        val isRu = java.util.Locale.getDefault().language == "ru"
        if (front == null) {
            _uiState.value = _uiState.value.copy(
                step = AiCaptureStep.FRONT,
                errorMessage = if (isRu) "Лицевая сторона не сфотографирована" else "Front side photo is missing"
            )
            return
        }

        _uiState.value = _uiState.value.copy(
            isAnalyzing = true,
            isTorchOn = false,
            errorMessage = null
        )

        analysisJob?.cancel()
        analysisJob = viewModelScope.launch {
            try {
                val back = _uiState.value.backBitmap

                // 1. Scan for QR-code / Barcode (prioritize live-detected barcode from CameraX stream)
                val barcodeDeferred = async(Dispatchers.Default) {
                    val liveBarcode = _uiState.value.scannedBarcode
                    if (liveBarcode != null) {
                        return@async liveBarcode
                    }

                    var scanned: ScannedBarcodeResult? = null
                    // Check back photo first (standard for loyalty cards)
                    if (back != null) {
                        scanned = BarcodeScannerHelper.processBitmap(back)
                    }
                    // If not found on back side, check front photo as well
                    if (scanned == null) {
                        scanned = BarcodeScannerHelper.processBitmap(front)
                    }
                    scanned
                }

                // 2. Concurrently fetch categories and invoke AI recognition service
                val aiDeferred = async(Dispatchers.IO) {
                    val categories = categoryRepository.getAllCategories().first().map { it.name }
                    recognitionService.recognizeCard(
                        frontImage = front,
                        backImage = back,
                        existingCategories = categories
                    )
                }

                val scannedBarcode = barcodeDeferred.await()
                val aiResult = aiDeferred.await()

                aiResult.fold(
                    onSuccess = { recognizedData ->
                        _uiState.value = _uiState.value.copy(
                            isAnalyzing = false,
                            scannedBarcode = scannedBarcode
                        )
                        _navigationEvents.emit(
                            AiCaptureNavigationEvent.OnRecognitionSuccess(
                                result = recognizedData,
                                barcodeValue = scannedBarcode?.rawValue,
                                barcodeFormat = scannedBarcode?.format?.name
                            )
                        )
                    },
                    onFailure = { error ->
                        _uiState.value = _uiState.value.copy(
                            isAnalyzing = false,
                            scannedBarcode = scannedBarcode,
                            errorMessage = error.message ?: (if (isRu) "Ошибка распознавания карты" else "Card recognition error")
                        )
                    }
                )
            } catch (_: kotlinx.coroutines.CancellationException) {
                // Ignore cancellation
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isAnalyzing = false,
                    errorMessage = e.message ?: (if (isRu) "Непредвиденная ошибка" else "Unexpected error")
                )
            }
        }
    }

    class Factory(
        private val categoryRepository: CategoryRepository,
        private val recognitionService: AiCardRecognitionService = GeminiCardRecognitionClient()
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AiCardCaptureViewModel(categoryRepository, recognitionService) as T
        }
    }
}