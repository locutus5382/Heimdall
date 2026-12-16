package com.locutus5382.heimdall.engine

/** Fixed space per mode. Never keep raw samples or reference a recording. */
data class BackgroundMemory(
    val count: Long = 0, val totalKiB: Long = 0, val peakKiB: Long = 0
) {
    fun add(kib: Long): BackgroundMemory =
        if (kib <= 0) this else BackgroundMemory(count + 1, totalKiB + kib, maxOf(peakKiB, kib))

    fun summary(): String = if (count == 0L) "No samples" else
        java.lang.String.format(java.util.Locale.US, "%.1f avg / %.1f peak MiB · n=%d",
            totalKiB / 1024.0 / count, peakKiB / 1024.0, count)
}

fun releaseBackgroundCaches(level: Int, visible: Boolean) = !visible && level >= 10

/** One fully occupied core = 100%. Sum deltas so shorter intervals don't dominate. */
data class ProcessLoad(val cpuMs: Long = 0, val wallMs: Long = 0) {
    fun add(cpu: Long, elapsed: Long) =
        if (cpu < 0 || elapsed <= 0) this else ProcessLoad(cpuMs + cpu, wallMs + elapsed)
    fun summary() = if (wallMs == 0L) "" else
        java.lang.String.format(java.util.Locale.US," · CPU %.1f%% (%ds)",100.0 * cpuMs / wallMs,wallMs/1000)
}

/** A4 RGB565 raster budget. Vector PDF is independent of this limit. */
fun reportRasterScale(pages: Int): Float {
    require(pages in 1..12)
    return minOf(2f, kotlin.math.sqrt(12.0 * 1024 * 1024 / (596 * 842 * 2 * pages)).toFloat())
}

/** Within-session process PSS difference. This includes all activity in the process. */
fun BackgroundMemory.deltaFromHidden(hidden: BackgroundMemory?): String {
    if (count < 2 || hidden == null || hidden.count < 2) return ""
    val diff = totalKiB.toDouble()/count - hidden.totalKiB.toDouble()/hidden.count
    return java.lang.String.format(java.util.Locale.US," · %+.1f MiB vs hidden",diff/1024.0)
}
