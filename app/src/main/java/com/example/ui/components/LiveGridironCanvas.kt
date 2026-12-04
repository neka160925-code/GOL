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
import androidx.compose.material.icons.filled.SportsFootball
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
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.EventKind
import com.example.data.FootballMatch
import com.example.data.GridironSituation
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
import com.example.ui.theme.cyberPitchBorderBrush
import kotlinx.coroutines.delay
import kotlin.math.abs

@Composable
fun LiveGraphicalGridironScreen(
    match: FootballMatch,
    selectedEventIndex: Int,
    onSelectEventIndex: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val events = match.events
    val activeEvent = events.getOrNull(selectedEventIndex)
    val situation = match.gridironSituation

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

    val homeTotalYards = match.stats.firstOrNull { it.key == "totalYards" }?.homeValue?.toInt() ?: 0
    val awayTotalYards = match.stats.firstOrNull { it.key == "totalYards" }?.awayValue?.toInt() ?: 0
    val homeFirstDowns = match.stats.firstOrNull { it.key == "firstDowns" }?.homeValue?.toInt() ?: 0
    val awayFirstDowns = match.stats.firstOrNull { it.key == "firstDowns" }?.awayValue?.toInt() ?: 0
    val homeTurnovers = match.stats.firstOrNull { it.key == "turnovers" }?.homeValue?.toInt() ?: 0
    val awayTurnovers = match.stats.firstOrNull { it.key == "turnovers" }?.awayValue?.toInt() ?: 0

    val yardsShare = if (homeTotalYards + awayTotalYards > 0) {
        (homeTotalYards.toFloat() / (homeTotalYards + awayTotalYards).toFloat()).coerceIn(0.2f, 0.8f)
    } else {
        0.5f
    }

    val targetBallYard = resolveGridironBallYard(
        situation = situation,
        activeEvent = activeEvent,
        selectedEventIndex = selectedEventIndex
    )
    val targetBallY = resolveGridironBallY(activeEvent, situation)

    val animatedYard by animateFloatAsState(
        targetValue = targetBallYard,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.74f),
        label = "gridironYard"
    )
    val animatedBallY by animateFloatAsState(
        targetValue = targetBallY,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.74f),
        label = "gridironBallY"
    )
    val animatedYardsShare by animateFloatAsState(
        targetValue = yardsShare,
        animationSpec = tween(550),
        label = "gridironYardsShare"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "gridironEffects")
    val pulseProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "gridironPulse"
    )
    val dashPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = -32f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "gridironDash"
    )

    val textMeasurer = rememberTextMeasurer()
    val yardTextStyle = MaterialTheme.typography.labelSmall.copy(
        fontWeight = FontWeight.Bold,
        fontSize = 9.sp,
        color = PitchLineWhite.copy(alpha = 0.78f)
    )
    val endZoneStyle = MaterialTheme.typography.labelSmall.copy(
        fontWeight = FontWeight.ExtraBold,
        fontSize = 10.sp,
        color = Color.White.copy(alpha = 0.85f)
    )

    val actionAccent = resolveGridironEventColor(activeEvent, situation)
    val situationPillText = resolveGridironSituationPill(situation, activeEvent, match)

    val panelBorder = if (match.status == MatchStatus.LIVE) {
        BorderStroke(1.dp, LiveCrimson.copy(alpha = 0.70f))
    } else {
        BorderStroke(1.dp, cyberPitchBorderBrush(0.55f))
    }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("live_graphical_gridiron_panel"),
        shape = MaterialTheme.shapes.large,
        color = CarbonSurface,
        border = panelBorder,
        tonalElevation = 4.dp
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Header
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
                            MatchStatus.LIVE -> "EMPARRILLADO EN VIVO • ${match.clockDisplay}"
                            MatchStatus.POST -> "RESUMEN DE DRIVES Y JUGADAS"
                            MatchStatus.PRE -> "CAMPO TÁCTICO • PREVIA 100 YD"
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
                            .testTag("gridiron_autoplay_btn")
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
                                text = if (isAutoReplaying) "Pausar" else "Jugadas",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (isAutoReplaying) TurfEmerald else TacticalCyan
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Side Yardage & Possession Strip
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
                        text = "${match.homeTeam.abbreviation} ($homeTotalYards Yd)",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = TurfEmerald
                    )
                }
                Text(
                    text = if (situation?.isRedZone == true) "🔥 ZONA ROJA" else "100 YARDAS",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (situation?.isRedZone == true) LiveCrimson else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "($awayTotalYards Yd) ${match.awayTeam.abbreviation}",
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

            // 100-Yard Gridiron Canvas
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
                    val padX = w * 0.025f
                    val padY = h * 0.068f
                    val totalW = w - padX * 2f
                    val fieldH = h - padY * 2f

                    // End zones (10% each side) + 100-yard playing field (80%)
                    val endZoneW = totalW * 0.09f
                    val playX = padX + endZoneW
                    val playW = totalW - endZoneW * 2f

                    // 1. Stadium apron
                    drawRect(color = PitchObsidian, topLeft = Offset.Zero, size = size)

                    // 2. End Zones (Home Left, Away Right)
                    drawRect(
                        color = TurfEmerald.copy(alpha = 0.24f),
                        topLeft = Offset(padX, padY),
                        size = Size(endZoneW, fieldH)
                    )
                    drawRect(
                        color = TacticalCyan.copy(alpha = 0.24f),
                        topLeft = Offset(playX + playW, padY),
                        size = Size(endZoneW, fieldH)
                    )

                    // 3. 10 Alternating 10-yard Turf Stripes
                    val stripeW = playW / 10f
                    for (i in 0 until 10) {
                        drawRect(
                            color = if (i % 2 == 0) PitchTurfDark else PitchTurfLight,
                            topLeft = Offset(playX + i * stripeW, padY),
                            size = Size(stripeW + 1f, fieldH)
                        )
                    }

                    // 4. Red Zone Highlight (yards <= 20 or >= 80 when live or active)
                    if (situation?.isRedZone == true) {
                        val rzLeft = situation.yardLineFromHomeGoal <= 25
                        val rzStart = if (rzLeft) playX else playX + playW * 0.80f
                        drawRect(
                            color = LiveCrimson.copy(alpha = 0.16f),
                            topLeft = Offset(rzStart, padY),
                            size = Size(playW * 0.20f, fieldH)
                        )
                    }

                    // 5. Yard Lines, Hash Marks & Yard Numbers
                    drawGridironMarkings(
                        padX = padX,
                        padY = padY,
                        totalW = totalW,
                        fieldH = fieldH,
                        endZoneW = endZoneW,
                        playX = playX,
                        playW = playW,
                        homeAbbr = match.homeTeam.abbreviation,
                        awayAbbr = match.awayTeam.abbreviation,
                        textMeasurer = textMeasurer,
                        yardTextStyle = yardTextStyle,
                        endZoneStyle = endZoneStyle
                    )

                    // 6. Line of Scrimmage (Blue) & First Down Line (Gold)
                    val ballX = playX + playW * (animatedYard / 100f).coerceIn(0f, 1f)
                    val ballY = padY + fieldH * animatedBallY

                    if (situation != null && match.status == MatchStatus.LIVE && selectedEventIndex == 0) {
                        drawLine(
                            color = TacticalCyan.copy(alpha = 0.85f),
                            start = Offset(ballX, padY),
                            end = Offset(ballX, padY + fieldH),
                            strokeWidth = 3f
                        )
                        val firstDownDelta = if (situation.possessionIsHome) situation.distance else -situation.distance
                        val fdYard = (animatedYard + firstDownDelta).coerceIn(0f, 100f)
                        val fdX = playX + playW * (fdYard / 100f)
                        drawLine(
                            color = AmberGold.copy(alpha = 0.92f),
                            start = Offset(fdX, padY),
                            end = Offset(fdX, padY + fieldH),
                            strokeWidth = 3.2f
                        )
                    }

                    // 7. Drive / Scoring Pass-Run Trajectory Arc
                    if (activeEvent != null && (
                            activeEvent.kind == EventKind.GOAL ||
                                activeEvent.kind == EventKind.SHOT ||
                                activeEvent.kind == EventKind.CORNER
                            )
                    ) {
                        val originYard = if (activeEvent.isHome) {
                            (animatedYard - 18f).coerceAtLeast(8f)
                        } else {
                            (animatedYard + 18f).coerceAtMost(92f)
                        }
                        val ox = playX + playW * (originYard / 100f)
                        val oy = padY + fieldH * 0.50f
                        val midX = (ox + ballX) / 2f
                        val ctrlY = (oy + ballY) / 2f - fieldH * 0.16f
                        val drivePath = Path().apply {
                            moveTo(ox, oy)
                            quadraticTo(midX, ctrlY, ballX, ballY)
                        }
                        drawPath(
                            path = drivePath,
                            color = actionAccent.copy(alpha = 0.88f),
                            style = Stroke(
                                width = 3f,
                                cap = StrokeCap.Round,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 6f), dashPhase)
                            )
                        )
                    }

                    // 8. Radar Pulse & Football Oval Marker
                    val waveR = 13f + 22f * pulseProgress
                    drawCircle(
                        color = actionAccent.copy(alpha = (1f - pulseProgress) * 0.55f),
                        radius = waveR,
                        center = Offset(ballX, ballY)
                    )
                    // Football oval
                    drawOval(
                        color = PitchObsidian,
                        topLeft = Offset(ballX - 13f, ballY - 8.5f),
                        size = Size(26f, 17f)
                    )
                    drawOval(
                        color = AmberGold,
                        topLeft = Offset(ballX - 11f, ballY - 6.8f),
                        size = Size(22f, 13.6f)
                    )
                    drawLine(
                        color = Color.White,
                        start = Offset(ballX - 5f, ballY),
                        end = Offset(ballX + 5f, ballY),
                        strokeWidth = 1.6f
                    )
                    for (dx in listOf(-3f, 0f, 3f)) {
                        drawLine(
                            color = Color.White,
                            start = Offset(ballX + dx, ballY - 2.4f),
                            end = Offset(ballX + dx, ballY + 2.4f),
                            strokeWidth = 1.2f
                        )
                    }
                }

                // Top-Center Score Pill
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

                // Bottom-Center Down & Distance / Active Play Pill
                GridironSituationPillOverlay(
                    situationPillText = situationPillText,
                    actionAccent = actionAccent,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 7.dp)
                )
            }

            // Live Yardage & Key Football Metrics Strip
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Yardas",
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
                        progress = { animatedYardsShare },
                        modifier = Modifier.fillMaxSize(),
                        color = TurfEmerald,
                        trackColor = Color.Transparent
                    )
                }
                Text(
                    text = "1stD $homeFirstDowns-$awayFirstDowns • TO $homeTurnovers-$awayTurnovers",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(8.dp))

            // Play-by-Play Event Replay Ticker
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
                            .testTag("gridiron_prev_event_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "Jugada anterior"
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (activeEvent != null) {
                            val sideTag = if (activeEvent.isHome) match.homeTeam.shortName else match.awayTeam.shortName
                            Text(
                                text = "${activeEvent.minuteDisplay} • $sideTag (${selectedEventIndex + 1}/${events.size})",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (activeEvent.isHome) TurfEmerald else TacticalCyan,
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
                                    imageVector = Icons.Default.SportsFootball,
                                    contentDescription = null,
                                    tint = AmberGold,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = situation?.lastPlayText?.ifBlank { null }
                                        ?: if (match.status == MatchStatus.PRE) {
                                            "Esperando kickoff (${match.localTimeDisplay})"
                                        } else {
                                            "Siguiendo avance ofensivo en el emparrillado"
                                        },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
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
                            .testTag("gridiron_next_event_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Jugada más reciente"
                        )
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawGridironMarkings(
    padX: Float,
    padY: Float,
    totalW: Float,
    fieldH: Float,
    endZoneW: Float,
    playX: Float,
    playW: Float,
    homeAbbr: String,
    awayAbbr: String,
    textMeasurer: TextMeasurer,
    yardTextStyle: TextStyle,
    endZoneStyle: TextStyle
) {
    val lineColor = PitchLineWhite.copy(alpha = 0.85f)
    val hashColor = PitchLineWhite.copy(alpha = 0.50f)

    // Outer boundary
    drawRect(
        color = lineColor,
        topLeft = Offset(padX, padY),
        size = Size(totalW, fieldH),
        style = Stroke(width = 2.2f)
    )

    // Goal lines
    drawLine(lineColor, Offset(playX, padY), Offset(playX, padY + fieldH), strokeWidth = 2.6f)
    drawLine(lineColor, Offset(playX + playW, padY), Offset(playX + playW, padY + fieldH), strokeWidth = 2.6f)

    // 10-yard lines + yard numbers
    val yardLabels = listOf(10, 20, 30, 40, 50, 40, 30, 20, 10)
    for (i in 1..9) {
        val x = playX + playW * (i / 10f)
        drawLine(
            color = lineColor,
            start = Offset(x, padY),
            end = Offset(x, padY + fieldH),
            strokeWidth = if (i == 5) 2.2f else 1.4f
        )
        val measured = textMeasurer.measure(yardLabels[i - 1].toString(), yardTextStyle)
        drawText(
            textLayoutResult = measured,
            topLeft = Offset(x - measured.size.width / 2f, padY + fieldH - measured.size.height - 4f)
        )
    }

    // 5-yard subtle lines + hash marks
    for (yard in 5..95 step 5) {
        if (yard % 10 != 0) {
            val x = playX + playW * (yard / 100f)
            drawLine(
                color = hashColor.copy(alpha = 0.35f),
                start = Offset(x, padY),
                end = Offset(x, padY + fieldH),
                strokeWidth = 0.9f
            )
        }
    }
    for (yard in 1..99) {
        val x = playX + playW * (yard / 100f)
        drawLine(hashColor, Offset(x, padY + fieldH * 0.36f), Offset(x, padY + fieldH * 0.40f), strokeWidth = 1f)
        drawLine(hashColor, Offset(x, padY + fieldH * 0.60f), Offset(x, padY + fieldH * 0.64f), strokeWidth = 1f)
    }

    // End zone team abbreviations
    val homeLayout = textMeasurer.measure(homeAbbr.take(3), endZoneStyle)
    drawText(
        textLayoutResult = homeLayout,
        topLeft = Offset(
            padX + (endZoneW - homeLayout.size.width) / 2f,
            padY + (fieldH - homeLayout.size.height) / 2f
        )
    )
    val awayLayout = textMeasurer.measure(awayAbbr.take(3), endZoneStyle)
    drawText(
        textLayoutResult = awayLayout,
        topLeft = Offset(
            playX + playW + (endZoneW - awayLayout.size.width) / 2f,
            padY + (fieldH - awayLayout.size.height) / 2f
        )
    )
}

private fun resolveGridironBallYard(
    situation: GridironSituation?,
    activeEvent: MatchEvent?,
    selectedEventIndex: Int
): Float {
    if (selectedEventIndex == 0 && situation != null) {
        return situation.yardLineFromHomeGoal.toFloat().coerceIn(2f, 98f)
    }
    if (activeEvent != null) {
        return when (activeEvent.kind) {
            EventKind.GOAL -> if (activeEvent.isHome) 97f else 3f
            EventKind.PENALTY_GOAL -> if (activeEvent.isHome) 95f else 5f
            EventKind.SHOT -> if (activeEvent.isHome) 82f else 18f
            EventKind.RED_CARD -> if (activeEvent.isHome) 42f else 58f
            else -> if (activeEvent.isHome) 64f else 36f
        }
    }
    return 50f
}

private fun resolveGridironBallY(
    activeEvent: MatchEvent?,
    situation: GridironSituation?
): Float {
    if (activeEvent == null) {
        return if (situation?.possessionIsHome == false) 0.47f else 0.53f
    }
    val offset = ((abs(activeEvent.id.hashCode()) % 5) - 2) * 0.08f
    return (0.50f + offset).coerceIn(0.24f, 0.76f)
}

private fun resolveGridironEventColor(
    event: MatchEvent?,
    situation: GridironSituation?
): Color = when {
    event?.kind == EventKind.GOAL || event?.kind == EventKind.PENALTY_GOAL -> TurfEmerald
    event?.kind == EventKind.RED_CARD -> LiveCrimson
    event?.kind == EventKind.YELLOW_CARD -> AmberGold
    event?.kind == EventKind.SHOT -> TacticalCyan
    situation?.isRedZone == true -> LiveCrimson
    event?.isHome == false || (event == null && situation?.possessionIsHome == false) -> TacticalCyan
    else -> TurfEmerald
}

private fun resolveGridironSituationPill(
    situation: GridironSituation?,
    activeEvent: MatchEvent?,
    match: FootballMatch
): String? {
    if (activeEvent != null) {
        val abbr = if (activeEvent.isHome) match.homeTeam.abbreviation else match.awayTeam.abbreviation
        return when (activeEvent.kind) {
            EventKind.GOAL -> "🏈 $abbr • ¡TOUCHDOWN! (${activeEvent.minuteDisplay})"
            EventKind.SHOT -> "🎯 $abbr • Gol de Campo (${activeEvent.minuteDisplay})"
            EventKind.PENALTY_GOAL -> "⚡ $abbr • Safety / Anotación (${activeEvent.minuteDisplay})"
            EventKind.RED_CARD -> "🔄 $abbr • Entrega de Balón (${activeEvent.minuteDisplay})"
            EventKind.YELLOW_CARD -> "🚩 $abbr • Pañuelo / Castigo (${activeEvent.minuteDisplay})"
            else -> "🏈 $abbr • ${activeEvent.playerName} (${activeEvent.minuteDisplay})"
        }
    }
    if (situation != null && situation.downDistanceText.isNotBlank()) {
        val possAbbr = if (situation.possessionIsHome) match.homeTeam.abbreviation else match.awayTeam.abbreviation
        val rz = if (situation.isRedZone) " • ZONA ROJA" else ""
        return "🏈 $possAbbr • ${situation.downDistanceText}$rz"
    }
    return if (match.status == MatchStatus.LIVE) "🏈 Siguiendo drive en vivo" else null
}

@Composable
private fun GridironSituationPillOverlay(
    situationPillText: String?,
    actionAccent: Color,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = situationPillText != null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        situationPillText?.let { label ->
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
