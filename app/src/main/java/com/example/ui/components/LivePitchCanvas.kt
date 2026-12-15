package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.EventKind
import com.example.data.FeaturedPlayerSummary
import com.example.data.FootballMatch
import com.example.data.LineupPlayer
import com.example.data.MatchEvent
import com.example.data.MatchStatus
import com.example.data.PlayByPlayTranslator
import com.example.data.TeamLineup
import com.example.data.unifiedPossessionPct
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.LiveCrimson
import com.example.ui.theme.PitchLineWhite
import com.example.ui.theme.PitchObsidian
import com.example.ui.theme.PitchTurfDark
import com.example.ui.theme.PitchTurfLight
import com.example.ui.theme.TacticalCyan
import com.example.ui.theme.TurfEmerald
import com.example.ui.theme.TurfEmeraldContainer
import com.example.ui.theme.cyberPitchBorderBrush
import com.example.viewmodel.LiveTacticalUiState
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private data class HorizontalPitchNode(
    val player: LineupPlayer,
    val isHome: Boolean,
    val baseX: Float, // Strictly in 0f..0.405f for Home, 0.595f..1f for Away
    val baseY: Float, // 0f..1f across pitch height
    val isGoalkeeper: Boolean,
    val accent: Color,
    val goals: Int,
    val yellowCards: Int,
    val redCards: Int,
    val isEventInvolved: Boolean,
    val liveRatingText: String,
    val liveRatingValue: Double?,
    val shotsOnTarget: Int,
    val minutesPlayed: Int
)

@Composable
fun LiveGraphicalPitchScreen(
    match: FootballMatch,
    selectedEventIndex: Int,
    onSelectEventIndex: (Int) -> Unit,
    isLiveRefreshing: Boolean = false,
    lastUpdatedText: String = "",
    tacticalState: LiveTacticalUiState = LiveTacticalUiState.Idle,
    onRequestLiveTacticalReading: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val events = match.events
    val activeEvent = events.getOrNull(selectedEventIndex)
    val previousEvent = events.getOrNull(selectedEventIndex + 1)
    val textMeasurer = rememberTextMeasurer()
    val keyEventLabelStyle = MaterialTheme.typography.labelSmall.copy(
        fontWeight = FontWeight.ExtraBold,
        fontSize = 8.5.sp,
        lineHeight = 10.sp
    )

    var showRecentPlaysPanel by remember(match.id) { mutableStateOf(false) }
    var selectedPlayerChip by remember(match.id) { mutableStateOf<HorizontalPitchNode?>(null) }
    val showFormations = match.status != MatchStatus.LIVE

    val (homePossPct, awayPossPct) = remember(match.stats) { match.unifiedPossessionPct() }
    val homePossession = homePossPct.toFloat()
    val awayPossession = awayPossPct.toFloat()
    val homeShots = match.stats.firstOrNull { it.key == "shotsOnTarget" }?.homeValue?.toInt() ?: 0
    val awayShots = match.stats.firstOrNull { it.key == "shotsOnTarget" }?.awayValue?.toInt() ?: 0
    val homeCorners = match.stats.firstOrNull { it.key == "wonCorners" }?.homeValue?.toInt() ?: 0
    val awayCorners = match.stats.firstOrNull { it.key == "wonCorners" }?.awayValue?.toInt() ?: 0

    val isLive = match.status == MatchStatus.LIVE
    val pauseState = remember(match.status, match.clockDisplay, match.statusDetail, events) {
        resolveLiveRadarPauseState(match, events)
    }
    val isPausedPhase = pauseState != LiveRadarPauseState.PLAYING
    val isHalftime = pauseState == LiveRadarPauseState.HALFTIME
    val isActiveLiveMotion = isLive && !isPausedPhase

    val infiniteTransition = rememberInfiniteTransition(label = "livePitchEffects")
    val rawPulseProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulseProgress"
    )
    val rawDashPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = -36f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "dashPhase"
    )
    val liveAttackCycle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(4200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "liveAttackCycle"
    )
    val rawBallSpinAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ballSpin"
    )

    val pulseProgress = if (isActiveLiveMotion) rawPulseProgress else 0f
    val dashPhase = if (isActiveLiveMotion) rawDashPhase else 0f
    val ballSpinAngle = if (isActiveLiveMotion) rawBallSpinAngle else 0f

    val isHomeAttacking = remember(activeEvent, homePossPct, awayPossPct) {
        when {
            activeEvent != null && activeEvent.teamId.isNotBlank() -> activeEvent.isHome
            else -> homePossPct >= awayPossPct
        }
    }

    val (baseTargetX, baseTargetY) = computePitchCoordinates(activeEvent, homePossession)
    val (originX, originY) = computeBuildUpOrigin(activeEvent, previousEvent, homePossession)

    // When match is LIVE and active (not paused at HT / Extra Time end / Shootout), smoothly glide the ball.
    // During Halftime, Extra Time break, or Penalty Shootout pause, hold the ball cleanly without trajectory motion.
    val pausedBallCoords = remember(pauseState) {
        when (pauseState) {
            LiveRadarPauseState.PENALTY_SHOOTOUT -> 0.885f to 0.50f
            else -> 0.50f to 0.50f
        }
    }
    val liveDynamicTarget = remember(isActiveLiveMotion, isPausedPhase, pausedBallCoords, selectedEventIndex, activeEvent, isHomeAttacking, liveAttackCycle, baseTargetX, baseTargetY) {
        val isNeutralCardOrSub = activeEvent?.kind in setOf(
            EventKind.YELLOW_CARD,
            EventKind.RED_CARD,
            EventKind.SUBSTITUTION
        )
        if (isPausedPhase && selectedEventIndex == 0) {
            pausedBallCoords
        } else if (!isActiveLiveMotion || selectedEventIndex > 0 || isNeutralCardOrSub) {
            baseTargetX to baseTargetY
        } else {
            val surgeX = when (activeEvent?.kind) {
                EventKind.GOAL, EventKind.PENALTY_GOAL -> baseTargetX
                EventKind.SHOT -> {
                    val push = 0.06f * liveAttackCycle
                    if (isHomeAttacking) (baseTargetX + push).coerceAtMost(0.93f)
                    else (baseTargetX - push).coerceAtLeast(0.07f)
                }
                else -> {
                    val midAnchor = if (isHomeAttacking) 0.62f else 0.38f
                    val boxAnchor = if (isHomeAttacking) 0.87f else 0.13f
                    midAnchor + (boxAnchor - midAnchor) * liveAttackCycle
                }
            }
            val laneSweep = sin(liveAttackCycle * PI).toFloat() * 0.14f * if (isHomeAttacking) -1f else 1f
            val surgeY = (baseTargetY + laneSweep).coerceIn(0.22f, 0.78f)
            surgeX to surgeY
        }
    }

    val animatedBallX by animateFloatAsState(
        targetValue = liveDynamicTarget.first,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.74f),
        label = "ballX"
    )
    val animatedBallY by animateFloatAsState(
        targetValue = liveDynamicTarget.second,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.74f),
        label = "ballY"
    )
    val animatedOriginX by animateFloatAsState(
        targetValue = if (isPausedPhase && selectedEventIndex == 0) pausedBallCoords.first else originX,
        animationSpec = spring(stiffness = Spring.StiffnessLow, dampingRatio = 0.8f),
        label = "originX"
    )
    val animatedOriginY by animateFloatAsState(
        targetValue = if (isPausedPhase && selectedEventIndex == 0) pausedBallCoords.second else originY,
        animationSpec = spring(stiffness = Spring.StiffnessLow, dampingRatio = 0.8f),
        label = "originY"
    )
    val animatedPossRatio by animateFloatAsState(
        targetValue = (homePossPct / 100f).coerceIn(0.22f, 0.78f),
        animationSpec = tween(550),
        label = "possRatio"
    )

    val homeFormationLabel = remember(match.homeLineup, match.homePlayers) {
        resolveHorizontalFormationText(match.homeLineup, match.homePlayers)
    }
    val awayFormationLabel = remember(match.awayLineup, match.awayPlayers) {
        resolveHorizontalFormationText(match.awayLineup, match.awayPlayers)
    }

    val playerNodes = remember(
        match.homeLineup,
        match.awayLineup,
        match.homePlayers,
        match.awayPlayers,
        match.status,
        match.currentMinute,
        events,
        activeEvent
    ) {
        val homeNodes = buildHorizontalTeamNodes(
            lineup = match.homeLineup,
            rosterPlayers = match.homePlayers,
            isHome = true,
            accent = TurfEmerald,
            events = events.filter { it.isHome || it.teamId == match.homeTeam.id },
            activeEvent = activeEvent,
            matchStatus = match.status,
            matchCurrentMinute = match.currentMinute
        )
        val awayNodes = buildHorizontalTeamNodes(
            lineup = match.awayLineup,
            rosterPlayers = match.awayPlayers,
            isHome = false,
            accent = TacticalCyan,
            events = events.filter { !it.isHome || it.teamId == match.awayTeam.id },
            activeEvent = activeEvent,
            matchStatus = match.status,
            matchCurrentMinute = match.currentMinute
        )
        homeNodes + awayNodes
    }

    val ballCarrierNode = remember(playerNodes, activeEvent, isHomeAttacking, match) {
        resolveBallCarrierNode(
            playerNodes = playerNodes,
            activeEvent = activeEvent,
            isHomeAttacking = isHomeAttacking,
            match = match
        )
    }

    val effectivePauseForBanner = if (selectedEventIndex == 0) pauseState else LiveRadarPauseState.PLAYING
    val actionAccent = when (effectivePauseForBanner) {
        LiveRadarPauseState.HALFTIME, LiveRadarPauseState.EXTRA_TIME_END -> AmberGold
        LiveRadarPauseState.PENALTY_SHOOTOUT -> TurfEmerald
        LiveRadarPauseState.PLAYING -> resolveEventColor(activeEvent)
    }
    val actionTitleBadge = resolveActionBadge(activeEvent, match, pauseState = effectivePauseForBanner)
    val isEventDangerous = !isPausedPhase && activeEvent != null && (
        activeEvent.kind in setOf(
            EventKind.GOAL,
            EventKind.PENALTY_GOAL,
            EventKind.SHOT,
            EventKind.CORNER
        ) || PlayByPlayTranslator.isSoccerDangerousAttack(activeEvent.detailText)
    )
    val isDangerousAction = !isPausedPhase && (
        isEventDangerous ||
            (isActiveLiveMotion && ((isHomeAttacking && animatedBallX >= 0.64f) || (!isHomeAttacking && animatedBallX <= 0.36f)))
        )

    val panelBorder = when {
        pauseState == LiveRadarPauseState.PENALTY_SHOOTOUT -> BorderStroke(1.dp, TurfEmerald.copy(alpha = 0.72f))
        isPausedPhase -> BorderStroke(1.dp, AmberGold.copy(alpha = 0.65f))
        isLive -> BorderStroke(1.dp, cyberPitchBorderBrush(0.75f))
        else -> BorderStroke(1.dp, cyberPitchBorderBrush(0.55f))
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("live_graphical_pitch_panel"),
        shape = MaterialTheme.shapes.large,
        color = CarbonSurface,
        border = panelBorder,
        tonalElevation = 4.dp
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Header Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    if (isPausedPhase) {
                        val pausedBadgeAccent = if (pauseState == LiveRadarPauseState.PENALTY_SHOOTOUT) TurfEmerald else AmberGold
                        val pausedBadgeText = when (pauseState) {
                            LiveRadarPauseState.PENALTY_SHOOTOUT -> "🎯 Tanda de Penales"
                            LiveRadarPauseState.EXTRA_TIME_END -> "⏸️ Fin Tiempo Extra"
                            LiveRadarPauseState.HALFTIME -> "⏸️ Medio Tiempo"
                            LiveRadarPauseState.PLAYING -> "RADAR EN VIVO"
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = pausedBadgeAccent.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, pausedBadgeAccent.copy(alpha = 0.72f)),
                            modifier = Modifier.testTag("pitch_halftime_badge")
                        ) {
                            Text(
                                text = pausedBadgeText,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                                color = pausedBadgeAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                            )
                        }
                    } else {
                        val badgeColor = when (match.status) {
                            MatchStatus.LIVE -> LiveCrimson
                            MatchStatus.POST -> TurfEmerald
                            MatchStatus.PRE -> TacticalCyan
                        }
                        Box(contentAlignment = Alignment.Center) {
                            if (isActiveLiveMotion) {
                                Box(
                                    modifier = Modifier
                                        .size((10 + 8 * pulseProgress).dp)
                                        .clip(CircleShape)
                                        .background(LiveCrimson.copy(alpha = (1f - pulseProgress) * 0.48f))
                                )
                            }
                            Icon(
                                imageVector = Icons.Default.FiberManualRecord,
                                contentDescription = null,
                                tint = badgeColor,
                                modifier = Modifier.size(10.dp)
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = when (match.status) {
                                MatchStatus.LIVE -> "RADAR EN VIVO"
                                MatchStatus.POST -> "RADAR • FINAL"
                                MatchStatus.PRE -> "RADAR • PREVIA"
                            },
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isLive) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isLiveRefreshing) TurfEmeraldContainer else PitchObsidian,
                            border = BorderStroke(
                                1.dp,
                                if (isLiveRefreshing) TurfEmerald else TurfEmerald.copy(alpha = 0.55f)
                            ),
                            modifier = Modifier.testTag("pitch_auto_refresh_badge")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Sync,
                                    contentDescription = "Auto-actualización cada 20 segundos",
                                    tint = if (isLiveRefreshing) TurfEmerald else TacticalCyan,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (isLiveRefreshing) "Sync..." else "Auto 20s",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (isLiveRefreshing) TurfEmerald else TacticalCyan
                                )
                            }
                        }
                    }

                    if (events.isNotEmpty() || isLive) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (showRecentPlaysPanel) TurfEmerald.copy(alpha = 0.20f) else CarbonElevated,
                            border = BorderStroke(
                                0.85.dp,
                                if (showRecentPlaysPanel) TurfEmerald.copy(alpha = 0.70f) else BorderSubtle
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { showRecentPlaysPanel = !showRecentPlaysPanel }
                                .testTag("pitch_autoplay_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (showRecentPlaysPanel) Icons.Default.KeyboardArrowUp else Icons.Default.PlayArrow,
                                    contentDescription = if (showRecentPlaysPanel) "Ocultar últimas 5 jugadas" else "Mostrar últimas 5 jugadas",
                                    tint = if (showRecentPlaysPanel) TurfEmerald else TacticalCyan,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(3.dp))
                                Text(
                                    text = "Jugadas",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (showRecentPlaysPanel) TurfEmerald else TacticalCyan
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Side Direction, Formation & Possession Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TeamCrest(
                        logoUrl = match.homeTeam.logoUrl,
                        abbreviation = match.homeTeam.abbreviation,
                        size = 18.dp,
                        accentColor = TurfEmerald
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "${match.homeTeam.abbreviation} $homeFormationLabel • $homePossPct%",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = TurfEmerald
                    )
                }
                Text(
                    text = when {
                        pauseState == LiveRadarPauseState.PENALTY_SHOOTOUT -> "🎯 Penales"
                        pauseState == LiveRadarPauseState.EXTRA_TIME_END -> "⏸️ Fin T.E."
                        isHalftime -> "⏸️ Descanso"
                        isHomeAttacking -> "▶ Ataque"
                        else -> "Ataque ◀"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = when {
                        pauseState == LiveRadarPauseState.PENALTY_SHOOTOUT -> TurfEmerald
                        isPausedPhase -> AmberGold
                        isHomeAttacking -> TurfEmerald
                        else -> TacticalCyan
                    }
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "$awayPossPct% • $awayFormationLabel ${match.awayTeam.abbreviation}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = TacticalCyan
                    )
                    Spacer(Modifier.width(5.dp))
                    TeamCrest(
                        logoUrl = match.awayTeam.logoUrl,
                        abbreviation = match.awayTeam.abbreviation,
                        size = 18.dp,
                        accentColor = TacticalCyan
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            // High-Contrast Tactical Stadium Canvas + 24dp Player Circular Tokens Overlay
            val precomputedHeatBlobs = remember(events, homePossession) {
                events.asSequence()
                    .filter {
                        it.kind == EventKind.SHOT ||
                            it.kind == EventKind.GOAL ||
                            it.kind == EventKind.PENALTY_GOAL ||
                            it.kind == EventKind.CORNER
                    }
                    .take(8)
                    .map { ev ->
                        val (hx, hy) = computePitchCoordinates(ev, homePossession)
                        Triple(hx, hy, ev.isHome)
                    }
                    .toList()
            }
            val precomputedKeyPins = remember(events, homePossPct) {
                val allowedPitchKinds = setOf(
                    EventKind.GOAL,
                    EventKind.PENALTY_GOAL,
                    EventKind.OWN_GOAL,
                    EventKind.SHOT,
                    EventKind.CORNER,
                    EventKind.YELLOW_CARD,
                    EventKind.RED_CARD
                )
                val filteredPitchEvents = events
                    .filter { ev ->
                        ev.kind in allowedPitchKinds && !isGenericOrPeriodStatusEvent(ev)
                    }
                    .take(5)
                filteredPitchEvents.mapIndexed { idx, ev ->
                    val (ex, ey) = computePitchCoordinates(ev, homePossession)
                    val laneNudgeY = ((idx % 3) - 1) * 0.08f
                    val safeY = (ey + laneNudgeY).coerceIn(0.24f, 0.72f)
                    val minTxt = ev.minuteDisplay.ifBlank { "${ev.minuteValue}'" }
                    val kindIcon = when (ev.kind) {
                        EventKind.GOAL, EventKind.PENALTY_GOAL -> "⚽ "
                        EventKind.OWN_GOAL -> "🔴 "
                        EventKind.RED_CARD -> "🟥 "
                        EventKind.YELLOW_CARD -> "🟨 "
                        EventKind.SHOT -> "🎯 "
                        EventKind.CORNER -> "🚩 "
                        else -> ""
                    }
                    val shortPlayer = extractHorizontalShortSurname(ev.playerName, maxLength = 13).ifBlank {
                        when (ev.kind) {
                            EventKind.GOAL, EventKind.PENALTY_GOAL -> "Gol"
                            EventKind.OWN_GOAL -> "Autogol"
                            EventKind.RED_CARD -> "Roja"
                            EventKind.YELLOW_CARD -> "Amarilla"
                            EventKind.SHOT -> "Tiro"
                            EventKind.CORNER -> "Córner"
                            else -> ""
                        }
                    }
                    if (shortPlayer.isBlank()) null else PrecomputedPitchPin(
                        normX = ex.coerceIn(0.10f, 0.90f),
                        normY = safeY,
                        kind = ev.kind,
                        isHome = ev.isHome,
                        label = "$kindIcon$minTxt $shortPlayer"
                    )
                }.filterNotNull()
            }
            val reusableActivePath = remember { Path() }
            val reusableAimPath = remember { Path() }
            val reusableConePath = remember { Path() }
            val reusableChevronPath = remember { Path() }
            val activeDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(14f, 8f), 0f) }

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.42f)
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.25.dp, cyberPitchBorderBrush(0.65f), RoundedCornerShape(16.dp))
                    .background(PitchObsidian)
            ) {
                val widthPx = constraints.maxWidth.toFloat()
                val heightPx = constraints.maxHeight.toFloat()
                val padX = widthPx * 0.042f
                val padY = heightPx * 0.068f
                val fieldW = widthPx - padX * 2f
                val fieldH = heightPx - padY * 2f

                // Cached Static Pitch Layer (apron, floodlight brushes, grass stripes, pitch lines, heat blobs & event pills)
                Spacer(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithCache {
                            val w = size.width
                            val h = size.height
                            val cPadX = w * 0.042f
                            val cPadY = h * 0.068f
                            val cFieldW = w - cPadX * 2f
                            val cFieldH = h - cPadY * 2f
                            val leftFloodBrush = Brush.radialGradient(
                                colors = listOf(TurfEmerald.copy(alpha = 0.08f), Color.Transparent),
                                center = Offset(0f, 0f),
                                radius = (w * 0.45f).coerceAtLeast(1f)
                            )
                            val rightFloodBrush = Brush.radialGradient(
                                colors = listOf(TacticalCyan.copy(alpha = 0.08f), Color.Transparent),
                                center = Offset(w, 0f),
                                radius = (w * 0.45f).coerceAtLeast(1f)
                            )
                            val blobRadius = (cFieldH * 0.24f).coerceAtLeast(1f)
                            val cachedHeatDrawItems = precomputedHeatBlobs.map { (hx, hy, isHomeBlob) ->
                                val center = Offset(cPadX + cFieldW * hx, cPadY + cFieldH * hy)
                                val col = if (isHomeBlob) TurfEmerald else TacticalCyan
                                val brush = Brush.radialGradient(
                                    colors = listOf(col.copy(alpha = 0.20f), col.copy(alpha = 0.06f), Color.Transparent),
                                    center = center,
                                    radius = blobRadius
                                )
                                center to brush
                            }

                            // Non-overlapping vertical collision solver for event pins and #D90A0E14 pills
                            // Generous top/bottom safe bounds keep pills cleanly inside the turf away from top pills & bottom callout banner
                            val placedBoxes = mutableListOf<PillBox>()
                            val placedPinCenters = mutableListOf<Offset>()
                            val safeMinY = cPadY + (cFieldH * 0.17f).coerceAtLeast(36f)
                            val safeMaxYBase = cPadY + cFieldH - (cFieldH * 0.21f).coerceAtLeast(48f)
                            val safePinMinY = (safeMinY + 6f).coerceAtMost(safeMaxYBase - 20f)
                            val safePinMaxY = (safeMaxYBase - 20f).coerceAtLeast(safePinMinY)
                            val eventPillBg = Color(0xD90A0E14)
                            val cachedPins = precomputedKeyPins.map { pin ->
                                val pinX = (cPadX + cFieldW * pin.normX).coerceIn(cPadX + 16f, cPadX + cFieldW - 16f)
                                var pinY = (cPadY + cFieldH * pin.normY).coerceIn(safePinMinY, safePinMaxY)
                                // Separate nearby pin markers vertically so icons never stack directly on top of each other
                                for (step in 1..6) {
                                    val pinCollides = placedPinCenters.any { prev ->
                                        abs(prev.x - pinX) < 18f && abs(prev.y - pinY) < 16f
                                    }
                                    if (!pinCollides) break
                                    val dir = if (step % 2 == 1) 1f else -1f
                                    pinY = (pinY + dir * (14f * ((step + 1) / 2))).coerceIn(safePinMinY, safePinMaxY)
                                }
                                val pinPos = Offset(pinX, pinY)
                                placedPinCenters += pinPos

                                val pinColor = when (pin.kind) {
                                    EventKind.OWN_GOAL, EventKind.RED_CARD -> LiveCrimson
                                    EventKind.YELLOW_CARD -> AmberGold
                                    else -> if (pin.isHome) TurfEmerald else TacticalCyan
                                }
                                val measured = textMeasurer.measure(
                                    text = pin.label,
                                    style = keyEventLabelStyle.copy(color = Color.White)
                                )
                                val padH = 7f
                                val padV = 3f
                                val pillW = measured.size.width + padH * 2f
                                val pillH = measured.size.height + padV * 2f
                                val pillX = (pinPos.x - pillW / 2f).coerceIn(cPadX + 6f, (cPadX + cFieldW - pillW - 6f).coerceAtLeast(cPadX + 6f))
                                val maxY = (safeMaxYBase - pillH).coerceAtLeast(safeMinY)

                                val verticalGap = 6f
                                val stepY = pillH + verticalGap
                                val baseBelowY = (pinPos.y + 10f).coerceIn(safeMinY, maxY)
                                val baseAboveY = (pinPos.y - pillH - 10f).coerceIn(safeMinY, maxY)

                                val candidateYs = buildList {
                                    add(baseAboveY)
                                    add(baseBelowY)
                                    for (k in 1..6) {
                                        add((baseAboveY - k * stepY).coerceIn(safeMinY, maxY))
                                        add((baseBelowY + k * stepY).coerceIn(safeMinY, maxY))
                                    }
                                }.distinct()

                                fun overlaps(y: Float): Boolean {
                                    val l = pillX - 4f
                                    val r = pillX + pillW + 4f
                                    val t = y - 3f
                                    val b = y + pillH + 3f
                                    return placedBoxes.any { box ->
                                        l < box.right && r > box.left && t < box.bottom && b > box.top
                                    }
                                }

                                val chosenY = (candidateYs.firstOrNull { !overlaps(it) } ?: candidateYs.minByOrNull { y ->
                                    placedBoxes.count { box ->
                                        (pillX - 4f) < box.right && (pillX + pillW + 4f) > box.left &&
                                            (y - 3f) < box.bottom && (y + pillH + 3f) > box.top
                                    }
                                } ?: baseAboveY).coerceIn(safeMinY, maxY)

                                placedBoxes += PillBox(pillX, chosenY, pillX + pillW, chosenY + pillH)
                                CachedPitchPinLayout(
                                    pinPos = pinPos,
                                    kind = pin.kind,
                                    pinColor = pinColor,
                                    measured = measured,
                                    pillTopLeft = Offset(pillX, chosenY),
                                    pillSize = Size(pillW, pillH)
                                )
                            }
                            val stripeW = cFieldW / 10f
                            val pillBorderStroke = Stroke(width = 1.15f)
                            val pillCorner = CornerRadius(7f, 7f)

                            onDrawBehind {
                                drawRect(color = Color(0xFF06110E), topLeft = Offset.Zero, size = size)
                                drawCircle(brush = leftFloodBrush, radius = w * 0.45f, center = Offset(0f, 0f))
                                drawCircle(brush = rightFloodBrush, radius = w * 0.45f, center = Offset(w, 0f))

                                for (i in 0 until 10) {
                                    drawRect(
                                        color = if (i % 2 == 0) PitchTurfDark else PitchTurfLight,
                                        topLeft = Offset(cPadX + i * stripeW, cPadY),
                                        size = Size(stripeW + 1f, cFieldH)
                                    )
                                }

                                cachedHeatDrawItems.forEach { (center, brush) ->
                                    drawCircle(brush = brush, radius = blobRadius, center = center)
                                }

                                drawPitchMarkings(cPadX, cPadY, cFieldW, cFieldH)

                                cachedPins.forEach { cp ->
                                    // Subtle connector line when vertical anti-overlap shifts the pill away from the pin
                                    val pillCenterX = cp.pillTopLeft.x + cp.pillSize.width / 2f
                                    val pillAnchorY = if (cp.pillTopLeft.y >= cp.pinPos.y) {
                                        cp.pillTopLeft.y
                                    } else {
                                        cp.pillTopLeft.y + cp.pillSize.height
                                    }
                                    if (abs(pillAnchorY - cp.pinPos.y) > 12f) {
                                        drawLine(
                                            color = cp.pinColor.copy(alpha = 0.45f),
                                            start = cp.pinPos,
                                            end = Offset(pillCenterX, pillAnchorY),
                                            strokeWidth = 1.1f
                                        )
                                    }

                                    when (cp.kind) {
                                        EventKind.YELLOW_CARD, EventKind.RED_CARD -> {
                                            drawRoundRect(
                                                color = PitchObsidian,
                                                topLeft = Offset(cp.pinPos.x - 5.2f, cp.pinPos.y - 7.2f),
                                                size = Size(10.4f, 14.4f),
                                                cornerRadius = CornerRadius(2.5f, 2.5f)
                                            )
                                            drawRoundRect(
                                                color = cp.pinColor,
                                                topLeft = Offset(cp.pinPos.x - 4f, cp.pinPos.y - 6f),
                                                size = Size(8f, 12f),
                                                cornerRadius = CornerRadius(2f, 2f)
                                            )
                                        }
                                        EventKind.GOAL, EventKind.PENALTY_GOAL -> {
                                            drawCircle(color = cp.pinColor.copy(alpha = 0.38f), radius = 11f, center = cp.pinPos)
                                            drawCircle(color = PitchObsidian, radius = 6.5f, center = cp.pinPos)
                                            drawCircle(color = cp.pinColor, radius = 5f, center = cp.pinPos)
                                        }
                                        else -> {
                                            drawCircle(color = cp.pinColor.copy(alpha = 0.28f), radius = 8f, center = cp.pinPos)
                                            drawCircle(color = cp.pinColor, radius = 4.2f, center = cp.pinPos)
                                        }
                                    }
                                    drawRoundRect(
                                        color = eventPillBg,
                                        topLeft = cp.pillTopLeft,
                                        size = cp.pillSize,
                                        cornerRadius = pillCorner
                                    )
                                    drawRoundRect(
                                        color = cp.pinColor.copy(alpha = 0.65f),
                                        topLeft = cp.pillTopLeft,
                                        size = cp.pillSize,
                                        cornerRadius = pillCorner,
                                        style = pillBorderStroke
                                    )
                                    drawText(
                                        textLayoutResult = cp.measured,
                                        topLeft = Offset(cp.pillTopLeft.x + 7f, cp.pillTopLeft.y + 3f)
                                    )
                                }
                            }
                        }
                )

                // Lightweight Animated Foreground Canvas (possession sweep, danger pulse, attack arrows, active trajectory & ball)
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val cPadX = w * 0.042f
                    val cPadY = h * 0.068f
                    val cFieldW = w - cPadX * 2f
                    val cFieldH = h - cPadY * 2f

                    val activeOffset = Offset(
                        x = cPadX + cFieldW * animatedBallX,
                        y = cPadY + cFieldH * animatedBallY
                    )
                    val originOffset = Offset(
                        x = cPadX + cFieldW * animatedOriginX,
                        y = cPadY + cFieldH * animatedOriginY
                    )

                    drawDynamicAttackOverlay(
                        padX = cPadX,
                        padY = cPadY,
                        fieldW = cFieldW,
                        fieldH = cFieldH,
                        animatedPossRatio = animatedPossRatio,
                        ballPos = activeOffset,
                        isHomeAttacking = isHomeAttacking,
                        pulseProgress = pulseProgress,
                        isLive = isActiveLiveMotion || (!isPausedPhase && events.isNotEmpty())
                    )

                    if (isDangerousAction) {
                        val pulseAccent = when (activeEvent?.kind) {
                            EventKind.GOAL, EventKind.PENALTY_GOAL -> if (isHomeAttacking) TurfEmerald else TacticalCyan
                            EventKind.OWN_GOAL -> LiveCrimson
                            else -> if (isHomeAttacking) TurfEmerald else TacticalCyan
                        }
                        drawDangerZoneNeonPulse(
                            padX = cPadX,
                            padY = cPadY,
                            fieldW = cFieldW,
                            fieldH = cFieldH,
                            isHomeAttackingRight = isHomeAttacking,
                            accent = pulseAccent,
                            pulseProgress = pulseProgress,
                            isGoalBurst = activeEvent?.kind == EventKind.GOAL || activeEvent?.kind == EventKind.PENALTY_GOAL
                        )
                    }

                    if (!isPausedPhase) {
                        drawAttackFlowArrows(
                            padX = cPadX,
                            padY = cPadY,
                            fieldW = cFieldW,
                            fieldH = cFieldH,
                            isHomeAttacking = isHomeAttacking,
                            ballY = animatedBallY,
                            pulseProgress = pulseProgress,
                            isLive = isActiveLiveMotion || activeEvent != null,
                            reusablePath = reusableChevronPath
                        )
                    }

                    drawActiveEventOverlay(
                        activeEvent = if (isPausedPhase && selectedEventIndex == 0) null else activeEvent,
                        originOffset = originOffset,
                        activeOffset = activeOffset,
                        padX = cPadX,
                        padY = cPadY,
                        fieldW = cFieldW,
                        fieldH = cFieldH,
                        actionAccent = actionAccent,
                        pulseProgress = pulseProgress,
                        dashPhase = dashPhase,
                        ballSpinAngle = ballSpinAngle,
                        isLive = isActiveLiveMotion,
                        isHomeAttacking = isHomeAttacking,
                        isDangerousAction = isDangerousAction,
                        reusableCurvePath = reusableActivePath,
                        reusableAimPath = reusableAimPath,
                        reusableConePath = reusableConePath,
                        staticDashEffect = activeDashEffect
                    )
                }

                // 9. Player chips overlay:
                // - 'Jugada en Vivo' (!showFormations): ONLY the active ball-carrier chip moving with the ball (paused at HT / ET break / Penalties)
                // - 'Formaciones' (showFormations): all 22 players positioned by formation in their own half
                val chipContainerWidth = 62.dp
                val chipContainerHeight = 40.dp

                if (showFormations) {
                    val ballShift = if (isPausedPhase) 0f else ((animatedBallX - 0.5f) * 0.04f).coerceIn(-0.025f, 0.025f)
                    playerNodes.forEach { node ->
                        val dynamicX = when {
                            node.isGoalkeeper -> node.baseX
                            node.isHome -> (node.baseX + ballShift).coerceIn(0.115f, 0.405f)
                            else -> (node.baseX + ballShift).coerceIn(0.595f, 0.885f)
                        }
                        val cx = (padX + fieldW * dynamicX).roundToInt()
                        val cy = (padY + fieldH * node.baseY).roundToInt()
                        val isChipSelected = selectedPlayerChip?.player?.name == node.player.name &&
                            selectedPlayerChip?.isHome == node.isHome
                        val isTeamAttacking = (isActiveLiveMotion || (!isPausedPhase && activeEvent != null)) &&
                            (node.isHome == isHomeAttacking)

                        Box(
                            modifier = Modifier
                                .offset {
                                    IntOffset(
                                        x = cx - (chipContainerWidth.roundToPx() / 2),
                                        y = cy - (12.dp.roundToPx())
                                    )
                                }
                                .width(chipContainerWidth)
                                .height(chipContainerHeight)
                                .clickable {
                                    selectedPlayerChip = if (isChipSelected) null else node
                                }
                                .testTag("pitch_player_chip_${node.isHome}_${node.player.jersey}"),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            VisorTacticalPlayerChip(
                                node = node,
                                isSelected = isChipSelected,
                                isHighlighted = isTeamAttacking && !node.isGoalkeeper
                            )
                        }
                    }
                } else if (!isPausedPhase || selectedEventIndex > 0) {
                    ballCarrierNode?.let { carrier ->
                        val carrierOffsetX = if (isHomeAttacking) -0.075f else 0.075f
                        val carrierX = (animatedBallX + carrierOffsetX).coerceIn(0.10f, 0.90f)
                        val carrierY = animatedBallY.coerceIn(0.20f, 0.80f)
                        val cx = (padX + fieldW * carrierX).roundToInt()
                        val cy = (padY + fieldH * carrierY).roundToInt()
                        val isChipSelected = selectedPlayerChip?.player?.name == carrier.player.name &&
                            selectedPlayerChip?.isHome == carrier.isHome

                        Box(
                            modifier = Modifier
                                .offset {
                                    IntOffset(
                                        x = cx - (chipContainerWidth.roundToPx() / 2),
                                        y = cy - (14.dp.roundToPx())
                                    )
                                }
                                .width(chipContainerWidth)
                                .height(chipContainerHeight)
                                .clickable {
                                    selectedPlayerChip = if (isChipSelected) null else carrier
                                }
                                .testTag("pitch_ball_carrier_chip"),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            VisorTacticalPlayerChip(
                                node = carrier,
                                isSelected = isChipSelected,
                                isHighlighted = true,
                                isCarrierFocus = isActiveLiveMotion,
                                pulseProgress = pulseProgress
                            )
                        }
                    }
                }

                // Top-Left Floating Live Score + Minute Pill (kept clear of top-right toggle button)
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(top = 5.dp, start = 6.dp)
                        .testTag("pitch_live_score_pill"),
                    shape = RoundedCornerShape(999.dp),
                    color = Color(0xD90A0E14),
                    border = BorderStroke(
                        1.dp,
                        when {
                            pauseState == LiveRadarPauseState.PENALTY_SHOOTOUT -> TurfEmerald.copy(alpha = 0.78f)
                            isPausedPhase -> AmberGold.copy(alpha = 0.72f)
                            isLive -> LiveCrimson.copy(alpha = 0.65f)
                            else -> BorderSubtle
                        }
                    )
                ) {
                    val scoreText = if (match.status == MatchStatus.PRE) {
                        "${match.homeTeam.abbreviation} vs ${match.awayTeam.abbreviation} • ${match.localTimeDisplay}"
                    } else {
                        val clockPart = when {
                            pauseState == LiveRadarPauseState.PENALTY_SHOOTOUT -> "PEN"
                            pauseState == LiveRadarPauseState.EXTRA_TIME_END -> "FIN T.E."
                            isHalftime -> "MT"
                            match.clockDisplay.isNotBlank() -> match.clockDisplay
                            isLive -> "EN VIVO"
                            else -> "FIN"
                        }
                        "${match.homeTeam.abbreviation} ${match.homeTeam.score ?: 0} - ${match.awayTeam.score ?: 0} ${match.awayTeam.abbreviation} • $clockPart"
                    }
                    Text(
                        text = scoreText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }

                // Interactive Mini-Pop-Up for Tapped Player (Calificación en vivo, Tiros al arco, Minutos jugados)
                androidx.compose.animation.AnimatedVisibility(
                    visible = selectedPlayerChip != null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 18.dp)
                ) {
                    selectedPlayerChip?.let { sel ->
                        VisorPlayerMiniPopup(
                            node = sel,
                            teamAbbreviation = if (sel.isHome) match.homeTeam.abbreviation else match.awayTeam.abbreviation,
                            isPreMatch = match.status == MatchStatus.PRE,
                            onDismiss = { selectedPlayerChip = null }
                        )
                    }
                }

                // Bottom-Center Detailed Last Action Callout (allows up to 2 lines)
                androidx.compose.animation.AnimatedVisibility(
                    visible = selectedPlayerChip == null && actionTitleBadge != null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    actionTitleBadge?.let { label ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = PitchObsidian.copy(alpha = 0.92f),
                            border = BorderStroke(1.dp, actionAccent.copy(alpha = 0.85f))
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.5.sp,
                                    lineHeight = 13.5.sp
                                ),
                                color = actionAccent,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // Momentum Thermometer Bar + Shots on Target + Corners Strip
            Spacer(Modifier.height(10.dp))
            LiveMomentumThermometerBar(
                match = match,
                compact = false
            )

            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LiveRadarMiniStatPill(
                    label = "Posesión",
                    valueText = "$homePossPct% - $awayPossPct%",
                    accent = TurfEmerald,
                    modifier = Modifier.weight(1f)
                )
                LiveRadarMiniStatPill(
                    label = "Tiros al Arco",
                    valueText = "$homeShots - $awayShots",
                    accent = TacticalCyan,
                    modifier = Modifier.weight(1f)
                )
                LiveRadarMiniStatPill(
                    label = "Tiros de Esq.",
                    valueText = "$homeCorners - $awayCorners",
                    accent = AmberGold,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(8.dp))

            // Collapsible Panel with Last 5 Plays triggered by '▶ Jugadas'
            AnimatedVisibility(visible = showRecentPlaysPanel) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .testTag("pitch_recent_plays_dropdown"),
                    shape = RoundedCornerShape(12.dp),
                    color = PitchObsidian,
                    border = BorderStroke(1.dp, TacticalCyan.copy(alpha = 0.45f))
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                        Text(
                            text = "ÚLTIMAS 5 JUGADAS DEL ENCUENTRO",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 10.sp
                            ),
                            color = TacticalCyan
                        )
                        Spacer(Modifier.height(6.dp))
                        val lastFive = events.take(5)
                        if (lastFive.isEmpty()) {
                            Text(
                                text = "Sin acciones registradas aún en el encuentro.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            lastFive.forEachIndexed { idx, ev ->
                                val isSelected = idx == selectedEventIndex
                                val isNeutral = ev.kind == EventKind.KICKOFF_OR_STATUS && ev.teamId.isBlank()
                                val teamAbbr = when {
                                    isNeutral -> "PART"
                                    ev.isHome -> match.homeTeam.abbreviation
                                    else -> match.awayTeam.abbreviation
                                }
                                val sideCol = when {
                                    isNeutral -> MaterialTheme.colorScheme.onSurfaceVariant
                                    ev.isHome -> TurfEmerald
                                    else -> TacticalCyan
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isSelected) CarbonElevated else Color.Transparent)
                                        .clickable { onSelectEventIndex(idx) }
                                        .padding(horizontal = 6.dp, vertical = 6.dp)
                                        .testTag("pitch_recent_play_row_$idx"),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = sideCol.copy(alpha = 0.16f),
                                        border = BorderStroke(0.6.dp, sideCol.copy(alpha = 0.55f))
                                    ) {
                                        Text(
                                            text = "$teamAbbr • ${ev.minuteDisplay.ifBlank { "${ev.minuteValue}'" }}",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 9.5.sp
                                            ),
                                            color = sideCol,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    Text(
                                        text = buildString {
                                            if (ev.playerName.isNotBlank()) {
                                                append(ev.playerName)
                                                append(" — ")
                                            }
                                            append(PlayByPlayTranslator.translateSoccerSentence(ev.detailText))
                                        },
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontSize = 11.5.sp,
                                            lineHeight = 15.sp
                                        ),
                                        color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (idx < lastFive.lastIndex) {
                                    HorizontalDivider(color = BorderSubtle.copy(alpha = 0.45f))
                                }
                            }
                        }
                    }
                }
            }

            // Interactive Event Replay / Live Action Ticker Strip (Goals, Cards, Subs)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pitch_event_ticker"),
                shape = RoundedCornerShape(12.dp),
                color = CarbonElevated,
                border = BorderStroke(1.dp, actionAccent.copy(alpha = if (activeEvent != null) 0.55f else 0.22f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            if (events.isNotEmpty()) {
                                val next = (selectedEventIndex + 1).coerceAtMost(events.lastIndex)
                                onSelectEventIndex(next)
                            }
                        },
                        enabled = events.isNotEmpty() && selectedEventIndex < events.lastIndex,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("pitch_prev_event_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "Evento anterior"
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (activeEvent != null) {
                            val isNeutralStatus = activeEvent.kind == EventKind.KICKOFF_OR_STATUS && activeEvent.teamId.isBlank()
                            val sideTag = when {
                                isNeutralStatus -> "Partido"
                                activeEvent.isHome -> match.homeTeam.shortName
                                else -> match.awayTeam.shortName
                            }
                            val kindIcon = when (activeEvent.kind) {
                                EventKind.GOAL, EventKind.PENALTY_GOAL -> "⚽ "
                                EventKind.OWN_GOAL -> "🔴 "
                                EventKind.YELLOW_CARD -> "🟨 "
                                EventKind.RED_CARD -> "🟥 "
                                EventKind.SUBSTITUTION -> "🔄 "
                                EventKind.SHOT -> "🎯 "
                                EventKind.CORNER -> "🚩 "
                                else -> ""
                            }
                            val minLabel = activeEvent.minuteDisplay.ifBlank { "${activeEvent.minuteValue}'" }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = "$kindIcon$minLabel • $sideTag (${selectedEventIndex + 1}/${events.size})",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = when {
                                        isNeutralStatus -> MaterialTheme.colorScheme.onSurfaceVariant
                                        activeEvent.isHome -> TurfEmerald
                                        else -> TacticalCyan
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (isLive && selectedEventIndex > 0) {
                                    Spacer(Modifier.width(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = LiveCrimson.copy(alpha = 0.2f),
                                        border = BorderStroke(0.5.dp, LiveCrimson.copy(alpha = 0.7f)),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .clickable { onSelectEventIndex(0) }
                                    ) {
                                        Text(
                                            text = "Ir a En Vivo",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 9.sp
                                            ),
                                            color = LiveCrimson,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = buildString {
                                    if (activeEvent.playerName.isNotBlank()) {
                                        append(activeEvent.playerName)
                                        append(" — ")
                                    }
                                    append(PlayByPlayTranslator.translateSoccerSentence(activeEvent.detailText))
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.SportsSoccer,
                                    contentDescription = null,
                                    tint = TurfEmerald,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (match.status == MatchStatus.PRE) {
                                        "Esperando pitazo inicial (${match.localTimeDisplay})"
                                    } else {
                                        "Siguiendo posesión y acciones en vivo (sync 20s)"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = {
                            if (events.isNotEmpty()) {
                                val newer = (selectedEventIndex - 1).coerceAtLeast(0)
                                onSelectEventIndex(newer)
                            }
                        },
                        enabled = events.isNotEmpty() && selectedEventIndex > 0,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("pitch_next_event_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Evento más reciente"
                        )
                    }
                }
            }

            if (match.status != MatchStatus.PRE || events.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                LiveTacticalReadingSection(
                    match = match,
                    tacticalState = tacticalState,
                    onRequestReading = onRequestLiveTacticalReading,
                    compact = false
                )
            }

            if (isLive && lastUpdatedText.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Sincronizado $lastUpdatedText • Actualización automática cada 20s",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        }
    }
}

@Composable
private fun LiveRadarMiniStatPill(
    label: String,
    valueText: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(9.dp),
        color = PitchObsidian,
        border = BorderStroke(0.75.dp, accent.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = accent,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun VisorTacticalPlayerChip(
    node: HorizontalPitchNode,
    isSelected: Boolean,
    isHighlighted: Boolean,
    isCarrierFocus: Boolean = false,
    pulseProgress: Float = 0.5f
) {
    val ringColor = when {
        isSelected -> AmberGold
        isCarrierFocus -> node.accent
        node.isEventInvolved -> AmberGold
        else -> node.accent
    }
    val surname = remember(node.player.name) {
        extractHorizontalShortSurname(node.player.name, maxLength = 12)
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.widthIn(max = 62.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (isCarrierFocus) {
                Box(
                    modifier = Modifier
                        .size((28 + 8 * pulseProgress).dp)
                        .clip(CircleShape)
                        .background(node.accent.copy(alpha = (1f - pulseProgress) * 0.42f))
                )
            }
            if (isSelected || node.isEventInvolved || isCarrierFocus) {
                Box(
                    modifier = Modifier
                        .size(29.dp)
                        .clip(CircleShape)
                        .background(ringColor.copy(alpha = 0.30f))
                )
            }
            // Exact 24.dp circular player token with centered jersey number
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(Color(0xD90A0E14))
                    .border(
                        width = if (isSelected || isCarrierFocus || isHighlighted) 2.dp else 1.4.dp,
                        color = ringColor,
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = node.player.jersey.ifBlank { "•" },
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 9.5.sp,
                        lineHeight = 10.sp
                    ),
                    color = if (isSelected) AmberGold else Color.White,
                    maxLines = 1
                )
            }

            // Tiny goal / card status dot
            if (node.goals > 0 || node.redCards > 0 || node.yellowCards > 0) {
                val badge = when {
                    node.goals > 0 -> "⚽"
                    node.redCards > 0 -> "🟥"
                    else -> "🟨"
                }
                Text(
                    text = badge,
                    fontSize = 7.sp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 4.dp, y = (-3).dp)
                )
            }
        }

        // High-contrast dark semi-transparent surname pill (#D90A0E14) below the 24dp circle
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = Color(0xD90A0E14),
            border = BorderStroke(
                width = 0.85.dp,
                color = ringColor.copy(alpha = if (isSelected) 0.95f else 0.58f)
            )
        ) {
            Text(
                text = surname,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 10.sp
                ),
                color = if (isSelected) AmberGold else Color.White,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
            )
        }
    }
}

@Composable
private fun VisorPlayerMiniPopup(
    node: HorizontalPitchNode,
    teamAbbreviation: String,
    isPreMatch: Boolean,
    onDismiss: () -> Unit
) {
    val ratingColor = when {
        isPreMatch -> MaterialTheme.colorScheme.onSurfaceVariant
        (node.liveRatingValue ?: 0.0) >= 7.5 -> TurfEmerald
        (node.liveRatingValue ?: 0.0) >= 6.7 -> AmberGold
        else -> TacticalCyan
    }
    val roleLabel = when (horizontalRoleTier(node.player.position)) {
        0 -> "POR"
        1 -> "DEF"
        2 -> "MED"
        3 -> "DEL"
        else -> node.player.position.ifBlank { "JUG" }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("visor_player_mini_popup"),
        shape = RoundedCornerShape(14.dp),
        color = PitchObsidian.copy(alpha = 0.96f),
        border = BorderStroke(1.25.dp, node.accent.copy(alpha = 0.88f)),
        tonalElevation = 8.dp
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(node.accent.copy(alpha = 0.2f))
                            .border(1.2.dp, node.accent, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = node.player.jersey.ifBlank { "•" },
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = node.accent
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = node.player.name,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "$teamAbbreviation • $roleLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = node.accent
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(32.dp)
                        .testTag("visor_popup_close_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Cerrar ficha de jugador",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LiveRadarMiniStatPill(
                    label = "Calif. en vivo",
                    valueText = node.liveRatingText,
                    accent = ratingColor,
                    modifier = Modifier.weight(1f)
                )
                LiveRadarMiniStatPill(
                    label = "Tiros al arco",
                    valueText = "${node.shotsOnTarget}",
                    accent = TacticalCyan,
                    modifier = Modifier.weight(1f)
                )
                LiveRadarMiniStatPill(
                    label = "Min. jugados",
                    valueText = if (isPreMatch) "0'" else "${node.minutesPlayed}'",
                    accent = AmberGold,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

private data class PrecomputedPitchPin(
    val normX: Float,
    val normY: Float,
    val kind: EventKind,
    val isHome: Boolean,
    val label: String
)

private data class CachedPitchPinLayout(
    val pinPos: Offset,
    val kind: EventKind,
    val pinColor: Color,
    val measured: androidx.compose.ui.text.TextLayoutResult,
    val pillTopLeft: Offset,
    val pillSize: Size
)

private data class PillBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

private val PITCH_EIGHT_RAY_COS = FloatArray(8) { cos(it * PI / 4.0).toFloat() }
private val PITCH_EIGHT_RAY_SIN = FloatArray(8) { sin(it * PI / 4.0).toFloat() }
private val PITCH_BALL_SEAM_ANGLES = floatArrayOf(0f, 72f, 144f, 216f, 288f)

private fun DrawScope.drawDynamicAttackOverlay(
    padX: Float,
    padY: Float,
    fieldW: Float,
    fieldH: Float,
    animatedPossRatio: Float,
    ballPos: Offset,
    isHomeAttacking: Boolean,
    pulseProgress: Float,
    isLive: Boolean
) {
    val splitX = padX + fieldW * animatedPossRatio
    drawRect(
        brush = Brush.horizontalGradient(
            colors = listOf(
                TurfEmerald.copy(alpha = 0.22f),
                TurfEmerald.copy(alpha = 0.05f),
                Color.Transparent
            ),
            startX = padX,
            endX = splitX
        ),
        topLeft = Offset(padX, padY),
        size = Size(fieldW, fieldH)
    )
    drawRect(
        brush = Brush.horizontalGradient(
            colors = listOf(
                Color.Transparent,
                TacticalCyan.copy(alpha = 0.05f),
                TacticalCyan.copy(alpha = 0.22f)
            ),
            startX = splitX,
            endX = padX + fieldW
        ),
        topLeft = Offset(padX, padY),
        size = Size(fieldW, fieldH)
    )

    if (isLive) {
        val activeCol = if (isHomeAttacking) TurfEmerald else TacticalCyan
        val heatR = (fieldH * (0.25f + 0.06f * sin(pulseProgress * PI).toFloat())).coerceAtLeast(1f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(activeCol.copy(alpha = 0.26f), Color.Transparent),
                center = ballPos,
                radius = heatR
            ),
            radius = heatR,
            center = ballPos
        )
    }
}

private fun DrawScope.drawDangerZoneNeonPulse(
    padX: Float,
    padY: Float,
    fieldW: Float,
    fieldH: Float,
    isHomeAttackingRight: Boolean,
    accent: Color,
    pulseProgress: Float,
    isGoalBurst: Boolean
) {
    val zoneWidth = fieldW * 0.26f
    val zoneStartX = if (isHomeAttackingRight) padX + fieldW - zoneWidth else padX
    val boxCenter = Offset(
        x = if (isHomeAttackingRight) padX + fieldW * 0.90f else padX + fieldW * 0.10f,
        y = padY + fieldH * 0.50f
    )
    val breath = 0.45f + 0.55f * sin(pulseProgress * PI).toFloat()

    // Final-third danger spotlight sweep
    drawRect(
        brush = Brush.horizontalGradient(
            colors = if (isHomeAttackingRight) {
                listOf(Color.Transparent, accent.copy(alpha = (if (isGoalBurst) 0.42f else 0.28f) * breath))
            } else {
                listOf(accent.copy(alpha = (if (isGoalBurst) 0.42f else 0.28f) * breath), Color.Transparent)
            },
            startX = zoneStartX,
            endX = zoneStartX + zoneWidth
        ),
        topLeft = Offset(zoneStartX, padY),
        size = Size(zoneWidth, fieldH)
    )

    // Neon penalty box outline glow
    val penW = fieldW * 0.165f
    val penH = fieldH * 0.56f
    val penTop = padY + (fieldH - penH) / 2f
    val penLeft = if (isHomeAttackingRight) padX + fieldW - penW else padX
    drawRect(
        color = accent.copy(alpha = 0.85f * breath),
        topLeft = Offset(penLeft, penTop),
        size = Size(penW, penH),
        style = Stroke(width = if (isGoalBurst) 5.5f else 3.8f)
    )

    // Expanding radial neon shockwave inside rival box
    val shockR = fieldH * (0.14f + 0.30f * pulseProgress)
    drawCircle(
        color = accent.copy(alpha = (1f - pulseProgress) * if (isGoalBurst) 0.85f else 0.52f),
        radius = shockR,
        center = boxCenter,
        style = Stroke(width = if (isGoalBurst) 3.5f else 2.2f)
    )
}

private fun DrawScope.drawAttackFlowArrows(
    padX: Float,
    padY: Float,
    fieldW: Float,
    fieldH: Float,
    isHomeAttacking: Boolean,
    ballY: Float,
    pulseProgress: Float,
    isLive: Boolean,
    reusablePath: Path
) {
    if (!isLive) return
    val arrowCol = if (isHomeAttacking) TurfEmerald else TacticalCyan
    val dir = if (isHomeAttacking) 1f else -1f
    val laneY = padY + fieldH * ballY.coerceIn(0.24f, 0.76f)
    val startX = if (isHomeAttacking) padX + fieldW * 0.44f else padX + fieldW * 0.56f
    val span = fieldW * 0.34f
    val chevronSize = fieldH * 0.048f
    val chevronStroke = Stroke(width = 3.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)

    for (i in 0 until 4) {
        val phase = (pulseProgress + i * 0.25f) % 1f
        val cx = startX + dir * span * phase
        val alpha = sin(phase * PI).toFloat().coerceIn(0f, 1f) * 0.72f
        reusablePath.reset()
        reusablePath.moveTo(cx - dir * chevronSize, laneY - chevronSize)
        reusablePath.lineTo(cx + dir * chevronSize * 0.6f, laneY)
        reusablePath.lineTo(cx - dir * chevronSize, laneY + chevronSize)
        drawPath(
            path = reusablePath,
            color = arrowCol.copy(alpha = alpha),
            style = chevronStroke
        )
    }
}

private fun DrawScope.drawPitchMarkings(
    padX: Float,
    padY: Float,
    fieldW: Float,
    fieldH: Float
) {
    val lineStroke = Stroke(width = 2.2f)
    val lineColor = PitchLineWhite.copy(alpha = 0.82f)

    // Outer boundary
    drawRect(
        color = lineColor,
        topLeft = Offset(padX, padY),
        size = Size(fieldW, fieldH),
        style = lineStroke
    )

    // Halfway line & center circle
    val centerX = padX + fieldW / 2f
    val centerY = padY + fieldH / 2f
    drawLine(
        color = lineColor,
        start = Offset(centerX, padY),
        end = Offset(centerX, padY + fieldH),
        strokeWidth = 2.1f
    )
    drawCircle(
        color = lineColor,
        radius = fieldH * 0.19f,
        center = Offset(centerX, centerY),
        style = lineStroke
    )
    drawCircle(
        color = lineColor,
        radius = 4f,
        center = Offset(centerX, centerY)
    )

    // Penalty boxes & 6-yard boxes
    val penW = fieldW * 0.165f
    val penH = fieldH * 0.56f
    val penTop = padY + (fieldH - penH) / 2f

    drawRect(color = lineColor, topLeft = Offset(padX, penTop), size = Size(penW, penH), style = lineStroke)
    drawRect(color = lineColor, topLeft = Offset(padX + fieldW - penW, penTop), size = Size(penW, penH), style = lineStroke)

    val sixW = fieldW * 0.06f
    val sixH = fieldH * 0.28f
    val sixTop = padY + (fieldH - sixH) / 2f
    drawRect(color = lineColor, topLeft = Offset(padX, sixTop), size = Size(sixW, sixH), style = lineStroke)
    drawRect(color = lineColor, topLeft = Offset(padX + fieldW - sixW, sixTop), size = Size(sixW, sixH), style = lineStroke)

    // Penalty spots & Penalty Box Arcs
    val leftPenSpot = Offset(padX + fieldW * 0.115f, centerY)
    val rightPenSpot = Offset(padX + fieldW * 0.885f, centerY)
    drawCircle(color = lineColor, radius = 3.2f, center = leftPenSpot)
    drawCircle(color = lineColor, radius = 3.2f, center = rightPenSpot)

    val arcR = fieldH * 0.145f
    drawArc(
        color = lineColor,
        startAngle = -52f,
        sweepAngle = 104f,
        useCenter = false,
        topLeft = Offset(leftPenSpot.x - arcR, leftPenSpot.y - arcR),
        size = Size(arcR * 2f, arcR * 2f),
        style = lineStroke
    )
    drawArc(
        color = lineColor,
        startAngle = 128f,
        sweepAngle = 104f,
        useCenter = false,
        topLeft = Offset(rightPenSpot.x - arcR, rightPenSpot.y - arcR),
        size = Size(arcR * 2f, arcR * 2f),
        style = lineStroke
    )

    // Corner Arcs
    val cornerR = fieldH * 0.06f
    drawArc(lineColor, 0f, 90f, false, Offset(padX - cornerR, padY - cornerR), Size(cornerR * 2f, cornerR * 2f), style = lineStroke)
    drawArc(lineColor, 90f, 90f, false, Offset(padX + fieldW - cornerR, padY - cornerR), Size(cornerR * 2f, cornerR * 2f), style = lineStroke)
    drawArc(lineColor, 270f, 90f, false, Offset(padX - cornerR, padY + fieldH - cornerR), Size(cornerR * 2f, cornerR * 2f), style = lineStroke)
    drawArc(lineColor, 180f, 90f, false, Offset(padX + fieldW - cornerR, padY + fieldH - cornerR), Size(cornerR * 2f, cornerR * 2f), style = lineStroke)

    // Left & Right Goal Frames + Net Grid
    val goalH = fieldH * 0.18f
    val goalTop = padY + (fieldH - goalH) / 2f
    val netDepth = 12f

    // Left Goal (Home)
    drawRoundRect(
        color = TurfEmerald.copy(alpha = 0.85f),
        topLeft = Offset(padX - netDepth, goalTop),
        size = Size(netDepth, goalH),
        cornerRadius = CornerRadius(3f, 3f),
        style = Stroke(width = 2.4f)
    )
    for (step in 1..4) {
        val ny = goalTop + (goalH / 5f) * step
        drawLine(Color.White.copy(alpha = 0.25f), Offset(padX - netDepth, ny), Offset(padX, ny), strokeWidth = 1f)
    }

    // Right Goal (Away)
    drawRoundRect(
        color = TacticalCyan.copy(alpha = 0.85f),
        topLeft = Offset(padX + fieldW, goalTop),
        size = Size(netDepth, goalH),
        cornerRadius = CornerRadius(3f, 3f),
        style = Stroke(width = 2.4f)
    )
    for (step in 1..4) {
        val ny = goalTop + (goalH / 5f) * step
        drawLine(Color.White.copy(alpha = 0.25f), Offset(padX + fieldW, ny), Offset(padX + fieldW + netDepth, ny), strokeWidth = 1f)
    }
}

private fun DrawScope.drawHistoricalEventPins(
    events: List<MatchEvent>,
    homePossession: Float,
    padX: Float,
    padY: Float,
    fieldW: Float,
    fieldH: Float,
    textMeasurer: TextMeasurer,
    labelStyle: TextStyle
) {
    val majorKinds = setOf(
        EventKind.GOAL,
        EventKind.PENALTY_GOAL,
        EventKind.OWN_GOAL,
        EventKind.RED_CARD,
        EventKind.YELLOW_CARD,
        EventKind.SHOT,
        EventKind.CORNER
    )
    val last5KeyEvents = events
        .filter { it.isKeyEvent }
        .ifEmpty { events.filter { it.kind in majorKinds } }
        .take(5)

    // Lane vertical slots avoid overlaps when multiple key events occur in the same attacking corridor
    val placedLabels = mutableListOf<Offset>()

    last5KeyEvents.forEachIndexed { idx, ev ->
        val (ex, ey) = computePitchCoordinates(ev, homePossession)
        val laneNudgeY = ((idx % 3) - 1) * 0.08f
        val safeY = (ey + laneNudgeY).coerceIn(0.18f, 0.82f)
        val pinPos = Offset(padX + fieldW * ex, padY + fieldH * safeY)
        val pinColor = when (ev.kind) {
            EventKind.OWN_GOAL, EventKind.RED_CARD -> LiveCrimson
            EventKind.YELLOW_CARD -> AmberGold
            EventKind.GOAL, EventKind.PENALTY_GOAL -> if (ev.isHome) TurfEmerald else TacticalCyan
            EventKind.SHOT, EventKind.CORNER -> if (ev.isHome) TurfEmerald else TacticalCyan
            else -> if (ev.isHome) TurfEmerald else TacticalCyan
        }

        when (ev.kind) {
            EventKind.YELLOW_CARD, EventKind.RED_CARD -> {
                drawRoundRect(
                    color = PitchObsidian,
                    topLeft = Offset(pinPos.x - 5.2f, pinPos.y - 7.2f),
                    size = Size(10.4f, 14.4f),
                    cornerRadius = CornerRadius(2.5f, 2.5f)
                )
                drawRoundRect(
                    color = pinColor,
                    topLeft = Offset(pinPos.x - 4f, pinPos.y - 6f),
                    size = Size(8f, 12f),
                    cornerRadius = CornerRadius(2f, 2f)
                )
            }
            EventKind.GOAL, EventKind.PENALTY_GOAL -> {
                drawCircle(color = pinColor.copy(alpha = 0.38f), radius = 11f, center = pinPos)
                drawCircle(color = PitchObsidian, radius = 6.5f, center = pinPos)
                drawCircle(color = pinColor, radius = 5f, center = pinPos)
            }
            else -> {
                drawCircle(color = pinColor.copy(alpha = 0.28f), radius = 8f, center = pinPos)
                drawCircle(color = pinColor, radius = 4.2f, center = pinPos)
            }
        }

        val minTxt = ev.minuteDisplay.ifBlank { "${ev.minuteValue}'" }
        val shortPlayer = extractHorizontalShortSurname(ev.playerName).ifBlank {
            when (ev.kind) {
                EventKind.GOAL, EventKind.PENALTY_GOAL -> "Gol"
                EventKind.RED_CARD -> "Roja"
                EventKind.YELLOW_CARD -> "Amar."
                EventKind.SHOT -> "Tiro"
                EventKind.CORNER -> "Córner"
                else -> "Acción"
            }
        }
        val tagText = "$minTxt $shortPlayer"
        val measured = textMeasurer.measure(tagText, labelStyle.copy(color = pinColor))
        val pillW = measured.size.width + 10f
        val pillH = measured.size.height + 4f

        var pillX = (pinPos.x - pillW / 2f).coerceIn(padX + 4f, padX + fieldW - pillW - 4f)
        var pillY = (pinPos.y + 9f).coerceIn(padY + 14f, padY + fieldH - pillH - 14f)

        // Simple collision nudge against previously placed key event pills
        for (attempt in 0..3) {
            val collides = placedLabels.any { prev ->
                abs(prev.x - pillX) < pillW * 0.85f && abs(prev.y - pillY) < pillH + 3f
            }
            if (!collides) break
            pillY = if (attempt % 2 == 0) {
                (pinPos.y - pillH - 9f - attempt * 6f).coerceIn(padY + 14f, padY + fieldH - pillH - 14f)
            } else {
                (pillY + pillH + 4f).coerceIn(padY + 14f, padY + fieldH - pillH - 14f)
            }
        }
        placedLabels += Offset(pillX, pillY)

        drawRoundRect(
            color = PitchObsidian.copy(alpha = 0.88f),
            topLeft = Offset(pillX, pillY),
            size = Size(pillW, pillH),
            cornerRadius = CornerRadius(6f, 6f)
        )
        drawRoundRect(
            color = pinColor.copy(alpha = 0.70f),
            topLeft = Offset(pillX, pillY),
            size = Size(pillW, pillH),
            cornerRadius = CornerRadius(6f, 6f),
            style = Stroke(width = 1.1f)
        )
        drawText(
            textLayoutResult = measured,
            topLeft = Offset(pillX + 5f, pillY + 2f)
        )
    }
}

private fun DrawScope.drawActiveEventOverlay(
    activeEvent: MatchEvent?,
    originOffset: Offset,
    activeOffset: Offset,
    padX: Float,
    padY: Float,
    fieldW: Float,
    fieldH: Float,
    actionAccent: Color,
    pulseProgress: Float,
    dashPhase: Float,
    ballSpinAngle: Float,
    isLive: Boolean,
    isHomeAttacking: Boolean,
    isDangerousAction: Boolean,
    reusableCurvePath: Path,
    reusableAimPath: Path,
    reusableConePath: Path,
    staticDashEffect: PathEffect
) {
    val trailAccent = when (activeEvent?.kind) {
        EventKind.GOAL, EventKind.PENALTY_GOAL -> if (isHomeAttacking) TurfEmerald else TacticalCyan
        EventKind.OWN_GOAL -> LiveCrimson
        else -> if (isHomeAttacking) TurfEmerald else TacticalCyan
    }

    val showAttackTrail = isDangerousAction || (
        activeEvent != null && (
            activeEvent.kind == EventKind.GOAL ||
                activeEvent.kind == EventKind.PENALTY_GOAL ||
                activeEvent.kind == EventKind.SHOT ||
                activeEvent.kind == EventKind.CORNER
            )
        )
    if (showAttackTrail) {
        val targetBoxX = if (isHomeAttacking) padX + fieldW * 0.90f else padX + fieldW * 0.10f
        val targetBoxY = padY + fieldH * 0.50f
        val trailStart = if (activeEvent != null && (
                activeEvent.kind == EventKind.GOAL ||
                    activeEvent.kind == EventKind.PENALTY_GOAL ||
                    activeEvent.kind == EventKind.SHOT ||
                    activeEvent.kind == EventKind.CORNER
                )
        ) {
            originOffset
        } else {
            Offset(
                x = if (isHomeAttacking) padX + fieldW * 0.44f else padX + fieldW * 0.56f,
                y = (activeOffset.y + targetBoxY) / 2f
            )
        }

        val midX = (trailStart.x + activeOffset.x) / 2f
        val arcLift = if (activeEvent?.kind == EventKind.CORNER) -fieldH * 0.22f else -fieldH * 0.11f
        val controlPt = Offset(midX, ((trailStart.y + activeOffset.y) / 2f + arcLift).coerceIn(padY, padY + fieldH))

        reusableCurvePath.reset()
        reusableCurvePath.moveTo(trailStart.x, trailStart.y)
        reusableCurvePath.quadraticTo(controlPt.x, controlPt.y, activeOffset.x, activeOffset.y)
        drawPath(
            path = reusableCurvePath,
            color = trailAccent.copy(alpha = 0.24f),
            style = Stroke(width = 7.5f, cap = StrokeCap.Round)
        )
        drawPath(
            path = reusableCurvePath,
            color = trailAccent.copy(alpha = 0.94f),
            style = Stroke(
                width = 3.2f,
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 8f), dashPhase)
            )
        )

        val distToBox = abs(targetBoxX - activeOffset.x)
        if (distToBox > fieldW * 0.03f) {
            reusableAimPath.reset()
            reusableAimPath.moveTo(activeOffset.x, activeOffset.y)
            reusableAimPath.lineTo(targetBoxX, targetBoxY)
            drawPath(
                path = reusableAimPath,
                color = trailAccent.copy(alpha = 0.22f),
                style = Stroke(width = 6f, cap = StrokeCap.Round)
            )
            drawPath(
                path = reusableAimPath,
                color = trailAccent.copy(alpha = 0.90f),
                style = Stroke(
                    width = 2.8f,
                    cap = StrokeCap.Round,
                    pathEffect = staticDashEffect
                )
            )
            drawCircle(
                color = trailAccent.copy(alpha = 0.85f * (1f - pulseProgress * 0.5f)),
                radius = 5f + 4f * pulseProgress,
                center = Offset(targetBoxX, targetBoxY),
                style = Stroke(width = 2f)
            )
        }

        for (step in 1..3) {
            val t = (1f - step * 0.085f).coerceIn(0f, 1f)
            val inv = 1f - t
            val wakeX = inv * inv * trailStart.x + 2f * inv * t * controlPt.x + t * t * activeOffset.x
            val wakeY = inv * inv * trailStart.y + 2f * inv * t * controlPt.y + t * t * activeOffset.y
            drawCircle(
                color = trailAccent.copy(alpha = (0.45f - step * 0.11f).coerceAtLeast(0.08f)),
                radius = (9f - step * 1.8f).coerceAtLeast(3f),
                center = Offset(wakeX, wakeY)
            )
        }

        if (activeEvent?.kind == EventKind.SHOT || activeEvent?.kind == EventKind.GOAL || activeEvent?.kind == EventKind.PENALTY_GOAL) {
            val targetGoalX = if (activeEvent.isHome) padX + fieldW else padX
            val goalTopY = padY + fieldH * 0.41f
            val goalBotY = padY + fieldH * 0.59f
            val shotOrigin = if (activeEvent.kind == EventKind.SHOT) activeOffset else originOffset
            reusableConePath.reset()
            reusableConePath.moveTo(shotOrigin.x, shotOrigin.y)
            reusableConePath.lineTo(targetGoalX, goalTopY)
            reusableConePath.lineTo(targetGoalX, goalBotY)
            reusableConePath.close()
            drawPath(
                path = reusableConePath,
                color = actionAccent.copy(alpha = 0.20f)
            )
        }
    }

    if (activeEvent?.kind == EventKind.OFFSIDE) {
        drawLine(
            color = AmberGold.copy(alpha = 0.78f),
            start = Offset(activeOffset.x, padY),
            end = Offset(activeOffset.x, padY + fieldH),
            strokeWidth = 2.5f,
            pathEffect = staticDashEffect
        )
    }

    val isGoalFlash = activeEvent?.kind == EventKind.GOAL ||
        activeEvent?.kind == EventKind.PENALTY_GOAL ||
        activeEvent?.kind == EventKind.OWN_GOAL
    val isShotOrRedFlash = activeEvent?.kind == EventKind.RED_CARD ||
        (activeEvent?.kind == EventKind.SHOT && PlayByPlayTranslator.isSoccerShotOnTarget(activeEvent.detailText))
    if (isGoalFlash || isShotOrRedFlash) {
        val flashCol = when {
            activeEvent?.kind == EventKind.OWN_GOAL || activeEvent?.kind == EventKind.RED_CARD -> LiveCrimson
            isGoalFlash -> if (isHomeAttacking) TurfEmerald else TacticalCyan
            else -> AmberGold
        }
        val flashRadius = ((if (isGoalFlash) 24f else 18f) + (if (isGoalFlash) 44f else 28f) * pulseProgress).coerceAtLeast(1f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(flashCol.copy(alpha = (1f - pulseProgress) * 0.65f), Color.Transparent),
                center = activeOffset,
                radius = flashRadius
            ),
            radius = flashRadius,
            center = activeOffset
        )
        val r1 = 14f + 6f * pulseProgress
        val r2 = (if (isGoalFlash) 30f else 22f) + 18f * pulseProgress
        val rayColor = flashCol.copy(alpha = (1f - pulseProgress) * 0.85f)
        val rayStroke = if (isGoalFlash) 2.5f else 1.8f
        for (rayIdx in 0 until 8) {
            val c = PITCH_EIGHT_RAY_COS[rayIdx]
            val s = PITCH_EIGHT_RAY_SIN[rayIdx]
            drawLine(
                color = rayColor,
                start = Offset(activeOffset.x + r1 * c, activeOffset.y + r1 * s),
                end = Offset(activeOffset.x + r2 * c, activeOffset.y + r2 * s),
                strokeWidth = rayStroke,
                cap = StrokeCap.Round
            )
        }
    }

    val waveRadius = 13f + 26f * pulseProgress
    val waveAlpha = if (isLive || activeEvent != null) (1f - pulseProgress) * 0.78f else 0.28f
    drawCircle(
        color = actionAccent.copy(alpha = waveAlpha),
        radius = waveRadius,
        center = activeOffset
    )
    drawCircle(
        color = actionAccent.copy(alpha = waveAlpha * 0.6f),
        radius = waveRadius * 1.4f,
        center = activeOffset,
        style = Stroke(width = 1.8f)
    )

    when (activeEvent?.kind) {
        EventKind.YELLOW_CARD, EventKind.RED_CARD -> {
            val cardCol = if (activeEvent.kind == EventKind.RED_CARD) LiveCrimson else AmberGold
            drawRoundRect(
                color = PitchObsidian,
                topLeft = Offset(activeOffset.x - 9f, activeOffset.y - 12f),
                size = Size(18f, 24f),
                cornerRadius = CornerRadius(4f, 4f)
            )
            drawRoundRect(
                color = cardCol,
                topLeft = Offset(activeOffset.x - 7f, activeOffset.y - 10f),
                size = Size(14f, 20f),
                cornerRadius = CornerRadius(3f, 3f)
            )
        }
        else -> {
            drawCircle(color = actionAccent.copy(alpha = 0.35f), radius = 16.5f, center = activeOffset)
            drawCircle(color = PitchObsidian, radius = 13f, center = activeOffset)
            drawCircle(color = Color.White, radius = 10f, center = activeOffset)
            drawCircle(color = actionAccent, radius = 4.5f, center = activeOffset)

            val spinOffset = if (isLive) ballSpinAngle else 0f
            for (angleDeg in PITCH_BALL_SEAM_ANGLES) {
                val rad = Math.toRadians((angleDeg + spinOffset).toDouble())
                val ex = activeOffset.x + (9.6f * cos(rad)).toFloat()
                val ey = activeOffset.y + (9.6f * sin(rad)).toFloat()
                drawLine(
                    color = PitchObsidian.copy(alpha = 0.62f),
                    start = activeOffset,
                    end = Offset(ex, ey),
                    strokeWidth = 1.5f
                )
            }
        }
    }
}

private fun resolveHorizontalFormationText(
    lineup: TeamLineup?,
    rosterFallback: List<FeaturedPlayerSummary>
): String {
    val starters = lineup?.players?.filter { it.isStarter }.orEmpty()
    val parsed = parseFormationLines(lineup?.formation.orEmpty())
    if (parsed.isNotEmpty()) return parsed.joinToString("-")
    if (starters.size > 1) {
        val outfield = starters.drop(1)
        val d = outfield.count { horizontalRoleTier(it.position) == 1 }
        val m = outfield.count { horizontalRoleTier(it.position) == 2 }
        val f = outfield.count { horizontalRoleTier(it.position) == 3 }
        if (d > 0 && m > 0 && f > 0 && d + m + f == outfield.size) return "$d-$m-$f"
    }
    if (rosterFallback.isNotEmpty()) return "4-3-3"
    return "4-3-3"
}

private fun parseFormationLines(raw: String): List<Int> {
    val digits = Regex("\\d+").findAll(raw).mapNotNull { it.value.toIntOrNull() }.toList()
    return digits.filter { it in 1..6 }
}

private fun horizontalRoleTier(rawPos: String): Int {
    val p = rawPos.trim().uppercase()
    return when {
        p in listOf("G", "GK", "POR", "ARQ", "PT") -> 0
        p in listOf("D", "DEF", "CB", "LB", "RB", "LCB", "RCB", "LWB", "RWB", "SW") -> 1
        p in listOf("M", "MID", "CM", "CDM", "CAM", "LM", "RM", "LCM", "RCM", "DM", "AM") -> 2
        p in listOf("F", "FW", "FWD", "ST", "CF", "LW", "RW", "LF", "RF", "SS", "DEL") -> 3
        else -> 2
    }
}

private fun extractHorizontalShortSurname(fullName: String, maxLength: Int = 12): String {
    val parts = fullName.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    if (parts.isEmpty()) return ""
    val candidate = when {
        parts.size == 1 -> parts.first()
        parts.last().length <= 2 && parts.size >= 2 -> parts[parts.size - 2]
        else -> parts.last()
    }
    return if (candidate.length <= maxLength) candidate else candidate.take(maxLength)
}

private fun buildHorizontalTeamNodes(
    lineup: TeamLineup?,
    rosterPlayers: List<FeaturedPlayerSummary>,
    isHome: Boolean,
    accent: Color,
    events: List<MatchEvent>,
    activeEvent: MatchEvent?,
    matchStatus: MatchStatus,
    matchCurrentMinute: Int
): List<HorizontalPitchNode> {
    val rawStarters = lineup?.players?.filter { it.isStarter }.orEmpty()
    val effectivePlayers: List<LineupPlayer> = when {
        rawStarters.isNotEmpty() -> rawStarters.take(11)
        rosterPlayers.isNotEmpty() -> {
            val gk = rosterPlayers.firstOrNull { horizontalRoleTier(it.position) == 0 }
            val field = rosterPlayers
                .filter { it.id != gk?.id }
                .sortedByDescending { it.impactRankScore }
                .take(if (gk != null) 10 else 11)
            val combined = listOfNotNull(gk) + field
            combined.map { fp ->
                LineupPlayer(
                    name = fp.shortName.ifBlank { fp.name },
                    jersey = fp.jersey,
                    position = fp.position,
                    isStarter = true
                )
            }
        }
        else -> defaultFormationPlaceholders()
    }

    if (effectivePlayers.isEmpty()) return emptyList()

    val gkIndex = effectivePlayers.indexOfFirst { horizontalRoleTier(it.position) == 0 }.let { if (it >= 0) it else 0 }
    val goalkeeper = effectivePlayers[gkIndex]
    val outfield = effectivePlayers.filterIndexed { idx, _ -> idx != gkIndex }.sortedBy { horizontalRoleTier(it.position) }

    val parsedLines = parseFormationLines(lineup?.formation.orEmpty())
    val lines: List<Int> = when {
        parsedLines.isNotEmpty() && parsedLines.sum() == outfield.size -> parsedLines
        outfield.isEmpty() -> emptyList()
        else -> {
            val d = outfield.count { horizontalRoleTier(it.position) == 1 }
            val m = outfield.count { horizontalRoleTier(it.position) == 2 }
            val f = outfield.count { horizontalRoleTier(it.position) == 3 }
            when {
                d > 0 && m > 0 && f > 0 && d + m + f == outfield.size -> listOf(d, m, f)
                outfield.size == 10 -> listOf(4, 3, 3)
                else -> listOf(outfield.size)
            }
        }
    }

    fun findSummaryFor(player: LineupPlayer): FeaturedPlayerSummary? {
        val fullLower = player.name.trim().lowercase()
        val lastName = fullLower.split(" ", "-").lastOrNull { it.length >= 4 }.orEmpty()
        return rosterPlayers.firstOrNull { fp ->
            (player.jersey.isNotBlank() && fp.jersey == player.jersey) ||
                fp.name.equals(player.name, ignoreCase = true) ||
                fp.shortName.equals(player.name, ignoreCase = true) ||
                (lastName.isNotEmpty() && fp.name.lowercase().contains(lastName))
        }
    }

    fun playerMatchesEvent(playerName: String, ev: MatchEvent): Boolean {
        if (playerName.isBlank()) return false
        val fullLower = playerName.lowercase()
        val lastName = fullLower.split(" ", "-").lastOrNull { it.length >= 4 }.orEmpty()
        val evP = ev.playerName.lowercase()
        val evD = ev.detailText.lowercase()
        return (evP.isNotBlank() && (evP == fullLower || evP.contains(fullLower) || fullLower.contains(evP))) ||
            (lastName.isNotEmpty() && (evP.contains(lastName) || evD.contains(lastName)))
    }

    fun computeLiveMetrics(player: LineupPlayer, isGk: Boolean): Triple<Int, Int, Int> {
        var goals = 0
        var yellows = 0
        var reds = 0
        var subMinute: Int? = null
        var redMinute: Int? = null
        for (ev in events) {
            if (!playerMatchesEvent(player.name, ev)) continue
            when (ev.kind) {
                EventKind.GOAL, EventKind.PENALTY_GOAL -> goals++
                EventKind.YELLOW_CARD -> yellows++
                EventKind.RED_CARD -> {
                    reds++
                    if (redMinute == null && ev.minuteValue > 0) redMinute = ev.minuteValue
                }
                EventKind.SUBSTITUTION -> {
                    if (subMinute == null && ev.minuteValue > 0) subMinute = ev.minuteValue
                }
                else -> Unit
            }
        }
        val elapsed = when (matchStatus) {
            MatchStatus.PRE -> 0
            MatchStatus.POST -> matchCurrentMinute.coerceAtLeast(90)
            MatchStatus.LIVE -> matchCurrentMinute.coerceAtLeast(1)
        }
        val minutes = when {
            elapsed == 0 -> 0
            redMinute != null -> redMinute.coerceIn(1, elapsed)
            subMinute != null -> subMinute.coerceIn(1, elapsed)
            else -> elapsed
        }
        return Triple(goals, (yellows shl 8) or reds, minutes)
    }

    fun isInvolvedInActiveEvent(playerName: String): Boolean {
        val activeName = activeEvent?.playerName?.lowercase().orEmpty()
        if (activeName.isBlank() || playerName.isBlank()) return false
        val fullLower = playerName.lowercase()
        val lastName = fullLower.split(" ", "-").lastOrNull { it.length >= 4 }.orEmpty()
        return activeName == fullLower || activeName.contains(fullLower) || fullLower.contains(activeName) ||
            (lastName.isNotEmpty() && activeName.contains(lastName))
    }

    val nodes = mutableListOf<HorizontalPitchNode>()

    fun addNode(player: LineupPlayer, x: Float, y: Float, isGk: Boolean) {
        val summary = findSummaryFor(player)
        val cur = summary?.currentMatchStats
        val (evGoals, cardsPacked, minutesPlayed) = computeLiveMetrics(player, isGk)
        val yellows = cardsPacked ushr 8
        val reds = cardsPacked and 0xFF

        val eventShotsOnTarget = events.count { ev ->
            (ev.kind == EventKind.SHOT || ev.kind == EventKind.GOAL || ev.kind == EventKind.PENALTY_GOAL) &&
                playerMatchesEvent(player.name, ev)
        }
        val shotsOnTarget = cur?.shotsOnTarget ?: eventShotsOnTarget
        val totalShots = cur?.shots ?: shotsOnTarget
        val effectiveGoals = cur?.goals ?: evGoals
        val effectiveAssists = cur?.assists ?: 0
        val effectiveSaves = cur?.saves ?: 0
        val effectiveTackles = cur?.tackles ?: 0
        val effectivePasses = cur?.accuratePasses ?: 0
        val effectiveConceded = cur?.goalsConceded ?: 0
        val effectiveYellows = cur?.yellowCards ?: yellows
        val effectiveReds = cur?.redCards ?: reds

        val ratingVal: Double? = if (matchStatus == MatchStatus.PRE) {
            null
        } else {
            val base = if (cur?.starter == false && cur.subbedIn) 6.2 else 6.5
            val raw = base +
                effectiveGoals * 1.1 +
                effectiveAssists * 0.7 +
                shotsOnTarget * 0.25 +
                (totalShots - shotsOnTarget).coerceAtLeast(0) * 0.08 +
                effectiveSaves * 0.30 +
                effectiveTackles * 0.15 +
                (effectivePasses * 0.015).coerceAtMost(0.5) -
                effectiveYellows * 0.35 -
                effectiveReds * 1.4 -
                if (isGk) effectiveConceded * 0.25 else 0.0
            raw.coerceIn(4.5, 9.9)
        }
        val ratingText = ratingVal?.let { String.format(Locale.US, "%.1f", it) } ?: "--"

        nodes += HorizontalPitchNode(
            player = player,
            isHome = isHome,
            baseX = if (isHome) x.coerceIn(0.05f, 0.39f) else x.coerceIn(0.61f, 0.95f),
            baseY = y.coerceIn(0.11f, 0.89f),
            isGoalkeeper = isGk,
            accent = accent,
            goals = effectiveGoals,
            yellowCards = effectiveYellows,
            redCards = effectiveReds,
            isEventInvolved = (activeEvent?.isHome == isHome || activeEvent?.teamId.isNullOrBlank()) &&
                isInvolvedInActiveEvent(player.name),
            liveRatingText = ratingText,
            liveRatingValue = ratingVal,
            shotsOnTarget = shotsOnTarget,
            minutesPlayed = minutesPlayed
        )
    }

    // Goalkeeper anchor inside own 6-yard area
    addNode(goalkeeper, if (isHome) 0.055f else 0.945f, 0.50f, isGk = true)

    if (lines.isNotEmpty()) {
        // Strictly keep Home players in left half (0.145..0.375) and Away players in right half (0.625..0.855)
        val defX = if (isHome) 0.145f else 0.855f
        val attX = if (isHome) 0.375f else 0.625f
        var cursor = 0

        lines.forEachIndexed { lineIdx, count ->
            val depthFrac = if (lines.size == 1) 0.5f else lineIdx.toFloat() / (lines.size - 1).toFloat()
            val x = defX + (attX - defX) * depthFrac
            val rowPlayers = outfield.subList(cursor, (cursor + count).coerceAtMost(outfield.size))
            cursor += rowPlayers.size

            val rowSize = rowPlayers.size
            rowPlayers.forEachIndexed { idx, p ->
                val rawY = if (rowSize == 1) {
                    0.50f
                } else {
                    val margin = when (rowSize) {
                        2 -> 0.30f
                        3 -> 0.19f
                        4 -> 0.135f
                        else -> 0.11f
                    }
                    margin + (1f - 2f * margin) * (idx.toFloat() / (rowSize - 1).toFloat())
                }
                val finalY = if (isHome) rawY else (1f - rawY)
                addNode(p, x, finalY, isGk = false)
            }
        }
    }

    return nodes
}

private fun resolveBallCarrierNode(
    playerNodes: List<HorizontalPitchNode>,
    activeEvent: MatchEvent?,
    isHomeAttacking: Boolean,
    match: FootballMatch
): HorizontalPitchNode? {
    val activePlayerName = activeEvent?.playerName?.trim().orEmpty()
    val preferredSideIsHome = when {
        activeEvent != null && activeEvent.teamId.isNotBlank() -> activeEvent.isHome
        else -> isHomeAttacking
    }
    val preferredAccent = if (preferredSideIsHome) TurfEmerald else TacticalCyan

    if (activePlayerName.isNotBlank()) {
        val exactNode = playerNodes.firstOrNull { node ->
            node.isEventInvolved && node.isHome == preferredSideIsHome
        } ?: playerNodes.firstOrNull { node ->
            node.isEventInvolved
        }
        if (exactNode != null) return exactNode

        val activeLower = activePlayerName.lowercase()
        val activeLast = activeLower.split(" ", "-").lastOrNull { it.length >= 4 }.orEmpty()
        val matchingNode = playerNodes
            .sortedByDescending { it.isHome == preferredSideIsHome }
            .firstOrNull { node ->
                val pLower = node.player.name.trim().lowercase()
                pLower.isNotBlank() && (
                    pLower == activeLower ||
                        pLower.contains(activeLower) ||
                        activeLower.contains(pLower) ||
                        (activeLast.isNotEmpty() && pLower.contains(activeLast))
                    )
            }
        if (matchingNode != null) return matchingNode

        val roster = if (preferredSideIsHome) match.homePlayers else match.awayPlayers
        val rosterMatch = roster.firstOrNull { fp ->
            val fLower = fp.name.trim().lowercase()
            val sLower = fp.shortName.trim().lowercase()
            fLower == activeLower ||
                sLower == activeLower ||
                fLower.contains(activeLower) ||
                activeLower.contains(fLower) ||
                (activeLast.isNotEmpty() && fLower.contains(activeLast))
        }
        val fallbackElapsed = when (match.status) {
            MatchStatus.PRE -> 0
            MatchStatus.POST -> match.currentMinute.coerceAtLeast(90)
            MatchStatus.LIVE -> match.currentMinute.coerceAtLeast(1)
        }
        if (rosterMatch != null) {
            val cur = rosterMatch.currentMatchStats
            val shotsOn = cur?.shotsOnTarget ?: if (activeEvent?.kind in setOf(EventKind.SHOT, EventKind.GOAL, EventKind.PENALTY_GOAL)) 1 else 0
            val goalsCount = cur?.goals ?: if (activeEvent?.kind in setOf(EventKind.GOAL, EventKind.PENALTY_GOAL)) 1 else 0
            val rating = if (match.status == MatchStatus.PRE) {
                null
            } else {
                (6.4 + goalsCount * 1.1 + shotsOn * 0.25 + (cur?.assists ?: 0) * 0.7).coerceIn(4.5, 9.9)
            }
            return HorizontalPitchNode(
                player = LineupPlayer(
                    name = rosterMatch.shortName.ifBlank { rosterMatch.name },
                    jersey = rosterMatch.jersey,
                    position = rosterMatch.position,
                    isStarter = false
                ),
                isHome = preferredSideIsHome,
                baseX = if (preferredSideIsHome) 0.375f else 0.625f,
                baseY = 0.50f,
                isGoalkeeper = horizontalRoleTier(rosterMatch.position) == 0,
                accent = preferredAccent,
                goals = goalsCount,
                yellowCards = cur?.yellowCards ?: 0,
                redCards = cur?.redCards ?: 0,
                isEventInvolved = true,
                liveRatingText = rating?.let { String.format(Locale.US, "%.1f", it) } ?: "--",
                liveRatingValue = rating,
                shotsOnTarget = shotsOn,
                minutesPlayed = fallbackElapsed
            )
        }

        val isGoalOrShot = activeEvent?.kind in setOf(EventKind.GOAL, EventKind.PENALTY_GOAL, EventKind.SHOT)
        val rating = if (match.status == MatchStatus.PRE) null else if (activeEvent?.kind in setOf(EventKind.GOAL, EventKind.PENALTY_GOAL)) 7.8 else 6.8
        return HorizontalPitchNode(
            player = LineupPlayer(
                name = activePlayerName,
                jersey = "",
                position = "DEL",
                isStarter = true
            ),
            isHome = preferredSideIsHome,
            baseX = if (preferredSideIsHome) 0.375f else 0.625f,
            baseY = 0.50f,
            isGoalkeeper = false,
            accent = preferredAccent,
            goals = if (activeEvent?.kind in setOf(EventKind.GOAL, EventKind.PENALTY_GOAL)) 1 else 0,
            yellowCards = if (activeEvent?.kind == EventKind.YELLOW_CARD) 1 else 0,
            redCards = if (activeEvent?.kind == EventKind.RED_CARD) 1 else 0,
            isEventInvolved = true,
            liveRatingText = rating?.let { String.format(Locale.US, "%.1f", it) } ?: "--",
            liveRatingValue = rating,
            shotsOnTarget = if (isGoalOrShot) 1 else 0,
            minutesPlayed = fallbackElapsed
        )
    }

    val attackingOutfield = playerNodes.filter { it.isHome == isHomeAttacking && !it.isGoalkeeper }
    val bestAttacker = attackingOutfield.maxByOrNull { node ->
        val forwardBias = if (node.isHome) node.baseX else (1f - node.baseX)
        node.goals * 10f + node.shotsOnTarget * 3f + forwardBias * 5f + (node.liveRatingValue?.toFloat() ?: 0f) * 0.5f
    }
    return bestAttacker
        ?: playerNodes.firstOrNull { it.isHome == isHomeAttacking }
        ?: playerNodes.firstOrNull { !it.isGoalkeeper }
}

private fun defaultFormationPlaceholders(): List<LineupPlayer> = listOf(
    LineupPlayer("POR", "1", "POR", true),
    LineupPlayer("LTI", "3", "DEF", true),
    LineupPlayer("DFC", "4", "DEF", true),
    LineupPlayer("DFC", "5", "DEF", true),
    LineupPlayer("LTD", "2", "DEF", true),
    LineupPlayer("MC", "6", "MED", true),
    LineupPlayer("MC", "8", "MED", true),
    LineupPlayer("MCO", "10", "MED", true),
    LineupPlayer("EXI", "11", "DEL", true),
    LineupPlayer("DC", "9", "DEL", true),
    LineupPlayer("EXD", "7", "DEL", true)
)

private fun resolveEventColor(event: MatchEvent?): Color = when (event?.kind) {
    EventKind.GOAL, EventKind.PENALTY_GOAL -> TurfEmerald
    EventKind.OWN_GOAL, EventKind.RED_CARD -> LiveCrimson
    EventKind.YELLOW_CARD, EventKind.OFFSIDE -> AmberGold
    EventKind.SHOT, EventKind.CORNER -> TacticalCyan
    else -> when {
        event != null && PlayByPlayTranslator.isSoccerDangerousAttack(event.detailText) ->
            if (event.isHome) TurfEmerald else TacticalCyan
        event?.isHome == false -> TacticalCyan
        else -> TurfEmerald
    }
}

private enum class LiveRadarPauseState {
    PLAYING,
    HALFTIME,
    EXTRA_TIME_END,
    PENALTY_SHOOTOUT
}

private fun isGenericOrPeriodStatusEvent(event: MatchEvent): Boolean {
    val combined = "${event.detailText} ${event.playerName}".lowercase(Locale.ROOT)
    val periodMarkers = listOf(
        "first half begins", "first half ends",
        "second half begins", "second half ends",
        "extra time begins", "extra time ends",
        "extra time first half", "extra time second half",
        "end of extra time", "penalty shootout",
        "match begins", "match ends", "kickoff", "kick-off",
        "halftime", "half time", "full time",
        "comienza el 1", "comienza el 2", "comienza el tiempo",
        "fin del 1", "fin del 2", "fin del tiempo", "fin del partido",
        "finaliza el 1", "finaliza el 2", "finaliza el tiempo",
        "medio tiempo", "entretiempo", "tanda de penales", "inicio del partido"
    )
    return periodMarkers.any { it in combined }
}

private fun resolveLiveRadarPauseState(match: FootballMatch, events: List<MatchEvent>): LiveRadarPauseState {
    if (match.status != MatchStatus.LIVE) return LiveRadarPauseState.PLAYING

    val latestEvent = events.firstOrNull()
    val combinedStatus = "${match.clockDisplay} ${match.statusDetail}".lowercase(Locale.ROOT)
    val latestEvText = latestEvent?.detailText?.lowercase(Locale.ROOT).orEmpty()

    // 1. Tanda de Penales (prioridad más alta si el feed indica penales/shootout)
    val statusSaysPenalties =
        combinedStatus.contains("penalty shootout") ||
        combinedStatus.contains("tanda de penales") ||
        combinedStatus.contains("shootout") ||
        combinedStatus.contains("penales") ||
        combinedStatus.contains("penalties") ||
        Regex("\\bpen\\.?\\b").containsMatchIn(combinedStatus)
    val eventSaysPenalties =
        latestEvText.contains("penalty shootout") ||
        latestEvText.contains("tanda de penales") ||
        latestEvText.contains("shootout") ||
        (latestEvText.contains("penales") && (latestEvText.contains("comienza") || latestEvText.contains("inicio") || latestEvText.contains("tanda")))
    if (statusSaysPenalties || eventSaysPenalties) {
        return LiveRadarPauseState.PENALTY_SHOOTOUT
    }

    // 2. Fin del Tiempo Extra (ej. "Extra Time ends" / "Fin del tiempo extra")
    val statusSaysEtEnd =
        combinedStatus.contains("extra time ends") ||
        combinedStatus.contains("end of extra time") ||
        combinedStatus.contains("fin del tiempo extra") ||
        combinedStatus.contains("fin tiempo extra") ||
        combinedStatus.contains("fin del 1.er tiempo extra") ||
        combinedStatus.contains("fin del 2.º tiempo extra") ||
        combinedStatus.contains("finaliza el tiempo extra") ||
        Regex("\\baet\\b").containsMatchIn(combinedStatus)
    val eventSaysEtEnd =
        latestEvText.contains("extra time ends") ||
        latestEvText.contains("extra time first half ends") ||
        latestEvText.contains("extra time second half ends") ||
        latestEvText.contains("end of extra time") ||
        latestEvText.contains("fin del tiempo extra") ||
        latestEvText.contains("fin del 1.er tiempo extra") ||
        latestEvText.contains("fin del 2.º tiempo extra") ||
        latestEvText.contains("finaliza el tiempo extra")
    if (statusSaysEtEnd || eventSaysEtEnd) {
        return LiveRadarPauseState.EXTRA_TIME_END
    }

    // 3. Medio Tiempo (HT)
    val statusSaysHt =
        combinedStatus.contains("medio tiempo") ||
        combinedStatus.contains("entretiempo") ||
        combinedStatus.contains("descanso") ||
        combinedStatus.contains("halftime") ||
        combinedStatus.contains("half time") ||
        combinedStatus.contains("finaliza el 1") ||
        combinedStatus.contains("fin del 1") ||
        combinedStatus.contains("fin 1t") ||
        Regex("\\b(ht|mt)\\b").containsMatchIn(combinedStatus)
    if (statusSaysHt) return LiveRadarPauseState.HALFTIME

    if (latestEvent != null && (latestEvent.kind == EventKind.KICKOFF_OR_STATUS || latestEvent.kind == EventKind.OTHER)) {
        val evSaysHt =
            latestEvText.contains("medio tiempo") ||
            latestEvText.contains("entretiempo") ||
            latestEvText.contains("descanso") ||
            latestEvText.contains("halftime") ||
            latestEvText.contains("finaliza el 1") ||
            latestEvText.contains("fin del 1") ||
            latestEvText.contains("termina el primer tiempo") ||
            latestEvText.contains("final del primer tiempo") ||
            latestEvText.contains("first half ends")
        if (evSaysHt) return LiveRadarPauseState.HALFTIME
    }

    return LiveRadarPauseState.PLAYING
}

private fun resolveActionBadge(
    event: MatchEvent?,
    match: FootballMatch,
    pauseState: LiveRadarPauseState = LiveRadarPauseState.PLAYING
): String? {
    when (pauseState) {
        LiveRadarPauseState.PENALTY_SHOOTOUT -> {
            val detailSp = event?.detailText?.let { PlayByPlayTranslator.translateSoccerSentence(it) }.orEmpty()
            return if (detailSp.isNotBlank() && !detailSp.equals("Tanda de penales", ignoreCase = true)) {
                "🎯 Tanda de Penales • $detailSp"
            } else {
                "🎯 Tanda de Penales • Definición desde los 11 pasos"
            }
        }
        LiveRadarPauseState.EXTRA_TIME_END -> {
            val detailSp = event?.detailText?.let { PlayByPlayTranslator.translateSoccerSentence(it) }.orEmpty()
            return if (detailSp.isNotBlank()) {
                "⏸️ $detailSp"
            } else {
                "⏸️ Fin del tiempo extra • Esperando definición"
            }
        }
        LiveRadarPauseState.HALFTIME -> {
            return "⏸️ Medio Tiempo • Esperando inicio del 2.º tiempo"
        }
        LiveRadarPauseState.PLAYING -> Unit
    }
    if (event == null) {
        return if (match.status == MatchStatus.LIVE) "⚡ Siguiendo ataque en vivo (${match.clockDisplay})" else null
    }
    val translatedDetail = PlayByPlayTranslator.translateSoccerSentence(event.detailText).trim()
    val teamAbbr = if (event.kind == EventKind.KICKOFF_OR_STATUS && event.teamId.isBlank()) {
        ""
    } else if (event.isHome) {
        "${match.homeTeam.abbreviation} • "
    } else {
        "${match.awayTeam.abbreviation} • "
    }
    val actionHeader = when (event.kind) {
        EventKind.GOAL -> "⚽ ${teamAbbr}¡GOL! (${event.minuteDisplay})"
        EventKind.PENALTY_GOAL -> "⚽ ${teamAbbr}¡GOL DE PENAL! (${event.minuteDisplay})"
        EventKind.OWN_GOAL -> "🔴 ${teamAbbr}Autogol (${event.minuteDisplay})"
        EventKind.SHOT -> if (PlayByPlayTranslator.isSoccerShotOnTarget(translatedDetail)) {
            "🎯 ${teamAbbr}Tiro al arco (${event.minuteDisplay})"
        } else {
            "🎯 ${teamAbbr}Remate peligroso (${event.minuteDisplay})"
        }
        EventKind.CORNER -> "🚩 ${teamAbbr}Tiro de esquina (${event.minuteDisplay})"
        EventKind.YELLOW_CARD -> "🟨 ${teamAbbr}Tarjeta Amarilla (${event.minuteDisplay})"
        EventKind.RED_CARD -> "🟥 ${teamAbbr}Tarjeta Roja (${event.minuteDisplay})"
        EventKind.OFFSIDE -> "🏳️ ${teamAbbr}Fuera de Juego (${event.minuteDisplay})"
        EventKind.SUBSTITUTION -> "🔄 ${teamAbbr}Cambio (${event.minuteDisplay})"
        EventKind.VAR -> "📺 VAR (${event.minuteDisplay})"
        EventKind.FOUL -> if (PlayByPlayTranslator.isSoccerDangerousAttack(translatedDetail)) {
            "⚡ ${teamAbbr}Tiro libre peligroso (${event.minuteDisplay})"
        } else {
            "⚠️ ${teamAbbr}Falta (${event.minuteDisplay})"
        }
        EventKind.KICKOFF_OR_STATUS -> return translatedDetail.ifBlank { "Estado del partido" }
        else -> if (PlayByPlayTranslator.isSoccerDangerousAttack(translatedDetail)) {
            "⚡ ${teamAbbr}Ataque peligroso (${event.minuteDisplay})"
        } else {
            "⚡ ${teamAbbr}${event.minuteDisplay}"
        }
    }
    val playerPrefix = if (event.playerName.isNotBlank() && !translatedDetail.contains(event.playerName, ignoreCase = true)) {
        "${event.playerName} — "
    } else {
        ""
    }
    return if (translatedDetail.isNotBlank()) "$actionHeader: $playerPrefix$translatedDetail" else actionHeader
}

private fun computeBuildUpOrigin(
    event: MatchEvent?,
    previousEvent: MatchEvent?,
    homePossession: Float
): Pair<Float, Float> {
    if (event == null) {
        val px = (0.5f + ((homePossession - 50f) / 100f) * 0.25f).coerceIn(0.35f, 0.65f)
        return px to 0.5f
    }
    if (event.kind == EventKind.CORNER) {
        val cx = if (event.isHome) 0.96f else 0.04f
        val cy = if (abs(event.minuteValue) % 2 == 0) 0.06f else 0.94f
        return cx to cy
    }
    if (event.kind == EventKind.PENALTY_GOAL) {
        val px = if (event.isHome) 0.885f else 0.115f
        return px to 0.50f
    }
    if (previousEvent != null && previousEvent.isHome == event.isHome &&
        (event.minuteValue - previousEvent.minuteValue) in 0..3
    ) {
        return computePitchCoordinates(previousEvent, homePossession)
    }
    val buildX = if (event.isHome) 0.64f else 0.36f
    val hashY = ((abs(event.id.hashCode()) % 5) - 2) * 0.11f
    return buildX to (0.50f + hashY).coerceIn(0.22f, 0.78f)
}

private fun computePitchCoordinates(
    event: MatchEvent?,
    homePossession: Float
): Pair<Float, Float> {
    if (event == null) {
        val possX = (0.5f + ((homePossession - 50f) / 100f) * 0.45f).coerceIn(0.25f, 0.75f)
        return possX to 0.5f
    }

    val hashOffsetY = ((abs(event.id.hashCode()) % 7) - 3) * 0.08f
    val isHomeAttack = event.isHome

    return when (event.kind) {
        EventKind.GOAL, EventKind.PENALTY_GOAL -> {
            val x = if (isHomeAttack) 0.945f else 0.055f
            x to (0.50f + hashOffsetY * 0.22f)
        }
        EventKind.OWN_GOAL -> {
            val x = if (isHomeAttack) 0.055f else 0.945f
            x to 0.50f
        }
        EventKind.SHOT -> {
            val x = if (isHomeAttack) 0.84f else 0.16f
            x to (0.50f + hashOffsetY).coerceIn(0.24f, 0.76f)
        }
        EventKind.CORNER -> {
            val x = if (isHomeAttack) 0.90f else 0.10f
            x to (0.50f + hashOffsetY * 0.5f).coerceIn(0.32f, 0.68f)
        }
        EventKind.OFFSIDE -> {
            val x = if (isHomeAttack) 0.74f else 0.26f
            x to (0.50f + hashOffsetY).coerceIn(0.20f, 0.80f)
        }
        EventKind.YELLOW_CARD, EventKind.RED_CARD, EventKind.FOUL -> {
            val isDangerFoul = event.kind == EventKind.FOUL &&
                PlayByPlayTranslator.isSoccerDangerousAttack(event.detailText)
            val x = when {
                isDangerFoul -> if (isHomeAttack) 0.76f else 0.24f
                else -> if (isHomeAttack) 0.43f else 0.57f
            }
            x to (0.50f + hashOffsetY * 1.1f).coerceIn(0.18f, 0.82f)
        }
        EventKind.SUBSTITUTION -> {
            val x = if (isHomeAttack) 0.46f else 0.54f
            x to 0.94f
        }
        else -> {
            val isDangerous = PlayByPlayTranslator.isSoccerDangerousAttack(event.detailText)
            val possX = when {
                isDangerous -> if (isHomeAttack) 0.78f else 0.22f
                else -> if (isHomeAttack) 0.60f else 0.40f
            }
            possX to (0.50f + hashOffsetY * 0.8f).coerceIn(0.22f, 0.78f)
        }
    }
}
