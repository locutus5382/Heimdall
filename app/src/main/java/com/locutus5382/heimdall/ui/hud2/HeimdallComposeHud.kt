package com.locutus5382.heimdall.ui.hud2

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalConfiguration
import kotlin.math.roundToInt
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.locutus5382.heimdall.engine.*
import java.util.Locale

/** One production renderer for BOTH WindowManager and HUD Studio.
 * No new sensor polling, no animations and no mutable global chart arrays.
 * Based on PULSE's tiered Compose overlay approach, with Heimdall visuals.
 */
enum class Hud2Phase { READY, PREPARING, RECORDING, SAVING, FINISHED, NEEDS_ATTENTION }

/** An immutable view of one recorder, never a parallel live sampler. */
data class Hud2Snapshot(
    val sessionId: Long,
    val elapsedMs: Long,
    val persistedSamples: Long,
    val sample: DeviceSample?,
    val history: List<HudTelemetryHistory.Point> = emptyList(),
    val alert: HudSafetyAlert? = null,
    val phase: Hud2Phase = Hud2Phase.READY,
)

private object Ink {
    val cyan = Color(0xFF66D5ED)
    val amber = Color(0xFFF1B262)
    val coral = Color(0xFFFF7382)
    val white = Color(0xFFF5F7FA)
    val muted = Color(0xFFA2ADBB)
    val line = Color(0xFF3A414B)
    val panel = Color(0xFF181E27)
    val inner = Color(0xFF0F151C)
}

private fun number(value: Double?, decimals: Int = 0): String =
    if (value == null || !value.isFinite()) "—"
    else String.format(Locale.US, "%." + decimals + "f", value)

private fun time(ms: Long): String {
    val seconds = ms.coerceAtLeast(0L) / 1000L
    return String.format(Locale.US, "%02d:%02d", seconds / 60L, seconds % 60L)
}


private fun percent(value: Double?): String =
    value?.takeIf { it.isFinite() && it in 0.0..100.0 }
        ?.let { number(it) + "%" } ?: "—"

private fun temperature(value: Double?, battery: Boolean): String =
    value?.takeIf { it.isFinite() && it in (if (battery) -30.0..100.0 else -30.0..150.0) }
        ?.let { number(it, 1) + "°C" } ?: "—"

private fun clock(value: Long?): String =
    value?.takeIf { it > 0L }?.let { it.toString() + "MHz" } ?: "—"

private fun reading(item: HudMetric, sample: DeviceSample?): Pair<String, String> = when (item) {
    HudMetric.CPU_LOAD -> "CPU LOAD" to percent(sample?.cpuLoadPercent)
    HudMetric.GPU_LOAD -> "GPU LOAD" to percent(sample?.gpuLoadPercent)
    HudMetric.CPU_CLOCK -> "CPU CLOCK" to clock(sample?.cpuClockMHz)
    HudMetric.GPU_CLOCK -> "GPU CLOCK" to clock(sample?.gpuClockMHz)
    HudMetric.CPU_TEMP -> "CPU TEMP" to temperature(sample?.cpuTemperatureC, false)
    HudMetric.GPU_TEMP -> "GPU TEMP" to temperature(sample?.gpuTemperatureC, false)
    HudMetric.BATTERY -> "BATTERY" to (sample?.batteryLevelPercent
        ?.takeIf { it in 0..100 }?.let { it.toString() + "%" } ?: "—")
    HudMetric.BATTERY_TEMP -> "BAT TEMP" to temperature(sample?.batteryTemperatureC, true)
    HudMetric.BATTERY_CURRENT -> "BAT CURRENT" to (sample?.batteryCurrentUa
        ?.let { (it / 1000L).toString() + "mA" } ?: "—")
    HudMetric.FREE_MEMORY -> "FREE RAM" to (sample?.availableMemoryMiB
        ?.takeIf { it >= 0L }?.let { it.toString() + "MiB" } ?: "—")
    HudMetric.THERMAL_HEADROOM -> "HEADROOM" to number(
        sample?.thermalHeadroom?.takeIf { it.isFinite() && it in 0.0..10.0 }, 2)
    HudMetric.BATTERY_POWER -> "BAT DRAW" to batteryDischargeW(sample)
        ?.let { number(it, 1) + " W" }.orEmpty().ifEmpty { "—" }
}

/** Battery discharge only, never total system/game power. */
internal fun batteryDischargeW(s: DeviceSample?): Double? {
    if (s?.batteryPlugged == true) return null
    val current = s?.batteryRawCurrentUa ?: s?.batteryCurrentUa
    val voltage = s?.batteryRawVoltageMv ?: s?.batteryVoltageMv
    if (current == null || voltage == null || current >= 0L || voltage <= 0) return null
    val watts = -current.toDouble() * voltage.toDouble() / 1_000_000_000.0
    return watts.takeIf { it.isFinite() && it in 0.0..80.0 }
}

private fun slots(profile: HudProfile): List<HudMetric> =
    profile.selectedMetrics()

@Composable
fun HeimdallHud2(
    state: Hud2Snapshot,
    profile: HudProfile,
    onDrag: (Float, Float) -> Unit = { _, _ -> },
    onSettle: () -> Unit = {},
    onCycle: () -> Unit = {},
    onLock: () -> Unit = {},
    onPositionLock: () -> Unit = {},
    onStart: () -> Unit = {},
    onStop: () -> Unit = {},
    positionLocked: Boolean = false,
    demo: Boolean = false,
) {
    val p = profile.sanitized()
    val values = slots(p)
    // Overlay windows do not inherit an Activity's width constraints.
    // Always fit the available screen in portrait as well as landscape.
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val desiredWidth = when (p.layout) {
        HudLayout.PILL -> 270
        HudLayout.RIBBON -> 426
        HudLayout.CARD, HudLayout.SPINE -> 284
    }
    val width = (desiredWidth * p.scale).roundToInt()
        .coerceAtMost((screenWidthDp - 16).coerceAtLeast(180))
    Column(
        Modifier.width(width.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.verticalGradient(listOf(
                Ink.panel.copy(alpha = p.opacity),
                Color(0xFF090D13).copy(alpha = p.opacity),
            )))
            .border(1.dp, Brush.linearGradient(listOf(
                Ink.cyan.copy(alpha = .58f), Ink.line, Ink.line
            )), RoundedCornerShape(16.dp))
            .testTag("hud2-" + p.layout.token)
            .padding(9.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().then(if (p.locked || positionLocked) Modifier
                else Modifier.pointerInput(Unit) {
                    detectDragGestures(onDragEnd = onSettle, onDragCancel = onSettle) { change, drag ->
                        change.consume()
                        onDrag(drag.x, drag.y)
                    }
                }),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("HEIMDALL", color = Ink.white, fontSize = 11.sp,
                fontWeight = FontWeight.Bold, letterSpacing = .7.sp)
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                val recording = state.phase == Hud2Phase.RECORDING
                val phaseTint = if (recording) Ink.coral else if (
                    state.phase == Hud2Phase.READY || state.phase == Hud2Phase.FINISHED
                ) Ink.cyan else Ink.amber
                Box(Modifier.size(6.dp).background(phaseTint, RoundedCornerShape(5.dp)))
                Text(if (demo) "DEMO" else when(state.phase) {
                    Hud2Phase.READY, Hud2Phase.FINISHED -> "READY"
                    Hud2Phase.PREPARING -> "STARTING"
                    Hud2Phase.RECORDING -> "REC"
                    Hud2Phase.SAVING -> "SAVING"
                    Hud2Phase.NEEDS_ATTENTION -> "REVIEW"
                }, color = phaseTint,
                    fontSize = 10.sp, fontWeight = FontWeight.Bold)
                if (recording) Text(time(state.elapsedMs), color = Ink.white,
                    fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        when (p.layout) {
            HudLayout.PILL -> Row(Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween) {
                values.take(2).forEachIndexed { index, metric ->
                    HudValue(metric, state.sample,
                        if (index == 0) Ink.cyan else Ink.amber, false)
                }
            }
            HudLayout.RIBBON -> Row(Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween) {
                values.take(4).forEachIndexed { index, metric ->
                    HudValue(metric, state.sample,
                        if (index % 2 == 0) Ink.cyan else Ink.amber, false)
                }
            }
            HudLayout.CARD, HudLayout.SPINE -> {
                values.take(4).chunked(2).forEach { row ->
                    Row(Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        row.forEachIndexed { index, metric ->
                            Box(Modifier.weight(1f).clip(RoundedCornerShape(9.dp))
                                .background(Ink.inner.copy(alpha = p.opacity))
                                .padding(8.dp)) {
                                HudValue(metric, state.sample,
                                    if (index == 0) Ink.cyan else Ink.amber, true)
                            }
                        }
                    }
                }
                Text("CPU LOAD  /  RECORDED HISTORY",
                    color = Ink.muted, fontSize = 9.sp)
                HudHistory(state.history, p.opacity)
            }
        }

        state.alert?.let { alert ->
            Text(alert.shortLabel, color = Ink.coral, fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
        }
        if (p.locked) {
            Text("TOUCH-THROUGH  ·  USE 48DP UNLOCK CHIP", color = Ink.muted,
                fontSize = 9.sp, maxLines = 1)
        } else {
            // Dedicated touch row: larger tap targets and no competing footer label.
            Row(Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically) {
                when (state.phase) {
                    Hud2Phase.READY, Hud2Phase.FINISHED ->
                        Action("START", Ink.cyan, "Start recording", onStart, Modifier.weight(1.05f))
                    Hud2Phase.RECORDING ->
                        Action("STOP", Ink.coral, "Stop and save recording", onStop,
                            Modifier.weight(1.05f))
                    else -> Box(Modifier.weight(1.05f).heightIn(min = 36.dp),
                        contentAlignment = Alignment.Center) {
                        Text("BUSY", color = Ink.amber, fontSize = 9.sp)
                    }
                }
                Action("STYLE", Ink.cyan, "Change HUD style", onCycle, Modifier.weight(1f))
                Action(if (positionLocked) "UNPIN" else "PIN", Ink.amber,
                    if (positionLocked) "Unlock HUD position" else "Lock HUD position",
                    onPositionLock, Modifier.weight(.9f))
                Action("PASS", Ink.muted, "Lock touches; use separate unlock chip",
                    onLock, Modifier.weight(.9f))
            }
        }
    }
}

@Composable
private fun Action(
    label: String, color: Color, meaning: String, callback: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier
            .heightIn(min = 36.dp)
            .clip(shape)
            .background(color.copy(alpha = .12f))
            .border(1.dp, color.copy(alpha = .34f), shape)
            .clickable(onClick = callback)
            .semantics { contentDescription = meaning },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 9.sp, color = color, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun HudValue(item: HudMetric, sample: DeviceSample?, tint: Color, large: Boolean) {
    val (name, result) = reading(item, sample)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(name, fontSize = 9.sp, color = Ink.muted, maxLines = 1)
        Text(result, color = tint, fontWeight = FontWeight.Bold,
            fontSize = if (large) 19.sp else 14.sp, maxLines = 1,
            overflow = TextOverflow.Ellipsis)
    }
}

/** Genuine bounded samples. Discontinuities and missing readings stay gaps. */
@Composable
private fun HudHistory(history: List<HudTelemetryHistory.Point>, panelOpacity: Float) {
    val points = history.takeLast(60)
    Canvas(Modifier.fillMaxWidth().height(27.dp)
        .background(Ink.inner.copy(alpha = panelOpacity), RoundedCornerShape(6.dp))) {
        if (points.size < 2) return@Canvas
        val first = points.first().timeMs
        val span = (points.last().timeMs - first).coerceAtLeast(1L).toFloat()
        for (index in 1 until points.size) {
            val a = points[index - 1]
            val b = points[index]
            // These Point fields are defined in a different Gradle module;
            // Kotlin cannot smart-cast their public properties directly.
            val aLoad = a.cpuLoad
            val bLoad = b.cpuLoad
            if (aLoad == null || bLoad == null ||
                b.timeMs - a.timeMs > 5_000L) continue
            drawLine(Ink.cyan,
                Offset(((a.timeMs - first) / span).coerceIn(0f, 1f) * size.width,
                    size.height * (1f - (aLoad / 100.0).toFloat())),
                Offset(((b.timeMs - first) / span).coerceIn(0f, 1f) * size.width,
                    size.height * (1f - (bLoad / 100.0).toFloat())),
                strokeWidth = 1.7.dp.toPx(), cap = StrokeCap.Round)
        }
    }
}
