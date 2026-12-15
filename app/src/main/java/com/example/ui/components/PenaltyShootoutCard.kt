package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.FootballMatch
import com.example.data.MatchStatus
import com.example.data.PenaltyShootoutKick
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.LiveCrimson
import com.example.ui.theme.PitchObsidian
import com.example.ui.theme.TacticalCyan
import com.example.ui.theme.TurfEmerald

@Composable
fun PenaltyShootoutScoreboardCard(
    match: FootballMatch,
    modifier: Modifier = Modifier
) {
    val shootout = match.penaltyShootout ?: return
    var selectedKick by remember(match.id) { mutableStateOf<PenaltyShootoutKick?>(null) }

    val resolvedHomeKicks = remember(shootout.homeKicks, shootout.homeScore, match.homeTeam.id) {
        reconcileShootoutKicks(
            kicks = shootout.homeKicks,
            officialScore = shootout.homeScore,
            teamId = match.homeTeam.id,
            isHome = true
        )
    }
    val resolvedAwayKicks = remember(shootout.awayKicks, shootout.awayScore, match.awayTeam.id) {
        reconcileShootoutKicks(
            kicks = shootout.awayKicks,
            officialScore = shootout.awayScore,
            teamId = match.awayTeam.id,
            isHome = false
        )
    }
    val hasInspectableKick = resolvedHomeKicks.any { it.playerName.isNotBlank() } ||
        resolvedAwayKicks.any { it.playerName.isNotBlank() }
    val totalSlots = maxOf(5, resolvedHomeKicks.size, resolvedAwayKicks.size, shootout.homeScore, shootout.awayScore)

    val isLive = match.status == MatchStatus.LIVE
    val headerAccent = if (isLive) TurfEmerald else AmberGold

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = CarbonSurface,
        border = BorderStroke(1.dp, headerAccent.copy(alpha = 0.55f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("penalty_shootout_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            headerAccent.copy(alpha = 0.08f),
                            CarbonSurface
                        )
                    )
                )
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header: Title + Shootout Score Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "🎯 TANDA DE PENALES",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.7.sp
                        ),
                        color = headerAccent
                    )
                    if (isLive) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = LiveCrimson.copy(alpha = 0.22f),
                            border = BorderStroke(0.75.dp, LiveCrimson.copy(alpha = 0.75f))
                        ) {
                            Text(
                                text = "EN VIVO",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 9.5.sp
                                ),
                                color = LiveCrimson,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = PitchObsidian,
                    border = BorderStroke(1.dp, headerAccent.copy(alpha = 0.65f)),
                    modifier = Modifier.testTag("penalty_shootout_tally")
                ) {
                    Text(
                        text = "${match.homeTeam.abbreviation} ${shootout.homeScore} - ${shootout.awayScore} ${match.awayTeam.abbreviation}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
            }

            // Home Team Kicks Row
            PenaltyShootoutTeamRow(
                logoUrl = match.homeTeam.logoUrl,
                abbreviation = match.homeTeam.abbreviation,
                score = shootout.homeScore,
                kicks = resolvedHomeKicks,
                totalSlots = totalSlots,
                accentColor = TurfEmerald,
                isWinner = !isLive && shootout.homeScore > shootout.awayScore,
                selectedKick = selectedKick,
                onKickClick = { kick ->
                    selectedKick = if (selectedKick == kick) null else kick
                },
                testTagPrefix = "shootout_home"
            )

            HorizontalDivider(color = BorderSubtle.copy(alpha = 0.65f))

            // Away Team Kicks Row
            PenaltyShootoutTeamRow(
                logoUrl = match.awayTeam.logoUrl,
                abbreviation = match.awayTeam.abbreviation,
                score = shootout.awayScore,
                kicks = resolvedAwayKicks,
                totalSlots = totalSlots,
                accentColor = TacticalCyan,
                isWinner = !isLive && shootout.awayScore > shootout.homeScore,
                selectedKick = selectedKick,
                onKickClick = { kick ->
                    selectedKick = if (selectedKick == kick) null else kick
                },
                testTagPrefix = "shootout_away"
            )

            // Selected Kicker Details (tap any circle to inspect shooter)
            AnimatedVisibility(visible = selectedKick != null) {
                selectedKick?.let { kick ->
                    val teamName = if (kick.isHome) match.homeTeam.shortName else match.awayTeam.shortName
                    val badgeColor = if (kick.scored) TurfEmerald else LiveCrimson
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = PitchObsidian,
                        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Ronda ${kick.round} · $teamName: ${kick.playerName.ifBlank { "Cobrador" }}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (kick.scored) "✅ Anotado" else "❌ Fallado",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                color = badgeColor
                            )
                        }
                    }
                }
            }

            // Compact Legend
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "✅ Anotado   •   ❌ Fallado",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (hasInspectableKick) {
                    Text(
                        text = "Toca un cobro para ver autor",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = TacticalCyan.copy(alpha = 0.85f)
                    )
                }
            }
        }
    }
}

private fun reconcileShootoutKicks(
    kicks: List<PenaltyShootoutKick>,
    officialScore: Int,
    teamId: String,
    isHome: Boolean
): List<PenaltyShootoutKick> {
    val targetScored = officialScore.coerceAtLeast(0)
    val recordedScored = kicks.count { it.scored }
    val missingScored = (targetScored - recordedScored).coerceAtLeast(0)
    if (missingScored == 0) return kicks
    val padded = kicks.toMutableList()
    repeat(missingScored) { offset ->
        padded.add(
            PenaltyShootoutKick(
                round = kicks.size + offset + 1,
                teamId = teamId,
                isHome = isHome,
                playerName = "",
                scored = true
            )
        )
    }
    return padded
}

@Composable
private fun PenaltyShootoutTeamRow(
    logoUrl: String,
    abbreviation: String,
    score: Int,
    kicks: List<PenaltyShootoutKick>,
    totalSlots: Int,
    accentColor: Color,
    isWinner: Boolean,
    selectedKick: PenaltyShootoutKick?,
    onKickClick: (PenaltyShootoutKick) -> Unit,
    testTagPrefix: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("${testTagPrefix}_row"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TeamCrest(
            logoUrl = logoUrl,
            abbreviation = abbreviation,
            size = 24.dp,
            accentColor = accentColor
        )
        Text(
            text = abbreviation,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.ExtraBold
            ),
            color = if (isWinner) TurfEmerald else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            modifier = Modifier.width(38.dp)
        )

        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (slot in 0 until totalSlots) {
                val kick = kicks.getOrNull(slot)
                if (kick != null) {
                    val isSelected = selectedKick == kick
                    val canInspect = kick.playerName.isNotBlank()
                    val shooterDesc = if (canInspect) " por ${kick.playerName}" else ""
                    ShootoutKickCircle(
                        scored = kick.scored,
                        isSelected = isSelected,
                        contentDesc = "$abbreviation penal ${kick.round}: ${if (kick.scored) "anotado" else "fallado"}$shooterDesc",
                        onClick = if (canInspect) ({ onKickClick(kick) }) else null,
                        modifier = Modifier.testTag("${testTagPrefix}_kick_${slot + 1}")
                    )
                } else {
                    // Pending kick slot
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(CarbonElevated.copy(alpha = 0.6f))
                            .border(1.dp, BorderSubtle, CircleShape)
                            .semantics {
                                contentDescription = "$abbreviation penal ${slot + 1} pendiente"
                            }
                    )
                }
            }
        }

        // Team Shootout Score Pill
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = if (isWinner) TurfEmerald.copy(alpha = 0.22f) else PitchObsidian,
            border = BorderStroke(
                width = 1.dp,
                color = if (isWinner) TurfEmerald else accentColor.copy(alpha = 0.45f)
            )
        ) {
            Text(
                text = "$score",
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.ExtraBold
                ),
                color = if (isWinner) TurfEmerald else Color.White,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun ShootoutKickCircle(
    scored: Boolean,
    isSelected: Boolean,
    contentDesc: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val fill = if (scored) TurfEmerald.copy(alpha = 0.24f) else LiveCrimson.copy(alpha = 0.24f)
    val border = when {
        isSelected -> Color.White
        scored -> TurfEmerald
        else -> LiveCrimson
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(26.dp)
            .clip(CircleShape)
            .background(fill)
            .border(if (isSelected) 2.dp else 1.25.dp, border, CircleShape)
            .then(
                if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
            )
            .semantics { contentDescription = contentDesc }
    ) {
        Icon(
            imageVector = if (scored) Icons.Default.Check else Icons.Default.Close,
            contentDescription = null,
            tint = if (scored) TurfEmerald else LiveCrimson,
            modifier = Modifier.size(15.dp)
        )
    }
}
