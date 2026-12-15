package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.LeagueCategory
import com.example.data.LeagueTeamOption
import com.example.data.SportMode
import com.example.data.StandingRow
import com.example.data.SupportedLeagues
import com.example.ui.components.LivePulseBadge
import com.example.ui.components.StandingsShimmerSkeleton
import com.example.ui.components.TeamCrest
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.LiveCrimson
import com.example.ui.theme.TacticalCyan
import com.example.ui.theme.TurfEmerald
import com.example.ui.theme.TurfEmeraldContainer
import com.example.ui.theme.cyberPitchBorderBrush
import com.example.viewmodel.StandingsUiState
import java.util.Locale

private data class StandingZoneInfo(
    val label: String,
    val color: Color
)

private fun resolveStandingZone(
    leagueSlug: String,
    row: StandingRow,
    totalCount: Int
): StandingZoneInfo? {
    val noteLower = row.noteDescription.trim().lowercase(Locale.ROOT)
    if (noteLower.isNotBlank()) {
        return when {
            noteLower.contains("relegation playoff") || noteLower.contains("promoción") || noteLower.contains("repechaje descenso") ->
                StandingZoneInfo("Promoción", AmberGold)
            noteLower.contains("relegation") || noteLower.contains("descenso") || noteLower.contains("eliminat") ->
                StandingZoneInfo("Descenso", LiveCrimson)
            noteLower.contains("champions") || noteLower.contains("libertadores") || noteLower.contains("liguilla") || noteLower.contains("round of 16") ->
                StandingZoneInfo(
                    when {
                        noteLower.contains("libertadores") -> "Copa Libertadores"
                        noteLower.contains("liguilla") -> "Liguilla Directa"
                        noteLower.contains("round of 16") -> "Octavos Directo"
                        else -> "Champions League"
                    },
                    TurfEmerald
                )
            noteLower.contains("play-in") || noteLower.contains("playoff") || noteLower.contains("wild card") || noteLower.contains("europa league") || noteLower.contains("sudamericana") ->
                StandingZoneInfo(
                    when {
                        noteLower.contains("play-in") -> "Play-In"
                        noteLower.contains("sudamericana") -> "Copa Sudamericana"
                        noteLower.contains("europa") -> "Europa League"
                        else -> "Playoffs"
                    },
                    TacticalCyan
                )
            noteLower.contains("conference") || noteLower.contains("qualif") ->
                StandingZoneInfo("Conference / Previa", AmberGold)
            noteLower.contains("promotion") || noteLower.contains("ascenso") ->
                StandingZoneInfo("Ascenso", TurfEmerald)
            else -> StandingZoneInfo(row.noteDescription.take(22), TacticalCyan)
        }
    }

    val rank = row.rank
    if (rank <= 0) return null
    return when (leagueSlug) {
        "mex.1" -> when {
            rank <= 6 -> StandingZoneInfo("Liguilla Directa", TurfEmerald)
            rank <= 10 -> StandingZoneInfo("Play-In", TacticalCyan)
            else -> null
        }
        "esp.1", "eng.1", "ita.1" -> when {
            rank <= 4 -> StandingZoneInfo("Champions League", TurfEmerald)
            rank == 5 -> StandingZoneInfo("Europa League", TacticalCyan)
            rank == 6 -> StandingZoneInfo("Conference League", AmberGold)
            totalCount >= 16 && rank >= totalCount - 2 -> StandingZoneInfo("Descenso", LiveCrimson)
            else -> null
        }
        "ger.1" -> when {
            rank <= 4 -> StandingZoneInfo("Champions League", TurfEmerald)
            rank == 5 -> StandingZoneInfo("Europa League", TacticalCyan)
            rank == 6 -> StandingZoneInfo("Conference League", AmberGold)
            totalCount >= 16 && rank == totalCount - 2 -> StandingZoneInfo("Promoción", AmberGold)
            totalCount >= 16 && rank >= totalCount - 1 -> StandingZoneInfo("Descenso", LiveCrimson)
            else -> null
        }
        "fra.1" -> when {
            rank <= 3 -> StandingZoneInfo("Champions League", TurfEmerald)
            rank == 4 -> StandingZoneInfo("Previa Champions", TurfEmerald.copy(alpha = 0.78f))
            rank == 5 -> StandingZoneInfo("Europa League", TacticalCyan)
            rank == 6 -> StandingZoneInfo("Conference League", AmberGold)
            totalCount >= 16 && rank == totalCount - 2 -> StandingZoneInfo("Promoción", AmberGold)
            totalCount >= 16 && rank >= totalCount - 1 -> StandingZoneInfo("Descenso", LiveCrimson)
            else -> null
        }
        "uefa.champions", "uefa.europa", "uefa.europa.conf" -> when {
            rank <= 8 -> StandingZoneInfo("Octavos Directo", TurfEmerald)
            rank <= 24 -> StandingZoneInfo("Playoffs", TacticalCyan)
            else -> StandingZoneInfo("Eliminados", LiveCrimson)
        }
        "bra.1" -> when {
            rank <= 4 -> StandingZoneInfo("Copa Libertadores", TurfEmerald)
            rank <= 6 -> StandingZoneInfo("Pre-Libertadores", TacticalCyan)
            rank <= 12 -> StandingZoneInfo("Copa Sudamericana", AmberGold)
            totalCount >= 16 && rank >= totalCount - 3 -> StandingZoneInfo("Descenso", LiveCrimson)
            else -> null
        }
        "arg.1" -> when {
            rank <= 4 -> StandingZoneInfo("Copa Libertadores", TurfEmerald)
            rank <= 9 -> StandingZoneInfo("Copa Sudamericana", TacticalCyan)
            else -> null
        }
        "conmebol.libertadores", "conmebol.sudamericana" -> when {
            rank <= 2 -> StandingZoneInfo("Fase Final", TurfEmerald)
            rank == 3 -> StandingZoneInfo("Repechaje", AmberGold)
            else -> null
        }
        "usa.1" -> when {
            rank <= 7 -> StandingZoneInfo("Playoffs Directo", TurfEmerald)
            rank <= 9 -> StandingZoneInfo("Wild Card", TacticalCyan)
            else -> null
        }
        "nfl" -> when {
            rank <= 7 -> StandingZoneInfo("Playoffs NFL", TurfEmerald)
            else -> null
        }
        else -> when {
            rank <= 4 -> StandingZoneInfo("Clasificación Directa", TurfEmerald)
            rank <= 6 -> StandingZoneInfo("Copa Continental", TacticalCyan)
            totalCount >= 14 && rank >= totalCount - 2 -> StandingZoneInfo("Descenso", LiveCrimson)
            else -> null
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StandingsScreen(
    uiState: StandingsUiState,
    onSelectLeagueCategory: (LeagueCategory) -> Unit = {},
    onSelectLeague: (String) -> Unit,
    onRefresh: () -> Unit,
    favoriteTeamIds: Set<String> = emptySet(),
    onToggleFavoriteTeam: (LeagueTeamOption) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Tablas de Posiciones",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = SupportedLeagues.bySlug(uiState.selectedLeagueSlug).name,
                        style = MaterialTheme.typography.bodySmall,
                        color = TurfEmerald,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (uiState.hasLiveVariation) {
                        LivePulseBadge(
                            label = if (uiState.liveMatchesCountInLeague == 1) {
                                "EN VIVO • 1 JUEGO"
                            } else {
                                "EN VIVO • ${uiState.liveMatchesCountInLeague} JUEGOS"
                            }
                        )
                    }
                }
            }
            IconButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onRefresh()
                },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("standings_refresh_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Actualizar tabla",
                    tint = TurfEmerald
                )
            }
        }

        if (uiState.selectedSport == SportMode.SOCCER) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    items = LeagueCategory.entries,
                    key = { it.name },
                    contentType = { "category_chip" }
                ) { category ->
                    val selected = uiState.selectedLeagueCategory == category
                    FilterChip(
                        selected = selected,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectLeagueCategory(category)
                        },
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
                        )
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
        }

        val visibleLeagues = SupportedLeagues.leaguesFor(uiState.selectedSport, uiState.selectedLeagueCategory)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(
                items = visibleLeagues,
                key = { it.slug },
                contentType = { "league_chip" }
            ) { league ->
                val selected = uiState.selectedLeagueSlug == league.slug
                FilterChip(
                    selected = selected,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectLeague(league.slug)
                    },
                    label = { Text(league.shortName, style = MaterialTheme.typography.labelLarge) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = TurfEmeraldContainer,
                        selectedLabelColor = TurfEmerald,
                        containerColor = CarbonSurface,
                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier.testTag("standings_league_${league.slug}")
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        when {
            uiState.isLoading -> {
                StandingsShimmerSkeleton()
            }

            uiState.errorMessage != null && uiState.rows.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(uiState.errorMessage, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(12.dp))
                        OutlinedButton(onClick = onRefresh) { Text("Reintentar") }
                    }
                }
            }

            uiState.rows.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = "No hay tabla disponible para este torneo actualmente.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }

            else -> {
                val safeRows = remember(uiState.rows) {
                    uiState.rows.distinctBy {
                        "${it.groupName}_${it.teamId.ifBlank { it.teamName }}_${it.rank}"
                    }
                }
                val legendZones = remember(safeRows, uiState.selectedLeagueSlug) {
                    safeRows.mapNotNull { row ->
                        resolveStandingZone(uiState.selectedLeagueSlug, row, safeRows.size)
                    }.distinctBy { it.label }
                }

                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    shape = MaterialTheme.shapes.large,
                    color = CarbonSurface,
                    border = BorderStroke(1.dp, cyberPitchBorderBrush(0.55f))
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        if (uiState.hasLiveVariation) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(LiveCrimson.copy(alpha = 0.12f))
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "⚡ Tabla en tiempo real con marcadores activos",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = LiveCrimson
                                )
                                Text(
                                    text = "▲▼ Variación",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = TurfEmerald
                                )
                            }
                            HorizontalDivider(color = LiveCrimson.copy(alpha = 0.25f))
                        }

                        // Table Header
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(CarbonElevated)
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("#", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(32.dp))
                            Text("Equipo • Racha 5J", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                            Text("PJ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(26.dp), textAlign = TextAlign.Center)
                            Text("G", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(24.dp), textAlign = TextAlign.Center)
                            Text("E", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(24.dp), textAlign = TextAlign.Center)
                            Text("P", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(24.dp), textAlign = TextAlign.Center)
                            Text("DG", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(32.dp), textAlign = TextAlign.Center)
                            Text("PTS", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = TurfEmerald, modifier = Modifier.width(32.dp), textAlign = TextAlign.End)
                            Spacer(Modifier.width(28.dp))
                        }
                        HorizontalDivider(color = BorderSubtle)

                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 16.dp)
                        ) {
                            itemsIndexed(
                                items = safeRows,
                                key = { idx, row -> "st_${row.groupName}_${row.teamId.ifBlank { row.teamName }}_$idx" },
                                contentType = { _, _ -> "standing_row" }
                            ) { _, row ->
                                val isFav = row.teamId in favoriteTeamIds
                                val zone = resolveStandingZone(uiState.selectedLeagueSlug, row, safeRows.size)
                                StandingTableRow(
                                    row = row,
                                    zone = zone,
                                    isFavorite = isFav,
                                    onToggleFavorite = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onToggleFavoriteTeam(
                                            LeagueTeamOption(
                                                teamId = row.teamId,
                                                name = row.teamName,
                                                shortName = row.shortName,
                                                logoUrl = row.logoUrl,
                                                rank = row.rank,
                                                leagueSlug = uiState.selectedLeagueSlug
                                            )
                                        )
                                    }
                                )
                                HorizontalDivider(color = BorderSubtle.copy(alpha = 0.45f))
                            }

                            if (legendZones.isNotEmpty()) {
                                item(key = "standings_zones_legend", contentType = "zones_legend") {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "ZONAS DE CLASIFICACIÓN",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                letterSpacing = 0.7.sp
                                            ),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            legendZones.forEach { z ->
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(8.dp)
                                                            .clip(CircleShape)
                                                            .background(z.color)
                                                    )
                                                    Text(
                                                        text = z.label,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Racha:",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            FormBadgePill('V')
                                            Text("Victoria", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            FormBadgePill('E')
                                            Text("Empate", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            FormBadgePill('D')
                                            Text("Derrota", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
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
}

@Composable
private fun StandingTableRow(
    row: StandingRow,
    zone: StandingZoneInfo?,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit
) {
    val zoneColor = zone?.color ?: MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    val rowBgColor = when {
        row.isLivePlaying -> LiveCrimson.copy(alpha = 0.08f)
        zone != null -> zone.color.copy(alpha = 0.055f)
        else -> Color.Transparent
    }
    val formChars = remember(row.form) {
        row.form.uppercase(Locale.ROOT)
            .mapNotNull { ch ->
                when (ch) {
                    'W', 'G', 'V' -> 'V'
                    'D', 'E', 'T' -> 'E'
                    'L', 'P' -> 'D'
                    else -> null
                }
            }
            .takeLast(5)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBgColor)
            .padding(start = 8.dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Rank + Zone Indicator Bar + Live Rank Variation
        Row(
            modifier = Modifier.width(34.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(3.5.dp)
                    .height(26.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(zoneColor)
            )
            Spacer(Modifier.width(5.dp))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "${row.rank}",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (row.rankChange != 0) {
                    val climbed = row.rankChange > 0
                    Text(
                        text = if (climbed) "▲${row.rankChange}" else "▼${-row.rankChange}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            lineHeight = 9.sp
                        ),
                        color = if (climbed) TurfEmerald else LiveCrimson
                    )
                }
            }
        }

        // Crest + Name + Live badge + 5-match Form (V-E-D)
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TeamCrest(
                logoUrl = row.logoUrl,
                abbreviation = row.shortName.take(3),
                size = 24.dp,
                accentColor = if (row.isLivePlaying) LiveCrimson else zoneColor
            )
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = row.shortName,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (row.isLivePlaying && row.liveMatchScoreBadge.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = LiveCrimson.copy(alpha = 0.22f),
                            border = BorderStroke(0.6.dp, LiveCrimson.copy(alpha = 0.65f))
                        ) {
                            Text(
                                text = row.liveMatchScoreBadge,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = LiveCrimson,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    if (formChars.isNotEmpty()) {
                        formChars.forEach { res ->
                            FormBadgePill(resultChar = res)
                        }
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        text = "${row.goalsFor}:${row.goalsAgainst}",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }

        Text("${row.played}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(26.dp), textAlign = TextAlign.Center)
        Text("${row.wins}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(24.dp), textAlign = TextAlign.Center)
        Text("${row.draws}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(24.dp), textAlign = TextAlign.Center)
        Text("${row.losses}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(24.dp), textAlign = TextAlign.Center)
        Text(
            text = if (row.goalDiff > 0) "+${row.goalDiff}" else "${row.goalDiff}",
            style = MaterialTheme.typography.bodySmall,
            color = when {
                row.goalDiff > 0 -> TurfEmerald
                row.goalDiff < 0 -> LiveCrimson
                else -> AmberGold
            },
            modifier = Modifier.width(32.dp),
            textAlign = TextAlign.Center
        )
        Text(
            text = "${row.points}",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = if (row.isLivePlaying) TurfEmerald else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.width(32.dp),
            textAlign = TextAlign.End
        )
        IconButton(
            onClick = onToggleFavorite,
            modifier = Modifier
                .size(28.dp)
                .testTag("standing_fav_${row.teamId}")
        ) {
            Icon(
                imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                contentDescription = if (isFavorite) "Quitar ${row.shortName} de favoritos" else "Seguir a ${row.shortName}",
                tint = if (isFavorite) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun FormBadgePill(resultChar: Char) {
    val bg = when (resultChar) {
        'V' -> TurfEmerald.copy(alpha = 0.22f)
        'E' -> AmberGold.copy(alpha = 0.22f)
        else -> LiveCrimson.copy(alpha = 0.22f)
    }
    val fg = when (resultChar) {
        'V' -> TurfEmerald
        'E' -> AmberGold
        else -> LiveCrimson
    }
    Box(
        modifier = Modifier
            .size(14.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = resultChar.toString(),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 8.5.sp,
                fontWeight = FontWeight.ExtraBold,
                lineHeight = 9.sp
            ),
            color = fg,
            textAlign = TextAlign.Center
        )
    }
}
