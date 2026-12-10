package com.locutus5382.heimdall.recording

import android.content.Context

/** Local next-session choice, shared by dashboard, notification and QS START.
 * Never changes the interval of a running session or starts a sampler. */
internal class RecordingCadenceStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        "heimdall_recorder_v1", Context.MODE_PRIVATE)

    fun intervalMs(): Long = if (prefs.getBoolean("lightweight", false)) 3_000L else 2_000L

    fun setLightweight(enabled: Boolean) {
        prefs.edit().putBoolean("lightweight", enabled).apply()
    }
}
