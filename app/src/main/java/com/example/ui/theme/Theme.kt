package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.FolioSettings

@Immutable
data class FolioTokens(
    val background: Color = FolioBlack,
    val surface: Color = FolioSurface,
    val surfaceElevated: Color = FolioSurfaceElevated,
    val accent: Color = FolioCream,
    val onAccent: Color = FolioOnCream,
    val accentGlow: Color = FolioCream.copy(alpha = 0.34f),
    val textPrimary: Color = FolioWhite,
    val textSecondary: Color = FolioWhite72,
    val textTertiary: Color = FolioWhite46,
    val glassFill: Color = FolioGlassFill,
    val glassFillStrong: Color = FolioGlassFillStrong,
    val glassBorder: Color = FolioGlassBorder,
    val glassBorderSubtle: Color = FolioGlassBorderSubtle,
    val cardRoundness: Dp = 28.dp,
    val noteSpacing: Int = 10,
    val animSpeed: Float = 1.0f,
    val fontFamily: FontFamily = InterFontFamily
) {
    fun durationMs(baseMs: Int): Int = (baseMs / animSpeed.coerceIn(0.5f, 2.0f)).toInt().coerceIn(80, 900)
}

val LocalFolioTokens = staticCompositionLocalOf { FolioTokens() }

@Composable
fun FolioTheme(
    settings: FolioSettings = FolioSettings(),
    content: @Composable () -> Unit
) {
    val accent = remember(settings.themeAccentHex) {
        parseHexColor(settings.themeAccentHex, FolioCream)
    }
    val background = remember(settings.themeBgHex) {
        parseHexColor(settings.themeBgHex, FolioBlack)
    }
    val onAccent = remember(accent) { contrastForegroundFor(accent) }
    val fontFamily = remember(settings.fontKey, settings.customFontPath) {
        resolveFolioFontFamily(settings.fontKey, settings.customFontPath)
    }
    val typography = remember(fontFamily) { buildFolioTypography(fontFamily) }

    val tokens = remember(accent, background, onAccent, settings.cardRoundness, settings.noteSpacing, settings.animSpeed, fontFamily) {
        FolioTokens(
            background = background,
            surface = FolioSurface,
            surfaceElevated = FolioSurfaceElevated,
            accent = accent,
            onAccent = onAccent,
            accentGlow = accent.copy(alpha = 0.34f),
            cardRoundness = settings.cardRoundness.coerceIn(10, 36).dp,
            noteSpacing = settings.noteSpacing.coerceIn(0, 24),
            animSpeed = settings.animSpeed.coerceIn(0.5f, 2.0f),
            fontFamily = fontFamily
        )
    }

    val colorScheme = remember(accent, onAccent, background) {
        darkColorScheme(
            primary = accent,
            onPrimary = onAccent,
            primaryContainer = accent.copy(alpha = 0.16f),
            onPrimaryContainer = accent,
            secondary = FolioWhite72,
            onSecondary = FolioBlack,
            background = background,
            onBackground = FolioWhite,
            surface = FolioSurface,
            onSurface = FolioWhite,
            surfaceVariant = FolioSurfaceElevated,
            onSurfaceVariant = FolioWhite72,
            outline = FolioGlassBorder,
            error = FolioDanger,
            onError = FolioWhite
        )
    }

    CompositionLocalProvider(LocalFolioTokens provides tokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content
        )
    }
}
