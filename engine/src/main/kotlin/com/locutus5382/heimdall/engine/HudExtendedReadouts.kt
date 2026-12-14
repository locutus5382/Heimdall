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
        HudMetric.SAMPLE_COUNT -> "SAMPLES" to (persistedSamples?.takeIf { it >= 0 }?.toString() ?: "—")
        else -> {
            val id = metric.coreIndex
            if (id == null) metric.title to "—"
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
    PRESSURE("Pressure", listOf(HudMetric.CPU_LOAD, HudMetric.GPU_LOAD, HudMetric.BUSIEST_CORE,
        HudMetric.CPU_PSI, HudMetric.MEMORY_PSI, HudMetric.MEMORY_FULL_PSI, HudMetric.FREE_MEMORY, HudMetric.ELAPSED)),
    CORES("Eight cores", listOf(HudMetric.CORE_0, HudMetric.CORE_1, HudMetric.CORE_2, HudMetric.CORE_3,
        HudMetric.CORE_4, HudMetric.CORE_5, HudMetric.CORE_6, HudMetric.CORE_7));

    fun applyTo(profile: HudProfile): HudProfile = profile.copy(metrics = slots.toSet(),
        metricOrder = (slots + profile.metricOrder).distinct()).sanitized()
}
