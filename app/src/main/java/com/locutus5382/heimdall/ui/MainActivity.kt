package com.locutus5382.heimdall.ui

import android.Manifest
import android.view.KeyEvent
import android.view.inputmethod.InputMethodManager
import kotlinx.coroutines.flow.MutableSharedFlow
import com.locutus5382.heimdall.ui.navigation.BifrostAction
import com.locutus5382.heimdall.ui.navigation.controllerAction
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import com.locutus5382.heimdall.HeimdallApplication
import com.locutus5382.heimdall.recording.AppVisibilityHub
import com.locutus5382.heimdall.engine.RecorderStatus
import com.locutus5382.heimdall.ui.dashboard.DashboardViewModel
import com.locutus5382.heimdall.ui.v2.BifrostV2Theme
import com.locutus5382.heimdall.ui.v2.BifrostV2Destination
import com.locutus5382.heimdall.ui.v2.BifrostV2Shell
import com.locutus5382.heimdall.ui.v2.V2LiveScreen
import com.locutus5382.heimdall.ui.v2.V2AnalyticsScreen
import com.locutus5382.heimdall.ui.v2.V2RunsScreen
import com.locutus5382.heimdall.ui.v2.V2CompareScreen
import com.locutus5382.heimdall.ui.v2.V2ToolsScreen

/**
 * Bifrost V2 host: Activity owns only presentation adapters. The recorder
 * Service, original SQLite database and all DUKO calculations are unchanged.
 *
 * No legacy shell, blade, SessionHistoryPanel or Canvas HUD is mounted.
 */
class MainActivity : ComponentActivity() {
    private lateinit var dashboard: DashboardViewModel
    private lateinit var sessions: SessionScreenViewModel
    private lateinit var compare: CompareScreenViewModel
    private lateinit var multi: DukoMultiRunViewModel
    private lateinit var diagnostics: DiagnosticsViewModel
    private val displayPrefs by lazy { getSharedPreferences("heimdall_display", MODE_PRIVATE) }
    private var fullscreenEnabled by mutableStateOf(false)

    // Owned by this Activity. The overlay never asks for input focus.
    private val navigationKeys = MutableSharedFlow<BifrostAction>(extraBufferCapacity = 8)
    private val pressedShortcuts = mutableSetOf<Int>()

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        if (event.action == KeyEvent.ACTION_UP && pressedShortcuts.remove(code)) return true
        if (code == KeyEvent.KEYCODE_BACK || event.action != KeyEvent.ACTION_DOWN ||
            !hasWindowFocus()) return super.dispatchKeyEvent(event)
        if (event.repeatCount > 0) return code in pressedShortcuts || super.dispatchKeyEvent(event)
        val shortcut = controllerAction(code, false) ?: return super.dispatchKeyEvent(event)
        if (currentFocus?.onCheckIsTextEditor() == true ||
            getSystemService(InputMethodManager::class.java)?.isAcceptingText == true)
            return super.dispatchKeyEvent(event)
        if (shortcut == BifrostAction.CLOSE_BLADE) {
            if (!onBackPressedDispatcher.hasEnabledCallbacks()) return super.dispatchKeyEvent(event)
            onBackPressedDispatcher.onBackPressed()
        } else if (navigationKeys.subscriptionCount.value == 0 || !navigationKeys.tryEmit(shortcut)) {
            return super.dispatchKeyEvent(event)
        }
        pressedShortcuts.add(code)
        return true
    }

    private fun applyDisplayMode() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (fullscreenEnabled) controller.hide(WindowInsetsCompat.Type.systemBars())
        else controller.show(WindowInsetsCompat.Type.systemBars())
    }

    private fun updateFullscreenPreference(enabled: Boolean) {
        fullscreenEnabled = enabled
        displayPrefs.edit().putBoolean("immersive", enabled).apply()
        applyDisplayMode()
    }

    private var tileRequest by mutableStateOf<android.content.Intent?>(null)

    private fun readTileIntent(request: android.content.Intent?) {
        if (request?.action == android.service.quicksettings.TileService.ACTION_QS_TILE_PREFERENCES)
            tileRequest = request
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        readTileIntent(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) readTileIntent(intent)
        fullscreenEnabled = displayPrefs.getBoolean("immersive", false)
        applyDisplayMode()
        val graph = (application as HeimdallApplication).graph
        dashboard = ViewModelProvider(this, DashboardViewModel.Factory(graph))
            .get(DashboardViewModel::class.java)
        sessions = ViewModelProvider(this,
            SessionScreenViewModel.Factory(SessionScreenRepository(this)))
            .get(SessionScreenViewModel::class.java)
        compare = ViewModelProvider(this,
            CompareScreenViewModel.Factory(ComparisonRepository(this)))
            .get(CompareScreenViewModel::class.java)
        multi = ViewModelProvider(this,
            DukoMultiRunViewModel.Factory(MultiRunRepository(this)))
            .get(DukoMultiRunViewModel::class.java)
        diagnostics = ViewModelProvider(this,
            DiagnosticsViewModel.Factory(AndroidDiagnosticsRepository(this)))
            .get(DiagnosticsViewModel::class.java)

        dashboard.inspect()
        setContent {
            // Only Live needs every new sensor sample. Other destinations observe
            // the completed-session key instead of recomposing on every tick.
            val completion = remember(dashboard) { dashboard.uiState.map {
                (it.status as? RecorderStatus.Finished)?.sessionId ?: 0L
            }.distinctUntilChanged() }
            val finishedId by completion.collectAsStateWithLifecycle(initialValue =
                (dashboard.uiState.value.status as? RecorderStatus.Finished)?.sessionId ?: 0L)
            val notifications = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                if (!granted) dashboard.reportIssue(
                    "Notification permission denied; STOP remains available in the app.")
            }
            val startRecording: () -> Unit = {
                if (dashboard.start() && Build.VERSION.SDK_INT >= 33 &&
                    checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
                    PackageManager.PERMISSION_GRANTED)
                    notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            val stopRecording: () -> Unit = { dashboard.stop() }

            BifrostV2Theme {
                BifrostV2Shell(navigationKeys, tileRequest, { tileRequest = null }) { page, navigate ->
                    when (page) {
                        BifrostV2Destination.LIVE -> {
                            val current by dashboard.uiState.collectAsStateWithLifecycle()
                            V2LiveScreen(
                                state = current,
                                sessions = sessions,
                                onStart = startRecording,
                                onStop = stopRecording,
                                onAnalyze = { id ->
                                    sessions.focusSession(id)
                                    navigate(BifrostV2Destination.ANALYZE)
                                },
                                onCompare = { id ->
                                    compare.selectBaselineFromSessions(id)
                                    navigate(BifrostV2Destination.COMPARE)
                                },
                                onRuns = { navigate(BifrostV2Destination.RUNS) },
                            )
                        }
                        BifrostV2Destination.ANALYZE -> V2AnalyticsScreen(
                            sessions, finishedId,
                            onCompare = { sessionId ->
                                compare.selectBaselineFromSessions(sessionId)
                                navigate(BifrostV2Destination.COMPARE)
                            },
                        )
                        BifrostV2Destination.RUNS -> V2RunsScreen(
                            sessions, finishedId,
                            onPair = { a,b ->
                                compare.selectPairFromRuns(a,b)
                                navigate(BifrostV2Destination.COMPARE)
                            },
                            onRemoved = { compare.reload(); multi.reload() },
                            onAnalyze = { sessionId ->
                                sessions.focusSession(sessionId)
                                navigate(BifrostV2Destination.ANALYZE)
                            },
                        )
                        BifrostV2Destination.COMPARE -> V2CompareScreen(
                            compare, multi, finishedId)
                        BifrostV2Destination.TOOLS -> V2ToolsScreen(diagnostics,
                            immersive = fullscreenEnabled, onImmersiveChange = ::updateFullscreenPreference)
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        applyDisplayMode()
        AppVisibilityHub.setVisible(true)
        if (::sessions.isInitialized) sessions.restoreReleasedAnalysis()
        if (::compare.isInitialized) compare.restoreReleasedPlots()
        if (::multi.isInitialized) multi.restoreReleasedPlots()
        if (::dashboard.isInitialized)
            dashboard.onOverlayPermissionChanged(Settings.canDrawOverlays(this))
    }

    private fun releaseAnalysisCaches() {
        if (::compare.isInitialized) compare.releaseInactivePlots()
        if (::multi.isInitialized) multi.releaseInactivePlots()
        if (::sessions.isInitialized) sessions.releaseInactiveAnalysis()
    }

    override fun onStop() {
        if (!isChangingConfigurations) releaseAnalysisCaches()
        super.onStop()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (com.locutus5382.heimdall.engine.releaseBackgroundCaches(level, AppVisibilityHub.visible.value))
            releaseAnalysisCaches()
    }

    override fun onLowMemory() {
        super.onLowMemory()
        if (!AppVisibilityHub.visible.value) releaseAnalysisCaches()
    }

    override fun onPause() {
        pressedShortcuts.clear()
        AppVisibilityHub.setVisible(false)
        super.onPause()
    }
}
