package com.locutus5382.heimdall.ui.v2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.locutus5382.heimdall.engine.duko.DukoBatteryPoint
import com.locutus5382.heimdall.engine.duko.DukoConfidence
import com.locutus5382.heimdall.engine.duko.DukoEnergy
import com.locutus5382.heimdall.engine.duko.DukoEventAccumulator
import com.locutus5382.heimdall.engine.duko.DukoSessionIntegrity
import com.locutus5382.heimdall.engine.duko.DukoSessionOutcome
import com.locutus5382.heimdall.engine.duko.DukoWindow
import com.locutus5382.heimdall.recording.DukoFoundationReport
import com.locutus5382.heimdall.ui.navigation.BifrostTestActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Events and chart share source monotonic time; no database read or write. */
@RunWith(AndroidJUnit4::class)
class V2EventCursorLinkAndroidTest {
    @get:Rule val compose = createAndroidComposeRule<BifrostTestActivity>()

    @Test fun eventActionPassesExactRecordedTimestampToTimeExplorer() {
        val window = DukoWindow(0L, 120_000L)
        val integrity = DukoSessionIntegrity(DukoSessionOutcome.COMPLETED, emptyMap())
        val energy = DukoEnergy.analyze(window, emptyList<DukoBatteryPoint>())
        val timeline = DukoEventAccumulator(window).result()
        assertTrue(timeline.events.isNotEmpty())
        val report = DukoFoundationReport(
            sessionId = 19L, window = window, integrity = integrity,
            energy = energy, thermal = emptyMap(),
            capabilitySnapshotAvailable = false,
            confidence = DukoConfidence.assess(integrity, energy),
            events = timeline,
        )
        var inspectedAt = -1L
        compose.setContent {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                V2EventExplorer(
                    report = report, fullBounds = window,
                    onInspectAt = { inspectedAt = it },
                    onWindow = { },
                )
            }
        }
        compose.onAllNodesWithText("VIEW ON CHART").onFirst()
            .performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(timeline.events.first().startMs, inspectedAt)
        }
    }
}
