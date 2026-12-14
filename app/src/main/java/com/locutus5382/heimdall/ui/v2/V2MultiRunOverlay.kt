package com.locutus5382.heimdall.ui.v2

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.locutus5382.heimdall.engine.duko.DukoWindow
import com.locutus5382.heimdall.engine.duko.DukoMetric
import com.locutus5382.heimdall.engine.duko.TimelinePoint
import kotlin.math.max

/** Small immutable UI-only extract from read-only DUKO analyses. Each run's
 * timeline is already limited by the engine's fixed 150 display buckets.
 */
internal data class V2RunTracePreview(
    val sessionId: Long,
    val window: DukoWindow,
    val cpuLoad: List<TimelinePoint>,
    val gpuLoad: List<TimelinePoint>,
    val cpuTemp: List<TimelinePoint> = emptyList(),
    val gpuTemp: List<TimelinePoint> = emptyList(),
    val extra: Map<V2AbTraceMetric, List<TimelinePoint>> = emptyMap(),
)

internal enum class V2AbTraceMetric(val metric: DukoMetric, val signalKey: String) {
    CPU_LOAD(DukoMetric.CPU_LOAD, "CPU LOAD"),
    GPU_LOAD(DukoMetric.GPU_LOAD, "GPU LOAD"),
    CPU_CLOCK(DukoMetric.CPU_CLOCK, "CPU CLOCK"),
    GPU_CLOCK(DukoMetric.GPU_CLOCK, "GPU CLOCK"),
    CPU_TEMP(DukoMetric.CPU_TEMPERATURE, "CPU TEMP"),
    GPU_TEMP(DukoMetric.GPU_TEMPERATURE, "GPU TEMP"),
    BATTERY_TEMP(DukoMetric.BATTERY_TEMPERATURE, "BATTERY TEMP"),
    BATTERY_LEVEL(DukoMetric.BATTERY_LEVEL, "BATTERY LEVEL"),
    RAM(DukoMetric.AVAILABLE_RAM, "AVAILABLE RAM"),
    CURRENT(DukoMetric.BATTERY_CURRENT, "BATTERY CURRENT"),
    VOLTAGE(DukoMetric.BATTERY_VOLTAGE, "BATTERY VOLTAGE"),
    POWER(DukoMetric.BATTERY_DISCHARGE_POWER, "BATTERY DISCHARGE POWER");

    fun points(run: V2RunTracePreview): List<TimelinePoint> = when (this) {
        CPU_LOAD -> run.cpuLoad
        GPU_LOAD -> run.gpuLoad
        CPU_TEMP -> run.cpuTemp
        GPU_TEMP -> run.gpuTemp
        else -> run.extra[this].orEmpty()
    }
    companion object {
        fun from(metric: DukoMetric) = entries.firstOrNull { it.metric == metric }
    }
}

/** Compare at elapsed time from each selected window's beginning, not raw
 * absolute monotonic time (different runs do not share the same origin).
 */
internal fun alignedReading(
    run: V2RunTracePreview, points: List<TimelinePoint>,
    elapsedMs: Long, toleranceMs: Long,
): TimelinePoint? {
    if (elapsedMs !in 0L..run.window.durationMs) return null
    return nearbyRecordedPoint(
        points, run.window.startMs + elapsedMs, toleranceMs
    )
}

@Composable
internal fun V2MultiRunOverlay(
    runs: List<V2RunTracePreview>,
    baselineId: Long,
) {
    if (runs.size < 2) return
    val capped = runs.take(6)
    val colors = listOf(V2Palette.cyan, V2Palette.violet, V2Palette.teal,
        V2Palette.coral, Color(0xFFA8B5F1), V2Palette.muted)
    val maxDuration = capped.maxOf { it.window.durationMs }.coerceAtLeast(1L)
    var metric by rememberSaveable { mutableStateOf("CPU") }
    var cursor by rememberSaveable { mutableFloatStateOf(0f) }
    val observedElapsed = (maxDuration * cursor.toDouble()).toLong()
    fun points(run: V2RunTracePreview): List<TimelinePoint> = when (metric) {
        "GPU" -> run.gpuLoad
        "CPU TEMP" -> run.cpuTemp
        "GPU TEMP" -> run.gpuTemp
        else -> run.cpuLoad
    }
    val temp = metric.endsWith("TEMP")
    val unit = if (temp) "°C" else "%"
    val scaleMax = if (temp) 150.0 else 100.0
    val scaleMin = if (temp) -30.0 else 0.0

    V2Surface {
        Text("OVERLAID RECORDED TRACES  /  ELAPSED TIME",
            color = V2Palette.cyan, fontWeight = FontWeight.Bold,
            fontSize = 12.sp)
        Text("Start-aligned selected windows, not synchronized gameplay frames. " +
            "A difference between curves is not a benchmark score or winner.",
            color = V2Palette.muted, fontSize = 11.sp)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { metric = "CPU" }) {
                Text(if (metric == "CPU") "● CPU LOAD" else "CPU LOAD",
                    fontSize = 11.sp)
            }
            OutlinedButton(onClick = { metric = "GPU" }) {
                Text(if (metric == "GPU") "● GPU LOAD" else "GPU LOAD",
                    fontSize = 11.sp)
            }
            if (capped.any { it.cpuTemp.isNotEmpty() }) OutlinedButton(onClick = { metric = "CPU TEMP" }) {
                Text(if (metric == "CPU TEMP") "● CPU TEMP" else "CPU TEMP", fontSize = 11.sp)
            }
            if (capped.any { it.gpuTemp.isNotEmpty() }) OutlinedButton(onClick = { metric = "GPU TEMP" }) {
                Text(if (metric == "GPU TEMP") "● GPU TEMP" else "GPU TEMP", fontSize = 11.sp)
            }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(13.dp)) {
            capped.forEachIndexed { index, run ->
                Text((if (run.sessionId == baselineId) "BASELINE " else "") +
                    "#" + run.sessionId,
                    color = colors[index], fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold)
            }
        }
        Canvas(Modifier.fillMaxWidth().height(205.dp).background(
            V2Palette.background, RoundedCornerShape(8.dp))) {
            for (tick in 0..4) {
                val y = size.height * tick / 4f
                drawLine(V2Palette.border.copy(alpha = .7f),
                    Offset(0f, y), Offset(size.width, y),
                    strokeWidth = .7.dp.toPx())
            }
            capped.forEachIndexed { runIndex, run ->
                val trace = points(run)
                val color = colors[runIndex]
                fun chartPoint(p: TimelinePoint): Offset {
                    val elapsed = (p.elapsedMs - run.window.startMs).coerceAtLeast(0L)
                    val x = elapsed.toDouble() / maxDuration.toDouble()
                    return Offset((x * size.width).toFloat(),
                        size.height * (1f - ((p.value - scaleMin) / (scaleMax - scaleMin))
                            .coerceIn(0.0, 1.0).toFloat()))
                }
                trace.forEachIndexed { index, point ->
                    if (index == 0 || !point.value.isFinite() ||
                        !point.continuousFromPrevious) return@forEachIndexed
                    val previous = trace[index - 1]
                    if (previous.value.isFinite() &&
                        point.elapsedMs > previous.elapsedMs &&
                        previous.elapsedMs >= run.window.startMs &&
                        point.elapsedMs <= run.window.endMs) {
                        drawLine(color, chartPoint(previous), chartPoint(point),
                            strokeWidth = 1.9.dp.toPx(), cap = StrokeCap.Round)
                    }
                }
                val toleranceMs = max(4_000L,
                    run.window.durationMs / 150L + 2_000L)
                val point = alignedReading(run, trace, observedElapsed, toleranceMs)
                if (point != null) drawCircle(color, 3.dp.toPx(), chartPoint(point))
            }
            drawLine(V2Palette.text.copy(alpha = .65f),
                Offset(size.width * cursor, 0f),
                Offset(size.width * cursor, size.height),
                strokeWidth = 1.dp.toPx())
        }
        Row(Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween) {
            Text("+00:00", color = V2Palette.subtle, fontSize = 10.sp)
            Text("+" + formatV2Time(maxDuration / 2L),
                color = V2Palette.subtle, fontSize = 10.sp)
            Text("+" + formatV2Time(maxDuration),
                color = V2Palette.subtle, fontSize = 10.sp)
        }
        Slider(value = cursor, onValueChange = { cursor = it },
            valueRange = 0f..1f, modifier = Modifier.fillMaxWidth())
        Text("AT +" + formatV2Time(observedElapsed) + "  /  " + metric + (if (temp) "" else " LOAD"),
            color = V2Palette.text, fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            capped.forEachIndexed { index, run ->
                val points = points(run)
                val toleranceMs = max(4_000L,
                    run.window.durationMs / 150L + 2_000L)
                val point = alignedReading(run, points, observedElapsed, toleranceMs)
                Text("#" + run.sessionId + " " +
                    (point?.let { formatV2Number(it.value) + unit } ?: "—"),
                    color = colors[index], fontSize = 11.sp)
            }
        }
        Text("— = no nearby recorded reading for this run at the cursor. " +
            "Missing sensor values are never filled with zero or interpolated.",
            color = V2Palette.subtle, fontSize = 10.sp)
    }
}

/** A/B dashboard: a single elapsed-time cursor controls both independently
 * scaled sensor lanes. No shared absolute clock or frame alignment assumed. */
@Composable
internal fun V2AbRunOverlay(runs: List<V2RunTracePreview>,
    selectedMetric: V2AbTraceMetric? = null, compact: Boolean = false,
    onSelect: (V2AbTraceMetric?) -> Unit = {},
) {
    if (runs.size != 2) return
    val a = runs[0]
    val b = runs[1]
    val duration = maxOf(a.window.durationMs, b.window.durationMs).coerceAtLeast(1L)
    var cursor by rememberSaveable(a.sessionId, b.sessionId, a.window.startMs,
        a.window.endMs, b.window.startMs, b.window.endMs) { mutableFloatStateOf(0f) }
    var gpu by rememberSaveable(a.sessionId, b.sessionId) { mutableStateOf(false) }
    val elapsed = elapsedAtFraction(duration, cursor)
    val height = if (compact) 72.dp else 120.dp
    V2Surface {
        Text("A/B TIME SERIES", color = V2Palette.cyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { gpu = false; onSelect(null) }) {
                Text("CPU", color = if (selectedMetric == null && !gpu) V2Palette.cyan else V2Palette.muted, fontSize = 11.sp)
            }
            OutlinedButton(onClick = { gpu = true; onSelect(null) }) {
                Text("GPU", color = if (selectedMetric == null && gpu) V2Palette.cyan else V2Palette.muted, fontSize = 11.sp)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("A #" + a.sessionId, color = V2Palette.cyan, fontSize = 11.sp)
            Text("B #" + b.sessionId + " · dashed", color = V2Palette.violet, fontSize = 11.sp)
        }
        if (selectedMetric != null) {
            val pa = selectedMetric.points(a)
            val pb = selectedMetric.points(b)
            val range = remember(pa, pb, selectedMetric) {
                if (selectedMetric.metric.unit.symbol == "%") 0.0..100.0
                else v2ObservedAxis((pa + pb).map { it.value })
            }
            AbTimelineLane(selectedMetric.signalKey, selectedMetric.metric.unit.symbol,
                a, b, pa, pb, duration, elapsed, cursor, range.start, range.endInclusive, height) { cursor = it }
            if (selectedMetric == V2AbTraceMetric.POWER)
                Text("Battery-terminal discharge, not game or wall power.", color = V2Palette.muted, fontSize = 10.sp)
        } else {
            AbTimelineLane(
                if (gpu) "GPU LOAD" else "CPU LOAD", "%",
                a, b, if (gpu) a.gpuLoad else a.cpuLoad,
                if (gpu) b.gpuLoad else b.cpuLoad, duration, elapsed, cursor, 0.0, 100.0, height) { cursor = it }
            val ta = if (gpu) a.gpuTemp else a.cpuTemp
            val tb = if (gpu) b.gpuTemp else b.cpuTemp
            val tempRange = remember(ta, tb) { v2ObservedAxis((ta + tb).map { it.value }) }
            AbTimelineLane(
                if (gpu) "GPU TEMPERATURE" else "CPU TEMPERATURE", "°C",
                a, b, ta, tb, duration, elapsed, cursor, tempRange.start, tempRange.endInclusive, height) { cursor = it }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("+00:00", color = V2Palette.subtle, fontSize = 10.sp)
            Text("+" + formatV2Time(duration), color = V2Palette.subtle, fontSize = 10.sp)
        }
        Slider(value = cursor, onValueChange = { cursor = it }, modifier = Modifier.fillMaxWidth())
        Text("Cursor +" + formatV2Time(elapsed) + " · original window starts aligned",
            color = V2Palette.text, fontSize = 11.sp)
        Text("Gaps remain gaps. Values are recorded bucket aggregates, not synchronized game frames.",
            color = V2Palette.muted, fontSize = 10.sp)
    }
}

@Composable
private fun AbTimelineLane(title: String, unit: String,
    a: V2RunTracePreview, b: V2RunTracePreview,
    pa: List<TimelinePoint>, pb: List<TimelinePoint>,
    duration: Long, elapsed: Long, cursor: Float, low: Double, high: Double,
    chartHeight: androidx.compose.ui.unit.Dp, onSeek: (Float) -> Unit,
) {
    Text(title, color = V2Palette.text, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    if (pa.isEmpty() && pb.isEmpty()) {
        Text("No recorded sensor evidence", color = V2Palette.muted, fontSize = 11.sp)
        return
    }
    fun at(run: V2RunTracePreview, points: List<TimelinePoint>): TimelinePoint? =
        alignedReading(run, points, elapsed, max(4_000L, run.window.durationMs / 150L + 2_000L))
    val ap = at(a, pa)
    val bp = at(b, pb)
    val aGeometry = remember(a.window, pa, duration, low, high) { V2TracePathCache() }
    val bGeometry = remember(b.window, pb, duration, low, high) { V2TracePathCache() }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Column(Modifier.height(chartHeight), verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.End) {
            listOf(high, (low + high) / 2.0, low).forEach {
                Text(formatV2Number(it, 0) + unit, color = V2Palette.subtle, fontSize = 9.sp)
            }
        }
        Canvas(Modifier.weight(1f).height(chartHeight).scrubTrace(onSeek).background(V2Palette.background, RoundedCornerShape(6.dp))) {
            for (i in 0..4) {
                val y = size.height * i / 4f
                drawLine(V2Palette.border, Offset(0f, y), Offset(size.width, y), strokeWidth = .6.dp.toPx())
            }
            val dashed = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 2.dp.toPx()))
            fun drawRun(run: V2RunTracePreview, points: List<TimelinePoint>,
                nearby: TimelinePoint?, tint: Color) {
                fun coordinate(point: TimelinePoint): Offset {
                    val x = ((point.elapsedMs - run.window.startMs).toDouble() / duration).coerceIn(0.0, 1.0)
                    val y = ((point.value - low) / (high - low)).coerceIn(0.0, 1.0)
                    return Offset((x * size.width).toFloat(), ((1.0 - y) * size.height).toFloat())
                }
                val cache = if (run.sessionId == a.sessionId) aGeometry else bGeometry
                val path = cache.get(size) {
                    val geometry = androidx.compose.ui.graphics.Path()
                    var lastJoined = -1
                    for (i in 1 until points.size) {
                        val p = points[i - 1]
                        val q = points[i]
                        if (p.value.isFinite() && q.value.isFinite() && q.continuousFromPrevious &&
                            p.elapsedMs >= run.window.startMs && q.elapsedMs <= run.window.endMs &&
                            q.elapsedMs > p.elapsedMs) {
                            val from = coordinate(p)
                            val to = coordinate(q)
                            if (lastJoined != i - 1) geometry.moveTo(from.x, from.y)
                            geometry.lineTo(to.x, to.y)
                            lastJoined = i
                        }
                    }
                    geometry
                }
                drawPath(path, tint, style = androidx.compose.ui.graphics.drawscope.Stroke(
                    width = 1.5.dp.toPx(), pathEffect = if (run.sessionId == b.sessionId) dashed else null))
                if (nearby != null) drawCircle(tint, radius = 3.dp.toPx(), center = coordinate(nearby))
            }
            drawRun(a, pa, ap, V2Palette.cyan)
            drawRun(b, pb, bp, V2Palette.violet)
            drawLine(V2Palette.text.copy(alpha = .7f), Offset(size.width * cursor, 0f),
                Offset(size.width * cursor, size.height), strokeWidth = 1.dp.toPx())
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("A " + (ap?.let { formatV2Number(it.value) + unit } ?: "—"),
            color = V2Palette.cyan, fontSize = 11.sp)
        Text("B " + (bp?.let { formatV2Number(it.value) + unit } ?: "—"),
            color = V2Palette.violet, fontSize = 11.sp)
    }
}
