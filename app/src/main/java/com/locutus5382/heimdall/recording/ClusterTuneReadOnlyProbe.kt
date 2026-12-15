package com.locutus5382.heimdall.recording

import android.content.Context
import android.net.Uri
import com.locutus5382.heimdall.engine.TuneObservation
import com.locutus5382.heimdall.engine.FrameEvidenceValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Explicitly initiated read-only ClusterTune API query.
 * No copied vendor source, tuning commands, privileged access or writes.
 * Upstream contract: https://github.com/AurelioB/ClusterTune
 */
internal object ClusterTuneReadOnlyProbe {
    private const val AUTHORITY = "com.aure.clustertune.api"
    private val endpoint = Uri.parse("content://$AUTHORITY")
    private const val METHOD = "state.get"

    suspend fun inspect(context: Context): ClusterTuneProbeResult =
        withContext(Dispatchers.IO) { query(context) }

    // Only an authorized, explicitly opted-in start can request this snapshot.
    // A slow vendor process must never hold the recorder or start a polling loop.
    private val pending = java.util.concurrent.atomic.AtomicBoolean(false)
    fun atStart(context: Context): String? {
        if (!context.getSharedPreferences("heimdall_vendor_v1", Context.MODE_PRIVATE)
                .getBoolean("cluster_start", false)) return null
        if (!pending.compareAndSet(false,true)) return "ClusterTune busy"
        val task = java.util.concurrent.FutureTask<String> {
            try {
                val state = (query(context) as? ClusterTuneProbeResult.Available)?.snapshot
                if (state == null) "ClusterTune unavailable" else buildString {
                    append("ClusterTune · ")
                    append(state.effectiveName ?: state.profile ?: "Manual / unknown")
                    if (state.autoActive == true) append(" · Auto Tune target " + (state.targetFps ?: "—") + " FPS")
                    if (state.autoActive == false) append(" · Auto Tune inactive")
                    state.cpuMaximumsMHz.filter { it.second != null }.forEach { (id,mhz) ->
                        append(" · P$id $mhz MHz")
                    }
                    state.gpuMaximumMHz?.let { append(" · GPU ${it.toInt()} MHz") }
                }.replace('\n',' ').take(320)
            } finally { pending.set(false) }
        }
        Thread(task,"Heimdall-ClusterTune").start()
        return try { task.get(800,java.util.concurrent.TimeUnit.MILLISECONDS) }
        catch (_: Exception) { "ClusterTune snapshot unavailable" }
    }

    // One outstanding vendor call at most, even when a content provider stalls.
    private val probing = java.util.concurrent.atomic.AtomicBoolean()
    private val worker by lazy {
        java.util.concurrent.Executors.newSingleThreadExecutor { job ->
            Thread(job,"Heimdall-AutoTune").apply { isDaemon = true }
        }
    }
    suspend fun observe(context: Context): TuneObservation {
        val app = context.applicationContext
        if (app.packageManager.resolveContentProvider(AUTHORITY, 0) == null)
            return TuneObservation(false, reason = "ClusterTune not detected")
        if (!probing.compareAndSet(false,true)) return TuneObservation(null, reason = "ClusterTune busy")
        val response = kotlinx.coroutines.CompletableDeferred<ClusterTuneProbeResult>()
        worker.execute {
            try { response.complete(query(app)) }
            finally { probing.set(false) }
        }
        val result = kotlinx.coroutines.withTimeoutOrNull(800L) { response.await() }
            ?: return TuneObservation(null, reason = "ClusterTune timed out")
        if (result is ClusterTuneProbeResult.Unavailable) return TuneObservation(null, reason = result.explanation)
        val state = (result as ClusterTuneProbeResult.Available).snapshot
        return TuneObservation(state.autoActive, FrameEvidenceValidator.cluster(state.autoActive == true,
            state.tunedPackage, state.backend, state.measuredFps, android.os.SystemClock.elapsedRealtime()))
    }

    private fun query(context: Context): ClusterTuneProbeResult = run {
            val app = context.applicationContext
            try {
                if (app.packageManager.resolveContentProvider(AUTHORITY, 0) == null) {
                    return@run ClusterTuneProbeResult.Unavailable(
                        "ClusterTune API is not installed or not visible."
                    )
                }
                // Provider may request user authorization. It is never called
                // by the sensor sampler. FPS polling requires separate opt-in.
                val reply = app.contentResolver.call(endpoint, METHOD, null, null)
                    ?: return@run ClusterTuneProbeResult.Unavailable(
                        "ClusterTune did not return a response."
                    )
                if (!reply.getBoolean("ok", false)) {
                    val code = reply.getString("code").orEmpty()
                    return@run ClusterTuneProbeResult.Unavailable(
                        when (code) {
                            "access_pending" -> "Approve Heimdall in ClusterTune, then retry."
                            "access_denied" -> "ClusterTune access was denied. You can approve it in ClusterTune."
                            "unavailable" -> "ClusterTune reports that its tuning state is unavailable."
                            else -> "ClusterTune API response: " + code.take(60).ifEmpty { "unavailable" }
                        }
                    )
                }
                val data = reply.getString("data")
                    ?: return@run ClusterTuneProbeResult.Unavailable(
                        "ClusterTune returned no state data."
                    )
                if (data.length > 64_000) {
                    ClusterTuneProbeResult.Unavailable(
                        "ClusterTune response exceeds the read-only inspection limit."
                    )
                } else ClusterTuneProbeResult.Available(parseClusterTuneState(data))
            } catch (failure: SecurityException) {
                ClusterTuneProbeResult.Unavailable("ClusterTune access was blocked by Android.")
            } catch (failure: Exception) {
                ClusterTuneProbeResult.Unavailable(
                    "ClusterTune read-only inspection failed: " +
                        failure.javaClass.simpleName.take(60)
                )
            }
        }
}

internal sealed interface ClusterTuneProbeResult {
    data class Available(val snapshot: ClusterTuneStateSnapshot) : ClusterTuneProbeResult
    data class Unavailable(val explanation: String) : ClusterTuneProbeResult
}

internal data class ClusterTuneStateSnapshot(
    val profile: String?,
    val effectiveName: String?,
    val effectiveSource: String?,
    val cpuMaximumsMHz: List<Pair<Int, Long?>>,
    val gpuMaximumMHz: Double?,
    val executionMethod: String?,
    val autoActive: Boolean? = null,
    val targetFps: Int? = null,
    val measuredFps: Double? = null,
    val tunedPackage: String? = null,
    val backend: String? = null,
)

/** Treat explicit JSON null, an absent key and blank text equally. */
private fun optionalText(value: JSONObject?, key: String, max: Int): String? {
    if (value == null || value.isNull(key)) return null
    return value.optString(key).trim()
        .takeIf { it.isNotBlank() && it != "null" }?.take(max)
}

/** Parse only bounded, documented read-only fields; missing values stay null. */
internal fun parseClusterTuneState(json: String): ClusterTuneStateSnapshot {
    val root = JSONObject(json)
    val profile = optionalText(root.optJSONObject("profile"), "name", 100)
    val effective = root.optJSONObject("effective")
    val cpu = root.optJSONArray("cpu")
    val limits = buildList {
        if (cpu != null) {
            for (i in 0 until minOf(cpu.length(), 16)) {
                val value = cpu.optJSONObject(i) ?: continue
                val id = value.optInt("id", -1).takeIf { it >= 0 } ?: continue
                val maxKHz = value.optLong("max_khz", -1L).takeIf { it > 0L }
                add(id to maxKHz?.div(1000L))
            }
        }
    }
    val gpuHz = root.optJSONObject("gpu")
        ?.optLong("max_hz", -1L)?.takeIf { it > 0L }
    val tune = root.optJSONObject("auto_tune")
    val valid = optionalText(tune,"status",32) in setOf("monitoring","recovering","optimizing","watching_trial")
    return ClusterTuneStateSnapshot(
        measuredFps = if (valid) (tune?.opt("measured_fps") as? Number)?.toDouble() else null,
        tunedPackage = optionalText(tune,"package",256),
        backend = optionalText(tune,"frame_backend",64),
        profile = profile,
        effectiveName = optionalText(effective, "name", 100),
        effectiveSource = optionalText(effective, "source", 50),
        cpuMaximumsMHz = limits.distinctBy { it.first }.sortedBy { it.first },
        gpuMaximumMHz = gpuHz?.div(1_000_000.0),
        executionMethod = optionalText(root, "execution_method", 50),
        autoActive = root.optJSONObject("auto_tune")?.opt("active") as? Boolean,
        targetFps = root.optJSONObject("auto_tune")?.optInt("target_fps")?.takeIf { it in 1..1000 },
    )
}
