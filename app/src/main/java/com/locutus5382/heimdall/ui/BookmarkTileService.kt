package com.locutus5382.heimdall.ui

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.locutus5382.heimdall.engine.RecorderStatus
import com.locutus5382.heimdall.recording.RecorderStatusHub
import com.locutus5382.heimdall.recording.RunControls
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collect

/** Only observes while the shade is open. Never starts the recorder. */
class BookmarkTileService : TileService() {
    private var watching: Job? = null
    private var shownId: Long? = null

    override fun onStartListening() {
        super.onStartListening()
        watching?.cancel()
        watching = CoroutineScope(Dispatchers.Main.immediate).launch {
            RecorderStatusHub.state.collect { status ->
                shownId = (status as? RecorderStatus.Recording)?.sessionId
                qsTile?.apply {
                    label = "Bookmark"
                    subtitle = shownId?.let { "Mark run #$it" } ?: "Start a recording first"
                    state = if (shownId == null) Tile.STATE_UNAVAILABLE else Tile.STATE_INACTIVE
                    contentDescription = "$label, $subtitle"
                    updateTile()
                }
            }
        }
    }

    override fun onClick() {
        super.onClick()
        val id = shownId ?: return
        if (isLocked) unlockAndRun { RunControls.bookmark(applicationContext, id) }
        else RunControls.bookmark(applicationContext, id)
    }

    override fun onStopListening() {
        watching?.cancel()
        shownId = null
        super.onStopListening()
    }

    override fun onDestroy() {
        watching?.cancel()
        super.onDestroy()
    }
}
