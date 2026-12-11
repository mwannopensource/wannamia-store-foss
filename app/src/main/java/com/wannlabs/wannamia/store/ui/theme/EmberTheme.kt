package com.wannlabs.wannamia.store.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object WannamiaColors {
    val Bg = Color(0xFF0E0F13)
    val Surface = Color(0xFF171519)
    val SurfaceWarm = Color(0xFF1F1713)
    val Amber = Color(0xFFFFA54C)
    val Orange = Color(0xFFFF7A3D)
    val Coral = Color(0xFFE8513A)
    val Emerald = Color(0xFF34D399)
    val TextPrimary = Color(0xFFF8F5F2)
    val TextSecondary = Color(0xFFA1A1AA)
    val Border = Color(0x22FFFFFF)
}

private val DarkColors = darkColorScheme(
    primary = WannamiaColors.Orange,
    onPrimary = Color.White,
    secondary = WannamiaColors.Amber,
    onSecondary = Color.Black,
    background = WannamiaColors.Bg,
    onBackground = WannamiaColors.TextPrimary,
    surface = WannamiaColors.Surface,
    onSurface = WannamiaColors.TextPrimary,
    surfaceVariant = WannamiaColors.SurfaceWarm,
    onSurfaceVariant = WannamiaColors.TextSecondary
)

@Composable
fun WannamiaStoreTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = DarkColors, content = content)
}
