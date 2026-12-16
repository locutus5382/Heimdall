package com.locutus5382.heimdall.ui.v2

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
private fun HorizonPill(modifier: Modifier, selected: Boolean, enabled: Boolean,
    interaction: Modifier, content: @Composable RowScope.() -> Unit) {
    val ink = if (selected) V2Palette.cyan else V2Palette.text
    Row(modifier.heightIn(min = 36.dp).alpha(if (enabled) 1f else .48f)
        .clip(pillShape).background(if (selected) V2Palette.selection else Color.White.copy(alpha = .065f))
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
    HorizonPill(modifier, false, enabled, Modifier.clickable(enabled = enabled,
        role = Role.Button, onClick = onClick), content)
}

@Composable
internal fun HorizonChoice(selected: Boolean, onClick: () -> Unit, label: @Composable () -> Unit,
    modifier: Modifier = Modifier, enabled: Boolean = true) {
    HorizonPill(modifier, selected, enabled, Modifier.selectable(selected = selected,
        enabled = enabled, role = Role.Tab, onClick = onClick)) { label() }
}
