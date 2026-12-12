package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.FootballMatch
import com.example.data.SportMode
import com.example.data.VenueSplitStats
import com.example.data.resolveMarketContext
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.TabularNumFeature
import com.example.ui.theme.TacticalCyan
import com.example.ui.theme.TurfEmerald
import com.example.ui.theme.TurfEmeraldContainer
import java.util.Locale

@Composable
fun ExpandedMarketsCard(
    match: FootballMatch,
    modifier: Modifier = Modifier
) {
    val exp = match.prediction.expandedMarkets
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
    var selectedSection by remember(match.id) { mutableIntStateOf(0) }
    val sections = if (isAmerican) {
        listOf("Puntos O/U", "1.ª Mitad", "Spread", "Proyección")
    } else {
        listOf("Goles O/U", "1.ª Mitad", "Hándicap", "Córners")
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("expanded_markets_card"),
        shape = MaterialTheme.shapes.large,
        color = CarbonSurface,
        border = BorderStroke(1.dp, TacticalCyan.copy(alpha = 0.55f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = Icons.Default.QueryStats,
                        contentDescription = null,
                        tint = TacticalCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isAmerican) "Mercados NFL / NCAA" else "Mercados Ampliados",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (isAmerican || mc.hasRealSpreadFromEspn || mc.hasRealOverUnderFromEspn) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = CarbonElevated
                    ) {
                        val badgeText = if (isAmerican || mc.hasRealSpreadFromEspn) {
                            "${mc.spreadSummaryPair} · Total ${mc.overUnderLineFormatted}"
                        } else {
                            "Total ${mc.overUnderLineFormatted}"
                        }
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberGold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                sections.forEachIndexed { idx, label ->
                    val selected = selectedSection == idx
                    FilterChip(
                        selected = selected,
                        onClick = { selectedSection = idx },
                        label = {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = TacticalCyan.copy(alpha = 0.2f),
                            selectedLabelColor = TacticalCyan,
                            containerColor = CarbonElevated,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("expanded_market_tab_$idx")
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            if (isAmerican) {
                when (selectedSection) {
                    0 -> {
                        MarketProbRow("Línea del Partido: ${mc.overLabel}", mc.overProbPct, TurfEmerald)
                        MarketProbRow("Línea del Partido: ${mc.underLabel}", mc.underProbPct, TacticalCyan)
                        HorizontalDivider(
                            color = BorderSubtle.copy(alpha = 0.6f),
                            modifier = Modifier.padding(vertical = 6.dp)
                        )
                        MarketProbRow("Más de 41.5 Puntos Totales (Alt.)", exp.nflTotalOver415Prob, TurfEmerald)
                        MarketProbRow("Más de 48.5 Puntos Totales (Alt.)", exp.nflTotalOver485Prob, AmberGold)
                        MarketProbRow("Ambos Equipos ≥ 14 Puntos", match.prediction.bttsProb, TurfEmerald)
                    }

                    1 -> {
                        MarketProbRow("Más de 21.5 Puntos en 1.ª Mitad", exp.nflFirstHalfOver215Prob, TurfEmerald)
                        MarketProbRow("Más de 1.5 Touchdowns en 1.ª Mitad", exp.htOver15Prob, TacticalCyan)
                        HorizontalDivider(
                            color = BorderSubtle.copy(alpha = 0.6f),
                            modifier = Modifier.padding(vertical = 6.dp)
                        )
                        MarketProbRow("Lidera al Medio Tiempo: ${match.homeTeam.shortName}", exp.htHomeWinProb, TurfEmerald)
                        MarketProbRow("Empate al Medio Tiempo", exp.htDrawProb, AmberGold)
                        MarketProbRow("Lidera al Medio Tiempo: ${match.awayTeam.shortName}", exp.htAwayWinProb, TacticalCyan)
                    }

                    2 -> {
                        MarketProbRow(
                            "${mc.favoriteName} ${mc.favoriteSpreadFormatted} Pts (Favorito)",
                            mc.favoriteSpreadCoverProbPct,
                            TurfEmerald
                        )
                        MarketProbRow(
                            "${mc.underdogName} ${mc.underdogSpreadFormatted} Pts (No Favorito)",
                            mc.underdogSpreadCoverProbPct,
                            TacticalCyan
                        )
                        Spacer(Modifier.height(6.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = CarbonElevated,
                            border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "${mc.favoriteSpreadRuleText}\n${mc.underdogSpreadRuleText}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                        HorizontalDivider(
                            color = BorderSubtle.copy(alpha = 0.6f),
                            modifier = Modifier.padding(vertical = 6.dp)
                        )
                        MarketProbRow("${match.homeTeam.shortName} Gana Directo (ML)", mc.homeWinProbPct, TurfEmerald)
                        MarketProbRow("${match.awayTeam.shortName} Gana Directo (ML)", mc.awayWinProbPct, TacticalCyan)
                    }

                    else -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MetricPill(
                                label = "Proy. ${match.homeTeam.abbreviation}",
                                value = "${String.format(Locale.US, "%.1f", match.prediction.expectedHomeGoals)} pts",
                                accent = TurfEmerald,
                                modifier = Modifier.weight(1f)
                            )
                            MetricPill(
                                label = "Total Proy.",
                                value = "${String.format(Locale.US, "%.1f", match.prediction.expectedHomeGoals + match.prediction.expectedAwayGoals)} pts",
                                accent = AmberGold,
                                modifier = Modifier.weight(1f)
                            )
                            MetricPill(
                                label = "Proy. ${match.awayTeam.abbreviation}",
                                value = "${String.format(Locale.US, "%.1f", match.prediction.expectedAwayGoals)} pts",
                                accent = TacticalCyan,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        MarketProbRow("Prob. Victoria ${match.homeTeam.shortName} (ML)", mc.homeWinProbPct, TurfEmerald)
                        MarketProbRow("Prob. Victoria ${match.awayTeam.shortName} (ML)", mc.awayWinProbPct, TacticalCyan)
                        MarketProbRow("Posible Prórroga (Empate 60')", match.prediction.drawProb, AmberGold)
                    }
                }
            } else {
                when (selectedSection) {
                    0 -> {
                        if (mc.hasRealOverUnderFromEspn) {
                            MarketProbRow("Línea ESPN: ${mc.overLabel}", mc.overProbPct, TurfEmerald)
                            MarketProbRow("Línea ESPN: ${mc.underLabel}", mc.underProbPct, TacticalCyan)
                            HorizontalDivider(
                                color = BorderSubtle.copy(alpha = 0.6f),
                                modifier = Modifier.padding(vertical = 6.dp)
                            )
                        }
                        MarketProbRow("Más de 0.5 Goles", exp.over05Prob, TurfEmerald)
                        MarketProbRow("Más de 1.5 Goles", exp.over15Prob, TurfEmerald)
                        MarketProbRow("Más de 2.5 Goles", match.prediction.over25Prob, TacticalCyan)
                        MarketProbRow("Menos de 2.5 Goles", exp.under25Prob, AmberGold)
                        MarketProbRow("Más de 3.5 Goles", exp.over35Prob, TacticalCyan)
                        MarketProbRow("Ambos Equipos Marcan (BTTS)", match.prediction.bttsProb, TurfEmerald)
                    }

                    1 -> {
                        MarketProbRow("Gol en 1.ª Mitad (+0.5 1T)", exp.htOver05Prob, TurfEmerald)
                        MarketProbRow("Más de 1.5 Goles en 1.ª Mitad", exp.htOver15Prob, TacticalCyan)
                        HorizontalDivider(
                            color = BorderSubtle.copy(alpha = 0.6f),
                            modifier = Modifier.padding(vertical = 6.dp)
                        )
                        MarketProbRow("Gana 1.ª Mitad: ${match.homeTeam.shortName}", exp.htHomeWinProb, TurfEmerald)
                        MarketProbRow("Empate en 1.ª Mitad (X 1T)", exp.htDrawProb, AmberGold)
                        MarketProbRow("Gana 1.ª Mitad: ${match.awayTeam.shortName}", exp.htAwayWinProb, TacticalCyan)
                    }

                    2 -> {
                        if (mc.hasRealSpreadFromEspn) {
                            MarketProbRow(
                                "${mc.favoriteName} ${mc.favoriteSpreadFormatted} (Favorito)",
                                mc.favoriteSpreadCoverProbPct,
                                TurfEmerald
                            )
                            MarketProbRow(
                                "${mc.underdogName} ${mc.underdogSpreadFormatted} (No Favorito)",
                                mc.underdogSpreadCoverProbPct,
                                TacticalCyan
                            )
                            Spacer(Modifier.height(6.dp))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = CarbonElevated,
                                border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "${mc.favoriteSpreadRuleText}\n${mc.underdogSpreadRuleText}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                            HorizontalDivider(
                                color = BorderSubtle.copy(alpha = 0.6f),
                                modifier = Modifier.padding(vertical = 6.dp)
                            )
                        }
                        MarketProbRow("${match.homeTeam.shortName} Sin Empate (DNB / AH 0)", exp.ahHomeDnbProb, TurfEmerald)
                        MarketProbRow("${match.awayTeam.shortName} Sin Empate (DNB / AH 0)", exp.ahAwayDnbProb, TacticalCyan)
                        HorizontalDivider(
                            color = BorderSubtle.copy(alpha = 0.6f),
                            modifier = Modifier.padding(vertical = 6.dp)
                        )
                        MarketProbRow("${match.homeTeam.shortName} -0.5 (Gana)", exp.ahHomeMinus05Prob, TurfEmerald)
                        MarketProbRow("${match.homeTeam.shortName} -1.5 (Gana por ≥2)", exp.ahHomeMinus15Prob, TurfEmerald)
                        MarketProbRow("${match.homeTeam.shortName} +0.5 (1X)", exp.ahHomePlus05Prob, AmberGold)
                        MarketProbRow("${match.awayTeam.shortName} -1.5 (Gana por ≥2)", exp.ahAwayMinus15Prob, TacticalCyan)
                        MarketProbRow("${match.awayTeam.shortName} +0.5 (X2)", exp.ahAwayPlus05Prob, AmberGold)
                    }

                    else -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MetricPill(
                                label = "Córners ${match.homeTeam.abbreviation}",
                                value = String.format(Locale.US, "%.1f", exp.expectedHomeCorners),
                                accent = TurfEmerald,
                                modifier = Modifier.weight(1f)
                            )
                            MetricPill(
                                label = "Total Esperado",
                                value = String.format(Locale.US, "%.1f", exp.expectedHomeCorners + exp.expectedAwayCorners),
                                accent = AmberGold,
                                modifier = Modifier.weight(1f)
                            )
                            MetricPill(
                                label = "Córners ${match.awayTeam.abbreviation}",
                                value = String.format(Locale.US, "%.1f", exp.expectedAwayCorners),
                                accent = TacticalCyan,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        MarketProbRow("Más de 8.5 Tiros de Esquina", exp.cornersOver85Prob, TurfEmerald)
                        MarketProbRow("Más de 9.5 Tiros de Esquina", exp.cornersOver95Prob, TacticalCyan)
                        MarketProbRow("Más de 10.5 Tiros de Esquina", exp.cornersOver105Prob, AmberGold)
                    }
                }
            }
        }
    }
}

@Composable
private fun MarketProbRow(
    label: String,
    probPct: Int,
    accent: Color
) {
    val fairOdd = if (probPct > 0) 100.0 / probPct.toDouble() else 99.0
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Justa @${String.format(Locale.US, "%.2f", fairOdd)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "$probPct%",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = accent
                )
            }
        }
        Spacer(Modifier.height(3.dp))
        LinearProgressIndicator(
            progress = { (probPct / 100f).coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(999.dp)),
            color = accent,
            trackColor = CarbonElevated
        )
    }
}

@Composable
fun HomeAwayMarketTrendsSection(
    match: FootballMatch,
    modifier: Modifier = Modifier
) {
    val homeSplit = match.homeRecentForm?.homeSplit
    val awaySplit = match.awayRecentForm?.awaySplit
    if (homeSplit == null && awaySplit == null) return

    var showOppositeVenue by remember(match.id) { mutableStateOf(false) }

    val leftSplit = if (showOppositeVenue) match.homeRecentForm?.awaySplit ?: homeSplit else homeSplit
    val rightSplit = if (showOppositeVenue) match.awayRecentForm?.homeSplit ?: awaySplit else awaySplit

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_away_market_trends_section"),
        shape = MaterialTheme.shapes.large,
        color = CarbonSurface,
        border = BorderStroke(1.dp, TacticalCyan.copy(alpha = 0.48f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = Icons.Default.Insights,
                        contentDescription = null,
                        tint = TurfEmerald,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Forma Separada: Local en Casa vs. Visita Fuera",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (!showOppositeVenue) {
                    "${match.homeTeam.shortName} jugando EN SU ESTADIO vs. ${match.awayTeam.shortName} jugando FUERA DE CASA"
                } else {
                    "Condición inversa: ${match.homeTeam.shortName} de visita vs. ${match.awayTeam.shortName} en casa"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !showOppositeVenue,
                    onClick = { showOppositeVenue = false },
                    leadingIcon = {
                        Icon(Icons.Default.Home, contentDescription = null, modifier = Modifier.size(15.dp))
                    },
                    label = { Text("Localía del Partido", style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = TurfEmeraldContainer,
                        selectedLabelColor = TurfEmerald,
                        containerColor = CarbonElevated
                    )
                )
                FilterChip(
                    selected = showOppositeVenue,
                    onClick = { showOppositeVenue = true },
                    label = { Text("Condición Inversa", style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = TacticalCyan.copy(alpha = 0.2f),
                        selectedLabelColor = TacticalCyan,
                        containerColor = CarbonElevated
                    )
                )
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                VenueSplitCard(
                    teamName = match.homeTeam.shortName,
                    venueLabel = if (!showOppositeVenue) "En Casa" else "De Visita",
                    split = leftSplit,
                    accent = TurfEmerald,
                    isAmericanFootball = match.sport == SportMode.AMERICAN_FOOTBALL,
                    modifier = Modifier.weight(1f)
                )
                VenueSplitCard(
                    teamName = match.awayTeam.shortName,
                    venueLabel = if (!showOppositeVenue) "De Visita" else "En Casa",
                    split = rightSplit,
                    accent = TacticalCyan,
                    isAmericanFootball = match.sport == SportMode.AMERICAN_FOOTBALL,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun VenueSplitCard(
    teamName: String,
    venueLabel: String,
    split: VenueSplitStats?,
    accent: Color,
    isAmericanFootball: Boolean = false,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = CarbonElevated,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.48f))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = teamName,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(accent.copy(alpha = 0.16f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = venueLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = accent
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            if (split == null) {
                Text(
                    text = "Sin suficientes partidos en esta condición",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    text = "${split.matchCount} PJ • ${split.wins}V - ${split.draws}E - ${split.losses}D",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = TabularNumFeature
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (isAmericanFootball) {
                        "Prom. PF ${split.avgGoalsFor} | PC ${split.avgGoalsAgainst}"
                    } else {
                        "Prom. GF ${split.avgGoalsFor} | GC ${split.avgGoalsAgainst}"
                    },
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = TabularNumFeature
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                if (isAmericanFootball) {
                    SplitRateBar("Anota ≥20 pts", split.scoredOver05RatePct, accent)
                    SplitRateBar("+41.5 Pts Tot.", split.over15RatePct, accent)
                    SplitRateBar("+44.5 Pts Tot.", split.over25RatePct, AmberGold)
                    SplitRateBar("Ambos ≥14 pts", split.bttsRatePct, TacticalCyan)
                    SplitRateBar("Def. ≤17 pts", split.cleanSheetRatePct, TurfEmerald)
                } else {
                    SplitRateBar("Marca ≥1 gol", split.scoredOver05RatePct, accent)
                    SplitRateBar("Más de 1.5", split.over15RatePct, accent)
                    SplitRateBar("Más de 2.5", split.over25RatePct, AmberGold)
                    SplitRateBar("Ambos Marcan", split.bttsRatePct, TacticalCyan)
                    SplitRateBar("Portería a 0", split.cleanSheetRatePct, TurfEmerald)
                }
            }
        }
    }
}

@Composable
private fun SplitRateBar(label: String, pct: Int, color: Color) {
    Column(modifier = Modifier.padding(vertical = 2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "$pct%",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = color
            )
        }
        LinearProgressIndicator(
            progress = { (pct / 100f).coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(999.dp)),
            color = color,
            trackColor = CarbonSurface
        )
    }
}
