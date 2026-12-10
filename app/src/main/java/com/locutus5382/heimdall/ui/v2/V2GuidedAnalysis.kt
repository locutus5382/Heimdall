package com.locutus5382.heimdall.ui.v2

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.locutus5382.heimdall.engine.duko.DukoMetric
import com.locutus5382.heimdall.engine.duko.DukoSessionContext
import com.locutus5382.heimdall.engine.duko.MeasurementOrigin
import com.locutus5382.heimdall.recording.DukoFoundationReport

/** Selection policy is Android-free: a two-lane chart cannot silently
 * compare two different units on one Y axis or fabricate a missing signal.
 */
internal fun linkedMetricChoices(available: Set<String>): List<String> =
    listOf("CPU LOAD", "GPU LOAD", "CPU TEMP", "GPU TEMP",
        "CPU CLOCK", "GPU CLOCK", "BATTERY TEMP",
        "CPU PSI SOME AVG10", "MEMORY PSI SOME AVG10",
        "MEMORY PSI FULL AVG10").filter { it in available }

internal fun linkedMetricSelection(
    wanted: String, available: List<String>, exclude: String?,
): String? = available.firstOrNull { it == wanted && it != exclude }
    ?: available.firstOrNull { it != exclude }

/** Two independent vertical axes, ONE already-existing shared elapsed-time
 * cursor. Original engine traces remain immutable and gaps remain unknown.
 */
@Composable
internal fun V2LinkedMetrics(report: DukoFoundationReport) {
    val choices = linkedMetricChoices(report.timelines.keys)
    if (choices.size < 2) {
        V2Surface {
            Text("Two measured signals are required for linked inspection.",
                color = V2Palette.muted, fontSize = 12.sp)
        }
        return
    }
    var selectedA by rememberSaveable(report.sessionId, report.window) {
        mutableStateOf("CPU LOAD")
    }
    var selectedB by rememberSaveable(report.sessionId, report.window) {
        mutableStateOf("CPU TEMP")
    }
    val first = linkedMetricSelection(selectedA, choices, null) ?: return
    val second = linkedMetricSelection(selectedB, choices, first) ?: return
    V2Surface {
        Text("LINKED MEASUREMENTS / ONE TIME CURSOR",
            fontWeight = FontWeight.Bold, color = V2Palette.cyan, fontSize = 12.sp)
        Text("Each lane keeps its real unit and separate Y axis. Chart taps and " +
            "sliders select the same elapsed time. No FPS or resampling.",
            color = V2Palette.muted, fontSize = 11.sp)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            choices.forEach { key ->
                OutlinedButton(
                    enabled = key != second,
                    onClick = { selectedA = key },
                ) { Text((if (key == first) "● " else "") + key,
                    fontSize = 10.sp) }
            }
        }
        Text("PRIMARY: " + first, color = V2Palette.cyan, fontSize = 10.sp)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            choices.forEach { key ->
                OutlinedButton(
                    enabled = key != first,
                    onClick = { selectedB = key },
                ) { Text((if (key == second) "● " else "") + key,
                    fontSize = 10.sp) }
            }
        }
        Text("SECONDARY: " + second, color = V2Palette.amber, fontSize = 10.sp)
    }
    report.timelines[first]?.let {
        V2RecordedTrace(first + " / " + it.unit,
            listOf(V2Trace(it, V2Palette.cyan)), chartHeight = 160.dp)
    }
    report.timelines[second]?.let {
        V2RecordedTrace(second + " / " + it.unit,
            listOf(V2Trace(it, V2Palette.amber)), chartHeight = 160.dp)
    }
}

/** Show simultaneous aggregate and busiest-core evidence without replacing
 * aggregate CPU load with a single core's load (as older tuning apps do).
 */
@Composable
internal fun V2CpuBottleneckInspector(report: DukoFoundationReport) {
    val activity = report.coreActivity
    val cores = activity?.cores.orEmpty()
    val eligible = cores.filter { (it.averageLoadPercent != null &&
        it.measuredMs > 0) || it.maximumLoadPercent != null }
    // A leader requires qualified adjacent, time-weighted readings.
    // A mere high peak cannot be called a leading-time observation.
    val busiest = eligible.filter { it.ledObservedMs > 0L }.maxWithOrNull(
        compareBy<com.locutus5382.heimdall.engine.duko.CoreLoadSummary>
            { it.ledObservedMs }.thenBy { it.averageLoadPercent ?: -1.0 })
    val hottestPeak = eligible.maxByOrNull { it.maximumLoadPercent ?: -1.0 }
    val chartCore = busiest ?: hottestPeak
    val cpu = report.integrity.metrics[DukoMetric.CPU_LOAD]
    V2Surface {
        Text("CPU BOTTLENECK INSPECTOR / OBSERVED EVIDENCE",
            color = V2Palette.cyan, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        Text("Aggregate CPU median " + formatV2Number(cpu?.median) +
            "%  ·  P95 " + formatV2Number(cpu?.p95) + "%",
            color = V2Palette.text, fontSize = 12.sp)
        Text("Most leading core " +
            (busiest?.let { "CPU " + it.coreId } ?: "—") +
            "  ·  Highest observed per-core peak " +
            (hottestPeak?.let {
                "CPU " + it.coreId + " / " +
                    formatV2Number(it.maximumLoadPercent) + "%"
            } ?: "—"),
            color = V2Palette.text, fontSize = 12.sp)
        Text("Per-core coverage " +
            formatV2Number(activity?.coverageFraction?.times(100.0), 0) +
            "%  ·  A busy core is NOT proof of a game-thread bottleneck.",
            color = V2Palette.muted, fontSize = 11.sp)
        val cap = report.frequencyCaps
        if (cap != null) {
            Text("Observed CPU policy caps: " +
                cap.sustainedPolicies.size + " sustained / " +
                cap.presetLikePolicies.size + " preset-like",
                color = V2Palette.amber, fontSize = 11.sp)
            Text("Caps describe observed policy limits, not why the limits were set.",
                color = V2Palette.subtle, fontSize = 10.sp)
        }
    }
    if (chartCore != null) {
        val aggregate = report.timelines["CPU LOAD"]
        val perCore = report.perCoreTimelines[chartCore.coreId]
        if (aggregate != null && perCore != null) {
            V2RecordedTrace(
                "AGGREGATE VS CPU " + chartCore.coreId +
                    "  /  SHARED ELAPSED TIME",
                listOf(V2Trace(aggregate, V2Palette.cyan),
                    V2Trace(perCore, V2Palette.amber)),
                fixedRange = 0.0..100.0,
                chartHeight = 195.dp,
            )
        }
    }
}

/** These settings are a start-of-session snapshot, NOT instantaneous state
 * transitions. No per-minute fan/driver/ClusterTune changes are invented.
 */
internal fun declaredContextSummary(context: DukoSessionContext?): List<String> {
    if (context == null) return emptyList()
    val safe = context.sanitized()
    return listOfNotNull(
        safe.game.takeIf { it.isNotBlank() }?.let { "Game: " + it },
        safe.emulator.takeIf { it.isNotBlank() }?.let { "Emulator: " + it },
        safe.graphicsDriver.takeIf { it.isNotBlank() }?.let { "Driver: " + it },
        safe.performanceMode.takeIf { it.isNotBlank() }?.let { "Performance: " + it },
        safe.fanProfile.takeIf { it.isNotBlank() }?.let { "Fan: " + it },
        safe.clusterTuneEnabled?.let { "ClusterTune: " +
            if (it) "Enabled (declared)" else "Disabled (declared)" },
        safe.clusterTuneProfile.takeIf { it != "Unknown" && it.isNotBlank() }
            ?.let { "CT preset: " + it },
    )
}

@Composable
internal fun V2SessionContextTimeline(
    report: DukoFoundationReport, context: DukoSessionContext?,
) {
    val descriptors = declaredContextSummary(context)
    val caps = report.frequencyCaps?.events.orEmpty().filter {
        it.elapsedMs in report.window.startMs..report.window.endMs
    }
    V2Surface {
        Text("SESSION CONTEXT / SOURCE-AWARE TIMELINE",
            color = V2Palette.cyan, fontWeight = FontWeight.Bold,
            fontSize = 12.sp)
        if (descriptors.isEmpty()) {
            Text("No verified or declared setup information stored for this run.",
                color = V2Palette.muted, fontSize = 11.sp)
        } else {
            val label = when (context?.origin) {
                MeasurementOrigin.USER_DECLARED -> "USER-DECLARED"
                MeasurementOrigin.IMPORTED -> "IMPORTED"
                MeasurementOrigin.ANDROID_API -> "ANDROID API"
                MeasurementOrigin.VALIDATED_SYSFS -> "VALIDATED SOURCE"
                else -> "PROVENANCE UNKNOWN"
            }
            Text(label + " · Session metadata (not sensor readings)",
                color = V2Palette.amber, fontSize = 11.sp)
            Column(Modifier.fillMaxWidth()
                .background(V2Palette.raised, RoundedCornerShape(8.dp))
                .padding(9.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("ANALYSIS WINDOW +" + formatV2Time(report.window.startMs) +
                    "  ━━━  +" + formatV2Time(report.window.endMs),
                    color = V2Palette.text, fontSize = 11.sp)
                descriptors.forEach {
                    Text(it, color = V2Palette.muted, fontSize = 11.sp)
                }
            }
        }
        Text("RECORDED POLICY-LIMIT CHANGES: " + caps.size,
            color = V2Palette.text, fontSize = 11.sp)
        caps.take(8).forEach { cap ->
            Text("+" + formatV2Time(cap.elapsedMs - report.window.startMs) +
                "  " + cap.policyId + "  " +
                (if (cap.restricted) "Observed restricted" else "Restriction lifted") +
                "  " + cap.activeMaxMHz + "/" + cap.hardwareMaxMHz + " MHz",
                color = V2Palette.muted, fontSize = 10.sp)
        }
        Text("The manual fan, driver and tuner labels are session-wide; " +
            "frequency-cap timestamps are observations. Neither proves cause.",
            color = V2Palette.subtle, fontSize = 10.sp)
    }
}
