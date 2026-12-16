// SPDX-License-Identifier: AGPL-3.0-only
package com.locutus5382.heimdall.ui.v2

import com.locutus5382.heimdall.engine.duko.LinkedFps

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/** User-initiated offline ZIP review. No automatic runtime access or session merge. */
@Composable
internal fun V2XendroidImportPanel(run: com.locutus5382.heimdall.recording.SavedSession? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(false) }
    var imported by remember { mutableStateOf<XendroidImportedRun?>(null) }
    var comparison by remember { mutableStateOf<XendroidImportedRun?>(null) }
    var selectingSecond by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && !loading) {
            loading = true
            val second = selectingSecond
            error = null
            scope.launch {
                try {
                    val record = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.use {
                            XendroidRunReportReader.read(it)
                        } ?: throw IllegalArgumentException("Could not open the selected file.")
                    }
                    if (second) comparison = record else imported = record
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (problem: Exception) {
                    error = if (problem is IllegalArgumentException) problem.message
                    else "Could not read the selected ZIP."
                } finally {
                    loading = false
                }
            }
        }
    }
    V2Surface {
        Column(Modifier.fillMaxWidth().padding(4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("EXTERNAL / XENDROID+ RUN REPORT", color = V2Palette.cyan)
            Text("Select a ZIP exported by Xendroid+ using Share run report. " +
                "This reads one run-report.json locally. Linking saves only a summary.", color = V2Palette.muted, fontSize = 12.sp)
            OutlinedButton(
                enabled = !loading,
                onClick = {
                    selectingSecond = false
                    picker.launch(arrayOf("application/zip",
                        "application/x-zip-compressed", "application/octet-stream"))
                }
            ) { Text(if (loading) "READING REPORT…" else if (imported == null) "SELECT XENDROID ZIP / A" else "REPLACE REPORT A",
                color = V2Palette.cyan) }
            if (imported != null) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(enabled = !loading, onClick = {
                        selectingSecond = true
                        picker.launch(arrayOf("application/zip", "application/x-zip-compressed",
                            "application/octet-stream"))
                    }, modifier = Modifier.weight(1f)) {
                        Text(if (comparison == null) "ADD REPORT B" else "REPLACE B",
                            color = V2Palette.runB)
                    }
                    if (comparison != null) {
                        OutlinedButton(enabled = !loading, onClick = {
                            comparison = null
                            error = null
                        }) { Text("REMOVE B", color = V2Palette.muted) }
                    }
                }
            }
            error?.let { Text(it, color = V2Palette.coral, fontSize = 12.sp) }
            imported?.let { record ->
                val frame = record.bounds
                val guest = record.guest
                val summary = "Xendroid+ · " + (guest?.let { "Guest median ${it.label} · ${it.seconds}s sampled" }
                    ?: "${frame.measuredGuestFrames} guest frames · FPS unavailable")
                val fps = guest?.let { LinkedFps(LinkedFps.Source.XENDROID, record.titleId,
                    it.seconds, it.median.toDouble(), complete = record.runState == "ENDED") }
                val local = run?.takeIf { it.reason=="COMPLETED" }?.let {
                    com.locutus5382.heimdall.engine.duko.SessionClock.from(it.startedAtMs,it.endedAtMs)
                }
                val overlap = local?.let { record.clock?.overlapMs(it) }
                val timing = when {
                    overlap == null -> "Overlap unknown"
                    overlap == 0L -> "No clock overlap"
                    overlap < 1000L -> "Overlap <1s"
                    else -> "Overlap " + formatV2Time(overlap)
                }
                record.clock?.let {
                    val fmt = java.text.SimpleDateFormat("dd MMM yyyy HH:mm:ss", Locale.getDefault())
                    Text("Xendroid+ · " + fmt.format(java.util.Date(it.start)) + " – " +
                        fmt.format(java.util.Date(it.end)) + " · local time",color=V2Palette.muted,fontSize=12.sp)
                }
                if (run != null) Text(timing + " · Session clocks only. FPS covers the whole import.",
                    color=if (overlap==0L) V2Palette.yellow else V2Palette.cyan,fontSize=12.sp)
                LinkedReport(run, timing + " · " + (fps?.label() ?: summary), fps)
                Text(summary, color = V2Palette.cyan)
                Text("REPORT A / GAME TITLE ID / " + (record.titleId ?: "NOT PROVIDED"),
                    color = V2Palette.text)
                Text("RUN / " + record.runState + "  ·  " +
                    frame.measuredGuestFrames + " measured guest frames",
                    color = V2Palette.muted)
                record.upstreamBuild?.let {
                    Text("XENDROID BUILD / " + it, color = V2Palette.muted,
                        fontSize = 11.sp)
                }
                Text("MEDIAN " + frame.formatUpperBound(frame.medianUpperMs) +
                    "  ·  P95 " + frame.formatUpperBound(frame.p95UpperMs),
                    color = V2Palette.cyan)
                Text("P99 " + frame.formatUpperBound(frame.p99UpperMs) +
                    "  ·  P99.9 " + frame.formatUpperBound(frame.p999UpperMs),
                    color = V2Palette.cyan)
                Text("FRAME-TIME DISTRIBUTION", color = V2Palette.text, fontSize = 12.sp)
                frame.bands.forEach { band ->
                    val ratio = (band.frames.toDouble() / frame.measuredGuestFrames).coerceIn(0.0, 1.0)
                    val label = band.upperExclusiveMs?.let { "${band.lowerMs}–<$it ms" }
                        ?: "≥${band.lowerMs} ms"
                    val percent = if (band.frames > 0L && ratio < 0.001) "<0.1%"
                        else String.format(Locale.ROOT, "%.1f%%", ratio * 100)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(label, Modifier.weight(1f), color = V2Palette.muted, fontSize = 11.sp)
                        Text("${band.frames} · $percent", color = V2Palette.text, fontSize = 11.sp)
                    }
                    Box(Modifier.fillMaxWidth().height(5.dp).background(V2Palette.muted.copy(alpha = 0.16f))) {
                        if (band.frames > 0L) {
                            Box(Modifier.fillMaxWidth(ratio.toFloat()).height(5.dp)
                                .background(if (band.lowerMs >= 50) V2Palette.coral else V2Palette.cyan))
                        }
                    }
                }
                if (frame.measuredGuestFrames < 1000L) {
                    Text("Fewer than 1,000 intervals: P99.9 is a coarse tail indicator, " +
                        "not a stable estimate of rare stalls.", color = V2Palette.muted, fontSize = 11.sp)
                }
                Text("Bands count measured intervals, not consecutive stutter events.",
                    color = V2Palette.muted, fontSize = 11.sp)
                comparison?.let { other ->
                    val b = other.bounds
                    Text("A / B FRAME-TIME COMPARISON", color = V2Palette.text, fontSize = 12.sp)
                    Text("B / " + (other.titleId ?: "TITLE UNKNOWN") + " · " + other.runState +
                        " · " + (other.upstreamBuild ?: "BUILD UNKNOWN"),
                        color = V2Palette.muted, fontSize = 11.sp)
                    val sameTitle = record.titleId != null && record.titleId == other.titleId
                    Text(if (sameTitle) "Same declared title; scene, settings and workload are not verified."
                        else "Titles differ or are unknown. Treat these as separate workloads.",
                        color = V2Palette.muted, fontSize = 11.sp)
                    comparisonRow("METRIC", "REPORT A", "REPORT B")
                    comparisonRow("Guest median", guest?.label ?: "—", other.guest?.label ?: "—")
                    comparisonRow("Intervals", frame.measuredGuestFrames.toString(), b.measuredGuestFrames.toString())
                    comparisonRow("Median", frame.formatUpperBound(frame.medianUpperMs), b.formatUpperBound(b.medianUpperMs))
                    comparisonRow("P95", frame.formatUpperBound(frame.p95UpperMs), b.formatUpperBound(b.p95UpperMs))
                    comparisonRow("P99", frame.formatUpperBound(frame.p99UpperMs), b.formatUpperBound(b.p99UpperMs))
                    comparisonRow("P99.9", frame.formatUpperBound(frame.p999UpperMs), b.formatUpperBound(b.p999UpperMs))
                    fun share(count: Long, total: Long): String {
                        val ratio = count.toDouble() / total
                        return if (count > 0L && ratio < 0.001) "<0.1%"
                            else String.format(Locale.ROOT, "%.1f%%", ratio * 100)
                    }
                    frame.bands.zip(b.bands).forEach { (left, right) ->
                        val label = left.upperExclusiveMs?.let { "${left.lowerMs}–<$it ms" }
                            ?: "≥${left.lowerMs} ms"
                        comparisonRow(label, share(left.frames, frame.measuredGuestFrames),
                            share(right.frames, b.measuredGuestFrames))
                        val aShare = left.frames.toDouble() / frame.measuredGuestFrames
                        val bShare = right.frames.toDouble() / b.measuredGuestFrames
                        listOf(aShare to V2Palette.cyan, bShare to V2Palette.runB).forEach { (ratio, tint) ->
                            Box(Modifier.fillMaxWidth().height(4.dp).background(V2Palette.border)) {
                                if (ratio > 0) Box(Modifier.fillMaxWidth(ratio.toFloat().coerceIn(0f, 1f))
                                    .height(4.dp).background(tint))
                            }
                        }
                        val pp = (bShare - aShare) * 100
                        Text(String.format(Locale.ROOT, "B−A: %+.2f pp", pp),
                            color = V2Palette.amber, fontSize = 10.sp)
                    }
                    if (b.measuredGuestFrames < 1000L) {
                        Text("Report B has fewer than 1,000 intervals; P99.9 is coarse.",
                            color = V2Palette.muted, fontSize = 11.sp)
                    }
                    Text("No winner is inferred from unverified imports. Shares are normalized to each report's own interval count.",
                        color = V2Palette.muted, fontSize = 11.sp)
                }
                Text("Histogram bounds only. No event order or clock alignment. " +
                    "User-supplied evidence is not authenticated or time-aligned " +
                    "with device recordings; no cross-runtime winner is inferred.",
                    color = V2Palette.muted, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun comparisonRow(label: String, a: String, right: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, Modifier.weight(1f), color = V2Palette.muted, fontSize = 11.sp)
        Text(a, Modifier.weight(1f), color = V2Palette.cyan, fontSize = 11.sp)
        Text(right, Modifier.weight(1f), color = V2Palette.runB, fontSize = 11.sp)
    }
}
