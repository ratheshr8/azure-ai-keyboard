package com.azureaikeyboard.azure

import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType

/**
 * Azure Speech short-audio REST expects WAV PCM with codec + sample-rate parameters.
 * OkHttp rejects unquoted '/' in MediaType parameters, so codecs must be quoted.
 */
object SpeechContentTypes {
    const val WAV_PCM_16KHZ =
        "audio/wav; codecs=\"audio/pcm\"; samplerate=16000"

    fun wavPcm16kMediaType(): MediaType = WAV_PCM_16KHZ.toMediaType()
}
