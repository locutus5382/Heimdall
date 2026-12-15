package com.locutus5382.heimdall.engine

/** Next-session choices; historic stored cadence is not normalized. */
object RecordingCadence {
    val options = (500L..5_000L step 500L).toList()
    fun normalize(value: Long): Long = value.takeIf { it in options } ?: 3_000L
    fun alertFreshnessMs(intervalMs: Long): Long =
        maxOf(4_000L, intervalMs.coerceIn(1_000L, 60_000L) + 2_000L)
    fun readingFreshnessMs(intervalMs: Long): Long =
        maxOf(5_000L, intervalMs.coerceIn(1_000L, 60_000L) + 2_000L)
}
