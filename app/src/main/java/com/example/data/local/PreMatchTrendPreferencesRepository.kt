package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.preMatchTrendsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "tactiq_prematch_trends"
)

data class SavedPreMatchTrend(
    val matchId: String,
    val trendCode: String,
    val categoryTag: String,
    val marketName: String,
    val estimatedPct: Int,
    val lineValue: Double = 0.0,
    val hasRichContext: Boolean = false,
    val savedAtEpochMs: Long = 0L
)

class PreMatchTrendPreferencesRepository(private val context: Context) {

    private object Keys {
        val SAVED_TRENDS_JSON = stringPreferencesKey("saved_prematch_trends_json")
    }

    val savedTrendsFlow: Flow<Map<String, SavedPreMatchTrend>> =
        context.preMatchTrendsDataStore.data.map { prefs ->
            parseJson(prefs[Keys.SAVED_TRENDS_JSON].orEmpty())
        }

    /**
     * Persiste en DataStore la tendencia estadística #1 proyectada ANTES del inicio
     * de cada encuentro. Si ya existe una proyección guardada para el partido, solo
     * la refina mientras siga en estado PRE y el nuevo snapshot tenga más contexto real
     * (momios ESPN o racha reciente); nunca sobrescribe una vez iniciado o finalizado.
     */
    suspend fun savePreMatchTrendsBatch(candidates: List<SavedPreMatchTrend>) {
        if (candidates.isEmpty()) return
        context.preMatchTrendsDataStore.edit { prefs ->
            val current = parseJson(prefs[Keys.SAVED_TRENDS_JSON].orEmpty()).toMutableMap()
            var changed = false
            for (item in candidates) {
                if (item.matchId.isBlank() || item.trendCode.isBlank()) continue
                val existing = current[item.matchId]
                if (existing == null) {
                    current[item.matchId] = item
                    changed = true
                } else if (!existing.hasRichContext && item.hasRichContext) {
                    current[item.matchId] = item.copy(savedAtEpochMs = existing.savedAtEpochMs)
                    changed = true
                }
            }
            if (changed) {
                val trimmed = if (current.size > MAX_STORED_TRENDS) {
                    current.values
                        .sortedByDescending { it.savedAtEpochMs }
                        .take(MAX_STORED_TRENDS)
                } else {
                    current.values.toList()
                }
                prefs[Keys.SAVED_TRENDS_JSON] = encodeJson(trimmed)
            }
        }
    }

    private fun parseJson(raw: String): Map<String, SavedPreMatchTrend> {
        if (raw.isBlank()) return emptyMap()
        return runCatching {
            val arr = JSONArray(raw)
            val result = LinkedHashMap<String, SavedPreMatchTrend>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val matchId = obj.optString("matchId").takeIf { it.isNotBlank() } ?: continue
                val trendCode = obj.optString("trendCode").takeIf { it.isNotBlank() } ?: continue
                result[matchId] = SavedPreMatchTrend(
                    matchId = matchId,
                    trendCode = trendCode,
                    categoryTag = obj.optString("categoryTag", "Tendencia"),
                    marketName = obj.optString("marketName"),
                    estimatedPct = obj.optInt("estimatedPct", 50),
                    lineValue = obj.optDouble("lineValue", 0.0),
                    hasRichContext = obj.optBoolean("hasRichContext", false),
                    savedAtEpochMs = obj.optLong("savedAtEpochMs", 0L)
                )
            }
            result
        }.getOrDefault(emptyMap())
    }

    private fun encodeJson(items: List<SavedPreMatchTrend>): String {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("matchId", item.matchId)
                    put("trendCode", item.trendCode)
                    put("categoryTag", item.categoryTag)
                    put("marketName", item.marketName)
                    put("estimatedPct", item.estimatedPct)
                    put("lineValue", item.lineValue)
                    put("hasRichContext", item.hasRichContext)
                    put("savedAtEpochMs", item.savedAtEpochMs)
                }
            )
        }
        return arr.toString()
    }

    companion object {
        private const val MAX_STORED_TRENDS = 280
    }
}
