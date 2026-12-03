package com.locutus5382.heimdall.ui.v2

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertDoesNotExist
import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.locutus5382.heimdall.engine.HudProfile
import com.locutus5382.heimdall.recording.HudProfileStore
import com.locutus5382.heimdall.ui.hud2.HeimdallHud2
import com.locutus5382.heimdall.ui.hud2.Hud2Phase
import com.locutus5382.heimdall.ui.hud2.Hud2Snapshot
import com.locutus5382.heimdall.ui.navigation.BifrostTestActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Real HUD renderer, without drawing a second window or starting a Service. */
@RunWith(AndroidJUnit4::class)
class Hud2MinimizedDockAndroidTest {
    @get:Rule val compose = createAndroidComposeRule<BifrostTestActivity>()

    @Test fun minimizeAndRestoreRemainSeparateFromRecorderStop() {
        var minimized by mutableStateOf(false)
        var stopCount = 0
        var dockCount = 0
        var restoreCount = 0
        compose.setContent {
            HeimdallHud2(
                state = Hud2Snapshot(sessionId = 12L,
                    elapsedMs = 62_000L, persistedSamples = 31L,
                    sample = null, phase = Hud2Phase.RECORDING),
                profile = HudProfile(),
                minimized = minimized,
                onMinimize = { dockCount++; minimized = true },
                onRestore = { restoreCount++; minimized = false },
                onStop = { stopCount++ },
            )
        }
        compose.onNodeWithContentDescription(
            "Minimize Heimdall HUD to edge dock").performClick()
        compose.onNodeWithTag("hud2-minimized").assertExists()
        compose.onNodeWithContentDescription("Stop and save recording")
            .assertDoesNotExist()
        compose.onNodeWithContentDescription("Expand Heimdall HUD").performClick()
        compose.onNodeWithTag("hud2-minimized").assertDoesNotExist()
        compose.onNodeWithContentDescription("Stop and save recording").assertExists()
        compose.runOnIdle {
            assertEquals(1, dockCount)
            assertEquals(1, restoreCount)
            assertEquals(0, stopCount)
        }
    }

    @Test fun minimizedPreferenceIsLocalAndRestorableAcrossHudRecreation() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val first = HudProfileStore(app)
        val prior = first.minimized()
        try {
            first.setMinimized(true)
            assertTrue(HudProfileStore(app).minimized())
            first.setMinimized(false)
            assertFalse(HudProfileStore(app).minimized())
        } finally {
            first.setMinimized(prior)
        }
    }
}
