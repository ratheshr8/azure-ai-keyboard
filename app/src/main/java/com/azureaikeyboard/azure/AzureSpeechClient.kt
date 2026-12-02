package com.azureaikeyboard.azure

import com.azureaikeyboard.data.AzureSpeechConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class AzureSpeechClient(
    private val httpClient: OkHttpClient = defaultClient()
) {

    /**
     * Validates Speech key + region by requesting an auth token (no microphone needed).
     */
    suspend fun testConnection(config: AzureSpeechConfig): Unit = withContext(Dispatchers.IO) {
        require(config.isConfigured) { "Azure Speech is not configured" }

        val url = "https://${config.region}.api.cognitive.microsoft.com/sts/v1.0/issueToken"
        val request = Request.Builder()
            .url(url)
            .addHeader("Ocp-Apim-Subscription-Key", config.subscriptionKey)
            .post(ByteArray(0).toRequestBody(null))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful || body.isBlank()) {
                throw AzureApiException(
                    "Speech HTTP ${response.code}: ${body.take(240).ifBlank { "invalid key or region" }}"
                )
            }
        }
    }

    /**
     * Recognizes speech with Azure short-audio REST using [language] (BCP-47).
     *
     * ta-IN is used for both Tamil→EN and Tanglish. Azure utterance-level LID does not
     * reliably switch languages mid-sentence; Tanglish relies on ta-IN (which often keeps
     * clear English words in Latin script) plus OpenAI Roman-Tamil conversion for Tamil script.
     */
    suspend fun recognize(
        config: AzureSpeechConfig,
        wavBytes: ByteArray,
        language: String = "ta-IN"
    ): String = withContext(Dispatchers.IO) {
        require(config.isConfigured) { "Azure Speech is not configured" }
        require(wavBytes.isNotEmpty()) { "Audio is empty" }

        val url =
            "https://${config.region}.stt.speech.microsoft.com/speech/recognition/conversation/cognitiveservices/v1" +
                "?language=$language&format=simple"

        val body = wavBytes.toRequestBody(SpeechContentTypes.wavPcm16kMediaType())
        val request = Request.Builder()
            .url(url)
            .addHeader("Ocp-Apim-Subscription-Key", config.subscriptionKey)
            .addHeader("Accept", "application/json")
            // Content-Type comes from the RequestBody so OkHttp preserves codec + sample-rate.
            .post(body)
            .build()

        // Sanity: ensure the wire MediaType still carries Azure's required parameters.
        check(
            body.contentType()?.toString()?.contains("audio/wav", ignoreCase = true) == true &&
                body.contentType()?.toString()?.contains("samplerate=16000") == true
        ) {
            "WAV Content-Type missing Azure PCM parameters: ${body.contentType()}"
        }

        httpClient.newCall(request).execute().use { response ->
            val responseBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw AzureApiException(
                    "Speech HTTP ${response.code}: ${responseBody.take(240)}"
                )
            }
            parseRecognition(responseBody)
        }
    }

    /** @deprecated Prefer [recognize]; kept for call-site clarity. */
    suspend fun recognizeTamil(
        config: AzureSpeechConfig,
        wavBytes: ByteArray
    ): String = recognize(config, wavBytes, language = "ta-IN")

    companion object {
        fun parseRecognition(responseBody: String): String {
            val json = JSONObject(responseBody)
            val status = json.optString("RecognitionStatus")
            if (status != "Success") {
                throw AzureApiException("Speech recognition status: $status")
            }
            val displayText = json.optString("DisplayText").trim()
            if (displayText.isBlank()) {
                throw AzureApiException("No speech detected")
            }
            return displayText
        }

        private fun defaultClient(): OkHttpClient =
            OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .writeTimeout(60, TimeUnit.SECONDS)
                .build()
    }
}
