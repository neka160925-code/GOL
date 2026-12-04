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
        val dateIso = ev.optString("date")
        val dateEpochMs = parseIso(dateIso) ?: 0L
        val (localTime, localDate) = formatLocal(dateIso, dateEpochMs)

        val comp = ev.optJSONArray("competitions")?.optJSONObject(0) ?: return null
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
        val situation = parseSituation(comp.optJSONObject("situation"), period, homeTeam.id, awayTeam.id)
        val oddsDetails = comp.optJSONArray("odds")?.optJSONObject(0)?.optString("details").orEmpty()
        val (stageLabel, isKnockout) = extractPlayoffStage(ev, comp, null)

        val pred = AmericanFootballPredictionEngine.calculatePrediction(
            homeTeam = homeTeam,
            awayTeam = awayTeam,
            homeStanding = null,
            awayStanding = null,
            status = status,
            elapsedMinutes = elapsedMinutes,
            liveStats = emptyList(),
            situation = situation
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
            homeTeam = homeTeam,
            awayTeam = awayTeam,
            prediction = pred,
            oddsDetails = oddsDetails,
            stageLabel = stageLabel,
            isKnockoutStage = isKnockout,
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

        val dateIso = comp.optString("date")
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

        val homeStanding = standings.find { it.teamId == homeTeam.id || it.teamName.equals(homeTeam.name, true) }
        val awayStanding = standings.find { it.teamId == awayTeam.id || it.teamName.equals(awayTeam.name, true) }

        val gameInfo = root.optJSONObject("gameInfo")
        val venue = gameInfo?.optJSONObject("venue")?.optString("fullName").orEmpty()
        val attendance = gameInfo?.optInt("attendance", 0) ?: 0
        val referee = gameInfo?.optJSONArray("officials")?.optJSONObject(0)?.optString("displayName").orEmpty()
        val oddsDetails = root.optJSONArray("pickcenter")?.optJSONObject(0)?.optString("details").orEmpty()
            .ifBlank { root.optJSONArray("odds")?.optJSONObject(0)?.optString("details").orEmpty() }

        val stats = parseBoxscoreTeamStats(root.optJSONObject("boxscore"), homeTeam.id, awayTeam.id)
        val events = parseScoringAndDriveEvents(root, homeTeam.id, awayTeam.id)
        val situation = parseSituationFromSummary(root, period, homeTeam.id, awayTeam.id)
        val (stageLabel, isKnockout) = extractPlayoffStage(null, comp, header)

        val pred = AmericanFootballPredictionEngine.calculatePrediction(
            homeTeam = homeTeam,
            awayTeam = awayTeam,
            homeStanding = homeStanding,
            awayStanding = awayStanding,
            status = status,
            elapsedMinutes = elapsedMinutes,
            liveStats = stats,
            situation = situation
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
            stageLabel = stageLabel,
            isKnockoutStage = isKnockout,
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
        return TeamSummary(
            id = id,
            name = name,
            shortName = shortName,
            abbreviation = abbr,
            logoUrl = logo,
            colorHex = color,
            recordSummary = record,
            score = scoreVal
        )
    }

    private fun parseSituation(
        sit: JSONObject?,
        quarter: Int,
        homeId: String,
        awayId: String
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
        val downText = sit.optString("shortDownDistanceText").ifBlank { sit.optString("downDistanceText") }
        val possText = sit.optString("possessionText")
        val lastPlay = sit.optJSONObject("lastPlay")?.optString("text").orEmpty()
        val isRedZone = sit.optBoolean("isRedZone", false) || rawYard <= 20
        val combinedText = listOfNotNull(
            downText.takeIf { it.isNotBlank() },
            possText.takeIf { it.isNotBlank() }
        ).joinToString(" • ")

        return GridironSituation(
            quarter = quarter,
            down = down,
            distance = distance,
            yardLineFromHomeGoal = fromHomeGoal,
            possessionTeamId = possId,
            possessionIsHome = possIsHome,
            isRedZone = isRedZone,
            downDistanceText = combinedText,
            lastPlayText = lastPlay
        )
    }

    private fun parseSituationFromSummary(
        root: JSONObject,
        quarter: Int,
        homeId: String,
        awayId: String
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
        val text = lastPlayObj?.optString("text").orEmpty()
        val downText = endObj?.optString("shortDownDistanceText").orEmpty()
            .ifBlank { if (down in 1..4) "${down}º y $distance" else "" }
        if (down == 0 && text.isBlank()) return null

        return GridironSituation(
            quarter = quarter,
            down = down,
            distance = distance,
            yardLineFromHomeGoal = fromHomeGoal,
            possessionTeamId = teamId,
            possessionIsHome = possIsHome,
            isRedZone = yardsToEndzone <= 20,
            downDistanceText = downText,
            lastPlayText = text
        )
    }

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
            Triple("netPassingYards", "netPassingYards", "Yardas por Pase"),
            Triple("rushingYards", "rushingYards", "Yardas Terrestres"),
            Triple("firstDowns", "firstDowns", "Primeras Oportunidades (1st Downs)"),
            Triple("thirdDownEff", "thirdDownEff", "Eficiencia 3er Down"),
            Triple("fourthDownEff", "fourthDownEff", "Eficiencia 4to Down"),
            Triple("turnovers", "turnovers", "Pérdidas de Balón (Turnovers)"),
            Triple("interceptions", "interceptions", "Intercepciones Lanzadas"),
            Triple("fumblesLost", "fumblesLost", "Balones Sueltos Perdidos"),
            Triple("sacksYardsLost", "sacksYardsLost", "Capturas Recibidas (Sacks)"),
            Triple("totalPenaltiesYards", "totalPenaltiesYards", "Castigos - Yardas"),
            Triple("possessionTime", "possessionTime", "Tiempo de Posesión"),
            Triple("redZoneAttempts", "redZoneAttempts", "Zona Roja (TD/Int)")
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
        val list = mutableListOf<MatchEvent>()
        val scoringPlays = root.optJSONArray("scoringPlays")
        if (scoringPlays != null) {
            for (i in 0 until scoringPlays.length()) {
                val sp = scoringPlays.optJSONObject(i) ?: continue
                val id = sp.optString("id").ifBlank { "sp_$i" }
                val teamId = sp.optJSONObject("team")?.optString("id").orEmpty()
                val isHome = teamId == homeId || (teamId != awayId)
                val qtr = sp.optJSONObject("period")?.optInt("number", 1) ?: 1
                val clock = sp.optJSONObject("clock")?.optString("displayValue").orEmpty()
                val text = sp.optString("text")
                val typeText = sp.optJSONObject("type")?.optString("text").orEmpty()
                val kind = when {
                    typeText.contains("field goal", true) -> EventKind.SHOT
                    typeText.contains("safety", true) -> EventKind.PENALTY_GOAL
                    else -> EventKind.GOAL
                }
                val espTag = when (kind) {
                    EventKind.SHOT -> "Gol de Campo (FG)"
                    EventKind.PENALTY_GOAL -> "Safety / Anotación"
                    else -> "TOUCHDOWN"
                }
                val hSc = sp.optInt("homeScore", 0)
                val aSc = sp.optInt("awayScore", 0)
                list.add(
                    MatchEvent(
                        id = id,
                        minuteDisplay = if (clock.isNotBlank()) "Q$qtr $clock" else "Q$qtr",
                        minuteValue = (qtr - 1) * 15 + (15 - (clock.substringBefore(":").toIntOrNull() ?: 0)),
                        kind = kind,
                        teamId = teamId,
                        isHome = isHome,
                        playerName = espTag,
                        detailText = "$text ($hSc-$aSc)"
                    )
                )
            }
        }

        // Add latest non-scoring drive plays for live momentum context
        val curPlays = root.optJSONObject("drives")?.optJSONObject("current")?.optJSONArray("plays")
        if (curPlays != null) {
            val startIdx = (curPlays.length() - 6).coerceAtLeast(0)
            for (i in curPlays.length() - 1 downTo startIdx) {
                val p = curPlays.optJSONObject(i) ?: continue
                val id = p.optString("id").ifBlank { "play_$i" }
                if (list.any { it.id == id }) continue
                val text = p.optString("text")
                if (text.isBlank()) continue
                val qtr = p.optJSONObject("period")?.optInt("number", 1) ?: 1
                val clock = p.optJSONObject("clock")?.optString("displayValue").orEmpty()
                val teamId = root.optJSONObject("drives")?.optJSONObject("current")?.optJSONObject("team")?.optString("id").orEmpty()
                val lower = text.lowercase()
                val kind = when {
                    "intercept" in lower || "fumble" in lower -> EventKind.RED_CARD
                    "penalty" in lower -> EventKind.YELLOW_CARD
                    "punt" in lower || "kickoff" in lower -> EventKind.KICKOFF_OR_STATUS
                    else -> EventKind.CORNER
                }
                list.add(
                    MatchEvent(
                        id = id,
                        minuteDisplay = if (clock.isNotBlank()) "Q$qtr $clock" else "Q$qtr",
                        minuteValue = (qtr - 1) * 15 + (15 - (clock.substringBefore(":").toIntOrNull() ?: 0)),
                        kind = kind,
                        teamId = teamId,
                        isHome = teamId == homeId,
                        playerName = p.optJSONObject("type")?.optString("text").orEmpty().ifBlank { "Jugada" },
                        detailText = text
                    )
                )
            }
        }
        return list.sortedByDescending { it.minuteValue }
    }

    fun parseBoxscorePlayers(
        root: JSONObject,
        homeTeam: TeamSummary,
        awayTeam: TeamSummary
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
                            "defensive" -> "DEF"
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
                        eventId = "",
                        dateDisplay = "",
                        opponentName = "",
                        matchScoreDisplay = "",
                        isHomeMatch = isHome,
                        starter = true,
                        subbedIn = false,
                        sport = SportMode.AMERICAN_FOOTBALL
                    )

                    val yds = valMap["YDS"]?.replace(",", "")?.toIntOrNull() ?: 0
                    val td = valMap["TD"]?.toIntOrNull() ?: 0
                    val ints = valMap["INT"]?.toIntOrNull() ?: 0
                    val rec = valMap["REC"]?.toIntOrNull() ?: 0
                    val tot = valMap["TOT"]?.toIntOrNull() ?: 0
                    val sacks = valMap["SACKS"]?.toDoubleOrNull() ?: 0.0

                    val updatedLine = when (grpName) {
                        "passing" -> prevLine.copy(
                            passingYards = prevLine.passingYards + yds,
                            touchdowns = prevLine.touchdowns + td,
                            interceptions = prevLine.interceptions + ints
                        )
                        "rushing" -> prevLine.copy(
                            rushingYards = prevLine.rushingYards + yds,
                            touchdowns = prevLine.touchdowns + td
                        )
                        "receiving" -> prevLine.copy(
                            receivingYards = prevLine.receivingYards + yds,
                            receptions = prevLine.receptions + rec,
                            touchdowns = prevLine.touchdowns + td
                        )
                        "defensive" -> prevLine.copy(
                            tackles = prevLine.tackles + tot,
                            sacks = prevLine.sacks + sacks,
                            interceptions = prevLine.interceptions + ints
                        )
                        else -> prevLine.copy(touchdowns = prevLine.touchdowns + td)
                    }

                    val tag = buildString {
                        if (updatedLine.passingYards > 0) append("${updatedLine.passingYards} Yd Pase")
                        if (updatedLine.rushingYards > 0) {
                            if (isNotEmpty()) append(" • ")
                            append("${updatedLine.rushingYards} Yd Corr")
                        }
                        if (updatedLine.receivingYards > 0) {
                            if (isNotEmpty()) append(" • ")
                            append("${updatedLine.receivingYards} Yd Rec")
                        }
                        if (updatedLine.touchdowns > 0) {
                            if (isNotEmpty()) append(" • ")
                            append("${updatedLine.touchdowns} TD")
                        }
                        if (isEmpty() && updatedLine.tackles > 0) {
                            append("${updatedLine.tackles} Tck")
                        }
                    }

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
                        impactRankScore = updatedLine.impactScore,
                        seasonPassingYards = updatedLine.passingYards,
                        seasonRushingYards = updatedLine.rushingYards,
                        seasonReceivingYards = updatedLine.receivingYards,
                        seasonTouchdowns = updatedLine.touchdowns,
                        seasonTackles = updatedLine.tackles,
                        seasonSacks = updatedLine.sacks
                    )
                }
            }
        }

        val all = map.values.toList()
        return all.filter { it.isHome } to all.filter { !it.isHome }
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
            val (_, dateDisplay) = formatLocal(dateIso, 0L)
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
                    competitionName = root.optJSONObject("team")?.optString("standingSummary").orEmpty()
                )
            )
        }

        val last5 = recent.takeLast(5).reversed()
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

    fun parseHeadToHead(
        root: JSONObject,
        currentEventId: String,
        homeTeam: TeamSummary,
        awayTeam: TeamSummary,
        homeForm: TeamRecentFormSummary?,
        formatLocal: (String, Long) -> Pair<String, String>
    ): HeadToHeadSummary? {
        val meetings = mutableListOf<HeadToHeadMatch>()
        homeForm?.matches?.forEach { rm ->
            if (rm.eventId != currentEventId &&
                (rm.opponentName.equals(awayTeam.shortName, true) || rm.opponentName.equals(awayTeam.name, true))
            ) {
                val hScore = if (rm.isHome) rm.teamGoals else rm.opponentGoals
                val aScore = if (rm.isHome) rm.opponentGoals else rm.teamGoals
                meetings.add(
                    HeadToHeadMatch(
                        eventId = rm.eventId,
                        dateDisplay = rm.dateDisplay,
                        dateIso = rm.dateDisplay,
                        competitionName = rm.competitionName,
                        homeTeamId = if (rm.isHome) homeTeam.id else awayTeam.id,
                        homeTeamName = if (rm.isHome) homeTeam.shortName else awayTeam.shortName,
                        awayTeamId = if (rm.isHome) awayTeam.id else homeTeam.id,
                        awayTeamName = if (rm.isHome) awayTeam.shortName else homeTeam.shortName,
                        homeScore = hScore,
                        awayScore = aScore,
                        winnerTeamId = if (hScore > aScore) homeTeam.id else if (aScore > hScore) awayTeam.id else null
                    )
                )
            }
        }
        val arr = root.optJSONArray("headToHeadGames")
        if (arr != null && meetings.isEmpty()) {
            for (i in 0 until arr.length()) {
                val evs = arr.optJSONObject(i)?.optJSONArray("events") ?: continue
                for (j in 0 until evs.length()) {
                    val ev = evs.optJSONObject(j) ?: continue
                    val id = ev.optString("id")
                    if (id == currentEventId) continue
                    val hs = ev.optInt("homeTeamScore", -1)
                    val asSc = ev.optInt("awayTeamScore", -1)
                    if (hs < 0 || asSc < 0) continue
                    val (_, dDisp) = formatLocal(ev.optString("gameDate"), 0L)
                    meetings.add(
                        HeadToHeadMatch(
                            eventId = id,
                            dateDisplay = dDisp,
                            dateIso = ev.optString("gameDate"),
                            competitionName = ev.optString("leagueAbbreviation"),
                            homeTeamId = ev.optString("homeTeamId"),
                            homeTeamName = homeTeam.shortName,
                            awayTeamId = ev.optString("awayTeamId"),
                            awayTeamName = awayTeam.shortName,
                            homeScore = hs,
                            awayScore = asSc,
                            winnerTeamId = if (hs > asSc) ev.optString("homeTeamId") else if (asSc > hs) ev.optString("awayTeamId") else null
                        )
                    )
                }
            }
        }
        val unique = meetings.distinctBy { it.eventId }.take(6)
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
    ): String = when (status) {
        MatchStatus.PRE -> "Programado $localTime"
        MatchStatus.POST -> if (period > 4 || rawDetail.contains("OT", true)) "Finalizado (TE)" else "Finalizado"
        MatchStatus.LIVE -> when {
            rawDetail.contains("Halftime", true) -> "Medio Tiempo"
            rawDetail.contains("End of", true) -> "Fin Q$period"
            period > 4 -> "TE • $clockDisplay"
            else -> "Q$period • $clockDisplay"
        }
    }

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
