package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.EventKind
import com.example.data.FeaturedPlayerSummary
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
import com.example.ui.theme.TabularNumFeature
import com.example.ui.theme.TurfEmerald
import com.example.ui.theme.TurfEmeraldContainer
import com.example.ui.theme.cyberPitchBorderBrush
import java.util.Locale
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
    val assists: Int,
    val yellowCards: Int,
    val redCards: Int,
    val subbedOut: Boolean,
    val subOutMinute: String,
    val matchedProfile: FeaturedPlayerSummary?,
    val playerEvents: List<MatchEvent>
) {
    val effectiveShots: Int get() = maxOf(player.matchShots, matchedProfile?.currentMatchStats?.shots ?: 0)
    val effectiveShotsOnTarget: Int get() = maxOf(player.matchShotsOnTarget, matchedProfile?.currentMatchStats?.shotsOnTarget ?: 0)
    val effectiveSaves: Int get() = maxOf(player.matchSaves, matchedProfile?.currentMatchStats?.saves ?: 0)
    val effectiveFoulsCommitted: Int get() = maxOf(player.matchFoulsCommitted, matchedProfile?.currentMatchStats?.foulsCommitted ?: 0)
    val effectiveAccuratePasses: Int get() = matchedProfile?.currentMatchStats?.accuratePasses ?: 0
    val effectiveTackles: Int get() = matchedProfile?.currentMatchStats?.tackles ?: 0

    fun computeLiveRating(): Double? {
        val hasAnyActivity = goals > 0 || assists > 0 || effectiveShots > 0 || effectiveSaves > 0 ||
            yellowCards > 0 || redCards > 0 || effectiveFoulsCommitted > 0 || effectiveAccuratePasses > 0 ||
            effectiveTackles > 0 || subbedOut
        if (!hasAnyActivity) return null
        matchedProfile?.currentMatchStats?.let { stats ->
            return stats.computedRating
        }
        val isGk = roleTier(player.position) == 0 || (effectiveSaves > 0 && effectiveShots == 0)
        val raw = if (isGk) {
            6.5 + effectiveSaves * 0.34 - yellowCards * 0.25 - redCards * 1.4
        } else {
            6.35 + goals * 1.05 + assists * 0.72 + effectiveShotsOnTarget * 0.22 +
                (effectiveShots - effectiveShotsOnTarget).coerceAtLeast(0) * 0.06 -
                effectiveFoulsCommitted * 0.05 - yellowCards * 0.30 - redCards * 1.4
        }
        return ((raw.coerceIn(5.0, 9.8)) * 10.0).toInt() / 10.0
    }
}

@Composable
fun TacticalLineupPitchSection(
    homeLineup: TeamLineup?,
    awayLineup: TeamLineup?,
    homeTeam: TeamSummary,
    awayTeam: TeamSummary,
    events: List<MatchEvent>,
    matchPlayers: List<FeaturedPlayerSummary> = emptyList(),
    modifier: Modifier = Modifier
) {
    val homeStarters = remember(homeLineup) { homeLineup?.players?.filter { it.isStarter }.orEmpty() }
    val awayStarters = remember(awayLineup) { awayLineup?.players?.filter { it.isStarter }.orEmpty() }
    if (homeStarters.isEmpty() && awayStarters.isEmpty()) return

    val haptics = LocalHapticFeedback.current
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
    val homeProfiles = remember(matchPlayers, homeTeam.id) {
        matchPlayers.filter { it.isHome || it.teamId == homeTeam.id }
    }
    val awayProfiles = remember(matchPlayers, awayTeam.id) {
        matchPlayers.filter { !it.isHome || it.teamId == awayTeam.id }
    }

    val homeResolvedFormation = remember(homeLineup, homeStarters) {
        resolveFormationString(homeLineup?.formation.orEmpty(), homeStarters)
    }
    val awayResolvedFormation = remember(awayLineup, awayStarters) {
        resolveFormationString(awayLineup?.formation.orEmpty(), awayStarters)
    }

    val positionedPlayers = remember(viewMode, homeLineup, awayLineup, events, matchPlayers) {
        when (viewMode) {
            PitchViewMode.BOTH -> {
                val awayNodes = buildPositionedTeamNodes(
                    starters = awayStarters,
                    formation = awayLineup?.formation.orEmpty(),
                    isHome = false,
                    isTopHalf = true,
                    fullPitchSingleTeam = false,
                    accent = TacticalCyan,
                    events = awayEvents,
                    profiles = awayProfiles
                )
                val homeNodes = buildPositionedTeamNodes(
                    starters = homeStarters,
                    formation = homeLineup?.formation.orEmpty(),
                    isHome = true,
                    isTopHalf = false,
                    fullPitchSingleTeam = false,
                    accent = TurfEmerald,
                    events = homeEvents,
                    profiles = homeProfiles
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
                events = homeEvents,
                profiles = homeProfiles
            )
            PitchViewMode.AWAY -> buildPositionedTeamNodes(
                starters = awayStarters,
                formation = awayLineup?.formation.orEmpty(),
                isHome = false,
                isTopHalf = false,
                fullPitchSingleTeam = true,
                accent = TacticalCyan,
                events = awayEvents,
                profiles = awayProfiles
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
                            text = "Pizarra Táctica de Alineaciones",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subtitle = when (viewMode) {
                            PitchViewMode.BOTH -> "${homeTeam.shortName} ($homeResolvedFormation) vs ${awayTeam.shortName} ($awayResolvedFormation)"
                            PitchViewMode.HOME -> "${homeTeam.shortName} • Esquema $homeResolvedFormation"
                            PitchViewMode.AWAY -> "${awayTeam.shortName} • Esquema $awayResolvedFormation"
                        }
                        Text(
                            text = "$subtitle • Toca un jugador",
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

            // Top Team Banner (Away)
            if (viewMode == PitchViewMode.BOTH) {
                PitchTeamHeaderStrip(
                    teamName = awayTeam.shortName,
                    formation = awayResolvedFormation,
                    accent = TacticalCyan,
                    directionHint = "Ataca ↓"
                )
                Spacer(Modifier.height(6.dp))
            }

            // Green Stadium Pitch Canvas + Positioned Players Overlay
            val pitchAspect = if (viewMode == PitchViewMode.BOTH) 0.64f else 0.84f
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
                    .background(Color(0xFF0A2417))
            ) {
                val widthPx = constraints.maxWidth.toFloat()
                val heightPx = constraints.maxHeight.toFloat()

                val isFullPitchMode = viewMode == PitchViewMode.BOTH
                Spacer(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithCache {
                            onDrawBehind {
                                drawStadiumTacticalPitch(isFullPitch = isFullPitchMode)
                            }
                        }
                )

                positionedPlayers.forEach { node ->
                    val isSelected = selectedPlayer?.player?.name == node.player.name &&
                        selectedPlayer?.isHome == node.isHome
                    val nodeWidthDp = 66.dp
                    val nodeHeightDp = 50.dp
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
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedPlayer = if (isSelected) null else node
                            }
                            .testTag("pitch_player_${node.player.jersey.ifBlank { node.player.name.take(6) }}"),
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

            // Rich FotMob / Sofascore Interactive Player Match Stats Card
            AnimatedVisibility(
                visible = selectedPlayer != null,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                selectedPlayer?.let { sel ->
                    Spacer(Modifier.height(12.dp))
                    PitchPlayerMatchStatsCard(
                        node = sel,
                        teamName = if (sel.isHome) homeTeam.shortName else awayTeam.shortName,
                        onDismiss = { selectedPlayer = null }
                    )
                }
            }
        }
    }
}

@Composable
private fun PitchPlayerMatchStatsCard(
    node: PositionedPlayer,
    teamName: String,
    onDismiss: () -> Unit
) {
    val liveRating = remember(node) { node.computeLiveRating() }
    val ratingColor = when {
        liveRating == null -> TacticalCyan
        liveRating >= 7.5 -> TurfEmerald
        liveRating >= 6.8 -> TacticalCyan
        liveRating >= 6.1 -> AmberGold
        else -> LiveCrimson
    }
    val roleLabel = mapSpanishRole(node.player.position)
    val isGk = roleTier(node.player.position) == 0

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = CarbonElevated,
        border = BorderStroke(1.25.dp, node.accent.copy(alpha = 0.75f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pitch_player_stats_card")
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = node.accent.copy(alpha = 0.22f),
                        border = BorderStroke(1.5.dp, node.accent),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = node.player.jersey.ifBlank { "•" },
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFeatureSettings = TabularNumFeature
                                ),
                                color = Color.White
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = node.player.name,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = buildString {
                                append("$teamName • $roleLabel • Titular")
                                if (node.subbedOut) {
                                    append(
                                        if (node.subOutMinute.isNotBlank()) " (Salió ${node.subOutMinute})"
                                        else " (Sustituido)"
                                    )
                                }
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = node.accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (liveRating != null) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = ratingColor.copy(alpha = 0.20f),
                            border = BorderStroke(1.dp, ratingColor.copy(alpha = 0.85f))
                        ) {
                            Text(
                                text = String.format(Locale.US, "%.1f", liveRating),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFeatureSettings = TabularNumFeature
                                ),
                                color = ratingColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("pitch_player_stats_close")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Cerrar estadísticas del jugador",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = BorderSubtle.copy(alpha = 0.65f))
            Spacer(Modifier.height(10.dp))

            // Real Match Stats Grid
            val statTiles = buildList {
                if (isGk) {
                    add(Triple("Atajadas", "${node.effectiveSaves}", TurfEmerald))
                    add(Triple("Goles", "${node.goals}", TacticalCyan))
                    add(Triple("Faltas", "${node.effectiveFoulsCommitted}", AmberGold))
                    add(Triple("Tarjetas", formatCardsBadge(node.yellowCards, node.redCards), if (node.redCards > 0) LiveCrimson else AmberGold))
                } else {
                    add(Triple("Goles", "${node.goals}", TurfEmerald))
                    add(Triple("Asist.", "${node.assists}", TacticalCyan))
                    add(Triple("Remates", "${node.effectiveShots} (${node.effectiveShotsOnTarget} arco)", TacticalCyan))
                    add(Triple("Tarjetas", formatCardsBadge(node.yellowCards, node.redCards), if (node.redCards > 0) LiveCrimson else AmberGold))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                statTiles.forEach { (label, value, color) ->
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(9.dp),
                        color = PitchObsidian.copy(alpha = 0.78f),
                        border = BorderStroke(0.75.dp, BorderSubtle.copy(alpha = 0.75f))
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = value,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFeatureSettings = TabularNumFeature
                                ),
                                color = color,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Secondary row: extra match stats or season summary if available from ESPN
            val secondaryChips = buildList {
                if (node.effectiveAccuratePasses > 0) add("Pases precisos: ${node.effectiveAccuratePasses}")
                if (node.effectiveTackles > 0) add("Entradas: ${node.effectiveTackles}")
                if (node.effectiveFoulsCommitted > 0 && !isGk) add("Faltas com.: ${node.effectiveFoulsCommitted}")
                if (node.player.matchFoulsSuffered > 0) add("Faltas rec.: ${node.player.matchFoulsSuffered}")
                node.matchedProfile?.let { prof ->
                    if (prof.seasonAppearances > 0) {
                        add("Temporada: ${prof.seasonGoals}G • ${prof.seasonAssists}A (${prof.seasonAppearances} PJ)")
                    }
                }
            }
            if (secondaryChips.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = secondaryChips.joinToString("  •  "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Key events recorded for this player in the match
            if (node.playerEvents.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    node.playerEvents.take(3).forEach { ev ->
                        val iconTag = when (ev.kind) {
                            EventKind.GOAL, EventKind.PENALTY_GOAL -> "⚽"
                            EventKind.OWN_GOAL -> "🔴"
                            EventKind.YELLOW_CARD -> "🟨"
                            EventKind.RED_CARD -> "🟥"
                            EventKind.SUBSTITUTION -> "🔄"
                            else -> "•"
                        }
                        Text(
                            text = "$iconTag ${ev.minuteDisplay.ifBlank { "${ev.minuteValue}'" }} — ${ev.detailText}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.90f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

private fun formatCardsBadge(yellows: Int, reds: Int): String = when {
    yellows == 0 && reds == 0 -> "0"
    else -> buildString {
        if (yellows > 0) append("🟨".repeat(yellows.coerceAtMost(2)))
        if (reds > 0) append("🟥")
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
            .height(36.dp)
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
        modifier = Modifier.widthIn(max = 66.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            // Selected Halo
            if (isSelected) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(AmberGold.copy(alpha = 0.28f))
                )
            }
            // Jersey Circle
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                Color(0xFF14222D),
                                PitchObsidian.copy(alpha = 0.96f)
                            )
                        )
                    )
                    .border(
                        width = if (isSelected) 2.2.dp else 1.75.dp,
                        color = ringColor,
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = node.player.jersey.ifBlank { "•" },
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 10.5.sp,
                        fontFeatureSettings = TabularNumFeature
                    ),
                    color = if (isSelected) AmberGold else Color.White,
                    maxLines = 1
                )
            }

            // Top-Right Badge: Goal (or multiple goals)
            if (node.goals > 0) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = PitchObsidian.copy(alpha = 0.92f),
                    border = BorderStroke(0.75.dp, TurfEmerald),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 7.dp, y = (-4).dp)
                ) {
                    Text(
                        text = if (node.goals > 1) "⚽${node.goals}" else "⚽",
                        fontSize = 8.sp,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 3.dp, vertical = 0.5.dp)
                    )
                }
            }

            // Top-Left Badge: Card (Red takes priority over Yellow)
            if (node.redCards > 0 || node.yellowCards > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset(x = (-4).dp, y = (-3).dp)
                        .size(width = 7.dp, height = 10.dp)
                        .clip(RoundedCornerShape(1.5.dp))
                        .background(if (node.redCards > 0) LiveCrimson else AmberGold)
                        .border(0.6.dp, PitchObsidian, RoundedCornerShape(1.5.dp))
                )
            }

            // Bottom-Right Mini Badge: Subbed Out
            if (node.subbedOut) {
                Surface(
                    shape = CircleShape,
                    color = PitchObsidian.copy(alpha = 0.92f),
                    border = BorderStroke(0.6.dp, AmberGold),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = 5.dp, y = 2.dp)
                        .size(12.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "↓",
                            fontSize = 7.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = AmberGold
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(2.dp))

        // High-contrast FotMob/Sofascore surname pill
        Surface(
            shape = RoundedCornerShape(5.dp),
            color = Color(0xE00A0F14),
            border = BorderStroke(
                width = 0.7.dp,
                color = if (isSelected) AmberGold.copy(alpha = 0.92f) else node.accent.copy(alpha = 0.45f)
            )
        ) {
            Text(
                text = shortLastName,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 10.sp
                ),
                color = Color.White,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 4.5.dp, vertical = 1.5.dp)
            )
        }
    }
}

private fun DrawScope.drawStadiumTacticalPitch(isFullPitch: Boolean) {
    val w = size.width
    val h = size.height

    // Rich dark stadium green turf (FotMob / Sofascore cyber-emerald pitch)
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color(0xFF0A2A1A),
                Color(0xFF0F3823),
                Color(0xFF0B2E1C),
                Color(0xFF0F3823),
                Color(0xFF0A2A1A)
            )
        )
    )

    // Stadium mowing stripes
    val bandCount = 10
    val bandH = h / bandCount
    for (i in 0 until bandCount) {
        if (i % 2 == 0) {
            drawRect(
                color = TurfEmerald.copy(alpha = 0.065f),
                topLeft = Offset(0f, i * bandH),
                size = Size(w, bandH)
            )
        }
    }

    val padX = w * 0.042f
    val padY = h * 0.032f
    val pitchW = w - padX * 2f
    val pitchH = h - padY * 2f
    val lineColor = Color(0xCCDCFFE8)

    fun crispPitchLine(start: Offset, end: Offset, color: Color = lineColor) {
        drawLine(
            color = TurfEmerald.copy(alpha = 0.20f),
            start = start,
            end = end,
            strokeWidth = 5.5f
        )
        drawLine(
            color = color,
            start = start,
            end = end,
            strokeWidth = 1.9f
        )
    }

    fun crispPitchRect(topLeft: Offset, rectSize: Size, color: Color = lineColor) {
        drawRect(
            color = TurfEmerald.copy(alpha = 0.18f),
            topLeft = topLeft,
            size = rectSize,
            style = Stroke(width = 5.5f)
        )
        drawRect(
            color = color,
            topLeft = topLeft,
            size = rectSize,
            style = Stroke(width = 1.9f)
        )
    }

    fun crispPitchCircle(center: Offset, radius: Float, color: Color = lineColor) {
        drawCircle(
            color = TurfEmerald.copy(alpha = 0.18f),
            radius = radius,
            center = center,
            style = Stroke(width = 5.5f)
        )
        drawCircle(
            color = color,
            radius = radius,
            center = center,
            style = Stroke(width = 1.9f)
        )
    }

    // Outer pitch frame
    crispPitchRect(Offset(padX, padY), Size(pitchW, pitchH))

    if (isFullPitch) {
        val midY = padY + pitchH / 2f
        val center = Offset(w / 2f, midY)
        val circleR = pitchW * 0.155f

        // Halfway line & center circle
        crispPitchLine(Offset(padX, midY), Offset(padX + pitchW, midY))
        crispPitchCircle(center, circleR)
        drawCircle(color = lineColor, radius = 4f, center = center)

        // Penalty boxes
        val boxW = pitchW * 0.56f
        val boxH = pitchH * 0.145f
        val smallBoxW = pitchW * 0.28f
        val smallBoxH = pitchH * 0.055f

        // Top penalty area (Away goal)
        crispPitchRect(Offset(w / 2f - boxW / 2f, padY), Size(boxW, boxH))
        crispPitchRect(Offset(w / 2f - smallBoxW / 2f, padY), Size(smallBoxW, smallBoxH))
        drawCircle(
            color = lineColor,
            radius = 3.2f,
            center = Offset(w / 2f, padY + boxH * 0.68f)
        )
        drawArc(
            color = lineColor.copy(alpha = 0.85f),
            startAngle = 25f,
            sweepAngle = 130f,
            useCenter = false,
            topLeft = Offset(w / 2f - pitchW * 0.14f, padY + boxH - pitchW * 0.08f),
            size = Size(pitchW * 0.28f, pitchW * 0.14f),
            style = Stroke(width = 1.9f)
        )

        // Bottom penalty area (Home goal)
        crispPitchRect(Offset(w / 2f - boxW / 2f, padY + pitchH - boxH), Size(boxW, boxH))
        crispPitchRect(Offset(w / 2f - smallBoxW / 2f, padY + pitchH - smallBoxH), Size(smallBoxW, smallBoxH))
        drawCircle(
            color = lineColor,
            radius = 3.2f,
            center = Offset(w / 2f, padY + pitchH - boxH * 0.68f)
        )
        drawArc(
            color = lineColor.copy(alpha = 0.85f),
            startAngle = 205f,
            sweepAngle = 130f,
            useCenter = false,
            topLeft = Offset(w / 2f - pitchW * 0.14f, padY + pitchH - boxH - pitchW * 0.06f),
            size = Size(pitchW * 0.28f, pitchW * 0.14f),
            style = Stroke(width = 1.9f)
        )
    } else {
        // Single-team tactical orientation (Goal at bottom, attacking upward)
        val boxW = pitchW * 0.56f
        val boxH = pitchH * 0.18f
        val smallBoxW = pitchW * 0.28f
        val smallBoxH = pitchH * 0.07f

        crispPitchRect(Offset(w / 2f - boxW / 2f, padY + pitchH - boxH), Size(boxW, boxH))
        crispPitchRect(Offset(w / 2f - smallBoxW / 2f, padY + pitchH - smallBoxH), Size(smallBoxW, smallBoxH))
        drawCircle(
            color = lineColor,
            radius = 3.6f,
            center = Offset(w / 2f, padY + pitchH - boxH * 0.68f)
        )
        drawArc(
            color = lineColor.copy(alpha = 0.85f),
            startAngle = 205f,
            sweepAngle = 130f,
            useCenter = false,
            topLeft = Offset(w / 2f - pitchW * 0.15f, padY + pitchH - boxH - pitchW * 0.07f),
            size = Size(pitchW * 0.30f, pitchW * 0.15f),
            style = Stroke(width = 1.9f)
        )

        // Attacking half-circle at top
        drawArc(
            color = lineColor.copy(alpha = 0.78f),
            startAngle = 0f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w / 2f - pitchW * 0.16f, padY - pitchW * 0.16f),
            size = Size(pitchW * 0.32f, pitchW * 0.32f),
            style = Stroke(width = 1.9f)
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
        p in listOf("D", "DEF", "CB", "LB", "RB", "LCB", "RCB", "LWB", "RWB", "SW", "CD") -> 1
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
    events: List<MatchEvent>,
    profiles: List<FeaturedPlayerSummary>
): List<PositionedPlayer> {
    if (starters.isEmpty()) return emptyList()

    // Identify GK cleanly (either by formationPlace == 1, GK/POR role, or first starter)
    val gkIndex = starters.indexOfFirst { it.formationPlace == 1 }
        .takeIf { it >= 0 }
        ?: starters.indexOfFirst { roleTier(it.position) == 0 }.takeIf { it >= 0 }
        ?: 0
    val goalkeeper = starters[gkIndex]
    val outfieldRaw = starters.filterIndexed { idx, _ -> idx != gkIndex }

    // Use official ESPN formationPlace ordering when present, otherwise sort by role tier
    val hasFormationPlaces = outfieldRaw.count { it.formationPlace > 1 } >= (outfieldRaw.size / 2).coerceAtLeast(1)
    val outfield = if (hasFormationPlaces) {
        outfieldRaw.sortedWith(
            compareBy<LineupPlayer> { if (it.formationPlace > 0) it.formationPlace else 99 }
                .thenBy { roleTier(it.position) }
        )
    } else {
        outfieldRaw.sortedBy { roleTier(it.position) }
    }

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

    fun matchProfileFor(player: LineupPlayer): FeaturedPlayerSummary? {
        if (profiles.isEmpty()) return null
        if (player.athleteId.isNotBlank()) {
            profiles.firstOrNull { it.id == player.athleteId }?.let { return it }
        }
        val lower = player.name.lowercase()
        val last = lower.split(" ", "-").lastOrNull { it.length >= 4 }.orEmpty()
        return profiles.firstOrNull { prof ->
            val pLower = prof.name.lowercase()
            pLower == lower ||
                pLower.contains(lower) ||
                lower.contains(pLower) ||
                (player.jersey.isNotBlank() && prof.jersey == player.jersey) ||
                (last.isNotBlank() && pLower.contains(last))
        }
    }

    fun makeNode(player: LineupPlayer, xFrac: Float, yFrac: Float): PositionedPlayer {
        val fullLower = player.name.lowercase()
        val lastName = fullLower.split(" ", "-").lastOrNull { it.length >= 3 }.orEmpty()
        var evGoals = 0
        var evAssists = 0
        var evYellows = 0
        var evReds = 0
        var evSubOut = false
        var subOutMin = ""
        val relatedEvents = mutableListOf<MatchEvent>()

        for (ev in events) {
            val evP = ev.playerName.lowercase()
            val evSec = ev.secondaryPlayerName.lowercase()
            val evD = ev.detailText.lowercase()
            val isPrimary = (evP.isNotBlank() && (evP == fullLower || evP.contains(fullLower) || fullLower.contains(evP))) ||
                (lastName.length >= 4 && evP.contains(lastName))
            val isSecondary = (evSec.isNotBlank() && (evSec == fullLower || evSec.contains(fullLower) || fullLower.contains(evSec))) ||
                (lastName.length >= 4 && evSec.contains(lastName))
            val inDetail = lastName.length >= 4 && evD.contains(lastName)

            if (isPrimary || isSecondary || inDetail) {
                relatedEvents.add(ev)
                when (ev.kind) {
                    EventKind.GOAL, EventKind.PENALTY_GOAL -> {
                        if (isPrimary || (!isSecondary && inDetail)) evGoals++
                        else if (isSecondary) evAssists++
                    }
                    EventKind.YELLOW_CARD -> if (isPrimary || inDetail) evYellows++
                    EventKind.RED_CARD -> if (isPrimary || inDetail) evReds++
                    EventKind.SUBSTITUTION -> {
                        if (isSecondary || isPrimary || inDetail) {
                            evSubOut = true
                            if (subOutMin.isBlank()) subOutMin = ev.minuteDisplay.ifBlank { "${ev.minuteValue}'" }
                        }
                    }
                    else -> Unit
                }
            }
        }

        val profile = matchProfileFor(player)
        val finalGoals = maxOf(player.matchGoals, evGoals, profile?.currentMatchStats?.goals ?: 0)
        val finalAssists = maxOf(player.matchAssists, evAssists, profile?.currentMatchStats?.assists ?: 0)
        val finalYellows = maxOf(player.matchYellowCards, evYellows, profile?.currentMatchStats?.yellowCards ?: 0)
        val finalReds = maxOf(player.matchRedCards, evReds, profile?.currentMatchStats?.redCards ?: 0)
        val finalSubOut = player.subbedOut || evSubOut

        return PositionedPlayer(
            player = player,
            isHome = isHome,
            xFraction = xFrac.coerceIn(0.09f, 0.91f),
            yFraction = yFrac.coerceIn(0.06f, 0.94f),
            accent = accent,
            goals = finalGoals,
            assists = finalAssists,
            yellowCards = finalYellows,
            redCards = finalReds,
            subbedOut = finalSubOut,
            subOutMinute = subOutMin,
            matchedProfile = profile,
            playerEvents = relatedEvents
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
