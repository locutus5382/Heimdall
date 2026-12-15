package com.locutus5382.heimdall.engine

import com.locutus5382.heimdall.engine.duko.DukoWindow
import org.junit.Assert.*
import org.junit.Test

class FrameWindowsTest {
    private val w = DukoWindow(100000,110000)
    private fun sample(t: Long, n: Long, ms: Long) = FramePoll(t, n*1000.0/ms, n, ms)

    @Test fun excludesStraddlingAndOutsidePolls() {
        val slice = frameWindow(w,listOf(sample(100500,60,1000),sample(103000,60,2000),
            sample(104000,60,1000),sample(111000,40,1000)),true,"test")!!
        assertEquals(2,slice.signal.samples)
        assertEquals(40.0,slice.rate,0.0)
        assertEquals(30.0,slice.coverage!!,0.0)
        assertEquals(103000L,slice.signal.minAtMs)
        assertEquals(104000L,slice.signal.maxAtMs)
    }
    @Test fun missingIntervalsBreakTheLine() {
        val points = frameWindow(w,listOf(sample(101000,30,1000),sample(102000,30,1000),
            sample(104000,60,1000)),true,"test")!!.signal.trace
        assertTrue(points[1].continuousFromPrevious)
        assertFalse(points.last().continuousFromPrevious)
    }
    @Test fun noAssumedCoverageForReportedValues() {
        val p = FramePoll(105000,30.0,null,null)
        val slice = frameWindow(w,listOf(p,p,p.copy(timeMs=106000,fps=60.0)),false,"ct")!!
        assertNull(slice.coverage)
        assertEquals(45.0,slice.rate,0.0)
        assertNull(frameWindow(w,listOf(p),true,"bad"))
    }
    @Test fun emptyAndOverlappingIntervals() {
        assertNull(frameWindow(w,emptyList(),true,"empty"))
        val slice = frameWindow(w,listOf(sample(102000,60,2000),sample(103000,120,2000)),true,"a")!!
        assertEquals(20.0,slice.coverage!!,0.0)
        assertEquals(30.0,slice.rate,0.0)
    }
    @Test fun longRecordingHasBoundedPlotAndExactExtrema() {
        val points = (1L..5000L).map { sample(it*2000,if (it==2500L) 30 else 120,2000) }
        val slice = frameWindow(DukoWindow(0,10000000),points,true,"a")!!
        assertTrue(slice.signal.trace.size <= 180)
        assertEquals(5000000L,slice.signal.minAtMs)
        assertEquals(100.0,slice.coverage!!,0.0)
    }
}
