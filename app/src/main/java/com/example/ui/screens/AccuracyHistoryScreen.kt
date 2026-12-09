package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.LeagueAccuracyStat
import com.example.data.PredictionSource
import com.example.data.local.PredictionRecordEntity
import com.example.ui.components.MetricPill
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonHighlight
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.LiveCrimson
import com.example.ui.theme.PitchObsidian
import com.example.ui.theme.TacticalCyan
import com.example.ui.theme.TurfEmerald
import com.example.ui.theme.TurfEmeraldContainer
import com.example.ui.theme.cyberPitchBorderBrush
import com.example.viewmodel.AccuracyHistoryUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccuracyHistoryScreen(
    uiState: AccuracyHistoryUiState,
    onBack: () -> Unit,
    onVerifyNow: () -> Unit,
    onDeleteRecord: (String) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val stats = uiState.stats

    Column(
        modifier = modifier
            .fillMaxSize()
            .navigationBarsPadding()
    ) {
        TopAppBar(
            title = {
                Column {
                    Text(
                        text = "Historial de Aciertos",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Comparativa real Poisson vs. Gemini IA",
                        style = MaterialTheme.typography.labelSmall,
                        color = TurfEmerald
                    )
                }
            },
            navigationIcon = {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("accuracy_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Volver"
                    )
                }
            },
            actions = {
                IconButton(
                    onClick = onVerifyNow,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("accuracy_verify_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Verificar resultados pendientes",
                        tint = TurfEmerald
                    )
                }
                if (uiState.records.isNotEmpty()) {
                    IconButton(
                        onClick = onClearAll,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("accuracy_clear_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Limpiar historial",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = PitchObsidian,
                titleContentColor = MaterialTheme.colorScheme.onBackground
            )
        )

        if (uiState.isVerifying) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = TurfEmerald,
                trackColor = CarbonElevated
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Summary Scorecard
            item(key = "accuracy_summary_card", contentType = "accuracy_summary_card") {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = CarbonSurface,
                    border = BorderStroke(1.dp, cyberPitchBorderBrush(0.60f))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.FactCheck,
                                    contentDescription = null,
                                    tint = TurfEmerald,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Efectividad Comprobada",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                            Text(
                                text = "${stats.evaluatedCount} evaluados • ${stats.pendingCount} pend.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MetricPill(
                                label = "Poisson 1X2",
                                value = if (stats.poissonEvaluated > 0) "${stats.poissonOutcomePct}%" else "--",
                                accent = TurfEmerald,
                                modifier = Modifier.weight(1f)
                            )
                            MetricPill(
                                label = "Gemini IA 1X2",
                                value = if (stats.aiEvaluated > 0) "${stats.aiOutcomePct}%" else "--",
                                accent = TacticalCyan,
                                modifier = Modifier.weight(1f)
                            )
                            MetricPill(
                                label = "Global 1X2",
                                value = if (stats.evaluatedCount > 0) "${stats.overallOutcomePct}%" else "--",
                                accent = AmberGold,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Spacer(Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MetricPill(
                                label = "Más 2.5 Goles",
                                value = if (stats.over25Evaluated > 0) "${stats.over25HitPct}%" else "--",
                                accent = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            MetricPill(
                                label = "Ambos Marcan",
                                value = if (stats.bttsEvaluated > 0) "${stats.bttsHitPct}%" else "--",
                                accent = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            MetricPill(
                                label = "Marcador Exacto",
                                value = "${stats.exactScoreHits}",
                                accent = AmberGold,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (stats.pendingCount > 0) {
                            Spacer(Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = onVerifyNow,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Verificar ${stats.pendingCount} partidos pendientes ahora")
                            }
                        }
                    }
                }
            }

            // Accuracy Charts by League
            if (stats.byLeague.isNotEmpty()) {
                item(key = "accuracy_league_charts", contentType = "accuracy_league_charts") {
                    LeagueAccuracyChartsSection(byLeague = stats.byLeague)
                }
            } else if (uiState.records.isNotEmpty()) {
                item(key = "accuracy_charts_pending", contentType = "accuracy_charts_pending") {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = CarbonSurface,
                        border = BorderStroke(1.dp, TacticalCyan.copy(alpha = 0.4f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.BarChart,
                                contentDescription = null,
                                tint = TacticalCyan,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Gráficas de Efectividad por Liga",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "Tus pronósticos están pendientes de resultado final. En cuanto concluyan los partidos se graficará el % de acierto por liga.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            if (uiState.records.isEmpty()) {
                item(key = "accuracy_empty_state", contentType = "accuracy_empty_state") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        color = CarbonSurface,
                        border = BorderStroke(1.dp, cyberPitchBorderBrush(0.48f))
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.Analytics,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "Aún no hay pronósticos guardados",
                                style = MaterialTheme.typography.titleSmall,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Cada vez que generes un análisis con Gemini IA o guardes una predicción Poisson en un partido, se registrará aquí y se evaluará automáticamente al finalizar el juego.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                item(key = "accuracy_records_header", contentType = "accuracy_records_header") {
                    Text(
                        text = "Pronósticos Registrados (${uiState.records.size})",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                }
                items(
                    items = uiState.records,
                    key = { it.id },
                    contentType = { "prediction_record" }
                ) { rec ->
                    PredictionRecordCard(
                        record = rec,
                        onDelete = { onDeleteRecord(rec.id) }
                    )
                }
            }

            item(key = "accuracy_bottom_spacer", contentType = "bottom_spacer") { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun PredictionRecordCard(
    record: PredictionRecordEntity,
    onDelete: () -> Unit
) {
    val isAi = record.source == PredictionSource.GEMINI_AI.name
    val sourceColor = if (isAi) TacticalCyan else TurfEmerald
    val outcomeColor = when {
        !record.isEvaluated -> AmberGold
        record.outcomeHit == true -> TurfEmerald
        else -> LiveCrimson
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = CarbonSurface,
        border = BorderStroke(1.dp, sourceColor.copy(alpha = 0.48f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = sourceColor.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = if (isAi) "Gemini IA" else "Poisson",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = sourceColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Text(
                    text = record.leagueName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                )
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "Eliminar registro",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            Text(
                text = "${record.homeTeamName} vs ${record.awayTeamName}",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
            )
            Text(
                text = "Pick: ${record.recommendedMarket} • Proy.: ${record.predictedScore}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = BorderSubtle.copy(alpha = 0.5f))
            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = when {
                            !record.isEvaluated -> Icons.Default.Schedule
                            record.outcomeHit == true -> Icons.Default.CheckCircle
                            else -> Icons.Default.Cancel
                        },
                        contentDescription = null,
                        tint = outcomeColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = when {
                            !record.isEvaluated -> "Esperando resultado final"
                            record.outcomeHit == true -> "Acierto 1X2"
                            else -> "Fallo 1X2"
                        },
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = outcomeColor
                    )
                    if (record.exactScoreHit == true) {
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = AmberGold.copy(alpha = 0.18f)
                        ) {
                            Text(
                                text = "Exacto",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = AmberGold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                if (record.isEvaluated && record.actualHomeScore != null && record.actualAwayScore != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = CarbonElevated
                    ) {
                        Text(
                            text = "Final: ${record.actualHomeScore} - ${record.actualAwayScore}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LeagueAccuracyChartsSection(
    byLeague: List<LeagueAccuracyStat>
) {
    var chartMode by remember { mutableIntStateOf(0) } // 0 = Global, 1 = Poisson vs IA
    var selectedIdx by remember(byLeague.size) { mutableIntStateOf(0) }
    val safeSelectedIdx = selectedIdx.coerceIn(0, (byLeague.size - 1).coerceAtLeast(0))
    val selectedLeague = byLeague.getOrNull(safeSelectedIdx)

    Surface(
        shape = MaterialTheme.shapes.large,
        color = CarbonSurface,
        border = BorderStroke(1.dp, TacticalCyan.copy(alpha = 0.52f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("league_accuracy_charts_card")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.BarChart,
                        contentDescription = null,
                        tint = TacticalCyan,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Efectividad por Liga",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }
                Text(
                    text = "${byLeague.size} ${if (byLeague.size == 1) "liga" else "ligas"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(8.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0 to "Global 1X2", 1 to "Poisson vs IA").forEach { (idx, label) ->
                    val selected = chartMode == idx
                    FilterChip(
                        selected = selected,
                        onClick = { chartMode = idx },
                        label = {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = if (idx == 0) TurfEmeraldContainer else TacticalCyan.copy(alpha = 0.2f),
                            selectedLabelColor = if (idx == 0) TurfEmerald else TacticalCyan,
                            containerColor = CarbonElevated,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = BorderSubtle,
                            selectedBorderColor = if (idx == 0) TurfEmerald.copy(alpha = 0.6f) else TacticalCyan.copy(alpha = 0.6f)
                        ),
                        modifier = Modifier.testTag("league_chart_mode_$idx")
                    )
                }
            }

            if (chartMode == 1) {
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    ChartLegendDot(label = "Poisson", color = TurfEmerald)
                    ChartLegendDot(label = "Gemini IA", color = TacticalCyan)
                }
            }

            Spacer(Modifier.height(10.dp))

            // Vertical Bar Chart with Y-axis gridlines
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = PitchObsidian.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, BorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 12.dp)
                ) {
                    // Y-axis percentage labels
                    Column(
                        modifier = Modifier.height(144.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                        horizontalAlignment = Alignment.End
                    ) {
                        listOf("100%", "75%", "50%", "25%", "0%").forEach { tick ->
                            Text(
                                text = tick,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))

                    val scrollState = rememberScrollState()
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(scrollState)
                    ) {
                        val slotWidth = if (chartMode == 1) 82.dp else 68.dp
                        val chartTotalWidth = (slotWidth * byLeague.size).coerceAtLeast(240.dp)
                        Column(modifier = Modifier.width(chartTotalWidth)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(144.dp)
                            ) {
                                Spacer(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .drawWithCache {
                                            val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                                            onDrawBehind {
                                                listOf(0f, 0.25f, 0.50f, 0.75f, 1f).forEach { frac ->
                                                    val y = size.height * frac
                                                    drawLine(
                                                        color = if (frac == 0.5f) Color(0x40FFC400) else Color(0x289FB0C2),
                                                        start = Offset(0f, y),
                                                        end = Offset(size.width, y),
                                                        strokeWidth = if (frac == 0.5f) 1.8f else 1.2f,
                                                        pathEffect = dash
                                                    )
                                                }
                                            }
                                        }
                                )

                                Row(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                    verticalAlignment = Alignment.Bottom
                                ) {
                                    byLeague.forEachIndexed { idx, lg ->
                                        val isSelected = idx == safeSelectedIdx
                                        Column(
                                            modifier = Modifier
                                                .width(slotWidth)
                                                .fillMaxHeight()
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable { selectedIdx = idx }
                                                .padding(horizontal = 4.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Bottom
                                        ) {
                                            if (chartMode == 0) {
                                                val animPct by animateFloatAsState(
                                                    targetValue = lg.hitRatePct / 100f,
                                                    animationSpec = tween(durationMillis = 480),
                                                    label = "globalBar_${lg.leagueName}"
                                                )
                                                val barAccent = when {
                                                    lg.hitRatePct >= 60 -> TurfEmerald
                                                    lg.hitRatePct >= 45 -> TacticalCyan
                                                    else -> AmberGold
                                                }
                                                val barBrush = remember(barAccent) {
                                                    Brush.verticalGradient(
                                                        colors = listOf(barAccent, barAccent.copy(alpha = 0.45f))
                                                    )
                                                }
                                                Text(
                                                    text = "${lg.hitRatePct}%",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = barAccent
                                                )
                                                Spacer(Modifier.height(3.dp))
                                                Canvas(
                                                    modifier = Modifier
                                                        .width(24.dp)
                                                        .weight(1f, fill = true)
                                                ) {
                                                    val barHeight = (size.height * animPct).coerceAtLeast(if (lg.evaluatedCount > 0) 6f else 0f)
                                                    val top = size.height - barHeight
                                                    if (isSelected) {
                                                        drawRoundRect(
                                                            color = barAccent.copy(alpha = 0.22f),
                                                            topLeft = Offset(-4f, (top - 4f).coerceAtLeast(0f)),
                                                            size = Size(size.width + 8f, barHeight + 4f),
                                                            cornerRadius = CornerRadius(10f, 10f)
                                                        )
                                                    }
                                                    drawRoundRect(
                                                        brush = barBrush,
                                                        topLeft = Offset(0f, top),
                                                        size = Size(size.width, barHeight),
                                                        cornerRadius = CornerRadius(8f, 8f)
                                                    )
                                                }
                                            } else {
                                                val pPct = if (lg.poissonEvaluated > 0) lg.poissonHitRatePct else 0
                                                val aPct = if (lg.aiEvaluated > 0) lg.aiHitRatePct else 0
                                                val animP by animateFloatAsState(
                                                    targetValue = pPct / 100f,
                                                    animationSpec = tween(durationMillis = 480),
                                                    label = "poissonBar_${lg.leagueName}"
                                                )
                                                val animA by animateFloatAsState(
                                                    targetValue = aPct / 100f,
                                                    animationSpec = tween(durationMillis = 480),
                                                    label = "aiBar_${lg.leagueName}"
                                                )
                                                Text(
                                                    text = "${if (lg.poissonEvaluated > 0) "$pPct" else "-"}/${if (lg.aiEvaluated > 0) "$aPct" else "-"}",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                    color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1
                                                )
                                                Spacer(Modifier.height(3.dp))
                                                Canvas(
                                                    modifier = Modifier
                                                        .width(34.dp)
                                                        .weight(1f, fill = true)
                                                ) {
                                                    val singleW = (size.width - 6f) / 2f
                                                    val pH = if (lg.poissonEvaluated > 0) (size.height * animP).coerceAtLeast(6f) else 0f
                                                    val aH = if (lg.aiEvaluated > 0) (size.height * animA).coerceAtLeast(6f) else 0f
                                                    if (pH > 0f) {
                                                        drawRoundRect(
                                                            color = TurfEmerald,
                                                            topLeft = Offset(0f, size.height - pH),
                                                            size = Size(singleW, pH),
                                                            cornerRadius = CornerRadius(6f, 6f)
                                                        )
                                                    }
                                                    if (aH > 0f) {
                                                        drawRoundRect(
                                                            color = TacticalCyan,
                                                            topLeft = Offset(singleW + 6f, size.height - aH),
                                                            size = Size(singleW, aH),
                                                            cornerRadius = CornerRadius(6f, 6f)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                byLeague.forEachIndexed { idx, lg ->
                                    val isSelected = idx == safeSelectedIdx
                                    Text(
                                        text = lg.leagueName,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                        ),
                                        color = if (isSelected) TurfEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .width(slotWidth)
                                            .clickable { selectedIdx = idx }
                                            .padding(horizontal = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Interactive League Detail Card
            if (selectedLeague != null) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CarbonElevated,
                    border = BorderStroke(1.dp, TurfEmerald.copy(alpha = 0.42f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = selectedLeague.leagueName,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${selectedLeague.hitsCount}/${selectedLeague.evaluatedCount} aciertos (${selectedLeague.hitRatePct}%)",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (selectedLeague.hitRatePct >= 50) TurfEmerald else AmberGold
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            MetricPill(
                                label = "Poisson",
                                value = if (selectedLeague.poissonEvaluated > 0) "${selectedLeague.poissonHitRatePct}%" else "--",
                                accent = TurfEmerald,
                                modifier = Modifier.weight(1f)
                            )
                            MetricPill(
                                label = "Gemini IA",
                                value = if (selectedLeague.aiEvaluated > 0) "${selectedLeague.aiHitRatePct}%" else "--",
                                accent = TacticalCyan,
                                modifier = Modifier.weight(1f)
                            )
                            MetricPill(
                                label = "+2.5 Goles",
                                value = "${selectedLeague.over25HitRatePct}%",
                                accent = AmberGold,
                                modifier = Modifier.weight(1f)
                            )
                            MetricPill(
                                label = "Ambos M.",
                                value = "${selectedLeague.bttsHitRatePct}%",
                                accent = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                byLeague.forEachIndexed { idx, lg ->
                    val isSelected = idx == safeSelectedIdx
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { selectedIdx = idx }
                            .padding(vertical = 2.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = lg.leagueName,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (isSelected) TacticalCyan else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${lg.hitsCount}/${lg.evaluatedCount} (${lg.hitRatePct}%)",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = if (lg.hitRatePct >= 50) TurfEmerald else AmberGold
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(CarbonHighlight)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth((lg.hitRatePct / 100f).coerceIn(0.04f, 1f))
                                    .fillMaxHeight()
                                    .background(if (lg.hitRatePct >= 50) TurfEmerald else AmberGold)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChartLegendDot(
    label: String,
    color: Color
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
