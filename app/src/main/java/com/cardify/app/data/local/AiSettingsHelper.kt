package com.cardify.app.data.local

import android.content.Context
import com.cardify.app.data.ai.AiFlavorConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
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
    private const val KEY_CACHED_MODELS = "cached_gemini_models"
    private const val KEY_TOKEN_SAVER_ENABLED = "token_saver_enabled"

    const val DEFAULT_GEMINI_MODEL = "gemini-2.0-flash"

    data class AiModelInfo(
        val id: String,
        val displayName: String,
        val isRecommended: Boolean = false
    )

    val DEFAULT_MODELS = listOf(
        AiModelInfo("gemini-2.0-flash", "Gemini 2.0 Flash", isRecommended = true),
        AiModelInfo("gemini-2.0-flash-lite", "Gemini 2.0 Flash Lite"),
        AiModelInfo("gemini-1.5-flash", "Gemini 1.5 Flash"),
        AiModelInfo("gemini-1.5-pro", "Gemini 1.5 Pro")
    )

    private var appContext: Context? = null

    private val _isAiEnabled = MutableStateFlow(false)
    val isAiEnabled: StateFlow<Boolean> = _isAiEnabled.asStateFlow()

    private val _isTokenSaverEnabled = MutableStateFlow(true)
    val isTokenSaverEnabled: StateFlow<Boolean> = _isTokenSaverEnabled.asStateFlow()

    private val _selectedProvider = MutableStateFlow(AiProvider.GEMINI)
    val selectedProvider: StateFlow<AiProvider> = _selectedProvider.asStateFlow()

    private val _apiKey = MutableStateFlow("")
    val apiKey: StateFlow<String> = _apiKey.asStateFlow()

    private val _selectedModel = MutableStateFlow(DEFAULT_GEMINI_MODEL)
    val selectedModel: StateFlow<String> = _selectedModel.asStateFlow()

    private val _availableModels = MutableStateFlow<List<AiModelInfo>>(DEFAULT_MODELS)
    val availableModels: StateFlow<List<AiModelInfo>> = _availableModels.asStateFlow()

    private val _isLoadingModels = MutableStateFlow(false)
    val isLoadingModels: StateFlow<Boolean> = _isLoadingModels.asStateFlow()

    fun getModelDisplayName(modelId: String): String {
        val found = _availableModels.value.find { it.id == modelId }
        if (found != null) return found.displayName
        return when (modelId) {
            "gemini-2.0-flash" -> "Gemini 2.0 Flash"
            "gemini-2.0-flash-lite" -> "Gemini 2.0 Flash Lite"
            "gemini-1.5-flash" -> "Gemini 1.5 Flash"
            "gemini-1.5-pro" -> "Gemini 1.5 Pro"
            else -> modelId.removePrefix("models/").split("-").joinToString(" ") { word ->
                word.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
            }
        }
    }

    fun init(context: Context) {
        appContext = context.applicationContext
        if (!isAiSupported) {
            _isAiEnabled.value = false
            return
        }
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _isAiEnabled.value = prefs.getBoolean(KEY_AI_ENABLED, false)
        _isTokenSaverEnabled.value = prefs.getBoolean(KEY_TOKEN_SAVER_ENABLED, true)
        val providerId = prefs.getString(KEY_AI_PROVIDER, AiProvider.GEMINI.id) ?: AiProvider.GEMINI.id
        _selectedProvider.value = AiProvider.fromId(providerId)
        _apiKey.value = prefs.getString(KEY_GEMINI_API_KEY, "") ?: ""

        val savedModel = prefs.getString(KEY_GEMINI_MODEL, DEFAULT_GEMINI_MODEL)?.trim()?.ifBlank { DEFAULT_GEMINI_MODEL } ?: DEFAULT_GEMINI_MODEL
        _selectedModel.value = savedModel

        val cached = loadCachedModels(context)
        val initialModels = if (cached.isNotEmpty()) cached else DEFAULT_MODELS
        _availableModels.value = if (initialModels.none { it.id == savedModel }) {
            initialModels + AiModelInfo(savedModel, getModelDisplayName(savedModel))
        } else {
            initialModels
        }
    }

    fun setAiEnabled(context: Context, enabled: Boolean) {
        if (!isAiSupported) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_AI_ENABLED, enabled).apply()
        _isAiEnabled.value = enabled
    }

    fun setTokenSaverEnabled(context: Context, enabled: Boolean) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_TOKEN_SAVER_ENABLED, enabled).apply()
        _isTokenSaverEnabled.value = enabled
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
        val trimmed = model.trim().ifBlank { DEFAULT_GEMINI_MODEL }
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_GEMINI_MODEL, trimmed).apply()
        _selectedModel.value = trimmed
        if (_availableModels.value.none { it.id == trimmed }) {
            _availableModels.value = _availableModels.value + AiModelInfo(trimmed, getModelDisplayName(trimmed))
        }
    }

    /**
     * Checks if a Gemini model supports photo / vision input.
     * All modern Gemini 1.5, 2.0, 2.5, 3.x models that support generateContent are natively multimodal (vision).
     * We filter out legacy text-only models, utility/embedding models, and image generation/editing toys (e.g. Nano Banana).
     */
    fun isVisionSupportedGeminiModel(id: String, methods: List<String>, displayName: String = ""): Boolean {
        val cleanId = id.trim()
        if (cleanId.isBlank()) return false
        if (!methods.contains("generateContent")) return false

        val idLower = cleanId.lowercase()
        if (!idLower.startsWith("gemini")) return false
        if (idLower == "gemini-pro" || idLower.startsWith("gemini-1.0")) return false

        val combinedLower = (idLower + " " + displayName.trim()).lowercase()

        // Exclude image generation/editing models, embeddings, audio, and experimental non-vision toys
        val excludedKeywords = listOf(
            "banana",
            "nana",
            "image",
            "imagen",
            "nano",
            "embedding",
            "aqa",
            "learnlm",
            "robotics",
            "computer-use",
            "tts",
            "speech",
            "audio",
            "custom",
            "tuning"
        )
        if (excludedKeywords.any { combinedLower.contains(it) }) return false

        // Must belong to the standard Gemini Flash or Pro multimodal family
        if (!idLower.contains("flash") && !idLower.contains("pro")) return false

        return true
    }

    private fun isRecommendedModel(id: String): Boolean {
        val lower = id.lowercase()
        return lower == "gemini-2.0-flash" || (lower.contains("2.0") && lower.contains("flash") && !lower.contains("lite"))
    }

    private fun getModelPriority(id: String): Int {
        val lower = id.lowercase()
        var score = 0
        when {
            lower.contains("2.0") -> score += 2000
            lower.contains("1.5") -> score += 1500
            else -> score += 1000
        }
        if (lower.contains("flash")) score += 100
        if (lower.contains("lite")) score -= 50
        return score
    }

    fun parseModelsResponse(response: String): List<AiModelInfo> {
        val json = JSONObject(response)
        val modelsArray = json.optJSONArray("models") ?: return emptyList()
        val rawList = mutableListOf<AiModelInfo>()
        val baseModelIds = mutableSetOf<String>()

        for (i in 0 until modelsArray.length()) {
            val obj = modelsArray.optJSONObject(i) ?: continue
            val rawName = obj.optString("name", "").trim()
            val id = rawName.removePrefix("models/").trim()
            if (id.isBlank()) continue

            val rawDisplayName = obj.optString("displayName", "").trim()
            val displayName = if (rawDisplayName.isNotBlank()) {
                rawDisplayName
            } else {
                getModelDisplayName(id).trim()
            }
            if (displayName.isBlank()) continue

            val methodsJson = obj.optJSONArray("supportedGenerationMethods")
            val methods = mutableListOf<String>()
            if (methodsJson != null) {
                for (j in 0 until methodsJson.length()) {
                    methods.add(methodsJson.optString(j))
                }
            }

            if (isVisionSupportedGeminiModel(id, methods, displayName)) {
                val isRec = isRecommendedModel(id)
                rawList.add(AiModelInfo(id = id, displayName = displayName, isRecommended = isRec))
                if (!id.matches(Regex(".+-\\d{3}$"))) {
                    baseModelIds.add(id)
                }
            }
        }

        // Filter out dated numerical snapshot suffixes like gemini-2.0-flash-001 if base exists
        val filtered = rawList.filter { model ->
            val match = Regex("(.+)-\\d{3}$").matchEntire(model.id)
            if (match != null) {
                val base = match.groupValues[1]
                !baseModelIds.contains(base)
            } else {
                true
            }
        }

        val hasRecommended = filtered.any { it.isRecommended }
        val finalList = if (!hasRecommended && filtered.isNotEmpty()) {
            filtered.map {
                if (it.id.contains("2.0") && it.id.contains("flash")) it.copy(isRecommended = true) else it
            }
        } else {
            filtered
        }

        return finalList
            .filter { it.id.isNotBlank() && it.displayName.isNotBlank() }
            .distinctBy { it.id }
            .sortedWith(
                compareByDescending<AiModelInfo> { it.isRecommended }
                    .thenByDescending { getModelPriority(it.id) }
                    .thenBy { it.displayName }
            )
    }

    private fun saveCachedModels(context: Context?, models: List<AiModelInfo>) {
        val ctx = context ?: appContext ?: return
        try {
            val array = JSONArray()
            for (m in models) {
                if (m.id.isBlank() || m.displayName.isBlank()) continue
                val obj = JSONObject().apply {
                    put("id", m.id)
                    put("displayName", m.displayName)
                    put("isRecommended", m.isRecommended)
                }
                array.put(obj)
            }
            val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putString(KEY_CACHED_MODELS, array.toString()).apply()
        } catch (_: Throwable) {}
    }

    private fun loadCachedModels(context: Context): List<AiModelInfo> {
        try {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val jsonStr = prefs.getString(KEY_CACHED_MODELS, null) ?: return emptyList()
            val array = JSONArray(jsonStr)
            val list = mutableListOf<AiModelInfo>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val id = obj.optString("id", "").trim()
                val displayName = obj.optString("displayName", "").trim()
                val isRecommended = obj.optBoolean("isRecommended", false)
                if (id.isBlank() || displayName.isBlank()) continue

                val lower = (id + " " + displayName).lowercase()
                if (lower.contains("banana") || lower.contains("nana") || lower.contains("image") || lower.contains("nano")) continue
                if (!id.lowercase().contains("flash") && !id.lowercase().contains("pro")) continue

                list.add(AiModelInfo(id = id, displayName = displayName, isRecommended = isRecommended))
            }
            if (list.isNotEmpty()) return list
        } catch (_: Throwable) {}
        return emptyList()
    }

    /**
     * Fetch available Gemini models dynamically via the user's API key
     */
    suspend fun fetchAvailableModels(key: String, context: Context? = appContext): Result<List<AiModelInfo>> = withContext(Dispatchers.IO) {
        if (!isAiSupported) {
            return@withContext Result.failure(IllegalStateException("AI is disabled in this build flavor"))
        }
        val cleanKey = key.trim()
        if (cleanKey.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("API key is empty"))
        }

        _isLoadingModels.value = true
        var connection: HttpURLConnection? = null
        try {
            val url = URL("https://generativelanguage.googleapis.com/v1beta/models?key=$cleanKey")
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
                val parsed = parseModelsResponse(response)
                if (parsed.isNotEmpty()) {
                    val currentSelected = _selectedModel.value
                    val modelsToSet = if (currentSelected.isNotBlank() && parsed.none { it.id == currentSelected }) {
                        parsed + AiModelInfo(currentSelected, getModelDisplayName(currentSelected))
                    } else {
                        parsed
                    }
                    _availableModels.value = modelsToSet
                    saveCachedModels(context ?: appContext, modelsToSet)
                }
                Result.success(parsed)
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
            _isLoadingModels.value = false
            connection?.disconnect()
        }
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

                val parsed = parseModelsResponse(response)
                val matchedDisplayName = parsed.find { it.id == model }?.displayName
                    ?: getModelDisplayName(model)

                Result.success(matchedDisplayName)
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
