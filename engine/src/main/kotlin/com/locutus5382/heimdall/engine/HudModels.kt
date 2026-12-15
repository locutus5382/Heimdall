package com.locutus5382.heimdall.engine

/** Android-independent HUD presentation state; recording remains authoritative. */
enum class HudLayout(val token: String, val title: String) {
    // Persisted tokens from older alpha builds remain readable; their new
    // presentation is the approved dense utility-first layout.
    PILL("pill", "Adaptive grid"),
    CARD("card", "Vertical Status Panel"),
    RIBBON("ribbon", "Adaptive ribbon"),
    SPINE("spine", "Vertical Status (legacy)");

    fun next(): HudLayout = entries[(ordinal + 1) % entries.size]

    /** One shared layout policy for the renderer and HUD Studio. */
    // Recorder selection is independent of visible fields.
    // The limit describes visible slots, not how many are persisted.
    fun metricLimit(): Int = if (this == RIBBON) 16 else 12

    fun supportedMetrics(): Set<HudMetric> = allMetrics

    companion object {
        private val allMetrics by lazy { HudMetric.entries.toSet() }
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
    BATTERY_CURRENT("bati", "Battery current"),
    BATTERY_POWER("power", "Battery discharge (W)"),
    BUSIEST_CORE("corepeak", "Busiest sampled CPU core"),
    CPU_PSI("cpupsi", "CPU pressure (10s avg)"),
    MEMORY_PSI("mempsi", "Memory pressure (10s avg)"),
    MEMORY_FULL_PSI("memfull", "Full memory pressure (10s avg)"),
    BATTERY_VOLTAGE("batv", "Battery voltage"),
    THERMAL_STATUS("therms", "Android thermal status"),
    ELAPSED("elapsed", "Recording time"),
    SAMPLE_COUNT("samples", "Saved samples"),
    CORE_0("core0", "CPU core 0"), CORE_1("core1", "CPU core 1"),
    CORE_2("core2", "CPU core 2"), CORE_3("core3", "CPU core 3"),
    CORE_4("core4", "CPU core 4"), CORE_5("core5", "CPU core 5"),
    CORE_6("core6", "CPU core 6"), CORE_7("core7", "CPU core 7"),
    BATTERY_RUNTIME("batruntime", "Estimated battery time at current draw"),
    POLICY_0_CLOCK("policy0_clock", "Policy 0 current clock"),
    POLICY_0_CAP("policy0_cap", "Policy 0 permitted ceiling"),
    POLICY_0_LIMIT("policy0_limit", "Policy 0 restriction from hardware max"),
    POLICY_1_CLOCK("policy1_clock", "Policy 1 current clock"),
    POLICY_1_CAP("policy1_cap", "Policy 1 permitted ceiling"),
    POLICY_1_LIMIT("policy1_limit", "Policy 1 restriction from hardware max"),
    POLICY_2_CLOCK("policy2_clock", "Policy 2 current clock"),
    POLICY_2_CAP("policy2_cap", "Policy 2 permitted ceiling"),
    POLICY_2_LIMIT("policy2_limit", "Policy 2 restriction from hardware max"),
    POLICY_3_CLOCK("policy3_clock", "Policy 3 current clock"),
    POLICY_3_CAP("policy3_cap", "Policy 3 permitted ceiling"),
    POLICY_3_LIMIT("policy3_limit", "Policy 3 restriction from hardware max"),
    POLICY_4_CLOCK("policy4_clock", "Policy 4 current clock"),
    POLICY_4_CAP("policy4_cap", "Policy 4 permitted ceiling"),
    POLICY_4_LIMIT("policy4_limit", "Policy 4 restriction from hardware max"),
    POLICY_5_CLOCK("policy5_clock", "Policy 5 current clock"),
    POLICY_5_CAP("policy5_cap", "Policy 5 permitted ceiling"),
    POLICY_5_LIMIT("policy5_limit", "Policy 5 restriction from hardware max"),
    POLICY_6_CLOCK("policy6_clock", "Policy 6 current clock"),
    POLICY_6_CAP("policy6_cap", "Policy 6 permitted ceiling"),
    POLICY_6_LIMIT("policy6_limit", "Policy 6 restriction from hardware max"),
    POLICY_7_CLOCK("policy7_clock", "Policy 7 current clock"),
    POLICY_7_CAP("policy7_cap", "Policy 7 permitted ceiling"),
    POLICY_7_LIMIT("policy7_limit", "Policy 7 restriction from hardware max");

    val policyId: String? get() = token.takeIf { it.startsWith("policy") }?.substringBefore("_")
    val coreIndex: Int? get() = token.takeIf { it.startsWith("core") }
        ?.removePrefix("core")?.toIntOrNull()

    companion object {
        val defaultOrder = listOf(
            CPU_LOAD, GPU_LOAD, CPU_CLOCK, GPU_CLOCK,
            BATTERY_TEMP, BATTERY, BATTERY_POWER, FREE_MEMORY,
        )
        val defaults: Set<HudMetric> = defaultOrder.toSet()
        fun parseOrder(raw: String?): List<HudMetric> {
            val parsed = raw?.split(',')?.mapNotNull { fromToken(it.trim()) }
                ?.distinct().orEmpty()
            return (parsed + defaultOrder + entries).distinct()
        }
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
    val layout: HudLayout = HudLayout.RIBBON,
    val scale: Float = 1f,
    val opacity: Float = 0.76f,
    val locked: Boolean = false,
    val metrics: Set<HudMetric> = HudMetric.defaults,
    val dock: HudDock = HudDock.AUTO,
    val textScale: Float = 1f,
    val metricOrder: List<HudMetric> = HudMetric.parseOrder(null),
    val categoryColors: Boolean = true,
    val showGraph: Boolean = false,
    val showLabels: Boolean = true,
    val compactLocked: Boolean = true,
    val textShadow: Boolean = true,
    val canvasReadouts: Boolean = false,
    // Snapshot only the visible order. Restoring it must never change lock or presentation.
    val customMetrics: List<HudMetric>? = null,
) {
    fun sanitized(): HudProfile = copy(
        scale = scale.takeIf { it.isFinite() }?.coerceIn(0.85f, 1.25f) ?: 1f,
        opacity = opacity.takeIf { it.isFinite() }?.coerceIn(0f, 0.95f) ?: 0.76f,
        textScale = textScale.takeIf { it.isFinite() }?.coerceIn(0.75f, 1.55f) ?: 1f,
        metrics = metrics.ifEmpty { HudMetric.defaults },
        customMetrics = customMetrics?.distinct()?.take(HudLayout.RIBBON.metricLimit())?.ifEmpty { null },
        metricOrder = (metricOrder.distinct() + HudMetric.entries).distinct(),
    )

    /**
     * Shared policy for both overlay and engine-side HUD readouts.
     * Layouts must never claim metrics that are clipped or not rendered.
     */
    fun selectedMetrics(): List<HudMetric> {
        val enabled = metrics.ifEmpty { HudMetric.defaults }
        val supported = layout.supportedMetrics()
        val limit = layout.metricLimit()
        return buildList(limit) {
            // Complete the order for old/corrupt settings without allocating a
            // sanitized profile or a full supported-metric set on every lookup.
            for (metric in metricOrder) {
                if (metric in enabled && metric in supported && metric !in this) add(metric)
                if (size == limit) break
            }
            if (size < limit) for (metric in HudMetric.entries) {
                if (metric in enabled && metric in supported && metric !in this) add(metric)
                if (size == limit) break
            }
        }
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

    fun replaceSlot(old: HudMetric, replacement: HudMetric): HudProfile {
        val fields = selectedMetrics()
        if (old !in fields || replacement in fields) return this
        val order = fields.map { if (it == old) replacement else it }
        return copy(metrics = order.toSet(), metricOrder = order + metricOrder).sanitized()
    }

    fun restoreCustom(): HudProfile {
        val saved = customMetrics?.takeIf { it.isNotEmpty() } ?: return this
        return copy(metrics = saved.toSet(), metricOrder = saved + metricOrder,
            customMetrics = null).sanitized()
    }

    /** Reorder visible slots in one transaction on drop. Preserve hidden metric order. */
    fun moveMetricTo(metric: HudMetric, index: Int): HudProfile {
        val current = selectedMetrics()
        val at = current.indexOf(metric)
        if (at < 0 || index !in current.indices || at == index) return this
        val updated = current.toMutableList()
        updated.add(index, updated.removeAt(at))
        return copy(metricOrder = updated + metricOrder.filterNot { it in updated }).sanitized()
    }

    fun moveMetric(metric: HudMetric, direction: Int): HudProfile =
        moveMetricTo(metric, selectedMetrics().indexOf(metric) + direction.coerceIn(-1, 1))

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
    private var cachedSnapshot: List<Point>? = null

    fun add(id: Long, sample: DeviceSample?) {
        if (id != sessionId) {
            points.clear()
            cachedSnapshot = null
            lastTimeMs = Long.MIN_VALUE
            sessionId = id
        }
        val timestamp = sample?.observedElapsedMs ?: sample?.observedAtMs
        if (sample == null || timestamp == null || timestamp <= lastTimeMs) return
        lastTimeMs = timestamp
        cachedSnapshot = null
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
        cachedSnapshot = null
        sessionId = null
        lastTimeMs = Long.MIN_VALUE
    }

    fun snapshot(): List<Point> = cachedSnapshot ?: java.util.Collections.unmodifiableList(points.toList())
        .also { cachedSnapshot = it }
}

/** Whole-window alpha for touch-through; panel opacity is an independent visual setting. */
fun hudWindowAlpha(locked: Boolean, platformMaximum: Float): Float {
    if (!locked) return 1f
    val safeMaximum = platformMaximum.takeIf { it.isFinite() && it in 0f..1f } ?: .8f
    return (safeMaximum - .01f).coerceIn(0f, 1f)
}

/** Panel opacity is a requested effective backdrop, not a way to bypass
 * Android's obscuring-opacity gate. Compensate for multiplication by window
 * alpha while leaving the WindowManager alpha itself unchanged. */
fun hudPanelPaintAlpha(requested: Float, windowAlpha: Float): Float {
    val desired = requested.takeIf { it.isFinite() }?.coerceIn(0f, .95f) ?: .85f
    val window = windowAlpha.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 1f
    return if (window <= 0f) 0f else (desired / window).coerceIn(0f, 1f)
}
