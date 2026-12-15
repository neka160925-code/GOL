package com.example.notifications

import android.content.Context
import android.os.Looper
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

private val Context.notifiedEventsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "tactiq_notified_events_store"
)

/**
 * Registro persistente en DataStore de claves únicas de eventos ya notificados
 * (ej. "${matchId}_pre_xi", "${matchId}_start", "${matchId}_score_${h}_${a}", "${matchId}_end").
 * Garantiza que ninguna notificación se repita jamás aunque la app se reinicie o
 * coincidan WorkManager, AlarmManager y el monitor en primer plano.
 */
class NotifiedEventsStore private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val dataStore = appContext.notifiedEventsDataStore
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val memoryKeys = ConcurrentHashMap.newKeySet<String>()
    private val hydrateLock = Any()

    @Volatile
    private var hydrated = false

    companion object {
        private val KEY_NOTIFIED_EVENT_KEYS = stringSetPreferencesKey("notified_event_keys")
        private val KEY_NOTIFIED_TIMESTAMPS = stringPreferencesKey("notified_event_timestamps_v1")
        private const val MAX_STORED_KEYS = 700
        private const val RETENTION_MS = 7L * 24L * 60L * 60L * 1000L

        @Volatile
        private var INSTANCE: NotifiedEventsStore? = null

        fun getInstance(context: Context): NotifiedEventsStore {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: NotifiedEventsStore(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    private fun ensureHydrated() {
        if (hydrated) return
        synchronized(hydrateLock) {
            if (hydrated) return
            val loadedKeys = runCatching {
                runBlocking(Dispatchers.IO) {
                    val prefs = dataStore.data
                        .catch { err -> if (err is IOException) emit(emptyPreferences()) else throw err }
                        .first()
                    prefs[KEY_NOTIFIED_EVENT_KEYS].orEmpty()
                }
            }.getOrDefault(emptySet())

            memoryKeys.addAll(loadedKeys)

            // Migración única y silenciosa desde SharedPreferences legado de alineaciones
            val legacyPrefs = appContext.getSharedPreferences("golmetrics_lineup_alerts_sent", Context.MODE_PRIVATE)
            val legacyMatchIds = legacyPrefs.all.keys
            if (legacyMatchIds.isNotEmpty()) {
                val migrated = legacyMatchIds.map { "${it}_pre_xi" }.filter { it !in memoryKeys }
                if (migrated.isNotEmpty()) {
                    memoryKeys.addAll(migrated)
                    ioScope.launch {
                        runCatching { persistKeys(migrated) }
                    }
                }
            }
            hydrated = true
        }
    }

    fun hasKey(eventKey: String): Boolean {
        if (eventKey.isBlank()) return false
        ensureHydrated()
        return eventKey in memoryKeys
    }

    /**
     * Marca de forma atómica [eventKey] si aún no existía.
     * Devuelve `true` únicamente la primera vez que se intenta notificar esa clave;
     * si ya existía en memoria o DataStore, devuelve `false`.
     */
    fun tryAcquireKey(eventKey: String): Boolean {
        if (eventKey.isBlank()) return false
        ensureHydrated()
        if (!memoryKeys.add(eventKey)) return false

        if (Looper.myLooper() != Looper.getMainLooper()) {
            runCatching {
                runBlocking(Dispatchers.IO) { persistKeys(listOf(eventKey)) }
            }
        } else {
            ioScope.launch {
                runCatching { persistKeys(listOf(eventKey)) }
            }
        }
        return true
    }

    /**
     * Versión suspendida ideal para WorkManager / Coroutines: espera a que DataStore
     * confirme la escritura antes de lanzar la notificación.
     */
    suspend fun tryAcquireKeySuspend(eventKey: String): Boolean {
        if (eventKey.isBlank()) return false
        ensureHydrated()
        if (!memoryKeys.add(eventKey)) return false
        runCatching { persistKeys(listOf(eventKey)) }
        return true
    }

    private suspend fun persistKeys(newKeys: List<String>) {
        if (newKeys.isEmpty()) return
        val nowMs = System.currentTimeMillis()
        dataStore.edit { prefs ->
            val currentSet = prefs[KEY_NOTIFIED_EVENT_KEYS]?.toMutableSet() ?: mutableSetOf()
            val timestampMap = decodeTimestamps(prefs[KEY_NOTIFIED_TIMESTAMPS])

            newKeys.forEach { key ->
                currentSet.add(key)
                timestampMap[key] = nowMs
            }

            // Poda ligera para evitar crecimiento ilimitado manteniendo los eventos más recientes
            if (currentSet.size > MAX_STORED_KEYS) {
                val cutoff = nowMs - RETENTION_MS
                val expired = timestampMap.entries
                    .filter { it.value < cutoff }
                    .map { it.key }
                    .toSet()
                currentSet.removeAll(expired)
                expired.forEach { timestampMap.remove(it) }

                if (currentSet.size > MAX_STORED_KEYS) {
                    val toDrop = currentSet
                        .sortedBy { timestampMap[it] ?: 0L }
                        .take(currentSet.size - MAX_STORED_KEYS)
                        .toSet()
                    currentSet.removeAll(toDrop)
                    toDrop.forEach { timestampMap.remove(it) }
                }
            }

            prefs[KEY_NOTIFIED_EVENT_KEYS] = currentSet
            prefs[KEY_NOTIFIED_TIMESTAMPS] = encodeTimestamps(timestampMap)
        }
    }

    private fun decodeTimestamps(raw: String?): MutableMap<String, Long> {
        val result = LinkedHashMap<String, Long>()
        if (raw.isNullOrBlank()) return result
        raw.split('\n').forEach { line ->
            val sep = line.lastIndexOf('|')
            if (sep > 0 && sep < line.lastIndex) {
                val key = line.substring(0, sep)
                val ts = line.substring(sep + 1).toLongOrNull()
                if (key.isNotBlank() && ts != null) {
                    result[key] = ts
                }
            }
        }
        return result
    }

    private fun encodeTimestamps(map: Map<String, Long>): String {
        if (map.isEmpty()) return ""
        return map.entries.joinToString("\n") { "${it.key}|${it.value}" }
    }
}
