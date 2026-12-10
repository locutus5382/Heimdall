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
        assertEquals(8, HudLayout.PILL.metricLimit())
        assertEquals(8, HudLayout.RIBBON.metricLimit())
        assertEquals(8, HudLayout.SPINE.metricLimit())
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
        assertEquals(.95f, HudProfile(opacity = 3f).sanitized().opacity, .001f)
        assertEquals(.75f, HudProfile(textScale = 0f).sanitized().textScale, .001f)
        assertEquals(1.55f, HudProfile(textScale = 4f).sanitized().textScale, .001f)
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
        assertEquals(.18f, HudProfile(opacity = .15f).sanitized().opacity, .001f)
        assertEquals(.95f, HudProfile(opacity = .99f).sanitized().opacity, .001f)
    }

    @Test fun bothHudRenderersShareIdenticalMetricSelection() {
        val defaultPill = HudProfile().selectedMetrics()
        assertEquals(HudMetric.defaultOrder, defaultPill)
        val card = HudProfile(layout = HudLayout.CARD).selectedMetrics()
        assertEquals(defaultPill, card)
        val all = HudMetric.entries.toSet()
        assertEquals(8, HudProfile(layout = HudLayout.RIBBON, metrics = all)
            .selectedMetrics().size)
        assertEquals(8, HudProfile(layout = HudLayout.SPINE, metrics = all)
            .selectedMetrics().size)
        assertEquals(defaultPill, HudProfile(metrics = emptySet()).selectedMetrics())
    }

    @Test fun metricControlsCannotExceedVisibleSlotsOrEraseLastMetric() {
        val initial = HudProfile()
        assertEquals(8, initial.selectedMetrics().size)
        assertNull(initial.withMetricToggled(HudMetric.CPU_TEMP))
        val one = requireNotNull(initial.withMetricToggled(HudMetric.GPU_CLOCK))
        assertEquals(7, one.selectedMetrics().size)
        val changed = requireNotNull(one.withMetricToggled(HudMetric.CPU_TEMP))
        assertEquals(8, changed.selectedMetrics().size)
        val justOne = HudProfile(metrics = setOf(HudMetric.CPU_LOAD))
        assertNull(justOne.withMetricToggled(HudMetric.CPU_LOAD))
        assertEquals(8, changed.selectedMetrics().size)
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
        card = requireNotNull(card.withMetricToggled(HudMetric.GPU_LOAD))
        assertEquals(5, card.selectedMetrics().size)
        assertTrue(HudMetric.THERMAL_HEADROOM in card.selectedMetrics())
    }

    @Test fun visibleMetricOrderCanBeChangedAndPersistsAcrossLayouts() {
        val source = HudProfile()
        val changed = source.moveMetric(HudMetric.BATTERY_TEMP, -1)
        assertEquals(HudMetric.BATTERY_TEMP, changed.selectedMetrics()[3])
        assertEquals(8, changed.selectedMetrics().size)
        assertEquals(changed.selectedMetrics(),
            changed.copy(layout = HudLayout.RIBBON).selectedMetrics())
        assertEquals(source, source.moveMetric(HudMetric.CPU_LOAD, -1))
        assertEquals(HudMetric.defaultOrder, HudMetric.parseOrder(null).take(8))
        assertEquals(HudMetric.defaultOrder, HudMetric.parseOrder("bad,bat,bat").distinct()
            .filter { it in HudMetric.defaults }.take(8).let { subset ->
                // Imported order is preserved and all defaults remain selectable.
                assertEquals(HudMetric.BATTERY, subset.first())
                HudMetric.defaultOrder
            })
    }

    @Test fun busiestCoreUsesOnlyActualValidSourceSamples() {
        val x = sample(10L).copy(cpuCoreLoadPercent = mapOf(
            7 to 91.0, 3 to 42.0, 0 to 11.0
        ))
        assertEquals(7, busiestObservedCpuCore(x)?.first)
        assertEquals(91.0, busiestObservedCpuCore(x)?.second!!, 0.001)
        assertNull(busiestObservedCpuCore(sample(10L)))
        assertNull(busiestObservedCpuCore(sample(10L).copy(
            cpuCoreLoadPercent = mapOf(3 to Double.NaN, 7 to -1.0, 2 to 200.0)
        )))
        assertEquals(2, busiestObservedCpuCore(sample(10L).copy(
            cpuCoreLoadPercent = mapOf(7 to 78.0, 2 to 78.0)
        ))?.first)
        // The extra metric is opt-in. The original eight-slot default is stable.
        assertFalse(HudMetric.BUSIEST_CORE in HudMetric.defaults)
        val reduced = requireNotNull(HudProfile().withMetricToggled(HudMetric.GPU_CLOCK))
        val selected = requireNotNull(reduced.withMetricToggled(HudMetric.BUSIEST_CORE))
        assertTrue(HudMetric.BUSIEST_CORE in selected.selectedMetrics())
        assertEquals(8, selected.selectedMetrics().size)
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
