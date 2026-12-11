package com.example.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.roundToInt

internal object AmericanFootballParser {

    fun parseScoreboardEvent(
        ev: JSONObject,
        leagueSlug: String,
        leagueName: String,
        parseIso: (String) -> Long?,
        formatLocal: (String, Long) -> Pair<String, String>
    ): FootballMatch? {
        val id = ev.optString("id").takeIf { it.isNotBlank() } ?: return null
        val comp = ev.optJSONArray("competitions")?.optJSONObject(0) ?: return null
        val dateIso = ev.optString("date").ifBlank { comp.optString("date") }
        val dateEpochMs = parseIso(dateIso) ?: 0L
        val (localTime, localDate) = formatLocal(dateIso, dateEpochMs)
        val statusObj = comp.optJSONObject("status") ?: ev.optJSONObject("status")
        val statusType = statusObj?.optJSONObject("type")
        val stateStr = statusType?.optString("state") ?: "pre"
        val status = when (stateStr.lowercase()) {
            "in" -> MatchStatus.LIVE
            "post" -> MatchStatus.POST
            else -> MatchStatus.PRE
        }

        val period = statusObj?.optInt("period", 1) ?: 1
        val rawDetail = statusType?.optString("shortDetail").orEmpty().ifBlank {
            statusType?.optString("detail").orEmpty()
        }
        val clockDisplay = statusObj?.optString("displayClock").orEmpty()
        val elapsedMinutes = computeElapsedMinutes(status, period, clockDisplay)
        val statusDetail = translateNflStatus(status, period, rawDetail, clockDisplay, localTime)

        val venue = comp.optJSONObject("venue")?.optString("fullName").orEmpty()
        val isNeutralSite = comp.optBoolean("neutralSite", false)
        val competitors = comp.optJSONArray("competitors") ?: return null
        if (competitors.length() < 2) return null

        var homeComp: JSONObject? = null
        var awayComp: JSONObject? = null
        for (i in 0 until competitors.length()) {
            val c = competitors.optJSONObject(i) ?: continue
            if (c.optString("homeAway") == "home") homeComp = c else awayComp = c
        }
        if (homeComp == null || awayComp == null) {
            homeComp = competitors.optJSONObject(0)
            awayComp = competitors.optJSONObject(1)
        }
        if (homeComp == null || awayComp == null) return null

        val homeTeam = parseCompetitor(homeComp, status != MatchStatus.PRE)
        val awayTeam = parseCompetitor(awayComp, status != MatchStatus.PRE)
        val situation = parseSituation(
            sit = comp.optJSONObject("situation"),
            quarter = period,
            homeId = homeTeam.id,
            awayId = awayTeam.id,
            homeAbbr = homeTeam.abbreviation,
            awayAbbr = awayTeam.abbreviation
        )
        val oddsArr = comp.optJSONArray("odds")
        val (oddsDetails, spreadLine, overUnderLine) = extractOddsLines(
            oddsArr = oddsArr,
            homeAbbr = homeTeam.abbreviation,
            awayAbbr = awayTeam.abbreviation
        )
        val marketOdds = EspnMarketOddsParser.parse(
            odds = oddsArr,
            isAmericanFootball = true,
            homeAbbr = homeTeam.abbreviation,
            awayAbbr = awayTeam.abbreviation,
            homeName = homeTeam.shortName,
            awayName = awayTeam.shortName
        )
        val (stageLabel, isKnockout) = extractPlayoffStage(ev, comp, null)
        val broadcastChannels = EspnBroadcastParser.parse(comp)

        val pred = AmericanFootballPredictionEngine.calculatePrediction(
            homeTeam = homeTeam,
            awayTeam = awayTeam,
            homeStanding = null,
            awayStanding = null,
            status = status,
            elapsedMinutes = elapsedMinutes,
            liveStats = emptyList(),
            situation = situation,
            marketOdds = marketOdds
        )

        return FootballMatch(
            id = id,
            leagueSlug = leagueSlug,
            leagueName = leagueName,
            dateIso = dateIso,
            dateEpochMs = dateEpochMs,
            localTimeDisplay = localTime,
            localDateDisplay = localDate,
            status = status,
            statusDetail = statusDetail,
            clockDisplay = if (clockDisplay.isNotBlank()) "Q$period $clockDisplay" else "${elapsedMinutes}'",
            currentMinute = elapsedMinutes,
            venue = venue,
            isNeutralSite = isNeutralSite,
            homeTeam = homeTeam,
            awayTeam = awayTeam,
            prediction = pred,
            oddsDetails = oddsDetails,
            spreadLine = spreadLine,
            overUnderLine = overUnderLine,
            marketOdds = marketOdds,
            stageLabel = stageLabel,
            isKnockoutStage = isKnockout,
            broadcastChannels = broadcastChannels,
            sport = SportMode.AMERICAN_FOOTBALL,
            gridironSituation = situation
        )
    }

    fun parseSummary(
        root: JSONObject,
        leagueSlug: String,
        eventId: String,
        standings: List<StandingRow>,
        parseIso: (String) -> Long?,
        formatLocal: (String, Long) -> Pair<String, String>
    ): FootballMatch? {
        val header = root.optJSONObject("header") ?: return null
        val comp = header.optJSONArray("competitions")?.optJSONObject(0) ?: return null
        val headerLeague = header.optJSONObject("league")
        val resolvedSlug = headerLeague?.optString("slug")?.takeIf { it.isNotBlank() } ?: leagueSlug
        val leagueName = headerLeague?.optString("name")?.takeIf { it.isNotBlank() }
            ?: SupportedLeagues.bySlug(resolvedSlug).name

        val dateIso = comp.optString("date").ifBlank { header.optString("date") }
        val dateEpochMs = parseIso(dateIso) ?: 0L
        val (localTime, localDate) = formatLocal(dateIso, dateEpochMs)

        val statusObj = comp.optJSONObject("status")
        val statusType = statusObj?.optJSONObject("type")
        val stateStr = statusType?.optString("state") ?: "pre"
        val status = when (stateStr.lowercase()) {
            "in" -> MatchStatus.LIVE
            "post" -> MatchStatus.POST
            else -> MatchStatus.PRE
        }
        val period = statusObj?.optInt("period", 1) ?: 1
        val rawDetail = statusType?.optString("shortDetail").orEmpty()
        val clockDisplay = statusObj?.optString("displayClock").orEmpty()
        val elapsedMinutes = computeElapsedMinutes(status, period, clockDisplay)
        val statusDetail = translateNflStatus(status, period, rawDetail, clockDisplay, localTime)

        val competitors = comp.optJSONArray("competitors") ?: return null
        var homeComp: JSONObject? = null
        var awayComp: JSONObject? = null
        for (i in 0 until competitors.length()) {
            val c = competitors.optJSONObject(i) ?: continue
            if (c.optString("homeAway") == "home") homeComp = c else awayComp = c
        }
        if (homeComp == null || awayComp == null) return null

        val homeTeam = parseCompetitor(homeComp, status != MatchStatus.PRE)
        val awayTeam = parseCompetitor(awayComp, status != MatchStatus.PRE)

        val embeddedStandings = parseStandings(root.toString())
        val allStandings = if (embeddedStandings.isEmpty()) standings else (standings + embeddedStandings)
        val homeStanding = allStandings.find { it.teamId == homeTeam.id || it.teamName.equals(homeTeam.name, true) }
        val awayStanding = allStandings.find { it.teamId == awayTeam.id || it.teamName.equals(awayTeam.name, true) }

        val gameInfo = root.optJSONObject("gameInfo")
        val venue = gameInfo?.optJSONObject("venue")?.optString("fullName").orEmpty()
            .ifBlank { comp.optJSONObject("venue")?.optString("fullName").orEmpty() }
        val isNeutralSite = comp.optBoolean("neutralSite", false) ||
            (gameInfo?.optBoolean("neutralSite", false) == true)
        val attendance = gameInfo?.optInt("attendance", 0) ?: 0
        val referee = gameInfo?.optJSONArray("officials")?.optJSONObject(0)?.optString("displayName").orEmpty()
        val oddsSource = root.optJSONArray("pickcenter")
            ?: root.optJSONArray("odds")
            ?: comp.optJSONArray("odds")
        val (oddsDetails, spreadLine, overUnderLine) = extractOddsLines(
            oddsArr = oddsSource,
            homeAbbr = homeTeam.abbreviation,
            awayAbbr = awayTeam.abbreviation
        )
        val marketOdds = EspnMarketOddsParser.parse(
            pickcenter = root.optJSONArray("pickcenter"),
            odds = root.optJSONArray("odds") ?: comp.optJSONArray("odds"),
            isAmericanFootball = true,
            homeAbbr = homeTeam.abbreviation,
            awayAbbr = awayTeam.abbreviation,
            homeName = homeTeam.shortName,
            awayName = awayTeam.shortName
        )

        val stats = parseBoxscoreTeamStats(root.optJSONObject("boxscore"), homeTeam.id, awayTeam.id)
        val events = parseScoringAndDriveEvents(root, homeTeam.id, awayTeam.id)
        val situation = parseSituationFromSummary(root, period, homeTeam.id, awayTeam.id, homeTeam.abbreviation, awayTeam.abbreviation)
        val (stageLabel, isKnockout) = extractPlayoffStage(null, comp, header)
        val broadcastChannels = EspnBroadcastParser.parse(comp, root)

        val pred = AmericanFootballPredictionEngine.calculatePrediction(
            homeTeam = homeTeam,
            awayTeam = awayTeam,
            homeStanding = homeStanding,
            awayStanding = awayStanding,
            status = status,
            elapsedMinutes = elapsedMinutes,
            liveStats = stats,
            situation = situation,
            marketOdds = marketOdds
        )

        return FootballMatch(
            id = eventId,
            leagueSlug = resolvedSlug,
            leagueName = leagueName,
            dateIso = dateIso,
            dateEpochMs = dateEpochMs,
            localTimeDisplay = localTime,
            localDateDisplay = localDate,
            status = status,
            statusDetail = statusDetail,
            clockDisplay = if (clockDisplay.isNotBlank()) "Q$period $clockDisplay" else "${elapsedMinutes}'",
            currentMinute = elapsedMinutes,
            venue = venue,
            isNeutralSite = isNeutralSite,
            homeTeam = homeTeam,
            awayTeam = awayTeam,
            stats = stats,
            events = events,
            prediction = pred,
            homeStanding = homeStanding,
            awayStanding = awayStanding,
            referee = referee,
            attendance = attendance,
            oddsDetails = oddsDetails,
            spreadLine = spreadLine,
            overUnderLine = overUnderLine,
            marketOdds = marketOdds,
            stageLabel = stageLabel,
            isKnockoutStage = isKnockout,
            broadcastChannels = broadcastChannels,
            sport = SportMode.AMERICAN_FOOTBALL,
            gridironSituation = situation
        )
    }

    private fun parseCompetitor(comp: JSONObject, includeScore: Boolean): TeamSummary {
        val teamObj = comp.optJSONObject("team")
        val id = teamObj?.optString("id")?.ifBlank { comp.optString("id") } ?: comp.optString("id")
        val name = teamObj?.optString("displayName").orEmpty().ifBlank { teamObj?.optString("name").orEmpty() }
        val shortName = teamObj?.optString("shortDisplayName").orEmpty()
            .ifBlank { teamObj?.optString("nickname").orEmpty() }
            .ifBlank { name }
        val abbr = teamObj?.optString("abbreviation").orEmpty().ifBlank { shortName.take(3).uppercase() }
        val logo = teamObj?.optString("logo").orEmpty().ifBlank {
            teamObj?.optJSONArray("logos")?.optJSONObject(0)?.optString("href").orEmpty()
        }
        val color = teamObj?.optString("color").orEmpty().ifBlank { "00E676" }
        val record = comp.optJSONArray("record")?.optJSONObject(0)?.optString("summary").orEmpty()
            .ifBlank { comp.optJSONArray("records")?.optJSONObject(0)?.optString("summary").orEmpty() }
        val scoreVal = if (includeScore) {
            comp.optString("score").toIntOrNull() ?: comp.optJSONObject("score")?.optString("displayValue")?.toIntOrNull()
        } else null
        val quarterScores = if (includeScore) {
            val ls = comp.optJSONArray("linescores")
            if (ls != null) {
                (0 until ls.length()).mapNotNull { idx ->
                    val item = ls.optJSONObject(idx) ?: return@mapNotNull null
                    val v = item.optDouble("value", Double.NaN)
                    if (!v.isNaN()) v.roundToInt()
                    else item.optString("displayValue").trim().toIntOrNull()
                }
            } else emptyList()
        } else emptyList()
        return TeamSummary(
            id = id,
            name = name,
            shortName = shortName,
            abbreviation = abbr,
            logoUrl = logo,
            colorHex = color,
            recordSummary = record,
            score = scoreVal,
            quarterScores = quarterScores
        )
    }

    private fun extractOddsLines(
        oddsArr: JSONArray?,
        homeAbbr: String,
        awayAbbr: String
    ): Triple<String, String, String> {
        val oddsObj = oddsArr?.optJSONObject(0) ?: return Triple("", "", "")
        val details = oddsObj.optString("details").trim()
        val spreadVal = oddsObj.optDouble("spread", Double.NaN)
        val overUnderVal = oddsObj.optDouble("overUnder", Double.NaN)

        fun fmtLine(v: Double): String {
            val rounded = (v * 10.0).roundToInt() / 10.0
            return if (rounded % 1.0 == 0.0) rounded.toInt().toString() else String.format(Locale.US, "%.1f", rounded)
        }

        val spreadLine = when {
            details.isNotBlank() && !details.equals("EVEN", ignoreCase = true) -> details
            details.equals("EVEN", ignoreCase = true) -> "PK (Empate)"
            !spreadVal.isNaN() && spreadVal != 0.0 -> {
                if (spreadVal < 0) "$homeAbbr ${fmtLine(spreadVal)}" else "$awayAbbr -${fmtLine(spreadVal)}"
            }
            else -> ""
        }
        val overUnderLine = if (!overUnderVal.isNaN() && overUnderVal > 0.0) {
            "O/U ${fmtLine(overUnderVal)}"
        } else ""
        val combined = listOfNotNull(
            spreadLine.takeIf { it.isNotBlank() },
            overUnderLine.takeIf { it.isNotBlank() }
        ).joinToString(" • ")
        return Triple(combined, spreadLine, overUnderLine)
    }

    private fun parseSituation(
        sit: JSONObject?,
        quarter: Int,
        homeId: String,
        awayId: String,
        homeAbbr: String,
        awayAbbr: String
    ): GridironSituation? {
        if (sit == null) return null
        val possId = sit.optString("possession").ifBlank {
            sit.optJSONObject("possession")?.optString("id").orEmpty()
        }
        val possIsHome = when (possId) {
            homeId -> true
            awayId -> false
            else -> true
        }
        val down = sit.optInt("down", 0)
        val distance = sit.optInt("distance", 10)
        val rawYard = sit.optInt("yardLine", 50).coerceIn(0, 100)
        // ESPN scoreboard situation.yardLine is yards to opponent's goal line (0..100). Convert to 0..100 from Home End Zone:
        val fromHomeGoal = if (possIsHome) (100 - rawYard).coerceIn(1, 99) else rawYard.coerceIn(1, 99)
        val rawDownText = sit.optString("shortDownDistanceText").ifBlank { sit.optString("downDistanceText") }
        val downText = if (rawDownText.isNotBlank()) {
            PlayByPlayTranslator.translateDownAndDistance(rawDownText)
        } else if (down in 1..4) {
            formatOrdinalDown(down, distance, rawYard)
        } else {
            ""
        }
        val possText = sit.optString("possessionText").trim()
        val lastPlay = PlayByPlayTranslator.translateAmericanPlayText(
            sit.optJSONObject("lastPlay")?.optString("text").orEmpty()
        )
        val isRedZone = sit.optBoolean("isRedZone", false) || rawYard <= 20
        val yardDisplay = possText.ifBlank {
            val sideAbbr = if (rawYard <= 50) {
                if (possIsHome) awayAbbr else homeAbbr
            } else {
                if (possIsHome) homeAbbr else awayAbbr
            }
            val displayYd = if (rawYard <= 50) rawYard else 100 - rawYard
            "$sideAbbr $displayYd"
        }

        return GridironSituation(
            quarter = quarter,
            down = down,
            distance = distance,
            yardLineFromHomeGoal = fromHomeGoal,
            possessionTeamId = possId,
            possessionIsHome = possIsHome,
            isRedZone = isRedZone,
            downDistanceText = downText,
            lastPlayText = lastPlay,
            yardLineDisplay = yardDisplay
        )
    }

    private fun parseSituationFromSummary(
        root: JSONObject,
        quarter: Int,
        homeId: String,
        awayId: String,
        homeAbbr: String,
        awayAbbr: String
    ): GridironSituation? {
        val curDrive = root.optJSONObject("drives")?.optJSONObject("current")
        val plays = curDrive?.optJSONArray("plays")
        val lastPlayObj = if (plays != null && plays.length() > 0) plays.optJSONObject(plays.length() - 1) else null
        val teamId = curDrive?.optJSONObject("team")?.optString("id").orEmpty()
        val possIsHome = when (teamId) {
            homeId -> true
            awayId -> false
            else -> true
        }
        val endObj = lastPlayObj?.optJSONObject("end") ?: lastPlayObj?.optJSONObject("start")
        val down = endObj?.optInt("down", 0) ?: 0
        val distance = endObj?.optInt("distance", 10) ?: 10
        val yardsToEndzone = endObj?.optInt("yardsToEndzone", 50)?.coerceIn(0, 100) ?: 50
        val fromHomeGoal = if (possIsHome) (100 - yardsToEndzone).coerceIn(1, 99) else yardsToEndzone.coerceIn(1, 99)
        val rawText = lastPlayObj?.optString("text").orEmpty()
        val text = PlayByPlayTranslator.translateAmericanPlayText(rawText)
        val rawDownText = endObj?.optString("shortDownDistanceText").orEmpty()
            .ifBlank { endObj?.optString("downDistanceText").orEmpty() }
        val downText = if (rawDownText.isNotBlank()) {
            PlayByPlayTranslator.translateDownAndDistance(rawDownText)
        } else if (down in 1..4) {
            formatOrdinalDown(down, distance, yardsToEndzone)
        } else {
            ""
        }
        if (down == 0 && text.isBlank()) return null
        val possText = endObj?.optString("possessionText").orEmpty().ifBlank {
            val sideAbbr = if (yardsToEndzone <= 50) {
                if (possIsHome) awayAbbr else homeAbbr
            } else {
                if (possIsHome) homeAbbr else awayAbbr
            }
            val displayYd = if (yardsToEndzone <= 50) yardsToEndzone else 100 - yardsToEndzone
            "$sideAbbr $displayYd"
        }

        return GridironSituation(
            quarter = quarter,
            down = down,
            distance = distance,
            yardLineFromHomeGoal = fromHomeGoal,
            possessionTeamId = teamId,
            possessionIsHome = possIsHome,
            isRedZone = yardsToEndzone <= 20,
            downDistanceText = downText,
            lastPlayText = text,
            yardLineDisplay = possText
        )
    }

    private fun formatOrdinalDown(down: Int, distance: Int, yardsToEndzone: Int): String =
        PlayByPlayTranslator.formatSpanishDown(down, distance, yardsToEndzone)

    private fun parseBoxscoreTeamStats(
        boxscore: JSONObject?,
        homeId: String,
        awayId: String
    ): List<MatchStatItem> {
        val teams = boxscore?.optJSONArray("teams") ?: return emptyList()
        var homeStats: JSONArray? = null
        var awayStats: JSONArray? = null
        for (i in 0 until teams.length()) {
            val t = teams.optJSONObject(i) ?: continue
            val tId = t.optJSONObject("team")?.optString("id").orEmpty()
            val ha = t.optString("homeAway")
            when {
                tId == homeId || ha == "home" -> homeStats = t.optJSONArray("statistics")
                tId == awayId || ha == "away" -> awayStats = t.optJSONArray("statistics")
            }
        }
        if (homeStats == null || awayStats == null) return emptyList()

        fun mapStats(arr: JSONArray): Map<String, String> {
            val m = mutableMapOf<String, String>()
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val name = item.optString("name")
                val valStr = item.optString("displayValue")
                if (name.isNotBlank() && valStr.isNotBlank()) m[name] = valStr
            }
            return m
        }

        val hMap = mapStats(homeStats)
        val aMap = mapStats(awayStats)

        val desired = listOf(
            Triple("totalYards", "totalYards", "Yardas Totales"),
            Triple("netPassingYards", "netPassingYards", "Yardas por Pase (Aéreo)"),
            Triple("yardsPerPass", "yardsPerPass", "Yardas por Pase (Eficiencia)"),
            Triple("completionAttempts", "completionAttempts", "Pases Completos / Intentos"),
            Triple("rushingYards", "rushingYards", "Yardas Terrestres"),
            Triple("yardsPerRushAttempt", "yardsPerRushAttempt", "Yardas por Acarreo"),
            Triple("firstDowns", "firstDowns", "Primeras Oportunidades (1st Downs)"),
            Triple("thirdDownEff", "thirdDownEff", "Efectividad 3ra Oportunidad"),
            Triple("fourthDownEff", "fourthDownEff", "Efectividad 4ta Oportunidad"),
            Triple("redZoneAttempts", "redZoneAttempts", "Zona Roja (TD / Viajes)"),
            Triple("turnovers", "turnovers", "Pérdidas de Balón (Turnovers)"),
            Triple("interceptions", "interceptions", "Intercepciones Lanzadas"),
            Triple("fumblesLost", "fumblesLost", "Balones Sueltos Perdidos"),
            Triple("sacksYardsLost", "sacksYardsLost", "Capturas Recibidas (Sacks)"),
            Triple("totalPenaltiesYards", "totalPenaltiesYards", "Castigos - Yardas"),
            Triple("possessionTime", "possessionTime", "Tiempo de Posesión")
        )

        return desired.mapNotNull { (key, espnKey, label) ->
            val hd = hMap[espnKey] ?: return@mapNotNull null
            val ad = aMap[espnKey] ?: "0"
            MatchStatItem(
                key = key,
                label = label,
                homeDisplay = hd,
                awayDisplay = ad,
                homeValue = extractNumericMetric(espnKey, hd),
                awayValue = extractNumericMetric(espnKey, ad)
            )
        }
    }

    fun parseTeamSeasonEfficiencyStats(homeJson: String?, awayJson: String?): List<MatchStatItem> {
        fun extractStatMap(raw: String?): Map<String, Pair<String, Float>> {
            if (raw.isNullOrBlank()) return emptyMap()
            val root = runCatching { JSONObject(raw) }.getOrNull() ?: return emptyMap()
            val categories = root.optJSONObject("results")?.optJSONObject("stats")?.optJSONArray("categories")
                ?: root.optJSONArray("splits")?.optJSONObject(0)?.optJSONArray("categories")
                ?: root.optJSONObject("statistics")?.optJSONObject("splits")?.optJSONArray("categories")
                ?: return emptyMap()
            val map = mutableMapOf<String, Pair<String, Float>>()
            for (i in 0 until categories.length()) {
                val cat = categories.optJSONObject(i) ?: continue
                val statsArr = cat.optJSONArray("stats") ?: continue
                for (j in 0 until statsArr.length()) {
                    val st = statsArr.optJSONObject(j) ?: continue
                    val name = st.optString("name").trim()
                    val display = st.optString("displayValue").trim()
                    val valNum = st.optDouble("value", Double.NaN)
                    if (name.isNotBlank() && display.isNotBlank()) {
                        val floatVal = if (!valNum.isNaN()) valNum.toFloat() else extractNumericMetric(name, display)
                        map[name] = display to floatVal
                    }
                }
            }
            return map
        }

        val hMap = extractStatMap(homeJson)
        val aMap = extractStatMap(awayJson)
        if (hMap.isEmpty() && aMap.isEmpty()) return emptyList()

        val desired = listOf(
            Triple("seasonPassingYpg", listOf("netPassingYardsPerGame", "passingYardsPerGame"), "Prom. Aéreo / Juego (Temp.)"),
            Triple("seasonYardsPerPass", listOf("yardsPerPassAttempt", "yardsPerCompletion"), "Eficiencia Aérea (Yds/Int.)"),
            Triple("seasonRushingYpg", listOf("rushingYardsPerGame"), "Prom. Terrestre / Juego (Temp.)"),
            Triple("seasonYardsPerRush", listOf("yardsPerRushAttempt"), "Eficiencia Terrestre (Yds/Acarreo)"),
            Triple("seasonThirdDownPct", listOf("thirdDownConvPct"), "3ra Oportunidad % (Temp.)"),
            Triple("seasonRedZonePct", listOf("redZoneScoringPct", "redZoneEfficiencyPct", "redZoneTouchdownPct"), "Zona Roja % (Temp.)"),
            Triple("seasonTurnoverDiff", listOf("turnOverDifferential", "turnoverDifferential"), "Diferencial Turnovers (Temp.)")
        )

        return desired.mapNotNull { (key, candidates, label) ->
            val hPair = candidates.firstNotNullOfOrNull { hMap[it] }
            val aPair = candidates.firstNotNullOfOrNull { aMap[it] }
            if (hPair == null && aPair == null) return@mapNotNull null
            MatchStatItem(
                key = key,
                label = label,
                homeDisplay = hPair?.first ?: "-",
                awayDisplay = aPair?.first ?: "-",
                homeValue = hPair?.second ?: 0f,
                awayValue = aPair?.second ?: 0f
            )
        }
    }

    private fun extractNumericMetric(key: String, raw: String): Float {
        if (key == "possessionTime" && ":" in raw) {
            val parts = raw.split(":")
            val min = parts.getOrNull(0)?.toFloatOrNull() ?: 0f
            val sec = parts.getOrNull(1)?.toFloatOrNull() ?: 0f
            return min + sec / 60f
        }
        if ("-" in raw && !raw.startsWith("-")) {
            val first = raw.substringBefore("-").trim().toFloatOrNull()
            if (first != null) return first
        }
        if ("/" in raw) {
            val first = raw.substringBefore("/").trim().toFloatOrNull()
            if (first != null) return first
        }
        return raw.replace(",", "").toFloatOrNull() ?: 0f
    }

    private fun parseScoringAndDriveEvents(
        root: JSONObject,
        homeId: String,
        awayId: String
    ): List<MatchEvent> {
        data class SortableEvent(val sortSeconds: Int, val order: Int, val event: MatchEvent)

        fun computeClockAndMinutes(qtr: Int, clock: String): Pair<Int, Int> {
            val parts = clock.split(":")
            val remMin = parts.getOrNull(0)?.toIntOrNull() ?: 0
            val remSec = parts.getOrNull(1)?.toIntOrNull() ?: 0
            val totalRemSec = (remMin * 60 + remSec).coerceIn(0, 900)
            val minuteValue = (qtr - 1) * 15 + (15 - remMin).coerceIn(0, 15)
            val sortSeconds = (qtr - 1) * 900 + (900 - totalRemSec)
            return minuteValue to sortSeconds
        }

        val list = mutableListOf<SortableEvent>()
        val seenIds = mutableSetOf<String>()
        var seqCounter = 0

        val scoringPlays = root.optJSONArray("scoringPlays")
        if (scoringPlays != null) {
            for (i in scoringPlays.length() - 1 downTo 0) {
                val sp = scoringPlays.optJSONObject(i) ?: continue
                val id = sp.optString("id").ifBlank { "sp_$i" }
                seenIds.add(id)
                val teamId = sp.optJSONObject("team")?.optString("id").orEmpty()
                val isHome = teamId == homeId || (teamId != awayId)
                val qtr = sp.optJSONObject("period")?.optInt("number", 1) ?: 1
                val clock = sp.optJSONObject("clock")?.optString("displayValue").orEmpty()
                val rawText = sp.optString("text")
                val typeText = sp.optJSONObject("type")?.optString("text").orEmpty()
                val kind = when {
                    typeText.contains("field goal", true) -> EventKind.SHOT
                    typeText.contains("safety", true) -> EventKind.PENALTY_GOAL
                    else -> EventKind.GOAL
                }
                val espTag = PlayByPlayTranslator.translateAmericanActionHeader(typeText, kind)
                val translatedText = PlayByPlayTranslator.translateAmericanPlayText(rawText)
                val hSc = sp.optInt("homeScore", 0)
                val aSc = sp.optInt("awayScore", 0)
                val (minuteValue, sortSeconds) = computeClockAndMinutes(qtr, clock)
                list.add(
                    SortableEvent(
                        sortSeconds = sortSeconds,
                        order = 1_000 + (seqCounter++),
                        event = MatchEvent(
                            id = id,
                            minuteDisplay = if (clock.isNotBlank()) "Q$qtr $clock" else "Q$qtr",
                            minuteValue = minuteValue,
                            kind = kind,
                            teamId = teamId,
                            isHome = isHome,
                            playerName = espTag,
                            detailText = "$translatedText ($hSc-$aSc)".trim(),
                            isKeyEvent = true
                        )
                    )
                )
            }
        }

        fun collectPlaysFromDrive(driveObj: JSONObject?, maxPlays: Int) {
            val plays = driveObj?.optJSONArray("plays") ?: return
            val teamId = driveObj.optJSONObject("team")?.optString("id").orEmpty()
            val startIdx = (plays.length() - maxPlays).coerceAtLeast(0)
            for (i in plays.length() - 1 downTo startIdx) {
                val p = plays.optJSONObject(i) ?: continue
                val id = p.optString("id").ifBlank { "play_${driveObj.optString("id")}_$i" }
                if (!seenIds.add(id)) continue
                val rawText = p.optString("text")
                if (rawText.isBlank()) continue
                val qtr = p.optJSONObject("period")?.optInt("number", 1) ?: 1
                val clock = p.optJSONObject("clock")?.optString("displayValue").orEmpty()
                val rawType = p.optJSONObject("type")?.optString("text").orEmpty()
                val lower = "$rawType $rawText".lowercase()
                val kind = when {
                    "intercept" in lower || "fumble" in lower -> EventKind.RED_CARD
                    "penalty" in lower -> EventKind.YELLOW_CARD
                    "field goal" in lower -> EventKind.SHOT
                    "safety" in lower -> EventKind.PENALTY_GOAL
                    "touchdown" in lower -> EventKind.GOAL
                    "punt" in lower || "kickoff" in lower || "end period" in lower || "end of" in lower || "timeout" in lower || "two-minute" in lower ->
                        EventKind.KICKOFF_OR_STATUS
                    else -> EventKind.CORNER
                }
                val translatedHeader = PlayByPlayTranslator.translateAmericanActionHeader(rawType, kind)
                val translatedDetail = PlayByPlayTranslator.translateAmericanPlayText(rawText)
                val (minuteValue, sortSeconds) = computeClockAndMinutes(qtr, clock)
                list.add(
                    SortableEvent(
                        sortSeconds = sortSeconds,
                        order = seqCounter++,
                        event = MatchEvent(
                            id = id,
                            minuteDisplay = if (clock.isNotBlank()) "Q$qtr $clock" else "Q$qtr",
                            minuteValue = minuteValue,
                            kind = kind,
                            teamId = teamId,
                            isHome = teamId == homeId,
                            playerName = translatedHeader,
                            detailText = translatedDetail,
                            isKeyEvent = kind in setOf(
                                EventKind.GOAL,
                                EventKind.PENALTY_GOAL,
                                EventKind.SHOT,
                                EventKind.RED_CARD
                            )
                        )
                    )
                )
            }
        }

        // Add latest plays from current drive, and fallback/supplement with recent previous drives
        val drivesObj = root.optJSONObject("drives")
        val curDrive = drivesObj?.optJSONObject("current")
        collectPlaysFromDrive(curDrive, maxPlays = 12)
        val prevDrives = drivesObj?.optJSONArray("previous")
        if (prevDrives != null && prevDrives.length() > 0) {
            val fromIdx = (prevDrives.length() - 2).coerceAtLeast(0)
            for (dIdx in prevDrives.length() - 1 downTo fromIdx) {
                collectPlaysFromDrive(prevDrives.optJSONObject(dIdx), maxPlays = 8)
            }
        }

        return list
            .sortedWith(compareByDescending<SortableEvent> { it.sortSeconds }.thenBy { it.order })
            .map { it.event }
    }

    fun parseBoxscorePlayers(
        root: JSONObject,
        homeTeam: TeamSummary,
        awayTeam: TeamSummary,
        eventId: String = "",
        dateDisplay: String = "",
        matchScoreDisplay: String = ""
    ): Pair<List<FeaturedPlayerSummary>, List<FeaturedPlayerSummary>> {
        val playersTeams = root.optJSONObject("boxscore")?.optJSONArray("players")
            ?: return emptyList<FeaturedPlayerSummary>() to emptyList()

        val map = linkedMapOf<String, FeaturedPlayerSummary>()

        for (tIdx in 0 until playersTeams.length()) {
            val block = playersTeams.optJSONObject(tIdx) ?: continue
            val teamObj = block.optJSONObject("team")
            val tId = teamObj?.optString("id").orEmpty()
            val isHome = tId == homeTeam.id
            val tName = if (isHome) homeTeam.shortName else awayTeam.shortName
            val tAbbr = if (isHome) homeTeam.abbreviation else awayTeam.abbreviation
            val oppName = if (isHome) awayTeam.shortName else homeTeam.shortName

            val statsGroups = block.optJSONArray("statistics") ?: continue
            for (gIdx in 0 until statsGroups.length()) {
                val grp = statsGroups.optJSONObject(gIdx) ?: continue
                val grpName = grp.optString("name").lowercase()
                val labels = grp.optJSONArray("labels") ?: continue
                val labelList = (0 until labels.length()).map { labels.optString(it).uppercase() }
                val athletes = grp.optJSONArray("athletes") ?: continue

                for (aIdx in 0 until athletes.length()) {
                    val item = athletes.optJSONObject(aIdx) ?: continue
                    val ath = item.optJSONObject("athlete") ?: continue
                    val pId = ath.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val name = ath.optString("displayName").ifBlank { ath.optString("shortName") }
                    val shortName = ath.optString("shortName").ifBlank { name }
                    val jersey = ath.optString("jersey")
                    val pos = ath.optJSONObject("position")?.optString("abbreviation").orEmpty().ifBlank {
                        when (grpName) {
                            "passing" -> "QB"
                            "rushing" -> "RB"
                            "receiving" -> "WR"
                            "defensive", "interceptions" -> "DEF"
                            "kicking" -> "K"
                            else -> "JUG"
                        }
                    }
                    val headshot = ath.optJSONObject("headshot")?.optString("href").orEmpty()
                    val valsArr = item.optJSONArray("stats") ?: continue
                    val valMap = mutableMapOf<String, String>()
                    for (k in 0 until minOf(labelList.size, valsArr.length())) {
                        valMap[labelList[k]] = valsArr.optString(k)
                    }

                    val existing = map[pId]
                    val prevLine = existing?.currentMatchStats ?: PlayerMatchStatLine(
                        eventId = eventId,
                        dateDisplay = dateDisplay,
                        opponentName = oppName,
                        matchScoreDisplay = matchScoreDisplay,
                        isHomeMatch = isHome,
                        starter = true,
                        subbedIn = false,
                        sport = SportMode.AMERICAN_FOOTBALL
                    )

                    val yds = valMap["YDS"]?.replace(",", "")?.toIntOrNull() ?: 0
                    val td = valMap["TD"]?.toIntOrNull() ?: 0
                    val ints = valMap["INT"]?.toIntOrNull() ?: 0
                    val rec = valMap["REC"]?.toIntOrNull() ?: 0
                    val carries = valMap["CAR"]?.toIntOrNull() ?: valMap["ATT"]?.toIntOrNull() ?: 0
                    val tgts = valMap["TGTS"]?.toIntOrNull() ?: valMap["TAR"]?.toIntOrNull() ?: valMap["TRG"]?.toIntOrNull() ?: 0
                    val tot = valMap["TOT"]?.toIntOrNull() ?: valMap["SOLO"]?.toIntOrNull() ?: 0
                    val sacks = valMap["SACKS"]?.toDoubleOrNull() ?: 0.0

                    val (cmp, att) = parseCompletionsAttempts(valMap)

                    val updatedLine = when (grpName) {
                        "passing" -> prevLine.copy(
                            passingYards = prevLine.passingYards + yds,
                            completions = prevLine.completions + cmp,
                            passAttempts = prevLine.passAttempts + att,
                            passingTouchdowns = prevLine.passingTouchdowns + td,
                            touchdowns = prevLine.touchdowns + td,
                            interceptions = prevLine.interceptions + ints
                        )
                        "rushing" -> prevLine.copy(
                            rushingYards = prevLine.rushingYards + yds,
                            rushingAttempts = prevLine.rushingAttempts + carries,
                            touchdowns = prevLine.touchdowns + td
                        )
                        "receiving" -> prevLine.copy(
                            receivingYards = prevLine.receivingYards + yds,
                            receptions = prevLine.receptions + rec,
                            targets = prevLine.targets + tgts,
                            touchdowns = prevLine.touchdowns + td
                        )
                        "defensive" -> prevLine.copy(
                            tackles = prevLine.tackles + tot,
                            sacks = prevLine.sacks + sacks,
                            interceptions = prevLine.interceptions + ints,
                            touchdowns = prevLine.touchdowns + td
                        )
                        "interceptions" -> prevLine.copy(
                            interceptions = prevLine.interceptions + ints,
                            touchdowns = prevLine.touchdowns + td
                        )
                        else -> prevLine
                    }

                    val tag = buildAmericanHighlightTag(pos, updatedLine)

                    map[pId] = (existing ?: FeaturedPlayerSummary(
                        id = pId,
                        name = name,
                        shortName = shortName,
                        jersey = jersey,
                        position = pos,
                        headshotUrl = headshot,
                        teamId = tId,
                        teamName = tName,
                        teamAbbr = tAbbr,
                        isHome = isHome,
                        sport = SportMode.AMERICAN_FOOTBALL
                    )).copy(
                        currentMatchStats = updatedLine,
                        highlightTag = tag,
                        impactRankScore = updatedLine.impactScoreFor(pos),
                        seasonPassingYards = updatedLine.passingYards,
                        seasonCompletions = updatedLine.completions,
                        seasonPassAttempts = updatedLine.passAttempts,
                        seasonPassingTouchdowns = updatedLine.passingTouchdowns,
                        seasonRushingYards = updatedLine.rushingYards,
                        seasonRushingAttempts = updatedLine.rushingAttempts,
                        seasonReceivingYards = updatedLine.receivingYards,
                        seasonReceptions = updatedLine.receptions,
                        seasonTargets = updatedLine.targets,
                        seasonTouchdowns = updatedLine.touchdowns,
                        seasonTackles = updatedLine.tackles,
                        seasonSacks = updatedLine.sacks,
                        seasonInterceptions = updatedLine.interceptions
                    )
                }
            }
        }

        val all = map.values.toList()
        return all.filter { it.isHome } to all.filter { !it.isHome }
    }

    fun parseSummaryLeaders(
        root: JSONObject,
        homeTeam: TeamSummary,
        awayTeam: TeamSummary
    ): Pair<List<FeaturedPlayerSummary>, List<FeaturedPlayerSummary>> {
        val map = linkedMapOf<String, FeaturedPlayerSummary>()

        fun processCategoryArray(
            categories: JSONArray?,
            isHome: Boolean,
            team: TeamSummary
        ) {
            if (categories == null) return
            for (cIdx in 0 until categories.length()) {
                val cat = categories.optJSONObject(cIdx) ?: continue
                val catName = (cat.optString("name") + " " + cat.optString("displayName") + " " + cat.optString("abbreviation"))
                    .lowercase(Locale.US)
                val isPass = "pass" in catName
                val isRush = "rush" in catName
                val isRec = "receiv" in catName
                val isTd = "touchdown" in catName || "td" in catName
                if (!isPass && !isRush && !isRec && !isTd) continue

                val entries = cat.optJSONArray("leaders") ?: continue
                for (lIdx in 0 until entries.length()) {
                    val entry = entries.optJSONObject(lIdx) ?: continue
                    val ath = entry.optJSONObject("athlete") ?: continue
                    val pId = ath.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val name = ath.optString("displayName").ifBlank { ath.optString("fullName") }
                        .ifBlank { ath.optString("shortName") }
                    if (name.isBlank()) continue
                    val shortName = ath.optString("shortName").ifBlank { name }
                    val jersey = ath.optString("jersey").ifBlank { entry.optString("jersey") }
                    val pos = ath.optJSONObject("position")?.optString("abbreviation").orEmpty().ifBlank {
                        when {
                            isPass -> "QB"
                            isRush -> "RB"
                            isRec -> "WR"
                            else -> "JUG"
                        }
                    }
                    val headshot = ath.optJSONObject("headshot")?.optString("href").orEmpty()
                    val disp = entry.optString("displayValue")
                    val numVal = entry.optDouble("value", Double.NaN).let { v ->
                        if (!v.isNaN()) v.roundToInt()
                        else Regex("\\d+").find(disp.replace(",", ""))?.value?.toIntOrNull() ?: 0
                    }.coerceAtLeast(0)
                    val tdMatch = Regex("(\\d+)\\s*TD", RegexOption.IGNORE_CASE).find(disp)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0

                    val key = "${team.id}_$pId"
                    val prev = map[key]
                    val nextPass = if (isPass) maxOf(prev?.seasonPassingYards ?: 0, numVal) else (prev?.seasonPassingYards ?: 0)
                    val nextRush = if (isRush) maxOf(prev?.seasonRushingYards ?: 0, numVal) else (prev?.seasonRushingYards ?: 0)
                    val nextRec = if (isRec) maxOf(prev?.seasonReceivingYards ?: 0, numVal) else (prev?.seasonReceivingYards ?: 0)
                    val nextTd = maxOf(prev?.seasonTouchdowns ?: 0, if (isTd) numVal else 0, tdMatch)
                    val score = nextTd * 100.0 + nextPass * 0.08 + nextRush * 0.14 + nextRec * 0.14

                    map[key] = (prev ?: FeaturedPlayerSummary(
                        id = pId,
                        name = name,
                        shortName = shortName,
                        jersey = jersey,
                        position = pos,
                        headshotUrl = headshot,
                        teamId = team.id,
                        teamName = team.shortName,
                        teamAbbr = team.abbreviation,
                        isHome = isHome,
                        sport = SportMode.AMERICAN_FOOTBALL
                    )).copy(
                        seasonPassingYards = nextPass,
                        seasonRushingYards = nextRush,
                        seasonReceivingYards = nextRec,
                        seasonTouchdowns = nextTd,
                        impactRankScore = maxOf(prev?.impactRankScore ?: 0.0, score),
                        highlightTag = disp.ifBlank { prev?.highlightTag.orEmpty() }
                    )
                }
            }
        }

        val rootLeaders = root.optJSONArray("leaders")
        if (rootLeaders != null) {
            for (i in 0 until rootLeaders.length()) {
                val block = rootLeaders.optJSONObject(i) ?: continue
                val tId = block.optJSONObject("team")?.optString("id").orEmpty()
                when (tId) {
                    homeTeam.id -> processCategoryArray(block.optJSONArray("leaders"), true, homeTeam)
                    awayTeam.id -> processCategoryArray(block.optJSONArray("leaders"), false, awayTeam)
                }
            }
        }

        val competitors = root.optJSONObject("header")
            ?.optJSONArray("competitions")
            ?.optJSONObject(0)
            ?.optJSONArray("competitors")
        if (competitors != null) {
            for (i in 0 until competitors.length()) {
                val comp = competitors.optJSONObject(i) ?: continue
                val cId = comp.optString("id").ifBlank { comp.optJSONObject("team")?.optString("id").orEmpty() }
                when (cId) {
                    homeTeam.id -> processCategoryArray(comp.optJSONArray("leaders"), true, homeTeam)
                    awayTeam.id -> processCategoryArray(comp.optJSONArray("leaders"), false, awayTeam)
                }
            }
        }

        val all = map.values.toList()
        return all.filter { it.isHome } to all.filter { !it.isHome }
    }

    private fun parseCompletionsAttempts(valMap: Map<String, String>): Pair<Int, Int> {
        val slashRaw = valMap["C/ATT"] ?: valMap["CMP/ATT"] ?: valMap["COMP/ATT"]
        if (!slashRaw.isNullOrBlank() && slashRaw.contains("/")) {
            val parts = slashRaw.split("/")
            if (parts.size == 2) {
                val c = parts[0].trim().toIntOrNull() ?: 0
                val a = parts[1].trim().toIntOrNull() ?: 0
                return c to a
            }
        }
        val cmp = valMap["CMP"]?.toIntOrNull() ?: valMap["COMP"]?.toIntOrNull() ?: 0
        val att = valMap["ATT"]?.toIntOrNull() ?: 0
        return cmp to att
    }

    fun buildAmericanHighlightTag(position: String, line: PlayerMatchStatLine): String {
        return when (resolveAmericanPosGroup(position, line)) {
            AmericanFootballPosGroup.QB -> buildString {
                append("${line.passingYards} Yd Pase")
                if (line.passingTouchdowns > 0) append(" • ${line.passingTouchdowns} TD")
                if (line.passAttempts > 0) append(" • ${String.format(Locale.US, "%.0f", line.completionPct)}%")
            }
            AmericanFootballPosGroup.SKILL_OFFENSE -> buildString {
                if (line.rushingYards > 0) append("${line.rushingYards} Terr")
                if (line.receivingYards > 0) {
                    if (isNotEmpty()) append(" • ")
                    append("${line.receivingYards} Rec")
                }
                if (line.receptions > 0) {
                    if (isNotEmpty()) append(" • ")
                    append("${line.receptions} Recep")
                }
                if (line.touchdowns > 0) {
                    if (isNotEmpty()) append(" • ")
                    append("${line.touchdowns} TD")
                }
            }
            AmericanFootballPosGroup.DEFENSE -> buildString {
                if (line.tackles > 0) append("${line.tackles} Tck")
                if (line.sacks > 0.0) {
                    if (isNotEmpty()) append(" • ")
                    val sacksTxt = if (line.sacks % 1.0 == 0.0) "${line.sacks.toInt()}" else String.format(Locale.US, "%.1f", line.sacks)
                    append("$sacksTxt Sck")
                }
                if (line.interceptions > 0) {
                    if (isNotEmpty()) append(" • ")
                    append("${line.interceptions} INT")
                }
            }
            AmericanFootballPosGroup.SPECIAL_OTHER -> ""
        }
    }

    fun parseRoster(body: String, team: TeamSummary, isHome: Boolean): List<FeaturedPlayerSummary> {
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return emptyList()
        val groups = root.optJSONArray("athletes") ?: return emptyList()
        val result = mutableListOf<FeaturedPlayerSummary>()
        for (g in 0 until groups.length()) {
            val grp = groups.optJSONObject(g) ?: continue
            val items = grp.optJSONArray("items") ?: continue
            for (i in 0 until items.length()) {
                val ath = items.optJSONObject(i) ?: continue
                val id = ath.optString("id").takeIf { it.isNotBlank() } ?: continue
                val name = ath.optString("fullName").ifBlank { ath.optString("displayName") }
                if (name.isBlank()) continue
                val shortName = ath.optString("shortName").ifBlank { name }
                val jersey = ath.optString("jersey")
                val pos = ath.optJSONObject("position")?.optString("abbreviation").orEmpty()
                val headshot = ath.optJSONObject("headshot")?.optString("href").orEmpty()
                val age = ath.optInt("age", 0)
                val baseImpact = when (pos.uppercase()) {
                    "QB" -> 50.0
                    "RB", "WR" -> 35.0
                    "TE" -> 28.0
                    "K" -> 20.0
                    else -> 15.0
                }
                result.add(
                    FeaturedPlayerSummary(
                        id = id,
                        name = name,
                        shortName = shortName,
                        jersey = jersey,
                        position = pos,
                        headshotUrl = headshot,
                        teamId = team.id,
                        teamName = team.shortName,
                        teamAbbr = team.abbreviation,
                        isHome = isHome,
                        age = age,
                        impactRankScore = baseImpact,
                        sport = SportMode.AMERICAN_FOOTBALL
                    )
                )
            }
        }
        return result
    }

    fun parseTeamsList(body: String): List<LeagueTeamOption> {
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return emptyList()
        val arr = root.optJSONArray("sports")
            ?.optJSONObject(0)
            ?.optJSONArray("leagues")
            ?.optJSONObject(0)
            ?.optJSONArray("teams") ?: return emptyList()
        val list = mutableListOf<LeagueTeamOption>()
        for (i in 0 until arr.length()) {
            val t = arr.optJSONObject(i)?.optJSONObject("team") ?: continue
            val id = t.optString("id").takeIf { it.isNotBlank() } ?: continue
            val name = t.optString("displayName")
            val shortName = t.optString("shortDisplayName").ifBlank { name }
            val logo = t.optJSONArray("logos")?.optJSONObject(0)?.optString("href").orEmpty()
            list.add(LeagueTeamOption(id, name, shortName, logo, 0))
        }
        return list.sortedBy { it.shortName }
    }

    fun parseStandings(body: String): List<StandingRow> {
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return emptyList()
        val rows = mutableListOf<StandingRow>()

        fun extractEntries(node: JSONObject, groupName: String) {
            val standings = node.optJSONObject("standings")
            val entries = standings?.optJSONArray("entries")
            if (entries != null) {
                for (i in 0 until entries.length()) {
                    val entry = entries.optJSONObject(i) ?: continue
                    val teamObj = entry.optJSONObject("team") ?: continue
                    val tId = teamObj.optString("id")
                    val name = teamObj.optString("displayName")
                    val shortName = teamObj.optString("shortDisplayName").ifBlank { name }
                    val logo = teamObj.optJSONArray("logos")?.optJSONObject(0)?.optString("href").orEmpty()
                    val stats = entry.optJSONArray("stats") ?: JSONArray()

                    var wins = 0; var losses = 0; var ties = 0
                    var pf = 0; var pa = 0; var diff = 0; var pct = 0.0
                    for (s in 0 until stats.length()) {
                        val st = stats.optJSONObject(s) ?: continue
                        val stName = st.optString("name").lowercase()
                        val v = st.optDouble("value", 0.0)
                        when (stName) {
                            "wins" -> wins = v.toInt()
                            "losses" -> losses = v.toInt()
                            "ties" -> ties = v.toInt()
                            "pointsfor" -> pf = v.toInt()
                            "pointsagainst" -> pa = v.toInt()
                            "pointdifferential", "differential" -> diff = v.toInt()
                            "winpercent" -> pct = v
                        }
                    }
                    val played = (wins + losses + ties).coerceAtLeast(1)
                    rows.add(
                        StandingRow(
                            rank = i + 1,
                            teamId = tId,
                            teamName = name,
                            shortName = shortName,
                            logoUrl = logo,
                            played = wins + losses + ties,
                            wins = wins,
                            draws = ties,
                            losses = losses,
                            goalsFor = pf,
                            goalsAgainst = pa,
                            goalDiff = if (diff != 0) diff else (pf - pa),
                            points = (pct * 1000).roundToInt().takeIf { it > 0 } ?: (wins * 2),
                            groupName = groupName
                        )
                    )
                }
            }
            val children = node.optJSONArray("children")
            if (children != null) {
                for (c in 0 until children.length()) {
                    val child = children.optJSONObject(c) ?: continue
                    val gName = child.optString("shortName").ifBlank { child.optString("name") }.ifBlank { groupName }
                    extractEntries(child, gName)
                }
            }
        }

        extractEntries(root, "")
        return rows.distinctBy { it.teamId }.mapIndexed { idx, r -> r.copy(rank = idx + 1) }
    }

    fun parseTeamSchedule(
        body: String,
        teamId: String,
        teamName: String,
        excludeEventId: String,
        formatLocal: (String, Long) -> Pair<String, String>
    ): TeamRecentFormSummary? {
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return null
        val events = root.optJSONArray("events") ?: return null
        val recent = mutableListOf<RecentTeamMatch>()

        for (i in 0 until events.length()) {
            val ev = events.optJSONObject(i) ?: continue
            val evId = ev.optString("id")
            if (evId == excludeEventId) continue
            val comp = ev.optJSONArray("competitions")?.optJSONObject(0) ?: continue
            val completed = comp.optJSONObject("status")?.optJSONObject("type")?.optBoolean("completed") == true
            if (!completed) continue

            val comps = comp.optJSONArray("competitors") ?: continue
            var ourComp: JSONObject? = null
            var oppComp: JSONObject? = null
            for (c in 0 until comps.length()) {
                val obj = comps.optJSONObject(c) ?: continue
                if (obj.optJSONObject("team")?.optString("id") == teamId) ourComp = obj else oppComp = obj
            }
            if (ourComp == null || oppComp == null) continue

            val ourScore = ourComp.optJSONObject("score")?.optDouble("value", -1.0)?.toInt()
                ?: ourComp.optString("score").toIntOrNull() ?: continue
            val oppScore = oppComp.optJSONObject("score")?.optDouble("value", -1.0)?.toInt()
                ?: oppComp.optString("score").toIntOrNull() ?: continue
            if (ourScore < 0 || oppScore < 0) continue

            val dateIso = ev.optString("date")
            val epochMs = LocalDateWindowHelper.parseUtcIsoToEpochMillis(dateIso) ?: 0L
            val (_, dateDisplay) = formatLocal(dateIso, epochMs)
            val oppTeam = oppComp.optJSONObject("team")
            val oppName = oppTeam?.optString("shortDisplayName").orEmpty().ifBlank { oppTeam?.optString("displayName").orEmpty() }
            val oppLogo = oppTeam?.optJSONArray("logos")?.optJSONObject(0)?.optString("href").orEmpty()
            val letter = when {
                ourScore > oppScore -> "G"
                ourScore == oppScore -> "E"
                else -> "P"
            }
            recent.add(
                RecentTeamMatch(
                    eventId = evId,
                    dateDisplay = dateDisplay,
                    opponentName = oppName,
                    opponentLogo = oppLogo,
                    isHome = ourComp.optString("homeAway") == "home",
                    teamGoals = ourScore,
                    opponentGoals = oppScore,
                    resultLetter = letter,
                    competitionName = root.optJSONObject("team")?.optString("standingSummary").orEmpty(),
                    dateIso = dateIso
                )
            )
        }

        val last5 = recent
            .sortedByDescending { LocalDateWindowHelper.parseUtcIsoToEpochMillis(it.dateIso) ?: 0L }
            .take(5)
        if (last5.isEmpty()) return null
        val totalF = last5.sumOf { it.teamGoals }
        val totalA = last5.sumOf { it.opponentGoals }
        val over44 = last5.count { it.teamGoals + it.opponentGoals > 44.5 }
        val both14 = last5.count { it.teamGoals >= 14 && it.opponentGoals >= 14 }

        fun buildSplit(sub: List<RecentTeamMatch>): VenueSplitStats? {
            if (sub.isEmpty()) return null
            val n = sub.size.toDouble()
            return VenueSplitStats(
                matchCount = sub.size,
                wins = sub.count { it.teamGoals > it.opponentGoals },
                draws = sub.count { it.teamGoals == it.opponentGoals },
                losses = sub.count { it.teamGoals < it.opponentGoals },
                avgGoalsFor = ((sub.sumOf { it.teamGoals } / n) * 10).roundToInt() / 10.0,
                avgGoalsAgainst = ((sub.sumOf { it.opponentGoals } / n) * 10).roundToInt() / 10.0,
                over15RatePct = ((sub.count { it.teamGoals + it.opponentGoals > 41.5 } / n) * 100).roundToInt(),
                over25RatePct = ((sub.count { it.teamGoals + it.opponentGoals > 44.5 } / n) * 100).roundToInt(),
                bttsRatePct = ((sub.count { it.teamGoals >= 14 && it.opponentGoals >= 14 } / n) * 100).roundToInt(),
                cleanSheetRatePct = ((sub.count { it.opponentGoals <= 17 } / n) * 100).roundToInt(),
                scoredOver05RatePct = ((sub.count { it.teamGoals >= 20 } / n) * 100).roundToInt()
            )
        }

        return TeamRecentFormSummary(
            teamId = teamId,
            teamName = teamName,
            matches = last5,
            totalGoalsScored = totalF,
            totalGoalsConceded = totalA,
            avgGoalsScored = ((totalF / last5.size.toDouble()) * 10).roundToInt() / 10.0,
            avgGoalsConceded = ((totalA / last5.size.toDouble()) * 10).roundToInt() / 10.0,
            over25RatePct = ((over44 / last5.size.toDouble()) * 100).roundToInt(),
            bttsRatePct = ((both14 / last5.size.toDouble()) * 100).roundToInt(),
            formString = last5.joinToString("") { it.resultLetter },
            cleanSheetRatePct = ((last5.count { it.opponentGoals <= 17 } / last5.size.toDouble()) * 100).roundToInt(),
            homeSplit = buildSplit(recent.filter { it.isHome }),
            awaySplit = buildSplit(recent.filter { !it.isHome })
        )
    }

    fun parseNextUpcomingMatch(
        body: String,
        teamId: String,
        leagueSlug: String,
        parseIso: (String) -> Long?,
        formatLocal: (String, Long) -> Pair<String, String>
    ): FootballMatch? {
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return null
        val events = root.optJSONArray("events") ?: return null
        val leagueName = SupportedLeagues.bySlug(leagueSlug).name
        val now = System.currentTimeMillis()
        for (i in 0 until events.length()) {
            val ev = events.optJSONObject(i) ?: continue
            val comp = ev.optJSONArray("competitions")?.optJSONObject(0) ?: continue
            val completed = comp.optJSONObject("status")?.optJSONObject("type")?.optBoolean("completed") == true
            if (completed) continue
            val dateIso = ev.optString("date")
            val epochMs = parseIso(dateIso) ?: 0L
            if (epochMs > 0L && epochMs < now - 6 * 3600_000L) continue
            val parsed = parseScoreboardEvent(ev, leagueSlug, leagueName, parseIso, formatLocal)
            if (parsed != null && (parsed.homeTeam.id == teamId || parsed.awayTeam.id == teamId)) {
                return parsed
            }
        }
        return null
    }

    fun parseHeadToHead(
        root: JSONObject,
        currentEventId: String,
        homeTeam: TeamSummary,
        awayTeam: TeamSummary,
        homeForm: TeamRecentFormSummary?,
        formatLocal: (String, Long) -> Pair<String, String>,
        awayForm: TeamRecentFormSummary? = null
    ): HeadToHeadSummary? {
        val meetings = linkedMapOf<String, HeadToHeadMatch>()

        fun labelForId(teamId: String, fallback: String): String = when (teamId) {
            homeTeam.id -> homeTeam.shortName.ifBlank { homeTeam.name }
            awayTeam.id -> awayTeam.shortName.ifBlank { awayTeam.name }
            else -> fallback
        }

        fun addSeriesArr(arr: JSONArray?) {
            if (arr == null) return
            for (i in 0 until arr.length()) {
                val block = arr.optJSONObject(i) ?: continue
                val seriesTitle = block.optString("title").ifBlank { block.optString("summary") }
                val evs = block.optJSONArray("events") ?: block.optJSONArray("games") ?: continue
                for (j in 0 until evs.length()) {
                    val ev = evs.optJSONObject(j) ?: continue
                    val id = ev.optString("id").ifBlank { "af_h2h_${i}_$j" }
                    if (id == currentEventId || meetings.containsKey(id)) continue
                    val compObj = ev.optJSONArray("competitions")?.optJSONObject(0)
                    val stType = compObj?.optJSONObject("status")?.optJSONObject("type")
                        ?: ev.optJSONObject("status")?.optJSONObject("type")
                    val state = stType?.optString("state")?.lowercase().orEmpty()
                    if (state.isNotBlank() && state != "post") continue

                    val dateIso = ev.optString("date").ifBlank { ev.optString("gameDate") }
                    val (_, dDisp) = formatLocal(dateIso, 0L)
                    val compName = ev.optString("leagueAbbreviation")
                        .ifBlank { ev.optString("leagueName") }
                        .ifBlank { seriesTitle }

                    val competitors = compObj?.optJSONArray("competitors") ?: ev.optJSONArray("competitors")
                    if (competitors != null && competitors.length() >= 2) {
                        var hComp: JSONObject? = null
                        var aComp: JSONObject? = null
                        for (k in 0 until competitors.length()) {
                            val c = competitors.optJSONObject(k) ?: continue
                            if (c.optString("homeAway") == "home") hComp = c else aComp = c
                        }
                        if (hComp == null) hComp = competitors.optJSONObject(0)
                        if (aComp == null) aComp = competitors.optJSONObject(1)
                        if (hComp != null && aComp != null) {
                            val hObj = hComp.optJSONObject("team")
                            val aObj = aComp.optJSONObject("team")
                            val hId = hObj?.optString("id")?.ifBlank { hComp.optString("id") } ?: hComp.optString("id")
                            val aId = aObj?.optString("id")?.ifBlank { aComp.optString("id") } ?: aComp.optString("id")
                            val hs = hComp.optString("score").toIntOrNull()
                                ?: hComp.optJSONObject("score")?.optString("displayValue")?.toIntOrNull()
                                ?: -1
                            val asSc = aComp.optString("score").toIntOrNull()
                                ?: aComp.optJSONObject("score")?.optString("displayValue")?.toIntOrNull()
                                ?: -1
                            if (hs >= 0 && asSc >= 0) {
                                meetings[id] = HeadToHeadMatch(
                                    eventId = id,
                                    dateDisplay = dDisp,
                                    dateIso = dateIso,
                                    competitionName = compName,
                                    homeTeamId = hId,
                                    homeTeamName = labelForId(hId, hObj?.optString("shortDisplayName").orEmpty().ifBlank { "Local" }),
                                    awayTeamId = aId,
                                    awayTeamName = labelForId(aId, aObj?.optString("shortDisplayName").orEmpty().ifBlank { "Visita" }),
                                    homeScore = hs,
                                    awayScore = asSc,
                                    winnerTeamId = if (hs > asSc) hId else if (asSc > hs) aId else null
                                )
                                continue
                            }
                        }
                    }

                    val hs = ev.optInt("homeTeamScore", -1)
                    val asSc = ev.optInt("awayTeamScore", -1)
                    if (hs >= 0 && asSc >= 0) {
                        val hId = ev.optString("homeTeamId")
                        val aId = ev.optString("awayTeamId")
                        meetings[id] = HeadToHeadMatch(
                            eventId = id,
                            dateDisplay = dDisp,
                            dateIso = dateIso,
                            competitionName = compName,
                            homeTeamId = hId,
                            homeTeamName = labelForId(hId, homeTeam.shortName),
                            awayTeamId = aId,
                            awayTeamName = labelForId(aId, awayTeam.shortName),
                            homeScore = hs,
                            awayScore = asSc,
                            winnerTeamId = if (hs > asSc) hId else if (asSc > hs) aId else null
                        )
                    }
                }
            }
        }

        addSeriesArr(root.optJSONArray("headToHeadGames"))
        addSeriesArr(root.optJSONArray("seasonseries") ?: root.optJSONArray("seasonSeries"))
        when (val rawH2h = root.opt("headToHead")) {
            is JSONArray -> addSeriesArr(rawH2h)
            is JSONObject -> addSeriesArr(JSONArray().put(rawH2h))
        }

        fun addFromForm(form: TeamRecentFormSummary?, team: TeamSummary, opp: TeamSummary) {
            form?.matches?.forEach { rm ->
                if (rm.eventId.isNotBlank() &&
                    rm.eventId != currentEventId &&
                    !meetings.containsKey(rm.eventId) &&
                    (rm.opponentName.equals(opp.shortName, true) || rm.opponentName.equals(opp.name, true))
                ) {
                    val hScore = if (rm.isHome) rm.teamGoals else rm.opponentGoals
                    val aScore = if (rm.isHome) rm.opponentGoals else rm.teamGoals
                    val hId = if (rm.isHome) team.id else opp.id
                    val aId = if (rm.isHome) opp.id else team.id
                    meetings[rm.eventId] = HeadToHeadMatch(
                        eventId = rm.eventId,
                        dateDisplay = rm.dateDisplay,
                        dateIso = rm.dateIso.ifBlank { rm.dateDisplay },
                        competitionName = rm.competitionName,
                        homeTeamId = hId,
                        homeTeamName = if (rm.isHome) team.shortName else opp.shortName,
                        awayTeamId = aId,
                        awayTeamName = if (rm.isHome) opp.shortName else team.shortName,
                        homeScore = hScore,
                        awayScore = aScore,
                        winnerTeamId = if (hScore > aScore) hId else if (aScore > hScore) aId else null
                    )
                }
            }
        }
        addFromForm(homeForm, homeTeam, awayTeam)
        addFromForm(awayForm, awayTeam, homeTeam)

        val unique = meetings.values
            .sortedByDescending { it.dateIso }
            .take(5)
        if (unique.isEmpty()) return null
        val n = unique.size.toDouble()
        return HeadToHeadSummary(
            matches = unique,
            homeWins = unique.count { it.winnerTeamId == homeTeam.id },
            draws = unique.count { it.winnerTeamId == null },
            awayWins = unique.count { it.winnerTeamId == awayTeam.id },
            avgTotalGoals = ((unique.sumOf { it.homeScore + it.awayScore } / n) * 10).roundToInt() / 10.0,
            over25RatePct = ((unique.count { it.homeScore + it.awayScore > 44.5 } / n) * 100).roundToInt(),
            bttsRatePct = ((unique.count { it.homeScore >= 14 && it.awayScore >= 14 } / n) * 100).roundToInt()
        )
    }

    fun parseInjuries(
        root: JSONObject,
        teamId: String,
        teamName: String,
        isHome: Boolean,
        extraJson: String?
    ): List<InjuredPlayerInfo> {
        val list = linkedMapOf<String, InjuredPlayerInfo>()
        fun addArr(arr: JSONArray?) {
            if (arr == null) return
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val ath = obj.optJSONObject("athlete") ?: obj
                val name = ath.optString("displayName").ifBlank { ath.optString("shortName") }
                if (name.isBlank()) continue
                val id = ath.optString("id").ifBlank { name }
                val rawStatus = obj.optString("status").lowercase()
                val st = when {
                    "doubt" in rawStatus -> PlayerInjuryStatus.DOUBTFUL
                    "question" in rawStatus || "day" in rawStatus -> PlayerInjuryStatus.DAY_TO_DAY
                    "suspend" in rawStatus -> PlayerInjuryStatus.SUSPENDED
                    else -> PlayerInjuryStatus.OUT
                }
                val detail = obj.optJSONObject("details")?.optString("type").orEmpty()
                    .ifBlank { obj.optString("shortComment") }
                    .ifBlank { st.label }
                list[id] = InjuredPlayerInfo(
                    athleteId = id,
                    playerName = name,
                    jersey = ath.optString("jersey"),
                    position = ath.optJSONObject("position")?.optString("abbreviation").orEmpty(),
                    headshotUrl = ath.optJSONObject("headshot")?.optString("href").orEmpty(),
                    teamId = teamId,
                    teamName = teamName,
                    isHome = isHome,
                    status = st,
                    reason = detail
                )
            }
        }
        val injBlocks = root.optJSONArray("injuries")
        if (injBlocks != null) {
            for (i in 0 until injBlocks.length()) {
                val b = injBlocks.optJSONObject(i) ?: continue
                if (b.optJSONObject("team")?.optString("id") == teamId) addArr(b.optJSONArray("injuries"))
            }
        }
        if (!extraJson.isNullOrBlank()) {
            val tRoot = runCatching { JSONObject(extraJson) }.getOrNull()
            addArr(tRoot?.optJSONObject("team")?.optJSONArray("injuries"))
        }
        return list.values.toList()
    }

    private fun computeElapsedMinutes(status: MatchStatus, period: Int, clockDisplay: String): Int {
        if (status == MatchStatus.PRE) return 0
        if (status == MatchStatus.POST) return 60
        val remMin = clockDisplay.substringBefore(":").toIntOrNull() ?: 15
        val qClamped = period.coerceIn(1, 5)
        return if (qClamped <= 4) {
            ((qClamped - 1) * 15 + (15 - remMin).coerceIn(0, 15)).coerceIn(0, 60)
        } else 60
    }

    private fun translateNflStatus(
        status: MatchStatus,
        period: Int,
        rawDetail: String,
        clockDisplay: String,
        localTime: String
    ): String = PlayByPlayTranslator.translateAmericanStatus(status, period, rawDetail, clockDisplay, localTime)

    private fun extractPlayoffStage(ev: JSONObject?, comp: JSONObject, header: JSONObject?): Pair<String, Boolean> {
        val candidates = listOfNotNull(
            comp.optJSONArray("notes")?.optJSONObject(0)?.optString("headline"),
            comp.optString("altGameNote").takeIf { it.isNotBlank() },
            ev?.optJSONObject("seasonType")?.optString("name"),
            header?.optJSONObject("seasonType")?.optString("name")
        ).joinToString(" | ").lowercase(Locale.US)
        val label = when {
            "super bowl" in candidates -> "Super Bowl"
            "conference championship" in candidates -> "Final de Conferencia"
            "divisional" in candidates -> "Ronda Divisional"
            "wild card" in candidates -> "Ronda Comodín (Wild Card)"
            "championship" in candidates && "national" in candidates -> "Final Nacional"
            "semifinal" in candidates -> "Semifinal CFP"
            "bowl" in candidates -> "Bowl Universitario"
            else -> ""
        }
        return label to label.isNotBlank()
    }
}
