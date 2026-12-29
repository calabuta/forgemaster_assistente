package com.joaodegrandi.forgemasterassistente.overlay

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SingleCaptureGateTest {
    @Test
    fun blocksDoubleTapImmediatelyBeforeCaptureDelayExpires() {
        val gate = SingleCaptureGate()

        assertTrue(gate.reserve())
        assertFalse(gate.reserve())
        assertTrue(gate.isBusy())
    }

    @Test
    fun ignoresFramesBeforeReadyAndConsumesExactlyOneFrame() {
        val gate = SingleCaptureGate()
        assertTrue(gate.reserve())
        assertFalse(gate.consumeFrame())
        assertTrue(gate.markReady())
        assertTrue(gate.consumeFrame())
        assertFalse(gate.consumeFrame())
        assertFalse(gate.reserve())
    }

    @Test
    fun acceptsANewRequestOnlyAfterProcessingCompletes() {
        val gate = SingleCaptureGate()
        gate.reserve()
        gate.markReady()
        gate.consumeFrame()

        gate.complete()

        assertFalse(gate.isBusy())
        assertTrue(gate.reserve())
    }

    @Test
    fun resetRecoversGateWhenServiceStopsMidCapture() {
        val gate = SingleCaptureGate()
        gate.reserve()
        gate.reset()
        assertTrue(gate.reserve())
    }
}
