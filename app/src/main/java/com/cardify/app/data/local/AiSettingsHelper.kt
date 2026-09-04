package com.cardify.app.data.local

import android.content.Context
import com.cardify.app.data.ai.AiFlavorConfig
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

enum class AiProvider(val id: String) {
    GEMINI("gemini"),
    OPENAI("openai"),
    OPENROUTER("openrouter");

    companion object {
        fun fromId(id: String): AiProvider = entries.find { it.id == id } ?: GEMINI
    }
}

object AiSettingsHelper {
    val isAiSupported: Boolean
        get() = AiFlavorConfig.IS_AI_SUPPORTED
    private const val PREFS_NAME = "cardify_ai_prefs"
    private const val KEY_AI_ENABLED = "ai_enabled"
    private const val KEY_AI_PROVIDER = "ai_provider"
    private const val KEY_GEMINI_API_KEY = "gemini_api_key"
    private const val KEY_GEMINI_MODEL = "gemini_model"

    const val DEFAULT_GEMINI_MODEL = "gemini-2.0-flash"
    val SUPPORTED_GEMINI_MODELS = listOf(
        "gemini-2.0-flash",
        "gemini-2.0-flash-lite",
        "gemini-3.7-flash",
        "gemini-3.8-flash",
        "gemini-1.5-flash",
        "gemini-1.5-pro"
    )

    fun getModelDisplayName(modelId: String): String = when (modelId) {
        "gemini-2.0-flash" -> "Gemini 2.0 Flash"
        "gemini-2.0-flash-lite" -> "Gemini 2.0 Flash Lite"
        "gemini-3.7-flash" -> "Gemini 3.7 Flash"
        "gemini-3.8-flash" -> "Gemini 3.8 Flash"
        "gemini-1.5-flash" -> "Gemini 1.5 Flash"
        "gemini-1.5-pro" -> "Gemini 1.5 Pro"
        else -> modelId
    }

    private val _isAiEnabled = MutableStateFlow(false)
    val isAiEnabled: StateFlow<Boolean> = _isAiEnabled.asStateFlow()

    private val _selectedProvider = MutableStateFlow(AiProvider.GEMINI)
    val selectedProvider: StateFlow<AiProvider> = _selectedProvider.asStateFlow()

    private val _apiKey = MutableStateFlow("")
    val apiKey: StateFlow<String> = _apiKey.asStateFlow()

    private val _selectedModel = MutableStateFlow(DEFAULT_GEMINI_MODEL)
    val selectedModel: StateFlow<String> = _selectedModel.asStateFlow()

    fun init(context: Context) {
        if (!isAiSupported) {
            _isAiEnabled.value = false
            return
        }
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _isAiEnabled.value = prefs.getBoolean(KEY_AI_ENABLED, false)
        val providerId = prefs.getString(KEY_AI_PROVIDER, AiProvider.GEMINI.id) ?: AiProvider.GEMINI.id
        _selectedProvider.value = AiProvider.fromId(providerId)
        _apiKey.value = prefs.getString(KEY_GEMINI_API_KEY, "") ?: ""
        _selectedModel.value = prefs.getString(KEY_GEMINI_MODEL, DEFAULT_GEMINI_MODEL) ?: DEFAULT_GEMINI_MODEL
    }

    fun setAiEnabled(context: Context, enabled: Boolean) {
        if (!isAiSupported) return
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
     * Test connection to verify Gemini API key validity and model accessibility
     */
    suspend fun testGeminiConnection(key: String, model: String): Result<String> = withContext(Dispatchers.IO) {
        if (!isAiSupported) {
            return@withContext Result.failure(IllegalStateException("AI is disabled in this build flavor"))
        }
        val cleanKey = key.trim()
        if (cleanKey.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("API key is empty"))
        }

        var connection: HttpURLConnection? = null
        try {
            // Check API key validity via the Google Generative Language models endpoint
            val urlString = "https://generativelanguage.googleapis.com/v1beta/models?key=$cleanKey"
            val url = URL(urlString)
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 12000
                readTimeout = 12000
                setRequestProperty("Content-Type", "application/json")
            }

            val responseCode = connection.responseCode
            if (responseCode == HttpURLConnection.HTTP_OK) {
                val reader = BufferedReader(InputStreamReader(connection.inputStream))
                val response = reader.use { it.readText() }
                val json = JSONObject(response)
                val modelsArray = json.optJSONArray("models")

                var matchedDisplayName: String? = null
                if (modelsArray != null) {
                    for (i in 0 until modelsArray.length()) {
                        val m = modelsArray.optJSONObject(i) ?: continue
                        val name = m.optString("name", "")
                        if (name.endsWith("/$model") || name == model) {
                            matchedDisplayName = m.optString("displayName", getModelDisplayName(model))
                            break
                        }
                    }
                }

                Result.success(matchedDisplayName ?: getModelDisplayName(model))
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
        } catch (e: java.net.UnknownHostException) {
            Result.failure(Exception("No internet connection or host unreachable"))
        } catch (e: java.net.SocketTimeoutException) {
            Result.failure(Exception("Connection timed out"))
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            connection?.disconnect()
        }
    }
}
