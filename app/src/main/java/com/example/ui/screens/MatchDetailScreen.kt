package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sports
import androidx.compose.material.icons.filled.SportsFootball
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import com.example.data.BettingMarketOption
import com.example.data.ConfirmedKeyStarter
import com.example.data.EventKind
import com.example.data.FeaturedPlayerSummary
import com.example.data.FootballMatch
import com.example.data.TeamRestInfo
import com.example.data.computeRestInfo
import com.example.data.confirmedKeyStartersToWatch
import com.example.data.formatBroadcastLabel
import com.example.data.formatVenueWithOwnership
import com.example.data.hasConfirmedLineups
import com.example.data.hasConfirmedStarters
import com.example.data.hasOfficialEspnXg
import com.example.data.isInPreMatchLineupWindow
import com.example.data.LeagueTeamOption
import com.example.data.LineupPlayer
import com.example.data.MatchEvent
import com.example.data.MatchStatus
import com.example.data.SportMode
import com.example.data.TeamLineup
import com.example.data.TeamSummary
import com.example.data.resolveMarketContext
import com.example.notifications.ReminderActionResult
import com.example.ui.components.AiPredictionSection
import com.example.ui.components.AmericanFootballLinesRow
import com.example.ui.components.AmericanFootballQuarterTable
import com.example.ui.components.ExpandedMarketsCard
import com.example.ui.components.FeaturedPlayersCarousel
import com.example.ui.components.FormBadgesRow
import com.example.ui.components.HeadToHeadSection
import com.example.ui.components.HomeAwayMarketTrendsSection
import java.util.Locale
import com.example.ui.components.InjuriesAndSuspensionsSection
import com.example.ui.components.PostMatchTrendVerificationBadge
import com.example.ui.components.TopStatisticalTrendsCard
import com.example.ui.components.evaluateSavedPreMatchTrend
import com.example.ui.components.KnockoutStageBadge
import com.example.ui.components.AnimatedLiveClockBadge
import com.example.ui.components.AnimatedLiveScoreDisplay
import com.example.ui.components.LiveGraphicalGridironScreen
import com.example.ui.components.LiveGraphicalPitchScreen
import com.example.ui.components.LiveMultiviewCarouselBar
import com.example.ui.components.PenaltyShootoutScoreboardCard
import com.example.ui.components.LivePulseBadge
import com.example.ui.components.MatchAiQuickAssistantCard
import com.example.ui.components.MatchDetailShimmerSkeleton
import com.example.ui.components.MetricPill
import com.example.ui.components.SeasonAttackDefenseComparatorCard
import com.example.ui.components.SpanishLiveCommentaryCard
import com.example.ui.components.PlayerAvatar
import com.example.ui.components.PlayerComparisonModalSheet
import com.example.ui.components.PlayerDetailStatCard
import com.example.ui.components.ProbabilityTriBar
import com.example.ui.components.ShimmerBlock
import com.example.ui.components.StatComparisonRow
import com.example.ui.components.TacticalLineupPitchSection
import com.example.ui.components.TeamCrest
import com.example.ui.components.Top3KeyPlayersComparisonSection
import com.example.ui.components.VedBadgesRow
import com.example.ui.components.WhatIfSimulatorModalSheet
import com.example.ui.components.resolveAmericanRecordText
import com.example.ui.components.PreMatchStatisticalCenterCard
import com.example.ui.share.ForecastShareCardRenderer
import com.example.ui.theme.AmberGold
import com.example.ui.theme.AmberGoldContainer
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.LiveCrimson
import com.example.ui.theme.PitchObsidian
import com.example.ui.theme.TabularNumFeature
import com.example.ui.theme.TacticalCyan
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TurfEmerald
import com.example.ui.theme.TurfEmeraldContainer
import com.example.ui.theme.cyberPitchBorderBrush
import com.example.viewmodel.AiAnalysisUiState
import com.example.viewmodel.MatchDetailUiState
import com.example.viewmodel.PlayerAiUiState
import com.example.viewmodel.Top3AiUiState
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MatchDetailScreen(
    uiState: MatchDetailUiState,
    onBack: () -> Unit,
    onRefreshNow: () -> Unit,
    onAnalyzeWithAi: () -> Unit,
    onForceReanalyzeWithAi: () -> Unit = onAnalyzeWithAi,
    onAnalyzePlayerWithAi: (FeaturedPlayerSummary) -> Unit = {},
    onAnalyzeTop3WithAi: () -> Unit = {},
    onSendChatQuestion: (String) -> Unit = {},
    onClearChat: () -> Unit = {},
    onRunWhatIfSimulation: (String) -> Unit = {},
    onClearWhatIfSimulation: () -> Unit = {},
    favoriteTeamIds: Set<String> = emptySet(),
    onToggleFavoriteTeam: (LeagueTeamOption) -> Unit = {},
    scheduledAlertMatchIds: Set<String> = emptySet(),
    onToggleMatchPreAlert: (FootballMatch) -> ReminderActionResult = { ReminderActionResult(false, "") },
    onSavePoissonPrediction: () -> Unit = {},
    onOpenAccuracyHistory: () -> Unit = {},
    onAddToParlay: (FootballMatch, BettingMarketOption, Double) -> Unit = { _, _, _ -> },
    onRequestLiveTacticalReading: () -> Unit = {},
    onGeneratePreMatchScenarios: () -> Unit = {},
    onPollLiveDetailOnce: suspend (String, String) -> Unit = { _, _ -> },
    livePollIntervalMs: Long = 8_000L,
    isOnWifi: Boolean = true,
    pinnedDynamicBarMatchId: String? = null,
    onTogglePinDynamicBar: (FootballMatch) -> String = { "" },
    otherLiveMatches: List<FootballMatch> = emptyList(),
    onSelectLiveMatch: (FootballMatch) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val match = uiState.match
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var selectedPitchEventIdx by remember(match?.id, match?.events?.firstOrNull()?.id, match?.events?.size) { mutableIntStateOf(0) }
    var playerTeamFilter by rememberSaveable(match?.id) { mutableIntStateOf(0) }
    var expandedPlayerId by remember(match?.id) { mutableStateOf<String?>(null) }
    var savedPoisson by remember(match?.id) { mutableStateOf(false) }
    var showWhatIfSheet by remember(match?.id) { mutableStateOf(false) }
    var showComparePlayersSheet by remember(match?.id) { mutableStateOf(false) }
    var isSharingCard by remember { mutableStateOf(false) }
    var pendingBellMatch by remember { mutableStateOf<FootballMatch?>(null) }
    var pendingPinBarMatch by remember { mutableStateOf<FootballMatch?>(null) }

    LaunchedEffect(match?.id, match?.leagueSlug, match?.status, livePollIntervalMs, lifecycleOwner) {
        val currentMatch = match ?: return@LaunchedEffect
        if (currentMatch.status != MatchStatus.LIVE) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (isActive) {
                delay(livePollIntervalMs.coerceIn(8_000L, 15_000L))
                onPollLiveDetailOnce(currentMatch.leagueSlug, currentMatch.id)
            }
        }
    }

    LaunchedEffect(
        selectedTab,
        match?.id,
        match?.homePlayers?.size,
        match?.awayPlayers?.size,
        uiState.isLoading
    ) {
        if (
            selectedTab == 2 &&
            match != null &&
            !uiState.isLoading &&
            uiState.top3AiState is Top3AiUiState.Idle &&
            (match.homePlayers.isNotEmpty() || match.featuredPlayers.any { it.isHome }) &&
            (match.awayPlayers.isNotEmpty() || match.featuredPlayers.any { !it.isHome })
        ) {
            onAnalyzeTop3WithAi()
        }
    }

    fun executeBellToggle(target: FootballMatch) {
        val result = onToggleMatchPreAlert(target)
        if (result.message.isNotBlank()) {
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(result.message)
            }
        }
    }

    fun executePinBarToggle(target: FootballMatch) {
        val message = onTogglePinDynamicBar(target)
        if (message.isNotBlank()) {
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(message)
            }
        }
    }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val bellTarget = pendingBellMatch
        pendingBellMatch = null
        val pinTarget = pendingPinBarMatch
        pendingPinBarMatch = null
        if (granted) {
            if (bellTarget != null) executeBellToggle(bellTarget)
            if (pinTarget != null) executePinBarToggle(pinTarget)
        } else {
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar("Activa el permiso de notificaciones para alertas y marcador fijo en barra.")
            }
        }
    }

    fun handleBellClick(target: FootballMatch) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (target.status != MatchStatus.PRE) {
            executeBellToggle(target)
            return
        }
        val hasPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else true

        if (hasPerm) {
            executeBellToggle(target)
        } else {
            pendingBellMatch = target
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    fun handlePinDynamicBarClick(target: FootballMatch) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (pinnedDynamicBarMatchId == target.id) {
            executePinBarToggle(target)
            return
        }
        val hasPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else true

        if (hasPerm) {
            executePinBarToggle(target)
        } else {
            pendingPinBarMatch = target
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    fun triggerShareForecast(target: FootballMatch) {
        if (isSharingCard) return
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        scope.launch {
            isSharingCard = true
            val aiData = (uiState.aiState as? AiAnalysisUiState.Success)?.analysis
            val ok = ForecastShareCardRenderer.shareForecastCard(context, target, aiData)
            isSharingCard = false
            if (!ok) {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar("No se encontró una app compatible para compartir la imagen.")
            }
        }
    }

    val tabs = listOf("En Vivo", "Estadísticas", "Jugadores", "Predicción y +EV", "Alineaciones")

    Box(
        modifier = modifier
            .fillMaxSize()
            .navigationBarsPadding()
    ) {
    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        TopAppBar(
            title = {
                Column {
                    Text(
                        text = match?.leagueName ?: "Detalle del Partido",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (uiState.isRetryingNetwork) {
                        val retryLabel = if (uiState.networkErrorReason.isNotBlank()) {
                            "Reintentando red (${uiState.networkErrorReason})..."
                        } else {
                            "Reintentando red..."
                        }
                        Text(
                            text = if (uiState.lastUpdatedText.isNotBlank()) {
                                "$retryLabel • Últ. ${uiState.lastUpdatedText}"
                            } else {
                                retryLabel
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberGold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else if (match?.status == MatchStatus.LIVE) {
                        val pollSec = (livePollIntervalMs / 1_000L).coerceIn(8L, 15L)
                        val netTag = if (isOnWifi) "Wi-Fi" else "Datos"
                        val timeSuffix = uiState.lastUpdatedText.takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
                        Text(
                            text = "En vivo cada ${pollSec}s ($netTag)$timeSuffix",
                            style = MaterialTheme.typography.labelSmall,
                            color = TurfEmerald,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else if (match?.isInPreMatchLineupWindow() == true) {
                        val timeSuffix = uiState.lastUpdatedText.takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
                        Text(
                            text = "Alineaciones cada 60s$timeSuffix",
                            style = MaterialTheme.typography.labelSmall,
                            color = TacticalCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else if (uiState.lastUpdatedText.isNotBlank()) {
                        Text(
                            text = "Actualizado ${uiState.lastUpdatedText}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            },
            navigationIcon = {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("detail_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Volver"
                    )
                }
            },
            actions = {
                if (match != null) {
                    val isScheduled = match.id in scheduledAlertMatchIds
                    IconButton(
                        onClick = { handleBellClick(match) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("detail_bell_button")
                    ) {
                        Icon(
                            imageVector = if (isScheduled) Icons.Filled.NotificationsActive else Icons.Outlined.NotificationsNone,
                            contentDescription = if (isScheduled) "Cancelar seguimiento del partido" else "Activar seguimiento y alerta en vivo",
                            tint = if (isScheduled) AmberGold else TacticalCyan
                        )
                    }
                }
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onRefreshNow()
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("detail_refresh_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Actualizar ahora",
                        tint = TurfEmerald
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = PitchObsidian,
                titleContentColor = MaterialTheme.colorScheme.onBackground
            )
        )

        if (uiState.isLiveRefreshing || uiState.isLoading) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = TurfEmerald,
                trackColor = CarbonElevated
            )
        }

        if (otherLiveMatches.isNotEmpty()) {
            LiveMultiviewCarouselBar(
                otherLiveMatches = otherLiveMatches,
                onSelectLiveMatch = onSelectLiveMatch
            )
        }

        if (match == null) {
            MatchDetailShimmerSkeleton()
            return@Column
        }

        val confirmedKeyStarters = remember(
            match.id,
            match.homeLineup,
            match.awayLineup,
            match.homePlayers,
            match.awayPlayers,
            match.featuredPlayers
        ) {
            match.confirmedKeyStartersToWatch(maxPerTeam = 3)
        }

        // Scrollable detail body
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Scoreboard Card
            item(key = "detail_scoreboard_header", contentType = "detail_scoreboard_header") {
                MatchScoreboardHeader(
                    match = match,
                    favoriteTeamIds = favoriteTeamIds,
                    onToggleFavoriteTeam = onToggleFavoriteTeam,
                    isReminderScheduled = match.id in scheduledAlertMatchIds,
                    isPinnedInBar = pinnedDynamicBarMatchId == match.id,
                    isSharingCard = isSharingCard,
                    onBellClick = { handleBellClick(match) },
                    onPinBarClick = { handlePinDynamicBarClick(match) },
                    onShareClick = { triggerShareForecast(match) }
                )
            }

            // 1a. Visual Penalty Shootout Scoreboard (✅ / ❌ per kick)
            if (match.penaltyShootout != null) {
                item(key = "detail_penalty_shootout", contentType = "detail_penalty_shootout") {
                    PenaltyShootoutScoreboardCard(match = match)
                }
            }

            // 1b. Automatic Post-Match Verification Badge (when match is Final & #1 pre-match trend was saved)
            if (match.status == MatchStatus.POST && uiState.savedPreMatchTrend != null) {
                val postVerification = evaluateSavedPreMatchTrend(match, uiState.savedPreMatchTrend)
                if (postVerification != null) {
                    item(key = "detail_post_match_verification", contentType = "post_match_verification") {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = CarbonSurface,
                            border = BorderStroke(
                                1.dp,
                                when (postVerification.outcome) {
                                    com.example.ui.components.TrendVerificationOutcome.FULFILLED -> TurfEmerald.copy(alpha = 0.65f)
                                    com.example.ui.components.TrendVerificationOutcome.NOT_FULFILLED -> LiveCrimson.copy(alpha = 0.65f)
                                    else -> AmberGold.copy(alpha = 0.55f)
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("detail_post_match_verification_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Verificación Tendencia #1 Pre-Partido",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    PostMatchTrendVerificationBadge(
                                        result = postVerification,
                                        compact = false
                                    )
                                }
                                Text(
                                    text = postVerification.detailText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // 2. Always accessible Live Graphical Screen at top of En Vivo tab (Pitch for Soccer, 100-Yd Gridiron for NFL/NCAAF)
            if (selectedTab == 0) {
                item(key = "detail_live_radar", contentType = "detail_live_radar") {
                    val safeIdx = selectedPitchEventIdx.coerceIn(0, (match.events.size - 1).coerceAtLeast(0))
                    if (match.sport == SportMode.AMERICAN_FOOTBALL) {
                        LiveGraphicalGridironScreen(
                            match = match,
                            selectedEventIndex = safeIdx,
                            onSelectEventIndex = { selectedPitchEventIdx = it },
                            isLiveRefreshing = uiState.isLiveRefreshing,
                            lastUpdatedText = uiState.lastUpdatedText,
                            tacticalState = uiState.liveTacticalState,
                            onRequestLiveTacticalReading = onRequestLiveTacticalReading
                        )
                    } else {
                        LiveGraphicalPitchScreen(
                            match = match,
                            selectedEventIndex = safeIdx,
                            onSelectEventIndex = { selectedPitchEventIdx = it },
                            isLiveRefreshing = uiState.isLiveRefreshing,
                            lastUpdatedText = uiState.lastUpdatedText,
                            tacticalState = uiState.liveTacticalState,
                            onRequestLiveTacticalReading = onRequestLiveTacticalReading
                        )
                    }
                }
            }

            // 3. Sub-navigation Tabs
            item(key = "detail_sub_tabs", contentType = "detail_sub_tabs") {
                PrimaryScrollableTabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = CarbonSurface,
                    contentColor = TurfEmerald,
                    edgePadding = 4.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                ) {
                    tabs.forEachIndexed { index, title ->
                        Tab(
                            selected = selectedTab == index,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedTab = index
                            },
                            text = {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            },
                            modifier = Modifier.testTag("detail_tab_$index")
                        )
                    }
                }
            }

            // 3b. Quick Match AI Chat & "¿Qué pasaría si...?" Scenario Simulator
            item(key = "detail_ai_assistant", contentType = "detail_ai_assistant") {
                MatchAiQuickAssistantCard(
                    match = match,
                    chatMessages = uiState.chatMessages,
                    isChatLoading = uiState.isChatLoading,
                    chatError = uiState.chatError,
                    whatIfState = uiState.whatIfState,
                    onSendQuestion = onSendChatQuestion,
                    onClearChat = onClearChat,
                    onOpenWhatIfSimulator = { showWhatIfSheet = true },
                    onClearWhatIf = onClearWhatIfSimulation
                )
            }

            // 4. Tab Content
            when (selectedTab) {
                0 -> {
                    // En Vivo: Clean Vertical Timeline (Goals, Cards, Substitutions + Live Radar Link)
                    if (match.events.isEmpty()) {
                        item(key = "detail_empty_timeline", contentType = "empty_section") {
                            EmptySectionCard(
                                title = if (match.status == MatchStatus.PRE) {
                                    "El partido aún no comienza"
                                } else {
                                    "Sin eventos registrados todavía"
                                },
                                subtitle = if (match.status == MatchStatus.PRE) {
                                    if (match.sport == SportMode.AMERICAN_FOOTBALL) {
                                        "Cuando inicie a las ${match.localTimeDisplay}, verás los touchdowns, goles de campo, castigos y yardas en vivo sobre el emparrillado."
                                    } else {
                                        "Cuando inicie a las ${match.localTimeDisplay}, verás los goles, tarjetas y cambios en vivo en la línea de tiempo."
                                    }
                                } else {
                                    "El visor en vivo se actualiza automáticamente cada 20 segundos."
                                },
                                isAmericanFootball = match.sport == SportMode.AMERICAN_FOOTBALL
                            )
                        }
                    } else {
                        item(key = "detail_vertical_timeline", contentType = "vertical_timeline_card") {
                            VerticalMatchTimelineCard(
                                match = match,
                                selectedEventIndex = selectedPitchEventIdx,
                                onSelectEventIndex = { selectedPitchEventIdx = it }
                            )
                        }
                        item(key = "detail_spanish_commentary", contentType = "spanish_commentary_card") {
                            SpanishLiveCommentaryCard(match = match)
                        }
                    }
                    if (match.hasConfirmedLineups()) {
                        item(key = "detail_tab0_confirmed_lineups", contentType = "confirmed_lineups_card") {
                            ConfirmedStartingLineupsBannerCard(
                                match = match,
                                onOpenFullLineups = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedTab = 4
                                }
                            )
                        }
                    } else if (match.isInPreMatchLineupWindow()) {
                        item(key = "detail_tab0_prematch_lineup_watch", contentType = "prematch_lineup_watch") {
                            PreMatchLineupsWatchCard(
                                isRefreshing = uiState.isLiveRefreshing,
                                lastUpdatedText = uiState.lastUpdatedText,
                                onRefreshNow = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onRefreshNow()
                                }
                            )
                        }
                    }
                    if (confirmedKeyStarters.isNotEmpty()) {
                        item(key = "detail_tab0_key_starters", contentType = "key_starters_to_watch") {
                            KeyStartersToWatchCard(
                                match = match,
                                starters = confirmedKeyStarters,
                                onSelectStarter = { starter ->
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val hasProfile = (match.homePlayers + match.awayPlayers + match.featuredPlayers)
                                        .any { it.id == starter.playerId }
                                    if (hasProfile) {
                                        playerTeamFilter = 0
                                        expandedPlayerId = starter.playerId
                                        selectedTab = 2
                                    }
                                }
                            )
                        }
                    }
                    item(key = "detail_tab0_attack_defense_comp", contentType = "attack_defense_comparator") {
                        SeasonAttackDefenseComparatorCard(match = match)
                    }
                    item(key = "detail_tab0_prematch_center", contentType = "prematch_statistical_center") {
                        PreMatchStatisticalCenterCard(
                            match = match,
                            scenariosState = uiState.preMatchScenariosState,
                            onGenerateScenarios = onGeneratePreMatchScenarios
                        )
                    }
                    item(key = "detail_tab0_top_trends", contentType = "top_statistical_trends_card") {
                        TopStatisticalTrendsCard(
                            match = match,
                            savedPreMatchTrend = uiState.savedPreMatchTrend
                        )
                    }
                    if (match.headToHead?.matches?.isNotEmpty() == true) {
                        item(key = "detail_tab0_h2h", contentType = "h2h_section") {
                            HeadToHeadSection(match = match)
                        }
                    }
                    if (match.homeInjuries.isNotEmpty() || match.awayInjuries.isNotEmpty()) {
                        item(key = "detail_tab0_injuries", contentType = "injuries_section") {
                            InjuriesAndSuspensionsSection(match = match)
                        }
                    }
                }

                1 -> {
                    // Estadísticas Completas + Comparador Visual Temporada + Cara a Cara + Tendencias Local/Visita + Goles Anteriores
                    item(key = "detail_tab1_stats", contentType = "match_stats_section") {
                        MatchStatsSection(match = match)
                    }
                    item(key = "detail_tab1_attack_defense_comp", contentType = "attack_defense_comparator") {
                        SeasonAttackDefenseComparatorCard(match = match)
                    }
                    item(key = "detail_tab1_h2h", contentType = "h2h_section") {
                        HeadToHeadSection(match = match)
                    }
                    item(key = "detail_tab1_trends", contentType = "home_away_trends") {
                        HomeAwayMarketTrendsSection(match = match)
                    }
                    item(key = "detail_tab1_recent_goals", contentType = "recent_goals_history") {
                        RecentGoalsHistorySection(match = match)
                    }
                    item(key = "detail_tab1_season_comp", contentType = "season_comparison") {
                        SeasonComparisonSection(match = match)
                    }
                }

                2 -> {
                    // Bajas y Lesionados + Jugadores Clave Titulares + Comparativa Top 3 + Destacados
                    val showCurrentMatch = match.status != MatchStatus.PRE
                    if (confirmedKeyStarters.isNotEmpty()) {
                        item(key = "detail_tab2_key_starters", contentType = "key_starters_to_watch") {
                            KeyStartersToWatchCard(
                                match = match,
                                starters = confirmedKeyStarters,
                                onSelectStarter = { starter ->
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val hasProfile = (match.homePlayers + match.awayPlayers + match.featuredPlayers)
                                        .any { it.id == starter.playerId }
                                    if (hasProfile) {
                                        playerTeamFilter = 0
                                        expandedPlayerId = if (expandedPlayerId == starter.playerId) null else starter.playerId
                                    }
                                }
                            )
                        }
                    }
                    item(key = "detail_tab2_injuries", contentType = "injuries_section") {
                        InjuriesAndSuspensionsSection(match = match)
                    }
                    item(key = "detail_tab2_top3", contentType = "top3_players_section") {
                        Top3KeyPlayersComparisonSection(
                            match = match,
                            top3AiState = uiState.top3AiState,
                            isMatchLoading = uiState.isLoading,
                            onAnalyzeWithAi = onAnalyzeTop3WithAi,
                            onSelectPlayer = { p ->
                                playerTeamFilter = 0
                                expandedPlayerId = if (expandedPlayerId == p.id) null else p.id
                            }
                        )
                    }
                    if (match.featuredPlayers.isNotEmpty()) {
                        item(key = "detail_tab2_featured_carousel", contentType = "featured_players_carousel") {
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
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Figuras del partido y rendimiento reciente (toca un jugador para ver su historial)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(8.dp))
                                FeaturedPlayersCarousel(
                                    players = match.featuredPlayers,
                                    selectedPlayerId = expandedPlayerId,
                                    onSelectPlayer = { p ->
                                        expandedPlayerId = if (expandedPlayerId == p.id) null else p.id
                                    }
                                )
                            }
                        }
                    }

                    item(key = "detail_tab2_player_filters", contentType = "player_filters_row") {
                        val allMatchPlayers = remember(match.homePlayers, match.awayPlayers, match.featuredPlayers) {
                            (match.homePlayers + match.awayPlayers).ifEmpty { match.featuredPlayers }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (allMatchPlayers.size >= 2 && match.sport != SportMode.AMERICAN_FOOTBALL) {
                                OutlinedButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        showComparePlayersSheet = true
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, cyberPitchBorderBrush(0.8f)),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = CarbonSurface,
                                        contentColor = TacticalCyan
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("match_compare_players_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CompareArrows,
                                        contentDescription = "Comparar jugadores",
                                        tint = TurfEmerald,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "Comparar Jugadores (1 vs 1 Radar)",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = TurfEmerald
                                    )
                                }
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                val filterOptions = listOf(
                                    0 to "Todos",
                                    1 to match.homeTeam.shortName,
                                    2 to match.awayTeam.shortName
                                )
                                items(
                                    items = filterOptions,
                                    key = { it.first },
                                    contentType = { "player_team_filter_chip" }
                                ) { (idx, label) ->
                                    val selected = playerTeamFilter == idx
                                    val accent = when (idx) {
                                        1 -> TurfEmerald
                                        2 -> TacticalCyan
                                        else -> AmberGold
                                    }
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            playerTeamFilter = idx
                                        },
                                        label = { Text(label, style = MaterialTheme.typography.labelLarge) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = if (idx == 1) TurfEmeraldContainer else accent.copy(alpha = 0.2f),
                                            selectedLabelColor = accent,
                                            containerColor = CarbonSurface,
                                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        ),
                                        modifier = Modifier.testTag("match_players_filter_$idx")
                                    )
                                }
                            }
                        }
                    }

                    val displayedPlayers: List<FeaturedPlayerSummary> = when (playerTeamFilter) {
                        1 -> match.homePlayers
                        2 -> match.awayPlayers
                        else -> (match.homePlayers + match.awayPlayers).sortedByDescending { it.impactRankScore }
                    }

                    if (displayedPlayers.isEmpty()) {
                        item(key = "detail_tab2_empty_players", contentType = "empty_section") {
                            EmptySectionCard(
                                title = if (uiState.isLoading) {
                                    "Cargando estadísticas de jugadores..."
                                } else {
                                    "Sin estadísticas individuales disponibles"
                                },
                                subtitle = if (uiState.isLoading) {
                                    "Consultando planteles y partidos anteriores de ambos equipos."
                                } else {
                                    "Esta competición o encuentro aún no reporta estadísticas individuales detalladas."
                                }
                            )
                        }
                    } else {
                        val safeDisplayedPlayers = displayedPlayers.distinctBy {
                            "${it.teamId}_${it.id.ifBlank { it.name }}"
                        }
                        itemsIndexed(
                            items = safeDisplayedPlayers,
                            key = { idx, p -> "mp_${p.teamId}_${p.id.ifBlank { p.name }}_$idx" },
                            contentType = { _, _ -> "player_stat_card" }
                        ) { _, player ->
                            val playerAiKey = "${player.teamId}_${player.id}"
                            PlayerDetailStatCard(
                                player = player,
                                accentColor = if (player.isHome) TurfEmerald else TacticalCyan,
                                showCurrentMatchStats = showCurrentMatch,
                                isExpanded = expandedPlayerId == player.id,
                                onToggleExpand = {
                                    expandedPlayerId = if (expandedPlayerId == player.id) null else player.id
                                },
                                playerAiState = uiState.playerAiStates[playerAiKey] ?: PlayerAiUiState.Idle,
                                onAnalyzeWithAi = { onAnalyzePlayerWithAi(player) }
                            )
                        }
                    }
                }

                3 -> {
                    // Protagonistas: Momios Principales + Tarjeta Verde Top 5 Tendencias Estadísticas + Mercados Ampliados + IA
                    item(key = "detail_tab3_prematch_center", contentType = "prematch_statistical_center") {
                        PreMatchStatisticalCenterCard(
                            match = match,
                            scenariosState = uiState.preMatchScenariosState,
                            onGenerateScenarios = onGeneratePreMatchScenarios
                        )
                    }
                    item(key = "detail_tab3_top_trends", contentType = "top_statistical_trends_card") {
                        TopStatisticalTrendsCard(
                            match = match,
                            savedPreMatchTrend = uiState.savedPreMatchTrend
                        )
                    }
                    item(key = "detail_tab3_expanded", contentType = "expanded_markets_card") {
                        ExpandedMarketsCard(match = match)
                    }
                    item(key = "detail_tab3_save_actions", contentType = "save_prediction_actions") {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = CarbonSurface,
                            border = BorderStroke(1.dp, cyberPitchBorderBrush(0.45f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onSavePoissonPrediction()
                                        savedPoisson = true
                                    },
                                    border = BorderStroke(
                                        1.dp,
                                        if (savedPoisson) TurfEmerald else BorderSubtle
                                    ),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = if (savedPoisson) TurfEmerald else MaterialTheme.colorScheme.onSurface
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("save_poisson_history_btn")
                                ) {
                                    Icon(
                                        imageVector = if (savedPoisson) Icons.Default.Check else Icons.Default.BookmarkAdd,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = when {
                                            savedPoisson -> "Guardado"
                                            match.sport == SportMode.AMERICAN_FOOTBALL -> "Guardar Modelo"
                                            else -> "Guardar Poisson"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onOpenAccuracyHistory()
                                    },
                                    border = BorderStroke(1.dp, TacticalCyan.copy(alpha = 0.55f)),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TacticalCyan),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("detail_open_accuracy_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.FactCheck,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Ver Aciertos",
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    item(key = "detail_tab3_ai_section", contentType = "ai_prediction_section") {
                        val detailMarketContext = remember(
                            match.id,
                            match.marketOdds,
                            match.prediction,
                            match.spreadLine,
                            match.overUnderLine
                        ) {
                            match.resolveMarketContext()
                        }
                        AiPredictionSection(
                            aiState = uiState.aiState,
                            onAnalyzeClick = onAnalyzeWithAi,
                            onForceReanalyzeClick = onForceReanalyzeWithAi,
                            isAmericanFootball = match.sport == SportMode.AMERICAN_FOOTBALL,
                            homeTeamShortName = match.homeTeam.shortName,
                            awayTeamShortName = match.awayTeam.shortName,
                            matchStatus = match.status,
                            finalScoreText = "${match.homeTeam.score ?: 0} - ${match.awayTeam.score ?: 0}",
                            onShareForecast = { triggerShareForecast(match) },
                            marketContext = detailMarketContext
                        )
                    }
                }

                4 -> {
                    // Alineaciones y Datos del Estadio
                    item(key = "detail_tab4_info", contentType = "match_info_card") {
                        MatchInfoCard(match = match)
                    }
                    if (match.homeLineup != null || match.awayLineup != null) {
                        item(key = "detail_tab4_lineups", contentType = "lineups_section") {
                            val combinedPlayers = remember(match.homePlayers, match.awayPlayers, match.featuredPlayers) {
                                (match.homePlayers + match.awayPlayers + match.featuredPlayers)
                                    .distinctBy { it.id.ifBlank { it.name } }
                            }
                            LineupsSection(
                                homeLineup = match.homeLineup,
                                awayLineup = match.awayLineup,
                                homeTeam = match.homeTeam,
                                awayTeam = match.awayTeam,
                                events = match.events,
                                matchPlayers = combinedPlayers,
                                sport = match.sport
                            )
                        }
                    } else {
                        item(key = "detail_tab4_empty_lineups", contentType = "empty_section") {
                            EmptySectionCard(
                                title = if (match.sport == SportMode.AMERICAN_FOOTBALL) {
                                    "Roster y titulares aún no publicados"
                                } else {
                                    "Alineaciones aún no publicadas"
                                },
                                subtitle = if (match.sport == SportMode.AMERICAN_FOOTBALL) {
                                    "Los jugadores activos y estatus de lesión suelen confirmarse ~90 minutos antes del kickoff."
                                } else {
                                    "Las formaciones oficiales suelen confirmarse ~60 minutos antes del pitazo inicial."
                                },
                                isAmericanFootball = match.sport == SportMode.AMERICAN_FOOTBALL
                            )
                        }
                    }
                }
            }

            item(key = "detail_bottom_spacer", contentType = "bottom_spacer") { Spacer(Modifier.height(16.dp)) }
        }

        if (showWhatIfSheet) {
            WhatIfSimulatorModalSheet(
                match = match,
                whatIfState = uiState.whatIfState,
                activeScenario = uiState.activeWhatIfScenario,
                onRunSimulation = onRunWhatIfSimulation,
                onClearSimulation = onClearWhatIfSimulation,
                onDismiss = { showWhatIfSheet = false }
            )
        }

        if (showComparePlayersSheet) {
            val pool = (match.homePlayers + match.awayPlayers).ifEmpty { match.featuredPlayers }
            PlayerComparisonModalSheet(
                players = pool,
                initialPlayerA = match.homePlayers.firstOrNull() ?: pool.firstOrNull(),
                initialPlayerB = match.awayPlayers.firstOrNull() ?: pool.drop(1).firstOrNull(),
                onDismiss = { showComparePlayersSheet = false }
            )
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
private fun MatchScoreboardHeader(
    match: FootballMatch,
    favoriteTeamIds: Set<String> = emptySet(),
    onToggleFavoriteTeam: (LeagueTeamOption) -> Unit = {},
    isReminderScheduled: Boolean = false,
    isPinnedInBar: Boolean = false,
    isSharingCard: Boolean = false,
    onBellClick: () -> Unit = {},
    onPinBarClick: () -> Unit = {},
    onShareClick: () -> Unit = {}
) {
    val homeIsFav = match.homeTeam.id in favoriteTeamIds
    val awayIsFav = match.awayTeam.id in favoriteTeamIds

    val headerBorder = if (match.status == MatchStatus.LIVE) {
        BorderStroke(1.dp, LiveCrimson.copy(alpha = 0.70f))
    } else {
        BorderStroke(1.dp, cyberPitchBorderBrush(0.58f))
    }
    Surface(
        shape = MaterialTheme.shapes.large,
        color = CarbonSurface,
        border = headerBorder
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            when (match.status) {
                MatchStatus.LIVE -> AnimatedLiveClockBadge(label = "EN VIVO • ${match.statusDetail}")
                MatchStatus.POST -> Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = CarbonElevated
                ) {
                    Text(
                        text = match.statusDetail,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                MatchStatus.PRE -> Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = CarbonElevated
                ) {
                    Text(
                        text = "${match.localDateDisplay} • ${match.localTimeDisplay}",
                        style = MaterialTheme.typography.labelMedium,
                        color = TacticalCyan,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            if (match.isKnockoutStage && match.stageLabel.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                KnockoutStageBadge(stageLabel = match.stageLabel)
            }

            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Home
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    TeamCrest(
                        logoUrl = match.homeTeam.logoUrl,
                        abbreviation = match.homeTeam.abbreviation,
                        size = 54.dp,
                        accentColor = TurfEmerald
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = match.homeTeam.shortName,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val homeRest = remember(match.id, match.homeRecentForm, match.dateEpochMs) {
                        match.computeRestInfo(isHome = true)
                    }
                    TeamStandingAndRestBlock(
                        match = match,
                        isHome = true,
                        restInfo = homeRest,
                        accent = TurfEmerald
                    )
                    Spacer(Modifier.height(6.dp))
                    FavoriteTeamPill(
                        isFavorite = homeIsFav,
                        onClick = {
                            onToggleFavoriteTeam(
                                LeagueTeamOption(
                                    teamId = match.homeTeam.id,
                                    name = match.homeTeam.name,
                                    shortName = match.homeTeam.shortName,
                                    logoUrl = match.homeTeam.logoUrl
                                )
                            )
                        },
                        testTag = "fav_toggle_home"
                    )
                }

                // Center Score
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 12.dp)
                ) {
                    if (match.status == MatchStatus.PRE) {
                        Text(
                            text = match.localTimeDisplay,
                            style = MaterialTheme.typography.headlineMedium,
                            color = TacticalCyan
                        )
                        Text(
                            text = "Hora Local",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        AnimatedLiveScoreDisplay(
                            homeScore = match.homeTeam.score ?: 0,
                            awayScore = match.awayTeam.score ?: 0,
                            isLive = match.status == MatchStatus.LIVE,
                            separator = " : ",
                            textStyle = MaterialTheme.typography.displayLarge,
                            showContainer = false
                        )
                    }
                }

                // Away
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    TeamCrest(
                        logoUrl = match.awayTeam.logoUrl,
                        abbreviation = match.awayTeam.abbreviation,
                        size = 54.dp,
                        accentColor = TacticalCyan
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = match.awayTeam.shortName,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val awayRest = remember(match.id, match.awayRecentForm, match.dateEpochMs) {
                        match.computeRestInfo(isHome = false)
                    }
                    TeamStandingAndRestBlock(
                        match = match,
                        isHome = false,
                        restInfo = awayRest,
                        accent = TacticalCyan
                    )
                    Spacer(Modifier.height(6.dp))
                    FavoriteTeamPill(
                        isFavorite = awayIsFav,
                        onClick = {
                            onToggleFavoriteTeam(
                                LeagueTeamOption(
                                    teamId = match.awayTeam.id,
                                    name = match.awayTeam.name,
                                    shortName = match.awayTeam.shortName,
                                    logoUrl = match.awayTeam.logoUrl
                                )
                            )
                        },
                        testTag = "fav_toggle_away"
                    )
                }
            }

            val scoreboardVenue = match.formatVenueWithOwnership()
            val scoreboardBroadcast = match.formatBroadcastLabel()
            if (scoreboardVenue.isNotBlank() || scoreboardBroadcast.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (match.isNeutralSite) AmberGold.copy(alpha = 0.14f) else CarbonElevated.copy(alpha = 0.85f),
                    border = BorderStroke(
                        1.dp,
                        if (match.isNeutralSite) AmberGold.copy(alpha = 0.45f) else BorderSubtle.copy(alpha = 0.8f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("detail_venue_ownership_badge")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (scoreboardVenue.isNotBlank()) {
                            Text(
                                text = scoreboardVenue,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = if (match.isNeutralSite) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (scoreboardBroadcast.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = TacticalCyan.copy(alpha = 0.12f),
                                border = BorderStroke(0.75.dp, TacticalCyan.copy(alpha = 0.4f)),
                                modifier = Modifier.testTag("detail_broadcast_badge")
                            ) {
                                Text(
                                    text = scoreboardBroadcast,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = TacticalCyan,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (match.sport == SportMode.AMERICAN_FOOTBALL) {
                if (match.status != MatchStatus.PRE ||
                    match.homeTeam.quarterScores.isNotEmpty() ||
                    match.awayTeam.quarterScores.isNotEmpty()
                ) {
                    Spacer(Modifier.height(12.dp))
                    AmericanFootballQuarterTable(match = match, compact = false)
                }
                Spacer(Modifier.height(10.dp))
                AmericanFootballLinesRow(match = match)
            }

            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = BorderSubtle.copy(alpha = 0.6f))
            Spacer(Modifier.height(10.dp))

            if (match.status != MatchStatus.POST || isPinnedInBar) {
                OutlinedButton(
                    onClick = onPinBarClick,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isPinnedInBar) TurfEmerald else TacticalCyan.copy(alpha = 0.70f)
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (isPinnedInBar) TurfEmerald.copy(alpha = 0.16f) else CarbonElevated.copy(alpha = 0.65f),
                        contentColor = if (isPinnedInBar) TurfEmerald else TacticalCyan
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("scoreboard_pin_bar_button")
                ) {
                    Icon(
                        imageVector = if (isPinnedInBar) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isPinnedInBar) {
                            "📌 Fijado en Barra (Toca para desanclar)"
                        } else {
                            "📌 Fijar en Barra (Marcador en Vivo)"
                        },
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(8.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onBellClick,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isReminderScheduled) AmberGold.copy(alpha = 0.75f) else TacticalCyan.copy(alpha = 0.55f)
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = if (isReminderScheduled) AmberGold else TacticalCyan
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("scoreboard_bell_button")
                ) {
                    Icon(
                        imageVector = if (isReminderScheduled) Icons.Filled.NotificationsActive else Icons.Outlined.NotificationsNone,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isReminderScheduled) "Alerta 15m ✓" else "Alerta 15 min",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = onShareClick,
                    enabled = !isSharingCard,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, TurfEmerald.copy(alpha = 0.70f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = TurfEmerald
                    ),
                    modifier = Modifier
                        .weight(1.25f)
                        .height(48.dp)
                        .testTag("share_forecast_button")
                ) {
                    if (isSharingCard) {
                        ShimmerBlock(
                            modifier = Modifier.size(16.dp),
                            shape = CircleShape,
                            accentColor = TurfEmerald
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Compartir Pronóstico",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun FavoriteTeamPill(
    isFavorite: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val haptic = LocalHapticFeedback.current
    Surface(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onClick()
        },
        shape = RoundedCornerShape(999.dp),
        color = if (isFavorite) AmberGold.copy(alpha = 0.16f) else CarbonElevated,
        border = BorderStroke(
            0.75.dp,
            if (isFavorite) AmberGold.copy(alpha = 0.6f) else BorderSubtle
        ),
        modifier = Modifier.testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                contentDescription = if (isFavorite) "Siguiendo equipo" else "Seguir equipo",
                tint = if (isFavorite) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = if (isFavorite) "Siguiendo" else "Seguir",
                style = MaterialTheme.typography.labelSmall,
                color = if (isFavorite) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun VerticalMatchTimelineCard(
    match: FootballMatch,
    selectedEventIndex: Int,
    onSelectEventIndex: (Int) -> Unit
) {
    var showAllEvents by remember(match.id) { mutableStateOf(false) }
    // 1 = Eventos clave (Goles, Asistencias, Tarjetas, Cambios, VAR) por defecto estilo FotMob/Sofascore; 0 = Todos
    var filterKey by remember(match.id) { mutableIntStateOf(1) }

    val chronologicalEntries = remember(match.events, filterKey, match.sport) {
        val indexed = match.events.mapIndexed { idx, ev -> idx to ev }
        val filtered = if (filterKey == 1 && match.sport != SportMode.AMERICAN_FOOTBALL) {
            indexed.filter { (_, ev) ->
                ev.kind == EventKind.GOAL ||
                    ev.kind == EventKind.PENALTY_GOAL ||
                    ev.kind == EventKind.OWN_GOAL ||
                    ev.kind == EventKind.YELLOW_CARD ||
                    ev.kind == EventKind.RED_CARD ||
                    ev.kind == EventKind.SUBSTITUTION ||
                    ev.kind == EventKind.VAR
            }.ifEmpty { indexed }
        } else {
            indexed
        }
        // Orden cronológico limpio 0' → 90' (con desempate por minuto de añadido)
        filtered.sortedWith(
            compareBy<Pair<Int, MatchEvent>> { it.second.minuteValue }
                .thenBy { extractTimelineStoppage(it.second.minuteDisplay) }
                .thenByDescending { it.first }
        )
    }

    val visibleEntries = if (showAllEvents || chronologicalEntries.size <= 24) {
        chronologicalEntries
    } else {
        chronologicalEntries.take(24)
    }

    val hasFirstHalfEvents = remember(visibleEntries) { visibleEntries.any { it.second.minuteValue in 1..45 } }
    val hasSecondHalfEvents = remember(visibleEntries) { visibleEntries.any { it.second.minuteValue > 45 } }
    val firstSecondHalfIdx = remember(visibleEntries) {
        visibleEntries.indexOfFirst { it.second.minuteValue > 45 }
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = CarbonSurface,
        border = BorderStroke(1.dp, cyberPitchBorderBrush(0.58f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vertical_match_timeline_card")
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (match.sport == SportMode.AMERICAN_FOOTBALL) {
                            "Línea de Tiempo • Drives y Puntos"
                        } else {
                            "Línea de Tiempo del Partido (0' – 90')"
                        },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Local a la izquierda • Minuto al centro • Visita a la derecha",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (match.sport != SportMode.AMERICAN_FOOTBALL) {
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (filterKey == 1) TurfEmeraldContainer else CarbonElevated,
                        border = BorderStroke(
                            0.85.dp,
                            if (filterKey == 1) TurfEmerald else BorderSubtle
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { filterKey = if (filterKey == 1) 0 else 1 }
                            .testTag("timeline_filter_key_btn")
                    ) {
                        Text(
                            text = if (filterKey == 1) "Clave" else "Todos (${match.events.size})",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (filterKey == 1) TurfEmerald else TacticalCyan,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Symmetric Team Header Strip: Home (Left) | 0'—90' | Away (Right)
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = PitchObsidian.copy(alpha = 0.72f),
                border = BorderStroke(0.75.dp, BorderSubtle.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Start
                    ) {
                        TeamCrest(
                            logoUrl = match.homeTeam.logoUrl,
                            abbreviation = match.homeTeam.abbreviation,
                            size = 20.dp,
                            accentColor = TurfEmerald
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = match.homeTeam.shortName,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = TurfEmerald,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = if (match.sport == SportMode.AMERICAN_FOOTBALL) "CUARTOS" else "0' – 90'",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 10.sp,
                            fontFeatureSettings = TabularNumFeature
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.End
                    ) {
                        Text(
                            text = match.awayTeam.shortName,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = TacticalCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.End
                        )
                        Spacer(Modifier.width(6.dp))
                        TeamCrest(
                            logoUrl = match.awayTeam.logoUrl,
                            abbreviation = match.awayTeam.abbreviation,
                            size = 20.dp,
                            accentColor = TacticalCyan
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Start milestone (0')
            if (match.sport != SportMode.AMERICAN_FOOTBALL) {
                TimelineCenterMilestonePill(
                    label = "0' • Inicio del partido",
                    accent = TurfEmerald,
                    showTopRail = false,
                    showBottomRail = visibleEntries.isNotEmpty()
                )
            }

            visibleEntries.forEachIndexed { localIdx, (originalIdx, ev) ->
                // Automatic Halftime milestone between 1st and 2nd half
                if (match.sport != SportMode.AMERICAN_FOOTBALL &&
                    hasFirstHalfEvents &&
                    hasSecondHalfEvents &&
                    localIdx == firstSecondHalfIdx
                ) {
                    TimelineCenterMilestonePill(
                        label = "45' • Medio Tiempo",
                        accent = AmberGold,
                        showTopRail = true,
                        showBottomRail = true
                    )
                }

                key("${ev.id}_$localIdx") {
                    SymmetricTimelineEventRow(
                        event = ev,
                        isSelected = originalIdx == selectedEventIndex,
                        showTopRail = localIdx > 0 || match.sport != SportMode.AMERICAN_FOOTBALL,
                        showBottomRail = localIdx < visibleEntries.lastIndex || match.status == MatchStatus.POST,
                        sport = match.sport,
                        onClick = { onSelectEventIndex(originalIdx) }
                    )
                }
            }

            // Full-time milestone (90' / Final)
            if (match.sport != SportMode.AMERICAN_FOOTBALL && match.status == MatchStatus.POST) {
                TimelineCenterMilestonePill(
                    label = "90' • Final (${match.homeTeam.score ?: 0} - ${match.awayTeam.score ?: 0})",
                    accent = TacticalCyan,
                    showTopRail = visibleEntries.isNotEmpty(),
                    showBottomRail = false
                )
            }

            if (chronologicalEntries.size > 24) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { showAllEvents = !showAllEvents },
                    border = BorderStroke(1.dp, TacticalCyan.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (showAllEvents) {
                            "Mostrar primeros 24 eventos"
                        } else {
                            "Ver todos los eventos (${chronologicalEntries.size})"
                        },
                        color = TacticalCyan
                    )
                }
            }
        }
    }
}

private fun extractTimelineStoppage(minuteDisplay: String): Int {
    val plusIdx = minuteDisplay.indexOf('+')
    if (plusIdx < 0) return 0
    return minuteDisplay.substring(plusIdx + 1)
        .filter { it.isDigit() }
        .toIntOrNull()
        ?: 0
}

@Composable
private fun TimelineCenterMilestonePill(
    label: String,
    accent: Color,
    showTopRail: Boolean,
    showBottomRail: Boolean
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (showTopRail) {
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .height(8.dp)
                    .background(BorderSubtle.copy(alpha = 0.85f))
            )
        }
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = accent.copy(alpha = 0.14f),
            border = BorderStroke(0.85.dp, accent.copy(alpha = 0.55f))
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    fontFeatureSettings = TabularNumFeature
                ),
                color = accent,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
            )
        }
        if (showBottomRail) {
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .height(8.dp)
                    .background(BorderSubtle.copy(alpha = 0.85f))
            )
        }
    }
}

@Composable
private fun SymmetricTimelineEventRow(
    event: MatchEvent,
    isSelected: Boolean,
    showTopRail: Boolean,
    showBottomRail: Boolean,
    sport: SportMode = SportMode.SOCCER,
    onClick: () -> Unit
) {
    val isNeutralStatus = event.kind == EventKind.KICKOFF_OR_STATUS && event.teamId.isBlank()
    if (isNeutralStatus) {
        TimelineCenterMilestonePill(
            label = "${event.minuteDisplay.ifBlank { "${event.minuteValue}'" }} • ${event.detailText}",
            accent = AmberGold,
            showTopRail = showTopRail,
            showBottomRail = showBottomRail
        )
        return
    }

    val accent = when (event.kind) {
        EventKind.GOAL, EventKind.PENALTY_GOAL -> TurfEmerald
        EventKind.OWN_GOAL, EventKind.RED_CARD -> LiveCrimson
        EventKind.YELLOW_CARD -> AmberGold
        EventKind.SUBSTITUTION -> TacticalCyan
        EventKind.VAR -> AmberGold
        EventKind.SHOT, EventKind.CORNER -> TacticalCyan
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val minuteLabel = event.minuteDisplay.ifBlank { "${event.minuteValue}'" }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag("timeline_event_${event.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left Side: Home Team Event (aligned right toward the center axis)
        Box(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 4.dp),
            contentAlignment = Alignment.CenterEnd
        ) {
            if (event.isHome) {
                TimelineSideEventBubble(
                    event = event,
                    accent = accent,
                    isHomeSide = true,
                    isSelected = isSelected,
                    sport = sport
                )
            }
        }

        // Center Vertical Axis + Minute Badge
        Column(
            modifier = Modifier
                .width(50.dp)
                .fillMaxHeight(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .weight(1f)
                    .background(if (showTopRail) BorderSubtle.copy(alpha = 0.85f) else Color.Transparent)
            )
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (isSelected) accent.copy(alpha = 0.28f) else CarbonElevated,
                border = BorderStroke(
                    width = if (isSelected) 1.5.dp else 1.dp,
                    color = accent.copy(alpha = if (isSelected) 1f else 0.72f)
                )
            ) {
                Text(
                    text = minuteLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 10.sp,
                        fontFeatureSettings = TabularNumFeature
                    ),
                    color = if (isSelected) Color.White else accent,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .weight(1f)
                    .background(if (showBottomRail) BorderSubtle.copy(alpha = 0.85f) else Color.Transparent)
            )
        }

        // Right Side: Away Team Event (aligned left from the center axis)
        Box(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 4.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (!event.isHome) {
                TimelineSideEventBubble(
                    event = event,
                    accent = accent,
                    isHomeSide = false,
                    isSelected = isSelected,
                    sport = sport
                )
            }
        }
    }
}

@Composable
private fun TimelineSideEventBubble(
    event: MatchEvent,
    accent: Color,
    isHomeSide: Boolean,
    isSelected: Boolean,
    sport: SportMode
) {
    val kindShort = when (event.kind) {
        EventKind.GOAL -> if (sport == SportMode.AMERICAN_FOOTBALL) "TD" else "Gol"
        EventKind.PENALTY_GOAL -> if (sport == SportMode.AMERICAN_FOOTBALL) "Safety" else "Gol (Pen)"
        EventKind.OWN_GOAL -> "Autogol"
        EventKind.YELLOW_CARD -> "Amarilla"
        EventKind.RED_CARD -> "Roja"
        EventKind.SUBSTITUTION -> "Cambio"
        EventKind.VAR -> "VAR"
        EventKind.CORNER -> "Córner"
        EventKind.SHOT -> if (sport == SportMode.AMERICAN_FOOTBALL) "FG" else "Remate"
        else -> ""
    }

    val primaryLine = event.playerName.ifBlank { kindShort.ifBlank { event.detailText.take(22) } }
    val secondaryLine = when {
        (event.kind == EventKind.GOAL || event.kind == EventKind.PENALTY_GOAL) &&
            event.secondaryPlayerName.isNotBlank() ->
            "Asist: ${event.secondaryPlayerName}"
        event.kind == EventKind.SUBSTITUTION && event.secondaryPlayerName.isNotBlank() ->
            "↓ ${event.secondaryPlayerName}"
        event.kind == EventKind.PENALTY_GOAL -> "De penal"
        event.kind == EventKind.OWN_GOAL -> "En propia puerta"
        event.playerName.isNotBlank() && kindShort.isNotBlank() &&
            event.kind != EventKind.GOAL && event.kind != EventKind.YELLOW_CARD && event.kind != EventKind.RED_CARD ->
            kindShort
        event.playerName.isBlank() -> ""
        else -> ""
    }

    val iconBadge: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            when (event.kind) {
                EventKind.YELLOW_CARD, EventKind.RED_CARD -> {
                    Box(
                        modifier = Modifier
                            .size(width = 8.dp, height = 11.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(accent)
                    )
                }
                else -> {
                    val icon = when (event.kind) {
                        EventKind.GOAL, EventKind.PENALTY_GOAL, EventKind.OWN_GOAL ->
                            if (sport == SportMode.AMERICAN_FOOTBALL) Icons.Default.SportsFootball else Icons.Default.SportsSoccer
                        EventKind.CORNER, EventKind.OFFSIDE -> Icons.Default.Flag
                        EventKind.SUBSTITUTION -> Icons.Default.SwapHoriz
                        else -> Icons.Default.Sports
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = kindShort.ifBlank { null },
                        tint = accent,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (isSelected) CarbonElevated else PitchObsidian.copy(alpha = 0.64f),
        border = BorderStroke(
            width = if (isSelected) 1.25.dp else 0.75.dp,
            color = if (isSelected) accent else BorderSubtle.copy(alpha = 0.65f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (isHomeSide) Arrangement.End else Arrangement.Start
        ) {
            if (!isHomeSide) {
                iconBadge()
                Spacer(Modifier.width(7.dp))
            }

            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = if (isHomeSide) Alignment.End else Alignment.Start
            ) {
                Text(
                    text = if (event.kind == EventKind.SUBSTITUTION && event.secondaryPlayerName.isNotBlank()) {
                        "↑ $primaryLine"
                    } else {
                        primaryLine
                    },
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.5.sp
                    ),
                    color = when {
                        event.kind == EventKind.SUBSTITUTION && event.secondaryPlayerName.isNotBlank() -> TurfEmerald
                        event.kind == EventKind.GOAL || event.kind == EventKind.PENALTY_GOAL -> Color.White
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = if (isHomeSide) TextAlign.End else TextAlign.Start
                )
                if (secondaryLine.isNotBlank()) {
                    Text(
                        text = secondaryLine,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = when {
                            event.kind == EventKind.SUBSTITUTION -> LiveCrimson.copy(alpha = 0.88f)
                            secondaryLine.startsWith("Asist:") -> TacticalCyan
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = if (isHomeSide) TextAlign.End else TextAlign.Start
                    )
                }
            }

            if (isHomeSide) {
                Spacer(Modifier.width(7.dp))
                iconBadge()
            }
        }
    }
}

@Composable
private fun MatchStatsSection(match: FootballMatch) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = CarbonSurface,
        border = BorderStroke(1.dp, TacticalCyan.copy(alpha = 0.50f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = match.homeTeam.shortName,
                    style = MaterialTheme.typography.labelLarge,
                    color = TurfEmerald
                )
                Text(
                    text = "Estadísticas del Partido",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = match.awayTeam.shortName,
                    style = MaterialTheme.typography.labelLarge,
                    color = TacticalCyan
                )
            }

            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = BorderSubtle)
            Spacer(Modifier.height(8.dp))

            if (match.stats.isEmpty()) {
                Text(
                    text = if (match.status == MatchStatus.PRE) {
                        if (match.sport == SportMode.AMERICAN_FOOTBALL) {
                            "Las métricas ofensivas y defensivas (eficiencia aérea/terrestre, 3ra oportunidad, Zona Roja y turnovers) aparecerán aquí al sincronizar los datos del equipo."
                        } else {
                            "Las métricas en vivo (disparos al arco, tiros de esquina, faltas, posesión y pases) aparecerán aquí automáticamente al comenzar el partido."
                        }
                    } else {
                        "No hay estadísticas detalladas disponibles para este torneo."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (match.sport == SportMode.AMERICAN_FOOTBALL) {
                val totYds = match.stats.firstOrNull { it.key == "totalYards" || it.key == "netPassingYards" }
                val thirdDn = match.stats.firstOrNull { it.key == "thirdDownEff" }
                val turnovers = match.stats.firstOrNull { it.key == "turnovers" || it.key == "turnOverDifferential" }
                if (totYds != null || thirdDn != null || turnovers != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        totYds?.let {
                            MetricPill(
                                label = if (it.key == "totalYards") "Yardas Tot." else "Pase / Jug.",
                                value = "${it.homeDisplay} - ${it.awayDisplay}",
                                accent = TurfEmerald,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        thirdDn?.let {
                            MetricPill(
                                label = "3er Down",
                                value = "${it.homeDisplay} - ${it.awayDisplay}",
                                accent = AmberGold,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        turnovers?.let {
                            MetricPill(
                                label = if (it.key == "turnOverDifferential") "Dif. TO" else "Turnovers",
                                value = "${it.homeDisplay} - ${it.awayDisplay}",
                                accent = TacticalCyan,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
                match.stats.forEach { stat ->
                    StatComparisonRow(stat = stat)
                }
            } else {
                // Highlight key match metrics requested: shots on target, corners, fouls, possession
                val poss = match.stats.firstOrNull { it.key == "possessionPct" }
                val shotsTarget = match.stats.firstOrNull { it.key == "shotsOnTarget" }
                val corners = match.stats.firstOrNull { it.key == "wonCorners" }
                val fouls = match.stats.firstOrNull { it.key == "foulsCommitted" }
                if (poss != null || shotsTarget != null || corners != null || fouls != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        shotsTarget?.let {
                            MetricPill(
                                label = "Disparos Arco",
                                value = "${it.homeDisplay} - ${it.awayDisplay}",
                                accent = TurfEmerald,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        corners?.let {
                            MetricPill(
                                label = "Córners",
                                value = "${it.homeDisplay} - ${it.awayDisplay}",
                                accent = AmberGold,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        fouls?.let {
                            MetricPill(
                                label = "Faltas",
                                value = "${it.homeDisplay} - ${it.awayDisplay}",
                                accent = TacticalCyan,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
                match.stats.forEach { stat ->
                    StatComparisonRow(stat = stat)
                }
                val hasPossession = match.stats.any { it.key == "possessionPct" && (it.homeValue > 0f || it.awayValue > 0f) }
                if (!hasPossession && match.status != MatchStatus.PRE) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "La fuente oficial de este torneo solo publica estadísticas parciales en directo (eventos, tarjetas o remates disponibles).",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun RecentGoalsHistorySection(match: FootballMatch) {
    val homeForm = match.homeRecentForm
    val awayForm = match.awayRecentForm
    if (homeForm == null && awayForm == null) return
    val isAmerican = match.sport == SportMode.AMERICAN_FOOTBALL

    Surface(
        shape = MaterialTheme.shapes.large,
        color = CarbonSurface,
        border = BorderStroke(1.dp, TurfEmerald.copy(alpha = 0.48f)),
        modifier = Modifier.testTag("recent_goals_history_section")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = if (isAmerican) "Puntos en Partidos Anteriores (Últimos 5)" else "Goles en Partidos Anteriores (Últimos 5)",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (isAmerican) {
                    "Producción ofensiva y puntos permitidos recientes"
                } else {
                    "Rendimiento goleador y defensivo reciente de cada equipo"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))

            homeForm?.let { form ->
                TeamRecentGoalsCard(
                    teamTitle = match.homeTeam.shortName,
                    summary = form,
                    accent = TurfEmerald,
                    isAmericanFootball = isAmerican
                )
            }

            if (homeForm != null && awayForm != null) {
                Spacer(Modifier.height(12.dp))
            }

            awayForm?.let { form ->
                TeamRecentGoalsCard(
                    teamTitle = match.awayTeam.shortName,
                    summary = form,
                    accent = TacticalCyan,
                    isAmericanFootball = isAmerican
                )
            }
        }
    }
}

@Composable
private fun TeamRecentGoalsCard(
    teamTitle: String,
    summary: com.example.data.TeamRecentFormSummary,
    accent: androidx.compose.ui.graphics.Color,
    isAmericanFootball: Boolean = false
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = CarbonElevated,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = teamTitle,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = accent
                )
                VedBadgesRow(matches = summary.matches, fallbackForm = summary.formString)
            }

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MetricPill(
                    label = if (isAmericanFootball) "Pts F / C" else "Goles F / C",
                    value = "${summary.totalGoalsScored} / ${summary.totalGoalsConceded}",
                    accent = accent,
                    modifier = Modifier.weight(1f)
                )
                MetricPill(
                    label = if (isAmericanFootball) "Prom. Pts" else "Prom. / Pts",
                    value = if (isAmericanFootball) {
                        "${summary.avgGoalsScored}/p"
                    } else {
                        "${summary.avgGoalsScored}/p • ${summary.recentPointsEarned}pts"
                    },
                    accent = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                MetricPill(
                    label = if (isAmericanFootball) "+44.5 / ≥14" else "+2.5 / BTTS",
                    value = "${summary.over25RatePct}% / ${summary.bttsRatePct}%",
                    accent = AmberGold,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(10.dp))

            summary.matches.forEach { m ->
                val ved = m.vedLetter
                val badgeColor = when (ved) {
                    "V" -> TurfEmerald
                    "E" -> AmberGold
                    else -> LiveCrimson
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = badgeColor.copy(alpha = 0.18f)
                        ) {
                            Text(
                                text = ved,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = badgeColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${if (m.isHome) "vs" else "@"} ${m.opponentName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (m.competitionName.isNotBlank()) {
                                Text(
                                    text = m.competitionName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (m.dateDisplay.isNotBlank()) {
                            Text(
                                text = m.dateDisplay,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = CarbonSurface
                        ) {
                            Text(
                                text = "${m.teamGoals} - ${m.opponentGoals}",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = badgeColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SeasonComparisonSection(match: FootballMatch) {
    val h = match.homeStanding
    val a = match.awayStanding
    if (h == null && a == null) return
    val isAmerican = match.sport == SportMode.AMERICAN_FOOTBALL

    Surface(
        shape = MaterialTheme.shapes.large,
        color = CarbonSurface,
        border = BorderStroke(1.dp, TacticalCyan.copy(alpha = 0.48f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Rendimiento en Temporada (Tabla Real)",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SeasonTeamColumn(
                    title = match.homeTeam.shortName,
                    standing = h,
                    accent = TurfEmerald,
                    form = match.homeTeam.form,
                    isAmericanFootball = isAmerican,
                    modifier = Modifier.weight(1f)
                )
                SeasonTeamColumn(
                    title = match.awayTeam.shortName,
                    standing = a,
                    accent = TacticalCyan,
                    form = match.awayTeam.form,
                    isAmericanFootball = isAmerican,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun SeasonTeamColumn(
    title: String,
    standing: com.example.data.StandingRow?,
    accent: androidx.compose.ui.graphics.Color,
    form: String,
    isAmericanFootball: Boolean = false,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = CarbonElevated,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(6.dp))
            if (standing != null) {
                Text("Posición: #${standing.rank}", style = MaterialTheme.typography.bodySmall)
                if (isAmericanFootball) {
                    Text(
                        text = "Récord: ${standing.wins}G - ${standing.losses}P" + if (standing.draws > 0) " - ${standing.draws}E" else "",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "Puntos F/C: ${standing.goalsFor} / ${standing.goalsAgainst}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "Prom. PF: ${String.format("%.1f", standing.goalsForPerGame)}/p",
                        style = MaterialTheme.typography.bodySmall,
                        color = accent
                    )
                    Text(
                        text = "Prom. PC: ${String.format("%.1f", standing.goalsAgainstPerGame)}/p",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text("Puntos: ${standing.points} (${standing.played} PJ)", style = MaterialTheme.typography.bodySmall)
                    Text("Récord: ${standing.wins}G - ${standing.draws}E - ${standing.losses}P", style = MaterialTheme.typography.bodySmall)
                    Text(
                        text = "Goles F/C: ${standing.goalsFor} / ${standing.goalsAgainst}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "Prom. GF: ${String.format("%.2f", standing.goalsForPerGame)}/p",
                        style = MaterialTheme.typography.bodySmall,
                        color = accent
                    )
                    Text(
                        text = "Prom. GC: ${String.format("%.2f", standing.goalsAgainstPerGame)}/p",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Text(
                    text = "Sin datos de tabla",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (form.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                FormBadgesRow(form = form)
            }
        }
    }
}

@Composable
fun PoissonPredictionCard(match: FootballMatch) {
    val p = match.prediction
    val isAmerican = match.sport == SportMode.AMERICAN_FOOTBALL
    val mc = remember(
        match.id,
        match.marketOdds,
        match.prediction,
        match.spreadLine,
        match.overUnderLine
    ) {
        match.resolveMarketContext()
    }
    Surface(
        shape = MaterialTheme.shapes.large,
        color = CarbonSurface,
        border = BorderStroke(1.dp, TurfEmerald.copy(alpha = 0.55f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when {
                        isAmerican && p.isLiveAdjusted -> "Modelo Gaussiano NFL/NCAA (En Vivo)"
                        isAmerican -> "Modelo Matemático NFL / NCAA"
                        p.isLiveAdjusted -> "Modelo Poisson (En Vivo)"
                        else -> "Modelo Matemático Poisson"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = CarbonElevated
                ) {
                    Text(
                        text = "Confianza: ${p.confidenceLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = AmberGold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            ProbabilityTriBar(
                prediction = p,
                homeShortName = match.homeTeam.shortName,
                awayShortName = match.awayTeam.shortName,
                compact = false,
                isAmericanFootball = isAmerican
            )

            Spacer(Modifier.height(14.dp))

            val hasOfficialXg = remember(match.stats) { match.hasOfficialEspnXg() }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricPill(
                    label = when {
                        isAmerican -> "Proy. ${match.homeTeam.abbreviation}"
                        hasOfficialXg -> "xG ${match.homeTeam.abbreviation}"
                        else -> "Goles Proy. ${match.homeTeam.abbreviation}"
                    },
                    value = String.format(Locale.US, "%.1f", p.expectedHomeGoals),
                    accent = TurfEmerald,
                    modifier = Modifier.weight(1f)
                )
                MetricPill(
                    label = "Marcador Top",
                    value = p.topScoreline,
                    accent = AmberGold,
                    modifier = Modifier.weight(1f)
                )
                MetricPill(
                    label = when {
                        isAmerican -> "Proy. ${match.awayTeam.abbreviation}"
                        hasOfficialXg -> "xG ${match.awayTeam.abbreviation}"
                        else -> "Goles Proy. ${match.awayTeam.abbreviation}"
                    },
                    value = String.format(Locale.US, "%.1f", p.expectedAwayGoals),
                    accent = TacticalCyan,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricPill(
                    label = if (isAmerican || mc.hasRealOverUnderFromEspn) {
                        "Más ${mc.overUnderLineFormatted} ${mc.unitLabelShort}"
                    } else {
                        "Más 2.5 Goles"
                    },
                    value = if (isAmerican || mc.hasRealOverUnderFromEspn) "${mc.overProbPct}%" else "${p.over25Prob}%",
                    accent = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                MetricPill(
                    label = if (isAmerican || mc.hasRealSpreadFromEspn) {
                        if (mc.isPickEm) "Hándicap PK" else "${mc.favoriteAbbr} ${mc.favoriteSpreadFormatted}"
                    } else {
                        "Ambos Marcan"
                    },
                    value = if (isAmerican || mc.hasRealSpreadFromEspn) "${mc.favoriteSpreadCoverProbPct}%" else "${p.bttsProb}%",
                    accent = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                MetricPill(
                    label = when {
                        isAmerican -> "${mc.underdogAbbr} ${mc.underdogSpreadFormatted}"
                        mc.hasRealSpreadFromEspn -> "${mc.underdogAbbr} ${mc.underdogSpreadFormatted}"
                        else -> "Doble 1X / X2"
                    },
                    value = if (isAmerican || mc.hasRealSpreadFromEspn) {
                        "${mc.underdogSpreadCoverProbPct}%"
                    } else {
                        "${p.doubleChance1X}%/${p.doubleChanceX2}%"
                    },
                    accent = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun PredictionTeamRecentFormStrip(
    teamName: String,
    form: com.example.data.TeamRecentFormSummary,
    accent: androidx.compose.ui.graphics.Color,
    isAmerican: Boolean
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = teamName,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            VedBadgesRow(matches = form.matches, fallbackForm = form.formString)
        }
        Spacer(Modifier.height(3.dp))
        val unitLabel = if (isAmerican) "pts" else "goles"
        Text(
            text = "${form.recentPointsEarned}/${form.recentMaxPoints} pts • ${form.totalGoalsScored} F / ${form.totalGoalsConceded} C $unitLabel (${form.avgGoalsScored}/p)",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        val rivalsText = form.matches.take(5).joinToString(" · ") { m ->
            val comp = m.competitionName.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
            "${m.vedLetter} ${m.teamGoals}-${m.opponentGoals} ${m.opponentName}$comp"
        }
        if (rivalsText.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = rivalsText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.86f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MatchInfoCard(match: FootballMatch) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = CarbonSurface,
        border = BorderStroke(1.dp, cyberPitchBorderBrush(0.48f))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Información del Encuentro",
                style = MaterialTheme.typography.titleMedium
            )
            if (match.isKnockoutStage && match.stageLabel.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = AmberGold, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Fase de Eliminación: ${match.stageLabel}",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = AmberGold
                    )
                }
            }
            val venueOwnership = match.formatVenueWithOwnership()
            if (venueOwnership.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.LocationOn,
                        contentDescription = null,
                        tint = if (match.isNeutralSite) AmberGold else TurfEmerald,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = venueOwnership,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = if (match.isNeutralSite) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        color = if (match.isNeutralSite) AmberGold else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            if (match.broadcastChannels.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.LiveTv, contentDescription = null, tint = TacticalCyan, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Transmisión: ${match.broadcastChannels.joinToString(" / ")}",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = TacticalCyan
                    )
                }
            }
            if (match.referee.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Sports, contentDescription = null, tint = AmberGold, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Árbitro: ${match.referee}", style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (match.attendance > 0) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Groups, contentDescription = null, tint = TacticalCyan, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Asistencia: ${match.attendance}", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun LineupsSection(
    homeLineup: TeamLineup?,
    awayLineup: TeamLineup?,
    homeTeam: TeamSummary,
    awayTeam: TeamSummary,
    events: List<MatchEvent>,
    matchPlayers: List<FeaturedPlayerSummary> = emptyList(),
    sport: SportMode = SportMode.SOCCER
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (sport == SportMode.SOCCER) {
            TacticalLineupPitchSection(
                homeLineup = homeLineup,
                awayLineup = awayLineup,
                homeTeam = homeTeam,
                awayTeam = awayTeam,
                events = events,
                matchPlayers = matchPlayers
            )
        }
        homeLineup?.let {
            TeamLineupCard(
                lineup = it,
                teamSummary = homeTeam,
                events = events.filter { ev -> ev.isHome || ev.teamId == homeTeam.id },
                accent = TurfEmerald
            )
        }
        awayLineup?.let {
            TeamLineupCard(
                lineup = it,
                teamSummary = awayTeam,
                events = events.filter { ev -> !ev.isHome || ev.teamId == awayTeam.id },
                accent = TacticalCyan
            )
        }
    }
}

private data class LineupRoleBadge(
    val label: String,
    val color: Color
)

private fun resolveLineupRole(rawPos: String): LineupRoleBadge {
    val p = rawPos.trim().uppercase()
    return when {
        p in listOf("G", "GK", "POR") -> LineupRoleBadge("POR", AmberGold)
        p in listOf("D", "DEF", "CB", "LB", "RB", "LCB", "RCB", "LWB", "RWB", "SW") ->
            LineupRoleBadge("DEF", TacticalCyan)
        p in listOf("M", "MID", "CM", "CDM", "CAM", "LM", "RM", "LCM", "RCM", "DM", "AM") ->
            LineupRoleBadge("MED", TurfEmerald)
        p in listOf("F", "FW", "FWD", "ST", "CF", "LW", "RW", "LF", "RF", "SS", "DEL") ->
            LineupRoleBadge("DEL", LiveCrimson)
        p.isNotBlank() -> LineupRoleBadge(p.take(3), TextSecondary)
        else -> LineupRoleBadge("JUG", TextSecondary)
    }
}

private fun findPlayerMatchBadges(
    playerName: String,
    events: List<MatchEvent>
): PlayerMatchBadges {
    if (playerName.isBlank() || events.isEmpty()) return PlayerMatchBadges()
    val tokens = playerName.lowercase()
        .split(" ", "-")
        .map { it.trim() }
        .filter { it.length >= 3 }
    val lastName = tokens.lastOrNull().orEmpty()
    val fullLower = playerName.lowercase()

    fun matchesEvent(ev: MatchEvent): Boolean {
        val evPlayer = ev.playerName.lowercase()
        val evDetail = ev.detailText.lowercase()
        if (evPlayer.isNotBlank() && (evPlayer == fullLower || evPlayer.contains(fullLower) || fullLower.contains(evPlayer))) {
            return true
        }
        if (lastName.length >= 4 && (evPlayer.contains(lastName) || evDetail.contains(lastName))) {
            return true
        }
        return false
    }

    var subMinute: String? = null
    var goals = 0
    var yellowCards = 0
    var redCards = 0

    for (ev in events) {
        if (!matchesEvent(ev)) continue
        when (ev.kind) {
            EventKind.SUBSTITUTION -> {
                if (subMinute == null) subMinute = ev.minuteDisplay
            }
            EventKind.GOAL, EventKind.PENALTY_GOAL -> goals++
            EventKind.YELLOW_CARD -> yellowCards++
            EventKind.RED_CARD -> redCards++
            else -> Unit
        }
    }
    return PlayerMatchBadges(
        subMinute = subMinute,
        goals = goals,
        yellowCards = yellowCards,
        redCards = redCards
    )
}

private data class PlayerMatchBadges(
    val subMinute: String? = null,
    val goals: Int = 0,
    val yellowCards: Int = 0,
    val redCards: Int = 0
)

@Composable
private fun TeamLineupCard(
    lineup: TeamLineup,
    teamSummary: TeamSummary,
    events: List<MatchEvent>,
    accent: Color
) {
    val starters = remember(lineup.players) { lineup.players.filter { it.isStarter } }
    val subs = remember(lineup.players) { lineup.players.filter { !it.isStarter } }
    var benchExpanded by rememberSaveable(lineup.teamId) { mutableStateOf(true) }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = CarbonSurface,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.52f))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Cabecera con gradiente sutil y escudo del equipo
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                accent.copy(alpha = 0.16f),
                                CarbonSurface
                            )
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        TeamCrest(
                            logoUrl = teamSummary.logoUrl,
                            abbreviation = teamSummary.abbreviation,
                            accentColor = accent,
                            size = 30.dp
                        )
                        Column {
                            Text(
                                text = lineup.teamName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${starters.size} titulares • ${subs.size} suplentes",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (lineup.formation.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = accent.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = lineup.formation,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = accent,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = BorderSubtle.copy(alpha = 0.7f))

            Column(modifier = Modifier.padding(16.dp)) {
                if (starters.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (lineup.hasConfirmedStarters()) {
                                "✅ XI TITULAR CONFIRMADO"
                            } else {
                                "XI TITULAR"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            color = if (lineup.hasConfirmedStarters()) TurfEmerald else accent
                        )
                        Text(
                            text = "POS",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        starters.forEachIndexed { idx, p ->
                            val role = resolveLineupRole(p.position)
                            val badges = remember(p.name, events) {
                                findPlayerMatchBadges(p.name, events)
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (idx % 2 == 0) CarbonElevated.copy(alpha = 0.42f) else Color.Transparent
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    // Dorsal
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = CarbonElevated,
                                        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                                        modifier = Modifier.size(width = 30.dp, height = 26.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = p.jersey.ifBlank { "•" },
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = accent
                                            )
                                        }
                                    }

                                    Text(
                                        text = p.name,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )

                                    PlayerEventMiniBadges(badges = badges, accent = accent)

                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = role.color.copy(alpha = 0.14f)
                                    ) {
                                        Text(
                                            text = role.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = role.color,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (subs.isNotEmpty()) {
                    if (starters.isNotEmpty()) {
                        Spacer(Modifier.height(14.dp))
                        HorizontalDivider(color = BorderSubtle.copy(alpha = 0.65f))
                        Spacer(Modifier.height(12.dp))
                    }

                    // Encabezado estético del banquillo con botón colapsable
                    val enteredCount = remember(subs, events) {
                        subs.count { findPlayerMatchBadges(it.name, events).subMinute != null }
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = CarbonElevated.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { benchExpanded = !benchExpanded }
                            .testTag("bench_toggle_${lineup.teamId}")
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
                                Surface(
                                    shape = CircleShape,
                                    color = accent.copy(alpha = 0.16f),
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.SwapHoriz,
                                            contentDescription = null,
                                            tint = accent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                Column {
                                    Text(
                                        text = "BANQUILLO • SUPLENTES",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.6.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (enteredCount > 0) {
                                            "${subs.size} convocados • $enteredCount cambio(s) en cancha"
                                        } else {
                                            "${subs.size} jugadores disponibles"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (enteredCount > 0) TurfEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = accent.copy(alpha = 0.15f)
                                ) {
                                    Text(
                                        text = "${subs.size}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = accent,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                Icon(
                                    imageVector = if (benchExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = if (benchExpanded) "Ocultar suplentes" else "Mostrar suplentes",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    AnimatedVisibility(visible = benchExpanded) {
                        Column(
                            modifier = Modifier.padding(top = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            subs.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    pair.forEach { sub ->
                                        SubstitutePlayerChipCard(
                                            player = sub,
                                            badges = findPlayerMatchBadges(sub.name, events),
                                            accent = accent,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    if (pair.size == 1) {
                                        Spacer(Modifier.weight(1f))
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
private fun SubstitutePlayerChipCard(
    player: LineupPlayer,
    badges: PlayerMatchBadges,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val role = resolveLineupRole(player.position)
    val cameOn = badges.subMinute != null
    val cardBg = if (cameOn) TurfEmeraldContainer.copy(alpha = 0.42f) else CarbonElevated.copy(alpha = 0.65f)
    val cardBorder = if (cameOn) TurfEmerald.copy(alpha = 0.55f) else BorderSubtle

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = cardBg,
        border = BorderStroke(1.dp, cardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            // Dorsal en insignia circular/cuadrada estilizada
            Surface(
                shape = RoundedCornerShape(9.dp),
                color = if (cameOn) TurfEmerald.copy(alpha = 0.18f) else accent.copy(alpha = 0.14f),
                border = BorderStroke(
                    1.dp,
                    if (cameOn) TurfEmerald.copy(alpha = 0.65f) else accent.copy(alpha = 0.35f)
                ),
                modifier = Modifier.size(32.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = player.jersey.ifBlank {
                            player.name.trim().take(2).uppercase()
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (cameOn) TurfEmerald else accent
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = player.name,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    // Indicador de posición con punto de color
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(role.color)
                    )
                    Text(
                        text = role.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = role.color
                    )

                    if (cameOn) {
                        Surface(
                            shape = RoundedCornerShape(5.dp),
                            color = TurfEmerald.copy(alpha = 0.2f)
                        ) {
                            Text(
                                text = "▲ ${badges.subMinute}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = TurfEmerald,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }

                    if (badges.goals > 0) {
                        Text(
                            text = if (badges.goals > 1) "⚽x${badges.goals}" else "⚽",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    if (badges.yellowCards > 0) {
                        Text(text = "🟨", style = MaterialTheme.typography.labelSmall)
                    }
                    if (badges.redCards > 0) {
                        Text(text = "🟥", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerEventMiniBadges(
    badges: PlayerMatchBadges,
    accent: Color
) {
    if (badges.subMinute == null && badges.goals == 0 && badges.yellowCards == 0 && badges.redCards == 0) {
        return
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (badges.goals > 0) {
            Text(
                text = if (badges.goals > 1) "⚽x${badges.goals}" else "⚽",
                style = MaterialTheme.typography.labelSmall
            )
        }
        if (badges.yellowCards > 0) {
            Text(text = "🟨", style = MaterialTheme.typography.labelSmall)
        }
        if (badges.redCards > 0) {
            Text(text = "🟥", style = MaterialTheme.typography.labelSmall)
        }
        badges.subMinute?.let { min ->
            Surface(
                shape = RoundedCornerShape(5.dp),
                color = accent.copy(alpha = 0.16f)
            ) {
                Text(
                    text = "▼ $min",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
        }
    }
}

@Composable
private fun PreMatchLineupsWatchCard(
    isRefreshing: Boolean,
    lastUpdatedText: String,
    onRefreshNow: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("prematch_lineup_watch_card"),
        shape = RoundedCornerShape(16.dp),
        color = CarbonSurface,
        border = BorderStroke(1.dp, TacticalCyan.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Groups,
                contentDescription = null,
                tint = TacticalCyan,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Alineaciones pre-partido en vigilancia",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (lastUpdatedText.isNotBlank()) {
                        "Buscando XI oficial cada 60s • Últ. revisión $lastUpdatedText"
                    } else {
                        "Buscando XI oficial automáticamente cada 60 segundos"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = TacticalCyan
                )
            }
            OutlinedButton(
                onClick = onRefreshNow,
                enabled = !isRefreshing,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, TurfEmerald.copy(alpha = 0.55f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = TurfEmerald),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("prematch_lineup_refresh_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Buscar alineaciones",
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = if (isRefreshing) "Revisando..." else "Actualizar",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                )
            }
        }
    }
}

@Composable
private fun ConfirmedStartingLineupsBannerCard(
    match: FootballMatch,
    onOpenFullLineups: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("confirmed_lineups_card"),
        shape = MaterialTheme.shapes.large,
        color = CarbonSurface,
        border = BorderStroke(1.dp, TurfEmerald.copy(alpha = 0.6f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "✅ XI Titular Confirmado",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = TurfEmerald
                    )
                    Text(
                        text = "Titulares oficiales de ESPN listos antes del inicio e incluidos en TactiQ AI",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = onOpenFullLineups,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, TacticalCyan.copy(alpha = 0.5f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TacticalCyan),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("open_full_lineups_tab_btn")
                ) {
                    Text(
                        text = "Ver pizarra",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }

            ConfirmedTeamStartersCompactBlock(
                teamSummary = match.homeTeam,
                lineup = match.homeLineup,
                accent = TurfEmerald
            )
            ConfirmedTeamStartersCompactBlock(
                teamSummary = match.awayTeam,
                lineup = match.awayLineup,
                accent = TacticalCyan
            )
        }
    }
}

@Composable
private fun ConfirmedTeamStartersCompactBlock(
    teamSummary: TeamSummary,
    lineup: TeamLineup?,
    accent: Color
) {
    val starters = remember(lineup) {
        if (lineup.hasConfirmedStarters()) lineup!!.players.filter { it.isStarter } else emptyList()
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = CarbonElevated.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    TeamCrest(
                        logoUrl = teamSummary.logoUrl,
                        abbreviation = teamSummary.abbreviation,
                        accentColor = accent,
                        size = 22.dp
                    )
                    Text(
                        text = teamSummary.shortName.ifBlank { teamSummary.name },
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val formationText = lineup?.formation?.takeIf { it.isNotBlank() && it != "Depth Chart" }.orEmpty()
                if (formationText.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = accent.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f))
                    ) {
                        Text(
                            text = formationText,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = accent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            if (starters.isNotEmpty()) {
                val displayText = starters.joinToString(" • ") { p ->
                    val jerseyTag = if (p.jersey.isNotBlank()) "#${p.jersey} " else ""
                    "$jerseyTag${p.name}"
                }
                Text(
                    text = displayText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f)
                )
            } else {
                Text(
                    text = "⏳ XI titular aún pendiente de publicación en ESPN",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun TeamStandingAndRestBlock(
    match: FootballMatch,
    isHome: Boolean,
    restInfo: TeamRestInfo?,
    accent: Color
) {
    val standing = if (isHome) match.homeStanding else match.awayStanding
    val team = if (isHome) match.homeTeam else match.awayTeam
    val standingTag = if (isHome) "home_standing_label" else "away_standing_label"
    val restTag = if (isHome) "home_rest_badge" else "away_rest_badge"

    val standingText = if (match.sport == SportMode.AMERICAN_FOOTBALL) {
        val rec = resolveAmericanRecordText(team, standing)
        when {
            standing != null && standing.rank > 0 && rec.isNotBlank() -> "#${standing.rank} · $rec"
            rec.isNotBlank() -> "Récord $rec"
            standing != null && standing.rank > 0 -> "#${standing.rank}"
            else -> ""
        }
    } else {
        standing?.let { "#${it.rank} · ${it.points} pts" }
            ?: team.recordSummary.takeIf { it.isNotBlank() }.orEmpty()
    }

    if (standingText.isNotBlank()) {
        Spacer(Modifier.height(4.dp))
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = accent.copy(alpha = 0.12f),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
            modifier = Modifier.testTag(standingTag)
        ) {
            Text(
                text = standingText,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = TabularNumFeature
                ),
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
    }

    if (restInfo != null) {
        Spacer(Modifier.height(4.dp))
        val badgeBg = if (restInfo.isShortRest) AmberGoldContainer else CarbonElevated
        val badgeBorder = if (restInfo.isShortRest) AmberGold.copy(alpha = 0.65f) else BorderSubtle
        val badgeTextColor = if (restInfo.isShortRest) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = badgeBg,
            border = BorderStroke(1.dp, badgeBorder),
            modifier = Modifier.testTag(restTag)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text(
                    text = restInfo.badgeLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = if (restInfo.isShortRest) FontWeight.ExtraBold else FontWeight.SemiBold,
                        fontFeatureSettings = TabularNumFeature
                    ),
                    color = badgeTextColor,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (restInfo.isShortRest) {
                    Text(
                        text = "${restInfo.daysSinceLastMatch}d desde último juego",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.sp,
                            fontFeatureSettings = TabularNumFeature
                        ),
                        color = AmberGold.copy(alpha = 0.85f),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun KeyStartersToWatchCard(
    match: FootballMatch,
    starters: List<ConfirmedKeyStarter>,
    onSelectStarter: (ConfirmedKeyStarter) -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("key_starters_to_watch_card"),
        shape = MaterialTheme.shapes.large,
        color = CarbonSurface,
        border = BorderStroke(1.dp, cyberPitchBorderBrush(0.55f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val hasConfirmed = starters.any { it.isConfirmedStarter }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "⭐ Jugadores Clave a Seguir",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = when {
                            match.sport == SportMode.AMERICAN_FOOTBALL && hasConfirmed ->
                                "Líderes ofensivos confirmados como titulares en el emparrillado"
                            match.sport == SportMode.AMERICAN_FOOTBALL ->
                                "Líderes ofensivos de ambos equipos según ESPN (alineación por confirmar)"
                            hasConfirmed ->
                                "Titulares confirmados con más goles y asistencias de ambos equipos"
                            else ->
                                "Líderes de goleo y asistencias de ESPN (XI titular por confirmar)"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (hasConfirmed) TurfEmeraldContainer else AmberGoldContainer,
                    border = BorderStroke(
                        1.dp,
                        if (hasConfirmed) TurfEmerald.copy(alpha = 0.45f) else AmberGold.copy(alpha = 0.45f)
                    )
                ) {
                    Text(
                        text = if (hasConfirmed) "XI Confirmado" else "Líderes ESPN",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp
                        ),
                        color = if (hasConfirmed) TurfEmerald else AmberGold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(end = 4.dp),
                modifier = Modifier.testTag("key_starters_lazy_row")
            ) {
                items(
                    items = starters,
                    key = { "${it.isHome}_${it.playerId}" },
                    contentType = { "key_starter_item" }
                ) { starter ->
                    val accent = if (starter.isHome) TurfEmerald else TacticalCyan
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = CarbonElevated,
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .width(178.dp)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectStarter(starter) }
                            .testTag("key_starter_card_${starter.playerId}")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PlayerAvatar(
                                    headshotUrl = starter.headshotUrl,
                                    name = starter.playerName,
                                    jersey = starter.jersey,
                                    accentColor = accent,
                                    size = 38.dp
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = accent.copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            text = starter.teamShortName,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            ),
                                            color = accent,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                        )
                                    }
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = starter.playerName,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val metaLine = buildString {
                                        if (starter.jersey.isNotBlank()) append("#${starter.jersey}")
                                        if (starter.position.isNotBlank()) {
                                            if (isNotEmpty()) append(" · ")
                                            append(starter.position)
                                        }
                                    }
                                    if (metaLine.isNotBlank()) {
                                        Text(
                                            text = metaLine,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 10.sp,
                                                fontFeatureSettings = TabularNumFeature
                                            ),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = PitchObsidian.copy(alpha = 0.72f),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.25f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = starter.statSummaryBadge,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        fontFeatureSettings = TabularNumFeature
                                    ),
                                    color = accent,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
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
private fun EmptySectionCard(
    title: String,
    subtitle: String,
    isAmericanFootball: Boolean = false
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = CarbonSurface,
        border = BorderStroke(1.dp, cyberPitchBorderBrush(0.45f))
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = if (isAmericanFootball) Icons.Default.SportsFootball else Icons.Default.SportsSoccer,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(32.dp)
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}
