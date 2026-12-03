package com.locutus5382.heimdall.recording

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RecorderForegroundFailurePolicyAndroidTest {
    @Test fun rejectedStopForegroundRefreshStillAllowsDurableStop() {
        assertEquals(ForegroundFailureReaction.CONTINUE_STOP,
            foregroundFailureReaction(HeimdallRecorderService.STOP))
    }

    @Test fun rejectedHudArmIsSeparateFromRecorderStartFailure() {
        assertEquals(ForegroundFailureReaction.DISABLE_HUD,
            foregroundFailureReaction(HeimdallRecorderService.ARM_HUD))
        assertEquals(ForegroundFailureReaction.REJECT_START,
            foregroundFailureReaction(HeimdallRecorderService.START))
        assertEquals(ForegroundFailureReaction.REJECT_START,
            foregroundFailureReaction(null))
    }
}
