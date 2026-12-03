package com.locutus5382.heimdall.recording

/**
 * Separate HUD arming / START lifecycle from durable STOP obligations.
 * STOP must not be discarded because Android denies an FGS refresh.
 */
internal enum class ForegroundFailureReaction {
    CONTINUE_STOP, DISABLE_HUD, REJECT_START
}

internal fun foregroundFailureReaction(action: String?): ForegroundFailureReaction =
    when (action) {
        HeimdallRecorderService.STOP -> ForegroundFailureReaction.CONTINUE_STOP
        HeimdallRecorderService.ARM_HUD -> ForegroundFailureReaction.DISABLE_HUD
        else -> ForegroundFailureReaction.REJECT_START
    }
