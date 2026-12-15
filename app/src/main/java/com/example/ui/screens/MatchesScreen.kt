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
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SportsFootball
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
import com.example.data.FeaturedPlayerSummary
import com.example.data.FootballMatch
import com.example.data.formatBroadcastLabel
import com.example.data.formatVenueWithOwnership
import com.example.data.LeagueCategory
import com.example.data.LeagueInfo
import com.example.data.LeagueTeamOption
import com.example.data.LiveMomentumCalculator
import com.example.data.MatchStatus
import com.example.data.SportMode
import com.example.data.SupportedLeagues
import com.example.data.latestLiveGoalHighlight
import com.example.data.local.SavedPreMatchTrend
import com.example.data.normalizeSearchText
import com.example.data.separatedCardHighlights
import com.example.notifications.ReminderActionResult
import com.example.ui.components.GlobalSearchPlayerCard
import com.example.ui.components.MatchQuickPreviewBottomSheet
import com.example.ui.components.MatchesListShimmerSkeleton
import com.example.ui.components.PostMatchTrendVerificationBadge
import com.example.ui.components.QuickSearchSuggestionsStrip
import com.example.ui.components.SearchPlayerDetailBottomSheet
import com.example.ui.components.ShimmerBlock
import com.example.ui.components.TeamCrest
import com.example.ui.components.evaluateSavedPreMatchTrend
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.LiveCrimson
import com.example.ui.theme.PitchObsidian
import com.example.ui.theme.TacticalCyan
import com.example.ui.theme.TabularNumFeature
import com.example.ui.theme.TurfEmerald
import com.example.ui.theme.TurfEmeraldContainer
import com.example.ui.theme.glassCardBorderBrush
import com.example.ui.theme.glassSurfaceBrush
import com.example.viewmodel.MatchStatusFilter
import com.example.viewmodel.MatchesUiState
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

private val PAGER_QUICK_DAYS = listOf(
    DateFilterOption.YESTERDAY,
    DateFilterOption.TODAY,
    DateFilterOption.TOMORROW
)

private data class LeagueMatchGroup(
    val leagueSlug: String,
    val leagueInfo: LeagueInfo,
    val isPinned: Boolean,
    val matches: List<FootballMatch>
)

@OptIn(ExperimentalMaterial3Api::class, FlowPreview::class)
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
    onOpenSearchPlayer: (FeaturedPlayerSummary) -> Unit = {},
    onDismissSearchPlayer: () -> Unit = {},
    onAnalyzeSearchPlayerWithAi: (FeaturedPlayerSummary) -> Unit = {},
    favoriteTeamsMeta: List<LeagueTeamOption> = emptyList(),
    onFavoriteTeamCrestClick: (LeagueTeamOption) -> Unit = {},
    onExpandOnDemandLeague: (String) -> Unit = {},
    onLoadAllRemainingLeagues: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val initialPagerIndex = remember {
        PAGER_QUICK_DAYS.indexOf(uiState.selectedDateOption).let { if (it >= 0) it else 1 }
    }
    val pagerState = rememberPagerState(
        initialPage = initialPagerIndex,
        pageCount = { PAGER_QUICK_DAYS.size }
    )
    val latestSelectedDate by rememberUpdatedState(uiState.selectedDateOption)

    // Sincronización bidireccional: deslizar HorizontalPager -> actualizar pestaña y fecha activa
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { page ->
                val targetDate = PAGER_QUICK_DAYS.getOrNull(page) ?: return@collect
                if (latestSelectedDate in PAGER_QUICK_DAYS && latestSelectedDate != targetDate) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectDate(targetDate)
                }
            }
    }

    // Sincronización inversa: tocar pestaña 'Ayer' / 'Hoy' / 'Mañana' o '🔴 En Vivo' -> deslizar suavemente el pager
    LaunchedEffect(uiState.selectedDateOption) {
        val targetIndex = PAGER_QUICK_DAYS.indexOf(uiState.selectedDateOption)
        if (targetIndex >= 0 && pagerState.currentPage != targetIndex) {
            pagerState.animateScrollToPage(targetIndex)
        }
    }

    var pendingBellMatch by remember { mutableStateOf<FootballMatch?>(null) }
    var isSearchExpanded by rememberSaveable { mutableStateOf(false) }
    var searchInput by rememberSaveable { mutableStateOf(uiState.searchQuery) }
    var debouncedQuery by rememberSaveable { mutableStateOf(uiState.searchQuery) }
    var quickPreviewMatchId by remember { mutableStateOf<String?>(null) }
    val searchFocusRequester = remember { FocusRequester() }
    val latestOnSearchChange by rememberUpdatedState(onSearchChange)

    // Separa el texto inmediato (searchInput) del filtrado real (debouncedQuery) con debounce de 250ms
    LaunchedEffect(Unit) {
        snapshotFlow { searchInput }
            .debounce(250L)
            .distinctUntilChanged()
            .collect { settled ->
                debouncedQuery = settled
                latestOnSearchChange(settled)
            }
    }

    LaunchedEffect(isSearchExpanded) {
        if (isSearchExpanded) {
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    // Si el ViewModel limpia la búsqueda al cambiar de deporte/liga, sincroniza el campo local
    LaunchedEffect(uiState.searchQuery) {
        if (uiState.searchQuery.isEmpty() && debouncedQuery.isNotEmpty() && searchInput == debouncedQuery) {
            searchInput = ""
            debouncedQuery = ""
        }
    }

    fun clearSearchImmediately() {
        searchInput = ""
        debouncedQuery = ""
        onSearchChange("")
    }

    fun applyQuickSuggestion(term: String) {
        searchInput = term
        debouncedQuery = term
        onSearchChange(term)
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

    fun toggleFavoriteWithHaptic(team: LeagueTeamOption) {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        val isAdding = team.teamId !in uiState.favoriteTeamIds
        onToggleFavoriteTeam(team)
        if (isAdding && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val hasPerm = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasPerm) {
                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    fun toggleMatchFavoriteDiscreet(match: FootballMatch) {
        val homeOption = LeagueTeamOption(
            teamId = match.homeTeam.id,
            name = match.homeTeam.name,
            shortName = match.homeTeam.shortName,
            logoUrl = match.homeTeam.logoUrl,
            rank = match.homeStanding?.rank ?: 0,
            leagueSlug = match.leagueSlug
        )
        val awayOption = LeagueTeamOption(
            teamId = match.awayTeam.id,
            name = match.awayTeam.name,
            shortName = match.awayTeam.shortName,
            logoUrl = match.awayTeam.logoUrl,
            rank = match.awayStanding?.rank ?: 0,
            leagueSlug = match.leagueSlug
        )
        val isHomeFav = match.homeTeam.id in uiState.favoriteTeamIds
        val isAwayFav = match.awayTeam.id in uiState.favoriteTeamIds
        when {
            isHomeFav && isAwayFav -> {
                toggleFavoriteWithHaptic(homeOption)
                onToggleFavoriteTeam(awayOption)
            }
            isHomeFav -> toggleFavoriteWithHaptic(homeOption)
            isAwayFav -> toggleFavoriteWithHaptic(awayOption)
            else -> toggleFavoriteWithHaptic(homeOption)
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

    fun togglePinLeagueWithFeedback(slug: String) {
        if (slug.isBlank() || slug == "all" || slug == "all_american") return
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        val wasPinned = slug in uiState.favoriteLeagueSlugs
        val leagueName = SupportedLeagues.bySlug(slug).name
        onToggleFavoriteLeague(slug)
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(
                if (wasPinned) {
                    "$leagueName quitada de ligas fijadas"
                } else {
                    "⭐ $leagueName fijada arriba en Ayer, Hoy y Mañana"
                }
            )
        }
    }

    val totalFavCount = uiState.favoriteTeamIds.size + uiState.favoriteLeagueSlugs.size

    // Resolve open quick preview match from fresh state across all cached days so live scores auto-update
    val quickPreviewMatch = remember(
        quickPreviewMatchId,
        uiState.matches,
        uiState.matchesByDate,
        uiState.extraSearchUpcomingMatches
    ) {
        val id = quickPreviewMatchId ?: return@remember null
        uiState.matches.firstOrNull { it.id == id }
            ?: uiState.matchesByDate.values.asSequence().flatten().firstOrNull { it.id == id }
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
                    // Lupa global destacada arriba a la derecha
                    Surface(
                        shape = CircleShape,
                        color = if (isSearchExpanded || searchInput.isNotEmpty()) {
                            TurfEmerald.copy(alpha = 0.2f)
                        } else {
                            TacticalCyan.copy(alpha = 0.14f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (isSearchExpanded || searchInput.isNotEmpty()) {
                                TurfEmerald.copy(alpha = 0.7f)
                            } else {
                                TacticalCyan.copy(alpha = 0.45f)
                            }
                        ),
                        modifier = Modifier.padding(start = 2.dp)
                    ) {
                        IconButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                isSearchExpanded = !isSearchExpanded
                                if (!isSearchExpanded && (searchInput.isNotEmpty() || uiState.searchQuery.isNotEmpty())) {
                                    clearSearchImmediately()
                                }
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("matches_toggle_search_btn")
                        ) {
                            Icon(
                                imageVector = if (isSearchExpanded || searchInput.isNotEmpty()) {
                                    Icons.Default.Close
                                } else {
                                    Icons.Default.Search
                                },
                                contentDescription = "Buscador global de equipos, partidos y jugadores",
                                tint = if (isSearchExpanded || searchInput.isNotEmpty()) {
                                    TurfEmerald
                                } else {
                                    TacticalCyan
                                }
                            )
                        }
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

            // 1. Minimalist Top Bar: 'Liga / Deporte' | 'En vivo 🔴' | '< Hoy >' | '⏱️ Próximas 2 Horas'
            SofascoreTopControlBar(
                selectedSport = uiState.selectedSport,
                selectedLeagueCategory = uiState.selectedLeagueCategory,
                selectedLeagueSlug = uiState.selectedLeagueSlug,
                favoriteLeagueSlugs = uiState.favoriteLeagueSlugs,
                isLiveFilterActive = uiState.selectedStatusFilter == MatchStatusFilter.LIVE,
                liveCount = uiState.liveCount,
                isNext2HoursFilterActive = uiState.selectedStatusFilter == MatchStatusFilter.NEXT_2_HOURS,
                next2HoursCount = uiState.next2HoursCount,
                selectedDateOption = uiState.selectedDateOption,
                onSelectSport = { sport ->
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectSport(sport)
                },
                onSelectLeagueCategory = onSelectLeagueCategory,
                onSelectLeague = onSelectLeague,
                onTogglePinLeague = ::togglePinLeagueWithFeedback,
                onToggleLiveFilter = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val nextFilter = if (uiState.selectedStatusFilter == MatchStatusFilter.LIVE) {
                        MatchStatusFilter.ALL
                    } else {
                        MatchStatusFilter.LIVE
                    }
                    onSelectStatusFilter(nextFilter)
                },
                onToggleNext2HoursFilter = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val nextFilter = if (uiState.selectedStatusFilter == MatchStatusFilter.NEXT_2_HOURS) {
                        MatchStatusFilter.ALL
                    } else {
                        MatchStatusFilter.NEXT_2_HOURS
                    }
                    onSelectStatusFilter(nextFilter)
                    if (nextFilter == MatchStatusFilter.NEXT_2_HOURS) {
                        val todayIdx = PAGER_QUICK_DAYS.indexOf(DateFilterOption.TODAY)
                        if (todayIdx >= 0 && pagerState.currentPage != todayIdx) {
                            scope.launch { pagerState.animateScrollToPage(todayIdx) }
                        }
                    }
                },
                onSelectDate = { opt ->
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectDate(opt)
                    val targetIdx = PAGER_QUICK_DAYS.indexOf(opt)
                    if (targetIdx >= 0 && pagerState.currentPage != targetIdx) {
                        scope.launch { pagerState.animateScrollToPage(targetIdx) }
                    }
                },
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            )

            // Fila rápida de escudos de equipos favoritos (⭐) para abrir directo su partido del día o próximo
            val quickFavTeams = remember(favoriteTeamsMeta, uiState.selectedSport) {
                favoriteTeamsMeta.filter { team ->
                    team.leagueSlug.isBlank() ||
                        SupportedLeagues.sportOf(team.leagueSlug) == uiState.selectedSport
                }
            }
            if (quickFavTeams.isNotEmpty() && !isSearchExpanded && searchInput.isBlank()) {
                FavoriteTeamsQuickCrestsRow(
                    favoriteTeams = quickFavTeams,
                    todayMatches = uiState.rawMatchesFor(DateFilterOption.TODAY).ifEmpty { uiState.matches },
                    onTeamClick = { team ->
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onFavoriteTeamCrestClick(team)
                    },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                )
            }

            // Global Instant SearchBar (zero-lag local searchInput + 250ms debounced filtering + Quick Chips)
            val focusManager = LocalFocusManager.current
            AnimatedVisibility(visible = isSearchExpanded || searchInput.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = searchInput,
                        onValueChange = { searchInput = it },
                        placeholder = {
                            Text(
                                text = if (uiState.selectedSport == SportMode.AMERICAN_FOOTBALL) {
                                    "Buscar jugador, equipo NFL/NCAA o conferencia..."
                                } else {
                                    "Buscar equipo, jugador o liga (ej. Oyarzabal, Toluca, LALIGA)..."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "Buscar",
                                tint = TurfEmerald
                            )
                        },
                        trailingIcon = {
                            if (searchInput.isNotEmpty()) {
                                IconButton(
                                    onClick = { clearSearchImmediately() },
                                    modifier = Modifier.testTag("matches_clear_search_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Limpiar búsqueda",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            } else {
                                IconButton(
                                    onClick = {
                                        isSearchExpanded = false
                                        focusManager.clearFocus()
                                    },
                                    modifier = Modifier.testTag("matches_collapse_search_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Cerrar buscador",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = CarbonSurface,
                            unfocusedContainerColor = CarbonSurface,
                            focusedBorderColor = TurfEmerald,
                            unfocusedBorderColor = TacticalCyan.copy(alpha = 0.48f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(searchFocusRequester)
                            .testTag("matches_search_input")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "🔍 Búsqueda global · Equipos, partidos (Ayer/Hoy/Mañana) y jugadores",
                            style = MaterialTheme.typography.labelSmall,
                            color = TacticalCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (uiState.isLoadingGlobalSearchDays || uiState.isSearchingPlayers) {
                            Spacer(Modifier.width(8.dp))
                            ShimmerBlock(
                                modifier = Modifier
                                    .width(44.dp)
                                    .height(10.dp),
                                shape = RoundedCornerShape(999.dp),
                                accentColor = TurfEmerald
                            )
                        }
                    }

                    // Chips de búsqueda rápida cuando el buscador está abierto y vacío
                    if (isSearchExpanded && searchInput.isBlank()) {
                        QuickSearchSuggestionsStrip(
                            sport = uiState.selectedSport,
                            todayMatches = uiState.rawMatchesFor(DateFilterOption.TODAY).ifEmpty { uiState.matches },
                            favoriteTeamIds = uiState.favoriteTeamIds,
                            favoriteLeagueSlugs = uiState.favoriteLeagueSlugs,
                            onSelectSuggestion = { term ->
                                focusManager.clearFocus()
                                applyQuickSuggestion(term)
                            }
                        )
                    }
                }
            }

            if (uiState.isShowingCachedData) {
                CachedDataBanner(
                    timestampText = uiState.cachedDataTimestampText,
                    onRefresh = onRefresh,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }

            val isUsingQuickDayPager = uiState.selectedDateOption in PAGER_QUICK_DAYS
            val isDebouncedSearchActive by remember {
                derivedStateOf { normalizeSearchText(debouncedQuery).isNotEmpty() }
            }

            if (isDebouncedSearchActive) {
                GlobalSearchResultsContent(
                    uiState = uiState,
                    debouncedQuery = debouncedQuery,
                    onToggleFavoriteTeam = ::toggleFavoriteWithHaptic,
                    onToggleMatchFavorite = ::toggleMatchFavoriteDiscreet,
                    onTogglePinLeague = ::togglePinLeagueWithFeedback,
                    onMatchRowClick = { match ->
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        quickPreviewMatchId = match.id
                        onOpenQuickPreview(match)
                    },
                    onPlayerClick = { player ->
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        focusManager.clearFocus()
                        onOpenSearchPlayer(player)
                    },
                    onClearSearch = {
                        clearSearchImmediately()
                        isSearchExpanded = false
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
            } else if (isUsingQuickDayPager) {
                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = 1,
                    key = { page -> PAGER_QUICK_DAYS[page].name },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("matches_day_horizontal_pager")
                ) { page ->
                    val pageDate = PAGER_QUICK_DAYS[page]
                    MatchesDayPageContent(
                        uiState = uiState,
                        pageDate = pageDate,
                        debouncedQuery = debouncedQuery,
                        onRefresh = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onRefresh()
                        },
                        onToggleFavoriteTeam = ::toggleFavoriteWithHaptic,
                        onToggleMatchFavorite = ::toggleMatchFavoriteDiscreet,
                        onTogglePinLeague = ::togglePinLeagueWithFeedback,
                        onMatchRowClick = { match ->
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            quickPreviewMatchId = match.id
                            onOpenQuickPreview(match)
                        },
                        onExpandOnDemandLeague = onExpandOnDemandLeague,
                        onLoadAllRemainingLeagues = onLoadAllRemainingLeagues
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    MatchesDayPageContent(
                        uiState = uiState,
                        pageDate = uiState.selectedDateOption,
                        debouncedQuery = debouncedQuery,
                        onRefresh = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onRefresh()
                        },
                        onToggleFavoriteTeam = ::toggleFavoriteWithHaptic,
                        onToggleMatchFavorite = ::toggleMatchFavoriteDiscreet,
                        onTogglePinLeague = ::togglePinLeagueWithFeedback,
                        onMatchRowClick = { match ->
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            quickPreviewMatchId = match.id
                            onOpenQuickPreview(match)
                        },
                        onExpandOnDemandLeague = onExpandOnDemandLeague,
                        onLoadAllRemainingLeagues = onLoadAllRemainingLeagues
                    )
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
                savedPreMatchTrend = uiState.savedPreMatchTrends[quickPreviewMatch.id],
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

        // 5. Ficha detallada del jugador seleccionado desde el Buscador Global (mapa de calor y notas)
        val selectedSearchPlayer = uiState.selectedSearchPlayer
        if (selectedSearchPlayer != null) {
            val playerAiKey = "${selectedSearchPlayer.teamId}_${selectedSearchPlayer.id}"
            SearchPlayerDetailBottomSheet(
                player = selectedSearchPlayer,
                isEnriching = uiState.isEnrichingSearchPlayer,
                playerAiState = uiState.searchPlayerAiStates[playerAiKey],
                onAnalyzeWithAi = onAnalyzeSearchPlayerWithAi,
                onDismiss = onDismissSearchPlayer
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MatchesDayPageContent(
    uiState: MatchesUiState,
    pageDate: DateFilterOption,
    debouncedQuery: String,
    onRefresh: () -> Unit,
    onToggleFavoriteTeam: (LeagueTeamOption) -> Unit,
    onToggleMatchFavorite: (FootballMatch) -> Unit,
    onTogglePinLeague: (String) -> Unit,
    onMatchRowClick: (FootballMatch) -> Unit,
    onExpandOnDemandLeague: (String) -> Unit = {},
    onLoadAllRemainingLeagues: () -> Unit = {}
) {
    val pullToRefreshState = rememberPullToRefreshState()
    val listState = rememberLazyListState()
    val scrollScope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val showScrollToTop by remember(listState) {
        derivedStateOf { listState.firstVisibleItemIndex >= 4 }
    }
    val isRefreshingThisPage = uiState.isRefreshing && uiState.selectedDateOption == pageDate
    val isPageLoading = uiState.isDateLoading(pageDate)
    val pageError = uiState.errorFor(pageDate)
    val pageRawMatches = uiState.rawMatchesFor(pageDate)
    val currentUiState by rememberUpdatedState(uiState)
    val currentDebouncedQuery by rememberUpdatedState(debouncedQuery)

    val pageFilteredMatches by remember(pageDate) {
        derivedStateOf {
            currentUiState.filteredMatchesFor(pageDate, queryOverride = currentDebouncedQuery)
        }
    }

    val isSearchActive by remember {
        derivedStateOf { normalizeSearchText(currentDebouncedQuery).length >= 2 }
    }
    val hasSearchExtras = isSearchActive && pageDate == uiState.selectedDateOption && (
        uiState.searchMatchedTeams.isNotEmpty() ||
            uiState.extraSearchUpcomingMatches.isNotEmpty() ||
            uiState.isSearchingMatchesAndTeams
        )

    val favoriteMatchesForDay by remember(pageDate) {
        derivedStateOf {
            val favTeams = currentUiState.favoriteTeamIds
            if (favTeams.isEmpty()) emptyList()
            else pageFilteredMatches
                .filter { it.homeTeam.id in favTeams || it.awayTeam.id in favTeams }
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
    }

    val isTodayPriorityMode = pageDate == DateFilterOption.TODAY
    val activeAndUpcomingMatches by remember(isTodayPriorityMode) {
        derivedStateOf {
            if (isTodayPriorityMode) {
                pageFilteredMatches.filter { it.status != MatchStatus.POST }
            } else {
                pageFilteredMatches
            }
        }
    }
    val finishedTodayMatches by remember(isTodayPriorityMode) {
        derivedStateOf {
            if (isTodayPriorityMode) {
                pageFilteredMatches.filter { it.status == MatchStatus.POST }
            } else {
                emptyList()
            }
        }
    }

    val groupedLeagues by remember(pageDate) {
        derivedStateOf {
            buildLeagueGroups(
                matches = activeAndUpcomingMatches,
                favoriteLeagueSlugs = currentUiState.favoriteLeagueSlugs
            )
        }
    }
    val finishedTodayGroups by remember(pageDate) {
        derivedStateOf {
            buildLeagueGroups(
                matches = finishedTodayMatches,
                favoriteLeagueSlugs = currentUiState.favoriteLeagueSlugs
            )
        }
    }

    val emptySportIcon = if (uiState.selectedSport == SportMode.AMERICAN_FOOTBALL) {
        Icons.Default.SportsFootball
    } else {
        Icons.Default.SportsSoccer
    }

    PullToRefreshBox(
        isRefreshing = isRefreshingThisPage,
        onRefresh = onRefresh,
        state = pullToRefreshState,
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = pullToRefreshState,
                isRefreshing = isRefreshingThisPage,
                containerColor = CarbonElevated,
                color = TurfEmerald,
                modifier = Modifier.align(Alignment.TopCenter)
            )
        },
        modifier = Modifier
            .fillMaxSize()
            .testTag("matches_pull_to_refresh_${pageDate.name}")
    ) {
        when {
            isPageLoading -> {
                MatchesListShimmerSkeleton(isLive = false)
            }

            pageError != null && pageRawMatches.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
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
                            text = pageError,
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

            groupedLeagues.isEmpty() && finishedTodayGroups.isEmpty() && !hasSearchExtras -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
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
                            text = when (uiState.selectedStatusFilter) {
                                MatchStatusFilter.LIVE -> "No hay partidos en vivo en este momento."
                                MatchStatusFilter.NEXT_2_HOURS -> "No hay partidos que comiencen en las próximas 2 horas."
                                else -> "No hay partidos programados para ${pageDate.label.lowercase()}."
                            },
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = when (uiState.selectedStatusFilter) {
                                MatchStatusFilter.LIVE -> "Desactiva '🔴 En Vivo' para ver toda la jornada."
                                MatchStatusFilter.NEXT_2_HOURS -> "Desactiva '⏱️ Próximas 2 Horas' para ver toda la jornada."
                                else -> "Desliza horizontalmente entre Ayer, Hoy y Mañana o desliza hacia abajo para actualizar."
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
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("matches_league_list_${pageDate.name}"),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    val emittedMatchIds = mutableSetOf<String>()

                    if (isSearchActive && (uiState.isSearchingMatchesAndTeams || uiState.searchMatchedTeams.isNotEmpty())) {
                        item(key = "search_clubs_strip", contentType = "search_clubs_strip") {
                            Box(modifier = Modifier.padding(bottom = 10.dp)) {
                                SearchClubsFavoriteStrip(
                                    query = debouncedQuery.trim(),
                                    clubs = uiState.searchMatchedTeams,
                                    favoriteTeamIds = uiState.favoriteTeamIds,
                                    isSearching = uiState.isSearchingMatchesAndTeams,
                                    onToggleFavoriteTeam = onToggleFavoriteTeam
                                )
                            }
                        }
                    }

                    if (favoriteMatchesForDay.isNotEmpty()) {
                        item(key = "my_teams_today_card_${pageDate.name}", contentType = "my_teams_today_card") {
                            Box(modifier = Modifier.padding(bottom = 10.dp)) {
                                FavoriteTeamsTodayCard(
                                    dayLabel = pageDate.label,
                                    matches = favoriteMatchesForDay,
                                    favoriteTeamIds = uiState.favoriteTeamIds,
                                    savedPreMatchTrends = uiState.savedPreMatchTrends,
                                    onToggleMatchFavorite = onToggleMatchFavorite,
                                    onMatchRowClick = onMatchRowClick
                                )
                            }
                        }
                    }

                    groupedLeagues.forEach { group ->
                        leagueGroupMatchItems(
                            group = group,
                            headerKey = "league_hdr_${pageDate.name}_${group.leagueSlug}",
                            emittedMatchIds = emittedMatchIds,
                            favoriteTeamIds = uiState.favoriteTeamIds,
                            savedPreMatchTrends = uiState.savedPreMatchTrends,
                            onToggleMatchFavorite = onToggleMatchFavorite,
                            onTogglePinLeague = { onTogglePinLeague(group.leagueSlug) },
                            onMatchRowClick = onMatchRowClick
                        )
                    }

                    if (isTodayPriorityMode && finishedTodayGroups.isNotEmpty()) {
                        item(
                            key = "finished_matches_section_header_${pageDate.name}",
                            contentType = "finished_matches_header"
                        ) {
                            Box(modifier = Modifier.padding(bottom = 8.dp)) {
                                FinishedMatchesSectionHeader(count = finishedTodayMatches.size)
                            }
                        }
                        finishedTodayGroups.forEach { group ->
                            leagueGroupMatchItems(
                                group = group,
                                headerKey = "league_hdr_fin_${pageDate.name}_${group.leagueSlug}",
                                emittedMatchIds = emittedMatchIds,
                                favoriteTeamIds = uiState.favoriteTeamIds,
                                savedPreMatchTrends = uiState.savedPreMatchTrends,
                                onToggleMatchFavorite = onToggleMatchFavorite,
                                onTogglePinLeague = { onTogglePinLeague(group.leagueSlug) },
                                onMatchRowClick = onMatchRowClick
                            )
                        }
                    }

                    if (isSearchActive && uiState.extraSearchUpcomingMatches.isNotEmpty()) {
                        val searchUpcomingGroups = buildLeagueGroups(
                            matches = uiState.extraSearchUpcomingMatches,
                            favoriteLeagueSlugs = uiState.favoriteLeagueSlugs
                        )
                        searchUpcomingGroups.forEach { group ->
                            leagueGroupMatchItems(
                                group = group,
                                headerKey = "search_upcoming_hdr_${group.leagueSlug}",
                                emittedMatchIds = emittedMatchIds,
                                favoriteTeamIds = uiState.favoriteTeamIds,
                                savedPreMatchTrends = uiState.savedPreMatchTrends,
                                onToggleMatchFavorite = onToggleMatchFavorite,
                                onTogglePinLeague = { onTogglePinLeague(group.leagueSlug) },
                                onMatchRowClick = onMatchRowClick,
                                subtitleOverride = "Próximo encuentro"
                            )
                        }
                    }

                    val unloadedLeagues = uiState.unloadedRemainingLeaguesFor(pageDate)
                    if (!isSearchActive &&
                        uiState.selectedStatusFilter != MatchStatusFilter.LIVE &&
                        uiState.selectedStatusFilter != MatchStatusFilter.NEXT_2_HOURS &&
                        unloadedLeagues.isNotEmpty()
                    ) {
                        item(
                            key = "ondemand_leagues_header_${pageDate.name}",
                            contentType = "ondemand_leagues_header"
                        ) {
                            OnDemandLeaguesHeaderBar(
                                remainingCount = unloadedLeagues.size,
                                isLoadingAll = uiState.isLoadingRemainingLeagues,
                                onLoadAll = onLoadAllRemainingLeagues,
                                modifier = Modifier.padding(top = 10.dp, bottom = 6.dp)
                            )
                        }
                        items(
                            items = unloadedLeagues,
                            key = { league -> "ondemand_league_${pageDate.name}_${league.slug}" },
                            contentType = { "ondemand_league_row" }
                        ) { league ->
                            OnDemandLeagueExpandRow(
                                league = league,
                                isLoading = league.slug in uiState.loadingOnDemandLeagues || uiState.isLoadingRemainingLeagues,
                                onExpand = { onExpandOnDemandLeague(league.slug) },
                                modifier = Modifier.padding(bottom = 6.dp)
                            )
                        }
                    }

                    // Bottom breathing room for floating scroll-to-top button
                    item(key = "matches_bottom_spacer_${pageDate.name}", contentType = "bottom_spacer") {
                        Spacer(Modifier.height(64.dp))
                    }
                }
            }
        }

        // Discreet floating scroll-to-top button (↑) shown on long scroll
        AnimatedVisibility(
            visible = showScrollToTop && !isPageLoading && (groupedLeagues.isNotEmpty() || finishedTodayGroups.isNotEmpty()),
            enter = fadeIn() + scaleIn(initialScale = 0.85f),
            exit = fadeOut() + scaleOut(targetScale = 0.85f),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 18.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = CarbonElevated.copy(alpha = 0.94f),
                border = BorderStroke(1.25.dp, TurfEmerald.copy(alpha = 0.75f)),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        scrollScope.launch { listState.animateScrollToItem(0) }
                    }
                    .testTag("matches_scroll_to_top_btn_${pageDate.name}")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowUp,
                        contentDescription = "Volver arriba",
                        tint = TurfEmerald,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun GlobalSearchResultsContent(
    uiState: MatchesUiState,
    debouncedQuery: String,
    onToggleFavoriteTeam: (LeagueTeamOption) -> Unit,
    onToggleMatchFavorite: (FootballMatch) -> Unit,
    onTogglePinLeague: (String) -> Unit,
    onMatchRowClick: (FootballMatch) -> Unit,
    onPlayerClick: (FeaturedPlayerSummary) -> Unit,
    onClearSearch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currentUiState by rememberUpdatedState(uiState)
    val currentDebouncedQuery by rememberUpdatedState(debouncedQuery)
    val query = debouncedQuery.trim()

    val daySections by remember {
        derivedStateOf {
            currentUiState.globalSearchSections(queryOverride = currentDebouncedQuery)
        }
    }
    val totalMatchesCount by remember {
        derivedStateOf { daySections.sumOf { it.second.size } }
    }
    val matchedPlayers = uiState.searchMatchedPlayers
    val matchdayTeamIds = remember(uiState.globalSearchMatchesByDate, uiState.matches) {
        buildSet {
            (uiState.globalSearchMatchesByDate.values.flatten() + uiState.matches).forEach { m ->
                if (m.homeTeam.id.isNotBlank()) add(m.homeTeam.id)
                if (m.awayTeam.id.isNotBlank()) add(m.awayTeam.id)
            }
        }
    }

    val isAnythingSearching = uiState.isLoadingGlobalSearchDays ||
        uiState.isSearchingMatchesAndTeams ||
        uiState.isSearchingPlayers

    if (daySections.isEmpty() &&
        matchedPlayers.isEmpty() &&
        uiState.searchMatchedTeams.isEmpty() &&
        !isAnythingSearching
    ) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp)
                .testTag("global_search_empty"),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = TacticalCyan.copy(alpha = 0.7f),
                    modifier = Modifier.size(44.dp)
                )
                Text(
                    text = "Sin coincidencias para \"$query\"",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Se buscó en partidos (Ayer, Hoy y Mañana), clubes y jugadores de la jornada.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                OutlinedButton(
                    onClick = onClearSearch,
                    border = BorderStroke(1.dp, TurfEmerald.copy(alpha = 0.6f))
                ) {
                    Text("Limpiar búsqueda", color = TurfEmerald)
                }
            }
        }
        return
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("global_search_results_list"),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        val emittedMatchIds = mutableSetOf<String>()

        item(key = "global_search_summary_banner", contentType = "global_search_summary") {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = CarbonElevated.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, TurfEmerald.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val summaryText = if (isAnythingSearching && totalMatchesCount == 0 && matchedPlayers.isEmpty()) {
                        "Buscando \"$query\" en partidos, clubes y jugadores..."
                    } else {
                        buildString {
                            append("$totalMatchesCount ${if (totalMatchesCount == 1) "partido" else "partidos"}")
                            if (matchedPlayers.isNotEmpty()) {
                                append(" · ${matchedPlayers.size} ${if (matchedPlayers.size == 1) "jugador" else "jugadores"}")
                            }
                        }
                    }
                    Text(
                        text = summaryText,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = TabularNumFeature
                        ),
                        color = TurfEmerald,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = CarbonSurface,
                        border = BorderStroke(0.75.dp, BorderSubtle),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(onClick = onClearSearch)
                    ) {
                        Text(
                            text = "Cerrar",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        // Sección simultánea: Jugadores cargados en la jornada / ESPN
        if (query.length >= 2 && (matchedPlayers.isNotEmpty() || uiState.isSearchingPlayers)) {
            item(key = "global_search_players_header", contentType = "global_players_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp, bottom = 6.dp, start = 4.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "⚡ Jugadores",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = TacticalCyan
                    )
                    if (uiState.isSearchingPlayers && matchedPlayers.isEmpty()) {
                        Text(
                            text = "Buscando jugadores...",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else if (matchedPlayers.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = TacticalCyan.copy(alpha = 0.14f),
                            border = BorderStroke(0.75.dp, TacticalCyan.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = "${matchedPlayers.size} ${if (matchedPlayers.size == 1) "ficha" else "fichas"} · Toca para abrir",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = TabularNumFeature
                                ),
                                color = TacticalCyan,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            if (matchedPlayers.isEmpty() && uiState.isSearchingPlayers) {
                item(key = "global_search_players_shimmer", contentType = "global_players_shimmer") {
                    ShimmerBlock(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(60.dp)
                            .padding(bottom = 10.dp),
                        shape = RoundedCornerShape(14.dp),
                        accentColor = TacticalCyan
                    )
                }
            } else {
                itemsIndexed(
                    items = matchedPlayers,
                    key = { idx, p -> "global_search_player_${idx}_${p.teamId}_${p.id}_${p.name}" },
                    contentType = { _, _ -> "global_search_player_card" }
                ) { _, player ->
                    Box(modifier = Modifier.padding(bottom = 8.dp)) {
                        GlobalSearchPlayerCard(
                            player = player,
                            isInMatchday = player.teamId.isNotBlank() && player.teamId in matchdayTeamIds,
                            onClick = { onPlayerClick(player) }
                        )
                    }
                }
            }
        }

        if (query.length >= 2 && (uiState.isSearchingMatchesAndTeams || uiState.searchMatchedTeams.isNotEmpty())) {
            item(key = "global_search_clubs_strip", contentType = "search_clubs_strip") {
                Box(modifier = Modifier.padding(bottom = 10.dp)) {
                    SearchClubsFavoriteStrip(
                        query = query,
                        clubs = uiState.searchMatchedTeams,
                        favoriteTeamIds = uiState.favoriteTeamIds,
                        isSearching = uiState.isSearchingMatchesAndTeams,
                        onToggleFavoriteTeam = onToggleFavoriteTeam
                    )
                }
            }
        }

        daySections.forEach { (dayOption, dayMatches) ->
            val dayHeaderTitle = when (dayOption) {
                DateFilterOption.TODAY -> "🔴 Hoy"
                DateFilterOption.TOMORROW -> "📅 Mañana"
                DateFilterOption.YESTERDAY -> "⏮️ Ayer"
                DateFilterOption.NEXT_DAYS -> "📆 Próximos días"
                DateFilterOption.PAST_WEEK -> "Últimos 7 días"
            }
            val dayAccent = when (dayOption) {
                DateFilterOption.TODAY -> TurfEmerald
                DateFilterOption.TOMORROW -> TacticalCyan
                else -> AmberGold
            }

            item(key = "global_day_header_${dayOption.name}", contentType = "global_day_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 6.dp, start = 4.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = dayHeaderTitle,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = dayAccent
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = dayAccent.copy(alpha = 0.14f),
                        border = BorderStroke(0.75.dp, dayAccent.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = "${dayMatches.size} ${if (dayMatches.size == 1) "juego" else "juegos"}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = TabularNumFeature
                            ),
                            color = dayAccent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            val leagueGroups = buildLeagueGroups(
                matches = dayMatches,
                favoriteLeagueSlugs = uiState.favoriteLeagueSlugs
            )
            leagueGroups.forEach { group ->
                leagueGroupMatchItems(
                    group = group,
                    headerKey = "global_hdr_${dayOption.name}_${group.leagueSlug}",
                    emittedMatchIds = emittedMatchIds,
                    favoriteTeamIds = uiState.favoriteTeamIds,
                    savedPreMatchTrends = uiState.savedPreMatchTrends,
                    onToggleMatchFavorite = onToggleMatchFavorite,
                    onTogglePinLeague = { onTogglePinLeague(group.leagueSlug) },
                    onMatchRowClick = onMatchRowClick,
                    subtitleOverride = if (dayOption == DateFilterOption.NEXT_DAYS) "Próximo encuentro" else null
                )
            }
        }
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
                { it.dateIso },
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
            .thenByDescending { group -> group.matches.any { it.status == MatchStatus.PRE } }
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
    isNext2HoursFilterActive: Boolean,
    next2HoursCount: Int,
    selectedDateOption: DateFilterOption,
    onSelectSport: (SportMode) -> Unit,
    onSelectLeagueCategory: (LeagueCategory) -> Unit,
    onSelectLeague: (String) -> Unit,
    onTogglePinLeague: (String) -> Unit,
    onToggleLiveFilter: () -> Unit,
    onToggleNext2HoursFilter: () -> Unit,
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

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Row 1: Dropdown 'Liga / Deporte' + Chip '🔴 En Vivo (N)'
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 1) Dropdown 'Liga / Deporte'
            Box(modifier = Modifier.weight(1f)) {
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
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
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
                        val isAllItem = league.slug == "all" || league.slug == "all_american"
                        val isPinned = !isAllItem && league.slug in favoriteLeagueSlugs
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
                                        if (league.region.isNotBlank() && !isAllItem) {
                                            Text(
                                                text = if (isPinned) "${league.region} · Fijada arriba" else league.region,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isPinned) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    if (!isAllItem) {
                                        IconButton(
                                            onClick = { onTogglePinLeague(league.slug) },
                                            modifier = Modifier
                                                .size(32.dp)
                                                .testTag("dropdown_pin_league_${league.slug}")
                                        ) {
                                            Icon(
                                                imageVector = if (isPinned) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                                contentDescription = if (isPinned) {
                                                    "Quitar liga fijada ${league.name}"
                                                } else {
                                                    "Fijar liga ${league.name}"
                                                },
                                                tint = if (isPinned) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    if (isSelected) {
                                        Spacer(Modifier.width(4.dp))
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

            // 2) Tappable Chip '🔴 En Vivo' with active live match counter
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isLiveFilterActive) LiveCrimson.copy(alpha = 0.24f) else CarbonSurface,
                border = BorderStroke(
                    width = if (isLiveFilterActive) 1.5.dp else 1.dp,
                    color = if (isLiveFilterActive) LiveCrimson else if (liveCount > 0) LiveCrimson.copy(alpha = 0.5f) else BorderSubtle
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onToggleLiveFilter)
                    .testTag("en_vivo_toggle_btn")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .alpha(if (isLiveFilterActive || liveCount > 0) dotAlpha else 0.7f)
                            .clip(CircleShape)
                            .background(LiveCrimson)
                    )
                    Text(
                        text = if (isLiveFilterActive) "Solo En Vivo" else "En Vivo",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = if (isLiveFilterActive) LiveCrimson else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (liveCount > 0) {
                            LiveCrimson.copy(alpha = if (isLiveFilterActive) 0.9f else 0.22f)
                        } else {
                            CarbonElevated
                        }
                    ) {
                        Text(
                            text = "$liveCount",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 11.sp
                            ),
                            color = if (liveCount > 0 && isLiveFilterActive) {
                                Color.White
                            } else if (liveCount > 0) {
                                LiveCrimson
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
            }
        }

        // Row 2: Quick Day Tabs 'Ayer' | 'Hoy' | 'Mañana' + compact extended range dropdown
        val quickDays = remember {
            listOf(
                DateFilterOption.YESTERDAY to "Ayer",
                DateFilterOption.TODAY to "Hoy",
                DateFilterOption.TOMORROW to "Mañana"
            )
        }
        val isExtendedDate = selectedDateOption == DateFilterOption.PAST_WEEK ||
            selectedDateOption == DateFilterOption.NEXT_DAYS

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = CarbonSurface,
                border = BorderStroke(1.dp, BorderSubtle),
                modifier = Modifier
                    .weight(1f)
                    .testTag("quick_date_tabs_bar")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    quickDays.forEach { (option, label) ->
                        val active = selectedDateOption == option
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = if (active) TurfEmeraldContainer else Color.Transparent,
                            border = if (active) BorderStroke(1.dp, TurfEmerald.copy(alpha = 0.75f)) else null,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 38.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .clickable { onSelectDate(option) }
                                .testTag("quick_date_tab_${option.name}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold
                                    ),
                                    color = if (active) TurfEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            Box {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isExtendedDate) TacticalCyan.copy(alpha = 0.2f) else CarbonSurface,
                    border = BorderStroke(
                        1.dp,
                        if (isExtendedDate) TacticalCyan else BorderSubtle
                    ),
                    modifier = Modifier
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { dateDropdownExpanded = true }
                        .testTag("date_extended_menu_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = when (selectedDateOption) {
                                DateFilterOption.PAST_WEEK -> "7 días"
                                DateFilterOption.NEXT_DAYS -> "+14d"
                                else -> "Más"
                            },
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (isExtendedDate) TacticalCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = "Más rangos de fecha",
                            tint = if (isExtendedDate) TacticalCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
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

    // Row 3: Quick Filter Chip '⏱️ Próximas 2 Horas'
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = if (isNext2HoursFilterActive) {
                TacticalCyan.copy(alpha = 0.22f)
            } else {
                CarbonSurface
            },
            border = BorderStroke(
                width = if (isNext2HoursFilterActive) 1.5.dp else 1.dp,
                color = if (isNext2HoursFilterActive) {
                    TacticalCyan
                } else if (next2HoursCount > 0) {
                    TacticalCyan.copy(alpha = 0.45f)
                } else {
                    BorderSubtle
                }
            ),
            modifier = Modifier
                .heightIn(min = 34.dp)
                .clip(RoundedCornerShape(999.dp))
                .clickable(onClick = onToggleNext2HoursFilter)
                .testTag("next_2_hours_filter_chip")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "⏱️ Próximas 2 Horas",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold
                    ),
                    color = if (isNext2HoursFilterActive) TacticalCyan else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (next2HoursCount > 0) {
                        TacticalCyan.copy(alpha = if (isNext2HoursFilterActive) 0.90f else 0.20f)
                    } else {
                        CarbonElevated
                    }
                ) {
                    Text(
                        text = "$next2HoursCount",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 11.sp
                        ),
                        color = if (next2HoursCount > 0 && isNext2HoursFilterActive) {
                            PitchObsidian
                        } else if (next2HoursCount > 0) {
                            TacticalCyan
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                    )
                }
                if (isNext2HoursFilterActive) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Quitar filtro Próximas 2 Horas",
                        tint = TacticalCyan,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}
}

@Composable
private fun FavoriteTeamsTodayCard(
    dayLabel: String,
    matches: List<FootballMatch>,
    favoriteTeamIds: Set<String>,
    savedPreMatchTrends: Map<String, SavedPreMatchTrend>,
    onToggleMatchFavorite: (FootballMatch) -> Unit,
    onMatchRowClick: (FootballMatch) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = GlassSurface,
        border = BorderStroke(1.dp, glassCardBorderBrush(accent = AmberGold, alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("my_teams_today_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(glassSurfaceBrush(topHighlightAlpha = 0.06f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AmberGold.copy(alpha = 0.11f))
                    .padding(horizontal = 12.dp, vertical = 9.dp),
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
                        border = BorderStroke(0.75.dp, AmberGold.copy(alpha = 0.58f)),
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
                            text = "⭐ Mis Equipos · $dayLabel",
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
                    border = BorderStroke(0.75.dp, TurfEmerald.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = "${matches.size} ${if (matches.size == 1) "juego" else "juegos"}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = TabularNumFeature
                        ),
                        color = TurfEmerald,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }
            }

            HorizontalDivider(color = AmberGold.copy(alpha = 0.25f))

            val hasActiveOrUpcomingFav = matches.any { it.status != MatchStatus.POST }
            matches.forEachIndexed { index, match ->
                val prevMatch = matches.getOrNull(index - 1)
                if (hasActiveOrUpcomingFav && match.status == MatchStatus.POST && (prevMatch == null || prevMatch.status != MatchStatus.POST)) {
                    InlineFinishedSubheader(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                }
                CompactSofascoreMatchRow(
                    match = match,
                    favoriteTeamIds = favoriteTeamIds,
                    savedPreMatchTrend = savedPreMatchTrends[match.id],
                    showLeagueBadge = true,
                    onToggleMatchFavorite = { onToggleMatchFavorite(match) },
                    onClick = { onMatchRowClick(match) }
                )
                val nextMatch = matches.getOrNull(index + 1)
                val nextStartsFinished = nextMatch?.status == MatchStatus.POST && match.status != MatchStatus.POST && hasActiveOrUpcomingFav
                if (index < matches.lastIndex && !nextStartsFinished) {
                    HorizontalDivider(
                        color = BorderSubtle.copy(alpha = 0.45f),
                        modifier = Modifier.padding(horizontal = 14.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun FinishedMatchesSectionHeader(
    count: Int,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = CarbonSurface.copy(alpha = 0.78f),
        border = BorderStroke(0.75.dp, BorderSubtle.copy(alpha = 0.75f)),
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp)
            .testTag("finished_matches_section_header")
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
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.FactCheck,
                    contentDescription = null,
                    tint = LoserSoftGray,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Partidos Finalizados",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = NeutralTeamWhite.copy(alpha = 0.85f)
                )
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = CarbonElevated,
                border = BorderStroke(0.75.dp, BorderSubtle)
            ) {
                Text(
                    text = "$count ${if (count == 1) "juego" else "juegos"}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = TabularNumFeature
                    ),
                    color = LoserSoftGray,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun InlineFinishedSubheader(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        HorizontalDivider(
            color = BorderSubtle.copy(alpha = 0.6f),
            modifier = Modifier.weight(1f)
        )
        Text(
            text = "Partidos Finalizados",
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 10.5.sp
            ),
            color = LoserSoftGray
        )
        HorizontalDivider(
            color = BorderSubtle.copy(alpha = 0.6f),
            modifier = Modifier.weight(1f)
        )
    }
}

/**
 * Emite una liga en LazyColumn con su encabezado y cada encuentro como item individual
 * con clave única estable `key = { match.id }` para eliminar lag y recomposiciones pesadas.
 */
private fun LazyListScope.leagueGroupMatchItems(
    group: LeagueMatchGroup,
    headerKey: String,
    emittedMatchIds: MutableSet<String>,
    favoriteTeamIds: Set<String>,
    savedPreMatchTrends: Map<String, SavedPreMatchTrend>,
    onToggleMatchFavorite: (FootballMatch) -> Unit,
    onTogglePinLeague: () -> Unit,
    onMatchRowClick: (FootballMatch) -> Unit,
    subtitleOverride: String? = null
) {
    val uniqueMatches = group.matches.filter { m ->
        val stableId = m.id.ifBlank { "${m.leagueSlug}_${m.homeTeam.id}_${m.awayTeam.id}_${m.dateEpochMs}" }
        emittedMatchIds.add(stableId)
    }
    if (uniqueMatches.isEmpty()) return

    val hasLive = uniqueMatches.any { it.status == MatchStatus.LIVE }
    val cardAccent = when {
        group.isPinned -> AmberGold
        hasLive -> LiveCrimson
        else -> TacticalCyan
    }
    val borderAlpha = if (group.isPinned) 0.55f else if (hasLive) 0.45f else 0.28f
    val hasActiveOrUpcoming = uniqueMatches.any { it.status != MatchStatus.POST }

    item(key = headerKey, contentType = "league_group_header") {
        LeagueGroupHeaderBar(
            group = group,
            matchCount = uniqueMatches.size,
            cardAccent = cardAccent,
            borderAlpha = borderAlpha,
            onTogglePinLeague = onTogglePinLeague,
            subtitleOverride = subtitleOverride
        )
    }

    itemsIndexed(
        items = uniqueMatches,
        key = { _, match ->
            match.id.ifBlank { "${match.leagueSlug}_${match.homeTeam.id}_${match.awayTeam.id}_${match.dateEpochMs}" }
        },
        contentType = { _, _ -> "compact_match_row" }
    ) { index, match ->
        val isLast = index == uniqueMatches.lastIndex
        val prevMatch = uniqueMatches.getOrNull(index - 1)
        val showInlineFinished = hasActiveOrUpcoming &&
            match.status == MatchStatus.POST &&
            (prevMatch == null || prevMatch.status != MatchStatus.POST)
        val rowShape = if (isLast) {
            RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp)
        } else {
            RoundedCornerShape(0.dp)
        }
        Surface(
            shape = rowShape,
            color = GlassSurface,
            border = BorderStroke(
                width = 0.75.dp,
                color = cardAccent.copy(alpha = borderAlpha * 0.72f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = if (isLast) 10.dp else 0.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (showInlineFinished) {
                    InlineFinishedSubheader(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                }
                CompactSofascoreMatchRow(
                    match = match,
                    favoriteTeamIds = favoriteTeamIds,
                    savedPreMatchTrend = savedPreMatchTrends[match.id],
                    showLeagueBadge = false,
                    onToggleMatchFavorite = { onToggleMatchFavorite(match) },
                    onClick = { onMatchRowClick(match) }
                )
            }
        }
    }
}

@Composable
private fun LeagueGroupHeaderBar(
    group: LeagueMatchGroup,
    matchCount: Int,
    cardAccent: Color,
    borderAlpha: Float,
    onTogglePinLeague: () -> Unit,
    subtitleOverride: String? = null
) {
    val leagueIcon = when {
        group.leagueInfo.sport == SportMode.AMERICAN_FOOTBALL -> Icons.Default.SportsFootball
        group.leagueInfo.category == LeagueCategory.INTERNATIONAL -> Icons.Default.EmojiEvents
        group.leagueInfo.category == LeagueCategory.NATIONAL_TEAMS -> Icons.Default.Public
        else -> Icons.Default.SportsSoccer
    }

    Surface(
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
        color = CarbonElevated.copy(alpha = 0.88f),
        border = BorderStroke(
            width = 1.dp,
            brush = glassCardBorderBrush(accent = cardAccent, alpha = borderAlpha)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("league_group_card_${group.leagueSlug}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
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
                        if (group.isPinned) AmberGold.copy(alpha = 0.55f) else TacticalCyan.copy(alpha = 0.36f)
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
                        text = "$regionText • $matchCount ${if (matchCount == 1) "partido" else "partidos"}",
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
    }
}

private val WinnerBrightWhite = Color(0xFFFFFFFF)
private val NeutralTeamWhite = Color(0xFFE6EDF5)
private val LoserSoftGray = Color(0xFF7B8B9E)

@Composable
private fun CompactSofascoreMatchRow(
    match: FootballMatch,
    favoriteTeamIds: Set<String>,
    savedPreMatchTrend: SavedPreMatchTrend? = null,
    showLeagueBadge: Boolean = false,
    onToggleMatchFavorite: () -> Unit,
    onClick: () -> Unit
) {
    val isLive = match.status == MatchStatus.LIVE
    val isPost = match.status == MatchStatus.POST
    val isPre = match.status == MatchStatus.PRE
    val hScore = match.homeTeam.score ?: 0
    val aScore = match.awayTeam.score ?: 0
    val homeWon = isPost && hScore > aScore
    val awayWon = isPost && aScore > hScore
    val homeLeadingLive = isLive && hScore > aScore
    val awayLeadingLive = isLive && aScore > hScore
    val isMatchFav = match.homeTeam.id in favoriteTeamIds || match.awayTeam.id in favoriteTeamIds

    val homeNameColor = when {
        homeWon || homeLeadingLive -> WinnerBrightWhite
        awayWon -> LoserSoftGray
        else -> NeutralTeamWhite
    }
    val awayNameColor = when {
        awayWon || awayLeadingLive -> WinnerBrightWhite
        homeWon -> LoserSoftGray
        else -> NeutralTeamWhite
    }
    val homeNameWeight = when {
        homeWon || homeLeadingLive -> FontWeight.Bold
        awayWon -> FontWeight.Normal
        else -> FontWeight.Medium
    }
    val awayNameWeight = when {
        awayWon || awayLeadingLive -> FontWeight.Bold
        homeWon -> FontWeight.Normal
        else -> FontWeight.Medium
    }

    val liveDotAlpha = if (isLive) {
        val pulseTransition = rememberInfiniteTransition(label = "row_live_pulse_${match.id}")
        val animatedAlpha by pulseTransition.animateFloat(
            initialValue = 1f,
            targetValue = 0.25f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 700),
                repeatMode = RepeatMode.Reverse
            ),
            label = "row_live_dot_alpha"
        )
        animatedAlpha
    } else {
        1f
    }

    val latestLiveGoal = remember(match.events, match.homeTeam, match.awayTeam, isLive) {
        if (isLive) match.latestLiveGoalHighlight() else null
    }
    val separatedHighlights = remember(match.events, match.homeTeam, match.awayTeam, isLive, latestLiveGoal) {
        if (!isLive || latestLiveGoal == null) match.separatedCardHighlights() else null
    }
    val rowVenueLabel = remember(match.venue, match.isNeutralSite, match.homeTeam.shortName) {
        match.formatVenueWithOwnership()
    }
    val rowBroadcastLabel = remember(match.broadcastChannels) {
        match.formatBroadcastLabel()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp)
            .testTag("match_row_${match.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left Column: Kickoff Time + Pulsing Live Minute / Status (Tabular numerals)
            Column(
                modifier = Modifier.width(56.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                if (isLive) {
                    val liveMin = match.clockDisplay.ifBlank {
                        match.statusDetail.ifBlank { "Vivo" }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .alpha(liveDotAlpha)
                                .clip(CircleShape)
                                .background(LiveCrimson)
                        )
                        Text(
                            text = liveMin,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 11.5.sp,
                                fontFeatureSettings = TabularNumFeature
                            ),
                            color = LiveCrimson,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = match.localTimeDisplay.ifBlank { "--:--" },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontFeatureSettings = TabularNumFeature
                        ),
                        color = LoserSoftGray,
                        maxLines = 1
                    )
                } else {
                    Text(
                        text = match.localTimeDisplay.ifBlank { "--:--" },
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (isPre) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 12.sp,
                            fontFeatureSettings = TabularNumFeature
                        ),
                        color = if (isPre) NeutralTeamWhite else LoserSoftGray,
                        maxLines = 1
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (isPost) "Final" else "Prog.",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (isPost) FontWeight.SemiBold else FontWeight.Medium,
                            fontSize = 10.5.sp
                        ),
                        color = if (isPost) LoserSoftGray else TacticalCyan.copy(alpha = 0.78f),
                        maxLines = 1,
                        textAlign = TextAlign.Center
                    )
                }
            }

            // Subtle Vertical Divider
            Box(
                modifier = Modifier
                    .padding(horizontal = 8.dp)
                    .width(1.dp)
                    .height(38.dp)
                    .background(
                        if (isLive) LiveCrimson.copy(alpha = 0.65f) else BorderSubtle.copy(alpha = 0.7f)
                    )
            )

            // Center Column: Clean Home & Away Team Rows + Live Pressure Pill
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TeamCrest(
                        logoUrl = match.homeTeam.logoUrl,
                        abbreviation = match.homeTeam.abbreviation,
                        size = 22.dp,
                        accentColor = TurfEmerald
                    )
                    Text(
                        text = match.homeTeam.shortName,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = homeNameWeight,
                            fontSize = 14.5.sp
                        ),
                        color = homeNameColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TeamCrest(
                        logoUrl = match.awayTeam.logoUrl,
                        abbreviation = match.awayTeam.abbreviation,
                        size = 22.dp,
                        accentColor = TacticalCyan
                    )
                    Text(
                        text = match.awayTeam.shortName,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = awayNameWeight,
                            fontSize = 14.5.sp
                        ),
                        color = awayNameColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }

                val momentum = remember(match.stats, match.events, match.currentMinute, match.gridironSituation, isLive) {
                    if (isLive) LiveMomentumCalculator.calculate(match) else null
                }
                if (isLive && momentum?.hasHighPressure == true && momentum.dominantShortName.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = LiveCrimson.copy(alpha = 0.14f),
                        border = BorderStroke(0.75.dp, LiveCrimson.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .padding(top = 1.dp)
                            .testTag("match_pressure_badge_${match.id}")
                    ) {
                        Text(
                            text = "🔥 Presión: ${momentum.dominantShortName}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = LiveCrimson,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            // Right Column: Aligned Tabular Scores + Single Discreet Favorite Button
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(min = 28.dp)
                        .padding(horizontal = 4.dp),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val homeScoreText = if (isPre) "–" else hScore.toString()
                    val awayScoreText = if (isPre) "–" else aScore.toString()

                    Text(
                        text = homeScoreText,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = when {
                                isLive || homeWon -> FontWeight.ExtraBold
                                awayWon -> FontWeight.Medium
                                else -> FontWeight.SemiBold
                            },
                            fontSize = 15.5.sp,
                            fontFeatureSettings = TabularNumFeature
                        ),
                        color = when {
                            isLive -> LiveCrimson
                            homeWon -> WinnerBrightWhite
                            awayWon -> LoserSoftGray
                            isPre -> LoserSoftGray.copy(alpha = 0.55f)
                            else -> NeutralTeamWhite
                        }
                    )
                    Text(
                        text = awayScoreText,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = when {
                                isLive || awayWon -> FontWeight.ExtraBold
                                homeWon -> FontWeight.Medium
                                else -> FontWeight.SemiBold
                            },
                            fontSize = 15.5.sp,
                            fontFeatureSettings = TabularNumFeature
                        ),
                        color = when {
                            isLive -> LiveCrimson
                            awayWon -> WinnerBrightWhite
                            homeWon -> LoserSoftGray
                            isPre -> LoserSoftGray.copy(alpha = 0.55f)
                            else -> NeutralTeamWhite
                        }
                    )
                }

                IconButton(
                    onClick = onToggleMatchFavorite,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("match_fav_star_${match.id}")
                ) {
                    Icon(
                        imageVector = if (isMatchFav) Icons.Filled.Star else Icons.Outlined.StarOutline,
                        contentDescription = if (isMatchFav) {
                            "Quitar partido de favoritos"
                        } else {
                            "Marcar partido como favorito"
                        },
                        tint = if (isMatchFav) AmberGold else LoserSoftGray.copy(alpha = 0.55f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Full-Width Compact Footer: Post-Match Verification Badge + Latest Live Goal / Scorers + Venue + Broadcast
        val postVerification = remember(match.id, isPost, hScore, aScore, match.stats, match.events, savedPreMatchTrend) {
            if (isPost && savedPreMatchTrend != null) {
                evaluateSavedPreMatchTrend(match, savedPreMatchTrend)
            } else null
        }
        val hasHighlights = latestLiveGoal != null || (separatedHighlights?.hasAny == true)
        if (postVerification != null || hasHighlights || rowVenueLabel.isNotBlank() || rowBroadcastLabel.isNotBlank()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, end = 10.dp, top = 6.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                if (postVerification != null) {
                    PostMatchTrendVerificationBadge(
                        result = postVerification,
                        compact = true
                    )
                }
                if (latestLiveGoal != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = TurfEmerald.copy(alpha = 0.12f),
                        border = BorderStroke(0.75.dp, TurfEmerald.copy(alpha = 0.42f)),
                        modifier = Modifier.testTag("match_live_goal_${match.id}")
                    ) {
                        Text(
                            text = latestLiveGoal,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = TabularNumFeature
                            ),
                            color = Color(0xFFD5F5E3),
                            maxLines = 2,
                            softWrap = true,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                } else if (separatedHighlights != null && separatedHighlights.hasAny) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("match_highlights_${match.id}")
                    ) {
                        if (separatedHighlights.homeLineText.isNotBlank()) {
                            val homeOnlyRed = separatedHighlights.homeHasRedCard &&
                                !separatedHighlights.homeLineText.startsWith("⚽")
                            Text(
                                text = separatedHighlights.homeLineText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    lineHeight = 14.sp,
                                    fontWeight = if (homeOnlyRed) FontWeight.Bold else FontWeight.Medium,
                                    fontFeatureSettings = TabularNumFeature
                                ),
                                color = if (homeOnlyRed) Color(0xFFFF8A80) else Color(0xFFD5F5E3),
                                maxLines = 2,
                                softWrap = true,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("match_home_highlights_${match.id}")
                            )
                        }
                        if (separatedHighlights.awayLineText.isNotBlank()) {
                            val awayOnlyRed = separatedHighlights.awayHasRedCard &&
                                !separatedHighlights.awayLineText.startsWith("⚽")
                            Text(
                                text = separatedHighlights.awayLineText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    lineHeight = 14.sp,
                                    fontWeight = if (awayOnlyRed) FontWeight.Bold else FontWeight.Medium,
                                    fontFeatureSettings = TabularNumFeature
                                ),
                                color = if (awayOnlyRed) Color(0xFFFF8A80) else TacticalCyan.copy(alpha = 0.92f),
                                maxLines = 2,
                                softWrap = true,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("match_away_highlights_${match.id}")
                            )
                        }
                    }
                }

                if (rowVenueLabel.isNotBlank() || rowBroadcastLabel.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (rowVenueLabel.isNotBlank()) {
                            Text(
                                text = rowVenueLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = if (match.isNeutralSite) FontWeight.SemiBold else FontWeight.Normal
                                ),
                                color = if (match.isNeutralSite) {
                                    AmberGold
                                } else {
                                    LoserSoftGray.copy(alpha = 0.85f)
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("match_venue_${match.id}")
                            )
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                        if (rowBroadcastLabel.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = TacticalCyan.copy(alpha = 0.11f),
                                border = BorderStroke(0.75.dp, TacticalCyan.copy(alpha = 0.35f)),
                                modifier = Modifier.testTag("match_broadcast_${match.id}")
                            ) {
                                Text(
                                    text = rowBroadcastLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = TacticalCyan,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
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

@Composable
private fun FavoriteTeamsQuickCrestsRow(
    favoriteTeams: List<LeagueTeamOption>,
    todayMatches: List<FootballMatch>,
    onTeamClick: (LeagueTeamOption) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        modifier = modifier
            .fillMaxWidth()
            .testTag("favorite_teams_quick_crests_row"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(vertical = 2.dp)
    ) {
        items(
            items = favoriteTeams,
            key = { "fav_quick_crest_${it.teamId}_${it.shortName}" },
            contentType = { "fav_quick_crest" }
        ) { team ->
            val teamMatchToday = remember(team.teamId, todayMatches) {
                todayMatches.firstOrNull { m ->
                    (team.teamId.isNotBlank() && (m.homeTeam.id == team.teamId || m.awayTeam.id == team.teamId))
                }
            }
            val isLive = teamMatchToday?.status == MatchStatus.LIVE
            val playsToday = teamMatchToday != null
            val borderColor = when {
                isLive -> LiveCrimson.copy(alpha = 0.85f)
                playsToday -> TurfEmerald.copy(alpha = 0.72f)
                else -> AmberGold.copy(alpha = 0.45f)
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = CarbonSurface,
                border = BorderStroke(1.dp, borderColor),
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onTeamClick(team) }
                    .testTag("fav_quick_crest_${team.teamId}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box {
                        TeamCrest(
                            logoUrl = team.logoUrl,
                            abbreviation = team.shortName.take(3).uppercase(),
                            size = 28.dp,
                            accentColor = if (isLive) LiveCrimson else AmberGold
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        isLive -> LiveCrimson
                                        playsToday -> TurfEmerald
                                        else -> AmberGold
                                    }
                                )
                        )
                    }
                    Column {
                        Text(
                            text = team.shortName.ifBlank { team.name },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 76.dp)
                        )
                        Text(
                            text = when {
                                isLive -> "🔴 ${teamMatchToday?.homeTeam?.score ?: 0}-${teamMatchToday?.awayTeam?.score ?: 0}"
                                playsToday -> teamMatchToday?.localTimeDisplay?.ifBlank { "Hoy" } ?: "Hoy"
                                else -> "Próximo →"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.sp,
                                fontWeight = if (isLive) FontWeight.ExtraBold else FontWeight.Medium
                            ),
                            color = when {
                                isLive -> LiveCrimson
                                playsToday -> TurfEmerald
                                else -> AmberGold
                            },
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OnDemandLeaguesHeaderBar(
    remainingCount: Int,
    isLoadingAll: Boolean,
    onLoadAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = CarbonElevated,
        border = BorderStroke(1.dp, TacticalCyan.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Otras ligas bajo demanda ($remainingCount)",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Toca cualquier torneo para cargar sus partidos al instante",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = TacticalCyan.copy(alpha = 0.16f),
                border = BorderStroke(0.8.dp, TacticalCyan.copy(alpha = 0.6f)),
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(enabled = !isLoadingAll) { onLoadAll() }
                    .testTag("matches_load_all_leagues_btn")
            ) {
                Text(
                    text = if (isLoadingAll) "Cargando..." else "Cargar todas",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = TacticalCyan,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
    }
}

@Composable
private fun OnDemandLeagueExpandRow(
    league: LeagueInfo,
    isLoading: Boolean,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = !isLoading) { onExpand() }
            .testTag("ondemand_league_expand_${league.slug}"),
        shape = RoundedCornerShape(12.dp),
        color = CarbonSurface,
        border = BorderStroke(1.dp, BorderSubtle.copy(alpha = 0.65f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Default.Public,
                    contentDescription = null,
                    tint = TacticalCyan,
                    modifier = Modifier.size(16.dp)
                )
                Column {
                    Text(
                        text = league.name,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = league.category.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
            if (isLoading) {
                ShimmerBlock(
                    modifier = Modifier
                        .width(56.dp)
                        .height(14.dp),
                    shape = RoundedCornerShape(999.dp),
                    accentColor = TurfEmerald
                )
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Cargar",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = TurfEmerald
                    )
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = "Expandir ${league.shortName}",
                        tint = TurfEmerald,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

