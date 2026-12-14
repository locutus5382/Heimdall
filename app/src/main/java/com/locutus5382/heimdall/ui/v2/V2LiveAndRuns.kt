package com.locutus5382.heimdall.ui.v2

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.mutableStateListOf
import com.locutus5382.heimdall.ui.hud2.batteryDischargeW
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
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
import androidx.compose.material3.OutlinedButton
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
internal fun V2PageTitle(kicker: String, heading: String, detail: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(kicker, color = V2Palette.cyan, fontWeight = FontWeight.SemiBold,
            letterSpacing = .8.sp, fontSize = 10.sp)
        Text(heading, color = V2Palette.text, fontWeight = FontWeight.SemiBold,
            fontSize = 20.sp, lineHeight = 24.sp)
        Text(detail, color = V2Palette.muted, fontSize = 11.sp)
    }
}

@Composable
internal fun V2Surface(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .background(V2Palette.panel, RoundedCornerShape(12.dp))
            .border(1.dp, V2Palette.divider, RoundedCornerShape(12.dp))
            .padding(9.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) { content() }
}

@Composable
internal fun V2Value(
    label: String, reading: String, caption: String = "",
    accent: Color = V2Palette.cyan,
) {
    Column(Modifier.fillMaxWidth()
        .background(V2Palette.panel, RoundedCornerShape(9.dp))
        .border(1.dp, V2Palette.divider, RoundedCornerShape(9.dp))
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

/**
 * Landscape-first observatory. A narrow recording/control pane anchors the
 * left; all live sensor evidence is readable without a long scroll. The same
 * components stack naturally on narrower Android screens.
 */
@Composable
internal fun V2LiveScreen(
    state: DashboardUiState,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onAnalyze: () -> Unit,
    onRuns: () -> Unit,
    onTools: () -> Unit,
) {
    var hudSettingsOpen by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = hudSettingsOpen) { hudSettingsOpen = false }
    if (hudSettingsOpen) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = { hudSettingsOpen = false }) {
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
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    V2PageTitle("HORIZON / LIVE", "Live observatory",
                        "Device telemetry and recording controls")
                }
                OutlinedButton(onClick = { hudSettingsOpen = true }) { Text("HUD Studio") }
            }
            if (wideLayout) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1.15f)) { V2RecorderCard(state, recording, onStart, onStop) }
                    Box(Modifier.weight(1f)) { V2LiveHudEntry(compact = true) { hudSettingsOpen = true } }
                }
            } else {
                V2RecorderCard(state, recording, onStart, onStop)
                V2LiveHudEntry(compact = true) { hudSettingsOpen = true }
            }
            V2LiveMetrics(recording)
            V2TestContextCard(state, onAnalyze, onRuns, onTools)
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
            is RecorderStatus.Finished -> "SAVED"
            is RecorderStatus.Stopping, is RecorderStatus.Saving -> "SAVING"
            is RecorderStatus.NeedsAttention -> "REVIEW NEEDED"
            RecorderStatus.Preparing -> "STARTING"
            RecorderStatus.Idle -> "READY"
        }
        val accent = when (state.status) {
            is RecorderStatus.Recording -> V2Palette.coral
            is RecorderStatus.NeedsAttention -> V2Palette.amber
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
                    else -> "LOCAL"
                },
                color = V2Palette.muted, fontSize = 11.sp
            )
        }
        Text(
            when (val s = state.status) {
                is RecorderStatus.Recording ->
                    s.persistedSamples.toString() + " samples saved"
                is RecorderStatus.Finished ->
                    s.samples.toString() + " samples completed"
                is RecorderStatus.NeedsAttention -> "Recording requires review"
                is RecorderStatus.Stopping, is RecorderStatus.Saving ->
                    "Finishing the current recording"
                else -> "Ready to observe a test session"
            },
            color = V2Palette.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
        val canStart = state.status is RecorderStatus.Idle ||
            state.status is RecorderStatus.Finished ||
            (state.status is RecorderStatus.NeedsAttention && state.status.sessionId == null)
        val canStop = recording != null ||
            (state.status is RecorderStatus.NeedsAttention && state.status.sessionId != null)
        if (canStart) {
            V2SamplingMode(state)
            Button(onClick = onStart, enabled = !state.commandPending,
                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                colors = ButtonDefaults.buttonColors(containerColor = V2Palette.orange,
                    contentColor = V2Palette.background)) { Text("START", fontWeight = FontWeight.Bold) }
        } else if (canStop) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(recording?.let { "${it.intervalMs / 1000}s cadence · locked" } ?: "Review active session",
                    modifier = Modifier.weight(1f), color = V2Palette.muted, fontSize = 11.sp)
                Button(onClick = onStop, enabled = !state.commandPending,
                    colors = ButtonDefaults.buttonColors(containerColor = V2Palette.coral,
                        contentColor = V2Palette.background)) {
                    Text("STOP & SAVE", fontWeight = FontWeight.Bold)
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
    Text("NEXT RECORDING · SAMPLING", color = V2Palette.muted, fontSize = 10.sp,
        fontWeight = FontWeight.Bold)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        listOf(1_000L to "Precision · 1s", 3_000L to "Balanced · 3s",
            5_000L to "Lightweight · 5s").forEach { (ms, label) ->
            val selected = (state.status as? RecorderStatus.Recording)?.intervalMs
                ?.let { it == ms } ?: (interval == ms)
            Column(Modifier.weight(1f).heightIn(min = 60.dp)
                .background(if (selected) V2Palette.selection else V2Palette.background, RoundedCornerShape(8.dp))
                .border(1.dp, if (selected) V2Palette.cyan else V2Palette.divider, RoundedCornerShape(8.dp))
                .v2FocusOutline().selectable(selected = selected, enabled = canChange, role = Role.RadioButton,
                    onClick = { store.setIntervalMs(ms); interval = ms })
                .padding(horizontal = 4.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center) {
                Text((ms / 1000).toString() + "s", color = V2Palette.text,
                    fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Text(label, color = V2Palette.muted, fontSize = 10.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
    val active = state.status as? RecorderStatus.Recording
    Text(if (active != null) "Recording: " + active.intervalMs / 1000L + "s · locked"
        else when (interval) {
            1_000L -> "Precision · 3,600 nominal samples/hour"
            5_000L -> "Lightweight · 720 nominal samples/hour"
            else -> "Balanced · 1,200 nominal samples/hour"
        } + if (!canChange) " · Mode locked" else "",
        color = V2Palette.subtle, fontSize = 10.sp)
}

@Composable
private fun V2TestContextCard(
    state: DashboardUiState,
    onAnalyze: () -> Unit,
    onRuns: () -> Unit,
    onTools: () -> Unit,
) {
    V2Surface {
        Text("TEST CONTEXT", color = V2Palette.amber, fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.sp, fontSize = 11.sp)
        Text(state.testProfile.title, color = V2Palette.text,
            fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        Text(state.testProfile.details, color = V2Palette.muted,
            fontSize = 11.sp, maxLines = 2)
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            OutlinedButton(onClick = onAnalyze, modifier = Modifier.weight(1f)) {
                Text("DUKO", color = V2Palette.cyan, fontSize = 11.sp)
            }
            OutlinedButton(onClick = onRuns, modifier = Modifier.weight(1f)) {
                Text("RUNS", color = V2Palette.text, fontSize = 11.sp)
            }
            OutlinedButton(onClick = onTools, modifier = Modifier.weight(1f)) {
                Text("TOOLS", color = V2Palette.amber, fontSize = 11.sp)
            }
        }
    }
}

/** Avoid retaining the per-core and policy maps of sixty full device samples. */
internal data class LivePoint(val time: Long, val cpu: Double?, val gpu: Double?,
    val temperature: Double?, val watts: Double?) {
    fun reading(index: Int): Double? = when (index) {
        0 -> cpu
        1 -> gpu
        2 -> temperature
        else -> watts
    }
}

internal fun livePoint(sample: DeviceSample): LivePoint = LivePoint(
    sample.observedElapsedMs ?: -1L,
    sample.cpuLoadPercent?.takeIf { it in 0.0..100.0 },
    sample.gpuLoadPercent?.takeIf { it in 0.0..100.0 },
    sample.cpuTemperatureC?.takeIf { it in -30.0..150.0 },
    batteryDischargeW(sample)
)

@Composable
private fun V2LiveMetrics(recording: RecorderStatus.Recording?) {
    val sample = recording?.last
    val current = remember(sample) { sample?.let(::livePoint) }
    val recent = remember(recording?.sessionId) { mutableStateListOf<LivePoint>() }
    LaunchedEffect(recording?.sessionId, current) {
        if (current != null && current.time > (recent.lastOrNull()?.time ?: -1L)) {
            if (recent.size == 60) recent.removeAt(0)
            recent.add(current)
        }
    }
    var focus by rememberSaveable { mutableStateOf(0) }
    var details by rememberSaveable { mutableStateOf(false) }
    val labels = remember { listOf("CPU LOAD", "GPU LOAD", "CPU TEMP", "BAT DRAW") }
    val units = remember { listOf("%", "%", "°C", " W") }
    val colors = remember { listOf(V2Palette.orange, V2Palette.cobalt, V2Palette.yellow, Color(0xFF61D8ED)) }
    fun display(v: Double?, i: Int) = v?.let { formatV2Number(it, if (i < 2) 0 else 1) + units[i] } ?: "—"
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth >= 500.dp) 4 else 2
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            labels.indices.chunked(columns).forEach { group ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    group.forEach { i ->
                        val active = i == focus
                        val shape = RoundedCornerShape(13.dp)
                        Column(Modifier.weight(1f)
                            .background(if (active) V2Palette.raised else V2Palette.panel, shape)
                            .border(if (active) 2.dp else 1.dp, if (active) colors[i] else V2Palette.divider, shape)
                            .v2FocusOutline().selectable(selected = active, role = Role.Tab, onClick = { focus = i })
                            .padding(10.dp)) {
                            Text(labels[i], color = V2Palette.muted, fontSize = 11.sp)
                            Text(display(current?.reading(i), i), color = colors[i], fontSize = 21.sp,
                                fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
    if (recording != null) V2Surface {
        val points = recent.toList()
        val span = (points.lastOrNull()?.time ?: 0L) - (points.firstOrNull()?.time ?: 0L)
        val valid = remember(points, focus) { points.mapNotNull { it.reading(focus) } }
        Text(labels[focus] + "   ·   Last " + formatV2Time(span),
            color = V2Palette.text, fontSize = 12.sp)
        if (span <= 0L || valid.isEmpty()) {
            Text(if (points.size < 2) "Waiting for readings…" else "No readings for this metric",
                color = V2Palette.muted, fontSize = 12.sp)
        } else {
            val low = minOf(0.0, valid.minOrNull() ?: 0.0)
            val high = if (focus < 2) 100.0 else maxOf(1.0, kotlin.math.ceil(valid.maxOrNull() ?: 1.0))
            Text("Scale  ${display(low, focus)} – ${display(high, focus)}", color = V2Palette.muted, fontSize = 11.sp)
            Canvas(Modifier.fillMaxWidth().height(96.dp).padding(4.dp)) {
                for (n in 0..4) {
                    val y = size.height * n / 4f
                    drawLine(V2Palette.divider, Offset(0f, y), Offset(size.width, y))
                }
                var previous: Offset? = null
                var lastTime = 0L
                points.forEach { point ->
                    val stamp = point.time
                    val dot = point.reading(focus)?.let {
                        Offset(size.width * ((stamp - points.first().time).toDouble() / span).toFloat(),
                            size.height * ((high - it) / (high - low)).toFloat())
                    }
                    if (dot != null) {
                        if (stamp - lastTime <= recording.intervalMs * 2) {
                            previous?.let { drawLine(colors[focus], it, dot, 2.dp.toPx()) }
                        }
                        drawCircle(colors[focus], 2.dp.toPx(), dot)
                    }
                    previous = dot
                    lastTime = stamp
                }
            }
        }
        if (focus == 3) Text("Battery discharge covers the entire device.", color = V2Palette.muted, fontSize = 11.sp)
    } else Text("Start a recording to see live history.", color = V2Palette.muted, fontSize = 12.sp)
    fun clock(x: Long?) = x?.takeIf { it > 0 }?.let { "$it MHz" } ?: "—"
    fun temp(x: Double?) = display(x?.takeIf { it in -30.0..150.0 }, 2)
    val ram = sample?.availableMemoryMiB?.takeIf { it >= 0 }?.let { formatV2Number(it / 1024.0) + " GiB" } ?: "—"
    V2Surface {
        Text("CPU  ${clock(sample?.cpuClockMHz)}    ·    GPU  ${clock(sample?.gpuClockMHz)}    ·    Free RAM  $ram",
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

@Composable
internal fun V2RunsScreen(
    model: SessionScreenViewModel,
    refreshKey: Long,
    onAnalyze: (Long) -> Unit,
) {
    val state by model.ui.collectAsStateWithLifecycle()
    LaunchedEffect(refreshKey) { model.refresh(refreshKey) }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("All") }
    var longestFirst by rememberSaveable { mutableStateOf(false) }
    val archive = remember(state.history, longestFirst) {
        val dateFormat = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
        val sorted = if (longestFirst) state.history.sortedByDescending { it.endedAtMs - it.startedAtMs }
            else state.history.sortedByDescending { it.startedAtMs }
        sorted.map { it to dateFormat.format(Date(it.startedAtMs)) }
    }
    val shown = remember(archive, query, filter) {
        val term = query.trim().removePrefix("#")
        archive.filter { (run, date) ->
            val matches = when (filter) {
                "Completed" -> run.reason == "COMPLETED"
                "Interrupted" -> run.reason != "COMPLETED"
                else -> true
            }
            matches && (term.isEmpty() || run.id.toString().contains(term) ||
                run.reason.contains(term, ignoreCase = true) ||
                date.contains(term, ignoreCase = true))
        }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item {
            V2PageTitle("LOCAL ARCHIVE", "Runs", "Open saved recordings and inspect the original measurements")
        }
        item {
            V2Surface {
                OutlinedTextField(value = query, onValueChange = { query = it.take(80) },
                    label = { Text("Find loaded runs by ID or date") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("All", "Completed", "Interrupted").forEach { mode ->
                        FilterChip(selected = mode == filter, onClick = { filter = mode },
                            label = { Text(mode) })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(shown.size.toString() + " of " + state.history.size + " loaded runs",
                        color = V2Palette.muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    androidx.compose.material3.TextButton(onClick = { longestFirst = !longestFirst }) {
                        Text(if (longestFirst) "Longest ↓" else "Newest ↓", fontSize = 12.sp)
                    }
                    OutlinedButton(onClick = model::reload) { Text("REFRESH") }
                }
            }
        }
        if (state.loadingHistory) item { Text("Loading saved runs…", color = V2Palette.muted) }
        state.notice?.let { notice -> item { Text(notice, color = V2Palette.coral) } }
        items(shown, key = { it.first.id }) { (session, date) ->
            V2RunRow(session, date) { onAnalyze(session.id) }
        }
        if (shown.isEmpty() && !state.loadingHistory) item {
            V2Surface {
                Text(if (state.history.isEmpty()) "No saved recordings yet. Start from Live."
                    else "No matching loaded runs. Clear filters or load older recordings.",
                    color = V2Palette.muted)
                if (query.isNotEmpty() || filter != "All")
                    OutlinedButton(onClick = { query = ""; filter = "All" }) { Text("CLEAR FILTERS") }
            }
        }
        if (state.hasMoreHistory) item {
            OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = model::loadOlder) { Text("LOAD OLDER") }
        }
    }
}

@Composable
private fun V2RunRow(s: SavedSession, date: String, onSelect: () -> Unit) {
    Row(Modifier.fillMaxWidth()
        .background(V2Palette.panel, RoundedCornerShape(11.dp))
        .border(1.dp, V2Palette.divider, RoundedCornerShape(11.dp))
        .v2FocusOutline().clickable(onClick = onSelect).padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(15.dp)) {
        Text("#" + s.id, color = V2Palette.text, fontWeight = FontWeight.Bold,
            fontSize = 16.sp)
        Column(Modifier.weight(1f)) {
            Text(formatV2Time(s.endedAtMs - s.startedAtMs) + " · " + s.samples + " samples" +
                (s.sampleIntervalMs?.let { " · " + formatV2Number(it / 1000.0, 0) + "s cadence" } ?: ""),
                color = V2Palette.text, fontSize = 13.sp)
            Text(date + " · " + s.reason.replace('_', ' ').lowercase(Locale.ROOT),
                color = V2Palette.muted, fontSize = 11.sp)
        }
        Text("ANALYZE  ›", color = V2Palette.cyan, fontSize = 12.sp)
    }
}
