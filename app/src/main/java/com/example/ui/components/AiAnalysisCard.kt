package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Sports
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.filled.Balance
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import com.example.data.MatchStatus
import com.example.data.ResolvedMarketContext
import com.example.ui.theme.AmberGold
import com.example.ui.theme.AmberGoldContainer
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.LiveCrimson
import com.example.ui.theme.LiveCrimsonContainer
import com.example.ui.theme.PitchObsidian
import com.example.ui.theme.TacticalCyan
import com.example.ui.theme.TacticalCyanContainer
import com.example.ui.theme.TurfEmerald
import com.example.ui.theme.TurfEmeraldContainer
import com.example.ui.theme.cyberPitchBorderBrush
import com.example.viewmodel.AiAnalysisUiState

@Composable
fun AiPredictionSection(
    aiState: AiAnalysisUiState,
    onAnalyzeClick: () -> Unit,
    isAmericanFootball: Boolean = false,
    homeTeamShortName: String = "Local",
    awayTeamShortName: String = "Visita",
    matchStatus: MatchStatus = MatchStatus.PRE,
    finalScoreText: String = "",
    onShareForecast: (() -> Unit)? = null,
    onForceReanalyzeClick: (() -> Unit)? = null,
    marketContext: ResolvedMarketContext? = null,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val isPostMatchMode = matchStatus == MatchStatus.POST ||
        (aiState is AiAnalysisUiState.Success && aiState.analysis.isPostMatchReview)
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = CarbonSurface,
        border = BorderStroke(1.dp, cyberPitchBorderBrush(0.58f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = AmberGold,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isPostMatchMode) {
                            "Resumen Táctico Post-Partido"
                        } else {
                            "Análisis Táctico con IA"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isPostMatchMode) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = TacticalCyanContainer,
                        border = BorderStroke(1.dp, TacticalCyan.copy(alpha = 0.55f)),
                        modifier = Modifier.testTag("ai_post_match_badge")
                    ) {
                        Text(
                            text = "FINAL • 3 CLAVES",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = TacticalCyan,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            if (aiState is AiAnalysisUiState.Success) {
                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Schedule,
                            contentDescription = null,
                            tint = if (aiState.isFromCache) TacticalCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = when {
                                aiState.isFromCache && aiState.cachedAtDisplay.isNotBlank() ->
                                    "Guardado en caché (2h) • ${aiState.cachedAtDisplay}"
                                aiState.isFromCache ->
                                    "Guardado en caché (2h)"
                                aiState.cachedAtDisplay.isNotBlank() ->
                                    "Generado • ${aiState.cachedAtDisplay}"
                                else -> "Análisis actualizado"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (aiState.isFromCache) TacticalCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            (onForceReanalyzeClick ?: onAnalyzeClick).invoke()
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("ai_reanalyze_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Actualizar análisis",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Actualizar análisis",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            when (aiState) {
                is AiAnalysisUiState.Idle -> {
                    Text(
                        text = when {
                            isPostMatchMode ->
                                "Partido finalizado. Genera un resumen ejecutivo en 3 puntos clave explicando las razones estadísticas del marcador final."
                            isAmericanFootball ->
                                "Evalúa eficiencia aérea vs. terrestre, efectividad en 3ra oportunidad y Zona Roja, diferencial de turnovers y reporte médico para calibrar probabilidades con confianza justificada."
                            else ->
                                "Evalúa Local vs. Visita (goles y tiros al arco), bajas confirmadas, historial H2H y posición en tabla para calibrar porcentajes 1X2, +2.5 goles y Ambos Marcan."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onAnalyzeClick()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("ai_analyze_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isPostMatchMode) TacticalCyan else AmberGold,
                            contentColor = PitchObsidian
                        )
                    ) {
                        Icon(
                            imageVector = if (isPostMatchMode) Icons.Default.FactCheck else Icons.Default.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isPostMatchMode) "Generar Resumen Post-Partido" else "Generar Predicción con IA",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }

                is AiAnalysisUiState.Loading -> {
                    AiAnalysisShimmerSkeleton(
                        accentColor = if (isPostMatchMode) TacticalCyan else AmberGold,
                        statusLabel = if (isPostMatchMode) {
                            "Analizando estadísticas finales y redactando resumen en 3 puntos..."
                        } else {
                            "Consultando noticias 48h, bajas, H2H y calibrando IA..."
                        }
                    )
                }

                is AiAnalysisUiState.Error -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = LiveCrimsonContainer,
                        border = BorderStroke(1.dp, LiveCrimson.copy(alpha = 0.4f))
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = aiState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = LiveCrimson
                            )
                            Spacer(Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = onAnalyzeClick,
                                border = BorderStroke(1.dp, LiveCrimson.copy(alpha = 0.5f)),
                                modifier = Modifier.testTag("ai_retry_button")
                            ) {
                                Text("Reintentar análisis", color = LiveCrimson)
                            }
                        }
                    }
                }

                is AiAnalysisUiState.Success -> {
                    val data = aiState.analysis
                    if (isPostMatchMode) {
                        PostMatchExecutiveSummaryContent(
                            data = data,
                            finalScoreText = finalScoreText.ifBlank { data.projectedScore },
                            homeTeamShortName = homeTeamShortName,
                            awayTeamShortName = awayTeamShortName,
                            isAmericanFootball = isAmericanFootball,
                            onShareForecast = onShareForecast
                        )
                    } else {
                    val confidenceColor = when {
                        data.confidenceLevel.contains("Alto", ignoreCase = true) -> TurfEmerald
                        data.confidenceLevel.contains("Bajo", ignoreCase = true) -> LiveCrimson
                        else -> AmberGold
                    }
                    val confidenceBg = when {
                        data.confidenceLevel.contains("Alto", ignoreCase = true) -> TurfEmeraldContainer
                        data.confidenceLevel.contains("Bajo", ignoreCase = true) -> LiveCrimsonContainer
                        else -> AmberGoldContainer
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = data.headline,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = confidenceBg,
                            border = BorderStroke(1.dp, confidenceColor.copy(alpha = 0.6f))
                        ) {
                            Text(
                                text = "Confianza ${data.confidenceLevel}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = confidenceColor,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    // Primary Pick & Projected Score
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            modifier = Modifier.weight(1.4f),
                            shape = RoundedCornerShape(12.dp),
                            color = TurfEmeraldContainer,
                            border = BorderStroke(1.dp, TurfEmerald.copy(alpha = 0.45f))
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "PICK PRINCIPAL",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TurfEmerald
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = data.recommendedPick,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        Surface(
                            modifier = Modifier.weight(0.75f),
                            shape = RoundedCornerShape(12.dp),
                            color = AmberGoldContainer,
                            border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.45f))
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "MARCADOR",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AmberGold
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = data.projectedScore,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    // Calibrated Percentages (1X2, Over/Under 2.5, BTTS)
                    val hasCalibratedProbs = (data.calibratedHomeWinProb + data.calibratedDrawProb + data.calibratedAwayWinProb) > 0 ||
                        data.calibratedOver25Prob > 0 || data.calibratedBttsProb > 0
                    if (hasCalibratedProbs) {
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = CarbonElevated,
                            border = BorderStroke(1.dp, TurfEmerald.copy(alpha = 0.35f))
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "PORCENTAJES CALIBRADOS IA",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = TurfEmerald
                                )
                                Spacer(Modifier.height(8.dp))
                                if (data.calibratedHomeWinProb + data.calibratedDrawProb + data.calibratedAwayWinProb > 0) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        CalibratedProbPill(
                                            label = homeTeamShortName,
                                            pct = data.calibratedHomeWinProb,
                                            accent = TurfEmerald,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (!isAmericanFootball || data.calibratedDrawProb > 0) {
                                            CalibratedProbPill(
                                                label = "Empate",
                                                pct = data.calibratedDrawProb,
                                                accent = AmberGold,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        CalibratedProbPill(
                                            label = awayTeamShortName,
                                            pct = data.calibratedAwayWinProb,
                                            accent = TacticalCyan,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    Spacer(Modifier.height(8.dp))
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (data.calibratedOver25Prob > 0) {
                                        val underPct = if (data.calibratedUnder25Prob > 0) {
                                            data.calibratedUnder25Prob
                                        } else {
                                            (100 - data.calibratedOver25Prob).coerceIn(0, 100)
                                        }
                                        Surface(
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            color = PitchObsidian,
                                            border = BorderStroke(1.dp, TacticalCyan.copy(alpha = 0.35f))
                                        ) {
                                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                                                Text(
                                                    text = when {
                                                        marketContext != null -> "ALTAS / BAJAS (${marketContext.overUnderLineFormatted})"
                                                        isAmericanFootball -> "ALTAS / BAJAS PTS"
                                                        else -> "MÁS / MENOS 2.5 GOLES"
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = TacticalCyan,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Spacer(Modifier.height(2.dp))
                                                Text(
                                                    text = if (marketContext != null) {
                                                        "Más ${marketContext.overUnderLineFormatted}: ${data.calibratedOver25Prob}%  ·  Menos: $underPct%"
                                                    } else {
                                                        "+ ${data.calibratedOver25Prob}%  ·  - $underPct%"
                                                    },
                                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                    }
                                    if (data.calibratedBttsProb > 0) {
                                        Surface(
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            color = PitchObsidian,
                                            border = BorderStroke(1.dp, TurfEmerald.copy(alpha = 0.35f))
                                        ) {
                                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                                                Text(
                                                    text = when {
                                                        isAmericanFootball && marketContext != null ->
                                                            "SPREAD ${marketContext.favoriteAbbr} ${marketContext.favoriteSpreadFormatted}"
                                                        isAmericanFootball -> "SPREAD FAVORITO"
                                                        else -> "AMBOS MARCAN"
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = TurfEmerald,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Spacer(Modifier.height(2.dp))
                                                Text(
                                                    text = if (isAmericanFootball && marketContext != null) {
                                                        "${marketContext.favoriteAbbr} ${marketContext.favoriteSpreadFormatted}: ${data.calibratedBttsProb}%  ·  ${marketContext.underdogAbbr} ${marketContext.underdogSpreadFormatted}: ${(100 - data.calibratedBttsProb).coerceIn(0, 100)}%"
                                                    } else if (isAmericanFootball) {
                                                        "Favorito ${data.calibratedBttsProb}%  ·  No Fav. ${(100 - data.calibratedBttsProb).coerceIn(0, 100)}%"
                                                    } else {
                                                        "Sí ${data.calibratedBttsProb}%  ·  No ${(100 - data.calibratedBttsProb).coerceIn(0, 100)}%"
                                                    },
                                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                    }
                                }
                                if (isAmericanFootball && marketContext != null) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = "${marketContext.favoriteSpreadRuleText} · ${marketContext.underdogSpreadRuleText}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    if (data.detectedKeyNewsFactors.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_detected_news_factors"),
                            shape = RoundedCornerShape(12.dp),
                            color = CarbonElevated,
                            border = BorderStroke(1.dp, TacticalCyan.copy(alpha = 0.45f))
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Newspaper,
                                        contentDescription = null,
                                        tint = TacticalCyan,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Factores Clave Detectados",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = TacticalCyan
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                data.detectedKeyNewsFactors.take(3).forEach { newsFactor ->
                                    Row(
                                        modifier = Modifier.padding(vertical = 2.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Text(
                                            text = "•",
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                            color = AmberGold
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = newsFactor,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (data.confidenceJustification.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = confidenceBg,
                            border = BorderStroke(1.dp, confidenceColor.copy(alpha = 0.35f))
                        ) {
                            Text(
                                text = "Sustento de Confianza (${data.confidenceLevel}): ${data.confidenceJustification}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    if (data.expectedCorners.isNotBlank() || data.expectedFouls.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (data.expectedCorners.isNotBlank()) {
                                Surface(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp),
                                    color = CarbonElevated,
                                    border = BorderStroke(1.dp, TacticalCyan.copy(alpha = 0.4f))
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Default.Flag,
                                                contentDescription = null,
                                                tint = TacticalCyan,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(Modifier.width(5.dp))
                                            Text(
                                                text = if (isAmericanFootball) "CASTIGOS / YARDAS" else "TIROS DE ESQUINA (APROX.)",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TacticalCyan
                                            )
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = data.expectedCorners,
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                            if (data.expectedFouls.isNotBlank()) {
                                Surface(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp),
                                    color = CarbonElevated,
                                    border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.4f))
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Default.Sports,
                                                contentDescription = null,
                                                tint = AmberGold,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(Modifier.width(5.dp))
                                            Text(
                                                text = if (isAmericanFootball) "TURNOVERS (APROX.)" else "FALTAS (APROX.)",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = AmberGold
                                            )
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = data.expectedFouls,
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Systematic 3-step Tactical Breakdown
                    if (
                        data.offensiveDefensiveDiff.isNotBlank() ||
                        data.injuriesImpactNote.isNotBlank() ||
                        data.goalsCornersTrendNote.isNotBlank()
                    ) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Metodología Táctica",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (data.offensiveDefensiveDiff.isNotBlank()) {
                                TacticalPillarCard(
                                    icon = Icons.Default.Balance,
                                    title = if (isAmericanFootball) {
                                        "(a) Eficiencia Aérea vs. Terrestre (Local vs. Visita)"
                                    } else {
                                        "(a) Diferencial Ofensivo / Defensivo (Local vs. Visita)"
                                    },
                                    body = data.offensiveDefensiveDiff,
                                    accent = TurfEmerald
                                )
                            }
                            if (data.injuriesImpactNote.isNotBlank()) {
                                TacticalPillarCard(
                                    icon = Icons.Default.MedicalServices,
                                    title = if (isAmericanFootball) {
                                        "(b) Reporte de Lesionados y Noticias"
                                    } else {
                                        "(b) Peso Táctico de Bajas Confirmadas"
                                    },
                                    body = data.injuriesImpactNote,
                                    accent = AmberGold
                                )
                            }
                            if (data.goalsCornersTrendNote.isNotBlank()) {
                                TacticalPillarCard(
                                    icon = Icons.Default.ShowChart,
                                    title = if (isAmericanFootball) {
                                        "(c) 3ra Oportunidad, Zona Roja y Dif. de Turnovers"
                                    } else {
                                        "(c) Tendencia de Goles y Córners"
                                    },
                                    body = data.goalsCornersTrendNote,
                                    accent = TacticalCyan
                                )
                            }
                        }
                    }

                    if (data.tacticalSummary.isNotBlank()) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = data.tacticalSummary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    if (data.liveMomentumNote.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = CarbonElevated,
                            border = BorderStroke(1.dp, TacticalCyan.copy(alpha = 0.35f))
                        ) {
                            Text(
                                text = "Ritmo / Impulso: ${data.liveMomentumNote}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TacticalCyan,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    if (data.keyFactors.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Claves Estadísticas",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                        data.keyFactors.forEach { factor ->
                            Row(
                                modifier = Modifier.padding(vertical = 3.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = TurfEmerald,
                                    modifier = Modifier
                                        .padding(top = 2.dp)
                                        .size(14.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = factor,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    if (data.marketSuggestions.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Mercados Sugeridos",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            data.marketSuggestions.forEach { mkt ->
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp),
                                    color = CarbonElevated,
                                    border = BorderStroke(1.dp, BorderSubtle)
                                ) {
                                    Text(
                                        text = "• $mkt",
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (data.riskWarning.isNotBlank()) {
                        Spacer(Modifier.height(12.dp))
                        Row(
                            verticalAlignment = Alignment.Top,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.WarningAmber,
                                contentDescription = null,
                                tint = AmberGold,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(15.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Riesgo: ${data.riskWarning}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (onShareForecast != null) {
                        Spacer(Modifier.height(14.dp))
                        OutlinedButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onShareForecast()
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, TurfEmerald.copy(alpha = 0.65f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = TurfEmerald),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("ai_share_forecast_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Compartir Pronóstico",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                    }
                }
            }
        }
    }
}

@Composable
private fun PostMatchExecutiveSummaryContent(
    data: com.example.data.AiMatchAnalysis,
    finalScoreText: String,
    homeTeamShortName: String,
    awayTeamShortName: String,
    isAmericanFootball: Boolean,
    onShareForecast: (() -> Unit)?
) {
    val haptics = LocalHapticFeedback.current
    val points = data.postMatchExecutivePoints.ifEmpty { data.keyFactors }.take(3)

    Text(
        text = data.headline,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onSurface
    )
    Spacer(Modifier.height(10.dp))

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = CarbonElevated,
        border = BorderStroke(1.dp, TacticalCyan.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "MARCADOR FINAL",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = TacticalCyan
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "$homeTeamShortName vs $awayTeamShortName",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = TurfEmeraldContainer,
                border = BorderStroke(1.dp, TurfEmerald.copy(alpha = 0.5f))
            ) {
                Text(
                    text = finalScoreText,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = TurfEmerald,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }

    if (points.isNotEmpty()) {
        Spacer(Modifier.height(12.dp))
        Text(
            text = "3 Puntos Clave del Resultado",
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = TurfEmerald
        )
        Spacer(Modifier.height(8.dp))
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.testTag("post_match_executive_points")
        ) {
            points.forEachIndexed { index, point ->
                val accent = when (index) {
                    0 -> TurfEmerald
                    1 -> TacticalCyan
                    else -> AmberGold
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = CarbonElevated,
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.padding(11.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = accent.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.55f))
                        ) {
                            Text(
                                text = "${index + 1}",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                                color = accent,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = point,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }

    if (data.tacticalSummary.isNotBlank()) {
        Spacer(Modifier.height(12.dp))
        Text(
            text = data.tacticalSummary,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }

    if (data.offensiveDefensiveDiff.isNotBlank() || data.goalsCornersTrendNote.isNotBlank() || data.injuriesImpactNote.isNotBlank()) {
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (data.offensiveDefensiveDiff.isNotBlank()) {
                TacticalPillarCard(
                    icon = Icons.Default.Balance,
                    title = if (isAmericanFootball) "Volumen y Eficiencia Final" else "Dominio y Volumen Ofensivo",
                    body = data.offensiveDefensiveDiff,
                    accent = TurfEmerald
                )
            }
            if (data.goalsCornersTrendNote.isNotBlank()) {
                TacticalPillarCard(
                    icon = Icons.Default.ShowChart,
                    title = "Efectividad y Ritmo del Encuentro",
                    body = data.goalsCornersTrendNote,
                    accent = TacticalCyan
                )
            }
            if (data.injuriesImpactNote.isNotBlank()) {
                TacticalPillarCard(
                    icon = Icons.Default.FactCheck,
                    title = "Eventos Determinantes y Bajas",
                    body = data.injuriesImpactNote,
                    accent = AmberGold
                )
            }
        }
    }

    if (onShareForecast != null) {
        Spacer(Modifier.height(14.dp))
        OutlinedButton(
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onShareForecast()
            },
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, TacticalCyan.copy(alpha = 0.65f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = TacticalCyan),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("ai_share_forecast_button")
        ) {
            Icon(
                imageVector = Icons.Default.Share,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Compartir Resumen",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
            )
        }
    }
}

@Composable
private fun CalibratedProbPill(
    label: String,
    pct: Int,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = PitchObsidian,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "$pct%",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = accent
            )
        }
    }
}

@Composable
private fun TacticalPillarCard(
    icon: ImageVector,
    title: String,
    body: String,
    accent: Color
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = CarbonElevated,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = accent
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
