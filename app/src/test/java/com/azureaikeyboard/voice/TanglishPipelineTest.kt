package com.azureaikeyboard.voice

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class TanglishPipelineTest {

    @Test
    fun englishOnly_skipsTransliteration() = runBlocking {
        val input = "Please send me the file tomorrow"
        var called = false
        val out = TanglishPipeline.fromRecognition(input) {
            called = true
            "SHOULD_NOT_RUN"
        }
        assertFalse(called)
        assertEquals("Please send me the file tomorrow", out)
    }

    @Test
    fun mixedScript_transliteratesTamilKeepsEnglish() = runBlocking {
        val input = "நாளைக்கு meeting முடிஞ்சதும் call பண்ணு"
        val out = TanglishPipeline.fromRecognition(input) {
            "Naalaikku meeting mudinjadhum call pannu."
        }
        assertEquals("Naalaikku meeting mudinjadhum call pannu.", out)
    }

    @Test
    fun acceptance_priyaFileExample() = runBlocking {
        val input = "Zoom call முடிஞ்சதும் Priya கிட்ட file அனுப்பு"
        val out = TanglishPipeline.fromRecognition(input) {
            "Zoom call mudinjadhum Priya kitta file anuppu."
        }
        assertEquals("Zoom call mudinjadhum Priya kitta file anuppu.", out)
        assertTrue(TanglishText.containsTamilScript(input))
        assertFalse(TanglishText.containsTamilScript(out))
    }

    @Test
    fun emptyRecognition_throws() = runBlocking {
        try {
            TanglishPipeline.fromRecognition("   ") { it }
            fail("expected EmptySpeechException")
        } catch (_: EmptySpeechException) {
            // expected
        }
    }

    @Test
    fun nullRecognition_throws() = runBlocking {
        try {
            TanglishPipeline.fromRecognition(null) { it }
            fail("expected EmptySpeechException")
        } catch (_: EmptySpeechException) {
            // expected
        }
    }

    @Test
    fun sanitize_stripsWrappingQuotesAndSpaces() {
        assertEquals(
            "Naalaikku meeting mudinjadhum call pannu.",
            TanglishText.sanitizeOutput("  \"Naalaikku meeting mudinjadhum call pannu.\"  ")
        )
    }
}
