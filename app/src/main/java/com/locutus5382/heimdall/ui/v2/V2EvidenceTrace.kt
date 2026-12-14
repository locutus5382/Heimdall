package com.locutus5382.heimdall.ui.v2

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.locutus5382.heimdall.engine.duko.TimedSignalSummary
import com.locutus5382.heimdall.engine.duko.TimelinePoint
import kotlin.math.abs
import kotlin.math.max

/** A segment may be drawn only when the engine verifies source continuity.
 * All values remain observed bucket aggregates, never interpolated readings.
 */
internal data class V2Trace(val signal: TimedSignalSummary, val color: Color)

internal fun nearestRecordedPoint(points: List<TimelinePoint>, requestedMs: Long): TimelinePoint? {
    var nearest: TimelinePoint? = null
    var bestDistance = Long.MAX_VALUE
    for (point in points) {
        if (!point.value.isFinite()) continue
        val distance = abs(point.elapsedMs - requestedMs)
        if (nearest == null || distance < bestDistance ||
            (distance == bestDistance && point.elapsedMs < nearest.elapsedMs)) {
            nearest = point
            bestDistance = distance
        }
    }
    return nearest
}

/** A cursor over a genuine data gap must NOT show a stale, distant point as
 * though it were sampled at the cursor. Return null if no bin is nearby.
 */
internal fun nearbyRecordedPoint(
    points: List<TimelinePoint>, requestedMs: Long, toleranceMs: Long,
): TimelinePoint? = nearestRecordedPoint(points, requestedMs)?.takeIf {
    abs(it.elapsedMs - requestedMs) <= toleranceMs
}

@Composable
internal fun V2RecordedTrace(
    title: String,
    traces: List<V2Trace>,
    fixedRange: ClosedFloatingPointRange<Double>? = null,
    chartHeight: Dp = 180.dp,
    eventTimesMs: List<Long> = emptyList(),
    defaultShowMeans: Boolean = false,
    defaultShowExtrema: Boolean = false,
) {
    V2Surface {
        Text(title, color = V2Palette.text, fontWeight = FontWeight.Bold,
            fontSize = 12.sp)
        if (traces.isEmpty() || traces.none { it.signal.trace.isNotEmpty() }) {
            Text("No recorded trace. A missing sensor is not zero.",
                color = V2Palette.muted, fontSize = 12.sp)
        } else {
            // Trace selection is a rendering preference only. The underlying
            // DUKO source, extrema and coverage remain unchanged.
            val labels = traces.map { it.signal.label }
            var shownLabels by remember(title, labels) {
                mutableStateOf(labels.toSet())
            }
            var showMeans by rememberSaveable(title) { mutableStateOf(defaultShowMeans) }
            var showExtrema by rememberSaveable(title) { mutableStateOf(defaultShowExtrema) }
            var showEvents by rememberSaveable(title) {
                mutableStateOf(eventTimesMs.isNotEmpty())
            }
            val shown = traces.filter { it.signal.label in shownLabels }
            val shownWindow = traces.first().signal.window
            val sharedCursor = LocalV2SharedTimeCursor.current
            var localFraction by rememberSaveable(
                title, shownWindow.startMs, shownWindow.endMs
            ) { mutableFloatStateOf(0f) }
            val cursorFraction = sharedCursor?.fraction ?: localFraction
            val moveCursor: (Float) -> Unit = { fraction ->
                if (sharedCursor != null) sharedCursor.onChange(fraction)
                else localFraction = fraction
            }
            val latestMoveCursor by rememberUpdatedState(moveCursor)
            val cursorTime = windowTimeForFraction(shownWindow, cursorFraction)
            var zoom by rememberSaveable(title, shownWindow.startMs, shownWindow.endMs) {
                mutableIntStateOf(1)
            }
            var zoomStart by rememberSaveable(title, shownWindow.startMs, shownWindow.endMs) {
                mutableFloatStateOf(0f)
            }
            val viewport = if (sharedCursor != null) traceViewport(shownWindow, sharedCursor.zoom,
                sharedCursor.viewportStart ?: traceStartAroundCursor(cursorFraction, sharedCursor.zoom)) else traceViewport(shownWindow, zoom, zoomStart)
            val cursorToleranceMs = max(4_000L,
                shownWindow.durationMs / 150L + 2_000L)

            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                traces.forEach { trace ->
                    val selected = trace.signal.label in shownLabels
                    FilterChip(
                        selected = selected,
                        onClick = {
                            if (selected && shownLabels.size > 1)
                                shownLabels = shownLabels - trace.signal.label
                            else if (!selected)
                                shownLabels = shownLabels + trace.signal.label
                        },
                        label = {
                            Text(trace.signal.label + if (traces.indexOf(trace) % 2 == 1) " · dashed" else "", color = if (selected)
                                trace.color else V2Palette.muted, fontSize = 10.sp)
                        },
                    )
                }
            }

            val range = remember(shown, viewport, fixedRange, showExtrema) {
                val values = shown.flatMap { candidate ->
                    val signal = candidate.signal
                    val points = signal.trace.filter {
                        it.elapsedMs in viewport.startMs..viewport.endMs
                    }.map { it.value }
                    // Real raw extrema can exceed a chart-bucket average. Include them
                    // in the axis when shown rather than silently drawing them at its edge.
                    val rawExtrema = if (showExtrema) listOfNotNull(
                        signal.minimum?.takeIf { signal.minAtMs?.let { t -> t in viewport.startMs..viewport.endMs } == true },
                        signal.maximum?.takeIf { signal.maxAtMs?.let { t -> t in viewport.startMs..viewport.endMs } == true }
                    ) else emptyList()
                    points + rawExtrema
                }
                fixedRange ?: v2ObservedAxis(values)
            }
            val low = range.start
            val high = range.endInclusive
            val span = max(0.01, high - low)
            val axisUnit = shown.firstOrNull()?.signal?.unit.orEmpty()
            val pathCaches = remember(shown, viewport, low, high) { shown.associateWith { V2TracePathCache() } }

            // Values are above the plot, where the cursor is inspected.
            // If readings are absent at that point, display — rather than
            // transporting an old value across an unrecorded interval.
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("AT +" + formatV2Time(cursorTime - shownWindow.startMs),
                    color = V2Palette.text, fontSize = 12.sp,
                    fontWeight = FontWeight.Bold)
                shown.forEach { trace ->
                    val near = nearbyRecordedPoint(
                        trace.signal.trace, cursorTime, cursorToleranceMs)
                    val value = near?.let {
                        formatV2Number(it.value) + trace.signal.unit
                    } ?: "—"
                    Text(trace.signal.label + " " + value,
                        color = trace.color, fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold)
                }
            }

            Row(Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.width(50.dp).height(chartHeight),
                    verticalArrangement = Arrangement.SpaceBetween) {
                    Text(formatV2Number(high) + axisUnit, color = V2Palette.muted,
                        fontSize = 10.sp)
                    Text(formatV2Number((high + low) / 2.0) + axisUnit,
                        color = V2Palette.subtle, fontSize = 10.sp)
                    Text(formatV2Number(low) + axisUnit, color = V2Palette.muted,
                        fontSize = 10.sp)
                }
                Canvas(Modifier.weight(1f).height(chartHeight)
                    .background(V2Palette.background, RoundedCornerShape(8.dp))
                    .pointerInput(viewport.startMs, viewport.endMs) {
                        detectTapGestures { location ->
                            val clickedAt = traceTimeAtPosition(
                                viewport, (location.x / size.width.toFloat())
                                    .coerceIn(0f, 1f))
                            latestMoveCursor(windowFractionForTime(shownWindow, clickedAt))
                        }
                    }) {
                    for (tick in 0..4) {
                        val y = size.height * tick / 4f
                        drawLine(V2Palette.border.copy(alpha = .7f),
                            Offset(0f, y), Offset(size.width, y),
                            strokeWidth = .7.dp.toPx())
                    }
                    if (showEvents) {
                        val durationMs = viewport.durationMs.coerceAtLeast(1L)
                        eventTimesMs.asSequence().distinct().take(12).forEach { t ->
                            if (t in viewport.startMs..viewport.endMs) {
                                val x = ((t - viewport.startMs).toDouble() /
                                    durationMs).toFloat().coerceIn(0f, 1f) * size.width
                                drawLine(V2Palette.coral.copy(alpha = .32f),
                                    Offset(x, 0f), Offset(x, size.height),
                                    strokeWidth = .9.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(
                                        3.dp.toPx(), 5.dp.toPx())))
                                drawCircle(V2Palette.coral, 2.8.dp.toPx(),
                                    Offset(x, 3.dp.toPx()))
                            }
                        }
                    }
                    val endMs = viewport.endMs
                    val duration = viewport.durationMs.coerceAtLeast(1L)
                    fun position(t: Long, value: Double): Offset {
                        val x = ((t - viewport.startMs).toDouble() /
                            duration).coerceIn(0.0, 1.0).toFloat() * size.width
                        val y = ((value - low) / span).coerceIn(0.0, 1.0)
                        return Offset(x, size.height * (1f - y.toFloat()))
                    }
                    val secondaryDash = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 2.dp.toPx()))
                    shown.forEach { trace ->
                        val dashed = traces.indexOf(trace) % 2 == 1
                        val points = trace.signal.trace
                        val mean = trace.signal.arithmeticMean
                            ?.takeIf { it.isFinite() && it in low..high }
                        if (showMeans && mean != null) {
                            val y = position(shownWindow.startMs, mean).y
                            drawLine(trace.color.copy(alpha = .45f),
                                Offset(0f, y), Offset(size.width, y),
                                strokeWidth = .8.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(
                                    6.dp.toPx(), 5.dp.toPx())))
                        }
                        val path = requireNotNull(pathCaches[trace]).get(size) {
                            val geometry = androidx.compose.ui.graphics.Path()
                            var lastJoined = -1
                            points.forEachIndexed { index, point ->
                                if (index == 0 || !point.value.isFinite() ||
                                    !point.continuousFromPrevious) return@forEachIndexed
                                val prior = points[index - 1]
                                if (prior.value.isFinite() && point.elapsedMs > prior.elapsedMs &&
                                    prior.elapsedMs in viewport.startMs..viewport.endMs &&
                                    point.elapsedMs in viewport.startMs..viewport.endMs) {
                                    val from = position(prior.elapsedMs, prior.value)
                                    val to = position(point.elapsedMs, point.value)
                                    if (lastJoined != index - 1) geometry.moveTo(from.x, from.y)
                                    geometry.lineTo(to.x, to.y)
                                    lastJoined = index
                                }
                            }
                            geometry
                        }
                        drawPath(path, trace.color, style = Stroke(width = 1.5.dp.toPx(),
                            cap = StrokeCap.Round, pathEffect = if (dashed) secondaryDash else null))
                        if (showExtrema) {
                            listOfNotNull(
                                trace.signal.minAtMs?.let { t ->
                                    trace.signal.minimum?.let { t to it }
                                },
                                trace.signal.maxAtMs?.let { t ->
                                    trace.signal.maximum?.let { t to it }
                                }
                            ).distinct().forEach { (t, value) ->
                                if (t in viewport.startMs..endMs && value.isFinite()) {
                                    drawCircle(trace.color, 4.dp.toPx(),
                                        position(t, value),
                                        style = Stroke(width = 1.6.dp.toPx()))
                                }
                            }
                        }
                        val near = nearbyRecordedPoint(points,
                            cursorTime, cursorToleranceMs)
                        if (near != null &&
                            near.elapsedMs in viewport.startMs..viewport.endMs) {
                            drawCircle(trace.color, 3.2.dp.toPx(),
                                position(near.elapsedMs, near.value))
                        }
                    }
                    if (cursorTime in viewport.startMs..viewport.endMs) {
                        val cursorX = tracePositionAtTime(viewport, cursorTime) *
                            size.width
                        drawLine(V2Palette.text.copy(alpha = .65f),
                            Offset(cursorX, 0f), Offset(cursorX, size.height),
                            strokeWidth = 1.dp.toPx())
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(start = 58.dp),
                horizontalArrangement = Arrangement.SpaceBetween) {
                Text("+" + formatV2Time(viewport.startMs - shownWindow.startMs),
                    color = V2Palette.subtle, fontSize = 10.sp)
                Text("+" + formatV2Time(viewport.startMs -
                    shownWindow.startMs + viewport.durationMs / 2L),
                    color = V2Palette.subtle, fontSize = 10.sp)
                Text("+" + formatV2Time(viewport.endMs - shownWindow.startMs),
                    color = V2Palette.subtle, fontSize = 10.sp)
            }
            if (sharedCursor == null) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                listOf(1, 2, 4, 8).forEach { factor ->
                    OutlinedButton(onClick = {
                        zoom = factor
                        zoomStart = traceStartAroundCursor(cursorFraction, factor)
                    }) {
                        Text(if (zoom == factor) "● " + factor + "×"
                            else factor.toString() + "×", fontSize = 11.sp)
                    }
                }
                if (zoom > 1) {
                    OutlinedButton(onClick = {
                        zoomStart = (zoomStart - .5f / zoom)
                            .coerceIn(0f, 1f - 1f / zoom)
                        val panned = traceViewport(shownWindow, zoom, zoomStart)
                        moveCursor(windowFractionForTime(shownWindow,
                            panned.startMs + panned.durationMs / 2L))
                    }) { Text("◀ PAN", fontSize = 10.sp) }
                    OutlinedButton(onClick = {
                        zoomStart = (zoomStart + .5f / zoom)
                            .coerceIn(0f, 1f - 1f / zoom)
                        val panned = traceViewport(shownWindow, zoom, zoomStart)
                        moveCursor(windowFractionForTime(shownWindow,
                            panned.startMs + panned.durationMs / 2L))
                    }) { Text("PAN ▶", fontSize = 10.sp) }
                }
            }
            // Slider is aligned with the visible time window, not the full
            // recording; it still updates the shared global inspector.
            Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Spacer(Modifier.width(55.dp))
                Slider(value = tracePositionAtTime(viewport, cursorTime),
                    onValueChange = { pointFraction ->
                        val observedTime = traceTimeAtPosition(viewport, pointFraction)
                        moveCursor(windowFractionForTime(shownWindow, observedTime))
                    },
                    valueRange = 0f..1f, modifier = Modifier.weight(1f))
            }
            }
            var chartDetails by rememberSaveable(title) { mutableStateOf(false) }
            androidx.compose.material3.TextButton(onClick = { chartDetails = !chartDetails }) {
                Text(if (chartDetails) "HIDE CHART DETAILS" else "CHART DETAILS", fontSize = 10.sp)
            }
            if (chartDetails) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { showMeans = !showMeans }) {
                    Text(if (showMeans) "HIDE MEAN" else "SHOW MEAN", fontSize = 10.sp)
                }
                OutlinedButton(onClick = { showExtrema = !showExtrema }) {
                    Text(if (showExtrema) "HIDE PEAKS" else "SHOW PEAKS", fontSize = 10.sp)
                }
                if (eventTimesMs.isNotEmpty()) OutlinedButton(
                    onClick = { showEvents = !showEvents }
                ) { Text(if (showEvents) "HIDE EVENTS" else "SHOW EVENTS",
                    fontSize = 10.sp) }
            }
            if (showEvents && eventTimesMs.isNotEmpty()) Text(
                "Coral event markers indicate flagged timestamps, not proven " +
                    "causes of temperature or clock changes.",
                color = V2Palette.muted, fontSize = 10.sp)
            Text("Values are observed chart-bucket averages; cursor snaps only " +
                "to nearby evidence. True missing intervals remain open.",
                color = V2Palette.muted, fontSize = 10.sp)
            shown.forEach { trace ->
                val s = trace.signal
                Text(s.label + "    min " + formatV2Number(s.minimum) +
                    " at +" + (s.minAtMs?.let {
                        formatV2Time(it - s.window.startMs)
                    } ?: "—") +
                    "    max " + formatV2Number(s.maximum) +
                    " at +" + (s.maxAtMs?.let {
                        formatV2Time(it - s.window.startMs)
                    } ?: "—") +
                    "    mean " + formatV2Number(s.arithmeticMean),
                    color = V2Palette.subtle, fontSize = 10.sp)
            }
            }
        }
    }
}

/** A flat observed trace receives a symmetric, nonzero axis. Missing values
 * do not contribute zeros; this is display scaling only. */
internal fun v2ObservedAxis(values: List<Double>): ClosedFloatingPointRange<Double> {
    val finite = values.filter { it.isFinite() }
    val low = finite.minOrNull() ?: return 0.0..1.0
    val high = finite.maxOrNull() ?: return 0.0..1.0
    if (high > low) return low..high
    val margin = max(0.5, kotlin.math.abs(low) * 0.02)
    return (low - margin)..(high + margin)
}

/** Owned by a single chart/evidence/viewport key. Cursor-only repaints reuse
 * geometry. A measured size change invalidates it. No global cache. */
internal class V2TracePathCache {
    private var measured: androidx.compose.ui.geometry.Size? = null
    private var path: androidx.compose.ui.graphics.Path? = null
    fun get(size: androidx.compose.ui.geometry.Size, build: () -> androidx.compose.ui.graphics.Path): androidx.compose.ui.graphics.Path {
        val existing = path
        if (measured == size && existing != null) return existing
        return build().also { path = it; measured = size }
    }
}
