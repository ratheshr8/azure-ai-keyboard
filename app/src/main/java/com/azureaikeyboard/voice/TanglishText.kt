package com.azureaikeyboard.voice

/**
 * Helpers for Tanglish (Roman Tamil + English) dictation post-processing.
 */
object TanglishText {

    private val TAMIL_SCRIPT = '\u0B80'..'\u0BFF'

    fun containsTamilScript(text: CharSequence): Boolean =
        text.any { it in TAMIL_SCRIPT }

    /**
     * English-only (or already-Roman) recognition can be inserted as-is.
     * Mixed or Tamil-script text needs Tanglish transliteration.
     */
    fun needsTransliteration(recognized: String): Boolean =
        containsTamilScript(recognized)

    /**
     * Light cleanup of model output: strip wrapping quotes, collapse spaces,
     * keep wording otherwise untouched.
     */
    fun sanitizeOutput(raw: String): String {
        var text = raw.trim()
        if (text.length >= 2) {
            val quoted =
                (text.startsWith('"') && text.endsWith('"')) ||
                    (text.startsWith('“') && text.endsWith('”')) ||
                    (text.startsWith('\'') && text.endsWith('\''))
            if (quoted) {
                text = text.substring(1, text.length - 1).trim()
            }
        }
        text = text.replace(Regex("\\s+"), " ").trim()
        return text
    }

    fun isUsableSpeech(text: String?): Boolean =
        !text.isNullOrBlank() && text.trim().length >= 1
}
