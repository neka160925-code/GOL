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
import com.example.data.local.FavoritesPreferencesRepository
import com.example.widget.TactiQWidgetUpdateWorker
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first

/**
 * Worker periódico registrado exclusivamente con ExistingPeriodicWorkPolicy.KEEP.
 * Sincroniza partidos de equipos/ligas favoritas y programa disparos puntuales
 * (55 min antes para alineaciones y hora exacta de inicio) sin duplicar tareas ni alertas.
 */
class FavoriteMatchesSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    companion object {
        private const val TAG = "FavoriteMatchesSync"
        private const val PRE_SCHEDULE_HORIZON_MS = 36L * 60L * 60L * 1000L
    }

    override suspend fun doWork(): Result {
        val notifier = MatchAlertNotifier.getInstance(applicationContext)
        if (!notifier.hasNotificationPermission()) return Result.success()

        val prefs = runCatching {
            FavoritesPreferencesRepository(applicationContext).preferencesFlow.first()
        }.getOrNull() ?: return Result.retry()

        val hasTargets = prefs.scheduledAlertMatchIds.isNotEmpty() ||
            prefs.watchedMatchesMeta.isNotEmpty() ||
            prefs.favoriteTeamIds.isNotEmpty() ||
            prefs.favoriteLeagueSlugs.isNotEmpty()

        if (!prefs.notificationsEnabled || !hasTargets) {
            return Result.success()
        }

        return runCatching {
            val footballRepo = FootballRepository()
            val americanRepo = AmericanFootballRepository()

            val soccerLeagues = mutableSetOf<String>()
            val americanLeagues = mutableSetOf<String>()

            prefs.favoriteLeagueSlugs.forEach { slug ->
                if (slug in SupportedLeagues.AMERICAN_SLUGS) americanLeagues.add(slug) else soccerLeagues.add(slug)
            }
            prefs.favoriteTeamsMeta.forEach { team ->
                if (team.leagueSlug.isNotBlank()) {
                    if (team.leagueSlug in SupportedLeagues.AMERICAN_SLUGS) americanLeagues.add(team.leagueSlug)
                    else soccerLeagues.add(team.leagueSlug)
                }
            }
            prefs.watchedMatchesMeta.filter { it.lastKnownStatus != MatchStatus.POST }.forEach { target ->
                if (target.sport == SportMode.AMERICAN_FOOTBALL || target.leagueSlug in SupportedLeagues.AMERICAN_SLUGS) {
                    americanLeagues.add(target.leagueSlug.ifBlank { "nfl" })
                } else {
                    soccerLeagues.add(target.leagueSlug.ifBlank { "all" })
                }
            }
            if (prefs.favoriteTeamIds.isNotEmpty() && soccerLeagues.isEmpty() && americanLeagues.isEmpty()) {
                soccerLeagues.add("all")
            }

            val fetched: List<FootballMatch> = coroutineScope {
                val soccerDeferred = async {
                    if (soccerLeagues.isNotEmpty()) footballRepo.fetchWatchedScoreboardsToday(soccerLeagues) else emptyList()
                }
                val americanDeferred = async {
                    if (americanLeagues.isNotEmpty()) americanRepo.fetchWatchedScoreboardsToday(americanLeagues) else emptyList()
                }
                (soccerDeferred.await() + americanDeferred.await()).distinctBy { it.id }
            }

            if (fetched.isNotEmpty()) {
                notifier.evaluateLiveAlerts(fetched, prefs)

                val scheduler = MatchReminderScheduler(applicationContext)
                val nowMs = System.currentTimeMillis()
                val watchedIds = prefs.scheduledAlertMatchIds + prefs.watchedMatchesMeta.map { it.matchId }

                var shouldStartLiveService = false
                for (match in fetched) {
                    val isFavOrWatched = match.id in watchedIds ||
                        match.homeTeam.id in prefs.favoriteTeamIds ||
                        match.awayTeam.id in prefs.favoriteTeamIds ||
                        match.leagueSlug in prefs.favoriteLeagueSlugs

                    if (!isFavOrWatched) continue

                    if (match.status == MatchStatus.LIVE) {
                        shouldStartLiveService = true
                        val isFavTeam = match.homeTeam.id in prefs.favoriteTeamIds ||
                            match.awayTeam.id in prefs.favoriteTeamIds
                        if (isFavTeam && prefs.autoPinFavoriteLiveBar) {
                            LiveMatchDynamicBarService.startAutoForFavoriteIfEligible(applicationContext, match)
                        }
                    } else if (match.status == MatchStatus.PRE &&
                        match.dateEpochMs > nowMs &&
                        (match.dateEpochMs - nowMs) <= PRE_SCHEDULE_HORIZON_MS
                    ) {
                        val res = scheduler.scheduleOrActivateWatch(match)
                        if (res.activateServiceNow) {
                            shouldStartLiveService = true
                        }
                    }
                }

                if (shouldStartLiveService && prefs.backgroundInstantAlerts) {
                    LiveAlertMonitorService.startIfEligible(applicationContext)
                }
                TactiQWidgetUpdateWorker.enqueueImmediateRefresh(applicationContext)
            }
            Result.success()
        }.getOrElse { err ->
            Log.w(TAG, "Sincronización periódica omitida por red: ${err.message}")
            if (runAttemptCount < 2) Result.retry() else Result.success()
        }
    }
}
