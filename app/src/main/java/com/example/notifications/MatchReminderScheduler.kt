package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.example.data.FootballMatch
import com.example.data.MatchStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ReminderActionResult(
    val scheduled: Boolean,
    val message: String
)

class MatchReminderScheduler(context: Context) {

    private val appContext = context.applicationContext
    private val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager

    companion object {
        private const val FIFTEEN_MINUTES_MS = 15L * 60L * 1000L
    }

    fun schedule15MinBefore(match: FootballMatch): ReminderActionResult {
        if (match.status == MatchStatus.LIVE) {
            return ReminderActionResult(
                scheduled = false,
                message = "Este partido ya está en vivo."
            )
        }
        if (match.status == MatchStatus.POST) {
            return ReminderActionResult(
                scheduled = false,
                message = "Este partido ya finalizó."
            )
        }
        val kickoffMs = match.dateEpochMs
        val nowMs = System.currentTimeMillis()
        if (kickoffMs <= 0L) {
            return ReminderActionResult(
                scheduled = false,
                message = "Horario exacto aún por confirmar para este encuentro."
            )
        }
        if (kickoffMs <= nowMs) {
            return ReminderActionResult(
                scheduled = false,
                message = "La hora de inicio ya comenzó."
            )
        }

        val triggerAtMs = kickoffMs - FIFTEEN_MINUTES_MS
        if (triggerAtMs <= nowMs) {
            val minsLeft = ((kickoffMs - nowMs) / 60_000L).coerceAtLeast(1L)
            val title = "⏰ ¡Faltan $minsLeft min! ${match.homeTeam.shortName} vs ${match.awayTeam.shortName}"
            val body = "Inicio: ${match.localTimeDisplay} • Pronóstico TactiQ AI: ${match.prediction.recommendedMarket} (${match.prediction.topScoreline})"
            MatchAlertNotifier.getInstance(appContext).postPreMatchReminder(
                notificationId = (match.id.hashCode() * 31) + 15,
                title = title,
                body = body
            )
            return ReminderActionResult(
                scheduled = false,
                message = "Faltan $minsLeft min para el inicio: enviamos el aviso ahora."
            )
        }

        val pendingIntent = buildPendingIntent(match, flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        alarmManager?.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerAtMs,
            pendingIntent
        )

        val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        val triggerTimeText = fmt.format(Date(triggerAtMs))
        return ReminderActionResult(
            scheduled = true,
            message = "Alerta programada a las $triggerTimeText (15 min antes de ${match.homeTeam.shortName} vs ${match.awayTeam.shortName})"
        )
    }

    fun cancel(matchId: String): ReminderActionResult {
        val intent = Intent(appContext, MatchReminderReceiver::class.java).apply {
            action = "com.example.notifications.PRE_MATCH_REMINDER_$matchId"
        }
        val existing = PendingIntent.getBroadcast(
            appContext,
            matchId.hashCode(),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (existing != null) {
            alarmManager?.cancel(existing)
            existing.cancel()
        }
        return ReminderActionResult(
            scheduled = false,
            message = "Alerta local cancelada."
        )
    }

    private fun buildPendingIntent(match: FootballMatch, flags: Int): PendingIntent {
        val intent = Intent(appContext, MatchReminderReceiver::class.java).apply {
            action = "com.example.notifications.PRE_MATCH_REMINDER_${match.id}"
            putExtra(MatchReminderReceiver.EXTRA_MATCH_ID, match.id)
            putExtra(MatchReminderReceiver.EXTRA_LEAGUE_NAME, match.leagueName)
            putExtra(MatchReminderReceiver.EXTRA_HOME_NAME, match.homeTeam.shortName)
            putExtra(MatchReminderReceiver.EXTRA_AWAY_NAME, match.awayTeam.shortName)
            putExtra(MatchReminderReceiver.EXTRA_KICKOFF_TIME, match.localTimeDisplay)
            putExtra(MatchReminderReceiver.EXTRA_PICK, match.prediction.recommendedMarket)
            putExtra(MatchReminderReceiver.EXTRA_SCORE, match.prediction.topScoreline)
        }
        return PendingIntent.getBroadcast(
            appContext,
            match.id.hashCode(),
            intent,
            flags
        )
    }
}
