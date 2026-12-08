package com.claritylab.app.engine

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TilePauseGateTest {
    @Test
    fun pausedGateWaitsUntilExplicitResume() = runBlocking {
        val gate = TilePauseGate()
        gate.pause()
        val entered = CompletableDeferred<Unit>()
        var continued = false

        val job = launch {
            entered.complete(Unit)
            gate.awaitIfPaused()
            continued = true
        }

        entered.await()
        yield()
        assertFalse(continued)
        assertTrue(gate.isPaused)

        gate.resume()
        job.join()
        assertTrue(continued)
        assertFalse(gate.isPaused)
    }

    @Test
    fun resumeBeforePauseIsHarmlessAndRepeatedPauseIsIdempotent() = runBlocking {
        val gate = TilePauseGate()
        gate.resume()
        gate.pause()
        gate.pause()
        assertTrue(gate.isPaused)
        gate.resume()
        gate.resume()
        gate.awaitIfPaused()
        assertFalse(gate.isPaused)
    }
    @Test
    fun cancelRequestUnblocksPausedGateAndIsObserved() = runBlocking {
        val gate = TilePauseGate()
        gate.pause()
        var cancellationObserved = false
        val waiter = launch {
            try {
                gate.awaitIfPaused()
            } catch (_: ProcessingCancelledException) {
                cancellationObserved = true
            }
        }
        yield()
        gate.cancel()
        waiter.join()
        assertTrue(cancellationObserved)
        assertTrue(gate.isCancelled)
        assertFalse(gate.isPaused)
        try {
            gate.throwIfCancelled()
            throw AssertionError("Expected cooperative cancellation")
        } catch (_: ProcessingCancelledException) {
            // Expected: cancellation is surfaced at the next safe boundary.
        }
        gate.reset()
        gate.throwIfCancelled()
        assertFalse(gate.isCancelled)
    }

}

