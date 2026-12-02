package com.azureaikeyboard.voice

import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.text.InputType

/**
 * Snapshot of the editor session and cursor/selection when voice recording starts.
 * Pending results must only insert when this snapshot still matches.
 */
data class VoiceEditorAnchor(
    val fieldId: Int,
    val packageName: String?,
    val inputType: Int,
    val selStart: Int,
    val selEnd: Int,
    val textBefore: String,
    val textAfter: String,
    val selectedText: String
) {
    fun matches(info: EditorInfo?, ic: InputConnection?): Boolean {
        if (info == null || ic == null) return false
        if (info.fieldId != fieldId) return false
        if ((info.packageName ?: "") != (packageName ?: "")) return false
        if (info.inputType != inputType) return false

        val before = ic.getTextBeforeCursor(LOOKBACK, 0)?.toString() ?: return false
        val after = ic.getTextAfterCursor(LOOKBACK, 0)?.toString() ?: return false
        val selected = ic.getSelectedText(0)?.toString().orEmpty()

        if (before != textBefore || after != textAfter) return false
        if (selected != selectedText) return false
        return true
    }

    companion object {
        private const val LOOKBACK = 128

        fun capture(info: EditorInfo?, ic: InputConnection?): VoiceEditorAnchor? {
            if (info == null || ic == null) return null
            val before = ic.getTextBeforeCursor(LOOKBACK, 0)?.toString() ?: ""
            val after = ic.getTextAfterCursor(LOOKBACK, 0)?.toString() ?: ""
            val selected = ic.getSelectedText(0)?.toString().orEmpty()
            // Approximate selection indices from surrounding text when ExtractedText is unavailable.
            val selStart = before.length
            val selEnd = before.length + selected.length
            return VoiceEditorAnchor(
                fieldId = info.fieldId,
                packageName = info.packageName,
                inputType = info.inputType,
                selStart = selStart,
                selEnd = selEnd,
                textBefore = before,
                textAfter = after,
                selectedText = selected
            )
        }

        fun isPasswordField(info: EditorInfo?): Boolean {
            if (info == null) return false
            val inputType = info.inputType
            val klass = inputType and InputType.TYPE_MASK_CLASS
            val variation = inputType and InputType.TYPE_MASK_VARIATION
            return when (klass) {
                InputType.TYPE_CLASS_TEXT ->
                    variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                        variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
                        variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                InputType.TYPE_CLASS_NUMBER ->
                    variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
                else -> false
            }
        }
    }
}

enum class VoiceMode {
    TAMIL_TO_EN,
    TANGLISH
}

enum class VoicePhase {
    IDLE,
    LISTENING,
    TRANSCRIBING
}
