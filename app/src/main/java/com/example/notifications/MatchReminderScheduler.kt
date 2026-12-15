package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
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
        private const val PERIODIC_ALERTS_WORK_NAME = "tactiq_periodic_favorite_alerts"
        private const val FIFTY_FIVE_MINUTES_MS = 55L * 60L * 1000L
        private const val FIFTEEN_MINUTES_MS = 15L * 60L * 1000L
        private const val TEN_MINUTES_MS = 10L * 60L * 1000L
        private const val WORK_NAME_PREFIX = "match_watch_"
        private const val WORK_PRE_XI_PREFIX = "match_pre_xi_"
        private const val WORK_KICKOFF_PREFIX = "match_kickoff_"

        /**
         * Registra la sincronización periódica con ExistingPeriodicWorkPolicy.KEEP
         * (nunca REPLACE al abrir la app) para evitar tareas duplicadas o disparos repetidos.
         */
        fun ensurePeriodicAlertsWorker(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<FavoriteMatchesSyncWorker>(
                15L,
                TimeUnit.MINUTES
            )
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 2L, TimeUnit.MINUTES)
                .build()

            runCatching {
                WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                    PERIODIC_ALERTS_WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    request
                )
            }
        }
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
        val isUpcomingWithTime = match.status == MatchStatus.PRE && kickoffMs > 0L

        // Programar siempre los OneTimeWorkRequest puntuales para partidos próximos:
        // 1) 55 minutos antes para revisar alineaciones confirmadas (XI)
        // 2) A la hora exacta de inicio del encuentro (kickoff)
        if (isUpcomingWithTime) {
            scheduleExactPreLineupAndKickoffWorkers(match, kickoffMs, nowMs)
        }

        // Activación inmediata si ya está En Vivo o falta menos de 15 minutos para el inicio
        val isWithin15Min = kickoffMs > 0L && (kickoffMs - nowMs) < FIFTEEN_MINUTES_MS
        if (match.status == MatchStatus.LIVE || isWithin15Min) {
            MatchAlertNotifier.getInstance(appContext).seedMatchSnapshot(match)
            val msg = if (match.status == MatchStatus.LIVE) {
                "Siguiendo en vivo: recibirás alertas de goles, medio tiempo y final aunque cierres la app."
            } else {
                val minsLeft = ((kickoffMs - nowMs) / 60_000L).coerceAtLeast(1L)
                "Faltan $minsLeft min: monitor en vivo activado y aviso puntual al inicio."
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

        // Falta más de 15 min: además de los workers de 55 min (XI) e inicio exacto, programar aviso previo 10 min antes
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

        val pre10Input = buildBaseInputData(match, MatchReminderReceiver.WORK_KIND_PRE_10M)
        val pre10Work = OneTimeWorkRequestBuilder<MatchReminderWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .setInputData(pre10Input)
            .addTag(WORK_NAME_PREFIX + match.id)
            .build()

        workManager.enqueueUniqueWork(
            WORK_NAME_PREFIX + match.id,
            ExistingWorkPolicy.KEEP,
            pre10Work
        )

        val fmt = SimpleDateFormat("HH:mm", Locale.US)
        val kickoffTimeText = fmt.format(Date(kickoffMs))
        val lineupCheckAtMs = kickoffMs - FIFTY_FIVE_MINUTES_MS
        val msg = if (lineupCheckAtMs > nowMs) {
            val lineupTimeText = fmt.format(Date(lineupCheckAtMs))
            "Alertas puntuales listas: alineaciones ($lineupTimeText) e inicio exacto ($kickoffTimeText)."
        } else {
            "Alerta puntual programada al inicio exacto ($kickoffTimeText) y revisión de alineaciones."
        }
        return ReminderActionResult(
            scheduled = true,
            message = msg,
            activateServiceNow = false
        )
    }

    private fun scheduleExactPreLineupAndKickoffWorkers(
        match: FootballMatch,
        kickoffMs: Long,
        nowMs: Long
    ) {
        val networkConstraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        // 1) Revisión puntual de alineaciones 55 minutos antes del inicio
        val notifier = MatchAlertNotifier.getInstance(appContext)
        if (!notifier.hasSentLineupAlert(match.id) && kickoffMs > nowMs) {
            val preLineupDelayMs = (kickoffMs - FIFTY_FIVE_MINUTES_MS - nowMs).coerceAtLeast(0L)
            val preLineupWork = OneTimeWorkRequestBuilder<MatchReminderWorker>()
                .setInitialDelay(preLineupDelayMs, TimeUnit.MILLISECONDS)
                .setConstraints(networkConstraints)
                .setBackoffCriteria(BackoffPolicy.LINEAR, 10L, TimeUnit.MINUTES)
                .setInputData(buildBaseInputData(match, MatchReminderReceiver.WORK_KIND_PRE_XI))
                .addTag(WORK_PRE_XI_PREFIX + match.id)
                .build()

            workManager.enqueueUniqueWork(
                WORK_PRE_XI_PREFIX + match.id,
                ExistingWorkPolicy.KEEP,
                preLineupWork
            )
        }

        // 2) Disparo puntual a la hora exacta de inicio del encuentro
        val kickoffDelayMs = (kickoffMs - nowMs).coerceAtLeast(0L)
        if (!notifier.hasSentEventKey(MatchAlertNotifier.keyKickoff(match.id)) &&
            (kickoffMs + 5L * 60_000L) > nowMs
        ) {
            val kickoffWork = OneTimeWorkRequestBuilder<MatchReminderWorker>()
                .setInitialDelay(kickoffDelayMs, TimeUnit.MILLISECONDS)
                .setConstraints(networkConstraints)
                .setBackoffCriteria(BackoffPolicy.LINEAR, 1L, TimeUnit.MINUTES)
                .setInputData(buildBaseInputData(match, MatchReminderReceiver.WORK_KIND_KICKOFF))
                .addTag(WORK_KICKOFF_PREFIX + match.id)
                .build()

            workManager.enqueueUniqueWork(
                WORK_KICKOFF_PREFIX + match.id,
                ExistingWorkPolicy.KEEP,
                kickoffWork
            )
        }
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
        workManager.cancelUniqueWork(WORK_PRE_XI_PREFIX + matchId)
        workManager.cancelUniqueWork(WORK_KICKOFF_PREFIX + matchId)
        return ReminderActionResult(
            scheduled = false,
            message = "Seguimiento y alerta cancelados.",
            activateServiceNow = false
        )
    }

    private fun buildBaseInputData(match: FootballMatch, workKind: String): Data {
        return Data.Builder()
            .putString(MatchReminderReceiver.EXTRA_WORK_KIND, workKind)
            .putString(MatchReminderReceiver.EXTRA_MATCH_ID, match.id)
            .putString(MatchReminderReceiver.EXTRA_LEAGUE_SLUG, match.leagueSlug)
            .putString(MatchReminderReceiver.EXTRA_LEAGUE_NAME, match.leagueName)
            .putString(MatchReminderReceiver.EXTRA_SPORT, match.sport.name)
            .putString(MatchReminderReceiver.EXTRA_HOME_TEAM_ID, match.homeTeam.id)
            .putString(MatchReminderReceiver.EXTRA_AWAY_TEAM_ID, match.awayTeam.id)
            .putString(MatchReminderReceiver.EXTRA_HOME_NAME, match.homeTeam.shortName)
            .putString(MatchReminderReceiver.EXTRA_AWAY_NAME, match.awayTeam.shortName)
            .putString(MatchReminderReceiver.EXTRA_KICKOFF_TIME, match.localTimeDisplay)
            .putLong(MatchReminderReceiver.EXTRA_KICKOFF_EPOCH_MS, match.dateEpochMs)
            .putString(MatchReminderReceiver.EXTRA_PICK, match.prediction.recommendedMarket)
            .putString(MatchReminderReceiver.EXTRA_SCORE, match.prediction.topScoreline)
            .build()
    }

    private fun buildPendingIntent(match: FootballMatch, flags: Int): PendingIntent {
        val intent = Intent(appContext, MatchReminderReceiver::class.java).apply {
            action = "com.example.notifications.PRE_MATCH_REMINDER_${match.id}"
            putExtra(MatchReminderReceiver.EXTRA_MATCH_ID, match.id)
            putExtra(MatchReminderReceiver.EXTRA_LEAGUE_SLUG, match.leagueSlug)
            putExtra(MatchReminderReceiver.EXTRA_LEAGUE_NAME, match.leagueName)
            putExtra(MatchReminderReceiver.EXTRA_SPORT, match.sport.name)
            putExtra(MatchReminderReceiver.EXTRA_HOME_TEAM_ID, match.homeTeam.id)
            putExtra(MatchReminderReceiver.EXTRA_AWAY_TEAM_ID, match.awayTeam.id)
            putExtra(MatchReminderReceiver.EXTRA_HOME_NAME, match.homeTeam.shortName)
            putExtra(MatchReminderReceiver.EXTRA_AWAY_NAME, match.awayTeam.shortName)
            putExtra(MatchReminderReceiver.EXTRA_KICKOFF_TIME, match.localTimeDisplay)
            putExtra(MatchReminderReceiver.EXTRA_KICKOFF_EPOCH_MS, match.dateEpochMs)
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
