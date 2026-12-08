package com.claritylab.app.engine

import kotlinx.coroutines.CompletableDeferred

/** Cancellation request observed at safe tile/encoding boundaries. */
class ProcessingCancelledException : Exception("Processing was cancelled by the user.")

/**
 * Thread-safe pause gate used by the sequential image pipeline. A paused gate blocks
 * only between tiles; it never interrupts native NCNN/Vulkan work already in progress.
 */
internal class TilePauseGate {
    private val monitor = Any()
    private var resumeSignal: CompletableDeferred<Unit>? = null
    private var cancelled: Boolean = false

    val isPaused: Boolean
        get() = synchronized(monitor) { resumeSignal != null }

    val isCancelled: Boolean
        get() = synchronized(monitor) { cancelled }

    /** Start a fresh batch and clear any pause/cancellation state left by a prior run. */
    fun reset() {
        val signal = synchronized(monitor) {
            cancelled = false
            val current = resumeSignal
            resumeSignal = null
            current
        }
        signal?.complete(Unit)
    }

    /** Request cooperative cancellation; an active native tile is allowed to return. */
    fun cancel() {
        val signal = synchronized(monitor) {
            cancelled = true
            val current = resumeSignal
            resumeSignal = null
            current
        }
        signal?.complete(Unit)
    }

    fun throwIfCancelled() {
        if (isCancelled) throw ProcessingCancelledException()
    }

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
            val signal = synchronized(monitor) { resumeSignal } ?: break
            signal.await()
        }
        throwIfCancelled()
    }
}
