package com.locutus5382.heimdall.ui.v2

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

/** New theme, independent of the rejected Bifrost V1 palette. */
private val scheme = darkColorScheme(
    primary = V2Palette.cyan,
    onPrimary = V2Palette.background,
    secondary = V2Palette.violet,
    tertiary = V2Palette.amber,
    onTertiary = V2Palette.background,
    primaryContainer = V2Palette.raised,
    onPrimaryContainer = V2Palette.text,
    secondaryContainer = V2Palette.selection,
    onSecondaryContainer = V2Palette.text,
    tertiaryContainer = V2Palette.raised,
    onTertiaryContainer = V2Palette.yellow,
    surfaceTint = V2Palette.background,
    outlineVariant = V2Palette.divider,
    onSecondary = V2Palette.background,
    background = V2Palette.background,
    onBackground = V2Palette.text,
    surface = V2Palette.panel,
    onSurface = V2Palette.text,
    surfaceVariant = V2Palette.raised,
    onSurfaceVariant = V2Palette.muted,
    outline = V2Palette.border,
    error = V2Palette.coral,
    onError = V2Palette.background,
)

@Composable
internal fun BifrostV2Theme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, shapes = Shapes(
        extraSmall = RoundedCornerShape(6.dp), small = RoundedCornerShape(8.dp),
        medium = RoundedCornerShape(12.dp), large = RoundedCornerShape(16.dp),
        extraLarge = RoundedCornerShape(20.dp)),
        typography = Typography(
            labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp),
            bodyMedium = TextStyle(fontSize = 13.sp, lineHeight = 19.sp),
            bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp)),
        content = content)
}
