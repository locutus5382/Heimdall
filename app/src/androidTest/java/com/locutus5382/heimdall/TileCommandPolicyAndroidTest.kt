package com.locutus5382.heimdall

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.locutus5382.heimdall.engine.RecorderStatus
import com.locutus5382.heimdall.recording.TileCommandDecision
import com.locutus5382.heimdall.recording.decideTileCommand
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TileCommandPolicyAndroidTest {
    private fun next(
        tapped: RecorderStatus,
        latest: RecorderStatus = tapped,
        checked: Boolean = false,
        unfinished: Long? = null,
    ) = decideTileCommand(tapped, latest, checked, unfinished)

    @Test fun startNeedsVerifiedEmptyStorage() {
        assertEquals(TileCommandDecision.REVIEW, next(RecorderStatus.Idle))
        assertEquals(TileCommandDecision.REVIEW,
            next(RecorderStatus.Idle, checked = true, unfinished = 51L))
        assertEquals(TileCommandDecision.START,
            next(RecorderStatus.Idle, checked = true))
        assertEquals(TileCommandDecision.START,
            next(RecorderStatus.Finished(48, 30), checked = true))
    }

    @Test fun tapStartMustNeverBecomeStopDuringDiskSuspension() {
        assertEquals(TileCommandDecision.IGNORE,
            next(RecorderStatus.Idle, RecorderStatus.Recording(70L, 10L), true))
        assertEquals(TileCommandDecision.IGNORE,
            next(RecorderStatus.Finished(48, 30), RecorderStatus.Preparing, true))
        assertEquals(TileCommandDecision.IGNORE,
            next(RecorderStatus.Idle,
                RecorderStatus.NeedsAttention(80L, "UNFINISHED_SESSION"), true))
    }

    @Test fun stopIgnoresDiskAndCannotTargetADifferentSession() {
        assertEquals(TileCommandDecision.STOP,
            next(RecorderStatus.Recording(8L, 12L)))
        assertEquals(TileCommandDecision.IGNORE,
            next(RecorderStatus.Recording(8L, 12L),
                RecorderStatus.Recording(9L, 1L)))
        assertEquals(TileCommandDecision.IGNORE,
            next(RecorderStatus.Recording(8L, 12L), RecorderStatus.Idle))
    }

    @Test fun recoveryAndBusyPhasesRemainSafe() {
        val review = RecorderStatus.NeedsAttention(51L, "STOP_NOT_DURABLE")
        assertEquals(TileCommandDecision.STOP, next(review))
        assertEquals(TileCommandDecision.REVIEW,
            next(RecorderStatus.NeedsAttention(null, "STORAGE_UNAVAILABLE")))
        assertEquals(TileCommandDecision.IGNORE,
            next(RecorderStatus.Stopping(51L)))
        assertEquals(TileCommandDecision.IGNORE,
            next(RecorderStatus.Saving(51L)))
    }
}
