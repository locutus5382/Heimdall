package com.locutus5382.heimdall.ui.v2

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.locutus5382.heimdall.engine.duko.DukoMetric
import com.locutus5382.heimdall.ui.SessionScreenViewModel
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow

@Composable
internal fun RecordingClock(start: Long) {
    val ticks = remember(start) {
        flow {
            while (true) {
                val elapsed = (SystemClock.elapsedRealtime() - start).coerceAtLeast(0L)
                emit(elapsed)
                delay(1000L - elapsed % 1000L)
            }
        }
    }
    val elapsed by ticks.collectAsStateWithLifecycle(initialValue = SystemClock.elapsedRealtime() - start)
    Text(formatV2Time(elapsed), color = V2Palette.text, fontSize = 19.sp,
        fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium)
}

@Composable
internal fun SavedRunSummary(
    saved: com.locutus5382.heimdall.engine.RecorderStatus.Finished,
    analyze: (Long) -> Unit,
    compare: (Long) -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val hasFps = fpsEnabled()
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val summary by produceState<List<Pair<String,String>>?>(null, saved.sessionId, hasFps, lifecycle) {
        lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            val report = try {
                com.locutus5382.heimdall.recording.SessionArchive(context).dukoFoundation(saved.sessionId)
            } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
              catch (_: Exception) { null }
            val power = report?.energy?.timeWeightedDischargeWatts
            val cpu = report?.integrity?.metrics?.get(DukoMetric.CPU_TEMPERATURE)?.maximum
            val gpu = report?.integrity?.metrics?.get(DukoMetric.GPU_TEMPERATURE)?.maximum
            val fps = if (!hasFps) null else try {
                com.locutus5382.heimdall.recording.FrameMonitor.history(context,saved.sessionId)
            } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
              catch (_: Exception) { null }
            value = buildList {
                power?.let { add("Average battery draw" to (formatV2Number(it) + " W")) }
                cpu?.let { add("Peak CPU sensor" to (formatV2Number(it) + " °C")) }
                gpu?.let { add("Peak GPU sensor" to (formatV2Number(it) + " °C")) }
                if (fps != null && fps.values.isNotEmpty()) {
                    val label = if (fps.presented) "Presented FPS" else "ClusterTune FPS"
                    val basis = if (fps.intervals.rate != null) "interval mean" else "poll mean"
                    add(label to (formatV2Number(fps.rate) + " · " + basis))
                }
            }
        }
    }
    V2Surface {
        Text((if (saved.reason=="COMPLETED") "Saved run #" else "Interrupted run #") + saved.sessionId,
            color=V2Palette.text,fontWeight=FontWeight.Bold)
        Text("${saved.samples} samples",color=V2Palette.muted,fontSize=12.sp)
        val readings = summary
        if (readings == null) Text("Reading saved measurements…",color=V2Palette.muted,fontSize=12.sp)
        else readings.forEach { (name,reading) ->
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                Text(name,Modifier.weight(1f),color=V2Palette.muted,fontSize=12.sp)
                Text(reading,color=V2Palette.cyan,fontFamily=FontFamily.Monospace,fontSize=12.sp)
            }
        }
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            HorizonAction({ analyze(saved.sessionId) }) { Text("Analyze") }
            HorizonAction({ compare(saved.sessionId) }) { Text("Compare as A") }
        }
    }
}

@Composable
internal fun RecentRuns(model: SessionScreenViewModel, refreshKey: Long,
    analyze: (Long) -> Unit, compare: (Long) -> Unit, all: () -> Unit) {
    val state by model.ui.collectAsStateWithLifecycle()
    LaunchedEffect(model, refreshKey) { model.refresh(refreshKey) }
    val recent = remember(state.history) { state.history.sortedByDescending { it.startedAtMs }.take(3) }
    val names = rememberRunNames(recent)
    val dates = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Recent runs", Modifier.weight(1f), color = V2Palette.text,
            fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        HorizonAction(all) { Text("All runs  ›") }
    }
    if (recent.isEmpty()) {
        Text(when {
            state.loadingHistory -> "Loading runs…"
            state.notice != null -> "Couldn’t load recordings. Open All runs to retry."
            else -> "Start a recording here or from the HUD."
        }, color = V2Palette.muted, fontSize = 12.sp)
        return
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth >= 630.dp) 3 else if (maxWidth >= 416.dp) 2 else 1
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            recent.chunked(columns).forEach { group ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    group.forEach { run ->
                        val complete = run.reason == "COMPLETED"
                        val accent = if (complete) V2Palette.violet else V2Palette.yellow
                        if (group.size == 1 && columns > 1) {
                            Row(Modifier.weight(1f).horizonCard(accent).padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Column(Modifier.weight(1f)) {
                                    Text(run.runCaption(names), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                        color = V2Palette.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                                    Text(formatV2Time(run.endedAtMs - run.startedAtMs) + " · " + dates.format(Date(run.startedAtMs)) +
                                        if (complete) "  ·  ${run.samples} samples" else "  ·  Interrupted",
                                        color = if (complete) V2Palette.muted else accent, fontSize = 11.sp)
                                }
                                HorizonAction({ analyze(run.id) }) { Text("Analyze", color = V2Palette.cyan) }
                                HorizonAction({ compare(run.id) }) { Text("Compare") }
                            }
                        } else Column(Modifier.weight(1f).horizonCard(accent).padding(11.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(run.runCaption(names), Modifier.weight(1f), color = accent, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Text(formatV2Time(run.endedAtMs - run.startedAtMs),
                                    color = V2Palette.text, fontSize = 18.sp, fontFamily = FontFamily.Monospace)
                            }
                            Text(dates.format(Date(run.startedAtMs)), color = V2Palette.muted, fontSize = 12.sp)
                            Text(if (!complete) "Interrupted · ${run.samples} samples"
                                else "${run.samples} samples" + (run.sampleIntervalMs?.let { " · ${cadenceLabel(it)} interval" } ?: ""),
                                color = if (complete) V2Palette.subtle else accent, fontSize = 11.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                HorizonAction({ analyze(run.id) }, Modifier.weight(1f)) {
                                    Text("Analyze", color = V2Palette.cyan)
                                }
                                HorizonAction({ compare(run.id) }, Modifier.weight(1f)) { Text("Compare") }
                            }
                        }
                    }
                }
            }
        }
    }
}

// Both the small traces and expanded plot use the same time base and break at missing readings.
internal fun liveRange(points: List<LivePoint>, metric: Int): Pair<Double, Double>? {
    val values = points.mapNotNull { it.reading(metric)?.takeIf(Double::isFinite) }
    if (values.isEmpty()) return null
    if (metric < 2) return 0.0 to 100.0
    val min = values.minOrNull()!!
    val max = values.maxOrNull()!!
    val pad = maxOf(if (metric == 2) 1.0 else .25, (max - min) * .1)
    val floor = kotlin.math.floor((min - pad) * 10) / 10
    return (if (metric == 3 || metric == 4) floor.coerceAtLeast(0.0) else floor) to
        kotlin.math.ceil((max + pad) * 10) / 10
}

@Composable
internal fun LiveTrace(points: List<LivePoint>, metric: Int, interval: Long, color: Color,
    range: Pair<Double, Double>, small: Boolean) {
    if (points.size < 2) return
    val span = points.last().time - points.first().time
    if (span <= 0L) return
    val wash = remember(color) { Brush.verticalGradient(listOf(color.copy(alpha = .24f), Color.Transparent)) }
    Canvas(Modifier.fillMaxWidth().height(if (small) 23.dp else 90.dp).padding(3.dp)) {
        if (!small) repeat(3) {
            val y = size.height * (it + 1) / 4f
            drawLine(Color.White.copy(alpha = .08f), Offset(0f, y), Offset(size.width, y))
        }
        var previous: Offset? = null
        var lastTime = 0L
        val area = Path()
        points.forEachIndexed { index, point ->
            val dot = point.reading(metric)?.takeIf(Double::isFinite)?.let {
                Offset(size.width * ((point.time - points.first().time).toDouble() / span).toFloat(),
                    size.height * ((range.second - it) / (range.second - range.first)).toFloat())
            }
            if (dot != null) {
                val prior = previous
                if (prior != null && point.time - lastTime <= 2L * interval) {
                    area.reset()
                    area.moveTo(prior.x, size.height)
                    area.lineTo(prior.x, prior.y)
                    area.lineTo(dot.x, dot.y)
                    area.lineTo(dot.x, size.height)
                    area.close()
                    drawPath(area, wash)
                    drawLine(color, prior, dot, (if (small) 1.4.dp else 2.dp).toPx(), StrokeCap.Round)
                }
                if (index == points.lastIndex || prior == null) drawCircle(color, 2.dp.toPx(), dot)
            }
            previous = dot
            lastTime = point.time
        }
    }
}
