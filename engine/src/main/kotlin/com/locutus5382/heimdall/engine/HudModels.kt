package com.locutus5382.heimdall.engine

/** Android-independent HUD presentation state; recording remains authoritative. */
enum class HudLayout(val token: String, val title: String) {
    PILL("pill", "Micro-Gauge Strip"),
    CARD("card", "Compact Glass Card"),
    RIBBON("ribbon", "Horizontal Ribbon"),
    SPINE("spine", "Vertical Bezel Spine");

    fun next(): HudLayout = entries[(ordinal + 1) % entries.size]

    /** One shared layout policy for the renderer and HUD Studio. */
    fun metricLimit() = when (this) {
        PILL -> 2
        CARD -> 4
        RIBBON -> 4
        SPINE -> 3
    }

    fun supportedMetrics(): Set<HudMetric> = HudMetric.entries.toSet()

    companion object {
        fun from(token: String?): HudLayout =
            entries.firstOrNull { it.token.equals(token, ignoreCase = true) } ?: PILL
    }
}

enum class HudMetric(val token: String, val title: String) {
    CPU_LOAD("cpu", "CPU load"),
    GPU_CLOCK("gpu", "GPU clock"),
    BATTERY("bat", "Battery"),
    BATTERY_TEMP("temp", "Battery temperature"),
    CPU_CLOCK("clock", "Top CPU clock"),
    FREE_MEMORY("ram", "Free RAM"),
    CPU_TEMP("cput", "CPU temperature"),
    GPU_TEMP("gput", "GPU temperature"),
    GPU_LOAD("gpul", "GPU utilization"),
    THERMAL_HEADROOM("thermh", "Thermal headroom"),
    BATTERY_CURRENT("bati", "Battery current");

    companion object {
        val defaults = setOf(CPU_LOAD, GPU_CLOCK, BATTERY, BATTERY_TEMP)
        fun fromToken(token: String): HudMetric? =
            entries.firstOrNull { it.token == token }
        fun parse(raw: String?): Set<HudMetric> {
            if (raw == null) return defaults
            return raw.split(',').mapNotNull { fromToken(it.trim()) }.toSet()
        }
    }
}

enum class HudDock(val token: String) {
    AUTO("auto"), TOP("top"), BOTTOM("bottom"), LEFT("left"), RIGHT("right");
    companion object {
        fun from(raw: String?): HudDock = entries.firstOrNull {
            it.token.equals(raw, ignoreCase = true)
        } ?: AUTO
    }
}

data class HudProfile(
    val layout: HudLayout = HudLayout.PILL,
    val scale: Float = 1f,
    val opacity: Float = 0.76f,
    val locked: Boolean = false,
    val metrics: Set<HudMetric> = HudMetric.defaults,
    val dock: HudDock = HudDock.AUTO,
) {
    fun sanitized(): HudProfile = copy(
        scale = scale.takeIf { it.isFinite() }?.coerceIn(0.85f, 1.25f) ?: 1f,
        opacity = opacity.takeIf { it.isFinite() }?.coerceIn(0.45f, 0.90f) ?: 0.76f,
        // Always leave a meaningful minimum presentation; no fake readings.
        metrics = metrics.ifEmpty { HudMetric.defaults }
    )

    /**
     * Shared policy for both overlay and engine-side HUD readouts.
     * Layouts must never claim metrics that are clipped or not rendered.
     */
    fun selectedMetrics(): List<HudMetric> {
        val safe = sanitized()
        return HudMetric.entries.filter {
            it in safe.metrics && it in safe.layout.supportedMetrics()
        }.take(safe.layout.metricLimit())
    }

    /**
     * UI-only toggle policy. Never silently accept a fifth hidden metric in a
     * four-slot layout or erase the final live readout. Null means no change.
     */
    fun withMetricToggled(metric: HudMetric): HudProfile? {
        val visible = selectedMetrics()
        val updated = when {
            metric in visible && visible.size > 1 -> visible - metric
            metric in visible -> return null
            visible.size < layout.metricLimit() -> visible + metric
            else -> return null
        }
        return copy(metrics = updated.toSet()).sanitized()
    }
}

/** Monotonic bounded ring, reset at session boundaries. No separate sampler. */
class HudTelemetryHistory(private val limit: Int = 36) {
    init { require(limit in 2..240) }

    data class Point(
        val timeMs: Long,
        val cpuLoad: Double?,
        val gpuClock: Long?,
        val batteryTemp: Double?,
    )

    private val points = ArrayDeque<Point>()
    private var sessionId: Long? = null
    private var lastTimeMs: Long = Long.MIN_VALUE

    fun add(id: Long, sample: DeviceSample?) {
        if (id != sessionId) {
            points.clear()
            lastTimeMs = Long.MIN_VALUE
            sessionId = id
        }
        val timestamp = sample?.observedElapsedMs ?: sample?.observedAtMs
        if (sample == null || timestamp == null || timestamp <= lastTimeMs) return
        lastTimeMs = timestamp
        if (points.size == limit) points.removeFirst()
        points.addLast(
            Point(
                timestamp,
                sample.cpuLoadPercent?.takeIf { it.isFinite() && it in 0.0..100.0 },
                sample.gpuClockMHz?.takeIf { it > 0 },
                sample.batteryTemperatureC?.takeIf { it.isFinite() && it in -30.0..100.0 }
            )
        )
    }

    fun clear() {
        points.clear()
        sessionId = null
        lastTimeMs = Long.MIN_VALUE
    }

    fun snapshot(): List<Point> = points.toList()
}
