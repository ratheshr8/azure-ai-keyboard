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

    suspend fun fixGrammar(config: AzureOpenAiConfig, text: String): String {
        return chat(
            config = config,
            system = PROMPT_GRAMMAR,
            user = text
        )
    }

    suspend fun formSentence(config: AzureOpenAiConfig, text: String): String {
        return chat(
            config = config,
            system = PROMPT_FORM_SENTENCE,
            user = text
        )
    }

    suspend fun translateTamilToEnglish(config: AzureOpenAiConfig, tamilText: String): String {
        return chat(
            config = config,
            system = PROMPT_TRANSLATE,
            user = tamilText
        )
    }

    /**
     * Converts mixed Tamil/English recognition into conversational Tanglish:
     * Tamil script → everyday Roman Tamil; English words/names stay English.
     * Does not translate meaning or correct grammar.
     */
    suspend fun toTanglish(config: AzureOpenAiConfig, recognizedText: String): String {
        return chat(
            config = config,
            system = PROMPT_TANGLISH,
            user = recognizedText
        )
    }

    /** Lightweight connectivity check used by Settings. */
    suspend fun testConnection(config: AzureOpenAiConfig): String {
        return chat(
            config = config,
            system = "Reply with exactly: OK",
            user = "ping"
        )
    }

    private suspend fun chat(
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

        private const val PROMPT_GRAMMAR =
            "You correct English grammar and spelling. Keep the original meaning and tone. " +
                "Return only the corrected text with no quotes or explanation."

        private const val PROMPT_FORM_SENTENCE =
            "Turn the user's rough notes or fragments into one clear, natural English sentence. " +
                "Keep the meaning. Return only that sentence with no quotes or explanation."

        private const val PROMPT_TRANSLATE =
            "The user message is Tamil text (possibly from speech recognition). " +
                "Translate it into fluent natural English. Return only the English translation " +
                "with no quotes or explanation."

        private const val PROMPT_TANGLISH =
            "You convert speech-recognition text into conversational Tanglish for typing. " +
                "Rules: (1) Write any Tamil-script words in everyday Roman Tamil (common spellings OK). " +
                "(2) Keep English words, names, numbers, slang, and Latin-script tokens exactly as English. " +
                "(3) Preserve the speaker's wording, tone, word order, and slang — do not translate " +
                "Tamil meaning into English and do not fix grammar. (4) If the input is already " +
                "English-only, return it unchanged. (5) Return only the final typed text with no " +
                "quotes or explanation.\n" +
                "Examples:\n" +
                "நாளைக்கு meeting முடிஞ்சதும் call பண்ணு → Naalaikku meeting mudinjadhum call pannu.\n" +
                "Zoom call முடிஞ்சதும் Priya கிட்ட file அனுப்பு → Zoom call mudinjadhum Priya kitta file anuppu.\n" +
                "Please send me the file tomorrow → Please send me the file tomorrow."

        private fun defaultClient(): OkHttpClient =
            OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .writeTimeout(60, TimeUnit.SECONDS)
                .build()
    }
}

class AzureApiException(message: String) : Exception(message)
