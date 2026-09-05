package com.cardify.app.data.repository

import com.cardify.app.data.local.CardDao
import com.cardify.app.data.local.CategoryDao
import com.cardify.app.domain.model.LoyaltyCard
import com.cardify.app.domain.model.toDomain
import com.cardify.app.domain.model.toEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

class CardRepository(
    private val cardDao: CardDao,
    private val categoryDao: CategoryDao
) {
    fun getAllCards(): Flow<List<LoyaltyCard>> {
        return combine(
            cardDao.getAllCardsFlow(),
            categoryDao.getAllCategoriesFlow()
        ) { cards, categories ->
            val catMap = categories.associateBy { it.id }
            cards.map { it.toDomain(catMap[it.categoryId]) }
        }
    }

    fun getCardsByCategory(categoryId: Long): Flow<List<LoyaltyCard>> {
        return combine(
            cardDao.getCardsByCategory(categoryId),
            categoryDao.getAllCategoriesFlow()
        ) { cards, categories ->
            val catMap = categories.associateBy { it.id }
            cards.map { it.toDomain(catMap[it.categoryId]) }
        }
    }

    fun searchCards(query: String): Flow<List<LoyaltyCard>> {
        return combine(
            cardDao.searchCards(query),
            categoryDao.getAllCategoriesFlow()
        ) { cards, categories ->
            val catMap = categories.associateBy { it.id }
            cards.map { it.toDomain(catMap[it.categoryId]) }
        }
    }

    fun getCardById(id: Long): Flow<LoyaltyCard?> {
        return combine(
            cardDao.getCardByIdFlow(id),
            categoryDao.getAllCategoriesFlow()
        ) { card, categories ->
            val catMap = categories.associateBy { it.id }
            card?.toDomain(catMap[card.categoryId])
        }
    }

    suspend fun saveCard(card: LoyaltyCard): Long {
        return cardDao.insertCard(card.toEntity())
    }

    suspend fun updateCard(card: LoyaltyCard) {
        cardDao.updateCard(card.toEntity())
    }

    suspend fun deleteCard(cardId: Long) {
        cardDao.deleteCardById(cardId)
    }

    suspend fun deleteCards(cardIds: List<Long>) {
        cardDao.deleteCardsByIds(cardIds)
    }

    suspend fun setFavorite(cardId: Long, isFavorite: Boolean) {
        cardDao.setFavorite(cardId, isFavorite)
    }

    suspend fun recordCardUsed(cardId: Long) {
        cardDao.recordCardUsed(cardId, System.currentTimeMillis())
    }

    suspend fun findDuplicate(title: String, barcodeValue: String, excludeId: Long = 0L): LoyaltyCard? {
        val matching = cardDao.getCardsByBarcode(barcodeValue.trim())
        val entity = matching.find {
            (excludeId <= 0L || it.id != excludeId) &&
                    it.title.trim().equals(title.trim(), ignoreCase = true)
        }
        return entity?.let {
            val cat = it.categoryId?.let { cId -> categoryDao.getCategoryById(cId) }
            it.toDomain(cat)
        }
    }

    suspend fun batchImportCards(cards: List<com.cardify.app.domain.util.SharedCardPayload>): com.cardify.app.domain.model.ImportSummary {
        val allExistingCards = cardDao.getAllCards()
        val existingKeys = allExistingCards.map {
            it.title.trim().lowercase() to it.barcodeValue.trim()
        }.toMutableSet()

        val allCategories = categoryDao.getAllCategories()
        var imported = 0
        var duplicates = 0

        cards.forEach { payload ->
            val title = payload.title.ifBlank { "Карта" }.trim()
            val barcode = payload.barcodeValue.trim()
            val key = title.lowercase() to barcode

            if (existingKeys.contains(key)) {
                duplicates++
            } else {
                existingKeys.add(key)
                val matchedCat = if (!payload.categoryName.isNullOrBlank()) {
                    allCategories.find { it.name.equals(payload.categoryName.trim(), ignoreCase = true) }
                } else null

                val card = LoyaltyCard(
                    title = title,
                    barcodeValue = barcode,
                    barcodeFormat = com.cardify.app.data.local.entities.BarcodeFormatEnum.fromString(payload.barcodeFormat),
                    colorHex = payload.colorHex,
                    notes = payload.notes ?: "",
                    categoryId = matchedCat?.id,
                    categoryName = matchedCat?.name,
                    expiryDate = payload.expiryDate,
                    supportPhone = payload.supportPhone,
                    linkedPhone = payload.linkedPhone,
                    website = payload.website
                )
                saveCard(card)
                com.cardify.app.barcode.BarcodeGenerator.preloadBarcode(card.barcodeValue, card.barcodeFormat)
                imported++
            }
        }
        return com.cardify.app.domain.model.ImportSummary(importedCount = imported, duplicateCount = duplicates)
    }
}
