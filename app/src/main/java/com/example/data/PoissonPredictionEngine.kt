package com.example.data

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object PoissonPredictionEngine {

    private const val LEAGUE_AVG_GOALS_PER_TEAM = 1.38
    private const val HOME_ADVANTAGE_FACTOR = 1.12

    fun calculatePrediction(
        homeTeam: TeamSummary,
        awayTeam: TeamSummary,
        homeStanding: StandingRow?,
        awayStanding: StandingRow?,
        status: MatchStatus,
        currentMinute: Int,
        liveStats: List<MatchStatItem>
    ): MatchPrediction {
        // 1. Derive base attack and defense rates from standings or team record
        val homeAtk = deriveAttackStrength(homeStanding, homeTeam.recordSummary, isHome = true)
        val homeDef = deriveDefenseWeakness(homeStanding, homeTeam.recordSummary)
        val awayAtk = deriveAttackStrength(awayStanding, awayTeam.recordSummary, isHome = false)
        val awayDef = deriveDefenseWeakness(awayStanding, awayTeam.recordSummary)

        val homeFormBoost = deriveFormMultiplier(homeTeam.form.ifBlank { homeStanding?.form.orEmpty() })
        val awayFormBoost = deriveFormMultiplier(awayTeam.form.ifBlank { awayStanding?.form.orEmpty() })

        var baseLambdaHome = (homeAtk * awayDef * LEAGUE_AVG_GOALS_PER_TEAM * HOME_ADVANTAGE_FACTOR * homeFormBoost)
            .coerceIn(0.45, 3.60)
        var baseLambdaAway = (awayAtk * homeDef * LEAGUE_AVG_GOALS_PER_TEAM * 0.94 * awayFormBoost)
            .coerceIn(0.35, 3.30)

        val curHome = homeTeam.score ?: 0
        val curAway = awayTeam.score ?: 0

        if (status == MatchStatus.POST) {
            val hw = if (curHome > curAway) 100 else 0
            val dr = if (curHome == curAway) 100 else 0
            val aw = if (curAway > curHome) 100 else 0
            val totalGoals = curHome + curAway
            return MatchPrediction(
                homeWinProb = hw,
                drawProb = dr,
                awayWinProb = aw,
                expectedHomeGoals = curHome.toDouble(),
                expectedAwayGoals = curAway.toDouble(),
                over25Prob = if (totalGoals > 2) 100 else 0,
                bttsProb = if (curHome > 0 && curAway > 0) 100 else 0,
                topScoreline = "$curHome - $curAway",
                topScorelineProb = 100,
                doubleChance1X = hw + dr,
                doubleChanceX2 = dr + aw,
                recommendedMarket = "Finalizado ($curHome-$curAway)",
                confidenceLabel = "Oficial",
                isLiveAdjusted = false
            )
        }

        // If LIVE, adjust remaining expected goals by remaining time & live shot/possession dominance
        val remainingFraction = if (status == MatchStatus.LIVE) {
            max(0.04, (90.0 - currentMinute.coerceIn(0, 88)) / 90.0)
        } else {
            1.0
        }

        if (status == MatchStatus.LIVE && liveStats.isNotEmpty()) {
            val possHome = liveStats.find { it.key == "possessionPct" }?.homeValue ?: 50f
            val possAway = liveStats.find { it.key == "possessionPct" }?.awayValue ?: 50f
            val shotsHome = liveStats.find { it.key == "shotsOnTarget" }?.homeValue ?: 0f
            val shotsAway = liveStats.find { it.key == "shotsOnTarget" }?.awayValue ?: 0f

            val livePressureHome = (0.85 + (possHome / 100.0) * 0.30 + min(shotsHome, 8f) * 0.035).coerceIn(0.75, 1.45)
            val livePressureAway = (0.85 + (possAway / 100.0) * 0.30 + min(shotsAway, 8f) * 0.035).coerceIn(0.75, 1.45)
            baseLambdaHome *= livePressureHome
            baseLambdaAway *= livePressureAway
        }

        val remLambdaHome = baseLambdaHome * remainingFraction
        val remLambdaAway = baseLambdaAway * remainingFraction

        var homeWin = 0.0
        var draw = 0.0
        var awayWin = 0.0
        var over25 = 0.0
        var btts = 0.0
        var bestScore = "1 - 1"
        var bestScoreProb = 0.0

        val maxGoals = 6
        for (addH in 0..maxGoals) {
            val pH = poissonPmf(addH, remLambdaHome)
            for (addA in 0..maxGoals) {
                val pA = poissonPmf(addA, remLambdaAway)
                val p = pH * pA
                val finalH = (if (status == MatchStatus.LIVE) curHome else 0) + addH
                val finalA = (if (status == MatchStatus.LIVE) curAway else 0) + addA

                when {
                    finalH > finalA -> homeWin += p
                    finalH == finalA -> draw += p
                    else -> awayWin += p
                }
                if (finalH + finalA >= 3) over25 += p
                if (finalH > 0 && finalA > 0) btts += p

                if (p > bestScoreProb) {
                    bestScoreProb = p
                    bestScore = "$finalH - $finalA"
                }
            }
        }

        val totalProb = (homeWin + draw + awayWin).coerceAtLeast(0.0001)
        val hwPct = ((homeWin / totalProb) * 100.0).roundToInt().coerceIn(0, 100)
        val drPct = ((draw / totalProb) * 100.0).roundToInt().coerceIn(0, 100 - hwPct)
        val awPct = (100 - hwPct - drPct).coerceIn(0, 100)

        val over25Pct = (over25 * 100.0).roundToInt().coerceIn(5, 96)
        val bttsPct = (btts * 100.0).roundToInt().coerceIn(5, 95)

        val totalExpHome = (if (status == MatchStatus.LIVE) curHome.toDouble() else 0.0) + remLambdaHome
        val totalExpAway = (if (status == MatchStatus.LIVE) curAway.toDouble() else 0.0) + remLambdaAway

        val (recMarket, confidence) = pickBestMarket(
            homeName = homeTeam.shortName,
            awayName = awayTeam.shortName,
            hw = hwPct,
            dr = drPct,
            aw = awPct,
            over25 = over25Pct,
            btts = bttsPct
        )

        return MatchPrediction(
            homeWinProb = hwPct,
            drawProb = drPct,
            awayWinProb = awPct,
            expectedHomeGoals = (totalExpHome * 100).roundToInt() / 100.0,
            expectedAwayGoals = (totalExpAway * 100).roundToInt() / 100.0,
            over25Prob = over25Pct,
            bttsProb = bttsPct,
            topScoreline = bestScore,
            topScorelineProb = (bestScoreProb * 100.0).roundToInt().coerceIn(4, 95),
            doubleChance1X = (hwPct + drPct).coerceIn(1, 99),
            doubleChanceX2 = (drPct + awPct).coerceIn(1, 99),
            recommendedMarket = recMarket,
            confidenceLabel = confidence,
            isLiveAdjusted = status == MatchStatus.LIVE
        )
    }

    private fun pickBestMarket(
        homeName: String,
        awayName: String,
        hw: Int,
        dr: Int,
        aw: Int,
        over25: Int,
        btts: Int
    ): Pair<String, String> {
        return when {
            hw >= 60 -> "Victoria $homeName (1)" to "Alta"
            aw >= 60 -> "Victoria $awayName (2)" to "Alta"
            over25 >= 65 -> "Más de 2.5 Goles" to "Alta"
            hw + dr >= 76 && hw >= aw + 12 -> "Doble Oportunidad 1X ($homeName)" to "Media-Alta"
            aw + dr >= 76 && aw >= hw + 12 -> "Doble Oportunidad X2 ($awayName)" to "Media-Alta"
            btts >= 62 -> "Ambos Equipos Marcan (Sí)" to "Media"
            over25 <= 38 -> "Menos de 2.5 Goles" to "Media"
            hw > aw + 8 -> "1X o Hándicap 0 $homeName" to "Media"
            aw > hw + 8 -> "X2 o Hándicap 0 $awayName" to "Media"
            else -> "Partido Parejo • Doble Oportunidad" to "Moderada"
        }
    }

    private fun deriveAttackStrength(standing: StandingRow?, recordSummary: String, isHome: Boolean): Double {
        if (standing != null && standing.played >= 3) {
            return (standing.goalsForPerGame / LEAGUE_AVG_GOALS_PER_TEAM).coerceIn(0.55, 2.15)
        }
        val winRate = parseWinRate(recordSummary)
        val base = 0.78 + winRate * 0.65
        return if (isHome) base * 1.04 else base
    }

    private fun deriveDefenseWeakness(standing: StandingRow?, recordSummary: String): Double {
        if (standing != null && standing.played >= 3) {
            return (standing.goalsAgainstPerGame / LEAGUE_AVG_GOALS_PER_TEAM).coerceIn(0.50, 2.00)
        }
        val winRate = parseWinRate(recordSummary)
        return (1.28 - winRate * 0.55).coerceIn(0.65, 1.50)
    }

    private fun parseWinRate(recordSummary: String): Double {
        // ESPN record format is usually "W-D-L" or "W-L-T"
        val parts = recordSummary.split("-").mapNotNull { it.trim().toIntOrNull() }
        if (parts.size < 2) return 0.42
        val total = parts.sum().coerceAtLeast(1)
        return parts[0].toDouble() / total.toDouble()
    }

    private fun deriveFormMultiplier(form: String): Double {
        if (form.isBlank()) return 1.0
        val recent = form.takeLast(5).uppercase()
        var score = 0.0
        var maxScore = 0.0
        recent.forEachIndexed { idx, ch ->
            val weight = 1.0 + idx * 0.15
            maxScore += 3.0 * weight
            score += when (ch) {
                'W', 'G', 'V' -> 3.0 * weight
                'D', 'E', 'T' -> 1.0 * weight
                else -> 0.0
            }
        }
        if (maxScore <= 0.0) return 1.0
        val ratio = score / maxScore // 0.0 .. 1.0
        return 0.88 + ratio * 0.24
    }

    private fun poissonPmf(k: Int, lambda: Double): Double {
        if (lambda <= 0.0) return if (k == 0) 1.0 else 0.0
        var fact = 1.0
        for (i in 2..k) fact *= i.toDouble()
        var pow = 1.0
        for (i in 1..k) pow *= lambda
        return exp(-lambda) * pow / fact
    }
}
