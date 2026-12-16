package com.locutus5382.heimdall.engine.duko

/** Launch-to-end bounds only. Neither boundary identifies individual frame times. */
data class SessionClock private constructor(val start: Long,val end: Long) {
    fun overlapMs(other: SessionClock): Long =
        (minOf(end,other.end) - maxOf(start,other.start)).coerceAtLeast(0L)

    companion object {
        fun from(start: Long?,end: Long?): SessionClock? {
            // Reject seconds, monotonic clocks, reversed ranges and unsupported dates.
            if (start == null || end == null || start !in 946684800000L..4102444799999L ||
                end <= start || end > 4102444799999L) return null
            return SessionClock(start,end)
        }
    }
}
