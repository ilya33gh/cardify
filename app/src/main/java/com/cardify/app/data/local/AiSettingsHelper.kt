package com.cardify.app.data.local

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

enum class AiProvider(val id: String, val isAvailable: Boolean) {
    GEMINI("gemini", true),
    OPENAI("openai", false),
    OPENROUTER("openrouter", false);

    companion object {
        fun fromId(id: String): AiProvider = entries.find { it.id == id } ?: GEMINI
    }
}

object AiSettingsHelper {
    private const val PREFS_NAME = "cardify_ai_prefs"
    private const val KEY_AI_ENABLED = "ai_enabled"
    private const val KEY_AI_PROVIDER = "ai_provider"
    private const val KEY_GEMINI_API_KEY = "gemini_api_key"
    private const val KEY_GEMINI_MODEL = "gemini_model"

    const val DEFAULT_GEMINI_MODEL = "gemini-2.0-flash"
    val SUPPORTED_GEMINI_MODELS = listOf(
        "gemini-2.0-flash",
        "gemini-1.5-flash",
        "gemini-1.5-pro"
    )

    private val _isAiEnabled = MutableStateFlow(false)
    val isAiEnabled: StateFlow<Boolean> = _isAiEnabled.asStateFlow()

    private val _selectedProvider = MutableStateFlow(AiProvider.GEMINI)
    val selectedProvider: StateFlow<AiProvider> = _selectedProvider.asStateFlow()

    private val _apiKey = MutableStateFlow("")
    val apiKey: StateFlow<String> = _apiKey.asStateFlow()

    private val _selectedModel = MutableStateFlow(DEFAULT_GEMINI_MODEL)
    val selectedModel: StateFlow<String> = _selectedModel.asStateFlow()

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _isAiEnabled.value = prefs.getBoolean(KEY_AI_ENABLED, false)
        val providerId = prefs.getString(KEY_AI_PROVIDER, AiProvider.GEMINI.id) ?: AiProvider.GEMINI.id
        _selectedProvider.value = AiProvider.fromId(providerId)
        _apiKey.value = prefs.getString(KEY_GEMINI_API_KEY, "") ?: ""
        _selectedModel.value = prefs.getString(KEY_GEMINI_MODEL, DEFAULT_GEMINI_MODEL) ?: DEFAULT_GEMINI_MODEL
    }

    fun setAiEnabled(context: Context, enabled: Boolean) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_AI_ENABLED, enabled).apply()
        _isAiEnabled.value = enabled
    }

    fun setProvider(context: Context, provider: AiProvider) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_AI_PROVIDER, provider.id).apply()
        _selectedProvider.value = provider
    }

    fun setApiKey(context: Context, key: String) {
        val trimmed = key.trim()
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_GEMINI_API_KEY, trimmed).apply()
        _apiKey.value = trimmed
    }

    fun setModel(context: Context, model: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_GEMINI_MODEL, model).apply()
        _selectedModel.value = model
    }

    /**
     * Lightweight test connection call to verify Gemini API key validity and model accessibility
     */
    suspend fun testGeminiConnection(key: String, model: String): Result<String> = withContext(Dispatchers.IO) {
        val cleanKey = key.trim()
        if (cleanKey.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("API key is empty"))
        }

        var connection: HttpURLConnection? = null
        try {
            val urlString = "https://generativelanguage.googleapis.com/v1beta/models/$model?key=$cleanKey"
            val url = URL(urlString)
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10000
                readTimeout = 10000
                setRequestProperty("Content-Type", "application/json")
            }

            val responseCode = connection.responseCode
            if (responseCode == HttpURLConnection.HTTP_OK) {
                val reader = BufferedReader(InputStreamReader(connection.inputStream))
                val response = reader.use { it.readText() }
                val json = JSONObject(response)
                val displayName = json.optString("displayName", model)
                Result.success(displayName)
            } else {
                val errorStream = connection.errorStream
                val errorResponse = errorStream?.bufferedReader()?.use { it.readText() } ?: ""
                val errorMessage = try {
                    val errorJson = JSONObject(errorResponse)
                    errorJson.optJSONObject("error")?.optString("message") ?: "HTTP $responseCode"
                } catch (_: Throwable) {
                    "HTTP $responseCode"
                }
                Result.failure(Exception(errorMessage))
            }
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            connection?.disconnect()
        }
    }
}
