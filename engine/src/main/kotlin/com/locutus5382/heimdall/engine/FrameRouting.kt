package com.locutus5382.heimdall.engine

enum class FpsMode(val label: String) {
    AUTO("Automatic"), CLUSTER("ClusterTune"), SURFACE("Presented FPS")
}

data class TuneObservation(val active: Boolean?, val reading: FrameEvidence? = null,
                           val reason: String = "")

sealed class FrameRoute {
    data class Wait(val reason: String) : FrameRoute()
    data class Reported(val reading: FrameEvidence) : FrameRoute()
    object Surface : FrameRoute()
}

/** Active Auto Tune owns the counters even while its first reading is pending.
 * An installed provider with unknown state is different from an absent provider.
 */
fun frameRoute(mode: FpsMode, permitted: Boolean, tune: TuneObservation): FrameRoute {
    if (tune.active == null) return FrameRoute.Wait(tune.reason.ifBlank { "Auto Tune state unknown" })
    if (tune.active) {
        if (mode == FpsMode.SURFACE) return FrameRoute.Wait("Presented FPS paused while Auto Tune is active")
        val value = tune.reading
        return if (value != null && value.origin == FrameSourceType.CLUSTERTUNE &&
            FrameEvidenceValidator.validRate(value.fps) && FrameEvidenceValidator.validPackage(value.app))
            FrameRoute.Reported(value)
        else FrameRoute.Wait("Auto Tune active · waiting for a measured rate")
    }
    if (mode == FpsMode.CLUSTER) return FrameRoute.Wait(tune.reason.ifBlank { "Auto Tune inactive" })
    return if (permitted) FrameRoute.Surface else FrameRoute.Wait("No permitted live source")
}

/** Coverage counts only measured intervals, never estimated ClusterTune polling periods. */
class FrameIntervals {
    private var frames = 0L
    var durationMs = 0L
        private set
    private var end = 0L
    fun add(at: Long, count: Long, duration: Long) {
        if (duration !in 250L..5000L || at < duration || at - duration < end ||
            count !in 1..duration) return
        frames += count
        durationMs += duration
        end = at
    }
    val rate get() = if (durationMs > 0) frames * 1000.0 / durationMs else null
    fun coverage(sessionMs: Long): Double? =
        if (durationMs > 0 && sessionMs >= end) 100.0 * durationMs / sessionMs else null
}

/** These are display interval bin labels, never guest frame times or exact durations. */
data class PresentationBins(val count: Long, val median: Int, val p95: Int, val p99: Int?) {
    companion object {
        fun between(before: Map<Int,Long>, after: Map<Int,Long>, frames: Long): PresentationBins? {
            if (frames !in 20L..5000L || before.isEmpty() || !after.keys.containsAll(before.keys)) return null
            val bins = sortedMapOf<Int,Long>()
            var total = 0L
            for ((ms, n) in after) {
                val prior = before[ms] ?: 0L
                if (ms !in 0..1000 || prior < 0 || n < prior || n - prior > frames) return null
                bins[ms] = n - prior
                total += n - prior
            }
            if (total != frames) return null
            fun rank(percent: Int): Int {
                var left = (frames * percent + 99) / 100
                for ((ms, count) in bins) {
                    left -= count
                    if (left <= 0) return ms
                }
                error("Histogram count changed")
            }
            return PresentationBins(frames,rank(50),rank(95),if (frames >= 100) rank(99) else null)
        }
    }
}
