package com.locutus5382.heimdall.ui.v2

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.locutus5382.heimdall.engine.duko.DukoBatteryPoint
import com.locutus5382.heimdall.engine.duko.DukoConfidence
import com.locutus5382.heimdall.engine.duko.DukoEnergy
import com.locutus5382.heimdall.engine.duko.DukoSessionIntegrity
import com.locutus5382.heimdall.engine.duko.DukoSessionOutcome
import com.locutus5382.heimdall.engine.duko.DukoWindow
import com.locutus5382.heimdall.recording.DukoFoundationReport
import com.locutus5382.heimdall.ui.navigation.BifrostTestActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Show results without inventing a score, FPS, sensor reading or game power.
 * The renderer must tolerate missing evidence and short sessions.
 */
@RunWith(AndroidJUnit4::class)
class V2ResultsPresentationAndroidTest {
    @get:Rule val compose = createAndroidComposeRule<BifrostTestActivity>()

    @Test fun missingSensorReportShowsUnknownInsteadOfFakeBenchmark() {
        val window = DukoWindow(0L, 10_000L)
        val integrity = DukoSessionIntegrity(DukoSessionOutcome.COMPLETED, emptyMap())
        val energy = DukoEnergy.analyze(window, emptyList<DukoBatteryPoint>())
        val report = DukoFoundationReport(
            sessionId = 42L, window = window, integrity = integrity,
            energy = energy, thermal = emptyMap(),
            capabilitySnapshotAvailable = false,
            confidence = DukoConfidence.assess(integrity, energy),
        )
        compose.setContent {
            androidx.compose.foundation.layout.Column {
                V2ResultsHero(report)
                V2RunContext(report, session = null, fullRun = true)
            }
        }
        compose.onNodeWithText("RUN RESULTS").assertDoesNotExist()
        compose.onNodeWithText("CPU median").assertExists()
        compose.onNodeWithText("Peak CPU temp").assertExists()
        compose.onNodeWithText("GPU median").assertExists()
        compose.onNodeWithText("Mean battery draw").assertExists()
        compose.onNodeWithText("Full run", substring = true).assertExists()
        compose.onNodeWithText("No FPS", substring = true).assertExists()
    }
}
