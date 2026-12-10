package com.locutus5382.heimdall.engine.duko

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Test

class DukoFrameTimeHistogramTest {
    private fun bins(vararg entries: Pair<Int, Long>): List<Long> =
        MutableList(DukoFrameTimeHistogram.REQUIRED_BIN_COUNT) { 0L }.apply {
            for ((bucket, value) in entries) this[bucket] = value
        }

    @Test fun quantilesUseActualFrameCountsNotAverageFps() {
        val result = DukoFrameTimeHistogram.analyze(
            bins(16 to 99L, 240 to 1L)
        )!!
        assertEquals(100L, result.measuredGuestFrames)
        assertEquals(17, result.medianUpperMs)
        assertEquals(17, result.p95UpperMs)
        assertEquals(17, result.p99UpperMs)
        assertEquals(241, result.p999UpperMs)
    }

    @Test fun openTailIsNotPresentedAsExactDuration() {
        val result = DukoFrameTimeHistogram.analyze(
            bins(16 to 50L, 250 to 50L)
        )!!
        assertEquals(17, result.medianUpperMs)
        assertEquals(DukoFrameTimeHistogram.OPEN_TAIL_MARKER, result.p95UpperMs)
        assertEquals(DukoFrameTimeHistogram.OPEN_TAIL_MARKER, result.p99UpperMs)
        assertEquals("≥250 ms", result.formatUpperBound(result.p99UpperMs))
        assertEquals("<17 ms", result.formatUpperBound(result.medianUpperMs))
    }

    @Test fun boundedLastBucketIsNotOpenTail() {
        val result = DukoFrameTimeHistogram.analyze(bins(249 to 100L))!!
        assertEquals(250, result.p99UpperMs)
        assertEquals("<250 ms", result.formatUpperBound(result.p99UpperMs))
    }

    @Test fun exactRanksAtLongLimit() {
        val halfRoundedUp = Long.MAX_VALUE / 2 + 1
        val result = DukoFrameTimeHistogram.analyze(
            bins(16 to halfRoundedUp, 17 to (Long.MAX_VALUE - halfRoundedUp))
        )!!
        assertEquals(17, result.medianUpperMs)
        assertEquals(18, result.p99UpperMs)
    }

    @Test fun distributionPreservesEveryFrameAtExactBandEdges() {
        val result = DukoFrameTimeHistogram.analyze(
            bins(0 to 1L, 15 to 2L, 16 to 3L, 32 to 4L, 33 to 5L,
                49 to 6L, 50 to 7L, 99 to 8L, 100 to 9L, 249 to 10L, 250 to 11L)
        )!!
        assertEquals(listOf(3L, 7L, 11L, 15L, 19L, 11L), result.bands.map { it.frames })
        assertEquals(result.measuredGuestFrames, result.bands.sumOf { it.frames })
        assertNull(result.bands.last().upperExclusiveMs)
    }

    @Test fun trimmedHistogramPreservesEmptySlowBands() {
        val result = DukoFrameTimeHistogram.analyze(List(17) { if (it == 16) 30L else 0L })!!
        assertEquals(listOf(0L, 30L, 0L, 0L, 0L, 0L), result.bands.map { it.frames })
    }

    @Test fun invalidShapesAndNegativeCountsAreUnknownNotZeros() {
        assertNull(DukoFrameTimeHistogram.analyze(emptyList()))
        assertNull(DukoFrameTimeHistogram.analyze(List(252) { 100L }))
        assertNull(DukoFrameTimeHistogram.analyze(bins(16 to -1L, 17 to 100L)))
        assertNull(DukoFrameTimeHistogram.analyze(bins(16 to 29L)))
        assertNull(DukoFrameTimeHistogram.analyze(bins(16 to Long.MAX_VALUE, 17 to 1L)))
    }

    @Test fun acceptsXendroidExportWithTrimmedTrailingZeroBuckets() {
        // Xendroid RunPerformance.frameDeltas() drops trailing zero bins.
        val trimmed = List(17) { bucket -> if (bucket == 16) 100L else 0L }
        val stats = DukoFrameTimeHistogram.analyze(trimmed)!!
        assertEquals(100L, stats.measuredGuestFrames)
        assertEquals(17, stats.medianUpperMs)
        assertEquals(17, stats.p99UpperMs)
        assertEquals(17, stats.p999UpperMs)
    }

    @Test fun acceptsThirtyMeasuredFramesAndMissingTail() {
        val result = DukoFrameTimeHistogram.analyze(bins(18 to 30L))
        assertNotNull(result)
        assertEquals(19, result!!.medianUpperMs)
        assertEquals(19, result.p999UpperMs)
    }
}
