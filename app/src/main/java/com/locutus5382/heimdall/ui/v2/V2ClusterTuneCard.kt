package com.locutus5382.heimdall.ui.v2

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.locutus5382.heimdall.recording.ClusterTuneProbeResult
import com.locutus5382.heimdall.recording.ClusterTuneReadOnlyProbe
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
internal fun V2ClusterTuneCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = context.getSharedPreferences("heimdall_vendor_v1", android.content.Context.MODE_PRIVATE)
    var capture by remember { mutableStateOf(prefs.getBoolean("cluster_start", false)) }
    var checking by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<ClusterTuneProbeResult?>(null) }

    V2Surface {
        Text("CLUSTERTUNE  /  OPTIONAL LOCAL API", color = V2Palette.cyan,
            fontWeight = FontWeight.Bold)
        Text("Read profile and frequency limits. Verify access before enabling start snapshots.",
            color = V2Palette.muted, fontSize = 11.sp)
        OutlinedButton(
            enabled = !checking,
            onClick = {
                checking = true
                result = null
                scope.launch {
                    try {
                        result = ClusterTuneReadOnlyProbe.inspect(context)
                    } finally {
                        checking = false
                    }
                }
            }
        ) {
            Text(if (checking) "CHECKING LOCAL API…" else "VERIFY CLUSTERTUNE STATE")
        }
        if (capture || result is ClusterTuneProbeResult.Available) {
            HorizonChoice(capture, {
                capture = !capture
                prefs.edit().putBoolean("cluster_start", capture).apply()
            }, { Text(if (capture) "✓ Snapshot on each start" else "Capture on recording start") })
        }
        when (val current = result) {
            is ClusterTuneProbeResult.Available -> {
                val data = current.snapshot
                Text("ClusterTune API replied — vendor-reported state",
                    color = V2Palette.amber, fontSize = 11.sp)
                Text("Profile: " + (data.profile ?: "Manual / unavailable"),
                    color = V2Palette.text, fontSize = 12.sp)
                Text("Effective: " + (data.effectiveName ?: "—") +
                    "  ·  Source: " + (data.effectiveSource ?: "—"),
                    color = V2Palette.muted, fontSize = 11.sp)
                if (data.cpuMaximumsMHz.isNotEmpty())
                    Text("CPU policy maxima: " + data.cpuMaximumsMHz.joinToString("  ·  ") {
                        "p${it.first}: " + (it.second?.toString()?.plus(" MHz") ?: "—")
                    }, color = V2Palette.text, fontSize = 11.sp)
                data.gpuMaximumMHz?.let {
                    Text("GPU maximum: " + String.format(Locale.US, "%.1f MHz", it),
                        color = V2Palette.text, fontSize = 11.sp)
                }
                Text(when(data.autoActive) {
                    true -> "Auto Tune target " + (data.targetFps ?: "—") + " FPS · target only"
                    false -> "Auto Tune inactive"
                    null -> "Auto Tune status unavailable"
                }, color = V2Palette.subtle, fontSize = 11.sp)
            }
            is ClusterTuneProbeResult.Unavailable -> Text(current.explanation,
                color = V2Palette.amber, fontSize = 11.sp)
            null -> Unit
        }
    }
}
