package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.SportsFootball
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.FootballMatch
import com.example.data.MatchStatus
import com.example.data.PlayByPlayTranslator
import com.example.data.StandingRow
import com.example.data.TeamSummary
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.LiveCrimson
import com.example.ui.theme.LiveCrimsonContainer
import com.example.ui.theme.PitchObsidian
import com.example.ui.theme.TacticalCyan
import com.example.ui.theme.TurfEmerald
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

fun resolveAmericanRecordText(team: TeamSummary, standing: StandingRow?): String {
    if (team.recordSummary.isNotBlank()) return team.recordSummary
    if (standing != null && standing.played > 0) {
        return if (standing.draws > 0) {
            "${standing.wins}-${standing.losses}-${standing.draws}"
        } else {
            "${standing.wins}-${standing.losses}"
        }
    }
    return ""
}

@Composable
fun AmericanFootballQuarterTable(
    match: FootballMatch,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val homeQ = match.homeTeam.quarterScores
    val awayQ = match.awayTeam.quarterScores
    val hasScoresOrStarted = match.status != MatchStatus.PRE || homeQ.isNotEmpty() || awayQ.isNotEmpty()
    if (!hasScoresOrStarted) return

    val hasOt = homeQ.size > 4 || awayQ.size > 4 ||
        match.statusDetail.contains("TE", ignoreCase = true) ||
        match.statusDetail.contains("OT", ignoreCase = true)

    val headers = if (hasOt) listOf("1Q", "2Q", "3Q", "4Q", "OT", "TOT") else listOf("1Q", "2Q", "3Q", "4Q", "TOT")

    fun qVal(list: List<Int>, idx: Int): String {
        return if (idx < 4) {
            list.getOrNull(idx)?.toString() ?: "—"
        } else {
            val otSum = list.drop(4).sum()
            if (list.size > 4) otSum.toString() else "—"
        }
    }

    val homeTotal = match.homeTeam.score ?: homeQ.sum()
    val awayTotal = match.awayTeam.score ?: awayQ.sum()
    val cellStyle = if (compact) {
        MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
    } else {
        MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("nfl_quarter_table_${match.id}"),
        shape = RoundedCornerShape(10.dp),
        color = PitchObsidian.copy(alpha = 0.85f),
        border = BorderStroke(0.75.dp, BorderSubtle)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = if (compact) 6.dp else 8.dp)
        ) {
            // Header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "CUARTOS",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1.7f)
                )
                headers.forEachIndexed { idx, h ->
                    val isTotal = idx == headers.lastIndex
                    Text(
                        text = h,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp
                        ),
                        color = if (isTotal) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
            HorizontalDivider(color = BorderSubtle.copy(alpha = 0.55f))
            Spacer(Modifier.height(4.dp))

            // Home row
            QuarterTeamRow(
                abbr = match.homeTeam.abbreviation,
                record = resolveAmericanRecordText(match.homeTeam, match.homeStanding),
                accent = TurfEmerald,
                scores = homeQ,
                hasOt = hasOt,
                total = homeTotal,
                isWinning = homeTotal > awayTotal,
                cellStyle = cellStyle,
                qVal = ::qVal
            )

            Spacer(Modifier.height(3.dp))

            // Away row
            QuarterTeamRow(
                abbr = match.awayTeam.abbreviation,
                record = resolveAmericanRecordText(match.awayTeam, match.awayStanding),
                accent = TacticalCyan,
                scores = awayQ,
                hasOt = hasOt,
                total = awayTotal,
                isWinning = awayTotal > homeTotal,
                cellStyle = cellStyle,
                qVal = ::qVal
            )
        }
    }
}

@Composable
private fun QuarterTeamRow(
    abbr: String,
    record: String,
    accent: Color,
    scores: List<Int>,
    hasOt: Boolean,
    total: Int,
    isWinning: Boolean,
    cellStyle: androidx.compose.ui.text.TextStyle,
    qVal: (List<Int>, Int) -> String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1.7f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = abbr,
                style = cellStyle.copy(fontWeight = FontWeight.Bold),
                color = accent,
                maxLines = 1
            )
            if (record.isNotBlank()) {
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "($record)",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        val quarterCount = if (hasOt) 5 else 4
        for (q in 0 until quarterCount) {
            Text(
                text = qVal(scores, q),
                style = cellStyle,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
        }
        Text(
            text = total.toString(),
            style = cellStyle.copy(fontWeight = FontWeight.ExtraBold),
            color = if (isWinning) accent else MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
fun AmericanFootballLinesRow(
    match: FootballMatch,
    modifier: Modifier = Modifier
) {
    val diff = match.prediction.expectedHomeGoals - match.prediction.expectedAwayGoals
    val roundedHalfDiff = ((abs(diff) * 2.0).roundToInt() / 2.0).coerceAtLeast(0.5)
    val favAbbr = if (diff >= 0) match.homeTeam.abbreviation else match.awayTeam.abbreviation
    val fallbackSpread = "Proy. $favAbbr -${
        if (roundedHalfDiff % 1.0 == 0.0) roundedHalfDiff.toInt().toString()
        else String.format(Locale.US, "%.1f", roundedHalfDiff)
    }"

    val spreadText = match.spreadLine.ifBlank {
        match.oddsDetails.substringBefore("•").trim()
    }.ifBlank { fallbackSpread }

    val expTotalHalf = (((match.prediction.expectedHomeGoals + match.prediction.expectedAwayGoals) * 2.0).roundToInt() / 2.0)
    val fallbackOu = "Proy. ${
        if (expTotalHalf % 1.0 == 0.0) expTotalHalf.toInt().toString()
        else String.format(Locale.US, "%.1f", expTotalHalf)
    } Pts"
    val overUnderText = match.overUnderLine
        .removePrefix("O/U")
        .trim()
        .takeIf { it.isNotBlank() }
        ?.let { "$it Pts" }
        ?: fallbackOu

    Row(
        modifier = modifier
            .fillMaxWidth()
            .testTag("nfl_lines_row_${match.id}"),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(9.dp),
            color = CarbonElevated,
            border = BorderStroke(0.75.dp, AmberGold.copy(alpha = 0.45f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "SPREAD",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = spreadText,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = AmberGold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Surface(
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(9.dp),
            color = CarbonElevated,
            border = BorderStroke(0.75.dp, TacticalCyan.copy(alpha = 0.45f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "O/U",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = overUnderText,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = TacticalCyan,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun AmericanFootballLiveSituationStrip(
    match: FootballMatch,
    modifier: Modifier = Modifier
) {
    val sit = match.gridironSituation ?: return
    if (match.status != MatchStatus.LIVE) return
    val possAbbr = if (sit.possessionIsHome) match.homeTeam.abbreviation else match.awayTeam.abbreviation
    val possAccent = if (sit.possessionIsHome) TurfEmerald else TacticalCyan
    val isRedZone = sit.isRedZone

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("nfl_live_situation_strip_${match.id}"),
        shape = RoundedCornerShape(9.dp),
        color = if (isRedZone) LiveCrimsonContainer else PitchObsidian.copy(alpha = 0.85f),
        border = BorderStroke(
            0.85.dp,
            if (isRedZone) LiveCrimson.copy(alpha = 0.75f) else possAccent.copy(alpha = 0.48f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Default.SportsFootball,
                    contentDescription = null,
                    tint = possAccent,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = buildString {
                        append("Pos: $possAbbr")
                        if (sit.downDistanceText.isNotBlank()) {
                            append(" • ${PlayByPlayTranslator.translateDownAndDistance(sit.downDistanceText)}")
                        }
                        if (sit.yardLineDisplay.isNotBlank()) append(" (${sit.yardLineDisplay})")
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (isRedZone) {
                Spacer(Modifier.width(6.dp))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = LiveCrimson.copy(alpha = 0.25f),
                    border = BorderStroke(0.75.dp, LiveCrimson)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocalFireDepartment,
                            contentDescription = "Zona Roja",
                            tint = LiveCrimson,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = "ZONA ROJA",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 9.sp
                            ),
                            color = LiveCrimson
                        )
                    }
                }
            }
        }
    }
}
