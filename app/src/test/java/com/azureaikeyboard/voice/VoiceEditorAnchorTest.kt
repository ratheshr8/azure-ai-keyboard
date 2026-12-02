package com.azureaikeyboard.voice

import android.text.InputType
import android.view.inputmethod.EditorInfo
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceEditorAnchorTest {

    @Test
    fun passwordFields_areBlocked() {
        val password = EditorInfo().apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val webPassword = EditorInfo().apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
        }
        val visible = EditorInfo().apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        }
        val numberPin = EditorInfo().apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        }
        val normal = EditorInfo().apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_NORMAL
        }

        assertTrue(VoiceEditorAnchor.isPasswordField(password))
        assertTrue(VoiceEditorAnchor.isPasswordField(webPassword))
        assertTrue(VoiceEditorAnchor.isPasswordField(visible))
        assertTrue(VoiceEditorAnchor.isPasswordField(numberPin))
        assertFalse(VoiceEditorAnchor.isPasswordField(normal))
        assertFalse(VoiceEditorAnchor.isPasswordField(null))
    }

    @Test
    fun anchorEquality_detectsCursorDrift() {
        val a = VoiceEditorAnchor(
            fieldId = 10,
            packageName = "app",
            inputType = 1,
            selStart = 2,
            selEnd = 2,
            textBefore = "ab",
            textAfter = "cd",
            selectedText = ""
        )
        val moved = a.copy(textBefore = "abX")
        assertFalse(a == moved)
        assertTrue(a.copy() == a)
    }
}
