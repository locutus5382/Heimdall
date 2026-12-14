package com.locutus5382.heimdall.ui.v2

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.locutus5382.heimdall.engine.duko.DukoWindow
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Zoom is a pure visualization transform; never a new DUKO calculation.
 * All timestamps are anchored to the stored monotonic session evidence.
 */
@RunWith(AndroidJUnit4::class)
class V2TraceViewportAndroidTest {
    @Test fun cursorRepaintsReuseGeometryUntilSizeChanges() {
        val cache = V2TracePathCache()
        var builds = 0
        fun build(): androidx.compose.ui.graphics.Path { builds++; return androidx.compose.ui.graphics.Path() }
        val size = androidx.compose.ui.geometry.Size(300f, 120f)
        val first = cache.get(size, ::build)
        assertSame(first, cache.get(size, ::build))
        assertEquals(1, builds)
        assertNotSame(first, cache.get(androidx.compose.ui.geometry.Size(301f, 120f), ::build))
        assertEquals(2, builds)
    }

    @Test fun oneTimesViewportIsTheUnmodifiedAnalyzedRun() {
        val window = DukoWindow(100_000L, 220_000L)
        assertEquals(window, traceViewport(window, 1, .9f))
    }

    @Test fun zoomDoesNotReadBeforeOrAfterSelectedRange() {
        val window = DukoWindow(100_000L, 220_000L)
        val left = traceViewport(window, 4, -.1f)
        assertEquals(100_000L, left.startMs)
        assertEquals(130_000L, left.endMs)
        val right = traceViewport(window, 4, 1f)
        assertEquals(190_000L, right.startMs)
        assertEquals(220_000L, right.endMs)
        assertEquals(30_000L, right.durationMs)
    }

    @Test fun zoomAroundObservedTimeKeepsItVisible() {
        val window = DukoWindow(0L, 142_000L)
        for (cursor in listOf(0f, .1f, .48f, .88f, 1f)) {
            val viewport = traceViewport(window, 8,
                traceStartAroundCursor(cursor, 8))
            val observed = windowTimeForFraction(window, cursor)
            assertTrue("cursor " + cursor + " not visible: " + viewport,
                observed in viewport.startMs..viewport.endMs)
        }
    }

    @Test fun chartSliderMapsBackToExactSelectedTime() {
        val viewport = traceViewport(DukoWindow(0L, 120_000L), 4, .25f)
        assertEquals(30_000L, viewport.startMs)
        assertEquals(60_000L, viewport.endMs)
        assertEquals(45_000L, traceTimeAtPosition(viewport, .5f))
        assertEquals(.5f, tracePositionAtTime(viewport, 45_000L), .00001f)
    }

    @Test fun pathologicalZoomNeverCreatesInvalidWindow() {
        val tiny = DukoWindow(1L, 3L)
        val viewport = traceViewport(tiny, 8, 1f)
        assertTrue(viewport.endMs > viewport.startMs)
        assertTrue(viewport.startMs >= tiny.startMs)
        assertTrue(viewport.endMs <= tiny.endMs)
    }
}
