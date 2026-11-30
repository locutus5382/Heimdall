package com.locutus5382.heimdall.ui.v2

import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import com.locutus5382.heimdall.engine.DeviceSample
import com.locutus5382.heimdall.engine.HudLayout
import com.locutus5382.heimdall.engine.HudProfile
import com.locutus5382.heimdall.engine.HudTelemetryHistory
import com.locutus5382.heimdall.recording.HudProfileStore
import com.locutus5382.heimdall.ui.hud2.HeimdallHud2
import com.locutus5382.heimdall.ui.hud2.Hud2Snapshot

/**
 * Production HUD renderer inside the real Tools/Studio. Preview values are
 * deliberately marked DEMO. Recording stays independent of Studio.
 */
@Composable
internal fun V2ComposeHudStudio() {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val store = remember(context) { HudProfileStore(context.applicationContext) }
    var config by remember(store) { mutableStateOf(store.read()) }
    var enabled by remember(store) { mutableStateOf(store.enabled()) }
    var permission by remember(context) {
        mutableStateOf(Settings.canDrawOverlays(context))
    }
    var issue by remember { mutableStateOf<String?>(null) }

    DisposableEffect(store, owner) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key?.startsWith("hud_") == true) {
                config = store.read()
                enabled = store.enabled()
            }
        }
        store.prefs.registerOnSharedPreferenceChangeListener(listener)
        val events = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permission = Settings.canDrawOverlays(context)
            }
        }
        owner.lifecycle.addObserver(events)
        onDispose {
            store.prefs.unregisterOnSharedPreferenceChangeListener(listener)
            owner.lifecycle.removeObserver(events)
        }
    }

    val demoSample = remember {
        DeviceSample(
            observedAtMs = 0L,
            observedElapsedMs = 240_000L,
            cpuLoadPercent = 36.0,
            gpuLoadPercent = 45.0,
            batteryLevelPercent = 74,
            batteryTemperatureC = 36.8,
            availableMemoryMiB = 3120L,
            cpuClockMHz = 2265L,
            gpuClockMHz = 601L,
            cpuTemperatureC = 41.3,
            gpuTemperatureC = 38.9,
        )
    }
    val preview = remember {
        Hud2Snapshot(23L, 240_000L, 120L, demoSample,
            history = List(32) { i ->
                HudTelemetryHistory.Point(
                    i * 2000L, 32.0 + (i * 3 % 29), 600L, 36.0
                )
            })
    }

    V2Surface {
        Text("HUD STUDIO  /  REAL COMPOSE COMPONENTS",
            color = V2Palette.cyan, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        Text("The same layout renders in HUD Studio and over the game. " +
            "Preview uses DEMO data, not live measured values.",
            color = V2Palette.muted, fontSize = 11.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(HudLayout.PILL, HudLayout.RIBBON, HudLayout.CARD).forEach { layout ->
                OutlinedButton(onClick = { store.saveLayout(layout) }) {
                    Text(layout.title, color = if (config.layout == layout)
                        V2Palette.cyan else V2Palette.muted, fontSize = 10.sp)
                }
            }
        }
        Box(Modifier.fillMaxWidth()
            .background(V2Palette.background, RoundedCornerShape(13.dp))
            .padding(13.dp)) {
            HeimdallHud2(preview, config, demo = true)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { store.saveLock(!config.locked) }) {
                Text(if (config.locked) "UNLOCK TOUCHES" else "LOCK TOUCHES")
            }
            if (!permission) OutlinedButton(onClick = {
                runCatching {
                    context.startActivity(Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + context.packageName)
                    ))
                }.onFailure { issue = "Unable to open overlay permission" }
            }) { Text("GRANT OVERLAY PERMISSION") }
            Button(
                enabled = permission,
                onClick = {
                    store.prefs.edit().putBoolean("hud_enabled", !enabled).apply()
                    enabled = !enabled
                }
            ) { Text(if (enabled) "DISABLE HUD" else "ENABLE HUD") }
        }
        Text(if (enabled && permission)
            "HUD enabled. It appears during recording while Heimdall is in the background."
        else if (!permission)
            "Overlay permission is optional. Recording works without it."
        else "HUD disabled. Recording and DUKO continue normally.",
            color = V2Palette.muted, fontSize = 11.sp)
        issue?.let { Text(it, color = V2Palette.coral, fontSize = 11.sp) }
        Text("Locked overlay is game-touch-through; separate 48dp chip unlocks it. " +
            "Recording STOP is always available from Quick Settings and notification.",
            color = V2Palette.subtle, fontSize = 10.sp)
    }
}
