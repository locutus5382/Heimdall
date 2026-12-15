// SPDX-License-Identifier: AGPL-3.0-only
package com.locutus5382.heimdall.ui.v2

import com.locutus5382.heimdall.engine.duko.LinkedFps

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun V2ExternalReportPanel(run: com.locutus5382.heimdall.recording.SavedSession? = null) {
    var source by rememberSaveable { mutableStateOf("Peanuts") }
    V2Surface {
        Text("EXTERNAL PERFORMANCE EVIDENCE", color = V2Palette.cyan, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Peanuts", "Xendroid+").forEach { label ->
                FilterChip(selected = source == label, onClick = { source = label },
                    label = { Text(label) })
            }
        }
        Text("Imported reports are unverified. Only explicitly linked summaries are saved.",
            color = V2Palette.muted, fontSize = 11.sp)
    }
    if (source == "Peanuts") V2PeanutsImportPanel(run) else V2XendroidImportPanel(run)
}

@Composable
private fun V2PeanutsImportPanel(run: com.locutus5382.heimdall.recording.SavedSession?) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var a by remember { mutableStateOf<PeanutsImportedRun?>(null) }
    var b by remember { mutableStateOf<PeanutsImportedRun?>(null) }
    var x by remember { mutableStateOf<XendroidImportedRun?>(null) }
    var target by rememberSaveable { mutableStateOf("A") }
    var busy by remember { mutableStateOf(false) }
    var issue by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && !busy) {
            val slot = target
            busy = true
            issue = null
            scope.launch {
                try {
                    if (slot == "X") {
                        val record = withContext(Dispatchers.IO) {
                            context.contentResolver.openInputStream(uri)?.use(XendroidRunReportReader::read)
                                ?: error("Cannot open ZIP.")
                        }
                        x = record; b = null
                    } else {
                        val record = withContext(Dispatchers.IO) {
                            context.contentResolver.openInputStream(uri)?.use(PeanutsRunReportReader::read)
                                ?: error("Cannot open JSON.")
                        }
                        if (slot == "A") a = record else { b = record; x = null }
                    }
                } catch (cancel: CancellationException) { throw cancel }
                catch (e: Exception) { issue = if (e is IllegalArgumentException) e.message else "Unable to read report." }
                finally { busy = false }
            }
        }
    }
    fun choose(slot: String) {
        target = slot
        picker.launch(if (slot == "X") arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")
            else arrayOf("application/json", "text/plain", "application/octet-stream"))
    }
    V2Surface {
        Text("PEANUTS NATIVE / SESSION REPORT V1", color = V2Palette.cyan, fontWeight = FontWeight.Bold)
        Text("In Peanuts: quick menu → Peanuts tab → Session report → Export. Save the JSON and select it here.",
            color = V2Palette.muted, fontSize = 12.sp)
        OutlinedButton(enabled = !busy, onClick = { choose("A") }) {
            Text(if (busy) "READING…" else if (a == null) "SELECT JSON / A" else "REPLACE A")
        }
        if (a != null) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                OutlinedButton(enabled = !busy, onClick = { choose("B") }) { Text("SELECT PEANUTS B") }
                OutlinedButton(enabled = !busy, onClick = { choose("X") }) { Text("SELECT XENDROID ZIP / B") }
                if (b != null || x != null) OutlinedButton(enabled = !busy, onClick = { b = null; x = null }) { Text("REMOVE B") }
            }
        }
        issue?.let { Text(it, color = V2Palette.amber, fontSize = 12.sp) }
        Text("Link a summary below to retain it after leaving this screen.",
            color = V2Palette.muted, fontSize = 10.sp)
    }
    a?.let { first ->
        val fps = LinkedFps(LinkedFps.Source.PEANUTS, first.titleId, first.playedSeconds,
            first.fpsAverage, first.reportedLow1)
        LinkedReport(run, fps.label(), fps)
        PeanutsSummary(first, "REPORT A", V2Palette.cyan)
        b?.let { second ->
            PeanutsSummary(second, "REPORT B", V2Palette.runB)
            PeanutsComparison(first, second)
        }
        x?.let { other ->
            V2Surface {
                Text("MIXED SOURCE / SIDE BY SIDE", color = V2Palette.cyan, fontWeight = FontWeight.Bold)
                Text("A · Peanuts: " + first.name, color = V2Palette.cyan)
                Text("Average FPS " + pnValue(first.fpsAverage) + " · Reported 1% low " + pnValue(first.reportedLow1), color = V2Palette.text)
                Text("B · Xendroid+ / " + (other.titleId ?: "Title unknown"), color = V2Palette.runB)
                other.guest?.let { Text("Guest median ${it.label} · ${it.seconds}s sampled", color = V2Palette.text) }
                Text("Measured guest intervals " + other.bounds.measuredGuestFrames, color = V2Palette.text)
                Text("Median " + other.bounds.formatUpperBound(other.bounds.medianUpperMs) +
                    " · P99 " + other.bounds.formatUpperBound(other.bounds.p99UpperMs), color = V2Palette.text)
                Text("Different frame definitions and statistics. No numerical FPS delta, shared histogram, automatic title match or winner.",
                    color = V2Palette.amber, fontSize = 11.sp)
            }
        }
    }
}

private fun pnValue(value: Double?, unit: String = "") = value?.let { formatV2Number(it) + unit } ?: "—"

@Composable
private fun PeanutsSummary(run: PeanutsImportedRun, label: String, tint: Color) {
    V2Surface {
        Text(label + " · PEANUTS NATIVE", color = tint, fontWeight = FontWeight.Bold)
        Text(run.name, color = V2Palette.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Text(listOfNotNull(run.titleId, run.gameVersion, run.appVersion, run.device, run.android?.let { "Android " + it }).joinToString(" · "),
            color = V2Palette.muted, fontSize = 11.sp)
        Text("Reported duration " + formatV2Time(run.playedSeconds * 1000), color = V2Palette.text)
        val facts = listOf("AVERAGE FPS" to pnValue(run.fpsAverage), "REPORTED 1% LOW" to pnValue(run.reportedLow1),
            "STUTTERS" to (run.stutters?.toString() ?: "—"), "AVG BAT DRAW" to pnValue(run.wattsAverage, " W"),
            "ENERGY USED" to pnValue(run.energyWh, " Wh"), "PEAK SOC" to pnValue(run.peakSocC, "°C"))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val cols = if (maxWidth >= 450.dp) 3 else 2
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                facts.chunked(cols).forEach { group ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        group.forEach { (name, value) ->
                            Column(Modifier.weight(1f).background(V2Palette.background, RoundedCornerShape(8.dp)).padding(8.dp)) {
                                Text(name, color = V2Palette.muted, fontSize = 10.sp)
                                Text(value, color = tint, fontSize = 19.sp)
                            }
                        }
                    }
                }
            }
        }
        run.driver?.let { Text("Driver: " + it, color = V2Palette.muted, fontSize = 11.sp) }
        run.settings?.let { Text("Reported settings: " + it, color = V2Palette.muted, fontSize = 11.sp) }
        Text("FPS HISTORY / RETAINED POINT ORDER", color = tint, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
        PeanutsHistory(run.fpsHistory, tint)
        Text("Reported FPS samples or compressed minima per retained stretch; up to 120 points, history may omit early play. No exact timestamps or raw frame intervals. Null points remain gaps; a compressed stretch can conceal internal gaps.",
            color = V2Palette.muted, fontSize = 11.sp)
        Text("1% low is the runtime's histogram-derived estimate (open tail ≥100 ms). Stutters use its own >50 ms and >2.5× median rule; power/energy are its battery estimates.",
            color = V2Palette.amber, fontSize = 11.sp)
    }
}

@Composable
private fun PeanutsHistory(points: List<Double?>, tint: Color) {
    if (points.none { it != null }) {
        Text("No FPS history available.", color = V2Palette.muted); return
    }
    val top = maxOf(1.0, points.filterNotNull().maxOrNull() ?: 1.0)
    Text("Scale 0–" + formatV2Number(top) + " FPS", color = V2Palette.muted, fontSize = 10.sp)
    Canvas(Modifier.fillMaxWidth().height(135.dp).background(V2Palette.background, RoundedCornerShape(8.dp))) {
        fun point(i: Int, v: Double) = Offset(size.width * i / maxOf(1, points.lastIndex),
            size.height * (1f - (v / top).toFloat()))
        repeat(5) { tick ->
            val y = size.height * tick / 4
            drawLine(V2Palette.border, Offset(0f, y), Offset(size.width, y), .6.dp.toPx())
        }
        points.forEachIndexed { i, value ->
            if (value != null) {
                val prior = points.getOrNull(i - 1)
                if (prior != null) drawLine(tint, point(i - 1, prior), point(i, value), 1.5.dp.toPx())
                else drawCircle(tint, 2.dp.toPx(), point(i, value))
            }
        }
    }
    Text("First retained point → latest", color = V2Palette.muted, fontSize = 10.sp)
}

@Composable
private fun PeanutsComparison(a: PeanutsImportedRun, b: PeanutsImportedRun) {
    val sameTitle = a.titleId != null && a.titleId == b.titleId
    V2Surface {
        Text("PEANUTS A/B / REPORTED VALUES", color = V2Palette.cyan, fontWeight = FontWeight.Bold)
        Text(if (sameTitle) "Same declared title; scene, settings and coverage remain unverified."
            else "Different or unknown titles. Deltas suppressed.", color = V2Palette.amber, fontSize = 11.sp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("METRIC", Modifier.weight(1.6f), color = V2Palette.muted, fontSize = 10.sp)
            Text("A", Modifier.weight(1f), color = V2Palette.cyan, fontSize = 10.sp)
            Text("B", Modifier.weight(1f), color = V2Palette.runB, fontSize = 10.sp)
            Text("B−A", Modifier.weight(1f), color = V2Palette.amber, fontSize = 10.sp)
        }
        val metrics = listOf(Triple("Average FPS", a.fpsAverage, b.fpsAverage),
            Triple("Reported 1% low", a.reportedLow1, b.reportedLow1),
            Triple("Average battery W", a.wattsAverage, b.wattsAverage),
            Triple("Energy Wh", a.energyWh, b.energyWh),
            Triple("Peak SoC °C", a.peakSocC, b.peakSocC),
            Triple("Reported stutters", a.stutters?.toDouble(), b.stutters?.toDouble()))
        metrics.forEach { (label, left, right) ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(label, Modifier.weight(1.6f), color = V2Palette.muted, fontSize = 11.sp)
                Text(pnValue(left), Modifier.weight(1f), color = V2Palette.cyan, fontSize = 12.sp)
                Text(pnValue(right), Modifier.weight(1f), color = V2Palette.runB, fontSize = 12.sp)
                val d = if (sameTitle && label !in listOf("Energy Wh", "Reported stutters") && left != null && right != null) right - left else null
                Text(d?.let { (if (it > 0) "+" else "") + formatV2Number(it) } ?: "—",
                    Modifier.weight(1f), color = V2Palette.amber, fontSize = 11.sp)
            }
            if (left != null && right != null && left >= 0 && right >= 0 && maxOf(left, right) > 0) {
                val scale = maxOf(left, right)
                listOf(left to V2Palette.cyan, right to V2Palette.runB).forEach { (v, tint) ->
                    Box(Modifier.fillMaxWidth().height(4.dp).background(V2Palette.border)) {
                        if (v > 0) Box(Modifier.fillMaxWidth((v / scale).toFloat()).height(4.dp).background(tint))
                    }
                }
            }
        }
        Text("B−A descriptive differences only. Totals depend on duration; no normalized stutter rate without active-frame coverage. No performance winner inferred.",
            color = V2Palette.muted, fontSize = 11.sp)
    }
}
