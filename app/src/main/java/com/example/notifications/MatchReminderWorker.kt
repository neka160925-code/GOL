package com.example.notifications

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.AmericanFootballRepository
import com.example.data.FootballMatch
import com.example.data.FootballRepository
import com.example.data.MatchStatus
import com.example.data.SportMode
import com.example.data.SupportedLeagues
import com.example.data.hasConfirmedLineups
import com.example.data.local.FavoritesPreferencesRepository
import com.example.widget.TactiQWidgetUpdateWorker
import kotlinx.coroutines.flow.first

class MatchReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    companion object {
        private const val TAG = "MatchReminderWorker"
    }

    override suspend fun doWork(): Result {
        val matchId = inputData.getString(MatchReminderReceiver.EXTRA_MATCH_ID).orEmpty()
        if (matchId.isBlank()) return Result.success()

        val notifier = MatchAlertNotifier.getInstance(applicationContext)
        if (!notifier.hasNotificationPermission()) return Result.success()

        val prefs = runCatching {
            FavoritesPreferencesRepository(applicationContext).preferencesFlow.first()
        }.getOrNull() ?: return Result.retry()

        val leagueSlug = inputData.getString(MatchReminderReceiver.EXTRA_LEAGUE_SLUG).orEmpty()
        val homeTeamId = inputData.getString(MatchReminderReceiver.EXTRA_HOME_TEAM_ID).orEmpty()
        val awayTeamId = inputData.getString(MatchReminderReceiver.EXTRA_AWAY_TEAM_ID).orEmpty()
        val sportName = inputData.getString(MatchReminderReceiver.EXTRA_SPORT).orEmpty()
        val isFavoriteTeamMatch = (homeTeamId.isNotBlank() && homeTeamId in prefs.favoriteTeamIds) ||
            (awayTeamId.isNotBlank() && awayTeamId in prefs.favoriteTeamIds)

        val stillWatched = matchId in prefs.scheduledAlertMatchIds ||
            prefs.watchedMatchesMeta.any { it.matchId == matchId } ||
            isFavoriteTeamMatch ||
            (leagueSlug.isNotBlank() && leagueSlug in prefs.favoriteLeagueSlugs)

        if (!stillWatched || (!prefs.notificationsEnabled && !isFavoriteTeamMatch)) {
            return Result.success()
        }

        val workKind = inputData.getString(MatchReminderReceiver.EXTRA_WORK_KIND)
            ?: MatchReminderReceiver.WORK_KIND_PRE_10M
        val isAmerican = sportName == SportMode.AMERICAN_FOOTBALL.name ||
            leagueSlug in SupportedLeagues.AMERICAN_SLUGS

        return when (workKind) {
            MatchReminderReceiver.WORK_KIND_PRE_XI -> handlePreLineupsCheck(
                notifier = notifier,
                matchId = matchId,
                leagueSlug = leagueSlug,
                isAmerican = isAmerican,
                kickoffEpochMs = inputData.getLong(MatchReminderReceiver.EXTRA_KICKOFF_EPOCH_MS, 0L),
                startMonitorIfActive = prefs.backgroundInstantAlerts
            )

            MatchReminderReceiver.WORK_KIND_KICKOFF -> handleExactKickoffCheck(
                notifier = notifier,
                matchId = matchId,
                leagueSlug = leagueSlug,
                isAmerican = isAmerican,
                isFavoriteTeamMatch = isFavoriteTeamMatch,
                notifyKickoff = prefs.notifyKickoff,
                autoPinFavoriteLiveBar = prefs.autoPinFavoriteLiveBar,
                startMonitorIfActive = prefs.backgroundInstantAlerts
            )

            else -> handlePreMatch10MinReminder(
                notifier = notifier,
                matchId = matchId,
                startMonitorIfActive = prefs.backgroundInstantAlerts
            )
        }
    }

    private suspend fun handlePreLineupsCheck(
        notifier: MatchAlertNotifier,
        matchId: String,
        leagueSlug: String,
        isAmerican: Boolean,
        kickoffEpochMs: Long,
        startMonitorIfActive: Boolean
    ): Result {
        if (notifier.hasSentLineupAlert(matchId)) return Result.success()

        val freshMatch = fetchFreshMatchDetail(leagueSlug, matchId, isAmerican)
        if (freshMatch != null) {
            notifier.seedMatchSnapshot(freshMatch)
            if (freshMatch.status == MatchStatus.POST) return Result.success()

            if (freshMatch.hasConfirmedLineups()) {
                val (title, body) = notifier.buildLineupConfirmedMessage(freshMatch)
                notifier.postEventAlertIfNotSentSuspend(
                    matchId = matchId,
                    eventKey = MatchAlertNotifier.keyPreLineups(matchId),
                    title = title,
                    body = body
                )
                if (startMonitorIfActive) {
                    LiveAlertMonitorService.startIfEligible(applicationContext)
                }
                return Result.success()
            }
        }

        val nowMs = System.currentTimeMillis()
        val timeUntilKickoffMs = if (kickoffEpochMs > 0L) kickoffEpochMs - nowMs else -1L
        // Si ESPN aún no publica el XI a los 55 min, reintentar automáticamente hasta 2 veces antes del inicio
        if (timeUntilKickoffMs > 8L * 60_000L && runAttemptCount < 2) {
            return Result.retry()
        }
        return Result.success()
    }

    private suspend fun handleExactKickoffCheck(
        notifier: MatchAlertNotifier,
        matchId: String,
        leagueSlug: String,
        isAmerican: Boolean,
        isFavoriteTeamMatch: Boolean,
        notifyKickoff: Boolean,
        autoPinFavoriteLiveBar: Boolean,
        startMonitorIfActive: Boolean
    ): Result {
        val kickoffKey = MatchAlertNotifier.keyKickoff(matchId)
        val freshMatch = fetchFreshMatchDetail(leagueSlug, matchId, isAmerican)
        if (freshMatch != null) {
            notifier.seedMatchSnapshot(freshMatch)
            if (freshMatch.status == MatchStatus.POST) return Result.success()
            if (isFavoriteTeamMatch && autoPinFavoriteLiveBar && freshMatch.status == MatchStatus.LIVE) {
                LiveMatchDynamicBarService.startAutoForFavoriteIfEligible(applicationContext, freshMatch)
            }
        }

        if (notifyKickoff && !notifier.hasSentEventKey(kickoffKey)) {
            val leagueName = freshMatch?.leagueName
                ?: inputData.getString(MatchReminderReceiver.EXTRA_LEAGUE_NAME).orEmpty()
            val homeName = freshMatch?.homeTeam?.shortName
                ?: inputData.getString(MatchReminderReceiver.EXTRA_HOME_NAME).orEmpty().ifBlank { "Local" }
            val awayName = freshMatch?.awayTeam?.shortName
                ?: inputData.getString(MatchReminderReceiver.EXTRA_AWAY_NAME).orEmpty().ifBlank { "Visita" }
            val favPrefix = if (isFavoriteTeamMatch) "⭐ " else ""
            val title = buildString {
                append("${favPrefix}⏱️ ¡Inició el partido!")
                if (leagueName.isNotBlank()) append(" • $leagueName")
            }
            val body = "$homeName vs $awayName ya está en juego. Toca para seguir el minuto a minuto en TactiQ AI."
            notifier.postEventAlertIfNotSentSuspend(
                matchId = matchId,
                eventKey = kickoffKey,
                title = title,
                body = body
            )
        }

        if (startMonitorIfActive) {
            LiveAlertMonitorService.startIfEligible(applicationContext)
        }
        TactiQWidgetUpdateWorker.enqueueImmediateRefresh(applicationContext)
        return Result.success()
    }

    private suspend fun handlePreMatch10MinReminder(
        notifier: MatchAlertNotifier,
        matchId: String,
        startMonitorIfActive: Boolean
    ): Result {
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

        notifier.postEventAlertIfNotSentSuspend(
            matchId = matchId,
            eventKey = MatchAlertNotifier.keyPreMatch10Min(matchId),
            title = title,
            body = body
        )

        if (startMonitorIfActive) {
            LiveAlertMonitorService.startIfEligible(applicationContext)
        }
        return Result.success()
    }

    private suspend fun fetchFreshMatchDetail(
        leagueSlug: String,
        matchId: String,
        isAmerican: Boolean
    ): FootballMatch? {
        return runCatching {
            if (isAmerican) {
                AmericanFootballRepository().fetchMatchDetail(
                    leagueSlug = leagueSlug.ifBlank { "nfl" },
                    eventId = matchId,
                    forceRefresh = true
                )
            } else {
                FootballRepository().fetchMatchDetail(
                    leagueSlug = leagueSlug.ifBlank { "all" },
                    eventId = matchId,
                    forceRefresh = true
                )
            }
        }.onFailure { err ->
            Log.w(TAG, "No se pudo consultar detalle fresco para $matchId: ${err.message}")
        }.getOrNull()
    }
}
