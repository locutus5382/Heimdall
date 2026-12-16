package com.locutus5382.heimdall.recording

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.SharedPreferences
import android.os.IBinder
import android.provider.Settings
import com.locutus5382.heimdall.R
import com.locutus5382.heimdall.ui.HeimdallTileService
import com.locutus5382.heimdall.ui.MainActivity
import com.locutus5382.heimdall.engine.NativeRecorderEngine
import com.locutus5382.heimdall.engine.RecorderStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/**
 * One foreground Service, one native recorder engine, one database writer.
 * No legacy service, hidden second sampler or :monitor IPC status provider.
 */
class HeimdallRecorderService : Service() {
    companion object {
        const val START = "com.locutus5382.heimdall.action.START"
        const val STOP = "com.locutus5382.heimdall.action.STOP"
        private const val BOOKMARK = "com.locutus5382.heimdall.action.BOOKMARK"
        private const val BOOKMARK_SESSION = "com.locutus5382.heimdall.extra.BOOKMARK_SESSION"
        const val HUD_STOP_SESSION = "com.locutus5382.heimdall.extra.HUD_STOP_SESSION"
        const val INSPECT = "com.locutus5382.heimdall.action.INSPECT"
        /** User explicitly enables the READY HUD in Tools; no sampler is started. */
        const val ARM_HUD = "com.locutus5382.heimdall.action.ARM_HUD"
        const val DISARM_HUD = "com.locutus5382.heimdall.action.DISARM_HUD"
        private const val NOTIFICATION_ID = 1701
        private const val CHANNEL_ID = "heimdall_recorder"
    }

    private var timedSession: Long? = null
    private var timer: kotlinx.coroutines.Job? = null

    private fun scheduleLimit(recording: RecorderStatus.Recording?) {
        val id = recording?.sessionId
        if (timedSession == id) return
        timer?.cancel()
        timedSession = id
        if (recording == null || id == null) return
        val minutes = FrameMonitor.prefs(this).getInt("minutes",0)
        val remaining = com.locutus5382.heimdall.engine.RecordingLimit.remaining(
            minutes,recording.startedElapsedMs,android.os.SystemClock.elapsedRealtime()) ?: return
        timer = scope.launch {
            kotlinx.coroutines.delay(remaining)
            if ((engine.status.value as? RecorderStatus.Recording)?.sessionId == id) {
                try {
                    startService(Intent(this@HeimdallRecorderService, HeimdallRecorderService::class.java)
                        .setAction(STOP).putExtra(HUD_STOP_SESSION,id))
                } catch (_: RuntimeException) { RecorderForensics.note("TIMER_STOP_DISPATCH_FAILED") }
            }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var foregroundLive = false
    // These guards live on the Service main thread. Register a command BEFORE
    // launch(): another command may arrive while the engine mutex is suspended.
    private val commandTracker = ServiceCommandTracker()
    private val notificationGate = RecorderNotificationGate()
    private lateinit var engine: NativeRecorderEngine
    private var composeHud: ComposeHudOverlay? = null
    private val hudPreferences by lazy { HudProfileStore(applicationContext) }
    private var hudDisarmListenerRegistered = false

    /**
     * Android may reject a background DISARM_HUD service command. LIVE and
     * the QS tile persist the authoritative local preference independently,
     * so retire a now-idle HUD-only Service even without a delivered command.
     * The recorder's command accounting and terminal-state check ensure that
     * an active recording is never stopped by this preference callback.
     */
    private val hudDisarmListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == "hud_enabled" && !hudPreferences.enabled()) {
                scope.launch {
                    if (!::engine.isInitialized || hudPreferences.enabled()) return@launch
                    try {
                        stopIfNoCommandsAndTerminal()
                    } catch (failure: RuntimeException) {
                        RecorderForensics.note("HUD_PREF_CLEANUP_FAILED_" +
                            failure.javaClass.simpleName)
                    }
                }
            }
        }

    private fun hudArmed(): Boolean =
        composeHud != null && hudPreferences.enabled() &&
            Settings.canDrawOverlays(this)

    /** Build the optional WindowManager observer only when it is requested.
     * Starting a recording while Eden is open must not pay HUD setup costs.
     * A later explicit HUD request may retry after a transient vendor failure.
     */
    private fun ensureHud(): ComposeHudOverlay? {
        composeHud?.let { return it }
        return try {
            ComposeHudOverlay(applicationContext).also { composeHud = it }
        } catch (failure: RuntimeException) {
            RecorderForensics.note("HUD_CREATE_FAILED_" +
                failure.javaClass.simpleName)
            runCatching { hudPreferences.setEnabled(false) }
            null
        }
    }

    /**
     * NotificationManager and Notification.Builder are untrusted Android
     * boundary calls. Their failure cannot terminate the recorder's status
     * collector, suppress later Quick Settings updates, or erase SQLite state.
     */
    private fun notifySafely(label: String, build: () -> Notification): Boolean =
        deliverNotificationSafely(
            deliver = {
                (getSystemService(NOTIFICATION_SERVICE) as NotificationManager)
                    .notify(NOTIFICATION_ID, build())
            },
            report = {
                RecorderForensics.note(label + "_FAILED_" + it.javaClass.simpleName)
            }
        )

    private fun hudReadyNotification() {
        if (!foregroundLive) return
        notifySafely("HUD_READY_NOTIFY") {
            notification("HUD ready · tap HUD to start recording",
                actionName = "HIDE HUD")
        }
    }

    override fun onCreate() {
        super.onCreate()
        RecorderForensics.note("RECORDER_SERVICE_CREATED")
        // A vendor NotificationManager failure must not throw from Service.onCreate
        // and kill the application process. START still fails closed later if
        // Android cannot promote this Service to foreground.
        try {
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager)
                .createNotificationChannel(NotificationChannel(
                    CHANNEL_ID, getString(R.string.recorder_channel),
                    NotificationManager.IMPORTANCE_LOW).apply {
                        description = getString(R.string.recorder_channel_description)
                        setShowBadge(false)
                    })
        } catch (failure: RuntimeException) {
            RecorderForensics.note("NOTIFICATION_CHANNEL_FAILED_" +
                failure.javaClass.simpleName)
        }
        engine = NativeRecorderEngine(
            AndroidTelemetrySource(applicationContext),
            LocalRecordingStore(applicationContext), engineScope,
            overhead = RecorderOverheadHub.monitor,
            processCpuNowMs = { android.os.Process.getElapsedCpuTime() },
        )
        // No WindowManager work on cold recorder START unless HUD was
        // already enabled; explicit ARM_HUD can request it independently.
        if (hudPreferences.enabled()) ensureHud()
        // Listen to local-only DISARM even when Android rejects a Service
        // dispatch; no additional polling, receiver or sampler is created.
        hudPreferences.prefs.registerOnSharedPreferenceChangeListener(hudDisarmListener)
        hudDisarmListenerRegistered = true
        scope.launch { GameplayMemory.monitor(applicationContext, engine.status) }
        scope.launch {
            AppVisibilityHub.visible.collect { visible ->
                runCatching { composeHud?.render(engine.status.value, visible) }
                    .onFailure {
                        RecorderForensics.note("HUD_VISIBILITY_RENDER_FAILED_" +
                            it.javaClass.simpleName)
                    }
            }
        }
        scope.launch {
            var previousPhase: String? = null
            engine.status.collect { state ->
                RecorderStatusHub.publish(state)
                scheduleLimit(state as? RecorderStatus.Recording)
                FrameMonitor.recording(applicationContext, (state as? RecorderStatus.Recording)?.sessionId)
                // HUD 2.0 receives only the recorder's committed state.
                // Any overlay failure is isolated from SQLite and engine state.
                runCatching {
                    composeHud?.render(state, AppVisibilityHub.visible.value)
                }.onFailure {
                    RecorderForensics.note("HUD_STATUS_RENDER_FAILED_" +
                        it.javaClass.simpleName)
                }
                when (state) {
                    is RecorderStatus.Recording, is RecorderStatus.Stopping,
                    is RecorderStatus.Saving, RecorderStatus.Preparing ->
                        postProgressNotification(state)
                    is RecorderStatus.NeedsAttention -> {
                        detachForegroundForAttention(state)
                        // Never stopSelf() unconditionally: a START or STOP may
                        // already be queued with a later Android startId.
                        stopIfNoCommandsAndTerminal()
                    }
                    else -> Unit // Terminal command owns final cleanup.
                }
                val phase = state.javaClass.simpleName
                if (phase != previousPhase) {
                    previousPhase = phase
                    RecorderForensics.note("RECORDER_PHASE_" + phase +
                        " id=" + when (state) {
                            is RecorderStatus.Recording -> state.sessionId
                            is RecorderStatus.Stopping -> state.sessionId
                            is RecorderStatus.Saving -> state.sessionId
                            is RecorderStatus.Finished -> state.sessionId
                            is RecorderStatus.NeedsAttention -> state.sessionId
                            else -> "-"
                        })
                    runCatching {
                        HeimdallTileService.notifyStatusChanged(applicationContext)
                    }
                }
            }
        }
        // The visible Activity and cold Quick Settings tile send a tracked
        // INSPECT command. A second, untracked onCreate inspection could race
        // START and conceal an interrupted session.
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        val expectedSession = intent?.takeIf { action == STOP && it.hasExtra(HUD_STOP_SESSION) }
            ?.getLongExtra(HUD_STOP_SESSION, -1L)
        if (action == START || action == STOP) RecorderForensics.note(
            "RECORDER_COMMAND_" + if (action == START) "START" else "STOP")
        if (action == ARM_HUD || action == DISARM_HUD)
            RecorderForensics.note("HUD_COMMAND_" + action.substringAfterLast("."))
        // Register synchronously on Main, including INSPECT. An earlier command
        // completing must never stop the Service while a newer one is waiting.
        commandTracker.begin(startId)
        if (action == DISARM_HUD) {
            // No recorder command. If recording is active, only the HUD hides.
            hudPreferences.setEnabled(false)
            if (composeHud != null) {
                // A window already removed by Android or Eden must not make
                // DISARM_HUD crash the only Service that owns the recorder.
                try {
                    composeHud?.render(engine.status.value, AppVisibilityHub.visible.value)
                } catch (failure: RuntimeException) {
                    RecorderForensics.note("HUD_DISARM_RENDER_FAILED_" +
                        failure.javaClass.simpleName)
                }
            }
            scope.launch {
                commandTracker.finish()
                stopIfNoCommandsAndTerminal()
            }
            return START_NOT_STICKY
        }
        if (action == BOOKMARK) {
            scope.launch {
                try {
                    val id = intent?.getLongExtra(BOOKMARK_SESSION, -1L) ?: -1L
                    if ((engine.status.value as? RecorderStatus.Recording)?.sessionId == id)
                        RunControls.bookmark(applicationContext, id)
                } finally {
                    commandTracker.finish()
                    stopIfNoCommandsAndTerminal()
                }
            }
            return START_NOT_STICKY
        }
        if (action == INSPECT) {
            // Visible Activity may inspect an interrupted session without FGS.
            scope.launch {
                try {
                    try {
                        engine.inspectExisting()
                    } catch (cancel: kotlinx.coroutines.CancellationException) {
                        throw cancel
                    } catch (failure: Exception) {
                        // Cold Quick Settings / Activity inspection is best-effort.
                        // Leave the original SQLite session untouched and expose
                        // failure diagnostics; never crash the process on inspection.
                        RecorderForensics.note("RECORDER_INSPECT_FAILED_" +
                            failure.javaClass.simpleName)
                    }
                } finally {
                    commandTracker.finish()
                    stopIfNoCommandsAndTerminal()
                }
            }
            return START_NOT_STICKY
        }
        if (action != START && action != STOP && action != ARM_HUD) {
            // Unknown/OS intent must not stop an ongoing recorder.
            scope.launch {
                commandTracker.finish()
                stopIfNoCommandsAndTerminal()
            }
            return START_NOT_STICKY
        }

        try {
            // Foreground BEFORE any potentially slow SQLite or sensor work.
            startForeground(NOTIFICATION_ID, notification(
                when (action) {
                    ARM_HUD -> "HUD ready · no recording"
                    STOP -> "Stopping and saving recording"
                    else -> "Preparing recorder"
                },
                actionName = if (action == ARM_HUD) "HIDE HUD" else "STOP"
            ))
            foregroundLive = true
            notificationGate.reset()
        } catch (failure: Exception) {
            RecorderForensics.note("FOREGROUND_REJECTED_" + failure.javaClass.simpleName)
            when (foregroundFailureReaction(action)) {
                ForegroundFailureReaction.CONTINUE_STOP -> {
                    // Once STOP has reached our Service, never lose the
                    // durable terminal intent because Android rejected a
                    // notification/foreground refresh. The recorder owns the
                    // subsequent STOP/finalization state and may flag review.
                    RecorderForensics.note("STOP_CONTINUES_AFTER_FOREGROUND_REJECTION")
                }
                ForegroundFailureReaction.DISABLE_HUD,
                ForegroundFailureReaction.REJECT_START -> {
                    scope.launch {
                        try {
                            if (action == ARM_HUD) {
                                hudPreferences.setEnabled(false)
                                runCatching {
                                    composeHud?.render(
                                        engine.status.value, AppVisibilityHub.visible.value)
                                }
                            } else {
                                engine.reportStartFailure("FOREGROUND_NOT_ALLOWED")
                            }
                        } finally {
                            commandTracker.finish()
                            stopIfNoCommandsAndTerminal()
                        }
                    }
                    return START_NOT_STICKY
                }
            }
        }
        scope.launch {
            try {
                // Commands serialize inside the engine; the tracker separately
                // protects Service lifetime against overlapping Android intents.
                try {
                    when (action) {
                        START -> engine.start(RecordingCadenceStore(applicationContext).intervalMs())
                        STOP -> engine.stop(expectedSession)
                        ARM_HUD -> {
                            // Even while idle, recover an abandoned session
                            // before allowing START from the overlay.
                            engine.inspectExisting()
                            val hud = ensureHud()
                            if (hud == null) {
                                hudPreferences.setEnabled(false)
                                RecorderForensics.note("HUD_ARM_UNAVAILABLE")
                            } else {
                                hud.render(engine.status.value,
                                    AppVisibilityHub.visible.value)
                            }
                        }
                        else -> Unit
                    }
                } catch (failure: Exception) {
                    RecorderForensics.note("COMMAND_FAILED_" + failure.javaClass.simpleName)
                    if (action == ARM_HUD) {
                        hudPreferences.setEnabled(false)
                        runCatching {
                            composeHud?.render(engine.status.value, AppVisibilityHub.visible.value)
                        }
                    } else if (action == START) {
                        engine.reportStartFailure("COMMAND_FAILED")
                    } else {
                        // STOP failure belongs to the existing session and
                        // must never become a fabricated START failure. The
                        // engine's durable STOP/review state remains intact.
                        RecorderForensics.note("STOP_COMMAND_REQUIRES_RETRY")
                    }
                }
                when (val state = engine.status.value) {
                    is RecorderStatus.Recording, is RecorderStatus.Stopping,
                    is RecorderStatus.Saving, RecorderStatus.Preparing ->
                        postProgressNotification(state)
                    else -> if (hudArmed()) hudReadyNotification()
                }
            } finally {
                commandTracker.finish()
                stopIfNoCommandsAndTerminal()
            }
        }
        return START_NOT_STICKY
    }

    /**
     * One notification for a meaningful phase or action change, never one
     * per 2-second telemetry tick. Kept on the Service's main thread.
     */
    private fun postProgressNotification(state: RecorderStatus) {
        if (!foregroundLive) return
        val action = if (state is RecorderStatus.Recording) "STOP" else "STOP / Retry"
        val message = statusMessage(state)
        if (notificationGate.shouldPost(message, action)) {
            if (!notifySafely("RECORDER_STATUS_NOTIFY") {
                    notification(message, action, bookmarkSession = (state as? RecorderStatus.Recording)?.sessionId)
                }) {
                // A failed attempt must not be remembered as delivered.
                // The next actual recorder-status emission can retry.
                notificationGate.reset()
            }
        }
    }

    private fun detachForegroundForAttention(state: RecorderStatus.NeedsAttention) {
        if (!foregroundLive) return
        // DETACH leaves an actionable, non-ongoing attention notification.
        // REMOVE + notify immediately afterward can race and hide the alert.
        foregroundLive = false
        stopForeground(STOP_FOREGROUND_DETACH)
        notificationGate.reset()
        notifySafely("RECORDER_ATTENTION_NOTIFY") {
            notification(
                "Recording interrupted: ${state.code}",
                actionName = if (state.sessionId == null) null else "RETRY STOP",
                ongoing = false
            )
        }
    }

    private fun stopIfNoCommandsAndTerminal() {
        val startId = commandTracker.idleStartId() ?: return
        val state = engine.status.value
        if (state is RecorderStatus.Recording ||
            state is RecorderStatus.Preparing ||
            state is RecorderStatus.Stopping ||
            state is RecorderStatus.Saving) return
        // An explicitly enabled READY HUD holds this Service foreground,
        // but never starts a second sampler or creates an empty session.
        // An interrupted session still needs its actionable recovery
        // notification. Never replace that warning with a READY HUD message.
        if (hudArmed() && state !is RecorderStatus.NeedsAttention) {
            if (!foregroundLive) {
                try {
                    startForeground(NOTIFICATION_ID, notification(
                        if (state is RecorderStatus.NeedsAttention)
                            "Recording needs review"
                        else "HUD ready · no recording",
                        actionName = "HIDE HUD"
                    ))
                    foregroundLive = true
                } catch (failure: Exception) {
                    RecorderForensics.note("HUD_FOREGROUND_REJECTED_" +
                        failure.javaClass.simpleName)
                }
            } else if (state !is RecorderStatus.NeedsAttention)
                hudReadyNotification()
            if (foregroundLive) return
        }
        // stopSelfResult rejects a stale startId if Android has delivered a
        // newer command. A process remains alive for an ongoing sampler.
        if (stopSelfResult(startId) && foregroundLive) {
            if (state is RecorderStatus.NeedsAttention) {
                detachForegroundForAttention(state)
            } else {
                foregroundLive = false
                notificationGate.reset()
                stopForeground(STOP_FOREGROUND_REMOVE)
            }
        }
    }

    private fun statusMessage(status: RecorderStatus): String = when (status) {
        is RecorderStatus.Recording -> "Recording session #${status.sessionId}"
        is RecorderStatus.NeedsAttention -> "Attention: ${status.code}"
        is RecorderStatus.Stopping -> "Stopping session #${status.sessionId}"
        is RecorderStatus.Saving -> "Saving session #${status.sessionId}"
        else -> "Preparing recorder"
    }

    private fun notification(
        message: String,
        actionName: String? = "STOP",
        ongoing: Boolean = true,
        bookmarkSession: Long? = null,
    ): Notification {
        val stop = Intent(this, HeimdallRecorderService::class.java).setAction(
            if (actionName == "HIDE HUD") DISARM_HUD else STOP
        )
        val stopIntent = PendingIntent.getService(this,
            if (actionName == "HIDE HUD") 3 else 2, stop,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val dashboard = PendingIntent.getActivity(
            this, 1,
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setContentTitle("HEIMDALL · Device telemetry")
            .setContentText(message)
            .setContentIntent(dashboard)
            .setSmallIcon(R.drawable.ic_heimdall_notification)
            .setOngoing(ongoing)
            .setOnlyAlertOnce(true)
            .apply {
                if (actionName != null) addAction(Notification.Action.Builder(
                    android.R.drawable.ic_media_pause, actionName, stopIntent).build())
                if (bookmarkSession != null) {
                    val bookmark = Intent(this@HeimdallRecorderService, HeimdallRecorderService::class.java)
                        .setAction(BOOKMARK)
                        .setData(android.net.Uri.parse("heimdall:bookmark/$bookmarkSession"))
                        .putExtra(BOOKMARK_SESSION, bookmarkSession)
                    val markIntent = PendingIntent.getService(this@HeimdallRecorderService, 4, bookmark,
                        PendingIntent.FLAG_IMMUTABLE)
                    addAction(Notification.Action.Builder(android.R.drawable.ic_menu_add, "Bookmark", markIntent).build())
                }
            }
            .build()
    }

    override fun onDestroy() {
        FrameMonitor.recording(applicationContext, null)
        RecorderForensics.note("RECORDER_SERVICE_DESTROY")
        // Android calls onDestroy on its main thread. NEVER runBlocking here:
        // the sampler has a Main dispatcher and cancelAndJoin could wait for
        // that same blocked thread (creating a 3s timeout / stuck teardown).
        //
        // Cancelling the owning scope immediately prevents further sampling,
        // while the SQLite unfinished row remains the durable recovery owner.
        // onCreate() can fail before the engine or HUD is constructed.
        // Preserve the original startup error rather than masking it here.
        val state = if (::engine.isInitialized) engine.status.value
            else RecorderStatus.Idle
        if (hudDisarmListenerRegistered) {
            hudPreferences.prefs.unregisterOnSharedPreferenceChangeListener(hudDisarmListener)
            hudDisarmListenerRegistered = false
        }
        composeHud?.let { hud -> runCatching { hud.close() } }
        scope.cancel()
        engineScope.cancel()
        val interrupted = when (state) {
            is RecorderStatus.Recording -> state.sessionId
            is RecorderStatus.Stopping -> state.sessionId
            is RecorderStatus.Saving -> state.sessionId
            else -> null
        }
        if (interrupted != null) {
            // onDestroy cancels the engine scope immediately and deliberately
            // cannot join it on Main. Freeze diagnostic timings locally; the
            // SQLite row still belongs to the existing interrupted recovery.
            runCatching { RecorderOverheadHub.monitor.end(interrupted) }
            RecorderStatusHub.publish(
                RecorderStatus.NeedsAttention(interrupted, "SERVICE_INTERRUPTED")
            )
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
