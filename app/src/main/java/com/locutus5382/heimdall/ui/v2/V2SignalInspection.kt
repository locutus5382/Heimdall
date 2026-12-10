package com.locutus5382.heimdall.ui.v2

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.locutus5382.heimdall.engine.duko.CorePressureAnalysis
import com.locutus5382.heimdall.engine.duko.DukoMetric
import com.locutus5382.heimdall.engine.duko.DukoSessionContext
import com.locutus5382.heimdall.engine.duko.MeasurementOrigin
import com.locutus5382.heimdall.recording.DukoFoundationReport

/** Distinct axes are mandatory: MHz, °C, %, W and memory pressure are not
 * comparable on one shared Y-axis. Both panels already use the same time
 * cursor through LocalV2SharedTimeCursor; no new DB access or interpolation.
 */
@Composable
internal fun V2DualSignalInspector(report: DukoFoundationReport) {
    val choices = report.timelines.entries
        .filter { it.value.trace.isNotEmpty() }
        .map { it.key }
    V2Surface {
        Text("LINKED SIGNAL INSPECTOR  /  TWO MEASURED LANES",
            color = V2Palette.cyan, fontWeight = FontWeight.Bold,
            fontSize = 12.sp)
        Text("Choose two readings. Each lane keeps its own unit and Y-scale; " +
            "chart taps and sliders share one inspection time.",
            color = V2Palette.muted, fontSize = 11.sp)
        if (choices.size < 2) {
            Text("Two recorded signals are not available in this window. " +
                "Missing sensor values stay unknown.",
                color = V2Palette.muted, fontSize = 11.sp)
        } else {
            var first by rememberSaveable(report.sessionId, report.window) {
                mutableStateOf("CPU LOAD")
            }
            var second by rememberSaveable(report.sessionId, report.window) {
                mutableStateOf("CPU TEMP")
            }
            val a = first.takeIf { it in choices } ?: choices.first()
            val b = second.takeIf { it in choices && it != a }
                ?: choices.first { it != a }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("PRIMARY SIGNAL", color = V2Palette.muted, fontSize = 10.sp)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    choices.forEach { label ->
                        FilterChip(
                            selected = a == label,
                            onClick = {
                                first = label
                                if (second == label) {
                                    second = choices.first { it != label }
                                }
                            },
                            label = { Text(label, fontSize = 10.sp) }
                        )
                    }
                }
                Text("SECONDARY SIGNAL", color = V2Palette.muted, fontSize = 10.sp)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    choices.filter { it != a }.forEach { label ->
                        FilterChip(
                            selected = b == label,
                            onClick = { second = label },
                            label = { Text(label, fontSize = 10.sp) }
                        )
                    }
                }
            }
        }
    }
    if (choices.size >= 2) {
        // Keep selection state within the same composition as the chooser.
        // This subview uses the two selected labels, independently scaled.
        V2DualTracePair(report)
    }
}

@Composable
private fun V2DualTracePair(report: DukoFoundationReport) {
    val choices = report.timelines.entries
        .filter { it.value.trace.isNotEmpty() }.map { it.key }
    if (choices.size < 2) return
    var first by rememberSaveable(report.sessionId, report.window) {
        mutableStateOf("CPU LOAD")
    }
    var second by rememberSaveable(report.sessionId, report.window) {
        mutableStateOf("CPU TEMP")
    }
    val a = first.takeIf { it in choices } ?: choices.first()
    val b = second.takeIf { it in choices && it != a }
        ?: choices.first { it != a }
    listOf(a to V2Palette.cyan, b to V2Palette.amber).forEachIndexed { index, pair ->
        val signal = report.timelines[pair.first] ?: return@forEachIndexed
        V2RecordedTrace(
            title = (if (index == 0) "PRIMARY" else "SECONDARY") +
                " / " + signal.label + " (" + signal.unit + ")",
            traces = listOf(V2Trace(signal, pair.second)),
            fixedRange = if (signal.unit == "%") 0.0..100.0 else null,
            chartHeight = 142.dp,
        )
    }
}

@Composable
internal fun V2CorePressureSpotlight(report: DukoFoundationReport) {
    val result = CorePressureAnalysis.assess(
        report.coreActivity, report.integrity.metrics[DukoMetric.CPU_LOAD]
    )
    V2Surface {
        Text("BUSIEST-CORE INSPECTOR  /  SYSTEM-WIDE",
            color = V2Palette.cyan, fontWeight = FontWeight.Bold,
            fontSize = 12.sp)
        if (result == null) {
            Text("Per-core evidence is unavailable or has insufficient " +
                "continuous coverage. No bottleneck inference.",
                color = V2Palette.muted, fontSize = 11.sp)
            return@V2Surface
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Column {
                Text("BUSIEST CORE", color = V2Palette.subtle, fontSize = 10.sp)
                Text("C" + result.coreId + "  " +
                    formatV2Number(result.averagePercent, 0) + "% avg",
                    color = V2Palette.cyan, fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold)
            }
            Column {
                Text("AGGREGATE CPU", color = V2Palette.subtle, fontSize = 10.sp)
                Text(formatV2Number(result.aggregateAveragePercent, 0) + "%",
                    color = V2Palette.text, fontSize = 18.sp)
            }
            Column {
                Text("CORE PEAK", color = V2Palette.subtle, fontSize = 10.sp)
                Text(formatV2Number(result.peakPercent, 0) + "%",
                    color = V2Palette.amber, fontSize = 18.sp)
            }
        }
        Text("Led visible cores " +
            formatV2Number(result.leadSharePercent, 0) + "% of qualified " +
            "leading time · core coverage " +
            formatV2Number(result.coveragePercent, 0) + "%" +
            " · peak at +" + (result.peakAtElapsedMs?.let {
                formatV2Time(it - report.window.startMs)
            } ?: "—"),
            color = V2Palette.muted, fontSize = 11.sp)
        Text(
            if (result.concentrated)
                "Observed load concentration: one core averaged far above " +
                    "aggregate utilization. Inspect its clock and PSI history."
            else "No qualified strong single-core concentration in this " +
                "window, or aggregate evidence is insufficient.",
            color = if (result.concentrated) V2Palette.amber
                else V2Palette.muted, fontSize = 11.sp)
        Text("No FPS or game-thread attribution is inferred from CPU-core load.",
            color = V2Palette.subtle, fontSize = 10.sp)
    }
}

/** User-declared run setup is pinned to the run's beginning; the report's
 * clock-limit transitions are device observations. They are never presented
 * as proof that the declared mode/driver caused a clock restriction.
 */
@Composable
internal fun V2PerformanceContextTimeline(
    report: DukoFoundationReport,
    context: DukoSessionContext?,
    onInspectAt: (Long) -> Unit,
) {
    val marked = context?.sanitized()
    val labels = listOfNotNull(
        marked?.game?.takeIf { it.isNotBlank() }?.let { "Game: " + it },
        marked?.emulator?.takeIf { it.isNotBlank() }?.let { "Emulator: " + it },
        marked?.graphicsDriver?.takeIf { it.isNotBlank() }?.let { "Driver: " + it },
        marked?.performanceMode?.takeIf { it.isNotBlank() }?.let { "Mode: " + it },
        marked?.fanProfile?.takeIf { it.isNotBlank() }?.let { "Fan: " + it },
        marked?.clusterTuneProfile?.takeIf { it.isNotBlank() &&
            it != "Unknown" }?.let { "ClusterTune: " + it },
        marked?.clusterTuneEnabled?.let {
            "ClusterTune enabled: " + if (it) "declared yes" else "declared no"
        },
        marked?.tuningTool?.takeIf { it.isNotBlank() }?.let { "Tuner: " + it },
    )
    val caps = report.frequencyCaps?.events.orEmpty()
        .filter { it.elapsedMs in report.window.startMs..report.window.endMs }
        .sortedBy { it.elapsedMs }
    V2Surface {
        Text("PERFORMANCE CONTEXT  /  EVIDENCE TIMELINE",
            color = V2Palette.cyan, fontWeight = FontWeight.Bold,
            fontSize = 12.sp)
        Text("Setup tags apply to the start of this run; measured CPU-policy " +
            "limit changes have their own timestamps. Mid-run fan/profile " +
            "changes are not independently detected.",
            color = V2Palette.muted, fontSize = 11.sp)
        OutlinedButton(onClick = { onInspectAt(report.window.startMs) }) {
            Text("+00:00  /  START • DECLARED SETUP", fontSize = 11.sp)
        }
        Text(if (labels.isEmpty()) "No performance/fan/driver context was recorded."
            else labels.joinToString("   ·   "),
            color = V2Palette.text, fontSize = 11.sp)
        Text("Source: " + (if (marked?.origin == MeasurementOrigin.USER_DECLARED)
            "USER-DECLARED" else "UNKNOWN / NOT AUTO-VERIFIED"),
            color = V2Palette.amber, fontSize = 10.sp)
        if (caps.isEmpty()) {
            Text("No usable CPU-policy limit transition events.",
                color = V2Palette.muted, fontSize = 11.sp)
        } else {
            Text("OBSERVED CPU POLICY LIMIT EVENTS  /  " + caps.size,
                color = V2Palette.cyan, fontSize = 11.sp)
            caps.take(16).forEach { event ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onInspectAt(event.elapsedMs) }) {
                        Text("+" + formatV2Time(event.elapsedMs - report.window.startMs),
                            fontSize = 10.sp)
                    }
                    Column {
                        Text(event.policyId + " · " +
                            if (event.restricted) "Observed restricted ceiling"
                            else "Observed ceiling restored",
                            color = V2Palette.text, fontSize = 11.sp)
                        Text("Active " + event.activeMaxMHz + " MHz / hardware " +
                            event.hardwareMaxMHz + " MHz",
                            color = V2Palette.muted, fontSize = 10.sp)
                    }
                }
            }
            if (caps.size > 16) Text("+" + (caps.size - 16) +
                " events omitted from compact timeline; source preserved.",
                color = V2Palette.muted, fontSize = 10.sp)
        }
        Text("Observed ceiling ≠ identified throttling cause; setup " +
            "annotations ≠ verified live settings.",
            color = V2Palette.subtle, fontSize = 10.sp)
    }
}
