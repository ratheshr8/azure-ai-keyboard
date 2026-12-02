package com.azureaikeyboard.data

import com.azureaikeyboard.provider.LlmProvider
import com.azureaikeyboard.provider.SpeechProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderSettingsTest {

    @Test
    fun azureConfigured_requiresEndpointKeyDeployment() {
        val incomplete = ProviderSettings(
            llmProvider = LlmProvider.AZURE_OPENAI,
            azureEndpoint = "https://ex.openai.azure.com",
            azureApiKey = "key"
        )
        assertFalse(incomplete.llmConfigured())

        val ok = incomplete.copy(azureDeployment = "gpt")
        assertTrue(ok.llmConfigured())
    }

    @Test
    fun openaiAndWhisper_shareKey() {
        val settings = ProviderSettings(
            llmProvider = LlmProvider.OPENAI,
            speechProvider = SpeechProvider.OPENAI_WHISPER,
            openaiApiKey = "sk-test"
        )
        assertTrue(settings.llmConfigured())
        assertTrue(settings.speechConfigured())
        assertEquals("sk-test", settings.whisperKey())
    }

    @Test
    fun whisperOverride_preferred() {
        val settings = ProviderSettings(
            speechProvider = SpeechProvider.OPENAI_WHISPER,
            openaiApiKey = "sk-main",
            whisperApiKey = "sk-whisper"
        )
        assertEquals("sk-whisper", settings.whisperKey())
    }

    @Test
    fun openrouterAnthropicGemini_needApiKey() {
        assertFalse(ProviderSettings(llmProvider = LlmProvider.OPENROUTER).llmConfigured())
        assertTrue(
            ProviderSettings(
                llmProvider = LlmProvider.OPENROUTER,
                openrouterApiKey = "or-key"
            ).llmConfigured()
        )
        assertTrue(
            ProviderSettings(
                llmProvider = LlmProvider.ANTHROPIC,
                anthropicApiKey = "ant-key"
            ).llmConfigured()
        )
        assertTrue(
            ProviderSettings(
                llmProvider = LlmProvider.GOOGLE_GEMINI,
                geminiApiKey = "gem-key"
            ).llmConfigured()
        )
    }

    @Test
    fun providerFromId_defaultsSafely() {
        assertEquals(LlmProvider.AZURE_OPENAI, LlmProvider.fromId(null))
        assertEquals(LlmProvider.OPENAI, LlmProvider.fromId("openai"))
        assertEquals(SpeechProvider.AZURE_SPEECH, SpeechProvider.fromId("nope"))
        assertEquals(SpeechProvider.OPENAI_WHISPER, SpeechProvider.fromId("openai_whisper"))
    }
}
