package com.locutus5382.heimdall.ui.hud2

import com.locutus5382.heimdall.engine.HudMetric

internal val hudMetricGroups = HudMetric.entries.groupBy { metric ->
    when {
        metric.coreIndex != null -> "Individual CPU cores"
        metric.policyId != null -> "CPU policy clocks & ceilings"
        metric in listOf(HudMetric.CPU_LOAD, HudMetric.CPU_CLOCK, HudMetric.BUSIEST_CORE,
            HudMetric.GPU_CLOCK, HudMetric.GPU_LOAD) -> "CPU & GPU"
        metric in listOf(HudMetric.CPU_TEMP, HudMetric.GPU_TEMP, HudMetric.BATTERY_TEMP,
            HudMetric.THERMAL_STATUS, HudMetric.THERMAL_HEADROOM) -> "Thermals"
        metric in listOf(HudMetric.FREE_MEMORY, HudMetric.CPU_PSI, HudMetric.MEMORY_PSI,
            HudMetric.MEMORY_FULL_PSI) -> "Memory & pressure"
        metric in listOf(HudMetric.ELAPSED, HudMetric.SAMPLE_COUNT) -> "Recording"
        else -> "Battery & electrical"
    }
}
