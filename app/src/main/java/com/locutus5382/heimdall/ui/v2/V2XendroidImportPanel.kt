// SPDX-License-Identifier: AGPL-3.0-only
package com.locutus5382.heimdall.ui.v2

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** User-initiated offline ZIP review. No automatic runtime access or session merge. */
@Composable
internal fun V2XendroidImportPanel() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(false) }
    var imported by remember { mutableStateOf<XendroidImportedRun?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && !loading) {
            loading = true
            imported = null
            error = null
            scope.launch {
                try {
                    val record = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.use {
                            XendroidRunReportReader.read(it)
                        } ?: throw IllegalArgumentException("Could not open the selected file.")
                    }
                    imported = record
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (problem: Exception) {
                    error = if (problem is IllegalArgumentException) problem.message
                    else "Could not read the selected ZIP."
                } finally {
                    loading = false
                }
            }
        }
    }
    V2Surface {
        Column(Modifier.fillMaxWidth().padding(4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("EXTERNAL / XENDROID+ RUN REPORT", color = V2Palette.cyan)
            Text("Select a ZIP exported by Xendroid+ using Share run report. " +
                "This reads one run-report.json locally. Nothing is uploaded or " +
                "attached to a Heimdall recording.", color = V2Palette.muted, fontSize = 12.sp)
            OutlinedButton(
                enabled = !loading,
                onClick = {
                    picker.launch(arrayOf("application/zip",
                        "application/x-zip-compressed", "application/octet-stream"))
                }
            ) { Text(if (loading) "READING REPORT…" else "SELECT XENDROID ZIP",
                color = V2Palette.cyan) }
            error?.let { Text(it, color = V2Palette.coral, fontSize = 12.sp) }
            imported?.let { record ->
                val frame = record.bounds
                Text("GAME TITLE ID / " + (record.titleId ?: "NOT PROVIDED"),
                    color = V2Palette.text)
                Text("RUN / " + record.runState + "  ·  " +
                    frame.measuredGuestFrames + " measured guest frames",
                    color = V2Palette.muted)
                record.upstreamBuild?.let {
                    Text("XENDROID BUILD / " + it, color = V2Palette.muted,
                        fontSize = 11.sp)
                }
                Text("MEDIAN " + frame.formatUpperBound(frame.medianUpperMs) +
                    "  ·  P95 " + frame.formatUpperBound(frame.p95UpperMs),
                    color = V2Palette.cyan)
                Text("P99 " + frame.formatUpperBound(frame.p99UpperMs) +
                    "  ·  P99.9 " + frame.formatUpperBound(frame.p999UpperMs),
                    color = V2Palette.cyan)
                Text("Histogram percentile bounds, not exact frame times or 1% lows. " +
                    "User-supplied evidence is not authenticated or time-aligned " +
                    "with device recordings; no cross-runtime winner is inferred.",
                    color = V2Palette.muted, fontSize = 11.sp)
            }
        }
    }
}
