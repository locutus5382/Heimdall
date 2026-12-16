package com.locutus5382.heimdall.engine

import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Called on the owner's single dispatcher. No worker exists until enable.
 * A new generation waits for the previous transport to release its counters. */
class FpsModuleController(
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val intervalMs: Long = 2000L,
    private val retryMs: Long = 10_000L,
    private val sampleTimeoutMs: Long = 1500L
) {
    private val gate = Mutex()
    private var worker: Job? = null

    fun disable() {
        worker?.cancel()
        worker = null
    }

    fun enable(factory: () -> FrameProvider?, status: (String) -> Unit,
               publish: suspend (FrameEvidence?, Double) -> Unit) {
        launchSession {
            val provider = factory()
            if (provider == null) {
                status("No FPS transport connected")
                return@launchSession
            }
            try {
                runSession({ FrameRoute.Surface }, { provider }, false) { value, mean, _ ->
                    publish(value,mean)
                }
            } catch (failure: Exception) {
                currentCoroutineContext().ensureActive()
                status("FPS paused · " + failure.javaClass.simpleName)
            }
        }
    }

    private fun launchSession(block: suspend () -> Unit) {
        if (worker?.isActive == true) return
        worker = scope.launch(start = CoroutineStart.LAZY) {
            gate.withLock { block() }
        }.also { it.start() }
    }

    fun monitor(select: suspend () -> FrameRoute, create: () -> FrameProvider,
                publish: suspend (FrameEvidence?, Double, String) -> Unit) {
        launchSession {
            while (currentCoroutineContext().isActive) {
                try {
                    runSession(select, create, true, publish)
                    break
                } catch (failure: Exception) {
                    currentCoroutineContext().ensureActive()
                    publish(null, 0.0, "FPS paused · " + failure.javaClass.simpleName + " · retrying")
                    delay(retryMs)
                }
            }
        }
    }

    private inner class Session(private val create: () -> FrameProvider) {
        private var provider: FrameProvider? = null
        private var consecutiveTimeouts = 0
        var waiting = "Waiting for a frame sample"
            private set

        suspend fun release() {
            val old = provider ?: return
            provider = null
            consecutiveTimeouts = 0
            withContext(NonCancellable + io) { old.stop() }
        }

        suspend fun read(): FrameEvidence? {
            var active = provider
            if (active == null) {
                val fresh = create()
                provider = fresh
                val ready = withContext(io) { withTimeoutOrNull(3000) { fresh.start() } }
                check(ready == true) { "Provider unavailable" }
                active = fresh
            }
            val result = withContext(io) { withTimeoutOrNull(sampleTimeoutMs) { Result.success(active.read()) } }
            if (result == null) {
                consecutiveTimeouts++
                if (consecutiveTimeouts >= 3) {
                    release()
                    waiting = "FPS source restarted after repeated timeouts"
                    return null
                }
            } else {
                consecutiveTimeouts = 0
            }
            waiting = when {
                result == null -> "FPS sample timed out"
                active is ForegroundSample -> active.sampleReason
                active is SurfaceFlingerTimestatsProvider -> active.waitReason
                else -> "Waiting for a frame sample"
            }
            return result?.getOrNull()
        }
    }

    private suspend fun runSession(select: suspend () -> FrameRoute, create: () -> FrameProvider,
                                   retry: Boolean, publish: suspend (FrameEvidence?, Double, String) -> Unit) {
        val session = Session(create)
        var last: FrameEvidence? = null
        var ring = FrameRing()
        try {
            while (currentCoroutineContext().isActive) {
                var message = "Waiting for a frame sample"
                var pause = intervalMs
                val sample: FrameEvidence?
                val route = withContext(io) { select() }
                if (route != FrameRoute.Surface) session.release()
                sample = when (route) {
                    is FrameRoute.Wait -> { message = route.reason; null }
                    is FrameRoute.Reported -> route.reading
                    FrameRoute.Surface -> try {
                        session.read().also { if (it == null) message = session.waiting }
                    } catch (failure: Exception) {
                        currentCoroutineContext().ensureActive()
                        if (!retry) throw failure
                        session.release()
                        pause = retryMs
                        message = "FPS unavailable · ${failure.javaClass.simpleName} · retrying"
                        null
                    }
                }
                currentCoroutineContext().ensureActive()
                val prev = last
                if (sample == null || prev == null || sample.app != prev.app ||
                    sample.backend != prev.backend || sample.origin != prev.origin ||
                    sample.timeMs - prev.timeMs !in 1..5000L) ring = FrameRing()
                last = sample
                publish(sample, if (sample == null) 0.0 else ring.add(sample.fps), message)
                delay(pause)
            }
        } finally {
            session.release()
        }
    }
}
