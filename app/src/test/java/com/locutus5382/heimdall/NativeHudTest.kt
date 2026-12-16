package com.locutus5382.heimdall

import com.locutus5382.heimdall.engine.*
import com.locutus5382.heimdall.recording.HudRenderer
import com.locutus5382.heimdall.ui.hud2.*
import org.junit.Assert.*
import org.junit.Test

class NativeHudTest {
    private val run = Hud2Snapshot(20, 65000, 13, null, phase = Hud2Phase.RECORDING)
    private val frame = FrameEvidence(300, "example.game", "test", 59.9, FrameSourceType.CLUSTERTUNE)

    @Test fun oldProfilesAndUnknownValuesUseCompatibilityDefault() {
        assertEquals(HudRenderer.AUTO, HudRenderer.from(null))
        assertFalse(HudRenderer.from("unknown").native)
        assertFalse(HudRenderer.COMPOSE.native)
        assertTrue(HudRenderer.from("NATIVE").native)
    }

    @Test fun staleOrDisabledFpsIsHidden() {
        assertNull(run.frameLabel(19, true, frame))
        assertNull(run.frameLabel(20, false, frame))
        assertNull(run.frameLabel(20, true, frame.copy(fps = Double.NaN)))
        for (phase in Hud2Phase.entries - Hud2Phase.RECORDING)
            assertNull(run.copy(phase = phase).frameLabel(20, true, frame))
    }

    @Test fun fixedSlotNeverReusesAnEarlierSession() {
        val old = com.locutus5382.heimdall.recording.FrameMonitor.Indicator(19,"FPS —",frame)
        assertEquals("FPS …",run.indicatorLabel(old))
        assertEquals("59.9 FPS · CT",run.indicatorLabel(old.copy(session=20)))
        assertEquals("FPS ↻",run.indicatorLabel(old.copy(session=20,text="FPS ↻",evidence=null)))
    }

    @Test fun sourceIsExplicit() {
        assertEquals("59.9 FPS · CT", run.frameLabel(20, true, frame))
        assertEquals("59.9 FPS · Display", run.frameLabel(20, true,
            frame.copy(origin = FrameSourceType.SURFACE_LAYER)))
    }

    @Test fun absentSamplesStayMissing() {
        val idle = run.copy(phase = Hud2Phase.READY)
        for (metric in HudMetric.entries) assertEquals(metric.name, "—", reading(metric, idle).second)
        assertEquals("00:01:05", reading(HudMetric.ELAPSED, run).second)
        assertEquals("13", reading(HudMetric.SAMPLE_COUNT, run).second)
    }
}
