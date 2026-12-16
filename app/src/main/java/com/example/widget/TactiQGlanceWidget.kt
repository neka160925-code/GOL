package com.example.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.example.MainActivity
import com.example.MatchDeepLink
import com.example.data.MatchStatus

private val WidgetBgObsidian = Color(0xFF0A0F14)
private val WidgetCardSurface = Color(0xFF131B24)
private val WidgetElevatedPill = Color(0xFF1A2634)
private val WidgetEmerald = Color(0xFF00E676)
private val WidgetCyan = Color(0xFF00B0FF)
private val WidgetCrimson = Color(0xFFFF3B5C)
private val WidgetCrimsonBg = Color(0xFF33141E)
private val WidgetCyanBg = Color(0xFF0E293B)
private val WidgetEmeraldBg = Color(0xFF0D2E20)
private val WidgetTextPrimary = Color(0xFFF4F8FC)
private val WidgetTextSecondary = Color(0xFF91A7BC)

class TactiQGlanceWidget : GlanceAppWidget() {

    companion object {
        private val SIZE_COMPACT_3X2 = DpSize(180.dp, 110.dp)
        private val SIZE_MEDIUM_4X2 = DpSize(250.dp, 110.dp)
        private val SIZE_LARGE_4X3 = DpSize(280.dp, 160.dp)
    }

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(SIZE_COMPACT_3X2, SIZE_MEDIUM_4X2, SIZE_LARGE_4X3)
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = TactiQWidgetStore.load(context)
        provideContent {
            GlanceTheme {
                TactiQWidgetContent(snapshot = snapshot)
            }
        }
    }
}

class RefreshTactiQWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        TactiQWidgetStore.setRefreshing(context, true)
        TactiQGlanceWidget().update(context, glanceId)
        val fresh = TactiQWidgetDataFetcher.fetchBestWidgetSnapshot(context)
        TactiQWidgetStore.save(context, fresh)
        TactiQGlanceWidget().updateAll(context)
    }
}

@Composable
private fun TactiQWidgetContent(snapshot: TactiQWidgetSnapshot) {
    val context = LocalContext.current
    val size = LocalSize.current
    val isCompactWidth = size.width < 230.dp

    val openIntent = if (snapshot.hasMatch && snapshot.matchId.isNotBlank()) {
        MatchDeepLink.createOpenMatchIntent(
            context = context,
            matchId = snapshot.matchId,
            leagueSlug = snapshot.leagueSlug,
            sport = snapshot.sport,
            homeName = snapshot.homeName,
            awayName = snapshot.awayName,
            leagueName = snapshot.leagueName
        )
    } else {
        android.content.Intent(context, MainActivity::class.java).apply {
            flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK or
                android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP or
                android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
    }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ColorProvider(WidgetBgObsidian))
            .cornerRadius(20.dp)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .clickable(actionStartActivity(openIntent)),
        verticalAlignment = Alignment.Vertical.CenterVertically
    ) {
        // Barra superior: Estado (EN VIVO / PRÓXIMO / FINAL) + Liga + Botón Refrescar (↻)
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.Vertical.CenterVertically
        ) {
            val (badgeBg, badgeFg, badgeText) = when {
                !snapshot.hasMatch -> Triple(WidgetCyanBg, WidgetCyan, "TactiQ AI")
                snapshot.status == MatchStatus.LIVE -> {
                    val clock = snapshot.clockDisplay.ifBlank {
                        snapshot.statusDetail.ifBlank { "En juego" }
                    }
                    Triple(WidgetCrimsonBg, WidgetCrimson, "🔴 EN VIVO · $clock")
                }
                snapshot.status == MatchStatus.POST -> Triple(
                    WidgetEmeraldBg,
                    WidgetEmerald,
                    "🏁 FINAL"
                )
                else -> Triple(
                    WidgetCyanBg,
                    WidgetCyan,
                    if (snapshot.isFavoriteTeam) "⭐ PRÓXIMO" else "⏱️ PRÓXIMO"
                )
            }

            Box(
                modifier = GlanceModifier
                    .background(ColorProvider(badgeBg))
                    .cornerRadius(999.dp)
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = badgeText,
                    style = TextStyle(
                        color = ColorProvider(badgeFg),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
            }

            Spacer(modifier = GlanceModifier.width(6.dp))

            Text(
                text = if (snapshot.hasMatch) {
                    val favStar = if (snapshot.isFavoriteTeam && snapshot.status == MatchStatus.LIVE) "⭐ " else ""
                    "$favStar${snapshot.leagueName}"
                } else {
                    "Marcador en Vivo"
                },
                style = TextStyle(
                    color = ColorProvider(WidgetTextSecondary),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                ),
                maxLines = 1,
                modifier = GlanceModifier.defaultWeight()
            )

            // Botón de refresco (↻) con objetivo táctil amplio
            Box(
                modifier = GlanceModifier
                    .size(32.dp)
                    .background(ColorProvider(WidgetElevatedPill))
                    .cornerRadius(16.dp)
                    .clickable(actionRunCallback<RefreshTactiQWidgetAction>()),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (snapshot.isRefreshing) "…" else "↻",
                    style = TextStyle(
                        color = ColorProvider(WidgetEmerald),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                )
            }
        }

        Spacer(modifier = GlanceModifier.height(8.dp))

        // Tarjeta central Dark Cyber Pitch (#131B24)
        if (!snapshot.hasMatch) {
            Column(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .defaultWeight()
                    .background(ColorProvider(WidgetCardSurface))
                    .cornerRadius(14.dp)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.Vertical.CenterVertically,
                horizontalAlignment = Alignment.Horizontal.CenterHorizontally
            ) {
                Text(
                    text = "TactiQ AI",
                    style = TextStyle(
                        color = ColorProvider(WidgetEmerald),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                Spacer(modifier = GlanceModifier.height(3.dp))
                Text(
                    text = snapshot.emptySubtitle,
                    style = TextStyle(
                        color = ColorProvider(WidgetTextSecondary),
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center
                    ),
                    maxLines = 2
                )
            }
        } else {
            Column(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .defaultWeight()
                    .background(ColorProvider(WidgetCardSurface))
                    .cornerRadius(14.dp)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.Vertical.CenterVertically
            ) {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Vertical.CenterVertically
                ) {
                    // Equipo Local
                    Column(
                        modifier = GlanceModifier.defaultWeight(),
                        horizontalAlignment = Alignment.Horizontal.CenterHorizontally
                    ) {
                        Text(
                            text = snapshot.homeAbbr.ifBlank { snapshot.homeName.take(3).uppercase() },
                            style = TextStyle(
                                color = ColorProvider(WidgetEmerald),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1
                        )
                        Spacer(modifier = GlanceModifier.height(2.dp))
                        Text(
                            text = snapshot.homeName,
                            style = TextStyle(
                                color = ColorProvider(WidgetTextPrimary),
                                fontSize = if (isCompactWidth) 12.sp else 13.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            ),
                            maxLines = 1
                        )
                    }

                    // Centro: Marcador grande si LIVE/POST o Hora de inicio si PRE
                    Box(
                        modifier = GlanceModifier
                            .padding(horizontal = 6.dp)
                            .background(ColorProvider(WidgetBgObsidian))
                            .cornerRadius(12.dp)
                            .padding(
                                horizontal = if (isCompactWidth) 10.dp else 14.dp,
                                vertical = 5.dp
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (snapshot.status == MatchStatus.PRE) {
                            Text(
                                text = snapshot.localTimeDisplay.ifBlank { "VS" },
                                style = TextStyle(
                                    color = ColorProvider(WidgetCyan),
                                    fontSize = if (isCompactWidth) 17.sp else 20.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                maxLines = 1
                            )
                        } else {
                            Text(
                                text = "${snapshot.homeScore} - ${snapshot.awayScore}",
                                style = TextStyle(
                                    color = ColorProvider(
                                        if (snapshot.status == MatchStatus.LIVE) WidgetEmerald else WidgetTextPrimary
                                    ),
                                    fontSize = if (isCompactWidth) 20.sp else 24.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                maxLines = 1
                            )
                        }
                    }

                    // Equipo Visitante
                    Column(
                        modifier = GlanceModifier.defaultWeight(),
                        horizontalAlignment = Alignment.Horizontal.CenterHorizontally
                    ) {
                        Text(
                            text = snapshot.awayAbbr.ifBlank { snapshot.awayName.take(3).uppercase() },
                            style = TextStyle(
                                color = ColorProvider(WidgetCyan),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1
                        )
                        Spacer(modifier = GlanceModifier.height(2.dp))
                        Text(
                            text = snapshot.awayName,
                            style = TextStyle(
                                color = ColorProvider(WidgetTextPrimary),
                                fontSize = if (isCompactWidth) 12.sp else 13.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            ),
                            maxLines = 1
                        )
                    }
                }

                Spacer(modifier = GlanceModifier.height(6.dp))

                // Pie contextual: último gol en vivo, o estadio + fecha/hora si es partido próximo
                val footerText = when {
                    snapshot.status == MatchStatus.LIVE && snapshot.lastGoalSummary.isNotBlank() ->
                        "${snapshot.lastGoalSummary} · Act. ${snapshot.lastUpdatedText}"
                    snapshot.status == MatchStatus.PRE -> {
                        val parts = buildList {
                            if (snapshot.localDateDisplay.isNotBlank()) add(snapshot.localDateDisplay)
                            if (snapshot.localTimeDisplay.isNotBlank()) add(snapshot.localTimeDisplay)
                            if (snapshot.venue.isNotBlank()) add("🏟️ ${snapshot.venue}")
                        }
                        if (parts.isNotEmpty()) parts.joinToString(" · ") else snapshot.leagueName
                    }
                    else -> {
                        val stamp = snapshot.lastUpdatedText.takeIf { it.isNotBlank() }?.let { " · Act. $it" }.orEmpty()
                        "${snapshot.statusDetail.ifBlank { snapshot.leagueName }}$stamp"
                    }
                }

                Text(
                    text = footerText,
                    style = TextStyle(
                        color = ColorProvider(
                            if (snapshot.status == MatchStatus.LIVE) WidgetCyan else WidgetTextSecondary
                        ),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center
                    ),
                    maxLines = 1,
                    modifier = GlanceModifier.fillMaxWidth()
                )
            }
        }
    }
}
