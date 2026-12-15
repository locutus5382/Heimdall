package com.locutus5382.heimdall.ui.hud2

import android.os.SystemClock
import androidx.compose.runtime.*
import kotlinx.coroutines.delay
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalConfiguration
import kotlin.math.roundToInt
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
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
 * No new sensor polling, only the dock indicator ticks independently.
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
    val startedElapsedMs: Long? = null,
)

internal object Ink {
    val cyan = Color(0xFF62E4FF)
    val amber = Color(0xFFFFD65A)
    val violet = Color(0xFFB5ACFF)
    val coral = Color(0xFFFF6578)
    val white = Color(0xFFF5F7FA)
    val muted = Color(0xFFE0E2E7)
    val line = Color(0xFF3A414B)
    val panel = Color(0xFF193C79)
    val inner = Color(0xFF080E1B)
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
    HudMetric.GPU_LOAD, HudMetric.GPU_CLOCK -> Ink.violet
    HudMetric.FREE_MEMORY, HudMetric.MEMORY_PSI, HudMetric.MEMORY_FULL_PSI -> Color(0xFFCAB2FF)
    HudMetric.BATTERY_POWER, HudMetric.BATTERY_CURRENT, HudMetric.BATTERY_VOLTAGE,
    HudMetric.BATTERY, HudMetric.BATTERY_RUNTIME -> Color(0xFF7DE4C2)
    HudMetric.CPU_TEMP, HudMetric.GPU_TEMP, HudMetric.BATTERY_TEMP, HudMetric.THERMAL_HEADROOM, HudMetric.THERMAL_STATUS -> Ink.amber
    HudMetric.CPU_LOAD, HudMetric.CPU_CLOCK, HudMetric.BUSIEST_CORE -> Ink.cyan
    else -> if (item.coreIndex != null || item.policyId != null || item == HudMetric.CPU_PSI) Ink.cyan else Ink.white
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
    windowOpacity: Float = 1f,
    onProfileChange: (HudProfile) -> Unit = {},
    onHide: (() -> Unit)? = null,
) {
    val p = remember(profile) { profile.sanitized() }
    if (minimized) {
        MinimizedHudDock(state, p, onDrag, onSettle, onRestore,
            positionLocked = positionLocked)
        return
    }
    val panelAlpha = com.locutus5382.heimdall.engine.hudPanelPaintAlpha(p.opacity, windowOpacity)
    val values = remember(p) { slots(p) }
    val configuration = LocalConfiguration.current
    val systemFontScale = LocalDensity.current.fontScale
    val fit = remember(p, values, configuration.screenWidthDp, configuration.screenHeightDp, systemFontScale) {
        HudPrecisionFit.plan(p, values, configuration.screenWidthDp,
            configuration.screenHeightDp, systemFontScale)
    }
    var drawer by remember(p.locked) { mutableStateOf(false) }
    // A compact locked ribbon shares the status row. Fall back to the full renderer
    // when the user's type size, graph or field count needs more space.
    val frame = if (!demo && state.phase == Hud2Phase.RECORDING &&
        com.locutus5382.heimdall.ui.v2.fpsEnabled())
        com.locutus5382.heimdall.recording.FrameMonitor.live.collectAsState().value else null
    val frameText = frame?.takeIf { !demo && it.show && it.session == state.sessionId &&
        state.phase == Hud2Phase.RECORDING }?.let { "${it.value.fps.roundToInt()} FPS · " +
            if (it.value.origin == com.locutus5382.heimdall.engine.FrameSourceType.CLUSTERTUNE) "CT" else "Display" }
    val ribbonStatus = ((if (frameText == null) 92 else 236) * systemFontScale * p.textScale).roundToInt().coerceAtLeast(64)
    if (fit.inline && fit.rows == 1 && !p.showGraph && !p.canvasReadouts &&
        state.phase in listOf(Hud2Phase.READY, Hud2Phase.FINISHED, Hud2Phase.RECORDING) &&
        fit.widthDp + ribbonStatus <= configuration.screenWidthDp - 16 &&
        state.alert == null) {
        Row(Modifier.width((fit.widthDp + ribbonStatus).dp)
            .background(Ink.inner.copy(alpha = panelAlpha), RoundedCornerShape(10.dp))
            .testTag("hud2-" + p.layout.token).padding(horizontal = 8.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            val rec = state.phase == Hud2Phase.RECORDING
            Text(when {
                demo -> "DEMO"
                rec && HudMetric.ELAPSED !in values -> "● " + time(state.elapsedMs)
                rec -> "● REC"
                else -> "LIVE"
            }, color = if (rec) Ink.coral else Ink.cyan, fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace, fontSize = (10 * fit.fontScale).sp, maxLines = 1)
            if (frameText != null) Text(frameText,color=Ink.cyan,fontSize=(10 * fit.fontScale).sp,maxLines=1)
            values.forEach { metric ->
                val (label, value) = reading(metric, state)
                Box(Modifier.weight(1f)) {
                    PrecisionHudValue(PrecisionReadout(metric, label, value, metricTint(metric, p)),
                        fit, p.showLabels, TextStyle(shadow = if (p.textShadow)
                            Shadow(Color.Black, Offset(1.5f, 1.5f), 4f) else null))
                }
            }
        }
        return
    }
    val width = if (p.locked) fit.widthDp else fit.widthDp.coerceAtLeast(
        minOf(if (drawer) 300 else 248, (configuration.screenWidthDp - 16).coerceAtLeast(1)))
    val compact = p.locked && p.compactLocked
    val textStyle = remember(p.textShadow) {
        TextStyle(shadow = if (p.textShadow) Shadow(Color.Black, Offset(1.5f, 1.5f), 4f) else null)
    }
    Column(
        Modifier.width(width.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(Ink.inner.copy(alpha = panelAlpha))
            .testTag("hud2-" + p.layout.token)
            .padding(horizontal = if (compact) 5.dp else 8.dp, vertical = if (compact) 3.dp else 4.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 3.dp),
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
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)) {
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
                    fontSize = (9f * fit.fontScale).sp, fontWeight = FontWeight.Bold, style = textStyle)
                if (recording && (drawer || HudMetric.ELAPSED !in values)) Text(time(state.elapsedMs), color = Ink.white,
                    fontSize = (10f * fit.fontScale).sp, fontWeight = FontWeight.SemiBold,
                    style = textStyle, fontFamily = FontFamily.Monospace)
            }
            if (!p.locked) {
                when (state.phase) {
                    Hud2Phase.READY, Hud2Phase.FINISHED ->
                        Action("RECORD", Ink.cyan, "Start recording", onStart)
                    Hud2Phase.RECORDING ->
                        Action("STOP", Ink.coral, "Stop and save recording", onStop)
                    else -> Unit
                }
                Action(if (drawer) "×" else "", Ink.cyan,
                    if (drawer) "Close metrics" else "Choose metrics",
                    { drawer = !drawer }, sliders = !drawer)
                Action("", Ink.white, "Lock touches; use separate unlock chip", onLock, touchLockIcon = true)
                Action("›", Ink.white, "Minimize Heimdall HUD to edge dock", onMinimize)
            }
        }
        if (frameText != null) Text(frameText, color = Ink.cyan, fontSize = (10 * fit.fontScale).sp)
        if (drawer) {
            MetricDrawer(p, positionLocked, onPositionLock, onProfileChange, onHide)
        } else {
            // The experimental Canvas paints readouts only. Window ownership, status,
            // controls, graphs and unlock chip still use the same Compose host.
            val readouts = remember(values, p.categoryColors, state.sample,
                state.elapsedMs.takeIf { HudMetric.ELAPSED in values },
                state.persistedSamples.takeIf { HudMetric.SAMPLE_COUNT in values }, state.phase) {
                values.map { metric ->
                    val (name, value) = reading(metric, state)
                    PrecisionReadout(metric, name, value, metricTint(metric, p))
                }
            }
            if (p.canvasReadouts && p.locked) {
                PrecisionCanvasReadouts(readouts, fit, p.showLabels, p.textShadow, demo)
            } else {
                Column(Modifier.fillMaxWidth().drawWithContent {
                    if (demo) drawContent()
                    else {
                        val started = System.nanoTime()
                        drawContent()
                        HudPrecisionDiagnostics.record(false, System.nanoTime() - started)
                    }
                }, verticalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 3.dp)) {
                    if (fit.table) {
                        readouts.forEach { item ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                if (p.showLabels) Text(item.label, color = Ink.muted,
                                    fontSize = (10f * fit.fontScale).sp, style = textStyle,
                                    modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(item.value, color = item.tint, fontWeight = FontWeight.SemiBold,
                                    fontFamily = FontFamily.Monospace, textAlign = TextAlign.End,
                                    style = textStyle, modifier = Modifier.weight(1.05f),
                                    fontSize = (11f * fit.fontScale).sp, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis)
                            }
                        }
                    } else {
                        val columns = fit.columns
                        readouts.chunked(columns).forEach { group ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                group.forEach { item ->
                                    Box(Modifier.weight(1f)) {
                                        PrecisionHudValue(item, fit, p.showLabels, textStyle)
                                    }
                                }
                                repeat(columns - group.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }

            if (p.showGraph && state.history.size >= 2) HudHistory(state.history, panelAlpha, state.intervalMs)
            state.alert?.let { alert ->
                Text(alert.shortLabel, color = Ink.coral, fontSize = (10f * fit.fontScale).sp, style = textStyle,
                    fontWeight = FontWeight.SemiBold, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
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
    val recording = state.phase == Hud2Phase.RECORDING
    var bright by remember { mutableStateOf(true) }
    var now by remember { mutableStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(recording, state.sessionId) {
        bright = true
        while (recording) {
            now = SystemClock.elapsedRealtime()
            delay(600L)
            bright = !bright
        }
    }
    val statusText = when (state.phase) {
        Hud2Phase.RECORDING -> time(state.startedElapsedMs?.let { now - it } ?: state.elapsedMs)
        Hud2Phase.READY, Hud2Phase.FINISHED -> "READY"
        Hud2Phase.PREPARING -> "STARTING"
        Hud2Phase.SAVING -> "SAVING"
        Hud2Phase.NEEDS_ATTENTION -> "REVIEW"
    }
    val tint = if (recording) Ink.coral else Ink.cyan
    val shape = RoundedCornerShape(14.dp)
    Row(Modifier.heightIn(min = 30.dp).clip(shape)
        .background(Ink.inner.copy(alpha = profile.opacity.coerceAtLeast(.70f)))
        .testTag("hud2-minimized")
        .then(if (profile.locked || positionLocked) Modifier else Modifier.pointerInput(Unit) {
            detectDragGestures(onDragEnd = onSettle, onDragCancel = onSettle) { change, drag ->
                change.consume()
                onDrag(drag.x, drag.y)
            }
        })
        .clickable(onClick = onRestore)
        .semantics { contentDescription = "Expand Heimdall HUD" }
        .padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        if (recording) Box(Modifier.size(8.dp).background(
            tint.copy(alpha = if (bright) 1f else .3f), RoundedCornerShape(4.dp)))
        Text(statusText, color = Ink.white, fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace, fontSize = (12f * profile.textScale).sp, maxLines = 1)
    }
}

@Composable
private fun Action(
    label: String, color: Color, meaning: String, callback: () -> Unit,
    touchLockIcon: Boolean = false, sliders: Boolean = false,
) {
    Box(Modifier.size(32.dp).clip(RoundedCornerShape(16.dp))
        .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = callback)
        .semantics { contentDescription = meaning }, contentAlignment = Alignment.Center) {
        if (label == "RECORD" || label == "STOP") Canvas(Modifier.size(24.dp)) {
            drawCircle(color.copy(alpha = .18f))
            if (label == "RECORD") drawCircle(color, radius = 5.dp.toPx())
            else drawRoundRect(color, Offset(7.dp.toPx(), 7.dp.toPx()),
                Size(10.dp.toPx(), 10.dp.toPx()), CornerRadius(2.dp.toPx()))
        }
        else if (touchLockIcon) TouchLockIcon(color)
        else if (sliders) Canvas(Modifier.size(15.dp)) {
            for (i in 1..3) {
                val y = size.height * i / 4f
                drawLine(color, Offset(0f, y), Offset(size.width, y), 1.5.dp.toPx())
                drawCircle(color, 2.5.dp.toPx(), Offset(size.width * (if (i == 2) .7f else .3f), y))
            }
        } else Text(label, fontSize = if (label == "›") 21.sp else 17.sp,
            color = Ink.white,
            fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Drawn locally to avoid extra icon-pack assets or renderer dependencies.
 * Descriptive accessibility semantics remain on the parent clickable action.
 */
@Composable
private fun TouchLockIcon(tint: Color) {
    Canvas(Modifier.size(16.dp)) {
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
private fun PrecisionHudValue(item: PrecisionReadout, fit: HudFitPlan,
    labels: Boolean, textStyle: TextStyle) {
    val size = (12f * fit.fontScale).sp
    if (fit.inline) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (labels) Text(shortHudLabel(item.label), fontSize = (9f * fit.fontScale).sp,
                style = textStyle, color = Ink.muted, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(.85f))
            Text(item.value, color = item.tint, fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace, fontSize = size, style = textStyle,
                textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1.4f))
        }
    } else {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            if (labels) Text(item.label, fontSize = (8f * fit.fontScale).sp, style = textStyle,
                color = Ink.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(item.value, color = item.tint, fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace, fontSize = size, style = textStyle,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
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
