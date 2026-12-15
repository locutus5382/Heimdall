package com.locutus5382.heimdall.engine.duko

import java.util.Locale

/** Values of actual displayed buckets. No extrapolation across missing ends. */
fun traceEndpoints(metric: DukoMetric, window: DukoWindow, points: List<TimelinePoint>): String? {
    if (points.size < 2) return null
    val first = points.first()
    val last = points.last()
    val tolerance = minOf(window.durationMs / 4, maxOf(4000L,window.durationMs / 100))
    if (first.elapsedMs >= last.elapsedMs || first.elapsedMs - window.startMs !in 0L..tolerance ||
        window.endMs - last.elapsedMs !in 0L..tolerance ||
        !metric.accepts(first.value) || !metric.accepts(last.value)) return null
    val format = when (metric) {
        DukoMetric.CPU_CLOCK, DukoMetric.GPU_CLOCK -> "%.0f → %.0f"
        DukoMetric.BATTERY_DISCHARGE_POWER -> "%.2f → %.2f"
        else -> "%.1f → %.1f"
    }
    return String.format(Locale.US, format, first.value, last.value)
}
