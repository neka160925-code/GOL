package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Leaderboard
import androidx.compose.material.icons.outlined.SportsSoccer
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.components.AppUpdateDialog
import com.example.ui.components.ProvideSharedLivePulse
import com.example.ui.components.ShimmerBlock
import com.example.ui.screens.AccuracyHistoryScreen
import com.example.ui.screens.FavoritosCalendarScreen
import com.example.ui.screens.FavoritesAlertsScreen
import com.example.ui.screens.LiveMatchesScreen
import com.example.ui.screens.MatchDetailScreen
import com.example.ui.screens.MatchesScreen
import com.example.ui.screens.ParlayBuilderScreen
import com.example.ui.screens.PlayersScreen
import com.example.ui.screens.PredictorLabScreen
import com.example.ui.screens.StandingsScreen
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.GolMetricsTheme
import com.example.ui.theme.LiveCrimson
import com.example.ui.theme.PitchObsidian
import com.example.ui.theme.TacticalCyan
import com.example.ui.theme.TurfEmerald
import com.example.ui.theme.TurfEmeraldContainer
import com.example.ui.theme.cyberPitchBorderBrush
import com.example.data.MatchStatus
import com.example.data.SportMode
import com.example.viewmodel.FootballViewModel
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val ROUTE_MATCHES = "matches"
private const val ROUTE_LIVE = "live"
private const val ROUTE_FAVORITES_CALENDAR = "favorites_calendar"
private const val ROUTE_PREDICTOR = "predictor"
private const val ROUTE_PLAYERS = "players"
private const val ROUTE_STANDINGS = "standings"
private const val ROUTE_MATCH_DETAIL = "match_detail"
private const val ROUTE_FAVORITES_ALERTS = "favorites_alerts"
private const val ROUTE_ACCURACY = "accuracy"
private const val ROUTE_PARLAY = "parlay"

private data class NavDestinationItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val TopDestinations = listOf(
    NavDestinationItem(
        route = ROUTE_MATCHES,
        label = "Partidos",
        selectedIcon = Icons.Filled.SportsSoccer,
        unselectedIcon = Icons.Outlined.SportsSoccer,
        testTag = "nav_matches"
    ),
    NavDestinationItem(
        route = ROUTE_FAVORITES_CALENDAR,
        label = "Favoritos",
        selectedIcon = Icons.Filled.Star,
        unselectedIcon = Icons.Outlined.StarOutline,
        testTag = "nav_favorites"
    ),
    NavDestinationItem(
        route = ROUTE_PREDICTOR,
        label = "Predictor",
        selectedIcon = Icons.Filled.AutoAwesome,
        unselectedIcon = Icons.Outlined.AutoAwesome,
        testTag = "nav_predictor"
    ),
    NavDestinationItem(
        route = ROUTE_STANDINGS,
        label = "Tablas",
        selectedIcon = Icons.Filled.Leaderboard,
        unselectedIcon = Icons.Outlined.Leaderboard,
        testTag = "nav_standings"
    )
)

data class PendingMatchDeepLink(
    val matchId: String,
    val leagueSlug: String,
    val sport: SportMode,
    val homeName: String,
    val awayName: String,
    val leagueName: String,
    val nonce: Long = System.nanoTime()
)

class MainActivity : ComponentActivity() {
    private val _pendingDeepLink = MutableStateFlow<PendingMatchDeepLink?>(null)
    private val pendingDeepLink: StateFlow<PendingMatchDeepLink?> = _pendingDeepLink.asStateFlow()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (FirebaseApp.getApps(this).isEmpty()) {
            FirebaseApp.initializeApp(this)
        }

        handleDeepLinkIntent(intent)
        enableEdgeToEdge()
        setContent {
            GolMetricsTheme {
                ProvideSharedLivePulse {
                    GolMetricsApp(
                        pendingDeepLinkFlow = pendingDeepLink,
                        onConsumeDeepLink = { _pendingDeepLink.value = null }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDeepLinkIntent(intent)
    }

    private fun handleDeepLinkIntent(intent: Intent?) {
        val matchId = intent?.getStringExtra(MatchDeepLink.EXTRA_OPEN_MATCH_ID).orEmpty()
        if (matchId.isBlank()) return
        val leagueSlug = intent?.getStringExtra(MatchDeepLink.EXTRA_OPEN_LEAGUE_SLUG).orEmpty()
        val sport = runCatching {
            SportMode.valueOf(intent?.getStringExtra(MatchDeepLink.EXTRA_OPEN_SPORT).orEmpty())
        }.getOrDefault(SportMode.SOCCER)
        val homeName = intent?.getStringExtra(MatchDeepLink.EXTRA_OPEN_HOME_NAME).orEmpty()
        val awayName = intent?.getStringExtra(MatchDeepLink.EXTRA_OPEN_AWAY_NAME).orEmpty()
        val leagueName = intent?.getStringExtra(MatchDeepLink.EXTRA_OPEN_LEAGUE_NAME).orEmpty()
        _pendingDeepLink.value = PendingMatchDeepLink(
            matchId = matchId,
            leagueSlug = leagueSlug,
            sport = sport,
            homeName = homeName,
            awayName = awayName,
            leagueName = leagueName
        )
    }
}

@Composable
fun GolMetricsApp(
    viewModel: FootballViewModel = viewModel(),
    pendingDeepLinkFlow: StateFlow<PendingMatchDeepLink?>? = null,
    onConsumeDeepLink: () -> Unit = {}
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_MATCHES
    val showTopLevelNav = currentRoute != ROUTE_MATCH_DETAIL &&
        currentRoute != ROUTE_FAVORITES_ALERTS &&
        currentRoute != ROUTE_ACCURACY &&
        currentRoute != ROUTE_PARLAY

    val alertPreferences by viewModel.alertPreferences.collectAsStateWithLifecycle()
    val parlayLegs by viewModel.parlayLegs.collectAsStateWithLifecycle()
    val appUpdateState by viewModel.appUpdateState.collectAsStateWithLifecycle()
    val pendingDeepLink by (pendingDeepLinkFlow ?: remember { MutableStateFlow(null) }).collectAsStateWithLifecycle()

    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            val resumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            viewModel.setForegroundResumed(resumed)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        viewModel.setForegroundResumed(
            lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        )
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    LaunchedEffect(currentRoute) {
        viewModel.onRouteChanged(currentRoute)
    }

    var showSplash by remember { mutableStateOf(pendingDeepLink == null) }
    LaunchedEffect(Unit) {
        if (showSplash) {
            delay(1050L)
            showSplash = false
        }
    }
    LaunchedEffect(pendingDeepLink?.nonce) {
        val req = pendingDeepLink ?: return@LaunchedEffect
        showSplash = false
        viewModel.openMatchDetailById(
            matchId = req.matchId,
            leagueSlug = req.leagueSlug,
            sport = req.sport,
            homeName = req.homeName,
            awayName = req.awayName,
            leagueName = req.leagueName
        )
        navController.navigate(ROUTE_MATCH_DETAIL) {
            launchSingleTop = true
        }
        onConsumeDeepLink()
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = PitchObsidian,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (showTopLevelNav && !useNavRail) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        CarbonSurface.copy(alpha = 0.88f),
                                        PitchObsidian.copy(alpha = 0.96f)
                                    )
                                )
                            )
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .align(Alignment.TopCenter)
                                .background(cyberPitchBorderBrush(0.68f))
                        )
                        NavigationBar(
                            containerColor = Color.Transparent,
                            tonalElevation = 0.dp
                        ) {
                        TopDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    navController.navigate(dest.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    val favCount = alertPreferences.favoriteTeamIds.size
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = if (selected) {
                                            Modifier.background(
                                                Brush.radialGradient(
                                                    colors = listOf(
                                                        TurfEmerald.copy(alpha = 0.42f),
                                                        TacticalCyan.copy(alpha = 0.14f),
                                                        Color.Transparent
                                                    )
                                                )
                                            )
                                        } else Modifier
                                    ) {
                                        if (dest.route == ROUTE_FAVORITES_CALENDAR && favCount > 0) {
                                            BadgedBox(
                                                badge = {
                                                    Badge(containerColor = AmberGold) {
                                                        Text("$favCount", color = PitchObsidian)
                                                    }
                                                }
                                            ) {
                                                Icon(
                                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                    contentDescription = dest.label
                                                )
                                            }
                                        } else {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = dest.label
                                            )
                                        }
                                    }
                                },
                                label = {
                                    Text(
                                        text = dest.label,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 11.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = TurfEmerald,
                                    selectedTextColor = TurfEmerald,
                                    indicatorColor = TurfEmeraldContainer.copy(alpha = 0.88f),
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showTopLevelNav && useNavRail) {
                    NavigationRail(containerColor = CarbonSurface.copy(alpha = 0.92f)) {
                        TopDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    navController.navigate(dest.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = TurfEmerald,
                                    selectedTextColor = TurfEmerald,
                                    indicatorColor = TurfEmeraldContainer
                                ),
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_MATCHES,
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 840.dp)
                    ) {
                        composable(ROUTE_MATCHES) {
                            val matchesState by viewModel.matchesState.collectAsStateWithLifecycle()
                            val matchesRenderState by viewModel.matchesRenderState.collectAsStateWithLifecycle()
                            MatchesScreen(
                                uiState = matchesState,
                                renderState = matchesRenderState,
                                onSelectSport = viewModel::selectSport,
                                onSelectLeagueCategory = viewModel::selectMatchesLeagueCategory,
                                onSelectLeague = viewModel::selectLeague,
                                onSelectDate = viewModel::selectDateOption,
                                onSelectStatusFilter = viewModel::selectStatusFilter,
                                onSearchChange = viewModel::updateSearchQuery,
                                onRefresh = viewModel::refreshMatches,
                                onMatchClick = { match ->
                                    viewModel.openMatchDetail(match)
                                    navController.navigate(ROUTE_MATCH_DETAIL)
                                },
                                onOpenFavoritesAlerts = {
                                    navController.navigate(ROUTE_FAVORITES_ALERTS)
                                },
                                onOpenAccuracyHistory = {
                                    navController.navigate(ROUTE_ACCURACY)
                                },
                                parlayCount = parlayLegs.size,
                                onOpenParlayBuilder = {
                                    navController.navigate(ROUTE_PARLAY)
                                },
                                onToggleMatchPreAlert = viewModel::toggleMatchPreAlert,
                                onToggleFavoriteTeam = viewModel::toggleFavoriteTeam,
                                onToggleFavoriteLeague = viewModel::toggleFavoriteLeague,
                                onOpenQuickPreview = viewModel::loadQuickPreviewForm,
                                onOpenSearchPlayer = viewModel::openSearchPlayerDetail,
                                onDismissSearchPlayer = viewModel::dismissSearchPlayerDetail,
                                onAnalyzeSearchPlayerWithAi = viewModel::analyzeSearchPlayerWithAi,
                                favoriteTeamsMeta = alertPreferences.favoriteTeamsMeta,
                                onFavoriteTeamCrestClick = { team ->
                                    viewModel.resolveFavoriteTeamQuickMatch(
                                        team = team,
                                        onMatchReady = { match ->
                                            viewModel.openMatchDetail(match)
                                            navController.navigate(ROUTE_MATCH_DETAIL)
                                        },
                                        onNoMatchFound = { msg ->
                                            android.widget.Toast.makeText(
                                                context,
                                                msg,
                                                android.widget.Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    )
                                }
                            )
                        }

                        composable(ROUTE_LIVE) {
                            val liveMatchesState by viewModel.liveMatchesState.collectAsStateWithLifecycle()
                            val isOnWifi by viewModel.isOnWifi.collectAsStateWithLifecycle()
                            val livePollIntervalMs = if (isOnWifi) 8_000L else 15_000L
                            LiveMatchesScreen(
                                uiState = liveMatchesState,
                                onRefresh = viewModel::refreshLiveMatches,
                                onMatchClick = { match ->
                                    viewModel.openMatchDetail(match)
                                    navController.navigate(ROUTE_MATCH_DETAIL)
                                },
                                favoriteTeamIds = alertPreferences.favoriteTeamIds,
                                onToggleFavoriteTeam = viewModel::toggleFavoriteTeam,
                                onRequestLiveTacticalReading = viewModel::requestLiveTacticalReadingForMatch,
                                onPollLiveListOnce = viewModel::pollLiveMatchesListOnce,
                                livePollIntervalMs = livePollIntervalMs,
                                isOnWifi = isOnWifi
                            )
                        }

                        composable(ROUTE_FAVORITES_CALENDAR) {
                            val favoritesCalendarState by viewModel.favoritesCalendarState.collectAsStateWithLifecycle()
                            FavoritosCalendarScreen(
                                uiState = favoritesCalendarState,
                                favoriteTeamIds = alertPreferences.favoriteTeamIds,
                                teamAlertFilters = alertPreferences.teamAlertFilters,
                                onSearchChange = viewModel::updateFavoritesClubSearch,
                                onToggleFavoriteTeam = viewModel::toggleFavoriteTeam,
                                onToggleTeamAlertGoals = viewModel::toggleTeamAlertGoals,
                                onToggleTeamAlertLineup = viewModel::toggleTeamAlertLineup,
                                onToggleTeamAlertStartEnd = viewModel::toggleTeamAlertStartEnd,
                                autoPinFavoriteLiveBar = alertPreferences.autoPinFavoriteLiveBar,
                                onSetAutoPinFavoriteLiveBar = viewModel::setAutoPinFavoriteLiveBar,
                                onRefreshAll = viewModel::refreshAllFavoriteCalendars,
                                onRefreshTeam = { team -> viewModel.loadFavoriteTeamCalendar(team, forceRefresh = true) },
                                onGenerateTeamAiSummary = viewModel::generateFavoriteTeamAiSummary,
                                onFixtureClick = { fixture ->
                                    viewModel.openMatchDetail(viewModel.buildMatchSeedFromFixture(fixture))
                                    navController.navigate(ROUTE_MATCH_DETAIL)
                                },
                                onOpenAlertSettings = {
                                    navController.navigate(ROUTE_FAVORITES_ALERTS)
                                }
                            )
                        }

                        composable(ROUTE_PREDICTOR) {
                            val predictorState by viewModel.predictorState.collectAsStateWithLifecycle()
                            PredictorLabScreen(
                                uiState = predictorState,
                                onSelectLeagueCategory = viewModel::selectPredictorLeagueCategory,
                                onSelectLeague = viewModel::loadPredictorLeague,
                                onSelectHomeTeam = viewModel::selectPredictorHomeTeam,
                                onSelectAwayTeam = viewModel::selectPredictorAwayTeam,
                                onSwapTeams = viewModel::swapPredictorTeams,
                                onAnalyzeWithAi = viewModel::analyzeSimulatedMatchWithAi,
                                onOpenAccuracyHistory = {
                                    navController.navigate(ROUTE_ACCURACY)
                                },
                                onMatchClick = { match ->
                                    viewModel.openMatchDetail(match)
                                    navController.navigate(ROUTE_MATCH_DETAIL)
                                },
                                onRefreshDailyRadar = {
                                    viewModel.refreshDailyRadar(forceRefresh = true)
                                }
                            )
                        }

                        composable(ROUTE_PLAYERS) {
                            val playersState by viewModel.playersState.collectAsStateWithLifecycle()
                            PlayersScreen(
                                uiState = playersState,
                                onSelectLeagueCategory = viewModel::selectPlayersLeagueCategory,
                                onSelectLeague = viewModel::loadPlayersLeague,
                                onSelectTeam = viewModel::selectPlayersTeam,
                                onSelectPositionFilter = viewModel::selectPlayerPositionFilter,
                                onSearchChange = viewModel::updatePlayerSearchQuery,
                                onRefresh = viewModel::refreshPlayers,
                                onAnalyzePlayerWithAi = viewModel::analyzeStandalonePlayerWithAi
                            )
                        }

                        composable(ROUTE_STANDINGS) {
                            val standingsState by viewModel.standingsState.collectAsStateWithLifecycle()
                            StandingsScreen(
                                uiState = standingsState,
                                onSelectLeagueCategory = viewModel::selectStandingsLeagueCategory,
                                onSelectLeague = { slug -> viewModel.loadStandings(slug) },
                                onRefresh = { viewModel.loadStandings(standingsState.selectedLeagueSlug, forceRefresh = true) },
                                favoriteTeamIds = alertPreferences.favoriteTeamIds,
                                onToggleFavoriteTeam = viewModel::toggleFavoriteTeam
                            )
                        }

                        composable(ROUTE_MATCH_DETAIL) {
                            val detailState by viewModel.detailState.collectAsStateWithLifecycle()
                            val liveMatchesState by viewModel.liveMatchesState.collectAsStateWithLifecycle()
                            val matchesState by viewModel.matchesState.collectAsStateWithLifecycle()
                            val isOnWifi by viewModel.isOnWifi.collectAsStateWithLifecycle()
                            val pinnedDynamicBarMatchId by viewModel.pinnedDynamicBarMatchId.collectAsStateWithLifecycle()
                            val livePollIntervalMs = if (isOnWifi) 8_000L else 15_000L
                            DisposableEffect(Unit) {
                                onDispose {
                                    viewModel.stopMatchDetailPolling()
                                }
                            }
                            val currentMatchId = detailState.match?.id
                            val otherLiveMatches = remember(
                                currentMatchId,
                                liveMatchesState.matches,
                                matchesState.matches,
                                matchesState.matchesByDate
                            ) {
                                (liveMatchesState.matches +
                                    matchesState.matches +
                                    matchesState.matchesByDate.values.flatten())
                                    .asSequence()
                                    .filter { it.status == MatchStatus.LIVE && it.id != currentMatchId }
                                    .distinctBy { it.id }
                                    .toList()
                            }
                            MatchDetailScreen(
                                uiState = detailState,
                                onBack = {
                                    viewModel.stopMatchDetailPolling()
                                    navController.popBackStack()
                                },
                                onRefreshNow = viewModel::refreshMatchDetailNow,
                                onAnalyzeWithAi = { viewModel.analyzeCurrentMatchWithAi(forceRefresh = false) },
                                onForceReanalyzeWithAi = { viewModel.analyzeCurrentMatchWithAi(forceRefresh = true) },
                                onAnalyzePlayerWithAi = viewModel::analyzePlayerWithAi,
                                onAnalyzeTop3WithAi = viewModel::analyzeTop3PlayersWithAi,
                                onSendChatQuestion = viewModel::sendMatchChatQuestion,
                                onClearChat = viewModel::clearMatchChat,
                                onRunWhatIfSimulation = viewModel::runWhatIfSimulation,
                                onClearWhatIfSimulation = viewModel::clearWhatIfSimulation,
                                favoriteTeamIds = alertPreferences.favoriteTeamIds,
                                onToggleFavoriteTeam = viewModel::toggleFavoriteTeam,
                                scheduledAlertMatchIds = alertPreferences.scheduledAlertMatchIds,
                                onToggleMatchPreAlert = viewModel::toggleMatchPreAlert,
                                onSavePoissonPrediction = viewModel::saveCurrentPoissonPrediction,
                                onOpenAccuracyHistory = {
                                    navController.navigate(ROUTE_ACCURACY)
                                },
                                onAddToParlay = viewModel::addParlayLeg,
                                onRequestLiveTacticalReading = viewModel::requestLiveTacticalReadingForDetail,
                                onGeneratePreMatchScenarios = viewModel::generatePreMatchMarketScenarios,
                                onPollLiveDetailOnce = viewModel::pollLiveMatchDetailOnce,
                                livePollIntervalMs = livePollIntervalMs,
                                isOnWifi = isOnWifi,
                                pinnedDynamicBarMatchId = pinnedDynamicBarMatchId,
                                onTogglePinDynamicBar = viewModel::togglePinMatchInDynamicBar,
                                otherLiveMatches = otherLiveMatches,
                                onSelectLiveMatch = { nextMatch ->
                                    viewModel.openMatchDetail(nextMatch)
                                }
                            )
                        }

                        composable(ROUTE_FAVORITES_ALERTS) {
                            FavoritesAlertsScreen(
                                prefs = alertPreferences,
                                onBack = { navController.popBackStack() },
                                onToggleTeam = viewModel::toggleFavoriteTeam,
                                onToggleLeague = viewModel::toggleFavoriteLeague,
                                onSetNotificationsEnabled = viewModel::setNotificationsEnabled,
                                onSetNotifyKickoff = viewModel::setNotifyKickoff,
                                onSetNotifyGoals = viewModel::setNotifyGoals,
                                onSetNotifyRedCards = viewModel::setNotifyRedCards,
                                onSetNotifyLivePressure = viewModel::setNotifyLivePressure,
                                onSetPressureScopeAllLive = viewModel::setPressureScopeAllLive,
                                onSetBackgroundInstantAlerts = viewModel::setBackgroundInstantAlerts,
                                onSetAutoPinFavoriteLiveBar = viewModel::setAutoPinFavoriteLiveBar,
                                onNotificationPermissionGranted = { viewModel.syncBackgroundAlertService() },
                                onSendTestAlert = viewModel::sendTestNotification,
                                appUpdateState = appUpdateState,
                                onSaveGithubRepoAndCheck = viewModel::saveGithubRepoAndCheckUpdate,
                                onCheckUpdateNow = { viewModel.checkForAppUpdate(silent = false) }
                            )
                        }

                        composable(ROUTE_ACCURACY) {
                            val accuracyState by viewModel.accuracyState.collectAsStateWithLifecycle()
                            AccuracyHistoryScreen(
                                uiState = accuracyState,
                                onBack = { navController.popBackStack() },
                                onVerifyNow = viewModel::verifyPendingPredictionsNow,
                                onDeleteRecord = viewModel::deletePredictionRecord,
                                onClearAll = viewModel::clearPredictionHistory
                            )
                        }

                        composable(ROUTE_PARLAY) {
                            val liveMatchesState by viewModel.liveMatchesState.collectAsStateWithLifecycle()
                            val matchesState by viewModel.matchesState.collectAsStateWithLifecycle()
                            val parlayCandidatePool by viewModel.parlayCandidatePool.collectAsStateWithLifecycle()
                            val isLoadingParlayCandidates by viewModel.isLoadingParlayCandidates.collectAsStateWithLifecycle()
                            val availableMatches = remember(liveMatchesState.matches, matchesState.matches, parlayCandidatePool) {
                                (liveMatchesState.matches + matchesState.matches + parlayCandidatePool).distinctBy { it.id }
                            }
                            ParlayBuilderScreen(
                                legs = parlayLegs,
                                availableMatches = availableMatches,
                                isLoadingCandidates = isLoadingParlayCandidates,
                                onEnsureCandidates = viewModel::ensureParlayCandidatesLoaded,
                                onBack = { navController.popBackStack() },
                                onAddLeg = viewModel::addParlayLeg,
                                onReplaceLegs = viewModel::replaceParlayLegs,
                                onAppendLegs = viewModel::appendParlayLegs,
                                onUpdateLegOdd = viewModel::updateParlayLegOdd,
                                onRemoveLeg = viewModel::removeParlayLeg,
                                onClearAll = viewModel::clearParlayLegs
                            )
                        }
                    }
                }
            }
        }

        val pendingUpdate = appUpdateState.availableUpdate
        if (!showSplash && appUpdateState.isDialogVisible && pendingUpdate != null) {
            AppUpdateDialog(
                updateInfo = pendingUpdate,
                installedVersion = appUpdateState.installedVersion,
                downloadProgress = appUpdateState.downloadProgress,
                isDownloading = appUpdateState.isDownloading,
                onUpdateNowClick = viewModel::startInAppUpdateDownload,
                onInstallDownloadedClick = viewModel::retryInstallDownloadedApk,
                onOpenInBrowserClick = {
                    val targetUrl = pendingUpdate.apkDownloadUrl.ifBlank { pendingUpdate.htmlUrl }
                    val launched = runCatching {
                        val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(viewIntent)
                    }.isSuccess
                    if (!launched) {
                        Toast.makeText(
                            context,
                            "No se pudo abrir el navegador para descargar el APK.",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                },
                onDismissClick = viewModel::dismissAppUpdateDialog
            )
        }

        TactiQSplashOverlay(visible = showSplash)
    }
}

@Composable
private fun TactiQSplashOverlay(visible: Boolean) {
    val logoScale = remember { Animatable(0.84f) }
    LaunchedEffect(Unit) {
        logoScale.animateTo(
            targetValue = 1.0f,
            animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing)
        )
    }
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(150)),
        exit = fadeOut(tween(420))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(PitchObsidian)
                .testTag("tactiq_splash_screen"),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(300.dp)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                TurfEmerald.copy(alpha = 0.22f),
                                TacticalCyan.copy(alpha = 0.12f),
                                Color.Transparent
                            )
                        )
                    )
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 32.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_tactiq_logo),
                    contentDescription = "Logo oficial TactiQ AI",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(168.dp)
                        .scale(logoScale.value)
                        .clip(RoundedCornerShape(32.dp))
                )
                Spacer(Modifier.height(18.dp))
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
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.sp
                    ),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "ANALÍTICA TÁCTICA & PREDICCIONES",
                    style = MaterialTheme.typography.labelMedium.copy(
                        letterSpacing = 1.6.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = TacticalCyan
                )
                Spacer(Modifier.height(22.dp))
                ShimmerBlock(
                    modifier = Modifier
                        .width(136.dp)
                        .height(4.dp),
                    shape = RoundedCornerShape(999.dp),
                    accentColor = TurfEmerald
                )
            }
        }
    }
}
