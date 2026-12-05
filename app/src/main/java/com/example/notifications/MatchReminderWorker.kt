package com.example.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.local.FavoritesPreferencesRepository
import kotlinx.coroutines.flow.first

class MatchReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val matchId = inputData.getString(MatchReminderReceiver.EXTRA_MATCH_ID).orEmpty()
        if (matchId.isBlank()) return Result.success()

        val prefs = runCatching {
            FavoritesPreferencesRepository(applicationContext).preferencesFlow.first()
        }.getOrNull() ?: return Result.retry()

        val leagueSlug = inputData.getString(MatchReminderReceiver.EXTRA_LEAGUE_SLUG).orEmpty()
        val homeTeamId = inputData.getString(MatchReminderReceiver.EXTRA_HOME_TEAM_ID).orEmpty()
        val awayTeamId = inputData.getString(MatchReminderReceiver.EXTRA_AWAY_TEAM_ID).orEmpty()

        val stillWatched = matchId in prefs.scheduledAlertMatchIds ||
            prefs.watchedMatchesMeta.any { it.matchId == matchId } ||
            (homeTeamId.isNotBlank() && homeTeamId in prefs.favoriteTeamIds) ||
            (awayTeamId.isNotBlank() && awayTeamId in prefs.favoriteTeamIds) ||
            (leagueSlug.isNotBlank() && leagueSlug in prefs.favoriteLeagueSlugs)
        if (!stillWatched || !prefs.notificationsEnabled) {
            return Result.success()
        }

        val leagueName = inputData.getString(MatchReminderReceiver.EXTRA_LEAGUE_NAME).orEmpty()
        val homeName = inputData.getString(MatchReminderReceiver.EXTRA_HOME_NAME).orEmpty().ifBlank { "Local" }
        val awayName = inputData.getString(MatchReminderReceiver.EXTRA_AWAY_NAME).orEmpty().ifBlank { "Visita" }
        val kickoffTime = inputData.getString(MatchReminderReceiver.EXTRA_KICKOFF_TIME).orEmpty()
        val pick = inputData.getString(MatchReminderReceiver.EXTRA_PICK).orEmpty()
        val score = inputData.getString(MatchReminderReceiver.EXTRA_SCORE).orEmpty()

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

        MatchAlertNotifier.getInstance(applicationContext).postPreMatchReminderIfNotSent(
            matchId = matchId,
            notificationId = (matchId.hashCode() * 31) + 15,
            title = title,
            body = body
        )

        if (prefs.backgroundInstantAlerts) {
            LiveAlertMonitorService.startIfEligible(applicationContext)
        }

        return Result.success()
    }
}
