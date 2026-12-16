package com.example.notifications

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.AlertPreferences
import com.example.data.AmericanFootballRepository
import com.example.data.FootballMatch
import com.example.data.FootballRepository
import com.example.data.MatchStatus
import com.example.data.SportMode
import com.example.data.SupportedLeagues
import com.example.data.hasConfirmedLineups
import com.example.data.local.FavoritesPreferencesRepository
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class LiveAlertMonitorService : Service() {

    companion object {
        private const val TAG = "LiveAlertMonitorService"
        private const val FOREGROUND_NOTIFICATION_ID = 4201
        private const val ACTION_STOP = "com.example.notifications.ACTION_STOP_MONITOR"
        private const val POLL_INTERVAL_MS = 40_000L
        private const val IMMINENT_WINDOW_MS = 15L * 60L * 1000L
        private const val PRE_MATCH_LINEUP_WINDOW_MS = 75L * 60L * 1000L
        private const val LINEUP_PROBE_INTERVAL_MS = 55_000L
        private const val RECENT_KICKOFF_GRACE_MS = 4L * 60L * 60L * 1000L
        private const val MAX_CONSECUTIVE_EMPTY_POLLS = 4

        fun startIfEligible(context: Context) {
            val intent = Intent(context, LiveAlertMonitorService::class.java)
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }.onFailure { err ->
                Log.w(TAG, "No se pudo iniciar ForegroundService: ${err.message}")
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, LiveAlertMonitorService::class.java))
            }
        }
    }

    private val serviceErrorHandler = CoroutineExceptionHandler { _, throwable ->
        if (throwable !is CancellationException) {
            Log.e(TAG, "Error controlado en servicio de alertas en segundo plano", throwable)
        }
    }
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + serviceErrorHandler)
    private var pollJob: Job? = null
    private lateinit var notifier: MatchAlertNotifier
    private lateinit var favoritesRepo: FavoritesPreferencesRepository
    private val footballRepo = FootballRepository()
    private val americanRepo = AmericanFootballRepository()
    private val lastLineupProbeAt = ConcurrentHashMap<String, Long>()

    override fun onCreate() {
        super.onCreate()
        notifier = MatchAlertNotifier.getInstance(this)
        favoritesRepo = FavoritesPreferencesRepository(this)
        notifier.ensureNotificationChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            serviceScope.launch {
                runCatching { favoritesRepo.setBackgroundInstantAlerts(false) }
                stopSelf()
            }
            return START_NOT_STICKY
        }

        val notification = buildForegroundNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                FOREGROUND_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(FOREGROUND_NOTIFICATION_ID, notification)
        }

        startPollingLoop()
        return START_STICKY
    }

    private fun startPollingLoop() {
        if (pollJob?.isActive == true) return
        pollJob = serviceScope.launch {
            var consecutiveEmptyCycles = 0
            while (isActive) {
                var shouldStop = false
                try {
                    val prefs = favoritesRepo.preferencesFlow.first()
                    val hasTargets = prefs.scheduledAlertMatchIds.isNotEmpty() ||
                        prefs.watchedMatchesMeta.isNotEmpty() ||
                        prefs.favoriteTeamIds.isNotEmpty() ||
                        prefs.favoriteLeagueSlugs.isNotEmpty() ||
                        (prefs.notifyLivePressure && prefs.pressureScopeAllLive)

                    if (!prefs.notificationsEnabled || !prefs.backgroundInstantAlerts || !hasTargets || !notifier.hasNotificationPermission()) {
                        shouldStop = true
                    } else {
                        val fetched = fetchWatchedMatches(prefs)
                        if (fetched.isEmpty()) {
                            consecutiveEmptyCycles++
                            val hasLocalImminentOrLive = prefs.watchedMatchesMeta.any {
                                it.isImminentOrLive() || it.isInLineupWatchWindow()
                            }
                            if (!hasLocalImminentOrLive && consecutiveEmptyCycles >= MAX_CONSECUTIVE_EMPTY_POLLS) {
                                shouldStop = true
                            } else if (consecutiveEmptyCycles >= MAX_CONSECUTIVE_EMPTY_POLLS * 2) {
                                shouldStop = true
                            }
                        } else {
                            consecutiveEmptyCycles = 0
                            notifier.evaluateLiveAlerts(fetched, prefs)

                            val fetchedById = fetched.associateBy { it.id }
                            val statusUpdates = mutableMapOf<String, MatchStatus>()
                            prefs.scheduledAlertMatchIds.forEach { id ->
                                fetchedById[id]?.let { statusUpdates[id] = it.status }
                            }
                            if (statusUpdates.isNotEmpty()) {
                                favoritesRepo.syncWatchedMatchStatuses(statusUpdates)
                            }

                            val nowMs = System.currentTimeMillis()
                            val refreshedPrefs = favoritesRepo.preferencesFlow.first()
                            val anyActiveMatch = hasAnyActiveOrImminentMatch(
                                fetched = fetched,
                                prefs = refreshedPrefs,
                                nowMs = nowMs
                            )
                            if (!anyActiveMatch) {
                                Log.d(TAG, "Todos los partidos favoritos finalizaron o no hay activos; deteniendo servicio.")
                                shouldStop = true
                            }
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    consecutiveEmptyCycles++
                    Log.w(TAG, "Monitor cycle skipped: ${e.message}")
                    if (consecutiveEmptyCycles >= MAX_CONSECUTIVE_EMPTY_POLLS * 2) {
                        shouldStop = true
                    }
                }

                if (shouldStop) {
                    stopSelf()
                    break
                }
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    private suspend fun fetchWatchedMatches(prefs: AlertPreferences): List<FootballMatch> = coroutineScope {
        val watchAllLive = prefs.notifyLivePressure && prefs.pressureScopeAllLive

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
        val activeBellTargets = prefs.watchedMatchesMeta.filter { it.lastKnownStatus != MatchStatus.POST }
        activeBellTargets.forEach { target ->
            if (target.sport == SportMode.AMERICAN_FOOTBALL || target.leagueSlug in SupportedLeagues.AMERICAN_SLUGS) {
                americanLeagues.add(target.leagueSlug.ifBlank { "nfl" })
            } else {
                soccerLeagues.add(target.leagueSlug.ifBlank { "all" })
            }
        }

        // Si hay equipos favoritos sin metadato de liga, asegurar consulta general de fútbol
        if (prefs.favoriteTeamIds.isNotEmpty() && soccerLeagues.isEmpty() && americanLeagues.isEmpty()) {
            soccerLeagues.add("all")
        }

        // Si existen IDs en campana sin metadata explícita, incluir scoreboard global soccer
        val metaIds = prefs.watchedMatchesMeta.map { it.matchId }.toSet()
        if (prefs.scheduledAlertMatchIds.any { it !in metaIds }) {
            soccerLeagues.add("all")
        }

        val soccerDeferred = async {
            when {
                soccerLeagues.isNotEmpty() && watchAllLive -> {
                    val favs = footballRepo.fetchWatchedScoreboardsToday(soccerLeagues)
                    val live = footballRepo.fetchLiveMatchesAllLeagues()
                    (favs + live).distinctBy { it.id }
                }
                soccerLeagues.isNotEmpty() -> footballRepo.fetchWatchedScoreboardsToday(soccerLeagues)
                watchAllLive && americanLeagues.isEmpty() -> footballRepo.fetchLiveMatchesAllLeagues()
                else -> emptyList()
            }
        }

        val americanDeferred = async {
            when {
                americanLeagues.isNotEmpty() && watchAllLive -> {
                    val favs = americanRepo.fetchWatchedScoreboardsToday(americanLeagues)
                    val live = americanRepo.fetchLiveMatchesAllLeagues()
                    (favs + live).distinctBy { it.id }
                }
                americanLeagues.isNotEmpty() -> americanRepo.fetchWatchedScoreboardsToday(americanLeagues)
                else -> emptyList()
            }
        }

        val baseList = (soccerDeferred.await() + americanDeferred.await()).distinctBy { it.id }
        val foundIds = baseList.map { it.id }.toSet()

        // Consulta puntual de detalle para partidos con campana que no aparezcan en el scoreboard del día
        val missingBellTargets = activeBellTargets.filter {
            it.matchId !in foundIds && (it.isImminentOrLive() || it.isInLineupWatchWindow())
        }
        val extraDetails = if (missingBellTargets.isNotEmpty()) {
            missingBellTargets.map { target ->
                async {
                    runCatching {
                        if (target.sport == SportMode.AMERICAN_FOOTBALL || target.leagueSlug in SupportedLeagues.AMERICAN_SLUGS) {
                            americanRepo.fetchMatchDetail(target.leagueSlug.ifBlank { "nfl" }, target.matchId, forceRefresh = true)
                        } else {
                            footballRepo.fetchMatchDetail(target.leagueSlug.ifBlank { "all" }, target.matchId, forceRefresh = true)
                        }
                    }.getOrNull()
                }
            }.awaitAll().filterNotNull()
        } else {
            emptyList()
        }

        val combined = (baseList + extraDetails).distinctBy { it.id }
        val nowMs = System.currentTimeMillis()
        val bellIds = prefs.scheduledAlertMatchIds + metaIds
        val lineupProbeCandidates = combined.filter { match ->
            val isFavOrBell = match.id in bellIds ||
                match.homeTeam.id in prefs.favoriteTeamIds ||
                match.awayTeam.id in prefs.favoriteTeamIds
            val inWindow = match.dateEpochMs > 0L &&
                (match.dateEpochMs - nowMs) in (-15L * 60_000L)..PRE_MATCH_LINEUP_WINDOW_MS
            val lastProbe = lastLineupProbeAt[match.id] ?: 0L
            isFavOrBell &&
                match.status == MatchStatus.PRE &&
                inWindow &&
                !match.hasConfirmedLineups() &&
                !notifier.hasSentLineupAlert(match.id) &&
                (nowMs - lastProbe) >= LINEUP_PROBE_INTERVAL_MS
        }.take(3)

        if (lineupProbeCandidates.isEmpty()) {
            combined
        } else {
            val probedById = lineupProbeCandidates.map { candidate ->
                lastLineupProbeAt[candidate.id] = nowMs
                async {
                    runCatching {
                        if (candidate.sport == SportMode.AMERICAN_FOOTBALL || candidate.leagueSlug in SupportedLeagues.AMERICAN_SLUGS) {
                            americanRepo.fetchMatchDetail(candidate.leagueSlug.ifBlank { "nfl" }, candidate.id, forceRefresh = true)
                        } else {
                            footballRepo.fetchMatchDetail(candidate.leagueSlug.ifBlank { "all" }, candidate.id, forceRefresh = true)
                        }
                    }.getOrNull()
                }
            }.awaitAll().filterNotNull().associateBy { it.id }
            combined.map { probedById[it.id] ?: it }
        }
    }

    private fun hasAnyActiveOrImminentMatch(
        fetched: List<FootballMatch>,
        prefs: AlertPreferences,
        nowMs: Long
    ): Boolean {
        val bellIds = prefs.scheduledAlertMatchIds + prefs.watchedMatchesMeta.map { it.matchId }
        val watchAllLive = prefs.notifyLivePressure && prefs.pressureScopeAllLive

        val anyFetchedActive = fetched.any { match ->
            val isBell = match.id in bellIds
            val isFavTeam = match.homeTeam.id in prefs.favoriteTeamIds ||
                match.awayTeam.id in prefs.favoriteTeamIds
            val isFavLeague = match.leagueSlug in prefs.favoriteLeagueSlugs
            val isWatched = isBell || isFavTeam || isFavLeague || (watchAllLive && match.status == MatchStatus.LIVE)
            if (!isWatched) return@any false

            when (match.status) {
                MatchStatus.LIVE -> true
                MatchStatus.POST -> false
                MatchStatus.PRE -> {
                    val kickoff = match.dateEpochMs
                    val preWindow = if (isBell || isFavTeam) PRE_MATCH_LINEUP_WINDOW_MS else IMMINENT_WINDOW_MS
                    kickoff > 0L && (kickoff - nowMs) in -RECENT_KICKOFF_GRACE_MS..preWindow
                }
            }
        }
        if (anyFetchedActive) return true

        // Respaldo: si hay un partido con campana que aún está dentro de la ventana inminente
        // pero no apareció en el feed todavía, mantener vivo hasta confirmarlo finalizado.
        val fetchedIds = fetched.map { it.id }.toSet()
        return prefs.watchedMatchesMeta.any { target ->
            target.matchId !in fetchedIds && (target.isImminentOrLive(nowMs) || target.isInLineupWatchWindow(nowMs))
        }
    }

    private fun buildForegroundNotification() = run {
        val openIntent = PendingIntent.getActivity(
            this,
            100,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            101,
            Intent(this, LiveAlertMonitorService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        NotificationCompat.Builder(this, MatchAlertNotifier.MONITOR_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_tactiq_ball)
            .setContentTitle("TactiQ AI • Alertas Activas")
            .setContentText("Siguiendo partidos favoritos en vivo")
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openIntent)
            .addAction(0, "Detener", stopIntent)
            .build()
    }

    override fun onDestroy() {
        pollJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
