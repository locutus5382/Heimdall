package com.locutus5382.heimdall.engine.duko

/**
 * Read-only presentation of measured per-core loading. This is system-wide
 * CPU evidence, NOT measured game-thread load, FPS, or proof of a bottleneck.
 */
data class CorePressureInsight(
    val coreId: Int,
    val averagePercent: Double,
    val peakPercent: Double?,
    val peakAtElapsedMs: Long?,
    val aggregateAveragePercent: Double?,
    val leadSharePercent: Double?,
    val coveragePercent: Double,
    val concentrated: Boolean,
)

/** Only derive an imbalance hint when both core and aggregate coverage qualify.
 * We never replace the aggregate CPU reading with the busiest core (unlike
 * some older performance overlays); both measurements stay independently labeled.
 */
object CorePressureAnalysis {
    fun assess(
        activity: CoreActivityReport?,
        aggregateCpu: DukoMetricAnalysis?,
    ): CorePressureInsight? {
        if (activity == null || !activity.available ||
            activity.coverageFraction < 0.60) return null
        val core = activity.cores.firstOrNull {
            it.coreId == activity.busiestCore &&
                it.averageLoadPercent?.isFinite() == true
        } ?: return null
        val average = core.averageLoadPercent
            ?.takeIf { it.isFinite() && it in 0.0..100.0 } ?: return null
        val aggregate = aggregateCpu?.takeIf {
            it.window == activity.window && it.coverage >= 0.60 &&
                it.timeWeightedMean?.isFinite() == true
        }?.timeWeightedMean?.takeIf { it in 0.0..100.0 }
        val ledMs = activity.cores.sumOf { it.ledObservedMs.coerceAtLeast(0L) }
        val share = if (ledMs > 0L)
            100.0 * core.ledObservedMs.coerceAtLeast(0L) / ledMs
        else null
        val peak = core.maximumLoadPercent?.takeIf {
            it.isFinite() && it in 0.0..100.0
        }
        // Descriptive imbalance flag only; no causality or game attribution.
        val concentrated = aggregate != null &&
            average >= 75.0 && aggregate <= 60.0 &&
            average - aggregate >= 20.0 &&
            activity.coverageFraction >= 0.80 &&
            (aggregateCpu?.coverage ?: 0.0) >= 0.80
        return CorePressureInsight(
            coreId = core.coreId,
            averagePercent = average,
            peakPercent = peak,
            peakAtElapsedMs = core.maximumAtMs,
            aggregateAveragePercent = aggregate,
            leadSharePercent = share,
            coveragePercent = activity.coverageFraction.coerceIn(0.0, 1.0) * 100.0,
            concentrated = concentrated,
        )
    }
}
