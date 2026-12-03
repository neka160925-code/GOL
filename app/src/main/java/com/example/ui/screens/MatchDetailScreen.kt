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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sports
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.EventKind
import com.example.data.FeaturedPlayerSummary
import com.example.data.FootballMatch
import com.example.data.LeagueTeamOption
import com.example.data.MatchEvent
import com.example.data.MatchStatus
import com.example.data.TeamLineup
import com.example.ui.components.AiPredictionSection
import com.example.ui.components.FeaturedPlayersCarousel
import com.example.ui.components.FormBadgesRow
import com.example.ui.components.HeadToHeadSection
import com.example.ui.components.InjuriesAndSuspensionsSection
import com.example.ui.components.KnockoutStageBadge
import com.example.ui.components.LiveGraphicalPitchScreen
import com.example.ui.components.LivePulseBadge
import com.example.ui.components.MetricPill
import com.example.ui.components.PlayerDetailStatCard
import com.example.ui.components.ProbabilityTriBar
import com.example.ui.components.StatComparisonRow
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
import com.example.viewmodel.MatchDetailUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MatchDetailScreen(
    uiState: MatchDetailUiState,
    onBack: () -> Unit,
    onRefreshNow: () -> Unit,
    onAnalyzeWithAi: () -> Unit,
    favoriteTeamIds: Set<String> = emptySet(),
    onToggleFavoriteTeam: (LeagueTeamOption) -> Unit = {},
    onSavePoissonPrediction: () -> Unit = {},
    onOpenAccuracyHistory: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val match = uiState.match
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var selectedPitchEventIdx by remember(match?.id, match?.events?.size) { mutableIntStateOf(0) }
    var playerTeamFilter by rememberSaveable(match?.id) { mutableIntStateOf(0) }
    var expandedPlayerId by remember(match?.id) { mutableStateOf<String?>(null) }
    var savedPoisson by remember(match?.id) { mutableStateOf(false) }

    val tabs = listOf("En Vivo", "Estadísticas", "Jugadores", "Predicción IA", "Alineaciones")

    Column(
        modifier = modifier
            .fillMaxSize()
            .navigationBarsPadding()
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
                    if (match?.status == MatchStatus.LIVE) {
                        Text(
                            text = "Actualización en vivo cada 15s • ${uiState.lastUpdatedText}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TurfEmerald
                        )
                    } else if (uiState.lastUpdatedText.isNotBlank()) {
                        Text(
                            text = "Actualizado ${uiState.lastUpdatedText}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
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
                IconButton(
                    onClick = onRefreshNow,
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

        if (match == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = TurfEmerald)
            }
            return
        }

        // Scrollable detail body
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Scoreboard Card
            item {
                MatchScoreboardHeader(
                    match = match,
                    favoriteTeamIds = favoriteTeamIds,
                    onToggleFavoriteTeam = onToggleFavoriteTeam
                )
            }

            // 2. Always accessible Small Live Graphical Pitch Screen at top of En Vivo tab (or toggleable)
            if (selectedTab == 0) {
                item {
                    LiveGraphicalPitchScreen(
                        match = match,
                        selectedEventIndex = selectedPitchEventIdx.coerceIn(0, (match.events.size - 1).coerceAtLeast(0)),
                        onSelectEventIndex = { selectedPitchEventIdx = it }
                    )
                }
            }

            // 3. Sub-navigation Tabs
            item {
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
                            onClick = { selectedTab = index },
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

            // 4. Tab Content
            when (selectedTab) {
                0 -> {
                    // En Vivo: Event timeline (tapping an event shows it on the graphical pitch!)
                    item {
                        Text(
                            text = "Cronología de Acciones (toca un evento para verlo en cancha)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (match.events.isEmpty()) {
                        item {
                            EmptySectionCard(
                                title = if (match.status == MatchStatus.PRE) {
                                    "El partido aún no comienza"
                                } else {
                                    "Sin eventos registrados todavía"
                                },
                                subtitle = if (match.status == MatchStatus.PRE) {
                                    "Cuando inicie a las ${match.localTimeDisplay}, verás los goles, remates, córners y tarjetas en vivo sobre la pantalla gráfica."
                                } else {
                                    "El visor en vivo se actualiza automáticamente cada 15 segundos."
                                }
                            )
                        }
                    } else {
                        itemsIndexed(match.events, key = { idx, ev -> "${ev.id}_$idx" }) { idx, ev ->
                            val evTeamLabel = if (ev.kind == EventKind.KICKOFF_OR_STATUS && ev.teamId.isBlank()) {
                                "Partido"
                            } else if (ev.isHome) {
                                match.homeTeam.shortName
                            } else {
                                match.awayTeam.shortName
                            }
                            EventTimelineRow(
                                event = ev,
                                isSelected = idx == selectedPitchEventIdx,
                                teamName = evTeamLabel,
                                onClick = { selectedPitchEventIdx = idx }
                            )
                        }
                    }
                }

                1 -> {
                    // Estadísticas Completas + Cara a Cara + Goles en Partidos Anteriores
                    item {
                        MatchStatsSection(match = match)
                    }
                    item {
                        HeadToHeadSection(match = match)
                    }
                    item {
                        RecentGoalsHistorySection(match = match)
                    }
                    item {
                        SeasonComparisonSection(match = match)
                    }
                }

                2 -> {
                    // Bajas y Lesionados + Jugadores Destacados + Estadísticas + Partidos Anteriores
                    val showCurrentMatch = match.status != MatchStatus.PRE
                    item {
                        InjuriesAndSuspensionsSection(match = match)
                    }
                    if (match.featuredPlayers.isNotEmpty()) {
                        item {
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

                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val filterOptions = listOf(
                                0 to "Todos",
                                1 to match.homeTeam.shortName,
                                2 to match.awayTeam.shortName
                            )
                            items(filterOptions) { (idx, label) ->
                                val selected = playerTeamFilter == idx
                                val accent = when (idx) {
                                    1 -> TurfEmerald
                                    2 -> TacticalCyan
                                    else -> AmberGold
                                }
                                FilterChip(
                                    selected = selected,
                                    onClick = { playerTeamFilter = idx },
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

                    val displayedPlayers: List<FeaturedPlayerSummary> = when (playerTeamFilter) {
                        1 -> match.homePlayers
                        2 -> match.awayPlayers
                        else -> (match.homePlayers + match.awayPlayers).sortedByDescending { it.impactRankScore }
                    }

                    if (displayedPlayers.isEmpty()) {
                        item {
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
                        items(displayedPlayers, key = { "mp_${it.teamId}_${it.id}" }) { player ->
                            PlayerDetailStatCard(
                                player = player,
                                accentColor = if (player.isHome) TurfEmerald else TacticalCyan,
                                showCurrentMatchStats = showCurrentMatch,
                                isExpanded = expandedPlayerId == player.id,
                                onToggleExpand = {
                                    expandedPlayerId = if (expandedPlayerId == player.id) null else player.id
                                }
                            )
                        }
                    }
                }

                3 -> {
                    // Predicción Poisson + Gemini AI + Historial de Aciertos
                    item {
                        PoissonPredictionCard(match = match)
                    }
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = CarbonSurface,
                            border = BorderStroke(1.dp, BorderSubtle)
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
                                        text = if (savedPoisson) "Guardado" else "Guardar Poisson",
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                OutlinedButton(
                                    onClick = onOpenAccuracyHistory,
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
                    item {
                        AiPredictionSection(
                            aiState = uiState.aiState,
                            onAnalyzeClick = onAnalyzeWithAi
                        )
                    }
                }

                4 -> {
                    // Alineaciones y Datos del Estadio
                    item {
                        MatchInfoCard(match = match)
                    }
                    if (match.homeLineup != null || match.awayLineup != null) {
                        item {
                            LineupsSection(
                                homeLineup = match.homeLineup,
                                awayLineup = match.awayLineup
                            )
                        }
                    } else {
                        item {
                            EmptySectionCard(
                                title = "Alineaciones aún no publicadas",
                                subtitle = "Las formaciones oficiales suelen confirmarse ~60 minutos antes del pitazo inicial."
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun MatchScoreboardHeader(
    match: FootballMatch,
    favoriteTeamIds: Set<String> = emptySet(),
    onToggleFavoriteTeam: (LeagueTeamOption) -> Unit = {}
) {
    val homeIsFav = match.homeTeam.id in favoriteTeamIds
    val awayIsFav = match.awayTeam.id in favoriteTeamIds

    Surface(
        shape = MaterialTheme.shapes.large,
        color = CarbonSurface,
        border = BorderStroke(
            1.dp,
            if (match.status == MatchStatus.LIVE) LiveCrimson.copy(alpha = 0.55f) else BorderSubtle
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            when (match.status) {
                MatchStatus.LIVE -> LivePulseBadge(label = "EN VIVO • ${match.statusDetail}")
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
                    match.homeStanding?.let {
                        Text(
                            text = "Pos #${it.rank} (${it.points} pts)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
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
                        Text(
                            text = "${match.homeTeam.score ?: 0} : ${match.awayTeam.score ?: 0}",
                            style = MaterialTheme.typography.displayLarge,
                            color = if (match.status == MatchStatus.LIVE) LiveCrimson else MaterialTheme.colorScheme.onSurface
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
                    match.awayStanding?.let {
                        Text(
                            text = "Pos #${it.rank} (${it.points} pts)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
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
        }
    }
}

@Composable
private fun FavoriteTeamPill(
    isFavorite: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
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
private fun EventTimelineRow(
    event: MatchEvent,
    isSelected: Boolean,
    teamName: String,
    onClick: () -> Unit
) {
    val accent = when (event.kind) {
        EventKind.GOAL, EventKind.PENALTY_GOAL -> TurfEmerald
        EventKind.OWN_GOAL, EventKind.RED_CARD -> LiveCrimson
        EventKind.YELLOW_CARD -> AmberGold
        EventKind.SHOT, EventKind.CORNER -> TacticalCyan
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val icon = when (event.kind) {
        EventKind.GOAL, EventKind.PENALTY_GOAL, EventKind.OWN_GOAL -> Icons.Default.SportsSoccer
        EventKind.CORNER, EventKind.OFFSIDE -> Icons.Default.Flag
        EventKind.SUBSTITUTION -> Icons.Default.SwapHoriz
        else -> Icons.Default.Sports
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("timeline_event_${event.id}"),
        shape = RoundedCornerShape(12.dp),
        color = if (isSelected) CarbonElevated else CarbonSurface,
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) accent else BorderSubtle
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = accent.copy(alpha = 0.16f)
            ) {
                Text(
                    text = event.minuteDisplay.ifBlank { "${event.minuteValue}'" },
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = accent,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = buildString {
                        append(teamName)
                        if (event.playerName.isNotBlank()) {
                            append(" • ")
                            append(event.playerName)
                        }
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = when {
                        teamName == "Partido" -> MaterialTheme.colorScheme.onSurfaceVariant
                        event.isHome -> TurfEmerald
                        else -> TacticalCyan
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = event.detailText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun MatchStatsSection(match: FootballMatch) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = CarbonSurface,
        border = BorderStroke(1.dp, BorderSubtle)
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
                        "Las métricas en vivo (disparos al arco, tiros de esquina, faltas, posesión y pases) aparecerán aquí automáticamente al comenzar el partido."
                    } else {
                        "No hay estadísticas detalladas disponibles para este torneo."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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
            }
        }
    }
}

@Composable
fun RecentGoalsHistorySection(match: FootballMatch) {
    val homeForm = match.homeRecentForm
    val awayForm = match.awayRecentForm
    if (homeForm == null && awayForm == null) return

    Surface(
        shape = MaterialTheme.shapes.large,
        color = CarbonSurface,
        border = BorderStroke(1.dp, BorderSubtle),
        modifier = Modifier.testTag("recent_goals_history_section")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Goles en Partidos Anteriores (Últimos 5)",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Rendimiento goleador y defensivo reciente de cada equipo",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))

            homeForm?.let { form ->
                TeamRecentGoalsCard(
                    teamTitle = match.homeTeam.shortName,
                    summary = form,
                    accent = TurfEmerald
                )
            }

            if (homeForm != null && awayForm != null) {
                Spacer(Modifier.height(12.dp))
            }

            awayForm?.let { form ->
                TeamRecentGoalsCard(
                    teamTitle = match.awayTeam.shortName,
                    summary = form,
                    accent = TacticalCyan
                )
            }
        }
    }
}

@Composable
private fun TeamRecentGoalsCard(
    teamTitle: String,
    summary: com.example.data.TeamRecentFormSummary,
    accent: androidx.compose.ui.graphics.Color
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = CarbonElevated,
        border = BorderStroke(1.dp, BorderSubtle)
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
                FormBadgesRow(form = summary.formString)
            }

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MetricPill(
                    label = "Goles F / C",
                    value = "${summary.totalGoalsScored} / ${summary.totalGoalsConceded}",
                    accent = accent,
                    modifier = Modifier.weight(1f)
                )
                MetricPill(
                    label = "Prom. Gol",
                    value = "${summary.avgGoalsScored}/p",
                    accent = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                MetricPill(
                    label = "+2.5 / BTTS",
                    value = "${summary.over25RatePct}% / ${summary.bttsRatePct}%",
                    accent = AmberGold,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(10.dp))

            summary.matches.forEach { m ->
                val badgeColor = when (m.resultLetter) {
                    "G" -> TurfEmerald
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
                                text = m.resultLetter,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = badgeColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${if (m.isHome) "vs" else "@"} ${m.opponentName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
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

    Surface(
        shape = MaterialTheme.shapes.large,
        color = CarbonSurface,
        border = BorderStroke(1.dp, BorderSubtle)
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
                    modifier = Modifier.weight(1f)
                )
                SeasonTeamColumn(
                    title = match.awayTeam.shortName,
                    standing = a,
                    accent = TacticalCyan,
                    form = match.awayTeam.form,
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
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = CarbonElevated,
        border = BorderStroke(1.dp, BorderSubtle)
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
    Surface(
        shape = MaterialTheme.shapes.large,
        color = CarbonSurface,
        border = BorderStroke(1.dp, TurfEmerald.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (p.isLiveAdjusted) "Modelo Poisson (En Vivo)" else "Modelo Matemático Poisson",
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
                compact = false
            )

            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricPill(
                    label = "xG ${match.homeTeam.abbreviation}",
                    value = String.format("%.2f", p.expectedHomeGoals),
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
                    label = "xG ${match.awayTeam.abbreviation}",
                    value = String.format("%.2f", p.expectedAwayGoals),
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
                    label = "Más 2.5 Goles",
                    value = "${p.over25Prob}%",
                    accent = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                MetricPill(
                    label = "Ambos Marcan",
                    value = "${p.bttsProb}%",
                    accent = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                MetricPill(
                    label = "Doble 1X / X2",
                    value = "${p.doubleChance1X}%/${p.doubleChanceX2}%",
                    accent = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(10.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = CarbonElevated
            ) {
                Text(
                    text = "Tendencia Estadística: ${p.recommendedMarket}",
                    style = MaterialTheme.typography.labelLarge,
                    color = TurfEmerald,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun MatchInfoCard(match: FootballMatch) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = CarbonSurface,
        border = BorderStroke(1.dp, BorderSubtle)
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
            if (match.venue.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.LocationOn, contentDescription = null, tint = TurfEmerald, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Estadio: ${match.venue}", style = MaterialTheme.typography.bodyMedium)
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
    awayLineup: TeamLineup?
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        homeLineup?.let { TeamLineupCard(lineup = it, accent = TurfEmerald) }
        awayLineup?.let { TeamLineupCard(lineup = it, accent = TacticalCyan) }
    }
}

@Composable
private fun TeamLineupCard(
    lineup: TeamLineup,
    accent: androidx.compose.ui.graphics.Color
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = CarbonSurface,
        border = BorderStroke(1.dp, BorderSubtle)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = lineup.teamName,
                    style = MaterialTheme.typography.titleMedium,
                    color = accent
                )
                if (lineup.formation.isNotBlank()) {
                    Surface(shape = RoundedCornerShape(8.dp), color = CarbonElevated) {
                        Text(
                            text = lineup.formation,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            val starters = lineup.players.filter { it.isStarter }
            val subs = lineup.players.filter { !it.isStarter }

            if (starters.isNotEmpty()) {
                Text(
                    text = "Titulares",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                starters.forEach { p ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${if (p.jersey.isNotBlank()) "#${p.jersey} " else ""}${p.name}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = p.position,
                            style = MaterialTheme.typography.labelSmall,
                            color = accent
                        )
                    }
                }
            }

            if (subs.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Suplentes (${subs.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = subs.joinToString(" • ") {
                        if (it.jersey.isNotBlank()) "#${it.jersey} ${it.name}" else it.name
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun EmptySectionCard(
    title: String,
    subtitle: String
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = CarbonSurface,
        border = BorderStroke(1.dp, BorderSubtle)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Default.SportsSoccer,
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
