package com.azureaikeyboard.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceSessionControllerTest {

    private fun sampleAnchor(fieldId: Int = 1) = VoiceEditorAnchor(
        fieldId = fieldId,
        packageName = "com.example",
        inputType = 1,
        selStart = 3,
        selEnd = 3,
        textBefore = "Hi ",
        textAfter = "",
        selectedText = ""
    )

    @Test
    fun cancel_marksGenerationCancelled_andClearsSession() {
        val controller = VoiceSessionController()
        val session = controller.start(VoiceMode.TANGLISH, sampleAnchor())
        assertTrue(controller.isActive)
        assertEquals(VoicePhase.LISTENING, controller.currentPhase)

        controller.cancel()
        assertFalse(controller.isActive)
        assertEquals(VoicePhase.IDLE, controller.currentPhase)
        assertTrue(controller.isCancelled(session.generation))
        assertFalse(controller.isGenerationCurrent(session.generation))
    }

    @Test
    fun staleEditor_stillValidFalse() {
        val controller = VoiceSessionController()
        val session = controller.start(VoiceMode.TAMIL_TO_EN, sampleAnchor())
        controller.markTranscribing(session.generation)

        assertFalse(
            controller.stillValid(
                generation = session.generation,
                anchorStillMatches = false,
                keyboardVisible = true
            )
        )
        assertFalse(
            controller.stillValid(
                generation = session.generation,
                anchorStillMatches = true,
                keyboardVisible = false
            )
        )
        assertTrue(
            controller.stillValid(
                generation = session.generation,
                anchorStillMatches = true,
                keyboardVisible = true
            )
        )
    }

    @Test
    fun cancelledSession_rejectsLaterInsert() {
        val controller = VoiceSessionController()
        val session = controller.start(VoiceMode.TANGLISH, sampleAnchor())
        controller.cancel()

        assertFalse(
            controller.stillValid(
                generation = session.generation,
                anchorStillMatches = true,
                keyboardVisible = true
            )
        )
    }

    @Test
    fun editorInvalidated_cancelsActiveSession() {
        val controller = VoiceSessionController()
        controller.start(VoiceMode.TANGLISH, sampleAnchor())
        assertTrue(controller.onEditorInvalidated())
        assertFalse(controller.isActive)
        assertFalse(controller.onEditorInvalidated())
    }

    @Test
    fun newSession_replacesPreviousGeneration() {
        val controller = VoiceSessionController()
        val first = controller.start(VoiceMode.TAMIL_TO_EN, sampleAnchor(1))
        val second = controller.start(VoiceMode.TANGLISH, sampleAnchor(2))
        assertFalse(controller.isGenerationCurrent(first.generation))
        assertTrue(controller.isGenerationCurrent(second.generation))
        assertEquals(VoiceMode.TANGLISH, controller.currentSession?.mode)
    }
}
