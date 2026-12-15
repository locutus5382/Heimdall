package com.locutus5382.heimdall.ui.v2

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.locutus5382.heimdall.engine.duko.*
import com.locutus5382.heimdall.recording.DukoFoundationReport
import kotlin.math.max
import kotlin.math.roundToLong

/** Round to the nearest millisecond. Truncation can turn a seek to t into t-1,
 * leaving Next stuck on the same recorded bucket. */
internal fun elapsedAtFraction(duration: Long, fraction: Float): Long =
    (duration * (fraction.takeIf { it.isFinite() } ?: 0f).coerceIn(0f, 1f).toDouble())
        .roundToLong().coerceIn(0L, duration)

@Composable
internal fun Modifier.scrubTrace(onSeek: (Float) -> Unit): Modifier {
    val seek by rememberUpdatedState(onSeek)
    return pointerInput(Unit) {
        detectTapGestures { seek((it.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)) }
    }.pointerInput(Unit) {
        detectHorizontalDragGestures { change, _ ->
            change.consume()
            seek((change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f))
        }
    }
}

private val boundaryEvents = setOf(DukoEventType.RECORDING_BEGIN, DukoEventType.RECORDING_COMPLETE,
    DukoEventType.ANALYSIS_WINDOW_BEGIN, DukoEventType.ANALYSIS_WINDOW_END)

internal fun inspectionEvents(window: DukoWindow, events: List<DukoTimelineEvent>) =
    events.filter { it.type !in boundaryEvents && it.startMs in window.startMs..window.endMs }
        .sortedBy { it.startMs }

@Composable
internal fun HorizonRunSummary(report: DukoFoundationReport) {
    val events = remember(report) { inspectionEvents(report.window, report.events?.events.orEmpty()) }
    val findings = report.insights?.findings.orEmpty()
    val cursor = LocalV2SharedTimeCursor.current
    val current = cursor?.let { windowTimeForFraction(report.window, it.fraction) }
    val atCursor = events.firstOrNull { it.startMs == current }
    Text(findings.firstOrNull()?.summary ?: if (events.isEmpty())
        "No qualifying findings in this range." else "Inspect recorded events below to see what changed.",
        color = V2Palette.text, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    findings.firstOrNull()?.let { finding ->
        Text(finding.limitation, color = V2Palette.muted, fontSize = 11.sp)
        val next = when (finding.kind) {
            DukoFindingKind.CPU_PRESSURE -> "Compare busiest-core load and clock limits in the same scene."
            DukoFindingKind.GPU_PRESSURE -> "Repeat this scene one resolution step lower and compare GPU load."
            DukoFindingKind.THERMAL_TREND -> "Repeat from a similar starting temperature with a different fan profile."
            DukoFindingKind.POLICY_CEILING -> "Check the declared clock limit against policy residency."
            DukoFindingKind.SYSTEM_PRESSURE -> "Repeat with background apps closed and compare CPU and memory pressure."
            DukoFindingKind.INSUFFICIENT_DATA -> "Capture a longer run and check sensor coverage."
            DukoFindingKind.WORKLOAD -> "Select the same active scene in both recordings before comparing."
        }
        Text("Next test · $next",color=V2Palette.cyan,fontSize=12.sp)
        val start = finding.window?.startMs
        if (cursor != null && start != null && start in report.window.startMs..report.window.endMs) {
            HorizonAction(onClick = { cursor.onChange(windowFractionForTime(report.window, start)) }) {
                Text("Inspect finding at +" + formatV2Time(start - report.window.startMs), fontSize = 11.sp)
            }
        }
    }
    if (cursor != null && events.isNotEmpty()) {
        val times = remember(events) { events.map { it.startMs }.distinct() }
        val prev = recordedStep(times, current ?: report.window.startMs, -1)
        val next = recordedStep(times, current ?: report.window.startMs, 1)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("First event" to times.first(), "‹ Previous" to prev, "Next ›" to next).forEach { (label, time) ->
                HorizonAction(enabled = time != null, onClick = {
                    time?.let { cursor.onChange(windowFractionForTime(report.window, it)) }
                }) { Text(label, fontSize = 11.sp) }
            }
        }
        if (atCursor != null) events.filter { it.startMs == atCursor.startMs }.forEach { event ->
            val kind = if (event.heuristic) "Heuristic" else "Observed"
            Text("$kind  +${formatV2Time(event.startMs - report.window.startMs)}  ·  ${event.detail}",
                color = V2Palette.yellow, fontSize = 12.sp)
        }
    }
}

/** Show time offsets so nearby averages cannot be mistaken for simultaneous raw samples. */
@Composable
internal fun HorizonSnapshot(report: DukoFoundationReport, currentMs: Long, seek: (Float) -> Unit) {
    val window = report.window
    val signals = remember(report) {
        V2AbTraceMetric.entries.mapNotNull { report.timelines[it.signalKey] }
    }
    val tolerance = max(4_000L, window.durationMs / 150L + 2_000L)
    Text("Nearest recorded averages · time from range start", color = V2Palette.muted, fontSize = 11.sp)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = when {
            maxWidth >= 810.dp -> 6
            maxWidth >= 530.dp -> 4
            maxWidth >= 390.dp -> 3
            else -> 2
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            signals.chunked(columns).forEach { group ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    group.forEach { signal ->
                        val point = nearbyRecordedPoint(signal.trace, currentMs, tolerance)
                        val tint = when {
                            signal.label.endsWith("TEMP") -> V2Palette.yellow
                            signal.label.startsWith("CPU") -> V2Palette.cyan
                            signal.label.startsWith("GPU") -> V2Palette.violet
                            else -> V2Palette.text
                        }
                        Box(Modifier.weight(1f)) {
                            V2Value(signal.label.replace("BATTERY DISCHARGE POWER", "BAT DRAW"),
                                point?.let { formatV2Number(it.value, if (signal.unit in listOf("MHz", "MiB", "mV", "mA")) 0 else 1) + signal.unit } ?: "—",
                                point?.let { "+" + formatV2Time(it.elapsedMs - window.startMs) } ?: "No reading", tint)
                        }
                    }
                    repeat(columns - group.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
    if (signals.none { it.maxAtMs != null && it.maximum?.isFinite() == true }) return
    Text("Jump to a recorded maximum", color = V2Palette.muted, fontSize = 11.sp)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        signals.forEach { signal ->
            val stamp = signal.maxAtMs
            val value = signal.maximum
            if (stamp != null && stamp in window.startMs..window.endMs && value != null && value.isFinite()) {
                HorizonAction(onClick = { seek(windowFractionForTime(window, stamp)) }) {
                    Text("${signal.label}  ${formatV2Number(value)}${signal.unit}  +${formatV2Time(stamp - window.startMs)}",
                        fontSize = 11.sp)
                }
            }
        }
    }
}

/** Only surface deltas that DUKO has already qualified. Never rank unrelated units. */
internal fun highlightMetrics(report: DukoComparisonReport): List<DukoMetricDifference> {
    if (report.quality == DukoComparisonQuality.NOT_COMPARABLE) return emptyList()
    return listOf(DukoMetric.BATTERY_DISCHARGE_POWER, DukoMetric.GPU_LOAD,
        DukoMetric.CPU_TEMPERATURE, DukoMetric.GPU_TEMPERATURE, DukoMetric.CPU_LOAD,
        DukoMetric.AVAILABLE_RAM, DukoMetric.BATTERY_TEMPERATURE).mapNotNull { metric ->
        report.metrics[metric]?.takeIf {
            it.quality != DukoComparisonQuality.NOT_COMPARABLE && it.delta?.isFinite() == true &&
                it.aMean?.isFinite() == true && it.bMean?.isFinite() == true
        }
    }.take(3)
}

internal fun comparisonDelta(metric: DukoMetricDifference): String {
    if (metric.quality == DukoComparisonQuality.NOT_COMPARABLE) return "—"
    val value = metric.delta?.takeIf { it.isFinite() } ?: return "—"
    val unit = if (metric.metric.unit.symbol == "%") "pp" else metric.metric.unit.symbol
    val change = when {
        value == 0.0 -> "0"
        kotlin.math.abs(value) < .1 -> if (value > 0) "↑ <0.1" else "↓ <0.1"
        else -> (if (value > 0) "+" else "") + formatV2Number(value)
    }
    return "$change $unit"
}

@Composable
internal fun HorizonComparison(report: DukoComparisonReport, selected: V2AbTraceMetric?,
    onSelect: (V2AbTraceMetric) -> Unit) {
    val highlights = remember(report) { highlightMetrics(report) }
    if (report.quality == DukoComparisonQuality.NOT_COMPARABLE) {
        Text("No reliable comparison. Check the run conditions and coverage above.",
            color = V2Palette.yellow, fontSize = 12.sp)
        return
    }
    if (highlights.isEmpty()) return
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        highlights.forEach { item ->
            val trace = V2AbTraceMetric.from(item.metric) ?: return@forEach
            val label = if (trace == V2AbTraceMetric.POWER) "BAT DRAW" else trace.signalKey
            HorizonChoice(selected = selected == trace,
                onClick = { onSelect(trace) }, label = {
                    Column(Modifier.padding(vertical = 5.dp)) {
                        Text(label, fontSize = 10.sp)
                        Text(comparisonDelta(item), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                })
        }
    }
}

/** First observed CPU temperature bucket, restricted to the opening bucket or
 * the first four seconds for short sessions. Never substitute a later warmed reading. */
internal fun openingCpuTemperature(run: V2RunTracePreview): TimelinePoint? =
    run.cpuTemp.firstOrNull { it.elapsedMs in run.window.startMs..run.window.endMs &&
        it.elapsedMs - run.window.startMs <= max(4_000L, run.window.durationMs / 150L) &&
        DukoMetric.CPU_TEMPERATURE.accepts(it.value) }

@Composable
internal fun HorizonOpeningConditions(runs: List<V2RunTracePreview>) {
    if (runs.size != 2) return
    val readings = runs.map(::openingCpuTemperature)
    fun describe(i: Int) = readings[i]?.let {
        formatV2Number(it.value) + "°C at +" + formatV2Time(it.elapsedMs - runs[i].window.startMs)
    } ?: "unavailable"
    Text("Opening CPU averages   A ${describe(0)}   ·   B ${describe(1)}",
        color = V2Palette.text, fontSize = 11.sp)
    Text("Different starting temperatures can affect later clock and temperature readings.",
        color = V2Palette.muted, fontSize = 11.sp)
}
