package com.locutus5382.heimdall.engine.duko

import kotlin.math.sqrt

/** x is the centre of actually observed samples in its bucket, not a fake sample. */
data class TimelinePoint(
    val elapsedMs: Long,
    val value: Double,
    /** True only if the previous displayed bucket is adjacent AND gap-free. */
    val continuousFromPrevious: Boolean = false,
)

data class TimedSignalSummary(
    val label: String,
    val window: DukoWindow,
    val samples: Int,
    val minimum: Double?,
    val minAtMs: Long?,
    val maximum: Double?,
    val maxAtMs: Long?,
    val arithmeticMean: Double?,
    val sampleStandardDeviation: Double?,
    val trace: List<TimelinePoint>,
    val unit: String,
)

/**
 * Bounded real-data plot buckets. No line should cross an unobserved interval:
 * synthetic bucket centres and consecutive occupied buckets ALONE are not
 * evidence of continuity. Validate adjacent actual reading times using the
 * saved session cadence, including gaps that occur inside a single bucket.
 */
class TimedSignalAccumulator(
    private val label: String,
    private val unit: String,
    private val window: DukoWindow,
    bucketCount: Int = 150,
    expectedCadenceMs: Long = DukoContract.DEFAULT_INTERVAL_MS,
) {
    init {
        require(bucketCount in 8..240)
        require(expectedCadenceMs in 250L..60_000L)
    }
    private val maxGapMs = maxOf(expectedCadenceMs * 2L, expectedCadenceMs + 1_000L)
    private val sums = DoubleArray(bucketCount)
    private val counts = IntArray(bucketCount)
    private val firstTimes = LongArray(bucketCount) { -1L }
    private val lastTimes = LongArray(bucketCount) { -1L }
    // Chart buckets are display-resolution bins, NOT real sampling intervals.
    // Two consecutive 2-second samples can occupy non-adjacent bins in a
    // short recording. Store the actual observed continuity at the first
    // sample of each bin instead of requiring adjacent occupied bin indexes.
    private val continuousArrival = BooleanArray(bucketCount)
    private val internalGap = BooleanArray(bucketCount)
    private var priorTime: Long? = null
    private var priorBucket: Int? = null
    private var explicitlyInterrupted = false

    private var count = 0
    private var mean = 0.0
    private var m2 = 0.0
    private var minimum: Double? = null
    private var maximum: Double? = null
    private var minAt: Long? = null
    private var maxAt: Long? = null

    fun accept(elapsedMs: Long, value: Double?) {
        if (elapsedMs !in window.startMs..window.endMs) return
        val bucket = (((elapsedMs - window.startMs).toDouble() /
            window.durationMs) * counts.size).toInt().coerceIn(0, counts.lastIndex)
        if (value == null || !value.isFinite()) {
            // Explicit null/nonfinite readings break the trace even when the
            // next valid timestamp is within the normal sampling tolerance.
            // Missing evidence never becomes 0 or an interpolated point.
            explicitlyInterrupted = true
            if (counts[bucket] > 0) internalGap[bucket] = true
            return
        }
        val before = priorTime
        if (before != null && elapsedMs <= before) {
            priorBucket?.let { internalGap[it] = true }
            internalGap[bucket] = true
            explicitlyInterrupted = true
            return // Never draw time-reversed sensor evidence.
        }
        val continuous = before != null && !explicitlyInterrupted &&
            elapsedMs - before <= maxGapMs
        if (counts[bucket] == 0) {
            continuousArrival[bucket] = continuous
        } else if (!continuous) {
            // If one bucket contains a genuine discontinuity, its average
            // cannot be used to connect neighbouring chart segments safely.
            internalGap[bucket] = true
        }
        if (firstTimes[bucket] == -1L) firstTimes[bucket] = elapsedMs
        lastTimes[bucket] = elapsedMs
        priorTime = elapsedMs
        priorBucket = bucket
        explicitlyInterrupted = false
        count++
        val delta = value - mean
        mean += delta / count
        m2 += delta * (value - mean)
        if (minimum == null || value < minimum!!) {
            minimum = value
            minAt = elapsedMs
        }
        if (maximum == null || value > maximum!!) {
            maximum = value
            maxAt = elapsedMs
        }
        sums[bucket] += value
        counts[bucket]++
    }

    fun result(): TimedSignalSummary {
        var previousIndex: Int? = null
        val trace = counts.indices.mapNotNull { i ->
            if (counts[i] == 0) return@mapNotNull null
            val previous = previousIndex
            // The actual source timestamps, not the occupancy of intermediate
            // display buckets, determine whether two chart points may connect.
            val connect = previous != null && continuousArrival[i] &&
                !internalGap[previous] && !internalGap[i] &&
                firstTimes[i] > lastTimes[previous] &&
                firstTimes[i] - lastTimes[previous] <= maxGapMs
            previousIndex = i
            TimelinePoint(
                elapsedMs = firstTimes[i] + (lastTimes[i] - firstTimes[i]) / 2L,
                value = sums[i] / counts[i],
                continuousFromPrevious = connect,
            )
        }
        return TimedSignalSummary(
            label, window, count, minimum, minAt, maximum, maxAt,
            if (count > 0) mean else null,
            if (count >= 2) sqrt((m2 / (count - 1)).coerceAtLeast(0.0))
                else null,
            trace, unit
        )
    }
}
