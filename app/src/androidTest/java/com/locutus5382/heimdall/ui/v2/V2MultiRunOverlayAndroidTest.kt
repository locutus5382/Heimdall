package com.locutus5382.heimdall.ui.v2

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.locutus5382.heimdall.engine.duko.DukoWindow
import com.locutus5382.heimdall.engine.duko.TimelinePoint
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Real source window offsets must align, without extrapolating short runs. */
@RunWith(AndroidJUnit4::class)
class V2MultiRunOverlayAndroidTest {
    @Test fun differentAbsoluteTimesAlignAtSameElapsedTime() {
        val a = V2RunTracePreview(1L, DukoWindow(0L, 20_000L),
            listOf(TimelinePoint(0L, 10.0), TimelinePoint(10_000L, 30.0)),
            emptyList())
        val b = V2RunTracePreview(2L, DukoWindow(40_000L, 60_000L),
            listOf(TimelinePoint(40_000L, 50.0),
                TimelinePoint(50_000L, 70.0)),
            emptyList())
        assertEquals(30.0, alignedReading(a, a.cpuLoad,
            10_000L, 4_000L)!!.value, 0.0)
        assertEquals(70.0, alignedReading(b, b.cpuLoad,
            10_000L, 4_000L)!!.value, 0.0)
    }

    @Test fun noReadingIsInventedBeyondShortRunEnd() {
        val short = V2RunTracePreview(3L, DukoWindow(0L, 8_000L),
            listOf(TimelinePoint(0L, 20.0), TimelinePoint(8_000L, 30.0)),
            emptyList())
        assertNull(alignedReading(short, short.cpuLoad, 12_000L, 4_000L))
        assertNull(alignedReading(short, short.cpuLoad, 4_000L, 2_000L))
    }

    @Test fun missingSensorIsNotZeroOrSynthesized() {
        val run = V2RunTracePreview(4L, DukoWindow(2_000L, 20_000L),
            emptyList(), emptyList())
        assertNull(alignedReading(run, run.cpuLoad, 6_000L, 4_000L))
        assertNull(alignedReading(run, run.gpuLoad, 6_000L, 4_000L))
    }
}
