package com.locutus5382.heimdall.ui.hud2

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.locutus5382.heimdall.engine.HudFitPlan
import com.locutus5382.heimdall.engine.HudMetric
import java.util.concurrent.atomic.AtomicLong

internal data class PrecisionReadout(val metric: HudMetric, val label: String, val value: String, val tint: Color)

internal fun shortHudLabel(label: String): String = when (label) {
    "CPU LOAD" -> "CPU"; "GPU LOAD" -> "GPU"; "CPU CLOCK" -> "CPU CLK"
    "GPU CLOCK" -> "GPU CLK"; "FREE RAM" -> "RAM"; "BAT DRAW" -> "W"
    "BAT CURRENT" -> "BAT I"; "BATTERY" -> "BAT"; "BAT TEMP" -> "BAT T"
    "BUSY CORE" -> "CORE"; "HEADROOM" -> "HEAD"; else -> label
}

/** Comparable draw-dispatch counters, not frame timing or GPU measurements. */
internal object HudPrecisionDiagnostics {
    private val composeDraws = AtomicLong()
    private val composeNanos = AtomicLong()
    private val canvasDraws = AtomicLong()
    private val canvasNanos = AtomicLong()
    data class Snapshot(val composeDraws: Long, val composeNanos: Long,
        val canvasDraws: Long, val canvasNanos: Long)
    fun record(canvas: Boolean, nanos: Long) {
        if (canvas) { canvasDraws.incrementAndGet(); canvasNanos.addAndGet(nanos.coerceAtLeast(0)) }
        else { composeDraws.incrementAndGet(); composeNanos.addAndGet(nanos.coerceAtLeast(0)) }
    }
    fun snapshot() = Snapshot(composeDraws.get(), composeNanos.get(), canvasDraws.get(), canvasNanos.get())
}

/** Only locked metrics use this experimental draw path. No new Android window,
 * timers, bitmaps or sensors. Reuses paints; Compose invalidates on content change.
 * The accessibility description remains available as a single readout block. */
@Composable
internal fun PrecisionCanvasReadouts(items: List<PrecisionReadout>, fit: HudFitPlan,
    labels: Boolean, shadow: Boolean, demo: Boolean) {
    val labelPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        color = android.graphics.Color.rgb(162, 173, 187)
    } }
    val valuePaint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    } }
    val description = remember(items) { items.joinToString("; ") { it.label + " " + it.value } }
    val rowDp = (if (fit.table || fit.inline || !labels) 18f else 30f) * fit.fontScale
    Canvas(Modifier.fillMaxWidth().height((rowDp * fit.rows).dp)
        .semantics { contentDescription = description }) {
        val started = if (demo) 0L else System.nanoTime()
        val native = drawContext.canvas.nativeCanvas
        val cell = size.width / fit.columns
        val rowHeight = size.height / fit.rows.coerceAtLeast(1)
        fun text(paint: Paint, string: String, font: Float, x: Float, baseline: Float, maxWidth: Float,
            align: Paint.Align) {
            paint.textSize = (font * fit.fontScale).sp.toPx()
            val measured = paint.measureText(string)
            if (measured > maxWidth && measured > 0f)
                paint.textSize *= (maxWidth.coerceAtLeast(1f) / measured)
            paint.textAlign = align
            if (shadow) paint.setShadowLayer(2.dp.toPx(), 1.dp.toPx(), 1.dp.toPx(), android.graphics.Color.BLACK)
            else paint.clearShadowLayer()
            native.drawText(string, x, baseline, paint)
        }
        items.forEachIndexed { index, item ->
            val x = (index % fit.columns) * cell + 2.dp.toPx()
            val y = (index / fit.columns) * rowHeight
            val usable = (cell - 4.dp.toPx()).coerceAtLeast(1f)
            valuePaint.color = item.tint.toArgb()
            if (fit.table || fit.inline) {
                val baseline = y + rowHeight * .74f
                if (labels) text(labelPaint, if (fit.inline) shortHudLabel(item.label) else item.label,
                    9f, x, baseline, usable * .42f, Paint.Align.LEFT)
                text(valuePaint, item.value, 11f, x + usable, baseline,
                    usable * if (labels) .56f else 1f, Paint.Align.RIGHT)
            } else {
                if (labels) text(labelPaint, item.label, 8f, x, y + rowHeight * .34f, usable, Paint.Align.LEFT)
                text(valuePaint, item.value, 12f, x, y + rowHeight * .84f, usable, Paint.Align.LEFT)
            }
        }
        if (!demo) HudPrecisionDiagnostics.record(true, System.nanoTime() - started)
    }
}
