package com.cardify.app.data.local

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object CardTrackingPreference {
    private const val PREFS_NAME = "cardify_scanner_prefs"
    private const val KEY_CARD_TRACKING_ENABLED = "card_tracking_enabled"

    private val _isCardTrackingEnabled = MutableStateFlow(true)
    val isCardTrackingEnabled: StateFlow<Boolean> = _isCardTrackingEnabled.asStateFlow()

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _isCardTrackingEnabled.value = prefs.getBoolean(KEY_CARD_TRACKING_ENABLED, true)
    }

    fun setCardTrackingEnabled(context: Context, enabled: Boolean) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_CARD_TRACKING_ENABLED, enabled).apply()
        _isCardTrackingEnabled.value = enabled
    }
}
