package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.BettingMarketOption
import com.example.data.FootballMatch
import com.example.data.MatchStatus
import com.example.data.ParlayLeg
import com.example.data.SuggestedParlayGenerator
import com.example.data.probabilityFor
import com.example.ui.components.MetricPill
import com.example.ui.components.SuggestedParlaysContent
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CarbonElevated
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.LiveCrimson
import com.example.ui.theme.PitchObsidian
import com.example.ui.theme.TacticalCyan
import com.example.ui.theme.TurfEmerald
import com.example.ui.theme.TurfEmeraldContainer
import com.example.ui.theme.cyberPitchBorderBrush
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ParlayBuilderScreen(
    legs: List<ParlayLeg>,
    availableMatches: List<FootballMatch>,
    isLoadingCandidates: Boolean = false,
    onEnsureCandidates: (Boolean) -> Unit = {},
    onBack: () -> Unit,
    onAddLeg: (FootballMatch, BettingMarketOption, Double) -> Unit,
    onReplaceLegs: (List<ParlayLeg>) -> Unit = {},
    onAppendLegs: (List<ParlayLeg>) -> Unit = {},
    onUpdateLegOdd: (String, Double) -> Unit,
    onRemoveLeg: (String) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(if (legs.isEmpty()) 0 else 1) }
    var stakeAmountText by remember { mutableStateOf("100") }
    var selectedMatchIdForQuickAdd by remember(availableMatches) {
        mutableStateOf(
            availableMatches.firstOrNull { it.status != MatchStatus.POST }?.id.orEmpty()
        )
    }
    var selectedQuickMarket by remember { mutableStateOf(BettingMarketOption.HOME_WIN) }

    LaunchedEffect(Unit) {
        onEnsureCandidates(false)
    }

    val candidateMatches = remember(availableMatches) {
        availableMatches.filter {
            it.status == MatchStatus.PRE || (it.status == MatchStatus.LIVE && it.currentMinute < 72)
        }.take(24)
    }

    val suggestedTickets = remember(availableMatches) {
        SuggestedParlayGenerator.generate(availableMatches)
    }

    val totalOdd = if (legs.isEmpty()) 0.0 else legs.fold(1.0) { acc, leg -> acc * leg.bookmakerOdd }
    val combinedProb = if (legs.isEmpty()) 0.0 else legs.fold(1.0) { acc, leg -> acc * (leg.modelProbPct / 100.0) }
    val combinedProbPct = (combinedProb * 100.0)
    val fairCombinedOdd = if (combinedProb > 0.0001) 1.0 / combinedProb else 999.0
    val parlayEvPct = if (legs.isEmpty()) 0.0 else (combinedProb * totalOdd - 1.0) * 100.0
    val stakeAmount = stakeAmountText.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val potentialPayout = stakeAmount * totalOdd
    val netProfit = potentialPayout - stakeAmount

    val hasDuplicateMatch = legs.groupBy { it.matchId }.any { it.value.size > 1 }
    val weakestLeg = legs.minByOrNull { it.modelProbPct }

    val evColor = when {
        legs.isEmpty() -> MaterialTheme.colorScheme.onSurfaceVariant
        parlayEvPct >= 2.0 -> TurfEmerald
        parlayEvPct > -3.0 -> AmberGold
        else -> LiveCrimson
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .navigationBarsPadding()
    ) {
        TopAppBar(
            title = {
                Column {
                    Text(
                        text = "Parleys y Combinadas",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "${suggestedTickets.size} sugeridos • ${legs.size} en tu ticket",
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
                        .testTag("parlay_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Volver"
                    )
                }
            },
            actions = {
                if (legs.isNotEmpty() && selectedTab == 1) {
                    TextButton(onClick = onClearAll) {
                        Text("Limpiar", color = LiveCrimson)
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = PitchObsidian,
                titleContentColor = MaterialTheme.colorScheme.onBackground
            )
        )

        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = CarbonSurface,
            contentColor = TurfEmerald,
            indicator = { tabPositions ->
                TabRowDefaults.SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                    color = if (selectedTab == 0) TurfEmerald else TacticalCyan
                )
            }
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                icon = {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                },
                text = {
                    Text(
                        text = "Sugeridos (${suggestedTickets.size})",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                selectedContentColor = TurfEmerald,
                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("parlay_tab_suggested")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                icon = {
                    Icon(
                        imageVector = Icons.Default.Layers,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                },
                text = {
                    Text(
                        text = "Mi Combinada (${legs.size})",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                selectedContentColor = TacticalCyan,
                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("parlay_tab_custom")
            )
        }

        if (selectedTab == 0) {
            SuggestedParlaysContent(
                tickets = suggestedTickets,
                isLoadingCandidates = isLoadingCandidates,
                candidateCount = candidateMatches.size,
                onRefreshSuggestions = { onEnsureCandidates(true) },
                onLoadIntoEvaluator = { newLegs ->
                    onReplaceLegs(newLegs)
                    selectedTab = 1
                },
                onAppendToEvaluator = { newLegs ->
                    onAppendLegs(newLegs)
                    selectedTab = 1
                },
                modifier = Modifier.weight(1f)
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
            // Summary / Diagnostic Card
            item(key = "parlay_summary_card", contentType = "parlay_summary_card") {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = CarbonSurface,
                    border = if (legs.isEmpty()) {
                        BorderStroke(1.dp, cyberPitchBorderBrush(0.55f))
                    } else {
                        BorderStroke(1.dp, evColor.copy(alpha = 0.65f))
                    }
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Layers,
                                    contentDescription = null,
                                    tint = TurfEmerald,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Resumen del Parlay",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                            if (legs.isNotEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = evColor.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = String.format(Locale.US, "%+.1f%% EV", parlayEvPct),
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = evColor,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(12.dp))

                        if (legs.isEmpty()) {
                            Text(
                                text = "Agrega 2 o más selecciones desde la lista rápida de abajo, desde cualquier partido o carga un parley listo en la pestaña 'Sugeridos'.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = { selectedTab = 0 },
                                border = BorderStroke(1.dp, TurfEmerald.copy(alpha = 0.6f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = TurfEmerald,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Explorar Parleys Sugeridos (${suggestedTickets.size})", color = TurfEmerald)
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MetricPill(
                                    label = "Cuota Total",
                                    value = String.format(Locale.US, "@%.2f", totalOdd),
                                    accent = AmberGold,
                                    modifier = Modifier.weight(1f)
                                )
                                MetricPill(
                                    label = "Prob. Real",
                                    value = "${String.format(Locale.US, "%.1f", combinedProbPct)}%",
                                    accent = TurfEmerald,
                                    modifier = Modifier.weight(1f)
                                )
                                MetricPill(
                                    label = "Cuota Justa",
                                    value = String.format(Locale.US, "@%.2f", fairCombinedOdd.coerceAtMost(999.0)),
                                    accent = TacticalCyan,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Spacer(Modifier.height(10.dp))

                            OutlinedTextField(
                                value = stakeAmountText,
                                onValueChange = { stakeAmountText = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                                label = { Text("Monto simulado de ticket") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = CarbonElevated,
                                    unfocusedContainerColor = CarbonElevated,
                                    focusedBorderColor = TurfEmerald,
                                    unfocusedBorderColor = BorderSubtle
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Spacer(Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MetricPill(
                                    label = "Retorno Potencial",
                                    value = "$${String.format(Locale.US, "%.2f", potentialPayout)}",
                                    accent = TurfEmerald,
                                    modifier = Modifier.weight(1f)
                                )
                                MetricPill(
                                    label = "Ganancia Neta",
                                    value = "$${String.format(Locale.US, "%.2f", netProfit)}",
                                    accent = AmberGold,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            weakestLeg?.let { weak ->
                                Spacer(Modifier.height(10.dp))
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = CarbonElevated,
                                    border = BorderStroke(0.75.dp, AmberGold.copy(alpha = 0.45f))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.WarningAmber,
                                            contentDescription = null,
                                            tint = AmberGold,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Pata de mayor riesgo: ${weak.homeName} vs ${weak.awayName} (${weak.market.shortLabel})",
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                color = AmberGold
                                            )
                                            Text(
                                                text = "Probabilidad estimada de ${weak.modelProbPct}%. " +
                                                    if (hasDuplicateMatch) "⚠️ Tienes más de 1 selección en el mismo partido (correlación)."
                                                    else "A mayor cantidad de patas, menor probabilidad compuesta.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Active Legs List
            if (legs.isNotEmpty()) {
                items(
                    items = legs,
                    key = { it.id },
                    contentType = { "parlay_leg_card" }
                ) { leg ->
                    ParlayLegCard(
                        leg = leg,
                        onUpdateOdd = { odd -> onUpdateLegOdd(leg.id, odd) },
                        onRemove = { onRemoveLeg(leg.id) }
                    )
                }
            }

            // Quick Match Picker to build Parlay directly inside this screen
            item(key = "parlay_quick_picker", contentType = "parlay_quick_picker") {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = CarbonSurface,
                    border = BorderStroke(1.dp, TacticalCyan.copy(alpha = 0.48f))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Agregar Selección Rápida",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Elige un partido activo/próximo y su mercado para sumarlo a tu combinada",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (candidateMatches.isEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "Carga partidos en la pestaña 'Partidos' para añadir selecciones aquí.",
                                style = MaterialTheme.typography.bodySmall,
                                color = AmberGold
                            )
                        } else {
                            Spacer(Modifier.height(10.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                candidateMatches.forEach { m ->
                                    val sel = m.id == selectedMatchIdForQuickAdd
                                    FilterChip(
                                        selected = sel,
                                        onClick = { selectedMatchIdForQuickAdd = m.id },
                                        label = {
                                            Text(
                                                text = "${m.homeTeam.abbreviation} vs ${m.awayTeam.abbreviation}",
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = TurfEmeraldContainer,
                                            selectedLabelColor = TurfEmerald,
                                            containerColor = CarbonElevated
                                        )
                                    )
                                }
                            }

                            val chosenMatch = candidateMatches.firstOrNull { it.id == selectedMatchIdForQuickAdd }
                                ?: candidateMatches.firstOrNull()
                            if (chosenMatch != null) {

                            Spacer(Modifier.height(10.dp))
                            HorizontalDivider(color = BorderSubtle.copy(alpha = 0.6f))
                            Spacer(Modifier.height(10.dp))

                            Text(
                                text = "${chosenMatch.homeTeam.shortName} vs ${chosenMatch.awayTeam.shortName} • ${chosenMatch.leagueName}",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = TacticalCyan
                            )
                            Spacer(Modifier.height(8.dp))

                            val quickChoices = listOf(
                                BettingMarketOption.HOME_WIN,
                                BettingMarketOption.DRAW,
                                BettingMarketOption.AWAY_WIN,
                                BettingMarketOption.DOUBLE_1X,
                                BettingMarketOption.DOUBLE_X2,
                                BettingMarketOption.DNB_HOME,
                                BettingMarketOption.DNB_AWAY,
                                BettingMarketOption.OVER_15,
                                BettingMarketOption.OVER_25,
                                BettingMarketOption.UNDER_25,
                                BettingMarketOption.BTTS_YES,
                                BettingMarketOption.CORNERS_OVER_85
                            )

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                quickChoices.forEach { mkt ->
                                    val prob = chosenMatch.prediction.probabilityFor(mkt)
                                    FilterChip(
                                        selected = selectedQuickMarket == mkt,
                                        onClick = { selectedQuickMarket = mkt },
                                        label = {
                                            Text(
                                                text = "${mkt.shortLabel} ($prob%)",
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = AmberGold.copy(alpha = 0.2f),
                                            selectedLabelColor = AmberGold,
                                            containerColor = CarbonElevated
                                        )
                                    )
                                }
                            }

                            Spacer(Modifier.height(12.dp))
                            val probPct = chosenMatch.prediction.probabilityFor(selectedQuickMarket).coerceIn(1, 99)
                            val defaultOdd = ((100.0 / probPct) * 1.05 * 100).roundToInt() / 100.0

                            Button(
                                onClick = { onAddLeg(chosenMatch, selectedQuickMarket, defaultOdd) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = TurfEmerald,
                                    contentColor = PitchObsidian
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("parlay_quick_add_btn")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Añadir ${selectedQuickMarket.shortLabel} (Prob. $probPct% • @${String.format(Locale.US, "%.2f", defaultOdd)})",
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            }
                        }
                    }
                }
            }

            item(key = "parlay_bottom_spacer", contentType = "bottom_spacer") { Spacer(Modifier.height(16.dp)) }
        }
        }
    }
}

@Composable
private fun ParlayLegCard(
    leg: ParlayLeg,
    onUpdateOdd: (Double) -> Unit,
    onRemove: () -> Unit
) {
    var oddText by remember(leg.id, leg.bookmakerOdd) {
        mutableStateOf(String.format(Locale.US, "%.2f", leg.bookmakerOdd))
    }
    val probColor = when {
        leg.modelProbPct >= 65 -> TurfEmerald
        leg.modelProbPct >= 45 -> AmberGold
        else -> LiveCrimson
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = CarbonSurface,
        border = BorderStroke(1.dp, cyberPitchBorderBrush(0.45f))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${leg.homeName} vs ${leg.awayName}",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${leg.leagueName} • ${leg.market.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TacticalCyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "Quitar selección",
                        tint = LiveCrimson
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { (leg.modelProbPct / 100f).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = probColor,
                trackColor = CarbonElevated
            )
            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Probabilidad Modelo: ${leg.modelProbPct}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = probColor
                    )
                }
                OutlinedTextField(
                    value = oddText,
                    onValueChange = { raw ->
                        val cleaned = raw.filter { it.isDigit() || it == '.' || it == ',' }
                        oddText = cleaned
                        cleaned.replace(',', '.').toDoubleOrNull()?.let { parsed ->
                            if (parsed in 1.01..100.0) onUpdateOdd(parsed)
                        }
                    },
                    label = { Text("Cuota") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = CarbonElevated,
                        unfocusedContainerColor = CarbonElevated,
                        focusedBorderColor = AmberGold,
                        unfocusedBorderColor = BorderSubtle
                    ),
                    modifier = Modifier.width(105.dp)
                )
            }
        }
    }
}
