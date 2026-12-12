package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.FootballMatch
import com.example.data.MatchChatMessage
import com.example.data.MatchStatus
import com.example.data.SportMode
import com.example.data.WhatIfSimulationResult
import com.example.data.resolveMarketContext
import com.example.ui.theme.AmberGold
import com.example.ui.theme.AmberGoldContainer
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonHighlight
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.LiveCrimson
import com.example.ui.theme.LiveCrimsonContainer
import com.example.ui.theme.PitchObsidian
import com.example.ui.theme.TacticalCyan
import com.example.ui.theme.TacticalCyanContainer
import com.example.ui.theme.TurfEmerald
import com.example.ui.theme.TurfEmeraldContainer
import com.example.ui.theme.cyberPitchBorderBrush
import com.example.viewmodel.WhatIfUiState
import java.util.Locale

@Composable
fun MatchAiQuickAssistantCard(
    match: FootballMatch,
    chatMessages: List<MatchChatMessage>,
    isChatLoading: Boolean,
    chatError: String?,
    whatIfState: WhatIfUiState,
    onSendQuestion: (String) -> Unit,
    onClearChat: () -> Unit,
    onOpenWhatIfSimulator: () -> Unit,
    onClearWhatIf: () -> Unit,
    modifier: Modifier = Modifier
) {
    var inputQuery by rememberSaveable(match.id) { mutableStateOf("") }
    val keyboard = LocalSoftwareKeyboardController.current
    val haptic = LocalHapticFeedback.current

    val quickPrompts = remember(match.id, match.status, match.sport) {
        if (match.sport == SportMode.AMERICAN_FOOTBALL) {
            listOf(
                "¿Ventaja en yardas y 3er down?",
                "¿Conviene Spread o Altas?",
                "¿Cómo afectan las lesiones?",
                "¿Qué esperar del cierre?"
            )
        } else {
            when (match.status) {
                MatchStatus.LIVE -> listOf(
                    "¿Quién está dominando ahora?",
                    "¿Hay valor en +2.5 goles?",
                    "¿Riesgo de tarjetas o cambios?",
                    "¿Cómo se proyecta el cierre?"
                )
                MatchStatus.POST -> listOf(
                    "¿Cuál fue la clave táctica?",
                    "¿Se cumplieron las tendencias estadísticas?",
                    "¿Quién fue el jugador decisivo?"
                )
                MatchStatus.PRE -> listOf(
                    "¿Quién tiene ventaja táctica?",
                    "¿Conviene +2.5 goles o BTTS?",
                    "¿Cómo pesan las bajas?",
                    "¿Jugador con más peligro?"
                )
            }
        }
    }

    val submitQuestion = {
        val trimmed = inputQuery.trim()
        if (trimmed.isNotEmpty() && !isChatLoading) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onSendQuestion(trimmed)
            inputQuery = ""
            keyboard?.hide()
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("match_ai_quick_assistant_card"),
        shape = MaterialTheme.shapes.large,
        color = CarbonSurface,
        border = BorderStroke(1.dp, cyberPitchBorderBrush(0.68f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            TurfEmerald.copy(alpha = 0.06f),
                            Color.Transparent,
                            TacticalCyan.copy(alpha = 0.05f)
                        )
                    )
                )
                .padding(14.dp)
        ) {
            // Header + "¿Qué pasaría si...?" Simulator Button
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
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(TurfEmeraldContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Psychology,
                            contentDescription = null,
                            tint = TurfEmerald,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Chat Rápido IA",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${match.homeTeam.shortName} vs ${match.awayTeam.shortName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(Modifier.width(8.dp))

                Surface(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenWhatIfSimulator()
                    },
                    shape = RoundedCornerShape(999.dp),
                    color = if (whatIfState is WhatIfUiState.Success) TurfEmeraldContainer else TacticalCyanContainer,
                    border = BorderStroke(
                        1.dp,
                        if (whatIfState is WhatIfUiState.Success) TurfEmerald else TacticalCyan
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("open_what_if_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Science,
                            contentDescription = "Simulador Qué pasaría si",
                            tint = if (whatIfState is WhatIfUiState.Success) TurfEmerald else TacticalCyan,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "¿Qué pasaría si...?",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (whatIfState is WhatIfUiState.Success) TurfEmerald else TacticalCyan,
                            maxLines = 1
                        )
                    }
                }
            }

            // Inline active simulation preview banner
            AnimatedVisibility(visible = whatIfState is WhatIfUiState.Success) {
                if (whatIfState is WhatIfUiState.Success) {
                    val sim = whatIfState.result
                    Column {
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onOpenWhatIfSimulator() }
                                .testTag("what_if_inline_summary"),
                            shape = RoundedCornerShape(12.dp),
                            color = CarbonElevated,
                            border = BorderStroke(1.dp, TurfEmerald.copy(alpha = 0.55f))
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Bolt,
                                            contentDescription = null,
                                            tint = AmberGold,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = "Simulación: ${sim.scenarioTitle}",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = AmberGold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = onClearWhatIf,
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Limpiar simulación",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    WhatIfMiniStatPill(
                                        label = match.homeTeam.shortName,
                                        newPct = sim.homeWinProb,
                                        deltaPct = sim.homeWinProb - match.prediction.homeWinProb,
                                        accent = TurfEmerald
                                    )
                                    if (match.sport != SportMode.AMERICAN_FOOTBALL) {
                                        WhatIfMiniStatPill(
                                            label = "Empate",
                                            newPct = sim.drawProb,
                                            deltaPct = sim.drawProb - match.prediction.drawProb,
                                            accent = AmberGold
                                        )
                                    }
                                    WhatIfMiniStatPill(
                                        label = match.awayTeam.shortName,
                                        newPct = sim.awayWinProb,
                                        deltaPct = sim.awayWinProb - match.prediction.awayWinProb,
                                        accent = TacticalCyan
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Pick ajustado: ${sim.adjustedPick} • Toca para ver detalle",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TurfEmerald
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Quick Prompt Chips
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(end = 4.dp)
            ) {
                items(
                    items = quickPrompts,
                    key = { it },
                    contentType = { "quick_chat_prompt" }
                ) { prompt ->
                    Surface(
                        onClick = {
                            if (!isChatLoading) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSendQuestion(prompt)
                            }
                        },
                        shape = RoundedCornerShape(999.dp),
                        color = CarbonElevated,
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier.testTag("quick_chat_chip")
                    ) {
                        Text(
                            text = prompt,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // Chat Messages Thread
            AnimatedVisibility(visible = chatMessages.isNotEmpty()) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Conversación sobre el partido",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(
                            onClick = onClearChat,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.testTag("clear_match_chat_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "Limpiar chat",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Limpiar",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        chatMessages.forEach { msg ->
                            MatchChatBubble(message = msg)
                        }
                    }
                }
            }

            // Real Error Banner
            if (!chatError.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = LiveCrimsonContainer,
                    border = BorderStroke(1.dp, LiveCrimson.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = chatError,
                        style = MaterialTheme.typography.bodySmall,
                        color = LiveCrimson,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Quick Chat Input Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = inputQuery,
                    onValueChange = { inputQuery = it },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("match_chat_input"),
                    placeholder = {
                        Text(
                            text = "Pregunta a la IA sobre este partido...",
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = TurfEmerald,
                        unfocusedBorderColor = BorderSubtle,
                        focusedContainerColor = CarbonElevated,
                        unfocusedContainerColor = CarbonElevated,
                        cursorColor = TurfEmerald
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { submitQuestion() })
                )

                Surface(
                    onClick = { submitQuestion() },
                    enabled = inputQuery.isNotBlank() && !isChatLoading,
                    shape = RoundedCornerShape(14.dp),
                    color = if (inputQuery.isNotBlank() && !isChatLoading) TurfEmerald else CarbonHighlight,
                    modifier = Modifier
                        .size(48.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("match_chat_send_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isChatLoading) {
                            ShimmerBlock(
                                modifier = Modifier.size(22.dp),
                                shape = CircleShape,
                                accentColor = TurfEmerald
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Enviar pregunta a la IA",
                                tint = if (inputQuery.isNotBlank()) PitchObsidian else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MatchChatBubble(message: MatchChatMessage) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.92f),
            shape = RoundedCornerShape(
                topStart = 14.dp,
                topEnd = 14.dp,
                bottomStart = if (message.isUser) 14.dp else 4.dp,
                bottomEnd = if (message.isUser) 4.dp else 14.dp
            ),
            color = if (message.isUser) TacticalCyanContainer else CarbonElevated,
            border = BorderStroke(
                1.dp,
                if (message.isUser) TacticalCyan.copy(alpha = 0.50f) else TurfEmerald.copy(alpha = 0.45f)
            )
        ) {
            Column(modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (message.isUser) "Tú" else "TactiQ IA",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (message.isUser) TacticalCyan else TurfEmerald
                    )
                    if (message.isStreaming) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ShimmerBlock(
                                modifier = Modifier
                                    .width(42.dp)
                                    .height(10.dp),
                                shape = RoundedCornerShape(999.dp),
                                accentColor = TurfEmerald
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Analizando...",
                                style = MaterialTheme.typography.labelSmall,
                                color = TurfEmerald
                            )
                        }
                    } else if (message.timestampDisplay.isNotBlank()) {
                        Text(
                            text = message.timestampDisplay,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = message.text.ifBlank { "Consultando métricas del encuentro..." },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun WhatIfMiniStatPill(
    label: String,
    newPct: Int,
    deltaPct: Int,
    accent: Color
) {
    val deltaPrefix = if (deltaPct > 0) "+" else ""
    val deltaColor = when {
        deltaPct > 0 -> TurfEmerald
        deltaPct < 0 -> LiveCrimson
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "$newPct%",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = accent
            )
            Spacer(Modifier.width(3.dp))
            Text(
                text = "($deltaPrefix$deltaPct%)",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = deltaColor
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WhatIfSimulatorModalSheet(
    match: FootballMatch,
    whatIfState: WhatIfUiState,
    activeScenario: String,
    onRunSimulation: (String) -> Unit,
    onClearSimulation: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var scenarioInput by rememberSaveable(match.id) {
        mutableStateOf(activeScenario)
    }
    val keyboard = LocalSoftwareKeyboardController.current
    val haptic = LocalHapticFeedback.current

    val homeStar = remember(match.id, match.homePlayers, match.featuredPlayers) {
        (match.featuredPlayers.filter { it.isHome } + match.homePlayers)
            .firstOrNull()
            ?.shortName
            ?.takeIf { it.isNotBlank() }
    }
    val awayStar = remember(match.id, match.awayPlayers, match.featuredPlayers) {
        (match.featuredPlayers.filter { !it.isHome } + match.awayPlayers)
            .firstOrNull()
            ?.shortName
            ?.takeIf { it.isNotBlank() }
    }

    val presetScenarios = remember(match.id, match.sport, homeStar, awayStar) {
        if (match.sport == SportMode.AMERICAN_FOOTBALL) {
            listOf(
                if (homeStar != null) "Lesión de $homeStar (${match.homeTeam.shortName})"
                else "Lesión del QB titular de ${match.homeTeam.shortName}",
                if (awayStar != null) "Lesión de $awayStar (${match.awayTeam.shortName})"
                else "Lesión de receptor clave de ${match.awayTeam.shortName}",
                "Lluvia intensa y viento fuerte (>35 km/h)",
                "2+ entregas de balón tempranas de ${match.homeTeam.shortName}",
                "Defensiva visitante domina en 3er down"
            )
        } else {
            listOf(
                if (homeStar != null) "Lesión de $homeStar (${match.homeTeam.shortName})"
                else "Lesión de jugador clave de ${match.homeTeam.shortName}",
                if (awayStar != null) "Lesión de $awayStar (${match.awayTeam.shortName})"
                else "Lesión de goleador de ${match.awayTeam.shortName}",
                "Lluvia intensa y cancha pesada",
                "Tarjeta roja temprana para ${match.homeTeam.shortName} (min 25')",
                "Gol tempranero de ${match.awayTeam.shortName} antes del 15'"
            )
        }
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
                .testTag("what_if_simulator_sheet")
        ) {
            // Sheet Title
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Science,
                        contentDescription = null,
                        tint = TacticalCyan,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Simulador '¿Qué pasaría si...?'",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Recalcula probabilidades al instante con IA",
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
                        contentDescription = "Cerrar simulador",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Preset Chips
            Text(
                text = "Escenarios rápidos para ${match.homeTeam.shortName} vs ${match.awayTeam.shortName}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    items = presetScenarios,
                    key = { it },
                    contentType = { "what_if_preset" }
                ) { preset ->
                    val isSelected = scenarioInput.equals(preset, ignoreCase = true)
                    Surface(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            scenarioInput = preset
                            onRunSimulation(preset)
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) TurfEmeraldContainer else CarbonElevated,
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) TurfEmerald else BorderSubtle
                        ),
                        modifier = Modifier.testTag("what_if_preset_chip")
                    ) {
                        Text(
                            text = preset,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (isSelected) TurfEmerald else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // Custom Scenario Input + Recalculate Button
            OutlinedTextField(
                value = scenarioInput,
                onValueChange = { scenarioInput = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("what_if_scenario_input"),
                label = { Text("Escenario hipotético personalizado") },
                placeholder = { Text("Ej. Expulsión del portero o lluvia intensa en el 2T") },
                singleLine = false,
                maxLines = 3,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = TacticalCyan,
                    unfocusedBorderColor = BorderSubtle,
                    focusedContainerColor = CarbonElevated,
                    unfocusedContainerColor = CarbonElevated,
                    cursorColor = TurfEmerald
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(
                    onDone = {
                        if (scenarioInput.isNotBlank()) {
                            keyboard?.hide()
                            onRunSimulation(scenarioInput)
                        }
                    }
                )
            )

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        keyboard?.hide()
                        onRunSimulation(scenarioInput)
                    },
                    enabled = scenarioInput.isNotBlank() && whatIfState !is WhatIfUiState.Loading,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("what_if_run_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TurfEmerald,
                        contentColor = PitchObsidian
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Recalcular Probabilidades",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }

                if (whatIfState is WhatIfUiState.Success) {
                    OutlinedButton(
                        onClick = {
                            scenarioInput = ""
                            onClearSimulation()
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("what_if_reset_button"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, BorderSubtle)
                    ) {
                        Text("Base", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Output Area
            when (whatIfState) {
                is WhatIfUiState.Idle -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = CarbonElevated,
                        border = BorderStroke(1.dp, BorderSubtle)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "Línea Base Actual (${match.homeTeam.shortName} vs ${match.awayTeam.shortName})",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = TacticalCyan
                            )
                            Spacer(Modifier.height(8.dp))
                            ProbabilityTriBar(
                                prediction = match.prediction,
                                homeShortName = match.homeTeam.shortName,
                                awayShortName = match.awayTeam.shortName,
                                isAmericanFootball = match.sport == SportMode.AMERICAN_FOOTBALL
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Elige un escenario rápido o escribe uno propio para comparar al instante cómo cambian los porcentajes de victoria, goles/puntos y el pick recomendado.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                is WhatIfUiState.Loading -> {
                    CompactAiShimmerCard(
                        message = "Recalculando modelo y probabilidades...",
                        accentColor = TurfEmerald
                    )
                }

                is WhatIfUiState.Error -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = LiveCrimsonContainer,
                        border = BorderStroke(1.dp, LiveCrimson.copy(alpha = 0.5f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = whatIfState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = LiveCrimson
                            )
                            Spacer(Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = {
                                    if (scenarioInput.isNotBlank()) onRunSimulation(scenarioInput)
                                },
                                border = BorderStroke(1.dp, LiveCrimson.copy(alpha = 0.6f))
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = null,
                                    tint = LiveCrimson,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Reintentar", color = LiveCrimson)
                            }
                        }
                    }
                }

                is WhatIfUiState.Success -> {
                    WhatIfSimulationResultView(
                        match = match,
                        result = whatIfState.result
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable
private fun WhatIfSimulationResultView(
    match: FootballMatch,
    result: WhatIfSimulationResult
) {
    val base = match.prediction
    val isAmerican = match.sport == SportMode.AMERICAN_FOOTBALL
    val mc = remember(match.id, match.marketOdds, match.prediction, match.spreadLine, match.overUnderLine) {
        match.resolveMarketContext()
    }
    val baseOver = if (isAmerican || mc.hasRealOverUnderFromEspn) mc.overProbPct else base.over25Prob
    val baseSec = if (isAmerican || mc.hasRealSpreadFromEspn) mc.favoriteSpreadCoverProbPct else base.bttsProb

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("what_if_result_card"),
        shape = RoundedCornerShape(16.dp),
        color = CarbonElevated,
        border = BorderStroke(1.25.dp, cyberPitchBorderBrush(0.75f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = result.scenarioTitle,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = AmberGold,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = TurfEmeraldContainer
                ) {
                    Text(
                        text = result.confidenceLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = TurfEmerald,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Recalculated Probability Tri-Bar
            ProbabilityTriBar(
                prediction = base.copy(
                    homeWinProb = result.homeWinProb,
                    drawProb = result.drawProb,
                    awayWinProb = result.awayWinProb
                ),
                homeShortName = match.homeTeam.shortName,
                awayShortName = match.awayTeam.shortName,
                isAmericanFootball = isAmerican
            )

            Spacer(Modifier.height(10.dp))

            // Base vs Simulated Delta Row
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = CarbonSurface,
                border = BorderStroke(1.dp, BorderSubtle)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    WhatIfDeltaColumn(
                        title = match.homeTeam.shortName,
                        baseVal = "${base.homeWinProb}%",
                        newVal = "${result.homeWinProb}%",
                        delta = result.homeWinProb - base.homeWinProb,
                        accent = TurfEmerald
                    )
                    if (!isAmerican) {
                        WhatIfDeltaColumn(
                            title = "Empate",
                            baseVal = "${base.drawProb}%",
                            newVal = "${result.drawProb}%",
                            delta = result.drawProb - base.drawProb,
                            accent = AmberGold
                        )
                    }
                    WhatIfDeltaColumn(
                        title = match.awayTeam.shortName,
                        baseVal = "${base.awayWinProb}%",
                        newVal = "${result.awayWinProb}%",
                        delta = result.awayWinProb - base.awayWinProb,
                        accent = TacticalCyan
                    )
                    WhatIfDeltaColumn(
                        title = if (isAmerican || mc.hasRealOverUnderFromEspn) {
                            "Más ${mc.overUnderLineFormatted}"
                        } else {
                            "+2.5 Goles"
                        },
                        baseVal = "$baseOver%",
                        newVal = "${result.overProb}%",
                        delta = result.overProb - baseOver,
                        accent = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Adjusted Pick + Scoreline + Secondary Market
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    modifier = Modifier.weight(1.35f),
                    shape = RoundedCornerShape(12.dp),
                    color = TurfEmeraldContainer,
                    border = BorderStroke(1.dp, TurfEmerald.copy(alpha = 0.5f))
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "PICK RECALIBRADO",
                            style = MaterialTheme.typography.labelSmall,
                            color = TurfEmerald
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = result.adjustedPick,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Surface(
                    modifier = Modifier.weight(0.85f),
                    shape = RoundedCornerShape(12.dp),
                    color = AmberGoldContainer,
                    border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.5f))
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
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = result.adjustedScoreline,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            Text(
                text = buildString {
                    append(if (isAmerican) "Puntos esperados: " else "Goles proyectados: ")
                    append(String.format(Locale.US, "%.2f", result.expectedHomeScore))
                    append(" - ")
                    append(String.format(Locale.US, "%.2f", result.expectedAwayScore))
                    append("  •  ")
                    append(if (isAmerican || mc.hasRealSpreadFromEspn) {
                        "${mc.favoriteAbbr} ${mc.favoriteSpreadFormatted}: "
                    } else {
                        "Ambos Marcan: "
                    })
                    append("${result.secondaryMarketProb}%")
                    val secDelta = result.secondaryMarketProb - baseSec
                    val sign = if (secDelta > 0) "+" else ""
                    append(" ($sign$secDelta%)")
                },
                style = MaterialTheme.typography.labelSmall,
                color = TacticalCyan
            )

            Spacer(Modifier.height(10.dp))

            Text(
                text = result.impactSummary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (result.keyShifts.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                result.keyShifts.forEach { shift ->
                    Row(
                        modifier = Modifier.padding(vertical = 2.dp),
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
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = shift,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WhatIfDeltaColumn(
    title: String,
    baseVal: String,
    newVal: String,
    delta: Int,
    accent: Color
) {
    val sign = if (delta > 0) "+" else ""
    val deltaColor = when {
        delta > 0 -> TurfEmerald
        delta < 0 -> LiveCrimson
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Text(
            text = newVal,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = accent
        )
        Text(
            text = "Base $baseVal ($sign$delta%)",
            style = MaterialTheme.typography.labelSmall,
            color = deltaColor
        )
    }
}
