package com.lector.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Teal = Color(0xFF1F5F5B)
private val TealDark = Color(0xFF174744)
private val Cream = Color(0xFFF6F3EC)
private val Ink = Color(0xFF1E1C19)
private val Muted = Color(0xFF5E584F)
private val Line = Color(0xFFE6E0D4)
private val CardLight = Color(0xFFFFFFFF)

private val LightColors = lightColorScheme(
    primary = Teal,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE1EFEC),
    onPrimaryContainer = TealDark,
    secondary = Muted,
    background = Cream,
    onBackground = Ink,
    surface = CardLight,
    onSurface = Ink,
    surfaceVariant = Color(0xFFECE7DC),
    onSurfaceVariant = Muted,
    outline = Line,
    error = Color(0xFFB3261E),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8FD4CD),
    onPrimary = Color(0xFF00201D),
    primaryContainer = Color(0xFF2B4644),
    onPrimaryContainer = Color(0xFFCDEFEA),
    secondary = Color(0xFFB7B0A4),
    background = Color(0xFF171614),
    onBackground = Color(0xFFE6E0D4),
    surface = Color(0xFF201E1B),
    onSurface = Color(0xFFE6E0D4),
    surfaceVariant = Color(0xFF2A2723),
    onSurfaceVariant = Color(0xFFB7B0A4),
    outline = Color(0xFF3A352F),
    error = Color(0xFFF2B8B5),
)

@Composable
fun LectorTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = LectorTypography,
        content = content,
    )
}
