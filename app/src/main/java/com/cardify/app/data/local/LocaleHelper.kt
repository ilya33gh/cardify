package com.cardify.app.data.local

import android.app.LocaleManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.LocaleList
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.cardify.app.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class LanguageOption(
    val code: String,
    val nativeName: String,
    @StringRes val titleRes: Int,
    @StringRes val subtitleRes: Int? = null
)

object LocaleHelper {
    private const val PREFS_NAME = "cardify_locale_prefs"
    private const val KEY_LANGUAGE = "selected_language"

    val supportedLanguages = listOf(
        LanguageOption(
            code = "system",
            nativeName = "",
            titleRes = R.string.language_system,
            subtitleRes = R.string.language_system_subtitle
        ),
        LanguageOption(
            code = "ru",
            nativeName = "Русский",
            titleRes = R.string.language_ru
        ),
        LanguageOption(
            code = "en",
            nativeName = "English",
            titleRes = R.string.language_en
        )
    )

    private val _currentLanguage = MutableStateFlow("system")
    val currentLanguage: StateFlow<String> = _currentLanguage.asStateFlow()

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedLang = prefs.getString(KEY_LANGUAGE, "system") ?: "system"
        val systemAppLocale = getActiveLocaleCode(context)
        val effectiveLang = systemAppLocale ?: savedLang
        _currentLanguage.value = effectiveLang
        if (effectiveLang != savedLang) {
            prefs.edit().putString(KEY_LANGUAGE, effectiveLang).apply()
        }
        applyLanguage(context, effectiveLang)
    }

    fun updateFromSystem(context: Context) {
        val activeLang = getActiveLocaleCode(context) ?: "system"
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedLang = prefs.getString(KEY_LANGUAGE, "system") ?: "system"
        if (activeLang != savedLang || _currentLanguage.value != activeLang) {
            prefs.edit().putString(KEY_LANGUAGE, activeLang).apply()
            _currentLanguage.value = activeLang
        }
    }

    fun setLanguage(context: Context, languageCode: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_LANGUAGE, languageCode).apply()
        _currentLanguage.value = languageCode
        applyLanguage(context, languageCode)
    }

    fun getLanguageDisplayName(code: String, context: Context): String {
        return when (code) {
            "system" -> context.getString(R.string.language_system)
            "ru" -> "Русский"
            "en" -> "English"
            else -> {
                supportedLanguages.firstOrNull { it.code == code }?.nativeName
                    ?: try {
                        val locale = Locale.forLanguageTag(code)
                        locale.getDisplayName(locale)
                            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
                    } catch (_: Exception) {
                        code.uppercase()
                    }
            }
        }
    }

    fun openSystemLanguageSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                val intent = Intent(Settings.ACTION_APP_LOCALE_SETTINGS).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                return
            } catch (_: Exception) {
                // Fallback below
            }
        }
        try {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            try {
                val intent = Intent(Settings.ACTION_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            } catch (_: Exception) { }
        }
    }

    private fun getActiveLocaleCode(context: Context): String? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val localeManager = context.getSystemService(Context.LOCALE_SERVICE) as? LocaleManager
            val locales = localeManager?.applicationLocales
            if (locales == null || locales.isEmpty) null else locales[0].language
        } else {
            val locales = AppCompatDelegate.getApplicationLocales()
            if (locales.isEmpty) null else locales[0]?.language
        }
    }

    private fun applyLanguage(context: Context, languageCode: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val localeManager = context.getSystemService(Context.LOCALE_SERVICE) as? LocaleManager
            if (languageCode == "system") {
                localeManager?.applicationLocales = LocaleList.getEmptyLocaleList()
            } else {
                localeManager?.applicationLocales = LocaleList.forLanguageTags(languageCode)
            }
        } else {
            val appLocale: LocaleListCompat = if (languageCode == "system") {
                LocaleListCompat.getEmptyLocaleList()
            } else {
                LocaleListCompat.forLanguageTags(languageCode)
            }
            AppCompatDelegate.setApplicationLocales(appLocale)
        }
    }
}
