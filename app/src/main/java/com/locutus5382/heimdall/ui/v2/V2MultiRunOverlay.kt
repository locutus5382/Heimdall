package com.locutus5382.heimdall.ui.v2

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
    val colors = listOf(V2Palette.cyan, V2Palette.runB, V2Palette.teal,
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
            HorizonAction(onClick = { metric = "CPU" }) {
                Text(if (metric == "CPU") "● CPU LOAD" else "CPU LOAD",
                    fontSize = 11.sp)
            }
            HorizonAction(onClick = { metric = "GPU" }) {
                Text(if (metric == "GPU") "● GPU LOAD" else "GPU LOAD",
                    fontSize = 11.sp)
            }
            if (capped.any { it.cpuTemp.isNotEmpty() }) HorizonAction(onClick = { metric = "CPU TEMP" }) {
                Text(if (metric == "CPU TEMP") "● CPU TEMP" else "CPU TEMP", fontSize = 11.sp)
            }
            if (capped.any { it.gpuTemp.isNotEmpty() }) HorizonAction(onClick = { metric = "GPU TEMP" }) {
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
    framesA: com.locutus5382.heimdall.recording.FpsTrace? = null,
    framesB: com.locutus5382.heimdall.recording.FpsTrace? = null,
    onSelect: (V2AbTraceMetric?) -> Unit = {},
) {
    if (runs.size != 2) return
    val a = runs[0]
    val b = runs[1]
    val duration = maxOf(a.window.durationMs, b.window.durationMs).coerceAtLeast(1L)
    var cursor by rememberSaveable(a.sessionId, b.sessionId, a.window.startMs,
        a.window.endMs, b.window.startMs, b.window.endMs) { mutableFloatStateOf(0f) }
    var gpu by rememberSaveable(a.sessionId, b.sessionId) { mutableStateOf(false) }
    var normalized by rememberSaveable(a.sessionId,b.sessionId) { mutableStateOf(false) }
    val elapsed = elapsedAtFraction(duration, cursor)
    var cinema by rememberSaveable(a.sessionId,b.sessionId) { mutableStateOf(false) }
    val body: @Composable (androidx.compose.ui.unit.Dp) -> Unit = { height ->
        Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HorizonAction({ cinema=!cinema }) { Text(if (cinema) "Close" else "Full screen") }
            MetricInfo(com.locutus5382.heimdall.engine.GuideTopic.COMPARE)
            HorizonChoice(selectedMetric == null && !gpu, { gpu = false; onSelect(null) }, label = { Text("CPU") })
            HorizonChoice(selectedMetric == null && gpu, { gpu = true; onSelect(null) }, label = { Text("GPU") })
            HorizonChoice(selectedMetric == V2AbTraceMetric.POWER, { onSelect(V2AbTraceMetric.POWER) },
                label = { Text("Power") })
            val clock = if (gpu) V2AbTraceMetric.GPU_CLOCK else V2AbTraceMetric.CPU_CLOCK
            HorizonChoice(selectedMetric == clock, { onSelect(clock) },
                label = { Text(if (gpu) "GPU MHz" else "CPU MHz") })
            HorizonChoice(normalized, { normalized = !normalized },
                label = { Text(if (normalized) "Progress %" else "Elapsed") })
            Text("━ A #${a.sessionId}", color = V2Palette.runA, fontSize = 11.sp)
            Text("┄ B #${b.sessionId}", color = V2Palette.runB, fontSize = 11.sp)
        }
        if (!normalized && a.window.durationMs != b.window.durationMs) {
            val shorter = minOf(a.window.durationMs, b.window.durationMs)
            Text((if (a.window.durationMs < b.window.durationMs) "A" else "B") +
                " ends at " + formatV2Time(shorter) + " · shaded area has one run",
                color = V2Palette.muted, fontSize = 10.sp)
        }
        if (selectedMetric != null) {
            val pa = selectedMetric.points(a)
            val pb = selectedMetric.points(b)
            val edges = remember(pa, pb, selectedMetric, a.window, b.window) {
                val startEndA = com.locutus5382.heimdall.engine.duko.traceEndpoints(selectedMetric.metric,a.window,pa)
                val startEndB = com.locutus5382.heimdall.engine.duko.traceEndpoints(selectedMetric.metric,b.window,pb)
                if (startEndA == null && startEndB == null) null
                else "First → last    A   ${startEndA ?: "—"}     B   ${startEndB ?: "—"}    ${selectedMetric.metric.unit.symbol}"
            }
            if (edges != null) Text(edges, color = V2Palette.muted, fontSize = 11.sp)
            val range = remember(pa, pb, selectedMetric) {
                if (selectedMetric.metric.unit.symbol == "%") 0.0..100.0
                else v2ObservedAxis((pa + pb).map { it.value })
            }
            AbTimelineLane(selectedMetric.signalKey, selectedMetric.metric.unit.symbol,
                a, b, pa, pb, duration, elapsed, cursor, range.start, range.endInclusive, height, normalized) { cursor = it }
            if (selectedMetric == V2AbTraceMetric.POWER)
                Text("Whole-device battery draw", color = V2Palette.muted, fontSize = 10.sp)
        } else {
            AbTimelineLane(
                if (gpu) "GPU LOAD" else "CPU LOAD", "%",
                a, b, if (gpu) a.gpuLoad else a.cpuLoad,
                if (gpu) b.gpuLoad else b.cpuLoad, duration, elapsed, cursor, 0.0, 100.0, height, normalized) { cursor = it }
            val ta = if (gpu) a.gpuTemp else a.cpuTemp
            val tb = if (gpu) b.gpuTemp else b.cpuTemp
            val tempRange = remember(ta, tb) { v2ObservedAxis((ta + tb).map { it.value }) }
            AbTimelineLane(
                if (gpu) "GPU TEMPERATURE" else "CPU TEMPERATURE", "°C",
                a, b, ta, tb, duration, elapsed, cursor, tempRange.start, tempRange.endInclusive, height, normalized) { cursor = it }
        }
        val fa = remember(framesA,a.window) { framesA?.windows(a.window).orEmpty() }
        val fb = remember(framesB,b.window) { framesB?.windows(b.window).orEmpty() }
        if (fa.size == 1 && fb.size == 1 && fa.first().presented == fb.first().presented) {
            val left = fa.first()
            val right = fb.first()
            val peak = maxOf(left.signal.maximum ?: 0.0,right.signal.maximum ?: 0.0,1.0)
            AbTimelineLane(left.signal.label," FPS",a,b,left.signal.trace,right.signal.trace,
                duration,elapsed,cursor,0.0,peak,90.dp,normalized) { cursor = it }
            fun summary(slice: com.locutus5382.heimdall.engine.FrameWindow) =
                formatV2Number(slice.rate) + " FPS" + (slice.coverage?.let { " · ${formatV2Number(it,0)}% coverage" } ?: " · poll mean")
            Text("A    ${summary(left)}",color=V2Palette.runA,fontSize=11.sp)
            Text("B    ${summary(right)}",color=V2Palette.runB,fontSize=11.sp)
            if (left.identity != right.identity) Text("Different app or backend. Inspect each source before comparing.",
                color=V2Palette.muted,fontSize=11.sp)
        } else if (fa.isNotEmpty() || fb.isNotEmpty()) {
            Text("FPS overlay needs one matching source type in each window. Review individual traces in Results.",
                color=V2Palette.muted,fontSize=11.sp)
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(if (normalized) "${(cursor*100).toInt()}%" else "+" + formatV2Time(elapsed), color = V2Palette.text, fontSize = 11.sp)
            Slider(value = cursor, onValueChange = { cursor = it }, modifier = Modifier.weight(1f))
            Text(if (normalized) "100%" else formatV2Time(duration), color = V2Palette.subtle, fontSize = 11.sp)
        }
        if (normalized) Text("A +" + formatV2Time(elapsedAtFraction(a.window.durationMs,cursor)) +
            "   B +" + formatV2Time(elapsedAtFraction(b.window.durationMs,cursor)) + "   ·   Chart only",
            color = V2Palette.muted, fontSize = 10.sp)
        else if (!compact) Text("Bucket averages aligned by elapsed time", color = V2Palette.muted, fontSize = 10.sp)
    }
    if (cinema) {
        androidx.compose.ui.window.Dialog(onDismissRequest={ cinema=false },
            properties=androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth=false)) {
            BoxWithConstraints(Modifier.fillMaxSize().background(V2Palette.background).safeDrawingPadding().padding(12.dp)) {
                val lane = ((maxHeight-168.dp)/(if (selectedMetric==null) 2f else 1f)).coerceAtLeast(92.dp)
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                    verticalArrangement=Arrangement.spacedBy(7.dp)) { body(lane) }
            }
        }
    } else V2Surface { body(if (!compact) 120.dp else if (selectedMetric==null) 68.dp else 148.dp) }

}

@Composable
private fun AbTimelineLane(title: String, unit: String,
    a: V2RunTracePreview, b: V2RunTracePreview,
    pa: List<TimelinePoint>, pb: List<TimelinePoint>,
    duration: Long, elapsed: Long, cursor: Float, low: Double, high: Double,
    chartHeight: androidx.compose.ui.unit.Dp, normalized: Boolean, onSeek: (Float) -> Unit,
) {
    if (pa.isEmpty() && pb.isEmpty()) {
        Text("$title · No readings", color = V2Palette.muted, fontSize = 11.sp)
        return
    }
    fun at(run: V2RunTracePreview, points: List<TimelinePoint>): TimelinePoint? =
        alignedReading(run, points, if (normalized) elapsedAtFraction(run.window.durationMs,cursor) else elapsed, if (unit == " FPS") 1500L else max(4_000L, run.window.durationMs / 150L + 2_000L))
    val ap = at(a, pa)
    val bp = at(b, pb)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title.replace("TEMPERATURE", "TEMP"), color = V2Palette.text, fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold)
        Text("Cursor   A " + (ap?.let { formatV2Number(it.value) + unit } ?: "—"),
            color = V2Palette.runA, fontSize = 11.sp)
        Text("B " + (bp?.let { formatV2Number(it.value) + unit } ?: "—"),
            color = V2Palette.runB, fontSize = 11.sp)
    }
    val aGeometry = remember(a.window, pa, duration, low, high, normalized) { V2TracePathCache() }
    val bGeometry = remember(b.window, pb, duration, low, high, normalized) { V2TracePathCache() }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Column(Modifier.width(49.dp).height(chartHeight), verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.End) {
            listOf(high, (low + high) / 2.0, low).forEach {
                Text(formatV2Number(it, if (high - low < 4.0) 1 else 0) + unit, color = V2Palette.subtle, fontSize = 9.sp)
            }
        }
        Canvas(Modifier.weight(1f).height(chartHeight).scrubTrace(onSeek).background(V2Palette.background, RoundedCornerShape(6.dp))) {
            val common = minOf(a.window.durationMs, b.window.durationMs)
            if (!normalized && common < duration) {
                val end = size.width * (common.toDouble() / duration).toFloat()
                drawRect(V2Palette.muted.copy(alpha = .10f), Offset(end, 0f),
                    androidx.compose.ui.geometry.Size(size.width - end, size.height))
                drawLine(V2Palette.muted, Offset(end, 0f), Offset(end, size.height))
            }
            for (i in 0..4) {
                val y = size.height * i / 4f
                drawLine(V2Palette.border, Offset(0f, y), Offset(size.width, y), strokeWidth = .6.dp.toPx())
            }
            val dashed = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 2.dp.toPx()))
            fun drawRun(run: V2RunTracePreview, points: List<TimelinePoint>,
                nearby: TimelinePoint?, tint: Color) {
                fun coordinate(point: TimelinePoint): Offset {
                    val x = ((point.elapsedMs - run.window.startMs).toDouble() / (if (normalized) run.window.durationMs else duration)).coerceIn(0.0, 1.0)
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
            drawRun(b, pb, bp, V2Palette.runB)
            drawLine(V2Palette.text.copy(alpha = .7f), Offset(size.width * cursor, 0f),
                Offset(size.width * cursor, size.height), strokeWidth = 1.dp.toPx())
        }
    }

}
