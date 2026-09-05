package com.cardify.app.data.local

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

enum class AiUsageType {
    SEARCH,
    CARD_RECOGNITION
}

data class AiUsageLog(
    val id: String = java.util.UUID.randomUUID().toString(),
    val timestamp: Long,
    val type: AiUsageType,
    val model: String,
    val provider: AiProvider,
    val promptTokens: Long,
    val candidateTokens: Long,
    val totalTokens: Long,
    val queryOrDetails: String? = null
)

data class AiUsageStats(
    val totalInputTokens: Long = 0L,
    val totalOutputTokens: Long = 0L,
    val totalTokens: Long = 0L,
    val requestCount: Int = 0
)

object AiUsageTracker {
    private const val PREFS_NAME = "cardify_ai_usage_prefs"
    private const val KEY_TOTAL_INPUT = "total_input_tokens"
    private const val KEY_TOTAL_OUTPUT = "total_output_tokens"
    private const val KEY_TOTAL_TOKENS = "total_tokens"
    private const val KEY_REQUEST_COUNT = "total_requests_count"
    private const val KEY_LOGS_JSON = "logs_json"
    private const val MAX_LOGS = 200

    private val trackerScope = CoroutineScope(Dispatchers.IO)
    private var appContext: Context? = null

    private val _logs = MutableStateFlow<List<AiUsageLog>>(emptyList())
    val logs: StateFlow<List<AiUsageLog>> = _logs.asStateFlow()

    private val _stats = MutableStateFlow(AiUsageStats())
    val stats: StateFlow<AiUsageStats> = _stats.asStateFlow()

    fun init(context: Context) {
        val appCtx = context.applicationContext
        appContext = appCtx
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        val totalInput = prefs.getLong(KEY_TOTAL_INPUT, 0L)
        val totalOutput = prefs.getLong(KEY_TOTAL_OUTPUT, 0L)
        val total = prefs.getLong(KEY_TOTAL_TOKENS, 0L)
        val count = prefs.getInt(KEY_REQUEST_COUNT, 0)
        _stats.value = AiUsageStats(
            totalInputTokens = totalInput,
            totalOutputTokens = totalOutput,
            totalTokens = total,
            requestCount = count
        )

        val logsJson = prefs.getString(KEY_LOGS_JSON, null)
        if (!logsJson.isNullOrBlank()) {
            try {
                val array = JSONArray(logsJson)
                val list = mutableListOf<AiUsageLog>()
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    list.add(
                        AiUsageLog(
                            id = obj.optString("id", java.util.UUID.randomUUID().toString()),
                            timestamp = obj.optLong("timestamp", 0L),
                            type = try {
                                AiUsageType.valueOf(obj.optString("type", AiUsageType.SEARCH.name))
                            } catch (_: Exception) {
                                AiUsageType.SEARCH
                            },
                            model = obj.optString("model", "gemini-2.0-flash"),
                            provider = AiProvider.fromId(obj.optString("provider", AiProvider.GEMINI.id)),
                            promptTokens = obj.optLong("promptTokens", 0L),
                            candidateTokens = obj.optLong("candidateTokens", 0L),
                            totalTokens = obj.optLong("totalTokens", 0L),
                            queryOrDetails = obj.optString("queryOrDetails").takeIf { it.isNotBlank() }
                        )
                    )
                }
                _logs.value = list
            } catch (_: Exception) {
                _logs.value = emptyList()
            }
        }
    }

    fun recordUsage(
        type: AiUsageType,
        model: String,
        provider: AiProvider,
        promptTokens: Long,
        candidateTokens: Long,
        totalTokens: Long,
        queryOrDetails: String? = null
    ) {
        val calcTotal = if (totalTokens > 0L) totalTokens else (promptTokens + candidateTokens)
        val newLog = AiUsageLog(
            id = java.util.UUID.randomUUID().toString(),
            timestamp = System.currentTimeMillis(),
            type = type,
            model = model,
            provider = provider,
            promptTokens = promptTokens,
            candidateTokens = candidateTokens,
            totalTokens = calcTotal,
            queryOrDetails = queryOrDetails
        )

        val updatedLogs = (_logs.value.toMutableList().apply {
            add(0, newLog)
        }).take(MAX_LOGS)

        val currentStats = _stats.value
        val updatedStats = AiUsageStats(
            totalInputTokens = currentStats.totalInputTokens + promptTokens,
            totalOutputTokens = currentStats.totalOutputTokens + candidateTokens,
            totalTokens = currentStats.totalTokens + calcTotal,
            requestCount = currentStats.requestCount + 1
        )

        _logs.value = updatedLogs
        _stats.value = updatedStats

        persistAsync(updatedLogs, updatedStats)
    }

    fun clearStats(context: Context? = appContext) {
        _logs.value = emptyList()
        _stats.value = AiUsageStats()

        val ctx = context ?: appContext ?: return
        trackerScope.launch {
            val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit()
                .remove(KEY_TOTAL_INPUT)
                .remove(KEY_TOTAL_OUTPUT)
                .remove(KEY_TOTAL_TOKENS)
                .remove(KEY_REQUEST_COUNT)
                .remove(KEY_LOGS_JSON)
                .apply()
        }
    }

    private fun persistAsync(logsList: List<AiUsageLog>, statsObj: AiUsageStats) {
        val ctx = appContext ?: return
        trackerScope.launch {
            try {
                val array = JSONArray()
                for (log in logsList) {
                    val obj = JSONObject().apply {
                        put("id", log.id)
                        put("timestamp", log.timestamp)
                        put("type", log.type.name)
                        put("model", log.model)
                        put("provider", log.provider.id)
                        put("promptTokens", log.promptTokens)
                        put("candidateTokens", log.candidateTokens)
                        put("totalTokens", log.totalTokens)
                        if (log.queryOrDetails != null) {
                            put("queryOrDetails", log.queryOrDetails)
                        }
                    }
                    array.put(obj)
                }

                val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                prefs.edit()
                    .putLong(KEY_TOTAL_INPUT, statsObj.totalInputTokens)
                    .putLong(KEY_TOTAL_OUTPUT, statsObj.totalOutputTokens)
                    .putLong(KEY_TOTAL_TOKENS, statsObj.totalTokens)
                    .putInt(KEY_REQUEST_COUNT, statsObj.requestCount)
                    .putString(KEY_LOGS_JSON, array.toString())
                    .apply()
            } catch (_: Exception) { }
        }
    }
}
