package com.locutus5382.heimdall.engine

import com.heimdall.fps.transport.TimestatsTransport
import kotlinx.coroutines.*

data class TimestatsSnapshot(val packageName: String, val elapsedMs: Long, val text: String)
enum class FrameSourceType { SURFACE_LAYER, CLUSTERTUNE }
data class FrameEvidence(val timeMs: Long, val app: String, val backend: String,
    val fps: Double, val origin: FrameSourceType, val frames: Long? = null, val durationMs: Long? = null,
    val pacing: PresentationBins? = null)

object FrameEvidenceValidator {
    private val packagePattern = Regex("[A-Za-z0-9_]+(?:[.][A-Za-z0-9_]+)+")
    fun validPackage(name: String) = name.length <= 255 && packagePattern.matches(name)
    fun validRate(rate: Double) = rate.isFinite() && rate in 0.0..1000.0
    fun cluster(active: Boolean, app: String?, backend: String?, fps: Double?, timeMs: Long): FrameEvidence? {
        if (!active || app == null || !validPackage(app) || fps == null || !validRate(fps) || timeMs < 0) return null
        return FrameEvidence(timeMs, app, backend?.take(64) ?: "unknown",fps,FrameSourceType.CLUSTERTUNE)
    }
}

data class LayerCounter(val name: String, val frames: Long, val histogram: Map<Int,Long>)

object TimestatsParser {
    private val field = Regex("""^\s*(layerName|packageName|totalFrames)\s*[:=]\s*(.*?)\s*$""")
    private val bin = Regex("""(\d+)ms\s*=\s*(\d+)""")

    fun match(snapshot: TimestatsSnapshot): LayerCounter? {
        val pkg = snapshot.packageName
        if (!FrameEvidenceValidator.validPackage(pkg) || snapshot.text.length > 2_097_152) return null
        val token = Regex("(?<![A-Za-z0-9_.])" + Regex.escape(pkg) + "(?![A-Za-z0-9_.])")
        var name = ""
        var owner: String? = null
        var count: Long? = null
        var bins = mutableMapOf<Int,Long>()
        var histogram = false
        var best: LayerCounter? = null
        var priority = -1
        var ambiguous = false
        fun finish() {
            val total = count ?: return
            if (total < 0 || name.isBlank() || name.length > 1024) return
            if (owner?.takeIf { it.isNotBlank() }?.let { it == pkg } ?: token.containsMatchIn(name)) {
                val rank = if ("SurfaceView" in name) 2 else if ("BLAST" in name) 1 else 0
                if (rank > priority) {
                    priority = rank
                    best = LayerCounter(name,total,bins)
                    ambiguous = false
                } else if (rank == priority) ambiguous = true
            }
        }
        for (line in snapshot.text.lineSequence()) {
            val entry = field.matchEntire(line)
            if (entry != null) {
                histogram = false
                val value = entry.groupValues[2]
                when (entry.groupValues[1]) {
                    "layerName" -> {
                        finish()
                        name = value
                        count = null
                        owner = null
                        bins = mutableMapOf()
                    }
                    "packageName" -> owner = value
                    "totalFrames" -> count = value.toLongOrNull()
                }
            } else {
                if (line.contains("present2present",true) || line.contains("presentToPresent",true)) histogram = true
                else if (line.contains("histogram",true)) histogram = false
                if (histogram) for (cell in bin.findAll(line)) {
                    val ms = cell.groupValues[1].toIntOrNull() ?: continue
                    val n = cell.groupValues[2].toLongOrNull() ?: continue
                    if (ms in 0..1000 && n > 0) bins[ms] = n
                }
            }
        }
        finish()
        return best.takeUnless { ambiguous }
    }
}

interface FrameProvider {
    suspend fun start(): Boolean
    suspend fun read(): FrameEvidence?
    suspend fun stop()
}

/** Cumulative dumps avoid losing the interval between a dump and a separate clear. */
class SurfaceFlingerTimestatsProvider(
    private val source: TimestatsTransport,
    private val nowMs: () -> Long
) : FrameProvider {
    private data class Baseline(val time: Long, val app: String, val layer: LayerCounter)
    private var last: Baseline? = null
    private var opened = false
    private var enabling = false
    private var active = false

    override suspend fun start(): Boolean {
        if (opened) return active
        if (!source.isAvailable()) return false
        opened = true
        source.start().getOrThrow()
        enabling = true
        source.runTimestatsCommand("-clear -enable").getOrThrow()
        active = true
        return true
    }

    override suspend fun stop() {
        last = null
        active = false
        if (!opened) return
        opened = false
        try {
            if (enabling) withTimeout(1000) { source.runTimestatsCommand("-disable").getOrThrow() }
        } finally {
            enabling = false
            withTimeout(1000) { source.stop() }
        }
    }

    override suspend fun read(): FrameEvidence? {
        val previous = last
        last = null
        if (!active) return null
        val pkg = source.getForegroundPackage() ?: return null
        if (!FrameEvidenceValidator.validPackage(pkg)) return null
        val text = source.runTimestatsCommand("-dump").getOrNull() ?: return null
        val snapshot = TimestatsSnapshot(pkg, nowMs(), text)
        if (source.getForegroundPackage() != pkg) return null
        if (snapshot.elapsedMs < 0) return null
        val layer = TimestatsParser.match(snapshot) ?: return null
        last = Baseline(snapshot.elapsedMs,snapshot.packageName,layer)
        if (previous == null || previous.app != snapshot.packageName || previous.layer.name != layer.name) return null
        val interval = snapshot.elapsedMs - previous.time
        val frames = layer.frames - previous.layer.frames
        if (interval !in 250L..5000L || frames <= 0) return null
        val fps = frames * 1000.0 / interval
        if (!FrameEvidenceValidator.validRate(fps)) return null
        return FrameEvidence(snapshot.elapsedMs,snapshot.packageName,source.id,fps,FrameSourceType.SURFACE_LAYER,frames,interval,
            PresentationBins.between(previous.layer.histogram,layer.histogram,frames))
    }
}

/** Rolling descriptive mean of polls. Frame intervals cannot be inferred from these. */
class FrameRing(capacity: Int = 60) {
    private val values = DoubleArray(capacity.also { require(it in 1..3600) })
    private var position = 0
    private var count = 0
    private var sum = 0.0
    fun add(rate: Double): Double {
        require(FrameEvidenceValidator.validRate(rate))
        sum += rate - values[position]
        values[position] = rate
        position = (position + 1) % values.size
        count = minOf(count+1, values.size)
        return sum / count
    }
}
