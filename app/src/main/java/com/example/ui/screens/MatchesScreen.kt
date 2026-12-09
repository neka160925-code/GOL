package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SportsFootball
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.DateFilterOption
import com.example.data.FootballMatch
import com.example.data.LeagueCategory
import com.example.data.LeagueInfo
import com.example.data.LeagueTeamOption
import com.example.data.MatchStatus
import com.example.data.SportMode
import com.example.data.SupportedLeagues
import com.example.notifications.ReminderActionResult
import com.example.ui.components.MatchQuickPreviewBottomSheet
import com.example.ui.components.MatchesListShimmerSkeleton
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
import com.example.viewmodel.MatchStatusFilter
import com.example.viewmodel.MatchesUiState
import kotlinx.coroutines.launch

private data class LeagueMatchGroup(
    val leagueSlug: String,
    val leagueInfo: LeagueInfo,
    val isPinned: Boolean,
    val matches: List<FootballMatch>
)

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
    onToggleFavoriteLeague: (String) -> Unit = {},
    onOpenQuickPreview: (FootballMatch) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var pendingBellMatch by remember { mutableStateOf<FootballMatch?>(null) }
    var isSearchExpanded by rememberSaveable { mutableStateOf(false) }
    var quickPreviewMatchId by remember { mutableStateOf<String?>(null) }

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
                snackbarHostState.showSnackbar("Activa el permiso de notificaciones para recibir alertas de gol e inicio.")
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
        } else {
            true
        }
        if (hasPerm) {
            executeBellToggle(match)
        } else {
            pendingBellMatch = match
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val totalFavCount = uiState.favoriteTeamIds.size + uiState.favoriteLeagueSlugs.size

    // Resolve open quick preview match from fresh state so live scores auto-update
    val quickPreviewMatch = remember(
        quickPreviewMatchId,
        uiState.matches,
        uiState.extraSearchUpcomingMatches
    ) {
        val id = quickPreviewMatchId ?: return@remember null
        uiState.matches.firstOrNull { it.id == id }
            ?: uiState.extraSearchUpcomingMatches.firstOrNull { it.id == id }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Compact Top Brand + Action Icons Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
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
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (uiState.lastUpdatedText.isNotBlank()) {
                        Text(
                            text = "Actualizado ${uiState.lastUpdatedText}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            isSearchExpanded = !isSearchExpanded
                            if (!isSearchExpanded && uiState.searchQuery.isNotEmpty()) {
                                onSearchChange("")
                            }
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("matches_toggle_search_btn")
                    ) {
                        Icon(
                            imageVector = if (isSearchExpanded || uiState.searchQuery.isNotEmpty()) {
                                Icons.Default.Close
                            } else {
                                Icons.Default.Search
                            },
                            contentDescription = "Buscar equipo o liga",
                            tint = if (isSearchExpanded || uiState.searchQuery.isNotEmpty()) {
                                TurfEmerald
                            } else {
                                TacticalCyan
                            }
                        )
                    }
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
                                        Text("$parlayCount", color = PitchObsidian)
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
                                        Text("$totalFavCount", color = PitchObsidian)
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

            if (uiState.isRefreshing) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp),
                    color = TurfEmerald,
                    trackColor = CarbonElevated
                )
            }

            // 1. Minimalist Single-Row Top Bar: 'Liga / Deporte' | 'En vivo 🔴' | '< Hoy >'
            SofascoreTopControlBar(
                selectedSport = uiState.selectedSport,
                selectedLeagueCategory = uiState.selectedLeagueCategory,
                selectedLeagueSlug = uiState.selectedLeagueSlug,
                favoriteLeagueSlugs = uiState.favoriteLeagueSlugs,
                isLiveFilterActive = uiState.selectedStatusFilter == MatchStatusFilter.LIVE,
                liveCount = uiState.liveCount,
                selectedDateOption = uiState.selectedDateOption,
                onSelectSport = { sport ->
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectSport(sport)
                },
                onSelectLeagueCategory = onSelectLeagueCategory,
                onSelectLeague = onSelectLeague,
                onToggleLiveFilter = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val nextFilter = if (uiState.selectedStatusFilter == MatchStatusFilter.LIVE) {
                        MatchStatusFilter.ALL
                    } else {
                        MatchStatusFilter.LIVE
                    }
                    onSelectStatusFilter(nextFilter)
                },
                onSelectDate = { opt ->
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectDate(opt)
                },
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            )

            // Optional expandable search input (keeps top bar ultra-clean by default)
            AnimatedVisibility(visible = isSearchExpanded || uiState.searchQuery.isNotEmpty()) {
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = {
                        Text(
                            text = if (uiState.selectedSport == SportMode.AMERICAN_FOOTBALL) {
                                "Buscar equipo NFL o NCAA..."
                            } else {
                                "Buscar equipo o competición..."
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
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = CarbonSurface,
                        unfocusedContainerColor = CarbonSurface,
                        focusedBorderColor = TurfEmerald,
                        unfocusedBorderColor = TacticalCyan.copy(alpha = 0.42f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .testTag("matches_search_input")
                )
            }

            if (uiState.isShowingCachedData) {
                CachedDataBanner(
                    timestampText = uiState.cachedDataTimestampText,
                    onRefresh = onRefresh,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }

            val isSearchActive = uiState.searchQuery.trim().length >= 2
            val hasSearchExtras = isSearchActive && (
                uiState.searchMatchedTeams.isNotEmpty() ||
                    uiState.extraSearchUpcomingMatches.isNotEmpty() ||
                    uiState.isSearchingMatchesAndTeams
                )

            val favoriteMatchesToday = remember(uiState.filteredMatches, uiState.favoriteTeamIds) {
                if (uiState.favoriteTeamIds.isEmpty()) emptyList()
                else uiState.filteredMatches
                    .filter { it.homeTeam.id in uiState.favoriteTeamIds || it.awayTeam.id in uiState.favoriteTeamIds }
                    .distinctBy {
                        it.id.ifBlank { "${it.leagueSlug}_${it.homeTeam.id}_${it.awayTeam.id}_${it.dateEpochMs}" }
                    }
                    .sortedWith(
                        compareBy<FootballMatch>(
                            {
                                when (it.status) {
                                    MatchStatus.LIVE -> 0
                                    MatchStatus.PRE -> 1
                                    MatchStatus.POST -> 2
                                }
                            },
                            { it.dateEpochMs },
                            { it.homeTeam.shortName }
                        )
                    )
            }

            val groupedLeagues = remember(uiState.filteredMatches, uiState.favoriteLeagueSlugs) {
                buildLeagueGroups(
                    matches = uiState.filteredMatches,
                    favoriteLeagueSlugs = uiState.favoriteLeagueSlugs
                )
            }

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
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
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

                groupedLeagues.isEmpty() && !hasSearchExtras -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = emptySportIcon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = if (uiState.selectedStatusFilter == MatchStatusFilter.LIVE) {
                                    "No hay partidos en vivo en este momento."
                                } else {
                                    "No hay partidos programados para esta fecha."
                                },
                                style = MaterialTheme.typography.titleMedium,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = if (uiState.selectedStatusFilter == MatchStatusFilter.LIVE) {
                                    "Desactiva 'En vivo' para ver toda la jornada de ${uiState.selectedDateOption.label}."
                                } else {
                                    "Usa < Hoy > para revisar ayer o mañana, o cambia en Liga / Deporte."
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
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("matches_league_list"),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (isSearchActive && (uiState.isSearchingMatchesAndTeams || uiState.searchMatchedTeams.isNotEmpty())) {
                            item(key = "search_clubs_strip", contentType = "search_clubs_strip") {
                                SearchClubsFavoriteStrip(
                                    query = uiState.searchQuery.trim(),
                                    clubs = uiState.searchMatchedTeams,
                                    favoriteTeamIds = uiState.favoriteTeamIds,
                                    isSearching = uiState.isSearchingMatchesAndTeams,
                                    onToggleFavoriteTeam = ::toggleFavoriteWithHaptic
                                )
                            }
                        }

                        // Highlighted Top Section: '⭐ Mis Equipos Hoy'
                        if (favoriteMatchesToday.isNotEmpty()) {
                            item(key = "my_teams_today_card", contentType = "my_teams_today_card") {
                                FavoriteTeamsTodayCard(
                                    matches = favoriteMatchesToday,
                                    favoriteTeamIds = uiState.favoriteTeamIds,
                                    scheduledAlertMatchIds = uiState.scheduledAlertMatchIds,
                                    onToggleFavoriteTeam = ::toggleFavoriteWithHaptic,
                                    onBellClick = ::handleBellClick,
                                    onMatchRowClick = { match ->
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        quickPreviewMatchId = match.id
                                        onOpenQuickPreview(match)
                                    }
                                )
                            }
                        }

                        // 2. Competition-Grouped League Cards + 3. Ultra-Compact Rows
                        items(
                            items = groupedLeagues,
                            key = { "league_group_${it.leagueSlug}" },
                            contentType = { "league_group_card" }
                        ) { group ->
                            LeagueGroupCard(
                                group = group,
                                favoriteTeamIds = uiState.favoriteTeamIds,
                                scheduledAlertMatchIds = uiState.scheduledAlertMatchIds,
                                onToggleFavoriteTeam = ::toggleFavoriteWithHaptic,
                                onTogglePinLeague = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onToggleFavoriteLeague(group.leagueSlug)
                                },
                                onBellClick = ::handleBellClick,
                                onMatchRowClick = { match ->
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    quickPreviewMatchId = match.id
                                    onOpenQuickPreview(match)
                                }
                            )
                        }

                        if (isSearchActive && uiState.extraSearchUpcomingMatches.isNotEmpty()) {
                            val searchUpcomingGroups = buildLeagueGroups(
                                matches = uiState.extraSearchUpcomingMatches,
                                favoriteLeagueSlugs = uiState.favoriteLeagueSlugs
                            )
                            items(
                                items = searchUpcomingGroups,
                                key = { "search_upcoming_${it.leagueSlug}" },
                                contentType = { "league_group_card" }
                            ) { group ->
                                LeagueGroupCard(
                                    group = group,
                                    favoriteTeamIds = uiState.favoriteTeamIds,
                                    scheduledAlertMatchIds = uiState.scheduledAlertMatchIds,
                                    onToggleFavoriteTeam = ::toggleFavoriteWithHaptic,
                                    onTogglePinLeague = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onToggleFavoriteLeague(group.leagueSlug)
                                    },
                                    onBellClick = ::handleBellClick,
                                    onMatchRowClick = { match ->
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        quickPreviewMatchId = match.id
                                        onOpenQuickPreview(match)
                                    },
                                    subtitleOverride = "Próximo encuentro"
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. Quick Preview ModalBottomSheet when tapping any match row
        if (quickPreviewMatch != null) {
            MatchQuickPreviewBottomSheet(
                match = quickPreviewMatch,
                favoriteTeamIds = uiState.favoriteTeamIds,
                isReminderScheduled = quickPreviewMatch.id in uiState.scheduledAlertMatchIds,
                isLoadingRecentForm = uiState.loadingQuickPreviewMatchId == quickPreviewMatch.id,
                onToggleFavoriteTeam = ::toggleFavoriteWithHaptic,
                onBellClick = { handleBellClick(quickPreviewMatch) },
                onEnterMatch = {
                    val target = quickPreviewMatch
                    quickPreviewMatchId = null
                    onMatchClick(target)
                },
                onDismiss = { quickPreviewMatchId = null }
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        )
    }
}

private fun buildLeagueGroups(
    matches: List<FootballMatch>,
    favoriteLeagueSlugs: Set<String>
): List<LeagueMatchGroup> {
    if (matches.isEmpty()) return emptyList()
    val distinctMatches = matches.distinctBy {
        it.id.ifBlank { "${it.leagueSlug}_${it.homeTeam.id}_${it.awayTeam.id}_${it.dateEpochMs}" }
    }
    val grouped = distinctMatches.groupBy { it.leagueSlug.ifBlank { "all" } }
    val globalOrder = SupportedLeagues.TOP_GLOBAL_SLUGS
    return grouped.entries.map { (slug, leagueMatches) ->
        val info = SupportedLeagues.bySlug(slug)
        val sortedMatches = leagueMatches.sortedWith(
            compareBy<FootballMatch>(
                {
                    when (it.status) {
                        MatchStatus.LIVE -> 0
                        MatchStatus.PRE -> 1
                        MatchStatus.POST -> 2
                    }
                },
                { it.dateEpochMs },
                { it.homeTeam.shortName }
            )
        )
        LeagueMatchGroup(
            leagueSlug = slug,
            leagueInfo = info,
            isPinned = slug in favoriteLeagueSlugs,
            matches = sortedMatches
        )
    }.sortedWith(
        compareByDescending<LeagueMatchGroup> { it.isPinned }
            .thenByDescending { group -> group.matches.any { it.status == MatchStatus.LIVE } }
            .thenBy { group ->
                val idx = globalOrder.indexOf(group.leagueSlug)
                if (idx >= 0) idx else Int.MAX_VALUE
            }
            .thenBy { it.leagueInfo.name }
    )
}

@Composable
private fun SofascoreTopControlBar(
    selectedSport: SportMode,
    selectedLeagueCategory: LeagueCategory,
    selectedLeagueSlug: String,
    favoriteLeagueSlugs: Set<String>,
    isLiveFilterActive: Boolean,
    liveCount: Int,
    selectedDateOption: DateFilterOption,
    onSelectSport: (SportMode) -> Unit,
    onSelectLeagueCategory: (LeagueCategory) -> Unit,
    onSelectLeague: (String) -> Unit,
    onToggleLiveFilter: () -> Unit,
    onSelectDate: (DateFilterOption) -> Unit,
    modifier: Modifier = Modifier
) {
    var leagueDropdownExpanded by remember { mutableStateOf(false) }
    var dateDropdownExpanded by remember { mutableStateOf(false) }

    val selectedLeagueInfo = remember(selectedLeagueSlug, selectedSport) {
        SupportedLeagues.bySlug(selectedLeagueSlug)
    }
    val isAllLeague = selectedLeagueSlug == "all" || selectedLeagueSlug == "all_american"
    val leaguesInMenu = remember(selectedSport, selectedLeagueCategory, favoriteLeagueSlugs) {
        val base = SupportedLeagues.leaguesFor(selectedSport, selectedLeagueCategory)
        val (pinned, others) = base.partition { it.slug in favoriteLeagueSlugs }
        listOf(SupportedLeagues.allChipFor(selectedSport)) + pinned + others
    }

    val livePulse = rememberInfiniteTransition(label = "top_bar_live_dot")
    val dotAlpha by livePulse.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 750),
            repeatMode = RepeatMode.Reverse
        ),
        label = "live_dot_alpha"
    )

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // 1) Dropdown 'Liga / Deporte'
        Box(modifier = Modifier.weight(1.2f)) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (!isAllLeague) TurfEmeraldContainer.copy(alpha = 0.6f) else CarbonSurface,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (!isAllLeague) TurfEmerald.copy(alpha = 0.7f) else BorderSubtle
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { leagueDropdownExpanded = true }
                    .testTag("liga_deporte_dropdown_btn")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (selectedSport == SportMode.AMERICAN_FOOTBALL) {
                                Icons.Default.SportsFootball
                            } else {
                                Icons.Default.SportsSoccer
                            },
                            contentDescription = null,
                            tint = if (!isAllLeague) TurfEmerald else TacticalCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (isAllLeague) {
                                "Liga / Deporte"
                            } else {
                                selectedLeagueInfo.shortName
                            },
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = if (!isAllLeague) TurfEmerald else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = "Abrir menú de liga y deporte",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            DropdownMenu(
                expanded = leagueDropdownExpanded,
                onDismissRequest = { leagueDropdownExpanded = false },
                containerColor = CarbonElevated,
                modifier = Modifier
                    .widthIn(min = 250.dp, max = 310.dp)
                    .heightIn(max = 460.dp)
            ) {
                // Sport switch row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SportMode.entries.forEach { sport ->
                        val active = selectedSport == sport
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) TurfEmerald else CarbonSurface,
                            border = BorderStroke(
                                1.dp,
                                if (active) TurfEmerald else BorderSubtle
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelectSport(sport) }
                                .testTag("dropdown_sport_${sport.name}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (sport == SportMode.AMERICAN_FOOTBALL) {
                                        Icons.Default.SportsFootball
                                    } else {
                                        Icons.Default.SportsSoccer
                                    },
                                    contentDescription = null,
                                    tint = if (active) PitchObsidian else TacticalCyan,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = sport.shortLabel,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (active) PitchObsidian else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Category filter chips when Soccer is selected (regular horizontalScroll Row avoids SubcomposeLayout crash inside DropdownMenu)
                if (selectedSport == SportMode.SOCCER) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LeagueCategory.entries.forEach { cat ->
                            val active = selectedLeagueCategory == cat
                            FilterChip(
                                selected = active,
                                onClick = { onSelectLeagueCategory(cat) },
                                label = {
                                    Text(
                                        text = cat.label,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = TacticalCyan.copy(alpha = 0.22f),
                                    selectedLabelColor = TacticalCyan,
                                    containerColor = CarbonSurface,
                                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }

                HorizontalDivider(color = BorderSubtle, modifier = Modifier.padding(vertical = 4.dp))

                leaguesInMenu.forEach { league ->
                    val isSelected = league.slug == selectedLeagueSlug
                    val isPinned = league.slug in favoriteLeagueSlugs
                    DropdownMenuItem(
                        text = {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = league.name,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (isSelected) TurfEmerald else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (league.region.isNotBlank() && league.slug != "all" && league.slug != "all_american") {
                                        Text(
                                            text = league.region,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (isPinned) {
                                    Icon(
                                        imageVector = Icons.Filled.Star,
                                        contentDescription = "Liga fijada",
                                        tint = AmberGold,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                                if (isSelected) {
                                    Spacer(Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Seleccionada",
                                        tint = TurfEmerald,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        },
                        onClick = {
                            onSelectLeague(league.slug)
                            leagueDropdownExpanded = false
                        }
                    )
                }
            }
        }

        // 2) Toggle Button 'En vivo 🔴'
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (isLiveFilterActive) LiveCrimson.copy(alpha = 0.22f) else CarbonSurface,
            border = BorderStroke(
                width = 1.dp,
                color = if (isLiveFilterActive) LiveCrimson else BorderSubtle
            ),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onToggleLiveFilter)
                .testTag("en_vivo_toggle_btn")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = if (liveCount > 0) "En vivo ($liveCount)" else "En vivo",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = if (isLiveFilterActive) LiveCrimson else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false
                )
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .alpha(if (isLiveFilterActive || liveCount > 0) dotAlpha else 0.7f)
                        .clip(CircleShape)
                        .background(LiveCrimson)
                )
            }
        }

        // 3) Compact '< Hoy >' Date Stepper (Ayer / Hoy / Mañana)
        val canStepBack = selectedDateOption != DateFilterOption.YESTERDAY &&
            selectedDateOption != DateFilterOption.PAST_WEEK
        val canStepForward = selectedDateOption != DateFilterOption.TOMORROW &&
            selectedDateOption != DateFilterOption.NEXT_DAYS

        Box {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = CarbonSurface,
                border = BorderStroke(1.dp, TacticalCyan.copy(alpha = 0.45f)),
                modifier = Modifier.testTag("date_stepper_control")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 32.dp, height = 38.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .clickable(enabled = canStepBack) {
                                val prev = when (selectedDateOption) {
                                    DateFilterOption.TOMORROW -> DateFilterOption.TODAY
                                    DateFilterOption.NEXT_DAYS -> DateFilterOption.TOMORROW
                                    DateFilterOption.TODAY -> DateFilterOption.YESTERDAY
                                    else -> DateFilterOption.YESTERDAY
                                }
                                onSelectDate(prev)
                            }
                            .testTag("date_prev_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "Día anterior",
                            tint = if (canStepBack) {
                                TacticalCyan
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                            },
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { dateDropdownExpanded = true }
                            .padding(horizontal = 4.dp, vertical = 6.dp)
                            .testTag("date_current_label"),
                        contentAlignment = Alignment.Center
                    ) {
                        val compactLabel = when (selectedDateOption) {
                            DateFilterOption.PAST_WEEK -> "7 días"
                            DateFilterOption.YESTERDAY -> "Ayer"
                            DateFilterOption.TODAY -> "Hoy"
                            DateFilterOption.TOMORROW -> "Mañana"
                            DateFilterOption.NEXT_DAYS -> "+14d"
                        }
                        Text(
                            text = compactLabel,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = TacticalCyan,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(width = 32.dp, height = 38.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .clickable(enabled = canStepForward) {
                                val next = when (selectedDateOption) {
                                    DateFilterOption.PAST_WEEK -> DateFilterOption.YESTERDAY
                                    DateFilterOption.YESTERDAY -> DateFilterOption.TODAY
                                    DateFilterOption.TODAY -> DateFilterOption.TOMORROW
                                    else -> DateFilterOption.TOMORROW
                                }
                                onSelectDate(next)
                            }
                            .testTag("date_next_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Día siguiente",
                            tint = if (canStepForward) {
                                TacticalCyan
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                            },
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            DropdownMenu(
                expanded = dateDropdownExpanded,
                onDismissRequest = { dateDropdownExpanded = false },
                containerColor = CarbonElevated
            ) {
                DateFilterOption.entries.forEach { opt ->
                    val isSelected = selectedDateOption == opt
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = opt.label,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) TurfEmerald else MaterialTheme.colorScheme.onSurface
                            )
                        },
                        trailingIcon = if (isSelected) {
                            {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = TurfEmerald,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        } else {
                            null
                        },
                        onClick = {
                            onSelectDate(opt)
                            dateDropdownExpanded = false
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun FavoriteTeamsTodayCard(
    matches: List<FootballMatch>,
    favoriteTeamIds: Set<String>,
    scheduledAlertMatchIds: Set<String>,
    onToggleFavoriteTeam: (LeagueTeamOption) -> Unit,
    onBellClick: (FootballMatch) -> Unit,
    onMatchRowClick: (FootballMatch) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = CarbonSurface,
        border = BorderStroke(1.2.dp, AmberGold.copy(alpha = 0.72f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("my_teams_today_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AmberGold.copy(alpha = 0.14f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = PitchObsidian.copy(alpha = 0.85f),
                        border = BorderStroke(0.75.dp, AmberGold.copy(alpha = 0.65f)),
                        modifier = Modifier.size(28.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Star,
                                contentDescription = null,
                                tint = AmberGold,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "⭐ Mis Equipos Hoy",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = AmberGold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Clubes favoritos fijados arriba",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = TurfEmeraldContainer.copy(alpha = 0.85f),
                    border = BorderStroke(0.75.dp, TurfEmerald.copy(alpha = 0.6f))
                ) {
                    Text(
                        text = "${matches.size} ${if (matches.size == 1) "juego" else "juegos"}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = TurfEmerald,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }
            }

            HorizontalDivider(color = AmberGold.copy(alpha = 0.35f))

            matches.forEachIndexed { index, match ->
                CompactSofascoreMatchRow(
                    match = match,
                    favoriteTeamIds = favoriteTeamIds,
                    isReminderScheduled = match.id in scheduledAlertMatchIds,
                    showLeagueBadge = true,
                    onToggleFavoriteTeam = onToggleFavoriteTeam,
                    onBellClick = { onBellClick(match) },
                    onClick = { onMatchRowClick(match) }
                )
                if (index < matches.lastIndex) {
                    HorizontalDivider(
                        color = BorderSubtle.copy(alpha = 0.55f),
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun LeagueGroupCard(
    group: LeagueMatchGroup,
    favoriteTeamIds: Set<String>,
    scheduledAlertMatchIds: Set<String>,
    onToggleFavoriteTeam: (LeagueTeamOption) -> Unit,
    onTogglePinLeague: () -> Unit,
    onBellClick: (FootballMatch) -> Unit,
    onMatchRowClick: (FootballMatch) -> Unit,
    subtitleOverride: String? = null
) {
    val leagueIcon = when {
        group.leagueInfo.sport == SportMode.AMERICAN_FOOTBALL -> Icons.Default.SportsFootball
        group.leagueInfo.category == LeagueCategory.INTERNATIONAL -> Icons.Default.EmojiEvents
        group.leagueInfo.category == LeagueCategory.NATIONAL_TEAMS -> Icons.Default.Public
        else -> Icons.Default.SportsSoccer
    }
    val hasLive = group.matches.any { it.status == MatchStatus.LIVE }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = CarbonSurface,
        border = BorderStroke(
            width = 1.dp,
            color = when {
                group.isPinned -> AmberGold.copy(alpha = 0.52f)
                hasLive -> LiveCrimson.copy(alpha = 0.35f)
                else -> BorderSubtle
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("league_group_card_${group.leagueSlug}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Competition Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CarbonElevated.copy(alpha = 0.90f))
                    .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = PitchObsidian.copy(alpha = 0.85f),
                        border = BorderStroke(
                            0.75.dp,
                            if (group.isPinned) AmberGold.copy(alpha = 0.55f) else TacticalCyan.copy(alpha = 0.4f)
                        ),
                        modifier = Modifier.size(30.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = leagueIcon,
                                contentDescription = null,
                                tint = if (group.isPinned) AmberGold else TacticalCyan,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = group.leagueInfo.name,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val regionText = subtitleOverride
                            ?: group.leagueInfo.region.ifBlank { "Competición" }
                        Text(
                            text = "$regionText • ${group.matches.size} ${if (group.matches.size == 1) "partido" else "partidos"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // '⭐ Fijar liga' Button
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (group.isPinned) AmberGold.copy(alpha = 0.16f) else PitchObsidian.copy(alpha = 0.65f),
                    border = BorderStroke(
                        0.75.dp,
                        if (group.isPinned) AmberGold.copy(alpha = 0.72f) else BorderSubtle
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onTogglePinLeague)
                        .testTag("pin_league_${group.leagueSlug}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (group.isPinned) Icons.Filled.Star else Icons.Outlined.StarOutline,
                            contentDescription = if (group.isPinned) {
                                "Quitar liga fijada ${group.leagueInfo.name}"
                            } else {
                                "Fijar liga ${group.leagueInfo.name}"
                            },
                            tint = if (group.isPinned) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (group.isPinned) "Fijada" else "Fijar liga",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (group.isPinned) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            HorizontalDivider(color = BorderSubtle.copy(alpha = 0.85f))

            // Ultra-Compact Match Rows inside this League Card
            group.matches.forEachIndexed { index, match ->
                CompactSofascoreMatchRow(
                    match = match,
                    favoriteTeamIds = favoriteTeamIds,
                    isReminderScheduled = match.id in scheduledAlertMatchIds,
                    showLeagueBadge = false,
                    onToggleFavoriteTeam = onToggleFavoriteTeam,
                    onBellClick = { onBellClick(match) },
                    onClick = { onMatchRowClick(match) }
                )
                if (index < group.matches.lastIndex) {
                    HorizontalDivider(
                        color = BorderSubtle.copy(alpha = 0.50f),
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactSofascoreMatchRow(
    match: FootballMatch,
    favoriteTeamIds: Set<String>,
    isReminderScheduled: Boolean,
    showLeagueBadge: Boolean = false,
    onToggleFavoriteTeam: (LeagueTeamOption) -> Unit,
    onBellClick: () -> Unit,
    onClick: () -> Unit
) {
    val isLive = match.status == MatchStatus.LIVE
    val isPost = match.status == MatchStatus.POST
    val hScore = match.homeTeam.score ?: 0
    val aScore = match.awayTeam.score ?: 0
    val homeWon = isPost && hScore > aScore
    val awayWon = isPost && aScore > hScore
    val isHomeFav = match.homeTeam.id in favoriteTeamIds
    val isAwayFav = match.awayTeam.id in favoriteTeamIds

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
            .testTag("match_row_${match.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left Column: Kickoff Time + Live Minute / Status
        Column(
            modifier = Modifier.width(54.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = match.localTimeDisplay.ifBlank { "--:--" },
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Spacer(Modifier.height(2.dp))
            val (statusLabel, statusColor) = when (match.status) {
                MatchStatus.LIVE -> {
                    val liveMin = match.clockDisplay.ifBlank {
                        match.statusDetail.ifBlank { "Vivo" }
                    }
                    liveMin to LiveCrimson
                }
                MatchStatus.POST -> "Final" to TurfEmerald
                MatchStatus.PRE -> "Prog." to TacticalCyan.copy(alpha = 0.8f)
            }
            Text(
                text = statusLabel,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp
                ),
                color = statusColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }

        // Subtle Vertical Divider
        Box(
            modifier = Modifier
                .padding(horizontal = 6.dp)
                .width(1.dp)
                .height(34.dp)
                .background(
                    if (isLive) LiveCrimson.copy(alpha = 0.55f) else BorderSubtle
                )
        )

        // Center Column: Home Crest + Name + Star (top), Away Crest + Name + Star (bottom)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (showLeagueBadge) {
                Text(
                    text = SupportedLeagues.bySlug(match.leagueSlug).shortName,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = TacticalCyan,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TeamCrest(
                    logoUrl = match.homeTeam.logoUrl,
                    abbreviation = match.homeTeam.abbreviation,
                    size = 20.dp,
                    accentColor = TurfEmerald
                )
                Text(
                    text = match.homeTeam.shortName,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = if (homeWon || isLive || isHomeFav) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = when {
                        homeWon -> TurfEmerald
                        awayWon -> MaterialTheme.colorScheme.onSurfaceVariant
                        isHomeFav -> AmberGold
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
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
                        .size(28.dp)
                        .testTag("match_home_star_${match.id}")
                ) {
                    Icon(
                        imageVector = if (isHomeFav) Icons.Filled.Star else Icons.Outlined.StarOutline,
                        contentDescription = if (isHomeFav) {
                            "Quitar ${match.homeTeam.shortName} de favoritos"
                        } else {
                            "Seguir a ${match.homeTeam.shortName}"
                        },
                        tint = if (isHomeFav) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TeamCrest(
                    logoUrl = match.awayTeam.logoUrl,
                    abbreviation = match.awayTeam.abbreviation,
                    size = 20.dp,
                    accentColor = TacticalCyan
                )
                Text(
                    text = match.awayTeam.shortName,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = if (awayWon || isLive || isAwayFav) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = when {
                        awayWon -> TacticalCyan
                        homeWon -> MaterialTheme.colorScheme.onSurfaceVariant
                        isAwayFav -> AmberGold
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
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
                        .size(28.dp)
                        .testTag("match_away_star_${match.id}")
                ) {
                    Icon(
                        imageVector = if (isAwayFav) Icons.Filled.Star else Icons.Outlined.StarOutline,
                        contentDescription = if (isAwayFav) {
                            "Quitar ${match.awayTeam.shortName} de favoritos"
                        } else {
                            "Seguir a ${match.awayTeam.shortName}"
                        },
                        tint = if (isAwayFav) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }

        // Right Column: Aligned Vertical Scores + Bell Notification Button
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(
                modifier = Modifier
                    .widthIn(min = 24.dp)
                    .padding(horizontal = 4.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val homeScoreText = if (match.status == MatchStatus.PRE) "-" else hScore.toString()
                val awayScoreText = if (match.status == MatchStatus.PRE) "-" else aScore.toString()

                Text(
                    text = homeScoreText,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = when {
                        isLive -> LiveCrimson
                        homeWon -> TurfEmerald
                        match.status == MatchStatus.PRE -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                )
                Text(
                    text = awayScoreText,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = when {
                        isLive -> LiveCrimson
                        awayWon -> TacticalCyan
                        match.status == MatchStatus.PRE -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                )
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
                        "Quitar alerta de ${match.homeTeam.shortName} vs ${match.awayTeam.shortName}"
                    } else {
                        "Activar alerta de gol para ${match.homeTeam.shortName} vs ${match.awayTeam.shortName}"
                    },
                    tint = if (isReminderScheduled) {
                        AmberGold
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                    },
                    modifier = Modifier.size(19.dp)
                )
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
            val uniqueClubs = remember(clubs) {
                clubs.distinctBy { it.teamId.ifBlank { "${it.leagueSlug}_${it.name}" } }
            }
            if (uniqueClubs.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(
                        items = uniqueClubs,
                        key = { idx, club -> "search_club_${club.teamId.ifBlank { club.name }}_$idx" },
                        contentType = { _, _ -> "search_club_pill" }
                    ) { _, team ->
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
