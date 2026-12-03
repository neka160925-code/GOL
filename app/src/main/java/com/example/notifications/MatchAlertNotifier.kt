package com.example.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.AlertPreferences
import com.example.data.EventKind
import com.example.data.FootballMatch
import com.example.data.MatchStatus
import java.util.concurrent.ConcurrentHashMap

class MatchAlertNotifier(context: Context) {

    private val appContext = context.applicationContext

    companion object {
        private const val CHANNEL_ID = "golmetrics_match_alerts_v2"
        private const val CHANNEL_NAME = "Alertas Instantáneas de Partidos"
        private const val CHANNEL_DESC = "Notificaciones inmediatas de inicio, goles y expulsiones de tus favoritos"
        const val MONITOR_CHANNEL_ID = "golmetrics_live_monitor"
        private const val MONITOR_CHANNEL_NAME = "Monitor en Vivo (Segundo Plano)"

        @Volatile
        private var INSTANCE: MatchAlertNotifier? = null

        fun getInstance(context: Context): MatchAlertNotifier {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: MatchAlertNotifier(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    private data class TrackedSnapshot(
        val status: MatchStatus,
        val homeScore: Int,
        val awayScore: Int,
        val redCardsCount: Int
    )

    private val snapshots = ConcurrentHashMap<String, TrackedSnapshot>()
    private val pressureAlertsFired = ConcurrentHashMap.newKeySet<String>()

    init {
        ensureNotificationChannels()
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun evaluateLiveAlerts(matches: List<FootballMatch>, prefs: AlertPreferences) {
        if (matches.isEmpty()) return

        for (match in matches) {
            val isWatched = match.homeTeam.id in prefs.favoriteTeamIds ||
                match.awayTeam.id in prefs.favoriteTeamIds ||
                match.leagueSlug in prefs.favoriteLeagueSlugs

            val homeScore = match.homeTeam.score ?: 0
            val awayScore = match.awayTeam.score ?: 0
            val redCardsCount = match.events.count { it.kind == EventKind.RED_CARD }

            val prev = snapshots[match.id]
            val current = TrackedSnapshot(match.status, homeScore, awayScore, redCardsCount)
            snapshots[match.id] = current

            if (prefs.notificationsEnabled && hasNotificationPermission()) {
                if (prev != null && isWatched) {
                    if (prefs.notifyKickoff && prev.status == MatchStatus.PRE && match.status == MatchStatus.LIVE) {
                        postAlert(
                            notificationId = (match.id.hashCode() * 31) + 1,
                            title = "⏱️ ¡Inició el partido! • ${match.leagueName}",
                            body = "${match.homeTeam.shortName} vs ${match.awayTeam.shortName} ya está en juego."
                        )
                    }

                    if (prefs.notifyGoals && match.status == MatchStatus.LIVE && (homeScore > prev.homeScore || awayScore > prev.awayScore)) {
                        val scorerSide = if (homeScore > prev.homeScore) match.homeTeam.shortName else match.awayTeam.shortName
                        postAlert(
                            notificationId = (match.id.hashCode() * 31) + 2,
                            title = "⚽ ¡GOL de $scorerSide! (${match.statusDetail})",
                            body = "${match.homeTeam.shortName} $homeScore - $awayScore ${match.awayTeam.shortName} (${match.leagueName})"
                        )
                    }

                    if (prefs.notifyRedCards && match.status == MatchStatus.LIVE && redCardsCount > prev.redCardsCount) {
                        postAlert(
                            notificationId = (match.id.hashCode() * 31) + 3,
                            title = "🟥 Tarjeta Roja • ${match.statusDetail}",
                            body = "Expulsión en ${match.homeTeam.shortName} $homeScore - $awayScore ${match.awayTeam.shortName}"
                        )
                    }
                }

                // Live betting pressure / momentum opportunity alerts
                if (prefs.notifyLivePressure && match.status == MatchStatus.LIVE && (isWatched || prefs.pressureScopeAllLive)) {
                    evaluateLivePressureOpportunity(match, homeScore, awayScore)
                }
            }
        }
    }

    private fun evaluateLivePressureOpportunity(
        match: FootballMatch,
        homeScore: Int,
        awayScore: Int
    ) {
        val minute = match.currentMinute
        if (minute !in 25..85 || match.stats.isEmpty()) return

        val possH = match.stats.find { it.key == "possessionPct" }?.homeValue ?: 50f
        val possA = match.stats.find { it.key == "possessionPct" }?.awayValue ?: 50f
        val shotsH = match.stats.find { it.key == "shotsOnTarget" }?.homeValue?.toInt() ?: 0
        val shotsA = match.stats.find { it.key == "shotsOnTarget" }?.awayValue?.toInt() ?: 0
        val cornersH = match.stats.find { it.key == "wonCorners" }?.homeValue?.toInt() ?: 0
        val cornersA = match.stats.find { it.key == "wonCorners" }?.awayValue?.toInt() ?: 0

        val homePressing = homeScore <= awayScore &&
            ((possH >= 62f && shotsH >= 4) || (shotsH - shotsA >= 4 && cornersH >= 4))
        val awayPressing = awayScore <= homeScore &&
            ((possA >= 62f && shotsA >= 4) || (shotsA - shotsH >= 4 && cornersA >= 4))

        when {
            homePressing -> {
                val key = "${match.id}_press_home"
                if (pressureAlertsFired.add(key)) {
                    val stateTxt = if (homeScore < awayScore) "va abajo $homeScore-$awayScore" else "empata $homeScore-$awayScore"
                    postAlert(
                        notificationId = (match.id.hashCode() * 31) + 4,
                        title = "🔥 Presión en Vivo (${minute}') • ${match.homeTeam.shortName}",
                        body = "${match.homeTeam.shortName} $stateTxt vs ${match.awayTeam.shortName}, pero domina con ${possH.toInt()}% pos., $shotsH tiros al arco y $cornersH córners."
                    )
                }
            }
            awayPressing -> {
                val key = "${match.id}_press_away"
                if (pressureAlertsFired.add(key)) {
                    val stateTxt = if (awayScore < homeScore) "va abajo $homeScore-$awayScore" else "empata $homeScore-$awayScore"
                    postAlert(
                        notificationId = (match.id.hashCode() * 31) + 5,
                        title = "🔥 Presión en Vivo (${minute}') • ${match.awayTeam.shortName}",
                        body = "${match.awayTeam.shortName} $stateTxt vs ${match.homeTeam.shortName}, pero domina con ${possA.toInt()}% pos., $shotsA tiros al arco y $cornersA córners."
                    )
                }
            }
        }

        val totalGoals = homeScore + awayScore
        val totalShotsOnTarget = shotsH + shotsA
        val totalCorners = cornersH + cornersA
        if (minute in 55..82 && totalGoals <= 1 && totalShotsOnTarget >= 7 && totalCorners >= 7) {
            val key = "${match.id}_high_tempo"
            if (pressureAlertsFired.add(key)) {
                postAlert(
                    notificationId = (match.id.hashCode() * 31) + 6,
                    title = "⚡ Ritmo Alto en Vivo (${minute}') • ${match.leagueName}",
                    body = "${match.homeTeam.shortName} $homeScore-$awayScore ${match.awayTeam.shortName} suma $totalShotsOnTarget tiros al arco y $totalCorners córners. Alta probabilidad de gol o córner tardío."
                )
            }
        }
    }

    fun sendTestAlert() {
        if (!hasNotificationPermission()) return
        ensureNotificationChannels()
        postAlert(
            notificationId = 9001,
            title = "⚽ Alertas Instantáneas Activas",
            body = "Recibirás notificaciones en tiempo real de inicio, goles, expulsiones y presión en vivo."
        )
    }

    fun ensureNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val audioAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            val alertChannel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = CHANNEL_DESC
                enableLights(true)
                enableVibration(true)
                vibrationPattern = longArrayOf(0L, 180L, 90L, 180L)
                setSound(soundUri, audioAttrs)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(alertChannel)

            val monitorChannel = NotificationChannel(
                MONITOR_CHANNEL_ID,
                MONITOR_CHANNEL_NAME,
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Mantiene sincronizados los marcadores en vivo para alertas instantáneas"
                setShowBadge(false)
            }
            manager.createNotificationChannel(monitorChannel)
        }
    }

    private fun postAlert(notificationId: Int, title: String, body: String) {
        if (!hasNotificationPermission()) return
        val intent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .setContentIntent(pendingIntent)

        runCatching {
            NotificationManagerCompat.from(appContext).notify(notificationId, builder.build())
        }
    }
}
