package com.locutus5382.heimdall.recording

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.os.Process
import java.io.File
import java.util.Locale

/**
 * PULSE-inspired black-box forensics, independently implemented for a
 * read-only recorder. Bounded ring; no disk reads/writes and no new threads
 * on the 2-second sample path. The original SQLite rows remain authoritative.
 */
internal object RecorderForensics {
    private const val CAPACITY = 96
    private val times = LongArray(CAPACITY)
    private val events = arrayOfNulls<String>(CAPACITY)
    private var count = 0
    private var next = 0

    @Synchronized fun note(event: String) {
        // Call only on transitions/errors, not for every sensor sample.
        times[next] = System.currentTimeMillis()
        events[next] = event.take(180).replace('\n', ' ').replace('\r', ' ')
        next = (next + 1) % CAPACITY
        if (count < CAPACITY) count++
    }

    @Synchronized fun recent(max: Int = 30): List<String> {
        val total = count.coerceAtMost(max.coerceIn(0, CAPACITY))
        val start = (next - total + CAPACITY) % CAPACITY
        return List(total) { index ->
            val i = (start + index) % CAPACITY
            times[i].toString() + " " + (events[i] ?: "-")
        }
    }

    /** OOM/uncaught exception handling must never mask the original crash. */
    fun installCrashCapture(context: Context) {
        val app = context.applicationContext
        val old = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, failure ->
            try {
                val dir = File(app.filesDir, "forensics")
                dir.mkdirs()
                File(dir, "last-crash.txt").writeText(buildString {
                    appendLine("HEIMDALL / PROCESS FAILURE")
                    appendLine("timestamp=" + System.currentTimeMillis())
                    appendLine("thread=" + thread.name)
                    appendLine("type=" + failure.javaClass.name)
                    appendLine("message=" + (failure.message ?: "-").take(400))
                    recent(50).forEach { appendLine(it) }
                    appendLine(failure.stackTraceToString().take(16000))
                })
            } catch (_: Throwable) {
                // Android's default handler must still be invoked.
            } finally {
                if (old != null) old.uncaughtException(thread, failure)
                else Process.killProcess(Process.myPid())
            }
        }
    }

    /**
     * Android's own exit records are the only reliable way to distinguish
     * LMK from a thrown exception after a killed process restarts.
     * On-demand only; not called by the sampler or HUD.
     */
    fun exitReasons(context: Context): List<String> = runCatching {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        manager.getHistoricalProcessExitReasons(context.packageName, 0, 5)
            .take(5).map { exit ->
                val reason = when (exit.reason) {
                    ApplicationExitInfo.REASON_LOW_MEMORY -> "LOW_MEMORY"
                    ApplicationExitInfo.REASON_CRASH -> "JAVA_CRASH"
                    ApplicationExitInfo.REASON_CRASH_NATIVE -> "NATIVE_CRASH"
                    ApplicationExitInfo.REASON_ANR -> "ANR"
                    ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "EXCESSIVE_RESOURCES"
                    ApplicationExitInfo.REASON_USER_REQUESTED -> "USER_STOP"
                    ApplicationExitInfo.REASON_SIGNALED -> "SIGNAL"
                    else -> "OTHER_" + exit.reason
                }
                "time=" + exit.timestamp + " reason=" + reason +
                    " pssKiB=" + exit.pss + " rssKiB=" + exit.rss +
                    " status=" + exit.status
            }
    }.getOrDefault(emptyList())

    fun lastCrash(context: Context): String? = runCatching {
        File(context.filesDir, "forensics/last-crash.txt")
            .takeIf { it.isFile }?.readText()?.take(20000)
    }.getOrNull()
}
