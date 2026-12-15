package com.locutus5382.heimdall.recording

import android.content.Context
import com.heimdall.fps.transport.TimestatsTransport
import android.os.SystemClock
import com.locutus5382.heimdall.engine.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.util.Locale

data class FpsTrace(val title: String, val values: List<Pair<Long,Double>>) {
    val summary: String get() = if (values.isEmpty()) title else String.format(Locale.US,"%s · %.1f FPS poll mean · %d polls",
        title, values.map { it.second }.average(),values.size)
}

internal object FrameMonitor {
    data class Live(val session: Long, val value: FrameEvidence, val mean: Double, val show: Boolean)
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
        refresh(context)
    }

    fun preview(context: Context, visible: Boolean) {
        preview = visible
        if (session == null) refresh(context)
    }

    fun setHudVisible(visible: Boolean) {
        live.value = live.value?.copy(show = visible)
    }

    fun refresh(context: Context) {
        controller?.disable()
        live.value = null
        val id = session
        val settings = prefs(context)
        if (!settings.getBoolean("enabled",false) || (id == null && !preview)) {
            statusText.value = "Idle"
            return
        }
        val cluster = settings.getBoolean("cluster", false)
        val factory = transport
        val module = controller ?: FpsModuleController(object : CoroutineScope {
            override val coroutineContext = Dispatchers.Main.immediate
        }).also { controller = it }
        statusText.value = "Starting FPS provider"
        module.enable(factory = {
            when {
                cluster -> ClusterTuneReader(context)
                factory != null -> SurfaceFlingerTimestatsProvider(factory(), SystemClock::elapsedRealtime)
                else -> null
            }
        }, status = {
            live.value = null
            statusText.value = it
        }) { value, mean ->
            if (value == null || value.app == context.packageName) {
                live.value = null
                statusText.value = if (cluster) "Waiting for active Auto Tune data" else "Waiting for foreground layer"
            } else {
                live.value = Live(id ?: -1L,value,mean,settings.getBoolean("hud",true))
                statusText.value = "${value.origin} · ${value.app} · ${value.backend}"
                if (id != null && settings.getBoolean("save",true)) withContext(Dispatchers.IO) {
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

    private class ClusterTuneReader(private val context: Context) : FrameProvider {
        override suspend fun start() = true
        override suspend fun stop() = Unit
        override suspend fun read(): FrameEvidence? {
            val result = ClusterTuneReadOnlyProbe.inspect(context)
            val data = (result as? ClusterTuneProbeResult.Available)?.snapshot ?: return null
            return FrameEvidenceValidator.cluster(data.autoActive == true,data.tunedPackage,
                data.backend,data.measuredFps,SystemClock.elapsedRealtime())
        }
    }

    suspend fun history(context: Context,id: Long): FpsTrace? = withContext(Dispatchers.IO) {
        val points = ArrayList<Pair<Long,Double>>()
        val sources = linkedSetOf<String>()
        var identity: List<String>? = null
        HeimdallDatabase.helper(context).readableDatabase.rawQuery("""
            SELECT f.elapsed_ms-s.started_elapsed_ms, f.origin, f.package_name, f.backend, f.fps
            FROM frame_buckets f JOIN sessions s ON s.id=f.session_id
            WHERE f.session_id=? AND s.started_elapsed_ms IS NOT NULL ORDER BY f.elapsed_ms
        """.trimIndent(),arrayOf(id.toString())).use { rows ->
            while (rows.moveToNext()) {
                val source = listOf(rows.getString(1),rows.getString(2),rows.getString(3))
                sources += source.first()
                if (identity != null && identity != source) {
                    points.clear()
                    while (rows.moveToNext()) sources += rows.getString(1)
                    return@withContext FpsTrace(sources.joinToString(" / ") + " · Multiple sources or apps, no combined mean", emptyList())
                }
                identity = source
                points.add(rows.getLong(0) to rows.getDouble(4))
            }
        }
        identity?.let { FpsTrace(it.joinToString(" · "),points) }
    }
}

/** Main-thread runtime injection point. A null factory disconnects the transport. */
object FpsRuntime {
    fun install(context: Context, factory: (() -> TimestatsTransport)?) {
        check(android.os.Looper.myLooper() == android.os.Looper.getMainLooper())
        FrameMonitor.install(context, factory)
    }
}
