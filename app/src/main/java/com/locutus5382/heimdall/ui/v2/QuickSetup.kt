package com.locutus5382.heimdall.ui.v2

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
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
internal fun QuickSetupEntry(studio: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val store = remember(context) { HudProfileStore(context) }
    var visited by remember { mutableStateOf(store.prefs.getBoolean("setup_visited", false)) }
    var open by rememberSaveable { mutableStateOf(false) }
    HorizonAction({
        visited = true
        store.prefs.edit().putBoolean("setup_visited", true).apply()
        open = true
    }) { Text(if (visited) "Setup" else "Get started", color = V2Palette.cyan) }
    if (!open) return

    Dialog(onDismissRequest = { open = false },
        properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(V2Palette.background).safeDrawingPadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { V2PageTitle("Set up Heimdall") }
                HorizonAction({ open = false }) { Text("Done") }
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val wide = maxWidth >= 660.dp
                val first: @Composable () -> Unit = {
                    V2Surface {
                        Text("Your first recording", color = V2Palette.cyan)
                        Text("Start in Live or use Record while a game is open. Tap Record again to save, then open Analyze.",
                            color = V2Palette.text, fontSize = 14.sp)
                        Text("Use the notification to bookmark a slowdown. HUD shows or hides the overlay independently.",
                            color = V2Palette.muted, fontSize = 13.sp)
                        TileSetupButtons()
                    }
                    V2Surface {
                        Text("Optional FPS", color = V2Palette.cyan)
                        Text("In Tools → Frame monitoring, choose an available source and enable Show FPS in HUD. A dash means Heimdall is waiting for a valid reading.",
                            color = V2Palette.text, fontSize = 13.sp)
                    }
                }
                val second: @Composable () -> Unit = {
                    V2Surface {
                        var applied by rememberSaveable { mutableStateOf(false) }
                        Text("Starter ribbon", color = V2Palette.cyan)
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
                        open = false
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
