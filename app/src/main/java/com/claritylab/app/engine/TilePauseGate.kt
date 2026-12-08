package com.claritylab.app.engine

import kotlinx.coroutines.CompletableDeferred

/**
 * Thread-safe pause gate used by the sequential image pipeline. A paused gate blocks
 * only between tiles; it never interrupts native NCNN/Vulkan work already in progress.
 */
internal class TilePauseGate {
    private val monitor = Any()
    private var resumeSignal: CompletableDeferred<Unit>? = null

    val isPaused: Boolean
        get() = synchronized(monitor) { resumeSignal != null }

    fun pause() {
        synchronized(monitor) {
            if (resumeSignal == null) resumeSignal = CompletableDeferred()
        }
    }

    fun resume() {
        val signal = synchronized(monitor) {
            val current = resumeSignal
            resumeSignal = null
            current
        }
        signal?.complete(Unit)
    }

    suspend fun awaitIfPaused() {
        while (true) {
            val signal = synchronized(monitor) { resumeSignal } ?: return
            signal.await()
        }
    }
}
