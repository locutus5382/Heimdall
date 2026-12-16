package com.locutus5382.heimdall.recording

import android.graphics.*
import android.graphics.pdf.PdfDocument
import com.locutus5382.heimdall.engine.duko.*
import java.io.OutputStream
import java.util.Locale

/** Print from the same immutable windows and gap-aware traces used by Compare. */
internal class ComparisonPdf(private val data: AbPrintData) {
    private val ink = Color.rgb(19,34,53)
    private val blue = Color.rgb(18,73,173)
    private val ochre = Color.rgb(145,66,8)
    private val muted = Color.rgb(66,84,104)
    private val rule = Color.rgb(203,213,225)
    private lateinit var c: Canvas
    private val report = data.report
    private fun number(v: Double?) = v?.takeIf { it.isFinite() }?.let { String.format(Locale.US,"%.2f",it) } ?: "—"
    private fun clock(ms: Long) = String.format(Locale.US,"%02d:%02d",ms/60000,ms/1000%60)
    private fun clean(code: String) = code.lowercase(Locale.US).replace('_',' ').replaceFirstChar { it.uppercase() }
    private fun label(x: Int, y: Int, value: String, size: Int = 10, color: Int = ink,
        bold: Boolean = false, right: Boolean = false, width: Int = 522) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size.toFloat()
            this.color = color
            typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            textAlign = if (right) Paint.Align.RIGHT else Paint.Align.LEFT
        }
        val measured = p.measureText(value)
        if (measured > width) p.textScaleX = (width / measured).coerceAtLeast(.86f)
        val fitted = if (p.measureText(value) <= width) value else
            value.take(p.breakText(value,true,(width-p.measureText("…")).coerceAtLeast(0f),null)).dropLastWhile { it.isHighSurrogate() } + "…"
        c.drawText(fitted, x.toFloat(), y.toFloat(), p)
    }
    private fun line(y: Int) = c.drawLine(36f,y.toFloat(),559f,y.toFloat(),Paint().apply { color=rule; strokeWidth=.7f })
    fun render(target: Canvas, page: Int) {
        val pages = data.pages.coerceIn(1,3)
        require(page in 1..pages)
        c = target
        c.drawColor(Color.WHITE)
        label(36,43,"DUKO     /     HEIMDALL RUN COMPARISON",11,blue,true)
        label(559,43,"$page   /   $pages",10,muted,right=true)
        line(55)
        label(36,87,listOf("Results","Recorded trends","Measurement notes")[page-1],23,ink,true)
        label(36,111,"A   #${report.sessionA}    ${clock(data.a.durationMs)}",11,blue,true)
        label(226,111,"B   #${report.sessionB}    ${clock(data.b.durationMs)}",11,ochre,true)
        label(559,111,if (data.matched) "Matched duration" else "Selected windows",10,muted,right=true)
        when(page) { 1 -> summary(); 2 -> charts(); else -> notes() }
        line(787)
        label(36,806,"Battery draw covers the whole device. Gaps indicate missing observations.",9,muted)
    }
    fun write(out: OutputStream) {
        val pages = data.pages.coerceIn(1,3)
        val pdf = PdfDocument()
        try {
            for (page in 1..pages) {
                val sheet = pdf.startPage(PdfDocument.PageInfo.Builder(595,842,page).create())
                try {
                    render(sheet.canvas,page)
                } finally { pdf.finishPage(sheet) }
            }
            pdf.writeTo(out)
            out.flush()
        } finally { pdf.close() }
    }
    private fun summary() {
        label(36,147,"What changed in B",14,ink,true)
        data.findings().forEachIndexed { i,s -> label(36,171+i*19,s,11) }
        data.opening()?.let { label(36,234,it,10,ochre,true) }
        label(36,269,"Time average",10,muted,true)
        label(302,269,"A",11,blue,true,true)
        label(423,269,"B",11,ochre,true,true)
        label(559,269,"B − A",11,ink,true,true)
        line(278)
        data.rows.forEachIndexed { i,row ->
            val y=298+i*26
            val unit=row.metric.unit.symbol
            val star=if ("QUALIFIED_METRIC_EVIDENCE" in row.warnings) " *" else ""
            label(36,y,clean(row.metric.name)+star,10,ink,true,width=166)
            fun value(v: Double?)=if (v==null || !v.isFinite()) "—" else number(v)+" "+unit
            label(302,y,value(row.aMean),10,blue,right=true,width=96)
            label(423,y,value(row.bMean),10,ochre,right=true,width=106)
            val delta=row.delta?.takeIf { it.isFinite() && report.quality != DukoComparisonQuality.NOT_COMPARABLE && row.quality!=DukoComparisonQuality.NOT_COMPARABLE }
            label(559,y,if (delta==null) "Blocked" else String.format(Locale.US,"%+.2f %s",delta,
                if (unit=="%") "pp" else unit),10,ink,true,true,115)
            line(y+8)
        }
        label(36,617,"pp = percentage points. Changes use unrounded averages. * Qualified sensor evidence. — Unavailable.",9,muted)
        label(36,648,"Test conditions   /   "+clean(report.quality.name),13,ink,true)
        val flags=report.contextWarnings.filterNot { it=="TAG_MATCH_DOES_NOT_PROVE_EQUAL_WORKLOAD" }
        val warnings = flags.map { clean(it) }
        warnings.take(10).forEachIndexed { i,warning ->
            val text = if (i == 9 && warnings.size > 10) "+ ${warnings.size - 9} more in Compare" else warning
            label(36+(i%2)*264,670+17*(i/2),text,9,muted,width=253)
        }
        label(36,765,"Repeat the same scene from similar starting temperatures. Matching tags alone cannot verify the workload.",10,blue)
    }
    private fun charts() {
        label(36,141,"A   Solid",10,blue,true)
        label(134,141,"B   Dashed",10,ochre,true)
        label(559,141,"Elapsed time   ·   Breaks indicate gaps",9,muted,right=true)
        val duration=maxOf(data.a.durationMs,data.b.durationMs)
        val plots = data.charts.take(7)
        if (plots.isEmpty() || duration <= 0L) {
            label(36,181,"No recorded trends available for this selection.",12,ink,true)
            label(36,203,"Page 1 contains the available measurements. Load traces in Compare before exporting again.",10,muted)
            return
        }
        val step = minOf(121, 588 / plots.size)
        val height = (step - 40).coerceAtMost(64)
        plots.forEachIndexed { i,chart ->
            val y=174+i*step
            fun edge(points: List<TimelinePoint>, window: DukoWindow) =
                if (points.isEmpty()) "unavailable" else traceEndpoints(chart.metric,window,points) ?: "—"
            label(418,y,"A    " + edge(chart.a,data.a),9,blue,true,true,123)
            label(557,y,"B    " + edge(chart.b,data.b),9,ochre,true,true,123)
            val name = if (chart.metric == DukoMetric.BATTERY_DISCHARGE_POWER) "Battery draw" else clean(chart.metric.name)
            label(36,y,name+"  ("+chart.metric.unit.symbol+")",11,ink,true,width=245)
            val points=(chart.a+chart.b).map { it.value }.filter { it.isFinite() }
            if (points.isEmpty()) return@forEachIndexed
            val percent=chart.metric.unit.symbol=="%"
            val low=if (percent) 0.0 else kotlin.math.floor(points.minOrNull()!!)
            val high=if (percent) 100.0 else maxOf(low+1,kotlin.math.ceil(points.maxOrNull()!!))
            val top=y+13
            fun x(ms:Long)=92f+465f*(ms.toDouble()/duration).toFloat()
            for (j in 0..2) {
                val pos=top+height*j/2
                label(84,pos+3,number(high-(high-low)*j/2),8,muted,right=true,width=47)
                c.drawLine(92f,pos.toFloat(),557f,pos.toFloat(),Paint().apply { color=rule; strokeWidth=.65f })
            }
            fun draw(series:List<TimelinePoint>,window:DukoWindow,tint:Int,dashed:Boolean) {
                val p=Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color=tint; strokeWidth=1.45f; style=Paint.Style.STROKE
                    if (dashed) pathEffect=DashPathEffect(floatArrayOf(5f,3f),0f)
                }
                val path=Path()
                var last:Long?=null
                for (pt in series) {
                    if (!pt.value.isFinite() || pt.elapsedMs !in window.startMs..window.endMs) { last=null; continue }
                    val px=x(pt.elapsedMs-window.startMs)
                    val py=top+height*((high-pt.value)/(high-low)).toFloat()
                    if (pt.continuousFromPrevious && last!=null && pt.elapsedMs>last) path.lineTo(px,py)
                    else { path.moveTo(px,py); c.drawCircle(px,py,1.3f,p) }
                    last=pt.elapsedMs
                }
                c.drawPath(path,p)
            }
            draw(chart.a,data.a,blue,false);draw(chart.b,data.b,ochre,true)
            label(92,top+height+13,"00:00",8,muted)
            label(325,top+height+13,clock(duration/2),8,muted)
            label(557,top+height+13,clock(duration),8,muted,right=true)
        }
        label(36,774,"First → last chart readings. A dash means endpoint data is missing. Both runs share the same scale.",9,muted)
    }
    private fun notes() {
        label(36,151,"Recording windows",14,ink,true)
        listOf(data.a,data.b).forEachIndexed { i,w ->
            label(36,177+20*i,(if (i==0) "A" else "B")+"    ${w.startMs} – ${w.endMs} ms on device clock    /    ${w.durationMs} ms analyzed")
        }
        if (data.includeSetup) report.setups.take(2).forEachIndexed { index,setup ->
            label(36,209+index*14,(if (index==0) "Tags A   " else "Tags B   ")+setup.ifBlank { "Unspecified" },9,muted)
        }
        label(36,247,"Sensor qualifications",14,ink,true)
        data.rows.forEachIndexed { i,row ->
            label(36,268+27*i,clean(row.metric.name),10,ink,true,width=149)
            label(193,268+27*i,row.warnings.joinToString(" · ") { clean(it) }.ifBlank { "No sensor warnings" },10,muted,width=363)
        }
        if (data.linked.any { it.isNotBlank() }) {
            data.linked.getOrNull(2)?.let { label(36,778,it,9,ink,true) }
            label(36,715,"Whole-session imports (no per-frame alignment) · ClusterTune at start",10,blue,true)
            data.linked.take(2).forEachIndexed { i,s ->
                if (s.isNotBlank()) s.split(" | ").take(2).forEachIndexed { k,note ->
                    label(36,729+i*24+k*11,(if (i==0) "A    " else "B    ")+note,9)
                }
            }
        }
        if (data.polls.any { it != null }) {
            val traces = data.polls.filterNotNull()
            val duration = traces.maxOf { it.axisEndMs }.coerceAtLeast(1)
            val peak = traces.maxOf { it.values.maxOfOrNull { v -> v.second } ?: 0.0 }.coerceAtLeast(1.0)
            label(36,608,"Full-run FPS · A solid / B dashed",11,ink,true)
            label(558,608,"0–" + number(peak) + " FPS   /   " + clock(duration),9,muted,right=true)
            data.polls.take(2).forEachIndexed { index, trace ->
                if (trace == null) return@forEachIndexed
                val y = 624 + index * 44
                val tint = if (index == 0) blue else ochre
                label(36,y,(if (index == 0) "A   " else "B   ") + trace.summary,9,tint)
                val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color=tint
                    strokeWidth=1.1f
                    style=Paint.Style.STROKE
                    if (index == 1) pathEffect=DashPathEffect(floatArrayOf(5f,3f),0f)
                }
                val path = Path()
                var last: PointF? = null
                var previous = 0L
                line(y+32)
                for ((ms,fps) in trace.values) {
                    val point = PointF(36f + 522f * ms / duration.toFloat(), y+32f-26f*(fps/peak).toFloat())
                    val old = last
                    if (old != null && ms-previous in 1..5000L) path.lineTo(point.x,point.y)
                    else {
                        path.moveTo(point.x,point.y)
                        c.drawCircle(point.x,point.y,.9f,pen)
                    }
                    previous = ms
                    last = point
                }
                c.drawPath(path,pen)
            }
            return
        }
        label(36,625,"Interpretation",14,ink,true)
        listOf("Averages are weighted by recorded time. Missing intervals are not zero readings.",
            "A blocked change means the sessions or the sensor evidence could not be compared.",
            "Lower power or temperatures alone cannot establish smoother gameplay.",
            "Charts use recorded sample buckets. They do not measure individual game frames.").forEachIndexed { i,s ->
            label(36,647+i*17,s)
        }
    }
}
