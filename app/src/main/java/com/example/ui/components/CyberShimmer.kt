package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonHighlight
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.LiveCrimson
import com.example.ui.theme.PitchObsidian
import com.example.ui.theme.TacticalCyan
import com.example.ui.theme.TurfEmerald
import com.example.ui.theme.cyberPitchBorderBrush

@Composable
fun rememberCyberShimmerBrush(
    accentColor: Color = TurfEmerald
): Brush {
    val transition = rememberInfiniteTransition(label = "cyber_shimmer")
    val translateAnim by transition.animateFloat(
        initialValue = -350f,
        targetValue = 1350f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1150, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "cyber_shimmer_offset"
    )
    val shimmerColors = listOf(
        CarbonElevated,
        CarbonHighlight.copy(alpha = 0.92f),
        accentColor.copy(alpha = 0.22f),
        CarbonHighlight.copy(alpha = 0.92f),
        CarbonElevated
    )
    return Brush.linearGradient(
        colors = shimmerColors,
        start = Offset(x = translateAnim, y = translateAnim * 0.25f),
        end = Offset(x = translateAnim + 420f, y = translateAnim * 0.25f + 220f)
    )
}

@Composable
fun ShimmerBlock(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(8.dp),
    accentColor: Color = TurfEmerald
) {
    val brush = rememberCyberShimmerBrush(accentColor = accentColor)
    Box(
        modifier = modifier
            .clip(shape)
            .background(brush)
    )
}

@Composable
fun MatchesListShimmerSkeleton(
    isLive: Boolean = false,
    itemCount: Int = 4,
    modifier: Modifier = Modifier
) {
    val accent = if (isLive) LiveCrimson else TurfEmerald
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!isLive) {
            item(key = "shimmer_top_banner", contentType = "shimmer_top_banner") {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = CarbonSurface,
                    border = BorderStroke(1.dp, cyberPitchBorderBrush(0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ShimmerBlock(Modifier.width(170.dp).height(16.dp), accentColor = AmberGold)
                            ShimmerBlock(Modifier.width(68.dp).height(20.dp), shape = RoundedCornerShape(999.dp), accentColor = TurfEmerald)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            repeat(3) {
                                ShimmerBlock(
                                    modifier = Modifier.weight(1f).height(56.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    accentColor = TacticalCyan
                                )
                            }
                        }
                    }
                }
            }
        }

        items(
            count = itemCount,
            key = { "shimmer_match_card_$it" },
            contentType = { "shimmer_match_card" }
        ) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = CarbonSurface,
                border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ShimmerBlock(Modifier.width(130.dp).height(14.dp), accentColor = accent)
                        ShimmerBlock(Modifier.width(86.dp).height(22.dp), shape = RoundedCornerShape(999.dp), accentColor = TacticalCyan)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ShimmerBlock(Modifier.size(38.dp), shape = CircleShape, accentColor = TurfEmerald)
                            ShimmerBlock(Modifier.fillMaxWidth(0.75f).height(14.dp), accentColor = TurfEmerald)
                        }
                        ShimmerBlock(
                            modifier = Modifier
                                .padding(horizontal = 8.dp)
                                .width(74.dp)
                                .height(46.dp),
                            shape = RoundedCornerShape(14.dp),
                            accentColor = accent
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ShimmerBlock(Modifier.size(38.dp), shape = CircleShape, accentColor = TacticalCyan)
                            ShimmerBlock(Modifier.fillMaxWidth(0.75f).height(14.dp), accentColor = TacticalCyan)
                        }
                    }

                    ShimmerBlock(
                        modifier = Modifier.fillMaxWidth().height(12.dp),
                        shape = RoundedCornerShape(999.dp),
                        accentColor = accent
                    )
                }
            }
        }
    }
}

@Composable
fun AiAnalysisShimmerSkeleton(
    accentColor: Color = AmberGold,
    statusLabel: String = "Recopilando splits, bajas, H2H y calibrando IA...",
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ShimmerBlock(Modifier.weight(1f).height(20.dp), accentColor = accentColor)
            Spacer(Modifier.width(10.dp))
            ShimmerBlock(Modifier.width(96.dp).height(24.dp), shape = RoundedCornerShape(999.dp), accentColor = TurfEmerald)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ShimmerBlock(Modifier.weight(1.4f).height(58.dp), shape = RoundedCornerShape(12.dp), accentColor = TurfEmerald)
            ShimmerBlock(Modifier.weight(1f).height(58.dp), shape = RoundedCornerShape(12.dp), accentColor = TacticalCyan)
        }
        ShimmerBlock(Modifier.fillMaxWidth().height(16.dp), shape = RoundedCornerShape(999.dp), accentColor = TurfEmerald)
        ShimmerBlock(Modifier.fillMaxWidth().height(42.dp), shape = RoundedCornerShape(10.dp), accentColor = accentColor)
        ShimmerBlock(Modifier.fillMaxWidth(0.84f).height(14.dp), accentColor = TacticalCyan)
        Text(
            text = statusLabel,
            style = MaterialTheme.typography.labelMedium,
            color = accentColor
        )
    }
}

@Composable
fun CompactAiShimmerCard(
    message: String,
    accentColor: Color = TurfEmerald,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = PitchObsidian.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.50f))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ShimmerBlock(Modifier.width(160.dp).height(14.dp), accentColor = accentColor)
                ShimmerBlock(Modifier.width(56.dp).height(16.dp), shape = RoundedCornerShape(999.dp), accentColor = TacticalCyan)
            }
            ShimmerBlock(Modifier.fillMaxWidth().height(32.dp), shape = RoundedCornerShape(10.dp), accentColor = accentColor)
            Text(
                text = message,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = accentColor
            )
        }
    }
}

@Composable
fun MatchDetailShimmerSkeleton(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = CarbonSurface,
            border = BorderStroke(1.dp, cyberPitchBorderBrush(0.4f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                ShimmerBlock(Modifier.width(140.dp).height(22.dp), shape = RoundedCornerShape(999.dp), accentColor = TacticalCyan)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ShimmerBlock(Modifier.size(54.dp), shape = CircleShape, accentColor = TurfEmerald)
                        ShimmerBlock(Modifier.width(74.dp).height(14.dp), accentColor = TurfEmerald)
                    }
                    ShimmerBlock(Modifier.width(86.dp).height(46.dp), shape = RoundedCornerShape(12.dp), accentColor = TacticalCyan)
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ShimmerBlock(Modifier.size(54.dp), shape = CircleShape, accentColor = TacticalCyan)
                        ShimmerBlock(Modifier.width(74.dp).height(14.dp), accentColor = TacticalCyan)
                    }
                }
            }
        }
        ShimmerBlock(
            modifier = Modifier.fillMaxWidth().height(190.dp),
            shape = MaterialTheme.shapes.large,
            accentColor = TurfEmerald
        )
        ShimmerBlock(
            modifier = Modifier.fillMaxWidth().height(42.dp),
            shape = RoundedCornerShape(14.dp),
            accentColor = TacticalCyan
        )
        AiAnalysisShimmerSkeleton(accentColor = TurfEmerald, statusLabel = "Cargando telemetría, alineaciones y cuotas...")
    }
}

@Composable
fun FavoriteClubCalendarShimmerContent(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ShimmerBlock(Modifier.fillMaxWidth().height(64.dp), shape = RoundedCornerShape(12.dp), accentColor = TurfEmerald)
        repeat(3) {
            ShimmerBlock(Modifier.fillMaxWidth().height(44.dp), shape = RoundedCornerShape(10.dp), accentColor = TacticalCyan)
        }
    }
}

@Composable
fun PlayersListShimmerSkeleton(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            repeat(2) {
                ShimmerBlock(
                    modifier = Modifier.weight(1f).height(126.dp),
                    shape = MaterialTheme.shapes.medium,
                    accentColor = TurfEmerald
                )
            }
        }
        ShimmerBlock(Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(14.dp), accentColor = TacticalCyan)
        repeat(4) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = CarbonSurface,
                border = BorderStroke(1.dp, TurfEmerald.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ShimmerBlock(Modifier.size(46.dp), shape = CircleShape, accentColor = TurfEmerald)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            ShimmerBlock(Modifier.fillMaxWidth(0.65f).height(15.dp), accentColor = TurfEmerald)
                            ShimmerBlock(Modifier.fillMaxWidth(0.45f).height(12.dp), accentColor = TacticalCyan)
                        }
                    }
                    ShimmerBlock(Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(10.dp), accentColor = TurfEmerald)
                }
            }
        }
    }
}

@Composable
fun StandingsShimmerSkeleton(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        shape = MaterialTheme.shapes.large,
        color = CarbonSurface,
        border = BorderStroke(1.dp, cyberPitchBorderBrush(0.35f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ShimmerBlock(Modifier.fillMaxWidth().height(28.dp), shape = RoundedCornerShape(8.dp), accentColor = TurfEmerald)
            repeat(10) {
                ShimmerBlock(Modifier.fillMaxWidth().height(36.dp), shape = RoundedCornerShape(8.dp), accentColor = TacticalCyan)
            }
        }
    }
}
