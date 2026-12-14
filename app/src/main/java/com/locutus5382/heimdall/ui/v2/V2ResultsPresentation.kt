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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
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
        Text(fact.value, fontSize = 22.sp, fontWeight = FontWeight.SemiBold,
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
            val perRow = if (maxWidth >= 720.dp) 6 else if (maxWidth >= 500.dp) 3 else 2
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
