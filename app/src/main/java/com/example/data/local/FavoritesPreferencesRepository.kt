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
import com.example.data.LeagueTeamOption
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
        val FAVORITE_TEAM_IDS = stringSetPreferencesKey("favorite_team_ids")
        val FAVORITE_LEAGUE_SLUGS = stringSetPreferencesKey("favorite_league_slugs")
        val FAVORITE_TEAMS_META_JSON = stringPreferencesKey("favorite_teams_meta_json")
        val SCHEDULED_ALERT_MATCH_IDS = stringSetPreferencesKey("scheduled_alert_match_ids")
    }

    val preferencesFlow: Flow<AlertPreferences> = context.favoritesDataStore.data.map { prefs ->
        val teamIds = prefs[Keys.FAVORITE_TEAM_IDS] ?: emptySet()
        val leagueSlugs = prefs[Keys.FAVORITE_LEAGUE_SLUGS] ?: emptySet()
        val scheduledIds = prefs[Keys.SCHEDULED_ALERT_MATCH_IDS] ?: emptySet()
        val metaList = parseTeamsMetaJson(prefs[Keys.FAVORITE_TEAMS_META_JSON].orEmpty())
            .filter { it.teamId in teamIds }

        AlertPreferences(
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            notifyKickoff = prefs[Keys.NOTIFY_KICKOFF] ?: true,
            notifyGoals = prefs[Keys.NOTIFY_GOALS] ?: true,
            notifyRedCards = prefs[Keys.NOTIFY_RED_CARDS] ?: true,
            notifyLivePressure = prefs[Keys.NOTIFY_LIVE_PRESSURE] ?: true,
            pressureScopeAllLive = prefs[Keys.PRESSURE_SCOPE_ALL_LIVE] ?: false,
            backgroundInstantAlerts = prefs[Keys.BACKGROUND_INSTANT_ALERTS] ?: true,
            favoriteTeamIds = teamIds,
            favoriteLeagueSlugs = leagueSlugs,
            favoriteTeamsMeta = metaList,
            scheduledAlertMatchIds = scheduledIds
        )
    }

    suspend fun toggleFavoriteTeam(team: LeagueTeamOption) {
        if (team.teamId.isBlank()) return
        context.favoritesDataStore.edit { prefs ->
            val currentIds = prefs[Keys.FAVORITE_TEAM_IDS]?.toMutableSet() ?: mutableSetOf()
            val currentMeta = parseTeamsMetaJson(prefs[Keys.FAVORITE_TEAMS_META_JSON].orEmpty())
                .associateBy { it.teamId }
                .toMutableMap()

            if (currentIds.contains(team.teamId)) {
                currentIds.remove(team.teamId)
                currentMeta.remove(team.teamId)
            } else {
                currentIds.add(team.teamId)
                currentMeta[team.teamId] = team
            }
            prefs[Keys.FAVORITE_TEAM_IDS] = currentIds
            prefs[Keys.FAVORITE_TEAMS_META_JSON] = encodeTeamsMetaJson(currentMeta.values.toList())
        }
    }

    suspend fun toggleFavoriteLeague(leagueSlug: String) {
        if (leagueSlug.isBlank() || leagueSlug == "all") return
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

    suspend fun setMatchReminderScheduled(matchId: String, scheduled: Boolean) {
        if (matchId.isBlank()) return
        context.favoritesDataStore.edit { prefs ->
            val current = prefs[Keys.SCHEDULED_ALERT_MATCH_IDS]?.toMutableSet() ?: mutableSetOf()
            if (scheduled) current.add(matchId) else current.remove(matchId)
            prefs[Keys.SCHEDULED_ALERT_MATCH_IDS] = current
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
}
