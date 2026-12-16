package com.locutus5382.heimdall.recording

import android.content.Context
import android.os.Debug
import android.os.SystemClock
import com.locutus5382.heimdall.engine.ProcessLoad
import com.locutus5382.heimdall.engine.deltaFromHidden
import com.locutus5382.heimdall.engine.BackgroundMemory
import com.locutus5382.heimdall.engine.RecorderStatus
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

/** Opt-in, service-owned. No changes to the recorder tick or saved sensor data. */
internal object GameplayMemory {
    private const val KEY = "background_pss"
    private val enabled = MutableStateFlow(false)
    private val latest = MutableStateFlow("")
    val samples = latest.asStateFlow()
    fun enabled(context: Context) = prefs(context).getBoolean(KEY, false)
    fun summary(context: Context) = prefs(context).getString("summary", "").orEmpty()
    private fun prefs(context: Context) = context.getSharedPreferences("memory_probe", Context.MODE_PRIVATE)

    fun set(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY, value).apply()
        enabled.value = value
    }

    suspend fun monitor(context: Context, status: StateFlow<RecorderStatus>) {
        enabled.value = enabled(context)
        enabled.collectLatest { active ->
            if (!active) return@collectLatest
            val recording = status.map { (it as? RecorderStatus.Recording)?.sessionId }.distinctUntilChanged()
            combine(recording, AppVisibilityHub.visible, mode) { id, visible, key ->
                if (visible || id == null) null else id to key
            }.distinctUntilChanged().collectLatest session@{ activeMode ->
                val (id,key) = activeMode ?: return@session
                var previousCpu = android.os.Process.getElapsedCpuTime()
                var previousTime = SystemClock.elapsedRealtime()
                delay(10_000)
                while (currentCoroutineContext().isActive) {
                    runCatching {
                        val kib = withContext(Dispatchers.IO) { Debug.getPss() }
                        if (kib > 0 && enabled.value && !AppVisibilityHub.visible.value &&
                            (status.value as? RecorderStatus.Recording)?.sessionId == id && mode.value == key) {
                            if (lastId != id) {
                                stats.clear()
                                loads.clear()
                                lastId = id
                            }
                            val cpu = android.os.Process.getElapsedCpuTime()
                            val time = SystemClock.elapsedRealtime()
                            loads[key] = (loads[key] ?: ProcessLoad()).add(cpu - previousCpu, time - previousTime)
                            previousTime = time
                            previousCpu = cpu
                            stats[key] = (stats[key] ?: BackgroundMemory()).add(kib)
                            latest.value = "Run #$id\n" + stats.entries.joinToString("\n") { (k,v) ->
                                val delta = if (k == "HUD hidden") "" else v.deltaFromHidden(stats["HUD hidden"])
                                "$k   ${v.summary()}${loads[k]?.summary().orEmpty()}$delta"
                            }
                            prefs(context).edit().putString("summary", latest.value).apply()
                        }
                    }.onFailure { if (it is CancellationException) throw it }
                    delay(30_000)
                }
            }
        }
    }

    val mode = MutableStateFlow("HUD hidden")
    private val loads = linkedMapOf<String, ProcessLoad>()
    private var lastId: Long? = null
    private val stats = linkedMapOf<String, BackgroundMemory>()
}
