package com.azureaikeyboard.provider

import com.azureaikeyboard.azure.AzureApiException
import com.azureaikeyboard.azure.AzureSpeechClient
import com.azureaikeyboard.data.ProviderSettings
import com.azureaikeyboard.data.toAzureSpeech
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

/**
 * Routes speech-to-text to Azure Speech or OpenAI Whisper.
 */
class SpeechGateway(
    private val azure: AzureSpeechClient = AzureSpeechClient(),
    private val httpClient: OkHttpClient = HttpClients.default()
) {

    suspend fun testConnection(settings: ProviderSettings) {
        if (!settings.speechConfigured()) {
            throw ProviderException(settings.missingSpeechHint())
        }
        try {
            when (settings.speechProvider) {
                SpeechProvider.AZURE_SPEECH ->
                    azure.testConnection(settings.toAzureSpeech())
                SpeechProvider.OPENAI_WHISPER ->
                    // Whisper has no lightweight auth endpoint; validate key via models list.
                    whisperAuthCheck(settings.whisperKey())
            }
        } catch (e: AzureApiException) {
            throw ProviderException(e.message ?: "Speech request failed")
        } catch (e: ProviderException) {
            throw e
        } catch (e: Exception) {
            throw ProviderException(e.message ?: "Speech request failed")
        }
    }

    /**
     * Recognizes speech. [language] is BCP-47 for Azure (e.g. ta-IN) and mapped to an
     * ISO-639-1 hint for Whisper when possible.
     */
    suspend fun recognize(
        settings: ProviderSettings,
        wavBytes: ByteArray,
        language: String = "ta-IN"
    ): String {
        if (!settings.speechConfigured()) {
            throw ProviderException(settings.missingSpeechHint())
        }
        require(wavBytes.isNotEmpty()) { "Audio is empty" }
        return try {
            when (settings.speechProvider) {
                SpeechProvider.AZURE_SPEECH ->
                    azure.recognize(settings.toAzureSpeech(), wavBytes, language)
                SpeechProvider.OPENAI_WHISPER ->
                    whisperTranscribe(settings.whisperKey(), wavBytes, language)
            }
        } catch (e: AzureApiException) {
            throw ProviderException(e.message ?: "Speech recognition failed")
        } catch (e: ProviderException) {
            throw e
        } catch (e: Exception) {
            throw ProviderException(e.message ?: "Speech recognition failed")
        }
    }

    private suspend fun whisperAuthCheck(apiKey: String): Unit = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("https://api.openai.com/v1/models")
            .addHeader("Authorization", "Bearer $apiKey")
            .get()
            .build()
        httpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw ProviderException("Whisper key HTTP ${response.code}: ${body.take(240)}")
            }
        }
    }

    private suspend fun whisperTranscribe(
        apiKey: String,
        wavBytes: ByteArray,
        language: String
    ): String = withContext(Dispatchers.IO) {
        val wavBody = wavBytes.toRequestBody(WAV_MEDIA)
        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("file", "audio.wav", wavBody)
            .addFormDataPart("model", "whisper-1")
            .apply {
                whisperLanguageHint(language)?.let { addFormDataPart("language", it) }
            }
            .build()

        val request = Request.Builder()
            .url("https://api.openai.com/v1/audio/transcriptions")
            .addHeader("Authorization", "Bearer $apiKey")
            .post(multipart)
            .build()

        httpClient.newCall(request).execute().use { response ->
            val responseBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw ProviderException("Whisper HTTP ${response.code}: ${responseBody.take(240)}")
            }
            parseWhisperContent(responseBody)
        }
    }

    companion object {
        private val WAV_MEDIA = "audio/wav".toMediaType()

        fun whisperLanguageHint(bcp47: String): String? {
            val primary = bcp47.trim().substringBefore('-').lowercase()
            return when (primary) {
                "ta" -> "ta"
                "en" -> "en"
                "hi" -> "hi"
                else -> null
            }
        }

        fun parseWhisperContent(responseBody: String): String {
            val json = JSONObject(responseBody)
            val text = json.optString("text").trim()
            if (text.isBlank()) {
                throw ProviderException("No speech detected")
            }
            return text
        }
    }
}
