package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.FavoriteTeamCalendarData
import com.example.data.LeagueTeamOption
import com.example.data.RecentTeamMatch
import com.example.data.SupportedLeagues
import com.example.data.TeamAlertFilter
import com.example.data.TeamScheduledFixture
import com.example.ui.components.CompactAiShimmerCard
import com.example.ui.components.FavoriteClubCalendarShimmerContent
import com.example.ui.components.LivePulseBadge
import com.example.ui.components.ShimmerBlock
import com.example.ui.components.TeamCrest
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
import com.example.viewmodel.FavoritesCalendarUiState
import com.example.viewmodel.TeamAiSummaryUiState

@Composable
fun FavoritosCalendarScreen(
    uiState: FavoritesCalendarUiState,
    favoriteTeamIds: Set<String>,
    teamAlertFilters: Map<String, TeamAlertFilter> = emptyMap(),
    onSearchChange: (String) -> Unit,
    onToggleFavoriteTeam: (LeagueTeamOption) -> Unit,
    onToggleTeamAlertGoals: (String) -> Unit = {},
    onToggleTeamAlertLineup: (String) -> Unit = {},
    onToggleTeamAlertStartEnd: (String) -> Unit = {},
    autoPinFavoriteLiveBar: Boolean = true,
    onSetAutoPinFavoriteLiveBar: (Boolean) -> Unit = {},
    onRefreshAll: () -> Unit,
    onRefreshTeam: (LeagueTeamOption) -> Unit,
    onGenerateTeamAiSummary: (String) -> Unit,
    onFixtureClick: (TeamScheduledFixture) -> Unit,
    onOpenAlertSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    Column(modifier = modifier.fillMaxSize()) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = "Favoritos y Calendario",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (uiState.favoriteTeams.isEmpty()) {
                        "Sigue clubes con ⭐ para ver sus próximos 5 partidos"
                    } else {
                        "${uiState.favoriteTeams.size} clubes seguidos • Próximos 5 juegos y racha"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TurfEmerald,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onOpenAlertSettings,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("fav_tab_alerts_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.NotificationsActive,
                        contentDescription = "Configurar alertas y ligas favoritas",
                        tint = AmberGold
                    )
                }
                IconButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onRefreshAll()
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("fav_tab_refresh_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Actualizar calendarios de favoritos",
                        tint = TurfEmerald
                    )
                }
            }
        }

        if (uiState.isRefreshingAll) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = TurfEmerald,
                trackColor = CarbonElevated
            )
        }

        // Club Search Bar to follow clubs directly
        OutlinedTextField(
            value = uiState.clubSearchQuery,
            onValueChange = onSearchChange,
            placeholder = {
                Text(
                    text = "Buscar club para seguir (Toluca, América, Real Madrid...)",
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            leadingIcon = {
                Icon(Icons.Default.Search, contentDescription = null)
            },
            trailingIcon = {
                if (uiState.clubSearchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(Icons.Default.Close, contentDescription = "Limpiar búsqueda de club")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = CarbonSurface,
                unfocusedContainerColor = CarbonSurface,
                focusedBorderColor = TurfEmerald,
                unfocusedBorderColor = TacticalCyan.copy(alpha = 0.42f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .testTag("fav_club_search_input")
        )

        Spacer(Modifier.height(8.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            val isSearching = uiState.clubSearchQuery.trim().length >= 2
            if (isSearching) {
                item(key = "club_search_results", contentType = "club_search_results") {
                    ClubSearchResultsCard(
                        query = uiState.clubSearchQuery.trim(),
                        results = uiState.clubSearchResults,
                        isSearching = uiState.isSearchingClubs,
                        favoriteTeamIds = favoriteTeamIds,
                        onToggleFavoriteTeam = onToggleFavoriteTeam
                    )
                }
            }

            if (uiState.favoriteTeams.isEmpty()) {
                item(key = "favorites_empty_state", contentType = "favorites_empty_state") {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = CarbonSurface,
                        border = BorderStroke(1.dp, cyberPitchBorderBrush(0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Star,
                                contentDescription = null,
                                tint = AmberGold,
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "Aún no sigues ningún club favorito",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Busca cualquier club arriba (Toluca, Palmeiras, América, Real Madrid...) o toca la estrella ⭐ junto al nombre de cualquier equipo en las listas de partidos.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(14.dp))
                            OutlinedButton(onClick = onOpenAlertSettings) {
                                Icon(
                                    imageVector = Icons.Default.NotificationsActive,
                                    contentDescription = null,
                                    tint = AmberGold,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Configurar alertas y ligas")
                            }
                        }
                    }
                }
            } else {
                item(key = "fav_auto_pin_live_bar_card", contentType = "fav_auto_pin_live_bar_card") {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = CarbonSurface,
                        border = BorderStroke(
                            1.dp,
                            if (autoPinFavoriteLiveBar) TurfEmerald.copy(alpha = 0.55f) else BorderSubtle
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.PushPin,
                                contentDescription = null,
                                tint = if (autoPinFavoriteLiveBar) TurfEmerald else TacticalCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = "📌 Marcador Fijo automático (⭐)",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Fija el marcador oscuro en la barra al iniciar un juego de tus favoritos",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = autoPinFavoriteLiveBar,
                                onCheckedChange = onSetAutoPinFavoriteLiveBar,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = PitchObsidian,
                                    checkedTrackColor = TurfEmerald,
                                    uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    uncheckedTrackColor = CarbonElevated
                                ),
                                modifier = Modifier.testTag("fav_tab_auto_pin_live_bar_switch")
                            )
                        }
                    }
                }

                val safeFavoriteTeams = uiState.favoriteTeams.distinctBy { it.teamId.ifBlank { it.name } }
                itemsIndexed(
                    items = safeFavoriteTeams,
                    key = { idx, team -> "fav_team_card_${team.teamId.ifBlank { team.name }}_$idx" },
                    contentType = { _, _ -> "fav_team_calendar_card" }
                ) { _, team ->
                    val calendarData = uiState.calendarsByTeamId[team.teamId]
                        ?: FavoriteTeamCalendarData(team = team, isLoading = true)
                    val aiState = uiState.aiSummariesByTeamId[team.teamId] ?: TeamAiSummaryUiState.Idle
                    val alertFilter = teamAlertFilters[team.teamId] ?: TeamAlertFilter()
                    FavoriteClubCalendarCard(
                        data = calendarData,
                        aiState = aiState,
                        alertFilter = alertFilter,
                        onToggleAlertGoals = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleTeamAlertGoals(team.teamId)
                        },
                        onToggleAlertLineup = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleTeamAlertLineup(team.teamId)
                        },
                        onToggleAlertStartEnd = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleTeamAlertStartEnd(team.teamId)
                        },
                        onUnfavorite = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onToggleFavoriteTeam(team)
                        },
                        onRefreshTeam = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onRefreshTeam(team)
                        },
                        onGenerateAiSummary = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onGenerateTeamAiSummary(team.teamId)
                        },
                        onFixtureClick = { fixture ->
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onFixtureClick(fixture)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ClubSearchResultsCard(
    query: String,
    results: List<LeagueTeamOption>,
    isSearching: Boolean,
    favoriteTeamIds: Set<String>,
    onToggleFavoriteTeam: (LeagueTeamOption) -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = CarbonSurface,
        border = BorderStroke(1.dp, TacticalCyan.copy(alpha = 0.60f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Resultados para \"$query\"",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = TacticalCyan
                )
                if (isSearching) {
                    ShimmerBlock(
                        modifier = Modifier.width(64.dp).height(14.dp),
                        shape = RoundedCornerShape(999.dp),
                        accentColor = TurfEmerald
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            if (!isSearching && results.isEmpty()) {
                Text(
                    text = "No se encontraron clubes con ese nombre. Prueba con otro término (ej. Toluca, Palmeiras, Madrid).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    results.forEach { team ->
                        val isFav = team.teamId in favoriteTeamIds
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isFav) AmberGold.copy(alpha = 0.12f) else CarbonElevated,
                            border = BorderStroke(
                                1.dp,
                                if (isFav) AmberGold.copy(alpha = 0.65f) else BorderSubtle
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TeamCrest(
                                    logoUrl = team.logoUrl,
                                    abbreviation = team.shortName.take(3).uppercase(),
                                    size = 34.dp,
                                    accentColor = if (isFav) AmberGold else TurfEmerald
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = team.name,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val leagueTitle = team.leagueSlug.takeIf { it.isNotBlank() && it != "all" }
                                        ?.let { SupportedLeagues.bySlug(it).name }
                                        ?: "Club de Fútbol"
                                    Text(
                                        text = leagueTitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { onToggleFavoriteTeam(team) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("fav_search_toggle_${team.teamId}")
                                ) {
                                    Icon(
                                        imageVector = if (isFav) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                        contentDescription = if (isFav) {
                                            "Quitar ${team.shortName} de favoritos"
                                        } else {
                                            "Guardar ${team.shortName} en favoritos"
                                        },
                                        tint = if (isFav) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FavoriteClubCalendarCard(
    data: FavoriteTeamCalendarData,
    aiState: TeamAiSummaryUiState,
    alertFilter: TeamAlertFilter,
    onToggleAlertGoals: () -> Unit,
    onToggleAlertLineup: () -> Unit,
    onToggleAlertStartEnd: () -> Unit,
    onUnfavorite: () -> Unit,
    onRefreshTeam: () -> Unit,
    onGenerateAiSummary: () -> Unit,
    onFixtureClick: (TeamScheduledFixture) -> Unit
) {
    val team = data.team
    Surface(
        shape = MaterialTheme.shapes.large,
        color = CarbonSurface,
        border = BorderStroke(1.dp, cyberPitchBorderBrush(0.62f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("fav_club_card_${team.teamId}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            TurfEmerald.copy(alpha = 0.08f),
                            CarbonSurface,
                            TacticalCyan.copy(alpha = 0.08f)
                        )
                    )
                )
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                // Club Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TeamCrest(
                        logoUrl = team.logoUrl,
                        abbreviation = team.shortName.take(3).uppercase(),
                        size = 44.dp,
                        accentColor = TurfEmerald
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = team.name,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val leagueLabel = team.leagueSlug.takeIf { it.isNotBlank() && it != "all" }
                            ?.let { SupportedLeagues.bySlug(it).name }
                            ?: "Calendario multitorneo"
                        Text(
                            text = leagueLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = TacticalCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onRefreshTeam,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("fav_club_refresh_${team.teamId}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Actualizar ${team.shortName}",
                            tint = TacticalCyan,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onUnfavorite,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("fav_club_star_${team.teamId}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = "Quitar ${team.shortName} de favoritos",
                            tint = AmberGold
                        )
                    }
                }

                // Per-team configurable notification filter chips (persisted in DataStore)
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        text = "ALERTAS DEL CLUB",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 10.sp,
                            letterSpacing = 0.6.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TeamAlertFilterChip(
                            label = "⚽ Goles",
                            selected = alertFilter.notifyGoals,
                            accentColor = TurfEmerald,
                            onClick = onToggleAlertGoals,
                            testTagValue = "fav_alert_goals_${team.teamId}"
                        )
                        TeamAlertFilterChip(
                            label = "📋 XI Titular",
                            selected = alertFilter.notifyLineup,
                            accentColor = TacticalCyan,
                            onClick = onToggleAlertLineup,
                            testTagValue = "fav_alert_lineup_${team.teamId}"
                        )
                        TeamAlertFilterChip(
                            label = "🏁 Inicio y Final",
                            selected = alertFilter.notifyStartEnd,
                            accentColor = AmberGold,
                            onClick = onToggleAlertStartEnd,
                            testTagValue = "fav_alert_start_end_${team.teamId}"
                        )
                    }
                }

                if (data.isLoading && data.recentMatches.isEmpty() && data.upcomingMatches.isEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    FavoriteClubCalendarShimmerContent()
                } else if (data.isLoading) {
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp),
                        color = TurfEmerald,
                        trackColor = CarbonElevated
                    )
                }

                if (data.errorMessage != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = data.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = LiveCrimson
                    )
                }

                // Last 5 games streak (ej. G-E-G-G-P)
                Spacer(Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = PitchObsidian.copy(alpha = 0.72f),
                    border = BorderStroke(0.75.dp, BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "RACHA ÚLTIMOS 5 JUEGOS",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.6.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (data.streakDisplay.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = CarbonElevated,
                                    border = BorderStroke(0.75.dp, TurfEmerald.copy(alpha = 0.55f))
                                ) {
                                    Text(
                                        text = data.streakDisplay,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.ExtraBold,
                                            letterSpacing = 0.8.sp
                                        ),
                                        color = TurfEmerald,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        if (data.recentMatches.isEmpty() && !data.isLoading) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Sin resultados recientes registrados en la API para este club.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else if (data.recentMatches.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    data.recentMatches.reversed().forEach { rm ->
                                        StreakResultPill(match = rm)
                                    }
                                }
                                Text(
                                    text = "${data.avgGoalsFor} GF • ${data.avgGoalsAgainst} GC",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = TacticalCyan
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            val safeRecentMatches = remember(data.recentMatches) {
                                data.recentMatches.distinctBy {
                                    it.eventId.ifBlank { "${it.dateDisplay}_${it.opponentName}_${it.teamGoals}_${it.opponentGoals}" }
                                }
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                itemsIndexed(
                                    items = safeRecentMatches,
                                    key = { idx, rm -> "rec_${team.teamId}_${rm.eventId.ifBlank { rm.opponentName }}_$idx" },
                                    contentType = { _, _ -> "recent_fixture_pill" }
                                ) { _, rm ->
                                    val badgeColor = when (rm.resultLetter) {
                                        "G" -> TurfEmerald
                                        "E" -> AmberGold
                                        else -> LiveCrimson
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = CarbonElevated,
                                        border = BorderStroke(0.75.dp, badgeColor.copy(alpha = 0.45f))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Text(
                                                text = rm.resultLetter,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                                color = badgeColor
                                            )
                                            Text(
                                                text = "${rm.teamGoals}-${rm.opponentGoals}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "${if (rm.isHome) "vs" else "@"} ${rm.opponentName}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Next 5 Scheduled Matches
                Spacer(Modifier.height(12.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CalendarMonth,
                        contentDescription = null,
                        tint = TacticalCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "PRÓXIMOS 5 PARTIDOS PROGRAMADOS",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.6.sp
                        ),
                        color = TacticalCyan
                    )
                }
                Spacer(Modifier.height(8.dp))

                if (data.upcomingMatches.isEmpty() && !data.isLoading) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = PitchObsidian.copy(alpha = 0.55f),
                        border = BorderStroke(0.75.dp, BorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.SportsSoccer,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Sin próximos compromisos confirmados en este calendario.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        data.upcomingMatches.forEach { fixture ->
                            ScheduledFixtureRow(
                                fixture = fixture,
                                onClick = { onFixtureClick(fixture) }
                            )
                        }
                    }
                }

                // Quick AI Summary Button & Card
                Spacer(Modifier.height(14.dp))
                when (aiState) {
                    is TeamAiSummaryUiState.Idle -> {
                        Button(
                            onClick = onGenerateAiSummary,
                            enabled = !data.isLoading,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = TurfEmeraldContainer,
                                contentColor = TurfEmerald
                            ),
                            border = BorderStroke(1.dp, TurfEmerald.copy(alpha = 0.60f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("fav_ai_summary_btn_${team.teamId}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Resumen rápido IA: cómo llega al próximo partido",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    is TeamAiSummaryUiState.Loading -> {
                        CompactAiShimmerCard(
                            message = "Generando resumen táctico de ${team.shortName} con Gemini Flash...",
                            accentColor = TurfEmerald
                        )
                    }

                    is TeamAiSummaryUiState.Error -> {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = LiveCrimson.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, LiveCrimson.copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = aiState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LiveCrimson
                                )
                                Spacer(Modifier.height(6.dp))
                                OutlinedButton(onClick = onGenerateAiSummary) {
                                    Text("Reintentar resumen IA")
                                }
                            }
                        }
                    }

                    is TeamAiSummaryUiState.Success -> {
                        val s = aiState.summary
                        val badgeColor = when (s.formMomentumBadge) {
                            "En Racha" -> TurfEmerald
                            "Sólido" -> TacticalCyan
                            "Irregular" -> AmberGold
                            else -> LiveCrimson
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = PitchObsidian.copy(alpha = 0.85f),
                            border = BorderStroke(1.dp, cyberPitchBorderBrush(0.75f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("fav_ai_summary_card_${team.teamId}")
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.AutoAwesome,
                                            contentDescription = null,
                                            tint = TurfEmerald,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "Radiografía IA Flash",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                            color = TurfEmerald
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = badgeColor.copy(alpha = 0.16f),
                                        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.65f))
                                    ) {
                                        Text(
                                            text = s.formMomentumBadge,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = badgeColor,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }

                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = s.headline,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = s.summary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.90f)
                                )
                                Spacer(Modifier.height(8.dp))
                                HorizontalDivider(color = BorderSubtle.copy(alpha = 0.6f))
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = "Siguiente compromiso: ${s.nextMatchOutlook}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = TacticalCyan
                                )
                                Spacer(Modifier.height(4.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Dato clave: ${s.keyDataPoint}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AmberGold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = onGenerateAiSummary,
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Refresh,
                                            contentDescription = "Regenerar resumen IA",
                                            tint = TurfEmerald,
                                            modifier = Modifier.size(18.dp)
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
}

@Composable
private fun StreakResultPill(match: RecentTeamMatch) {
    val bgColor = when (match.resultLetter) {
        "G" -> TurfEmerald.copy(alpha = 0.22f)
        "E" -> AmberGold.copy(alpha = 0.22f)
        else -> LiveCrimson.copy(alpha = 0.22f)
    }
    val fgColor = when (match.resultLetter) {
        "G" -> TurfEmerald
        "E" -> AmberGold
        else -> LiveCrimson
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bgColor,
        border = BorderStroke(1.dp, fgColor.copy(alpha = 0.70f))
    ) {
        Text(
            text = match.resultLetter,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
            color = fgColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun ScheduledFixtureRow(
    fixture: TeamScheduledFixture,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = CarbonElevated,
        border = BorderStroke(
            1.dp,
            if (fixture.isLive) LiveCrimson.copy(alpha = 0.65f) else BorderSubtle
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("fav_fixture_${fixture.eventId}")
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (fixture.stageLabel.isNotBlank()) {
                        "${fixture.leagueName} • ${fixture.stageLabel}"
                    } else {
                        fixture.leagueName
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = TacticalCyan,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                if (fixture.isLive) {
                    LivePulseBadge(label = "EN VIVO ${fixture.liveScoreDisplay}")
                } else {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = PitchObsidian.copy(alpha = 0.85f),
                        border = BorderStroke(0.75.dp, TurfEmerald.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = "${fixture.localDateDisplay} • ${fixture.localTimeDisplay}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = TurfEmerald,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(7.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TeamCrest(
                        logoUrl = fixture.homeTeamLogo,
                        abbreviation = fixture.homeTeamName.take(3).uppercase(),
                        size = 24.dp,
                        accentColor = TurfEmerald
                    )
                    Text(
                        text = fixture.homeTeamName,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = if (fixture.isHome) FontWeight.ExtraBold else FontWeight.SemiBold
                        ),
                        color = if (fixture.isHome) TurfEmerald else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = if (fixture.isLive && fixture.liveScoreDisplay.isNotBlank()) {
                        fixture.liveScoreDisplay
                    } else {
                        "vs"
                    },
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = if (fixture.isLive) LiveCrimson else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )

                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End
                ) {
                    Text(
                        text = fixture.awayTeamName,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = if (!fixture.isHome) FontWeight.ExtraBold else FontWeight.SemiBold
                        ),
                        color = if (!fixture.isHome) TacticalCyan else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.End
                    )
                    Spacer(Modifier.width(6.dp))
                    TeamCrest(
                        logoUrl = fixture.awayTeamLogo,
                        abbreviation = fixture.awayTeamName.take(3).uppercase(),
                        size = 24.dp,
                        accentColor = TacticalCyan
                    )
                }
            }
        }
    }
}

@Composable
private fun TeamAlertFilterChip(
    label: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    testTagValue: String
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (selected) accentColor.copy(alpha = 0.18f) else PitchObsidian.copy(alpha = 0.7f),
        border = BorderStroke(
            width = if (selected) 1.25.dp else 1.dp,
            color = if (selected) accentColor.copy(alpha = 0.85f) else BorderSubtle
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .testTag(testTagValue)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                    fontSize = 11.sp
                ),
                color = if (selected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            if (selected) {
                Text(
                    text = "✓",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 10.5.sp
                    ),
                    color = accentColor
                )
            }
        }
    }
}

