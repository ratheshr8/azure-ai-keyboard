package com.azureaikeyboard.voice

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext

/**
 * Records mono 16 kHz 16-bit PCM and returns a complete WAV file in memory.
 */
class WavAudioRecorder {

    @Volatile
    private var recording = false

    fun stop() {
        recording = false
    }

    suspend fun recordUntilStopped(maxDurationMs: Long = 15_000L): ByteArray =
        withContext(Dispatchers.IO) {
            val sampleRate = SAMPLE_RATE
            val channelConfig = AudioFormat.CHANNEL_IN_MONO
            val audioFormat = AudioFormat.ENCODING_PCM_16BIT
            val minBuf = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat)
            require(minBuf > 0) { "AudioRecord not available on this device" }

            val recorder = AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                sampleRate,
                channelConfig,
                audioFormat,
                minBuf * 2
            )

            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder.release()
                throw IllegalStateException("Failed to initialize microphone")
            }

            val pcm = ByteArrayOutputStream()
            val buffer = ByteArray(minBuf)
            recording = true
            val startedAt = System.currentTimeMillis()

            try {
                recorder.startRecording()
                while (recording && coroutineContext.isActive) {
                    if (System.currentTimeMillis() - startedAt >= maxDurationMs) {
                        break
                    }
                    val read = recorder.read(buffer, 0, buffer.size)
                    if (read > 0) {
                        pcm.write(buffer, 0, read)
                    } else if (read < 0) {
                        break
                    }
                }
            } finally {
                recording = false
                runCatching {
                    recorder.stop()
                }
                recorder.release()
            }

            val pcmBytes = pcm.toByteArray()
            if (pcmBytes.isEmpty()) {
                throw IllegalStateException("No audio captured")
            }
            wrapPcmAsWav(pcmBytes, sampleRate)
        }

    private fun wrapPcmAsWav(pcm: ByteArray, sampleRate: Int): ByteArray {
        val channels = 1
        val bitsPerSample = 16
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val totalDataLen = pcm.size + 36
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)

        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(totalDataLen)
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16) // PCM chunk size
        header.putShort(1) // audio format PCM
        header.putShort(channels.toShort())
        header.putInt(sampleRate)
        header.putInt(byteRate)
        header.putShort((channels * bitsPerSample / 8).toShort())
        header.putShort(bitsPerSample.toShort())
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(pcm.size)

        val out = ByteArrayOutputStream(44 + pcm.size)
        out.write(header.array())
        out.write(pcm)
        return out.toByteArray()
    }

    companion object {
        const val SAMPLE_RATE = 16_000
    }
}
