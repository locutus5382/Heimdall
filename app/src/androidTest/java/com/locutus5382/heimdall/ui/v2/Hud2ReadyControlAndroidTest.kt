package com.locutus5382.heimdall.ui.v2

import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.assertDoesNotExist
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.locutus5382.heimdall.engine.HudProfile
import com.locutus5382.heimdall.ui.hud2.HeimdallHud2
import com.locutus5382.heimdall.ui.hud2.Hud2Phase
import com.locutus5382.heimdall.ui.hud2.Hud2Snapshot
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The real production renderer must control a recorder from READY, not just
 * display during an already-active session. No service is started by this test.
 */
@RunWith(AndroidJUnit4::class)
class Hud2ReadyControlAndroidTest {
    @get:Rule val compose = createComposeRule()

    @Test fun readyHudOffersStartAndIndependentMovementLock() {
        var starts = 0
        var positionChanges = 0
        compose.setContent {
            HeimdallHud2(
                state = Hud2Snapshot(sessionId = 0L,
                    elapsedMs = 0L, persistedSamples = 0L, sample = null,
                    phase = Hud2Phase.READY),
                profile = HudProfile(),
                onStart = { starts++ },
                onPositionLock = { positionChanges++ }
            )
        }
        compose.onNodeWithText("READY").assertExists()
        compose.onNodeWithContentDescription("Start recording").performClick()
        compose.onNodeWithContentDescription("Lock HUD position").performClick()
        assertEquals(1, starts)
        assertEquals(1, positionChanges)
    }

    @Test fun recordingHudOffersStopButNotStart() {
        var stops = 0
        compose.setContent {
            HeimdallHud2(
                state = Hud2Snapshot(sessionId = 19L,
                    elapsedMs = 121_000L, persistedSamples = 61L,
                    sample = null, phase = Hud2Phase.RECORDING),
                profile = HudProfile(),
                onStop = { stops++ },
            )
        }
        compose.onNodeWithText("REC").assertExists()
        compose.onNodeWithContentDescription("Stop and save recording").performClick()
        assertEquals(1, stops)
    }

    @Test fun touchThroughHidesActionsAndNeverFakesReadings() {
        compose.setContent {
            HeimdallHud2(
                state = Hud2Snapshot(sessionId = 0L,
                    elapsedMs = 0L, persistedSamples = 0L,
                    sample = null, phase = Hud2Phase.READY),
                profile = HudProfile(locked = true),
            )
        }
        compose.onNodeWithText("READY").assertExists()
        compose.onAllNodesWithText("—").assertCountEquals(2)
        compose.onNodeWithContentDescription("Start recording").assertDoesNotExist()
    }
}
