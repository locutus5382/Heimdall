package com.locutus5382.heimdall.engine

import org.junit.Assert.*
import org.junit.Test

class HudModelsTest {
    private fun sample(time: Long, load: Double? = 42.0) =
        DeviceSample(time, load, 78, 39.0, 1600, 2000, 680)

    @Test fun threeLayoutsCycleWithoutChangingTheRecorder() {
        assertEquals(HudLayout.CARD, HudLayout.PILL.next())
        assertEquals(HudLayout.RIBBON, HudLayout.CARD.next())
        assertEquals(HudLayout.SPINE, HudLayout.RIBBON.next())
        assertEquals(HudLayout.PILL, HudLayout.SPINE.next())
        assertEquals(2, HudLayout.PILL.metricLimit())
        assertEquals(4, HudLayout.RIBBON.metricLimit())
        assertEquals(3, HudLayout.SPINE.metricLimit())
        assertEquals(HudLayout.PILL, HudLayout.from("invalid"))
        assertEquals(HudLayout.RIBBON, HudLayout.from("RIBBON"))
    }

    @Test fun profileSanitizesUntrustedSettings() {
        val bad = HudProfile(
            scale = Float.NaN, opacity = Float.POSITIVE_INFINITY, metrics = emptySet()
        ).sanitized()
        assertEquals(1f, bad.scale, .001f)
        assertEquals(.76f, bad.opacity, .001f)
        assertEquals(HudMetric.defaults, bad.metrics)
        assertEquals(.85f, HudProfile(scale = .1f).sanitized().scale, .001f)
        assertEquals(.9f, HudProfile(opacity = 3f).sanitized().opacity, .001f)
        assertEquals(HudDock.RIGHT, HudDock.from("right"))
        assertEquals(HudDock.AUTO, HudDock.from("unknown"))
        assertEquals(HudMetric.defaults, HudMetric.parse(null))
        assertEquals(setOf(HudMetric.CPU_LOAD), HudMetric.parse("cpu,unknown"))
    }

    @Test fun studioOpacityPresetsSurviveProfileSanitization() {
        for (requested in listOf(.55f, .76f, .90f)) {
            val actual = HudProfile(opacity = requested).sanitized().opacity
            assertEquals(requested, actual, .001f)
        }
        assertEquals(.45f, HudProfile(opacity = .15f).sanitized().opacity, .001f)
        assertEquals(.9f, HudProfile(opacity = .99f).sanitized().opacity, .001f)
    }

    @Test fun bothHudRenderersShareIdenticalMetricSelection() {
        val defaultPill = HudProfile().selectedMetrics()
        assertEquals(listOf(HudMetric.CPU_LOAD, HudMetric.GPU_CLOCK), defaultPill)
        val card = HudProfile(layout = HudLayout.CARD).selectedMetrics()
        assertEquals(listOf(HudMetric.CPU_LOAD, HudMetric.GPU_CLOCK,
            HudMetric.BATTERY, HudMetric.BATTERY_TEMP), card)
        val all = HudMetric.entries.toSet()
        assertEquals(4, HudProfile(layout = HudLayout.RIBBON, metrics = all)
            .selectedMetrics().size)
        assertEquals(3, HudProfile(layout = HudLayout.SPINE, metrics = all)
            .selectedMetrics().size)
        assertEquals(defaultPill, HudProfile(metrics = emptySet()).selectedMetrics())
    }

    @Test fun metricControlsCannotExceedVisibleSlotsOrEraseLastMetric() {
        val initial = HudProfile()
        assertEquals(2, initial.selectedMetrics().size)
        assertNull(initial.withMetricToggled(HudMetric.BATTERY))
        val one = requireNotNull(initial.withMetricToggled(HudMetric.GPU_CLOCK))
        assertEquals(listOf(HudMetric.CPU_LOAD), one.selectedMetrics())
        assertNull(one.withMetricToggled(HudMetric.CPU_LOAD))
        val changed = requireNotNull(one.withMetricToggled(HudMetric.GPU_LOAD))
        assertEquals(listOf(HudMetric.CPU_LOAD, HudMetric.GPU_LOAD),
            changed.selectedMetrics())
        assertEquals(2, changed.selectedMetrics().size)
    }

    @Test fun cardCanDisplayFourUserSelectedMetrics() {
        var card = HudProfile(
            layout = HudLayout.CARD,
            metrics = setOf(HudMetric.CPU_LOAD)
        )
        for (metric in listOf(
            HudMetric.GPU_CLOCK, HudMetric.BATTERY_TEMP, HudMetric.THERMAL_HEADROOM
        )) card = requireNotNull(card.withMetricToggled(metric))
        assertEquals(4, card.selectedMetrics().size)
        assertNull(card.withMetricToggled(HudMetric.GPU_LOAD))
        assertTrue(HudMetric.THERMAL_HEADROOM in card.selectedMetrics())
    }

    @Test fun ringIsBoundedAndDeduplicatesSameTimestamp() {
        val h = HudTelemetryHistory(3)
        h.add(7, sample(100))
        h.add(7, sample(100, 10.0))
        h.add(7, sample(99))
        h.add(7, sample(101))
        h.add(7, sample(102))
        h.add(7, sample(103))
        assertEquals(listOf(101L, 102L, 103L), h.snapshot().map { it.timeMs })
        assertEquals(42.0, h.snapshot().last().cpuLoad!!, .001)
        h.add(8, sample(50))
        assertEquals(listOf(50L), h.snapshot().map { it.timeMs })
        h.clear()
        assertTrue(h.snapshot().isEmpty())
    }

    @Test fun unknownSensorIsNotAZeroPoint() {
        val h = HudTelemetryHistory(4)
        val bad = sample(1, Double.NaN).copy(gpuClockMHz = -1, batteryTemperatureC = 900.0)
        h.add(1, bad)
        assertNull(h.snapshot().single().cpuLoad)
        assertNull(h.snapshot().single().gpuClock)
        assertNull(h.snapshot().single().batteryTemp)
        h.add(1, sample(2, 0.0))
        assertEquals(0.0, h.snapshot().last().cpuLoad!!, .001)
    }

    @Test fun noDuplicatePointWhenHudRepaintsSameSample() {
        val h = HudTelemetryHistory(8)
        repeat(20) { h.add(9, sample(500L)) }
        assertEquals(1, h.snapshot().size)
    }
}
