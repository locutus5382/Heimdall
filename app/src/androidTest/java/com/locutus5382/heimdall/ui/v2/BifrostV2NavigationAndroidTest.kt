package com.locutus5382.heimdall.ui.v2

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.locutus5382.heimdall.ui.MainActivity
import android.view.KeyEvent
import com.locutus5382.heimdall.ui.navigation.BifrostAction
import com.locutus5382.heimdall.engine.DeviceSample
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Test the real V2 Activity; never mount the rejected MainActivity shell.
 * The database is read-only and this test does not press START or mutate runs.
 */
@RunWith(AndroidJUnit4::class)
class BifrostV2NavigationAndroidTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @org.junit.Before fun dismissOptionalSetup() {
        if (compose.onAllNodesWithText("Go to Live").fetchSemanticsNodes().isNotEmpty())
            compose.onNodeWithText("Go to Live").performClick()
    }

    @Test fun frameOptionsAreReachableWithoutStartingRecorder() {
        compose.onNodeWithContentDescription("Frame monitoring settings")
            .performScrollTo().performClick()
        compose.onNodeWithText("Enable FPS monitoring").assertExists()
        compose.onNodeWithText("Back to Live").performClick()
        compose.onNodeWithText("Start recording").assertExists()
    }

    @Test fun recorderControlsAndAnalyticsHaveDirectPaths() {
        compose.onNodeWithText("Live monitor").assertExists()
        compose.onNodeWithText("Start recording").assertExists()
        compose.onNodeWithText("Recent runs").assertExists()
        compose.onNodeWithText("All runs  ›").performClick()
        compose.onNodeWithText("Reorder").assertExists()
        compose.onNodeWithContentDescription("Navigate to Live").performClick()
        compose.onNodeWithText("Stop & save").assertDoesNotExist()
        compose.onNodeWithContentDescription("Navigate to Analyze").performClick()
        compose.onNodeWithText("External").assertExists()
        compose.onNodeWithText("DUKO / RECORDED EVIDENCE").assertDoesNotExist()
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("Live monitor").assertExists()
    }

    @Test fun destinationRetainsSaveableUiStateAcrossNavigation() {
        compose.onNodeWithContentDescription("Navigate to Runs").performClick()
        compose.onNodeWithText("Reorder").assertExists()
        val compact=compose.onAllNodesWithText("Search & filters",substring=true).fetchSemanticsNodes()
        if (compact.isNotEmpty()) compose.onNodeWithText("Search & filters",substring=true).performClick()
        compose.onNodeWithText("Interrupted").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Navigate to Live").performClick()
        compose.onNodeWithContentDescription("Navigate to Runs").performClick()
        compose.onNodeWithText("Interrupted").assertExists()
        // The archive remains reachable; exact selection is checked via semantics below.
        compose.onNodeWithText("Interrupted").assertIsSelected()
    }

    @Test fun setupGoesToIndependentToolsRatherThanOldHudStudio() {
        compose.onNodeWithContentDescription("Navigate to Tools").performClick()
        compose.onNodeWithText("Diagnostics").assertExists()
        compose.onNodeWithText("BUILD ID").assertExists()
        compose.onNodeWithText("RUN DIAGNOSTICS").assertExists()
        compose.onNodeWithText("HUD Studio").performScrollTo().performClick()
        compose.onNodeWithText("Bright scene").assertExists()
        compose.onNodeWithText("Dark scene").assertExists()
    }

    @Test fun guideSearchAndContextDrawer() {
        compose.onNodeWithContentDescription("Navigate to Tools").performClick()
        compose.onNodeWithText("Measurement guide").performScrollTo().performClick()
        compose.onNodeWithText("Search the measurement guide").performTextInput("P95")
        compose.onNodeWithText("Statistics and graphs").performScrollTo().performClick()
        compose.onNodeWithText("How to read it").assertExists()
        compose.onNodeWithText("Frame monitoring").performScrollTo().performClick()
        compose.onNodeWithContentDescription("About FPS and frame pacing").performScrollTo().performClick()
        compose.onNodeWithText("Keep in mind").assertExists()
        compose.onNodeWithText("Close").performClick()
        compose.onNodeWithText("Enable FPS monitoring").assertExists()
    }

    @Test fun shouldersWrapAcrossAllFiveDestinations() {
        val tabs = BifrostV2Destination.entries
        tabs.forEachIndexed { index, tab ->
            assertEquals(tabs[(index + 1) % tabs.size], controllerDestination(tab, BifrostAction.NEXT_TAB))
            assertEquals(tabs[(index + tabs.size - 1) % tabs.size], controllerDestination(tab, BifrostAction.PREVIOUS_TAB))
            assertEquals(BifrostV2Destination.RUNS, controllerDestination(tab, BifrostAction.CONTEXT_BLADE))
        }
    }

    @Test fun gamepadLaunchesRunsAndReturnsFromStudio() {
        fun press(key: Int) {
            compose.waitForIdle()
            compose.activityRule.scenario.onActivity { activity ->
                activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
                activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
            }
        }
        press(KeyEvent.KEYCODE_BUTTON_X)
        compose.onNodeWithText("Reorder").assertExists()
        press(KeyEvent.KEYCODE_BUTTON_Y)
        compose.onNodeWithText("Back to Runs").assertExists()
        press(KeyEvent.KEYCODE_BUTTON_B)
        compose.onNodeWithText("Reorder").assertExists()
        press(KeyEvent.KEYCODE_BUTTON_R1)
        compose.onNodeWithContentDescription("Navigate to Compare").assertIsSelected()
    }

    @Test fun livePlotStoresOnlyUsableReadings() {
        val sample = DeviceSample(1L, Double.NaN, 30, null, null, null, null,
            observedElapsedMs = 18000L, gpuLoadPercent = 40.0, cpuTemperatureC = 80.0,
            batteryCurrentUa = -1_000_000L, batteryVoltageMv = 4000, batteryPlugged = false)
        val point = livePoint(sample)
        assertEquals(18000L, point.time)
        assertNull(point.reading(0))
        assertEquals(40.0, point.reading(1)!!, 0.0)
        assertEquals(80.0, point.reading(2)!!, 0.0)
        assertEquals(4.0, point.reading(3)!!, 0.0)
        assertNull(livePoint(sample.copy(batteryPlugged = true)).watts)
    }

    @Test fun localNamesKeepRecordedTagsAndNeverTransferToAReusedId() {
        val run = com.locutus5382.heimdall.recording.SavedSession(
            7, 1000, 9000, 8, game = "Test game", emulator = "Eden")
        assertEquals("Test game · Eden", run.runName(emptyMap()))
        assertEquals("#7 · Docked", run.runCaption(mapOf(7L to "Docked")))
        assertEquals("Test game · Eden", run.runName(mapOf(7L to "")))
        assertNotEquals(run.nameKey, run.copy(startedAtMs = 9000).nameKey)
        assertEquals("Peanuts Native", normalizedRunName("  Peanuts\n  Native  "))
        assertEquals("Run #7", run.copy(game = "", emulator = "").runCaption(emptyMap()))
    }

    @Test fun liveRangesUsePercentBoundsAndPreserveMissingSensors() {
        val points = listOf(LivePoint(0, 3.0, null, 41.0, 0.0),
            LivePoint(3000, 15.0, null, 42.0, 1.0))
        assertEquals(0.0 to 100.0, liveRange(points, 0))
        assertNull(liveRange(points, 1))
        assertEquals(40.0 to 43.0, liveRange(points, 2))
        assertEquals(0.0, liveRange(points, 3)!!.first, 0.0)
        assertNull(liveRange(emptyList(), 2))
    }
}
