package com.locutus5382.heimdall.ui.v2

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.locutus5382.heimdall.engine.duko.TimelinePoint
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** A cursor must never fabricate a value at an unobserved timestamp. */
@RunWith(AndroidJUnit4::class)
class V2TraceCursorAndroidTest {
    @Test fun cursorReturnsSourceBucketNotLinearInterpolation() {
        val points = listOf(
            TimelinePoint(1_000L, 10.0),
            TimelinePoint(9_000L, 90.0, continuousFromPrevious = false)
        )
        assertEquals(10.0, nearestRecordedPoint(points, 4_000L)!!.value, 0.0)
        assertEquals(90.0, nearestRecordedPoint(points, 8_500L)!!.value, 0.0)
        assertEquals(1_000L, nearestRecordedPoint(points, 5_000L)!!.elapsedMs)
    }
    @Test fun noCursorValueIsClaimedInLongMissingInterval() {
        val points = listOf(TimelinePoint(0L, 10.0),
            TimelinePoint(20_000L, 90.0, continuousFromPrevious = false))
        assertNull(nearbyRecordedPoint(points, 10_000L, toleranceMs = 4_000L))
        assertEquals(90.0,
            nearbyRecordedPoint(points, 18_000L, toleranceMs = 4_000L)!!.value,
            0.0)
    }

    @Test fun invalidReadingsAreNotCursorValues() {
        val points = listOf(TimelinePoint(1L, Double.NaN),
            TimelinePoint(10L, 42.0))
        assertEquals(10L, nearestRecordedPoint(points, 1L)!!.elapsedMs)
        assertNull(nearestRecordedPoint(listOf(TimelinePoint(1L, Double.NaN)), 5L))
        assertNull(nearestRecordedPoint(emptyList(), 5L))
    }
}
