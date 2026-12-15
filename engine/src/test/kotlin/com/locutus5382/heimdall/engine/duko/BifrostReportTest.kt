package com.locutus5382.heimdall.engine.duko
import org.junit.Assert.*
import org.junit.Test

class BifrostReportTest {
    @Test fun preserveStartsAndTrimOnlyTheLongerEnd() {
        val a = DukoWindow(200L,216200L)
        val b = DukoWindow(500L,285500L)
        assertEquals(a to DukoWindow(500L,216500L), matchedWindows(a,b))
        assertEquals(DukoWindow(500L,216500L) to a, matchedWindows(b,a))
    }
    @Test fun fpsIsGuestSecondsAndTopBucketIsOpen() {
        assertNull(GuestFps.from(emptyList()))
        assertNull(GuestFps.from(listOf(0L)))
        assertNull(GuestFps.from(listOf(-1L)))
        assertNull(GuestFps.from(List(242){1L}))
        assertEquals(GuestFps(4,1), GuestFps.from(listOf(0L,2L,2L)))
        assertEquals("240+ FPS", GuestFps.from(List(240){0L}+1L)?.label)
    }
    @Test fun gapsAndBlockedComparisonsDoNotProduceClaims() {
        val a = DukoWindow(100L,10100L)
        val m = DukoMetric.GPU_LOAD
        val row = DukoMetricDifference(m,55.55,52.13,-3.42,-6.16,DukoComparisonQuality.CAUTION, emptyList())
        val pair = DukoComparisonReport(3L,1L,row.quality, emptyList(),mapOf(m to row))
        val data = AbPrintData(pair,a,a,charts=listOf(AbPrintChart(DukoMetric.CPU_TEMPERATURE,
            listOf(TimelinePoint(100,45.9)),listOf(TimelinePoint(9000,37.6)))))
        assertTrue(data.findings().single().contains("3.42 pp lower"))
        assertNull(data.opening())
        assertTrue(data.copy(report=pair.copy(quality=DukoComparisonQuality.NOT_COMPARABLE))
            .findings().single().contains("blocked"))
    }
}
