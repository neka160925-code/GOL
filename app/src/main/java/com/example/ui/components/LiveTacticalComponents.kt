package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.FootballMatch
import com.example.data.LiveMomentumCalculator
import com.example.data.LiveMomentumMetrics
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.LiveCrimson
import com.example.ui.theme.LiveCrimsonContainer
import com.example.ui.theme.PitchObsidian
import com.example.ui.theme.TacticalCyan
import com.example.ui.theme.TacticalCyanContainer
import com.example.ui.theme.TurfEmerald
import com.example.ui.theme.TurfEmeraldContainer
import com.example.viewmodel.LiveTacticalUiState

@Composable
fun LiveMomentumThermometerBar(
    match: FootballMatch,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val momentum: LiveMomentumMetrics = LiveMomentumCalculator.calculate(match)
    val animatedShare by animateFloatAsState(
        targetValue = (momentum.homePushPct / 100f).coerceIn(0.08f, 0.92f),
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        label = "momentumShare"
    )
    val highPressurePulse by rememberInfiniteTransition(label = "highPressurePulse").animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(750, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pressureAlpha"
    )

    val containerBorderColor = when {
        momentum.isHomeHighPressure -> TurfEmerald.copy(alpha = 0.65f)
        momentum.isAwayHighPressure -> TacticalCyan.copy(alpha = 0.65f)
        else -> BorderSubtle
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("live_momentum_thermometer_${match.id}"),
        shape = RoundedCornerShape(12.dp),
        color = PitchObsidian,
        border = BorderStroke(1.dp, containerBorderColor)
    ) {
        Column(
            modifier = Modifier.padding(
                horizontal = if (compact) 10.dp else 12.dp,
                vertical = if (compact) 8.dp else 10.dp
            )
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = "${match.homeTeam.abbreviation} ${momentum.homePushPct}%",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = if (compact) 10.5.sp else 11.5.sp
                        ),
                        color = TurfEmerald
                    )
                    if (momentum.isHomeHighPressure) {
                        HighPressureIndicatorBadge(
                            teamAbbr = match.homeTeam.abbreviation,
                            pulseAlpha = highPressurePulse
                        )
                    }
                }

                Text(
                    text = "MOMENTUM",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 9.5.sp,
                        letterSpacing = 0.7.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (momentum.isAwayHighPressure) {
                        HighPressureIndicatorBadge(
                            teamAbbr = match.awayTeam.abbreviation,
                            pulseAlpha = highPressurePulse
                        )
                    }
                    Text(
                        text = "${momentum.awayPushPct}% ${match.awayTeam.abbreviation}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = if (compact) 10.5.sp else 11.5.sp
                        ),
                        color = TacticalCyan
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            // Visual gradient thermometer bar with glowing equilibrium notch
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (compact) 9.dp else 11.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                TacticalCyan.copy(alpha = 0.60f),
                                TacticalCyan
                            )
                        )
                    )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animatedShare)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(topStart = 999.dp, bottomStart = 999.dp))
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    TurfEmerald,
                                    TurfEmerald.copy(alpha = 0.85f)
                                )
                            )
                        )
                )
                // Center 50% threshold tick
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .width(1.5.dp)
                        .fillMaxHeight()
                        .background(PitchObsidian.copy(alpha = 0.85f))
                )
            }

            if (momentum.hasLiveTelemetry) {
                Spacer(Modifier.height(5.dp))
                val telemetryCaption = if (momentum.isAmericanFootball) {
                    "Dominio: Yardas ${momentum.homeTotalYards}-${momentum.awayTotalYards} • 1stD ${momentum.homeFirstDowns}-${momentum.awayFirstDowns} • Pos. ${momentum.homePossessionPct}%-${momentum.awayPossessionPct}%"
                } else {
                    "Posesión ${momentum.homePossessionPct}%-${momentum.awayPossessionPct}% • Al arco ${momentum.homeShotsOnTarget}-${momentum.awayShotsOnTarget} • Córners ${momentum.homeCorners}-${momentum.awayCorners}"
                }
                Text(
                    text = telemetryCaption,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun HighPressureIndicatorBadge(
    teamAbbr: String,
    pulseAlpha: Float
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = LiveCrimsonContainer,
        border = BorderStroke(1.dp, LiveCrimson.copy(alpha = pulseAlpha)),
        modifier = Modifier.testTag("high_pressure_badge_$teamAbbr")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = Icons.Default.LocalFireDepartment,
                contentDescription = "Alta presión",
                tint = AmberGold,
                modifier = Modifier.size(11.dp)
            )
            Text(
                text = "🔥 Presión: $teamAbbr",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 9.5.sp
                ),
                color = LiveCrimson,
                maxLines = 1
            )
        }
    }
}

@Composable
fun LiveTacticalReadingSection(
    match: FootballMatch,
    tacticalState: LiveTacticalUiState,
    onRequestReading: () -> Unit,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val isLoading = tacticalState is LiveTacticalUiState.Loading
    val accent = TurfEmerald

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("live_tactical_ai_section_${match.id}"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedButton(
            onClick = onRequestReading,
            enabled = !isLoading,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(
                1.dp,
                Brush.horizontalGradient(listOf(TurfEmerald, TacticalCyan))
            ),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = CarbonElevated,
                contentColor = accent
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(if (compact) 48.dp else 50.dp)
                .testTag("live_tactical_ai_btn_${match.id}")
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = TurfEmerald
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Analizando ritmo en vivo...",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = TurfEmerald
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Bolt,
                    contentDescription = "Lectura táctica instantánea con IA",
                    tint = AmberGold,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (tacticalState is LiveTacticalUiState.Success) {
                        "⚡ Actualizar Lectura Táctica en Vivo"
                    } else {
                        "⚡ Lectura Táctica en Vivo"
                    },
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = if (compact) 12.5.sp else 13.5.sp
                    ),
                    color = TurfEmerald,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        AnimatedVisibility(visible = tacticalState is LiveTacticalUiState.Success) {
            if (tacticalState is LiveTacticalUiState.Success) {
                val reading = tacticalState.reading
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("live_tactical_ai_result_${match.id}"),
                    shape = RoundedCornerShape(12.dp),
                    color = PitchObsidian,
                    border = BorderStroke(1.dp, TacticalCyan.copy(alpha = 0.55f))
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(TurfEmeraldContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Bolt,
                                        contentDescription = null,
                                        tint = TurfEmerald,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                Spacer(Modifier.width(7.dp))
                                Text(
                                    text = reading.headline,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                                    color = Color.White,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (reading.generatedAtMinute.isNotBlank() || reading.generatedAtTime.isNotBlank()) {
                                Spacer(Modifier.width(6.dp))
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = TacticalCyanContainer,
                                    border = BorderStroke(0.75.dp, TacticalCyan.copy(alpha = 0.55f))
                                ) {
                                    val tag = listOf(reading.generatedAtMinute, reading.generatedAtTime)
                                        .filter { it.isNotBlank() }
                                        .joinToString(" • ")
                                    Text(
                                        text = tag,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 9.5.sp
                                        ),
                                        color = TacticalCyan,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }

                        reading.bullets.take(3).forEachIndexed { idx, bullet ->
                            val dotColor = when (idx) {
                                0 -> TurfEmerald
                                1 -> TacticalCyan
                                else -> AmberGold
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 5.dp)
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(dotColor)
                                )
                                Text(
                                    text = bullet,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 12.sp,
                                        lineHeight = 16.5.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(visible = tacticalState is LiveTacticalUiState.Error) {
            if (tacticalState is LiveTacticalUiState.Error) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = LiveCrimsonContainer,
                    border = BorderStroke(1.dp, LiveCrimson.copy(alpha = 0.55f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = tacticalState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = onRequestReading,
                            border = BorderStroke(0.75.dp, LiveCrimson),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = LiveCrimson)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Reintentar lectura táctica",
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Reintentar", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}
