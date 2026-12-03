package com.locutus5382.heimdall.engine.duko

import org.junit.Assert.*
import org.junit.Test

/**
 * Reproduces Odin 2 Portal CSV sampling: 2-second source cadence over a
 * 2:22 recording and 150 display bins (~0.95 seconds per bin). Display
 * resolution must never be confused with real sensor discontinuity.
 */
class SignalTimelineContinuityTest {
    @Test fun regularTwoSecondSamplesAreConnectedAcrossSkippedVisualBuckets() {
        val window = DukoWindow(0L, 142_000L)
        val a = TimedSignalAccumulator("CPU load", "%", window,
            bucketCount = 150, expectedCadenceMs = 2_000L)
        for (t in 0L..142_000L step 2_000L) {
            a.accept(t, 35.0 + (t / 2_000L % 10).toDouble())
        }
        val trace = a.result().trace
        assertEquals(72, trace.size)
        assertFalse(trace.first().continuousFromPrevious)
        assertEquals("All consecutive genuine 2s readings should connect",
            71, trace.drop(1).count { it.continuousFromPrevious })
    }

    @Test fun aNullSampleIsNeverBridgedEvenWhenTimeDifferenceIsFourSeconds() {
        val a = TimedSignalAccumulator("CPU", "%", DukoWindow(0L, 12_000L),
            bucketCount = 150, expectedCadenceMs = 2_000L)
        a.accept(0L, 10.0)
        a.accept(2_000L, null)
        a.accept(4_000L, 30.0)
        a.accept(6_000L, 35.0)
        val trace = a.result().trace
        assertEquals(3, trace.size)
        assertFalse(trace[1].continuousFromPrevious)
        assertTrue(trace[2].continuousFromPrevious)
        assertEquals(30.0, trace[1].value, 1e-8)
    }

    @Test fun longSamplingGapRemainsOpenButFollowingRealSamplesConnect() {
        val a = TimedSignalAccumulator("GPU", "%", DukoWindow(0L, 18_000L),
            bucketCount = 150, expectedCadenceMs = 2_000L)
        a.accept(0L, 10.0)
        a.accept(2_000L, 20.0)
        a.accept(10_000L, 50.0)
        a.accept(12_000L, 60.0)
        val trace = a.result().trace
        assertEquals(4, trace.size)
        assertTrue(trace[1].continuousFromPrevious)
        assertFalse(trace[2].continuousFromPrevious)
        assertTrue(trace[3].continuousFromPrevious)
    }

    @Test fun nonFiniteReadingsDoNotBecomeZeroOrInventConnectivity() {
        val a = TimedSignalAccumulator("GPU", "%", DukoWindow(0L, 10_000L),
            bucketCount = 150, expectedCadenceMs = 2_000L)
        a.accept(0L, 10.0)
        a.accept(2_000L, Double.NaN)
        a.accept(4_000L, 40.0)
        a.accept(6_000L, 50.0)
        val trace = a.result().trace
        assertEquals(3, trace.size)
        assertFalse(trace[1].continuousFromPrevious)
        assertTrue(trace[2].continuousFromPrevious)
    }
}
