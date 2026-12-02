package com.azureaikeyboard.azure

import com.azureaikeyboard.data.AzureOpenAiConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class AzureOpenAiClient(
    private val httpClient: OkHttpClient = defaultClient()
) {

    suspend fun fixGrammar(config: AzureOpenAiConfig, text: String): String =
        chat(config, com.azureaikeyboard.provider.AiPrompts.GRAMMAR, text)

    suspend fun formSentence(config: AzureOpenAiConfig, text: String): String =
        chat(config, com.azureaikeyboard.provider.AiPrompts.FORM_SENTENCE, text)

    suspend fun translateTamilToEnglish(config: AzureOpenAiConfig, tamilText: String): String =
        chat(config, com.azureaikeyboard.provider.AiPrompts.TRANSLATE, tamilText)

    /**
     * Converts mixed Tamil/English recognition into conversational Tanglish:
     * Tamil script → everyday Roman Tamil; English words/names stay English.
     * Does not translate meaning or correct grammar.
     */
    suspend fun toTanglish(config: AzureOpenAiConfig, recognizedText: String): String =
        chat(config, com.azureaikeyboard.provider.AiPrompts.TANGLISH, recognizedText)

    /** Lightweight connectivity check used by Settings. */
    suspend fun testConnection(config: AzureOpenAiConfig): String =
        chat(
            config,
            com.azureaikeyboard.provider.AiPrompts.PING_SYSTEM,
            com.azureaikeyboard.provider.AiPrompts.PING_USER
        )

    suspend fun chat(
        config: AzureOpenAiConfig,
        system: String,
        user: String
    ): String = withContext(Dispatchers.IO) {
        require(config.isConfigured) { "Azure OpenAI is not configured" }

        val endpoint = config.endpoint.trimEnd('/')
        val url =
            "$endpoint/openai/deployments/${config.deployment}/chat/completions?api-version=${config.apiVersion}"

        // Do not send temperature — some Azure models (e.g. newer GPT) only allow the default.
        val body = JSONObject()
            .put(
                "messages",
                JSONArray()
                    .put(JSONObject().put("role", "system").put("content", system))
                    .put(JSONObject().put("role", "user").put("content", user))
            )
            .toString()

        val request = Request.Builder()
            .url(url)
            .addHeader("api-key", config.apiKey)
            .addHeader("Content-Type", "application/json")
            .post(body.toRequestBody(JSON_MEDIA))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val responseBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw AzureApiException(
                    "OpenAI HTTP ${response.code}: ${responseBody.take(240)}"
                )
            }
            parseContent(responseBody)
        }
    }

    private fun parseContent(responseBody: String): String {
        val json = JSONObject(responseBody)
        val content = json
            .getJSONArray("choices")
            .getJSONObject(0)
            .getJSONObject("message")
            .getString("content")
            .trim()
        if (content.isBlank()) {
            throw AzureApiException("Empty response from Azure OpenAI")
        }
        return content.trim('"')
    }

    companion object {
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

        private fun defaultClient(): OkHttpClient =
            OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .writeTimeout(60, TimeUnit.SECONDS)
                .build()
    }
}

class AzureApiException(message: String) : Exception(message)
