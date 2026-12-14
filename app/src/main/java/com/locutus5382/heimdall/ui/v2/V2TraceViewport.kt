package com.locutus5382.heimdall.ui.v2

import com.locutus5382.heimdall.engine.duko.DukoWindow

/**
 * A read-only viewport over the already analyzed (and immutable) DUKO time
 * window. This must not trigger new sampling or a new database analysis.
 */
internal fun traceViewport(
    full: DukoWindow, zoom: Int, startFraction: Float,
): DukoWindow {
    val safeZoom = zoom.coerceIn(1, 8)
    if (safeZoom == 1) return full
    val span = (full.durationMs / safeZoom).coerceAtLeast(1L)
    val rawFraction = startFraction.takeIf { it.isFinite() } ?: 0f
    val start = full.startMs + (full.durationMs * rawFraction.coerceIn(
        0f, 1f - 1f / safeZoom).toDouble()).toLong()
    val boundedStart = start.coerceIn(full.startMs, full.endMs - span)
    return DukoWindow(boundedStart, boundedStart + span)
}

/** Put the selected real-data timestamp at the viewport midpoint where
 * possible; at the two ends of the run the window stays fully in-bounds.
 */
internal fun traceStartAroundCursor(cursorFraction: Float, zoom: Int): Float {
    val safeZoom = zoom.coerceIn(1, 8)
    val current = cursorFraction.takeIf { it.isFinite() } ?: 0f
    return (current.coerceIn(0f, 1f) - .5f / safeZoom)
        .coerceIn(0f, 1f - 1f / safeZoom)
}

internal fun traceTimeAtPosition(
    viewport: DukoWindow, chartFraction: Float,
): Long = viewport.startMs + (viewport.durationMs *
    chartFraction.coerceIn(0f, 1f).toDouble()).toLong()

internal fun tracePositionAtTime(
    viewport: DukoWindow, timestamp: Long,
): Float = ((timestamp - viewport.startMs).toDouble() /
    viewport.durationMs.coerceAtLeast(1L)).toFloat().coerceIn(0f, 1f)

/** Keep an already-visible cursor inside its existing zoom window. Moving
 * a cursor outside the viewport pans only as far as needed to reveal it. */
internal fun traceStartKeepingCursor(start: Float, cursor: Float, zoom: Int): Float {
    val span = 1f / zoom.coerceIn(1, 8)
    val limit = 1f - span
    val current = (start.takeIf { it.isFinite() } ?: 0f).coerceIn(0f, limit)
    val point = (cursor.takeIf { it.isFinite() } ?: 0f).coerceIn(0f, 1f)
    return when {
        point < current -> point
        point > current + span -> point - span
        else -> current
    }.coerceIn(0f, limit)
}

internal fun tracePanStart(start: Float, zoom: Int, direction: Int): Float {
    val span = 1f / zoom.coerceIn(1, 8)
    return ((start.takeIf { it.isFinite() } ?: 0f) + direction.coerceIn(-1, 1) * span / 2f)
        .coerceIn(0f, 1f - span)
}
