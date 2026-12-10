package com.example.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Dark Cyber Pitch 2.0 Palette (Sofascore Pro / Apple Sports Glassmorphism)
val PitchObsidian = Color(0xFF090C10)
val CarbonSurface = Color(0xFF12171F)
val GlassSurface = Color(0xDE12171F)
val CarbonElevated = Color(0xFF171E28)
val CarbonHighlight = Color(0xFF1F2A38)
val BorderSubtle = Color(0xFF233244)
val GlassLuminousEdge = Color(0x2BFFFFFF)

val TurfEmerald = Color(0xFF00E676)
val TurfEmeraldContainer = Color(0xFF0A3623)
val TacticalCyan = Color(0xFF00B0FF)
val TacticalCyanContainer = Color(0xFF072E44)
val AmberGold = Color(0xFFFFB300)
val AmberGoldContainer = Color(0xFF3E2D08)
val LiveCrimson = Color(0xFFFF4D5A)
val LiveCrimsonContainer = Color(0xFF471219)

val PitchTurfDark = Color(0xFF0B2418)
val PitchTurfLight = Color(0xFF103121)
val PitchLineWhite = Color(0x66E6F2EC)

val TextPrimary = Color(0xFFF4F7FB)
val TextSecondary = Color(0xFF9FB1C4)
val TextMuted = Color(0xFF6B7E91)

fun cyberPitchBorderBrush(alpha: Float = 0.52f): Brush = Brush.linearGradient(
    colors = listOf(
        Color.White.copy(alpha = (alpha * 0.34f).coerceIn(0.08f, 0.28f)),
        TurfEmerald.copy(alpha = alpha),
        TacticalCyan.copy(alpha = alpha)
    )
)

fun glassCardBorderBrush(accent: Color? = null, alpha: Float = 0.42f): Brush = Brush.linearGradient(
    colors = if (accent != null) {
        listOf(
            Color.White.copy(alpha = 0.18f),
            accent.copy(alpha = alpha),
            TacticalCyan.copy(alpha = (alpha * 0.45f).coerceAtLeast(0.14f))
        )
    } else {
        listOf(
            Color.White.copy(alpha = 0.18f),
            TacticalCyan.copy(alpha = 0.26f),
            TurfEmerald.copy(alpha = 0.22f)
        )
    }
)

fun glassSurfaceBrush(topHighlightAlpha: Float = 0.06f): Brush = Brush.verticalGradient(
    colors = listOf(
        Color.White.copy(alpha = topHighlightAlpha),
        Color(0x0012171F)
    )
)

