package com.cardify.app.ui.navigation

import android.net.Uri

sealed class NavRoute(val route: String) {
    data object Wallet : NavRoute("wallet")
    data object Scanner : NavRoute("scanner")
    data object AiCapture : NavRoute("ai_capture")
    data object Settings : NavRoute("settings")
    data object SettingsAppearance : NavRoute("settings/appearance")
    data object SettingsSecurity : NavRoute("settings/security")
    data object SettingsCategories : NavRoute("settings/categories")
    data object SettingsBackup : NavRoute("settings/backup")
    data object SettingsAi : NavRoute("settings/ai")
    data object SettingsAbout : NavRoute("settings/about")

    data object AddCard : NavRoute("add_card?barcodeValue={barcodeValue}&formatName={formatName}&title={title}&colorHex={colorHex}&notes={notes}&categoryName={categoryName}&supportPhone={supportPhone}&linkedPhone={linkedPhone}&website={website}&expiryDate={expiryDate}") {
        fun createRoute(
            barcodeValue: String? = null,
            formatName: String? = null,
            title: String? = null,
            colorHex: String? = null,
            notes: String? = null,
            categoryName: String? = null,
            supportPhone: String? = null,
            linkedPhone: String? = null,
            website: String? = null,
            expiryDate: String? = null
        ): String {
            val encodedValue = barcodeValue?.let { Uri.encode(it) } ?: ""
            val encodedFormat = formatName?.let { Uri.encode(it) } ?: ""
            val encodedTitle = title?.let { Uri.encode(it) } ?: ""
            val encodedColor = colorHex?.let { Uri.encode(it) } ?: ""
            val encodedNotes = notes?.let { Uri.encode(it) } ?: ""
            val encodedCategory = categoryName?.let { Uri.encode(it) } ?: ""
            val encodedSupportPhone = supportPhone?.let { Uri.encode(it) } ?: ""
            val encodedLinkedPhone = linkedPhone?.let { Uri.encode(it) } ?: ""
            val encodedWebsite = website?.let { Uri.encode(it) } ?: ""
            val encodedExpiry = expiryDate?.let { Uri.encode(it) } ?: ""
            return "add_card?barcodeValue=$encodedValue&formatName=$encodedFormat&title=$encodedTitle&colorHex=$encodedColor&notes=$encodedNotes&categoryName=$encodedCategory&supportPhone=$encodedSupportPhone&linkedPhone=$encodedLinkedPhone&website=$encodedWebsite&expiryDate=$encodedExpiry"
        }
    }

    data object EditCard : NavRoute("edit_card/{cardId}") {
        fun createRoute(cardId: Long): String {
            return "edit_card/$cardId"
        }
    }
}
