package com.locutus5382.heimdall.ui.v2

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private fun Context.destinations() = getSharedPreferences("export_locations",Context.MODE_PRIVATE)

/** Initial location only. No persistent tree permission or automatic overwrites. */
internal class ExportDocument(private val mime: String) : ActivityResultContracts.CreateDocument(mime) {
    override fun createIntent(context: Context, input: String): Intent {
        val intent = super.createIntent(context,input)
        val key = if (mime=="application/zip" || mime=="text/csv") "runs" else "reports"
        context.destinations().getString(key,null)?.let {
            intent.putExtra(DocumentsContract.EXTRA_INITIAL_URI,Uri.parse(it))
        }
        return intent
    }
}

@Composable
internal fun ExportFolders() {
    V2Surface {
        Text("Export folders",color=V2Palette.cyan)
        Text("Choose where Save opens. Confirm each filename in Android. Some providers may open the last location.",
            color=V2Palette.muted,fontSize=12.sp)
        FolderChoice("runs","Data · CSV and ZIP")
        FolderChoice("reports","Reports · PDF, PNG and text")
    }
}

@Composable
private fun FolderChoice(key: String,title: String) {
    val context = LocalContext.current
    val prefs = remember(context) { context.destinations() }
    var folder by remember(key) { mutableStateOf(prefs.getString(key,null)) }
    var error by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { result ->
        if (result != null) {
            val location = runCatching {
                DocumentsContract.buildDocumentUri(requireNotNull(result.authority),DocumentsContract.getTreeDocumentId(result))
            }.getOrNull()
            error = location == null
            if (location != null) {
                folder=location.toString()
                prefs.edit().putString(key,folder).apply()
            }
        }
    }
    Column(verticalArrangement=Arrangement.spacedBy(3.dp)) {
        Text(title,color=V2Palette.text)
        Text(if (error) "Folder unavailable" else folder?.let { Uri.parse(it).lastPathSegment } ?: "Android default",
            color=V2Palette.muted,fontSize=12.sp)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            HorizonAction({
                error=false
                try { picker.launch(folder?.let { Uri.parse(it) }) } catch (_: Exception) { error=true }
            }) { Text("Choose folder") }
            if (folder != null) HorizonAction({
                prefs.edit().remove(key).apply()
                folder=null
                error=false
            }) { Text("Reset") }
        }
    }
}
