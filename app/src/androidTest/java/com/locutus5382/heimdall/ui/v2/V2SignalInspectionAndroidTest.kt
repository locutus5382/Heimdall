package com.locutus5382.heimdall.ui.v2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.locutus5382.heimdall.engine.duko.DukoBatteryPoint
import com.locutus5382.heimdall.engine.duko.DukoConfidence
import com.locutus5382.heimdall.engine.duko.DukoEnergy
import com.locutus5382.heimdall.engine.duko.DukoSessionContext
import com.locutus5382.heimdall.engine.duko.DukoSessionIntegrity
import com.locutus5382.heimdall.engine.duko.DukoSessionOutcome
import com.locutus5382.heimdall.engine.duko.DukoWindow
import com.locutus5382.heimdall.engine.duko.MeasurementOrigin
import com.locutus5382.heimdall.recording.DukoFoundationReport
import com.locutus5382.heimdall.ui.navigation.BifrostTestActivity
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class V2SignalInspectionAndroidTest {
    @get:Rule val compose = createAndroidComposeRule<BifrostTestActivity>()

    private fun report(window: DukoWindow): DukoFoundationReport {
        val integrity = DukoSessionIntegrity(DukoSessionOutcome.COMPLETED, emptyMap())
        val energy = DukoEnergy.analyze(window, emptyList<DukoBatteryPoint>())
        return DukoFoundationReport(
            sessionId = 78L, window = window, integrity = integrity,
            energy = energy, thermal = emptyMap(),
            capabilitySnapshotAvailable = false,
            confidence = DukoConfidence.assess(integrity, energy),
        )
    }

    @Test fun missingSignalsAreExplicitlyUnavailable() {
        compose.setContent {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                V2CorePressureSpotlight(report(DukoWindow(0L, 10_000L)))
                V2DualSignalInspector(report(DukoWindow(0L, 10_000L)))
            }
        }
        compose.onNodeWithText("BUSIEST-CORE INSPECTOR  /  SYSTEM-WIDE")
            .assertExists()
        compose.onNodeWithText("No bottleneck inference.", substring = true)
            .assertExists()
        compose.onNodeWithText("Two recorded signals are not available",
            substring = true).assertExists()
    }

    @Test fun contextMarkerIsAtActualSessionStartAndUsesUserProvenance() {
        val selected = report(DukoWindow(20_000L, 80_000L))
        var inspectedAt: Long? = null
        compose.setContent {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                V2PerformanceContextTimeline(
                    selected,
                    DukoSessionContext(game = "Mario Kart 8", emulator = "Eden",
                        fanProfile = "Smart", performanceMode = "Performance",
                        origin = MeasurementOrigin.USER_DECLARED),
                    sessionStartMs = 0L,
                    onInspectAt = { inspectedAt = it },
                )
            }
        }
        compose.onNodeWithText("RUN START OUTSIDE SELECTED RANGE")
            .performScrollTo().assertExists()
        compose.onNodeWithText("Game: Mario Kart 8", substring = true).assertExists()
        compose.onNodeWithText("USER-DECLARED", substring = true).assertExists()
        compose.runOnIdle { assertEquals(null, inspectedAt) }
    }

    @Test fun sessionStartMarkerOpensTrueRecordedTime() {
        var selected: Long? = null
        val window = DukoWindow(500L, 90_500L)
        compose.setContent {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                V2PerformanceContextTimeline(
                    report = report(window),
                    context = DukoSessionContext(origin = MeasurementOrigin.UNKNOWN),
                    sessionStartMs = window.startMs,
                    onInspectAt = { selected = it },
                )
            }
        }
        compose.onNodeWithText("+00:00  /  START • CONTEXT UNKNOWN")
            .performScrollTo().performClick()
        compose.runOnIdle { assertEquals(500L, selected) }
        compose.onNodeWithText("UNKNOWN / NOT AUTO-VERIFIED", substring = true)
            .assertExists()
    }
}
