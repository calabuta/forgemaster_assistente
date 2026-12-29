package com.joaodegrandi.forgemasterassistente.overlay

import java.util.concurrent.atomic.AtomicReference

/** Allows exactly one projected frame to be processed for each accepted bubble action. */
class SingleCaptureGate {
    private val state = AtomicReference(State.IDLE)

    fun reserve(): Boolean = state.compareAndSet(State.IDLE, State.WAITING)

    fun markReady(): Boolean = state.compareAndSet(State.WAITING, State.READY)

    fun consumeFrame(): Boolean = state.compareAndSet(State.READY, State.PROCESSING)

    fun complete() {
        state.set(State.IDLE)
    }

    fun reset() {
        state.set(State.IDLE)
    }

    fun isBusy(): Boolean = state.get() != State.IDLE

    private enum class State { IDLE, WAITING, READY, PROCESSING }
}
