package com.locutus5382.heimdall.ui.v2

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import com.locutus5382.heimdall.engine.FpsMode
import com.locutus5382.heimdall.engine.FrameSourceType
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.locutus5382.heimdall.recording.*
import kotlinx.coroutines.CancellationException
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner

// A preference listener needs no coroutine while monitoring is disabled.
@Composable
private fun frameFlag(key: String, fallback: Boolean): Boolean {
    val settings = FrameMonitor.prefs(LocalContext.current.applicationContext)
    var value by remember(settings,key) { mutableStateOf(settings.getBoolean(key,fallback)) }
    DisposableEffect(settings,key) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { prefs, changed ->
            if (changed == key || changed == null) value = prefs.getBoolean(key,fallback)
        }
        settings.registerOnSharedPreferenceChangeListener(listener)
        value = settings.getBoolean(key,fallback)
        onDispose { settings.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return value
}

@Composable
internal fun fpsEnabled() = frameFlag("enabled",false)

@Composable
internal fun hudFpsEnabled() = fpsEnabled() && frameFlag("hud",true)

@Composable
internal fun HudFpsSwitch() {
    if (!fpsEnabled()) return
    val context = LocalContext.current.applicationContext
    val visible = frameFlag("hud",true)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Show FPS in HUD",Modifier.weight(1f),color = V2Palette.text)
        Switch(checked = visible, onCheckedChange = { FrameMonitor.setHudVisible(context,it) })
    }
}

@Composable
internal fun FrameSettings() {
    val context = LocalContext.current.applicationContext
    val settings = FrameMonitor.prefs(context)
    val enabled = fpsEnabled()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> FrameMonitor.preview(context,true)
                Lifecycle.Event.ON_STOP -> FrameMonitor.preview(context,false)
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            FrameMonitor.preview(context,false)
        }
    }
    V2Surface {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MetricInfo(com.locutus5382.heimdall.engine.GuideTopic.FPS)
            Text("Enable FPS monitoring",Modifier.weight(1f),color = V2Palette.text)
            Switch(checked = enabled, onCheckedChange = {
                settings.edit().putBoolean("enabled",it).apply()
                FrameMonitor.refresh(context)
            })
        }

        Text("Preview here or monitor during recording. Surface-layer FPS requires a connected transport. Saved readings include package names.",
            color = V2Palette.muted,fontSize = 12.sp)
        if (enabled) {
            HudFpsSwitch()
            GameTrackingPanel()
            Text("The expanded HUD shows FPS during recording. A dash means no valid reading yet.",
                color=V2Palette.muted,fontSize=12.sp)
            val live by FrameMonitor.live.collectAsStateWithLifecycle()
            val status by FrameMonitor.statusText.collectAsStateWithLifecycle()
            var source by remember { mutableStateOf(FrameMonitor.mode(context)) }
            var diagnostics by remember { mutableStateOf(false) }
            val plugin = FrameMonitor.hasPlugin
            var allowed by remember { mutableStateOf(settings.getBoolean("plugin_allowed",false)) }
            if (plugin) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Read existing display statistics", Modifier.weight(1f), color = V2Palette.text)
                    Switch(checked = allowed, onCheckedChange = {
                        allowed = it
                        settings.edit().putBoolean("plugin_allowed",it).apply()
                        FrameMonitor.refresh(context)
                    })
                }
                Text("May use elevated access and reset shared display statistics. Enable only for a trusted provider.",
                    color = V2Palette.muted,fontSize = 11.sp)
            }
            Text("Live source",color = V2Palette.text)
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FpsMode.values().filter { it != FpsMode.SURFACE || plugin && allowed }.forEach { mode ->
                    HorizonChoice(source == mode, {
                        source = mode
                        settings.edit().putString("source",mode.name).apply()
                        FrameMonitor.refresh(context)
                    }, { Text(mode.label) })
                }
            }
            if (source == FpsMode.SURFACE && (!allowed || !plugin))
                Text("Presented FPS unavailable. Select Automatic or ClusterTune.",color = V2Palette.muted)
            Text("Automatic prefers active ClusterTune. Its reading age is unknown. Presented FPS only reads existing counters. If no one has enabled them, FPS may stay blank. Heimdall never resets them.",
                color=V2Palette.muted,fontSize=11.sp)
            for ((key,label) in listOf("save" to "Save FPS with runs",
                "dashboard" to "Show FPS on Live")) {
                var value by remember(key) { mutableStateOf(settings.getBoolean(key,true)) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(label,Modifier.weight(1f),color = V2Palette.text)
                    Switch(checked=value,onCheckedChange = {
                        settings.edit().putBoolean(key,it).apply()
                        value = it
                    })
                }
            }
            Text(status,color=V2Palette.muted)
            live?.let { Text("${formatV2Number(it.value.fps)} FPS · Recent mean ${formatV2Number(it.mean)}",
                color=V2Palette.cyan) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HorizonAction({ diagnostics = !diagnostics }) { Text(if (diagnostics) "Close diagnostics" else "Diagnostics") }
                HorizonAction({ FrameMonitor.refresh(context) }) { Text("Retry") }
            }
            if (diagnostics) {
                val health by FrameMonitor.health.collectAsStateWithLifecycle()
                Text("Since last start · ${health.valid} valid / ${health.attempts} checks · ${health.switches} changes",
                    color = V2Palette.text,fontSize = 12.sp)
                Text("Last source · ${health.source ?: "—"}",color=V2Palette.muted,fontSize=12.sp)
                live?.value?.pacing?.let { bins ->
                    Text("Display interval bins · ${bins.count} samples · P50 ${bins.median} ms · P95 ${bins.p95} ms" +
                        (bins.p99?.let { " · P99 $it ms" } ?: ""),color=V2Palette.muted,fontSize=11.sp)
                }
                health.lastMs?.let { last ->
                    val age by produceState(0L,last) {
                        while (true) {
                            value = (android.os.SystemClock.elapsedRealtime()-last).coerceAtLeast(0L)
                            kotlinx.coroutines.delay(1000)
                        }
                    }
                    Text("Last successful poll ${age / 1000}s ago",color=V2Palette.muted,fontSize=12.sp)
                }
            }
        }
    }
}

@Composable
internal fun LiveFps(session: Long) {
    if (!fpsEnabled() || !frameFlag("dashboard",true)) return
    val current by FrameMonitor.live.collectAsStateWithLifecycle()
    val reading = current?.takeIf { it.session == session }
    if (reading == null) {
        val reason by FrameMonitor.statusText.collectAsStateWithLifecycle()
        Text("FPS — · $reason", color=V2Palette.muted,fontSize=12.sp)
        return
    }
    val label = if (reading.value.origin == FrameSourceType.SURFACE_LAYER) "Presented" else "ClusterTune"
    Text("$label · ${formatV2Number(reading.value.fps)} FPS    Recent mean ${formatV2Number(reading.mean)}    ${reading.value.app}",
        color=V2Palette.cyan,fontSize=13.sp)
}

@Composable
internal fun rememberFpsTrace(id: Long?): FpsTrace? {
    val app = LocalContext.current.applicationContext
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    if (id == null) return null
    return key(id) {
        produceState<FpsTrace?>(null,id,lifecycle) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                try {
                    value = FrameMonitor.history(app,id)
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    value = FpsTrace("FPS history unavailable",emptyList())
                }
                // Drop the chart on STOP even if Compose is no longer drawing.
                try { kotlinx.coroutines.awaitCancellation() } finally { value = null }
            }
        }.value
    }
}

@Composable
internal fun FrameChart(first: FpsTrace?, second: FpsTrace? = null, comparing: Boolean = false) {
    if (first == null && second == null) return
    val (duration,peak) = remember(first,second) {
        val traces = listOfNotNull(first,second).flatMap { it.segments.ifEmpty { listOf(it) } }
        traces.maxOf { maxOf(it.sessionMs, it.values.lastOrNull()?.first ?: 0L) }.coerceAtLeast(1L) to
            traces.maxOf { it.values.maxOfOrNull { p -> p.second } ?: 0.0 }.coerceAtLeast(1.0)
    }
    @Composable fun plot(group: FpsTrace?, prefix: String, tint: Color) {
        if (group == null) return
        var index by remember(group) { mutableStateOf(0) }
        val trace = if (group.segments.isEmpty()) group else {
            Row(verticalAlignment=Alignment.CenterVertically) {
                HorizonAction({ index = (index - 1).coerceAtLeast(0) },enabled=index > 0) { Text("Earlier") }
                Text("  $prefix segment ${index+1} / ${group.segments.size}  ",color=tint)
                HorizonAction({ index++ },enabled=index < group.segments.lastIndex) { Text("Later") }
            }
            group.segments[index]
        }
        Text(prefix + trace.summary,color=tint,fontSize=12.sp)
        if (trace.values.isEmpty()) return
        val (low, high) = trace.extremes
        fun pointText(p: Pair<Long,Double>?) = p?.let { "${formatV2Number(it.second)} at ${formatV2Time(it.first)}" } ?: "—"
        Text("Poll min ${pointText(low)} · max ${pointText(high)}" +
            (trace.coverage?.let { " · ${formatV2Number(it)}% run coverage" } ?: ""),
            color=V2Palette.muted,fontSize=11.sp)
        Canvas(Modifier.fillMaxWidth().height(62.dp)) {
            var previous: Offset? = null
            var time = 0L
            for ((ms,fps) in trace.values) {
                val point = Offset(size.width * ms / duration.toFloat(),size.height * (1f - (fps/peak).toFloat()))
                val last = previous
                if (last != null && ms-time <= 5000) drawLine(tint,last,point,1.4.dp.toPx())
                if (last == null || ms-time > 5000) drawCircle(tint,1.5.dp.toPx(),point)
                previous = point
                time = ms
            }
        }
    }
    plot(first,if (comparing) "A   " else "",V2Palette.runA)
    plot(second,"B   ",V2Palette.runB)
    Text("0–" + formatV2Number(peak) + " FPS   ·   00:00–" + formatV2Time(duration) +
        "   ·   Full run · poll timestamps",color=V2Palette.muted,fontSize=11.sp)
}

@Composable
internal fun WindowFrames(trace: FpsTrace?, window: com.locutus5382.heimdall.engine.duko.DukoWindow,
                          linked: com.locutus5382.heimdall.engine.duko.LinkedFps?, events: List<Long>) {
    if (trace == null) return
    val slices = remember(trace,window) { trace.windows(window) }
    if (slices.isEmpty()) {
        Text(if (trace.values.isEmpty() && trace.segments.isEmpty()) trace.title
            else "No complete FPS observations inside this range.", color=V2Palette.muted,fontSize=12.sp)
        return
    }
    var selected by remember(trace,window) { mutableStateOf(0) }
    if (slices.size > 1) {
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            slices.forEachIndexed { index, part ->
                HorizonChoice(selected == index,{ selected = index },{
                    Text("${index+1} · ${part.signal.label}")
                })
            }
        }
    }
    val slice = slices[selected]
    val signal = slice.signal
    val cursor = LocalV2SharedTimeCursor.current
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        Text(signal.label + "   " + formatV2Number(slice.rate) + " FPS",color=V2Palette.teal,fontSize=16.sp)
        Text(slice.coverage?.let { "${formatV2Number(it)}% of range · time weighted" }
            ?: "Poll mean · source age unknown",color=V2Palette.muted,fontSize=11.sp)
        listOf("Min" to (signal.minAtMs to signal.minimum),"Max" to (signal.maxAtMs to signal.maximum)).forEach { (label,pair) ->
            pair.first?.let { at ->
                HorizonAction({ cursor?.onChange?.invoke(windowFractionForTime(window,at)) }) {
                    Text("$label ${formatV2Number(pair.second)} · +${formatV2Time(at-window.startMs)}")
                }
            }
        }
    }
    Text(slice.identity + " · ${signal.samples} polls",color=V2Palette.muted,fontSize=11.sp)
    V2RecordedTrace("Frame rate",listOf(V2Trace(signal.copy(arithmeticMean=slice.rate),V2Palette.teal)),
        chartHeight=96.dp,eventTimesMs=events,defaultShowMeans=true,defaultShowExtrema=true)
    if (linked != null && slice.presented) {
        Text("External · whole run    ${linked.label()}    /    Presented · selected range    ${formatV2Number(slice.rate)} FPS",
            color=V2Palette.muted,fontSize=11.sp)
    }
}
