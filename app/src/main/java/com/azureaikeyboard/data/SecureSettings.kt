package com.azureaikeyboard.data

import android.content.Context
import android.content.SharedPreferences

data class AzureOpenAiConfig(
    val endpoint: String,
    val apiKey: String,
    val deployment: String,
    val apiVersion: String
) {
    val isConfigured: Boolean
        get() = endpoint.isNotBlank() && apiKey.isNotBlank() && deployment.isNotBlank()
}

data class AzureSpeechConfig(
    val region: String,
    val subscriptionKey: String
) {
    val isConfigured: Boolean
        get() = region.isNotBlank() && subscriptionKey.isNotBlank()
}

/**
 * Local settings store. Uses plain SharedPreferences to avoid Keystore /
 * EncryptedSharedPreferences crashes seen on some devices when opening Settings.
 */
class SecureSettings(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getOpenAiConfig(): AzureOpenAiConfig = AzureOpenAiConfig(
        endpoint = normalizeEndpoint(prefs.getString(KEY_ENDPOINT, "").orEmpty()),
        apiKey = prefs.getString(KEY_API_KEY, "")?.trim().orEmpty(),
        deployment = prefs.getString(KEY_DEPLOYMENT, "")?.trim().orEmpty(),
        apiVersion = prefs.getString(KEY_API_VERSION, DEFAULT_API_VERSION)?.trim()
            .orEmpty()
            .ifBlank { DEFAULT_API_VERSION }
    )

    fun getSpeechConfig(): AzureSpeechConfig = AzureSpeechConfig(
        region = prefs.getString(KEY_SPEECH_REGION, "")?.trim().orEmpty(),
        subscriptionKey = prefs.getString(KEY_SPEECH_KEY, "")?.trim().orEmpty()
    )

    fun save(
        openAi: AzureOpenAiConfig,
        speech: AzureSpeechConfig
    ) {
        prefs.edit()
            .putString(KEY_ENDPOINT, normalizeEndpoint(openAi.endpoint))
            .putString(KEY_API_KEY, openAi.apiKey.trim())
            .putString(KEY_DEPLOYMENT, openAi.deployment.trim())
            .putString(
                KEY_API_VERSION,
                openAi.apiVersion.trim().ifBlank { DEFAULT_API_VERSION }
            )
            .putString(KEY_SPEECH_REGION, speech.region.trim())
            .putString(KEY_SPEECH_KEY, speech.subscriptionKey.trim())
            .commit()
    }

    companion object {
        private const val PREFS_NAME = "azure_ai_keyboard_prefs"
        private const val KEY_ENDPOINT = "openai_endpoint"
        private const val KEY_API_KEY = "openai_api_key"
        private const val KEY_DEPLOYMENT = "openai_deployment"
        private const val KEY_API_VERSION = "openai_api_version"
        private const val KEY_SPEECH_REGION = "speech_region"
        private const val KEY_SPEECH_KEY = "speech_key"
        const val DEFAULT_API_VERSION = "2024-08-01-preview"

        fun normalizeEndpoint(raw: String): String {
            var endpoint = raw.trim()
            while (endpoint.endsWith('/')) {
                endpoint = endpoint.dropLast(1)
            }
            val suffixes = listOf("/openai/v1", "/openai")
            for (suffix in suffixes) {
                if (endpoint.endsWith(suffix, ignoreCase = true)) {
                    endpoint = endpoint.dropLast(suffix.length)
                    while (endpoint.endsWith('/')) {
                        endpoint = endpoint.dropLast(1)
                    }
                }
            }
            return endpoint
        }
    }
}
