package com.locutus5382.heimdall.ui.v2

import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.saveable.rememberSaveable
import com.locutus5382.heimdall.ui.hud2.Hud2Phase
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.locutus5382.heimdall.engine.DeviceSample
import com.locutus5382.heimdall.engine.HudLayout
import com.locutus5382.heimdall.engine.HudAnchor
import com.locutus5382.heimdall.engine.HudDensity
import com.locutus5382.heimdall.engine.HudMetric
import com.locutus5382.heimdall.engine.HudMetricPreset
import com.locutus5382.heimdall.engine.HudProfile
import com.locutus5382.heimdall.engine.HudTelemetryHistory
import com.locutus5382.heimdall.recording.HudProfileStore
import com.locutus5382.heimdall.recording.HudWindowStatusHub
import com.locutus5382.heimdall.recording.HeimdallRecorderService
import com.locutus5382.heimdall.ui.hud2.HeimdallHud2
import com.locutus5382.heimdall.ui.hud2.Hud2Snapshot

/**
 * Production HUD renderer inside the real Tools/Studio. Preview values are
 * deliberately marked DEMO. Recording stays independent of Studio.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun V2ComposeHudStudio() {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val store = remember(context) { HudProfileStore(context.applicationContext) }
    var config by remember(store) { mutableStateOf(store.read()) }
    var enabled by remember(store) { mutableStateOf(store.enabled()) }
    val hudWindow by HudWindowStatusHub.state.collectAsStateWithLifecycle()
    var positionLocked by remember(store) { mutableStateOf(store.positionLocked()) }
    var anchor by remember(store) { mutableStateOf(store.anchor()) }
    var permission by remember(context) {
        mutableStateOf(Settings.canDrawOverlays(context))
    }
    var issue by remember { mutableStateOf<String?>(null) }

    DisposableEffect(store, owner) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key?.startsWith("hud_") == true) {
                config = store.read()
                enabled = store.enabled()
                positionLocked = store.positionLocked()
                anchor = store.anchor()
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
            cpuPolicyClocksMHz = mapOf("policy0" to 1400L, "policy4" to 2200L),
            cpuPolicyLimitsMHz = mapOf("policy0" to 2000L, "policy4" to 2400L),
            cpuPolicyHardwareMaxMHz = mapOf("policy0" to 2000L, "policy4" to 2800L),
            batteryPlugged = false, batteryStatus = 3,
            batteryCurrentUa = -1600000L, batteryVoltageMv = 4000, batteryChargeCounterUah = 3500000L,
        )
    }
    val preview = remember {
        Hud2Snapshot(23L, 240_000L, 120L, demoSample,
            history = List(32) { i ->
                HudTelemetryHistory.Point(
                    i * 3000L, 32.0 + (i * 3 % 29), 600L, 36.0
                )
            }, phase = Hud2Phase.RECORDING, intervalMs = 3_000L)
    }

    var slotRevision by remember { mutableStateOf(0) }
    var confirmSlot by remember { mutableStateOf<Int?>(null) }
    var lightBackdrop by rememberSaveable { mutableStateOf(false) }
    var customOpen by rememberSaveable { mutableStateOf(false) }
    var policiesOpen by rememberSaveable { mutableStateOf(false) }
    var previewLocked by rememberSaveable { mutableStateOf(false) }
    var previewRecording by rememberSaveable { mutableStateOf(true) }
    var previewMinimized by rememberSaveable { mutableStateOf(false) }
    val appearance: @Composable () -> Unit = {
    V2Surface {
        Text("APPEARANCE / HUD STUDIO",
            color = V2Palette.cyan, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        Text("Layout, text, contrast and opacity apply to the real overlay.",
            color = V2Palette.muted, fontSize = 11.sp)
        FlowRow(Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            maxItemsInEachRow = 3) {
            listOf(HudLayout.PILL, HudLayout.SPINE, HudLayout.RIBBON).forEach { layout ->
                OutlinedButton(onClick = { store.saveLayout(layout) }) {
                    Text(when (layout) {
                        HudLayout.PILL -> "GRID 2×4"
                        HudLayout.CARD -> "VERTICAL"
                        HudLayout.RIBBON -> "MICRO RIBBON"
                        HudLayout.SPINE -> "INSTRUMENT TABLE"
                    }, color = if (config.layout == layout ||
                        (layout == HudLayout.SPINE && config.layout == HudLayout.CARD))
                        V2Palette.cyan else V2Palette.muted, fontSize = 10.sp)
                }
            }
        }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { store.save(config.copy(categoryColors = !config.categoryColors)); config = store.read() }) {
                Text(if (config.categoryColors) "CATEGORY COLORS" else "WHITE VALUES")
            }
            OutlinedButton(onClick = { store.save(config.copy(showGraph = !config.showGraph)); config = store.read() }) {
                Text(if (config.showGraph) "CPU GRAPH ON" else "CPU GRAPH OFF")
            }
        }
        OutlinedButton(onClick = { store.save(config.copy(showLabels = !config.showLabels)); config = store.read() }) {
            Text(if (config.showLabels) "METRIC LABELS ON" else "METRIC LABELS OFF")
        }
        Text("POSITION", color = V2Palette.cyan, fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), maxItemsInEachRow = 3) {
            HudAnchor.entries.forEach { option ->
                FilterChip(selected = option == anchor, onClick = {
                    store.saveAnchor(option); anchor = option
                }, label = { Text(option.title, fontSize = 10.sp) })
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = config.compactLocked, onClick = {
                store.save(config.copy(compactLocked = !config.compactLocked))
            }, label = { Text("Compact when locked") })
            FilterChip(selected = config.textShadow, onClick = {
                store.save(config.copy(textShadow = !config.textShadow))
            }, label = { Text("Text shadow") })
            FilterChip(selected = config.canvasReadouts, onClick = {
                store.save(config.copy(canvasReadouts = !config.canvasReadouts))
            }, label = { Text("Canvas readouts (experimental)") })
        }
        Text("Canvas applies only to locked readouts. Controls, safety alerts and graph remain Compose. " +
            "Select Locked preview to compare. No new sensor reads.", color = V2Palette.muted, fontSize = 10.sp)
        Text("TEXT SIZE / " + (config.textScale * 100).toInt() + "%",
            color = V2Palette.cyan, fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
        Slider(
            value = config.textScale,
            onValueChange = { config = config.copy(textScale = it) },
            onValueChangeFinished = { store.save(config) },
            valueRange = .75f..1.55f,
            modifier = Modifier.fillMaxWidth(),
        )

        Text("HUD WIDTH / SCALE", color = V2Palette.cyan,
            fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
        FlowRow(Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            maxItemsInEachRow = 4) {
            listOf(.85f, 1f, 1.15f, 1.25f).forEach { width ->
                OutlinedButton(onClick = {
                    store.save(config.copy(scale = width))
                    config = store.read()
                }) {
                    Text((width * 100).toInt().toString() + "%",
                        color = if (config.scale == width) V2Palette.cyan
                            else V2Palette.muted, fontSize = 10.sp)
                }
            }
        }
        Slider(value = config.scale, onValueChange = { config = config.copy(scale = it) },
            onValueChangeFinished = { store.save(config) }, valueRange = .85f..1.25f,
            modifier = Modifier.fillMaxWidth())
        OutlinedButton(onClick = {
            store.save(config.copy(opacity = .85f, textShadow = true, categoryColors = false))
            config = store.read()
        }) { Text("HIGH CONTRAST · BRIGHT GAMES", fontSize = 11.sp) }
        Text("Sets a dark 85% panel, white values and text shadow. Android may cap touch-through opacity.",
            color = V2Palette.muted, fontSize = 10.sp)
        Text("PANEL OPACITY / " + (config.opacity * 100).toInt() + "%",
            color = V2Palette.cyan,
            fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
        FlowRow(Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            maxItemsInEachRow = 3) {
            listOf(.55f, .85f, .95f).forEach { opacity ->
                OutlinedButton(onClick = {
                    store.save(config.copy(opacity = opacity))
                    config = store.read()
                }) {
                    Text((opacity * 100).toInt().toString() + "%",
                        color = if (config.opacity == opacity) V2Palette.cyan
                            else V2Palette.muted, fontSize = 10.sp)
                }
            }
        }
        Slider(
            value = config.opacity,
            onValueChange = { config = config.copy(opacity = it) },
            onValueChangeFinished = { store.save(config) },
            valueRange = 0f.. .95f,
            modifier = Modifier.fillMaxWidth(),
        )
        Text("Battery draw is battery discharge, not system/game power. Battery time is a charge/current estimate at the observed draw, not a forecast. " +
            "Unavailable readings remain —. Width is limited by the display.",
            color = V2Palette.subtle, fontSize = 10.sp)
    }
    }
    val metrics: @Composable () -> Unit = {
        V2Surface {
        Text("SAVED HUD PROFILES", color = V2Palette.cyan, fontWeight = FontWeight.Bold, fontSize = 11.sp)
        val occupied = remember(slotRevision) { (1..3).filter(store::hasSlot) }
        (1..3).forEach { slot ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Profile $slot" + (if (slot in occupied) " · saved" else " · empty"),
                    Modifier.weight(1f), color = V2Palette.muted, fontSize = 11.sp)
                OutlinedButton(enabled = slot in occupied, onClick = {
                    store.loadSlot(slot)?.let { store.save(it); config = store.read() }
                    confirmSlot = null
                }) { Text("LOAD") }
                OutlinedButton(onClick = {
                    if (slot in occupied && confirmSlot != slot) confirmSlot = slot
                    else {
                        store.saveSlot(slot, config)
                        slotRevision++
                        confirmSlot = null
                    }
                }) { Text(if (confirmSlot == slot) "REPLACE?" else "SAVE") }
            }
        }
        Text("INFORMATION DENSITY", color = V2Palette.cyan, fontSize = 11.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val activeDensity = HudDensity.of(config)
            HudDensity.entries.forEach { density ->
                FilterChip(selected = if (density == HudDensity.CUSTOM) customOpen || activeDensity == density
                    else !customOpen && activeDensity == density, onClick = {
                    if (density == HudDensity.CUSTOM) customOpen = true
                    else { store.save(density.applyTo(config)); config = store.read(); customOpen = false }
                }, label = { Text(density.title, fontSize = 11.sp) })
            }
        }
        Text("METRIC PRESETS", color = V2Palette.cyan, fontSize = 11.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            HudMetricPreset.entries.forEach { preset ->
                OutlinedButton(onClick = { store.save(preset.applyTo(config)); config = store.read() }) {
                    Text(preset.title, fontSize = 10.sp)
                }
            }
        }
        Text("Choose up to eight readings. A missing sensor displays —. " +
            "PSI is a 10-second average; no live game FPS is claimed.",
            color = V2Palette.muted, fontSize = 10.sp)
        OutlinedButton(onClick = { customOpen = !customOpen }) {
            Text(if (customOpen) "HIDE CUSTOM METRICS" else "CUSTOMIZE METRICS")
        }
        if (customOpen) {
        Text(config.selectedMetrics().size.toString() + " / " +
            config.layout.metricLimit() + " visible slots · select or remove below",
            color = V2Palette.muted, fontSize = 11.sp)
        val selectedMetrics = remember(config) { config.selectedMetrics() }
        val groups = remember { HudMetric.entries.groupBy { metric ->
            when {
                metric.coreIndex != null -> "Individual CPU cores"
                metric.policyId != null -> "CPU policy clocks & ceilings"
                metric in listOf(HudMetric.CPU_LOAD, HudMetric.CPU_CLOCK, HudMetric.BUSIEST_CORE,
                    HudMetric.GPU_CLOCK, HudMetric.GPU_LOAD) -> "CPU & GPU"
                metric in listOf(HudMetric.CPU_TEMP, HudMetric.GPU_TEMP, HudMetric.BATTERY_TEMP,
                    HudMetric.THERMAL_STATUS, HudMetric.THERMAL_HEADROOM) -> "Thermals"
                metric in listOf(HudMetric.FREE_MEMORY, HudMetric.CPU_PSI, HudMetric.MEMORY_PSI,
                    HudMetric.MEMORY_FULL_PSI) -> "Memory & pressure"
                metric in listOf(HudMetric.ELAPSED, HudMetric.SAMPLE_COUNT) -> "Recording"
                else -> "Battery & electrical"
            }
        } }
        listOf("CPU & GPU", "Thermals", "Memory & pressure", "Battery & electrical",
            "Individual CPU cores", "CPU policy clocks & ceilings", "Recording").forEach { group ->
            if (group == "CPU policy clocks & ceilings") {
                OutlinedButton(onClick = { policiesOpen = !policiesOpen }) {
                    Text(if (policiesOpen) "Hide CPU policy metrics" else "Show CPU policy metrics", fontSize = 11.sp)
                }
            } else Text(group, color = V2Palette.muted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            if (group != "CPU policy clocks & ceilings" || policiesOpen) FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)) {
                groups[group].orEmpty().forEach { metric ->
                    val selected = metric in selectedMetrics
                    FilterChip(selected = selected, onClick = {
                        val change = config.withMetricToggled(metric)
                        if (change == null) {
                            issue = if (selected) "Keep at least one HUD metric."
                                else "Eight slots are filled. Remove a metric first."
                        } else {
                            store.save(change); config = store.read(); issue = null
                        }
                    }, label = { Text(metric.title, fontSize = 11.sp) })
                }
            }
        }
        issue?.let { Text(it, color = V2Palette.amber, fontSize = 11.sp) }
        OutlinedButton(onClick = {
            store.save(config.copy(metrics = HudMetric.defaults))
            config = store.read()
            issue = null
        }) { Text("RESTORE DEFAULT METRICS", fontSize = 10.sp) }
        Text("METRIC ORDER / FIRST EIGHT SHOWN", color = V2Palette.cyan,
            fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
        config.selectedMetrics().forEachIndexed { index, metric ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text((index + 1).toString() + ". " + metric.title,
                    modifier = Modifier.weight(1f), color = V2Palette.muted, fontSize = 11.sp)
                OutlinedButton(enabled = index > 0, onClick = {
                    store.save(config.moveMetric(metric, -1))
                    config = store.read()
                }) { Text("↑") }
                OutlinedButton(enabled = index < config.selectedMetrics().lastIndex,
                    onClick = {
                        store.save(config.moveMetric(metric, 1))
                        config = store.read()
                    }) { Text("↓") }
            }
        }
        }
    }
    }
    val controls: @Composable () -> Unit = {
        V2Surface {
            Text("OVERLAY ACCESS & CONTROLS", color = V2Palette.cyan, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
        // Critical HUD enable/disable and overlay-permission actions must
        // never disappear off-screen behind a horizontal-scroll gesture.
        FlowRow(Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            maxItemsInEachRow = 2) {
            OutlinedButton(onClick = { store.savePositionLock(!positionLocked) }) {
                Text(if (positionLocked) "UNPIN POSITION" else "PIN POSITION")
            }
            OutlinedButton(onClick = { store.saveLock(!config.locked) }) {
                Text(if (config.locked) "ENABLE TOUCHES" else "TOUCH-THROUGH")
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
                enabled = permission || enabled,
                onClick = {
                    issue = setHudArmed(context, store, !store.enabled())
                    enabled = store.enabled()
                }
            ) { Text(if (enabled) "DISABLE HUD" else "ENABLE HUD") }
        }
        Text(when {
            !permission -> "Overlay permission is optional. Recording works without it."
            !enabled -> "HUD disabled. Recording and DUKO continue normally."
            hudWindow.detachPending ->
                "HUD window detach is pending; a new window will not be created until removal succeeds."
            hudWindow.visible -> "HUD is attached and visible over another app."
            hudWindow.reason == "APP_FOREGROUND" ->
                "HUD requested and safely hidden while Heimdall is in the foreground."
            hudWindow.reason == "NOT_ATTACHED" ->
                "HUD requested but not attached. Check the overlay permission and recorder service."
            else -> "HUD requested. Open your game to use RECORD or STOP."
        }, color = V2Palette.muted, fontSize = 11.sp)
        if (enabled && permission) {
            Text(
                if (hudWindow.requested != enabled)
                    "Window status: awaiting recorder service update"
                else "Window attached: ${if (hudWindow.attached) "YES" else "NO"}" +
                    "  ·  Visible: ${if (hudWindow.visible) "YES" else "NO"}" +
                    "  ·  ${hudWindow.reason.replace('_', ' ')}",
                color = V2Palette.subtle, fontSize = 10.sp
            )
        }
        issue?.let { Text(it, color = V2Palette.coral, fontSize = 11.sp) }
        Text("Open the sliders and choose PIN POSITION to prevent movement while keeping recording buttons usable. " +
            "The padlock sends touches to your game and leaves a separate unlock button. Android 12+ may dim the locked HUD to let game taps pass. " +
            "Quick Settings and notification remain independent controls.",
            color = V2Palette.subtle, fontSize = 10.sp)
        }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        V2PageTitle("BIFROST / OVERLAY", "HUD Studio", "Configure your in-game instrument panel")
        controls()
        V2Surface {
            Text("OVERLAY PREVIEW", color = V2Palette.cyan, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = !lightBackdrop, onClick = { lightBackdrop = false }, label = { Text("Dark scene") })
                FilterChip(selected = lightBackdrop, onClick = { lightBackdrop = true }, label = { Text("Bright scene") })
                FilterChip(selected = previewLocked, onClick = { previewLocked = !previewLocked }, label = { Text("Locked preview") })
            }
            Box(Modifier.fillMaxWidth().background(
                if (lightBackdrop) Color(0xFFBAC6CB) else Color(0xFF233642),
                RoundedCornerShape(10.dp)).heightIn(min = 116.dp)
                .horizontalScroll(rememberScrollState()).padding(10.dp),
                contentAlignment = Alignment.CenterStart) {
                val lockedPreview = previewLocked || config.locked
                val previewAlpha = if (lockedPreview && android.os.Build.VERSION.SDK_INT >= 31) {
                    val manager = context.getSystemService(android.hardware.input.InputManager::class.java)
                    com.locutus5382.heimdall.engine.hudWindowAlpha(true,
                        runCatching { manager?.maximumObscuringOpacityForTouch ?: .8f }.getOrDefault(.8f))
                } else 1f
                Box(Modifier.alpha(previewAlpha)) {
                    HeimdallHud2(if (previewRecording) preview else Hud2Snapshot(0L, 0L, 0L, null), config.copy(locked = lockedPreview), positionLocked = positionLocked,
                        onStart = { previewRecording = true }, onStop = { previewRecording = false },
                        onMinimize = { previewMinimized = true }, onRestore = { previewMinimized = false },
                        minimized = previewMinimized, onLock = { previewLocked = true },
                        onProfileChange = { store.save(it); config = store.read() },
                        onPositionLock = { store.savePositionLock(!store.positionLocked()) },
                        demo = true, windowOpacity = previewAlpha)
                }
            }
            Text("Record and Stop simulate a session here. Metric and pin changes apply to the real HUD.",
                color = V2Palette.muted, fontSize = 10.sp)
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            if (maxWidth >= 640.dp) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.weight(1f)) { appearance() }
                    Box(Modifier.weight(1f)) { metrics() }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    appearance()
                    metrics()
                }
            }
        }
    }
}
