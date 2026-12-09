package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.LeagueCategory
import com.example.data.LeagueTeamOption
import com.example.data.SportMode
import com.example.data.StandingRow
import com.example.data.SupportedLeagues
import com.example.ui.components.StandingsShimmerSkeleton
import com.example.ui.components.TeamCrest
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.LiveCrimson
import com.example.ui.theme.TacticalCyan
import com.example.ui.theme.TurfEmerald
import com.example.ui.theme.TurfEmeraldContainer
import com.example.ui.theme.cyberPitchBorderBrush
import com.example.viewmodel.StandingsUiState

@Composable
fun StandingsScreen(
    uiState: StandingsUiState,
    onSelectLeagueCategory: (LeagueCategory) -> Unit = {},
    onSelectLeague: (String) -> Unit,
    onRefresh: () -> Unit,
    favoriteTeamIds: Set<String> = emptySet(),
    onToggleFavoriteTeam: (LeagueTeamOption) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Tablas de Posiciones",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = SupportedLeagues.bySlug(uiState.selectedLeagueSlug).name,
                    style = MaterialTheme.typography.bodySmall,
                    color = TurfEmerald
                )
            }
            IconButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onRefresh()
                },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("standings_refresh_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Actualizar tabla",
                    tint = TurfEmerald
                )
            }
        }

        if (uiState.selectedSport == SportMode.SOCCER) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    items = LeagueCategory.entries,
                    key = { it.name },
                    contentType = { "category_chip" }
                ) { category ->
                    val selected = uiState.selectedLeagueCategory == category
                    FilterChip(
                        selected = selected,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectLeagueCategory(category)
                        },
                        label = {
                            Text(
                                text = category.label,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = TacticalCyan.copy(alpha = 0.2f),
                            selectedLabelColor = TacticalCyan,
                            containerColor = CarbonElevated,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
        }

        val visibleLeagues = SupportedLeagues.leaguesFor(uiState.selectedSport, uiState.selectedLeagueCategory)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(
                items = visibleLeagues,
                key = { it.slug },
                contentType = { "league_chip" }
            ) { league ->
                val selected = uiState.selectedLeagueSlug == league.slug
                FilterChip(
                    selected = selected,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectLeague(league.slug)
                    },
                    label = { Text(league.shortName, style = MaterialTheme.typography.labelLarge) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = TurfEmeraldContainer,
                        selectedLabelColor = TurfEmerald,
                        containerColor = CarbonSurface,
                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier.testTag("standings_league_${league.slug}")
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        when {
            uiState.isLoading -> {
                StandingsShimmerSkeleton()
            }

            uiState.errorMessage != null && uiState.rows.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(uiState.errorMessage, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(12.dp))
                        OutlinedButton(onClick = onRefresh) { Text("Reintentar") }
                    }
                }
            }

            uiState.rows.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = "No hay tabla disponible para este torneo actualmente.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }

            else -> {
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    shape = MaterialTheme.shapes.large,
                    color = CarbonSurface,
                    border = BorderStroke(1.dp, cyberPitchBorderBrush(0.55f))
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Table Header
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(CarbonElevated)
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("#", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(26.dp))
                            Text("Equipo", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                            Text("PJ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(28.dp), textAlign = TextAlign.Center)
                            Text("G", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(26.dp), textAlign = TextAlign.Center)
                            Text("E", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(26.dp), textAlign = TextAlign.Center)
                            Text("P", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(26.dp), textAlign = TextAlign.Center)
                            Text("DG", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(34.dp), textAlign = TextAlign.Center)
                            Text("PTS", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = TurfEmerald, modifier = Modifier.width(34.dp), textAlign = TextAlign.End)
                            Spacer(Modifier.width(28.dp))
                        }
                        HorizontalDivider(color = BorderSubtle)

                        val safeRows = remember(uiState.rows) {
                            uiState.rows.distinctBy {
                                "${it.groupName}_${it.teamId.ifBlank { it.teamName }}_${it.rank}"
                            }
                        }
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 12.dp)
                        ) {
                            itemsIndexed(
                                items = safeRows,
                                key = { idx, row -> "st_${row.groupName}_${row.teamId.ifBlank { row.teamName }}_$idx" },
                                contentType = { _, _ -> "standing_row" }
                            ) { _, row ->
                                val isFav = row.teamId in favoriteTeamIds
                                StandingTableRow(
                                    row = row,
                                    totalCount = uiState.rows.size,
                                    isFavorite = isFav,
                                    onToggleFavorite = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onToggleFavoriteTeam(
                                            LeagueTeamOption(
                                                teamId = row.teamId,
                                                name = row.teamName,
                                                shortName = row.shortName,
                                                logoUrl = row.logoUrl,
                                                rank = row.rank,
                                                leagueSlug = uiState.selectedLeagueSlug
                                            )
                                        )
                                    }
                                )
                                HorizontalDivider(color = BorderSubtle.copy(alpha = 0.45f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StandingTableRow(
    row: StandingRow,
    totalCount: Int,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit
) {
    val zoneColor = when {
        row.rank <= 4 -> TurfEmerald
        row.rank <= 6 -> TacticalCyan
        totalCount >= 14 && row.rank >= totalCount - 2 -> LiveCrimson
        else -> MaterialTheme.colorScheme.surfaceVariant
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 10.dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.width(26.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(16.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(zoneColor)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = "${row.rank}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TeamCrest(
                logoUrl = row.logoUrl,
                abbreviation = row.shortName.take(3),
                size = 22.dp,
                accentColor = zoneColor
            )
            Spacer(Modifier.width(8.dp))
            Column {
                Text(
                    text = row.shortName,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${row.goalsFor}:${row.goalsAgainst} (${String.format("%.1f", row.goalsForPerGame)}/p)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Text("${row.played}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(28.dp), textAlign = TextAlign.Center)
        Text("${row.wins}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(26.dp), textAlign = TextAlign.Center)
        Text("${row.draws}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(26.dp), textAlign = TextAlign.Center)
        Text("${row.losses}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(26.dp), textAlign = TextAlign.Center)
        Text(
            text = if (row.goalDiff > 0) "+${row.goalDiff}" else "${row.goalDiff}",
            style = MaterialTheme.typography.bodySmall,
            color = when {
                row.goalDiff > 0 -> TurfEmerald
                row.goalDiff < 0 -> LiveCrimson
                else -> AmberGold
            },
            modifier = Modifier.width(34.dp),
            textAlign = TextAlign.Center
        )
        Text(
            text = "${row.points}",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.width(34.dp),
            textAlign = TextAlign.End
        )
        IconButton(
            onClick = onToggleFavorite,
            modifier = Modifier
                .size(28.dp)
                .testTag("standing_fav_${row.teamId}")
        ) {
            Icon(
                imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                contentDescription = if (isFavorite) "Quitar ${row.shortName} de favoritos" else "Seguir a ${row.shortName}",
                tint = if (isFavorite) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
