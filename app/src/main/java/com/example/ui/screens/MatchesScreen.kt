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
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SportsFootball
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.foundation.background
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.DateFilterOption
import com.example.data.EventKind
import com.example.data.FootballMatch
import com.example.data.LeagueCategory
import com.example.data.LeagueTeamOption
import com.example.data.MatchStatus
import com.example.data.SportMode
import com.example.data.SupportedLeagues
import com.example.notifications.ReminderActionResult
import com.example.ui.components.AmericanFootballLinesRow
import com.example.ui.components.AmericanFootballLiveSituationStrip
import com.example.ui.components.AmericanFootballQuarterTable
import com.example.ui.components.KnockoutStageBadge
import com.example.ui.components.LivePulseBadge
import com.example.ui.components.MatchesListShimmerSkeleton
import com.example.ui.components.ProbabilityTriBar
import com.example.ui.components.ShimmerBlock
import com.example.ui.components.TeamCrest
import com.example.ui.components.resolveAmericanRecordText
import com.example.ui.components.TopDailyOpportunitiesCard
import com.example.ui.components.computeTopDailyOpportunities
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.LiveCrimson
import com.example.ui.theme.PitchObsidian
import com.example.ui.theme.TacticalCyan
import com.example.ui.theme.TacticalCyanContainer
import com.example.ui.theme.TurfEmerald
import com.example.ui.theme.TurfEmeraldContainer
import com.example.ui.theme.cyberPitchBorderBrush
import com.example.viewmodel.MatchStatusFilter
import com.example.viewmodel.MatchesUiState
import kotlinx.coroutines.launch

@Composable
fun MatchesScreen(
    uiState: MatchesUiState,
    onSelectSport: (SportMode) -> Unit = {},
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
    onToggleMatchPreAlert: (FootballMatch) -> ReminderActionResult = { ReminderActionResult(false, "") },
    onToggleFavoriteTeam: (LeagueTeamOption) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var pendingBellMatch by remember { mutableStateOf<FootballMatch?>(null) }

    fun toggleFavoriteWithHaptic(team: LeagueTeamOption) {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        onToggleFavoriteTeam(team)
    }

    fun executeBellToggle(match: FootballMatch) {
        val result = onToggleMatchPreAlert(match)
        if (result.message.isNotBlank()) {
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(result.message)
            }
        }
    }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val match = pendingBellMatch
        pendingBellMatch = null
        if (granted && match != null) {
            executeBellToggle(match)
        } else if (!granted) {
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar("Activa el permiso de notificaciones para programar alertas de partidos.")
            }
        }
    }

    fun handleBellClick(match: FootballMatch) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (match.status != MatchStatus.PRE) {
            executeBellToggle(match)
            return
        }
        val hasPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else true

        if (hasPerm) {
            executeBellToggle(match)
        } else {
            pendingBellMatch = match
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val leagues = listOf(SupportedLeagues.allChipFor(uiState.selectedSport)) +
        SupportedLeagues.leaguesFor(uiState.selectedSport, uiState.selectedLeagueCategory)
    val totalFavCount = uiState.favoriteTeamIds.size + uiState.favoriteLeagueSlugs.size

    Box(modifier = modifier.fillMaxSize()) {
    Column(modifier = Modifier.fillMaxSize()) {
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
                    text = buildAnnotatedString {
                        append("TactiQ ")
                        withStyle(
                            SpanStyle(
                                color = TurfEmerald,
                                fontWeight = FontWeight.ExtraBold
                            )
                        ) {
                            append("AI")
                        }
                    },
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
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onRefresh()
                        },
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

        // Clean Top Sport Selector (⚽ Fútbol Soccer vs 🏈 Fútbol Americano NFL / NCAA)
        SportModeSelectorBar(
            selectedSport = uiState.selectedSport,
            onSelectSport = { sport ->
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSelectSport(sport)
            },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        )

        Spacer(Modifier.height(6.dp))

        // Search input
        OutlinedTextField(
            value = uiState.searchQuery,
            onValueChange = onSearchChange,
            placeholder = {
                Text(
                    text = if (uiState.selectedSport == SportMode.AMERICAN_FOOTBALL) {
                        "Buscar equipo NFL o NCAA..."
                    } else {
                        "Buscar equipo o liga..."
                    },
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
                unfocusedBorderColor = TacticalCyan.copy(alpha = 0.42f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .testTag("matches_search_input")
        )

        Spacer(Modifier.height(10.dp))

        // League Category Selector (Soccer only: Todas, Nacionales, Copas Int., Selecciones)
        if (uiState.selectedSport == SportMode.SOCCER) {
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
        }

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

        val isSearchActive = uiState.searchQuery.trim().length >= 2
        val hasSearchExtras = isSearchActive && (
            uiState.searchMatchedTeams.isNotEmpty() ||
                uiState.extraSearchUpcomingMatches.isNotEmpty() ||
                uiState.isSearchingMatchesAndTeams
            )

        if (uiState.isShowingCachedData) {
            CachedDataBanner(
                timestampText = uiState.cachedDataTimestampText,
                onRefresh = onRefresh,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        // Match list / Loading / Empty
        val emptySportIcon = if (uiState.selectedSport == SportMode.AMERICAN_FOOTBALL) {
            Icons.Default.SportsFootball
        } else {
            Icons.Default.SportsSoccer
        }
        when {
            uiState.isLoading -> {
                MatchesListShimmerSkeleton(isLive = false)
            }

            uiState.errorMessage != null && uiState.matches.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = emptySportIcon,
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

            uiState.filteredMatches.isEmpty() && !hasSearchExtras -> {
                Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = emptySportIcon,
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
                                MatchStatusFilter.KNOCKOUT -> "No se detectaron partidos de eliminación en estas fechas. Prueba 'Próx. 14 días' o 'Todas las Ligas'."
                                MatchStatusFilter.FAVORITES -> "Toca la estrella ⭐ junto a cualquier equipo o configura ligas favoritas en Favoritos."
                                else -> "Prueba seleccionar 'Próx. 14 días' o cambiar de competición."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            else -> {
                val topOpportunities = remember(uiState.filteredMatches) {
                    computeTopDailyOpportunities(uiState.filteredMatches, limit = 3)
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (isSearchActive && (uiState.isSearchingMatchesAndTeams || uiState.searchMatchedTeams.isNotEmpty())) {
                        item(key = "search_clubs_strip") {
                            SearchClubsFavoriteStrip(
                                query = uiState.searchQuery.trim(),
                                clubs = uiState.searchMatchedTeams,
                                favoriteTeamIds = uiState.favoriteTeamIds,
                                isSearching = uiState.isSearchingMatchesAndTeams,
                                onToggleFavoriteTeam = ::toggleFavoriteWithHaptic
                            )
                        }
                    }

                    if (!isSearchActive && topOpportunities.isNotEmpty()) {
                        item(key = "top_daily_opportunities") {
                            TopDailyOpportunitiesCard(
                                opportunities = topOpportunities,
                                onMatchClick = onMatchClick
                            )
                        }
                    }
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
                                    favoriteTeamIds = uiState.favoriteTeamIds,
                                    isReminderScheduled = match.id in uiState.scheduledAlertMatchIds,
                                    onBellClick = { handleBellClick(match) },
                                    onToggleFavoriteTeam = ::toggleFavoriteWithHaptic,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onMatchClick(match)
                                    }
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
                                    favoriteTeamIds = uiState.favoriteTeamIds,
                                    isReminderScheduled = match.id in uiState.scheduledAlertMatchIds,
                                    onBellClick = { handleBellClick(match) },
                                    onToggleFavoriteTeam = ::toggleFavoriteWithHaptic,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onMatchClick(match)
                                    }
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
                        if (headerTitle.isNotBlank() && uiState.filteredMatches.isNotEmpty()) {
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
                                favoriteTeamIds = uiState.favoriteTeamIds,
                                isReminderScheduled = match.id in uiState.scheduledAlertMatchIds,
                                onBellClick = { handleBellClick(match) },
                                onToggleFavoriteTeam = onToggleFavoriteTeam,
                                onClick = { onMatchClick(match) }
                            )
                        }
                    }

                    if (isSearchActive && uiState.extraSearchUpcomingMatches.isNotEmpty()) {
                        item(key = "search_upcoming_hdr") {
                            MatchListSectionHeader(
                                title = "PRÓXIMOS PARTIDOS ENCONTRADOS (14 DÍAS E INT.)",
                                count = uiState.extraSearchUpcomingMatches.size,
                                accent = TacticalCyan
                            )
                        }
                        items(
                            uiState.extraSearchUpcomingMatches,
                            key = { "search_up_${it.leagueSlug}_${it.id}" }
                        ) { match ->
                            val isFav = match.homeTeam.id in uiState.favoriteTeamIds ||
                                match.awayTeam.id in uiState.favoriteTeamIds ||
                                match.leagueSlug in uiState.favoriteLeagueSlugs
                            MatchCard(
                                match = match,
                                isFavorite = isFav,
                                favoriteTeamIds = uiState.favoriteTeamIds,
                                isReminderScheduled = match.id in uiState.scheduledAlertMatchIds,
                                onBellClick = { handleBellClick(match) },
                                onToggleFavoriteTeam = onToggleFavoriteTeam,
                                onClick = { onMatchClick(match) }
                            )
                        }
                    }
                }
            }
        }
    }
    SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    )
    }
}

@Composable
private fun SportModeSelectorBar(
    selectedSport: SportMode,
    onSelectSport: (SportMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = CarbonSurface,
        border = BorderStroke(1.dp, BorderSubtle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val soccerSelected = selectedSport == SportMode.SOCCER
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onSelectSport(SportMode.SOCCER) }
                    .testTag("sport_selector_soccer"),
                shape = RoundedCornerShape(10.dp),
                color = if (soccerSelected) TurfEmeraldContainer else Color.Transparent,
                border = if (soccerSelected) BorderStroke(1.dp, TurfEmerald.copy(alpha = 0.72f)) else null
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.SportsSoccer,
                        contentDescription = null,
                        tint = if (soccerSelected) TurfEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "⚽ Fútbol Soccer",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (soccerSelected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (soccerSelected) TurfEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            val nflSelected = selectedSport == SportMode.AMERICAN_FOOTBALL
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onSelectSport(SportMode.AMERICAN_FOOTBALL) }
                    .testTag("sport_selector_american_football"),
                shape = RoundedCornerShape(10.dp),
                color = if (nflSelected) TacticalCyanContainer else Color.Transparent,
                border = if (nflSelected) BorderStroke(1.dp, TacticalCyan.copy(alpha = 0.72f)) else null
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.SportsFootball,
                        contentDescription = null,
                        tint = if (nflSelected) TacticalCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "🏈 NFL / NCAA",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (nflSelected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (nflSelected) TacticalCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun CachedDataBanner(
    timestampText: String,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("cached_data_banner"),
        shape = RoundedCornerShape(10.dp),
        color = CarbonElevated,
        border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Default.CloudOff,
                    contentDescription = null,
                    tint = AmberGold,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    text = if (timestampText.isNotBlank()) {
                        "Mostrando datos guardados ($timestampText)"
                    } else {
                        "Mostrando datos guardados"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = AmberGold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = "Reintentar",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = TacticalCyan,
                modifier = Modifier
                    .clickable(onClick = onRefresh)
                    .padding(start = 8.dp, top = 2.dp, bottom = 2.dp)
            )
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
        color = CarbonElevated.copy(alpha = 0.80f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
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
private fun SearchClubsFavoriteStrip(
    query: String,
    clubs: List<LeagueTeamOption>,
    favoriteTeamIds: Set<String>,
    isSearching: Boolean,
    onToggleFavoriteTeam: (LeagueTeamOption) -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = CarbonSurface,
        border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.50f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = null,
                        tint = AmberGold,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Clubes para \"$query\" (toca ⭐ para seguir)",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = AmberGold
                    )
                }
                if (isSearching) {
                    ShimmerBlock(
                        modifier = Modifier
                            .width(42.dp)
                            .height(14.dp),
                        shape = RoundedCornerShape(999.dp),
                        accentColor = TurfEmerald
                    )
                }
            }
            if (clubs.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(clubs, key = { "search_club_${it.teamId}" }) { team ->
                        val isFav = team.teamId in favoriteTeamIds
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isFav) AmberGold.copy(alpha = 0.14f) else CarbonElevated,
                            border = BorderStroke(
                                1.dp,
                                if (isFav) AmberGold.copy(alpha = 0.70f) else BorderSubtle
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TeamCrest(
                                    logoUrl = team.logoUrl,
                                    abbreviation = team.shortName.take(3).uppercase(),
                                    size = 28.dp,
                                    accentColor = if (isFav) AmberGold else TurfEmerald
                                )
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.width(108.dp)) {
                                    Text(
                                        text = team.shortName,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val leagueLabel = team.leagueSlug.takeIf { it.isNotBlank() && it != "all" }
                                        ?.let { SupportedLeagues.bySlug(it).shortName }
                                        ?: "Club"
                                    Text(
                                        text = leagueLabel,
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
                                        .testTag("search_club_star_${team.teamId}")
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

@Composable
private fun MatchCard(
    match: FootballMatch,
    isFavorite: Boolean = false,
    favoriteTeamIds: Set<String> = emptySet(),
    isReminderScheduled: Boolean = false,
    onBellClick: () -> Unit = {},
    onToggleFavoriteTeam: (LeagueTeamOption) -> Unit = {},
    onClick: () -> Unit
) {
    val isLive = match.status == MatchStatus.LIVE
    val cardBorder = when {
        isLive -> BorderStroke(1.dp, LiveCrimson.copy(alpha = 0.70f))
        isFavorite -> BorderStroke(1.dp, AmberGold.copy(alpha = 0.65f))
        else -> BorderStroke(1.dp, cyberPitchBorderBrush(0.48f))
    }

    val cardBgBrush = when {
        isLive -> Brush.linearGradient(
            colors = listOf(
                LiveCrimson.copy(alpha = 0.14f),
                CarbonSurface,
                TacticalCyan.copy(alpha = 0.06f)
            )
        )
        isFavorite -> Brush.linearGradient(
            colors = listOf(
                AmberGold.copy(alpha = 0.10f),
                CarbonSurface,
                TurfEmerald.copy(alpha = 0.07f)
            )
        )
        else -> Brush.linearGradient(
            colors = listOf(
                TurfEmerald.copy(alpha = 0.09f),
                CarbonSurface,
                TacticalCyan.copy(alpha = 0.08f)
            )
        )
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .testTag("match_card_${match.id}"),
        shape = MaterialTheme.shapes.large,
        color = CarbonSurface,
        border = cardBorder,
        tonalElevation = if (isLive) 4.dp else 2.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(cardBgBrush)
                .padding(14.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Card Header: League + Status / Time + 15-min Bell Button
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
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = if (isFavorite) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        when (match.status) {
                            MatchStatus.LIVE -> LivePulseBadge(label = "EN VIVO • ${match.statusDetail}")
                            MatchStatus.POST -> Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = CarbonElevated,
                                border = BorderStroke(0.75.dp, TurfEmerald.copy(alpha = 0.35f))
                            ) {
                                val datePrefix = if (match.localDateDisplay.isNotBlank()) "${match.localDateDisplay} • " else ""
                                Text(
                                    text = "$datePrefix${match.statusDetail}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TurfEmerald,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            MatchStatus.PRE -> Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = CarbonElevated,
                                border = BorderStroke(0.75.dp, TacticalCyan.copy(alpha = 0.38f))
                            ) {
                                Text(
                                    text = "${match.localDateDisplay} • ${match.localTimeDisplay}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TacticalCyan,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = onBellClick,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("match_bell_${match.id}")
                        ) {
                            Icon(
                                imageVector = if (isReminderScheduled) {
                                    Icons.Filled.NotificationsActive
                                } else {
                                    Icons.Outlined.NotificationsNone
                                },
                                contentDescription = if (isReminderScheduled) {
                                    "Cancelar seguimiento y alerta del partido"
                                } else {
                                    "Activar seguimiento y alerta en vivo"
                                },
                                tint = when {
                                    isReminderScheduled -> AmberGold
                                    match.status == MatchStatus.LIVE -> TurfEmerald
                                    match.status == MatchStatus.PRE -> TacticalCyan
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                },
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }

                if (match.isKnockoutStage && match.stageLabel.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    KnockoutStageBadge(stageLabel = match.stageLabel)
                }

                Spacer(Modifier.height(14.dp))

                val isAmerican = match.sport == SportMode.AMERICAN_FOOTBALL
                val isPost = match.status == MatchStatus.POST
                val hScore = match.homeTeam.score ?: 0
                val aScore = match.awayTeam.score ?: 0
                val homeWon = isPost && hScore > aScore
                val awayWon = isPost && aScore > hScore

                val isHomeFav = match.homeTeam.id in favoriteTeamIds
                val isAwayFav = match.awayTeam.id in favoriteTeamIds

                // Teams & Prominent Scoreboard Row with interactive ⭐ next to each team's name
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Home Team
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.Start
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TeamCrest(
                                logoUrl = match.homeTeam.logoUrl,
                                abbreviation = match.homeTeam.abbreviation,
                                size = 38.dp,
                                accentColor = TurfEmerald
                            )
                            val rankTxt = if (isAmerican) {
                                resolveAmericanRecordText(match.homeTeam, match.homeStanding)
                            } else {
                                match.homeStanding?.let { "#${it.rank}" }
                                    ?: match.homeTeam.recordSummary
                            }
                            if (rankTxt.isNotBlank()) {
                                Text(
                                    text = rankTxt,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (isAmerican) FontWeight.Bold else FontWeight.Normal
                                    ),
                                    color = if (isAmerican) TurfEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = match.homeTeam.shortName,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    lineHeight = 16.sp
                                ),
                                color = if (homeWon) TurfEmerald else if (awayWon) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            IconButton(
                                onClick = {
                                    onToggleFavoriteTeam(
                                        LeagueTeamOption(
                                            teamId = match.homeTeam.id,
                                            name = match.homeTeam.name,
                                            shortName = match.homeTeam.shortName,
                                            logoUrl = match.homeTeam.logoUrl,
                                            rank = match.homeStanding?.rank ?: 0,
                                            leagueSlug = match.leagueSlug
                                        )
                                    )
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("match_home_star_${match.id}")
                            ) {
                                Icon(
                                    imageVector = if (isHomeFav) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                    contentDescription = if (isHomeFav) {
                                        "Quitar ${match.homeTeam.shortName} de favoritos"
                                    } else {
                                        "Agregar ${match.homeTeam.shortName} a favoritos"
                                    },
                                    tint = if (isHomeFav) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    // Prominent Score / VS Box
                    val scoreAccent = when {
                        isLive -> LiveCrimson
                        isPost -> TurfEmerald
                        else -> TacticalCyan
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = PitchObsidian.copy(alpha = 0.90f),
                        border = BorderStroke(1.dp, scoreAccent.copy(alpha = 0.65f)),
                        modifier = Modifier.padding(horizontal = 4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            scoreAccent.copy(alpha = 0.14f),
                                            PitchObsidian.copy(alpha = 0.94f)
                                        )
                                    )
                                )
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (match.status == MatchStatus.PRE) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = "VS",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 17.sp,
                                            letterSpacing = 1.2.sp
                                        ),
                                        color = TacticalCyan
                                    )
                                    if (match.localTimeDisplay.isNotBlank()) {
                                        Text(
                                            text = match.localTimeDisplay,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 10.sp
                                            ),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            } else {
                                Text(
                                    text = "$hScore - $aScore",
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 23.sp,
                                        letterSpacing = 1.sp
                                    ),
                                    color = if (isLive) LiveCrimson else TurfEmerald
                                )
                            }
                        }
                    }

                    // Away Team
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.End
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val rankTxt = if (isAmerican) {
                                resolveAmericanRecordText(match.awayTeam, match.awayStanding)
                            } else {
                                match.awayStanding?.let { "#${it.rank}" }
                                    ?: match.awayTeam.recordSummary
                            }
                            if (rankTxt.isNotBlank()) {
                                Text(
                                    text = rankTxt,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (isAmerican) FontWeight.Bold else FontWeight.Normal
                                    ),
                                    color = if (isAmerican) TacticalCyan else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TeamCrest(
                                logoUrl = match.awayTeam.logoUrl,
                                abbreviation = match.awayTeam.abbreviation,
                                size = 38.dp,
                                accentColor = TacticalCyan
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.End,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            IconButton(
                                onClick = {
                                    onToggleFavoriteTeam(
                                        LeagueTeamOption(
                                            teamId = match.awayTeam.id,
                                            name = match.awayTeam.name,
                                            shortName = match.awayTeam.shortName,
                                            logoUrl = match.awayTeam.logoUrl,
                                            rank = match.awayStanding?.rank ?: 0,
                                            leagueSlug = match.leagueSlug
                                        )
                                    )
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("match_away_star_${match.id}")
                            ) {
                                Icon(
                                    imageVector = if (isAwayFav) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                    contentDescription = if (isAwayFav) {
                                        "Quitar ${match.awayTeam.shortName} de favoritos"
                                    } else {
                                        "Agregar ${match.awayTeam.shortName} a favoritos"
                                    },
                                    tint = if (isAwayFav) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text(
                                text = match.awayTeam.shortName,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    lineHeight = 16.sp
                                ),
                                color = if (awayWon) TacticalCyan else if (homeWon) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                    }
                }

                if (isAmerican) {
                    if (isLive && match.gridironSituation != null) {
                        Spacer(Modifier.height(10.dp))
                        AmericanFootballLiveSituationStrip(match = match)
                    }
                    if (match.status != MatchStatus.PRE || match.homeTeam.quarterScores.isNotEmpty() || match.awayTeam.quarterScores.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        AmericanFootballQuarterTable(match = match, compact = true)
                    }
                    Spacer(Modifier.height(8.dp))
                    AmericanFootballLinesRow(match = match)
                } else {
                    // Goal scorers preview on finished / live matches when available
                    val goalScorers = match.events.filter {
                        it.kind == EventKind.GOAL || it.kind == EventKind.PENALTY_GOAL || it.kind == EventKind.OWN_GOAL
                    }
                    if ((isPost || isLive) && goalScorers.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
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
                }

                Spacer(Modifier.height(12.dp))

                // Instant Probability Tri-Bar
                ProbabilityTriBar(
                    prediction = match.prediction,
                    homeShortName = match.homeTeam.abbreviation,
                    awayShortName = match.awayTeam.abbreviation,
                    compact = true,
                    isAmericanFootball = isAmerican
                )

                Spacer(Modifier.height(8.dp))

                // Bottom Forecast Strip: xG / Proy. Pts + Pick
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = PitchObsidian.copy(alpha = 0.65f),
                    border = BorderStroke(0.75.dp, BorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Analytics,
                                contentDescription = null,
                                tint = TurfEmerald,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = match.prediction.recommendedMarket,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = AmberGold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isAmerican) {
                                "Proy. ${match.prediction.expectedHomeGoals} - ${match.prediction.expectedAwayGoals}"
                            } else {
                                "xG ${match.prediction.expectedHomeGoals} - ${match.prediction.expectedAwayGoals}"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = TacticalCyan
                        )
                    }
                }
            }
        }
    }
}
