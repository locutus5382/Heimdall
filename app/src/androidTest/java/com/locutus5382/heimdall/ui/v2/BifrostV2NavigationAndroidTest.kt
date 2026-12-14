package com.locutus5382.heimdall.ui.v2

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.locutus5382.heimdall.ui.MainActivity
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

    @Test fun recorderControlsAndAnalyticsHaveDirectPaths() {
        compose.onNodeWithText("Live observatory").assertExists()
        compose.onNodeWithText("START").assertExists()
        compose.onNodeWithText("STOP & SAVE").assertDoesNotExist()
        compose.onNodeWithContentDescription("Navigate to Analyze").performClick()
        compose.onNodeWithText("Analysis").assertExists()
        compose.onNodeWithText("DUKO / RECORDED EVIDENCE").assertExists()
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("Live observatory").assertExists()
    }

    @Test fun destinationRetainsSaveableUiStateAcrossNavigation() {
        compose.onNodeWithContentDescription("Navigate to Runs").performClick()
        compose.onNodeWithText("Find loaded runs by ID or date").assertExists()
        compose.onNodeWithText("Interrupted").performClick()
        compose.onNodeWithContentDescription("Navigate to Live").performClick()
        compose.onNodeWithContentDescription("Navigate to Runs").performClick()
        compose.onNodeWithText("Interrupted").assertExists()
        // The archive remains reachable; exact selection is checked via semantics below.
        compose.onNodeWithText("Interrupted").assertIsSelected()
    }

    @Test fun setupGoesToIndependentToolsRatherThanOldHudStudio() {
        compose.onNodeWithContentDescription("Navigate to Tools").performClick()
        compose.onNodeWithText("LOCAL DEVICE UTILITIES").assertExists()
        compose.onNodeWithText("BUILD ID").assertExists()
        compose.onNodeWithText("RUN DIAGNOSTICS").assertExists()
        compose.onNodeWithText("HUD Studio").performClick()
        compose.onNodeWithText("OVERLAY PREVIEW").assertExists()
        compose.onNodeWithText("Dark scene").assertExists()
    }
}
