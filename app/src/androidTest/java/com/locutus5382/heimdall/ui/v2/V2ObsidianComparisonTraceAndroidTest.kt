package com.locutus5382.heimdall.ui.v2

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.locutus5382.heimdall.engine.duko.DukoMetric
import com.locutus5382.heimdall.engine.duko.DukoWindow
import com.locutus5382.heimdall.engine.duko.TimelinePoint
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class V2ObsidianComparisonTraceAndroidTest {
    @Test fun allComparedMetricsMapToTheirOwnTrace() {
        assertEquals(DukoMetric.entries.toSet(), V2AbTraceMetric.entries.map { it.metric }.toSet())
        val cpu = listOf(TimelinePoint(0L, 15.0))
        val watts = listOf(TimelinePoint(0L, 6.0))
        val r = V2RunTracePreview(1L, DukoWindow(0L, 3000L), cpu, emptyList(),
            extra = mapOf(V2AbTraceMetric.POWER to watts))
        assertEquals(cpu, V2AbTraceMetric.from(DukoMetric.CPU_LOAD)?.points(r))
        assertEquals(watts, V2AbTraceMetric.from(DukoMetric.BATTERY_DISCHARGE_POWER)?.points(r))
        assertTrue(V2AbTraceMetric.RAM.points(r).isEmpty())
    }
}
