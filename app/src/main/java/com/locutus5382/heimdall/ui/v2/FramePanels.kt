package com.locutus5382.heimdall.ui.v2

import androidx.compose.foundation.Canvas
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
import androidx.lifecycle.compose.LocalLifecycleOwner

// A preference listener needs no coroutine while monitoring is disabled.
@Composable
internal fun fpsEnabled(): Boolean {
    val settings = FrameMonitor.prefs(LocalContext.current.applicationContext)
    var enabled by remember { mutableStateOf(settings.getBoolean("enabled",false)) }
    DisposableEffect(settings) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
            if (key == "enabled") enabled = prefs.getBoolean("enabled",false)
        }
        settings.registerOnSharedPreferenceChangeListener(listener)
        onDispose { settings.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return enabled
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
            Text("Enable FPS monitoring",Modifier.weight(1f),color = V2Palette.text)
            Switch(checked = enabled, onCheckedChange = {
                settings.edit().putBoolean("enabled",it).apply()
                FrameMonitor.refresh(context)
            })
        }
        Text("Preview here or monitor during recording. Surface-layer FPS requires a connected transport. Saved readings include package names.",
            color = V2Palette.muted,fontSize = 12.sp)
        if (enabled) {
            val live by FrameMonitor.live.collectAsStateWithLifecycle()
            val status by FrameMonitor.statusText.collectAsStateWithLifecycle()
            for ((key,label) in listOf("cluster" to "Use ClusterTune instead (read only)",
                "save" to "Save FPS with runs","hud" to "Show FPS in HUD")) {
                var value by remember(key) { mutableStateOf(settings.getBoolean(key,key!="cluster")) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(label,Modifier.weight(1f),color = V2Palette.text)
                    Switch(checked=value,onCheckedChange = {
                        settings.edit().putBoolean(key,it).apply()
                        value = it
                        if (key == "cluster") FrameMonitor.refresh(context)
                        if (key == "hud") FrameMonitor.setHudVisible(it)
                    })
                }
            }
            Text("ClusterTune requires active Auto Tune. Reading age unknown. Heimdall never starts tuning.",
                color=V2Palette.muted,fontSize=11.sp)
            Text(status,color=V2Palette.muted)
            live?.let { Text("Recent poll mean   " + formatV2Number(it.mean) + " FPS",color=V2Palette.cyan) }
        }
    }
}

@Composable
internal fun rememberFpsTrace(id: Long?): FpsTrace? {
    val app = LocalContext.current.applicationContext
    return key(id) {
        produceState<FpsTrace?>(null,id) {
            if (id != null) try {
                value = FrameMonitor.history(app,id)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                value = FpsTrace("FPS history unavailable",emptyList())
            }
        }.value
    }
}

@Composable
internal fun FrameChart(first: FpsTrace?, second: FpsTrace? = null, comparing: Boolean = false) {
    if (first == null && second == null) return
    var expanded by remember { mutableStateOf(false) }
    HorizonChoice(expanded,{ expanded = !expanded },{ Text("Reported FPS · full runs") })
    if (!expanded) return
    val traces = listOfNotNull(first,second)
    val duration = traces.maxOf { it.values.lastOrNull()?.first ?: 0L }.coerceAtLeast(1L)
    val peak = traces.maxOf { it.values.maxOfOrNull { p -> p.second } ?: 0.0 }.coerceAtLeast(1.0)
    @Composable fun plot(trace: FpsTrace?, prefix: String, tint: Color) {
        if (trace == null) return
        Text(prefix + if (trace.values.isEmpty()) trace.title else trace.summary,color=tint,fontSize=11.sp)
        if (trace.values.isEmpty()) return
        Canvas(Modifier.fillMaxWidth().height(62.dp)) {
            var previous: Offset? = null
            var time = 0L
            for ((ms,fps) in trace.values) {
                val point = Offset(size.width * ms / duration.toFloat(),size.height * (1f - (fps/peak).toFloat()))
                val last = previous
                if (last != null && ms-time <= 5000) drawLine(tint,last,point,1.4.dp.toPx())
                drawCircle(tint,1.5.dp.toPx(),point)
                previous = point
                time = ms
            }
        }
    }
    plot(first,if (comparing) "A   " else "",V2Palette.runA)
    plot(second,"B   ",V2Palette.runB)
    Text("0–" + formatV2Number(peak) + " FPS   ·   00:00–" + formatV2Time(duration) +
        "   ·   Poll times, source age unknown",color=V2Palette.muted,fontSize=11.sp)
}
