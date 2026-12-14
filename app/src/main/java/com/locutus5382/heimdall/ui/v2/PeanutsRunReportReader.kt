// SPDX-License-Identifier: AGPL-3.0-only
package com.locutus5382.heimdall.ui.v2

import java.io.InputStream
import java.io.ByteArrayOutputStream
import org.json.JSONObject
import org.json.JSONTokener
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

/** Independent consumer of Peanuts Native session-report v1, not a live FPS source. */
internal data class PeanutsImportedRun(
    val titleId: String?, val name: String, val gameVersion: String?,
    val appVersion: String?, val device: String?, val android: String?,
    val driver: String?, val playedSeconds: Long, val fpsAverage: Double?,
    val reportedLow1: Double?, val stutters: Long?, val wattsAverage: Double?,
    val energyWh: Double?, val peakSocC: Double?, val settings: String?,
    val fpsHistory: List<Double?>,
)

internal object PeanutsRunReportReader {
    private const val MAX_BYTES = 64 * 1024
    fun read(stream: InputStream): PeanutsImportedRun {
        val buffer = ByteArray(4096)
        val out = ByteArrayOutputStream()
        while (true) {
            val n = stream.read(buffer)
            if (n < 0) break
            require(n > 0 && out.size() + n <= MAX_BYTES) { "Report exceeds 64 KiB or cannot be read." }
            out.write(buffer, 0, n)
        }
        val root = try {
            val decoder = Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            val text = decoder.decode(ByteBuffer.wrap(out.toByteArray())).toString()
            checkDepth(text)
            val tokener = JSONTokener(text)
            val obj = tokener.nextValue() as? JSONObject ?: error("Not an object")
            check(tokener.nextClean() == 0.toChar())
            obj
        } catch (_: Exception) { throw IllegalArgumentException("Invalid Peanuts report JSON.") }
        fun integer(key: String): Long? {
            val raw = root.opt(key)
            if (raw == null || raw == JSONObject.NULL) return null
            return when (raw) {
                is Int -> raw.toLong()
                is Long -> raw
                else -> throw IllegalArgumentException("Invalid integer: " + key)
            }
        }
        require(integer("report") == 1L) { "Unsupported Peanuts report version." }
        fun str(key: String, max: Int = 256): String? {
            val raw = root.opt(key)
            if (raw == null || raw == JSONObject.NULL) return null
            require(raw is String && raw.length <= max) { "Invalid text: " + key }
            return raw.filterNot { it.isISOControl() }.trim().takeIf { it.isNotEmpty() }
        }
        fun measurement(raw: Any?, key: String, low: Double, high: Double, sentinel: Boolean = true): Double? {
            if (raw == null || raw == JSONObject.NULL) return null
            require(raw is Number) { "Invalid number: " + key }
            val n = raw.toDouble()
            if (sentinel && n == -1.0) return null
            require(n.isFinite() && n in low..high) { "Out-of-range number: " + key }
            return n
        }
        val name = str("name") ?: throw IllegalArgumentException("Missing game name.")
        val title = str("title_id", 16)?.also {
            require(it.matches(Regex("[0-9A-Fa-f]{16}"))) { "Invalid game title ID." }
        }?.uppercase(java.util.Locale.ROOT)
        val duration = integer("played_s") ?: throw IllegalArgumentException("Missing session duration.")
        require(duration in 0L..31_536_000L) { "Invalid session duration." }
        val rawHistory = root.optJSONArray("fps") ?: throw IllegalArgumentException("Missing FPS history.")
        require(rawHistory.length() <= 120) { "Too many FPS history points." }
        val history = List(rawHistory.length()) { i ->
            measurement(rawHistory.opt(i), "fps", 0.0, 1000.0, false)
        }
        val stutters = integer("stutters")?.also { require(it in 0L..Long.MAX_VALUE) { "Invalid stutter count." } }
        return PeanutsImportedRun(title, name, str("version"), str("app"), str("device"),
            str("android"), str("driver"), duration,
            measurement(root.opt("fps_avg"), "fps_avg", 0.0, 1000.0),
            measurement(root.opt("fps_low1"), "fps_low1", 0.0, 1000.0), stutters,
            measurement(root.opt("watts_avg"), "watts_avg", 0.0, 1000.0),
            measurement(root.opt("wh_used"), "wh_used", 0.0, 1_000_000.0, false),
            measurement(root.opt("soc_peak"), "soc_peak", -30.0, 200.0),
            str("settings", 4096), history)
    }
    /** Android's JSON parser is recursive. Bound nesting before passing any
     * user-selected document to it, including ignored extension fields. */
    private fun checkDepth(text: String) {
        var depth = 0
        var inString = false
        var escaped = false
        for (c in text) {
            if (inString) {
                if (escaped) escaped = false
                else if (c == '\\') escaped = true
                else if (c == '"') inString = false
            } else when (c) {
                '"' -> inString = true
                '{', '[' -> { depth++; require(depth <= 12) }
                '}', ']' -> { depth--; require(depth >= 0) }
                // Android JSONTokener accepts single quotes and comments as
                // extensions; refuse them so this guard matches string syntax.
                '\'', '/', '#' -> throw IllegalArgumentException("Expected JSON.")
            }
        }
        require(depth == 0 && !inString && !escaped)
    }

}
