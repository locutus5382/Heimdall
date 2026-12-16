package com.locutus5382.heimdall.engine

import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class FrameRoutingTest {
    private val ct = FrameEvidence(4000,"game.test","ct",30.0,FrameSourceType.CLUSTERTUNE)
    @Test fun activeTuneHasPriorityEvenWithoutPlugin() {
        for (gate in listOf(false,true)) assertEquals(FrameRoute.Reported(ct),
            frameRoute(FpsMode.AUTO,gate,TuneObservation(true,ct)))
    }
    @Test fun unsafeOrUnknownNeverLaunches() {
        for (state in listOf(TuneObservation(true),TuneObservation(null),
            TuneObservation(true,ct.copy(fps = Double.NaN)))) {
            for (mode in FpsMode.values()) assertTrue(frameRoute(mode,true,state) is FrameRoute.Wait)
        }
        assertTrue(frameRoute(FpsMode.SURFACE,true,TuneObservation(true,ct)) is FrameRoute.Wait)
    }
    @Test fun explicitGateAndManualSelection() {
        val inactive = TuneObservation(false,ct)
        assertTrue(frameRoute(FpsMode.AUTO,false,inactive) is FrameRoute.Wait)
        assertTrue(frameRoute(FpsMode.CLUSTER,true,inactive) is FrameRoute.Wait)
        assertEquals(FrameRoute.Surface,frameRoute(FpsMode.AUTO,true,inactive))
    }
    @Test fun timeWeightedIntervalsDoNotFillGaps() {
        val stats = FrameIntervals()
        assertNull(stats.rate)
        stats.add(1000,30,1000)
        stats.add(1100,10,500)
        stats.add(4000,120,2000)
        assertEquals(50.0,stats.rate!!,0.0)
        assertEquals(60.0,stats.coverage(5000)!!,0.0)
        assertNull(stats.coverage(2000))
    }
    @Test fun switchingStopsBeforePublishAndResetsAverage() = runBlocking {
        val events = mutableListOf<String>()
        val done = CompletableDeferred<Unit>()
        var count = 0
        val owner = FpsModuleController(this,Dispatchers.Unconfined,1)
        owner.monitor({ if (++count == 1) FrameRoute.Surface else FrameRoute.Reported(ct) },{
            object: FrameProvider {
                override suspend fun start() = true
                override suspend fun read() = ct.copy(timeMs=2000,fps=60.0,origin=FrameSourceType.SURFACE_LAYER)
                override suspend fun stop() { events += "stop" }
            }
        }) { value,mean,_ ->
            events += mean.toString()
            if (value == ct) done.complete(Unit)
        }
        withTimeout(1000) { done.await() }
        owner.disable()
        assertEquals(listOf("60.0","stop","30.0"),events)
    }
    @Test fun recoversFromFailedSelectionWithoutRestartingRecording() = runBlocking {
        var count = 0
        val resumed = CompletableDeferred<Unit>()
        val owner = FpsModuleController(this,Dispatchers.Unconfined,1000,1)
        owner.monitor({
            if (++count == 1) error("test failure")
            FrameRoute.Reported(ct)
        },{ error("wrong route") }) { sample,_,status ->
            if (sample == null) assertTrue(status.contains("retrying")) else resumed.complete(Unit)
        }
        try { withTimeout(1000) { resumed.await() } } finally { owner.disable() }
        assertEquals(2,count)
    }
    @Test fun cancelWhileReadingReleasesOnce() = runBlocking {
        val owner = FpsModuleController(this,Dispatchers.Unconfined,1)
        val entered = CompletableDeferred<Unit>()
        val stopped = CompletableDeferred<Unit>()
        owner.monitor({FrameRoute.Surface},{
            object: FrameProvider {
                override suspend fun start() = true
                override suspend fun read(): FrameEvidence? { entered.complete(Unit); awaitCancellation() }
                override suspend fun stop() { assertTrue(stopped.complete(Unit)) }
            }
        }) { _,_,_ -> fail() }
        withTimeout(1000) { entered.await() }
        owner.disable()
        withTimeout(1000) { stopped.await() }
        Unit
    }
    @Test fun displayHistogramRejectsResetsAndIncompleteCounts() {
        val old = mapOf(16 to 50L,33 to 3L)
        val now = mapOf(16 to 143L,33 to 9L,66 to 1L)
        assertEquals(PresentationBins(100,16,33,33),PresentationBins.between(old,now,100))
        assertNull(PresentationBins.between(old,now,101))
        assertNull(PresentationBins.between(old,mapOf(16 to 150L),100))
        assertNull(PresentationBins.between(old,mapOf(16 to 49L,33 to 104L),100))
        assertNull(PresentationBins.between(old,mapOf(16 to 80L,33 to 3L),30)?.p99)
    }
}
