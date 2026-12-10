package com.locutus5382.heimdall.recording

import com.locutus5382.heimdall.engine.RecorderStatus

/**
 * One Quick Settings tap is a fixed user intent. A concurrent recorder state
 * transition during the asynchronous SQLite check must never invert START
 * into STOP or target a different recording session.
 *
 * A new START requires a successful disk probe proving there is no unfinished
 * session. STOP does not require SQLite access: the recorder owns durability.
 */
internal enum class TileCommandDecision { START, STOP, REVIEW, IGNORE }

internal fun decideTileCommand(
    atTap: RecorderStatus,
    latest: RecorderStatus,
    diskChecked: Boolean,
    pendingSessionId: Long?,
): TileCommandDecision = when (atTap) {
    is RecorderStatus.Recording ->
        if (latest is RecorderStatus.Recording &&
            latest.sessionId == atTap.sessionId) TileCommandDecision.STOP
        else TileCommandDecision.IGNORE

    is RecorderStatus.NeedsAttention ->
        if (atTap.sessionId == null) TileCommandDecision.REVIEW
        else if (latest is RecorderStatus.NeedsAttention &&
            latest.sessionId == atTap.sessionId) TileCommandDecision.STOP
        else TileCommandDecision.IGNORE

    RecorderStatus.Idle, is RecorderStatus.Finished -> when {
        latest !is RecorderStatus.Idle &&
            latest !is RecorderStatus.Finished -> TileCommandDecision.IGNORE
        !diskChecked || pendingSessionId != null -> TileCommandDecision.REVIEW
        else -> TileCommandDecision.START
    }

    RecorderStatus.Preparing, is RecorderStatus.Stopping,
    is RecorderStatus.Saving -> TileCommandDecision.IGNORE
}
