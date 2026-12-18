package com.locutus5382.heimdall.ui.v2

import com.locutus5382.heimdall.engine.duko.LinkedFps

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import com.locutus5382.heimdall.ui.AbWindowPreset
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import com.locutus5382.heimdall.engine.duko.DukoComparisonQuality
import com.locutus5382.heimdall.engine.duko.DukoMetricDifference
import com.locutus5382.heimdall.recording.SavedSession
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.locutus5382.heimdall.recording.GameplayMemory
import com.locutus5382.heimdall.ui.CompareScreenViewModel
import com.locutus5382.heimdall.ui.ComparisonExport
import com.locutus5382.heimdall.ui.DukoMultiRunViewModel
import com.locutus5382.heimdall.ui.DiagnosticsViewModel
import com.locutus5382.heimdall.recording.DukoVisualRenderer
import com.locutus5382.heimdall.BuildConfig
import com.locutus5382.heimdall.R

/**
 * New layouts; old DUKO comparisons and device probes remain the sole
 * calculation/data source. Visual-report editing is an R2 presentation task.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun V2CompareScreen(
    model: CompareScreenViewModel,
    multi: DukoMultiRunViewModel,
    refreshKey: Long,
) {
    val state by model.ui.collectAsStateWithLifecycle()
    val many by multi.ui.collectAsStateWithLifecycle()
    var multiMode by rememberSaveable { mutableStateOf(false) }
    var abVisible by rememberSaveable { mutableIntStateOf(8) }
    var multiVisible by rememberSaveable { mutableIntStateOf(12) }
    // Paging is presentation-only; the current selected IDs and DUKO
    // comparison state continue to live in their existing ViewModels.
    val names = rememberRunNames(state.sessions)
    val multiNames = rememberRunNames(many.sessions)
    val abIds = state.sessions.map { it.id }
    LaunchedEffect(refreshKey) {
        model.refresh(refreshKey)
        multi.refresh(refreshKey)
    }
    var editRuns by rememberSaveable { mutableStateOf(false) }
    var showExports by rememberSaveable { mutableStateOf(false) }
    var cautionsOpen by rememberSaveable(state.report?.sessionA, state.report?.sessionB) { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
    val workspaceHeight = (maxHeight - 24.dp).coerceAtLeast(220.dp)
    val fixedWorkspace = maxWidth >= 584.dp && maxHeight >= 275.dp && !multiMode &&
        state.report != null && !editRuns && !showExports && !cautionsOpen
    val pageScroll = rememberScrollState()
    Column(Modifier.fillMaxSize().then(if (fixedWorkspace) Modifier else Modifier.verticalScroll(pageScroll))
        .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)) {
        if (!fixedWorkspace) V2PageTitle("Compare")
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            if (fixedWorkspace) Text("Compare", color = V2Palette.text, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
            HorizonChoice(selected = !multiMode, onClick = { multiMode = false }, label = { Text("A/B") })
            HorizonChoice(selected = multiMode, onClick = { multiMode = true }, label = { Text("Multi-run") })
            if (!multiMode && state.report != null) {
                HorizonAction(onClick = { editRuns = !editRuns; showExports = false }) { Text(if (editRuns) "Close selection" else "Change runs", fontSize = 10.sp) }
                HorizonAction(onClick = { showExports = !showExports; editRuns = false }) { Text(if (showExports) "Back to results" else "Export", fontSize = 10.sp) }
            }
        }
        if (!multiMode) {
            if (state.report == null || editRuns) V2Surface {
                val picker: @Composable (Boolean) -> Unit = { first ->
                    val id = if (first) state.a else state.b
                    val tint = if (first) V2Palette.runA else V2Palette.runB
                    Column(Modifier.fillMaxWidth().horizonCard(tint, true).padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(if (first) "A  ·  Baseline" else "B  ·  Candidate",
                            color = tint, fontWeight = FontWeight.Bold)
                        V2RunChoiceGroup(abIds, id, abVisible, accent = tint, captions = state.sessions.associate { it.id to it.runName(names) }) { run ->
                            if (first) model.selectA(run) else model.selectB(run)
                        }
                        state.sessions.firstOrNull { it.id == id }?.let { V2SelectedRunSummary(it, tint) }
                    }
                }
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    if (maxWidth >= 560.dp) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.weight(1f)) { picker(true) }
                            Box(Modifier.weight(1f)) { picker(false) }
                        }
                    } else Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        picker(true)
                        picker(false)
                    }
                }
                V2RunPageControl(
                    visibleCount = abVisible,
                    loadedCount = state.sessions.size,
                    hasMore = state.hasMoreSessions,
                    loading = state.loading,
                    onMore = {
                        if (abVisible < state.sessions.size) {
                            abVisible = (abVisible + 8).coerceAtMost(state.sessions.size)
                        } else if (state.hasMoreSessions) {
                            abVisible += 8
                            model.loadOlder()
                        }
                    },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    HorizonAction(onClick = model::cycleA) {
                        Text("A: " + state.presetA.name, color = V2Palette.muted)
                    }
                    HorizonAction(onClick = model::cycleB) {
                        Text("B: " + state.presetB.name, color = V2Palette.muted)
                    }
                }
                if (state.presetA == AbWindowPreset.CUSTOM) V2CustomAbRange("A", state.startA, state.endA,
                    model::setStartA, model::setEndA, V2Palette.cyan)
                if (state.presetB == AbWindowPreset.CUSTOM) V2CustomAbRange("B", state.startB, state.endB,
                    model::setStartB, model::setEndB, V2Palette.runB)
                HorizonChoice(state.matched, onClick = { model.setMatched(!state.matched) },
                    label = { Text(if (state.matched) "✓ Matched duration · trim longer end" else "Match durations") })
                Button(onClick = { editRuns = false; model.compare() }, enabled = state.canCompare, modifier = Modifier.fillMaxWidth()) {
                    Text(if (state.busy) "ANALYZING…" else "COMPARE SELECTED RUNS")
                }
                state.issue?.let { Text(it, color = V2Palette.coral) }
            }
            state.report?.let { result ->
                var selectedTraceName by rememberSaveable(result.sessionA, result.sessionB, state.selectedWindows?.first?.startMs, state.selectedWindows?.first?.endMs, state.selectedWindows?.second?.startMs, state.selectedWindows?.second?.endMs) { mutableStateOf<String?>(null) }
                val cadenceA = state.sessions.firstOrNull { it.id == result.sessionA }?.sampleIntervalMs
                val cadenceB = state.sessions.firstOrNull { it.id == result.sessionB }?.sampleIntervalMs
                val cadenceDiffers = cadenceA != null && cadenceB != null && cadenceA != cadenceB
                val conditionCount = result.contextWarnings.count { it != "TAG_MATCH_DOES_NOT_PROVE_EQUAL_WORKLOAD" } +
                    (if (cadenceDiffers) 1 else 0)
                val selectedTrace = V2AbTraceMetric.entries.firstOrNull { it.name == selectedTraceName }
                LaunchedEffect(result.sessionA, result.sessionB, state.selectedWindows) { model.loadTraces() }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (fixedWorkspace) {
                        val windows = state.selectedWindows
                        Text("A " + (state.sessions.firstOrNull { it.id == result.sessionA }?.runCaption(names) ?: "#${result.sessionA}") + " · " + (windows?.first?.durationMs?.let(::formatV2Time) ?: "—"), Modifier.weight(1f), maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, color = V2Palette.runA, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text("B " + (state.sessions.firstOrNull { it.id == result.sessionB }?.runCaption(names) ?: "#${result.sessionB}") + " · " + (windows?.second?.durationMs?.let(::formatV2Time) ?: "—"), Modifier.weight(1f), maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, color = V2Palette.runB, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        HorizonAction({ cautionsOpen = true }) {
                            Text(result.quality.name.replace('_', ' ') + " · Conditions ($conditionCount) ▾",
                                color = V2Palette.yellow, fontSize = 11.sp)
                        }
                    } else {
                    Box(Modifier.weight(1f)) { V2CompareRunCard("RUN A", state.sessions.firstOrNull { it.id == result.sessionA }, V2Palette.cyan) }
                    Box(Modifier.weight(1f)) { V2CompareRunCard("RUN B", state.sessions.firstOrNull { it.id == result.sessionB }, V2Palette.runB) }
                    }
                }
                if (!fixedWorkspace) Column(Modifier.fillMaxWidth().horizonCard()
                    .padding(horizontal = 6.dp, vertical = 0.dp)) {
                    androidx.compose.material3.TextButton(onClick = { cautionsOpen = !cautionsOpen }) {
                        Text(result.quality.name.replace('_', ' ') + " · Conditions (" + conditionCount + ") " +
                            (if (cautionsOpen) "▴" else "▾"), color = V2Palette.yellow)
                    }
                    if (cautionsOpen) {
                    Text("A #" + result.sessionA + "  →  B #" + result.sessionB +
                        "   /   " + result.quality,
                        color = V2Palette.cyan, fontWeight = FontWeight.Bold)
                    if ("CROSS_RUNTIME_COMPARE_DEVICE_SIGNALS_NOT_GAME_PERFORMANCE" in result.contextWarnings) {
                        Text("Cross-runtime A/B · compare device signals only. Match game scene, resolution, FPS cap, frame generation and driver; no game-performance winner is inferred.",
                            color = V2Palette.amber, fontSize = 12.sp)
                    }
                    if (cadenceDiffers) {
                        Text("Different original cadences: brief peaks may not be equally observable.",
                            color = V2Palette.amber, fontSize = 11.sp)
                    }
                    state.selectedWindows?.let { (a, b) ->
                        Text("Analyzed windows: A " + formatV2Time(a.durationMs) +
                            " · B " + formatV2Time(b.durationMs), color = V2Palette.muted, fontSize = 11.sp)
                    }
                    state.traceOverlays?.let { HorizonOpeningConditions(it) }
                    result.contextWarnings.forEach { warning ->
                        Text(warning.replace('_', ' '), color = V2Palette.amber,
                            fontSize = 11.sp)
                    }
                    }
                }
                val linkContext = androidx.compose.ui.platform.LocalContext.current
                val fpsA = linkContext.linkedFps(state.sessions.firstOrNull { it.id == result.sessionA })
                val fpsB = linkContext.linkedFps(state.sessions.firstOrNull { it.id == result.sessionB })
                val fpsChange = LinkedFps.difference(fpsA, fpsB,
                    result.quality != DukoComparisonQuality.NOT_COMPARABLE &&
                    "CROSS_RUNTIME_COMPARE_DEVICE_SIGNALS_NOT_GAME_PERFORMANCE" !in result.contextWarnings)
                val polledA = rememberFpsTrace(result.sessionA)
                val polledB = rememberFpsTrace(result.sessionB)
                val matrixPanel: @Composable () -> Unit = {
                    state.selectedWindows?.let { (a,b) ->
                        GameplayEntry(ReviewRun(result.sessionA,a),ReviewRun(result.sessionB,b),
                            result.quality != DukoComparisonQuality.NOT_COMPARABLE && !cadenceDiffers &&
                            result.contextWarnings.none { it in setOf("CROSS_RUNTIME_COMPARE_DEVICE_SIGNALS_NOT_GAME_PERFORMANCE",
                                "WORKLOAD_NOT_DECLARED","GAMING_RUNTIME_NOT_DECLARED","EMULATOR_TAG_DIFFERS",
                                "TEST_CONDITIONS_NOT_CONFIRMED") })
                    }
                    V2Surface {
                    if (polledA != null || polledB != null) {
                        var details by rememberSaveable(result.sessionA,result.sessionB) { mutableStateOf(false) }
                        HorizonAction({ details = !details }) { Text(if (details) "Hide full-run FPS" else "Inspect full-run FPS") }
                        if (details) FrameChart(polledA, polledB, comparing = true)
                    }
                    if (fpsA != null || fpsB != null) {
                        var showFps by rememberSaveable(result.sessionA, result.sessionB) { mutableStateOf(true) }
                        HorizonChoice(showFps, { showFps = !showFps }, { Text("Imported FPS · whole sessions") })
                        if (showFps) {
                            Text("A    " + (fpsA?.label() ?: "Unlinked"), color = V2Palette.runA, fontSize = 12.sp)
                            Text("B    " + (fpsB?.label() ?: "Unlinked"), color = V2Palette.runB, fontSize = 12.sp)
                            Text(fpsChange, color = V2Palette.text, fontSize = 12.sp)
                            Text("Imported values stay fixed when the analysis range changes.", color = V2Palette.muted, fontSize = 11.sp)
                        }
                    }
                    HorizonComparison(result, selectedTrace) { selectedTraceName = it.name }
                    var showAll by rememberSaveable(result.sessionA, result.sessionB) { mutableStateOf(false) }
                    val items = result.metrics.values
                    val measured = items.filter { it.aMean?.isFinite() == true || it.bMean?.isFinite() == true }
                    Row(Modifier.fillMaxWidth().padding(horizontal = 5.dp)) {
                        Text(if (state.matched) "Matched avg" else "Time mean", Modifier.weight(1.65f), color = V2Palette.muted, fontSize = 11.sp)
                        Text("A", Modifier.weight(1f), color = V2Palette.runA, fontSize = 11.sp)
                        Text("B", Modifier.weight(1f), color = V2Palette.runB, fontSize = 11.sp)
                        Text("B − A", Modifier.weight(1f), color = V2Palette.muted, fontSize = 11.sp)
                    }
                    val visible = if (showAll || measured.isEmpty()) items else measured
                    visible.forEach { item ->
                        val trace = V2AbTraceMetric.from(item.metric)
                        val selected = trace != null && selectedTrace == trace
                        val comparable = result.quality != DukoComparisonQuality.NOT_COMPARABLE &&
                            item.quality != DukoComparisonQuality.NOT_COMPARABLE &&
                            item.delta?.isFinite() == true && item.aMean?.isFinite() == true &&
                            item.bMean?.isFinite() == true
                        Row(Modifier.fillMaxWidth()
                            .background(if (selected) V2Palette.selection else Color.Transparent, RoundedCornerShape(9.dp))
                            .v2FocusOutline().selectable(selected = selected, enabled = trace != null,
                                role = Role.Tab, onClick = { selectedTraceName = trace?.name })
                            .padding(horizontal = 5.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1.65f)) {
                                Text(metricCaption(item.metric), color = if (selected) V2Palette.cyan else V2Palette.text,
                                    fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold)
                                val note = when {
                                    !comparable -> "No comparison"
                                    "QUALIFIED_METRIC_EVIDENCE" in item.warnings -> "Qualified"
                                    selected -> "On chart"
                                    else -> null
                                }
                                if (note != null) Text(note, color = V2Palette.subtle, fontSize = 9.sp, lineHeight = 12.sp)
                            }
                            val scale = if (comparable) comparisonScale(item) else null
                            listOf(item.aMean to V2Palette.runA, item.bMean to V2Palette.runB).forEach { (value, tint) ->
                                Column(Modifier.weight(1f).padding(end = 5.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    val unit = item.metric.unit.symbol
                                    Text(value?.takeIf { it.isFinite() }?.let {
                                        formatV2Number(it, if (kotlin.math.abs(it) >= 1000) 0 else 1) + unit
                                    } ?: "—",
                                        color = tint, fontSize = 11.sp, lineHeight = 14.sp)
                                    if (scale != null && value != null) MetricFill(value / scale, tint)
                                }
                            }
                            Column(Modifier.weight(1f)) {
                                Text(if (comparable) comparisonDelta(item) else "—",
                                    color = if (comparable) V2Palette.text else V2Palette.muted,
                                    fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold)
                                if (comparable && selected && item.metric.unit.symbol != "°C")
                                    item.percentChange?.takeIf { it.isFinite() }?.let {
                                        Text(signedV2(it) + "% rel.", color = V2Palette.muted, fontSize = 10.sp)
                                    }
                            }
                        }
                    }
                    if (measured.isNotEmpty() && measured.size < items.size) HorizonAction({ showAll = !showAll }) {
                        Text(if (showAll) "Hide missing sensors" else "Missing sensors (${items.size - measured.size})")
                    }
                    Text("Each row shares one scale. A dash means no valid comparison.",
                        color = V2Palette.subtle, fontSize = 10.sp)
                }
                }
                var expanded by rememberSaveable(result.sessionA,result.sessionB) { mutableStateOf(false) }
                val timelinePanel: @Composable () -> Unit = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (state.traceOverlays == null) V2Surface {
                    Text("RUN COMPARISON / RECORDED TRACES", color = V2Palette.cyan,
                        fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    HorizonAction(enabled = !state.tracesBusy && state.traceOverlays == null && !state.busy,
                        onClick = model::loadTraces) {
                        Text(if (state.tracesBusy) "Reading traces…" else if (state.tracesIssue == null) "Load A/B charts" else "Retry A/B charts")
                    }
                    state.tracesIssue?.let { Text(it, color = V2Palette.amber, fontSize = 11.sp) }
                }
                state.traceOverlays?.let { V2AbRunOverlay(it, selectedTrace, compact = fixedWorkspace && !expanded, framesA = polledA, framesB = polledB) { metric -> selectedTraceName = metric?.name } }
                    }
                }
                if (!showExports) BoxWithConstraints(if (fixedWorkspace) Modifier.weight(1f).fillMaxWidth() else Modifier.fillMaxWidth()) {
                    if (maxWidth >= 560.dp) {
                        Column {
                        HorizonAction({ expanded = !expanded }) { Text(if (expanded) "Show table" else "Expand charts") }
                        Row(if (fixedWorkspace) Modifier.fillMaxSize() else Modifier.heightIn(max = workspaceHeight), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!expanded) Box(Modifier.weight(1.13f).verticalScroll(rememberScrollState())) { matrixPanel() }
                            Box(Modifier.weight(1f).verticalScroll(rememberScrollState())) { timelinePanel() }
                        }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            matrixPanel()
                            timelinePanel()
                        }
                    }
                }
                if (showExports) V2Surface {
                    Text("Export comparison",
                        color = V2Palette.cyan, fontWeight = FontWeight.Bold)
                    val allowed = !state.busy && !state.writing &&
                        !state.visualWriting && state.pendingExport == null &&
                        state.pendingVisual == null
                    var pages by rememberSaveable { mutableStateOf(2) }
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        listOf("Quick PDF", "Full PDF", "Technical PDF").forEachIndexed { index, label ->
                            HorizonChoice(pages == index + 1, { pages = index + 1 }, { Text(label) })
                        }
                    }
                    Text(when (pages) {
                        1 -> "One page · findings and measurements"
                        2 -> "Recorded temperature, power, clocks and load"
                        else -> "Summary, charts and evidence notes"
                    }, color = V2Palette.muted, fontSize = 11.sp)
                    if (pages > 1 && state.traceOverlays == null) {
                        if (state.tracesBusy) Text("Loading charts…", color = V2Palette.muted)
                        else HorizonAction(onClick = model::loadTraces) { Text("Retry loading charts") }
                    }
                    V2AbTextExportActions(
                        allowed = allowed,
                        onPrepare = model::prepareExport,
                        onResult = model::onExportResult,
                    )
                    val context = androidx.compose.ui.platform.LocalContext.current
                    val linked = listOf(result.sessionA, result.sessionB).map { id ->
                        context.linkSummary(state.sessions.firstOrNull { it.id == id })
                    }
                    var include by rememberSaveable(result.sessionA, result.sessionB) { mutableStateOf(false) }
                    if (pages == 3 && linked.any { it.isNotBlank() }) {
                        HorizonChoice(include, { include = !include }, { Text("Include linked session summaries") })
                    }
                    var setup by rememberSaveable(result.sessionA,result.sessionB) { mutableStateOf(false) }
                    if (pages == 3 && result.setups.any { it.isNotBlank() })
                        HorizonChoice(setup, { setup = !setup }, { Text("Include game, runtime and settings tags") })
                    var showPolls by rememberSaveable(result.sessionA,result.sessionB) { mutableStateOf(false) }
                    if (pages == 3 && (polledA != null || polledB != null))
                        HorizonChoice(showPolls, { showPolls = !showPolls }, { Text("Include full-run FPS polls and package names") })
                    val polls = if (pages == 3 && showPolls) listOf(polledA,polledB).map { trace ->
                        trace?.let {
                            com.locutus5382.heimdall.engine.duko.PrintPolls(it.printSummary,it.values,it.sessionMs)
                        }
                    } else emptyList()
                    val attachments = if (include && pages == 3)
                        linked + listOfNotNull(fpsChange.takeIf { fpsA != null && fpsB != null }) else emptyList()
                    var preview by rememberSaveable { mutableStateOf(false) }
                    HorizonAction({ preview = !preview }) { Text(if (preview) "Close preview" else "Preview PDF") }
                    if (preview) {
                        val snapshot = androidx.compose.runtime.remember(result, pages, state.traceOverlays, attachments, setup, polls) {
                            model.previewDocument(pages, attachments, setup && pages == 3, polls)?.printData
                        }
                        if (snapshot != null) ComparisonPreview(snapshot)
                    }
                    V2VisualReportExportActions(
                        allowed = allowed && (pages == 1 || state.traceOverlays != null),
                        onPrepare = { model.preparePrint(it, pages, attachments, setup && pages == 3, polls) },
                        onResult = model::onVisualResult,
                    )
                    state.exportStatus?.let {
                        Text(it, color = V2Palette.muted, fontSize = 11.sp)
                    }
                    state.visualStatus?.let {
                        Text(it, color = V2Palette.muted, fontSize = 11.sp)
                    }
                    Text("PDF and PNG use the same pages. Linked summaries are optional on page 3.",
                        color = V2Palette.subtle, fontSize = 10.sp)
                }
            }
        } else {
            V2Surface {
                Text("SELECT 2–6 SAVED RUNS", color = V2Palette.cyan,
                    fontWeight = FontWeight.Bold)
                Text("First selected run is baseline. Use SET BASELINE to promote another.",
                    color = V2Palette.muted, fontSize = 12.sp)
                many.sessions.take(multiVisible).forEach { run ->
                    Row(Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HorizonAction(onClick = { multi.toggle(run.id) }) {
                            Text((if (run.id in many.selected) "✓ " else "+ ") +
                                run.runCaption(multiNames), color = V2Palette.cyan)
                        }
                        if (run.id in many.selected) HorizonAction(
                            onClick = { multi.baseline(run.id) }
                        ) { Text(if (many.selected.firstOrNull() == run.id)
                            "BASELINE A" else "SET BASELINE") }
                    }
                }
                V2RunPageControl(
                    visibleCount = multiVisible,
                    loadedCount = many.sessions.size,
                    hasMore = false,
                    loading = many.loading,
                    onMore = {
                        multiVisible = (multiVisible + 12).coerceAtMost(many.sessions.size)
                    },
                )
                Text("Selected " + many.selected.size + " / 6 runs · " +
                    "up to 100 most recent saved runs.",
                    color = V2Palette.muted, fontSize = 11.sp)
                HorizonAction(onClick = multi::cyclePreset) {
                    Text("WINDOW " + many.preset.name)
                }
                Button(onClick = multi::analyze, enabled = many.canCompare) {
                    Text(if (many.busy) "ANALYZING…" else "ANALYZE SELECTED RUNS")
                }
                many.issue?.let { Text(it, color = V2Palette.coral) }
            }
            many.analyzed?.let { analyzed ->
                V2Surface {
                    Text(analyzed.sessionCount.toString() + " runs  •  " +
                        analyzed.qualifiedPairs + " eligible comparisons",
                        color = V2Palette.cyan, fontWeight = FontWeight.Bold)
                    Text("Baseline #" + analyzed.baseline.sessionId,
                        color = V2Palette.text)
                }
                V2Surface {
                    Text("TIME-ALIGNED CPU / GPU EVIDENCE",
                        color = V2Palette.cyan, fontWeight = FontWeight.Bold,
                        fontSize = 12.sp)
                    Text("Optional, on-demand source reading for each selected " +
                        "session. Lines are aligned by elapsed time, not by " +
                        "matching frames or synchronized game scenes.",
                        color = V2Palette.muted, fontSize = 11.sp)
                    HorizonAction(
                        enabled = many.traceOverlays == null &&
                            !many.tracesBusy && !many.busy && !many.writing,
                        onClick = multi::loadTraces
                    ) {
                        Text(if (many.tracesBusy) "READING TRACES…"
                            else if (many.traceOverlays != null) "TRACES LOADED"
                            else "SHOW TIMELINE OVERLAY", fontSize = 11.sp)
                    }
                    many.tracesIssue?.let {
                        Text(it, color = V2Palette.coral, fontSize = 11.sp)
                    }
                }
                many.traceOverlays?.takeIf { it.size >= 2 }?.let { overlays ->
                    V2MultiRunOverlay(overlays, analyzed.baseline.sessionId)
                }
                V2Surface {
                    Text("BASELINE-ALIGNED RESULTS  /  MEASURED PAIRS",
                        color = V2Palette.cyan, fontWeight = FontWeight.Bold)
                    Text("Different test scenes or device settings may invalidate " +
                        "simple ranking. Only evidence-qualified deltas are shown.",
                        color = V2Palette.muted, fontSize = 11.sp)
                    analyzed.metricPatterns.values.forEach { item ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                            Column(Modifier.weight(1.8f)) {
                                Text(item.metric.name.replace('_', ' '),
                                    color = V2Palette.text, fontSize = 11.sp)
                                Text(item.direction.toString(),
                                    color = V2Palette.subtle, fontSize = 10.sp)
                            }
                            Text("Median Δ " + formatV2Number(item.medianDelta) +
                                (if (item.medianDelta == null) ""
                                else item.metric.unit.symbol),
                                Modifier.weight(1.2f),
                                color = V2Palette.amber, fontSize = 11.sp)
                            Text(item.comparableCount.toString() + " qualified",
                                color = V2Palette.muted, fontSize = 10.sp)
                        }
                    }
                }
                V2Surface {
                    Text("DUKO MULTI-RUN REPORT / OFFLINE EXPORT",
                        color = V2Palette.cyan, fontWeight = FontWeight.Bold)
                    V2VisualReportExportActions(
                        allowed = !many.busy && !many.writing &&
                            many.pending == null,
                        onPrepare = multi::prepareVisual,
                        onResult = multi::onVisualResult,
                    )
                    many.exportStatus?.let {
                        Text(it, color = V2Palette.muted, fontSize = 11.sp)
                    }
                    Text("Saved PDF/PNG reflect the selected baseline and " +
                        "qualified comparison evidence, not game FPS.",
                        color = V2Palette.subtle, fontSize = 10.sp)
                }
            }
        }
    }
}
}

/**
 * A/B comparison no longer hides older sessions behind a hardcoded seven-chip
 * Row. This wraps naturally on narrow displays and keeps an externally chosen
 * baseline visible as a label even before its older page is expanded.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun V2RunChoiceGroup(
    ids: List<Long>,
    selectedId: Long?,
    visibleCount: Int,
    accent: Color = V2Palette.cyan,
    captions: Map<Long, String> = emptyMap(),
    onSelect: (Long) -> Unit,
) {
    val shown = ids.take(visibleCount)
    if (ids.isEmpty()) {
        Text("No saved runs available", color = V2Palette.muted, fontSize = 11.sp)
    } else {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            maxItemsInEachRow = 6,
        ) {
            shown.forEach { id ->
                val name = captions[id].orEmpty()
                V2RunSelectButton(if (name.isBlank()) "#$id" else "#$id · $name", selected = selectedId == id, accent = accent) {
                    onSelect(id)
                }
            }
        }
        if (selectedId != null && selectedId !in shown) {
            Text("Selected #" + selectedId + " (expand saved runs to locate)",
                color = V2Palette.amber, fontSize = 11.sp)
        }
    }
}

/** Paging controls are backed by the existing ViewModels, not another query
 * or a replacement for the immutable comparison selection.
 */
@Composable
internal fun V2RunPageControl(
    visibleCount: Int,
    loadedCount: Int,
    hasMore: Boolean,
    loading: Boolean,
    onMore: () -> Unit,
) {
    Text(
        "Showing " + minOf(visibleCount, loadedCount) +
            " of " + loadedCount + " loaded runs",
        color = V2Palette.muted, fontSize = 11.sp,
    )
    if (visibleCount < loadedCount || hasMore) {
        HorizonAction(onClick = onMore, enabled = !loading) {
            Text(if (visibleCount < loadedCount) "SHOW MORE RUNS" else "LOAD OLDER RUNS")
        }
    } else if (loading) {
        Text("Loading saved runs…", color = V2Palette.muted, fontSize = 11.sp)
    }
}

@Composable
private fun V2RunSelectButton(label: String, selected: Boolean, accent: Color, onClick: () -> Unit) {
    HorizonChoice(selected, onClick, label = {
        Text(label, color = if (selected) accent else V2Palette.muted, fontSize = 12.sp,
            maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    })
}

@Composable
internal fun V2ToolsScreen(model: DiagnosticsViewModel, immersive: Boolean = false,
    onImmersiveChange: ((Boolean) -> Unit)? = null) {
    val state by model.ui.collectAsStateWithLifecycle()
    var section by rememberSaveable { mutableStateOf("Diagnostics") }
    val exportPicker = rememberLauncherForActivityResult(
        ExportDocument("text/plain")
    ) { uri -> model.onExportResult(uri) }
    BoxWithConstraints(Modifier.fillMaxSize().padding(10.dp)) {
        val wide = maxWidth >= 660.dp
        val nav: @Composable () -> Unit = {
            V2PageTitle("Tools")
            (listOf("Diagnostics", "Frame monitoring", "ClusterTune", "HUD Studio", "PC logs", "Exports", "Measurement guide") +
                if (onImmersiveChange != null) listOf("Display") else emptyList()).forEach { label ->
                HorizonChoice(selected = section == label, onClick = { section = label }, label = { Text(label) })
            }
        }
        Row(Modifier.fillMaxSize(),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            if (wide) Column(Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement=Arrangement.spacedBy(6.dp)) { nav() }
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                if (!wide) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement=Arrangement.spacedBy(6.dp)) { nav() }
        val toolScroll = rememberScrollState()
        LaunchedEffect(section) { toolScroll.scrollTo(0) }
        Column(Modifier.weight(1f).fillMaxWidth().polarReveal(section).verticalScroll(toolScroll),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (section == "Diagnostics") {
        V2Surface {
            val app = androidx.compose.ui.platform.LocalContext.current.applicationContext
            var probe by remember { mutableStateOf(GameplayMemory.enabled(app)) }
            val latestSample by GameplayMemory.samples.collectAsStateWithLifecycle()
            val summary = latestSample.ifEmpty { GameplayMemory.summary(app) }
            MetricInfo(com.locutus5382.heimdall.engine.GuideTopic.MEMORY)
            HorizonChoice(probe, { probe = !probe; GameplayMemory.set(app, probe) },
                { Text(if (probe) "Memory & CPU · On" else "Memory & CPU · Off") })
            Text("Background recording · 100% CPU = one core · 10 s in each mode, then every 30 s",
                color = V2Palette.muted, fontSize = 11.sp)
            if (probe) Text("For a process memory comparison, record at least 45 s with the HUD hidden and 45 s in each HUD mode during the same run. Two samples per mode are required.",
                color=V2Palette.muted,fontSize=11.sp)
            if (summary.isNotEmpty()) Text(summary, color = V2Palette.text, fontSize = 12.sp)
        }
        V2Surface {
            Text("Controller shortcuts", color = V2Palette.cyan, fontWeight = FontWeight.SemiBold)
            Text("L1 / R1   Switch tabs     ·     X   Runs     ·     Y   HUD Studio     ·     B   Back",
                color = V2Palette.text, fontSize = 12.sp)
            Text("Shortcuts apply inside Heimdall and pause during text entry.",
                color = V2Palette.muted, fontSize = 11.sp)
        }
        V2Surface {
            Text("BUILD ID", color = V2Palette.cyan,
                fontWeight = FontWeight.Bold)
            Text(BuildConfig.VERSION_NAME + "  ·  Build " + BuildConfig.VERSION_CODE + "  ·  revision " +
                stringResource(R.string.heimdall_build_revision),
                color = V2Palette.text, fontSize = 11.sp)
            Text("Match this revision with the APK SHA-256 manifest " +
                "before interpreting Odin test results. Local builds " +
                "are labelled local; CI test signing is not stable.",
                color = V2Palette.muted, fontSize = 10.sp)
        }
        V2Surface {
            Text("DEVICE INSPECTION", color = V2Palette.cyan,
                fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Button(onClick = model::inspect, enabled = !state.inspecting) {
                    Text(if (state.inspecting) "INSPECTING…" else "RUN DIAGNOSTICS")
                }
                HorizonAction(
                    onClick = { model.requestExport()?.let(exportPicker::launch) },
                    enabled = state.snapshot != null && !state.inspecting &&
                        !state.writing && state.pendingExportText == null
                ) { Text("EXPORT TXT") }
            }
            state.message?.let { Text(it, color = V2Palette.amber) }
        }
        state.snapshot?.let { snapshot ->
            V2Surface {
                Text("DEVICE CAPABILITY SNAPSHOT", color = V2Palette.cyan)
                snapshot.lines.forEach { (key, value) ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(key, modifier = Modifier.weight(1f),
                            color = V2Palette.muted, fontSize = 11.sp)
                        Text(value, modifier = Modifier.weight(1f),
                            color = V2Palette.text, fontSize = 11.sp)
                    }
                }
            }
        }
        } else if (section == "PC logs") {
            PcLogsPanel()
        } else if (section == "Measurement guide") {
            MeasurementGuide()
        } else if (section == "Exports") {
            ExportFolders()
        } else if (section == "Frame monitoring") {
            FrameSettings()
        } else if (section == "ClusterTune") {
            V2ClusterTuneCard()
            CompanionApps()
        } else if (section == "Display" && onImmersiveChange != null) {
            V2Surface {
                Text("DISPLAY / SCREEN SPACE", color = V2Palette.text, fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Immersive fullscreen", color = V2Palette.text)
                        Text("Hide system bars inside Heimdall. Swipe from the edge to reveal them.",
                            color = V2Palette.muted, fontSize = 11.sp)
                    }
                    androidx.compose.material3.Switch(checked = immersive, onCheckedChange = onImmersiveChange)
                }
                Text("Off by default. Does not change the in-game HUD or recording settings.", color = V2Palette.muted, fontSize = 10.sp)
            }
        } else {
            V2ComposeHudStudio()
        }
        } }
        }
    }
}

private fun signedV2(value: Double): String =
    (if (value > 0) "+" else "") + formatV2Number(value)

@Composable
private fun V2CompareRunCard(label: String, run: SavedSession?, accent: Color) {
    V2Surface {
        Text(label, color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Text(run?.let { "Session #" + it.id } ?: "—", color = V2Palette.text, fontSize = 14.sp)
        Text("Duration " + (run?.let { formatV2Time((it.endedAtMs - it.startedAtMs).coerceAtLeast(0L)) } ?: "—"),
            color = V2Palette.muted, fontSize = 11.sp)
        Text("Cadence " + (run?.sampleIntervalMs?.let { cadenceLabel(it) } ?: "—") +
            "  ·  Samples " + (run?.samples?.toString() ?: "—"),
            color = V2Palette.muted, fontSize = 11.sp)
    }
}

/** Per-metric common nonnegative scale; never compare lengths between different units. */
internal fun comparisonScale(metric: DukoMetricDifference): Double? {
    if (metric.quality == DukoComparisonQuality.NOT_COMPARABLE || metric.delta?.isFinite() != true) return null
    val a = metric.aMean?.takeIf { it.isFinite() && it >= 0.0 } ?: return null
    val b = metric.bMean?.takeIf { it.isFinite() && it >= 0.0 } ?: return null
    return when (metric.metric.unit.symbol) {
        "%", "°C" -> maxOf(100.0, a, b)
        else -> maxOf(a, b).takeIf { it > 0.0 }
    }
}

@Composable
private fun V2SelectedRunSummary(run: SavedSession, tint: Color) {
    Text(java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT)
        .format(java.util.Date(run.startedAtMs)) + " · " +
        formatV2Time(run.endedAtMs - run.startedAtMs) + " · " +
        run.samples + " samples" + (run.sampleIntervalMs?.let { " · " + cadenceLabel(it) } ?: ""),
        color = tint, fontSize = 11.sp)
}

@Composable
private fun V2CustomAbRange(label: String, start: String, end: String,
    changeStart: (String) -> Unit, changeEnd: (String) -> Unit, tint: Color) {
    Text("RUN $label · offsets in seconds from its first recorded tick", color = tint, fontSize = 11.sp)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(start, { changeStart(it.take(18)) }, Modifier.weight(1f),
            label = { Text("Start (s)") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        OutlinedTextField(end, { changeEnd(it.take(18)) }, Modifier.weight(1f),
            label = { Text("End (s)") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
    }
}
