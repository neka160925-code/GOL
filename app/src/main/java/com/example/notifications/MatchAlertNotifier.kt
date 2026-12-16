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
    private val notifiedStore = NotifiedEventsStore.getInstance(appContext)

    companion object {
        private const val CHANNEL_ID = "golmetrics_match_alerts_v2"
        private const val CHANNEL_NAME = "Alertas Instantáneas de Partidos"
        private const val CHANNEL_DESC = "Notificaciones inmediatas de alineaciones, inicio, goles, touchdowns, medio tiempo y final"
        const val MONITOR_CHANNEL_ID = "golmetrics_live_monitor"
        private const val MONITOR_CHANNEL_NAME = "Monitor en Vivo (Segundo Plano)"
        private val VIBRATION_PATTERN = longArrayOf(0L, 250L, 120L, 250L)

        fun keyPreLineups(matchId: String): String = "${matchId}_pre_xi"
        fun keyPreMatch10Min(matchId: String): String = "${matchId}_pre_10m"
        fun keyKickoff(matchId: String): String = "${matchId}_start"
        fun keyScore(matchId: String, homeScore: Int, awayScore: Int): String =
            "${matchId}_score_${homeScore}_${awayScore}"
        fun keyHalftime(matchId: String): String = "${matchId}_ht"
        fun keyFulltime(matchId: String): String = "${matchId}_end"
        fun keyRedCard(matchId: String, redCardsCount: Int): String = "${matchId}_red_$redCardsCount"

        fun notificationIdForMatch(matchId: String): Int {
            return if (matchId.isNotBlank()) matchId.hashCode() else 9002
        }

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

    init {
        ensureNotificationChannels()
    }

    fun hasSentEventKey(eventKey: String): Boolean = notifiedStore.hasKey(eventKey)

    fun hasSentLineupAlert(matchId: String): Boolean = notifiedStore.hasKey(keyPreLineups(matchId))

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

            val allowTeamGoals = allowTeamScopedAlert(
                match = match,
                prefs = prefs,
                fallbackFlag = prefs.notifyGoals
            ) { it.notifyGoals }
            val allowTeamLineup = allowTeamScopedAlert(
                match = match,
                prefs = prefs,
                fallbackFlag = true
            ) { it.notifyLineup }
            val allowTeamStartEnd = allowTeamScopedAlert(
                match = match,
                prefs = prefs,
                fallbackFlag = prefs.notifyKickoff
            ) { it.notifyStartEnd }

            val canNotify = hasNotificationPermission() && (prefs.notificationsEnabled || isFavoriteTeamMatch)
            if (canNotify) {
                if (isFavoriteTeamMatch && prefs.autoPinFavoriteLiveBar && match.status == MatchStatus.LIVE) {
                    LiveMatchDynamicBarService.startAutoForFavoriteIfEligible(appContext, match)
                }
                evaluateLineupConfirmationAlert(
                    match = match,
                    isFavoriteTeamMatch = isFavoriteTeamMatch,
                    isBellWatched = isBellWatched,
                    allowLineupAlert = allowTeamLineup
                )
                if (prev != null && isWatched) {
                    // 1. Inicio del partido (clave persistente "${matchId}_start")
                    if (allowTeamStartEnd && prev.status == MatchStatus.PRE && match.status == MatchStatus.LIVE) {
                        val favPrefix = if (isFavoriteTeamMatch) "⭐ " else ""
                        postEventAlertIfNotSent(
                            matchId = match.id,
                            eventKey = keyKickoff(match.id),
                            title = "${favPrefix}⏱️ ¡Inició el partido! • ${match.leagueName}",
                            body = "${match.homeTeam.shortName} vs ${match.awayTeam.shortName} ya está en juego."
                        )
                    }

                    // 2. Gol, Touchdown o cambio de marcador (clave persistente "${matchId}_score_${home}_${away}")
                    val isActiveOrJustEnded = match.status == MatchStatus.LIVE ||
                        (prev.status == MatchStatus.LIVE && match.status == MatchStatus.POST)
                    if (allowTeamGoals && isActiveOrJustEnded && (homeScore != prev.homeScore || awayScore != prev.awayScore)) {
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
                        postEventAlertIfNotSent(
                            matchId = match.id,
                            eventKey = keyScore(match.id, homeScore, awayScore),
                            title = title,
                            body = "${match.homeTeam.shortName} $homeScore - $awayScore ${match.awayTeam.shortName} · ${match.leagueName}"
                        )
                    }

                    // 3. Medio Tiempo (clave persistente "${matchId}_ht")
                    if (allowTeamStartEnd && !prev.isHalftime && currentHalftime) {
                        postEventAlertIfNotSent(
                            matchId = match.id,
                            eventKey = keyHalftime(match.id),
                            title = "⏸️ Medio Tiempo • ${match.leagueName}",
                            body = "${match.homeTeam.shortName} $homeScore - $awayScore ${match.awayTeam.shortName}"
                        )
                    }

                    // 4. Final del partido (clave persistente "${matchId}_end")
                    if (allowTeamStartEnd &&
                        (prev.status == MatchStatus.LIVE || prev.status == MatchStatus.PRE) &&
                        match.status == MatchStatus.POST
                    ) {
                        postEventAlertIfNotSent(
                            matchId = match.id,
                            eventKey = keyFulltime(match.id),
                            title = "🏁 Final del partido • ${match.leagueName}",
                            body = "${match.homeTeam.shortName} $homeScore - $awayScore ${match.awayTeam.shortName} (${match.statusDetail})"
                        )
                    }

                    // 5. Tarjetas rojas / Turnovers (clave persistente "${matchId}_red_${count}")
                    if (prefs.notifyRedCards && match.status == MatchStatus.LIVE && redCardsCount > prev.redCardsCount) {
                        val isAmerican = match.sport == SportMode.AMERICAN_FOOTBALL
                        postEventAlertIfNotSent(
                            matchId = match.id,
                            eventKey = keyRedCard(match.id, redCardsCount),
                            title = if (isAmerican) "🔄 Pérdida de Balón • ${match.statusDetail}" else "🟥 Tarjeta Roja • ${match.statusDetail}",
                            body = if (isAmerican) {
                                "Turnover clave en ${match.homeTeam.shortName} $homeScore - $awayScore ${match.awayTeam.shortName}"
                            } else {
                                "Expulsión en ${match.homeTeam.shortName} $homeScore - $awayScore ${match.awayTeam.shortName}"
                            }
                        )
                    }
                }

                // 6. Alertas de presión o Zona Roja (todas protegidas en DataStore)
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

    fun buildLineupConfirmedMessage(match: FootballMatch): Pair<String, String> {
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
        val title = "⭐ 📋 ¡Alineaciones Confirmadas! • ${match.leagueName}"
        val body = if (match.sport == SportMode.AMERICAN_FOOTBALL) {
            "$home vs $away$timeSuffix ya publicó sus titulares oficiales$formationsTag. Toca para ver el roster en TactiQ AI."
        } else {
            "$home vs $away$timeSuffix ya publicó su XI titular confirmado$formationsTag. Toca para ver la alineación en TactiQ AI."
        }
        return title to body
    }

    private fun allowTeamScopedAlert(
        match: FootballMatch,
        prefs: AlertPreferences,
        fallbackFlag: Boolean,
        selector: (com.example.data.TeamAlertFilter) -> Boolean
    ): Boolean {
        val homeFav = match.homeTeam.id in prefs.favoriteTeamIds
        val awayFav = match.awayTeam.id in prefs.favoriteTeamIds
        if (!homeFav && !awayFav) return fallbackFlag
        val homeAllowed = homeFav && selector(prefs.filterForTeam(match.homeTeam.id))
        val awayAllowed = awayFav && selector(prefs.filterForTeam(match.awayTeam.id))
        return homeAllowed || awayAllowed
    }

    private fun evaluateLineupConfirmationAlert(
        match: FootballMatch,
        isFavoriteTeamMatch: Boolean,
        isBellWatched: Boolean,
        allowLineupAlert: Boolean = true
    ) {
        if (match.status != MatchStatus.PRE) return
        if (!isFavoriteTeamMatch && !isBellWatched) return
        if (!allowLineupAlert) return
        if (!match.hasConfirmedLineups()) return
        val (title, body) = buildLineupConfirmedMessage(match)
        postEventAlertIfNotSent(
            matchId = match.id,
            eventKey = keyPreLineups(match.id),
            title = title,
            body = body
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
            postEventAlertIfNotSent(
                matchId = match.id,
                eventKey = key,
                title = "🚨 Zona Roja (${match.statusDetail}) • $possTeam",
                body = "$possTeam amenaza en Zona Roja (${sit.downDistanceText}). ${match.homeTeam.shortName} $homeScore - $awayScore ${match.awayTeam.shortName}."
            )
        }
        val ydsStat = match.stats.firstOrNull { it.key == "totalYards" } ?: return
        val ydsH = ydsStat.homeValue.toInt()
        val ydsA = ydsStat.awayValue.toInt()
        if (homeScore <= awayScore && ydsH - ydsA >= 100) {
            postEventAlertIfNotSent(
                matchId = match.id,
                eventKey = "${match.id}_yds_home",
                title = "🔥 Dominio en Yardas • ${match.homeTeam.shortName}",
                body = "${match.homeTeam.shortName} ($homeScore-$awayScore) domina con $ydsH vs $ydsA yardas totales ante ${match.awayTeam.shortName}."
            )
        } else if (awayScore <= homeScore && ydsA - ydsH >= 100) {
            postEventAlertIfNotSent(
                matchId = match.id,
                eventKey = "${match.id}_yds_away",
                title = "🔥 Dominio en Yardas • ${match.awayTeam.shortName}",
                body = "${match.awayTeam.shortName} ($homeScore-$awayScore) domina con $ydsA vs $ydsH yardas totales ante ${match.homeTeam.shortName}."
            )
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
                val stateTxt = if (homeScore < awayScore) "va abajo $homeScore-$awayScore" else "empata $homeScore-$awayScore"
                postEventAlertIfNotSent(
                    matchId = match.id,
                    eventKey = "${match.id}_press_home",
                    title = "🔥 Presión en Vivo (${minute}') • ${match.homeTeam.shortName}",
                    body = "${match.homeTeam.shortName} $stateTxt vs ${match.awayTeam.shortName}, pero domina con ${possH.toInt()}% pos., $shotsH tiros al arco y $cornersH córners."
                )
            }
            awayPressing -> {
                val stateTxt = if (awayScore < homeScore) "va abajo $awayScore-$homeScore" else "empata $awayScore-$homeScore"
                postEventAlertIfNotSent(
                    matchId = match.id,
                    eventKey = "${match.id}_press_away",
                    title = "🔥 Presión en Vivo (${minute}') • ${match.awayTeam.shortName}",
                    body = "${match.awayTeam.shortName} $stateTxt vs ${match.homeTeam.shortName}, pero domina con ${possA.toInt()}% pos., $shotsA tiros al arco y $cornersA córners."
                )
            }
        }

        val totalGoals = homeScore + awayScore
        val totalShotsOnTarget = shotsH + shotsA
        val totalCorners = cornersH + cornersA
        if (minute in 55..82 && totalGoals <= 1 && totalShotsOnTarget >= 7 && totalCorners >= 7) {
            postEventAlertIfNotSent(
                matchId = match.id,
                eventKey = "${match.id}_high_tempo",
                title = "⚡ Ritmo Alto en Vivo (${minute}') • ${match.leagueName}",
                body = "${match.homeTeam.shortName} $homeScore-$awayScore ${match.awayTeam.shortName} suma $totalShotsOnTarget tiros al arco y $totalCorners córners. Alta probabilidad de gol o córner tardío."
            )
        }
    }

    fun postEventAlertIfNotSent(
        matchId: String,
        eventKey: String,
        title: String,
        body: String
    ): Boolean {
        if (!hasNotificationPermission()) return false
        if (!notifiedStore.tryAcquireKey(eventKey)) return false
        postAlert(
            notificationId = notificationIdForMatch(matchId),
            title = title,
            body = body
        )
        return true
    }

    suspend fun postEventAlertIfNotSentSuspend(
        matchId: String,
        eventKey: String,
        title: String,
        body: String
    ): Boolean {
        if (!hasNotificationPermission()) return false
        if (!notifiedStore.tryAcquireKeySuspend(eventKey)) return false
        postAlert(
            notificationId = notificationIdForMatch(matchId),
            title = title,
            body = body
        )
        return true
    }

    fun sendTestAlert() {
        if (!hasNotificationPermission()) return
        ensureNotificationChannels()
        postAlert(
            notificationId = 9001,
            title = "⚽ Alertas Instantáneas Activas",
            body = "Recibirás notificaciones puntuales sin duplicados de alineaciones, inicio, goles, medio tiempo y final."
        )
    }

    fun postPreMatchReminderIfNotSent(
        matchId: String,
        title: String,
        body: String
    ): Boolean {
        val safeKey = if (matchId.isNotBlank()) keyPreMatch10Min(matchId) else "pre_match_generic_${title.hashCode()}"
        return postEventAlertIfNotSent(
            matchId = matchId,
            eventKey = safeKey,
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
            .setSmallIcon(R.drawable.ic_stat_tactiq_ball)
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
