package com.locutus5382.heimdall.engine

import kotlin.math.ceil
import kotlin.math.roundToInt

data class HudFitPlan(val widthDp: Int, val columns: Int, val table: Boolean,
    val inline: Boolean, val fontScale: Float, val rows: Int)

/** Stable geometry from display bounds and selected fields, not changing values. */
object HudPrecisionFit {
    fun plan(profile: HudProfile, metrics: List<HudMetric>, screenWidth: Int,
        screenHeight: Int, systemScale: Float): HudFitPlan {
        val p = profile.sanitized()
        val count = metrics.size.coerceIn(1, 8)
        val availableWidth = (screenWidth - 16).coerceAtLeast(1)
        val availableHeight = (screenHeight - 16).coerceAtLeast(1)
        val system = systemScale.takeIf { it.isFinite() && it > 0 } ?: 1f
        var font = p.textScale
        val compact = p.locked && p.compactLocked
        var table = p.layout == HudLayout.CARD || p.layout == HudLayout.SPINE
        val chrome = if (p.locked) 32 else 88
        val graph = if (p.showGraph) 30 else 0
        if (table && chrome + graph + count * 18 * font * system > availableHeight) table = false
        val preferred = if (table) 240 else if (p.layout == HudLayout.PILL) 400 else 640
        val width = (preferred * p.scale).roundToInt().coerceIn(1, availableWidth)
        // Longer labels and units get space based on the selected metric kind.
        val longest = metrics.maxOfOrNull { budget(it) } ?: 8
        val stacked = (longest * 7.7f + 8f) * font * system
        val inlineWidth = (longest * 7.7f + 34f) * font * system
        val inner = (width - 16).coerceAtLeast(1)
        val inline = compact && !table && p.layout == HudLayout.RIBBON && inner >= inlineWidth * 2
        val cell = if (inline) inlineWidth else stacked
        val columns = if (table) 1 else {
            val maxColumns = if (p.layout == HudLayout.PILL) 4 else 8
            listOf(8, 4, 2, 1).first { it <= maxColumns && (it == 1 || inner >= cell * it) }
        }
        val rows = ceil(count.toDouble() / columns).toInt()
        val rowHeight = if (table || inline || !p.showLabels) 18 else 30
        val heightBudget = (availableHeight - chrome - graph).coerceAtLeast(1)
        font = minOf(font, heightBudget / (rows * rowHeight * system),
            inner / (columns * cell / p.textScale)).coerceAtLeast(.5f)
        return HudFitPlan(width, columns, table, inline, font, rows)
    }

    private fun budget(m: HudMetric): Int = when {
        m.policyId != null -> 9
        m == HudMetric.THERMAL_STATUS -> 9
        m == HudMetric.BATTERY_RUNTIME || m == HudMetric.ELAPSED -> 10
        m == HudMetric.BUSIEST_CORE || m == HudMetric.FREE_MEMORY ||
            m == HudMetric.CPU_CLOCK || m == HudMetric.GPU_CLOCK ||
            m == HudMetric.BATTERY_CURRENT -> 10
        m == HudMetric.SAMPLE_COUNT -> 9
        else -> 7
    }
}
