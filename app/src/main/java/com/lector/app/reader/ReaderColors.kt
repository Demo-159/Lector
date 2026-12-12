package com.lector.app.reader

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import com.lector.app.data.ReaderFont
import com.lector.app.data.ReaderTheme

data class ReaderPalette(val bg: Color, val ink: Color, val bar: Color, val faint: Color)

fun paletteFor(theme: ReaderTheme): ReaderPalette = when (theme) {
    ReaderTheme.CLARO -> ReaderPalette(Color(0xFFFFFFFF), Color(0xFF1E1C19), Color(0xFFF4F3F0), Color(0x14000000))
    ReaderTheme.SEPIA -> ReaderPalette(Color(0xFFF4ECD8), Color(0xFF4A3B2A), Color(0xFFEADFC6), Color(0x1A4A3B2A))
    ReaderTheme.OSCURO -> ReaderPalette(Color(0xFF23211E), Color(0xFFD8D1C4), Color(0xFF2E2B27), Color(0x1AFFFFFF))
    ReaderTheme.NEGRO -> ReaderPalette(Color(0xFF000000), Color(0xFFB8B2A7), Color(0xFF141414), Color(0x14FFFFFF))
}

fun fontFamilyFor(font: ReaderFont): FontFamily = when (font) {
    ReaderFont.CLASICA -> FontFamily.Serif
    ReaderFont.MODERNA -> FontFamily.SansSerif
    ReaderFont.LEGIBLE -> FontFamily.Default
}

val WarmOverlay = Color(0x24FF8C00)
val Accent = Color(0xFF2A8C85)
