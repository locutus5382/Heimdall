package com.locutus5382.heimdall.recording

import android.content.Context
import com.locutus5382.heimdall.engine.RecordingCadence

/** Local next-session choice shared by every START entry point. */
internal class RecordingCadenceStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        "heimdall_recorder_v1", Context.MODE_PRIVATE)

    fun intervalMs(): Long = RecordingCadence.normalize(prefs.getLong("interval_ms_v2", 3_000L))

    fun setIntervalMs(value: Long) {
        require(value in RecordingCadence.options)
        prefs.edit().putLong("interval_ms_v2", value).apply()
    }

    /** Source compatibility for old callers; no 2s option for new sessions. */
    fun setLightweight(enabled: Boolean) = setIntervalMs(if (enabled) 5_000L else 3_000L)
}
