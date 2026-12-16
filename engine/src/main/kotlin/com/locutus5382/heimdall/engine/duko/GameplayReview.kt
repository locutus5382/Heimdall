package com.locutus5382.heimdall.engine.duko

import java.util.ArrayDeque

/** Absolute monotonic times throughout. Only whole presentation intervals are counted. */
data class PresentedSpan(val start: Long, val end: Long, val frames: Long) {
    val ms get() = end - start
    val fps get() = frames * 1000.0 / ms
}

data class PlaySample(val at: Long, val cpu: Double?, val gpu: Double?,
    val busiest: Double?, val watts: Double?, val memoryPsi: Double?, val cpuTemp: Double?)

enum class PlayMetric(val title: String, val unit: String) {
    FPS("Presented", "fps"), CPU("CPU", "%"), GPU("GPU", "%"),
    BUSY("Busiest core", "%"), POWER("Battery draw", "W"),
    MEMORY("Memory PSI · 10 s", "%"), TEMP("CPU temperature", "°C")
}

data class PlayStat(val mean: Double?, val coveredMs: Long, val bins: List<Double?>, val breaks: Set<Int>)
data class GameplayReview(
    val window: DukoWindow, val gameplayOnly: Boolean, val includedMs: Long,
    val stats: Map<PlayMetric,PlayStat>, val framesPerJoule: Double?, val matchedMs: Long,
    val sustainedAt: Map<PlayMetric,Long>, val earlyFps: Double?, val lateFps: Double?,
    val segments: Int, val dropped: Int
) {
    val driftPercent: Double? get() = if (earlyFps != null && lateFps != null && earlyFps > 0)
        (lateFps / earlyFps - 1) * 100 else null
}

/** Fixed memory per trace. A bin that straddles a break stays blank. */
private class Signal(private val window: DukoWindow, private val count: Int) {
    private val sums = DoubleArray(count)
    private val lengths = LongArray(count)
    private val breaks = mutableSetOf<Int>()
    private val broken = BooleanArray(count)
    private var previousEnd = -1L
    private var total = 0.0
    private var duration = 0L
    fun add(start: Long, end: Long, from: Double, to: Double) {
        if (end <= start) return
        val dt = end - start
        total += (from + to) * .5 * dt
        duration += dt
        var left = start
        while (left < end) {
            val i = (((left - window.startMs) * count) / window.durationMs).toInt().coerceIn(0,count-1)
            val boundary = window.startMs + ((i+1L) * window.durationMs + count-1) / count
            val right = minOf(end,boundary)
            if (previousEnd != left) {
                breaks.add(i)
                if (lengths[i] > 0) broken[i] = true
            }
            val mid = ((left-start) + (right-start)) * .5 / dt
            sums[i] += (from + (to-from)*mid) * (right-left)
            lengths[i] += right-left
            left = right
            previousEnd = right
        }
    }
    fun result() = PlayStat(if (duration > 0) total/duration else null,duration,
        List(count) { i -> if (lengths[i] > 0 && !broken[i]) sums[i]/lengths[i] else null },breaks.toSet())
}

/** Both endpoints must reach 95%. A missing interval restarts the two-minute clock. */
private class Saturation {
    private data class Edge(val start: Long, val end: Long, val high: Boolean)
    private val queue = ArrayDeque<Edge>()
    private var highMs = 0L
    var first: Long? = null
    fun add(start: Long,end: Long,high: Boolean) {
        if (first != null) return
        if (queue.peekLast()?.end != start) {
            queue.clear()
            highMs = 0
        }
        queue.addLast(Edge(start,end,high))
        if (high) highMs += end-start
        val cutoff = end-120_000L
        while (queue.first.end <= cutoff) {
            val removed = queue.removeFirst()
            if (removed.high) highMs -= removed.end-removed.start
        }
        val head = queue.first
        if (head.start <= cutoff && highMs - (if (head.high) cutoff-head.start else 0L) >= 114_000L)
            first = cutoff
    }
}

class GameplayAccumulator(
    private val window: DukoWindow, private val gameOnly: Boolean, cadenceMs: Long,
    private val bins: Int = 180,
    private val input: Iterator<PresentedSpan>? = null
) {
    init { require(bins in 1..512 && window.durationMs <= Long.MAX_VALUE / (bins+1)) }
    private val maxGap = cadenceMs.coerceIn(250L,10_000L) * 2
    private val signals = PlayMetric.entries.associateWith { Signal(window,bins) }
    private val saturation = listOf(PlayMetric.CPU,PlayMetric.GPU,PlayMetric.BUSY).associateWith { Saturation() }
    private val spans = ArrayList<PresentedSpan>()
    private var lastEnd: Long? = null
    private var included = 0L
    private var segments = 0
    private var dropped = 0
    private var earlyFrames = 0L
    private var lateFrames = 0L
    private var earlyMs = 0L
    private var lateMs = 0L
    private var previous: PlaySample? = null
    private var index = 0
    private var partialMs = 0L
    private var partialJoules = 0.0
    private var matchedMs = 0L
    private var joules = 0.0
    private var matchedFrames = 0L

    fun frame(span: PresentedSpan) {
        check(input == null && previous == null)
        accept(span, true)
    }

    private fun accept(span: PresentedSpan, retain: Boolean) {
        val last = lastEnd
        if (span.start < window.startMs || span.end > window.endMs || span.ms !in 250L..5000L ||
            span.frames !in 1..span.ms || (last != null && span.start < last)) {
            dropped++
            return
        }
        if (last != span.start) segments++
        lastEnd = span.end
        if (retain) spans.add(span)
        included += span.ms
        signals.getValue(PlayMetric.FPS).add(span.start,span.end,span.fps,span.fps)
        if (span.end-window.startMs <= 60_000L) { earlyFrames += span.frames; earlyMs += span.ms }
        if (window.endMs-span.start <= 60_000L) { lateFrames += span.frames; lateMs += span.ms }
    }

    private fun record(metric: PlayMetric, start: Long, end: Long, a: Double?, b: Double?, low: Double, high: Double) {
        if (a == null || b == null || a !in low..high || b !in low..high) return
        signals.getValue(metric).add(start,end,a,b)
        saturation[metric]?.add(start,end,a >= 95 && b >= 95)
    }

    fun sample(next: PlaySample) {
        if (next.at !in window.startMs..window.endMs) return
        val prev = previous
        if (prev != null && next.at <= prev.at) return
        previous = next
        if (prev == null || next.at-prev.at > maxGap) return
        val a = prev.at
        val b = next.at
        // Keep only intervals intersecting this edge plus at most one future interval.
        if (input != null) {
            if (index > 0) {
                spans.subList(0,index).clear()
                index = 0
            }
            if (spans.isNotEmpty() && spans.first().end <= a) {
                spans.clear()
                partialMs = 0L
                partialJoules = 0.0
            }
            while ((lastEnd ?: -1L) < b && input.hasNext()) {
                val span = input.next()
                accept(span,span.end > a)
            }
        }
        val w0 = prev.watts
        val w1 = next.watts
        val validPower = w0 != null && w1 != null && w0 in .001..150.0 && w1 in .001..150.0
        // The entire sensor edge must lie in one continuous run of frame spans.
        // Never borrow a power endpoint from outside gameplay, even in full view.
        var through = a
        var probe = index
        while (probe < spans.size && through < b) {
            val part = spans[probe++]
            if (part.start > through) break
            through = maxOf(through,part.end)
        }
        val continuous = through >= b
        while (index < spans.size) {
            val span = spans[index]
            if (span.start >= b) break
            val left = maxOf(a,span.start)
            val right = minOf(b,span.end)
            if (right > left) {
                if (continuous && validPower && w0 != null && w1 != null) {
                    val mid = ((left-a)+(right-a))*.5/(b-a)
                    partialJoules += (w0+(w1-w0)*mid)*(right-left)/1000.0
                    partialMs += right-left
                }
            }
            if (span.end > b) break
            if (partialMs == span.ms) {
                joules += partialJoules
                matchedFrames += span.frames
                matchedMs += partialMs
            }
            partialMs = 0
            partialJoules = 0.0
            index++
        }
        // Never interpolate device readings across an unobserved game interval.
        if (gameOnly && !continuous) return
        record(PlayMetric.CPU,a,b,prev.cpu,next.cpu,0.0,100.0)
        record(PlayMetric.GPU,a,b,prev.gpu,next.gpu,0.0,100.0)
        record(PlayMetric.BUSY,a,b,prev.busiest,next.busiest,0.0,100.0)
        record(PlayMetric.MEMORY,a,b,prev.memoryPsi,next.memoryPsi,0.0,100.0)
        record(PlayMetric.TEMP,a,b,prev.cpuTemp,next.cpuTemp,-30.0,150.0)
        if (validPower) record(PlayMetric.POWER,a,b,w0,w1,.001,150.0)
    }

    fun finish(): GameplayReview {
        if (input != null) while (input.hasNext()) accept(input.next(),false)
        val trend = window.durationMs >= 120_000 && earlyMs >= 45_000 && lateMs >= 45_000
        return GameplayReview(window,gameOnly,if (gameOnly) included else window.durationMs,
            signals.mapValues { it.value.result() },
            if (joules > 0 && matchedMs >= 10_000) matchedFrames/joules else null,matchedMs,
            saturation.mapNotNull { (m,s) -> s.first?.let { m to it } }.toMap(),
            if (trend) earlyFrames*1000.0/earlyMs else null,
            if (trend) lateFrames*1000.0/lateMs else null,segments,dropped)
    }
}

/** Eligibility is deliberately stricter for cross-run percentage comparisons. */
fun efficiencyDelta(a: GameplayReview,b: GameplayReview,compatible: Boolean): Double? {
    if (!compatible || a.gameplayOnly != b.gameplayOnly || a.window.durationMs != b.window.durationMs) return null
    if (a.matchedMs < 30_000 || b.matchedMs < 30_000 ||
        minOf(a.matchedMs,b.matchedMs) < .75 * a.window.durationMs) return null
    val left = a.framesPerJoule ?: return null
    val right = b.framesPerJoule ?: return null
    return ((right/left - 1)*100).takeIf { it.isFinite() }
}

/** Numeric summary only. Omit package names, user labels and absolute device clocks. */
fun gameplayCsv(runs: List<Pair<Long,GameplayReview>>, skipSeconds: Int): String = buildString {
    require(runs.size in 1..2 && skipSeconds >= 0)
    append("run,session_id,scope,skip_seconds,window_ms,included_ms,metric,unit,value,covered_ms\r\n")
    runs.forEachIndexed { index,(id,r) ->
        val prefix = listOf(if (index == 0) "A" else "B",id,
            if (r.gameplayOnly) "measured_gameplay" else "device_window",
            skipSeconds,r.window.durationMs,r.includedMs).joinToString(",")
        fun row(name: String,unit: String,value: Double?,duration: Long?) {
            append(prefix).append(',').append(name).append(',').append(unit).append(',')
            if (value != null && value.isFinite()) append(value)
            append(',')
            if (duration != null) append(duration)
            append("\r\n")
        }
        for (m in PlayMetric.entries) {
            val stat = r.stats.getValue(m)
            row(m.name,m.unit,stat.mean,stat.coveredMs)
        }
        row("EFFICIENCY","frames/J",r.framesPerJoule,r.matchedMs)
        row("FIRST_MINUTE","fps",r.earlyFps,null)
        row("LAST_MINUTE","fps",r.lateFps,null)
        row("FPS_CHANGE","%",r.driftPercent,null)
        r.sustainedAt.forEach { (m,at) -> row(m.name+"_HIGH_START","ms",(at-r.window.startMs).toDouble(),120000) }
    }
}
