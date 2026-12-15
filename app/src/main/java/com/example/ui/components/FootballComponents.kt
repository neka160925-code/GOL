package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.text.TextStyle
import kotlinx.coroutines.delay
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.SportsFootball
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.MatchPrediction
import com.example.data.MatchStatItem
import com.example.data.RecentTeamMatch
import com.example.data.SportMode
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonHighlight
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.GlassLuminousEdge
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.LiveCrimson
import com.example.ui.theme.LiveCrimsonContainer
import com.example.ui.theme.PitchObsidian
import com.example.ui.theme.TacticalCyan
import com.example.ui.theme.TabularNumFeature
import com.example.ui.theme.TurfEmerald
import com.example.ui.theme.TurfEmeraldContainer
import com.example.ui.theme.cyberPitchBorderBrush

@Composable
fun SportSwitcherBar(
    selectedSport: SportMode,
    onSelectSport: (SportMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = CarbonSurface,
        border = BorderStroke(1.dp, cyberPitchBorderBrush(0.48f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SportSwitcherOption(
                label = "⚽ Fútbol",
                icon = Icons.Default.SportsSoccer,
                selected = selectedSport == SportMode.SOCCER,
                accent = TurfEmerald,
                containerAccent = TurfEmeraldContainer,
                onClick = { onSelectSport(SportMode.SOCCER) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("sport_switch_soccer")
            )
            SportSwitcherOption(
                label = "🏈 Americano",
                icon = Icons.Default.SportsFootball,
                selected = selectedSport == SportMode.AMERICAN_FOOTBALL,
                accent = AmberGold,
                containerAccent = AmberGold.copy(alpha = 0.2f),
                onClick = { onSelectSport(SportMode.AMERICAN_FOOTBALL) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("sport_switch_american")
            )
        }
    }
}

@Composable
private fun SportSwitcherOption(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    accent: Color,
    containerAccent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) containerAccent else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, accent.copy(alpha = 0.55f)) else null
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun TeamCrest(
    logoUrl: String,
    abbreviation: String,
    size: Dp = 36.dp,
    accentColor: Color = TurfEmerald
) {
    val haloBrush = remember(accentColor) {
        Brush.radialGradient(
            colors = listOf(
                accentColor.copy(alpha = 0.28f),
                accentColor.copy(alpha = 0.08f),
                Color.Transparent
            )
        )
    }
    if (logoUrl.isNotBlank()) {
        val context = LocalContext.current
        val sizePx = with(LocalDensity.current) { size.roundToPx().coerceAtLeast(32) }
        val request = remember(logoUrl, sizePx) {
            ImageRequest.Builder(context)
                .data(logoUrl)
                .size(sizePx)
                .memoryCacheKey("${logoUrl}_$sizePx")
                .diskCacheKey(logoUrl)
                .crossfade(100)
                .build()
        }
        var showFallback by remember(logoUrl) { mutableStateOf(true) }
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(haloBrush)
                .background(GlassSurface.copy(alpha = 0.72f))
                .border(0.85.dp, accentColor.copy(alpha = 0.34f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (showFallback) {
                TeamMonogramFallback(
                    abbreviation = abbreviation,
                    size = size,
                    accentColor = accentColor
                )
            }
            AsyncImage(
                model = request,
                contentDescription = "Escudo de $abbreviation",
                modifier = Modifier
                    .matchParentSize()
                    .padding((size * 0.11f).coerceIn(2.dp, 5.dp)),
                contentScale = ContentScale.Fit,
                onSuccess = { showFallback = false },
                onError = { showFallback = true }
            )
        }
    } else {
        TeamMonogramFallback(abbreviation = abbreviation, size = size, accentColor = accentColor)
    }
}

@Composable
private fun TeamMonogramFallback(
    abbreviation: String,
    size: Dp,
    accentColor: Color
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(accentColor.copy(alpha = 0.16f))
            .border(1.dp, accentColor.copy(alpha = 0.5f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = abbreviation.take(3).uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = accentColor,
            maxLines = 1
        )
    }
}

@Composable
fun LivePulseBadge(label: String = "EN VIVO") {
    val transition = rememberInfiniteTransition(label = "liveDot")
    val alpha by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(750),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dotAlpha"
    )

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = LiveCrimsonContainer,
        border = androidx.compose.foundation.BorderStroke(1.dp, LiveCrimson.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .alpha(alpha)
                    .clip(CircleShape)
                    .background(LiveCrimson)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontFeatureSettings = TabularNumFeature
                ),
                color = LiveCrimson
            )
        }
    }
}

@Composable
fun AnimatedLiveClockBadge(
    label: String,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "liveClockDot")
    val dotAlpha by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(750),
            repeatMode = RepeatMode.Reverse
        ),
        label = "liveClockDotAlpha"
    )
    var previousLabel by remember { mutableStateOf(label) }
    var flashActive by remember { mutableStateOf(false) }

    LaunchedEffect(label) {
        if (label != previousLabel) {
            previousLabel = label
            flashActive = true
            delay(850L)
            flashActive = false
        }
    }

    val containerColor by animateColorAsState(
        targetValue = if (flashActive) TacticalCyan.copy(alpha = 0.28f) else LiveCrimsonContainer,
        animationSpec = tween(durationMillis = 360),
        label = "clockFlashContainer"
    )
    val borderColor by animateColorAsState(
        targetValue = if (flashActive) TacticalCyan.copy(alpha = 0.90f) else LiveCrimson.copy(alpha = 0.50f),
        animationSpec = tween(durationMillis = 360),
        label = "clockFlashBorder"
    )
    val textColor by animateColorAsState(
        targetValue = if (flashActive) TacticalCyan else LiveCrimson,
        animationSpec = tween(durationMillis = 320),
        label = "clockFlashText"
    )

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .alpha(dotAlpha)
                    .clip(CircleShape)
                    .background(if (flashActive) TacticalCyan else LiveCrimson)
            )
            Spacer(Modifier.width(5.dp))
            AnimatedContent(
                targetState = label,
                transitionSpec = {
                    (fadeIn(tween(220)) + slideInVertically(tween(220)) { -it / 3 })
                        .togetherWith(fadeOut(tween(180)) + slideOutVertically(tween(180)) { it / 3 })
                },
                label = "animatedLiveClock"
            ) { targetLabel ->
                Text(
                    text = targetLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontFeatureSettings = TabularNumFeature
                    ),
                    color = textColor,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun AnimatedLiveScoreDisplay(
    homeScore: Int,
    awayScore: Int,
    isLive: Boolean,
    separator: String = " - ",
    textStyle: TextStyle = MaterialTheme.typography.headlineSmall.copy(
        fontWeight = FontWeight.ExtraBold,
        fontSize = 23.sp,
        letterSpacing = 1.sp,
        fontFeatureSettings = TabularNumFeature
    ),
    showContainer: Boolean = true,
    modifier: Modifier = Modifier
) {
    val scoreKey = "$homeScore:$awayScore"
    var previousScoreKey by remember { mutableStateOf(scoreKey) }
    var flashActive by remember { mutableStateOf(false) }

    LaunchedEffect(scoreKey, isLive) {
        if (scoreKey != previousScoreKey) {
            previousScoreKey = scoreKey
            if (isLive) {
                flashActive = true
                delay(1_150L)
                flashActive = false
            }
        }
    }

    val containerColor by animateColorAsState(
        targetValue = when {
            flashActive -> TurfEmerald.copy(alpha = 0.28f)
            isLive -> PitchObsidian.copy(alpha = 0.90f)
            else -> PitchObsidian.copy(alpha = 0.72f)
        },
        animationSpec = tween(durationMillis = 400),
        label = "scoreFlashBg"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            flashActive -> TurfEmerald
            isLive -> LiveCrimson.copy(alpha = 0.65f)
            else -> BorderSubtle
        },
        animationSpec = tween(durationMillis = 400),
        label = "scoreFlashBorder"
    )
    val scoreColor by animateColorAsState(
        targetValue = when {
            flashActive -> TurfEmerald
            isLive -> LiveCrimson
            else -> MaterialTheme.colorScheme.onSurface
        },
        animationSpec = tween(durationMillis = 360),
        label = "scoreFlashText"
    )

    val scoreContent: @Composable () -> Unit = {
        AnimatedContent(
            targetState = "$homeScore$separator$awayScore",
            transitionSpec = {
                (fadeIn(tween(260)) + slideInVertically(tween(260)) { -it / 2 })
                    .togetherWith(fadeOut(tween(200)) + slideOutVertically(tween(200)) { it / 2 })
            },
            label = "animatedLiveScore"
        ) { targetScore ->
            Text(
                text = targetScore,
                style = textStyle.copy(fontFeatureSettings = TabularNumFeature),
                color = scoreColor,
                maxLines = 1,
                modifier = if (showContainer) Modifier.padding(horizontal = 12.dp, vertical = 7.dp) else Modifier
            )
        }
    }

    if (showContainer) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = containerColor,
            border = BorderStroke(if (flashActive) 1.5.dp else 1.dp, borderColor),
            modifier = modifier
        ) {
            scoreContent()
        }
    } else {
        Box(
            modifier = modifier
                .clip(RoundedCornerShape(12.dp))
                .background(if (flashActive) TurfEmerald.copy(alpha = 0.22f) else Color.Transparent)
                .padding(horizontal = 8.dp, vertical = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            scoreContent()
        }
    }
}

@Composable
fun ProbabilityTriBar(
    prediction: MatchPrediction,
    homeShortName: String,
    awayShortName: String,
    compact: Boolean = false,
    isAmericanFootball: Boolean = false
) {
    val showMiddleTie = !isAmericanFootball || prediction.drawProb > 1
    val total = if (showMiddleTie) {
        (prediction.homeWinProb + prediction.drawProb + prediction.awayWinProb).coerceAtLeast(1)
    } else {
        (prediction.homeWinProb + prediction.awayWinProb).coerceAtLeast(1)
    }
    val hWeight = (prediction.homeWinProb.toFloat() / total).coerceAtLeast(0.08f)
    val dWeight = (prediction.drawProb.toFloat() / total).coerceAtLeast(0.05f)
    val aWeight = (prediction.awayWinProb.toFloat() / total).coerceAtLeast(0.08f)

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "$homeShortName ${prediction.homeWinProb}%",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = TurfEmerald,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (showMiddleTie) {
                Text(
                    text = if (isAmericanFootball) "TE ${prediction.drawProb}%" else "Empate ${prediction.drawProb}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = AmberGold
                )
            }
            Text(
                text = "$awayShortName ${prediction.awayWinProb}%",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = TacticalCyan,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (compact) 6.dp else 9.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(CarbonHighlight),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(hWeight)
                    .fillMaxHeight()
                    .background(TurfEmerald)
            )
            if (showMiddleTie) {
                Box(
                    modifier = Modifier
                        .weight(dWeight)
                        .fillMaxHeight()
                        .background(AmberGold)
                )
            }
            Box(
                modifier = Modifier
                    .weight(aWeight)
                    .fillMaxHeight()
                    .background(TacticalCyan)
            )
        }
    }
}

@Composable
fun StatComparisonRow(stat: MatchStatItem) {
    val maxVal = maxOf(stat.homeValue, stat.awayValue, 0.001f)
    val homeBarFrac = if (stat.homeValue <= 0f) 0f else (stat.homeValue / maxVal).coerceIn(0.06f, 1f)
    val awayBarFrac = if (stat.awayValue <= 0f) 0f else (stat.awayValue / maxVal).coerceIn(0.06f, 1f)
    val homeLeads = stat.homeValue > stat.awayValue
    val awayLeads = stat.awayValue > stat.homeValue

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stat.homeDisplay,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = if (homeLeads) FontWeight.ExtraBold else FontWeight.SemiBold,
                    fontFeatureSettings = TabularNumFeature
                ),
                color = if (homeLeads) TurfEmerald else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stat.label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
            Text(
                text = stat.awayDisplay,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = if (awayLeads) FontWeight.ExtraBold else FontWeight.SemiBold,
                    fontFeatureSettings = TabularNumFeature
                ),
                color = if (awayLeads) TacticalCyan else MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(Modifier.height(6.dp))
        // Symmetrical dual bars growing outward from center
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            // Home bar: grows from center toward the LEFT
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(topStart = 999.dp, bottomStart = 999.dp, topEnd = 2.dp, bottomEnd = 2.dp))
                    .background(PitchObsidian.copy(alpha = 0.85f)),
                contentAlignment = Alignment.CenterEnd
            ) {
                if (homeBarFrac > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(homeBarFrac)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(topStart = 999.dp, bottomStart = 999.dp, topEnd = 2.dp, bottomEnd = 2.dp))
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        TurfEmerald.copy(alpha = if (homeLeads) 1f else 0.55f),
                                        TurfEmerald.copy(alpha = if (homeLeads) 0.72f else 0.32f)
                                    )
                                )
                            )
                    )
                }
            }

            // Center luminous anchor tick
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .height(9.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(GlassLuminousEdge)
            )

            // Away bar: grows from center toward the RIGHT
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(topStart = 2.dp, bottomStart = 2.dp, topEnd = 999.dp, bottomEnd = 999.dp))
                    .background(PitchObsidian.copy(alpha = 0.85f)),
                contentAlignment = Alignment.CenterStart
            ) {
                if (awayBarFrac > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(awayBarFrac)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(topStart = 2.dp, bottomStart = 2.dp, topEnd = 999.dp, bottomEnd = 999.dp))
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        TacticalCyan.copy(alpha = if (awayLeads) 0.72f else 0.32f),
                                        TacticalCyan.copy(alpha = if (awayLeads) 1f else 0.55f)
                                    )
                                )
                            )
                    )
                }
            }
        }
    }
}

private val DrawNeutralGray = Color(0xFF82909F)

@Composable
fun VedBadgesRow(
    matches: List<RecentTeamMatch>,
    fallbackForm: String = ""
) {
    if (matches.isEmpty()) {
        FormBadgesRow(form = fallbackForm)
        return
    }
    val ordered = remember(matches) {
        val lastFive = matches.take(5).reversed().map { it.vedLetter }
        val padCount = (5 - lastFive.size).coerceAtLeast(0)
        List(padCount) { "-" } + lastFive
    }
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        ordered.forEach { letter ->
            val (bg, fg, borderCol) = when (letter) {
                "V" -> Triple(TurfEmerald, Color(0xFF06130D), TurfEmerald)
                "E" -> Triple(DrawNeutralGray, Color(0xFF0B1117), DrawNeutralGray)
                "D" -> Triple(LiveCrimson, Color.White, LiveCrimson)
                else -> Triple(CarbonElevated, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f), BorderSubtle)
            }
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(bg)
                    .border(0.75.dp, borderCol.copy(alpha = 0.85f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = letter,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 10.sp
                    ),
                    color = fg,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun FormBadgesRow(form: String) {
    if (form.isBlank()) return
    val normalized = remember(form) {
        val clean = form.replace("-", "").trim().uppercase()
        val isEnglishForm = clean.contains('W') || clean.contains('L')
        val letters = clean.takeLast(5).map { ch ->
            when {
                ch == 'W' || ch == 'G' || ch == 'V' -> "V"
                ch == 'E' || ch == 'T' || (ch == 'D' && isEnglishForm) -> "E"
                else -> "D"
            }
        }
        val padCount = (5 - letters.size).coerceAtLeast(0)
        List(padCount) { "-" } + letters
    }
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        normalized.forEach { label ->
            val (bg, fg, borderCol) = when (label) {
                "V" -> Triple(TurfEmerald, Color(0xFF06130D), TurfEmerald)
                "E" -> Triple(DrawNeutralGray, Color(0xFF0B1117), DrawNeutralGray)
                "D" -> Triple(LiveCrimson, Color.White, LiveCrimson)
                else -> Triple(CarbonElevated, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f), BorderSubtle)
            }
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(bg)
                    .border(0.75.dp, borderCol.copy(alpha = 0.85f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 10.sp
                    ),
                    color = fg,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun MetricPill(
    label: String,
    value: String,
    accent: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = CarbonElevated,
        border = androidx.compose.foundation.BorderStroke(1.dp, BorderSubtle)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = accent,
                maxLines = 1
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun KnockoutStageBadge(
    stageLabel: String,
    modifier: Modifier = Modifier
) {
    if (stageLabel.isBlank()) return
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = AmberGold.copy(alpha = 0.14f),
        border = androidx.compose.foundation.BorderStroke(1.dp, AmberGold.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.EmojiEvents,
                contentDescription = "Fase de eliminación directa",
                tint = AmberGold,
                modifier = Modifier.size(13.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = stageLabel.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = AmberGold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
