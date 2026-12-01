package com.locutus5382.heimdall.engine

/**
 * Suppress repeated START taps while an Android foreground-Service launch
 * is awaiting an observable recorder-state transition.
 *
 * The overlay may receive multiple unchanged READY snapshots between the
 * first dispatch and Service acknowledgement. These must not clear the gate.
 * Unlike a permanent boolean, an unanswered launch is retriable after a
 * bounded interval. Does not own or change the recorder engine.
 */
class HudStartRetryGate(private val retryWindowMs: Long = 5_000L) {
    init { require(retryWindowMs >= 1L) }

    private var lastAttemptMs: Long? = null

    /** All timestamps are monotonic elapsedRealtime milliseconds. */
    fun acquire(nowElapsedMs: Long): Boolean {
        val now = nowElapsedMs.coerceAtLeast(0L)
        val prev = lastAttemptMs
        if (prev != null && now >= prev &&
            now - prev < retryWindowMs) return false
        lastAttemptMs = now
        return true
    }

    /** Reset on observed RECORDING or synchronous launch rejection. */
    fun reset() { lastAttemptMs = null }
}
