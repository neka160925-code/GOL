package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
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

class MatchAlertNotifier(private val context: Context) {

    companion object {
        private const val CHANNEL_ID = "golmetrics_match_alerts"
        private const val CHANNEL_NAME = "Alertas de Partidos en Vivo"
        private const val CHANNEL_DESC = "Avisos de inicio, goles y tarjetas rojas de tus clubes y ligas favoritas"
    }

    private data class TrackedSnapshot(
        val status: MatchStatus,
        val homeScore: Int,
        val awayScore: Int,
        val redCardsCount: Int
    )

    private val snapshots = ConcurrentHashMap<String, TrackedSnapshot>()

    init {
        ensureNotificationChannel()
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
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

            if (prev == null || !isWatched || !prefs.notificationsEnabled || !hasNotificationPermission()) {
                continue
            }

            if (prefs.notifyKickoff && prev.status == MatchStatus.PRE && match.status == MatchStatus.LIVE) {
                postAlert(
                    notificationId = (match.id.hashCode() * 31) + 1,
                    title = "¡Inició el partido! • ${match.leagueName}",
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
    }

    fun sendTestAlert() {
        if (!hasNotificationPermission()) return
        postAlert(
            notificationId = 9001,
            title = "Alertas de GolMetrics Activas",
            body = "Recibirás avisos en vivo de inicio, goles y tarjetas rojas de tus equipos favoritos."
        )
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = CHANNEL_DESC
            }
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            manager?.createNotificationChannel(channel)
        }
    }

    private fun postAlert(notificationId: Int, title: String, body: String) {
        if (!hasNotificationPermission()) return
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        }
    }
}
