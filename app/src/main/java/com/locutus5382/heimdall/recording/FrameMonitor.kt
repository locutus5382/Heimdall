package com.locutus5382.heimdall.recording

import android.content.Context
import com.heimdall.fps.transport.TimestatsTransport
import android.os.SystemClock
import com.locutus5382.heimdall.engine.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.util.Locale

data class FpsTrace(val title: String, val values: List<Pair<Long,Double>>,
                    val intervals: FrameIntervals = FrameIntervals(), val sessionMs: Long = 0,
                    val presented: Boolean = false, val segments: List<FpsTrace> = emptyList(),
                    val polls: List<FramePoll> = emptyList()) {
    fun windows(range: com.locutus5382.heimdall.engine.duko.DukoWindow) =
        segments.ifEmpty { listOf(this) }.mapNotNull { frameWindow(range,it.polls,it.presented,it.title) }

    val rate by lazy { intervals.rate ?: values.asSequence().map { it.second }.average() }
    val coverage get() = intervals.coverage(sessionMs)
    val printSummary get() = if (values.isEmpty()) title else buildString {
        append(if (presented) "Presented" else "ClusterTune")
        append(String.format(Locale.US," %.1f FPS",rate))
        append(if (presented) " interval mean" else " poll mean")
        coverage?.let { append(String.format(Locale.US," · %.1f%% coverage",it)) }
        append(" · ").append(values.size).append(" polls · ").append(title.substringAfter(" · "))
    }
    val extremes by lazy { values.minByOrNull { it.second } to values.maxByOrNull { it.second } }
    val summary: String get() = if (values.isEmpty()) title else String.format(Locale.US,"%s · %.1f FPS %s · %d polls",
        title,rate,if (intervals.rate != null) "interval mean" else "poll mean",values.size)
}

internal object FrameMonitor {
    data class Live(val session: Long, val value: FrameEvidence, val mean: Double)
    data class Indicator(val session: Long?, val text: String, val evidence: FrameEvidence? = null)
    val indicator = MutableStateFlow(Indicator(null,"FPS …"))
    val targetName = MutableStateFlow<String?>(null)
    private var tracking: GameTracking? = null
    fun resetTracking(context: Context) {
        tracking = null
        targetName.value = null
        refresh(context)
    }
    val live = MutableStateFlow<Live?>(null)
    val statusText = MutableStateFlow("Native FPS unavailable")
    fun prefs(context: Context) = context.getSharedPreferences("frame_settings",Context.MODE_PRIVATE)

    // Service callbacks, settings and installation run on the main thread.
    private var session: Long? = null
    private var preview = false
    private var controller: FpsModuleController? = null
    private var transport: (() -> TimestatsTransport)? = null

    fun install(context: Context, factory: (() -> TimestatsTransport)?) {
        transport = factory
        refresh(context.applicationContext)
    }

    fun recording(context: Context, id: Long?) {
        if (session == id) return
        session = id
        resetTracking(context)
    }

    fun preview(context: Context, visible: Boolean) {
        preview = visible
        if (session == null) refresh(context)
    }

    fun setHudVisible(context: Context, visible: Boolean) {
        prefs(context).edit().putBoolean("hud",visible).apply()
    }

    val hasPlugin get() = transport != null
    data class Health(val attempts: Long = 0, val valid: Long = 0, val lastMs: Long? = null,
                      val switches: Int = 0, val source: String? = null)
    val health = MutableStateFlow(Health())

    fun mode(context: Context): FpsMode {
        val p = prefs(context)
        return FpsMode.values().firstOrNull { it.name == p.getString("source", null) }
            ?: if (p.getBoolean("cluster", false)) FpsMode.CLUSTER else FpsMode.AUTO
    }

    fun refresh(context: Context) {
        controller?.disable()
        live.value = null
        health.value = Health()
        val id = session
        indicator.value = Indicator(id,"FPS …")
        val settings = prefs(context)
        if (!settings.getBoolean("enabled",false) || (id == null && !preview)) {
            statusText.value = "Idle"
            return
        }
        val tracker = if (id == null) null else tracking ?: GameTracking(
            settings.getBoolean("follow_all",false), settings.getString("target",null), context.packageName
        ).also { tracking = it; targetName.value = it.target }
        val selection = mode(context)
        val factory = transport?.takeIf { settings.getBoolean("plugin_allowed",false) }
        val module = controller ?: FpsModuleController(object : CoroutineScope {
            override val coroutineContext = Dispatchers.Main.immediate
        }).also { controller = it }
        statusText.value = "Checking FPS sources"
        var denied: TuneObservation? = null
        var foreground: String? = null
        module.monitor(select = {
            foreground = null
            val tune = denied ?: ClusterTuneReadOnlyProbe.observe(context).also {
                if (it.active == null && it.reason.contains("approve", ignoreCase = true)) denied = it
            }
            frameRoute(selection, factory != null, tune)
        }, create = {
            val provider = SurfaceFlingerTimestatsProvider(checkNotNull(factory).invoke(), SystemClock::elapsedRealtime)
            object : FrameProvider by provider, ForegroundSample {
                override val sampleReason get() = provider.waitReason
                override suspend fun read(): FrameEvidence? = provider.read().also {
                    foreground = provider.verifiedForeground
                }
            }
        }) { raw, mean, reason ->
            val decision = tracker?.accept(raw,foreground)
            if (tracker != null) targetName.value = tracker.target
            val value = if (decision != null) decision.reading else raw?.takeUnless { it.app == context.packageName }
            val save = settings.getBoolean("save",true)
            if (id != null && save && decision?.marker != null) {
                try {
                    DukoSessionMarkerStore(context).add(id,SystemClock.elapsedRealtime(),requireNotNull(decision.marker),true)
                } catch (cancel: CancellationException) { throw cancel }
                catch (_: Exception) { /* Annotation failures must not stop sampling. */ }
            }
            val old = health.value
            val key = value?.let { "${it.origin} · ${it.app} · ${it.backend}" }
            health.value = Health(old.attempts + 1,old.valid + (if (value == null) 0 else 1),
                value?.timeMs ?: old.lastMs,old.switches + (if (key != null && old.source != null &&
                    key != old.source) 1 else 0),key ?: old.source)
            if (value == null) {
                live.value = null
                val pending = decision?.waiting == true
                val failed = reason.contains("unavailable",true) || reason.contains("paused",true) ||
                    reason.contains("timed out") || reason.contains("repeated timeouts") || reason == "No permitted live source"
                indicator.value = Indicator(id,when {
                    failed -> "FPS !"
                    pending -> "FPS ↻"
                    old.attempts == 0L || reason.startsWith("First sample") -> "FPS …"
                    else -> "FPS —"
                })
                statusText.value = when {
                    failed -> reason
                    pending -> tracker?.target?.let { "Waiting for $it to return" } ?: "Waiting for a game"
                    raw != null -> "Waiting for another app"
                    else -> reason
                }
            } else {
                live.value = Live(id ?: -1L,value,mean)
                indicator.value = Indicator(id,"FPS —",value)
                statusText.value = key.orEmpty()
                if (id != null && save) withContext(Dispatchers.IO) {
                    ensureActive()
                    HeimdallDatabase.helper(context).writableDatabase.execSQL("""
                        INSERT INTO frame_buckets
                        (session_id,elapsed_ms,origin,package_name,backend,fps,frames,duration_ms)
                        SELECT id,?,?,?,?,?,?,? FROM sessions WHERE id=? AND status='RECORDING'
                    """.trimIndent(),arrayOf<Any?>(value.timeMs,value.origin.name,value.app,
                        value.backend,value.fps,value.frames,value.durationMs,id))
                }
            }
        }
    }

    suspend fun history(context: Context,id: Long): FpsTrace? = withContext(Dispatchers.IO) {
        val segments = mutableListOf<FpsTrace>()
        var points = ArrayList<Pair<Long,Double>>()
        var polls = ArrayList<FramePoll>()
        val sources = linkedSetOf<String>()
        var identity: List<String>? = null
        HeimdallDatabase.helper(context).readableDatabase.rawQuery("""
            SELECT f.elapsed_ms-s.started_elapsed_ms, f.origin, f.package_name, f.backend, f.fps, f.frames, f.duration_ms,
                s.ended_at_ms-s.started_at_ms, f.elapsed_ms
            FROM frame_buckets f JOIN sessions s ON s.id=f.session_id
            WHERE f.session_id=? AND s.started_elapsed_ms IS NOT NULL ORDER BY f.elapsed_ms
        """.trimIndent(),arrayOf(id.toString())).use { rows ->
            val job = currentCoroutineContext()
            while (rows.moveToNext()) {
                if (rows.position % 128 == 0) job.ensureActive()
                val source = listOf(rows.getString(1),rows.getString(2),rows.getString(3))
                sources += source.first()
                if (identity != source) {
                    points = ArrayList()
                    polls = ArrayList()
                    segments += FpsTrace(source.joinToString(" · "),points,sessionMs = rows.getLong(7),
                        polls = polls, presented = source.first() == FrameSourceType.SURFACE_LAYER.name)
                    identity = source
                }
                val at = rows.getLong(0)
                polls.add(FramePoll(rows.getLong(8), rows.getDouble(4),
                    if (rows.isNull(5)) null else rows.getLong(5),
                    if (rows.isNull(6)) null else rows.getLong(6)))
                points.add(at to rows.getDouble(4))
                if (segments.last().presented) segments.last().intervals.add(at,rows.getLong(5),rows.getLong(6))
            }
        }
        when (segments.size) {
            0 -> null
            1 -> segments.single()
            else -> FpsTrace(sources.joinToString(" / ") + " · Multiple sources or apps, no combined mean",
                emptyList(), segments = segments)
        }
    }
}

/** Main-thread runtime injection point. A null factory disconnects the transport. */
object FpsRuntime {
    fun install(context: Context, factory: (() -> TimestatsTransport)?) {
        check(android.os.Looper.myLooper() == android.os.Looper.getMainLooper())
        FrameMonitor.install(context, factory)
    }
}
