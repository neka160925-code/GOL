package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SportsFootball
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ParlayLeg
import com.example.data.ParlayRiskTier
import com.example.data.SportMode
import com.example.data.SuggestedParlayLeg
import com.example.data.SuggestedParlayTicket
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

@Composable
fun SuggestedParlaysContent(
    tickets: List<SuggestedParlayTicket>,
    isLoadingCandidates: Boolean,
    candidateCount: Int,
    onRefreshSuggestions: () -> Unit,
    onLoadIntoEvaluator: (List<ParlayLeg>) -> Unit,
    onAppendToEvaluator: (List<ParlayLeg>) -> Unit,
    selectedSport: SportMode = SportMode.SOCCER,
    modifier: Modifier = Modifier
) {
    var selectedTier by remember { mutableStateOf<ParlayRiskTier?>(null) }

    val visibleTickets = remember(tickets, selectedTier) {
        if (selectedTier == null) tickets else tickets.filter { it.tier == selectedTier }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = CarbonSurface,
                border = BorderStroke(1.dp, TurfEmerald.copy(alpha = 0.4f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    TurfEmerald.copy(alpha = 0.14f),
                                    TacticalCyan.copy(alpha = 0.06f),
                                    CarbonSurface
                                )
                            )
                        )
                        .padding(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = TurfEmeraldContainer,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        tint = TurfEmerald,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Parleys Sugeridos por Modelo",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Analizando $candidateCount partidos próximos • Cuotas de referencia editables al cargar",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(
                            onClick = onRefreshSuggestions,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("refresh_suggested_parlays_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Actualizar sugerencias",
                                tint = TurfEmerald
                            )
                        }
                    }
                }
            }
        }

        // Risk tier filter chips
        item(key = "parlay_risk_filter_row", contentType = "parlay_risk_filter_row") {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item(key = "parlay_tier_all", contentType = "parlay_tier_chip") {
                    FilterChip(
                        selected = selectedTier == null,
                        onClick = { selectedTier = null },
                        label = { Text("Todos (${tickets.size})", style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = TurfEmeraldContainer,
                            selectedLabelColor = TurfEmerald,
                            containerColor = CarbonElevated
                        )
                    )
                }
                items(
                    items = ParlayRiskTier.entries,
                    key = { it.name },
                    contentType = { "parlay_tier_chip" }
                ) { tier ->
                    val count = tickets.count { it.tier == tier }
                    val accent = tierAccentColor(tier)
                    val tierLabel = when {
                        selectedSport == SportMode.AMERICAN_FOOTBALL && tier == ParlayRiskTier.MULTI_RESULT -> "Gana / +3.5"
                        selectedSport == SportMode.AMERICAN_FOOTBALL && tier == ParlayRiskTier.GOALS_CORNERS -> "Altas Puntos"
                        else -> tier.label
                    }
                    FilterChip(
                        selected = selectedTier == tier,
                        onClick = { selectedTier = if (selectedTier == tier) null else tier },
                        label = {
                            Text(
                                text = if (count > 0) "$tierLabel ($count)" else tierLabel,
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accent.copy(alpha = 0.2f),
                            selectedLabelColor = accent,
                            containerColor = CarbonElevated
                        )
                    )
                }
            }
        }

        when {
            isLoadingCandidates && tickets.isEmpty() -> {
                item(key = "parlay_loading_suggestions", contentType = "parlay_loading_suggestions") {
                    CompactAiShimmerCard(
                        message = "Buscando partidos y armando parleys sugeridos...",
                        accentColor = TurfEmerald
                    )
                }
            }

            visibleTickets.isEmpty() -> {
                item(key = "parlay_empty_suggestions", contentType = "parlay_empty_suggestions") {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = CarbonSurface,
                        border = BorderStroke(1.dp, cyberPitchBorderBrush(0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = if (selectedSport == SportMode.AMERICAN_FOOTBALL) {
                                    Icons.Default.SportsFootball
                                } else {
                                    Icons.Default.SportsSoccer
                                },
                                contentDescription = null,
                                tint = AmberGold,
                                modifier = Modifier.size(34.dp)
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = if (tickets.isEmpty()) {
                                    "Se necesitan al menos 2 partidos próximos para generar parleys."
                                } else {
                                    "No hay combinadas sugeridas en esta categoría con los partidos actuales."
                                },
                                style = MaterialTheme.typography.titleSmall,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(10.dp))
                            OutlinedButton(onClick = onRefreshSuggestions) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Buscar partidos próximos")
                            }
                        }
                    }
                }
            }

            else -> {
                items(
                    items = visibleTickets,
                    key = { it.id },
                    contentType = { "suggested_parlay_card" }
                ) { ticket ->
                    SuggestedParlayCard(
                        ticket = ticket,
                        selectedSport = selectedSport,
                        onLoadIntoEvaluator = {
                            onLoadIntoEvaluator(ticket.legs.map { it.toParlayLeg() })
                        },
                        onAppendToEvaluator = {
                            onAppendToEvaluator(ticket.legs.map { it.toParlayLeg() })
                        }
                    )
                }
            }
        }

        item(key = "suggested_bottom_spacer", contentType = "bottom_spacer") { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun SuggestedParlayCard(
    ticket: SuggestedParlayTicket,
    selectedSport: SportMode = SportMode.SOCCER,
    onLoadIntoEvaluator: () -> Unit,
    onAppendToEvaluator: () -> Unit
) {
    val accent = tierAccentColor(ticket.tier)
    val tierIcon = when (ticket.tier) {
        ParlayRiskTier.CONSERVATIVE -> Icons.Default.Security
        ParlayRiskTier.BALANCED -> Icons.Default.Bolt
        ParlayRiskTier.MULTI_RESULT -> Icons.Default.Layers
        ParlayRiskTier.GOALS_CORNERS -> if (selectedSport == SportMode.AMERICAN_FOOTBALL) {
            Icons.Default.SportsFootball
        } else {
            Icons.Default.SportsSoccer
        }
        ParlayRiskTier.HIGH_ODDS -> Icons.Default.LocalFireDepartment
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = CarbonSurface,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("suggested_parlay_card_${ticket.id}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Card Header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            listOf(accent.copy(alpha = 0.16f), CarbonSurface)
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp)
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
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = accent.copy(alpha = 0.18f),
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = tierIcon,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = ticket.title,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = accent.copy(alpha = 0.15f)
                            ) {
                                Text(
                                    text = "${ticket.tier.riskBadge} • ${ticket.legs.size} patas",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = accent,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = CarbonElevated,
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f))
                    ) {
                        Column(
                            horizontalAlignment = Alignment.End,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = String.format(Locale.US, "@%.2f", ticket.combinedOdd),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                                color = AmberGold
                            )
                            Text(
                                text = "${String.format(Locale.US, "%.1f", ticket.combinedProbPct)}% prob.",
                                style = MaterialTheme.typography.labelSmall,
                                color = accent
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = BorderSubtle.copy(alpha = 0.65f))

            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = ticket.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(Modifier.height(10.dp))

                // Legs Breakdown
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ticket.legs.forEachIndexed { idx, leg ->
                        SuggestedLegRow(index = idx + 1, leg = leg, accent = accent)
                    }
                }

                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MetricPill(
                        label = "Cuota Comb.",
                        value = String.format(Locale.US, "@%.2f", ticket.combinedOdd),
                        accent = AmberGold,
                        modifier = Modifier.weight(1f)
                    )
                    MetricPill(
                        label = "Prob. Total",
                        value = "${String.format(Locale.US, "%.1f", ticket.combinedProbPct)}%",
                        accent = accent,
                        modifier = Modifier.weight(1f)
                    )
                    MetricPill(
                        label = "Con $100",
                        value = "$${String.format(Locale.US, "%.0f", ticket.projectedPayoutFor100)}",
                        accent = TurfEmerald,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onLoadIntoEvaluator,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accent,
                            contentColor = PitchObsidian
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("load_suggested_parlay_${ticket.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Cargar al Evaluador",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    OutlinedButton(
                        onClick = onAppendToEvaluator,
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier.testTag("append_suggested_parlay_${ticket.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Sumar",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SuggestedLegRow(
    index: Int,
    leg: SuggestedParlayLeg,
    accent: Color
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = CarbonElevated.copy(alpha = 0.6f),
        border = BorderStroke(0.75.dp, BorderSubtle)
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
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = accent.copy(alpha = 0.16f),
                        modifier = Modifier.size(22.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "$index",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = accent
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "${leg.match.homeTeam.shortName} vs ${leg.match.awayTeam.shortName}",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val timeText = buildString {
                            append(leg.match.leagueName)
                            if (leg.match.localDateDisplay.isNotBlank()) {
                                append(" • ${leg.match.localDateDisplay}")
                            }
                            if (leg.match.localTimeDisplay.isNotBlank()) {
                                append(" ${leg.match.localTimeDisplay}")
                            }
                        }
                        Text(
                            text = timeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(7.dp),
                    color = accent.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = "${leg.market.shortLabel} • @${String.format(Locale.US, "%.2f", leg.estimatedOdd)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = accent,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = leg.rationale,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "${leg.probPct}%",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = accent
                )
            }

            Spacer(Modifier.height(4.dp))

            LinearProgressIndicator(
                progress = { (leg.probPct / 100f).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = accent,
                trackColor = CarbonSurface
            )
        }
    }
}

private fun tierAccentColor(tier: ParlayRiskTier): Color = when (tier) {
    ParlayRiskTier.CONSERVATIVE -> TurfEmerald
    ParlayRiskTier.BALANCED -> TacticalCyan
    ParlayRiskTier.MULTI_RESULT -> TurfEmerald
    ParlayRiskTier.GOALS_CORNERS -> AmberGold
    ParlayRiskTier.HIGH_ODDS -> LiveCrimson
}
