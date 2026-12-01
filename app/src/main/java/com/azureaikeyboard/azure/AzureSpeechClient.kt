package com.azureaikeyboard.azure

import com.azureaikeyboard.data.AzureSpeechConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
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
     * Recognizes Tamil speech from a 16-bit mono PCM WAV byte array.
     */
    suspend fun recognizeTamil(
        config: AzureSpeechConfig,
        wavBytes: ByteArray
    ): String = withContext(Dispatchers.IO) {
        require(config.isConfigured) { "Azure Speech is not configured" }
        require(wavBytes.isNotEmpty()) { "Audio is empty" }

        val url =
            "https://${config.region}.stt.speech.microsoft.com/speech/recognition/conversation/cognitiveservices/v1" +
                "?language=ta-IN&format=simple"

        val request = Request.Builder()
            .url(url)
            .addHeader("Ocp-Apim-Subscription-Key", config.subscriptionKey)
            .addHeader("Accept", "application/json")
            .addHeader(
                "Content-Type",
                "audio/wav; codecs=audio/pcm; samplerate=16000"
            )
            .post(wavBytes.toRequestBody(WAV_MEDIA))
            .build()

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

    private fun parseRecognition(responseBody: String): String {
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

    companion object {
        // Keep this simple — OkHttp MediaType rejects unquoted '/' in parameter values
        // (e.g. codecs=audio/pcm), which caused NoClassDefFoundError on Settings open.
        private val WAV_MEDIA = "audio/wav".toMediaType()

        private fun defaultClient(): OkHttpClient =
            OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .writeTimeout(60, TimeUnit.SECONDS)
                .build()
    }
}
