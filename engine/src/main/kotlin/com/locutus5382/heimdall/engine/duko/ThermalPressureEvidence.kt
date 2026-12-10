package com.locutus5382.heimdall.engine.duko

/** Android headroom is normalized pressure, not percent free or degrees C.
 * 1.0 is the severe threshold; larger values may indicate more pressure.
 * Sparse readings are never carried forward, interpolated, or converted to time. */
data class ThermalPressureReport(
    val validStatusSamples: Long,
    val peakStatus: Int?,
    val moderateOrHigherSamples: Long,
    val severeOrHigherSamples: Long,
    val headroomObservations: Long,
    val peakHeadroom: Double?,
    val latestHeadroom: Double?,
    val latestHeadroomElapsedMs: Long?,
    val severeThresholdObservations: Long,
    val moderateOrHigherWithCapSamples: Long,
    val severeOrHigherWithCapSamples: Long,
) {
    val severeThresholdMargin: Double? get() = peakHeadroom?.let { 1.0 - it }
}

/** Constant-space, single-pass evidence, scoped to the selected recording window. */
class ThermalPressureAccumulator(private val window: DukoWindow) {
    private var lastTick: Long? = null
    private var statusCount = 0L
    private var peakStatus: Int? = null
    private var moderate = 0L
    private var severe = 0L
    private var headroomCount = 0L
    private var peak: Double? = null
    private var latest: Double? = null
    private var latestAt: Long? = null
    private var severeHeadroom = 0L
    private var moderateCap = 0L
    private var severeCap = 0L

    fun accept(
        elapsedMs: Long, status: Int?, headroom: Double?, headroomElapsedMs: Long?,
        activeLimits: Map<String, Long>, hardwareLimits: Map<String, Long>,
    ) {
        if (elapsedMs !in window.startMs..window.endMs ||
            lastTick?.let { elapsedMs <= it } == true) return
        lastTick = elapsedMs
        val validStatus = status?.takeIf { it in 0..6 }
        if (validStatus != null) {
            statusCount++
            peakStatus = maxOf(peakStatus ?: validStatus, validStatus)
            if (validStatus >= 2) {
                moderate++
                // Same-row co-occurrence only; no assertion of cap cause.
                val cap = activeLimits.any { (id, active) ->
                    val hardware = hardwareLimits[id]
                    hardware != null && active > 0L && hardware > active
                }
                if (cap) moderateCap++
                if (validStatus >= 3) {
                    severe++
                    if (cap) severeCap++
                }
            }
        }
        // The recorder stores the source observation timestamp only for a
        // new valid Android API query. Reject unproven legacy/cached values.
        if (headroomElapsedMs != elapsedMs || headroom == null ||
            !headroom.isFinite() || headroom < 0.0) return
        headroomCount++
        peak = maxOf(peak ?: headroom, headroom)
        latest = headroom
        latestAt = headroomElapsedMs
        if (headroom >= 1.0) severeHeadroom++
    }

    fun result() = ThermalPressureReport(
        statusCount, peakStatus, moderate, severe, headroomCount, peak,
        latest, latestAt, severeHeadroom, moderateCap, severeCap,
    )
}
