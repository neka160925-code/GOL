package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.FootballMatch
import com.example.data.InjuredPlayerInfo
import com.example.data.PlayerInjuryStatus
import com.example.data.SportMode
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonHighlight
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.LiveCrimson
import com.example.ui.theme.TacticalCyan
import com.example.ui.theme.TurfEmerald
import com.example.ui.theme.cyberPitchBorderBrush

@Composable
fun HeadToHeadSection(
    match: FootballMatch,
    modifier: Modifier = Modifier
) {
    val h2h = match.headToHead
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("h2h_section"),
        shape = MaterialTheme.shapes.large,
        color = CarbonSurface,
        border = BorderStroke(1.dp, TacticalCyan.copy(alpha = 0.50f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.CompareArrows,
                    contentDescription = null,
                    tint = TacticalCyan,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Cara a Cara (Últimos 5 Duelos Directos)",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(Modifier.height(4.dp))

            if (h2h == null || h2h.matches.isEmpty()) {
                Text(
                    text = "Sin enfrentamientos directos recientes registrados entre ${match.homeTeam.shortName} y ${match.awayTeam.shortName}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    text = "Últimos ${h2h.matches.take(5).size} enfrentamientos directos registrados",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))

                // Wins / Draws / Losses bar
                val total = (h2h.homeWins + h2h.draws + h2h.awayWins).coerceAtLeast(1)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${match.homeTeam.shortName}: ${h2h.homeWins}G",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = TurfEmerald
                    )
                    Text(
                        text = "Empates: ${h2h.draws}",
                        style = MaterialTheme.typography.labelSmall,
                        color = AmberGold
                    )
                    Text(
                        text = "${match.awayTeam.shortName}: ${h2h.awayWins}G",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = TacticalCyan
                    )
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(CarbonHighlight),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight((h2h.homeWins.toFloat() / total).coerceAtLeast(0.06f))
                            .fillMaxHeight()
                            .background(TurfEmerald)
                    )
                    Box(
                        modifier = Modifier
                            .weight((h2h.draws.toFloat() / total).coerceAtLeast(0.06f))
                            .fillMaxHeight()
                            .background(AmberGold)
                    )
                    Box(
                        modifier = Modifier
                            .weight((h2h.awayWins.toFloat() / total).coerceAtLeast(0.06f))
                            .fillMaxHeight()
                            .background(TacticalCyan)
                    )
                }

                val isAmerican = match.sport == SportMode.AMERICAN_FOOTBALL
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MetricPill(
                        label = if (isAmerican) "Prom. Pts" else "Prom. Goles",
                        value = "${h2h.avgTotalGoals}/p",
                        accent = TurfEmerald,
                        modifier = Modifier.weight(1f)
                    )
                    MetricPill(
                        label = if (isAmerican) "+44.5 Pts" else "Más 2.5",
                        value = "${h2h.over25RatePct}%",
                        accent = AmberGold,
                        modifier = Modifier.weight(1f)
                    )
                    MetricPill(
                        label = if (isAmerican) "Ambos ≥14" else "Ambos Marcan",
                        value = "${h2h.bttsRatePct}%",
                        accent = TacticalCyan,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = BorderSubtle)
                Spacer(Modifier.height(8.dp))

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    h2h.matches.forEach { m ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = CarbonElevated,
                            border = BorderStroke(0.75.dp, BorderSubtle)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${m.homeTeamName} vs ${m.awayTeamName}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val sub = listOfNotNull(
                                        m.dateDisplay.takeIf { it.isNotBlank() },
                                        m.competitionName.takeIf { it.isNotBlank() }
                                    ).joinToString(" • ")
                                    if (sub.isNotBlank()) {
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = CarbonSurface
                                ) {
                                    Text(
                                        text = "${m.homeScore} - ${m.awayScore}",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = when (m.winnerTeamId) {
                                            match.homeTeam.id -> TurfEmerald
                                            match.awayTeam.id -> TacticalCyan
                                            else -> AmberGold
                                        },
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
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
fun InjuriesAndSuspensionsSection(
    match: FootballMatch,
    modifier: Modifier = Modifier
) {
    val homeList = match.homeInjuries
    val awayList = match.awayInjuries
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("injuries_section"),
        shape = MaterialTheme.shapes.large,
        color = CarbonSurface,
        border = BorderStroke(1.dp, cyberPitchBorderBrush(0.48f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.MedicalServices,
                    contentDescription = null,
                    tint = LiveCrimson,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Bajas, Lesionados y Suspendidos",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(Modifier.height(4.dp))

            if (homeList.isEmpty() && awayList.isEmpty()) {
                Text(
                    text = "Sin lesionados ni suspendidos reportados hasta el momento para este encuentro.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    text = "Ausencias reportadas consideradas en el análisis táctico",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))

                if (homeList.isNotEmpty()) {
                    TeamInjuriesGroup(
                        teamTitle = match.homeTeam.shortName,
                        injuries = homeList,
                        accent = TurfEmerald
                    )
                }
                if (homeList.isNotEmpty() && awayList.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                }
                if (awayList.isNotEmpty()) {
                    TeamInjuriesGroup(
                        teamTitle = match.awayTeam.shortName,
                        injuries = awayList,
                        accent = TacticalCyan
                    )
                }
            }
        }
    }
}

@Composable
private fun TeamInjuriesGroup(
    teamTitle: String,
    injuries: List<InjuredPlayerInfo>,
    accent: androidx.compose.ui.graphics.Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "$teamTitle (${injuries.size})",
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = accent
        )
        injuries.forEach { inj ->
            val badgeColor = when (inj.status) {
                PlayerInjuryStatus.OUT, PlayerInjuryStatus.SUSPENDED -> LiveCrimson
                PlayerInjuryStatus.DOUBTFUL -> AmberGold
                PlayerInjuryStatus.DAY_TO_DAY -> TacticalCyan
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = CarbonElevated,
                border = BorderStroke(0.75.dp, BorderSubtle)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PlayerAvatar(
                        headshotUrl = inj.headshotUrl,
                        name = inj.playerName,
                        jersey = inj.jersey,
                        accentColor = badgeColor,
                        size = 34.dp
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = inj.playerName,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = buildString {
                                if (inj.position.isNotBlank()) append("${inj.position} • ")
                                append(inj.reason)
                                if (inj.returnDateDisplay.isNotBlank()) append(" (Retorno est.: ${inj.returnDateDisplay})")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = badgeColor.copy(alpha = 0.16f),
                        border = BorderStroke(0.5.dp, badgeColor.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = inj.status.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = badgeColor,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
