package com.example.data

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import com.example.data.network.HttpStatusException
import com.example.data.network.TactiQNetworkClient
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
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

    private val client: OkHttpClient
        get() = TactiQNetworkClient.apiClient

    private val standingsCache = ConcurrentHashMap<String, List<StandingRow>>()
    private val recentFormCache = ConcurrentHashMap<String, TeamRecentFormSummary>()
    private val rosterCache = ConcurrentHashMap<String, List<FeaturedPlayerSummary>>()
    private val teamOverviewCache = ConcurrentHashMap<String, TeamPlayersOverview>()
    private val teamStatsCache = ConcurrentHashMap<String, String>()
    private val injuriesCache = ConcurrentHashMap<String, String>()
    private val completedSummaryCache = ConcurrentHashMap<String, String>()

    @Volatile
    private var serverClockOffsetMs: Long = 0L

    @Volatile
    private var hasServerClockOffset: Boolean = false

    suspend fun fetchLiveMatchesAllLeagues(): List<FootballMatch> = withContext(Dispatchers.IO) {
        val liveDateParams = listOf(
            LocalDateWindowHelper.espnYyyyMmDdOffset(effectiveNowMillis(), 0),
            LocalDateWindowHelper.espnYyyyMmDdOffset(effectiveNowMillis(), 1)
        ).distinct()
        coroutineScope {
            val results = SupportedLeagues.AMERICAN_SLUGS.flatMap { slug ->
                liveDateParams.map { dateParam ->
                    async(Dispatchers.IO) {
                        runCatching { fetchScoreboard(slug, dateParam) }
                    }
                }
            }.awaitAll()

            if (results.all { it.isFailure }) {
                throw results.firstNotNullOfOrNull { it.exceptionOrNull() }
                    ?: IllegalStateException("No se pudo conectar para obtener partidos de fútbol americano en vivo.")
            }

            val live = results.flatMap { it.getOrDefault(emptyList()) }
                .filter { it.status == MatchStatus.LIVE }
                .distinctBy { it.id }

            // Sin descargar summary?event={id} en masa desde la lista; usar únicamente tablas ya cacheadas
            val standingsMap = live.map { it.leagueSlug }.distinct()
                .associateWith { slug -> standingsCache[slug].orEmpty() }

            live.map { target ->
                val table = standingsMap[target.leagueSlug].orEmpty()
                val homeRow = target.homeStanding ?: table.find { it.teamId == target.homeTeam.id || it.teamName.equals(target.homeTeam.name, true) }
                val awayRow = target.awayStanding ?: table.find { it.teamId == target.awayTeam.id || it.teamName.equals(target.awayTeam.name, true) }
                val homeWithRec = enrichTeamRecord(target.homeTeam, homeRow)
                val awayWithRec = enrichTeamRecord(target.awayTeam, awayRow)
                val pred = AmericanFootballPredictionEngine.calculatePrediction(
                    homeTeam = homeWithRec,
                    awayTeam = awayWithRec,
                    homeStanding = homeRow,
                    awayStanding = awayRow,
                    status = target.status,
                    elapsedMinutes = target.currentMinute,
                    liveStats = target.stats,
                    situation = target.gridironSituation
                )
                target.copy(
                    homeTeam = homeWithRec,
                    awayTeam = awayWithRec,
                    homeStanding = homeRow,
                    awayStanding = awayRow,
                    prediction = pred
                )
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
                val homeWithRec = enrichTeamRecord(match.homeTeam, homeRow)
                val awayWithRec = enrichTeamRecord(match.awayTeam, awayRow)
                val pred = AmericanFootballPredictionEngine.calculatePrediction(
                    homeTeam = homeWithRec,
                    awayTeam = awayWithRec,
                    homeStanding = homeRow,
                    awayStanding = awayRow,
                    status = match.status,
                    elapsedMinutes = match.currentMinute,
                    liveStats = match.stats,
                    situation = match.gridironSituation
                )
                match.copy(
                    homeTeam = homeWithRec,
                    awayTeam = awayWithRec,
                    homeStanding = homeRow,
                    awayStanding = awayRow,
                    prediction = pred
                )
            }

            sortMatchesForDateOption(enriched, dateOption)
        }
    }

    suspend fun fetchMatchesForLeagueSlugs(
        slugs: List<String>,
        dateOption: DateFilterOption,
        fetchStandingsOnline: Boolean = false
    ): List<FootballMatch> = withContext(Dispatchers.IO) {
        val cleanSlugs = slugs.filter { it.isNotBlank() && it != "all" && it != "all_american" }.distinct()
        if (cleanSlugs.isEmpty()) return@withContext emptyList()
        val dateParams = buildQueryDateParams(dateOption)

        coroutineScope {
            val results = cleanSlugs.flatMap { slug ->
                dateParams.map { dateParam ->
                    async(Dispatchers.IO) {
                        runCatching { fetchScoreboard(slug, dateParam) }
                    }
                }
            }.awaitAll()

            if (results.all { it.isFailure }) {
                throw results.firstNotNullOfOrNull { it.exceptionOrNull() }
                    ?: IllegalStateException("No se pudo cargar el calendario de NFL/NCAAF.")
            }

            val raw = results.flatMap { it.getOrDefault(emptyList()) }.distinctBy { it.id }
            val filtered = filterMatchesForDateOption(raw, dateOption)
            val standingsMap = if (fetchStandingsOnline) {
                cleanSlugs.take(6).map { slug ->
                    async(Dispatchers.IO) { slug to runCatching { fetchStandings(slug) }.getOrDefault(emptyList()) }
                }.awaitAll().toMap()
            } else {
                cleanSlugs.associateWith { slug -> standingsCache[slug].orEmpty() }
            }

            val enriched = filtered.map { match ->
                val table = standingsMap[match.leagueSlug].orEmpty()
                val homeRow = table.find { it.teamId == match.homeTeam.id || it.teamName.equals(match.homeTeam.name, true) }
                val awayRow = table.find { it.teamId == match.awayTeam.id || it.teamName.equals(match.awayTeam.name, true) }
                val homeWithRec = enrichTeamRecord(match.homeTeam, homeRow)
                val awayWithRec = enrichTeamRecord(match.awayTeam, awayRow)
                val pred = AmericanFootballPredictionEngine.calculatePrediction(
                    homeTeam = homeWithRec,
                    awayTeam = awayWithRec,
                    homeStanding = homeRow,
                    awayStanding = awayRow,
                    status = match.status,
                    elapsedMinutes = match.currentMinute,
                    liveStats = match.stats,
                    situation = match.gridironSituation
                )
                match.copy(
                    homeTeam = homeWithRec,
                    awayTeam = awayWithRec,
                    homeStanding = homeRow,
                    awayStanding = awayRow,
                    prediction = pred
                )
            }
            sortMatchesForDateOption(enriched, dateOption)
        }
    }

    suspend fun fetchWatchedScoreboardsToday(favoriteLeagueSlugs: Set<String>): List<FootballMatch> =
        withContext(Dispatchers.IO) {
            val dateParams = listOf(
                LocalDateWindowHelper.espnYyyyMmDdOffset(effectiveNowMillis(), 0),
                LocalDateWindowHelper.espnYyyyMmDdOffset(effectiveNowMillis(), 1)
            ).distinct()
            coroutineScope {
                val slugs = (SupportedLeagues.AMERICAN_SLUGS +
                    favoriteLeagueSlugs.filter { it == "nfl" || it == "college-football" }).distinct()
                slugs.flatMap { slug ->
                    dateParams.map { dateParam ->
                        async(Dispatchers.IO) {
                            runCatching { fetchScoreboard(slug, dateParam) }.getOrDefault(emptyList())
                        }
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

    suspend fun fetchLiveMatchSummary(
        leagueSlug: String,
        eventId: String,
        existing: FootballMatch
    ): FootballMatch? = withContext(Dispatchers.IO) {
        val effectiveSlug = if (leagueSlug == "all_american" || leagueSlug == "all" || leagueSlug.isBlank()) {
            existing.leagueSlug.takeIf { it != "all_american" && it != "all" && it.isNotBlank() } ?: "nfl"
        } else leagueSlug
        val body = executeGet("$BASE_SITE_URL/$effectiveSlug/summary?event=$eventId", forceNetwork = true)
            ?: return@withContext null

        val root = runCatching { JSONObject(body) }.getOrNull() ?: return@withContext null
        val cachedStandings = listOfNotNull(existing.homeStanding, existing.awayStanding)
        val parsed = AmericanFootballParser.parseSummary(
            root = root,
            leagueSlug = effectiveSlug,
            eventId = eventId,
            standings = cachedStandings,
            parseIso = ::parseIsoMillis,
            formatLocal = ::formatIsoToLocal
        ) ?: return@withContext null

        if (parsed.status == MatchStatus.POST) {
            completedSummaryCache[eventId] = body
        }

        val homeStanding = parsed.homeStanding ?: existing.homeStanding
        val awayStanding = parsed.awayStanding ?: existing.awayStanding
        val homeWithRec = enrichTeamRecord(parsed.homeTeam, homeStanding)
        val awayWithRec = enrichTeamRecord(parsed.awayTeam, awayStanding)
        val mergedStats = parsed.stats.ifEmpty { existing.stats }
        val updatedPred = AmericanFootballPredictionEngine.calculatePrediction(
            homeTeam = homeWithRec,
            awayTeam = awayWithRec,
            homeStanding = homeStanding,
            awayStanding = awayStanding,
            status = parsed.status,
            elapsedMinutes = parsed.currentMinute,
            liveStats = mergedStats,
            situation = parsed.gridironSituation ?: existing.gridironSituation
        )

        parsed.copy(
            homeTeam = homeWithRec,
            awayTeam = awayWithRec,
            stats = mergedStats,
            events = parsed.events.ifEmpty { existing.events },
            gridironSituation = parsed.gridironSituation ?: existing.gridironSituation,
            homeStanding = homeStanding,
            awayStanding = awayStanding,
            prediction = updatedPred,
            homeRecentForm = existing.homeRecentForm,
            awayRecentForm = existing.awayRecentForm,
            homePlayers = existing.homePlayers,
            awayPlayers = existing.awayPlayers,
            featuredPlayers = existing.featuredPlayers,
            headToHead = existing.headToHead,
            homeInjuries = existing.homeInjuries,
            awayInjuries = existing.awayInjuries,
            homeLineup = existing.homeLineup,
            awayLineup = existing.awayLineup,
            broadcastChannels = parsed.broadcastChannels.ifEmpty { existing.broadcastChannels }
        )
    }

    suspend fun fetchMatchDetail(
        leagueSlug: String,
        eventId: String,
        forceRefresh: Boolean = false
    ): FootballMatch? = withContext(Dispatchers.IO) {
        val effectiveSlug = if (leagueSlug == "all_american" || leagueSlug == "all") "nfl" else leagueSlug
        val standings = runCatching { fetchStandings(effectiveSlug) }.getOrDefault(emptyList())
        val body = executeGet("$BASE_SITE_URL/$effectiveSlug/summary?event=$eventId", forceNetwork = true)
            ?: return@withContext null

        val root = runCatching { JSONObject(body) }.getOrNull() ?: return@withContext null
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

        val refreshInjuriesFromNetwork = forceRefresh || parsed.status == MatchStatus.PRE
        coroutineScope {
            val homeFormDef = async(Dispatchers.IO) {
                runCatching { fetchTeamRecentForm(effectiveSlug, parsed.homeTeam.id, parsed.homeTeam.shortName, parsed.id) }.getOrNull()
            }
            val awayFormDef = async(Dispatchers.IO) {
                runCatching { fetchTeamRecentForm(effectiveSlug, parsed.awayTeam.id, parsed.awayTeam.shortName, parsed.id) }.getOrNull()
            }
            val homeInjDef = async(Dispatchers.IO) {
                val key = "${effectiveSlug}_${parsed.homeTeam.id}"
                val cached = if (!refreshInjuriesFromNetwork) injuriesCache[key] else null
                cached ?: runCatching {
                    executeGet("$BASE_SITE_URL/$effectiveSlug/teams/${parsed.homeTeam.id}?enable=injuries", forceNetwork = refreshInjuriesFromNetwork)
                }.getOrNull()?.also { injuriesCache[key] = it }
            }
            val awayInjDef = async(Dispatchers.IO) {
                val key = "${effectiveSlug}_${parsed.awayTeam.id}"
                val cached = if (!refreshInjuriesFromNetwork) injuriesCache[key] else null
                cached ?: runCatching {
                    executeGet("$BASE_SITE_URL/$effectiveSlug/teams/${parsed.awayTeam.id}?enable=injuries", forceNetwork = refreshInjuriesFromNetwork)
                }.getOrNull()?.also { injuriesCache[key] = it }
            }
            val homeStatsDef = async(Dispatchers.IO) {
                val key = "${effectiveSlug}_${parsed.homeTeam.id}"
                teamStatsCache[key] ?: runCatching {
                    executeGet("$BASE_SITE_URL/$effectiveSlug/teams/${parsed.homeTeam.id}/statistics")
                }.getOrNull()?.also { teamStatsCache[key] = it }
            }
            val awayStatsDef = async(Dispatchers.IO) {
                val key = "${effectiveSlug}_${parsed.awayTeam.id}"
                teamStatsCache[key] ?: runCatching {
                    executeGet("$BASE_SITE_URL/$effectiveSlug/teams/${parsed.awayTeam.id}/statistics")
                }.getOrNull()?.also { teamStatsCache[key] = it }
            }

            val scoreLabel = if (parsed.status != MatchStatus.PRE) {
                "${parsed.homeTeam.score ?: 0} - ${parsed.awayTeam.score ?: 0}"
            } else ""
            val boxPlayers = AmericanFootballParser.parseBoxscorePlayers(
                root = root,
                homeTeam = parsed.homeTeam,
                awayTeam = parsed.awayTeam,
                eventId = parsed.id,
                dateDisplay = parsed.localDateDisplay,
                matchScoreDisplay = scoreLabel
            )
            val leaderPlayers = AmericanFootballParser.parseSummaryLeaders(
                root = root,
                homeTeam = parsed.homeTeam,
                awayTeam = parsed.awayTeam
            )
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
            val seasonStats = AmericanFootballParser.parseTeamSeasonEfficiencyStats(
                homeStatsDef.await(),
                awayStatsDef.await()
            )
            val mergedStats = (parsed.stats + seasonStats).distinctBy { it.key }
            val homeWithRec = enrichTeamRecord(parsed.homeTeam, parsed.homeStanding)
            val awayWithRec = enrichTeamRecord(parsed.awayTeam, parsed.awayStanding)

            fun mergeBasePlayers(
                boxList: List<FeaturedPlayerSummary>,
                leaderList: List<FeaturedPlayerSummary>,
                rosterList: List<FeaturedPlayerSummary>
            ): List<FeaturedPlayerSummary> {
                val merged = linkedMapOf<String, FeaturedPlayerSummary>()
                boxList.forEach { p -> merged[p.id.ifBlank { p.name }] = p }
                leaderList.forEach { lp ->
                    val key = lp.id.ifBlank { lp.name }
                    val existing = merged[key]
                    if (existing == null) {
                        merged[key] = lp
                    } else {
                        merged[key] = existing.copy(
                            seasonPassingYards = maxOf(existing.seasonPassingYards, lp.seasonPassingYards),
                            seasonRushingYards = maxOf(existing.seasonRushingYards, lp.seasonRushingYards),
                            seasonReceivingYards = maxOf(existing.seasonReceivingYards, lp.seasonReceivingYards),
                            seasonTouchdowns = maxOf(existing.seasonTouchdowns, lp.seasonTouchdowns),
                            impactRankScore = maxOf(existing.impactRankScore, lp.impactRankScore),
                            headshotUrl = existing.headshotUrl.ifBlank { lp.headshotUrl }
                        )
                    }
                }
                rosterList.forEach { rp ->
                    val key = rp.id.ifBlank { rp.name }
                    merged.putIfAbsent(key, rp)
                }
                return merged.values.toList()
            }

            val homeBasePlayers = mergeBasePlayers(boxPlayers.first, leaderPlayers.first, homeRosterFallbackDef.await())
            val awayBasePlayers = mergeBasePlayers(boxPlayers.second, leaderPlayers.second, awayRosterFallbackDef.await())

            val homeEnrichedDef = async(Dispatchers.IO) {
                enrichPlayersWithRecentGames(
                    leagueSlug = effectiveSlug,
                    team = homeWithRec,
                    isHome = true,
                    basePlayers = homeBasePlayers,
                    recentForm = homeForm
                )
            }
            val awayEnrichedDef = async(Dispatchers.IO) {
                enrichPlayersWithRecentGames(
                    leagueSlug = effectiveSlug,
                    team = awayWithRec,
                    isHome = false,
                    basePlayers = awayBasePlayers,
                    recentForm = awayForm
                )
            }

            val homePlayers = homeEnrichedDef.await()
            val awayPlayers = awayEnrichedDef.await()
            val featured = (homePlayers + awayPlayers)
                .sortedByDescending { it.impactRankScore }
                .take(8)

            val homeLineup = parsed.homeLineup ?: buildFallbackLineup(homeWithRec, homePlayers)
            val awayLineup = parsed.awayLineup ?: buildFallbackLineup(awayWithRec, awayPlayers)

            val homeInjuries = AmericanFootballParser.parseInjuries(root, homeWithRec.id, homeWithRec.shortName, true, homeInjDef.await())
            val awayInjuries = AmericanFootballParser.parseInjuries(root, awayWithRec.id, awayWithRec.shortName, false, awayInjDef.await())
            val headToHead = AmericanFootballParser.parseHeadToHead(root, parsed.id, homeWithRec, awayWithRec, homeForm, ::formatIsoToLocal, awayForm)

            val updatedPred = AmericanFootballPredictionEngine.calculatePrediction(
                homeTeam = homeWithRec,
                awayTeam = awayWithRec,
                homeStanding = parsed.homeStanding,
                awayStanding = parsed.awayStanding,
                status = parsed.status,
                elapsedMinutes = parsed.currentMinute,
                liveStats = mergedStats,
                situation = parsed.gridironSituation
            )

            parsed.copy(
                homeTeam = homeWithRec,
                awayTeam = awayWithRec,
                stats = mergedStats,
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
                LeagueTeamOption(it.teamId, it.teamName, it.shortName, it.logoUrl, it.rank, effectiveSlug)
            }
        }
        val body = executeGet("$BASE_SITE_URL/$effectiveSlug/teams?limit=50") ?: return@withContext emptyList()
        AmericanFootballParser.parseTeamsList(body).map { it.copy(leagueSlug = effectiveSlug) }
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
        coroutineScope {
            val rosterDef = async(Dispatchers.IO) {
                fetchTeamRosterPlayers(effectiveSlug, summary, isHome = true, forceRefresh = forceRefresh)
            }
            val recentFormDef = async(Dispatchers.IO) {
                runCatching { fetchTeamRecentForm(effectiveSlug, team.teamId, team.shortName) }.getOrNull()
            }
            val roster = rosterDef.await()
            val recentForm = recentFormDef.await()

            val enrichedRoster = enrichPlayersWithRecentGames(
                leagueSlug = effectiveSlug,
                team = summary,
                isHome = true,
                basePlayers = roster,
                recentForm = recentForm
            )

            val overview = TeamPlayersOverview(
                team = team,
                featuredPlayers = enrichedRoster.take(8),
                allPlayers = enrichedRoster
            )
            if (enrichedRoster.isNotEmpty()) teamOverviewCache[cacheKey] = overview
            overview
        }
    }

    fun getCachedOverviewPlayers(): List<FeaturedPlayerSummary> =
        teamOverviewCache.values.flatMap { it.allPlayers }

    suspend fun searchPlayersForGlobalSearch(
        query: String,
        loadedMatches: List<FootballMatch> = emptyList(),
        matchedTeams: List<LeagueTeamOption> = emptyList(),
        maxResults: Int = 10
    ): List<FeaturedPlayerSummary> = withContext(Dispatchers.IO) {
        val normQ = normalizeSearchText(query)
        if (normQ.length < 2) return@withContext emptyList()

        val found = linkedMapOf<String, FeaturedPlayerSummary>()
        fun addIfMatches(p: FeaturedPlayerSummary, forceAccept: Boolean = false) {
            if (p.name.isBlank()) return
            val matches = forceAccept ||
                normalizeSearchText(p.name).contains(normQ) ||
                normalizeSearchText(p.shortName).contains(normQ) ||
                normalizeSearchText(p.teamName).contains(normQ) ||
                normalizeSearchText(p.teamAbbr).contains(normQ) ||
                (p.jersey.isNotBlank() && p.jersey == normQ)
            if (!matches) return
            val key = "${normalizeSearchText(p.name)}_${p.teamId.ifBlank { normalizeSearchText(p.teamName) }}"
            val existing = found[key]
            if (existing == null || p.recentMatches.size > existing.recentMatches.size || p.impactRankScore > existing.impactRankScore) {
                found[key] = p
            }
        }

        teamOverviewCache.values.forEach { ov -> ov.allPlayers.forEach { addIfMatches(it) } }
        loadedMatches.forEach { m -> (m.featuredPlayers + m.homePlayers + m.awayPlayers).forEach { addIfMatches(it) } }

        runCatching {
            val encoded = URLEncoder.encode(query.trim(), "UTF-8")
            val url = "https://site.web.api.espn.com/apis/common/v3/search?query=$encoded&limit=10&type=player&sport=football"
            val body = executeGet(url)
            if (!body.isNullOrBlank()) {
                val root = JSONObject(body)
                fun parseItem(obj: JSONObject) {
                    val name = obj.optString("displayName").ifBlank { obj.optString("name") }.trim()
                    if (name.isBlank()) return
                    val id = obj.optString("id").ifBlank { "am_${normalizeSearchText(name)}" }
                    val jersey = obj.optString("jersey")
                    val headshot = obj.optJSONObject("image")?.optString("default").orEmpty()
                        .ifBlank { obj.optJSONObject("headshot")?.optString("href").orEmpty() }
                    var teamId = ""
                    var teamName = ""
                    var teamAbbr = ""
                    val rels = obj.optJSONArray("teamRelationships")
                    if (rels != null && rels.length() > 0) {
                        val core = rels.optJSONObject(0)?.optJSONObject("core") ?: rels.optJSONObject(0)
                        if (core != null) {
                            teamId = core.optString("id")
                            teamName = core.optString("displayName").ifBlank { core.optString("shortDisplayName") }
                            teamAbbr = core.optString("abbreviation")
                        }
                    }
                    if (teamName.isBlank()) {
                        teamName = obj.optString("subtitle").substringBefore("•").substringBefore("·").trim()
                    }
                    val pos = obj.optJSONObject("position")?.optString("abbreviation").orEmpty()
                        .ifBlank { obj.optString("position") }
                    addIfMatches(
                        FeaturedPlayerSummary(
                            id = id,
                            name = name,
                            shortName = obj.optString("shortName").ifBlank { name },
                            jersey = jersey,
                            position = pos.ifBlank { "ATH" },
                            headshotUrl = headshot,
                            teamId = teamId,
                            teamName = teamName,
                            teamAbbr = teamAbbr.ifBlank { teamName.take(3).uppercase() },
                            isHome = true,
                            highlightTag = "Jugador ESPN",
                            impactRankScore = 1.5,
                            sport = SportMode.AMERICAN_FOOTBALL
                        ),
                        forceAccept = true
                    )
                }
                val items = root.optJSONArray("items") ?: JSONArray()
                for (i in 0 until items.length()) items.optJSONObject(i)?.let(::parseItem)
                val results = root.optJSONArray("results") ?: JSONArray()
                for (i in 0 until results.length()) {
                    val contents = results.optJSONObject(i)?.optJSONArray("contents") ?: continue
                    for (j in 0 until contents.length()) contents.optJSONObject(j)?.let(::parseItem)
                }
            }
        }

        if (matchedTeams.isNotEmpty() && found.size < 4) {
            matchedTeams.take(1).forEach { team ->
                val slug = team.leagueSlug.ifBlank { "nfl" }
                val summary = TeamSummary(
                    id = team.teamId,
                    name = team.name,
                    shortName = team.shortName,
                    abbreviation = team.shortName.take(3).uppercase(),
                    logoUrl = team.logoUrl,
                    colorHex = "00E676"
                )
                runCatching { fetchTeamRosterPlayers(slug, summary, isHome = true) }
                    .getOrDefault(emptyList())
                    .forEach { addIfMatches(it) }
            }
        }

        found.values
            .sortedWith(
                compareByDescending<FeaturedPlayerSummary> { normalizeSearchText(it.name).contains(normQ) }
                    .thenByDescending { it.impactRankScore }
                    .thenBy { it.name }
            )
            .take(maxResults)
    }

    suspend fun enrichPlayerForDetailCard(
        player: FeaturedPlayerSummary,
        leagueSlugHint: String = "nfl"
    ): FeaturedPlayerSummary = withContext(Dispatchers.IO) {
        if (player.recentMatches.isNotEmpty() || player.teamId.isBlank()) return@withContext player
        val effectiveSlug = if (leagueSlugHint.isBlank() || leagueSlugHint == "all_american" || leagueSlugHint == "all") "nfl" else leagueSlugHint
        val ov = runCatching {
            fetchTeamPlayersOverview(
                leagueSlug = effectiveSlug,
                team = LeagueTeamOption(
                    teamId = player.teamId,
                    name = player.teamName.ifBlank { "Equipo" },
                    shortName = player.teamName.ifBlank { "Equipo" },
                    logoUrl = "",
                    leagueSlug = effectiveSlug
                ),
                forceRefresh = false
            )
        }.getOrNull() ?: return@withContext player
        val normTarget = normalizeSearchText(player.name)
        ov.allPlayers.firstOrNull { it.id == player.id }
            ?: ov.allPlayers.firstOrNull { normalizeSearchText(it.name) == normTarget }
            ?: player
    }

    suspend fun buildTeamContextMatchForAi(
        leagueSlug: String,
        team: LeagueTeamOption
    ): FootballMatch = withContext(Dispatchers.IO) {
        val effectiveSlug = if (leagueSlug == "all_american" || leagueSlug == "all") "nfl" else leagueSlug
        val standings = runCatching { fetchStandings(effectiveSlug) }.getOrDefault(emptyList())
        val scheduleBody = runCatching {
            executeGet("$BASE_SITE_URL/$effectiveSlug/teams/${team.teamId}/schedule")
        }.getOrNull()

        val upcoming = if (!scheduleBody.isNullOrBlank()) {
            AmericanFootballParser.parseNextUpcomingMatch(
                body = scheduleBody,
                teamId = team.teamId,
                leagueSlug = effectiveSlug,
                parseIso = ::parseIsoMillis,
                formatLocal = ::formatIsoToLocal
            )
        } else null

        if (upcoming != null) {
            val homeRow = standings.find { it.teamId == upcoming.homeTeam.id || it.teamName.equals(upcoming.homeTeam.name, true) }
            val awayRow = standings.find { it.teamId == upcoming.awayTeam.id || it.teamName.equals(upcoming.awayTeam.name, true) }
            val homeForm = runCatching { fetchTeamRecentForm(effectiveSlug, upcoming.homeTeam.id, upcoming.homeTeam.shortName, upcoming.id) }.getOrNull()
            val awayForm = runCatching { fetchTeamRecentForm(effectiveSlug, upcoming.awayTeam.id, upcoming.awayTeam.shortName, upcoming.id) }.getOrNull()
            val homeWithRec = enrichTeamRecord(upcoming.homeTeam, homeRow)
            val awayWithRec = enrichTeamRecord(upcoming.awayTeam, awayRow)
            val pred = AmericanFootballPredictionEngine.calculatePrediction(
                homeTeam = homeWithRec,
                awayTeam = awayWithRec,
                homeStanding = homeRow,
                awayStanding = awayRow,
                status = upcoming.status,
                elapsedMinutes = upcoming.currentMinute,
                liveStats = upcoming.stats,
                situation = upcoming.gridironSituation
            )
            return@withContext upcoming.copy(
                homeTeam = homeWithRec,
                awayTeam = awayWithRec,
                homeStanding = homeRow,
                awayStanding = awayRow,
                homeRecentForm = homeForm,
                awayRecentForm = awayForm,
                prediction = pred
            )
        }

        val teamRow = standings.find { it.teamId == team.teamId || it.teamName.equals(team.name, true) }
        val recentForm = runCatching { fetchTeamRecentForm(effectiveSlug, team.teamId, team.shortName) }.getOrNull()
        val teamSummary = enrichTeamRecord(
            TeamSummary(
                id = team.teamId,
                name = team.name,
                shortName = team.shortName,
                abbreviation = team.shortName.take(3).uppercase(),
                logoUrl = team.logoUrl,
                colorHex = "00E676"
            ),
            teamRow
        )
        val oppSummary = TeamSummary(
            id = "next_opp",
            name = "Próximo Rival",
            shortName = "Próximo Rival",
            abbreviation = "RIV",
            logoUrl = "",
            colorHex = "00B0FF"
        )
        val pred = AmericanFootballPredictionEngine.calculatePrediction(
            homeTeam = teamSummary,
            awayTeam = oppSummary,
            homeStanding = teamRow,
            awayStanding = null,
            status = MatchStatus.PRE,
            elapsedMinutes = 0,
            liveStats = emptyList()
        )
        FootballMatch(
            id = "ctx_${effectiveSlug}_${team.teamId}",
            leagueSlug = effectiveSlug,
            leagueName = SupportedLeagues.bySlug(effectiveSlug).name,
            dateIso = "",
            localTimeDisplay = "Próximo Juego",
            localDateDisplay = "Temporada",
            status = MatchStatus.PRE,
            statusDetail = "Proyección de temporada",
            clockDisplay = "00:00",
            currentMinute = 0,
            venue = "",
            homeTeam = teamSummary,
            awayTeam = oppSummary,
            prediction = pred,
            homeStanding = teamRow,
            homeRecentForm = recentForm,
            sport = SportMode.AMERICAN_FOOTBALL
        )
    }

    private suspend fun enrichPlayersWithRecentGames(
        leagueSlug: String,
        team: TeamSummary,
        isHome: Boolean,
        basePlayers: List<FeaturedPlayerSummary>,
        recentForm: TeamRecentFormSummary?
    ): List<FeaturedPlayerSummary> = coroutineScope {
        val last5Games = recentForm?.matches?.take(5).orEmpty()
        if (last5Games.isEmpty()) {
            return@coroutineScope basePlayers.sortedByDescending { it.impactRankScore }
        }

        val gameBoxscores = last5Games.map { rm ->
            async(Dispatchers.IO) {
                val matchBody = completedSummaryCache[rm.eventId]
                    ?: executeGet("$BASE_SITE_URL/$leagueSlug/summary?event=${rm.eventId}")
                        ?.also { completedSummaryCache[rm.eventId] = it }
                if (matchBody.isNullOrBlank()) return@async rm to emptyList<FeaturedPlayerSummary>()
                val oppTeam = TeamSummary(
                    id = "opp_${rm.eventId}",
                    name = rm.opponentName,
                    shortName = rm.opponentName,
                    abbreviation = rm.opponentName.take(3).uppercase(),
                    logoUrl = rm.opponentLogo,
                    colorHex = "00B0FF"
                )
                val parsedPair = runCatching {
                    val mRoot = JSONObject(matchBody)
                    val hTeam = if (rm.isHome) team else oppTeam
                    val aTeam = if (rm.isHome) oppTeam else team
                    AmericanFootballParser.parseBoxscorePlayers(
                        root = mRoot,
                        homeTeam = hTeam,
                        awayTeam = aTeam,
                        eventId = rm.eventId,
                        dateDisplay = rm.dateDisplay,
                        matchScoreDisplay = "${rm.teamGoals} - ${rm.opponentGoals}"
                    )
                }.getOrNull()
                val teamPlayersInGame = parsedPair?.let { (hp, ap) ->
                    (hp + ap).filter { it.teamId == team.id }
                }.orEmpty()
                rm to teamPlayersInGame
            }
        }.awaitAll()

        val linesByPlayer = linkedMapOf<String, MutableList<PlayerMatchStatLine>>()
        val discoveredMeta = linkedMapOf<String, FeaturedPlayerSummary>()

        gameBoxscores.forEach { (_, boxList) ->
            boxList.forEach { boxPlayer ->
                val line = boxPlayer.currentMatchStats ?: return@forEach
                linesByPlayer.getOrPut(boxPlayer.id) { mutableListOf() }.add(line)
                discoveredMeta.putIfAbsent(boxPlayer.id, boxPlayer.copy(isHome = isHome))
            }
        }

        val baseMap = basePlayers.associateBy { it.id }
        val mergedIds = (basePlayers.map { it.id } + discoveredMeta.keys).distinct()

        mergedIds.mapNotNull { pid ->
            val base = baseMap[pid] ?: discoveredMeta[pid] ?: return@mapNotNull null
            val lines = linesByPlayer[pid]?.take(5).orEmpty()
            if (lines.isEmpty()) return@mapNotNull base

            val totalPassYds = lines.sumOf { it.passingYards }
            val totalCmp = lines.sumOf { it.completions }
            val totalAtt = lines.sumOf { it.passAttempts }
            val totalPassTd = lines.sumOf { it.passingTouchdowns }
            val totalRushYds = lines.sumOf { it.rushingYards }
            val totalCarries = lines.sumOf { it.rushingAttempts }
            val totalRecYds = lines.sumOf { it.receivingYards }
            val totalRec = lines.sumOf { it.receptions }
            val totalTargets = lines.sumOf { it.targets }
            val totalTds = lines.sumOf { it.touchdowns }
            val totalTackles = lines.sumOf { it.tackles }
            val totalSacks = lines.sumOf { it.sacks }
            val totalInts = lines.sumOf { it.interceptions }
            val avgImpact = lines.map { it.impactScoreFor(base.position) }.average()

            val updated = base.copy(
                recentMatches = lines,
                seasonAppearances = maxOf(base.seasonAppearances, lines.size),
                seasonPassingYards = totalPassYds,
                seasonCompletions = totalCmp,
                seasonPassAttempts = totalAtt,
                seasonPassingTouchdowns = totalPassTd,
                seasonRushingYards = totalRushYds,
                seasonRushingAttempts = totalCarries,
                seasonReceivingYards = totalRecYds,
                seasonReceptions = totalRec,
                seasonTargets = totalTargets,
                seasonTouchdowns = totalTds,
                seasonTackles = totalTackles,
                seasonSacks = totalSacks,
                seasonInterceptions = totalInts,
                impactRankScore = maxOf(base.impactRankScore * 0.2, avgImpact + lines.size * 2.0)
            )
            val tag = buildAggregatedAmericanTag(updated, lines.size)
            updated.copy(highlightTag = tag.ifBlank { base.highlightTag })
        }.sortedByDescending { it.impactRankScore }
    }

    private fun buildAggregatedAmericanTag(player: FeaturedPlayerSummary, games: Int): String {
        if (games <= 0) return player.highlightTag
        val n = games.toDouble()
        return when (player.americanPosGroup()) {
            AmericanFootballPosGroup.QB -> {
                val ypg = (player.seasonPassingYards / n).roundToInt()
                val pct = player.seasonCompletionPct.roundToInt()
                "$ypg Yd/p • ${player.seasonPassingTouchdowns} TD • $pct% Comp"
            }
            AmericanFootballPosGroup.SKILL_OFFENSE -> {
                val rushAvg = (player.seasonRushingYards / n).roundToInt()
                val recAvg = (player.seasonReceivingYards / n).roundToInt()
                buildString {
                    if (player.seasonRushingYards >= player.seasonReceivingYards && player.seasonRushingYards > 0) {
                        append("$rushAvg Terr/p")
                        if (player.seasonReceivingYards > 0) append(" • $recAvg Rec/p")
                    } else if (player.seasonReceivingYards > 0) {
                        append("$recAvg Rec/p")
                        if (player.seasonReceptions > 0) append(" • ${player.seasonReceptions} Recep")
                    }
                    if (player.seasonTouchdowns > 0) {
                        if (isNotEmpty()) append(" • ")
                        append("${player.seasonTouchdowns} TD")
                    }
                }
            }
            AmericanFootballPosGroup.DEFENSE -> buildString {
                append("${player.seasonTackles} Tck")
                if (player.seasonSacks > 0.0) {
                    val sTxt = if (player.seasonSacks % 1.0 == 0.0) "${player.seasonSacks.toInt()}" else String.format(Locale.US, "%.1f", player.seasonSacks)
                    append(" • $sTxt Sck")
                }
                if (player.seasonInterceptions > 0) {
                    append(" • ${player.seasonInterceptions} INT")
                }
            }
            AmericanFootballPosGroup.SPECIAL_OTHER -> player.highlightTag
        }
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
        val effectiveDate = dateParam?.takeIf { it.isNotBlank() }
            ?: LocalDateWindowHelper.espnYyyyMmDdOffset(effectiveNowMillis(), 0)
        val url = buildString {
            append("$BASE_SITE_URL/$leagueSlug/scoreboard?dates=$effectiveDate")
            if (groupQuery.isNotBlank()) {
                append("&")
                append(groupQuery)
            }
        }
        val body = executeGet(url, forceNetwork = true, throwOnHttpError = true)
            ?: throw java.io.IOException("Respuesta HTTP vacía para $leagueSlug")
        val root = runCatching { JSONObject(body) }.getOrNull()
            ?: throw java.io.IOException("Respuesta JSON inválida para $leagueSlug")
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

    private fun appendCacheBuster(url: String): String {
        val sep = if ('?' in url) '&' else '?'
        return "${url}${sep}_t=${System.currentTimeMillis()}"
    }

    private fun executeGet(
        url: String,
        forceNetwork: Boolean = true,
        throwOnHttpError: Boolean = false
    ): String? {
        val targetUrl = if (forceNetwork) appendCacheBuster(url) else url
        val builder = Request.Builder()
            .url(targetUrl)
        if (forceNetwork) {
            builder.cacheControl(okhttp3.CacheControl.FORCE_NETWORK)
            builder.header("Cache-Control", "no-cache")
        }
        client.newCall(builder.build()).execute().use { response ->
            response.headers.getDate("Date")?.let { serverDate ->
                serverClockOffsetMs = serverDate.time - System.currentTimeMillis()
                hasServerClockOffset = true
            }
            if (response.code != 200) {
                Log.w(TAG, "HTTP ${response.code} ${response.message} for $targetUrl")
                if (throwOnHttpError) {
                    throw HttpStatusException(response.code, response.message, targetUrl)
                }
                return null
            }
            return response.body?.string()
        }
    }

    private fun enrichTeamRecord(team: TeamSummary, row: StandingRow?): TeamSummary {
        if (team.recordSummary.isNotBlank() || row == null || row.played == 0) return team
        val formatted = if (row.draws > 0) "${row.wins}-${row.losses}-${row.draws}" else "${row.wins}-${row.losses}"
        return team.copy(recordSummary = formatted)
    }

    private fun effectiveNowMillis(): Long = System.currentTimeMillis()

    private fun buildQueryDateParams(option: DateFilterOption): List<String> =
        LocalDateWindowHelper.buildQueryDateParams("nfl", option, effectiveNowMillis())

    private fun filterMatchesForDateOption(
        matches: List<FootballMatch>,
        option: DateFilterOption
    ): List<FootballMatch> =
        LocalDateWindowHelper.filterMatchesForDateOption(matches, option, effectiveNowMillis())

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

    private fun parseIsoMillis(dateIso: String): Long? =
        LocalDateWindowHelper.parseUtcIsoToEpochMillis(dateIso)

    private fun formatIsoToLocal(dateIso: String, cachedEpochMs: Long = 0L): Pair<String, String> {
        val epochMs = if (cachedEpochMs > 0L) cachedEpochMs else parseIsoMillis(dateIso) ?: return "--:--" to ""
        return LocalDateWindowHelper.formatEpochToLocal(epochMs)
    }
}
