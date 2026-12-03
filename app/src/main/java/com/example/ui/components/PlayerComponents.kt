package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.example.data.FeaturedPlayerSummary
import com.example.data.PlayerMatchStatLine
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonHighlight
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.LiveCrimson
import com.example.ui.theme.TacticalCyan
import com.example.ui.theme.TurfEmerald

@Composable
fun PlayerAvatar(
    headshotUrl: String,
    name: String,
    jersey: String,
    accentColor: Color,
    size: Dp = 46.dp
) {
    val fallbackText = jersey.takeIf { it.isNotBlank() }?.let { "#$it" }
        ?: name.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() }
            .ifBlank { "J" }

    if (headshotUrl.isNotBlank()) {
        SubcomposeAsyncImage(
            model = headshotUrl,
            contentDescription = "Foto de $name",
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(CarbonHighlight)
                .border(1.dp, accentColor.copy(alpha = 0.55f), CircleShape),
            contentScale = ContentScale.Crop,
            loading = {
                PlayerMonogramFallback(fallbackText = fallbackText, size = size, accentColor = accentColor)
            },
            error = {
                PlayerMonogramFallback(fallbackText = fallbackText, size = size, accentColor = accentColor)
            }
        )
    } else {
        PlayerMonogramFallback(fallbackText = fallbackText, size = size, accentColor = accentColor)
    }
}

@Composable
private fun PlayerMonogramFallback(
    fallbackText: String,
    size: Dp,
    accentColor: Color
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(accentColor.copy(alpha = 0.16f))
            .border(1.dp, accentColor.copy(alpha = 0.5f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = fallbackText,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = accentColor,
            maxLines = 1
        )
    }
}

@Composable
fun FeaturedPlayersCarousel(
    players: List<FeaturedPlayerSummary>,
    selectedPlayerId: String?,
    onSelectPlayer: (FeaturedPlayerSummary) -> Unit,
    accentProvider: (FeaturedPlayerSummary) -> Color = { if (it.isHome) TurfEmerald else TacticalCyan },
    modifier: Modifier = Modifier
) {
    if (players.isEmpty()) return

    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(players, key = { "featured_${it.teamId}_${it.id}" }) { player ->
            val accent = accentProvider(player)
            val isSelected = player.id == selectedPlayerId
            FeaturedPlayerSpotlightCard(
                player = player,
                accentColor = accent,
                isSelected = isSelected,
                onClick = { onSelectPlayer(player) }
            )
        }
    }
}

@Composable
fun FeaturedPlayerSpotlightCard(
    player: FeaturedPlayerSummary,
    accentColor: Color,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val cur = player.currentMatchStats
    Surface(
        modifier = Modifier
            .width(214.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("featured_player_${player.id}"),
        shape = MaterialTheme.shapes.medium,
        color = if (isSelected) CarbonElevated else CarbonSurface,
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) AmberGold else accentColor.copy(alpha = 0.45f)
        )
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.verticalGradient(
                        listOf(
                            accentColor.copy(alpha = 0.12f),
                            Color.Transparent
                        )
                    )
                )
                .padding(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PlayerAvatar(
                    headshotUrl = player.headshotUrl,
                    name = player.name,
                    jersey = player.jersey,
                    accentColor = accentColor,
                    size = 44.dp
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = player.shortName,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append(player.teamName)
                            if (player.jersey.isNotBlank()) append(" • #${player.jersey}")
                            if (player.position.isNotBlank()) append(" • ${player.position}")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (player.highlightTag.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = AmberGold.copy(alpha = 0.16f),
                    border = BorderStroke(0.75.dp, AmberGold.copy(alpha = 0.55f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = null,
                            tint = AmberGold,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = player.highlightTag,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = AmberGold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            val mainGoals = cur?.goals ?: player.seasonGoals
            val mainAssists = cur?.assists ?: player.seasonAssists
            val thirdLabel: String
            val thirdVal: Int
            if (player.position == "POR") {
                thirdLabel = "Ataj."
                thirdVal = cur?.saves ?: player.seasonSaves
            } else {
                thirdLabel = "Arco"
                thirdVal = cur?.shotsOnTarget ?: player.seasonShotsOnTarget
            }
            val scopeCaption = if (cur != null) "Hoy" else "Temp."

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MiniPlayerStatBox(
                    label = "Goles ($scopeCaption)",
                    value = "$mainGoals",
                    accent = TurfEmerald,
                    modifier = Modifier.weight(1f)
                )
                MiniPlayerStatBox(
                    label = "Asist.",
                    value = "$mainAssists",
                    accent = TacticalCyan,
                    modifier = Modifier.weight(1f)
                )
                MiniPlayerStatBox(
                    label = thirdLabel,
                    value = "$thirdVal",
                    accent = AmberGold,
                    modifier = Modifier.weight(1f)
                )
            }

            if (player.recentMatches.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                val recGoals = player.recentMatches.sumOf { it.goals }
                val recAssists = player.recentMatches.sumOf { it.assists }
                Text(
                    text = "Últ. ${player.recentMatches.size} PJ: $recGoals G • $recAssists A • Tocar para detalle",
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun MiniPlayerStatBox(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = CarbonElevated,
        border = BorderStroke(0.5.dp, BorderSubtle)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = accent,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun PlayerDetailStatCard(
    player: FeaturedPlayerSummary,
    accentColor: Color,
    showCurrentMatchStats: Boolean,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onToggleExpand)
            .testTag("player_card_${player.id}"),
        shape = MaterialTheme.shapes.medium,
        color = CarbonSurface,
        border = BorderStroke(
            width = if (isExpanded) 1.4.dp else 1.dp,
            color = if (isExpanded) accentColor.copy(alpha = 0.65f) else BorderSubtle
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PlayerAvatar(
                    headshotUrl = player.headshotUrl,
                    name = player.name,
                    jersey = player.jersey,
                    accentColor = accentColor,
                    size = 44.dp
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = player.name,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (player.highlightTag.isNotBlank()) {
                            Spacer(Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = AmberGold.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = player.highlightTag,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = AmberGold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = buildString {
                            append(player.teamName)
                            if (player.jersey.isNotBlank()) append(" • #${player.jersey}")
                            if (player.position.isNotBlank()) append(" • ${player.position}")
                            if (player.age > 0) append(" • ${player.age} años")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (isExpanded) "Ocultar historial" else "Ver últimos partidos",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Current match stats strip (if LIVE or POST match)
            val cur = player.currentMatchStats
            if (showCurrentMatchStats && cur != null) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = accentColor.copy(alpha = 0.08f),
                    border = BorderStroke(0.75.dp, accentColor.copy(alpha = 0.3f))
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "En este partido",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = accentColor
                            )
                            Text(
                                text = when {
                                    cur.starter -> "Titular"
                                    cur.subbedIn -> "Ingresó de cambio"
                                    else -> "Convocado"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        MatchStatChipsRow(line = cur)
                    }
                }
            }

            // Season statistics strip
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MiniPlayerStatBox(
                    label = "PJ",
                    value = "${player.seasonAppearances}",
                    accent = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                MiniPlayerStatBox(
                    label = "Goles",
                    value = "${player.seasonGoals}",
                    accent = TurfEmerald,
                    modifier = Modifier.weight(1f)
                )
                MiniPlayerStatBox(
                    label = "Asist.",
                    value = "${player.seasonAssists}",
                    accent = TacticalCyan,
                    modifier = Modifier.weight(1f)
                )
                MiniPlayerStatBox(
                    label = if (player.position == "POR") "Ataj." else "Al Arco",
                    value = if (player.position == "POR") "${player.seasonSaves}" else "${player.seasonShotsOnTarget}/${player.seasonShots}",
                    accent = AmberGold,
                    modifier = Modifier.weight(1f)
                )
                MiniPlayerStatBox(
                    label = "Faltas",
                    value = "${player.seasonFouls}",
                    accent = if (player.seasonYellowCards > 0 || player.seasonRedCards > 0) LiveCrimson else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
            }

            if (!isExpanded && player.recentMatches.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                val recGoals = player.recentMatches.sumOf { it.goals }
                val recAssists = player.recentMatches.sumOf { it.assists }
                val recShotsOnTarget = player.recentMatches.sumOf { it.shotsOnTarget }
                Text(
                    text = "Anteriores (${player.recentMatches.size} PJ): $recGoals G • $recAssists A • $recShotsOnTarget al arco (toca para ver partido a partido)",
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor
                )
            }

            // Expandable previous matches match-by-match performance
            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    HorizontalDivider(color = BorderSubtle)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Cómo le ha ido en partidos anteriores",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = accentColor
                    )
                    Spacer(Modifier.height(6.dp))

                    if (player.recentMatches.isEmpty()) {
                        Text(
                            text = "Sin registros individuales recientes para este jugador en los últimos partidos.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            player.recentMatches.forEach { prev ->
                                PlayerPreviousMatchRow(line = prev)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerPreviousMatchRow(line: PlayerMatchStatLine) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = CarbonElevated,
        border = BorderStroke(0.75.dp, BorderSubtle)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${if (line.isHomeMatch) "vs" else "@"} ${line.opponentName}",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (line.dateDisplay.isNotBlank()) {
                        Text(
                            text = line.dateDisplay,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = CarbonSurface
                    ) {
                        Text(
                            text = line.matchScoreDisplay.ifBlank { "-" },
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = TurfEmerald,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when {
                        line.starter -> "Titular"
                        line.subbedIn -> "Suplente (Ingresó)"
                        else -> "Participó"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (line.starter) TacticalCyan else MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (line.yellowCards > 0 || line.redCards > 0) {
                    Text(
                        text = buildString {
                            if (line.yellowCards > 0) append("${line.yellowCards} Amarilla ")
                            if (line.redCards > 0) append("${line.redCards} Roja")
                        }.trim(),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (line.redCards > 0) LiveCrimson else AmberGold
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            MatchStatChipsRow(line = line)
        }
    }
}

@Composable
private fun MatchStatChipsRow(line: PlayerMatchStatLine) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        StatTagPill(
            text = "Goles: ${line.goals}",
            accent = if (line.goals > 0) TurfEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
            highlighted = line.goals > 0,
            modifier = Modifier.weight(1f)
        )
        StatTagPill(
            text = "Asist: ${line.assists}",
            accent = if (line.assists > 0) TacticalCyan else MaterialTheme.colorScheme.onSurfaceVariant,
            highlighted = line.assists > 0,
            modifier = Modifier.weight(1f)
        )
        val shotText = if (line.saves > 0 && line.shots == 0) {
            "Ataj: ${line.saves}"
        } else {
            "Tir: ${line.shotsOnTarget}/${line.shots}"
        }
        StatTagPill(
            text = shotText,
            accent = if (line.shotsOnTarget > 0 || line.saves > 0) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant,
            highlighted = line.shotsOnTarget > 0 || line.saves >= 3,
            modifier = Modifier.weight(1f)
        )
        val extraText = if (line.totalPasses > 0) {
            "Pas: ${line.accuratePasses}/${line.totalPasses}"
        } else {
            "Falt: ${line.foulsCommitted}"
        }
        StatTagPill(
            text = extraText,
            accent = MaterialTheme.colorScheme.onSurfaceVariant,
            highlighted = false,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun StatTagPill(
    text: String,
    accent: Color,
    highlighted: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(7.dp),
        color = if (highlighted) accent.copy(alpha = 0.16f) else CarbonSurface,
        border = BorderStroke(0.5.dp, if (highlighted) accent.copy(alpha = 0.5f) else BorderSubtle)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Medium
            ),
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
        )
    }
}
