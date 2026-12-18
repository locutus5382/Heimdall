package com.locutus5382.heimdall.recording

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.view.*
import android.widget.*
import com.locutus5382.heimdall.engine.*
import com.locutus5382.heimdall.ui.hud2.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collect
import kotlin.math.*

enum class HudRenderer(val title: String) {
    AUTO("Automatic"), NATIVE("Native Canvas"), COMPOSE("Compose");
    val native get() = this == NATIVE
    companion object {
        fun from(token: String?) = entries.firstOrNull { it.name == token } ?: AUTO
    }
}

internal interface GameplayHudHost {
    val view: View
    fun attached()
    fun dispose()
}

/** Android controls supply accessibility and scrolling. Only the readout surface
 * paints samples. No ComposeView, lifecycle registry or additional sensor job. */
internal class NativeHudHost(
    context: Context, private val store: HudProfileStore,
    private val move: (Float, Float) -> Unit, private val settle: () -> Unit,
    private val start: () -> Unit, private val stop: (Long) -> Unit,
    private val minimize: () -> Unit, private val restore: () -> Unit
) : LinearLayout(context), GameplayHudHost {
    override val view: View get() = this
    private val density = resources.displayMetrics.density
    private fun dp(n: Int) = (n * density).roundToInt()
    private val panel = GradientDrawable().apply { cornerRadius = dp(9).toFloat() }
    private val header = LinearLayout(context)
    private val surface = MetricSurface(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val fpsPrefs = FrameMonitor.prefs(context)
    private val fpsListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "enabled" || key == "hud" || key == "dock_fps") {
            config?.let { configure(it); if (!dock && drawer == null) surface.submit(state) }
            syncFps()
            updateDockTimer()
            refreshDrawer()
        }
    }
    private var frameJob: Job? = null
    private var state = Hud2Snapshot(0, 0, 0, null)
    private var config: HudProfile? = null
    private var dock = false
    private var pinned = false
    private var drawer: LinearLayout? = null
    private var selected = emptyList<HudMetric>()
    private var desiredWidth = 0
    private var alphaWindow = 1f
    private var sessionAtPress = -1L
    private var phaseAtPress = Hud2Phase.READY

    private fun label(name: String = "") = TextView(context).apply {
        text = name
        gravity = Gravity.CENTER
        setTextColor(0xfff2f7fc.toInt())
        textSize = 11f
        typeface = Typeface.MONOSPACE
        isSingleLine = true
        setPadding(dp(3), 0, dp(3), 0)
    }
    private val status = label()
    private val fps = label().apply { setTextColor(CYAN); visibility = GONE }
    private val alert = label().apply { setTextColor(CORAL); visibility = GONE }
    private fun button(name: String, description: String, action: () -> Unit) =
        label(name).apply {
            contentDescription = description
            setTextColor(CYAN)
            setOnClickListener { action() }
            header.addView(this, LayoutParams(dp(42), LayoutParams.MATCH_PARENT))
        }
    private val record = button("", "Record") {
        if (phaseAtPress == state.phase && sessionAtPress == state.sessionId) {
            when (state.phase) {
                Hud2Phase.READY, Hud2Phase.FINISHED -> start()
                Hud2Phase.RECORDING -> stop(sessionAtPress)
                else -> Unit
            }
        }
    }
    private val choose = button("☰", "Choose metrics") {
        if (drawer == null) openDrawer() else closeDrawer()
    }
    private val lock = button("🔒", "Lock touches") { store.saveLock(true) }
    private val collapse = button("›", "Minimize HUD") { minimize() }

    init {
        orientation = VERTICAL
        background = panel
        setPadding(dp(6), dp(3), dp(6), dp(3))
        header.addView(status, 0, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        record.layoutParams.width = dp(54)
        header.gravity = Gravity.CENTER_VERTICAL
        addView(header, LayoutParams(LayoutParams.MATCH_PARENT, dp(40)))
        header.addView(fps, 1, LayoutParams(dp(132), LayoutParams.MATCH_PARENT))
        fps.setAutoSizeTextTypeUniformWithConfiguration(7,11,1,android.util.TypedValue.COMPLEX_UNIT_SP)
        enableDrag(fps)
        fps.setOnClickListener { if (dock) restore() }
        addView(surface)
        addView(alert)
        record.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_DOWN) armRecord()
            false
        }
        record.setAccessibilityDelegate(object : AccessibilityDelegate() {
            override fun performAccessibilityAction(host: View, action: Int, args: android.os.Bundle?): Boolean {
                if (action == android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK) armRecord()
                return super.performAccessibilityAction(host, action, args)
            }
        })
        status.setOnClickListener { if (dock) restore() }
        enableDrag(status)
        enableDrag(surface)
    }

    private fun armRecord() {
        sessionAtPress = state.sessionId
        phaseAtPress = state.phase
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun enableDrag(target: View) {
        val slop = ViewConfiguration.get(context).scaledTouchSlop
        var x = 0f
        var y = 0f
        var dragging = false
        target.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    x = event.rawX
                    y = event.rawY
                    dragging = false
                }
                MotionEvent.ACTION_MOVE -> if (!pinned) {
                    val dx = event.rawX - x
                    val dy = event.rawY - y
                    if (dragging || hypot(dx, dy) > slop) {
                        dragging = true
                        move(dx, dy)
                        x = event.rawX
                        y = event.rawY
                    }
                }
                MotionEvent.ACTION_UP -> if (dragging) settle() else if (dock) v.performClick()
                MotionEvent.ACTION_CANCEL -> if (dragging) settle()
            }
            true
        }
    }

    override fun attached() {
        fpsPrefs.registerOnSharedPreferenceChangeListener(fpsListener)
    }
    override fun dispose() {
        removeCallbacks(tick)
        fpsPrefs.unregisterOnSharedPreferenceChangeListener(fpsListener)
        scope.cancel()
    }

    override fun onMeasure(w: Int, h: Int) {
        val width = resolveSize(desiredWidth, w)
        super.onMeasure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), h)
    }

    override fun onConfigurationChanged(next: Configuration) {
        super.onConfigurationChanged(next)
        closeDrawer()
        config?.let { configure(it) }
    }

    private fun dockMode(): String = if (fpsPrefs.getBoolean("enabled",false) &&
        fpsPrefs.getBoolean("hud",true) && state.phase == Hud2Phase.RECORDING)
        fpsPrefs.getString("dock_fps","timer") ?: "timer" else "timer"

    private fun configure(p: HudProfile) {
        val screen = resources.configuration
        val metrics = p.selectedMetrics()
        val fit = HudPrecisionFit.plan(p, metrics, screen.screenWidthDp, screen.screenHeightDp, screen.fontScale)
        desiredWidth = dp(when {
            dock -> when (dockMode()) { "both" -> 220; "fps" -> 160; else -> 132 }
            drawer != null -> 326
            p.locked -> if (fpsPrefs.getBoolean("enabled",false) && fpsPrefs.getBoolean("hud",true)) max(222, fit.widthDp) else fit.widthDp
            else -> max(if (fpsPrefs.getBoolean("enabled",false) && fpsPrefs.getBoolean("hud",true)) 374 else 294, fit.widthDp)
        }.coerceAtMost((screen.screenWidthDp - 12).coerceAtLeast(1)))
        panel.cornerRadius = dp(if (p.layout == HudLayout.CARD && !dock) 15 else 9).toFloat()
        panel.setColor(Color.argb((255 * hudPanelPaintAlpha(p.opacity, alphaWindow)).roundToInt(), 9, 14, 21))
        val interactive = !dock && !p.locked
        status.setTextColor(if(state.phase==Hud2Phase.RECORDING) 0xffffd475.toInt() else Color.WHITE)
        status.visibility = if (dock && dockMode() == "fps") GONE else VISIBLE
        fps.layoutParams.width = dp(if (dock) 128 else if (p.locked) 124 else
            ((desiredWidth / density).toInt() - 260).coerceIn(56,128))
        header.layoutParams.height = dp(if (interactive) 40 else if (dock) 28 else 19)
        choose.visibility = if (interactive) VISIBLE else GONE
        lock.visibility = choose.visibility
        collapse.visibility = choose.visibility
        status.contentDescription = if (dock) "Restore HUD" else null
        surface.visibility = if (dock || drawer != null) GONE else VISIBLE
        if (dock) surface.releaseReadings()
        else if (drawer == null) surface.configure(p, metrics, fit)
        requestLayout()
    }

    fun update(next: Hud2Snapshot, p: HudProfile, small: Boolean, fixed: Boolean, alpha: Float) {
        val changed = p != config || small != dock || pinned != fixed || alpha != alphaWindow
        if (!changed && next === state) return
        val old = state
        state = next
        dock = small
        pinned = fixed
        config = p
        alphaWindow = alpha
        if (changed || next.phase != old.phase) {
            if (dock || p.locked) closeDrawer()
            configure(p)
            refreshDrawer()
        }
        val recording = next.phase == Hud2Phase.RECORDING
        if (changed || next.phase != old.phase || next.sessionId != old.sessionId) {
            record.visibility = if (!dock && !p.locked && (recording ||
                next.phase == Hud2Phase.READY || next.phase == Hud2Phase.FINISHED)) VISIBLE else GONE
            record.text = if (recording) "STOP" else "REC"
            record.contentDescription = if (recording) "Stop and save recording" else "Start recording"
            record.setTextColor(if (recording) CORAL else CYAN)
        }
        removeCallbacks(tick)
        if (dock && recording && dockMode() != "fps") tick.run() else {
            status.text = when (next.phase) {
                Hud2Phase.READY, Hud2Phase.FINISHED -> "LIVE"
                Hud2Phase.RECORDING -> "● " + time(next.elapsedMs)
                Hud2Phase.PREPARING -> "Starting"
                Hud2Phase.SAVING -> "Saving"
                Hud2Phase.NEEDS_ATTENTION -> "Check app"
            }
        }
        syncFps(next.sessionId != old.sessionId)
        alert.visibility = if (!dock && next.alert != null) VISIBLE else GONE
        alert.text = next.alert?.shortLabel
        if (!dock && drawer == null) surface.submit(next)
    }

    private fun syncFps(reset: Boolean = false) {
        val show = state.phase == Hud2Phase.RECORDING && (!dock || dockMode() != "timer") && fpsPrefs.getBoolean("enabled", false) && fpsPrefs.getBoolean("hud", true)
        if (!show || reset) {
            frameJob?.cancel()
            frameJob = null
            fps.visibility = GONE
        }
        if (show && frameJob == null) frameJob = scope.launch {
            FrameMonitor.indicator.collect { current ->
                val display = state.indicatorLabel(current)
                fps.setTextColor(when (display) {
                    "FPS ↻" -> 0xffc9dcff.toInt()
                    "FPS !", "FPS …", "FPS —" -> 0xffffd475.toInt()
                    else -> CYAN
                })
                fps.visibility = VISIBLE
                if (display != fps.text) fps.text = display
            }
        }
    }

    private fun updateDockTimer() {
        removeCallbacks(tick)
        if (dock && state.phase == Hud2Phase.RECORDING && dockMode() != "fps") tick.run()
    }

    private val tick = object : Runnable {
        override fun run() {
            val now = SystemClock.elapsedRealtime()
            val elapsed = state.startedElapsedMs?.let { (now - it).coerceAtLeast(0L) } ?: state.elapsedMs
            status.text = (if (elapsed / 1000 % 2 == 0L) "● " else "○ ") + time(elapsed)
            postDelayed(this, 1000L - elapsed.coerceAtLeast(0) % 1000)
        }
    }

    private fun openDrawer() {
        val body = LinearLayout(context).apply { orientation = VERTICAL }
        val actions = LinearLayout(context)
        fun action(title: String, click: () -> Unit) {
            actions.addView(label(title).apply { setOnClickListener { click() } },
                LayoutParams(0, dp(40), 1f))
        }
        action("") { store.savePositionLock(!store.positionLocked()) }
        action("Hide HUD") { store.setEnabled(false) }
        action("") { FrameMonitor.setHudVisible(context, !fpsPrefs.getBoolean("hud",true)) }
        action("Mark") { RunControls.bookmark(context,state.sessionId) }
        body.addView(actions)
        val list = ListView(context)
        list.adapter = object : BaseAdapter() {
            override fun getCount() = HudMetric.entries.size
            override fun getItem(i: Int) = HudMetric.entries[i]
            override fun getItemId(i: Int) = i.toLong()
            override fun getView(i: Int, recycled: View?, parent: ViewGroup): View {
                val metric = getItem(i)
                val checked = metric in selected
                return ((recycled as? TextView) ?: label()).apply {
                    height = dp(40)
                    gravity = Gravity.CENTER_VERTICAL
                    text = (if (checked) "✓ " else "  ") + metric.title
                    setTextColor(if (checked) CYAN else Color.WHITE)
                }
            }
        }
        list.setOnItemClickListener { _, _, index, _ ->
            val next = store.read().withMetricToggled(HudMetric.entries[index])
            if (next != null) store.save(next)
            else Toast.makeText(context, "Select 1–" + config!!.layout.metricLimit() + " metrics", Toast.LENGTH_SHORT).show()
        }
        body.addView(list, LayoutParams(LayoutParams.MATCH_PARENT,
            dp((resources.configuration.screenHeightDp - 145).coerceIn(48, 212))))
        drawer = body
        addView(body)
        choose.text = "×"
        choose.contentDescription = "Close metrics"
        refreshDrawer()
        configure(config!!)
    }

    private fun refreshDrawer() {
        val body = drawer ?: return
        selected = config!!.selectedMetrics()
        val actions = body.getChildAt(0) as LinearLayout
        (actions.getChildAt(0) as TextView).text = if (pinned) "Unpin" else "Pin"
        actions.getChildAt(3).visibility = if (state.phase == Hud2Phase.RECORDING) VISIBLE else GONE
        (actions.getChildAt(2) as TextView).apply {
            visibility = if (fpsPrefs.getBoolean("enabled",false)) VISIBLE else GONE
            text = if (fpsPrefs.getBoolean("hud",true)) "FPS ON" else "FPS OFF"
        }
        ((body.getChildAt(1) as ListView).adapter as BaseAdapter).notifyDataSetChanged()
    }

    private fun closeDrawer() {
        val body = drawer ?: return
        removeView(body)
        drawer = null
        choose.text = "☰"
        choose.contentDescription = "Choose metrics"
        configure(config!!)
        if (!dock) surface.submit(state)
    }
}

private val CYAN = 0xff94ddff.toInt()
private val CORAL = 0xffff4d6d.toInt()

private class MetricSurface(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.MONOSPACE }
    private var compass = false
    private val tilePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val unit = resources.displayMetrics.density
    private var fields = emptyList<HudMetric>()
    private var values = emptyList<Pair<String, String>>()
    private var colors = IntArray(0)
    private var snapshot = Hud2Snapshot(0, 0, 0, null)
    private lateinit var fit: HudFitPlan
    private var labels = true
    private var graph = false
    private var stacked = false
    private var size = 1f
    private var row = 1f
    private var dirty = true

    fun configure(p: HudProfile, metrics: List<HudMetric>, plan: HudFitPlan) {
        fit = plan
        fields = metrics
        compass = p.layout == HudLayout.CARD
        labels = p.showLabels
        graph = p.showGraph
        stacked = labels && !fit.table && !fit.inline
        size = unit * resources.configuration.fontScale * fit.fontScale
        row = size * if (stacked) 30 else 18
        colors = IntArray(fields.size) { i ->
            if (!p.categoryColors) Color.WHITE else when (fields[i]) {
                HudMetric.GPU_LOAD, HudMetric.GPU_CLOCK -> 0xffc9dcff.toInt()
                HudMetric.FREE_MEMORY, HudMetric.MEMORY_PSI, HudMetric.MEMORY_FULL_PSI -> 0xffdce8f7.toInt()
                HudMetric.CPU_TEMP, HudMetric.GPU_TEMP, HudMetric.BATTERY_TEMP,
                HudMetric.THERMAL_HEADROOM, HudMetric.THERMAL_STATUS -> 0xffffd475.toInt()
                HudMetric.BATTERY_POWER, HudMetric.BATTERY_CURRENT, HudMetric.BATTERY_VOLTAGE,
                HudMetric.BATTERY, HudMetric.BATTERY_RUNTIME -> 0xff94ddff.toInt()
                HudMetric.ELAPSED, HudMetric.SAMPLE_COUNT -> Color.WHITE
                else -> CYAN
            }
        }
        if (p.textShadow) paint.setShadowLayer(unit, 0f, unit, Color.BLACK) else paint.clearShadowLayer()
        dirty = true
        requestLayout()
    }

    fun releaseReadings() {
        snapshot = Hud2Snapshot(0, 0, 0, null)
        values = emptyList()
        contentDescription = null
        dirty = true
    }

    fun submit(next: Hud2Snapshot) {
        if (dirty || snapshot.sample !== next.sample || snapshot.phase != next.phase ||
            (HudMetric.ELAPSED in fields && snapshot.elapsedMs != next.elapsedMs) ||
            (HudMetric.SAMPLE_COUNT in fields && snapshot.persistedSamples != next.persistedSamples)) {
            values = fields.map { reading(it, next) }
            contentDescription = values.joinToString { it.first + " " + it.second }
            dirty = false
            invalidate()
        } else if (graph && snapshot.history !== next.history) invalidate()
        snapshot = next
    }

    override fun onMeasure(w: Int, h: Int) {
        if (!::fit.isInitialized) {
            setMeasuredDimension(0, 0)
            return
        }
        val desired = row * fit.rows + if (graph) 28 * unit else 0f
        setMeasuredDimension(MeasureSpec.getSize(w), resolveSize(ceil(desired).toInt(), h))
    }

    private fun text(c: Canvas, value: String, x: Float, y: Float, limit: Float, font: Float, color: Int) {
        paint.color = color
        paint.textSize = font
        paint.textScaleX = 1f
        val length = paint.measureText(value)
        if (length > limit) paint.textScaleX = (limit / length).coerceIn(.01f, 1f)
        c.drawText(value, x, y, paint)
    }

    override fun onDraw(canvas: Canvas) {
        if (!::fit.isInitialized) return
        val cell = width.toFloat() / fit.columns
        val space = (cell - (if(compass) 13 else 4) * unit).coerceAtLeast(1f)
        val labelWidth = if (!labels || stacked) 0f else space * .48f
        for (i in values.indices) {
            val x = cell * (i % fit.columns) + (if(compass) 10 else 2) * unit
            val top = row * (i / fit.columns)
            if (compass) {
                val left = x - 8*unit
                tilePaint.color = if(i==0) 0x304598ef else 0x167ca8d8
                canvas.drawRoundRect(left,top+unit,left+cell-4*unit,top+row-unit,6*unit,6*unit,tilePaint)
                tilePaint.color = if(i==0) CYAN else colors[i]
                canvas.drawRoundRect(left+2*unit,top+row*.27f,left+4*unit,top+row*.73f,unit,unit,tilePaint)
            }
            val (key, value) = values[i]
            if (labels) text(canvas, key, x, top + (if (stacked) 10 else 13) * size,
                if (stacked) space else labelWidth - unit, 9 * size, Color.LTGRAY)
            text(canvas, value, x + labelWidth, top + row - 4 * size,
                space - labelWidth, 12 * size, colors[i])
        }
        val points = snapshot.history
        if (!graph || points.size < 2) return
        val first = points.first().timeMs
        val span = (points.last().timeMs - first).coerceAtLeast(1L).toFloat()
        val gap = RecordingCadence.readingFreshnessMs(snapshot.intervalMs)
        paint.color = CYAN
        paint.strokeWidth = 1.6f * unit
        for (i in 1 until points.size) {
            val a = points[i - 1]
            val b = points[i]
            val left = a.cpuLoad ?: continue
            val right = b.cpuLoad ?: continue
            if (b.timeMs - a.timeMs > gap) continue
            canvas.drawLine((a.timeMs - first) / span * width, height - unit * (2 + left.toFloat() * .24f),
                (b.timeMs - first) / span * width, height - unit * (2 + right.toFloat() * .24f), paint)
        }
    }
}
