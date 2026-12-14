package com.locutus5382.heimdall.ui.v2

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Alignment
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.locutus5382.heimdall.engine.duko.DukoWindow
import com.locutus5382.heimdall.recording.DukoFoundationReport
import kotlin.math.max

/**
 * One read-only inspection cursor for every visible chart in a session
 * analysis. Coordinates are normalized to the *active analyzed window*;
 * selecting a new range or run resets the control without changing stored rows.
 */
internal data class V2SharedTimeCursor(
    val fraction: Float,
    val onChange: (Float) -> Unit,
    val zoom: Int = 1,
    val onZoom: (Int) -> Unit = {},
    val viewportStart: Float? = null,
    val onPan: (Int) -> Unit = {},
)

internal val LocalV2SharedTimeCursor = compositionLocalOf<V2SharedTimeCursor?> { null }

internal fun windowTimeForFraction(window: DukoWindow, fraction: Float): Long =
    window.startMs + (window.durationMs *
        fraction.coerceIn(0f, 1f).toDouble()).toLong()

internal fun windowFractionForTime(window: DukoWindow, timeMs: Long): Float =
    ((timeMs - window.startMs).toDouble() /
        window.durationMs.coerceAtLeast(1L).toDouble()).toFloat().coerceIn(0f, 1f)

/** Step exactly to an observed *chart bucket* timestamp; never manufacture a
 * 2-second timestamp that was not actually persisted in the analyzed source.
 */
internal fun recordedStep(
    sourceTimes: List<Long>, currentTime: Long, direction: Int,
): Long? = when {
    direction < 0 -> sourceTimes.lastOrNull { it < currentTime }
    direction > 0 -> sourceTimes.firstOrNull { it > currentTime }
    else -> null
}

@Composable
internal fun V2TimeExplorerToolbar(
    report: DukoFoundationReport,
    fraction: Float,
    onFractionChange: (Float) -> Unit,
) {
    val shared = LocalV2SharedTimeCursor.current
    val window = report.window
    val currentMs = windowTimeForFraction(window, fraction)
    // Derived once per evidence/window, not on every slider drag frame.
    val allTimes = remember(report) {
        report.timelines.values.asSequence()
            .flatMap { it.trace.asSequence() }
            .map { it.elapsedMs }
            .filter { it in window.startMs..window.endMs }
            .distinct().sorted().toList()
    }

    V2Surface {
        var detailOpen by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Text("TIME EXPLORER · +" + formatV2Time(currentMs - window.startMs) +
                " / " + formatV2Time(window.durationMs), color = V2Palette.text,
                fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
            androidx.compose.material3.TextButton(onClick = { detailOpen = !detailOpen }) {
                Text(if (detailOpen) "HIDE DETAILS" else "DETAILS", fontSize = 10.sp)
            }
        }
        val factor = shared?.zoom ?: 1
        val start = shared?.viewportStart ?: traceStartAroundCursor(fraction, factor)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if (shared != null) {
                listOf(1, 2, 4, 8).forEach { z ->
                    androidx.compose.material3.FilterChip(selected = factor == z,
                        onClick = { shared.onZoom(z) }, label = { Text(if (z == 1) "Full" else "${z}×", fontSize = 11.sp) })
                }
                if (factor > 1) {
                    OutlinedButton(enabled = start > 0f, onClick = { shared.onPan(-1) }) { Text("◀ PAN", fontSize = 10.sp) }
                    OutlinedButton(enabled = start < 1f - 1f / factor, onClick = { shared.onPan(1) }) { Text("PAN ▶", fontSize = 10.sp) }
                }
            }
            val previous = recordedStep(allTimes, currentMs, -1)
            val next = recordedStep(allTimes, currentMs, +1)
            OutlinedButton(enabled = previous != null, onClick = { previous?.let { onFractionChange(windowFractionForTime(window, it)) } }) {
                Text("← PREV READING", fontSize = 10.sp)
            }
            OutlinedButton(enabled = next != null, onClick = { next?.let { onFractionChange(windowFractionForTime(window, it)) } }) {
                Text("NEXT READING →", fontSize = 10.sp)
            }
        }
        Slider(value = fraction, onValueChange = { onFractionChange(it.coerceIn(0f, 1f)) },
            valueRange = 0f..1f, modifier = Modifier.fillMaxWidth())
        if (detailOpen) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            listOf("CPU LOAD", "GPU LOAD", "CPU TEMP", "GPU TEMP").forEach { key ->
                report.timelines[key]?.let { signal ->
                    val nearby = nearbyRecordedPoint(signal.trace, currentMs,
                        max(4_000L, window.durationMs / 150L + 2_000L))
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(key, color = V2Palette.muted, fontSize = 10.sp)
                        Text(nearby?.let { formatV2Number(it.value) + signal.unit } ?: "—",
                            color = when (key) {
                                "CPU LOAD" -> V2Palette.cyan
                                "GPU LOAD" -> V2Palette.violet
                                else -> V2Palette.amber
                            }, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        }
        if (detailOpen) Text("One cursor and viewport drive all chart lanes. Values are recorded bucket aggregates; gaps remain unknown.",
            color = V2Palette.muted, fontSize = 10.sp)
    }
}
