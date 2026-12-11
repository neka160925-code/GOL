package com.example.ui.share

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.data.AiMatchAnalysis
import com.example.data.FootballMatch
import com.example.data.MatchStatus
import com.example.data.SportMode
import com.example.data.resolveMarketContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object ForecastShareCardRenderer {

    private const val WIDTH = 1080
    private const val HEIGHT = 1350

    suspend fun shareForecastCard(
        context: Context,
        match: FootballMatch,
        aiAnalysis: AiMatchAnalysis? = null
    ): Boolean = withContext(Dispatchers.Default) {
        val bitmap = renderCardBitmap(match, aiAnalysis)
        val uri = withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "shared_forecasts").apply { mkdirs() }
            val safeId = match.id.replace(Regex("[^A-Za-z0-9_-]"), "_")
            val file = File(dir, "tactiq_pronostico_$safeId.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            bitmap.recycle()
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }

        val pickText = aiAnalysis?.recommendedPick?.takeIf { it.isNotBlank() }
            ?: match.prediction.recommendedMarket
        val scoreText = aiAnalysis?.projectedScore?.takeIf { it.isNotBlank() }
            ?: match.prediction.topScoreline
        val caption = buildString {
            append("📊 *Pronóstico TactiQ AI*\n")
            append("⚽ ${match.homeTeam.shortName} vs ${match.awayTeam.shortName} (${match.leagueName})\n")
            append("🎯 Pick: $pickText | Marcador proy.: $scoreText")
        }

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, caption)
            putExtra(Intent.EXTRA_SUBJECT, "Pronóstico TactiQ AI: ${match.homeTeam.shortName} vs ${match.awayTeam.shortName}")
            clipData = ClipData.newRawUri("Pronóstico TactiQ AI", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        val chooser = Intent.createChooser(sendIntent, "Compartir pronóstico TactiQ AI").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        withContext(Dispatchers.Main) {
            runCatching {
                context.startActivity(chooser)
                true
            }.getOrDefault(false)
        }
    }

    private fun renderCardBitmap(
        match: FootballMatch,
        aiAnalysis: AiMatchAnalysis?
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val bgObsidian = Color.parseColor("#0A0F14")
        val bgMid = Color.parseColor("#101923")
        val cardSurface = Color.parseColor("#131B24")
        val cardElevated = Color.parseColor("#18232E")
        val emerald = Color.parseColor("#00E676")
        val emeraldDark = Color.parseColor("#0A2C1E")
        val cyan = Color.parseColor("#00B0FF")
        val gold = Color.parseColor("#FFC400")
        val goldDark = Color.parseColor("#2B2108")
        val crimson = Color.parseColor("#FF4757")
        val textPrimary = Color.parseColor("#F4F8FB")
        val textSecondary = Color.parseColor("#9FB0C2")

        // 1. Background gradient
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(),
                intArrayOf(bgObsidian, bgMid, bgObsidian),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), bgPaint)

        // Subtle Cyber Pitch decorative lines
        val pitchLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            color = Color.argb(26, 0, 230, 118)
        }
        canvas.drawCircle(WIDTH / 2f, HEIGHT * 0.42f, 170f, pitchLinePaint)
        canvas.drawLine(56f, HEIGHT * 0.42f, WIDTH - 56f, HEIGHT * 0.42f, pitchLinePaint)
        canvas.drawRoundRect(RectF(42f, 36f, WIDTH - 42f, HEIGHT - 36f), 36f, 36f, pitchLinePaint)

        // 2. Top Branding Header ("TactiQ AI")
        val brandPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textPrimary
            textSize = 54f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val tactiqWidth = brandPaint.measureText("TactiQ ")
        canvas.drawText("TactiQ ", 76f, 122f, brandPaint)
        brandPaint.color = emerald
        canvas.drawText("AI", 76f + tactiqWidth, 122f, brandPaint)

        val isAiBacked = aiAnalysis != null
        val badgeText = if (isAiBacked) "ANÁLISIS TÁCTICO IA" else "MODELO ESTADÍSTICO"
        val badgePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = cyan
            textSize = 24f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val badgeTextWidth = badgePaint.measureText(badgeText)
        val badgeRect = RectF(WIDTH - 76f - badgeTextWidth - 40f, 78f, WIDTH - 76f, 128f)
        val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = cardElevated
            style = Paint.Style.FILL
        }
        val pillStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = cyan
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        canvas.drawRoundRect(badgeRect, 25f, 25f, pillBgPaint)
        canvas.drawRoundRect(badgeRect, 25f, 25f, pillStrokePaint)
        canvas.drawText(badgeText, badgeRect.left + 20f, badgeRect.top + 34f, badgePaint)

        // League & schedule sub-header
        val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textSecondary
            textSize = 28f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        val timeLabel = when (match.status) {
            MatchStatus.LIVE -> "EN VIVO • ${match.statusDetail}"
            MatchStatus.POST -> "FINAL • ${match.localDateDisplay}"
            MatchStatus.PRE -> "${match.localDateDisplay} • ${match.localTimeDisplay}"
        }
        canvas.drawText("${match.leagueName}  •  $timeLabel", 76f, 168f, subPaint)

        // 3. Matchup Card
        val matchCardRect = RectF(64f, 200f, WIDTH - 64f, 520f)
        val cardFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = cardSurface
            style = Paint.Style.FILL
        }
        val neonBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            shader = LinearGradient(
                matchCardRect.left, matchCardRect.top, matchCardRect.right, matchCardRect.bottom,
                emerald, cyan, Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(matchCardRect, 30f, 30f, cardFillPaint)
        canvas.drawRoundRect(matchCardRect, 30f, 30f, neonBorderPaint)

        // Home Crest & Name
        drawTeamBadge(
            canvas = canvas,
            cx = 235f,
            cy = 320f,
            abbr = match.homeTeam.abbreviation.ifBlank { match.homeTeam.shortName.take(3).uppercase() },
            name = match.homeTeam.shortName,
            meta = match.homeStanding?.let { "Pos #${it.rank} (${it.points} pts)" } ?: match.homeTeam.recordSummary,
            accentColor = emerald,
            bgColor = cardElevated,
            textColor = textPrimary,
            subColor = textSecondary
        )

        // Away Crest & Name
        drawTeamBadge(
            canvas = canvas,
            cx = WIDTH - 235f,
            cy = 320f,
            abbr = match.awayTeam.abbreviation.ifBlank { match.awayTeam.shortName.take(3).uppercase() },
            name = match.awayTeam.shortName,
            meta = match.awayStanding?.let { "Pos #${it.rank} (${it.points} pts)" } ?: match.awayTeam.recordSummary,
            accentColor = cyan,
            bgColor = cardElevated,
            textColor = textPrimary,
            subColor = textSecondary
        )

        // Center Score / VS box
        val vsRect = RectF(WIDTH / 2f - 98f, 274f, WIDTH / 2f + 98f, 368f)
        val vsBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgObsidian }
        val vsBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            color = if (match.status == MatchStatus.LIVE) crimson else cyan
        }
        canvas.drawRoundRect(vsRect, 22f, 22f, vsBg)
        canvas.drawRoundRect(vsRect, 22f, 22f, vsBorder)

        val vsText = if (match.status == MatchStatus.PRE) "VS" else "${match.homeTeam.score ?: 0} - ${match.awayTeam.score ?: 0}"
        val vsTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (match.status == MatchStatus.LIVE) crimson else textPrimary
            textSize = if (match.status == MatchStatus.PRE) 44f else 48f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(vsText, WIDTH / 2f, 338f, vsTextPaint)

        // 4. Calibrated / Model 1X2 Probabilities Bar
        val hasAiProbs = aiAnalysis != null &&
            (aiAnalysis.calibratedHomeWinProb + aiAnalysis.calibratedDrawProb + aiAnalysis.calibratedAwayWinProb) > 0
        val homeProb = if (hasAiProbs) aiAnalysis!!.calibratedHomeWinProb else match.prediction.homeWinProb
        val drawProb = if (hasAiProbs) aiAnalysis!!.calibratedDrawProb else match.prediction.drawProb
        val awayProb = if (hasAiProbs) aiAnalysis!!.calibratedAwayWinProb else match.prediction.awayWinProb
        val isAmerican = match.sport == SportMode.AMERICAN_FOOTBALL

        val probCardRect = RectF(64f, 548f, WIDTH - 64f, 704f)
        canvas.drawRoundRect(probCardRect, 26f, 26f, cardFillPaint)
        canvas.drawRoundRect(
            probCardRect, 26f, 26f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2f
                color = Color.argb(90, 0, 230, 118)
            }
        )

        val sectionLabelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textSecondary
            textSize = 23f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(
            if (hasAiProbs) "PROBABILIDADES CALIBRADAS IA (1X2)" else "PROBABILIDADES ESTADÍSTICAS (1X2)",
            94f, 588f, sectionLabelPaint
        )

        val labelProbPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 27f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        labelProbPaint.color = emerald
        labelProbPaint.textAlign = Paint.Align.LEFT
        canvas.drawText("${match.homeTeam.shortName} $homeProb%", 94f, 628f, labelProbPaint)

        if (!isAmerican || drawProb > 0) {
            labelProbPaint.color = gold
            labelProbPaint.textAlign = Paint.Align.CENTER
            canvas.drawText("Empate $drawProb%", WIDTH / 2f, 628f, labelProbPaint)
        }

        labelProbPaint.color = cyan
        labelProbPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText("$awayProb% ${match.awayTeam.shortName}", WIDTH - 94f, 628f, labelProbPaint)

        // Bar segments
        val barLeft = 94f
        val barRight = WIDTH - 94f
        val barTop = 648f
        val barBottom = 674f
        val barWidth = barRight - barLeft
        val total = (homeProb + drawProb + awayProb).coerceAtLeast(1).toFloat()
        val homeW = barWidth * (homeProb / total)
        val drawW = barWidth * (drawProb / total)

        val segPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        segPaint.color = emerald
        canvas.drawRoundRect(RectF(barLeft, barTop, (barLeft + homeW).coerceAtLeast(barLeft + 12f), barBottom), 12f, 12f, segPaint)
        if (drawProb > 0) {
            segPaint.color = gold
            canvas.drawRect(barLeft + homeW, barTop, barLeft + homeW + drawW, barBottom, segPaint)
        }
        segPaint.color = cyan
        canvas.drawRoundRect(
            RectF((barLeft + homeW + drawW).coerceAtMost(barRight - 12f), barTop, barRight, barBottom),
            12f, 12f, segPaint
        )

        // 5. Primary Pick & Projected Score Cards
        val pickText = aiAnalysis?.recommendedPick?.takeIf { it.isNotBlank() }
            ?: match.prediction.recommendedMarket
        val projectedScore = aiAnalysis?.projectedScore?.takeIf { it.isNotBlank() }
            ?: match.prediction.topScoreline
        val confidence = aiAnalysis?.confidenceLevel?.takeIf { it.isNotBlank() }
            ?: match.prediction.confidenceLabel

        val pickRect = RectF(64f, 732f, 706f, 924f)
        canvas.drawRoundRect(
            pickRect, 26f, 26f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = emeraldDark }
        )
        canvas.drawRoundRect(
            pickRect, 26f, 26f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2.5f
                color = emerald
            }
        )
        val pickHeaderPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = emerald
            textSize = 23f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("PICK PRINCIPAL • CONFIANZA ${confidence.uppercase()}", 94f, 774f, pickHeaderPaint)

        val pickBodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textPrimary
            textSize = 35f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        drawWrappedText(canvas, pickText, pickBodyPaint, 94f, 796f, 580, 3)

        val scoreRect = RectF(728f, 732f, WIDTH - 64f, 924f)
        canvas.drawRoundRect(
            scoreRect, 26f, 26f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = goldDark }
        )
        canvas.drawRoundRect(
            scoreRect, 26f, 26f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2.5f
                color = gold
            }
        )
        val scoreHeaderPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = gold
            textSize = 22f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val scoreCenterX = (scoreRect.left + scoreRect.right) / 2f
        canvas.drawText("MARCADOR", scoreCenterX, 774f, scoreHeaderPaint)

        val projScorePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textPrimary
            textSize = 54f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(projectedScore, scoreCenterX, 848f, projScorePaint)

        val xgPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textSecondary
            textSize = 24f
            textAlign = Paint.Align.CENTER
        }
        val xgLabel = if (isAmerican) "xPts" else "xG"
        canvas.drawText(
            "$xgLabel ${match.prediction.expectedHomeGoals} - ${match.prediction.expectedAwayGoals}",
            scoreCenterX, 894f, xgPaint
        )

        // 6. Key Markets Trio
        val mc = match.resolveMarketContext()
        val over25 = aiAnalysis?.calibratedOver25Prob?.takeIf { it > 0 } ?: mc.overProbPct
        val btts = aiAnalysis?.calibratedBttsProb?.takeIf { it > 0 } ?: match.prediction.bttsProb
        val favSpreadSharePct = aiAnalysis?.calibratedBttsProb?.takeIf { it > 0 } ?: mc.favoriteSpreadCoverProbPct
        val dogSpreadSharePct = (100 - favSpreadSharePct).coerceIn(1, 99)
        val marketItems = if (isAmerican) {
            listOf(
                Triple("ALTAS ${mc.overUnderLineFormatted} PTS", "$over25%", cyan),
                Triple("${mc.favoriteAbbr} ${mc.favoriteSpreadFormatted}", "$favSpreadSharePct%", emerald),
                Triple("${mc.underdogAbbr} ${mc.underdogSpreadFormatted}", "$dogSpreadSharePct%", gold)
            )
        } else {
            listOf(
                Triple(
                    if (mc.hasRealOverUnderFromEspn) "MÁS ${mc.overUnderLineFormatted} GOLES" else "MÁS 2.5 GOLES",
                    "$over25%",
                    cyan
                ),
                Triple("AMBOS MARCAN", "$btts%", emerald),
                Triple(
                    if (mc.hasRealSpreadFromEspn) "${mc.favoriteAbbr} ${mc.favoriteSpreadFormatted}" else "DOBLE OP. 1X",
                    if (mc.hasRealSpreadFromEspn) "${mc.favoriteSpreadCoverProbPct}%" else "${match.prediction.doubleChance1X}%",
                    gold
                )
            )
        }
        val boxGap = 20f
        val boxW = (WIDTH - 128f - boxGap * 2) / 3f
        marketItems.forEachIndexed { idx, (title, value, accent) ->
            val left = 64f + idx * (boxW + boxGap)
            val rect = RectF(left, 952f, left + boxW, 1068f)
            canvas.drawRoundRect(rect, 22f, 22f, cardFillPaint)
            canvas.drawRoundRect(
                rect, 22f, 22f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 2f
                    color = accent
                }
            )
            val tPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = textSecondary
                textSize = 21f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val vPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accent
                textSize = 36f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(title, rect.centerX(), 994f, tPaint)
            canvas.drawText(value, rect.centerX(), 1044f, vPaint)
        }

        // 7. Tactical Summary Note
        val summaryRect = RectF(64f, 1094f, WIDTH - 64f, 1254f)
        canvas.drawRoundRect(summaryRect, 24f, 24f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cardElevated })
        canvas.drawRoundRect(
            summaryRect, 24f, 24f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.8f
                color = Color.argb(110, 0, 176, 255)
            }
        )
        val noteTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = cyan
            textSize = 22f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("LECTURA TÁCTICA", 92f, 1130f, noteTitlePaint)

        val summaryRaw = aiAnalysis?.tacticalSummary?.takeIf { it.isNotBlank() }
            ?: aiAnalysis?.confidenceJustification?.takeIf { it.isNotBlank() }
            ?: "Proyección calculada con TactiQ AI combinando forma reciente, splits Local/Visita, historial H2H y eficiencia ofensiva/defensiva."
        val summaryPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textPrimary
            textSize = 25f
        }
        drawWrappedText(canvas, summaryRaw, summaryPaint, 92f, 1146f, WIDTH - 184, 3)

        // 8. Footer Branding
        val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textSecondary
            textSize = 24f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(
            "Generado por TactiQ AI • Estadísticas Reales y Predicciones en Vivo",
            WIDTH / 2f, 1300f, footerPaint
        )

        return bitmap
    }

    private fun drawTeamBadge(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        abbr: String,
        name: String,
        meta: String,
        accentColor: Int,
        bgColor: Int,
        textColor: Int,
        subColor: Int
    ) {
        val radius = 64f
        canvas.drawCircle(cx, cy, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgColor })
        canvas.drawCircle(
            cx, cy, radius,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 4f
                color = accentColor
            }
        )
        val abbrPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            textSize = 32f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(abbr.take(4), cx, cy + 11f, abbrPaint)

        val namePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            textSize = 31f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val cleanName = if (name.length > 16) name.take(15) + "…" else name
        canvas.drawText(cleanName, cx, cy + radius + 44f, namePaint)

        if (meta.isNotBlank()) {
            val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = subColor
                textSize = 22f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(meta, cx, cy + radius + 76f, metaPaint)
        }
    }

    private fun drawWrappedText(
        canvas: Canvas,
        text: String,
        paint: TextPaint,
        x: Float,
        y: Float,
        maxWidth: Int,
        maxLines: Int
    ) {
        val layout = StaticLayout.Builder
            .obtain(text, 0, text.length, paint, maxWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(4f, 1.0f)
            .setMaxLines(maxLines)
            .setEllipsize(android.text.TextUtils.TruncateAt.END)
            .build()
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
    }
}
