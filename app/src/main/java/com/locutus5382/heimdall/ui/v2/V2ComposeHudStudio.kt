package com.locutus5382.heimdall.ui.v2

import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.graphics.Brush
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
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.saveable.rememberSaveable
import com.locutus5382.heimdall.ui.hud2.Hud2Phase
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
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
 * Compose preview inside Tools/Studio. Preview values are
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
    var renderer by remember(store) { mutableStateOf(store.renderer()) }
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
                renderer = store.renderer()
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

    var copySource by remember { mutableStateOf<Int?>(null) }
    var slotRevision by remember { mutableStateOf(0) }
    var confirmSlot by remember { mutableStateOf<Int?>(null) }
    var lightBackdrop by rememberSaveable { mutableStateOf(false) }
    var customOpen by rememberSaveable { mutableStateOf(false) }
    var policiesOpen by rememberSaveable { mutableStateOf(false) }
    var fitPreview by rememberSaveable { mutableStateOf(true) }
    var previewLocked by rememberSaveable { mutableStateOf(false) }
    var previewRecording by rememberSaveable { mutableStateOf(true) }
    var previewMinimized by rememberSaveable { mutableStateOf(false) }
    var editor by rememberSaveable { mutableStateOf("Appearance") }
    val appearance: @Composable () -> Unit = {
    V2Surface {
        HorizonAction(onClick = {
            val fields = listOf(HudMetric.CPU_LOAD, HudMetric.GPU_LOAD, HudMetric.CPU_TEMP, HudMetric.BATTERY_POWER)
            store.save(config.copy(layout = HudLayout.RIBBON, compactLocked = true,
                metrics = fields.toSet(), metricOrder = fields + config.metricOrder,
                customMetrics = config.customMetrics ?: config.selectedMetrics(),
                showGraph = false, canvasReadouts = false, scale = 1f))
            config = store.read()
            previewLocked = true
        }) { Text("Thin ribbon · 4 readings when locked") }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(6,8).forEach { size ->
                HorizonAction({
                    val fields = listOf(HudMetric.CPU_LOAD,HudMetric.GPU_LOAD,HudMetric.CPU_TEMP,
                        HudMetric.FREE_MEMORY,HudMetric.BATTERY_POWER,HudMetric.BUSIEST_CORE,
                        HudMetric.CPU_CLOCK,HudMetric.GPU_CLOCK).take(size)
                    store.save(config.copy(layout = HudLayout.PILL,compactLocked = true,
                        metrics = fields.toSet(),metricOrder = fields + config.metricOrder,
                        customMetrics = config.customMetrics ?: config.selectedMetrics(),
                        showGraph = false,scale = 1f))
                    config = store.read()
                    previewLocked = true
                    previewMinimized = false
                }) { Text(if (size == 6) "Compact · 6" else "Extended · 8") }
            }
        }
        Text("Layout", color = V2Palette.text, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        FlowRow(Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            maxItemsInEachRow = 3) {
            listOf(HudLayout.PILL, HudLayout.SPINE, HudLayout.RIBBON).forEach { layout ->
                val active = config.layout == layout ||
                    (layout == HudLayout.SPINE && config.layout == HudLayout.CARD)
                HorizonChoice(active, onClick = { store.saveLayout(layout) }, label = {
                    Text(when (layout) {
                        HudLayout.PILL -> "Grid"
                        HudLayout.CARD, HudLayout.SPINE -> "Table"
                        HudLayout.RIBBON -> "Ribbon"
                    })
                })
            }
        }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HorizonAction(onClick = { store.save(config.copy(categoryColors = !config.categoryColors)); config = store.read() }) {
                Text(if (config.categoryColors) "CATEGORY COLORS" else "WHITE VALUES")
            }
            HorizonAction(onClick = { store.save(config.copy(showGraph = !config.showGraph)); config = store.read() }) {
                Text(if (config.showGraph) "CPU GRAPH ON" else "CPU GRAPH OFF")
            }
        }
        HorizonAction(onClick = { store.save(config.copy(showLabels = !config.showLabels)); config = store.read() }) {
            Text(if (config.showLabels) "METRIC LABELS ON" else "METRIC LABELS OFF")
        }
        Text("POSITION", color = V2Palette.cyan, fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), maxItemsInEachRow = 3) {
            HudAnchor.entries.forEach { option ->
                HorizonChoice(selected = option == anchor, onClick = {
                    store.saveAnchor(option); anchor = option
                }, label = { Text(option.title, fontSize = 10.sp) })
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            HorizonChoice(selected = config.compactLocked, onClick = {
                store.save(config.copy(compactLocked = !config.compactLocked))
            }, label = { Text("Compact when locked") })
            HorizonChoice(selected = config.textShadow, onClick = {
                store.save(config.copy(textShadow = !config.textShadow))
            }, label = { Text("Text shadow") })
        }
        DockOptions()
        Text("GAMEPLAY RENDERER", color = V2Palette.cyan, fontSize = 11.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            com.locutus5382.heimdall.recording.HudRenderer.entries.forEach { option ->
                HorizonChoice(selected = renderer == option, onClick = { store.saveRenderer(option) },
                    label = { Text(option.title) })
            }
        }
        Text("Automatic uses Compose during testing. The Studio preview uses Compose.", fontSize = 12.sp)
        if (!renderer.native) {
            HorizonChoice(selected = config.canvasReadouts, onClick = {
                store.save(config.copy(canvasReadouts = !config.canvasReadouts))
            }, label = { Text("Canvas readouts in locked Compose HUD") })
        }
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
                HorizonAction(onClick = {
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
        HorizonAction(onClick = {
            store.save(config.copy(opacity = .85f, textShadow = true, categoryColors = false))
            config = store.read()
        }) { Text("HIGH CONTRAST · BRIGHT GAMES", fontSize = 11.sp) }
        Text("PANEL OPACITY / " + (config.opacity * 100).toInt() + "%",
            color = V2Palette.cyan,
            fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
        FlowRow(Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            maxItemsInEachRow = 3) {
            listOf(.55f, .85f, .95f).forEach { opacity ->
                HorizonAction(onClick = {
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
    }
    }
    val profiles: @Composable () -> Unit = {
        V2Surface {
        Text("SAVED HUD PROFILES", color = V2Palette.cyan, fontWeight = FontWeight.Bold, fontSize = 11.sp)
        val occupied = remember(slotRevision) { (1..6).filter(store::hasSlot) }
        if (copySource != null) HorizonAction({ copySource = null }) { Text("Copy #$copySource to an empty slot · Cancel") }
        (1..6).forEach { slot ->
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                var name by remember(slot) { mutableStateOf(store.slotName(slot)) }
                androidx.compose.material3.OutlinedTextField(value = name, onValueChange = { name = it.take(32) },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                    label = { Text("Slot $slot" + if (slot in occupied) "" else " · empty") })
                FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                if (slot in occupied && occupied.size < 6 && copySource == null)
                    HorizonAction({ copySource = slot }) { Text("Copy") }
                if (slot !in occupied && copySource != null) {
                    HorizonAction({
                        val from = copySource ?: return@HorizonAction
                        store.loadSlot(from)?.let { original ->
                            name = (store.slotName(from).take(25) + " copy")
                            store.rename(slot,name)
                            store.saveSlot(slot,original)
                            slotRevision++
                        }
                        copySource = null
                    }) { Text("Paste") }
                } else HorizonAction(enabled = slot in occupied, onClick = {
                    store.loadSlot(slot)?.let { store.save(it); config = store.read() }
                    confirmSlot = null
                }) { Text("LOAD") }
                HorizonAction(onClick = {
                    if (slot in occupied && confirmSlot != slot) confirmSlot = slot
                    else {
                        store.rename(slot, name)
                        store.saveSlot(slot, config)
                        slotRevision++
                        confirmSlot = null
                    }
                }) { Text(if (confirmSlot == slot) "REPLACE?" else "SAVE") }
                if (slot in occupied && name.isNotBlank() && name != store.slotName(slot))
                    HorizonAction({ store.rename(slot,name); slotRevision++ }) { Text("Rename") }
                }
            }
        }
        }
    }
    val metrics: @Composable () -> Unit = {
        V2Surface {
        HudFpsSwitch()
        Text("Density", color = V2Palette.cyan, fontSize = 11.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val activeDensity = HudDensity.of(config)
            HudDensity.entries.forEach { density ->
                HorizonChoice(selected = if (density == HudDensity.CUSTOM) customOpen || activeDensity == density
                    else !customOpen && activeDensity == density, onClick = {
                    if (density == HudDensity.CUSTOM) customOpen = true
                    else { store.save(density.applyTo(config)); config = store.read(); customOpen = false }
                }, label = { Text(density.title, fontSize = 11.sp) })
            }
        }
        Text("METRIC PRESETS", color = V2Palette.cyan, fontSize = 11.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (config.customMetrics != null) {
                HorizonAction(onClick = { store.save(config.restoreCustom()); config = store.read() }) {
                    Text("Restore custom", fontSize = 10.sp)
                }
            }
            HudMetricPreset.entries.forEach { preset ->
                HorizonAction(onClick = { store.save(preset.applyTo(config)); config = store.read() }) {
                    Text(preset.title, fontSize = 10.sp)
                }
            }
        }
        HorizonAction(onClick = { customOpen = !customOpen }) {
            Text(if (customOpen) "HIDE CUSTOM METRICS" else "CUSTOMIZE METRICS")
        }
        if (customOpen) {
        Text(config.selectedMetrics().size.toString() + " / " +
            config.layout.metricLimit() + " visible slots · select or remove below",
            color = V2Palette.muted, fontSize = 11.sp)
        val selectedMetrics = remember(config) { config.selectedMetrics() }
        var swap by remember(config) { mutableStateOf<HudMetric?>(null) }
        swap?.let { replacement ->
            androidx.compose.material3.AlertDialog(onDismissRequest = { swap = null },
                title = { Text("Replace with " + replacement.title) },
                text = { FlowRow(Modifier.verticalScroll(rememberScrollState())) {
                    selectedMetrics.forEach { old ->
                        HorizonAction(onClick = {
                            store.save(config.replaceSlot(old, replacement))
                            config = store.read(); swap = null; issue = null
                        }) { Text(old.title) }
                    }
                } }, confirmButton = { HorizonAction({ swap = null }) { Text("Cancel") } })
        }
        val groups = com.locutus5382.heimdall.ui.hud2.hudMetricGroups
        listOf("CPU & GPU", "Thermals", "Memory & pressure", "Battery & electrical",
            "Individual CPU cores", "CPU policy clocks & ceilings", "Recording").forEach { group ->
            if (group == "CPU policy clocks & ceilings") {
                HorizonAction(onClick = { policiesOpen = !policiesOpen }) {
                    Text(if (policiesOpen) "Hide CPU policy metrics" else "Show CPU policy metrics", fontSize = 11.sp)
                }
            } else Text(group, color = V2Palette.muted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            if (group != "CPU policy clocks & ceilings" || policiesOpen) FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)) {
                groups[group].orEmpty().forEach { metric ->
                    val selected = metric in selectedMetrics
                    HorizonChoice(selected = selected, onClick = {
                        val change = config.withMetricToggled(metric)
                        if (change == null) {
                            issue = if (selected) "Keep at least one HUD metric."
                                else { swap = metric; null }
                        } else {
                            store.save(change); config = store.read(); issue = null
                        }
                    }, label = { Text(metric.title, fontSize = 11.sp) })
                }
            }
        }
        issue?.let { Text(it, color = V2Palette.amber, fontSize = 11.sp) }
        HorizonAction(onClick = {
            store.save(config.copy(metrics = HudMetric.defaults, metricOrder = HudMetric.parseOrder(null)))
            config = store.read()
            issue = null
        }) { Text("RESTORE DEFAULT METRICS", fontSize = 10.sp) }
        }
        }
    }
    val order: @Composable () -> Unit = {
        V2Surface {
        Text("Display order", color = V2Palette.cyan,
            fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
        config.selectedMetrics().forEachIndexed { index, metric ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text((index + 1).toString() + ". " + metric.title,
                    modifier = Modifier.weight(1f), color = V2Palette.muted, fontSize = 11.sp)
                HorizonAction(enabled = index > 0, onClick = {
                    store.save(config.moveMetric(metric, -1))
                    config = store.read()
                }) { Text("↑") }
                HorizonAction(enabled = index < config.selectedMetrics().lastIndex,
                    onClick = {
                        store.save(config.moveMetric(metric, 1))
                        config = store.read()
                    }) { Text("↓") }
            }
        }
        }
    }
    val controls: @Composable () -> Unit = {
        V2Surface {
        // Critical HUD enable/disable and overlay-permission actions must
        // never disappear off-screen behind a horizontal-scroll gesture.
        FlowRow(Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            maxItemsInEachRow = 4) {
            HorizonAction(onClick = { store.savePositionLock(!positionLocked) }) {
                Text(if (positionLocked) "UNPIN POSITION" else "PIN POSITION")
            }
            HorizonAction(onClick = { store.saveLock(!config.locked) }) {
                Text(if (config.locked) "ENABLE TOUCHES" else "TOUCH-THROUGH")
            }
            if (!permission) HorizonAction(onClick = {
                runCatching {
                    context.startActivity(Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + context.packageName)
                    ))
                }.onFailure { issue = "Unable to open overlay permission" }
            }) { Text("GRANT OVERLAY PERMISSION") }
            Button(
                enabled = permission || enabled,
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = V2Palette.electric, contentColor = androidx.compose.ui.graphics.Color.White),
                onClick = {
                    issue = setHudArmed(context, store, !store.enabled())
                    enabled = store.enabled()
                }
            ) { Text(if (enabled) "DISABLE HUD" else "ENABLE HUD") }
        }
        val status = when {
            !permission -> "Overlay access required"
            !enabled -> null
            hudWindow.detachPending -> "Closing overlay…"
            hudWindow.requested != enabled -> "Updating overlay…"
            hudWindow.visible -> "HUD visible"
            hudWindow.reason == "APP_FOREGROUND" -> "Ready in game"
            hudWindow.reason == "NOT_ATTACHED" -> "HUD disconnected · Check permission and recorder"
            else -> hudWindow.reason.replace('_', ' ')
        }
        status?.let { Text(it, color = V2Palette.muted, fontSize = 11.sp) }
        issue?.let { Text(it, color = V2Palette.coral, fontSize = 11.sp) }
        }
    }
    val monitor: @Composable () -> Unit = {
        V2Surface {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("HUD Studio", Modifier.weight(1f), color = V2Palette.text,
                    fontWeight = FontWeight.Bold, fontSize = 16.sp)
                HorizonAction({ fitPreview = !fitPreview }) { Text(if (fitPreview) "Fit" else "1:1") }
                Text("   ${config.selectedMetrics().size} / ${config.layout.metricLimit()} slots",
                    color = V2Palette.muted, fontSize = 11.sp)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                HorizonChoice(selected = !lightBackdrop, onClick = { lightBackdrop = false }, label = { Text("Dark scene") })
                HorizonChoice(selected = lightBackdrop, onClick = { lightBackdrop = true }, label = { Text("Bright scene") })
                HorizonChoice(selected = previewLocked, onClick = { previewLocked = !previewLocked }, label = { Text("Locked preview") })
            }
            Box(Modifier.fillMaxWidth().background(
                Brush.linearGradient(if (lightBackdrop)
                    listOf(Color(0xFFFFE6B9), Color(0xFFB7E6FA), Color(0xFF7595BD))
                else listOf(Color(0xFF101226), Color(0xFF254554), Color(0xFF151122))),
                RoundedCornerShape(10.dp)).heightIn(min = 76.dp)
                .then(if (fitPreview) Modifier else Modifier.horizontalScroll(rememberScrollState())).padding(10.dp),
                contentAlignment = Alignment.Center) {
                val lockedPreview = previewLocked
                val previewAlpha = if (lockedPreview && android.os.Build.VERSION.SDK_INT >= 31) {
                    val manager = context.getSystemService(android.hardware.input.InputManager::class.java)
                    com.locutus5382.heimdall.engine.hudWindowAlpha(true,
                        runCatching { manager?.maximumObscuringOpacityForTouch ?: .8f }.getOrDefault(.8f))
                } else 1f
                val fit = if (!fitPreview) Modifier else Modifier.layout { measurable, bounds ->
                    val child = measurable.measure(bounds.copy(minWidth = 0, maxWidth = androidx.compose.ui.unit.Constraints.Infinity))
                    val scale = minOf(1f, bounds.maxWidth.toFloat() / child.width.coerceAtLeast(1))
                    layout((child.width * scale).toInt(), (child.height * scale).toInt()) {
                        child.placeWithLayer(0, 0) {
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f,0f)
                            scaleX = scale
                            scaleY = scale
                        }
                    }
                }
                Box(fit.alpha(previewAlpha)) {
                    HeimdallHud2(if (previewRecording) preview else Hud2Snapshot(0L, 0L, 0L, null), config.copy(locked = lockedPreview), positionLocked = positionLocked,
                        onStart = { previewRecording = true }, onStop = { previewRecording = false },
                        onMinimize = { previewMinimized = true }, onRestore = { previewMinimized = false },
                        minimized = previewMinimized, onLock = { previewLocked = true },
                        onProfileChange = { store.save(it); config = store.read() },
                        onPositionLock = { store.savePositionLock(!store.positionLocked()) },
                        demo = true, windowOpacity = previewAlpha)
                }
            }
            Text("Demo recording · Metrics and pin apply live",
                color = V2Palette.muted, fontSize = 10.sp)
        }
    }
    val edit: @Composable (Modifier) -> Unit = { body ->
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("Appearance", "Metrics", "Order", "Profiles").forEach { tab ->
                    HorizonChoice(editor == tab, onClick = {
                        editor = tab
                        confirmSlot = null
                    }, label = { Text(tab, fontSize = 11.sp) })
                }
            }
            Box(body.fillMaxWidth()) {
                when (editor) {
                    "Metrics" -> metrics()
                    "Order" -> order()
                    "Profiles" -> profiles()
                    else -> appearance()
                }
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth >= 640.dp) {
            // The screen hosting Studio already scrolls. Bound the editor so the preview
            // stays visible while adjusting long lists of sensors or appearance options.
            val limit = (LocalConfiguration.current.screenHeightDp - 148).coerceIn(180, 520).dp
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1.05f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    monitor()
                    controls()
                }
                Box(Modifier.weight(1f)) {
                    androidx.compose.runtime.key(editor) {
                        edit(Modifier.heightIn(max = limit).verticalScroll(rememberScrollState()))
                    }
                }
            }
        } else {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                monitor()
                controls()
                edit(Modifier)
            }
        }
    }
}
