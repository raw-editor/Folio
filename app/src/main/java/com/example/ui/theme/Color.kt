package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

val FolioBlack = Color(0xFF000000)
val FolioSurface = Color(0xFF0C0C0F)
val FolioSurfaceElevated = Color(0xFF141419)
val FolioCream = Color(0xFFEDE8D0)
val FolioOnCream = Color(0xFF09090B)
val FolioWhite = Color(0xFFFFFFFF)
val FolioWhite72 = Color(0xB8FFFFFF)
val FolioWhite46 = Color(0x75FFFFFF)
val FolioGlassFill = Color(0x14FFFFFF)       // ~8% white
val FolioGlassFillStrong = Color(0x1FFFFFFF) // ~12% white
val FolioGlassBorder = Color(0x29FFFFFF)     // ~16% white
val FolioGlassBorderSubtle = Color(0x1FFFFFFF)
val FolioDanger = Color(0xFFFF5C5C)
val FolioDangerBg = Color(0x28FF4D4D)

fun parseHexColor(hex: String, fallback: Color): Color {
    return runCatching {
        val cleaned = hex.trim().removePrefix("#")
        val value = when (cleaned.length) {
            6 -> 0xFF000000L or cleaned.toLong(16)
            8 -> cleaned.toLong(16)
            else -> return fallback
        }
        Color(value)
    }.getOrDefault(fallback)
}

fun contrastForegroundFor(accent: Color): Color {
    return if (accent.luminance() > 0.45f) FolioOnCream else FolioWhite
}
