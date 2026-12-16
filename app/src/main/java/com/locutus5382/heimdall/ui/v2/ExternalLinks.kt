package com.locutus5382.heimdall.ui.v2

import com.locutus5382.heimdall.engine.duko.LinkedFps

import android.content.Context
import android.content.Intent
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import com.locutus5382.heimdall.recording.DukoSessionContextStore
import com.locutus5382.heimdall.recording.SavedSession

private fun Context.links() = getSharedPreferences("heimdall_report_links_v1", Context.MODE_PRIVATE)

@Composable
internal fun LinkedReport(run: SavedSession?, summary: String? = null, fps: LinkedFps? = null) {
    if (run == null) return
    val store = LocalContext.current.links()
    val fpsKey = "fps_" + run.nameKey
    var payload by remember(run.nameKey) { mutableStateOf(store.getString(fpsKey,null)) }
    var current by remember(run.nameKey) { mutableStateOf(store.getString(run.nameKey, null)) }
    val vendor = LocalContext.current.getSharedPreferences("heimdall_vendor_v1", Context.MODE_PRIVATE)
        .getString(run.nameKey, null)
    if (summary == null && vendor != null)
        Text("At start · $vendor", color = V2Palette.muted, fontSize = 11.sp)
    if (summary == null && current == null) return
    V2Surface {
        Text("Run #${run.id}  ·  ${run.emulator}  ·  ${(run.endedAtMs-run.startedAtMs)/1000}s", color = V2Palette.cyan)
        current?.let { Text("Linked locally  ·  $it", color = V2Palette.text, fontSize = 12.sp) }
        Text("Whole session only · No per-frame alignment or trimming to the selected range. Check game and duration.", color = V2Palette.muted, fontSize = 11.sp)
        if (summary != null && (current != summary || payload != fps?.encode())) {
            Text(summary, color = V2Palette.text)
            HorizonAction({
                payload = fps?.encode()
                store.edit().putString(run.nameKey, summary).putString(fpsKey, payload).apply()
                current = summary
            }) { Text(if (current == null) "Link summary to #${run.id}" else "Replace link on #${run.id}") }
        }
        if (current != null) HorizonAction({
            store.edit().remove(run.nameKey).remove(fpsKey).apply()
            payload = null
            current = null
        }) { Text("Unlink report") }
    }
}

internal fun Context.linkSummary(run: SavedSession?) =
    run?.let { item ->
        listOfNotNull(links().getString(item.nameKey, null),
            getSharedPreferences("heimdall_vendor_v1", Context.MODE_PRIVATE).getString(item.nameKey,null))
            .joinToString(" | ")
    }.orEmpty()

@Composable
internal fun CompanionApps() {
    val context = LocalContext.current
    val tags = remember(context) { DukoSessionContextStore(context) }
    var message by remember { mutableStateOf("") }
    V2Surface {
        Text("Companion apps", color = V2Palette.cyan)
        Text("Tag the next recording before launching. PULSE display cadence and Eden guest FPS are separate signals. Neither is read live here.",
            color = V2Palette.muted, fontSize = 11.sp)
        listOf("PULSE" to "com.kei.pulse", "Eden" to "dev.eden.eden_emulator",
            "Eden (Nightly)" to "dev.eden.eden_emulator.nightly",
            "Peanuts Native" to "dev.nxnative.android", "Xendroid+" to "xendroid.compose.fork").forEach { (name,id) ->
            androidx.compose.foundation.layout.Row {
                HorizonAction({
                    val draft = tags.readDraft()
                    val changed = if (name == "PULSE") draft.copy(tuningTool = name,
                        clusterTuneProfile = "Unknown", clusterTuneEnabled = null) else draft.copy(emulator = name)
                    tags.saveDraft(changed)
                    message = "Saved $name in recording tags."
                }) { Text("Tag $name") }
                HorizonAction({
                    val launch = context.packageManager.getLaunchIntentForPackage(id)
                    if (launch == null || runCatching { context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isFailure)
                        message = "Cannot launch $name. Check the installed edition."
                }) { Text("Open") }
            }
        }
        if (message.isNotBlank()) Text(message, color = V2Palette.muted, fontSize = 12.sp)
    }
}

internal fun Context.linkedFps(run: SavedSession?): LinkedFps? =
    run?.let { LinkedFps.decode(links().getString("fps_" + it.nameKey, null)) }
