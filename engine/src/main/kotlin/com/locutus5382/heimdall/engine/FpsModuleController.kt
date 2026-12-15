package com.locutus5382.heimdall.engine

import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Called on the owner's single dispatcher. No worker exists until enable.
 * A new generation waits for the previous transport to release its counters. */
class FpsModuleController(
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val intervalMs: Long = 2000L
) {
    private val gate = Mutex()
    private var worker: Job? = null

    fun disable() {
        worker?.cancel()
        worker = null
    }

    fun enable(factory: () -> FrameProvider?, status: (String) -> Unit,
               publish: suspend (FrameEvidence?, Double) -> Unit) {
        if (worker?.isActive == true) return
        worker = scope.launch(start = CoroutineStart.LAZY) {
            gate.withLock {
                try {
                    val provider = factory()
                    if (provider == null) {
                        status("No FPS transport connected")
                        return@withLock
                    }
                    try {
                        val ready = withContext(io) { withTimeoutOrNull(3000) { provider.start() } }
                        if (ready != true) {
                            status("FPS provider unavailable")
                            return@withLock
                        }
                        var last: FrameEvidence? = null
                        var ring: FrameRing? = null
                        while (isActive) {
                            val value = withContext(io) { withTimeoutOrNull(1500) { provider.read() } }
                            ensureActive()
                            val previous = last
                            if (value == null || previous == null || previous.app != value.app ||
                                previous.backend != value.backend || previous.origin != value.origin ||
                                value.timeMs - previous.timeMs !in 1..5000L) ring = null
                            last = value
                            if (value == null) publish(null, 0.0)
                            else {
                                val window = ring ?: FrameRing().also { ring = it }
                                publish(value, window.add(value.fps))
                            }
                            delay(intervalMs)
                        }
                    } finally {
                        withContext(NonCancellable + io) { provider.stop() }
                    }
                } catch (failure: Exception) {
                    ensureActive()
                    status("FPS paused · " + failure.javaClass.simpleName)
                }
            }
        }.also { it.start() }
    }
}
