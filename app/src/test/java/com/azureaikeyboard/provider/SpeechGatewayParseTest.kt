package com.azureaikeyboard.provider

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class SpeechGatewayParseTest {

    @Test
    fun parseWhisperContent_readsText() {
        assertEquals(
            "vanakkam",
            SpeechGateway.parseWhisperContent("""{"text":" vanakkam "}""")
        )
    }

    @Test
    fun parseWhisperContent_emptyThrows() {
        assertThrows(ProviderException::class.java) {
            SpeechGateway.parseWhisperContent("""{"text":""}""")
        }
    }

    @Test
    fun whisperLanguageHint_mapsTamil() {
        assertEquals("ta", SpeechGateway.whisperLanguageHint("ta-IN"))
        assertEquals("en", SpeechGateway.whisperLanguageHint("en-US"))
        assertNull(SpeechGateway.whisperLanguageHint("xx-YY"))
    }
}
