package com.locutus5382.heimdall.engine.duko

import org.junit.Assert.*
import org.junit.Test

class ThermalPressureEvidenceTest {
    @Test fun sparseHeadroomNeverBecomesInventedTemperatureOrTime() {
        val a = ThermalPressureAccumulator(DukoWindow(1000L, 30000L))
        a.accept(1000L, 0, .35, 1000L, emptyMap(), emptyMap())
        a.accept(3000L, 2, .35, 1000L, emptyMap(), emptyMap())
        a.accept(13000L, 3, 1.2, 13000L, mapOf("policy0" to 1000L),
            mapOf("policy0" to 2000L))
        a.accept(15000L, 3, null, null, mapOf("policy0" to 1000L), emptyMap())
        val r = a.result()
        assertEquals(4L, r.validStatusSamples)
        assertEquals(3, r.peakStatus)
        assertEquals(3L, r.moderateOrHigherSamples)
        assertEquals(2L, r.severeOrHigherSamples)
        assertEquals(2L, r.headroomObservations)
        assertEquals(1.2, r.peakHeadroom!!, 0.0001)
        assertEquals(-.2, r.severeThresholdMargin!!, 0.0001)
        assertEquals(1L, r.severeThresholdObservations)
        assertEquals(1L, r.severeOrHigherWithCapSamples)
        assertEquals(13000L, r.latestHeadroomElapsedMs)
    }

    @Test fun missingOrUnprovenHeadroomStaysUnknownWithStatusFallback() {
        val a = ThermalPressureAccumulator(DukoWindow(1000L, 10000L))
        a.accept(1000L, 7, .8, null, emptyMap(), emptyMap())
        a.accept(3000L, 2, Double.NaN, 3000L, emptyMap(), emptyMap())
        a.accept(3000L, 6, 1.1, 3000L, emptyMap(), emptyMap())
        a.accept(500L, 6, 1.1, 500L, emptyMap(), emptyMap())
        a.accept(6000L, null, -1.0, 6000L, emptyMap(), emptyMap())
        val r = a.result()
        assertEquals(1L, r.validStatusSamples)
        assertEquals(2, r.peakStatus)
        assertEquals(0L, r.headroomObservations)
        assertNull(r.peakHeadroom)
        assertNull(r.severeThresholdMargin)
        assertEquals(0L, r.moderateOrHigherWithCapSamples)
    }
}
