package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.FeaturedPlayerSummary
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonHighlight
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.PitchObsidian
import com.example.ui.theme.TacticalCyan
import com.example.ui.theme.TacticalCyanContainer
import com.example.ui.theme.TurfEmerald
import com.example.ui.theme.TurfEmeraldContainer
import com.example.ui.theme.cyberPitchBorderBrush
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class RadarMetricsVector(
    val scoringOrSaving: Float,
    val shotsOrAccuracy: Float,
    val assistsOrPassing: Float,
    val minutesPresence: Float,
    val recentRating: Float,
    val discipline: Float
)

private fun computePlayerRadarVector(
    player: FeaturedPlayerSummary,
    maxGoals: Int,
    maxShotsOnTarget: Int,
    maxAssists: Int,
    maxSaves: Int
): RadarMetricsVector {
    val isGk = player.position.trim().uppercase() in setOf("POR", "GK", "G", "ARQ", "PT")
    val recent5 = player.recentMatches.take(5)
    val avgRating = if (recent5.isNotEmpty()) {
        recent5.map { it.computedRating }.average().toFloat()
    } else 6.3f

    val totalGoals = maxOf(player.seasonGoals, recent5.sumOf { it.goals })
    val totalXg = maxOf(player.seasonExpectedGoals, player.recentExpectedGoals).toFloat()
    val totalSot = maxOf(player.seasonShotsOnTarget, recent5.sumOf { it.shotsOnTarget })
    val totalAssists = maxOf(player.seasonAssists, recent5.sumOf { it.assists })
    val recentPassesAvg = if (recent5.isNotEmpty()) recent5.map { it.accuratePasses }.average().toFloat() else 0f
    val totalFouls = maxOf(player.seasonFouls, recent5.sumOf { it.foulsCommitted })

    val scoringOrSaving = if (isGk) {
        val pct = if (player.goalkeeperInsideBoxSavePct > 0) player.goalkeeperInsideBoxSavePct / 100f
        else (player.seasonSaves.toFloat() / maxSaves.coerceAtLeast(10)).coerceIn(0.25f, 0.9f)
        pct.coerceIn(0.18f, 1f)
    } else {
        val goalNorm = (totalGoals.toFloat() / maxGoals.coerceAtLeast(3)).coerceIn(0f, 1f)
        val xgNorm = (totalXg / maxGoals.coerceAtLeast(3).toFloat()).coerceIn(0f, 1f)
        ((goalNorm * 0.65f + xgNorm * 0.35f)).coerceIn(0.14f, 1f)
    }

    val shotsOrAcc = if (isGk) {
        (player.seasonSaves.toFloat() / maxSaves.coerceAtLeast(8)).coerceIn(0.20f, 1f)
    } else {
        (totalSot.toFloat() / maxShotsOnTarget.coerceAtLeast(5)).coerceIn(0.15f, 1f)
    }

    val assistsOrPassing = if (isGk) {
        (recentPassesAvg / 35f).coerceIn(0.22f, 0.92f)
    } else {
        val astNorm = (totalAssists.toFloat() / maxAssists.coerceAtLeast(3)).coerceIn(0f, 1f)
        val passNorm = (recentPassesAvg / 50f).coerceIn(0f, 1f)
        (astNorm * 0.65f + passNorm * 0.35f).coerceIn(0.16f, 1f)
    }

    val minutesNorm = (player.avgMinutesPerGame / 90f).coerceIn(0.18f, 1f)
    val ratingNorm = ((avgRating - 4.8f) / (9.4f - 4.8f)).coerceIn(0.20f, 1f)

    val cardsPenalty = player.seasonYellowCards * 0.08f + player.seasonRedCards * 0.25f + (totalFouls / 40f) * 0.45f
    val disciplineNorm = (1f - cardsPenalty).coerceIn(0.22f, 0.98f)

    return RadarMetricsVector(
        scoringOrSaving = scoringOrSaving,
        shotsOrAccuracy = shotsOrAcc,
        assistsOrPassing = assistsOrPassing,
        minutesPresence = minutesNorm,
        recentRating = ratingNorm,
        discipline = disciplineNorm
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerComparisonModalSheet(
    players: List<FeaturedPlayerSummary>,
    initialPlayerA: FeaturedPlayerSummary? = null,
    initialPlayerB: FeaturedPlayerSummary? = null,
    onDismiss: () -> Unit
) {
    if (players.size < 2) return
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptic = LocalHapticFeedback.current

    val firstPlayer = players.firstOrNull() ?: return
    val secondPlayer = players.getOrNull(1) ?: return
    val resolvedInitialA = initialPlayerA ?: firstPlayer
    var playerA by remember(players) {
        mutableStateOf(resolvedInitialA)
    }
    var playerB by remember(players) {
        mutableStateOf(
            initialPlayerB?.takeIf { it.id != resolvedInitialA.id }
                ?: players.firstOrNull { it.id != resolvedInitialA.id }
                ?: secondPlayer
        )
    }

    val maxGoals = remember(players) {
        players.maxOfOrNull { maxOf(it.seasonGoals, it.recentMatches.sumOf { g -> g.goals }) }?.coerceAtLeast(3) ?: 5
    }
    val maxSot = remember(players) {
        players.maxOfOrNull { maxOf(it.seasonShotsOnTarget, it.recentMatches.sumOf { g -> g.shotsOnTarget }) }?.coerceAtLeast(5) ?: 10
    }
    val maxAssists = remember(players) {
        players.maxOfOrNull { maxOf(it.seasonAssists, it.recentMatches.sumOf { g -> g.assists }) }?.coerceAtLeast(3) ?: 4
    }
    val maxSaves = remember(players) {
        players.maxOfOrNull { maxOf(it.seasonSaves, it.recentMatches.sumOf { g -> g.saves }) }?.coerceAtLeast(8) ?: 15
    }

    val vecA = remember(playerA, maxGoals, maxSot, maxAssists, maxSaves) {
        computePlayerRadarVector(playerA, maxGoals, maxSot, maxAssists, maxSaves)
    }
    val vecB = remember(playerB, maxGoals, maxSot, maxAssists, maxSaves) {
        computePlayerRadarVector(playerB, maxGoals, maxSot, maxAssists, maxSaves)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CarbonSurface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .testTag("player_comparison_modal")
        ) {
            // Sheet Header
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
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(TurfEmeraldContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.CompareArrows,
                            contentDescription = null,
                            tint = TurfEmerald,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Comparador 1 vs 1",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Radar táctico: Verde Neón vs Azul Cian",
                            style = MaterialTheme.typography.labelSmall,
                            color = TacticalCyan
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Cerrar comparador",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // Dual Player Picker Row + Swap
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PlayerSelectorDropdownChip(
                    selected = playerA,
                    allPlayers = players,
                    accentColor = TurfEmerald,
                    cornerLabel = "J1",
                    onSelect = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        playerA = it
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("compare_picker_a")
                )

                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        val tmp = playerA
                        playerA = playerB
                        playerB = tmp
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("compare_swap_players_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.SwapHoriz,
                        contentDescription = "Intercambiar jugadores",
                        tint = AmberGold
                    )
                }

                PlayerSelectorDropdownChip(
                    selected = playerB,
                    allPlayers = players,
                    accentColor = TacticalCyan,
                    cornerLabel = "J2",
                    onSelect = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        playerB = it
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("compare_picker_b")
                )
            }

            Spacer(Modifier.height(12.dp))

            // Radar Cobweb Chart Card
            Surface(
                shape = MaterialTheme.shapes.large,
                color = PitchObsidian,
                border = BorderStroke(1.dp, cyberPitchBorderBrush(0.65f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Legend
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        LegendPlayerTag(
                            name = playerA.shortName,
                            color = TurfEmerald
                        )
                        LegendPlayerTag(
                            name = playerB.shortName,
                            color = TacticalCyan
                        )
                    }

                    Spacer(Modifier.height(6.dp))

                    PlayerRadarComparisonChart(
                        vectorA = vecA,
                        vectorB = vecB,
                        hasGoalkeeper = playerA.position == "POR" || playerB.position == "POR",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(258.dp)
                            .testTag("player_radar_chart")
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // Side-by-side Metrics Table
            Surface(
                shape = MaterialTheme.shapes.large,
                color = CarbonElevated,
                border = BorderStroke(1.dp, BorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = "Comparativa Directa de Métricas",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(8.dp))

                    val r5A = playerA.recentMatches.take(5)
                    val r5B = playerB.recentMatches.take(5)
                    val ratingA = if (r5A.isNotEmpty()) r5A.map { it.computedRating }.average() else 0.0
                    val ratingB = if (r5B.isNotEmpty()) r5B.map { it.computedRating }.average() else 0.0

                    val xgA = if (playerA.seasonExpectedGoals > 0) playerA.seasonExpectedGoals else playerA.recentExpectedGoals
                    val xgB = if (playerB.seasonExpectedGoals > 0) playerB.seasonExpectedGoals else playerB.recentExpectedGoals
                    val goalsA = maxOf(playerA.seasonGoals, r5A.sumOf { it.goals })
                    val goalsB = maxOf(playerB.seasonGoals, r5B.sumOf { it.goals })
                    val sotA = maxOf(playerA.seasonShotsOnTarget, r5A.sumOf { it.shotsOnTarget })
                    val sotB = maxOf(playerB.seasonShotsOnTarget, r5B.sumOf { it.shotsOnTarget })
                    val astA = maxOf(playerA.seasonAssists, r5A.sumOf { it.assists })
                    val astB = maxOf(playerB.seasonAssists, r5B.sumOf { it.assists })
                    val foulsA = maxOf(playerA.seasonFouls, r5A.sumOf { it.foulsCommitted })
                    val foulsB = maxOf(playerB.seasonFouls, r5B.sumOf { it.foulsCommitted })

                    CompareMetricRow(
                        label = "Nota Media 5J",
                        leftVal = if (ratingA > 0) String.format(Locale.US, "%.1f", ratingA) else "-",
                        rightVal = if (ratingB > 0) String.format(Locale.US, "%.1f", ratingB) else "-",
                        leftWins = ratingA > ratingB,
                        rightWins = ratingB > ratingA
                    )
                    CompareMetricRow(
                        label = "xG vs Goles",
                        leftVal = "${String.format(Locale.US, "%.1f", xgA)} / $goalsA",
                        rightVal = "${String.format(Locale.US, "%.1f", xgB)} / $goalsB",
                        leftWins = (goalsA + xgA) > (goalsB + xgB),
                        rightWins = (goalsB + xgB) > (goalsA + xgA)
                    )
                    CompareMetricRow(
                        label = "Tiros al Arco",
                        leftVal = "$sotA",
                        rightVal = "$sotB",
                        leftWins = sotA > sotB,
                        rightWins = sotB > sotA
                    )
                    CompareMetricRow(
                        label = "Asistencias",
                        leftVal = "$astA",
                        rightVal = "$astB",
                        leftWins = astA > astB,
                        rightWins = astB > astA
                    )
                    CompareMetricRow(
                        label = "Min. / Partido",
                        leftVal = if (playerA.avgMinutesPerGame > 0) "${playerA.avgMinutesPerGame}'" else "-",
                        rightVal = if (playerB.avgMinutesPerGame > 0) "${playerB.avgMinutesPerGame}'" else "-",
                        leftWins = playerA.avgMinutesPerGame > playerB.avgMinutesPerGame,
                        rightWins = playerB.avgMinutesPerGame > playerA.avgMinutesPerGame
                    )
                    CompareMetricRow(
                        label = "Faltas Comet.",
                        leftVal = "$foulsA",
                        rightVal = "$foulsB",
                        leftWins = foulsA < foulsB,
                        rightWins = foulsB < foulsA
                    )
                    if (playerA.goalkeeperInsideBoxSavePct > 0 || playerB.goalkeeperInsideBoxSavePct > 0) {
                        CompareMetricRow(
                            label = "Ataj. Área %",
                            leftVal = if (playerA.goalkeeperInsideBoxSavePct > 0) "${playerA.goalkeeperInsideBoxSavePct}%" else "-",
                            rightVal = if (playerB.goalkeeperInsideBoxSavePct > 0) "${playerB.goalkeeperInsideBoxSavePct}%" else "-",
                            leftWins = playerA.goalkeeperInsideBoxSavePct > playerB.goalkeeperInsideBoxSavePct,
                            rightWins = playerB.goalkeeperInsideBoxSavePct > playerA.goalkeeperInsideBoxSavePct
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable
private fun PlayerSelectorDropdownChip(
    selected: FeaturedPlayerSummary,
    allPlayers: List<FeaturedPlayerSummary>,
    accentColor: Color,
    cornerLabel: String,
    onSelect: (FeaturedPlayerSummary) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        Surface(
            onClick = { expanded = true },
            shape = RoundedCornerShape(14.dp),
            color = CarbonElevated,
            border = BorderStroke(1.25.dp, accentColor.copy(alpha = 0.78f)),
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PlayerAvatar(
                    headshotUrl = selected.headshotUrl,
                    name = selected.name,
                    jersey = selected.jersey,
                    accentColor = accentColor,
                    size = 32.dp
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$cornerLabel • ${selected.shortName}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = accentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${selected.teamName} • ${selected.position}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = "Cambiar jugador",
                    tint = accentColor,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier
                .background(CarbonHighlight)
                .width(240.dp)
                .heightIn(max = 360.dp)
        ) {
            allPlayers.forEach { candidate ->
                DropdownMenuItem(
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = if (candidate.jersey.isNotBlank()) "#${candidate.jersey}" else candidate.position,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = accentColor,
                                modifier = Modifier.width(34.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = candidate.shortName,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${candidate.teamName} • ${candidate.position}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    },
                    onClick = {
                        expanded = false
                        onSelect(candidate)
                    }
                )
            }
        }
    }
}

@Composable
private fun LegendPlayerTag(
    name: String,
    color: Color
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = name,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PlayerRadarComparisonChart(
    vectorA: RadarMetricsVector,
    vectorB: RadarMetricsVector,
    hasGoalkeeper: Boolean,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val axisLabels = remember(hasGoalkeeper) {
        listOf(
            if (hasGoalkeeper) "Goles / Ataj." else "Goles / xG",
            if (hasGoalkeeper) "Arco / Ataj." else "Tiros Arco",
            "Asist. / Pase",
            "Minutos",
            "Nota 5J",
            "Disciplina"
        )
    }
    val valuesA = remember(vectorA) {
        listOf(
            vectorA.scoringOrSaving,
            vectorA.shotsOrAccuracy,
            vectorA.assistsOrPassing,
            vectorA.minutesPresence,
            vectorA.recentRating,
            vectorA.discipline
        )
    }
    val valuesB = remember(vectorB) {
        listOf(
            vectorB.scoringOrSaving,
            vectorB.shotsOrAccuracy,
            vectorB.assistsOrPassing,
            vectorB.minutesPresence,
            vectorB.recentRating,
            vectorB.discipline
        )
    }

    Spacer(
        modifier = modifier.drawWithCache {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = minOf(size.width, size.height) * 0.34f
            val sides = 6
            val angleStep = (2.0 * PI / sides).toFloat()
            val startAngle = (-PI / 2.0).toFloat()

            fun vertexAt(idx: Int, scale: Float): Offset {
                val angle = startAngle + idx * angleStep
                return Offset(
                    x = center.x + radius * scale * cos(angle),
                    y = center.y + radius * scale * sin(angle)
                )
            }

            val ringPaths = listOf(0.25f, 0.50f, 0.75f, 1f).map { ring ->
                val p = Path()
                for (i in 0 until sides) {
                    val pt = vertexAt(i, ring)
                    if (i == 0) p.moveTo(pt.x, pt.y) else p.lineTo(pt.x, pt.y)
                }
                p.close()
                ring to p
            }

            val labelStyle = TextStyle(
                color = Color(0xFFD5E1ED),
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold
            )
            val spokes = (0 until sides).map { i ->
                val outer = vertexAt(i, 1f)
                val labelPt = vertexAt(i, 1.24f)
                val measured = textMeasurer.measure(axisLabels[i], style = labelStyle)
                val topLeft = Offset(
                    x = (labelPt.x - measured.size.width / 2f).coerceIn(4f, size.width - measured.size.width - 4f),
                    y = (labelPt.y - measured.size.height / 2f).coerceIn(2f, size.height - measured.size.height - 2f)
                )
                Triple(outer, measured, topLeft)
            }

            fun buildPolyData(values: List<Float>): Pair<Path, List<Offset>> {
                val polyPath = Path()
                val pts = values.mapIndexed { idx, v -> vertexAt(idx, v.coerceIn(0.12f, 1f)) }
                pts.forEachIndexed { idx, pt ->
                    if (idx == 0) polyPath.moveTo(pt.x, pt.y) else polyPath.lineTo(pt.x, pt.y)
                }
                polyPath.close()
                return polyPath to pts
            }

            val (pathA, ptsA) = buildPolyData(valuesA)
            val (pathB, ptsB) = buildPolyData(valuesB)
            val polyStroke = Stroke(width = 4.5f)
            val ringOuterStroke = Stroke(width = 1.8f)
            val ringInnerStroke = Stroke(width = 1.2f)

            onDrawBehind {
                ringPaths.forEach { (ring, path) ->
                    drawPath(
                        path = path,
                        color = BorderSubtle.copy(alpha = if (ring == 1f) 0.85f else 0.48f),
                        style = if (ring == 1f) ringOuterStroke else ringInnerStroke
                    )
                }
                spokes.forEach { (outer, measured, topLeft) ->
                    drawLine(
                        color = BorderSubtle.copy(alpha = 0.55f),
                        start = center,
                        end = outer,
                        strokeWidth = 1.2f
                    )
                    drawText(textLayoutResult = measured, topLeft = topLeft)
                }
                drawPath(path = pathA, color = TurfEmerald.copy(alpha = 0.22f))
                drawPath(path = pathA, color = TurfEmerald, style = polyStroke)
                ptsA.forEach { pt ->
                    drawCircle(color = PitchObsidian, radius = 6.5f, center = pt)
                    drawCircle(color = TurfEmerald, radius = 4.5f, center = pt)
                }
                drawPath(path = pathB, color = TacticalCyan.copy(alpha = 0.22f))
                drawPath(path = pathB, color = TacticalCyan, style = polyStroke)
                ptsB.forEach { pt ->
                    drawCircle(color = PitchObsidian, radius = 6.5f, center = pt)
                    drawCircle(color = TacticalCyan, radius = 4.5f, center = pt)
                }
            }
        }
    )
}

@Composable
private fun CompareMetricRow(
    label: String,
    leftVal: String,
    rightVal: String,
    leftWins: Boolean,
    rightWins: Boolean
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = leftVal,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (leftWins) FontWeight.ExtraBold else FontWeight.Medium
                ),
                color = if (leftWins) TurfEmerald else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Start
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1.25f),
                textAlign = TextAlign.Center
            )
            Text(
                text = rightVal,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (rightWins) FontWeight.ExtraBold else FontWeight.Medium
                ),
                color = if (rightWins) TacticalCyan else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.End
            )
        }
        HorizontalDivider(color = BorderSubtle.copy(alpha = 0.35f))
    }
}
