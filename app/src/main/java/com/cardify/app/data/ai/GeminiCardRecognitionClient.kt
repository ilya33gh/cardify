package com.cardify.app.data.ai

import android.graphics.Bitmap
import com.cardify.app.data.local.AiSettingsHelper
import com.cardify.app.data.local.AiUsageTracker
import com.cardify.app.data.local.AiUsageType
import com.cardify.app.domain.model.AiCardRecognitionResult
import com.cardify.app.domain.model.CardColorPalette
import com.cardify.app.domain.repository.AiCardRecognitionService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

class GeminiCardRecognitionClient : AiCardRecognitionService {

    override suspend fun recognizeCard(
        frontImage: Bitmap,
        backImage: Bitmap?,
        existingCategories: List<String>
    ): Result<AiCardRecognitionResult> = withContext(Dispatchers.IO) {
        val isTokenSaver = AiSettingsHelper.isTokenSaverEnabled.value
        val frontJpeg = AiImageUtils.compressBitmapToJpeg(frontImage, isTokenSaver)
        val backJpeg = backImage?.let { AiImageUtils.compressBitmapToJpeg(it, isTokenSaver) }
        recognizeCardFromBytes(frontJpeg, backJpeg, existingCategories)
    }

    override suspend fun recognizeCardFromBytes(
        frontJpegBytes: ByteArray,
        backJpegBytes: ByteArray?,
        existingCategories: List<String>
    ): Result<AiCardRecognitionResult> = withContext(Dispatchers.IO) {
        val apiKey = AiSettingsHelper.apiKey.value.trim()
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("API key is not set. Please configure it in Settings."))
        }

        val model = AiSettingsHelper.selectedModel.value.ifBlank { AiSettingsHelper.DEFAULT_GEMINI_MODEL }
        val isTokenSaver = AiSettingsHelper.isTokenSaverEnabled.value

        val optimizedFront = AiImageUtils.optimizeJpegBytes(frontJpegBytes, isTokenSaver)
        val optimizedBack = backJpegBytes?.let { AiImageUtils.optimizeJpegBytes(it, isTokenSaver) }

        val prompt = buildRecognitionPrompt(existingCategories)

        var connection: HttpURLConnection? = null
        try {
            val urlString = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"
            val url = URL(urlString)
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 30000
                readTimeout = 30000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Accept", "application/json")
            }

            // Build JSON Request Body
            val requestJson = JSONObject()
            val contentsArray = JSONArray()
            val contentObj = JSONObject()
            val partsArray = JSONArray()

            // 1. Text Prompt
            val textPart = JSONObject().apply {
                put("text", prompt)
            }
            partsArray.put(textPart)

            // 2. Front Image
            val frontImagePart = JSONObject().apply {
                val inlineData = JSONObject().apply {
                    put("mimeType", "image/jpeg")
                    put("data", AiImageUtils.toBase64(optimizedFront))
                }
                put("inlineData", inlineData)
            }
            partsArray.put(frontImagePart)

            // 3. Back Image (Optional)
            if (optimizedBack != null && optimizedBack.isNotEmpty()) {
                val backImagePart = JSONObject().apply {
                    val inlineData = JSONObject().apply {
                        put("mimeType", "image/jpeg")
                        put("data", AiImageUtils.toBase64(optimizedBack))
                    }
                    put("inlineData", inlineData)
                }
                partsArray.put(backImagePart)
            }

            contentObj.put("parts", partsArray)
            contentsArray.put(contentObj)
            requestJson.put("contents", contentsArray)

            // Generation config requesting structured JSON
            val generationConfig = JSONObject().apply {
                put("temperature", 0.1)
                put("responseMimeType", "application/json")
            }
            requestJson.put("generationConfig", generationConfig)

            // Send payload
            OutputStreamWriter(connection.outputStream, "UTF-8").use { writer ->
                writer.write(requestJson.toString())
                writer.flush()
            }

            val responseCode = connection.responseCode
            if (responseCode == HttpURLConnection.HTTP_OK) {
                val reader = BufferedReader(InputStreamReader(connection.inputStream, "UTF-8"))
                val responseString = reader.use { it.readText() }
                parseGeminiResponse(responseString, model)
            } else {
                val errorStream = connection.errorStream
                val errorResponse = errorStream?.bufferedReader()?.use { it.readText() } ?: ""
                val errorMessage = try {
                    val errorJson = JSONObject(errorResponse)
                    errorJson.optJSONObject("error")?.optString("message") ?: "HTTP $responseCode"
                } catch (_: Throwable) {
                    "HTTP $responseCode"
                }
                Result.failure(Exception(formatUserFriendlyError(responseCode, errorMessage)))
            }
        } catch (e: java.net.UnknownHostException) {
            Result.failure(Exception("Нет подключения к интернету"))
        } catch (e: java.net.SocketTimeoutException) {
            Result.failure(Exception("Время ожидания ответа от Gemini истекло"))
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            connection?.disconnect()
        }
    }

    private fun buildRecognitionPrompt(existingCategories: List<String>): String {
        val categoryContext = if (existingCategories.isNotEmpty()) {
            "User's existing categories (prioritize choosing one of these if appropriate): [${existingCategories.joinToString(", ")}]."
        } else {
            "Standard categories (choose the most suitable in Russian or English): [Продукты, Одежда и обувь, Здоровье и аптеки, Косметика и парфюмерия, Кафе и рестораны, Электроника, Дом и ремонт, Спорт, АЗС, Детские товары, Развлечения, Услуги, Транспорт]."
        }

        val supportedColors = CardColorPalette.options.joinToString(", ") { it.id }

        return """
You are an expert system specialized in recognizing loyalty cards, discount cards, membership cards, and store bonus cards from photos.
Analyze the provided photo(s) of the card (front and optional back side).
Extract the following information in strictly valid JSON format:

{
  "title": "Official name of the store, supermarket, retail brand, or company (e.g. 'Пятёрочка', 'Магнит', 'Лента', 'Перекрёсток', 'ВкусВилл', 'Золотое Яблоко', 'Спортмастер', 'Леруа Мерлен', 'IKEA', 'Nike', 'Sephora', 'Starbucks')",
  "categoryName": "The most appropriate category name for this business. $categoryContext",
  "colorHex": "The dominant brand/card color identifier chosen from this palette: [$supportedColors], or a hex color string like '#E53935' representing the brand's primary color.",
  "cardNumber": "Card number or account identifier printed on the card as visible text (e.g. '7789 0123 4567'), or null. (Do not guess barcodes)",
  "notes": "Card type, loyalty tier, or program name (e.g. 'Выручай-карта', 'Клубная карта', 'Карта №1', 'Gold', 'Бонусная программа'), or null",
  "supportPhone": "Customer support phone or hotline printed on the card (e.g. '8 800 200 00 00', '+7 495 123 45 67'). STRICT RULE: Only output if clearly and visibly printed on the card and you are 100% certain. Otherwise null.",
  "linkedPhone": "Customer personal phone number explicitly printed on the card (if any). STRICT RULE: Only output if clearly printed as the customer's phone number and you are 100% certain. Otherwise null.",
  "website": "Official website of the store or brand (e.g. '5ka.ru', 'magnit.ru', 'sportmaster.ru'). STRICT RULE: Only output if clearly printed on the card or you are 100% certain of the official domain. Otherwise null."
}

CRITICAL RULES:
- Never attempt to guess or extract card expiration dates. Expiration dates are strictly filled manually by the user.
- For supportPhone, linkedPhone, and website, only output them if you are 100% confident in their accuracy. If uncertain, leave as null.

Output strictly valid JSON with these fields.
""".trimIndent()
    }

    private fun parseGeminiResponse(responseString: String, model: String): Result<AiCardRecognitionResult> {
        return try {
            val rootJson = JSONObject(responseString)
            val candidates = rootJson.optJSONArray("candidates")
            if (candidates == null || candidates.length() == 0) {
                return Result.failure(Exception("Gemini не вернул вариантов ответа"))
            }

            val firstCandidate = candidates.getJSONObject(0)
            val content = firstCandidate.optJSONObject("content")
            val parts = content?.optJSONArray("parts")
            val rawText = parts?.optJSONObject(0)?.optString("text") ?: ""

            val cleanedJsonText = cleanJsonString(rawText)
            if (cleanedJsonText.isBlank()) {
                return Result.failure(Exception("Пустой ответ от модели"))
            }

            val resultJson = JSONObject(cleanedJsonText)
            val title = resultJson.optString("title").cleanValue()
            val categoryName = resultJson.optString("categoryName").cleanValue()
            val rawColor = resultJson.optString("colorHex").cleanValue()
            val cardNumber = resultJson.optString("cardNumber").cleanValue()
            val notes = resultJson.optString("notes").cleanValue()
            val supportPhone = resultJson.optString("supportPhone").cleanValue()
            val linkedPhone = resultJson.optString("linkedPhone").cleanValue()
            val website = resultJson.optString("website").cleanValue()

            // Normalize color to CardColorPalette option
            val normalizedColor = normalizeColor(rawColor)

            // Track AI card recognition token usage
            try {
                val usageMetadata = rootJson.optJSONObject("usageMetadata")
                val pTokens = usageMetadata?.optLong("promptTokenCount") ?: 0L
                val cTokens = usageMetadata?.optLong("candidatesTokenCount") ?: 0L
                val tTokens = usageMetadata?.optLong("totalTokenCount") ?: (pTokens + cTokens)

                AiUsageTracker.recordUsage(
                    type = AiUsageType.CARD_RECOGNITION,
                    model = model,
                    provider = AiSettingsHelper.selectedProvider.value,
                    promptTokens = if (pTokens > 0L) pTokens else 400L,
                    candidateTokens = if (cTokens > 0L) cTokens else 80L,
                    totalTokens = if (tTokens > 0L) tTokens else 480L,
                    queryOrDetails = title?.ifBlank { "Распознавание карты" } ?: "Распознавание карты"
                )
            } catch (_: Exception) { }

            Result.success(
                AiCardRecognitionResult(
                    title = title,
                    categoryName = categoryName,
                    colorHex = normalizedColor,
                    cardNumber = cardNumber,
                    notes = notes,
                    supportPhone = supportPhone,
                    linkedPhone = linkedPhone,
                    website = website,
                    rawJson = cleanedJsonText
                )
            )
        } catch (e: Exception) {
            Result.failure(Exception("Ошибка обработки ответа ИИ: ${e.message}"))
        }
    }

    private fun cleanJsonString(text: String): String {
        var clean = text.trim()
        if (clean.startsWith("```json")) {
            clean = clean.removePrefix("```json").trim()
        } else if (clean.startsWith("```")) {
            clean = clean.removePrefix("```").trim()
        }
        if (clean.endsWith("```")) {
            clean = clean.removeSuffix("```").trim()
        }
        return clean.trim()
    }

    private fun String?.cleanValue(): String? {
        if (this == null) return null
        val trimmed = this.trim()
        if (trimmed.isEmpty() || trimmed.equals("null", ignoreCase = true) || trimmed == "undefined") {
            return null
        }
        return trimmed
    }

    private fun normalizeColor(rawColor: String?): String {
        if (rawColor.isNullOrBlank()) return "blue"

        // Check if directly one of the palette IDs
        val matchedOption = CardColorPalette.findOption(rawColor)
        if (matchedOption != null) {
            return matchedOption.id
        }

        // Try parsing hex or mapping closest color
        return try {
            val parsedColor = CardColorPalette.parseColorSafe(rawColor)
            val closest = CardColorPalette.findClosestOption(parsedColor)
            closest.id
        } catch (_: Exception) {
            "blue"
        }
    }

    private fun formatUserFriendlyError(code: Int, rawMessage: String): String {
        return when (code) {
            400 -> "Неверный API-ключ или параметры запроса ($code: $rawMessage)"
            403 -> "Доступ запрещен. Проверьте права API-ключа в Google AI Studio ($code: $rawMessage)"
            404 -> "Модель не найдена в API ($code: $rawMessage)"
            429 -> "Превышен лимит запросов к Gemini API ($code)"
            500, 503 -> "Сервер Gemini временно перегружен ($code: $rawMessage)"
            else -> "Ошибка сервера ($code): $rawMessage"
        }
    }
}