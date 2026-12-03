package com.locutus5382.heimdall.recording

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Explicitly initiated read-only ClusterTune API query.
 * No copied vendor source, tuning commands, privileged access or polling.
 * Upstream contract: https://github.com/AurelioB/ClusterTune
 */
internal object ClusterTuneReadOnlyProbe {
    private const val AUTHORITY = "com.aure.clustertune.api"
    private val endpoint = Uri.parse("content://$AUTHORITY")
    private const val METHOD = "state.get"

    suspend fun inspect(context: Context): ClusterTuneProbeResult =
        withContext(Dispatchers.IO) {
            val app = context.applicationContext
            try {
                if (app.packageManager.resolveContentProvider(AUTHORITY, 0) == null) {
                    return@withContext ClusterTuneProbeResult.Unavailable(
                        "ClusterTune API is not installed or not visible."
                    )
                }
                // Provider may request user authorization. It is never called
                // automatically during a recording or on the sample path.
                val reply = app.contentResolver.call(endpoint, METHOD, null, null)
                    ?: return@withContext ClusterTuneProbeResult.Unavailable(
                        "ClusterTune did not return a response."
                    )
                if (!reply.getBoolean("ok", false)) {
                    val code = reply.getString("code").orEmpty()
                    return@withContext ClusterTuneProbeResult.Unavailable(
                        when (code) {
                            "access_pending" -> "Approve Heimdall in ClusterTune, then retry."
                            "access_denied" -> "ClusterTune access was denied. You can approve it in ClusterTune."
                            "unavailable" -> "ClusterTune reports that its tuning state is unavailable."
                            else -> "ClusterTune API response: " + code.take(60).ifEmpty { "unavailable" }
                        }
                    )
                }
                val data = reply.getString("data")
                    ?: return@withContext ClusterTuneProbeResult.Unavailable(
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
    return ClusterTuneStateSnapshot(
        profile = profile,
        effectiveName = optionalText(effective, "name", 100),
        effectiveSource = optionalText(effective, "source", 50),
        cpuMaximumsMHz = limits.distinctBy { it.first }.sortedBy { it.first },
        gpuMaximumMHz = gpuHz?.div(1_000_000.0),
        executionMethod = optionalText(root, "execution_method", 50),
    )
}
