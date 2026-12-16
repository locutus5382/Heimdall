package com.locutus5382.heimdall.ui.v2

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.locutus5382.heimdall.engine.FrameEvidenceValidator
import com.locutus5382.heimdall.engine.FpsMode
import com.locutus5382.heimdall.engine.RecordingLimit
import com.locutus5382.heimdall.recording.FrameMonitor
import com.locutus5382.heimdall.recording.RunControls
import kotlinx.coroutines.CancellationException

@Composable
internal fun GameTrackingPanel() {
    val context = LocalContext.current.applicationContext
    val settings = FrameMonitor.prefs(context)
    var follow by remember { mutableStateOf(settings.getBoolean("follow_all",false)) }
    var saved by remember { mutableStateOf(settings.getString("target","").orEmpty()) }
    var input by remember { mutableStateOf(saved) }
    val current by FrameMonitor.targetName.collectAsStateWithLifecycle()
    fun applyTarget(all: Boolean, pkg: String) {
        follow = all
        saved = pkg
        input = pkg
        settings.edit().putBoolean("follow_all",all).putString("target",pkg).apply()
        FrameMonitor.resetTracking(context)
    }
    Text("FPS tracking",color=V2Palette.text)
    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        HorizonChoice(!follow,{ if (follow) applyTarget(false,saved) },{ Text("Follow recorded game") })
        HorizonChoice(follow,{ if (!follow) applyTarget(true,saved) },{ Text("Follow foreground") })
    }
    if (!follow) {
        val pkg = input.trim()
        val invalid = pkg.isNotEmpty() && (!FrameEvidenceValidator.validPackage(pkg) || pkg == context.packageName)
        Text(current?.let { "Tracking $it" } ?: saved.ifEmpty { "First eligible FPS source in each recording" },
            color=V2Palette.cyan,fontSize=12.sp)
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(input,{ input = it.take(255) },Modifier.weight(1f),singleLine=true,
                label={ Text("Game package (optional)") },isError=invalid)
            HorizonAction({ applyTarget(false,pkg) },enabled=!invalid && pkg != saved) { Text("Apply") }
            HorizonAction({ applyTarget(false,"") }) { Text("Auto") }
        }
        Text("Start in your game or enter its Android package. With saving on, verified app switches add timeline markers.",
            color=V2Palette.muted,fontSize=12.sp)
    }
}

@Composable
internal fun dockFpsMode(): String {
    val prefs = FrameMonitor.prefs(LocalContext.current.applicationContext)
    var mode by remember(prefs) { mutableStateOf(prefs.getString("dock_fps","timer").orEmpty()) }
    DisposableEffect(prefs) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { p,k ->
            if (k == "dock_fps") mode = p.getString(k,"timer").orEmpty()
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return mode
}

@Composable
internal fun DockOptions() {
    if (!hudFpsEnabled()) return
    val prefs = FrameMonitor.prefs(LocalContext.current.applicationContext)
    val mode = dockFpsMode()
    Text("Minimized HUD",color=V2Palette.text)
    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        for ((key,name) in listOf("timer" to "Timer","both" to "Timer + FPS","fps" to "FPS only")) {
            HorizonChoice(key == mode,{ prefs.edit().putString("dock_fps",key).apply() },{ Text(name) })
        }
    }
}

@Composable
internal fun RunOptions(id: Long?) {
    val context = LocalContext.current.applicationContext
    val prefs = FrameMonitor.prefs(context)
    var minutes by remember { mutableStateOf(prefs.getInt("minutes",0)) }
    var open by remember(id) { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        if (id == null) {
            HorizonAction({ open = !open }) { Text(if (minutes == 0) "Timer · Off" else "Stop after $minutes min") }
            if (open) {
                for (n in RecordingLimit.choices) HorizonChoice(minutes == n,{
                    minutes = n
                    prefs.edit().putInt("minutes",n).apply()
                    open = false
                },{ Text(if (n == 0) "Off" else "$n min") })
            } else if (fpsEnabled()) {
                val connected = FrameMonitor.hasPlugin && prefs.getBoolean("plugin_allowed",false)
                val label = when (FrameMonitor.mode(context)) {
                    FpsMode.CLUSTER -> "ClusterTune · checked at start"
                    FpsMode.AUTO -> "Automatic · checked at start"
                    FpsMode.SURFACE -> if (connected) "Presented · checked at start" else "Presented unavailable"
                }
                Text("FPS · $label",color=V2Palette.cyan,fontSize=12.sp)
            }
        } else {
            HorizonAction({ RunControls.bookmark(context,id) }) { Text("+ Bookmark") }
            if (minutes > 0) Text("Auto-stop · $minutes min",color=V2Palette.muted)
        }
    }
}

@Composable
internal fun MarkerTimeline(id: Long) {
    val app = LocalContext.current.applicationContext
    var rows by remember(id) { mutableStateOf(emptyList<Pair<Long,String>>()) }
    var open by remember(id) { mutableStateOf(false) }
    var failed by remember(id) { mutableStateOf(false) }
    LaunchedEffect(id) {
        try { rows = RunControls.timeline(app,id) }
        catch (cancel: CancellationException) { throw cancel }
        catch (_: Exception) { failed = true }
    }
    if (failed) Text("Could not read markers",color=V2Palette.muted)
    if (rows.isEmpty()) return
    V2Surface {
        HorizonAction({ open = !open }) { Text("Timeline · " + rows.size + if (open) " ▴" else " ▾") }
        if (open) for ((ms,label) in rows)
            Text(formatV2Time(ms) + "   " + label,color=V2Palette.text,fontSize=13.sp)
    }
}
