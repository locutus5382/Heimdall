package com.locutus5382.heimdall.ui.v2

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.locutus5382.heimdall.R
import com.locutus5382.heimdall.recording.HeimdallRecorderService
import com.locutus5382.heimdall.recording.HudProfileStore
import com.locutus5382.heimdall.recording.HudWindowStatusHub
import com.locutus5382.heimdall.ui.HudTileDecision
import com.locutus5382.heimdall.ui.hudTileDecision
import com.locutus5382.heimdall.ui.HeimdallHudTileService

/**
 * HUD arm/disarm is separate from START recording: enable it before opening
 * Eden, then use the existing Quick Settings recording tile after Eden opens.
 * Rollback a rejected dispatch instead of lying that the HUD is armed.
 */
internal fun setHudArmed(
    context: Context, store: HudProfileStore, requested: Boolean,
): String? {
    val old = store.enabled()
    store.setEnabled(requested)
    return runCatching {
        val intent = Intent(context, HeimdallRecorderService::class.java)
            .setAction(if (requested) HeimdallRecorderService.ARM_HUD
                else HeimdallRecorderService.DISARM_HUD)
        if (requested) context.startForegroundService(intent)
        else context.startService(intent)
    }.fold(
        onSuccess = { null },
        onFailure = {
            if (requested) {
                // Starting HUD requires a foreground Service. A rejected
                // launch must not leave the interface claiming HUD is armed.
                store.setEnabled(old)
                "Android refused the HUD command: " + it.javaClass.simpleName
            } else {
                // Disabling is a local, authoritative preference. Even if
                // the OS refuses background Service dispatch, the attached
                // HUD receives the preference change and can detach.
                null
            }
        }
    )
}

/** Only Android's callback can confirm whether the tile was added. */
internal fun quickTileResultMessage(code: Int): String = when (code) {
    // Official StatusBarManager requestAddTileService result codes.
    2 -> "Heimdall HUD Quick Settings tile added."
    1 -> "Heimdall HUD Quick Settings tile is already added."
    else -> "Tile not added. Expand Quick Settings, tap Edit, and add Heimdall HUD."
}

/** Permission only gates ARM, never the ability to turn an armed HUD off. */
internal fun mayToggleHud(armed: Boolean, hasOverlayPermission: Boolean): Boolean =
    armed || hasOverlayPermission

/** Primary HUD entry point, now on LIVE rather than under diagnostics. */
@Composable
internal fun V2LiveHudEntry(compact: Boolean = false, hero: Boolean = false, onSettings: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val store = remember(context) { HudProfileStore(context.applicationContext) }
    var armed by remember(store) { mutableStateOf(store.enabled()) }
    var permission by remember(context) {
        mutableStateOf(Settings.canDrawOverlays(context))
    }
    val observedWindow by HudWindowStatusHub.state.collectAsState()
    val missingHud = hudTileDecision(armed, permission, observedWindow) ==
        HudTileDecision.RESTORE
    var issue by remember { mutableStateOf<String?>(null) }
    var detailsOpen by remember(compact) { mutableStateOf(!compact) }
    DisposableEffect(store, owner) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == "hud_enabled") armed = store.enabled()
        }
        store.prefs.registerOnSharedPreferenceChangeListener(listener)
        val resumeObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                // Users return here after granting the overlay permission.
                // Do not require a second tap before LIVE reflects reality.
                permission = Settings.canDrawOverlays(context)
                if (permission && issue == "Overlay permission is required for HUD display.") {
                    issue = null
                }
            }
        }
        owner.lifecycle.addObserver(resumeObserver)
        onDispose {
            store.prefs.unregisterOnSharedPreferenceChangeListener(listener)
            owner.lifecycle.removeObserver(resumeObserver)
        }
    }
    fun toggle() {
                permission = Settings.canDrawOverlays(context)
                // Disarm must remain reachable even after Android revokes
                // overlay permission; only new ARM requires permission.
                if (mayToggleHud(store.enabled(), permission)) {
                    val restore = hudTileDecision(store.enabled(), permission,
                        HudWindowStatusHub.state.value) == HudTileDecision.RESTORE
                    issue = setHudArmed(context, store,
                        requested = if (restore) true else !store.enabled())
                    armed = store.enabled()
                } else {
                    issue = "Overlay permission is required for HUD display."
                }
    }
    if (hero) {
        HorizonAction({
            if (!permission && !armed) {
                runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + context.packageName))) }
                    .onFailure { issue = "Overlay permission settings unavailable." }
            } else toggle()
        }) {
            Text(when {
                missingHud -> "Restore HUD"
                armed -> "Hide HUD"
                !permission -> "Allow HUD"
                else -> "Show HUD"
            })
        }
        issue?.let { Text(it,color=V2Palette.warning,fontSize=11.sp) }
        return
    }
    V2Surface {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("In-game HUD", color = V2Palette.cyan,
                fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            Text(when {
                !permission -> "Overlay access required"
                missingHud -> "Disconnected · Restore HUD"
                armed -> "Ready in game"
                else -> "Off"
            },
                color = V2Palette.muted, fontSize = 11.sp)
        }
        Row(Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val press = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            Button(interactionSource = press, enabled = armed || permission, onClick = {
                toggle()
            }, modifier = Modifier.weight(1f).then(pressFeedback(press))) {
                Text(if (missingHud) "Restore HUD"
                    else if (armed) "Hide HUD" else "Show HUD",
                    fontSize = 12.sp)
            }
            HorizonAction(onClick = onSettings, modifier = Modifier.weight(1f)) {
                Text("HUD Studio", fontSize = 12.sp)
            }
        }
        if (compact) HorizonAction(onClick = { detailsOpen = !detailsOpen }) {
            Text(if (detailsOpen) "Hide tile setup" else "Quick Settings  ▾", fontSize = 10.sp)
        }
        if (detailsOpen) {
            TileSetupButtons()
        }
        if (!permission) {
            HorizonAction(onClick = {
                runCatching {
                    context.startActivity(Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + context.packageName)
                    ))
                }.onFailure { issue = "Overlay permission settings unavailable." }
            }) { Text("GRANT OVERLAY PERMISSION", fontSize = 11.sp) }
        }
        issue?.let { Text(it, color = V2Palette.coral, fontSize = 11.sp) }
        if (!compact || detailsOpen) Text("The HUD is independent of the recorder. It does not collect " +
            "data while recording is off.", color = V2Palette.subtle, fontSize = 10.sp)
    }
}

@Composable
internal fun TileSetupButtons() {
    val context = LocalContext.current
    var feedback by remember { mutableStateOf("") }
    fun request(hud: Boolean, mark: Boolean = false) {
        val label = if (mark) "Heimdall Bookmark" else if (hud) "Heimdall HUD" else "Heimdall Record"
        val service = if (mark) com.locutus5382.heimdall.ui.BookmarkTileService::class.java else if (hud) HeimdallHudTileService::class.java
            else com.locutus5382.heimdall.ui.HeimdallTileService::class.java
        val icon = if (mark) R.drawable.ic_tile_bookmark else if (hud) R.drawable.ic_tile_hud else R.drawable.ic_tile_record
        val manual = "Open Quick Settings → Edit and add $label."
        if (Build.VERSION.SDK_INT < 33) {
            feedback = manual
            return
        }
        try {
            val manager = checkNotNull(context.getSystemService(StatusBarManager::class.java))
            manager.requestAddTileService(ComponentName(context, service), label,
                Icon.createWithResource(context, icon), context.mainExecutor) { result ->
                feedback = quickTileResultMessage(result).replace("Heimdall HUD", label)
            }
        } catch (_: RuntimeException) {
            feedback = manual
        }
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        HorizonAction({ request(false) },Modifier.weight(1f)) { Text("Add Record") }
        HorizonAction({ request(true) },Modifier.weight(1f)) { Text("Add HUD") }
    }
    HorizonAction({ request(false, mark = true) }, Modifier.fillMaxWidth()) { Text("Add Bookmark tile") }
    if (feedback.isNotBlank()) Text(feedback,color=V2Palette.muted,fontSize=12.sp)
}
