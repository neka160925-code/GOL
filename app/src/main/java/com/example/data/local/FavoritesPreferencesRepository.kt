package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.AlertPreferences
import com.example.data.FootballMatch
import com.example.data.LeagueTeamOption
import com.example.data.MatchStatus
import com.example.data.SportMode
import com.example.data.TeamAlertFilter
import com.example.data.WatchedMatchTarget
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.favoritesDataStore: DataStore<Preferences> by preferencesDataStore(name = "golmetrics_favorites")

class FavoritesPreferencesRepository(private val context: Context) {

    private object Keys {
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val NOTIFY_KICKOFF = booleanPreferencesKey("notify_kickoff")
        val NOTIFY_GOALS = booleanPreferencesKey("notify_goals")
        val NOTIFY_RED_CARDS = booleanPreferencesKey("notify_red_cards")
        val NOTIFY_LIVE_PRESSURE = booleanPreferencesKey("notify_live_pressure")
        val PRESSURE_SCOPE_ALL_LIVE = booleanPreferencesKey("pressure_scope_all_live")
        val BACKGROUND_INSTANT_ALERTS = booleanPreferencesKey("background_instant_alerts")
        val AUTO_PIN_FAVORITE_LIVE_BAR = booleanPreferencesKey("auto_pin_favorite_live_bar")
        val FAVORITE_TEAM_IDS = stringSetPreferencesKey("favorite_team_ids")
        val FAVORITE_LEAGUE_SLUGS = stringSetPreferencesKey("favorite_league_slugs")
        val FAVORITE_TEAMS_META_JSON = stringPreferencesKey("favorite_teams_meta_json")
        val SCHEDULED_ALERT_MATCH_IDS = stringSetPreferencesKey("scheduled_alert_match_ids")
        val WATCHED_MATCHES_META_JSON = stringPreferencesKey("watched_matches_meta_json")
        val TEAM_ALERT_FILTERS_JSON = stringPreferencesKey("team_alert_filters_json")
    }

    val preferencesFlow: Flow<AlertPreferences> = context.favoritesDataStore.data.map { prefs ->
        val teamIds = prefs[Keys.FAVORITE_TEAM_IDS] ?: emptySet()
        val leagueSlugs = prefs[Keys.FAVORITE_LEAGUE_SLUGS] ?: emptySet()
        val scheduledIds = prefs[Keys.SCHEDULED_ALERT_MATCH_IDS] ?: emptySet()
        val metaList = parseTeamsMetaJson(prefs[Keys.FAVORITE_TEAMS_META_JSON].orEmpty())
            .filter { it.teamId in teamIds }
        val watchedMatches = parseWatchedMatchesJson(prefs[Keys.WATCHED_MATCHES_META_JSON].orEmpty())
            .filter { it.matchId in scheduledIds }
        val teamFilters = parseTeamAlertFiltersJson(prefs[Keys.TEAM_ALERT_FILTERS_JSON].orEmpty())
            .filterKeys { it in teamIds }

        AlertPreferences(
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            notifyKickoff = prefs[Keys.NOTIFY_KICKOFF] ?: true,
            notifyGoals = prefs[Keys.NOTIFY_GOALS] ?: true,
            notifyRedCards = prefs[Keys.NOTIFY_RED_CARDS] ?: true,
            notifyLivePressure = prefs[Keys.NOTIFY_LIVE_PRESSURE] ?: true,
            pressureScopeAllLive = prefs[Keys.PRESSURE_SCOPE_ALL_LIVE] ?: false,
            backgroundInstantAlerts = prefs[Keys.BACKGROUND_INSTANT_ALERTS] ?: true,
            autoPinFavoriteLiveBar = prefs[Keys.AUTO_PIN_FAVORITE_LIVE_BAR] ?: true,
            favoriteTeamIds = teamIds,
            favoriteLeagueSlugs = leagueSlugs,
            favoriteTeamsMeta = metaList,
            scheduledAlertMatchIds = scheduledIds,
            watchedMatchesMeta = watchedMatches,
            teamAlertFilters = teamFilters
        )
    }

    suspend fun toggleFavoriteTeam(team: LeagueTeamOption) {
        if (team.teamId.isBlank()) return
        context.favoritesDataStore.edit { prefs ->
            val currentIds = prefs[Keys.FAVORITE_TEAM_IDS]?.toMutableSet() ?: mutableSetOf()
            val currentMeta = parseTeamsMetaJson(prefs[Keys.FAVORITE_TEAMS_META_JSON].orEmpty())
                .associateBy { it.teamId }
                .toMutableMap()
            val currentFilters = parseTeamAlertFiltersJson(prefs[Keys.TEAM_ALERT_FILTERS_JSON].orEmpty())
                .toMutableMap()

            if (currentIds.contains(team.teamId)) {
                currentIds.remove(team.teamId)
                currentMeta.remove(team.teamId)
                currentFilters.remove(team.teamId)
            } else {
                currentIds.add(team.teamId)
                currentMeta[team.teamId] = team
                currentFilters.putIfAbsent(team.teamId, TeamAlertFilter())
            }
            prefs[Keys.FAVORITE_TEAM_IDS] = currentIds
            prefs[Keys.FAVORITE_TEAMS_META_JSON] = encodeTeamsMetaJson(currentMeta.values.toList())
            prefs[Keys.TEAM_ALERT_FILTERS_JSON] = encodeTeamAlertFiltersJson(currentFilters)
        }
    }

    suspend fun updateTeamAlertFilter(
        teamId: String,
        transform: (TeamAlertFilter) -> TeamAlertFilter
    ) {
        if (teamId.isBlank()) return
        context.favoritesDataStore.edit { prefs ->
            val currentFilters = parseTeamAlertFiltersJson(prefs[Keys.TEAM_ALERT_FILTERS_JSON].orEmpty())
                .toMutableMap()
            val existing = currentFilters[teamId] ?: TeamAlertFilter()
            currentFilters[teamId] = transform(existing)
            prefs[Keys.TEAM_ALERT_FILTERS_JSON] = encodeTeamAlertFiltersJson(currentFilters)
        }
    }

    suspend fun toggleFavoriteLeague(leagueSlug: String) {
        if (leagueSlug.isBlank() || leagueSlug == "all" || leagueSlug == "all_american") return
        context.favoritesDataStore.edit { prefs ->
            val current = prefs[Keys.FAVORITE_LEAGUE_SLUGS]?.toMutableSet() ?: mutableSetOf()
            if (current.contains(leagueSlug)) current.remove(leagueSlug) else current.add(leagueSlug)
            prefs[Keys.FAVORITE_LEAGUE_SLUGS] = current
        }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.favoritesDataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun setNotifyKickoff(enabled: Boolean) {
        context.favoritesDataStore.edit { it[Keys.NOTIFY_KICKOFF] = enabled }
    }

    suspend fun setNotifyGoals(enabled: Boolean) {
        context.favoritesDataStore.edit { it[Keys.NOTIFY_GOALS] = enabled }
    }

    suspend fun setNotifyRedCards(enabled: Boolean) {
        context.favoritesDataStore.edit { it[Keys.NOTIFY_RED_CARDS] = enabled }
    }

    suspend fun setNotifyLivePressure(enabled: Boolean) {
        context.favoritesDataStore.edit { it[Keys.NOTIFY_LIVE_PRESSURE] = enabled }
    }

    suspend fun setPressureScopeAllLive(enabled: Boolean) {
        context.favoritesDataStore.edit { it[Keys.PRESSURE_SCOPE_ALL_LIVE] = enabled }
    }

    suspend fun setBackgroundInstantAlerts(enabled: Boolean) {
        context.favoritesDataStore.edit { it[Keys.BACKGROUND_INSTANT_ALERTS] = enabled }
    }

    suspend fun setAutoPinFavoriteLiveBar(enabled: Boolean) {
        context.favoritesDataStore.edit { it[Keys.AUTO_PIN_FAVORITE_LIVE_BAR] = enabled }
    }

    suspend fun setMatchReminderScheduled(matchId: String, scheduled: Boolean) {
        if (matchId.isBlank()) return
        context.favoritesDataStore.edit { prefs ->
            val current = prefs[Keys.SCHEDULED_ALERT_MATCH_IDS]?.toMutableSet() ?: mutableSetOf()
            if (scheduled) current.add(matchId) else current.remove(matchId)
            prefs[Keys.SCHEDULED_ALERT_MATCH_IDS] = current
            if (!scheduled) {
                val metaMap = parseWatchedMatchesJson(prefs[Keys.WATCHED_MATCHES_META_JSON].orEmpty())
                    .associateBy { it.matchId }
                    .toMutableMap()
                metaMap.remove(matchId)
                prefs[Keys.WATCHED_MATCHES_META_JSON] = encodeWatchedMatchesJson(metaMap.values.toList())
            }
        }
    }

    suspend fun setWatchedMatch(match: FootballMatch, watched: Boolean) {
        if (match.id.isBlank()) return
        context.favoritesDataStore.edit { prefs ->
            val current = prefs[Keys.SCHEDULED_ALERT_MATCH_IDS]?.toMutableSet() ?: mutableSetOf()
            val metaMap = parseWatchedMatchesJson(prefs[Keys.WATCHED_MATCHES_META_JSON].orEmpty())
                .associateBy { it.matchId }
                .toMutableMap()
            if (watched) {
                current.add(match.id)
                metaMap[match.id] = WatchedMatchTarget(
                    matchId = match.id,
                    leagueSlug = match.leagueSlug,
                    sport = match.sport,
                    homeName = match.homeTeam.shortName.ifBlank { match.homeTeam.name },
                    awayName = match.awayTeam.shortName.ifBlank { match.awayTeam.name },
                    dateEpochMs = match.dateEpochMs,
                    localTimeDisplay = match.localTimeDisplay,
                    lastKnownStatus = match.status
                )
            } else {
                current.remove(match.id)
                metaMap.remove(match.id)
            }
            prefs[Keys.SCHEDULED_ALERT_MATCH_IDS] = current
            prefs[Keys.WATCHED_MATCHES_META_JSON] = encodeWatchedMatchesJson(metaMap.values.toList())
        }
    }

    suspend fun syncWatchedMatchStatuses(statusByMatchId: Map<String, MatchStatus>) {
        if (statusByMatchId.isEmpty()) return
        context.favoritesDataStore.edit { prefs ->
            val currentIds = prefs[Keys.SCHEDULED_ALERT_MATCH_IDS]?.toMutableSet() ?: mutableSetOf()
            val metaList = parseWatchedMatchesJson(prefs[Keys.WATCHED_MATCHES_META_JSON].orEmpty())
            var changed = false
            val updatedMeta = mutableListOf<WatchedMatchTarget>()
            for (target in metaList) {
                val freshStatus = statusByMatchId[target.matchId]
                if (freshStatus == MatchStatus.POST) {
                    currentIds.remove(target.matchId)
                    changed = true
                } else if (freshStatus != null && freshStatus != target.lastKnownStatus) {
                    updatedMeta.add(target.copy(lastKnownStatus = freshStatus))
                    changed = true
                } else {
                    updatedMeta.add(target)
                }
            }
            for ((matchId, st) in statusByMatchId) {
                if (st == MatchStatus.POST && currentIds.remove(matchId)) {
                    changed = true
                }
            }
            if (changed) {
                prefs[Keys.SCHEDULED_ALERT_MATCH_IDS] = currentIds
                prefs[Keys.WATCHED_MATCHES_META_JSON] = encodeWatchedMatchesJson(updatedMeta)
            }
        }
    }

    private fun parseTeamsMetaJson(raw: String): List<LeagueTeamOption> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val id = obj.optString("teamId").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                LeagueTeamOption(
                    teamId = id,
                    name = obj.optString("name"),
                    shortName = obj.optString("shortName").ifBlank { obj.optString("name") },
                    logoUrl = obj.optString("logoUrl"),
                    rank = obj.optInt("rank", 0),
                    leagueSlug = obj.optString("leagueSlug", "")
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeTeamsMetaJson(teams: List<LeagueTeamOption>): String {
        val arr = JSONArray()
        teams.forEach { t ->
            arr.put(
                JSONObject().apply {
                    put("teamId", t.teamId)
                    put("name", t.name)
                    put("shortName", t.shortName)
                    put("logoUrl", t.logoUrl)
                    put("rank", t.rank)
                    put("leagueSlug", t.leagueSlug)
                }
            )
        }
        return arr.toString()
    }

    private fun parseWatchedMatchesJson(raw: String): List<WatchedMatchTarget> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val id = obj.optString("matchId").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val sport = runCatching { SportMode.valueOf(obj.optString("sport")) }
                    .getOrDefault(SportMode.SOCCER)
                val status = runCatching { MatchStatus.valueOf(obj.optString("lastKnownStatus")) }
                    .getOrDefault(MatchStatus.PRE)
                WatchedMatchTarget(
                    matchId = id,
                    leagueSlug = obj.optString("leagueSlug", "all"),
                    sport = sport,
                    homeName = obj.optString("homeName"),
                    awayName = obj.optString("awayName"),
                    dateEpochMs = obj.optLong("dateEpochMs", 0L),
                    localTimeDisplay = obj.optString("localTimeDisplay"),
                    lastKnownStatus = status
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeWatchedMatchesJson(items: List<WatchedMatchTarget>): String {
        val arr = JSONArray()
        items.forEach { t ->
            arr.put(
                JSONObject().apply {
                    put("matchId", t.matchId)
                    put("leagueSlug", t.leagueSlug)
                    put("sport", t.sport.name)
                    put("homeName", t.homeName)
                    put("awayName", t.awayName)
                    put("dateEpochMs", t.dateEpochMs)
                    put("localTimeDisplay", t.localTimeDisplay)
                    put("lastKnownStatus", t.lastKnownStatus.name)
                }
            )
        }
        return arr.toString()
    }

    private fun parseTeamAlertFiltersJson(raw: String): Map<String, TeamAlertFilter> {
        if (raw.isBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val result = linkedMapOf<String, TeamAlertFilter>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val teamId = keys.next()
                val item = obj.optJSONObject(teamId) ?: continue
                result[teamId] = TeamAlertFilter(
                    notifyGoals = item.optBoolean("goals", true),
                    notifyLineup = item.optBoolean("lineup", true),
                    notifyStartEnd = item.optBoolean("startEnd", true)
                )
            }
            result
        }.getOrDefault(emptyMap())
    }

    private fun encodeTeamAlertFiltersJson(filters: Map<String, TeamAlertFilter>): String {
        val obj = JSONObject()
        filters.forEach { (teamId, filter) ->
            obj.put(
                teamId,
                JSONObject().apply {
                    put("goals", filter.notifyGoals)
                    put("lineup", filter.notifyLineup)
                    put("startEnd", filter.notifyStartEnd)
                }
            )
        }
        return obj.toString()
    }
}
