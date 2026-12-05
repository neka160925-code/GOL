package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.data.FootballMatch
import com.example.data.MatchStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

data class ReminderActionResult(
    val scheduled: Boolean,
    val message: String,
    val activateServiceNow: Boolean = false
)

class MatchReminderScheduler(context: Context) {

    private val appContext = context.applicationContext
    private val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
    private val workManager = WorkManager.getInstance(appContext)

    companion object {
        private const val FIFTEEN_MINUTES_MS = 15L * 60L * 1000L
        private const val TEN_MINUTES_MS = 10L * 60L * 1000L
        private const val WORK_NAME_PREFIX = "match_watch_"
    }

    fun scheduleOrActivateWatch(match: FootballMatch): ReminderActionResult {
        if (match.status == MatchStatus.POST) {
            return ReminderActionResult(
                scheduled = false,
                message = "Este partido ya finalizó.",
                activateServiceNow = false
            )
        }

        val kickoffMs = match.dateEpochMs
        val nowMs = System.currentTimeMillis()

        // Activación inmediata si ya está En Vivo o falta menos de 15 minutos para el inicio
        val isWithin15Min = kickoffMs > 0L && (kickoffMs - nowMs) < FIFTEEN_MINUTES_MS
        if (match.status == MatchStatus.LIVE || isWithin15Min) {
            MatchAlertNotifier.getInstance(appContext).seedMatchSnapshot(match)
            val msg = if (match.status == MatchStatus.LIVE) {
                "Siguiendo en vivo: recibirás alertas de goles, medio tiempo y final aunque cierres la app."
            } else {
                val minsLeft = ((kickoffMs - nowMs) / 60_000L).coerceAtLeast(1L)
                "Faltan $minsLeft min: monitor en vivo activado en segundo plano."
            }
            return ReminderActionResult(
                scheduled = true,
                message = msg,
                activateServiceNow = true
            )
        }

        if (kickoffMs <= 0L) {
            return ReminderActionResult(
                scheduled = false,
                message = "Horario exacto aún por confirmar para este encuentro.",
                activateServiceNow = false
            )
        }

        // Falta más de 15 min: programar AlarmManager + WorkManager para activarlo 10 minutos antes
        val triggerAtMs = (kickoffMs - TEN_MINUTES_MS).coerceAtLeast(nowMs + 5_000L)
        val delayMs = (triggerAtMs - nowMs).coerceAtLeast(5_000L)

        val pendingIntent = buildPendingIntent(
            match = match,
            flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching {
            alarmManager?.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMs,
                pendingIntent
            )
        }

        val inputData = Data.Builder()
            .putString(MatchReminderReceiver.EXTRA_MATCH_ID, match.id)
            .putString(MatchReminderReceiver.EXTRA_LEAGUE_SLUG, match.leagueSlug)
            .putString(MatchReminderReceiver.EXTRA_LEAGUE_NAME, match.leagueName)
            .putString(MatchReminderReceiver.EXTRA_HOME_TEAM_ID, match.homeTeam.id)
            .putString(MatchReminderReceiver.EXTRA_AWAY_TEAM_ID, match.awayTeam.id)
            .putString(MatchReminderReceiver.EXTRA_HOME_NAME, match.homeTeam.shortName)
            .putString(MatchReminderReceiver.EXTRA_AWAY_NAME, match.awayTeam.shortName)
            .putString(MatchReminderReceiver.EXTRA_KICKOFF_TIME, match.localTimeDisplay)
            .putString(MatchReminderReceiver.EXTRA_PICK, match.prediction.recommendedMarket)
            .putString(MatchReminderReceiver.EXTRA_SCORE, match.prediction.topScoreline)
            .build()

        val workRequest = OneTimeWorkRequestBuilder<MatchReminderWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .setInputData(inputData)
            .addTag(WORK_NAME_PREFIX + match.id)
            .build()

        workManager.enqueueUniqueWork(
            WORK_NAME_PREFIX + match.id,
            ExistingWorkPolicy.REPLACE,
            workRequest
        )

        val fmt = SimpleDateFormat("HH:mm", Locale.US)
        val triggerTimeText = fmt.format(Date(triggerAtMs))
        return ReminderActionResult(
            scheduled = true,
            message = "Alerta programada a las $triggerTimeText (activará seguimiento 10 min antes)",
            activateServiceNow = false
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
        workManager.cancelUniqueWork(WORK_NAME_PREFIX + matchId)
        return ReminderActionResult(
            scheduled = false,
            message = "Seguimiento y alerta cancelados.",
            activateServiceNow = false
        )
    }

    private fun buildPendingIntent(match: FootballMatch, flags: Int): PendingIntent {
        val intent = Intent(appContext, MatchReminderReceiver::class.java).apply {
            action = "com.example.notifications.PRE_MATCH_REMINDER_${match.id}"
            putExtra(MatchReminderReceiver.EXTRA_MATCH_ID, match.id)
            putExtra(MatchReminderReceiver.EXTRA_LEAGUE_SLUG, match.leagueSlug)
            putExtra(MatchReminderReceiver.EXTRA_LEAGUE_NAME, match.leagueName)
            putExtra(MatchReminderReceiver.EXTRA_HOME_TEAM_ID, match.homeTeam.id)
            putExtra(MatchReminderReceiver.EXTRA_AWAY_TEAM_ID, match.awayTeam.id)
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
