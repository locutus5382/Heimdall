package com.locutus5382.heimdall.ui.v2

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assertDoesNotExist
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

/**
 * Exercises the exact Bifrost COMPARE session selector/pager at a narrow
 * handheld layout. No recording, SQLite mutation or DUKO calculations.
 */
@RunWith(AndroidJUnit4::class)
class V2CompareSessionPickerAndroidTest {
    @get:Rule val compose = createAndroidComposeRule<BifrostTestActivity>()

    @Test fun olderAbRunCanBeSelectedWithoutHorizontalClipping() {
        var selected by mutableStateOf<Long?>(null)
        compose.setContent {
            var visible by remember { mutableIntStateOf(8) }
            Column(Modifier.width(310.dp).verticalScroll(rememberScrollState())) {
                V2RunChoiceGroup((1L..24L).toList(), selected, visible) { selected = it }
                V2RunPageControl(visible, 24, hasMore = false, loading = false) {
                    visible = (visible + 8).coerceAtMost(24)
                }
            }
        }
        compose.onNodeWithText("#15").assertDoesNotExist()
        compose.onNodeWithText("SHOW MORE RUNS").performScrollTo().performClick()
        val older = compose.onNodeWithText("#15")
        older.performScrollTo().assertIsDisplayed()
        val right = older.fetchSemanticsNode().boundsInRoot.right
        val maxRight = 310f * compose.activity.resources.displayMetrics.density
        assertTrue("Run choice clipped beyond narrow COMPARE viewport", right <= maxRight + 2f)
        older.performClick()
        compose.runOnIdle { assertEquals(15L, selected) }
    }

    @Test fun olderSelectedBaselineIsNotHiddenWithoutExplanation() {
        compose.setContent {
            Column(Modifier.width(310.dp).verticalScroll(rememberScrollState())) {
                V2RunChoiceGroup((1L..20L).toList(), 19L, 8) {}
            }
        }
        compose.onNodeWithText("Selected #19 (expand saved runs to locate)")
            .performScrollTo().assertIsDisplayed()
    }
}
