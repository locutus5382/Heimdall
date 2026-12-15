package com.locutus5382.heimdall.ui.v2

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import com.locutus5382.heimdall.engine.HudMetricPreset
import com.locutus5382.heimdall.recording.HudProfileStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.locutus5382.heimdall.engine.HudProfile
import com.locutus5382.heimdall.engine.HudLayout
import com.locutus5382.heimdall.engine.HudMetric
import com.locutus5382.heimdall.engine.DeviceSample
import com.locutus5382.heimdall.ui.navigation.BifrostTestActivity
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
    // The test runner's generic ComponentActivity is not registered in the
    // target APK, especially after R8. Use the existing non-exported host
    // present only in debug/leanDebug manifests.
    @get:Rule val compose = createAndroidComposeRule<BifrostTestActivity>()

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
        compose.onNodeWithContentDescription("Choose metrics").performClick()
        compose.onNodeWithText("Display").performClick()
        compose.onNodeWithContentDescription("Lock HUD position").performClick()
        assertEquals(1, starts)
        assertEquals(1, positionChanges)
    }

    @Test fun touchLockUsesAccessibleIconNotAmbiguousPassText() {
        var lockTaps = 0
        compose.setContent {
            HeimdallHud2(
                state = Hud2Snapshot(sessionId = 0L,
                    elapsedMs = 0L, persistedSamples = 0L, sample = null,
                    phase = Hud2Phase.READY),
                profile = HudProfile(),
                onLock = { lockTaps++ },
            )
        }
        compose.onNodeWithText("PASS").assertDoesNotExist()
        compose.onNodeWithContentDescription(
            "Lock touches; use separate unlock chip").performClick()
        assertEquals(1, lockTaps)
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
        compose.onAllNodesWithText("—").assertCountEquals(8)
        compose.onNodeWithContentDescription("Start recording").assertDoesNotExist()
    }
    @Test fun compactGridShowsEightReadingsAndNeverExceedsSelectedSlots() {
        val sample = DeviceSample(0L, 36.0, 70, 38.0, 2000, 2100, 600,
            gpuLoadPercent = 54.0)
        compose.setContent {
            HeimdallHud2(
                state = Hud2Snapshot(1, 2000, 1, sample),
                profile = HudProfile(
                    layout = HudLayout.PILL, metrics = HudMetric.entries.toSet()),
            )
        }
        compose.onNodeWithText("CPU LOAD").assertExists()
        compose.onNodeWithText("BATTERY").assertExists()
        compose.onNodeWithText("BAT DRAW").assertExists()
        // Twelve metrics are available, but this dense layout must show only eight.
        compose.onNodeWithText("HEADROOM").assertDoesNotExist()
    }

    @Test fun experimentalCanvasOnlyReplacesLockedReadouts() {
        var locked by androidx.compose.runtime.mutableStateOf(true)
        compose.setContent {
            HeimdallHud2(state = Hud2Snapshot(1L, 3000L, 1L, null),
                profile = HudProfile(locked = locked, canvasReadouts = true))
        }
        compose.onNodeWithTag("hud-precision-canvas").assertExists()
        compose.onNodeWithContentDescription("Start recording").assertDoesNotExist()
        compose.runOnIdle { locked = false }
        compose.onNodeWithTag("hud-precision-canvas").assertDoesNotExist()
        compose.onNodeWithContentDescription("Start recording").assertExists()
    }

    @Test fun invalidPercentageReadingsAreUnknown() {
        val invalid = DeviceSample(0L, -14.0, null, null, null, -2, -1,
            gpuLoadPercent = 130.0)
        compose.setContent {
            HeimdallHud2(
                state = Hud2Snapshot(2, 2000, 1, invalid),
                profile = HudProfile(),
            )
        }
        compose.onAllNodesWithText("—").assertCountEquals(8)
        compose.onNodeWithText("-14%").assertDoesNotExist()
        compose.onNodeWithText("130%").assertDoesNotExist()
    }

    @Test fun savingPhaseOffersNoRecorderControl() {
        compose.setContent {
            HeimdallHud2(
                state = Hud2Snapshot(3, 4000, 2, null, phase = Hud2Phase.SAVING),
                profile = HudProfile(),
            )
        }
        compose.onNodeWithText("SAVING").assertExists()
        compose.onNodeWithContentDescription("Start recording").assertDoesNotExist()
        compose.onNodeWithContentDescription("Stop and save recording").assertDoesNotExist()
    }

    @Test fun drawerUpdatesVisibleReadingsAndFollowsExternalRecorderState() {
        var phase by androidx.compose.runtime.mutableStateOf(Hud2Phase.READY)
        var profile by androidx.compose.runtime.mutableStateOf(
            HudProfile(metrics = setOf(HudMetric.CPU_LOAD, HudMetric.GPU_CLOCK)))
        var stops = 0
        compose.setContent {
            HeimdallHud2(Hud2Snapshot(1L, 62_000L, 2L, null, phase = phase),
                profile, onProfileChange = { profile = it }, onStop = { stops++ })
        }
        compose.onNodeWithContentDescription("Start recording").assertExists()
        compose.onNodeWithContentDescription("Choose metrics").performClick()
        compose.onNodeWithText("CPU load").performClick()
        compose.runOnIdle {
            assertEquals(listOf(HudMetric.GPU_CLOCK), profile.selectedMetrics())
            phase = Hud2Phase.PREPARING
        }
        compose.onNodeWithContentDescription("Start recording").assertDoesNotExist()
        compose.onNodeWithContentDescription("Stop and save recording").assertDoesNotExist()
        compose.runOnIdle { phase = Hud2Phase.RECORDING }
        compose.onNodeWithContentDescription("Stop and save recording").performClick()
        compose.onNodeWithContentDescription("Close metrics").performClick()
        compose.onNodeWithText("CPU LOAD").assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(1, stops)
            phase = Hud2Phase.FINISHED
        }
        compose.onNodeWithContentDescription("Start recording").assertExists()
    }

    @Test fun presetRestoreReorderAndHideLeaveRecordingAlone() {
        val fields = listOf(HudMetric.CPU_LOAD, HudMetric.GPU_LOAD)
        var profile by androidx.compose.runtime.mutableStateOf(
            HudProfile(metrics = fields.toSet(), metricOrder = fields))
        var hides = 0
        var stops = 0
        compose.setContent {
            HeimdallHud2(Hud2Snapshot(7L, 5000L, 3L, null, phase = Hud2Phase.RECORDING),
                profile, onProfileChange = { profile = it }, onStop = { stops++ }, onHide = { hides++ })
        }
        compose.onNodeWithContentDescription("Choose metrics").performClick()
        compose.onNodeWithText("Thermal").performClick()
        compose.runOnIdle { assertEquals(HudMetric.CPU_TEMP, profile.selectedMetrics().first()) }
        compose.onNodeWithText("Custom").performClick()
        compose.runOnIdle { assertEquals(fields, profile.selectedMetrics()) }
        compose.onNodeWithText("Order").performClick()
        compose.onNodeWithContentDescription("Move CPU load down").performClick()
        compose.runOnIdle { assertEquals(fields.reversed(), profile.selectedMetrics()) }
        compose.onNodeWithText("Display").performClick()
        compose.onNodeWithText("Hide HUD").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(1, hides)
            assertEquals(0, stops)
        }
    }

    @Test fun customOrderSurvivesStoreRecreationAndPresetSwitches() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = HudProfileStore(context)
        val original = store.read()
        val fields = listOf(HudMetric.BATTERY_TEMP, HudMetric.GPU_LOAD)
        try {
            val custom = original.copy(metrics = fields.toSet(), metricOrder = fields, customMetrics = null)
            store.save(HudMetricPreset.GAMING.applyTo(custom))
            store.save(HudMetricPreset.BATTERY.applyTo(HudProfileStore(context).read()))
            val saved = HudProfileStore(context).read()
            assertEquals(fields, saved.restoreCustom().selectedMetrics())
            store.save(saved.restoreCustom())
            assertEquals(null, HudProfileStore(context).read().customMetrics)
        } finally {
            store.save(original)
        }
    }
}
