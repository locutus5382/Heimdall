package com.locutus5382.heimdall.recording

import android.content.Context
import android.os.BatteryManager
import com.locutus5382.heimdall.engine.FrameSourceType
import com.locutus5382.heimdall.engine.duko.*
import kotlinx.coroutines.*

internal data class PlaySource(val pkg: String,val backend: String)
internal data class PlayResult(val review: GameplayReview,val sources: List<PlaySource>,val source: PlaySource?)

/** Read-only. Stream ordered sensor rows, retain only the selected app's short intervals. */
internal object GameplayReader {
    suspend fun load(context: Context, id: Long, window: DukoWindow, only: Boolean,
                     requested: PlaySource?): PlayResult = withContext(Dispatchers.IO) {
        val db = HeimdallDatabase.helper(context).readableDatabase
        val args = arrayOf(id.toString(),window.startMs.toString(),window.endMs.toString())
        val cadence = db.rawQuery("SELECT sample_interval_ms FROM sessions WHERE id=? AND status='COMPLETED'",
            arrayOf(id.toString())).use { c -> check(c.moveToFirst()); c.getLong(0) }
        val filter = """session_id=? AND elapsed_ms BETWEEN ? AND ?
            AND origin=? AND duration_ms BETWEEN 250 AND 5000 AND frames BETWEEN 1 AND duration_ms
            AND elapsed_ms-duration_ms>=CAST(? AS INTEGER)"""
        val frameArgs = args + arrayOf(FrameSourceType.SURFACE_LAYER.name,args[1])
        val options = db.rawQuery("""SELECT package_name,backend FROM frame_buckets WHERE $filter
            GROUP BY package_name,backend ORDER BY SUM(duration_ms) DESC,package_name,backend""",
            frameArgs).use { c -> buildList {
            while (c.moveToNext()) add(PlaySource(c.getString(0),c.getString(1)))
        } }
        val chosen = requested?.takeIf { it in options } ?: options.firstOrNull()
        val job = currentCoroutineContext()
        val frames = chosen?.let {
            db.rawQuery("""SELECT elapsed_ms,duration_ms,frames FROM frame_buckets WHERE $filter
                AND package_name=? AND backend=? ORDER BY elapsed_ms""",
                frameArgs + arrayOf(it.pkg,it.backend))
        }
        frames.use { cursor ->
            val spans = sequence {
                if (cursor != null) while (cursor.moveToNext()) {
                    if (cursor.position % 128 == 0) job.ensureActive()
                    val at = cursor.getLong(0)
                    yield(PresentedSpan(at-cursor.getLong(1),at,cursor.getLong(2)))
                }
            }
            val analysis = GameplayAccumulator(window,only,cadence,input=spans.iterator())
            if (!only || chosen != null) db.rawQuery("""SELECT elapsed_ms,cpu_load_pct,gpu_load_pct,
                cpu_core_load_pct,battery_current_ua,battery_voltage_mv,battery_plugged,battery_status,
                psi_memory_some_avg10,cpu_temp_c FROM samples INDEXED BY samples_session_elapsed_idx
                WHERE session_id=? AND elapsed_ms BETWEEN ? AND ? ORDER BY elapsed_ms,id""",args).use { c ->
                fun number(i: Int) = if (c.isNull(i)) null else c.getDouble(i)
                while (c.moveToNext()) {
                    if (c.position % 128 == 0) job.ensureActive()
                    val power = if (!c.isNull(6) && c.getInt(6) == 0 &&
                        c.getInt(7) == BatteryManager.BATTERY_STATUS_DISCHARGING &&
                        c.getLong(4) in -15_000_000L..-1_000L && c.getInt(5) in 2500..10000)
                        -c.getLong(4).toDouble() * c.getInt(5) / 1e9 else null
                    analysis.sample(PlaySample(c.getLong(0),number(1),number(2),
                        CoreLoadCodec.decode(c.getString(3)).values.maxOrNull(),power,number(8),number(9)))
                }
            }
            PlayResult(analysis.finish(),options,chosen)
        }
    }
}
