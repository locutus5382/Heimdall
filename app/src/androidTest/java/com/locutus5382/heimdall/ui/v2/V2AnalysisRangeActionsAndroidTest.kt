package com.locutus5382.heimdall.ui.v2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.locutus5382.heimdall.ui.navigation.BifrostTestActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Real ANALYZE action layout at a narrow width, no recording or DB changes. */
@RunWith(AndroidJUnit4::class)
class V2AnalysisRangeActionsAndroidTest {
    @get:Rule val compose = createAndroidComposeRule<BifrostTestActivity>()

    @OptIn(ExperimentalLayoutApi::class)
    @Test fun presetsAndExportStayReachableInNarrowAnalyzePane() {
        var selected = ""
        compose.setContent {
            Column(Modifier.width(310.dp).verticalScroll(rememberScrollState())) {
                V2RangeActionGroup {
                    listOf("FULL RUN", "MIDDLE 80%", "LAST 50%", "SUGGESTED 1")
                        .forEach { label ->
                            OutlinedButton(onClick = { selected = label }) {
                                Text(label)
                            }
                        }
                }
                V2RangeActionGroup {
                    OutlinedButton(onClick = { selected = "APPLY RANGE" }) {
                        Text("APPLY RANGE")
                    }
                    OutlinedButton(onClick = { selected = "EXPORT RANGE CSV" }) {
                        Text("EXPORT RANGE CSV")
                    }
                }
            }
        }
        val maxRight = 310f * compose.activity.resources.displayMetrics.density
        for (label in listOf(
            "FULL RUN", "MIDDLE 80%", "LAST 50%", "SUGGESTED 1",
            "APPLY RANGE", "EXPORT RANGE CSV"
        )) {
            val control = compose.onNodeWithText(label)
            control.performScrollTo().assertIsDisplayed()
            assertTrue("$label is clipped by the pane",
                control.fetchSemanticsNode().boundsInRoot.right <= maxRight + 2f)
        }
        compose.onNodeWithText("EXPORT RANGE CSV").performClick()
        compose.runOnIdle { assertEquals("EXPORT RANGE CSV", selected) }
    }
}
