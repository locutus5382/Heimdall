package com.locutus5382.heimdall.engine.duko

import java.util.Locale
import kotlin.math.abs

fun matchedWindows(a: DukoWindow, b: DukoWindow): Pair<DukoWindow,DukoWindow> {
    val length = minOf(a.durationMs, b.durationMs)
    return DukoWindow(a.startMs, a.startMs + length) to DukoWindow(b.startMs, b.startMs + length)
}

data class AbPrintChart(val metric: DukoMetric, val a: List<TimelinePoint>, val b: List<TimelinePoint>)

data class PrintPolls(val summary: String, val values: List<Pair<Long,Double>>, val durationMs: Long = 0L) {
    val axisEndMs get() = maxOf(durationMs, values.lastOrNull()?.first ?: 0L)
}

data class AbPrintData(val report: DukoComparisonReport, val a: DukoWindow, val b: DukoWindow,
    val linked: List<String> = emptyList(), val includeSetup: Boolean = false, val charts: List<AbPrintChart> = emptyList(), val pages: Int = 2, val matched: Boolean = false,
    val polls: List<PrintPolls?> = emptyList()) {
    val rows get() = listOf(DukoMetric.CPU_TEMPERATURE, DukoMetric.GPU_TEMPERATURE,
        DukoMetric.BATTERY_TEMPERATURE, DukoMetric.CPU_LOAD, DukoMetric.GPU_LOAD, DukoMetric.CPU_CLOCK,
        DukoMetric.GPU_CLOCK, DukoMetric.AVAILABLE_RAM, DukoMetric.BATTERY_DISCHARGE_POWER,
        DukoMetric.BATTERY_CURRENT, DukoMetric.BATTERY_VOLTAGE, DukoMetric.BATTERY_LEVEL)
        .mapNotNull { report.metrics[it] }

    fun findings(): List<String> = buildList {
        if (report.quality == DukoComparisonQuality.NOT_COMPARABLE) {
            add("Comparison blocked. Check session status, workload and sensor coverage.")
            return@buildList
        }
        for (m in listOf(DukoMetric.BATTERY_DISCHARGE_POWER, DukoMetric.CPU_TEMPERATURE,
            DukoMetric.GPU_TEMPERATURE, DukoMetric.GPU_CLOCK, DukoMetric.GPU_LOAD)) {
            val row = report.metrics[m] ?: continue
            if (row.quality == DukoComparisonQuality.NOT_COMPARABLE) continue
            val change = row.delta?.takeIf { it.isFinite() && abs(it) >= .005 } ?: continue
            val unit = if (m.unit.symbol == "%") "pp" else m.unit.symbol
            val relative = row.percentChange?.takeIf { it.isFinite() && m == DukoMetric.BATTERY_DISCHARGE_POWER }
                ?.let { String.format(Locale.US, " (%+.1f%%)", it) }.orEmpty()
            val name = if (m == DukoMetric.BATTERY_DISCHARGE_POWER) "Battery draw" else m.name.replace('_',' ')
            add(name + String.format(Locale.US, " averaged %.2f %s %s in B", abs(change), unit,
                if (change > 0) "higher" else "lower") + relative + ".")
            if (size == 3) break
        }
        if (isEmpty()) add("No reportable change in the selected headline metrics.")
    }

    fun opening(): String? {
        val temp = charts.firstOrNull { it.metric == DukoMetric.CPU_TEMPERATURE } ?: return null
        fun first(points: List<TimelinePoint>, window: DukoWindow) = points.firstOrNull {
            DukoMetric.CPU_TEMPERATURE.accepts(it.value) && it.elapsedMs in window.startMs..window.endMs &&
                it.elapsedMs - window.startMs <= maxOf(4000L,window.durationMs/150L)
        }?.value
        val x = first(temp.a, a) ?: return null
        val y = first(temp.b, b) ?: return null
        return String.format(Locale.US, "First CPU readings   A %.1f°C    B %.1f°C    Gap %.1f°C", x, y, abs(x-y))
    }
}
