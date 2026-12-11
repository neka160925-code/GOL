package com.example.ai

import com.example.data.AiMatchAnalysis
import com.example.data.AiPlayerProjection
import com.example.data.AmericanFootballPosGroup
import com.example.data.EventKind
import com.example.data.FavoriteTeamAiSummary
import com.example.data.FavoriteTeamCalendarData
import com.example.data.FeaturedPlayerSummary
import com.example.data.FootballMatch
import com.example.data.LiveMomentumCalculator
import com.example.data.LiveTacticalPulseResult
import com.example.data.MatchStatus
import com.example.data.RssNewsHeadline
import com.example.data.SportMode
import com.example.data.Top3ComparisonAiResult
import com.example.data.Top3PlayerPair
import com.example.data.WhatIfSimulationResult
import com.example.data.americanPosGroup
import com.example.data.computeRestInfo
import com.example.data.confirmedKeyStartersToWatch
import com.example.data.formatVenueWithOwnership
import com.example.data.hasConfirmedLineups
import com.example.data.hasConfirmedStarters
import com.example.data.resolveMarketContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Motor de respaldo estadístico local 100% determinista basado únicamente en
 * los datos reales de ESPN ya cargados en el encuentro (momios, probabilidades
 * implícitas, racha V-E-D, promedios de goles/puntos, splits, H2H, tabla y bajas).
 *
 * Se activa automáticamente si Gemini no responde por red, límite de cuota gratuita
 * o tiempo de espera, evitando siempre mostrar cuadros rojos técnicos al usuario.
 */
object LocalStatisticalFallbackEngine {

    private fun fmt1(value: Double): String = String.format(Locale.US, "%.1f", value)
    private fun fmt2(value: Double): String = String.format(Locale.US, "%.2f", value)

    fun buildPreMatchScenarios(match: FootballMatch): List<String> {
        val home = match.homeTeam.shortName.ifBlank { match.homeTeam.name }
        val away = match.awayTeam.shortName.ifBlank { match.awayTeam.name }
        val isAmerican = match.sport == SportMode.AMERICAN_FOOTBALL
        val pred = match.prediction
        val odds = match.marketOdds
        val mc = match.resolveMarketContext()
        val hf = match.homeRecentForm
        val af = match.awayRecentForm
        val h2h = match.headToHead

        // 1) Escenario principal de resultado (1X2 / Moneyline + momios + racha V-E-D + localía)
        val homeProb = mc.homeWinProbPct
        val drawProb = mc.drawProbPct ?: 0
        val awayProb = mc.awayWinProbPct

        val outcomeLead = when {
            homeProb >= awayProb + 10 -> "$home parte con ventaja ($homeProb% vs $away $awayProb%)"
            awayProb >= homeProb + 10 -> "$away parte con ventaja ($awayProb% vs $home $homeProb%)"
            isAmerican -> "Duelo muy parejo ($home $homeProb% vs $away $awayProb%)"
            else -> "Partido equilibrado ($home $homeProb% · Empate $drawProb% · $away $awayProb%)"
        }
        val oddsSuffix = if (odds?.has1X2Odds == true) {
            val drawPart = odds.drawMoneyline.takeIf { it.isNotBlank() && !isAmerican }?.let { " / Emp $it" }.orEmpty()
            " según momios ESPN (${odds.homeMoneyline.ifBlank { "-" }}$drawPart / ${odds.awayMoneyline.ifBlank { "-" }})"
        } else {
            " según el modelo estadístico base"
        }
        val formSuffix = buildString {
            if (hf != null && hf.vedFormString.isNotBlank()) append(". Racha $home: ${hf.vedFormString}")
            if (af != null && af.vedFormString.isNotBlank()) append(" vs $away: ${af.vedFormString}")
        }
        val venueTag = when {
            match.isNeutralSite -> " en sede neutral"
            match.venue.isNotBlank() -> " jugando en casa de $home (${match.venue})"
            else -> " con $home como local"
        }
        val scenario1 = "Ganador directo (${if (isAmerican) "ML" else "1X2"}): $outcomeLead$oddsSuffix$venueTag$formSuffix."

        // 2) Escenario de línea de goles / puntos (Altas/Bajas)
        val scenario2 = if (isAmerican) {
            val expTotal = pred.expectedHomeGoals + pred.expectedAwayGoals
            val lean = if (mc.overProbPct >= mc.underProbPct) {
                "${mc.overLabel} (${mc.overProbPct}%)"
            } else {
                "${mc.underLabel} (${mc.underProbPct}%)"
            }
            val avgNote = if (hf != null && af != null) {
                " Promedio reciente: $home ${fmt1(hf.avgGoalsScored)} pts/p y $away ${fmt1(af.avgGoalsScored)} pts/p."
            } else ""
            "Altas / Bajas (Línea ${mc.overUnderLineFormatted} pts): mayor peso en $lean frente a ${mc.underLabel} (${mc.underProbPct}%) / ${mc.overLabel} (${mc.overProbPct}%), con proyección combinada de ${fmt1(expTotal)} pts.$avgNote"
        } else {
            val combinedOver25 = when {
                hf != null && af != null -> ((hf.over25RatePct + af.over25RatePct) / 2.0).roundToInt()
                hf != null -> hf.over25RatePct
                af != null -> af.over25RatePct
                else -> pred.over25Prob
            }
            val effectiveOver = if (mc.hasRealOverUnderFromEspn) {
                mc.overProbPct
            } else {
                ((pred.over25Prob + combinedOver25) / 2).coerceIn(1, 99)
            }
            val effectiveUnder = (100 - effectiveOver).coerceIn(1, 99)
            val lean = if (effectiveOver >= 52) {
                "${mc.overLabel} ($effectiveOver%)"
            } else {
                "${mc.underLabel} ($effectiveUnder%)"
            }
            val goalsDetail = buildString {
                if (hf != null && af != null) {
                    val hHomeGf = hf.homeSplit?.avgGoalsFor ?: hf.avgGoalsScored
                    val aAwayGf = af.awaySplit?.avgGoalsFor ?: af.avgGoalsScored
                    append(" ($home ${fmt2(hHomeGf)} GF/p en casa vs $away ${fmt2(aAwayGf)} GF/p de visita; +2.5 reciente combinado $combinedOver25%)")
                } else {
                    append(" (xG estimado ${fmt2(pred.expectedHomeGoals)} - ${fmt2(pred.expectedAwayGoals)})")
                }
                if (h2h != null && h2h.matches.isNotEmpty()) {
                    append("; H2H promedia ${fmt1(h2h.avgTotalGoals)} goles/p")
                }
            }
            "Altas / Bajas (${mc.overLabel} $effectiveOver% vs ${mc.underLabel} $effectiveUnder%): tendencia hacia $lean$goalsDetail."
        }

        val hRest = match.computeRestInfo(isHome = true)
        val aRest = match.computeRestInfo(isHome = false)
        val restAlertNote = buildString {
            if (hRest?.isShortRest == true) {
                append(" ⚠️ $home con descanso corto (${hRest.daysSinceLastMatch}d < 4d).")
            }
            if (aRest?.isShortRest == true) {
                append(" ⚠️ $away con descanso corto (${aRest.daysSinceLastMatch}d < 4d).")
            }
        }
        val keyStarterNote = match.confirmedKeyStartersToWatch(maxPerTeam = 1)
            .take(2)
            .joinToString(" · ") { "${it.playerName} (${it.teamShortName}: ${it.statSummaryBadge})" }
            .let { if (it.isNotBlank()) " Figuras titulares: $it." else "" }

        // 3) Escenario Spread / BTTS + factor bajas y tabla
        val scenario3 = if (isAmerican) {
            val injNote = buildInjuriesShortSummary(match)
            "Spread / Hándicap (${mc.spreadSummaryPair}): ${mc.favoriteName} ${mc.favoriteSpreadFormatted} (${mc.favoriteSpreadCoverProbPct}%) vs ${mc.underdogName} ${mc.underdogSpreadFormatted} (${mc.underdogSpreadCoverProbPct}%). ${mc.favoriteSpreadRuleText} ${mc.underdogSpreadRuleText}$restAlertNote$keyStarterNote $injNote"
        } else {
            val combinedBtts = when {
                hf != null && af != null -> ((hf.bttsRatePct + af.bttsRatePct) / 2.0).roundToInt()
                hf != null -> hf.bttsRatePct
                af != null -> af.bttsRatePct
                else -> pred.bttsProb
            }
            val blendedBtts = ((pred.bttsProb + combinedBtts) / 2).coerceIn(1, 99)
            val bttsLean = if (blendedBtts >= 52) {
                "Ambos Anotan: Sí ($blendedBtts%)"
            } else {
                "Ambos Anotan: No (${(100 - blendedBtts).coerceIn(1, 99)}%)"
            }
            val extraContext = buildString {
                if (mc.hasRealSpreadFromEspn) {
                    append(" Hándicap (${mc.spreadSummaryPair}): ${mc.favoriteSpreadRuleText} ${mc.underdogSpreadRuleText}")
                }
                if (match.homeStanding != null && match.awayStanding != null) {
                    append(" Tabla: $home #${match.homeStanding.rank} (${match.homeStanding.points} pts) vs $away #${match.awayStanding.rank} (${match.awayStanding.points} pts).")
                }
                if (restAlertNote.isNotBlank()) append(restAlertNote)
                val splitTxt = buildString {
                    hf?.homeSplit?.let { hs ->
                        append(" $home en casa: ${hs.wins}G-${hs.draws}E-${hs.losses}P (${fmt2(hs.avgGoalsFor)} GF/p).")
                    }
                    af?.awaySplit?.let { aws ->
                        append(" $away de visita: ${aws.wins}G-${aws.draws}E-${aws.losses}P (${fmt2(aws.avgGoalsFor)} GF/p).")
                    }
                }
                if (splitTxt.isNotBlank()) append(splitTxt)
                val xiNote = buildConfirmedLineupsShortNote(match)
                if (xiNote.isNotBlank()) append(" $xiNote")
                if (keyStarterNote.isNotBlank()) append(keyStarterNote)
                val injSummary = buildInjuriesShortSummary(match)
                if (injSummary.isNotBlank()) append(" $injSummary")
            }
            "Ambos anotan y contexto: inclinación estadística hacia $bttsLean (tendencia reciente combinada $combinedBtts%).$extraContext"
        }

        return listOf(scenario1, scenario2, scenario3)
    }

    fun buildMatchAnalysis(
        match: FootballMatch,
        recentNews: List<RssNewsHeadline> = emptyList()
    ): AiMatchAnalysis {
        if (match.status == MatchStatus.POST) {
            return buildPostMatchAnalysis(match)
        }
        val home = match.homeTeam.shortName.ifBlank { match.homeTeam.name }
        val away = match.awayTeam.shortName.ifBlank { match.awayTeam.name }
        val isAmerican = match.sport == SportMode.AMERICAN_FOOTBALL
        val pred = match.prediction
        val em = pred.expandedMarkets
        val odds = match.marketOdds
        val mc = match.resolveMarketContext()
        val hf = match.homeRecentForm
        val af = match.awayRecentForm
        val h2h = match.headToHead

        // Mezcla equilibrada entre probabilidades implícitas reales de ESPN (si existen) y el modelo matemático base
        val rawHome = odds?.homeImpliedProbPct?.let { ((it + pred.homeWinProb) / 2.0).roundToInt() } ?: pred.homeWinProb
        val rawDraw = if (isAmerican) 0 else (odds?.drawImpliedProbPct?.let { ((it + pred.drawProb) / 2.0).roundToInt() } ?: pred.drawProb)
        val rawAway = odds?.awayImpliedProbPct?.let { ((it + pred.awayWinProb) / 2.0).roundToInt() } ?: pred.awayWinProb
        val (cHome, cDraw, cAway) = normalize1x2(rawHome, rawDraw, rawAway, isAmerican)

        val cOver = if (isAmerican) {
            mc.overProbPct
        } else if (mc.hasRealOverUnderFromEspn) {
            mc.overProbPct
        } else {
            val recentOver = when {
                hf != null && af != null -> (hf.over25RatePct + af.over25RatePct) / 2
                else -> pred.over25Prob
            }
            ((pred.over25Prob + recentOver) / 2).coerceIn(5, 95)
        }
        val cUnder = (100 - cOver).coerceIn(5, 95)
        val cBtts = if (isAmerican) {
            mc.favoriteSpreadCoverProbPct
        } else {
            val recentBtts = when {
                hf != null && af != null -> (hf.bttsRatePct + af.bttsRatePct) / 2
                else -> pred.bttsProb
            }
            ((pred.bttsProb + recentBtts) / 2).coerceIn(5, 95)
        }

        val maxProb = maxOf(cHome, cDraw, cAway)
        val spreadGap = abs(cHome - cAway)
        val dataDepth = listOfNotNull(
            match.homeStanding,
            match.awayStanding,
            hf,
            af,
            h2h,
            odds?.takeIf { it.hasAnyData }
        ).size

        val confidenceLevel = when {
            maxProb >= 56 && dataDepth >= 3 -> "Alto"
            maxProb >= 42 || dataDepth >= 2 -> "Medio"
            else -> "Bajo"
        }

        val recommendedPick = when {
            cHome >= 55 -> "Victoria $home ($cHome%)"
            cAway >= 55 -> "Victoria $away ($cAway%)"
            !isAmerican && cHome + cDraw >= 72 && cHome >= cAway -> "Doble Oportunidad 1X ($home o Empate)"
            !isAmerican && cAway + cDraw >= 72 && cAway > cHome -> "Doble Oportunidad X2 ($away o Empate)"
            !isAmerican && cOver >= 58 -> "${mc.overLabel} ($cOver%)"
            !isAmerican && cUnder >= 58 -> "${mc.underLabel} ($cUnder%)"
            isAmerican && cOver >= 56 -> "${mc.overLabel} ($cOver%)"
            isAmerican && cUnder >= 56 -> "${mc.underLabel} ($cUnder%)"
            isAmerican && cBtts >= 55 -> "${mc.favoriteName} ${mc.favoriteSpreadFormatted} ($cBtts%)"
            cHome >= cAway -> "Ligera ventaja $home ($cHome%)"
            else -> "Ligera ventaja $away ($cAway%)"
        }

        val headline = when {
            cHome >= cAway + 12 -> "Lectura Estadística: $home favorito ante $away"
            cAway >= cHome + 12 -> "Lectura Estadística: $away toma la iniciativa frente a $home"
            else -> "Lectura Estadística: Duelo cerrado entre $home y $away"
        }

        val venueText = match.formatVenueWithOwnership().ifBlank {
            if (match.isNeutralSite) "Sede Neutral" else "Casa de $home"
        }

        val hRest = match.computeRestInfo(isHome = true)
        val aRest = match.computeRestInfo(isHome = false)

        val offensiveDefensiveDiff = buildString {
            append("Escenario en $venueText. ")
            if (match.homeStanding != null && match.awayStanding != null) {
                val hs = match.homeStanding
                val asd = match.awayStanding
                val unit = if (isAmerican) "pts/p" else "goles/p"
                append(
                    "$home marcha #${hs.rank} (${hs.points} pts, ${fmt2(hs.goalsForPerGame)} a favor / ${fmt2(hs.goalsAgainstPerGame)} en contra $unit) " +
                        "frente a $away en el #${asd.rank} (${asd.points} pts, ${fmt2(asd.goalsForPerGame)} a favor / ${fmt2(asd.goalsAgainstPerGame)} en contra $unit). "
                )
            }
            if (hRest != null || aRest != null) {
                val hPart = hRest?.let {
                    "$home con ${it.daysSinceLastMatch} días de descanso" + if (it.isShortRest) " (⚠️ descanso corto)" else ""
                }
                val aPart = aRest?.let {
                    "$away con ${it.daysSinceLastMatch} días de descanso" + if (it.isShortRest) " (⚠️ descanso corto)" else ""
                }
                val restJoined = listOfNotNull(hPart, aPart).joinToString(" vs ")
                if (restJoined.isNotBlank()) append("$restJoined. ")
            }
            if (hf != null && af != null) {
                val hSplit = hf.homeSplit?.let { "en casa ${it.wins}G-${it.draws}E-${it.losses}P (${fmt2(it.avgGoalsFor)} GF/p)" }
                    ?: "${fmt2(hf.avgGoalsScored)} GF/p"
                val aSplit = af.awaySplit?.let { "de visita ${it.wins}G-${it.draws}E-${it.losses}P (${fmt2(it.avgGoalsFor)} GF/p)" }
                    ?: "${fmt2(af.avgGoalsScored)} GF/p"
                append("Rendimiento reciente: $home (${hf.vedFormString}, $hSplit) vs $away (${af.vedFormString}, $aSplit).")
            } else {
                append("Proyección ofensiva base: ${fmt2(pred.expectedHomeGoals)} vs ${fmt2(pred.expectedAwayGoals)}.")
            }
        }.trim()

        val injuriesImpactNote = buildString {
            append(buildInjuriesDetailedSummary(match))
            val xiNote = buildConfirmedLineupsShortNote(match)
            if (xiNote.isNotBlank()) {
                append(" ")
                append(xiNote)
            }
        }.trim()

        val goalsCornersTrendNote = if (isAmerican) {
            val h2hPart = h2h?.takeIf { it.matches.isNotEmpty() }?.let {
                " H2H reciente promedia ${fmt1(it.avgTotalGoals)} pts/p."
            }.orEmpty()
            "Totales (${mc.overUnderLineFormatted} pts): ${mc.overLabel} ($cOver%) vs ${mc.underLabel} ($cUnder%), proyección ${fmt1(pred.expectedHomeGoals)} - ${fmt1(pred.expectedAwayGoals)}. Spread ${mc.spreadSummaryPair}: ${mc.favoriteSpreadRuleText} ${mc.underdogSpreadRuleText}$h2hPart"
        } else {
            val h2hPart = h2h?.takeIf { it.matches.isNotEmpty() }?.let {
                " En los últimos ${it.matches.size} H2H promedian ${fmt1(it.avgTotalGoals)} goles/p (+2.5 en ${it.over25RatePct}%, BTTS en ${it.bttsRatePct}%)."
            }.orEmpty()
            val spreadPart = if (mc.hasRealSpreadFromEspn) {
                " Hándicap (${mc.spreadSummaryPair}): ${mc.favoriteSpreadRuleText} ${mc.underdogSpreadRuleText}"
            } else ""
            "Tendencia de goles calibrada en $cOver% para ${mc.overLabel} vs $cUnder% para ${mc.underLabel}, y $cBtts% para Ambos Marcan. Córners estimados en torno a ${fmt1(em.expectedHomeCorners + em.expectedAwayCorners)} totales.$spreadPart$h2hPart"
        }

        val expectedCorners = if (isAmerican) {
            "11 - 13 castigos totales (~95 yds estimadas)"
        } else {
            val totalCor = (em.expectedHomeCorners + em.expectedAwayCorners).coerceAtLeast(6.0)
            val low = (totalCor - 1.0).roundToInt().coerceAtLeast(5)
            val high = (totalCor + 1.0).roundToInt().coerceAtLeast(low + 2)
            "$low - $high córners (~${em.expectedHomeCorners.roundToInt()} $home, ~${em.expectedAwayCorners.roundToInt()} $away)"
        }

        val expectedFouls = if (isAmerican) {
            "2 - 3 entregas de balón estimadas"
        } else {
            "22 - 26 faltas estimadas (referencia estadística de liga)"
        }

        val keyFactors = buildList {
            if (odds?.has1X2Odds == true) {
                val drawStr = if (!isAmerican) " · Empate ${odds.drawMoneyline.ifBlank { "-" }} ($cDraw%)" else ""
                add("Momios ESPN: $home ${odds.homeMoneyline.ifBlank { "-" }} ($cHome%)$drawStr · $away ${odds.awayMoneyline.ifBlank { "-" }} ($cAway%)")
            } else {
                add("Modelo base: $home $cHome%${if (!isAmerican) " · Empate $cDraw%" else ""} · $away $cAway%")
            }
            if (hf != null && af != null) {
                add("Racha reciente V-E-D: $home (${hf.vedFormString}, ${fmt2(hf.avgGoalsScored)} GF/p) vs $away (${af.vedFormString}, ${fmt2(af.avgGoalsScored)} GF/p)")
            }
            if (!isAmerican) {
                val spreadSnippet = if (mc.hasRealSpreadFromEspn) " • Hándicap ${mc.spreadSummaryPair}" else ""
                add("Totales y goles: ${mc.overLabel} ($cOver%) vs ${mc.underLabel} ($cUnder%), BTTS $cBtts% (xG ${fmt2(pred.expectedHomeGoals)} - ${fmt2(pred.expectedAwayGoals)})$spreadSnippet")
            } else {
                add("Totales: ${mc.overLabel} ($cOver%) vs ${mc.underLabel} ($cUnder%) • Spread ${mc.spreadSummaryPair} (${mc.favoriteAbbr} $cBtts% vs ${mc.underdogAbbr} ${(100 - cBtts).coerceIn(1, 99)}%)")
            }
            add("Factor cancha: $venueText")
        }.take(4)

        val detectedNews = buildList {
            recentNews.take(2).forEach { news ->
                add("${news.matchedTeam}: ${news.title} (${news.ageLabel})")
            }
            match.homeInjuries.take(2).forEach { inj ->
                add("Baja $home: ${inj.playerName} (${inj.status.label})")
            }
            match.awayInjuries.take(2).forEach { inj ->
                add("Baja $away: ${inj.playerName} (${inj.status.label})")
            }
            if (isEmpty()) {
                add("Lectura generada con datos oficiales de ESPN (momios, rachas V-E-D y promedios reales)")
            }
        }.take(3)

        val marketSuggestions = if (isAmerican) {
            listOf(
                recommendedPick,
                if (cOver >= 50) "${mc.overLabel} ($cOver%)" else "${mc.underLabel} ($cUnder%)",
                if (cBtts >= 50) {
                    "Spread ${mc.favoriteName} ${mc.favoriteSpreadFormatted} ($cBtts%)"
                } else {
                    "Spread ${mc.underdogName} ${mc.underdogSpreadFormatted} (${(100 - cBtts).coerceIn(1, 99)}%)"
                }
            )
        } else {
            buildList {
                add(recommendedPick)
                add(if (cOver >= 52) "${mc.overLabel} ($cOver%)" else "${mc.underLabel} ($cUnder%)")
                if (mc.hasRealSpreadFromEspn) {
                    add("Hándicap ${mc.favoriteName} ${mc.favoriteSpreadFormatted} (${mc.favoriteSpreadCoverProbPct}%) / ${mc.underdogName} ${mc.underdogSpreadFormatted} (${mc.underdogSpreadCoverProbPct}%)")
                } else {
                    add(if (cBtts >= 52) "Ambos Anotan: Sí ($cBtts%)" else "Ambos Anotan: No (${100 - cBtts}%)")
                }
            }
        }

        val liveMomentumNote = if (match.status == MatchStatus.LIVE) {
            val mom = LiveMomentumCalculator.calculate(match)
            "En vivo (${match.clockDisplay.ifBlank { match.statusDetail }}): marcador ${match.homeTeam.score ?: 0}-${match.awayTeam.score ?: 0} con impulso ${mom.homePushPct}% $home vs ${mom.awayPushPct}% $away."
        } else {
            "Previo al inicio: ritmo proyectado según promedios recientes de goles y factor cancha ($venueText)."
        }

        val confidenceJustification = buildString {
            append("Confianza $confidenceLevel respaldada por $dataDepth fuentes reales de ESPN")
            if (odds?.has1X2Odds == true) append(" (incluyendo probabilidades implícitas de mercado)")
            append(" con una brecha de $spreadGap pts porcentuales entre $home y $away.")
        }

        val tacticalSummary = buildString {
            append("Cálculo estadístico objetivo para $home vs $away en $venueText: ")
            append("el balance combinado de momios, tabla y racha reciente coloca a ")
            when {
                cHome >= cAway + 8 -> append("$home con mayor probabilidad ($cHome%)")
                cAway >= cHome + 8 -> append("$away con mejor perfil ($cAway%)")
                else -> append("ambos equipos en un cruce muy disputado ($cHome% vs $cAway%)")
            }
            append(". Marcador proyectado ${pred.topScoreline} y pick principal: $recommendedPick.")
        }

        val shortRestTeams = buildList {
            if (hRest?.isShortRest == true) add("$home (${hRest.daysSinceLastMatch} días)")
            if (aRest?.isShortRest == true) add("$away (${aRest.daysSinceLastMatch} días)")
        }
        val riskWarning = when {
            shortRestTeams.isNotEmpty() ->
                "⚠️ Descanso corto (< 4 días) detectado en ${shortRestTeams.joinToString(" y ")}: posible desgaste físico o rotación por doble jornada."
            match.homeInjuries.size + match.awayInjuries.size >= 4 ->
                "Múltiples bajas reportadas (${match.homeInjuries.size} en $home, ${match.awayInjuries.size} en $away) pueden alterar el once inicial y el ritmo."
            spreadGap <= 10 ->
                "Diferencia estrecha en probabilidades ($cHome% vs $cAway%): cualquier acción a balón parado o expulsión puede inclinar el marcador."
            else ->
                "Lectura estadística de referencia basada en históricos de ESPN; confirmar alineaciones oficiales antes del inicio."
        }

        return AiMatchAnalysis(
            headline = headline,
            recommendedPick = recommendedPick,
            confidenceLevel = confidenceLevel,
            confidenceJustification = confidenceJustification,
            calibratedHomeWinProb = cHome,
            calibratedDrawProb = cDraw,
            calibratedAwayWinProb = cAway,
            calibratedOver25Prob = cOver,
            calibratedUnder25Prob = cUnder,
            calibratedBttsProb = cBtts,
            offensiveDefensiveDiff = offensiveDefensiveDiff,
            injuriesImpactNote = injuriesImpactNote,
            goalsCornersTrendNote = goalsCornersTrendNote,
            projectedScore = pred.topScoreline,
            expectedCorners = expectedCorners,
            expectedFouls = expectedFouls,
            tacticalSummary = tacticalSummary,
            keyFactors = keyFactors,
            detectedKeyNewsFactors = detectedNews,
            marketSuggestions = marketSuggestions,
            riskWarning = riskWarning,
            liveMomentumNote = liveMomentumNote
        )
    }

    private fun buildPostMatchAnalysis(match: FootballMatch): AiMatchAnalysis {
        val home = match.homeTeam.shortName.ifBlank { match.homeTeam.name }
        val away = match.awayTeam.shortName.ifBlank { match.awayTeam.name }
        val hScore = match.homeTeam.score ?: 0
        val aScore = match.awayTeam.score ?: 0
        val finalScore = "$hScore - $aScore"
        val isAmerican = match.sport == SportMode.AMERICAN_FOOTBALL
        val venueText = match.formatVenueWithOwnership().ifBlank {
            if (match.isNeutralSite) "Sede Neutral" else "Casa de $home"
        }

        val outcomeHeadline = when {
            hScore > aScore -> "Resumen Final: $home superó $finalScore a $away"
            aScore > hScore -> "Resumen Final: $away se impuso $finalScore ante $home"
            else -> "Resumen Final: Empate $finalScore entre $home y $away"
        }

        val statVolumePoint = if (isAmerican) {
            val yds = match.stats.firstOrNull { it.key == "totalYards" }
            val turnovers = match.stats.firstOrNull { it.key == "turnovers" }
            val thirdDown = match.stats.firstOrNull { it.key == "thirdDownEff" }
            buildString {
                append("Volumen ofensivo: ")
                if (yds != null) {
                    append("$home sumó ${yds.homeDisplay} yds totales frente a ${yds.awayDisplay} yds de $away")
                } else {
                    append("$home cerró con $hScore pts ante $aScore pts de $away")
                }
                if (turnovers != null) {
                    append("; entregas de balón ${turnovers.homeDisplay}-${turnovers.awayDisplay}")
                }
                if (thirdDown != null) {
                    append(" y 3ra oportunidad ${thirdDown.homeDisplay} vs ${thirdDown.awayDisplay}")
                }
                append(".")
            }
        } else {
            val poss = match.stats.firstOrNull { it.key == "possessionPct" }
            val sot = match.stats.firstOrNull { it.key == "shotsOnTarget" }
            val shots = match.stats.firstOrNull { it.key == "totalShots" }
            val corners = match.stats.firstOrNull { it.key == "wonCorners" }
            val parts = listOfNotNull(
                poss?.let { "posesión ${it.homeDisplay}-${it.awayDisplay}" },
                sot?.let { "tiros al arco ${it.homeDisplay}-${it.awayDisplay}" },
                shots?.let { "remates totales ${it.homeDisplay}-${it.awayDisplay}" },
                corners?.let { "córners ${it.homeDisplay}-${it.awayDisplay}" }
            )
            if (parts.isNotEmpty()) {
                "Balance estadístico del partido ($home vs $away): ${parts.joinToString(", ")}."
            } else {
                "Desenlace en $venueText con marcador definitivo $home $finalScore $away (${match.statusDetail})."
            }
        }

        val scoringAndDisciplinePoint = if (isAmerican) {
            val qHome = match.homeTeam.quarterScores
            val qAway = match.awayTeam.quarterScores
            val tdCount = match.events.count { it.detailText.contains("touchdown", ignoreCase = true) }
            if (qHome.isNotEmpty() && qAway.isNotEmpty()) {
                "Parciales por cuarto ($home [${qHome.joinToString("-")}] vs $away [${qAway.joinToString("-")}]) con $tdCount anotaciones clave registradas en el flujo de juego."
            } else {
                "Flujo de anotación: $home totalizó $hScore puntos y $away $aScore puntos en $venueText."
            }
        } else {
            val goals = match.events.filter {
                it.kind == EventKind.GOAL || it.kind == EventKind.PENALTY_GOAL || it.kind == EventKind.OWN_GOAL
            }
            val redCards = match.events.filter { it.kind == EventKind.RED_CARD }
            val goalsText = if (goals.isNotEmpty()) {
                goals.take(5).joinToString(", ") {
                    val side = if (it.isHome) home else away
                    "${it.playerName.ifBlank { side }} ${it.minuteDisplay}"
                }
            } else {
                "sin goles en el marcador"
            }
            val redNote = if (redCards.isNotEmpty()) {
                " Además hubo ${redCards.size} tarjeta(s) roja(s) determinante(s)."
            } else {
                ""
            }
            "Momentos decisivos: goles de $goalsText.$redNote"
        }

        val pred = match.prediction
        val expectationPoint = buildString {
            append("Contraste frente al modelo previo: se proyectaba ${pred.homeWinProb}% $home")
            if (!isAmerican) append(" · ${pred.drawProb}% empate")
            append(" · ${pred.awayWinProb}% $away (esperado ${fmt1(pred.expectedHomeGoals)}-${fmt1(pred.expectedAwayGoals)}). ")
            val totalActual = hScore + aScore
            if (!isAmerican) {
                append(if (totalActual >= 3) "Se superó la línea de +2.5 goles ($totalActual totales)." else "Cerró por debajo de 2.5 goles ($totalActual totales).")
            } else {
                append("Total acumulado de $totalActual puntos en $venueText.")
            }
        }

        val executivePoints = listOf(statVolumePoint, scoringAndDisciplinePoint, expectationPoint)
        val summary = "$outcomeHeadline en $venueText. $statVolumePoint $scoringAndDisciplinePoint"

        return AiMatchAnalysis(
            headline = outcomeHeadline,
            recommendedPick = "Final: $home $finalScore $away",
            confidenceLevel = "Alto",
            confidenceJustification = "Resumen construido con cifras finales oficiales de ESPN.",
            calibratedHomeWinProb = pred.homeWinProb,
            calibratedDrawProb = pred.drawProb,
            calibratedAwayWinProb = pred.awayWinProb,
            calibratedOver25Prob = pred.over25Prob,
            calibratedUnder25Prob = 100 - pred.over25Prob,
            calibratedBttsProb = pred.bttsProb,
            offensiveDefensiveDiff = statVolumePoint,
            injuriesImpactNote = scoringAndDisciplinePoint,
            goalsCornersTrendNote = expectationPoint,
            projectedScore = finalScore,
            expectedCorners = "",
            expectedFouls = "",
            tacticalSummary = summary,
            keyFactors = executivePoints,
            detectedKeyNewsFactors = emptyList(),
            marketSuggestions = executivePoints,
            riskWarning = "",
            liveMomentumNote = "",
            isPostMatchReview = true,
            postMatchExecutivePoints = executivePoints
        )
    }

    fun buildLiveTacticalReading(match: FootballMatch): LiveTacticalPulseResult {
        val home = match.homeTeam.shortName.ifBlank { match.homeTeam.name }
        val away = match.awayTeam.shortName.ifBlank { match.awayTeam.name }
        val hScore = match.homeTeam.score ?: 0
        val aScore = match.awayTeam.score ?: 0
        val clock = match.clockDisplay.ifBlank {
            if (match.currentMinute > 0) "${match.currentMinute}'" else match.statusDetail
        }
        val mom = LiveMomentumCalculator.calculate(match)
        val isAmerican = match.sport == SportMode.AMERICAN_FOOTBALL
        val venueTag = if (match.isNeutralSite) "en sede neutral" else "en casa de $home"

        val bullet1 = if (isAmerican) {
            "Ritmo y dominio ($clock, $home $hScore-$aScore $away $venueTag): impulso actual ${mom.homePushPct}% $home vs ${mom.awayPushPct}% $away, con ${mom.homeTotalYards} vs ${mom.awayTotalYards} yardas totales y ${mom.homeFirstDowns} vs ${mom.awayFirstDowns} 1st downs."
        } else if (mom.hasLiveTelemetry) {
            "Ritmo y dominio ($clock, $home $hScore-$aScore $away $venueTag): posesión ${mom.homePossessionPct}%-${mom.awayPossessionPct}%, tiros al arco ${mom.homeShotsOnTarget}-${mom.awayShotsOnTarget} y córners ${mom.homeCorners}-${mom.awayCorners} (impulso ${mom.homePushPct}% vs ${mom.awayPushPct}%)."
        } else {
            "Estado actual ($clock, $venueTag): marcador $home $hScore - $aScore $away con balance estadístico de impulso ${mom.homePushPct}% vs ${mom.awayPushPct}%."
        }

        val lastEvent = match.events.filter { it.isKeyEvent }.ifEmpty { match.events }.firstOrNull()
        val bullet2 = when {
            mom.isHomeHighPressure ->
                "Presión inmediata: $home ejerce alta presión ofensiva (${mom.homePushPct}%)" +
                    (lastEvent?.let { "; última acción clave al ${it.minuteDisplay}: ${it.playerName.ifBlank { "jugada" }} (${it.detailText})." } ?: ".")
            mom.isAwayHighPressure ->
                "Presión inmediata: $away presiona con mayor peligro (${mom.awayPushPct}%)" +
                    (lastEvent?.let { "; última acción clave al ${it.minuteDisplay}: ${it.playerName.ifBlank { "jugada" }} (${it.detailText})." } ?: ".")
            lastEvent != null -> {
                val side = if (lastEvent.isHome) home else away
                "Acción reciente: ${lastEvent.minuteDisplay} [$side] ${lastEvent.playerName.ifBlank { "Evento" }} — ${lastEvent.detailText.ifBlank { "incidencia relevante" }}."
            }
            else ->
                "Desarrollo parejo sin picos extremos de asedio; ambos equipos mantienen orden táctico y control de espacios."
        }

        val diff = hScore - aScore
        val bullet3 = when {
            diff == 0 -> "Cierre proyectado: empate abierto ($hScore-$aScore); el siguiente gol o serie ofensiva puede resultar decisivo para inclinar el resultado."
            diff > 0 -> "Cierre proyectado: $home defiende ventaja de +$diff; se espera que $away adelante líneas buscando igualar y deje espacios al contragolpe."
            else -> "Cierre proyectado: $away sostiene ventaja de +${-diff}; $home está obligado a incrementar volumen ofensivo aprovechando el factor cancha."
        }

        val nowTime = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        return LiveTacticalPulseResult(
            headline = "Pulso Estadístico: ${match.homeTeam.abbreviation} vs ${match.awayTeam.abbreviation}",
            bullets = listOf(bullet1, bullet2, bullet3),
            generatedAtMinute = clock,
            generatedAtTime = nowTime
        )
    }

    fun buildChatReply(match: FootballMatch, question: String): String {
        val q = question.lowercase(Locale.getDefault())
        val home = match.homeTeam.shortName.ifBlank { match.homeTeam.name }
        val away = match.awayTeam.shortName.ifBlank { match.awayTeam.name }
        val pred = match.prediction
        val odds = match.marketOdds
        val hf = match.homeRecentForm
        val af = match.awayRecentForm
        val isAmerican = match.sport == SportMode.AMERICAN_FOOTBALL

        return when {
            "alineac" in q || "titular" in q || "once" in q || "formac" in q ->
                buildConfirmedLineupsChatReply(match)

            "lesion" in q || "baja" in q || "suspend" in q || "ausenc" in q ->
                buildInjuriesDetailedSummary(match)

            "gol" in q || "over" in q || "under" in q || "alta" in q || "baja" in q || "btts" in q || "ambos" in q || "punto" in q -> {
                val scenarios = buildPreMatchScenarios(match)
                "${scenarios.getOrNull(1).orEmpty()} ${scenarios.getOrNull(2).orEmpty()}".trim()
            }

            "racha" in q || "forma" in q || "ultim" in q || "últim" in q -> buildString {
                if (hf != null) append("$home llega con racha ${hf.vedFormString} (${fmt2(hf.avgGoalsScored)} GF/p y ${fmt2(hf.avgGoalsConceded)} GC/p). ")
                if (af != null) append("$away llega con racha ${af.vedFormString} (${fmt2(af.avgGoalsScored)} GF/p y ${fmt2(af.avgGoalsConceded)} GC/p). ")
                if (isEmpty()) append("No hay historial de últimos 5 encuentros cargado en ESPN para este cruce; referencia base: $home ${pred.homeWinProb}% vs $away ${pred.awayWinProb}%.")
            }.trim()

            "estadio" in q || "local" in q || "cancha" in q || "sede" in q -> {
                val venue = match.formatVenueWithOwnership().ifBlank { if (match.isNeutralSite) "Sede Neutral" else "Casa de $home" }
                "El encuentro se disputa en $venue. Probabilidades actuales: $home ${odds?.homeImpliedProbPct ?: pred.homeWinProb}% vs $away ${odds?.awayImpliedProbPct ?: pred.awayWinProb}%."
            }

            "momio" in q || "cuota" in q || "mercado" in q || "probab" in q || "gana" in q || "favorit" in q -> {
                val scenarios = buildPreMatchScenarios(match)
                scenarios.firstOrNull()
                    ?: "Probabilidad estimada: $home ${pred.homeWinProb}%${if (!isAmerican) " · Empate ${pred.drawProb}%" else ""} · $away ${pred.awayWinProb}%."
            }

            else -> {
                val scenarios = buildPreMatchScenarios(match)
                buildString {
                    append("Resumen estadístico de $home vs $away (datos ESPN):\n")
                    scenarios.forEach { s -> append("• $s\n") }
                }.trim()
            }
        }
    }

    fun buildWhatIfSimulation(match: FootballMatch, scenario: String): WhatIfSimulationResult {
        val isAmerican = match.sport == SportMode.AMERICAN_FOOTBALL
        val pred = match.prediction
        val mc = match.resolveMarketContext()
        val home = match.homeTeam.shortName.ifBlank { match.homeTeam.name }
        val away = match.awayTeam.shortName.ifBlank { match.awayTeam.name }
        val sLower = scenario.lowercase(Locale.getDefault())

        var hProb = pred.homeWinProb
        var dProb = if (isAmerican) 0 else pred.drawProb
        var aProb = pred.awayWinProb
        var expH = pred.expectedHomeGoals
        var expA = pred.expectedAwayGoals
        var overProb = if (isAmerican || mc.hasRealOverUnderFromEspn) mc.overProbPct else pred.over25Prob
        var secProb = if (isAmerican || mc.hasRealSpreadFromEspn) mc.favoriteSpreadCoverProbPct else pred.bttsProb
        val shifts = mutableListOf<String>()

        val affectsHome = home.lowercase(Locale.getDefault()) in sLower || "local" in sLower
        val affectsAway = away.lowercase(Locale.getDefault()) in sLower || "visit" in sLower

        when {
            "roja" in sLower || "expuls" in sLower -> {
                if (affectsAway && !affectsHome) {
                    hProb += 16; aProb -= 14; dProb -= 2
                    expH *= 1.22; expA *= 0.72
                    shifts.add("$home gana superioridad numérica (+16% de victoria)")
                    shifts.add("$away reduce volumen ofensivo esperado en ~28%")
                } else {
                    hProb -= 16; aProb += 14; dProb += 2
                    expH *= 0.72; expA *= 1.22
                    shifts.add("$home pierde equilibrio por inferioridad numérica (-16%)")
                    shifts.add("$away incrementa generación ofensiva esperada en ~22%")
                }
                overProb = (overProb + 6).coerceIn(10, 92)
            }

            "lesion" in sLower || "lesión" in sLower || "baja" in sLower || "ausenc" in sLower -> {
                if (affectsAway && !affectsHome) {
                    hProb += 9; aProb -= 8; dProb -= 1
                    expA *= 0.85
                    shifts.add("La ausencia clave en $away reduce su xG/producción ofensiva (-15%)")
                    shifts.add("$home mejora su control territorial (+9% de probabilidad)")
                } else {
                    hProb -= 9; aProb += 8; dProb += 1
                    expH *= 0.85
                    shifts.add("La baja en $home merma su pegada esperada (-15%)")
                    shifts.add("$away gana margen competitivo (+8% de probabilidad)")
                }
                overProb = (overProb - 5).coerceIn(10, 90)
                secProb = (secProb - 6).coerceIn(10, 90)
            }

            "lluvia" in sLower || "clima" in sLower || "viento" in sLower || "nieve" in sLower -> {
                expH *= 0.84; expA *= 0.84
                if (!isAmerican) dProb += 7
                hProb -= 4; aProb -= 3
                overProb = (overProb - 12).coerceIn(8, 88)
                secProb = (secProb - 8).coerceIn(8, 88)
                shifts.add("Condiciones climáticas adversas reducen precisión y ritmo (~16% menos producción)")
                shifts.add("Aumenta probabilidad de marcador corto y bajas de goles/puntos")
            }

            "gol temprano" in sLower || "anota primero" in sLower || "touchdown" in sLower -> {
                if (affectsAway && !affectsHome) {
                    aProb += 14; hProb -= 11; dProb -= 3
                    expA += if (isAmerican) 5.0 else 0.55
                    shifts.add("$away toma control del marcador desde el inicio (+14%)")
                } else {
                    hProb += 14; aProb -= 11; dProb -= 3
                    expH += if (isAmerican) 5.0 else 0.55
                    shifts.add("$home condiciona el guion al adelantarse temprano (+14%)")
                }
                overProb = (overProb + 11).coerceIn(12, 95)
                secProb = (secProb + 6).coerceIn(12, 95)
                shifts.add("El equipo en desventaja debe abrir espacios, elevando la proyección de totales")
            }

            else -> {
                hProb += 3; aProb -= 3
                shifts.add("Ajuste conservador sobre la línea base estadística de ESPN")
                shifts.add("Se mantiene la estructura competitiva principal con ligera variación en totales")
            }
        }

        val (normH, normD, normA) = normalize1x2(hProb, dProb, aProb, isAmerican)
        val roundH = (expH * 100.0).roundToInt() / 100.0
        val roundA = (expA * 100.0).roundToInt() / 100.0
        val scoreline = "${roundH.roundToInt()} - ${roundA.roundToInt()}"
        val adjustedPick = when {
            normH >= 52 -> "Victoria $home ($normH%)"
            normA >= 52 -> "Victoria $away ($normA%)"
            !isAmerican && overProb >= 58 -> "Más de 2.5 Goles ($overProb%)"
            else -> "Duelo ajustado ($home $normH% vs $away $normA%)"
        }

        return WhatIfSimulationResult(
            scenarioTitle = scenario.take(48),
            scenarioDescription = scenario,
            homeWinProb = normH,
            drawProb = normD,
            awayWinProb = normA,
            expectedHomeScore = roundH,
            expectedAwayScore = roundA,
            overProb = overProb.coerceIn(5, 95),
            secondaryMarketProb = secProb.coerceIn(5, 95),
            adjustedScoreline = scoreline,
            adjustedPick = adjustedPick,
            confidenceLabel = "Media",
            impactSummary = "Recalibración matemática local aplicada sobre los datos reales de ESPN: las probabilidades pasan a $home $normH%${if (!isAmerican) " · Empate $normD%" else ""} · $away $normA%, con marcador estimado $scoreline.",
            keyShifts = shifts.take(3)
        )
    }

    fun buildPlayerProjection(
        match: FootballMatch,
        player: FeaturedPlayerSummary
    ): AiPlayerProjection {
        val isAmerican = match.sport == SportMode.AMERICAN_FOOTBALL || player.sport == SportMode.AMERICAN_FOOTBALL
        val isGoalkeeper = player.position.uppercase() in setOf("POR", "GK", "G")
        val recent5 = player.recentMatches.take(5)
        val games = recent5.size.coerceAtLeast(player.seasonAppearances.coerceAtLeast(1))
        val oppName = if (player.isHome) match.awayTeam.shortName else match.homeTeam.shortName
        val oppStanding = if (player.isHome) match.awayStanding else match.homeStanding

        val projectedStatLine: String
        val propSuggestion: String
        val signals = mutableListOf<String>()

        if (isAmerican) {
            when (player.americanPosGroup()) {
                AmericanFootballPosGroup.QB -> {
                    val passYds = if (recent5.isNotEmpty()) recent5.sumOf { it.passingYards } else player.seasonPassingYards
                    val passTd = if (recent5.isNotEmpty()) recent5.sumOf { it.passingTouchdowns } else player.seasonPassingTouchdowns
                    val avgYds = passYds.toDouble() / games
                    val avgTd = passTd.toDouble() / games
                    projectedStatLine = "${avgYds.roundToInt()} yds pase, ${fmt1(avgTd)} TD estimados"
                    val line = ((avgYds - 10.0).coerceAtLeast(150.0) / 5.0).roundToInt() * 5.0 + 0.5
                    propSuggestion = "Más de ${fmt1(line)} Yardas por Pase"
                    signals.add("Promedio reciente de ${fmt1(avgYds)} yardas aéreas y ${fmt1(avgTd)} TD por partido")
                }

                AmericanFootballPosGroup.SKILL_OFFENSE -> {
                    val rushYds = if (recent5.isNotEmpty()) recent5.sumOf { it.rushingYards } else player.seasonRushingYards
                    val recYds = if (recent5.isNotEmpty()) recent5.sumOf { it.receivingYards } else player.seasonReceivingYards
                    val recs = if (recent5.isNotEmpty()) recent5.sumOf { it.receptions } else player.seasonReceptions
                    val avgTotal = (rushYds + recYds).toDouble() / games
                    val avgRecs = recs.toDouble() / games
                    projectedStatLine = "${avgTotal.roundToInt()} yds totales, ${fmt1(avgRecs)} recepciones"
                    propSuggestion = if (avgRecs >= 3.5) {
                        "Más de ${fmt1((avgRecs - 0.5).coerceAtLeast(2.5))} Recepciones"
                    } else {
                        "Más de ${((avgTotal * 0.85).coerceAtLeast(25.0)).roundToInt()}.5 Yardas Totales"
                    }
                    signals.add("Producción promedio de ${fmt1(avgTotal)} yardas combinadas por encuentro")
                }

                AmericanFootballPosGroup.DEFENSE -> {
                    val tackles = if (recent5.isNotEmpty()) recent5.sumOf { it.tackles } else player.seasonTackles
                    val sacks = if (recent5.isNotEmpty()) recent5.sumOf { it.sacks } else player.seasonSacks
                    val avgTkl = tackles.toDouble() / games
                    val avgSacks = sacks / games
                    projectedStatLine = "${fmt1(avgTkl)} tacleadas, ${fmt1(avgSacks)} sacks"
                    propSuggestion = "Más de ${fmt1((avgTkl - 0.5).coerceAtLeast(3.5))} Tacleadas Totales"
                    signals.add("Registro de ${fmt1(avgTkl)} tacleadas y ${fmt1(avgSacks)} sacks por partido")
                }

                AmericanFootballPosGroup.SPECIAL_OTHER -> {
                    projectedStatLine = "Participación constante en equipos especiales"
                    propSuggestion = "Aporte en jugadas clave"
                    signals.add("Rol estable dentro de la rotación de ${player.teamName}")
                }
            }
        } else if (isGoalkeeper) {
            val saves = if (recent5.isNotEmpty()) recent5.sumOf { it.saves } else player.seasonSaves
            val avgSaves = saves.toDouble() / games
            projectedStatLine = "${fmt1(avgSaves)} atajadas proyectadas"
            propSuggestion = "Más de ${fmt1((avgSaves - 0.5).coerceAtLeast(1.5))} Atajadas"
            signals.add("Promedia ${fmt1(avgSaves)} atajadas por partido en sus registros recientes")
        } else {
            val shots = if (recent5.isNotEmpty()) recent5.sumOf { it.shots } else player.seasonShots
            val sot = if (recent5.isNotEmpty()) recent5.sumOf { it.shotsOnTarget } else player.seasonShotsOnTarget
            val goals = if (recent5.isNotEmpty()) recent5.sumOf { it.goals } else player.seasonGoals
            val avgShots = shots.toDouble() / games
            val avgSot = sot.toDouble() / games
            val avgGoals = goals.toDouble() / games
            projectedStatLine = "${fmt1(avgShots)} tiros (${fmt1(avgSot)} al arco), ${fmt2(avgGoals)} goles/p"
            propSuggestion = when {
                avgSot >= 1.1 -> "Más de 0.5 Tiros al Arco"
                avgShots >= 1.8 -> "Más de 1.5 Tiros Totales"
                else -> "Participación ofensiva activa"
            }
            signals.add("Temporada: ${player.seasonGoals} goles y ${player.seasonAssists} asistencias en ${player.seasonAppearances} PJ")
            if (recent5.isNotEmpty()) {
                signals.add("Últimos ${recent5.size} partidos: $goals goles, $shots tiros ($sot al arco)")
            }
        }

        if (oppStanding != null) {
            signals.add("Rival $oppName (#${oppStanding.rank}) concede ${fmt2(oppStanding.goalsAgainstPerGame)} por partido")
        }

        return AiPlayerProjection(
            headline = "Proyección Estadística: ${player.shortName} vs $oppName",
            projectedStatLine = projectedStatLine,
            propSuggestion = propSuggestion,
            confidenceLevel = if (recent5.size >= 3) "Media-Alta" else "Media",
            analysisSummary = "Estimación calculada directamente a partir de los promedios reales de ${player.name} (${player.position.ifBlank { "JUG" }}) en ESPN y el perfil defensivo de $oppName.",
            keySignals = signals.take(3),
            riskNote = "Sujeto a confirmación del once titular, carga de minutos y desarrollo del marcador."
        )
    }

    fun buildTop3Comparison(
        match: FootballMatch,
        pairs: List<Top3PlayerPair>
    ): Top3ComparisonAiResult {
        val home = match.homeTeam.shortName.ifBlank { match.homeTeam.name }
        val away = match.awayTeam.shortName.ifBlank { match.awayTeam.name }
        return Top3ComparisonAiResult(
            summaryHeadline = "Comparativa estadística Top 3: $home vs $away",
            duels = pairs.map { it.baselineInsight },
            isAiGenerated = false
        )
    }

    fun buildFavoriteTeamSummary(calendar: FavoriteTeamCalendarData): FavoriteTeamAiSummary {
        val team = calendar.team.shortName.ifBlank { calendar.team.name }
        val wins = calendar.recentMatches.count { it.resultLetter == "G" || it.resultLetter == "V" }
        val losses = calendar.recentMatches.count { it.resultLetter == "P" || it.resultLetter == "D" }
        val badge = when {
            wins >= 4 -> "En Racha"
            wins >= 2 && losses <= 1 -> "Sólido"
            losses >= 3 -> "En Alerta"
            else -> "Irregular"
        }

        val summary = if (calendar.recentMatches.isNotEmpty()) {
            "$team registra racha ${calendar.streakDisplay} en sus últimos ${calendar.recentMatches.size} partidos, " +
                "promediando ${fmt2(calendar.avgGoalsFor)} goles a favor y ${fmt2(calendar.avgGoalsAgainst)} en contra por encuentro."
        } else {
            "$team se prepara para su calendario oficial con seguimiento activo en TactiQ AI."
        }

        val nextFixture = calendar.upcomingMatches.firstOrNull()
        val nextOutlook = if (nextFixture != null) {
            val rival = if (nextFixture.isHome) nextFixture.awayTeamName else nextFixture.homeTeamName
            val cond = if (nextFixture.isHome) "en casa" else "de visita"
            "Próximo reto: $cond frente a $rival (${nextFixture.leagueName}) el ${nextFixture.localDateDisplay} a las ${nextFixture.localTimeDisplay}."
        } else {
            "Sin próximo compromiso confirmado todavía en el calendario de ESPN."
        }

        val keyDataPoint = if (calendar.streakDisplay.isNotBlank()) {
            "Racha ${calendar.streakDisplay} • ${fmt2(calendar.avgGoalsFor)} GF/p vs ${fmt2(calendar.avgGoalsAgainst)} GC/p"
        } else {
            "${calendar.upcomingMatches.size} próximos encuentros programados"
        }

        return FavoriteTeamAiSummary(
            headline = "Momento estadístico de $team",
            formMomentumBadge = badge,
            summary = summary,
            nextMatchOutlook = nextOutlook,
            keyDataPoint = keyDataPoint
        )
    }

    private fun buildInjuriesShortSummary(match: FootballMatch): String {
        val home = match.homeTeam.shortName.ifBlank { match.homeTeam.name }
        val away = match.awayTeam.shortName.ifBlank { match.awayTeam.name }
        val hCount = match.homeInjuries.size
        val aCount = match.awayInjuries.size
        return when {
            hCount == 0 && aCount == 0 -> "Sin bajas confirmadas reportadas en ESPN."
            hCount > 0 && aCount > 0 -> "Bajas reportadas: $hCount en $home y $aCount en $away."
            hCount > 0 -> "Bajas reportadas: $hCount en $home (${match.homeInjuries.take(2).joinToString { it.playerName }})."
            else -> "Bajas reportadas: $aCount en $away (${match.awayInjuries.take(2).joinToString { it.playerName }})."
        }
    }

    private fun buildInjuriesDetailedSummary(match: FootballMatch): String {
        val home = match.homeTeam.shortName.ifBlank { match.homeTeam.name }
        val away = match.awayTeam.shortName.ifBlank { match.awayTeam.name }
        if (match.homeInjuries.isEmpty() && match.awayInjuries.isEmpty()) {
            return "Sin bajas médicas o suspensiones confirmadas actualmente en el reporte oficial de ESPN para ambos planteles."
        }
        val hPart = if (match.homeInjuries.isNotEmpty()) {
            "$home (${match.homeInjuries.size}): " + match.homeInjuries.take(4).joinToString(", ") { "${it.playerName} (${it.status.label})" }
        } else "$home: sin bajas reportadas"
        val aPart = if (match.awayInjuries.isNotEmpty()) {
            "$away (${match.awayInjuries.size}): " + match.awayInjuries.take(4).joinToString(", ") { "${it.playerName} (${it.status.label})" }
        } else "$away: sin bajas reportadas"
        return "$hPart. $aPart."
    }

    private fun buildConfirmedLineupsShortNote(match: FootballMatch): String {
        if (!match.hasConfirmedLineups()) return ""
        val parts = mutableListOf<String>()
        if (match.homeLineup.hasConfirmedStarters()) {
            val form = match.homeLineup?.formation?.takeIf { it.isNotBlank() && it != "Depth Chart" }
                ?.let { " ($it)" }
                .orEmpty()
            parts.add("${match.homeTeam.shortName}$form")
        }
        if (match.awayLineup.hasConfirmedStarters()) {
            val form = match.awayLineup?.formation?.takeIf { it.isNotBlank() && it != "Depth Chart" }
                ?.let { " ($it)" }
                .orEmpty()
            parts.add("${match.awayTeam.shortName}$form")
        }
        return if (parts.isEmpty()) "" else "XI Titular confirmado en ESPN para ${parts.joinToString(" y ")}."
    }

    private fun buildConfirmedLineupsChatReply(match: FootballMatch): String {
        val home = match.homeTeam.shortName.ifBlank { match.homeTeam.name }
        val away = match.awayTeam.shortName.ifBlank { match.awayTeam.name }
        if (!match.hasConfirmedLineups()) {
            return "ESPN aún no ha publicado las alineaciones titulares confirmadas para $home vs $away. Suele confirmarlas alrededor de 60 minutos antes del inicio."
        }
        val sb = StringBuilder()
        if (match.homeLineup.hasConfirmedStarters()) {
            val lu = match.homeLineup!!
            val form = lu.formation.takeIf { it.isNotBlank() && it != "Depth Chart" }?.let { " ($it)" }.orEmpty()
            val names = lu.players.filter { it.isStarter }.joinToString(", ") { it.name }
            sb.appendLine("✅ $home$form: $names")
        } else {
            sb.appendLine("• $home: XI titular aún pendiente de confirmación.")
        }
        if (match.awayLineup.hasConfirmedStarters()) {
            val lu = match.awayLineup!!
            val form = lu.formation.takeIf { it.isNotBlank() && it != "Depth Chart" }?.let { " ($it)" }.orEmpty()
            val names = lu.players.filter { it.isStarter }.joinToString(", ") { it.name }
            sb.appendLine("✅ $away$form: $names")
        } else {
            sb.appendLine("• $away: XI titular aún pendiente de confirmación.")
        }
        return sb.toString().trim()
    }

    private fun normalize1x2(
        rawHome: Int,
        rawDraw: Int,
        rawAway: Int,
        isAmerican: Boolean
    ): Triple<Int, Int, Int> {
        var h = rawHome.coerceIn(1, 98)
        var d = if (isAmerican) 0 else rawDraw.coerceIn(1, 90)
        var a = rawAway.coerceIn(1, 98)
        val total = (h + d + a).coerceAtLeast(1)
        if (total != 100) {
            h = ((h * 100.0) / total).roundToInt().coerceIn(1, 98)
            d = if (isAmerican) 0 else ((d * 100.0) / total).roundToInt().coerceIn(1, (98 - h).coerceAtLeast(1))
            a = (100 - h - d).coerceAtLeast(1)
            if (h + d + a != 100) {
                h = (100 - d - a).coerceAtLeast(1)
            }
        }
        return Triple(h, d, a)
    }
}
