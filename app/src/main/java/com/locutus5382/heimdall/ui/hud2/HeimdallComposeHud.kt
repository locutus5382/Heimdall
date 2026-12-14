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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalConfiguration
import kotlin.math.roundToInt
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.Stroke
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
    val intervalMs: Long = 2_000L,
)

private object Ink {
    val cyan = Color(0xFF66D5ED)
    val amber = Color(0xFFF1B262)
    val violet = Color(0xFFBD9BFF)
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

private fun reading(item: HudMetric, state: Hud2Snapshot): Pair<String, String> {
    val sample = state.sample
    return when (item) {
    HudMetric.CPU_LOAD -> "CPU LOAD" to percent(sample?.cpuLoadPercent)
    HudMetric.BUSIEST_CORE -> "BUSY CORE" to (
        sample?.busiestObservedCore()?.let { (id, value) ->
            "C" + id + " " + percent(value)
        } ?: "—")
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
    else -> extendedHudReadout(item, sample,
        state.elapsedMs.takeIf { state.phase == Hud2Phase.RECORDING },
        state.persistedSamples.takeIf { state.phase == Hud2Phase.RECORDING })
        .let { it.label to it.value }
    }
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

private fun metricTint(item: HudMetric, profile: HudProfile): Color = if (!profile.categoryColors) Ink.white else when (item) {
    HudMetric.GPU_LOAD, HudMetric.GPU_CLOCK, HudMetric.FREE_MEMORY,
    HudMetric.MEMORY_PSI, HudMetric.MEMORY_FULL_PSI -> Ink.violet
    HudMetric.CPU_TEMP, HudMetric.GPU_TEMP, HudMetric.BATTERY_TEMP, HudMetric.THERMAL_HEADROOM, HudMetric.THERMAL_STATUS -> Ink.amber
    HudMetric.CPU_LOAD, HudMetric.CPU_CLOCK, HudMetric.BUSIEST_CORE -> Ink.cyan
    else -> if (item.coreIndex != null || item == HudMetric.CPU_PSI) Ink.cyan else Ink.white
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
    onMinimize: () -> Unit = {},
    onRestore: () -> Unit = {},
    minimized: Boolean = false,
    positionLocked: Boolean = false,
    demo: Boolean = false,
) {
    val p = remember(profile) { profile.sanitized() }
    if (minimized) {
        MinimizedHudDock(state, p, onDrag, onSettle, onRestore,
            positionLocked = positionLocked)
        return
    }
    val values = remember(p) { slots(p) }
    // Overlay windows do not inherit an Activity's width constraints.
    // Always fit the available screen in portrait as well as landscape.
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val desiredWidth = when (p.layout) {
        HudLayout.PILL -> 400
        HudLayout.RIBBON -> 640
        HudLayout.CARD, HudLayout.SPINE -> 225
    }
    val width = (desiredWidth * p.scale).roundToInt()
        .coerceAtMost((screenWidthDp - 16).coerceAtLeast(180))
    Column(
        Modifier.width(width.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(Ink.inner.copy(alpha = p.opacity))
            .border(1.dp, Ink.line.copy(alpha = 0.60f), RoundedCornerShape(7.dp))
            .testTag("hud2-" + p.layout.token)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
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
            Text("HEIMDALL", color = Ink.white, fontSize = (9f * p.textScale).sp,
                fontWeight = FontWeight.Medium)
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
                    fontSize = (9f * p.textScale).sp, fontWeight = FontWeight.Bold)
                if (recording) Text(time(state.elapsedMs), color = Ink.white,
                    fontSize = (10f * p.textScale).sp, fontWeight = FontWeight.SemiBold)
            }
        }
        // Information density is the primary goal: eight actual slots in every
        // approved layout, without decorative charts or oversized cards.
        when (p.layout) {
            HudLayout.PILL -> values.chunked(4).forEach { group ->
                Row(Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    group.forEach { metric ->
                        Box(Modifier.weight(1f)) {
                            HudValue(metric, state, metricTint(metric, p),
                                false, p.textScale, p.showLabels)
                        }
                    }
                    repeat(4 - group.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            HudLayout.RIBBON -> values.chunked(if (width >= 590 && p.textScale <= 1.05f) 8 else 4).forEach { group ->
                Row(Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    group.forEach { metric ->
                        Box(Modifier.weight(1f)) {
                            HudValue(metric, state, metricTint(metric, p),
                                false, p.textScale, p.showLabels)
                        }
                    }
                    repeat((if (width >= 590 && p.textScale <= 1.05f) 8 else 4) - group.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            HudLayout.CARD, HudLayout.SPINE -> values.forEach { metric ->
                val (name, value) = remember(metric, state.sample, state.elapsedMs.takeIf { metric == HudMetric.ELAPSED },
                    state.persistedSamples.takeIf { metric == HudMetric.SAMPLE_COUNT }, state.phase) { reading(metric, state) }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (p.showLabels) Text(name, color = Ink.muted, fontSize = (8f * p.textScale).sp,
                        modifier = Modifier.weight(1f), maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                    if (!p.showLabels) Spacer(Modifier.weight(1f))
                    Text(value, color = metricTint(metric, p), fontWeight = FontWeight.SemiBold,
                        fontSize = (10f * p.textScale).sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                }
                Box(Modifier.fillMaxWidth().height(0.5.dp)
                    .background(Ink.line.copy(alpha = .35f)))
            }
        }

        if (p.showGraph && state.history.size >= 2) HudHistory(state.history, p.opacity, state.intervalMs)
        state.alert?.let { alert ->
            Text(alert.shortLabel, color = Ink.coral, fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
        }
        if (p.locked) {
            // The separate 48dp unlock chip stays available. No extra
            // locked-HUD footer that consumes game screen space.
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
                Action(if (positionLocked) "UNPIN" else "PIN", Ink.amber,
                    if (positionLocked) "Unlock HUD position" else "Lock HUD position",
                    onPositionLock, Modifier.weight(.9f))
                Action("⌄", Ink.cyan, "Minimize Heimdall HUD to edge dock",
                    onMinimize, Modifier.weight(.6f))
                // An icon-only touch-lock action is less ambiguous than
                // "PASS": it passes gameplay taps through the main HUD.
                // The independent 48dp unlock chip remains touchable.
                Action("", Ink.muted, "Lock touches; use separate unlock chip",
                    onLock, Modifier.weight(.65f), touchLockIcon = true)
            }
        }
    }
}

/**
 * A one-row restore control. This is the same WindowManager-owned HUD,
 * not another always-on-top window or telemetry observer.
 */
@Composable
private fun MinimizedHudDock(
    state: Hud2Snapshot,
    profile: HudProfile,
    onDrag: (Float, Float) -> Unit,
    onSettle: () -> Unit,
    onRestore: () -> Unit,
    positionLocked: Boolean,
) {
    val statusText = when (state.phase) {
        Hud2Phase.RECORDING -> "REC " + time(state.elapsedMs)
        Hud2Phase.READY, Hud2Phase.FINISHED -> "READY"
        Hud2Phase.PREPARING -> "STARTING"
        Hud2Phase.SAVING -> "SAVING"
        Hud2Phase.NEEDS_ATTENTION -> "REVIEW"
    }
    val tint = when (state.phase) {
        Hud2Phase.RECORDING -> Ink.coral
        Hud2Phase.READY, Hud2Phase.FINISHED -> Ink.cyan
        else -> Ink.amber
    }
    Row(
        Modifier.widthIn(min = 142.dp, max = 194.dp)
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Ink.inner.copy(alpha = profile.opacity.coerceAtLeast(.70f)))
            .border(1.dp, tint.copy(alpha = .65f), RoundedCornerShape(10.dp))
            .testTag("hud2-minimized")
            .padding(start = 4.dp, end = 3.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        // A narrow handle moves the dock without fighting its expand action.
        Box(Modifier.width(31.dp).heightIn(min = 40.dp)
            .then(if (profile.locked || positionLocked) Modifier
                else Modifier.pointerInput(Unit) {
                    detectDragGestures(
                        onDragEnd = onSettle,
                        onDragCancel = onSettle,
                    ) { change, drag ->
                        change.consume()
                        onDrag(drag.x, drag.y)
                    }
                }),
            contentAlignment = Alignment.Center
        ) {
            Text("⠿", color = Ink.muted, fontSize = 21.sp)
        }
        Box(Modifier.size(6.dp)
            .background(tint, RoundedCornerShape(4.dp)))
        Text(statusText,
            modifier = Modifier.weight(1f),
            color = Ink.white, fontWeight = FontWeight.SemiBold,
            fontSize = (10f * profile.textScale).sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Box(Modifier.size(42.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(tint.copy(alpha = .12f))
            .border(1.dp, tint.copy(alpha = .30f), RoundedCornerShape(8.dp))
            .clickable(onClick = onRestore)
            .semantics { contentDescription = "Expand Heimdall HUD" },
            contentAlignment = Alignment.Center,
        ) {
            Text("⤢", color = tint, fontSize = 18.sp,
                fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun Action(
    label: String, color: Color, meaning: String, callback: () -> Unit,
    modifier: Modifier = Modifier, touchLockIcon: Boolean = false,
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
        if (touchLockIcon) TouchLockIcon(color)
        else Text(label, fontSize = 9.sp, color = color,
            fontWeight = FontWeight.Bold, maxLines = 1,
            overflow = TextOverflow.Ellipsis)
    }
}

/** Drawn locally to avoid extra icon-pack assets or renderer dependencies.
 * Descriptive accessibility semantics remain on the parent clickable action.
 */
@Composable
private fun TouchLockIcon(tint: Color) {
    Canvas(Modifier.size(20.dp)) {
        val thickness = 1.7.dp.toPx()
        drawArc(
            color = tint, startAngle = 180f, sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(size.width * .31f, size.height * .08f),
            size = Size(size.width * .38f, size.height * .59f),
            style = Stroke(width = thickness, cap = StrokeCap.Round),
        )
        drawRoundRect(
            color = tint,
            topLeft = Offset(size.width * .22f, size.height * .43f),
            size = Size(size.width * .56f, size.height * .49f),
            cornerRadius = CornerRadius(2.dp.toPx()),
            style = Stroke(width = thickness),
        )
        drawCircle(
            color = tint, radius = 1.4.dp.toPx(),
            center = Offset(size.width * .5f, size.height * .66f),
        )
    }
}

@Composable
private fun HudValue(item: HudMetric, state: Hud2Snapshot, tint: Color,
    large: Boolean, fontScale: Float = 1f, showLabels: Boolean = true) {
    val (name, result) = remember(item, state.sample, state.elapsedMs.takeIf { item == HudMetric.ELAPSED },
        state.persistedSamples.takeIf { item == HudMetric.SAMPLE_COUNT }, state.phase) { reading(item, state) }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (showLabels) Text(name, fontSize = (8f * fontScale).sp, color = Ink.muted, maxLines = 1)
        Text(result, color = tint, fontWeight = FontWeight.SemiBold,
            fontSize = ((if (large) 16f else 12f) * fontScale).sp, maxLines = 1,
            overflow = TextOverflow.Ellipsis)
    }
}

/** Genuine bounded samples. Discontinuities and missing readings stay gaps. */
@Composable
private fun HudHistory(history: List<HudTelemetryHistory.Point>, panelOpacity: Float, intervalMs: Long) {
    val points = remember(history) { history.takeLast(60) }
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
                b.timeMs - a.timeMs > RecordingCadence.readingFreshnessMs(intervalMs)) continue
            drawLine(Ink.cyan,
                Offset(((a.timeMs - first) / span).coerceIn(0f, 1f) * size.width,
                    size.height * (1f - (aLoad / 100.0).toFloat())),
                Offset(((b.timeMs - first) / span).coerceIn(0f, 1f) * size.width,
                    size.height * (1f - (bLoad / 100.0).toFloat())),
                strokeWidth = 1.7.dp.toPx(), cap = StrokeCap.Round)
        }
    }
}
