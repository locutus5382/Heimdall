package com.locutus5382.heimdall.ui.v2

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.locutus5382.heimdall.engine.duko.DukoWindow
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
)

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
    val colors = listOf(V2Palette.cyan, V2Palette.amber, V2Palette.teal,
        V2Palette.coral, Color(0xFFA8B5F1), V2Palette.muted)
    val maxDuration = capped.maxOf { it.window.durationMs }.coerceAtLeast(1L)
    var metric by rememberSaveable { mutableStateOf("CPU") }
    var cursor by rememberSaveable { mutableFloatStateOf(0f) }
    val observedElapsed = (maxDuration * cursor.toDouble()).toLong()

    V2Surface {
        Text("OVERLAID RECORDED TRACES  /  ELAPSED TIME",
            color = V2Palette.cyan, fontWeight = FontWeight.Bold,
            fontSize = 12.sp)
        Text("Start-aligned selected windows, not synchronized gameplay frames. " +
            "A difference between curves is not a benchmark score or winner.",
            color = V2Palette.muted, fontSize = 11.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { metric = "CPU" }) {
                Text(if (metric == "CPU") "● CPU LOAD" else "CPU LOAD",
                    fontSize = 11.sp)
            }
            OutlinedButton(onClick = { metric = "GPU" }) {
                Text(if (metric == "GPU") "● GPU LOAD" else "GPU LOAD",
                    fontSize = 11.sp)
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
                val trace = if (metric == "CPU") run.cpuLoad else run.gpuLoad
                val color = colors[runIndex]
                fun chartPoint(p: TimelinePoint): Offset {
                    val elapsed = (p.elapsedMs - run.window.startMs).coerceAtLeast(0L)
                    val x = elapsed.toDouble() / maxDuration.toDouble()
                    return Offset((x * size.width).toFloat(),
                        size.height * (1f - (p.value / 100.0)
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
        Text("AT +" + formatV2Time(observedElapsed) + "  /  " + metric + " LOAD",
            color = V2Palette.text, fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            capped.forEachIndexed { index, run ->
                val points = if (metric == "CPU") run.cpuLoad else run.gpuLoad
                val toleranceMs = max(4_000L,
                    run.window.durationMs / 150L + 2_000L)
                val point = alignedReading(run, points, observedElapsed, toleranceMs)
                Text("#" + run.sessionId + " " +
                    (point?.let { formatV2Number(it.value) + "%" } ?: "—"),
                    color = colors[index], fontSize = 11.sp)
            }
        }
        Text("— = no nearby recorded reading for this run at the cursor. " +
            "Missing sensor values are never filled with zero or interpolated.",
            color = V2Palette.subtle, fontSize = 10.sp)
    }
}
