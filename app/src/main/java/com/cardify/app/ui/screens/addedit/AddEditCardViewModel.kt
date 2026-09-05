package com.cardify.app.ui.screens.addedit

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.cardify.app.data.local.entities.BarcodeFormatEnum
import com.cardify.app.data.repository.CardRepository
import com.cardify.app.data.repository.CategoryRepository
import com.cardify.app.domain.model.CardCategory
import com.cardify.app.domain.model.CardColorPalette
import com.cardify.app.domain.model.LoyaltyCard
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class AddEditCardUiState(
    val cardId: Long = 0L,
    val title: String = "",
    val barcodeValue: String = "",
    val barcodeFormat: BarcodeFormatEnum = BarcodeFormatEnum.CODE_128,
    val selectedCategoryId: Long? = null,
    val selectedColorHex: String = "blue",
    val notes: String = "",
    val expiryDate: String = "",
    val supportPhone: String = "",
    val linkedPhone: String = "",
    val website: String = "",
    val isFavorite: Boolean = false,
    val useCount: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val categories: List<CardCategory> = emptyList(),
    val isSaved: Boolean = false,
    val errorMessage: String? = null,
    val errorMessageResId: Int? = null,
    val errorTimestamp: Long = 0L,
    val isLoading: Boolean = false
)

class AddEditCardViewModel(
    private val cardRepository: CardRepository,
    private val categoryRepository: CategoryRepository,
    private val initialCardId: Long?,
    initialBarcodeValue: String?,
    initialFormatName: String?,
    initialTitle: String? = null,
    initialColorHex: String? = null,
    initialNotes: String? = null,
    initialCategoryName: String? = null,
    initialSupportPhone: String? = null,
    initialLinkedPhone: String? = null,
    initialWebsite: String? = null,
    initialExpiryDate: String? = null
) : ViewModel() {

    private val _formState = MutableStateFlow(
        AddEditCardUiState(
            title = initialTitle ?: "",
            barcodeValue = initialBarcodeValue ?: "",
            barcodeFormat = BarcodeFormatEnum.fromString(initialFormatName),
            selectedColorHex = CardColorPalette.findOption(initialColorHex ?: "")?.id ?: "blue",
            notes = initialNotes ?: "",
            supportPhone = initialSupportPhone ?: "",
            linkedPhone = initialLinkedPhone ?: "",
            website = initialWebsite ?: "",
            expiryDate = initialExpiryDate ?: ""
        )
    )

    val uiState: StateFlow<AddEditCardUiState> = combine(
        _formState,
        categoryRepository.getAllCategories()
    ) { form, categories ->
        form.copy(categories = categories)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = _formState.value
    )

    init {
        if (!initialCategoryName.isNullOrBlank() && (initialCardId == null || initialCardId <= 0)) {
            viewModelScope.launch {
                categoryRepository.getAllCategories().firstOrNull()?.let { list ->
                    val matched = list.find { it.name.equals(initialCategoryName.trim(), ignoreCase = true) }
                    if (matched != null) {
                        _formState.update { it.copy(selectedCategoryId = matched.id) }
                    }
                }
            }
        }

        if (initialCardId != null && initialCardId > 0) {
            viewModelScope.launch {
                _formState.update { it.copy(isLoading = true) }
                cardRepository.getCardById(initialCardId).firstOrNull()?.let { card ->
                    _formState.update {
                        it.copy(
                            cardId = card.id,
                            title = card.title,
                            barcodeValue = card.barcodeValue,
                            barcodeFormat = card.barcodeFormat,
                            selectedCategoryId = card.categoryId,
                            selectedColorHex = CardColorPalette.findOption(card.colorHex)?.id ?: card.colorHex,
                            notes = card.notes,
                            expiryDate = card.expiryDate ?: "",
                            supportPhone = card.supportPhone ?: "",
                            linkedPhone = card.linkedPhone ?: "",
                            website = card.website ?: "",
                            isFavorite = card.isFavorite,
                            useCount = card.useCount,
                            createdAt = card.createdAt,
                            isLoading = false
                        )
                    }
                }
            }
        }
    }

    fun onTitleChanged(value: String) = _formState.update { it.copy(title = value, errorMessage = null) }
    fun onBarcodeValueChanged(value: String) = _formState.update { it.copy(barcodeValue = value, errorMessage = null) }
    fun onBarcodeFormatChanged(format: BarcodeFormatEnum) = _formState.update { it.copy(barcodeFormat = format, errorMessage = null) }
    fun onCategorySelected(categoryId: Long?) = _formState.update { it.copy(selectedCategoryId = categoryId) }
    fun onColorSelected(hex: String) = _formState.update { it.copy(selectedColorHex = hex) }
    fun onNotesChanged(notes: String) = _formState.update { it.copy(notes = notes) }
    fun onExpiryDateChanged(value: String) = _formState.update { it.copy(expiryDate = value) }
    fun onSupportPhoneChanged(value: String) = _formState.update { it.copy(supportPhone = value) }
    fun onLinkedPhoneChanged(value: String) = _formState.update { it.copy(linkedPhone = value) }
    fun onWebsiteChanged(value: String) = _formState.update { it.copy(website = value) }
    fun onFavoriteToggle() = _formState.update { it.copy(isFavorite = !it.isFavorite) }

    fun saveCard() {
        val currentState = uiState.value
        if (currentState.title.isBlank()) {
            _formState.update {
                it.copy(
                    errorMessage = null,
                    errorMessageResId = com.cardify.app.R.string.validation_title_empty,
                    errorTimestamp = System.currentTimeMillis()
                )
            }
            return
        }
        if (currentState.barcodeValue.isBlank()) {
            _formState.update {
                it.copy(
                    errorMessage = null,
                    errorMessageResId = com.cardify.app.R.string.validation_code_empty,
                    errorTimestamp = System.currentTimeMillis()
                )
            }
            return
        }

        // Validate barcode format validity
        val validationError = com.cardify.app.barcode.BarcodeGenerator.validateBarcode(
            currentState.barcodeValue,
            currentState.barcodeFormat
        )
        if (validationError != null) {
            _formState.update {
                it.copy(
                    errorMessage = validationError,
                    errorMessageResId = null,
                    errorTimestamp = System.currentTimeMillis()
                )
            }
            return
        }

        viewModelScope.launch {
            val duplicate = cardRepository.findDuplicate(
                title = currentState.title.trim(),
                barcodeValue = currentState.barcodeValue.trim(),
                excludeId = currentState.cardId
            )
            if (duplicate != null) {
                _formState.update {
                    it.copy(
                        errorMessage = null,
                        errorMessageResId = com.cardify.app.R.string.validation_card_duplicate,
                        errorTimestamp = System.currentTimeMillis()
                    )
                }
                return@launch
            }

            val card = LoyaltyCard(
                id = currentState.cardId,
                title = currentState.title.trim(),
                barcodeValue = currentState.barcodeValue.trim(),
                barcodeFormat = currentState.barcodeFormat,
                categoryId = currentState.selectedCategoryId,
                colorHex = currentState.selectedColorHex,
                notes = currentState.notes.trim(),
                expiryDate = currentState.expiryDate.trim().takeIf { it.isNotBlank() },
                supportPhone = currentState.supportPhone.trim().takeIf { it.isNotBlank() },
                linkedPhone = currentState.linkedPhone.trim().takeIf { it.isNotBlank() },
                website = currentState.website.trim().takeIf { it.isNotBlank() },
                isFavorite = currentState.isFavorite,
                useCount = currentState.useCount,
                createdAt = currentState.createdAt,
                lastUsedAt = System.currentTimeMillis()
            )

            if (currentState.cardId > 0) {
                cardRepository.updateCard(card)
            } else {
                cardRepository.saveCard(card)
            }

            com.cardify.app.barcode.BarcodeGenerator.preloadBarcode(card.barcodeValue, card.barcodeFormat)

            _formState.update { it.copy(isSaved = true) }
        }
    }

    class Factory(
        private val cardRepository: CardRepository,
        private val categoryRepository: CategoryRepository,
        private val initialCardId: Long?,
        private val initialBarcodeValue: String?,
        private val initialFormatName: String?,
        private val initialTitle: String? = null,
        private val initialColorHex: String? = null,
        private val initialNotes: String? = null,
        private val initialCategoryName: String? = null,
        private val initialSupportPhone: String? = null,
        private val initialLinkedPhone: String? = null,
        private val initialWebsite: String? = null,
        private val initialExpiryDate: String? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AddEditCardViewModel(
                cardRepository = cardRepository,
                categoryRepository = categoryRepository,
                initialCardId = initialCardId,
                initialBarcodeValue = initialBarcodeValue,
                initialFormatName = initialFormatName,
                initialTitle = initialTitle,
                initialColorHex = initialColorHex,
                initialNotes = initialNotes,
                initialCategoryName = initialCategoryName,
                initialSupportPhone = initialSupportPhone,
                initialLinkedPhone = initialLinkedPhone,
                initialWebsite = initialWebsite,
                initialExpiryDate = initialExpiryDate
            ) as T
        }
    }
}
