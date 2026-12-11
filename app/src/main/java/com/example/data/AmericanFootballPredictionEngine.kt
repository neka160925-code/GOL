package com.example.data

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Quantitative Gaussian / Points-Spread Prediction Engine for NFL & NCAA College Football.
 * Computes Moneyline, Spread (-3.5 / +3.5), Over/Under Totals (41.5, 44.5, 48.5),
 * and 1st-Half projections using real standings points/game, record, recent form, and live boxscore metrics.
 */
object AmericanFootballPredictionEngine {

    private const val NFL_AVG_PPG = 22.8
    private const val HOME_FIELD_ADVANTAGE_PTS = 2.1
    private const val SIGMA_DIFF_FULL = 13.4
    private const val SIGMA_TOTAL_FULL = 13.8

    fun calculatePrediction(
        homeTeam: TeamSummary,
        awayTeam: TeamSummary,
        homeStanding: StandingRow?,
        awayStanding: StandingRow?,
        status: MatchStatus,
        elapsedMinutes: Int, // 0..60 (4 quarters x 15 min)
        liveStats: List<MatchStatItem>,
        situation: GridironSituation? = null,
        marketOdds: MatchMarketOdds? = null
    ): MatchPrediction {
        val curHome = homeTeam.score ?: 0
        val curAway = awayTeam.score ?: 0

        if (status == MatchStatus.POST) {
            val hw = if (curHome > curAway) 100 else 0
            val aw = if (curAway > curHome) 100 else 0
            val dr = if (curHome == curAway) 100 else 0
            val totalPts = curHome + curAway
            val diff = curHome - curAway
            return MatchPrediction(
                homeWinProb = hw,
                drawProb = dr,
                awayWinProb = aw,
                expectedHomeGoals = curHome.toDouble(),
                expectedAwayGoals = curAway.toDouble(),
                over25Prob = if (totalPts > 44.5) 100 else 0,
                bttsProb = if (curHome >= 14 && curAway >= 14) 100 else 0,
                topScoreline = "$curHome - $curAway",
                topScorelineProb = 100,
                doubleChance1X = if (diff >= -3) 100 else 0,
                doubleChanceX2 = if (diff <= 3) 100 else 0,
                recommendedMarket = "Finalizado ($curHome-$curAway)",
                confidenceLabel = "Oficial",
                isLiveAdjusted = false,
                expandedMarkets = ExpandedMarkets(
                    over05Prob = if (totalPts > 38) 100 else 0,
                    over15Prob = if (totalPts > 41.5) 100 else 0,
                    over35Prob = if (totalPts > 48.5) 100 else 0,
                    under25Prob = if (totalPts < 44.5) 100 else 0,
                    nflSpreadHomeMinus35Prob = if (diff >= 4) 100 else 0,
                    nflSpreadAwayMinus35Prob = if (diff <= -4) 100 else 0,
                    nflSpreadHomePlus35Prob = if (diff >= -3) 100 else 0,
                    nflSpreadAwayPlus35Prob = if (diff <= 3) 100 else 0,
                    nflTotalOver415Prob = if (totalPts > 41.5) 100 else 0,
                    nflTotalOver445Prob = if (totalPts > 44.5) 100 else 0,
                    nflTotalUnder445Prob = if (totalPts < 44.5) 100 else 0,
                    nflTotalOver485Prob = if (totalPts > 48.5) 100 else 0,
                    nflFirstHalfOver215Prob = if (totalPts > 42) 100 else 0
                )
            )
        }

        val homeOff = deriveOffensePpg(homeStanding, homeTeam.recordSummary, isHome = true)
        val homeDef = deriveDefenseAllowedPpg(homeStanding, homeTeam.recordSummary)
        val awayOff = deriveOffensePpg(awayStanding, awayTeam.recordSummary, isHome = false)
        val awayDef = deriveDefenseAllowedPpg(awayStanding, awayTeam.recordSummary)

        val homeFormBoost = deriveFormFactor(homeTeam.form.ifBlank { homeStanding?.form.orEmpty() })
        val awayFormBoost = deriveFormFactor(awayTeam.form.ifBlank { awayStanding?.form.orEmpty() })

        var fullHomePts = ((homeOff + awayDef) * 0.5 * homeFormBoost + HOME_FIELD_ADVANTAGE_PTS * 0.5)
            .coerceIn(11.0, 42.0)
        var fullAwayPts = ((awayOff + homeDef) * 0.5 * awayFormBoost - HOME_FIELD_ADVANTAGE_PTS * 0.5)
            .coerceIn(9.0, 40.0)

        if (status == MatchStatus.LIVE && liveStats.isNotEmpty()) {
            val hYds = liveStats.find { it.key == "totalYards" }?.homeValue ?: 0f
            val aYds = liveStats.find { it.key == "totalYards" }?.awayValue ?: 0f
            val hTurnovers = liveStats.find { it.key == "turnovers" }?.homeValue ?: 0f
            val aTurnovers = liveStats.find { it.key == "turnovers" }?.awayValue ?: 0f

            val yardRatio = ((hYds - aYds) / 280.0).coerceIn(-0.18, 0.18)
            val toAdjust = ((aTurnovers - hTurnovers) * 1.4).coerceIn(-4.0, 4.0)
            fullHomePts = (fullHomePts * (1.0 + yardRatio) + toAdjust * 0.5).coerceIn(10.0, 48.0)
            fullAwayPts = (fullAwayPts * (1.0 - yardRatio) - toAdjust * 0.5).coerceIn(9.0, 46.0)
        }

        val remFrac = if (status == MatchStatus.LIVE) {
            max(0.03, (60.0 - elapsedMinutes.coerceIn(0, 59)) / 60.0)
        } else {
            1.0
        }

        var remHomePts = fullHomePts * remFrac
        var remAwayPts = fullAwayPts * remFrac

        // Live possession / Red Zone nudge
        if (status == MatchStatus.LIVE && situation != null && situation.down in 1..4) {
            val driveBonus = if (situation.isRedZone) 2.6 else 1.1
            if (situation.possessionIsHome) {
                remHomePts += driveBonus
            } else {
                remAwayPts += driveBonus
            }
        }

        val expHomeTotal = round1((if (status == MatchStatus.LIVE) curHome.toDouble() else 0.0) + remHomePts)
        val expAwayTotal = round1((if (status == MatchStatus.LIVE) curAway.toDouble() else 0.0) + remAwayPts)
        val expDiff = expHomeTotal - expAwayTotal
        val expTotal = expHomeTotal + expAwayTotal

        val sigmaDiff = (SIGMA_DIFF_FULL * sqrt(remFrac)).coerceAtLeast(2.4)
        val sigmaTotal = (SIGMA_TOTAL_FULL * sqrt(remFrac)).coerceAtLeast(2.6)

        val rawHomeWin = normalCdf(expDiff / sigmaDiff)
        val rawAwayWin = (1.0 - rawHomeWin).coerceIn(0.01, 0.99)
        // NFL OT rules make ties very rare (< 1%)
        val drawProbPct = if (status == MatchStatus.LIVE && remFrac < 0.12 && curHome == curAway) 3 else 1
        val hwPct = (rawHomeWin * (100 - drawProbPct)).roundToInt().coerceIn(2, 97)
        val awPct = (100 - drawProbPct - hwPct).coerceIn(2, 97)

        val spreadHMinus35 = (normalCdf((expDiff - 3.5) / sigmaDiff) * 100.0).roundToInt().coerceIn(3, 97)
        val spreadAMinus35 = (normalCdf((-expDiff - 3.5) / sigmaDiff) * 100.0).roundToInt().coerceIn(3, 97)
        val spreadHPlus35 = (100 - spreadAMinus35).coerceIn(3, 97)
        val spreadAPlus35 = (100 - spreadHMinus35).coerceIn(3, 97)

        val over415 = (normalCdf((expTotal - 41.5) / sigmaTotal) * 100.0).roundToInt().coerceIn(4, 96)
        val over445 = (normalCdf((expTotal - 44.5) / sigmaTotal) * 100.0).roundToInt().coerceIn(4, 96)
        val under445 = (100 - over445).coerceIn(4, 96)
        val over485 = (normalCdf((expTotal - 48.5) / sigmaTotal) * 100.0).roundToInt().coerceIn(3, 95)

        val fhExpTotal = (fullHomePts + fullAwayPts) * 0.49
        val fhOver215 = (normalCdf((fhExpTotal - 21.5) / (SIGMA_TOTAL_FULL * 0.71)) * 100.0)
            .roundToInt().coerceIn(6, 94)

        val both14PlusProb = (normalCdf((expHomeTotal - 13.5) / (sigmaTotal * 0.55)) *
            normalCdf((expAwayTotal - 13.5) / (sigmaTotal * 0.55)) * 100.0)
            .roundToInt().coerceIn(8, 92)

        val topHome = snapToRealisticFootballScore(expHomeTotal.roundToInt())
        val topAway = snapToRealisticFootballScore(expAwayTotal.roundToInt()).let { a ->
            if (a == topHome) if (hwPct >= awPct) max(0, a - 3) else a + 3 else a
        }

        val dynamicHomeSpread = marketOdds?.spreadValue ?: run {
            val mag = ((abs(expDiff) * 2.0).roundToInt() / 2.0).coerceAtLeast(0.5)
            if (expDiff >= 0.0) -mag else mag
        }
        val dynamicTotalLine = marketOdds?.overUnderLine
            ?: (((expTotal * 2.0).roundToInt() / 2.0).coerceIn(28.5, 72.5))
        val dynamicHomeSpreadProb = (normalCdf((expDiff + dynamicHomeSpread) / sigmaDiff) * 100.0)
            .roundToInt().coerceIn(3, 97)
        val dynamicAwaySpreadProb = (100 - dynamicHomeSpreadProb).coerceIn(3, 97)
        val dynamicOverProb = marketOdds?.overImpliedProbPct
            ?: (normalCdf((expTotal - dynamicTotalLine) / sigmaTotal) * 100.0).roundToInt().coerceIn(4, 96)
        val dynamicUnderProb = marketOdds?.underImpliedProbPct ?: (100 - dynamicOverProb).coerceIn(4, 96)

        val (recMarket, confidence) = pickBestNflMarket(
            homeName = homeTeam.shortName,
            awayName = awayTeam.shortName,
            hw = marketOdds?.homeImpliedProbPct ?: hwPct,
            aw = marketOdds?.awayImpliedProbPct ?: awPct,
            homeSpread = dynamicHomeSpread,
            homeSpreadProb = dynamicHomeSpreadProb,
            awaySpreadProb = dynamicAwaySpreadProb,
            totalLine = dynamicTotalLine,
            overProb = dynamicOverProb,
            underProb = dynamicUnderProb,
            expDiff = expDiff,
            expTotal = expTotal
        )

        return MatchPrediction(
            homeWinProb = hwPct,
            drawProb = drawProbPct,
            awayWinProb = awPct,
            expectedHomeGoals = expHomeTotal,
            expectedAwayGoals = expAwayTotal,
            over25Prob = over445,
            bttsProb = both14PlusProb,
            topScoreline = "$topHome - $topAway",
            topScorelineProb = 14,
            doubleChance1X = spreadHPlus35,
            doubleChanceX2 = spreadAPlus35,
            recommendedMarket = recMarket,
            confidenceLabel = confidence,
            isLiveAdjusted = status == MatchStatus.LIVE,
            expandedMarkets = ExpandedMarkets(
                over05Prob = over415,
                over15Prob = over445,
                over35Prob = over485,
                under25Prob = under445,
                htOver05Prob = fhOver215,
                nflSpreadHomeMinus35Prob = spreadHMinus35,
                nflSpreadAwayMinus35Prob = spreadAMinus35,
                nflSpreadHomePlus35Prob = spreadHPlus35,
                nflSpreadAwayPlus35Prob = spreadAPlus35,
                nflTotalOver415Prob = over415,
                nflTotalOver445Prob = over445,
                nflTotalUnder445Prob = under445,
                nflTotalOver485Prob = over485,
                nflFirstHalfOver215Prob = fhOver215
            )
        )
    }

    private fun deriveOffensePpg(standing: StandingRow?, record: String, isHome: Boolean): Double {
        if (standing != null && standing.played > 0) {
            return (standing.goalsFor.toDouble() / standing.played).coerceIn(11.0, 42.0)
        }
        val winRatio = parseWinRatio(record)
        return (NFL_AVG_PPG + (winRatio - 0.5) * 9.0 + if (isHome) 1.0 else -0.5).coerceIn(14.0, 34.0)
    }

    private fun deriveDefenseAllowedPpg(standing: StandingRow?, record: String): Double {
        if (standing != null && standing.played > 0) {
            return (standing.goalsAgainst.toDouble() / standing.played).coerceIn(11.0, 42.0)
        }
        val winRatio = parseWinRatio(record)
        return (NFL_AVG_PPG - (winRatio - 0.5) * 8.0).coerceIn(14.0, 34.0)
    }

    private fun parseWinRatio(record: String): Double {
        val nums = Regex("\\d+").findAll(record).mapNotNull { it.value.toIntOrNull() }.toList()
        if (nums.size >= 2) {
            val w = nums[0]
            val l = nums[1]
            val t = nums.getOrNull(2) ?: 0
            val total = (w + l + t).coerceAtLeast(1)
            return (w + t * 0.5) / total.toDouble()
        }
        return 0.5
    }

    private fun deriveFormFactor(form: String): Double {
        if (form.isBlank()) return 1.0
        var sum = 0.0
        var count = 0
        form.uppercase().takeLast(5).forEach { ch ->
            when (ch) {
                'W', 'G' -> { sum += 1.06; count++ }
                'D', 'E', 'T' -> { sum += 1.00; count++ }
                'L', 'P' -> { sum += 0.94; count++ }
            }
        }
        return if (count == 0) 1.0 else (sum / count).coerceIn(0.92, 1.08)
    }

    private fun snapToRealisticFootballScore(rawPts: Int): Int {
        // Common NFL scores like 17, 20, 21, 24, 27, 28, 30, 31, 34
        val typical = listOf(10, 13, 14, 17, 20, 21, 23, 24, 27, 28, 30, 31, 34, 35, 38, 41, 45)
        return typical.minByOrNull { abs(it - rawPts) } ?: rawPts.coerceAtLeast(3)
    }

    private fun pickBestNflMarket(
        homeName: String,
        awayName: String,
        hw: Int,
        aw: Int,
        homeSpread: Double,
        homeSpreadProb: Int,
        awaySpreadProb: Int,
        totalLine: Double,
        overProb: Int,
        underProb: Int,
        expDiff: Double,
        expTotal: Double
    ): Pair<String, String> {
        fun fmtSpread(v: Double): String {
            if (abs(v) < 0.05) return "0"
            val r = (abs(v) * 2.0).roundToInt() / 2.0
            val mag = if (abs(r - r.toInt()) < 0.05) r.toInt().toString() else String.format(java.util.Locale.US, "%.1f", r)
            return if (v < 0) "-$mag" else "+$mag"
        }
        val ouStr = String.format(java.util.Locale.US, "%.1f", (totalLine * 2.0).roundToInt() / 2.0)
        val awaySpread = if (abs(homeSpread) < 0.05) 0.0 else -homeSpread
        val options = listOf(
            "Gana $homeName (ML $hw%)" to hw,
            "Gana $awayName (ML $aw%)" to aw,
            "$homeName ${fmtSpread(homeSpread)} Pts ($homeSpreadProb%)" to homeSpreadProb,
            "$awayName ${fmtSpread(awaySpread)} Pts ($awaySpreadProb%)" to awaySpreadProb,
            "Más de $ouStr Pts ($overProb%)" to overProb,
            "Menos de $ouStr Pts ($underProb%)" to underProb
        )
        val best = options.maxByOrNull { it.second } ?: ("Gana $homeName" to hw)
        val confidence = when {
            best.second >= 70 || abs(expDiff) >= 7.0 -> "Alta"
            best.second >= 58 || abs(expTotal - totalLine) >= 4.0 -> "Media-Alta"
            best.second >= 50 -> "Media"
            else -> "Especulativa"
        }
        return best.first to confidence
    }

    private fun normalCdf(z: Double): Double {
        // Abramowitz & Stegun approximation
        val sign = if (z < 0) -1.0 else 1.0
        val x = abs(z) / sqrt(2.0)
        val t = 1.0 / (1.0 + 0.3275911 * x)
        val y = 1.0 - (((((1.061405429 * t - 1.453152027) * t) + 1.421413741) * t - 0.284496736) * t + 0.254829592) * t * exp(-x * x)
        return 0.5 * (1.0 + sign * y)
    }

    private fun round1(v: Double): Double = (v * 10.0).roundToInt() / 10.0
}
