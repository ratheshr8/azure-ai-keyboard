package com.azureaikeyboard.provider

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class LlmGatewayParseTest {

    @Test
    fun parseOpenAiContent_readsMessage() {
        val body = """
            {"choices":[{"message":{"role":"assistant","content":"Hello there"}}]}
        """.trimIndent()
        assertEquals("Hello there", LlmGateway.parseOpenAiContent(body))
    }

    @Test
    fun parseOpenAiContent_stripsWrappingQuotes() {
        val body = """
            {"choices":[{"message":{"content":"\"Quoted\""}}]}
        """.trimIndent()
        assertEquals("Quoted", LlmGateway.parseOpenAiContent(body))
    }

    @Test
    fun parseAnthropicContent_joinsTextBlocks() {
        val body = """
            {"content":[{"type":"text","text":"Part A "},{"type":"text","text":"Part B"}]}
        """.trimIndent()
        assertEquals("Part A Part B", LlmGateway.parseAnthropicContent(body))
    }

    @Test
    fun parseGeminiContent_readsParts() {
        val body = """
            {"candidates":[{"content":{"parts":[{"text":"Gemini ok"}]}}]}
        """.trimIndent()
        assertEquals("Gemini ok", LlmGateway.parseGeminiContent(body))
    }

    @Test
    fun parseOpenAiContent_emptyThrows() {
        val body = """{"choices":[{"message":{"content":"   "}}]}"""
        assertThrows(ProviderException::class.java) {
            LlmGateway.parseOpenAiContent(body)
        }
    }
}
