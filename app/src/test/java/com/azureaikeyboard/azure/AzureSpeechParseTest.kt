package com.azureaikeyboard.azure

import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class AzureSpeechParseTest {

    @Test
    fun success_returnsDisplayText() {
        val json = """{"RecognitionStatus":"Success","DisplayText":"Hello meeting நன்றி"}"""
        assertEquals("Hello meeting நன்றி", AzureSpeechClient.parseRecognition(json))
    }

    @Test
    fun emptyDisplayText_throwsNoSpeech() {
        val json = """{"RecognitionStatus":"Success","DisplayText":"   "}"""
        try {
            AzureSpeechClient.parseRecognition(json)
            fail("expected AzureApiException")
        } catch (e: AzureApiException) {
            assertTrueMessage(e.message, "No speech")
        }
    }

    @Test
    fun noMatch_throws() {
        val json = """{"RecognitionStatus":"NoMatch","DisplayText":""}"""
        try {
            AzureSpeechClient.parseRecognition(json)
            fail("expected AzureApiException")
        } catch (e: AzureApiException) {
            assertTrueMessage(e.message, "NoMatch")
        }
    }

    private fun assertTrueMessage(message: String?, needle: String) {
        assertTrue(message?.contains(needle) == true)
    }

    private fun assertTrue(condition: Boolean) {
        org.junit.Assert.assertTrue(condition)
    }
}
