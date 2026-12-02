package com.azureaikeyboard.data

import com.azureaikeyboard.provider.LlmProvider
import com.azureaikeyboard.provider.SpeechProvider

data class ProviderSettings(
    val llmProvider: LlmProvider = LlmProvider.AZURE_OPENAI,
    val speechProvider: SpeechProvider = SpeechProvider.AZURE_SPEECH,
    // Azure OpenAI
    val azureEndpoint: String = "",
    val azureApiKey: String = "",
    val azureDeployment: String = "",
    val azureApiVersion: String = SecureSettings.DEFAULT_API_VERSION,
    // OpenAI / OpenRouter (chat + optional Whisper)
    val openaiApiKey: String = "",
    val openaiModel: String = DEFAULT_OPENAI_MODEL,
    val openrouterApiKey: String = "",
    val openrouterModel: String = DEFAULT_OPENROUTER_MODEL,
    // Anthropic
    val anthropicApiKey: String = "",
    val anthropicModel: String = DEFAULT_ANTHROPIC_MODEL,
    // Google Gemini
    val geminiApiKey: String = "",
    val geminiModel: String = DEFAULT_GEMINI_MODEL,
    // Azure Speech
    val azureSpeechRegion: String = "",
    val azureSpeechKey: String = "",
    // Whisper can reuse openaiApiKey; optional override
    val whisperApiKey: String = ""
) {
    fun llmConfigured(): Boolean = when (llmProvider) {
        LlmProvider.AZURE_OPENAI ->
            azureEndpoint.isNotBlank() && azureApiKey.isNotBlank() && azureDeployment.isNotBlank()
        LlmProvider.OPENAI -> openaiApiKey.isNotBlank()
        LlmProvider.OPENROUTER -> openrouterApiKey.isNotBlank()
        LlmProvider.ANTHROPIC -> anthropicApiKey.isNotBlank()
        LlmProvider.GOOGLE_GEMINI -> geminiApiKey.isNotBlank()
    }

    fun speechConfigured(): Boolean = when (speechProvider) {
        SpeechProvider.AZURE_SPEECH ->
            azureSpeechRegion.isNotBlank() && azureSpeechKey.isNotBlank()
        SpeechProvider.OPENAI_WHISPER ->
            whisperApiKey.ifBlank { openaiApiKey }.isNotBlank()
    }

    fun whisperKey(): String = whisperApiKey.ifBlank { openaiApiKey }

    fun missingLlmHint(): String = when (llmProvider) {
        LlmProvider.AZURE_OPENAI -> "Fill Azure endpoint, API key, and deployment"
        LlmProvider.OPENAI -> "Fill OpenAI API key"
        LlmProvider.OPENROUTER -> "Fill OpenRouter API key"
        LlmProvider.ANTHROPIC -> "Fill Anthropic API key"
        LlmProvider.GOOGLE_GEMINI -> "Fill Google Gemini API key"
    }

    fun missingSpeechHint(): String = when (speechProvider) {
        SpeechProvider.AZURE_SPEECH -> "Fill Azure Speech region and key"
        SpeechProvider.OPENAI_WHISPER -> "Fill OpenAI API key (or Whisper key)"
    }

    companion object {
        const val DEFAULT_OPENAI_MODEL = "gpt-4o-mini"
        const val DEFAULT_OPENROUTER_MODEL = "openai/gpt-4o-mini"
        const val DEFAULT_ANTHROPIC_MODEL = "claude-3-5-haiku-latest"
        const val DEFAULT_GEMINI_MODEL = "gemini-2.0-flash"
    }
}
