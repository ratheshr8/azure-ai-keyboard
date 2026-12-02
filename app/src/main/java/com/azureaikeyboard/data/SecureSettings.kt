package com.azureaikeyboard.data

import android.content.Context
import android.content.SharedPreferences
import com.azureaikeyboard.provider.LlmProvider
import com.azureaikeyboard.provider.SpeechProvider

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

    fun getProviderSettings(): ProviderSettings = ProviderSettings(
        llmProvider = LlmProvider.fromId(prefs.getString(KEY_LLM_PROVIDER, null)),
        speechProvider = SpeechProvider.fromId(prefs.getString(KEY_SPEECH_PROVIDER, null)),
        azureEndpoint = normalizeEndpoint(prefs.getString(KEY_ENDPOINT, "").orEmpty()),
        azureApiKey = prefs.getString(KEY_API_KEY, "")?.trim().orEmpty(),
        azureDeployment = prefs.getString(KEY_DEPLOYMENT, "")?.trim().orEmpty(),
        azureApiVersion = prefs.getString(KEY_API_VERSION, DEFAULT_API_VERSION)?.trim()
            .orEmpty()
            .ifBlank { DEFAULT_API_VERSION },
        openaiApiKey = prefs.getString(KEY_OPENAI_API_KEY, "")?.trim().orEmpty(),
        openaiModel = prefs.getString(KEY_OPENAI_MODEL, ProviderSettings.DEFAULT_OPENAI_MODEL)
            ?.trim().orEmpty().ifBlank { ProviderSettings.DEFAULT_OPENAI_MODEL },
        openrouterApiKey = prefs.getString(KEY_OPENROUTER_API_KEY, "")?.trim().orEmpty(),
        openrouterModel = prefs.getString(
            KEY_OPENROUTER_MODEL,
            ProviderSettings.DEFAULT_OPENROUTER_MODEL
        )?.trim().orEmpty().ifBlank { ProviderSettings.DEFAULT_OPENROUTER_MODEL },
        anthropicApiKey = prefs.getString(KEY_ANTHROPIC_API_KEY, "")?.trim().orEmpty(),
        anthropicModel = prefs.getString(
            KEY_ANTHROPIC_MODEL,
            ProviderSettings.DEFAULT_ANTHROPIC_MODEL
        )?.trim().orEmpty().ifBlank { ProviderSettings.DEFAULT_ANTHROPIC_MODEL },
        geminiApiKey = prefs.getString(KEY_GEMINI_API_KEY, "")?.trim().orEmpty(),
        geminiModel = prefs.getString(KEY_GEMINI_MODEL, ProviderSettings.DEFAULT_GEMINI_MODEL)
            ?.trim().orEmpty().ifBlank { ProviderSettings.DEFAULT_GEMINI_MODEL },
        azureSpeechRegion = prefs.getString(KEY_SPEECH_REGION, "")?.trim().orEmpty(),
        azureSpeechKey = prefs.getString(KEY_SPEECH_KEY, "")?.trim().orEmpty(),
        whisperApiKey = prefs.getString(KEY_WHISPER_API_KEY, "")?.trim().orEmpty()
    )

    /** @deprecated Prefer [getProviderSettings]. */
    fun getOpenAiConfig(): AzureOpenAiConfig = getProviderSettings().toAzureOpenAi()

    /** @deprecated Prefer [getProviderSettings]. */
    fun getSpeechConfig(): AzureSpeechConfig = getProviderSettings().toAzureSpeech()

    fun save(settings: ProviderSettings) {
        prefs.edit()
            .putString(KEY_LLM_PROVIDER, settings.llmProvider.id)
            .putString(KEY_SPEECH_PROVIDER, settings.speechProvider.id)
            .putString(KEY_ENDPOINT, normalizeEndpoint(settings.azureEndpoint))
            .putString(KEY_API_KEY, settings.azureApiKey.trim())
            .putString(KEY_DEPLOYMENT, settings.azureDeployment.trim())
            .putString(
                KEY_API_VERSION,
                settings.azureApiVersion.trim().ifBlank { DEFAULT_API_VERSION }
            )
            .putString(KEY_OPENAI_API_KEY, settings.openaiApiKey.trim())
            .putString(
                KEY_OPENAI_MODEL,
                settings.openaiModel.trim().ifBlank { ProviderSettings.DEFAULT_OPENAI_MODEL }
            )
            .putString(KEY_OPENROUTER_API_KEY, settings.openrouterApiKey.trim())
            .putString(
                KEY_OPENROUTER_MODEL,
                settings.openrouterModel.trim()
                    .ifBlank { ProviderSettings.DEFAULT_OPENROUTER_MODEL }
            )
            .putString(KEY_ANTHROPIC_API_KEY, settings.anthropicApiKey.trim())
            .putString(
                KEY_ANTHROPIC_MODEL,
                settings.anthropicModel.trim()
                    .ifBlank { ProviderSettings.DEFAULT_ANTHROPIC_MODEL }
            )
            .putString(KEY_GEMINI_API_KEY, settings.geminiApiKey.trim())
            .putString(
                KEY_GEMINI_MODEL,
                settings.geminiModel.trim().ifBlank { ProviderSettings.DEFAULT_GEMINI_MODEL }
            )
            .putString(KEY_SPEECH_REGION, settings.azureSpeechRegion.trim())
            .putString(KEY_SPEECH_KEY, settings.azureSpeechKey.trim())
            .putString(KEY_WHISPER_API_KEY, settings.whisperApiKey.trim())
            .commit()
    }

    /** Legacy save used by older call sites. */
    fun save(openAi: AzureOpenAiConfig, speech: AzureSpeechConfig) {
        val current = getProviderSettings()
        save(
            current.copy(
                azureEndpoint = openAi.endpoint,
                azureApiKey = openAi.apiKey,
                azureDeployment = openAi.deployment,
                azureApiVersion = openAi.apiVersion,
                azureSpeechRegion = speech.region,
                azureSpeechKey = speech.subscriptionKey
            )
        )
    }

    companion object {
        private const val PREFS_NAME = "pesukeys_prefs"
        private const val KEY_LLM_PROVIDER = "llm_provider"
        private const val KEY_SPEECH_PROVIDER = "speech_provider"
        private const val KEY_ENDPOINT = "openai_endpoint"
        private const val KEY_API_KEY = "openai_api_key"
        private const val KEY_DEPLOYMENT = "openai_deployment"
        private const val KEY_API_VERSION = "openai_api_version"
        private const val KEY_OPENAI_API_KEY = "openai_direct_api_key"
        private const val KEY_OPENAI_MODEL = "openai_direct_model"
        private const val KEY_OPENROUTER_API_KEY = "openrouter_api_key"
        private const val KEY_OPENROUTER_MODEL = "openrouter_model"
        private const val KEY_ANTHROPIC_API_KEY = "anthropic_api_key"
        private const val KEY_ANTHROPIC_MODEL = "anthropic_model"
        private const val KEY_GEMINI_API_KEY = "gemini_api_key"
        private const val KEY_GEMINI_MODEL = "gemini_model"
        private const val KEY_SPEECH_REGION = "speech_region"
        private const val KEY_SPEECH_KEY = "speech_key"
        private const val KEY_WHISPER_API_KEY = "whisper_api_key"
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

fun ProviderSettings.toAzureOpenAi(): AzureOpenAiConfig = AzureOpenAiConfig(
    endpoint = azureEndpoint,
    apiKey = azureApiKey,
    deployment = azureDeployment,
    apiVersion = azureApiVersion
)

fun ProviderSettings.toAzureSpeech(): AzureSpeechConfig = AzureSpeechConfig(
    region = azureSpeechRegion,
    subscriptionKey = azureSpeechKey
)
