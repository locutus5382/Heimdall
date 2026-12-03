package com.locutus5382.heimdall.ui.v2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.locutus5382.heimdall.recording.DukoVisualRenderer
import com.locutus5382.heimdall.ui.ComparisonExport
import com.locutus5382.heimdall.ui.navigation.BifrostTestActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Real Bifrost export controls use the existing ViewModels' frozen snapshots.
 * A null prepare result deliberately prevents opening an Android document
 * picker, so tests verify intent/availability without creating user files.
 */
@RunWith(AndroidJUnit4::class)
class V2CompareExportActionsAndroidTest {
    @get:Rule val compose = createAndroidComposeRule<BifrostTestActivity>()

    @Test fun allAbReportFormatsAreReachableInNarrowLayout() {
        var requested = ""
        compose.setContent {
            Column(Modifier.width(310.dp).verticalScroll(rememberScrollState())) {
                V2AbTextExportActions(allowed = true,
                    onPrepare = { requested = it.name; null },
                    onResult = { _, _ -> error("No picker should be opened") },
                )
                V2VisualReportExportActions(allowed = true,
                    onPrepare = { requested = it.name; null },
                    onResult = { _, _ -> error("No picker should be opened") },
                )
            }
        }
        val choices = mapOf(
            "SAVE TXT" to ComparisonExport.TXT.name,
            "SAVE CSV" to ComparisonExport.CSV.name,
            "SAVE PDF" to DukoVisualRenderer.Format.PDF.name,
            "SAVE PNG" to DukoVisualRenderer.Format.PNG.name,
        )
        val maxRight = 310f * compose.activity.resources.displayMetrics.density
        for ((label, format) in choices) {
            val node = compose.onNodeWithText(label)
            node.performScrollTo().assertIsDisplayed()
            assertTrue("$label is clipped", node.fetchSemanticsNode().boundsInRoot.right <= maxRight + 2f)
            node.performClick()
            compose.runOnIdle { assertEquals(format, requested) }
        }
    }

    @Test fun disabledExportsCannotPrepareFiles() {
        var called = false
        compose.setContent {
            Column(Modifier.width(310.dp)) {
                V2VisualReportExportActions(allowed = false,
                    onPrepare = { called = true; null },
                    onResult = { _, _ -> error("No picker should be opened") },
                )
            }
        }
        compose.onNodeWithText("SAVE PDF")
            .assertIsDisplayed()
        compose.onNodeWithText("SAVE PNG")
            .assertIsDisplayed()
        compose.runOnIdle { assertTrue(!called) }
    }
}
