package com.locutus5382.heimdall.ui.hud2

import com.locutus5382.heimdall.engine.*
import java.util.Locale
import com.locutus5382.heimdall.recording.FrameMonitor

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

private fun number(value: Double?, decimals: Int = 0): String =
    if (value == null || !value.isFinite()) "—"
    else String.format(Locale.US, "%." + decimals + "f", value)

internal fun time(ms: Long): String {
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

internal fun reading(item: HudMetric, state: Hud2Snapshot): Pair<String, String> {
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

internal fun Hud2Snapshot.frameLabel(session: Long, visible: Boolean, evidence: FrameEvidence): String? {
    if (!visible || phase != Hud2Phase.RECORDING || session != sessionId ||
        !FrameEvidenceValidator.validRate(evidence.fps)) return null
    val source = if (evidence.origin == FrameSourceType.CLUSTERTUNE) "CT" else "Display"
    return String.format(Locale.US,"%.1f FPS · %s",evidence.fps,source)
}

internal fun Hud2Snapshot.indicatorLabel(current: FrameMonitor.Indicator): String {
    if (phase != Hud2Phase.RECORDING || current.session != sessionId) return "FPS …"
    return current.evidence?.let { frameLabel(sessionId,true,it) } ?: current.text
}
