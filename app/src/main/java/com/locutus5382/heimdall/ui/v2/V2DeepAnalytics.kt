package com.locutus5382.heimdall.ui.v2

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.locutus5382.heimdall.engine.duko.ClockResidencyResult
import com.locutus5382.heimdall.engine.duko.DukoMetric
import com.locutus5382.heimdall.recording.DukoFoundationReport
import java.util.Locale

@Composable
private fun V2PercentBar(value: Double?, color: Color) {
    Box(Modifier.fillMaxWidth().height(6.dp)
        .background(V2Palette.border, RoundedCornerShape(5.dp))) {
        if (value != null && value.isFinite()) {
            Box(Modifier.fillMaxWidth((value / 100.0).toFloat().coerceIn(0f, 1f))
                .height(6.dp).background(color, RoundedCornerShape(5.dp)))
        }
    }
}

@Composable
internal fun V2CoreDashboard(report: DukoFoundationReport) {
    val activity = report.coreActivity
    val cores = activity?.cores.orEmpty().sortedBy { it.coreId }
    if (cores.isEmpty()) {
        V2Surface {
            Text("Individual core utilization is unavailable on this device.",
                color = V2Palette.muted)
        }
        return
    }
    val leadingMs = cores.sumOf { it.ledObservedMs }
    var selectedCore by remember(report.sessionId, report.window) {
        mutableIntStateOf(activity?.busiestCore ?: cores.first().coreId)
    }
    V2Surface {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Mean core load", color = V2Palette.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text("Coverage " + formatV2Number(activity?.coverageFraction?.times(100), 0) + "%",
                color = V2Palette.muted, fontSize = 11.sp)
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val count = if (maxWidth >= 520.dp) 4 else 2
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                cores.chunked(count).forEach { group ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        group.forEach { core ->
                            val active = core.coreId == selectedCore
                            val tint = if (active) V2Palette.orange else V2Palette.cobalt
                            Column(Modifier.weight(1f).horizonCard(tint, active).v2FocusOutline()
                                .selectable(selected = active, role = Role.Tab, onClick = { selectedCore = core.coreId })
                                .padding(9.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("C${core.coreId}" + if (active) " •" else "", color = tint,
                                        fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    Text(core.averageLoadPercent?.let { formatV2Number(it) + "%" } ?: "—",
                                        color = V2Palette.text, fontSize = 12.sp)
                                }
                                core.averageLoadPercent?.let { MetricFill(it / 100.0, tint) }
                            }
                        }
                        repeat(count - group.size) { Box(Modifier.weight(1f)) {} }
                    }
                }
            }
        }
        cores.firstOrNull { it.coreId == selectedCore }?.let { core ->
            val peak = core.maximumLoadPercent?.let { formatV2Number(it) + "%" } ?: "—"
            val at = core.maximumAtMs?.takeIf { it in report.window.startMs..report.window.endMs }
                ?.let { " at +" + formatV2Time(it - report.window.startMs) }.orEmpty()
            val share = if (leadingMs <= 0L) "—" else formatV2Number(100.0 * core.ledObservedMs / leadingMs, 0) + "%"
            Text("Core $selectedCore · Peak $peak$at · Busiest for $share of observed lead time",
                color = V2Palette.muted, fontSize = 11.sp)
        }
    }
    val selected = report.perCoreTimelines[selectedCore]
    V2RecordedTrace(title = "Core $selectedCore", traces = listOfNotNull(selected?.let { V2Trace(it, V2Palette.cyan) }),
        fixedRange = 0.0..100.0, chartHeight = 114.dp)
    val clusters = activity?.clusters.orEmpty()
    if (clusters.isNotEmpty()) V2Surface {
        Text("CPU clusters", color = V2Palette.text, fontWeight = FontWeight.SemiBold)
        clusters.forEach { cluster ->
            Text(cluster.policyId + " · Cores " + cluster.cores.joinToString() +
                " · Mean " + formatV2Number(cluster.averageLoadPercent) + "%", color = V2Palette.muted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun V2ResidencySummary(name: String, signal: ClockResidencyResult) {
    V2Surface {
        Text(name + "  /  " + signal.evidence.name,
            color = V2Palette.cyan, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
        Text("Covered " + formatV2Time(signal.coveredMs) +
            "  ·  Unknown " + formatV2Time(signal.unknownMs) +
            "  ·  Transitions " + signal.transitions,
            color = V2Palette.text, fontSize = 11.sp)
        val top = signal.bandDurationMs.withIndex()
            .filter { it.value > 0L }
            .sortedByDescending { it.value }.take(3)
        if (top.isEmpty()) Text("Insufficient clock residency evidence.",
            color = V2Palette.muted, fontSize = 11.sp)
        top.forEach { indexed ->
            val end = signal.bandUpperMHz.getOrNull(indexed.index)
            val band = when {
                end != null -> "≤ " + end + " MHz"
                signal.bandUpperMHz.lastOrNull() != null ->
                    "> " + signal.bandUpperMHz.last() + " MHz"
                else -> "Frequency band unknown"
            }
            if (signal.coveredMs > 0L) MetricFill(indexed.value.toDouble() / signal.coveredMs, V2Palette.cobalt)
            Text(band + "  /  " + formatV2Time(indexed.value),
                color = V2Palette.muted, fontSize = 11.sp)
        }
    }
}

@Composable
internal fun V2ClocksDashboard(report: DukoFoundationReport) {
    PairedCharts(
        first = { V2RecordedTrace("CPU", listOfNotNull(report.timelines["CPU CLOCK"]?.let {
            V2Trace(it, V2Palette.orange)
        }), chartHeight = 134.dp) },
        second = { V2RecordedTrace("GPU", listOfNotNull(report.timelines["GPU CLOCK"]?.let {
            V2Trace(it, V2Palette.cobalt)
        }), chartHeight = 134.dp) }
    )
    V2PolicyClockDashboard(report)
    if (report.cpuPolicyResidency.isEmpty()) V2Surface {
        Text("CPU policy residency unavailable.", color = V2Palette.muted)
    }
    report.cpuPolicyResidency.forEach { policy ->
        V2ResidencySummary(policy.policyId + "  /  CPU " +
            policy.relatedCores.joinToString().ifEmpty { "topology unknown" },
            policy.residency)
    }
    report.gpuClockResidency?.let {
        V2ResidencySummary("GPU FREQUENCY RESIDENCY", it)
    }
    report.frequencyCaps?.let { caps ->
        V2Surface {
            Text("OBSERVED FREQUENCY CEILINGS", color = V2Palette.amber,
                fontWeight = FontWeight.Bold, fontSize = 12.sp)
            if (caps.policies.isEmpty()) Text("No qualified policy ceiling readings.",
                color = V2Palette.muted)
            caps.policies.forEach { policy ->
                Text(policy.policyId + "  •  restricted " +
                    formatV2Time(policy.restrictedMs) + " / observed " +
                    formatV2Time(policy.observedMs) + "  •  transitions " +
                    policy.transitions +
                    if (policy.presetLike) "  ·  preset-like pattern" else "",
                    color = V2Palette.text, fontSize = 11.sp)
            }
            Text("An observed cap does NOT prove ClusterTune, thermal throttling " +
                "or the cause of that restriction.",
                color = V2Palette.subtle, fontSize = 11.sp)
        }
    }
}

@Composable
internal fun V2PressureDashboard(report: DukoFoundationReport) {
    V2RecordedTrace("CPU PRESSURE  /  avg10 (%)",
        listOfNotNull(report.timelines["CPU PSI SOME AVG10"]?.let {
            V2Trace(it, V2Palette.cyan)
        }), fixedRange = 0.0..100.0)
    V2RecordedTrace("MEMORY PRESSURE  /  avg10 (%)",
        listOfNotNull(
            report.timelines["MEMORY PSI SOME AVG10"]?.let {
                V2Trace(it, V2Palette.violet)
            },
            report.timelines["MEMORY PSI FULL AVG10"]?.let {
                V2Trace(it, V2Palette.coral)
            }
        ), fixedRange = 0.0..100.0)
    val mem = report.integrity.metrics[DukoMetric.AVAILABLE_RAM]
    V2Surface {
        Text("AVAILABLE RAM  /  " + (mem?.evidence?.name ?: "UNAVAILABLE"),
            color = V2Palette.cyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Text("Median " + formatV2Number(mem?.median, 0) +
            " MiB  •  P95 " + formatV2Number(mem?.p95, 0) +
            " MiB  •  Minimum " + formatV2Number(mem?.minimum, 0) + " MiB",
            color = V2Palette.text, fontSize = 12.sp)
        Text("Coverage " + formatV2Number(mem?.coverage?.times(100), 0) +
            "%  ·  PSI signals are system-wide; not emulator frame-time metrics.",
            color = V2Palette.muted, fontSize = 11.sp)
    }
}

@Composable
internal fun V2ThermalExtras(report: DukoFoundationReport) {
    val pressure = report.thermalPressure
    V2Surface {
        Text("THERMAL PRESSURE  /  ANDROID", color = V2Palette.cyan,
            fontWeight = FontWeight.Bold, fontSize = 12.sp)
        val peakStatus = pressure?.peakStatus
        val label = listOf("NONE", "LIGHT", "MODERATE", "SEVERE", "CRITICAL",
            "EMERGENCY", "SHUTDOWN").getOrNull(peakStatus ?: -1) ?: "UNAVAILABLE"
        Text("Peak reported status  ·  " + label,
            color = if ((peakStatus ?: -1) >= 3) V2Palette.coral else V2Palette.text,
            fontSize = 15.sp, fontWeight = FontWeight.Bold)
        val peakHeadroom = pressure?.peakHeadroom
        if (peakHeadroom != null) {
            Text("Peak normalized pressure " + formatV2Number(peakHeadroom, 2) +
                "  ·  Severe reference 1.00", color = V2Palette.text, fontSize = 12.sp)
            Text("Distance to severe reference " +
                formatV2Number(pressure?.severeThresholdMargin, 2) +
                "  ·  " + (pressure?.headroomObservations ?: 0L) + " fresh observations",
                color = V2Palette.muted, fontSize = 11.sp)
        } else {
            Text("Numeric headroom unavailable. Android thermal status is a qualitative fallback, not an estimated percentage.",
                color = V2Palette.muted, fontSize = 11.sp)
        }
        Text("Status samples " + (pressure?.validStatusSamples ?: 0L) +
            "  ·  Moderate+ " + (pressure?.moderateOrHigherSamples ?: 0L) +
            "  ·  Severe+ " + (pressure?.severeOrHigherSamples ?: 0L),
            color = V2Palette.text, fontSize = 11.sp)
        Text("Severe+ with observed CPU policy restriction: " +
            (pressure?.severeOrHigherWithCapSamples ?: 0L) + " samples",
            color = V2Palette.amber, fontSize = 11.sp)
        Text("Counts are observations, not time throttled. Headroom is not degrees or free capacity. A simultaneous policy cap does not establish its cause or game FPS loss.",
            color = V2Palette.subtle, fontSize = 11.sp)
    }
    report.thermal.forEach { (metric, item) ->
        V2Surface {
            Text(metric.name.replace('_', ' ') + "  /  TEMPERATURE TREND",
                color = V2Palette.cyan, fontSize = 12.sp)
            Text("Slope " + formatV2Number(item.warmingSlopeCPerMinute) +
                " °C/min  ·  Change " + formatV2Number(item.temperatureChangeC) + " °C",
                color = V2Palette.text, fontSize = 12.sp)
            Text("Evidence " + item.evidence.name +
                "  ·  Qualified continuous time " +
                formatV2Time(item.continuousSegmentMs),
                color = V2Palette.muted, fontSize = 11.sp)
        }
    }
    V2Surface {
        Text("BATTERY ELECTRICAL EVIDENCE  /  " + report.energy.evidence.name,
            color = V2Palette.amber, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        Text("Discharged " + formatV2Number(report.energy.measuredDischargeMWh) +
            " mWh  ·  Time-mean " +
            formatV2Number(report.energy.timeWeightedDischargeWatts) + " W",
            color = V2Palette.text, fontSize = 13.sp)
        Text("Battery-terminal electrical estimate over valid observed intervals; " +
            "not the power attributable to the game.",
            color = V2Palette.muted, fontSize = 11.sp)
        report.energy.warnings.take(3).forEach {
            Text(it.replace('_', ' '), color = V2Palette.subtle, fontSize = 10.sp)
        }
    }
}

/** All three traces come from persisted samples of the same selected window. */
@Composable
private fun V2PolicyClockDashboard(report: DukoFoundationReport) {
    val policies = report.policyClockTraces
    if (policies.isEmpty()) {
        V2Surface { Text("No recorded CPU policy clocks or ceilings.", color = V2Palette.muted) }
        return
    }
    var selected by rememberSaveable(report.sessionId, report.window.startMs, report.window.endMs) {
        mutableStateOf(policies.first().policyId)
    }
    val policy = policies.firstOrNull { it.policyId == selected } ?: policies.first()
    val cores = report.cpuPolicyResidency.firstOrNull { it.policyId == policy.policyId }?.relatedCores.orEmpty()
    V2Surface {
        Text("CPU POLICY / FREQUENCY AND CEILINGS", color = V2Palette.cyan,
            fontWeight = FontWeight.Bold, fontSize = 12.sp)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            policies.forEach { p ->
                HorizonChoice(selected = p.policyId == policy.policyId, onClick = { selected = p.policyId },
                    label = { Text(p.policyId) })
            }
        }
        Text(policy.policyId + " · cores " + cores.joinToString().ifEmpty { "unknown" },
            color = V2Palette.text, fontSize = 12.sp)
        val rows = listOf(Triple("CURRENT", policy.current, V2Palette.cyan),
            Triple("PERMITTED MAX", policy.ceiling, V2Palette.violet),
            Triple("HARDWARE MAX", policy.hardware, V2Palette.amber))
        val scale = rows.mapNotNull { it.second.maximum }.maxOrNull()?.takeIf { it > 0 }
        rows.forEach { (label, signal, tint) ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(label, color = tint, fontSize = 11.sp)
                Text(signal.arithmeticMean?.let { formatV2Number(it, 0) + " MHz mean" } ?: "—",
                    color = V2Palette.text, fontSize = 11.sp)
            }
            if (scale != null && signal.arithmeticMean != null)
                V2PercentBar(signal.arithmeticMean?.let { it * 100.0 / scale }, tint)
            Text(signal.samples.toString() + " observed samples", color = V2Palette.muted, fontSize = 10.sp)
        }
        Text("Bars share a scale within this policy. They describe recorded means, not simultaneous clocks. A ceiling is not proof of thermal throttling or a tuner.",
            color = V2Palette.muted, fontSize = 11.sp)
    }
    V2RecordedTrace("POLICY CLOCK / CEILING / HARDWARE MAX (MHz)",
        listOf(V2Trace(policy.current, V2Palette.cyan), V2Trace(policy.ceiling, V2Palette.violet),
            V2Trace(policy.hardware, V2Palette.amber)).filter { it.signal.samples > 0 },
        defaultShowExtrema = true)
}
