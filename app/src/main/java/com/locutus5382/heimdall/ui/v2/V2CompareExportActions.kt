package com.locutus5382.heimdall.ui.v2

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.locutus5382.heimdall.recording.DukoVisualRenderer
import com.locutus5382.heimdall.ui.ComparisonExport

/**
 * Bifrost V2-only presentation adapters. No report is recalculated when the
 * user picks a document. The existing ViewModels freeze exact evidence before
 * CreateDocument opens; a cancellation never writes a partial report.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun V2AbTextExportActions(
    allowed: Boolean,
    onPrepare: (ComparisonExport) -> String?,
    onResult: (ComparisonExport, Uri?) -> Unit,
) {
    val txtPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri -> onResult(ComparisonExport.TXT, uri) }
    val csvPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri -> onResult(ComparisonExport.CSV, uri) }
    FlowRow(Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        maxItemsInEachRow = 2,
    ) {
        OutlinedButton(enabled = allowed,
            onClick = {
                onPrepare(ComparisonExport.TXT)?.let(txtPicker::launch)
            }) { Text("SAVE TXT", fontSize = 11.sp) }
        OutlinedButton(enabled = allowed,
            onClick = {
                onPrepare(ComparisonExport.CSV)?.let(csvPicker::launch)
            }) { Text("SAVE CSV", fontSize = 11.sp) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun V2VisualReportExportActions(
    allowed: Boolean,
    onPrepare: (DukoVisualRenderer.Format) -> String?,
    onResult: (DukoVisualRenderer.Format, Uri?) -> Unit,
) {
    val pdfPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri -> onResult(DukoVisualRenderer.Format.PDF, uri) }
    val pngPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("image/png")
    ) { uri -> onResult(DukoVisualRenderer.Format.PNG, uri) }
    FlowRow(Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        maxItemsInEachRow = 2,
    ) {
        OutlinedButton(enabled = allowed,
            onClick = {
                onPrepare(DukoVisualRenderer.Format.PDF)?.let(pdfPicker::launch)
            }) { Text("SAVE PDF", fontSize = 11.sp) }
        OutlinedButton(enabled = allowed,
            onClick = {
                onPrepare(DukoVisualRenderer.Format.PNG)?.let(pngPicker::launch)
            }) { Text("SAVE PNG", fontSize = 11.sp) }
    }
}
