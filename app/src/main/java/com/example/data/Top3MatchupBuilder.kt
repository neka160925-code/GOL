package com.example.data

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Selecciona los 3 jugadores más determinantes por equipo y calcula los
 * enfrentamientos cara a cara con métricas específicas por deporte y una línea base
 * estadística frente a la debilidad defensiva del rival.
 */
object Top3MatchupBuilder {

    fun buildPairs(match: FootballMatch): List<Top3PlayerPair> {
        val homePool = match.homePlayers.ifEmpty { match.featuredPlayers.filter { it.isHome } }
        val awayPool = match.awayPlayers.ifEmpty { match.featuredPlayers.filter { !it.isHome } }
        if (homePool.isEmpty() || awayPool.isEmpty()) return emptyList()

        val homeUnavailable = match.homeInjuries
            .filter { it.status == PlayerInjuryStatus.OUT || it.status == PlayerInjuryStatus.SUSPENDED }
            .map { it.athleteId }
            .toSet()
        val awayUnavailable = match.awayInjuries
            .filter { it.status == PlayerInjuryStatus.OUT || it.status == PlayerInjuryStatus.SUSPENDED }
            .map { it.athleteId }
            .toSet()

        val topHome = selectTop3(homePool, homeUnavailable, match.sport)
        val topAway = selectTop3(awayPool, awayUnavailable, match.sport)
        val count = minOf(topHome.size, topAway.size, 3)
        if (count <= 0) return emptyList()

        return (0 until count).map { idx ->
            val hp = topHome[idx]
            val ap = topAway[idx]
            Top3PlayerPair(
                duelIndex = idx,
                homePlayer = hp,
                awayPlayer = ap,
                baselineInsight = computeBaselineDuelInsight(match, idx, hp, ap)
            )
        }
    }

    private fun selectTop3(
        pool: List<FeaturedPlayerSummary>,
        unavailableIds: Set<String>,
        sport: SportMode
    ): List<FeaturedPlayerSummary> {
        val scored = pool.sortedByDescending { p ->
            val availabilityPenalty = if (p.id in unavailableIds) -500.0 else 0.0
            val posBonus = if (sport == SportMode.AMERICAN_FOOTBALL) {
                when (p.americanPosGroup()) {
                    AmericanFootballPosGroup.QB -> 22.0
                    AmericanFootballPosGroup.SKILL_OFFENSE -> 16.0
                    AmericanFootballPosGroup.DEFENSE -> 6.0
                    AmericanFootballPosGroup.SPECIAL_OTHER -> -12.0
                }
            } else {
                val upPos = p.position.trim().uppercase()
                val recentAttack = p.recentMatches.take(5).sumOf { it.goals * 4 + it.assists * 3 + it.shotsOnTarget }
                when {
                    upPos in setOf("POR", "GK", "G") -> -8.0
                    upPos in setOf("DEL", "FW", "ST", "CF", "LW", "RW", "ATA") -> 14.0
                    upPos in setOf("MED", "MID", "MC", "CAM", "CDM", "LM", "RM") -> 9.0
                    else -> 2.0
                } + recentAttack * 0.8
            }
            p.impactRankScore + posBonus + availabilityPenalty
        }
        return scored.distinctBy { it.id.ifBlank { it.name } }.take(3)
    }

    fun computeBaselineDuelInsight(
        match: FootballMatch,
        duelIndex: Int,
        home: FeaturedPlayerSummary,
        away: FeaturedPlayerSummary
    ): Top3DuelAiInsight {
        val homeAttackScore = playerFormThreatScore(home, match.sport)
        val awayAttackScore = playerFormThreatScore(away, match.sport)

        // Rival defensive weakness boosts the attacker facing them
        val awayDefWeakness = defensiveWeaknessFactor(
            standing = match.awayStanding,
            recentForm = match.awayRecentForm,
            sport = match.sport
        )
        val homeDefWeakness = defensiveWeaknessFactor(
            standing = match.homeStanding,
            recentForm = match.homeRecentForm,
            sport = match.sport
        )

        val homeComposite = homeAttackScore * (1.0 + awayDefWeakness * 0.25)
        val awayComposite = awayAttackScore * (1.0 + homeDefWeakness * 0.25)
        val total = (homeComposite + awayComposite).coerceAtLeast(1.0)
        val homePct = ((homeComposite / total) * 100.0).roundToInt().coerceIn(28, 72)
        val awayPct = 100 - homePct

        val winningSide = when {
            homePct >= 53 -> "HOME"
            awayPct >= 53 -> "AWAY"
            else -> "EVEN"
        }
        val favName = when (winningSide) {
            "HOME" -> home.shortName
            "AWAY" -> away.shortName
            else -> "Duelo parejo"
        }
        val maxPct = maxOf(homePct, awayPct)
        val badge = if (match.sport == SportMode.AMERICAN_FOOTBALL) {
            when (winningSide) {
                "EVEN" -> "Duelo parejo (50% / 50%)"
                else -> "Mayor prob. superar línea ($maxPct% • $favName)"
            }
        } else {
            when (winningSide) {
                "EVEN" -> "Impacto equilibrado (50% / 50%)"
                else -> "Mayor prob. de anotar/generar ($maxPct% • $favName)"
            }
        }

        val rationale = buildBaselineRationale(match, home, away, homePct, awayPct)

        return Top3DuelAiInsight(
            duelIndex = duelIndex,
            homePlayerId = home.id,
            awayPlayerId = away.id,
            homeImpactProb = homePct,
            awayImpactProb = awayPct,
            standoutBadge = badge,
            winningSide = winningSide,
            rationale = rationale
        )
    }

    private fun playerFormThreatScore(player: FeaturedPlayerSummary, sport: SportMode): Double {
        val r5 = player.recentMatches.take(5)
        val games = maxOf(r5.size, player.seasonAppearances, 1).toDouble()
        if (sport == SportMode.AMERICAN_FOOTBALL) {
            return when (player.americanPosGroup()) {
                AmericanFootballPosGroup.QB -> {
                    val passYds = if (r5.isNotEmpty()) r5.sumOf { it.passingYards } else player.seasonPassingYards
                    val passTd = if (r5.isNotEmpty()) r5.sumOf { it.passingTouchdowns } else player.seasonPassingTouchdowns
                    val ints = if (r5.isNotEmpty()) r5.sumOf { it.interceptions } else player.seasonInterceptions
                    (passYds / games) * 0.14 + (passTd / games) * 10.0 - (ints / games) * 4.0 + 18.0
                }
                AmericanFootballPosGroup.SKILL_OFFENSE -> {
                    val rush = if (r5.isNotEmpty()) r5.sumOf { it.rushingYards } else player.seasonRushingYards
                    val rec = if (r5.isNotEmpty()) r5.sumOf { it.receivingYards } else player.seasonReceivingYards
                    val tds = if (r5.isNotEmpty()) r5.sumOf { it.touchdowns } else player.seasonTouchdowns
                    val vol = if (r5.isNotEmpty()) r5.sumOf { it.rushingAttempts + it.targets + it.receptions }
                    else (player.seasonRushingAttempts + player.seasonTargets + player.seasonReceptions)
                    ((rush + rec) / games) * 0.28 + (tds / games) * 12.0 + (vol / games) * 1.1 + 14.0
                }
                AmericanFootballPosGroup.DEFENSE -> {
                    val tac = if (r5.isNotEmpty()) r5.sumOf { it.tackles } else player.seasonTackles
                    val sacks = if (r5.isNotEmpty()) r5.sumOf { it.sacks } else player.seasonSacks
                    val ints = if (r5.isNotEmpty()) r5.sumOf { it.interceptions } else player.seasonInterceptions
                    (tac / games) * 2.2 + (sacks / games) * 11.0 + (ints / games) * 13.0 + 12.0
                }
                AmericanFootballPosGroup.SPECIAL_OTHER -> 12.0
            }.coerceAtLeast(8.0)
        }

        val goals = if (r5.isNotEmpty()) r5.sumOf { it.goals } else player.seasonGoals
        val assists = if (r5.isNotEmpty()) r5.sumOf { it.assists } else player.seasonAssists
        val sot = if (r5.isNotEmpty()) r5.sumOf { it.shotsOnTarget } else player.seasonShotsOnTarget
        val avgRating = if (r5.isNotEmpty()) r5.map { it.computedRating }.average() else 6.6
        return ((goals / games) * 26.0 + (assists / games) * 18.0 + (sot / games) * 8.0 + (avgRating - 6.0) * 9.0 + 14.0)
            .coerceAtLeast(8.0)
    }

    private fun defensiveWeaknessFactor(
        standing: StandingRow?,
        recentForm: TeamRecentFormSummary?,
        sport: SportMode
    ): Double {
        val gaPerGame = when {
            recentForm != null && recentForm.matches.isNotEmpty() -> recentForm.avgGoalsConceded
            standing != null && standing.played > 0 -> standing.goalsAgainst.toDouble() / standing.played
            else -> if (sport == SportMode.AMERICAN_FOOTBALL) 22.0 else 1.25
        }
        return if (sport == SportMode.AMERICAN_FOOTBALL) {
            ((gaPerGame - 20.0) / 15.0).coerceIn(-0.35, 0.55)
        } else {
            ((gaPerGame - 1.15) / 1.4).coerceIn(-0.35, 0.55)
        }
    }

    private fun buildBaselineRationale(
        match: FootballMatch,
        home: FeaturedPlayerSummary,
        away: FeaturedPlayerSummary,
        homePct: Int,
        awayPct: Int
    ): String {
        val fav = if (homePct >= awayPct) home else away
        val oppName = if (homePct >= awayPct) match.awayTeam.shortName else match.homeTeam.shortName
        val oppForm = if (homePct >= awayPct) match.awayRecentForm else match.homeRecentForm
        val oppStanding = if (homePct >= awayPct) match.awayStanding else match.homeStanding
        val ga = when {
            oppForm != null && oppForm.matches.isNotEmpty() -> oppForm.avgGoalsConceded
            oppStanding != null && oppStanding.played > 0 ->
                ((oppStanding.goalsAgainst.toDouble() / oppStanding.played) * 10.0).roundToInt() / 10.0
            else -> null
        }
        val unitLabel = if (match.sport == SportMode.AMERICAN_FOOTBALL) "puntos por partido" else "goles por partido"
        val defSnippet = ga?.let { " ante una defensa de $oppName que concede ${fmt1(it)} $unitLabel" }
            ?: " frente al planteamiento defensivo de $oppName"
        return if (abs(homePct - awayPct) <= 4) {
            "Duelo muy equilibrado entre ${home.shortName} y ${away.shortName} según su racha reciente."
        } else {
            "${fav.shortName} parte con ventaja estadística por su volumen reciente$defSnippet."
        }
    }

    // -------------------------------------------------------------------------
    // HELPERS PARA MÉTRICAS DE TARJETAS COMPACTAS
    // -------------------------------------------------------------------------

    data class CompactMetricsDisplay(
        val primaryStatLabel: String,
        val primaryStatValue: String,
        val recentFormLabel: String,
        val secondaryLine: String,
        val volumeLine: String
    )

    fun extractCompactMetrics(player: FeaturedPlayerSummary, sport: SportMode): CompactMetricsDisplay {
        val r5 = player.recentMatches.take(5)
        val recentCount = r5.size
        val denom = when {
            recentCount > 0 -> recentCount.toDouble()
            player.seasonAppearances > 0 -> player.seasonAppearances.toDouble()
            else -> 1.0
        }

        if (sport == SportMode.AMERICAN_FOOTBALL) {
            return when (player.americanPosGroup()) {
                AmericanFootballPosGroup.QB -> {
                    val passYds = if (r5.isNotEmpty()) r5.sumOf { it.passingYards } else player.seasonPassingYards
                    val passTd = if (r5.isNotEmpty()) r5.sumOf { it.passingTouchdowns } else player.seasonPassingTouchdowns
                    val cmp = if (r5.isNotEmpty()) r5.sumOf { it.completions } else player.seasonCompletions
                    val att = if (r5.isNotEmpty()) r5.sumOf { it.passAttempts } else player.seasonPassAttempts
                    val ypg = (passYds / denom).roundToInt()
                    val pct = if (att > 0) ((cmp * 100.0 / att).roundToInt()) else 0
                    val attPg = fmt1(att / denom)
                    CompactMetricsDisplay(
                        primaryStatLabel = "Pase aéreo",
                        primaryStatValue = "$ypg yardas / partido",
                        recentFormLabel = if (recentCount > 0) "Últimos $recentCount juegos" else "Temporada actual",
                        secondaryLine = "Prom. por juego: $ypg Yardas • ${fmt1(passTd / denom)} TDs • $pct% completos",
                        volumeLine = "Volumen: $attPg intentos de pase / partido"
                    )
                }
                AmericanFootballPosGroup.SKILL_OFFENSE -> {
                    val rushYds = if (r5.isNotEmpty()) r5.sumOf { it.rushingYards } else player.seasonRushingYards
                    val recYds = if (r5.isNotEmpty()) r5.sumOf { it.receivingYards } else player.seasonReceivingYards
                    val tds = if (r5.isNotEmpty()) r5.sumOf { it.touchdowns } else player.seasonTouchdowns
                    val carries = if (r5.isNotEmpty()) r5.sumOf { it.rushingAttempts } else player.seasonRushingAttempts
                    val tgts = if (r5.isNotEmpty()) r5.sumOf { it.targets } else player.seasonTargets
                    val recs = if (r5.isNotEmpty()) r5.sumOf { it.receptions } else player.seasonReceptions

                    val isRusherPrimary = rushYds >= recYds && (rushYds > 0 || carries > tgts)
                    val mainAvg = if (isRusherPrimary) (rushYds / denom).roundToInt() else (recYds / denom).roundToInt()
                    val mainLabel = if (isRusherPrimary) "Por tierra" else "Por recepción"
                    val volText = when {
                        isRusherPrimary && carries > 0 -> "Volumen: ${fmt1(carries / denom)} acarreos / partido"
                        tgts > 0 -> "Volumen: ${fmt1(tgts / denom)} pases buscados / partido"
                        recs > 0 -> "Volumen: ${fmt1(recs / denom)} recepciones / partido"
                        carries > 0 -> "Volumen: ${fmt1(carries / denom)} acarreos / partido"
                        else -> "Volumen: Participación activa en ofensiva"
                    }
                    CompactMetricsDisplay(
                        primaryStatLabel = mainLabel,
                        primaryStatValue = "$mainAvg yardas / partido",
                        recentFormLabel = if (recentCount > 0) "Últimos $recentCount juegos" else "Temporada actual",
                        secondaryLine = "Prom. por juego: $mainAvg Yardas • $tds TDs recientes • ${rushYds + recYds} yardas totales",
                        volumeLine = volText
                    )
                }
                AmericanFootballPosGroup.DEFENSE -> {
                    val tackles = if (r5.isNotEmpty()) r5.sumOf { it.tackles } else player.seasonTackles
                    val sacks = if (r5.isNotEmpty()) r5.sumOf { it.sacks } else player.seasonSacks
                    val ints = if (r5.isNotEmpty()) r5.sumOf { it.interceptions } else player.seasonInterceptions
                    val tacPg = fmt1(tackles / denom)
                    CompactMetricsDisplay(
                        primaryStatLabel = "Defensiva",
                        primaryStatValue = "$tacPg tacleadas / partido",
                        recentFormLabel = if (recentCount > 0) "Últimos $recentCount juegos" else "Temporada actual",
                        secondaryLine = "Prom. por juego: $tacPg Tacleadas • ${fmt1(sacks)} Capturas • $ints Intercep.",
                        volumeLine = "Total acumulado: $tackles tacleadas"
                    )
                }
                AmericanFootballPosGroup.SPECIAL_OTHER -> {
                    val tds = if (r5.isNotEmpty()) r5.sumOf { it.touchdowns } else player.seasonTouchdowns
                    val tac = if (r5.isNotEmpty()) r5.sumOf { it.tackles } else player.seasonTackles
                    CompactMetricsDisplay(
                        primaryStatLabel = "Equipos especiales",
                        primaryStatValue = "$tds touchdowns",
                        recentFormLabel = if (recentCount > 0) "Últimos $recentCount juegos" else "Temporada actual",
                        secondaryLine = "$tac tacleadas acumuladas",
                        volumeLine = "Participación en equipos especiales"
                    )
                }
            }
        }

        // Fútbol Soccer
        val isGk = player.position.uppercase() in setOf("POR", "GK", "G")
        val goals = if (r5.isNotEmpty()) r5.sumOf { it.goals } else player.seasonGoals
        val assists = if (r5.isNotEmpty()) r5.sumOf { it.assists } else player.seasonAssists
        val sot = if (r5.isNotEmpty()) r5.sumOf { it.shotsOnTarget } else player.seasonShotsOnTarget
        val saves = if (r5.isNotEmpty()) r5.sumOf { it.saves } else player.seasonSaves
        val avgRating = if (r5.isNotEmpty()) fmt1(r5.map { it.computedRating }.average()) else "—"

        val gPg = fmt1(goals / denom)
        val aPg = fmt1(assists / denom)
        val sotPg = fmt1(sot / denom)
        val formBadge = if (recentCount > 0) {
            "Últimos $recentCount juegos: $goals goles, $assists asist. (★$avgRating)"
        } else {
            "${player.seasonAppearances} partidos • $goals goles, $assists asist."
        }

        return if (isGk) {
            val savesPg = fmt1(saves / denom)
            val gkFormBadge = if (recentCount > 0) {
                "Últimos $recentCount juegos: $saves atajadas (★$avgRating)"
            } else {
                "${player.seasonAppearances} partidos • $saves atajadas"
            }
            CompactMetricsDisplay(
                primaryStatLabel = "Portería",
                primaryStatValue = "$savesPg atajadas / partido",
                recentFormLabel = gkFormBadge,
                secondaryLine = "Prom. por juego: $savesPg Atajadas • ${player.goalkeeperInsideBoxSavePct}% en área",
                volumeLine = "$saves atajadas totales (${if (recentCount > 0) "últimos $recentCount juegos" else "temporada"})"
            )
        } else {
            val highlightVal = if (goals >= assists) "$gPg goles / partido" else "$aPg asistencias / partido"
            val highlightLbl = if (goals >= assists) "Goles promedio" else "Asistencias promedio"
            CompactMetricsDisplay(
                primaryStatLabel = highlightLbl,
                primaryStatValue = highlightVal,
                recentFormLabel = formBadge,
                secondaryLine = "Prom. por juego: $gPg Goles • $aPg Asist. • $sotPg Tiros al arco",
                volumeLine = "$sot tiros al arco (${if (recentCount > 0) "últimos $recentCount juegos" else "temporada"})"
            )
        }
    }

    private fun fmt1(v: Double): String = String.format(Locale.US, "%.1f", v)
}
