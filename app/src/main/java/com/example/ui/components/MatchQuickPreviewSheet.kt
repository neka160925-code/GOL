package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.FootballMatch
import com.example.data.computeRestInfo
import com.example.data.formatBroadcastLabel
import com.example.data.formatVenueWithOwnership
import com.example.data.LeagueTeamOption
import com.example.data.MatchStatus
import com.example.data.SportMode
import com.example.data.TeamRecentFormSummary
import com.example.data.resolveMarketContext
import com.example.ui.theme.AmberGold
import com.example.ui.theme.AmberGoldContainer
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
import java.util.Locale
import kotlin.math.roundToInt

data class StrongestStatisticalTrend(
    val pickLabel: String,
    val subtitle: String,
    val confidencePct: Int,
    val reasons: List<String>
)

private fun fmt1(value: Double): String = String.format(Locale.US, "%.1f", value)

fun computeStrongestStatisticalTrend(match: FootballMatch): StrongestStatisticalTrend {
    val pred = match.prediction
    val em = pred.expandedMarkets
    val isAmerican = match.sport == SportMode.AMERICAN_FOOTBALL
    val hForm = match.homeRecentForm
    val aForm = match.awayRecentForm
    val hStand = match.homeStanding
    val aStand = match.awayStanding
    val homeName = match.homeTeam.shortName
    val awayName = match.awayTeam.shortName
    val oddsHint = match.oddsDetails.takeIf { it.isNotBlank() }

    val mc = match.resolveMarketContext()

    if (isAmerican) {
        data class Candidate(val label: String, val sub: String, val pct: Int, val reasons: List<String>)
        val totalProj = pred.expectedHomeGoals + pred.expectedAwayGoals
        val candidates = mutableListOf<Candidate>()

        val homeFavorite = mc.homeWinProbPct >= mc.awayWinProbPct
        val mlLabel = if (homeFavorite) "Victoria $homeName (ML ${mc.homeWinProbPct}%)" else "Victoria $awayName (ML ${mc.awayWinProbPct}%)"
        val mlProb = maxOf(mc.homeWinProbPct, mc.awayWinProbPct)
        val mlReason1 = when {
            homeFavorite && hStand != null && aStand != null ->
                "$homeName (${hStand.wins}-${hStand.losses}) tiene ventaja de localía frente a $awayName (${aStand.wins}-${aStand.losses})."
            !homeFavorite && hStand != null && aStand != null ->
                "$awayName (${aStand.wins}-${aStand.losses}) llega con mejor marca general ante $homeName (${hStand.wins}-${hStand.losses})."
            else ->
                "El modelo proyecta marcador de ${fmt1(pred.expectedHomeGoals)} - ${fmt1(pred.expectedAwayGoals)} pts ($homeName ${mc.homeWinProbPct}% vs $awayName ${mc.awayWinProbPct}%)."
        }
        val mlReason2 = oddsHint?.let {
            "Los momios de referencia ($it) y el factor sede respaldan al favorito con $mlProb% implícito."
        } ?: "El diferencial ofensivo/defensivo y la localía inclinan la balanza al $mlProb%."
        candidates += Candidate(mlLabel, "Ganador directo (ML)", mlProb, listOf(mlReason1, mlReason2))

        val favWinsSpread = mc.favoriteSpreadCoverProbPct >= mc.underdogSpreadCoverProbPct
        val spreadProb = maxOf(mc.favoriteSpreadCoverProbPct, mc.underdogSpreadCoverProbPct)
        val spreadTeam = if (favWinsSpread) mc.favoriteName else mc.underdogName
        val spreadSigned = if (favWinsSpread) mc.favoriteSpreadFormatted else mc.underdogSpreadFormatted
        val spreadRuleNote = if (mc.isPickEm) {
            "$spreadTeam parte en línea PK (0) y solo necesita ganar el encuentro."
        } else if (favWinsSpread) {
            "$spreadTeam ($spreadSigned): necesita ganar por más de ${mc.spreadMagnitudeFormatted} puntos (${fmt1(pred.expectedHomeGoals)} vs ${fmt1(pred.expectedAwayGoals)} proy.)."
        } else {
            "$spreadTeam ($spreadSigned): gana o pierde por menos de ${mc.spreadMagnitudeFormatted} puntos (${fmt1(pred.expectedHomeGoals)} vs ${fmt1(pred.expectedAwayGoals)} proy.)."
        }
        candidates += Candidate(
            label = if (mc.isPickEm) "Hándicap $spreadTeam (PK 0)" else "Hándicap $spreadTeam $spreadSigned pts",
            sub = "Spread real ESPN (${mc.spreadSummaryPair})",
            pct = spreadProb,
            reasons = listOf(
                spreadRuleNote,
                "La línea dinámica (${mc.spreadSummaryPair}) sostiene una cobertura estimada del $spreadProb%."
            )
        )

        val overPreferred = mc.overProbPct >= mc.underProbPct
        val totalLabel = if (overPreferred) {
            "Más de ${mc.overUnderLineFormatted} Puntos (Altas)"
        } else {
            "Menos de ${mc.overUnderLineFormatted} Puntos (Bajas)"
        }
        val totalPct = if (overPreferred) mc.overProbPct else mc.underProbPct
        candidates += Candidate(
            label = totalLabel,
            sub = "Tendencia de totales (Línea ${mc.overUnderLineFormatted} pts)",
            pct = totalPct,
            reasons = listOf(
                "La suma proyectada entre ambos ataques alcanza ${fmt1(totalProj)} puntos esperados frente a la línea ${mc.overUnderLineFormatted}.",
                "Probabilidad estimada: ${mc.overLabel} (${mc.overProbPct}%) vs ${mc.underLabel} (${mc.underProbPct}%)."
            )
        )

        val best = candidates.maxByOrNull { it.pct } ?: candidates.firstOrNull()
            ?: Candidate("Victoria $homeName", "Favorito estadístico", 55, listOf("Proyección equilibrada.", "Sin datos adicionales."))
        return StrongestStatisticalTrend(
            pickLabel = best.label,
            subtitle = best.sub,
            confidencePct = best.pct.coerceIn(52, 92),
            reasons = best.reasons.take(2)
        )
    }

    // Soccer: weigh model probabilities + recent 5-match multi-competition points, goals & venue splits
    val homeFormWins = hForm?.matches?.count { it.vedLetter == "V" } ?: 0
    val awayFormWins = aForm?.matches?.count { it.vedLetter == "V" } ?: 0
    val homePtsRate = hForm?.takeIf { it.recentMaxPoints > 0 }?.let {
        it.recentPointsEarned.toDouble() / it.recentMaxPoints.toDouble()
    }
    val awayPtsRate = aForm?.takeIf { it.recentMaxPoints > 0 }?.let {
        it.recentPointsEarned.toDouble() / it.recentMaxPoints.toDouble()
    }
    val recentPtsEdge = if (homePtsRate != null && awayPtsRate != null) {
        ((homePtsRate - awayPtsRate) * 7.0).roundToInt().coerceIn(-6, 6)
    } else 0
    val homeGoalDiffPerGame = hForm?.let { it.avgGoalsScored - it.avgGoalsConceded } ?: 0.0
    val awayGoalDiffPerGame = aForm?.let { it.avgGoalsScored - it.avgGoalsConceded } ?: 0.0

    val homeSplit = hForm?.homeSplit
    val awaySplit = aForm?.awaySplit
    val rankDiff = if (hStand != null && aStand != null) (aStand.rank - hStand.rank) else 0 // positive = home higher

    val dc1xBoost = (if (rankDiff >= 4) 3 else 0) +
        (if (homeFormWins >= 3) 2 else 0) +
        (if ((homeSplit?.losses ?: 1) == 0) 2 else 0) +
        recentPtsEdge.coerceIn(-4, 5) +
        (if (homeGoalDiffPerGame >= 0.8) 2 else if (homeGoalDiffPerGame <= -0.8) -2 else 0)
    val dcx2Boost = (if (rankDiff <= -4) 3 else 0) +
        (if (awayFormWins >= 3) 2 else 0) +
        (if ((awaySplit?.losses ?: 1) == 0) 2 else 0) -
        recentPtsEdge.coerceIn(-5, 4) +
        (if (awayGoalDiffPerGame >= 0.8) 2 else if (awayGoalDiffPerGame <= -0.8) -2 else 0)

    val combinedRecentAvgGoals = if (hForm != null && aForm != null && hForm.matches.isNotEmpty() && aForm.matches.isNotEmpty()) {
        (hForm.avgGoalsScored + aForm.avgGoalsScored + hForm.avgGoalsConceded + aForm.avgGoalsConceded) / 2.0
    } else null
    val over15Boost = when {
        combinedRecentAvgGoals != null && combinedRecentAvgGoals >= 3.0 -> 4
        combinedRecentAvgGoals != null && combinedRecentAvgGoals >= 2.5 -> 2
        combinedRecentAvgGoals != null && combinedRecentAvgGoals <= 1.7 -> -3
        else -> 0
    }
    val over25Boost = (if ((match.headToHead?.over25RatePct ?: 0) >= 60) 3 else 0) +
        when {
            hForm != null && aForm != null && ((hForm.over25RatePct + aForm.over25RatePct) / 2) >= 70 -> 4
            hForm != null && aForm != null && ((hForm.over25RatePct + aForm.over25RatePct) / 2) <= 30 -> -4
            else -> 0
        }
    val under25Boost = (if ((hForm?.cleanSheetRatePct ?: 0) >= 40 && (aForm?.cleanSheetRatePct ?: 0) >= 40) 3 else 0) +
        if (combinedRecentAvgGoals != null && combinedRecentAvgGoals <= 2.0) 4 else 0
    val bttsBoost = (if ((match.headToHead?.bttsRatePct ?: 0) >= 60) 3 else 0) +
        if (hForm != null && aForm != null && ((hForm.bttsRatePct + aForm.bttsRatePct) / 2) >= 65) 4 else 0

    data class SoccerCandidate(val label: String, val sub: String, val pct: Int, val r1: String, val r2: String)

    val candidates = mutableListOf<SoccerCandidate>()
    val homeLastOpp = hForm?.matches?.firstOrNull()?.let {
        "${it.vedLetter} ${it.teamGoals}-${it.opponentGoals} vs ${it.opponentName} (${it.competitionName})"
    }
    val awayLastOpp = aForm?.matches?.firstOrNull()?.let {
        "${it.vedLetter} ${it.teamGoals}-${it.opponentGoals} vs ${it.opponentName} (${it.competitionName})"
    }

    val baseDrawProb = mc.drawProbPct ?: pred.drawProb

    // 1. Double Chance 1X
    val dc1xPct = ((mc.homeWinProbPct + baseDrawProb) + dc1xBoost).coerceIn(45, 92)
    candidates += SoccerCandidate(
        label = "Doble Oportunidad 1X ($homeName o Empate)",
        sub = "Respaldo de localía y forma reciente",
        pct = dc1xPct,
        r1 = when {
            hForm != null && hForm.matches.isNotEmpty() ->
                "$homeName llega con ${hForm.vedFormString} (${hForm.recentPointsEarned}/${hForm.recentMaxPoints} pts, ${hForm.totalGoalsScored}-${hForm.totalGoalsConceded} goles); último: ${homeLastOpp ?: "-"}."
            hStand != null && aStand != null ->
                "$homeName (#${hStand.rank}, ${hStand.points} pts) parte con solidez en casa ante $awayName (#${aStand.rank})."
            else ->
                "El mercado y modelo dan a $homeName ${mc.homeWinProbPct}% de triunfo y $baseDrawProb% de empate."
        },
        r2 = oddsHint?.let {
            "Los momios ($it) y el xG proyectado (${fmt1(pred.expectedHomeGoals)} vs ${fmt1(pred.expectedAwayGoals)}) confirman protección 1X ($dc1xPct%)."
        } ?: "La proyección calibrada (${fmt1(pred.expectedHomeGoals)} - ${fmt1(pred.expectedAwayGoals)} xG) respalda evitar la derrota local."
    )

    // 2. Double Chance X2
    val dcx2Pct = ((baseDrawProb + mc.awayWinProbPct) + dcx2Boost).coerceIn(45, 92)
    candidates += SoccerCandidate(
        label = "Doble Oportunidad X2 (Empate o $awayName)",
        sub = "Respaldo visitante en racha",
        pct = dcx2Pct,
        r1 = when {
            aForm != null && aForm.matches.isNotEmpty() ->
                "$awayName registra ${aForm.vedFormString} (${aForm.recentPointsEarned}/${aForm.recentMaxPoints} pts, ${fmt1(aForm.avgGoalsScored)} GF/p); último: ${awayLastOpp ?: "-"}."
            aStand != null && hStand != null ->
                "$awayName (#${aStand.rank}, ${aStand.points} pts) supera en tabla a $homeName (#${hStand.rank})."
            else ->
                "La proyección concede a $awayName ${mc.awayWinProbPct}% de victoria más $baseDrawProb% de empate."
        },
        r2 = oddsHint?.let {
            "Los momios ($it) y el xG (${fmt1(pred.expectedHomeGoals)} vs ${fmt1(pred.expectedAwayGoals)}) respaldan que $awayName sume puntos."
        } ?: "El equilibrio ofensivo visitante (${fmt1(pred.expectedAwayGoals)} xG) sostiene el X2 con $dcx2Pct%."
    )

    // 3. Direct Home Win if strongly favored (>= 58%)
    if (mc.homeWinProbPct >= 58) {
        val hwPct = (mc.homeWinProbPct + (if (rankDiff >= 5) 2 else 0) + recentPtsEdge.coerceIn(-3, 4)).coerceIn(58, 90)
        candidates += SoccerCandidate(
            label = "Victoria Directa: $homeName (1)",
            sub = "Favorito estadístico claro (${mc.homeWinProbPct}%)",
            pct = hwPct,
            r1 = if (hForm != null && hForm.matches.isNotEmpty()) {
                "$homeName suma ${hForm.recentPointsEarned}/${hForm.recentMaxPoints} pts recientes (${hForm.vedFormString}) con ${hForm.totalGoalsScored} GF en 5 juegos."
            } else if (hStand != null && aStand != null) {
                "$homeName (#${hStand.rank}) suma ${hStand.points} pts y recibe a un rival en el puesto #${aStand.rank}."
            } else {
                "$homeName domina el cruce con ${mc.homeWinProbPct}% de probabilidad implícita en casa."
            },
            r2 = "xG proyectado favorable (${fmt1(pred.expectedHomeGoals)} a ${fmt1(pred.expectedAwayGoals)})" +
                (oddsHint?.let { " alineado con los momios ($it)." } ?: " con alta superioridad reciente.")
        )
    }

    // 4. Direct Away Win if strongly favored (>= 58%)
    if (mc.awayWinProbPct >= 58) {
        val awPct = (mc.awayWinProbPct + (if (rankDiff <= -5) 2 else 0) - recentPtsEdge.coerceIn(-4, 3)).coerceIn(58, 90)
        candidates += SoccerCandidate(
            label = "Victoria Directa: $awayName (2)",
            sub = "Favorito visitante claro (${mc.awayWinProbPct}%)",
            pct = awPct,
            r1 = if (aForm != null && aForm.matches.isNotEmpty()) {
                "$awayName acumula ${aForm.recentPointsEarned}/${aForm.recentMaxPoints} pts recientes (${aForm.vedFormString}) y ${fmt1(aForm.avgGoalsScored)} GF/p."
            } else if (hStand != null && aStand != null) {
                "$awayName (#${aStand.rank}, ${aStand.points} pts) supera ampliamente en rendimiento a $homeName (#${hStand.rank})."
            } else {
                "$awayName lidera la proyección como visitante con ${mc.awayWinProbPct}% implícito."
            },
            r2 = "Expectativa de gol favorable (${fmt1(pred.expectedAwayGoals)} vs ${fmt1(pred.expectedHomeGoals)} xG)" +
                (oddsHint?.let { " y respaldo en momios ($it)." } ?: " con ventaja clara en ataque.")
        )
    }

    // 5. Dynamic Asian Handicap / Spread if ESPN provides spread
    if (mc.hasRealSpreadFromEspn && !mc.isPickEm) {
        val favCovers = mc.favoriteSpreadCoverProbPct >= mc.underdogSpreadCoverProbPct
        val ahProb = maxOf(mc.favoriteSpreadCoverProbPct, mc.underdogSpreadCoverProbPct)
        val ahTeam = if (favCovers) mc.favoriteName else mc.underdogName
        val ahSign = if (favCovers) mc.favoriteSpreadFormatted else mc.underdogSpreadFormatted
        val ahDesc = if (favCovers) {
            "$ahTeam ($ahSign): gana por más de ${mc.spreadMagnitudeFormatted} goles."
        } else {
            "$ahTeam ($ahSign): gana o pierde por menos de ${mc.spreadMagnitudeFormatted} goles."
        }
        candidates += SoccerCandidate(
            label = "Hándicap $ahTeam $ahSign goles",
            sub = "Línea ESPN (${mc.spreadSummaryPair})",
            pct = ahProb,
            r1 = ahDesc,
            r2 = "Cobertura calculada frente al xG (${fmt1(pred.expectedHomeGoals)} - ${fmt1(pred.expectedAwayGoals)}) con respaldo del $ahProb%."
        )
    }

    // 6. Dynamic Over Total Goals (uses real ESPN Over/Under line when available, else 2.5)
    val isStandard25 = kotlin.math.abs(mc.overUnderLine - 2.5) < 0.05
    val overTotalPct = (mc.overProbPct + (if (isStandard25) over25Boost else 0)).coerceIn(35, 88)
    candidates += SoccerCandidate(
        label = "Más de ${mc.overUnderLineFormatted} Goles (Altas)",
        sub = "Ritmo ofensivo frente a línea ${mc.overUnderLineFormatted}",
        pct = overTotalPct,
        r1 = if (hForm != null && aForm != null) {
            "Ritmo reciente de ${fmt1(hForm.avgGoalsScored + aForm.avgGoalsScored)} GF/p combinados (${hForm.totalGoalsScored} GF y ${aForm.totalGoalsScored} GF en sus últimos 5)."
        } else {
            "Expectativa combinada de ${fmt1(pred.expectedHomeGoals + pred.expectedAwayGoals)} xG con llegadas constantes."
        },
        r2 = match.headToHead?.takeIf { it.matches.isNotEmpty() }?.let { h2h ->
            "El historial directo (H2H) promedia ${fmt1(h2h.avgTotalGoals)} goles (${mc.overLabel} en $overTotalPct%)."
        } ?: "El volumen ofensivo respalda superar la línea de ${mc.overUnderLineFormatted} goles ($overTotalPct%)."
    )

    // 7. Dynamic Under Total Goals
    val underTotalPct = (mc.underProbPct + (if (isStandard25) under25Boost else 0)).coerceIn(35, 88)
    candidates += SoccerCandidate(
        label = "Menos de ${mc.overUnderLineFormatted} Goles (Bajas)",
        sub = "Duelo cerrado bajo línea ${mc.overUnderLineFormatted}",
        pct = underTotalPct,
        r1 = "Proyección contenida de ${fmt1(pred.expectedHomeGoals + pred.expectedAwayGoals)} goles totales entre ambos equipos.",
        r2 = if (hForm != null && aForm != null) {
            "Reciben apenas ${fmt1(hForm.avgGoalsConceded)} y ${fmt1(aForm.avgGoalsConceded)} GC/p en sus últimos 5 juegos ($underTotalPct%)."
        } else {
            "El orden defensivo respalda quedar por debajo de ${mc.overUnderLineFormatted} goles ($underTotalPct%)."
        }
    )

    // 8. Over 1.5 Goals safety trend (only if ESPN line is not already <= 1.5)
    if (mc.overUnderLine > 1.7) {
        val over15Pct = (em.over15Prob + over15Boost).coerceIn(45, 91)
        candidates += SoccerCandidate(
            label = "Más de 1.5 Goles Totales",
            sub = "Tendencia de anotación constante",
            pct = over15Pct,
            r1 = if (hForm != null && aForm != null) {
                "Entre ambos promedian ${fmt1(hForm.avgGoalsScored + aForm.avgGoalsScored)} goles/p recientes (${hForm.over25RatePct}% y ${aForm.over25RatePct}% en +2.5)."
            } else {
                "La suma esperada de goles es ${fmt1(pred.expectedHomeGoals + pred.expectedAwayGoals)} xG entre ambos clubes."
            },
            r2 = "El modelo Poisson calibrado estima un $over15Pct% de ver al menos 2 tantos en el partido."
        )
    }

    // 9. BTTS Yes if strong
    val bttsPct = (pred.bttsProb + bttsBoost).coerceIn(35, 88)
    candidates += SoccerCandidate(
        label = "Ambos Equipos Marcan: Sí",
        sub = "Producción ofensiva bilateral",
        pct = bttsPct,
        r1 = "Tanto $homeName (${fmt1(pred.expectedHomeGoals)} xG) como $awayName (${fmt1(pred.expectedAwayGoals)} xG) generan peligro constante.",
        r2 = if (hForm != null && aForm != null) {
            "Sus últimos 5 juegos muestran Ambos Marcan en ${hForm.bttsRatePct}% ($homeName) y ${aForm.bttsRatePct}% ($awayName)."
        } else match.headToHead?.takeIf { it.matches.isNotEmpty() }?.let { h2h ->
            "En sus últimos cruces directos ambos anotaron en el ${h2h.bttsRatePct}% de los partidos."
        } ?: "Sus promedios recientes de goles a favor y en contra apuntan a anotaciones en ambas porterías."
    )

    val best = candidates.maxByOrNull { it.pct } ?: candidates.firstOrNull()
        ?: SoccerCandidate("Doble Oportunidad 1X ($homeName)", "Respaldo estadístico", 55, "Sin tendencia dominante.", "Modelo calibrado estable.")
    return StrongestStatisticalTrend(
        pickLabel = best.label,
        subtitle = best.sub,
        confidencePct = best.pct.coerceIn(50, 92),
        reasons = listOf(best.r1, best.r2)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MatchQuickPreviewBottomSheet(
    match: FootballMatch,
    favoriteTeamIds: Set<String> = emptySet(),
    isReminderScheduled: Boolean,
    isLoadingRecentForm: Boolean = false,
    onToggleFavoriteTeam: (LeagueTeamOption) -> Unit = {},
    onBellClick: () -> Unit,
    onEnterMatch: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val marketContext = remember(
        match.id,
        match.marketOdds,
        match.spreadLine,
        match.overUnderLine,
        match.prediction
    ) {
        match.resolveMarketContext()
    }
    val trend = remember(
        match.id,
        match.homeTeam.score,
        match.awayTeam.score,
        match.homeRecentForm,
        match.awayRecentForm,
        match.marketOdds,
        match.spreadLine,
        match.overUnderLine,
        match.prediction
    ) {
        computeStrongestStatisticalTrend(match)
    }
    val isLive = match.status == MatchStatus.LIVE
    val isPost = match.status == MatchStatus.POST
    val isAmerican = match.sport == SportMode.AMERICAN_FOOTBALL
    val pred = match.prediction
    val em = pred.expandedMarkets

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CarbonSurface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        scrimColor = PitchObsidian.copy(alpha = 0.75f),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 580.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 16.dp)
                .navigationBarsPadding()
                .testTag("match_quick_preview_sheet")
        ) {
            // Top bar: League + status + Bell toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = match.leagueName,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = TacticalCyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (match.stageLabel.isNotBlank()) {
                        Text(
                            text = match.stageLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberGold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    when (match.status) {
                        MatchStatus.LIVE -> LivePulseBadge(
                            label = "EN VIVO • ${match.clockDisplay.ifBlank { match.statusDetail }}"
                        )
                        MatchStatus.POST -> Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = CarbonElevated,
                            border = BorderStroke(1.dp, TurfEmerald.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = match.statusDetail.ifBlank { "Finalizado" },
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = TurfEmerald,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        MatchStatus.PRE -> Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = CarbonElevated,
                            border = BorderStroke(1.dp, TacticalCyan.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = "${match.localDateDisplay} • ${match.localTimeDisplay}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = TacticalCyan,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = onBellClick,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("quick_sheet_bell_btn")
                    ) {
                        Icon(
                            imageVector = if (isReminderScheduled) {
                                Icons.Filled.NotificationsActive
                            } else {
                                Icons.Outlined.NotificationsNone
                            },
                            contentDescription = "Activar o desactivar alerta del partido",
                            tint = if (isReminderScheduled) AmberGold else TacticalCyan
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // Matchup Header Card (Crests + Score / Kickoff)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = PitchObsidian.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, cyberPitchBorderBrush(0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Home Team
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            TeamCrest(
                                logoUrl = match.homeTeam.logoUrl,
                                abbreviation = match.homeTeam.abbreviation,
                                size = 46.dp,
                                accentColor = TurfEmerald
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = match.homeTeam.shortName,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            val homeRank = match.homeStanding?.let { st ->
                                if (match.sport == SportMode.AMERICAN_FOOTBALL) {
                                    "#${st.rank}"
                                } else {
                                    "#${st.rank} · ${st.points} pts"
                                }
                            } ?: match.homeTeam.recordSummary.takeIf { it.isNotBlank() }
                            if (!homeRank.isNullOrBlank()) {
                                Text(
                                    text = homeRank,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFeatureSettings = TabularNumFeature
                                    ),
                                    color = TurfEmerald
                                )
                            }
                            val homeRest = remember(match.id, match.homeRecentForm, match.dateEpochMs) {
                                match.computeRestInfo(isHome = true)
                            }
                            if (homeRest != null && homeRest.isShortRest) {
                                Spacer(Modifier.height(3.dp))
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = AmberGoldContainer,
                                    border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.55f)),
                                    modifier = Modifier.testTag("quick_sheet_home_short_rest")
                                ) {
                                    Text(
                                        text = homeRest.badgeLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = AmberGold,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            val isHomeFav = match.homeTeam.id in favoriteTeamIds
                            QuickTeamFavoritePill(
                                isFavorite = isHomeFav,
                                teamName = match.homeTeam.shortName,
                                onClick = {
                                    onToggleFavoriteTeam(
                                        LeagueTeamOption(
                                            teamId = match.homeTeam.id,
                                            name = match.homeTeam.name,
                                            shortName = match.homeTeam.shortName,
                                            logoUrl = match.homeTeam.logoUrl,
                                            rank = match.homeStanding?.rank ?: 0,
                                            leagueSlug = match.leagueSlug
                                        )
                                    )
                                },
                                testTag = "quick_sheet_home_fav_btn"
                            )
                        }

                        // Center Score or Time
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(horizontal = 10.dp)
                        ) {
                            if (isLive || isPost) {
                                Text(
                                    text = "${match.homeTeam.score ?: 0} - ${match.awayTeam.score ?: 0}",
                                    style = MaterialTheme.typography.headlineMedium.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 1.sp
                                    ),
                                    color = if (isLive) LiveCrimson else TurfEmerald
                                )
                                Text(
                                    text = if (isLive) {
                                        match.clockDisplay.ifBlank { match.statusDetail }
                                    } else {
                                        "Final"
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (isLive) LiveCrimson else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                Text(
                                    text = match.localTimeDisplay.ifBlank { "VS" },
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                                    color = TacticalCyan
                                )
                                Text(
                                    text = match.localDateDisplay.ifBlank { "Por iniciar" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Away Team
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            TeamCrest(
                                logoUrl = match.awayTeam.logoUrl,
                                abbreviation = match.awayTeam.abbreviation,
                                size = 46.dp,
                                accentColor = TacticalCyan
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = match.awayTeam.shortName,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            val awayRank = match.awayStanding?.let { st ->
                                if (match.sport == SportMode.AMERICAN_FOOTBALL) {
                                    "#${st.rank}"
                                } else {
                                    "#${st.rank} · ${st.points} pts"
                                }
                            } ?: match.awayTeam.recordSummary.takeIf { it.isNotBlank() }
                            if (!awayRank.isNullOrBlank()) {
                                Text(
                                    text = awayRank,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFeatureSettings = TabularNumFeature
                                    ),
                                    color = TacticalCyan
                                )
                            }
                            val awayRest = remember(match.id, match.awayRecentForm, match.dateEpochMs) {
                                match.computeRestInfo(isHome = false)
                            }
                            if (awayRest != null && awayRest.isShortRest) {
                                Spacer(Modifier.height(3.dp))
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = AmberGoldContainer,
                                    border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.55f)),
                                    modifier = Modifier.testTag("quick_sheet_away_short_rest")
                                ) {
                                    Text(
                                        text = awayRest.badgeLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = AmberGold,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            val isAwayFav = match.awayTeam.id in favoriteTeamIds
                            QuickTeamFavoritePill(
                                isFavorite = isAwayFav,
                                teamName = match.awayTeam.shortName,
                                onClick = {
                                    onToggleFavoriteTeam(
                                        LeagueTeamOption(
                                            teamId = match.awayTeam.id,
                                            name = match.awayTeam.name,
                                            shortName = match.awayTeam.shortName,
                                            logoUrl = match.awayTeam.logoUrl,
                                            rank = match.awayStanding?.rank ?: 0,
                                            leagueSlug = match.leagueSlug
                                        )
                                    )
                                },
                                testTag = "quick_sheet_away_fav_btn"
                            )
                        }
                    }

                    val venueLabel = match.formatVenueWithOwnership()
                    val broadcastLabel = match.formatBroadcastLabel()
                    if (venueLabel.isNotBlank() || broadcastLabel.isNotBlank()) {
                        HorizontalDivider(color = BorderSubtle.copy(alpha = 0.55f))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                                .testTag("quick_sheet_venue_label"),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (venueLabel.isNotBlank()) {
                                Text(
                                    text = venueLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = if (match.isNeutralSite) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                            }
                            if (venueLabel.isNotBlank() && broadcastLabel.isNotBlank()) {
                                Spacer(Modifier.width(8.dp))
                            }
                            if (broadcastLabel.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = TacticalCyan.copy(alpha = 0.12f),
                                    border = BorderStroke(0.75.dp, TacticalCyan.copy(alpha = 0.38f)),
                                    modifier = Modifier.testTag("quick_sheet_broadcast_badge")
                                ) {
                                    Text(
                                        text = broadcastLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = TacticalCyan,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Main Odds / Markets Strip (1X2 or ML + Dynamic Spread + Over/Under)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = CarbonElevated,
                border = BorderStroke(1.dp, BorderSubtle),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("quick_sheet_main_odds_card")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Analytics,
                                contentDescription = null,
                                tint = TacticalCyan,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "MOMIOS Y LÍNEAS PRINCIPALES",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.6.sp
                                ),
                                color = TacticalCyan,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        val sourceTag = match.marketOdds?.providerName?.takeIf { it.isNotBlank() }
                            ?: if (marketContext.hasRealSpreadFromEspn || marketContext.hasRealMoneylineOdds) "ESPN" else "Modelo"
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = PitchObsidian,
                            border = BorderStroke(0.75.dp, AmberGold.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = sourceTag,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp
                                ),
                                color = AmberGold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }

                    // 1) Ganador Directo (1X2 / ML) showing BOTH teams (and Draw in soccer)
                    Text(
                        text = if (isAmerican) "Ganador Directo (ML)" else "Ganador Directo (1X2)",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val homeMlSub = marketContext.homeMoneyline.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
                        val awayMlSub = marketContext.awayMoneyline.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
                        OddsMetricPill(
                            label = if (isAmerican) match.homeTeam.abbreviation else "1 · ${match.homeTeam.abbreviation}",
                            value = "${marketContext.homeWinProbPct}%$homeMlSub",
                            accent = TurfEmerald,
                            modifier = Modifier.weight(1f)
                        )
                        if (!isAmerican && marketContext.drawProbPct != null) {
                            val drawMlSub = marketContext.drawMoneyline.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
                            OddsMetricPill(
                                label = "X · Empate",
                                value = "${marketContext.drawProbPct}%$drawMlSub",
                                accent = AmberGold,
                                modifier = Modifier.weight(0.9f)
                            )
                        }
                        OddsMetricPill(
                            label = if (isAmerican) match.awayTeam.abbreviation else "2 · ${match.awayTeam.abbreviation}",
                            value = "${marketContext.awayWinProbPct}%$awayMlSub",
                            accent = TacticalCyan,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // 2) Caja de Spread / Hándicap con ambos signos exactos y explicación clara
                    if (isAmerican || marketContext.hasRealSpreadFromEspn) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = PitchObsidian.copy(alpha = 0.72f),
                            border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.42f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("quick_sheet_spread_box")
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
                                    OddsMetricPill(
                                        label = "${marketContext.favoriteAbbr} (Favorito)",
                                        value = "${marketContext.favoriteSpreadFormatted} (${marketContext.favoriteSpreadCoverProbPct}%)",
                                        accent = TurfEmerald,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OddsMetricPill(
                                        label = "${marketContext.underdogAbbr} (No Fav.)",
                                        value = "${marketContext.underdogSpreadFormatted} (${marketContext.underdogSpreadCoverProbPct}%)",
                                        accent = TacticalCyan,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Text(
                                    text = "${marketContext.favoriteSpreadRuleText}\n${marketContext.underdogSpreadRuleText}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        lineHeight = 14.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // 3) Altas / Bajas (Total)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = PitchObsidian.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, TacticalCyan.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quick_sheet_over_under_box")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Altas / Bajas (Total ${marketContext.overUnderLineFormatted} ${marketContext.unitLabelShort})",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                val ouOddsPair = listOfNotNull(
                                    marketContext.overOdds.takeIf { it.isNotBlank() }?.let { "O $it" },
                                    marketContext.underOdds.takeIf { it.isNotBlank() }?.let { "U $it" }
                                ).joinToString(" · ")
                                if (ouOddsPair.isNotBlank()) {
                                    Text(
                                        text = ouOddsPair,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = TacticalCyan
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OddsMetricPill(
                                    label = marketContext.overLabel,
                                    value = "${marketContext.overProbPct}%",
                                    accent = TurfEmerald,
                                    modifier = Modifier.weight(1f)
                                )
                                OddsMetricPill(
                                    label = marketContext.underLabel,
                                    value = "${marketContext.underProbPct}%",
                                    accent = TacticalCyan,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // Highlighted Card: '📊 Tendencia Estadística Más Sólida'
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = TurfEmeraldContainer.copy(alpha = 0.42f),
                border = BorderStroke(1.2.dp, TurfEmerald.copy(alpha = 0.72f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("quick_sheet_strongest_trend_card")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    TurfEmerald.copy(alpha = 0.14f),
                                    CarbonElevated.copy(alpha = 0.90f),
                                    TacticalCyan.copy(alpha = 0.10f)
                                )
                            )
                        )
                        .padding(14.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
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
                                    imageVector = Icons.Default.BarChart,
                                    contentDescription = null,
                                    tint = TurfEmerald,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "📊 Tendencia Estadística Más Sólida",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = TurfEmerald,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = TurfEmerald,
                                modifier = Modifier.testTag("quick_sheet_trend_pct")
                            ) {
                                Text(
                                    text = "${trend.confidencePct}% est.",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                                    color = PitchObsidian,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Spacer(Modifier.height(8.dp))

                        Text(
                            text = trend.pickLabel,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = trend.subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = TacticalCyan
                        )

                        Spacer(Modifier.height(8.dp))
                        HorizontalDivider(color = BorderSubtle.copy(alpha = 0.7f))
                        Spacer(Modifier.height(8.dp))

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            trend.reasons.forEach { reason ->
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = TurfEmerald,
                                        modifier = Modifier
                                            .padding(top = 2.dp)
                                            .size(14.dp)
                                    )
                                    Text(
                                        text = reason,
                                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 17.sp),
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Multi-Competition Recent Form Strip (5 Colored Circles V-E-D, Goals F/C, League Rivals)
            val hasFallbackForm = match.homeTeam.form.isNotBlank() || match.awayTeam.form.isNotBlank()
            if (isLoadingRecentForm || match.homeRecentForm != null || match.awayRecentForm != null || hasFallbackForm) {
                QuickPreviewRecentFormCard(
                    match = match,
                    isLoading = isLoadingRecentForm
                )
                Spacer(Modifier.height(14.dp))
            } else {
                Spacer(Modifier.height(4.dp))
            }

            // Primary Neon Green Button: 'Entrar al partido →'
            Button(
                onClick = onEnterMatch,
                colors = ButtonDefaults.buttonColors(
                    containerColor = TurfEmerald,
                    contentColor = PitchObsidian
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("quick_sheet_enter_match_btn")
            ) {
                Text(
                    text = "Entrar al partido →",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold)
                )
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun QuickTeamFavoritePill(
    isFavorite: Boolean,
    teamName: String,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (isFavorite) AmberGold.copy(alpha = 0.18f) else CarbonSurface,
        border = BorderStroke(
            0.85.dp,
            if (isFavorite) AmberGold.copy(alpha = 0.78f) else BorderSubtle
        ),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                contentDescription = if (isFavorite) "Quitar $teamName de favoritos" else "Seguir a $teamName",
                tint = if (isFavorite) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = if (isFavorite) "Favorito" else "Seguir",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = if (isFavorite) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun QuickPreviewRecentFormCard(
    match: FootballMatch,
    isLoading: Boolean
) {
    val homeForm = match.homeRecentForm
    val awayForm = match.awayRecentForm
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = CarbonElevated,
        border = BorderStroke(1.dp, BorderSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("quick_sheet_recent_form_card")
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "RACHA LIGA DOMÉSTICA (ÚLT. 5)",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp
                    ),
                    color = TacticalCyan,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StreakColorLegendDot(color = TurfEmerald, letter = "V")
                    StreakColorLegendDot(color = Color(0xFF82909F), letter = "E")
                    StreakColorLegendDot(color = LiveCrimson, letter = "D")
                }
            }

            if (isLoading && homeForm == null && awayForm == null) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp),
                    color = TurfEmerald,
                    trackColor = PitchObsidian
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Consultando últimos 5 resultados domésticos y de copa...",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Spacer(Modifier.height(8.dp))
                val hasHomeMatches = homeForm?.matches?.isNotEmpty() == true
                val hasAwayMatches = awayForm?.matches?.isNotEmpty() == true
                if (homeForm != null && hasHomeMatches) {
                    QuickTeamStreakBlock(
                        teamName = match.homeTeam.shortName,
                        form = homeForm,
                        accent = TurfEmerald
                    )
                } else if (match.homeTeam.form.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = match.homeTeam.shortName,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = TurfEmerald,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        VedBadgesRow(matches = emptyList(), fallbackForm = match.homeTeam.form)
                    }
                }
                if ((hasHomeMatches || match.homeTeam.form.isNotBlank()) &&
                    (hasAwayMatches || match.awayTeam.form.isNotBlank())
                ) {
                    HorizontalDivider(
                        color = BorderSubtle.copy(alpha = 0.7f),
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
                if (awayForm != null && hasAwayMatches) {
                    QuickTeamStreakBlock(
                        teamName = match.awayTeam.shortName,
                        form = awayForm,
                        accent = TacticalCyan
                    )
                } else if (match.awayTeam.form.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = match.awayTeam.shortName,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = TacticalCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        VedBadgesRow(matches = emptyList(), fallbackForm = match.awayTeam.form)
                    }
                }
            }
        }
    }
}

@Composable
private fun StreakColorLegendDot(
    color: Color,
    letter: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = letter,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun QuickTeamStreakBlock(
    teamName: String,
    form: TeamRecentFormSummary,
    accent: Color
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = teamName,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            VedBadgesRow(matches = form.matches, fallbackForm = form.formString)
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = "${form.recentPointsEarned}/${form.recentMaxPoints} pts • ${form.totalGoalsScored} GF / ${form.totalGoalsConceded} GC (${fmt1(form.avgGoalsScored)} GF/p)",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        val recentSummaryLine = form.matches.take(3).joinToString("  •  ") { m ->
            val compTag = m.competitionName.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
            "${m.vedLetter} ${m.teamGoals}-${m.opponentGoals} ${m.opponentName}$compTag"
        }
        if (recentSummaryLine.isNotBlank()) {
            Spacer(Modifier.height(3.dp))
            Text(
                text = recentSummaryLine,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun OddsMetricPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = PitchObsidian.copy(alpha = 0.85f),
        border = BorderStroke(0.75.dp, accent.copy(alpha = 0.42f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
