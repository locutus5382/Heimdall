package com.locutus5382.heimdall.engine

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class NativeRecorderEngineTest {
    private class FakeStore : RecordingPersistence {
        var active: Long? = null
        var nextId = 7L
        var writes = 0L
        var stopCalls = 0
        var finishes = 0
        var failStop = false
        var failFinish = false
        var stopDurable = false
        override suspend fun unresolvedSessionId() = active
        override suspend fun recoverPendingStop(): Long? {
            val id = active ?: return null
            if (!stopDurable) return null
            return if (finish(id)) id else null
        }
        override suspend fun begin(): Long {
            check(active == null)
            val id = nextId++
            active = id
            return id
        }
        override suspend fun append(sessionId: Long, sample: DeviceSample): Boolean {
            check(active == sessionId)
            writes++
            return true
        }
        override suspend fun persistStop(sessionId: Long): Boolean {
            stopCalls++
            if (failStop || active != sessionId) return false
            stopDurable = true
            return true
        }
        override suspend fun finish(sessionId: Long): Boolean {
            if (failFinish || !stopDurable || active != sessionId) return false
            finishes++
            active = null
            return true
        }
        override suspend fun sampleCount(sessionId: Long) = writes
    }
    private class FakeSource : DeviceSampleSource {
        var calls = 0
        var fail = false
        var transientFailures = 0
        override suspend fun read(): DeviceSample {
            calls++
            if (fail || calls <= transientFailures) throw IllegalStateException("no sensor")
            return DeviceSample(1L, 17.0, 60, 31.0, 2200, 1600, null)
        }
    }
    private suspend fun await(predicate: () -> Boolean) {
        withTimeout(2_000) { while (!predicate()) delay(5) }
    }

    @Test fun delayedHudStopCannotEndTheNextSession() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val store = FakeStore()
            val engine = NativeRecorderEngine(FakeSource(), store, scope, 1_000)
            assertTrue(engine.start())
            val first = (engine.status.value as RecorderStatus.Recording).sessionId
            assertTrue(engine.stop(first))
            assertTrue(engine.start())
            val second = (engine.status.value as RecorderStatus.Recording).sessionId
            assertNotEquals(first, second)
            assertFalse(engine.stop(first))
            assertEquals(1, store.stopCalls)
            assertEquals(second, (engine.status.value as RecorderStatus.Recording).sessionId)
            assertTrue(engine.stop(second))
            assertEquals(2, store.finishes)
        } finally { scope.cancel() }
    }

    @Test fun startSavesRealSamplesAndStopFinalizesSameId() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val store = FakeStore()
            val e = NativeRecorderEngine(FakeSource(), store, scope, 1_000)
            assertTrue(e.start())
            await { store.writes > 0 }
            assertFalse(e.start())
            val id = (e.status.value as RecorderStatus.Recording).sessionId
            assertTrue(e.stop())
            assertEquals(id, (e.status.value as RecorderStatus.Finished).sessionId)
            assertEquals(1, store.finishes)
            assertNull(store.active)
            val after = store.writes
            delay(35)
            assertEquals(after, store.writes)
        } finally { scope.cancel() }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun actualEngineTickIsObservedWithoutSecondSensorRead() = runTest {
        val monitor = RecorderOverheadMonitor()
        val sensor = FakeSource()
        val store = FakeStore()
        val engine = NativeRecorderEngine(sensor, store, backgroundScope,
            intervalMs = 2_000L,
            monotonicNowMs = { testScheduler.currentTime },
            overhead = monitor,
            processCpuNowMs = { null })
        assertTrue(engine.start())
        runCurrent()
        assertEquals(1, sensor.calls)
        assertEquals(1L, store.writes)
        val first = requireNotNull(monitor.snapshot())
        assertEquals(1L, first.ticks)
        assertEquals(0L, first.failedReads)
        assertEquals(0L, first.failedAppends)
        assertNull(first.processCpuWindowMs)
        advanceTimeBy(2_000L)
        runCurrent()
        assertEquals(2, sensor.calls)
        assertEquals(2L, store.writes)
        assertEquals(2L, monitor.snapshot()!!.ticks)
        assertTrue(engine.stop())
        assertTrue(monitor.snapshot()!!.completed)
        assertEquals(7L, monitor.snapshot()!!.sessionId)
        assertEquals(2L, monitor.snapshot()!!.ticks)
        assertEquals(1, store.finishes)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun overheadErrorsNeverTerminateRecorderOrHideDurableStop() = runTest {
        val buggyObserver = object : RecorderOverheadSink {
            var ticks = 0
            override fun begin(sessionId: Long, intervalMs: Long) {
                throw IllegalStateException("OBSERVER_UNAVAILABLE")
            }
            override fun tick(
                sessionId: Long, readMs: Long, appendMs: Long, totalMs: Long,
                deadlineLatenessMs: Long, missedDeadlines: Long,
                processCpuDeltaMs: Long?,
            ) {
                ticks++
                error("OBSERVER_UNAVAILABLE")
            }
            override fun end(sessionId: Long) {
                error("OBSERVER_UNAVAILABLE")
            }
        }
        val store = FakeStore()
        val engine = NativeRecorderEngine(FakeSource(), store, backgroundScope,
            intervalMs = 2_000L,
            monotonicNowMs = { testScheduler.currentTime },
            overhead = buggyObserver)
        assertTrue(engine.start())
        runCurrent()
        assertEquals(1, buggyObserver.ticks)
        assertEquals(1L, store.writes)
        assertTrue(engine.stop())
        assertNull(store.active)
        assertEquals(1, store.finishes)
    }

    @Test fun unresolvedOriginalSessionBlocksReplacementStart() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val store = FakeStore().apply { active = 82L }
            val e = NativeRecorderEngine(FakeSource(), store, scope)
            assertFalse(e.start())
            assertEquals("UNFINISHED_SESSION",
                (e.status.value as RecorderStatus.NeedsAttention).code)
            assertEquals(82L, store.active)
            assertEquals(7L, store.nextId)
        } finally { scope.cancel() }
    }

    @Test fun failedStopNeverFinalizesBeforeDurableIntent() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val store = FakeStore().apply { failStop = true }
            val e = NativeRecorderEngine(FakeSource(), store, scope)
            assertTrue(e.start())
            await { store.writes > 0 }
            assertFalse(e.stop())
            assertEquals(0, store.finishes)
            assertEquals(7L, store.active)
            assertEquals("STOP_NOT_DURABLE",
                (e.status.value as RecorderStatus.NeedsAttention).code)
            store.failStop = false
            assertTrue(e.stop())
            assertEquals(1, store.finishes)
        } finally { scope.cancel() }
    }

    @Test fun failedFinalizationCanRetryWithoutNewSession() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val store = FakeStore().apply { failFinish = true }
            val e = NativeRecorderEngine(FakeSource(), store, scope)
            assertTrue(e.start())
            await { store.writes > 0 }
            assertFalse(e.stop())
            assertEquals("FINALIZATION_FAILED",
                (e.status.value as RecorderStatus.NeedsAttention).code)
            assertEquals(7L, store.active)
            store.failFinish = false
            assertTrue(e.stop())
            assertNull(store.active)
            assertEquals(1, store.finishes)
            assertEquals(8L, store.nextId)
        } finally { scope.cancel() }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun sensorFailureStopsSamplerWithoutClearingSession() = runTest {
        // A permanently failing source must cross the *elapsed-time* outage
        // budget, not a hardcoded number of 250 ms retries. Virtual time keeps
        // this test fast, repeatable and independent of CI runner load.
        val store = FakeStore()
        val e = NativeRecorderEngine(
            FakeSource().apply { fail = true },
            store, backgroundScope,
            monotonicNowMs = { testScheduler.currentTime }
        )
        assertTrue(e.start())
        runCurrent()
        advanceTimeBy(25_000L)
        runCurrent()
        assertTrue("A 25-second outage must remain recoverable",
            e.status.value is RecorderStatus.Recording)
        advanceTimeBy(10_000L)
        runCurrent()
        assertEquals("SAMPLE_IO_FAILED",
            (e.status.value as RecorderStatus.NeedsAttention).code)
        assertEquals(7L, store.active)
        assertEquals(0, store.finishes)
        assertTrue(e.stop())
        assertNull(store.active)
    }

    @Test fun intermittentSensorFailuresRecoverWithoutReplacingSession() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val store = FakeStore()
            val e = NativeRecorderEngine(
                FakeSource().apply { transientFailures = 3 }, store, scope,
                intervalMs = 1_000L, retryDelayMs = 60L
            )
            assertTrue(e.start())
            await { store.writes > 0 }
            val active = e.status.value as RecorderStatus.Recording
            assertEquals(7L, active.sessionId)
            assertEquals(1L, active.persistedSamples)
            assertTrue(e.stop())
            assertNull(store.active)
            assertEquals(1, store.finishes)
        } finally { scope.cancel() }
    }

    @Test fun recoverableNoSessionErrorCanRetryStart() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val store = FakeStore()
            val e = NativeRecorderEngine(FakeSource(), store, scope, 1_000L)
            e.reportStartFailure("FOREGROUND_NOT_ALLOWED")
            assertEquals(null, (e.status.value as RecorderStatus.NeedsAttention).sessionId)
            assertTrue(e.start())
            await { store.writes > 0L }
            assertTrue(e.stop())
            assertEquals(1, store.finishes)
        } finally { scope.cancel() }
    }

    @Test fun serviceDestructionRetainsUnfinishedRowAndStopsSampling() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val store = FakeStore()
            val e = NativeRecorderEngine(FakeSource(), store, scope)
            assertTrue(e.start())
            await { store.writes > 0 }
            e.shutdownForServiceDeath()
            assertEquals("SERVICE_INTERRUPTED",
                (e.status.value as RecorderStatus.NeedsAttention).code)
            assertEquals(7L, store.active)
            assertEquals(0, store.finishes)
            val after = store.writes
            delay(35)
            assertEquals(after, store.writes)
        } finally { scope.cancel() }
    }

    @Test fun restartRecoversDurableStopForOriginalSession() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val store = FakeStore().apply {
                active = 82L
                stopDurable = true
                writes = 12L
            }
            val engine = NativeRecorderEngine(FakeSource(), store, scope)
            val restored = engine.inspectExisting() as RecorderStatus.Finished
            assertEquals(82L, restored.sessionId)
            assertEquals(12L, restored.samples)
            assertNull(store.active)
            assertEquals(1, store.finishes)
            assertEquals(7L, store.nextId) // A replacement session was not created.
        } finally { scope.cancel() }
    }

    @Test fun restartWithoutStopRetainsOriginalUntilUserStops() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val store = FakeStore().apply { active = 82L }
            val engine = NativeRecorderEngine(FakeSource(), store, scope)
            val status = engine.inspectExisting() as RecorderStatus.NeedsAttention
            assertEquals(82L, status.sessionId)
            assertEquals("UNFINISHED_SESSION", status.code)
            assertFalse(engine.start())
            assertEquals(82L, store.active)
            assertTrue(engine.stop())
            assertEquals(82L, (engine.status.value as RecorderStatus.Finished).sessionId)
            assertEquals(7L, store.nextId)
        } finally { scope.cancel() }
    }

    @Test fun failedAutomaticFinalizationPreservesEvidenceForManualStopRetry() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val store = FakeStore().apply {
                active = 82L
                stopDurable = true
                failFinish = true
            }
            val engine = NativeRecorderEngine(FakeSource(), store, scope)
            assertTrue(engine.inspectExisting() is RecorderStatus.NeedsAttention)
            assertEquals(82L, store.active)
            assertEquals(0, store.finishes)
            store.failFinish = false
            assertTrue(engine.stop())
            assertNull(store.active)
            assertEquals(1, store.finishes)
        } finally { scope.cancel() }
    }


    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun tenSecondSensorOutageRecoversWithoutReplacingSession() = runTest {
        val store = FakeStore()
        val source = object : DeviceSampleSource {
            override suspend fun read(): DeviceSample {
                if (testScheduler.currentTime < 10_000L) {
                    error("TEMPORARY_SENSOR_UNAVAILABLE")
                }
                return DeviceSample(1L, 17.0, 60, 31.0, 2200L, 1600L, null)
            }
        }
        val engine = NativeRecorderEngine(
            source, store, backgroundScope,
            intervalMs = 1_000L,
            maximumFailureDurationMs = 30_000L,
            monotonicNowMs = { testScheduler.currentTime }
        )
        assertTrue(engine.start())
        runCurrent()
        advanceTimeBy(13_000L)
        runCurrent()
        val recording = engine.status.value as RecorderStatus.Recording
        assertEquals(7L, recording.sessionId)
        assertTrue("Recorder must resume appending after a 10 s outage", store.writes > 0L)
        assertEquals(7L, store.active)
        assertEquals(0, store.finishes)
        assertTrue(engine.stop())
        assertEquals(1, store.finishes)
        assertNull(store.active)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun continuousSixtySecondSensorOutageDoesNotSilentlyFinalize() = runTest {
        val store = FakeStore()
        val source = object : DeviceSampleSource {
            override suspend fun read(): DeviceSample =
                error("PERSISTENT_SENSOR_UNAVAILABLE")
        }
        val engine = NativeRecorderEngine(
            source, store, backgroundScope,
            intervalMs = 1_000L,
            maximumFailureDurationMs = 30_000L,
            monotonicNowMs = { testScheduler.currentTime }
        )
        assertTrue(engine.start())
        runCurrent()
        advanceTimeBy(25_000L)
        runCurrent()
        assertTrue("25 s outage must still be recoverable",
            engine.status.value is RecorderStatus.Recording)
        advanceTimeBy(35_000L)
        runCurrent()
        val state = engine.status.value as RecorderStatus.NeedsAttention
        assertEquals(7L, state.sessionId)
        assertEquals("SAMPLE_IO_FAILED", state.code)
        assertEquals(7L, store.active)
        assertEquals(0, store.finishes)
        assertEquals(0L, store.writes)
        assertTrue("User STOP must still finalize original evidence row", engine.stop())
        assertNull(store.active)
        assertEquals(1, store.finishes)
    }


    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun stopDuringBlockedHardwarePreparationPreventsPhantomSession() = runTest {
        val base = FakeStore()
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val store = object : RecordingPersistence by base {
            override suspend fun prepareStart(): RecordingPreparation {
                started.complete(Unit)
                release.await()
                return EmptyRecordingPreparation
            }
        }
        val engine = NativeRecorderEngine(FakeSource(), store, backgroundScope,
            monotonicNowMs = { testScheduler.currentTime })
        val pending = async { engine.start() }
        started.await()
        assertTrue(engine.status.value is RecorderStatus.Preparing)
        // The old implementation held the Mutex throughout discovery. This
        // call would be blocked forever until the vendor probe returned.
        assertTrue(engine.stop())
        assertEquals(RecorderStatus.Idle, engine.status.value)
        release.complete(Unit)
        assertFalse(pending.await())
        assertNull("Cancelled preparation must never create a session", base.active)
        assertEquals(7L, base.nextId)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun failedForegroundStartInvalidatesSlowPreflight() = runTest {
        val base = FakeStore()
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val store = object : RecordingPersistence by base {
            override suspend fun prepareStart(): RecordingPreparation {
                started.complete(Unit)
                release.await()
                return EmptyRecordingPreparation
            }
        }
        val engine = NativeRecorderEngine(FakeSource(), store, backgroundScope,
            monotonicNowMs = { testScheduler.currentTime })
        val pending = async { engine.start() }
        started.await()
        engine.reportStartFailure("FOREGROUND_NOT_ALLOWED")
        assertEquals("FOREGROUND_NOT_ALLOWED",
            (engine.status.value as RecorderStatus.NeedsAttention).code)
        release.complete(Unit)
        assertFalse(pending.await())
        assertNull(base.active)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun hardwarePreparationFailureDoesNotCreateSession() = runTest {
        val base = FakeStore()
        val store = object : RecordingPersistence by base {
            override suspend fun prepareStart(): RecordingPreparation =
                error("THERMAL_SYSFS_UNAVAILABLE")
        }
        val engine = NativeRecorderEngine(FakeSource(), store, backgroundScope)
        assertFalse(engine.start())
        assertEquals("SESSION_PREPARATION_FAILED",
            (engine.status.value as RecorderStatus.NeedsAttention).code)
        assertNull(base.active)
        assertEquals(7L, base.nextId)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun recoveryExceptionCannotFallThroughToInterruptedSealing() = runTest {
        val base = FakeStore().apply { active = 82L; stopDurable = true }
        var interruptedRecoveryCalled = false
        val store = object : RecordingPersistence by base {
            override suspend fun recoverPendingStop(): Long? =
                error("TRANSIENT_DATABASE_LOCK")
            override suspend fun recoverInterruptedSession(): Long? {
                interruptedRecoveryCalled = true
                return 82L
            }
        }
        val engine = NativeRecorderEngine(FakeSource(), store, backgroundScope)
        val restored = engine.inspectExisting() as RecorderStatus.NeedsAttention
        assertEquals(82L, restored.sessionId)
        assertEquals("STOP_RECOVERY_FAILED", restored.code)
        assertFalse(interruptedRecoveryCalled)
        assertEquals(82L, base.active)
        assertEquals(0, base.finishes)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun samplingUsesMonotonicCadenceRatherThanReadPlusDelay() = runTest {
        val store = FakeStore()
        val observed = mutableListOf<Long>()
        val source = object : DeviceSampleSource {
            override suspend fun read(): DeviceSample {
                observed += testScheduler.currentTime
                delay(150L) // deterministic sensor and persistence processing
                return DeviceSample(1L, 22.0, 50, 37.0, 2000L, 1200L, null)
            }
        }
        val engine = NativeRecorderEngine(source, store, backgroundScope,
            intervalMs = 1_000L,
            monotonicNowMs = { testScheduler.currentTime })
        assertTrue(engine.start())
        runCurrent()
        advanceTimeBy(3_250L)
        runCurrent()
        assertEquals(listOf(0L, 1_000L, 2_000L, 3_000L), observed)
        assertTrue(engine.stop())
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun slowSuccessfulTickNeverImmediatelyStartsCatchUpRead() = runTest {
        val store = FakeStore()
        val monitor = RecorderOverheadMonitor()
        val starts = mutableListOf<Long>()
        val source = object : DeviceSampleSource {
            override suspend fun read(): DeviceSample {
                starts += testScheduler.currentTime
                if (starts.size == 1) delay(2_500L)
                return DeviceSample(1L, 22.0, 50, 37.0, 2000L, 1200L, null)
            }
        }
        val engine = NativeRecorderEngine(source, store, backgroundScope,
            intervalMs = 2_000L, monotonicNowMs = { testScheduler.currentTime },
            overhead = monitor)
        assertTrue(engine.start())
        runCurrent()
        advanceTimeBy(4_499L)
        runCurrent()
        assertEquals(listOf(0L), starts)
        assertEquals(1L, store.writes)
        assertEquals(1L, monitor.snapshot()!!.missedDeadlines)
        advanceTimeBy(1L)
        runCurrent()
        assertEquals(listOf(0L, 4_500L), starts)
        assertTrue(engine.stop())
        assertEquals(2L, store.writes)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun selectedCadenceIsPersistedAndRemainsFixedUntilNextStart() = runTest {
        val store = FakeStore()
        val intervals = mutableListOf<Long>()
        val storage = object : RecordingPersistence by store {
            override suspend fun begin(prepared: RecordingPreparation, intervalMs: Long): Long {
                intervals += intervalMs
                return store.begin()
            }
        }
        val sensor = FakeSource()
        val monitor = RecorderOverheadMonitor()
        val engine = NativeRecorderEngine(sensor, storage, backgroundScope,
            monotonicNowMs = { testScheduler.currentTime }, overhead = monitor)
        assertTrue(engine.start(3_000L))
        runCurrent()
        assertFalse(engine.start(2_000L))
        advanceTimeBy(2_999L)
        runCurrent()
        assertEquals(1, sensor.calls)
        advanceTimeBy(1L)
        runCurrent()
        assertEquals(2, sensor.calls)
        assertEquals(listOf(3_000L), intervals)
        assertEquals(3_000L, monitor.snapshot()!!.intervalMs)
        assertEquals(3_000L, (engine.status.value as RecorderStatus.Recording).intervalMs)
        assertTrue(engine.stop())
        store.stopDurable = false
        assertTrue(engine.start())
        runCurrent()
        assertEquals(listOf(3_000L, 2_000L), intervals)
        assertEquals(2_000L, monitor.snapshot()!!.intervalMs)
        assertTrue(engine.stop())
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun precisionAndLightweightSchedulesUseTheirExactIntervals() = runTest {
        val store = FakeStore()
        val intervals = mutableListOf<Long>()
        val storage = object : RecordingPersistence by store {
            override suspend fun begin(prepared: RecordingPreparation, intervalMs: Long): Long {
                intervals += intervalMs
                return store.begin()
            }
        }
        val sensor = FakeSource()
        val engine = NativeRecorderEngine(sensor, storage, backgroundScope,
            monotonicNowMs = { testScheduler.currentTime })
        assertTrue(engine.start(1_000L))
        runCurrent()
        assertEquals(1, sensor.calls)
        advanceTimeBy(1_000L)
        runCurrent()
        assertEquals(2, sensor.calls)
        assertTrue(engine.stop())
        store.stopDurable = false
        assertTrue(engine.start(5_000L))
        runCurrent()
        val count = sensor.calls
        advanceTimeBy(4_999L)
        runCurrent()
        assertEquals(count, sensor.calls)
        advanceTimeBy(1L)
        runCurrent()
        assertEquals(count + 1, sensor.calls)
        assertEquals(listOf(1_000L, 5_000L), intervals)
        assertTrue(engine.stop())
    }

    @Test fun deadlineCountingIncludesExactBoundaryAndAllMissedSlots() {
        assertEquals(0L, missedSamplingDeadlines(2000L, 1999L, 2000L))
        assertEquals(1L, missedSamplingDeadlines(2000L, 2000L, 2000L))
        assertEquals(1L, missedSamplingDeadlines(2000L, 3999L, 2000L))
        assertEquals(2L, missedSamplingDeadlines(2000L, 4000L, 2000L))
        assertEquals(4L, missedSamplingDeadlines(2000L, 8001L, 2000L))
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun slowFailedReadCountsTowardThirtySecondOutageBudget() = runTest {
        val store = FakeStore()
        val source = object : DeviceSampleSource {
            override suspend fun read(): DeviceSample {
                delay(25_000L)
                error("SLOW_VENDOR_SENSOR")
            }
        }
        val engine = NativeRecorderEngine(source, store, backgroundScope,
            maximumFailureDurationMs = 30_000L,
            monotonicNowMs = { testScheduler.currentTime })
        assertTrue(engine.start())
        runCurrent()
        advanceTimeBy(25_100L)
        runCurrent()
        assertTrue(engine.status.value is RecorderStatus.Recording)
        advanceTimeBy(35_000L)
        runCurrent()
        val failed = engine.status.value as RecorderStatus.NeedsAttention
        assertEquals(7L, failed.sessionId)
        assertEquals("SAMPLE_IO_FAILED", failed.code)
        assertEquals(7L, store.active)
        assertEquals(0, store.finishes)
        assertTrue(engine.stop())
        assertNull(store.active)
    }

}
