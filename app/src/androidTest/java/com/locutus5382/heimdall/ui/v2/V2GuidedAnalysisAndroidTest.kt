package com.locutus5382.heimdall.ui.v2

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.locutus5382.heimdall.engine.duko.DukoSessionContext
import com.locutus5382.heimdall.engine.duko.MeasurementOrigin
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class V2GuidedAnalysisAndroidTest {
    @Test fun linkedMetricChoiceDoesNotAddUnavailableSensors() {
        val options = linkedMetricChoices(setOf("CPU LOAD", "GPU TEMP"))
        assertEquals(listOf("CPU LOAD", "GPU TEMP"), options)
        assertNull(linkedMetricSelection("GPU LOAD", options, "CPU LOAD")
            ?.takeIf { it == "CPU LOAD" })
        assertEquals("GPU TEMP", linkedMetricSelection("GPU LOAD", options, "CPU LOAD"))
        assertNull(linkedMetricSelection("GPU TEMP", listOf("GPU TEMP"), "GPU TEMP"))
    }

    @Test fun contextRemainsUserDeclaredNotMeasuredFanState() {
        val ctx = DukoSessionContext(game = "Test Game", emulator = "Eden",
            performanceMode = "Performance", fanProfile = "Smart",
            clusterTuneProfile = "Low clocks", clusterTuneEnabled = true,
            origin = MeasurementOrigin.USER_DECLARED)
        val rows = declaredContextSummary(ctx)
        assertTrue(rows.any { it.contains("Eden") })
        assertTrue(rows.any { it.contains("Fan: Smart") })
        assertTrue(rows.any { it.contains("Enabled (declared)") })
        assertTrue(rows.none { it.contains("FPS") })
        assertTrue(declaredContextSummary(null).isEmpty())
    }
}
