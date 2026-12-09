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
        liveStats: List<MatchStatItem>,
        homeRecentForm: TeamRecentFormSummary? = null,
        awayRecentForm: TeamRecentFormSummary? = null
    ): MatchPrediction {
        // 1. Derive base attack and defense rates from standings + multi-competition 5-match form
        val homeAtk = deriveAttackStrength(homeStanding, homeTeam.recordSummary, homeRecentForm, isHome = true)
        val homeDef = deriveDefenseWeakness(homeStanding, homeTeam.recordSummary, homeRecentForm)
        val awayAtk = deriveAttackStrength(awayStanding, awayTeam.recordSummary, awayRecentForm, isHome = false)
        val awayDef = deriveDefenseWeakness(awayStanding, awayTeam.recordSummary, awayRecentForm)

        val homeFormBoost = deriveFormMultiplier(
            form = homeTeam.form.ifBlank { homeStanding?.form.orEmpty() },
            recentForm = homeRecentForm
        )
        val awayFormBoost = deriveFormMultiplier(
            form = awayTeam.form.ifBlank { awayStanding?.form.orEmpty() },
            recentForm = awayRecentForm
        )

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
            val diff = curHome - curAway
            val liveCornersH = liveStats.find { it.key == "wonCorners" }?.homeValue?.toDouble() ?: 5.0
            val liveCornersA = liveStats.find { it.key == "wonCorners" }?.awayValue?.toDouble() ?: 4.0
            val totalCorners = liveCornersH + liveCornersA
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
                isLiveAdjusted = false,
                expandedMarkets = ExpandedMarkets(
                    over05Prob = if (totalGoals >= 1) 100 else 0,
                    over15Prob = if (totalGoals >= 2) 100 else 0,
                    over35Prob = if (totalGoals >= 4) 100 else 0,
                    under25Prob = if (totalGoals <= 2) 100 else 0,
                    htOver05Prob = if (totalGoals >= 1) 100 else 0,
                    htOver15Prob = if (totalGoals >= 2) 100 else 0,
                    htHomeWinProb = hw,
                    htDrawProb = dr,
                    htAwayWinProb = aw,
                    ahHomeMinus05Prob = hw,
                    ahHomeMinus15Prob = if (diff >= 2) 100 else 0,
                    ahHomePlus05Prob = hw + dr,
                    ahHomeDnbProb = if (diff > 0) 100 else if (diff < 0) 0 else 50,
                    ahAwayDnbProb = if (diff < 0) 100 else if (diff > 0) 0 else 50,
                    ahAwayMinus05Prob = aw,
                    ahAwayPlus05Prob = dr + aw,
                    ahAwayMinus15Prob = if (diff <= -2) 100 else 0,
                    expectedHomeCorners = liveCornersH,
                    expectedAwayCorners = liveCornersA,
                    cornersOver85Prob = if (totalCorners > 8.5) 100 else 0,
                    cornersOver95Prob = if (totalCorners > 9.5) 100 else 0,
                    cornersOver105Prob = if (totalCorners > 10.5) 100 else 0
                )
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
        var over05 = 0.0
        var over15 = 0.0
        var over25 = 0.0
        var over35 = 0.0
        var btts = 0.0
        var ahHomeMinus15 = 0.0
        var ahAwayMinus15 = 0.0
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
                val totalG = finalH + finalA
                val diff = finalH - finalA

                when {
                    diff > 0 -> homeWin += p
                    diff == 0 -> draw += p
                    else -> awayWin += p
                }
                if (diff >= 2) ahHomeMinus15 += p
                if (diff <= -2) ahAwayMinus15 += p
                if (totalG >= 1) over05 += p
                if (totalG >= 2) over15 += p
                if (totalG >= 3) over25 += p
                if (totalG >= 4) over35 += p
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

        val over05Pct = (over05 * 100.0).roundToInt().coerceIn(5, 99)
        val over15Pct = (over15 * 100.0).roundToInt().coerceIn(5, 98)
        val over25Pct = (over25 * 100.0).roundToInt().coerceIn(5, 96)
        val over35Pct = (over35 * 100.0).roundToInt().coerceIn(2, 92)
        val under25Pct = (100 - over25Pct).coerceIn(4, 95)
        val bttsPct = (btts * 100.0).roundToInt().coerceIn(5, 95)

        val dnbDenom = (homeWin + awayWin).coerceAtLeast(0.0001)
        val ahHomeDnbPct = ((homeWin / dnbDenom) * 100.0).roundToInt().coerceIn(1, 99)
        val ahAwayDnbPct = (100 - ahHomeDnbPct).coerceIn(1, 99)
        val ahHomeMinus15Pct = ((ahHomeMinus15 / totalProb) * 100.0).roundToInt().coerceIn(1, 95)
        val ahAwayMinus15Pct = ((ahAwayMinus15 / totalProb) * 100.0).roundToInt().coerceIn(1, 95)

        // First Half (1H) Poisson calculation (~44% of full-match xG rate pre-match)
        val htRemFrac = if (status == MatchStatus.LIVE && currentMinute < 45) {
            max(0.04, (45.0 - currentMinute) / 45.0)
        } else if (status == MatchStatus.LIVE) {
            0.0
        } else {
            1.0
        }
        val htLambdaH = if (status == MatchStatus.LIVE && currentMinute >= 45) 0.0 else baseLambdaHome * 0.44 * htRemFrac
        val htLambdaA = if (status == MatchStatus.LIVE && currentMinute >= 45) 0.0 else baseLambdaAway * 0.44 * htRemFrac
        var htHomeWin = 0.0
        var htDraw = 0.0
        var htAwayWin = 0.0
        var htOver05 = 0.0
        var htOver15 = 0.0
        val htBaseH = if (status == MatchStatus.LIVE && currentMinute < 45) curHome else 0
        val htBaseA = if (status == MatchStatus.LIVE && currentMinute < 45) curAway else 0
        for (h1 in 0..4) {
            val ph1 = poissonPmf(h1, htLambdaH)
            for (a1 in 0..4) {
                val p1 = ph1 * poissonPmf(a1, htLambdaA)
                val fh = htBaseH + h1
                val fa = htBaseA + a1
                when {
                    fh > fa -> htHomeWin += p1
                    fh == fa -> htDraw += p1
                    else -> htAwayWin += p1
                }
                if (fh + fa >= 1) htOver05 += p1
                if (fh + fa >= 2) htOver15 += p1
            }
        }
        val htTotal = (htHomeWin + htDraw + htAwayWin).coerceAtLeast(0.0001)
        val htHwPct = ((htHomeWin / htTotal) * 100.0).roundToInt().coerceIn(1, 98)
        val htDrPct = ((htDraw / htTotal) * 100.0).roundToInt().coerceIn(1, 99 - htHwPct)
        val htAwPct = (100 - htHwPct - htDrPct).coerceIn(1, 98)
        val htOver05Pct = if (status == MatchStatus.LIVE && currentMinute >= 45) {
            if (curHome + curAway >= 1) 95 else 50
        } else {
            (htOver05 * 100.0).roundToInt().coerceIn(5, 97)
        }
        val htOver15Pct = if (status == MatchStatus.LIVE && currentMinute >= 45) {
            if (curHome + curAway >= 2) 95 else 25
        } else {
            (htOver15 * 100.0).roundToInt().coerceIn(3, 92)
        }

        // Corners Poisson model based on attacking tempo + live corners
        val curCornersH = if (status == MatchStatus.LIVE) {
            liveStats.find { it.key == "wonCorners" }?.homeValue?.toInt() ?: 0
        } else 0
        val curCornersA = if (status == MatchStatus.LIVE) {
            liveStats.find { it.key == "wonCorners" }?.awayValue?.toInt() ?: 0
        } else 0
        val fullCornersH = (3.4 + baseLambdaHome * 1.15).coerceIn(2.6, 8.2)
        val fullCornersA = (2.9 + baseLambdaAway * 1.10).coerceIn(2.2, 7.6)
        val remCornersLambda = (fullCornersH + fullCornersA) * remainingFraction
        val curCornersTotal = curCornersH + curCornersA
        val expCornersH = ((curCornersH + fullCornersH * remainingFraction) * 10.0).roundToInt() / 10.0
        val expCornersA = ((curCornersA + fullCornersA * remainingFraction) * 10.0).roundToInt() / 10.0

        var cOver85 = 0.0
        var cOver95 = 0.0
        var cOver105 = 0.0
        for (addC in 0..22) {
            val pc = poissonPmf(addC, remCornersLambda)
            val totalC = curCornersTotal + addC
            if (totalC >= 9) cOver85 += pc
            if (totalC >= 10) cOver95 += pc
            if (totalC >= 11) cOver105 += pc
        }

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
            isLiveAdjusted = status == MatchStatus.LIVE,
            expandedMarkets = ExpandedMarkets(
                over05Prob = over05Pct,
                over15Prob = over15Pct,
                over35Prob = over35Pct,
                under25Prob = under25Pct,
                htOver05Prob = htOver05Pct,
                htOver15Prob = htOver15Pct,
                htHomeWinProb = htHwPct,
                htDrawProb = htDrPct,
                htAwayWinProb = htAwPct,
                ahHomeMinus05Prob = hwPct,
                ahHomeMinus15Prob = ahHomeMinus15Pct,
                ahHomePlus05Prob = (hwPct + drPct).coerceIn(1, 99),
                ahHomeDnbProb = ahHomeDnbPct,
                ahAwayDnbProb = ahAwayDnbPct,
                ahAwayMinus05Prob = awPct,
                ahAwayPlus05Prob = (drPct + awPct).coerceIn(1, 99),
                ahAwayMinus15Prob = ahAwayMinus15Pct,
                expectedHomeCorners = expCornersH,
                expectedAwayCorners = expCornersA,
                cornersOver85Prob = (cOver85 * 100.0).roundToInt().coerceIn(4, 98),
                cornersOver95Prob = (cOver95 * 100.0).roundToInt().coerceIn(3, 97),
                cornersOver105Prob = (cOver105 * 100.0).roundToInt().coerceIn(2, 95)
            )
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

    private fun deriveAttackStrength(
        standing: StandingRow?,
        recordSummary: String,
        recentForm: TeamRecentFormSummary?,
        isHome: Boolean
    ): Double {
        val recentAtk = recentForm?.takeIf { it.matches.isNotEmpty() }?.let { rf ->
            (rf.avgGoalsScored / LEAGUE_AVG_GOALS_PER_TEAM).coerceIn(0.52, 2.25)
        }
        if (standing != null && standing.played >= 3) {
            val standingAtk = (standing.goalsForPerGame / LEAGUE_AVG_GOALS_PER_TEAM).coerceIn(0.55, 2.15)
            return if (recentAtk != null) {
                (standingAtk * 0.60 + recentAtk * 0.40).coerceIn(0.55, 2.20)
            } else {
                standingAtk
            }
        }
        val winRate = parseWinRate(recordSummary)
        val recordBase = 0.78 + winRate * 0.65
        val base = if (recentAtk != null) {
            (recentAtk * 0.75 + recordBase * 0.25).coerceIn(0.55, 2.15)
        } else {
            recordBase
        }
        return if (isHome) base * 1.04 else base
    }

    private fun deriveDefenseWeakness(
        standing: StandingRow?,
        recordSummary: String,
        recentForm: TeamRecentFormSummary?
    ): Double {
        val recentDef = recentForm?.takeIf { it.matches.isNotEmpty() }?.let { rf ->
            (rf.avgGoalsConceded / LEAGUE_AVG_GOALS_PER_TEAM).coerceIn(0.45, 2.05)
        }
        if (standing != null && standing.played >= 3) {
            val standingDef = (standing.goalsAgainstPerGame / LEAGUE_AVG_GOALS_PER_TEAM).coerceIn(0.50, 2.00)
            return if (recentDef != null) {
                (standingDef * 0.60 + recentDef * 0.40).coerceIn(0.48, 2.02)
            } else {
                standingDef
            }
        }
        val winRate = parseWinRate(recordSummary)
        val recordDef = (1.28 - winRate * 0.55).coerceIn(0.65, 1.50)
        return if (recentDef != null) {
            (recentDef * 0.75 + recordDef * 0.25).coerceIn(0.50, 1.95)
        } else {
            recordDef
        }
    }

    private fun parseWinRate(recordSummary: String): Double {
        // ESPN record format is usually "W-D-L" or "W-L-T"
        val parts = recordSummary.split("-").mapNotNull { it.trim().toIntOrNull() }
        if (parts.size < 2) return 0.42
        val total = parts.sum().coerceAtLeast(1)
        return parts[0].toDouble() / total.toDouble()
    }

    private fun deriveFormMultiplier(
        form: String,
        recentForm: TeamRecentFormSummary?
    ): Double {
        if (recentForm != null && recentForm.matches.isNotEmpty()) {
            var score = 0.0
            var maxScore = 0.0
            // recentForm.matches is sorted newest-first; index 0 carries highest weight
            recentForm.matches.take(5).forEachIndexed { idx, m ->
                val weight = (1.60 - idx * 0.14).coerceAtLeast(1.0)
                maxScore += 3.0 * weight
                score += when {
                    m.teamGoals > m.opponentGoals -> 3.0 * weight
                    m.teamGoals == m.opponentGoals -> 1.0 * weight
                    else -> 0.0
                }
            }
            if (maxScore > 0.0) {
                val ratio = score / maxScore
                return 0.86 + ratio * 0.28
            }
        }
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
