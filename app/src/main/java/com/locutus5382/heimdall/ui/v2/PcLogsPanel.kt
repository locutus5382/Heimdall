package com.locutus5382.heimdall.ui.v2

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.locutus5382.heimdall.engine.PcLog
import kotlinx.coroutines.*

@Composable
internal fun PcLogsPanel() {
    val context = LocalContext.current.applicationContext
    val prefs = remember { context.getSharedPreferences("pc_logs", 0) }
    var a by remember { mutableStateOf(prefs.getString("A", null)) }
    var b by remember { mutableStateOf(prefs.getString("B", null)) }
    var slot by rememberSaveable { mutableStateOf("A") }
    var busy by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val key = slot
            busy = true
            feedback = "Reading log $key…"
            scope.launch {
                try {
                    val log = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.use { PcLog.read(it) }
                            ?: throw IllegalArgumentException("Cannot open this file.")
                    }
                    val summary = "${formatV2Number(log.mean)} FPS average\n" +
                        "${formatV2Number(log.low)} – ${formatV2Number(log.high)} FPS  ·  ${log.samples} samples"
                    prefs.edit().putString(key, summary).apply()
                    if (key == "A") a = summary else b = summary
                    feedback = "Saved summary $key on this device."
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (bad: IllegalArgumentException) {
                    feedback = bad.message ?: "Unsupported CSV."
                } catch (_: Exception) {
                    feedback = "Could not read the file. Choose a local CSV."
                } finally { busy = false }
            }
        }
    }
    V2Surface {
        Text("Compare PC game logs", color = V2Palette.cyan)
        Text("Choose a MangoHud CSV for each setup. Use the same scene and logging interval.",
            color = V2Palette.text, fontSize = 13.sp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for ((key, summary) in listOf("A" to a, "B" to b)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Log $key", color = V2Palette.cyan)
                    Text(summary ?: "No log selected", color = V2Palette.text)
                    HorizonAction({
                        slot = key
                        picker.launch(arrayOf("*/*"))
                    }, enabled = !busy) { Text(if (summary == null) "Import $key" else "Replace $key") }
                    if (summary != null) HorizonAction({
                        prefs.edit().remove(key).apply()
                        if (key == "A") a = null else b = null
                        feedback = "Summary $key removed. Original file unchanged."
                    }, enabled = !busy) { Text("Clear $key") }
                }
            }
        }
        if (feedback.isNotBlank()) Text(feedback, color = V2Palette.cyan)
        Text("Each row has equal weight. Only summaries are saved. These logs stay separate from Android runs and reports.",
            color = V2Palette.muted, fontSize = 12.sp)
    }
}
