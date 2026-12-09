package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.EventKind
import com.example.data.LineupPlayer
import com.example.data.MatchEvent
import com.example.data.TeamLineup
import com.example.data.TeamSummary
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.LiveCrimson
import com.example.ui.theme.PitchObsidian
import com.example.ui.theme.TacticalCyan
import com.example.ui.theme.TurfEmerald
import com.example.ui.theme.TurfEmeraldContainer
import com.example.ui.theme.cyberPitchBorderBrush
import kotlin.math.roundToInt

private enum class PitchViewMode {
    BOTH,
    HOME,
    AWAY
}

private data class PositionedPlayer(
    val player: LineupPlayer,
    val isHome: Boolean,
    val xFraction: Float, // 0f..1f left to right
    val yFraction: Float, // 0f..1f top to bottom
    val accent: Color,
    val goals: Int,
    val yellowCards: Int,
    val redCards: Int,
    val subbedOut: Boolean
)

@Composable
fun TacticalLineupPitchSection(
    homeLineup: TeamLineup?,
    awayLineup: TeamLineup?,
    homeTeam: TeamSummary,
    awayTeam: TeamSummary,
    events: List<MatchEvent>,
    modifier: Modifier = Modifier
) {
    val homeStarters = remember(homeLineup) { homeLineup?.players?.filter { it.isStarter }.orEmpty() }
    val awayStarters = remember(awayLineup) { awayLineup?.players?.filter { it.isStarter }.orEmpty() }
    if (homeStarters.isEmpty() && awayStarters.isEmpty()) return

    val canShowBoth = homeStarters.isNotEmpty() && awayStarters.isNotEmpty()
    var viewModeIdx by remember(homeLineup?.teamId, awayLineup?.teamId) {
        mutableIntStateOf(
            when {
                canShowBoth -> 0
                homeStarters.isNotEmpty() -> 1
                else -> 2
            }
        )
    }
    val viewMode = when (viewModeIdx) {
        1 -> PitchViewMode.HOME
        2 -> PitchViewMode.AWAY
        else -> if (canShowBoth) PitchViewMode.BOTH else if (homeStarters.isNotEmpty()) PitchViewMode.HOME else PitchViewMode.AWAY
    }

    var selectedPlayer by remember(viewMode, homeLineup, awayLineup) {
        mutableStateOf<PositionedPlayer?>(null)
    }

    val homeEvents = remember(events, homeTeam.id) {
        events.filter { it.isHome || it.teamId == homeTeam.id }
    }
    val awayEvents = remember(events, awayTeam.id) {
        events.filter { !it.isHome || it.teamId == awayTeam.id }
    }

    val homeResolvedFormation = remember(homeLineup, homeStarters) {
        resolveFormationString(homeLineup?.formation.orEmpty(), homeStarters)
    }
    val awayResolvedFormation = remember(awayLineup, awayStarters) {
        resolveFormationString(awayLineup?.formation.orEmpty(), awayStarters)
    }

    val positionedPlayers = remember(viewMode, homeLineup, awayLineup, events) {
        when (viewMode) {
            PitchViewMode.BOTH -> {
                val awayNodes = buildPositionedTeamNodes(
                    starters = awayStarters,
                    formation = awayLineup?.formation.orEmpty(),
                    isHome = false,
                    isTopHalf = true,
                    fullPitchSingleTeam = false,
                    accent = TacticalCyan,
                    events = awayEvents
                )
                val homeNodes = buildPositionedTeamNodes(
                    starters = homeStarters,
                    formation = homeLineup?.formation.orEmpty(),
                    isHome = true,
                    isTopHalf = false,
                    fullPitchSingleTeam = false,
                    accent = TurfEmerald,
                    events = homeEvents
                )
                awayNodes + homeNodes
            }
            PitchViewMode.HOME -> buildPositionedTeamNodes(
                starters = homeStarters,
                formation = homeLineup?.formation.orEmpty(),
                isHome = true,
                isTopHalf = false,
                fullPitchSingleTeam = true,
                accent = TurfEmerald,
                events = homeEvents
            )
            PitchViewMode.AWAY -> buildPositionedTeamNodes(
                starters = awayStarters,
                formation = awayLineup?.formation.orEmpty(),
                isHome = false,
                isTopHalf = false,
                fullPitchSingleTeam = true,
                accent = TacticalCyan,
                events = awayEvents
            )
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("tactical_lineup_pitch_card"),
        shape = MaterialTheme.shapes.large,
        color = CarbonSurface,
        border = BorderStroke(1.dp, cyberPitchBorderBrush(0.68f)),
        tonalElevation = 3.dp
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = TurfEmeraldContainer,
                        border = BorderStroke(1.dp, TurfEmerald.copy(alpha = 0.65f)),
                        modifier = Modifier.size(32.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Groups,
                                contentDescription = null,
                                tint = TurfEmerald,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(9.dp))
                    Column {
                        Text(
                            text = "Cancha Táctica de Formaciones",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subtitle = when (viewMode) {
                            PitchViewMode.BOTH -> "${homeTeam.shortName} ($homeResolvedFormation) vs ${awayTeam.shortName} ($awayResolvedFormation)"
                            PitchViewMode.HOME -> "${homeTeam.shortName} • Formación $homeResolvedFormation"
                            PitchViewMode.AWAY -> "${awayTeam.shortName} • Formación $awayResolvedFormation"
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = TacticalCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Mode Switcher Tabs
            if (canShowBoth) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PitchModeTab(
                        label = "Ambos XI",
                        selected = viewMode == PitchViewMode.BOTH,
                        accent = TurfEmerald,
                        onClick = { viewModeIdx = 0 },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pitch_mode_both")
                    )
                    PitchModeTab(
                        label = "${homeTeam.abbreviation} ($homeResolvedFormation)",
                        selected = viewMode == PitchViewMode.HOME,
                        accent = TurfEmerald,
                        onClick = { viewModeIdx = 1 },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pitch_mode_home")
                    )
                    PitchModeTab(
                        label = "${awayTeam.abbreviation} ($awayResolvedFormation)",
                        selected = viewMode == PitchViewMode.AWAY,
                        accent = TacticalCyan,
                        onClick = { viewModeIdx = 2 },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pitch_mode_away")
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Top Team Banner (Away or Target Goal)
            if (viewMode == PitchViewMode.BOTH) {
                PitchTeamHeaderStrip(
                    teamName = awayTeam.shortName,
                    formation = awayResolvedFormation,
                    accent = TacticalCyan,
                    directionHint = "Ataca ↓"
                )
                Spacer(Modifier.height(6.dp))
            }

            // Neon Dark Pitch Canvas + Positioned Players Overlay
            val pitchAspect = if (viewMode == PitchViewMode.BOTH) 0.68f else 0.88f
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(pitchAspect)
                    .clip(RoundedCornerShape(16.dp))
                    .border(
                        width = 1.dp,
                        brush = cyberPitchBorderBrush(0.75f),
                        shape = RoundedCornerShape(16.dp)
                    )
                    .background(PitchObsidian)
            ) {
                val widthPx = constraints.maxWidth.toFloat()
                val heightPx = constraints.maxHeight.toFloat()

                val isFullPitchMode = viewMode == PitchViewMode.BOTH
                Spacer(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithCache {
                            onDrawBehind {
                                drawDarkNeonTacticalPitch(isFullPitch = isFullPitchMode)
                            }
                        }
                )

                positionedPlayers.forEach { node ->
                    val isSelected = selectedPlayer?.player?.name == node.player.name &&
                        selectedPlayer?.isHome == node.isHome
                    val nodeWidthDp = 62.dp
                    val nodeHeightDp = 46.dp
                    val centerX = (node.xFraction * widthPx).roundToInt()
                    val centerY = (node.yFraction * heightPx).roundToInt()

                    Box(
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    x = centerX - (nodeWidthDp.roundToPx() / 2),
                                    y = centerY - (nodeHeightDp.roundToPx() / 2)
                                )
                            }
                            .width(nodeWidthDp)
                            .clickable {
                                selectedPlayer = if (isSelected) null else node
                            },
                        contentAlignment = Alignment.TopCenter
                    ) {
                        TacticalPlayerNode(
                            node = node,
                            isSelected = isSelected
                        )
                    }
                }
            }

            if (viewMode == PitchViewMode.BOTH) {
                Spacer(Modifier.height(6.dp))
                PitchTeamHeaderStrip(
                    teamName = homeTeam.shortName,
                    formation = homeResolvedFormation,
                    accent = TurfEmerald,
                    directionHint = "Ataca ↑"
                )
            }

            AnimatedVisibility(visible = selectedPlayer != null) {
                selectedPlayer?.let { sel ->
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = CarbonElevated,
                        border = BorderStroke(1.dp, sel.accent.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = sel.accent.copy(alpha = 0.2f),
                                    border = BorderStroke(1.dp, sel.accent),
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = sel.player.jersey.ifBlank { "•" },
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                            color = sel.accent
                                        )
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = sel.player.name,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val roleLabel = mapSpanishRole(sel.player.position)
                                    val teamTitle = if (sel.isHome) homeTeam.shortName else awayTeam.shortName
                                    Text(
                                        text = "$teamTitle • $roleLabel • Titular",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = sel.accent
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (sel.goals > 0) {
                                    Text(
                                        text = if (sel.goals > 1) "⚽x${sel.goals}" else "⚽",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                                if (sel.yellowCards > 0) {
                                    Text(text = "🟨", style = MaterialTheme.typography.labelMedium)
                                }
                                if (sel.redCards > 0) {
                                    Text(text = "🟥", style = MaterialTheme.typography.labelMedium)
                                }
                                if (sel.subbedOut) {
                                    Text(
                                        text = "▼ Cambio",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = AmberGold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PitchModeTab(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(9.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(9.dp),
        color = if (selected) accent.copy(alpha = 0.18f) else CarbonElevated,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) accent.copy(alpha = 0.78f) else BorderSubtle
        )
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PitchTeamHeaderStrip(
    teamName: String,
    formation: String,
    accent: Color,
    directionHint: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = teamName,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = directionHint,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = accent.copy(alpha = 0.14f),
                border = BorderStroke(0.75.dp, accent.copy(alpha = 0.55f))
            ) {
                Text(
                    text = formation,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = accent,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun TacticalPlayerNode(
    node: PositionedPlayer,
    isSelected: Boolean
) {
    val ringColor = if (isSelected) AmberGold else node.accent
    val shortLastName = remember(node.player.name) {
        extractShortSurname(node.player.name)
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.widthIn(max = 62.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            // Neon Outer Halo
            if (isSelected) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(AmberGold.copy(alpha = 0.25f))
                )
            }
            // Jersey Circle
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(PitchObsidian.copy(alpha = 0.92f))
                    .border(
                        width = if (isSelected) 2.dp else 1.5.dp,
                        color = ringColor,
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = node.player.jersey.ifBlank { "•" },
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 10.sp
                    ),
                    color = if (isSelected) AmberGold else Color.White,
                    maxLines = 1
                )
            }

            // Event mini dot
            if (node.goals > 0 || node.redCards > 0 || node.yellowCards > 0) {
                val badge = when {
                    node.goals > 0 -> "⚽"
                    node.redCards > 0 -> "🟥"
                    else -> "🟨"
                }
                Text(
                    text = badge,
                    fontSize = 8.sp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 5.dp, y = (-3).dp)
                )
            }
        }

        Spacer(Modifier.height(2.dp))

        Surface(
            shape = RoundedCornerShape(5.dp),
            color = PitchObsidian.copy(alpha = 0.86f),
            border = BorderStroke(
                width = 0.6.dp,
                color = if (isSelected) AmberGold.copy(alpha = 0.85f) else node.accent.copy(alpha = 0.35f)
            )
        ) {
            Text(
                text = shortLastName,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 10.sp
                ),
                color = Color.White,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
            )
        }
    }
}

private fun DrawScope.drawDarkNeonTacticalPitch(isFullPitch: Boolean) {
    val w = size.width
    val h = size.height

    // Deep dark cyber pitch gradient
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color(0xFF061310),
                Color(0xFF0A1D17),
                Color(0xFF071713),
                Color(0xFF0A1D17),
                Color(0xFF061310)
            )
        )
    )

    // Subtle horizontal mowing bands
    val bandCount = 10
    val bandH = h / bandCount
    for (i in 0 until bandCount) {
        if (i % 2 == 0) {
            drawRect(
                color = TurfEmerald.copy(alpha = 0.032f),
                topLeft = Offset(0f, i * bandH),
                size = Size(w, bandH)
            )
        }
    }

    // Subtle cyber tactical grid lines
    val gridCols = 6
    for (c in 1 until gridCols) {
        val x = w * c / gridCols
        drawLine(
            color = TacticalCyan.copy(alpha = 0.055f),
            start = Offset(x, 0f),
            end = Offset(x, h),
            strokeWidth = 1f
        )
    }

    val padX = w * 0.045f
    val padY = h * 0.035f
    val pitchW = w - padX * 2f
    val pitchH = h - padY * 2f

    fun glowLine(start: Offset, end: Offset, color: Color = TurfEmerald) {
        drawLine(
            color = color.copy(alpha = 0.16f),
            start = start,
            end = end,
            strokeWidth = 6.5f
        )
        drawLine(
            color = color.copy(alpha = 0.72f),
            start = start,
            end = end,
            strokeWidth = 2f
        )
    }

    fun glowRect(topLeft: Offset, rectSize: Size, color: Color = TurfEmerald) {
        drawRect(
            color = color.copy(alpha = 0.15f),
            topLeft = topLeft,
            size = rectSize,
            style = Stroke(width = 6.5f)
        )
        drawRect(
            color = color.copy(alpha = 0.72f),
            topLeft = topLeft,
            size = rectSize,
            style = Stroke(width = 2f)
        )
    }

    fun glowCircle(center: Offset, radius: Float, color: Color = TurfEmerald) {
        drawCircle(
            color = color.copy(alpha = 0.15f),
            radius = radius,
            center = center,
            style = Stroke(width = 6.5f)
        )
        drawCircle(
            color = color.copy(alpha = 0.72f),
            radius = radius,
            center = center,
            style = Stroke(width = 2f)
        )
    }

    // Outer pitch frame
    glowRect(Offset(padX, padY), Size(pitchW, pitchH), TurfEmerald)

    if (isFullPitch) {
        val midY = padY + pitchH / 2f
        val center = Offset(w / 2f, midY)
        val circleR = pitchW * 0.16f

        // Halfway line & center circle
        glowLine(Offset(padX, midY), Offset(padX + pitchW, midY), TacticalCyan)
        glowCircle(center, circleR, TacticalCyan)
        drawCircle(color = TurfEmerald, radius = 4.5f, center = center)

        // Penalty boxes (Top = Away goal, Bottom = Home goal)
        val boxW = pitchW * 0.56f
        val boxH = pitchH * 0.145f
        val smallBoxW = pitchW * 0.28f
        val smallBoxH = pitchH * 0.055f

        // Top penalty area (Cyan accent for away side)
        glowRect(Offset(w / 2f - boxW / 2f, padY), Size(boxW, boxH), TacticalCyan)
        glowRect(Offset(w / 2f - smallBoxW / 2f, padY), Size(smallBoxW, smallBoxH), TacticalCyan)
        drawCircle(
            color = TacticalCyan.copy(alpha = 0.8f),
            radius = 3.5f,
            center = Offset(w / 2f, padY + boxH * 0.68f)
        )
        drawArc(
            color = TacticalCyan.copy(alpha = 0.65f),
            startAngle = 25f,
            sweepAngle = 130f,
            useCenter = false,
            topLeft = Offset(w / 2f - pitchW * 0.14f, padY + boxH - pitchW * 0.08f),
            size = Size(pitchW * 0.28f, pitchW * 0.14f),
            style = Stroke(width = 2f)
        )

        // Bottom penalty area (Emerald accent for home side)
        glowRect(Offset(w / 2f - boxW / 2f, padY + pitchH - boxH), Size(boxW, boxH), TurfEmerald)
        glowRect(Offset(w / 2f - smallBoxW / 2f, padY + pitchH - smallBoxH), Size(smallBoxW, smallBoxH), TurfEmerald)
        drawCircle(
            color = TurfEmerald.copy(alpha = 0.85f),
            radius = 3.5f,
            center = Offset(w / 2f, padY + pitchH - boxH * 0.68f)
        )
        drawArc(
            color = TurfEmerald.copy(alpha = 0.72f),
            startAngle = 205f,
            sweepAngle = 130f,
            useCenter = false,
            topLeft = Offset(w / 2f - pitchW * 0.14f, padY + pitchH - boxH - pitchW * 0.06f),
            size = Size(pitchW * 0.28f, pitchW * 0.14f),
            style = Stroke(width = 2f)
        )
    } else {
        // Single-team tactical orientation (Goal at bottom, attacking upward toward halfway line at top)
        val boxW = pitchW * 0.56f
        val boxH = pitchH * 0.18f
        val smallBoxW = pitchW * 0.28f
        val smallBoxH = pitchH * 0.07f

        // Bottom goal area
        glowRect(Offset(w / 2f - boxW / 2f, padY + pitchH - boxH), Size(boxW, boxH), TurfEmerald)
        glowRect(Offset(w / 2f - smallBoxW / 2f, padY + pitchH - smallBoxH), Size(smallBoxW, smallBoxH), TurfEmerald)
        drawCircle(
            color = TurfEmerald.copy(alpha = 0.85f),
            radius = 4f,
            center = Offset(w / 2f, padY + pitchH - boxH * 0.68f)
        )
        drawArc(
            color = TurfEmerald.copy(alpha = 0.72f),
            startAngle = 205f,
            sweepAngle = 130f,
            useCenter = false,
            topLeft = Offset(w / 2f - pitchW * 0.15f, padY + pitchH - boxH - pitchW * 0.07f),
            size = Size(pitchW * 0.30f, pitchW * 0.15f),
            style = Stroke(width = 2f)
        )

        // Attacking half-circle at top
        drawArc(
            color = TacticalCyan.copy(alpha = 0.65f),
            startAngle = 0f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w / 2f - pitchW * 0.16f, padY - pitchW * 0.16f),
            size = Size(pitchW * 0.32f, pitchW * 0.32f),
            style = Stroke(width = 2f)
        )
    }
}

private fun resolveFormationString(rawFormation: String, starters: List<LineupPlayer>): String {
    val parsed = parseNumericFormation(rawFormation)
    if (parsed.isNotEmpty()) return parsed.joinToString("-")
    if (starters.size <= 1) return rawFormation.ifBlank { "XI" }
    val outfield = starters.drop(1)
    val defs = outfield.count { roleTier(it.position) == 1 }
    val mids = outfield.count { roleTier(it.position) == 2 }
    val fwds = outfield.count { roleTier(it.position) == 3 }
    return if (defs > 0 && mids > 0 && fwds > 0 && defs + mids + fwds == outfield.size) {
        "$defs-$mids-$fwds"
    } else if (outfield.size == 10) {
        "4-3-3"
    } else {
        rawFormation.ifBlank { "XI" }
    }
}

private fun parseNumericFormation(raw: String): List<Int> {
    val digits = Regex("\\d+").findAll(raw).mapNotNull { it.value.toIntOrNull() }.toList()
    return digits.filter { it in 1..6 }
}

private fun roleTier(rawPos: String): Int {
    val p = rawPos.trim().uppercase()
    return when {
        p in listOf("G", "GK", "POR") -> 0
        p in listOf("D", "DEF", "CB", "LB", "RB", "LCB", "RCB", "LWB", "RWB", "SW") -> 1
        p in listOf("M", "MID", "CM", "CDM", "CAM", "LM", "RM", "LCM", "RCM", "DM", "AM") -> 2
        p in listOf("F", "FW", "FWD", "ST", "CF", "LW", "RW", "LF", "RF", "SS", "DEL") -> 3
        else -> 2
    }
}

private fun mapSpanishRole(rawPos: String): String = when (roleTier(rawPos)) {
    0 -> "Portero"
    1 -> "Defensa"
    2 -> "Mediocampista"
    3 -> "Delantero"
    else -> rawPos.ifBlank { "Jugador" }
}

private fun extractShortSurname(fullName: String): String {
    val parts = fullName.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    if (parts.isEmpty()) return ""
    if (parts.size == 1) return parts.first().take(10)
    // Prefer last word unless it's a tiny particle, or second-to-last if Spanish double surname is long
    val candidate = parts.last()
    return if (candidate.length <= 2 && parts.size >= 2) {
        "${parts[parts.size - 2]} $candidate".take(11)
    } else {
        candidate.take(11)
    }
}

private fun buildPositionedTeamNodes(
    starters: List<LineupPlayer>,
    formation: String,
    isHome: Boolean,
    isTopHalf: Boolean,
    fullPitchSingleTeam: Boolean,
    accent: Color,
    events: List<MatchEvent>
): List<PositionedPlayer> {
    if (starters.isEmpty()) return emptyList()

    // Identify GK cleanly (either by GK/POR role or fallback to first starter)
    val gkIndex = starters.indexOfFirst { roleTier(it.position) == 0 }.let { if (it >= 0) it else 0 }
    val goalkeeper = starters[gkIndex]
    val outfieldRaw = starters.filterIndexed { idx, _ -> idx != gkIndex }

    // Stable sort outfielders from defensive to attacking tiers while keeping ESPN horizontal ordering
    val outfield = outfieldRaw.sortedBy { roleTier(it.position) }

    // Determine formation line sizes
    val parsedLines = parseNumericFormation(formation)
    val lines: List<Int> = when {
        parsedLines.isNotEmpty() && parsedLines.sum() == outfield.size -> parsedLines
        outfield.isEmpty() -> emptyList()
        else -> {
            val d = outfield.count { roleTier(it.position) == 1 }
            val m = outfield.count { roleTier(it.position) == 2 }
            val f = outfield.count { roleTier(it.position) == 3 }
            if (d > 0 && m > 0 && f > 0 && d + m + f == outfield.size) {
                listOf(d, m, f)
            } else if (outfield.size == 10) {
                listOf(4, 3, 3)
            } else {
                listOf(outfield.size)
            }
        }
    }

    val nodes = mutableListOf<PositionedPlayer>()

    fun matchBadgesFor(name: String): Triple<Int, Int, Pair<Int, Boolean>> {
        if (name.isBlank() || events.isEmpty()) return Triple(0, 0, 0 to false)
        val fullLower = name.lowercase()
        val lastName = fullLower.split(" ", "-").lastOrNull { it.length >= 3 }.orEmpty()
        var goals = 0
        var yellows = 0
        var reds = 0
        var subbed = false
        for (ev in events) {
            val evP = ev.playerName.lowercase()
            val evD = ev.detailText.lowercase()
            val matches = (evP.isNotBlank() && (evP == fullLower || evP.contains(fullLower) || fullLower.contains(evP))) ||
                (lastName.length >= 4 && (evP.contains(lastName) || evD.contains(lastName)))
            if (!matches) continue
            when (ev.kind) {
                EventKind.GOAL, EventKind.PENALTY_GOAL -> goals++
                EventKind.YELLOW_CARD -> yellows++
                EventKind.RED_CARD -> reds++
                EventKind.SUBSTITUTION -> subbed = true
                else -> Unit
            }
        }
        return Triple(goals, yellows, reds to subbed)
    }

    fun makeNode(player: LineupPlayer, xFrac: Float, yFrac: Float): PositionedPlayer {
        val (goals, yellows, redSub) = matchBadgesFor(player.name)
        return PositionedPlayer(
            player = player,
            isHome = isHome,
            xFraction = xFrac.coerceIn(0.09f, 0.91f),
            yFraction = yFrac.coerceIn(0.06f, 0.94f),
            accent = accent,
            goals = goals,
            yellowCards = yellows,
            redCards = redSub.first,
            subbedOut = redSub.second
        )
    }

    // Y coordinate anchors
    val gkY = when {
        fullPitchSingleTeam -> 0.89f
        isTopHalf -> 0.085f
        else -> 0.915f
    }
    nodes.add(makeNode(goalkeeper, 0.50f, gkY))

    if (lines.isNotEmpty()) {
        val firstLineY: Float
        val lastLineY: Float
        when {
            fullPitchSingleTeam -> {
                firstLineY = 0.70f
                lastLineY = 0.16f
            }
            isTopHalf -> {
                firstLineY = 0.195f
                lastLineY = 0.435f
            }
            else -> {
                firstLineY = 0.805f
                lastLineY = 0.565f
            }
        }

        var cursor = 0
        lines.forEachIndexed { lineIdx, count ->
            val depthFrac = if (lines.size == 1) 0.5f else lineIdx.toFloat() / (lines.size - 1).toFloat()
            val y = firstLineY + (lastLineY - firstLineY) * depthFrac
            val rowPlayers = outfield.subList(cursor, (cursor + count).coerceAtMost(outfield.size))
            cursor += rowPlayers.size

            val rowSize = rowPlayers.size
            rowPlayers.forEachIndexed { idx, p ->
                val rawX = if (rowSize == 1) {
                    0.50f
                } else {
                    val margin = when (rowSize) {
                        2 -> 0.30f
                        3 -> 0.20f
                        4 -> 0.135f
                        else -> 0.11f
                    }
                    margin + (1f - 2f * margin) * (idx.toFloat() / (rowSize - 1).toFloat())
                }
                val finalX = if (isTopHalf) 1f - rawX else rawX
                nodes.add(makeNode(p, finalX, y))
            }
        }
    }

    return nodes
}
