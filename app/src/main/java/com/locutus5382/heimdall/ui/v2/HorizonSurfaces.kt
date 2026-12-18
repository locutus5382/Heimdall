package com.locutus5382.heimdall.ui.v2

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.interaction.PressInteraction
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterIsInstance
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val cardShape = RoundedCornerShape(15.dp)
private val pillShape = RoundedCornerShape(50)

internal fun Modifier.horizonCard(tint: Color? = null, raised: Boolean = false): Modifier {
    val top = if (raised) Color(0xFF203047) else Color(0xFF151F2C)
    val light = tint?.let { lerp(top, it, if (raised) .24f else .065f) } ?: top
    return shadow(if (raised) 3.dp else 0.dp, cardShape, clip = false)
        .background(Brush.verticalGradient(0f to lerp(light, Color.White, .025f), .025f to light,
            1f to if (raised) V2Palette.raised else V2Palette.panel), cardShape)
}

@Composable
internal fun pressFeedback(source: MutableInteractionSource): Modifier {
    val factor = remember(source) { Animatable(1f) }
    LaunchedEffect(source) {
        source.interactions.filterIsInstance<PressInteraction>().collectLatest { event ->
            when (event) {
                is PressInteraction.Press -> factor.animateTo(.96f, tween(70))
                is PressInteraction.Release -> {
                    // A very short tap may start and finish in the same display frame.
                    if (factor.value > .978f) factor.animateTo(.978f, tween(45))
                    factor.animateTo(1f, tween(165))
                }
                is PressInteraction.Cancel -> factor.animateTo(1f, tween(90))
                else -> Unit
            }
        }
    }
    return Modifier.graphicsLayer {
        scaleX = factor.value
        scaleY = factor.value
    }
}

@Composable
private fun HorizonPill(modifier: Modifier, selected: Boolean, enabled: Boolean,
    source: MutableInteractionSource, interaction: Modifier, content: @Composable RowScope.() -> Unit) {
    val held by source.collectIsPressedAsState()
    val ink by animateColorAsState(if (selected) V2Palette.cyan else V2Palette.text, tween(150), label = "Ink")
    val fill by animateColorAsState(when {
        held -> V2Palette.electric.copy(alpha = .44f)
        selected -> V2Palette.selection
        else -> Color.White.copy(alpha = .065f)
    }, tween(if (held) 65 else 175), label = "Pill")
    Row(modifier.then(pressFeedback(source)).heightIn(min = 40.dp).alpha(if (enabled) 1f else .48f)
        .clip(pillShape).background(fill)
        .v2FocusOutline().then(interaction).padding(horizontal = 11.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        CompositionLocalProvider(LocalContentColor provides ink) {
            ProvideTextStyle(TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontFeatureSettings = "tnum",
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)) { content() }
        }
    }
}

@Composable
internal fun HorizonAction(onClick: () -> Unit, modifier: Modifier = Modifier,
    enabled: Boolean = true, content: @Composable RowScope.() -> Unit) {
    val source = remember { MutableInteractionSource() }
    HorizonPill(modifier, false, enabled, source, Modifier.clickable(interactionSource = source, indication = null, enabled = enabled,
        role = Role.Button, onClick = onClick), content)
}

@Composable
internal fun HorizonChoice(selected: Boolean, onClick: () -> Unit, label: @Composable () -> Unit,
    modifier: Modifier = Modifier, enabled: Boolean = true) {
    val source = remember { MutableInteractionSource() }
    HorizonPill(modifier, selected, enabled, source, Modifier.selectable(interactionSource = source, indication = null, selected = selected,
        enabled = enabled, role = Role.Tab, onClick = onClick)) { label() }
}
