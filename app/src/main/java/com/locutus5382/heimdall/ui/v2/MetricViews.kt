package com.locutus5382.heimdall.ui.v2

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.locutus5382.heimdall.engine.duko.DukoMetric

internal fun metricCaption(metric: DukoMetric) = when (metric) {
    DukoMetric.CPU_LOAD -> "CPU load"
    DukoMetric.GPU_LOAD -> "GPU load"
    DukoMetric.CPU_CLOCK -> "CPU clock"
    DukoMetric.GPU_CLOCK -> "GPU clock"
    DukoMetric.CPU_TEMPERATURE -> "CPU temp"
    DukoMetric.GPU_TEMPERATURE -> "GPU temp"
    DukoMetric.BATTERY_TEMPERATURE -> "Battery temp"
    DukoMetric.BATTERY_LEVEL -> "Battery level"
    DukoMetric.AVAILABLE_RAM -> "Free RAM"
    DukoMetric.BATTERY_CURRENT -> "Current"
    DukoMetric.BATTERY_VOLTAGE -> "Voltage"
    DukoMetric.BATTERY_DISCHARGE_POWER -> "Battery draw"
}

@Composable
internal fun MetricFill(fraction: Double, tint: Color) {
    if (!fraction.isFinite()) return
    Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(3.dp))
        .background(Color.White.copy(alpha = .09f))) {
        if (fraction > 0) Box(Modifier.fillMaxWidth(fraction.coerceAtMost(1.0).toFloat())
            .fillMaxHeight().background(Brush.horizontalGradient(listOf(tint.copy(alpha = .55f), tint))))
    }
}

@Composable
internal fun PairedCharts(first: @Composable () -> Unit, second: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth >= 560.dp) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) { first() }
                Box(Modifier.weight(1f)) { second() }
            }
        } else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            first()
            second()
        }
    }
}
