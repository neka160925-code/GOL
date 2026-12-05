package com.example.ai

import android.util.Log
import com.example.data.AiMatchAnalysis
import com.example.data.AiPlayerProjection
import com.example.data.AmericanFootballPosGroup
import com.example.data.EspnRssNewsRepository
import com.example.data.FavoriteTeamAiSummary
import com.example.data.FavoriteTeamCalendarData
import com.example.data.FeaturedPlayerSummary
import com.example.data.FootballMatch
import com.example.data.MatchChatMessage
import com.example.data.MatchStatus
import com.example.data.RssNewsHeadline
import com.example.data.SportMode
import com.example.data.Top3ComparisonAiResult
import com.example.data.Top3DuelAiInsight
import com.example.data.Top3MatchupBuilder
import com.example.data.Top3PlayerPair
import com.example.data.WhatIfSimulationResult
import com.example.data.americanPosGroup
import com.example.data.resolveAmericanPosGroup
import java.util.Locale
import kotlin.math.roundToInt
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
import com.google.firebase.ai.type.Tool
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

class MatchAiRepository(
    private val rssNewsRepository: EspnRssNewsRepository = EspnRssNewsRepository()
) {

    companion object {
        private const val TAG = "MatchAiRepository"
        private const val GROUNDED_TIMEOUT_MS = 18_000L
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
                values = listOf("Alto", "Medio", "Bajo"),
                description = "Nivel de confianza estadística calibrado (Alto, Medio o Bajo)"
            ),
            "confidenceJustification" to Schema.string(
                description = "Justificación objetiva en 1-2 oraciones del nivel de confianza (Alto/Medio/Bajo) usando únicamente los datos reales provistos"
            ),
            "calibratedHomeWinProb" to Schema.integer(description = "Porcentaje calibrado 1X2 (0-100) para Victoria Local"),
            "calibratedDrawProb" to Schema.integer(description = "Porcentaje calibrado 1X2 (0-100) para Empate (0 en fútbol americano)"),
            "calibratedAwayWinProb" to Schema.integer(description = "Porcentaje calibrado 1X2 (0-100) para Victoria Visitante"),
            "calibratedOver25Prob" to Schema.integer(description = "Porcentaje calibrado (0-100) de Más de 2.5 Goles (o Más de 44.5 Pts en NFL/NCAAF)"),
            "calibratedBttsProb" to Schema.integer(description = "Porcentaje calibrado (0-100) de Ambos Equipos Marcan Sí (o Spread Local -3.5 en NFL/NCAAF)"),
            "offensiveDefensiveDiff" to Schema.string(
                description = "(a) Análisis del diferencial ofensivo y defensivo comparando rendimiento Local en casa vs Visitante fuera (goles/p, tiros al arco y posición en tabla)"
            ),
            "injuriesImpactNote" to Schema.string(
                description = "(b) Peso táctico de las bajas/lesionados/suspendidos confirmados en ambos equipos (o confirmación si no hay bajas reportadas)"
            ),
            "goalsCornersTrendNote" to Schema.string(
                description = "(c) Tendencia estadística de goles (+2.5, Ambos Marcan, H2H últimos 5) y tiros de esquina proyectados"
            ),
            "projectedScore" to Schema.string(description = "Marcador exacto proyectado, ej. 2 - 1"),
            "expectedCorners" to Schema.string(description = "Estimación aproximada de tiros de esquina totales en el partido, ej. 9 - 11 córners (~6 local, ~4 visita)"),
            "expectedFouls" to Schema.string(description = "Estimación aproximada de faltas cometidas totales en el partido, ej. 22 - 26 faltas (~11 local, ~13 visita)"),
            "tacticalSummary" to Schema.string(description = "Síntesis táctica final en 2-3 oraciones en español conectando los 4 pasos"),
            "keyFactors" to Schema.array(
                items = Schema.string(),
                description = "Lista de 3 a 4 factores estadísticos clave del partido respaldados por los datos provistos"
            ),
            "detectedNewsFactors" to Schema.array(
                items = Schema.string(),
                description = "Lista breve de 2 a 3 noticias recientes (últimas 48h), lesiones, suspensiones o bajas reales detectadas que influyeron directamente en los porcentajes de probabilidad"
            ),
            "marketSuggestions" to Schema.array(
                items = Schema.string(),
                description = "Lista de 3 mercados recomendados coherentes con los porcentajes calibrados (ej. Más de 2.5 Goles, Ambos marcan: Sí)"
            ),
            "riskWarning" to Schema.string(description = "Principal factor de riesgo o incertidumbre del pronóstico según los datos"),
            "liveMomentumNote" to Schema.string(description = "Lectura del impulso en vivo si está en juego, o expectativa inicial de ritmo si es previo")
        ),
        optionalProperties = listOf("detectedNewsFactors")
    )

    private val systemPrompt = content {
        text(
            "Eres un analista cuantitativo y táctico de fútbol profesional. " +
                "Respondes siempre en español claro, preciso y objetivo, usando los datos estadísticos reales, bajas confirmadas, titulares RSS de últimas 48h provistos en el prompt y búsqueda en vivo si está disponible (nunca inventes cifras ni noticias falsas). " +
                "Ejecuta siempre esta metodología sistemática de 4 pasos:\n" +
                "(a) Diferencial ofensivo/defensivo Local vs. Visita: contrasta posición en la tabla, goles anotados/recibidos y tiros al arco del Local jugando en casa frente al Visitante jugando fuera.\n" +
                "(b) Peso táctico de las bajas confirmadas y noticias de última hora: evalúa el impacto real de los jugadores lesionados/suspendidos reportados y de las noticias recientes (últimas 48h) en el resultado.\n" +
                "(c) Tendencia estadística de goles y córners: analiza los últimos 5 enfrentamientos directos (H2H), tasas de +2.5 goles, Ambos Marcan y promedio reciente de tiros de esquina para estimar 'expectedCorners' y 'expectedFouls'.\n" +
                "(d) Calibración probabilística, 'detectedNewsFactors' y confianza: entrega porcentajes calibrados (calibratedHomeWinProb + calibratedDrawProb + calibratedAwayWinProb = 100, calibratedOver25Prob para +2.5 goles donde Menos 2.5 = 100 - calibratedOver25Prob, y calibratedBttsProb para Ambos Marcan), lista en 'detectedNewsFactors' las 2 a 3 noticias/bajas reales más influyentes en la probabilidad y justifica el nivel de confianza ('Alto', 'Medio' o 'Bajo')."
        )
    }

    private val americanSystemPrompt = content {
        text(
            "Eres un analista cuantitativo y coordinador táctico de fútbol americano profesional (NFL y NCAA Football). " +
                "Respondes siempre en español claro, preciso y objetivo, usando los datos estadísticos reales, reportes médicos, líneas de referencia (Spread / O/U), titulares RSS de últimas 48h provistos y búsqueda en vivo si está disponible. " +
                "Ejecuta siempre esta metodología táctica de 4 pasos:\n" +
                "(a) Eficiencia aérea vs. terrestre y diferencial Local vs. Visita ('offensiveDefensiveDiff'): contrasta yardas por pase e intento aéreo frente a yardas terrestres por acarreo, récord W-L, puntos a favor/en contra del Local en casa vs. Visitante fuera y desequilibrio ofensivo-defensivo.\n" +
                "(b) Reporte de jugadores lesionados y noticias recientes ('injuriesImpactNote'): evalúa por unidad y posición a todos los jugadores Fuera (Out), Dudosos (Doubtful) o Cuestionables (Questionable), su peso productivo y las noticias RSS de últimas 48h.\n" +
                "(c) Efectividad en 3ra oportunidad, Zona Roja y Diferencial de Turnovers ('goalsCornersTrendNote'): analiza el % de conversión en 3er down, eficiencia de touchdowns en Zona Roja, diferencial de entregas de balón (turnovers / intercepciones / fumbles), tendencia Over/Under y H2H; usa 'expectedCorners' para Castigos y Yardas proyectadas y 'expectedFouls' para Turnovers estimados.\n" +
                "(d) Calibración probabilística, 'detectedNewsFactors' y confianza: entrega calibratedHomeWinProb + calibratedAwayWinProb = 100 (calibratedDrawProb = 0), calibratedOver25Prob para Altas de Puntos (+44.5 / línea O/U), calibratedBttsProb para Spread Local -3.5, lista en 'detectedNewsFactors' 2 a 3 bajas médicas o noticias reales influyentes y justifica el nivel de confianza ('Alto', 'Medio' o 'Bajo')."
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

    private val groundedPrimaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW),
            tools = listOf(Tool.googleSearch()),
            systemInstruction = systemPrompt
        )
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

    private val americanGroundedPrimaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW),
            tools = listOf(Tool.googleSearch()),
            systemInstruction = americanSystemPrompt
        )
    }

    private val americanPrimaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = americanSystemPrompt
        )
    }

    private val americanFallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = americanSystemPrompt
        )
    }

    private val playerSchema = Schema.obj(
        properties = mapOf(
            "headline" to Schema.string(description = "Titular breve de la proyección individual del jugador en español"),
            "projectedStatLine" to Schema.string(description = "Línea estadística proyectada realista según deporte y posición (fútbol: '3 tiros (1.4 al arco), 0.48 xG'; QB: '258 yds pase, 2 TD, 0-1 INT, 67% comp.'; RB/WR/TE: '82 yds totales, 5 rec, 1 TD'; Defensiva NFL: '7 tacleadas, 1.0 sack, 0-1 INT')"),
            "propSuggestion" to Schema.string(description = "Mercado o línea individual sugerida en español según posición (ej. 'Más de 245.5 Yds Pase', 'Más de 4.5 Recepciones', 'Más de 6.5 Tacleadas', o 'Tiros al Arco +0.5')"),
            "confidenceLevel" to Schema.enumeration(
                values = listOf("Alta", "Media-Alta", "Media", "Especulativa"),
                description = "Nivel de confianza estadística de la proyección individual"
            ),
            "analysisSummary" to Schema.string(description = "Explicación táctica de 2-3 oraciones basada en sus últimos 5 juegos, promedios por partido y el rival"),
            "keySignals" to Schema.array(
                items = Schema.string(),
                description = "Lista de 2 a 3 señales estadísticas concretas del jugador"
            ),
            "riskNote" to Schema.string(description = "Principal factor de riesgo o incertidumbre (minutos, snaps, rotación, defensa rival o lesiones)")
        )
    )

    private val playerSystemPrompt = content {
        text(
            "Eres un analista cuantitativo de rendimiento individual de futbolistas y jugadores de fútbol americano profesional/colegial (NFL / NCAA). " +
                "Respondes siempre en español claro, preciso y objetivo. " +
                "En fútbol americano adapta tu proyección estrictamente a la posición: " +
                "(1) Quarterback (QB): yardas por pase, pases de touchdown (TD), intercepciones (INT) y % de pases completos; " +
                "(2) RB / WR / TE: yardas terrestres, yardas por recepción, recepciones totales y touchdowns; " +
                "(3) Defensiva (DL/LB/DB): capturas de mariscal (Sacks), tacleadas totales e intercepciones. " +
                "Basa tu proyección estrictamente en los datos recientes provistos (últimos 5 juegos, promedios por partido y contexto del rival). " +
                "Nunca inventes cifras pasadas que no estén en el contexto."
        )
    }

    private fun buildPlayerConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = playerSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val playerPrimaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildPlayerConfig(ThinkingLevel.LOW),
            systemInstruction = playerSystemPrompt
        )
    }

    private val playerFallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildPlayerConfig(ThinkingLevel.MINIMAL),
            systemInstruction = playerSystemPrompt
        )
    }

    private val top3Schema = Schema.obj(
        properties = mapOf(
            "summaryHeadline" to Schema.string(description = "Titular breve en español resumiendo dónde está la mayor ventaja individual del partido"),
            "duels" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "duelIndex" to Schema.integer(description = "Índice del enfrentamiento: 0, 1 o 2"),
                        "homeImpactProb" to Schema.integer(description = "Probabilidad comparativa (20-80) de que el jugador local destaque más o supere su línea en este duelo"),
                        "awayImpactProb" to Schema.integer(description = "Probabilidad comparativa (20-80) de que el jugador visitante destaque más (homeImpactProb + awayImpactProb = 100)"),
                        "standoutBadge" to Schema.string(description = "Etiqueta breve en español, ej. 'Mayor prob. de anotar (64%)' o 'Superar línea aérea (61%)'"),
                        "winningSide" to Schema.enumeration(
                            values = listOf("HOME", "AWAY", "EVEN"),
                            description = "Lado con ventaja estadística: HOME, AWAY o EVEN"
                        ),
                        "rationale" to Schema.string(description = "Explicación de 1 oración en español conectando la racha del jugador y la debilidad defensiva del rival")
                    )
                ),
                description = "Lista exacta de los 3 enfrentamientos cara a cara evaluados"
            )
        )
    )

    private val top3SystemPrompt = content {
        text(
            "Eres el motor cuantitativo de duelos individuales de TactiQ AI para Fútbol Soccer y Fútbol Americano (NFL/NCAA). " +
                "Respondes siempre en español claro y objetivo usando exclusivamente los datos reales del partido provistos. " +
                "Evalúa cada uno de los 3 duelos cara a cara (duelIndex 0, 1 y 2) ponderando: " +
                "(1) racha y producción reciente de cada jugador (goles, asistencias y tiros al arco en soccer; yardas promedio, touchdowns y targets/acarreos en NFL/NCAA), y " +
                "(2) debilidad defensiva del equipo rival (goles o puntos concedidos por partido, tiros concedidos, posición en tabla). " +
                "Devuelve probabilidades calibradas donde homeImpactProb + awayImpactProb = 100 para cada duelo."
        )
    }

    private fun buildTop3Config(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = top3Schema
        maxOutputTokens = 2048
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val top3PrimaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildTop3Config(ThinkingLevel.LOW),
            systemInstruction = top3SystemPrompt
        )
    }

    private val top3FallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildTop3Config(ThinkingLevel.MINIMAL),
            systemInstruction = top3SystemPrompt
        )
    }

    private val chatSystemPrompt = content {
        text(
            "Eres el asistente táctico y cuantitativo en tiempo real de TactiQ AI. " +
                "Respondes siempre en español claro, directo y concreto (máximo 3 a 4 oraciones o viñetas cortas, salvo que pidan más detalle). " +
                "Responde únicamente sobre el partido en contexto usando las estadísticas reales, tabla, jugadores clave, alineaciones, bajas, H2H y probabilidades base provistas. " +
                "Si el usuario pregunta por un dato que no figura en el contexto, indícalo con honestidad sin inventar cifras."
        )
    }

    private fun buildChatConfig(level: ThinkingLevel) = generationConfig {
        maxOutputTokens = 2048
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val chatPrimaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildChatConfig(ThinkingLevel.LOW),
            systemInstruction = chatSystemPrompt
        )
    }

    private val chatFallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildChatConfig(ThinkingLevel.MINIMAL),
            systemInstruction = chatSystemPrompt
        )
    }

    private val whatIfSchema = Schema.obj(
        properties = mapOf(
            "scenarioTitle" to Schema.string(description = "Título corto y claro del escenario simulado en español"),
            "homeWinProb" to Schema.integer(description = "Nueva probabilidad porcentual (0-100) de victoria local tras el escenario"),
            "drawProb" to Schema.integer(description = "Nueva probabilidad porcentual (0-100) de empate tras el escenario (0 en fútbol americano)"),
            "awayWinProb" to Schema.integer(description = "Nueva probabilidad porcentual (0-100) de victoria visitante tras el escenario"),
            "expectedHomeScore" to Schema.double(description = "Nueva expectativa de goles o puntos del equipo local"),
            "expectedAwayScore" to Schema.double(description = "Nueva expectativa de goles o puntos del equipo visitante"),
            "overProb" to Schema.integer(description = "Nueva probabilidad porcentual (0-100) de Más de 2.5 goles (fútbol) o Más de 44.5 pts (fútbol americano)"),
            "secondaryMarketProb" to Schema.integer(description = "Nueva probabilidad porcentual (0-100) de Ambos Marcan Sí (fútbol) o Hándicap Local -3.5 (fútbol americano)"),
            "adjustedScoreline" to Schema.string(description = "Nuevo marcador exacto más probable, ej. 1 - 1 o 24 - 20"),
            "adjustedPick" to Schema.string(description = "Nueva recomendación principal o mercado de valor ajustado al escenario en español"),
            "confidenceLevel" to Schema.enumeration(
                values = listOf("Alta", "Media-Alta", "Media", "Especulativa"),
                description = "Nivel de confianza de la recalibración"
            ),
            "impactSummary" to Schema.string(description = "Explicación táctica y estadística en 2-3 oraciones de cómo y por qué cambian las probabilidades"),
            "keyShifts" to Schema.array(
                items = Schema.string(),
                description = "Lista de 2 a 3 cambios concretos de impacto táctico o estadístico"
            )
        )
    )

    private val whatIfSystemPrompt = content {
        text(
            "Eres un motor cuantitativo de simulación deportiva en tiempo real (Poisson / Gaussiano + análisis táctico). " +
                "Respondes siempre en español claro y preciso. " +
                "Recibes la línea base real de un encuentro y un escenario hipotético ('¿Qué pasaría si...?') como lesión de una figura, tarjeta roja, lluvia intensa o cambio táctico. " +
                "Recalcula de manera coherente y realista todas las probabilidades (homeWinProb + drawProb + awayWinProb = 100), goles/puntos esperados, totales y pick recomendado."
        )
    }

    private fun buildWhatIfConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = whatIfSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val whatIfPrimaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildWhatIfConfig(ThinkingLevel.LOW),
            systemInstruction = whatIfSystemPrompt
        )
    }

    private val whatIfFallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildWhatIfConfig(ThinkingLevel.MINIMAL),
            systemInstruction = whatIfSystemPrompt
        )
    }

    private val teamSummarySchema = Schema.obj(
        properties = mapOf(
            "headline" to Schema.string(description = "Titular breve en español sobre el momento actual del club"),
            "formMomentumBadge" to Schema.enumeration(
                values = listOf("En Racha", "Sólido", "Irregular", "En Alerta"),
                description = "Etiqueta de momento actual del equipo según sus últimos 5 juegos"
            ),
            "summary" to Schema.string(description = "Resumen rápido de 2 a 3 oraciones en español sobre cómo llega el club (racha G-E-G-G-P, goles anotados y recibidos recientes)"),
            "nextMatchOutlook" to Schema.string(description = "Lectura breve en 1-2 oraciones hacia su siguiente compromiso programado (rival, torneo, fecha y localía)"),
            "keyDataPoint" to Schema.string(description = "Un dato numérico concreto extraído directamente de su racha reciente o calendario")
        )
    )

    private val teamSummarySystemPrompt = content {
        text(
            "Eres un analista táctico de fútbol en español. " +
                "Generas resúmenes breves, claros y objetivos sobre cómo llega un club a su próximo partido, " +
                "usando EXCLUSIVAMENTE la racha de últimos 5 juegos (G=Ganado, E=Empatado, P=Perdido), marcadores, goles y calendario programado provistos en el prompt. " +
                "Nunca inventes resultados, lesiones ni noticias externas."
        )
    }

    private fun buildTeamSummaryConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = teamSummarySchema
        maxOutputTokens = 2048
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val teamSummaryPrimaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildTeamSummaryConfig(ThinkingLevel.LOW),
            systemInstruction = teamSummarySystemPrompt
        )
    }

    private val teamSummaryFallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildTeamSummaryConfig(ThinkingLevel.MINIMAL),
            systemInstruction = teamSummarySystemPrompt
        )
    }

    suspend fun analyzeMatch(match: FootballMatch): AiMatchAnalysis {
        val isAmerican = match.sport == SportMode.AMERICAN_FOOTBALL
        val recentNews = runCatching {
            withTimeout(4_500L) { rssNewsRepository.fetchRecentMatchHeadlines(match) }
        }.getOrDefault(emptyList())

        val promptText = if (isAmerican) {
            buildAmericanFootballPrompt(match, recentNews)
        } else {
            buildPromptForMatch(match, recentNews)
        }

        val groundedModel = if (isAmerican) americanGroundedPrimaryModel else groundedPrimaryModel
        val standardPrimary = if (isAmerican) americanPrimaryModel else primaryModel
        val standardFallback = if (isAmerican) americanFallbackModel else fallbackModel

        suspend fun executeAnalysis(model: GenerativeModel): AiMatchAnalysis {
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
            return parseAnalysisJson(raw, match, recentNews)
        }

        // First try Google Search Grounding; if unavailable, unsupported with JSON schema, or rejected on free tier,
        // automatically fall back without failing to standard ungrounded free Flash models enriched with ESPN RSS news.
        try {
            return withTimeout(GROUNDED_TIMEOUT_MS) { executeAnalysis(groundedModel) }
        } catch (e: CancellationException) {
            if (e is TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                Log.w(TAG, "Grounded search analysis timed out; falling back seamlessly to standard Flash + RSS")
            } else {
                throw e
            }
        } catch (e: Exception) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg) {
                throw e
            }
            Log.w(TAG, "Google Search Grounding unavailable or rejected (${e.javaClass.simpleName}: ${e.message}); using standard Flash + RSS fallback")
        }

        return runWithFallback(
            primary = standardPrimary,
            fallback = standardFallback
        ) { model ->
            executeAnalysis(model)
        }
    }

    suspend fun analyzePlayerProjection(
        match: FootballMatch,
        player: FeaturedPlayerSummary
    ): AiPlayerProjection {
        val promptText = buildPlayerProjectionPrompt(match, player)
        return runWithFallback(
            primary = playerPrimaryModel,
            fallback = playerFallbackModel
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(promptText).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            val raw = buffer.toString().trim()
            if (raw.isBlank()) {
                throw EmptyAiResponseException("El modelo devolvió una respuesta vacía para el jugador.")
            }
            parsePlayerProjectionJson(raw, player)
        }
    }

    suspend fun streamMatchChatAnswer(
        match: FootballMatch,
        history: List<MatchChatMessage>,
        question: String,
        onPartialText: suspend (String) -> Unit
    ): String {
        val contextTurn = buildMatchContextSummary(match)
        val chatHistory = buildList {
            add(content("user") { text("Contexto oficial del partido para esta conversación:\n$contextTurn") })
            add(
                content("model") {
                    text(
                        "Listo. Tengo las estadísticas, probabilidades y jugadores de " +
                            "${match.homeTeam.shortName} vs ${match.awayTeam.shortName}. ¿Qué quieres consultar?"
                    )
                }
            )
            history.takeLast(8).forEach { msg ->
                if (msg.text.isNotBlank()) {
                    add(content(if (msg.isUser) "user" else "model") { text(msg.text) })
                }
            }
        }
        return runWithFallback(
            primary = chatPrimaryModel,
            fallback = chatFallbackModel
        ) { model ->
            onPartialText("")
            val chat = model.startChat(history = chatHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(question).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onPartialText(buffer.toString())
                }
            }
            val finalText = buffer.toString().trim()
            if (finalText.isBlank()) {
                throw EmptyAiResponseException("La IA no devolvió respuesta para tu pregunta.")
            }
            finalText
        }
    }

    suspend fun simulateWhatIfScenario(
        match: FootballMatch,
        scenario: String
    ): WhatIfSimulationResult {
        val promptText = buildWhatIfPrompt(match, scenario)
        return runWithFallback(
            primary = whatIfPrimaryModel,
            fallback = whatIfFallbackModel
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(promptText).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            val raw = buffer.toString().trim()
            if (raw.isBlank()) {
                throw EmptyAiResponseException("El simulador no recibió respuesta del modelo.")
            }
            parseWhatIfJson(raw, match, scenario)
        }
    }

    suspend fun generateFavoriteTeamSummary(calendar: FavoriteTeamCalendarData): FavoriteTeamAiSummary {
        val promptText = buildTeamCalendarPrompt(calendar)
        return runWithFallback(
            primary = teamSummaryPrimaryModel,
            fallback = teamSummaryFallbackModel
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(promptText).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            val raw = buffer.toString().trim()
            if (raw.isBlank()) {
                throw EmptyAiResponseException("El modelo devolvió un resumen vacío para el club.")
            }
            parseTeamSummaryJson(raw, calendar)
        }
    }

    private fun buildTeamCalendarPrompt(calendar: FavoriteTeamCalendarData): String {
        val sb = StringBuilder()
        sb.appendLine("Club analizado: ${calendar.team.name} (${calendar.team.shortName})")
        if (calendar.streakDisplay.isNotBlank()) {
            sb.appendLine("Racha últimos ${calendar.recentMatches.size} juegos (del más antiguo al más reciente): ${calendar.streakDisplay} (G=Ganado, E=Empatado, P=Perdido)")
            sb.appendLine("Promedio goles últimos juegos: ${calendar.avgGoalsFor} GF/p | ${calendar.avgGoalsAgainst} GC/p")
        } else {
            sb.appendLine("Racha reciente: Sin partidos finalizados recientes reportados en la API.")
        }
        if (calendar.recentMatches.isNotEmpty()) {
            sb.appendLine("Detalle últimos juegos:")
            calendar.recentMatches.forEach { rm ->
                val venueTag = if (rm.isHome) "Local" else "Visita"
                sb.appendLine("- ${rm.dateDisplay} [$venueTag • ${rm.competitionName.ifBlank { "Liga" }}]: ${rm.resultLetter} ${rm.teamGoals}-${rm.opponentGoals} vs ${rm.opponentName}")
            }
        }
        if (calendar.upcomingMatches.isNotEmpty()) {
            sb.appendLine("Próximos compromisos programados:")
            calendar.upcomingMatches.forEachIndexed { idx, fx ->
                val rival = if (fx.isHome) fx.awayTeamName else fx.homeTeamName
                val cond = if (fx.isHome) "Local" else "Visita"
                val stage = if (fx.stageLabel.isNotBlank()) " • ${fx.stageLabel}" else ""
                sb.appendLine("${idx + 1}. ${fx.localDateDisplay} ${fx.localTimeDisplay} | ${fx.leagueName}$stage | $cond vs $rival")
            }
        } else {
            sb.appendLine("Próximos compromisos: Sin fechas programadas disponibles en la API.")
        }
        sb.appendLine("Genera un resumen rápido en español sobre cómo llega ${calendar.team.shortName} a su siguiente compromiso usando únicamente estos datos.")
        return sb.toString()
    }

    private fun parseTeamSummaryJson(
        raw: String,
        calendar: FavoriteTeamCalendarData
    ): FavoriteTeamAiSummary {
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

        val summary = cleanStr("summary")
        if (summary.isBlank()) {
            throw EmptyAiResponseException("El resumen del club llegó incompleto.")
        }

        return FavoriteTeamAiSummary(
            headline = cleanStr("headline", "Momento de ${calendar.team.shortName}"),
            formMomentumBadge = cleanStr("formMomentumBadge", "Sólido"),
            summary = summary,
            nextMatchOutlook = cleanStr("nextMatchOutlook", "Enfocado en su próximo compromiso oficial."),
            keyDataPoint = cleanStr(
                "keyDataPoint",
                if (calendar.streakDisplay.isNotBlank()) "Racha: ${calendar.streakDisplay}" else "Calendario activo"
            )
        )
    }

    private fun parsePlayerProjectionJson(raw: String, player: FeaturedPlayerSummary): AiPlayerProjection {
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

        val signalsArr = json.optJSONArray("keySignals")
        val keySignals = if (signalsArr != null) {
            (0 until signalsArr.length()).mapNotNull { idx ->
                signalsArr.optString(idx).trim()
                    .takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
            }
        } else emptyList()

        val summary = cleanStr("analysisSummary")
        val headline = cleanStr("headline", "Proyección Individual: ${player.shortName}")
        if (summary.isBlank() && keySignals.isEmpty()) {
            throw EmptyAiResponseException("La proyección individual llegó incompleta.")
        }

        return AiPlayerProjection(
            headline = headline,
            projectedStatLine = cleanStr("projectedStatLine", "Impacto ofensivo/defensivo equilibrado"),
            propSuggestion = cleanStr("propSuggestion", "Participación activa en el duelo"),
            confidenceLevel = cleanStr("confidenceLevel", "Media"),
            analysisSummary = summary.ifBlank { headline },
            keySignals = keySignals,
            riskNote = cleanStr("riskNote", "Sujeto a confirmación de titularidad y minutos en cancha.")
        )
    }

    suspend fun analyzeTop3Comparison(
        match: FootballMatch,
        pairs: List<Top3PlayerPair>
    ): Top3ComparisonAiResult {
        val promptText = buildTop3ComparisonPrompt(match, pairs)
        return runWithFallback(
            primary = top3PrimaryModel,
            fallback = top3FallbackModel
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(promptText).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            val raw = buffer.toString().trim()
            if (raw.isBlank()) {
                throw EmptyAiResponseException("El modelo devolvió vacía la comparativa Top 3.")
            }
            parseTop3ComparisonJson(raw, pairs)
        }
    }

    private fun buildTop3ComparisonPrompt(
        match: FootballMatch,
        pairs: List<Top3PlayerPair>
    ): String {
        val sb = StringBuilder()
        val isAmerican = match.sport == SportMode.AMERICAN_FOOTBALL
        sb.appendLine("Partido (${if (isAmerican) "Fútbol Americano" else "Fútbol Soccer"}): ${match.homeTeam.name} (Local) vs ${match.awayTeam.name} (Visitante) • ${match.leagueName}")

        val homeDefInfo = buildString {
            match.homeStanding?.let { st ->
                val ga = if (st.played > 0) String.format(Locale.US, "%.1f", st.goalsAgainst.toDouble() / st.played) else "-"
                append("Pos #${st.rank}, concede $ga/p (${st.goalsAgainst} en ${st.played} PJ)")
            }
            match.homeRecentForm?.takeIf { it.matches.isNotEmpty() }?.let { rf ->
                if (isNotEmpty()) append(" • ")
                append("Últ. ${rf.matches.size}J: racha ${rf.formString}, recibe ${rf.avgGoalsConceded}/p")
            }
        }.ifBlank { "Sin datos defensivos extendidos" }

        val awayDefInfo = buildString {
            match.awayStanding?.let { st ->
                val ga = if (st.played > 0) String.format(Locale.US, "%.1f", st.goalsAgainst.toDouble() / st.played) else "-"
                append("Pos #${st.rank}, concede $ga/p (${st.goalsAgainst} en ${st.played} PJ)")
            }
            match.awayRecentForm?.takeIf { it.matches.isNotEmpty() }?.let { rf ->
                if (isNotEmpty()) append(" • ")
                append("Últ. ${rf.matches.size}J: racha ${rf.formString}, recibe ${rf.avgGoalsConceded}/p")
            }
        }.ifBlank { "Sin datos defensivos extendidos" }

        sb.appendLine("Defensa Local (${match.homeTeam.shortName}): $homeDefInfo")
        sb.appendLine("Defensa Visitante (${match.awayTeam.shortName}): $awayDefInfo")
        sb.appendLine("Duelos cara a cara Top 3:")

        pairs.forEach { pair ->
            val hm = Top3MatchupBuilder.extractCompactMetrics(pair.homePlayer, match.sport)
            val am = Top3MatchupBuilder.extractCompactMetrics(pair.awayPlayer, match.sport)
            sb.appendLine(
                "Duelo ${pair.duelIndex}: " +
                    "[LOCAL ${pair.homePlayer.name} (${pair.homePlayer.position}, #${pair.homePlayer.jersey.ifBlank { "-" }}): ${hm.recentFormLabel}, ${hm.primaryStatLabel} ${hm.primaryStatValue}, ${hm.secondaryLine}, ${hm.volumeLine}] " +
                    "VS " +
                    "[VISITA ${pair.awayPlayer.name} (${pair.awayPlayer.position}, #${pair.awayPlayer.jersey.ifBlank { "-" }}): ${am.recentFormLabel}, ${am.primaryStatLabel} ${am.primaryStatValue}, ${am.secondaryLine}, ${am.volumeLine}]"
            )
        }
        sb.appendLine("Calcula para los ${pairs.size} duelos la probabilidad comparativa (homeImpactProb + awayImpactProb = 100) de destacar / anotar / superar línea según la debilidad defensiva del rival y la racha reciente.")
        return sb.toString()
    }

    private fun parseTop3ComparisonJson(
        raw: String,
        pairs: List<Top3PlayerPair>
    ): Top3ComparisonAiResult {
        val cleaned = if (raw.startsWith("{")) {
            raw
        } else {
            val start = raw.indexOf('{')
            val end = raw.lastIndexOf('}')
            if (start >= 0 && end > start) raw.substring(start, end + 1) else raw
        }
        val json = JSONObject(cleaned)
        val headline = json.optString("summaryHeadline").trim()
            .takeIf { it.isNotBlank() && !it.equals("null", true) }
            ?: "Ventajas clave detectadas por TactiQ AI"

        val arr = json.optJSONArray("duels")
        val parsedByIdx = mutableMapOf<Int, Top3DuelAiInsight>()
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val dIdx = obj.optInt("duelIndex", i)
                val pair = pairs.getOrNull(dIdx) ?: continue
                val rawH = obj.optInt("homeImpactProb", pair.baselineInsight.homeImpactProb).coerceIn(15, 85)
                val rawA = obj.optInt("awayImpactProb", 100 - rawH).coerceIn(15, 85)
                val sum = (rawH + rawA).coerceAtLeast(1)
                val normH = ((rawH * 100.0) / sum).roundToInt().coerceIn(15, 85)
                val normA = 100 - normH
                val side = obj.optString("winningSide").trim().uppercase().let {
                    if (it in setOf("HOME", "AWAY", "EVEN")) it
                    else when {
                        normH >= 53 -> "HOME"
                        normA >= 53 -> "AWAY"
                        else -> "EVEN"
                    }
                }
                val badge = obj.optString("standoutBadge").trim()
                    .takeIf { it.isNotBlank() && !it.equals("null", true) }
                    ?: pair.baselineInsight.standoutBadge
                val rationale = obj.optString("rationale").trim()
                    .takeIf { it.isNotBlank() && !it.equals("null", true) }
                    ?: pair.baselineInsight.rationale

                parsedByIdx[dIdx] = Top3DuelAiInsight(
                    duelIndex = dIdx,
                    homePlayerId = pair.homePlayer.id,
                    awayPlayerId = pair.awayPlayer.id,
                    homeImpactProb = normH,
                    awayImpactProb = normA,
                    standoutBadge = badge,
                    winningSide = side,
                    rationale = rationale
                )
            }
        }

        val finalDuels = pairs.map { pair ->
            parsedByIdx[pair.duelIndex] ?: pair.baselineInsight
        }
        return Top3ComparisonAiResult(
            summaryHeadline = headline,
            duels = finalDuels,
            isAiGenerated = parsedByIdx.isNotEmpty()
        )
    }

    private fun buildPlayerProjectionPrompt(
        match: FootballMatch,
        player: FeaturedPlayerSummary
    ): String {
        val sb = StringBuilder()
        val isAmerican = match.sport == SportMode.AMERICAN_FOOTBALL || player.sport == SportMode.AMERICAN_FOOTBALL
        val isGoalkeeper = player.position.uppercase() in setOf("POR", "GK", "G")
        val recent5 = player.recentMatches.take(5)
        val opponentName = if (player.isHome) match.awayTeam.name else match.homeTeam.name
        val teamStanding = if (player.isHome) match.homeStanding else match.awayStanding
        val oppStanding = if (player.isHome) match.awayStanding else match.homeStanding

        sb.appendLine("Genera una proyección estadística individual previa para este jugador:")
        sb.appendLine("Jugador: ${player.name} (#${player.jersey.ifBlank { "-" }}, Posición: ${player.position.ifBlank { "JUG" }}, Edad: ${if (player.age > 0) "${player.age} años" else "N/D"})")
        sb.appendLine("Equipo: ${player.teamName} (${if (player.isHome) "Local" else "Visitante"}) vs Rival: $opponentName")
        sb.appendLine("Competición: ${match.leagueName} • Estado del partido: ${match.status.name} (${match.statusDetail})")

        if (isAmerican) {
            val posGroup = player.americanPosGroup()
            val gCount = recent5.size.coerceAtLeast(1)
            val denom = gCount.toDouble()
            fun fmt1(v: Double) = String.format(Locale.US, "%.1f", v)

            when (posGroup) {
                AmericanFootballPosGroup.QB -> {
                    val passYds = if (recent5.isNotEmpty()) recent5.sumOf { it.passingYards } else player.seasonPassingYards
                    val passTd = if (recent5.isNotEmpty()) recent5.sumOf { it.passingTouchdowns } else player.seasonPassingTouchdowns
                    val ints = if (recent5.isNotEmpty()) recent5.sumOf { it.interceptions } else player.seasonInterceptions
                    val cmp = if (recent5.isNotEmpty()) recent5.sumOf { it.completions } else player.seasonCompletions
                    val att = if (recent5.isNotEmpty()) recent5.sumOf { it.passAttempts } else player.seasonPassAttempts
                    val compPct = if (att > 0) (cmp * 100.0 / att) else 0.0
                    sb.appendLine("Rol: Quarterback (QB). Proyecta específicamente Yardas por pase, Pases de TD, Intercepciones (INT) y % de pases completos.")
                    sb.appendLine(
                        "Acumulado últimos ${recent5.size} juegos: $passYds yds pase (${fmt1(passYds / denom)} yds/juego), " +
                            "$passTd TD (${fmt1(passTd / denom)}/juego), $ints INT (${fmt1(ints / denom)}/juego), " +
                            "$cmp/$att completos (${fmt1(compPct)}%)."
                    )
                }

                AmericanFootballPosGroup.SKILL_OFFENSE -> {
                    val rushYds = if (recent5.isNotEmpty()) recent5.sumOf { it.rushingYards } else player.seasonRushingYards
                    val recYds = if (recent5.isNotEmpty()) recent5.sumOf { it.receivingYards } else player.seasonReceivingYards
                    val recs = if (recent5.isNotEmpty()) recent5.sumOf { it.receptions } else player.seasonReceptions
                    val tds = if (recent5.isNotEmpty()) recent5.sumOf { it.touchdowns } else player.seasonTouchdowns
                    sb.appendLine("Rol: Ataque (${player.position} - RB/WR/TE). Proyecta específicamente Yardas terrestres, Yardas por recepción, Recepciones totales y Touchdowns.")
                    sb.appendLine(
                        "Acumulado últimos ${recent5.size} juegos: $rushYds yds terrestres (${fmt1(rushYds / denom)}/juego), " +
                            "$recYds yds por recepción (${fmt1(recYds / denom)}/juego), $recs recepciones (${fmt1(recs / denom)}/juego), " +
                            "$tds TD (${fmt1(tds / denom)}/juego)."
                    )
                }

                AmericanFootballPosGroup.DEFENSE -> {
                    val sacks = if (recent5.isNotEmpty()) recent5.sumOf { it.sacks } else player.seasonSacks
                    val tackles = if (recent5.isNotEmpty()) recent5.sumOf { it.tackles } else player.seasonTackles
                    val ints = if (recent5.isNotEmpty()) recent5.sumOf { it.interceptions } else player.seasonInterceptions
                    sb.appendLine("Rol: Defensiva (${player.position}). Proyecta específicamente Capturas al QB (Sacks), Tacleadas totales e Intercepciones (INT).")
                    sb.appendLine(
                        "Acumulado últimos ${recent5.size} juegos: ${fmt1(sacks)} sacks (${fmt1(sacks / denom)}/juego), " +
                            "$tackles tacleadas totales (${fmt1(tackles / denom)}/juego), $ints intercepciones (${fmt1(ints / denom)}/juego)."
                    )
                }

                AmericanFootballPosGroup.SPECIAL_OTHER -> {
                    sb.appendLine("Estadísticas recientes (${recent5.size} juegos): ${player.seasonTackles} tacleadas, ${player.seasonTouchdowns} TD.")
                }
            }
        } else if (isGoalkeeper) {
            val savesTotal = recent5.sumOf { it.saves }
            val avgSaves = if (recent5.isNotEmpty()) savesTotal.toDouble() / recent5.size else 0.0
            val cleanSheets = recent5.count { it.isCleanSheet }
            val conceded = recent5.sumOf { it.goalsConceded }
            sb.appendLine(
                "Rendimiento reciente (últimos ${recent5.size} juegos - Portero): " +
                    "Atajadas totales $savesTotal (${String.format(Locale.US, "%.1f", avgSaves)} ataj/partido), " +
                    "Porterías a cero: $cleanSheets/${recent5.size}, Goles recibidos registrados: $conceded."
            )
            sb.appendLine("Temporada completa: ${player.seasonAppearances} PJ, ${player.seasonSaves} atajadas totales.")
        } else {
            val rShots = recent5.sumOf { it.shots }
            val rShotsTarget = recent5.sumOf { it.shotsOnTarget }
            val rGoals = recent5.sumOf { it.goals }
            val rAssists = recent5.sumOf { it.assists }
            sb.appendLine(
                "Rendimiento reciente (últimos ${recent5.size} juegos): " +
                    "Tiros totales $rShots, Tiros al arco $rShotsTarget, Goles $rGoals, Asistencias $rAssists."
            )
            sb.appendLine(
                "Temporada completa: ${player.seasonAppearances} PJ, ${player.seasonGoals} goles, " +
                    "${player.seasonAssists} asistencias, ${player.seasonShots} tiros totales (${player.seasonShotsOnTarget} al arco), ${player.seasonFouls} faltas."
            )
        }

        if (recent5.isNotEmpty()) {
            sb.appendLine("Detalle partido a partido reciente:")
            recent5.forEach { line ->
                val loc = if (line.isHomeMatch) "vs" else "@"
                if (isAmerican) {
                    val detail = when (resolveAmericanPosGroup(player.position, line)) {
                        AmericanFootballPosGroup.QB ->
                            "${line.passingYards} yds pase, ${line.passingTouchdowns} TD pase, ${line.interceptions} INT, ${line.completions}/${line.passAttempts} (${String.format(Locale.US, "%.1f", line.completionPct)}% comp.)"
                        AmericanFootballPosGroup.SKILL_OFFENSE ->
                            "${line.rushingYards} yds terr., ${line.receivingYards} yds rec., ${line.receptions} recep., ${line.touchdowns} TD"
                        AmericanFootballPosGroup.DEFENSE ->
                            "${line.sacks} sacks, ${line.tackles} tacleadas, ${line.interceptions} INT"
                        AmericanFootballPosGroup.SPECIAL_OTHER ->
                            "${line.tackles} tacleadas, ${line.touchdowns} TD"
                    }
                    sb.appendLine("- $loc ${line.opponentName} (${line.matchScoreDisplay.ifBlank { "-" }}): $detail")
                } else if (isGoalkeeper) {
                    sb.appendLine("- $loc ${line.opponentName} (${line.matchScoreDisplay}): ${line.saves} atajadas, portería a cero=${line.isCleanSheet}, titular=${line.starter}")
                } else {
                    sb.appendLine("- $loc ${line.opponentName} (${line.matchScoreDisplay}): ${line.goals} G, ${line.assists} A, ${line.shots} tiros (${line.shotsOnTarget} al arco), titular=${line.starter}")
                }
            }
        }

        val p = match.prediction
        if (isAmerican) {
            sb.appendLine("Contexto del encuentro: Proyección ${match.homeTeam.shortName} ${p.expectedHomeGoals} pts vs ${p.expectedAwayGoals} pts ${match.awayTeam.shortName}. Probabilidades: ${p.homeWinProb}% / ${p.awayWinProb}%.")
        } else {
            sb.appendLine("Contexto del encuentro: xG/Proyección ${match.homeTeam.shortName} ${p.expectedHomeGoals} vs ${p.expectedAwayGoals} ${match.awayTeam.shortName}. Probabilidades 1X2: ${p.homeWinProb}% / ${p.drawProb}% / ${p.awayWinProb}%.")
        }
        teamStanding?.let { s ->
            sb.appendLine("Tabla del equipo: Pos #${s.rank}, ${String.format(Locale.US, "%.2f", s.goalsForPerGame)} a favor/p, ${String.format(Locale.US, "%.2f", s.goalsAgainstPerGame)} en contra/p.")
        }
        oppStanding?.let { s ->
            sb.appendLine("Tabla del rival: Pos #${s.rank}, ${String.format(Locale.US, "%.2f", s.goalsForPerGame)} a favor/p, ${String.format(Locale.US, "%.2f", s.goalsAgainstPerGame)} en contra/p.")
        }
        return sb.toString()
    }

    private fun buildMatchContextSummary(match: FootballMatch): String {
        val base = if (match.sport == SportMode.AMERICAN_FOOTBALL) {
            buildAmericanFootballPrompt(match)
        } else {
            buildPromptForMatch(match)
        }
        val sb = StringBuilder(base)
        val homeRoster = (match.featuredPlayers.filter { it.isHome } + match.homePlayers)
            .distinctBy { it.id }
            .take(5)
        val awayRoster = (match.featuredPlayers.filter { !it.isHome } + match.awayPlayers)
            .distinctBy { it.id }
            .take(5)
        if (homeRoster.isNotEmpty()) {
            sb.appendLine(
                "Jugadores clave ${match.homeTeam.shortName}: " +
                    homeRoster.joinToString(", ") { "${it.shortName} (${it.position}, ${it.seasonGoals}G/${it.seasonAssists}A/${it.seasonTouchdowns}TD)" }
            )
        }
        if (awayRoster.isNotEmpty()) {
            sb.appendLine(
                "Jugadores clave ${match.awayTeam.shortName}: " +
                    awayRoster.joinToString(", ") { "${it.shortName} (${it.position}, ${it.seasonGoals}G/${it.seasonAssists}A/${it.seasonTouchdowns}TD)" }
            )
        }
        match.homeLineup?.let { lu ->
            if (lu.formation.isNotBlank()) sb.appendLine("Formación ${match.homeTeam.shortName}: ${lu.formation}")
        }
        match.awayLineup?.let { lu ->
            if (lu.formation.isNotBlank()) sb.appendLine("Formación ${match.awayTeam.shortName}: ${lu.formation}")
        }
        return sb.toString()
    }

    private fun buildWhatIfPrompt(match: FootballMatch, scenario: String): String {
        val isAmerican = match.sport == SportMode.AMERICAN_FOOTBALL
        val p = match.prediction
        val em = p.expandedMarkets
        val sb = StringBuilder()
        sb.appendLine("SIMULACIÓN DE ESCENARIO HIPOTÉTICO ('¿Qué pasaría si...?'):")
        sb.appendLine("Escenario planteado por el usuario: \"$scenario\"")
        sb.appendLine()
        sb.appendLine("DATOS BASE ACTUALES DEL ENCUENTRO:")
        sb.appendLine(buildMatchContextSummary(match))
        sb.appendLine()
        if (isAmerican) {
            sb.appendLine(
                "Probabilidades base actuales: Local ${p.homeWinProb}%, Empate ${p.drawProb}%, Visitante ${p.awayWinProb}%, " +
                    "Puntos esperados ${p.expectedHomeGoals}-${p.expectedAwayGoals}, +44.5 Pts ${em.nflTotalOver445Prob}%, Spread Local -3.5 ${em.nflSpreadHomeMinus35Prob}%."
            )
            sb.appendLine("Recalcula todas las métricas asumiendo que este escenario ocurre. Usa drawProb=0 si no aplica empate, overProb para +44.5 Pts y secondaryMarketProb para Spread Local -3.5.")
        } else {
            sb.appendLine(
                "Probabilidades base actuales: Local ${p.homeWinProb}%, Empate ${p.drawProb}%, Visitante ${p.awayWinProb}%, " +
                    "xG ${p.expectedHomeGoals}-${p.expectedAwayGoals}, +2.5 Goles ${p.over25Prob}%, Ambos Marcan ${p.bttsProb}%."
            )
            sb.appendLine("Recalcula todas las métricas asumiendo que este escenario ocurre. Usa overProb para +2.5 Goles y secondaryMarketProb para Ambos Marcan Sí.")
        }
        return sb.toString()
    }

    private fun parseWhatIfJson(
        raw: String,
        match: FootballMatch,
        scenario: String
    ): WhatIfSimulationResult {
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

        val isAmerican = match.sport == SportMode.AMERICAN_FOOTBALL
        val basePred = match.prediction
        var homeProb = json.optInt("homeWinProb", basePred.homeWinProb).coerceIn(1, 98)
        var drawProb = if (isAmerican) 0 else json.optInt("drawProb", basePred.drawProb).coerceIn(1, 90)
        var awayProb = json.optInt("awayWinProb", basePred.awayWinProb).coerceIn(1, 98)

        val total = homeProb + drawProb + awayProb
        if (total != 100 && total > 0) {
            val hNorm = ((homeProb * 100.0) / total).roundToInt().coerceIn(1, 98)
            val dNorm = if (isAmerican) 0 else ((drawProb * 100.0) / total).roundToInt().coerceIn(1, 98 - hNorm)
            val aNorm = (100 - hNorm - dNorm).coerceIn(1, 98)
            homeProb = hNorm
            drawProb = dNorm
            awayProb = 100 - homeProb - drawProb
            if (awayProb < 1) {
                awayProb = 1
                homeProb = (100 - drawProb - awayProb).coerceAtLeast(1)
            }
        }

        val expHome = json.optDouble("expectedHomeScore", basePred.expectedHomeGoals)
            .let { if (it.isNaN() || it < 0.0) basePred.expectedHomeGoals else it }
            .coerceIn(0.1, if (isAmerican) 65.0 else 8.0)
        val expAway = json.optDouble("expectedAwayScore", basePred.expectedAwayGoals)
            .let { if (it.isNaN() || it < 0.0) basePred.expectedAwayGoals else it }
            .coerceIn(0.1, if (isAmerican) 65.0 else 8.0)

        val defaultOver = if (isAmerican) basePred.expandedMarkets.nflTotalOver445Prob else basePred.over25Prob
        val defaultSecondary = if (isAmerican) basePred.expandedMarkets.nflSpreadHomeMinus35Prob else basePred.bttsProb
        val overProb = json.optInt("overProb", defaultOver).coerceIn(1, 99)
        val secondaryProb = json.optInt("secondaryMarketProb", defaultSecondary).coerceIn(1, 99)

        val shiftsArr = json.optJSONArray("keyShifts")
        val keyShifts = if (shiftsArr != null) {
            (0 until shiftsArr.length()).mapNotNull { idx ->
                shiftsArr.optString(idx).trim()
                    .takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
            }
        } else emptyList()

        val impactSummary = cleanStr("impactSummary")
        if (impactSummary.isBlank() && keyShifts.isEmpty()) {
            throw EmptyAiResponseException("La simulación llegó incompleta.")
        }

        return WhatIfSimulationResult(
            scenarioTitle = cleanStr("scenarioTitle", scenario.take(48)),
            scenarioDescription = scenario,
            homeWinProb = homeProb,
            drawProb = drawProb,
            awayWinProb = awayProb,
            expectedHomeScore = (expHome * 100.0).roundToInt() / 100.0,
            expectedAwayScore = (expAway * 100.0).roundToInt() / 100.0,
            overProb = overProb,
            secondaryMarketProb = secondaryProb,
            adjustedScoreline = cleanStr("adjustedScoreline", basePred.topScoreline),
            adjustedPick = cleanStr("adjustedPick", basePred.recommendedMarket),
            confidenceLabel = cleanStr("confidenceLevel", "Media"),
            impactSummary = impactSummary.ifBlank { "Probabilidades recalibradas según el escenario hipotético." },
            keyShifts = keyShifts
        )
    }

    private fun parseAnalysisJson(
        raw: String,
        match: FootballMatch,
        recentNews: List<RssNewsHeadline> = emptyList()
    ): AiMatchAnalysis {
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

        val detectedArr = json.optJSONArray("detectedNewsFactors")
        val parsedDetected = if (detectedArr != null) {
            (0 until detectedArr.length()).mapNotNull { idx ->
                detectedArr.optString(idx).trim()
                    .takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
            }.take(3)
        } else emptyList()

        val fallbackDetected = buildList {
            if (parsedDetected.isEmpty()) {
                recentNews.take(2).forEach { news ->
                    add("${news.matchedTeam}: ${news.title} (${news.ageLabel})")
                }
                val injHighlights = (match.homeInjuries.take(2).map {
                    "Baja ${match.homeTeam.shortName}: ${it.playerName} (${it.status.label})"
                } + match.awayInjuries.take(2).map {
                    "Baja ${match.awayTeam.shortName}: ${it.playerName} (${it.status.label})"
                })
                injHighlights.take(3 - size).forEach { add(it) }
                if (isEmpty()) {
                    val injNote = cleanStr("injuriesImpactNote")
                    if (injNote.isNotBlank()) add(injNote)
                }
            }
        }.take(3)
        val detectedKeyNewsFactors = if (parsedDetected.isNotEmpty()) parsedDetected else fallbackDetected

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

        val isAmerican = match.sport == SportMode.AMERICAN_FOOTBALL
        val basePred = match.prediction
        var cHome = json.optInt("calibratedHomeWinProb", basePred.homeWinProb).coerceIn(1, 98)
        var cDraw = if (isAmerican) 0 else json.optInt("calibratedDrawProb", basePred.drawProb).coerceIn(1, 90)
        var cAway = json.optInt("calibratedAwayWinProb", basePred.awayWinProb).coerceIn(1, 98)
        val total1x2 = cHome + cDraw + cAway
        if (total1x2 != 100 && total1x2 > 0) {
            val hNorm = ((cHome * 100.0) / total1x2).roundToInt().coerceIn(1, 98)
            val dNorm = if (isAmerican) 0 else ((cDraw * 100.0) / total1x2).roundToInt().coerceIn(1, 98 - hNorm)
            cHome = hNorm
            cDraw = dNorm
            cAway = (100 - cHome - cDraw).coerceAtLeast(1)
            if (cHome + cDraw + cAway != 100) {
                cHome = (100 - cDraw - cAway).coerceAtLeast(1)
            }
        }

        val defaultOver = if (isAmerican) basePred.expandedMarkets.nflTotalOver445Prob else basePred.over25Prob
        val defaultBtts = if (isAmerican) basePred.expandedMarkets.nflSpreadHomeMinus35Prob else basePred.bttsProb
        val cOver25 = json.optInt("calibratedOver25Prob", defaultOver).coerceIn(1, 99)
        val cUnder25 = (100 - cOver25).coerceIn(1, 99)
        val cBtts = json.optInt("calibratedBttsProb", defaultBtts).coerceIn(1, 99)

        val rawConfidence = cleanStr("confidenceLevel", "Medio")
        val normalizedConfidence = when {
            rawConfidence.equals("Alto", true) || rawConfidence.equals("Alta", true) -> "Alto"
            rawConfidence.equals("Bajo", true) || rawConfidence.equals("Baja", true) || rawConfidence.equals("Especulativa", true) -> "Bajo"
            else -> "Medio"
        }

        return AiMatchAnalysis(
            headline = headline,
            recommendedPick = cleanStr("recommendedPick", match.prediction.recommendedMarket),
            confidenceLevel = normalizedConfidence,
            confidenceJustification = cleanStr("confidenceJustification"),
            calibratedHomeWinProb = cHome,
            calibratedDrawProb = cDraw,
            calibratedAwayWinProb = cAway,
            calibratedOver25Prob = cOver25,
            calibratedUnder25Prob = cUnder25,
            calibratedBttsProb = cBtts,
            offensiveDefensiveDiff = cleanStr("offensiveDefensiveDiff"),
            injuriesImpactNote = cleanStr("injuriesImpactNote"),
            goalsCornersTrendNote = cleanStr("goalsCornersTrendNote"),
            projectedScore = cleanStr("projectedScore", match.prediction.topScoreline),
            expectedCorners = cleanStr("expectedCorners"),
            expectedFouls = cleanStr("expectedFouls"),
            tacticalSummary = tacticalSummary.ifBlank { headline },
            keyFactors = keyFactors,
            detectedKeyNewsFactors = detectedKeyNewsFactors,
            marketSuggestions = markets,
            riskWarning = cleanStr("riskWarning"),
            liveMomentumNote = cleanStr("liveMomentumNote")
        )
    }

    private fun buildPromptForMatch(
        match: FootballMatch,
        recentNews: List<RssNewsHeadline> = emptyList()
    ): String {
        val sb = StringBuilder()
        sb.appendLine("Analiza y calibra un pronóstico táctico para este partido de fútbol siguiendo los 4 pasos metodológicos:")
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

        // 1. Posición en tabla
        match.homeStanding?.let { h ->
            sb.appendLine("Tabla Local (${match.homeTeam.shortName}): Pos #${h.rank}, ${h.played} PJ, ${h.wins}G-${h.draws}E-${h.losses}P, GF ${h.goalsFor} (${String.format(Locale.US, "%.2f", h.goalsForPerGame)}/p), GC ${h.goalsAgainst} (${String.format(Locale.US, "%.2f", h.goalsAgainstPerGame)}/p), DG ${h.goalDiff}, Pts ${h.points}")
        } ?: if (match.homeTeam.recordSummary.isNotBlank()) {
            sb.appendLine("Récord Local: ${match.homeTeam.recordSummary}, Forma: ${match.homeTeam.form}")
        } else Unit

        match.awayStanding?.let { a ->
            sb.appendLine("Tabla Visitante (${match.awayTeam.shortName}): Pos #${a.rank}, ${a.played} PJ, ${a.wins}G-${a.draws}E-${a.losses}P, GF ${a.goalsFor} (${String.format(Locale.US, "%.2f", a.goalsForPerGame)}/p), GC ${a.goalsAgainst} (${String.format(Locale.US, "%.2f", a.goalsAgainstPerGame)}/p), DG ${a.goalDiff}, Pts ${a.points}")
        } ?: if (match.awayTeam.recordSummary.isNotBlank()) {
            sb.appendLine("Récord Visitante: ${match.awayTeam.recordSummary}, Forma: ${match.awayTeam.form}")
        } else Unit

        // 2. Rendimiento separado Local vs. Visita (goles anotados/recibidos, tiros al arco y córners)
        match.homeRecentForm?.let { hf ->
            val scores = hf.matches.joinToString(", ") {
                val sotText = if (it.shotsOnTargetFor != null) " [${it.shotsOnTargetFor} al arco]" else ""
                "${it.teamGoals}-${it.opponentGoals} vs ${it.opponentName}$sotText"
            }
            val sotStr = hf.avgShotsOnTargetFor?.let { " | Tiros al arco a favor: $it/p" }.orEmpty() +
                hf.avgShotsOnTargetAgainst?.let { ", recibidos: $it/p" }.orEmpty()
            val corStr = hf.avgCornersFor?.let { " | Córners a favor: $it/p" }.orEmpty()
            sb.appendLine("Últimos ${hf.matches.size} partidos generales Local (${hf.formString}): GF ${hf.avgGoalsScored}/p, GC ${hf.avgGoalsConceded}/p, +2.5 ${hf.over25RatePct}%, BTTS ${hf.bttsRatePct}%$sotStr$corStr. Resultados: $scores")

            hf.homeSplit?.let { hs ->
                val hsSot = hs.avgShotsOnTargetFor?.let { " | Tiros al arco en casa: $it/p a favor" }.orEmpty() +
                    hs.avgShotsOnTargetAgainst?.let { ", $it/p en contra" }.orEmpty()
                val hsCor = hs.avgCornersFor?.let { " | Córners en casa: $it/p" }.orEmpty()
                sb.appendLine("Split LOCAL jugando EN CASA (${hs.matchCount} PJ: ${hs.wins}G-${hs.draws}E-${hs.losses}P): ${hs.avgGoalsFor} GF/p, ${hs.avgGoalsAgainst} GC/p, +2.5 goles ${hs.over25RatePct}%, Ambos Marcan ${hs.bttsRatePct}%, Portería a cero ${hs.cleanSheetRatePct}%$hsSot$hsCor")
            }
        }

        match.awayRecentForm?.let { af ->
            val scores = af.matches.joinToString(", ") {
                val sotText = if (it.shotsOnTargetFor != null) " [${it.shotsOnTargetFor} al arco]" else ""
                "${it.teamGoals}-${it.opponentGoals} vs ${it.opponentName}$sotText"
            }
            val sotStr = af.avgShotsOnTargetFor?.let { " | Tiros al arco a favor: $it/p" }.orEmpty() +
                af.avgShotsOnTargetAgainst?.let { ", recibidos: $it/p" }.orEmpty()
            val corStr = af.avgCornersFor?.let { " | Córners a favor: $it/p" }.orEmpty()
            sb.appendLine("Últimos ${af.matches.size} partidos generales Visitante (${af.formString}): GF ${af.avgGoalsScored}/p, GC ${af.avgGoalsConceded}/p, +2.5 ${af.over25RatePct}%, BTTS ${af.bttsRatePct}%$sotStr$corStr. Resultados: $scores")

            af.awaySplit?.let { aws ->
                val awsSot = aws.avgShotsOnTargetFor?.let { " | Tiros al arco de visita: $it/p a favor" }.orEmpty() +
                    aws.avgShotsOnTargetAgainst?.let { ", $it/p en contra" }.orEmpty()
                val awsCor = aws.avgCornersFor?.let { " | Córners de visita: $it/p" }.orEmpty()
                sb.appendLine("Split VISITANTE jugando FUERA (${aws.matchCount} PJ: ${aws.wins}G-${aws.draws}E-${aws.losses}P): ${aws.avgGoalsFor} GF/p, ${aws.avgGoalsAgainst} GC/p, +2.5 goles ${aws.over25RatePct}%, Ambos Marcan ${aws.bttsRatePct}%, Portería a cero ${aws.cleanSheetRatePct}%$awsSot$awsCor")
            }
        }

        // 3. Historial directo (H2H) de los últimos 5 enfrentamientos
        match.headToHead?.let { h2h ->
            val last5 = h2h.matches.take(5)
            val recentH2h = last5.joinToString("; ") {
                "${it.dateDisplay} (${it.competitionName.ifBlank { "Duelo" }}): ${it.homeTeamName} ${it.homeScore}-${it.awayScore} ${it.awayTeamName}"
            }
            sb.appendLine("Historial Directo H2H (últimos ${last5.size} enfrentamientos): ${match.homeTeam.shortName} ${h2h.homeWins}G - ${h2h.draws}E - ${h2h.awayWins}G ${match.awayTeam.shortName} | Prom. goles ${h2h.avgTotalGoals}/p | +2.5 goles ${h2h.over25RatePct}% | Ambos Marcan ${h2h.bttsRatePct}%. Partidos: $recentH2h")
        } ?: sb.appendLine("Historial Directo H2H: Sin enfrentamientos recientes registrados en la API.")

        // 4. Bajas confirmadas (lesionados y suspendidos cruzados con su peso estadístico en el plantel)
        fun formatInjuries(injuries: List<com.example.data.InjuredPlayerInfo>, roster: List<FeaturedPlayerSummary>): String {
            if (injuries.isEmpty()) return "Ninguna baja reportada en la API oficial"
            return injuries.take(8).joinToString("; ") { inj ->
                val playerStat = roster.firstOrNull { fp ->
                    fp.id == inj.athleteId ||
                        fp.name.equals(inj.playerName, ignoreCase = true) ||
                        fp.shortName.equals(inj.playerName, ignoreCase = true)
                }
                val impactSuffix = if (playerStat != null && (playerStat.seasonGoals > 0 || playerStat.seasonAssists > 0 || playerStat.seasonSaves > 0)) {
                    " [Aporte temp.: ${playerStat.seasonGoals}G, ${playerStat.seasonAssists}A, ${playerStat.seasonSaves} atajadas en ${playerStat.seasonAppearances} PJ]"
                } else ""
                "${inj.playerName} (${inj.position.ifBlank { "JUG" }} • ${inj.status.label}: ${inj.reason})$impactSuffix"
            }
        }
        sb.appendLine("Bajas/Lesionados/Suspendidos ${match.homeTeam.shortName}: ${formatInjuries(match.homeInjuries, match.homePlayers)}")
        sb.appendLine("Bajas/Lesionados/Suspendidos ${match.awayTeam.shortName}: ${formatInjuries(match.awayInjuries, match.awayPlayers)}")

        if (recentNews.isNotEmpty()) {
            sb.appendLine("Noticias RSS recientes de ESPN (últimas 48 horas sobre los equipos):")
            recentNews.forEach { news ->
                val descSuffix = if (news.description.isNotBlank()) " — ${news.description}" else ""
                sb.appendLine("- [${news.ageLabel} • ${news.sourceLabel} • ${news.matchedTeam}] ${news.title}$descSuffix")
            }
        } else {
            sb.appendLine("Noticias RSS recientes ESPN (48h): Sin titulares específicos adicionales en el feed.")
        }

        // 5. Línea matemática Poisson base y métricas en vivo
        val p = match.prediction
        val em = p.expandedMarkets
        sb.appendLine("Modelo Poisson Base -> Prob 1X2: Local ${p.homeWinProb}% | Empate ${p.drawProb}% | Visitante ${p.awayWinProb}%")
        sb.appendLine("xG Esperado: ${p.expectedHomeGoals} vs ${p.expectedAwayGoals} | Más de 2.5 goles: ${p.over25Prob}% | Ambos Marcan: ${p.bttsProb}% | Córners Poisson aprox.: ${em.expectedHomeCorners} vs ${em.expectedAwayCorners} (+8.5: ${em.cornersOver85Prob}%)")

        if (match.stats.isNotEmpty()) {
            sb.appendLine("Estadísticas en vivo/actuales del partido (Local vs Visitante):")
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

        sb.appendLine("Recuerda: entrega porcentajes calibrados coherentes (1X2 sumando 100%, +2.5 goles y Ambos Marcan), nivel de confianza (Alto, Medio o Bajo), justificación y en 'detectedNewsFactors' enumera 2 a 3 noticias recientes o bajas reales que influyeron en los porcentajes.")
        return sb.toString()
    }

    private fun buildAmericanFootballPrompt(
        match: FootballMatch,
        recentNews: List<RssNewsHeadline> = emptyList()
    ): String {
        val sb = StringBuilder()
        sb.appendLine("Analiza y calibra un pronóstico táctico para este partido de fútbol americano siguiendo los 4 pasos metodológicos:")
        sb.appendLine("Competición: ${match.leagueName}")
        if (match.stageLabel.isNotBlank()) {
            sb.appendLine("Fase / Ronda: ${match.stageLabel}")
        }
        sb.appendLine("Local: ${match.homeTeam.name} (Récord ${match.homeTeam.recordSummary.ifBlank { "N/D" }}) | Visitante: ${match.awayTeam.name} (Récord ${match.awayTeam.recordSummary.ifBlank { "N/D" }})")
        if (match.spreadLine.isNotBlank() || match.overUnderLine.isNotBlank()) {
            sb.appendLine("Líneas de referencia del mercado: Spread ${match.spreadLine.ifBlank { "N/D" }} | Total ${match.overUnderLine.ifBlank { "N/D" }}")
        }
        sb.appendLine("Estado: ${match.status.name} (${match.statusDetail})")
        if (match.status != MatchStatus.PRE) {
            val qHome = if (match.homeTeam.quarterScores.isNotEmpty()) " [Q: ${match.homeTeam.quarterScores.joinToString("-")}]" else ""
            val qAway = if (match.awayTeam.quarterScores.isNotEmpty()) " [Q: ${match.awayTeam.quarterScores.joinToString("-")}]" else ""
            sb.appendLine("Marcador actual: ${match.homeTeam.shortName} ${match.homeTeam.score ?: 0}$qHome - ${match.awayTeam.score ?: 0}$qAway ${match.awayTeam.shortName}")
        }
        match.gridironSituation?.let { sit ->
            if (sit.downDistanceText.isNotBlank() || sit.lastPlayText.isNotBlank()) {
                sb.appendLine("Situación en emparrillado: ${sit.downDistanceText} (${sit.yardLineDisplay}) • Zona Roja: ${sit.isRedZone} • ${sit.lastPlayText}")
            }
        }
        if (match.venue.isNotBlank()) sb.appendLine("Estadio: ${match.venue}")

        match.homeStanding?.let { h ->
            sb.appendLine("Tabla Local (${match.homeTeam.shortName}): Pos #${h.rank}, ${h.wins}G-${h.losses}P-${h.draws}E, PF ${h.goalsFor} (${String.format(Locale.US, "%.1f", h.goalsForPerGame)} pts/p), PC ${h.goalsAgainst} (${String.format(Locale.US, "%.1f", h.goalsAgainstPerGame)} pts/p)")
        }
        match.awayStanding?.let { a ->
            sb.appendLine("Tabla Visitante (${match.awayTeam.shortName}): Pos #${a.rank}, ${a.wins}G-${a.losses}P-${a.draws}E, PF ${a.goalsFor} (${String.format(Locale.US, "%.1f", a.goalsForPerGame)} pts/p), PC ${a.goalsAgainst} (${String.format(Locale.US, "%.1f", a.goalsAgainstPerGame)} pts/p)")
        }

        match.homeRecentForm?.let { hf ->
            val scores = hf.matches.joinToString(", ") { "${it.teamGoals}-${it.opponentGoals} vs ${it.opponentName}" }
            sb.appendLine("Últimos ${hf.matches.size} juegos Local (${hf.formString}): PF ${hf.avgGoalsScored} pts/p, PC ${hf.avgGoalsConceded} pts/p. Resultados: $scores")
            hf.homeSplit?.let { hs ->
                sb.appendLine("Split Local en CASA (${hs.matchCount} PJ: ${hs.wins}G-${hs.losses}P): ${hs.avgGoalsFor} PF/p, ${hs.avgGoalsAgainst} PC/p")
            }
        }
        match.awayRecentForm?.let { af ->
            val scores = af.matches.joinToString(", ") { "${it.teamGoals}-${it.opponentGoals} vs ${it.opponentName}" }
            sb.appendLine("Últimos ${af.matches.size} juegos Visitante (${af.formString}): PF ${af.avgGoalsScored} pts/p, PC ${af.avgGoalsConceded} pts/p. Resultados: $scores")
            af.awaySplit?.let { aws ->
                sb.appendLine("Split Visitante FUERA (${aws.matchCount} PJ: ${aws.wins}G-${aws.losses}P): ${aws.avgGoalsFor} PF/p, ${aws.avgGoalsAgainst} PC/p")
            }
        }

        match.headToHead?.let { h2h ->
            val last5 = h2h.matches.take(5)
            val recentH2h = last5.joinToString("; ") {
                "${it.dateDisplay}: ${it.homeTeamName} ${it.homeScore}-${it.awayScore} ${it.awayTeamName}"
            }
            sb.appendLine("Historial Cara a Cara (últimos ${last5.size}): ${match.homeTeam.shortName} ${h2h.homeWins}G - ${h2h.awayWins}G ${match.awayTeam.shortName}, Prom. puntos totales ${h2h.avgTotalGoals}. Duelos: $recentH2h")
        }

        fun formatNflInjuries(injuries: List<com.example.data.InjuredPlayerInfo>, roster: List<FeaturedPlayerSummary>): String {
            if (injuries.isEmpty()) return "Sin bajas médicas reportadas en la API oficial"
            return injuries.take(10).joinToString("; ") { inj ->
                val stat = roster.firstOrNull { fp ->
                    fp.id == inj.athleteId ||
                        fp.name.equals(inj.playerName, ignoreCase = true) ||
                        fp.shortName.equals(inj.playerName, ignoreCase = true)
                }
                val suffix = if (stat != null && (stat.seasonTouchdowns > 0 || stat.seasonPassingYards > 0 || stat.seasonRushingYards > 0 || stat.seasonReceivingYards > 0 || stat.seasonSacks > 0)) {
                    " [Aporte temp.: ${stat.seasonPassingYards} yds pase, ${stat.seasonRushingYards} yds acarreo, ${stat.seasonReceivingYards} yds rec, ${stat.seasonTouchdowns} TD, ${stat.seasonSacks} sacks]"
                } else ""
                "${inj.playerName} (${inj.position.ifBlank { "JUG" }} • ${inj.status.label}: ${inj.reason})$suffix"
            }
        }
        sb.appendLine("Reporte Médico / Lesionados ${match.homeTeam.shortName}: ${formatNflInjuries(match.homeInjuries, match.homePlayers)}")
        sb.appendLine("Reporte Médico / Lesionados ${match.awayTeam.shortName}: ${formatNflInjuries(match.awayInjuries, match.awayPlayers)}")

        val p = match.prediction
        val em = p.expandedMarkets
        sb.appendLine("Modelo Gaussiano Base -> Moneyline: Local ${p.homeWinProb}% | Visitante ${p.awayWinProb}%")
        sb.appendLine("Puntos Proyectados: ${p.expectedHomeGoals} vs ${p.expectedAwayGoals} | +44.5 Pts: ${em.nflTotalOver445Prob}% | Spread Local -3.5: ${em.nflSpreadHomeMinus35Prob}%")

        if (match.stats.isNotEmpty()) {
            val aerialKeys = setOf("netPassingYards", "yardsPerPass", "completionAttempts", "rushingYards", "yardsPerRushAttempt", "totalYards")
            val situKeys = setOf("thirdDownEff", "fourthDownEff", "redZoneAttempts", "redZoneEfficiency", "turnovers", "turnOverDifferential", "interceptions", "fumblesLost")
            val aerialStats = match.stats.filter { it.key in aerialKeys }
            val situationalStats = match.stats.filter { it.key in situKeys }
            val otherStats = match.stats.filter { it.key !in aerialKeys && it.key !in situKeys }

            if (aerialStats.isNotEmpty()) {
                sb.appendLine("Eficiencia Aérea vs. Terrestre (${match.homeTeam.shortName} vs ${match.awayTeam.shortName}):")
                aerialStats.forEach { st -> sb.appendLine("- ${st.label}: ${st.homeDisplay} vs ${st.awayDisplay}") }
            }
            if (situationalStats.isNotEmpty()) {
                sb.appendLine("Efectividad 3er Down, Zona Roja y Diferencial de Turnovers (${match.homeTeam.shortName} vs ${match.awayTeam.shortName}):")
                situationalStats.forEach { st -> sb.appendLine("- ${st.label}: ${st.homeDisplay} vs ${st.awayDisplay}") }
            }
            if (otherStats.isNotEmpty()) {
                sb.appendLine("Otras métricas del partido/equipo:")
                otherStats.forEach { st -> sb.appendLine("- ${st.label}: ${st.homeDisplay} vs ${st.awayDisplay}") }
            }
        }

        if (match.events.isNotEmpty()) {
            sb.appendLine("Jugadas y anotaciones recientes:")
            match.events.take(8).forEach { ev ->
                val side = if (ev.isHome) match.homeTeam.shortName else match.awayTeam.shortName
                sb.appendLine("- ${ev.minuteDisplay} [$side] ${ev.playerName} ${ev.detailText}")
            }
        }

        if (recentNews.isNotEmpty()) {
            sb.appendLine("Noticias RSS recientes de ESPN (últimas 48 horas sobre NFL / equipos):")
            recentNews.forEach { news ->
                val descSuffix = if (news.description.isNotBlank()) " — ${news.description}" else ""
                sb.appendLine("- [${news.ageLabel} • ${news.sourceLabel} • ${news.matchedTeam}] ${news.title}$descSuffix")
            }
        } else {
            sb.appendLine("Noticias RSS recientes ESPN (48h): Sin titulares adicionales en el feed.")
        }

        sb.appendLine("Evalúa obligatoriamente: (a) eficiencia aérea vs. terrestre en 'offensiveDefensiveDiff', (b) reporte de jugadores lesionados por posición en 'injuriesImpactNote', (c) efectividad en 3ra oportunidad, Zona Roja y diferencial de turnovers en 'goalsCornersTrendNote'. Llena 'expectedCorners' con Castigos y Yardas proyectadas, 'expectedFouls' con Turnovers estimados, 'projectedScore' con marcador probable, calibratedDrawProb=0, calibratedOver25Prob para +44.5 Pts, calibratedBttsProb para Spread Local -3.5 y 'detectedNewsFactors' con 2 a 3 bajas o noticias reales influyentes.")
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

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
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
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private class EmptyAiResponseException(message: String) : IllegalStateException(message)
}
