package com.locutus5382.heimdall.ui.hud2

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.locutus5382.heimdall.engine.HudMetric
import com.locutus5382.heimdall.engine.HudMetricPreset
import com.locutus5382.heimdall.engine.HudProfile
import kotlin.math.roundToInt

private enum class Section(val title: String) {
    METRICS("Metrics"), ORDER("Order"), DISPLAY("Display")
}

/** The drawer replaces the readouts in the same window. The recorder row stays reachable. */
@Composable
internal fun MetricDrawer(p: HudProfile, pinned: Boolean, pin: () -> Unit,
    save: (HudProfile) -> Unit, hide: (() -> Unit)?) {
    var section by remember { mutableStateOf(Section.METRICS) }
    val selected = remember(p) { p.selectedMetrics() }
    val height = (LocalConfiguration.current.screenHeightDp - 160).coerceIn(72, 238)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Section.entries.forEach { tab ->
            Choice(if (tab == Section.METRICS) "Metrics ${selected.size}/${p.layout.metricLimit()}" else tab.title,
                tab == section, Modifier.weight(if (tab == Section.METRICS) 1.4f else 1f)) { section = tab }
        }
    }
    key(section) {
        Column(Modifier.fillMaxWidth().height(height.dp).verticalScroll(rememberScrollState())) {
            when (section) {
                Section.METRICS -> Metrics(p, selected, save)
                Section.ORDER -> Order(p, selected, save)
                Section.DISPLAY -> {
                    Setting(if (pinned) "Unpin position" else "Pin position", pinned,
                        if (pinned) "Unlock HUD position" else "Lock HUD position", pin)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(com.locutus5382.heimdall.engine.HudLayout.PILL,
                            com.locutus5382.heimdall.engine.HudLayout.RIBBON,
                            com.locutus5382.heimdall.engine.HudLayout.SPINE).forEach { layout ->
                            Choice(if (layout.token == "pill") "Grid" else if (layout.token == "spine") "Table" else "Ribbon",
                                p.layout == layout, Modifier.weight(1f)) { save(p.copy(layout = layout)) }
                        }
                    }
                    Setting("Show labels", p.showLabels) { save(p.copy(showLabels = !p.showLabels)) }
                    Setting("CPU history", p.showGraph) { save(p.copy(showGraph = !p.showGraph)) }
                    Setting("Category colors", p.categoryColors) { save(p.copy(categoryColors = !p.categoryColors)) }
                    Setting("Text shadow", p.textShadow) { save(p.copy(textShadow = !p.textShadow)) }
                    if (hide != null) {
                        Text("Hide HUD", color = Ink.cyan, fontSize = 13.sp,
                            modifier = Modifier.fillMaxWidth().clickable(onClick = hide).padding(12.dp))
                        Text("Recording continues. Restore from Quick Settings or Live.",
                            color = Ink.muted, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun Choice(label: String, active: Boolean, modifier: Modifier = Modifier, select: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Box(modifier.heightIn(min = 40.dp).background(if (active) Ink.panel else Ink.white.copy(alpha = .085f), shape)
        .selectable(selected = active, role = Role.Tab, onClick = select)
        .padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
        Text(label, color = if (active) Ink.cyan else Ink.white, fontSize = 11.sp, maxLines = 1)
    }
}

@Composable
private fun Setting(label: String, active: Boolean, description: String = label, click: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = click)
        .semantics { contentDescription = description }
        .heightIn(min = 44.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Ink.white, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Text(if (active) "ON" else "OFF", color = if (active) Ink.cyan else Ink.muted, fontSize = 11.sp)
    }
}

@Composable
private fun Metrics(p: HudProfile, selected: List<HudMetric>, save: (HudProfile) -> Unit) {
    com.locutus5382.heimdall.ui.v2.HudFpsSwitch()
    val presets = remember(p) { HudMetricPreset.entries.associateWith { it.applyTo(p) } }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Choice("Custom", p.customMetrics == null) { if (p.customMetrics != null) save(p.restoreCustom()) }
        presets.forEach { (preset, profile) ->
            Choice(preset.title, p.customMetrics != null && selected == profile.selectedMetrics()) { save(profile) }
        }
    }
    val full = selected.size >= p.layout.metricLimit()
    var swap by remember(selected) { mutableStateOf<HudMetric?>(null) }
    if (swap != null) {
        Text("Replace with " + swap!!.title, color = Ink.cyan)
        Choice("Cancel", false) { swap = null }
        selected.forEach { old -> MetricRow(old, true, true) {
            swap?.let { save(p.replaceSlot(old, it)) }
            swap = null
        } }
        return
    }
    Text(if (full) "Choose a new reading to replace a slot" else "Tap to add or remove",
        color = Ink.muted, fontSize = 11.sp, modifier = Modifier.padding(vertical = 4.dp))
    selected.forEach { metric ->
        MetricRow(metric, true, selected.size > 1) { p.withMetricToggled(metric)?.let(save) }
    }
    Column {
        var open by remember { mutableStateOf<String?>(null) }
        hudMetricGroups.forEach { (group, metrics) ->
            val remaining = metrics.filterNot { it in selected }
            if (remaining.isNotEmpty()) {
                Text((if (group == open) "−  " else "+  ") + group, color = Ink.cyan, fontSize = 12.sp,
                    modifier = Modifier.fillMaxWidth().clickable { open = if (open == group) null else group }
                        .padding(vertical = 12.dp, horizontal = 6.dp))
                if (group == open) remaining.forEach { metric ->
                    MetricRow(metric, false, true) { if (full) swap = metric else p.withMetricToggled(metric)?.let(save) }
                }
            }
        }
    }
}

@Composable
private fun MetricRow(metric: HudMetric, active: Boolean, enabled: Boolean, click: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = click)
        .heightIn(min = 44.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(if (active) "✓" else "+", color = if (active) Ink.cyan else Ink.muted,
            modifier = Modifier.width(24.dp), fontSize = 15.sp)
        Text(metric.title, color = Ink.white, fontSize = 12.sp)
    }
}

@Composable
private fun Order(p: HudProfile, selected: List<HudMetric>, save: (HudProfile) -> Unit) {
    val rowHeight = 48.dp
    val pixels = with(LocalDensity.current) { rowHeight.toPx() }
    var source by remember(p) { mutableStateOf(-1) }
    var target by remember(p) { mutableStateOf(-1) }
    val currentSave by rememberUpdatedState(save)
    Text("Drag the handle or tap the arrows", color = Ink.muted, fontSize = 11.sp)
    selected.forEachIndexed { index, metric ->
        val highlight = index == target
        Row(Modifier.fillMaxWidth().height(rowHeight)
            .background(if (highlight) Ink.panel else Color.Transparent),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(44.dp).fillMaxHeight().pointerInput(p, pixels, metric) {
                var distance = 0f
                detectDragGestures(
                    onDragStart = { distance = 0f; source = index; target = index },
                    onDragCancel = { source = -1; target = -1 },
                    onDragEnd = {
                        if (target != index && target in selected.indices) currentSave(p.moveMetricTo(metric, target))
                        source = -1
                        target = -1
                    }
                ) { change, delta ->
                    change.consume()
                    distance += delta.y
                    target = (index + (distance / pixels).roundToInt()).coerceIn(selected.indices)
                }
            }.semantics { contentDescription = "Drag ${metric.title}" }, contentAlignment = Alignment.Center) {
                Text("≡", fontSize = 21.sp, color = if (source == index) Ink.cyan else Ink.muted)
            }
            Text(if (highlight && source in selected.indices) "→ ${selected[source].title}" else "${index + 1}  ${metric.title}",
                modifier = Modifier.weight(1f), color = if (highlight) Ink.cyan else Ink.white,
                fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            for (step in listOf(-1, 1)) {
                val enabled = index + step in selected.indices
                val direction = if (step < 0) "up" else "down"
                Box(Modifier.size(44.dp).clickable(enabled = enabled) { save(p.moveMetric(metric, step)) }
                    .semantics { contentDescription = "Move ${metric.title} $direction" },
                    contentAlignment = Alignment.Center) {
                    Text(if (step < 0) "↑" else "↓", color = if (enabled) Ink.white else Ink.line, fontSize = 18.sp)
                }
            }
        }
    }
}
