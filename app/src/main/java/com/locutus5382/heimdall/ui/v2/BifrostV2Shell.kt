package com.locutus5382.heimdall.ui.v2

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import com.locutus5382.heimdall.R
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** New product-layer navigation: no blades, no nested session accordion. */
internal enum class BifrostV2Destination(val label: String, val short: String) {
    LIVE("Live", "LIVE"),
    ANALYZE("Analyze", "DUKO"),
    RUNS("Runs", "RUNS"),
    COMPARE("Compare", "A/B"),
    TOOLS("Tools", "TOOLS")
}

internal object V2Palette {
    // Charcoal instrument-panel design; Heimdall cyan and amber remain the
    // only prominent accent colors. The references inform composition, not
    // a change to yellow/green branding or excessive glowing panels.
    val background = Color(0xFF081219)
    val rail = Color(0xFF0B171F)
    val panel = Color(0xFF101E27)
    val raised = Color(0xFF19303A)
    val border = Color(0xFF314A57)
    val divider = Color(0xFF2A3F4A)
    val text = Color(0xFFF5F7FA)
    val muted = Color(0xFFA2ADBB)
    val subtle = Color(0xFF9BAAB8)
    val cyan = Color(0xFF66D5ED)
    val amber = Color(0xFFF1B262)
    val violet = Color(0xFFBD9BFF)
    val coral = Color(0xFFFF7382)
    val teal = Color(0xFF55CDB8)

    val surfaceGlow: Brush = Brush.linearGradient(
        listOf(Color(0xFF1B323F), Color(0xFF14232D), panel)
    )
    val quietGlow: Brush = Brush.linearGradient(
        listOf(Color(0xFF14242D), Color(0xFF101C24), Color(0xFF0D181F))
    )
}

@Composable
internal fun BifrostV2Shell(
    content: @Composable (BifrostV2Destination, (BifrostV2Destination) -> Unit) -> Unit,
) {
    var selectedName by rememberSaveable { mutableStateOf(BifrostV2Destination.LIVE.name) }
    val destination = BifrostV2Destination.entries.firstOrNull { it.name == selectedName }
        ?: BifrostV2Destination.LIVE
    val navigate: (BifrostV2Destination) -> Unit = { selectedName = it.name }
    BackHandler(enabled = destination != BifrostV2Destination.LIVE) {
        navigate(BifrostV2Destination.LIVE)
    }
    val stateHolder = rememberSaveableStateHolder()
    val page: @Composable () -> Unit = {
        stateHolder.SaveableStateProvider(destination.name) {
            content(destination, navigate)
        }
    }
    BoxWithConstraints(
        Modifier.fillMaxSize().background(V2Palette.background).safeDrawingPadding()
    ) {
        val landscape = maxWidth >= 720.dp || (maxWidth > maxHeight && maxWidth >= 560.dp)
        val short = maxHeight < 420.dp
        if (landscape) {
            Row(Modifier.fillMaxSize()) {
                Column(
                    Modifier.width(84.dp).fillMaxHeight()
                        .background(V2Palette.rail)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 6.dp, vertical = if (short) 6.dp else 12.dp),
                    verticalArrangement = Arrangement.spacedBy(if (short) 3.dp else 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.width(if (short) 34.dp else 44.dp).height(if (short) 34.dp else 44.dp)
                            .background(V2Palette.surfaceGlow, RoundedCornerShape(14.dp))
                            .border(1.dp, V2Palette.border, RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_heimdall_brand),
                            contentDescription = null,
                            modifier = Modifier.width(if (short) 30.dp else 36.dp).height(if (short) 30.dp else 36.dp),
                        )
                    }
                    if (!short) Text("HEIMDALL", color = V2Palette.muted, fontSize = 9.sp,
                        letterSpacing = 0.8.sp,
                        modifier = Modifier.padding(bottom = 7.dp))
                    BifrostV2Destination.entries.forEach { item ->
                        V2DestinationChip(item, selected = destination == item,
                            compact = true, short = short, onClick = { navigate(item) })
                    }
                }
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    page()
                }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().background(V2Palette.panel)
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_heimdall_brand),
                        contentDescription = null,
                        modifier = Modifier.width(30.dp).height(30.dp).padding(end = 4.dp),
                    )
                    Text("HEIMDALL", color = V2Palette.cyan, fontSize = 17.sp,
                        fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
                    Text("  /  OBSERVE", color = V2Palette.muted, fontSize = 10.sp)
                }
                Box(Modifier.weight(1f)) { page() }
                Row(Modifier.fillMaxWidth().background(V2Palette.panel)
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    BifrostV2Destination.entries.forEach { item ->
                        Box(Modifier.weight(1f)) {
                            V2DestinationChip(item, selected = destination == item,
                                compact = false, short = false, onClick = { navigate(item) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun V2DestinationChip(
    tab: BifrostV2Destination,
    selected: Boolean,
    compact: Boolean,
    short: Boolean,
    onClick: () -> Unit,
) {
    Box(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .background(if (selected) V2Palette.raised else Color.Transparent,
                RoundedCornerShape(11.dp))
            .border(1.dp, if (selected) V2Palette.border else Color.Transparent,
                RoundedCornerShape(11.dp))
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics {
                this.selected = selected
                contentDescription = "Navigate to " + tab.label
            }
            .padding(horizontal = 3.dp, vertical = if (short) 3.dp else 6.dp),
        contentAlignment = Alignment.Center
    ) {
        val ink = if (selected) V2Palette.cyan else V2Palette.muted
        Column(horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)) {
            V2NavGlyph(tab, ink, if (short) 16 else 20)
            Text(tab.label, color = ink, fontSize = if (compact) 11.sp else 10.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1)
        }
    }
}

/** Original lightweight line glyphs; no icon font or third-party assets. */
@Composable
private fun V2NavGlyph(tab: BifrostV2Destination, ink: Color, dimension: Int) {
    Canvas(Modifier.width(dimension.dp).height(dimension.dp)) {
        fun p(x: Float, y: Float) = Offset(size.width * x, size.height * y)
        fun line(x: Float, y: Float, a: Float, b: Float) =
            drawLine(ink, p(x,y), p(a,b), strokeWidth = 1.65.dp.toPx(), cap = StrokeCap.Round)
        when(tab) {
            BifrostV2Destination.LIVE -> {
                line(.05f,.52f,.25f,.52f); line(.25f,.52f,.38f,.18f)
                line(.38f,.18f,.57f,.82f); line(.57f,.82f,.7f,.42f); line(.7f,.42f,.95f,.42f)
            }
            BifrostV2Destination.ANALYZE -> {
                line(.12f,.1f,.12f,.88f); line(.12f,.88f,.94f,.88f)
                line(.25f,.69f,.44f,.42f); line(.44f,.42f,.62f,.56f); line(.62f,.56f,.91f,.16f)
            }
            BifrostV2Destination.RUNS -> {
                for (i in 0..2) {
                    val y=.22f+i*.28f
                    drawCircle(ink, radius=1.5.dp.toPx(), center=p(.12f,y))
                    line(.3f,y,.9f,y)
                }
            }
            BifrostV2Destination.COMPARE -> {
                line(.12f,.87f,.88f,.87f)
                for ((x,h) in listOf(.2f to .45f,.43f to .72f,.66f to .57f))
                    drawRect(ink, topLeft=p(x,.87f-h), size=Size(size.width*.14f,size.height*h))
            }
            BifrostV2Destination.TOOLS -> {
                for (i in 0..2) {
                    val y=.18f+i*.32f
                    line(.08f,y,.92f,y)
                    drawCircle(V2Palette.rail, radius=3.dp.toPx(), center=p(if(i==1) .65f else .35f,y))
                    drawCircle(ink, radius=3.dp.toPx(), center=p(if(i==1) .65f else .35f,y),
                        style=Stroke(1.3.dp.toPx()))
                }
            }
        }
    }
}
