package com.locutus5382.heimdall.ui

import android.app.PendingIntent
import android.graphics.drawable.Icon
import com.locutus5382.heimdall.R
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.locutus5382.heimdall.engine.HudWindowTruth
import com.locutus5382.heimdall.recording.HeimdallRecorderService
import com.locutus5382.heimdall.recording.HudProfileStore
import com.locutus5382.heimdall.recording.HudWindowStatusHub

/** HUD is a visual observer. Arming it never starts a recording or sampler. */
internal enum class HudTileDecision { ARM, DISARM, RESTORE, OPEN_APP }

/**
 * Saved preference alone cannot prove an overlay survived a process restart.
 * A newly created TileService has no overlay observer in this process yet:
 * an armed preference plus no process-local window request means RESTORE.
 * The APP_FOREGROUND state is an intentional hidden overlay, not a crash.
 */
internal fun hudTileDecision(
    armed: Boolean,
    overlayPermission: Boolean,
    window: HudWindowTruth? = null,
): HudTileDecision = when {
    armed && !overlayPermission -> HudTileDecision.DISARM
    !overlayPermission -> HudTileDecision.OPEN_APP
    !armed -> HudTileDecision.ARM
    window != null && (!window.requested ||
        window.reason == "NOT_ATTACHED") -> HudTileDecision.RESTORE
    else -> HudTileDecision.DISARM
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
            val decision = hudTileDecision(store.enabled(), permission,
                HudWindowStatusHub.state.value)
            when (decision) {
                HudTileDecision.OPEN_APP -> {
                    openDashboard()
                    return
                }
                HudTileDecision.ARM, HudTileDecision.DISARM,
                HudTileDecision.RESTORE -> {
                    val enable = decision != HudTileDecision.DISARM
                    val prior = store.enabled()
                    if (decision != HudTileDecision.RESTORE) store.setEnabled(enable)
                    val intent = Intent(this, HeimdallRecorderService::class.java)
                        .setAction(if (enable) HeimdallRecorderService.ARM_HUD
                            else HeimdallRecorderService.DISARM_HUD)
                    try {
                        if (enable) startForegroundService(intent)
                        else startService(intent)
                    } catch (_: Exception) {
                        if (enable) {
                            // Rejected ARM rolls back new preference changes.
                            // RESTORE leaves the original request intact and
                            // a future tile tap can retry recovery.
                            if (decision == HudTileDecision.ARM)
                                store.setEnabled(prior)
                            openDashboard()
                        }
                        // DISARM remains authoritative even if Android refuses
                        // to deliver a background Service command.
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
        val preference = store.enabled()
        val decision = hudTileDecision(preference, granted,
            HudWindowStatusHub.state.value)
        val armed = preference && granted &&
            decision != HudTileDecision.RESTORE
        tile.label = "Heimdall HUD"
        tile.icon = Icon.createWithResource(this, R.drawable.ic_tile_hud)
        tile.state = if (armed) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= 29) {
            tile.subtitle = when {
                !granted && preference -> "Disarm HUD"
                !granted -> "Allow overlay"
                decision == HudTileDecision.RESTORE -> "Restore overlay"
                armed -> "Hide overlay"
                else -> "Show overlay"
            }
        }
        tile.contentDescription = "${tile.label}, ${tile.subtitle}"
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
