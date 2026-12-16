// SPDX-License-Identifier: AGPL-3.0-only
package com.locutus5382.heimdall.ui.v2

import com.locutus5382.heimdall.engine.duko.DukoFrameTimeBounds
import com.locutus5382.heimdall.engine.duko.DukoFrameTimeHistogram
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream
import org.json.JSONObject

/**
 * Reads one explicit, user-selected Xendroid+ run report.
 * Xendroid+ RunReports.write produces a ZIP with run-report.json FIRST,
 * containing run.performance.frameTimeHistogramMs (trailing zero bins trimmed).
 *
 * No cross-app access, network, automatic polling, SQLite writes, or inferred FPS.
 * Imported numbers are user-supplied external evidence, not authenticated or
 * clock-aligned with any Heimdall recording.
 */
internal data class XendroidImportedRun(
    val titleId: String?,
    val runState: String,
    val upstreamBuild: String?,
    val bounds: DukoFrameTimeBounds,
    val guest: com.locutus5382.heimdall.engine.duko.GuestFps? = null,
    val clock: com.locutus5382.heimdall.engine.duko.SessionClock? = null,
)

internal object XendroidRunReportReader {
    private const val MAX_JSON_BYTES = 512 * 1024
    private const val REPORT_ENTRY = "run-report.json"

    private fun isVersionOne(value: Any?): Boolean =
        (value is Int && value == 1) || (value is Long && value == 1L)

    fun read(stream: InputStream): XendroidImportedRun {
        val content = ZipInputStream(stream.buffered()).use { archive ->
            val entry = archive.nextEntry
                ?: throw IllegalArgumentException("The selected ZIP has no report.")
            // Xendroid+ writes run-report.json before timeline.txt. Reject an
            // unexpected first entry instead of scanning potentially huge ZIPs.
            if (entry.isDirectory || entry.name != REPORT_ENTRY) {
                throw IllegalArgumentException("Expected an Xendroid+ run-report.json ZIP.")
            }
            ByteArrayOutputStream().use { output ->
                val buffer = ByteArray(8192)
                var count = 0
                while (true) {
                    val bytes = archive.read(buffer)
                    if (bytes < 0) break
                    count += bytes
                    if (count > MAX_JSON_BYTES) {
                        throw IllegalArgumentException("Xendroid report exceeds the import limit.")
                    }
                    output.write(buffer, 0, bytes)
                }
                output.toByteArray()
            }
        }
        if (content.isEmpty()) throw IllegalArgumentException("Xendroid report is empty.")
        val root = try {
            JSONObject(String(content, Charsets.UTF_8))
        } catch (_: Exception) {
            throw IllegalArgumentException("Xendroid report JSON is invalid.")
        }
        if (!isVersionOne(root.opt("version"))) {
            throw IllegalArgumentException("Unsupported Xendroid report version.")
        }
        val run = root.optJSONObject("run")
            ?: throw IllegalArgumentException("No run record in the Xendroid report.")
        val performance = run.optJSONObject("performance")
            ?: throw IllegalArgumentException("No frame-time measurements in the report.")
        if (performance.has("version") && !isVersionOne(performance.opt("version"))) {
            throw IllegalArgumentException("Unsupported performance-data version.")
        }
        val rawBins = performance.optJSONArray("frameTimeHistogramMs")
            ?: throw IllegalArgumentException("No per-frame histogram in the report.")
        if (rawBins.length() !in 1..DukoFrameTimeHistogram.REQUIRED_BIN_COUNT) {
            throw IllegalArgumentException("Invalid Xendroid frame-time histogram shape.")
        }
        val bins = ArrayList<Long>(rawBins.length())
        for (i in 0 until rawBins.length()) {
            val value = rawBins.opt(i)
            val longValue = (value as? Number)?.toString()?.toLongOrNull()
                ?: throw IllegalArgumentException("Invalid frame-time histogram entry.")
            if (longValue < 0L) {
                throw IllegalArgumentException("Negative frame-time histogram count.")
            }
            bins += longValue
        }
        val bounds = DukoFrameTimeHistogram.analyze(bins)
            ?: throw IllegalArgumentException("Insufficient or invalid per-frame evidence.")
        val title = (run.opt("titleId") as? String).orEmpty().trim()
            .takeIf { it.matches(Regex("[0-9A-Fa-f]{8}")) }?.uppercase()
        val state = (run.opt("state") as? String).orEmpty()
            .takeIf { it in setOf("RUNNING", "ENDED", "FAILED", "INTERRUPTED") }
            ?: "UNKNOWN"
        val build = (run.opt("buildVersion") as? String).orEmpty().trim()
            .takeIf { it.isNotBlank() }?.take(64)
        val guest = performance.optJSONArray("fpsHistogram")?.takeIf { it.length() in 1..241 }?.let { raw ->
            com.locutus5382.heimdall.engine.duko.GuestFps.from(List(raw.length()) { i ->
                (raw.opt(i) as? Number)?.toString()?.toLongOrNull() ?: -1L
            })
        }
        val clock = com.locutus5382.heimdall.engine.duko.SessionClock.from(
            (run.opt("startedAt") as? Number)?.toString()?.toLongOrNull(),
            (run.opt("endedAt") as? Number)?.toString()?.toLongOrNull())
        return XendroidImportedRun(title, state, build, bounds, guest, clock)
    }
}
