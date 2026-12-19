package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SportsFootball
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.foundation.background
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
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
import com.example.data.FootballMatch
import com.example.data.formatBroadcastLabel
import com.example.data.formatVenueWithOwnership
import com.example.data.latestLiveGoalHighlight
import com.example.data.separatedCardHighlights
import com.example.data.LeagueTeamOption
import com.example.data.MatchStatus
import com.example.data.SportMode
import com.example.data.unifiedPossessionPct
import com.example.ui.components.AmericanFootballLinesRow
import com.example.ui.components.AmericanFootballLiveSituationStrip
import com.example.ui.components.AmericanFootballQuarterTable
import com.example.ui.components.AnimatedLiveClockBadge
import com.example.ui.components.AnimatedLiveScoreDisplay
import com.example.ui.components.KnockoutStageBadge
import com.example.ui.components.LiveMomentumThermometerBar
import com.example.ui.components.LivePulseBadge
import com.example.ui.components.LiveTacticalReadingSection
import com.example.ui.components.MatchesListShimmerSkeleton
import com.example.ui.components.MetricPill
import com.example.ui.components.ProbabilityTriBar
import com.example.ui.components.TeamCrest
import com.example.ui.components.resolveAmericanRecordText
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.LiveCrimson
import com.example.ui.theme.PitchObsidian
import com.example.ui.theme.TacticalCyan
import com.example.ui.theme.TurfEmerald
import com.example.ui.theme.TurfEmeraldContainer
import com.example.viewmodel.LiveMatchesUiState
import com.example.viewmodel.LiveTacticalUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LiveMatchesScreen(
    uiState: LiveMatchesUiState,
    onRefresh: () -> Unit,
    onMatchClick: (FootballMatch) -> Unit,
    favoriteTeamIds: Set<String> = emptySet(),
    onToggleFavoriteTeam: (LeagueTeamOption) -> Unit = {},
    onRequestLiveTacticalReading: (FootballMatch) -> Unit = {},
    onPollLiveListOnce: suspend () -> Unit = {},
    livePollIntervalMs: Long = 8_000L,
    isOnWifi: Boolean = true,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val hasLiveNow = uiState.matches.any { it.status == MatchStatus.LIVE }
    val pollSeconds = (livePollIntervalMs / 1000L).coerceAtLeast(8L)
    val networkLabel = if (isOnWifi) "Wi-Fi" else "Datos"

    LaunchedEffect(uiState.selectedSport, hasLiveNow, livePollIntervalMs, lifecycleOwner) {
        if (!hasLiveNow) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (isActive) {
                delay(livePollIntervalMs)
                onPollLiveListOnce()
            }
        }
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
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "En Vivo Ahora",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                    Box(modifier = Modifier.align(Alignment.CenterVertically)) {
                        LivePulseBadge(label = "${uiState.matches.size} ACTIVOS")
                    }
                }
                Spacer(Modifier.height(2.dp))
                val retryLabel = if (uiState.networkErrorReason.isNotBlank()) {
                    "Reintentando red (${uiState.networkErrorReason})..."
                } else {
                    "Reintentando red..."
                }
                Text(
                    text = when {
                        uiState.isRetryingNetwork && uiState.lastUpdatedText.isNotBlank() ->
                            "$retryLabel • Últ. ${uiState.lastUpdatedText}"
                        uiState.isRetryingNetwork ->
                            retryLabel
                        hasLiveNow && uiState.lastUpdatedText.isNotBlank() ->
                            "Auto-refresco (${pollSeconds}s • $networkLabel) • ${uiState.lastUpdatedText}"
                        hasLiveNow ->
                            "Monitoreando en directo cada ${pollSeconds}s ($networkLabel)"
                        uiState.lastUpdatedText.isNotBlank() ->
                            "Sin juegos activos • Actualización manual (${uiState.lastUpdatedText})"
                        else ->
                            "Sin juegos en vivo • Actualización manual"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (uiState.isRetryingNetwork) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onRefresh()
                },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("live_refresh_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Actualizar partidos en vivo",
                    tint = LiveCrimson
                )
            }
        }

        if (uiState.isRefreshing) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = LiveCrimson,
                trackColor = CarbonElevated
            )
        }

        if (uiState.isShowingCachedData) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .testTag("live_cached_data_banner"),
                shape = RoundedCornerShape(10.dp),
                color = CarbonElevated,
                border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.CloudOff,
                        contentDescription = null,
                        tint = AmberGold,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = if (uiState.cachedDataTimestampText.isNotBlank()) {
                            "Mostrando datos guardados (${uiState.cachedDataTimestampText})"
                        } else {
                            "Mostrando datos guardados"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = AmberGold
                    )
                }
            }
        }

        when {
            uiState.isLoading -> {
                MatchesListShimmerSkeleton(isLive = true)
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
                            imageVector = Icons.Default.LiveTv,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = uiState.errorMessage,
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(14.dp))
                        OutlinedButton(onClick = onRefresh) {
                            Text("Reintentar")
                        }
                    }
                }
            }

            uiState.matches.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = if (uiState.selectedSport == SportMode.AMERICAN_FOOTBALL) {
                                Icons.Default.SportsFootball
                            } else {
                                Icons.Default.SportsSoccer
                            },
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(52.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "No hay partidos jugándose en este instante",
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "En cuanto comience cualquier encuentro en vivo en las ligas y copas del mundo aparecerá aquí automáticamente.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(16.dp))
                        OutlinedButton(onClick = onRefresh) {
                            Text("Comprobar ahora")
                        }
                    }
                }
            }

            else -> {
                val safeMatches = remember(uiState.matches) {
                    uiState.matches.distinctBy {
                        "${it.leagueSlug}_${it.id.ifBlank { "${it.homeTeam.id}_${it.awayTeam.id}" }}"
                    }
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(
                        items = safeMatches,
                        key = { m -> m.id.ifBlank { "${m.leagueSlug}_${m.homeTeam.id}_${m.awayTeam.id}" } },
                        contentType = { "match_card" }
                    ) { match ->
                        LiveMatchCard(
                            match = match,
                            favoriteTeamIds = favoriteTeamIds,
                            tacticalState = uiState.liveCardTacticalStates[match.id] ?: LiveTacticalUiState.Idle,
                            onToggleFavoriteTeam = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onToggleFavoriteTeam(it)
                            },
                            onRequestLiveTacticalReading = { onRequestLiveTacticalReading(match) },
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onMatchClick(match)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveMatchCard(
    match: FootballMatch,
    favoriteTeamIds: Set<String> = emptySet(),
    tacticalState: LiveTacticalUiState = LiveTacticalUiState.Idle,
    onToggleFavoriteTeam: (LeagueTeamOption) -> Unit = {},
    onRequestLiveTacticalReading: () -> Unit = {},
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .testTag("live_match_card_${match.id}"),
        shape = MaterialTheme.shapes.large,
        color = CarbonSurface,
        border = BorderStroke(1.dp, LiveCrimson.copy(alpha = 0.68f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            LiveCrimson.copy(alpha = 0.14f),
                            CarbonSurface,
                            TacticalCyan.copy(alpha = 0.08f)
                        )
                    )
                )
        ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = match.leagueName,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                AnimatedLiveClockBadge(label = match.statusDetail)
            }

            if (match.isKnockoutStage && match.stageLabel.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                KnockoutStageBadge(stageLabel = match.stageLabel)
            }

            Spacer(Modifier.height(14.dp))

            val isAmerican = match.sport == SportMode.AMERICAN_FOOTBALL
            val isHomeFav = match.homeTeam.id in favoriteTeamIds
            val isAwayFav = match.awayTeam.id in favoriteTeamIds

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.Start
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TeamCrest(
                            logoUrl = match.homeTeam.logoUrl,
                            abbreviation = match.homeTeam.abbreviation,
                            size = 38.dp,
                            accentColor = TurfEmerald
                        )
                        if (isAmerican) {
                            val rec = resolveAmericanRecordText(match.homeTeam, match.homeStanding)
                            if (rec.isNotBlank()) {
                                Text(
                                    text = rec,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = TurfEmerald
                                )
                            }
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
                                .testTag("live_home_star_${match.id}")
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

                AnimatedLiveScoreDisplay(
                    homeScore = match.homeTeam.score ?: 0,
                    awayScore = match.awayTeam.score ?: 0,
                    isLive = match.status == MatchStatus.LIVE,
                    separator = " - ",
                    showContainer = true,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.End
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isAmerican) {
                            val rec = resolveAmericanRecordText(match.awayTeam, match.awayStanding)
                            if (rec.isNotBlank()) {
                                Text(
                                    text = rec,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = TacticalCyan
                                )
                            }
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
                                .testTag("live_away_star_${match.id}")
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
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                }
            }

            val liveVenueLabel = match.formatVenueWithOwnership()
            val liveBroadcastLabel = match.formatBroadcastLabel()
            if (liveVenueLabel.isNotBlank() || liveBroadcastLabel.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    if (liveVenueLabel.isNotBlank()) {
                        Text(
                            text = liveVenueLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Medium
                            ),
                            color = if (match.isNeutralSite) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .testTag("live_venue_${match.id}")
                        )
                    }
                    if (liveVenueLabel.isNotBlank() && liveBroadcastLabel.isNotBlank()) {
                        Spacer(Modifier.width(8.dp))
                    }
                    if (liveBroadcastLabel.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = TacticalCyan.copy(alpha = 0.12f),
                            border = BorderStroke(0.75.dp, TacticalCyan.copy(alpha = 0.38f)),
                            modifier = Modifier.testTag("live_broadcast_${match.id}")
                        ) {
                            Text(
                                text = liveBroadcastLabel,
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

            val latestLiveGoal = remember(match.events, match.homeTeam, match.awayTeam) {
                match.latestLiveGoalHighlight()
            }
            val separatedHighlights = remember(match.events, match.homeTeam, match.awayTeam, latestLiveGoal) {
                if (latestLiveGoal == null) match.separatedCardHighlights() else null
            }
            if (latestLiveGoal != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = latestLiveGoal,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = Color(0xFFD5F5E3),
                    maxLines = 2,
                    softWrap = true,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("live_highlights_${match.id}")
                )
            } else if (separatedHighlights != null && separatedHighlights.hasAny) {
                Spacer(Modifier.height(6.dp))
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("live_highlights_${match.id}")
                ) {
                    if (separatedHighlights.homeLineText.isNotBlank()) {
                        Text(
                            text = separatedHighlights.homeLineText,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = Color(0xFFFF8A80),
                            maxLines = 2,
                            softWrap = true,
                            textAlign = TextAlign.Center
                        )
                    }
                    if (separatedHighlights.awayLineText.isNotBlank()) {
                        Text(
                            text = separatedHighlights.awayLineText,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = Color(0xFFFF8A80),
                            maxLines = 2,
                            softWrap = true,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            if (isAmerican) {
                if (match.gridironSituation != null) {
                    Spacer(Modifier.height(10.dp))
                    AmericanFootballLiveSituationStrip(match = match)
                }
                Spacer(Modifier.height(10.dp))
                AmericanFootballQuarterTable(match = match, compact = true)
                Spacer(Modifier.height(8.dp))
                AmericanFootballLinesRow(match = match)
            } else {
                // Live Quick Telemetry Strip if stats are present
                val poss = match.stats.firstOrNull { it.key == "possessionPct" }
                val shotsTarget = match.stats.firstOrNull { it.key == "shotsOnTarget" }
                val corners = match.stats.firstOrNull { it.key == "wonCorners" }
                val fouls = match.stats.firstOrNull { it.key == "foulsCommitted" }

                if (poss != null || shotsTarget != null || corners != null || fouls != null) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        poss?.let {
                            val (hPossPct, aPossPct) = match.unifiedPossessionPct()
                            MetricPill(
                                label = "Posesión",
                                value = "$hPossPct%-$aPossPct%",
                                accent = TurfEmerald,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        shotsTarget?.let {
                            MetricPill(
                                label = "Al Arco",
                                value = "${it.homeDisplay} - ${it.awayDisplay}",
                                accent = TacticalCyan,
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
                                accent = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            LiveMomentumThermometerBar(
                match = match,
                compact = true
            )

            Spacer(Modifier.height(10.dp))
            ProbabilityTriBar(
                prediction = match.prediction,
                homeShortName = match.homeTeam.abbreviation,
                awayShortName = match.awayTeam.abbreviation,
                compact = true,
                isAmericanFootball = isAmerican
            )

            Spacer(Modifier.height(10.dp))
            LiveTacticalReadingSection(
                match = match,
                tacticalState = tacticalState,
                onRequestReading = onRequestLiveTacticalReading,
                compact = true
            )

            Spacer(Modifier.height(10.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = TurfEmeraldContainer,
                border = BorderStroke(1.dp, TurfEmerald.copy(alpha = 0.4f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = TurfEmerald,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Ver Pantalla Gráfica en Vivo y Todas las Métricas",
                        style = MaterialTheme.typography.labelMedium,
                        color = TurfEmerald
                    )
                }
            }
        }
        }
    }
}
