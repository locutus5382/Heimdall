package com.locutus5382.heimdall.engine

import com.locutus5382.heimdall.engine.duko.DukoWindow
import com.locutus5382.heimdall.engine.duko.TimedSignalAccumulator
import com.locutus5382.heimdall.engine.duko.TimedSignalSummary

data class FramePoll(val timeMs: Long, val fps: Double, val frames: Long?, val durationMs: Long?)

data class FrameWindow(val signal: TimedSignalSummary, val rate: Double, val coverage: Double?,
                       val presented: Boolean, val identity: String)

/** Poll timestamps and sensor windows are both measured from device boot.
 * A presented interval contributes only when wholly contained in this window. */
fun frameWindow(window: DukoWindow, polls: List<FramePoll>, presented: Boolean, identity: String): FrameWindow? {
    val signal = TimedSignalAccumulator(if (presented) "Presented" else "ClusterTune", " FPS", window,
        bucketCount = 180, expectedCadenceMs = 2000L)
    val intervals = FrameIntervals()
    var last = -1L
    for (p in polls) {
        if (p.timeMs !in window.startMs..window.endMs || p.timeMs <= last) continue
        if (!FrameEvidenceValidator.validRate(p.fps)) {
            signal.accept(p.timeMs,null)
            continue
        }
        if (presented) {
            val duration = p.durationMs ?: continue
            val frames = p.frames ?: continue
            val start = p.timeMs - duration
            if (duration !in 250L..5000L || frames !in 1..duration ||
                start < window.startMs || start < last) continue
            if (last >= 0L && start > last) signal.accept(start,null)
            intervals.add(p.timeMs - window.startMs,frames,duration)
            signal.accept(p.timeMs,frames * 1000.0 / duration)
        } else {
            signal.accept(p.timeMs,p.fps)
        }
        last = p.timeMs
    }
    val result = signal.result()
    val rate = intervals.rate ?: result.arithmeticMean ?: return null
    return FrameWindow(result,rate,intervals.coverage(window.durationMs),presented,identity)
}
