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
import com.example.data.AmericanFootballRepository
import com.example.data.FootballRepository
import com.example.data.SupportedLeagues
import com.example.data.local.FavoritesPreferencesRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class LiveAlertMonitorService : Service() {

    companion object {
        private const val TAG = "LiveAlertMonitorService"
        private const val FOREGROUND_NOTIFICATION_ID = 4201
        private const val ACTION_STOP = "com.example.notifications.ACTION_STOP_MONITOR"
        private const val POLL_INTERVAL_MS = 35_000L

        fun startIfEligible(context: Context) {
            val intent = Intent(context, LiveAlertMonitorService::class.java)
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, LiveAlertMonitorService::class.java))
            }
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pollJob: Job? = null
    private lateinit var notifier: MatchAlertNotifier
    private lateinit var favoritesRepo: FavoritesPreferencesRepository
    private val footballRepo = FootballRepository()
    private val americanRepo = AmericanFootballRepository()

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
            while (isActive) {
                try {
                    val prefs = favoritesRepo.preferencesFlow.first()
                    val hasTargets = prefs.favoriteTeamIds.isNotEmpty() ||
                        prefs.favoriteLeagueSlugs.isNotEmpty() ||
                        (prefs.notifyLivePressure && prefs.pressureScopeAllLive)
                    if (!prefs.notificationsEnabled || !prefs.backgroundInstantAlerts || !hasTargets || !notifier.hasNotificationPermission()) {
                        stopSelf()
                        break
                    }
                    val hasAmericanFav = prefs.favoriteLeagueSlugs.any { it in SupportedLeagues.AMERICAN_SLUGS } ||
                        prefs.favoriteTeamsMeta.any { it.leagueSlug in SupportedLeagues.AMERICAN_SLUGS }
                    val hasSoccerFav = prefs.favoriteLeagueSlugs.any { it !in SupportedLeagues.AMERICAN_SLUGS } ||
                        prefs.favoriteTeamsMeta.any { it.leagueSlug !in SupportedLeagues.AMERICAN_SLUGS }
                    val watchAllLive = prefs.notifyLivePressure && prefs.pressureScopeAllLive

                    val watchedSoccer = when {
                        hasSoccerFav && watchAllLive -> {
                            val favs = footballRepo.fetchWatchedScoreboardsToday(prefs.favoriteLeagueSlugs)
                            val live = footballRepo.fetchLiveMatchesAllLeagues()
                            (favs + live).distinctBy { it.id }
                        }
                        hasSoccerFav -> footballRepo.fetchWatchedScoreboardsToday(prefs.favoriteLeagueSlugs)
                        watchAllLive && !hasAmericanFav -> footballRepo.fetchLiveMatchesAllLeagues()
                        else -> emptyList()
                    }
                    val watchedAmerican = when {
                        hasAmericanFav && watchAllLive -> {
                            val favs = americanRepo.fetchWatchedScoreboardsToday(prefs.favoriteLeagueSlugs)
                            val live = americanRepo.fetchLiveMatchesAllLeagues()
                            (favs + live).distinctBy { it.id }
                        }
                        hasAmericanFav -> americanRepo.fetchWatchedScoreboardsToday(prefs.favoriteLeagueSlugs)
                        else -> emptyList()
                    }
                    notifier.evaluateLiveAlerts((watchedSoccer + watchedAmerican).distinctBy { it.id }, prefs)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Monitor cycle skipped: ${e.message}")
                }
                delay(POLL_INTERVAL_MS)
            }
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
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("TactiQ AI • Alertas en Vivo Activas")
            .setContentText("Monitoreando goles, inicios y rojas al instante")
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
