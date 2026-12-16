package com.locutus5382.heimdall.ui

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.locutus5382.heimdall.engine.duko.DukoAbReportExport
import com.locutus5382.heimdall.engine.duko.DukoComparisonReport
import com.locutus5382.heimdall.engine.duko.DukoVisualDocument
import com.locutus5382.heimdall.engine.duko.DukoVisualReport
import com.locutus5382.heimdall.recording.DukoVisualRenderer
import com.locutus5382.heimdall.engine.duko.DukoWindow
import com.locutus5382.heimdall.recording.SavedSession
import com.locutus5382.heimdall.recording.SessionArchive
import com.locutus5382.heimdall.recording.DukoFoundationReport
import com.locutus5382.heimdall.ui.v2.V2RunTracePreview
import com.locutus5382.heimdall.ui.v2.V2AbTraceMetric
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class AbComparisonResult(
    val report: DukoComparisonReport,
    val traces: List<V2RunTracePreview>? = null,
)

private fun DukoFoundationReport.toAbTrace(): V2RunTracePreview =
    V2RunTracePreview(sessionId, window, timelines["CPU LOAD"]?.trace.orEmpty(),
        timelines["GPU LOAD"]?.trace.orEmpty(), timelines["CPU TEMP"]?.trace.orEmpty(),
        timelines["GPU TEMP"]?.trace.orEmpty(),
        extra = V2AbTraceMetric.entries.associate { metric ->
            metric to timelines[metric.signalKey]?.trace.orEmpty()
        })

internal interface ComparisonDataSource {
    suspend fun recent(): List<SavedSession>
    suspend fun recent(limit: Int): List<SavedSession> = recent()
    suspend fun bounds(id: Long): DukoWindow?
    suspend fun compare(a: Long, b: Long, wa: DukoWindow, wb: DukoWindow): DukoComparisonReport?
    suspend fun compareWithTraces(a: Long, b: Long, wa: DukoWindow, wb: DukoWindow): AbComparisonResult? =
        compare(a, b, wa, wb)?.let { AbComparisonResult(it) }
    suspend fun traces(runs: List<Pair<Long, DukoWindow>>): List<V2RunTracePreview> = emptyList()
    suspend fun write(uri: Uri, payload: String)
    suspend fun writeVisual(
        uri: Uri, document: DukoVisualDocument, format: DukoVisualRenderer.Format,
    ): Unit = error("VISUAL_REPORT_NOT_SUPPORTED")
}

/** A/B is descriptive telemetry evidence, not FPS or an inferred cause. */
internal class ComparisonRepository(context: Context) : ComparisonDataSource {
    private val app = context.applicationContext
    private val archive = SessionArchive(app)
    override suspend fun recent(): List<SavedSession> = archive.recent()
    override suspend fun recent(limit: Int): List<SavedSession> = archive.recent(limit)
    override suspend fun bounds(id: Long): DukoWindow? = archive.dukoMonotonicBounds(id)
    override suspend fun compare(a: Long, b: Long, wa: DukoWindow, wb: DukoWindow): DukoComparisonReport? =
        archive.dukoCompare(a, b, wa, wb)

    override suspend fun compareWithTraces(a: Long, b: Long, wa: DukoWindow, wb: DukoWindow): AbComparisonResult? {
        val previews = ArrayList<V2RunTracePreview>(2)
        val report = archive.dukoCompare(a, b, wa, wb) { previews.add(it.toAbTrace()) }
            ?: return null
        return AbComparisonResult(report, previews.toList())
    }

    override suspend fun traces(runs: List<Pair<Long, DukoWindow>>): List<V2RunTracePreview> =
        withContext(Dispatchers.IO) {
            runs.take(2).mapNotNull { (id, window) ->
                archive.dukoFoundation(id, window)?.toAbTrace()
            }
        }

    override suspend fun writeVisual(
        uri: Uri, document: DukoVisualDocument, format: DukoVisualRenderer.Format,
    ): Unit = withContext(Dispatchers.IO) {
        val output = app.contentResolver.openOutputStream(uri, "wt")
            ?: throw java.io.IOException("DOCUMENT_PROVIDER_REFUSED_WRITE")
        output.use { DukoVisualRenderer.write(it, document, format) }
    }

    override suspend fun write(uri: Uri, payload: String) = withContext(Dispatchers.IO) {
        app.contentResolver.openOutputStream(uri, "wt")?.use { output ->
            output.write(payload.toByteArray(Charsets.UTF_8))
            output.flush()
        } ?: throw java.io.IOException("DOCUMENT_PROVIDER_REFUSED_WRITE")
    }
}

internal enum class ComparisonExport { TXT, CSV }
internal data class PendingComparisonExport(val kind: ComparisonExport, val payload: String)

internal data class CompareUiState(
    val sessions: List<SavedSession> = emptyList(),
    val loading: Boolean = false,
    val hasMoreSessions: Boolean = false,
    val a: Long? = null,
    val b: Long? = null,
    val matched: Boolean = false,
    val presetA: AbWindowPreset = AbWindowPreset.FULL,
    val presetB: AbWindowPreset = AbWindowPreset.FULL,
    val startA: String = "0",
    val endA: String = "",
    val startB: String = "0",
    val endB: String = "",
    val report: DukoComparisonReport? = null,
    val selectedWindows: Pair<DukoWindow, DukoWindow>? = null,
    val traceOverlays: List<V2RunTracePreview>? = null,
    val tracesBusy: Boolean = false,
    val tracesIssue: String? = null,
    val busy: Boolean = false,
    val issue: String? = null,
    val exportStatus: String? = null,
    val pendingExport: PendingComparisonExport? = null,
    val writing: Boolean = false,
    val pendingVisual: PendingDukoVisualExport? = null,
    val visualWriting: Boolean = false,
    val visualStatus: String? = null,
) {
    val canCompare: Boolean get() = a != null && b != null && a != b && !busy &&
        sessions.any { it.id == a } && sessions.any { it.id == b }
}

/** Activity-scoped state survives tab switches and configuration recreation. */
internal class CompareScreenViewModel(private val repo: ComparisonDataSource) : ViewModel() {
    private val mutable = MutableStateFlow(CompareUiState())
    val ui: StateFlow<CompareUiState> = mutable
    private var loaded = false
    private var refreshKey: Long? = null
    private var listJob: Job? = null
    private var compareJob: Job? = null
    private var traceJob: Job? = null
    private var generation = 0L
    private var historyLimit = 20
    private var linkedBaselineId: Long? = null

    /**
     * Sessions may already be showing an older page. Keep its exact baseline
     * when entering Compare instead of deleting A because our default first
     * page contains only the newest 20 recordings.
     */
    fun selectPairFromRuns(a: Long,b: Long) {
        if (a <= 0 || b <= 0 || a == b) return
        historyLimit = Int.MAX_VALUE
        changeDraft { it.copy(a = a,b = b,matched = false,presetA = AbWindowPreset.FULL,
            presetB = AbWindowPreset.FULL,startA = "0",startB = "0",endA = "",endB = "") }
        refresh(refreshKey ?: 0L,force = true)
    }

    fun selectBaselineFromSessions(id: Long) {
        if (id <= 0L) return
        selectA(id)
        if (mutable.value.sessions.none { it.id == id }) {
            linkedBaselineId = id
            historyLimit = Int.MAX_VALUE
            refresh(refreshKey ?: 0L, force = true)
        }
    }

    /**
     * Explicitly refresh A/B candidates after a recording or tag edit outside
     * this screen. Clear stale analysis, preserve selected IDs and frozen SAF
     * exports, and let the user recompute against the latest evidence.
     */
    fun reload() {
        if (mutable.value.pendingExport != null || mutable.value.writing ||
            mutable.value.pendingVisual != null || mutable.value.visualWriting) return
        generation++
        compareJob?.cancel()
        traceJob?.cancel()
        mutable.update { it.copy(busy = false, report = null,
            selectedWindows = null, traceOverlays = null, tracesBusy = false, tracesIssue = null,
            exportStatus = "Saved runs refreshed. Recompare to inspect current evidence.") }
        refresh(refreshKey ?: 0L, force = true)
    }

    fun loadOlder() {
        val current = mutable.value
        if (current.loading || !current.hasMoreSessions || historyLimit >= 100) return
        historyLimit = (historyLimit + 20).coerceAtMost(100)
        refresh(refreshKey ?: 0L, force = true)
    }

    /** Drop only rebuildable plots under memory pressure. Selection, reports,
     * pending exports and any active read belong to the user. */
    private var plotsReleased = false

    fun releaseInactivePlots() {
        val state = mutable.value
        if (state.busy || state.tracesBusy || state.traceOverlays == null ||
            state.pendingVisual != null || state.visualWriting || state.pendingExport != null || state.writing) return
        plotsReleased = true
        mutable.value = state.copy(traceOverlays = null)
    }

    fun restoreReleasedPlots() {
        if (!plotsReleased) return
        plotsReleased = false
        loadTraces()
    }

    fun refresh(key: Long, force: Boolean = false) {
        if (!force && loaded && refreshKey == key) return
        loaded = true
        refreshKey = key
        listJob?.cancel()
        listJob = viewModelScope.launch {
            mutable.update { it.copy(loading = true) }
            try {
                // Read one extra row (up to the repository's 100-row cap).
                // An exact full page does NOT prove another page exists.
                val retrieved = repo.recent(if (historyLimit == Int.MAX_VALUE) Int.MAX_VALUE else (historyLimit + 1).coerceAtMost(100))
                val hasNext = historyLimit < 100 && retrieved.size > historyLimit
                val rows = retrieved.take(historyLimit)
                val ids = rows.map { it.id }.toSet()
                val linked = linkedBaselineId
                linkedBaselineId = null
                mutable.update { s ->
                    val bothValid = (s.a == null || s.a in ids) &&
                        (s.b == null || s.b in ids)
                    s.copy(sessions = rows, loading = false,
                        hasMoreSessions = hasNext,
                        issue = if (linked != null && linked !in ids)
                            "Baseline #$linked is not in the saved runs."
                            else null,
                        a = s.a?.takeIf { it in ids },
                        b = s.b?.takeIf { it in ids },
                        report = if (bothValid) s.report else null,
                        selectedWindows = if (bothValid) s.selectedWindows else null,
                        traceOverlays = if (bothValid) s.traceOverlays else null,
                        tracesBusy = bothValid && s.tracesBusy)
                }
            } catch (cancel: CancellationException) { throw cancel }
            catch (e: Exception) {
                mutable.update { it.copy(loading = false,
                    issue = "Saved runs unavailable: ${e.javaClass.simpleName}") }
            }
        }
    }

    private fun changeDraft(change: (CompareUiState) -> CompareUiState) {
        generation++
        compareJob?.cancel()
        traceJob?.cancel()
        mutable.update {
            change(it).copy(report = null, selectedWindows = null, traceOverlays = null, tracesBusy = false, tracesIssue = null,
                busy = false, issue = null, exportStatus = null)
        }
    }

    fun selectA(id: Long) {
        if (id <= 0L || mutable.value.a == id) return
        changeDraft { it.copy(a = id) }
    }

    fun selectB(id: Long) {
        if (id <= 0L || mutable.value.b == id) return
        changeDraft { it.copy(b = id) }
    }
    fun cycleA() = changeDraft { s ->
        s.copy(presetA = AbWindowPreset.entries[(s.presetA.ordinal + 1) %
            AbWindowPreset.entries.size])
    }
    fun cycleB() = changeDraft { s ->
        s.copy(presetB = AbWindowPreset.entries[(s.presetB.ordinal + 1) %
            AbWindowPreset.entries.size])
    }
    fun setStartA(v: String) = changeDraft { it.copy(startA = v) }
    fun setEndA(v: String) = changeDraft { it.copy(endA = v) }
    fun setStartB(v: String) = changeDraft { it.copy(startB = v) }
    fun setEndB(v: String) = changeDraft { it.copy(endB = v) }

    fun setMatched(value: Boolean) = changeDraft { it.copy(matched = value) }

    fun clear() = changeDraft {
        it.copy(a = null, b = null, matched = false, presetA = AbWindowPreset.FULL,
            presetB = AbWindowPreset.FULL,
            startA = "0", endA = "", startB = "0", endB = "")
    }

    fun compare() {
        val request = mutable.value
        val a = request.a ?: return
        val b = request.b ?: return
        if (!request.canCompare) return
        generation++
        val ticket = generation
        compareJob?.cancel()
        traceJob?.cancel()
        // Lock synchronously: a second touch must not start another analysis
        // while the first coroutine is waiting for bounds/database IO.
        mutable.update { it.copy(busy = true, issue = null,
            report = null, selectedWindows = null, traceOverlays = null, tracesBusy = false, tracesIssue = null) }
        compareJob = viewModelScope.launch {
            try {
                val boundsA = repo.bounds(a)
                val boundsB = repo.bounds(b)
                val rawA = boundsA?.let {
                    if (request.presetA == AbWindowPreset.CUSTOM)
                        customAbWindow(it, request.startA, request.endA)
                    else request.presetA.select(it)
                }
                val rawB = boundsB?.let {
                    if (request.presetB == AbWindowPreset.CUSTOM)
                        customAbWindow(it, request.startB, request.endB)
                    else request.presetB.select(it)
                }
                val (wa, wb) = if (request.matched && rawA != null && rawB != null)
                    com.locutus5382.heimdall.engine.duko.matchedWindows(rawA, rawB)
                else rawA to rawB
                if (wa == null || wb == null) {
                    if (generation == ticket) mutable.update { it.copy(
                        issue = "Invalid analysis window: check recorded bounds and start/end seconds.") }
                } else {
                    val result = repo.compareWithTraces(a, b, wa, wb)
                    val report = result?.report
                    if (generation == ticket) mutable.update { it.copy(
                        report = report,
                        traceOverlays = result?.traces?.takeIf { previews ->
                            previews.map { it.sessionId to it.window } == listOf(a to wa, b to wb)
                        },
                        selectedWindows = if (report == null) null else wa to wb,
                        issue = if (report == null)
                            "Selected windows have insufficient monotonic evidence." else null
                    ) }
                }
            } catch (cancel: CancellationException) { throw cancel }
            catch (e: Exception) {
                if (generation == ticket) mutable.update { it.copy(
                    issue = "Comparison unavailable: ${e.javaClass.simpleName}") }
            } finally {
                if (generation == ticket) mutable.update { it.copy(busy = false) }
            }
        }
    }

    fun loadTraces() {
        val state = mutable.value
        val report = state.report ?: return
        val windows = state.selectedWindows ?: return
        if (state.busy || state.tracesBusy || state.traceOverlays != null) return
        val ticket = generation
        val requests = listOf(report.sessionA to windows.first, report.sessionB to windows.second)
        mutable.update { it.copy(tracesBusy = true, tracesIssue = null) }
        traceJob = viewModelScope.launch {
            try {
                val traces = repo.traces(requests)
                if (generation == ticket && mutable.value.report === report) {
                    if (traces.map { it.sessionId to it.window } == requests)
                        mutable.update { it.copy(traceOverlays = traces) }
                    else mutable.update { it.copy(tracesIssue = "One or both recorded traces are unavailable.") }
                }
            } catch (cancel: CancellationException) { throw cancel }
            catch (error: Exception) {
                if (generation == ticket && mutable.value.report === report)
                    mutable.update { it.copy(tracesIssue = "Trace read failed: " + error.javaClass.simpleName) }
            } finally {
                if (generation == ticket) mutable.update { it.copy(tracesBusy = false) }
            }
        }
    }

    /**
     * Freeze the exact content BEFORE the SAF picker opens. Changing runs or
     * analysis windows never silently changes the bytes being exported.
     */
    fun prepareExport(kind: ComparisonExport): String? {
        val state = mutable.value
        if (state.pendingExport != null || state.writing ||
            state.pendingVisual != null || state.visualWriting) return null
        val report = state.report ?: return null
        val windows = state.selectedWindows ?: return null
        val payload = when (kind) {
            ComparisonExport.TXT -> DukoAbReportExport.text(report, windows.first, windows.second)
            ComparisonExport.CSV -> DukoAbReportExport.csv(report, windows.first, windows.second)
        }
        mutable.update { it.copy(pendingExport = PendingComparisonExport(kind, payload),
            exportStatus = null) }
        return "DUKO_AB_${report.sessionA}_${report.sessionB}." +
            if (kind == ComparisonExport.TXT) "txt" else "csv"
    }

    fun onExportResult(kind: ComparisonExport, uri: Uri?) {
        val pending = mutable.value.pendingExport
        if (pending == null || pending.kind != kind) {
            mutable.update { it.copy(exportStatus = "Export request expired; no file was written.") }
            return
        }
        mutable.update { it.copy(pendingExport = null) }
        if (uri == null) {
            mutable.update { it.copy(exportStatus = "Export cancelled.") }
            return
        }
        // Mark the export busy synchronously so another picker cannot open
        // before the first writer coroutine gets CPU time.
        mutable.update { it.copy(writing = true, exportStatus = "Saving ${kind.name}…") }
        viewModelScope.launch {
            try {
                repo.write(uri, pending.payload)
                mutable.update { it.copy(exportStatus = "${kind.name} report saved locally.") }
            } catch (cancel: CancellationException) { throw cancel }
            catch (e: Exception) {
                mutable.update { it.copy(exportStatus =
                    "Export failed: ${e.javaClass.simpleName}") }
            } finally {
                mutable.update { it.copy(writing = false) }
            }
        }
    }

    /** Freeze an A/B comparison before the external SAF picker is opened. */
    fun prepareVisual(format: DukoVisualRenderer.Format): String? = preparePrint(format, 2)

    fun preparePrint(format: DukoVisualRenderer.Format, pages: Int, linked: List<String> = emptyList(), includeSetup: Boolean = false,
        polls: List<com.locutus5382.heimdall.engine.duko.PrintPolls?> = emptyList()): String? {
        val state = mutable.value
        if (state.pendingExport != null || state.writing ||
            state.pendingVisual != null || state.visualWriting) return null
        val report = state.report ?: return null
        val document = previewDocument(pages, linked, includeSetup, polls) ?: return null
        mutable.update { it.copy(pendingVisual = PendingDukoVisualExport(format, document),
            visualStatus = null) }
        val extension = if (format == DukoVisualRenderer.Format.PDF) ".pdf" else ".png"
        return "DUKO_AB_" + report.sessionA + "_" + report.sessionB + extension
    }

    fun previewDocument(pages: Int, linked: List<String>, includeSetup: Boolean,
        polls: List<com.locutus5382.heimdall.engine.duko.PrintPolls?> = emptyList()): DukoVisualDocument? {
        val state = mutable.value
        val report = state.report ?: return null
        val (wa, wb) = state.selectedWindows ?: return null
        val base = DukoVisualReport.ab(report, wa, wb)
        val pair = state.traceOverlays?.takeIf {
            it.map { run -> run.sessionId to run.window } == listOf(report.sessionA to wa, report.sessionB to wb)
        }
        val charts = if (pair == null) emptyList() else listOf(V2AbTraceMetric.CPU_TEMP,
            V2AbTraceMetric.GPU_TEMP, V2AbTraceMetric.POWER, V2AbTraceMetric.CPU_CLOCK,
            V2AbTraceMetric.GPU_CLOCK, V2AbTraceMetric.CPU_LOAD, V2AbTraceMetric.GPU_LOAD).map { metric ->
            com.locutus5382.heimdall.engine.duko.AbPrintChart(metric.metric,
                metric.points(pair[0]).toList(), metric.points(pair[1]).toList())
        }.filter { it.a.isNotEmpty() || it.b.isNotEmpty() }
        return base.copy(printData = base.printData?.copy(
            charts = charts, polls = polls.toList(), linked = linked.toList(), includeSetup = includeSetup, pages = pages.coerceIn(1, 3), matched = state.matched))
    }

    fun onVisualResult(format: DukoVisualRenderer.Format, uri: Uri?) {
        val pending = mutable.value.pendingVisual
        if (pending == null || pending.format != format) {
            mutable.update { it.copy(visualStatus = "Export request expired.") }
            return
        }
        mutable.update { it.copy(pendingVisual = null) }
        if (uri == null) {
            mutable.update { it.copy(visualStatus = "Visual export cancelled.") }
            return
        }
        mutable.update { it.copy(visualWriting = true,
            visualStatus = "Saving " + format.name + " report...") }
        viewModelScope.launch {
            try {
                repo.writeVisual(uri, pending.document, format)
                mutable.update { it.copy(visualStatus = format.name +
                    " A/B report saved locally.") }
            } catch (cancel: CancellationException) { throw cancel }
            catch (error: Exception) {
                mutable.update { it.copy(visualStatus =
                    "Visual export failed: " + error.javaClass.simpleName) }
            } finally {
                mutable.update { it.copy(visualWriting = false) }
            }
        }
    }

    class Factory(private val repository: ComparisonDataSource) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(CompareScreenViewModel::class.java))
            return CompareScreenViewModel(repository) as T
        }
    }
}
