package com.example.data

import java.util.Locale
import kotlin.math.roundToInt

enum class ParlayRiskTier(
    val label: String,
    val subtitle: String,
    val riskBadge: String
) {
    CONSERVATIVE("Conservador", "Selecciones de alta probabilidad", "Riesgo Bajo"),
    BALANCED("Equilibrado", "Balance entre probabilidad y cuota", "Riesgo Medio"),
    MULTI_RESULT("Gana / 1X / X2", "Varios partidos con victoria directa o doble oportunidad", "Multi-Partido"),
    GOALS_CORNERS("Goles y Córners", "Partidos de mayor ritmo ofensivo", "Especial"),
    HIGH_ODDS("Cuota Alta", "Combinada de retorno elevado", "Riesgo Alto")
}

data class SuggestedParlayLeg(
    val match: FootballMatch,
    val market: BettingMarketOption,
    val probPct: Int,
    val estimatedOdd: Double,
    val rationale: String
) {
    fun toParlayLeg(): ParlayLeg = ParlayLeg(
        id = "${match.id}_${market.name}",
        matchId = match.id,
        leagueSlug = match.leagueSlug,
        leagueName = match.leagueName,
        homeName = match.homeTeam.shortName,
        awayName = match.awayTeam.shortName,
        matchTimeDisplay = if (match.localDateDisplay.isNotBlank()) {
            "${match.localDateDisplay} • ${match.localTimeDisplay}"
        } else {
            match.localTimeDisplay
        },
        market = market,
        modelProbPct = probPct.coerceIn(1, 99),
        bookmakerOdd = estimatedOdd.coerceIn(1.01, 100.0)
    )
}

data class SuggestedParlayTicket(
    val id: String,
    val title: String,
    val tier: ParlayRiskTier,
    val summary: String,
    val legs: List<SuggestedParlayLeg>,
    val combinedProbPct: Double,
    val combinedOdd: Double,
    val projectedPayoutFor100: Double
)

object SuggestedParlayGenerator {

    fun generate(matches: List<FootballMatch>): List<SuggestedParlayTicket> {
        val eligible = matches
            .distinctBy { it.id }
            .filter { match ->
                match.status == MatchStatus.PRE ||
                    (match.status == MatchStatus.LIVE && match.currentMinute < 72)
            }
            .sortedWith(
                compareBy<FootballMatch> { if (it.status == MatchStatus.LIVE) 0 else 1 }
                    .thenBy { it.dateEpochMs }
                    .thenBy { it.dateIso }
            )

        if (eligible.size < 2) return emptyList()

        if (eligible.all { it.sport == SportMode.AMERICAN_FOOTBALL }) {
            return generateAmericanFootball(eligible)
        }

        val soccerOnly = eligible.filter { it.sport == SportMode.SOCCER }
        if (soccerOnly.size < 2) {
            val nflOnly = eligible.filter { it.sport == SportMode.AMERICAN_FOOTBALL }
            return if (nflOnly.size >= 2) generateAmericanFootball(nflOnly) else emptyList()
        }

        val tickets = mutableListOf<SuggestedParlayTicket>()

        // 1. Dupla Segura (2 patas de mayor probabilidad >= 64%)
        buildTicket(
            id = "suggested_dupla_segura",
            title = "Dupla Segura del Día",
            tier = ParlayRiskTier.CONSERVATIVE,
            summary = "Las 2 selecciones con mayor probabilidad estadística según Poisson y tablas actuales.",
            candidates = soccerOnly,
            marketsPool = listOf(
                BettingMarketOption.DOUBLE_1X,
                BettingMarketOption.DOUBLE_X2,
                BettingMarketOption.OVER_15,
                BettingMarketOption.DNB_HOME,
                BettingMarketOption.DNB_AWAY
            ),
            targetLegs = 2,
            minProbPct = 62,
            maxProbPct = 95,
            preferHigherProb = true
        )?.let { tickets.add(it) }

        // 2. Conservador 3 patas
        buildTicket(
            id = "suggested_conservador_3",
            title = "Triple Conservador",
            tier = ParlayRiskTier.CONSERVATIVE,
            summary = "Tres partidos distintos priorizando doble oportunidad y líneas seguras de goles.",
            candidates = soccerOnly,
            marketsPool = listOf(
                BettingMarketOption.DOUBLE_1X,
                BettingMarketOption.DOUBLE_X2,
                BettingMarketOption.OVER_15,
                BettingMarketOption.DNB_HOME,
                BettingMarketOption.DNB_AWAY,
                BettingMarketOption.HOME_WIN,
                BettingMarketOption.AWAY_WIN
            ),
            targetLegs = 3,
            minProbPct = 58,
            maxProbPct = 95,
            preferHigherProb = true,
            deprioritizeLegs = tickets.flatMap { it.legs }.map { "${it.match.id}_${it.market.name}" }.toSet()
        )?.let { tickets.add(it) }

        // 3. Equilibrado +EV (3 patas balanceadas 50%..74%)
        buildTicket(
            id = "suggested_equilibrado",
            title = "Combinada Equilibrada",
            tier = ParlayRiskTier.BALANCED,
            summary = "Selecciones directas (1X2, DNB o +2.5) buscando el mejor punto medio entre acierto y cuota.",
            candidates = soccerOnly,
            marketsPool = listOf(
                BettingMarketOption.HOME_WIN,
                BettingMarketOption.AWAY_WIN,
                BettingMarketOption.DNB_HOME,
                BettingMarketOption.DNB_AWAY,
                BettingMarketOption.OVER_25,
                BettingMarketOption.BTTS_YES,
                BettingMarketOption.HT_OVER_05
            ),
            targetLegs = 3,
            minProbPct = 48,
            maxProbPct = 76,
            preferHigherProb = false,
            idealProbCenter = 60
        )?.let { tickets.add(it) }

        // 3b. Multi-Partido Gana / 1X / X2 (hasta 6 partidos distintos combinando victoria directa y doble oportunidad)
        buildMultiResultTicket(
            id = "suggested_multi_gana_doble",
            title = "Multi Gana / 1X / X2",
            summary = "Hasta 6 partidos distintos combinando victorias directas (1 / 2) en favoritos claros y doble oportunidad (1X / X2) en duelos cerrados.",
            candidates = soccerOnly,
            maxLegs = 6,
            allowDirectWin = true
        )?.let { tickets.add(it) }

        // 3c. Multi-Partido Solo Doble Oportunidad 1X / X2 (hasta 7 partidos cubriendo empate)
        buildMultiResultTicket(
            id = "suggested_multi_solo_doble",
            title = "Multi Blindado 1X / X2",
            summary = "Hasta 7 partidos distintos cubriendo el empate únicamente con Doble Oportunidad 1X o X2.",
            candidates = soccerOnly,
            maxLegs = 7,
            allowDirectWin = false
        )?.let { tickets.add(it) }

        // 4. Especial Goles y Córners
        val attackingSorted = soccerOnly.sortedByDescending {
            it.prediction.expectedHomeGoals +
                it.prediction.expectedAwayGoals +
                (it.prediction.expandedMarkets.expectedHomeCorners + it.prediction.expandedMarkets.expectedAwayCorners) * 0.12
        }
        buildTicket(
            id = "suggested_goles_corners",
            title = "Especial Goles y Córners",
            tier = ParlayRiskTier.GOALS_CORNERS,
            summary = "Cruce de equipos con mayor proyección de xG y tiros de esquina en la jornada.",
            candidates = attackingSorted,
            marketsPool = listOf(
                BettingMarketOption.OVER_25,
                BettingMarketOption.BTTS_YES,
                BettingMarketOption.CORNERS_OVER_85,
                BettingMarketOption.CORNERS_OVER_95,
                BettingMarketOption.HT_OVER_05,
                BettingMarketOption.OVER_15
            ),
            targetLegs = 3,
            minProbPct = 46,
            maxProbPct = 88,
            preferHigherProb = true
        )?.let { tickets.add(it) }

        // 5. Cuota Alta (3-4 patas agresivas)
        buildTicket(
            id = "suggested_cuota_alta",
            title = "Parley Cuota Alta",
            tier = ParlayRiskTier.HIGH_ODDS,
            summary = "Combinada de 4 mercados agresivos (hándicaps, +3.5 o victorias directas) para multiplicar retorno.",
            candidates = soccerOnly,
            marketsPool = listOf(
                BettingMarketOption.HOME_WIN,
                BettingMarketOption.AWAY_WIN,
                BettingMarketOption.OVER_25,
                BettingMarketOption.BTTS_YES,
                BettingMarketOption.AH_HOME_MINUS_15,
                BettingMarketOption.AH_AWAY_MINUS_15,
                BettingMarketOption.OVER_35,
                BettingMarketOption.CORNERS_OVER_95
            ),
            targetLegs = if (soccerOnly.size >= 4) 4 else 3,
            minProbPct = 28,
            maxProbPct = 58,
            preferHigherProb = false,
            idealProbCenter = 43
        )?.let { tickets.add(it) }

        return tickets.distinctBy { ticket ->
            ticket.legs.joinToString("|") { "${it.match.id}_${it.market.name}" }
        }
    }

    private fun generateAmericanFootball(eligible: List<FootballMatch>): List<SuggestedParlayTicket> {
        val tickets = mutableListOf<SuggestedParlayTicket>()

        buildTicket(
            id = "nfl_dupla_segura",
            title = "Dupla Segura NFL / NCAA",
            tier = ParlayRiskTier.CONSERVATIVE,
            summary = "Las 2 líneas de mayor probabilidad cubriendo spreads +3.5 o totales conservadores.",
            candidates = eligible,
            marketsPool = listOf(
                BettingMarketOption.NFL_SPREAD_HOME_PLUS_35,
                BettingMarketOption.NFL_SPREAD_AWAY_PLUS_35,
                BettingMarketOption.NFL_TOTAL_OVER_415,
                BettingMarketOption.HOME_WIN,
                BettingMarketOption.AWAY_WIN
            ),
            targetLegs = 2,
            minProbPct = 58,
            maxProbPct = 95,
            preferHigherProb = true
        )?.let { tickets.add(it) }

        buildTicket(
            id = "nfl_conservador_3",
            title = "Triple Conservador NFL",
            tier = ParlayRiskTier.CONSERVATIVE,
            summary = "Tres juegos priorizando cobertura +3.5 puntos y victorias directas sólidas.",
            candidates = eligible,
            marketsPool = listOf(
                BettingMarketOption.NFL_SPREAD_HOME_PLUS_35,
                BettingMarketOption.NFL_SPREAD_AWAY_PLUS_35,
                BettingMarketOption.NFL_TOTAL_OVER_415,
                BettingMarketOption.HOME_WIN,
                BettingMarketOption.AWAY_WIN
            ),
            targetLegs = 3,
            minProbPct = 55,
            maxProbPct = 95,
            preferHigherProb = true,
            deprioritizeLegs = tickets.flatMap { it.legs }.map { "${it.match.id}_${it.market.name}" }.toSet()
        )?.let { tickets.add(it) }

        buildTicket(
            id = "nfl_equilibrado",
            title = "Combinada Equilibrada NFL",
            tier = ParlayRiskTier.BALANCED,
            summary = "Moneyline, Spread -3.5 y líneas de puntos +44.5 / -44.5 con equilibrio entre acierto y cuota.",
            candidates = eligible,
            marketsPool = listOf(
                BettingMarketOption.HOME_WIN,
                BettingMarketOption.AWAY_WIN,
                BettingMarketOption.NFL_SPREAD_HOME_35,
                BettingMarketOption.NFL_SPREAD_AWAY_35,
                BettingMarketOption.NFL_TOTAL_OVER_445,
                BettingMarketOption.NFL_TOTAL_UNDER_445,
                BettingMarketOption.NFL_1H_OVER_215
            ),
            targetLegs = 3,
            minProbPct = 46,
            maxProbPct = 76,
            preferHigherProb = false,
            idealProbCenter = 58
        )?.let { tickets.add(it) }

        buildMultiAmericanTicket(
            id = "nfl_multi_gana_spread",
            title = "Multi Gana / +3.5 Pts",
            summary = "Hasta 6 partidos combinando Moneyline en favoritos y respaldo +3.5 puntos en duelos cerrados.",
            candidates = eligible,
            maxLegs = 6,
            allowMoneyline = true
        )?.let { tickets.add(it) }

        buildMultiAmericanTicket(
            id = "nfl_multi_blindado_spread",
            title = "Multi Blindado +3.5 Pts",
            summary = "Hasta 7 partidos protegidos con hándicap +3.5 puntos a favor.",
            candidates = eligible,
            maxLegs = 7,
            allowMoneyline = false
        )?.let { tickets.add(it) }

        val highScoringSorted = eligible.sortedByDescending {
            it.prediction.expectedHomeGoals + it.prediction.expectedAwayGoals
        }
        buildTicket(
            id = "nfl_especial_puntos",
            title = "Especial Altas de Puntos",
            tier = ParlayRiskTier.GOALS_CORNERS,
            summary = "Duelos con mayor proyección ofensiva en puntos totales y primera mitad.",
            candidates = highScoringSorted,
            marketsPool = listOf(
                BettingMarketOption.NFL_TOTAL_OVER_445,
                BettingMarketOption.NFL_TOTAL_OVER_485,
                BettingMarketOption.NFL_1H_OVER_215,
                BettingMarketOption.NFL_TOTAL_OVER_415
            ),
            targetLegs = 3,
            minProbPct = 44,
            maxProbPct = 88,
            preferHigherProb = true
        )?.let { tickets.add(it) }

        buildTicket(
            id = "nfl_cuota_alta",
            title = "Parley Cuota Alta NFL",
            tier = ParlayRiskTier.HIGH_ODDS,
            summary = "Combinada de spreads -3.5 y altas +48.5 puntos para maximizar el pago.",
            candidates = eligible,
            marketsPool = listOf(
                BettingMarketOption.NFL_SPREAD_HOME_35,
                BettingMarketOption.NFL_SPREAD_AWAY_35,
                BettingMarketOption.NFL_TOTAL_OVER_485,
                BettingMarketOption.HOME_WIN,
                BettingMarketOption.AWAY_WIN
            ),
            targetLegs = if (eligible.size >= 4) 4 else 3,
            minProbPct = 32,
            maxProbPct = 62,
            preferHigherProb = false,
            idealProbCenter = 45
        )?.let { tickets.add(it) }

        return tickets.distinctBy { ticket ->
            ticket.legs.joinToString("|") { "${it.match.id}_${it.market.name}" }
        }
    }

    private fun buildMultiAmericanTicket(
        id: String,
        title: String,
        summary: String,
        candidates: List<FootballMatch>,
        maxLegs: Int,
        allowMoneyline: Boolean
    ): SuggestedParlayTicket? {
        val scored = candidates.mapNotNull { match ->
            val pred = match.prediction
            val bestMl = if (pred.homeWinProb >= pred.awayWinProb) {
                BettingMarketOption.HOME_WIN to pred.homeWinProb
            } else {
                BettingMarketOption.AWAY_WIN to pred.awayWinProb
            }
            val bestPlus35 = if (pred.expandedMarkets.nflSpreadHomePlus35Prob >= pred.expandedMarkets.nflSpreadAwayPlus35Prob) {
                BettingMarketOption.NFL_SPREAD_HOME_PLUS_35 to pred.expandedMarkets.nflSpreadHomePlus35Prob
            } else {
                BettingMarketOption.NFL_SPREAD_AWAY_PLUS_35 to pred.expandedMarkets.nflSpreadAwayPlus35Prob
            }

            val (chosenMarket, chosenProb) = if (allowMoneyline) {
                if (bestMl.second >= 60) bestMl
                else if (bestPlus35.second >= 58) bestPlus35
                else bestMl
            } else {
                if (bestPlus35.second >= 55) bestPlus35 else return@mapNotNull null
            }

            val odd = estimateBookmakerOdd(chosenProb)
            val leg = SuggestedParlayLeg(
                match = match,
                market = chosenMarket,
                probPct = chosenProb,
                estimatedOdd = odd,
                rationale = buildRationale(match, chosenMarket, chosenProb)
            )
            leg to (chosenProb.toDouble() + if (chosenMarket == BettingMarketOption.HOME_WIN || chosenMarket == BettingMarketOption.AWAY_WIN) 3.0 else 0.0)
        }

        val chosenLegs = scored
            .sortedByDescending { it.second }
            .distinctBy { it.first.match.id }
            .take(maxLegs)
            .map { it.first }

        if (chosenLegs.size < 3) return null

        val combinedProb = chosenLegs.fold(1.0) { acc, l -> acc * (l.probPct / 100.0) }
        val combinedOdd = chosenLegs.fold(1.0) { acc, l -> acc * l.estimatedOdd }
        val combinedProbPct = ((combinedProb * 1000.0).roundToInt() / 10.0)
        val roundedOdd = ((combinedOdd * 100.0).roundToInt() / 100.0)
        val payout100 = ((100.0 * roundedOdd * 100.0).roundToInt() / 100.0)

        return SuggestedParlayTicket(
            id = id,
            title = title,
            tier = ParlayRiskTier.MULTI_RESULT,
            summary = summary,
            legs = chosenLegs,
            combinedProbPct = combinedProbPct,
            combinedOdd = roundedOdd,
            projectedPayoutFor100 = payout100
        )
    }

    private fun buildMultiResultTicket(
        id: String,
        title: String,
        summary: String,
        candidates: List<FootballMatch>,
        maxLegs: Int,
        allowDirectWin: Boolean
    ): SuggestedParlayTicket? {
        val scored = candidates.mapNotNull { match ->
            val pred = match.prediction
            val bestDirect = if (pred.homeWinProb >= pred.awayWinProb) {
                BettingMarketOption.HOME_WIN to pred.homeWinProb
            } else {
                BettingMarketOption.AWAY_WIN to pred.awayWinProb
            }
            val bestDouble = if (pred.doubleChance1X >= pred.doubleChanceX2) {
                BettingMarketOption.DOUBLE_1X to pred.doubleChance1X
            } else {
                BettingMarketOption.DOUBLE_X2 to pred.doubleChanceX2
            }

            val (chosenMarket, chosenProb) = if (allowDirectWin) {
                if (bestDirect.second >= 55) {
                    bestDirect
                } else if (bestDouble.second >= 62) {
                    bestDouble
                } else if (bestDirect.second >= 45) {
                    bestDirect
                } else {
                    return@mapNotNull null
                }
            } else {
                if (bestDouble.second >= 60) bestDouble else return@mapNotNull null
            }

            val odd = estimateBookmakerOdd(chosenProb)
            val leg = SuggestedParlayLeg(
                match = match,
                market = chosenMarket,
                probPct = chosenProb,
                estimatedOdd = odd,
                rationale = buildRationale(match, chosenMarket, chosenProb)
            )
            // Prioritize clear favorites / strong double chance picks
            val priority = chosenProb.toDouble() + if (chosenMarket == BettingMarketOption.HOME_WIN || chosenMarket == BettingMarketOption.AWAY_WIN) 4.0 else 0.0
            leg to priority
        }

        val chosenLegs = scored
            .sortedByDescending { it.second }
            .distinctBy { it.first.match.id }
            .take(maxLegs)
            .map { it.first }

        if (chosenLegs.size < 3) return null

        val combinedProb = chosenLegs.fold(1.0) { acc, l -> acc * (l.probPct / 100.0) }
        val combinedOdd = chosenLegs.fold(1.0) { acc, l -> acc * l.estimatedOdd }
        val combinedProbPct = ((combinedProb * 1000.0).roundToInt() / 10.0)
        val roundedOdd = ((combinedOdd * 100.0).roundToInt() / 100.0)
        val payout100 = ((100.0 * roundedOdd * 100.0).roundToInt() / 100.0)

        return SuggestedParlayTicket(
            id = id,
            title = title,
            tier = ParlayRiskTier.MULTI_RESULT,
            summary = summary,
            legs = chosenLegs,
            combinedProbPct = combinedProbPct,
            combinedOdd = roundedOdd,
            projectedPayoutFor100 = payout100
        )
    }

    private fun buildTicket(
        id: String,
        title: String,
        tier: ParlayRiskTier,
        summary: String,
        candidates: List<FootballMatch>,
        marketsPool: List<BettingMarketOption>,
        targetLegs: Int,
        minProbPct: Int,
        maxProbPct: Int,
        preferHigherProb: Boolean,
        idealProbCenter: Int = 65,
        deprioritizeLegs: Set<String> = emptySet()
    ): SuggestedParlayTicket? {
        data class ScoredOption(
            val leg: SuggestedParlayLeg,
            val score: Double
        )

        val optionsPerMatch = candidates.mapNotNull { match ->
            val bestForMatch = marketsPool.mapNotNull { mkt ->
                val prob = match.prediction.probabilityFor(mkt)
                if (prob !in minProbPct..maxProbPct) return@mapNotNull null
                val key = "${match.id}_${mkt.name}"
                val estOdd = estimateBookmakerOdd(prob)
                val baseScore = if (preferHigherProb) {
                    prob.toDouble()
                } else {
                    100.0 - kotlin.math.abs(prob - idealProbCenter) * 1.4
                }
                val penalty = if (key in deprioritizeLegs) 14.0 else 0.0
                ScoredOption(
                    leg = SuggestedParlayLeg(
                        match = match,
                        market = mkt,
                        probPct = prob,
                        estimatedOdd = estOdd,
                        rationale = buildRationale(match, mkt, prob)
                    ),
                    score = baseScore - penalty
                )
            }.maxByOrNull { it.score }

            bestForMatch
        }

        val chosenLegs = optionsPerMatch
            .sortedByDescending { it.score }
            .distinctBy { it.leg.match.id }
            .take(targetLegs)
            .map { it.leg }

        if (chosenLegs.size < 2) return null

        val combinedProb = chosenLegs.fold(1.0) { acc, l -> acc * (l.probPct / 100.0) }
        val combinedOdd = chosenLegs.fold(1.0) { acc, l -> acc * l.estimatedOdd }
        val combinedProbPct = ((combinedProb * 1000.0).roundToInt() / 10.0)
        val roundedOdd = ((combinedOdd * 100.0).roundToInt() / 100.0)
        val payout100 = ((100.0 * roundedOdd * 100.0).roundToInt() / 100.0)

        return SuggestedParlayTicket(
            id = id,
            title = title,
            tier = tier,
            summary = summary,
            legs = chosenLegs,
            combinedProbPct = combinedProbPct,
            combinedOdd = roundedOdd,
            projectedPayoutFor100 = payout100
        )
    }

    private fun estimateBookmakerOdd(probPct: Int): Double {
        val p = probPct.coerceIn(5, 95) / 100.0
        val raw = (1.0 / p) * 0.94
        return ((raw.coerceIn(1.12, 18.0) * 100.0).roundToInt() / 100.0)
    }

    private fun buildRationale(
        match: FootballMatch,
        market: BettingMarketOption,
        probPct: Int
    ): String {
        val expH = String.format(Locale.US, "%.1f", match.prediction.expectedHomeGoals)
        val expA = String.format(Locale.US, "%.1f", match.prediction.expectedAwayGoals)
        if (match.sport == SportMode.AMERICAN_FOOTBALL) {
            val expTotal = String.format(
                Locale.US,
                "%.1f",
                match.prediction.expectedHomeGoals + match.prediction.expectedAwayGoals
            )
            return when (market) {
                BettingMarketOption.NFL_TOTAL_OVER_415,
                BettingMarketOption.NFL_TOTAL_OVER_445,
                BettingMarketOption.NFL_TOTAL_UNDER_445,
                BettingMarketOption.NFL_TOTAL_OVER_485,
                BettingMarketOption.NFL_1H_OVER_215 ->
                    "Total proyectado $expTotal pts ($expH vs $expA) • $probPct%"
                else ->
                    "Proy. $expH - $expA pts • ${match.prediction.confidenceLabel} ($probPct%)"
            }
        }
        val expC = String.format(
            Locale.US,
            "%.1f",
            match.prediction.expandedMarkets.expectedHomeCorners + match.prediction.expandedMarkets.expectedAwayCorners
        )
        return when (market) {
            BettingMarketOption.CORNERS_OVER_85,
            BettingMarketOption.CORNERS_OVER_95 ->
                "Proyección de $expC córners totales ($probPct% Poisson)"
            BettingMarketOption.OVER_15,
            BettingMarketOption.OVER_25,
            BettingMarketOption.OVER_35,
            BettingMarketOption.BTTS_YES,
            BettingMarketOption.HT_OVER_05 ->
                "Ritmo ofensivo xG $expH vs $expA ($probPct% prob.)"
            else ->
                "xG $expH - $expA • ${match.prediction.confidenceLabel} ($probPct%)"
        }
    }
}
