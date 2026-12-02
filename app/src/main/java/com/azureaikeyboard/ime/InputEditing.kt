package com.azureaikeyboard.ime

import android.icu.text.BreakIterator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.text.InputType

/**
 * Shared InputConnection helpers for deletion, editor actions, and caps.
 */
object InputEditing {

    private const val LOOKBACK = 64

    /**
     * Deletes the current selection, or one grapheme cluster before the cursor.
     * Falls back to a single Unicode code point when grapheme breaking fails.
     */
    fun deleteBackward(ic: InputConnection): Boolean {
        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) {
            return ic.commitText("", 1)
        }

        val before = ic.getTextBeforeCursor(LOOKBACK, 0)
        if (before.isNullOrEmpty()) {
            return false
        }

        val count = charsToDeleteBefore(before)
        if (count <= 0) return false
        return ic.deleteSurroundingText(count, 0)
    }

    /**
     * UTF-16 length of the last extended grapheme cluster in [before],
     * with a code-point-safe fallback.
     */
    fun charsToDeleteBefore(before: CharSequence): Int {
        if (before.isEmpty()) return 0
        val grapheme = graphemeLengthBefore(before)
        if (grapheme > 0) return grapheme
        return codePointLengthBefore(before)
    }

    private fun graphemeLengthBefore(before: CharSequence): Int {
        return try {
            val iterator = BreakIterator.getCharacterInstance()
            iterator.setText(before.toString())
            val end = before.length
            val start = iterator.preceding(end)
            when {
                start == BreakIterator.DONE -> end
                start < 0 || start >= end -> 0
                else -> end - start
            }
        } catch (_: Throwable) {
            0
        }
    }

    private fun codePointLengthBefore(before: CharSequence): Int {
        return try {
            val end = before.length
            if (end <= 0) return 0
            Character.charCount(Character.codePointBefore(before, end))
        } catch (_: Throwable) {
            1.coerceAtMost(before.length)
        }
    }

    /**
     * True when Enter should insert a newline instead of an editor action.
     */
    fun shouldInsertNewline(info: EditorInfo?): Boolean {
        if (info == null) return true
        val imeOptions = info.imeOptions
        if (imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0) {
            return true
        }
        val inputType = info.inputType
        val klass = inputType and InputType.TYPE_MASK_CLASS
        if (klass == InputType.TYPE_CLASS_TEXT &&
            inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE != 0
        ) {
            return true
        }
        val action = imeOptions and EditorInfo.IME_MASK_ACTION
        return action == EditorInfo.IME_ACTION_NONE ||
            action == EditorInfo.IME_ACTION_UNSPECIFIED
    }

    /**
     * Performs the editor IME action (Search, Next, Done, Send, …) when
     * appropriate; otherwise commits a newline.
     */
    fun performEnter(ic: InputConnection, info: EditorInfo?): Boolean {
        if (shouldInsertNewline(info)) {
            return ic.commitText("\n", 1)
        }
        val action = (info?.imeOptions ?: 0) and EditorInfo.IME_MASK_ACTION
        return when (action) {
            EditorInfo.IME_ACTION_GO,
            EditorInfo.IME_ACTION_SEARCH,
            EditorInfo.IME_ACTION_SEND,
            EditorInfo.IME_ACTION_NEXT,
            EditorInfo.IME_ACTION_DONE,
            EditorInfo.IME_ACTION_PREVIOUS -> ic.performEditorAction(action)
            else -> {
                val custom = info?.actionId ?: 0
                if (custom != 0) {
                    ic.performEditorAction(custom)
                } else {
                    ic.commitText("\n", 1)
                }
            }
        }
    }

    /**
     * Whether the editor wants capitalization at the current cursor.
     */
    fun cursorWantsCaps(ic: InputConnection?, info: EditorInfo?): Boolean {
        if (ic == null) return false
        val reqModes = info?.inputType?.takeIf { it != 0 }
            ?: (InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or
                InputType.TYPE_TEXT_FLAG_CAP_WORDS or
                InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS)
        return try {
            ic.getCursorCapsMode(reqModes) != 0
        } catch (_: Throwable) {
            false
        }
    }
}
