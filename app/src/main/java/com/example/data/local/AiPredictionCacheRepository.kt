package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.AiMatchAnalysis
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Context.aiPredictionCacheDataStore: DataStore<Preferences> by preferencesDataStore(name = "tactiq_ai_cache")

data class CachedAiAnalysisResult(
    val analysis: AiMatchAnalysis,
    val savedAtEpochMs: Long,
    val savedAtDisplay: String
)

class AiPredictionCacheRepository(private val context: Context) {

    companion object {
        const val AI_CACHE_TTL_MS = 2 * 60 * 60 * 1000L // 2 horas
        private const val MAX_CACHED_ENTRIES = 45
        private const val KEY_PREFIX = "ai_match_"
    }

    private fun entryKey(matchId: String) = stringPreferencesKey("$KEY_PREFIX$matchId")

    suspend fun loadFreshAiAnalysis(
        matchId: String,
        nowMs: Long = System.currentTimeMillis()
    ): CachedAiAnalysisResult? {
        if (matchId.isBlank()) return null
        return runCatching {
            val prefs = context.aiPredictionCacheDataStore.data.first()
            val raw = prefs[entryKey(matchId)].orEmpty()
            if (raw.isBlank()) return@runCatching null
            val decoded = decodeEntry(raw) ?: return@runCatching null
            val ageMs = nowMs - decoded.savedAtEpochMs
            if (decoded.savedAtEpochMs <= 0L || ageMs !in 0 until AI_CACHE_TTL_MS) {
                context.aiPredictionCacheDataStore.edit { mutable ->
                    mutable.remove(entryKey(matchId))
                }
                return@runCatching null
            }
            decoded
        }.getOrNull()
    }

    suspend fun saveAiAnalysis(matchId: String, analysis: AiMatchAnalysis) {
        if (matchId.isBlank()) return
        val nowMs = System.currentTimeMillis()
        runCatching {
            context.aiPredictionCacheDataStore.edit { prefs ->
                prefs[entryKey(matchId)] = encodeEntry(analysis, nowMs)

                // Prune expired or excessive entries to keep DataStore compact
                val allKeys = prefs.asMap().keys.toList()
                val timedKeys = allKeys.mapNotNull { key ->
                    val raw = prefs[key] as? String ?: return@mapNotNull null
                    val savedMs = runCatching { JSONObject(raw).optLong("savedAtMs", 0L) }.getOrDefault(0L)
                    key to savedMs
                }
                timedKeys.forEach { (key, savedMs) ->
                    val age = nowMs - savedMs
                    if (savedMs <= 0L || age !in 0 until AI_CACHE_TTL_MS) {
                        prefs.remove(key)
                    }
                }
                val remaining = timedKeys
                    .filter { (_, savedMs) -> savedMs > 0L && (nowMs - savedMs) in 0 until AI_CACHE_TTL_MS }
                    .sortedByDescending { it.second }
                if (remaining.size > MAX_CACHED_ENTRIES) {
                    remaining.drop(MAX_CACHED_ENTRIES).forEach { (key, _) ->
                        prefs.remove(key)
                    }
                }
            }
        }
    }

    private fun encodeEntry(analysis: AiMatchAnalysis, savedAtMs: Long): String {
        val root = JSONObject().apply {
            put("savedAtMs", savedAtMs)
            put("headline", analysis.headline)
            put("recommendedPick", analysis.recommendedPick)
            put("confidenceLevel", analysis.confidenceLevel)
            put("confidenceJustification", analysis.confidenceJustification)
            put("calibratedHomeWinProb", analysis.calibratedHomeWinProb)
            put("calibratedDrawProb", analysis.calibratedDrawProb)
            put("calibratedAwayWinProb", analysis.calibratedAwayWinProb)
            put("calibratedOver25Prob", analysis.calibratedOver25Prob)
            put("calibratedUnder25Prob", analysis.calibratedUnder25Prob)
            put("calibratedBttsProb", analysis.calibratedBttsProb)
            put("offensiveDefensiveDiff", analysis.offensiveDefensiveDiff)
            put("injuriesImpactNote", analysis.injuriesImpactNote)
            put("goalsCornersTrendNote", analysis.goalsCornersTrendNote)
            put("projectedScore", analysis.projectedScore)
            put("expectedCorners", analysis.expectedCorners)
            put("expectedFouls", analysis.expectedFouls)
            put("tacticalSummary", analysis.tacticalSummary)
            put("keyFactors", JSONArray(analysis.keyFactors))
            put("detectedKeyNewsFactors", JSONArray(analysis.detectedKeyNewsFactors))
            put("marketSuggestions", JSONArray(analysis.marketSuggestions))
            put("riskWarning", analysis.riskWarning)
            put("liveMomentumNote", analysis.liveMomentumNote)
            put("isPostMatchReview", analysis.isPostMatchReview)
            put("postMatchExecutivePoints", JSONArray(analysis.postMatchExecutivePoints))
        }
        return root.toString()
    }

    private fun decodeEntry(raw: String): CachedAiAnalysisResult? {
        return runCatching {
            val obj = JSONObject(raw)
            val savedAtMs = obj.optLong("savedAtMs", 0L)
            val headline = obj.optString("headline")
            val recommendedPick = obj.optString("recommendedPick")
            if (headline.isBlank() && recommendedPick.isBlank()) return@runCatching null

            val analysis = AiMatchAnalysis(
                headline = headline,
                recommendedPick = recommendedPick,
                confidenceLevel = obj.optString("confidenceLevel", "Media"),
                confidenceJustification = obj.optString("confidenceJustification"),
                calibratedHomeWinProb = obj.optInt("calibratedHomeWinProb", 0),
                calibratedDrawProb = obj.optInt("calibratedDrawProb", 0),
                calibratedAwayWinProb = obj.optInt("calibratedAwayWinProb", 0),
                calibratedOver25Prob = obj.optInt("calibratedOver25Prob", 0),
                calibratedUnder25Prob = obj.optInt("calibratedUnder25Prob", 0),
                calibratedBttsProb = obj.optInt("calibratedBttsProb", 0),
                offensiveDefensiveDiff = obj.optString("offensiveDefensiveDiff"),
                injuriesImpactNote = obj.optString("injuriesImpactNote"),
                goalsCornersTrendNote = obj.optString("goalsCornersTrendNote"),
                projectedScore = obj.optString("projectedScore", "-"),
                expectedCorners = obj.optString("expectedCorners"),
                expectedFouls = obj.optString("expectedFouls"),
                tacticalSummary = obj.optString("tacticalSummary"),
                keyFactors = obj.optJSONArray("keyFactors").toStringList(),
                detectedKeyNewsFactors = obj.optJSONArray("detectedKeyNewsFactors").toStringList(),
                marketSuggestions = obj.optJSONArray("marketSuggestions").toStringList(),
                riskWarning = obj.optString("riskWarning"),
                liveMomentumNote = obj.optString("liveMomentumNote"),
                isPostMatchReview = obj.optBoolean("isPostMatchReview", false),
                postMatchExecutivePoints = obj.optJSONArray("postMatchExecutivePoints").toStringList()
            )
            val fmt = SimpleDateFormat("HH:mm", Locale("es", "ES"))
            val savedText = if (savedAtMs > 0L) fmt.format(Date(savedAtMs)) else "reciente"
            CachedAiAnalysisResult(
                analysis = analysis,
                savedAtEpochMs = savedAtMs,
                savedAtDisplay = savedText
            )
        }.getOrNull()
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { idx ->
            optString(idx).takeIf { it.isNotBlank() }
        }
    }
}
