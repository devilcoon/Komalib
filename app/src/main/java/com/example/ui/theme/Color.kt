package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.example.data.model.RetroPalette

@Immutable
data class RetroPaletteColors(
    val palette: RetroPalette,
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val secondaryAccent: Color,
    val border: Color,
    val hardShadow: Color,
    val shelfPlank: Color,
    val shelfEdge: Color,
    val success: Color,
    val error: Color,
    val onAccent: Color,
    val cartridgePinGold: Color,
    val cartridgePinCopper: Color
)

val TerminalPaletteColors = RetroPaletteColors(
    palette = RetroPalette.TERMINAL,
    background = Color(0xFF0A0F0A),
    surface = Color(0xFF101910),
    surfaceElevated = Color(0xFF172617),
    textPrimary = Color(0xFF33FF66),
    textSecondary = Color(0xFF21AD46),
    accent = Color(0xFFFFB000),
    secondaryAccent = Color(0xFF33FF66),
    border = Color(0xFF33FF66),
    hardShadow = Color(0xFF030603),
    shelfPlank = Color(0xFF1D301D),
    shelfEdge = Color(0xFF2B4B2B),
    success = Color(0xFF33FF66),
    error = Color(0xFFFF4D4D),
    onAccent = Color(0xFF0A0F0A),
    cartridgePinGold = Color(0xFFFFB000),
    cartridgePinCopper = Color(0xFFD97706)
)

val AmberPaletteColors = RetroPaletteColors(
    palette = RetroPalette.AMBER,
    background = Color(0xFF120C00),
    surface = Color(0xFF1D1300),
    surfaceElevated = Color(0xFF2B1C00),
    textPrimary = Color(0xFFFFB000),
    textSecondary = Color(0xFFB57A00),
    accent = Color(0xFFFF5A1F),
    secondaryAccent = Color(0xFFFFD05A),
    border = Color(0xFFFFB000),
    hardShadow = Color(0xFF050300),
    shelfPlank = Color(0xFF332200),
    shelfEdge = Color(0xFF523700),
    success = Color(0xFFFFD05A),
    error = Color(0xFFFF453A),
    onAccent = Color(0xFF120C00),
    cartridgePinGold = Color(0xFFFFD05A),
    cartridgePinCopper = Color(0xFFFF5A1F)
)

val GameBoyPaletteColors = RetroPaletteColors(
    palette = RetroPalette.GAME_BOY,
    background = Color(0xFF0F380F),
    surface = Color(0xFF1A471A),
    surfaceElevated = Color(0xFF306230),
    textPrimary = Color(0xFF9BBC0F),
    textSecondary = Color(0xFF8BAC0F),
    accent = Color(0xFF9BBC0F),
    secondaryAccent = Color(0xFF8BAC0F),
    border = Color(0xFF8BAC0F),
    hardShadow = Color(0xFF061B06),
    shelfPlank = Color(0xFF306230),
    shelfEdge = Color(0xFF8BAC0F),
    success = Color(0xFF9BBC0F),
    error = Color(0xFFE06D53),
    onAccent = Color(0xFF0F380F),
    cartridgePinGold = Color(0xFF9BBC0F),
    cartridgePinCopper = Color(0xFF8BAC0F)
)

val NesPaletteColors = RetroPaletteColors(
    palette = RetroPalette.NES,
    background = Color(0xFF101018),
    surface = Color(0xFF181826),
    surfaceElevated = Color(0xFF232336),
    textPrimary = Color(0xFFFCFCFC),
    textSecondary = Color(0xFF9E9EB8),
    accent = Color(0xFFD82800),
    secondaryAccent = Color(0xFF0058F8),
    border = Color(0xFFFCFCFC),
    hardShadow = Color(0xFF000000),
    shelfPlank = Color(0xFF24243B),
    shelfEdge = Color(0xFF0058F8),
    success = Color(0xFF3CBCFC),
    error = Color(0xFFD82800),
    onAccent = Color(0xFFFCFCFC),
    cartridgePinGold = Color(0xFFF8B800),
    cartridgePinCopper = Color(0xFFD82800)
)

fun RetroPalette.toColors(): RetroPaletteColors = when (this) {
    RetroPalette.TERMINAL -> TerminalPaletteColors
    RetroPalette.AMBER -> AmberPaletteColors
    RetroPalette.GAME_BOY -> GameBoyPaletteColors
    RetroPalette.NES -> NesPaletteColors
}

val LocalRetroPalette = staticCompositionLocalOf { TerminalPaletteColors }

// Reading status accent colors (retro pixel variants)
val StatusReadingColor = Color(0xFF33FF66)
val StatusCompletedColor = Color(0xFF3CBCFC)
val StatusPlannedColor = Color(0xFFFFB000)
val StatusDroppedColor = Color(0xFFFF4D4D)
