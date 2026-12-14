package com.locutus5382.heimdall.ui.v2

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.locutus5382.heimdall.engine.duko.DukoMetricDifference
import com.locutus5382.heimdall.recording.SavedSession
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
    val fixedWorkspace = maxWidth >= 560.dp && maxHeight >= 275.dp && !multiMode &&
        state.report != null && !editRuns && !showExports && !cautionsOpen
    val pageScroll = rememberScrollState()
    Column(Modifier.fillMaxSize().then(if (fixedWorkspace) Modifier else Modifier.verticalScroll(pageScroll))
        .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)) {
        if (!fixedWorkspace) V2PageTitle("DUKO / MULTI-SESSION EVIDENCE", "Compare",
            "Descriptive analysis. Different workloads cannot produce a winner.")
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            if (fixedWorkspace) Text("Compare", color = V2Palette.text, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
            FilterChip(selected = !multiMode, onClick = { multiMode = false }, label = { Text("A/B") })
            FilterChip(selected = multiMode, onClick = { multiMode = true }, label = { Text("MULTI RUN") })
            if (!multiMode && state.report != null) {
                OutlinedButton(onClick = { editRuns = !editRuns; showExports = false }) { Text(if (editRuns) "HIDE RUN SELECTION" else "CHANGE RUNS", fontSize = 10.sp) }
                OutlinedButton(onClick = { showExports = !showExports; editRuns = false }) { Text(if (showExports) "BACK TO RESULTS" else "EXPORT", fontSize = 10.sp) }
            }
        }
        if (!multiMode) {
            if (state.report == null || editRuns) V2Surface {
                Text("BASELINE A", color = V2Palette.cyan, fontWeight = FontWeight.Bold)
                V2RunChoiceGroup(abIds, state.a, abVisible, onSelect = model::selectA)
                state.sessions.firstOrNull { it.id == state.a }?.let { V2SelectedRunSummary(it, V2Palette.cyan) }
                Text("CANDIDATE B", color = V2Palette.violet, fontWeight = FontWeight.Bold)
                V2RunChoiceGroup(abIds, state.b, abVisible, accent = V2Palette.violet, onSelect = model::selectB)
                state.sessions.firstOrNull { it.id == state.b }?.let { V2SelectedRunSummary(it, V2Palette.violet) }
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
                    OutlinedButton(onClick = model::cycleA) {
                        Text("A: " + state.presetA.name, color = V2Palette.muted)
                    }
                    OutlinedButton(onClick = model::cycleB) {
                        Text("B: " + state.presetB.name, color = V2Palette.muted)
                    }
                }
                if (state.presetA == AbWindowPreset.CUSTOM) V2CustomAbRange("A", state.startA, state.endA,
                    model::setStartA, model::setEndA, V2Palette.cyan)
                if (state.presetB == AbWindowPreset.CUSTOM) V2CustomAbRange("B", state.startB, state.endB,
                    model::setStartB, model::setEndB, V2Palette.violet)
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
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (fixedWorkspace) {
                        val windows = state.selectedWindows
                        Text("A #" + result.sessionA + " · " + (windows?.first?.durationMs?.let(::formatV2Time) ?: "—"), Modifier.weight(1f), color = V2Palette.orange, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text("B #" + result.sessionB + " · " + (windows?.second?.durationMs?.let(::formatV2Time) ?: "—"), Modifier.weight(1f), color = V2Palette.cobalt, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    } else {
                    Box(Modifier.weight(1f)) { V2CompareRunCard("RUN A", state.sessions.firstOrNull { it.id == result.sessionA }, V2Palette.cyan) }
                    Box(Modifier.weight(1f)) { V2CompareRunCard("RUN B", state.sessions.firstOrNull { it.id == result.sessionB }, V2Palette.violet) }
                    }
                }
                Column(Modifier.fillMaxWidth().background(V2Palette.panel, RoundedCornerShape(8.dp))
                    .border(1.dp, V2Palette.yellow.copy(alpha = .55f), RoundedCornerShape(8.dp))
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
                val matrixPanel: @Composable () -> Unit = {
                    V2Surface {
                    HorizonComparison(result, selectedTrace) { selectedTraceName = it.name }
                    Text("SIDE-BY-SIDE MEASURED DIFFERENCES",
                        color = V2Palette.cyan, fontWeight = FontWeight.Bold,
                        fontSize = 12.sp)
                    Text("Tap a metric to inspect its chart. These changes alone cannot establish game performance.",
                        color = V2Palette.muted, fontSize = 11.sp)
                    Row(Modifier.fillMaxWidth()) {
                        Text("TIME MEAN", Modifier.weight(1.8f),
                            color = V2Palette.subtle, fontSize = 10.sp)
                        Text("A", Modifier.weight(1f),
                            color = V2Palette.cyan, fontSize = 10.sp)
                        Text("B", Modifier.weight(1f),
                            color = V2Palette.violet, fontSize = 10.sp)
                        Text("DELTA", Modifier.weight(.9f),
                            color = V2Palette.subtle, fontSize = 10.sp)
                    }
                    result.metrics.values.forEach { item ->
                        val traceMetric = V2AbTraceMetric.from(item.metric)
                        val selected = traceMetric != null && selectedTrace == traceMetric
                        Row(Modifier.fillMaxWidth()
                            .background(if (selected) V2Palette.selection else Color.Transparent, RoundedCornerShape(6.dp))
                            .v2FocusOutline().selectable(selected = selected, enabled = traceMetric != null, role = Role.Tab,
                                onClick = { selectedTraceName = traceMetric?.name })
                            .padding(horizontal = 4.dp, vertical = 5.dp)) {
                            Column(Modifier.weight(1.8f)) {
                                Text(item.metric.name.replace('_', ' '),
                                    color = if (selected) V2Palette.orange else V2Palette.text, fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold)
                                Text(item.quality.toString() + if (selected) " · CHART" else "",
                                    color = V2Palette.subtle, fontSize = 9.sp)
                            }
                            Text(item.aMean?.let { formatV2Number(it) + item.metric.unit.symbol } ?: "—",
                                Modifier.weight(1f),
                                color = V2Palette.cyan, fontSize = 12.sp)
                            Text(item.bMean?.let { formatV2Number(it) + item.metric.unit.symbol } ?: "—",
                                Modifier.weight(1f),
                                color = V2Palette.violet, fontSize = 12.sp)
                            Column(Modifier.weight(.9f)) {
                                val delta = item.delta
                                Text(comparisonDelta(item),
                                    color = if (delta == null) V2Palette.muted else V2Palette.amber,
                                    fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                if (delta != null && item.metric.unit.symbol != "°C") item.percentChange?.takeIf { it.isFinite() }?.let {
                                    Text(signedV2(it) + "% rel.", color = V2Palette.muted, fontSize = 10.sp)
                                }
                            }
                        }
                        V2MetricPairBars(item)
                    }
                    Text("— = insufficient or noncomparable recorded evidence. " +
                        "Bars share a scale only within each metric. Temperature changes use °C, not relative Celsius percentages.",
                        color = V2Palette.subtle, fontSize = 10.sp)
                }
                }
                val timelinePanel: @Composable () -> Unit = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (state.traceOverlays == null) V2Surface {
                    Text("RUN COMPARISON / RECORDED TRACES", color = V2Palette.cyan,
                        fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    OutlinedButton(enabled = !state.tracesBusy && state.traceOverlays == null && !state.busy,
                        onClick = model::loadTraces) {
                        Text(if (state.tracesBusy) "Reading traces…" else if (state.tracesIssue == null) "Load A/B charts" else "Retry A/B charts")
                    }
                    state.tracesIssue?.let { Text(it, color = V2Palette.amber, fontSize = 11.sp) }
                }
                state.traceOverlays?.let { V2AbRunOverlay(it, selectedTrace, compact = fixedWorkspace) { metric -> selectedTraceName = metric?.name } }
                    }
                }
                if (!showExports) BoxWithConstraints(if (fixedWorkspace) Modifier.weight(1f).fillMaxWidth() else Modifier.fillMaxWidth()) {
                    if (maxWidth >= 560.dp) {
                        Row(if (fixedWorkspace) Modifier.fillMaxSize() else Modifier.heightIn(max = workspaceHeight), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.weight(1.13f).verticalScroll(rememberScrollState())) { matrixPanel() }
                            Box(Modifier.weight(1f).verticalScroll(rememberScrollState())) { timelinePanel() }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            matrixPanel()
                            timelinePanel()
                        }
                    }
                }
                if (showExports) V2Surface {
                    Text("DUKO COMPARISON REPORT / OFFLINE EXPORT",
                        color = V2Palette.cyan, fontWeight = FontWeight.Bold)
                    val allowed = !state.busy && !state.writing &&
                        !state.visualWriting && state.pendingExport == null &&
                        state.pendingVisual == null
                    V2AbTextExportActions(
                        allowed = allowed,
                        onPrepare = model::prepareExport,
                        onResult = model::onExportResult,
                    )
                    V2VisualReportExportActions(
                        allowed = allowed,
                        onPrepare = model::prepareVisual,
                        onResult = model::onVisualResult,
                    )
                    state.exportStatus?.let {
                        Text(it, color = V2Palette.muted, fontSize = 11.sp)
                    }
                    state.visualStatus?.let {
                        Text(it, color = V2Palette.muted, fontSize = 11.sp)
                    }
                    Text("Exports use the analyzed, frozen A/B evidence. " +
                        "No game FPS, inferred winner or throttling cause.",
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
                        OutlinedButton(onClick = { multi.toggle(run.id) }) {
                            Text((if (run.id in many.selected) "✓ " else "+ ") +
                                "#" + run.id, color = V2Palette.cyan)
                        }
                        if (run.id in many.selected) OutlinedButton(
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
                OutlinedButton(onClick = multi::cyclePreset) {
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
                    OutlinedButton(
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
                V2RunSelectButton("#" + id, selected = selectedId == id, accent = accent) {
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
        OutlinedButton(onClick = onMore, enabled = !loading) {
            Text(if (visibleCount < loadedCount) "SHOW MORE RUNS" else "LOAD OLDER RUNS")
        }
    } else if (loading) {
        Text("Loading saved runs…", color = V2Palette.muted, fontSize = 11.sp)
    }
}

@Composable
private fun V2RunSelectButton(label: String, selected: Boolean, accent: Color, onClick: () -> Unit) {
    Box(Modifier.background(if (selected) V2Palette.raised else V2Palette.background,
        RoundedCornerShape(7.dp)).border(1.dp, if (selected) accent else V2Palette.divider, RoundedCornerShape(7.dp))
        .heightIn(min = 44.dp).selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
        .padding(horizontal = 13.dp, vertical = 12.dp)) {
        Text(label, color = if (selected) accent else V2Palette.muted,
            fontSize = 12.sp)
    }
}

@Composable
internal fun V2ToolsScreen(model: DiagnosticsViewModel, immersive: Boolean = false,
    onImmersiveChange: ((Boolean) -> Unit)? = null) {
    val state by model.ui.collectAsStateWithLifecycle()
    var section by rememberSaveable { mutableStateOf("Diagnostics") }
    val exportPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri -> model.onExportResult(uri) }
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        V2PageTitle("LOCAL DEVICE UTILITIES", "Tools",
            "Local controls and read-only device diagnostics")
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            (listOf("Diagnostics", "ClusterTune", "HUD Studio") +
                if (onImmersiveChange != null) listOf("Display") else emptyList()).forEach { label ->
                FilterChip(selected = section == label, onClick = { section = label }, label = { Text(label) })
            }
        }
        val toolScroll = rememberScrollState()
        LaunchedEffect(section) { toolScroll.scrollTo(0) }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(toolScroll),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (section == "Diagnostics") {
        V2Surface {
            Text("Controller shortcuts", color = V2Palette.orange, fontWeight = FontWeight.SemiBold)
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
                OutlinedButton(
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
        } else if (section == "ClusterTune") {
            V2ClusterTuneCard()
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
        Text("Cadence " + (run?.sampleIntervalMs?.let { formatV2Number(it / 1000.0, 0) + "s" } ?: "—") +
            "  ·  Samples " + (run?.samples?.toString() ?: "—"),
            color = V2Palette.muted, fontSize = 11.sp)
    }
}

/** Per-metric common nonnegative scale; never compare lengths between different units. */
@Composable
private fun V2MetricPairBars(metric: DukoMetricDifference) {
    val a = metric.aMean?.takeIf { it.isFinite() && it >= 0.0 }
    val b = metric.bMean?.takeIf { it.isFinite() && it >= 0.0 }
    if (metric.delta == null || a == null || b == null) return
    val scale = when (metric.metric.unit.symbol) {
        "%" -> maxOf(100.0, a, b)
        "°C" -> maxOf(100.0, a, b)
        else -> maxOf(a, b)
    }
    if (scale <= 0.0) return
    Column(Modifier.fillMaxWidth().padding(bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)) {
        listOf(a to V2Palette.cyan, b to V2Palette.violet).forEach { (value, tint) ->
            Box(Modifier.fillMaxWidth().height(4.dp).background(V2Palette.border, RoundedCornerShape(2.dp))) {
                if (value > 0.0) Box(Modifier.fillMaxWidth((value / scale).toFloat().coerceIn(0f, 1f))
                    .height(4.dp).background(tint, RoundedCornerShape(2.dp)))
            }
        }
    }
}

@Composable
private fun V2SelectedRunSummary(run: SavedSession, tint: Color) {
    Text(java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT)
        .format(java.util.Date(run.startedAtMs)) + " · " +
        formatV2Time(run.endedAtMs - run.startedAtMs) + " · " +
        run.samples + " samples" + (run.sampleIntervalMs?.let { " · " + formatV2Number(it / 1000.0, 0) + "s" } ?: ""),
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
