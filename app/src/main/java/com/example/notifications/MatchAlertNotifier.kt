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
import com.example.data.SportMode
import com.example.data.hasConfirmedLineups
import java.util.concurrent.ConcurrentHashMap

class MatchAlertNotifier(context: Context) {

    private val appContext = context.applicationContext

    companion object {
        private const val CHANNEL_ID = "golmetrics_match_alerts_v2"
        private const val CHANNEL_NAME = "Alertas Instantáneas de Partidos"
        private const val CHANNEL_DESC = "Notificaciones inmediatas de inicio, goles, touchdowns, medio tiempo y final"
        const val MONITOR_CHANNEL_ID = "golmetrics_live_monitor"
        private const val MONITOR_CHANNEL_NAME = "Monitor en Vivo (Segundo Plano)"
        private val VIBRATION_PATTERN = longArrayOf(0L, 250L, 120L, 250L)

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
        val redCardsCount: Int,
        val isHalftime: Boolean
    )

    private val snapshots = ConcurrentHashMap<String, TrackedSnapshot>()
    private val pressureAlertsFired = ConcurrentHashMap.newKeySet<String>()
    private val halftimeAlertsFired = ConcurrentHashMap.newKeySet<String>()
    private val fulltimeAlertsFired = ConcurrentHashMap.newKeySet<String>()
    private val preMatchAlertsFired = ConcurrentHashMap.newKeySet<String>()
    private val lineupPrefs = appContext.getSharedPreferences("golmetrics_lineup_alerts_sent", Context.MODE_PRIVATE)
    private val lineupAlertsFired = ConcurrentHashMap.newKeySet<String>().apply {
        addAll(lineupPrefs.all.keys)
    }

    init {
        ensureNotificationChannels()
    }

    fun hasSentLineupAlert(matchId: String): Boolean = matchId in lineupAlertsFired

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

    fun seedMatchSnapshot(match: FootballMatch) {
        val snap = TrackedSnapshot(
            status = match.status,
            homeScore = match.homeTeam.score ?: 0,
            awayScore = match.awayTeam.score ?: 0,
            redCardsCount = match.events.count { it.kind == EventKind.RED_CARD },
            isHalftime = isMatchHalftime(match)
        )
        snapshots.putIfAbsent(match.id, snap)
    }

    fun seedMatches(matches: List<FootballMatch>) {
        matches.forEach(::seedMatchSnapshot)
    }

    fun evaluateLiveAlerts(matches: List<FootballMatch>, prefs: AlertPreferences) {
        if (matches.isEmpty()) return

        val watchedMetaIds = prefs.watchedMatchesMeta.map { it.matchId }.toSet()

        for (match in matches) {
            val isBellWatched = match.id in prefs.scheduledAlertMatchIds || match.id in watchedMetaIds
            val isFavoriteTeamMatch = match.homeTeam.id in prefs.favoriteTeamIds ||
                match.awayTeam.id in prefs.favoriteTeamIds
            val isWatched = isBellWatched ||
                isFavoriteTeamMatch ||
                match.leagueSlug in prefs.favoriteLeagueSlugs

            val homeScore = match.homeTeam.score ?: 0
            val awayScore = match.awayTeam.score ?: 0
            val redCardsCount = match.events.count { it.kind == EventKind.RED_CARD }
            val currentHalftime = isMatchHalftime(match)

            val prev = snapshots[match.id]
            val current = TrackedSnapshot(
                status = match.status,
                homeScore = homeScore,
                awayScore = awayScore,
                redCardsCount = redCardsCount,
                isHalftime = currentHalftime
            )
            snapshots[match.id] = current

            val canNotify = hasNotificationPermission() && (prefs.notificationsEnabled || isFavoriteTeamMatch)
            if (canNotify) {
                evaluateLineupConfirmationAlert(
                    match = match,
                    isFavoriteTeamMatch = isFavoriteTeamMatch,
                    isBellWatched = isBellWatched
                )
                if (prev != null && isWatched) {
                    // 1. Inicio del partido
                    if (prefs.notifyKickoff && prev.status == MatchStatus.PRE && match.status == MatchStatus.LIVE) {
                        val favPrefix = if (isFavoriteTeamMatch) "⭐ " else ""
                        postAlert(
                            notificationId = (match.id.hashCode() * 31) + 1,
                            title = "${favPrefix}⏱️ ¡Inició el partido! • ${match.leagueName}",
                            body = "${match.homeTeam.shortName} vs ${match.awayTeam.shortName} ya está en juego."
                        )
                    }

                    // 2. Gol, Touchdown o cambio de marcador (prioridad inmediata en equipos favoritos ⭐)
                    val isActiveOrJustEnded = match.status == MatchStatus.LIVE ||
                        (prev.status == MatchStatus.LIVE && match.status == MatchStatus.POST)
                    if (prefs.notifyGoals && isActiveOrJustEnded && (homeScore != prev.homeScore || awayScore != prev.awayScore)) {
                        val scoreIncreased = homeScore > prev.homeScore || awayScore > prev.awayScore
                        val favPrefix = if (isFavoriteTeamMatch) "⭐ " else ""
                        val clockTag = match.clockDisplay.ifBlank { match.statusDetail }
                        val title = if (scoreIncreased) {
                            val isHomeScoring = homeScore > prev.homeScore
                            val scorerSide = if (isHomeScoring) match.homeTeam.shortName else match.awayTeam.shortName
                            if (match.sport == SportMode.AMERICAN_FOOTBALL) {
                                val delta = if (isHomeScoring) homeScore - prev.homeScore else awayScore - prev.awayScore
                                when {
                                    delta >= 6 -> "${favPrefix}🏈 ¡TOUCHDOWN de $scorerSide! ($clockTag)"
                                    delta == 3 -> "${favPrefix}🏈 ¡Gol de Campo de $scorerSide! ($clockTag)"
                                    delta == 2 -> "${favPrefix}🏈 ¡Puntos de $scorerSide! ($clockTag)"
                                    else -> "${favPrefix}🏈 ¡Anotación de $scorerSide! ($clockTag)"
                                }
                            } else {
                                "${favPrefix}⚽ ¡GOL de $scorerSide! ($clockTag)"
                            }
                        } else {
                            "${favPrefix}🔄 Cambio de marcador • $clockTag"
                        }
                        val scoreAlertId = (match.id.hashCode() * 31) + 20 + (homeScore * 7) + awayScore
                        postAlert(
                            notificationId = scoreAlertId,
                            title = title,
                            body = "${match.homeTeam.shortName} $homeScore - $awayScore ${match.awayTeam.shortName} · ${match.leagueName}"
                        )
                    }

                    // 3. Medio Tiempo
                    if (!prev.isHalftime && currentHalftime && halftimeAlertsFired.add(match.id)) {
                        postAlert(
                            notificationId = (match.id.hashCode() * 31) + 10,
                            title = "⏸️ Medio Tiempo • ${match.leagueName}",
                            body = "${match.homeTeam.shortName} $homeScore - $awayScore ${match.awayTeam.shortName}"
                        )
                    }

                    // 4. Final del partido
                    if ((prev.status == MatchStatus.LIVE || prev.status == MatchStatus.PRE) &&
                        match.status == MatchStatus.POST &&
                        fulltimeAlertsFired.add(match.id)
                    ) {
                        postAlert(
                            notificationId = (match.id.hashCode() * 31) + 11,
                            title = "🏁 Final del partido • ${match.leagueName}",
                            body = "${match.homeTeam.shortName} $homeScore - $awayScore ${match.awayTeam.shortName} (${match.statusDetail})"
                        )
                    }

                    // 5. Tarjetas rojas / Turnovers
                    if (prefs.notifyRedCards && match.status == MatchStatus.LIVE && redCardsCount > prev.redCardsCount) {
                        val isAmerican = match.sport == SportMode.AMERICAN_FOOTBALL
                        postAlert(
                            notificationId = (match.id.hashCode() * 31) + 3,
                            title = if (isAmerican) "🔄 Pérdida de Balón • ${match.statusDetail}" else "🟥 Tarjeta Roja • ${match.statusDetail}",
                            body = if (isAmerican) {
                                "Turnover clave en ${match.homeTeam.shortName} $homeScore - $awayScore ${match.awayTeam.shortName}"
                            } else {
                                "Expulsión en ${match.homeTeam.shortName} $homeScore - $awayScore ${match.awayTeam.shortName}"
                            }
                        )
                    }
                }

                // 6. Alertas de presión o Zona Roja
                if (prefs.notifyLivePressure && match.status == MatchStatus.LIVE && (isWatched || prefs.pressureScopeAllLive)) {
                    if (match.sport == SportMode.AMERICAN_FOOTBALL) {
                        evaluateAmericanPressureOpportunity(match, homeScore, awayScore)
                    } else {
                        evaluateLivePressureOpportunity(match, homeScore, awayScore)
                    }
                }
            }
        }
    }

    private fun evaluateLineupConfirmationAlert(
        match: FootballMatch,
        isFavoriteTeamMatch: Boolean,
        isBellWatched: Boolean
    ) {
        if (match.status != MatchStatus.PRE) return
        if (!isFavoriteTeamMatch && !isBellWatched) return
        if (!match.hasConfirmedLineups()) return
        if (!lineupAlertsFired.add(match.id)) return
        lineupPrefs.edit().putLong(match.id, System.currentTimeMillis()).apply()

        val home = match.homeTeam.shortName.ifBlank { match.homeTeam.name }
        val away = match.awayTeam.shortName.ifBlank { match.awayTeam.name }
        val homeForm = match.homeLineup?.formation?.takeIf { it.isNotBlank() && it != "Depth Chart" }
        val awayForm = match.awayLineup?.formation?.takeIf { it.isNotBlank() && it != "Depth Chart" }
        val formationsTag = if (homeForm != null && awayForm != null) {
            " ($homeForm vs $awayForm)"
        } else {
            ""
        }
        val timeSuffix = match.localTimeDisplay.takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
        val bodyText = if (match.sport == SportMode.AMERICAN_FOOTBALL) {
            "$home vs $away$timeSuffix ya publicó sus titulares oficiales$formationsTag. Toca para ver el roster en TactiQ AI."
        } else {
            "$home vs $away$timeSuffix ya publicó su XI titular confirmado$formationsTag. Toca para ver la alineación en TactiQ AI."
        }
        postAlert(
            notificationId = (match.id.hashCode() * 31) + 42,
            title = "⭐ 📋 ¡Alineaciones Confirmadas! • ${match.leagueName}",
            body = bodyText
        )
    }

    private fun isMatchHalftime(match: FootballMatch): Boolean {
        if (match.status != MatchStatus.LIVE) return false
        val detail = match.statusDetail.trim().lowercase()
        return "entretiempo" in detail ||
            "medio tiempo" in detail ||
            "halftime" in detail ||
            "descanso" in detail ||
            detail == "ht"
    }

    private fun evaluateAmericanPressureOpportunity(
        match: FootballMatch,
        homeScore: Int,
        awayScore: Int
    ) {
        val sit = match.gridironSituation
        if (sit?.isRedZone == true) {
            val possTeam = if (sit.possessionIsHome) match.homeTeam.shortName else match.awayTeam.shortName
            val key = "${match.id}_rz_${sit.quarter}_${sit.possessionIsHome}"
            if (pressureAlertsFired.add(key)) {
                postAlert(
                    notificationId = (match.id.hashCode() * 31) + 7,
                    title = "🚨 Zona Roja (${match.statusDetail}) • $possTeam",
                    body = "$possTeam amenaza en Zona Roja (${sit.downDistanceText}). ${match.homeTeam.shortName} $homeScore - $awayScore ${match.awayTeam.shortName}."
                )
            }
        }
        val ydsStat = match.stats.firstOrNull { it.key == "totalYards" } ?: return
        val ydsH = ydsStat.homeValue.toInt()
        val ydsA = ydsStat.awayValue.toInt()
        if (homeScore <= awayScore && ydsH - ydsA >= 100) {
            val key = "${match.id}_yds_home"
            if (pressureAlertsFired.add(key)) {
                postAlert(
                    notificationId = (match.id.hashCode() * 31) + 8,
                    title = "🔥 Dominio en Yardas • ${match.homeTeam.shortName}",
                    body = "${match.homeTeam.shortName} ($homeScore-$awayScore) domina con $ydsH vs $ydsA yardas totales ante ${match.awayTeam.shortName}."
                )
            }
        } else if (awayScore <= homeScore && ydsA - ydsH >= 100) {
            val key = "${match.id}_yds_away"
            if (pressureAlertsFired.add(key)) {
                postAlert(
                    notificationId = (match.id.hashCode() * 31) + 9,
                    title = "🔥 Dominio en Yardas • ${match.awayTeam.shortName}",
                    body = "${match.awayTeam.shortName} ($homeScore-$awayScore) domina con $ydsA vs $ydsH yardas totales ante ${match.homeTeam.shortName}."
                )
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
                    val stateTxt = if (awayScore < homeScore) "va abajo $awayScore-$homeScore" else "empata $awayScore-$homeScore"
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
            body = "Recibirás notificaciones en tiempo real de inicio, goles, touchdowns, medio tiempo y final."
        )
    }

    fun postPreMatchReminderIfNotSent(
        matchId: String,
        notificationId: Int,
        title: String,
        body: String
    ) {
        if (matchId.isNotBlank() && !preMatchAlertsFired.add(matchId)) return
        ensureNotificationChannels()
        postAlert(
            notificationId = notificationId,
            title = title,
            body = body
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
                vibrationPattern = VIBRATION_PATTERN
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
        ensureNotificationChannels()
        val intent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val builder = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setSound(soundUri)
            .setVibrate(VIBRATION_PATTERN)
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .setContentIntent(pendingIntent)

        runCatching {
            NotificationManagerCompat.from(appContext).notify(notificationId, builder.build())
        }
    }
}
