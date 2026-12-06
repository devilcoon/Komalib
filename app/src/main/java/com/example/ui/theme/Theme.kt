package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.dp
import com.example.data.model.RetroPalette

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(0.dp),
    small = RoundedCornerShape(0.dp),
    medium = RoundedCornerShape(0.dp),
    large = RoundedCornerShape(0.dp),
    extraLarge = RoundedCornerShape(0.dp)
)

@Composable
fun KomaLibTheme(
    retroPalette: RetroPalette = RetroPalette.TERMINAL,
    content: @Composable () -> Unit
) {
    val paletteColors = retroPalette.toColors()

    val colorScheme = darkColorScheme(
        primary = paletteColors.accent,
        onPrimary = paletteColors.onAccent,
        primaryContainer = paletteColors.surfaceElevated,
        onPrimaryContainer = paletteColors.textPrimary,
        secondary = paletteColors.secondaryAccent,
        onSecondary = paletteColors.onAccent,
        secondaryContainer = paletteColors.surfaceElevated,
        onSecondaryContainer = paletteColors.textPrimary,
        tertiary = paletteColors.success,
        onTertiary = paletteColors.onAccent,
        background = paletteColors.background,
        onBackground = paletteColors.textPrimary,
        surface = paletteColors.surface,
        onSurface = paletteColors.textPrimary,
        surfaceVariant = paletteColors.surfaceElevated,
        onSurfaceVariant = paletteColors.textSecondary,
        surfaceContainerLowest = paletteColors.background,
        surfaceContainerLow = paletteColors.surface,
        surfaceContainer = paletteColors.surface,
        surfaceContainerHigh = paletteColors.surfaceElevated,
        surfaceContainerHighest = paletteColors.surfaceElevated,
        outline = paletteColors.border,
        outlineVariant = paletteColors.textSecondary,
        error = paletteColors.error,
        onError = paletteColors.onAccent
    )

    CompositionLocalProvider(LocalRetroPalette provides paletteColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
