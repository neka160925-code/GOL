package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.EventKind
import com.example.data.FootballMatch
import com.example.data.MatchStatus
import com.example.data.SportMode
import com.example.data.local.SavedPreMatchTrend
import com.example.data.resolveMarketContext
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.LiveCrimson
import com.example.ui.theme.PitchObsidian
import com.example.ui.theme.TabularNumFeature
import com.example.ui.theme.TacticalCyan
import com.example.ui.theme.TurfEmerald
import com.example.ui.theme.TurfEmeraldContainer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

data class StatisticalTrendOption(
    val categoryTag: String,
    val marketName: String,
    val estimatedPct: Int,
    val supportingStat: String,
    val trendCode: String = "",
    val lineValue: Double = 0.0
)

data class DailyRadarTrendItem(
    val match: FootballMatch,
    val trend: StatisticalTrendOption,
    val rank: Int,
    val isTomorrow: Boolean = false
)

enum class TrendVerificationOutcome {
    FULFILLED,
    NOT_FULFILLED,
    PUSH,
    PENDING_DATA
}

data class TrendVerificationResult(
    val outcome: TrendVerificationOutcome,
    val badgeText: String,
    val detailText: String,
    val savedTrend: SavedPreMatchTrend
)

private fun fmt1Stat(value: Double): String = String.format(Locale.US, "%.1f", value)

/**
 * Poisson survival probability P(X > thresholdFloor) = 1 - sum_{k=0}^{thresholdFloor} e^-λ λ^k / k!
 */
private fun poissonOverPct(lambda: Double, thresholdFloor: Int): Int {
    val safeLambda = lambda.coerceIn(0.2, 25.0)
    var term = exp(-safeLambda)
    var cdf = term
    for (k in 1..thresholdFloor) {
        term *= safeLambda / k.toDouble()
        cdf += term
    }
    val over = ((1.0 - cdf) * 100.0).roundToInt()
    return over.coerceIn(5, 95)
}

/**
 * Calcula las 5 mejores tendencias estadísticas del partido cubriendo 5 mercados
 * distintos y ordenadas de mayor a menor porcentaje estimado usando los datos
 * reales de ESPN (momios, racha V-E-D, splits, promedios de goles/córners, H2H y tabla).
 * Sin menciones a xG estimado.
 */
fun computeTopStatisticalTrends(match: FootballMatch): List<StatisticalTrendOption> {
    val pred = match.prediction
    val em = pred.expandedMarkets
    val isAmerican = match.sport == SportMode.AMERICAN_FOOTBALL
    val mc = match.resolveMarketContext()
    val hForm = match.homeRecentForm
    val aForm = match.awayRecentForm
    val hStand = match.homeStanding
    val aStand = match.awayStanding
    val h2h = match.headToHead
    val homeName = match.homeTeam.shortName.ifBlank { match.homeTeam.name }
    val awayName = match.awayTeam.shortName.ifBlank { match.awayTeam.name }

    if (isAmerican) {
        val totalProj = pred.expectedHomeGoals + pred.expectedAwayGoals

        // 1. Ganador Directo (ML)
        val homeFav = mc.homeWinProbPct >= mc.awayWinProbPct
        val mlFavName = if (homeFav) homeName else awayName
        val mlPct = maxOf(mc.homeWinProbPct, mc.awayWinProbPct).coerceIn(50, 93)
        val mlOdd = if (homeFav) mc.homeMoneyline else mc.awayMoneyline
        val mlSupport = buildString {
            if (mlOdd.isNotBlank()) append("Momio ESPN $mlOdd • ")
            if (hStand != null && aStand != null) {
                append("$homeName (${hStand.wins}-${hStand.losses}) vs $awayName (${aStand.wins}-${aStand.losses})")
            } else {
                append("Proyección ${fmt1Stat(pred.expectedHomeGoals)} - ${fmt1Stat(pred.expectedAwayGoals)} pts")
            }
        }
        val mlOption = StatisticalTrendOption(
            categoryTag = "Ganador (ML)",
            marketName = "Victoria $mlFavName (ML)",
            estimatedPct = mlPct,
            supportingStat = mlSupport,
            trendCode = if (homeFav) "NFL_ML_HOME" else "NFL_ML_AWAY"
        )

        // 2. Spread / Hándicap real dinámico
        val favCovers = mc.favoriteSpreadCoverProbPct >= mc.underdogSpreadCoverProbPct
        val spreadPct = maxOf(mc.favoriteSpreadCoverProbPct, mc.underdogSpreadCoverProbPct).coerceIn(50, 90)
        val spreadTeam = if (favCovers) mc.favoriteName else mc.underdogName
        val spreadSigned = if (favCovers) mc.favoriteSpreadFormatted else mc.underdogSpreadFormatted
        val pickIsHomeSpread = if (favCovers) mc.favoriteIsHome else !mc.favoriteIsHome
        val spreadLineForPickedSide = if (pickIsHomeSpread) mc.homeSpread else mc.awaySpread
        val spreadOption = StatisticalTrendOption(
            categoryTag = "Spread",
            marketName = if (mc.isPickEm) "Hándicap $spreadTeam (PK 0)" else "Spread $spreadTeam $spreadSigned pts",
            estimatedPct = spreadPct,
            supportingStat = if (favCovers) {
                "Línea ESPN (${mc.spreadSummaryPair}): gana por más de ${mc.spreadMagnitudeFormatted} pts."
            } else {
                "Línea ESPN (${mc.spreadSummaryPair}): gana o pierde por menos de ${mc.spreadMagnitudeFormatted} pts."
            },
            trendCode = if (pickIsHomeSpread) "NFL_SPREAD_HOME" else "NFL_SPREAD_AWAY",
            lineValue = spreadLineForPickedSide
        )

        // 3. Total de Puntos (Altas / Bajas)
        val overPreferred = mc.overProbPct >= mc.underProbPct
        val totalPct = maxOf(mc.overProbPct, mc.underProbPct).coerceIn(50, 90)
        val totalOption = StatisticalTrendOption(
            categoryTag = "Totales",
            marketName = if (overPreferred) mc.overLabel else mc.underLabel,
            estimatedPct = totalPct,
            supportingStat = buildString {
                append("Total proyectado de ${fmt1Stat(totalProj)} pts")
                if (hForm != null && aForm != null && hForm.matches.isNotEmpty() && aForm.matches.isNotEmpty()) {
                    append(" • Prom. reciente ${fmt1Stat(hForm.avgGoalsScored)} y ${fmt1Stat(aForm.avgGoalsScored)} pts/p")
                }
            },
            trendCode = if (overPreferred) "NFL_OVER" else "NFL_UNDER",
            lineValue = mc.overUnderLine
        )

        // 4. Producción bilateral (Ambos ≥ 14 pts)
        val both14Pct = pred.bttsProb.coerceIn(40, 92)
        val both14Yes = both14Pct >= 50
        val both14Option = StatisticalTrendOption(
            categoryTag = "Anotación",
            marketName = if (both14Yes) "Ambos Equipos ≥ 14 Puntos" else "Al Menos Uno < 14 Puntos",
            estimatedPct = if (both14Yes) both14Pct else (100 - both14Pct).coerceIn(50, 90),
            supportingStat = "Proyección ofensiva: $homeName ${fmt1Stat(pred.expectedHomeGoals)} pts vs $awayName ${fmt1Stat(pred.expectedAwayGoals)} pts.",
            trendCode = if (both14Yes) "NFL_BOTH_14_YES" else "NFL_BOTH_14_NO"
        )

        // 5. Primera Mitad (+21.5 pts)
        val htOver215 = em.nflFirstHalfOver215Prob.coerceIn(30, 88)
        val htUnder215 = (100 - htOver215).coerceIn(30, 88)
        val htIsOver = htOver215 >= htUnder215
        val firstHalfOption = StatisticalTrendOption(
            categoryTag = "1.ª Mitad",
            marketName = if (htIsOver) "Más de 21.5 Puntos (1.ª Mitad)" else "Menos de 21.5 Puntos (1.ª Mitad)",
            estimatedPct = maxOf(htOver215, htUnder215),
            supportingStat = "Ritmo inicial estimado de ${fmt1Stat(totalProj * 0.49)} pts antes del descanso según promedios de ataque.",
            trendCode = if (htIsOver) "NFL_HT_OVER_21_5" else "NFL_HT_UNDER_21_5",
            lineValue = 21.5
        )

        return listOf(mlOption, spreadOption, totalOption, both14Option, firstHalfOption)
            .sortedByDescending { it.estimatedPct }
    }

    // ==================== FÚTBOL SOCCER (5 MERCADOS DISTINTOS) ====================
    val baseDrawProb = mc.drawProbPct ?: pred.drawProb
    val rankDiff = if (hStand != null && aStand != null) (aStand.rank - hStand.rank) else 0
    val homePtsRate = hForm?.takeIf { it.recentMaxPoints > 0 }?.let {
        it.recentPointsEarned.toDouble() / it.recentMaxPoints.toDouble()
    }
    val awayPtsRate = aForm?.takeIf { it.recentMaxPoints > 0 }?.let {
        it.recentPointsEarned.toDouble() / it.recentMaxPoints.toDouble()
    }
    val recentPtsEdge = if (homePtsRate != null && awayPtsRate != null) {
        ((homePtsRate - awayPtsRate) * 6.0).roundToInt().coerceIn(-5, 5)
    } else 0

    // 1. Ganador o Doble Oportunidad (1, 2, 1X o X2)
    val dc1xPct = ((mc.homeWinProbPct + baseDrawProb) +
        (if (rankDiff >= 4) 2 else 0) +
        recentPtsEdge.coerceIn(-3, 4)).coerceIn(45, 92)
    val dcx2Pct = ((baseDrawProb + mc.awayWinProbPct) +
        (if (rankDiff <= -4) 2 else 0) -
        recentPtsEdge.coerceIn(-4, 3)).coerceIn(45, 92)
    val directHomePct = (mc.homeWinProbPct + recentPtsEdge.coerceIn(-2, 3)).coerceIn(20, 89)
    val directAwayPct = (mc.awayWinProbPct - recentPtsEdge.coerceIn(-3, 2)).coerceIn(20, 89)

    val outcomeOption = when {
        mc.homeWinProbPct >= 66 -> {
            val support = buildString {
                if (mc.homeMoneyline.isNotBlank()) append("Momio ESPN ${mc.homeMoneyline} (${mc.homeWinProbPct}%) • ")
                when {
                    hForm != null && hForm.matches.isNotEmpty() ->
                        append("Racha $homeName: ${hForm.vedFormString} (${hForm.recentPointsEarned}/${hForm.recentMaxPoints} pts)")
                    hStand != null && aStand != null ->
                        append("Tabla: $homeName #${hStand.rank} (${hStand.points} pts) vs $awayName #${aStand.rank}")
                    else ->
                        append("Ventaja proyectada en casa (${mc.homeWinProbPct}% prob. de victoria)")
                }
            }
            StatisticalTrendOption(
                categoryTag = "Resultado",
                marketName = "Ganador Directo: $homeName (1)",
                estimatedPct = directHomePct,
                supportingStat = support,
                trendCode = "HOME_WIN"
            )
        }

        mc.awayWinProbPct >= 66 -> {
            val support = buildString {
                if (mc.awayMoneyline.isNotBlank()) append("Momio ESPN ${mc.awayMoneyline} (${mc.awayWinProbPct}%) • ")
                when {
                    aForm != null && aForm.matches.isNotEmpty() ->
                        append("Racha $awayName: ${aForm.vedFormString} (${aForm.recentPointsEarned}/${aForm.recentMaxPoints} pts)")
                    hStand != null && aStand != null ->
                        append("Tabla: $awayName #${aStand.rank} (${aStand.points} pts) supera a $homeName #${hStand.rank}")
                    else ->
                        append("Superioridad visitante proyectada (${mc.awayWinProbPct}% prob. de victoria)")
                }
            }
            StatisticalTrendOption(
                categoryTag = "Resultado",
                marketName = "Ganador Directo: $awayName (2)",
                estimatedPct = directAwayPct,
                supportingStat = support,
                trendCode = "AWAY_WIN"
            )
        }

        dc1xPct >= dcx2Pct -> {
            val splitNote = hForm?.homeSplit?.takeIf { it.matchCount >= 2 }?.let {
                "$homeName en casa: ${it.wins}V-${it.draws}E-${it.losses}D"
            }
            val support = buildString {
                if (splitNote != null) {
                    append(splitNote)
                } else if (hForm != null && hForm.matches.isNotEmpty()) {
                    append("$homeName llega ${hForm.vedFormString} (${hForm.recentPointsEarned}/${hForm.recentMaxPoints} pts)")
                } else if (hStand != null && aStand != null) {
                    append("$homeName #${hStand.rank} (${hStand.points} pts) ante $awayName #${aStand.rank}")
                } else {
                    append("Prob. implícita ${mc.homeWinProbPct}% local + $baseDrawProb% empate")
                }
                if (mc.homeMoneyline.isNotBlank()) append(" • Momio ${mc.homeMoneyline}")
            }
            StatisticalTrendOption(
                categoryTag = "Doble Oportunidad",
                marketName = "Doble Oportunidad 1X ($homeName o Empate)",
                estimatedPct = dc1xPct,
                supportingStat = support,
                trendCode = "DC_1X"
            )
        }

        else -> {
            val splitNote = aForm?.awaySplit?.takeIf { it.matchCount >= 2 }?.let {
                "$awayName fuera: ${it.wins}V-${it.draws}E-${it.losses}D"
            }
            val support = buildString {
                if (splitNote != null) {
                    append(splitNote)
                } else if (aForm != null && aForm.matches.isNotEmpty()) {
                    append("$awayName suma ${aForm.vedFormString} (${aForm.recentPointsEarned}/${aForm.recentMaxPoints} pts)")
                } else if (hStand != null && aStand != null) {
                    append("$awayName #${aStand.rank} (${aStand.points} pts) visita a $homeName #${hStand.rank}")
                } else {
                    append("Prob. implícita ${mc.awayWinProbPct}% visita + $baseDrawProb% empate")
                }
                if (mc.awayMoneyline.isNotBlank()) append(" • Momio ${mc.awayMoneyline}")
            }
            StatisticalTrendOption(
                categoryTag = "Doble Oportunidad",
                marketName = "Doble Oportunidad X2 (Empate o $awayName)",
                estimatedPct = dcx2Pct,
                supportingStat = support,
                trendCode = "DC_X2"
            )
        }
    }

    // 2. Línea de Goles (+1.5, +2.5 o -3.5 goles)
    val expectedTotalGoals = pred.expectedHomeGoals + pred.expectedAwayGoals
    val recentCombinedAvgGoals = if (hForm != null && aForm != null && hForm.matches.isNotEmpty() && aForm.matches.isNotEmpty()) {
        (hForm.avgGoalsScored + aForm.avgGoalsScored + hForm.avgGoalsConceded + aForm.avgGoalsConceded) / 2.0
    } else null

    val over15Boost = when {
        recentCombinedAvgGoals != null && recentCombinedAvgGoals >= 2.9 -> 3
        recentCombinedAvgGoals != null && recentCombinedAvgGoals <= 1.8 -> -3
        else -> 0
    }
    val over15Pct = (em.over15Prob + over15Boost).coerceIn(45, 92)

    val recentOver25Avg = when {
        hForm != null && aForm != null && hForm.matches.isNotEmpty() && aForm.matches.isNotEmpty() ->
            ((hForm.over25RatePct + aForm.over25RatePct) / 2.0).roundToInt()
        else -> null
    }
    val over25Effective = when {
        mc.hasRealOverUnderFromEspn && abs(mc.overUnderLine - 2.5) < 0.05 -> mc.overProbPct
        recentOver25Avg != null -> ((pred.over25Prob * 0.65) + (recentOver25Avg * 0.35)).roundToInt().coerceIn(25, 88)
        else -> pred.over25Prob.coerceIn(25, 88)
    }
    val under35Pct = (100 - em.over35Prob).coerceIn(48, 92)

    val goalsSummarySource = when {
        recentCombinedAvgGoals != null ->
            "Prom. reciente de ${fmt1Stat(recentCombinedAvgGoals)} goles/p en sus últimos 5 partidos"
        h2h != null && h2h.matches.isNotEmpty() ->
            "H2H reciente promedia ${fmt1Stat(h2h.avgTotalGoals)} goles por partido"
        hStand != null && aStand != null && hStand.played > 0 && aStand.played > 0 ->
            "Promedio de liga: ${fmt1Stat(hStand.goalsForPerGame)} GF ($homeName) y ${fmt1Stat(aStand.goalsForPerGame)} GF ($awayName)"
        else ->
            "Proyección combinada de ${fmt1Stat(expectedTotalGoals)} goles totales según momios y registros"
    }

    val goalsOption = when {
        over25Effective >= 65 && over25Effective >= over15Pct - 8 -> StatisticalTrendOption(
            categoryTag = "Goles",
            marketName = "Más de 2.5 Goles (+2.5)",
            estimatedPct = over25Effective,
            supportingStat = buildString {
                append(goalsSummarySource)
                if (recentOver25Avg != null) append(" • +2.5 en $recentOver25Avg% reciente")
            },
            trendCode = "OVER_2_5",
            lineValue = 2.5
        )

        expectedTotalGoals < 2.25 && under35Pct >= over15Pct -> StatisticalTrendOption(
            categoryTag = "Goles",
            marketName = "Menos de 3.5 Goles (-3.5)",
            estimatedPct = under35Pct,
            supportingStat = buildString {
                append(goalsSummarySource)
                if (hForm != null && aForm != null) {
                    append(" • Reciben ${fmt1Stat(hForm.avgGoalsConceded)} y ${fmt1Stat(aForm.avgGoalsConceded)} GC/p")
                }
            },
            trendCode = "UNDER_3_5",
            lineValue = 3.5
        )

        else -> StatisticalTrendOption(
            categoryTag = "Goles",
            marketName = "Más de 1.5 Goles (+1.5)",
            estimatedPct = over15Pct,
            supportingStat = buildString {
                append(goalsSummarySource)
                if (mc.hasRealOverUnderFromEspn) {
                    append(" • Línea ESPN ${mc.overUnderLineFormatted} (${mc.overProbPct}% Altas)")
                }
            },
            trendCode = "OVER_1_5",
            lineValue = 1.5
        )
    }

    // 3. Ambos Equipos Anotan (BTTS Sí / No)
    val recentBttsAvg = when {
        hForm != null && aForm != null && hForm.matches.isNotEmpty() && aForm.matches.isNotEmpty() ->
            ((hForm.bttsRatePct + aForm.bttsRatePct) / 2.0).roundToInt()
        hForm != null && hForm.matches.isNotEmpty() -> hForm.bttsRatePct
        aForm != null && aForm.matches.isNotEmpty() -> aForm.bttsRatePct
        else -> null
    }
    val bttsYesPct = when {
        recentBttsAvg != null && h2h != null && h2h.matches.isNotEmpty() ->
            (pred.bttsProb * 0.55 + recentBttsAvg * 0.30 + h2h.bttsRatePct * 0.15).roundToInt().coerceIn(22, 86)
        recentBttsAvg != null ->
            (pred.bttsProb * 0.65 + recentBttsAvg * 0.35).roundToInt().coerceIn(22, 86)
        else -> pred.bttsProb.coerceIn(22, 86)
    }
    val bttsNoPct = (100 - bttsYesPct).coerceIn(14, 86)
    val bttsYesPreferred = bttsYesPct >= 52
    val bttsOption = if (bttsYesPreferred) {
        val support = when {
            hForm != null && aForm != null && hForm.matches.isNotEmpty() && aForm.matches.isNotEmpty() ->
                "BTTS reciente: ${hForm.bttsRatePct}% $homeName (${fmt1Stat(hForm.avgGoalsScored)} GF/p) y ${aForm.bttsRatePct}% $awayName (${fmt1Stat(aForm.avgGoalsScored)} GF/p)."
            h2h != null && h2h.matches.isNotEmpty() ->
                "Ambos marcaron en ${h2h.bttsRatePct}% de sus últimos duelos directos (${fmt1Stat(h2h.avgTotalGoals)} goles/p)."
            else ->
                "Tendencia ofensiva abierta con proyección de ${fmt1Stat(pred.expectedHomeGoals)} y ${fmt1Stat(pred.expectedAwayGoals)} goles."
        }
        StatisticalTrendOption(
            categoryTag = "Ambos Anotan",
            marketName = "Ambos Equipos Anotan: Sí (BTTS)",
            estimatedPct = bttsYesPct,
            supportingStat = support,
            trendCode = "BTTS_YES"
        )
    } else {
        val support = when {
            hForm != null && aForm != null && hForm.matches.isNotEmpty() && aForm.matches.isNotEmpty() ->
                "Portería a cero reciente: ${hForm.cleanSheetRatePct}% $homeName y ${aForm.cleanSheetRatePct}% $awayName (BTTS comb. ${recentBttsAvg ?: bttsYesPct}%)."
            h2h != null && h2h.matches.isNotEmpty() ->
                "En duelos directos recientes solo en ${h2h.bttsRatePct}% anotaron ambos clubes."
            else ->
                "Perfil defensivo sólido con proyección de goles contenida (${fmt1Stat(pred.expectedHomeGoals)} vs ${fmt1Stat(pred.expectedAwayGoals)})."
        }
        StatisticalTrendOption(
            categoryTag = "Ambos Anotan",
            marketName = "Ambos Equipos Anotan: No (BTTS No)",
            estimatedPct = bttsNoPct,
            supportingStat = support,
            trendCode = "BTTS_NO"
        )
    }

    // 4. Tiros de Esquina (+7.5 o +8.5 córners)
    val recentCornersTotal = if (hForm?.avgCornersFor != null && aForm?.avgCornersFor != null) {
        hForm.avgCornersFor + aForm.avgCornersFor
    } else null
    val modelCornersTotal = (em.expectedHomeCorners + em.expectedAwayCorners).coerceAtLeast(6.0)
    val effectiveCornersTotal = if (recentCornersTotal != null) {
        (modelCornersTotal * 0.55) + (recentCornersTotal * 0.45)
    } else {
        modelCornersTotal
    }
    val cornersOver75Pct = poissonOverPct(effectiveCornersTotal, thresholdFloor = 7).coerceIn(45, 90)
    val cornersOver85Pct = if (recentCornersTotal != null) {
        ((em.cornersOver85Prob * 0.55) + (poissonOverPct(effectiveCornersTotal, 8) * 0.45)).roundToInt().coerceIn(38, 86)
    } else {
        em.cornersOver85Prob.coerceIn(38, 86)
    }
    val cornersSupport = if (hForm?.avgCornersFor != null && aForm?.avgCornersFor != null) {
        "Prom. reciente ESPN: ${fmt1Stat(hForm.avgCornersFor)} ($homeName) + ${fmt1Stat(aForm.avgCornersFor)} ($awayName) = ${fmt1Stat(effectiveCornersTotal)} córners/p."
    } else {
        "Proyección combinada de ${fmt1Stat(effectiveCornersTotal)} córners (${fmt1Stat(em.expectedHomeCorners)} $homeName · ${fmt1Stat(em.expectedAwayCorners)} $awayName)."
    }
    val cornersOption = if (cornersOver85Pct >= 62) {
        StatisticalTrendOption(
            categoryTag = "Córners",
            marketName = "Más de 8.5 Tiros de Esquina (+8.5)",
            estimatedPct = cornersOver85Pct,
            supportingStat = cornersSupport,
            trendCode = "CORNERS_OVER_8_5",
            lineValue = 8.5
        )
    } else {
        StatisticalTrendOption(
            categoryTag = "Córners",
            marketName = "Más de 7.5 Tiros de Esquina (+7.5)",
            estimatedPct = cornersOver75Pct,
            supportingStat = cornersSupport,
            trendCode = "CORNERS_OVER_7_5",
            lineValue = 7.5
        )
    }

    // 5. Gol en Primer Tiempo (+0.5 goles 1T) o Apuesta Sin Empate (DNB)
    val htOver05Pct = em.htOver05Prob.coerceIn(45, 88)
    val dnbHomePct = em.ahHomeDnbProb.coerceIn(20, 88)
    val dnbAwayPct = em.ahAwayDnbProb.coerceIn(20, 88)
    val bestDnbIsHome = dnbHomePct >= dnbAwayPct
    val bestDnbPct = maxOf(dnbHomePct, dnbAwayPct)
    val bestDnbTeam = if (bestDnbIsHome) homeName else awayName

    val fifthOption = if (htOver05Pct >= bestDnbPct - 2) {
        val htSupport = if (recentCombinedAvgGoals != null) {
            "Ritmo ofensivo reciente de ${fmt1Stat(recentCombinedAvgGoals)} goles/p con alta frecuencia de gol en primera parte."
        } else {
            "Ritmo proyectado de ${fmt1Stat(expectedTotalGoals)} goles totales con ventaja para abrir el marcador en 1T."
        }
        StatisticalTrendOption(
            categoryTag = "1.er Tiempo",
            marketName = "Gol en Primer Tiempo (+0.5 goles 1T)",
            estimatedPct = htOver05Pct,
            supportingStat = htSupport,
            trendCode = "HT_OVER_0_5",
            lineValue = 0.5
        )
    } else {
        val dnbSplit = if (bestDnbIsHome) hForm?.homeSplit else aForm?.awaySplit
        val dnbSupport = when {
            dnbSplit != null && dnbSplit.matchCount >= 2 ->
                "$bestDnbTeam registra ${dnbSplit.wins}V-${dnbSplit.draws}E-${dnbSplit.losses}D (${if (bestDnbIsHome) "en casa" else "fuera"}); reembolsa si empatan."
            hStand != null && aStand != null ->
                "Posición en tabla: $homeName #${hStand.rank} vs $awayName #${aStand.rank}; protege ante el empate."
            else ->
                "Probabilidad ajustada sin empate del $bestDnbPct% a favor de $bestDnbTeam."
        }
        StatisticalTrendOption(
            categoryTag = "Sin Empate",
            marketName = "Apuesta Sin Empate (DNB): $bestDnbTeam",
            estimatedPct = bestDnbPct,
            supportingStat = dnbSupport,
            trendCode = if (bestDnbIsHome) "DNB_HOME" else "DNB_AWAY"
        )
    }

    return listOf(outcomeOption, goalsOption, bttsOption, cornersOption, fifthOption)
        .sortedByDescending { it.estimatedPct }
}

/**
 * Construye el registro DataStore con la tendencia #1 proyectada ANTES del inicio del partido.
 * Retorna null si el partido ya inició o terminó.
 */
fun FootballMatch.buildPreMatchTopTrendSnapshot(nowEpochMs: Long = System.currentTimeMillis()): SavedPreMatchTrend? {
    if (status != MatchStatus.PRE || id.isBlank()) return null
    val top = computeTopStatisticalTrends(this).firstOrNull() ?: return null
    val hasRich = (marketOdds?.hasAnyData == true) ||
        (homeRecentForm != null && homeRecentForm.matches.isNotEmpty()) ||
        (awayRecentForm != null && awayRecentForm.matches.isNotEmpty())
    return SavedPreMatchTrend(
        matchId = id,
        trendCode = top.trendCode,
        categoryTag = top.categoryTag,
        marketName = top.marketName,
        estimatedPct = top.estimatedPct,
        lineValue = top.lineValue,
        hasRichContext = hasRich,
        savedAtEpochMs = nowEpochMs
    )
}

/**
 * Verifica estrictamente que un partido todavía NO haya comenzado:
 * - Estado exacto PRE (excluye En Vivo `in` y Finalizados `post`).
 * - Minuto actual <= 0.
 * - Hora de inicio (`dateEpochMs`) estrictamente posterior a la hora actual.
 */
fun FootballMatch.isStrictUpcomingPreMatch(nowEpochMs: Long = System.currentTimeMillis()): Boolean {
    if (id.isBlank()) return false
    if (status != MatchStatus.PRE) return false
    if (currentMinute > 0) return false
    if (dateEpochMs > 0L && dateEpochMs <= nowEpochMs) return false
    return true
}

/**
 * Escanea únicamente partidos que TODAVÍA NO COMIENZAN (`PRE` con hora de inicio futura)
 * y devuelve las 5 tendencias estadísticas con mayor porcentaje estimado
 * (Resultado, Doble Oportunidad, Goles o Córners; o ML/Spread/Totales en NFL).
 * Si hoy quedan menos de [maxItems] partidos por iniciar, completa la lista automáticamente
 * con las mejores tendencias de los partidos programados para Mañana.
 */
fun computeDailyRadarTrends(
    todayMatches: List<FootballMatch>,
    tomorrowMatches: List<FootballMatch> = emptyList(),
    maxItems: Int = 5,
    nowEpochMs: Long = System.currentTimeMillis()
): List<DailyRadarTrendItem> {
    if (todayMatches.isEmpty() && tomorrowMatches.isEmpty()) return emptyList()

    val allowedSoccerCategories = setOf("Resultado", "Doble Oportunidad", "Goles", "Córners")
    val allowedNflCategories = setOf("Ganador (ML)", "Spread", "Totales")

    fun bestTrendsFor(matches: List<FootballMatch>, excludeIds: Set<String> = emptySet()): List<Pair<FootballMatch, StatisticalTrendOption>> {
        return matches
            .asSequence()
            .filter { it.id !in excludeIds && it.isStrictUpcomingPreMatch(nowEpochMs) }
            .distinctBy { it.id }
            .mapNotNull { match ->
                val allowed = if (match.sport == SportMode.AMERICAN_FOOTBALL) {
                    allowedNflCategories
                } else {
                    allowedSoccerCategories
                }
                val bestTrend = computeTopStatisticalTrends(match)
                    .filter { it.categoryTag in allowed }
                    .maxByOrNull { it.estimatedPct }
                    ?: return@mapNotNull null
                match to bestTrend
            }
            .sortedWith(
                compareByDescending<Pair<FootballMatch, StatisticalTrendOption>> { it.second.estimatedPct }
                    .thenBy { it.first.dateEpochMs }
            )
            .toList()
    }

    val selectedToday = bestTrendsFor(todayMatches).take(maxItems)
    val todayIds = selectedToday.map { it.first.id }.toSet()
    val remaining = (maxItems - selectedToday.size).coerceAtLeast(0)

    val selectedTomorrow = if (remaining > 0 && tomorrowMatches.isNotEmpty()) {
        bestTrendsFor(tomorrowMatches, excludeIds = todayIds).take(remaining)
    } else {
        emptyList()
    }

    val combined = selectedToday.map { (match, trend) -> Triple(match, trend, false) } +
        selectedTomorrow.map { (match, trend) -> Triple(match, trend, true) }

    return combined.mapIndexed { index, (match, trend, isTomorrow) ->
        DailyRadarTrendItem(
            match = match,
            trend = trend,
            rank = index + 1,
            isTomorrow = isTomorrow
        )
    }
}

/**
 * Evalúa automáticamente si el marcador real de un partido Final (POST) cumplió
 * la tendencia estadística #1 guardada en DataStore antes del inicio.
 */
fun evaluateSavedPreMatchTrend(
    match: FootballMatch,
    saved: SavedPreMatchTrend
): TrendVerificationResult? {
    if (match.status != MatchStatus.POST) return null
    val hScore = match.homeTeam.score ?: return null
    val aScore = match.awayTeam.score ?: return null
    val total = hScore + aScore
    val scoreText = "$hScore-$aScore"

    fun cornersTotalFromStats(): Int? {
        val item = match.stats.firstOrNull { st ->
            val k = st.key.lowercase(Locale.ROOT)
            val l = st.label.lowercase(Locale.ROOT)
            k == "woncorners" || k.contains("corner") || l.contains("esquina") || l.contains("córner") || l.contains("corner")
        } ?: return null
        val sum = (item.homeValue + item.awayValue).roundToInt()
        return if (sum > 0 || (item.homeDisplay.isNotBlank() && item.awayDisplay.isNotBlank())) sum else null
    }

    val outcome: TrendVerificationOutcome = when (saved.trendCode) {
        "HOME_WIN", "NFL_ML_HOME" ->
            if (hScore > aScore) TrendVerificationOutcome.FULFILLED else TrendVerificationOutcome.NOT_FULFILLED

        "AWAY_WIN", "NFL_ML_AWAY" ->
            if (aScore > hScore) TrendVerificationOutcome.FULFILLED else TrendVerificationOutcome.NOT_FULFILLED

        "DC_1X" ->
            if (hScore >= aScore) TrendVerificationOutcome.FULFILLED else TrendVerificationOutcome.NOT_FULFILLED

        "DC_X2" ->
            if (aScore >= hScore) TrendVerificationOutcome.FULFILLED else TrendVerificationOutcome.NOT_FULFILLED

        "OVER_1_5" ->
            if (total >= 2) TrendVerificationOutcome.FULFILLED else TrendVerificationOutcome.NOT_FULFILLED

        "OVER_2_5" ->
            if (total >= 3) TrendVerificationOutcome.FULFILLED else TrendVerificationOutcome.NOT_FULFILLED

        "UNDER_3_5" ->
            if (total <= 3) TrendVerificationOutcome.FULFILLED else TrendVerificationOutcome.NOT_FULFILLED

        "BTTS_YES" ->
            if (hScore > 0 && aScore > 0) TrendVerificationOutcome.FULFILLED else TrendVerificationOutcome.NOT_FULFILLED

        "BTTS_NO" ->
            if (hScore == 0 || aScore == 0) TrendVerificationOutcome.FULFILLED else TrendVerificationOutcome.NOT_FULFILLED

        "DNB_HOME" -> when {
            hScore > aScore -> TrendVerificationOutcome.FULFILLED
            hScore < aScore -> TrendVerificationOutcome.NOT_FULFILLED
            else -> TrendVerificationOutcome.PUSH
        }

        "DNB_AWAY" -> when {
            aScore > hScore -> TrendVerificationOutcome.FULFILLED
            aScore < hScore -> TrendVerificationOutcome.NOT_FULFILLED
            else -> TrendVerificationOutcome.PUSH
        }

        "CORNERS_OVER_7_5" -> {
            val c = cornersTotalFromStats()
            when {
                c == null -> TrendVerificationOutcome.PENDING_DATA
                c >= 8 -> TrendVerificationOutcome.FULFILLED
                else -> TrendVerificationOutcome.NOT_FULFILLED
            }
        }

        "CORNERS_OVER_8_5" -> {
            val c = cornersTotalFromStats()
            when {
                c == null -> TrendVerificationOutcome.PENDING_DATA
                c >= 9 -> TrendVerificationOutcome.FULFILLED
                else -> TrendVerificationOutcome.NOT_FULFILLED
            }
        }

        "HT_OVER_0_5" -> {
            if (total == 0) {
                TrendVerificationOutcome.NOT_FULFILLED
            } else {
                val goalEvents = match.events.filter {
                    it.kind == EventKind.GOAL || it.kind == EventKind.PENALTY_GOAL || it.kind == EventKind.OWN_GOAL
                }
                if (goalEvents.isNotEmpty()) {
                    val hasFirstHalfGoal = goalEvents.any { ev ->
                        ev.minuteValue in 1..45 || ev.minuteDisplay.startsWith("45+")
                    }
                    if (hasFirstHalfGoal) TrendVerificationOutcome.FULFILLED else TrendVerificationOutcome.NOT_FULFILLED
                } else {
                    TrendVerificationOutcome.PENDING_DATA
                }
            }
        }

        "NFL_SPREAD_HOME" -> {
            val adj = hScore + saved.lineValue
            when {
                adj > aScore -> TrendVerificationOutcome.FULFILLED
                adj < aScore -> TrendVerificationOutcome.NOT_FULFILLED
                else -> TrendVerificationOutcome.PUSH
            }
        }

        "NFL_SPREAD_AWAY" -> {
            val adj = aScore + saved.lineValue
            when {
                adj > hScore -> TrendVerificationOutcome.FULFILLED
                adj < hScore -> TrendVerificationOutcome.NOT_FULFILLED
                else -> TrendVerificationOutcome.PUSH
            }
        }

        "NFL_OVER" -> when {
            total > saved.lineValue -> TrendVerificationOutcome.FULFILLED
            total < saved.lineValue -> TrendVerificationOutcome.NOT_FULFILLED
            else -> TrendVerificationOutcome.PUSH
        }

        "NFL_UNDER" -> when {
            total < saved.lineValue -> TrendVerificationOutcome.FULFILLED
            total > saved.lineValue -> TrendVerificationOutcome.NOT_FULFILLED
            else -> TrendVerificationOutcome.PUSH
        }

        "NFL_BOTH_14_YES" ->
            if (hScore >= 14 && aScore >= 14) TrendVerificationOutcome.FULFILLED else TrendVerificationOutcome.NOT_FULFILLED

        "NFL_BOTH_14_NO" ->
            if (hScore < 14 || aScore < 14) TrendVerificationOutcome.FULFILLED else TrendVerificationOutcome.NOT_FULFILLED

        "NFL_HT_OVER_21_5" -> {
            if (match.homeTeam.quarterScores.size >= 2 && match.awayTeam.quarterScores.size >= 2) {
                val htPts = match.homeTeam.quarterScores[0] + match.homeTeam.quarterScores[1] +
                    match.awayTeam.quarterScores[0] + match.awayTeam.quarterScores[1]
                if (htPts > 21.5) TrendVerificationOutcome.FULFILLED else TrendVerificationOutcome.NOT_FULFILLED
            } else {
                TrendVerificationOutcome.PENDING_DATA
            }
        }

        "NFL_HT_UNDER_21_5" -> {
            if (match.homeTeam.quarterScores.size >= 2 && match.awayTeam.quarterScores.size >= 2) {
                val htPts = match.homeTeam.quarterScores[0] + match.homeTeam.quarterScores[1] +
                    match.awayTeam.quarterScores[0] + match.awayTeam.quarterScores[1]
                if (htPts < 21.5) TrendVerificationOutcome.FULFILLED else TrendVerificationOutcome.NOT_FULFILLED
            } else {
                TrendVerificationOutcome.PENDING_DATA
            }
        }

        else -> return null
    }

    val badge = when (outcome) {
        TrendVerificationOutcome.FULFILLED -> "✅ Cumplida"
        TrendVerificationOutcome.NOT_FULFILLED -> "❌ No cumplida"
        TrendVerificationOutcome.PUSH -> "↺ Empate (Nula)"
        TrendVerificationOutcome.PENDING_DATA -> "⏳ Abrir detalle para verificar"
    }

    val detail = when (outcome) {
        TrendVerificationOutcome.FULFILLED ->
            "Proyección #1 pre-partido (${saved.estimatedPct}% est.): ${saved.marketName} • Marcador final $scoreText."
        TrendVerificationOutcome.NOT_FULFILLED ->
            "Proyección #1 pre-partido (${saved.estimatedPct}% est.): ${saved.marketName} • Marcador final $scoreText."
        TrendVerificationOutcome.PUSH ->
            "Proyección #1 pre-partido (${saved.estimatedPct}% est.): ${saved.marketName} • Empate ($scoreText), reembolso."
        TrendVerificationOutcome.PENDING_DATA ->
            "Proyección #1 pre-partido: ${saved.marketName} • Pendiente de estadística oficial de ESPN."
    }

    return TrendVerificationResult(
        outcome = outcome,
        badgeText = badge,
        detailText = detail,
        savedTrend = saved
    )
}

/**
 * Insignia compacta reutilizable (✅ Cumplida / ❌ No cumplida) para tarjetas de partidos
 * finalizados y el Radar diario.
 */
@Composable
fun PostMatchTrendVerificationBadge(
    result: TrendVerificationResult,
    compact: Boolean = true,
    modifier: Modifier = Modifier
) {
    if (result.outcome == TrendVerificationOutcome.PENDING_DATA && compact) return
    val accent = when (result.outcome) {
        TrendVerificationOutcome.FULFILLED -> TurfEmerald
        TrendVerificationOutcome.NOT_FULFILLED -> LiveCrimson
        TrendVerificationOutcome.PUSH -> AmberGold
        TrendVerificationOutcome.PENDING_DATA -> TacticalCyan
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = accent.copy(alpha = 0.16f),
        border = BorderStroke(0.85.dp, accent.copy(alpha = 0.62f)),
        modifier = modifier.testTag("post_match_verification_badge_${result.savedTrend.matchId}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = if (compact) 8.dp else 10.dp, vertical = if (compact) 2.5.dp else 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = if (compact) {
                    "${result.badgeText} · ${result.savedTrend.marketName}"
                } else {
                    result.badgeText
                },
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = if (compact) 10.sp else 11.sp
                ),
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun TopStatisticalTrendsCard(
    match: FootballMatch,
    modifier: Modifier = Modifier,
    maxItems: Int = 5,
    savedPreMatchTrend: SavedPreMatchTrend? = null
) {
    val trends = remember(
        match.id,
        match.marketOdds,
        match.prediction,
        match.spreadLine,
        match.overUnderLine,
        match.homeRecentForm,
        match.awayRecentForm,
        match.homeStanding,
        match.awayStanding,
        match.headToHead
    ) {
        computeTopStatisticalTrends(match).take(maxItems.coerceIn(4, 5))
    }

    val verification = remember(match.id, match.status, match.homeTeam.score, match.awayTeam.score, match.stats, match.events, savedPreMatchTrend) {
        if (match.status == MatchStatus.POST && savedPreMatchTrend != null) {
            evaluateSavedPreMatchTrend(match, savedPreMatchTrend)
        } else {
            null
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = TurfEmeraldContainer.copy(alpha = 0.40f),
        border = BorderStroke(1.2.dp, TurfEmerald.copy(alpha = 0.72f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("top_statistical_trends_card")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            TurfEmerald.copy(alpha = 0.14f),
                            CarbonElevated.copy(alpha = 0.92f),
                            TacticalCyan.copy(alpha = 0.09f)
                        )
                    )
                )
                .padding(14.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.BarChart,
                            contentDescription = null,
                            tint = TurfEmerald,
                            modifier = Modifier.size(19.dp)
                        )
                        Text(
                            text = "Top ${trends.size} Tendencias Estadísticas del Partido",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = TurfEmerald,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = TurfEmerald.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, TurfEmerald.copy(alpha = 0.55f))
                    ) {
                        Text(
                            text = "ESPN",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 10.sp
                            ),
                            color = TurfEmerald,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }

                // Verificación Post-Partido automática (cuando el partido está Final y existe proyección pre-partido en DataStore)
                if (verification != null) {
                    val vAccent = when (verification.outcome) {
                        TrendVerificationOutcome.FULFILLED -> TurfEmerald
                        TrendVerificationOutcome.NOT_FULFILLED -> LiveCrimson
                        TrendVerificationOutcome.PUSH -> AmberGold
                        TrendVerificationOutcome.PENDING_DATA -> TacticalCyan
                    }
                    val vIcon = when (verification.outcome) {
                        TrendVerificationOutcome.FULFILLED -> Icons.Default.CheckCircle
                        TrendVerificationOutcome.NOT_FULFILLED -> Icons.Default.Cancel
                        else -> Icons.Default.RemoveCircleOutline
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = vAccent.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, vAccent.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("top_trends_post_verification_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(9.dp)
                        ) {
                            Icon(
                                imageVector = vIcon,
                                contentDescription = verification.badgeText,
                                tint = vAccent,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Verificación Post-Partido",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = vAccent.copy(alpha = 0.22f)
                                    ) {
                                        Text(
                                            text = verification.badgeText,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                            color = vAccent,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = verification.detailText,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 11.5.sp,
                                        lineHeight = 15.5.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                // Ranked options (sorted high -> low %)
                trends.forEachIndexed { index, option ->
                    val isTopPick = index == 0
                    val badgeColor = when {
                        option.estimatedPct >= 72 -> TurfEmerald
                        option.estimatedPct >= 60 -> TacticalCyan
                        else -> AmberGold
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = PitchObsidian.copy(alpha = if (isTopPick) 0.82f else 0.68f),
                        border = BorderStroke(
                            width = if (isTopPick) 1.dp else 0.75.dp,
                            color = if (isTopPick) TurfEmerald.copy(alpha = 0.52f) else BorderSubtle
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("top_trend_option_$index")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(badgeColor.copy(alpha = 0.20f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "${index + 1}",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 10.sp,
                                                fontFeatureSettings = TabularNumFeature
                                            ),
                                            color = badgeColor
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = option.marketName,
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontWeight = FontWeight.Bold,
                                                lineHeight = 17.sp
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (isTopPick) TurfEmerald else badgeColor.copy(alpha = 0.20f),
                                    border = if (isTopPick) null else BorderStroke(0.75.dp, badgeColor.copy(alpha = 0.55f)),
                                    modifier = Modifier.testTag("top_trend_pct_$index")
                                ) {
                                    Text(
                                        text = "${option.estimatedPct}% est.",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.ExtraBold,
                                            fontFeatureSettings = TabularNumFeature
                                        ),
                                        color = if (isTopPick) PitchObsidian else badgeColor,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Text(
                                text = "${option.categoryTag} · ${option.supportingStat}",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 11.5.sp,
                                    lineHeight = 15.5.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                HorizontalDivider(color = BorderSubtle.copy(alpha = 0.55f))

                // Discrete informative disclaimer
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                        modifier = Modifier
                            .padding(top = 1.dp)
                            .size(13.dp)
                    )
                    Text(
                        text = "Estimaciones estadísticas informativas basadas en datos reales de ESPN y modelos matemáticos; no constituyen asesoría ni garantía de resultado.",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            lineHeight = 14.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.80f)
                    )
                }
            }
        }
    }
}
