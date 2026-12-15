package com.locutus5382.heimdall.ui.v2

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.locutus5382.heimdall.engine.duko.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class V2HorizonAnalysisAndroidTest {
    private val range = DukoWindow(80_000L, 3_680_000L)

    @Test fun seekDoesNotRepeatThePreviousBucket() {
        val stamps = listOf(81_000L, 85_000L, 190_003L, 3_679_999L)
        stamps.forEachIndexed { index, t ->
            val cursor = windowTimeForFraction(range, windowFractionForTime(range, t))
            assertEquals(t, cursor)
            assertEquals(stamps.getOrNull(index + 1), recordedStep(stamps, cursor, 1))
        }
        assertEquals(0L, elapsedAtFraction(200L, Float.NaN))
        assertEquals(200L, elapsedAtFraction(200L, 1.5f))
    }

    @Test fun jumpsRespectTheSelectionAndKeepSimultaneousEvents() {
        fun event(t: Long, type: DukoEventType) = DukoTimelineEvent(type, t, t, "marker")
        val early = event(90_000L, DukoEventType.GPU_LOAD_HIGH)
        val same = event(90_000L, DukoEventType.CPU_LOAD_HIGH)
        val late = event(95_000L, DukoEventType.BATTERY_HOT)
        assertEquals(listOf(early, same, late), inspectionEvents(range, listOf(late, early,
            event(80_000L, DukoEventType.ANALYSIS_WINDOW_BEGIN),
            event(79_999L, DukoEventType.THERMAL_PRESSURE), same,
            event(3_680_001L, DukoEventType.THERMAL_PRESSURE))))
    }

    @Test fun highlightsKeepUnitsAndSuppressBlockedResults() {
        val ok = DukoComparisonQuality.COMPARABLE
        val blocked = DukoComparisonQuality.NOT_COMPARABLE
        val gpu = DukoMetricDifference(DukoMetric.GPU_LOAD, 80.0, 72.0, -8.0, -10.0, ok, emptyList())
        val temp = gpu.copy(metric = DukoMetric.CPU_TEMPERATURE)
        val power = gpu.copy(metric = DukoMetric.BATTERY_DISCHARGE_POWER, delta = null, quality = blocked)
        val report = DukoComparisonReport(1L, 2L, ok, emptyList(), listOf(gpu, temp, power).associateBy { it.metric })
        assertEquals(listOf(gpu, temp), highlightMetrics(report))
        assertEquals("-8.0 pp", comparisonDelta(gpu))
        assertEquals("-8.0 °C", comparisonDelta(temp))
        assertEquals("—", comparisonDelta(power))
        assertTrue(highlightMetrics(report.copy(quality = blocked)).isEmpty())
        assertTrue(highlightMetrics(report.copy(metrics = mapOf(gpu.metric to gpu.copy(delta = Double.NaN)))).isEmpty())
    }

    @Test fun pairBarsUseOneScaleAndSkipUnreliableDifferences() {
        val load = DukoMetricDifference(DukoMetric.CPU_LOAD, 55.0, 68.0, 13.0,
            null, DukoComparisonQuality.COMPARABLE, emptyList())
        assertEquals(100.0, comparisonScale(load)!!, 0.0)
        val power = load.copy(metric = DukoMetric.BATTERY_DISCHARGE_POWER,
            aMean = 6.0, bMean = 3.0, delta = -3.0)
        assertEquals(6.0, comparisonScale(power)!!, 0.0)
        assertNull(comparisonScale(power.copy(quality = DukoComparisonQuality.NOT_COMPARABLE)))
        assertNull(comparisonScale(power.copy(aMean = null)))
        assertNull(comparisonScale(power.copy(bMean = Double.NaN)))
        assertNull(comparisonScale(power.copy(delta = null)))
        assertNull(comparisonScale(power.copy(aMean = 0.0, bMean = 0.0, delta = 0.0)))
        assertNull(comparisonScale(power.copy(metric = DukoMetric.BATTERY_CURRENT, aMean = -100.0)))
    }

    @Test fun lateOrInvalidTemperaturesCannotRepresentTheOpening() {
        fun run(at: Long, value: Double) = V2RunTracePreview(2L, range, emptyList(), emptyList(),
            cpuTemp = listOf(TimelinePoint(at, value)))
        assertNull(openingCpuTemperature(run(79_999L, 45.0)))
        assertNull(openingCpuTemperature(run(80_001L, Double.NaN)))
        assertNull(openingCpuTemperature(run(110_000L, 65.0)))
        assertEquals(44.0, openingCpuTemperature(run(81_000L, 44.0))!!.value, 0.0)
    }
}
