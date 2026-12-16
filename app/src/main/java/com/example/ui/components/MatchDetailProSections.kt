package com.example.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.example.data.EventKind
import com.example.data.FootballMatch
import com.example.data.MatchEvent
import com.example.data.MatchStatus
import com.example.data.PlayByPlayTranslator
import com.example.data.SportMode
import com.example.data.VenueSplitStats
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.LiveCrimson
import com.example.ui.theme.PitchObsidian
import com.example.ui.theme.TabularNumFeature
import com.example.ui.theme.TacticalCyan
import com.example.ui.theme.TurfEmerald
import com.example.ui.theme.cyberPitchBorderBrush
import java.util.Locale

// =============================================================================
// 1. BARRA RÁPIDA "MULTIVIEW" DE OTROS PARTIDOS EN VIVO
// =============================================================================

@Composable
fun LiveMultiviewCarouselBar(
    otherLiveMatches: List<FootballMatch>,
    onSelectLiveMatch: (FootballMatch) -> Unit,
    modifier: Modifier = Modifier
) {
    if (otherLiveMatches.isEmpty()) return
    val haptic = LocalHapticFeedback.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(PitchObsidian)
            .testTag("detail_multiview_carousel")
    ) {
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item(key = "multiview_header_pill") {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = LiveCrimson.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, LiveCrimson.copy(alpha = 0.55f)),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.LiveTv,
                            contentDescription = "Multiview en vivo",
                            tint = LiveCrimson,
                            modifier = Modifier.size(14.dp)
                        )
                        Column {
                            Text(
                                text = "MULTIVIEW",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.6.sp,
                                    fontSize = 9.sp
                                ),
                                color = LiveCrimson
                            )
                            Text(
                                text = "${otherLiveMatches.size} en vivo",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 10.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            items(
                items = otherLiveMatches,
                key = { "multiview_${it.id}" },
                contentType = { "multiview_live_chip" }
            ) { liveMatch ->
                val homeAbbr = liveMatch.homeTeam.abbreviation
                    .ifBlank { liveMatch.homeTeam.shortName.take(3).uppercase(Locale.ROOT) }
                val awayAbbr = liveMatch.awayTeam.abbreviation
                    .ifBlank { liveMatch.awayTeam.shortName.take(3).uppercase(Locale.ROOT) }
                val scoreText = "${liveMatch.homeTeam.score ?: 0}-${liveMatch.awayTeam.score ?: 0}"
                val clockText = liveMatch.clockDisplay.ifBlank {
                    liveMatch.statusDetail.ifBlank { "VIVO" }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CarbonSurface,
                    border = BorderStroke(1.dp, BorderSubtle.copy(alpha = 0.9f)),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectLiveMatch(liveMatch)
                        }
                        .testTag("multiview_live_chip_${liveMatch.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Indicador en vivo + minuto
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(LiveCrimson)
                            )
                            Text(
                                text = clockText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFeatureSettings = TabularNumFeature
                                ),
                                color = LiveCrimson,
                                maxLines = 1
                            )
                        }

                        // Siglas + marcador compacto
                        Text(
                            text = homeAbbr,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = CarbonElevated,
                            border = BorderStroke(0.75.dp, TurfEmerald.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = scoreText,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFeatureSettings = TabularNumFeature
                                ),
                                color = TurfEmerald,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            text = awayAbbr,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = BorderSubtle.copy(alpha = 0.55f))
    }
}

// =============================================================================
// 2. NARRACIÓN MINUTO A MINUTO EN ESPAÑOL (commentary / keyEvents)
// =============================================================================

@Composable
fun SpanishLiveCommentaryCard(
    match: FootballMatch,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    var selectedFilter by remember(match.id) { mutableIntStateOf(0) }
    var expandedAll by remember(match.id) { mutableStateOf(false) }

    val orderedCommentary = remember(match.id, match.events) {
        match.events
            .filter { it.detailText.isNotBlank() || it.playerName.isNotBlank() }
            .sortedWith(
                compareByDescending<MatchEvent> { it.minuteValue }
                    .thenByDescending { parseStoppageMinute(it.minuteDisplay) }
            )
    }

    if (orderedCommentary.isEmpty()) return

    val filtered = remember(orderedCommentary, selectedFilter) {
        when (selectedFilter) {
            1 -> orderedCommentary.filter {
                it.kind in setOf(
                    EventKind.GOAL,
                    EventKind.PENALTY_GOAL,
                    EventKind.OWN_GOAL,
                    EventKind.VAR,
                    EventKind.RED_CARD,
                    EventKind.YELLOW_CARD,
                    EventKind.SUBSTITUTION
                )
            }
            2 -> orderedCommentary.filter {
                it.kind in setOf(EventKind.SHOT, EventKind.GOAL, EventKind.PENALTY_GOAL, EventKind.CORNER)
            }
            3 -> orderedCommentary.filter {
                it.kind in setOf(EventKind.VAR, EventKind.RED_CARD, EventKind.YELLOW_CARD, EventKind.FOUL, EventKind.OFFSIDE)
            }
            else -> orderedCommentary
        }
    }

    val visibleList = if (expandedAll) filtered else filtered.take(10)
    val filterLabels = listOf("Todas", "Claves", "Remates", "VAR / Faltas")

    Surface(
        shape = MaterialTheme.shapes.large,
        color = CarbonSurface,
        border = BorderStroke(1.dp, TacticalCyan.copy(alpha = 0.48f)),
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize()
            .testTag("spanish_live_commentary_card")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.RecordVoiceOver,
                        contentDescription = null,
                        tint = TacticalCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Narración Minuto a Minuto",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Más reciente primero • ${orderedCommentary.size} jugadas en español",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (match.status == MatchStatus.LIVE) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = LiveCrimson.copy(alpha = 0.16f),
                        border = BorderStroke(0.75.dp, LiveCrimson.copy(alpha = 0.55f))
                    ) {
                        Text(
                            text = "EN VIVO",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 10.sp
                            ),
                            color = LiveCrimson,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                filterLabels.forEachIndexed { index, label ->
                    item(key = "comm_filter_$index") {
                        val isSelected = selectedFilter == index
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedFilter = index
                            },
                            label = {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = TacticalCyan.copy(alpha = 0.22f),
                                selectedLabelColor = TacticalCyan,
                                containerColor = CarbonElevated,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSelected,
                                borderColor = BorderSubtle,
                                selectedBorderColor = TacticalCyan.copy(alpha = 0.65f)
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("commentary_filter_chip_$index")
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            if (visibleList.isEmpty()) {
                Text(
                    text = "No hay jugadas registradas en esta categoría todavía.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    visibleList.forEach { ev ->
                        CommentaryPlayRow(match = match, event = ev)
                    }
                }

                if (filtered.size > 10) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            expandedAll = !expandedAll
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, TacticalCyan.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("commentary_toggle_expand_btn")
                    ) {
                        Icon(
                            imageVector = if (expandedAll) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = TacticalCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (expandedAll) {
                                "Mostrar menos jugadas"
                            } else {
                                "Ver toda la narración (${filtered.size} jugadas)"
                            },
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = TacticalCyan
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CommentaryPlayRow(
    match: FootballMatch,
    event: MatchEvent
) {
    val translatedText = remember(event.id, event.detailText, match.sport) {
        val raw = event.detailText.ifBlank { event.playerName }
        if (match.sport == SportMode.AMERICAN_FOOTBALL) {
            PlayByPlayTranslator.translateAmericanPlayText(raw)
        } else {
            PlayByPlayTranslator.translateSoccerSentence(raw)
        }
    }

    val lowerText = translatedText.lowercase()
    val (tagLabel, accentColor) = when (event.kind) {
        EventKind.GOAL -> "⚽ GOL" to TurfEmerald
        EventKind.PENALTY_GOAL -> "⚽ PENAL" to TurfEmerald
        EventKind.OWN_GOAL -> "⚽ AUTOGOL" to LiveCrimson
        EventKind.VAR -> "📺 VAR" to AmberGold
        EventKind.RED_CARD -> "🟥 ROJA" to LiveCrimson
        EventKind.YELLOW_CARD -> "🟨 AMARILLA" to AmberGold
        EventKind.SHOT -> if ("atajad" in lowerText) {
            "🧤 ATAJADA" to TacticalCyan
        } else {
            "🎯 REMATE" to TacticalCyan
        }
        EventKind.CORNER -> "🚩 CÓRNER" to TacticalCyan
        EventKind.SUBSTITUTION -> "🔄 CAMBIO" to TurfEmerald
        EventKind.OFFSIDE -> "⚑ OFFSIDE" to AmberGold
        EventKind.FOUL -> "⚠️ FALTA" to MaterialTheme.colorScheme.onSurfaceVariant
        EventKind.KICKOFF_OR_STATUS -> "⏱️ ESTADO" to TacticalCyan
        EventKind.OTHER -> "⚡ JUGADA" to MaterialTheme.colorScheme.onSurfaceVariant
    }

    val isMajorHighlight = event.kind in setOf(
        EventKind.GOAL,
        EventKind.PENALTY_GOAL,
        EventKind.OWN_GOAL,
        EventKind.VAR,
        EventKind.RED_CARD
    )

    val teamChipLabel = when {
        event.kind == EventKind.KICKOFF_OR_STATUS && event.teamId.isBlank() -> ""
        event.teamId.isNotBlank() && event.teamId == match.homeTeam.id -> match.homeTeam.shortName
        event.teamId.isNotBlank() && event.teamId == match.awayTeam.id -> match.awayTeam.shortName
        event.kind != EventKind.KICKOFF_OR_STATUS -> {
            if (event.isHome) match.homeTeam.shortName else match.awayTeam.shortName
        }
        else -> ""
    }
    val teamChipColor = if (event.isHome) TurfEmerald else TacticalCyan

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isMajorHighlight) accentColor.copy(alpha = 0.10f) else CarbonElevated.copy(alpha = 0.85f),
        border = BorderStroke(
            width = if (isMajorHighlight) 1.dp else 0.75.dp,
            color = if (isMajorHighlight) accentColor.copy(alpha = 0.55f) else BorderSubtle.copy(alpha = 0.7f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Minuto a la izquierda
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = PitchObsidian,
                border = BorderStroke(0.75.dp, accentColor.copy(alpha = 0.55f))
            ) {
                Text(
                    text = event.minuteDisplay.ifBlank { "${event.minuteValue}'" },
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontFeatureSettings = TabularNumFeature
                    ),
                    color = accentColor,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = tagLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 10.sp
                        ),
                        color = accentColor,
                        maxLines = 1
                    )
                    if (teamChipLabel.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = teamChipColor.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = teamChipLabel,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp
                                ),
                                color = teamChipColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                Text(
                    text = translatedText,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = if (isMajorHighlight) FontWeight.SemiBold else FontWeight.Normal,
                        lineHeight = 17.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

private fun parseStoppageMinute(minuteDisplay: String): Int {
    val plusIdx = minuteDisplay.indexOf('+')
    if (plusIdx < 0) return 0
    return minuteDisplay.substring(plusIdx + 1)
        .takeWhile { it.isDigit() }
        .toIntOrNull() ?: 0
}

// =============================================================================
// 3. COMPARADOR VISUAL DE TEMPORADA (ATAQUE VS. DEFENSA Y SEDE CASA VS. FUERA)
// =============================================================================

@Composable
fun SeasonAttackDefenseComparatorCard(
    match: FootballMatch,
    modifier: Modifier = Modifier
) {
    val isAmerican = match.sport == SportMode.AMERICAN_FOOTBALL
    val hStand = match.homeStanding
    val aStand = match.awayStanding
    val hForm = match.homeRecentForm
    val aForm = match.awayRecentForm

    val hasStandingOrForm = hStand != null || aStand != null || hForm != null || aForm != null
    if (!hasStandingOrForm) return

    val homeGoalsForAvg = when {
        hStand != null && hStand.played > 0 -> hStand.goalsForPerGame
        hForm != null && hForm.matches.isNotEmpty() -> hForm.avgGoalsScored
        else -> match.prediction.expectedHomeGoals
    }
    val awayGoalsForAvg = when {
        aStand != null && aStand.played > 0 -> aStand.goalsForPerGame
        aForm != null && aForm.matches.isNotEmpty() -> aForm.avgGoalsScored
        else -> match.prediction.expectedAwayGoals
    }

    val homeGoalsAgainstAvg = when {
        hStand != null && hStand.played > 0 -> hStand.goalsAgainstPerGame
        hForm != null && hForm.matches.isNotEmpty() -> hForm.avgGoalsConceded
        else -> match.prediction.expectedAwayGoals
    }
    val awayGoalsAgainstAvg = when {
        aStand != null && aStand.played > 0 -> aStand.goalsAgainstPerGame
        aForm != null && aForm.matches.isNotEmpty() -> aForm.avgGoalsConceded
        else -> match.prediction.expectedHomeGoals
    }

    val homeCleanSheetPct = resolveCleanSheetPct(hForm?.cleanSheetRatePct, hForm?.matches?.count { it.opponentGoals == 0 }, hForm?.matches?.size)
    val awayCleanSheetPct = resolveCleanSheetPct(aForm?.cleanSheetRatePct, aForm?.matches?.count { it.opponentGoals == 0 }, aForm?.matches?.size)

    val homeVenueSplit: VenueSplitStats? = hForm?.homeSplit
    val awayVenueSplit: VenueSplitStats? = aForm?.awaySplit

    val homeVenueEffPct = resolveVenueEfficiencyPct(
        split = homeVenueSplit,
        standingWins = hStand?.wins,
        standingDraws = hStand?.draws,
        standingPlayed = hStand?.played,
        isAmerican = isAmerican
    )
    val awayVenueEffPct = resolveVenueEfficiencyPct(
        split = awayVenueSplit,
        standingWins = aStand?.wins,
        standingDraws = aStand?.draws,
        standingPlayed = aStand?.played,
        isAmerican = isAmerican
    )

    val homeVenueGf = homeVenueSplit?.avgGoalsFor ?: homeGoalsForAvg
    val awayVenueGf = awayVenueSplit?.avgGoalsFor ?: awayGoalsForAvg
    val homeVenueGa = homeVenueSplit?.avgGoalsAgainst ?: homeGoalsAgainstAvg
    val awayVenueGa = awayVenueSplit?.avgGoalsAgainst ?: awayGoalsAgainstAvg

    val unitDecimals = if (isAmerican) "%.1f" else "%.2f"
    val scoringLabel = if (isAmerican) "Puntos Anotados / PJ" else "Goles Anotados / PJ"
    val concededLabel = if (isAmerican) "Puntos Recibidos / PJ" else "Goles Recibidos / PJ"
    val cleanSheetLabel = if (isAmerican) "Juegos con ≤14 Pts Recibidos" else "Porterías a Cero (%)"

    Surface(
        shape = MaterialTheme.shapes.large,
        color = CarbonSurface,
        border = BorderStroke(1.dp, cyberPitchBorderBrush(0.55f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("season_attack_defense_comparator_card")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.CompareArrows,
                        contentDescription = null,
                        tint = TurfEmerald,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Comparador de Temporada",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Ataque vs. Defensa • Local en casa vs. Visita fuera",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // Encabezado Local vs Visita
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(TurfEmerald)
                    )
                    Column {
                        Text(
                            text = match.homeTeam.shortName,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = TurfEmerald,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (hStand != null) "#${hStand.rank} • En casa" else "Local · En casa",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(
                            text = match.awayTeam.shortName,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = TacticalCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.End
                        )
                        Text(
                            text = if (aStand != null) "#${aStand.rank} • De visita" else "Visita · Fuera",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.End
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(TacticalCyan)
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // 1. Ataque: Promedio Goles Anotados / PJ
            FacingComparatorBarRow(
                label = scoringLabel,
                homeValue = homeGoalsForAvg.toFloat(),
                awayValue = awayGoalsForAvg.toFloat(),
                homeDisplay = String.format(Locale.US, unitDecimals, homeGoalsForAvg),
                awayDisplay = String.format(Locale.US, unitDecimals, awayGoalsForAvg),
                lowerIsBetter = false
            )

            Spacer(Modifier.height(12.dp))

            // 2. Defensa: Promedio Goles Recibidos / PJ (menor es mejor)
            FacingComparatorBarRow(
                label = concededLabel,
                homeValue = homeGoalsAgainstAvg.toFloat(),
                awayValue = awayGoalsAgainstAvg.toFloat(),
                homeDisplay = String.format(Locale.US, unitDecimals, homeGoalsAgainstAvg),
                awayDisplay = String.format(Locale.US, unitDecimals, awayGoalsAgainstAvg),
                lowerIsBetter = true
            )

            // 3. Porterías a Cero (%)
            if (homeCleanSheetPct != null || awayCleanSheetPct != null) {
                val hCs = homeCleanSheetPct ?: 0
                val aCs = awayCleanSheetPct ?: 0
                Spacer(Modifier.height(12.dp))
                FacingComparatorBarRow(
                    label = cleanSheetLabel,
                    homeValue = hCs.toFloat(),
                    awayValue = aCs.toFloat(),
                    homeDisplay = "$hCs%",
                    awayDisplay = "$aCs%",
                    lowerIsBetter = false
                )
            }

            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = BorderSubtle.copy(alpha = 0.65f))
            Spacer(Modifier.height(12.dp))

            // Bloque específico de Sede: Local en su Estadio vs. Visitante Fuera de Casa
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = CarbonElevated.copy(alpha = 0.85f),
                border = BorderStroke(0.75.dp, BorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = "🏟️ Rendimiento Específico: Local en Casa vs. Visita Fuera",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(10.dp))

                    FacingComparatorBarRow(
                        label = "Efectividad en Sede (% Puntos)",
                        homeValue = homeVenueEffPct.toFloat(),
                        awayValue = awayVenueEffPct.toFloat(),
                        homeDisplay = "$homeVenueEffPct%",
                        awayDisplay = "$awayVenueEffPct%",
                        lowerIsBetter = false
                    )

                    Spacer(Modifier.height(10.dp))

                    FacingComparatorBarRow(
                        label = if (isAmerican) "Ataque en Sede (Pts/PJ)" else "Ataque en Sede (GF/PJ)",
                        homeValue = homeVenueGf.toFloat(),
                        awayValue = awayVenueGf.toFloat(),
                        homeDisplay = String.format(Locale.US, unitDecimals, homeVenueGf),
                        awayDisplay = String.format(Locale.US, unitDecimals, awayVenueGf),
                        lowerIsBetter = false
                    )

                    Spacer(Modifier.height(10.dp))

                    FacingComparatorBarRow(
                        label = if (isAmerican) "Defensa en Sede (Pts Rec./PJ)" else "Defensa en Sede (GC/PJ)",
                        homeValue = homeVenueGa.toFloat(),
                        awayValue = awayVenueGa.toFloat(),
                        homeDisplay = String.format(Locale.US, unitDecimals, homeVenueGa),
                        awayDisplay = String.format(Locale.US, unitDecimals, awayVenueGa),
                        lowerIsBetter = true
                    )

                    if (homeVenueSplit != null || awayVenueSplit != null) {
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            val homeSplitText = homeVenueSplit?.let {
                                "En casa: ${it.wins}V-${it.draws}E-${it.losses}D"
                            } ?: "En casa: tabla general"
                            val awaySplitText = awayVenueSplit?.let {
                                "Fuera: ${it.wins}V-${it.draws}E-${it.losses}D"
                            } ?: "Fuera: tabla general"
                            Text(
                                text = homeSplitText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = TabularNumFeature
                                ),
                                color = TurfEmerald
                            )
                            Text(
                                text = awaySplitText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = TabularNumFeature
                                ),
                                color = TacticalCyan
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FacingComparatorBarRow(
    label: String,
    homeValue: Float,
    awayValue: Float,
    homeDisplay: String,
    awayDisplay: String,
    lowerIsBetter: Boolean
) {
    val safeHome = homeValue.coerceAtLeast(0f)
    val safeAway = awayValue.coerceAtLeast(0f)
    val maxVal = maxOf(safeHome, safeAway, 0.01f)
    val homeFraction = (safeHome / maxVal).coerceIn(0.06f, 1f)
    val awayFraction = (safeAway / maxVal).coerceIn(0.06f, 1f)

    val homeWins = if (lowerIsBetter) safeHome < safeAway else safeHome > safeAway
    val awayWins = if (lowerIsBetter) safeAway < safeHome else safeAway > safeHome

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (homeWins) "$homeDisplay ★" else homeDisplay,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (homeWins) FontWeight.ExtraBold else FontWeight.SemiBold,
                    fontFeatureSettings = TabularNumFeature
                ),
                color = if (homeWins) TurfEmerald else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
            Text(
                text = if (awayWins) "★ $awayDisplay" else awayDisplay,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (awayWins) FontWeight.ExtraBold else FontWeight.SemiBold,
                    fontFeatureSettings = TabularNumFeature
                ),
                color = if (awayWins) TacticalCyan else MaterialTheme.colorScheme.onSurface
            )
        }

        Spacer(Modifier.height(5.dp))

        // Barras horizontales enfrentadas desde el centro hacia los extremos
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Barra Local (crece de derecha a izquierda desde el centro)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(topStart = 999.dp, bottomStart = 999.dp))
                    .background(PitchObsidian),
                contentAlignment = Alignment.CenterEnd
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(homeFraction)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(topStart = 999.dp, bottomStart = 999.dp))
                        .background(
                            if (homeWins) TurfEmerald else TurfEmerald.copy(alpha = 0.45f)
                        )
                )
            }

            Spacer(Modifier.width(3.dp))

            // Barra Visitante (crece de izquierda a derecha desde el centro)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(topEnd = 999.dp, bottomEnd = 999.dp))
                    .background(PitchObsidian),
                contentAlignment = Alignment.CenterStart
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(awayFraction)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(topEnd = 999.dp, bottomEnd = 999.dp))
                        .background(
                            if (awayWins) TacticalCyan else TacticalCyan.copy(alpha = 0.45f)
                        )
                )
            }
        }
    }
}

private fun resolveCleanSheetPct(
    reportedPct: Int?,
    cleanCount: Int?,
    totalMatches: Int?
): Int? {
    if (reportedPct != null && (totalMatches ?: 0) > 0) {
        return reportedPct.coerceIn(0, 100)
    }
    if (cleanCount != null && totalMatches != null && totalMatches > 0) {
        return ((cleanCount * 100.0) / totalMatches).toInt().coerceIn(0, 100)
    }
    return null
}

private fun resolveVenueEfficiencyPct(
    split: VenueSplitStats?,
    standingWins: Int?,
    standingDraws: Int?,
    standingPlayed: Int?,
    isAmerican: Boolean
): Int {
    if (split != null && split.matchCount > 0) {
        return if (isAmerican) {
            (((split.wins + split.draws * 0.5) / split.matchCount) * 100.0).toInt().coerceIn(0, 100)
        } else {
            (((split.wins * 3.0 + split.draws) / (split.matchCount * 3.0)) * 100.0).toInt().coerceIn(0, 100)
        }
    }
    if (standingPlayed != null && standingPlayed > 0 && standingWins != null) {
        val draws = standingDraws ?: 0
        return if (isAmerican) {
            (((standingWins + draws * 0.5) / standingPlayed) * 100.0).toInt().coerceIn(0, 100)
        } else {
            (((standingWins * 3.0 + draws) / (standingPlayed * 3.0)) * 100.0).toInt().coerceIn(0, 100)
        }
    }
    return 50
}
