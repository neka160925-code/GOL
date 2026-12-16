package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.Coil
import coil.compose.AsyncImage
import coil.memory.MemoryCache
import coil.request.ImageRequest
import com.example.data.AiPlayerProjection
import com.example.data.AmericanFootballPosGroup
import com.example.data.FeaturedPlayerSummary
import com.example.data.PlayerMatchStatLine
import com.example.data.SportMode
import com.example.data.americanPosGroup
import com.example.data.resolveAmericanPosGroup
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
import com.example.viewmodel.PlayerAiUiState
import java.util.Locale

@Composable
fun PlayerAvatar(
    headshotUrl: String,
    name: String,
    jersey: String,
    accentColor: Color,
    size: Dp = 46.dp
) {
    val fallbackText = jersey.takeIf { it.isNotBlank() }?.let { "#$it" }
        ?: name.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() }
            .ifBlank { "J" }

    if (headshotUrl.isNotBlank()) {
        val context = LocalContext.current
        val cacheKey = remember(headshotUrl) { "${headshotUrl}_64" }
        val request = remember(headshotUrl, cacheKey) {
            ImageRequest.Builder(context)
                .data(headshotUrl)
                .size(64)
                .memoryCacheKey(cacheKey)
                .diskCacheKey(headshotUrl)
                .crossfade(false)
                .build()
        }
        var showFallback by remember(cacheKey) {
            val cached = Coil.imageLoader(context).memoryCache?.get(MemoryCache.Key(cacheKey)) != null
            mutableStateOf(!cached)
        }
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(CarbonHighlight)
                .border(1.dp, accentColor.copy(alpha = 0.55f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (showFallback) {
                PlayerMonogramFallback(fallbackText = fallbackText, size = size, accentColor = accentColor)
            }
            AsyncImage(
                model = request,
                contentDescription = "Foto de $name",
                modifier = Modifier.matchParentSize(),
                contentScale = ContentScale.Crop,
                onSuccess = { if (showFallback) showFallback = false },
                onError = { if (!showFallback) showFallback = true }
            )
        }
    } else {
        PlayerMonogramFallback(fallbackText = fallbackText, size = size, accentColor = accentColor)
    }
}

@Composable
private fun PlayerMonogramFallback(
    fallbackText: String,
    size: Dp,
    accentColor: Color
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(accentColor.copy(alpha = 0.16f))
            .border(1.dp, accentColor.copy(alpha = 0.5f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = fallbackText,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = accentColor,
            maxLines = 1
        )
    }
}

@Composable
fun FeaturedPlayersCarousel(
    players: List<FeaturedPlayerSummary>,
    selectedPlayerId: String?,
    onSelectPlayer: (FeaturedPlayerSummary) -> Unit,
    accentProvider: (FeaturedPlayerSummary) -> Color = { if (it.isHome) TurfEmerald else TacticalCyan },
    modifier: Modifier = Modifier
) {
    if (players.isEmpty()) return

    val safePlayers = remember(players) {
        players.distinctBy { "${it.teamId}_${it.id.ifBlank { it.name }}" }
    }
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        itemsIndexed(
            items = safePlayers,
            key = { idx, p -> "featured_${p.teamId}_${p.id.ifBlank { p.name }}_$idx" },
            contentType = { _, _ -> "featured_player" }
        ) { _, player ->
            val accent = accentProvider(player)
            val isSelected = player.id == selectedPlayerId
            FeaturedPlayerSpotlightCard(
                player = player,
                accentColor = accent,
                isSelected = isSelected,
                onClick = { onSelectPlayer(player) }
            )
        }
    }
}

@Composable
fun FeaturedPlayerSpotlightCard(
    player: FeaturedPlayerSummary,
    accentColor: Color,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val cur = player.currentMatchStats
    val isGoalkeeper = player.isGoalkeeperPosition()
    Surface(
        modifier = Modifier
            .width(220.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .testTag("featured_player_${player.id}"),
        shape = MaterialTheme.shapes.medium,
        color = if (isSelected) CarbonElevated else CarbonSurface,
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) AmberGold else accentColor.copy(alpha = 0.45f)
        )
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.verticalGradient(
                        listOf(
                            accentColor.copy(alpha = 0.12f),
                            Color.Transparent
                        )
                    )
                )
                .padding(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PlayerAvatar(
                    headshotUrl = player.headshotUrl,
                    name = player.name,
                    jersey = player.jersey,
                    accentColor = accentColor,
                    size = 44.dp
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = player.shortName,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append(player.teamName)
                            if (player.jersey.isNotBlank()) append(" • #${player.jersey}")
                            if (player.position.isNotBlank()) append(" • ${player.position}")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (player.highlightTag.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = AmberGold.copy(alpha = 0.16f),
                    border = BorderStroke(0.75.dp, AmberGold.copy(alpha = 0.55f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = null,
                            tint = AmberGold,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = player.highlightTag,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = AmberGold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            val recent5 = player.recentMatches.take(5)
            if (player.sport == SportMode.AMERICAN_FOOTBALL) {
                val posGroup = player.americanPosGroup()
                val source = if (cur != null) listOf(cur) else recent5
                val scopeCaption = if (cur != null) "Hoy" else if (recent5.isNotEmpty()) "${recent5.size}J" else "Temp."
                val denom = source.size.coerceAtLeast(1).toDouble()

                when (posGroup) {
                    AmericanFootballPosGroup.QB -> {
                        val passYds = cur?.passingYards ?: player.seasonPassingYards
                        val passTd = cur?.passingTouchdowns ?: player.seasonPassingTouchdowns
                        val cmp = cur?.completions ?: player.seasonCompletions
                        val att = cur?.passAttempts ?: player.seasonPassAttempts
                        val ints = cur?.interceptions ?: player.seasonInterceptions
                        val pct = if (att > 0) (cmp * 100.0 / att) else 0.0
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            MiniPlayerStatBox("Yds ($scopeCaption)", "$passYds", TurfEmerald, Modifier.weight(1f))
                            MiniPlayerStatBox("TD Pase", "$passTd", TacticalCyan, Modifier.weight(1f))
                            MiniPlayerStatBox("% Comp.", if (att > 0) "${String.format(Locale.US, "%.0f", pct)}%" else "-", AmberGold, Modifier.weight(1f))
                        }
                        if (recent5.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            val ypg = String.format(Locale.US, "%.1f", recent5.sumOf { it.passingYards } / recent5.size.toDouble())
                            Text(
                                text = "Últ. ${recent5.size}J: $ypg Yd/p • $passTd TD • $ints INT",
                                style = MaterialTheme.typography.labelSmall,
                                color = accentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    AmericanFootballPosGroup.SKILL_OFFENSE -> {
                        val rushYds = cur?.rushingYards ?: player.seasonRushingYards
                        val recYds = cur?.receivingYards ?: player.seasonReceivingYards
                        val recs = cur?.receptions ?: player.seasonReceptions
                        val tds = cur?.touchdowns ?: player.seasonTouchdowns
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            MiniPlayerStatBox("Terr. ($scopeCaption)", "$rushYds", TurfEmerald, Modifier.weight(1f))
                            MiniPlayerStatBox("Rec. Yd", "$recYds", TacticalCyan, Modifier.weight(1f))
                            MiniPlayerStatBox("TDs", "$tds", AmberGold, Modifier.weight(1f))
                        }
                        if (recent5.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            val totalAvg = String.format(Locale.US, "%.1f", (recent5.sumOf { it.rushingYards + it.receivingYards }) / denom)
                            Text(
                                text = "Últ. ${recent5.size}J: $totalAvg Yd/p • $recs Recep • $tds TD",
                                style = MaterialTheme.typography.labelSmall,
                                color = accentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    AmericanFootballPosGroup.DEFENSE -> {
                        val sacks = cur?.sacks ?: player.seasonSacks
                        val tackles = cur?.tackles ?: player.seasonTackles
                        val ints = cur?.interceptions ?: player.seasonInterceptions
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            MiniPlayerStatBox("Sacks", formatSacksValue(sacks), TurfEmerald, Modifier.weight(1f))
                            MiniPlayerStatBox("Tacleadas", "$tackles", TacticalCyan, Modifier.weight(1f))
                            MiniPlayerStatBox("INT", "$ints", AmberGold, Modifier.weight(1f))
                        }
                        if (recent5.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            val tpg = String.format(Locale.US, "%.1f", recent5.sumOf { it.tackles } / recent5.size.toDouble())
                            Text(
                                text = "Últ. ${recent5.size}J: $tpg Tck/p • ${formatSacksValue(sacks)} Sck • $ints INT",
                                style = MaterialTheme.typography.labelSmall,
                                color = accentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    AmericanFootballPosGroup.SPECIAL_OTHER -> {
                        val tackles = cur?.tackles ?: player.seasonTackles
                        val tds = cur?.touchdowns ?: player.seasonTouchdowns
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            MiniPlayerStatBox("Juegos", "${recent5.size}", TurfEmerald, Modifier.weight(1f))
                            MiniPlayerStatBox("TDs", "$tds", TacticalCyan, Modifier.weight(1f))
                            MiniPlayerStatBox("Tacleadas", "$tackles", AmberGold, Modifier.weight(1f))
                        }
                    }
                }
            } else {
                val mainGoals = cur?.goals ?: player.seasonGoals
                val mainAssists = cur?.assists ?: player.seasonAssists
                val thirdLabel: String
                val thirdVal: Int
                if (isGoalkeeper) {
                    thirdLabel = "Ataj."
                    thirdVal = cur?.saves ?: player.seasonSaves
                } else {
                    thirdLabel = "Arco"
                    thirdVal = cur?.shotsOnTarget ?: player.seasonShotsOnTarget
                }
                val scopeCaption = if (cur != null) "Hoy" else "Temp."

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MiniPlayerStatBox(
                        label = if (isGoalkeeper) "Ataj. ($scopeCaption)" else "Goles ($scopeCaption)",
                        value = if (isGoalkeeper) "$thirdVal" else "$mainGoals",
                        accent = TurfEmerald,
                        modifier = Modifier.weight(1f)
                    )
                    MiniPlayerStatBox(
                        label = "Asist.",
                        value = "$mainAssists",
                        accent = TacticalCyan,
                        modifier = Modifier.weight(1f)
                    )
                    MiniPlayerStatBox(
                        label = if (isGoalkeeper) "G. Rec." else thirdLabel,
                        value = if (isGoalkeeper) "${cur?.goalsConceded ?: 0}" else "$thirdVal",
                        accent = AmberGold,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (recent5.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    val summaryLine = if (isGoalkeeper) {
                        val savesAvg = recent5.sumOf { it.saves }.toDouble() / recent5.size
                        val cs = recent5.count { it.isCleanSheet }
                        "Últ. ${recent5.size} PJ: ${String.format(Locale.US, "%.1f", savesAvg)} ataj/p • $cs P. a 0"
                    } else {
                        val recGoals = recent5.sumOf { it.goals }
                        val recAssists = recent5.sumOf { it.assists }
                        val recOnTarget = recent5.sumOf { it.shotsOnTarget }
                        "Últ. ${recent5.size} PJ: $recGoals G • $recAssists A • $recOnTarget al arco"
                    }
                    Text(
                        text = summaryLine,
                        style = MaterialTheme.typography.labelSmall,
                        color = accentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private fun formatSacksValue(sacks: Double): String =
    if (sacks % 1.0 == 0.0) "${sacks.toInt()}" else String.format(Locale.US, "%.1f", sacks)

private fun FeaturedPlayerSummary.isGoalkeeperPosition(): Boolean =
    position.trim().uppercase() in setOf("POR", "GK", "G", "ARQ", "PT")

private data class NeonStreakTag(
    val label: String,
    val color: Color
)

private fun computeNeonStreakTags(player: FeaturedPlayerSummary): List<NeonStreakTag> {
    val recent5 = player.recentMatches.take(5)
    val isGoalkeeper = player.isGoalkeeperPosition()
    val tags = mutableListOf<NeonStreakTag>()

    if (player.sport == SportMode.AMERICAN_FOOTBALL) {
        when (player.americanPosGroup()) {
            AmericanFootballPosGroup.QB -> {
                val passYds = recent5.sumOf { it.passingYards }
                val passTd = recent5.sumOf { it.passingTouchdowns }
                val cmp = recent5.sumOf { it.completions }
                val att = recent5.sumOf { it.passAttempts }
                val pct = if (att > 0) (cmp * 100.0 / att) else 0.0
                if (passTd >= 6) tags += NeonStreakTag("🔥 $passTd TD Pase", TurfEmerald)
                else if (passTd >= 1) tags += NeonStreakTag("🏈 $passTd TD Pase", TurfEmerald)
                if (passYds >= 700) tags += NeonStreakTag("🚀 $passYds Yds Pase", TacticalCyan)
                if (att >= 20 && pct >= 64.0) tags += NeonStreakTag("🎯 ${String.format(Locale.US, "%.1f", pct)}% Comp.", AmberGold)
            }
            AmericanFootballPosGroup.SKILL_OFFENSE -> {
                val rushYds = recent5.sumOf { it.rushingYards }
                val recYds = recent5.sumOf { it.receivingYards }
                val recs = recent5.sumOf { it.receptions }
                val tds = recent5.sumOf { it.touchdowns }
                if (tds >= 3) tags += NeonStreakTag("🔥 Racha TD ($tds)", TurfEmerald)
                else if (tds >= 1) tags += NeonStreakTag("🏈 $tds TD reciente", TurfEmerald)
                if (rushYds >= 200) tags += NeonStreakTag("⚡ $rushYds Yds Terr.", TacticalCyan)
                if (recYds >= 200) tags += NeonStreakTag("🎯 $recYds Yds Rec.", TacticalCyan)
                if (recs >= 15) tags += NeonStreakTag("🙌 $recs Recep.", AmberGold)
            }
            AmericanFootballPosGroup.DEFENSE -> {
                val sacks = recent5.sumOf { it.sacks }
                val tackles = recent5.sumOf { it.tackles }
                val ints = recent5.sumOf { it.interceptions }
                if (sacks >= 2.0) tags += NeonStreakTag("💥 ${formatSacksValue(sacks)} Sacks", TurfEmerald)
                if (tackles >= 20) tags += NeonStreakTag("🛡️ $tackles Tacleadas", TacticalCyan)
                if (ints >= 1) tags += NeonStreakTag("🦅 $ints INT", AmberGold)
            }
            AmericanFootballPosGroup.SPECIAL_OTHER -> {
                if (recent5.isNotEmpty()) tags += NeonStreakTag("🏈 ${recent5.size} Juegos", TacticalCyan)
            }
        }
    } else if (isGoalkeeper) {
        val cleanSheets = recent5.count { it.isCleanSheet }
        val totalSaves = recent5.sumOf { it.saves }
        val avgSaves = if (recent5.isNotEmpty()) totalSaves.toDouble() / recent5.size else 0.0
        if (cleanSheets >= 2) {
            tags += NeonStreakTag("🧤 $cleanSheets Porterías a 0", TurfEmerald)
        } else if (cleanSheets == 1) {
            tags += NeonStreakTag("🧤 Portería a 0 reciente", TurfEmerald)
        }
        if (avgSaves >= 3.0) {
            tags += NeonStreakTag("🛡️ Muro (${String.format(Locale.US, "%.1f", avgSaves)} ataj/p)", TacticalCyan)
        } else if (totalSaves > 0) {
            tags += NeonStreakTag("🧤 $totalSaves atajadas (${recent5.size}J)", TacticalCyan)
        }
        if (recent5.count { it.starter } >= 4) {
            tags += NeonStreakTag("✓ Titular Fijo", AmberGold)
        }
    } else {
        val goals = recent5.sumOf { it.goals }
        val assists = recent5.sumOf { it.assists }
        val shots = recent5.sumOf { it.shots }
        val shotsOnTarget = recent5.sumOf { it.shotsOnTarget }
        val goalGames = recent5.count { it.goals > 0 }
        val onTargetGames = recent5.count { it.shotsOnTarget > 0 }

        if (goals >= 3 || goalGames >= 2) {
            tags += NeonStreakTag("🔥 Racha Goleadora ($goals G)", TurfEmerald)
        } else if (goals >= 1) {
            tags += NeonStreakTag("⚽ $goals Gol (Últ. ${recent5.size}J)", TurfEmerald)
        }
        if (assists >= 2) {
            tags += NeonStreakTag("🎯 Asistidor ($assists A)", TacticalCyan)
        } else if (assists == 1) {
            tags += NeonStreakTag("🎯 1 Asistencia rec.", TacticalCyan)
        }
        if (shotsOnTarget >= 5 || onTargetGames >= 3) {
            tags += NeonStreakTag("🚀 Mira Calibrada ($shotsOnTarget al arco)", TacticalCyan)
        }
        if (shots >= 10) {
            tags += NeonStreakTag("⚡ Alto Volumen ($shots tiros)", AmberGold)
        }
        if (tags.isEmpty() && recent5.count { it.starter } >= 3) {
            tags += NeonStreakTag("✓ Titular Habitual", TacticalCyan)
        }
    }

    if (tags.isEmpty() && player.highlightTag.isNotBlank()) {
        tags += NeonStreakTag("⚡ ${player.highlightTag}", AmberGold)
    }

    return tags.distinctBy { it.label }.take(3)
}

@Composable
private fun MiniPlayerStatBox(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = CarbonElevated,
        border = BorderStroke(0.5.dp, BorderSubtle)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = accent,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlayerDetailStatCard(
    player: FeaturedPlayerSummary,
    accentColor: Color,
    showCurrentMatchStats: Boolean,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    playerAiState: PlayerAiUiState? = null,
    onAnalyzeWithAi: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val isGoalkeeper = player.isGoalkeeperPosition()
    val recent5 = player.recentMatches.take(5)
    val streakTags = computeNeonStreakTags(player)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onToggleExpand()
            }
            .testTag("player_card_${player.id}"),
        shape = MaterialTheme.shapes.medium,
        color = CarbonSurface,
        border = BorderStroke(
            width = 1.dp,
            color = if (isExpanded) accentColor.copy(alpha = 0.85f) else accentColor.copy(alpha = 0.42f)
        )
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.verticalGradient(
                        listOf(
                            accentColor.copy(alpha = 0.08f),
                            Color.Transparent
                        )
                    )
                )
                .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PlayerAvatar(
                    headshotUrl = player.headshotUrl,
                    name = player.name,
                    jersey = player.jersey,
                    accentColor = accentColor,
                    size = 46.dp
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = player.name,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (player.highlightTag.isNotBlank()) {
                            Spacer(Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = AmberGold.copy(alpha = 0.16f),
                                border = BorderStroke(0.5.dp, AmberGold.copy(alpha = 0.45f))
                            ) {
                                Text(
                                    text = player.highlightTag,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = AmberGold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = buildString {
                            append(player.teamName)
                            if (player.jersey.isNotBlank()) append(" • #${player.jersey}")
                            if (player.position.isNotBlank()) append(" • ${player.position}")
                            if (player.age > 0) append(" • ${player.age} años")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (isExpanded) "Ocultar historial" else "Ver últimos partidos",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Special role & availability badges (Penales, Córners, Riesgo Susp., Duda Física)
            val hasSpecialBadges = player.penaltyTakerBadge || player.cornerTakerBadge ||
                player.suspensionRiskBadge || player.fitnessDoubtLabel.isNotBlank()
            if (hasSpecialBadges) {
                Spacer(Modifier.height(9.dp))
                PlayerSpecialBadgesRow(player = player)
            }

            // Neon streak badges
            if (streakTags.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    streakTags.forEach { tag ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = PitchObsidian,
                            border = BorderStroke(1.dp, tag.color.copy(alpha = 0.78f))
                        ) {
                            Text(
                                text = tag.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = tag.color,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // Visual Dashboard: Mini-bars (last 5 ratings) + Mini-pitch Heatmap (pitch for Soccer, full-width bars for NFL)
            Spacer(Modifier.height(10.dp))
            if (player.sport == SportMode.AMERICAN_FOOTBALL) {
                PlayerRecentRatingBars(
                    recentMatches = recent5,
                    accentColor = accentColor,
                    playerPosition = player.position,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PlayerRecentRatingBars(
                        recentMatches = recent5,
                        accentColor = accentColor,
                        playerPosition = player.position,
                        modifier = Modifier.weight(1.22f)
                    )
                    PlayerMiniHeatmapPitch(
                        player = player,
                        accentColor = accentColor,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Recent 5 games performance panel (always visible on player card)
            Spacer(Modifier.height(10.dp))
            RecentFiveGamesPanel(
                player = player,
                recent5 = recent5,
                isGoalkeeper = isGoalkeeper
            )

            // Current match stats strip (if LIVE or POST match)
            val cur = player.currentMatchStats
            if (showCurrentMatchStats && cur != null) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = accentColor.copy(alpha = 0.08f),
                    border = BorderStroke(0.75.dp, accentColor.copy(alpha = 0.35f))
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "En este partido",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = accentColor
                            )
                            Text(
                                text = when {
                                    cur.starter -> "Titular"
                                    cur.subbedIn -> "Ingresó de cambio"
                                    else -> "Convocado"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        MatchStatChipsRow(line = cur, playerPosition = player.position)
                    }
                }
            }

            // Season / Averages statistics strip
            Spacer(Modifier.height(10.dp))
            if (player.sport == SportMode.AMERICAN_FOOTBALL) {
                AmericanPlayerAveragesStrip(
                    player = player,
                    recent5 = recent5
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MiniPlayerStatBox(
                        label = "Temp. PJ",
                        value = "${player.seasonAppearances}",
                        accent = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    MiniPlayerStatBox(
                        label = "Goles",
                        value = "${player.seasonGoals}",
                        accent = TurfEmerald,
                        modifier = Modifier.weight(1f)
                    )
                    MiniPlayerStatBox(
                        label = "Asist.",
                        value = "${player.seasonAssists}",
                        accent = TacticalCyan,
                        modifier = Modifier.weight(1f)
                    )
                    MiniPlayerStatBox(
                        label = if (isGoalkeeper) "Ataj." else "Al Arco",
                        value = if (isGoalkeeper) "${player.seasonSaves}" else "${player.seasonShotsOnTarget}/${player.seasonShots}",
                        accent = AmberGold,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Advanced metrics strip (xG vs Goles, Min/Part., Faltas, Ataj. Área % for GK)
            if (player.sport != SportMode.AMERICAN_FOOTBALL) {
                Spacer(Modifier.height(8.dp))
                PlayerAdvancedStatsStrip(
                    player = player,
                    recent5 = recent5,
                    isGoalkeeper = isGoalkeeper
                )
            }

            // Individual AI Projection action & result
            if (onAnalyzeWithAi != null) {
                Spacer(Modifier.height(10.dp))
                PlayerAiProjectionSection(
                    playerId = player.id,
                    aiState = playerAiState ?: PlayerAiUiState.Idle,
                    onAnalyzeClick = onAnalyzeWithAi
                )
            }

            if (!isExpanded && recent5.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Toca la tarjeta para ver el detalle partido a partido (${recent5.size} últimos juegos)",
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor
                )
            }

            // Expandable previous matches match-by-match performance
            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    HorizontalDivider(color = BorderSubtle)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Historial reciente (últimos ${recent5.size.coerceAtLeast(1)} juegos)",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = accentColor
                    )
                    Spacer(Modifier.height(6.dp))

                    if (recent5.isEmpty()) {
                        Text(
                            text = "Sin registros individuales recientes para este jugador en los últimos 5 partidos.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            recent5.forEach { prev ->
                                PlayerPreviousMatchRow(
                                    line = prev,
                                    playerPosition = player.position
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
private fun AmericanPlayerAveragesStrip(
    player: FeaturedPlayerSummary,
    recent5: List<PlayerMatchStatLine>
) {
    val hasGames = recent5.isNotEmpty()
    val denom = recent5.size.coerceAtLeast(1).toDouble()
    fun avg1(total: Double): String = if (hasGames) String.format(Locale.US, "%.1f", total / denom) else "-"

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = if (hasGames) "Promedios por juego (últ. ${recent5.size} partidos)" else "Promedios por juego",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        when (player.americanPosGroup()) {
            AmericanFootballPosGroup.QB -> {
                val passYds = recent5.sumOf { it.passingYards }
                val passTd = recent5.sumOf { it.passingTouchdowns }
                val ints = recent5.sumOf { it.interceptions }
                val cmp = recent5.sumOf { it.completions }
                val att = recent5.sumOf { it.passAttempts }
                val pct = if (att > 0) String.format(Locale.US, "%.1f%%", cmp * 100.0 / att) else "-"
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MiniPlayerStatBox("Yds/Juego", avg1(passYds.toDouble()), TurfEmerald, Modifier.weight(1f))
                    MiniPlayerStatBox("TD/Juego", avg1(passTd.toDouble()), TacticalCyan, Modifier.weight(1f))
                    MiniPlayerStatBox("INT/Juego", avg1(ints.toDouble()), AmberGold, Modifier.weight(1f))
                    MiniPlayerStatBox("% Comp.", pct, MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
                }
            }

            AmericanFootballPosGroup.SKILL_OFFENSE -> {
                val rushYds = recent5.sumOf { it.rushingYards }
                val recYds = recent5.sumOf { it.receivingYards }
                val recs = recent5.sumOf { it.receptions }
                val tds = recent5.sumOf { it.touchdowns }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MiniPlayerStatBox("Terr./J", avg1(rushYds.toDouble()), TurfEmerald, Modifier.weight(1f))
                    MiniPlayerStatBox("Rec. Yd/J", avg1(recYds.toDouble()), TacticalCyan, Modifier.weight(1f))
                    MiniPlayerStatBox("Recep./J", avg1(recs.toDouble()), AmberGold, Modifier.weight(1f))
                    MiniPlayerStatBox("TD/J", avg1(tds.toDouble()), MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
                }
            }

            AmericanFootballPosGroup.DEFENSE -> {
                val sacks = recent5.sumOf { it.sacks }
                val tackles = recent5.sumOf { it.tackles }
                val ints = recent5.sumOf { it.interceptions }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MiniPlayerStatBox("Juegos", if (hasGames) "${recent5.size}" else "-", MaterialTheme.colorScheme.onSurface, Modifier.weight(0.8f))
                    MiniPlayerStatBox("Sacks/J", avg1(sacks), TurfEmerald, Modifier.weight(1f))
                    MiniPlayerStatBox("Tacl./J", avg1(tackles.toDouble()), TacticalCyan, Modifier.weight(1f))
                    MiniPlayerStatBox("INT/J", avg1(ints.toDouble()), AmberGold, Modifier.weight(1f))
                }
            }

            AmericanFootballPosGroup.SPECIAL_OTHER -> {
                val tackles = recent5.sumOf { it.tackles }
                val tds = recent5.sumOf { it.touchdowns }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MiniPlayerStatBox("Juegos", if (hasGames) "${recent5.size}" else "-", MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
                    MiniPlayerStatBox("Tacl./J", avg1(tackles.toDouble()), TacticalCyan, Modifier.weight(1f))
                    MiniPlayerStatBox("TD/J", avg1(tds.toDouble()), TurfEmerald, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun RecentFiveGamesPanel(
    player: FeaturedPlayerSummary,
    recent5: List<PlayerMatchStatLine>,
    isGoalkeeper: Boolean
) {
    val countLabel = if (recent5.isNotEmpty()) "Últ. ${recent5.size} juegos" else "Últ. 5 juegos"
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = PitchObsidian,
        border = BorderStroke(1.dp, cyberPitchBorderBrush(0.45f))
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (player.sport == SportMode.AMERICAN_FOOTBALL) {
                        "Acumulado ($countLabel)"
                    } else {
                        "Rendimiento Reciente ($countLabel)"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = TurfEmerald
                )
                Text(
                    text = when {
                        player.sport == SportMode.AMERICAN_FOOTBALL -> player.americanPosGroup().label
                        isGoalkeeper -> "Arquero"
                        else -> "Campo"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = TacticalCyan
                )
            }
            Spacer(Modifier.height(8.dp))
            if (player.sport == SportMode.AMERICAN_FOOTBALL) {
                val hasGames = recent5.isNotEmpty()
                when (player.americanPosGroup()) {
                    AmericanFootballPosGroup.QB -> {
                        val passYds = recent5.sumOf { it.passingYards }
                        val passTd = recent5.sumOf { it.passingTouchdowns }
                        val ints = recent5.sumOf { it.interceptions }
                        val cmp = recent5.sumOf { it.completions }
                        val att = recent5.sumOf { it.passAttempts }
                        val pctText = if (att > 0) "${String.format(Locale.US, "%.1f", cmp * 100.0 / att)}%" else "-"
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            MiniPlayerStatBox("Yds Pase", if (hasGames) "$passYds" else "-", TurfEmerald, Modifier.weight(1f))
                            MiniPlayerStatBox("TD Pase", if (hasGames) "$passTd" else "-", TacticalCyan, Modifier.weight(1f))
                            MiniPlayerStatBox("INT", if (hasGames) "$ints" else "-", AmberGold, Modifier.weight(1f))
                            MiniPlayerStatBox("% Comp.", pctText, MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
                        }
                    }

                    AmericanFootballPosGroup.SKILL_OFFENSE -> {
                        val rushYds = recent5.sumOf { it.rushingYards }
                        val recYds = recent5.sumOf { it.receivingYards }
                        val recs = recent5.sumOf { it.receptions }
                        val tds = recent5.sumOf { it.touchdowns }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            MiniPlayerStatBox("Yds Terr.", if (hasGames) "$rushYds" else "-", TurfEmerald, Modifier.weight(1f))
                            MiniPlayerStatBox("Yds Rec.", if (hasGames) "$recYds" else "-", TacticalCyan, Modifier.weight(1f))
                            MiniPlayerStatBox("Recep.", if (hasGames) "$recs" else "-", AmberGold, Modifier.weight(1f))
                            MiniPlayerStatBox("TDs", if (hasGames) "$tds" else "-", MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
                        }
                    }

                    AmericanFootballPosGroup.DEFENSE -> {
                        val sacks = recent5.sumOf { it.sacks }
                        val tackles = recent5.sumOf { it.tackles }
                        val ints = recent5.sumOf { it.interceptions }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            MiniPlayerStatBox("Sacks", if (hasGames) formatSacksValue(sacks) else "-", TurfEmerald, Modifier.weight(1f))
                            MiniPlayerStatBox("Tacleadas", if (hasGames) "$tackles" else "-", TacticalCyan, Modifier.weight(1f))
                            MiniPlayerStatBox("INT", if (hasGames) "$ints" else "-", AmberGold, Modifier.weight(1f))
                        }
                    }

                    AmericanFootballPosGroup.SPECIAL_OTHER -> {
                        val tackles = recent5.sumOf { it.tackles }
                        val tds = recent5.sumOf { it.touchdowns }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            MiniPlayerStatBox("TDs", if (hasGames) "$tds" else "-", TurfEmerald, Modifier.weight(1f))
                            MiniPlayerStatBox("Tacleadas", if (hasGames) "$tackles" else "-", TacticalCyan, Modifier.weight(1f))
                        }
                    }
                }
            } else if (isGoalkeeper) {
                val totalSaves = recent5.sumOf { it.saves }
                val savesPerGame = if (recent5.isNotEmpty()) totalSaves.toDouble() / recent5.size else 0.0
                val cleanSheets = recent5.count { it.isCleanSheet }
                val totalConceded = recent5.sumOf { it.goalsConceded }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MiniPlayerStatBox(
                        label = "Ataj./Part.",
                        value = if (recent5.isNotEmpty()) String.format(Locale.US, "%.1f", savesPerGame) else "-",
                        accent = TacticalCyan,
                        modifier = Modifier.weight(1f)
                    )
                    MiniPlayerStatBox(
                        label = "Porterías 0",
                        value = if (recent5.isNotEmpty()) "$cleanSheets" else "-",
                        accent = TurfEmerald,
                        modifier = Modifier.weight(1f)
                    )
                    MiniPlayerStatBox(
                        label = "Atajadas",
                        value = if (recent5.isNotEmpty()) "$totalSaves" else "-",
                        accent = AmberGold,
                        modifier = Modifier.weight(1f)
                    )
                    MiniPlayerStatBox(
                        label = "G. Recib.",
                        value = if (recent5.isNotEmpty()) "$totalConceded" else "-",
                        accent = if (totalConceded == 0 && recent5.isNotEmpty()) TurfEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                val totalShots = recent5.sumOf { it.shots }
                val totalOnTarget = recent5.sumOf { it.shotsOnTarget }
                val totalGoals = recent5.sumOf { it.goals }
                val totalAssists = recent5.sumOf { it.assists }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MiniPlayerStatBox(
                        label = "Tiros Tot.",
                        value = if (recent5.isNotEmpty()) "$totalShots" else "-",
                        accent = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    MiniPlayerStatBox(
                        label = "Al Arco",
                        value = if (recent5.isNotEmpty()) "$totalOnTarget" else "-",
                        accent = AmberGold,
                        modifier = Modifier.weight(1f)
                    )
                    MiniPlayerStatBox(
                        label = "Goles",
                        value = if (recent5.isNotEmpty()) "$totalGoals" else "-",
                        accent = TurfEmerald,
                        modifier = Modifier.weight(1f)
                    )
                    MiniPlayerStatBox(
                        label = "Asist.",
                        value = if (recent5.isNotEmpty()) "$totalAssists" else "-",
                        accent = TacticalCyan,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            if (recent5.isEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (player.sport == SportMode.AMERICAN_FOOTBALL) {
                        "Sin estadísticas registradas en los últimos 5 juegos."
                    } else {
                        "Sin minutos registrados en los últimos 5 juegos."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PlayerAiProjectionSection(
    playerId: String,
    aiState: PlayerAiUiState,
    onAnalyzeClick: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    when (aiState) {
        is PlayerAiUiState.Idle -> {
            OutlinedButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onAnalyzeClick()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("player_ai_btn_$playerId"),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, cyberPitchBorderBrush(0.75f)),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = PitchObsidian,
                    contentColor = TurfEmerald
                )
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = "Proyección individual con IA",
                    tint = TurfEmerald,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Proyección Individual con IA",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = TurfEmerald
                )
            }
        }

        is PlayerAiUiState.Loading -> {
            CompactAiShimmerCard(
                message = "Calculando proyección individual con IA...",
                accentColor = TurfEmerald
            )
        }

        is PlayerAiUiState.Error -> {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = LiveCrimsonContainer,
                border = BorderStroke(1.dp, LiveCrimson.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = aiState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = LiveCrimson
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onAnalyzeClick()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("player_ai_retry_$playerId"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = LiveCrimson,
                            contentColor = PitchObsidian
                        )
                    ) {
                        Text(
                            text = "Reintentar Proyección con IA",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }
        }

        is PlayerAiUiState.Success -> {
            PlayerAiProjectionResultCard(
                playerId = playerId,
                projection = aiState.projection,
                onRecalculate = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onAnalyzeClick()
                }
            )
        }
    }
}

@Composable
private fun PlayerAiProjectionResultCard(
    playerId: String,
    projection: AiPlayerProjection,
    onRecalculate: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("player_ai_result_$playerId"),
        shape = RoundedCornerShape(12.dp),
        color = PitchObsidian,
        border = BorderStroke(1.dp, cyberPitchBorderBrush(0.75f))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = TurfEmerald,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Proyección Individual IA",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = TurfEmerald
                    )
                    Spacer(Modifier.width(6.dp))
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = TacticalCyanContainer,
                        border = BorderStroke(0.5.dp, TacticalCyan.copy(alpha = 0.55f))
                    ) {
                        Text(
                            text = projection.confidenceLevel,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = TacticalCyan,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
                OutlinedButton(
                    onClick = onRecalculate,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(0.75.dp, BorderSubtle),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Recalcular proyección",
                        modifier = Modifier.size(14.dp),
                        tint = TacticalCyan
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Recalcular",
                        style = MaterialTheme.typography.labelSmall,
                        color = TacticalCyan
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            Text(
                text = projection.headline,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    color = TacticalCyanContainer.copy(alpha = 0.7f),
                    border = BorderStroke(0.75.dp, TacticalCyan.copy(alpha = 0.45f))
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Text(
                            text = "Línea Proyectada",
                            style = MaterialTheme.typography.labelSmall,
                            color = TacticalCyan
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = projection.projectedStatLine,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    color = TurfEmeraldContainer.copy(alpha = 0.7f),
                    border = BorderStroke(0.75.dp, TurfEmerald.copy(alpha = 0.45f))
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Text(
                            text = "Prop Sugerida",
                            style = MaterialTheme.typography.labelSmall,
                            color = TurfEmerald
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = projection.propSuggestion,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (projection.analysisSummary.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = projection.analysisSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (projection.keySignals.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                projection.keySignals.forEach { signal ->
                    Row(
                        modifier = Modifier.padding(vertical = 2.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                            color = TurfEmerald,
                            modifier = Modifier.padding(end = 6.dp)
                        )
                        Text(
                            text = signal,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (projection.riskNote.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = AmberGoldContainer.copy(alpha = 0.55f),
                    border = BorderStroke(0.5.dp, AmberGold.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.WarningAmber,
                            contentDescription = null,
                            tint = AmberGold,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = projection.riskNote,
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberGold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerPreviousMatchRow(
    line: PlayerMatchStatLine,
    playerPosition: String = ""
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = CarbonElevated,
        border = BorderStroke(0.75.dp, BorderSubtle)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${if (line.isHomeMatch) "vs" else "@"} ${line.opponentName}",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (line.dateDisplay.isNotBlank()) {
                        Text(
                            text = line.dateDisplay,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = CarbonSurface
                    ) {
                        Text(
                            text = line.matchScoreDisplay.ifBlank { "-" },
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = TurfEmerald,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when {
                        line.sport == SportMode.AMERICAN_FOOTBALL -> "Actividad Oficial"
                        line.starter -> "Titular"
                        line.subbedIn -> "Suplente (Ingresó)"
                        else -> "Participó"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (line.starter) TacticalCyan else MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (line.yellowCards > 0 || line.redCards > 0) {
                    Text(
                        text = buildString {
                            if (line.yellowCards > 0) append("${line.yellowCards} Amarilla ")
                            if (line.redCards > 0) append("${line.redCards} Roja")
                        }.trim(),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (line.redCards > 0) LiveCrimson else AmberGold
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            MatchStatChipsRow(line = line, playerPosition = playerPosition)
        }
    }
}

@Composable
private fun MatchStatChipsRow(
    line: PlayerMatchStatLine,
    playerPosition: String = ""
) {
    if (line.sport == SportMode.AMERICAN_FOOTBALL) {
        when (resolveAmericanPosGroup(playerPosition, line)) {
            AmericanFootballPosGroup.QB -> {
                val pctTxt = if (line.passAttempts > 0) "${String.format(Locale.US, "%.0f", line.completionPct)}%" else "-"
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StatTagPill(
                        text = "Pase: ${line.passingYards} yd",
                        accent = if (line.passingYards >= 200) TurfEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                        highlighted = line.passingYards >= 200,
                        modifier = Modifier.weight(1.1f)
                    )
                    StatTagPill(
                        text = "TD: ${line.passingTouchdowns}",
                        accent = if (line.passingTouchdowns > 0) TacticalCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                        highlighted = line.passingTouchdowns > 0,
                        modifier = Modifier.weight(0.7f)
                    )
                    StatTagPill(
                        text = "INT: ${line.interceptions}",
                        accent = if (line.interceptions > 0) LiveCrimson else MaterialTheme.colorScheme.onSurfaceVariant,
                        highlighted = false,
                        modifier = Modifier.weight(0.75f)
                    )
                    StatTagPill(
                        text = "Comp: $pctTxt",
                        accent = if (line.completionPct >= 62.0) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant,
                        highlighted = line.completionPct >= 65.0,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            AmericanFootballPosGroup.SKILL_OFFENSE -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StatTagPill(
                        text = "Terr: ${line.rushingYards}",
                        accent = if (line.rushingYards >= 50) TurfEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                        highlighted = line.rushingYards >= 50,
                        modifier = Modifier.weight(1f)
                    )
                    StatTagPill(
                        text = "Rec: ${line.receivingYards}",
                        accent = if (line.receivingYards >= 50) TacticalCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                        highlighted = line.receivingYards >= 50,
                        modifier = Modifier.weight(1f)
                    )
                    StatTagPill(
                        text = "Recep: ${line.receptions}",
                        accent = if (line.receptions >= 4) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant,
                        highlighted = line.receptions >= 4,
                        modifier = Modifier.weight(1f)
                    )
                    StatTagPill(
                        text = "TD: ${line.touchdowns}",
                        accent = if (line.touchdowns > 0) TurfEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                        highlighted = line.touchdowns > 0,
                        modifier = Modifier.weight(0.8f)
                    )
                }
            }

            AmericanFootballPosGroup.DEFENSE -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StatTagPill(
                        text = "Sacks: ${formatSacksValue(line.sacks)}",
                        accent = if (line.sacks > 0.0) TurfEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                        highlighted = line.sacks > 0.0,
                        modifier = Modifier.weight(1f)
                    )
                    StatTagPill(
                        text = "Tacl: ${line.tackles}",
                        accent = if (line.tackles >= 5) TacticalCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                        highlighted = line.tackles >= 5,
                        modifier = Modifier.weight(1f)
                    )
                    StatTagPill(
                        text = "INT: ${line.interceptions}",
                        accent = if (line.interceptions > 0) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant,
                        highlighted = line.interceptions > 0,
                        modifier = Modifier.weight(0.9f)
                    )
                }
            }

            AmericanFootballPosGroup.SPECIAL_OTHER -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StatTagPill("Tacl: ${line.tackles}", MaterialTheme.colorScheme.onSurfaceVariant, false, Modifier.weight(1f))
                    StatTagPill("TD: ${line.touchdowns}", if (line.touchdowns > 0) TurfEmerald else MaterialTheme.colorScheme.onSurfaceVariant, line.touchdowns > 0, Modifier.weight(1f))
                }
            }
        }
        return
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        StatTagPill(
            text = "Goles: ${line.goals}",
            accent = if (line.goals > 0) TurfEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
            highlighted = line.goals > 0,
            modifier = Modifier.weight(1f)
        )
        StatTagPill(
            text = "Asist: ${line.assists}",
            accent = if (line.assists > 0) TacticalCyan else MaterialTheme.colorScheme.onSurfaceVariant,
            highlighted = line.assists > 0,
            modifier = Modifier.weight(1f)
        )
        val shotText = if (line.saves > 0 && line.shots == 0) {
            "Ataj: ${line.saves}"
        } else {
            "Tir: ${line.shotsOnTarget}/${line.shots}"
        }
        StatTagPill(
            text = shotText,
            accent = if (line.shotsOnTarget > 0 || line.saves > 0) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant,
            highlighted = line.shotsOnTarget > 0 || line.saves >= 3,
            modifier = Modifier.weight(1f)
        )
        val extraText = if (line.totalPasses > 0) {
            "Pas: ${line.accuratePasses}/${line.totalPasses}"
        } else {
            "Falt: ${line.foulsCommitted}"
        }
        StatTagPill(
            text = extraText,
            accent = MaterialTheme.colorScheme.onSurfaceVariant,
            highlighted = false,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun StatTagPill(
    text: String,
    accent: Color,
    highlighted: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(7.dp),
        color = if (highlighted) accent.copy(alpha = 0.16f) else CarbonSurface,
        border = BorderStroke(0.5.dp, if (highlighted) accent.copy(alpha = 0.5f) else BorderSubtle)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Medium
            ),
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlayerSpecialBadgesRow(
    player: FeaturedPlayerSummary,
    modifier: Modifier = Modifier
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (player.penaltyTakerBadge) {
            SpecialRoleBadgePill(
                icon = Icons.Default.SportsSoccer,
                label = "Cobrador Penales",
                color = TurfEmerald
            )
        }
        if (player.cornerTakerBadge) {
            SpecialRoleBadgePill(
                icon = Icons.Default.Flag,
                label = "Tiros de Esquina",
                color = TacticalCyan
            )
        }
        if (player.suspensionRiskBadge) {
            SpecialRoleBadgePill(
                icon = Icons.Default.WarningAmber,
                label = "Riesgo Suspensión",
                color = AmberGold
            )
        }
        if (player.fitnessDoubtLabel.isNotBlank()) {
            val isOut = player.fitnessDoubtLabel.contains("Baja", true) ||
                player.fitnessDoubtLabel.contains("Suspendido", true)
            SpecialRoleBadgePill(
                icon = Icons.Default.MedicalServices,
                label = player.fitnessDoubtLabel,
                color = if (isOut) LiveCrimson else AmberGold
            )
        }
    }
}

@Composable
private fun SpecialRoleBadgePill(
    icon: ImageVector,
    label: String,
    color: Color
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(0.9.dp, color.copy(alpha = 0.65f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = color,
                modifier = Modifier.size(12.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = color,
                maxLines = 1
            )
        }
    }
}

@Composable
fun PlayerRecentRatingBars(
    recentMatches: List<PlayerMatchStatLine>,
    accentColor: Color,
    playerPosition: String = "",
    modifier: Modifier = Modifier
) {
    val chronological = recentMatches.take(5).reversed()
    val avgRating = if (chronological.isNotEmpty()) {
        chronological.map { it.computedRatingFor(playerPosition) }.average()
    } else 0.0

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = PitchObsidian,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.38f))
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Nota Últ. 5J",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (avgRating >= 7.4) TurfEmeraldContainer else TacticalCyanContainer
                ) {
                    Text(
                        text = if (chronological.isNotEmpty()) String.format(Locale.US, "%.1f", avgRating) else "-",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (avgRating >= 7.4) TurfEmerald else TacticalCyan,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            if (chronological.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Sin notas recientes",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(66.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    chronological.forEach { game ->
                        val rating = game.computedRatingFor(playerPosition)
                        val barColor = when {
                            rating >= 7.5 -> TurfEmerald
                            rating >= 6.6 -> TacticalCyan
                            else -> AmberGold
                        }
                        val heightFraction = ((rating - 4.2) / (9.8 - 4.2)).toFloat().coerceIn(0.22f, 1f)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Bottom
                        ) {
                            Text(
                                text = String.format(Locale.US, "%.1f", rating),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = barColor,
                                maxLines = 1
                            )
                            Spacer(Modifier.height(2.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentAlignment = Alignment.BottomCenter
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.76f)
                                        .fillMaxHeight(heightFraction)
                                        .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(barColor, barColor.copy(alpha = 0.42f))
                                            )
                                        )
                                )
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = game.opponentName.take(3).uppercase(),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PlayerMiniHeatmapPitch(
    player: FeaturedPlayerSummary,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = PitchObsidian,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.38f))
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Mapa de Calor",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = accentColor
                )
                Text(
                    text = player.position.ifBlank { "JUG" },
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = AmberGold
                )
            }
            Spacer(Modifier.height(5.dp))
            val heatmapSpec = remember(player.position, player.jersey, player.name, player.seasonShots, player.seasonAssists, player.seasonSaves) {
                val pos = player.position.uppercase()
                val seedBias = ((player.jersey.toIntOrNull() ?: player.name.length) % 3 - 1) * 0.14f
                val primaryX = when {
                    pos in setOf("POR", "GK") -> 0.10f
                    pos == "DEF" -> 0.30f
                    pos == "MED" -> 0.56f
                    pos == "DEL" -> 0.80f
                    else -> 0.58f
                }
                val primaryY = (0.50f + seedBias).coerceIn(0.24f, 0.76f)
                val secondaryX = when {
                    pos in setOf("POR", "GK") -> 0.18f
                    pos == "DEF" -> 0.44f
                    pos == "MED" -> 0.72f
                    pos == "DEL" -> 0.88f
                    else -> 0.70f
                }
                val secondaryY = (0.50f - seedBias * 0.8f).coerceIn(0.22f, 0.78f)
                val intensityBoost = ((player.seasonShots + player.seasonAssists * 2 + player.seasonSaves) / 25f)
                    .coerceIn(0.15f, 0.45f)
                floatArrayOf(primaryX, primaryY, secondaryX, secondaryY, intensityBoost)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF0C2217))
                    .drawWithCache {
                        val w = size.width
                        val h = size.height
                        val lineColor = Color(0xFF28583E)
                        val lineStroke = Stroke(width = 1.2f)
                        val outlineStroke = Stroke(width = 1.5f)
                        val outlineSize = Size(w - 4f, h - 4f)
                        val boxSize = Size(w * 0.14f, h * 0.56f)
                        val pCenter = Offset(w * heatmapSpec[0], h * heatmapSpec[1])
                        val sCenter = Offset(w * heatmapSpec[2], h * heatmapSpec[3])
                        val primaryBrush = Brush.radialGradient(
                            colors = listOf(
                                accentColor.copy(alpha = 0.50f + heatmapSpec[4] * 0.4f),
                                accentColor.copy(alpha = 0.18f),
                                Color.Transparent
                            ),
                            center = pCenter,
                            radius = (h * 0.54f).coerceAtLeast(1f)
                        )
                        val secondaryBrush = Brush.radialGradient(
                            colors = listOf(
                                AmberGold.copy(alpha = 0.55f),
                                accentColor.copy(alpha = 0.22f),
                                Color.Transparent
                            ),
                            center = sCenter,
                            radius = (h * 0.38f).coerceAtLeast(1f)
                        )
                        onDrawBehind {
                            drawRoundRect(
                                color = lineColor,
                                topLeft = Offset(2f, 2f),
                                size = outlineSize,
                                cornerRadius = CornerRadius(6f, 6f),
                                style = outlineStroke
                            )
                            drawLine(lineColor, Offset(w * 0.5f, 2f), Offset(w * 0.5f, h - 2f), strokeWidth = 1.3f)
                            drawCircle(lineColor, radius = h * 0.22f, center = Offset(w * 0.5f, h * 0.5f), style = lineStroke)
                            drawRect(lineColor, Offset(2f, h * 0.22f), boxSize, style = lineStroke)
                            drawRect(lineColor, Offset(w * 0.86f - 2f, h * 0.22f), boxSize, style = lineStroke)

                            drawCircle(brush = primaryBrush, radius = h * 0.54f, center = pCenter)
                            drawCircle(brush = secondaryBrush, radius = h * 0.38f, center = sCenter)
                            drawCircle(color = LiveCrimson.copy(alpha = 0.65f), radius = h * 0.10f, center = pCenter)
                        }
                    }
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = player.heatmapZoneLabel.ifBlank { "Zona Táctica Activa" },
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun PlayerAdvancedStatsStrip(
    player: FeaturedPlayerSummary,
    recent5: List<PlayerMatchStatLine>,
    isGoalkeeper: Boolean,
    modifier: Modifier = Modifier
) {
    val cur = player.currentMatchStats
    val recentFouls = recent5.sumOf { it.foulsCommitted } + (cur?.foulsCommitted ?: 0)
    val totalFouls = maxOf(player.seasonFouls, recentFouls)
    val avgRating = if (recent5.isNotEmpty()) recent5.map { it.computedRating }.average() else 0.0

    val useSeasonGoals = player.seasonGoals > 0 || player.seasonShots > 0
    val actualGoals = if (useSeasonGoals) player.seasonGoals else recent5.sumOf { it.goals }
    val xgVal = if (useSeasonGoals && player.seasonExpectedGoals > 0.0) {
        player.seasonExpectedGoals
    } else {
        player.recentExpectedGoals
    }
    val minAvgText = if (player.avgMinutesPerGame > 0) "${player.avgMinutesPerGame}'" else "-"

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (isGoalkeeper) {
            MiniPlayerStatBox(
                label = "Ataj. Área",
                value = if (player.goalkeeperInsideBoxSavePct > 0) "${player.goalkeeperInsideBoxSavePct}%" else "-",
                accent = TurfEmerald,
                modifier = Modifier.weight(1f)
            )
            MiniPlayerStatBox(
                label = "Min/Part.",
                value = minAvgText,
                accent = TacticalCyan,
                modifier = Modifier.weight(1f)
            )
            MiniPlayerStatBox(
                label = "Nota 5J",
                value = if (avgRating > 0) String.format(Locale.US, "%.1f", avgRating) else "-",
                accent = AmberGold,
                modifier = Modifier.weight(1f)
            )
            MiniPlayerStatBox(
                label = "Faltas",
                value = "$totalFouls",
                accent = if (player.seasonYellowCards >= 3) LiveCrimson else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
        } else {
            val actualShotsOnTarget = if (useSeasonGoals) player.seasonShotsOnTarget else recent5.sumOf { it.shotsOnTarget }
            MiniPlayerStatBox(
                label = "Gol / Arco",
                value = "$actualGoals / $actualShotsOnTarget",
                accent = TurfEmerald,
                modifier = Modifier.weight(1.25f)
            )
            MiniPlayerStatBox(
                label = "Min/Part.",
                value = minAvgText,
                accent = TacticalCyan,
                modifier = Modifier.weight(0.95f)
            )
            MiniPlayerStatBox(
                label = "Faltas",
                value = "$totalFouls",
                accent = if (player.seasonYellowCards >= 3 || player.suspensionRiskBadge) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(0.85f)
            )
            MiniPlayerStatBox(
                label = "Nota 5J",
                value = if (avgRating > 0) String.format(Locale.US, "%.1f", avgRating) else "-",
                accent = AmberGold,
                modifier = Modifier.weight(0.95f)
            )
        }
    }
}

