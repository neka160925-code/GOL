package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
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
import kotlin.math.abs

@Composable
fun LiveGraphicalPitchScreen(
    match: FootballMatch,
    selectedEventIndex: Int,
    onSelectEventIndex: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val events = match.events
    val activeEvent = events.getOrNull(selectedEventIndex)

    val homePossession = match.stats.firstOrNull { it.key == "possessionPct" }?.homeValue ?: 50f
    val awayPossession = match.stats.firstOrNull { it.key == "possessionPct" }?.awayValue ?: 50f

    val (targetX, targetY) = computePitchCoordinates(activeEvent, homePossession)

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
    val animatedPossRatio by animateFloatAsState(
        targetValue = (homePossession / (homePossession + awayPossession).coerceAtLeast(1f)).coerceIn(0.2f, 0.8f),
        animationSpec = tween(500),
        label = "possRatio"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "livePulse")
    val pulseRadius by infiniteTransition.animateFloat(
        initialValue = 10f,
        targetValue = 28f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulseRadius"
    )
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.75f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulseAlpha"
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("live_graphical_pitch_panel"),
        shape = MaterialTheme.shapes.large,
        color = CarbonSurface,
        border = androidx.compose.foundation.BorderStroke(1.dp, BorderSubtle),
        tonalElevation = 4.dp
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Top mini-screen header: Broadcast indicator + team sides
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val badgeColor = when (match.status) {
                        MatchStatus.LIVE -> LiveCrimson
                        MatchStatus.POST -> MaterialTheme.colorScheme.secondary
                        MatchStatus.PRE -> MaterialTheme.colorScheme.tertiary
                    }
                    Icon(
                        imageVector = Icons.Default.FiberManualRecord,
                        contentDescription = null,
                        tint = badgeColor,
                        modifier = Modifier.size(10.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = when (match.status) {
                            MatchStatus.LIVE -> "VISOR TÁCTICO EN VIVO • ${match.clockDisplay}"
                            MatchStatus.POST -> "REPLAY TÁCTICO DEL PARTIDO"
                            MatchStatus.PRE -> "VISOR PREVIO • DISPOSICIÓN EN CAMPO"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = "${homePossession.toInt()}% - ${awayPossession.toInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(Modifier.height(8.dp))

            // Side legend strip (Home Left vs Away Right)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(TurfEmerald)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "◀ ${match.homeTeam.abbreviation}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TurfEmerald
                    )
                }
                Text(
                    text = "Zonas de ataque y eventos reales",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${match.awayTeam.abbreviation} ▶",
                        style = MaterialTheme.typography.labelSmall,
                        color = TacticalCyan
                    )
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(TacticalCyan)
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            // Miniature Graphical Pitch Canvas
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.72f)
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.5.dp, BorderSubtle, RoundedCornerShape(14.dp))
                    .background(PitchObsidian)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val padX = w * 0.045f
                    val padY = h * 0.065f
                    val fieldW = w - padX * 2f
                    val fieldH = h - padY * 2f

                    // 1. Alternating mowed turf stripes
                    val stripeCount = 8
                    val stripeW = fieldW / stripeCount
                    for (i in 0 until stripeCount) {
                        drawRect(
                            color = if (i % 2 == 0) PitchTurfDark else PitchTurfLight,
                            topLeft = Offset(padX + i * stripeW, padY),
                            size = Size(stripeW + 1f, fieldH)
                        )
                    }

                    // 2. Territorial Possession Glow Overlay
                    val splitX = padX + fieldW * animatedPossRatio
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                TurfEmerald.copy(alpha = 0.22f),
                                TurfEmerald.copy(alpha = 0.04f),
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
                                TacticalCyan.copy(alpha = 0.04f),
                                TacticalCyan.copy(alpha = 0.22f)
                            ),
                            startX = splitX,
                            endX = padX + fieldW
                        ),
                        topLeft = Offset(padX, padY),
                        size = Size(fieldW, fieldH)
                    )

                    // 3. Pitch Markings
                    val stroke = Stroke(width = 2.2f)
                    // Outer boundary
                    drawRect(
                        color = PitchLineWhite,
                        topLeft = Offset(padX, padY),
                        size = Size(fieldW, fieldH),
                        style = stroke
                    )
                    // Halfway line
                    drawLine(
                        color = PitchLineWhite,
                        start = Offset(padX + fieldW / 2f, padY),
                        end = Offset(padX + fieldW / 2f, padY + fieldH),
                        strokeWidth = 2.2f
                    )
                    // Center circle & spot
                    drawCircle(
                        color = PitchLineWhite,
                        radius = fieldH * 0.19f,
                        center = Offset(padX + fieldW / 2f, padY + fieldH / 2f),
                        style = stroke
                    )
                    drawCircle(
                        color = PitchLineWhite,
                        radius = 3.5f,
                        center = Offset(padX + fieldW / 2f, padY + fieldH / 2f)
                    )

                    // Left Penalty Box & 6-yard Box & Goal
                    val penW = fieldW * 0.165f
                    val penH = fieldH * 0.54f
                    val penTop = padY + (fieldH - penH) / 2f
                    drawRect(
                        color = PitchLineWhite,
                        topLeft = Offset(padX, penTop),
                        size = Size(penW, penH),
                        style = stroke
                    )
                    val sixW = fieldW * 0.06f
                    val sixH = fieldH * 0.26f
                    val sixTop = padY + (fieldH - sixH) / 2f
                    drawRect(
                        color = PitchLineWhite,
                        topLeft = Offset(padX, sixTop),
                        size = Size(sixW, sixH),
                        style = stroke
                    )
                    // Left Goal frame
                    val goalH = fieldH * 0.16f
                    val goalTop = padY + (fieldH - goalH) / 2f
                    drawRoundRect(
                        color = TurfEmerald.copy(alpha = 0.7f),
                        topLeft = Offset(padX - 10f, goalTop),
                        size = Size(10f, goalH),
                        cornerRadius = CornerRadius(2f, 2f),
                        style = stroke
                    )

                    // Right Penalty Box & 6-yard Box & Goal
                    drawRect(
                        color = PitchLineWhite,
                        topLeft = Offset(padX + fieldW - penW, penTop),
                        size = Size(penW, penH),
                        style = stroke
                    )
                    drawRect(
                        color = PitchLineWhite,
                        topLeft = Offset(padX + fieldW - sixW, sixTop),
                        size = Size(sixW, sixH),
                        style = stroke
                    )
                    // Right Goal frame
                    drawRoundRect(
                        color = TacticalCyan.copy(alpha = 0.7f),
                        topLeft = Offset(padX + fieldW, goalTop),
                        size = Size(10f, goalH),
                        cornerRadius = CornerRadius(2f, 2f),
                        style = stroke
                    )

                    // Penalty spots
                    drawCircle(
                        color = PitchLineWhite,
                        radius = 3f,
                        center = Offset(padX + fieldW * 0.115f, padY + fieldH / 2f)
                    )
                    drawCircle(
                        color = PitchLineWhite,
                        radius = 3f,
                        center = Offset(padX + fieldW * 0.885f, padY + fieldH / 2f)
                    )

                    // 4. Historical key event pins (goals & red/yellow cards)
                    events.filter {
                        it.kind == EventKind.GOAL ||
                            it.kind == EventKind.PENALTY_GOAL ||
                            it.kind == EventKind.OWN_GOAL ||
                            it.kind == EventKind.RED_CARD
                    }.take(10).forEach { ev ->
                        val (ex, ey) = computePitchCoordinates(ev, homePossession)
                        val pinPos = Offset(padX + fieldW * ex, padY + fieldH * ey)
                        val pinColor = when (ev.kind) {
                            EventKind.GOAL, EventKind.PENALTY_GOAL, EventKind.OWN_GOAL ->
                                if (ev.isHome) TurfEmerald else TacticalCyan
                            EventKind.RED_CARD -> LiveCrimson
                            else -> AmberGold
                        }
                        drawCircle(
                            color = pinColor.copy(alpha = 0.35f),
                            radius = 9f,
                            center = pinPos
                        )
                        drawCircle(
                            color = pinColor,
                            radius = 4.5f,
                            center = pinPos
                        )
                    }

                    // 5. Active Event / Ball Zone Marker + Dashed Trajectory Line
                    val activeOffset = Offset(
                        x = padX + fieldW * animatedBallX,
                        y = padY + fieldH * animatedBallY
                    )

                    val actionColor = when (activeEvent?.kind) {
                        EventKind.GOAL, EventKind.PENALTY_GOAL -> TurfEmerald
                        EventKind.OWN_GOAL, EventKind.RED_CARD -> LiveCrimson
                        EventKind.YELLOW_CARD -> AmberGold
                        EventKind.SHOT, EventKind.CORNER -> TacticalCyan
                        else -> if (activeEvent?.isHome == false) TacticalCyan else TurfEmerald
                    }

                    // Draw dashed trajectory from midfield or previous zone toward active action
                    if (activeEvent != null && (activeEvent.kind == EventKind.GOAL || activeEvent.kind == EventKind.SHOT || activeEvent.kind == EventKind.CORNER)) {
                        val originX = if (activeEvent.isHome) padX + fieldW * 0.65f else padX + fieldW * 0.35f
                        drawLine(
                            color = actionColor.copy(alpha = 0.55f),
                            start = Offset(originX, padY + fieldH * 0.5f),
                            end = activeOffset,
                            strokeWidth = 2.5f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                        )
                    }

                    // Pulsing radar ring (always pulsing when LIVE, subtle halo otherwise)
                    if (match.status == MatchStatus.LIVE || activeEvent != null) {
                        drawCircle(
                            color = actionColor.copy(alpha = if (match.status == MatchStatus.LIVE) pulseAlpha else 0.25f),
                            radius = if (match.status == MatchStatus.LIVE) pulseRadius else 18f,
                            center = activeOffset
                        )
                    }

                    // Outer dark ring + crisp ball/action dot
                    drawCircle(
                        color = PitchObsidian,
                        radius = 11f,
                        center = activeOffset
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 8f,
                        center = activeOffset
                    )
                    drawCircle(
                        color = actionColor,
                        radius = 4.5f,
                        center = activeOffset
                    )
                }

                // Overlay tactical score pill in top-center of mini-screen
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 6.dp),
                    shape = RoundedCornerShape(999.dp),
                    color = PitchObsidian.copy(alpha = 0.82f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, BorderSubtle)
                ) {
                    val scoreText = if (match.status == MatchStatus.PRE) {
                        "${match.homeTeam.abbreviation} vs ${match.awayTeam.abbreviation}"
                    } else {
                        "${match.homeTeam.abbreviation} ${match.homeTeam.score ?: 0} - ${match.awayTeam.score ?: 0} ${match.awayTeam.abbreviation}"
                    }
                    Text(
                        text = scoreText,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Interactive Event Replay / Live Action Ticker Strip
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = CarbonElevated,
                border = androidx.compose.foundation.BorderStroke(1.dp, BorderSubtle)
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
                            val minLabel = activeEvent.minuteDisplay.ifBlank { "${activeEvent.minuteValue}'" }
                            Text(
                                text = "$minLabel • $sideTag",
                                style = MaterialTheme.typography.labelMedium,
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
                                    tint = MaterialTheme.colorScheme.primary,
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
            x to (0.50f + hashOffsetY * 0.25f)
        }
        EventKind.OWN_GOAL -> {
            val x = if (isHomeAttack) 0.055f else 0.945f
            x to 0.50f
        }
        EventKind.SHOT -> {
            val x = if (isHomeAttack) 0.83f else 0.17f
            x to (0.50f + hashOffsetY).coerceIn(0.24f, 0.76f)
        }
        EventKind.CORNER -> {
            val x = if (isHomeAttack) 0.97f else 0.03f
            val y = if (abs(event.minuteValue) % 2 == 0) 0.07f else 0.93f
            x to y
        }
        EventKind.OFFSIDE -> {
            val x = if (isHomeAttack) 0.74f else 0.26f
            x to (0.50f + hashOffsetY).coerceIn(0.20f, 0.80f)
        }
        EventKind.YELLOW_CARD, EventKind.RED_CARD, EventKind.FOUL -> {
            val x = if (isHomeAttack) 0.44f else 0.56f
            x to (0.50f + hashOffsetY * 1.1f).coerceIn(0.18f, 0.82f)
        }
        EventKind.SUBSTITUTION -> {
            val x = if (isHomeAttack) 0.46f else 0.54f
            x to 0.94f
        }
        else -> {
            val possX = if (isHomeAttack) 0.62f else 0.38f
            possX to (0.50f + hashOffsetY * 0.8f).coerceIn(0.22f, 0.78f)
        }
    }
}
