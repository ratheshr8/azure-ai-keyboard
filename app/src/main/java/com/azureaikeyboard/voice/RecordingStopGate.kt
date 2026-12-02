package com.azureaikeyboard.voice

/**
 * Coordinates start/stop for a recording session so a stop that arrives
 * during microphone startup is still honored.
 */
class RecordingStopGate {

    @Volatile
    private var stopRequested = false

    fun reset() {
        stopRequested = false
    }

    fun requestStop() {
        stopRequested = true
    }

    fun isStopRequested(): Boolean = stopRequested

    /** Returns false when stop was already requested before recording could begin. */
    fun tryBegin(): Boolean = !stopRequested
}
