package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Leaderboard
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.SportsSoccer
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ai.configureAppCheck
import com.example.ui.screens.AccuracyHistoryScreen
import com.example.ui.screens.FavoritesAlertsScreen
import com.example.ui.screens.LiveMatchesScreen
import com.example.ui.screens.MatchDetailScreen
import com.example.ui.screens.MatchesScreen
import com.example.ui.screens.ParlayBuilderScreen
import com.example.ui.screens.PlayersScreen
import com.example.ui.screens.PredictorLabScreen
import com.example.ui.screens.StandingsScreen
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.GolMetricsTheme
import com.example.ui.theme.LiveCrimson
import com.example.ui.theme.PitchObsidian
import com.example.ui.theme.TurfEmerald
import com.example.ui.theme.TurfEmeraldContainer
import com.example.viewmodel.FootballViewModel
import com.google.firebase.FirebaseApp

private const val ROUTE_MATCHES = "matches"
private const val ROUTE_LIVE = "live"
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
        route = ROUTE_LIVE,
        label = "En Vivo",
        selectedIcon = Icons.Filled.LiveTv,
        unselectedIcon = Icons.Outlined.LiveTv,
        testTag = "nav_live"
    ),
    NavDestinationItem(
        route = ROUTE_PREDICTOR,
        label = "Predictor",
        selectedIcon = Icons.Filled.AutoAwesome,
        unselectedIcon = Icons.Outlined.AutoAwesome,
        testTag = "nav_predictor"
    ),
    NavDestinationItem(
        route = ROUTE_PLAYERS,
        label = "Jugadores",
        selectedIcon = Icons.Filled.Group,
        unselectedIcon = Icons.Outlined.Group,
        testTag = "nav_players"
    ),
    NavDestinationItem(
        route = ROUTE_STANDINGS,
        label = "Tablas",
        selectedIcon = Icons.Filled.Leaderboard,
        unselectedIcon = Icons.Outlined.Leaderboard,
        testTag = "nav_standings"
    )
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Ensure FirebaseApp is initialized before App Check, Compose UI, or ViewModels
        if (FirebaseApp.getApps(this).isEmpty()) {
            FirebaseApp.initializeApp(this)
        }
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            GolMetricsTheme {
                GolMetricsApp()
            }
        }
    }
}

@Composable
fun GolMetricsApp(
    viewModel: FootballViewModel = viewModel()
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_MATCHES
    val showTopLevelNav = currentRoute != ROUTE_MATCH_DETAIL &&
        currentRoute != ROUTE_FAVORITES_ALERTS &&
        currentRoute != ROUTE_ACCURACY &&
        currentRoute != ROUTE_PARLAY

    val matchesState by viewModel.matchesState.collectAsStateWithLifecycle()
    val liveMatchesState by viewModel.liveMatchesState.collectAsStateWithLifecycle()
    val detailState by viewModel.detailState.collectAsStateWithLifecycle()
    val standingsState by viewModel.standingsState.collectAsStateWithLifecycle()
    val predictorState by viewModel.predictorState.collectAsStateWithLifecycle()
    val playersState by viewModel.playersState.collectAsStateWithLifecycle()
    val alertPreferences by viewModel.alertPreferences.collectAsStateWithLifecycle()
    val accuracyState by viewModel.accuracyState.collectAsStateWithLifecycle()
    val parlayLegs by viewModel.parlayLegs.collectAsStateWithLifecycle()
    val parlayCandidatePool by viewModel.parlayCandidatePool.collectAsStateWithLifecycle()
    val isLoadingParlayCandidates by viewModel.isLoadingParlayCandidates.collectAsStateWithLifecycle()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = PitchObsidian,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (showTopLevelNav && !useNavRail) {
                    NavigationBar(
                        containerColor = CarbonSurface,
                        tonalElevation = 4.dp
                    ) {
                        TopDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(dest.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    val liveCount = liveMatchesState.matches.size
                                    if (dest.route == ROUTE_LIVE && liveCount > 0) {
                                        BadgedBox(
                                            badge = {
                                                Badge(containerColor = LiveCrimson) {
                                                    Text("$liveCount")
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
                                },
                                label = {
                                    Text(
                                        text = dest.label,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = TurfEmerald,
                                    selectedTextColor = TurfEmerald,
                                    indicatorColor = TurfEmeraldContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag(dest.testTag)
                            )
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
                    NavigationRail(containerColor = CarbonSurface) {
                        TopDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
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
                            MatchesScreen(
                                uiState = matchesState,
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
                                }
                            )
                        }

                        composable(ROUTE_LIVE) {
                            LiveMatchesScreen(
                                uiState = liveMatchesState,
                                onRefresh = viewModel::refreshLiveMatches,
                                onMatchClick = { match ->
                                    viewModel.openMatchDetail(match)
                                    navController.navigate(ROUTE_MATCH_DETAIL)
                                }
                            )
                        }

                        composable(ROUTE_PREDICTOR) {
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
                                }
                            )
                        }

                        composable(ROUTE_PLAYERS) {
                            PlayersScreen(
                                uiState = playersState,
                                onSelectLeagueCategory = viewModel::selectPlayersLeagueCategory,
                                onSelectLeague = viewModel::loadPlayersLeague,
                                onSelectTeam = viewModel::selectPlayersTeam,
                                onSelectPositionFilter = viewModel::selectPlayerPositionFilter,
                                onSearchChange = viewModel::updatePlayerSearchQuery,
                                onRefresh = viewModel::refreshPlayers
                            )
                        }

                        composable(ROUTE_STANDINGS) {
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
                            DisposableEffect(Unit) {
                                onDispose {
                                    viewModel.stopMatchDetailPolling()
                                }
                            }
                            MatchDetailScreen(
                                uiState = detailState,
                                onBack = {
                                    viewModel.stopMatchDetailPolling()
                                    navController.popBackStack()
                                },
                                onRefreshNow = viewModel::refreshMatchDetailNow,
                                onAnalyzeWithAi = viewModel::analyzeCurrentMatchWithAi,
                                favoriteTeamIds = alertPreferences.favoriteTeamIds,
                                onToggleFavoriteTeam = viewModel::toggleFavoriteTeam,
                                onSavePoissonPrediction = viewModel::saveCurrentPoissonPrediction,
                                onOpenAccuracyHistory = {
                                    navController.navigate(ROUTE_ACCURACY)
                                },
                                onAddToParlay = viewModel::addParlayLeg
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
                                onNotificationPermissionGranted = { viewModel.syncBackgroundAlertService() },
                                onSendTestAlert = viewModel::sendTestNotification
                            )
                        }

                        composable(ROUTE_ACCURACY) {
                            AccuracyHistoryScreen(
                                uiState = accuracyState,
                                onBack = { navController.popBackStack() },
                                onVerifyNow = viewModel::verifyPendingPredictionsNow,
                                onDeleteRecord = viewModel::deletePredictionRecord,
                                onClearAll = viewModel::clearPredictionHistory
                            )
                        }

                        composable(ROUTE_PARLAY) {
                            ParlayBuilderScreen(
                                legs = parlayLegs,
                                availableMatches = (liveMatchesState.matches + matchesState.matches + parlayCandidatePool).distinctBy { it.id },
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
    }
}
