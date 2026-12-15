package com.locutus5382.heimdall.ui.v2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.locutus5382.heimdall.engine.HudMetric
import com.locutus5382.heimdall.engine.HudProfile
import com.locutus5382.heimdall.recording.HudProfileStore
import com.locutus5382.heimdall.ui.navigation.BifrostTestActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Production V2 HUD Studio controls persist into the SAME profile used by
 * the overlay. No recorder Service is started and no overlay is attached.
 */
@RunWith(AndroidJUnit4::class)
class V2HudStudioControlsAndroidTest {
    @get:Rule val compose = createAndroidComposeRule<BifrostTestActivity>()

    @Test fun narrowHudStudioKeepsEnableAndTouchActionsWithinViewport() {
        val store = HudProfileStore(compose.activity.applicationContext)
        val before = store.read()
        val beforeEnabled = store.enabled()
        val beforePositionLock = store.positionLocked()
        try {
            store.save(HudProfile())
            store.setEnabled(false)
            store.savePositionLock(false)
            compose.setContent {
                // Simulate a narrow, vertically scrolling Tools pane.
                Column(Modifier.width(310.dp).verticalScroll(rememberScrollState())) {
                    V2ComposeHudStudio()
                }
            }
            for (label in listOf("PIN POSITION", "TOUCH-THROUGH", "ENABLE HUD")) {
                val control = compose.onNodeWithText(label)
                control.performScrollTo().assertIsDisplayed()
                val maxRight = 310f * compose.activity.resources.displayMetrics.density
                assertTrue(label + " is clipped horizontally",
                    control.fetchSemanticsNode().boundsInRoot.right <= maxRight + 2f)
            }
        } finally {
            store.save(before)
            store.setEnabled(beforeEnabled)
            store.savePositionLock(beforePositionLock)
        }
    }

    @Test fun panelOpacityWidthAndMetricChooserPersistWithoutRecording() {
        val store = HudProfileStore(compose.activity.applicationContext)
        val original = store.read()
        try {
            store.save(HudProfile())
            compose.setContent {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    V2ComposeHudStudio()
                }
            }
            compose.onNodeWithText("DEMO").assertExists()
            compose.onNodeWithText("Bright scene").performScrollTo().performClick()
            compose.onNodeWithText("DEMO").assertExists()
            compose.onNodeWithText("Dark scene").performScrollTo().performClick()
            compose.onNodeWithText("TEXT SIZE / 100%").performScrollTo().assertExists()
            compose.onNodeWithText("Metrics").performScrollTo().performClick()
            compose.onNodeWithText("CUSTOMIZE METRICS").performScrollTo().performClick()
            compose.onNodeWithText("Order").performScrollTo().performClick()
            compose.onNodeWithText("Display order")
                .performScrollTo().assertIsDisplayed()
            assertEquals(8, store.read().selectedMetrics().size)
            assertFalse(store.read().showGraph)
            assertTrue(store.read().categoryColors)
            compose.onNodeWithText("Appearance").performScrollTo().performClick()
            compose.onNodeWithText("CPU GRAPH OFF").performScrollTo().performClick()
            compose.waitForIdle()
            assertTrue(store.read().showGraph)
            compose.onNodeWithText("CATEGORY COLORS").performScrollTo().performClick()
            compose.waitForIdle()
            assertFalse(store.read().categoryColors)
            compose.onNodeWithText("55%").performScrollTo().performClick()
            compose.waitForIdle()
            assertEquals(.55f, store.read().opacity, .001f)
            compose.onNodeWithText("115%").performScrollTo().performClick()
            compose.waitForIdle()
            assertEquals(1.15f, store.read().scale, .001f)
            compose.onNodeWithText("Metrics").performScrollTo().performClick()
            compose.onNodeWithText("GPU clock").performScrollTo().performClick()
            compose.waitForIdle()
            assertFalse(HudMetric.GPU_CLOCK in store.read().selectedMetrics())
            compose.onNodeWithText("Battery").performScrollTo().performClick()
            compose.waitForIdle()
            assertFalse(HudMetric.BATTERY in store.read().selectedMetrics())
            assertEquals(6, store.read().selectedMetrics().size)
        } finally {
            store.save(original)
        }
    }
}
