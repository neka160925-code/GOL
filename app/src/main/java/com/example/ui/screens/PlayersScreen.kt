package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.example.data.FeaturedPlayerSummary
import com.example.data.LeagueCategory
import com.example.data.LeagueTeamOption
import com.example.data.SportMode
import com.example.data.SupportedLeagues
import com.example.ui.components.FeaturedPlayersCarousel
import com.example.ui.components.PlayerComparisonModalSheet
import com.example.ui.components.PlayerDetailStatCard
import com.example.ui.components.PlayersListShimmerSkeleton
import com.example.ui.components.TeamCrest
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.TacticalCyan
import com.example.ui.theme.TurfEmerald
import com.example.ui.theme.TurfEmeraldContainer
import com.example.ui.theme.cyberPitchBorderBrush
import com.example.viewmodel.PlayerAiUiState
import com.example.viewmodel.PlayerPositionFilter
import com.example.viewmodel.PlayersUiState

@Composable
fun PlayersScreen(
    uiState: PlayersUiState,
    onSelectLeagueCategory: (LeagueCategory) -> Unit = {},
    onSelectLeague: (String) -> Unit,
    onSelectTeam: (LeagueTeamOption) -> Unit,
    onSelectPositionFilter: (PlayerPositionFilter) -> Unit,
    onSearchChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onAnalyzePlayerWithAi: (FeaturedPlayerSummary) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    var expandedPlayerId by remember(uiState.selectedTeam?.teamId) {
        mutableStateOf<String?>(null)
    }
    var showCompareSheet by remember(uiState.selectedTeam?.teamId) {
        mutableStateOf(false)
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Jugadores & Figuras",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = buildString {
                        append(SupportedLeagues.bySlug(uiState.selectedLeagueSlug).name)
                        uiState.selectedTeam?.let { append(" • ${it.shortName}") }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TurfEmerald,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onRefresh()
                },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("players_refresh_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Actualizar jugadores",
                    tint = TurfEmerald
                )
            }
        }

        // Category Selector (Soccer only)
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
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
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

        // League Selector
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
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectLeague(league.slug)
                    },
                    label = { Text(league.shortName, style = MaterialTheme.typography.labelLarge) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = TurfEmeraldContainer,
                        selectedLabelColor = TurfEmerald,
                        containerColor = CarbonSurface,
                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier.testTag("players_league_${league.slug}")
                )
            }
        }

        // Club Selector
        val safeTeams = remember(uiState.teams) {
            uiState.teams.distinctBy { it.teamId.ifBlank { "${it.leagueSlug}_${it.name}" } }
        }
        if (safeTeams.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(
                    items = safeTeams,
                    key = { idx, team -> "players_team_${team.teamId.ifBlank { team.name }}_$idx" },
                    contentType = { _, _ -> "club_chip" }
                ) { _, team ->
                    val selected = uiState.selectedTeam?.teamId == team.teamId
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectTeam(team)
                            }
                            .testTag("players_team_${team.teamId}"),
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) TurfEmeraldContainer else CarbonSurface,
                        border = BorderStroke(
                            1.dp,
                            if (selected) TurfEmerald else TacticalCyan.copy(alpha = 0.35f)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TeamCrest(
                                logoUrl = team.logoUrl,
                                abbreviation = team.shortName.take(3),
                                size = 20.dp,
                                accentColor = if (selected) TurfEmerald else TacticalCyan
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = team.shortName,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (selected) TurfEmerald else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        if (uiState.isLoadingTeams || uiState.isLoadingPlayers) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = TurfEmerald,
                trackColor = CarbonElevated
            )
        }

        when {
            uiState.isLoadingPlayers && uiState.overview == null -> {
                PlayersListShimmerSkeleton()
            }

            uiState.errorMessage != null && uiState.overview == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = uiState.errorMessage,
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(12.dp))
                        OutlinedButton(onClick = onRefresh) {
                            Text("Reintentar")
                        }
                    }
                }
            }

            else -> {
                val overview = uiState.overview
                val featured = overview?.featuredPlayers.orEmpty()
                val players = uiState.filteredPlayers

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (featured.isNotEmpty()) {
                        item(key = "featured_players_carousel", contentType = "featured_players_carousel") {
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.EmojiEvents,
                                        contentDescription = null,
                                        tint = AmberGold,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Jugadores Destacados",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = if (uiState.selectedSport == SportMode.AMERICAN_FOOTBALL) {
                                        "Líderes del equipo por yardas, touchdowns, recepciones y capturas recientes"
                                    } else {
                                        "Figuras del club por goles, asistencias, remates e impacto reciente"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(8.dp))
                                FeaturedPlayersCarousel(
                                    players = featured,
                                    selectedPlayerId = expandedPlayerId,
                                    onSelectPlayer = { player ->
                                        expandedPlayerId = if (expandedPlayerId == player.id) null else player.id
                                    },
                                    accentProvider = { TurfEmerald }
                                )
                            }
                        }
                    }

                    // Search + position filters
                    item(key = "players_search_filters", contentType = "players_search_filters") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = uiState.searchQuery,
                                onValueChange = onSearchChange,
                                placeholder = {
                                    Text(
                                        text = "Buscar jugador o dorsal...",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.Search, contentDescription = null, tint = TurfEmerald)
                                },
                                trailingIcon = {
                                    if (uiState.searchQuery.isNotBlank()) {
                                        IconButton(onClick = { onSearchChange("") }) {
                                            Icon(Icons.Default.Clear, contentDescription = "Limpiar búsqueda")
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = TurfEmerald,
                                    unfocusedBorderColor = TacticalCyan.copy(alpha = 0.42f),
                                    focusedContainerColor = CarbonSurface,
                                    unfocusedContainerColor = CarbonSurface
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("players_search_input")
                            )

                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(
                                    items = PlayerPositionFilter.entriesForSport(uiState.selectedSport),
                                    key = { it.name },
                                    contentType = { "position_filter_chip" }
                                ) { filter ->
                                    val selected = uiState.positionFilter == filter
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSelectPositionFilter(filter)
                                        },
                                        label = { Text(filter.label, style = MaterialTheme.typography.labelMedium) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = TacticalCyan.copy(alpha = 0.2f),
                                            selectedLabelColor = TacticalCyan,
                                            containerColor = CarbonSurface,
                                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        ),
                                        modifier = Modifier.testTag("players_filter_${filter.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    }

                    item(key = "players_section_header", contentType = "players_section_header") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Estadísticas del Plantel (${players.size})",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            val allSquad = overview?.allPlayers.orEmpty()
                            if (allSquad.size >= 2 && SupportedLeagues.bySlug(uiState.selectedLeagueSlug).sport != SportMode.AMERICAN_FOOTBALL) {
                                OutlinedButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        showCompareSheet = true
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    border = BorderStroke(1.dp, cyberPitchBorderBrush(0.75f)),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = CarbonSurface,
                                        contentColor = TurfEmerald
                                    ),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("players_compare_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CompareArrows,
                                        contentDescription = "Comparar Jugadores",
                                        tint = TurfEmerald,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = "Comparar Jugadores",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = TurfEmerald
                                    )
                                }
                            }
                        }
                    }

                    if (players.isEmpty()) {
                        item(key = "players_empty_state", contentType = "players_empty_state") {
                            Surface(
                                shape = MaterialTheme.shapes.large,
                                color = CarbonSurface,
                                border = BorderStroke(1.dp, cyberPitchBorderBrush(0.48f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PersonSearch,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(34.dp)
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = "Sin jugadores que coincidan con el filtro actual.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    } else {
                        val safePlayers = players.distinctBy { "${it.teamId}_${it.id.ifBlank { it.name }}" }
                        itemsIndexed(
                            items = safePlayers,
                            key = { idx, p -> "pl_${p.teamId}_${p.id.ifBlank { p.name }}_$idx" },
                            contentType = { _, _ -> "player_stat_card" }
                        ) { _, player ->
                            val playerAiKey = "${player.teamId}_${player.id}"
                            PlayerDetailStatCard(
                                player = player,
                                accentColor = TurfEmerald,
                                showCurrentMatchStats = false,
                                isExpanded = expandedPlayerId == player.id,
                                onToggleExpand = {
                                    expandedPlayerId = if (expandedPlayerId == player.id) null else player.id
                                },
                                playerAiState = uiState.playerAiStates[playerAiKey] ?: PlayerAiUiState.Idle,
                                onAnalyzeWithAi = { onAnalyzePlayerWithAi(player) }
                            )
                        }
                    }

                    item(key = "players_bottom_spacer", contentType = "bottom_spacer") { Spacer(Modifier.height(16.dp)) }
                }

                if (showCompareSheet && overview != null && overview.allPlayers.size >= 2) {
                    PlayerComparisonModalSheet(
                        players = overview.allPlayers,
                        initialPlayerA = overview.allPlayers.firstOrNull(),
                        initialPlayerB = overview.allPlayers.drop(1).firstOrNull(),
                        onDismiss = { showCompareSheet = false }
                    )
                }
            }
        }
    }
}
