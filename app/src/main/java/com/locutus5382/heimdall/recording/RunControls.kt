package com.locutus5382.heimdall.recording

import android.content.Context
import android.os.SystemClock
import android.widget.Toast
import com.locutus5382.heimdall.engine.RecorderStatus
import kotlinx.coroutines.*

internal object RunControls {
    private val writes = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    fun bookmark(context: Context, id: Long) {
        val app = context.applicationContext
        val now = SystemClock.elapsedRealtime()
        if ((RecorderStatusHub.state.value as? RecorderStatus.Recording)?.sessionId != id) return
        writes.launch {
            val result = try {
                DukoSessionMarkerStore(app).add(id,now,"Bookmark",true)
                "Bookmark saved"
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { "Could not save bookmark" }
            Toast.makeText(app,result,Toast.LENGTH_SHORT).show()
        }
    }

    suspend fun timeline(context: Context, id: Long): List<Pair<Long,String>> = withContext(Dispatchers.IO) {
        val db = HeimdallDatabase.helper(context).readableDatabase
        db.rawQuery("""SELECT m.elapsed_ms-s.started_elapsed_ms, m.label
            FROM duko_session_markers m JOIN sessions s ON m.session_id=s.id
            WHERE s.id=? AND s.started_elapsed_ms IS NOT NULL ORDER BY m.elapsed_ms,m.id""",
            arrayOf(id.toString())).use { rows ->
            buildList { while (rows.moveToNext()) add(rows.getLong(0) to rows.getString(1)) }
        }
    }
}
