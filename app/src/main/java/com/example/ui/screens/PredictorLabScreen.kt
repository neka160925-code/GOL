package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.LeagueCategory
import com.example.data.SportMode
import com.example.data.StandingRow
import com.example.data.SupportedLeagues
import com.example.data.resolveMarketContext
import com.example.ui.components.AiAnalysisShimmerSkeleton
import com.example.ui.components.AiPredictionSection
import com.example.ui.components.ExpandedMarketsCard
import com.example.ui.components.HomeAwayMarketTrendsSection
import com.example.ui.components.TeamCrest
import com.example.ui.components.ValueBetCalculatorCard
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.PitchObsidian
import com.example.ui.theme.TacticalCyan
import com.example.ui.theme.TurfEmerald
import com.example.ui.theme.TurfEmeraldContainer
import com.example.ui.theme.cyberPitchBorderBrush
import com.example.viewmodel.PredictorLabUiState

@Composable
fun PredictorLabScreen(
    uiState: PredictorLabUiState,
    onSelectLeagueCategory: (LeagueCategory) -> Unit = {},
    onSelectLeague: (String) -> Unit,
    onSelectHomeTeam: (StandingRow) -> Unit,
    onSelectAwayTeam: (StandingRow) -> Unit,
    onSwapTeams: () -> Unit,
    onAnalyzeWithAi: () -> Unit,
    onOpenAccuracyHistory: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Hero Banner with generated stadium visual asset
        item(key = "predictor_hero_banner", contentType = "predictor_hero_banner") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(204.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_stadium_hero_1796249770597),
                    contentDescription = "Estadio táctico iluminado de noche",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    PitchObsidian.copy(alpha = 0.35f),
                                    PitchObsidian.copy(alpha = 0.72f),
                                    PitchObsidian
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = TurfEmeraldContainer,
                        border = BorderStroke(1.dp, TurfEmerald.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = "SIMULADOR & PREDICTOR IA",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = TurfEmerald,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Comparador Táctico",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White
                    )
                    Text(
                        text = "Enfrenta cualquier par de clubes con datos reales de su liga.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Quick link to Accuracy History (Poisson vs AI)
        item(key = "predictor_accuracy_banner", contentType = "predictor_accuracy_banner") {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onOpenAccuracyHistory)
                    .testTag("predictor_accuracy_banner"),
                shape = RoundedCornerShape(14.dp),
                color = CarbonSurface,
                border = BorderStroke(1.dp, TacticalCyan.copy(alpha = 0.58f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.FactCheck,
                            contentDescription = null,
                            tint = TacticalCyan,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Historial de Aciertos (Poisson vs. IA)",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Revisa el % real de efectividad de tus pronósticos",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = TacticalCyan
                    )
                }
            }
        }

        // League Category Selector (Soccer only)
        if (uiState.selectedSport == SportMode.SOCCER) {
            item(key = "predictor_category_selector", contentType = "predictor_category_selector") {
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
                            )
                        )
                    }
                }
            }
        }

        // League Selector
        item(key = "predictor_league_selector", contentType = "predictor_league_selector") {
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
                        onClick = { onSelectLeague(league.slug) },
                        label = { Text(league.shortName, style = MaterialTheme.typography.labelLarge) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = TurfEmeraldContainer,
                            selectedLabelColor = TurfEmerald,
                            containerColor = CarbonSurface,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier.testTag("predictor_league_${league.slug}")
                    )
                }
            }
        }

        if (uiState.isLoadingTeams) {
            item(key = "predictor_loading_teams", contentType = "predictor_loading_teams") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    shape = MaterialTheme.shapes.large,
                    color = CarbonSurface,
                    border = BorderStroke(1.dp, cyberPitchBorderBrush(0.45f))
                ) {
                    AiAnalysisShimmerSkeleton(
                        accentColor = TurfEmerald,
                        statusLabel = "Cargando clubes y tabla de posiciones...",
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else if (uiState.teams.isEmpty()) {
            item(key = "predictor_empty_teams", contentType = "predictor_empty_teams") {
                Text(
                    text = uiState.errorMessage ?: "Selecciona una liga para comparar equipos.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        } else {
            // Team Pickers Card
            item(key = "predictor_team_pickers", contentType = "predictor_team_pickers") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    shape = MaterialTheme.shapes.large,
                    color = CarbonSurface,
                    border = BorderStroke(1.dp, cyberPitchBorderBrush(0.55f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TeamSelectorBox(
                            label = "LOCAL",
                            selected = uiState.homeTeam,
                            allTeams = uiState.teams,
                            accent = TurfEmerald,
                            onSelect = onSelectHomeTeam,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("predictor_home_picker")
                        )

                        IconButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSwapTeams()
                            },
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("predictor_swap_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.SwapHoriz,
                                contentDescription = "Intercambiar Local y Visitante",
                                tint = MaterialTheme.colorScheme.tertiary
                            )
                        }

                        TeamSelectorBox(
                            label = "VISITANTE",
                            selected = uiState.awayTeam,
                            allTeams = uiState.teams,
                            accent = TacticalCyan,
                            onSelect = onSelectAwayTeam,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("predictor_away_picker")
                        )
                    }
                }
            }

            uiState.simulatedMatch?.let { simMatch ->
                item(key = "sim_poisson_card", contentType = "sim_poisson_card") {
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        PoissonPredictionCard(match = simMatch)
                    }
                }
                item(key = "sim_expanded_markets", contentType = "sim_expanded_markets") {
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        ExpandedMarketsCard(match = simMatch)
                    }
                }
                item(key = "sim_value_bet", contentType = "sim_value_bet") {
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        ValueBetCalculatorCard(match = simMatch)
                    }
                }
                item(key = "sim_home_away_trends", contentType = "sim_home_away_trends") {
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        HomeAwayMarketTrendsSection(match = simMatch)
                    }
                }
                item(key = "sim_season_comparison", contentType = "sim_season_comparison") {
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        SeasonComparisonSection(match = simMatch)
                    }
                }
                item(key = "sim_recent_goals", contentType = "sim_recent_goals") {
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        RecentGoalsHistorySection(match = simMatch)
                    }
                }
                item(key = "sim_ai_prediction", contentType = "sim_ai_prediction") {
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        AiPredictionSection(
                            aiState = uiState.aiState,
                            onAnalyzeClick = onAnalyzeWithAi,
                            isAmericanFootball = simMatch.sport == SportMode.AMERICAN_FOOTBALL,
                            homeTeamShortName = simMatch.homeTeam.shortName,
                            awayTeamShortName = simMatch.awayTeam.shortName,
                            marketContext = simMatch.resolveMarketContext()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TeamSelectorBox(
    label: String,
    selected: StandingRow?,
    allTeams: List<StandingRow>,
    accent: Color,
    onSelect: (StandingRow) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable { expanded = true },
            shape = RoundedCornerShape(14.dp),
            color = CarbonElevated,
            border = BorderStroke(1.dp, accent.copy(alpha = 0.62f))
        ) {
            Column(
                modifier = Modifier.padding(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = accent
                )
                Spacer(Modifier.height(6.dp))
                TeamCrest(
                    logoUrl = selected?.logoUrl.orEmpty(),
                    abbreviation = selected?.shortName?.take(3).orEmpty(),
                    size = 38.dp,
                    accentColor = accent
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = selected?.shortName ?: "Elegir",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(Modifier.width(2.dp))
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                }
                selected?.let {
                    Text(
                        text = "#${it.rank} • ${it.points} pts",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier
                .background(CarbonElevated)
                .heightIn(max = 360.dp)
        ) {
            allTeams.forEach { team ->
                DropdownMenuItem(
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "#${team.rank}",
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                modifier = Modifier.width(28.dp)
                            )
                            Text(
                                text = team.shortName,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    },
                    onClick = {
                        expanded = false
                        onSelect(team)
                    }
                )
            }
        }
    }
}
