package com.locutus5382.heimdall.ui.v2

import android.content.Context
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import com.locutus5382.heimdall.recording.SavedSession

// A display name is private UI metadata, never a claim about a recorded workload.
internal val SavedSession.nameKey get() = "run_${id}_${startedAtMs}"
internal fun normalizedRunName(raw: String): String =
    raw.replace(Regex("[\\p{Cc}\\s]+"), " ").trim().take(48).trimEnd()
        .dropLastWhile { it.isHighSurrogate() }

internal fun SavedSession.runName(names: Map<Long, String>): String =
    names[id]?.takeIf { it.isNotBlank() } ?: listOf(game, emulator, driver, tuning)
        .filter { it.isNotBlank() }.joinToString(" · ")

internal fun SavedSession.runCaption(names: Map<Long, String>): String {
    val name = runName(names)
    return if (name.isBlank()) "Run #$id" else "#$id · $name"
}

private fun Context.runNames() = getSharedPreferences("heimdall_run_names_v1", Context.MODE_PRIVATE)

@Composable
internal fun rememberRunNames(runs: List<SavedSession>): Map<Long, String> {
    val store = LocalContext.current.applicationContext.runNames()
    var revision by remember { mutableIntStateOf(0) }
    DisposableEffect(store) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> revision++ }
        store.registerOnSharedPreferenceChangeListener(listener)
        onDispose { store.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return remember(runs, revision) {
        runs.associate { it.id to store.getString(it.nameKey, "").orEmpty() }
    }
}

@Composable
internal fun RunNameDialog(run: SavedSession, name: String, dismiss: () -> Unit) {
    val store = LocalContext.current.applicationContext.runNames()
    var draft by rememberSaveable(run.nameKey) { mutableStateOf(name) }
    AlertDialog(
        containerColor = V2Palette.panel,
        onDismissRequest = dismiss,
        title = { Text("Name run #${run.id}", color = V2Palette.text) },
        text = {
            OutlinedTextField(value = draft, onValueChange = { if (it.length <= 48) draft = it },
                singleLine = true, label = { Text("Local name") },
                placeholder = { Text(run.runName(emptyMap()).ifBlank { "Game · Emulator · Settings" }) },
                supportingText = { Text("Leave blank to restore the default. Exports stay unchanged.") })
        },
        confirmButton = {
            HorizonAction({
                val clean = normalizedRunName(draft)
                val edit = store.edit()
                if (clean.isBlank()) edit.remove(run.nameKey) else edit.putString(run.nameKey, clean)
                edit.apply()
                dismiss()
            }) { Text("Save", color = V2Palette.cyan) }
        },
        dismissButton = { HorizonAction(dismiss) { Text("Cancel") } }
    )
}
