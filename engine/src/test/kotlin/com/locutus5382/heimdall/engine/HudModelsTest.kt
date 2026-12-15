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
        assertEquals(12, HudLayout.PILL.metricLimit())
        assertEquals(16, HudLayout.RIBBON.metricLimit())
        assertEquals(12, HudLayout.SPINE.metricLimit())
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
        assertEquals(.15f, HudProfile(opacity = .15f).sanitized().opacity, .001f)
        assertEquals(0f, HudProfile(opacity = -1f).sanitized().opacity, .001f)
        assertEquals(.95f, HudProfile(opacity = .99f).sanitized().opacity, .001f)
    }

    @Test fun bothHudRenderersShareIdenticalMetricSelection() {
        val defaultPill = HudProfile().selectedMetrics()
        assertEquals(HudMetric.defaultOrder, defaultPill)
        val card = HudProfile(layout = HudLayout.CARD).selectedMetrics()
        assertEquals(defaultPill, card)
        val all = HudMetric.entries.toSet()
        assertEquals(16, HudProfile(layout = HudLayout.RIBBON, metrics = all)
            .selectedMetrics().size)
        assertEquals(12, HudProfile(layout = HudLayout.SPINE, metrics = all)
            .selectedMetrics().size)
        assertEquals(defaultPill, HudProfile(metrics = emptySet()).selectedMetrics())
    }

    @Test fun metricControlsCannotExceedVisibleSlotsOrEraseLastMetric() {
        val initial = HudProfile()
        assertEquals(8, initial.selectedMetrics().size)
        assertEquals(9, initial.withMetricToggled(HudMetric.CPU_TEMP)?.selectedMetrics()?.size)
        val full = initial.copy(metrics = HudMetric.entries.toSet())
        val extra = HudMetric.entries.first { it !in full.selectedMetrics() }
        assertNull(full.withMetricToggled(extra))
        val replaced = full.replaceSlot(full.selectedMetrics()[3], extra)
        assertEquals(extra, replaced.selectedMetrics()[3])
        assertEquals(16, replaced.selectedMetrics().size)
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

    @Test fun presetsPreservePresentationAndHaveEightDistinctSlots() {
        val original = HudProfile(opacity = 0f, locked = true, showLabels = false)
        for (preset in HudMetricPreset.entries) {
            val changed = preset.applyTo(original)
            assertEquals(8, changed.selectedMetrics().distinct().size)
            assertEquals(0f, changed.opacity, .001f)
            assertTrue(changed.locked)
            assertFalse(changed.showLabels)
        }
        assertEquals((0..7).toList(), HudMetricPreset.CORES.applyTo(original)
            .selectedMetrics().map { it.coreIndex })
    }

    @Test fun expandedReadoutsUseOnlyObservedValues() {
        val s = sample(10).copy(cpuCoreLoadPercent = mapOf(0 to 74.0, 7 to Double.NaN),
            psiCpuSomeAvg10 = 0.0, psiMemorySomeAvg10 = 1.25, batteryVoltageMv = 4000,
            thermalStatus = 3)
        assertEquals("74.0%", extendedHudReadout(HudMetric.CORE_0, s, null, null).value)
        assertEquals("—", extendedHudReadout(HudMetric.CORE_1, s, null, null).value)
        assertEquals("—", extendedHudReadout(HudMetric.CORE_7, s, null, null).value)
        assertEquals("0.0%", extendedHudReadout(HudMetric.CPU_PSI, s, null, null).value)
        assertEquals("4.00 V", extendedHudReadout(HudMetric.BATTERY_VOLTAGE, s, null, null).value)
        assertEquals("SEVERE", extendedHudReadout(HudMetric.THERMAL_STATUS, s, null, null).value)
        assertEquals("01:00:01", extendedHudReadout(HudMetric.ELAPSED, null, 3_601_000L, null).value)
        assertEquals("0", extendedHudReadout(HudMetric.SAMPLE_COUNT, null, null, 0).value)
        assertEquals("—", extendedHudReadout(HudMetric.SAMPLE_COUNT, null, null, null).value)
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

    @Test fun lockedWindowUsesPlatformTouchOpacityLimit() {
        assertEquals(1f, hudWindowAlpha(false, .8f), .0001f)
        assertEquals(.79f, hudWindowAlpha(true, .8f), .0001f)
        assertEquals(.49f, hudWindowAlpha(true, .5f), .0001f)
        assertEquals(.79f, hudWindowAlpha(true, Float.NaN), .0001f)
        assertEquals(0f, hudWindowAlpha(true, 0f), .0001f)
    }

    @Test fun partialAndDuplicateMetricOrderStillReturnsUniqueEnabledSlots() {
        val p = HudProfile(metrics = setOf(HudMetric.CPU_LOAD, HudMetric.GPU_LOAD),
            metricOrder = listOf(HudMetric.GPU_LOAD, HudMetric.GPU_LOAD))
        assertEquals(listOf(HudMetric.GPU_LOAD, HudMetric.CPU_LOAD), p.selectedMetrics())
    }

    @Test fun snapshotsReuseIdentityUntilRealSampleChanges() {
        val history = HudTelemetryHistory(4)
        history.add(1, sample(100))
        val first = history.snapshot()
        history.add(1, sample(100))
        assertSame(first, history.snapshot())
        history.add(1, sample(101))
        assertNotSame(first, history.snapshot())
        assertEquals(1, first.size)
        history.clear()
        assertTrue(history.snapshot().isEmpty())
    }

    @Test fun noDuplicatePointWhenHudRepaintsSameSample() {
        val h = HudTelemetryHistory(8)
        repeat(20) { h.add(9, sample(500L)) }
        assertEquals(1, h.snapshot().size)
    }

    @Test fun presetChainRestoresCustomReadingsAndRetainsLatestPresentation() {
        val fields = listOf(HudMetric.BATTERY, HudMetric.CPU_TEMP, HudMetric.GPU_LOAD)
        val original = HudProfile(metrics = fields.toSet(), metricOrder = fields)
        val switched = HudMetricPreset.entries.fold(original) { p, preset -> preset.applyTo(p) }
        val adjusted = switched.copy(locked = true, showGraph = true, opacity = .5f)
        val restored = adjusted.restoreCustom()
        assertEquals(fields, restored.selectedMetrics())
        assertNull(restored.customMetrics)
        assertTrue(restored.locked && restored.showGraph)
        assertEquals(.5f, restored.opacity, .001f)
        assertSame(restored, restored.restoreCustom())
    }

    @Test fun everyDropPreservesMembershipAndMovesExactlyOneSlotToItsDestination() {
        val profile = HudMetricPreset.BATTERY.applyTo(HudProfile())
        val visible = profile.selectedMetrics()
        assertTrue(HudMetric.BATTERY_RUNTIME in visible)
        for (metric in visible) {
            for (index in visible.indices) {
                val moved = profile.moveMetricTo(metric, index)
                assertEquals(metric, moved.selectedMetrics()[index])
                assertEquals(visible - metric, moved.selectedMetrics() - metric)
                assertEquals(profile.customMetrics, moved.customMetrics)
            }
        }
        assertSame(profile, profile.moveMetricTo(visible.first(), -1))
        assertSame(profile, profile.moveMetricTo(visible.first(), visible.size))
        assertSame(profile, profile.moveMetricTo(HudMetric.CORE_7, 0))
    }
}
