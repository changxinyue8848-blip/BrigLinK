package com.bubblelens.app.translate

import android.text.Html
import com.bubblelens.app.network.NetworkRoute
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.util.Locale

class GoogleCloudTranslator(
    private val apiKey: String,
    private val sourceCode: String,
    private val targetCode: String,
    private val model: GoogleTranslationModel,
    private val networkRoute: NetworkRoute,
) : Translator {
    override val engineLabel: String =
        if (model == GoogleTranslationModel.LLM) "Google Cloud LLM" else "Google Cloud"

    override suspend fun prepare() {
        if (apiKey.isBlank()) error("Google Cloud API key is empty")
    }

    override suspend fun translate(text: String): String {
        return translateAll(listOf(text)).single()
    }

    override suspend fun translateAll(texts: List<String>): List<String> {
        if (texts.isEmpty()) return emptyList()
        val endpoint = "https://translation.googleapis.com/language/translate/v2?key=" +
            URLEncoder.encode(apiKey, Charsets.UTF_8.name())
        val queries = org.json.JSONArray().apply { texts.forEach(::put) }
        val body = JSONObject()
            .put("q", queries)
            .put("source", googleCode(sourceCode))
            .put("target", googleCode(targetCode))
            .put("format", "text")
            .put(
                "model",
                if (model == GoogleTranslationModel.LLM) "translation-llm" else "nmt",
            )
            .toString()
        val response = postJson(endpoint, body, networkRoute = networkRoute)
        val translations = JSONObject(response)
            .getJSONObject("data")
            .getJSONArray("translations")
        if (translations.length() != texts.size) {
            error("Google returned ${translations.length()} results for ${texts.size} paragraphs")
        }
        return List(texts.size) { index ->
            val translated = translations.getJSONObject(index).getString("translatedText")
            Html.fromHtml(translated, Html.FROM_HTML_MODE_LEGACY).toString()
        }
    }

    override fun close() = Unit

    private fun googleCode(mlKitCode: String): String = when (mlKitCode) {
        "zh" -> "zh-CN"
        "pt" -> "pt"
        else -> mlKitCode
    }
}

class DeepLTranslator(
    private val apiKey: String,
    private val sourceCode: String,
    private val targetCode: String,
    private val endpoint: DeepLEndpoint,
    private val networkRoute: NetworkRoute,
) : Translator {
    override val engineLabel: String =
        if (endpoint == DeepLEndpoint.PRO) "DeepL Pro" else "DeepL Free"

    override suspend fun prepare() {
        if (apiKey.isBlank()) error("DeepL API key is empty")
    }

    override suspend fun translate(text: String): String {
        return translateAll(listOf(text)).single()
    }

    override suspend fun translateAll(texts: List<String>): List<String> {
        if (texts.isEmpty()) return emptyList()
        val host = if (endpoint == DeepLEndpoint.PRO) {
            "https://api.deepl.com/v2/translate"
        } else {
            "https://api-free.deepl.com/v2/translate"
        }
        val fields = buildList {
            texts.forEach { add("text" to it) }
            add("source_lang" to deepLCode(sourceCode))
            add("target_lang" to deepLCode(targetCode))
        }
        val form = fields.joinToString("&") { (key, value) ->
            "${URLEncoder.encode(key, Charsets.UTF_8.name())}=" +
                URLEncoder.encode(value, Charsets.UTF_8.name())
        }
        val response = postForm(
            url = host,
            body = form,
            headers = mapOf("Authorization" to "DeepL-Auth-Key $apiKey"),
            networkRoute = networkRoute,
        )
        val translations = JSONObject(response)
            .getJSONArray("translations")
        if (translations.length() != texts.size) {
            error("DeepL returned ${translations.length()} results for ${texts.size} paragraphs")
        }
        return List(texts.size) { index ->
            translations.getJSONObject(index).getString("text")
        }
    }

    override fun close() = Unit

    private fun deepLCode(mlKitCode: String): String = when (mlKitCode.lowercase(Locale.ROOT)) {
        "zh" -> "ZH-HANS"
        "pt" -> "PT-PT"
        "en", "de", "fr", "it", "es", "nl", "pl", "ru", "ja", "ko", "tr", "uk" ->
            mlKitCode.uppercase(Locale.ROOT)
        else -> error("DeepL does not support language code: $mlKitCode")
    }
}

class OpenAiCompatibleTranslator(
    private val apiKey: String,
    private val baseUrl: String,
    private val model: String,
    private val sourceLabel: String,
    private val targetLabel: String,
    private val networkRoute: NetworkRoute,
    private val engineLabelOverride: String? = null,
    private val extraRequestFields: JSONObject = JSONObject(),
) : Translator {
    override val engineLabel: String = engineLabelOverride ?: model.ifBlank { "AI" }

    override suspend fun prepare() {
        if (apiKey.isBlank()) error("AI API key is empty")
        ApiKeyValidation.requireValid(apiKey)
        if (!baseUrl.startsWith("https://")) error("AI base URL must use HTTPS")
        if (model.isBlank()) error("AI model is empty")
    }

    override suspend fun translate(text: String): String {
        return translateAll(listOf(text)).single()
    }

    override suspend fun translateAll(texts: List<String>): List<String> =
        TranslationBatcher.translateAll(texts) { batch ->
            translateBatch(batch)
        }

    private suspend fun translateBatch(texts: List<String>): List<String> {
        if (texts.isEmpty()) return emptyList()
        val endpoint = baseUrl.trimEnd('/') + "/chat/completions"
        val input = org.json.JSONArray().apply { texts.forEach(::put) }.toString()
        val body = JSONObject()
            .put("model", model)
            .put("temperature", 0.1)
            .put("max_tokens", 4096)
            .put(
                "messages",
                org.json.JSONArray()
                    .put(
                        JSONObject()
                            .put("role", "system")
                            .put(
                                "content",
                                "Translate a JSON array of conversation paragraphs from " +
                                    "$sourceLabel to $targetLabel. Translate each element independently, " +
                                    "preserve tone and internal line breaks, and return only another " +
                                    "JSON array of translated strings in exactly the same order. " +
                                    "Do not add explanations or markdown.",
                            ),
                    )
                    .put(JSONObject().put("role", "user").put("content", input)),
            )
        val extraKeys = extraRequestFields.keys()
        while (extraKeys.hasNext()) {
            val key = extraKeys.next()
            body.put(key, extraRequestFields.get(key))
        }
        val requestBody = body.toString()
        val response = postJson(
            endpoint = endpoint,
            body = requestBody,
            headers = mapOf("Authorization" to "Bearer $apiKey"),
            networkRoute = networkRoute,
        )
        val message = JSONObject(response)
            .getJSONArray("choices")
            .getJSONObject(0)
            .getJSONObject("message")
        val content = message.optString("content")
        if (content.isBlank()) {
            throw AiResponseFormatException("AI returned empty translated content")
        }
        return AiResponseParser.parseStringArray(content, texts.size)
    }

    override fun close() = Unit
}

class DeepSeekTranslator(
    apiKey: String,
    model: String,
    sourceLabel: String,
    targetLabel: String,
    networkRoute: NetworkRoute,
    effort: TranslationEffort = TranslationEffort.LOW,
) : Translator {
    private val delegate = OpenAiCompatibleTranslator(
        apiKey = apiKey,
        baseUrl = "https://api.deepseek.com",
        model = model,
        sourceLabel = sourceLabel,
        targetLabel = targetLabel,
        networkRoute = networkRoute,
        engineLabelOverride = "DeepSeek",
        extraRequestFields = JSONObject().apply {
            if (effort == TranslationEffort.LOW) {
                put("thinking", JSONObject().put("type", "disabled"))
            } else {
                put("thinking", JSONObject().put("type", "enabled"))
                put(
                    "reasoning_effort",
                    if (effort == TranslationEffort.HIGH) "high" else "low",
                )
            }
        },
    )

    override val engineLabel: String = delegate.engineLabel

    override suspend fun prepare() = delegate.prepare()
    override suspend fun translate(text: String): String = delegate.translate(text)
    override suspend fun translateAll(texts: List<String>): List<String> =
        delegate.translateAll(texts)
    override fun close() = delegate.close()
}

class AnthropicTranslator(
    private val apiKey: String,
    private val model: String,
    private val sourceLabel: String,
    private val targetLabel: String,
    private val networkRoute: NetworkRoute,
) : Translator {
    override val engineLabel: String = model.ifBlank { "Claude" }

    override suspend fun prepare() {
        if (apiKey.isBlank()) error("Claude API key is empty")
        ApiKeyValidation.requireValid(apiKey)
        if (model.isBlank()) error("Claude model is empty")
    }

    override suspend fun translate(text: String): String {
        return translateAll(listOf(text)).single()
    }

    override suspend fun translateAll(texts: List<String>): List<String> =
        TranslationBatcher.translateAll(texts) { batch ->
            translateBatch(batch)
        }

    private suspend fun translateBatch(texts: List<String>): List<String> {
        if (texts.isEmpty()) return emptyList()
        val body = JSONObject()
            .put("model", model)
            .put("max_tokens", 2048)
            .put(
                "system",
                "You are a precise translator. The user sends a JSON array of conversation " +
                    "paragraphs. Translate each element from $sourceLabel to $targetLabel independently " +
                    "while preserving meaning, tone and internal line breaks. Return only a JSON " +
                    "array of translated strings in the same order. Do not explain or add text.",
            )
            .put(
                "messages",
                org.json.JSONArray().put(
                    JSONObject().put(
                        "role",
                        "user",
                    ).put("content", org.json.JSONArray().apply { texts.forEach(::put) }.toString()),
                ),
            )
            .toString()
        val response = postJson(
            endpoint = "https://api.anthropic.com/v1/messages",
            body = body,
            headers = mapOf(
                "x-api-key" to apiKey,
                "anthropic-version" to "2026-10-21",
            ),
            networkRoute = networkRoute,
        )
        val content = JSONObject(response).getJSONArray("content")
        val translated = buildString {
            for (index in 0 until content.length()) {
                val block = content.getJSONObject(index)
                if (block.optString("type") == "text") append(block.optString("text"))
            }
        }.trim()
        if (translated.isBlank()) {
            throw AiResponseFormatException("Claude returned empty translated content")
        }
        return AiResponseParser.parseStringArray(translated, texts.size)
    }

    override fun close() = Unit
}

private suspend fun postJson(
    endpoint: String,
    body: String,
    headers: Map<String, String> = emptyMap(),
    networkRoute: NetworkRoute,
): String = withContext(Dispatchers.IO) {
    val request = Request.Builder()
        .url(endpoint)
        .post(body.toRequestBody(JSON_MEDIA_TYPE))
        .apply { headers.forEach { (name, value) -> addHeader(name, value) } }
        .build()
    networkRoute.client().newCall(request).execute().use { response ->
        val text = response.body?.string().orEmpty()
        if (!response.isSuccessful) {
            throw IllegalStateException("HTTP ${response.code}: ${text.take(500)}")
        }
        text
    }
}

private suspend fun postForm(
    url: String,
    body: String,
    headers: Map<String, String>,
    networkRoute: NetworkRoute,
): String = withContext(Dispatchers.IO) {
    val request = Request.Builder()
        .url(url)
        .post(body.toRequestBody(FORM_MEDIA_TYPE))
        .apply { headers.forEach { (name, value) -> addHeader(name, value) } }
        .build()
    networkRoute.client().newCall(request).execute().use { response ->
        val text = response.body?.string().orEmpty()
        if (!response.isSuccessful) {
            throw IllegalStateException("HTTP ${response.code}: ${text.take(500)}")
        }
        text
    }
}

private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
private val FORM_MEDIA_TYPE = "application/x-www-form-urlencoded; charset=utf-8".toMediaType()

