package com.locutus5382.heimdall.engine.duko

import org.junit.Assert.*
import org.junit.Test

class GameplayReviewTest {
    private fun sample(t: Long, watts: Double? = 5.0, load: Double = 98.0) =
        PlaySample(t,load,load,load,watts,0.0,42.0)
    private fun span(t: Long, rate: Long = 60) = PresentedSpan(t,t+2000,rate*2)
    private fun full(only: Boolean = true) = GameplayAccumulator(DukoWindow(0,120000),only,2000)

    @Test fun sameClockEfficiencyAndTrend() {
        val x = full()
        for (t in 0L until 120000L step 2000) x.frame(span(t,if (t < 60000) 60 else 30))
        for (t in 0L..120000L step 2000) x.sample(sample(t))
        val r = x.finish()
        assertEquals(9.0,r.framesPerJoule!!,1e-8)
        assertEquals(-50.0,r.driftPercent!!,1e-8)
        assertEquals(120000L,r.matchedMs)
        assertEquals(0L,r.sustainedAt[PlayMetric.GPU])
        assertEquals(45.0,r.stats.getValue(PlayMetric.FPS).mean!!,1e-8)
    }

    @Test fun interruptionsDoNotCountAsGameplay() {
        for (only in listOf(true,false)) {
            val x = full(only)
            for (t in 0L until 120000L step 2000) if (t !in 40000L until 80000L) x.frame(span(t))
            for (t in 0L..120000L step 2000) x.sample(sample(t,if (t in 42000L..78000L) 12.0 else 5.0))
            val r = x.finish()
            assertEquals(2,r.segments)
            assertEquals(if (only) 80000L else 120000L,r.includedMs)
            assertEquals(r.includedMs,r.stats.getValue(PlayMetric.POWER).coveredMs)
            assertNull(r.stats.getValue(PlayMetric.FPS).bins[90])
            assertEquals(12.0,r.framesPerJoule!!,1e-8)
            assertNull(r.driftPercent)
            if (only) assertTrue(r.sustainedAt.isEmpty())
        }
    }

    @Test fun unmatchedEdgesNeverContributeEnergy() {
        val x = full()
        for (t in 1000L..13000L step 2000) x.frame(span(t))
        for (t in 0L..16000L step 2000) x.sample(sample(t))
        val r = x.finish()
        assertEquals(10000L,r.matchedMs)
        assertEquals(12.0,r.framesPerJoule!!,1e-8)
    }

    @Test fun chargingAndLongGapsBreakContinuity() {
        val x = full()
        for (t in 0L..14000L step 2000) x.frame(span(t))
        for (t in listOf(0L,2000L,4000L,10000L,12000L,14000L,16000L))
            x.sample(sample(t,if (t == 12000L) null else 5.0))
        val r = x.finish()
        assertEquals(6000L,r.matchedMs)
        assertNull(r.framesPerJoule)
        assertEquals(10000L,r.stats.getValue(PlayMetric.CPU).coveredMs)
    }

    @Test fun rejectsOverlapsAndCrossingWindowBoundaries() {
        val x = GameplayAccumulator(DukoWindow(2000,8000),true,2000)
        x.frame(span(1000)); x.frame(span(2000)); x.frame(span(3000))
        x.frame(span(7000)); x.frame(PresentedSpan(4000,5000,1001))
        val r = x.finish()
        assertEquals(4,r.dropped)
        assertEquals(2000L,r.includedMs)
        assertNull(r.stats.getValue(PlayMetric.GPU).mean)
    }

    @Test fun noFramesNeverFallsBackToWholeRun() {
        val x = full()
        x.sample(sample(0)); x.sample(sample(2000))
        val r = x.finish()
        assertEquals(0L,r.includedMs)
        assertTrue(r.stats.values.all { it.mean == null })
    }

    @Test fun comparisonRequiresMatchingConditionsAndCoverage() {
        val x = full()
        for (t in 0L until 120000L step 2000) x.frame(span(t))
        for (t in 0L..120000L step 2000) x.sample(sample(t))
        val a = x.finish()
        val b = a.copy(framesPerJoule=9.0)
        assertEquals(-25.0,efficiencyDelta(a,b,true)!!,.0001)
        assertNull(efficiencyDelta(a,b,false))
        assertNull(efficiencyDelta(a,b.copy(matchedMs=89999L),true))
        assertNull(efficiencyDelta(a,b.copy(window=DukoWindow(0,90000L)),true))
    }

    @Test fun twoMinuteHighLoadMustBeContinuousAndSupported() {
        val x = full(false)
        for (t in 0L..120000L step 2000) x.sample(sample(t,load=if (t in 10000L..18000L) 80.0 else 96.0))
        assertTrue(x.finish().sustainedAt.isEmpty())
    }

    @Test fun briefGapsDoNotJoinAdjacentChartBins() {
        val x = GameplayAccumulator(DukoWindow(0,10000),true,1000,2)
        x.frame(PresentedSpan(0,4900,294))
        x.frame(PresentedSpan(5100,10000,294))
        val line = x.finish().stats.getValue(PlayMetric.FPS)
        assertEquals(9800L,line.coveredMs)
        assertTrue(1 in line.breaks)
    }

    @Test fun csvKeepsMissingValuesBlankAndScopesSeparate() {
        val x = full()
        val csv = gameplayCsv(listOf(10L to x.finish(),11L to full(false).finish()),30)
        assertTrue(csv.contains("A,10,measured_gameplay,30,120000,0,FPS,fps,,0"))
        assertTrue(csv.contains("B,11,device_window,30,120000,120000,EFFICIENCY,frames/J,,0"))
        assertTrue(csv.trim().lines().all { it.split(',').size == 10 })
        assertFalse(csv.contains("null"))
    }

    @Test fun streamingMatchesBufferedAcrossLongGapsAndPartialIntervals() {
        val spans = (0L until 120000L step 2000).filter { it !in 40000L..46000L }.map { span(it) }
        val a = full()
        spans.forEach(a::frame)
        val b = GameplayAccumulator(DukoWindow(0,120000),true,2000,input=spans.iterator())
        for (t in 500L..108000L step 1500) if (t !in 23000L..33000L) {
            val s = sample(t,if (t in 62000L..67000L) null else 5.0)
            a.sample(s)
            b.sample(s)
        }
        assertEquals(a.finish(),b.finish())
    }

    @Test fun twoHoursAreReadIncrementallyAndChartSizeIsFixed() {
        var consumed = 0
        val frames = (0L until 7200000L step 2000).asSequence().map { consumed++; span(it) }
        val a = GameplayAccumulator(DukoWindow(0,7200000L),true,1000,input=frames.iterator())
        for (t in 0L..7200000L step 1000) {
            a.sample(sample(t))
            assertTrue(consumed <= t / 2000 + 1)
        }
        val r = a.finish()
        assertEquals(7200000L,r.matchedMs)
        assertEquals(12.0,r.framesPerJoule!!,.0001)
        assertEquals(180,r.stats.getValue(PlayMetric.FPS).bins.size)
    }
}
