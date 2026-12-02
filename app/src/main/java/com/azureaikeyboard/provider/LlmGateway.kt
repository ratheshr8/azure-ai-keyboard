package com.azureaikeyboard.provider

import com.azureaikeyboard.azure.AzureApiException
import com.azureaikeyboard.azure.AzureOpenAiClient
import com.azureaikeyboard.data.ProviderSettings
import com.azureaikeyboard.data.toAzureOpenAi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/**
 * Routes chat completions to the LLM provider selected in settings.
 */
class LlmGateway(
    private val azure: AzureOpenAiClient = AzureOpenAiClient(),
    private val httpClient: OkHttpClient = HttpClients.default()
) {

    suspend fun fixGrammar(settings: ProviderSettings, text: String): String =
        chat(settings, AiPrompts.GRAMMAR, text)

    suspend fun formSentence(settings: ProviderSettings, text: String): String =
        chat(settings, AiPrompts.FORM_SENTENCE, text)

    suspend fun translateTamilToEnglish(settings: ProviderSettings, tamilText: String): String =
        chat(settings, AiPrompts.TRANSLATE, tamilText)

    suspend fun toTanglish(settings: ProviderSettings, recognizedText: String): String =
        chat(settings, AiPrompts.TANGLISH, recognizedText)

    suspend fun testConnection(settings: ProviderSettings): String =
        chat(settings, AiPrompts.PING_SYSTEM, AiPrompts.PING_USER)

    suspend fun chat(
        settings: ProviderSettings,
        system: String,
        user: String
    ): String {
        if (!settings.llmConfigured()) {
            throw ProviderException(settings.missingLlmHint())
        }
        return try {
            when (settings.llmProvider) {
                LlmProvider.AZURE_OPENAI ->
                    azure.chat(settings.toAzureOpenAi(), system, user)
                LlmProvider.OPENAI ->
                    openAiCompatible(
                        url = "https://api.openai.com/v1/chat/completions",
                        apiKey = settings.openaiApiKey,
                        model = settings.openaiModel,
                        system = system,
                        user = user,
                        extraHeaders = emptyMap()
                    )
                LlmProvider.OPENROUTER ->
                    openAiCompatible(
                        url = "https://openrouter.ai/api/v1/chat/completions",
                        apiKey = settings.openrouterApiKey,
                        model = settings.openrouterModel,
                        system = system,
                        user = user,
                        extraHeaders = mapOf(
                            "HTTP-Referer" to "https://pesukeys.app",
                            "X-Title" to "PesuKeys"
                        )
                    )
                LlmProvider.ANTHROPIC -> anthropic(settings, system, user)
                LlmProvider.GOOGLE_GEMINI -> gemini(settings, system, user)
            }
        } catch (e: AzureApiException) {
            throw ProviderException(e.message ?: "LLM request failed")
        } catch (e: ProviderException) {
            throw e
        } catch (e: Exception) {
            throw ProviderException(e.message ?: "LLM request failed")
        }
    }

    private suspend fun openAiCompatible(
        url: String,
        apiKey: String,
        model: String,
        system: String,
        user: String,
        extraHeaders: Map<String, String>
    ): String = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("model", model)
            .put(
                "messages",
                JSONArray()
                    .put(JSONObject().put("role", "system").put("content", system))
                    .put(JSONObject().put("role", "user").put("content", user))
            )
            .toString()

        val builder = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(body.toRequestBody(JSON_MEDIA))
        extraHeaders.forEach { (k, v) -> builder.addHeader(k, v) }

        httpClient.newCall(builder.build()).execute().use { response ->
            val responseBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw ProviderException("LLM HTTP ${response.code}: ${responseBody.take(240)}")
            }
            parseOpenAiContent(responseBody)
        }
    }

    private suspend fun anthropic(
        settings: ProviderSettings,
        system: String,
        user: String
    ): String = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("model", settings.anthropicModel)
            .put("max_tokens", 1024)
            .put("system", system)
            .put(
                "messages",
                JSONArray().put(
                    JSONObject().put("role", "user").put("content", user)
                )
            )
            .toString()

        val request = Request.Builder()
            .url("https://api.anthropic.com/v1/messages")
            .addHeader("x-api-key", settings.anthropicApiKey)
            .addHeader("anthropic-version", "2023-06-01")
            .addHeader("Content-Type", "application/json")
            .post(body.toRequestBody(JSON_MEDIA))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val responseBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw ProviderException(
                    "Anthropic HTTP ${response.code}: ${responseBody.take(240)}"
                )
            }
            parseAnthropicContent(responseBody)
        }
    }

    private suspend fun gemini(
        settings: ProviderSettings,
        system: String,
        user: String
    ): String = withContext(Dispatchers.IO) {
        val model = settings.geminiModel.trim().ifBlank { ProviderSettings.DEFAULT_GEMINI_MODEL }
        val url =
            "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent" +
                "?key=${settings.geminiApiKey}"

        val body = JSONObject()
            .put(
                "system_instruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", system))
                )
            )
            .put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put(
                            "parts",
                            JSONArray().put(JSONObject().put("text", user))
                        )
                )
            )
            .toString()

        val request = Request.Builder()
            .url(url)
            .addHeader("Content-Type", "application/json")
            .post(body.toRequestBody(JSON_MEDIA))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val responseBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw ProviderException("Gemini HTTP ${response.code}: ${responseBody.take(240)}")
            }
            parseGeminiContent(responseBody)
        }
    }

    companion object {
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

        fun parseOpenAiContent(responseBody: String): String {
            val json = JSONObject(responseBody)
            val content = json
                .getJSONArray("choices")
                .getJSONObject(0)
                .getJSONObject("message")
                .getString("content")
                .trim()
            if (content.isBlank()) throw ProviderException("Empty response from LLM")
            return content.trim('"')
        }

        fun parseAnthropicContent(responseBody: String): String {
            val json = JSONObject(responseBody)
            val content = json.getJSONArray("content")
            val text = buildString {
                for (i in 0 until content.length()) {
                    val part = content.getJSONObject(i)
                    if (part.optString("type") == "text") {
                        append(part.optString("text"))
                    }
                }
            }.trim()
            if (text.isBlank()) throw ProviderException("Empty response from Anthropic")
            return text.trim('"')
        }

        fun parseGeminiContent(responseBody: String): String {
            val json = JSONObject(responseBody)
            val candidates = json.optJSONArray("candidates")
                ?: throw ProviderException("Empty response from Gemini")
            if (candidates.length() == 0) throw ProviderException("Empty response from Gemini")
            val parts = candidates.getJSONObject(0)
                .getJSONObject("content")
                .getJSONArray("parts")
            val text = buildString {
                for (i in 0 until parts.length()) {
                    append(parts.getJSONObject(i).optString("text"))
                }
            }.trim()
            if (text.isBlank()) throw ProviderException("Empty response from Gemini")
            return text.trim('"')
        }
    }
}
