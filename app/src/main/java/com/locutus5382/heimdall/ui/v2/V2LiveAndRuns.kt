package com.locutus5382.heimdall.ui.v2

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import com.locutus5382.heimdall.engine.GuideTopic
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.pointerInput
import com.locutus5382.heimdall.engine.libraryOrder
import com.locutus5382.heimdall.engine.moveInLibrary
import kotlinx.coroutines.launch
import androidx.compose.runtime.mutableStateListOf
import com.locutus5382.heimdall.ui.hud2.batteryDischargeW
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.horizontalScroll
import com.locutus5382.heimdall.engine.duko.setupLabel
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.locutus5382.heimdall.recording.RecordingCadenceStore
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.locutus5382.heimdall.engine.RecorderStatus
import com.locutus5382.heimdall.engine.DeviceSample
import com.locutus5382.heimdall.recording.SavedSession
import com.locutus5382.heimdall.ui.SessionScreenViewModel
import com.locutus5382.heimdall.ui.dashboard.DashboardUiState
import java.text.DateFormat
import java.util.Date
import java.util.Locale

internal fun formatV2Number(x: Double?, digits: Int = 1): String =
    x?.takeIf { it.isFinite() }?.let {
        String.format(Locale.US, "%." + digits + "f", it)
    } ?: "—"

internal fun formatV2Time(ms: Long): String {
    val sec = ms.coerceAtLeast(0L) / 1000L
    return if (sec < 3600L) String.format(Locale.US, "%02d:%02d", sec / 60L, sec % 60L)
    else String.format(Locale.US, "%02d:%02d:%02d",
        sec / 3600L, (sec / 60L) % 60L, sec % 60L)
}

@Composable
internal fun V2PageTitle(heading: String) {
    Text(heading, color = V2Palette.text, fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp, lineHeight = 23.sp)
}

@Composable
internal fun V2Surface(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .horizonCard()
            .padding(9.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        androidx.compose.material3.ProvideTextStyle(
            androidx.compose.ui.text.TextStyle(fontSize = 13.sp, lineHeight = 17.sp)
        ) { content() }
    }
}

@Composable
internal fun V2Value(
    label: String, reading: String, caption: String = "",
    accent: Color = V2Palette.cyan,
) {
    Column(Modifier.fillMaxWidth()
        .horizonCard(accent)
        .padding(horizontal = 9.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Box(Modifier.width(4.dp).height(4.dp)
                .background(accent, RoundedCornerShape(3.dp)))
            Text(label.uppercase(), color = V2Palette.muted,
                fontSize = 10.sp, maxLines = 1)
        }
        Text(reading, color = accent, fontSize = 19.sp,
            fontWeight = FontWeight.Medium, maxLines = 1,
            overflow = TextOverflow.Ellipsis)
        if (caption.isNotEmpty()) Text(caption, color = V2Palette.subtle,
            fontSize = 10.sp, maxLines = 1)
    }
}

@Composable
internal fun V2LiveScreen(
    state: DashboardUiState,
    sessions: SessionScreenViewModel,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onAnalyze: (Long) -> Unit,
    onCompare: (Long) -> Unit,
    onRuns: () -> Unit,
) {
    var hudSettingsOpen by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = hudSettingsOpen) { hudSettingsOpen = false }
    if (hudSettingsOpen) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            HorizonAction(onClick = { hudSettingsOpen = false }) {
                Text("← BACK TO LIVE")
            }
            V2ComposeHudStudio()
        }
        return
    }
    val recording = state.status as? RecorderStatus.Recording
    BoxWithConstraints(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        val wideLayout = maxWidth >= 560.dp
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val ready = state.status is RecorderStatus.Idle || state.status is RecorderStatus.Finished
            val draft = recordingDraft()
            val saved = state.status as? RecorderStatus.Finished
            Column(Modifier.fillMaxWidth().arcticSky().padding(horizontal=14.dp,vertical=10.dp),
                verticalArrangement=Arrangement.spacedBy(7.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text(if (recording!=null) "●  RECORDING   /   #"+recording.sessionId else "Live monitor",
                        color=if(recording!=null) V2Palette.yellow else V2Palette.cyan, fontWeight=FontWeight.Bold,
                        fontSize=13.sp,letterSpacing=1.sp,modifier=Modifier.weight(1f))
                    if (ready) QuickSetupEntry(state.status is RecorderStatus.Idle) { hudSettingsOpen=true }
                }
                if(ready) {
                    Text(if(saved==null) "Ready to record" else if(saved.reason=="COMPLETED") "Run saved" else "Run interrupted",
                        fontSize=if(wideLayout) 38.sp else 29.sp, lineHeight=44.sp,
                        fontWeight=FontWeight.Bold,color=V2Palette.text,letterSpacing=(-1).sp)
                    Text((if(saved!=null) "Next run  ·  " else "")+draft.setupLabel().ifBlank { "Choose tags below or start without them" },
                        maxLines=2,overflow=TextOverflow.Ellipsis,color=V2Palette.text,fontSize=14.sp)
                    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(9.dp),
                        verticalAlignment=Alignment.CenterVertically) {
                        val press = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                        Button(onClick=onStart,interactionSource=press,enabled=!state.commandPending,
                            modifier=pressFeedback(press).heightIn(min=48.dp),shape=RoundedCornerShape(15.dp),
                            colors=ButtonDefaults.buttonColors(containerColor=V2Palette.electric,contentColor=Color.White)) {
                            Text("Start recording",fontWeight=FontWeight.Bold)
                        }
                        V2LiveHudEntry(hero=true) { hudSettingsOpen=true }
                        HorizonAction({hudSettingsOpen=true}) { Text("HUD Studio") }
                        if(saved!=null) HorizonAction({onAnalyze(saved.sessionId)}) { Text("Analyze #"+saved.sessionId) }
                    }
                    state.issue?.let { Text(it,color=V2Palette.warning) }
                } else if(recording!=null) {
                    recording.startedElapsedMs?.let { RecordingClock(it) }
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically) {
                        Button(onClick=onStop,enabled=!state.commandPending,
                            colors=ButtonDefaults.buttonColors(containerColor=V2Palette.electric,contentColor=Color.White)) {
                            Text("Stop & save")
                        }
                        Text("${recording.persistedSamples} samples saved",color=V2Palette.text)
                    }
                    state.issue?.let { Text(it,color=V2Palette.warning) }
                } else V2RecorderCard(state,recording,onStart,onStop)
            }
            if (recording != null) {
                RunOptions(recording.sessionId)
                LiveFps(recording.sessionId)
                V2LiveMetrics(recording)
                V2LiveHudEntry(compact=true) { hudSettingsOpen=true }
            } else if (ready) {
                TagStrip(draft,saved?.sessionId ?: 0L)
                if (state.testProfile.nextOnly) Text("Tags apply to the next recording only",color=V2Palette.yellow)
                if (saved!=null) androidx.compose.runtime.key(saved.sessionId) { SavedRunSummary(saved,onAnalyze,onCompare) }
                if (wideLayout) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1.2f),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                        FrameShortcut()
                        V2SamplingMode(state)
                        RunOptions(null)
                    }
                    Box(Modifier.weight(1f)) { V2Surface {
                        Text("Quick Settings",color=V2Palette.cyan)
                        TileSetupButtons()
                    } }
                } else {
                    FrameShortcut()
                    V2SamplingMode(state)
                    RunOptions(null)
                    TileSetupButtons()
                }
                RecentRuns(sessions, (state.status as? RecorderStatus.Finished)?.sessionId ?: 0L,
                    onAnalyze, onCompare, onRuns)
            }
        }
    }
}

@Composable
private fun V2RecorderCard(
    state: DashboardUiState,
    recording: RecorderStatus.Recording?,
    onStart: () -> Unit,
    onStop: () -> Unit,
) {
    V2Surface {
        val status = when (state.status) {
            is RecorderStatus.Recording -> "RECORDING"
            is RecorderStatus.Finished -> if (state.status.reason == "COMPLETED") "SAVED" else "INTERRUPTED"
            is RecorderStatus.Stopping, is RecorderStatus.Saving -> "SAVING"
            is RecorderStatus.NeedsAttention -> "REVIEW NEEDED"
            RecorderStatus.Preparing -> "STARTING"
            RecorderStatus.Idle -> "READY"
        }
        val accent = when (state.status) {
            is RecorderStatus.Recording -> V2Palette.coral
            is RecorderStatus.NeedsAttention -> V2Palette.warning
            else -> V2Palette.muted
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(7.dp).height(7.dp)
                .background(accent, RoundedCornerShape(5.dp)))
            Spacer(Modifier.width(7.dp))
            Text(status, color = accent, fontSize = 11.sp,
                fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text(
                when (val s = state.status) {
                    is RecorderStatus.Recording -> "#" + s.sessionId
                    is RecorderStatus.Finished -> "#" + s.sessionId
                    else -> ""
                },
                color = V2Palette.muted, fontSize = 11.sp
            )
        }
        if (recording != null) {
            Text("${recording.persistedSamples} samples saved", color = V2Palette.text, fontSize = 13.sp)
        }
        val canStart = state.status is RecorderStatus.Idle ||
            state.status is RecorderStatus.Finished ||
            (state.status is RecorderStatus.NeedsAttention && state.status.sessionId == null)
        val canStop = recording != null ||
            (state.status is RecorderStatus.NeedsAttention && state.status.sessionId != null)
        if (canStart) {
            V2SamplingMode(state)
            val press = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            Button(onClick = onStart, interactionSource = press, enabled = !state.commandPending,
                modifier = Modifier.fillMaxWidth().then(pressFeedback(press)).heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = V2Palette.electric,
                    contentColor = Color.White)) { Text("Start recording", fontWeight = FontWeight.Bold) }
            FrameShortcut()
        } else if (canStop) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(recording?.let { "${cadenceLabel(it.intervalMs)} cadence · locked" } ?: "Review active session",
                    modifier = Modifier.weight(1f), color = V2Palette.muted, fontSize = 11.sp)
                val press = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                Button(onClick = onStop, interactionSource = press, modifier = pressFeedback(press), enabled = !state.commandPending,
                    colors = ButtonDefaults.buttonColors(containerColor = V2Palette.coral,
                        contentColor = V2Palette.background)) {
                    Text("Stop & save", fontWeight = FontWeight.Bold)
                }
            }
        }
        state.issue?.let { Text(it, color = V2Palette.coral, fontSize = 11.sp) }
    }
}

@Composable
private fun V2SamplingMode(state: DashboardUiState) {
    val context = LocalContext.current.applicationContext
    val store = remember(context) { RecordingCadenceStore(context) }
    var interval by remember(store) { mutableStateOf(store.intervalMs()) }
    val canChange = !state.commandPending &&
        (state.status is RecorderStatus.Idle || state.status is RecorderStatus.Finished ||
            (state.status is RecorderStatus.NeedsAttention && state.status.sessionId == null))
    val current = (state.status as? RecorderStatus.Recording)?.intervalMs ?: interval
    var custom by remember { mutableStateOf(interval !in listOf(500L,1000L,2000L,3000L,5000L)) }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        listOf(2000L to "Light",1000L to "Balanced",500L to "Detail",3000L to "Eco",5000L to "Long").forEach { (ms,label) ->
            HorizonChoice(current == ms, { store.setIntervalMs(ms); interval = ms; custom = false },
                label = { Text("$label · ${cadenceLabel(ms)}") }, enabled = canChange)
        }
        HorizonChoice(custom, { custom = !custom }, { Text("Custom") },enabled = canChange)
    }
    if (custom) {
        Text("Sensor interval · ${cadenceLabel(current)}",color=V2Palette.muted,fontSize=11.sp)
        androidx.compose.material3.Slider(value=current.toFloat(), valueRange=500f..5000f, steps=8,
            enabled=canChange,onValueChange={ interval = (it / 500f).toInt().coerceIn(1,10) * 500L },
            onValueChangeFinished={ store.setIntervalMs(interval) })
    }
}

internal fun cadenceLabel(ms: Long) = if (ms % 1000L == 0L) "${ms / 1000}s" else "${ms}ms"

/** Avoid retaining the per-core and policy maps of sixty full device samples. */
internal data class LivePoint(val time: Long, val cpu: Double?, val gpu: Double?,
    val temperature: Double?, val watts: Double?, val freeGiB: Double? = null, val gpuTemp: Double? = null) {
    fun reading(index: Int): Double? = when (index) {
        0 -> cpu
        1 -> gpu
        2 -> temperature
        3 -> watts
        4 -> freeGiB
        else -> gpuTemp
    }
}

internal fun livePoint(sample: DeviceSample): LivePoint = LivePoint(
    sample.observedElapsedMs ?: -1L,
    sample.cpuLoadPercent?.takeIf { it in 0.0..100.0 },
    sample.gpuLoadPercent?.takeIf { it in 0.0..100.0 },
    sample.cpuTemperatureC?.takeIf { it in -30.0..150.0 },
    batteryDischargeW(sample),
    sample.availableMemoryMiB?.takeIf { it >= 0 }?.div(1024.0),
    sample.gpuTemperatureC?.takeIf { it in -30.0..150.0 }
)

@Composable
private fun V2LiveMetrics(recording: RecorderStatus.Recording) {
    val sample = recording.last
    val current = remember(sample) { sample?.let(::livePoint) }
    val recent = remember(recording.sessionId) { mutableStateListOf<LivePoint>() }
    LaunchedEffect(recording.sessionId, current) {
        if (current != null && current.time > (recent.lastOrNull()?.time ?: -1L)) {
            while (recent.isNotEmpty() && (current.time - recent.first().time > 60000L || recent.size >= 121)) recent.removeAt(0)
            recent.add(current)
        }
    }
    val points = recent.toList()
    val ranges = remember(points) { List(6) { liveRange(points, it) } }
    var focus by rememberSaveable { mutableStateOf(0) }
    var details by rememberSaveable { mutableStateOf(false) }
    val labels = remember { listOf("CPU load", "GPU load", "CPU temp", "Battery draw", "Free RAM", "GPU temp") }
    val units = remember { listOf("%", "%", "°C", " W", " GiB", "°C") }
    val colors = remember { listOf(V2Palette.cyan, V2Palette.amber, V2Palette.temperature, V2Palette.teal, V2Palette.cyan, V2Palette.yellow) }
    fun display(v: Double?, i: Int) = v?.let { formatV2Number(it, if (i < 2) 0 else 1) + units[i] } ?: "—"
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = when { maxWidth >= 704.dp -> 6; maxWidth >= 420.dp -> 3; else -> 2 }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            labels.indices.chunked(columns).forEach { group ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    group.forEach { i ->
                        val active = i == focus
                        Column(Modifier.weight(1f)
                            .horizonCard(colors[i], active)
                            .v2FocusOutline().selectable(selected = active, role = Role.Tab, onClick = { focus = i })
                            .padding(10.dp)) {
                            Text(labels[i] + if (active) "  •" else "", color = V2Palette.muted,
                                fontSize = 11.sp, lineHeight = 14.sp)
                            Text(display(current?.reading(i), i), color = colors[i], fontSize = 18.sp, maxLines = 1,
                                fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold)
                            val range = ranges[i]
                            if (range != null && points.size > 1)
                                LiveTrace(points, i, recording.intervalMs, colors[i], range, small = true)
                            else Spacer(Modifier.height(23.dp))
                        }
                    }
                }
            }
        }
    }
    V2Surface {
        val span = (points.lastOrNull()?.time ?: 0L) - (points.firstOrNull()?.time ?: 0L)
        val range = ranges[focus]
        if (span <= 0L || range == null) {
            Text(if (points.size < 2) "Waiting for readings…" else "No readings for this metric",
                color = V2Palette.muted, fontSize = 12.sp)
        } else {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                MetricInfo(when (focus) {
                    0 -> GuideTopic.CPU
                    1 -> GuideTopic.GPU
                    3 -> GuideTopic.POWER
                    4 -> GuideTopic.MEMORY
                    else -> GuideTopic.HEAT
                })
                Text(labels[focus] + " · " + formatV2Time(span), color = colors[focus],
                    fontSize = 12.sp, fontWeight = FontWeight.Bold)
                val readings = points.mapNotNull { it.reading(focus) }
                Text("Min ${display(readings.minOrNull(),focus)}    Mean ${display(readings.average(),focus)}    Max ${display(readings.maxOrNull(),focus)}",
                    color = V2Palette.muted, fontSize = 11.sp)
            }
            LiveTrace(points, focus, recording.intervalMs, colors[focus], range, small = false)
        }
        if (focus == 3) Text("Whole-device discharge", color = V2Palette.muted, fontSize = 11.sp)
    }
    fun clock(x: Long?) = x?.takeIf { it > 0 }?.let { "$it MHz" } ?: "—"
    fun temp(x: Double?) = display(x?.takeIf { it in -30.0..150.0 }, 2)
    V2Surface {
        Text("CPU  ${clock(sample?.cpuClockMHz)}    ·    GPU  ${clock(sample?.gpuClockMHz)}",
            color = V2Palette.text, fontSize = 12.sp)
        androidx.compose.material3.TextButton(onClick = { details = !details }) {
            Text(if (details) "Hide device details" else "Show device details")
        }
        if (details) {
            val battery = sample?.batteryLevelPercent?.takeIf { it in 0..100 }?.let { "$it%" } ?: "—"
            Text("GPU  ${temp(sample?.gpuTemperatureC)}    ·    Battery  $battery    ·    Battery temperature  ${temp(sample?.batteryTemperatureC)}",
                color = V2Palette.muted, fontSize = 12.sp)
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun V2RunsScreen(
    model: SessionScreenViewModel,
    refreshKey: Long,
    onAnalyze: (Long) -> Unit,
    onPair: (Long,Long) -> Unit,
    onRemoved: () -> Unit,
) {
    val state by model.ui.collectAsStateWithLifecycle()
    LaunchedEffect(refreshKey) { model.openLibrary(refreshKey) }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("All") }
    var longestFirst by rememberSaveable { mutableStateOf(false) }
    val app = LocalContext.current.applicationContext
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val collection = remember(app) { com.locutus5382.heimdall.recording.RunCollection(app) }
    val stars = remember(app) { app.getSharedPreferences("run_stars",android.content.Context.MODE_PRIVATE) }
    var favorites by remember { mutableStateOf(stars.all.keys.toSet()) }
    var runtime by rememberSaveable { mutableStateOf("") }
    var mode by rememberSaveable { mutableStateOf("") }
    var game by rememberSaveable { mutableStateOf("") }
    var copyRun by rememberSaveable { mutableStateOf<Long?>(null) }
    copyRun?.let { id -> ProfilesDialog(fromRun=id) { copyRun=null } }
    var grouped by rememberSaveable { mutableStateOf(false) }
    var selecting by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf(longArrayOf()) }
    var exporting by rememberSaveable { mutableStateOf(longArrayOf()) }
    var removal by remember { mutableStateOf<List<SavedSession>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var feedback by rememberSaveable { mutableStateOf("") }
    val indexById = remember(state.history) { state.history.associateBy { it.id } }
    val chosen = remember(selected,indexById) { selected.toList().mapNotNull { indexById[it] } }
    val selectionOrder = remember(selected) { selected.withIndex().associate { it.value to it.index } }
    val shelf = remember(app) { app.getSharedPreferences("run_archive",0) }
    var archived by remember { mutableStateOf(shelf.all.keys.toSet()) }
    var inArchive by rememberSaveable { mutableStateOf(false) }
    var manual by rememberSaveable { mutableStateOf(shelf.getBoolean("custom_active",false)) }
    var reordering by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled=reordering && !selecting) { reordering=false }
    LaunchedEffect(manual) { shelf.edit().putBoolean("custom_active",manual).apply() }
    val ordering = remember(app) { app.getSharedPreferences("run_order",0) }
    var saved by remember { mutableStateOf(ordering.getString("custom","").orEmpty().split(',').filter { it.isNotEmpty() }) }
    val keys = remember(state.history,saved) { libraryOrder(state.history.map { it.nameKey },saved) }
    fun putAway(rows: List<SavedSession>) {
        val edit = shelf.edit()
        rows.forEach { if (inArchive) edit.remove(it.nameKey) else edit.putBoolean(it.nameKey,true) }
        edit.apply()
        archived = shelf.all.keys.toSet()
        selected = longArrayOf()
        selecting = false
        feedback = (if (inArchive) "Restored " else "Archived ") + rows.size
    }
    val picker = androidx.activity.compose.rememberLauncherForActivityResult(
        ExportDocument("application/zip")
    ) { uri ->
        val ids = exporting.toList()
        exporting = longArrayOf()
        if (uri != null && ids.isNotEmpty()) scope.launch {
            busy = true
            try {
                collection.export(ids,uri)
                feedback = "Exported ${ids.size} sensor CSV files"
            } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
            catch (_: Exception) { feedback = "Export incomplete. Choose a new destination and retry." }
            finally { busy = false }
        }
    }
    if (removal.isNotEmpty()) androidx.compose.material3.AlertDialog(
        onDismissRequest = { removal = emptyList() },
        title = { Text("Delete ${removal.size} saved runs?") },
        text = { Text(removal.take(6).joinToString { "#${it.id}" } +
            (if (removal.size > 6) " and ${removal.size-6} more" else "") +
            "\nMeasurements, tags and local links will be removed permanently. Original external files are kept.") },
        dismissButton = { HorizonAction({ removal = emptyList() }) { Text("Cancel") } },
        confirmButton = { HorizonAction({
            val confirmed = removal
            removal = emptyList()
            scope.launch {
                busy = true
                try {
                    collection.remove(confirmed)
                    favorites = stars.all.keys.toSet()
                    selected = longArrayOf()
                    selecting = false
                    feedback = "Deleted ${confirmed.size} runs"
                    model.reload()
                    onRemoved()
                } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
                catch (_: Exception) { feedback = "Could not delete the selection. Refresh Runs." }
                finally { busy = false }
            }
        },enabled=removal.isNotEmpty() && !busy) { Text("Delete permanently") } })
    BackHandler(enabled=selecting && !busy) { selecting=false; selected=longArrayOf() }
    val archive = remember(state.history, longestFirst, grouped, archived, inArchive, manual, keys) {
        val dateFormat = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
        val rows = state.history.filter { (it.nameKey in archived) == inArchive }
        val sorted = if (manual) {
            val byKey = rows.associateBy { it.nameKey }
            keys.mapNotNull { byKey[it] }
        } else if (longestFirst) rows.sortedByDescending { it.endedAtMs - it.startedAtMs }
            else rows.sortedByDescending { it.startedAtMs }
        (if (grouped) sorted.sortedBy { it.game.lowercase(Locale.ROOT) } else sorted).map { it to dateFormat.format(Date(it.startedAtMs)) }
    }
    val names = rememberRunNames(state.history)
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    state.history.firstOrNull { it.nameKey == editing }?.let { run ->
        RunNameDialog(run, names[run.id].orEmpty()) { editing = null }
    }
    val shown = remember(archive, query, filter, names, favorites,runtime,mode,game) {
        val term = query.trim().removePrefix("#")
        archive.filter { (run, date) ->
            val matches = when (filter) {
                "Favorites" -> run.nameKey in favorites
                "Saved FPS" -> run.hasFps
                "Completed" -> run.reason == "COMPLETED"
                "Interrupted" -> run.reason != "COMPLETED"
                "Cleanup" -> run.reason != "COMPLETED" || run.samples == 0L || run.endedAtMs - run.startedAtMs < 30_000L
                else -> true
            }
            matches && (game.isBlank() || com.locutus5382.heimdall.engine.duko.sameGame(game,run.game)) &&
                (runtime.isBlank() || runtime == run.emulator) &&
                (mode.isBlank() || mode == run.performanceMode) && (term.isEmpty() || run.id.toString().contains(term) ||
                run.runName(names).contains(term, ignoreCase = true) ||
                run.driver.contains(term,true) || run.tuning.contains(term,true) ||
                run.game.contains(term, ignoreCase = true) || run.emulator.contains(term, ignoreCase = true) ||
                run.performanceMode.contains(term,ignoreCase=true) || run.reason.contains(term, ignoreCase = true) ||
                date.contains(term, ignoreCase = true))
        }
    }
    val list = rememberLazyListState()
    val visible = remember(shown) { shown.map { it.first.nameKey } }
    var dragging by remember { mutableStateOf<String?>(null) }
    var target by remember { mutableStateOf<String?>(null) }
    var y by remember { mutableStateOf(0f) }
    fun dropTarget() {
        val items = list.layoutInfo.visibleItemsInfo
        val hit = items.firstOrNull { y >= it.offset && y < it.offset + it.size }
            ?: items.minByOrNull { kotlin.math.abs(y - it.offset - it.size/2f) }
        target = hit?.key as? String
    }
    val dragState by rememberUpdatedState(keys to visible)
    LaunchedEffect(dragging) {
        if (dragging != null) while (true) {
            androidx.compose.runtime.withFrameNanos { }
            val edge = 56f
            val h = list.layoutInfo.viewportEndOffset
            val shift = when {
                y < edge -> -12f
                y > h - edge -> 12f
                else -> 0f
            }
            if (shift != 0f && list.scrollBy(shift) != 0f) dropTarget()
        }
    }
    LaunchedEffect(query,filter,game,runtime,mode,inArchive,longestFirst,manual,grouped) {
        selected = longArrayOf()
        if (list.firstVisibleItemIndex != 0) list.scrollToItem(0)
    }
    val games = remember(archive) { archive.map { it.first.game } }
    val runtimes = remember(archive) { archive.map { it.first.emulator } }
    val modes = remember(archive) { archive.map { it.first.performanceMode } }
    val controls: @Composable () -> Unit = {
        OutlinedTextField(query,{ query=it.take(80) },Modifier.fillMaxWidth(),singleLine=true,
            label={ Text("Search runs") },trailingIcon=if (query.isBlank()) null else {
                { HorizonAction({ query="" }) { Text("×") } }
            })
        for (f in listOf("All","Favorites","Cleanup","Interrupted","Completed","Saved FPS")) {
            if (f != "Saved FPS" || state.history.any { it.hasFps }) {
                HorizonChoice(filter==f,{ filter=f },{ Text(f) })
            }
        }
        if (filter=="Cleanup") Text("Interrupted, empty or under 30 seconds. Review before deleting.",
            color=V2Palette.muted,fontSize=11.sp)
        RunFilter("Game",games,game) { game=it }
        RunFilter("Runtime",runtimes,runtime) { runtime=it }
        RunFilter("Mode",modes,mode) { mode=it }
        HorizonChoice(grouped,{ grouped=!grouped; manual=false; reordering=false },{ Text("Group by game") })
        ProfileEntry(history={ title -> game=title; runtime=""; mode=""; query=""; filter="All" })
        HorizonAction({ query=""; filter="All"; game=""; runtime=""; mode="" }) { Text("Clear filters") }
        HorizonAction(model::reload) { Text("Refresh") }
    }
    BoxWithConstraints(Modifier.fillMaxSize().padding(8.dp)) {
    val wide = maxWidth >= 630.dp
    var inspected by rememberSaveable { mutableStateOf<Long?>(null) }
    val inspector = maxWidth >= 790.dp && !selecting && !reordering
    val highlighted = remember(inspected,shown,inspector) {
        if (inspector) shown.firstOrNull { it.first.id==inspected } ?: shown.firstOrNull() else null
    }
    Row(Modifier.fillMaxSize(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        if (wide) Column(Modifier.width(172.dp).verticalScroll(rememberScrollState()),
            verticalArrangement=Arrangement.spacedBy(4.dp)) { controls() }
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(5.dp)) {
            Row(Modifier.horizontalScroll(rememberScrollState()),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                if (selecting) {
                    HorizonAction({ selecting=false; selected=longArrayOf() },enabled=!busy) { Text("Done · ${chosen.size}") }
                    HorizonAction({ selected=shown.map { it.first.id }.toLongArray() },enabled=!busy) { Text("Select all (${shown.size})") }
                    HorizonAction({ putAway(chosen) },enabled=chosen.isNotEmpty() && !busy) { Text(if (inArchive) "Restore" else "Archive") }
                    HorizonAction({ removal=chosen },enabled=chosen.isNotEmpty() && !busy) { Text("Delete",color=V2Palette.coral) }
                    HorizonAction({ selected=longArrayOf() },enabled=!busy) { Text("Clear") }
                    HorizonAction({ onPair(chosen[0].id,chosen[1].id) },enabled=chosen.size==2 && !busy) { Text("Compare A/B") }
                    HorizonAction({
                        exporting = chosen.map { it.id }.toLongArray()
                        try { picker.launch("Heimdall-${chosen.size}-runs.zip") }
                        catch (_: Exception) { exporting = longArrayOf(); feedback = "No file picker available" }
                    },enabled=chosen.isNotEmpty() && !busy) { Text("Sensor CSV · ZIP") }
                } else {
                    HorizonChoice(!inArchive,{ inArchive=false; feedback="" },{ Text("Runs") })
                    HorizonChoice(inArchive,{ inArchive=true; feedback="" },{ Text("Archive") })
                    Text("${shown.size} / ${archive.size}",color=V2Palette.muted,fontSize=12.sp)
                    HorizonAction({ selecting=true; reordering=false; feedback="" },enabled=!busy) { Text("Select") }
                    HorizonChoice(reordering,{
                        reordering=!reordering
                        manual=true
                        grouped=false
                    },{ Text(if (reordering) "Done" else "Reorder") })
                    if (!reordering) HorizonAction({
                        when {
                            manual -> { manual=false; longestFirst=false }
                            longestFirst && saved.isNotEmpty() -> { manual=true; grouped=false }
                            else -> longestFirst=!longestFirst
                        }
                    }) { Text(if (manual) "Custom" else if (longestFirst) "Longest ↓" else "Newest ↓") }
                }
            }
            if (!wide) {
                var filters by rememberSaveable { mutableStateOf(false) }
                HorizonAction({ filters=!filters }) { Text(if (filters) "Close filters" else "Search & filters · $filter") }
                if (filters) Column(Modifier.heightIn(max=140.dp).verticalScroll(rememberScrollState())) { controls() }
            }
            if (game.isNotBlank()) {
                val duration = shown.sumOf { (it.first.endedAtMs-it.first.startedAtMs).coerceAtLeast(0L) }
                Text("$game · " + formatV2Time(duration) + " · " + shown.count { it.first.hasFps } + " with FPS",
                    color=V2Palette.cyan,fontSize=12.sp)
            }
            if (reordering && !selecting) Text("Hold ≡ and drag to a row. Release to save.",color=V2Palette.cyan,fontSize=11.sp)
            if (busy || feedback.isNotBlank()) Text(if (busy) "Working…" else feedback,color=V2Palette.muted)
    val drag = if (!reordering || selecting || busy) Modifier else Modifier.pointerInput(inArchive,visible) {
        detectDragGesturesAfterLongPress(
            onDragStart={ pos ->
                y=pos.y
                dropTarget()
                dragging=target
            },
            onDragCancel={ dragging=null; target=null },
            onDragEnd={
                val (all,subset) = dragState
                val result = moveInLibrary(all,subset,dragging.orEmpty(),target.orEmpty())
                if (result != all) {
                    saved=result
                    ordering.edit().putString("custom",result.joinToString(",")).apply()
                }
                dragging=null; target=null
            },
            onDrag={ change,_ -> change.consume(); y=change.position.y; dropTarget() }
        )
    }
    LazyColumn(Modifier.weight(1f).fillMaxWidth().then(drag),state=list,
        verticalArrangement=Arrangement.spacedBy(3.dp)) {
        if (state.loadingHistory) item { Text("Loading saved runs…", color = V2Palette.muted) }
        state.notice?.let { notice -> item { Text(notice, color = V2Palette.coral) } }
        itemsIndexed(shown, key = { _,row -> row.first.nameKey }) { index, (session, date) ->
            Column(Modifier.fillMaxWidth().animateItemPlacement(tween(180))) {
            if (grouped && session.game.isNotBlank() && (index == 0 || !session.game.equals(shown[index-1].first.game,true))) {
                Text(session.game,color=V2Palette.cyan,fontWeight=FontWeight.Bold,
                    modifier=Modifier.padding(vertical=6.dp))
            }
            val order = selectionOrder[session.id] ?: -1
            val star = session.nameKey in favorites
            val dropHere = target==session.nameKey && dragging!=target
            val insertAfter = dropHere && visible.indexOf(dragging.orEmpty()) < index
            if (dropHere && !insertAfter)
                Box(Modifier.fillMaxWidth().height(3.dp).background(V2Palette.cyan))
            V2RunRow(inArchive,{ putAway(listOf(session)) },{ removal=listOf(session) },
                reordering && !selecting,dragging==session.nameKey || highlighted?.first?.id==session.id,session, date, session.runName(names), { editing = session.nameKey },
                { copyRun=session.id },selecting,order,star,{
                    if (star) stars.edit().remove(session.nameKey).apply()
                    else stars.edit().putBoolean(session.nameKey,true).apply()
                    favorites = stars.all.keys.toSet()
                }) {
                if (!busy) {
                    if (inspector) inspected=session.id
                    else if (!selecting) onAnalyze(session.id)
                    else selected = if (order < 0) selected + session.id else selected.filter { it != session.id }.toLongArray()
                }
            }
            if (insertAfter) Box(Modifier.fillMaxWidth().height(3.dp).background(V2Palette.cyan))
            }
        }
        if (shown.isEmpty() && !state.loadingHistory) item {
            V2Surface {
                Text(if (state.history.isEmpty()) "No saved recordings yet. Start from Live."
                    else "No matches here. Check filters or switch between Runs and Archive.",
                    color = V2Palette.muted)
                if (game.isNotEmpty() || query.isNotEmpty() || filter != "All" || runtime.isNotEmpty() || mode.isNotEmpty())
                    HorizonAction(onClick = { query = ""; filter = "All"; mode = ""; runtime = ""; game = "" }) { Text("CLEAR FILTERS") }
            }
        }
        if (state.hasMoreHistory) item {
            HorizonAction(modifier = Modifier.fillMaxWidth(), onClick = model::loadOlder) { Text("LOAD OLDER") }
        }
    }
        }
        highlighted?.let { (run,date) ->
            Column(Modifier.width(195.dp).fillMaxHeight().polarReveal(run.id).horizonCard()
                .verticalScroll(rememberScrollState()).padding(12.dp),
                verticalArrangement=Arrangement.spacedBy(9.dp)) {
                Text("SELECTED   /   #"+run.id,color=V2Palette.cyan,fontWeight=FontWeight.Bold,fontSize=12.sp)
                Text(run.runName(names).ifBlank { "Recorded session" },fontSize=18.sp,
                    fontWeight=FontWeight.SemiBold,color=V2Palette.text)
                Text(date,color=V2Palette.muted,fontSize=12.sp)
                Text(formatV2Time(run.endedAtMs-run.startedAtMs),color=V2Palette.text,fontSize=22.sp,
                    fontFamily=FontFamily.Monospace)
                Text(run.reason.replace('_',' ')+" · "+run.samples+" samples",
                    color=if (run.reason=="COMPLETED") V2Palette.teal else V2Palette.warning,fontSize=12.sp)
                if (run.performanceMode.isNotBlank()) Text(run.performanceMode,color=V2Palette.muted)
                if (run.hasFps) Text("FPS recorded",color=V2Palette.cyan,fontSize=12.sp)
                HorizonAction({ onAnalyze(run.id) },Modifier.fillMaxWidth(),enabled=!busy) { Text("Analyze run →") }
                HorizonAction({ copyRun=run.id },enabled=!busy) { Text("Copy setup") }
                HorizonAction({ putAway(listOf(run)) },enabled=!busy) { Text(if (inArchive) "Restore" else "Archive") }
                HorizonAction({ removal=listOf(run) },enabled=!busy) { Text("Delete…",color=V2Palette.coral) }
            }
        }
    }
    }
}

@Composable
private fun V2RunRow(inArchive: Boolean, archive: ()->Unit, delete: ()->Unit,
    manual: Boolean, moving: Boolean, s: SavedSession, date: String, name: String, rename: () -> Unit, copySetup: () -> Unit, selecting: Boolean, order: Int, favorite: Boolean, toggle: () -> Unit, onSelect: () -> Unit) {
    val rowColor by animateColorAsState(if (moving || order>=0) V2Palette.selection else V2Palette.panel,
        tween(140),label="Run selection")
    Row(Modifier.fillMaxWidth()
        .background(rowColor)
        .v2FocusOutline().clickable(onClick = onSelect).padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(15.dp)) {
        if (manual) Text("≡",color=V2Palette.cyan,fontSize=22.sp)
        if (selecting) Text(when(order) { -1 -> "○"; 0 -> "A"; 1 -> "B"; else -> (order+1).toString() },
            color=if (order < 0) V2Palette.muted else V2Palette.cyan,fontWeight=FontWeight.Bold)
        else HorizonAction(toggle,Modifier.semantics {
            contentDescription = if (favorite) "Remove run ${s.id} from favorites" else "Favorite run ${s.id}"
        }) { Text(if (favorite) "★" else "☆",color=if (favorite) V2Palette.amber else V2Palette.muted) }
        Text("#" + s.id, color = V2Palette.text, fontWeight = FontWeight.Bold,
            fontSize = 16.sp)
        Column(Modifier.weight(1f)) {
            if (name.isNotBlank()) Text(name, color = V2Palette.text, fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(formatV2Time(s.endedAtMs - s.startedAtMs) + " · " + s.samples + " samples" +
                (s.sampleIntervalMs?.let { " · " + cadenceLabel(it) + " cadence" } ?: ""),
                color = V2Palette.text, fontSize = 13.sp)
            if (name != s.runName(emptyMap()) && s.runName(emptyMap()).isNotBlank())
                Text(s.runName(emptyMap()),
                    color=V2Palette.text,fontSize=12.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
            if (s.performanceMode.isNotEmpty() || s.hasFps)
                Text(listOfNotNull(s.performanceMode.takeIf { it.isNotBlank() }, "FPS recorded".takeIf { s.hasFps }).joinToString(" · "),
                    color=V2Palette.cyan,fontSize=11.sp)
            Text(date + " · " + s.reason.replace('_', ' ').lowercase(Locale.ROOT),
                color = V2Palette.muted, fontSize = 11.sp)
        }
        if (!selecting) {
            var menu by remember { mutableStateOf(false) }
            Box {
                HorizonAction({ menu=true },Modifier.semantics { contentDescription="Actions for run " + s.id }) { Text("•••") }
                androidx.compose.material3.DropdownMenu(expanded=menu,onDismissRequest={ menu=false }) {
                    androidx.compose.material3.DropdownMenuItem(text={ Text(if (name.isBlank()) "Name run" else "Rename run") },
                        onClick={ menu=false; rename() })
                    androidx.compose.material3.DropdownMenuItem(text={ Text("Copy to game profile") },
                        onClick={ menu=false; copySetup() })
                    androidx.compose.material3.DropdownMenuItem(text={ Text(if (inArchive) "Restore" else "Archive") },
                        onClick={ menu=false; archive() })
                    androidx.compose.material3.DropdownMenuItem(text={ Text("Delete…",color=V2Palette.coral) },
                        onClick={ menu=false; delete() })
                }
            }
        }
        Text(if (moving) "◆" else "›", color = V2Palette.cyan, fontSize = 18.sp)
    }
}

@Composable
private fun RunFilter(label: String, raw: List<String>, current: String, choose: (String) -> Unit) {
    val options = remember(raw) { raw.filter { it.isNotBlank() }.distinct().sorted() }
    if (options.isEmpty() && current.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    Box {
        HorizonAction({ open = true }) { Text(current.ifBlank { label } + " ▾",maxLines=1) }
        androidx.compose.material3.DropdownMenu(expanded=open,onDismissRequest={ open=false }) {
            (listOf("") + options).forEach { option ->
                androidx.compose.material3.DropdownMenuItem(
                    text={ Text(if (option.isEmpty()) "All" else option) },
                    onClick={ open=false; choose(option) })
            }
        }
    }
}
