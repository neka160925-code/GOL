package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.local.FavoritesPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MatchReminderReceiver : BroadcastReceiver() {

    companion object {
        const val EXTRA_MATCH_ID = "extra_match_id"
        const val EXTRA_LEAGUE_SLUG = "extra_league_slug"
        const val EXTRA_LEAGUE_NAME = "extra_league_name"
        const val EXTRA_SPORT = "extra_sport"
        const val EXTRA_HOME_TEAM_ID = "extra_home_team_id"
        const val EXTRA_AWAY_TEAM_ID = "extra_away_team_id"
        const val EXTRA_HOME_NAME = "extra_home_name"
        const val EXTRA_AWAY_NAME = "extra_away_name"
        const val EXTRA_KICKOFF_TIME = "extra_kickoff_time"
        const val EXTRA_KICKOFF_EPOCH_MS = "extra_kickoff_epoch_ms"
        const val EXTRA_PICK = "extra_pick"
        const val EXTRA_SCORE = "extra_score"
        const val EXTRA_WORK_KIND = "extra_work_kind"

        const val WORK_KIND_PRE_XI = "pre_xi"
        const val WORK_KIND_KICKOFF = "kickoff"
        const val WORK_KIND_PRE_10M = "pre_10m"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val matchId = intent.getStringExtra(EXTRA_MATCH_ID).orEmpty()
        val leagueSlug = intent.getStringExtra(EXTRA_LEAGUE_SLUG).orEmpty()
        val leagueName = intent.getStringExtra(EXTRA_LEAGUE_NAME).orEmpty()
        val homeTeamId = intent.getStringExtra(EXTRA_HOME_TEAM_ID).orEmpty()
        val awayTeamId = intent.getStringExtra(EXTRA_AWAY_TEAM_ID).orEmpty()
        val homeName = intent.getStringExtra(EXTRA_HOME_NAME).orEmpty().ifBlank { "Local" }
        val awayName = intent.getStringExtra(EXTRA_AWAY_NAME).orEmpty().ifBlank { "Visita" }
        val kickoffTime = intent.getStringExtra(EXTRA_KICKOFF_TIME).orEmpty()
        val pick = intent.getStringExtra(EXTRA_PICK).orEmpty()
        val score = intent.getStringExtra(EXTRA_SCORE).orEmpty()

        val title = buildString {
            append("⏰ En 10 min: $homeName vs $awayName")
            if (leagueName.isNotBlank()) append(" • $leagueName")
        }
        val body = buildString {
            if (kickoffTime.isNotBlank()) {
                append("Inicio programado: $kickoffTime. ")
            }
            if (pick.isNotBlank()) {
                append("Pronóstico TactiQ AI: $pick")
                if (score.isNotBlank()) append(" ($score)")
            } else {
                append("Seguimiento en vivo activado en segundo plano.")
            }
        }

        val appCtx = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = runCatching {
                    FavoritesPreferencesRepository(appCtx).preferencesFlow.first()
                }.getOrNull()

                val stillWatched = matchId.isBlank() || prefs == null ||
                    matchId in prefs.scheduledAlertMatchIds ||
                    prefs.watchedMatchesMeta.any { it.matchId == matchId } ||
                    (homeTeamId.isNotBlank() && homeTeamId in prefs.favoriteTeamIds) ||
                    (awayTeamId.isNotBlank() && awayTeamId in prefs.favoriteTeamIds) ||
                    (leagueSlug.isNotBlank() && leagueSlug in prefs.favoriteLeagueSlugs)

                if (stillWatched && (prefs?.notificationsEnabled != false)) {
                    MatchAlertNotifier.getInstance(appCtx).postPreMatchReminderIfNotSent(
                        matchId = matchId,
                        title = title,
                        body = body
                    )
                    if (prefs?.backgroundInstantAlerts != false) {
                        LiveAlertMonitorService.startIfEligible(appCtx)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
