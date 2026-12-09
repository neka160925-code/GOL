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
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SportsFootball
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.EventKind
import com.example.data.FootballMatch
import com.example.data.GridironSituation
import com.example.data.MatchEvent
import com.example.data.MatchStatus
import com.example.data.PlayByPlayTranslator
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.LiveCrimson
import com.example.ui.theme.LiveCrimsonContainer
import com.example.ui.theme.PitchLineWhite
import com.example.ui.theme.PitchObsidian
import com.example.ui.theme.PitchTurfDark
import com.example.ui.theme.PitchTurfLight
import com.example.ui.theme.TacticalCyan
import com.example.ui.theme.TurfEmerald
import com.example.ui.theme.TurfEmeraldContainer
import com.example.ui.theme.cyberPitchBorderBrush
import com.example.viewmodel.LiveTacticalUiState
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun LiveGraphicalGridironScreen(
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
    val situation = match.gridironSituation

    var showRecentPlaysPanel by remember(match.id) { mutableStateOf(false) }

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
        fontWeight = FontWeight.ExtraBold,
        fontSize = 9.5.sp,
        color = Color.White.copy(alpha = 0.92f)
    )
    val endZoneStyle = MaterialTheme.typography.labelSmall.copy(
        fontWeight = FontWeight.ExtraBold,
        fontSize = 10.sp,
        color = Color.White.copy(alpha = 0.90f)
    )
    val keyEventLabelStyle = MaterialTheme.typography.labelSmall.copy(
        fontWeight = FontWeight.ExtraBold,
        fontSize = 8.sp,
        lineHeight = 10.sp
    )

    val actionAccent = resolveGridironEventColor(activeEvent, situation)
    val situationPillText = resolveGridironSituationPill(situation, activeEvent, match, selectedEventIndex)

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
                                    .background(LiveCrimson.copy(alpha = (1f - pulseProgress) * 0.52f))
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

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (match.status == MatchStatus.LIVE) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isLiveRefreshing) TurfEmeraldContainer else PitchObsidian,
                            border = BorderStroke(
                                1.dp,
                                if (isLiveRefreshing) TurfEmerald else TurfEmerald.copy(alpha = 0.55f)
                            ),
                            modifier = Modifier.testTag("gridiron_auto_refresh_badge")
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

                    if (events.isNotEmpty() || !situation?.lastPlayText.isNullOrBlank()) {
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
                                .testTag("gridiron_autoplay_btn")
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

            // Red Zone pulsing visual alert when active
            AnimatedVisibility(visible = situation?.isRedZone == true) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .testTag("gridiron_redzone_alert"),
                    shape = RoundedCornerShape(10.dp),
                    color = LiveCrimsonContainer,
                    border = BorderStroke(1.2.dp, LiveCrimson.copy(alpha = 0.55f + 0.45f * (1f - pulseProgress)))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocalFireDepartment,
                            contentDescription = "Alerta de Zona Roja",
                            tint = LiveCrimson,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        val attTeam = if (situation?.possessionIsHome == true) match.homeTeam.shortName else match.awayTeam.shortName
                        Text(
                            text = "ALERTA ZONA ROJA • $attTeam a ≤20 yardas del Touchdown",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = LiveCrimson,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Side Yardage & Active Possession Strip
            val homeHasBall = situation?.possessionIsHome == true && match.status == MatchStatus.LIVE
            val awayHasBall = situation?.possessionIsHome == false && match.status == MatchStatus.LIVE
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
                        text = buildString {
                            if (homeHasBall) append("🏈 ")
                            append("${match.homeTeam.abbreviation} ($homeTotalYards Yd)")
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (homeHasBall) FontWeight.ExtraBold else FontWeight.Bold
                        ),
                        color = TurfEmerald
                    )
                }
                Text(
                    text = when {
                        situation?.isRedZone == true -> "ZONA ROJA"
                        lastUpdatedText.isNotBlank() && match.status == MatchStatus.LIVE -> lastUpdatedText
                        else -> "100 YARDAS"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (situation?.isRedZone == true) LiveCrimson else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = buildString {
                            append("($awayTotalYards Yd) ${match.awayTeam.abbreviation}")
                            if (awayHasBall) append(" 🏈")
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (awayHasBall) FontWeight.ExtraBold else FontWeight.Bold
                        ),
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
            val precomputedGridironPins = remember(events) {
                val last5Key = events
                    .filter { it.isKeyEvent }
                    .ifEmpty {
                        events.filter {
                            it.kind == EventKind.GOAL ||
                                it.kind == EventKind.PENALTY_GOAL ||
                                it.kind == EventKind.SHOT ||
                                it.kind == EventKind.RED_CARD
                        }
                    }
                    .take(5)
                val laneFracs = floatArrayOf(0.24f, 0.72f, 0.36f, 0.62f, 0.48f)
                last5Key.mapIndexed { idx, ev ->
                    val yard = resolveGridironBallYard(
                        situation = null,
                        activeEvent = ev,
                        selectedEventIndex = idx + 1
                    )
                    val shortTag = when (ev.kind) {
                        EventKind.GOAL -> "TD"
                        EventKind.SHOT -> "FG"
                        EventKind.PENALTY_GOAL -> "SAF"
                        EventKind.RED_CARD -> "TO"
                        else -> ev.playerName.split(" ").firstOrNull()?.take(6) ?: "Jug."
                    }
                    PrecomputedGridironPin(
                        yardFraction = (yard / 100f).coerceIn(0.05f, 0.95f),
                        laneFraction = laneFracs[idx % laneFracs.size],
                        pinColor = resolveGridironEventColor(ev, null),
                        labelText = "${ev.minuteDisplay} $shortTag".trim()
                    )
                }
            }
            val driveOverlaySpec = remember(selectedEventIndex, situation, activeEvent) {
                val latestPlayNarrative = when {
                    selectedEventIndex == 0 && situation?.lastPlayText?.isNotBlank() == true -> situation.lastPlayText
                    activeEvent != null -> activeEvent.detailText
                    else -> situation?.lastPlayText.orEmpty()
                }
                val parsedYardsDelta = extractGridironPlayYards(latestPlayNarrative)
                val isHomeOffensiveAdvance = when {
                    selectedEventIndex == 0 && situation != null -> situation.possessionIsHome
                    activeEvent != null -> activeEvent.isHome
                    else -> true
                }
                val shouldDrawDriveArc = (parsedYardsDelta != null && parsedYardsDelta != 0) || (
                    activeEvent != null && (
                        activeEvent.kind == EventKind.GOAL ||
                            activeEvent.kind == EventKind.SHOT ||
                            activeEvent.kind == EventKind.CORNER
                        )
                    )
                val lowerNarr = latestPlayNarrative.lowercase()
                val isTouchdownFlash = activeEvent?.kind == EventKind.GOAL || "touchdown" in lowerNarr
                val isFieldGoalFlash = activeEvent?.kind == EventKind.SHOT ||
                    activeEvent?.kind == EventKind.PENALTY_GOAL ||
                    "gol de campo" in lowerNarr ||
                    "field goal" in lowerNarr
                val isInterceptionFlash = activeEvent?.kind == EventKind.RED_CARD ||
                    "intercep" in lowerNarr ||
                    "balón suelto" in lowerNarr ||
                    "fumble" in lowerNarr
                GridironDriveOverlaySpec(
                    parsedYardsDelta = parsedYardsDelta,
                    isHomeOffensiveAdvance = isHomeOffensiveAdvance,
                    shouldDrawDriveArc = shouldDrawDriveArc,
                    isTouchdownFlash = isTouchdownFlash,
                    isFieldGoalFlash = isFieldGoalFlash,
                    isInterceptionFlash = isInterceptionFlash
                )
            }
            val reusableArrowPath = remember { Path() }
            val reusableDrivePath = remember { Path() }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.64f)
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.5.dp, BorderSubtle, RoundedCornerShape(16.dp))
                    .background(PitchObsidian)
            ) {
                // Static 100-yard field, markings, gradients & key pins cached off the animation loop
                Spacer(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithCache {
                            val w = size.width
                            val h = size.height
                            val padX = w * 0.025f
                            val padY = h * 0.068f
                            val totalW = w - padX * 2f
                            val fieldH = h - padY * 2f
                            val endZoneW = totalW * 0.09f
                            val playX = padX + endZoneW
                            val playW = totalW - endZoneW * 2f
                            val stripeW = playW / 10f

                            val leftRedZoneBrush = Brush.horizontalGradient(
                                colors = listOf(LiveCrimson.copy(alpha = 0.14f), LiveCrimson.copy(alpha = 0.04f)),
                                startX = playX,
                                endX = playX + playW * 0.20f
                            )
                            val rightRedZoneBrush = Brush.horizontalGradient(
                                colors = listOf(LiveCrimson.copy(alpha = 0.04f), LiveCrimson.copy(alpha = 0.14f)),
                                startX = playX + playW * 0.80f,
                                endX = playX + playW
                            )
                            val rzTagLayout = textMeasurer.measure(
                                "ZONA ROJA",
                                yardTextStyle.copy(color = LiveCrimson, fontWeight = FontWeight.ExtraBold, fontSize = 8.sp)
                            )
                            val placedKeyPills = mutableListOf<Offset>()
                            val cachedGridironPins = precomputedGridironPins.map { p ->
                                val ex = playX + playW * p.yardFraction
                                val ey = padY + fieldH * p.laneFraction
                                val measured = textMeasurer.measure(p.labelText, keyEventLabelStyle.copy(color = p.pinColor))
                                val pillW = measured.size.width + 8f
                                val pillH = measured.size.height + 3f
                                val px = (ex - pillW / 2f).coerceIn(playX + 2f, playX + playW - pillW - 2f)
                                var py = (ey + 7f).coerceIn(padY + 18f, padY + fieldH - pillH - 18f)
                                if (placedKeyPills.any { abs(it.x - px) < pillW * 0.85f && abs(it.y - py) < pillH + 3f }) {
                                    py = (ey - pillH - 7f).coerceIn(padY + 18f, padY + fieldH - pillH - 18f)
                                }
                                placedKeyPills += Offset(px, py)
                                CachedGridironPinLayout(
                                    dotCenter = Offset(ex, ey),
                                    pinColor = p.pinColor,
                                    measured = measured,
                                    pillTopLeft = Offset(px, py),
                                    pillSize = Size(pillW, pillH)
                                )
                            }
                            val pinCorner = CornerRadius(5f, 5f)
                            val pinStroke = Stroke(width = 1f)

                            onDrawBehind {
                                drawRect(color = PitchObsidian, topLeft = Offset.Zero, size = size)
                                drawRect(color = TurfEmerald.copy(alpha = 0.24f), topLeft = Offset(padX, padY), size = Size(endZoneW, fieldH))
                                drawRect(color = TacticalCyan.copy(alpha = 0.24f), topLeft = Offset(playX + playW, padY), size = Size(endZoneW, fieldH))

                                for (i in 0 until 10) {
                                    drawRect(
                                        color = if (i % 2 == 0) PitchTurfDark else PitchTurfLight,
                                        topLeft = Offset(playX + i * stripeW, padY),
                                        size = Size(stripeW + 1f, fieldH)
                                    )
                                }

                                drawRect(brush = leftRedZoneBrush, topLeft = Offset(playX, padY), size = Size(playW * 0.20f, fieldH))
                                drawRect(brush = rightRedZoneBrush, topLeft = Offset(playX + playW * 0.80f, padY), size = Size(playW * 0.20f, fieldH))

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

                                if (situation?.isRedZone == true) {
                                    val rzStart = if (!situation.possessionIsHome) playX else playX + playW * 0.80f
                                    drawText(
                                        textLayoutResult = rzTagLayout,
                                        topLeft = Offset(rzStart + (playW * 0.20f - rzTagLayout.size.width) / 2f, padY + 4f)
                                    )
                                }

                                cachedGridironPins.forEach { cp ->
                                    drawCircle(color = cp.pinColor.copy(alpha = 0.30f), radius = 8.5f, center = cp.dotCenter)
                                    drawCircle(color = cp.pinColor, radius = 4.2f, center = cp.dotCenter)
                                    drawRoundRect(
                                        color = PitchObsidian.copy(alpha = 0.88f),
                                        topLeft = cp.pillTopLeft,
                                        size = cp.pillSize,
                                        cornerRadius = pinCorner
                                    )
                                    drawRoundRect(
                                        color = cp.pinColor.copy(alpha = 0.72f),
                                        topLeft = cp.pillTopLeft,
                                        size = cp.pillSize,
                                        cornerRadius = pinCorner,
                                        style = pinStroke
                                    )
                                    drawText(
                                        textLayoutResult = cp.measured,
                                        topLeft = Offset(cp.pillTopLeft.x + 4f, cp.pillTopLeft.y + 1.5f)
                                    )
                                }
                            }
                        }
                )

                // Lightweight Animated Foreground Layer (Red Zone pulse, Line of Scrimmage, Drive Arc, Football Oval)
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val padX = w * 0.025f
                    val padY = h * 0.068f
                    val totalW = w - padX * 2f
                    val fieldH = h - padY * 2f
                    val endZoneW = totalW * 0.09f
                    val playX = padX + endZoneW
                    val playW = totalW - endZoneW * 2f

                    if (situation?.isRedZone == true) {
                        val rzLeft = !situation.possessionIsHome
                        val rzStart = if (rzLeft) playX else playX + playW * 0.80f
                        drawRect(
                            color = LiveCrimson.copy(alpha = 0.20f + 0.08f * sin(pulseProgress * PI).toFloat()),
                            topLeft = Offset(rzStart, padY),
                            size = Size(playW * 0.20f, fieldH)
                        )
                        drawRect(
                            color = LiveCrimson.copy(alpha = 0.82f),
                            topLeft = Offset(rzStart, padY),
                            size = Size(playW * 0.20f, fieldH),
                            style = Stroke(width = 2.4f)
                        )
                    }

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
                        val dirSign = if (situation.possessionIsHome) 1f else -1f
                        val arrowCenterX = ballX + dirSign * 22f
                        reusableArrowPath.reset()
                        reusableArrowPath.moveTo(arrowCenterX + dirSign * 7f, ballY)
                        reusableArrowPath.lineTo(arrowCenterX - dirSign * 4f, ballY - 6f)
                        reusableArrowPath.lineTo(arrowCenterX - dirSign * 4f, ballY + 6f)
                        reusableArrowPath.close()
                        val possColor = if (situation.possessionIsHome) TurfEmerald else TacticalCyan
                        drawPath(path = reusableArrowPath, color = possColor.copy(alpha = 0.85f))
                    }

                    if (driveOverlaySpec.shouldDrawDriveArc) {
                        val deltaYards = (driveOverlaySpec.parsedYardsDelta?.toFloat() ?: 16f).coerceIn(-25f, 55f)
                        val originYard = if (driveOverlaySpec.isHomeOffensiveAdvance) {
                            (animatedYard - deltaYards).coerceIn(2f, 98f)
                        } else {
                            (animatedYard + deltaYards).coerceIn(2f, 98f)
                        }
                        val ox = playX + playW * (originYard / 100f)
                        val oy = padY + fieldH * 0.50f
                        val bandLeft = minOf(ox, ballX)
                        val bandWidth = abs(ballX - ox)
                        if (bandWidth > 3f) {
                            drawRect(
                                color = actionAccent.copy(alpha = 0.16f),
                                topLeft = Offset(bandLeft, padY),
                                size = Size(bandWidth, fieldH)
                            )
                        }
                        val midX = (ox + ballX) / 2f
                        val ctrlY = (oy + ballY) / 2f - fieldH * 0.16f
                        reusableDrivePath.reset()
                        reusableDrivePath.moveTo(ox, oy)
                        reusableDrivePath.quadraticTo(midX, ctrlY, ballX, ballY)
                        drawPath(
                            path = reusableDrivePath,
                            color = actionAccent.copy(alpha = 0.24f),
                            style = Stroke(width = 7f, cap = StrokeCap.Round)
                        )
                        drawPath(
                            path = reusableDrivePath,
                            color = actionAccent.copy(alpha = 0.92f),
                            style = Stroke(
                                width = 3f,
                                cap = StrokeCap.Round,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 6f), dashPhase)
                            )
                        )
                    }

                    if (driveOverlaySpec.isTouchdownFlash || driveOverlaySpec.isFieldGoalFlash || driveOverlaySpec.isInterceptionFlash) {
                        val flashColor = when {
                            driveOverlaySpec.isInterceptionFlash -> LiveCrimson
                            driveOverlaySpec.isTouchdownFlash -> TurfEmerald
                            else -> AmberGold
                        }
                        val flashBreath = 0.35f + 0.65f * sin(pulseProgress * PI).toFloat()
                        if (driveOverlaySpec.isTouchdownFlash) {
                            val ezLeft = if (driveOverlaySpec.isHomeOffensiveAdvance) playX + playW else padX
                            drawRect(
                                color = flashColor.copy(alpha = 0.28f * flashBreath),
                                topLeft = Offset(ezLeft, padY),
                                size = Size(endZoneW, fieldH)
                            )
                            drawRect(
                                color = flashColor.copy(alpha = 0.85f * flashBreath),
                                topLeft = Offset(ezLeft, padY),
                                size = Size(endZoneW, fieldH),
                                style = Stroke(width = 3.2f)
                            )
                        }
                        val burstRadius = (20f + 44f * pulseProgress).coerceAtLeast(1f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(flashColor.copy(alpha = (1f - pulseProgress) * 0.65f), Color.Transparent),
                                center = Offset(ballX, ballY),
                                radius = burstRadius
                            ),
                            radius = burstRadius,
                            center = Offset(ballX, ballY)
                        )
                        drawCircle(
                            color = flashColor.copy(alpha = (1f - pulseProgress) * 0.85f),
                            radius = 16f + 30f * pulseProgress,
                            center = Offset(ballX, ballY),
                            style = Stroke(width = 2.6f)
                        )
                        val r1 = 15f + 8f * pulseProgress
                        val r2 = 25f + 20f * pulseProgress
                        val rayCol = flashColor.copy(alpha = (1f - pulseProgress) * 0.85f)
                        for (rayIdx in 0 until 8) {
                            val c = GRIDIRON_RAY_COS[rayIdx]
                            val s = GRIDIRON_RAY_SIN[rayIdx]
                            drawLine(
                                color = rayCol,
                                start = Offset(ballX + r1 * c, ballY + r1 * s),
                                end = Offset(ballX + r2 * c, ballY + r2 * s),
                                strokeWidth = 2.2f,
                                cap = StrokeCap.Round
                            )
                        }
                    }

                    val waveR = 13f + 22f * pulseProgress
                    drawCircle(
                        color = actionAccent.copy(alpha = (1f - pulseProgress) * 0.55f),
                        radius = waveR,
                        center = Offset(ballX, ballY)
                    )
                    drawOval(color = PitchObsidian, topLeft = Offset(ballX - 13f, ballY - 8.5f), size = Size(26f, 17f))
                    drawOval(color = AmberGold, topLeft = Offset(ballX - 11f, ballY - 6.8f), size = Size(22f, 13.6f))
                    drawLine(color = Color.White, start = Offset(ballX - 5f, ballY), end = Offset(ballX + 5f, ballY), strokeWidth = 1.6f)
                    drawLine(color = Color.White, start = Offset(ballX - 3f, ballY - 2.4f), end = Offset(ballX - 3f, ballY + 2.4f), strokeWidth = 1.2f)
                    drawLine(color = Color.White, start = Offset(ballX, ballY - 2.4f), end = Offset(ballX, ballY + 2.4f), strokeWidth = 1.2f)
                    drawLine(color = Color.White, start = Offset(ballX + 3f, ballY - 2.4f), end = Offset(ballX + 3f, ballY + 2.4f), strokeWidth = 1.2f)
                }

                // Top-Center Live Score + Clock Pill
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 6.dp)
                        .testTag("gridiron_live_score_pill"),
                    shape = RoundedCornerShape(999.dp),
                    color = PitchObsidian.copy(alpha = 0.92f),
                    border = BorderStroke(
                        1.dp,
                        if (match.status == MatchStatus.LIVE) LiveCrimson.copy(alpha = 0.65f) else BorderSubtle
                    )
                ) {
                    val scoreText = if (match.status == MatchStatus.PRE) {
                        "${match.homeTeam.abbreviation} vs ${match.awayTeam.abbreviation} • ${match.localTimeDisplay}"
                    } else {
                        val clockPart = match.clockDisplay.ifBlank { if (match.status == MatchStatus.LIVE) "EN VIVO" else "FIN" }
                        "${match.homeTeam.abbreviation} ${match.homeTeam.score ?: 0} - ${match.awayTeam.score ?: 0} ${match.awayTeam.abbreviation} • $clockPart"
                    }
                    Text(
                        text = scoreText,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp)
                    )
                }

                // Bottom-Center Detailed Last Play Pill (up to 2 lines)
                GridironSituationPillOverlay(
                    situationPillText = situationPillText,
                    actionAccent = actionAccent,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }

            // 3-Pill Tactical Gridiron HUD: Posesión, Down & Distancia, Yarda Actual
            Spacer(Modifier.height(8.dp))
            val possLabel = when {
                situation != null -> {
                    val pAbbr = if (situation.possessionIsHome) match.homeTeam.abbreviation else match.awayTeam.abbreviation
                    val dirArrow = if (situation.possessionIsHome) "→" else "←"
                    "$pAbbr $dirArrow"
                }
                match.status == MatchStatus.PRE -> "Por iniciar"
                else -> "Final"
            }
            val possColor = when {
                situation == null -> MaterialTheme.colorScheme.onSurfaceVariant
                situation.possessionIsHome -> TurfEmerald
                else -> TacticalCyan
            }
            val downDistLabel = situation?.downDistanceText?.ifBlank { null }
                ?.let { PlayByPlayTranslator.translateDownAndDistance(it) }
                ?: if (match.status == MatchStatus.PRE) "Inicio ${match.localTimeDisplay}" else "—"
            val yardDisplayLabel = situation?.yardLineDisplay?.ifBlank { null }
                ?: situation?.let { sit ->
                    val y = sit.yardLineFromHomeGoal
                    when {
                        y == 50 -> "50"
                        y < 50 -> "${match.homeTeam.abbreviation} $y"
                        else -> "${match.awayTeam.abbreviation} ${100 - y}"
                    }
                }
                ?: "50"

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("gridiron_tactical_hud"),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MetricPill(
                    label = "POSESIÓN",
                    value = possLabel,
                    accent = possColor,
                    modifier = Modifier.weight(1f)
                )
                MetricPill(
                    label = "DOWN & DIST.",
                    value = downDistLabel,
                    accent = if (situation?.isRedZone == true) LiveCrimson else AmberGold,
                    modifier = Modifier.weight(1.1f)
                )
                MetricPill(
                    label = "YARDA ACTUAL",
                    value = yardDisplayLabel,
                    accent = TacticalCyan,
                    modifier = Modifier.weight(1f)
                )
            }

            // Momentum Thermometer Bar + Yardage & Key Football Metrics Strip
            Spacer(Modifier.height(8.dp))
            LiveMomentumThermometerBar(
                match = match,
                compact = false
            )

            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Yardas: $homeTotalYards - $awayTotalYards",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = TurfEmerald
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "1stD $homeFirstDowns-$awayFirstDowns • TO $homeTurnovers-$awayTurnovers",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(8.dp))

            // Collapsible Panel with Last 5 Plays triggered by '▶ Jugadas'
            AnimatedVisibility(visible = showRecentPlaysPanel) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .testTag("gridiron_recent_plays_dropdown"),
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
                            val fallbackText = situation?.lastPlayText?.ifBlank { null }
                                ?.let { PlayByPlayTranslator.translateAmericanPlayText(it) }
                                ?: "Sin jugadas detalladas registradas aún."
                            Text(
                                text = fallbackText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            lastFive.forEachIndexed { idx, ev ->
                                val isSelected = idx == selectedEventIndex
                                val teamAbbr = if (ev.isHome) match.homeTeam.abbreviation else match.awayTeam.abbreviation
                                val sideCol = if (ev.isHome) TurfEmerald else TacticalCyan
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isSelected) CarbonElevated else Color.Transparent)
                                        .clickable { onSelectEventIndex(idx) }
                                        .padding(horizontal = 6.dp, vertical = 6.dp)
                                        .testTag("gridiron_recent_play_row_$idx"),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(horizontalAlignment = Alignment.Start) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = sideCol.copy(alpha = 0.16f),
                                            border = BorderStroke(0.6.dp, sideCol.copy(alpha = 0.55f))
                                        ) {
                                            Text(
                                                text = "$teamAbbr • ${ev.minuteDisplay}",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 9.5.sp
                                                ),
                                                color = sideCol,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = buildString {
                                            if (ev.playerName.isNotBlank()) {
                                                append(ev.playerName)
                                                append(": ")
                                            }
                                            append(ev.detailText)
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = "${activeEvent.minuteDisplay} • $sideTag (${selectedEventIndex + 1}/${events.size})",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (activeEvent.isHome) TurfEmerald else TacticalCyan,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (match.status == MatchStatus.LIVE && selectedEventIndex > 0) {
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
                                        ?.let { PlayByPlayTranslator.translateAmericanPlayText(it) }
                                        ?: if (match.status == MatchStatus.PRE) {
                                            "Esperando patada inicial (${match.localTimeDisplay})"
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

            if (match.status != MatchStatus.PRE || events.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                LiveTacticalReadingSection(
                    match = match,
                    tacticalState = tacticalState,
                    onRequestReading = onRequestLiveTacticalReading,
                    compact = false
                )
            }

            if (match.status == MatchStatus.LIVE && lastUpdatedText.isNotBlank()) {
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
    val lineColor = PitchLineWhite.copy(alpha = 0.88f)
    val hashColor = PitchLineWhite.copy(alpha = 0.56f)

    // Outer boundary
    drawRect(
        color = lineColor,
        topLeft = Offset(padX, padY),
        size = Size(totalW, fieldH),
        style = Stroke(width = 2.4f)
    )

    // Goal lines
    drawLine(lineColor, Offset(playX, padY), Offset(playX, padY + fieldH), strokeWidth = 2.8f)
    drawLine(lineColor, Offset(playX + playW, padY), Offset(playX + playW, padY + fieldH), strokeWidth = 2.8f)

    // 10-yard lines + high-contrast yard numbers (10 20 30 40 50 40 30 20 10) top & bottom
    val yardLabels = listOf(10, 20, 30, 40, 50, 40, 30, 20, 10)
    val shadowStyle = yardTextStyle.copy(color = PitchObsidian.copy(alpha = 0.90f))
    for (i in 1..9) {
        val x = playX + playW * (i / 10f)
        val isRedZoneBoundary = (i == 2 || i == 8)
        drawLine(
            color = if (isRedZoneBoundary) LiveCrimson.copy(alpha = 0.55f) else lineColor,
            start = Offset(x, padY),
            end = Offset(x, padY + fieldH),
            strokeWidth = if (i == 5) 2.4f else 1.5f
        )
        val label = yardLabels[i - 1].toString()
        val measured = textMeasurer.measure(label, yardTextStyle)
        val shadow = textMeasurer.measure(label, shadowStyle)
        val labelX = x - measured.size.width / 2f
        val topLabelY = padY + 4f
        val botLabelY = padY + fieldH - measured.size.height - 4f

        // Top & bottom yard numbers with crisp dark shadow for instant contrast
        drawText(textLayoutResult = shadow, topLeft = Offset(labelX + 1.2f, topLabelY + 1.2f))
        drawText(textLayoutResult = measured, topLeft = Offset(labelX, topLabelY))
        drawText(textLayoutResult = shadow, topLeft = Offset(labelX + 1.2f, botLabelY + 1.2f))
        drawText(textLayoutResult = measured, topLeft = Offset(labelX, botLabelY))
    }

    // 5-yard lines + authentic hash marks
    for (yard in 5..95 step 5) {
        if (yard % 10 != 0) {
            val x = playX + playW * (yard / 100f)
            drawLine(
                color = hashColor.copy(alpha = 0.42f),
                start = Offset(x, padY),
                end = Offset(x, padY + fieldH),
                strokeWidth = 1.0f
            )
        }
    }
    for (yard in 1..99) {
        val x = playX + playW * (yard / 100f)
        drawLine(hashColor, Offset(x, padY + 1f), Offset(x, padY + 4.5f), strokeWidth = 1f)
        drawLine(hashColor, Offset(x, padY + fieldH * 0.36f), Offset(x, padY + fieldH * 0.40f), strokeWidth = 1f)
        drawLine(hashColor, Offset(x, padY + fieldH * 0.60f), Offset(x, padY + fieldH * 0.64f), strokeWidth = 1f)
        drawLine(hashColor, Offset(x, padY + fieldH - 4.5f), Offset(x, padY + fieldH - 1f), strokeWidth = 1f)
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

private fun extractGridironPlayYards(rawText: String): Int? {
    if (rawText.isBlank()) return null
    val patterns = listOf(
        Regex("ganancia de\\s+(-?\\d+)\\s+yardas?", RegexOption.IGNORE_CASE),
        Regex("p[eé]rdida de\\s+(\\d+)\\s+yardas?", RegexOption.IGNORE_CASE),
        Regex("para\\s+(-?\\d+)\\s+yardas?", RegexOption.IGNORE_CASE),
        Regex("gain of\\s+(-?\\d+)\\s+yards?", RegexOption.IGNORE_CASE),
        Regex("for\\s+(-?\\d+)\\s+yards?", RegexOption.IGNORE_CASE),
        Regex("de\\s+(\\d+)\\s+yardas?", RegexOption.IGNORE_CASE)
    )
    for ((idx, regex) in patterns.withIndex()) {
        val m = regex.find(rawText) ?: continue
        val v = m.groupValues.getOrNull(1)?.toIntOrNull() ?: continue
        return if (idx == 1) -v else v
    }
    if ("sin ganancia" in rawText.lowercase() || "no gain" in rawText.lowercase()) return 0
    return null
}

private fun resolveGridironSituationPill(
    situation: GridironSituation?,
    activeEvent: MatchEvent?,
    match: FootballMatch,
    selectedEventIndex: Int
): String? {
    val liveLastPlay = if (selectedEventIndex == 0 && situation?.lastPlayText?.isNotBlank() == true) {
        PlayByPlayTranslator.translateAmericanPlayText(situation.lastPlayText)
    } else ""

    if (activeEvent != null) {
        val abbr = if (activeEvent.isHome) match.homeTeam.abbreviation else match.awayTeam.abbreviation
        val narrative = if (liveLastPlay.isNotBlank() && selectedEventIndex == 0 && activeEvent.detailText.length < liveLastPlay.length) {
            liveLastPlay
        } else {
            activeEvent.detailText
        }
        val tag = when (activeEvent.kind) {
            EventKind.GOAL -> "🏈 $abbr ¡TOUCHDOWN! (${activeEvent.minuteDisplay})"
            EventKind.SHOT -> "🎯 $abbr Gol de Campo (${activeEvent.minuteDisplay})"
            EventKind.PENALTY_GOAL -> "⚡ $abbr Safety (${activeEvent.minuteDisplay})"
            EventKind.RED_CARD -> "🔄 $abbr Entrega (${activeEvent.minuteDisplay})"
            EventKind.YELLOW_CARD -> "🚩 $abbr Castigo (${activeEvent.minuteDisplay})"
            else -> {
                val pName = activeEvent.playerName.ifBlank { "Jugada" }
                "🏈 $abbr ($pName • ${activeEvent.minuteDisplay})"
            }
        }
        return if (narrative.isNotBlank()) "$tag: $narrative" else tag
    }
    if (liveLastPlay.isNotBlank()) {
        val possAbbr = if (situation?.possessionIsHome == true) match.homeTeam.abbreviation else match.awayTeam.abbreviation
        return "🏈 $possAbbr: $liveLastPlay"
    }
    if (situation != null && situation.downDistanceText.isNotBlank()) {
        val possAbbr = if (situation.possessionIsHome) match.homeTeam.abbreviation else match.awayTeam.abbreviation
        val rz = if (situation.isRedZone) " • ZONA ROJA" else ""
        val translatedDown = PlayByPlayTranslator.translateDownAndDistance(situation.downDistanceText)
        return "🏈 $possAbbr • $translatedDown$rz"
    }
    return if (match.status == MatchStatus.LIVE) "🏈 Siguiendo drive en vivo (${match.clockDisplay})" else null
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
                shape = RoundedCornerShape(14.dp),
                color = PitchObsidian.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, actionAccent.copy(alpha = 0.82f))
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
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }
        }
    }
}

private data class PrecomputedGridironPin(
    val yardFraction: Float,
    val laneFraction: Float,
    val pinColor: Color,
    val labelText: String
)

private data class CachedGridironPinLayout(
    val dotCenter: Offset,
    val pinColor: Color,
    val measured: TextLayoutResult,
    val pillTopLeft: Offset,
    val pillSize: Size
)

private data class GridironDriveOverlaySpec(
    val parsedYardsDelta: Int?,
    val isHomeOffensiveAdvance: Boolean,
    val shouldDrawDriveArc: Boolean,
    val isTouchdownFlash: Boolean,
    val isFieldGoalFlash: Boolean,
    val isInterceptionFlash: Boolean
)

private val GRIDIRON_RAY_COS = FloatArray(8) { idx -> cos(idx * PI / 4.0).toFloat() }
private val GRIDIRON_RAY_SIN = FloatArray(8) { idx -> sin(idx * PI / 4.0).toFloat() }

