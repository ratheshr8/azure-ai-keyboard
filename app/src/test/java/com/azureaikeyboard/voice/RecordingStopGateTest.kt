package com.azureaikeyboard.voice

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordingStopGateTest {

    @Test
    fun stopDuringStartup_tryBeginFails() {
        val gate = RecordingStopGate()
        gate.reset()
        gate.requestStop()
        assertFalse(gate.tryBegin())
        assertTrue(gate.isStopRequested())
    }

    @Test
    fun normalStart_thenStop() {
        val gate = RecordingStopGate()
        gate.reset()
        assertTrue(gate.tryBegin())
        assertFalse(gate.isStopRequested())
        gate.requestStop()
        assertTrue(gate.isStopRequested())
    }

    @Test
    fun reset_clearsPriorStop() {
        val gate = RecordingStopGate()
        gate.requestStop()
        gate.reset()
        assertFalse(gate.isStopRequested())
        assertTrue(gate.tryBegin())
    }
}
