// SPDX-License-Identifier: AGPL-3.0-only
package com.locutus5382.heimdall.engine.duko

/**
 * Frame-time percentile bounds for externally supplied, verified per-game-frame evidence.
 *
 * The cumulative-bin quantile traversal is adapted from Xendroid+:
 * RunPerformance.frameTimeUpperMs (AGPL-3.0, upstream revision
 * 8b1919d36a2634759d829342f1524678c5e1c1fc).
 * Copyright: Xendroid+ authors and contributors; Heimdall adaptations
 * copyright (c) 2026 Aleksandar Dukovski.
 *
 * This engine-only function does NOT collect, estimate, or infer game FPS.
 * A caller must first verify the runtime, frame identity, timestamps and
 * the authenticity of the source. Never feed OS refresh or per-second FPS
 * averages to this per-frame histogram.
 */
/** Disjoint whole-millisecond buckets; null upper limit denotes an open tail. */
data class DukoFrameTimeBand(
    val lowerMs: Int,
    val upperExclusiveMs: Int?,
    val frames: Long,
)

data class DukoFrameTimeBounds(
    val measuredGuestFrames: Long,
    val medianUpperMs: Int,
    val p95UpperMs: Int,
    val p99UpperMs: Int,
    val p999UpperMs: Int,
    val bands: List<DukoFrameTimeBand> = emptyList(),
) {
    /** OPEN_TAIL_MARKER = an open-ended lower bound (250 ms OR LONGER), not a precise percentile. */
    fun formatUpperBound(upperMs: Int): String =
        if (upperMs == DukoFrameTimeHistogram.OPEN_TAIL_MARKER) "≥250 ms"
        else "<${upperMs} ms"
}

/** Accepts 1..251 bins: Xendroid trims trailing zero buckets on export.
 * Indices 0..249 represent [n, n+1) ms; bucket 250 means >=250 ms. */
object DukoFrameTimeHistogram {
    const val OPEN_TAIL_MS = 250
    const val REQUIRED_BIN_COUNT = OPEN_TAIL_MS + 1
    // Distinguish the bounded [249, 250) bucket from the open tail.
    const val OPEN_TAIL_MARKER = OPEN_TAIL_MS + 1
    const val MIN_MEASURED_FRAMES = 30L

    /**
     * No invented FPS or percentile from one-second averages.
     * Null means invalid, empty, overflowed or inadequately supported evidence.
     * Trailing zero buckets may be omitted by Xendroid's frameDeltas().
     * This is intentionally a bounded, pure-engine operation.
     */
    fun analyze(perFrameBins: List<Long>): DukoFrameTimeBounds? {
        if (perFrameBins.isEmpty() || perFrameBins.size > REQUIRED_BIN_COUNT) return null
        var count = 0L
        for (n in perFrameBins) {
            if (n < 0L || count > Long.MAX_VALUE - n) return null
            count += n
        }
        if (count < MIN_MEASURED_FRAMES) return null

        // Quantile traversal adapted from Xendroid+ RunPerformance.frameTimeUpperMs.
        // Bucket n represents an UPPER bound n+1; the final bucket has no upper bound.
        fun upper(numerator: Long, denominator: Long): Int {
            // Exact nearest-rank arithmetic without floating-point rounding or overflow.
            val wanted = (count / denominator) * numerator +
                ((count % denominator) * numerator + denominator - 1) / denominator
            var seen = 0L
            var bucket = 0
            while (bucket < perFrameBins.lastIndex) {
                seen += perFrameBins[bucket]
                if (seen >= wanted) break
                bucket++
            }
            return if (bucket >= OPEN_TAIL_MS) OPEN_TAIL_MARKER else bucket + 1
        }

        // Coarse, non-overlapping interval bands, not inferred stutter events.
        val edges = intArrayOf(0, 16, 33, 50, 100, 250, 251)
        val bands = (0 until edges.lastIndex).map { index ->
            val start = edges[index]
            val end = edges[index + 1]
            var frames = 0L
            for (bucket in start until minOf(end, perFrameBins.size)) {
                frames += perFrameBins[bucket]
            }
            DukoFrameTimeBand(start, end.takeUnless { it == REQUIRED_BIN_COUNT }, frames)
        }

        return DukoFrameTimeBounds(
            measuredGuestFrames = count,
            medianUpperMs = upper(1, 2),
            p95UpperMs = upper(95, 100),
            p99UpperMs = upper(99, 100),
            p999UpperMs = upper(999, 1000),
            bands = bands,
        )
    }
}
