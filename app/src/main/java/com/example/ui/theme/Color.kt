package com.example.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Dark Cyber Pitch Palette
val PitchObsidian = Color(0xFF0A0F14)
val CarbonSurface = Color(0xFF131B24)
val CarbonElevated = Color(0xFF192430)
val CarbonHighlight = Color(0xFF213040)
val BorderSubtle = Color(0xFF1E3244)

val TurfEmerald = Color(0xFF00E676)
val TurfEmeraldContainer = Color(0xFF0A3623)
val TacticalCyan = Color(0xFF00B0FF)
val TacticalCyanContainer = Color(0xFF072E44)
val AmberGold = Color(0xFFFFB300)
val AmberGoldContainer = Color(0xFF3E2D08)
val LiveCrimson = Color(0xFFFF4D5A)
val LiveCrimsonContainer = Color(0xFF471219)

val PitchTurfDark = Color(0xFF0D2B1D)
val PitchTurfLight = Color(0xFF123625)
val PitchLineWhite = Color(0x66E6F2EC)

val TextPrimary = Color(0xFFF2F6FA)
val TextSecondary = Color(0xFF9EB0C2)
val TextMuted = Color(0xFF6B7E91)

fun cyberPitchBorderBrush(alpha: Float = 0.52f): Brush = Brush.linearGradient(
    colors = listOf(
        TurfEmerald.copy(alpha = alpha),
        TacticalCyan.copy(alpha = alpha)
    )
)
