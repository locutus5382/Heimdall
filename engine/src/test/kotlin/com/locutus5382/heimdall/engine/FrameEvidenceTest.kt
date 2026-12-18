package com.locutus5382.heimdall.engine

import kotlinx.coroutines.*
import com.heimdall.fps.transport.TimestatsTransport
import org.junit.Assert.*
import org.junit.Test

class FrameEvidenceTest {
    private class FakeTimestatsTransport : TimestatsTransport {
        override val id = "fixture"
        var available = true
        var sample: TimestatsSnapshot? = null
        var fail = ""
        var afterDump: String? = null
        var foreground: String? = null
        val calls = mutableListOf<String>()
        override suspend fun isAvailable() = available
        override suspend fun start(): Result<Unit> {
            calls += "start"
            return runCatching { check(fail != "start") }
        }
        override suspend fun getForegroundPackage() = foreground ?: sample?.packageName
        override suspend fun runTimestatsCommand(args: String): Result<String> {
            calls += args
            return runCatching {
                check(args != fail)
                if (args == "-dump") {
                    foreground = afterDump
                    sample!!.text
                } else ""
            }
        }
        override suspend fun stop() { calls += "stop" }
        fun provider() = SurfaceFlingerTimestatsProvider(this) { sample!!.elapsedMs }
    }
    private fun sample(time: Long, count: Long) = TimestatsSnapshot("com.test.game",time,"""
        totalFrames = 9999
        layerName = SurfaceView[com.test.game.other/Main](BLAST)#1
        totalFrames = 750
        layerName = com.test.game/Main
        totalFrames = 112
        layerName = SurfaceView[com.test.game/Main](BLAST)#3
        packageName = com.test.game
        totalFrames = $count
        present2present histogram is as below:
        16ms=3 17ms=4
    """.trimIndent())

    @Test fun switchingAppsRequiresTwoMatchingSamples() = runBlocking {
        val fake = FakeTimestatsTransport()
        val p = fake.provider()
        assertTrue(p.start())
        fake.sample = sample(1000,100)
        assertNull(p.read())
        assertTrue(p.waitReason.startsWith("First sample"))
        fake.sample = sample(3000,220)
        assertEquals(60.0, p.read()!!.fps, 0.0)
        fun other(t: Long, n: Long) = sample(t,n).let {
            it.copy(packageName="com.other.app", text=it.text.replace("com.test.game","com.other.app"))
        }
        fake.sample = other(5000,1000)
        assertNull(p.read())
        assertTrue(p.waitReason.startsWith("App changed"))
        fake.sample = other(7000,1060)
        assertEquals(30.0,p.read()!!.fps,0.0)
        fake.sample = other(9000,1060)
        assertNull(p.read())
        assertTrue(p.waitReason.startsWith("No new frames"))
        fake.sample = other(11000,4)
        assertNull(p.read())
        assertTrue(p.waitReason.startsWith("Display counter reset"))
        p.stop()
    }

    @Test fun layerSelection() {
        val s = sample(1000,90)
        val layer = requireNotNull(TimestatsParser.match(s))
        assertEquals(90L,layer.frames)
        assertEquals(4L,layer.histogram[17])
        assertNull(TimestatsParser.match(s.copy(text=s.text+"\n"+s.text)))
        assertNull(TimestatsParser.match(s.copy(packageName="com.test")))
    }
    @Test fun dropsResetAndMissingIntervals() = runBlocking {
        val fake = FakeTimestatsTransport()
        val p = fake.provider()
        assertTrue(p.start())
        fake.sample = sample(1000,100)
        assertNull(p.read())
        fake.sample = sample(2000,160)
        assertEquals(60.0,p.read()!!.fps,0.0)
        fake.sample = sample(3000,10)
        assertNull(p.read())
        fake.sample = null
        assertNull(p.read())
        fake.sample = sample(5000,90)
        assertNull(p.read())
    }
    @Test fun externalMonitorRetainsCounterOwnership() = runBlocking {
        val fake = FakeTimestatsTransport()
        val p = fake.provider()
        assertTrue(p.start())
        fake.sample = sample(1000, 900)
        assertNull(p.read())
        fake.sample = sample(2000, 5)
        assertNull(p.read())
        fake.sample = sample(3000, 65)
        assertEquals(60.0, p.read()!!.fps, 0.0)
        p.stop()
        p.stop()
        assertEquals(listOf("start", "-dump", "-dump", "-dump", "stop"), fake.calls)
    }

    @Test fun lifecycleAndFailures() = runBlocking {
        for (fail in listOf("start","")) {
            val fake = FakeTimestatsTransport().also { it.fail = fail }
            val provider = fake.provider()
            assertNull(provider.read())
            assertEquals(fail == "", runCatching { provider.start() }.isSuccess)
            runCatching { provider.stop() }
            provider.stop()
            assertEquals(listOf("start","stop"), fake.calls)
        }
        val fake = FakeTimestatsTransport().apply { available = false }
        assertFalse(fake.provider().start())
        assertTrue(fake.calls.isEmpty())
    }

    @Test fun rejectsBrokenDumpsAndCrossLayerDeltas() = runBlocking {
        val fake = FakeTimestatsTransport()
        val p = fake.provider()
        p.start()
        suspend fun read(time: Long, frames: Long, layer: String = "#3"): FrameEvidence? {
            val s = sample(time,frames)
            fake.sample = s.copy(text = s.text.replace("#3",layer))
            return p.read()
        }
        assertNull(read(0,0))
        assertNull(read(100,5))
        assertNull(read(8000,95))
        assertNull(read(9000,155,"#4"))
        fake.fail = "-dump"
        assertNull(read(10000,215))
        fake.fail = ""
        assertNull(read(11000,275))
        val value = requireNotNull(read(12000,335))
        assertEquals(FrameSourceType.SURFACE_LAYER,value.origin)
        assertEquals(60L,value.frames)
        assertEquals(1000L,value.durationMs)
        assertEquals("fixture",value.backend)
        assertNull(read(13000,10000))
        p.stop()
        assertEquals("stop", fake.calls.last())
        assertTrue(fake.calls.all { it in setOf("start","-dump","stop") })
    }

    @Test fun foregroundChangedDuringDump() = runBlocking {
        val fake = FakeTimestatsTransport()
        val p = fake.provider()
        p.start()
        fake.sample = sample(0,0)
        assertNull(p.read())
        fake.afterDump = "com.other.app"
        fake.sample = sample(1000,60)
        assertNull(p.read())
        fake.afterDump = null
        fake.foreground = null
        fake.sample = sample(2000,120)
        assertNull(p.read())
        fake.sample = sample(3000,180)
        assertEquals(60.0,p.read()!!.fps,0.0)
        p.stop()
    }

    @Test fun repeatedReadTimeoutsRecreateTransportWithoutLosingRecorder() = runBlocking {
        val controller = FpsModuleController(this, Dispatchers.Unconfined, intervalMs = 1, sampleTimeoutMs = 25)
        var started = 0
        var released = 0
        val resumed = CompletableDeferred<FrameEvidence>()
        controller.monitor({ FrameRoute.Surface }, {
            val generation = ++started
            object : FrameProvider {
                override suspend fun start() = true
                override suspend fun read(): FrameEvidence {
                    if (generation == 1) awaitCancellation()
                    return FrameEvidence(5000, "dev.eden.eden_emulator", "test", 60.0, FrameSourceType.SURFACE_LAYER)
                }
                override suspend fun stop() { released++ }
            }
        }) { value, _, _ -> if (value != null) resumed.complete(value) }
        try {
            assertEquals(60.0, withTimeout(2000) { resumed.await() }.fps, 0.0)
            assertEquals(2, started)
            assertEquals(1, released)
        } finally {
            controller.disable()
        }
    }

    @Test fun rapidRestartWaitsForRelease() = runBlocking {
        val controller = FpsModuleController(this,Dispatchers.Unconfined)
        val ready = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val restarted = CompletableDeferred<Unit>()
        val events = mutableListOf<String>()
        controller.enable({
            object : FrameProvider {
                override suspend fun start() = true
                override suspend fun read(): FrameEvidence? {
                    ready.complete(Unit)
                    awaitCancellation()
                }
                override suspend fun stop() {
                    release.await()
                    events += "released"
                }
            }
        }, { fail(it) }) { _,_ -> fail() }
        withTimeout(2000) { ready.await() }
        controller.disable()
        controller.enable({
            events += "created"
            restarted.complete(Unit)
            null
        }, {}) { _,_ -> fail() }
        yield()
        assertTrue(events.isEmpty())
        release.complete(Unit)
        withTimeout(2000) { restarted.await() }
        assertEquals(listOf("released","created"),events)
        controller.disable()
    }

    @Test fun lazyLifecycleAndCancellation() = runBlocking {
        val entered = CompletableDeferred<Unit>()
        val stopped = CompletableDeferred<Unit>()
        val controller = FpsModuleController(this,Dispatchers.Unconfined)
        var created = 0
        val factory = {
            created++
            object : FrameProvider {
                override suspend fun start() = true
                override suspend fun read(): FrameEvidence? {
                    entered.complete(Unit)
                    awaitCancellation()
                }
                override suspend fun stop() { stopped.complete(Unit) }
            }
        }
        controller.disable()
        assertEquals(0,created)
        repeat(2) { controller.enable(factory,{ fail(it) }) { _,_ -> fail() } }
        withTimeout(2000) { entered.await() }
        assertEquals(1,created)
        controller.disable()
        controller.disable()
        withTimeout(2000) { stopped.await() }
        Unit
    }

    @Test fun optionalClusterTune() {
        assertEquals(FrameSourceType.CLUSTERTUNE,FrameEvidenceValidator.cluster(true,"a.b","test",42.0,12)?.origin)
        assertNull(FrameEvidenceValidator.cluster(false,"a.b","test",60.0,12))
        assertNull(FrameEvidenceValidator.cluster(true,"a.b","test",Double.NaN,12))
    }
    @Test fun rollingMean() {
        val ring = FrameRing(2)
        ring.add(1.0)
        ring.add(50.0)
        assertEquals(55.0,ring.add(60.0),0.0)
    }
}
