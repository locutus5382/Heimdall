package com.locutus5382.heimdall.engine

import org.junit.Assert.*
import org.junit.Test

class GameTrackingTest {
    private val eden = "dev.eden.eden_emulator"
    private val pulse = "com.kei.pulse"
    private val own = "com.example.heimdall"
    private fun sample(pkg: String) = FrameEvidence(5000, pkg, "test", 59.9, FrameSourceType.SURFACE_LAYER)

    @Test fun gameSwitchIsOneInterruption() {
        val track = GameTracking(false,null,own)
        assertNull(track.accept(sample(pulse),pulse).reading)
        assertNull(track.target)
        assertEquals(eden,track.accept(sample(eden),eden).reading?.app)
        assertNull(track.accept(null,null).marker)
        assertEquals("Game left foreground",track.accept(null,pulse).marker)
        assertEquals(GameTracking.Decision(null,true,null),track.accept(sample(pulse),pulse))
        assertTrue(track.accept(null,null).waiting)
        assertEquals("Game back in foreground",track.accept(null,eden).marker)
        assertEquals(eden,track.accept(sample(eden),eden).reading?.app)
        assertEquals(eden,track.target)
    }

    @Test fun staleReadingCannotPickTheInitialGame() {
        val track = GameTracking(false, null, own)
        assertNull(track.accept(sample("dev.other.app"), eden).reading)
        assertNull(track.target)
        assertEquals(eden, track.accept(sample(eden), eden).reading?.app)
    }

    @Test fun explicitChoiceAndUnknownForeground() {
        val track = GameTracking(false,eden,own)
        assertNull(track.accept(sample("dev.other.app"),null).reading)
        assertNull(track.accept(sample(eden),null).marker)
        assertNull(track.accept(null,pulse).marker)
        assertEquals(eden,track.target)
    }

    @Test fun foregroundModeAndNewSession() {
        val track = GameTracking(true,eden,own)
        assertEquals(pulse,track.accept(sample(pulse),pulse).reading?.app)
        assertNull(track.accept(sample(own),own).reading)
        assertNull(GameTracking(false,null,own).target)
    }

    @Test fun timerUsesElapsedTime() {
        assertNull(RecordingLimit.remaining(0,100,200))
        assertNull(RecordingLimit.remaining(-1,100,200))
        assertNull(RecordingLimit.remaining(30,null,200))
        assertEquals(299900L,RecordingLimit.remaining(5,100,200))
        assertEquals(0L,RecordingLimit.remaining(5,100,400000))
    }
}
