package com.example.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.glance.appwidget.updateAll
import okhttp3.Request
import com.example.MatchDeepLink
import com.example.R
import com.example.data.AmericanFootballRepository
import com.example.data.EventKind
import com.example.data.FootballMatch
import com.example.data.FootballRepository
import com.example.data.MatchStatus
import com.example.data.SportMode
import com.example.data.SupportedLeagues
import com.example.data.network.TactiQNetworkClient
import com.example.widget.TactiQGlanceWidget
import com.example.widget.TactiQWidgetSnapshot
import com.example.widget.TactiQWidgetStore
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Marcador Fijo en Vivo estilo "Isla Dinámica" / Live Activity (ForegroundService + RemoteViews).
 * - Actualiza summary?event={eventId} (Cache-Control: no-cache) cada 12 segundos.
 * - Vibra brevemente solo cuando cae un gol.
 * - Se cierra automáticamente 3 minutos después de marcar Final.
 */
class LiveMatchDynamicBarService : Service() {

    private data class DynamicBarSnapshot(
        val matchId: String,
        val leagueSlug: String,
        val leagueName: String,
        val sport: SportMode,
        val status: MatchStatus,
        val statusDetail: String,
        val clockDisplay: String,
        val homeName: String,
        val awayName: String,
        val homeAbbr: String,
        val awayAbbr: String,
        val homeLogoUrl: String = "",
        val awayLogoUrl: String = "",
        val homeScore: Int,
        val awayScore: Int,
        val localTimeDisplay: String,
        val venue: String,
        val lastGoalText: String,
        val isAutoFavorite: Boolean = false
    )

    companion object {
        private const val TAG = "LiveMatchDynamicBar"
        private const val LEGACY_CHANNEL_ID = "tactiq_dynamic_live_bar_v1"
        private const val CHANNEL_ID = "tactiq_dynamic_live_bar_v2"
        private const val CHANNEL_NAME = "Marcador en Vivo"
        private const val NOTIFICATION_ID = 4301
        private const val POLL_INTERVAL_MS = 12_000L
        private const val AUTO_CLOSE_AFTER_FINAL_MS = 3L * 60L * 1000L
        private const val CREST_SIZE_PX = 64

        const val ACTION_PIN = "com.example.notifications.ACTION_PIN_DYNAMIC_BAR"
        const val ACTION_CLOSE = "com.example.notifications.ACTION_CLOSE_DYNAMIC_BAR"

        private const val EXTRA_MATCH_ID = "extra_match_id"
        private const val EXTRA_LEAGUE_SLUG = "extra_league_slug"
        private const val EXTRA_LEAGUE_NAME = "extra_league_name"
        private const val EXTRA_SPORT = "extra_sport"
        private const val EXTRA_STATUS = "extra_status"
        private const val EXTRA_STATUS_DETAIL = "extra_status_detail"
        private const val EXTRA_CLOCK = "extra_clock"
        private const val EXTRA_HOME_NAME = "extra_home_name"
        private const val EXTRA_AWAY_NAME = "extra_away_name"
        private const val EXTRA_HOME_ABBR = "extra_home_abbr"
        private const val EXTRA_AWAY_ABBR = "extra_away_abbr"
        private const val EXTRA_HOME_LOGO_URL = "extra_home_logo_url"
        private const val EXTRA_AWAY_LOGO_URL = "extra_away_logo_url"
        private const val EXTRA_HOME_SCORE = "extra_home_score"
        private const val EXTRA_AWAY_SCORE = "extra_away_score"
        private const val EXTRA_LOCAL_TIME = "extra_local_time"
        private const val EXTRA_VENUE = "extra_venue"
        private const val EXTRA_LAST_GOAL = "extra_last_goal"
        private const val EXTRA_IS_AUTO_FAV = "extra_is_auto_fav"

        private val _pinnedMatchIdFlow = MutableStateFlow<String?>(null)
        val pinnedMatchIdFlow: StateFlow<String?> = _pinnedMatchIdFlow.asStateFlow()

        private val manuallyDismissedIds = ConcurrentHashMap.newKeySet<String>()
        private val crestBitmapCache = ConcurrentHashMap<String, Bitmap>()

        fun hasNotificationPermission(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        }

        fun pinMatch(context: Context, match: FootballMatch, isAutoFavorite: Boolean = false): Boolean {
            if (!hasNotificationPermission(context)) return false
            if (!isAutoFavorite) {
                manuallyDismissedIds.remove(match.id)
            }
            val intent = buildPinIntent(context, match, isAutoFavorite)
            return runCatching {
                ContextCompat.startForegroundService(context.applicationContext, intent)
                _pinnedMatchIdFlow.value = match.id
                true
            }.onFailure { err ->
                Log.w(TAG, "No se pudo fijar marcador en barra: ${err.message}")
            }.getOrDefault(false)
        }

        fun startAutoForFavoriteIfEligible(context: Context, match: FootballMatch) {
            if (match.status != MatchStatus.LIVE) return
            if (!hasNotificationPermission(context)) return
            if (match.id in manuallyDismissedIds) return
            val currentlyPinned = _pinnedMatchIdFlow.value
            if (currentlyPinned != null) return
            pinMatch(context, match, isAutoFavorite = true)
        }

        fun unpin(context: Context, markDismissed: Boolean = true) {
            val currentId = _pinnedMatchIdFlow.value
            if (markDismissed && !currentId.isNullOrBlank()) {
                manuallyDismissedIds.add(currentId)
            }
            _pinnedMatchIdFlow.value = null
            runCatching {
                context.applicationContext.stopService(
                    Intent(context.applicationContext, LiveMatchDynamicBarService::class.java)
                )
            }
            runCatching {
                NotificationManagerCompat.from(context.applicationContext).cancel(NOTIFICATION_ID)
            }
        }

        private fun buildPinIntent(
            context: Context,
            match: FootballMatch,
            isAutoFavorite: Boolean
        ): Intent {
            val latestGoalText = extractLatestGoalText(match)
            return Intent(context.applicationContext, LiveMatchDynamicBarService::class.java).apply {
                action = ACTION_PIN
                putExtra(EXTRA_MATCH_ID, match.id)
                putExtra(EXTRA_LEAGUE_SLUG, match.leagueSlug)
                putExtra(EXTRA_LEAGUE_NAME, match.leagueName)
                putExtra(EXTRA_SPORT, match.sport.name)
                putExtra(EXTRA_STATUS, match.status.name)
                putExtra(EXTRA_STATUS_DETAIL, match.statusDetail)
                putExtra(EXTRA_CLOCK, match.clockDisplay)
                putExtra(EXTRA_HOME_NAME, match.homeTeam.shortName.ifBlank { match.homeTeam.name })
                putExtra(EXTRA_AWAY_NAME, match.awayTeam.shortName.ifBlank { match.awayTeam.name })
                putExtra(
                    EXTRA_HOME_ABBR,
                    match.homeTeam.abbreviation.ifBlank {
                        match.homeTeam.shortName.take(3).uppercase(Locale.ROOT)
                    }
                )
                putExtra(
                    EXTRA_AWAY_ABBR,
                    match.awayTeam.abbreviation.ifBlank {
                        match.awayTeam.shortName.take(3).uppercase(Locale.ROOT)
                    }
                )
                putExtra(EXTRA_HOME_LOGO_URL, match.homeTeam.logoUrl)
                putExtra(EXTRA_AWAY_LOGO_URL, match.awayTeam.logoUrl)
                putExtra(EXTRA_HOME_SCORE, match.homeTeam.score ?: 0)
                putExtra(EXTRA_AWAY_SCORE, match.awayTeam.score ?: 0)
                putExtra(EXTRA_LOCAL_TIME, match.localTimeDisplay)
                putExtra(EXTRA_VENUE, match.venue)
                putExtra(EXTRA_LAST_GOAL, latestGoalText)
                putExtra(EXTRA_IS_AUTO_FAV, isAutoFavorite)
            }
        }

        private fun extractLatestGoalText(match: FootballMatch): String {
            val goal = match.events
                .filter {
                    it.kind == EventKind.GOAL ||
                        it.kind == EventKind.PENALTY_GOAL ||
                        it.kind == EventKind.OWN_GOAL
                }
                .maxByOrNull { it.minuteValue }
                ?: return ""
            val minute = goal.minuteDisplay.ifBlank { "${goal.minuteValue}'" }
            val scorer = goal.playerName.ifBlank {
                if (goal.isHome) match.homeTeam.shortName else match.awayTeam.shortName
            }
            val side = if (goal.isHome) match.homeTeam.shortName else match.awayTeam.shortName
            val suffix = when (goal.kind) {
                EventKind.PENALTY_GOAL -> " (Pen.)"
                EventKind.OWN_GOAL -> " (AG)"
                else -> ""
            }
            return "⚽ $minute $scorer$suffix · $side"
        }
    }

    private val errorHandler = CoroutineExceptionHandler { _, throwable ->
        if (throwable !is CancellationException) {
            Log.e(TAG, "Error controlado en LiveMatchDynamicBarService", throwable)
        }
    }
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + errorHandler)
    private var pollJob: Job? = null
    private var currentSnapshot: DynamicBarSnapshot? = null
    private var pulsePhase: Boolean = true
    private var finalDetectedAtMs: Long? = null

    private val footballRepo = FootballRepository()
    private val americanRepo = AmericanFootballRepository()

    override fun onCreate() {
        super.onCreate()
        TactiQNetworkClient.init(this)
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CLOSE) {
            val activeId = currentSnapshot?.matchId ?: _pinnedMatchIdFlow.value
            if (!activeId.isNullOrBlank()) {
                manuallyDismissedIds.add(activeId)
            }
            _pinnedMatchIdFlow.value = null
            pollJob?.cancel()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val incoming = intent?.let(::parseSnapshotFromIntent)
        if (incoming == null) {
            if (currentSnapshot == null) {
                stopSelf()
            }
            return START_NOT_STICKY
        }

        val isSwitchingMatch = currentSnapshot?.matchId != incoming.matchId
        currentSnapshot = incoming
        _pinnedMatchIdFlow.value = incoming.matchId
        if (isSwitchingMatch) {
            finalDetectedAtMs = if (incoming.status == MatchStatus.POST) System.currentTimeMillis() else null
            pulsePhase = true
        }

        ensureChannel()
        val notification = buildNotification(incoming, pulseOn = pulsePhase, remainingFinalMin = computeRemainingFinalMinutes())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        // Descargar los escudos de ambos equipos de inmediato para mostrarlos cuanto antes
        prefetchCrestsAndRefresh(incoming)
        startLivePollingLoop(incoming.matchId)
        return START_STICKY
    }

    private fun prefetchCrestsAndRefresh(snapshot: DynamicBarSnapshot) {
        if (snapshot.homeLogoUrl.isBlank() && snapshot.awayLogoUrl.isBlank()) return
        serviceScope.launch {
            val loadedAny = ensureCrestsLoaded(snapshot.homeLogoUrl, snapshot.awayLogoUrl)
            if (loadedAny) {
                val active = currentSnapshot ?: return@launch
                if (active.matchId != snapshot.matchId) return@launch
                val notif = buildNotification(
                    snapshot = active,
                    pulseOn = pulsePhase,
                    remainingFinalMin = computeRemainingFinalMinutes()
                )
                runCatching {
                    NotificationManagerCompat.from(this@LiveMatchDynamicBarService)
                        .notify(NOTIFICATION_ID, notif)
                }
            }
        }
    }

    private suspend fun ensureCrestsLoaded(homeUrl: String, awayUrl: String): Boolean = coroutineScope {
        val homeDef = async(Dispatchers.IO) {
            if (homeUrl.isNotBlank() && !crestBitmapCache.containsKey(homeUrl)) {
                fetchScaledCrestBitmap(homeUrl) != null
            } else {
                false
            }
        }
        val awayDef = async(Dispatchers.IO) {
            if (awayUrl.isNotBlank() && !crestBitmapCache.containsKey(awayUrl)) {
                fetchScaledCrestBitmap(awayUrl) != null
            } else {
                false
            }
        }
        val homeLoaded = homeDef.await()
        val awayLoaded = awayDef.await()
        homeLoaded || awayLoaded
    }

    private suspend fun fetchScaledCrestBitmap(logoUrl: String): Bitmap? = withContext(Dispatchers.IO) {
        val cleanUrl = logoUrl.trim()
        if (cleanUrl.isBlank()) return@withContext null
        crestBitmapCache[cleanUrl]?.let { return@withContext it }

        runCatching {
            val request = Request.Builder()
                .url(cleanUrl)
                .get()
                .build()
            TactiQNetworkClient.imageClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val bytes = response.body?.bytes() ?: return@use null
                if (bytes.isEmpty()) return@use null
                val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@use null
                val scaled = scaleBitmapToSquare(raw, CREST_SIZE_PX)
                if (scaled !== raw) {
                    raw.recycle()
                }
                if (crestBitmapCache.size > 40) {
                    crestBitmapCache.clear()
                }
                crestBitmapCache[cleanUrl] = scaled
                scaled
            }
        }.onFailure { err ->
            Log.d(TAG, "No se pudo descargar escudo $cleanUrl: ${err.message}")
        }.getOrNull()
    }

    private fun scaleBitmapToSquare(source: Bitmap, targetSizePx: Int): Bitmap {
        val output = Bitmap.createBitmap(targetSizePx, targetSizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val srcW = source.width.coerceAtLeast(1).toFloat()
        val srcH = source.height.coerceAtLeast(1).toFloat()
        val scale = minOf(targetSizePx / srcW, targetSizePx / srcH)
        val dstW = srcW * scale
        val dstH = srcH * scale
        val left = (targetSizePx - dstW) / 2f
        val top = (targetSizePx - dstH) / 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(source, null, RectF(left, top, left + dstW, top + dstH), paint)
        return output
    }

    private fun startLivePollingLoop(matchId: String) {
        pollJob?.cancel()
        pollJob = serviceScope.launch {
            while (isActive) {
                val snap = currentSnapshot ?: break
                if (snap.matchId != matchId) break

                // Verificar auto-cierre 3 minutos después de marcar Final
                val finalAt = finalDetectedAtMs
                if (finalAt != null && (System.currentTimeMillis() - finalAt) >= AUTO_CLOSE_AFTER_FINAL_MS) {
                    _pinnedMatchIdFlow.value = null
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    break
                }

                // Consultar summary?event={eventId} (sin caché)
                val fresh = runCatching {
                    val isAmerican = snap.sport == SportMode.AMERICAN_FOOTBALL ||
                        snap.leagueSlug in SupportedLeagues.AMERICAN_SLUGS
                    if (isAmerican) {
                        americanRepo.fetchMatchDetail(
                            leagueSlug = snap.leagueSlug.ifBlank { "nfl" },
                            eventId = snap.matchId,
                            forceRefresh = true
                        )
                    } else {
                        footballRepo.fetchMatchDetail(
                            leagueSlug = snap.leagueSlug.ifBlank { "all" },
                            eventId = snap.matchId,
                            forceRefresh = true
                        )
                    }
                }.onFailure { err ->
                    Log.w(TAG, "Error consultando summary?event=${snap.matchId}: ${err.message}")
                }.getOrNull()

                pulsePhase = !pulsePhase

                if (fresh != null) {
                    val prevHome = snap.homeScore
                    val prevAway = snap.awayScore
                    val newHome = fresh.homeTeam.score ?: prevHome
                    val newAway = fresh.awayTeam.score ?: prevAway
                    val scoreIncreased = (newHome > prevHome || newAway > prevAway) &&
                        (fresh.status == MatchStatus.LIVE || (snap.status == MatchStatus.LIVE && fresh.status == MatchStatus.POST))

                    val updatedGoalText = extractLatestGoalText(fresh).ifBlank { snap.lastGoalText }
                    val updated = snap.copy(
                        leagueSlug = fresh.leagueSlug.ifBlank { snap.leagueSlug },
                        leagueName = fresh.leagueName.ifBlank { snap.leagueName },
                        status = fresh.status,
                        statusDetail = fresh.statusDetail.ifBlank { snap.statusDetail },
                        clockDisplay = fresh.clockDisplay.ifBlank { snap.clockDisplay },
                        homeName = fresh.homeTeam.shortName.ifBlank { snap.homeName },
                        awayName = fresh.awayTeam.shortName.ifBlank { snap.awayName },
                        homeAbbr = fresh.homeTeam.abbreviation.ifBlank { snap.homeAbbr },
                        awayAbbr = fresh.awayTeam.abbreviation.ifBlank { snap.awayAbbr },
                        homeLogoUrl = fresh.homeTeam.logoUrl.ifBlank { snap.homeLogoUrl },
                        awayLogoUrl = fresh.awayTeam.logoUrl.ifBlank { snap.awayLogoUrl },
                        homeScore = newHome,
                        awayScore = newAway,
                        localTimeDisplay = fresh.localTimeDisplay.ifBlank { snap.localTimeDisplay },
                        venue = fresh.venue.ifBlank { snap.venue },
                        lastGoalText = updatedGoalText
                    )
                    currentSnapshot = updated

                    if (updated.status == MatchStatus.POST && finalDetectedAtMs == null) {
                        finalDetectedAtMs = System.currentTimeMillis()
                    }

                    if (scoreIncreased) {
                        triggerBriefGoalVibration()
                    }

                    // Mantener sincronizado también el Widget de inicio cuando cambia el marcador o estado
                    if (scoreIncreased || updated.status != snap.status) {
                        runCatching {
                            val widgetSnap = TactiQWidgetSnapshot.fromMatch(
                                match = fresh,
                                isFavoriteTeam = updated.isAutoFavorite,
                                nowTimeText = TactiQWidgetStore.nowClock()
                            )
                            TactiQWidgetStore.save(applicationContext, widgetSnap)
                            TactiQGlanceWidget().updateAll(applicationContext)
                        }
                    }
                }

                val latestSnap = currentSnapshot ?: break
                ensureCrestsLoaded(latestSnap.homeLogoUrl, latestSnap.awayLogoUrl)
                val notif = buildNotification(
                    snapshot = latestSnap,
                    pulseOn = pulsePhase,
                    remainingFinalMin = computeRemainingFinalMinutes()
                )
                runCatching {
                    NotificationManagerCompat.from(this@LiveMatchDynamicBarService)
                        .notify(NOTIFICATION_ID, notif)
                }

                delay(POLL_INTERVAL_MS)
            }
        }
    }

    private fun computeRemainingFinalMinutes(): Int? {
        val finalAt = finalDetectedAtMs ?: return null
        val leftMs = (AUTO_CLOSE_AFTER_FINAL_MS - (System.currentTimeMillis() - finalAt)).coerceAtLeast(0L)
        return ((leftMs + 59_999L) / 60_000L).toInt().coerceIn(1, 3)
    }

    private fun triggerBriefGoalVibration() {
        runCatching {
            val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vibrator?.hasVibrator() == true) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(
                        VibrationEffect.createOneShot(180L, VibrationEffect.DEFAULT_AMPLITUDE)
                    )
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(180L)
                }
            }
        }
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            runCatching { manager.deleteNotificationChannel(LEGACY_CHANNEL_ID) }
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Muestra el marcador fijo en vivo de TactiQ AI de forma silenciosa en la barra y pantalla de bloqueo."
                setSound(null, null)
                enableVibration(false)
                enableLights(false)
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(
        snapshot: DynamicBarSnapshot,
        pulseOn: Boolean,
        remainingFinalMin: Int?
    ): Notification {
        val openIntent = MatchDeepLink.createOpenMatchIntent(
            context = this,
            matchId = snapshot.matchId,
            leagueSlug = snapshot.leagueSlug,
            sport = snapshot.sport,
            homeName = snapshot.homeName,
            awayName = snapshot.awayName,
            leagueName = snapshot.leagueName
        )
        val openPendingIntent = PendingIntent.getActivity(
            this,
            NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val closeIntent = Intent(this, LiveMatchDynamicBarService::class.java).apply {
            action = ACTION_CLOSE
        }
        val closePendingIntent = PendingIntent.getService(
            this,
            NOTIFICATION_ID + 1,
            closeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val (badgeText, badgeBgRes, badgeColor) = when (snapshot.status) {
            MatchStatus.LIVE -> {
                val dot = if (pulseOn) "🔴" else "●"
                val clock = snapshot.clockDisplay.ifBlank {
                    snapshot.statusDetail.ifBlank { "VIVO" }
                }
                Triple("$dot $clock", R.drawable.bg_live_bar_badge_live, 0xFFFF6B81.toInt())
            }
            MatchStatus.POST -> {
                Triple("🏁 FINAL", R.drawable.bg_live_bar_badge_post, 0xFF00E676.toInt())
            }
            MatchStatus.PRE -> {
                val time = snapshot.localTimeDisplay.ifBlank { "PRÓX" }
                Triple("⏱ $time", R.drawable.bg_live_bar_badge_pre, 0xFF00B0FF.toInt())
            }
        }

        val scoreDisplay = if (snapshot.status == MatchStatus.PRE) {
            snapshot.localTimeDisplay.ifBlank { "VS" }
        } else {
            "${snapshot.homeScore} - ${snapshot.awayScore}"
        }

        val footerText = when {
            snapshot.status == MatchStatus.POST -> {
                val mins = remainingFinalMin ?: 3
                val goalPrefix = snapshot.lastGoalText.takeIf { it.isNotBlank() }?.let { "$it · " }.orEmpty()
                "${goalPrefix}Final · Auto-cierre en ${mins}m"
            }
            snapshot.lastGoalText.isNotBlank() -> snapshot.lastGoalText
            snapshot.status == MatchStatus.PRE -> {
                val venueSuffix = snapshot.venue.takeIf { it.isNotBlank() }?.let { " · 🏟️ $it" }.orEmpty()
                "Inicio ${snapshot.localTimeDisplay.ifBlank { "próximo" }}$venueSuffix"
            }
            else -> "TactiQ AI · ${snapshot.statusDetail.ifBlank { "Actualizando cada 12s" }}"
        }

        val homeCrest = snapshot.homeLogoUrl.takeIf { it.isNotBlank() }?.let { crestBitmapCache[it] }
        val awayCrest = snapshot.awayLogoUrl.takeIf { it.isNotBlank() }?.let { crestBitmapCache[it] }

        val compactViews = RemoteViews(packageName, R.layout.notification_live_bar_compact).apply {
            setTextViewText(R.id.live_bar_status_badge, badgeText)
            setTextColor(R.id.live_bar_status_badge, badgeColor)
            setInt(R.id.live_bar_status_badge, "setBackgroundResource", badgeBgRes)
            setTextViewText(R.id.live_bar_home_name, snapshot.homeName)
            if (homeCrest != null) {
                setImageViewBitmap(R.id.live_bar_home_crest, homeCrest)
                setViewVisibility(R.id.live_bar_home_crest, View.VISIBLE)
            } else {
                setViewVisibility(R.id.live_bar_home_crest, View.GONE)
            }
            setTextViewText(R.id.live_bar_score_text, scoreDisplay)
            setTextColor(
                R.id.live_bar_score_text,
                if (snapshot.status == MatchStatus.PRE) 0xFF00B0FF.toInt() else 0xFF00E676.toInt()
            )
            if (awayCrest != null) {
                setImageViewBitmap(R.id.live_bar_away_crest, awayCrest)
                setViewVisibility(R.id.live_bar_away_crest, View.VISIBLE)
            } else {
                setViewVisibility(R.id.live_bar_away_crest, View.GONE)
            }
            setTextViewText(R.id.live_bar_away_name, snapshot.awayName)
            setOnClickPendingIntent(R.id.live_bar_close_btn, closePendingIntent)
        }

        val expandedViews = RemoteViews(packageName, R.layout.notification_live_bar_expanded).apply {
            setTextViewText(R.id.live_bar_exp_status_badge, badgeText)
            setTextColor(R.id.live_bar_exp_status_badge, badgeColor)
            setInt(R.id.live_bar_exp_status_badge, "setBackgroundResource", badgeBgRes)
            val leagueLabel = if (snapshot.isAutoFavorite) {
                "⭐ ${snapshot.leagueName}"
            } else {
                snapshot.leagueName
            }
            setTextViewText(R.id.live_bar_exp_league, leagueLabel)
            if (homeCrest != null) {
                setImageViewBitmap(R.id.live_bar_exp_home_crest, homeCrest)
                setViewVisibility(R.id.live_bar_exp_home_crest, View.VISIBLE)
            } else {
                setViewVisibility(R.id.live_bar_exp_home_crest, View.GONE)
            }
            setTextViewText(R.id.live_bar_exp_home_abbr, snapshot.homeAbbr)
            setTextViewText(R.id.live_bar_exp_home_name, snapshot.homeName)
            setTextViewText(R.id.live_bar_exp_score, scoreDisplay)
            setTextColor(
                R.id.live_bar_exp_score,
                if (snapshot.status == MatchStatus.LIVE) 0xFF00E676.toInt() else 0xFFFFFFFF.toInt()
            )
            if (awayCrest != null) {
                setImageViewBitmap(R.id.live_bar_exp_away_crest, awayCrest)
                setViewVisibility(R.id.live_bar_exp_away_crest, View.VISIBLE)
            } else {
                setViewVisibility(R.id.live_bar_exp_away_crest, View.GONE)
            }
            setTextViewText(R.id.live_bar_exp_away_abbr, snapshot.awayAbbr)
            setTextViewText(R.id.live_bar_exp_away_name, snapshot.awayName)
            setTextViewText(R.id.live_bar_exp_footer, footerText)
            setTextColor(
                R.id.live_bar_exp_footer,
                if (snapshot.lastGoalText.isNotBlank()) 0xFF00E676.toInt() else 0xFF00B0FF.toInt()
            )
            setOnClickPendingIntent(R.id.live_bar_exp_close_btn, closePendingIntent)
        }

        val fallbackTitle = "${snapshot.homeName} $scoreDisplay ${snapshot.awayName}"
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_tactiq_ball)
            .setContentTitle(fallbackTitle)
            .setContentText("$badgeText · $footerText")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCustomContentView(compactViews)
            .setCustomBigContentView(expandedViews)
            .setContentIntent(openPendingIntent)
            .setColor(0xFF0B0F14.toInt())
            .setColorized(true)
            .build()
    }

    private fun parseSnapshotFromIntent(intent: Intent): DynamicBarSnapshot? {
        val matchId = intent.getStringExtra(EXTRA_MATCH_ID).orEmpty()
        if (matchId.isBlank()) return null
        val sport = runCatching {
            SportMode.valueOf(intent.getStringExtra(EXTRA_SPORT).orEmpty())
        }.getOrDefault(SportMode.SOCCER)
        val status = runCatching {
            MatchStatus.valueOf(intent.getStringExtra(EXTRA_STATUS).orEmpty())
        }.getOrDefault(MatchStatus.LIVE)

        return DynamicBarSnapshot(
            matchId = matchId,
            leagueSlug = intent.getStringExtra(EXTRA_LEAGUE_SLUG).orEmpty().ifBlank { "all" },
            leagueName = intent.getStringExtra(EXTRA_LEAGUE_NAME).orEmpty().ifBlank { "TactiQ AI" },
            sport = sport,
            status = status,
            statusDetail = intent.getStringExtra(EXTRA_STATUS_DETAIL).orEmpty(),
            clockDisplay = intent.getStringExtra(EXTRA_CLOCK).orEmpty(),
            homeName = intent.getStringExtra(EXTRA_HOME_NAME).orEmpty().ifBlank { "Local" },
            awayName = intent.getStringExtra(EXTRA_AWAY_NAME).orEmpty().ifBlank { "Visita" },
            homeAbbr = intent.getStringExtra(EXTRA_HOME_ABBR).orEmpty().ifBlank { "LOC" },
            awayAbbr = intent.getStringExtra(EXTRA_AWAY_ABBR).orEmpty().ifBlank { "VIS" },
            homeLogoUrl = intent.getStringExtra(EXTRA_HOME_LOGO_URL).orEmpty(),
            awayLogoUrl = intent.getStringExtra(EXTRA_AWAY_LOGO_URL).orEmpty(),
            homeScore = intent.getIntExtra(EXTRA_HOME_SCORE, 0),
            awayScore = intent.getIntExtra(EXTRA_AWAY_SCORE, 0),
            localTimeDisplay = intent.getStringExtra(EXTRA_LOCAL_TIME).orEmpty(),
            venue = intent.getStringExtra(EXTRA_VENUE).orEmpty(),
            lastGoalText = intent.getStringExtra(EXTRA_LAST_GOAL).orEmpty(),
            isAutoFavorite = intent.getBooleanExtra(EXTRA_IS_AUTO_FAV, false)
        )
    }

    override fun onDestroy() {
        _pinnedMatchIdFlow.value = null
        pollJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
