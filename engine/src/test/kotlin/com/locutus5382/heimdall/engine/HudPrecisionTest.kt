package com.locutus5382.heimdall.engine

import org.junit.Assert.*
import org.junit.Test

class HudPrecisionTest {
    private val sample = DeviceSample(0L, 45.0, 70, 38.0, 3000, 2200, 600,
        cpuPolicyClocksMHz = mapOf("policy4" to 2100L),
        cpuPolicyLimitsMHz = mapOf("policy4" to 2400L),
        cpuPolicyHardwareMaxMHz = mapOf("policy4" to 3000L),
        batteryPlugged = false, batteryStatus = 3,
        batteryCurrentUa = -1500000L, batteryChargeCounterUah = 3000000L)

    @Test fun policyIdsDoNotMoveWhenOtherPoliciesDisappear() {
        assertEquals("2100 MHz", extendedHudReadout(HudMetric.POLICY_4_CLOCK, sample, null, null).value)
        assertEquals("2400 MHz", extendedHudReadout(HudMetric.POLICY_4_CAP, sample, null, null).value)
        assertEquals("20%", extendedHudReadout(HudMetric.POLICY_4_LIMIT, sample, null, null).value)
        assertEquals("—", extendedHudReadout(HudMetric.POLICY_0_CLOCK, sample, null, null).value)
        assertEquals("—", extendedHudReadout(HudMetric.POLICY_4_LIMIT,
            sample.copy(cpuPolicyHardwareMaxMHz = emptyMap()), null, null).value)
        assertEquals("—", extendedHudReadout(HudMetric.POLICY_4_LIMIT,
            sample.copy(cpuPolicyLimitsMHz = mapOf("policy4" to 4000L)), null, null).value)
    }

    @Test fun batteryTimeNeedsQualifiedDischargeAndRemainingCharge() {
        assertEquals(120L, estimatedBatteryMinutes(sample)!!)
        assertNull(estimatedBatteryMinutes(sample.copy(batteryPlugged = null)))
        assertNull(estimatedBatteryMinutes(sample.copy(batteryPlugged = true)))
        assertNull(estimatedBatteryMinutes(sample.copy(batteryStatus = 2)))
        assertNull(estimatedBatteryMinutes(sample.copy(batteryCurrentUa = 1500000L)))
        assertNull(estimatedBatteryMinutes(sample.copy(batteryCurrentUa = -1000L)))
        assertNull(estimatedBatteryMinutes(sample.copy(batteryChargeCounterUah = null)))
    }

    @Test fun sixAnchorsUseMeasuredSizeAndFreeIsIndependent() {
        assertEquals(HudPixelPoint(8, 8), HudWindowPlacement.anchored(HudAnchor.TOP_LEFT, 800, 450, 300, 100, 8))
        assertEquals(HudPixelPoint(250, 8), HudWindowPlacement.anchored(HudAnchor.TOP_CENTER, 800, 450, 300, 100, 8))
        assertEquals(HudPixelPoint(492, 8), HudWindowPlacement.anchored(HudAnchor.TOP_RIGHT, 800, 450, 300, 100, 8))
        assertEquals(HudPixelPoint(8, 342), HudWindowPlacement.anchored(HudAnchor.BOTTOM_LEFT, 800, 450, 300, 100, 8))
        assertEquals(HudPixelPoint(250, 342), HudWindowPlacement.anchored(HudAnchor.BOTTOM_CENTER, 800, 450, 300, 100, 8))
        assertEquals(HudPixelPoint(492, 342), HudWindowPlacement.anchored(HudAnchor.BOTTOM_RIGHT, 800, 450, 300, 100, 8))
        assertEquals(HudPixelPoint(0, 0), HudWindowPlacement.anchored(HudAnchor.BOTTOM_RIGHT, 240, 100, 300, 120, 8))
        assertNull(HudWindowPlacement.anchored(HudAnchor.FREE, 800, 450, 300, 100, 8))
    }

    @Test fun densityKeepsExistingAppearanceAndEightSlotLimit() {
        val p = HudProfile(locked = true, opacity = .35f, canvasReadouts = true)
        for ((density, count) in listOf(HudDensity.MINIMAL to 3, HudDensity.STANDARD to 6, HudDensity.FULL to 8)) {
            val changed = density.applyTo(p)
            assertEquals(count, changed.selectedMetrics().size)
            assertEquals(density, HudDensity.of(changed))
            assertTrue(changed.locked)
            assertTrue(changed.canvasReadouts)
            assertEquals(.35f, changed.opacity, .001f)
        }
        assertEquals(p, HudDensity.CUSTOM.applyTo(p))
    }

    @Test fun geometryAdaptsToNarrowOrShortDisplaysWithoutDroppingSlots() {
        for (layout in HudLayout.entries) {
            for ((w,h) in listOf(960 to 540, 640 to 360, 320 to 640, 480 to 220)) {
                val p = HudProfile(layout = layout, textScale = 1.3f, showGraph = true)
                val f = HudPrecisionFit.plan(p, p.selectedMetrics(), w, h, 1.2f)
                assertTrue(f.widthDp in 1..w-16)
                assertTrue(f.rows * f.columns >= 8)
                assertTrue(f.fontScale.isFinite() && f.fontScale > 0f)
            }
        }
        val mini = HudDensity.MINIMAL.applyTo(HudProfile(locked = true))
        val full = HudDensity.FULL.applyTo(mini)
        assertTrue(HudPrecisionFit.plan(mini, mini.selectedMetrics(), 960, 540, 1f).widthDp <
            HudPrecisionFit.plan(full, full.selectedMetrics(), 960, 540, 1f).widthDp)
    }
}
