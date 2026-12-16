package com.locutus5382.heimdall.ui.v2

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import com.locutus5382.heimdall.engine.duko.TimedSignalSummary
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.locutus5382.heimdall.engine.duko.DukoMetric
import com.locutus5382.heimdall.engine.duko.DukoMetricAnalysis
import com.locutus5382.heimdall.recording.DukoFoundationReport
import com.locutus5382.heimdall.recording.SavedSession

/** Results-first, evidence-qualified, no fictitious benchmark score/FPS. */
private data class ResultFact(
    val title: String, val value: String, val detail: String, val color: Color,
    val signal: TimedSignalSummary?,
)
private fun loadFact(title: String, analysis: DukoMetricAnalysis?,
    signal: TimedSignalSummary?, tint: Color,
): ResultFact {
    val value = analysis?.median
    return ResultFact(title,
        value?.let { formatV2Number(it) + "%" } ?: "—",
        "Coverage " + formatV2Number(analysis?.coverage?.times(100.0), 0) + "%",
        tint, signal)
}
@Composable
private fun ResultFactCard(fact: ResultFact, report: DukoFoundationReport) {
    val cursor = LocalV2SharedTimeCursor.current
    val signal = fact.signal
    val stamp = signal?.maxAtMs?.takeIf {
        it in report.window.startMs..report.window.endMs && signal.maximum?.isFinite() == true
    }
    val jump = if (stamp != null && cursor != null && report.window.durationMs > 0) {
        Modifier.v2FocusOutline().clickable(onClickLabel = "Inspect recorded maximum") {
            cursor.onChange(windowFractionForTime(report.window, stamp))
        }
    } else Modifier
    val caption = if (stamp != null && signal != null && cursor != null && report.window.durationMs > 0) {
        val at = "+" + formatV2Time(stamp - report.window.startMs)
        if (signal.label == "CPU TEMP") "Inspect at $at ›"
        else "Peak ${formatV2Number(signal.maximum)}${signal.unit} · $at ›"
    } else fact.detail
    Column(Modifier.fillMaxWidth()
        .horizonCard(fact.color, raised = true).then(jump)
        .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(fact.title, fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold,
            color = V2Palette.muted, maxLines = 1)
        Text(fact.value, fontSize = 20.sp, fontWeight = FontWeight.Medium, fontFamily = FontFamily.Monospace,
            color = fact.color, maxLines = 1)
        if (caption.isNotBlank()) Text(caption, fontSize = 10.sp, lineHeight = 13.sp, color = V2Palette.muted, maxLines = 1)
    }
}
@Composable
internal fun V2ResultsHero(report: DukoFoundationReport) {
    val cpu = report.integrity.metrics[DukoMetric.CPU_LOAD]
    val gpu = report.integrity.metrics[DukoMetric.GPU_LOAD]
    val cpuTemp = report.integrity.metrics[DukoMetric.CPU_TEMPERATURE]
    val facts = listOf(
        loadFact("CPU median", cpu, report.timelines["CPU LOAD"], V2Palette.cyan),
        loadFact("GPU median", gpu, report.timelines["GPU LOAD"], V2Palette.amber),
        ResultFact("Peak CPU temp", cpuTemp?.maximum?.let { formatV2Number(it) + "°C" } ?: "—", "GPU peak " + formatV2Number(report.integrity.metrics[DukoMetric.GPU_TEMPERATURE]?.maximum) + "°C", V2Palette.temperature, report.timelines["CPU TEMP"]),
        ResultFact("Mean battery draw", report.energy.timeWeightedDischargeWatts?.let { formatV2Number(it) + " W" } ?: "—", formatV2Time(report.window.durationMs) + " range", V2Palette.yellow, report.timelines["BATTERY DISCHARGE POWER"]),
    )
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val perRow = if (maxWidth >= 520.dp) 4 else 2
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            facts.chunked(perRow).forEach { group ->
                Row(Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    group.forEach { fact ->
                        Box(Modifier.weight(1f)) { ResultFactCard(fact, report) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun V2RunContext(report: DukoFoundationReport, session: SavedSession?, fullRun: Boolean) {
    Column(Modifier.fillMaxWidth()) {
        Text((if (fullRun) "Full run" else "Selected range") + " · " +
            formatV2Time(report.window.durationMs) + " · " + (session?.samples ?: "—") +
            " total samples" + (session?.reason?.let { " · " + it } ?: ""),
            color = V2Palette.muted, fontSize = 11.sp)
        val gpuTemp = report.integrity.metrics[DukoMetric.GPU_TEMPERATURE]
        val cpuTrend = report.thermal[DukoMetric.CPU_TEMPERATURE]
            ?.warmingSlopeCPerMinute
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Text("GPU max " + formatV2Number(gpuTemp?.maximum) + "°C",
                color = V2Palette.amber, fontSize = 11.sp)
            Text("CPU trend " + formatV2Number(cpuTrend) + "°C/min",
                color = V2Palette.text, fontSize = 11.sp)
        }
        report.energy.measuredDischargeWh?.let {
            Text("Measured discharge    ${formatV2Number(it,3)} Wh",color=V2Palette.yellow,fontSize=12.sp)
        }
        Text("Battery draw covers the entire device. Peaks refer to the selected time range.",
            color = V2Palette.subtle, fontSize = 10.sp)
    }
}
@Composable
internal fun V2ResultsEvidenceSummary(report: DukoFoundationReport) {
    val cpu = report.integrity.metrics[DukoMetric.CPU_LOAD]
    val gpu = report.integrity.metrics[DukoMetric.GPU_LOAD]
    V2Surface {
        Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
            Text("Evidence quality", Modifier.weight(1f),color=V2Palette.cyan,
                fontSize=14.sp,fontWeight=FontWeight.SemiBold)
            MetricInfo(com.locutus5382.heimdall.engine.GuideTopic.QUALITY)
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Text("CPU coverage " +
                formatV2Number(cpu?.coverage?.times(100.0), 0) + "%",
                color = V2Palette.text, fontSize = 11.sp)
            Text("GPU coverage " +
                formatV2Number(gpu?.coverage?.times(100.0), 0) + "%",
                color = V2Palette.text, fontSize = 11.sp)
            Text("Events " + (report.events?.events?.size ?: 0),
                color = V2Palette.text, fontSize = 11.sp)
            Text("Integrity " + report.confidence.sessionOutcome,
                color = V2Palette.text, fontSize = 11.sp)
        }
        val findings = report.insights?.findings.orEmpty().take(3)
        if (findings.isEmpty()) {
            Text("No qualified interpretation available for this window. " +
                "Use Explore for the source measurements.",
                color = V2Palette.muted, fontSize = 11.sp)
        } else findings.drop(1).forEach { insight ->
            Text("• " + insight.summary,
                color = V2Palette.muted, fontSize = 11.sp)
        }
        Text("Correlation does not prove that thermal protection or " +
            "ClusterTune caused a clock change.",
            color = V2Palette.subtle, fontSize = 10.sp)
    }
}

/** All values come from the already-computed selected window, no second scan. */
@Composable
internal fun V2RunStatisticsPanel(report: DukoFoundationReport, inspect: (Long) -> Unit) {
    var expanded by rememberSaveable(report.sessionId, report.window.startMs, report.window.endMs) {
        mutableStateOf(false)
    }
    V2Surface {
        Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            MetricInfo(com.locutus5382.heimdall.engine.GuideTopic.STATS)
            Text("Statistics", Modifier.weight(1f), color = V2Palette.text,
                fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            HorizonAction({ expanded = !expanded }) {
                Text(if (expanded) "Key metrics" else "All metrics")
            }
        }
        val primary = listOf(DukoMetric.CPU_LOAD, DukoMetric.GPU_LOAD,
            DukoMetric.CPU_TEMPERATURE, DukoMetric.GPU_TEMPERATURE,
            DukoMetric.BATTERY_DISCHARGE_POWER, DukoMetric.AVAILABLE_RAM)
        val selected = if (expanded) DukoMetric.entries else primary
        val statCard: @Composable (DukoMetric) -> Unit = { metric ->
            val data = if (metric == DukoMetric.BATTERY_DISCHARGE_POWER)
                report.energy.statistics else report.integrity.metrics[metric]
            val tint = when (metric) {
                DukoMetric.CPU_LOAD, DukoMetric.CPU_CLOCK -> V2Palette.cyan
                DukoMetric.GPU_LOAD, DukoMetric.GPU_CLOCK, DukoMetric.AVAILABLE_RAM -> V2Palette.violet
                DukoMetric.CPU_TEMPERATURE, DukoMetric.GPU_TEMPERATURE,
                DukoMetric.BATTERY_TEMPERATURE -> V2Palette.amber
                else -> V2Palette.text
            }
            val unit = metric.unit.symbol
            fun value(v: Double?): String = v?.takeIf { it.isFinite() }
                ?.let { formatV2Number(it) + unit } ?: "—"
            fun at(t: Long?): String = t?.takeIf { it in report.window.startMs..report.window.endMs }
                ?.let { "+" + formatV2Time(it - report.window.startMs) } ?: "—"
            Column(Modifier.fillMaxWidth().horizonCard(raised = true)
                .padding(9.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(metricCaption(metric), color = tint,
                        fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Text(data?.evidence?.name ?: "UNAVAILABLE", color = V2Palette.muted, fontSize = 10.sp)
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    listOf("MIN" to value(data?.minimum), "MEAN" to value(data?.sampleMean),
                        "MEDIAN" to value(data?.median), "P95" to value(data?.p95),
                        "MAX" to value(data?.maximum)).forEach { (label, reading) ->
                        Column {
                            Text(label, color = V2Palette.muted, fontSize = 10.sp)
                            Text(reading, color = V2Palette.text, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
                if (data != null && data.validSamples > 0) {
                    if (data.coverage.isFinite()) MetricFill(data.coverage, tint)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Coverage " + formatV2Number(data.coverage * 100, 0) + "%",
                            color = V2Palette.muted, fontSize = 10.sp)
                        listOf("Min" to data.minimumAtElapsedMs, "Max" to data.maximumAtElapsedMs)
                            .forEach { (name, time) ->
                                if (time != null && time in report.window.startMs..report.window.endMs &&
                                    report.window.durationMs > 0) {
                                    HorizonAction({ inspect(time) }) {
                                        Text("$name ${at(time)} ›", fontSize = 10.sp)
                                    }
                                }
                            }
                    }
                    if (expanded) Text("Time-weighted mean " + value(data.timeWeightedMean) +
                        " · SD " + value(data.sampleStandardDeviation) + " · Valid " + data.validSamples,
                        color = V2Palette.muted, fontSize = 10.sp)
                }
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            if (maxWidth >= 620.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    selected.chunked(2).forEach { pair ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEach { metric -> Box(Modifier.weight(1f)) { statCard(metric) } }
                            if (pair.size == 1) Box(Modifier.weight(1f)) {}
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    selected.forEach { statCard(it) }
                }
            }
        }
        Text("Device discharge  ·  " +
            (report.energy.measuredDischargeMWh?.let { formatV2Number(it) + " mWh" } ?: "—") +
            "  ·  " + (report.energy.timeWeightedDischargeWatts?.let { formatV2Number(it) + " W average" } ?: "—"),
            color = V2Palette.amber, fontSize = 11.sp)
    }
}
