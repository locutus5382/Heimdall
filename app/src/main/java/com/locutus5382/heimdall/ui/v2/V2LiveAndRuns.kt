package com.locutus5382.heimdall.ui.v2

import androidx.activity.compose.BackHandler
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
            letterSpacing = 1.35.sp, fontSize = 10.sp)
        Text(heading, color = V2Palette.text, fontWeight = FontWeight.SemiBold,
            fontSize = 24.sp, lineHeight = 29.sp)
        Text(detail, color = V2Palette.muted, fontSize = 11.sp)
    }
}

@Composable
internal fun V2Surface(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .background(V2Palette.panel, RoundedCornerShape(12.dp))
            .border(1.dp, V2Palette.divider, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) { content() }
}

@Composable
internal fun V2Value(
    label: String, reading: String, caption: String = "",
    accent: Color = V2Palette.cyan,
) {
    Column(Modifier.fillMaxWidth()
        .background(V2Palette.panel, RoundedCornerShape(13.dp))
        .border(1.dp, V2Palette.divider, RoundedCornerShape(13.dp))
        .padding(horizontal = 13.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Box(Modifier.width(4.dp).height(4.dp)
                .background(accent, RoundedCornerShape(3.dp)))
            Text(label.uppercase(), color = V2Palette.muted,
                fontSize = 10.sp, maxLines = 1)
        }
        Text(reading, color = V2Palette.text, fontSize = 21.sp, fontFamily = FontFamily.Monospace,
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
    val latest = recording?.last
    BoxWithConstraints(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        val wide = maxWidth >= 570.dp
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 15.dp),
            verticalArrangement = Arrangement.spacedBy(15.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    V2PageTitle("BIFROST / LIVE", "Live observatory",
                        "Device telemetry and recording controls")
                }
                Box(Modifier.background(V2Palette.panel, RoundedCornerShape(25.dp))
                    .border(1.dp, V2Palette.border, RoundedCornerShape(25.dp))
                    .padding(horizontal = 11.dp, vertical = 7.dp)) {
                    Text("●  LOCAL", color = V2Palette.cyan, fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold)
                }
            }
            if (wide) {
                Row(Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(Modifier.weight(.88f),
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        V2RecorderCard(state, recording, onStart, onStop)
                        V2LiveHudEntry { hudSettingsOpen = true }
                        V2TestContextCard(state, onAnalyze, onRuns, onTools)
                    }
                    Column(Modifier.weight(1.12f),
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        V2LiveMetrics(latest)
                        V2LoadSignals(latest)
                    }
                }
            } else {
                V2RecorderCard(state, recording, onStart, onStop)
                V2LiveHudEntry { hudSettingsOpen = true }
                V2LiveMetrics(latest)
                V2TestContextCard(state, onAnalyze, onRuns, onTools)
                V2LoadSignals(latest)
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
            is RecorderStatus.Finished -> "SAVED"
            is RecorderStatus.Stopping, is RecorderStatus.Saving -> "SAVING"
            is RecorderStatus.NeedsAttention -> "REVIEW NEEDED"
            RecorderStatus.Preparing -> "STARTING"
            RecorderStatus.Idle -> "READY"
        }
        val accent = when (state.status) {
            is RecorderStatus.Recording -> V2Palette.cyan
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
        V2SamplingMode(state)
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Button(
                onClick = onStart,
                enabled = !state.commandPending &&
                    (state.status is RecorderStatus.Idle ||
                     state.status is RecorderStatus.Finished ||
                     (state.status is RecorderStatus.NeedsAttention &&
                      state.status.sessionId == null)),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = V2Palette.cyan,
                    contentColor = V2Palette.background),
            ) { Text("START", fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = onStop,
                enabled = !state.commandPending &&
                    (recording != null ||
                     (state.status is RecorderStatus.NeedsAttention &&
                      state.status.sessionId != null)),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            ) { Text("STOP & SAVE", color = V2Palette.amber,
                fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        }
        state.issue?.let { Text(it, color = V2Palette.coral, fontSize = 11.sp) }
        Text("One foreground recorder · Quick Settings and notification share the state",
            color = V2Palette.subtle, fontSize = 10.sp)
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
                .background(if (selected) V2Palette.raised else V2Palette.background, RoundedCornerShape(8.dp))
                .border(1.dp, if (selected) V2Palette.cyan else V2Palette.divider, RoundedCornerShape(8.dp))
                .selectable(selected = selected, enabled = canChange, role = Role.RadioButton,
                    onClick = { store.setIntervalMs(ms); interval = ms })
                .padding(horizontal = 4.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center) {
                Text((ms / 1000).toString() + "s", color = if (selected) V2Palette.cyan else V2Palette.text,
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

private data class LiveFact(val label: String, val reading: String, val tint: Color)

@Composable
private fun V2LiveMetrics(sample: DeviceSample?) {
    fun percent(value: Double?) = value?.takeIf { it.isFinite() && it in 0.0..100.0 }
        ?.let { formatV2Number(it, 0) + "%" } ?: "—"
    fun temp(value: Double?) = value?.takeIf { it.isFinite() && it in -30.0..150.0 }
        ?.let { formatV2Number(it) + "°C" } ?: "—"
    fun clock(value: Long?) = value?.takeIf { it > 0 }
        ?.let { formatV2Number(it / 1000.0, 2) + " GHz" } ?: "—"
    val facts = listOf(
        LiveFact("CPU LOAD", percent(sample?.cpuLoadPercent), V2Palette.cyan),
        LiveFact("GPU LOAD", percent(sample?.gpuLoadPercent), V2Palette.violet),
        LiveFact("CPU TEMP", temp(sample?.cpuTemperatureC), V2Palette.amber),
        LiveFact("GPU TEMP", temp(sample?.gpuTemperatureC), V2Palette.amber),
        LiveFact("CPU CLOCK", clock(sample?.cpuClockMHz), V2Palette.cyan),
        LiveFact("GPU CLOCK", clock(sample?.gpuClockMHz), V2Palette.violet),
        LiveFact("FREE RAM", sample?.availableMemoryMiB?.takeIf { it >= 0 }
            ?.let { formatV2Number(it / 1024.0) + " GiB" } ?: "—", V2Palette.violet),
        LiveFact("BATTERY", percent(sample?.batteryLevelPercent?.toDouble()), V2Palette.text),
        LiveFact("BAT TEMP", temp(sample?.batteryTemperatureC), V2Palette.amber),
        LiveFact("BAT DRAW", com.locutus5382.heimdall.ui.hud2.batteryDischargeW(sample)
            ?.let { formatV2Number(it) + " W" } ?: "—", V2Palette.text),
    )
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Text("CURRENT DEVICE READINGS", color = V2Palette.muted, fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold)
        if (sample == null) Text("Start a recording to populate measurements.",
            color = V2Palette.muted, fontSize = 12.sp)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val columns = if (maxWidth >= 560.dp) 4 else if (maxWidth >= 390.dp) 3 else 2
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                facts.chunked(columns).forEach { group ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        group.forEach { fact ->
                            Box(Modifier.weight(1f)) { V2Value(fact.label, fact.reading, accent = fact.tint) }
                        }
                        repeat(columns - group.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        Text("Battery draw is battery-terminal discharge, not game-only power.",
            color = V2Palette.muted, fontSize = 10.sp)
    }
}

@Composable
private fun V2LoadSignals(sample: DeviceSample?) {
    V2Surface {
        Text("UTILIZATION  /  INSTANTANEOUS",
            color = V2Palette.muted, fontWeight = FontWeight.SemiBold,
            fontSize = 10.sp, letterSpacing = 0.6.sp)
        V2LoadBar("CPU LOAD", sample?.cpuLoadPercent, V2Palette.cyan)
        V2LoadBar("GPU LOAD", sample?.gpuLoadPercent, V2Palette.violet)
        Text("Current measured sample, not a gameplay benchmark. " +
            "See DUKO for history, coverage and percentiles.",
            color = V2Palette.subtle, fontSize = 10.sp)
    }
}

@Composable
private fun V2LoadBar(label: String, value: Double?, accent: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = V2Palette.muted, fontSize = 10.sp,
                modifier = Modifier.weight(1f))
            Text(value?.let { formatV2Number(it, 0) + "%" } ?: "—",
                color = if (value == null) V2Palette.subtle else accent,
                fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
        }
        Box(Modifier.fillMaxWidth().height(6.dp)
            .background(V2Palette.border, RoundedCornerShape(5.dp))) {
            if (value != null && value.isFinite()) {
                Box(Modifier.fillMaxWidth((value / 100.0).toFloat()
                    .coerceIn(0f, 1f)).height(6.dp)
                    .background(accent, RoundedCornerShape(5.dp)))
            }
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
    val shown = remember(state.history, query, filter) {
        val term = query.trim().removePrefix("#")
        val dateFormat = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
        state.history.filter { run ->
            val matches = when (filter) {
                "Completed" -> run.reason == "COMPLETED"
                "Interrupted" -> run.reason != "COMPLETED"
                else -> true
            }
            matches && (term.isEmpty() || run.id.toString().contains(term) ||
                run.reason.contains(term, ignoreCase = true) ||
                dateFormat.format(Date(run.startedAtMs)).contains(term, ignoreCase = true))
        }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)) {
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
                    OutlinedButton(onClick = model::reload) { Text("REFRESH") }
                }
            }
        }
        if (state.loadingHistory) item { Text("Loading saved runs…", color = V2Palette.muted) }
        state.notice?.let { notice -> item { Text(notice, color = V2Palette.coral) } }
        items(shown, key = { it.id }) { session ->
            V2RunRow(session) { onAnalyze(session.id) }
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
private fun V2RunRow(s: SavedSession, onSelect: () -> Unit) {
    Row(Modifier.fillMaxWidth()
        .background(V2Palette.panel, RoundedCornerShape(11.dp))
        .border(1.dp, V2Palette.divider, RoundedCornerShape(11.dp))
        .clickable(onClick = onSelect).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(15.dp)) {
        Text("#" + s.id, color = V2Palette.amber, fontWeight = FontWeight.Bold,
            fontSize = 16.sp)
        Column(Modifier.weight(1f)) {
            Text(formatV2Time(s.endedAtMs - s.startedAtMs) + " · " + s.samples + " samples" +
                (s.sampleIntervalMs?.let { " · " + formatV2Number(it / 1000.0, 0) + "s cadence" } ?: ""),
                color = V2Palette.text, fontSize = 13.sp)
            Text(DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                .format(Date(s.startedAtMs)) +
                if (s.reason == "INTERRUPTED") "  •  interrupted" else "",
                color = V2Palette.muted, fontSize = 11.sp)
        }
        Text("ANALYZE  ›", color = V2Palette.cyan, fontSize = 12.sp)
    }
}
