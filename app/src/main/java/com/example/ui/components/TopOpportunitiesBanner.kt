package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.FootballMatch
import com.example.data.MatchStatus
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.LiveCrimson
import com.example.ui.theme.PitchObsidian
import com.example.ui.theme.TacticalCyan
import com.example.ui.theme.TurfEmerald
import com.example.ui.theme.TurfEmeraldContainer
import java.util.Locale

data class TopDailyOpportunity(
    val rank: Int,
    val match: FootballMatch,
    val pickLabel: String,
    val probabilityPct: Int,
    val edgeScore: Double
)

fun computeTopDailyOpportunities(
    matches: List<FootballMatch>,
    limit: Int = 3
): List<TopDailyOpportunity> {
    if (matches.isEmpty()) return emptyList()

    val activePool = matches.filter { it.status != MatchStatus.POST }
    val pool = if (activePool.isNotEmpty()) activePool else matches

    val scored = pool.map { match ->
        val p = match.prediction
        val candidates = listOf(
            "Gana ${match.homeTeam.shortName}" to (p.homeWinProb to p.homeWinProb + 12.0),
            "Gana ${match.awayTeam.shortName}" to (p.awayWinProb to p.awayWinProb + 12.0),
            "Más de 2.5 Goles" to (p.over25Prob to p.over25Prob + 7.0),
            "Ambos Marcan" to (p.bttsProb to p.bttsProb + 6.0),
            "1X (${match.homeTeam.abbreviation}/E)" to (p.doubleChance1X to p.doubleChance1X - 4.0),
            "X2 (E/${match.awayTeam.abbreviation})" to (p.doubleChanceX2 to p.doubleChanceX2 - 4.0)
        )
        val best = candidates.maxBy { it.second.second }
        val confidenceBonus = when {
            p.confidenceLabel.contains("Alta", ignoreCase = true) &&
                !p.confidenceLabel.contains("Media", ignoreCase = true) -> 6.0
            p.confidenceLabel.contains("Media-Alta", ignoreCase = true) -> 3.0
            else -> 0.0
        }
        val statusBonus = when (match.status) {
            MatchStatus.PRE -> 15.0
            MatchStatus.LIVE -> 10.0
            MatchStatus.POST -> 0.0
        }
        TopDailyOpportunity(
            rank = 0,
            match = match,
            pickLabel = best.first,
            probabilityPct = best.second.first,
            edgeScore = best.second.second + confidenceBonus + statusBonus
        )
    }.sortedByDescending { it.edgeScore }
        .take(limit)
        .mapIndexed { index, opp -> opp.copy(rank = index + 1) }

    return scored
}

@Composable
fun TopDailyOpportunitiesCard(
    opportunities: List<TopDailyOpportunity>,
    onMatchClick: (FootballMatch) -> Unit,
    modifier: Modifier = Modifier
) {
    if (opportunities.isEmpty()) return

    val neonBorderBrush = Brush.linearGradient(
        colors = listOf(
            TurfEmerald,
            TacticalCyan.copy(alpha = 0.85f),
            TurfEmerald
        )
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 10.dp,
                shape = MaterialTheme.shapes.large,
                ambientColor = TurfEmerald.copy(alpha = 0.45f),
                spotColor = TurfEmerald.copy(alpha = 0.55f)
            )
            .testTag("top_opportunities_section"),
        shape = MaterialTheme.shapes.large,
        color = CarbonSurface,
        border = BorderStroke(1.25.dp, neonBorderBrush)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            TurfEmerald.copy(alpha = 0.18f),
                            CarbonSurface.copy(alpha = 0.96f),
                            TacticalCyan.copy(alpha = 0.10f)
                        )
                    )
                )
                .padding(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Header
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
                            border = BorderStroke(1.dp, TurfEmerald.copy(alpha = 0.7f)),
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = TurfEmerald,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Oportunidades del Día (Top 3)",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Mayor probabilidad cuantitativa Poisson",
                                style = MaterialTheme.typography.labelSmall,
                                color = TurfEmerald.copy(alpha = 0.88f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(Modifier.width(8.dp))

                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = TurfEmerald.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, TurfEmerald.copy(alpha = 0.75f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Bolt,
                                contentDescription = null,
                                tint = TurfEmerald,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = "TOP 3",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.6.sp
                                ),
                                color = TurfEmerald
                            )
                        }
                    }
                }

                // Ranked Opportunity Rows
                opportunities.forEach { opp ->
                    TopOpportunityRowCard(
                        opportunity = opp,
                        onClick = { onMatchClick(opp.match) }
                    )
                }
            }
        }
    }
}

@Composable
private fun TopOpportunityRowCard(
    opportunity: TopDailyOpportunity,
    onClick: () -> Unit
) {
    val match = opportunity.match
    val isLive = match.status == MatchStatus.LIVE
    val rankAccent = when (opportunity.rank) {
        1 -> TurfEmerald
        2 -> TacticalCyan
        else -> AmberGold
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("top_opportunity_card_${opportunity.rank}"),
        shape = RoundedCornerShape(14.dp),
        color = PitchObsidian.copy(alpha = 0.84f),
        border = BorderStroke(
            width = 1.dp,
            color = TurfEmerald.copy(alpha = if (opportunity.rank == 1) 0.75f else 0.45f)
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            TurfEmerald.copy(alpha = 0.10f),
                            CarbonElevated.copy(alpha = 0.55f),
                            PitchObsidian.copy(alpha = 0.90f)
                        )
                    )
                )
                .padding(horizontal = 11.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Rank Circle
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(rankAccent.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "#${opportunity.rank}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = rankAccent
                    )
                }

                Spacer(Modifier.width(10.dp))

                // Crests + Matchup
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    TeamCrest(
                        logoUrl = match.homeTeam.logoUrl,
                        abbreviation = match.homeTeam.abbreviation,
                        size = 24.dp,
                        accentColor = TurfEmerald
                    )
                    Spacer(Modifier.width(5.dp))
                    TeamCrest(
                        logoUrl = match.awayTeam.logoUrl,
                        abbreviation = match.awayTeam.abbreviation,
                        size = 24.dp,
                        accentColor = TacticalCyan
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${match.homeTeam.shortName} vs ${match.awayTeam.shortName}",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val meta = buildString {
                            append(match.leagueName)
                            if (isLive) {
                                append(" • EN VIVO ${match.clockDisplay}")
                            } else if (match.localTimeDisplay.isNotBlank()) {
                                append(" • ${match.localTimeDisplay}")
                            }
                        }
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isLive) LiveCrimson else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(Modifier.width(8.dp))

                // Pick + Edge %
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = TurfEmeraldContainer,
                    border = BorderStroke(1.dp, TurfEmerald.copy(alpha = 0.65f))
                ) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.TrendingUp,
                                contentDescription = null,
                                tint = TurfEmerald,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = "${opportunity.probabilityPct}%",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = TurfEmerald
                            )
                        }
                        Text(
                            text = opportunity.pickLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 10.sp
                            ),
                            color = Color.White.copy(alpha = 0.90f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
