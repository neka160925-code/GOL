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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.DateFilterOption
import com.example.data.EventKind
import com.example.data.FootballMatch
import com.example.data.LeagueCategory
import com.example.data.MatchStatus
import com.example.data.SupportedLeagues
import com.example.ui.components.KnockoutStageBadge
import com.example.ui.components.LivePulseBadge
import com.example.ui.components.ProbabilityTriBar
import com.example.ui.components.TeamCrest
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.LiveCrimson
import com.example.ui.theme.TacticalCyan
import com.example.ui.theme.TurfEmerald
import com.example.ui.theme.TurfEmeraldContainer
import com.example.viewmodel.MatchStatusFilter
import com.example.viewmodel.MatchesUiState

@Composable
fun MatchesScreen(
    uiState: MatchesUiState,
    onSelectLeagueCategory: (LeagueCategory) -> Unit = {},
    onSelectLeague: (String) -> Unit,
    onSelectDate: (DateFilterOption) -> Unit,
    onSelectStatusFilter: (MatchStatusFilter) -> Unit,
    onSearchChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onMatchClick: (FootballMatch) -> Unit,
    onOpenFavoritesAlerts: () -> Unit = {},
    onOpenAccuracyHistory: () -> Unit = {},
    parlayCount: Int = 0,
    onOpenParlayBuilder: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val leagues = listOf(SupportedLeagues.ALL) + SupportedLeagues.byCategory(uiState.selectedLeagueCategory)
    val totalFavCount = uiState.favoriteTeamIds.size + uiState.favoriteLeagueSlugs.size

    Column(modifier = modifier.fillMaxSize()) {
        // Top Header: Title + action buttons on row 1; Live pulse badge + status on row 2 so nothing is ever squished
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "GolMetrics",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onOpenParlayBuilder,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("matches_parlay_btn")
                    ) {
                        if (parlayCount > 0) {
                            BadgedBox(
                                badge = {
                                    Badge(containerColor = TurfEmerald) {
                                        Text("$parlayCount", color = MaterialTheme.colorScheme.onPrimary)
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Layers,
                                    contentDescription = "Evaluador de combinadas",
                                    tint = TurfEmerald
                                )
                            }
                        } else {
                            Icon(
                                imageVector = Icons.Default.Layers,
                                contentDescription = "Evaluador de combinadas",
                                tint = TurfEmerald
                            )
                        }
                    }
                    IconButton(
                        onClick = onOpenAccuracyHistory,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("matches_accuracy_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.FactCheck,
                            contentDescription = "Historial de aciertos",
                            tint = TacticalCyan
                        )
                    }
                    IconButton(
                        onClick = onOpenFavoritesAlerts,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("matches_favorites_btn")
                    ) {
                        if (totalFavCount > 0) {
                            BadgedBox(
                                badge = {
                                    Badge(containerColor = AmberGold) {
                                        Text("$totalFavCount", color = MaterialTheme.colorScheme.onTertiary)
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.NotificationsActive,
                                    contentDescription = "Favoritos y alertas",
                                    tint = AmberGold
                                )
                            }
                        } else {
                            Icon(
                                imageVector = Icons.Default.NotificationsActive,
                                contentDescription = "Favoritos y alertas",
                                tint = AmberGold
                            )
                        }
                    }
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("matches_refresh_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Actualizar partidos",
                            tint = TurfEmerald
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 8.dp, top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (uiState.liveCount > 0) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { onSelectStatusFilter(MatchStatusFilter.LIVE) }
                            .testTag("header_live_badge")
                    ) {
                        LivePulseBadge(label = "${uiState.liveCount} EN VIVO")
                    }
                }
                Text(
                    text = if (uiState.lastUpdatedText.isNotBlank()) {
                        "Datos reales • Actualizado ${uiState.lastUpdatedText}"
                    } else {
                        "Estadísticas y predicciones en tiempo real"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (uiState.isRefreshing) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = TurfEmerald,
                trackColor = CarbonElevated
            )
        }

        // Search input
        OutlinedTextField(
            value = uiState.searchQuery,
            onValueChange = onSearchChange,
            placeholder = {
                Text(
                    text = "Buscar equipo o liga...",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            leadingIcon = {
                Icon(Icons.Default.Search, contentDescription = null)
            },
            trailingIcon = {
                if (uiState.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(Icons.Default.Close, contentDescription = "Limpiar búsqueda")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = CarbonSurface,
                unfocusedContainerColor = CarbonSurface,
                focusedBorderColor = TurfEmerald,
                unfocusedBorderColor = BorderSubtle
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .testTag("matches_search_input")
        )

        Spacer(Modifier.height(10.dp))

        // League Category Selector (Todas, Nacionales, Copas Int., Selecciones)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(LeagueCategory.entries, key = { it.name }) { category ->
                val selected = uiState.selectedLeagueCategory == category
                FilterChip(
                    selected = selected,
                    onClick = { onSelectLeagueCategory(category) },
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
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = BorderSubtle,
                        selectedBorderColor = TacticalCyan.copy(alpha = 0.6f)
                    ),
                    modifier = Modifier.testTag("league_category_${category.name}")
                )
            }
        }

        Spacer(Modifier.height(4.dp))

        // League Chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(leagues, key = { it.slug }) { league ->
                val selected = uiState.selectedLeagueSlug == league.slug
                FilterChip(
                    selected = selected,
                    onClick = { onSelectLeague(league.slug) },
                    label = {
                        Text(
                            text = league.shortName,
                            style = MaterialTheme.typography.labelLarge
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = TurfEmeraldContainer,
                        selectedLabelColor = TurfEmerald,
                        containerColor = CarbonSurface,
                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = BorderSubtle,
                        selectedBorderColor = TurfEmerald.copy(alpha = 0.6f)
                    ),
                    modifier = Modifier.testTag("league_chip_${league.slug}")
                )
            }
        }

        // Date & Status Chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(DateFilterOption.entries) { opt ->
                val selected = uiState.selectedDateOption == opt
                FilterChip(
                    selected = selected,
                    onClick = { onSelectDate(opt) },
                    label = { Text(opt.label, style = MaterialTheme.typography.labelMedium) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        selectedLabelColor = TacticalCyan,
                        containerColor = CarbonElevated,
                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier.testTag("date_chip_${opt.name}")
                )
            }
            items(MatchStatusFilter.entries) { statusOpt ->
                val selected = uiState.selectedStatusFilter == statusOpt
                FilterChip(
                    selected = selected,
                    onClick = { onSelectStatusFilter(statusOpt) },
                    label = {
                        val suffix = when {
                            statusOpt == MatchStatusFilter.FAVORITES && uiState.favoriteCount > 0 -> " (${uiState.favoriteCount})"
                            statusOpt == MatchStatusFilter.LIVE && uiState.liveCount > 0 -> " (${uiState.liveCount})"
                            statusOpt == MatchStatusFilter.FINISHED && uiState.finishedCount > 0 -> " (${uiState.finishedCount})"
                            statusOpt == MatchStatusFilter.KNOCKOUT && uiState.knockoutCount > 0 -> " (${uiState.knockoutCount})"
                            else -> ""
                        }
                        Text("${statusOpt.label}$suffix", style = MaterialTheme.typography.labelMedium)
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = when (statusOpt) {
                            MatchStatusFilter.FAVORITES -> AmberGold.copy(alpha = 0.22f)
                            MatchStatusFilter.LIVE -> LiveCrimson.copy(alpha = 0.2f)
                            MatchStatusFilter.FINISHED -> TurfEmeraldContainer
                            MatchStatusFilter.KNOCKOUT -> AmberGold.copy(alpha = 0.2f)
                            else -> MaterialTheme.colorScheme.tertiaryContainer
                        },
                        selectedLabelColor = when (statusOpt) {
                            MatchStatusFilter.LIVE -> LiveCrimson
                            MatchStatusFilter.FINISHED -> TurfEmerald
                            else -> AmberGold
                        },
                        containerColor = CarbonElevated,
                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier.testTag("status_chip_${statusOpt.name}")
                )
            }
        }

        Spacer(Modifier.height(4.dp))

        // Match list / Loading / Empty
        when {
            uiState.isLoading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = TurfEmerald)
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Cargando partidos y estadísticas...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            uiState.errorMessage != null && uiState.matches.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.SportsSoccer,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = uiState.errorMessage,
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(14.dp))
                        OutlinedButton(onClick = onRefresh) {
                            Text("Reintentar")
                        }
                    }
                }
            }

            uiState.filteredMatches.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.SportsSoccer,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = when (uiState.selectedStatusFilter) {
                                MatchStatusFilter.KNOCKOUT -> "Sin cruces de eliminación en este filtro."
                                MatchStatusFilter.FAVORITES -> "Sin partidos de tus favoritos en esta fecha."
                                else -> "No hay partidos para este filtro."
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = when (uiState.selectedStatusFilter) {
                                MatchStatusFilter.KNOCKOUT -> "No se detectaron partidos de octavos, cuartos, semifinal o final en estas fechas. Prueba 'Próx. 5 días' o 'Todas las Ligas'."
                                MatchStatusFilter.FAVORITES -> "Toca la campana/estrella arriba para elegir ligas favoritas o sigue equipos en Tablas o Detalle del Partido."
                                else -> "Prueba seleccionar 'Próx. 5 días' o cambiar a 'Todas las Ligas'."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val isMultiDay = uiState.selectedDateOption == DateFilterOption.NEXT_DAYS ||
                        uiState.selectedDateOption == DateFilterOption.PAST_WEEK
                    if (isMultiDay) {
                        val groupedByDay = uiState.filteredMatches.groupBy {
                            it.localDateDisplay.ifBlank { "Fecha por confirmar" }
                        }
                        groupedByDay.forEach { (dayLabel, dayMatches) ->
                            item(key = "day_hdr_$dayLabel") {
                                MatchListSectionHeader(
                                    title = dayLabel.uppercase(),
                                    count = dayMatches.size,
                                    accent = if (uiState.selectedDateOption == DateFilterOption.NEXT_DAYS) TacticalCyan else TurfEmerald
                                )
                            }
                            items(dayMatches, key = { "${it.leagueSlug}_${it.id}" }) { match ->
                                val isFav = match.homeTeam.id in uiState.favoriteTeamIds ||
                                    match.awayTeam.id in uiState.favoriteTeamIds ||
                                    match.leagueSlug in uiState.favoriteLeagueSlugs
                                MatchCard(
                                    match = match,
                                    isFavorite = isFav,
                                    onClick = { onMatchClick(match) }
                                )
                            }
                        }
                    } else if (uiState.selectedDateOption == DateFilterOption.TODAY) {
                        val groupedByStatus = uiState.filteredMatches.groupBy { it.status }
                        val showStatusHeaders = groupedByStatus.size > 1
                        groupedByStatus.forEach { (status, statusMatches) ->
                            if (showStatusHeaders) {
                                val (title, accent) = when (status) {
                                    MatchStatus.LIVE -> "EN VIVO AHORA" to LiveCrimson
                                    MatchStatus.PRE -> "PRÓXIMOS HOY" to TacticalCyan
                                    MatchStatus.POST -> "FINALIZADOS HOY" to TurfEmerald
                                }
                                item(key = "status_hdr_${status.name}") {
                                    MatchListSectionHeader(
                                        title = title,
                                        count = statusMatches.size,
                                        accent = accent
                                    )
                                }
                            }
                            items(statusMatches, key = { "${it.leagueSlug}_${it.id}" }) { match ->
                                val isFav = match.homeTeam.id in uiState.favoriteTeamIds ||
                                    match.awayTeam.id in uiState.favoriteTeamIds ||
                                    match.leagueSlug in uiState.favoriteLeagueSlugs
                                MatchCard(
                                    match = match,
                                    isFavorite = isFav,
                                    onClick = { onMatchClick(match) }
                                )
                            }
                        }
                    } else {
                        val firstDate = uiState.filteredMatches.firstOrNull()?.localDateDisplay.orEmpty()
                        val headerTitle = when (uiState.selectedDateOption) {
                            DateFilterOption.YESTERDAY -> if (firstDate.isNotBlank()) "AYER • ${firstDate.uppercase()}" else "AYER"
                            DateFilterOption.TOMORROW -> if (firstDate.isNotBlank()) "MAÑANA • ${firstDate.uppercase()}" else "MAÑANA"
                            else -> firstDate.uppercase()
                        }
                        if (headerTitle.isNotBlank()) {
                            item(key = "single_day_hdr") {
                                MatchListSectionHeader(
                                    title = headerTitle,
                                    count = uiState.filteredMatches.size,
                                    accent = if (uiState.selectedDateOption == DateFilterOption.TOMORROW) TacticalCyan else TurfEmerald
                                )
                            }
                        }
                        items(uiState.filteredMatches, key = { "${it.leagueSlug}_${it.id}" }) { match ->
                            val isFav = match.homeTeam.id in uiState.favoriteTeamIds ||
                                match.awayTeam.id in uiState.favoriteTeamIds ||
                                match.leagueSlug in uiState.favoriteLeagueSlugs
                            MatchCard(
                                match = match,
                                isFavorite = isFav,
                                onClick = { onMatchClick(match) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MatchListSectionHeader(
    title: String,
    count: Int,
    accent: Color
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = CarbonElevated.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Schedule,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.7.sp,
                    color = accent
                )
            }
            Text(
                text = if (count == 1) "1 partido" else "$count partidos",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun MatchCard(
    match: FootballMatch,
    isFavorite: Boolean = false,
    onClick: () -> Unit
) {
    val isLive = match.status == MatchStatus.LIVE
    val borderColor = when {
        isLive -> LiveCrimson.copy(alpha = 0.6f)
        isFavorite -> AmberGold.copy(alpha = 0.55f)
        else -> BorderSubtle
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .testTag("match_card_${match.id}"),
        shape = MaterialTheme.shapes.large,
        color = CarbonSurface,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = if (isLive) 4.dp else 1.dp
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Card Header: League + Status / Time
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    if (isFavorite) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = "Partido favorito",
                            tint = AmberGold,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        text = match.leagueName,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isFavorite) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                when (match.status) {
                    MatchStatus.LIVE -> LivePulseBadge(label = "EN VIVO • ${match.statusDetail}")
                    MatchStatus.POST -> Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = CarbonElevated
                    ) {
                        val datePrefix = if (match.localDateDisplay.isNotBlank()) "${match.localDateDisplay} • " else ""
                        Text(
                            text = "$datePrefix${match.statusDetail}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TurfEmerald,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    MatchStatus.PRE -> Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = CarbonElevated
                    ) {
                        Text(
                            text = "${match.localDateDisplay} • ${match.localTimeDisplay}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TacticalCyan,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            if (match.isKnockoutStage && match.stageLabel.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                KnockoutStageBadge(stageLabel = match.stageLabel)
            }

            Spacer(Modifier.height(12.dp))

            val isPost = match.status == MatchStatus.POST
            val hScore = match.homeTeam.score ?: 0
            val aScore = match.awayTeam.score ?: 0
            val homeWon = isPost && hScore > aScore
            val awayWon = isPost && aScore > hScore

            // Teams & Score Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Home Team
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TeamCrest(
                        logoUrl = match.homeTeam.logoUrl,
                        abbreviation = match.homeTeam.abbreviation,
                        size = 38.dp,
                        accentColor = TurfEmerald
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = match.homeTeam.shortName,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (homeWon) TurfEmerald else if (awayWon) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val rankTxt = match.homeStanding?.let { "#${it.rank}" }
                            ?: match.homeTeam.recordSummary
                        if (rankTxt.isNotBlank()) {
                            Text(
                                text = rankTxt,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Score / VS Box
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CarbonElevated,
                    border = BorderStroke(
                        1.dp,
                        when {
                            isLive -> LiveCrimson.copy(alpha = 0.4f)
                            isPost -> TurfEmerald.copy(alpha = 0.35f)
                            else -> BorderSubtle
                        }
                    ),
                    modifier = Modifier.padding(horizontal = 8.dp)
                ) {
                    val centerText = if (match.status == MatchStatus.PRE) {
                        "VS"
                    } else {
                        "$hScore - $aScore"
                    }
                    Text(
                        text = centerText,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = when {
                            isLive -> LiveCrimson
                            isPost -> TurfEmerald
                            else -> MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }

                // Away Team
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End
                ) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = match.awayTeam.shortName,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (awayWon) TacticalCyan else if (homeWon) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.End
                        )
                        val rankTxt = match.awayStanding?.let { "#${it.rank}" }
                            ?: match.awayTeam.recordSummary
                        if (rankTxt.isNotBlank()) {
                            Text(
                                text = rankTxt,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    TeamCrest(
                        logoUrl = match.awayTeam.logoUrl,
                        abbreviation = match.awayTeam.abbreviation,
                        size = 38.dp,
                        accentColor = TacticalCyan
                    )
                }
            }

            // Goal scorers preview on finished / live matches when available
            val goalScorers = match.events.filter {
                it.kind == EventKind.GOAL || it.kind == EventKind.PENALTY_GOAL || it.kind == EventKind.OWN_GOAL
            }
            if ((isPost || isLive) && goalScorers.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                val summaryGoals = goalScorers.take(4).joinToString(" • ") { ev ->
                    val scorer = ev.playerName.ifBlank {
                        if (ev.isHome) match.homeTeam.abbreviation else match.awayTeam.abbreviation
                    }
                    "$scorer ${ev.minuteDisplay}"
                }
                Text(
                    text = "⚽ $summaryGoals",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.height(12.dp))

            // Instant Poisson Probability Tri-Bar
            ProbabilityTriBar(
                prediction = match.prediction,
                homeShortName = match.homeTeam.abbreviation,
                awayShortName = match.awayTeam.abbreviation,
                compact = true
            )

            Spacer(Modifier.height(8.dp))

            // Bottom Forecast Strip: xG + Pick
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Analytics,
                        contentDescription = null,
                        tint = AmberGold,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = match.prediction.recommendedMarket,
                        style = MaterialTheme.typography.labelSmall,
                        color = AmberGold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "xG ${match.prediction.expectedHomeGoals} - ${match.prediction.expectedAwayGoals}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
