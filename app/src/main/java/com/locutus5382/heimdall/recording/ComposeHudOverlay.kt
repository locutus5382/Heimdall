package com.locutus5382.heimdall.recording

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Build
import android.hardware.input.InputManager
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.locutus5382.heimdall.engine.HudLayout
import com.locutus5382.heimdall.engine.HudAnchor
import com.locutus5382.heimdall.engine.hudWindowAlpha
import com.locutus5382.heimdall.engine.HudPixelPoint
import com.locutus5382.heimdall.engine.HudWindowPlacement
import com.locutus5382.heimdall.engine.HudVisibilityGate
import com.locutus5382.heimdall.engine.HudWindowTruth
import com.locutus5382.heimdall.ui.hud2.Hud2Phase
import com.locutus5382.heimdall.engine.HudProfile
import com.locutus5382.heimdall.engine.HudSafetyAlertEngine
import com.locutus5382.heimdall.engine.HudStartRetryGate
import com.locutus5382.heimdall.engine.HudTelemetryHistory
import com.locutus5382.heimdall.engine.RecordingCadence
import com.locutus5382.heimdall.engine.RecorderStatus
import com.locutus5382.heimdall.ui.hud2.HeimdallHud2
import com.locutus5382.heimdall.ui.hud2.Hud2Snapshot
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Single owner for one gameplay HUD and its independent unlock icon.
 * No sensors, no new recorder, no per-frame timer. Pref changes and actual
 * persisted-recorder states feed immutable HUD snapshots.
 *
 * PULSE informs Compose/lifecycle/visibility, but this owner fixes the unsafe
 * clear-on-failed-detach pattern: an attached owner is NEVER forgotten.
 */
internal class ComposeHudOverlay(context: Context) :
    SharedPreferences.OnSharedPreferenceChangeListener {
    private val app = context.applicationContext
    private val wm = app.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val main = Handler(Looper.getMainLooper())
    private val store = HudProfileStore(app)
    private val stats = MutableStateFlow(
        Hud2Snapshot(0L, 0L, 0L, null)
    )
    private val profile = MutableStateFlow(store.read())
    private val positionLocked = MutableStateFlow(store.positionLocked())
    private val minimized = MutableStateFlow(store.minimized())
    private var anchor = store.anchor()
    private val safety = HudSafetyAlertEngine()
    private val history = HudTelemetryHistory(60)
    private var host: GameplayHudHost? = null
    private var params: WindowManager.LayoutParams? = null
    private var unlock: TextView? = null
    private var unlockParams: WindowManager.LayoutParams? = null
    private var activeSession = -1L
    private var lastStatus: RecorderStatus = RecorderStatus.Idle
    private var appForeground = true
    private var disposed = false
    private var detachmentPending = false
    private var lastAttachFailureAt = 0L
    private val stopTapGate = HudStartRetryGate()
    private var appliedPosition: HudPixelPoint? = null
    private var unlockAppliedPosition: HudPixelPoint? = null
    private var updatingWindow = false
    private var dragRemainderX = 0f
    private var dragRemainderY = 0f
    // Prevent duplicate START dispatch while the Service is acknowledging a
    // READY HUD tap. A bounded retry window avoids permanent lockout if a
    // vendor accepts startForegroundService() but never delivers its intent.
    private val startTapGate = HudStartRetryGate()
    private var lastAlertSampleElapsedMs = Long.MIN_VALUE
    // Android 12+ blocks touches through opaque untrusted application overlays,
    // even when FLAG_NOT_TOUCHABLE is set. Use the actual platform limit.
    private val maximumTouchObscuringOpacity: Float by lazy(LazyThreadSafetyMode.NONE) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { app.getSystemService(InputManager::class.java)
                ?.maximumObscuringOpacityForTouch ?: .8f }.getOrDefault(.8f)
        } else 1f
    }
    private fun windowAlpha(locked: Boolean): Float =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
            hudWindowAlpha(locked, maximumTouchObscuringOpacity) else 1f

    // SharedPreferences applies a multi-key transaction before notifying.
    // Coalesce its callbacks, rather than reparse the profile for each key,
    // each recorded sample, and each movement event.
    private val refreshPreferences = Runnable {
        if (!disposed) {
            profile.value = store.read()
            positionLocked.value = store.positionLocked()
            val wasMinimized = minimized.value
            minimized.value = store.minimized()
            val previousAnchor = anchor
            anchor = store.anchor()
            if (!minimized.value && anchor == HudAnchor.FREE && (wasMinimized || previousAnchor != anchor)) {
                params?.let { it.x = dp(store.x()); it.y = dp(store.y()) }
            }
            render(lastStatus, appForeground)
            if (!minimized.value) clampAndUpdate()
        }
    }
    private val density = app.resources.displayMetrics.density
    private fun dp(value: Int): Int = (value * density + .5f).toInt()
    private fun toDp(value: Int): Int = (value / density + .5f).toInt()

    init { store.prefs.registerOnSharedPreferenceChangeListener(this) }

    fun render(status: RecorderStatus, visibleActivity: Boolean) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post { render(status, visibleActivity) }
            return
        }
        if (disposed) return
        lastStatus = status
        appForeground = visibleActivity
        // Explicitly disabled HUD: retain only the latest committed status
        // so re-enabling is immediate. Do not copy graph history, parse
        // profiles or evaluate safety alerts for an invisible observer.
        // Never forget a failed WindowManager detach; retry on later renders.
        val requested = store.enabled()
        val permission = Settings.canDrawOverlays(app)
        if (!requested || !permission || appForeground) {
            if (activeSession != -1L || stats.value.sessionId != 0L) {
                activeSession = -1L
                history.clear()
                safety.reset()
                lastAlertSampleElapsedMs = Long.MIN_VALUE
                stopTapGate.reset()
                stats.value = Hud2Snapshot(0L, 0L, 0L, null)
            }
            if (host != null || unlock != null || detachmentPending) detach()
            publishWindowState(requested, permission)
            return
        }
        val currentProfile = profile.value
        val recording = status as? RecorderStatus.Recording
        val now = SystemClock.elapsedRealtime()
        if (recording == null) {
            activeSession = -1L
            history.clear()
            safety.reset()
            lastAlertSampleElapsedMs = Long.MIN_VALUE
            stopTapGate.reset()
            // Do not reset the START gate on an unchanged READY snapshot.
            // Preference changes, onResume and app visibility can all render
            // READY again before the Service acknowledges START.
        } else {
            if (activeSession != recording.sessionId) {
                activeSession = recording.sessionId
                history.clear()
                safety.reset()
                lastAlertSampleElapsedMs = Long.MIN_VALUE
                startTapGate.reset()
                stopTapGate.reset()
            }
            if (currentProfile.showGraph && !minimized.value) history.add(recording.sessionId, recording.last)
            else history.clear()
            val timestamp = recording.last?.observedElapsedMs
            if (timestamp != null && timestamp > lastAlertSampleElapsedMs) {
                lastAlertSampleElapsedMs = timestamp
                safety.observe(recording.sessionId, recording.last, recording.intervalMs)
            }
        }
        // The dock owns its clock. A new sensor sample does not change the
        // timer, so publish once per session and rebuild on restore.
        if (minimized.value && recording != null) {
            val old = stats.value
            if (old.phase != Hud2Phase.RECORDING || old.sessionId != recording.sessionId ||
                old.startedElapsedMs != recording.startedElapsedMs || old.sample != null ||
                old.history.isNotEmpty() || old.alert != null || old.persistedSamples != 0L) {
                stats.value = Hud2Snapshot(sessionId = recording.sessionId, elapsedMs = 0L,
                    persistedSamples = 0L, sample = null, phase = Hud2Phase.RECORDING,
                    startedElapsedMs = recording.startedElapsedMs)
            }
        } else {
            val fresh = recording?.last?.takeIf { sample ->
                sample.observedElapsedMs?.let { it <= now && now - it <= RecordingCadence.readingFreshnessMs(recording.intervalMs) }
                    ?: false
            }
            stats.value = Hud2Snapshot(
                sessionId = recording?.sessionId ?: 0L,
                startedElapsedMs = recording?.startedElapsedMs,
                elapsedMs = recording?.let {
                    (now - (it.startedElapsedMs ?: now)).coerceAtLeast(0L)
                }?.let { it / 1000L * 1000L } ?: 0L,
                persistedSamples = recording?.persistedSamples ?: 0L,
                sample = fresh,
                history = if (recording != null && currentProfile.showGraph && !minimized.value)
                    history.snapshot() else emptyList(),
                intervalMs = recording?.intervalMs ?: 3_000L,
                alert = if (recording != null) safety.visibleStateAt(now).primary else null,
                phase = when (status) {
                    RecorderStatus.Idle -> Hud2Phase.READY
                    RecorderStatus.Preparing -> Hud2Phase.PREPARING
                    is RecorderStatus.Recording -> Hud2Phase.RECORDING
                    is RecorderStatus.Stopping, is RecorderStatus.Saving -> Hud2Phase.SAVING
                    is RecorderStatus.Finished -> Hud2Phase.FINISHED
                    is RecorderStatus.NeedsAttention -> Hud2Phase.NEEDS_ATTENTION
                }
            )
        }
        if (detachmentPending) {
            detach()
            if (detachmentPending) {
                publishWindowState(requested, permission)
                return
            }
        }
        val decision = HudVisibilityGate.resolve(
            requested = requested,
            overlayPermission = permission,
            appForeground = appForeground,
            detachPending = detachmentPending
        )
        if (!decision.show) {
            detach()
            publishWindowState(requested, permission)
            return
        }
        if (host == null && now - lastAttachFailureAt >= 3_000L) attach()
        syncProfile()
        publishWindowState(requested, permission)
    }

    /**
     * Publish measured WindowManager state, not the user preference alone.
     * A requested HUD can be intentionally hidden in Heimdall, waiting for
     * an attach retry, or held during a failed-detach rollback.
     */
    private fun publishWindowState(requested: Boolean = store.enabled(),
        permission: Boolean = Settings.canDrawOverlays(app)) {
        val window = host?.view
        val truth = HudWindowTruth.resolve(
            requested = requested,
            overlayPermission = permission,
            appForeground = appForeground,
            detachPending = detachmentPending,
            windowAttached = window?.isAttachedToWindow == true,
            windowVisible = window?.isShown == true,
        )
        HudWindowStatusHub.publish(truth)
        GameplayMemory.mode.value = when {
            !truth.visible -> "HUD hidden"
            host is NativeHudHost -> when {
                minimized.value -> "Dock · Native"
                profile.value.locked -> "Locked · Native"
                else -> "Unlocked · Native"
            }
            minimized.value -> "Dock"
            !profile.value.locked -> "Unlocked"
            profile.value.canvasReadouts -> "Locked · Hybrid"
            else -> "Locked · Compose"
        }
    }

    override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences?, key: String?) {
        if (key?.startsWith("hud_") != true || disposed) return
        main.removeCallbacks(refreshPreferences)
        main.post(refreshPreferences)
    }

    // Window ownership and recorder state are independent. Once removal is
    // confirmed, a UI cleanup exception must not interrupt recorder callbacks.
    private fun disposeDetachedHost(detached: GameplayHudHost) {
        try {
            detached.dispose()
        } catch (problem: RuntimeException) {
            RecorderForensics.note("HUD_DISPOSE_FAILED_" + problem.javaClass.simpleName)
            Log.w("HeimdallHUD2", "Detached HUD cleanup failed", problem)
        }
    }

    private fun noteAttachFailure(stage: String, problem: RuntimeException) {
        lastAttachFailureAt = SystemClock.elapsedRealtime()
        RecorderForensics.note("HUD_" + stage + "_FAILED_" + problem.javaClass.simpleName)
        Log.w("HeimdallHUD2", "HUD attachment failed during " + stage, problem)
    }

    private fun attach() {
        if (host != null || unlock != null || detachmentPending || disposed) return
        val newHost: GameplayHudHost = try {
            if (store.renderer().native) NativeHudHost(app, store, ::move, ::settle,
                ::start, ::stop, ::minimize, ::restore)
            else ComposeHudHost(app)
        } catch (problem: RuntimeException) {
            noteAttachFailure("PREPARE", problem)
            return
        }
        try {
            if (newHost is ComposeHudHost) newHost.setContent {
                val snapshot by stats.collectAsState()
                val displayedSession = snapshot.sessionId
                val layout by profile.collectAsState()
                val pinned by positionLocked.collectAsState()
                val isMinimized by minimized.collectAsState()
                HeimdallHud2(
                    state = snapshot, profile = layout,
                    onDrag = { dx, dy -> move(dx, dy) },
                    onSettle = ::settle,
                    onCycle = ::cycle,
                    onProfileChange = store::save,
                    onHide = { store.setEnabled(false) },
                    onLock = { store.saveLock(true) },
                    onPositionLock = { store.savePositionLock(!store.positionLocked()) },
                    onStart = ::start,
                    onStop = { stop(displayedSession) },
                    onMinimize = ::minimize,
                    onRestore = ::restore,
                    minimized = isMinimized,
                    positionLocked = pinned,
                    windowOpacity = windowAlpha(layout.locked)
                )
            }
        } catch (problem: RuntimeException) {
            noteAttachFailure("CONTENT", problem)
            disposeDetachedHost(newHost)
            return
        }
        val layout = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            flags(profile.value.locked),
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(store.x())
            y = dp(store.y())
            alpha = windowAlpha(profile.value.locked)
            title = "Heimdall HUD"
        }
        val result = runCatching { wm.addView(newHost.view, layout) }
        if (result.isFailure) {
            lastAttachFailureAt = SystemClock.elapsedRealtime()
            RecorderForensics.note("HUD_ATTACH_FAILED_" +
                result.exceptionOrNull()?.javaClass?.simpleName)
            val detached = releaseOverlayOrRetain(
                remove = { wm.removeViewImmediate(newHost.view) },
                attached = { newHost.view.isAttachedToWindow },
                conceal = { newHost.view.visibility = View.GONE },
                report = { Log.w("HeimdallHUD2", "Attach rollback failed", it) }
            )
            if (detached) disposeDetachedHost(newHost)
            else {
                host = newHost
                params = layout
                detachmentPending = true
            }
            return
        }
        host = newHost
        params = layout
        appliedPosition = HudPixelPoint(layout.x, layout.y)
        dragRemainderX = 0f
        dragRemainderY = 0f
        try {
            newHost.attached()
        } catch (problem: RuntimeException) {
            noteAttachFailure("ACTIVATE", problem)
            // WindowManager accepted the view. Follow normal detach ownership
            // rules; if removal fails, retain it for the next recovery attempt.
            detach()
            return
        }
        RecorderForensics.note(if (newHost is NativeHudHost) "HUD_ATTACHED_NATIVE" else "HUD_ATTACHED_COMPOSE")
        newHost.view.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(view: View) {
                if (host === newHost) publishWindowState()
            }
            override fun onViewDetachedFromWindow(view: View) {
                if (host === newHost) publishWindowState()
            }
        })
        newHost.view.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            if (host === newHost && !detachmentPending) {
                clampAndUpdate()
                if (store.minimized()) snapDockToSide()
            }
        }
        newHost.view.post {
            if (host === newHost && !detachmentPending) {
                clampAndUpdate()
                if (store.minimized()) snapDockToSide()
                syncProfile()
                publishWindowState()
            }
        }
    }

    private fun flags(locked: Boolean): Int =
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            if (locked) WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            else WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL

    private fun syncProfile() {
        val h = host ?: return
        val lp = params ?: return
        val config = profile.value
        if (detachmentPending) return
        val desired = flags(config.locked)
        val desiredAlpha = windowAlpha(config.locked)
        if (lp.flags != desired || lp.alpha != desiredAlpha) {
            lp.flags = desired
            lp.alpha = desiredAlpha
            if (!safeUpdate(h.view, lp)) return
        }
        if (h is NativeHudHost) h.update(stats.value, config, minimized.value,
            positionLocked.value, desiredAlpha)
        // Layout and drag callbacks already reposition the chip. Avoid querying
        // WindowMetrics for every recorder sample when the layout is unchanged.
        if (config.locked) attachUnlock() else removeUnlock()
    }

    private fun attachUnlock() {
        if (unlock != null || host == null || detachmentPending) return
        val chip = TextView(app).apply {
            contentDescription = "Unlock Heimdall HUD"
            val icon = requireNotNull(app.getDrawable(com.locutus5382.heimdall.R.drawable.ic_hud_unlock))
            val disc = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(android.graphics.Color.argb(222, 15, 20, 30))
            }
            background = android.graphics.drawable.LayerDrawable(arrayOf<android.graphics.drawable.Drawable>(disc, icon)).apply {
                setLayerInset(0, dp(4), dp(4), dp(4), dp(4))
                setLayerInset(1, dp(8), dp(8), dp(8), dp(8))
            }
            setOnClickListener { store.saveLock(false) }
        }
        val lp = WindowManager.LayoutParams(
            dp(32), dp(32),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            title = "Heimdall HUD unlock"
        }
        val added = runCatching { wm.addView(chip, lp) }
        if (added.isFailure) {
            val detached = releaseOverlayOrRetain(
                remove = { wm.removeViewImmediate(chip) },
                attached = { chip.isAttachedToWindow },
                conceal = { chip.visibility = View.GONE },
                report = { Log.w("HeimdallHUD2", "Unlock rollback failed", it) }
            )
            if (!detached) {
                unlock = chip
                unlockParams = lp
                detachmentPending = true
            }
            RecorderForensics.note("HUD_UNLOCK_ATTACH_FAILED")
        } else {
            unlock = chip
            unlockParams = lp
            unlockAppliedPosition = HudPixelPoint(lp.x, lp.y)
            positionUnlock()
        }
    }

    private fun removeUnlock(): Boolean {
        val u = unlock ?: return true
        val detached = releaseOverlayOrRetain(
            remove = { wm.removeViewImmediate(u) },
            attached = { u.isAttachedToWindow },
            conceal = { u.visibility = View.GONE },
            report = { Log.w("HeimdallHUD2", "Unlock removal failure", it) }
        )
        if (detached) {
            unlock = null
            unlockParams = null
            unlockAppliedPosition = null
        } else detachmentPending = true
        return detached
    }

    private fun detach() {
        if (!removeUnlock()) {
            publishWindowState()
            return
        }
        val h = host ?: run {
            detachmentPending = false
            publishWindowState()
            return
        }
        val removed = releaseOverlayOrRetain(
            remove = { wm.removeViewImmediate(h.view) },
            attached = { h.view.isAttachedToWindow },
            conceal = { h.view.visibility = View.GONE },
            report = { Log.w("HeimdallHUD2", "HUD removal failed", it) }
        )
        if (!removed) {
            detachmentPending = true
            publishWindowState()
            return
        }
        disposeDetachedHost(h)
        host = null
        params = null
        appliedPosition = null
        dragRemainderX = 0f
        dragRemainderY = 0f
        detachmentPending = false
        RecorderForensics.note("HUD_DETACHED_COMPOSE")
        publishWindowState()
    }


    private fun move(dx: Float, dy: Float) {
        val p = params ?: return
        if (host == null || profile.value.locked ||
            positionLocked.value || detachmentPending) return
        // Accumulate sub-pixel deltas rather than losing every small drag.
        if (!dx.isFinite() || !dy.isFinite()) return
        dragRemainderX += dx
        dragRemainderY += dy
        val changeX = dragRemainderX.toInt()
        val changeY = dragRemainderY.toInt()
        dragRemainderX -= changeX
        dragRemainderY -= changeY
        if (changeX == 0 && changeY == 0) return
        if (!minimized.value && anchor != HudAnchor.FREE) {
            anchor = HudAnchor.FREE
            store.saveAnchor(anchor)
        }
        p.x = (p.x.toLong() + changeX).coerceIn(
            Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong()).toInt()
        p.y = (p.y.toLong() + changeY).coerceIn(
            Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong()).toInt()
        clampAndUpdate()
    }

    private fun bounds(): Pair<Int, Int> {
        val screen = wm.maximumWindowMetrics.bounds
        return screen.width() to screen.height()
    }

    private fun clampAndUpdate() {
        val p = params ?: return
        val h = host ?: return
        if (detachmentPending || updatingWindow) return
        val (w, height) = bounds()
        val vw = h.view.width.takeIf { it > 0 } ?: dp(300)
        val vh = h.view.height.takeIf { it > 0 } ?: dp(130)
        val anchored = if (!minimized.value) HudWindowPlacement.anchored(anchor, w, height, vw, vh, dp(8)) else null
        val corrected = anchored ?: HudWindowPlacement.clamp(p.x, p.y, w, height, vw, vh)
        p.x = corrected.x
        p.y = corrected.y
        // Layout callbacks may occur repeatedly after Compose measurements.
        // Never call WindowManager again when coordinates are already applied.
        if (appliedPosition != corrected && !safeUpdate(h.view, p)) return
        positionUnlock()
    }

    private fun safeUpdate(view: View, p: WindowManager.LayoutParams): Boolean {
        if (detachmentPending || updatingWindow) return false
        updatingWindow = true
        return try {
            runCatching { wm.updateViewLayout(view, p) }.fold(
                onSuccess = {
                    if (host?.view === view)
                        appliedPosition = HudPixelPoint(p.x, p.y)
                    true
                },
                onFailure = {
                    RecorderForensics.note("HUD_UPDATE_FAILED_" + it.javaClass.simpleName)
                    detach()
                    false
                }
            )
        } finally {
            updatingWindow = false
        }
    }

    private fun positionUnlock() {
        val chip = unlock ?: return
        val p = unlockParams ?: return
        val v = host?.view ?: return
        val mainP = params ?: return
        if (detachmentPending) return
        val (w, h) = bounds()
        val desired = HudWindowPlacement.unlock(
            mainP.x, mainP.y, v.width, v.height, w, h, dp(32), dp(1)
        )
        p.x = desired.x
        p.y = desired.y
        if (desired == unlockAppliedPosition) return
        runCatching { wm.updateViewLayout(chip, p) }.onSuccess {
            unlockAppliedPosition = desired
        }.onFailure {
            RecorderForensics.note("HUD_UNLOCK_UPDATE_FAILED")
            detach()
        }
    }

    private fun minimize() {
        if (store.minimized()) return
        store.setMinimized(true)
        RecorderForensics.note("HUD_MINIMIZED")
        // WRAP_CONTENT changes after Compose commits the new small layout;
        // the layout-change callback re-snaps with the final measured width.
        host?.view?.post { snapDockToSide() }
    }

    private fun restore() {
        if (!store.minimized()) return
        store.setMinimized(false)
        RecorderForensics.note("HUD_EXPANDED")
        // Main view remains the same WindowManager window; its layout-change
        // callback re-clamps the restored full-size panel.
    }

    private fun settle() {
        if (store.minimized()) snapDockToSide() else snap()
    }

    /** Minimized HUD remains inside the game and snaps to a side edge.
     * Coordinates are bounded to the *measured* compact overlay dimensions.
     * Preferences are only updated when the position actually changed.
     */
    private fun snapDockToSide() {
        val h = host ?: return
        val p = params ?: return
        if (!store.minimized() || detachmentPending || updatingWindow) return
        val (screenWidth, screenHeight) = bounds()
        val viewWidth = h.view.width.takeIf { it > 0 } ?: dp(158)
        val viewHeight = h.view.height.takeIf { it > 0 } ?: dp(30)
        val desired = HudWindowPlacement.snap(
            p.x, p.y, screenWidth, screenHeight, viewWidth, viewHeight, dp(6)
        )
        if (appliedPosition != desired) {
            p.x = desired.x
            p.y = desired.y
            if (!safeUpdate(h.view, p)) return
        }
        // A minimized dock must not overwrite the full HUD's saved free position.
    }

    private fun snap() {
        val p = params ?: return
        val h = host ?: return
        if (detachmentPending) return
        val (w, height) = bounds()
        val vw = h.view.width.takeIf { it > 0 } ?: dp(300)
        val vh = h.view.height.takeIf { it > 0 } ?: dp(130)
        val placement = HudWindowPlacement.anchored(anchor, w, height, vw, vh, dp(8))
            ?: HudWindowPlacement.clamp(p.x, p.y, w, height, vw, vh)
        p.x = placement.x
        p.y = placement.y
        dragRemainderX = 0f
        dragRemainderY = 0f
        clampAndUpdate()
        // Never persist coordinates from a failed, removed overlay.
        if (host === h && !detachmentPending && appliedPosition == placement && anchor == HudAnchor.FREE) {
            store.savePosition(toDp(placement.x), toDp(placement.y))
        }
    }

    private fun cycle() {
        val next = when (profile.value.layout) {
            HudLayout.PILL -> HudLayout.RIBBON
            HudLayout.RIBBON -> HudLayout.CARD
            HudLayout.CARD, HudLayout.SPINE -> HudLayout.PILL
        }
        store.saveLayout(next)
    }
    private fun start() {
        if (lastStatus !is RecorderStatus.Idle &&
            lastStatus !is RecorderStatus.Finished) return
        if (!startTapGate.acquire(SystemClock.elapsedRealtime())) return
        runCatching {
            app.startForegroundService(Intent(app, HeimdallRecorderService::class.java)
                .setAction(HeimdallRecorderService.START))
        }.onFailure {
            // A synchronous Android/FGS denial is safe to retry immediately.
            startTapGate.reset()
            RecorderForensics.note("HUD_START_DISPATCH_FAILED")
        }
    }

    private fun stop(displayedSession: Long) {
        val recording = lastStatus as? RecorderStatus.Recording ?: return
        if (recording.sessionId != displayedSession) return
        if (!stopTapGate.acquire(SystemClock.elapsedRealtime())) return
        runCatching {
            app.startForegroundService(Intent(app, HeimdallRecorderService::class.java)
                .setAction(HeimdallRecorderService.STOP)
                .putExtra(HeimdallRecorderService.HUD_STOP_SESSION, recording.sessionId))
        }.onFailure {
            stopTapGate.reset()
            RecorderForensics.note("HUD_STOP_DISPATCH_FAILED")
        }
    }

    fun close() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post { close() }
            return
        }
        disposed = true
        main.removeCallbacks(refreshPreferences)
        store.prefs.unregisterOnSharedPreferenceChangeListener(this)
        detach()
        publishWindowState()
    }
}
