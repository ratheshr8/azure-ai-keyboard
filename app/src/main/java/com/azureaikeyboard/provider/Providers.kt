package com.azureaikeyboard.provider

enum class LlmProvider(val id: String, val label: String) {
    AZURE_OPENAI("azure_openai", "Azure OpenAI"),
    OPENAI("openai", "OpenAI"),
    ANTHROPIC("anthropic", "Anthropic"),
    GOOGLE_GEMINI("google_gemini", "Google Gemini"),
    OPENROUTER("openrouter", "OpenRouter");

    companion object {
        fun fromId(raw: String?): LlmProvider =
            entries.firstOrNull { it.id == raw } ?: AZURE_OPENAI
    }
}

enum class SpeechProvider(val id: String, val label: String) {
    AZURE_SPEECH("azure_speech", "Azure Speech"),
    OPENAI_WHISPER("openai_whisper", "OpenAI Whisper");

    companion object {
        fun fromId(raw: String?): SpeechProvider =
            entries.firstOrNull { it.id == raw } ?: AZURE_SPEECH
    }
}

class ProviderException(message: String) : Exception(message)
