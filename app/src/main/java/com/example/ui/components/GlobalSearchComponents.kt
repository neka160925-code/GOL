package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.FeaturedPlayerSummary
import com.example.data.FootballMatch
import com.example.data.MatchStatus
import com.example.data.SportMode
import com.example.data.SupportedLeagues
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.LiveCrimson
import com.example.ui.theme.PitchObsidian
import com.example.ui.theme.TacticalCyan
import com.example.ui.theme.TabularNumFeature
import com.example.ui.theme.TurfEmerald
import com.example.viewmodel.PlayerAiUiState

private data class QuickTeamChip(
    val id: String,
    val name: String,
    val logoUrl: String,
    val isLive: Boolean
)

@Composable
fun QuickSearchSuggestionsStrip(
    sport: SportMode,
    todayMatches: List<FootballMatch>,
    favoriteTeamIds: Set<String>,
    favoriteLeagueSlugs: Set<String>,
    onSelectSuggestion: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current

    val leagueChips = remember(sport, todayMatches, favoriteLeagueSlugs) {
        val fromMatches = todayMatches
            .groupBy { it.leagueSlug }
            .entries
            .sortedWith(
                compareByDescending<Map.Entry<String, List<FootballMatch>>> { it.key in favoriteLeagueSlugs }
                    .thenByDescending { entry -> entry.value.any { it.status == MatchStatus.LIVE } }
                    .thenBy { entry ->
                        val idx = SupportedLeagues.TOP_GLOBAL_SLUGS.indexOf(entry.key)
                        if (idx >= 0) idx else Int.MAX_VALUE
                    }
                    .thenByDescending { it.value.size }
            )
            .mapNotNull { (slug, _) ->
                val info = SupportedLeagues.bySlug(slug)
                info.shortName.ifBlank { info.name }.takeIf { it.isNotBlank() && slug != "all" && slug != "all_american" }
            }
            .distinct()
            .take(6)

        if (fromMatches.isNotEmpty()) {
            fromMatches
        } else if (sport == SportMode.AMERICAN_FOOTBALL) {
            listOf("NFL", "NCAA")
        } else {
            listOf("LALIGA", "Premier League", "Liga MX", "Champions", "Serie A", "Bundesliga")
        }
    }

    val teamChips = remember(todayMatches, favoriteTeamIds) {
        val rankedMatches = todayMatches.sortedWith(
            compareByDescending<FootballMatch> {
                it.homeTeam.id in favoriteTeamIds || it.awayTeam.id in favoriteTeamIds
            }
                .thenByDescending { it.status == MatchStatus.LIVE }
                .thenBy { m ->
                    val idx = SupportedLeagues.TOP_GLOBAL_SLUGS.indexOf(m.leagueSlug)
                    if (idx >= 0) idx else Int.MAX_VALUE
                }
                .thenBy { it.dateEpochMs }
        )
        val seen = linkedSetOf<String>()
        val result = mutableListOf<QuickTeamChip>()
        for (m in rankedMatches) {
            for (team in listOf(m.homeTeam, m.awayTeam)) {
                val label = team.shortName.ifBlank { team.name }.trim()
                if (label.length >= 2 && seen.add(label.lowercase())) {
                    result.add(
                        QuickTeamChip(
                            id = team.id.ifBlank { label },
                            name = label,
                            logoUrl = team.logoUrl,
                            isLive = m.status == MatchStatus.LIVE
                        )
                    )
                }
                if (result.size >= 10) break
            }
            if (result.size >= 10) break
        }
        result
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = CarbonSurface.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, TacticalCyan.copy(alpha = 0.28f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("quick_search_suggestions_panel")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Ligas principales del día
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.EmojiEvents,
                        contentDescription = null,
                        tint = TurfEmerald,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Búsqueda rápida · Ligas del día",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = TurfEmerald
                    )
                }

                LazyRow(
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(leagueChips, key = { idx, item -> "league_${idx}_$item" }) { idx, leagueLabel ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = CarbonElevated,
                            border = BorderStroke(0.8.dp, TurfEmerald.copy(alpha = 0.42f)),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectSuggestion(leagueLabel)
                                }
                                .testTag("quick_search_league_chip_$idx")
                        ) {
                            Text(
                                text = leagueLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }

            // Equipos destacados del día
            if (teamChips.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocalFireDepartment,
                            contentDescription = null,
                            tint = TacticalCyan,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Equipos destacados hoy",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = TacticalCyan
                        )
                    }

                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        itemsIndexed(teamChips, key = { idx, t -> "team_${idx}_${t.id}" }) { idx, team ->
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = CarbonElevated,
                                border = BorderStroke(
                                    0.8.dp,
                                    if (team.isLive) LiveCrimson.copy(alpha = 0.55f) else TacticalCyan.copy(alpha = 0.38f)
                                ),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelectSuggestion(team.name)
                                    }
                                    .testTag("quick_search_team_chip_$idx")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    TeamCrest(
                                        logoUrl = team.logoUrl,
                                        abbreviation = team.name.take(3).uppercase(),
                                        size = 16.dp,
                                        accentColor = TacticalCyan
                                    )
                                    Text(
                                        text = team.name,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1
                                    )
                                    if (team.isLive) {
                                        Text(
                                            text = "●",
                                            color = LiveCrimson,
                                            fontSize = 8.sp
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
fun GlobalSearchPlayerCard(
    player: FeaturedPlayerSummary,
    isInMatchday: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val accent = if (isInMatchday) TurfEmerald else TacticalCyan
    val posAccent = when (player.position.uppercase()) {
        "DEL", "QB", "WR" -> TurfEmerald
        "MED", "RB", "TE" -> TacticalCyan
        "DEF" -> AmberGold
        "POR", "GK" -> Color(0xFFB388FF)
        else -> TacticalCyan
    }

    val performanceSummary = remember(player) {
        val cur = player.currentMatchStats
        val recent = player.recentMatches.take(5)
        when {
            cur != null && (cur.goals > 0 || cur.assists > 0) -> {
                buildString {
                    append("Jornada: ")
                    if (cur.goals > 0) append("${cur.goals}G")
                    if (cur.goals > 0 && cur.assists > 0) append(" · ")
                    if (cur.assists > 0) append("${cur.assists}A")
                }
            }
            recent.isNotEmpty() -> {
                val g = recent.sumOf { it.goals }
                val a = recent.sumOf { it.assists }
                val sot = recent.sumOf { it.shotsOnTarget }
                val saves = recent.sumOf { it.saves }
                when {
                    player.position.uppercase() in setOf("POR", "GK") && saves > 0 ->
                        "Últ. ${recent.size}: $saves atajadas"
                    g > 0 || a > 0 ->
                        "Últ. ${recent.size}: ${g}G · ${a}A"
                    sot > 0 ->
                        "Últ. ${recent.size}: $sot tiros a puerta"
                    else ->
                        "Últ. ${recent.size} juegos · ${player.avgMinutesPerGame}' prom."
                }
            }
            player.sport == SportMode.AMERICAN_FOOTBALL &&
                (player.seasonPassingYards > 0 || player.seasonRushingYards > 0 || player.seasonReceivingYards > 0) -> {
                when {
                    player.seasonPassingYards > 0 -> "${player.seasonPassingYards} yds pase · ${player.seasonPassingTouchdowns} TD"
                    player.seasonRushingYards > 0 -> "${player.seasonRushingYards} yds tierra · ${player.seasonTouchdowns} TD"
                    else -> "${player.seasonReceivingYards} yds rec · ${player.seasonTouchdowns} TD"
                }
            }
            player.seasonGoals > 0 || player.seasonAssists > 0 ->
                "Temp: ${player.seasonGoals}G · ${player.seasonAssists}A"
            player.seasonSaves > 0 ->
                "Temp: ${player.seasonSaves} atajadas"
            player.highlightTag.isNotBlank() ->
                player.highlightTag
            player.heatmapZoneLabel.isNotBlank() ->
                player.heatmapZoneLabel
            else ->
                "Toca para ver mapa de calor y notas"
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = CarbonSurface,
        border = BorderStroke(
            width = 1.dp,
            color = if (isInMatchday) TurfEmerald.copy(alpha = 0.45f) else BorderSubtle
        ),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .testTag("global_search_player_card_${player.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PlayerAvatar(
                headshotUrl = player.headshotUrl,
                name = player.name,
                jersey = player.jersey,
                accentColor = accent,
                size = 44.dp
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = player.name,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (player.jersey.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = CarbonElevated,
                            border = BorderStroke(0.6.dp, BorderSubtle)
                        ) {
                            Text(
                                text = "#${player.jersey}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = TabularNumFeature
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                    if (player.position.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = posAccent.copy(alpha = 0.16f),
                            border = BorderStroke(0.6.dp, posAccent.copy(alpha = 0.5f))
                        ) {
                            Text(
                                text = player.position,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 10.sp
                                ),
                                color = posAccent,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (player.teamName.isNotBlank()) {
                        Text(
                            text = player.teamName,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = TacticalCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = performanceSummary,
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = TabularNumFeature),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (isInMatchday) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = TurfEmerald.copy(alpha = 0.15f),
                        border = BorderStroke(0.6.dp, TurfEmerald.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = "En jornada",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = TurfEmerald,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Ver ficha de ${player.name}",
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchPlayerDetailBottomSheet(
    player: FeaturedPlayerSummary,
    isEnriching: Boolean,
    playerAiState: PlayerAiUiState?,
    onAnalyzeWithAi: (FeaturedPlayerSummary) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = PitchObsidian,
        contentColor = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.testTag("search_player_detail_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.PersonSearch,
                        contentDescription = null,
                        tint = TurfEmerald,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Ficha del Jugador",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = buildString {
                                if (player.teamName.isNotBlank()) {
                                    append(player.teamName)
                                    append(" · ")
                                }
                                append("Mapa de calor, rendimiento y notas")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = TacticalCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("search_player_sheet_close_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Cerrar ficha de jugador",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (isEnriching) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = TurfEmerald,
                        trackColor = CarbonElevated
                    )
                    Text(
                        text = "Cargando estadísticas recientes y mapa de calor desde ESPN...",
                        style = MaterialTheme.typography.labelSmall,
                        color = TacticalCyan
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                PlayerDetailStatCard(
                    player = player,
                    accentColor = TurfEmerald,
                    showCurrentMatchStats = player.currentMatchStats != null,
                    isExpanded = true,
                    onToggleExpand = {},
                    playerAiState = playerAiState,
                    onAnalyzeWithAi = { onAnalyzeWithAi(player) }
                )
            }
        }
    }
}
