package com.example.data

import androidx.compose.runtime.Immutable

@Immutable
data class LeagueMatchGroup(
    val leagueSlug: String,
    val leagueInfo: LeagueInfo,
    val isPinned: Boolean,
    val hasLive: Boolean,
    val hasActiveOrUpcoming: Boolean,
    val matches: List<FootballMatch>
)

@Immutable
data class PrecomputedMatchesDay(
    val dateOption: DateFilterOption,
    val favoriteMatches: List<FootballMatch> = emptyList(),
    val activeAndUpcomingGroups: List<LeagueMatchGroup> = emptyList(),
    val finishedGroups: List<LeagueMatchGroup> = emptyList(),
    val finishedCount: Int = 0
)

@Immutable
data class GlobalSearchDayGroup(
    val dateOption: DateFilterOption,
    val totalMatchesCount: Int,
    val leagueGroups: List<LeagueMatchGroup>
)

@Immutable
data class MatchesScreenRenderState(
    val days: Map<DateFilterOption, PrecomputedMatchesDay> = emptyMap(),
    val searchUpcomingGroups: List<LeagueMatchGroup> = emptyList(),
    val globalSearchDayGroups: List<GlobalSearchDayGroup> = emptyList(),
    val globalSearchTotalMatches: Int = 0,
    val matchdayTeamIds: Set<String> = emptySet(),
    val liveCount: Int = 0,
    val next2HoursCount: Int = 0
)

private val CATALOG_SLUGS: Set<String> by lazy {
    (SupportedLeagues.LEAGUES + SupportedLeagues.AMERICAN_LEAGUES).map { it.slug }.toSet()
}

private val GLOBAL_ORDER_INDEX: Map<String, Int> by lazy {
    SupportedLeagues.TOP_GLOBAL_SLUGS.withIndex().associate { (index, slug) -> slug to index }
}

/**
 * Reutiliza la misma instancia exacta de [FootballMatch] cuando el marcador, minuto,
 * estado, eventos y métricas de renderizado no han cambiado entre refrescos.
 * Esto permite que Compose salte recomposiciones en O(1) por igualdad referencial.
 */
fun reuseUnchangedMatchInstances(
    previous: List<FootballMatch>,
    incoming: List<FootballMatch>
): List<FootballMatch> {
    if (previous.isEmpty() || incoming.isEmpty()) return incoming
    val previousById = HashMap<String, FootballMatch>(previous.size * 2)
    for (item in previous) {
        if (item.id.isNotBlank()) {
            previousById[item.id] = item
        }
    }
    var anyChanged = incoming.size != previous.size
    val merged = ArrayList<FootballMatch>(incoming.size)
    for (i in incoming.indices) {
        val fresh = incoming[i]
        val existing = if (fresh.id.isNotBlank()) previousById[fresh.id] else null
        val chosen = if (existing != null && existing.hasSameRenderSnapshot(fresh)) {
            existing
        } else {
            anyChanged = true
            fresh
        }
        if (!anyChanged && i < previous.size && previous[i] !== chosen) {
            anyChanged = true
        }
        merged.add(chosen)
    }
    return if (!anyChanged) previous else merged
}

fun FootballMatch.hasSameRenderSnapshot(other: FootballMatch): Boolean {
    if (this === other) return true
    if (id != other.id) return false
    if (status != other.status) return false
    if (currentMinute != other.currentMinute) return false
    if (clockDisplay != other.clockDisplay) return false
    if (statusDetail != other.statusDetail) return false
    if (homeTeam.score != other.homeTeam.score) return false
    if (awayTeam.score != other.awayTeam.score) return false
    if (localTimeDisplay != other.localTimeDisplay) return false
    if (localDateDisplay != other.localDateDisplay) return false
    if (leagueSlug != other.leagueSlug || leagueName != other.leagueName) return false
    if (homeTeam.quarterScores != other.homeTeam.quarterScores) return false
    if (awayTeam.quarterScores != other.awayTeam.quarterScores) return false
    if (events.size != other.events.size) return false
    if (events.lastOrNull()?.id != other.events.lastOrNull()?.id) return false
    if (stats.size != other.stats.size) return false
    if (stats != other.stats) return false
    if (penaltyShootout != other.penaltyShootout) return false
    if (gridironSituation != other.gridironSituation) return false
    if (homeLineup != other.homeLineup || awayLineup != other.awayLineup) return false
    if (homeRecentForm != other.homeRecentForm || awayRecentForm != other.awayRecentForm) return false
    if (prediction != other.prediction) return false
    if (venue != other.venue || isNeutralSite != other.isNeutralSite) return false
    if (broadcastChannels != other.broadcastChannels) return false
    if (stageLabel != other.stageLabel || isKnockoutStage != other.isKnockoutStage) return false
    return true
}

/**
 * Agrupa y ordena encuentros por liga fuera del hilo de UI (Dispatchers.Default).
 */
fun buildLeagueMatchGroups(
    matches: List<FootballMatch>,
    favoriteLeagueSlugs: Set<String>
): List<LeagueMatchGroup> {
    if (matches.isEmpty()) return emptyList()
    val distinctMatches = matches.distinctBy {
        it.id.ifBlank { "${it.leagueSlug}_${it.homeTeam.id}_${it.awayTeam.id}_${it.dateEpochMs}" }
    }

    fun resolveGroupKey(match: FootballMatch): String {
        val rawSlug = match.leagueSlug.trim()
        if (rawSlug.isNotBlank() && !rawSlug.equals("all", ignoreCase = true)) {
            return rawSlug
        }
        val cleanName = match.leagueName.trim().takeIf {
            it.isNotBlank() &&
                !it.equals("Todas las Ligas", ignoreCase = true) &&
                !it.equals("ALL", ignoreCase = true)
        }
        if (cleanName != null) {
            val hint = "${cleanName.lowercase()} ${match.stageLabel.lowercase()}"
            return when {
                "intercontinental" in hint || "challenger" in hint -> "fifa.intercontinental"
                "derbi de las am" in hint || "derby of the americas" in hint -> "fifa.derby_americas"
                "mundial de clubes" in hint || "club world cup" in hint -> "fifa.cwc"
                else -> "ext_${cleanName.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')}"
            }
        }
        return "ext_internacional"
    }

    val grouped = distinctMatches.groupBy(::resolveGroupKey)
    return grouped.entries.map { (slug, leagueMatches) ->
        val realMatchLeagueName = leagueMatches.firstNotNullOfOrNull { m ->
            m.leagueName.trim().takeIf {
                it.isNotBlank() &&
                    !it.equals("Todas las Ligas", ignoreCase = true) &&
                    !it.equals("ALL", ignoreCase = true)
            }
        }
        val info = if (slug in CATALOG_SLUGS) {
            SupportedLeagues.bySlug(slug)
        } else {
            val safeTitle = realMatchLeagueName ?: "Fútbol Internacional"
            LeagueInfo(
                slug = slug,
                name = safeTitle,
                shortName = safeTitle,
                region = "Internacional",
                category = LeagueCategory.INTERNATIONAL,
                sport = leagueMatches.firstOrNull()?.sport ?: SportMode.SOCCER
            )
        }
        val sortedMatches = leagueMatches.sortedWith(
            compareBy<FootballMatch>(
                {
                    when (it.status) {
                        MatchStatus.LIVE -> 0
                        MatchStatus.PRE -> 1
                        MatchStatus.POST -> 2
                    }
                },
                { it.dateEpochMs },
                { it.dateIso },
                { it.homeTeam.shortName }
            )
        )
        LeagueMatchGroup(
            leagueSlug = slug,
            leagueInfo = info,
            isPinned = slug in favoriteLeagueSlugs,
            hasLive = sortedMatches.any { it.status == MatchStatus.LIVE },
            hasActiveOrUpcoming = sortedMatches.any { it.status != MatchStatus.POST },
            matches = sortedMatches
        )
    }.sortedWith(
        compareByDescending<LeagueMatchGroup> { it.isPinned }
            .thenByDescending { it.hasLive }
            .thenByDescending { it.hasActiveOrUpcoming }
            .thenBy { GLOBAL_ORDER_INDEX[it.leagueSlug] ?: Int.MAX_VALUE }
            .thenBy { it.leagueInfo.name }
    )
}
