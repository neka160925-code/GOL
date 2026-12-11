package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.BettingMarketOption
import com.example.data.FootballMatch
import com.example.data.SportMode
import com.example.data.VenueSplitStats
import com.example.data.probabilityFor
import com.example.data.resolveMarketContext
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.LiveCrimson
import com.example.ui.theme.TabularNumFeature
import com.example.ui.theme.TacticalCyan
import com.example.ui.theme.TurfEmerald
import com.example.ui.theme.TurfEmeraldContainer
import java.util.Locale
import kotlin.math.roundToInt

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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ValueBetCalculatorCard(
    match: FootballMatch,
    onAddToParlay: ((BettingMarketOption, Double) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val isAmerican = match.sport == SportMode.AMERICAN_FOOTBALL
    val quickMarkets = remember(match.sport) {
        if (isAmerican) {
            BettingMarketOption.optionsForSport(SportMode.AMERICAN_FOOTBALL)
        } else {
            listOf(
                BettingMarketOption.HOME_WIN,
                BettingMarketOption.DRAW,
                BettingMarketOption.AWAY_WIN,
                BettingMarketOption.DOUBLE_1X,
                BettingMarketOption.DOUBLE_X2,
                BettingMarketOption.DNB_HOME,
                BettingMarketOption.DNB_AWAY,
                BettingMarketOption.OVER_15,
                BettingMarketOption.OVER_25,
                BettingMarketOption.UNDER_25,
                BettingMarketOption.BTTS_YES,
                BettingMarketOption.HT_OVER_05,
                BettingMarketOption.CORNERS_OVER_85,
                BettingMarketOption.CORNERS_OVER_95
            )
        }
    }

    var selectedMarket by remember(match.id) { mutableStateOf(BettingMarketOption.HOME_WIN) }
    val modelProbPct = match.prediction.probabilityFor(selectedMarket).coerceIn(1, 99)
    val p = modelProbPct / 100.0
    val fairOdd = 1.0 / p

    var oddInput by remember(match.id, selectedMarket) {
        mutableStateOf(String.format(Locale.US, "%.2f", fairOdd * 1.06))
    }
    var bankrollInput by remember { mutableStateOf("1000") }
    var kellyMultiplierIdx by remember { mutableIntStateOf(1) } // 0=1/4, 1=1/2, 2=Full
    val kellyMultipliers = listOf(0.25 to "1/4 Kelly", 0.50 to "1/2 Kelly", 1.0 to "Kelly 1x")

    val parsedOdd = oddInput.replace(',', '.').toDoubleOrNull()?.coerceIn(1.01, 100.0) ?: 0.0
    val impliedProbPct = if (parsedOdd > 1.0) ((1.0 / parsedOdd) * 100.0).roundToInt() else 0
    val evPct = if (parsedOdd > 1.0) ((p * parsedOdd - 1.0) * 100.0) else 0.0
    val rawKelly = if (parsedOdd > 1.0) {
        val b = parsedOdd - 1.0
        val q = 1.0 - p
        ((b * p - q) / b).coerceAtLeast(0.0)
    } else 0.0
    val adjustedKellyPct = (rawKelly * kellyMultipliers[kellyMultiplierIdx].first * 100.0).coerceIn(0.0, 10.0)
    val stakeUnits = ((adjustedKellyPct / 1.0).coerceIn(0.0, 10.0) * 10).roundToInt() / 10.0
    val bankroll = bankrollInput.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val suggestedAmount = bankroll * (adjustedKellyPct / 100.0)

    val evColor = when {
        parsedOdd <= 1.0 -> MaterialTheme.colorScheme.onSurfaceVariant
        evPct >= 2.0 -> TurfEmerald
        evPct > -2.0 -> AmberGold
        else -> LiveCrimson
    }
    val evVerdict = when {
        parsedOdd <= 1.0 -> "Ingresa una cuota válida (> 1.01)"
        evPct >= 5.0 -> "EXCELENTE VALOR (+EV)"
        evPct > 0.0 -> "APUESTA CON VALOR (+EV)"
        evPct > -3.0 -> "CUOTA JUSTA / NEUTRA"
        else -> "SIN VALOR (-EV) • RIESGO ALTO"
    }

    var addedBanner by remember(match.id, selectedMarket) { mutableStateOf(false) }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("value_bet_calculator_card"),
        shape = MaterialTheme.shapes.large,
        color = CarbonSurface,
        border = BorderStroke(1.dp, TurfEmerald.copy(alpha = 0.50f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Calculate,
                    contentDescription = null,
                    tint = AmberGold,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Calculadora de Valor (+EV) y Kelly",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (isAmerican) {
                            "Compara la cuota contra el modelo cuantitativo NFL/NCAA"
                        } else {
                            "Compara la cuota de tu casa de apuestas contra Poisson"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                quickMarkets.forEach { market ->
                    val selected = selectedMarket == market
                    FilterChip(
                        selected = selected,
                        onClick = {
                            selectedMarket = market
                            addedBanner = false
                        },
                        label = {
                            Text(
                                text = "${market.shortLabel} (${match.prediction.probabilityFor(market)}%)",
                                style = MaterialTheme.typography.labelSmall
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AmberGold.copy(alpha = 0.22f),
                            selectedLabelColor = AmberGold,
                            containerColor = CarbonElevated,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = oddInput,
                    onValueChange = {
                        oddInput = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }
                        addedBanner = false
                    },
                    label = { Text("Cuota decimal") },
                    placeholder = { Text("2.10") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = CarbonElevated,
                        unfocusedContainerColor = CarbonElevated,
                        focusedBorderColor = AmberGold,
                        unfocusedBorderColor = BorderSubtle
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ev_odd_input")
                )
                OutlinedTextField(
                    value = bankrollInput,
                    onValueChange = { bankrollInput = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                    label = { Text("Bankroll ref.") },
                    placeholder = { Text("1000") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = CarbonElevated,
                        unfocusedContainerColor = CarbonElevated,
                        focusedBorderColor = TacticalCyan,
                        unfocusedBorderColor = BorderSubtle
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ev_bankroll_input")
                )
            }

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                kellyMultipliers.forEachIndexed { idx, (_, title) ->
                    FilterChip(
                        selected = kellyMultiplierIdx == idx,
                        onClick = { kellyMultiplierIdx = idx },
                        label = { Text(title, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = TurfEmeraldContainer,
                            selectedLabelColor = TurfEmerald,
                            containerColor = CarbonElevated,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = evColor.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, evColor.copy(alpha = 0.55f))
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = evVerdict,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = evColor
                        )
                        Text(
                            text = String.format(Locale.US, "%+.1f%% EV", evPct),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = evColor
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        MetricPill(
                            label = "Prob. Modelo",
                            value = "$modelProbPct%",
                            accent = TurfEmerald,
                            modifier = Modifier.weight(1f)
                        )
                        MetricPill(
                            label = "Prob. Cuota",
                            value = "$impliedProbPct%",
                            accent = TacticalCyan,
                            modifier = Modifier.weight(1f)
                        )
                        MetricPill(
                            label = "Cuota Justa",
                            value = String.format(Locale.US, "%.2f", fairOdd),
                            accent = AmberGold,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        MetricPill(
                            label = "Kelly Sugerido",
                            value = "${String.format(Locale.US, "%.1f", adjustedKellyPct)}%",
                            accent = evColor,
                            modifier = Modifier.weight(1f)
                        )
                        MetricPill(
                            label = "Stake (1-10)",
                            value = if (evPct > 0.0) "$stakeUnits / 10" else "0 / 10",
                            accent = evColor,
                            modifier = Modifier.weight(1f)
                        )
                        if (bankroll > 0) {
                            MetricPill(
                                label = "Monto Ref.",
                                value = "$${String.format(Locale.US, "%.0f", suggestedAmount)}",
                                accent = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            if (onAddToParlay != null && parsedOdd > 1.0) {
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        onAddToParlay(selectedMarket, parsedOdd)
                        addedBanner = true
                    },
                    border = BorderStroke(1.dp, TurfEmerald.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TurfEmerald),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_pick_to_parlay_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.AddCircleOutline,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (addedBanner) {
                            "Agregado a Combinada (${selectedMarket.shortLabel} @${String.format(Locale.US, "%.2f", parsedOdd)})"
                        } else {
                            "Agregar a Combinada (@${String.format(Locale.US, "%.2f", parsedOdd)})"
                        },
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }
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
