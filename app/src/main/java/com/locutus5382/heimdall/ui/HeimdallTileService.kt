package com.locutus5382.heimdall.ui

import android.Manifest
import android.app.PendingIntent
import android.graphics.drawable.Icon
import com.locutus5382.heimdall.R
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.locutus5382.heimdall.engine.RecorderStatus
import com.locutus5382.heimdall.recording.HeimdallRecorderService
import com.locutus5382.heimdall.recording.RecorderStatusHub
import com.locutus5382.heimdall.recording.SessionArchive
import com.locutus5382.heimdall.recording.TileDispatchGate
import com.locutus5382.heimdall.recording.TileCommandDecision
import com.locutus5382.heimdall.recording.decideTileCommand
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * A remote control, NEVER an independent recorder. A cold process can have
 * an unfinished SQLite row even when its in-memory status begins as Idle.
 * Both the tile label and START behavior account for that state.
 */
class HeimdallTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val archive by lazy { SessionArchive(applicationContext) }
    private val dispatchGate = TileDispatchGate()

    override fun onStartListening() {
        super.onStartListening()
        scope.launch { refreshFromDisk() }
    }

    override fun onClick() {
        super.onClick()
        if (isLocked) unlockAndRun { dispatch() } else dispatch()
    }

    private fun dispatch() {
        // Acquire synchronously, before the first suspension. A fast second
        // tap cannot issue another START while the first is checking storage.
        if (!dispatchGate.acquire()) return
        scope.launch {
            try {
                val atTap = RecorderStatusHub.state.value
                var pending: Long? = null
                var diskChecked = false
                // Only a possible START needs the SQLite safety gate. STOP
                // must remain responsive even if a vendor's disk is busy.
                if (atTap is RecorderStatus.Idle ||
                    atTap is RecorderStatus.Finished) {
                    try {
                        pending = readPendingSessionOnIo()
                        diskChecked = true
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (_: Exception) {
                        // Fail closed on storage errors, never issue START.
                    }
                }
                // IMPORTANT: after the suspension, use the *latest* state.
                // Do not turn a tapped START into STOP when a different
                // control already started a recording during the disk read.
                val decision = decideTileCommand(
                    atTap, RecorderStatusHub.state.value, diskChecked, pending)
                when (decision) {
                    TileCommandDecision.IGNORE -> {
                        refresh(pending, diskChecked)
                        return@launch
                    }
                    TileCommandDecision.REVIEW -> {
                        openDashboard()
                        refresh(pending, diskChecked)
                        return@launch
                    }
                    else -> Unit
                }
                val action = if (decision == TileCommandDecision.START)
                    HeimdallRecorderService.START else HeimdallRecorderService.STOP
                try {
                    startForegroundService(
                        Intent(this@HeimdallTileService,
                            HeimdallRecorderService::class.java).setAction(action)
                    )
                } catch (_: Exception) {
                    // Android/FGS denial is not a successful command.
                    openDashboard()
                    return@launch
                }
                refresh(pending, diskChecked)
            } finally {
                dispatchGate.release()
            }
        }
    }

    /** SQLite must never be accessed on the TileService main dispatcher. */
    private suspend fun readPendingSessionOnIo(): Long? =
        withContext(Dispatchers.IO) { archive.unfinishedSessionId() }

    private suspend fun refreshFromDisk() {
        var pending: Long? = null
        val checked = try {
            pending = readPendingSessionOnIo()
            true
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            false
        }
        refresh(pending, checked)
    }

    private fun refresh(pending: Long?, diskChecked: Boolean = true) {
        val tile = qsTile ?: return
        val status = RecorderStatusHub.state.value
        tile.label = "Heimdall Record"
        val icon = if (status is RecorderStatus.Recording) R.drawable.ic_tile_stop else R.drawable.ic_tile_record
        tile.icon = Icon.createWithResource(this, icon)
        // The tile is never shown active merely because a crashed session
        // exists. "Active" means a live engine is sampling now.
        tile.state = if (status is RecorderStatus.Recording)
            Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= 29) {
            tile.subtitle = when (status) {
                is RecorderStatus.Recording -> "Stop and save"
                is RecorderStatus.NeedsAttention -> "Session needs review"
                RecorderStatus.Preparing -> "Preparing"
                is RecorderStatus.Stopping, is RecorderStatus.Saving -> "Saving"
                else -> if (!diskChecked) "Check storage"
                        else if (pending != null) "Review session"
                        else "Start recording"
            }
        }
        tile.contentDescription = "${tile.label}, ${tile.subtitle}"
        tile.updateTile()
    }

    private fun openDashboard() {
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (Build.VERSION.SDK_INT >= 34) {
            val pi = PendingIntent.getActivity(this, 12, intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            startActivityAndCollapse(pi)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        fun notifyStatusChanged(context: android.content.Context) {
            requestListeningState(context,
                ComponentName(context, HeimdallTileService::class.java))
        }
    }
}
