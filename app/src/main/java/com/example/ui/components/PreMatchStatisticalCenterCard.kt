package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.FootballMatch
import com.example.data.SportMode
import com.example.data.TeamRecentFormSummary
import com.example.data.VenueSplitStats
import com.example.data.formatVenueWithOwnership
import com.example.data.resolveMarketContext
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.LiveCrimson
import com.example.ui.theme.PitchObsidian
import com.example.ui.theme.TabularNumFeature
import com.example.ui.theme.TacticalCyan
import com.example.ui.theme.TurfEmerald
import com.example.ui.theme.TurfEmeraldContainer
import com.example.ui.theme.cyberPitchBorderBrush
import com.example.viewmodel.PreMatchScenariosUiState
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun PreMatchStatisticalCenterCard(
    match: FootballMatch,
    scenariosState: PreMatchScenariosUiState,
    onGenerateScenarios: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isAmerican = match.sport == SportMode.AMERICAN_FOOTBALL
    val marketOdds = match.marketOdds
    val homeForm = match.homeRecentForm
    val awayForm = match.awayRecentForm

    val over25Rate = remember(homeForm, awayForm, match.prediction.over25Prob) {
        when {
            homeForm != null && awayForm != null && homeForm.matches.isNotEmpty() && awayForm.matches.isNotEmpty() ->
                ((homeForm.over25RatePct + awayForm.over25RatePct) / 2.0).roundToInt().coerceIn(0, 100)
            homeForm != null && homeForm.matches.isNotEmpty() -> homeForm.over25RatePct
            awayForm != null && awayForm.matches.isNotEmpty() -> awayForm.over25RatePct
            else -> match.prediction.over25Prob
        }
    }

    val bttsRate = remember(homeForm, awayForm, match.prediction.bttsProb) {
        when {
            homeForm != null && awayForm != null && homeForm.matches.isNotEmpty() && awayForm.matches.isNotEmpty() ->
                ((homeForm.bttsRatePct + awayForm.bttsRatePct) / 2.0).roundToInt().coerceIn(0, 100)
            homeForm != null && homeForm.matches.isNotEmpty() -> homeForm.bttsRatePct
            awayForm != null && awayForm.matches.isNotEmpty() -> awayForm.bttsRatePct
            else -> match.prediction.bttsProb
        }
    }

    val homeGoalsAvg = remember(homeForm, match.homeStanding, match.prediction.expectedHomeGoals) {
        homeForm?.homeSplit?.takeIf { it.matchCount >= 2 }?.avgGoalsFor
            ?: homeForm?.takeIf { it.matches.isNotEmpty() }?.avgGoalsScored
            ?: match.homeStanding?.takeIf { it.played > 0 }?.goalsForPerGame
            ?: match.prediction.expectedHomeGoals
    }

    val awayGoalsAvg = remember(awayForm, match.awayStanding, match.prediction.expectedAwayGoals) {
        awayForm?.awaySplit?.takeIf { it.matchCount >= 2 }?.avgGoalsFor
            ?: awayForm?.takeIf { it.matches.isNotEmpty() }?.avgGoalsScored
            ?: match.awayStanding?.takeIf { it.played > 0 }?.goalsForPerGame
            ?: match.prediction.expectedAwayGoals
    }

    val homeConcededAvg = remember(homeForm, match.homeStanding) {
        homeForm?.homeSplit?.takeIf { it.matchCount >= 2 }?.avgGoalsAgainst
            ?: homeForm?.takeIf { it.matches.isNotEmpty() }?.avgGoalsConceded
            ?: match.homeStanding?.takeIf { it.played > 0 }?.goalsAgainstPerGame
    }

    val awayConcededAvg = remember(awayForm, match.awayStanding) {
        awayForm?.awaySplit?.takeIf { it.matchCount >= 2 }?.avgGoalsAgainst
            ?: awayForm?.takeIf { it.matches.isNotEmpty() }?.avgGoalsConceded
            ?: match.awayStanding?.takeIf { it.played > 0 }?.goalsAgainstPerGame
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = CarbonSurface,
        border = BorderStroke(1.dp, cyberPitchBorderBrush(0.68f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("prematch_statistical_center_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Card Header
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
                        imageVector = Icons.Default.BarChart,
                        contentDescription = null,
                        tint = TurfEmerald,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "📊 Centro Estadístico Pre-Partido y Mercado",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (!marketOdds?.providerName.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = TacticalCyan.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, TacticalCyan.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = marketOdds?.providerName.orEmpty(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp
                            ),
                            color = TacticalCyan,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            // Venue / Home-field context reminder
            val venueText = match.formatVenueWithOwnership()
            if (venueText.isNotBlank()) {
                Text(
                    text = venueText,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (match.isNeutralSite) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // 1. ESPN Pickcenter / Odds + Implied Probability Bars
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
                shape = RoundedCornerShape(14.dp),
                color = PitchObsidian.copy(alpha = 0.7f),
                border = BorderStroke(1.dp, BorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val hasRealOdds = mc.hasRealMoneylineOdds
                    val homeProb = mc.homeWinProbPct
                    val drawProb = mc.drawProbPct
                    val awayProb = mc.awayWinProbPct

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (hasRealOdds) {
                                if (isAmerican) "GANADOR DIRECTO (ML) Y MOMIOS" else "GANADOR DIRECTO (1X2) Y MOMIOS"
                            } else {
                                "GANADOR DIRECTO (PROBABILIDAD BASE)"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.5.sp
                            ),
                            color = if (hasRealOdds) TurfEmerald else TacticalCyan
                        )
                        if (isAmerican || mc.hasRealSpreadFromEspn) {
                            Text(
                                text = mc.spreadSummaryPair,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = AmberGold
                            )
                        }
                    }

                    // Implied probability segmented visual bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(CarbonElevated)
                    ) {
                        if (homeProb > 0) {
                            Box(
                                modifier = Modifier
                                    .weight(homeProb.toFloat())
                                    .fillMaxHeight()
                                    .background(TurfEmerald)
                            )
                        }
                        if (drawProb != null && drawProb > 0) {
                            Box(
                                modifier = Modifier
                                    .weight(drawProb.toFloat())
                                    .fillMaxHeight()
                                    .background(AmberGold)
                            )
                        }
                        if (awayProb > 0) {
                            Box(
                                modifier = Modifier
                                    .weight(awayProb.toFloat())
                                    .fillMaxHeight()
                                    .background(TacticalCyan)
                            )
                        }
                    }

                    // 1X2 (or 1-2 for American Football) Reference Chips
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OddsImpliedBox(
                            label = "Local (${match.homeTeam.abbreviation})",
                            oddsText = mc.homeMoneyline.ifBlank { "—" },
                            probPct = homeProb,
                            accent = TurfEmerald,
                            modifier = Modifier.weight(1f)
                        )
                        if (!isAmerican && drawProb != null) {
                            OddsImpliedBox(
                                label = "Empate",
                                oddsText = mc.drawMoneyline.ifBlank { "—" },
                                probPct = drawProb,
                                accent = AmberGold,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        OddsImpliedBox(
                            label = "Visita (${match.awayTeam.abbreviation})",
                            oddsText = mc.awayMoneyline.ifBlank { "—" },
                            probPct = awayProb,
                            accent = TacticalCyan,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Spread / Hándicap Box with opposite signs (-X vs +X) and Spanish explanations
                    if (isAmerican || mc.hasRealSpreadFromEspn) {
                        HorizontalDivider(color = BorderSubtle.copy(alpha = 0.6f))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = CarbonSurface,
                            border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.38f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("prematch_spread_box")
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = if (isAmerican) "Spread / Hándicap" else "Hándicap Asiático / Spread",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = AmberGold
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OddsImpliedBox(
                                        label = "${mc.favoriteAbbr} (Favorito)",
                                        oddsText = mc.favoriteSpreadFormatted,
                                        probPct = mc.favoriteSpreadCoverProbPct,
                                        accent = TurfEmerald,
                                        modifier = Modifier.weight(1f),
                                        subLinePrefix = "Línea "
                                    )
                                    OddsImpliedBox(
                                        label = "${mc.underdogAbbr} (No Fav.)",
                                        oddsText = mc.underdogSpreadFormatted,
                                        probPct = mc.underdogSpreadCoverProbPct,
                                        accent = TacticalCyan,
                                        modifier = Modifier.weight(1f),
                                        subLinePrefix = "Línea "
                                    )
                                }
                                Text(
                                    text = "${mc.favoriteSpreadRuleText}\n${mc.underdogSpreadRuleText}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        lineHeight = 14.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Over/Under Line & Implied Probability Bar
                    val lineFormatted = mc.overUnderLineFormatted
                    val overPct = mc.overProbPct
                    val underPct = mc.underProbPct

                    HorizontalDivider(color = BorderSubtle.copy(alpha = 0.6f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Altas / Bajas (Total $lineFormatted ${mc.unitLabelShort})",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val overOddsTag = mc.overOdds.takeIf { it.isNotBlank() }?.let { "O $it" }.orEmpty()
                        val underOddsTag = mc.underOdds.takeIf { it.isNotBlank() }?.let { "U $it" }.orEmpty()
                        val oddsPair = listOf(overOddsTag, underOddsTag).filter { it.isNotBlank() }.joinToString(" · ")
                        if (oddsPair.isNotBlank()) {
                            Text(
                                text = oddsPair,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = TacticalCyan
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(CarbonElevated)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(overPct.coerceAtLeast(1).toFloat())
                                .fillMaxHeight()
                                .background(TurfEmerald)
                        )
                        Box(
                            modifier = Modifier
                                .weight(underPct.coerceAtLeast(1).toFloat())
                                .fillMaxHeight()
                                .background(TacticalCyan)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${mc.overLabel}: $overPct%",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = TurfEmerald
                        )
                        Text(
                            text = "${mc.underLabel}: $underPct%",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = TacticalCyan
                        )
                    }
                }
            }

            // 2. Key Goal & Performance Market Indicators
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = CarbonElevated.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, BorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (isAmerican) {
                            "INDICADORES DE ANOTACIÓN Y RACHA RECIENTE"
                        } else {
                            "MERCADOS DE GOLES Y RENDIMIENTO RECIENTE"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.5.sp
                        ),
                        color = TacticalCyan
                    )

                    if (!isAmerican) {
                        val homeO25 = homeForm?.takeIf { it.matches.isNotEmpty() }?.over25RatePct
                        val awayO25 = awayForm?.takeIf { it.matches.isNotEmpty() }?.over25RatePct
                        val o25Detail = if (homeO25 != null && awayO25 != null) {
                            "${match.homeTeam.abbreviation} $homeO25% · ${match.awayTeam.abbreviation} $awayO25%"
                        } else {
                            "Tendencia combinada"
                        }
                        GoalIndicatorBar(
                            title = "Más de 2.5 Goles (Over 2.5)",
                            subtitle = o25Detail,
                            percent = over25Rate,
                            accent = TurfEmerald
                        )

                        val homeBtts = homeForm?.takeIf { it.matches.isNotEmpty() }?.bttsRatePct
                        val awayBtts = awayForm?.takeIf { it.matches.isNotEmpty() }?.bttsRatePct
                        val bttsDetail = if (homeBtts != null && awayBtts != null) {
                            "${match.homeTeam.abbreviation} $homeBtts% · ${match.awayTeam.abbreviation} $awayBtts%"
                        } else {
                            "Tendencia combinada"
                        }
                        GoalIndicatorBar(
                            title = "Ambos Equipos Anotan (BTTS)",
                            subtitle = bttsDetail,
                            percent = bttsRate,
                            accent = TacticalCyan
                        )
                    }

                    // Forma Separada: Local en Casa vs. Visitante Fuera
                    val unitLabel = if (isAmerican) "pts/p" else "goles/p"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SplitGoalStatBox(
                            title = "${match.homeTeam.shortName} (En Casa)",
                            split = homeForm?.homeSplit,
                            scored = homeGoalsAvg,
                            conceded = homeConcededAvg,
                            unit = unitLabel,
                            accent = TurfEmerald,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("prematch_home_split_box")
                        )
                        SplitGoalStatBox(
                            title = "${match.awayTeam.shortName} (Fuera)",
                            split = awayForm?.awaySplit,
                            scored = awayGoalsAvg,
                            conceded = awayConcededAvg,
                            unit = unitLabel,
                            accent = TacticalCyan,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("prematch_away_split_box")
                        )
                    }

                    // Last 5 Matches Visual Streak (V-E-D circles)
                    HorizontalDivider(color = BorderSubtle.copy(alpha = 0.6f))
                    Text(
                        text = "RACHA ÚLTIMOS 5 ENCUENTROS",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.4.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    RecentFiveStreakRow(
                        teamName = match.homeTeam.shortName,
                        form = homeForm,
                        fallbackFormString = match.homeTeam.form,
                        accent = TurfEmerald
                    )
                    RecentFiveStreakRow(
                        teamName = match.awayTeam.shortName,
                        form = awayForm,
                        fallbackFormString = match.awayTeam.form,
                        accent = TacticalCyan
                    )
                }
            }

            // 3. Objective 3-Scenario Gemini Reading
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = PitchObsidian.copy(alpha = 0.8f),
                border = BorderStroke(1.dp, TurfEmerald.copy(alpha = 0.42f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = TurfEmerald,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Lectura Objetiva de Escenarios (IA)",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = TurfEmerald
                            )
                        }
                        if (scenariosState is PreMatchScenariosUiState.Success) {
                            IconButton(
                                onClick = onGenerateScenarios,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("refresh_market_scenarios_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Regenerar escenarios estadísticos",
                                    tint = TacticalCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    when (scenariosState) {
                        is PreMatchScenariosUiState.Idle -> {
                            Text(
                                text = "Cruza los momios implícitos, tendencias de goles, localía y bajas confirmadas para resumir los 3 escenarios con mayor sustento estadístico.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = onGenerateScenarios,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = TurfEmerald,
                                    contentColor = PitchObsidian
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("generate_market_scenarios_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Resumir 3 Escenarios con IA",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold)
                                )
                            }
                        }

                        is PreMatchScenariosUiState.Loading -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = TurfEmerald,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Analizando momios implícitos, goles recientes, localía y bajas...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        is PreMatchScenariosUiState.Error -> {
                            Text(
                                text = scenariosState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = LiveCrimson
                            )
                            Button(
                                onClick = onGenerateScenarios,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = TurfEmeraldContainer,
                                    contentColor = TurfEmerald
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("retry_market_scenarios_btn")
                            ) {
                                Text(
                                    text = "Reintentar lectura de escenarios",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                        }

                        is PreMatchScenariosUiState.Success -> {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                scenariosState.scenarios.forEachIndexed { idx, scenario ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = CarbonSurface,
                                        border = BorderStroke(1.dp, BorderSubtle),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(10.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(22.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        when (idx) {
                                                            0 -> TurfEmerald.copy(alpha = 0.22f)
                                                            1 -> TacticalCyan.copy(alpha = 0.22f)
                                                            else -> AmberGold.copy(alpha = 0.22f)
                                                        }
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "${idx + 1}",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                                    color = when (idx) {
                                                        0 -> TurfEmerald
                                                        1 -> TacticalCyan
                                                        else -> AmberGold
                                                    }
                                                )
                                            }
                                            Text(
                                                text = scenario,
                                                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Discrete informative disclaimer
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                            modifier = Modifier
                                .padding(top = 1.dp)
                                .size(13.dp)
                        )
                        Text(
                            text = "Estimaciones estadísticas informativas basadas en datos recientes y probabilidades de mercado; no constituyen asesoría ni garantía de resultado.",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                lineHeight = 14.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OddsImpliedBox(
    label: String,
    oddsText: String,
    probPct: Int,
    accent: Color,
    modifier: Modifier = Modifier,
    subLinePrefix: String = "Momio "
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = CarbonSurface,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.38f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Text(
                text = "$probPct%",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = accent
            )
            Text(
                text = "$subLinePrefix$oddsText",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun GoalIndicatorBar(
    title: String,
    subtitle: String,
    percent: Int,
    accent: Color
) {
    val clamped = percent.coerceIn(0, 100)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "$clamped%",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                color = accent
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(PitchObsidian)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(clamped / 100f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(999.dp))
                    .background(accent)
            )
        }
    }
}

@Composable
private fun SplitGoalStatBox(
    title: String,
    split: VenueSplitStats?,
    scored: Double,
    conceded: Double?,
    unit: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val displayScored = split?.avgGoalsFor ?: scored
    val displayConceded = split?.avgGoalsAgainst ?: conceded
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = PitchObsidian.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, BorderSubtle),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (split != null && split.matchCount > 0) {
                Text(
                    text = "${split.wins}V - ${split.draws}E - ${split.losses}D (${split.matchCount} PJ)",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontFeatureSettings = TabularNumFeature
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
            }
            Text(
                text = "Anota: ${String.format(Locale.US, "%.2f", displayScored)} $unit",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = TabularNumFeature
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
            if (displayConceded != null) {
                Text(
                    text = "Recibe: ${String.format(Locale.US, "%.2f", displayConceded)} $unit",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFeatureSettings = TabularNumFeature
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun RecentFiveStreakRow(
    teamName: String,
    form: TeamRecentFormSummary?,
    fallbackFormString: String,
    accent: Color
) {
    val letters = remember(form, fallbackFormString) {
        val fromMatches = form?.matches?.take(5)?.map { it.vedLetter }.orEmpty()
        if (fromMatches.isNotEmpty()) {
            fromMatches
        } else {
            fallbackFormString.uppercase(Locale.US)
                .filter { it in setOf('W', 'D', 'L', 'V', 'E', 'P') }
                .takeLast(5)
                .map {
                    when (it) {
                        'W', 'V' -> "V"
                        'D', 'E' -> "E"
                        else -> "D"
                    }
                }
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = teamName,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        if (letters.isEmpty()) {
            Text(
                text = "Sin racha reciente",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                letters.forEach { code ->
                    val bgColor = when (code) {
                        "V" -> TurfEmerald
                        "E" -> Color(0xFF78909C)
                        else -> LiveCrimson
                    }
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(bgColor.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = code,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 10.sp
                            ),
                            color = bgColor
                        )
                    }
                }
                if (form != null && form.recentMaxPoints > 0) {
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "${form.recentPointsEarned}/${form.recentMaxPoints} pts",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
