package com.locutus5382.heimdall.engine.duko

import java.util.Locale

/** Explicitly linked session aggregates. Never map these onto a sensor timeline. */
data class LinkedFps(
    val source: Source, val titleId: String?, val seconds: Long,
    val fps: Double?, val low: Double? = null, val complete: Boolean = true
) {
    enum class Source { PEANUTS, XENDROID }
    private val guest get() = source == Source.XENDROID
    init {
        require(seconds >= 0)
        require(titleId == null || titleId.matches(Regex(if (guest) "[0-9A-F]{8}" else "[0-9A-F]{16}")))
        require(fps == null || fps.isFinite() && fps in 0.0..1000.0)
        require(low == null || low.isFinite() && low in 0.0..1000.0)
        require(!guest || (low == null && (fps == null || (fps <= 240 && fps % 1.0 == 0.0))))
    }
    fun encode() = listOf("1", source.name, titleId ?: "-", seconds, fps ?: "-", low ?: "-", complete).joinToString("|")
    fun label(): String {
        fun number(n: Double?) = n?.let { String.format(Locale.US,"%.1f",it) } ?: "—"
        return if (guest) "Xendroid+ · Guest median " + (if (fps == 240.0) "240+" else number(fps)) +
            " FPS · ${seconds}s sampled" + if (complete) "" else " · incomplete"
        else "Peanuts · ${seconds}s · Avg ${number(fps)} FPS · 1% low ${number(low)} FPS"
    }

    companion object {
        fun decode(value: String?): LinkedFps? = runCatching {
            val p = requireNotNull(value).split('|')
            require(p.size == 7 && p[0] == "1")
            fun field(i: Int) = p[i].takeUnless { it == "-" }
            LinkedFps(Source.valueOf(p[1]), field(2), p[3].toLong(), field(4)?.toDouble(),
                field(5)?.toDouble(), p[6].toBooleanStrict())
        }.getOrNull()

        fun difference(a: LinkedFps?, b: LinkedFps?, allowed: Boolean = true): String {
            if (a == null || b == null) return "Link both reports to compare FPS."
            if (!allowed) return "FPS difference withheld for this comparison."
            if (a.source != b.source) return "Average and median FPS cannot be compared."
            if (a.titleId == null || a.titleId != b.titleId) return "Different or unknown title IDs."
            if (!a.complete || !b.complete || a.seconds == 0L || b.seconds == 0L) return "Incomplete session data."
            val guest = a.source == Source.XENDROID
            if (guest && (a.fps == 240.0 || b.fps == 240.0)) return "Guest median reached the 240+ bin."
            fun change(x: Double?, y: Double?, metric: String) = if (x == null || y == null) null
                else String.format(Locale.US,"%s %+.1f FPS",metric,y-x)
            val delta = listOfNotNull(change(a.fps,b.fps,if (guest) "Guest median" else "Average"),
                change(a.low,b.low,"1% low")).joinToString("   ·   ")
            return if (delta.isEmpty()) "No shared FPS measurements." else "B − A    $delta"
        }
    }
}
