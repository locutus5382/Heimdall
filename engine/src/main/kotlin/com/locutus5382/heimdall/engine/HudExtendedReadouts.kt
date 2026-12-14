package com.locutus5382.heimdall.engine

import java.util.Locale

/** Shared readout for additional metrics: no sensor access and no guessed FPS. */
fun extendedHudReadout(metric: HudMetric, sample: DeviceSample?,
    elapsedMs: Long?, persistedSamples: Long?): HudReadout {
    fun pct(value: Double?): String = value?.takeIf { it.isFinite() && it in 0.0..100.0 }
        ?.let { String.format(Locale.US, "%.1f%%", it) } ?: "—"
    val (label, value) = when (metric) {
        HudMetric.CPU_PSI -> "CPU PSI" to pct(sample?.psiCpuSomeAvg10)
        HudMetric.MEMORY_PSI -> "MEM PSI" to pct(sample?.psiMemorySomeAvg10)
        HudMetric.MEMORY_FULL_PSI -> "MEM FULL" to pct(sample?.psiMemoryFullAvg10)
        HudMetric.BATTERY_VOLTAGE -> "BAT VOLT" to
            (sample?.batteryVoltageMv?.takeIf { it in 1..20_000 }
                ?.let { String.format(Locale.US, "%.2f V", it / 1000.0) } ?: "—")
        HudMetric.THERMAL_STATUS -> "THERMAL" to when (sample?.thermalStatus) {
            0 -> "NONE"; 1 -> "LIGHT"; 2 -> "MODERATE"; 3 -> "SEVERE"
            4 -> "CRITICAL"; 5 -> "EMERGENCY"; 6 -> "SHUTDOWN"; else -> "—"
        }
        HudMetric.ELAPSED -> "TIME" to (elapsedMs?.takeIf { it >= 0 }?.let {
            val s = it / 1000
            String.format(Locale.US, "%02d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
        } ?: "—")
        HudMetric.BATTERY_RUNTIME -> "EST TIME" to (estimatedBatteryMinutes(sample)?.let { minutes ->
            String.format(Locale.US, "~%dh %02dm", minutes / 60, minutes % 60)
        } ?: "—")
        HudMetric.SAMPLE_COUNT -> "SAMPLES" to (persistedSamples?.takeIf { it >= 0 }?.toString() ?: "—")
        else -> {
            val id = metric.coreIndex
            if (metric.policyId != null) policyHudReading(metric, sample)
            else if (id == null) metric.title to "—"
            else "CORE $id" to pct(sample?.cpuCoreLoadPercent?.get(id))
        }
    }
    return HudReadout(metric, label, value, null)
}

enum class HudMetricPreset(val title: String, private val slots: List<HudMetric>) {
    GAMING("Gaming", listOf(HudMetric.CPU_LOAD, HudMetric.GPU_LOAD, HudMetric.BUSIEST_CORE,
        HudMetric.CPU_CLOCK, HudMetric.GPU_CLOCK, HudMetric.CPU_TEMP, HudMetric.BATTERY_POWER, HudMetric.FREE_MEMORY)),
    THERMAL("Thermal", listOf(HudMetric.CPU_TEMP, HudMetric.GPU_TEMP, HudMetric.BATTERY_TEMP,
        HudMetric.THERMAL_STATUS, HudMetric.THERMAL_HEADROOM, HudMetric.CPU_CLOCK, HudMetric.GPU_CLOCK, HudMetric.BATTERY_POWER)),
    BATTERY("Battery", listOf(HudMetric.BATTERY, HudMetric.BATTERY_POWER,
        HudMetric.BATTERY_TEMP, HudMetric.BATTERY_CURRENT, HudMetric.BATTERY_VOLTAGE,
        HudMetric.BATTERY_RUNTIME, HudMetric.ELAPSED, HudMetric.GPU_LOAD)),
    PRESSURE("Pressure", listOf(HudMetric.CPU_LOAD, HudMetric.GPU_LOAD, HudMetric.BUSIEST_CORE,
        HudMetric.CPU_PSI, HudMetric.MEMORY_PSI, HudMetric.MEMORY_FULL_PSI, HudMetric.FREE_MEMORY, HudMetric.ELAPSED)),
    CORES("Eight cores", listOf(HudMetric.CORE_0, HudMetric.CORE_1, HudMetric.CORE_2, HudMetric.CORE_3,
        HudMetric.CORE_4, HudMetric.CORE_5, HudMetric.CORE_6, HudMetric.CORE_7));

    fun applyTo(profile: HudProfile): HudProfile = profile.copy(metrics = slots.toSet(),
        customMetrics = profile.customMetrics ?: profile.selectedMetrics(),
        metricOrder = (slots + profile.metricOrder).distinct()).sanitized()
}

/** The policy ID stays fixed even if the device temporarily stops reporting it. */
private fun policyHudReading(metric: HudMetric, sample: DeviceSample?): Pair<String, String> {
    val id = requireNotNull(metric.policyId)
    val label = "P" + id.removePrefix("policy")
    fun mhz(v: Long?) = v?.takeIf { it in 1L..10_000L }?.let { "$it MHz" } ?: "—"
    val cap = sample?.cpuPolicyLimitsMHz?.get(id)
    return when {
        metric.token.endsWith("_clock") -> "$label CLK" to mhz(sample?.cpuPolicyClocksMHz?.get(id))
        metric.token.endsWith("_cap") -> "$label MAX" to mhz(cap)
        else -> {
            val max = sample?.cpuPolicyHardwareMaxMHz?.get(id)
            "$label CAP" to (if (max != null && cap != null && max in 1L..10_000L && cap in 1L..max)
                String.format(Locale.US, "%.0f%%", (max - cap) * 100.0 / max) else "—")
        }
    }
}

/** Instantaneous charge/current estimate, not a prediction of gameplay duration.
 * Only accepted discharge current, explicit unplugged/discharging state and
 * plausible remaining charge are eligible. No rated-capacity assumptions. */
fun estimatedBatteryMinutes(sample: DeviceSample?): Long? {
    if (sample == null || sample.batteryPlugged != false || sample.batteryStatus != 3) return null
    val current = sample.batteryCurrentUa ?: return null
    val charge = sample.batteryChargeCounterUah ?: return null
    if (current !in -15_000_000L..-100_000L || charge !in 1L..30_000_000L) return null
    val minutes = charge.toDouble() * 60.0 / -current.toDouble()
    return minutes.takeIf { it.isFinite() && it in 0.0..2880.0 }?.toLong()
}

enum class HudDensity(val title: String, val metrics: List<HudMetric>?) {
    MINIMAL("Minimal", listOf(HudMetric.CPU_LOAD, HudMetric.GPU_LOAD, HudMetric.BATTERY_POWER)),
    STANDARD("Standard", listOf(HudMetric.CPU_LOAD, HudMetric.GPU_LOAD, HudMetric.CPU_TEMP,
        HudMetric.GPU_TEMP, HudMetric.BATTERY_POWER, HudMetric.FREE_MEMORY)),
    FULL("Full", HudMetric.defaultOrder),
    CUSTOM("Custom", null);
    fun applyTo(profile: HudProfile): HudProfile {
        val fields = metrics ?: return profile
        return profile.copy(metrics = fields.toSet(), metricOrder = (fields + profile.metricOrder).distinct()).sanitized()
    }
    companion object {
        fun of(profile: HudProfile): HudDensity {
            val selected = profile.selectedMetrics()
            return entries.firstOrNull { it.metrics == selected } ?: CUSTOM
        }
    }
}
