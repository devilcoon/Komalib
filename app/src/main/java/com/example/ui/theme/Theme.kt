package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.model.AppThemeMode

private val DarkColorScheme = darkColorScheme(
    primary = CrimsonPrimary,
    onPrimary = CrimsonOnPrimary,
    primaryContainer = CrimsonContainer,
    onPrimaryContainer = CrimsonOnContainer,
    secondary = SlateSecondary,
    onSecondary = InkBlack,
    secondaryContainer = SlateContainer,
    onSecondaryContainer = SlateOnContainer,
    tertiary = EmeraldTertiary,
    onTertiary = InkBlack,
    tertiaryContainer = EmeraldContainer,
    onTertiaryContainer = EmeraldOnContainer,
    background = InkBlack,
    onBackground = Color(0xFFF3F4F6),
    surface = InkSurface,
    onSurface = Color(0xFFF3F4F6),
    surfaceVariant = InkSurfaceElevated,
    onSurfaceVariant = Color(0xFF9CA3AF),
    surfaceContainerLowest = InkBlack,
    surfaceContainerLow = InkSurface,
    surfaceContainer = InkSurfaceElevated,
    surfaceContainerHigh = InkSurfaceHighest,
    outline = InkOutline,
    outlineVariant = Color(0xFF242834)
)

private val LightColorScheme = lightColorScheme(
    primary = CrimsonLightPrimary,
    onPrimary = Color.White,
    primaryContainer = CrimsonLightContainer,
    onPrimaryContainer = CrimsonLightOnContainer,
    secondary = InkLightMuted,
    onSecondary = Color.White,
    secondaryContainer = PaperLightSurfaceLow,
    onSecondaryContainer = InkLightText,
    tertiary = Color(0xFF059669),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD1FAE5),
    onTertiaryContainer = Color(0xFF064E3B),
    background = PaperLightBg,
    onBackground = InkLightText,
    surface = PaperLightSurface,
    onSurface = InkLightText,
    surfaceVariant = PaperLightSurfaceLow,
    onSurfaceVariant = InkLightMuted,
    surfaceContainerLowest = PaperLightSurface,
    surfaceContainerLow = PaperLightSurfaceLow,
    surfaceContainer = PaperLightSurfaceHigh,
    surfaceContainerHigh = Color(0xFFDCD6CB),
    outline = PaperLightOutline,
    outlineVariant = Color(0xFFE5E0D7)
)

val AppShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

@Composable
fun KomaLibTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val colorScheme = if (isDark) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = AppShapes,
        content = content
    )
}
