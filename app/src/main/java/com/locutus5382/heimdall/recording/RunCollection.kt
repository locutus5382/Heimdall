package com.locutus5382.heimdall.recording

import android.content.Context
import android.net.Uri
import com.locutus5382.heimdall.engine.writeRunCsvZip
import kotlinx.coroutines.*

/** Only user-selected completed runs. The recording service retains ownership of open rows. */
internal class RunCollection(context: Context) {
    private val app = context.applicationContext

    suspend fun remove(runs: List<SavedSession>) = withContext(Dispatchers.IO) {
        require(runs.isNotEmpty())
        val db = HeimdallDatabase.helper(app).writableDatabase
        db.beginTransaction()
        try {
            for (run in runs) {
                ensureActive()
                val keys = arrayOf(run.id.toString(),run.startedAtMs.toString())
                val condition = "id=? AND started_at_ms=? AND status='COMPLETED' AND ended_at_ms IS NOT NULL"
                check(db.rawQuery("SELECT id FROM sessions WHERE $condition",keys).use { it.moveToFirst() })
                db.delete("samples","session_id=?",arrayOf(keys[0]))
                check(db.delete("sessions",condition,keys) == 1)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        for (name in listOf("heimdall_run_names_v1","heimdall_report_links_v1","heimdall_vendor_v1","run_stars","run_archive")) {
            val edit = app.getSharedPreferences(name,Context.MODE_PRIVATE).edit()
            for (run in runs) {
                val key = "run_${run.id}_${run.startedAtMs}"
                edit.remove(key).remove("fps_$key")
            }
            edit.apply()
        }
    }

    /** Stream one CSV at a time. Never include package names or imported reports. */
    suspend fun export(ids: List<Long>, uri: Uri) = withContext(Dispatchers.IO) {
        require(ids.isNotEmpty())
        val archive = SessionArchive(app)
        val destination = checkNotNull(app.contentResolver.openOutputStream(uri,"wt"))
        writeRunCsvZip(ids,destination) { id, stream -> archive.exportCsv(id,stream) }
    }
}
