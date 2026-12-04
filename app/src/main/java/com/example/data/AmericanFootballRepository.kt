package com.example.data

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

class AmericanFootballRepository {

    companion object {
        private const val TAG = "AmFootballRepository"
        private const val BASE_SITE_URL = "https://site.api.espn.com/apis/site/v2/sports/football"
        private const val BASE_STANDINGS_URL = "https://site.api.espn.com/apis/v2/sports/football"
    }

    private val client = OkHttpClient.Builder()
        .dispatcher(okhttp3.Dispatcher().apply {
            maxRequests = 48
            maxRequestsPerHost = 20
        })
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val standingsCache = ConcurrentHashMap<String, List<StandingRow>>()
    private val recentFormCache = ConcurrentHashMap<String, TeamRecentFormSummary>()
    private val rosterCache = ConcurrentHashMap<String, List<FeaturedPlayerSummary>>()
    private val teamOverviewCache = ConcurrentHashMap<String, TeamPlayersOverview>()
    private val injuriesCache = ConcurrentHashMap<String, String>()
    private val completedSummaryCache = ConcurrentHashMap<String, String>()

    @Volatile
    private var serverClockOffsetMs: Long = 0L

    @Volatile
    private var hasServerClockOffset: Boolean = false

    suspend fun fetchLiveMatchesAllLeagues(): List<FootballMatch> = withContext(Dispatchers.IO) {
        coroutineScope {
            val results = SupportedLeagues.AMERICAN_SLUGS.map { slug ->
                async(Dispatchers.IO) {
                    runCatching { fetchScoreboard(slug, null) }
                }
            }.awaitAll()

            if (results.all { it.isFailure }) {
                throw results.firstNotNullOfOrNull { it.exceptionOrNull() }
                    ?: IllegalStateException("No se pudo conectar para obtener partidos de fútbol americano en vivo.")
            }

            val live = results.flatMap { it.getOrDefault(emptyList()) }
                .filter { it.status == MatchStatus.LIVE }
                .distinctBy { it.id }

            val standingsMap = live.map { it.leagueSlug }.distinct().map { slug ->
                async(Dispatchers.IO) { slug to runCatching { fetchStandings(slug) }.getOrDefault(emptyList()) }
            }.awaitAll().toMap()

            live.map { m ->
                val table = standingsMap[m.leagueSlug].orEmpty()
                val homeRow = table.find { it.teamId == m.homeTeam.id || it.teamName.equals(m.homeTeam.name, true) }
                val awayRow = table.find { it.teamId == m.awayTeam.id || it.teamName.equals(m.awayTeam.name, true) }
                val pred = AmericanFootballPredictionEngine.calculatePrediction(
                    homeTeam = m.homeTeam,
                    awayTeam = m.awayTeam,
                    homeStanding = homeRow,
                    awayStanding = awayRow,
                    status = m.status,
                    elapsedMinutes = m.currentMinute,
                    liveStats = m.stats,
                    situation = m.gridironSituation
                )
                m.copy(homeStanding = homeRow, awayStanding = awayRow, prediction = pred)
            }.sortedByDescending { it.currentMinute }
        }
    }

    suspend fun fetchMatches(
        leagueSlug: String,
        dateOption: DateFilterOption
    ): List<FootballMatch> = withContext(Dispatchers.IO) {
        val targetSlugs = when (leagueSlug) {
            "all", "all_american" -> SupportedLeagues.AMERICAN_SLUGS
            else -> listOf(leagueSlug)
        }

        if (dateOption != DateFilterOption.TODAY && !hasServerClockOffset) {
            runCatching { fetchScoreboard("nfl", null) }
        }

        val dateParams = buildQueryDateParams(dateOption)

        coroutineScope {
            val deferred = targetSlugs.flatMap { slug ->
                dateParams.map { dateParam ->
                    async(Dispatchers.IO) {
                        runCatching { fetchScoreboard(slug, dateParam) }
                    }
                }
            }
            val results = deferred.awaitAll()
            if (results.all { it.isFailure }) {
                throw results.firstNotNullOfOrNull { it.exceptionOrNull() }
                    ?: IllegalStateException("No se pudo cargar el calendario de NFL/NCAAF.")
            }

            val raw = results.flatMap { it.getOrDefault(emptyList()) }.distinctBy { it.id }
            val filtered = filterMatchesForDateOption(raw, dateOption)

            val standingsMap = targetSlugs.map { slug ->
                async(Dispatchers.IO) { slug to runCatching { fetchStandings(slug) }.getOrDefault(emptyList()) }
            }.awaitAll().toMap()

            val enriched = filtered.map { match ->
                val table = standingsMap[match.leagueSlug].orEmpty()
                val homeRow = table.find { it.teamId == match.homeTeam.id || it.teamName.equals(match.homeTeam.name, true) }
                val awayRow = table.find { it.teamId == match.awayTeam.id || it.teamName.equals(match.awayTeam.name, true) }
                val pred = AmericanFootballPredictionEngine.calculatePrediction(
                    homeTeam = match.homeTeam,
                    awayTeam = match.awayTeam,
                    homeStanding = homeRow,
                    awayStanding = awayRow,
                    status = match.status,
                    elapsedMinutes = match.currentMinute,
                    liveStats = match.stats,
                    situation = match.gridironSituation
                )
                match.copy(homeStanding = homeRow, awayStanding = awayRow, prediction = pred)
            }

            sortMatchesForDateOption(enriched, dateOption)
        }
    }

    suspend fun fetchWatchedScoreboardsToday(favoriteLeagueSlugs: Set<String>): List<FootballMatch> =
        withContext(Dispatchers.IO) {
            coroutineScope {
                val slugs = (SupportedLeagues.AMERICAN_SLUGS +
                    favoriteLeagueSlugs.filter { it == "nfl" || it == "college-football" }).distinct()
                slugs.map { slug ->
                    async(Dispatchers.IO) {
                        runCatching { fetchScoreboard(slug, null) }.getOrDefault(emptyList())
                    }
                }.awaitAll().flatten().distinctBy { it.id }
            }
        }

    suspend fun fetchStandings(leagueSlug: String, forceRefresh: Boolean = false): List<StandingRow> {
        val effectiveSlug = if (leagueSlug == "all_american" || leagueSlug == "all") "nfl" else leagueSlug
        if (!forceRefresh) {
            standingsCache[effectiveSlug]?.let { if (it.isNotEmpty()) return it }
        }
        return withContext(Dispatchers.IO) {
            val url = "$BASE_STANDINGS_URL/$effectiveSlug/standings"
            val body = executeGet(url) ?: return@withContext emptyList()
            val rows = AmericanFootballParser.parseStandings(body)
            if (rows.isNotEmpty()) standingsCache[effectiveSlug] = rows
            rows
        }
    }

    suspend fun fetchMatchDetail(leagueSlug: String, eventId: String): FootballMatch? = withContext(Dispatchers.IO) {
        val effectiveSlug = if (leagueSlug == "all_american" || leagueSlug == "all") "nfl" else leagueSlug
        val standings = runCatching { fetchStandings(effectiveSlug) }.getOrDefault(emptyList())
        val body = executeGet("$BASE_SITE_URL/$effectiveSlug/summary?event=$eventId", forceNetwork = true)
            ?: return@withContext null

        val root = JSONObject(body)
        val parsed = AmericanFootballParser.parseSummary(
            root = root,
            leagueSlug = effectiveSlug,
            eventId = eventId,
            standings = standings,
            parseIso = ::parseIsoMillis,
            formatLocal = ::formatIsoToLocal
        ) ?: return@withContext null

        if (parsed.status == MatchStatus.POST) {
            completedSummaryCache[eventId] = body
        }

        coroutineScope {
            val homeFormDef = async(Dispatchers.IO) {
                runCatching { fetchTeamRecentForm(effectiveSlug, parsed.homeTeam.id, parsed.homeTeam.shortName, parsed.id) }.getOrNull()
            }
            val awayFormDef = async(Dispatchers.IO) {
                runCatching { fetchTeamRecentForm(effectiveSlug, parsed.awayTeam.id, parsed.awayTeam.shortName, parsed.id) }.getOrNull()
            }
            val homeInjDef = async(Dispatchers.IO) {
                val key = "${effectiveSlug}_${parsed.homeTeam.id}"
                injuriesCache[key] ?: runCatching {
                    executeGet("$BASE_SITE_URL/$effectiveSlug/teams/${parsed.homeTeam.id}?enable=injuries")
                }.getOrNull()?.also { injuriesCache[key] = it }
            }
            val awayInjDef = async(Dispatchers.IO) {
                val key = "${effectiveSlug}_${parsed.awayTeam.id}"
                injuriesCache[key] ?: runCatching {
                    executeGet("$BASE_SITE_URL/$effectiveSlug/teams/${parsed.awayTeam.id}?enable=injuries")
                }.getOrNull()?.also { injuriesCache[key] = it }
            }

            val boxPlayers = AmericanFootballParser.parseBoxscorePlayers(root, parsed.homeTeam, parsed.awayTeam)
            val homeRosterFallbackDef = async(Dispatchers.IO) {
                if (boxPlayers.first.size >= 8) emptyList()
                else runCatching { fetchTeamRosterPlayers(effectiveSlug, parsed.homeTeam, isHome = true) }.getOrDefault(emptyList())
            }
            val awayRosterFallbackDef = async(Dispatchers.IO) {
                if (boxPlayers.second.size >= 8) emptyList()
                else runCatching { fetchTeamRosterPlayers(effectiveSlug, parsed.awayTeam, isHome = false) }.getOrDefault(emptyList())
            }

            val homeForm = homeFormDef.await()
            val awayForm = awayFormDef.await()
            val homePlayers = (boxPlayers.first + homeRosterFallbackDef.await())
                .distinctBy { it.id.ifBlank { it.name } }
                .sortedByDescending { it.impactRankScore }
            val awayPlayers = (boxPlayers.second + awayRosterFallbackDef.await())
                .distinctBy { it.id.ifBlank { it.name } }
                .sortedByDescending { it.impactRankScore }
            val featured = (homePlayers + awayPlayers)
                .sortedByDescending { it.impactRankScore }
                .take(8)

            val homeLineup = parsed.homeLineup ?: buildFallbackLineup(parsed.homeTeam, homePlayers)
            val awayLineup = parsed.awayLineup ?: buildFallbackLineup(parsed.awayTeam, awayPlayers)

            val homeInjuries = AmericanFootballParser.parseInjuries(root, parsed.homeTeam.id, parsed.homeTeam.shortName, true, homeInjDef.await())
            val awayInjuries = AmericanFootballParser.parseInjuries(root, parsed.awayTeam.id, parsed.awayTeam.shortName, false, awayInjDef.await())
            val headToHead = AmericanFootballParser.parseHeadToHead(root, parsed.id, parsed.homeTeam, parsed.awayTeam, homeForm, ::formatIsoToLocal)

            val updatedPred = AmericanFootballPredictionEngine.calculatePrediction(
                homeTeam = parsed.homeTeam,
                awayTeam = parsed.awayTeam,
                homeStanding = parsed.homeStanding,
                awayStanding = parsed.awayStanding,
                status = parsed.status,
                elapsedMinutes = parsed.currentMinute,
                liveStats = parsed.stats,
                situation = parsed.gridironSituation
            )

            parsed.copy(
                prediction = updatedPred,
                homeRecentForm = homeForm,
                awayRecentForm = awayForm,
                homePlayers = homePlayers,
                awayPlayers = awayPlayers,
                featuredPlayers = featured,
                homeLineup = homeLineup,
                awayLineup = awayLineup,
                headToHead = headToHead,
                homeInjuries = homeInjuries,
                awayInjuries = awayInjuries
            )
        }
    }

    suspend fun fetchMatchOutcomeForEvaluation(
        leagueSlug: String,
        eventId: String
    ): Triple<MatchStatus, Int?, Int?>? = withContext(Dispatchers.IO) {
        val effectiveSlug = if (leagueSlug == "all_american" || leagueSlug == "all") "nfl" else leagueSlug
        val body = completedSummaryCache[eventId]
            ?: executeGet("$BASE_SITE_URL/$effectiveSlug/summary?event=$eventId", forceNetwork = true)
            ?: return@withContext null
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return@withContext null
        val comp = root.optJSONObject("header")?.optJSONArray("competitions")?.optJSONObject(0)
            ?: return@withContext null
        val stateStr = comp.optJSONObject("status")?.optJSONObject("type")?.optString("state").orEmpty()
        val status = when (stateStr.lowercase()) {
            "in" -> MatchStatus.LIVE
            "post" -> MatchStatus.POST
            else -> MatchStatus.PRE
        }
        if (status != MatchStatus.POST) return@withContext Triple(status, null, null)
        val competitors = comp.optJSONArray("competitors") ?: return@withContext null
        var h: Int? = null
        var a: Int? = null
        for (i in 0 until competitors.length()) {
            val c = competitors.optJSONObject(i) ?: continue
            val sc = c.optString("score").toIntOrNull()
            if (c.optString("homeAway") == "home") h = sc else a = sc
        }
        Triple(status, h, a)
    }

    suspend fun fetchLeagueTeams(leagueSlug: String): List<LeagueTeamOption> = withContext(Dispatchers.IO) {
        val effectiveSlug = if (leagueSlug == "all_american" || leagueSlug == "all") "nfl" else leagueSlug
        val standings = runCatching { fetchStandings(effectiveSlug) }.getOrDefault(emptyList())
        if (standings.isNotEmpty()) {
            return@withContext standings.map {
                LeagueTeamOption(it.teamId, it.teamName, it.shortName, it.logoUrl, it.rank)
            }
        }
        val body = executeGet("$BASE_SITE_URL/$effectiveSlug/teams?limit=50") ?: return@withContext emptyList()
        AmericanFootballParser.parseTeamsList(body)
    }

    suspend fun fetchTeamPlayersOverview(
        leagueSlug: String,
        team: LeagueTeamOption,
        forceRefresh: Boolean = false
    ): TeamPlayersOverview = withContext(Dispatchers.IO) {
        val effectiveSlug = if (leagueSlug == "all_american" || leagueSlug == "all") "nfl" else leagueSlug
        val cacheKey = "${effectiveSlug}_${team.teamId}"
        if (!forceRefresh) {
            teamOverviewCache[cacheKey]?.let { if (it.allPlayers.isNotEmpty()) return@withContext it }
        }

        val summary = TeamSummary(
            id = team.teamId,
            name = team.name,
            shortName = team.shortName,
            abbreviation = team.shortName.take(3).uppercase(),
            logoUrl = team.logoUrl,
            colorHex = "00E676"
        )
        val roster = fetchTeamRosterPlayers(effectiveSlug, summary, isHome = true, forceRefresh = forceRefresh)
        val recentForm = runCatching { fetchTeamRecentForm(effectiveSlug, team.teamId, team.shortName) }.getOrNull()

        // Enrich top skill/QB players with latest finished game boxscore if available
        val lastFinishedId = recentForm?.matches?.firstOrNull()?.eventId.orEmpty()
        val enrichedRoster = if (lastFinishedId.isNotBlank()) {
            val matchBody = completedSummaryCache[lastFinishedId]
                ?: executeGet("$BASE_SITE_URL/$effectiveSlug/summary?event=$lastFinishedId")
            if (!matchBody.isNullOrBlank()) {
                runCatching {
                    val mRoot = JSONObject(matchBody)
                    val (hp, ap) = AmericanFootballParser.parseBoxscorePlayers(mRoot, summary, summary)
                    val byId = (hp + ap).associateBy { it.id }
                    roster.map { p ->
                        val cur = byId[p.id]
                        if (cur != null) {
                            p.copy(
                                currentMatchStats = cur.currentMatchStats,
                                recentMatches = listOfNotNull(cur.currentMatchStats),
                                impactRankScore = maxOf(p.impactRankScore, cur.impactRankScore),
                                highlightTag = cur.highlightTag.ifBlank { p.highlightTag }
                            )
                        } else p
                    }
                }.getOrDefault(roster)
            } else roster
        } else roster

        val sorted = enrichedRoster.sortedByDescending { it.impactRankScore }
        val overview = TeamPlayersOverview(
            team = team,
            featuredPlayers = sorted.take(6),
            allPlayers = sorted
        )
        if (sorted.isNotEmpty()) teamOverviewCache[cacheKey] = overview
        overview
    }

    suspend fun fetchTeamRecentForm(
        leagueSlug: String,
        teamId: String,
        teamName: String,
        excludeEventId: String = ""
    ): TeamRecentFormSummary? = withContext(Dispatchers.IO) {
        if (teamId.isBlank()) return@withContext null
        val effectiveSlug = if (leagueSlug == "all_american" || leagueSlug == "all") "nfl" else leagueSlug
        val key = "${effectiveSlug}_${teamId}_${excludeEventId}"
        recentFormCache[key]?.let { return@withContext it }

        val body = executeGet("$BASE_SITE_URL/$effectiveSlug/teams/$teamId/schedule") ?: return@withContext null
        val parsed = AmericanFootballParser.parseTeamSchedule(body, teamId, teamName, excludeEventId, ::formatIsoToLocal)
        if (parsed != null && parsed.matches.isNotEmpty()) recentFormCache[key] = parsed
        parsed
    }

    private fun fetchTeamRosterPlayers(
        leagueSlug: String,
        team: TeamSummary,
        isHome: Boolean,
        forceRefresh: Boolean = false
    ): List<FeaturedPlayerSummary> {
        val cacheKey = "${leagueSlug}_${team.id}"
        if (!forceRefresh) {
            rosterCache[cacheKey]?.let { if (it.isNotEmpty()) return it }
        }
        val body = executeGet("$BASE_SITE_URL/$leagueSlug/teams/${team.id}/roster") ?: return emptyList()
        val parsed = AmericanFootballParser.parseRoster(body, team, isHome)
        if (parsed.isNotEmpty()) rosterCache[cacheKey] = parsed
        return parsed
    }

    private fun buildFallbackLineup(team: TeamSummary, players: List<FeaturedPlayerSummary>): TeamLineup? {
        if (players.isEmpty()) return null
        val lineupPlayers = players.take(32).mapIndexed { idx, p ->
            LineupPlayer(
                name = p.name,
                jersey = p.jersey,
                position = p.position,
                isStarter = idx < 22
            )
        }
        return TeamLineup(team.id, team.name, "Depth Chart", lineupPlayers)
    }

    private fun fetchScoreboard(leagueSlug: String, dateParam: String?): List<FootballMatch> {
        val groupQuery = if (leagueSlug == "college-football") "groups=80&limit=100" else ""
        val url = buildString {
            append("$BASE_SITE_URL/$leagueSlug/scoreboard")
            val params = mutableListOf<String>()
            if (groupQuery.isNotBlank()) params.add(groupQuery)
            if (!dateParam.isNullOrBlank()) params.add("dates=$dateParam")
            if (params.isNotEmpty()) {
                append("?")
                append(params.joinToString("&"))
            }
        }
        val body = executeGet(url, forceNetwork = dateParam == null) ?: return emptyList()
        val root = JSONObject(body)
        val events = root.optJSONArray("events") ?: return emptyList()
        val leagueName = SupportedLeagues.bySlug(leagueSlug).name

        val list = mutableListOf<FootballMatch>()
        for (i in 0 until events.length()) {
            val ev = events.optJSONObject(i) ?: continue
            AmericanFootballParser.parseScoreboardEvent(
                ev = ev,
                leagueSlug = leagueSlug,
                leagueName = leagueName,
                parseIso = ::parseIsoMillis,
                formatLocal = ::formatIsoToLocal
            )?.let { list.add(it) }
        }
        return list
    }

    private fun executeGet(url: String, forceNetwork: Boolean = false): String? {
        val builder = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "GolMetricsAndroid/1.0")
        if (forceNetwork) {
            builder.cacheControl(okhttp3.CacheControl.FORCE_NETWORK)
            builder.header("Cache-Control", "no-cache, no-store, must-revalidate")
            builder.header("Pragma", "no-cache")
        }
        client.newCall(builder.build()).execute().use { response ->
            response.headers.getDate("Date")?.let { serverDate ->
                serverClockOffsetMs = serverDate.time - System.currentTimeMillis()
                hasServerClockOffset = true
            }
            if (!response.isSuccessful) {
                Log.w(TAG, "HTTP ${response.code} for $url")
                return null
            }
            return response.body?.string()
        }
    }

    private fun effectiveNowMillis(): Long = System.currentTimeMillis() + serverClockOffsetMs

    private fun localDayKeyFromMillis(epochMs: Long): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        fmt.timeZone = TimeZone.getDefault()
        return fmt.format(Date(epochMs))
    }

    private fun localDayKeyOffset(daysOffset: Int): String {
        val cal = Calendar.getInstance()
        cal.timeInMillis = effectiveNowMillis()
        cal.add(Calendar.DAY_OF_YEAR, daysOffset)
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        fmt.timeZone = cal.timeZone
        return fmt.format(cal.time)
    }

    private fun espnYyyyMmDdOffset(daysOffset: Int): String {
        val cal = Calendar.getInstance()
        cal.timeInMillis = effectiveNowMillis()
        cal.add(Calendar.DAY_OF_YEAR, daysOffset)
        val fmt = SimpleDateFormat("yyyyMMdd", Locale.US)
        fmt.timeZone = cal.timeZone
        return fmt.format(cal.time)
    }

    private fun buildQueryDateParams(option: DateFilterOption): List<String?> = when (option) {
        DateFilterOption.PAST_WEEK -> (0 downTo -7).map { espnYyyyMmDdOffset(it) }
        DateFilterOption.YESTERDAY -> listOf(espnYyyyMmDdOffset(-1), espnYyyyMmDdOffset(0))
        DateFilterOption.TODAY -> listOf(null, espnYyyyMmDdOffset(0))
        DateFilterOption.TOMORROW -> listOf(espnYyyyMmDdOffset(1), espnYyyyMmDdOffset(2))
        DateFilterOption.NEXT_DAYS -> (0..14).map { espnYyyyMmDdOffset(it) }
    }

    private fun filterMatchesForDateOption(
        matches: List<FootballMatch>,
        option: DateFilterOption
    ): List<FootballMatch> {
        val todayKey = localDayKeyOffset(0)
        val yesterdayKey = localDayKeyOffset(-1)
        val tomorrowKey = localDayKeyOffset(1)
        val pastWeekKeys = (0 downTo -7).map { localDayKeyOffset(it) }.toSet()
        val nextDaysKeys = (0..14).map { localDayKeyOffset(it) }.toSet()

        return matches.filter { match ->
            val matchEpoch = match.dateEpochMs.takeIf { it > 0L } ?: parseIsoMillis(match.dateIso)
            val dayKey = matchEpoch?.let { localDayKeyFromMillis(it) }.orEmpty()
            when (option) {
                DateFilterOption.PAST_WEEK -> match.status == MatchStatus.POST && dayKey in pastWeekKeys
                DateFilterOption.YESTERDAY -> dayKey == yesterdayKey
                DateFilterOption.TODAY -> match.status == MatchStatus.LIVE || dayKey == todayKey
                DateFilterOption.TOMORROW -> dayKey == tomorrowKey && match.status != MatchStatus.POST
                DateFilterOption.NEXT_DAYS -> match.status != MatchStatus.POST && dayKey in nextDaysKeys
            }
        }
    }

    private fun sortMatchesForDateOption(
        matches: List<FootballMatch>,
        option: DateFilterOption
    ): List<FootballMatch> = when (option) {
        DateFilterOption.PAST_WEEK -> matches.sortedWith(
            compareByDescending<FootballMatch> { it.dateEpochMs }.thenBy { it.leagueName }
        )
        DateFilterOption.YESTERDAY, DateFilterOption.TOMORROW, DateFilterOption.NEXT_DAYS -> matches.sortedWith(
            compareBy<FootballMatch> { if (it.status == MatchStatus.LIVE) 0 else 1 }
                .thenBy { it.dateEpochMs }
                .thenBy { it.leagueName }
        )
        DateFilterOption.TODAY -> matches.sortedWith { a, b ->
            val rankA = when (a.status) {
                MatchStatus.LIVE -> 0; MatchStatus.PRE -> 1; MatchStatus.POST -> 2
            }
            val rankB = when (b.status) {
                MatchStatus.LIVE -> 0; MatchStatus.PRE -> 1; MatchStatus.POST -> 2
            }
            when {
                rankA != rankB -> rankA.compareTo(rankB)
                a.status == MatchStatus.POST -> b.dateEpochMs.compareTo(a.dateEpochMs)
                else -> a.dateEpochMs.compareTo(b.dateEpochMs)
            }
        }
    }

    private fun parseIsoMillis(dateIso: String): Long? {
        if (dateIso.isBlank()) return null
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm'Z'",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mmXXX"
        )
        for (p in patterns) {
            try {
                val parser = SimpleDateFormat(p, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                val parsed = parser.parse(dateIso)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
            }
        }
        return null
    }

    private fun formatIsoToLocal(dateIso: String, cachedEpochMs: Long = 0L): Pair<String, String> {
        val epochMs = if (cachedEpochMs > 0L) cachedEpochMs else parseIsoMillis(dateIso) ?: return "--:--" to ""
        val parsed = Date(epochMs)
        val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        val dateFmt = SimpleDateFormat("dd MMM", Locale("es", "ES"))
        return timeFmt.format(parsed) to dateFmt.format(parsed)
    }
}
