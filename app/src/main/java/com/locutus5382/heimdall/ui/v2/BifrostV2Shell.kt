package com.locutus5382.heimdall.ui.v2

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.collect
import com.locutus5382.heimdall.ui.navigation.BifrostAction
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
import androidx.compose.ui.composed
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.remember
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
    val background = Color(0xFF090E15)
    val rail = Color(0xFF0F1620)
    val panel = Color(0xFF101823)
    val raised = Color(0xFF1B2735)
    val border = Color(0xFF566F88)
    val divider = Color(0xFF34495E)
    val warning = Color(0xFFFF7A2F)
    val text = Color(0xFFF2F7FC)
    val muted = Color(0xFF94A7BE)
    val subtle = muted
    val electric = Color(0xFF3385FF)
    val cyan = Color(0xFF7CE4FF)
    val violet = Color(0xFFBAACFF)
    val yellow = Color(0xFFFFD044)
    val coral = Color(0xFFFF4D6D)
    val teal = Color(0xFF1DD3A7)
    val selection = Color(0xFF173D5E)
    val temperature = Color(0xFFC2AEFF)
    val runA = cyan
    val runB = Color(0xFFFFD044)
    val amber = runB
    val horizon = Brush.linearGradient(listOf(background, Color(0xFF0E1721), Color(0xFF0D151F), background))
    val surfaceGlow: Brush = Brush.linearGradient(listOf(raised, panel))
    val quietGlow: Brush = Brush.verticalGradient(listOf(panel, Color(0xFF111A25)))
}

internal fun controllerDestination(current: BifrostV2Destination, action: BifrostAction): BifrostV2Destination {
    val tabs = BifrostV2Destination.entries
    return when (action) {
        BifrostAction.PREVIOUS_TAB -> tabs[(current.ordinal + tabs.size - 1) % tabs.size]
        BifrostAction.NEXT_TAB -> tabs[(current.ordinal + 1) % tabs.size]
        BifrostAction.CONTEXT_BLADE -> BifrostV2Destination.RUNS
        else -> current
    }
}

@Composable
internal fun BifrostV2Shell(
    navigationKeys: SharedFlow<BifrostAction>? = null,
    tileRequest: android.content.Intent? = null,
    consumeTile: () -> Unit = {},
    content: @Composable (BifrostV2Destination, (BifrostV2Destination) -> Unit) -> Unit,
) {
    var selectedName by rememberSaveable { mutableStateOf(BifrostV2Destination.LIVE.name) }
    val destination = BifrostV2Destination.entries.firstOrNull { it.name == selectedName }
        ?: BifrostV2Destination.LIVE
    var studio by rememberSaveable { mutableStateOf(false) }
    val navigate: (BifrostV2Destination) -> Unit = {
        studio = false
        selectedName = it.name
    }
    LaunchedEffect(tileRequest) {
        val request = tileRequest ?: return@LaunchedEffect
        @Suppress("DEPRECATION")
        val component = runCatching {
            request.getParcelableExtra<android.content.ComponentName>(android.content.Intent.EXTRA_COMPONENT_NAME)
        }.getOrNull()
        navigate(BifrostV2Destination.LIVE)
        studio = component?.className == com.locutus5382.heimdall.ui.HeimdallHudTileService::class.java.name
        consumeTile()
    }
    LaunchedEffect(navigationKeys) {
        navigationKeys?.collect { action ->
            if (action == BifrostAction.HUD_BLADE) studio = !studio
            else {
                val current = BifrostV2Destination.entries.firstOrNull { it.name == selectedName }
                    ?: BifrostV2Destination.LIVE
                navigate(controllerDestination(current, action))
            }
        }
    }
    BackHandler(enabled = studio || destination != BifrostV2Destination.LIVE) {
        if (studio) studio = false else navigate(BifrostV2Destination.LIVE)
    }
    var collapsed by rememberSaveable { mutableStateOf(false) }
    val stateHolder = rememberSaveableStateHolder()
    val page: @Composable () -> Unit = {
        if (studio) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                HorizonAction(onClick = { studio = false }) { Text("Back to ${destination.label}") }
                V2ComposeHudStudio()
            }
        } else stateHolder.SaveableStateProvider(destination.name) {
            content(destination, navigate)
        }
    }
    BoxWithConstraints(
        Modifier.fillMaxSize().background(V2Palette.horizon).safeDrawingPadding()
    ) {
        val landscape = maxWidth >= 720.dp || (maxWidth > maxHeight && maxWidth >= 560.dp)
        val short = maxHeight < 420.dp
        if (landscape) {
            Row(Modifier.fillMaxSize()) {
                Column(
                    Modifier.width(if (collapsed) 52.dp else 72.dp).fillMaxHeight()
                        .background(V2Palette.rail)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 6.dp, vertical = if (short) 6.dp else 12.dp),
                    verticalArrangement = Arrangement.spacedBy(if (short) 3.dp else 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.width(if (short) 34.dp else 44.dp).height(if (short) 34.dp else 44.dp)
                            .horizonCard(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_heimdall_brand),
                            contentDescription = null,
                            modifier = Modifier.width(if (short) 30.dp else 36.dp).height(if (short) 30.dp else 36.dp),
                        )
                    }
                    BifrostV2Destination.entries.forEach { item ->
                        V2DestinationChip(item, selected = !studio && destination == item,
                            compact = true, short = short, iconsOnly = collapsed, onClick = { navigate(item) })
                    }
                    Box(Modifier.fillMaxWidth().height(48.dp).v2FocusOutline()
                        .clickable { collapsed = !collapsed }
                        .semantics { contentDescription = if (collapsed) "Expand navigation" else "Collapse navigation" },
                        contentAlignment = Alignment.Center) {
                        Text(if (collapsed) "›" else "‹", color = V2Palette.muted, fontSize = 23.sp)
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
                            V2DestinationChip(item, selected = !studio && destination == item,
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
    iconsOnly: Boolean = false,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val touch = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Box(
        Modifier.fillMaxWidth().heightIn(min = 44.dp)
            .then(pressFeedback(touch)).then(polarNavigation(selected))
            .then(if (focused) Modifier.border(2.dp, V2Palette.text, RoundedCornerShape(15.dp)) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .clickable(interactionSource = touch, indication = null, role = Role.Tab, onClick = onClick)
            .semantics {
                this.selected = selected
                contentDescription = "Navigate to " + tab.label
            }
            .padding(horizontal = 3.dp, vertical = if (short) 3.dp else 6.dp),
        contentAlignment = Alignment.Center
    ) {
        val ink = if (selected) V2Palette.text else V2Palette.muted
        Column(horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)) {
            V2NavGlyph(tab, if (selected) V2Palette.cyan else ink, if (short) 16 else 20)
            if (!iconsOnly) Text(tab.label, color = ink, fontSize = if (compact) 11.sp else 10.sp,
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

/** A visible non-color-only focus ring for custom D-pad targets. The
 * consuming clickable/selectable still owns focus and activation. */
internal fun Modifier.v2FocusOutline(): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    this.onFocusChanged { focused = it.isFocused }
        .border(if (focused) 2.dp else 0.dp,
            if (focused) V2Palette.text else Color.Transparent, RoundedCornerShape(8.dp))
}
