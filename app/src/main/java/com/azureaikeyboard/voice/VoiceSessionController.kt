package com.azureaikeyboard.voice

/**
 * Tracks an in-flight voice dictation session for cancel / stale-editor discard.
 * Pure state machine — no Android framework types beyond what callers pass in.
 */
class VoiceSessionController {

    data class Session(
        val mode: VoiceMode,
        val anchor: VoiceEditorAnchor,
        val generation: Long
    )

    private var generationCounter = 0L
    private var session: Session? = null
    private var phase: VoicePhase = VoicePhase.IDLE
    private var cancelledGeneration: Long? = null

    val currentPhase: VoicePhase get() = phase
    val currentSession: Session? get() = session
    val isActive: Boolean get() = phase != VoicePhase.IDLE && session != null

    fun start(mode: VoiceMode, anchor: VoiceEditorAnchor): Session {
        generationCounter += 1
        val started = Session(mode, anchor, generationCounter)
        session = started
        phase = VoicePhase.LISTENING
        cancelledGeneration = null
        return started
    }

    fun markTranscribing(generation: Long): Boolean {
        val current = session ?: return false
        if (current.generation != generation) return false
        if (cancelledGeneration == generation) return false
        phase = VoicePhase.TRANSCRIBING
        return true
    }

    fun cancel(): Long? {
        val gen = session?.generation
        if (gen != null) {
            cancelledGeneration = gen
        }
        clear()
        return gen
    }

    fun isCancelled(generation: Long): Boolean =
        cancelledGeneration == generation

    fun isGenerationCurrent(generation: Long): Boolean {
        if (cancelledGeneration == generation) return false
        return session?.generation == generation
    }

    /**
     * Returns false when the editor moved and the pending result must be discarded.
     */
    fun stillValid(
        generation: Long,
        anchorStillMatches: Boolean,
        keyboardVisible: Boolean
    ): Boolean {
        if (!isGenerationCurrent(generation)) return false
        if (!keyboardVisible) return false
        if (!anchorStillMatches) return false
        return true
    }

    fun complete(generation: Long) {
        if (session?.generation == generation) {
            clear()
        }
    }

    fun clear() {
        session = null
        phase = VoicePhase.IDLE
    }

    fun onEditorInvalidated(): Boolean {
        if (!isActive) return false
        cancel()
        return true
    }
}
