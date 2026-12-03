package com.example.ai

import android.util.Log
import com.example.data.AiMatchAnalysis
import com.example.data.FootballMatch
import com.example.data.MatchStatus
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseStoppedException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.SerializationException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONException
import org.json.JSONObject

class MatchAiRepository {

    companion object {
        private const val TAG = "MatchAiRepository"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )
    }

    private val analysisSchema = Schema.obj(
        properties = mapOf(
            "headline" to Schema.string(description = "Titular breve y directo del pronóstico en español"),
            "recommendedPick" to Schema.string(description = "Apuesta o mercado principal sugerido en español (ej. Victoria Local o Más de 2.5 Goles)"),
            "confidenceLevel" to Schema.enumeration(
                values = listOf("Alta", "Media-Alta", "Media", "Especulativa"),
                description = "Nivel de confianza estadística del análisis"
            ),
            "projectedScore" to Schema.string(description = "Marcador exacto proyectado, ej. 2 - 1"),
            "expectedCorners" to Schema.string(description = "Estimación aproximada de tiros de esquina totales en el partido, ej. 9 - 11 córners (~6 local, ~4 visita)"),
            "expectedFouls" to Schema.string(description = "Estimación aproximada de faltas cometidas totales en el partido, ej. 22 - 26 faltas (~11 local, ~13 visita)"),
            "tacticalSummary" to Schema.string(description = "Análisis táctico y estadístico detallado en 2-3 oraciones en español"),
            "keyFactors" to Schema.array(
                items = Schema.string(),
                description = "Lista de 3 a 4 factores estadísticos clave del partido"
            ),
            "marketSuggestions" to Schema.array(
                items = Schema.string(),
                description = "Lista de 3 mercados alternativos recomendados (ej. Ambos marcan: Sí, Córners +8.5)"
            ),
            "riskWarning" to Schema.string(description = "Principal factor de riesgo o incertidumbre del pronóstico"),
            "liveMomentumNote" to Schema.string(description = "Lectura del impulso en vivo si está en juego, o expectativa inicial de ritmo si es previo")
        )
    )

    private val systemPrompt = content {
        text(
            "Eres un analista cuantitativo y táctico de fútbol profesional. " +
                "Respondes siempre en español claro, preciso y objetivo. " +
                "Basas todas tus predicciones estrictamente en los datos estadísticos reales provistos " +
                "(posición en tabla, goles a favor/en contra, forma reciente, xG Poisson y estadísticas en vivo). " +
                "Estima también un rango aproximado realista de tiros de esquina totales (expectedCorners) y faltas totales (expectedFouls) acorde al estilo, intensidad del duelo y métricas en vivo si las hay. " +
                "Nunca inventes estadísticas históricas que no estén en el contexto."
        )
    }

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = analysisSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt
        )
    }

    suspend fun analyzeMatch(match: FootballMatch): AiMatchAnalysis {
        val promptText = buildPromptForMatch(match)
        return runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(promptText).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            val raw = buffer.toString().trim()
            if (raw.isBlank()) {
                throw EmptyAiResponseException("El modelo devolvió una respuesta vacía.")
            }
            parseAnalysisJson(raw, match)
        }
    }

    private fun parseAnalysisJson(raw: String, match: FootballMatch): AiMatchAnalysis {
        val cleaned = if (raw.startsWith("{")) {
            raw
        } else {
            val start = raw.indexOf('{')
            val end = raw.lastIndexOf('}')
            if (start >= 0 && end > start) raw.substring(start, end + 1) else raw
        }
        val json = JSONObject(cleaned)

        fun cleanStr(key: String, fallback: String = ""): String {
            val value = json.optString(key, "").trim()
            return if (value.isBlank() || value.equals("null", ignoreCase = true)) fallback else value
        }

        val keyFactorsArr = json.optJSONArray("keyFactors")
        val keyFactors = if (keyFactorsArr != null) {
            (0 until keyFactorsArr.length()).mapNotNull { idx ->
                keyFactorsArr.optString(idx).trim()
                    .takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
            }
        } else emptyList()

        val marketsArr = json.optJSONArray("marketSuggestions")
        val markets = if (marketsArr != null) {
            (0 until marketsArr.length()).mapNotNull { idx ->
                marketsArr.optString(idx).trim()
                    .takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
            }
        } else emptyList()

        val tacticalSummary = cleanStr("tacticalSummary")
        val headline = cleanStr("headline", "Análisis Táctico del Encuentro")
        if (tacticalSummary.isBlank() && keyFactors.isEmpty()) {
            throw EmptyAiResponseException("El análisis táctico llegó incompleto.")
        }

        return AiMatchAnalysis(
            headline = headline,
            recommendedPick = cleanStr("recommendedPick", match.prediction.recommendedMarket),
            confidenceLevel = cleanStr("confidenceLevel", match.prediction.confidenceLabel),
            projectedScore = cleanStr("projectedScore", match.prediction.topScoreline),
            expectedCorners = cleanStr("expectedCorners"),
            expectedFouls = cleanStr("expectedFouls"),
            tacticalSummary = tacticalSummary.ifBlank { headline },
            keyFactors = keyFactors,
            marketSuggestions = markets,
            riskWarning = cleanStr("riskWarning"),
            liveMomentumNote = cleanStr("liveMomentumNote")
        )
    }

    private fun buildPromptForMatch(match: FootballMatch): String {
        val sb = StringBuilder()
        sb.appendLine("Analiza y genera una predicción estadística para este partido de fútbol:")
        sb.appendLine("Liga: ${match.leagueName}")
        if (match.stageLabel.isNotBlank()) {
            sb.appendLine("Fase de Eliminación Directa: ${match.stageLabel}")
        }
        sb.appendLine("Local: ${match.homeTeam.name} | Visitante: ${match.awayTeam.name}")
        sb.appendLine("Estado: ${match.status.name} (${match.statusDetail})")
        if (match.status != MatchStatus.PRE) {
            sb.appendLine("Marcador actual: ${match.homeTeam.shortName} ${match.homeTeam.score ?: 0} - ${match.awayTeam.score ?: 0} ${match.awayTeam.shortName}")
        }
        if (match.venue.isNotBlank()) sb.appendLine("Estadio: ${match.venue}")

        match.homeStanding?.let { h ->
            sb.appendLine("Tabla Local: Pos #${h.rank}, ${h.played} PJ, ${h.wins}G-${h.draws}E-${h.losses}P, GF ${h.goalsFor} (${String.format("%.2f", h.goalsForPerGame)}/p), GC ${h.goalsAgainst} (${String.format("%.2f", h.goalsAgainstPerGame)}/p), Pts ${h.points}")
        } ?: if (match.homeTeam.recordSummary.isNotBlank()) {
            sb.appendLine("Récord Local: ${match.homeTeam.recordSummary}, Forma: ${match.homeTeam.form}")
        } else Unit

        match.awayStanding?.let { a ->
            sb.appendLine("Tabla Visitante: Pos #${a.rank}, ${a.played} PJ, ${a.wins}G-${a.draws}E-${a.losses}P, GF ${a.goalsFor} (${String.format("%.2f", a.goalsForPerGame)}/p), GC ${a.goalsAgainst} (${String.format("%.2f", a.goalsAgainstPerGame)}/p), Pts ${a.points}")
        } ?: if (match.awayTeam.recordSummary.isNotBlank()) {
            sb.appendLine("Récord Visitante: ${match.awayTeam.recordSummary}, Forma: ${match.awayTeam.form}")
        } else Unit

        match.homeRecentForm?.let { hf ->
            val scores = hf.matches.joinToString(", ") { "${it.teamGoals}-${it.opponentGoals} vs ${it.opponentName}" }
            sb.appendLine("Últimos ${hf.matches.size} partidos Local (${hf.formString}): GF ${hf.totalGoalsScored} (${hf.avgGoalsScored}/p), GC ${hf.totalGoalsConceded} (${hf.avgGoalsConceded}/p), +2.5 goles ${hf.over25RatePct}%. Resultados: $scores")
        }
        match.awayRecentForm?.let { af ->
            val scores = af.matches.joinToString(", ") { "${it.teamGoals}-${it.opponentGoals} vs ${it.opponentName}" }
            sb.appendLine("Últimos ${af.matches.size} partidos Visitante (${af.formString}): GF ${af.totalGoalsScored} (${af.avgGoalsScored}/p), GC ${af.totalGoalsConceded} (${af.avgGoalsConceded}/p), +2.5 goles ${af.over25RatePct}%. Resultados: $scores")
        }

        match.headToHead?.let { h2h ->
            val recentH2h = h2h.matches.take(5).joinToString(", ") {
                "${it.homeTeamName} ${it.homeScore}-${it.awayScore} ${it.awayTeamName}"
            }
            sb.appendLine("Historial Cara a Cara (H2H últimos ${h2h.matches.size}): ${match.homeTeam.shortName} ${h2h.homeWins}G - ${h2h.draws}E - ${h2h.awayWins}G ${match.awayTeam.shortName}, Prom. goles ${h2h.avgTotalGoals}/p, +2.5 ${h2h.over25RatePct}%. Duelos: $recentH2h")
        }

        if (match.homeInjuries.isNotEmpty()) {
            val injList = match.homeInjuries.take(6).joinToString("; ") { "${it.playerName} (${it.status.label}: ${it.reason})" }
            sb.appendLine("Bajas/Lesionados/Suspendidos ${match.homeTeam.shortName}: $injList")
        }
        if (match.awayInjuries.isNotEmpty()) {
            val injList = match.awayInjuries.take(6).joinToString("; ") { "${it.playerName} (${it.status.label}: ${it.reason})" }
            sb.appendLine("Bajas/Lesionados/Suspendidos ${match.awayTeam.shortName}: $injList")
        }

        val p = match.prediction
        sb.appendLine("Modelo Poisson Base -> Prob 1X2: Local ${p.homeWinProb}% | Empate ${p.drawProb}% | Visitante ${p.awayWinProb}%")
        sb.appendLine("xG Esperado: ${p.expectedHomeGoals} vs ${p.expectedAwayGoals} | Más de 2.5 goles: ${p.over25Prob}% | Ambos Marcan: ${p.bttsProb}%")

        if (match.stats.isNotEmpty()) {
            sb.appendLine("Estadísticas del partido (Local vs Visitante):")
            match.stats.forEach { st ->
                sb.appendLine("- ${st.label}: ${st.homeDisplay} vs ${st.awayDisplay}")
            }
        }

        if (match.events.isNotEmpty()) {
            sb.appendLine("Eventos clave recientes:")
            match.events.take(8).forEach { ev ->
                val side = if (ev.isHome) match.homeTeam.shortName else match.awayTeam.shortName
                sb.appendLine("- ${ev.minuteDisplay} [$side] ${ev.playerName} ${ev.detailText}")
            }
        }

        sb.appendLine("Incluye en tu respuesta un estimado aproximado realista de tiros de esquina totales (expectedCorners) y faltas totales (expectedFouls) para los 90 minutos, ajustando probabilidades si hay bajas/lesionados importantes o dominio claro en H2H.")
        return sb.toString()
    }

    private fun isTransientOrRecoverableFailure(e: Exception): Boolean {
        if (
            e is RequestTimeoutException ||
            e is QuotaExceededException ||
            e is ResponseStoppedException ||
            e is SerializationException ||
            e is JSONException ||
            e is EmptyAiResponseException
        ) {
            return true
        }
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientOrRecoverableFailure(e)) {
                Log.e(TAG, "Non-recoverable primary AI failure", e)
                throw e
            }
            Log.w(TAG, "Primary model failed transiently; falling back to gemini-3.5-flash-lite", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    private class EmptyAiResponseException(message: String) : IllegalStateException(message)
}
