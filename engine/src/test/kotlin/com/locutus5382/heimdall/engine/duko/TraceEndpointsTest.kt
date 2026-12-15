package com.locutus5382.heimdall.engine.duko

import org.junit.Assert.*
import org.junit.Test

class TraceEndpointsTest {
    private val w = DukoWindow(100000,220000)
    private fun read(start: Long, end: Long, v: Double = 51.0) =
        traceEndpoints(DukoMetric.CPU_TEMPERATURE,w,listOf(TimelinePoint(start,38.5), TimelinePoint(end,v)))
    @Test fun requiresEvidenceAtBothEnds() {
        assertEquals("38.5 → 51.0",read(103000,217000))
        assertNull(read(105000,219000))
        assertNull(read(100000,210000))
        assertNull(read(99000,220000))
        assertNull(read(100000,220000,Double.NaN))
        assertNull(read(100000,220000,300.0))
        assertNull(traceEndpoints(DukoMetric.CPU_CLOCK,w,emptyList()))
    }
    @Test fun clockAndPowerPrecision() {
        val points = listOf(TimelinePoint(100000,4.35),TimelinePoint(220000,6.12))
        assertEquals("4.35 → 6.12",traceEndpoints(DukoMetric.BATTERY_DISCHARGE_POWER,w,points))
        assertEquals("4 → 6",traceEndpoints(DukoMetric.CPU_CLOCK,w,points))
    }
}
