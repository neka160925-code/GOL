package com.example.widget

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.EventKind
import com.example.data.FootballMatch
import com.example.data.MatchStatus
import com.example.data.SportMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.first
import org.json.JSONObject

private val Context.tactiqWidgetDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "tactiq_home_widget_store"
)

data class TactiQWidgetSnapshot(
    val hasMatch: Boolean = false,
    val matchId: String = "",
    val leagueSlug: String = "all",
    val leagueName: String = "TactiQ AI",
    val sport: SportMode = SportMode.SOCCER,
    val status: MatchStatus = MatchStatus.PRE,
    val statusDetail: String = "",
    val clockDisplay: String = "",
    val homeName: String = "",
    val awayName: String = "",
    val homeAbbr: String = "",
    val awayAbbr: String = "",
    val homeScore: Int = 0,
    val awayScore: Int = 0,
    val venue: String = "",
    val localTimeDisplay: String = "",
    val localDateDisplay: String = "",
    val lastGoalSummary: String = "",
    val isFavoriteTeam: Boolean = false,
    val isRefreshing: Boolean = false,
    val lastUpdatedText: String = "",
    val emptySubtitle: String = "Toca para explorar partidos en TactiQ AI"
) {
    companion object {
        fun fromMatch(
            match: FootballMatch,
            isFavoriteTeam: Boolean,
            nowTimeText: String
        ): TactiQWidgetSnapshot {
            val latestGoal = match.events
                .filter {
                    it.kind == EventKind.GOAL ||
                        it.kind == EventKind.PENALTY_GOAL ||
                        it.kind == EventKind.OWN_GOAL
                }
                .maxByOrNull { it.minuteValue }
            val goalSummary = latestGoal?.let { ev ->
                val min = ev.minuteDisplay.ifBlank { "${ev.minuteValue}'" }
                val player = ev.playerName.ifBlank {
                    if (ev.isHome) match.homeTeam.shortName else match.awayTeam.shortName
                }
                "⚽ $min $player"
            }.orEmpty()

            return TactiQWidgetSnapshot(
                hasMatch = true,
                matchId = match.id,
                leagueSlug = match.leagueSlug,
                leagueName = match.leagueName.ifBlank { "Fútbol" },
                sport = match.sport,
                status = match.status,
                statusDetail = match.statusDetail,
                clockDisplay = match.clockDisplay,
                homeName = match.homeTeam.shortName.ifBlank { match.homeTeam.name },
                awayName = match.awayTeam.shortName.ifBlank { match.awayTeam.name },
                homeAbbr = match.homeTeam.abbreviation.ifBlank {
                    match.homeTeam.shortName.take(3).uppercase(Locale.ROOT)
                },
                awayAbbr = match.awayTeam.abbreviation.ifBlank {
                    match.awayTeam.shortName.take(3).uppercase(Locale.ROOT)
                },
                homeScore = match.homeTeam.score ?: 0,
                awayScore = match.awayTeam.score ?: 0,
                venue = match.venue,
                localTimeDisplay = match.localTimeDisplay,
                localDateDisplay = match.localDateDisplay,
                lastGoalSummary = goalSummary,
                isFavoriteTeam = isFavoriteTeam,
                isRefreshing = false,
                lastUpdatedText = nowTimeText
            )
        }
    }
}

object TactiQWidgetStore {
    private val KEY_SNAPSHOT_JSON = stringPreferencesKey("widget_snapshot_json")
    private val KEY_IS_REFRESHING = booleanPreferencesKey("widget_is_refreshing")

    fun nowClock(): String = SimpleDateFormat("HH:mm", Locale.US).format(Date())

    suspend fun load(context: Context): TactiQWidgetSnapshot {
        val prefs = runCatching {
            context.applicationContext.tactiqWidgetDataStore.data.first()
        }.getOrNull() ?: return TactiQWidgetSnapshot()

        val refreshing = prefs[KEY_IS_REFRESHING] ?: false
        val raw = prefs[KEY_SNAPSHOT_JSON].orEmpty()
        if (raw.isBlank()) {
            return TactiQWidgetSnapshot(isRefreshing = refreshing)
        }
        return runCatching {
            val obj = JSONObject(raw)
            val status = runCatching { MatchStatus.valueOf(obj.optString("status")) }
                .getOrDefault(MatchStatus.PRE)
            val sport = runCatching { SportMode.valueOf(obj.optString("sport")) }
                .getOrDefault(SportMode.SOCCER)
            TactiQWidgetSnapshot(
                hasMatch = obj.optBoolean("hasMatch", false),
                matchId = obj.optString("matchId"),
                leagueSlug = obj.optString("leagueSlug", "all"),
                leagueName = obj.optString("leagueName", "TactiQ AI"),
                sport = sport,
                status = status,
                statusDetail = obj.optString("statusDetail"),
                clockDisplay = obj.optString("clockDisplay"),
                homeName = obj.optString("homeName"),
                awayName = obj.optString("awayName"),
                homeAbbr = obj.optString("homeAbbr"),
                awayAbbr = obj.optString("awayAbbr"),
                homeScore = obj.optInt("homeScore", 0),
                awayScore = obj.optInt("awayScore", 0),
                venue = obj.optString("venue"),
                localTimeDisplay = obj.optString("localTimeDisplay"),
                localDateDisplay = obj.optString("localDateDisplay"),
                lastGoalSummary = obj.optString("lastGoalSummary"),
                isFavoriteTeam = obj.optBoolean("isFavoriteTeam", false),
                isRefreshing = refreshing,
                lastUpdatedText = obj.optString("lastUpdatedText"),
                emptySubtitle = obj.optString(
                    "emptySubtitle",
                    "Toca para explorar partidos en TactiQ AI"
                )
            )
        }.getOrElse { TactiQWidgetSnapshot(isRefreshing = refreshing) }
    }

    suspend fun setRefreshing(context: Context, refreshing: Boolean) {
        runCatching {
            context.applicationContext.tactiqWidgetDataStore.edit { prefs ->
                prefs[KEY_IS_REFRESHING] = refreshing
            }
        }
    }

    suspend fun save(context: Context, snapshot: TactiQWidgetSnapshot) {
        val json = JSONObject().apply {
            put("hasMatch", snapshot.hasMatch)
            put("matchId", snapshot.matchId)
            put("leagueSlug", snapshot.leagueSlug)
            put("leagueName", snapshot.leagueName)
            put("sport", snapshot.sport.name)
            put("status", snapshot.status.name)
            put("statusDetail", snapshot.statusDetail)
            put("clockDisplay", snapshot.clockDisplay)
            put("homeName", snapshot.homeName)
            put("awayName", snapshot.awayName)
            put("homeAbbr", snapshot.homeAbbr)
            put("awayAbbr", snapshot.awayAbbr)
            put("homeScore", snapshot.homeScore)
            put("awayScore", snapshot.awayScore)
            put("venue", snapshot.venue)
            put("localTimeDisplay", snapshot.localTimeDisplay)
            put("localDateDisplay", snapshot.localDateDisplay)
            put("lastGoalSummary", snapshot.lastGoalSummary)
            put("isFavoriteTeam", snapshot.isFavoriteTeam)
            put("lastUpdatedText", snapshot.lastUpdatedText)
            put("emptySubtitle", snapshot.emptySubtitle)
        }.toString()
        runCatching {
            context.applicationContext.tactiqWidgetDataStore.edit { prefs ->
                prefs[KEY_SNAPSHOT_JSON] = json
                prefs[KEY_IS_REFRESHING] = false
            }
        }
    }
}
