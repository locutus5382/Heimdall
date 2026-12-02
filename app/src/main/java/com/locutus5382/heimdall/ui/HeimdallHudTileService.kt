package com.locutus5382.heimdall.ui

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.locutus5382.heimdall.recording.HeimdallRecorderService
import com.locutus5382.heimdall.recording.HudProfileStore

/** HUD is a visual observer. Arming it never starts a recording or sampler. */
internal enum class HudTileDecision { ARM, DISARM, OPEN_APP }

internal fun hudTileDecision(
    armed: Boolean,
    overlayPermission: Boolean,
): HudTileDecision = when {
    !overlayPermission -> HudTileDecision.OPEN_APP
    armed -> HudTileDecision.DISARM
    else -> HudTileDecision.ARM
}

/**
 * Second Quick Settings tile. Intended Eden workflow: start game, pull QS,
 * enable HUD or start/stop recording separately. No long-running tile polling.
 * A denied background-start command rolls back preferences immediately.
 */
class HeimdallHudTileService : TileService() {
    private val store by lazy { HudProfileStore(applicationContext) }
    private var dispatching = false

    override fun onStartListening() {
        super.onStartListening()
        refresh()
    }

    override fun onClick() {
        super.onClick()
        if (isLocked) unlockAndRun { toggleHud() } else toggleHud()
    }

    private fun toggleHud() {
        if (dispatching) return
        dispatching = true
        try {
            val permission = Settings.canDrawOverlays(this)
            when (hudTileDecision(store.enabled(), permission)) {
                HudTileDecision.OPEN_APP -> {
                    openDashboard()
                    return
                }
                HudTileDecision.ARM, HudTileDecision.DISARM -> {
                    val enable = !store.enabled()
                    val prior = store.enabled()
                    store.setEnabled(enable)
                    val intent = Intent(this, HeimdallRecorderService::class.java)
                        .setAction(if (enable) HeimdallRecorderService.ARM_HUD
                            else HeimdallRecorderService.DISARM_HUD)
                    try {
                        if (enable) startForegroundService(intent)
                        else startService(intent)
                    } catch (_: Exception) {
                        // Do not announce ON if Android refuses the service.
                        store.setEnabled(prior)
                        openDashboard()
                    }
                }
            }
        } finally {
            dispatching = false
            refresh()
        }
    }

    private fun refresh() {
        val tile = qsTile ?: return
        val granted = Settings.canDrawOverlays(this)
        val armed = store.enabled() && granted
        tile.label = "Heimdall HUD"
        tile.state = if (armed) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= 29) {
            tile.subtitle = when {
                !granted -> "Grant overlay in Heimdall"
                armed -> "HUD armed · tap to hide"
                else -> "Tap to show over game"
            }
        }
        tile.updateTile()
    }

    private fun openDashboard() {
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 21, intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
