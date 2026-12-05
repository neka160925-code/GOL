package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.FeaturedPlayerSummary
import com.example.data.FootballMatch
import com.example.data.SportMode
import com.example.data.Top3DuelAiInsight
import com.example.data.Top3MatchupBuilder
import com.example.data.Top3PlayerPair
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.PitchObsidian
import com.example.ui.theme.TacticalCyan
import com.example.ui.theme.TacticalCyanContainer
import com.example.ui.theme.TurfEmerald
import com.example.ui.theme.TurfEmeraldContainer
import com.example.ui.theme.cyberPitchBorderBrush
import com.example.viewmodel.Top3AiUiState

@Composable
fun Top3KeyPlayersComparisonSection(
    match: FootballMatch,
    top3AiState: Top3AiUiState,
    isMatchLoading: Boolean,
    onAnalyzeWithAi: () -> Unit,
    onSelectPlayer: (FeaturedPlayerSummary) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val pairs = remember(
        match.id,
        match.homePlayers,
        match.awayPlayers,
        match.featuredPlayers,
        match.homeInjuries,
        match.awayInjuries,
        match.homeRecentForm,
        match.awayRecentForm
    ) {
        Top3MatchupBuilder.buildPairs(match)
    }

    if (pairs.isEmpty()) {
        if (isMatchLoading) {
            Surface(
                modifier = modifier
                    .fillMaxWidth()
                    .testTag("top3_key_comparison_loading"),
                shape = MaterialTheme.shapes.large,
                color = CarbonSurface,
                border = BorderStroke(1.dp, cyberPitchBorderBrush(0.55f))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Comparativa Top 3 Jugadores Clave",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    ShimmerBlock(
                        modifier = Modifier
                            .fillMaxWidth(0.72f)
                            .height(14.dp)
                    )
                    ShimmerBlock(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(96.dp),
                        shape = RoundedCornerShape(14.dp)
                    )
                    ShimmerBlock(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(96.dp),
                        shape = RoundedCornerShape(14.dp)
                    )
                }
            }
        }
        return
    }

    val aiResult = (top3AiState as? Top3AiUiState.Success)?.result
    val isAiLoading = top3AiState is Top3AiUiState.Loading

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("top3_key_comparison_section"),
        shape = MaterialTheme.shapes.large,
        color = CarbonSurface,
        border = BorderStroke(1.dp, cyberPitchBorderBrush(0.65f)),
        tonalElevation = 4.dp
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = TurfEmeraldContainer,
                        border = BorderStroke(0.75.dp, TurfEmerald.copy(alpha = 0.55f))
                    ) {
                        Icon(
                            imageVector = Icons.Default.CompareArrows,
                            contentDescription = "Comparativa Top 3",
                            tint = TurfEmerald,
                            modifier = Modifier
                                .padding(6.dp)
                                .size(18.dp)
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Comparativa Top 3 Jugadores Clave",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (match.sport == SportMode.AMERICAN_FOOTBALL) {
                                "Yardas por partido, touchdowns y volumen vs. defensa rival"
                            } else {
                                "Últimos 5 juegos, goles, asistencias y tiros al arco por partido"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(Modifier.width(6.dp))

                when {
                    isAiLoading -> {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = TacticalCyanContainer,
                            border = BorderStroke(0.75.dp, TacticalCyan.copy(alpha = 0.65f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = TacticalCyan,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "IA...",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = TacticalCyan
                                )
                            }
                        }
                    }

                    aiResult != null -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = TurfEmeraldContainer,
                                border = BorderStroke(0.75.dp, TurfEmerald.copy(alpha = 0.65f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        tint = TurfEmerald,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(Modifier.width(3.dp))
                                    Text(
                                        text = "IA Gemini",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = TurfEmerald
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onAnalyzeWithAi()
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(36.dp)
                                    .testTag("top3_recalculate_ai_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Recalcular impacto con IA",
                                    tint = TacticalCyan,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    else -> {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = TacticalCyanContainer,
                            border = BorderStroke(0.75.dp, TacticalCyan.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onAnalyzeWithAi()
                                }
                                .testTag("top3_calculate_ai_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = "Calcular probabilidad con IA",
                                    tint = TacticalCyan,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Impacto IA",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = TacticalCyan
                                )
                            }
                        }
                    }
                }
            }

            // Team side legend strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(PitchObsidian.copy(alpha = 0.85f))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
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
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "${match.homeTeam.shortName} (Local)",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = TurfEmerald
                    )
                }
                Text(
                    text = "TOP ${pairs.size} VS TOP ${pairs.size}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 10.sp
                    ),
                    color = AmberGold
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${match.awayTeam.shortName} (Visita)",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = TacticalCyan
                    )
                    Spacer(Modifier.width(5.dp))
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(TacticalCyan)
                    )
                }
            }

            // AI summary headline or loading shimmer strip
            if (isAiLoading) {
                ShimmerBlock(
                    modifier = Modifier
                        .fillMaxWidth(0.9f)
                        .height(18.dp),
                    shape = RoundedCornerShape(8.dp)
                )
            } else if (aiResult != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = PitchObsidian.copy(alpha = 0.78f),
                    border = BorderStroke(0.75.dp, TurfEmerald.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = TurfEmerald,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = aiResult.summaryHeadline,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                lineHeight = 15.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            } else if (top3AiState is Top3AiUiState.Error) {
                Text(
                    text = "${top3AiState.message} (mostrando estimación estadística base)",
                    style = MaterialTheme.typography.labelSmall,
                    color = AmberGold
                )
            }

            // 3 Face-to-Face Duel Cards
            pairs.forEach { pair ->
                val activeInsight = aiResult?.duels?.firstOrNull { it.duelIndex == pair.duelIndex }
                    ?: pair.baselineInsight
                Top3FaceToFaceDuelCard(
                    pair = pair,
                    insight = activeInsight,
                    sport = match.sport,
                    isAiRefined = aiResult?.isAiGenerated == true,
                    isAiLoading = isAiLoading,
                    onSelectPlayer = onSelectPlayer
                )
            }
        }
    }
}

@Composable
private fun Top3FaceToFaceDuelCard(
    pair: Top3PlayerPair,
    insight: Top3DuelAiInsight,
    sport: SportMode,
    isAiRefined: Boolean,
    isAiLoading: Boolean,
    onSelectPlayer: (FeaturedPlayerSummary) -> Unit
) {
    val homeMetrics = remember(pair.homePlayer, sport) {
        Top3MatchupBuilder.extractCompactMetrics(pair.homePlayer, sport)
    }
    val awayMetrics = remember(pair.awayPlayer, sport) {
        Top3MatchupBuilder.extractCompactMetrics(pair.awayPlayer, sport)
    }

    val badgeColor = when (insight.winningSide) {
        "HOME" -> TurfEmerald
        "AWAY" -> TacticalCyan
        else -> AmberGold
    }

    val animatedHomeShare by animateFloatAsState(
        targetValue = (insight.homeImpactProb / 100f).coerceIn(0.15f, 0.85f),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.8f),
        label = "top3HomeShare_${pair.duelIndex}"
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("top3_duel_card_${pair.duelIndex}"),
        shape = RoundedCornerShape(14.dp),
        color = CarbonElevated,
        border = BorderStroke(0.9.dp, BorderSubtle)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Top tag row: Duel # + AI Impact Standout Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = PitchObsidian,
                    border = BorderStroke(0.6.dp, BorderSubtle)
                ) {
                    Text(
                        text = "DUELO #${pair.duelIndex + 1}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 10.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Spacer(Modifier.width(6.dp))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = badgeColor.copy(alpha = 0.14f),
                    border = BorderStroke(0.7.dp, badgeColor.copy(alpha = 0.55f)),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Text(
                        text = buildString {
                            if (isAiRefined) append("✨ ")
                            append(insight.standoutBadge.ifBlank { "Impacto equilibrado" })
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp
                        ),
                        color = badgeColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }

            // Face-to-Face Players Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Top3CompactPlayerColumn(
                    player = pair.homePlayer,
                    metrics = homeMetrics,
                    accent = TurfEmerald,
                    isHomeSide = true,
                    onClick = { onSelectPlayer(pair.homePlayer) },
                    modifier = Modifier.weight(1f)
                )

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 5.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = PitchObsidian,
                        border = BorderStroke(1.dp, cyberPitchBorderBrush(0.75f))
                    ) {
                        Text(
                            text = "VS",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 9.sp
                            ),
                            color = AmberGold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                    }
                }

                Top3CompactPlayerColumn(
                    player = pair.awayPlayer,
                    metrics = awayMetrics,
                    accent = TacticalCyan,
                    isHomeSide = false,
                    onClick = { onSelectPlayer(pair.awayPlayer) },
                    modifier = Modifier.weight(1f)
                )
            }

            // Comparative AI Impact Probability Bar (#00E676 vs #00B0FF)
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${insight.homeImpactProb}% ${pair.homePlayer.shortName}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 10.sp
                        ),
                        color = TurfEmerald,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = if (isAiLoading) "IA ajustando..." else "Prob. destacar",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    Text(
                        text = "${pair.awayPlayer.shortName} ${insight.awayImpactProb}%",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 10.sp
                        ),
                        color = TacticalCyan,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (isAiLoading) {
                    ShimmerBlock(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp),
                        shape = RoundedCornerShape(999.dp)
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(PitchObsidian)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(animatedHomeShare)
                                .fillMaxHeight()
                                .background(TurfEmerald)
                        )
                        Box(
                            modifier = Modifier
                                .width(2.dp)
                                .fillMaxHeight()
                                .background(PitchObsidian)
                        )
                        Box(
                            modifier = Modifier
                                .weight((1f - animatedHomeShare).coerceAtLeast(0.15f))
                                .fillMaxHeight()
                                .background(TacticalCyan)
                        )
                    }
                }
            }

            // Full Tactical Rationale without truncation
            if (insight.rationale.isNotBlank()) {
                Text(
                    text = insight.rationale,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, lineHeight = 15.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun Top3CompactPlayerColumn(
    player: FeaturedPlayerSummary,
    metrics: Top3MatchupBuilder.CompactMetricsDisplay,
    accent: Color,
    isHomeSide: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val alignHoriz = if (isHomeSide) Alignment.Start else Alignment.End
    val textAlign = if (isHomeSide) TextAlign.Start else TextAlign.End
    val posLabel = player.position.ifBlank { "JUG" }
    val jerseyTag = player.jersey.takeIf { it.isNotBlank() }?.let { "#$it" } ?: ""

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(PitchObsidian.copy(alpha = 0.72f))
            .clickable(onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = alignHoriz,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Avatar + Jersey & Position
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (isHomeSide) Arrangement.Start else Arrangement.End
        ) {
            if (isHomeSide) {
                PlayerAvatar(
                    headshotUrl = player.headshotUrl,
                    name = player.name,
                    jersey = player.jersey,
                    accentColor = accent,
                    size = 34.dp
                )
                Spacer(Modifier.width(6.dp))
            }
            Column(
                horizontalAlignment = alignHoriz,
                modifier = Modifier.weight(1f, fill = false)
            ) {
                Text(
                    text = player.shortName.ifBlank { player.name },
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = textAlign
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = accent.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = if (jerseyTag.isNotBlank()) "$posLabel • $jerseyTag" else posLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.sp
                            ),
                            color = accent,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
            }
            if (!isHomeSide) {
                Spacer(Modifier.width(6.dp))
                PlayerAvatar(
                    headshotUrl = player.headshotUrl,
                    name = player.name,
                    jersey = player.jersey,
                    accentColor = accent,
                    size = 34.dp
                )
            }
        }

        // Highlighted Primary Stat Pill
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(7.dp),
            color = accent.copy(alpha = 0.12f),
            border = BorderStroke(0.6.dp, accent.copy(alpha = 0.4f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 7.dp, vertical = 5.dp),
                horizontalAlignment = alignHoriz,
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    text = metrics.primaryStatLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = textAlign,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = metrics.primaryStatValue,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 10.5.sp,
                        lineHeight = 13.sp
                    ),
                    color = accent,
                    textAlign = textAlign,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Recent form + sport-specific stats + volume (10.sp, sin recortes)
        Text(
            text = metrics.recentFormLabel,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 10.sp,
                lineHeight = 13.sp
            ),
            color = AmberGold,
            textAlign = textAlign,
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            text = metrics.secondaryLine,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                lineHeight = 13.sp
            ),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = textAlign,
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            text = metrics.volumeLine,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                lineHeight = 13.sp
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = textAlign,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
