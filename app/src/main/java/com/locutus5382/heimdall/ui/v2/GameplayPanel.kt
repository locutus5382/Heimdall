package com.locutus5382.heimdall.ui.v2

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.locutus5382.heimdall.engine.duko.*
import com.locutus5382.heimdall.recording.GameplayReader
import com.locutus5382.heimdall.recording.PlayResult
import com.locutus5382.heimdall.recording.PlaySource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import kotlin.math.roundToInt

internal data class ReviewRun(val id: Long,val window: DukoWindow)

@Composable
internal fun GameplayEntry(a: ReviewRun, b: ReviewRun? = null, comparable: Boolean = true) {
    var open by rememberSaveable(a.id,b?.id,a.window.startMs,a.window.endMs) { mutableStateOf(false) }
    HorizonAction({ open = true }) { Text(if (b == null) "Gameplay review" else "Gameplay A/B") }
    if (!open) return
    Dialog(onDismissRequest = { open = false },properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(V2Palette.background).padding(12.dp),
            verticalArrangement=Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text(if (b == null) "Gameplay review   ·   #${a.id}" else "Gameplay   ·   A #${a.id}   /   B #${b.id}",
                    Modifier.weight(1f),color=V2Palette.text,fontSize=17.sp,fontWeight=FontWeight.Bold)
                HorizonAction({ open = false }) { Text("Close") }
            }
            key(a,b) { ReviewBody(listOfNotNull(a,b),comparable) }
        }
    }
}

@Composable
private fun ReviewBody(runs: List<ReviewRun>,comparable: Boolean) {
    val context = LocalContext.current.applicationContext
    var gameplay by rememberSaveable { mutableStateOf(true) }
    var warmup by rememberSaveable { mutableIntStateOf(0) }
    var sources by remember { mutableStateOf(emptyMap<Long,PlaySource>()) }
    var retry by remember { mutableIntStateOf(0) }
    val duration = runs.minOf { it.window.durationMs }
    val remaining = duration-warmup*1000L
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        HorizonChoice(gameplay,{ gameplay = true },{ Text("Gameplay only") })
        HorizonChoice(!gameplay,{ gameplay = false },{ Text("All device samples") })
        Text("Skip start",color=V2Palette.muted,fontSize=12.sp)
        for (sec in listOf(0,30,60,120)) HorizonChoice(warmup == sec,{ warmup = sec },
            { Text(if (sec == 0) "None" else "${sec}s") },enabled=duration>sec*1000L)
    }
    if (remaining <= 0L) return
    val options = remember(runs,gameplay,warmup,sources,retry) { runs.map {
        val begin = it.window.startMs
        ReviewRun(it.id,DukoWindow(begin+warmup*1000L,begin+duration))
    } }
    // Clear the old calculation before changing scope, even when the bounds are unchanged.
    key(options,gameplay,sources,retry) {
        var data by remember { mutableStateOf<List<PlayResult>?>(null) }
        var failed by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            try {
                data = options.map { GameplayReader.load(context,it.id,it.window,gameplay,sources[it.id]) }
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { failed = true }
        }
        val results = data
        when {
            failed -> HorizonAction({ retry++ }) { Text("Could not read recording · Retry") }
            results == null -> Text("Reading recorded intervals…",color=V2Palette.muted)
            else -> Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Text((if (runs.size > 1) "Matched windows" else "Selected window") +
                    " · " + formatV2Time(remaining) + " after trim · Applies to this review only",
                    color=V2Palette.muted,fontSize=12.sp)
                results.forEachIndexed { i,result ->
                    val id = options[i].id
                    val prefix = if (i == 0) "A" else "B"
                    val tint = if (i == 0) V2Palette.runA else V2Palette.runB
                    if (result.sources.size > 1) {
                        Text("$prefix · Select one app and source",color=tint,fontSize=12.sp)
                        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                            result.sources.forEach { source ->
                                HorizonChoice(source == result.source,{ sources = sources + (id to source) },
                                    { Text(source.pkg + " · " + source.backend) })
                            }
                        }
                    }
                    val frames = result.review.stats.getValue(PlayMetric.FPS)
                    Text(prefix + "   " + (result.source?.let { it.pkg + " · " + it.backend } ?: "No presented intervals") +
                        "   ·   " + formatV2Time(frames.coveredMs) + " measured   ·   " +
                        coverage(frames.coveredMs,remaining) + "   ·   " + result.review.segments + " continuous sections",
                        color=tint,fontSize=13.sp)
                    if (result.review.dropped > 0) Text("Excluded overlapping or invalid intervals · " +
                        result.review.dropped,color=V2Palette.yellow,fontSize=12.sp)
                }
                Text(if (gameplay) "Only complete intervals measured for this app. Unobserved time is excluded."
                    else "Device signals include interruptions. FPS and efficiency still use measured app intervals.",
                    color=V2Palette.muted,fontSize=12.sp)
                if (gameplay && results.any { it.source == null }) {
                    Text("Gameplay coverage needs saved presented frames. ClusterTune and imported FPS cannot establish foreground time. Choose All device samples for sensor data.",
                        color=V2Palette.yellow,fontSize=13.sp)
                } else {
                    ReviewExport(options,results,warmup)
                    ReviewNumbers(results,comparable)
                    ReviewCharts(results,warmup)
                }
            }
        }
    }
}

private fun coverage(ms: Long,total: Long): String {
    if (ms <= 0 || total <= 0) return "0%"
    if (ms == total) return "100%"
    return (ms*100.0/total).toInt().coerceIn(0,99).let { if (it == 0) "<1%" else "$it%" }
}

@Composable
private fun ReviewNumbers(results: List<PlayResult>, comparable: Boolean) {
    V2Surface {
        Text("Time-weighted readings   ·   coverage",color=V2Palette.text,fontWeight=FontWeight.Bold)
        for (metric in PlayMetric.entries) {
            Row(Modifier.fillMaxWidth()) {
                Text(metric.title,Modifier.weight(1f),color=V2Palette.muted)
                results.forEachIndexed { i,item ->
                    val r = item.review
                    val stat = r.stats.getValue(metric)
                    val denominator = if (metric == PlayMetric.FPS) r.window.durationMs else r.includedMs
                    Text(if (stat.mean == null) "—" else formatV2Number(stat.mean,if (metric == PlayMetric.POWER) 2 else 1) +
                        " " + metric.unit + "   ·   " + coverage(stat.coveredMs,denominator),
                        Modifier.weight(1f),color=if (i == 0) V2Palette.runA else V2Palette.runB)
                }
            }
        }
    }
    V2Surface {
        Text("Power efficiency",color=V2Palette.text,fontWeight=FontWeight.Bold)
        results.forEachIndexed { i,item ->
            val r = item.review
            val prefix = if (i == 0) "A" else "B"
            Text(prefix + "   " + (r.framesPerJoule?.let { formatV2Number(it,2) + " frames/J" } ?: "Insufficient overlap") +
                "   ·   " + formatV2Time(r.matchedMs) + " matched",
                color=if (i == 0) V2Palette.runA else V2Palette.runB)
        }
        if (results.size == 2) {
            val a = results.first()
            val b = results.last()
            val delta = efficiencyDelta(a.review,b.review,comparable && a.source == b.source && a.source != null)
            Text(if (delta != null) "B vs A   " + (if (delta>0) "+" else "") + formatV2Number(delta) + "% frames/J · descriptive comparison"
                else "No delta. Match game, runtime, app, source and cadence. Each run needs ≥30 s and ≥75% matched coverage.",
                color=if (delta != null) V2Palette.text else V2Palette.yellow)
        }
        Text("Uses whole-device battery discharge during matched frame intervals. Requires 10 s of unplugged data. Charging and gaps are excluded.",
            color=V2Palette.muted,fontSize=12.sp)
    }
    results.forEachIndexed { i,item ->
        val r = item.review
        val prefix = if (i == 0) "A" else "B"
        if (r.driftPercent != null || r.sustainedAt.isNotEmpty()) V2Surface {
            Text("$prefix   Observations",color=if (i == 0) V2Palette.runA else V2Palette.runB,fontWeight=FontWeight.Bold)
            r.driftPercent?.let { change ->
                Text("First vs last minute   " + formatV2Number(r.earlyFps) + " → " +
                    formatV2Number(r.lateFps) + " fps   (" + formatV2Number(change) + "%)",color=V2Palette.text)
            }
            r.sustainedAt.forEach { (m,at) ->
                Text(m.title + " reached ≥95% for at least 114 of 120 s from +" +
                    formatV2Time(at-r.window.startMs),color=V2Palette.text)
            }
            Text("Times are relative to the trimmed window. Busiest core can change between samples. These observations do not establish a cause.",
                color=V2Palette.muted,fontSize=11.sp)
        }
    }
}

@Composable
private fun ReviewCharts(results: List<PlayResult>,warmup: Int) {
    val size = results.first().review.stats.getValue(PlayMetric.FPS).bins.size
    var index by remember { mutableIntStateOf(size/2) }
    val duration = results.first().review.window.durationMs
    val time = formatV2Time(warmup * 1000L + ((index+.5)*duration/size).toLong())
    val change: (Float) -> Unit = { index = (it*size).toInt().coerceIn(0,size-1) }
    V2Surface {
        Text("Synchronized traces   ·   +$time",color=V2Palette.text,fontWeight=FontWeight.Bold)
        Text("Tap or drag any trace. Each value is an interval mean from the selected range. Gaps stay blank.",
            color=V2Palette.muted,fontSize=12.sp)
        Slider(index.toFloat(),{ index = it.roundToInt() },valueRange=0f..(size-1).toFloat())
        for (metric in PlayMetric.entries) {
            val series = remember(results,metric) { results.map { it.review.stats.getValue(metric) } }
            if (series.any { it.mean != null }) ReviewTrace(metric,series,index,time,change)
        }
    }
}

@Composable
private fun ReviewTrace(metric: PlayMetric,series: List<PlayStat>,index: Int,time: String,change: (Float)->Unit) {
    val latest by rememberUpdatedState(change)
    val limits = remember(series,metric) {
        val values = series.flatMap { it.bins.filterNotNull() }
        val floor = if (metric == PlayMetric.TEMP) minOf(0.0,values.minOrNull() ?: 0.0) else 0.0
        val top = when (metric) {
            PlayMetric.CPU, PlayMetric.GPU, PlayMetric.BUSY -> 100.0
            else -> maxOf(1.0,kotlin.math.ceil(values.maxOrNull() ?: 1.0))
        }
        floor to top
    }
    val (floor,top) = limits
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        Text(metric.title + " · +" + time,color=V2Palette.text,fontSize=12.sp)
        series.forEachIndexed { i,line ->
            val value = line.bins[index]
            Text((if (i == 0) "A  " else "B  ") + (value?.let { formatV2Number(it,2) + " " + metric.unit } ?: "—"),
                color=if (i == 0) V2Palette.runA else V2Palette.runB,fontSize=12.sp)
        }
        Text(formatV2Number(floor,0) + "–" + formatV2Number(top,0) + " " + metric.unit,
            color=V2Palette.muted,fontSize=11.sp)
    }
    Canvas(Modifier.fillMaxWidth().height(80.dp).background(V2Palette.background)
        .pointerInput(Unit) { detectTapGestures { latest(it.x / size.width.coerceAtLeast(1)) } }
        .pointerInput(Unit) {
            detectHorizontalDragGestures { event,_ ->
                event.consume()
                latest(event.position.x / size.width.coerceAtLeast(1))
            }
        }) {
        val dx = size.width/series.first().bins.size
        fun x(i: Int) = (i+.5f)*dx
        fun y(value: Double) = 3.dp.toPx() + ((top-value)/(top-floor)).toFloat()*(size.height-6.dp.toPx())
        for (i in 1..3) drawLine(V2Palette.divider,Offset(0f,i*size.height/4),Offset(size.width,i*size.height/4))
        drawLine(Color.White.copy(alpha=.65f),Offset(x(index),0f),Offset(x(index),size.height))
        series.forEachIndexed { n,line ->
            val color = if (n == 0) V2Palette.runA else V2Palette.runB
            for (i in line.bins.indices) {
                val value = line.bins[i] ?: continue
                val point = Offset(x(i),y(value))
                val before = line.bins.getOrNull(i-1)
                if (before != null && i !in line.breaks)
                    drawLine(color,Offset(x(i-1),y(before)),point,1.5.dp.toPx())
                else drawCircle(color,1.5.dp.toPx(),point)
                if (i == index) drawCircle(color,3.dp.toPx(),point)
            }
        }
    }
}

@Composable
private fun ReviewExport(options: List<ReviewRun>,results: List<PlayResult>,warmup: Int) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        val snapshot = pending
        if (uri == null || snapshot == null) {
            pending = null
            message = ""
        } else scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    checkNotNull(context.contentResolver.openOutputStream(uri,"wt")).bufferedWriter(Charsets.UTF_8)
                        .use { it.write(snapshot) }
                }
                message = "Summary saved"
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { message = "Could not write CSV" }
            finally { pending = null }
        }
    }
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        HorizonAction({
            pending = gameplayCsv(options.mapIndexed { i,run -> run.id to results[i].review },warmup)
            message = ""
            try { picker.launch("Heimdall-review-" + options.joinToString("-") { it.id.toString() } + ".csv") }
            catch (_: RuntimeException) { pending = null; message = "File picker unavailable" }
        },enabled=pending == null) { Text("Save summary CSV") }
        Text(message.ifBlank { "Package names omitted" },color=V2Palette.muted,fontSize=12.sp)
    }
}
