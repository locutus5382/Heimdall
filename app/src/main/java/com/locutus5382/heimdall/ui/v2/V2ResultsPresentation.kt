package com.locutus5382.heimdall.ui.v2

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedButton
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
)
private fun loadFact(title: String, analysis: DukoMetricAnalysis?,
    p95: Boolean, tint: Color,
): ResultFact {
    val value = if (p95) analysis?.p95 else analysis?.median
    return ResultFact(title,
        value?.let { formatV2Number(it) + "%" } ?: "—",
        "Coverage " + formatV2Number(analysis?.coverage?.times(100.0), 0) + "%",
        tint)
}
@Composable
private fun ResultFactCard(fact: ResultFact) {
    Column(Modifier.fillMaxWidth()
        .background(V2Palette.panel, RoundedCornerShape(10.dp))
        .border(1.dp, V2Palette.divider, RoundedCornerShape(10.dp))
        .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(fact.title, fontSize = 10.sp, fontWeight = FontWeight.SemiBold,
            color = V2Palette.muted, maxLines = 1)
        Text(fact.value, fontSize = 20.sp, fontWeight = FontWeight.Medium, fontFamily = FontFamily.Monospace,
            color = fact.color, maxLines = 1)
        Text(fact.detail, fontSize = 10.sp, color = V2Palette.subtle, maxLines = 1)
    }
}
@Composable
internal fun V2ResultsHero(report: DukoFoundationReport,
    session: SavedSession?, fullRun: Boolean,
) {
    val cpu = report.integrity.metrics[DukoMetric.CPU_LOAD]
    val gpu = report.integrity.metrics[DukoMetric.GPU_LOAD]
    val cpuTemp = report.integrity.metrics[DukoMetric.CPU_TEMPERATURE]
    val facts = listOf(
        loadFact("CPU MEDIAN", cpu, false, V2Palette.cyan),
        loadFact("CPU P95", cpu, true, V2Palette.cyan),
        loadFact("GPU MEDIAN", gpu, false, V2Palette.violet),
        loadFact("GPU P95", gpu, true, V2Palette.violet),
        ResultFact("CPU PEAK", cpuTemp?.maximum?.let { formatV2Number(it) + "°C" } ?: "—", "Recorded maximum", V2Palette.amber),
        ResultFact("CADENCE", session?.sampleIntervalMs?.let { formatV2Number(it / 1000.0, 0) + "s" } ?: "—", "Original sampling", V2Palette.text),
    )
    V2Surface {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("RUN RESULTS", color = V2Palette.cyan, fontSize = 12.sp,
                fontWeight = FontWeight.Bold)
            Text(if (fullRun) "FULL RUN" else "SELECTED RANGE",
                color = V2Palette.amber, fontSize = 10.sp)
        }
        Text("Session #" + (session?.id ?: report.sessionId) +
            "  ·  analyzed " + formatV2Time(report.window.durationMs) +
            "  ·  " + (session?.samples?.toString() ?: "—") +
            " full-run source samples" +
            (session?.reason?.let { "  ·  " + it } ?: ""),
            color = V2Palette.text, fontSize = 12.sp)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val perRow = if (maxWidth >= 780.dp) 6 else if (maxWidth >= 470.dp) 3 else 2
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                facts.chunked(perRow).forEach { group ->
                    Row(Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        group.forEach { fact ->
                            Box(Modifier.weight(1f)) { ResultFactCard(fact) }
                        }
                    }
                }
            }
        }
        val gpuTemp = report.integrity.metrics[DukoMetric.GPU_TEMPERATURE]
        val cpuTrend = report.thermal[DukoMetric.CPU_TEMPERATURE]
            ?.warmingSlopeCPerMinute
        val power = report.energy.timeWeightedDischargeWatts
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Text("CPU max " + formatV2Number(cpuTemp?.maximum) + "°C",
                color = V2Palette.text, fontSize = 11.sp)
            Text("GPU max " + formatV2Number(gpuTemp?.maximum) + "°C",
                color = V2Palette.text, fontSize = 11.sp)
            Text("CPU trend " + formatV2Number(cpuTrend) + "°C/min",
                color = V2Palette.text, fontSize = 11.sp)
            Text("Battery discharge " + formatV2Number(power) + " W",
                color = V2Palette.text, fontSize = 11.sp)
        }
        Text("Recorded device measurements, not a standardized benchmark. " +
            "No FPS, game-only power or invented thermal headroom.",
            color = V2Palette.subtle, fontSize = 10.sp)
    }
}
@Composable
internal fun V2ResultsEvidenceSummary(report: DukoFoundationReport) {
    val cpu = report.integrity.metrics[DukoMetric.CPU_LOAD]
    val gpu = report.integrity.metrics[DukoMetric.GPU_LOAD]
    V2Surface {
        Text("EVIDENCE QUALITY  /  OBSERVATIONS",
            color = V2Palette.cyan, fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold)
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
        val findings = report.insights?.findings.orEmpty().take(2)
        if (findings.isEmpty()) {
            Text("No qualified interpretation available for this window. " +
                "Use Explore for the source measurements.",
                color = V2Palette.muted, fontSize = 11.sp)
        } else findings.forEach { insight ->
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
internal fun V2RunStatisticsPanel(report: DukoFoundationReport) {
    var expanded by rememberSaveable(report.sessionId, report.window.startMs, report.window.endMs) {
        mutableStateOf(false)
    }
    V2Surface {
        Text("MEASURED STATISTICS / SELECTED WINDOW", color = V2Palette.cyan,
            fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Text("Mean = arithmetic sample mean; P95 and extrema are measured values. " +
            "Coverage is time with qualified evidence.", color = V2Palette.muted, fontSize = 11.sp)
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
            Column(Modifier.fillMaxWidth().background(V2Palette.background, RoundedCornerShape(8.dp))
                .padding(9.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(metric.name.replace('_', ' '), color = tint,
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
                    Text("Min at " + at(data.minimumAtElapsedMs) + " · Max at " +
                        at(data.maximumAtElapsedMs) + " · Coverage " +
                        formatV2Number(data.coverage * 100, 0) + "%", color = V2Palette.muted, fontSize = 10.sp)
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
        OutlinedButton(onClick = { expanded = !expanded }) {
            Text(if (expanded) "KEY MEASUREMENTS" else "ALL MEASUREMENTS / EXTENDED STATISTICS",
                fontSize = 11.sp)
        }
        Text("Battery discharge energy: " +
            (report.energy.measuredDischargeMWh?.let { formatV2Number(it) + " mWh" } ?: "—") +
            " · Time-mean draw: " +
            (report.energy.timeWeightedDischargeWatts?.let { formatV2Number(it) + " W" } ?: "—"),
            color = V2Palette.amber, fontSize = 11.sp)
        Text("Battery-terminal evidence is not game-only power. Missing values are not zero.",
            color = V2Palette.subtle, fontSize = 10.sp)
    }
}
