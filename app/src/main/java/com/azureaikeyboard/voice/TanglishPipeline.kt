package com.azureaikeyboard.voice

/**
 * Pure Tanglish post-recognition pipeline (no network).
 * English-only recognition is returned as-is; Tamil script goes through [transliterate].
 */
object TanglishPipeline {

    suspend fun fromRecognition(
        recognized: String?,
        transliterate: suspend (String) -> String
    ): String {
        if (!TanglishText.isUsableSpeech(recognized)) {
            throw EmptySpeechException()
        }
        val trimmed = recognized!!.trim()
        if (!TanglishText.needsTransliteration(trimmed)) {
            return TanglishText.sanitizeOutput(trimmed)
        }
        val converted = transliterate(trimmed)
        val usable = TanglishText.sanitizeOutput(converted)
        if (!TanglishText.isUsableSpeech(usable)) {
            throw EmptySpeechException()
        }
        return usable
    }
}

class EmptySpeechException : Exception("No speech detected")
