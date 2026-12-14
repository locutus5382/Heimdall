package com.locutus5382.heimdall.ui.v2

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.locutus5382.heimdall.engine.duko.DukoWindow
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/**
 * One shared cursor across all analysis tabs points to a source time.
 * It never changes original SQLite recording rows or claims interpolated
 * readings between observed chart buckets.
 */
@RunWith(AndroidJUnit4::class)
class V2TimeExplorerAndroidTest {
    @Test fun normalizedCursorUsesActiveWindowNotOriginalSessionTime() {
        val window = DukoWindow(60_000L, 180_000L)
        assertEquals(60_000L, windowTimeForFraction(window, 0f))
        assertEquals(120_000L, windowTimeForFraction(window, .5f))
        assertEquals(180_000L, windowTimeForFraction(window, 1f))
        assertEquals(.5f, windowFractionForTime(window, 120_000L), .00001f)
    }

    @Test fun sharedViewportDoesNotRecenterWhenScrubbingInsideIt() {
        assertEquals(.25f, traceStartKeepingCursor(.25f, .31f, 4), .00001f)
        assertEquals(.25f, traceStartKeepingCursor(.25f, .49f, 4), .00001f)
        assertEquals(.55f, traceStartKeepingCursor(.25f, .80f, 4), .00001f)
        assertEquals(.10f, traceStartKeepingCursor(.25f, .10f, 4), .00001f)
        assertEquals(0f, traceStartKeepingCursor(.5f, .99f, 1), .00001f)
        assertEquals(.375f, tracePanStart(.25f, 4, 1), .00001f)
        assertEquals(.75f, tracePanStart(.70f, 4, 1), .00001f)
        assertEquals(0f, tracePanStart(.10f, 4, -1), .00001f)
    }

    @Test fun observedSteppingCannotCreateInventedTime() {
        val actuallyObserved = listOf(2_000L, 4_000L, 8_000L, 10_000L)
        assertEquals(8_000L, recordedStep(actuallyObserved, 5_000L, +1))
        assertEquals(4_000L, recordedStep(actuallyObserved, 5_000L, -1))
        assertNull(recordedStep(actuallyObserved, 11_000L, +1))
        assertNull(recordedStep(actuallyObserved, 1_000L, -1))
        assertNull(recordedStep(actuallyObserved, 5_000L, 0))
    }

    @Test fun observedAxisRetainsExtremaAndDoesNotInventZero() {
        assertEquals(38.0..81.0, v2ObservedAxis(listOf(38.0, 64.0, 81.0, Double.NaN)))
        val flat = v2ObservedAxis(listOf(70.0, 70.0))
        assertTrue(flat.start < 70.0 && flat.endInclusive > 70.0)
        assertEquals(0.0..1.0, v2ObservedAxis(listOf(Double.NaN)))
    }

    @Test fun timestampsAndFractionsClampToSelectedRange() {
        val window = DukoWindow(20_000L, 100_000L)
        assertEquals(20_000L, windowTimeForFraction(window, -10f))
        assertEquals(100_000L, windowTimeForFraction(window, 10f))
        assertEquals(0f, windowFractionForTime(window, 0L), 0f)
        assertEquals(1f, windowFractionForTime(window, 180_000L), 0f)
    }
}
