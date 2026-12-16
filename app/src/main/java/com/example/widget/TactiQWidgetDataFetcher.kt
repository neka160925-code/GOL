package com.example.widget

import android.content.Context
import android.util.Log
import com.example.data.AlertPreferences
import com.example.data.AmericanFootballRepository
import com.example.data.DateFilterOption
import com.example.data.FootballMatch
import com.example.data.FootballRepository
import com.example.data.MatchStatus
import com.example.data.SportMode
import com.example.data.SupportedLeagues
import com.example.data.local.FavoritesPreferencesRepository
import com.example.data.network.TactiQNetworkClient
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first

object TactiQWidgetDataFetcher {
    private const val TAG = "TactiQWidgetFetcher"

    private val FEATURED_FALLBACK_SLUGS = listOf(
        "fifa.intercontinental",
        "uefa.champions",
        "mex.1",
        "esp.1",
        "eng.1",
        "ita.1",
        "ger.1",
        "fra.1",
        "uefa.europa",
        "conmebol.libertadores",
        "concacaf.champions"
    )

    suspend fun fetchBestWidgetSnapshot(context: Context): TactiQWidgetSnapshot {
        val appContext = context.applicationContext
        TactiQNetworkClient.init(appContext)

        val prefs = runCatching {
            FavoritesPreferencesRepository(appContext).preferencesFlow.first()
        }.getOrElse { AlertPreferences() }

        val footballRepo = FootballRepository()
        val americanRepo = AmericanFootballRepository()

        val favoriteSoccerSlugs = buildList {
            prefs.favoriteLeagueSlugs
                .filter { it.isNotBlank() && it != "all" && SupportedLeagues.sportOf(it) == SportMode.SOCCER }
                .forEach { add(it) }
            prefs.favoriteTeamsMeta
                .map { it.leagueSlug }
                .filter { it.isNotBlank() && it != "all" && SupportedLeagues.sportOf(it) == SportMode.SOCCER }
                .forEach { add(it) }
        }.distinct()

        val favoriteAmericanSlugs = buildList {
            prefs.favoriteLeagueSlugs
                .filter { it in SupportedLeagues.AMERICAN_SLUGS }
                .forEach { add(it) }
            prefs.favoriteTeamsMeta
                .map { it.leagueSlug }
                .filter { it in SupportedLeagues.AMERICAN_SLUGS }
                .forEach { add(it) }
        }.distinct()

        val soccerSlugsToQuery = (favoriteSoccerSlugs + FEATURED_FALLBACK_SLUGS)
            .distinct()
            .take(18)

        val todayMatches = runCatching {
            coroutineScope {
                val soccerToday = async {
                    footballRepo.fetchMatchesForLeagueSlugs(soccerSlugsToQuery, DateFilterOption.TODAY)
                }
                val americanToday = async {
                    if (favoriteAmericanSlugs.isNotEmpty()) {
                        americanRepo.fetchWatchedScoreboardsToday(favoriteAmericanSlugs.toSet())
                    } else {
                        emptyList()
                    }
                }
                (soccerToday.await() + americanToday.await()).distinctBy { it.id }
            }
        }.onFailure { err ->
            Log.w(TAG, "Error consultando partidos de hoy para widget: ${err.message}")
        }.getOrDefault(emptyList())

        val nowMs = System.currentTimeMillis()
        var best = pickBestMatch(todayMatches, prefs, nowMs)

        // Si no hay partido EN VIVO ni próximo hoy (o si hay favoritos sin partido hoy), consultar Mañana
        val needTomorrow = best == null ||
            (best.status == MatchStatus.POST) ||
            (prefs.favoriteTeamIds.isNotEmpty() && !isFavoriteTeamMatch(best, prefs) && best.status != MatchStatus.LIVE)

        if (needTomorrow) {
            val tomorrowSlugs = if (favoriteSoccerSlugs.isNotEmpty()) {
                (favoriteSoccerSlugs + FEATURED_FALLBACK_SLUGS).distinct().take(12)
            } else {
                FEATURED_FALLBACK_SLUGS
            }
            val tomorrowMatches = runCatching {
                footballRepo.fetchMatchesForLeagueSlugs(tomorrowSlugs, DateFilterOption.TOMORROW)
            }.getOrDefault(emptyList())

            val combined = (todayMatches + tomorrowMatches).distinctBy { it.id }
            best = pickBestMatch(combined, prefs, nowMs) ?: best
        }

        val updatedText = TactiQWidgetStore.nowClock()
        if (best == null) {
            return TactiQWidgetSnapshot(
                hasMatch = false,
                leagueName = "TactiQ AI",
                lastUpdatedText = updatedText,
                emptySubtitle = if (prefs.favoriteTeamIds.isNotEmpty()) {
                    "Sin partidos hoy ni mañana para tus favoritos"
                } else {
                    "Sin partidos programados ahora · Toca para abrir"
                }
            )
        }

        // Si el partido seleccionado está EN VIVO, enriquecer con summary?event=... fresco (sin caché)
        val enriched = if (best.status == MatchStatus.LIVE) {
            runCatching {
                if (best.sport == SportMode.AMERICAN_FOOTBALL) {
                    americanRepo.fetchMatchDetail(best.leagueSlug, best.id, forceRefresh = true)
                } else {
                    footballRepo.fetchMatchDetail(best.leagueSlug, best.id, forceRefresh = true)
                }
            }.getOrNull() ?: best
        } else {
            best
        }

        return TactiQWidgetSnapshot.fromMatch(
            match = enriched,
            isFavoriteTeam = isFavoriteTeamMatch(enriched, prefs),
            nowTimeText = updatedText
        )
    }

    private fun isFavoriteTeamMatch(match: FootballMatch, prefs: AlertPreferences): Boolean {
        return match.homeTeam.id in prefs.favoriteTeamIds || match.awayTeam.id in prefs.favoriteTeamIds
    }

    private fun pickBestMatch(
        matches: List<FootballMatch>,
        prefs: AlertPreferences,
        nowMs: Long
    ): FootballMatch? {
        if (matches.isEmpty()) return null

        val leagueOrder = SupportedLeagues.TOP_GLOBAL_SLUGS.withIndex().associate { it.value to it.index }
        fun leagueRank(slug: String): Int = leagueOrder[slug] ?: 999

        val liveMatches = matches.filter { it.status == MatchStatus.LIVE }
        if (liveMatches.isNotEmpty()) {
            // 1. Equipo favorito EN VIVO
            liveMatches.filter { isFavoriteTeamMatch(it, prefs) }
                .minByOrNull { leagueRank(it.leagueSlug) }
                ?.let { return it }
            // 2. Liga favorita EN VIVO
            liveMatches.filter { it.leagueSlug in prefs.favoriteLeagueSlugs }
                .minByOrNull { leagueRank(it.leagueSlug) }
                ?.let { return it }
            // 3. Partido destacado del día EN VIVO
            return liveMatches.minByOrNull { leagueRank(it.leagueSlug) }
        }

        val upcoming = matches.filter {
            it.status == MatchStatus.PRE && (it.dateEpochMs <= 0L || it.dateEpochMs >= nowMs - 20L * 60_000L)
        }
        if (upcoming.isNotEmpty()) {
            val sortUpcoming = compareBy<FootballMatch>(
                { if (it.dateEpochMs > 0L) it.dateEpochMs else Long.MAX_VALUE },
                { leagueRank(it.leagueSlug) }
            )
            // 4. Próximo partido de equipo favorito
            upcoming.filter { isFavoriteTeamMatch(it, prefs) }
                .sortedWith(sortUpcoming)
                .firstOrNull()
                ?.let { return it }
            // 5. Próximo partido de liga favorita
            upcoming.filter { it.leagueSlug in prefs.favoriteLeagueSlugs }
                .sortedWith(sortUpcoming)
                .firstOrNull()
                ?.let { return it }
            // 6. Próximo partido destacado del día
            return upcoming.sortedWith(sortUpcoming).firstOrNull()
        }

        // 7. Último finalizado (favorito primero, luego destacado)
        val finished = matches.filter { it.status == MatchStatus.POST }
        return finished.filter { isFavoriteTeamMatch(it, prefs) }
            .maxByOrNull { it.dateEpochMs }
            ?: finished.minByOrNull { leagueRank(it.leagueSlug) }
            ?: matches.firstOrNull()
    }
}
