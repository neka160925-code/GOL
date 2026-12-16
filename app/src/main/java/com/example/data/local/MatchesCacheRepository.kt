package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.DateFilterOption
import com.example.data.EventKind
import com.example.data.ExpandedMarkets
import com.example.data.FootballMatch
import com.example.data.GridironSituation
import com.example.data.LocalDateWindowHelper
import com.example.data.MatchEvent
import com.example.data.MatchMarketOdds
import com.example.data.MatchPrediction
import com.example.data.MatchStatItem
import com.example.data.MatchStatus
import com.example.data.SportMode
import com.example.data.StandingRow
import com.example.data.SupportedLeagues
import com.example.data.TeamSummary
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Context.matchesCacheDataStore: DataStore<Preferences> by preferencesDataStore(name = "tactiq_matches_cache")

data class CachedMatchesResult(
    val matches: List<FootballMatch>,
    val savedAtEpochMs: Long,
    val savedAtDisplay: String
)

class MatchesCacheRepository(private val context: Context) {

    companion object {
        private const val MAX_POOL_ITEMS = 140
        const val SCHEDULE_CACHE_TTL_MS = 4 * 60 * 60 * 1000L // 4 horas
    }

    private fun bucketKey(sport: SportMode, leagueSlug: String, dateOption: DateFilterOption) =
        stringPreferencesKey("cache_v2_${sport.name}_${leagueSlug}_${dateOption.name}")

    private fun poolKey(sport: SportMode) =
        stringPreferencesKey("cache_v2_pool_${sport.name}")

    private fun lastViewedSnapshotKey(sport: SportMode) =
        stringPreferencesKey("cache_v2_last_viewed_${sport.name}")

    private fun liveSnapshotKey(sport: SportMode) =
        stringPreferencesKey("cache_v2_live_snapshot_${sport.name}")

    suspend fun saveMatches(
        sport: SportMode,
        leagueSlug: String,
        dateOption: DateFilterOption,
        matches: List<FootballMatch>
    ) {
        val realMatches = matches.filterNot { it.id.startsWith("sim_") }
        if (realMatches.isEmpty()) return
        val nowMs = System.currentTimeMillis()
        val encoded = encodePayload(realMatches, nowMs)
        runCatching {
            context.matchesCacheDataStore.edit { prefs ->
                prefs[bucketKey(sport, leagueSlug, dateOption)] = encoded
                prefs[lastViewedSnapshotKey(sport)] = encoded

                val existingPool = decodePayload(prefs[poolKey(sport)].orEmpty())?.matches.orEmpty()
                val mergedPool = (realMatches + existingPool)
                    .distinctBy { "${it.leagueSlug}_${it.id}" }
                    .take(MAX_POOL_ITEMS)
                prefs[poolKey(sport)] = encodePayload(mergedPool, nowMs)
            }
        }
    }

    suspend fun loadLaunchSnapshot(
        sport: SportMode,
        leagueSlug: String,
        dateOption: DateFilterOption
    ): CachedMatchesResult? {
        return loadMatches(sport, leagueSlug, dateOption) ?: runCatching {
            val prefs = context.matchesCacheDataStore.data.first()
            val snap = decodePayload(prefs[lastViewedSnapshotKey(sport)].orEmpty())
                ?: return@runCatching null
            val allSlug = SupportedLeagues.allChipFor(sport).slug
            val scoped = if (leagueSlug == allSlug || leagueSlug == "all") {
                snap.matches
            } else {
                snap.matches.filter { it.leagueSlug == leagueSlug }.ifEmpty { snap.matches }
            }
            if (scoped.isEmpty()) return@runCatching null
            refreshLocalDisplays(snap.copy(matches = scoped))
        }.getOrNull()
    }

    suspend fun loadFreshScheduleCache(
        sport: SportMode,
        leagueSlug: String,
        dateOption: DateFilterOption,
        nowMs: Long = System.currentTimeMillis()
    ): CachedMatchesResult? {
        return runCatching {
            val prefs = context.matchesCacheDataStore.data.first()
            val exact = decodePayload(prefs[bucketKey(sport, leagueSlug, dateOption)].orEmpty())
                ?: return@runCatching null
            if (exact.matches.isEmpty() || exact.savedAtEpochMs <= 0L) return@runCatching null

            val ageMs = nowMs - exact.savedAtEpochMs
            if (ageMs !in 0 until SCHEDULE_CACHE_TTL_MS) return@runCatching null

            // Solo reutilizar caché automáticamente cuando todos son programados o finalizados
            // y ningún partido programado ha cruzado ya su hora de inicio.
            val requiresLiveCheck = exact.matches.any { match ->
                match.status == MatchStatus.LIVE ||
                    (match.status == MatchStatus.PRE && match.dateEpochMs in 1L..nowMs)
            }
            if (requiresLiveCheck) return@runCatching null

            refreshLocalDisplays(exact)
        }.getOrNull()
    }

    suspend fun loadMatches(
        sport: SportMode,
        leagueSlug: String,
        dateOption: DateFilterOption
    ): CachedMatchesResult? {
        return runCatching {
            val prefs = context.matchesCacheDataStore.data.first()
            val exact = decodePayload(prefs[bucketKey(sport, leagueSlug, dateOption)].orEmpty())
            if (exact != null && exact.matches.isNotEmpty()) {
                return@runCatching refreshLocalDisplays(exact)
            }

            // Fallback: reuse the sport-wide cached pool filtered by league & ±12h local window
            val pool = decodePayload(prefs[poolKey(sport)].orEmpty()) ?: return@runCatching null
            val allSlug = SupportedLeagues.allChipFor(sport).slug
            val byLeague = if (leagueSlug == allSlug || leagueSlug == "all") {
                pool.matches
            } else {
                pool.matches.filter { it.leagueSlug == leagueSlug }
            }
            val filtered = LocalDateWindowHelper.filterMatchesForDateOption(
                matches = byLeague.filterNot { it.id.startsWith("sim_") },
                option = dateOption,
                nowMs = System.currentTimeMillis()
            )
            if (filtered.isEmpty()) return@runCatching null
            refreshLocalDisplays(pool.copy(matches = filtered))
        }.getOrNull()
    }

    suspend fun saveLiveSnapshot(
        sport: SportMode,
        liveMatches: List<FootballMatch>
    ) {
        val realLive = liveMatches.filterNot { it.id.startsWith("sim_") }
        if (realLive.isEmpty()) return
        val nowMs = System.currentTimeMillis()
        val encoded = encodePayload(realLive, nowMs)
        runCatching {
            context.matchesCacheDataStore.edit { prefs ->
                prefs[liveSnapshotKey(sport)] = encoded
            }
        }
    }

    suspend fun loadLiveFallback(sport: SportMode): CachedMatchesResult? {
        return runCatching {
            val prefs = context.matchesCacheDataStore.data.first()
            val directLive = decodePayload(prefs[liveSnapshotKey(sport)].orEmpty())
            if (directLive != null && directLive.matches.isNotEmpty()) {
                return@runCatching refreshLocalDisplays(directLive)
            }
            val pool = decodePayload(prefs[poolKey(sport)].orEmpty()) ?: return@runCatching null
            val liveCached = pool.matches.filter { it.status == MatchStatus.LIVE }
            if (liveCached.isEmpty()) return@runCatching null
            refreshLocalDisplays(pool.copy(matches = liveCached))
        }.getOrNull()
    }

    private fun refreshLocalDisplays(result: CachedMatchesResult): CachedMatchesResult {
        val updatedMatches = result.matches.map { match ->
            val epoch = match.dateIso.takeIf { it.isNotBlank() }
                ?.let { LocalDateWindowHelper.parseUtcIsoToEpochMillis(it) }
                ?: match.dateEpochMs.takeIf { it > 0L }
                ?: 0L
            if (epoch > 0L) {
                val (localTime, localDate) = LocalDateWindowHelper.formatEpochToLocal(epoch)
                val syncedStatusDetail = if (match.status == MatchStatus.PRE) {
                    when {
                        match.statusDetail.startsWith("Programado", ignoreCase = true) -> "Programado $localTime"
                        match.statusDetail.matches(Regex("""^\d{2}:\d{2}$""")) || match.statusDetail.isBlank() -> localTime
                        else -> match.statusDetail
                    }
                } else {
                    match.statusDetail
                }
                match.copy(
                    dateEpochMs = epoch,
                    localTimeDisplay = localTime,
                    localDateDisplay = localDate,
                    statusDetail = syncedStatusDetail
                )
            } else {
                match
            }
        }
        return result.copy(matches = updatedMatches)
    }

    private fun encodePayload(matches: List<FootballMatch>, savedAtMs: Long): String {
        val root = JSONObject()
        root.put("savedAtMs", savedAtMs)
        val arr = JSONArray()
        matches.forEach { m ->
            arr.put(encodeMatch(m))
        }
        root.put("matches", arr)
        return root.toString()
    }

    private fun decodePayload(raw: String): CachedMatchesResult? {
        if (raw.isBlank()) return null
        return runCatching {
            val root = JSONObject(raw)
            val savedAtMs = root.optLong("savedAtMs", 0L)
            val arr = root.optJSONArray("matches") ?: return@runCatching null
            val list = (0 until arr.length()).mapNotNull { idx ->
                arr.optJSONObject(idx)?.let(::decodeMatch)
            }.filterNot { it.id.startsWith("sim_") }
            if (list.isEmpty()) return@runCatching null
            val fmt = SimpleDateFormat("dd MMM HH:mm", Locale("es", "ES"))
            val savedText = if (savedAtMs > 0L) fmt.format(Date(savedAtMs)) else "reciente"
            CachedMatchesResult(
                matches = list,
                savedAtEpochMs = savedAtMs,
                savedAtDisplay = savedText
            )
        }.getOrNull()
    }

    private fun encodeMatch(m: FootballMatch): JSONObject = JSONObject().apply {
        put("id", m.id)
        put("leagueSlug", m.leagueSlug)
        put("leagueName", m.leagueName)
        put("dateIso", m.dateIso)
        put("dateEpochMs", m.dateEpochMs)
        put("localTimeDisplay", m.localTimeDisplay)
        put("localDateDisplay", m.localDateDisplay)
        put("status", m.status.name)
        put("statusDetail", m.statusDetail)
        put("clockDisplay", m.clockDisplay)
        put("currentMinute", m.currentMinute)
        put("venue", m.venue)
        put("isNeutralSite", m.isNeutralSite)
        put("oddsDetails", m.oddsDetails)
        put("spreadLine", m.spreadLine)
        put("overUnderLine", m.overUnderLine)
        put("stageLabel", m.stageLabel)
        put("isKnockoutStage", m.isKnockoutStage)
        put("sport", m.sport.name)
        if (m.broadcastChannels.isNotEmpty()) {
            put("broadcastChannels", JSONArray(m.broadcastChannels))
        }
        m.marketOdds?.let { put("marketOdds", encodeMarketOdds(it)) }
        put("homeTeam", encodeTeam(m.homeTeam))
        put("awayTeam", encodeTeam(m.awayTeam))
        put("prediction", encodePrediction(m.prediction))
        m.homeStanding?.let { put("homeStanding", encodeStanding(it)) }
        m.awayStanding?.let { put("awayStanding", encodeStanding(it)) }
        m.gridironSituation?.let { sit ->
            put(
                "gridironSituation",
                JSONObject().apply {
                    put("quarter", sit.quarter)
                    put("down", sit.down)
                    put("distance", sit.distance)
                    put("yardLineFromHomeGoal", sit.yardLineFromHomeGoal)
                    put("possessionTeamId", sit.possessionTeamId)
                    put("possessionIsHome", sit.possessionIsHome)
                    put("downDistanceText", sit.downDistanceText)
                    put("isRedZone", sit.isRedZone)
                    put("lastPlayText", sit.lastPlayText)
                    put("yardLineDisplay", sit.yardLineDisplay)
                }
            )
        }
        val cachedEvents = m.events
            .filter {
                it.kind in setOf(
                    EventKind.GOAL,
                    EventKind.PENALTY_GOAL,
                    EventKind.OWN_GOAL,
                    EventKind.RED_CARD,
                    EventKind.SHOT,
                    EventKind.CORNER
                )
            }
            .take(24)
        if (cachedEvents.isNotEmpty()) {
            put(
                "events",
                JSONArray().apply {
                    cachedEvents.forEach { ev ->
                        put(
                            JSONObject().apply {
                                put("id", ev.id)
                                put("minuteDisplay", ev.minuteDisplay)
                                put("minuteValue", ev.minuteValue)
                                put("kind", ev.kind.name)
                                put("teamId", ev.teamId)
                                put("isHome", ev.isHome)
                                put("playerName", ev.playerName)
                                put("detailText", ev.detailText)
                                put("isKeyEvent", ev.isKeyEvent)
                            }
                        )
                    }
                }
            )
        }
        if (m.stats.isNotEmpty()) {
            put(
                "stats",
                JSONArray().apply {
                    m.stats.take(10).forEach { st ->
                        put(
                            JSONObject().apply {
                                put("key", st.key)
                                put("label", st.label)
                                put("homeDisplay", st.homeDisplay)
                                put("awayDisplay", st.awayDisplay)
                                put("homeValue", st.homeValue.toDouble())
                                put("awayValue", st.awayValue.toDouble())
                            }
                        )
                    }
                }
            )
        }
    }

    private fun decodeMatch(obj: JSONObject): FootballMatch? {
        val id = obj.optString("id").takeIf { it.isNotBlank() } ?: return null
        val homeObj = obj.optJSONObject("homeTeam") ?: return null
        val awayObj = obj.optJSONObject("awayTeam") ?: return null
        val status = runCatching { MatchStatus.valueOf(obj.optString("status")) }
            .getOrDefault(MatchStatus.PRE)
        val sport = runCatching { SportMode.valueOf(obj.optString("sport")) }
            .getOrDefault(SportMode.SOCCER)

        val sitObj = obj.optJSONObject("gridironSituation")
        val situation = sitObj?.let {
            GridironSituation(
                quarter = it.optInt("quarter", 1),
                down = it.optInt("down", 0),
                distance = it.optInt("distance", 10),
                yardLineFromHomeGoal = it.optInt("yardLineFromHomeGoal", 50),
                possessionTeamId = it.optString("possessionTeamId"),
                possessionIsHome = it.optBoolean("possessionIsHome", true),
                downDistanceText = it.optString("downDistanceText"),
                isRedZone = it.optBoolean("isRedZone", false),
                lastPlayText = it.optString("lastPlayText"),
                yardLineDisplay = it.optString("yardLineDisplay")
            )
        }

        val eventsArr = obj.optJSONArray("events")
        val cachedEvents = if (eventsArr != null) {
            (0 until eventsArr.length()).mapNotNull { idx ->
                val eObj = eventsArr.optJSONObject(idx) ?: return@mapNotNull null
                val kind = runCatching { EventKind.valueOf(eObj.optString("kind")) }
                    .getOrNull() ?: return@mapNotNull null
                MatchEvent(
                    id = eObj.optString("id", "ev_$idx"),
                    minuteDisplay = eObj.optString("minuteDisplay"),
                    minuteValue = eObj.optInt("minuteValue", 0),
                    kind = kind,
                    teamId = eObj.optString("teamId"),
                    isHome = eObj.optBoolean("isHome", true),
                    playerName = eObj.optString("playerName"),
                    detailText = eObj.optString("detailText"),
                    isKeyEvent = eObj.optBoolean("isKeyEvent", false)
                )
            }
        } else emptyList()

        val statsArr = obj.optJSONArray("stats")
        val cachedStats = if (statsArr != null) {
            (0 until statsArr.length()).mapNotNull { idx ->
                val sObj = statsArr.optJSONObject(idx) ?: return@mapNotNull null
                val key = sObj.optString("key").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                MatchStatItem(
                    key = key,
                    label = sObj.optString("label", key),
                    homeDisplay = sObj.optString("homeDisplay"),
                    awayDisplay = sObj.optString("awayDisplay"),
                    homeValue = sObj.optDouble("homeValue", 0.0).toFloat(),
                    awayValue = sObj.optDouble("awayValue", 0.0).toFloat()
                )
            }
        } else emptyList()

        val broadcastsArr = obj.optJSONArray("broadcastChannels")
        val broadcastChannels = if (broadcastsArr != null) {
            (0 until broadcastsArr.length()).mapNotNull { idx ->
                broadcastsArr.optString(idx).trim().takeIf { it.isNotBlank() }
            }
        } else emptyList()

        return FootballMatch(
            id = id,
            leagueSlug = obj.optString("leagueSlug", "all"),
            leagueName = obj.optString("leagueName", "Competición"),
            dateIso = obj.optString("dateIso"),
            dateEpochMs = obj.optLong("dateEpochMs", 0L),
            localTimeDisplay = obj.optString("localTimeDisplay", "--:--"),
            localDateDisplay = obj.optString("localDateDisplay"),
            status = status,
            statusDetail = obj.optString("statusDetail"),
            clockDisplay = obj.optString("clockDisplay"),
            currentMinute = obj.optInt("currentMinute", 0),
            venue = obj.optString("venue"),
            isNeutralSite = obj.optBoolean("isNeutralSite", false),
            homeTeam = decodeTeam(homeObj),
            awayTeam = decodeTeam(awayObj),
            stats = cachedStats,
            events = cachedEvents,
            prediction = decodePrediction(obj.optJSONObject("prediction")),
            homeStanding = obj.optJSONObject("homeStanding")?.let(::decodeStanding),
            awayStanding = obj.optJSONObject("awayStanding")?.let(::decodeStanding),
            oddsDetails = obj.optString("oddsDetails"),
            spreadLine = obj.optString("spreadLine"),
            overUnderLine = obj.optString("overUnderLine"),
            marketOdds = obj.optJSONObject("marketOdds")?.let(::decodeMarketOdds),
            stageLabel = obj.optString("stageLabel"),
            isKnockoutStage = obj.optBoolean("isKnockoutStage", false),
            broadcastChannels = broadcastChannels,
            sport = sport,
            gridironSituation = situation
        )
    }

    private fun encodeMarketOdds(mo: MatchMarketOdds) = JSONObject().apply {
        put("providerName", mo.providerName)
        put("homeMoneyline", mo.homeMoneyline)
        put("drawMoneyline", mo.drawMoneyline)
        put("awayMoneyline", mo.awayMoneyline)
        mo.homeImpliedProbPct?.let { put("homeImpliedProbPct", it) }
        mo.drawImpliedProbPct?.let { put("drawImpliedProbPct", it) }
        mo.awayImpliedProbPct?.let { put("awayImpliedProbPct", it) }
        mo.overUnderLine?.let { put("overUnderLine", it) }
        put("overOdds", mo.overOdds)
        put("underOdds", mo.underOdds)
        mo.overImpliedProbPct?.let { put("overImpliedProbPct", it) }
        mo.underImpliedProbPct?.let { put("underImpliedProbPct", it) }
        put("spreadDetails", mo.spreadDetails)
        mo.spreadValue?.let { put("spreadValue", it) }
        put("homeSpreadOdds", mo.homeSpreadOdds)
        put("awaySpreadOdds", mo.awaySpreadOdds)
        mo.homeSpreadImpliedProbPct?.let { put("homeSpreadImpliedProbPct", it) }
        mo.awaySpreadImpliedProbPct?.let { put("awaySpreadImpliedProbPct", it) }
    }

    private fun decodeMarketOdds(obj: JSONObject): MatchMarketOdds? {
        val mo = MatchMarketOdds(
            providerName = obj.optString("providerName"),
            homeMoneyline = obj.optString("homeMoneyline"),
            drawMoneyline = obj.optString("drawMoneyline"),
            awayMoneyline = obj.optString("awayMoneyline"),
            homeImpliedProbPct = if (obj.has("homeImpliedProbPct") && !obj.isNull("homeImpliedProbPct")) obj.optInt("homeImpliedProbPct") else null,
            drawImpliedProbPct = if (obj.has("drawImpliedProbPct") && !obj.isNull("drawImpliedProbPct")) obj.optInt("drawImpliedProbPct") else null,
            awayImpliedProbPct = if (obj.has("awayImpliedProbPct") && !obj.isNull("awayImpliedProbPct")) obj.optInt("awayImpliedProbPct") else null,
            overUnderLine = if (obj.has("overUnderLine") && !obj.isNull("overUnderLine")) obj.optDouble("overUnderLine") else null,
            overOdds = obj.optString("overOdds"),
            underOdds = obj.optString("underOdds"),
            overImpliedProbPct = if (obj.has("overImpliedProbPct") && !obj.isNull("overImpliedProbPct")) obj.optInt("overImpliedProbPct") else null,
            underImpliedProbPct = if (obj.has("underImpliedProbPct") && !obj.isNull("underImpliedProbPct")) obj.optInt("underImpliedProbPct") else null,
            spreadDetails = obj.optString("spreadDetails"),
            spreadValue = if (obj.has("spreadValue") && !obj.isNull("spreadValue")) obj.optDouble("spreadValue") else null,
            homeSpreadOdds = obj.optString("homeSpreadOdds"),
            awaySpreadOdds = obj.optString("awaySpreadOdds"),
            homeSpreadImpliedProbPct = if (obj.has("homeSpreadImpliedProbPct") && !obj.isNull("homeSpreadImpliedProbPct")) obj.optInt("homeSpreadImpliedProbPct") else null,
            awaySpreadImpliedProbPct = if (obj.has("awaySpreadImpliedProbPct") && !obj.isNull("awaySpreadImpliedProbPct")) obj.optInt("awaySpreadImpliedProbPct") else null
        )
        return mo.takeIf { it.hasAnyData }
    }

    private fun encodeTeam(t: TeamSummary) = JSONObject().apply {
        put("id", t.id)
        put("name", t.name)
        put("shortName", t.shortName)
        put("abbreviation", t.abbreviation)
        put("logoUrl", t.logoUrl)
        put("colorHex", t.colorHex)
        t.score?.let { put("score", it) }
        put("form", t.form)
        put("recordSummary", t.recordSummary)
        if (t.quarterScores.isNotEmpty()) {
            put("quarterScores", JSONArray(t.quarterScores))
        }
    }

    private fun decodeTeam(obj: JSONObject): TeamSummary {
        val qsArr = obj.optJSONArray("quarterScores")
        val quarterScores = if (qsArr != null) {
            (0 until qsArr.length()).map { qsArr.optInt(it, 0) }
        } else emptyList()
        return TeamSummary(
            id = obj.optString("id"),
            name = obj.optString("name"),
            shortName = obj.optString("shortName"),
            abbreviation = obj.optString("abbreviation"),
            logoUrl = obj.optString("logoUrl"),
            colorHex = obj.optString("colorHex", "00E676"),
            score = if (obj.has("score") && !obj.isNull("score")) obj.optInt("score") else null,
            form = obj.optString("form"),
            recordSummary = obj.optString("recordSummary"),
            quarterScores = quarterScores
        )
    }

    private fun encodeStanding(s: StandingRow) = JSONObject().apply {
        put("rank", s.rank)
        put("teamId", s.teamId)
        put("teamName", s.teamName)
        put("shortName", s.shortName)
        put("logoUrl", s.logoUrl)
        put("played", s.played)
        put("wins", s.wins)
        put("draws", s.draws)
        put("losses", s.losses)
        put("goalsFor", s.goalsFor)
        put("goalsAgainst", s.goalsAgainst)
        put("goalDiff", s.goalDiff)
        put("points", s.points)
        put("form", s.form)
        put("groupName", s.groupName)
    }

    private fun decodeStanding(obj: JSONObject) = StandingRow(
        rank = obj.optInt("rank"),
        teamId = obj.optString("teamId"),
        teamName = obj.optString("teamName"),
        shortName = obj.optString("shortName").ifBlank { obj.optString("teamName") },
        logoUrl = obj.optString("logoUrl"),
        played = obj.optInt("played"),
        wins = obj.optInt("wins"),
        draws = obj.optInt("draws"),
        losses = obj.optInt("losses"),
        goalsFor = obj.optInt("goalsFor"),
        goalsAgainst = obj.optInt("goalsAgainst"),
        goalDiff = obj.optInt("goalDiff"),
        points = obj.optInt("points"),
        form = obj.optString("form"),
        groupName = obj.optString("groupName")
    )

    private fun encodePrediction(p: MatchPrediction) = JSONObject().apply {
        put("homeWinProb", p.homeWinProb)
        put("drawProb", p.drawProb)
        put("awayWinProb", p.awayWinProb)
        put("expectedHomeGoals", p.expectedHomeGoals)
        put("expectedAwayGoals", p.expectedAwayGoals)
        put("over25Prob", p.over25Prob)
        put("bttsProb", p.bttsProb)
        put("doubleChance1X", p.doubleChance1X)
        put("doubleChanceX2", p.doubleChanceX2)
        put("topScoreline", p.topScoreline)
        put("topScorelineProb", p.topScorelineProb)
        put("recommendedMarket", p.recommendedMarket)
        put("confidenceLabel", p.confidenceLabel)
        val em = p.expandedMarkets
        put(
            "expanded",
            JSONObject().apply {
                put("over15Prob", em.over15Prob)
                put("under25Prob", em.under25Prob)
                put("over35Prob", em.over35Prob)
                put("htOver05Prob", em.htOver05Prob)
                put("ahHomeMinus15Prob", em.ahHomeMinus15Prob)
                put("ahAwayMinus15Prob", em.ahAwayMinus15Prob)
                put("ahHomeDnbProb", em.ahHomeDnbProb)
                put("ahAwayDnbProb", em.ahAwayDnbProb)
                put("expectedHomeCorners", em.expectedHomeCorners)
                put("expectedAwayCorners", em.expectedAwayCorners)
                put("cornersOver85Prob", em.cornersOver85Prob)
                put("cornersOver95Prob", em.cornersOver95Prob)
                put("nflSpreadHomeMinus35Prob", em.nflSpreadHomeMinus35Prob)
                put("nflSpreadAwayMinus35Prob", em.nflSpreadAwayMinus35Prob)
                put("nflSpreadHomePlus35Prob", em.nflSpreadHomePlus35Prob)
                put("nflSpreadAwayPlus35Prob", em.nflSpreadAwayPlus35Prob)
                put("nflTotalOver415Prob", em.nflTotalOver415Prob)
                put("nflTotalOver445Prob", em.nflTotalOver445Prob)
                put("nflTotalUnder445Prob", em.nflTotalUnder445Prob)
                put("nflTotalOver485Prob", em.nflTotalOver485Prob)
                put("nflFirstHalfOver215Prob", em.nflFirstHalfOver215Prob)
            }
        )
    }

    private fun decodePrediction(obj: JSONObject?): MatchPrediction {
        if (obj == null) {
            return MatchPrediction(
                homeWinProb = 40,
                drawProb = 28,
                awayWinProb = 32,
                expectedHomeGoals = 1.4,
                expectedAwayGoals = 1.1,
                over25Prob = 50,
                bttsProb = 52,
                topScoreline = "1 - 1",
                topScorelineProb = 14,
                doubleChance1X = 68,
                doubleChanceX2 = 60,
                recommendedMarket = "Doble Oportunidad 1X",
                confidenceLabel = "Media"
            )
        }
        val emObj = obj.optJSONObject("expanded")
        val expanded = if (emObj != null) {
            ExpandedMarkets(
                over15Prob = emObj.optInt("over15Prob", 72),
                under25Prob = emObj.optInt("under25Prob", 50),
                over35Prob = emObj.optInt("over35Prob", 28),
                htOver05Prob = emObj.optInt("htOver05Prob", 68),
                ahHomeMinus15Prob = emObj.optInt("ahHomeMinus15Prob", 24),
                ahAwayMinus15Prob = emObj.optInt("ahAwayMinus15Prob", 18),
                ahHomeDnbProb = emObj.optInt("ahHomeDnbProb", 54),
                ahAwayDnbProb = emObj.optInt("ahAwayDnbProb", 46),
                expectedHomeCorners = emObj.optDouble("expectedHomeCorners", 5.1),
                expectedAwayCorners = emObj.optDouble("expectedAwayCorners", 4.3),
                cornersOver85Prob = emObj.optInt("cornersOver85Prob", 58),
                cornersOver95Prob = emObj.optInt("cornersOver95Prob", 46),
                nflSpreadHomeMinus35Prob = emObj.optInt("nflSpreadHomeMinus35Prob", 48),
                nflSpreadAwayMinus35Prob = emObj.optInt("nflSpreadAwayMinus35Prob", 40),
                nflSpreadHomePlus35Prob = emObj.optInt("nflSpreadHomePlus35Prob", 60),
                nflSpreadAwayPlus35Prob = emObj.optInt("nflSpreadAwayPlus35Prob", 52),
                nflTotalOver415Prob = emObj.optInt("nflTotalOver415Prob", 58),
                nflTotalOver445Prob = emObj.optInt("nflTotalOver445Prob", 50),
                nflTotalUnder445Prob = emObj.optInt("nflTotalUnder445Prob", 50),
                nflTotalOver485Prob = emObj.optInt("nflTotalOver485Prob", 38),
                nflFirstHalfOver215Prob = emObj.optInt("nflFirstHalfOver215Prob", 52)
            )
        } else {
            ExpandedMarkets()
        }

        return MatchPrediction(
            homeWinProb = obj.optInt("homeWinProb", 40),
            drawProb = obj.optInt("drawProb", 28),
            awayWinProb = obj.optInt("awayWinProb", 32),
            expectedHomeGoals = obj.optDouble("expectedHomeGoals", 1.4),
            expectedAwayGoals = obj.optDouble("expectedAwayGoals", 1.1),
            over25Prob = obj.optInt("over25Prob", 50),
            bttsProb = obj.optInt("bttsProb", 52),
            topScoreline = obj.optString("topScoreline", "1 - 1"),
            topScorelineProb = obj.optInt("topScorelineProb", 14),
            doubleChance1X = obj.optInt("doubleChance1X", 68),
            doubleChanceX2 = obj.optInt("doubleChanceX2", 60),
            recommendedMarket = obj.optString("recommendedMarket", "Doble Oportunidad 1X"),
            confidenceLabel = obj.optString("confidenceLabel", "Media"),
            expandedMarkets = expanded
        )
    }
}
