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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.EventKind
import com.example.data.FootballMatch
import com.example.data.MatchEvent
import com.example.data.MatchStatus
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
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun LiveGraphicalPitchScreen(
    match: FootballMatch,
    selectedEventIndex: Int,
    onSelectEventIndex: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val events = match.events
    val activeEvent = events.getOrNull(selectedEventIndex)
    val previousEvent = events.getOrNull(selectedEventIndex + 1)

    var isAutoReplaying by remember(match.id) { mutableStateOf(false) }

    LaunchedEffect(isAutoReplaying, selectedEventIndex, events.size) {
        if (isAutoReplaying && events.isNotEmpty()) {
            delay(2200L)
            val nextIdx = if (selectedEventIndex > 0) selectedEventIndex - 1 else events.lastIndex
            onSelectEventIndex(nextIdx)
        } else if (isAutoReplaying && events.isEmpty()) {
            isAutoReplaying = false
        }
    }

    val homePossession = match.stats.firstOrNull { it.key == "possessionPct" }?.homeValue ?: 50f
    val awayPossession = match.stats.firstOrNull { it.key == "possessionPct" }?.awayValue ?: 50f
    val homeShots = match.stats.firstOrNull { it.key == "shotsOnTarget" }?.homeValue?.toInt() ?: 0
    val awayShots = match.stats.firstOrNull { it.key == "shotsOnTarget" }?.awayValue?.toInt() ?: 0
    val homeCorners = match.stats.firstOrNull { it.key == "wonCorners" }?.homeValue?.toInt() ?: 0
    val awayCorners = match.stats.firstOrNull { it.key == "wonCorners" }?.awayValue?.toInt() ?: 0

    val (targetX, targetY) = computePitchCoordinates(activeEvent, homePossession)
    val (originX, originY) = computeBuildUpOrigin(activeEvent, previousEvent, homePossession)

    val animatedBallX by animateFloatAsState(
        targetValue = targetX,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.72f),
        label = "ballX"
    )
    val animatedBallY by animateFloatAsState(
        targetValue = targetY,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.72f),
        label = "ballY"
    )
    val animatedOriginX by animateFloatAsState(
        targetValue = originX,
        animationSpec = spring(stiffness = Spring.StiffnessLow, dampingRatio = 0.8f),
        label = "originX"
    )
    val animatedOriginY by animateFloatAsState(
        targetValue = originY,
        animationSpec = spring(stiffness = Spring.StiffnessLow, dampingRatio = 0.8f),
        label = "originY"
    )
    val animatedPossRatio by animateFloatAsState(
        targetValue = (homePossession / (homePossession + awayPossession).coerceAtLeast(1f)).coerceIn(0.22f, 0.78f),
        animationSpec = tween(550),
        label = "possRatio"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "livePitchEffects")
    val pulseProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulseProgress"
    )
    val dashPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = -36f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "dashPhase"
    )

    val actionAccent = resolveEventColor(activeEvent)
    val actionTitleBadge = resolveActionBadge(activeEvent, match)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("live_graphical_pitch_panel"),
        shape = MaterialTheme.shapes.large,
        color = CarbonSurface,
        border = BorderStroke(
            1.2.dp,
            if (match.status == MatchStatus.LIVE) LiveCrimson.copy(alpha = 0.48f) else BorderSubtle
        ),
        tonalElevation = 4.dp
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Broadcast Header Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    val badgeColor = when (match.status) {
                        MatchStatus.LIVE -> LiveCrimson
                        MatchStatus.POST -> TurfEmerald
                        MatchStatus.PRE -> TacticalCyan
                    }
                    Box(contentAlignment = Alignment.Center) {
                        if (match.status == MatchStatus.LIVE) {
                            Box(
                                modifier = Modifier
                                    .size((10 + 8 * pulseProgress).dp)
                                    .clip(CircleShape)
                                    .background(LiveCrimson.copy(alpha = (1f - pulseProgress) * 0.45f))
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
                            MatchStatus.LIVE -> "RADAR TÁCTICO EN VIVO • ${match.clockDisplay}"
                            MatchStatus.POST -> "REPLAY TÁCTICO DEL PARTIDO"
                            MatchStatus.PRE -> "VISOR TÁCTICO • PREVIA"
                        },
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (events.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (isAutoReplaying) TurfEmerald.copy(alpha = 0.2f) else CarbonElevated,
                        border = BorderStroke(
                            0.75.dp,
                            if (isAutoReplaying) TurfEmerald.copy(alpha = 0.6f) else BorderSubtle
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { isAutoReplaying = !isAutoReplaying }
                            .testTag("pitch_autoplay_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isAutoReplaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (isAutoReplaying) "Pausar replay" else "Reproducir jugadas",
                                tint = if (isAutoReplaying) TurfEmerald else TacticalCyan,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = if (isAutoReplaying) "Pausar" else "Replay",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (isAutoReplaying) TurfEmerald else TacticalCyan
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Side Direction & Territory Strip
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
                        text = "${match.homeTeam.abbreviation} (${homePossession.toInt()}%)",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = TurfEmerald
                    )
                }
                Text(
                    text = "Ataque ▶  |  ◀ Ataque",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "(${awayPossession.toInt()}%) ${match.awayTeam.abbreviation}",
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

            // High-Contrast Tactical Stadium Canvas
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.64f)
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.5.dp, BorderSubtle, RoundedCornerShape(16.dp))
                    .background(PitchObsidian)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val padX = w * 0.042f
                    val padY = h * 0.068f
                    val fieldW = w - padX * 2f
                    val fieldH = h - padY * 2f

                    // 1. Stadium Outer Grass Apron & Floodlight Corner Glow
                    drawRect(
                        color = Color(0xFF0A1611),
                        topLeft = Offset.Zero,
                        size = size
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.White.copy(alpha = 0.08f), Color.Transparent),
                            center = Offset(0f, 0f),
                            radius = w * 0.45f
                        ),
                        radius = w * 0.45f,
                        center = Offset(0f, 0f)
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.White.copy(alpha = 0.08f), Color.Transparent),
                            center = Offset(w, 0f),
                            radius = w * 0.45f
                        ),
                        radius = w * 0.45f,
                        center = Offset(w, 0f)
                    )

                    // 2. 10 Alternating Mowed Turf Stripes
                    val stripeCount = 10
                    val stripeW = fieldW / stripeCount
                    for (i in 0 until stripeCount) {
                        drawRect(
                            color = if (i % 2 == 0) PitchTurfDark else PitchTurfLight,
                            topLeft = Offset(padX + i * stripeW, padY),
                            size = Size(stripeW + 1f, fieldH)
                        )
                    }

                    // 3. Territorial Possession Heat Overlay
                    val splitX = padX + fieldW * animatedPossRatio
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                TurfEmerald.copy(alpha = 0.24f),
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
                                TacticalCyan.copy(alpha = 0.24f)
                            ),
                            startX = splitX,
                            endX = padX + fieldW
                        ),
                        topLeft = Offset(padX, padY),
                        size = Size(fieldW, fieldH)
                    )

                    // 4. Attacking Danger Zone Spotlight when an attack/shot/goal/corner is active
                    if (activeEvent != null && (
                            activeEvent.kind == EventKind.GOAL ||
                                activeEvent.kind == EventKind.PENALTY_GOAL ||
                                activeEvent.kind == EventKind.SHOT ||
                                activeEvent.kind == EventKind.CORNER
                            )
                    ) {
                        val isHomeAttackingRight = activeEvent.isHome
                        val zoneStartX = if (isHomeAttackingRight) padX + fieldW * 0.68f else padX
                        val zoneEndX = if (isHomeAttackingRight) padX + fieldW else padX + fieldW * 0.32f
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = if (isHomeAttackingRight) {
                                    listOf(Color.Transparent, actionAccent.copy(alpha = 0.28f))
                                } else {
                                    listOf(actionAccent.copy(alpha = 0.28f), Color.Transparent)
                                },
                                startX = zoneStartX,
                                endX = zoneEndX
                            ),
                            topLeft = Offset(zoneStartX, padY),
                            size = Size(fieldW * 0.32f, fieldH)
                        )
                    }

                    // 5. Crisp White Pitch Markings + Penalty Arcs + Corner Arcs + Goal Nets
                    drawPitchMarkings(padX, padY, fieldW, fieldH)

                    // 6. Tactical Formation Player Nodes (shifted subtly by possession/attack side)
                    val ballShift = ((animatedBallX - 0.5f) * 0.10f).coerceIn(-0.08f, 0.08f)
                    drawTacticalPlayers(
                        padX = padX,
                        padY = padY,
                        fieldW = fieldW,
                        fieldH = fieldH,
                        ballShift = ballShift,
                        isHomeActive = activeEvent?.isHome,
                        pulseProgress = pulseProgress
                    )

                    // 7. Historical Key Event Markers (Goals, Cards, Corners)
                    drawHistoricalEventPins(
                        events = events,
                        homePossession = homePossession,
                        padX = padX,
                        padY = padY,
                        fieldW = fieldW,
                        fieldH = fieldH
                    )

                    // 8. Active Event Visuals: Curved Trajectory, Shot Cone, Cards, Goal Shockwave, Ball
                    val activeOffset = Offset(
                        x = padX + fieldW * animatedBallX,
                        y = padY + fieldH * animatedBallY
                    )
                    val originOffset = Offset(
                        x = padX + fieldW * animatedOriginX,
                        y = padY + fieldH * animatedOriginY
                    )

                    drawActiveEventOverlay(
                        activeEvent = activeEvent,
                        originOffset = originOffset,
                        activeOffset = activeOffset,
                        padX = padX,
                        padY = padY,
                        fieldW = fieldW,
                        fieldH = fieldH,
                        actionAccent = actionAccent,
                        pulseProgress = pulseProgress,
                        dashPhase = dashPhase,
                        isLive = match.status == MatchStatus.LIVE
                    )
                }

                // Top-Center Floating Score Pill
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 6.dp),
                    shape = RoundedCornerShape(999.dp),
                    color = PitchObsidian.copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, BorderSubtle)
                ) {
                    val scoreText = if (match.status == MatchStatus.PRE) {
                        "${match.homeTeam.abbreviation} vs ${match.awayTeam.abbreviation}"
                    } else {
                        "${match.homeTeam.abbreviation}  ${match.homeTeam.score ?: 0} : ${match.awayTeam.score ?: 0}  ${match.awayTeam.abbreviation}"
                    }
                    Text(
                        text = scoreText,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp)
                    )
                }

                // Floating Action Callout Badge at Bottom-Center of Canvas
                androidx.compose.animation.AnimatedVisibility(
                    visible = actionTitleBadge != null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 7.dp)
                ) {
                    actionTitleBadge?.let { label ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = PitchObsidian.copy(alpha = 0.90f),
                            border = BorderStroke(1.dp, actionAccent.copy(alpha = 0.8f))
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = actionAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            // Live Possession & Momentum Bar Strip directly under the pitch
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Posesión",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(TacticalCyan.copy(alpha = 0.85f))
                ) {
                    LinearProgressIndicator(
                        progress = { animatedPossRatio },
                        modifier = Modifier.fillMaxSize(),
                        color = TurfEmerald,
                        trackColor = Color.Transparent
                    )
                }
                Text(
                    text = "Arco $homeShots-$awayShots • Esq $homeCorners-$awayCorners",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(8.dp))

            // Interactive Event Replay / Live Action Ticker Strip
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = CarbonElevated,
                border = BorderStroke(1.dp, actionAccent.copy(alpha = if (activeEvent != null) 0.45f else 0.15f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            isAutoReplaying = false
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
                            val minLabel = activeEvent.minuteDisplay.ifBlank { "${activeEvent.minuteValue}'" }
                            Text(
                                text = "$minLabel • $sideTag (${selectedEventIndex + 1}/${events.size})",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = when {
                                    isNeutralStatus -> MaterialTheme.colorScheme.onSurfaceVariant
                                    activeEvent.isHome -> TurfEmerald
                                    else -> TacticalCyan
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    if (activeEvent.playerName.isNotBlank()) {
                                        append(activeEvent.playerName)
                                        append(" — ")
                                    }
                                    append(activeEvent.detailText)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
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
                                        "Siguiendo posesión y ritmo de juego en vivo"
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
                            isAutoReplaying = false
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
        }
    }
}

private fun DrawScope.drawPitchMarkings(
    padX: Float,
    padY: Float,
    fieldW: Float,
    fieldH: Float
) {
    val lineStroke = Stroke(width = 2.3f)
    val lineColor = PitchLineWhite.copy(alpha = 0.85f)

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
        strokeWidth = 2.2f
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

    // Penalty spots & Penalty Box Arcs ("La Media Luna")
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

    // Left Goal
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

    // Right Goal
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

private fun DrawScope.drawTacticalPlayers(
    padX: Float,
    padY: Float,
    fieldW: Float,
    fieldH: Float,
    ballShift: Float,
    isHomeActive: Boolean?,
    pulseProgress: Float
) {
    // Clean 4-3-3 tactical shape positions normalized [0..1]
    val homeNodes = listOf(
        0.045f to 0.50f, // GK
        0.19f to 0.17f, 0.17f to 0.39f, 0.17f to 0.61f, 0.19f to 0.83f, // DEF
        0.34f to 0.27f, 0.31f to 0.50f, 0.34f to 0.73f, // MID
        0.47f to 0.19f, 0.49f to 0.50f, 0.47f to 0.81f  // FWD
    )
    val awayNodes = homeNodes.map { (x, y) -> (1f - x) to y }

    homeNodes.forEachIndexed { idx, (nx, ny) ->
        val shiftedX = if (idx == 0) nx else (nx + ballShift).coerceIn(0.08f, 0.88f)
        val pos = Offset(padX + fieldW * shiftedX, padY + fieldH * ny)
        val alpha = if (isHomeActive == true) 0.92f else 0.55f
        drawCircle(color = PitchObsidian.copy(alpha = 0.85f), radius = 6.2f, center = pos)
        drawCircle(color = TurfEmerald.copy(alpha = alpha), radius = 4.5f, center = pos)
        if (isHomeActive == true && idx >= 8) {
            drawCircle(
                color = TurfEmerald.copy(alpha = (1f - pulseProgress) * 0.22f),
                radius = 7f + 4f * pulseProgress,
                center = pos
            )
        }
    }

    awayNodes.forEachIndexed { idx, (nx, ny) ->
        val shiftedX = if (idx == 0) nx else (nx + ballShift).coerceIn(0.12f, 0.92f)
        val pos = Offset(padX + fieldW * shiftedX, padY + fieldH * ny)
        val alpha = if (isHomeActive == false) 0.92f else 0.55f
        drawCircle(color = PitchObsidian.copy(alpha = 0.85f), radius = 6.2f, center = pos)
        drawCircle(color = TacticalCyan.copy(alpha = alpha), radius = 4.5f, center = pos)
        if (isHomeActive == false && idx >= 8) {
            drawCircle(
                color = TacticalCyan.copy(alpha = (1f - pulseProgress) * 0.22f),
                radius = 7f + 4f * pulseProgress,
                center = pos
            )
        }
    }
}

private fun DrawScope.drawHistoricalEventPins(
    events: List<MatchEvent>,
    homePossession: Float,
    padX: Float,
    padY: Float,
    fieldW: Float,
    fieldH: Float
) {
    events.filter {
        it.kind == EventKind.GOAL ||
            it.kind == EventKind.PENALTY_GOAL ||
            it.kind == EventKind.OWN_GOAL ||
            it.kind == EventKind.RED_CARD ||
            it.kind == EventKind.YELLOW_CARD
    }.take(12).forEach { ev ->
        val (ex, ey) = computePitchCoordinates(ev, homePossession)
        val pinPos = Offset(padX + fieldW * ex, padY + fieldH * ey)
        when (ev.kind) {
            EventKind.YELLOW_CARD, EventKind.RED_CARD -> {
                val cardCol = if (ev.kind == EventKind.RED_CARD) LiveCrimson else AmberGold
                drawRoundRect(
                    color = cardCol.copy(alpha = 0.85f),
                    topLeft = Offset(pinPos.x - 4f, pinPos.y - 5.5f),
                    size = Size(8f, 11f),
                    cornerRadius = CornerRadius(2f, 2f)
                )
            }
            else -> {
                val goalCol = if (ev.kind == EventKind.OWN_GOAL) LiveCrimson else if (ev.isHome) TurfEmerald else TacticalCyan
                drawCircle(color = goalCol.copy(alpha = 0.35f), radius = 10f, center = pinPos)
                drawCircle(color = goalCol, radius = 4.5f, center = pinPos)
            }
        }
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
    isLive: Boolean
) {
    // Curved pass / shot / cross arc from origin to target
    if (activeEvent != null && (
            activeEvent.kind == EventKind.GOAL ||
                activeEvent.kind == EventKind.PENALTY_GOAL ||
                activeEvent.kind == EventKind.SHOT ||
                activeEvent.kind == EventKind.CORNER
            )
    ) {
        val midX = (originOffset.x + activeOffset.x) / 2f
        val arcLift = if (activeEvent.kind == EventKind.CORNER) -fieldH * 0.22f else -fieldH * 0.14f
        val controlPt = Offset(midX, ((originOffset.y + activeOffset.y) / 2f + arcLift).coerceIn(padY, padY + fieldH))

        val curvePath = Path().apply {
            moveTo(originOffset.x, originOffset.y)
            quadraticTo(controlPt.x, controlPt.y, activeOffset.x, activeOffset.y)
        }
        drawPath(
            path = curvePath,
            color = actionAccent.copy(alpha = 0.26f),
            style = Stroke(width = 6f, cap = StrokeCap.Round)
        )
        drawPath(
            path = curvePath,
            color = actionAccent.copy(alpha = 0.9f),
            style = Stroke(
                width = 3f,
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 7f), dashPhase)
            )
        )

        // Shooting / Goal cone toward target goalmouth
        if (activeEvent.kind == EventKind.SHOT || activeEvent.kind == EventKind.GOAL || activeEvent.kind == EventKind.PENALTY_GOAL) {
            val targetGoalX = if (activeEvent.isHome) padX + fieldW else padX
            val goalTopY = padY + fieldH * 0.41f
            val goalBotY = padY + fieldH * 0.59f
            val shotOrigin = if (activeEvent.kind == EventKind.SHOT) activeOffset else originOffset
            val conePath = Path().apply {
                moveTo(shotOrigin.x, shotOrigin.y)
                lineTo(targetGoalX, goalTopY)
                lineTo(targetGoalX, goalBotY)
                close()
            }
            drawPath(
                path = conePath,
                color = actionAccent.copy(alpha = 0.18f)
            )
        }
    }

    // Offside defensive line highlight
    if (activeEvent?.kind == EventKind.OFFSIDE) {
        drawLine(
            color = AmberGold.copy(alpha = 0.75f),
            start = Offset(activeOffset.x, padY),
            end = Offset(activeOffset.x, padY + fieldH),
            strokeWidth = 2.5f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
        )
    }

    // Pulsing radar wave around active zone
    val waveRadius = 12f + 24f * pulseProgress
    val waveAlpha = if (isLive || activeEvent != null) (1f - pulseProgress) * 0.7f else 0.25f
    drawCircle(
        color = actionAccent.copy(alpha = waveAlpha),
        radius = waveRadius,
        center = activeOffset
    )
    drawCircle(
        color = actionAccent.copy(alpha = waveAlpha * 0.55f),
        radius = waveRadius * 1.35f,
        center = activeOffset,
        style = Stroke(width = 1.6f)
    )

    // Action icon / Ball marker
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
            // Soccer ball with crisp dark rim and pentagon core
            drawCircle(color = PitchObsidian, radius = 12.5f, center = activeOffset)
            drawCircle(color = Color.White, radius = 9.5f, center = activeOffset)
            drawCircle(color = actionAccent, radius = 4.6f, center = activeOffset)
            // Subtle soccer ball seam spokes
            for (angleDeg in listOf(0, 72, 144, 216, 288)) {
                val rad = Math.toRadians(angleDeg.toDouble())
                val ex = activeOffset.x + (9.2f * cos(rad)).toFloat()
                val ey = activeOffset.y + (9.2f * sin(rad)).toFloat()
                drawLine(
                    color = PitchObsidian.copy(alpha = 0.55f),
                    start = activeOffset,
                    end = Offset(ex, ey),
                    strokeWidth = 1.4f
                )
            }
        }
    }
}

private fun resolveEventColor(event: MatchEvent?): Color = when (event?.kind) {
    EventKind.GOAL, EventKind.PENALTY_GOAL -> TurfEmerald
    EventKind.OWN_GOAL, EventKind.RED_CARD -> LiveCrimson
    EventKind.YELLOW_CARD, EventKind.OFFSIDE -> AmberGold
    EventKind.SHOT, EventKind.CORNER -> TacticalCyan
    else -> if (event?.isHome == false) TacticalCyan else TurfEmerald
}

private fun resolveActionBadge(event: MatchEvent?, match: FootballMatch): String? {
    if (event == null) return if (match.status == MatchStatus.LIVE) "⚡ Siguiendo juego en vivo" else null
    val teamAbbr = if (event.kind == EventKind.KICKOFF_OR_STATUS && event.teamId.isBlank()) {
        ""
    } else if (event.isHome) {
        "${match.homeTeam.abbreviation} • "
    } else {
        "${match.awayTeam.abbreviation} • "
    }
    return when (event.kind) {
        EventKind.GOAL -> "⚽ ${teamAbbr}¡GOL! (${event.minuteDisplay})"
        EventKind.PENALTY_GOAL -> "⚽ ${teamAbbr}¡GOL DE PENAL! (${event.minuteDisplay})"
        EventKind.OWN_GOAL -> "🔴 ${teamAbbr}Autogol (${event.minuteDisplay})"
        EventKind.SHOT -> "🎯 ${teamAbbr}Remate Peligroso (${event.minuteDisplay})"
        EventKind.CORNER -> "🚩 ${teamAbbr}Tiro de Esquina (${event.minuteDisplay})"
        EventKind.YELLOW_CARD -> "🟨 ${teamAbbr}Tarjeta Amarilla (${event.minuteDisplay})"
        EventKind.RED_CARD -> "🟥 ${teamAbbr}Tarjeta Roja (${event.minuteDisplay})"
        EventKind.OFFSIDE -> "🏳️ ${teamAbbr}Fuera de Juego (${event.minuteDisplay})"
        EventKind.SUBSTITUTION -> "🔄 ${teamAbbr}Sustitución (${event.minuteDisplay})"
        EventKind.VAR -> "📺 Revisión VAR (${event.minuteDisplay})"
        EventKind.KICKOFF_OR_STATUS -> event.detailText.take(36)
        else -> "${teamAbbr}${event.minuteDisplay}"
    }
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
            val x = if (isHomeAttack) 0.82f else 0.18f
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
            val x = if (isHomeAttack) 0.43f else 0.57f
            x to (0.50f + hashOffsetY * 1.1f).coerceIn(0.18f, 0.82f)
        }
        EventKind.SUBSTITUTION -> {
            val x = if (isHomeAttack) 0.46f else 0.54f
            x to 0.94f
        }
        else -> {
            val possX = if (isHomeAttack) 0.60f else 0.40f
            possX to (0.50f + hashOffsetY * 0.8f).coerceIn(0.22f, 0.78f)
        }
    }
}
