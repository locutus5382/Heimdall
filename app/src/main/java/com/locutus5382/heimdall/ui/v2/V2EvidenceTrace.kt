package com.locutus5382.heimdall.ui.v2

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.Slider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.locutus5382.heimdall.engine.duko.TimedSignalSummary
import com.locutus5382.heimdall.engine.duko.TimelinePoint
import kotlin.math.max
import kotlin.math.min

/** A drawn segment is permitted ONLY by the engine's original continuity flag. */
internal data class V2Trace(val signal: TimedSignalSummary, val color: Color)

/** The cursor selects an actually observed chart-bucket centre, never an
 * interpolated or fabricated reading between missing observations.
 */
internal fun nearestRecordedPoint(points: List<TimelinePoint>, requestedMs: Long): TimelinePoint? =
    points.asSequence().filter { it.value.isFinite() }
        .minWithOrNull(compareBy<TimelinePoint> {
            kotlin.math.abs(it.elapsedMs - requestedMs)
        }.thenBy { it.elapsedMs })

@Composable
internal fun V2RecordedTrace(
    title: String,
    traces: List<V2Trace>,
    fixedRange: ClosedFloatingPointRange<Double>? = null,
) {
    V2Surface {
        Text(title, color = V2Palette.cyan, fontWeight = FontWeight.Bold,
            fontSize = 12.sp)
        if (traces.isEmpty() || traces.none { it.signal.trace.isNotEmpty() }) {
            Text("Recorded trace unavailable. Missing does not mean zero.",
                color = V2Palette.muted, fontSize = 12.sp)
        } else {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(15.dp)) {
                traces.forEach { trace ->
                    Text("● " + trace.signal.label + " (" + trace.signal.unit + ")",
                        color = trace.color, fontSize = 10.sp)
                }
            }
            // Include the source extrema, not just downsampled chart-bucket
            // values, so marked peak/minimum observations fit on the axis.
            val supportedValues = traces.flatMap { candidate ->
                candidate.signal.trace.map { it.value } + listOfNotNull(
                    candidate.signal.minimum, candidate.signal.maximum
                )
            }.filter { it.isFinite() }
            val minValue = fixedRange?.start ?: supportedValues.minOrNull() ?: 0.0
            val maxValue = fixedRange?.endInclusive ?: supportedValues.maxOrNull() ?: 1.0
            val low = minValue.takeIf { it.isFinite() } ?: 0.0
            val high = maxValue.takeIf { it.isFinite() } ?: 1.0
            val span = max(0.01, high - low)
            val shownWindow = traces.first().signal.window
            var cursorFraction by rememberSaveable(
                title, shownWindow.startMs, shownWindow.endMs
            ) { mutableFloatStateOf(0f) }
            val cursorTime = shownWindow.startMs +
                (shownWindow.durationMs * cursorFraction.toDouble()).toLong()
            Canvas(Modifier.fillMaxWidth().height(160.dp)
                .background(V2Palette.background, RoundedCornerShape(8.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp)) {
                for (tick in 0..4) {
                    val yy = size.height * tick / 4f
                    drawLine(V2Palette.border, Offset(0f, yy),
                        Offset(size.width, yy), strokeWidth = 1.dp.toPx())
                }
                traces.forEach { trace ->
                    val points = trace.signal.trace
                    val window = trace.signal.window
                    val duration = window.durationMs.coerceAtLeast(1L)
                    fun position(t: Long, reading: Double): Offset {
                        val x = ((t - window.startMs).toDouble() /
                            duration.toDouble()).coerceIn(0.0, 1.0).toFloat() * size.width
                        val normalized = ((reading - low) / span).coerceIn(0.0, 1.0)
                        return Offset(x, size.height * (1f - normalized.toFloat()))
                    }
                    // Thin dashed reference from the actual session accumulator,
                    // not a re-averaged or fabricated chart-bucket estimate.
                    val mean = trace.signal.arithmeticMean
                        ?.takeIf { it.isFinite() && it in low..high }
                    if (mean != null) {
                        val meanY = size.height *
                            (1f - ((mean - low) / span).toFloat().coerceIn(0f, 1f))
                        drawLine(
                            color = trace.color.copy(alpha = 0.62f),
                            start = Offset(0f, meanY),
                            end = Offset(size.width, meanY),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(
                                6.dp.toPx(), 5.dp.toPx()
                            ))
                        )
                    }
                    // Continuous, thin traces are primary. Do not scatter
                    // dots over the signal or join any source-qualified gap.
                    points.forEachIndexed { index, point ->
                        if (!point.value.isFinite()) return@forEachIndexed
                        if (index > 0 && point.continuousFromPrevious) {
                            val previous = points[index - 1]
                            if (previous.value.isFinite() &&
                                point.elapsedMs > previous.elapsedMs) {
                                drawLine(trace.color,
                                    position(previous.elapsedMs, previous.value),
                                    position(point.elapsedMs, point.value),
                                    strokeWidth = 1.9.dp.toPx())
                            }
                        }
                    }
                    val nearest = nearestRecordedPoint(points, cursorTime)
                    if (nearest != null) {
                        drawCircle(trace.color, radius = 3.5.dp.toPx(),
                            center = position(nearest.elapsedMs, nearest.value))
                    }
                    // Extrema are actual recorded observations; they may not
                    // coincide with chart bucket averages. Rings never join
                    // disconnected spans or interpolate missing samples.
                    val rawExtrema = listOfNotNull(
                        trace.signal.minAtMs?.let { time ->
                            trace.signal.minimum?.takeIf { it.isFinite() }
                                ?.let { time to it }
                        },
                        trace.signal.maxAtMs?.let { time ->
                            trace.signal.maximum?.takeIf { it.isFinite() }
                                ?.let { time to it }
                        }
                    ).distinct()
                    rawExtrema.forEach { (time, value) ->
                        if (time in window.startMs..window.endMs) {
                            drawCircle(
                                color = trace.color,
                                radius = 4.8.dp.toPx(),
                                center = position(time, value),
                                style = Stroke(width = 1.8.dp.toPx())
                            )
                        }
                    }
                }
                val x = cursorFraction.coerceIn(0f, 1f) * size.width
                drawLine(V2Palette.text.copy(alpha = 0.75f),
                    Offset(x, 0f), Offset(x, size.height),
                    strokeWidth = 1.dp.toPx())
            }
            Text("INSPECT RECORDED READINGS  /  +" +
                formatV2Time(cursorTime - shownWindow.startMs),
                color = V2Palette.cyan, fontSize = 11.sp)
            Slider(value = cursorFraction, onValueChange = { cursorFraction = it },
                valueRange = 0f..1f, modifier = Modifier.fillMaxWidth())
            traces.forEach { trace ->
                val nearest = nearestRecordedPoint(trace.signal.trace, cursorTime)
                val label = if (nearest == null) "unavailable" else
                    formatV2Number(nearest.value) + " " + trace.signal.unit +
                    "  (observed bucket +" +
                    formatV2Time(nearest.elapsedMs - trace.signal.window.startMs) + ")"
                Text(trace.signal.label + "  " + label,
                    color = trace.color, fontSize = 11.sp)
            }
            Row(Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween) {
                Text("+00:00", color = V2Palette.subtle, fontSize = 10.sp)
                Text("+" + formatV2Time(shownWindow.durationMs),
                    color = V2Palette.subtle, fontSize = 10.sp)
            }
            Text("Recorded range " + formatV2Number(low) +
                "–" + formatV2Number(high) + "  •  gaps are not joined" +
                "  •  outlined rings mark actual minimum/maximum observations",
                color = V2Palette.muted, fontSize = 10.sp)
            if (traces.any { it.signal.arithmeticMean?.isFinite() == true }) {
                Text("Dashed horizontal lines show original arithmetic means; " +
                    "no line bridges missing samples.",
                    color = V2Palette.subtle, fontSize = 10.sp)
            }
            traces.forEach { trace ->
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
                    color = V2Palette.text, fontSize = 11.sp)
            }
        }
    }
}
