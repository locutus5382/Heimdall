package com.locutus5382.heimdall.ui.v2

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.locutus5382.heimdall.engine.HudLayout
import com.locutus5382.heimdall.engine.HudMetric
import com.locutus5382.heimdall.recording.HudProfileStore

@Composable
internal fun QuickSetupEntry(firstLaunch: Boolean, studio: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val store = remember(context) { HudProfileStore(context) }
    var visited by remember { mutableStateOf(store.prefs.getBoolean("setup_visited", false)) }
    var open by rememberSaveable { mutableStateOf(firstLaunch && !visited) }
    fun dismiss() {
        visited = true
        store.prefs.edit().putBoolean("setup_visited", true).apply()
        open = false
    }
    HorizonAction({ open = true }) { Text(if (visited) "Setup" else "Get started", color = V2Palette.cyan) }
    if (!open) return

    Dialog(onDismissRequest = { dismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(V2Palette.background).safeDrawingPadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { V2PageTitle("Set up Heimdall") }
                HorizonAction({ dismiss() }) { Text("Go to Live") }
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val wide = maxWidth >= 660.dp
                val first: @Composable () -> Unit = {
                    V2Surface {
                        Text("1   Record a scene", color = V2Palette.cyan)
                        Text("Pick emulator, driver and tuning on Live, or skip them. Add a title only if you want it in this run. Tap Record in Quick Settings while playing, then tap it again to save.",
                            color = V2Palette.text, fontSize = 14.sp)
                        Text("Tap Bookmark during a slowdown. After saving, open Analyze to find the marker. The HUD tile only controls the overlay.",
                            color = V2Palette.muted, fontSize = 13.sp)
                        TileSetupButtons()
                    }
                    V2Surface {
                        Text("2   Choose FPS if available", color = V2Palette.cyan)
                        Text("On Live, tap FPS to choose a source. You can record without FPS. A dash means there is no valid current reading.",
                            color = V2Palette.text, fontSize = 13.sp)
                    }
                }
                val second: @Composable () -> Unit = {
                    V2Surface {
                        var applied by rememberSaveable { mutableStateOf(false) }
                        Text("3   Customize the overlay", color = V2Palette.cyan)
                        Text("Replace the visible HUD metrics with CPU and GPU load, CPU and GPU temperature, battery draw and free RAM. Uses 76% opacity.",
                            color = V2Palette.text, fontSize = 13.sp)
                        HorizonAction({
                            val fields = listOf(HudMetric.CPU_LOAD, HudMetric.GPU_LOAD,
                                HudMetric.CPU_TEMP, HudMetric.GPU_TEMP, HudMetric.BATTERY_POWER,
                                HudMetric.FREE_MEMORY)
                            store.save(store.read().copy(layout = HudLayout.RIBBON, opacity = .76f,
                                customMetrics = fields, metricOrder = fields, metrics = fields.toSet(),
                                showGraph = false, showLabels = true, categoryColors = false))
                            applied = true
                        }) { Text(if (applied) "✓ Ribbon applied" else "Apply starter ribbon") }
                        Text("Save a named game profile with + New. Choose Attach current HUD to reuse this layout.",
                            color = V2Palette.muted, fontSize = 13.sp)
                        ProfileEntry()
                    }
                    V2LiveHudEntry(compact = true) {
                        dismiss()
                        studio()
                    }
                }
                if (wide) {
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp)) { first() }
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp)) { second() }
                    }
                } else {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        first()
                        second()
                    }
                }
            }
        }
    }
}

@Composable
internal fun FrameShortcut() {
    var open by rememberSaveable { mutableStateOf(false) }
    val enabled = fpsEnabled()
    val context = LocalContext.current
    val monitor = com.locutus5382.heimdall.recording.FrameMonitor
    val mode = remember(open) { monitor.mode(context) }
    val source = if (!enabled) "Off" else mode.label
    val hud = if (hudFpsEnabled()) "HUD on" else "HUD off"
    HorizonAction({ open = true }, Modifier.fillMaxWidth().semantics { contentDescription = "Frame monitoring settings" }) {
        Text(if (enabled) "FPS · $source · $hud" else "FPS off · Choose source", color = V2Palette.cyan)
    }
    if (open) Dialog(onDismissRequest = { open = false },
        properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(V2Palette.background).safeDrawingPadding().padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { V2PageTitle("Frame monitoring") }
                HorizonAction({ open = false }) { Text("Back to Live") }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { FrameSettings() }
        }
    }
}
