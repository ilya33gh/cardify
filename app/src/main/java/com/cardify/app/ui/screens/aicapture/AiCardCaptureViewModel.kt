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
        // Automatically check for barcode on this captured back bitmap if not found yet
        if (_uiState.value.scannedBarcode == null) {
            viewModelScope.launch {
                val barcode = BarcodeScannerHelper.processBitmap(bitmap)
                if (barcode != null) {
                    _uiState.value = _uiState.value.copy(scannedBarcode = barcode)
                }
                startAnalysis()
            }
        } else {
            startAnalysis()
        }
    }

    fun onBarcodeDetected(result: ScannedBarcodeResult) {
        if (_uiState.value.scannedBarcode == null && _uiState.value.step == AiCaptureStep.BACK) {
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
                _navigationEvents.emit(AiCaptureNavigationEvent.ShowToast("Не удалось загрузить фото"))
            }
        }
    }

    fun resetToFront() {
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
        _uiState.value = _uiState.value.copy(errorMessage = null)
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
        if (front == null) {
            _uiState.value = _uiState.value.copy(
                step = AiCaptureStep.FRONT,
                errorMessage = "Лицевая сторона не сфотографирована"
            )
            return
        }

        _uiState.value = _uiState.value.copy(isAnalyzing = true, errorMessage = null)

        viewModelScope.launch {
            try {
                val categories = categoryRepository.getAllCategories().first().map { it.name }
                val back = _uiState.value.backBitmap

                val result = recognitionService.recognizeCard(
                    frontImage = front,
                    backImage = back,
                    existingCategories = categories
                )

                result.fold(
                    onSuccess = { recognizedData ->
                        val barcode = _uiState.value.scannedBarcode
                        _uiState.value = _uiState.value.copy(isAnalyzing = false)
                        _navigationEvents.emit(
                            AiCaptureNavigationEvent.OnRecognitionSuccess(
                                result = recognizedData,
                                barcodeValue = barcode?.rawValue,
                                barcodeFormat = barcode?.format?.name
                            )
                        )
                    },
                    onFailure = { error ->
                        _uiState.value = _uiState.value.copy(
                            isAnalyzing = false,
                            errorMessage = error.message ?: "Ошибка распознавания карты"
                        )
                    }
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isAnalyzing = false,
                    errorMessage = e.message ?: "Непредвиденная ошибка"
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