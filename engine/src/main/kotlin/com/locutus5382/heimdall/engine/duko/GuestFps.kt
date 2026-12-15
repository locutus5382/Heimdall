package com.locutus5382.heimdall.engine.duko

/** Nearest-rank median of Xendroid+ v1 rounded one-second guest readings.
 * The final bin includes samples above the cap. No frame times are inferred. */
data class GuestFps(val seconds: Long, val median: Int) {
    val label: String get() = median.toString() + (if (median == 240) "+" else "") + " FPS"
    companion object {
        fun from(bins: List<Long>): GuestFps? {
            if (bins.size !in 1..241 || bins.any { it !in 0L..2147483647L }) return null
            val total = bins.sum()
            if (total == 0L) return null
            var rank = (total + 1L) / 2L
            for ((index,count) in bins.withIndex()) {
                rank -= count
                if (rank <= 0L) return GuestFps(total,index)
            }
            return null
        }
    }
}
