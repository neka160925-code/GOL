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
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

enum class DateFilterOption(val label: String) {
    PAST_WEEK("Últ. 7 días"),
    YESTERDAY("Ayer"),
    TODAY("Hoy"),
    TOMORROW("Mañana"),
    NEXT_DAYS("Próx. 14 días")
}

class FootballRepository {

    companion object {
        private const val TAG = "FootballRepository"
        private const val BASE_SITE_URL = "https://site.api.espn.com/apis/site/v2/sports/soccer"
        private const val BASE_STANDINGS_URL = "https://site.api.espn.com/apis/v2/sports/soccer"
    }

    private val client: OkHttpClient
        get() = TactiQNetworkClient.apiClient

    // In-memory cache of standings, team recent form, rosters, and completed summaries
    private val standingsCache = ConcurrentHashMap<String, List<StandingRow>>()
    private val recentFormCache = ConcurrentHashMap<String, TeamRecentFormSummary>()
    private val teamRosterCache = ConcurrentHashMap<String, List<RosterPlayerSeed>>()
    private val completedSummaryCache = ConcurrentHashMap<String, String>()
    private val teamPlayersOverviewCache = ConcurrentHashMap<String, TeamPlayersOverview>()
    private val teamInjuriesCache = ConcurrentHashMap<String, String>()
    private val teamDomesticLeagueCache = ConcurrentHashMap<String, String>()

    @Volatile
    private var upcomingPoolCache: Pair<Long, List<FootballMatch>>? = null

    @Volatile
    private var serverClockOffsetMs: Long = 0L

    @Volatile
    private var hasServerClockOffset: Boolean = false

    suspend fun fetchLiveMatchesAllLeagues(): List<FootballMatch> = withContext(Dispatchers.IO) {
        val liveDateParams = listOf(espnYyyyMmDdOffset(0), espnYyyyMmDdOffset(1)).distinct()
        coroutineScope {
            // Query ESPN global soccer scoreboard ("all") and major leagues in parallel with mandatory ?dates=YYYYMMDD
            val globalDeferred = liveDateParams.map { d ->
                async(Dispatchers.IO) {
                    runCatching { fetchScoreboardForLeague("all", d) }
                }
            }
            val topDeferred = SupportedLeagues.TOP_GLOBAL_SLUGS.flatMap { slug ->
                liveDateParams.map { d ->
                    async(Dispatchers.IO) {
                        runCatching { fetchScoreboardForLeague(slug, d) }
                    }
                }
            }

            val globalRes = globalDeferred.awaitAll()
            val topRes = topDeferred.awaitAll()
            val allResults = globalRes + topRes

            if (allResults.all { it.isFailure }) {
                val firstErr = allResults.firstNotNullOfOrNull { it.exceptionOrNull() }
                throw firstErr ?: IllegalStateException("No se pudo conectar para obtener partidos en vivo.")
            }

            // Prefer detailed league-specific items over generic "all" items when deduplicating by match id
            val combinedLive = (topRes.flatMap { it.getOrDefault(emptyList()) } +
                globalRes.flatMap { it.getOrDefault(emptyList()) })
                .filter { it.status == MatchStatus.LIVE }
                .distinctBy { it.id }

            val activeSlugs = combinedLive.map { it.leagueSlug }
                .filter { it != "all" }
                .distinct()
            // Usar únicamente tablas ya cacheadas y sin descargar summary?event={id} en masa desde la lista
            val standingsMap = activeSlugs.associateWith { slug -> standingsCache[slug].orEmpty() }

            val hydratedLive = combinedLive.map { target ->
                val leagueTable = standingsMap[target.leagueSlug].orEmpty()
                val homeRow = target.homeStanding ?: leagueTable.find {
                    it.teamId == target.homeTeam.id || it.teamName.equals(target.homeTeam.name, true)
                }
                val awayRow = target.awayStanding ?: leagueTable.find {
                    it.teamId == target.awayTeam.id || it.teamName.equals(target.awayTeam.name, true)
                }
                val updatedPred = PoissonPredictionEngine.calculatePrediction(
                    homeTeam = target.homeTeam,
                    awayTeam = target.awayTeam,
                    homeStanding = homeRow,
                    awayStanding = awayRow,
                    status = target.status,
                    currentMinute = target.currentMinute,
                    liveStats = target.stats
                )
                target.copy(
                    homeStanding = homeRow,
                    awayStanding = awayRow,
                    prediction = updatedPred
                )
            }

            hydratedLive.sortedByDescending { it.currentMinute }
        }
    }

    suspend fun fetchStandings(leagueSlug: String, forceRefresh: Boolean = false): List<StandingRow> {
        if (leagueSlug == "all") return emptyList()
        if (!forceRefresh) {
            standingsCache[leagueSlug]?.let { if (it.isNotEmpty()) return it }
        }
        return withContext(Dispatchers.IO) {
            val url = "$BASE_STANDINGS_URL/$leagueSlug/standings"
            val body = executeGet(url, forceNetwork = forceRefresh) ?: return@withContext emptyList()
            val parsed = parseStandings(body)
            val enriched = if (parsed.isNotEmpty() && parsed.any { it.form.isBlank() }) {
                val recentForms = runCatching { fetchLeagueRecentForms(leagueSlug) }.getOrDefault(emptyMap())
                if (recentForms.isNotEmpty()) {
                    parsed.map { row ->
                        if (row.form.isBlank()) {
                            row.copy(form = recentForms[row.teamId].orEmpty())
                        } else {
                            row
                        }
                    }
                } else {
                    parsed
                }
            } else {
                parsed
            }
            if (enriched.isNotEmpty()) {
                standingsCache[leagueSlug] = enriched
            }
            enriched
        }
    }

    private suspend fun fetchLeagueRecentForms(leagueSlug: String): Map<String, String> {
        val startDate = espnYyyyMmDdOffset(-42)
        val endDate = espnYyyyMmDdOffset(0)
        val url = "$BASE_SITE_URL/$leagueSlug/scoreboard?dates=$startDate-$endDate&limit=200"
        val body = executeGet(url) ?: return emptyMap()
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return emptyMap()
        val events = root.optJSONArray("events") ?: return emptyMap()

        val teamResults = mutableMapOf<String, MutableList<Pair<Long, String>>>()
        for (i in 0 until events.length()) {
            val ev = events.optJSONObject(i) ?: continue
            val comp = ev.optJSONArray("competitions")?.optJSONObject(0) ?: continue
            val statusState = comp.optJSONObject("status")
                ?.optJSONObject("type")
                ?.optString("state")
                ?.lowercase()
                .orEmpty()
            if (statusState != "post") continue

            val competitors = comp.optJSONArray("competitors") ?: continue
            if (competitors.length() < 2) continue
            val c0 = competitors.optJSONObject(0) ?: continue
            val c1 = competitors.optJSONObject(1) ?: continue

            val id0 = c0.optString("id").ifBlank { c0.optJSONObject("team")?.optString("id").orEmpty() }
            val id1 = c1.optString("id").ifBlank { c1.optJSONObject("team")?.optString("id").orEmpty() }
            val score0 = c0.optString("score").trim().toIntOrNull()
            val score1 = c1.optString("score").trim().toIntOrNull()
            if (id0.isBlank() || id1.isBlank() || score0 == null || score1 == null) continue

            val epochMs = parseIsoMillis(ev.optString("date")) ?: 0L
            val res0 = when {
                score0 > score1 -> "V"
                score0 < score1 -> "D"
                else -> "E"
            }
            val res1 = when {
                score1 > score0 -> "V"
                score1 < score0 -> "D"
                else -> "E"
            }
            teamResults.getOrPut(id0) { mutableListOf() }.add(epochMs to res0)
            teamResults.getOrPut(id1) { mutableListOf() }.add(epochMs to res1)
        }

        return teamResults.mapValues { (_, list) ->
            list.sortedBy { it.first }
                .takeLast(5)
                .joinToString("") { it.second }
        }
    }

    suspend fun fetchMatches(
        leagueSlug: String,
        dateOption: DateFilterOption
    ): List<FootballMatch> = withContext(Dispatchers.IO) {
        val internationalCupSlugs = setOf(
            "fifa.intercontinental",
            "fifa.derby_americas",
            "fifa.cwc",
            "concacaf.champions",
            "concacaf.leagues.cup",
            "conmebol.libertadores",
            "conmebol.sudamericana",
            "uefa.champions",
            "uefa.europa",
            "uefa.europa.conf"
        )

        val allConfiguredSoccerSlugs = (SupportedLeagues.TOP_GLOBAL_SLUGS +
            SupportedLeagues.LEAGUES.map { it.slug }).distinct()

        val targetSlugs = when (leagueSlug) {
            "all" -> when (dateOption) {
                DateFilterOption.YESTERDAY, DateFilterOption.TODAY, DateFilterOption.TOMORROW ->
                    allConfiguredSoccerSlugs
                else -> SupportedLeagues.TOP_GLOBAL_SLUGS
            }
            "fifa.intercontinental", "fifa.derby_americas" ->
                listOf("fifa.intercontinental", "fifa.derby_americas", "fifa.cwc", "mex.1", "bra.1")
            else -> listOf(leagueSlug)
        }

        val dateParams: List<String> = buildQueryDateParams(leagueSlug, dateOption)

        coroutineScope {
            val matchesDeferred = targetSlugs.flatMap { slug ->
                val isIntlCup = slug in internationalCupSlugs
                val slugParams = when {
                    isIntlCup && dateOption == DateFilterOption.NEXT_DAYS -> {
                        val monthSet = listOf(espnYyyyMmOffset(0), espnYyyyMmOffset(1))
                        if (leagueSlug == "all") (monthSet + (0..7).map { espnYyyyMmDdOffset(it) }).distinct()
                        else (monthSet + (0..14).map { espnYyyyMmDdOffset(it) }).distinct()
                    }
                    dateOption == DateFilterOption.NEXT_DAYS && leagueSlug == "all" -> {
                        (0..7).map { espnYyyyMmDdOffset(it) }
                    }
                    else -> dateParams
                }
                slugParams.map { dateParam ->
                    async(Dispatchers.IO) {
                        runCatching {
                            fetchScoreboardForLeague(slug, dateParam)
                        }
                    }
                }
            }

            // Include ESPN's global "all" scoreboard for "all" and international club cups so cross-confederation fixtures never slip through
            val includeGlobalAll = leagueSlug == "all" || leagueSlug in internationalCupSlugs
            val globalDeferred = if (includeGlobalAll) {
                val globalParams = when {
                    dateOption == DateFilterOption.NEXT_DAYS ->
                        (0..14).map { espnYyyyMmDdOffset(it) }
                    else -> dateParams
                }
                globalParams.map { dateParam ->
                    async(Dispatchers.IO) {
                        runCatching { fetchScoreboardForLeague("all", dateParam) }
                    }
                }
            } else emptyList()

            val results = matchesDeferred.awaitAll()
            val globalResults = globalDeferred.awaitAll()
            val combinedResults = results + globalResults

            if (combinedResults.all { it.isFailure }) {
                val firstErr = combinedResults.firstNotNullOfOrNull { it.exceptionOrNull() }
                throw firstErr ?: IllegalStateException("No se pudo conectar con el servidor deportivo.")
            }

            // Specific league scoreboards first (richer league metadata), then global "all" matches
            val mergedRaw = (results.flatMap { it.getOrDefault(emptyList()) } +
                globalResults.flatMap { it.getOrDefault(emptyList()) })
                .distinctBy { it.id }

            val rawMatches = when (leagueSlug) {
                "fifa.intercontinental" -> mergedRaw.filter { match ->
                    match.leagueSlug == "fifa.intercontinental" ||
                        match.leagueSlug == "fifa.derby_americas" ||
                        match.leagueName.contains("intercontinental", ignoreCase = true) ||
                        match.leagueName.contains("derby of the americas", ignoreCase = true) ||
                        match.leagueName.contains("derbi de las am", ignoreCase = true) ||
                        match.stageLabel.contains("intercontinental", ignoreCase = true) ||
                        match.stageLabel.contains("derbi de las am", ignoreCase = true) ||
                        match.stageLabel.contains("challenger", ignoreCase = true) ||
                        (match.homeTeam.name.contains("toluca", true) && match.awayTeam.name.contains("palmeiras", true)) ||
                        (match.homeTeam.name.contains("palmeiras", true) && match.awayTeam.name.contains("toluca", true))
                }
                "fifa.derby_americas" -> {
                    val exact = mergedRaw.filter { match ->
                        match.leagueSlug == "fifa.derby_americas" ||
                            match.leagueName.contains("derby of the americas", ignoreCase = true) ||
                            match.leagueName.contains("derbi de las am", ignoreCase = true) ||
                            match.stageLabel.contains("derbi de las am", ignoreCase = true) ||
                            (match.homeTeam.name.contains("toluca", true) && match.awayTeam.name.contains("palmeiras", true)) ||
                            (match.homeTeam.name.contains("palmeiras", true) && match.awayTeam.name.contains("toluca", true))
                    }
                    exact.ifEmpty {
                        mergedRaw.filter { match ->
                            match.leagueSlug == "fifa.intercontinental" ||
                                match.leagueName.contains("intercontinental", ignoreCase = true)
                        }
                    }
                }
                in internationalCupSlugs -> mergedRaw.filter { match ->
                    matchMatchesInternationalSlug(match, leagueSlug)
                }
                else -> mergedRaw
            }

            // Strictly filter by local calendar day & status so off-season/default scoreboards never leak stale dates
            val allMatches = filterMatchesForDateOption(rawMatches, dateOption)

            // Usar tablas cacheadas primero y limitar consultas extra en paralelo para evitar HTTP 429 o saturación Wi-Fi
            val standingsSlugs = allMatches.map { it.leagueSlug }
                .filter { it.isNotBlank() && it != "all" && !it.startsWith("ext_") }
                .distinct()
            val cachedStandingsMap = standingsSlugs.associateWith { slug -> standingsCache[slug].orEmpty() }.toMutableMap()
            val missingStandingsSlugs = standingsSlugs.filter { cachedStandingsMap[it].isNullOrEmpty() }.take(6)
            if (missingStandingsSlugs.isNotEmpty()) {
                missingStandingsSlugs.map { slug ->
                    async(Dispatchers.IO) { slug to runCatching { fetchStandings(slug) }.getOrDefault(emptyList()) }
                }.awaitAll().forEach { (slug, rows) ->
                    if (rows.isNotEmpty()) cachedStandingsMap[slug] = rows
                }
            }
            val standingsMap = cachedStandingsMap

            // Enrich predictions with real league standings
            val enriched = allMatches.map { match ->
                val leagueTable = standingsMap[match.leagueSlug].orEmpty()
                val homeRow = leagueTable.find {
                    it.teamId == match.homeTeam.id || it.teamName.equals(match.homeTeam.name, true)
                }
                val awayRow = leagueTable.find {
                    it.teamId == match.awayTeam.id || it.teamName.equals(match.awayTeam.name, true)
                }
                val updatedPred = PoissonPredictionEngine.calculatePrediction(
                    homeTeam = match.homeTeam,
                    awayTeam = match.awayTeam,
                    homeStanding = homeRow,
                    awayStanding = awayRow,
                    status = match.status,
                    currentMinute = match.currentMinute,
                    liveStats = match.stats
                )
                match.copy(
                    homeStanding = homeRow,
                    awayStanding = awayRow,
                    prediction = updatedPred
                )
            }

            val sorted = sortMatchesForDateOption(enriched, dateOption)
            if (leagueSlug == "all" && dateOption == DateFilterOption.NEXT_DAYS && sorted.isNotEmpty()) {
                upcomingPoolCache = System.currentTimeMillis() to sorted
            }
            sorted
        }
    }

    /**
     * Carga rápida y dirigida únicamente para un subconjunto de ligas (Fase 1 arranque < 1 s,
     * Fase 2 ligas secundarias en segundo plano o auto-refresco solo de ligas con juegos en vivo).
     */
    suspend fun fetchMatchesForLeagueSlugs(
        slugs: List<String>,
        dateOption: DateFilterOption,
        fetchStandingsOnline: Boolean = false,
        includeGlobalAll: Boolean = false
    ): List<FootballMatch> = withContext(Dispatchers.IO) {
        val cleanSlugs = slugs.filter { it.isNotBlank() && it != "all" }.distinct()
        if (cleanSlugs.isEmpty() && !includeGlobalAll) return@withContext emptyList()
        val dateParams = buildQueryDateParams("all", dateOption)

        coroutineScope {
            val specificDeferred = cleanSlugs.flatMap { slug ->
                dateParams.map { dateParam ->
                    async(Dispatchers.IO) {
                        runCatching { fetchScoreboardForLeague(slug, dateParam) }
                    }
                }
            }
            val globalDeferred = if (includeGlobalAll) {
                dateParams.map { dateParam ->
                    async(Dispatchers.IO) {
                        runCatching { fetchScoreboardForLeague("all", dateParam) }
                    }
                }
            } else {
                emptyList()
            }

            val specificResults = specificDeferred.awaitAll()
            val globalResults = globalDeferred.awaitAll()
            val allResults = specificResults + globalResults

            if (allResults.isNotEmpty() && allResults.all { it.isFailure }) {
                val firstErr = allResults.firstNotNullOfOrNull { it.exceptionOrNull() }
                throw firstErr ?: IllegalStateException("No se pudo conectar con el servidor deportivo.")
            }

            // Priorizar metadatos específicos de cada liga sobre el scoreboard global "all"
            val mergedRaw = (specificResults.flatMap { it.getOrDefault(emptyList()) } +
                globalResults.flatMap { it.getOrDefault(emptyList()) })
                .distinctBy { it.id }
            val filtered = filterMatchesForDateOption(mergedRaw, dateOption)

            val activeSlugs = filtered.map { it.leagueSlug }.filter { it.isNotBlank() && it != "all" }.distinct()
            val standingsMap = if (fetchStandingsOnline) {
                activeSlugs.take(6).map { slug ->
                    async(Dispatchers.IO) { slug to runCatching { fetchStandings(slug) }.getOrDefault(emptyList()) }
                }.awaitAll().toMap()
            } else {
                activeSlugs.associateWith { slug -> standingsCache[slug].orEmpty() }
            }

            val enriched = filtered.map { match ->
                val leagueTable = standingsMap[match.leagueSlug].orEmpty()
                val homeRow = leagueTable.find {
                    it.teamId == match.homeTeam.id || it.teamName.equals(match.homeTeam.name, true)
                }
                val awayRow = leagueTable.find {
                    it.teamId == match.awayTeam.id || it.teamName.equals(match.awayTeam.name, true)
                }
                val updatedPred = PoissonPredictionEngine.calculatePrediction(
                    homeTeam = match.homeTeam,
                    awayTeam = match.awayTeam,
                    homeStanding = homeRow,
                    awayStanding = awayRow,
                    status = match.status,
                    currentMinute = match.currentMinute,
                    liveStats = match.stats
                )
                match.copy(
                    homeStanding = homeRow,
                    awayStanding = awayRow,
                    prediction = updatedPred
                )
            }
            sortMatchesForDateOption(enriched, dateOption)
        }
    }

    suspend fun fetchUpcomingPool14Days(forceRefresh: Boolean = false): List<FootballMatch> = withContext(Dispatchers.IO) {
        val cached = upcomingPoolCache
        val now = System.currentTimeMillis()
        if (!forceRefresh && cached != null && now - cached.first < 120_000L && cached.second.isNotEmpty()) {
            return@withContext cached.second
        }
        val fetched = runCatching { fetchMatches("all", DateFilterOption.NEXT_DAYS) }.getOrDefault(emptyList())
        if (fetched.isNotEmpty()) {
            upcomingPoolCache = System.currentTimeMillis() to fetched
        }
        fetched
    }

    suspend fun searchTeamsWorldwide(
        query: String,
        loadedMatches: List<FootballMatch> = emptyList()
    ): List<LeagueTeamOption> = withContext(Dispatchers.IO) {
        val normalizedQuery = normalizeText(query)
        if (normalizedQuery.length < 2) return@withContext emptyList()

        val found = linkedMapOf<String, LeagueTeamOption>()

        fun addTeamIfMatches(option: LeagueTeamOption) {
            if (option.teamId.isBlank()) return
            val hayName = normalizeText(option.name)
            val hayShort = normalizeText(option.shortName)
            if (normalizedQuery in hayName || normalizedQuery in hayShort) {
                val existing = found[option.teamId]
                if (existing == null) {
                    found[option.teamId] = option
                } else {
                    found[option.teamId] = existing.copy(
                        logoUrl = existing.logoUrl.ifBlank { option.logoUrl },
                        leagueSlug = existing.leagueSlug.ifBlank { option.leagueSlug },
                        rank = if (existing.rank > 0) existing.rank else option.rank
                    )
                }
            }
        }

        // 1. Check loaded matches & upcoming pool cache
        val matchPool = (loadedMatches + upcomingPoolCache?.second.orEmpty()).distinctBy { it.id }
        matchPool.forEach { m ->
            addTeamIfMatches(
                LeagueTeamOption(
                    teamId = m.homeTeam.id,
                    name = m.homeTeam.name,
                    shortName = m.homeTeam.shortName,
                    logoUrl = m.homeTeam.logoUrl,
                    rank = m.homeStanding?.rank ?: 0,
                    leagueSlug = m.leagueSlug
                )
            )
            addTeamIfMatches(
                LeagueTeamOption(
                    teamId = m.awayTeam.id,
                    name = m.awayTeam.name,
                    shortName = m.awayTeam.shortName,
                    logoUrl = m.awayTeam.logoUrl,
                    rank = m.awayStanding?.rank ?: 0,
                    leagueSlug = m.leagueSlug
                )
            )
        }

        // 2. Check cached standings
        standingsCache.forEach { (slug, rows) ->
            rows.forEach { r ->
                addTeamIfMatches(
                    LeagueTeamOption(
                        teamId = r.teamId,
                        name = r.teamName,
                        shortName = r.shortName,
                        logoUrl = r.logoUrl,
                        rank = r.rank,
                        leagueSlug = slug
                    )
                )
            }
        }

        // 3. Query ESPN public soccer team search API
        runCatching {
            val encoded = URLEncoder.encode(query.trim(), "UTF-8")
            val searchUrl = "https://site.web.api.espn.com/apis/common/v3/search?query=$encoded&limit=18&type=team&sport=soccer"
            val body = executeGet(searchUrl)
            if (!body.isNullOrBlank()) {
                val root = JSONObject(body)
                val items = root.optJSONArray("items") ?: JSONArray()
                for (i in 0 until items.length()) {
                    val item = items.optJSONObject(i) ?: continue
                    parseEspnSearchTeamItem(item)?.let { option ->
                        if (option.teamId.isNotBlank()) {
                            val existing = found[option.teamId]
                            if (existing == null) {
                                found[option.teamId] = option
                            } else {
                                found[option.teamId] = existing.copy(
                                    logoUrl = existing.logoUrl.ifBlank { option.logoUrl },
                                    leagueSlug = existing.leagueSlug.ifBlank { option.leagueSlug }
                                )
                            }
                        }
                    }
                }
                val resultsArr = root.optJSONArray("results") ?: JSONArray()
                for (i in 0 until resultsArr.length()) {
                    val block = resultsArr.optJSONObject(i) ?: continue
                    val contents = block.optJSONArray("contents") ?: continue
                    for (j in 0 until contents.length()) {
                        val item = contents.optJSONObject(j) ?: continue
                        parseEspnSearchTeamItem(item)?.let { option ->
                            if (option.teamId.isNotBlank()) {
                                val existing = found[option.teamId]
                                if (existing == null) {
                                    found[option.teamId] = option
                                } else {
                                    found[option.teamId] = existing.copy(
                                        logoUrl = existing.logoUrl.ifBlank { option.logoUrl },
                                        leagueSlug = existing.leagueSlug.ifBlank { option.leagueSlug }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Fallback: check core domestic standings if few results
        if (found.size < 3) {
            coroutineScope {
                val quickLeagues = listOf("mex.1", "bra.1", "esp.1", "eng.1", "ita.1", "ger.1", "fra.1", "arg.1", "usa.1")
                    .filter { it !in standingsCache.keys }
                quickLeagues.map { slug ->
                    async(Dispatchers.IO) {
                        slug to runCatching { fetchStandings(slug) }.getOrDefault(emptyList())
                    }
                }.awaitAll().forEach { (slug, rows) ->
                    rows.forEach { r ->
                        addTeamIfMatches(
                            LeagueTeamOption(
                                teamId = r.teamId,
                                name = r.teamName,
                                shortName = r.shortName,
                                logoUrl = r.logoUrl,
                                rank = r.rank,
                                leagueSlug = slug
                            )
                        )
                    }
                }
            }
        }

        found.values.sortedWith(
            compareByDescending<LeagueTeamOption> { normalizeText(it.shortName).startsWith(normalizedQuery) }
                .thenByDescending { normalizeText(it.name).startsWith(normalizedQuery) }
                .thenBy { it.shortName }
        ).take(15)
    }

    fun getCachedOverviewPlayers(): List<FeaturedPlayerSummary> =
        teamPlayersOverviewCache.values.flatMap { it.allPlayers }

    suspend fun searchPlayersForGlobalSearch(
        query: String,
        loadedMatches: List<FootballMatch> = emptyList(),
        matchedTeams: List<LeagueTeamOption> = emptyList(),
        maxResults: Int = 12
    ): List<FeaturedPlayerSummary> = withContext(Dispatchers.IO) {
        val normQ = normalizeText(query)
        if (normQ.length < 2) return@withContext emptyList()

        val matchdayTeamIds = buildSet {
            loadedMatches.forEach { m ->
                if (m.homeTeam.id.isNotBlank()) add(m.homeTeam.id)
                if (m.awayTeam.id.isNotBlank()) add(m.awayTeam.id)
            }
        }
        val teamMetaById = linkedMapOf<String, Triple<String, String, String>>() // teamId -> (shortName, abbr, leagueSlug)
        loadedMatches.forEach { m ->
            if (m.homeTeam.id.isNotBlank()) {
                teamMetaById.putIfAbsent(
                    m.homeTeam.id,
                    Triple(m.homeTeam.shortName.ifBlank { m.homeTeam.name }, m.homeTeam.abbreviation, m.leagueSlug)
                )
            }
            if (m.awayTeam.id.isNotBlank()) {
                teamMetaById.putIfAbsent(
                    m.awayTeam.id,
                    Triple(m.awayTeam.shortName.ifBlank { m.awayTeam.name }, m.awayTeam.abbreviation, m.leagueSlug)
                )
            }
        }
        matchedTeams.forEach { t ->
            if (t.teamId.isNotBlank()) {
                teamMetaById.putIfAbsent(
                    t.teamId,
                    Triple(t.shortName.ifBlank { t.name }, t.shortName.take(3).uppercase(), t.leagueSlug)
                )
            }
        }

        val candidates = linkedMapOf<String, FeaturedPlayerSummary>()

        fun richnessScore(p: FeaturedPlayerSummary): Int =
            (if (p.recentMatches.isNotEmpty()) 40 else 0) +
                (if (p.seasonAppearances > 0 || p.seasonGoals > 0 || p.seasonAssists > 0) 20 else 0) +
                (if (p.headshotUrl.isNotBlank()) 10 else 0) +
                (if (p.jersey.isNotBlank()) 5 else 0) +
                (if (p.teamId.isNotBlank()) 5 else 0)

        fun putCandidate(p: FeaturedPlayerSummary) {
            if (p.name.isBlank()) return
            val dedupeKey = if (p.id.isNotBlank() && !p.id.startsWith("ev_") && !p.id.startsWith("ln_")) {
                "id_${p.id}"
            } else {
                "nm_${normalizeText(p.name)}_${p.teamId.ifBlank { normalizeText(p.teamName) }}"
            }
            val existing = candidates[dedupeKey]
            if (existing == null || richnessScore(p) > richnessScore(existing)) {
                candidates[dedupeKey] = p
            }
        }

        fun matchesQuery(p: FeaturedPlayerSummary): Boolean {
            return normalizeText(p.name).contains(normQ) ||
                normalizeText(p.shortName).contains(normQ) ||
                normalizeText(p.teamName).contains(normQ) ||
                normalizeText(p.teamAbbr).contains(normQ) ||
                (p.jersey.isNotBlank() && p.jersey == normQ)
        }

        // 1. Instant rich players from cached overviews & loaded matches
        teamPlayersOverviewCache.values.forEach { ov ->
            ov.allPlayers.forEach { p -> if (matchesQuery(p)) putCandidate(p) }
        }
        loadedMatches.forEach { m ->
            (m.featuredPlayers + m.homePlayers + m.awayPlayers).forEach { p ->
                if (matchesQuery(p)) putCandidate(p)
            }
        }

        // 2. Cached team rosters (convert RosterPlayerSeed -> FeaturedPlayerSummary)
        teamRosterCache.entries.forEach { (cacheKey, seeds) ->
            val teamId = cacheKey.substringAfterLast('_', "")
            val meta = teamMetaById[teamId]
            val teamName = meta?.first.orEmpty()
            val teamAbbr = meta?.second.orEmpty()
            seeds.forEach { seed ->
                val summary = rosterSeedToFeaturedSummary(seed, teamId, teamName, teamAbbr)
                if (matchesQuery(summary)) putCandidate(summary)
            }
        }

        // 3. Parallel network lookup: (a) rosters for up to 2 matched teams in matchday/search, (b) ESPN athlete search
        coroutineScope {
            val rosterTargets = buildList {
                // Prioritize matched teams that are playing in the current matchday
                val inDayMatched = matchedTeams.filter { it.teamId in matchdayTeamIds }
                addAll(inDayMatched)
                addAll(matchedTeams.filter { it.teamId !in matchdayTeamIds })
            }.distinctBy { it.teamId }.take(2)

            val rosterJobs = rosterTargets.map { team ->
                async(Dispatchers.IO) {
                    val slug = team.leagueSlug.ifBlank {
                        teamMetaById[team.teamId]?.third.orEmpty().ifBlank { "all" }
                    }
                    val seeds = runCatching { fetchTeamSeasonRoster(slug, team.teamId) }.getOrDefault(emptyList())
                    val abbr = teamMetaById[team.teamId]?.second?.ifBlank { team.shortName.take(3).uppercase() }
                        ?: team.shortName.take(3).uppercase()
                    seeds.map { seed ->
                        rosterSeedToFeaturedSummary(
                            seed = seed,
                            teamId = team.teamId,
                            teamName = team.shortName.ifBlank { team.name },
                            teamAbbr = abbr
                        )
                    }
                }
            }

            val espnPlayerSearchJob = async(Dispatchers.IO) {
                runCatching {
                    val encoded = URLEncoder.encode(query.trim(), "UTF-8")
                    val searchUrl = "https://site.web.api.espn.com/apis/common/v3/search?query=$encoded&limit=12&type=player&sport=soccer"
                    val body = executeGet(searchUrl) ?: return@runCatching emptyList<FeaturedPlayerSummary>()
                    val root = JSONObject(body)
                    val parsed = mutableListOf<FeaturedPlayerSummary>()

                    val items = root.optJSONArray("items") ?: JSONArray()
                    for (i in 0 until items.length()) {
                        items.optJSONObject(i)?.let { obj ->
                            parseEspnSearchPlayerItem(obj, teamMetaById)?.let { parsed.add(it) }
                        }
                    }
                    val resultsArr = root.optJSONArray("results") ?: JSONArray()
                    for (i in 0 until resultsArr.length()) {
                        val block = resultsArr.optJSONObject(i) ?: continue
                        val contents = block.optJSONArray("contents") ?: continue
                        for (j in 0 until contents.length()) {
                            contents.optJSONObject(j)?.let { obj ->
                                parseEspnSearchPlayerItem(obj, teamMetaById)?.let { parsed.add(it) }
                            }
                        }
                    }
                    parsed
                }.getOrDefault(emptyList())
            }

            rosterJobs.awaitAll().flatten().forEach { p ->
                if (matchesQuery(p)) putCandidate(p)
            }
            espnPlayerSearchJob.await().forEach { p ->
                // Accept exact ESPN athlete search results even if team name didn't contain query
                putCandidate(p)
            }
        }

        // Deduplicate by normalized name + team so ESPN search items merge with cached roster items
        val mergedByName = linkedMapOf<String, FeaturedPlayerSummary>()
        candidates.values.forEach { p ->
            val key = "${normalizeText(p.name)}_${p.teamId.ifBlank { normalizeText(p.teamName) }}"
            val existing = mergedByName[key]
            if (existing == null || richnessScore(p) > richnessScore(existing)) {
                mergedByName[key] = if (existing != null) {
                    p.copy(
                        headshotUrl = p.headshotUrl.ifBlank { existing.headshotUrl },
                        jersey = p.jersey.ifBlank { existing.jersey },
                        teamId = p.teamId.ifBlank { existing.teamId },
                        teamName = p.teamName.ifBlank { existing.teamName },
                        teamAbbr = p.teamAbbr.ifBlank { existing.teamAbbr }
                    )
                } else p
            }
        }

        mergedByName.values
            .sortedWith(
                compareByDescending<FeaturedPlayerSummary> { it.teamId.isNotBlank() && it.teamId in matchdayTeamIds }
                    .thenByDescending { normalizeText(it.name).contains(normQ) }
                    .thenByDescending { normalizeText(it.name).startsWith(normQ) }
                    .thenByDescending { it.impactRankScore }
                    .thenByDescending { it.seasonGoals * 3 + it.seasonAssists * 2 + it.seasonAppearances }
                    .thenBy { it.name }
            )
            .take(maxResults)
    }

    suspend fun enrichPlayerForDetailCard(
        player: FeaturedPlayerSummary,
        leagueSlugHint: String = ""
    ): FeaturedPlayerSummary = withContext(Dispatchers.IO) {
        if (player.recentMatches.isNotEmpty() && player.seasonAppearances > 0) {
            return@withContext player
        }
        val teamId = player.teamId.takeIf { it.isNotBlank() } ?: return@withContext player
        val resolvedSlug = leagueSlugHint.takeIf { it.isNotBlank() && it != "all" }
            ?: standingsCache.entries.firstOrNull { (_, rows) -> rows.any { it.teamId == teamId } }?.key
            ?: resolveTeamDomesticLeagueSlug(teamId)
            ?: "all"

        val overview = runCatching {
            fetchTeamPlayersOverview(
                leagueSlug = resolvedSlug,
                team = LeagueTeamOption(
                    teamId = teamId,
                    name = player.teamName.ifBlank { "Equipo" },
                    shortName = player.teamName.ifBlank { "Equipo" },
                    logoUrl = "",
                    leagueSlug = resolvedSlug
                ),
                forceRefresh = false
            )
        }.getOrNull() ?: return@withContext player

        val normTarget = normalizeText(player.name)
        val matched = overview.allPlayers.firstOrNull { it.id.isNotBlank() && it.id == player.id }
            ?: overview.allPlayers.firstOrNull {
                normalizeText(it.name) == normTarget ||
                    normalizeText(it.shortName) == normTarget ||
                    (normTarget.length >= 4 && normalizeText(it.name).contains(normTarget))
            }
        matched?.copy(
            headshotUrl = matched.headshotUrl.ifBlank { player.headshotUrl },
            jersey = matched.jersey.ifBlank { player.jersey },
            teamName = matched.teamName.ifBlank { player.teamName },
            teamAbbr = matched.teamAbbr.ifBlank { player.teamAbbr }
        ) ?: player
    }

    private fun rosterSeedToFeaturedSummary(
        seed: RosterPlayerSeed,
        teamId: String,
        teamName: String,
        teamAbbr: String
    ): FeaturedPlayerSummary {
        val pos = translatePositionAbbr(seed.position)
        val avgMin = if (seed.seasonMinutes > 0 && seed.seasonAppearances > 0) {
            (seed.seasonMinutes / seed.seasonAppearances).coerceIn(1, 95)
        } else if (seed.seasonAppearances > 0) {
            if (pos == "POR") 90 else 72
        } else 0
        val derivedXg = seed.seasonXg.takeIf { it > 0.0 }
            ?: ((seed.seasonShotsOnTarget * 0.28 + (seed.seasonShots - seed.seasonShotsOnTarget).coerceAtLeast(0) * 0.06) * 100.0).roundToInt() / 100.0
        val zoneLabel = when (pos) {
            "POR", "GK" -> "Área Propia y Salida"
            "DEF" -> "Zaga Central / Banda"
            "MED" -> "Mediocampo y 3/4"
            "DEL" -> "Área Rival y Media Luna"
            else -> "Zona Mixta"
        }
        val rank = seed.seasonGoals * 3.0 + seed.seasonAssists * 2.2 +
            seed.seasonShotsOnTarget * 0.6 + seed.seasonSaves * 0.7 +
            seed.seasonAppearances * 0.2
        val badge = computePlayerHighlightTag(
            position = pos,
            currentStats = null,
            recentGoals = 0,
            recentAssists = 0,
            recentShotsOnTarget = 0,
            recentSaves = 0,
            seasonGoals = seed.seasonGoals,
            seasonAssists = seed.seasonAssists,
            seasonShotsOnTarget = seed.seasonShotsOnTarget,
            seasonSaves = seed.seasonSaves
        )
        return FeaturedPlayerSummary(
            id = seed.id,
            name = seed.name,
            shortName = seed.shortName.ifBlank { seed.name },
            jersey = seed.jersey,
            position = pos,
            headshotUrl = seed.headshotUrl,
            teamId = teamId,
            teamName = teamName,
            teamAbbr = teamAbbr.ifBlank { teamName.take(3).uppercase() },
            isHome = true,
            age = seed.age,
            seasonAppearances = seed.seasonAppearances,
            seasonGoals = seed.seasonGoals,
            seasonAssists = seed.seasonAssists,
            seasonShots = seed.seasonShots,
            seasonShotsOnTarget = seed.seasonShotsOnTarget,
            seasonFouls = seed.seasonFouls,
            seasonYellowCards = seed.seasonYellowCards,
            seasonRedCards = seed.seasonRedCards,
            seasonSaves = seed.seasonSaves,
            highlightTag = badge,
            impactRankScore = rank,
            avgMinutesPerGame = avgMin,
            seasonExpectedGoals = derivedXg,
            heatmapZoneLabel = zoneLabel
        )
    }

    private fun parseEspnSearchPlayerItem(
        obj: JSONObject,
        teamMetaById: Map<String, Triple<String, String, String>>
    ): FeaturedPlayerSummary? {
        val rawType = obj.optString("type").lowercase()
        if (rawType.isNotBlank() && rawType != "player" && rawType != "athlete") return null

        val name = obj.optString("displayName")
            .ifBlank { obj.optString("name") }
            .ifBlank { obj.optString("shortName") }
            .trim()
        if (name.isBlank()) return null

        val uid = obj.optString("uid")
        val idFromUid = uid.substringAfterLast("~a:", "").substringBefore("~")
        val id = obj.optString("id").ifBlank { idFromUid }.ifBlank { "espn_${normalizeText(name)}" }
        val shortName = obj.optString("shortName").ifBlank { name }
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
            val subtitle = obj.optString("subtitle").ifBlank { obj.optString("description") }
            // ESPN subtitles are often e.g. "Real Sociedad · Forward" or "Real Sociedad"
            teamName = subtitle.substringBefore("•").substringBefore("·").substringBefore("-").trim()
        }
        if (teamId.isNotBlank()) {
            teamMetaById[teamId]?.let { (metaName, metaAbbr, _) ->
                if (teamName.isBlank()) teamName = metaName
                if (teamAbbr.isBlank()) teamAbbr = metaAbbr
            }
        }
        if (teamAbbr.isBlank() && teamName.isNotBlank()) {
            teamAbbr = teamName.take(3).uppercase()
        }

        val posRaw = obj.optJSONObject("position")?.optString("abbreviation").orEmpty()
            .ifBlank { obj.optString("position") }
            .ifBlank {
                val sub = obj.optString("subtitle").ifBlank { obj.optString("description") }.lowercase()
                when {
                    "goalkeeper" in sub || "portero" in sub -> "GK"
                    "defender" in sub || "defensa" in sub -> "DF"
                    "midfielder" in sub || "mediocamp" in sub -> "MF"
                    "forward" in sub || "striker" in sub || "delanter" in sub -> "FW"
                    else -> ""
                }
            }
        val pos = translatePositionAbbr(posRaw)
        val zoneLabel = when (pos) {
            "POR", "GK" -> "Área Propia y Salida"
            "DEF" -> "Zaga Central / Banda"
            "MED" -> "Mediocampo y 3/4"
            "DEL" -> "Área Rival y Media Luna"
            else -> "Zona Mixta"
        }

        return FeaturedPlayerSummary(
            id = id,
            name = name,
            shortName = shortName,
            jersey = jersey,
            position = pos,
            headshotUrl = headshot,
            teamId = teamId,
            teamName = teamName,
            teamAbbr = teamAbbr,
            isHome = true,
            highlightTag = "Jugador ESPN",
            impactRankScore = 1.5,
            heatmapZoneLabel = zoneLabel
        )
    }

    suspend fun fetchTeamCalendarOverview(
        team: LeagueTeamOption,
        knownMatchesPool: List<FootballMatch> = emptyList()
    ): FavoriteTeamCalendarData = withContext(Dispatchers.IO) {
        if (team.teamId.isBlank()) {
            return@withContext FavoriteTeamCalendarData(
                team = team,
                errorMessage = "Club inválido."
            )
        }

        // Discover primary league slug from cache/matches/ESPN team endpoint if missing
        var resolvedSlug = team.leagueSlug.takeIf { it.isNotBlank() && it != "all" }
        if (resolvedSlug == null) {
            resolvedSlug = standingsCache.entries.firstOrNull { (_, rows) ->
                rows.any { it.teamId == team.teamId }
            }?.key
        }
        if (resolvedSlug == null) {
            resolvedSlug = knownMatchesPool.firstOrNull {
                (it.homeTeam.id == team.teamId || it.awayTeam.id == team.teamId) &&
                    it.leagueSlug.isNotBlank() && it.leagueSlug != "all" && !it.leagueSlug.startsWith("fifa.")
            }?.leagueSlug
        }
        if (resolvedSlug == null) {
            val teamBody = runCatching { executeGet("$BASE_SITE_URL/all/teams/${team.teamId}") }.getOrNull()
            if (!teamBody.isNullOrBlank()) {
                resolvedSlug = runCatching {
                    val tRoot = JSONObject(teamBody)
                    tRoot.optJSONObject("team")?.optString("defaultLeague")?.takeIf { it.isNotBlank() }
                        ?: tRoot.optJSONObject("team")?.optJSONObject("defaultLeague")?.optString("slug")?.takeIf { it.isNotBlank() }
                }.getOrNull()
            }
        }

        val candidateScheduleSlugs = listOfNotNull(
            resolvedSlug,
            "all",
            "fifa.intercontinental",
            "fifa.cwc",
            "concacaf.champions",
            "concacaf.leagues.cup",
            "conmebol.libertadores",
            "uefa.champions"
        ).distinct().take(6)

        val upcomingPool = if (knownMatchesPool.none {
                (it.homeTeam.id == team.teamId || it.awayTeam.id == team.teamId) && it.status != MatchStatus.POST
            }
        ) {
            (knownMatchesPool + fetchUpcomingPool14Days()).distinctBy { it.id }
        } else {
            (knownMatchesPool + upcomingPoolCache?.second.orEmpty()).distinctBy { it.id }
        }

        val completedMap = linkedMapOf<String, RecentTeamMatch>()
        val upcomingMap = linkedMapOf<String, TeamScheduledFixture>()
        val dedupDateKeySet = mutableSetOf<String>()

        coroutineScope {
            val scheduleBodies = candidateScheduleSlugs.map { slug ->
                async(Dispatchers.IO) {
                    slug to runCatching { executeGet("$BASE_SITE_URL/$slug/teams/${team.teamId}/schedule") }.getOrNull()
                }
            }.awaitAll()

            val nowMs = effectiveNowMillis()

            scheduleBodies.forEach { (slug, body) ->
                if (!body.isNullOrBlank()) {
                    val (compList, upList) = parseTeamScheduleFull(
                        body = body,
                        defaultLeagueSlug = slug,
                        team = team
                    )
                    compList.forEach { rm ->
                        if (rm.eventId.isNotBlank()) {
                            completedMap.putIfAbsent(rm.eventId, rm)
                        }
                    }
                    upList.forEach { fx ->
                        if (fx.isLive || fx.dateEpochMs >= nowMs - 3 * 3_600_000L) {
                            val existing = upcomingMap[fx.eventId]
                            if (existing == null || (existing.leagueSlug == "all" && fx.leagueSlug != "all")) {
                                upcomingMap[fx.eventId] = fx
                            }
                        }
                    }
                }
            }
        }

        // Supplement upcoming matches with global 14-day scoreboard pool (guarantees international fixtures like Dec 9 Toluca vs Palmeiras)
        upcomingPool.filter { m ->
            (m.homeTeam.id == team.teamId || m.awayTeam.id == team.teamId) && m.status != MatchStatus.POST
        }.forEach { m ->
            val isHome = m.homeTeam.id == team.teamId
            val scoreDisp = if (m.status == MatchStatus.LIVE) {
                "${m.homeTeam.score ?: 0} - ${m.awayTeam.score ?: 0}"
            } else ""
            val fx = TeamScheduledFixture(
                eventId = m.id,
                leagueSlug = m.leagueSlug,
                leagueName = m.leagueName,
                dateIso = m.dateIso,
                dateEpochMs = m.dateEpochMs.takeIf { it > 0L } ?: parseIsoMillis(m.dateIso) ?: 0L,
                localDateDisplay = m.localDateDisplay,
                localTimeDisplay = m.localTimeDisplay,
                homeTeamId = m.homeTeam.id,
                homeTeamName = m.homeTeam.shortName,
                homeTeamLogo = m.homeTeam.logoUrl,
                awayTeamId = m.awayTeam.id,
                awayTeamName = m.awayTeam.shortName,
                awayTeamLogo = m.awayTeam.logoUrl,
                isHome = isHome,
                isLive = m.status == MatchStatus.LIVE,
                liveScoreDisplay = scoreDisp,
                stageLabel = m.stageLabel,
                matchRef = m
            )
            val existing = upcomingMap[m.id]
            upcomingMap[m.id] = if (existing != null) existing.copy(matchRef = m, leagueName = m.leagueName, stageLabel = m.stageLabel.ifBlank { existing.stageLabel }) else fx
        }

        val sortedCompleted = completedMap.values
            .distinctBy { "${it.dateDisplay}_${normalizeText(it.opponentName)}" }
            .sortedByDescending { it.dateIso }
            .take(5)

        val streakDisplay = if (sortedCompleted.isNotEmpty()) {
            sortedCompleted.reversed().joinToString("-") { it.resultLetter }
        } else ""

        val avgGf = if (sortedCompleted.isNotEmpty()) {
            ((sortedCompleted.sumOf { it.teamGoals }.toDouble() / sortedCompleted.size) * 100).roundToInt() / 100.0
        } else 0.0
        val avgGa = if (sortedCompleted.isNotEmpty()) {
            ((sortedCompleted.sumOf { it.opponentGoals }.toDouble() / sortedCompleted.size) * 100).roundToInt() / 100.0
        } else 0.0

        val sortedUpcoming = upcomingMap.values
            .sortedWith(compareBy<TeamScheduledFixture> { if (it.isLive) 0 else 1 }.thenBy { it.dateEpochMs })
            .filter { fx ->
                val dayKey = if (fx.dateEpochMs > 0L) LocalDateWindowHelper.localDayKey(fx.dateEpochMs) else fx.localDateDisplay
                val pairKey = "${dayKey}_${listOf(fx.homeTeamId, fx.awayTeamId).sorted().joinToString("_")}"
                dedupDateKeySet.add(pairKey)
            }
            .take(5)

        FavoriteTeamCalendarData(
            team = if (resolvedSlug != null && team.leagueSlug.isBlank()) team.copy(leagueSlug = resolvedSlug) else team,
            upcomingMatches = sortedUpcoming,
            recentMatches = sortedCompleted,
            streakDisplay = streakDisplay,
            avgGoalsFor = avgGf,
            avgGoalsAgainst = avgGa,
            isLoading = false,
            errorMessage = null
        )
    }

    private fun matchMatchesInternationalSlug(match: FootballMatch, targetSlug: String): Boolean {
        if (match.leagueSlug == targetSlug) return true
        val lName = match.leagueName.lowercase(Locale.US)
        val stage = match.stageLabel.lowercase(Locale.US)
        return when (targetSlug) {
            "fifa.cwc" -> "club world" in lName || "mundial de clubes" in lName
            "concacaf.champions" -> ("concacaf" in lName && "champion" in lName) || "concachampions" in lName
            "concacaf.leagues.cup" -> "leagues cup" in lName
            "conmebol.libertadores" -> "libertadores" in lName
            "conmebol.sudamericana" -> "sudamericana" in lName
            "uefa.champions" -> "champions league" in lName && "concacaf" !in lName && "afc" !in lName
            "uefa.europa" -> "europa league" in lName
            "uefa.europa.conf" -> "conference league" in lName
            else -> "intercontinental" in lName || "intercontinental" in stage
        }
    }

    private fun parseEspnSearchTeamItem(item: JSONObject): LeagueTeamOption? {
        val uid = item.optString("uid")
        val rawId = item.optString("id").ifBlank {
            uid.substringAfter("~t:", "").takeIf { it.isNotBlank() }.orEmpty()
        }
        val teamId = rawId.trim()
        if (teamId.isBlank()) return null

        val name = item.optString("displayName")
            .ifBlank { item.optString("name") }
            .ifBlank { item.optString("title") }
            .trim()
        if (name.isBlank()) return null

        val shortName = item.optString("shortDisplayName")
            .ifBlank { item.optString("abbreviation") }
            .ifBlank { name }
        val logo = item.optJSONArray("logos")?.optJSONObject(0)?.optString("href").orEmpty()
            .ifBlank { item.optString("image").takeIf { it.startsWith("http") }.orEmpty() }
            .ifBlank { "https://a.espncdn.com/i/teamlogos/soccer/500/$teamId.png" }

        val defaultLeague = item.optJSONObject("defaultLeague")?.optString("slug").orEmpty()
            .ifBlank {
                val linkHref = item.optJSONArray("links")?.optJSONObject(0)?.optString("href").orEmpty()
                Regex("/soccer/team/_/id/\\d+/([^/]+)").find(linkHref)?.groupValues?.getOrNull(1).orEmpty()
            }

        return LeagueTeamOption(
            teamId = teamId,
            name = name,
            shortName = shortName,
            logoUrl = logo,
            rank = 0,
            leagueSlug = defaultLeague
        )
    }

    private fun normalizeText(input: String): String {
        val decomposed = Normalizer.normalize(input.trim().lowercase(Locale.getDefault()), Normalizer.Form.NFD)
        return decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
    }

    private fun parseTeamScheduleFull(
        body: String,
        defaultLeagueSlug: String,
        team: LeagueTeamOption
    ): Pair<List<RecentTeamMatch>, List<TeamScheduledFixture>> {
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return emptyList<RecentTeamMatch>() to emptyList()
        val events = root.optJSONArray("events") ?: return emptyList<RecentTeamMatch>() to emptyList()
        val completed = mutableListOf<RecentTeamMatch>()
        val upcoming = mutableListOf<TeamScheduledFixture>()

        for (i in 0 until events.length()) {
            val ev = events.optJSONObject(i) ?: continue
            val evId = ev.optString("id").takeIf { it.isNotBlank() } ?: continue
            val comp = ev.optJSONArray("competitions")?.optJSONObject(0) ?: continue
            val statusState = comp.optJSONObject("status")?.optJSONObject("type")?.optString("state").orEmpty().lowercase()
            val competitors = comp.optJSONArray("competitors") ?: continue
            if (competitors.length() < 2) continue

            var myComp: JSONObject? = null
            var oppComp: JSONObject? = null
            var homeComp: JSONObject? = null
            var awayComp: JSONObject? = null
            for (j in 0 until competitors.length()) {
                val c = competitors.optJSONObject(j) ?: continue
                if (c.optString("homeAway") == "home") homeComp = c else awayComp = c
                val cTeamId = c.optJSONObject("team")?.optString("id").orEmpty().ifBlank { c.optString("id") }
                if (cTeamId == team.teamId) {
                    myComp = c
                } else {
                    oppComp = c
                }
            }
            if (myComp == null || oppComp == null) continue
            if (homeComp == null || awayComp == null) {
                homeComp = competitors.optJSONObject(0)
                awayComp = competitors.optJSONObject(1)
            }
            if (homeComp == null || awayComp == null) continue

            val dateIso = ev.optString("date")
            val dateEpochMs = parseIsoMillis(dateIso) ?: 0L
            val (localTime, localDate) = formatIsoToLocal(dateIso, dateEpochMs)
            val evLeagueSlug = ev.optJSONObject("league")?.optString("slug")?.takeIf { it.isNotBlank() }
            val effectiveDefaultSlug = evLeagueSlug ?: "all"
            val (rawResolvedSlug, resolvedLeagueName) = resolveEventLeague(
                ev = ev,
                comp = comp,
                defaultSlug = effectiveDefaultSlug,
                defaultName = ev.optJSONObject("league")?.optString("name").orEmpty()
                    .ifBlank { ev.optJSONObject("seasonType")?.optString("name").orEmpty() }
                    .ifBlank { SupportedLeagues.bySlug(evLeagueSlug ?: defaultLeagueSlug).name }
            )
            val resolvedSlug = if (rawResolvedSlug == "all") defaultLeagueSlug else rawResolvedSlug
            val finalLeagueName = resolvedLeagueName.takeIf {
                it.isNotBlank() && !it.equals("Todas las Ligas", true) && !it.equals("ALL", true)
            } ?: ev.optJSONObject("seasonType")?.optString("name").orEmpty().ifBlank {
                SupportedLeagues.bySlug(resolvedSlug).name
            }

            if (statusState == "post") {
                val myScore = extractCompetitorScore(myComp) ?: continue
                val oppScore = extractCompetitorScore(oppComp) ?: continue
                val isHome = myComp.optString("homeAway") == "home"
                val oppTeamObj = oppComp.optJSONObject("team")
                val oppName = oppTeamObj?.optString("shortDisplayName").orEmpty()
                    .ifBlank { oppTeamObj?.optString("displayName").orEmpty() }
                    .ifBlank { "Rival" }
                val oppLogo = oppTeamObj?.optJSONArray("logos")?.optJSONObject(0)?.optString("href").orEmpty()
                    .ifBlank { oppTeamObj?.optString("logo").orEmpty() }
                val resLetter = when {
                    myScore > oppScore -> "G"
                    myScore == oppScore -> "E"
                    else -> "P"
                }
                completed.add(
                    RecentTeamMatch(
                        eventId = evId,
                        dateDisplay = localDate,
                        opponentName = oppName,
                        opponentLogo = oppLogo,
                        isHome = isHome,
                        teamGoals = myScore,
                        opponentGoals = oppScore,
                        resultLetter = resLetter,
                        competitionName = finalLeagueName,
                        dateIso = dateIso
                    )
                )
            } else {
                val isLive = statusState == "in"
                val hSummary = parseCompetitor(homeComp, isLive)
                val aSummary = parseCompetitor(awayComp, isLive)
                val (stageLabel, _) = extractKnockoutStage(ev = ev, comp = comp, header = null)
                upcoming.add(
                    TeamScheduledFixture(
                        eventId = evId,
                        leagueSlug = resolvedSlug,
                        leagueName = finalLeagueName,
                        dateIso = dateIso,
                        dateEpochMs = dateEpochMs,
                        localDateDisplay = localDate,
                        localTimeDisplay = localTime,
                        homeTeamId = hSummary.id,
                        homeTeamName = hSummary.shortName,
                        homeTeamLogo = hSummary.logoUrl,
                        awayTeamId = aSummary.id,
                        awayTeamName = aSummary.shortName,
                        awayTeamLogo = aSummary.logoUrl,
                        isHome = myComp.optString("homeAway") == "home",
                        isLive = isLive,
                        liveScoreDisplay = if (isLive) "${hSummary.score ?: 0} - ${aSummary.score ?: 0}" else "",
                        stageLabel = stageLabel
                    )
                )
            }
        }
        return completed to upcoming
    }

    suspend fun fetchWatchedScoreboardsToday(favoriteLeagueSlugs: Set<String>): List<FootballMatch> = withContext(Dispatchers.IO) {
        coroutineScope {
            val slugs = (listOf("all") + favoriteLeagueSlugs.filter { it.isNotBlank() && it != "all" }.take(6)).distinct()
            val results = slugs.map { slug ->
                async(Dispatchers.IO) {
                    runCatching { fetchScoreboardForLeague(slug, null) }.getOrDefault(emptyList())
                }
            }.awaitAll()
            results.flatten().distinctBy { it.id }
        }
    }

    suspend fun fetchLiveMatchSummary(
        leagueSlug: String,
        eventId: String,
        existing: FootballMatch
    ): FootballMatch? = withContext(Dispatchers.IO) {
        val effectiveSlug = leagueSlug.takeIf { it.isNotBlank() && it != "all" }
            ?: existing.leagueSlug.takeIf { it.isNotBlank() && it != "all" }
            ?: "all"
        val url = "$BASE_SITE_URL/$effectiveSlug/summary?event=$eventId"
        val body = executeGet(url, forceNetwork = true)
            ?: if (effectiveSlug != "all") executeGet("$BASE_SITE_URL/all/summary?event=$eventId", forceNetwork = true) else null
        if (body.isNullOrBlank()) return@withContext null

        val cachedStandings = listOfNotNull(existing.homeStanding, existing.awayStanding)
        val parsed = parseMatchSummary(body, effectiveSlug, eventId, cachedStandings) ?: return@withContext null
        if (parsed.status == MatchStatus.POST) {
            completedSummaryCache[eventId] = body
        }

        val homeStanding = parsed.homeStanding ?: existing.homeStanding
        val awayStanding = parsed.awayStanding ?: existing.awayStanding
        val updatedPred = PoissonPredictionEngine.calculatePrediction(
            homeTeam = parsed.homeTeam,
            awayTeam = parsed.awayTeam,
            homeStanding = homeStanding,
            awayStanding = awayStanding,
            status = parsed.status,
            currentMinute = parsed.currentMinute,
            liveStats = parsed.stats.ifEmpty { existing.stats },
            homeRecentForm = existing.homeRecentForm,
            awayRecentForm = existing.awayRecentForm
        )
        parsed.copy(
            stats = parsed.stats.ifEmpty { existing.stats },
            events = parsed.events.ifEmpty { existing.events },
            homeLineup = parsed.homeLineup ?: existing.homeLineup,
            awayLineup = parsed.awayLineup ?: existing.awayLineup,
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
            broadcastChannels = parsed.broadcastChannels.ifEmpty { existing.broadcastChannels },
            penaltyShootout = parsed.penaltyShootout ?: existing.penaltyShootout
        )
    }

    suspend fun fetchMatchDetail(
        leagueSlug: String,
        eventId: String,
        forceRefresh: Boolean = false
    ): FootballMatch? = withContext(Dispatchers.IO) {
        val standings = runCatching { fetchStandings(leagueSlug) }.getOrDefault(emptyList())
        val url = "$BASE_SITE_URL/$leagueSlug/summary?event=$eventId"
        val body = executeGet(url, forceNetwork = true)
            ?: if (leagueSlug != "all") executeGet("$BASE_SITE_URL/all/summary?event=$eventId", forceNetwork = true) else null
        if (body.isNullOrBlank()) return@withContext null
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return@withContext null
        val parsed = parseMatchSummary(body, leagueSlug, eventId, standings) ?: return@withContext null

        val effectiveSlug = parsed.leagueSlug.takeIf { it != "all" } ?: leagueSlug
        if (parsed.status == MatchStatus.POST) {
            completedSummaryCache[eventId] = body
        }

        // Fetch previous match goals/history and player stats + previous-match player logs concurrently
        coroutineScope {
            val homeFormDef = async(Dispatchers.IO) {
                runCatching {
                    fetchTeamRecentForm(effectiveSlug, parsed.homeTeam.id, parsed.homeTeam.shortName, parsed.id)
                }.getOrNull()
            }
            val awayFormDef = async(Dispatchers.IO) {
                runCatching {
                    fetchTeamRecentForm(effectiveSlug, parsed.awayTeam.id, parsed.awayTeam.shortName, parsed.id)
                }.getOrNull()
            }
            val homeForm = homeFormDef.await()
            val awayForm = awayFormDef.await()

            val currentRostersArr = root.optJSONArray("rosters")
            val summaryLeadersArr = root.optJSONArray("leaders")
            val headerCompObj = root.optJSONObject("header")?.optJSONArray("competitions")?.optJSONObject(0)
            val homeCompLeadersArr = extractCompetitorLeadersArray(headerCompObj, parsed.homeTeam.id)
            val awayCompLeadersArr = extractCompetitorLeadersArray(headerCompObj, parsed.awayTeam.id)
            val homeInjKey = "${effectiveSlug}_${parsed.homeTeam.id}"
            val awayInjKey = "${effectiveSlug}_${parsed.awayTeam.id}"
            val refreshInjuriesFromNetwork = forceRefresh || parsed.status == MatchStatus.PRE
            val homeInjDef = async(Dispatchers.IO) {
                val extraJson = if (!refreshInjuriesFromNetwork) {
                    teamInjuriesCache[homeInjKey]
                } else null
                val resolvedExtra = extraJson ?: runCatching {
                    executeGet("$BASE_SITE_URL/$effectiveSlug/teams/${parsed.homeTeam.id}?enable=injuries", forceNetwork = refreshInjuriesFromNetwork)
                }.getOrNull()?.also { teamInjuriesCache[homeInjKey] = it }
                parseTeamInjuries(
                    root = root,
                    teamId = parsed.homeTeam.id,
                    teamName = parsed.homeTeam.shortName,
                    isHome = true,
                    teamExtraJson = resolvedExtra
                )
            }
            val awayInjDef = async(Dispatchers.IO) {
                val extraJson = if (!refreshInjuriesFromNetwork) {
                    teamInjuriesCache[awayInjKey]
                } else null
                val resolvedExtra = extraJson ?: runCatching {
                    executeGet("$BASE_SITE_URL/$effectiveSlug/teams/${parsed.awayTeam.id}?enable=injuries", forceNetwork = refreshInjuriesFromNetwork)
                }.getOrNull()?.also { teamInjuriesCache[awayInjKey] = it }
                parseTeamInjuries(
                    root = root,
                    teamId = parsed.awayTeam.id,
                    teamName = parsed.awayTeam.shortName,
                    isHome = false,
                    teamExtraJson = resolvedExtra
                )
            }
            val homePlayersDef = async(Dispatchers.IO) {
                runCatching {
                    buildTeamPlayersForMatch(
                        leagueSlug = effectiveSlug,
                        team = parsed.homeTeam,
                        isHome = true,
                        currentMatchRosters = currentRostersArr,
                        currentMatchId = parsed.id,
                        currentMatchDate = parsed.localDateDisplay,
                        opponentShortName = parsed.awayTeam.shortName,
                        matchScoreDisplay = if (parsed.status != MatchStatus.PRE) {
                            "${parsed.homeTeam.score ?: 0} - ${parsed.awayTeam.score ?: 0}"
                        } else "",
                        recentMatches = homeForm?.matches.orEmpty(),
                        injuries = homeInjDef.await(),
                        matchEvents = parsed.events,
                        summaryLeaders = summaryLeadersArr,
                        competitorLeaders = homeCompLeadersArr
                    )
                }.getOrDefault(emptyList())
            }
            val awayPlayersDef = async(Dispatchers.IO) {
                runCatching {
                    buildTeamPlayersForMatch(
                        leagueSlug = effectiveSlug,
                        team = parsed.awayTeam,
                        isHome = false,
                        currentMatchRosters = currentRostersArr,
                        currentMatchId = parsed.id,
                        currentMatchDate = parsed.localDateDisplay,
                        opponentShortName = parsed.homeTeam.shortName,
                        matchScoreDisplay = if (parsed.status != MatchStatus.PRE) {
                            "${parsed.awayTeam.score ?: 0} - ${parsed.homeTeam.score ?: 0}"
                        } else "",
                        recentMatches = awayForm?.matches.orEmpty(),
                        injuries = awayInjDef.await(),
                        matchEvents = parsed.events,
                        summaryLeaders = summaryLeadersArr,
                        competitorLeaders = awayCompLeadersArr
                    )
                }.getOrDefault(emptyList())
            }

            val homeInjuries = homeInjDef.await()
            val awayInjuries = awayInjDef.await()
            val headToHead = parseHeadToHead(
                root = root,
                currentEventId = parsed.id,
                homeTeam = parsed.homeTeam,
                awayTeam = parsed.awayTeam,
                homeForm = homeForm,
                awayForm = awayForm
            )

            val homePlayers = homePlayersDef.await()
            val awayPlayers = awayPlayersDef.await()
            val enrichedHomeFormDef = async(Dispatchers.IO) {
                enrichFormWithBoxscoreStats(effectiveSlug, parsed.homeTeam.id, homeForm)
            }
            val enrichedAwayFormDef = async(Dispatchers.IO) {
                enrichFormWithBoxscoreStats(effectiveSlug, parsed.awayTeam.id, awayForm)
            }
            val domesticHomeStandingDef = async(Dispatchers.IO) {
                if (parsed.homeStanding != null && parsed.homeStanding.played >= 3) {
                    parsed.homeStanding
                } else {
                    resolveTeamDomesticStanding(parsed.homeTeam.id, parsed.homeTeam.name) ?: parsed.homeStanding
                }
            }
            val domesticAwayStandingDef = async(Dispatchers.IO) {
                if (parsed.awayStanding != null && parsed.awayStanding.played >= 3) {
                    parsed.awayStanding
                } else {
                    resolveTeamDomesticStanding(parsed.awayTeam.id, parsed.awayTeam.name) ?: parsed.awayStanding
                }
            }
            val enrichedHomeForm = enrichedHomeFormDef.await() ?: homeForm
            val enrichedAwayForm = enrichedAwayFormDef.await() ?: awayForm
            val resolvedHomeStanding = domesticHomeStandingDef.await()
            val resolvedAwayStanding = domesticAwayStandingDef.await()
            val enrichedH2h = headToHead ?: parseHeadToHead(
                root = root,
                currentEventId = parsed.id,
                homeTeam = parsed.homeTeam,
                awayTeam = parsed.awayTeam,
                homeForm = enrichedHomeForm,
                awayForm = enrichedAwayForm
            )
            val featured = selectFeaturedPlayers(homePlayers + awayPlayers, maxCount = 6)
            val calibratedPrediction = PoissonPredictionEngine.calculatePrediction(
                homeTeam = parsed.homeTeam,
                awayTeam = parsed.awayTeam,
                homeStanding = resolvedHomeStanding,
                awayStanding = resolvedAwayStanding,
                status = parsed.status,
                currentMinute = parsed.currentMinute,
                liveStats = parsed.stats,
                homeRecentForm = enrichedHomeForm,
                awayRecentForm = enrichedAwayForm
            )

            parsed.copy(
                homeStanding = resolvedHomeStanding,
                awayStanding = resolvedAwayStanding,
                prediction = calibratedPrediction,
                homeRecentForm = enrichedHomeForm,
                awayRecentForm = enrichedAwayForm,
                homePlayers = homePlayers,
                awayPlayers = awayPlayers,
                featuredPlayers = featured,
                headToHead = enrichedH2h,
                homeInjuries = homeInjuries,
                awayInjuries = awayInjuries
            )
        }
    }

    suspend fun fetchMatchOutcomeForEvaluation(
        leagueSlug: String,
        eventId: String
    ): Triple<MatchStatus, Int?, Int?>? = withContext(Dispatchers.IO) {
        val body = fetchSummaryBodyCached(leagueSlug, eventId) ?: return@withContext null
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
        var homeScore: Int? = null
        var awayScore: Int? = null
        for (i in 0 until competitors.length()) {
            val c = competitors.optJSONObject(i) ?: continue
            val score = extractCompetitorScore(c)
            if (c.optString("homeAway") == "home") homeScore = score else awayScore = score
        }
        Triple(status, homeScore, awayScore)
    }

    suspend fun fetchLeagueTeams(leagueSlug: String): List<LeagueTeamOption> = withContext(Dispatchers.IO) {
        val standings = runCatching { fetchStandings(leagueSlug) }.getOrDefault(emptyList())
        if (standings.isNotEmpty()) {
            return@withContext standings.map { row ->
                LeagueTeamOption(
                    teamId = row.teamId,
                    name = row.teamName,
                    shortName = row.shortName,
                    logoUrl = row.logoUrl,
                    rank = row.rank,
                    leagueSlug = leagueSlug
                )
            }
        }
        val matches = runCatching { fetchScoreboardForLeague(leagueSlug, espnYyyyMmDdOffset(0)) }.getOrDefault(emptyList())
        val map = linkedMapOf<String, LeagueTeamOption>()
        matches.forEach { m ->
            if (m.homeTeam.id.isNotBlank()) {
                map.putIfAbsent(
                    m.homeTeam.id,
                    LeagueTeamOption(
                        teamId = m.homeTeam.id,
                        name = m.homeTeam.name,
                        shortName = m.homeTeam.shortName,
                        logoUrl = m.homeTeam.logoUrl,
                        rank = 0,
                        leagueSlug = leagueSlug
                    )
                )
            }
            if (m.awayTeam.id.isNotBlank()) {
                map.putIfAbsent(
                    m.awayTeam.id,
                    LeagueTeamOption(
                        teamId = m.awayTeam.id,
                        name = m.awayTeam.name,
                        shortName = m.awayTeam.shortName,
                        logoUrl = m.awayTeam.logoUrl,
                        rank = 0,
                        leagueSlug = leagueSlug
                    )
                )
            }
        }

        if (map.isEmpty()) {
            val teamsBody = executeGet("$BASE_SITE_URL/$leagueSlug/teams?limit=60")
            if (!teamsBody.isNullOrBlank()) {
                runCatching {
                    val root = JSONObject(teamsBody)
                    val teamsArr = root.optJSONArray("sports")
                        ?.optJSONObject(0)
                        ?.optJSONArray("leagues")
                        ?.optJSONObject(0)
                        ?.optJSONArray("teams")
                    if (teamsArr != null) {
                        for (i in 0 until teamsArr.length()) {
                            val t = teamsArr.optJSONObject(i)?.optJSONObject("team") ?: continue
                            val tId = t.optString("id").takeIf { it.isNotBlank() } ?: continue
                            val name = t.optString("displayName")
                            val shortName = t.optString("shortDisplayName").ifBlank { name }
                            val logo = t.optJSONArray("logos")?.optJSONObject(0)?.optString("href").orEmpty()
                            map.putIfAbsent(
                                tId,
                                LeagueTeamOption(
                                    teamId = tId,
                                    name = name,
                                    shortName = shortName,
                                    logoUrl = logo,
                                    rank = 0,
                                    leagueSlug = leagueSlug
                                )
                            )
                        }
                    }
                }
            }
        }
        map.values.sortedBy { it.shortName }
    }

    suspend fun fetchTeamPlayersOverview(
        leagueSlug: String,
        team: LeagueTeamOption,
        forceRefresh: Boolean = false
    ): TeamPlayersOverview = withContext(Dispatchers.IO) {
        val cacheKey = "${leagueSlug}_${team.teamId}"
        if (!forceRefresh) {
            teamPlayersOverviewCache[cacheKey]?.let { cached ->
                if (cached.allPlayers.isNotEmpty()) return@withContext cached
            }
        }

        val formSummary = runCatching {
            fetchTeamRecentForm(leagueSlug, team.teamId, team.shortName)
        }.getOrNull()

        val teamSummary = TeamSummary(
            id = team.teamId,
            name = team.name,
            shortName = team.shortName,
            abbreviation = team.shortName.take(3).uppercase(),
            logoUrl = team.logoUrl,
            colorHex = "00E676"
        )

        val injJson = teamInjuriesCache[cacheKey] ?: runCatching {
            executeGet("$BASE_SITE_URL/$leagueSlug/teams/${team.teamId}?enable=injuries")
        }.getOrNull()?.also { teamInjuriesCache[cacheKey] = it }
        val teamInjuries = parseTeamInjuries(
            root = JSONObject(),
            teamId = team.teamId,
            teamName = team.shortName,
            isHome = true,
            teamExtraJson = injJson
        )

        val players = buildTeamPlayersForMatch(
            leagueSlug = leagueSlug,
            team = teamSummary,
            isHome = true,
            currentMatchRosters = null,
            currentMatchId = "",
            currentMatchDate = "",
            opponentShortName = "",
            matchScoreDisplay = "",
            recentMatches = formSummary?.matches.orEmpty(),
            injuries = teamInjuries,
            matchEvents = emptyList()
        )
        val featured = selectFeaturedPlayers(players, maxCount = 6)
        val overview = TeamPlayersOverview(
            team = team,
            featuredPlayers = featured,
            allPlayers = players
        )
        if (players.isNotEmpty()) {
            teamPlayersOverviewCache[cacheKey] = overview
        }
        overview
    }

    private fun resolveTeamDomesticLeagueSlug(teamId: String): String? {
        if (teamId.isBlank()) return null
        teamDomesticLeagueCache[teamId]?.let { cached ->
            return cached.takeIf { it.isNotBlank() && it != "all" }
        }
        val body = runCatching { executeGet("$BASE_SITE_URL/all/teams/$teamId") }.getOrNull() ?: return null
        val slug = runCatching {
            val root = JSONObject(body)
            val teamObj = root.optJSONObject("team")
            val fromDefaultObj = teamObj?.optJSONObject("defaultLeague")?.optString("slug")?.takeIf { it.isNotBlank() }
            val fromDefaultStr = teamObj?.optString("defaultLeague")?.takeIf { it.isNotBlank() && !it.startsWith("{") }
            val fromLeaguesArr = teamObj?.optJSONArray("leagues")?.optJSONObject(0)?.optString("slug")?.takeIf { it.isNotBlank() }
            (fromDefaultObj ?: fromDefaultStr ?: fromLeaguesArr)?.takeIf { it != "all" }
        }.getOrNull()
        if (!slug.isNullOrBlank()) {
            teamDomesticLeagueCache[teamId] = slug
        }
        return slug
    }

    private suspend fun resolveTeamDomesticStanding(teamId: String, teamName: String): StandingRow? {
        val domesticSlug = resolveTeamDomesticLeagueSlug(teamId) ?: return null
        val table = runCatching { fetchStandings(domesticSlug) }.getOrDefault(emptyList())
        return table.find { it.teamId == teamId || it.teamName.equals(teamName, ignoreCase = true) }
    }

    suspend fun fetchMatchWithMultiCompForm(match: FootballMatch): FootballMatch = withContext(Dispatchers.IO) {
        coroutineScope {
            val homeFormDef = async(Dispatchers.IO) {
                match.homeRecentForm?.takeIf { it.matches.isNotEmpty() } ?: runCatching {
                    fetchTeamRecentForm(match.leagueSlug, match.homeTeam.id, match.homeTeam.shortName, match.id)
                }.getOrNull()
            }
            val awayFormDef = async(Dispatchers.IO) {
                match.awayRecentForm?.takeIf { it.matches.isNotEmpty() } ?: runCatching {
                    fetchTeamRecentForm(match.leagueSlug, match.awayTeam.id, match.awayTeam.shortName, match.id)
                }.getOrNull()
            }
            val homeStandingDef = async(Dispatchers.IO) {
                if (match.homeStanding != null && match.homeStanding.played >= 3) {
                    match.homeStanding
                } else {
                    resolveTeamDomesticStanding(match.homeTeam.id, match.homeTeam.name) ?: match.homeStanding
                }
            }
            val awayStandingDef = async(Dispatchers.IO) {
                if (match.awayStanding != null && match.awayStanding.played >= 3) {
                    match.awayStanding
                } else {
                    resolveTeamDomesticStanding(match.awayTeam.id, match.awayTeam.name) ?: match.awayStanding
                }
            }
            val homeForm = homeFormDef.await()
            val awayForm = awayFormDef.await()
            val homeStanding = homeStandingDef.await()
            val awayStanding = awayStandingDef.await()
            val updatedPred = PoissonPredictionEngine.calculatePrediction(
                homeTeam = match.homeTeam,
                awayTeam = match.awayTeam,
                homeStanding = homeStanding,
                awayStanding = awayStanding,
                status = match.status,
                currentMinute = match.currentMinute,
                liveStats = match.stats,
                homeRecentForm = homeForm,
                awayRecentForm = awayForm
            )
            match.copy(
                homeRecentForm = homeForm,
                awayRecentForm = awayForm,
                homeStanding = homeStanding,
                awayStanding = awayStanding,
                prediction = updatedPred
            )
        }
    }

    suspend fun fetchTeamRecentForm(
        leagueSlug: String,
        teamId: String,
        teamName: String,
        excludeEventId: String = ""
    ): TeamRecentFormSummary? = withContext(Dispatchers.IO) {
        if (teamId.isBlank()) return@withContext null
        val cacheKey = "multicomp_${leagueSlug}_${teamId}_${excludeEventId}"
        recentFormCache[cacheKey]?.let { cached ->
            return@withContext cached
        }

        val domesticSlug = resolveTeamDomesticLeagueSlug(teamId)
        val candidateSlugs = listOfNotNull(
            "all",
            domesticSlug,
            leagueSlug.takeIf { it.isNotBlank() && it != "all" }
        ).distinct()

        val completedBatches = coroutineScope {
            candidateSlugs.map { slug ->
                async(Dispatchers.IO) {
                    val url = "$BASE_SITE_URL/$slug/teams/$teamId/schedule"
                    val body = runCatching { executeGet(url) }.getOrNull() ?: return@async emptyList()
                    parseTeamScheduleCompletedMatches(
                        body = body,
                        defaultLeagueSlug = slug,
                        teamId = teamId,
                        excludeEventId = excludeEventId
                    )
                }
            }.awaitAll()
        }

        val mergedById = linkedMapOf<String, Pair<Long, RecentTeamMatch>>()
        completedBatches.flatten().forEach { (epochMs, item) ->
            val dedupKey = item.eventId.takeIf { it.isNotBlank() }
                ?: "${item.dateDisplay}_${normalizeText(item.opponentName)}"
            val existing = mergedById[dedupKey]
            if (existing == null || (!isGenericCompetitionLabel(item.competitionName) && isGenericCompetitionLabel(existing.second.competitionName))) {
                mergedById[dedupKey] = epochMs to item
            }
        }

        val parsed = buildRecentFormSummaryFromCompleted(
            completed = mergedById.values.toList(),
            teamId = teamId,
            teamName = teamName
        )
        if (parsed != null && parsed.matches.isNotEmpty()) {
            recentFormCache[cacheKey] = parsed
        }
        parsed
    }

    private fun fetchScoreboardForLeague(leagueSlug: String, dateRangeParam: String?): List<FootballMatch> {
        val effectiveDate = dateRangeParam?.takeIf { it.isNotBlank() } ?: espnYyyyMmDdOffset(0)
        val url = "$BASE_SITE_URL/$leagueSlug/scoreboard?dates=$effectiveDate"
        val body = executeGet(url, forceNetwork = true, throwOnHttpError = true)
            ?: throw java.io.IOException("Respuesta HTTP vacía para $leagueSlug")
        val root = runCatching { JSONObject(body) }.getOrNull()
            ?: throw java.io.IOException("Respuesta JSON inválida para $leagueSlug")

        val events = root.optJSONArray("events") ?: return emptyList()
        val leagueName = root.optJSONArray("leagues")
            ?.optJSONObject(0)
            ?.optString("name")
            ?.takeIf { it.isNotBlank() }
            ?: SupportedLeagues.bySlug(leagueSlug).name

        val list = mutableListOf<FootballMatch>()
        for (i in 0 until events.length()) {
            val ev = events.optJSONObject(i) ?: continue
            parseScoreboardEvent(ev, leagueSlug, leagueName)?.let { list.add(it) }
        }
        return list
    }

    private fun parseScoreboardEvent(
        ev: JSONObject,
        leagueSlug: String,
        leagueName: String
    ): FootballMatch? {
        val id = ev.optString("id").takeIf { it.isNotBlank() } ?: return null
        val comp = ev.optJSONArray("competitions")?.optJSONObject(0) ?: return null
        val dateIso = ev.optString("date").ifBlank { comp.optString("date") }
        val dateEpochMs = parseIsoMillis(dateIso) ?: 0L
        val (localTime, localDate) = formatIsoToLocal(dateIso, dateEpochMs)
        val statusObj = comp.optJSONObject("status") ?: ev.optJSONObject("status")
        val statusType = statusObj?.optJSONObject("type")
        val stateStr = statusType?.optString("state") ?: "pre"
        val status = when (stateStr.lowercase()) {
            "in" -> MatchStatus.LIVE
            "post" -> MatchStatus.POST
            else -> MatchStatus.PRE
        }

        val rawDetail = statusType?.optString("shortDetail").orEmpty().ifBlank {
            statusType?.optString("detail").orEmpty()
        }
        val clockDisplay = statusObj?.optString("displayClock").orEmpty()
        val currentMinute = extractMinute(clockDisplay.ifBlank { rawDetail }, statusObj?.optDouble("clock", 0.0) ?: 0.0)
        val statusDetail = translateStatusDetail(status, rawDetail, clockDisplay, localTime)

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

        val compDetails = comp.optJSONArray("details")
        val stats = parseCompetitorStats(
            home = homeComp,
            away = awayComp,
            competitionDetails = compDetails,
            homeId = homeTeam.id,
            awayId = awayTeam.id
        )
        val events = parseCompetitionDetails(compDetails, homeTeam.id)
        val oddsArray = comp.optJSONArray("odds")
        val oddsDetails = oddsArray?.optJSONObject(0)?.optString("details").orEmpty()
        val marketOdds = EspnMarketOddsParser.parse(
            odds = oddsArray,
            isAmericanFootball = false,
            homeAbbr = homeTeam.abbreviation,
            awayAbbr = awayTeam.abbreviation,
            homeName = homeTeam.shortName,
            awayName = awayTeam.shortName
        )
        val overUnderLine = marketOdds?.overUnderLine?.let { String.format(Locale.US, "%.1f", it) }.orEmpty()
        val spreadLine = marketOdds?.spreadDetails.orEmpty()

        val (stageLabel, isKnockoutStage) = extractKnockoutStage(ev = ev, comp = comp, header = null)
        val broadcastChannels = EspnBroadcastParser.parse(comp)
        val (resolvedLeagueSlug, resolvedLeagueName) = resolveEventLeague(
            ev = ev,
            comp = comp,
            defaultSlug = leagueSlug,
            defaultName = leagueName
        )

        val pred = PoissonPredictionEngine.calculatePrediction(
            homeTeam = homeTeam,
            awayTeam = awayTeam,
            homeStanding = null,
            awayStanding = null,
            status = status,
            currentMinute = currentMinute,
            liveStats = stats
        )

        val penaltyShootout = parsePenaltyShootout(
            root = null,
            headerComp = comp,
            homeComp = homeComp,
            awayComp = awayComp,
            homeId = homeTeam.id,
            awayId = awayTeam.id,
            homeName = homeTeam.name,
            awayName = awayTeam.name,
            rawStatusDetail = rawDetail
        )

        return FootballMatch(
            id = id,
            leagueSlug = resolvedLeagueSlug,
            leagueName = resolvedLeagueName,
            dateIso = dateIso,
            dateEpochMs = dateEpochMs,
            localTimeDisplay = localTime,
            localDateDisplay = localDate,
            status = status,
            statusDetail = statusDetail,
            clockDisplay = if (clockDisplay.isNotBlank()) clockDisplay else "${currentMinute}'",
            currentMinute = currentMinute,
            venue = venue,
            isNeutralSite = isNeutralSite,
            homeTeam = homeTeam,
            awayTeam = awayTeam,
            stats = stats,
            events = events,
            prediction = pred,
            oddsDetails = oddsDetails,
            spreadLine = spreadLine,
            overUnderLine = overUnderLine,
            marketOdds = marketOdds,
            stageLabel = stageLabel,
            isKnockoutStage = isKnockoutStage,
            broadcastChannels = broadcastChannels,
            penaltyShootout = penaltyShootout
        )
    }

    private fun parseMatchSummary(
        body: String,
        leagueSlug: String,
        eventId: String,
        standings: List<StandingRow>
    ): FootballMatch? {
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return null
        val header = root.optJSONObject("header") ?: return null
        val comp = header.optJSONArray("competitions")?.optJSONObject(0) ?: return null
        val headerLeague = header.optJSONObject("league")
        val resolvedSlug = headerLeague?.optString("slug")
            ?.takeIf { it.isNotBlank() && it != "all" }
            ?: leagueSlug
        val leagueName = headerLeague?.optString("name")
            ?.takeIf { it.isNotBlank() }
            ?: comp.optString("altGameNote").takeIf { it.isNotBlank() }
            ?: SupportedLeagues.bySlug(resolvedSlug).name

        val dateIso = comp.optString("date").ifBlank { header.optString("date") }
        val dateEpochMs = parseIsoMillis(dateIso) ?: 0L
        val (localTime, localDate) = formatIsoToLocal(dateIso, dateEpochMs)

        val statusObj = comp.optJSONObject("status")
        val statusType = statusObj?.optJSONObject("type")
        val stateStr = statusType?.optString("state") ?: "pre"
        val status = when (stateStr.lowercase()) {
            "in" -> MatchStatus.LIVE
            "post" -> MatchStatus.POST
            else -> MatchStatus.PRE
        }
        val rawDetail = statusType?.optString("shortDetail").orEmpty()
        val clockDisplay = statusObj?.optString("displayClock").orEmpty()
        val currentMinute = extractMinute(clockDisplay.ifBlank { rawDetail }, statusObj?.optDouble("clock", 0.0) ?: 0.0)
        val statusDetail = translateStatusDetail(status, rawDetail, clockDisplay, localTime)

        val competitors = comp.optJSONArray("competitors") ?: return null
        if (competitors.length() < 2) return null

        var homeComp: JSONObject? = null
        var awayComp: JSONObject? = null
        for (i in 0 until competitors.length()) {
            val c = competitors.optJSONObject(i) ?: continue
            if (c.optString("homeAway") == "home") homeComp = c else awayComp = c
        }
        if (homeComp == null || awayComp == null) return null

        val homeTeam = parseCompetitor(homeComp, status != MatchStatus.PRE)
        val awayTeam = parseCompetitor(awayComp, status != MatchStatus.PRE)

        // Merge events from keyEvents + header.competitions[0].details + commentary
        val parsedEvents = parseAllSummaryEvents(
            root = root,
            headerComp = comp,
            homeId = homeTeam.id,
            awayId = awayTeam.id,
            homeName = homeTeam.name,
            homeShortName = homeTeam.shortName,
            awayName = awayTeam.name,
            awayShortName = awayTeam.shortName
        )

        // Multi-source stats: boxscore.teams + header.competitors.statistics + rosters player totals + official events
        val stats = parseMergedSummaryStats(
            root = root,
            headerComp = comp,
            homeComp = homeComp,
            awayComp = awayComp,
            homeId = homeTeam.id,
            awayId = awayTeam.id,
            events = parsedEvents,
            homeScore = homeTeam.score ?: 0,
            awayScore = awayTeam.score ?: 0
        )

        // Lineups / Rosters
        val (homeLineup, awayLineup) = parseRosters(root.optJSONArray("rosters"), homeTeam.id)

        // Game info
        val gameInfo = root.optJSONObject("gameInfo")
        val venue = gameInfo?.optJSONObject("venue")?.optString("fullName").orEmpty()
            .ifBlank { comp.optJSONObject("venue")?.optString("fullName").orEmpty() }
        val isNeutralSite = comp.optBoolean("neutralSite", false) ||
            (gameInfo?.optBoolean("neutralSite", false) == true)
        val attendance = gameInfo?.optInt("attendance", 0) ?: 0
        val referee = gameInfo?.optJSONArray("officials")?.optJSONObject(0)?.optString("displayName").orEmpty()

        // ESPN Predictor & Market Odds (pickcenter / odds)
        val predictor = root.optJSONObject("predictor")
        val espnHome = predictor?.optJSONObject("homeTeam")?.optDouble("gameProjection")?.takeIf { !it.isNaN() }
        val espnAway = predictor?.optJSONObject("awayTeam")?.optDouble("gameProjection")?.takeIf { !it.isNaN() }
        val marketOdds = EspnMarketOddsParser.parse(
            pickcenter = root.optJSONArray("pickcenter"),
            odds = root.optJSONArray("odds") ?: comp.optJSONArray("odds"),
            isAmericanFootball = false,
            homeAbbr = homeTeam.abbreviation,
            awayAbbr = awayTeam.abbreviation,
            homeName = homeTeam.shortName,
            awayName = awayTeam.shortName
        )
        val summaryOddsDetails = marketOdds?.spreadDetails.orEmpty()
        val summaryOverUnder = marketOdds?.overUnderLine?.let { String.format(Locale.US, "%.1f", it) }.orEmpty()

        val embeddedStandings = parseSummaryEmbeddedStandings(root)
        val combinedStandings = if (embeddedStandings.isEmpty()) standings else (standings + embeddedStandings)
        val homeRow = combinedStandings.find { it.teamId == homeTeam.id || it.teamName.equals(homeTeam.name, true) }
        val awayRow = combinedStandings.find { it.teamId == awayTeam.id || it.teamName.equals(awayTeam.name, true) }

        val (stageLabel, isKnockoutStage) = extractKnockoutStage(ev = null, comp = comp, header = header)
        val broadcastChannels = EspnBroadcastParser.parse(comp, root)

        val pred = PoissonPredictionEngine.calculatePrediction(
            homeTeam = homeTeam,
            awayTeam = awayTeam,
            homeStanding = homeRow,
            awayStanding = awayRow,
            status = status,
            currentMinute = currentMinute,
            liveStats = stats
        )

        val penaltyShootout = parsePenaltyShootout(
            root = root,
            headerComp = comp,
            homeComp = homeComp,
            awayComp = awayComp,
            homeId = homeTeam.id,
            awayId = awayTeam.id,
            homeName = homeTeam.name,
            awayName = awayTeam.name,
            rawStatusDetail = rawDetail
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
            clockDisplay = if (clockDisplay.isNotBlank()) clockDisplay else "${currentMinute}'",
            currentMinute = currentMinute,
            venue = venue,
            isNeutralSite = isNeutralSite,
            homeTeam = homeTeam,
            awayTeam = awayTeam,
            stats = stats,
            events = parsedEvents,
            prediction = pred,
            homeStanding = homeRow,
            awayStanding = awayRow,
            homeLineup = homeLineup,
            awayLineup = awayLineup,
            referee = referee,
            attendance = attendance,
            espnHomeProjection = espnHome,
            espnAwayProjection = espnAway,
            oddsDetails = summaryOddsDetails,
            spreadLine = summaryOddsDetails,
            overUnderLine = summaryOverUnder,
            marketOdds = marketOdds,
            stageLabel = stageLabel,
            isKnockoutStage = isKnockoutStage,
            broadcastChannels = broadcastChannels,
            penaltyShootout = penaltyShootout
        )
    }

    private fun extractShootoutScore(compObj: JSONObject?): Int? {
        if (compObj == null) return null
        val raw = compObj.opt("shootoutScore")
        val parsed = when (raw) {
            is Number -> raw.toInt()
            is String -> raw.trim().toIntOrNull() ?: raw.trim().toDoubleOrNull()?.toInt()
            else -> null
        }
        return parsed?.takeIf { it >= 0 }
    }

    private fun parsePenaltyShootout(
        root: JSONObject?,
        headerComp: JSONObject?,
        homeComp: JSONObject?,
        awayComp: JSONObject?,
        homeId: String,
        awayId: String,
        homeName: String,
        awayName: String,
        rawStatusDetail: String
    ): PenaltyShootoutData? {
        val homeTally = extractShootoutScore(homeComp)
        val awayTally = extractShootoutScore(awayComp)

        val homeKicks = mutableListOf<PenaltyShootoutKick>()
        val awayKicks = mutableListOf<PenaltyShootoutKick>()

        fun resolveIsHome(teamObj: JSONObject?, homeAwayStr: String, teamNameStr: String): Boolean {
            val tid = teamObj?.optString("id").orEmpty()
            if (tid.isNotBlank()) {
                if (tid == homeId) return true
                if (tid == awayId) return false
            }
            val ha = homeAwayStr.trim().lowercase()
            if (ha == "home") return true
            if (ha == "away") return false
            val tName = (teamObj?.optString("displayName").orEmpty().ifBlank { teamNameStr }).trim().lowercase()
            if (tName.isNotBlank() && homeName.isNotBlank() && tName.contains(homeName.lowercase())) return true
            if (tName.isNotBlank() && awayName.isNotBlank() && tName.contains(awayName.lowercase())) return false
            return homeKicks.size <= awayKicks.size
        }

        // 1. Primary source: ESPN summary top-level "shootout" array
        val shootoutArr = root?.optJSONArray("shootout")
            ?: headerComp?.optJSONArray("shootout")
        if (shootoutArr != null && shootoutArr.length() > 0) {
            for (i in 0 until shootoutArr.length()) {
                val item = shootoutArr.optJSONObject(i) ?: continue
                val teamObj = item.optJSONObject("team")
                val teamNameStr = item.optString("team").takeIf { !it.startsWith("{") }.orEmpty()
                val isHome = resolveIsHome(teamObj, item.optString("homeAway"), teamNameStr)
                val playerObj = item.optJSONObject("player") ?: item.optJSONObject("athlete")
                val playerName = playerObj?.optString("shortName").orEmpty()
                    .ifBlank { playerObj?.optString("displayName").orEmpty() }
                    .ifBlank { item.optString("player").takeIf { !it.startsWith("{") }.orEmpty() }
                    .ifBlank { item.optString("shortText").orEmpty() }
                val resultText = listOf(
                    item.optString("result"),
                    item.optString("text"),
                    item.optJSONObject("type")?.optString("text").orEmpty()
                ).joinToString(" ").lowercase()
                val scored = when {
                    item.has("scored") -> item.optBoolean("scored", false)
                    item.has("scoringPlay") -> item.optBoolean("scoringPlay", false)
                    "miss" in resultText || "save" in resultText || "fail" in resultText ||
                        "post" in resultText || "crossbar" in resultText || "wide" in resultText ||
                        "fallad" in resultText || "atajad" in resultText -> false
                    else -> "goal" in resultText || "score" in resultText || "convert" in resultText ||
                        "made" in resultText || "anotad" in resultText
                }
                val targetList = if (isHome) homeKicks else awayKicks
                val roundNum = item.optInt("shotNumber", 0)
                    .takeIf { it > 0 }
                    ?: (targetList.size + 1)
                targetList.add(
                    PenaltyShootoutKick(
                        round = roundNum,
                        teamId = if (isHome) homeId else awayId,
                        isHome = isHome,
                        playerName = playerName.trim(),
                        scored = scored
                    )
                )
            }
        }

        // 2. Fallback source: shootout kicks inside keyEvents or headerComp.details
        if (homeKicks.isEmpty() && awayKicks.isEmpty()) {
            val candidateArrays = listOfNotNull(
                root?.optJSONArray("keyEvents"),
                headerComp?.optJSONArray("details")
            )
            val seenKeys = mutableSetOf<String>()
            for (arr in candidateArrays) {
                for (i in 0 until arr.length()) {
                    val ev = arr.optJSONObject(i) ?: continue
                    val typeText = ev.optJSONObject("type")?.optString("text").orEmpty()
                    val text = ev.optString("text").orEmpty()
                    val combined = "$typeText $text".lowercase()
                    val periodNum = ev.optJSONObject("period")?.optInt("number", 0)
                        ?: ev.optInt("period", 0)
                    val isShootoutFlag = ev.optBoolean("shootout", false) ||
                        periodNum >= 5 ||
                        "shootout" in combined ||
                        ("penalty" in combined && ("shootout" in combined || "tanda" in combined))
                    if (!isShootoutFlag) continue
                    // Skip shootout start/end summary banners
                    if ("begins" in combined || "ends" in combined || "wins" in combined && "penalty" !in typeText.lowercase()) {
                        if (!ev.has("scoringPlay") && "scored" !in combined && "missed" !in combined && "saved" !in combined) {
                            continue
                        }
                    }
                    val isMiss = "miss" in combined || "save" in combined || "fail" in combined ||
                        "blocked" in combined || "post" in combined || "crossbar" in combined ||
                        "fallad" in combined || "atajad" in combined
                    val isGoal = ev.optBoolean("scoringPlay", false) ||
                        (!isMiss && ("goal" in combined || "score" in combined || "convert" in combined))
                    if (!isMiss && !isGoal) continue

                    val teamObj = ev.optJSONObject("team")
                    val isHome = resolveIsHome(teamObj, "", "")
                    val participants = ev.optJSONArray("participants")
                    val firstAthlete = participants?.optJSONObject(0)?.optJSONObject("athlete")
                        ?: ev.optJSONArray("athletesInvolved")?.optJSONObject(0)
                    val playerName = firstAthlete?.optString("shortName").orEmpty()
                        .ifBlank { firstAthlete?.optString("displayName").orEmpty() }
                    val dedupKey = "${if (isHome) "H" else "A"}_${playerName.lowercase()}_${isGoal}_${ev.optString("id")}"
                    if (!seenKeys.add(dedupKey)) continue

                    val targetList = if (isHome) homeKicks else awayKicks
                    targetList.add(
                        PenaltyShootoutKick(
                            round = targetList.size + 1,
                            teamId = if (isHome) homeId else awayId,
                            isHome = isHome,
                            playerName = playerName.trim(),
                            scored = isGoal
                        )
                    )
                }
                if (homeKicks.isNotEmpty() || awayKicks.isNotEmpty()) break
            }
        }

        val statusLower = rawStatusDetail.lowercase()
        val statusIndicatesPenalties = "pen" in statusLower || "shootout" in statusLower || "pk" in statusLower
        val hasKicks = homeKicks.isNotEmpty() || awayKicks.isNotEmpty()
        val hasTally = homeTally != null && awayTally != null &&
            (homeTally > 0 || awayTally > 0 || statusIndicatesPenalties)

        if (!hasKicks && !hasTally) return null

        val resolvedHomeScore = homeTally ?: homeKicks.count { it.scored }
        val resolvedAwayScore = awayTally ?: awayKicks.count { it.scored }
        return PenaltyShootoutData(
            homeScore = resolvedHomeScore,
            awayScore = resolvedAwayScore,
            homeKicks = homeKicks,
            awayKicks = awayKicks
        )
    }

    private fun resolveEventLeague(
        ev: JSONObject,
        comp: JSONObject,
        defaultSlug: String,
        defaultName: String
    ): Pair<String, String> {
        fun cleanLeagueTitle(raw: String): String = raw.trim().takeIf {
            it.isNotBlank() &&
                !it.equals("Todas las Ligas", ignoreCase = true) &&
                !it.equals("All", ignoreCase = true) &&
                !it.equals("Soccer", ignoreCase = true)
        }.orEmpty()

        if (defaultSlug != "all") {
            val knownName = SupportedLeagues.bySlug(defaultSlug).name
            val safeName = cleanLeagueTitle(defaultName).ifBlank { knownName }
            return defaultSlug to safeName
        }

        val oddsSlug = comp.optJSONArray("odds")
            ?.optJSONObject(0)
            ?.optJSONObject("moneyline")
            ?.optJSONObject("home")
            ?.optJSONObject("open")
            ?.optJSONObject("link")
            ?.optJSONObject("tracking")
            ?.optJSONObject("tags")
            ?.optString("league")
            ?.takeIf { it.isNotBlank() && !it.equals("all", ignoreCase = true) }

        val evLeagueObj = ev.optJSONObject("league")
        val evLeagueSlug = evLeagueObj?.optString("slug")?.takeIf { it.isNotBlank() && !it.equals("all", ignoreCase = true) }
        val linkSlug = run {
            val links = ev.optJSONArray("links")
            var found: String? = null
            if (links != null) {
                for (i in 0 until links.length()) {
                    val href = links.optJSONObject(i)?.optString("href").orEmpty()
                    val match = Regex("/soccer/league/_/name/([a-z0-9._-]+)", RegexOption.IGNORE_CASE).find(href)
                    if (match != null) {
                        val candidate = match.groupValues[1].lowercase(Locale.US)
                        if (candidate != "all") {
                            found = candidate
                            break
                        }
                    }
                }
            }
            found
        }

        val resolvedSlug = evLeagueSlug ?: oddsSlug ?: linkSlug ?: "all"

        val seasonSlug = ev.optJSONObject("season")?.optString("slug").orEmpty()
        val formattedSeason = seasonSlug
            .replace(Regex("^20\\d{2}-\\d{2}-"), "")
            .replace(Regex("^20\\d{2}-"), "")
            .replace("-", " ")
            .trim()
            .split(" ")
            .filter { it.isNotBlank() }
            .joinToString(" ") { w ->
                w.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
            }

        val noteHeadline = comp.optJSONArray("notes")
            ?.optJSONObject(0)
            ?.optString("headline")
            .orEmpty()

        val rawCandidateName = cleanLeagueTitle(evLeagueObj?.optString("name").orEmpty())
            .ifBlank { cleanLeagueTitle(comp.optString("altGameNote")) }
            .ifBlank { cleanLeagueTitle(formattedSeason) }
            .ifBlank { cleanLeagueTitle(noteHeadline) }

        val combinedHint = "$resolvedSlug $seasonSlug $rawCandidateName $noteHeadline".lowercase(Locale.US)
        val canonicalSlug = when {
            resolvedSlug != "all" -> resolvedSlug
            "intercontinental" in combinedHint || "challenger cup" in combinedHint -> "fifa.intercontinental"
            "derby of the americas" in combinedHint || "derbi de las am" in combinedHint -> "fifa.derby_americas"
            "club world cup" in combinedHint || "mundial de clubes" in combinedHint -> "fifa.cwc"
            "world cup" in combinedHint && "qualif" in combinedHint && "conmebol" in combinedHint -> "fifa.worldq.conmebol"
            "world cup" in combinedHint && "qualif" in combinedHint && "uefa" in combinedHint -> "fifa.worldq.uefa"
            "world cup" in combinedHint && "qualif" in combinedHint && "concacaf" in combinedHint -> "fifa.worldq.concacaf"
            "world cup" in combinedHint || "copa del mundo" in combinedHint -> "fifa.world"
            "champions league" in combinedHint && "afc" in combinedHint -> "afc.champions"
            "champions league" in combinedHint -> "uefa.champions"
            "europa conference" in combinedHint || "conference league" in combinedHint -> "uefa.europa.conf"
            "europa league" in combinedHint -> "uefa.europa"
            "nations league" in combinedHint && "concacaf" in combinedHint -> "concacaf.nations.league"
            "nations league" in combinedHint -> "uefa.nations"
            "concacaf champions" in combinedHint || "concachampions" in combinedHint -> "concacaf.champions"
            "leagues cup" in combinedHint -> "concacaf.leagues.cup"
            "gold cup" in combinedHint || "copa oro" in combinedHint -> "concacaf.gold"
            "libertadores" in combinedHint -> "conmebol.libertadores"
            "sudamericana" in combinedHint -> "conmebol.sudamericana"
            "copa america" in combinedHint || "copa américa" in combinedHint -> "conmebol.america"
            "liga mx" in combinedHint || "liga bbva mx" in combinedHint -> "mex.1"
            "laliga" in combinedHint || "la liga" in combinedHint -> "esp.1"
            "copa del rey" in combinedHint -> "esp.copa_del_rey"
            "premier league" in combinedHint -> "eng.1"
            "fa cup" in combinedHint -> "eng.fa"
            "serie a" in combinedHint && "bra" !in combinedHint && "brasileir" !in combinedHint -> "ita.1"
            "coppa italia" in combinedHint -> "ita.coppa_italia"
            "bundesliga" in combinedHint -> "ger.1"
            "dfb" in combinedHint -> "ger.dfb_pokal"
            "ligue 1" in combinedHint || "french ligue" in combinedHint -> "fra.1"
            "eredivisie" in combinedHint -> "ned.1"
            "primeira liga" in combinedHint -> "por.1"
            "major league soccer" in combinedHint || " mls" in combinedHint -> "usa.1"
            "brasileir" in combinedHint -> "bra.1"
            "liga profesional" in combinedHint -> "arg.1"
            "friendly" in combinedHint || "amistoso" in combinedHint -> "fifa.friendly"
            else -> "all"
        }

        val finalName = if (canonicalSlug != "all") {
            val catalogInfo = SupportedLeagues.LEAGUES.firstOrNull { it.slug == canonicalSlug }
            catalogInfo?.name ?: rawCandidateName.ifBlank { SupportedLeagues.bySlug(canonicalSlug).name }
        } else {
            rawCandidateName.ifBlank { "Fútbol Internacional" }
        }

        val finalSlug = if (canonicalSlug != "all") {
            canonicalSlug
        } else {
            val normSlug = finalName.lowercase(Locale.US)
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
                .take(36)
            if (normSlug.isNotBlank()) "ext_$normSlug" else "ext_internacional"
        }

        return finalSlug to finalName
    }

    private fun extractKnockoutStage(
        ev: JSONObject?,
        comp: JSONObject,
        header: JSONObject?
    ): Pair<String, Boolean> {
        val candidates = mutableListOf<String>()

        comp.optJSONArray("notes")?.let { notes ->
            for (i in 0 until notes.length()) {
                val n = notes.optJSONObject(i) ?: continue
                n.optString("headline").takeIf { it.isNotBlank() }?.let { candidates.add(it) }
                n.optString("text").takeIf { it.isNotBlank() }?.let { candidates.add(it) }
            }
        }
        comp.optJSONObject("series")?.let { s ->
            s.optString("title").takeIf { it.isNotBlank() }?.let { candidates.add(it) }
            s.optString("summary").takeIf { it.isNotBlank() }?.let { candidates.add(it) }
        }
        comp.optJSONObject("type")?.optString("text")?.takeIf { it.isNotBlank() }?.let { candidates.add(it) }
        comp.optJSONObject("leg")?.optString("displayValue")?.takeIf { it.isNotBlank() }?.let { candidates.add(it) }
        comp.optString("altGameNote").takeIf { it.isNotBlank() }?.let { candidates.add(it) }
        ev?.optJSONObject("season")?.optString("slug")?.takeIf { it.isNotBlank() }?.let { candidates.add(it) }
        ev?.optJSONObject("seasonType")?.optString("name")?.takeIf { it.isNotBlank() }?.let { candidates.add(it) }
        ev?.optString("name")?.takeIf { it.isNotBlank() }?.let { candidates.add(it) }
        header?.optJSONObject("seasonType")?.optString("name")?.takeIf { it.isNotBlank() }?.let { candidates.add(it) }
        header?.optJSONObject("week")?.optString("text")?.takeIf { it.isNotBlank() }?.let { candidates.add(it) }

        val combined = candidates.joinToString(" | ").lowercase(Locale.US)
        if (combined.isBlank()) return "" to false

        val baseStage = when {
            combined.contains("derby of the americas") ||
                combined.contains("derbi de las am") -> "Derbi de las Américas"

            combined.contains("challenger cup") ||
                combined.contains("copa challenger") -> "Copa Challenger FIFA"

            combined.contains("african-asian-pacific") -> "Copa África-Asia-Pacífico"

            combined.contains("round of 16") ||
                combined.contains("last 16") ||
                combined.contains("octavos") ||
                combined.contains("eighth-final") ||
                combined.contains("1/8") -> "Octavos de Final"

            combined.contains("quarterfinal") ||
                combined.contains("quarter-final") ||
                combined.contains("quarter final") ||
                combined.contains("cuartos") ||
                combined.contains("1/4") -> "Cuartos de Final"

            combined.contains("semifinal") ||
                combined.contains("semi-final") ||
                combined.contains("semi final") ||
                combined.contains("1/2") -> "Semifinal"

            combined.contains("third place") ||
                combined.contains("3rd place") ||
                combined.contains("tercer lugar") ||
                combined.contains("tercer puesto") -> "Tercer Puesto"

            Regex("\\b(grand\\s+)?final(es)?\\b").containsMatchIn(combined) &&
                !combined.contains("finalist") &&
                !combined.contains("conference") -> "Final"

            combined.contains("round of 32") ||
                combined.contains("dieciseisavos") ||
                combined.contains("1/16") -> "Dieciseisavos de Final"

            combined.contains("knockout") ||
                combined.contains("playoff") ||
                combined.contains("play-off") ||
                combined.contains("eliminatoria") ||
                combined.contains("repechaje") ||
                combined.contains("play-in") -> "Eliminatoria / Playoff"

            else -> ""
        }

        if (baseStage.isBlank()) return "" to false

        val legInt = comp.optInt("leg", -1)
        val legSuffix = when {
            legInt == 1 || combined.contains("1st leg") || combined.contains("first leg") || Regex("\\bida\\b").containsMatchIn(combined) -> " • Ida"
            legInt == 2 || combined.contains("2nd leg") || combined.contains("second leg") || Regex("\\bvuelta\\b").containsMatchIn(combined) -> " • Vuelta"
            else -> ""
        }

        return "$baseStage$legSuffix" to true
    }

    private fun parseCompetitor(comp: JSONObject, includeScore: Boolean): TeamSummary {
        val teamObj = comp.optJSONObject("team") ?: JSONObject()
        val id = comp.optString("id").ifBlank { teamObj.optString("id") }
        val name = teamObj.optString("displayName").ifBlank { teamObj.optString("name", "Equipo") }
        val shortName = teamObj.optString("shortDisplayName").ifBlank { name }
        val abbr = teamObj.optString("abbreviation").ifBlank { shortName.take(3).uppercase() }

        var logo = teamObj.optString("logo")
        if (logo.isBlank()) {
            logo = teamObj.optJSONArray("logos")?.optJSONObject(0)?.optString("href").orEmpty()
        }

        val color = teamObj.optString("color").ifBlank { "00E676" }
        val form = comp.optString("form")
        val recordSummary = comp.optJSONArray("record")?.optJSONObject(0)?.optString("summary")
            ?: comp.optJSONArray("records")?.optJSONObject(0)?.optString("summary").orEmpty()
        val scoreVal = if (includeScore) extractCompetitorScore(comp) else null

        return TeamSummary(
            id = id,
            name = name,
            shortName = shortName,
            abbreviation = abbr,
            logoUrl = logo,
            colorHex = color,
            recordSummary = recordSummary,
            form = form,
            score = scoreVal
        )
    }

    private fun canonicalStatKey(rawName: String): String = when (rawName.trim()) {
        "passCompletionPct", "passingAccuracy", "passAccuracy", "accuratePassPct" -> "passPct"
        else -> rawName.trim()
    }

    private fun normalizeStatDisplayValue(key: String, rawDisplay: String, rawNumeric: Double = Double.NaN): String {
        val cleaned = rawDisplay.trim()
        val effective = if (cleaned.isNotBlank()) cleaned else if (!rawNumeric.isNaN()) rawNumeric.toString() else ""
        if (effective.isBlank()) return ""
        if (key == "passPct" || key.contains("Pct")) {
            val (formatted, _) = formatPercentageStat(effective, rawNumeric, key)
            return formatted
        }
        return effective
    }

    /**
     * Normaliza estadísticas en porcentaje (especialmente `passPct` / `passCompletionPct`).
     * Si ESPN entrega un decimal <= 1.0 (ej. 0.90, 0.85 o 1.0), lo multiplica por 100
     * para representarlo en escala real de 0% a 100% (90%, 85%, 100%).
     */
    private fun formatPercentageStat(
        rawDisplay: String,
        rawNumeric: Double = Double.NaN,
        key: String
    ): Pair<String, Float> {
        val parsed = rawDisplay
            .replace("%", "")
            .replace(",", ".")
            .trim()
            .toFloatOrNull()
        val base = when {
            parsed != null -> parsed
            !rawNumeric.isNaN() -> rawNumeric.toFloat()
            else -> 0f
        }
        val scaled = if (base > 0f && base <= 1.0f) {
            base * 100f
        } else {
            base
        }.coerceIn(0f, 100f)

        val formatted = if (key == "passPct" || scaled == scaled.roundToInt().toFloat()) {
            "${scaled.roundToInt()}%"
        } else {
            String.format(Locale.US, "%.1f%%", scaled)
        }
        return formatted to scaled
    }

    /**
     * Identifica únicamente eventos oficiales de tiro de esquina ejecutado,
     * descartando remates a esquinas de la portería ("bottom right corner")
     * o jugadas derivadas ("following a corner").
     */
    private fun isOfficialCornerAction(
        typeText: String,
        rawText: String = "",
        isScoringPlay: Boolean = false
    ): Boolean {
        if (isScoringPlay) return false
        val typeLower = typeText.trim().lowercase(Locale.US)
        val textLower = rawText.trim().lowercase(Locale.US)

        val nonCornerKeywords = listOf(
            "bottom left corner", "bottom right corner", "top left corner", "top right corner",
            "bottom corner", "top corner", "near corner", "far corner", "left corner", "right corner",
            "following a corner", "from a corner", "after a corner",
            "attempt", "shot", "saved", "missed", "blocked", "goal", "header",
            "remate", "disparo", "atajad", "desviad", "gol", "cabezazo",
            "yellow card", "red card", "substitution", "foul", "offside", "penalty"
        )

        if (typeLower.isNotBlank()) {
            if (nonCornerKeywords.any { it in typeLower }) return false
            return typeLower == "corner" ||
                typeLower == "corner kick" ||
                typeLower == "tiro de esquina" ||
                typeLower == "saque de esquina" ||
                typeLower.startsWith("corner") ||
                "corner kick" in typeLower ||
                "tiro de esquina" in typeLower ||
                "saque de esquina" in typeLower
        }

        if (textLower.isBlank()) return false
        if (nonCornerKeywords.any { it in textLower }) return false
        return textLower.startsWith("corner,") ||
            textLower.startsWith("corner kick") ||
            textLower.startsWith("tiro de esquina") ||
            textLower.startsWith("saque de esquina")
    }

    /**
     * Cuenta los tiros de esquina oficiales ejecutados por equipo (`team.id`) a partir de
     * `keyEvents` y `details` (deduplicando por id o reloj/equipo).
     * Retorna null si ESPN no publicó acciones de córner en esos arreglos para este encuentro.
     */
    private fun countOfficialCornersFromJson(
        keyEvents: JSONArray?,
        details: JSONArray?,
        homeId: String,
        awayId: String
    ): Pair<Int, Int>? {
        if (homeId.isBlank() && awayId.isBlank()) return null
        val seenIds = mutableSetOf<String>()
        val seenSlots = mutableSetOf<String>()
        var homeCorners = 0
        var awayCorners = 0

        fun extractStoppage(display: String): Int =
            Regex("\\+\\s*(\\d+)").find(display)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0

        fun processArray(arr: JSONArray?) {
            if (arr == null) return
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val isScoring = obj.optBoolean("scoringPlay", false)
                val isCard = obj.optBoolean("yellowCard", false) || obj.optBoolean("redCard", false)
                if (isScoring || isCard) continue

                val typeText = obj.optJSONObject("type")?.optString("text").orEmpty()
                val rawText = obj.optString("text")
                if (!isOfficialCornerAction(typeText, rawText, isScoring)) continue

                val teamId = obj.optJSONObject("team")?.optString("id").orEmpty()
                    .ifBlank { obj.optString("teamId") }
                if (teamId.isBlank()) continue
                val isHome = when {
                    homeId.isNotBlank() && teamId == homeId -> true
                    awayId.isNotBlank() && teamId == awayId -> false
                    else -> continue
                }

                val eventId = obj.optString("id").trim()
                if (eventId.isNotBlank() && !seenIds.add(eventId)) continue

                val clock = obj.optJSONObject("clock")
                val clockDisp = clock?.optString("displayValue").orEmpty().trim()
                val clockSec = clock?.optDouble("value", Double.NaN) ?: Double.NaN
                val minVal = extractMinute(clockDisp, if (clockSec.isNaN()) 0.0 else clockSec)
                val stoppage = extractStoppage(clockDisp)
                val secBucket = if (!clockSec.isNaN() && clockSec > 0.0) clockSec.roundToInt() else -1
                val slotKey = if (secBucket > 0) {
                    "${teamId}_${secBucket}"
                } else {
                    "${teamId}_${minVal}_${stoppage}_${i}"
                }
                val crossSourceKey = "${teamId}_${minVal}_${stoppage}"
                // Avoid double-counting the exact same corner when ESPN lists it in both keyEvents and details
                if (arr === details && crossSourceKey in seenSlots) continue
                seenSlots.add(crossSourceKey)
                if (!seenSlots.add(slotKey) && secBucket > 0) continue

                if (isHome) homeCorners++ else awayCorners++
            }
        }

        processArray(keyEvents)
        processArray(details)

        return if (homeCorners + awayCorners > 0) homeCorners to awayCorners else null
    }

    private fun parseCompetitorStats(
        home: JSONObject,
        away: JSONObject,
        competitionDetails: JSONArray? = null,
        homeId: String = "",
        awayId: String = ""
    ): List<MatchStatItem> {
        val hArr = home.optJSONArray("statistics")
        val aArr = away.optJSONArray("statistics")
        val hMap = mutableMapOf<String, String>()
        val aMap = mutableMapOf<String, String>()

        if (hArr != null) {
            for (i in 0 until hArr.length()) {
                val s = hArr.optJSONObject(i) ?: continue
                val key = canonicalStatKey(s.optString("name"))
                val value = normalizeStatDisplayValue(key, s.optString("displayValue"), s.optDouble("value", Double.NaN))
                if (key.isNotBlank() && value.isNotBlank()) hMap[key] = value
            }
        }
        if (aArr != null) {
            for (i in 0 until aArr.length()) {
                val s = aArr.optJSONObject(i) ?: continue
                val key = canonicalStatKey(s.optString("name"))
                val value = normalizeStatDisplayValue(key, s.optString("displayValue"), s.optDouble("value", Double.NaN))
                if (key.isNotBlank() && value.isNotBlank()) aMap[key] = value
            }
        }

        // Prioritize official executed corner kicks from details[] over raw wonCorners when available
        val officialCorners = countOfficialCornersFromJson(
            keyEvents = null,
            details = competitionDetails,
            homeId = homeId,
            awayId = awayId
        )
        if (officialCorners != null) {
            hMap["wonCorners"] = officialCorners.first.toString()
            aMap["wonCorners"] = officialCorners.second.toString()
        }

        if (hMap.isEmpty() && aMap.isEmpty()) return emptyList()
        return buildOrderedStatItems(hMap, aMap)
    }

    private fun parseMergedSummaryStats(
        root: JSONObject,
        headerComp: JSONObject,
        homeComp: JSONObject,
        awayComp: JSONObject,
        homeId: String,
        awayId: String,
        events: List<MatchEvent>,
        homeScore: Int,
        awayScore: Int
    ): List<MatchStatItem> {
        val hMap = mutableMapOf<String, String>()
        val aMap = mutableMapOf<String, String>()

        fun mergePair(rawKey: String, rawDisplay: String, map: MutableMap<String, String>, rawNumeric: Double = Double.NaN) {
            val key = canonicalStatKey(rawKey)
            val newVal = normalizeStatDisplayValue(key, rawDisplay, rawNumeric)
            if (key.isBlank() || newVal.isBlank()) return
            val existingNum = map[key]?.replace("%", "")?.replace(",", ".")?.trim()?.toFloatOrNull() ?: -1f
            val newNum = newVal.replace("%", "").replace(",", ".").trim().toFloatOrNull() ?: 0f
            if (key !in map || (existingNum <= 0f && newNum > 0f) || (newNum > existingNum && existingNum >= 0f)) {
                map[key] = newVal
            }
        }

        // 1. boxscore.teams
        val teams = root.optJSONObject("boxscore")?.optJSONArray("teams")
        if (teams != null && teams.length() >= 2) {
            for (i in 0 until teams.length()) {
                val tObj = teams.optJSONObject(i) ?: continue
                val tId = tObj.optJSONObject("team")?.optString("id").orEmpty()
                val statsArr = tObj.optJSONArray("statistics") ?: continue
                val targetMap = if (tId == homeId || (i == 0 && tId != awayId)) hMap else aMap
                for (j in 0 until statsArr.length()) {
                    val st = statsArr.optJSONObject(j) ?: continue
                    mergePair(st.optString("name"), st.optString("displayValue"), targetMap, st.optDouble("value", Double.NaN))
                }
            }
        }

        // 2. header.competitions[0].competitors[].statistics
        homeComp.optJSONArray("statistics")?.let { arr ->
            for (i in 0 until arr.length()) {
                val st = arr.optJSONObject(i) ?: continue
                mergePair(st.optString("name"), st.optString("displayValue"), hMap, st.optDouble("value", Double.NaN))
            }
        }
        awayComp.optJSONArray("statistics")?.let { arr ->
            for (i in 0 until arr.length()) {
                val st = arr.optJSONObject(i) ?: continue
                mergePair(st.optString("name"), st.optString("displayValue"), aMap, st.optDouble("value", Double.NaN))
            }
        }

        // 3. Aggregate player stats from rosters[] in case team-level boxscore stayed at 0
        val rosters = root.optJSONArray("rosters")
        if (rosters != null) {
            val keysToSum = listOf(
                "totalShots", "shotsOnTarget", "foulsCommitted",
                "yellowCards", "redCards", "saves",
                "accuratePasses", "totalPasses", "totalTackles", "offsides"
            )
            for (i in 0 until rosters.length()) {
                val r = rosters.optJSONObject(i) ?: continue
                val tId = r.optJSONObject("team")?.optString("id").orEmpty()
                val isHomeRoster = tId == homeId || (i == 0 && tId != awayId)
                val targetMap = if (isHomeRoster) hMap else aMap
                val rosterArr = r.optJSONArray("roster") ?: continue
                val sums = mutableMapOf<String, Int>()
                for (j in 0 until rosterArr.length()) {
                    val p = rosterArr.optJSONObject(j) ?: continue
                    val pStats = p.optJSONArray("stats") ?: continue
                    for (k in 0 until pStats.length()) {
                        val st = pStats.optJSONObject(k) ?: continue
                        val sName = st.optString("name")
                        if (sName in keysToSum) {
                            val v = st.optDouble("value", Double.NaN)
                            val n = if (!v.isNaN()) v.toInt() else st.optString("displayValue").toIntOrNull() ?: 0
                            if (n > 0) sums[sName] = (sums[sName] ?: 0) + n
                        }
                    }
                }
                sums.forEach { (k, total) ->
                    if (total > 0) mergePair(k, total.toString(), targetMap)
                }
            }
        }

        // 4. Prioritize official executed corner kicks from keyEvents[] / details[] over raw wonCorners
        val officialCorners = countOfficialCornersFromJson(
            keyEvents = root.optJSONArray("keyEvents"),
            details = headerComp.optJSONArray("details"),
            homeId = homeId,
            awayId = awayId
        )
        if (officialCorners != null) {
            hMap["wonCorners"] = officialCorners.first.toString()
            aMap["wonCorners"] = officialCorners.second.toString()
        }

        // 5. Derive missing live counts from parsedEvents (or goals) when boxscore returns 0s
        if (events.isNotEmpty() || homeScore > 0 || awayScore > 0) {
            val boxscoreHasCorners = ((hMap["wonCorners"]?.toIntOrNull() ?: 0) + (aMap["wonCorners"]?.toIntOrNull() ?: 0)) > 0
            fun applyEventCounts(isHomeSide: Boolean, map: MutableMap<String, String>, goalsCount: Int) {
                val sideEvents = events.filter { it.isHome == isHomeSide }
                val shots = sideEvents.count {
                    it.kind == EventKind.SHOT || it.kind == EventKind.GOAL || it.kind == EventKind.PENALTY_GOAL
                }.coerceAtLeast(goalsCount)
                val corners = sideEvents.count { it.kind == EventKind.CORNER }
                val fouls = sideEvents.count { it.kind == EventKind.FOUL }
                val offsides = sideEvents.count { it.kind == EventKind.OFFSIDE }
                val yellows = sideEvents.count { it.kind == EventKind.YELLOW_CARD }
                val reds = sideEvents.count { it.kind == EventKind.RED_CARD }
                if (shots > 0) mergePair("totalShots", shots.toString(), map)
                if (goalsCount > 0) mergePair("shotsOnTarget", goalsCount.toString(), map)
                // Never inflate official or boxscore corners with commentary counts; use only as last-resort fallback when 0-0
                if (officialCorners == null && !boxscoreHasCorners && corners > 0) {
                    mergePair("wonCorners", corners.toString(), map)
                }
                if (fouls > 0) mergePair("foulsCommitted", fouls.toString(), map)
                if (offsides > 0) mergePair("offsides", offsides.toString(), map)
                if (yellows > 0) mergePair("yellowCards", yellows.toString(), map)
                if (reds > 0) mergePair("redCards", reds.toString(), map)
            }
            applyEventCounts(true, hMap, homeScore)
            applyEventCounts(false, aMap, awayScore)
        }

        // 6. Derive passPct from accuratePasses / totalPasses if passPct wasn't reported directly
        fun derivePassPctIfMissing(map: MutableMap<String, String>) {
            val existing = map["passPct"]?.replace("%", "")?.trim()?.toFloatOrNull() ?: 0f
            if (existing > 0f) return
            val acc = map["accuratePasses"]?.toFloatOrNull() ?: 0f
            val tot = map["totalPasses"]?.toFloatOrNull() ?: 0f
            if (acc > 0f && tot >= acc) {
                val pct = ((acc / tot) * 100f).roundToInt().coerceIn(0, 100)
                map["passPct"] = "$pct%"
            }
        }
        derivePassPctIfMissing(hMap)
        derivePassPctIfMissing(aMap)

        // Ensure symmetric keys when one side has a roster/event-derived stat and the other is absent
        val allKeys = (hMap.keys + aMap.keys).toList()
        for (k in allKeys) {
            hMap.putIfAbsent(k, "0")
            aMap.putIfAbsent(k, "0")
        }

        val items = buildOrderedStatItems(hMap, aMap)
        val possItem = items.firstOrNull { it.key == "possessionPct" }
        val hasRealPossession = possItem != null && (possItem.homeValue > 0f || possItem.awayValue > 0f)
        // If ESPN doesn't publish live possession/pass telemetry (0% - 0% for that league), hide empty 0-0 rows
        return if (!hasRealPossession) {
            items.filter { it.homeValue > 0f || it.awayValue > 0f }
        } else {
            items
        }
    }

    private fun buildOrderedStatItems(
        hMap: Map<String, String>,
        aMap: Map<String, String>
    ): List<MatchStatItem> {
        val orderedKeys = listOf(
            "possessionPct" to "Posesión (%)",
            "shotsOnTarget" to "Disparos al Arco",
            "totalShots" to "Disparos Totales",
            "wonCorners" to "Tiros de Esquina",
            "foulsCommitted" to "Faltas Cometidas",
            "accuratePasses" to "Pases Precisos",
            "passPct" to "Precisión de Pases (%)",
            "offsides" to "Fueras de Juego",
            "saves" to "Atajadas",
            "totalTackles" to "Entradas / Quites",
            "interceptions" to "Intercepciones",
            "yellowCards" to "Tarjetas Amarillas",
            "redCards" to "Tarjetas Rojas"
        )

        val result = mutableListOf<MatchStatItem>()
        for ((key, label) in orderedKeys) {
            val hv = hMap[key]
            val av = aMap[key]
            if (hv != null && av != null) {
                if (key.contains("Pct")) {
                    val (displayH, hNum) = formatPercentageStat(hv, Double.NaN, key)
                    val (displayA, aNum) = formatPercentageStat(av, Double.NaN, key)
                    result.add(MatchStatItem(key, label, displayH, displayA, hNum, aNum))
                } else {
                    val hNum = hv.replace("%", "").replace(",", ".").trim().toFloatOrNull() ?: 0f
                    val aNum = av.replace("%", "").replace(",", ".").trim().toFloatOrNull() ?: 0f
                    result.add(MatchStatItem(key, label, hv, av, hNum, aNum))
                }
            }
        }

        // Derived shooting accuracy if shots exist
        val hTotalShots = hMap["totalShots"]?.toFloatOrNull() ?: 0f
        val aTotalShots = aMap["totalShots"]?.toFloatOrNull() ?: 0f
        val hOnTarget = hMap["shotsOnTarget"]?.toFloatOrNull() ?: 0f
        val aOnTarget = aMap["shotsOnTarget"]?.toFloatOrNull() ?: 0f
        if (hTotalShots > 0f || aTotalShots > 0f) {
            val hEff = if (hTotalShots > 0f) ((hOnTarget / hTotalShots) * 100f).roundToInt() else 0
            val aEff = if (aTotalShots > 0f) ((aOnTarget / aTotalShots) * 100f).roundToInt() else 0
            result.add(
                MatchStatItem(
                    key = "shotAccuracyDerived",
                    label = "Efectividad de Remate",
                    homeDisplay = "$hEff%",
                    awayDisplay = "$aEff%",
                    homeValue = hEff.toFloat(),
                    awayValue = aEff.toFloat()
                )
            )
        }

        return result
    }

    private fun parseCompetitionDetails(details: JSONArray?, homeId: String): List<MatchEvent> {
        if (details == null) return emptyList()
        val list = mutableListOf<MatchEvent>()
        for (i in 0 until details.length()) {
            val d = details.optJSONObject(i) ?: continue
            val clock = d.optJSONObject("clock")
            val rawMinDisp = clock?.optString("displayValue").orEmpty().trim()
            val minVal = extractMinute(rawMinDisp, clock?.optDouble("value", 0.0) ?: 0.0)
            val minDisp = when {
                rawMinDisp.contains("'") -> rawMinDisp
                rawMinDisp.isNotBlank() && rawMinDisp.all { it.isDigit() || it == '+' } -> "$rawMinDisp'"
                rawMinDisp.isNotBlank() -> rawMinDisp
                minVal > 0 -> "${minVal}'"
                else -> "0'"
            }
            val teamId = d.optJSONObject("team")?.optString("id").orEmpty()
                .ifBlank { d.optString("teamId") }
            val isHome = teamId == homeId

            val typeText = d.optJSONObject("type")?.optString("text").orEmpty()
            val typeLower = typeText.lowercase(Locale.US)
            val isOwnGoal = d.optBoolean("ownGoal", false) || "own goal" in typeLower
            val isPenalty = d.optBoolean("penaltyKick", false) || "penalty" in typeLower
            val isGoal = d.optBoolean("scoringPlay", false) && "missed" !in typeLower && "saved" !in typeLower
            val isRed = d.optBoolean("redCard", false) ||
                "red card" in typeLower ||
                "second yellow" in typeLower
            val isYellow = d.optBoolean("yellowCard", false) && !isRed

            val kind = when {
                isOwnGoal -> EventKind.OWN_GOAL
                isGoal && isPenalty -> EventKind.PENALTY_GOAL
                isGoal -> EventKind.GOAL
                isRed -> EventKind.RED_CARD
                isYellow -> EventKind.YELLOW_CARD
                else -> classifyEventText(typeText)
            }

            val athlete = d.optJSONArray("athletesInvolved")?.optJSONObject(0)
            val player = athlete?.optString("displayName").orEmpty()
                .ifBlank { athlete?.optString("shortName").orEmpty() }
                .ifBlank { athlete?.optString("fullName").orEmpty() }

            val detail = translateEventType(kind, typeText)
            list.add(
                MatchEvent(
                    id = "det_${i}_${minDisp}",
                    minuteDisplay = minDisp,
                    minuteValue = minVal,
                    kind = kind,
                    teamId = teamId,
                    isHome = isHome,
                    playerName = player,
                    detailText = detail,
                    isKeyEvent = kind in setOf(
                        EventKind.GOAL,
                        EventKind.PENALTY_GOAL,
                        EventKind.OWN_GOAL,
                        EventKind.RED_CARD
                    )
                )
            )
        }
        return list.sortedByDescending { it.minuteValue }
    }

    private fun parseAllSummaryEvents(
        root: JSONObject,
        headerComp: JSONObject,
        homeId: String,
        awayId: String,
        homeName: String,
        homeShortName: String,
        awayName: String,
        awayShortName: String
    ): List<MatchEvent> {
        data class SortableSoccerEvent(
            val minuteValue: Int,
            val stoppageExtra: Int,
            val recencyOrder: Int,
            val event: MatchEvent
        )

        fun extractStoppageExtra(display: String): Int {
            val match = Regex("\\+\\s*(\\d+)").find(display) ?: return 0
            return match.groupValues.getOrNull(1)?.toIntOrNull() ?: 0
        }

        val sortableEvents = mutableListOf<SortableSoccerEvent>()
        val seenKeys = mutableSetOf<String>()
        val majorEventSlots = mutableSetOf<String>()

        fun resolveIsHome(teamId: String, text: String): Pair<String, Boolean> {
            if (teamId.isNotBlank()) {
                return teamId to (teamId == homeId)
            }
            val mentionsHome = (homeName.isNotBlank() && text.contains(homeName, ignoreCase = true)) ||
                (homeShortName.isNotBlank() && text.contains(homeShortName, ignoreCase = true))
            val mentionsAway = (awayName.isNotBlank() && text.contains(awayName, ignoreCase = true)) ||
                (awayShortName.isNotBlank() && text.contains(awayShortName, ignoreCase = true))
            return when {
                mentionsAway && !mentionsHome -> awayId to false
                mentionsHome && !mentionsAway -> homeId to true
                mentionsAway -> awayId to false
                else -> "" to true
            }
        }

        // 1. KeyEvents (richest structured events)
        val keyEvents = root.optJSONArray("keyEvents")
        if (keyEvents != null) {
            for (i in 0 until keyEvents.length()) {
                val ke = keyEvents.optJSONObject(i) ?: continue
                val clock = ke.optJSONObject("clock")
                val minDisp = clock?.optString("displayValue").orEmpty()
                val minVal = extractMinute(minDisp, clock?.optDouble("value", 0.0) ?: 0.0)
                val stoppage = extractStoppageExtra(minDisp)
                val rawTeamId = ke.optJSONObject("team")?.optString("id").orEmpty()
                val typeText = ke.optJSONObject("type")?.optString("text").orEmpty()
                val rawText = ke.optString("text")
                val isScoring = ke.optBoolean("scoringPlay", false)

                val kind = when {
                    rawText.contains("own goal", true) -> EventKind.OWN_GOAL
                    isScoring && rawText.contains("penalty", true) -> EventKind.PENALTY_GOAL
                    isScoring -> EventKind.GOAL
                    else -> classifyEventText("$typeText $rawText")
                }

                val participantsArr = ke.optJSONArray("participants")
                val player = participantsArr
                    ?.optJSONObject(0)
                    ?.optJSONObject("athlete")
                    ?.optString("displayName")
                    .orEmpty()
                val secondaryPlayer = participantsArr
                    ?.optJSONObject(1)
                    ?.optJSONObject("athlete")
                    ?.optString("displayName")
                    .orEmpty()
                    .ifBlank { extractSecondaryPlayerFromText(kind, rawText) }

                val (resolvedTeamId, isHome) = if (kind == EventKind.KICKOFF_OR_STATUS && rawTeamId.isBlank()) {
                    "" to true
                } else {
                    resolveIsHome(rawTeamId, rawText)
                }
                val dedupKey = "${minVal}_${stoppage}_${kind}_${player.ifBlank { typeText }}"
                if (seenKeys.add(dedupKey)) {
                    if (kind in setOf(
                            EventKind.GOAL,
                            EventKind.PENALTY_GOAL,
                            EventKind.OWN_GOAL,
                            EventKind.YELLOW_CARD,
                            EventKind.RED_CARD,
                            EventKind.SUBSTITUTION
                        )
                    ) {
                        majorEventSlots.add("${minVal}_${stoppage}_${kind}_${isHome}")
                    }
                    val sideLabel = when {
                        kind == EventKind.KICKOFF_OR_STATUS && resolvedTeamId.isBlank() -> ""
                        isHome -> homeShortName
                        else -> awayShortName
                    }
                    sortableEvents.add(
                        SortableSoccerEvent(
                            minuteValue = minVal,
                            stoppageExtra = stoppage,
                            recencyOrder = 10_000 + i,
                            event = MatchEvent(
                                id = "ke_$i",
                                minuteDisplay = minDisp.ifBlank { "${minVal}'" },
                                minuteValue = minVal,
                                kind = kind,
                                teamId = resolvedTeamId,
                                isHome = isHome,
                                playerName = player,
                                detailText = translateEventDescription(kind, typeText, rawText, sideLabel),
                                isKeyEvent = kind != EventKind.KICKOFF_OR_STATUS,
                                secondaryPlayerName = secondaryPlayer
                            )
                        )
                    )
                }
            }
        }

        // 2. Fallback/supplement with header.competitions[0].details
        val headerDetails = parseCompetitionDetails(headerComp.optJSONArray("details"), homeId)
        headerDetails.forEachIndexed { idx, d ->
            val stoppage = extractStoppageExtra(d.minuteDisplay)
            val dedupKey = "${d.minuteValue}_${stoppage}_${d.kind}_${d.playerName.ifBlank { d.detailText }}"
            if (seenKeys.add(dedupKey)) {
                val isMajor = d.kind in setOf(
                    EventKind.GOAL,
                    EventKind.PENALTY_GOAL,
                    EventKind.OWN_GOAL,
                    EventKind.YELLOW_CARD,
                    EventKind.RED_CARD,
                    EventKind.SUBSTITUTION
                )
                if (isMajor) {
                    majorEventSlots.add("${d.minuteValue}_${stoppage}_${d.kind}_${d.isHome}")
                }
                sortableEvents.add(
                    SortableSoccerEvent(
                        minuteValue = d.minuteValue,
                        stoppageExtra = stoppage,
                        recencyOrder = 5_000 + idx,
                        event = d.copy(isKeyEvent = isMajor)
                    )
                )
            }
        }

        // 3. Commentary (play-by-play shots, corners, dangerous attacks, fouls, offsides for live graphical pitch!)
        val commentary = root.optJSONArray("commentary")
        if (commentary != null && commentary.length() > 0) {
            // Detect whether ESPN returns commentary chronological (oldest->newest) or reverse-chronological
            val firstObj = commentary.optJSONObject(0)?.optJSONObject("time")
            val lastObj = commentary.optJSONObject(commentary.length() - 1)?.optJSONObject("time")
            val firstKey = extractMinute(firstObj?.optString("displayValue").orEmpty(), firstObj?.optDouble("value", 0.0) ?: 0.0) * 100 +
                extractStoppageExtra(firstObj?.optString("displayValue").orEmpty())
            val lastKey = extractMinute(lastObj?.optString("displayValue").orEmpty(), lastObj?.optDouble("value", 0.0) ?: 0.0) * 100 +
                extractStoppageExtra(lastObj?.optString("displayValue").orEmpty())
            val isReverseOrdered = firstKey > lastKey

            for (i in 0 until commentary.length()) {
                val c = commentary.optJSONObject(i) ?: continue
                val timeObj = c.optJSONObject("time")
                val minDisp = timeObj?.optString("displayValue").orEmpty()
                val minVal = extractMinute(minDisp, timeObj?.optDouble("value", 0.0) ?: 0.0)
                val stoppage = extractStoppageExtra(minDisp)
                val text = c.optString("text")
                if (text.isBlank()) continue

                val play = c.optJSONObject("play")
                val playType = play?.optJSONObject("type")?.optString("text").orEmpty()
                val rawTeamId = play?.optJSONObject("team")?.optString("id").orEmpty()
                    .ifBlank { c.optJSONObject("team")?.optString("id").orEmpty() }
                val kind = classifyEventText("$playType $text")

                val (resolvedTeamId, isHome) = if (kind == EventKind.KICKOFF_OR_STATUS && rawTeamId.isBlank()) {
                    "" to true
                } else {
                    resolveIsHome(rawTeamId, text)
                }

                // Skip commentary duplicates for goals/cards/subs already provided cleanly by keyEvents/details
                val slotKey = "${minVal}_${stoppage}_${kind}_${isHome}"
                if (slotKey in majorEventSlots) continue

                val player = play?.optJSONArray("participants")
                    ?.optJSONObject(0)
                    ?.optJSONObject("athlete")
                    ?.optString("displayName")
                    .orEmpty()
                    .ifBlank {
                        c.optJSONArray("participants")
                            ?.optJSONObject(0)
                            ?.optJSONObject("athlete")
                            ?.optString("displayName")
                            .orEmpty()
                    }

                val seq = c.optInt("sequence", -1)
                val naturalRecency = when {
                    seq >= 0 -> seq
                    isReverseOrdered -> commentary.length() - i
                    else -> i
                }

                val dedupKey = "${minVal}_${stoppage}_${kind}_comm_$i"
                if (seenKeys.add(dedupKey)) {
                    sortableEvents.add(
                        SortableSoccerEvent(
                            minuteValue = minVal,
                            stoppageExtra = stoppage,
                            recencyOrder = 20_000 + naturalRecency,
                            event = MatchEvent(
                                id = "comm_$i",
                                minuteDisplay = minDisp.ifBlank { "${minVal}'" },
                                minuteValue = minVal,
                                kind = kind,
                                teamId = resolvedTeamId,
                                isHome = isHome,
                                playerName = player,
                                detailText = translateCommentaryText(kind, text)
                            )
                        )
                    )
                }
            }
        }

        val sorted = sortableEvents
            .sortedWith(
                compareByDescending<SortableSoccerEvent> { it.minuteValue }
                    .thenByDescending { it.stoppageExtra }
                    .thenByDescending { it.recencyOrder }
            )
            .map { it.event }

        // Keep all key tactical events and top recent entries without dropping newest attacking plays
        return if (sorted.size <= 65) {
            sorted
        } else {
            val newestHead = sorted.take(15)
            val rest = sorted.drop(15).filter { it.kind != EventKind.OTHER }
            (newestHead + rest).take(65)
        }
    }

    private fun extractSecondaryPlayerFromText(kind: EventKind, rawText: String): String {
        if (rawText.isBlank()) return ""
        return when (kind) {
            EventKind.GOAL, EventKind.PENALTY_GOAL -> {
                val assistMatch = Regex("Assisted by\\s+([^.,;()]+)", RegexOption.IGNORE_CASE).find(rawText)
                    ?: Regex("Asistencia de\\s+([^.,;()]+)", RegexOption.IGNORE_CASE).find(rawText)
                assistMatch?.groupValues?.getOrNull(1)?.trim().orEmpty()
            }
            EventKind.SUBSTITUTION -> {
                val repMatch = Regex("replaces\\s+([^.,;()]+)", RegexOption.IGNORE_CASE).find(rawText)
                    ?: Regex("for\\s+([^.,;()]+)", RegexOption.IGNORE_CASE).find(rawText)
                    ?: Regex("por\\s+([^.,;()]+)", RegexOption.IGNORE_CASE).find(rawText)
                repMatch?.groupValues?.getOrNull(1)?.trim().orEmpty()
            }
            else -> ""
        }
    }

    private fun parseRosters(rosters: JSONArray?, homeId: String): Pair<TeamLineup?, TeamLineup?> {
        if (rosters == null || rosters.length() == 0) return null to null
        var homeLineup: TeamLineup? = null
        var awayLineup: TeamLineup? = null

        for (i in 0 until rosters.length()) {
            val r = rosters.optJSONObject(i) ?: continue
            val teamObj = r.optJSONObject("team")
            val tId = teamObj?.optString("id").orEmpty()
            val tName = teamObj?.optString("shortDisplayName").orEmpty().ifBlank { teamObj?.optString("displayName").orEmpty() }
            val formation = r.optString("formation").trim()
            val rosterArr = r.optJSONArray("roster") ?: continue

            val players = mutableListOf<LineupPlayer>()
            for (j in 0 until rosterArr.length()) {
                val p = rosterArr.optJSONObject(j) ?: continue
                val athlete = p.optJSONObject("athlete") ?: continue
                val athleteId = athlete.optString("id").orEmpty()
                val pName = athlete.optString("displayName")
                    .ifBlank { athlete.optString("shortName") }
                    .ifBlank { athlete.optString("fullName") }
                val jersey = p.optString("jersey")
                val pos = p.optJSONObject("position")?.optString("abbreviation").orEmpty()
                    .ifBlank { athlete.optJSONObject("position")?.optString("abbreviation").orEmpty() }
                val starter = p.optBoolean("starter", false)
                val formationPlace = p.optString("formationPlace").trim().toIntOrNull()
                    ?: p.optInt("formationPlace", 0)
                val subbedIn = p.optBoolean("subbedIn", false)
                val subbedOut = p.optBoolean("subbedOut", false)

                var mGoals = 0
                var mAssists = 0
                var mShots = 0
                var mShotsOnTarget = 0
                var mSaves = 0
                var mYellows = 0
                var mReds = 0
                var mFoulsCommitted = 0
                var mFoulsSuffered = 0

                val pStats = p.optJSONArray("stats")
                if (pStats != null) {
                    for (sIdx in 0 until pStats.length()) {
                        val st = pStats.optJSONObject(sIdx) ?: continue
                        val stName = st.optString("name").lowercase()
                        val stVal = st.optDouble("value", Double.NaN)
                        if (stVal.isNaN()) continue
                        val intVal = stVal.toInt()
                        when (stName) {
                            "totalgoals", "goals" -> mGoals = intVal
                            "goalassists", "assists" -> mAssists = intVal
                            "totalshots", "shots" -> mShots = intVal
                            "shotsontarget" -> mShotsOnTarget = intVal
                            "saves" -> mSaves = intVal
                            "yellowcards" -> mYellows = intVal
                            "redcards" -> mReds = intVal
                            "foulscommitted" -> mFoulsCommitted = intVal
                            "foulssuffered" -> mFoulsSuffered = intVal
                        }
                    }
                }

                if (pName.isNotBlank()) {
                    players.add(
                        LineupPlayer(
                            name = pName,
                            jersey = jersey,
                            position = pos,
                            isStarter = starter,
                            athleteId = athleteId,
                            formationPlace = formationPlace,
                            subbedIn = subbedIn,
                            subbedOut = subbedOut,
                            matchGoals = mGoals,
                            matchAssists = mAssists,
                            matchShots = mShots,
                            matchShotsOnTarget = mShotsOnTarget,
                            matchSaves = mSaves,
                            matchYellowCards = mYellows,
                            matchRedCards = mReds,
                            matchFoulsCommitted = mFoulsCommitted,
                            matchFoulsSuffered = mFoulsSuffered
                        )
                    )
                }
            }

            if (players.isNotEmpty() || formation.isNotBlank()) {
                val hasOfficialStarters = players.any { it.isStarter }
                val lineup = TeamLineup(
                    teamId = tId,
                    teamName = tName,
                    formation = formation,
                    players = players,
                    isConfirmedOfficial = hasOfficialStarters
                )
                if (tId == homeId || (r.optString("homeAway") == "home")) {
                    homeLineup = lineup
                } else {
                    awayLineup = lineup
                }
            }
        }
        return homeLineup to awayLineup
    }

    private fun parseStandings(body: String): List<StandingRow> {
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return emptyList()
        val rows = mutableListOf<StandingRow>()
        val children = root.optJSONArray("children")
        if (children != null && children.length() > 0) {
            for (cIdx in 0 until children.length()) {
                val child = children.optJSONObject(cIdx) ?: continue
                val groupName = child.optString("name")
                val entries = child.optJSONObject("standings")?.optJSONArray("entries") ?: continue
                parseStandingEntries(entries, groupName, rows)
            }
        } else {
            val entries = root.optJSONObject("standings")?.optJSONArray("entries")
            if (entries != null) {
                parseStandingEntries(entries, "", rows)
            }
        }
        return rows.sortedBy { it.rank }
    }

    private fun parseSummaryEmbeddedStandings(root: JSONObject): List<StandingRow> {
        val out = mutableListOf<StandingRow>()
        val standingsObj = root.optJSONObject("standings") ?: return out
        val groups = standingsObj.optJSONArray("groups")
        if (groups != null && groups.length() > 0) {
            for (gIdx in 0 until groups.length()) {
                val grp = groups.optJSONObject(gIdx) ?: continue
                val groupName = grp.optString("header").ifBlank { grp.optString("name") }
                val entries = grp.optJSONObject("standings")?.optJSONArray("entries")
                    ?: grp.optJSONArray("entries")
                    ?: continue
                parseStandingEntries(entries, groupName, out)
            }
        }
        val directEntries = standingsObj.optJSONArray("entries")
            ?: standingsObj.optJSONObject("standings")?.optJSONArray("entries")
        if (directEntries != null) {
            parseStandingEntries(directEntries, "", out)
        }
        return out
    }

    private fun extractCompetitorLeadersArray(compObj: JSONObject?, teamId: String): JSONArray? {
        val competitors = compObj?.optJSONArray("competitors") ?: return null
        for (i in 0 until competitors.length()) {
            val c = competitors.optJSONObject(i) ?: continue
            val cId = c.optString("id").ifBlank { c.optJSONObject("team")?.optString("id").orEmpty() }
            if (cId == teamId) {
                return c.optJSONArray("leaders")
            }
        }
        return null
    }

    private fun parseStandingEntries(
        entries: JSONArray,
        groupName: String,
        out: MutableList<StandingRow>
    ) {
        for (i in 0 until entries.length()) {
            val e = entries.optJSONObject(i) ?: continue
            val team = e.optJSONObject("team") ?: continue
            val teamId = team.optString("id")
            val teamName = team.optString("displayName").ifBlank { team.optString("name") }
            val shortName = team.optString("shortDisplayName").ifBlank { teamName }
            val logoUrl = team.optJSONArray("logos")?.optJSONObject(0)?.optString("href").orEmpty()

            val statsMap = mutableMapOf<String, Double>()
            var parsedForm = ""
            val statsArr = e.optJSONArray("stats")
            if (statsArr != null) {
                for (j in 0 until statsArr.length()) {
                    val s = statsArr.optJSONObject(j) ?: continue
                    val name = s.optString("name")
                    val abbr = s.optString("abbreviation").lowercase()
                    if (name.equals("form", true) || abbr == "form") {
                        val rawForm = s.optString("displayValue").ifBlank { s.optString("summary") }
                        if (rawForm.isNotBlank()) {
                            parsedForm = normalizeFormToSpanishVed(rawForm)
                        }
                    }
                    val v = s.optDouble("value", Double.NaN)
                    if (name.isNotBlank() && !v.isNaN()) {
                        statsMap[name] = v
                    }
                }
            }

            val noteObj = e.optJSONObject("note")
            val noteDesc = noteObj?.optString("description").orEmpty().trim()
            val noteColor = noteObj?.optString("color").orEmpty().trim()

            val rank = (statsMap["rank"] ?: (i + 1).toDouble()).toInt()
            val rankChange = (statsMap["rankChange"] ?: 0.0).toInt()
            val played = (statsMap["gamesPlayed"] ?: 0.0).toInt()
            val wins = (statsMap["wins"] ?: 0.0).toInt()
            val draws = (statsMap["ties"] ?: 0.0).toInt()
            val losses = (statsMap["losses"] ?: 0.0).toInt()
            val gf = (statsMap["pointsFor"] ?: 0.0).toInt()
            val gc = (statsMap["pointsAgainst"] ?: 0.0).toInt()
            val dg = (statsMap["pointDifferential"] ?: (gf - gc).toDouble()).toInt()
            val pts = (statsMap["points"] ?: (wins * 3 + draws).toDouble()).toInt()

            out.add(
                StandingRow(
                    rank = rank,
                    teamId = teamId,
                    teamName = teamName,
                    shortName = shortName,
                    logoUrl = logoUrl,
                    played = played,
                    wins = wins,
                    draws = draws,
                    losses = losses,
                    goalsFor = gf,
                    goalsAgainst = gc,
                    goalDiff = dg,
                    points = pts,
                    form = parsedForm,
                    groupName = groupName,
                    noteDescription = noteDesc,
                    noteColorHex = noteColor,
                    rankChange = rankChange
                )
            )
        }
    }

    private fun normalizeFormToSpanishVed(raw: String): String {
        val sb = StringBuilder()
        raw.uppercase().forEach { ch ->
            when (ch) {
                'W', 'V', 'G' -> sb.append('V')
                'D', 'E', 'T' -> {
                    // ESPN English uses D=Draw, L=Loss; Spanish uses E=Empate, D=Derrota
                    val isEnglishStyle = raw.contains('W', true) || raw.contains('L', true)
                    if (ch == 'D' && isEnglishStyle) sb.append('E')
                    else if (ch == 'T') sb.append('E')
                    else sb.append(ch)
                }
                'L', 'P' -> sb.append('D')
            }
        }
        return sb.toString().takeLast(5)
    }

    private fun isGenericCompetitionLabel(label: String): Boolean {
        val norm = label.trim().lowercase()
        return norm.isBlank() ||
            norm == "todas las ligas" ||
            norm == "all" ||
            norm == "competición" ||
            norm == "regular season" ||
            norm == "temporada regular" ||
            norm == "liga"
    }

    private fun parseTeamScheduleCompletedMatches(
        body: String,
        defaultLeagueSlug: String,
        teamId: String,
        excludeEventId: String
    ): List<Pair<Long, RecentTeamMatch>> {
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return emptyList()
        val events = root.optJSONArray("events") ?: return emptyList()
        val rootTeamDefaultLeague = root.optJSONObject("team")
            ?.optJSONObject("defaultLeague")
            ?.optString("name")
            ?.takeIf { it.isNotBlank() }
        val fallbackLeagueName = SupportedLeagues.bySlug(defaultLeagueSlug).name
            .takeIf { defaultLeagueSlug != "all" && !it.equals("Todas las Ligas", ignoreCase = true) }
            ?: rootTeamDefaultLeague
            ?: ""

        val completed = mutableListOf<Pair<Long, RecentTeamMatch>>()
        for (i in 0 until events.length()) {
            val ev = events.optJSONObject(i) ?: continue
            val evId = ev.optString("id")
            if (evId.isNotBlank() && evId == excludeEventId) continue

            val comp = ev.optJSONArray("competitions")?.optJSONObject(0) ?: continue
            val statusState = comp.optJSONObject("status")?.optJSONObject("type")?.optString("state").orEmpty()
            if (!statusState.equals("post", ignoreCase = true)) continue

            val competitors = comp.optJSONArray("competitors") ?: continue
            if (competitors.length() < 2) continue

            var myComp: JSONObject? = null
            var oppComp: JSONObject? = null
            for (j in 0 until competitors.length()) {
                val c = competitors.optJSONObject(j) ?: continue
                val cTeamId = c.optJSONObject("team")?.optString("id").orEmpty().ifBlank { c.optString("id") }
                if (cTeamId == teamId) {
                    myComp = c
                } else {
                    oppComp = c
                }
            }
            if (myComp == null || oppComp == null) continue

            val myScore = extractCompetitorScore(myComp) ?: continue
            val oppScore = extractCompetitorScore(oppComp) ?: continue
            val isHome = myComp.optString("homeAway") == "home"

            val oppTeamObj = oppComp.optJSONObject("team")
            val oppName = oppTeamObj?.optString("shortDisplayName").orEmpty()
                .ifBlank { oppTeamObj?.optString("displayName").orEmpty() }
                .ifBlank { "Rival" }
            val oppLogo = oppTeamObj?.optJSONArray("logos")?.optJSONObject(0)?.optString("href").orEmpty()
                .ifBlank { oppTeamObj?.optString("logo").orEmpty() }

            val dateIso = ev.optString("date")
            val epochMs = parseIsoMillis(dateIso) ?: 0L
            val (_, dateDisp) = formatIsoToLocal(dateIso, epochMs)

            val evLeagueObj = ev.optJSONObject("league")
            val evLeagueSlug = evLeagueObj?.optString("slug").orEmpty()
            val evLeagueName = evLeagueObj?.optString("shortName").orEmpty()
                .ifBlank { evLeagueObj?.optString("name").orEmpty() }
                .ifBlank { evLeagueObj?.optString("abbreviation").orEmpty() }
            val seasonTypeName = ev.optJSONObject("seasonType")?.optString("name").orEmpty()
            val resolvedCompName = when {
                !isGenericCompetitionLabel(evLeagueName) -> evLeagueName
                evLeagueSlug.isNotBlank() && evLeagueSlug != "all" -> SupportedLeagues.bySlug(evLeagueSlug).name
                !isGenericCompetitionLabel(fallbackLeagueName) -> fallbackLeagueName
                !isGenericCompetitionLabel(seasonTypeName) -> seasonTypeName
                else -> "Liga"
            }

            val resLetter = when {
                myScore > oppScore -> "G"
                myScore == oppScore -> "E"
                else -> "P"
            }

            completed.add(
                epochMs to RecentTeamMatch(
                    eventId = evId,
                    dateDisplay = dateDisp,
                    opponentName = oppName,
                    opponentLogo = oppLogo,
                    isHome = isHome,
                    teamGoals = myScore,
                    opponentGoals = oppScore,
                    resultLetter = resLetter,
                    competitionName = resolvedCompName,
                    dateIso = dateIso
                )
            )
        }
        return completed
    }

    private fun buildRecentFormSummaryFromCompleted(
        completed: List<Pair<Long, RecentTeamMatch>>,
        teamId: String,
        teamName: String
    ): TeamRecentFormSummary? {
        val sortedCompleted = completed
            .distinctBy { (_, rm) ->
                rm.eventId.takeIf { it.isNotBlank() } ?: "${rm.dateDisplay}_${normalizeText(rm.opponentName)}"
            }
            .sortedWith(compareByDescending<Pair<Long, RecentTeamMatch>> { it.first }.thenByDescending { it.second.dateIso })
            .map { it.second }

        val lastMatches = sortedCompleted.take(5)
        if (lastMatches.isEmpty()) return null

        val gf = lastMatches.sumOf { it.teamGoals }
        val gc = lastMatches.sumOf { it.opponentGoals }
        val count = lastMatches.size.toDouble()
        val over25Count = lastMatches.count { it.teamGoals + it.opponentGoals >= 3 }
        val bttsCount = lastMatches.count { it.teamGoals > 0 && it.opponentGoals > 0 }
        val cleanSheetCount = lastMatches.count { it.opponentGoals == 0 }
        val formStr = lastMatches.reversed().joinToString("") { it.resultLetter }

        val homeMatches = sortedCompleted.filter { it.isHome }.take(8)
        val awayMatches = sortedCompleted.filter { !it.isHome }.take(8)

        return TeamRecentFormSummary(
            teamId = teamId,
            teamName = teamName,
            matches = lastMatches,
            totalGoalsScored = gf,
            totalGoalsConceded = gc,
            avgGoalsScored = (gf / count * 100).roundToInt() / 100.0,
            avgGoalsConceded = (gc / count * 100).roundToInt() / 100.0,
            over25RatePct = ((over25Count / count) * 100).roundToInt(),
            bttsRatePct = ((bttsCount / count) * 100).roundToInt(),
            formString = formStr,
            cleanSheetRatePct = ((cleanSheetCount / count) * 100).roundToInt(),
            homeSplit = buildVenueSplitStats(homeMatches),
            awaySplit = buildVenueSplitStats(awayMatches),
            recentHomeMatches = homeMatches,
            recentAwayMatches = awayMatches
        )
    }

    private suspend fun enrichFormWithBoxscoreStats(
        leagueSlug: String,
        teamId: String,
        form: TeamRecentFormSummary?
    ): TeamRecentFormSummary? {
        if (form == null || teamId.isBlank()) return form
        val candidates = (form.matches + form.recentHomeMatches.take(5) + form.recentAwayMatches.take(5))
            .filter { it.eventId.isNotBlank() }
            .distinctBy { it.eventId }
        if (candidates.isEmpty()) return form

        val boxStatsMap = coroutineScope {
            candidates.map { m ->
                async(Dispatchers.IO) {
                    val body = runCatching { fetchSummaryBodyCached(leagueSlug, m.eventId) }.getOrNull()
                    m.eventId to parseBoxscoreShotsAndCorners(body, teamId)
                }
            }.awaitAll().toMap()
        }

        fun applyStats(list: List<RecentTeamMatch>): List<RecentTeamMatch> =
            list.map { m ->
                val stats = boxStatsMap[m.eventId]
                if (stats != null) {
                    m.copy(
                        shotsOnTargetFor = stats.first,
                        shotsOnTargetAgainst = stats.second,
                        cornersFor = stats.third
                    )
                } else m
            }

        val updatedMatches = applyStats(form.matches)
        val updatedHome = applyStats(form.recentHomeMatches)
        val updatedAway = applyStats(form.recentAwayMatches)

        val sotForVals = updatedMatches.mapNotNull { it.shotsOnTargetFor }
        val sotAgVals = updatedMatches.mapNotNull { it.shotsOnTargetAgainst }
        val cornerVals = updatedMatches.mapNotNull { it.cornersFor }

        return form.copy(
            matches = updatedMatches,
            homeSplit = buildVenueSplitStats(updatedHome),
            awaySplit = buildVenueSplitStats(updatedAway),
            avgShotsOnTargetFor = sotForVals.takeIf { it.isNotEmpty() }?.let { (it.average() * 100).roundToInt() / 100.0 },
            avgShotsOnTargetAgainst = sotAgVals.takeIf { it.isNotEmpty() }?.let { (it.average() * 100).roundToInt() / 100.0 },
            avgCornersFor = cornerVals.takeIf { it.isNotEmpty() }?.let { (it.average() * 100).roundToInt() / 100.0 },
            recentHomeMatches = updatedHome,
            recentAwayMatches = updatedAway
        )
    }

    private fun parseBoxscoreShotsAndCorners(
        summaryBody: String?,
        teamId: String
    ): Triple<Int?, Int?, Int?>? {
        if (summaryBody.isNullOrBlank()) return null
        val root = runCatching { JSONObject(summaryBody) }.getOrNull() ?: return null
        val teams = root.optJSONObject("boxscore")?.optJSONArray("teams") ?: return null
        var mySot: Int? = null
        var oppSot: Int? = null
        var myCorners: Int? = null
        var oppTeamId = ""

        for (i in 0 until teams.length()) {
            val tObj = teams.optJSONObject(i) ?: continue
            val tId = tObj.optJSONObject("team")?.optString("id").orEmpty()
            val statsArr = tObj.optJSONArray("statistics") ?: continue
            var sot: Int? = null
            var corners: Int? = null
            for (j in 0 until statsArr.length()) {
                val st = statsArr.optJSONObject(j) ?: continue
                val name = st.optString("name")
                val value = st.optString("displayValue").trim().toIntOrNull()
                    ?: st.optDouble("value", Double.NaN).takeIf { !it.isNaN() }?.toInt()
                when (name) {
                    "shotsOnTarget" -> sot = value
                    "wonCorners" -> corners = value
                }
            }
            if (tId == teamId) {
                mySot = sot
                myCorners = corners
            } else if (tId.isNotBlank()) {
                oppSot = sot
                oppTeamId = tId
            }
        }

        // Prioritize official executed corner kicks from keyEvents / details for this teamId when available
        val headerComp = root.optJSONObject("header")?.optJSONArray("competitions")?.optJSONObject(0)
        val officialCorners = countOfficialCornersFromJson(
            keyEvents = root.optJSONArray("keyEvents"),
            details = headerComp?.optJSONArray("details"),
            homeId = teamId,
            awayId = oppTeamId
        )
        if (officialCorners != null) {
            myCorners = officialCorners.first
        }

        // Fallback: aggregate shotsOnTarget from rosters[] if team boxscore omitted them
        if (mySot == null || oppSot == null) {
            val rosters = root.optJSONArray("rosters")
            if (rosters != null) {
                for (i in 0 until rosters.length()) {
                    val r = rosters.optJSONObject(i) ?: continue
                    val tId = r.optJSONObject("team")?.optString("id").orEmpty()
                    val rosterArr = r.optJSONArray("roster") ?: continue
                    var sotSum = 0
                    var hasAnyStat = false
                    for (j in 0 until rosterArr.length()) {
                        val p = rosterArr.optJSONObject(j) ?: continue
                        val pStats = p.optJSONArray("stats") ?: continue
                        for (k in 0 until pStats.length()) {
                            val st = pStats.optJSONObject(k) ?: continue
                            if (st.optString("name") == "shotsOnTarget") {
                                hasAnyStat = true
                                val v = st.optDouble("value", Double.NaN)
                                val n = if (!v.isNaN()) v.toInt() else st.optString("displayValue").toIntOrNull() ?: 0
                                sotSum += n
                            }
                        }
                    }
                    if (hasAnyStat) {
                        if (tId == teamId && mySot == null) mySot = sotSum
                        else if (tId != teamId && oppSot == null) oppSot = sotSum
                    }
                }
            }
        }

        return if (mySot != null || oppSot != null || myCorners != null) {
            Triple(mySot, oppSot, myCorners)
        } else null
    }

    private fun buildVenueSplitStats(matches: List<RecentTeamMatch>): VenueSplitStats? {
        if (matches.isEmpty()) return null
        val n = matches.size.toDouble()
        val gf = matches.sumOf { it.teamGoals }
        val gc = matches.sumOf { it.opponentGoals }
        val wins = matches.count { it.teamGoals > it.opponentGoals }
        val draws = matches.count { it.teamGoals == it.opponentGoals }
        val losses = matches.count { it.teamGoals < it.opponentGoals }
        val over15 = matches.count { it.teamGoals + it.opponentGoals >= 2 }
        val over25 = matches.count { it.teamGoals + it.opponentGoals >= 3 }
        val btts = matches.count { it.teamGoals > 0 && it.opponentGoals > 0 }
        val cleanSheets = matches.count { it.opponentGoals == 0 }
        val scored = matches.count { it.teamGoals > 0 }
        val sotFor = matches.mapNotNull { it.shotsOnTargetFor }
        val sotAg = matches.mapNotNull { it.shotsOnTargetAgainst }
        val corners = matches.mapNotNull { it.cornersFor }
        return VenueSplitStats(
            matchCount = matches.size,
            wins = wins,
            draws = draws,
            losses = losses,
            avgGoalsFor = (gf / n * 100).roundToInt() / 100.0,
            avgGoalsAgainst = (gc / n * 100).roundToInt() / 100.0,
            over15RatePct = ((over15 / n) * 100).roundToInt(),
            over25RatePct = ((over25 / n) * 100).roundToInt(),
            bttsRatePct = ((btts / n) * 100).roundToInt(),
            cleanSheetRatePct = ((cleanSheets / n) * 100).roundToInt(),
            scoredOver05RatePct = ((scored / n) * 100).roundToInt(),
            avgShotsOnTargetFor = sotFor.takeIf { it.isNotEmpty() }?.let { (it.average() * 100).roundToInt() / 100.0 },
            avgShotsOnTargetAgainst = sotAg.takeIf { it.isNotEmpty() }?.let { (it.average() * 100).roundToInt() / 100.0 },
            avgCornersFor = corners.takeIf { it.isNotEmpty() }?.let { (it.average() * 100).roundToInt() / 100.0 }
        )
    }

    private fun extractCompetitorScore(comp: JSONObject): Int? {
        val scoreObj = comp.optJSONObject("score")
        if (scoreObj != null) {
            val v = scoreObj.optDouble("value", Double.NaN)
            if (!v.isNaN()) return v.toInt()
            return scoreObj.optString("displayValue").toIntOrNull()
        }
        return comp.optString("score").toIntOrNull()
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

    private fun effectiveNowMillis(): Long = System.currentTimeMillis()

    private fun espnYyyyMmDdOffset(daysOffset: Int): String =
        LocalDateWindowHelper.espnYyyyMmDdOffset(effectiveNowMillis(), daysOffset)

    private fun espnYyyyMmOffset(monthsOffset: Int): String =
        LocalDateWindowHelper.espnYyyyMmOffset(effectiveNowMillis(), monthsOffset)

    private fun buildQueryDateParams(leagueSlug: String, option: DateFilterOption): List<String> =
        LocalDateWindowHelper.buildQueryDateParams(leagueSlug, option, effectiveNowMillis())

    private fun filterMatchesForDateOption(
        matches: List<FootballMatch>,
        option: DateFilterOption
    ): List<FootballMatch> =
        LocalDateWindowHelper.filterMatchesForDateOption(matches, option, effectiveNowMillis())

    private fun sortMatchesForDateOption(
        matches: List<FootballMatch>,
        option: DateFilterOption
    ): List<FootballMatch> {
        return when (option) {
            DateFilterOption.PAST_WEEK -> matches.sortedWith(
                compareByDescending<FootballMatch> { it.dateEpochMs }
                    .thenBy { it.leagueName }
            )
            DateFilterOption.YESTERDAY -> matches.sortedWith(
                compareBy<FootballMatch> { if (it.status == MatchStatus.LIVE) 0 else 1 }
                    .thenBy { it.dateEpochMs }
                    .thenBy { it.leagueName }
            )
            DateFilterOption.TOMORROW, DateFilterOption.NEXT_DAYS -> matches.sortedWith(
                compareBy<FootballMatch> { if (it.status == MatchStatus.LIVE) 0 else 1 }
                    .thenBy { it.dateEpochMs }
                    .thenBy { it.leagueName }
            )
            DateFilterOption.TODAY -> matches.sortedWith { a, b ->
                val rankA = when (a.status) {
                    MatchStatus.LIVE -> 0
                    MatchStatus.PRE -> 1
                    MatchStatus.POST -> 2
                }
                val rankB = when (b.status) {
                    MatchStatus.LIVE -> 0
                    MatchStatus.PRE -> 1
                    MatchStatus.POST -> 2
                }
                when {
                    rankA != rankB -> rankA.compareTo(rankB)
                    a.status == MatchStatus.POST -> b.dateEpochMs.compareTo(a.dateEpochMs)
                    else -> a.dateEpochMs.compareTo(b.dateEpochMs)
                }
            }
        }
    }

    private fun parseIsoMillis(dateIso: String): Long? =
        LocalDateWindowHelper.parseUtcIsoToEpochMillis(dateIso)

    private fun formatIsoToLocal(dateIso: String, cachedEpochMs: Long = 0L): Pair<String, String> {
        val epochMs = if (cachedEpochMs > 0L) cachedEpochMs else parseIsoMillis(dateIso) ?: return "--:--" to ""
        return LocalDateWindowHelper.formatEpochToLocal(epochMs)
    }

    private fun extractMinute(display: String, clockSec: Double): Int {
        val digits = Regex("\\d+").find(display)?.value?.toIntOrNull()
        if (digits != null) return digits
        if (clockSec > 0.0) return (clockSec / 60.0).toInt().coerceAtLeast(1)
        return 0
    }

    private fun translateStatusDetail(
        status: MatchStatus,
        rawDetail: String,
        clockDisplay: String,
        localTime: String
    ): String = PlayByPlayTranslator.translateSoccerStatusDetail(status, rawDetail, clockDisplay, localTime)

    private fun classifyEventText(text: String): EventKind =
        PlayByPlayTranslator.classifySoccerEventText(text)

    private fun translateEventType(kind: EventKind, rawType: String): String =
        PlayByPlayTranslator.translateSoccerEventType(kind, rawType)

    private fun translateEventDescription(
        kind: EventKind,
        typeText: String,
        rawText: String,
        teamName: String
    ): String = PlayByPlayTranslator.translateSoccerEventDescription(kind, typeText, rawText, teamName)

    private fun translateCommentaryText(kind: EventKind, rawText: String): String =
        PlayByPlayTranslator.translateSoccerCommentaryText(kind, rawText)

    private fun translateCommentarySentence(rawText: String): String =
        PlayByPlayTranslator.translateSoccerSentence(rawText)

    private data class RosterPlayerSeed(
        val id: String,
        val name: String,
        val shortName: String,
        val jersey: String,
        val position: String,
        val headshotUrl: String,
        val age: Int = 0,
        val seasonAppearances: Int = 0,
        val seasonGoals: Int = 0,
        val seasonAssists: Int = 0,
        val seasonShots: Int = 0,
        val seasonShotsOnTarget: Int = 0,
        val seasonFouls: Int = 0,
        val seasonYellowCards: Int = 0,
        val seasonRedCards: Int = 0,
        val seasonSaves: Int = 0,
        val seasonMinutes: Int = 0,
        val seasonXg: Double = 0.0,
        val seasonPenaltyGoals: Int = 0,
        val seasonCrossesOrKeyPasses: Int = 0,
        val seasonSavesInsideBox: Int = 0,
        val seasonShotsFacedInsideBox: Int = 0
    )

    private data class MatchRosterPlayerEntry(
        val seed: RosterPlayerSeed,
        val statLine: PlayerMatchStatLine,
        val participated: Boolean
    )

    private fun parseSummaryLeadersForTeam(
        summaryLeaders: JSONArray?,
        competitorLeaders: JSONArray?,
        teamId: String
    ): Map<String, RosterPlayerSeed> {
        val leaderSeeds = linkedMapOf<String, RosterPlayerSeed>()

        fun applyCategoryArray(categories: JSONArray?) {
            if (categories == null) return
            for (cIdx in 0 until categories.length()) {
                val cat = categories.optJSONObject(cIdx) ?: continue
                val catName = (cat.optString("name") + " " + cat.optString("displayName") + " " + cat.optString("abbreviation"))
                    .lowercase(Locale.US)
                val isGoals = "goal" in catName || "scoring" in catName || "gol" in catName
                val isAssists = "assist" in catName || "asist" in catName
                if (!isGoals && !isAssists) continue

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
                    val pos = ath.optJSONObject("position")?.optString("abbreviation").orEmpty()
                        .ifBlank { ath.optJSONObject("position")?.optString("displayName").orEmpty() }
                    val headshot = ath.optJSONObject("headshot")?.optString("href").orEmpty()
                    val numVal = entry.optDouble("value", Double.NaN).let { v ->
                        if (!v.isNaN()) v.roundToInt()
                        else Regex("\\d+").find(entry.optString("displayValue"))?.value?.toIntOrNull() ?: 0
                    }.coerceAtLeast(0)

                    val prev = leaderSeeds[pId]
                    val nextGoals = if (isGoals) maxOf(prev?.seasonGoals ?: 0, numVal) else (prev?.seasonGoals ?: 0)
                    val nextAssists = if (isAssists) maxOf(prev?.seasonAssists ?: 0, numVal) else (prev?.seasonAssists ?: 0)
                    leaderSeeds[pId] = RosterPlayerSeed(
                        id = pId,
                        name = prev?.name?.ifBlank { name } ?: name,
                        shortName = prev?.shortName?.ifBlank { shortName } ?: shortName,
                        jersey = prev?.jersey?.ifBlank { jersey } ?: jersey,
                        position = prev?.position?.ifBlank { pos } ?: pos,
                        headshotUrl = prev?.headshotUrl?.ifBlank { headshot } ?: headshot,
                        seasonGoals = nextGoals,
                        seasonAssists = nextAssists
                    )
                }
            }
        }

        if (summaryLeaders != null) {
            for (i in 0 until summaryLeaders.length()) {
                val block = summaryLeaders.optJSONObject(i) ?: continue
                val blockTeamId = block.optJSONObject("team")?.optString("id").orEmpty()
                if (blockTeamId.isNotBlank() && blockTeamId != teamId) continue
                applyCategoryArray(block.optJSONArray("leaders"))
            }
        }
        applyCategoryArray(competitorLeaders)
        return leaderSeeds
    }

    private suspend fun buildTeamPlayersForMatch(
        leagueSlug: String,
        team: TeamSummary,
        isHome: Boolean,
        currentMatchRosters: JSONArray?,
        currentMatchId: String,
        currentMatchDate: String,
        opponentShortName: String,
        matchScoreDisplay: String,
        recentMatches: List<RecentTeamMatch>,
        injuries: List<InjuredPlayerInfo> = emptyList(),
        matchEvents: List<MatchEvent> = emptyList(),
        summaryLeaders: JSONArray? = null,
        competitorLeaders: JSONArray? = null
    ): List<FeaturedPlayerSummary> = coroutineScope {
        val rosterDef = async(Dispatchers.IO) {
            runCatching { fetchTeamSeasonRoster(leagueSlug, team.id) }.getOrDefault(emptyList())
        }

        val recentLogsDef = recentMatches
            .filter { it.eventId.isNotBlank() && it.eventId != currentMatchId }
            .take(5)
            .map { recent ->
                async(Dispatchers.IO) {
                    val summaryJson = fetchSummaryBodyCached(leagueSlug, recent.eventId)
                    recent to summaryJson
                }
            }

        val seasonRoster = rosterDef.await()
        val recentSummaries = recentLogsDef.awaitAll()

        val currentEntries = parseMatchRosterEntries(
            rosters = currentMatchRosters,
            teamId = team.id,
            eventId = currentMatchId,
            dateDisplay = currentMatchDate,
            opponentName = opponentShortName,
            matchScoreDisplay = matchScoreDisplay,
            isHomeMatch = isHome
        )

        val playerLogsMap = mutableMapOf<String, MutableList<PlayerMatchStatLine>>()
        val recentSeedsById = linkedMapOf<String, RosterPlayerSeed>()

        for ((recentMatch, body) in recentSummaries) {
            if (body.isNullOrBlank()) continue
            val prevRoot = runCatching { JSONObject(body) }.getOrNull() ?: continue
            val prevEntries = parseMatchRosterEntries(
                rosters = prevRoot.optJSONArray("rosters"),
                teamId = team.id,
                eventId = recentMatch.eventId,
                dateDisplay = recentMatch.dateDisplay,
                opponentName = recentMatch.opponentName,
                matchScoreDisplay = "${recentMatch.teamGoals} - ${recentMatch.opponentGoals}",
                isHomeMatch = recentMatch.isHome
            )
            for (entry in prevEntries) {
                recentSeedsById.putIfAbsent(entry.seed.id, entry.seed)
                if (entry.participated) {
                    playerLogsMap.getOrPut(entry.seed.id) { mutableListOf() }.add(entry.statLine)
                }
            }
        }

        val seasonById = seasonRoster.associateBy { it.id }
        val leaderById = parseSummaryLeadersForTeam(summaryLeaders, competitorLeaders, team.id)
        val currentById = currentEntries.associateBy { it.seed.id }
        val injuryById = injuries.associateBy { it.athleteId }
        val injuryByName = injuries.associateBy { it.playerName.trim().lowercase() }
        val penaltyEventNames = matchEvents
            .filter { it.kind == EventKind.PENALTY_GOAL && (it.teamId.isBlank() || it.teamId == team.id) }
            .map { it.playerName.trim().lowercase() }
            .filter { it.isNotBlank() }
            .toSet()

        val allIds = linkedSetOf<String>().apply {
            currentEntries.forEach { add(it.seed.id) }
            leaderById.keys.forEach { add(it) }
            seasonRoster.forEach { add(it.id) }
            recentSeedsById.keys.forEach { add(it) }
        }

        val rawBuilt = allIds.mapNotNull { playerId ->
            val sSeed = seasonById[playerId]
            val lSeed = leaderById[playerId]
            val cEntry = currentById[playerId]
            val rSeed = recentSeedsById[playerId]
            val baseSeed = sSeed ?: lSeed ?: cEntry?.seed ?: rSeed ?: return@mapNotNull null

            val name = baseSeed.name.ifBlank { lSeed?.name ?: cEntry?.seed?.name ?: rSeed?.name ?: "" }
            if (name.isBlank()) return@mapNotNull null

            val shortName = baseSeed.shortName.ifBlank { lSeed?.shortName ?: name }
            val jersey = baseSeed.jersey.ifBlank { cEntry?.seed?.jersey ?: lSeed?.jersey ?: rSeed?.jersey ?: "" }
            val position = translatePositionAbbr(
                baseSeed.position.ifBlank { cEntry?.seed?.position ?: lSeed?.position ?: rSeed?.position ?: "" }
            )
            val headshotUrl = (cEntry?.seed?.headshotUrl?.takeIf { it.isNotBlank() }
                ?: sSeed?.headshotUrl?.takeIf { it.isNotBlank() }
                ?: lSeed?.headshotUrl?.takeIf { it.isNotBlank() }
                ?: rSeed?.headshotUrl.orEmpty())

            val logs = playerLogsMap[playerId].orEmpty()
            val curStats = cEntry?.takeIf { it.participated && matchScoreDisplay.isNotBlank() }?.statLine

            val recentGoals = logs.sumOf { it.goals }
            val recentAssists = logs.sumOf { it.assists }
            val recentShotsOnTarget = logs.sumOf { it.shotsOnTarget }
            val recentSaves = logs.sumOf { it.saves }
            val recentImpact = logs.sumOf { it.impactScore }

            val seasonGoals = maxOf(sSeed?.seasonGoals ?: 0, lSeed?.seasonGoals ?: 0)
            val seasonAssists = maxOf(sSeed?.seasonAssists ?: 0, lSeed?.seasonAssists ?: 0)
            val seasonShots = sSeed?.seasonShots ?: 0
            val seasonShotsOnTarget = sSeed?.seasonShotsOnTarget ?: 0
            val seasonSaves = sSeed?.seasonSaves ?: 0
            val seasonYellowCards = sSeed?.seasonYellowCards ?: 0
            val seasonFouls = sSeed?.seasonFouls ?: 0
            val seasonAppearances = sSeed?.seasonAppearances ?: logs.size

            val avgMinutes = when {
                logs.any { it.effectiveMinutes > 0 } ->
                    logs.map { it.effectiveMinutes }.filter { it > 0 }.average().roundToInt().coerceIn(1, 95)
                (sSeed?.seasonMinutes ?: 0) > 0 && seasonAppearances > 0 ->
                    ((sSeed!!.seasonMinutes.toDouble() / seasonAppearances).roundToInt()).coerceIn(1, 95)
                curStats != null && curStats.effectiveMinutes > 0 -> curStats.effectiveMinutes
                seasonAppearances > 0 -> if (position == "POR") 90 else 72
                else -> 0
            }

            val recentXg = ((logs.sumOf { it.effectiveXg }) * 100.0).roundToInt() / 100.0
            val derivedSeasonXg = seasonShotsOnTarget * 0.28 +
                (seasonShots - seasonShotsOnTarget).coerceAtLeast(0) * 0.06
            val seasonXgRaw = sSeed?.seasonXg?.takeIf { it > 0.0 } ?: derivedSeasonXg
            val seasonXg = (maxOf(seasonXgRaw, recentXg) * 100.0).roundToInt() / 100.0

            val isGk = position == "POR" || position == "GK"
            val gkInsideBoxPct = if (isGk) {
                val savesBox = (curStats?.savesInsideBox ?: 0) + logs.sumOf { it.savesInsideBox } + (sSeed?.seasonSavesInsideBox ?: 0)
                val facedBox = (curStats?.shotsFacedInsideBox ?: 0) + logs.sumOf { it.shotsFacedInsideBox } + (sSeed?.seasonShotsFacedInsideBox ?: 0)
                val logSaves = (curStats?.saves ?: 0) + logs.sumOf { it.saves }
                val logConceded = (curStats?.goalsConceded ?: 0) + logs.sumOf { it.goalsConceded }
                when {
                    facedBox > 0 -> ((savesBox.toDouble() / facedBox) * 100.0).roundToInt().coerceIn(35, 96)
                    logSaves + logConceded > 0 -> ((logSaves.toDouble() / (logSaves + logConceded * 0.88)) * 100.0).roundToInt().coerceIn(40, 95)
                    seasonSaves > 0 && seasonAppearances > 0 -> ((seasonSaves.toDouble() / (seasonSaves + seasonAppearances * 0.92)) * 100.0).roundToInt().coerceIn(48, 92)
                    else -> 0
                }
            } else 0

            val injuryMatch = injuryById[playerId]
                ?: injuryByName[name.trim().lowercase()]
                ?: injuryByName[shortName.trim().lowercase()]
            val fitnessDoubtLabel = when (injuryMatch?.status) {
                PlayerInjuryStatus.OUT -> "Baja Confirmada"
                PlayerInjuryStatus.SUSPENDED -> "Suspendido"
                PlayerInjuryStatus.DOUBTFUL, PlayerInjuryStatus.DAY_TO_DAY -> "Duda Física"
                null -> ""
            }

            val suspensionRisk = (seasonYellowCards >= 4 && (seasonYellowCards % 5 == 4 || seasonYellowCards >= 4)) ||
                logs.sumOf { it.yellowCards } >= 2

            val zoneLabel = when (position) {
                "POR", "GK" -> "Área Propia y Salida"
                "DEF" -> "Zaga Central / Banda"
                "MED" -> "Mediocampo y 3/4"
                "DEL" -> "Área Rival y Media Luna"
                else -> "Zona Mixta"
            }

            val curImpact = curStats?.impactScore ?: 0.0
            val rankScore = if (curStats != null) {
                curImpact * 2.5 +
                    recentImpact * 0.65 +
                    seasonGoals * 1.4 +
                    seasonAssists * 1.0 +
                    seasonShotsOnTarget * 0.25 +
                    seasonSaves * 0.35
            } else {
                recentImpact * 1.15 +
                    seasonGoals * 3.0 +
                    seasonAssists * 2.2 +
                    seasonShotsOnTarget * 0.6 +
                    seasonSaves * 0.8 +
                    seasonAppearances * 0.2 +
                    if (cEntry?.statLine?.starter == true) 2.5 else 0.0
            }

            val badge = computePlayerHighlightTag(
                position = position,
                currentStats = curStats,
                recentGoals = recentGoals,
                recentAssists = recentAssists,
                recentShotsOnTarget = recentShotsOnTarget,
                recentSaves = recentSaves,
                seasonGoals = seasonGoals,
                seasonAssists = seasonAssists,
                seasonShotsOnTarget = seasonShotsOnTarget,
                seasonSaves = seasonSaves
            )

            FeaturedPlayerSummary(
                id = playerId,
                name = name,
                shortName = shortName,
                jersey = jersey,
                position = position,
                headshotUrl = headshotUrl,
                teamId = team.id,
                teamName = team.shortName,
                teamAbbr = team.abbreviation,
                isHome = isHome,
                age = sSeed?.age ?: 0,
                seasonAppearances = seasonAppearances,
                seasonGoals = seasonGoals,
                seasonAssists = seasonAssists,
                seasonShots = seasonShots,
                seasonShotsOnTarget = seasonShotsOnTarget,
                seasonFouls = seasonFouls,
                seasonYellowCards = seasonYellowCards,
                seasonRedCards = sSeed?.seasonRedCards ?: 0,
                seasonSaves = seasonSaves,
                currentMatchStats = curStats,
                recentMatches = logs,
                highlightTag = badge,
                impactRankScore = rankScore,
                avgMinutesPerGame = avgMinutes,
                recentExpectedGoals = recentXg,
                seasonExpectedGoals = seasonXg,
                goalkeeperInsideBoxSavePct = gkInsideBoxPct,
                suspensionRiskBadge = suspensionRisk,
                fitnessDoubtLabel = fitnessDoubtLabel,
                heatmapZoneLabel = zoneLabel
            )
        }

        // Designate team's Penalty Taker & Corner Taker badges cleanly
        val outfieldCandidates = rawBuilt.filter { it.position != "POR" && it.position != "GK" }
        val penaltyTakerId = outfieldCandidates.maxByOrNull { p ->
            val nameLow = p.name.trim().lowercase()
            val shortLow = p.shortName.trim().lowercase()
            val eventHit = if (penaltyEventNames.any { it in nameLow || shortLow in it }) 100.0 else 0.0
            val seasonPen = (seasonById[p.id]?.seasonPenaltyGoals ?: 0) * 40.0 +
                p.recentMatches.sumOf { it.penaltyGoals } * 45.0
            val posBonus = when (p.position) {
                "DEL" -> 4.0
                "MED" -> 2.5
                else -> 0.5
            }
            eventHit + seasonPen + p.seasonGoals * 3.0 + p.recentMatches.sumOf { it.goals } * 2.5 + posBonus
        }?.takeIf { p ->
            p.seasonGoals > 0 || p.recentMatches.sumOf { it.goals } > 0 ||
                (seasonById[p.id]?.seasonPenaltyGoals ?: 0) > 0 || p.impactRankScore > 3.0
        }?.id

        val cornerTakerId = outfieldCandidates.maxByOrNull { p ->
            val crosses = (seasonById[p.id]?.seasonCrossesOrKeyPasses ?: 0) +
                p.recentMatches.sumOf { it.crossesOrCorners }
            val passes = p.recentMatches.sumOf { it.accuratePasses }
            val posBonus = when (p.position) {
                "MED" -> 5.0
                "DEF" -> 2.2
                "DEL" -> 1.5
                else -> 0.0
            }
            val notPrimaryStrikerBias = if (p.id == penaltyTakerId && p.position == "DEL") -2.0 else 0.0
            crosses * 2.5 + p.seasonAssists * 4.0 + p.recentMatches.sumOf { it.assists } * 4.5 +
                passes * 0.08 + posBonus + notPrimaryStrikerBias
        }?.takeIf { p ->
            p.seasonAssists > 0 || p.recentMatches.sumOf { it.assists } > 0 ||
                p.recentMatches.sumOf { it.accuratePasses } >= 15 || p.impactRankScore > 2.5
        }?.id

        rawBuilt
            .map { player ->
                player.copy(
                    penaltyTakerBadge = player.id == penaltyTakerId,
                    cornerTakerBadge = player.id == cornerTakerId
                )
            }
            .sortedWith(
                compareByDescending<FeaturedPlayerSummary> { it.impactRankScore }
                    .thenByDescending { it.seasonGoals }
                    .thenByDescending { it.seasonAssists }
                    .thenByDescending { it.recentMatches.size }
                    .thenBy { it.name }
            )
    }

    private fun selectFeaturedPlayers(
        players: List<FeaturedPlayerSummary>,
        maxCount: Int
    ): List<FeaturedPlayerSummary> {
        return players
            .filter {
                it.impactRankScore > 0.5 ||
                    (it.currentMatchStats != null && (it.currentMatchStats.goals > 0 || it.currentMatchStats.assists > 0 || it.currentMatchStats.shotsOnTarget > 0 || it.currentMatchStats.saves > 0)) ||
                    it.seasonGoals > 0 ||
                    it.seasonAssists > 0 ||
                    it.recentMatches.isNotEmpty()
            }
            .sortedByDescending { it.impactRankScore }
            .take(maxCount)
            .map { player ->
                if (player.highlightTag.isBlank()) {
                    player.copy(highlightTag = "Destacado")
                } else {
                    player
                }
            }
    }

    private fun computePlayerHighlightTag(
        position: String,
        currentStats: PlayerMatchStatLine?,
        recentGoals: Int,
        recentAssists: Int,
        recentShotsOnTarget: Int,
        recentSaves: Int,
        seasonGoals: Int,
        seasonAssists: Int,
        seasonShotsOnTarget: Int,
        seasonSaves: Int
    ): String {
        if (currentStats != null) {
            return when {
                currentStats.goals >= 2 -> "${currentStats.goals} Goles hoy"
                currentStats.goals == 1 -> "Gol hoy"
                currentStats.assists >= 2 -> "${currentStats.assists} Asist. hoy"
                currentStats.assists == 1 -> "Asistidor hoy"
                currentStats.saves >= 3 -> "Muro (${currentStats.saves} Ataj.)"
                currentStats.shotsOnTarget >= 2 -> "${currentStats.shotsOnTarget} Al Arco"
                currentStats.shots >= 3 -> "Activo en Ataque"
                else -> ""
            }
        }
        return when {
            recentGoals >= 2 -> "En Racha ($recentGoals Goles)"
            seasonGoals >= 5 -> "Goleador ($seasonGoals G)"
            recentGoals == 1 -> "Gol Reciente"
            recentAssists >= 2 || seasonAssists >= 4 -> "Asistidor"
            (position == "POR" || position == "GK") && (recentSaves >= 6 || seasonSaves >= 15) -> "Muro en Arco"
            recentShotsOnTarget >= 3 || seasonShotsOnTarget >= 8 -> "Peligro en Área"
            seasonGoals >= 1 -> "$seasonGoals G • $seasonAssists A"
            else -> ""
        }
    }

    private fun fetchSummaryBodyCached(leagueSlug: String, eventId: String): String? {
        completedSummaryCache[eventId]?.let { return it }
        val primaryUrl = "$BASE_SITE_URL/$leagueSlug/summary?event=$eventId"
        val body = executeGet(primaryUrl, forceNetwork = true)
            ?: if (leagueSlug != "all") executeGet("$BASE_SITE_URL/all/summary?event=$eventId", forceNetwork = true) else null
        if (!body.isNullOrBlank()) {
            val isCompleted = runCatching {
                JSONObject(body).optJSONObject("header")
                    ?.optJSONArray("competitions")?.optJSONObject(0)
                    ?.optJSONObject("status")?.optJSONObject("type")
                    ?.optString("state")
                    ?.equals("post", ignoreCase = true) == true
            }.getOrDefault(false)
            if (isCompleted) {
                completedSummaryCache[eventId] = body
            }
        }
        return body
    }

    private fun fetchTeamSeasonRoster(leagueSlug: String, teamId: String): List<RosterPlayerSeed> {
        if (teamId.isBlank()) return emptyList()
        val cacheKey = "${leagueSlug}_${teamId}"
        teamRosterCache[cacheKey]?.let { if (it.isNotEmpty()) return it }

        val slugsToTry = if (leagueSlug != "all") listOf(leagueSlug) else listOf("all", "uefa.champions", "esp.1", "eng.1")
        for (slug in slugsToTry) {
            val url = "$BASE_SITE_URL/$slug/teams/$teamId/roster"
            val body = executeGet(url) ?: continue
            val parsed = parseTeamRosterJson(body)
            if (parsed.isNotEmpty()) {
                teamRosterCache[cacheKey] = parsed
                return parsed
            }
        }
        return emptyList()
    }

    private fun parseTeamRosterJson(body: String): List<RosterPlayerSeed> {
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return emptyList()
        val athletesArr = root.optJSONArray("athletes") ?: return emptyList()
        val out = mutableListOf<RosterPlayerSeed>()

        fun extractAthlete(a: JSONObject) {
            val id = a.optString("id").takeIf { it.isNotBlank() } ?: return
            val name = a.optString("displayName").ifBlank { a.optString("fullName") }
                .ifBlank { a.optString("shortName") }
            if (name.isBlank()) return
            val shortName = a.optString("shortName").ifBlank { name }
            val jersey = a.optString("jersey")
            val pos = a.optJSONObject("position")?.optString("abbreviation").orEmpty()
                .ifBlank { a.optJSONObject("position")?.optString("displayName").orEmpty() }
            val headshot = a.optJSONObject("headshot")?.optString("href").orEmpty()
            val age = a.optInt("age", 0)

            val statMap = mutableMapOf<String, Double>()
            val categories = a.optJSONObject("statistics")
                ?.optJSONObject("splits")
                ?.optJSONArray("categories")
            if (categories != null) {
                for (cIdx in 0 until categories.length()) {
                    val cat = categories.optJSONObject(cIdx) ?: continue
                    val stats = cat.optJSONArray("stats") ?: continue
                    for (sIdx in 0 until stats.length()) {
                        val st = stats.optJSONObject(sIdx) ?: continue
                        val sName = st.optString("name")
                        if (sName.isBlank()) continue
                        val v = st.optDouble("value", Double.NaN)
                        val num = if (!v.isNaN()) v else st.optString("displayValue").toDoubleOrNull()
                        if (num != null) {
                            statMap[sName] = num
                        }
                    }
                }
            }

            out.add(
                RosterPlayerSeed(
                    id = id,
                    name = name,
                    shortName = shortName,
                    jersey = jersey,
                    position = pos,
                    headshotUrl = headshot,
                    age = age,
                    seasonAppearances = (statMap["appearances"] ?: 0.0).toInt(),
                    seasonGoals = (statMap["totalGoals"] ?: 0.0).toInt(),
                    seasonAssists = (statMap["goalAssists"] ?: 0.0).toInt(),
                    seasonShots = (statMap["totalShots"] ?: 0.0).toInt(),
                    seasonShotsOnTarget = (statMap["shotsOnTarget"] ?: 0.0).toInt(),
                    seasonFouls = (statMap["foulsCommitted"] ?: 0.0).toInt(),
                    seasonYellowCards = (statMap["yellowCards"] ?: 0.0).toInt(),
                    seasonRedCards = (statMap["redCards"] ?: 0.0).toInt(),
                    seasonSaves = (statMap["saves"] ?: 0.0).toInt(),
                    seasonMinutes = (statMap["minutesPlayed"] ?: statMap["timePlayed"] ?: statMap["minutes"] ?: 0.0).toInt(),
                    seasonXg = statMap["expectedGoals"] ?: statMap["xg"] ?: 0.0,
                    seasonPenaltyGoals = (statMap["penaltyGoals"] ?: statMap["penaltiesScored"] ?: statMap["penaltyKicksScored"] ?: 0.0).toInt(),
                    seasonCrossesOrKeyPasses = (statMap["accurateCrosses"] ?: statMap["keyPasses"] ?: statMap["wonCorners"] ?: 0.0).toInt(),
                    seasonSavesInsideBox = (statMap["savedShotsInsideBox"] ?: statMap["savesInsideBox"] ?: 0.0).toInt(),
                    seasonShotsFacedInsideBox = (statMap["shotsFacedInsideBox"] ?: 0.0).toInt()
                )
            )
        }

        for (i in 0 until athletesArr.length()) {
            val item = athletesArr.optJSONObject(i) ?: continue
            val nestedItems = item.optJSONArray("items")
            if (nestedItems != null) {
                for (j in 0 until nestedItems.length()) {
                    nestedItems.optJSONObject(j)?.let { extractAthlete(it) }
                }
            } else {
                extractAthlete(item)
            }
        }
        return out
    }

    private fun parseMatchRosterEntries(
        rosters: JSONArray?,
        teamId: String,
        eventId: String,
        dateDisplay: String,
        opponentName: String,
        matchScoreDisplay: String,
        isHomeMatch: Boolean
    ): List<MatchRosterPlayerEntry> {
        if (rosters == null || rosters.length() == 0) return emptyList()
        var targetRoster: JSONObject? = null
        for (i in 0 until rosters.length()) {
            val r = rosters.optJSONObject(i) ?: continue
            val tId = r.optJSONObject("team")?.optString("id").orEmpty()
            if (tId == teamId) {
                targetRoster = r
                break
            }
        }
        val rosterArr = targetRoster?.optJSONArray("roster") ?: return emptyList()
        val entries = mutableListOf<MatchRosterPlayerEntry>()

        for (j in 0 until rosterArr.length()) {
            val p = rosterArr.optJSONObject(j) ?: continue
            val athlete = p.optJSONObject("athlete") ?: continue
            val pId = athlete.optString("id").takeIf { it.isNotBlank() } ?: continue
            val pName = athlete.optString("displayName").ifBlank { athlete.optString("shortName") }
            if (pName.isBlank()) continue
            val shortName = athlete.optString("shortName").ifBlank { pName }
            val jersey = p.optString("jersey")
            val pos = p.optJSONObject("position")?.optString("abbreviation").orEmpty()
                .ifBlank { p.optJSONObject("position")?.optString("displayName").orEmpty() }
            val headshot = athlete.optJSONObject("headshot")?.optString("href").orEmpty()

            val starter = p.optBoolean("starter", false)
            val subbedIn = p.optBoolean("subbedIn", false)
            val active = p.optBoolean("active", false)

            val statMap = mutableMapOf<String, Double>()
            val statsArr = p.optJSONArray("stats")
            if (statsArr != null) {
                for (k in 0 until statsArr.length()) {
                    val st = statsArr.optJSONObject(k) ?: continue
                    val name = st.optString("name")
                    if (name.isBlank()) continue
                    val v = st.optDouble("value", Double.NaN)
                    val num = if (!v.isNaN()) v else st.optString("displayValue").toDoubleOrNull()
                    if (num != null) {
                        statMap[name] = num
                    }
                }
            }

            val goals = (statMap["totalGoals"] ?: 0.0).toInt()
            val assists = (statMap["goalAssists"] ?: 0.0).toInt()
            val shots = (statMap["totalShots"] ?: 0.0).toInt()
            val shotsOnTarget = (statMap["shotsOnTarget"] ?: 0.0).toInt()
            val accuratePasses = (statMap["accuratePasses"] ?: 0.0).toInt()
            val totalPasses = (statMap["totalPasses"] ?: 0.0).toInt()
            val tackles = (statMap["effectiveTackles"] ?: statMap["totalTackles"] ?: 0.0).toInt()
            val fouls = (statMap["foulsCommitted"] ?: 0.0).toInt()
            val yellows = (statMap["yellowCards"] ?: 0.0).toInt()
            val reds = (statMap["redCards"] ?: 0.0).toInt()
            val saves = (statMap["saves"] ?: 0.0).toInt()
            val conceded = (statMap["goalsConceded"] ?: 0.0).toInt()
            val appearances = (statMap["appearances"] ?: 0.0).toInt()
            val minutes = (statMap["minutesPlayed"] ?: statMap["timePlayed"] ?: statMap["minutes"] ?: 0.0).toInt()
            val xgVal = statMap["expectedGoals"] ?: statMap["xg"]
            val ratingVal = statMap["rating"] ?: statMap["matchRating"]
            val savesInBox = (statMap["savedShotsInsideBox"] ?: statMap["savesInsideBox"] ?: 0.0).toInt()
            val shotsFacedInBox = (statMap["shotsFacedInsideBox"] ?: 0.0).toInt()
            val crossesCorners = (statMap["accurateCrosses"] ?: statMap["keyPasses"] ?: statMap["wonCorners"] ?: 0.0).toInt()
            val penGoals = (statMap["penaltyGoals"] ?: statMap["penaltiesScored"] ?: statMap["penaltyKicksScored"] ?: 0.0).toInt()

            val participated = starter || subbedIn || active || appearances > 0 ||
                goals > 0 || assists > 0 || shots > 0 || accuratePasses > 0 ||
                saves > 0 || fouls > 0 || yellows > 0 || reds > 0

            entries.add(
                MatchRosterPlayerEntry(
                    seed = RosterPlayerSeed(
                        id = pId,
                        name = pName,
                        shortName = shortName,
                        jersey = jersey,
                        position = pos,
                        headshotUrl = headshot
                    ),
                    statLine = PlayerMatchStatLine(
                        eventId = eventId,
                        dateDisplay = dateDisplay,
                        opponentName = opponentName,
                        matchScoreDisplay = matchScoreDisplay,
                        isHomeMatch = isHomeMatch,
                        starter = starter,
                        subbedIn = subbedIn,
                        goals = goals,
                        assists = assists,
                        shots = shots,
                        shotsOnTarget = shotsOnTarget,
                        accuratePasses = accuratePasses,
                        totalPasses = totalPasses,
                        tackles = tackles,
                        foulsCommitted = fouls,
                        yellowCards = yellows,
                        redCards = reds,
                        saves = saves,
                        goalsConceded = conceded,
                        minutesPlayed = minutes,
                        expectedGoals = xgVal,
                        matchRating = ratingVal,
                        savesInsideBox = savesInBox,
                        shotsFacedInsideBox = shotsFacedInBox,
                        crossesOrCorners = crossesCorners,
                        penaltyGoals = penGoals
                    ),
                    participated = participated
                )
            )
        }
        return entries
    }

    private fun translatePositionAbbr(raw: String): String {
        return when (raw.trim().uppercase()) {
            "G", "GK" -> "POR"
            "D", "DF", "DEF", "CB", "LB", "RB", "LWB", "RWB" -> "DEF"
            "M", "MF", "MID", "CM", "CDM", "CAM", "LM", "RM" -> "MED"
            "F", "FW", "FWD", "ST", "CF", "LW", "RW" -> "DEL"
            else -> raw.ifBlank { "JUG" }
        }
    }

    private fun parseHeadToHead(
        root: JSONObject,
        currentEventId: String,
        homeTeam: TeamSummary,
        awayTeam: TeamSummary,
        homeForm: TeamRecentFormSummary?,
        awayForm: TeamRecentFormSummary? = null
    ): HeadToHeadSummary? {
        val meetings = linkedMapOf<String, HeadToHeadMatch>()

        fun teamLabelForId(teamId: String, fallback: String): String = when (teamId) {
            homeTeam.id -> homeTeam.shortName.ifBlank { homeTeam.name }
            awayTeam.id -> awayTeam.shortName.ifBlank { awayTeam.name }
            else -> fallback
        }

        fun isCompletedEvent(ev: JSONObject, compObj: JSONObject? = null): Boolean {
            val statusType = compObj?.optJSONObject("status")?.optJSONObject("type")
                ?: ev.optJSONObject("status")?.optJSONObject("type")
            val state = statusType?.optString("state")?.lowercase().orEmpty()
            if (state.isNotBlank() && state != "post") return false
            if (statusType != null && statusType.has("completed") && !statusType.optBoolean("completed", true)) {
                return false
            }
            return true
        }

        fun parseSeriesEventsArray(seriesArr: JSONArray?, defaultCompName: String = "") {
            if (seriesArr == null) return
            for (i in 0 until seriesArr.length()) {
                val block = seriesArr.optJSONObject(i) ?: continue
                val seriesTitle = block.optString("title")
                    .ifBlank { block.optString("summary") }
                    .ifBlank { defaultCompName }
                val events = block.optJSONArray("events") ?: block.optJSONArray("games") ?: continue
                for (j in 0 until events.length()) {
                    val ev = events.optJSONObject(j) ?: continue
                    val evId = ev.optString("id").ifBlank { "ss_${i}_$j" }
                    if (evId == currentEventId || meetings.containsKey(evId)) continue

                    val compObj = ev.optJSONArray("competitions")?.optJSONObject(0)
                    if (!isCompletedEvent(ev, compObj)) continue

                    val dateIso = ev.optString("date").ifBlank { ev.optString("gameDate") }
                    val (_, dateDisp) = formatIsoToLocal(dateIso)
                    val compName = ev.optString("leagueAbbreviation")
                        .ifBlank { ev.optString("leagueName") }
                        .ifBlank { compObj?.optString("leagueName").orEmpty() }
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
                            val hTeamObj = hComp.optJSONObject("team")
                            val aTeamObj = aComp.optJSONObject("team")
                            val hId = hTeamObj?.optString("id")?.ifBlank { hComp.optString("id") }
                                ?: hComp.optString("id")
                            val aId = aTeamObj?.optString("id")?.ifBlank { aComp.optString("id") }
                                ?: aComp.optString("id")
                            val hScore = hComp.optString("score").toIntOrNull()
                                ?: hComp.optJSONObject("score")?.optString("displayValue")?.toIntOrNull()
                                ?: hComp.optJSONObject("score")?.optDouble("value", -1.0)?.takeIf { it >= 0 }?.roundToInt()
                                ?: -1
                            val aScore = aComp.optString("score").toIntOrNull()
                                ?: aComp.optJSONObject("score")?.optString("displayValue")?.toIntOrNull()
                                ?: aComp.optJSONObject("score")?.optDouble("value", -1.0)?.takeIf { it >= 0 }?.roundToInt()
                                ?: -1
                            if (hScore >= 0 && aScore >= 0) {
                                val hName = teamLabelForId(
                                    hId,
                                    hTeamObj?.optString("shortDisplayName").orEmpty()
                                        .ifBlank { hTeamObj?.optString("displayName").orEmpty() }
                                        .ifBlank { "Local" }
                                )
                                val aName = teamLabelForId(
                                    aId,
                                    aTeamObj?.optString("shortDisplayName").orEmpty()
                                        .ifBlank { aTeamObj?.optString("displayName").orEmpty() }
                                        .ifBlank { "Visita" }
                                )
                                val winnerId = when {
                                    hScore > aScore -> hId
                                    aScore > hScore -> aId
                                    else -> null
                                }
                                meetings[evId] = HeadToHeadMatch(
                                    eventId = evId,
                                    dateDisplay = dateDisp,
                                    dateIso = dateIso,
                                    competitionName = compName,
                                    homeTeamId = hId,
                                    homeTeamName = hName,
                                    awayTeamId = aId,
                                    awayTeamName = aName,
                                    homeScore = hScore,
                                    awayScore = aScore,
                                    winnerTeamId = winnerId
                                )
                                continue
                            }
                        }
                    }

                    if (ev.has("homeTeamScore") && ev.has("awayTeamScore")) {
                        val hId = ev.optString("homeTeamId")
                        val aId = ev.optString("awayTeamId")
                        val hScore = ev.optInt("homeTeamScore", -1)
                        val aScore = ev.optInt("awayTeamScore", -1)
                        if (hScore >= 0 && aScore >= 0) {
                            val winnerId = when {
                                hScore > aScore -> hId
                                aScore > hScore -> aId
                                else -> null
                            }
                            meetings[evId] = HeadToHeadMatch(
                                eventId = evId,
                                dateDisplay = dateDisp,
                                dateIso = dateIso,
                                competitionName = compName,
                                homeTeamId = hId,
                                homeTeamName = teamLabelForId(hId, "Local"),
                                awayTeamId = aId,
                                awayTeamName = teamLabelForId(aId, "Visita"),
                                homeScore = hScore,
                                awayScore = aScore,
                                winnerTeamId = winnerId
                            )
                        }
                    }
                }
            }
        }

        val h2hArr = root.optJSONArray("headToHeadGames")
        if (h2hArr != null) {
            for (i in 0 until h2hArr.length()) {
                val block = h2hArr.optJSONObject(i) ?: continue
                val blockTeamObj = block.optJSONObject("team")
                val blockTeamId = blockTeamObj?.optString("id").orEmpty()
                val blockTeamName = blockTeamObj?.optString("shortDisplayName").orEmpty()
                    .ifBlank { blockTeamObj?.optString("displayName").orEmpty() }
                val events = block.optJSONArray("events") ?: continue

                for (j in 0 until events.length()) {
                    val ev = events.optJSONObject(j) ?: continue
                    val evId = ev.optString("id").ifBlank { "h2h_${i}_$j" }
                    if (evId == currentEventId || meetings.containsKey(evId)) continue
                    if (!isCompletedEvent(ev)) continue

                    val dateIso = ev.optString("gameDate").ifBlank { ev.optString("date") }
                    val (_, dateDisp) = formatIsoToLocal(dateIso)
                    val compName = ev.optString("leagueAbbreviation")
                        .ifBlank { ev.optString("leagueName") }

                    val hasExplicitScores = ev.has("homeTeamScore") && ev.has("awayTeamScore")
                    var hId: String
                    var aId: String
                    var hName: String
                    var aName: String
                    var hScore: Int
                    var aScore: Int

                    if (hasExplicitScores) {
                        hId = ev.optString("homeTeamId")
                        aId = ev.optString("awayTeamId")
                        hScore = ev.optInt("homeTeamScore", -1)
                        aScore = ev.optInt("awayTeamScore", -1)
                        if (hScore < 0 || aScore < 0) continue
                        hName = teamLabelForId(hId, blockTeamName.ifBlank { "Local" })
                        aName = teamLabelForId(
                            aId,
                            ev.optJSONObject("opponent")?.optString("shortDisplayName").orEmpty().ifBlank { "Visitante" }
                        )
                    } else {
                        val scoreStr = ev.optString("score")
                        val parts = scoreStr.split("-").mapNotNull { it.trim().toIntOrNull() }
                        if (parts.size < 2) continue
                        val atVs = ev.optString("atVs")
                        val gameResult = ev.optString("gameResult").uppercase()
                        val oppObj = ev.optJSONObject("opponent")
                        val oppId = oppObj?.optString("id").orEmpty()
                        val oppName = oppObj?.optString("shortDisplayName").orEmpty()
                            .ifBlank { oppObj?.optString("displayName").orEmpty() }
                            .ifBlank { if (blockTeamId == homeTeam.id) awayTeam.shortName else homeTeam.shortName }

                        var blockScore = parts[0]
                        var oppScore = parts[1]
                        if (gameResult == "W" && blockScore < oppScore) {
                            val tmp = blockScore; blockScore = oppScore; oppScore = tmp
                        } else if (gameResult == "L" && blockScore > oppScore) {
                            val tmp = blockScore; blockScore = oppScore; oppScore = tmp
                        }

                        val blockWasHome = !atVs.contains("@")
                        if (blockWasHome) {
                            hId = blockTeamId.ifBlank { homeTeam.id }
                            hName = blockTeamName.ifBlank { homeTeam.shortName }
                            hScore = blockScore
                            aId = oppId.ifBlank { awayTeam.id }
                            aName = oppName
                            aScore = oppScore
                        } else {
                            hId = oppId.ifBlank { awayTeam.id }
                            hName = oppName
                            hScore = oppScore
                            aId = blockTeamId.ifBlank { homeTeam.id }
                            aName = blockTeamName.ifBlank { homeTeam.shortName }
                            aScore = blockScore
                        }
                    }

                    val winnerId = when {
                        hScore > aScore -> hId
                        aScore > hScore -> aId
                        else -> null
                    }

                    meetings[evId] = HeadToHeadMatch(
                        eventId = evId,
                        dateDisplay = dateDisp,
                        dateIso = dateIso,
                        competitionName = compName,
                        homeTeamId = hId,
                        homeTeamName = hName,
                        awayTeamId = aId,
                        awayTeamName = aName,
                        homeScore = hScore,
                        awayScore = aScore,
                        winnerTeamId = winnerId
                    )
                }
            }
        }

        // Also parse ESPN seasonseries / seasonSeries / headToHead structures
        parseSeriesEventsArray(root.optJSONArray("seasonseries") ?: root.optJSONArray("seasonSeries"))
        when (val rawH2h = root.opt("headToHead")) {
            is JSONArray -> parseSeriesEventsArray(rawH2h)
            is JSONObject -> parseSeriesEventsArray(JSONArray().put(rawH2h))
        }

        // Supplement with direct meetings found in recent team schedules (home & away)
        fun addFromRecentForm(
            form: TeamRecentFormSummary?,
            team: TeamSummary,
            opponent: TeamSummary
        ) {
            val candidates = (form?.matches.orEmpty() +
                form?.recentHomeMatches.orEmpty() +
                form?.recentAwayMatches.orEmpty())
                .distinctBy { it.eventId }
            candidates.forEach { rm ->
                if (rm.eventId.isNotBlank() &&
                    rm.eventId != currentEventId &&
                    !meetings.containsKey(rm.eventId) &&
                    (rm.opponentName.equals(opponent.shortName, true) || rm.opponentName.equals(opponent.name, true))
                ) {
                    val hId = if (rm.isHome) team.id else opponent.id
                    val aId = if (rm.isHome) opponent.id else team.id
                    val hName = if (rm.isHome) team.shortName else opponent.shortName
                    val aName = if (rm.isHome) opponent.shortName else team.shortName
                    val hScore = if (rm.isHome) rm.teamGoals else rm.opponentGoals
                    val aScore = if (rm.isHome) rm.opponentGoals else rm.teamGoals
                    val winnerId = when {
                        hScore > aScore -> hId
                        aScore > hScore -> aId
                        else -> null
                    }
                    meetings[rm.eventId] = HeadToHeadMatch(
                        eventId = rm.eventId,
                        dateDisplay = rm.dateDisplay,
                        dateIso = rm.dateIso.ifBlank { rm.dateDisplay },
                        competitionName = rm.competitionName,
                        homeTeamId = hId,
                        homeTeamName = hName,
                        awayTeamId = aId,
                        awayTeamName = aName,
                        homeScore = hScore,
                        awayScore = aScore,
                        winnerTeamId = winnerId
                    )
                }
            }
        }
        addFromRecentForm(homeForm, homeTeam, awayTeam)
        addFromRecentForm(awayForm, awayTeam, homeTeam)

        val sorted = meetings.values
            .sortedByDescending { it.dateIso }
            .take(5)

        if (sorted.isEmpty()) return null

        val homeWins = sorted.count { it.winnerTeamId == homeTeam.id }
        val awayWins = sorted.count { it.winnerTeamId == awayTeam.id }
        val draws = sorted.count { it.winnerTeamId == null }
        val count = sorted.size.toDouble()
        val totalGoals = sorted.sumOf { it.homeScore + it.awayScore }
        val over25 = sorted.count { it.homeScore + it.awayScore >= 3 }
        val btts = sorted.count { it.homeScore > 0 && it.awayScore > 0 }

        return HeadToHeadSummary(
            matches = sorted,
            homeWins = homeWins,
            draws = draws,
            awayWins = awayWins,
            avgTotalGoals = (totalGoals / count * 100).roundToInt() / 100.0,
            over25RatePct = ((over25 / count) * 100).roundToInt(),
            bttsRatePct = ((btts / count) * 100).roundToInt()
        )
    }

    private fun parseTeamInjuries(
        root: JSONObject,
        teamId: String,
        teamName: String,
        isHome: Boolean,
        teamExtraJson: String?
    ): List<InjuredPlayerInfo> {
        val result = linkedMapOf<String, InjuredPlayerInfo>()

        fun addInjuryItem(item: JSONObject) {
            val athlete = item.optJSONObject("athlete") ?: item
            val athleteId = athlete.optString("id").ifBlank { item.optString("id") }
            val name = athlete.optString("displayName")
                .ifBlank { athlete.optString("shortName") }
                .ifBlank { item.optString("name") }
            if (name.isBlank()) return

            val key = athleteId.ifBlank { name.lowercase() }
            if (result.containsKey(key)) return

            val jersey = athlete.optString("jersey").ifBlank { item.optString("jersey") }
            val pos = translatePositionAbbr(
                athlete.optJSONObject("position")?.optString("abbreviation").orEmpty()
                    .ifBlank { item.optJSONObject("position")?.optString("abbreviation").orEmpty() }
            )
            val headshot = athlete.optJSONObject("headshot")?.optString("href").orEmpty()

            val details = item.optJSONObject("details")
            val statusRaw = item.optString("status")
                .ifBlank { item.optJSONObject("type")?.optString("description").orEmpty() }
                .ifBlank { details?.optString("fantasyStatus").orEmpty() }
            val detailText = details?.optString("type").orEmpty()
                .ifBlank { details?.optString("detail").orEmpty() }
                .ifBlank { item.optString("shortComment") }
                .ifBlank { item.optString("longComment") }

            val combined = "$statusRaw $detailText".lowercase()
            val status = when {
                "suspend" in combined || "red card" in combined || "ban" in combined -> PlayerInjuryStatus.SUSPENDED
                "doubt" in combined -> PlayerInjuryStatus.DOUBTFUL
                "day" in combined || "questionable" in combined -> PlayerInjuryStatus.DAY_TO_DAY
                else -> PlayerInjuryStatus.OUT
            }
            val translatedReason = translateInjuryReason(detailText, status)
            val retRaw = details?.optString("returnDate").orEmpty()
            val retDisplay = if (retRaw.length >= 10) retRaw.take(10) else ""

            result[key] = InjuredPlayerInfo(
                athleteId = key,
                playerName = name,
                jersey = jersey,
                position = pos,
                headshotUrl = headshot,
                teamId = teamId,
                teamName = teamName,
                isHome = isHome,
                status = status,
                reason = translatedReason,
                returnDateDisplay = retDisplay
            )
        }

        // 1. Summary root.injuries[]
        val summaryInjuries = root.optJSONArray("injuries")
        if (summaryInjuries != null) {
            for (i in 0 until summaryInjuries.length()) {
                val block = summaryInjuries.optJSONObject(i) ?: continue
                val blockTeamId = block.optJSONObject("team")?.optString("id").orEmpty()
                if (blockTeamId == teamId || blockTeamId.isBlank()) {
                    val list = block.optJSONArray("injuries") ?: continue
                    for (j in 0 until list.length()) {
                        list.optJSONObject(j)?.let { addInjuryItem(it) }
                    }
                }
            }
        }

        // 2. Team endpoint ?enable=injuries
        if (!teamExtraJson.isNullOrBlank()) {
            val tRoot = runCatching { JSONObject(teamExtraJson) }.getOrNull()
            val tInjuries = tRoot?.optJSONObject("team")?.optJSONArray("injuries")
                ?: tRoot?.optJSONArray("injuries")
            if (tInjuries != null) {
                for (j in 0 until tInjuries.length()) {
                    tInjuries.optJSONObject(j)?.let { addInjuryItem(it) }
                }
            }
        }

        return result.values.toList()
    }

    private fun translateInjuryReason(raw: String, status: PlayerInjuryStatus): String {
        val lower = raw.lowercase()
        val mapped = when {
            "hamstring" in lower -> "Lesión en isquiotibiales"
            "knee" in lower || "acl" in lower || "meniscus" in lower -> "Lesión de rodilla"
            "ankle" in lower -> "Lesión de tobillo"
            "calf" in lower -> "Lesión de gemelo"
            "groin" in lower || "adductor" in lower -> "Molestia muscular / aductor"
            "thigh" in lower || "quad" in lower -> "Lesión de muslo"
            "muscle" in lower -> "Lesión muscular"
            "shoulder" in lower -> "Lesión de hombro"
            "back" in lower -> "Molestia de espalda"
            "foot" in lower || "toe" in lower -> "Lesión en el pie"
            "illness" in lower || "sick" in lower -> "Enfermedad / Indisposición"
            "concussion" in lower || "head" in lower -> "Conmoción / Golpe en cabeza"
            "red card" in lower || "yellow" in lower || "suspend" in lower -> "Sanción disciplinaria"
            "knock" in lower -> "Golpe / Contusión"
            raw.isNotBlank() && raw.length <= 42 -> raw
            status == PlayerInjuryStatus.SUSPENDED -> "Suspensión por tarjetas"
            status == PlayerInjuryStatus.DOUBTFUL -> "Duda física por confirmar"
            else -> "Baja médica reportada"
        }
        return mapped
    }
}
