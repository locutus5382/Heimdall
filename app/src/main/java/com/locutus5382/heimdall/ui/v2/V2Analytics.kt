package com.locutus5382.heimdall.ui.v2

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.locutus5382.heimdall.engine.duko.DukoMetric
import com.locutus5382.heimdall.engine.duko.DukoMetricAnalysis
import com.locutus5382.heimdall.recording.DukoFoundationReport
import com.locutus5382.heimdall.ui.SessionScreenViewModel

/** Results-first navigation: one primary chart, categorized deep inspection. */
private enum class V2AnalysisSection(val label: String) {
    RESULTS("Results"), EXPLORE("Explore"), HARDWARE("Hardware"),
    EVENTS("Events"), INSIGHTS("Insights"),
}
private enum class V2ExploreLane(val label: String) {
    LOAD("CPU / GPU"), LINKED("Linked metrics"), THERMALS("Thermals"),
    CLOCKS("Clocks"), MEMORY("PSI / RAM"), CORES("Cores"),
}

@Composable
internal fun V2AnalyticsScreen(
    model: SessionScreenViewModel,
    refreshKey: Long,
    onCompare: (Long) -> Unit,
) {
    val state by model.ui.collectAsStateWithLifecycle()
    var section by rememberSaveable { mutableStateOf(V2AnalysisSection.RESULTS.name) }
    var exploreLane by rememberSaveable { mutableStateOf(V2ExploreLane.LOAD.name) }
    var eventPage by rememberSaveable { mutableStateOf("EVENTS") }
    var showExternalReport by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(refreshKey) { model.refresh(refreshKey) }
    val newest = state.history.firstOrNull()?.id
    LaunchedEffect(newest, state.loadingHistory, state.expandedId) {
        if (newest != null) model.focusNewestIfNone()
    }
    val selectedId = state.expandedId
    val selected = state.history.firstOrNull { it.id == selectedId }
    val report = if (state.analysisWindow == null) state.detail?.duko
        else state.selectedAnalysis?.takeIf { it.window == state.analysisWindow }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                V2PageTitle("DUKO / RECORDED EVIDENCE", "Analysis",
                    "Results first · inspect time, compare measured runs")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                V2AnalysisChip("External", showExternalReport) { showExternalReport = !showExternalReport }
                if (selectedId != null && !showExternalReport) OutlinedButton(onClick = { onCompare(selectedId) }) {
                    Text("COMPARE", color = V2Palette.orange)
                }
            }
        }
        if (report != null && !showExternalReport) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    V2AnalysisSection.entries.forEach { item ->
                        V2AnalysisChip(item.label, section == item.name) {
                            section = item.name
                        }
                    }
                }

        }
        val bodyScroll = rememberScrollState()
        LaunchedEffect(section, selectedId, showExternalReport) { bodyScroll.scrollTo(0) }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(bodyScroll),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (showExternalReport) {
            V2ExternalReportPanel()
        } else {
        if (state.history.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                (listOfNotNull(selected) + state.history).distinctBy { it.id }.take(12).sortedByDescending { it.startedAtMs }.forEach { run ->
                    V2AnalysisChip("RUN #" + run.id + " · " + formatV2Time(run.endedAtMs - run.startedAtMs), run.id == selectedId) {
                        if (selectedId != run.id) model.focusSession(run.id)
                    }
                }
            }
        }
        if (state.loadingHistory || state.reading || state.readingSelection)
            Text("Reading saved evidence…", color = V2Palette.muted)
        if (selected == null && !state.loadingHistory)
            V2Surface { Text("Select a saved recording from RUNS.",
                color = V2Palette.muted) }
        state.notice?.let { Text(it, color = V2Palette.coral) }

        if (report != null && selectedId != null) {
            // Results summary describes the actual selected analysis window.

            var showRange by rememberSaveable(selectedId) {
                mutableStateOf(false)
            }
            Row(Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    if (state.analysisWindow == null) "FULL RECORDED RANGE"
                    else "SELECTED +" +
                        formatV2Time(report.window.startMs -
                            (state.detail?.duko?.window?.startMs ?: 0L)) +
                        " TO +" + formatV2Time(report.window.endMs -
                            (state.detail?.duko?.window?.startMs ?: 0L)),
                    color = V2Palette.muted, fontSize = 11.sp,
                )
                OutlinedButton(onClick = { showRange = !showRange }) {
                    Text(if (showRange) "HIDE RANGE TOOLS" else "RANGE & CSV",
                        fontSize = 11.sp, color = V2Palette.cyan)
                }
            }
            if (showRange) {
                state.detail?.duko?.let { whole ->
                    V2AnalysisRange(selectedId, whole, state, model)
                }
            }

            // One cursor across the Results and Explore panels. Changing
            // source window or run resets inspection, never saved evidence.
            var timeFraction by rememberSaveable(
                selectedId, report.window.startMs, report.window.endMs
            ) { mutableFloatStateOf(0f) }
            var sharedZoom by rememberSaveable(selectedId, report.window.startMs, report.window.endMs) { androidx.compose.runtime.mutableIntStateOf(1) }
            var viewportStart by rememberSaveable(selectedId, report.window.startMs, report.window.endMs) { mutableFloatStateOf(0f) }
            val moveSharedCursor: (Float) -> Unit = { requested ->
                val value = requested.coerceIn(0f, 1f)
                viewportStart = traceStartKeepingCursor(viewportStart, value, sharedZoom)
                timeFraction = value
            }
            CompositionLocalProvider(
                LocalV2SharedTimeCursor provides V2SharedTimeCursor(
                    fraction = timeFraction,
                    onChange = moveSharedCursor,
                    zoom = sharedZoom,
                    onZoom = { factor ->
                        sharedZoom = factor.coerceIn(1, 8)
                        viewportStart = traceStartAroundCursor(timeFraction, sharedZoom)
                    },
                    viewportStart = viewportStart,
                    onPan = { direction ->
                        viewportStart = tracePanStart(viewportStart, sharedZoom, direction)
                        timeFraction = timeFraction.coerceIn(viewportStart, viewportStart + 1f / sharedZoom)
                    },
                )
            ) {
                when (V2AnalysisSection.entries.firstOrNull { it.name == section }
                    ?: V2AnalysisSection.RESULTS) {
                    V2AnalysisSection.RESULTS -> {
                        V2ResultsHero(report, selected, fullRun = state.analysisWindow == null)
                        V2TimeExplorerToolbar(report, timeFraction, moveSharedCursor)
                        val loadChart: @Composable () -> Unit = {
                            V2RecordedTrace(
                            title = "PERFORMANCE OVER TIME  /  CPU & GPU LOAD",
                            traces = listOfNotNull(
                                report.timelines["CPU LOAD"]?.let {
                                    V2Trace(it, V2Palette.cyan)
                                },
                                report.timelines["GPU LOAD"]?.let {
                                    V2Trace(it, V2Palette.violet)
                                }
                            ),
                            fixedRange = 0.0..100.0,
                            chartHeight = 145.dp,
                                defaultShowMeans = true,
                                defaultShowExtrema = true,
                            eventTimesMs = report.events?.events.orEmpty()
                                .filter { event ->
                                    event.startMs in
                                        report.window.startMs..report.window.endMs &&
                                    event.type.name !in setOf(
                                        "RECORDING_BEGIN", "RECORDING_COMPLETE",
                                        "ANALYSIS_WINDOW_BEGIN", "ANALYSIS_WINDOW_END")
                                }
                                .map { it.startMs }.distinct().take(12),
                        )
                        }
                        val thermalChart: @Composable () -> Unit = {
                            V2RecordedTrace(
                                title = "THERMAL TRENDS / CPU & GPU",
                                traces = listOfNotNull(
                                    report.timelines["CPU TEMP"]?.let { V2Trace(it, V2Palette.amber) },
                                    report.timelines["GPU TEMP"]?.let { V2Trace(it, V2Palette.violet) }
                                ),
                                chartHeight = 145.dp,
                                defaultShowMeans = true,
                                defaultShowExtrema = true,
                            )
                        }
                        BoxWithConstraints(Modifier.fillMaxWidth()) {
                            if (maxWidth >= 560.dp) {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Box(Modifier.weight(1f)) { loadChart() }
                                    Box(Modifier.weight(1f)) { thermalChart() }
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    loadChart()
                                    thermalChart()
                                }
                            }
                        }
                        V2RunStatisticsPanel(report)
                        V2ResultsEvidenceSummary(report)
                    }
                    V2AnalysisSection.EXPLORE -> {
                        V2TimeExplorerToolbar(report, timeFraction, moveSharedCursor)
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            V2ExploreLane.entries.forEach { lane ->
                                V2AnalysisChip(lane.label, exploreLane == lane.name) {
                                    exploreLane = lane.name
                                }
                            }
                        }
                        when (V2ExploreLane.entries.firstOrNull {
                            it.name == exploreLane
                        } ?: V2ExploreLane.LOAD) {
                            V2ExploreLane.LOAD -> V2RecordedTrace(
                                title = "CPU / GPU UTILIZATION  /  RECORDED TIME",
                                traces = listOfNotNull(
                                    report.timelines["CPU LOAD"]?.let {
                                        V2Trace(it, V2Palette.cyan)
                                    },
                                    report.timelines["GPU LOAD"]?.let {
                                        V2Trace(it, V2Palette.violet)
                                    }
                                ),
                                fixedRange = 0.0..100.0, chartHeight = 225.dp,
                            )
                            V2ExploreLane.LINKED -> V2LinkedMetrics(report)
                            V2ExploreLane.THERMALS -> {
                                V2Thermals(report)
                                V2ThermalExtras(report)
                            }
                            V2ExploreLane.CLOCKS -> V2ClocksDashboard(report)
                            V2ExploreLane.MEMORY -> V2PressureDashboard(report)
                            V2ExploreLane.CORES -> {
                                V2CpuBottleneckInspector(report)
                                V2CoreDashboard(report)
                            }
                        }
                    }
                    V2AnalysisSection.HARDWARE -> {
                        V2TimeExplorerToolbar(report, timeFraction, moveSharedCursor)
                        V2CpuBottleneckInspector(report)
                        V2CoreDashboard(report)
                        V2ClocksDashboard(report)
                    }
                    V2AnalysisSection.EVENTS -> {
                        V2SessionContextTimeline(report, state.detail?.context)
                        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            V2AnalysisChip("Event timeline", eventPage == "EVENTS") {
                                eventPage = "EVENTS"
                            }
                            V2AnalysisChip("One-minute windows", eventPage == "MINUTES") {
                                eventPage = "MINUTES"
                            }
                        }
                        if (eventPage == "MINUTES") {
                            V2MinuteExplorer(report) {
                                model.selectAnalysisWindow(selectedId, it)
                            }
                        } else {
                            V2EventExplorer(
                                report, requireNotNull(state.detail?.duko?.window),
                                onInspectAt = { timestamp ->
                                    // The event and the chart refer to the
                                    // same analyzed monotonic time window.
                                    moveSharedCursor(windowFractionForTime(
                                        report.window, timestamp))
                                    section = V2AnalysisSection.RESULTS.name
                                }
                            ) { model.selectAnalysisWindow(selectedId, it) }
                        }
                    }
                    V2AnalysisSection.INSIGHTS -> {
                        V2SessionContextTimeline(report, state.detail?.context)
                        V2InsightsExplorer(report) {
                            model.selectAnalysisWindow(selectedId, it)
                        }
                        V2ThermalExtras(report)
                    }
                }
            }
        } else if (!state.reading && selected != null) {
            V2Surface { Text("No qualified monotonic DUKO analysis for this run.",
                color = V2Palette.muted) }
        }
        }
        }
    }
}

@Composable
private fun V2AnalysisChip(text: String, isSelected: Boolean, onClick: () -> Unit) {
    Box(Modifier.heightIn(min = 44.dp)
        .background(if (isSelected) V2Palette.selection else V2Palette.panel,
            RoundedCornerShape(9.dp))
        .border(1.dp, if (isSelected) V2Palette.cyan else V2Palette.divider, RoundedCornerShape(9.dp))
        .v2FocusOutline().selectable(selected = isSelected, role = Role.Tab, onClick = onClick)
        .padding(horizontal = 10.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center) {
        Text(text, color = if (isSelected) V2Palette.text else V2Palette.muted,
            fontSize = 12.sp)
    }
}

@Composable
private fun V2Overview(report: DukoFoundationReport) {
    val signals = report.integrity.metrics
    V2RecordedTrace(
        title = "CPU / GPU LOAD   •   RECORDED TIMELINE",
        traces = listOfNotNull(
            report.timelines["CPU LOAD"]?.let { V2Trace(it, V2Palette.cyan) },
            report.timelines["GPU LOAD"]?.let { V2Trace(it, V2Palette.violet) },
        ),
        fixedRange = 0.0..100.0,
    )
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val available = listOf(
            DukoMetric.CPU_LOAD, DukoMetric.GPU_LOAD,
            DukoMetric.CPU_TEMPERATURE, DukoMetric.GPU_TEMPERATURE
        )
        if (maxWidth >= 490.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                available.chunked(2).forEach { pair ->
                    Row(Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair.forEach { metric ->
                            Box(Modifier.weight(1f)) {
                                V2MetricEvidence(
                                    metric.name.replace('_', ' '),
                                    signals[metric], metric.unit.symbol
                                )
                            }
                        }
                    }
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                available.forEach { metric ->
                    V2MetricEvidence(
                        metric.name.replace('_', ' '),
                        signals[metric], metric.unit.symbol)
                }
            }
        }
    }
    V2Surface {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("60-SECOND WINDOWS", color = V2Palette.cyan,
                    fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                val minute = report.minuteAnalysis
                Text(
                    if (minute == null) "Unavailable in this session"
                    else minute.reportedBlocks.toString() + " observed windows" +
                        if (minute.truncated) " · limited display" else "",
                    color = V2Palette.text, fontSize = 12.sp
                )
            }
            Text("OPEN MINUTES →", color = V2Palette.muted, fontSize = 10.sp)
        }
        Text("Evidence: " + report.confidence.sessionOutcome +
            "   •   Battery calibration: " + report.confidence.batteryCalibration,
            color = V2Palette.muted, fontSize = 11.sp)
        Text("System measurements, not rendered FPS or game-only power.",
            color = V2Palette.subtle, fontSize = 10.sp)
    }
}

@Composable
private fun V2MetricEvidence(label: String, result: DukoMetricAnalysis?, unit: String) {
    V2Surface {
        Text(label + "  /  " + (result?.evidence?.name ?: "UNAVAILABLE"),
            color = V2Palette.cyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Text("Median " + formatV2Number(result?.median) + unit +
            "    P95 " + formatV2Number(result?.p95) + unit +
            "    Min " + formatV2Number(result?.minimum) + unit +
            "    Max " + formatV2Number(result?.maximum) + unit,
            color = V2Palette.text, fontSize = 13.sp)
        Text("Coverage " + formatV2Number(result?.coverage?.times(100), 0) +
            "%    Min at " + (result?.minimumAtElapsedMs?.let {
                formatV2Time(it - result.window.startMs)
            } ?: "—") + "    Max at " + (result?.maximumAtElapsedMs?.let {
                formatV2Time(it - result.window.startMs)
            } ?: "—"), color = V2Palette.muted, fontSize = 11.sp)
    }
}

/** Plot actual engine-calculated 60-second medians. Do not bridge nulls. */
@Composable
private fun V2MinuteTrend(cpu: List<Double?>, gpu: List<Double?>) {
    Canvas(Modifier.fillMaxWidth().height(140.dp)
        .background(V2Palette.background, RoundedCornerShape(8.dp))
        .padding(12.dp)) {
        for (i in 0..4) {
            val y = size.height * i / 4f
            drawLine(V2Palette.border, Offset(0f, y),
                Offset(size.width, y), strokeWidth = 1.dp.toPx())
        }
        fun drawSeries(series: List<Double?>, color: Color) {
            if (series.isEmpty()) return
            series.forEachIndexed { i, v ->
                val current = v?.takeIf { it.isFinite() && it in 0.0..100.0 }
                    ?: return@forEachIndexed
                val x = if (series.size == 1) size.width / 2f
                    else size.width * i / (series.size - 1f)
                val y = size.height * (1f - current.toFloat() / 100f)
                drawCircle(color, 2.8.dp.toPx(), Offset(x, y))
                if (i != 0) {
                    val previous = series[i - 1]?.takeIf {
                        it.isFinite() && it in 0.0..100.0
                    } ?: return@forEachIndexed
                    val px = size.width * (i - 1) / (series.size - 1f)
                    val py = size.height * (1f - previous.toFloat() / 100f)
                    drawLine(color, Offset(px, py), Offset(x, y),
                        strokeWidth = 2.dp.toPx())
                }
            }
        }
        drawSeries(cpu, V2Palette.cyan)
        drawSeries(gpu, V2Palette.violet)
    }
}

@Composable
private fun V2Minutes(report: DukoFoundationReport) {
    val blocks = report.minuteAnalysis?.blocks.orEmpty()
    if (blocks.isEmpty()) V2Surface {
        Text("Minute-by-minute evidence unavailable", color = V2Palette.muted)
    }
    blocks.take(60).forEach { block ->
        V2Surface {
            Text("MINUTE " + block.ordinal + " · " + block.recordedRows +
                " source rows" + if (block.partial) " · partial" else "",
                color = V2Palette.cyan, fontSize = 12.sp)
            Text("CPU median " +
                formatV2Number(block.metrics[DukoMetric.CPU_LOAD]?.median) +
                "%     GPU median " +
                formatV2Number(block.metrics[DukoMetric.GPU_LOAD]?.median) + "%",
                color = V2Palette.text)
        }
    }
    if (blocks.size > 60) Text("Showing first 60 minute windows.",
        color = V2Palette.muted)
}

@Composable
private fun V2Cores(report: DukoFoundationReport) {
    V2Surface {
        Text("INDIVIDUAL CPU CORES", color = V2Palette.cyan,
            fontWeight = FontWeight.Bold)
        if (report.perCoreTimelines.isEmpty())
            Text("Per-core telemetry unavailable", color = V2Palette.muted)
        else {
            Text(report.perCoreTimelines.size.toString() +
                " actual per-core signal streams", color = V2Palette.text)
            report.perCoreTimelines.keys.sorted().forEach { core ->
                Text("Core " + core + " · measured signal available",
                    color = V2Palette.muted, fontSize = 12.sp)
            }
        }
        Text("System-wide core utilization is not a game-thread trace.",
            color = V2Palette.muted, fontSize = 11.sp)
    }
    report.perCoreTimelines.toSortedMap().entries.take(8).forEach { (core, trace) ->
        V2RecordedTrace(
            title = "CORE " + core + "  /  RECORDED UTILIZATION",
            traces = listOf(V2Trace(trace, V2Palette.cyan)),
            fixedRange = 0.0..100.0,
        )
    }
    if (report.perCoreTimelines.size > 8) V2Surface {
        Text("More core traces recorded; showing first eight.",
            color = V2Palette.muted)
    }
}

@Composable
private fun V2Policies(report: DukoFoundationReport) {
    if (report.cpuPolicyResidency.isEmpty()) V2Surface {
        Text("CPU policy readings unavailable", color = V2Palette.muted)
    }
    report.cpuPolicyResidency.forEach { policy ->
        V2Surface {
            Text(policy.policyId + "  ·  " + policy.observedSamples +
                " clock samples", color = V2Palette.cyan)
            Text("Related cores: " +
                policy.relatedCores.joinToString().ifBlank { "unknown" },
                color = V2Palette.muted)
        }
    }
    V2Surface { Text("A measured frequency ceiling never identifies " +
        "whether ClusterTune or thermal protection caused it.",
        color = V2Palette.muted, fontSize = 11.sp) }
}

@Composable
private fun V2Thermals(report: DukoFoundationReport) {
    V2RecordedTrace(
        title = "THERMAL SENSORS  /  RECORDED TIMELINE",
        traces = listOfNotNull(
            report.timelines["BATTERY TEMP"]?.let { V2Trace(it, V2Palette.amber) },
            report.timelines["CPU TEMP"]?.let { V2Trace(it, V2Palette.cyan) },
            report.timelines["GPU TEMP"]?.let { V2Trace(it, V2Palette.coral) },
        ),
    )
    listOf(DukoMetric.BATTERY_TEMPERATURE, DukoMetric.CPU_TEMPERATURE,
        DukoMetric.GPU_TEMPERATURE).forEach { metric ->
        V2MetricEvidence(metric.name.replace('_', ' '),
            report.integrity.metrics[metric], "°C")
    }
}

@Composable
private fun V2Events(report: DukoFoundationReport) {
    val entries = report.events?.events.orEmpty()
    if (entries.isEmpty()) V2Surface {
        Text("No qualifying events in the selected recording.",
            color = V2Palette.muted)
    }
    entries.take(60).forEach { event ->
        V2Surface {
            Text(formatV2Time(event.startMs - report.window.startMs) +
                "  /  " + event.type.name.replace('_', ' '),
                color = V2Palette.cyan, fontSize = 12.sp)
            Text(event.detail, color = V2Palette.text, fontSize = 12.sp)
            if (event.heuristic) Text("Diagnostic heuristic",
                color = V2Palette.muted, fontSize = 10.sp)
        }
    }
}

@Composable
private fun V2Insights(report: DukoFoundationReport) {
    val findings = report.insights?.findings.orEmpty()
    if (findings.isEmpty()) V2Surface {
        Text("No supported conclusions in this session.", color = V2Palette.muted)
    }
    findings.forEach { item ->
        V2Surface {
            Text(item.kind.name + "   /   " + item.evidence.name,
                color = V2Palette.cyan, fontSize = 11.sp)
            Text(item.summary, color = V2Palette.text, fontSize = 13.sp)
            Text(item.limitation, color = V2Palette.muted, fontSize = 11.sp)
        }
    }
}
