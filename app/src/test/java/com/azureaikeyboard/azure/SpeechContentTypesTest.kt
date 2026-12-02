package com.azureaikeyboard.azure

import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechContentTypesTest {

    @Test
    fun wavMediaType_preservesCodecAndSampleRate() {
        val media = SpeechContentTypes.wavPcm16kMediaType()
        val body = ByteArray(4).toRequestBody(media)
        val type = body.contentType()?.toString().orEmpty()
        assertTrue("missing audio/wav in $type", type.contains("audio/wav"))
        assertTrue("missing audio/pcm in $type", type.contains("audio/pcm"))
        assertTrue("missing samplerate in $type", type.contains("samplerate=16000"))
    }
}
