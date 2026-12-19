package com.example.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.ai.LocalStatisticalFallbackEngine
import com.example.ai.MatchAiRepository
import com.example.data.AMERICAN_DEFENSE_POSITIONS
import com.example.data.AccuracySummaryStats
import com.example.data.AiMatchAnalysis
import com.example.data.AiPlayerProjection
import com.example.data.AlertPreferences
import com.example.data.AmericanFootballPredictionEngine
import com.example.data.AmericanFootballRepository
import com.example.data.BettingMarketOption
import com.example.data.DateFilterOption
import com.example.data.EventKind
import com.example.data.FavoriteTeamAiSummary
import com.example.data.FavoriteTeamCalendarData
import com.example.data.FeaturedPlayerSummary
import com.example.data.FootballMatch
import com.example.data.FootballRepository
import com.example.data.GitHubAppUpdateInfo
import com.example.data.GitHubUpdateRepository
import com.example.data.LeagueCategory
import com.example.data.LeagueInfo
import com.example.data.LeagueTeamOption
import com.example.data.LiveTacticalPulseResult
import com.example.data.MatchChatMessage
import com.example.data.MatchPrediction
import com.example.data.MatchStatus
import com.example.data.ParlayLeg
import com.example.data.PlayerMatchStatLine
import com.example.data.PoissonPredictionEngine
import com.example.data.SportMode
import com.example.data.UpdateCheckOutcome
import com.example.data.WhatIfSimulationResult
import com.example.data.StandingRow
import com.example.data.SupportedLeagues
import com.example.data.TeamLineup
import com.example.data.TeamPlayersOverview
import com.example.data.TeamScheduledFixture
import com.example.data.TeamSummary
import com.example.data.Top3ComparisonAiResult
import com.example.data.Top3MatchupBuilder
import com.example.data.hasConfirmedLineups
import com.example.data.hasConfirmedStarters
import com.example.data.isInPreMatchLineupWindow
import com.example.data.normalizeSearchText
import com.example.data.probabilityFor
import com.example.data.local.AiPredictionCacheRepository
import com.example.data.local.AppUpdatePreferencesRepository
import com.example.data.local.AppUpdatePrefs
import com.example.data.local.FavoritesPreferencesRepository
import com.example.data.local.GolMetricsDatabase
import com.example.data.local.MatchesCacheRepository
import com.example.data.local.PreMatchTrendPreferencesRepository
import com.example.data.local.PredictionHistoryRepository
import com.example.data.local.PredictionRecordEntity
import com.example.data.local.SavedPreMatchTrend
import com.example.data.network.TactiQNetworkClient
import com.example.ui.components.DailyRadarTrendItem
import com.example.ui.components.buildPreMatchTopTrendSnapshot
import com.example.ui.components.computeDailyRadarTrends
import com.example.ui.components.isStrictUpcomingPreMatch
import com.example.notifications.LiveAlertMonitorService
import com.example.notifications.LiveMatchDynamicBarService
import com.example.notifications.MatchAlertNotifier
import com.example.notifications.MatchReminderScheduler
import com.example.notifications.ReminderActionResult
import com.example.widget.TactiQWidgetUpdateWorker
import com.example.update.ApkDownloadProgress
import com.example.update.ApkDownloadStage
import com.example.update.ApkInstallLaunchResult
import com.example.update.ApkUpdateInstaller
import com.example.update.ExistingDownloadInspection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import androidx.compose.runtime.Immutable
import com.example.data.GlobalSearchDayGroup
import com.example.data.LeagueMatchGroup
import com.example.data.MatchesScreenRenderState
import com.example.data.PrecomputedMatchesDay
import com.example.data.buildLeagueMatchGroups
import com.example.data.reuseUnchangedMatchInstances
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

enum class MatchStatusFilter(val label: String) {
    ALL("Todos"),
    FAVORITES("Favoritos"),
    LIVE("En Vivo"),
    NEXT_2_HOURS("Próx. 2h"),
    FINISHED("Resultados"),
    KNOCKOUT("Eliminación"),
    UPCOMING("Próximos")
}

sealed interface AiAnalysisUiState {
    data object Idle : AiAnalysisUiState
    data object Loading : AiAnalysisUiState
    data class Success(
        val analysis: AiMatchAnalysis,
        val isFromCache: Boolean = false,
        val cachedAtDisplay: String = ""
    ) : AiAnalysisUiState
    data class Error(val message: String) : AiAnalysisUiState
}

sealed interface PlayerAiUiState {
    data object Idle : PlayerAiUiState
    data object Loading : PlayerAiUiState
    data class Success(val projection: AiPlayerProjection) : PlayerAiUiState
    data class Error(val message: String) : PlayerAiUiState
}

sealed interface PreMatchScenariosUiState {
    data object Idle : PreMatchScenariosUiState
    data object Loading : PreMatchScenariosUiState
    data class Success(
        val scenarios: List<String>,
        val generatedAt: String
    ) : PreMatchScenariosUiState
    data class Error(val message: String) : PreMatchScenariosUiState
}

sealed interface Top3AiUiState {
    data object Idle : Top3AiUiState
    data object Loading : Top3AiUiState
    data class Success(val result: Top3ComparisonAiResult) : Top3AiUiState
    data class Error(val message: String) : Top3AiUiState
}

sealed interface WhatIfUiState {
    data object Idle : WhatIfUiState
    data object Loading : WhatIfUiState
    data class Success(val result: WhatIfSimulationResult) : WhatIfUiState
    data class Error(val message: String) : WhatIfUiState
}

sealed interface TeamAiSummaryUiState {
    data object Idle : TeamAiSummaryUiState
    data object Loading : TeamAiSummaryUiState
    data class Success(val summary: FavoriteTeamAiSummary) : TeamAiSummaryUiState
    data class Error(val message: String) : TeamAiSummaryUiState
}

sealed interface LiveTacticalUiState {
    data object Idle : LiveTacticalUiState
    data object Loading : LiveTacticalUiState
    data class Success(val reading: LiveTacticalPulseResult) : LiveTacticalUiState
    data class Error(val message: String) : LiveTacticalUiState
}

@Immutable
data class AppUpdateUiState(
    val configuredRepo: String = "",
    val installedVersion: String = BuildConfig.VERSION_NAME,
    val lastDownloadedTag: String = "",
    val availableUpdate: GitHubAppUpdateInfo? = null,
    val downloadProgress: ApkDownloadProgress = ApkDownloadProgress(),
    val isDownloading: Boolean = false,
    val isDialogVisible: Boolean = false,
    val isChecking: Boolean = false,
    val statusMessage: String = ""
)

@Immutable
data class FavoritesCalendarUiState(
    val favoriteTeams: List<LeagueTeamOption> = emptyList(),
    val calendarsByTeamId: Map<String, FavoriteTeamCalendarData> = emptyMap(),
    val aiSummariesByTeamId: Map<String, TeamAiSummaryUiState> = emptyMap(),
    val clubSearchQuery: String = "",
    val clubSearchResults: List<LeagueTeamOption> = emptyList(),
    val isSearchingClubs: Boolean = false,
    val isRefreshingAll: Boolean = false
)

@Immutable
data class MatchesUiState(
    val selectedSport: SportMode = SportMode.SOCCER,
    val selectedLeagueCategory: LeagueCategory = LeagueCategory.ALL,
    val selectedLeagueSlug: String = "all",
    val selectedDateOption: DateFilterOption = DateFilterOption.TODAY,
    val selectedStatusFilter: MatchStatusFilter = MatchStatusFilter.ALL,
    val searchQuery: String = "",
    val matches: List<FootballMatch> = emptyList(),
    val matchesByDate: Map<DateFilterOption, List<FootballMatch>> = emptyMap(),
    val globalSearchMatchesByDate: Map<DateFilterOption, List<FootballMatch>> = emptyMap(),
    val loadingDates: Set<DateFilterOption> = emptySet(),
    val errorByDate: Map<DateFilterOption, String> = emptyMap(),
    val upcomingSearchMatches: List<FootballMatch> = emptyList(),
    val searchMatchedTeams: List<LeagueTeamOption> = emptyList(),
    val searchMatchedPlayers: List<FeaturedPlayerSummary> = emptyList(),
    val isSearchingMatchesAndTeams: Boolean = false,
    val isSearchingPlayers: Boolean = false,
    val isLoadingGlobalSearchDays: Boolean = false,
    val selectedSearchPlayer: FeaturedPlayerSummary? = null,
    val isEnrichingSearchPlayer: Boolean = false,
    val searchPlayerAiStates: Map<String, PlayerAiUiState> = emptyMap(),
    val favoriteTeamIds: Set<String> = emptySet(),
    val favoriteLeagueSlugs: Set<String> = emptySet(),
    val scheduledAlertMatchIds: Set<String> = emptySet(),
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val lastUpdatedText: String = "",
    val isRetryingNetwork: Boolean = false,
    val networkErrorReason: String = "",
    val isShowingCachedData: Boolean = false,
    val cachedDataTimestampText: String = "",
    val loadingQuickPreviewMatchId: String? = null,
    val savedPreMatchTrends: Map<String, SavedPreMatchTrend> = emptyMap()
) {
    private fun isFavoriteMatch(match: FootballMatch): Boolean =
        match.homeTeam.id in favoriteTeamIds ||
            match.awayTeam.id in favoriteTeamIds ||
            match.leagueSlug in favoriteLeagueSlugs

    val isGlobalSearchActive: Boolean
        get() = searchQuery.trim().isNotEmpty()

    fun rawMatchesFor(dateOption: DateFilterOption): List<FootballMatch> =
        matchesByDate[dateOption] ?: if (dateOption == selectedDateOption) matches else emptyList()

    fun isDateLoading(dateOption: DateFilterOption): Boolean =
        dateOption in loadingDates || (dateOption == selectedDateOption && isLoading && dateOption !in matchesByDate)

    fun errorFor(dateOption: DateFilterOption): String? =
        errorByDate[dateOption] ?: if (dateOption == selectedDateOption) errorMessage else null

    private fun matchesGlobalQueryNormalized(match: FootballMatch, normQ: String): Boolean {
        if (normQ.isEmpty()) return true
        val leagueInfo = SupportedLeagues.bySlug(match.leagueSlug)
        return normalizeSearchText(match.homeTeam.name).contains(normQ) ||
            normalizeSearchText(match.homeTeam.shortName).contains(normQ) ||
            normalizeSearchText(match.homeTeam.abbreviation).contains(normQ) ||
            normalizeSearchText(match.awayTeam.name).contains(normQ) ||
            normalizeSearchText(match.awayTeam.shortName).contains(normQ) ||
            normalizeSearchText(match.awayTeam.abbreviation).contains(normQ) ||
            normalizeSearchText(match.leagueName).contains(normQ) ||
            normalizeSearchText(leagueInfo.name).contains(normQ) ||
            normalizeSearchText(leagueInfo.shortName).contains(normQ) ||
            normalizeSearchText(match.stageLabel).contains(normQ)
    }

    private fun sortMatchesForDay(
        list: List<FootballMatch>,
        dateOption: DateFilterOption
    ): List<FootballMatch> {
        return list.sortedWith { a, b ->
            val timeA = a.dateEpochMs
            val timeB = b.dateEpochMs
            val favCmp = isFavoriteMatch(b).compareTo(isFavoriteMatch(a))
            when (dateOption) {
                DateFilterOption.PAST_WEEK -> {
                    val tCmp = if (timeA != timeB) timeB.compareTo(timeA) else b.dateIso.compareTo(a.dateIso)
                    if (tCmp != 0) tCmp else if (favCmp != 0) favCmp else a.leagueName.compareTo(b.leagueName)
                }
                DateFilterOption.YESTERDAY, DateFilterOption.TOMORROW, DateFilterOption.NEXT_DAYS -> {
                    val liveRankA = if (a.status == MatchStatus.LIVE) 0 else 1
                    val liveRankB = if (b.status == MatchStatus.LIVE) 0 else 1
                    when {
                        liveRankA != liveRankB -> liveRankA.compareTo(liveRankB)
                        timeA != timeB -> timeA.compareTo(timeB)
                        a.dateIso != b.dateIso -> a.dateIso.compareTo(b.dateIso)
                        favCmp != 0 -> favCmp
                        else -> a.leagueName.compareTo(b.leagueName)
                    }
                }
                DateFilterOption.TODAY -> {
                    val rankA = when (a.status) {
                        MatchStatus.LIVE -> 0
                        MatchStatus.PRE -> 1
                        MatchStatus.POST -> 2
                    }
                    val rankB = when (b.status) {
                        MatchStatus.LIVE -> 0
                        MatchStatus.PRE -> 1
                        MatchStatus.POST -> 2
                    }
                    when {
                        rankA != rankB -> rankA.compareTo(rankB)
                        a.status == MatchStatus.LIVE -> if (favCmp != 0) favCmp else timeA.compareTo(timeB)
                        a.status == MatchStatus.POST -> if (timeA != timeB) timeB.compareTo(timeA) else favCmp
                        else -> if (timeA != timeB) timeA.compareTo(timeB) else favCmp
                    }
                }
            }
        }
    }

    fun filteredMatchesFor(
        dateOption: DateFilterOption,
        queryOverride: String = searchQuery
    ): List<FootballMatch> {
        val source = rawMatchesFor(dateOption)
        val normQ = normalizeSearchText(queryOverride)
        val nowMs = System.currentTimeMillis()
        val twoHoursMs = 2L * 60L * 60L * 1000L
        val fiveMinGraceMs = 5L * 60L * 1000L
        val filtered = source.filter { match ->
            val isAllSlug = selectedLeagueSlug == "all" || selectedLeagueSlug == "all_american"
            val matchesCategory = if (
                selectedSport == SportMode.SOCCER &&
                isAllSlug &&
                selectedLeagueCategory != LeagueCategory.ALL
            ) {
                SupportedLeagues.categoryOf(match.leagueSlug) == selectedLeagueCategory
            } else {
                true
            }
            val matchesStatus = when (selectedStatusFilter) {
                MatchStatusFilter.ALL -> true
                MatchStatusFilter.FAVORITES -> isFavoriteMatch(match)
                MatchStatusFilter.LIVE -> match.status == MatchStatus.LIVE
                MatchStatusFilter.NEXT_2_HOURS -> {
                    match.status == MatchStatus.PRE &&
                        match.dateEpochMs > 0L &&
                        (match.dateEpochMs - nowMs) in (-fiveMinGraceMs)..twoHoursMs
                }
                MatchStatusFilter.KNOCKOUT -> match.isKnockoutStage
                MatchStatusFilter.UPCOMING -> match.status == MatchStatus.PRE
                MatchStatusFilter.FINISHED -> match.status == MatchStatus.POST
            }
            val matchesQuery = normQ.isEmpty() || matchesGlobalQueryNormalized(match, normQ)
            matchesCategory && matchesStatus && matchesQuery
        }
        return sortMatchesForDay(filtered, dateOption)
    }

    fun globalSearchSections(
        queryOverride: String = searchQuery
    ): List<Pair<DateFilterOption, List<FootballMatch>>> {
        val normQ = normalizeSearchText(queryOverride)
        if (normQ.isEmpty()) return emptyList()
        val quickDaysOrder = listOf(
            DateFilterOption.TODAY,
            DateFilterOption.TOMORROW,
            DateFilterOption.YESTERDAY
        )
        val sections = mutableListOf<Pair<DateFilterOption, List<FootballMatch>>>()
        val seenIds = mutableSetOf<String>()

        quickDaysOrder.forEach { dayOpt ->
            val pool = (globalSearchMatchesByDate[dayOpt].orEmpty() + rawMatchesFor(dayOpt))
                .distinctBy { it.id.ifBlank { "${it.leagueSlug}_${it.homeTeam.id}_${it.awayTeam.id}_${it.dateEpochMs}" } }
            val matched = sortMatchesForDay(
                pool.filter { matchesGlobalQueryNormalized(it, normQ) },
                dayOpt
            )
            if (matched.isNotEmpty()) {
                matched.forEach { if (it.id.isNotBlank()) seenIds.add(it.id) }
                sections.add(dayOpt to matched)
            }
        }

        if (normQ.length >= 2) {
            val extra = upcomingSearchMatches
                .filter { it.id !in seenIds && matchesGlobalQueryNormalized(it, normQ) }
                .distinctBy { it.id.ifBlank { "${it.leagueSlug}_${it.homeTeam.id}_${it.awayTeam.id}_${it.dateEpochMs}" } }
            if (extra.isNotEmpty()) {
                sections.add(DateFilterOption.NEXT_DAYS to sortMatchesForDay(extra, DateFilterOption.NEXT_DAYS))
            }
        }
        return sections
    }

    val filteredMatches: List<FootballMatch>
        get() = filteredMatchesFor(selectedDateOption)

    val extraSearchUpcomingMatches: List<FootballMatch>
        get() {
            val normQ = normalizeSearchText(searchQuery)
            if (normQ.length < 2) return emptyList()
            val shownIds = filteredMatches.map { it.id }.toSet()
            return upcomingSearchMatches.filter { match ->
                match.id !in shownIds && matchesGlobalQueryNormalized(match, normQ)
            }
        }

    val liveCount: Int get() = (matchesByDate[DateFilterOption.TODAY] ?: matches).count { it.status == MatchStatus.LIVE }
    val next2HoursCount: Int
        get() {
            val nowMs = System.currentTimeMillis()
            val twoHoursMs = 2L * 60L * 60L * 1000L
            val fiveMinGraceMs = 5L * 60L * 1000L
            val pool = (matchesByDate[DateFilterOption.TODAY] ?: matches)
            return pool.count { match ->
                match.status == MatchStatus.PRE &&
                    match.dateEpochMs > 0L &&
                    (match.dateEpochMs - nowMs) in (-fiveMinGraceMs)..twoHoursMs
            }
        }
    val finishedCount: Int get() = matches.count { it.status == MatchStatus.POST }
    val knockoutCount: Int get() = matches.count { it.isKnockoutStage }
    val favoriteCount: Int get() = matches.count { isFavoriteMatch(it) }
}

@Immutable
data class AccuracyHistoryUiState(
    val records: List<PredictionRecordEntity> = emptyList(),
    val stats: AccuracySummaryStats = AccuracySummaryStats(),
    val isVerifying: Boolean = false
)

@Immutable
data class MatchDetailUiState(
    val match: FootballMatch? = null,
    val isLoading: Boolean = false,
    val isLiveRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val lastUpdatedText: String = "",
    val isRetryingNetwork: Boolean = false,
    val networkErrorReason: String = "",
    val aiState: AiAnalysisUiState = AiAnalysisUiState.Idle,
    val playerAiStates: Map<String, PlayerAiUiState> = emptyMap(),
    val top3AiState: Top3AiUiState = Top3AiUiState.Idle,
    val chatMessages: List<MatchChatMessage> = emptyList(),
    val isChatLoading: Boolean = false,
    val chatError: String? = null,
    val whatIfState: WhatIfUiState = WhatIfUiState.Idle,
    val activeWhatIfScenario: String = "",
    val liveTacticalState: LiveTacticalUiState = LiveTacticalUiState.Idle,
    val preMatchScenariosState: PreMatchScenariosUiState = PreMatchScenariosUiState.Idle,
    val savedPreMatchTrend: SavedPreMatchTrend? = null
)

@Immutable
data class LiveMatchesUiState(
    val selectedSport: SportMode = SportMode.SOCCER,
    val matches: List<FootballMatch> = emptyList(),
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val lastUpdatedText: String = "",
    val isRetryingNetwork: Boolean = false,
    val networkErrorReason: String = "",
    val isShowingCachedData: Boolean = false,
    val cachedDataTimestampText: String = "",
    val liveCardTacticalStates: Map<String, LiveTacticalUiState> = emptyMap()
)

@Immutable
data class StandingsUiState(
    val selectedSport: SportMode = SportMode.SOCCER,
    val selectedLeagueCategory: LeagueCategory = LeagueCategory.ALL,
    val selectedLeagueSlug: String = "esp.1",
    val rows: List<StandingRow> = emptyList(),
    val officialRows: List<StandingRow> = emptyList(),
    val hasLiveVariation: Boolean = false,
    val liveMatchesCountInLeague: Int = 0,
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

@Immutable
data class PredictorLabUiState(
    val selectedSport: SportMode = SportMode.SOCCER,
    val selectedLeagueCategory: LeagueCategory = LeagueCategory.ALL,
    val selectedLeagueSlug: String = "esp.1",
    val teams: List<StandingRow> = emptyList(),
    val homeTeam: StandingRow? = null,
    val awayTeam: StandingRow? = null,
    val simulatedMatch: FootballMatch? = null,
    val isLoadingTeams: Boolean = false,
    val errorMessage: String? = null,
    val aiState: AiAnalysisUiState = AiAnalysisUiState.Idle,
    val dailyRadarTrends: List<DailyRadarTrendItem> = emptyList(),
    val isLoadingDailyRadar: Boolean = false,
    val savedPreMatchTrends: Map<String, SavedPreMatchTrend> = emptyMap()
)

enum class PlayerPositionFilter(val label: String) {
    ALL("Todos"),
    FEATURED("Destacados"),
    DEL("Delanteros"),
    MED("Medios"),
    DEF("Defensas"),
    POR("Porteros"),
    QB("QB"),
    RB("RB"),
    WR_TE("WR / TE"),
    DEF_K("Defensiva");

    companion object {
        fun entriesForSport(sport: SportMode): List<PlayerPositionFilter> = when (sport) {
            SportMode.SOCCER -> listOf(ALL, FEATURED, DEL, MED, DEF, POR)
            SportMode.AMERICAN_FOOTBALL -> listOf(ALL, FEATURED, QB, RB, WR_TE, DEF_K)
        }
    }
}

@Immutable
data class PlayersUiState(
    val selectedSport: SportMode = SportMode.SOCCER,
    val selectedLeagueCategory: LeagueCategory = LeagueCategory.ALL,
    val selectedLeagueSlug: String = "esp.1",
    val teams: List<LeagueTeamOption> = emptyList(),
    val selectedTeam: LeagueTeamOption? = null,
    val overview: TeamPlayersOverview? = null,
    val positionFilter: PlayerPositionFilter = PlayerPositionFilter.ALL,
    val searchQuery: String = "",
    val isLoadingTeams: Boolean = false,
    val isLoadingPlayers: Boolean = false,
    val errorMessage: String? = null,
    val playerAiStates: Map<String, PlayerAiUiState> = emptyMap()
) {
    val filteredPlayers: List<FeaturedPlayerSummary>
        get() {
            val base = when (positionFilter) {
                PlayerPositionFilter.FEATURED -> overview?.featuredPlayers.orEmpty()
                else -> overview?.allPlayers.orEmpty()
            }
            val q = searchQuery.trim()
            return base.filter { player ->
                val posUpper = player.position.uppercase()
                val matchesPos = when (positionFilter) {
                    PlayerPositionFilter.ALL, PlayerPositionFilter.FEATURED -> true
                    PlayerPositionFilter.DEL -> posUpper == "DEL"
                    PlayerPositionFilter.MED -> posUpper == "MED"
                    PlayerPositionFilter.DEF -> posUpper == "DEF"
                    PlayerPositionFilter.POR -> posUpper == "POR"
                    PlayerPositionFilter.QB -> posUpper == "QB"
                    PlayerPositionFilter.RB -> posUpper in setOf("RB", "FB", "HB")
                    PlayerPositionFilter.WR_TE -> posUpper in setOf("WR", "TE")
                    PlayerPositionFilter.DEF_K -> posUpper in AMERICAN_DEFENSE_POSITIONS
                }
                val matchesQuery = q.isEmpty() ||
                    player.name.contains(q, ignoreCase = true) ||
                    player.shortName.contains(q, ignoreCase = true) ||
                    player.position.contains(q, ignoreCase = true) ||
                    player.jersey.contains(q, ignoreCase = true)
                matchesPos && matchesQuery
            }
        }
}

class FootballViewModel(
    application: Application
) : AndroidViewModel(application) {

    private val repository: FootballRepository = FootballRepository()
    private val americanRepository: AmericanFootballRepository = AmericanFootballRepository()
    private val aiRepository: MatchAiRepository = MatchAiRepository()
    private val favoritesRepository = FavoritesPreferencesRepository(application)
    private val preMatchTrendRepository = PreMatchTrendPreferencesRepository(application)
    private val matchesCacheRepository = MatchesCacheRepository(application)
    private val aiCacheRepository = AiPredictionCacheRepository(application)
    private val appUpdateRepository = GitHubUpdateRepository()
    private val appUpdatePrefsRepository = AppUpdatePreferencesRepository(application)
    private val historyRepository = PredictionHistoryRepository(
        dao = GolMetricsDatabase.getInstance(application).predictionRecordDao(),
        footballRepository = repository,
        americanFootballRepository = americanRepository
    )
    private val alertNotifier = MatchAlertNotifier.getInstance(application)
    private val reminderScheduler = MatchReminderScheduler(application)
    private val apkUpdateInstaller = ApkUpdateInstaller(application)

    companion object {
        private const val TAG = "FootballViewModel"
        const val LIVE_DETAIL_POLL_INTERVAL_MS = 8_000L
        const val LIVE_LIST_POLL_INTERVAL_MS = 12_000L
        const val LIVE_POLL_INTERVAL_MS = LIVE_LIST_POLL_INTERVAL_MS
        const val PRE_MATCH_POLL_INTERVAL_MS = 60_000L
        private const val ROUTE_MATCHES = "matches"
        private const val ROUTE_LIVE = "live"
        private const val ROUTE_FAVORITES_CALENDAR = "favorites_calendar"
        private const val ROUTE_PREDICTOR = "predictor"
        private const val ROUTE_PLAYERS = "players"
        private const val ROUTE_STANDINGS = "standings"
        private const val ROUTE_MATCH_DETAIL = "match_detail"
    }

    val alertPreferences: StateFlow<AlertPreferences> = favoritesRepository.preferencesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = AlertPreferences()
        )

    private val _selectedSport = MutableStateFlow(SportMode.SOCCER)
    val selectedSport: StateFlow<SportMode> = _selectedSport.asStateFlow()

    val isOnWifi: StateFlow<Boolean> = TactiQNetworkClient.isOnWifiFlow

    private val _accuracyState = MutableStateFlow(AccuracyHistoryUiState())
    val accuracyState: StateFlow<AccuracyHistoryUiState> = _accuracyState.asStateFlow()

    private val _matchesState = MutableStateFlow(MatchesUiState())
    val matchesState: StateFlow<MatchesUiState> = _matchesState.asStateFlow()

    val matchesRenderState: StateFlow<MatchesScreenRenderState> = _matchesState
        .map { state -> computeMatchesScreenRenderState(state) }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = MatchesScreenRenderState()
        )

    private fun computeMatchesScreenRenderState(state: MatchesUiState): MatchesScreenRenderState {
        val datesToCompute = linkedSetOf(
            DateFilterOption.YESTERDAY,
            DateFilterOption.TODAY,
            DateFilterOption.TOMORROW,
            state.selectedDateOption
        )
        val daysMap = LinkedHashMap<DateFilterOption, PrecomputedMatchesDay>(datesToCompute.size)
        for (dateOpt in datesToCompute) {
            val filtered = state.filteredMatchesFor(dateOpt)
            val favMatches = if (state.favoriteTeamIds.isEmpty()) {
                emptyList()
            } else {
                filtered
                    .filter { it.homeTeam.id in state.favoriteTeamIds || it.awayTeam.id in state.favoriteTeamIds }
                    .distinctBy {
                        it.id.ifBlank { "${it.leagueSlug}_${it.homeTeam.id}_${it.awayTeam.id}_${it.dateEpochMs}" }
                    }
                    .sortedWith(
                        compareBy<FootballMatch>(
                            {
                                when (it.status) {
                                    MatchStatus.LIVE -> 0
                                    MatchStatus.PRE -> 1
                                    MatchStatus.POST -> 2
                                }
                            },
                            { it.dateEpochMs },
                            { it.homeTeam.shortName }
                        )
                    )
            }
            val isTodayPriority = dateOpt == DateFilterOption.TODAY
            val activeOrUpcoming = if (isTodayPriority) {
                filtered.filter { it.status != MatchStatus.POST }
            } else {
                filtered
            }
            val finished = if (isTodayPriority) {
                filtered.filter { it.status == MatchStatus.POST }
            } else {
                emptyList()
            }
            daysMap[dateOpt] = PrecomputedMatchesDay(
                dateOption = dateOpt,
                favoriteMatches = favMatches,
                activeAndUpcomingGroups = buildLeagueMatchGroups(activeOrUpcoming, state.favoriteLeagueSlugs),
                finishedGroups = buildLeagueMatchGroups(finished, state.favoriteLeagueSlugs),
                finishedCount = finished.size
            )
        }

        val searchUpcomingGroups = if (state.searchQuery.trim().length >= 2) {
            buildLeagueMatchGroups(state.extraSearchUpcomingMatches, state.favoriteLeagueSlugs)
        } else {
            emptyList()
        }

        val globalSearchDayGroups: List<GlobalSearchDayGroup>
        val globalSearchTotalMatches: Int
        val matchdayTeamIds: Set<String>
        if (state.isGlobalSearchActive) {
            val sections = state.globalSearchSections()
            globalSearchDayGroups = sections.map { (dayOpt, dayMatches) ->
                GlobalSearchDayGroup(
                    dateOption = dayOpt,
                    totalMatchesCount = dayMatches.size,
                    leagueGroups = buildLeagueMatchGroups(dayMatches, state.favoriteLeagueSlugs)
                )
            }
            globalSearchTotalMatches = sections.sumOf { it.second.size }
            matchdayTeamIds = buildSet {
                state.globalSearchMatchesByDate.values.forEach { dayList ->
                    dayList.forEach { m ->
                        if (m.homeTeam.id.isNotBlank()) add(m.homeTeam.id)
                        if (m.awayTeam.id.isNotBlank()) add(m.awayTeam.id)
                    }
                }
                state.matches.forEach { m ->
                    if (m.homeTeam.id.isNotBlank()) add(m.homeTeam.id)
                    if (m.awayTeam.id.isNotBlank()) add(m.awayTeam.id)
                }
            }
        } else {
            globalSearchDayGroups = emptyList()
            globalSearchTotalMatches = 0
            matchdayTeamIds = emptySet()
        }

        return MatchesScreenRenderState(
            days = daysMap,
            searchUpcomingGroups = searchUpcomingGroups,
            globalSearchDayGroups = globalSearchDayGroups,
            globalSearchTotalMatches = globalSearchTotalMatches,
            matchdayTeamIds = matchdayTeamIds,
            liveCount = state.liveCount,
            next2HoursCount = state.next2HoursCount
        )
    }

    private val _liveMatchesState = MutableStateFlow(LiveMatchesUiState(isLoading = false))
    val liveMatchesState: StateFlow<LiveMatchesUiState> = _liveMatchesState.asStateFlow()

    private val _detailState = MutableStateFlow(MatchDetailUiState())
    val detailState: StateFlow<MatchDetailUiState> = _detailState.asStateFlow()

    private val _standingsState = MutableStateFlow(StandingsUiState())
    val standingsState: StateFlow<StandingsUiState> = _standingsState.asStateFlow()

    private val _predictorState = MutableStateFlow(PredictorLabUiState())
    val predictorState: StateFlow<PredictorLabUiState> = _predictorState.asStateFlow()

    private val _playersState = MutableStateFlow(PlayersUiState())
    val playersState: StateFlow<PlayersUiState> = _playersState.asStateFlow()

    private val _parlayLegs = MutableStateFlow<List<ParlayLeg>>(emptyList())
    val parlayLegs: StateFlow<List<ParlayLeg>> = _parlayLegs.asStateFlow()

    private val _parlayCandidatePool = MutableStateFlow<List<FootballMatch>>(emptyList())
    val parlayCandidatePool: StateFlow<List<FootballMatch>> = _parlayCandidatePool.asStateFlow()

    private val _isLoadingParlayCandidates = MutableStateFlow(false)
    val isLoadingParlayCandidates: StateFlow<Boolean> = _isLoadingParlayCandidates.asStateFlow()

    private val _favoritesCalendarState = MutableStateFlow(FavoritesCalendarUiState())
    val favoritesCalendarState: StateFlow<FavoritesCalendarUiState> = _favoritesCalendarState.asStateFlow()

    private val _appUpdateState = MutableStateFlow(
        AppUpdateUiState(
            configuredRepo = readBuildConfigGithubRepo(),
            installedVersion = BuildConfig.VERSION_NAME
        )
    )
    val appUpdateState: StateFlow<AppUpdateUiState> = _appUpdateState.asStateFlow()

    private var matchesLoadJob: Job? = null
    private var liveLoadJob: Job? = null
    private var detailLoadJob: Job? = null
    private var matchesSearchJob: Job? = null
    private var globalSearchDaysJob: Job? = null
    private var favoritesSearchJob: Job? = null
    private val favoriteCalendarJobs = mutableMapOf<String, Job>()
    private val favoriteAiJobs = mutableMapOf<String, Job>()
    private var standingsJob: Job? = null
    private var predictorJob: Job? = null

    private var listPollingJob: Job? = null
    private var liveCenterPollingJob: Job? = null
    private var detailPollingJob: Job? = null
    private var detailAiJob: Job? = null
    private var top3AiJob: Job? = null
    private var matchChatJob: Job? = null
    private var whatIfJob: Job? = null
    private val playerAiJobs = mutableMapOf<String, Job>()
    private val standalonePlayerAiJobs = mutableMapOf<String, Job>()
    private var labAiJob: Job? = null
    private var playersJob: Job? = null
    private var liveTacticalJob: Job? = null
    private val liveCardTacticalJobs = mutableMapOf<String, Job>()
    private var instantAlertsJob: Job? = null
    private var apkDownloadJob: Job? = null
    private val isUpdateDownloadLocked = AtomicBoolean(false)
    private var quickPreviewJob: Job? = null
    private var secondaryLeaguesLoadJob: Job? = null
    private var adjacentDaysPreloadJob: Job? = null
    private var preMatchScenariosJob: Job? = null
    private var dailyRadarJob: Job? = null
    private var searchPlayerEnrichJob: Job? = null
    private var silentRetryMatchesJob: Job? = null
    private var silentRetryLiveJob: Job? = null
    private var unregisterNetworkCallback: (() -> Unit)? = null
    @Volatile
    private var lastLiveCenterPollAtMs: Long = 0L
    @Volatile
    private var lastDetailPollAtMs: Long = 0L
    private val searchPlayerAiJobs = mutableMapOf<String, Job>()
    private val prefetchedLiveDetails = ConcurrentHashMap<String, Pair<Long, FootballMatch>>()
    private val lastLineupProbeAt = ConcurrentHashMap<String, Long>()
    @Volatile
    private var latestSavedPreMatchTrends: Map<String, SavedPreMatchTrend> = emptyMap()

    private data class DayMatchesMemoryEntry(
        val matches: List<FootballMatch>,
        val fetchedAtMs: Long,
        val updatedText: String
    )
    private val inMemoryDayCache = ConcurrentHashMap<String, DayMatchesMemoryEntry>()

    private fun dayCacheKey(sport: SportMode, leagueSlug: String, dateOption: DateFilterOption): String =
        "${sport.name}_${leagueSlug}_${dateOption.name}"

    private fun snapshotCachedDaysForScope(
        sport: SportMode,
        leagueSlug: String
    ): Map<DateFilterOption, List<FootballMatch>> {
        val result = mutableMapOf<DateFilterOption, List<FootballMatch>>()
        DateFilterOption.entries.forEach { opt ->
            inMemoryDayCache[dayCacheKey(sport, leagueSlug, opt)]?.let { entry ->
                result[opt] = entry.matches
            }
        }
        return result
    }

    private fun snapshotGlobalSearchQuickDays(sport: SportMode): Map<DateFilterOption, List<FootballMatch>> {
        val allSlug = SupportedLeagues.allChipFor(sport).slug
        val quickDays = listOf(DateFilterOption.YESTERDAY, DateFilterOption.TODAY, DateFilterOption.TOMORROW)
        val result = mutableMapOf<DateFilterOption, List<FootballMatch>>()
        val currentState = _matchesState.value
        quickDays.forEach { opt ->
            val fromAllCache = inMemoryDayCache[dayCacheKey(sport, allSlug, opt)]?.matches.orEmpty()
            val fromCurrentScope = if (currentState.selectedSport == sport) {
                currentState.matchesByDate[opt].orEmpty()
            } else emptyList()
            val merged = (fromAllCache + fromCurrentScope)
                .distinctBy { it.id.ifBlank { "${it.leagueSlug}_${it.homeTeam.id}_${it.awayTeam.id}_${it.dateEpochMs}" } }
            if (merged.isNotEmpty()) {
                result[opt] = merged
            }
        }
        return result
    }

    private fun recordPreMatchTrends(matches: List<FootballMatch>) {
        val snapshots = matches.mapNotNull { it.buildPreMatchTopTrendSnapshot() }
        if (snapshots.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO + safeCoroutineHandler) {
            runCatching { preMatchTrendRepository.savePreMatchTrendsBatch(snapshots) }
        }
    }

    private fun collectMatchesPoolForDay(
        sport: SportMode,
        dateOption: DateFilterOption
    ): List<FootballMatch> {
        val allSlug = SupportedLeagues.allChipFor(sport).slug
        val fromAllDay = inMemoryDayCache[dayCacheKey(sport, allSlug, dateOption)]?.matches.orEmpty()
        val fromCurrentState = if (_matchesState.value.selectedSport == sport) {
            _matchesState.value.matchesByDate[dateOption].orEmpty()
        } else {
            emptyList()
        }
        val fromAnyLeagueCache = inMemoryDayCache.entries
            .asSequence()
            .filter { (key, _) -> key.startsWith("${sport.name}|") && key.endsWith("|${dateOption.name}") }
            .flatMap { it.value.matches.asSequence() }
            .toList()
        return (fromAllDay + fromCurrentState + fromAnyLeagueCache).distinctBy { it.id }
    }

    private fun refreshDailyRadarFromTodayPool(sport: SportMode) {
        if (_selectedSport.value != sport) return
        val nowMs = System.currentTimeMillis()
        val todayPool = collectMatchesPoolForDay(sport, DateFilterOption.TODAY)
        val tomorrowPool = collectMatchesPoolForDay(sport, DateFilterOption.TOMORROW)
        val radar = computeDailyRadarTrends(
            todayMatches = todayPool,
            tomorrowMatches = tomorrowPool,
            maxItems = 5,
            nowEpochMs = nowMs
        )
        _predictorState.update {
            it.copy(
                dailyRadarTrends = radar,
                isLoadingDailyRadar = if (radar.size >= 5) false else it.isLoadingDailyRadar
            )
        }
    }

    fun refreshDailyRadar(forceRefresh: Boolean = false) {
        val sport = _selectedSport.value
        val nowMs = System.currentTimeMillis()
        val existingToday = collectMatchesPoolForDay(sport, DateFilterOption.TODAY)
        val existingTomorrow = collectMatchesPoolForDay(sport, DateFilterOption.TOMORROW)
        val upcomingTodayCount = existingToday.count { it.isStrictUpcomingPreMatch(nowMs) }
        val hasEnoughWithoutFetch = !forceRefresh &&
            existingToday.isNotEmpty() &&
            (upcomingTodayCount >= 5 || existingTomorrow.isNotEmpty())

        if (hasEnoughWithoutFetch) {
            refreshDailyRadarFromTodayPool(sport)
            _predictorState.update { it.copy(isLoadingDailyRadar = false) }
            return
        }
        if (dailyRadarJob?.isActive == true && !forceRefresh) return
        dailyRadarJob?.cancel()
        dailyRadarJob = viewModelScope.launch(Dispatchers.IO + safeCoroutineHandler) {
            _predictorState.update { it.copy(isLoadingDailyRadar = true) }
            try {
                val allSlug = SupportedLeagues.allChipFor(sport).slug
                if (forceRefresh || existingToday.isEmpty()) {
                    val fetchedToday = if (sport == SportMode.AMERICAN_FOOTBALL) {
                        americanRepository.fetchMatches(allSlug, DateFilterOption.TODAY)
                    } else {
                        repository.fetchMatches(allSlug, DateFilterOption.TODAY)
                    }
                    if (fetchedToday.isNotEmpty()) {
                        storeDayInMemory(sport, allSlug, DateFilterOption.TODAY, fetchedToday, nowTimeString())
                    }
                }

                val currentNowMs = System.currentTimeMillis()
                val updatedTodayUpcomingCount = collectMatchesPoolForDay(sport, DateFilterOption.TODAY)
                    .count { it.isStrictUpcomingPreMatch(currentNowMs) }
                val cachedTomorrow = collectMatchesPoolForDay(sport, DateFilterOption.TOMORROW)

                // If fewer than 5 upcoming matches remain today, fetch Tomorrow to complete the Top 5
                if (updatedTodayUpcomingCount < 5 && (forceRefresh || cachedTomorrow.isEmpty())) {
                    val fetchedTomorrow = if (sport == SportMode.AMERICAN_FOOTBALL) {
                        americanRepository.fetchMatches(allSlug, DateFilterOption.TOMORROW)
                    } else {
                        repository.fetchMatches(allSlug, DateFilterOption.TOMORROW)
                    }
                    if (fetchedTomorrow.isNotEmpty()) {
                        storeDayInMemory(sport, allSlug, DateFilterOption.TOMORROW, fetchedTomorrow, nowTimeString())
                    }
                }

                refreshDailyRadarFromTodayPool(sport)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Daily radar refresh skipped: ${e.message}")
            } finally {
                _predictorState.update { it.copy(isLoadingDailyRadar = false) }
            }
        }
    }

    private fun storeDayInMemory(
        sport: SportMode,
        leagueSlug: String,
        dateOption: DateFilterOption,
        matches: List<FootballMatch>,
        updatedText: String
    ) {
        inMemoryDayCache[dayCacheKey(sport, leagueSlug, dateOption)] = DayMatchesMemoryEntry(
            matches = matches,
            fetchedAtMs = System.currentTimeMillis(),
            updatedText = updatedText
        )
        recordPreMatchTrends(matches)
        if (_selectedSport.value == sport) {
            _matchesState.update { state ->
                val isSameLeague = state.selectedLeagueSlug == leagueSlug
                val isCurrentDate = state.selectedDateOption == dateOption
                val updatedGlobal = if (state.isGlobalSearchActive && dateOption in setOf(
                        DateFilterOption.YESTERDAY,
                        DateFilterOption.TODAY,
                        DateFilterOption.TOMORROW
                    )
                ) {
                    snapshotGlobalSearchQuickDays(sport)
                } else {
                    state.globalSearchMatchesByDate
                }
                state.copy(
                    matches = if (isSameLeague && isCurrentDate) matches else state.matches,
                    matchesByDate = if (isSameLeague) state.matchesByDate + (dateOption to matches) else state.matchesByDate,
                    globalSearchMatchesByDate = updatedGlobal,
                    loadingDates = if (isSameLeague) state.loadingDates - dateOption else state.loadingDates,
                    errorByDate = if (isSameLeague) state.errorByDate - dateOption else state.errorByDate
                )
            }
            if (dateOption == DateFilterOption.TODAY || dateOption == DateFilterOption.TOMORROW) {
                refreshDailyRadarFromTodayPool(sport)
            }
        }
    }

    @Volatile
    private var latestAlertPrefs: AlertPreferences = AlertPreferences()

    @Volatile
    private var isForegroundResumed: Boolean = true

    @Volatile
    private var currentRoute: String = ROUTE_MATCHES

    private var hasLoadedLiveForCurrentSport: Boolean = false
    private var loadedMatchesScopeKey: String? = null

    private val safeCoroutineHandler = CoroutineExceptionHandler { _, throwable ->
        if (throwable is CancellationException) return@CoroutineExceptionHandler
        Log.e(TAG, "Excepción no capturada en corrutina de FootballViewModel", throwable)
    }

    private fun launchSafe(block: suspend CoroutineScope.() -> Unit): Job =
        viewModelScope.launch(safeCoroutineHandler) {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Error controlado en corrutina de FootballViewModel: ${e.message}", e)
            }
        }

    init {
        launchSafe {
            favoritesRepository.preferencesFlow.collect { prefs ->
                latestAlertPrefs = prefs
                _matchesState.update {
                    it.copy(
                        favoriteTeamIds = prefs.favoriteTeamIds,
                        favoriteLeagueSlugs = prefs.favoriteLeagueSlugs,
                        scheduledAlertMatchIds = prefs.scheduledAlertMatchIds
                    )
                }
                syncFavoriteTeamsMetadata(prefs.favoriteTeamsMeta)
                if (currentRoute == ROUTE_FAVORITES_CALENDAR) {
                    syncFavoriteTeamsCalendars(prefs.favoriteTeamsMeta)
                }
                syncBackgroundAlertService(prefs)
                evaluatePollingState()
            }
        }
        launchSafe {
            preMatchTrendRepository.savedTrendsFlow.collect { savedMap ->
                latestSavedPreMatchTrends = savedMap
                _matchesState.update { it.copy(savedPreMatchTrends = savedMap) }
                _predictorState.update { it.copy(savedPreMatchTrends = savedMap) }
                _detailState.update { state ->
                    val mid = state.match?.id
                    if (mid != null) state.copy(savedPreMatchTrend = savedMap[mid]) else state
                }
            }
        }
        launchSafe {
            historyRepository.recordsFlow.collect { records ->
                val stats = historyRepository.computeStats(records)
                _accuracyState.update {
                    it.copy(records = records, stats = stats)
                }
            }
        }
        launchSafe {
            appUpdatePrefsRepository.syncInstalledVersion(BuildConfig.VERSION_NAME)
            appUpdatePrefsRepository.prefsFlow.collect { updPrefs ->
                val effectiveRepo = resolveEffectiveGithubRepo(updPrefs)
                _appUpdateState.update {
                    it.copy(
                        configuredRepo = effectiveRepo,
                        installedVersion = BuildConfig.VERSION_NAME,
                        lastDownloadedTag = updPrefs.lastDownloadedTag
                    )
                }
            }
        }
        // Escuchar recuperación de conectividad (Wi-Fi ↔ datos móviles) para reintentar silenciosamente
        unregisterNetworkCallback = TactiQNetworkClient.registerNetworkRecoveryCallback(application) {
            onNetworkConnectivityRecovered()
        }
        // Verificación silenciosa de actualización en GitHub Releases al iniciar
        checkForAppUpdate(silent = true)
        // Carga inicial en tiempo real con respaldo instantáneo desde caché offline
        loadMatches(showFullLoader = true, forceRefresh = true)
    }

    override fun onCleared() {
        unregisterNetworkCallback?.invoke()
        unregisterNetworkCallback = null
        secondaryLeaguesLoadJob?.cancel()
        silentRetryMatchesJob?.cancel()
        silentRetryLiveJob?.cancel()
        super.onCleared()
    }

    private fun onNetworkConnectivityRecovered() {
        if (!isForegroundResumed) return
        val mState = _matchesState.value
        val lState = _liveMatchesState.value
        val dState = _detailState.value
        if (matchesLoadJob?.isActive != true &&
            (mState.isRetryingNetwork || mState.isShowingCachedData || (mState.errorMessage != null && mState.matches.isEmpty()))
        ) {
            loadMatches(showFullLoader = false, forceRefresh = true, silentBackground = true)
        }
        if (currentRoute == ROUTE_LIVE &&
            liveLoadJob?.isActive != true &&
            (lState.isRetryingNetwork || lState.isShowingCachedData || lState.errorMessage != null)
        ) {
            loadLiveMatches(showFullLoader = false)
        }
        if (currentRoute == ROUTE_MATCH_DETAIL &&
            detailLoadJob?.isActive != true &&
            dState.isRetryingNetwork
        ) {
            refreshMatchDetailNow()
        }
    }

    private fun scheduleSilentMatchesRetry(
        targetSport: SportMode,
        league: String,
        dateOpt: DateFilterOption
    ) {
        silentRetryMatchesJob?.cancel()
        silentRetryMatchesJob = launchSafe {
            val delaysMs = listOf(4_000L, 10_000L, 20_000L)
            for (waitMs in delaysMs) {
                delay(waitMs)
                if (!isActive || _selectedSport.value != targetSport) break
                val st = _matchesState.value
                if (st.selectedLeagueSlug != league || st.selectedDateOption != dateOpt) break
                if (!st.isRetryingNetwork && !st.isShowingCachedData && st.errorMessage == null && st.matches.isNotEmpty()) break
                val fetchResult = runCatching {
                    if (targetSport == SportMode.AMERICAN_FOOTBALL) {
                        americanRepository.fetchMatches(league, dateOpt)
                    } else {
                        repository.fetchMatches(league, dateOpt)
                    }
                }
                val fetched = fetchResult.getOrNull()
                if (fetched != null && _selectedSport.value == targetSport) {
                    val updatedStr = nowTimeString()
                    if (fetched.isNotEmpty()) {
                        matchesCacheRepository.saveMatches(targetSport, league, dateOpt, fetched)
                        alertNotifier.evaluateLiveAlerts(fetched, alertPreferences.value)
                        syncWatchedStatusesAndService(fetched)
                    }
                    storeDayInMemory(targetSport, league, dateOpt, fetched, updatedStr)
                    _matchesState.update { state ->
                        val isStillOnDate = state.selectedDateOption == dateOpt && state.selectedLeagueSlug == league
                        state.copy(
                            matches = if (isStillOnDate) fetched else state.matches,
                            matchesByDate = if (state.selectedLeagueSlug == league) {
                                state.matchesByDate + (dateOpt to fetched)
                            } else {
                                state.matchesByDate
                            },
                            loadingDates = state.loadingDates - dateOpt,
                            errorByDate = state.errorByDate - dateOpt,
                            isLoading = if (isStillOnDate) false else state.isLoading,
                            isRefreshing = if (isStillOnDate) false else state.isRefreshing,
                            errorMessage = if (isStillOnDate) null else state.errorMessage,
                            lastUpdatedText = if (isStillOnDate) updatedStr else state.lastUpdatedText,
                            isRetryingNetwork = if (isStillOnDate) false else state.isRetryingNetwork,
                            networkErrorReason = if (isStillOnDate) "" else state.networkErrorReason,
                            isShowingCachedData = if (isStillOnDate) false else state.isShowingCachedData,
                            cachedDataTimestampText = if (isStillOnDate) "" else state.cachedDataTimestampText
                        )
                    }
                    evaluatePollingState()
                    break
                } else {
                    val reason = TactiQNetworkClient.formatNetworkErrorReason(fetchResult.exceptionOrNull())
                    Log.w(TAG, "Silent matches retry failed [$reason]: ${fetchResult.exceptionOrNull()?.message}")
                    _matchesState.update { state ->
                        if (state.selectedDateOption == dateOpt && state.selectedLeagueSlug == league) {
                            state.copy(networkErrorReason = reason)
                        } else state
                    }
                }
            }
        }
    }

    private fun scheduleSilentLiveRetry(targetSport: SportMode) {
        silentRetryLiveJob?.cancel()
        silentRetryLiveJob = launchSafe {
            val delaysMs = listOf(4_000L, 10_000L, 20_000L)
            for (waitMs in delaysMs) {
                delay(waitMs)
                if (!isActive || _selectedSport.value != targetSport) break
                val st = _liveMatchesState.value
                if (!st.isRetryingNetwork && !st.isShowingCachedData && st.errorMessage == null) break
                val liveResult = runCatching {
                    if (targetSport == SportMode.AMERICAN_FOOTBALL) {
                        americanRepository.fetchLiveMatchesAllLeagues()
                    } else {
                        repository.fetchLiveMatchesAllLeagues()
                    }
                }
                val liveList = liveResult.getOrNull()
                if (liveList == null) {
                    val reason = TactiQNetworkClient.formatNetworkErrorReason(liveResult.exceptionOrNull())
                    Log.w(TAG, "Silent live retry failed [$reason]: ${liveResult.exceptionOrNull()?.message}")
                    _liveMatchesState.update { it.copy(networkErrorReason = reason) }
                    continue
                }
                if (_selectedSport.value != targetSport) break
                if (liveList.isNotEmpty()) {
                    matchesCacheRepository.saveLiveSnapshot(targetSport, liveList)
                    alertNotifier.evaluateLiveAlerts(liveList, alertPreferences.value)
                    syncWatchedStatusesAndService(liveList)
                }
                _liveMatchesState.update {
                    it.copy(
                        matches = liveList,
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = null,
                        lastUpdatedText = nowTimeString(),
                        isRetryingNetwork = false,
                        networkErrorReason = "",
                        isShowingCachedData = false,
                        cachedDataTimestampText = ""
                    )
                }
                evaluatePollingState()
                break
            }
        }
    }

    private fun readBuildConfigGithubRepo(): String {
        val raw = runCatching {
            BuildConfig::class.java.getField("GITHUB_RELEASES_REPO").get(null) as? String
        }.getOrNull().orEmpty().trim()
        return if (raw.isBlank() || raw.equals(GitHubUpdateRepository.DEFAULT_GITHUB_BASE_URL, ignoreCase = true)) {
            GitHubUpdateRepository.DEFAULT_GITHUB_REPO_URL
        } else {
            raw
        }
    }

    private fun resolveEffectiveGithubRepo(prefs: AppUpdatePrefs): String {
        val saved = prefs.githubRepoSlug.trim()
        return if (saved.isBlank() || saved.equals(GitHubUpdateRepository.DEFAULT_GITHUB_BASE_URL, ignoreCase = true)) {
            readBuildConfigGithubRepo()
        } else {
            saved
        }
    }

    fun checkForAppUpdate(silent: Boolean = false) {
        launchSafe {
            val effectiveInstalled = BuildConfig.VERSION_NAME.trim()
            appUpdatePrefsRepository.syncInstalledVersion(effectiveInstalled)
            val prefs = appUpdatePrefsRepository.getSnapshot()
            val repo = resolveEffectiveGithubRepo(prefs)
            if (repo.isBlank()) {
                if (!silent) {
                    _appUpdateState.update {
                        it.copy(
                            isChecking = false,
                            statusMessage = "Ingresa tu repositorio de GitHub (ej. neka160925-code/GOL) para verificar."
                        )
                    }
                }
                return@launchSafe
            }
            if (!silent) {
                _appUpdateState.update { it.copy(isChecking = true, statusMessage = "") }
            }
            when (
                val outcome = appUpdateRepository.checkForUpdate(
                    repoOrUrl = repo,
                    installedVersionName = effectiveInstalled,
                    lastDownloadedTag = if (silent) prefs.lastDownloadedTag else ""
                )
            ) {
                is UpdateCheckOutcome.UpdateAvailable -> {
                    if (!GitHubUpdateRepository.isStrictlyNewerVersion(outcome.info.tagName, effectiveInstalled)) {
                        if (!silent) {
                            _appUpdateState.update {
                                it.copy(
                                    installedVersion = effectiveInstalled,
                                    isChecking = false,
                                    isDialogVisible = false,
                                    statusMessage = "Ya estás al día (${outcome.info.tagName})."
                                )
                            }
                        }
                        return@launchSafe
                    }

                    val existingState = withContext(Dispatchers.IO) {
                        apkUpdateInstaller.inspectExistingDownload(
                            updateInfo = outcome.info,
                            savedDownloadId = prefs.activeDownloadId,
                            savedDownloadTag = prefs.activeDownloadTag.ifBlank { prefs.lastDownloadedTag },
                            savedApkPath = prefs.downloadedApkPath
                        )
                    }

                    when (existingState) {
                        is ExistingDownloadInspection.InProgress -> {
                            _appUpdateState.update { current ->
                                current.copy(
                                    configuredRepo = repo,
                                    installedVersion = effectiveInstalled,
                                    lastDownloadedTag = prefs.lastDownloadedTag,
                                    availableUpdate = outcome.info,
                                    isDownloading = true,
                                    downloadProgress = ApkDownloadProgress(
                                        stage = ApkDownloadStage.DOWNLOADING,
                                        downloadId = existingState.downloadId,
                                        totalBytes = outcome.info.apkSizeBytes.coerceAtLeast(0L)
                                    ),
                                    isDialogVisible = true,
                                    isChecking = false,
                                    statusMessage = "Descarga en curso para ${outcome.info.tagName}..."
                                )
                            }
                            attachToExistingUpdateDownload(existingState.downloadId, outcome.info)
                        }
                        is ExistingDownloadInspection.AlreadyDownloaded -> {
                            val fileSize = existingState.apkFile.length()
                            appUpdatePrefsRepository.saveCompletedDownload(
                                tagName = outcome.info.tagName,
                                apkPath = existingState.apkFile.absolutePath
                            )
                            _appUpdateState.update { current ->
                                current.copy(
                                    configuredRepo = repo,
                                    installedVersion = effectiveInstalled,
                                    lastDownloadedTag = outcome.info.tagName,
                                    availableUpdate = outcome.info,
                                    isDownloading = false,
                                    downloadProgress = ApkDownloadProgress(
                                        stage = ApkDownloadStage.READY_TO_INSTALL,
                                        progressFraction = 1f,
                                        downloadedBytes = fileSize,
                                        totalBytes = fileSize,
                                        localFilePath = existingState.apkFile.absolutePath
                                    ),
                                    isDialogVisible = true,
                                    isChecking = false,
                                    statusMessage = "APK ${outcome.info.tagName} ya descargado y listo para instalar."
                                )
                            }
                        }
                        ExistingDownloadInspection.None -> {
                            if (prefs.activeDownloadId > 0L) {
                                appUpdatePrefsRepository.clearActiveDownload()
                            }
                            _appUpdateState.update { current ->
                                val sameTag = current.availableUpdate?.tagName == outcome.info.tagName
                                val keepProgress = sameTag && current.isDownloading
                                current.copy(
                                    configuredRepo = repo,
                                    installedVersion = effectiveInstalled,
                                    lastDownloadedTag = prefs.lastDownloadedTag,
                                    availableUpdate = outcome.info,
                                    isDownloading = keepProgress,
                                    downloadProgress = if (keepProgress) current.downloadProgress else ApkDownloadProgress(),
                                    isDialogVisible = true,
                                    isChecking = false,
                                    statusMessage = "Nueva versión disponible: ${outcome.info.tagName}"
                                )
                            }
                        }
                    }
                }
                is UpdateCheckOutcome.UpToDate -> {
                    if (prefs.activeDownloadId > 0L) {
                        appUpdatePrefsRepository.clearActiveDownload()
                    }
                    _appUpdateState.update {
                        it.copy(
                            installedVersion = effectiveInstalled,
                            isChecking = false,
                            isDialogVisible = false,
                            statusMessage = if (!silent) "Ya estás al día (${outcome.latestTag})." else it.statusMessage
                        )
                    }
                }
                is UpdateCheckOutcome.NotConfigured -> {
                    if (!silent) {
                        _appUpdateState.update {
                            it.copy(
                                isChecking = false,
                                statusMessage = "Agrega tu repositorio al enlace (ej. https://github.com/neka160925-code/GOL)."
                            )
                        }
                    }
                }
                is UpdateCheckOutcome.Failed -> {
                    if (!silent) {
                        _appUpdateState.update {
                            it.copy(
                                isChecking = false,
                                statusMessage = "No se pudo consultar GitHub Releases (${outcome.reason})."
                            )
                        }
                    }
                }
            }
        }
    }

    fun saveGithubRepoAndCheckUpdate(repoInput: String) {
        val normalized = GitHubUpdateRepository.normalizeRepoDisplay(repoInput)
        launchSafe {
            appUpdatePrefsRepository.saveGithubRepoSlug(normalized)
            _appUpdateState.update { it.copy(configuredRepo = normalized) }
            checkForAppUpdate(silent = false)
        }
    }

    fun dismissAppUpdateDialog() {
        _appUpdateState.update { it.copy(isDialogVisible = false) }
    }

    /**
     * Observa únicamente una descarga ya activa en DownloadManager (sin volver a llamar a enqueue).
     */
    private fun attachToExistingUpdateDownload(downloadId: Long, updateInfo: GitHubAppUpdateInfo) {
        if (apkDownloadJob?.isActive == true) return
        if (!isUpdateDownloadLocked.compareAndSet(false, true)) return

        apkDownloadJob = launchSafe {
            try {
                appUpdatePrefsRepository.saveActiveDownload(updateInfo.tagName, downloadId)
                apkUpdateInstaller.observeExistingDownload(downloadId, updateInfo).collect { progress ->
                    handleApkDownloadProgress(updateInfo, progress)
                }
            } finally {
                isUpdateDownloadLocked.set(false)
                _appUpdateState.update { current ->
                    if (current.downloadProgress.stage == ApkDownloadStage.DOWNLOADING) {
                        current.copy(isDownloading = false)
                    } else {
                        current
                    }
                }
            }
        }
    }

    /**
     * Se dispara ÚNICAMENTE cuando el usuario pulsa explícitamente "Actualizar Ahora".
     * Aplica candado atómico en memoria + persistencia en DataStore + verificación en DownloadManager y disco.
     */
    fun startInAppUpdateDownload() {
        val updateInfo = _appUpdateState.value.availableUpdate ?: return
        if (!GitHubUpdateRepository.isStrictlyNewerVersion(updateInfo.tagName, BuildConfig.VERSION_NAME)) {
            _appUpdateState.update {
                it.copy(
                    isDownloading = false,
                    isDialogVisible = false,
                    statusMessage = "Ya tienes instalada esta versión (v${BuildConfig.VERSION_NAME})."
                )
            }
            return
        }
        if (_appUpdateState.value.isDownloading ||
            _appUpdateState.value.downloadProgress.stage == ApkDownloadStage.DOWNLOADING ||
            apkDownloadJob?.isActive == true
        ) {
            return
        }
        if (!isUpdateDownloadLocked.compareAndSet(false, true)) return

        // Bloquear inmediatamente el botón antes de lanzar la corrutina
        _appUpdateState.update {
            it.copy(
                isDownloading = true,
                downloadProgress = it.downloadProgress.copy(
                    stage = ApkDownloadStage.DOWNLOADING,
                    errorMessage = ""
                ),
                statusMessage = "Verificando descarga de ${updateInfo.tagName}..."
            )
        }

        apkDownloadJob = launchSafe {
            try {
                val prefs = appUpdatePrefsRepository.getSnapshot()
                apkUpdateInstaller.startDownload(
                    updateInfo = updateInfo,
                    savedDownloadId = prefs.activeDownloadId,
                    savedDownloadTag = prefs.activeDownloadTag.ifBlank { prefs.lastDownloadedTag },
                    savedApkPath = prefs.downloadedApkPath,
                    onDownloadEnqueued = { downloadId ->
                        appUpdatePrefsRepository.saveActiveDownload(updateInfo.tagName, downloadId)
                    }
                ).collect { progress ->
                    handleApkDownloadProgress(updateInfo, progress)
                }
            } finally {
                isUpdateDownloadLocked.set(false)
                _appUpdateState.update { current ->
                    if (current.downloadProgress.stage != ApkDownloadStage.DOWNLOADING && current.isDownloading) {
                        current.copy(isDownloading = false)
                    } else if (current.downloadProgress.stage == ApkDownloadStage.DOWNLOADING) {
                        current.copy(isDownloading = false)
                    } else {
                        current
                    }
                }
            }
        }
    }

    private suspend fun handleApkDownloadProgress(
        updateInfo: GitHubAppUpdateInfo,
        progress: ApkDownloadProgress
    ) {
        val stillDownloading = progress.stage == ApkDownloadStage.DOWNLOADING
        _appUpdateState.update {
            it.copy(
                isDownloading = stillDownloading,
                downloadProgress = progress,
                statusMessage = when (progress.stage) {
                    ApkDownloadStage.DOWNLOADING -> "Descargando ${updateInfo.tagName} (${progress.percentInt}%)..."
                    ApkDownloadStage.READY_TO_INSTALL -> "Descarga lista para instalar (${updateInfo.tagName})."
                    ApkDownloadStage.FAILED -> progress.errorMessage
                    else -> it.statusMessage
                }
            )
        }
        when (progress.stage) {
            ApkDownloadStage.READY_TO_INSTALL -> {
                appUpdatePrefsRepository.saveCompletedDownload(
                    tagName = updateInfo.tagName,
                    apkPath = progress.localFilePath
                )
                launchInstallerAndUpdateState(progress.localFilePath, updateInfo.tagName)
            }
            ApkDownloadStage.FAILED -> {
                appUpdatePrefsRepository.clearActiveDownload()
            }
            else -> Unit
        }
    }

    fun retryInstallDownloadedApk() {
        val state = _appUpdateState.value
        val updateInfo = state.availableUpdate
        val tag = updateInfo?.tagName.orEmpty()
        val filePath = state.downloadProgress.localFilePath
        if (filePath.isNotBlank()) {
            launchInstallerAndUpdateState(filePath, tag)
            return
        }
        if (updateInfo == null) return
        launchSafe {
            val prefs = appUpdatePrefsRepository.getSnapshot()
            val existingFile = withContext(Dispatchers.IO) {
                apkUpdateInstaller.findExistingDownloadedApk(
                    updateInfo = updateInfo,
                    savedDownloadId = prefs.activeDownloadId,
                    savedDownloadTag = prefs.activeDownloadTag.ifBlank { prefs.lastDownloadedTag },
                    savedApkPath = prefs.downloadedApkPath
                )
            }
            if (existingFile != null) {
                launchInstallerAndUpdateState(existingFile.absolutePath, tag)
            } else {
                _appUpdateState.update {
                    it.copy(
                        isDownloading = false,
                        downloadProgress = ApkDownloadProgress(
                            stage = ApkDownloadStage.FAILED,
                            errorMessage = "El archivo APK no se encontró. Pulsa 'Actualizar Ahora' para descargarlo."
                        )
                    )
                }
            }
        }
    }

    private fun launchInstallerAndUpdateState(apkFilePath: String, tagName: String) {
        when (apkUpdateInstaller.launchApkInstaller(apkFilePath)) {
            ApkInstallLaunchResult.LAUNCHED -> {
                _appUpdateState.update {
                    it.copy(
                        isDownloading = false,
                        lastDownloadedTag = tagName.ifBlank { it.lastDownloadedTag },
                        statusMessage = "Instalador nativo abierto para $tagName."
                    )
                }
            }
            ApkInstallLaunchResult.NEEDS_UNKNOWN_SOURCES_PERMISSION -> {
                _appUpdateState.update {
                    it.copy(
                        isDownloading = false,
                        downloadProgress = it.downloadProgress.copy(
                            stage = ApkDownloadStage.PERMISSION_REQUIRED
                        ),
                        statusMessage = "Autoriza instalar apps de fuentes desconocidas y toca 'Instalar APK'."
                    )
                }
            }
            ApkInstallLaunchResult.FILE_MISSING -> {
                _appUpdateState.update {
                    it.copy(
                        isDownloading = false,
                        downloadProgress = ApkDownloadProgress(
                            stage = ApkDownloadStage.FAILED,
                            errorMessage = "El archivo APK descargado no se encontró. Pulsa 'Actualizar Ahora' para reintentar."
                        )
                    )
                }
            }
            ApkInstallLaunchResult.FAILED -> {
                _appUpdateState.update {
                    it.copy(
                        isDownloading = false,
                        downloadProgress = it.downloadProgress.copy(
                            stage = ApkDownloadStage.FAILED,
                            errorMessage = "No se pudo abrir el instalador nativo. Usa 'Abrir descarga en navegador'."
                        )
                    )
                }
            }
        }
    }

    fun setForegroundResumed(resumed: Boolean) {
        if (isForegroundResumed == resumed) return
        isForegroundResumed = resumed
        if (resumed) {
            val state = _appUpdateState.value
            val dl = state.downloadProgress
            if (dl.stage == ApkDownloadStage.PERMISSION_REQUIRED &&
                dl.localFilePath.isNotBlank() &&
                apkUpdateInstaller.canRequestPackageInstalls()
            ) {
                launchInstallerAndUpdateState(
                    apkFilePath = dl.localFilePath,
                    tagName = state.availableUpdate?.tagName.orEmpty()
                )
            }
        }
        evaluatePollingState()
    }

    fun onRouteChanged(route: String) {
        if (currentRoute == route) return
        currentRoute = route
        ensureTabDataLoadedForCurrentSport(route)
        evaluatePollingState()
    }

    private fun ensureTabDataLoadedForCurrentSport(route: String) {
        val activeSport = _selectedSport.value
        val defaultLeagueSlug = if (activeSport == SportMode.AMERICAN_FOOTBALL) "nfl" else "esp.1"
        when (route) {
            ROUTE_MATCHES -> {
                val scopeKey = "${activeSport.name}_${_matchesState.value.selectedLeagueSlug}_${_matchesState.value.selectedDateOption.name}"
                if ((_matchesState.value.selectedSport != activeSport || loadedMatchesScopeKey != scopeKey) &&
                    matchesLoadJob?.isActive != true
                ) {
                    loadMatches(showFullLoader = _matchesState.value.matches.isEmpty(), forceRefresh = true)
                }
            }
            ROUTE_LIVE -> {
                if ((_liveMatchesState.value.selectedSport != activeSport || !hasLoadedLiveForCurrentSport) &&
                    liveLoadJob?.isActive != true
                ) {
                    loadLiveMatches(showFullLoader = _liveMatchesState.value.matches.isEmpty())
                }
            }
            ROUTE_FAVORITES_CALENDAR -> {
                syncFavoriteTeamsCalendars(latestAlertPrefs.favoriteTeamsMeta)
            }
            ROUTE_STANDINGS -> {
                if ((_standingsState.value.selectedSport != activeSport || _standingsState.value.rows.isEmpty()) &&
                    standingsJob?.isActive != true
                ) {
                    val slug = if (_standingsState.value.selectedSport == activeSport) {
                        _standingsState.value.selectedLeagueSlug
                    } else defaultLeagueSlug
                    loadStandings(slug)
                }
            }
            ROUTE_PREDICTOR -> {
                refreshDailyRadar(forceRefresh = false)
                if ((_predictorState.value.selectedSport != activeSport || _predictorState.value.teams.isEmpty()) &&
                    predictorJob?.isActive != true
                ) {
                    val slug = if (_predictorState.value.selectedSport == activeSport) {
                        _predictorState.value.selectedLeagueSlug
                    } else defaultLeagueSlug
                    loadPredictorLeague(slug)
                }
            }
            ROUTE_PLAYERS -> {
                if ((_playersState.value.selectedSport != activeSport || _playersState.value.teams.isEmpty()) &&
                    playersJob?.isActive != true
                ) {
                    val slug = if (_playersState.value.selectedSport == activeSport) {
                        _playersState.value.selectedLeagueSlug
                    } else defaultLeagueSlug
                    loadPlayersLeague(slug)
                }
            }
        }
    }

    private fun evaluatePollingState() {
        val resumed = isForegroundResumed
        val route = currentRoute
        val sport = _selectedSport.value

        // 1. Lista principal de partidos: solo si está en primer plano, en pestaña Partidos y hay al menos 1 partido EN VIVO
        val matchesHasLive = _matchesState.value.matches.any { it.status == MatchStatus.LIVE }
        if (resumed && route == ROUTE_MATCHES && matchesHasLive) {
            startListPollingIfNeeded(sport)
        } else {
            listPollingJob?.cancel()
            listPollingJob = null
        }

        // 2. Centro En Vivo: solo si está en primer plano, en pestaña En Vivo y hay al menos 1 partido EN VIVO
        val liveCenterHasLive = _liveMatchesState.value.matches.any { it.status == MatchStatus.LIVE }
        if (resumed && route == ROUTE_LIVE && liveCenterHasLive) {
            startLiveCenterPollingIfNeeded(sport)
        } else {
            liveCenterPollingJob?.cancel()
            liveCenterPollingJob = null
        }

        // 3. Detalle del partido: si está EN VIVO (cada 20s) o en ventana PRE < 90 min (cada 60s para detectar alineaciones confirmadas)
        val detailMatch = _detailState.value.match
        if (
            resumed &&
            route == ROUTE_MATCH_DETAIL &&
            detailMatch != null &&
            (detailMatch.status == MatchStatus.LIVE || detailMatch.isInPreMatchLineupWindow())
        ) {
            startDetailPollingIfNeeded(detailMatch.leagueSlug, detailMatch.id)
        } else {
            detailPollingJob?.cancel()
            detailPollingJob = null
        }

        // 4. Vigilante de alertas instantáneas en primer plano: solo deporte activo, cada 30s y si hay partidos en vivo o próximos al arranque
        val prefs = latestAlertPrefs
        val hasAlertTargets = prefs.scheduledAlertMatchIds.isNotEmpty() ||
            prefs.watchedMatchesMeta.isNotEmpty() ||
            prefs.favoriteTeamIds.isNotEmpty() ||
            prefs.favoriteLeagueSlugs.isNotEmpty() ||
            (prefs.notifyLivePressure && prefs.pressureScopeAllLive)
        val nowMs = System.currentTimeMillis()
        val hasNearKickoffMatch = _matchesState.value.matches.any { match ->
            val isFavOrBell = match.id in prefs.scheduledAlertMatchIds ||
                match.homeTeam.id in prefs.favoriteTeamIds ||
                match.awayTeam.id in prefs.favoriteTeamIds
            val windowMs = if (isFavOrBell) 75L * 60_000L else 15L * 60_000L
            match.status == MatchStatus.PRE &&
                match.dateEpochMs > 0L &&
                (match.dateEpochMs - nowMs) in (-15L * 60_000L)..windowMs
        } || prefs.watchedMatchesMeta.any { it.isImminentOrLive(nowMs) || it.isInLineupWatchWindow(nowMs) }
        val hasActiveLiveAnywhere = matchesHasLive || liveCenterHasLive || detailMatch?.status == MatchStatus.LIVE
        if (resumed && prefs.notificationsEnabled && hasAlertTargets && (hasActiveLiveAnywhere || hasNearKickoffMatch)) {
            startInstantAlertsWatcherIfNeeded(sport)
        } else {
            instantAlertsJob?.cancel()
            instantAlertsJob = null
        }
    }

    fun selectSport(sport: SportMode) {
        if (_selectedSport.value == sport) return
        matchesLoadJob?.cancel()
        liveLoadJob?.cancel()
        standingsJob?.cancel()
        predictorJob?.cancel()
        playersJob?.cancel()
        listPollingJob?.cancel()
        liveCenterPollingJob?.cancel()
        instantAlertsJob?.cancel()
        matchesSearchJob?.cancel()
        globalSearchDaysJob?.cancel()

        _selectedSport.value = sport
        hasLoadedLiveForCurrentSport = false
        loadedMatchesScopeKey = null

        val defaultAllSlug = SupportedLeagues.allChipFor(sport).slug
        val defaultLeagueSlug = if (sport == SportMode.AMERICAN_FOOTBALL) "nfl" else "esp.1"

        val cachedScopeMap = snapshotCachedDaysForScope(sport, defaultAllSlug)
        val activeDateOpt = _matchesState.value.selectedDateOption
        val cachedForActiveDate = cachedScopeMap[activeDateOpt]
        _matchesState.update {
            it.copy(
                selectedSport = sport,
                selectedLeagueCategory = LeagueCategory.ALL,
                selectedLeagueSlug = defaultAllSlug,
                selectedStatusFilter = MatchStatusFilter.ALL,
                searchQuery = "",
                globalSearchMatchesByDate = emptyMap(),
                searchMatchedTeams = emptyList(),
                isSearchingMatchesAndTeams = false,
                isLoadingGlobalSearchDays = false,
                matches = cachedForActiveDate.orEmpty(),
                matchesByDate = cachedScopeMap,
                loadingDates = if (currentRoute == ROUTE_MATCHES && cachedForActiveDate == null) setOf(activeDateOpt) else emptySet(),
                errorByDate = emptyMap(),
                isLoading = currentRoute == ROUTE_MATCHES && cachedForActiveDate == null,
                isRefreshing = false,
                errorMessage = null,
                isShowingCachedData = false,
                cachedDataTimestampText = ""
            )
        }
        _liveMatchesState.update {
            it.copy(
                selectedSport = sport,
                matches = emptyList(),
                isLoading = currentRoute == ROUTE_LIVE,
                isRefreshing = false,
                errorMessage = null,
                isShowingCachedData = false,
                cachedDataTimestampText = ""
            )
        }
        _standingsState.update {
            it.copy(
                selectedSport = sport,
                selectedLeagueCategory = LeagueCategory.ALL,
                selectedLeagueSlug = defaultLeagueSlug,
                rows = emptyList(),
                isLoading = currentRoute == ROUTE_STANDINGS,
                errorMessage = null
            )
        }
        val radarForSport = computeDailyRadarTrends(
            todayMatches = collectMatchesPoolForDay(sport, DateFilterOption.TODAY),
            tomorrowMatches = collectMatchesPoolForDay(sport, DateFilterOption.TOMORROW),
            maxItems = 5
        )
        _predictorState.update {
            it.copy(
                selectedSport = sport,
                selectedLeagueCategory = LeagueCategory.ALL,
                selectedLeagueSlug = defaultLeagueSlug,
                teams = emptyList(),
                homeTeam = null,
                dailyRadarTrends = radarForSport,
                isLoadingDailyRadar = false,
                awayTeam = null,
                simulatedMatch = null,
                aiState = AiAnalysisUiState.Idle,
                isLoadingTeams = currentRoute == ROUTE_PREDICTOR,
                errorMessage = null
            )
        }
        standalonePlayerAiJobs.values.forEach { it.cancel() }
        standalonePlayerAiJobs.clear()
        _playersState.update {
            it.copy(
                selectedSport = sport,
                selectedLeagueCategory = LeagueCategory.ALL,
                selectedLeagueSlug = defaultLeagueSlug,
                teams = emptyList(),
                selectedTeam = null,
                overview = null,
                positionFilter = PlayerPositionFilter.ALL,
                searchQuery = "",
                isLoadingTeams = currentRoute == ROUTE_PLAYERS,
                isLoadingPlayers = currentRoute == ROUTE_PLAYERS,
                errorMessage = null,
                playerAiStates = emptyMap()
            )
        }
        _parlayCandidatePool.value = emptyList()

        // Cargar bajo demanda únicamente la pestaña activa
        ensureTabDataLoadedForCurrentSport(currentRoute)
        evaluatePollingState()
    }

    fun selectMatchesLeagueCategory(category: LeagueCategory) {
        val current = _matchesState.value
        if (current.selectedLeagueCategory == category) return
        val allSlug = SupportedLeagues.allChipFor(current.selectedSport).slug
        val slugStillMatches = current.selectedLeagueSlug == allSlug ||
            category == LeagueCategory.ALL ||
            SupportedLeagues.categoryOf(current.selectedLeagueSlug) == category
        val nextSlug = if (slugStillMatches) current.selectedLeagueSlug else allSlug
        _matchesState.update {
            it.copy(
                selectedLeagueCategory = category,
                selectedLeagueSlug = nextSlug
            )
        }
        if (!slugStillMatches) {
            loadMatches(showFullLoader = true, forceRefresh = true)
        }
    }

    fun selectStandingsLeagueCategory(category: LeagueCategory) {
        val currentSport = _standingsState.value.selectedSport
        _standingsState.update { it.copy(selectedLeagueCategory = category) }
        val currentSlug = _standingsState.value.selectedLeagueSlug
        if (category != LeagueCategory.ALL && SupportedLeagues.categoryOf(currentSlug) != category) {
            SupportedLeagues.leaguesFor(currentSport, category).firstOrNull()?.let { first ->
                loadStandings(first.slug)
            }
        }
    }

    fun selectPlayersLeagueCategory(category: LeagueCategory) {
        val currentSport = _playersState.value.selectedSport
        _playersState.update { it.copy(selectedLeagueCategory = category) }
        val currentSlug = _playersState.value.selectedLeagueSlug
        if (category != LeagueCategory.ALL && SupportedLeagues.categoryOf(currentSlug) != category) {
            SupportedLeagues.leaguesFor(currentSport, category).firstOrNull()?.let { first ->
                loadPlayersLeague(first.slug)
            }
        }
    }

    fun selectPredictorLeagueCategory(category: LeagueCategory) {
        val currentSport = _predictorState.value.selectedSport
        _predictorState.update { it.copy(selectedLeagueCategory = category) }
        val currentSlug = _predictorState.value.selectedLeagueSlug
        if (category != LeagueCategory.ALL && SupportedLeagues.categoryOf(currentSlug) != category) {
            SupportedLeagues.leaguesFor(currentSport, category).firstOrNull()?.let { first ->
                loadPredictorLeague(first.slug)
            }
        }
    }

    fun selectLeague(slug: String) {
        if (_matchesState.value.selectedLeagueSlug == slug) return
        val sport = _selectedSport.value
        val activeDate = _matchesState.value.selectedDateOption
        val scopeCache = snapshotCachedDaysForScope(sport, slug)
        val memEntry = inMemoryDayCache[dayCacheKey(sport, slug, activeDate)]
        _matchesState.update {
            it.copy(
                selectedLeagueSlug = slug,
                matches = memEntry?.matches.orEmpty(),
                matchesByDate = scopeCache,
                loadingDates = if (memEntry == null) setOf(activeDate) else emptySet(),
                errorByDate = emptyMap(),
                isLoading = memEntry == null,
                isRefreshing = false,
                errorMessage = null,
                lastUpdatedText = memEntry?.updatedText ?: it.lastUpdatedText
            )
        }
        if (memEntry != null) {
            loadedMatchesScopeKey = dayCacheKey(sport, slug, activeDate)
            evaluatePollingState()
            preloadAdjacentQuickDays(sport, slug)
            if (activeDate == DateFilterOption.TODAY && (System.currentTimeMillis() - memEntry.fetchedAtMs) > 60_000L) {
                loadMatches(showFullLoader = false, forceRefresh = true, silentBackground = true)
            }
        } else {
            loadMatches(showFullLoader = true, forceRefresh = false)
        }
    }

    fun selectDateOption(option: DateFilterOption) {
        if (_matchesState.value.selectedDateOption == option) return
        val sport = _selectedSport.value
        val league = _matchesState.value.selectedLeagueSlug
        val memEntry = inMemoryDayCache[dayCacheKey(sport, league, option)]
        _matchesState.update { state ->
            val adjustedStatus = when {
                (option == DateFilterOption.PAST_WEEK || option == DateFilterOption.YESTERDAY) &&
                    (state.selectedStatusFilter == MatchStatusFilter.LIVE || state.selectedStatusFilter == MatchStatusFilter.UPCOMING) ->
                    MatchStatusFilter.ALL
                (option == DateFilterOption.TOMORROW || option == DateFilterOption.NEXT_DAYS) &&
                    (state.selectedStatusFilter == MatchStatusFilter.LIVE || state.selectedStatusFilter == MatchStatusFilter.FINISHED) ->
                    MatchStatusFilter.ALL
                else -> state.selectedStatusFilter
            }
            if (memEntry != null) {
                state.copy(
                    selectedDateOption = option,
                    selectedStatusFilter = adjustedStatus,
                    matches = memEntry.matches,
                    matchesByDate = state.matchesByDate + (option to memEntry.matches),
                    loadingDates = state.loadingDates - option,
                    errorByDate = state.errorByDate - option,
                    isLoading = false,
                    isRefreshing = false,
                    errorMessage = null,
                    lastUpdatedText = memEntry.updatedText,
                    isShowingCachedData = false,
                    cachedDataTimestampText = ""
                )
            } else {
                state.copy(
                    selectedDateOption = option,
                    selectedStatusFilter = adjustedStatus,
                    matches = state.matchesByDate[option].orEmpty(),
                    loadingDates = if (option in state.matchesByDate) state.loadingDates else state.loadingDates + option,
                    isLoading = option !in state.matchesByDate,
                    isRefreshing = false,
                    errorMessage = null
                )
            }
        }
        if (memEntry != null) {
            matchesLoadJob?.cancel()
            loadedMatchesScopeKey = dayCacheKey(sport, league, option)
            evaluatePollingState()
            preloadAdjacentQuickDays(sport, league)
            val cacheAgeMs = System.currentTimeMillis() - memEntry.fetchedAtMs
            val shouldSilentRefresh = (option == DateFilterOption.TODAY && cacheAgeMs > 45_000L) ||
                (option != DateFilterOption.TODAY && cacheAgeMs > 10 * 60_000L)
            if (shouldSilentRefresh) {
                loadMatches(showFullLoader = false, forceRefresh = true, silentBackground = true)
            }
        } else {
            loadMatches(showFullLoader = true, forceRefresh = false)
        }
    }

    fun selectStatusFilter(filter: MatchStatusFilter) {
        val current = _matchesState.value
        val shouldLoadTodayForLive = (filter == MatchStatusFilter.LIVE || filter == MatchStatusFilter.NEXT_2_HOURS) &&
            current.selectedDateOption != DateFilterOption.TODAY
        val shouldLoadPastWeek = filter == MatchStatusFilter.FINISHED &&
            (current.selectedDateOption == DateFilterOption.TOMORROW ||
                current.selectedDateOption == DateFilterOption.NEXT_DAYS ||
                (current.selectedDateOption == DateFilterOption.TODAY && current.finishedCount == 0))
        val shouldLoadNextDays = filter == MatchStatusFilter.UPCOMING &&
            (current.selectedDateOption == DateFilterOption.PAST_WEEK ||
                current.selectedDateOption == DateFilterOption.YESTERDAY)

        when {
            shouldLoadTodayForLive -> {
                val memToday = inMemoryDayCache[dayCacheKey(_selectedSport.value, current.selectedLeagueSlug, DateFilterOption.TODAY)]
                _matchesState.update {
                    it.copy(
                        selectedStatusFilter = filter,
                        selectedDateOption = DateFilterOption.TODAY,
                        matches = memToday?.matches ?: it.matchesByDate[DateFilterOption.TODAY].orEmpty(),
                        isLoading = memToday == null,
                        isRefreshing = false,
                        errorMessage = null,
                        lastUpdatedText = memToday?.updatedText ?: it.lastUpdatedText
                    )
                }
                if (memToday != null) {
                    evaluatePollingState()
                    if ((System.currentTimeMillis() - memToday.fetchedAtMs) > 45_000L) {
                        loadMatches(showFullLoader = false, forceRefresh = true, silentBackground = true)
                    }
                } else {
                    loadMatches(showFullLoader = true, forceRefresh = false)
                }
            }
            shouldLoadPastWeek -> {
                _matchesState.update {
                    it.copy(
                        selectedStatusFilter = filter,
                        selectedDateOption = DateFilterOption.PAST_WEEK
                    )
                }
                loadMatches(showFullLoader = true, forceRefresh = false)
            }
            shouldLoadNextDays -> {
                _matchesState.update {
                    it.copy(
                        selectedStatusFilter = filter,
                        selectedDateOption = DateFilterOption.NEXT_DAYS
                    )
                }
                loadMatches(showFullLoader = true, forceRefresh = false)
            }
            else -> {
                _matchesState.update { it.copy(selectedStatusFilter = filter) }
            }
        }
    }

    fun updateSearchQuery(query: String) {
        val activeSport = _selectedSport.value
        val allSlug = SupportedLeagues.allChipFor(activeSport).slug
        val trimmed = query.trim()

        val quickDaysSnap = if (trimmed.isNotEmpty()) snapshotGlobalSearchQuickDays(activeSport) else emptyMap()
        val instantPlayers = if (trimmed.length >= 2) {
            collectInstantMatchdayPlayers(activeSport, trimmed, quickDaysSnap.values.flatten())
        } else {
            emptyList()
        }

        _matchesState.update {
            it.copy(
                searchQuery = query,
                globalSearchMatchesByDate = quickDaysSnap,
                searchMatchedPlayers = instantPlayers
            )
        }

        matchesSearchJob?.cancel()
        if (trimmed.isEmpty()) {
            globalSearchDaysJob?.cancel()
            _matchesState.update {
                it.copy(
                    searchMatchedTeams = emptyList(),
                    searchMatchedPlayers = emptyList(),
                    isSearchingMatchesAndTeams = false,
                    isSearchingPlayers = false,
                    isLoadingGlobalSearchDays = false
                )
            }
            return
        }

        // Asegurar que Ayer, Hoy y Mañana de TODAS las ligas estén disponibles para filtrar en tiempo real
        val quickDays = listOf(DateFilterOption.YESTERDAY, DateFilterOption.TODAY, DateFilterOption.TOMORROW)
        val missingAllDays = quickDays.filter { opt ->
            inMemoryDayCache[dayCacheKey(activeSport, allSlug, opt)] == null
        }
        if (missingAllDays.isNotEmpty() && globalSearchDaysJob?.isActive != true) {
            globalSearchDaysJob = viewModelScope.launch(Dispatchers.IO + safeCoroutineHandler) {
                _matchesState.update { it.copy(isLoadingGlobalSearchDays = true) }
                try {
                    coroutineScope {
                        missingAllDays.map { opt ->
                            async {
                                if (!isActive || _selectedSport.value != activeSport) return@async
                                val key = dayCacheKey(activeSport, allSlug, opt)
                                if (inMemoryDayCache[key] != null) return@async

                                val local = if (opt != DateFilterOption.TODAY) {
                                    runCatching {
                                        matchesCacheRepository.loadFreshScheduleCache(activeSport, allSlug, opt)
                                    }.getOrNull()
                                } else null

                                if (local != null && local.matches.isNotEmpty()) {
                                    storeDayInMemory(activeSport, allSlug, opt, local.matches, local.savedAtDisplay)
                                    return@async
                                }

                                val fetched = runCatching {
                                    if (activeSport == SportMode.AMERICAN_FOOTBALL) {
                                        americanRepository.fetchMatches(allSlug, opt)
                                    } else {
                                        repository.fetchMatches(allSlug, opt)
                                    }
                                }.getOrNull() ?: return@async

                                if (!isActive || _selectedSport.value != activeSport) return@async
                                if (fetched.isNotEmpty()) {
                                    runCatching {
                                        matchesCacheRepository.saveMatches(activeSport, allSlug, opt, fetched)
                                    }
                                }
                                storeDayInMemory(activeSport, allSlug, opt, fetched, nowTimeString())
                            }
                        }.forEach { it.await() }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Global search multi-day fetch skipped: ${e.message}")
                } finally {
                    if (_selectedSport.value == activeSport) {
                        _matchesState.update {
                            val updatedQuick = if (it.isGlobalSearchActive) {
                                snapshotGlobalSearchQuickDays(activeSport)
                            } else it.globalSearchMatchesByDate
                            val refreshedPlayers = if (it.searchQuery.trim().length >= 2) {
                                mergePlayerSearchResults(
                                    local = collectInstantMatchdayPlayers(activeSport, it.searchQuery.trim(), updatedQuick.values.flatten()),
                                    remote = it.searchMatchedPlayers,
                                    query = it.searchQuery.trim(),
                                    matchdayMatches = updatedQuick.values.flatten()
                                )
                            } else it.searchMatchedPlayers
                            it.copy(
                                globalSearchMatchesByDate = updatedQuick,
                                searchMatchedPlayers = refreshedPlayers,
                                isLoadingGlobalSearchDays = false
                            )
                        }
                    }
                }
            }
        }

        if (trimmed.length < 2) {
            _matchesState.update {
                it.copy(
                    searchMatchedTeams = emptyList(),
                    searchMatchedPlayers = emptyList(),
                    isSearchingMatchesAndTeams = false,
                    isSearchingPlayers = false
                )
            }
            return
        }

        matchesSearchJob = launchSafe {
            _matchesState.update {
                it.copy(
                    isSearchingMatchesAndTeams = true,
                    isSearchingPlayers = true
                )
            }
            delay(120)
            try {
                val currentGlobalPool = _matchesState.value.globalSearchMatchesByDate.values.flatten()
                val loadedPool = (_matchesState.value.matches + _liveMatchesState.value.matches + currentGlobalPool)
                    .distinctBy { it.id }

                if (activeSport == SportMode.AMERICAN_FOOTBALL) {
                    val nfl = runCatching { americanRepository.fetchLeagueTeams("nfl") }.getOrDefault(emptyList())
                    val ncaa = runCatching { americanRepository.fetchLeagueTeams("college-football") }.getOrDefault(emptyList())
                    val teams = (nfl + ncaa).filter {
                        normalizeSearchText(it.name).contains(normalizeSearchText(trimmed)) ||
                            normalizeSearchText(it.shortName).contains(normalizeSearchText(trimmed))
                    }.distinctBy { it.teamId }.take(15)
                    val remotePlayers = runCatching {
                        americanRepository.searchPlayersForGlobalSearch(
                            query = trimmed,
                            loadedMatches = loadedPool,
                            matchedTeams = teams
                        )
                    }.getOrDefault(emptyList())
                    val mergedPlayers = mergePlayerSearchResults(
                        local = collectInstantMatchdayPlayers(activeSport, trimmed, loadedPool),
                        remote = remotePlayers,
                        query = trimmed,
                        matchdayMatches = loadedPool
                    )
                    _matchesState.update {
                        it.copy(
                            searchMatchedTeams = teams,
                            searchMatchedPlayers = mergedPlayers,
                            isSearchingMatchesAndTeams = false,
                            isSearchingPlayers = false
                        )
                    }
                } else {
                    val teamsDef = async(Dispatchers.IO) {
                        runCatching { repository.searchTeamsWorldwide(trimmed, loadedPool) }.getOrDefault(emptyList())
                    }
                    val upcomingDef = async(Dispatchers.IO) {
                        runCatching { repository.fetchUpcomingPool14Days() }.getOrDefault(emptyList())
                    }
                    val teams = teamsDef.await()
                    val remotePlayersDef = async(Dispatchers.IO) {
                        runCatching {
                            repository.searchPlayersForGlobalSearch(
                                query = trimmed,
                                loadedMatches = loadedPool,
                                matchedTeams = teams
                            )
                        }.getOrDefault(emptyList())
                    }
                    val upcomingPool = upcomingDef.await()
                    val remotePlayers = remotePlayersDef.await()
                    val mergedPlayers = mergePlayerSearchResults(
                        local = collectInstantMatchdayPlayers(activeSport, trimmed, loadedPool),
                        remote = remotePlayers,
                        query = trimmed,
                        matchdayMatches = loadedPool
                    )
                    _matchesState.update {
                        it.copy(
                            searchMatchedTeams = teams,
                            searchMatchedPlayers = mergedPlayers,
                            upcomingSearchMatches = upcomingPool,
                            isSearchingMatchesAndTeams = false,
                            isSearchingPlayers = false
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Search expansion skipped: ${e.message}")
                _matchesState.update {
                    it.copy(
                        isSearchingMatchesAndTeams = false,
                        isSearchingPlayers = false
                    )
                }
            }
        }
    }

    private fun collectInstantMatchdayPlayers(
        sport: SportMode,
        query: String,
        quickDaysMatches: List<FootballMatch>
    ): List<FeaturedPlayerSummary> {
        val normQ = normalizeSearchText(query)
        if (normQ.length < 2) return emptyList()

        val allMatchesPool = buildList {
            addAll(quickDaysMatches)
            addAll(_matchesState.value.matches)
            addAll(_liveMatchesState.value.matches)
            _detailState.value.match?.let { add(it) }
            prefetchedLiveDetails.values.forEach { add(it.second) }
        }.filter { it.sport == sport }.distinctBy { it.id }

        val matchdayTeamIds = buildSet {
            allMatchesPool.forEach { m ->
                if (m.homeTeam.id.isNotBlank()) add(m.homeTeam.id)
                if (m.awayTeam.id.isNotBlank()) add(m.awayTeam.id)
            }
        }

        val candidates = linkedMapOf<String, FeaturedPlayerSummary>()

        fun richness(p: FeaturedPlayerSummary): Int =
            (if (p.recentMatches.isNotEmpty()) 40 else 0) +
                (if (p.seasonAppearances > 0 || p.seasonGoals > 0 || p.seasonAssists > 0) 20 else 0) +
                (if (p.currentMatchStats != null) 15 else 0) +
                (if (p.headshotUrl.isNotBlank()) 10 else 0) +
                (if (p.jersey.isNotBlank()) 5 else 0)

        fun matchesQuery(p: FeaturedPlayerSummary): Boolean =
            normalizeSearchText(p.name).contains(normQ) ||
                normalizeSearchText(p.shortName).contains(normQ) ||
                normalizeSearchText(p.teamName).contains(normQ) ||
                normalizeSearchText(p.teamAbbr).contains(normQ) ||
                (p.jersey.isNotBlank() && p.jersey == normQ)

        fun addCandidate(p: FeaturedPlayerSummary) {
            if (p.name.isBlank() || !matchesQuery(p)) return
            val key = "${normalizeSearchText(p.name)}_${p.teamId.ifBlank { normalizeSearchText(p.teamName) }}"
            val existing = candidates[key]
            if (existing == null || richness(p) > richness(existing)) {
                candidates[key] = p
            }
        }

        // 1. Cached overviews & Players tab overview
        val cachedOverviews = if (sport == SportMode.AMERICAN_FOOTBALL) {
            americanRepository.getCachedOverviewPlayers()
        } else {
            repository.getCachedOverviewPlayers()
        }
        cachedOverviews.forEach(::addCandidate)
        _playersState.value.overview?.allPlayers
            ?.filter { it.sport == sport }
            ?.forEach(::addCandidate)

        // 2. Match featuredPlayers, homePlayers, awayPlayers, lineups, and goalscorers/events
        allMatchesPool.forEach { m ->
            (m.featuredPlayers + m.homePlayers + m.awayPlayers).forEach(::addCandidate)

            fun addFromLineup(lineup: TeamLineup?, team: TeamSummary, isHome: Boolean) {
                lineup?.players?.forEach { lp ->
                    if (lp.name.isBlank()) return@forEach
                    val pos = lp.position.ifBlank { "MED" }
                    addCandidate(
                        FeaturedPlayerSummary(
                            id = "ln_${team.id}_${normalizeSearchText(lp.name)}",
                            name = lp.name,
                            shortName = lp.name,
                            jersey = lp.jersey,
                            position = pos,
                            headshotUrl = "",
                            teamId = team.id,
                            teamName = team.shortName.ifBlank { team.name },
                            teamAbbr = team.abbreviation.ifBlank { team.shortName.take(3).uppercase() },
                            isHome = isHome,
                            highlightTag = if (lp.isStarter) "Titular en la jornada" else "Convocado en la jornada",
                            impactRankScore = if (lp.isStarter) 2.8 else 1.5,
                            sport = sport,
                            heatmapZoneLabel = when (pos.uppercase()) {
                                "POR", "GK" -> "Área Propia y Salida"
                                "DEF" -> "Zaga Central / Banda"
                                "MED" -> "Mediocampo y 3/4"
                                "DEL" -> "Área Rival y Media Luna"
                                else -> "Zona Mixta"
                            }
                        )
                    )
                }
            }
            addFromLineup(m.homeLineup, m.homeTeam, true)
            addFromLineup(m.awayLineup, m.awayTeam, false)

            // Scorers & key event protagonists in Today/Yesterday/Tomorrow scoreboards
            m.events
                .filter { it.playerName.isNotBlank() && it.kind != EventKind.OTHER }
                .groupBy { "${normalizeSearchText(it.playerName)}_${it.isHome}" }
                .values
                .forEach { evList ->
                    val first = evList.first()
                    val team = if (first.isHome) m.homeTeam else m.awayTeam
                    val goalsCount = evList.count { it.kind == EventKind.GOAL || it.kind == EventKind.PENALTY_GOAL }
                    val yellowCount = evList.count { it.kind == EventKind.YELLOW_CARD }
                    val redCount = evList.count { it.kind == EventKind.RED_CARD }
                    val tag = when {
                        goalsCount >= 2 -> "⚽ Doblete en la jornada ($goalsCount goles)"
                        goalsCount == 1 -> "⚽ Gol hoy (${evList.first { it.kind == EventKind.GOAL || it.kind == EventKind.PENALTY_GOAL }.minuteDisplay})"
                        redCount > 0 -> "🟥 Expulsado en la jornada"
                        yellowCount > 0 -> "🟨 Amonestado en la jornada"
                        else -> "Protagonista en la jornada"
                    }
                    addCandidate(
                        FeaturedPlayerSummary(
                            id = "ev_${team.id}_${normalizeSearchText(first.playerName)}",
                            name = first.playerName,
                            shortName = first.playerName,
                            jersey = "",
                            position = if (goalsCount > 0) "DEL" else "MED",
                            headshotUrl = "",
                            teamId = team.id,
                            teamName = team.shortName.ifBlank { team.name },
                            teamAbbr = team.abbreviation.ifBlank { team.shortName.take(3).uppercase() },
                            isHome = first.isHome,
                            seasonGoals = goalsCount,
                            seasonYellowCards = yellowCount,
                            seasonRedCards = redCount,
                            currentMatchStats = PlayerMatchStatLine(
                                eventId = m.id,
                                dateDisplay = m.localDateDisplay,
                                opponentName = if (first.isHome) m.awayTeam.shortName else m.homeTeam.shortName,
                                matchScoreDisplay = "${m.homeTeam.score ?: 0} - ${m.awayTeam.score ?: 0}",
                                isHomeMatch = first.isHome,
                                starter = true,
                                subbedIn = false,
                                goals = goalsCount,
                                yellowCards = yellowCount,
                                redCards = redCount
                            ),
                            highlightTag = tag,
                            impactRankScore = 3.5 + goalsCount * 4.0,
                            sport = sport,
                            heatmapZoneLabel = if (goalsCount > 0) "Área Rival y Media Luna" else "Mediocampo y 3/4"
                        )
                    )
                }
        }

        return candidates.values
            .sortedWith(
                compareByDescending<FeaturedPlayerSummary> { it.teamId.isNotBlank() && it.teamId in matchdayTeamIds }
                    .thenByDescending { normalizeSearchText(it.name).contains(normQ) }
                    .thenByDescending { normalizeSearchText(it.name).startsWith(normQ) }
                    .thenByDescending { it.impactRankScore }
                    .thenByDescending { it.seasonGoals * 3 + it.seasonAssists * 2 }
                    .thenBy { it.name }
            )
            .take(12)
    }

    private fun mergePlayerSearchResults(
        local: List<FeaturedPlayerSummary>,
        remote: List<FeaturedPlayerSummary>,
        query: String,
        matchdayMatches: List<FootballMatch>
    ): List<FeaturedPlayerSummary> {
        val normQ = normalizeSearchText(query)
        val matchdayTeamIds = buildSet {
            matchdayMatches.forEach { m ->
                if (m.homeTeam.id.isNotBlank()) add(m.homeTeam.id)
                if (m.awayTeam.id.isNotBlank()) add(m.awayTeam.id)
            }
        }
        val merged = linkedMapOf<String, FeaturedPlayerSummary>()

        fun richness(p: FeaturedPlayerSummary): Int =
            (if (p.recentMatches.isNotEmpty()) 40 else 0) +
                (if (p.seasonAppearances > 0 || p.seasonGoals > 0 || p.seasonAssists > 0) 20 else 0) +
                (if (p.currentMatchStats != null) 15 else 0) +
                (if (p.headshotUrl.isNotBlank()) 10 else 0) +
                (if (p.jersey.isNotBlank()) 5 else 0)

        (local + remote).forEach { p ->
            if (p.name.isBlank()) return@forEach
            val key = "${normalizeSearchText(p.name)}_${p.teamId.ifBlank { normalizeSearchText(p.teamName) }}"
            val existing = merged[key]
            if (existing == null || richness(p) > richness(existing)) {
                merged[key] = if (existing != null) {
                    p.copy(
                        headshotUrl = p.headshotUrl.ifBlank { existing.headshotUrl },
                        jersey = p.jersey.ifBlank { existing.jersey },
                        teamId = p.teamId.ifBlank { existing.teamId },
                        teamName = p.teamName.ifBlank { existing.teamName },
                        teamAbbr = p.teamAbbr.ifBlank { existing.teamAbbr },
                        currentMatchStats = p.currentMatchStats ?: existing.currentMatchStats
                    )
                } else p
            }
        }

        return merged.values
            .sortedWith(
                compareByDescending<FeaturedPlayerSummary> { it.teamId.isNotBlank() && it.teamId in matchdayTeamIds }
                    .thenByDescending { normalizeSearchText(it.name).contains(normQ) }
                    .thenByDescending { normalizeSearchText(it.name).startsWith(normQ) }
                    .thenByDescending { it.impactRankScore }
                    .thenByDescending { it.seasonGoals * 3 + it.seasonAssists * 2 + it.seasonAppearances }
                    .thenBy { it.name }
            )
            .take(12)
    }

    fun openSearchPlayerDetail(player: FeaturedPlayerSummary) {
        searchPlayerEnrichJob?.cancel()
        val needsEnrichment = player.recentMatches.isEmpty() && player.teamId.isNotBlank()
        _matchesState.update {
            it.copy(
                selectedSearchPlayer = player,
                isEnrichingSearchPlayer = needsEnrichment
            )
        }
        if (!needsEnrichment) return

        val allPool = (_matchesState.value.globalSearchMatchesByDate.values.flatten() +
            _matchesState.value.matches +
            _liveMatchesState.value.matches)
        val leagueHint = allPool.firstOrNull {
            it.homeTeam.id == player.teamId || it.awayTeam.id == player.teamId
        }?.leagueSlug.orEmpty()

        searchPlayerEnrichJob = launchSafe {
            try {
                val enriched = if (player.sport == SportMode.AMERICAN_FOOTBALL) {
                    americanRepository.enrichPlayerForDetailCard(player, leagueHint)
                } else {
                    repository.enrichPlayerForDetailCard(player, leagueHint)
                }
                val finalPlayer = enriched.copy(
                    currentMatchStats = enriched.currentMatchStats ?: player.currentMatchStats
                )
                _matchesState.update { st ->
                    if (st.selectedSearchPlayer?.id == player.id ||
                        normalizeSearchText(st.selectedSearchPlayer?.name.orEmpty()) == normalizeSearchText(player.name)
                    ) {
                        st.copy(
                            selectedSearchPlayer = finalPlayer,
                            isEnrichingSearchPlayer = false
                        )
                    } else {
                        st.copy(isEnrichingSearchPlayer = false)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Search player enrichment skipped: ${e.message}")
                _matchesState.update { it.copy(isEnrichingSearchPlayer = false) }
            }
        }
    }

    fun dismissSearchPlayerDetail() {
        searchPlayerEnrichJob?.cancel()
        _matchesState.update {
            it.copy(
                selectedSearchPlayer = null,
                isEnrichingSearchPlayer = false
            )
        }
    }

    fun analyzeSearchPlayerWithAi(player: FeaturedPlayerSummary) {
        val key = "${player.teamId}_${player.id}"
        searchPlayerAiJobs[key]?.cancel()
        searchPlayerAiJobs[key] = launchSafe {
            _matchesState.update { st ->
                st.copy(searchPlayerAiStates = st.searchPlayerAiStates + (key to PlayerAiUiState.Loading))
            }
            try {
                val allPool = (_matchesState.value.globalSearchMatchesByDate.values.flatten() +
                    _liveMatchesState.value.matches +
                    _matchesState.value.matches).distinctBy { it.id }
                val existing = allPool.firstOrNull {
                    it.sport == player.sport &&
                        (it.homeTeam.id == player.teamId || it.awayTeam.id == player.teamId) &&
                        it.status != MatchStatus.POST
                } ?: allPool.firstOrNull {
                    it.sport == player.sport &&
                        (it.homeTeam.id == player.teamId || it.awayTeam.id == player.teamId)
                }

                val contextMatch = existing ?: run {
                    val tSum = TeamSummary(
                        id = player.teamId.ifBlank { "team_search" },
                        name = player.teamName.ifBlank { "Club" },
                        shortName = player.teamName.ifBlank { "Club" },
                        abbreviation = player.teamAbbr.ifBlank { "CLB" },
                        logoUrl = "",
                        colorHex = "00E676"
                    )
                    val oppSum = TeamSummary(
                        id = "next_opp",
                        name = "Próximo Rival",
                        shortName = "Próximo Rival",
                        abbreviation = "RIV",
                        logoUrl = "",
                        colorHex = "00B0FF"
                    )
                    FootballMatch(
                        id = "ctx_search_${player.teamId}_${player.id}",
                        leagueSlug = "all",
                        leagueName = "Jornada Actual",
                        dateIso = "",
                        localTimeDisplay = "Próximo Juego",
                        localDateDisplay = "Temporada",
                        status = MatchStatus.PRE,
                        statusDetail = "Proyección de temporada",
                        clockDisplay = "0'",
                        currentMinute = 0,
                        venue = "",
                        homeTeam = tSum,
                        awayTeam = oppSum,
                        prediction = PoissonPredictionEngine.calculatePrediction(
                            homeTeam = tSum,
                            awayTeam = oppSum,
                            homeStanding = null,
                            awayStanding = null,
                            status = MatchStatus.PRE,
                            currentMinute = 0,
                            liveStats = emptyList()
                        ),
                        sport = player.sport
                    )
                }

                val alignedPlayer = player.copy(isHome = contextMatch.homeTeam.id == player.teamId)
                val projection = aiRepository.analyzePlayerProjection(contextMatch, alignedPlayer)
                _matchesState.update { st ->
                    st.copy(searchPlayerAiStates = st.searchPlayerAiStates + (key to PlayerAiUiState.Success(projection)))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Search player AI error: ${e.message}")
                _matchesState.update { st ->
                    st.copy(
                        searchPlayerAiStates = st.searchPlayerAiStates +
                            (key to PlayerAiUiState.Error("No se pudo generar el análisis IA en este momento."))
                    )
                }
            }
        }
    }

    private fun syncFavoriteTeamsMetadata(favoriteTeams: List<LeagueTeamOption>) {
        val favIds = favoriteTeams.map { it.teamId }.toSet()
        _favoritesCalendarState.update { current ->
            current.copy(
                favoriteTeams = favoriteTeams,
                calendarsByTeamId = current.calendarsByTeamId.filterKeys { it in favIds },
                aiSummariesByTeamId = current.aiSummariesByTeamId.filterKeys { it in favIds }
            )
        }
        favoriteCalendarJobs.keys.toList().forEach { id ->
            if (id !in favIds) {
                favoriteCalendarJobs.remove(id)?.cancel()
                favoriteAiJobs.remove(id)?.cancel()
            }
        }
    }

    private fun syncFavoriteTeamsCalendars(favoriteTeams: List<LeagueTeamOption>) {
        syncFavoriteTeamsMetadata(favoriteTeams)
        favoriteTeams.forEach { team ->
            val existing = _favoritesCalendarState.value.calendarsByTeamId[team.teamId]
            if (existing == null && favoriteCalendarJobs[team.teamId]?.isActive != true) {
                loadFavoriteTeamCalendar(team)
            }
        }
    }

    fun loadFavoriteTeamCalendar(team: LeagueTeamOption, forceRefresh: Boolean = false) {
        if (team.teamId.isBlank()) return
        favoriteCalendarJobs[team.teamId]?.cancel()
        favoriteCalendarJobs[team.teamId] = launchSafe {
            _favoritesCalendarState.update { state ->
                val prev = state.calendarsByTeamId[team.teamId] ?: FavoriteTeamCalendarData(team = team)
                state.copy(
                    calendarsByTeamId = state.calendarsByTeamId + (
                        team.teamId to prev.copy(isLoading = true, errorMessage = null)
                    )
                )
            }
            try {
                if (forceRefresh) {
                    repository.fetchUpcomingPool14Days(forceRefresh = true)
                }
                val knownPool = (_matchesState.value.matches +
                    _liveMatchesState.value.matches +
                    _matchesState.value.upcomingSearchMatches).distinctBy { it.id }
                val data = repository.fetchTeamCalendarOverview(team, knownPool)
                _favoritesCalendarState.update { state ->
                    state.copy(
                        calendarsByTeamId = state.calendarsByTeamId + (team.teamId to data)
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Favorite calendar load failed for ${team.shortName}", e)
                _favoritesCalendarState.update { state ->
                    val prev = state.calendarsByTeamId[team.teamId] ?: FavoriteTeamCalendarData(team = team)
                    state.copy(
                        calendarsByTeamId = state.calendarsByTeamId + (
                            team.teamId to prev.copy(
                                isLoading = false,
                                errorMessage = "No se pudo actualizar el calendario de ${team.shortName}."
                            )
                        )
                    )
                }
            }
        }
    }

    fun refreshAllFavoriteCalendars() {
        val teams = _favoritesCalendarState.value.favoriteTeams
        if (teams.isEmpty()) return
        launchSafe {
            _favoritesCalendarState.update { it.copy(isRefreshingAll = true) }
            runCatching { repository.fetchUpcomingPool14Days(forceRefresh = true) }
            teams.forEach { team ->
                loadFavoriteTeamCalendar(team, forceRefresh = false)
            }
            delay(400)
            _favoritesCalendarState.update { it.copy(isRefreshingAll = false) }
        }
    }

    fun updateFavoritesClubSearch(query: String) {
        _favoritesCalendarState.update { it.copy(clubSearchQuery = query) }
        favoritesSearchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            _favoritesCalendarState.update {
                it.copy(clubSearchResults = emptyList(), isSearchingClubs = false)
            }
            return
        }
        val activeSport = _selectedSport.value
        favoritesSearchJob = launchSafe {
            _favoritesCalendarState.update { it.copy(isSearchingClubs = true) }
            delay(280)
            try {
                val results = if (activeSport == SportMode.AMERICAN_FOOTBALL) {
                    val nfl = runCatching { americanRepository.fetchLeagueTeams("nfl") }.getOrDefault(emptyList())
                    val ncaa = runCatching { americanRepository.fetchLeagueTeams("college-football") }.getOrDefault(emptyList())
                    (nfl + ncaa).filter {
                        it.name.contains(trimmed, ignoreCase = true) ||
                            it.shortName.contains(trimmed, ignoreCase = true)
                    }.distinctBy { it.teamId }.take(20)
                } else {
                    val pool = (_matchesState.value.matches + _liveMatchesState.value.matches + _matchesState.value.upcomingSearchMatches)
                        .distinctBy { it.id }
                    repository.searchTeamsWorldwide(trimmed, pool)
                }
                _favoritesCalendarState.update {
                    it.copy(clubSearchResults = results, isSearchingClubs = false)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Club search error: ${e.message}")
                _favoritesCalendarState.update { it.copy(isSearchingClubs = false) }
            }
        }
    }

    fun generateFavoriteTeamAiSummary(teamId: String) {
        val calendar = _favoritesCalendarState.value.calendarsByTeamId[teamId] ?: return
        favoriteAiJobs[teamId]?.cancel()
        favoriteAiJobs[teamId] = launchSafe {
            _favoritesCalendarState.update { state ->
                state.copy(
                    aiSummariesByTeamId = state.aiSummariesByTeamId + (teamId to TeamAiSummaryUiState.Loading)
                )
            }
            try {
                val summary = aiRepository.generateFavoriteTeamSummary(calendar)
                _favoritesCalendarState.update { state ->
                    state.copy(
                        aiSummariesByTeamId = state.aiSummariesByTeamId + (teamId to TeamAiSummaryUiState.Success(summary))
                    )
                }
            } catch (e: TimeoutCancellationException) {
                _favoritesCalendarState.update { state ->
                    state.copy(
                        aiSummariesByTeamId = state.aiSummariesByTeamId + (
                            teamId to TeamAiSummaryUiState.Error("La IA tardó demasiado. Toca para reintentar.")
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Favorite team AI summary failed", e)
                _favoritesCalendarState.update { state ->
                    state.copy(
                        aiSummariesByTeamId = state.aiSummariesByTeamId + (
                            teamId to TeamAiSummaryUiState.Error(formatAiError(e))
                        )
                    )
                }
            }
        }
    }

    fun buildMatchSeedFromFixture(fixture: TeamScheduledFixture): FootballMatch {
        fixture.matchRef?.let { return it }
        val homeSummary = TeamSummary(
            id = fixture.homeTeamId,
            name = fixture.homeTeamName,
            shortName = fixture.homeTeamName,
            abbreviation = fixture.homeTeamName.take(3).uppercase(),
            logoUrl = fixture.homeTeamLogo,
            colorHex = "00E676"
        )
        val awaySummary = TeamSummary(
            id = fixture.awayTeamId,
            name = fixture.awayTeamName,
            shortName = fixture.awayTeamName,
            abbreviation = fixture.awayTeamName.take(3).uppercase(),
            logoUrl = fixture.awayTeamLogo,
            colorHex = "00B0FF"
        )
        val status = if (fixture.isLive) MatchStatus.LIVE else MatchStatus.PRE
        val pred = PoissonPredictionEngine.calculatePrediction(
            homeTeam = homeSummary,
            awayTeam = awaySummary,
            homeStanding = null,
            awayStanding = null,
            status = status,
            currentMinute = if (fixture.isLive) 1 else 0,
            liveStats = emptyList()
        )
        return FootballMatch(
            id = fixture.eventId,
            leagueSlug = fixture.leagueSlug.ifBlank { "all" },
            leagueName = fixture.leagueName.ifBlank { "Partido Oficial" },
            dateIso = fixture.dateIso,
            dateEpochMs = fixture.dateEpochMs,
            localTimeDisplay = fixture.localTimeDisplay,
            localDateDisplay = fixture.localDateDisplay,
            status = status,
            statusDetail = if (fixture.isLive) "En Vivo" else fixture.localTimeDisplay,
            clockDisplay = if (fixture.isLive) "En Vivo" else "0'",
            currentMinute = 0,
            venue = "",
            homeTeam = homeSummary,
            awayTeam = awaySummary,
            prediction = pred,
            stageLabel = fixture.stageLabel,
            isKnockoutStage = fixture.stageLabel.isNotBlank()
        )
    }

    fun refreshMatches() {
        loadMatches(
            showFullLoader = _matchesState.value.matches.isEmpty(),
            forceRefresh = true
        )
    }

    fun refreshLiveMatches() {
        loadLiveMatches(showFullLoader = _liveMatchesState.value.matches.isEmpty())
    }

    private fun loadLiveMatches(showFullLoader: Boolean) {
        liveLoadJob?.cancel()
        liveCenterPollingJob?.cancel()
        liveCenterPollingJob = null
        val targetSport = _selectedSport.value
        liveLoadJob = launchSafe {
            val cachedLive = if (showFullLoader) {
                matchesCacheRepository.loadLiveFallback(targetSport)
            } else null
            if (cachedLive != null && cachedLive.matches.isNotEmpty() && _selectedSport.value == targetSport) {
                _liveMatchesState.update {
                    it.copy(
                        selectedSport = targetSport,
                        matches = cachedLive.matches,
                        isLoading = false,
                        isRefreshing = true,
                        errorMessage = null,
                        isShowingCachedData = false,
                        cachedDataTimestampText = ""
                    )
                }
            } else {
                _liveMatchesState.update {
                    it.copy(
                        selectedSport = targetSport,
                        isLoading = showFullLoader,
                        isRefreshing = !showFullLoader,
                        errorMessage = null
                    )
                }
            }
            try {
                val liveList = if (targetSport == SportMode.AMERICAN_FOOTBALL) {
                    americanRepository.fetchLiveMatchesAllLeagues()
                } else {
                    repository.fetchLiveMatchesAllLeagues()
                }
                if (_selectedSport.value != targetSport) return@launchSafe
                hasLoadedLiveForCurrentSport = true
                if (liveList.isNotEmpty()) {
                    silentRetryLiveJob?.cancel()
                    lastLiveCenterPollAtMs = System.currentTimeMillis()
                    matchesCacheRepository.saveLiveSnapshot(targetSport, liveList)
                    alertNotifier.evaluateLiveAlerts(liveList, alertPreferences.value)
                    syncWatchedStatusesAndService(liveList)
                    val stabilizedLive = withContext(Dispatchers.Default) {
                        reuseUnchangedMatchInstances(_liveMatchesState.value.matches, liveList)
                    }
                    _liveMatchesState.update {
                        it.copy(
                            matches = stabilizedLive,
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = null,
                            lastUpdatedText = nowTimeString(),
                            isRetryingNetwork = false,
                            networkErrorReason = "",
                            isShowingCachedData = false,
                            cachedDataTimestampText = ""
                        )
                    }
                } else {
                    // HTTP 200 válido sin partidos en vivo activos: no activar reintentos falsos ni mostrar caché vencida.
                    silentRetryLiveJob?.cancel()
                    _liveMatchesState.update {
                        it.copy(
                            matches = emptyList(),
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = null,
                            lastUpdatedText = nowTimeString(),
                            isRetryingNetwork = false,
                            networkErrorReason = "",
                            isShowingCachedData = false,
                            cachedDataTimestampText = ""
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val reason = TactiQNetworkClient.formatNetworkErrorReason(e)
                Log.e(TAG, "Error loading live matches [$reason]: ${e.message}", e)
                if (_selectedSport.value == targetSport) {
                    val cachedLive = matchesCacheRepository.loadLiveFallback(targetSport)
                    val fallbackList = _liveMatchesState.value.matches.ifEmpty { cachedLive?.matches.orEmpty() }
                    _liveMatchesState.update {
                        it.copy(
                            matches = fallbackList,
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = if (fallbackList.isEmpty()) "No pudimos actualizar los partidos en vivo ($reason). Reintentando..." else null,
                            isRetryingNetwork = true,
                            networkErrorReason = reason,
                            isShowingCachedData = fallbackList.isNotEmpty(),
                            cachedDataTimestampText = cachedLive?.savedAtDisplay ?: it.cachedDataTimestampText
                        )
                    }
                    scheduleSilentLiveRetry(targetSport)
                }
            }
            evaluatePollingState()
        }
    }

    suspend fun pollLiveMatchesListOnce() {
        val targetSport = _selectedSport.value
        val nowMs = System.currentTimeMillis()
        val minGapMs = 13_500L
        if (nowMs - lastLiveCenterPollAtMs < minGapMs) return
        val currentLiveMatches = _liveMatchesState.value.matches.filter { it.status == MatchStatus.LIVE }
        if (currentLiveMatches.isEmpty()) return
        val activeLiveSlugs = currentLiveMatches
            .map { it.leagueSlug }
            .filter { it.isNotBlank() && it != "all" && it != "all_american" && !it.startsWith("ext_") }
            .distinct()
        lastLiveCenterPollAtMs = nowMs
        try {
            _liveMatchesState.update { it.copy(isRefreshing = true) }
            // Auto-refresco inteligente: consultar únicamente las ligas que tienen partidos activos (in)
            val refreshed = if (activeLiveSlugs.isNotEmpty()) {
                val leagueMatches = if (targetSport == SportMode.AMERICAN_FOOTBALL) {
                    americanRepository.fetchMatchesForLeagueSlugs(
                        slugs = activeLiveSlugs,
                        dateOption = DateFilterOption.TODAY,
                        fetchStandingsOnline = false
                    )
                } else {
                    repository.fetchMatchesForLeagueSlugs(
                        slugs = activeLiveSlugs,
                        dateOption = DateFilterOption.TODAY,
                        fetchStandingsOnline = false,
                        includeGlobalAll = false
                    )
                }
                leagueMatches.filter { it.status == MatchStatus.LIVE }.sortedByDescending { it.currentMinute }
            } else if (targetSport == SportMode.AMERICAN_FOOTBALL) {
                americanRepository.fetchLiveMatchesAllLeagues()
            } else {
                repository.fetchLiveMatchesAllLeagues()
            }
            if (_selectedSport.value == targetSport) {
                if (refreshed.isNotEmpty()) {
                    matchesCacheRepository.saveLiveSnapshot(targetSport, refreshed)
                }
                alertNotifier.evaluateLiveAlerts(refreshed, alertPreferences.value)
                syncWatchedStatusesAndService(refreshed)
                val stabilizedLive = withContext(Dispatchers.Default) {
                    reuseUnchangedMatchInstances(_liveMatchesState.value.matches, refreshed)
                }
                _liveMatchesState.update {
                    it.copy(
                        matches = stabilizedLive,
                        isRefreshing = false,
                        errorMessage = null,
                        lastUpdatedText = nowTimeString(),
                        isRetryingNetwork = false,
                        networkErrorReason = "",
                        isShowingCachedData = false,
                        cachedDataTimestampText = ""
                    )
                }
                refreshStandingsLiveVariationIfActive()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val reason = TactiQNetworkClient.formatNetworkErrorReason(e)
            Log.w(TAG, "Live center poll skipped [$reason]: ${e.message}")
            _liveMatchesState.update {
                it.copy(
                    isRefreshing = false,
                    isRetryingNetwork = true,
                    networkErrorReason = reason
                )
            }
        }
    }

    private fun startLiveCenterPollingIfNeeded(targetSport: SportMode) {
        if (liveCenterPollingJob?.isActive == true) return
        if (!isForegroundResumed || currentRoute != ROUTE_LIVE) return
        if (_liveMatchesState.value.matches.none { it.status == MatchStatus.LIVE }) return

        liveCenterPollingJob = launchSafe {
            while (
                isActive &&
                isForegroundResumed &&
                currentRoute == ROUTE_LIVE &&
                _selectedSport.value == targetSport &&
                _liveMatchesState.value.matches.any { it.status == MatchStatus.LIVE }
            ) {
                try {
                    delay(15_000L)
                    if (!isForegroundResumed || currentRoute != ROUTE_LIVE || _selectedSport.value != targetSport) {
                        break
                    }
                    if (_liveMatchesState.value.matches.none { it.status == MatchStatus.LIVE }) {
                        break
                    }
                    pollLiveMatchesListOnce()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Live center poll skipped: ${e.message}")
                    _liveMatchesState.update { it.copy(isRefreshing = false) }
                }
            }
        }
    }

    private fun loadMatches(
        showFullLoader: Boolean,
        forceRefresh: Boolean = false,
        silentBackground: Boolean = false
    ) {
        listPollingJob?.cancel()
        listPollingJob = null
        secondaryLeaguesLoadJob?.cancel()
        secondaryLeaguesLoadJob = null
        matchesLoadJob?.cancel()
        val targetSport = _selectedSport.value
        val league = _matchesState.value.selectedLeagueSlug
        val dateOpt = _matchesState.value.selectedDateOption
        val scopeKey = dayCacheKey(targetSport, league, dateOpt)

        matchesLoadJob = launchSafe {
            if (!forceRefresh) {
                // 1) Caché instantánea en memoria (cero rueda de carga al deslizar entre Ayer / Hoy / Mañana)
                val memEntry = inMemoryDayCache[scopeKey]
                if (memEntry != null && _selectedSport.value == targetSport) {
                    loadedMatchesScopeKey = scopeKey
                    _matchesState.update {
                        it.copy(
                            selectedSport = targetSport,
                            matches = memEntry.matches,
                            matchesByDate = it.matchesByDate + (dateOpt to memEntry.matches),
                            loadingDates = it.loadingDates - dateOpt,
                            errorByDate = it.errorByDate - dateOpt,
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = null,
                            lastUpdatedText = memEntry.updatedText,
                            isShowingCachedData = false,
                            cachedDataTimestampText = ""
                        )
                    }
                    syncWatchedStatusesAndService(memEntry.matches)
                    evaluatePollingState()
                    preloadAdjacentQuickDays(targetSport, league)
                    return@launchSafe
                }

                // 2) Caché local en DataStore para fechas pasadas/futuras
                if (dateOpt != DateFilterOption.TODAY) {
                    val freshCache = matchesCacheRepository.loadFreshScheduleCache(targetSport, league, dateOpt)
                    if (freshCache != null && freshCache.matches.isNotEmpty() && _selectedSport.value == targetSport) {
                        val updatedLabel = "Caché (${freshCache.savedAtDisplay})"
                        loadedMatchesScopeKey = scopeKey
                        storeDayInMemory(targetSport, league, dateOpt, freshCache.matches, updatedLabel)
                        _matchesState.update {
                            it.copy(
                                selectedSport = targetSport,
                                matches = freshCache.matches,
                                matchesByDate = it.matchesByDate + (dateOpt to freshCache.matches),
                                loadingDates = it.loadingDates - dateOpt,
                                errorByDate = it.errorByDate - dateOpt,
                                isLoading = false,
                                isRefreshing = false,
                                errorMessage = null,
                                lastUpdatedText = updatedLabel,
                                isShowingCachedData = false,
                                cachedDataTimestampText = ""
                            )
                        }
                        syncWatchedStatusesAndService(freshCache.matches)
                        evaluatePollingState()
                        preloadAdjacentQuickDays(targetSport, league)
                        return@launchSafe
                    }
                }
            }

            if (!silentBackground) {
                // Carga instantánea desde DataStore antes de consultar la red para evitar bloqueos de UI
                val instantCache = if (dateOpt == DateFilterOption.TODAY) {
                    matchesCacheRepository.loadLaunchSnapshot(targetSport, league, dateOpt)
                } else {
                    matchesCacheRepository.loadMatches(targetSport, league, dateOpt)
                }

                if (instantCache != null && instantCache.matches.isNotEmpty() && _selectedSport.value == targetSport) {
                    _matchesState.update {
                        it.copy(
                            selectedSport = targetSport,
                            matches = instantCache.matches,
                            matchesByDate = it.matchesByDate + (dateOpt to instantCache.matches),
                            loadingDates = it.loadingDates - dateOpt,
                            isLoading = false,
                            isRefreshing = true,
                            errorMessage = null,
                            isShowingCachedData = false,
                            cachedDataTimestampText = ""
                        )
                    }
                } else {
                    val hasInMemory = dateOpt in _matchesState.value.matchesByDate
                    _matchesState.update {
                        it.copy(
                            selectedSport = targetSport,
                            loadingDates = if (showFullLoader && !hasInMemory) it.loadingDates + dateOpt else it.loadingDates,
                            isLoading = showFullLoader && !hasInMemory,
                            isRefreshing = !showFullLoader || hasInMemory,
                            errorMessage = null
                        )
                    }
                }
            }
            try {
                val isTwoPhaseAllLeagues = (league == "all" || league == "all_american") &&
                    dateOpt in setOf(DateFilterOption.YESTERDAY, DateFilterOption.TODAY, DateFilterOption.TOMORROW)

                // FASE 1 (< 1 s): descargar de inmediato únicamente ligas fijadas y las 8 principales (mex.1, uefa.champions, esp.1, eng.1, ita.1, ger.1, fra.1, nfl)
                val primarySlugs = if (isTwoPhaseAllLeagues) buildPrimaryFastSlugs(targetSport) else emptyList()
                val fetched = if (isTwoPhaseAllLeagues) {
                    if (targetSport == SportMode.AMERICAN_FOOTBALL) {
                        americanRepository.fetchMatchesForLeagueSlugs(
                            slugs = primarySlugs,
                            dateOption = dateOpt,
                            fetchStandingsOnline = false
                        )
                    } else {
                        repository.fetchMatchesForLeagueSlugs(
                            slugs = primarySlugs,
                            dateOption = dateOpt,
                            fetchStandingsOnline = false,
                            includeGlobalAll = false
                        )
                    }
                } else {
                    if (targetSport == SportMode.AMERICAN_FOOTBALL) {
                        americanRepository.fetchMatches(league, dateOpt)
                    } else {
                        repository.fetchMatches(league, dateOpt)
                    }
                }
                if (_selectedSport.value != targetSport) return@launchSafe
                loadedMatchesScopeKey = scopeKey
                val updatedStr = nowTimeString()
                if (fetched.isNotEmpty()) {
                    silentRetryMatchesJob?.cancel()
                    matchesCacheRepository.saveMatches(targetSport, league, dateOpt, fetched)
                    alertNotifier.evaluateLiveAlerts(fetched, alertPreferences.value)
                    syncWatchedStatusesAndService(fetched)
                    runCatching { historyRepository.evaluateAgainstLoadedMatches(fetched) }
                    val stabilizedFetched = withContext(Dispatchers.Default) {
                        reuseUnchangedMatchInstances(_matchesState.value.rawMatchesFor(dateOpt), fetched)
                    }
                    storeDayInMemory(targetSport, league, dateOpt, stabilizedFetched, updatedStr)
                    _matchesState.update { state ->
                        val isStillOnDate = state.selectedDateOption == dateOpt && state.selectedLeagueSlug == league
                        state.copy(
                            matches = if (isStillOnDate) stabilizedFetched else state.matches,
                            matchesByDate = if (state.selectedLeagueSlug == league) {
                                state.matchesByDate + (dateOpt to stabilizedFetched)
                            } else {
                                state.matchesByDate
                            },
                            loadingDates = state.loadingDates - dateOpt,
                            errorByDate = state.errorByDate - dateOpt,
                            isLoading = if (isStillOnDate) false else state.isLoading,
                            isRefreshing = if (isStillOnDate) false else state.isRefreshing,
                            errorMessage = if (isStillOnDate) null else state.errorMessage,
                            lastUpdatedText = if (isStillOnDate) updatedStr else state.lastUpdatedText,
                            isRetryingNetwork = if (isStillOnDate) false else state.isRetryingNetwork,
                            networkErrorReason = if (isStillOnDate) "" else state.networkErrorReason,
                            isShowingCachedData = if (isStillOnDate) false else state.isShowingCachedData,
                            cachedDataTimestampText = if (isStillOnDate) "" else state.cachedDataTimestampText
                        )
                    }
                    if (isTwoPhaseAllLeagues) {
                        // FASE 2: cargar ligas secundarias en segundo plano 500 ms después sin bloquear la interfaz
                        launchSecondaryLeaguesPhase2(
                            targetSport = targetSport,
                            league = league,
                            dateOpt = dateOpt,
                            primarySlugs = primarySlugs.toSet(),
                            phase1Matches = stabilizedFetched,
                            delayMs = 500L
                        )
                    }
                    preloadAdjacentQuickDays(targetSport, league)
                } else if (isTwoPhaseAllLeagues) {
                    // Ningún partido en las ligas principales hoy: mostrar sin bloqueo y cargar secundarias de inmediato
                    _matchesState.update { state ->
                        val isStillOnDate = state.selectedDateOption == dateOpt && state.selectedLeagueSlug == league
                        state.copy(
                            loadingDates = state.loadingDates - dateOpt,
                            errorByDate = state.errorByDate - dateOpt,
                            isLoading = if (isStillOnDate) false else state.isLoading,
                            isRefreshing = if (isStillOnDate) false else state.isRefreshing,
                            errorMessage = if (isStillOnDate) null else state.errorMessage,
                            lastUpdatedText = if (isStillOnDate) updatedStr else state.lastUpdatedText,
                            isRetryingNetwork = if (isStillOnDate) false else state.isRetryingNetwork,
                            networkErrorReason = if (isStillOnDate) "" else state.networkErrorReason
                        )
                    }
                    launchSecondaryLeaguesPhase2(
                        targetSport = targetSport,
                        league = league,
                        dateOpt = dateOpt,
                        primarySlugs = primarySlugs.toSet(),
                        phase1Matches = emptyList(),
                        delayMs = 0L
                    )
                    preloadAdjacentQuickDays(targetSport, league)
                } else {
                    // HTTP 200 válido sin partidos programados para este filtro/fecha: no activar reintento falso ni caché vencida.
                    silentRetryMatchesJob?.cancel()
                    storeDayInMemory(targetSport, league, dateOpt, emptyList(), updatedStr)
                    _matchesState.update { state ->
                        val isStillOnDate = state.selectedDateOption == dateOpt && state.selectedLeagueSlug == league
                        state.copy(
                            matches = if (isStillOnDate) emptyList() else state.matches,
                            matchesByDate = if (state.selectedLeagueSlug == league) {
                                state.matchesByDate + (dateOpt to emptyList())
                            } else {
                                state.matchesByDate
                            },
                            loadingDates = state.loadingDates - dateOpt,
                            errorByDate = state.errorByDate - dateOpt,
                            isLoading = if (isStillOnDate) false else state.isLoading,
                            isRefreshing = if (isStillOnDate) false else state.isRefreshing,
                            errorMessage = if (isStillOnDate) null else state.errorMessage,
                            lastUpdatedText = if (isStillOnDate) updatedStr else state.lastUpdatedText,
                            isRetryingNetwork = if (isStillOnDate) false else state.isRetryingNetwork,
                            networkErrorReason = if (isStillOnDate) "" else state.networkErrorReason,
                            isShowingCachedData = if (isStillOnDate) false else state.isShowingCachedData,
                            cachedDataTimestampText = if (isStillOnDate) "" else state.cachedDataTimestampText
                        )
                    }
                    preloadAdjacentQuickDays(targetSport, league)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val reason = TactiQNetworkClient.formatNetworkErrorReason(e)
                Log.e(TAG, "Error loading matches [$reason]: ${e.message}", e)
                if (_selectedSport.value == targetSport) {
                    val cached = matchesCacheRepository.loadMatches(targetSport, league, dateOpt)
                        ?: matchesCacheRepository.loadLaunchSnapshot(targetSport, league, dateOpt)
                    val existingForSameScope = _matchesState.value.matches.takeIf {
                        !showFullLoader && _matchesState.value.selectedLeagueSlug == league && _matchesState.value.selectedDateOption == dateOpt
                    }
                    val fallbackMatches = cached?.matches?.takeIf { it.isNotEmpty() } ?: existingForSameScope.orEmpty()
                    if (fallbackMatches.isNotEmpty()) {
                        storeDayInMemory(targetSport, league, dateOpt, fallbackMatches, cached?.savedAtDisplay ?: "reciente")
                        _matchesState.update {
                            it.copy(
                                matches = if (it.selectedDateOption == dateOpt) fallbackMatches else it.matches,
                                matchesByDate = if (it.selectedLeagueSlug == league) {
                                    it.matchesByDate + (dateOpt to fallbackMatches)
                                } else {
                                    it.matchesByDate
                                },
                                loadingDates = it.loadingDates - dateOpt,
                                isLoading = false,
                                isRefreshing = false,
                                errorMessage = null,
                                isRetryingNetwork = true,
                                networkErrorReason = reason,
                                isShowingCachedData = true,
                                cachedDataTimestampText = cached?.savedAtDisplay ?: it.cachedDataTimestampText.ifBlank { "reciente" }
                            )
                        }
                    } else {
                        val errMsg = "Red lenta o sin conexión ($reason). Reintentando automáticamente en segundo plano..."
                        _matchesState.update {
                            it.copy(
                                loadingDates = it.loadingDates - dateOpt,
                                errorByDate = it.errorByDate + (dateOpt to errMsg),
                                isLoading = false,
                                isRefreshing = false,
                                errorMessage = if (it.selectedDateOption == dateOpt) errMsg else it.errorMessage,
                                isRetryingNetwork = true,
                                networkErrorReason = reason,
                                isShowingCachedData = false
                            )
                        }
                    }
                    scheduleSilentMatchesRetry(targetSport, league, dateOpt)
                }
            }
            evaluatePollingState()
        }
    }

    fun resolveFavoriteTeamQuickMatch(
        team: LeagueTeamOption,
        onMatchReady: (FootballMatch) -> Unit,
        onNoMatchFound: (String) -> Unit
    ) {
        val normTeamName = normalizeSearchText(team.shortName.ifBlank { team.name })
        fun matchesTeam(m: FootballMatch): Boolean {
            if (team.teamId.isNotBlank() && (m.homeTeam.id == team.teamId || m.awayTeam.id == team.teamId)) {
                return true
            }
            if (normTeamName.length >= 3) {
                val h = normalizeSearchText(m.homeTeam.shortName.ifBlank { m.homeTeam.name })
                val a = normalizeSearchText(m.awayTeam.shortName.ifBlank { m.awayTeam.name })
                if (h == normTeamName || a == normTeamName || h.contains(normTeamName) || a.contains(normTeamName)) {
                    return true
                }
            }
            return false
        }

        val state = _matchesState.value
        val candidatePool = (
            _liveMatchesState.value.matches +
                state.matchesByDate[DateFilterOption.TODAY].orEmpty() +
                state.matches +
                state.matchesByDate[DateFilterOption.TOMORROW].orEmpty() +
                state.upcomingSearchMatches
            ).distinctBy { it.id }
            .filter(::matchesTeam)

        val directMatch = candidatePool.sortedWith(
            compareBy<FootballMatch>(
                {
                    when (it.status) {
                        MatchStatus.LIVE -> 0
                        MatchStatus.PRE -> 1
                        MatchStatus.POST -> 2
                    }
                },
                { it.dateEpochMs }
            )
        ).firstOrNull()

        if (directMatch != null) {
            onMatchReady(directMatch)
            return
        }

        val cachedCalendar = _favoritesCalendarState.value.calendarsByTeamId[team.teamId]
        val cachedFixture = cachedCalendar?.upcomingMatches?.firstOrNull()
        if (cachedFixture != null) {
            onMatchReady(buildMatchSeedFromFixture(cachedFixture))
            return
        }

        launchSafe {
            try {
                val knownPool = (
                    _matchesState.value.matches +
                        _liveMatchesState.value.matches +
                        _matchesState.value.upcomingSearchMatches
                    ).distinctBy { it.id }
                val calendar = repository.fetchTeamCalendarOverview(team, knownPool)
                _favoritesCalendarState.update { calState ->
                    calState.copy(calendarsByTeamId = calState.calendarsByTeamId + (team.teamId to calendar))
                }
                val nextFixture = calendar.upcomingMatches.firstOrNull()
                if (nextFixture != null) {
                    onMatchReady(buildMatchSeedFromFixture(nextFixture))
                } else {
                    onNoMatchFound("Sin partido próximo publicado para ${team.shortName}.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Quick favorite crest match lookup failed for ${team.shortName}: ${e.message}")
                onNoMatchFound("No se pudo abrir el próximo juego de ${team.shortName}.")
            }
        }
    }

    private fun preloadAdjacentQuickDays(targetSport: SportMode, leagueSlug: String) {
        val quickDays = listOf(DateFilterOption.YESTERDAY, DateFilterOption.TODAY, DateFilterOption.TOMORROW)
        val missingDays = quickDays.filter { opt ->
            val key = dayCacheKey(targetSport, leagueSlug, opt)
            val existing = inMemoryDayCache[key]
            existing == null || (System.currentTimeMillis() - existing.fetchedAtMs) > 10 * 60_000L
        }
        if (missingDays.isEmpty()) return

        adjacentDaysPreloadJob?.cancel()
        adjacentDaysPreloadJob = viewModelScope.launch(Dispatchers.IO + safeCoroutineHandler) {
            try {
                coroutineScope {
                    missingDays.map { opt ->
                        async {
                            if (!isActive || _selectedSport.value != targetSport) return@async
                            val key = dayCacheKey(targetSport, leagueSlug, opt)
                            if (inMemoryDayCache[key] != null) return@async

                            // Hidratación instantánea desde caché local si existe
                            val local = runCatching {
                                matchesCacheRepository.loadFreshScheduleCache(targetSport, leagueSlug, opt)
                            }.getOrNull()
                            if (local != null && local.matches.isNotEmpty() && opt != DateFilterOption.TODAY) {
                                storeDayInMemory(
                                    sport = targetSport,
                                    leagueSlug = leagueSlug,
                                    dateOption = opt,
                                    matches = local.matches,
                                    updatedText = local.savedAtDisplay
                                )
                                return@async
                            }

                            // En datos móviles (red medida) evitar descargas pesadas en segundo plano de otros días
                            if (TactiQNetworkClient.isMeteredNetwork()) return@async

                            val fetched = runCatching {
                                if (targetSport == SportMode.AMERICAN_FOOTBALL) {
                                    americanRepository.fetchMatches(leagueSlug, opt)
                                } else {
                                    repository.fetchMatches(leagueSlug, opt)
                                }
                            }.getOrNull() ?: return@async

                            if (!isActive || _selectedSport.value != targetSport) return@async
                            val timeLabel = nowTimeString()
                            if (fetched.isNotEmpty()) {
                                runCatching {
                                    matchesCacheRepository.saveMatches(targetSport, leagueSlug, opt, fetched)
                                }
                            }
                            storeDayInMemory(
                                sport = targetSport,
                                leagueSlug = leagueSlug,
                                dateOption = opt,
                                matches = fetched,
                                updatedText = timeLabel
                            )
                        }
                    }.forEach { it.await() }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Adjacent days background preload skipped: ${e.message}")
            }
        }
    }

    private fun buildPrimaryFastSlugs(targetSport: SportMode): List<String> {
        val pinned = (latestAlertPrefs.favoriteLeagueSlugs + _matchesState.value.favoriteLeagueSlugs)
            .filter { it.isNotBlank() && it != "all" && it != "all_american" && SupportedLeagues.sportOf(it) == targetSport }
        val base = if (targetSport == SportMode.AMERICAN_FOOTBALL) {
            SupportedLeagues.PRIMARY_FAST_AMERICAN_SLUGS
        } else {
            SupportedLeagues.PRIMARY_FAST_SOCCER_SLUGS
        }
        return (pinned + base).distinct()
    }

    private fun launchSecondaryLeaguesPhase2(
        targetSport: SportMode,
        league: String,
        dateOpt: DateFilterOption,
        primarySlugs: Set<String>,
        phase1Matches: List<FootballMatch>,
        delayMs: Long
    ) {
        secondaryLeaguesLoadJob?.cancel()
        secondaryLeaguesLoadJob = viewModelScope.launch(Dispatchers.IO + safeCoroutineHandler) {
            try {
                if (delayMs > 0L) delay(delayMs)
                if (!isActive || _selectedSport.value != targetSport) return@launch

                val secondaryMatches = if (targetSport == SportMode.AMERICAN_FOOTBALL) {
                    val remaining = SupportedLeagues.AMERICAN_SLUGS.filter { it !in primarySlugs }
                    if (remaining.isEmpty()) emptyList()
                    else americanRepository.fetchMatchesForLeagueSlugs(
                        slugs = remaining,
                        dateOption = dateOpt,
                        fetchStandingsOnline = false
                    )
                } else {
                    val remaining = SupportedLeagues.secondarySoccerSlugsExcluding(primarySlugs)
                    repository.fetchMatchesForLeagueSlugs(
                        slugs = remaining,
                        dateOption = dateOpt,
                        fetchStandingsOnline = false,
                        includeGlobalAll = true
                    )
                }

                if (!isActive || _selectedSport.value != targetSport) return@launch

                val merged = withContext(Dispatchers.Default) {
                    val combined = (phase1Matches + secondaryMatches).distinctBy { it.id }
                    reuseUnchangedMatchInstances(_matchesState.value.rawMatchesFor(dateOpt), combined)
                }
                val updatedStr = nowTimeString()
                if (merged.isNotEmpty()) {
                    matchesCacheRepository.saveMatches(targetSport, league, dateOpt, merged)
                    alertNotifier.evaluateLiveAlerts(merged, alertPreferences.value)
                    syncWatchedStatusesAndService(merged)
                    runCatching { historyRepository.evaluateAgainstLoadedMatches(merged) }
                }
                storeDayInMemory(targetSport, league, dateOpt, merged, updatedStr)

                _matchesState.update { state ->
                    val isSameLeague = state.selectedLeagueSlug == league
                    val isStillOnDate = isSameLeague && state.selectedDateOption == dateOpt
                    state.copy(
                        matches = if (isStillOnDate) merged else state.matches,
                        matchesByDate = if (isSameLeague) state.matchesByDate + (dateOpt to merged) else state.matchesByDate,
                        loadingDates = state.loadingDates - dateOpt,
                        isLoading = if (isStillOnDate) false else state.isLoading,
                        isRefreshing = if (isStillOnDate) false else state.isRefreshing,
                        lastUpdatedText = if (isStillOnDate) updatedStr else state.lastUpdatedText,
                        isRetryingNetwork = if (isStillOnDate) false else state.isRetryingNetwork,
                        networkErrorReason = if (isStillOnDate) "" else state.networkErrorReason,
                        isShowingCachedData = if (isStillOnDate) false else state.isShowingCachedData,
                        cachedDataTimestampText = if (isStillOnDate) "" else state.cachedDataTimestampText
                    )
                }
                evaluatePollingState()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Carga en segundo plano Fase 2 omitida: ${e.message}")
            }
        }
    }

    private fun startListPollingIfNeeded(targetSport: SportMode) {
        if (listPollingJob?.isActive == true) return
        if (!isForegroundResumed || currentRoute != ROUTE_MATCHES) return
        if (_matchesState.value.matches.none { it.status == MatchStatus.LIVE }) return

        listPollingJob = launchSafe {
            while (
                isActive &&
                isForegroundResumed &&
                currentRoute == ROUTE_MATCHES &&
                _selectedSport.value == targetSport &&
                _matchesState.value.matches.any { it.status == MatchStatus.LIVE }
            ) {
                try {
                    delay(15_000L)
                    if (!isForegroundResumed || currentRoute != ROUTE_MATCHES || _selectedSport.value != targetSport) {
                        break
                    }
                    val currentState = _matchesState.value
                    val league = currentState.selectedLeagueSlug
                    val dateOpt = currentState.selectedDateOption
                    val currentList = currentState.rawMatchesFor(dateOpt)
                    // Auto-refresco inteligente: consultar únicamente las ligas que tienen al menos 1 partido EN VIVO (in)
                    val activeLiveSlugs = currentList
                        .filter { it.status == MatchStatus.LIVE }
                        .map { it.leagueSlug }
                        .filter { it.isNotBlank() && it != "all" && it != "all_american" && !it.startsWith("ext_") }
                        .distinct()

                    if (activeLiveSlugs.isEmpty()) {
                        break
                    }

                    val refreshedLiveLeagues = if (targetSport == SportMode.AMERICAN_FOOTBALL) {
                        americanRepository.fetchMatchesForLeagueSlugs(
                            slugs = activeLiveSlugs,
                            dateOption = dateOpt,
                            fetchStandingsOnline = false
                        )
                    } else {
                        repository.fetchMatchesForLeagueSlugs(
                            slugs = activeLiveSlugs,
                            dateOption = dateOpt,
                            fetchStandingsOnline = false,
                            includeGlobalAll = false
                        )
                    }

                    if (_selectedSport.value == targetSport && refreshedLiveLeagues.isNotEmpty()) {
                        val updatedStr = nowTimeString()
                        val mergedList = withContext(Dispatchers.Default) {
                            val refreshedById = refreshedLiveLeagues.associateBy { it.id }
                            val existingIds = currentList.map { it.id }.toSet()
                            val rawMerged = currentList.map { existing ->
                                refreshedById[existing.id] ?: existing
                            } + refreshedLiveLeagues.filter { it.id !in existingIds }
                            reuseUnchangedMatchInstances(currentList, rawMerged)
                        }

                        matchesCacheRepository.saveMatches(targetSport, league, dateOpt, mergedList)
                        alertNotifier.evaluateLiveAlerts(refreshedLiveLeagues, alertPreferences.value)
                        syncWatchedStatusesAndService(mergedList)
                        runCatching { historyRepository.evaluateAgainstLoadedMatches(refreshedLiveLeagues) }
                        storeDayInMemory(targetSport, league, dateOpt, mergedList, updatedStr)
                        _matchesState.update {
                            val isStillOnDate = it.selectedDateOption == dateOpt && it.selectedLeagueSlug == league
                            it.copy(
                                matches = if (isStillOnDate) mergedList else it.matches,
                                matchesByDate = if (it.selectedLeagueSlug == league) {
                                    it.matchesByDate + (dateOpt to mergedList)
                                } else {
                                    it.matchesByDate
                                },
                                lastUpdatedText = if (isStillOnDate) updatedStr else it.lastUpdatedText,
                                isRetryingNetwork = if (isStillOnDate) false else it.isRetryingNetwork,
                                networkErrorReason = if (isStillOnDate) "" else it.networkErrorReason,
                                isShowingCachedData = if (isStillOnDate) false else it.isShowingCachedData,
                                cachedDataTimestampText = if (isStillOnDate) "" else it.cachedDataTimestampText
                            )
                        }
                        if (mergedList.none { it.status == MatchStatus.LIVE }) {
                            break
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val reason = TactiQNetworkClient.formatNetworkErrorReason(e)
                    Log.w(TAG, "Background list poll failed [$reason]: ${e.message}")
                    _matchesState.update {
                        it.copy(
                            isRetryingNetwork = true,
                            networkErrorReason = reason
                        )
                    }
                }
            }
        }
    }

    fun loadQuickPreviewForm(match: FootballMatch) {
        if (match.id.startsWith("sim_")) return
        val hasBothForms = match.homeRecentForm?.matches?.isNotEmpty() == true &&
            match.awayRecentForm?.matches?.isNotEmpty() == true
        if (hasBothForms) return

        quickPreviewJob?.cancel()
        val isAmerican = match.sport == SportMode.AMERICAN_FOOTBALL ||
            SupportedLeagues.sportOf(match.leagueSlug) == SportMode.AMERICAN_FOOTBALL
        _matchesState.update { it.copy(loadingQuickPreviewMatchId = match.id) }
        quickPreviewJob = launchSafe {
            try {
                val enriched = if (isAmerican) {
                    coroutineScope {
                        val effectiveSlug = if (match.leagueSlug == "all_american" || match.leagueSlug == "all") {
                            "nfl"
                        } else {
                            match.leagueSlug
                        }
                        val homeDef = async {
                            match.homeRecentForm ?: runCatching {
                                americanRepository.fetchTeamRecentForm(effectiveSlug, match.homeTeam.id, match.homeTeam.shortName, match.id)
                            }.getOrNull()
                        }
                        val awayDef = async {
                            match.awayRecentForm ?: runCatching {
                                americanRepository.fetchTeamRecentForm(effectiveSlug, match.awayTeam.id, match.awayTeam.shortName, match.id)
                            }.getOrNull()
                        }
                        match.copy(
                            homeRecentForm = homeDef.await(),
                            awayRecentForm = awayDef.await()
                        )
                    }
                } else {
                    repository.fetchMatchWithMultiCompForm(match)
                }
                syncSingleMatchAcrossLists(enriched)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Quick preview multi-comp form load skipped: ${e.message}")
            } finally {
                _matchesState.update { state ->
                    if (state.loadingQuickPreviewMatchId == match.id) {
                        state.copy(loadingQuickPreviewMatchId = null)
                    } else {
                        state
                    }
                }
            }
        }
    }

    private fun countConfirmedLineupSides(match: FootballMatch?): Int {
        if (match == null) return 0
        var count = 0
        if (match.homeLineup.hasConfirmedStarters()) count++
        if (match.awayLineup.hasConfirmedStarters()) count++
        return count
    }

    private fun reFeedAiAfterConfirmedLineups(matchId: String) {
        val state = _detailState.value
        if (state.match?.id != matchId) return
        if (state.preMatchScenariosState is PreMatchScenariosUiState.Success) {
            generatePreMatchMarketScenarios()
        }
        if (state.aiState is AiAnalysisUiState.Success) {
            analyzeCurrentMatchWithAi(forceRefresh = true)
        }
    }

    private fun mergePreservingContext(base: FootballMatch?, detail: FootballMatch): FootballMatch {
        if (base == null) return detail
        val resolvedHomeLineup = when {
            detail.homeLineup.hasConfirmedStarters() -> detail.homeLineup
            base.homeLineup.hasConfirmedStarters() -> base.homeLineup
            else -> detail.homeLineup ?: base.homeLineup
        }
        val resolvedAwayLineup = when {
            detail.awayLineup.hasConfirmedStarters() -> detail.awayLineup
            base.awayLineup.hasConfirmedStarters() -> base.awayLineup
            else -> detail.awayLineup ?: base.awayLineup
        }
        return detail.copy(
            venue = detail.venue.ifBlank { base.venue },
            isNeutralSite = detail.isNeutralSite || base.isNeutralSite,
            stats = detail.stats.ifEmpty { base.stats },
            events = detail.events.ifEmpty { base.events },
            marketOdds = detail.marketOdds ?: base.marketOdds,
            oddsDetails = detail.oddsDetails.ifBlank { base.oddsDetails },
            spreadLine = detail.spreadLine.ifBlank { base.spreadLine },
            overUnderLine = detail.overUnderLine.ifBlank { base.overUnderLine },
            homeRecentForm = detail.homeRecentForm ?: base.homeRecentForm,
            awayRecentForm = detail.awayRecentForm ?: base.awayRecentForm,
            homeLineup = resolvedHomeLineup,
            awayLineup = resolvedAwayLineup,
            homeInjuries = detail.homeInjuries.ifEmpty { base.homeInjuries },
            awayInjuries = detail.awayInjuries.ifEmpty { base.awayInjuries },
            broadcastChannels = detail.broadcastChannels.ifEmpty { base.broadcastChannels },
            penaltyShootout = detail.penaltyShootout ?: base.penaltyShootout
        )
    }

    // Precarga masiva de summary?event={id} desde la lista eliminada: se descarga únicamente al abrir un partido o fijarlo en la Isla Dinámica.

    fun generatePreMatchMarketScenarios() {
        val match = _detailState.value.match ?: return
        preMatchScenariosJob?.cancel()
        preMatchScenariosJob = launchSafe {
            _detailState.update { it.copy(preMatchScenariosState = PreMatchScenariosUiState.Loading) }
            try {
                val scenarios = withContext(Dispatchers.IO) {
                    aiRepository.generatePreMatchMarketScenarios(match)
                }
                _detailState.update { state ->
                    if (state.match?.id == match.id) {
                        state.copy(
                            preMatchScenariosState = PreMatchScenariosUiState.Success(
                                scenarios = scenarios,
                                generatedAt = nowTimeString()
                            )
                        )
                    } else state
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Pre-match scenarios fallback local estadístico: ${e.message}")
                val localScenarios = LocalStatisticalFallbackEngine.buildPreMatchScenarios(match)
                _detailState.update { state ->
                    if (state.match?.id == match.id) {
                        state.copy(
                            preMatchScenariosState = PreMatchScenariosUiState.Success(
                                scenarios = localScenarios,
                                generatedAt = nowTimeString()
                            )
                        )
                    } else state
                }
            }
        }
    }

    fun openMatchDetail(match: FootballMatch) {
        detailLoadJob?.cancel()
        detailPollingJob?.cancel()
        detailAiJob?.cancel()
        top3AiJob?.cancel()
        matchChatJob?.cancel()
        whatIfJob?.cancel()
        liveTacticalJob?.cancel()
        preMatchScenariosJob?.cancel()
        playerAiJobs.values.forEach { it.cancel() }
        playerAiJobs.clear()

        val cachedEntry = prefetchedLiveDetails[match.id]
        val now = System.currentTimeMillis()
        val hasFreshPrefetch = cachedEntry != null && (now - cachedEntry.first) < 60_000L
        val initialMatch = if (hasFreshPrefetch) {
            mergePreservingContext(match, cachedEntry!!.second)
        } else {
            match
        }

        recordPreMatchTrends(listOf(initialMatch))
        _detailState.value = MatchDetailUiState(
            match = initialMatch,
            isLoading = !hasFreshPrefetch,
            isLiveRefreshing = hasFreshPrefetch && (now - (cachedEntry?.first ?: 0L)) > 15_000L,
            lastUpdatedText = if (hasFreshPrefetch) formatTimeString(cachedEntry!!.first) else "",
            isRetryingNetwork = false,
            aiState = AiAnalysisUiState.Idle,
            playerAiStates = emptyMap(),
            top3AiState = Top3AiUiState.Idle,
            chatMessages = emptyList(),
            isChatLoading = false,
            chatError = null,
            whatIfState = WhatIfUiState.Idle,
            activeWhatIfScenario = "",
            liveTacticalState = LiveTacticalUiState.Idle,
            preMatchScenariosState = PreMatchScenariosUiState.Idle,
            savedPreMatchTrend = latestSavedPreMatchTrends[initialMatch.id]
        )
        launchSafe {
            val cachedAi = aiCacheRepository.loadFreshAiAnalysis(match.id)
            val isCompatibleMode = cachedAi != null &&
                cachedAi.analysis.isPostMatchReview == (initialMatch.status == MatchStatus.POST)
            if (isCompatibleMode && cachedAi != null) {
                _detailState.update { state ->
                    if (state.match?.id == match.id && state.aiState is AiAnalysisUiState.Idle) {
                        state.copy(
                            aiState = AiAnalysisUiState.Success(
                                analysis = cachedAi.analysis,
                                isFromCache = true,
                                cachedAtDisplay = cachedAi.savedAtDisplay
                            )
                        )
                    } else state
                }
            }
        }
        if (hasFreshPrefetch && (now - (cachedEntry?.first ?: 0L)) <= 15_000L) {
            evaluatePollingState()
        } else {
            fetchInitialMatchDetail(initialMatch.leagueSlug, initialMatch.id)
        }
    }

    fun openMatchDetailById(
        matchId: String,
        leagueSlug: String,
        sport: SportMode = SportMode.SOCCER,
        homeName: String = "",
        awayName: String = "",
        leagueName: String = ""
    ) {
        if (matchId.isBlank()) return
        val existing = collectKnownMatches().firstOrNull { it.id == matchId }
        if (existing != null) {
            openMatchDetail(existing)
            return
        }
        val effectiveSlug = leagueSlug.ifBlank {
            if (sport == SportMode.AMERICAN_FOOTBALL) "nfl" else "all"
        }
        val placeholder = FootballMatch(
            id = matchId,
            leagueSlug = effectiveSlug,
            leagueName = leagueName.ifBlank {
                SupportedLeagues.allLeaguesFor(sport)
                    .firstOrNull { it.slug == effectiveSlug }
                    ?.name
                    ?.takeIf { !it.equals("Todas las Ligas", ignoreCase = true) }
                    ?: "Partido en Vivo"
            },
            dateIso = "",
            localTimeDisplay = "--:--",
            localDateDisplay = "",
            status = MatchStatus.LIVE,
            statusDetail = "Cargando...",
            clockDisplay = "",
            currentMinute = 0,
            venue = "",
            homeTeam = TeamSummary(
                id = "",
                name = homeName.ifBlank { "Local" },
                shortName = homeName.ifBlank { "Local" },
                abbreviation = homeName.take(3).uppercase().ifBlank { "LOC" },
                logoUrl = "",
                colorHex = "00E676"
            ),
            awayTeam = TeamSummary(
                id = "",
                name = awayName.ifBlank { "Visitante" },
                shortName = awayName.ifBlank { "Visitante" },
                abbreviation = awayName.take(3).uppercase().ifBlank { "VIS" },
                logoUrl = "",
                colorHex = "00B0FF"
            ),
            prediction = MatchPrediction(
                homeWinProb = 40,
                drawProb = 28,
                awayWinProb = 32,
                expectedHomeGoals = 1.4,
                expectedAwayGoals = 1.1,
                over25Prob = 50,
                bttsProb = 50,
                topScoreline = "1 - 1",
                topScorelineProb = 14,
                doubleChance1X = 68,
                doubleChanceX2 = 60,
                recommendedMarket = "Analizando...",
                confidenceLabel = "Media"
            ),
            sport = sport
        )
        openMatchDetail(placeholder)
    }

    fun refreshMatchDetailNow() {
        val current = _detailState.value.match ?: return
        val isAmerican = current.sport == SportMode.AMERICAN_FOOTBALL ||
            SupportedLeagues.sportOf(current.leagueSlug) == SportMode.AMERICAN_FOOTBALL
        launchSafe {
            _detailState.update { it.copy(isLiveRefreshing = true) }
            try {
                val prevConfirmedSides = countConfirmedLineupSides(current)
                val updated = if (isAmerican) {
                    americanRepository.fetchMatchDetail(current.leagueSlug, current.id, forceRefresh = true)
                } else {
                    repository.fetchMatchDetail(current.leagueSlug, current.id, forceRefresh = true)
                }
                if (updated != null) {
                    val merged = mergePreservingContext(current, updated)
                    prefetchedLiveDetails[merged.id] = System.currentTimeMillis() to merged
                    alertNotifier.evaluateLiveAlerts(listOf(merged), alertPreferences.value)
                    syncWatchedStatusesAndService(listOf(merged))
                    syncSingleMatchAcrossLists(merged)
                    runCatching { historyRepository.evaluateAgainstLoadedMatches(listOf(merged)) }
                    _detailState.update {
                        it.copy(
                            match = merged,
                            isLiveRefreshing = false,
                            errorMessage = null,
                            lastUpdatedText = nowTimeString(),
                            isRetryingNetwork = false,
                            networkErrorReason = ""
                        )
                    }
                    if (countConfirmedLineupSides(merged) > prevConfirmedSides) {
                        reFeedAiAfterConfirmedLineups(merged.id)
                    }
                    evaluatePollingState()
                } else {
                    Log.w(TAG, "Manual detail refresh returned null (sin datos)")
                    _detailState.update {
                        it.copy(
                            isLiveRefreshing = false,
                            isRetryingNetwork = true,
                            networkErrorReason = "Sin datos"
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val reason = TactiQNetworkClient.formatNetworkErrorReason(e)
                Log.w(TAG, "Manual detail refresh error [$reason]: ${e.message}", e)
                _detailState.update {
                    it.copy(
                        isLiveRefreshing = false,
                        isRetryingNetwork = true,
                        networkErrorReason = reason
                    )
                }
            }
        }
    }

    fun stopMatchDetailPolling() {
        detailLoadJob?.cancel()
        detailLoadJob = null
        detailPollingJob?.cancel()
        detailPollingJob = null
    }

    private fun fetchInitialMatchDetail(leagueSlug: String, matchId: String) {
        val isAmerican = SupportedLeagues.sportOf(leagueSlug) == SportMode.AMERICAN_FOOTBALL
        detailLoadJob = launchSafe {
            try {
                val prevConfirmedSides = countConfirmedLineupSides(_detailState.value.match)
                val detail = if (isAmerican) {
                    americanRepository.fetchMatchDetail(leagueSlug, matchId, forceRefresh = true)
                } else {
                    repository.fetchMatchDetail(leagueSlug, matchId, forceRefresh = true)
                }
                if (detail != null) {
                    val merged = mergePreservingContext(_detailState.value.match, detail)
                    prefetchedLiveDetails[merged.id] = System.currentTimeMillis() to merged
                    alertNotifier.evaluateLiveAlerts(listOf(merged), alertPreferences.value)
                    syncWatchedStatusesAndService(listOf(merged))
                    syncSingleMatchAcrossLists(merged)
                    runCatching { historyRepository.evaluateAgainstLoadedMatches(listOf(merged)) }
                    _detailState.update { state ->
                        state.copy(
                            match = merged,
                            isLoading = false,
                            isLiveRefreshing = false,
                            lastUpdatedText = nowTimeString(),
                            isRetryingNetwork = false,
                            networkErrorReason = ""
                        )
                    }
                    if (countConfirmedLineupSides(merged) > prevConfirmedSides) {
                        reFeedAiAfterConfirmedLineups(merged.id)
                    }
                } else {
                    Log.w(TAG, "Initial match detail returned null (sin datos)")
                    _detailState.update { state ->
                        state.copy(
                            isLoading = false,
                            isLiveRefreshing = false,
                            isRetryingNetwork = true,
                            networkErrorReason = "Sin datos"
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val reason = TactiQNetworkClient.formatNetworkErrorReason(e)
                Log.e(TAG, "Error fetching initial match detail [$reason]: ${e.message}", e)
                _detailState.update {
                    it.copy(
                        isLoading = false,
                        isLiveRefreshing = false,
                        isRetryingNetwork = true,
                        networkErrorReason = reason,
                        errorMessage = if (it.match == null) "Error al cargar estadísticas del partido ($reason)." else null
                    )
                }
            }
            evaluatePollingState()
        }
    }

    suspend fun pollLiveMatchDetailOnce(leagueSlug: String, matchId: String) {
        val current = _detailState.value.match ?: return
        if (current.id != matchId) return
        val stillLive = current.status == MatchStatus.LIVE
        val stillPreWindow = current.isInPreMatchLineupWindow()
        if (!stillLive && !stillPreWindow) return

        val nowMs = System.currentTimeMillis()
        if (stillLive && nowMs - lastDetailPollAtMs < 6_500L) return
        lastDetailPollAtMs = nowMs

        val isAmerican = SupportedLeagues.sportOf(leagueSlug) == SportMode.AMERICAN_FOOTBALL
        try {
            _detailState.update { it.copy(isLiveRefreshing = true) }
            val prevConfirmedSides = countConfirmedLineupSides(current)
            val refreshed = if (stillLive) {
                if (isAmerican) {
                    americanRepository.fetchLiveMatchSummary(leagueSlug, matchId, current)
                } else {
                    repository.fetchLiveMatchSummary(leagueSlug, matchId, current)
                }
            } else {
                val fetched = if (isAmerican) {
                    americanRepository.fetchMatchDetail(leagueSlug, matchId, forceRefresh = true)
                } else {
                    repository.fetchMatchDetail(leagueSlug, matchId, forceRefresh = true)
                }
                fetched?.let { mergePreservingContext(current, it) }
            }
            if (refreshed != null) {
                prefetchedLiveDetails[refreshed.id] = System.currentTimeMillis() to refreshed
                alertNotifier.evaluateLiveAlerts(listOf(refreshed), alertPreferences.value)
                syncWatchedStatusesAndService(listOf(refreshed))
                syncSingleMatchAcrossLists(refreshed)
                runCatching { historyRepository.evaluateAgainstLoadedMatches(listOf(refreshed)) }
                _detailState.update {
                    it.copy(
                        match = refreshed,
                        isLiveRefreshing = false,
                        lastUpdatedText = nowTimeString(),
                        isRetryingNetwork = false,
                        networkErrorReason = ""
                    )
                }
                if (countConfirmedLineupSides(refreshed) > prevConfirmedSides) {
                    reFeedAiAfterConfirmedLineups(refreshed.id)
                }
            } else {
                Log.w(TAG, "Detail live poll returned null (sin datos)")
                _detailState.update {
                    it.copy(
                        isLiveRefreshing = false,
                        isRetryingNetwork = true,
                        networkErrorReason = "Sin datos"
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val reason = TactiQNetworkClient.formatNetworkErrorReason(e)
            Log.w(TAG, "Detail live poll skipped [$reason]: ${e.message}")
            _detailState.update {
                it.copy(
                    isLiveRefreshing = false,
                    isRetryingNetwork = true,
                    networkErrorReason = reason
                )
            }
        }
    }

    private fun startDetailPollingIfNeeded(leagueSlug: String, matchId: String) {
        if (detailPollingJob?.isActive == true) return
        if (!isForegroundResumed || currentRoute != ROUTE_MATCH_DETAIL) return
        val initialDetail = _detailState.value.match ?: return
        if (initialDetail.status != MatchStatus.LIVE && !initialDetail.isInPreMatchLineupWindow()) return

        detailPollingJob = launchSafe {
            while (
                isActive &&
                isForegroundResumed &&
                currentRoute == ROUTE_MATCH_DETAIL &&
                _detailState.value.match?.id == matchId
            ) {
                val activeBeforeDelay = _detailState.value.match ?: break
                val isLiveMode = activeBeforeDelay.status == MatchStatus.LIVE
                val isPreLineupMode = activeBeforeDelay.isInPreMatchLineupWindow()
                if (!isLiveMode && !isPreLineupMode) break

                try {
                    delay(if (isLiveMode) TactiQNetworkClient.livePollIntervalMs() else PRE_MATCH_POLL_INTERVAL_MS)
                    if (!isForegroundResumed || currentRoute != ROUTE_MATCH_DETAIL) break
                    pollLiveMatchDetailOnce(leagueSlug, matchId)
                    val updated = _detailState.value.match
                    if (updated == null || (updated.status != MatchStatus.LIVE && !updated.isInPreMatchLineupWindow())) {
                        break
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val reason = TactiQNetworkClient.formatNetworkErrorReason(e)
                    Log.w(TAG, "Detail poll skipped [$reason]: ${e.message}")
                    _detailState.update {
                        it.copy(
                            isLiveRefreshing = false,
                            isRetryingNetwork = true,
                            networkErrorReason = reason
                        )
                    }
                }
            }
        }
    }

    private fun syncSingleMatchAcrossLists(updated: FootballMatch) {
        recordPreMatchTrends(listOf(updated))
        _matchesState.update { state ->
            val inMain = state.matches.any { it.id == updated.id }
            val inSearch = state.upcomingSearchMatches.any { it.id == updated.id }
            val inAnyDay = state.matchesByDate.values.any { list -> list.any { it.id == updated.id } }
            val inGlobalDay = state.globalSearchMatchesByDate.values.any { list -> list.any { it.id == updated.id } }
            if (!inMain && !inSearch && !inAnyDay && !inGlobalDay) state
            else state.copy(
                matches = if (inMain) state.matches.map { if (it.id == updated.id) updated else it } else state.matches,
                matchesByDate = if (inAnyDay) {
                    state.matchesByDate.mapValues { (_, list) ->
                        if (list.any { it.id == updated.id }) list.map { if (it.id == updated.id) updated else it } else list
                    }
                } else {
                    state.matchesByDate
                },
                globalSearchMatchesByDate = if (inGlobalDay) {
                    state.globalSearchMatchesByDate.mapValues { (_, list) ->
                        if (list.any { it.id == updated.id }) list.map { if (it.id == updated.id) updated else it } else list
                    }
                } else {
                    state.globalSearchMatchesByDate
                },
                upcomingSearchMatches = if (inSearch) state.upcomingSearchMatches.map { if (it.id == updated.id) updated else it } else state.upcomingSearchMatches,
                lastUpdatedText = nowTimeString(),
                isRetryingNetwork = false,
                networkErrorReason = ""
            )
        }
        inMemoryDayCache.entries.forEach { (key, entry) ->
            if (entry.matches.any { it.id == updated.id }) {
                inMemoryDayCache[key] = entry.copy(
                    matches = entry.matches.map { if (it.id == updated.id) updated else it }
                )
            }
        }
        _liveMatchesState.update { state ->
            if (state.matches.none { it.id == updated.id }) state
            else state.copy(
                matches = state.matches.map { if (it.id == updated.id) updated else it },
                lastUpdatedText = nowTimeString(),
                isRetryingNetwork = false,
                networkErrorReason = ""
            )
        }
        refreshStandingsLiveVariationIfActive()
    }

    fun analyzeCurrentMatchWithAi(forceRefresh: Boolean = false) {
        val initialMatch = _detailState.value.match ?: return
        detailAiJob?.cancel()
        detailAiJob = launchSafe {
            if (!forceRefresh) {
                val cachedAi = aiCacheRepository.loadFreshAiAnalysis(initialMatch.id)
                val isCompatibleMode = cachedAi != null &&
                    cachedAi.analysis.isPostMatchReview == (initialMatch.status == MatchStatus.POST)
                if (isCompatibleMode && cachedAi != null) {
                    _detailState.update {
                        it.copy(
                            aiState = AiAnalysisUiState.Success(
                                analysis = cachedAi.analysis,
                                isFromCache = true,
                                cachedAtDisplay = cachedAi.savedAtDisplay
                            )
                        )
                    }
                    return@launchSafe
                }
            }

            _detailState.update { it.copy(aiState = AiAnalysisUiState.Loading) }
            try {
                val isAmerican = initialMatch.sport == SportMode.AMERICAN_FOOTBALL ||
                    SupportedLeagues.sportOf(initialMatch.leagueSlug) == SportMode.AMERICAN_FOOTBALL
                val needsDeepContext = !initialMatch.id.startsWith("sim_") &&
                    (
                        _detailState.value.isLoading ||
                            initialMatch.homeRecentForm == null ||
                            initialMatch.awayRecentForm == null ||
                            (!isAmerican && initialMatch.homeRecentForm?.avgShotsOnTargetFor == null)
                        )
                val richMatch = if (needsDeepContext) {
                    runCatching {
                        if (isAmerican) {
                            americanRepository.fetchMatchDetail(initialMatch.leagueSlug, initialMatch.id)
                        } else {
                            repository.fetchMatchDetail(initialMatch.leagueSlug, initialMatch.id)
                        }
                    }.getOrNull()?.also { fetched ->
                        _detailState.update {
                            it.copy(
                                match = fetched,
                                isLoading = false,
                                lastUpdatedText = nowTimeString()
                            )
                        }
                    } ?: (_detailState.value.match ?: initialMatch)
                } else {
                    _detailState.value.match ?: initialMatch
                }

                val result = aiRepository.analyzeMatch(richMatch)
                aiCacheRepository.saveAiAnalysis(richMatch.id, result)
                val shortNow = nowTimeString().take(5)
                _detailState.update {
                    it.copy(
                        aiState = AiAnalysisUiState.Success(
                            analysis = result,
                            isFromCache = false,
                            cachedAtDisplay = shortNow
                        )
                    )
                }
                // Log both Gemini AI and Poisson forecast head-to-head in Accuracy History
                runCatching {
                    historyRepository.savePoissonPrediction(richMatch)
                    historyRepository.saveAiPrediction(richMatch, result)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Match AI analysis outer fallback local estadístico: ${e.message}")
                val targetMatch = _detailState.value.match ?: initialMatch
                val localAnalysis = LocalStatisticalFallbackEngine.buildMatchAnalysis(targetMatch)
                _detailState.update {
                    it.copy(
                        aiState = AiAnalysisUiState.Success(
                            analysis = localAnalysis,
                            isFromCache = false,
                            cachedAtDisplay = nowTimeString().take(5)
                        )
                    )
                }
            }
        }
    }

    fun analyzePlayerWithAi(player: FeaturedPlayerSummary) {
        val match = _detailState.value.match ?: return
        val key = "${player.teamId}_${player.id}"
        playerAiJobs[key]?.cancel()
        playerAiJobs[key] = launchSafe {
            _detailState.update { state ->
                state.copy(playerAiStates = state.playerAiStates + (key to PlayerAiUiState.Loading))
            }
            try {
                val projection = aiRepository.analyzePlayerProjection(match, player)
                _detailState.update { state ->
                    state.copy(playerAiStates = state.playerAiStates + (key to PlayerAiUiState.Success(projection)))
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Player AI projection timed out", e)
                _detailState.update { state ->
                    state.copy(
                        playerAiStates = state.playerAiStates + (key to PlayerAiUiState.Error(
                            "La proyección tardó demasiado en responder. Reintenta."
                        ))
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Player AI projection failed", e)
                _detailState.update { state ->
                    state.copy(
                        playerAiStates = state.playerAiStates + (key to PlayerAiUiState.Error(formatAiError(e)))
                    )
                }
            }
        }
    }

    fun analyzeTop3PlayersWithAi() {
        val match = _detailState.value.match ?: return
        val pairs = Top3MatchupBuilder.buildPairs(match)
        if (pairs.isEmpty()) return
        top3AiJob?.cancel()
        top3AiJob = launchSafe {
            _detailState.update { it.copy(top3AiState = Top3AiUiState.Loading) }
            try {
                val res = aiRepository.analyzeTop3Comparison(match, pairs)
                _detailState.update { it.copy(top3AiState = Top3AiUiState.Success(res)) }
            } catch (e: TimeoutCancellationException) {
                Log.w(TAG, "Top 3 AI analysis timed out", e)
                _detailState.update {
                    it.copy(
                        top3AiState = Top3AiUiState.Error(
                            "El cálculo IA tardó demasiado; mostrando modelo estadístico base."
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Top 3 AI analysis failed", e)
                _detailState.update {
                    it.copy(top3AiState = Top3AiUiState.Error(formatAiError(e)))
                }
            }
        }
    }

    fun sendMatchChatQuestion(question: String) {
        val trimmed = question.trim()
        if (trimmed.isEmpty()) return
        val match = _detailState.value.match ?: return
        matchChatJob?.cancel()

        val priorHistory = _detailState.value.chatMessages.filter { !it.isStreaming && it.text.isNotBlank() }
        val timeNow = nowTimeString().take(5)
        val userMsg = MatchChatMessage(
            id = "u_${System.nanoTime()}",
            isUser = true,
            text = trimmed,
            timestampDisplay = timeNow,
            isStreaming = false
        )
        val assistantMsgId = "a_${System.nanoTime()}"
        val placeholderAssistant = MatchChatMessage(
            id = assistantMsgId,
            isUser = false,
            text = "",
            timestampDisplay = timeNow,
            isStreaming = true
        )

        matchChatJob = launchSafe {
            _detailState.update { state ->
                state.copy(
                    chatMessages = priorHistory + userMsg + placeholderAssistant,
                    isChatLoading = true,
                    chatError = null
                )
            }
            try {
                val finalAnswer = aiRepository.streamMatchChatAnswer(
                    match = match,
                    history = priorHistory,
                    question = trimmed
                ) { partial ->
                    _detailState.update { state ->
                        val updatedList = state.chatMessages.map { msg ->
                            if (msg.id == assistantMsgId) {
                                msg.copy(text = partial, isStreaming = true)
                            } else msg
                        }
                        state.copy(chatMessages = updatedList)
                    }
                }
                _detailState.update { state ->
                    val updatedList = state.chatMessages.map { msg ->
                        if (msg.id == assistantMsgId) {
                            msg.copy(text = finalAnswer, isStreaming = false)
                        } else msg
                    }
                    state.copy(
                        chatMessages = updatedList,
                        isChatLoading = false,
                        chatError = null
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Match AI chat timed out", e)
                _detailState.update { state ->
                    state.copy(
                        chatMessages = state.chatMessages.filterNot { it.id == assistantMsgId && it.text.isBlank() }
                            .map { if (it.id == assistantMsgId) it.copy(isStreaming = false) else it },
                        isChatLoading = false,
                        chatError = "La IA tardó demasiado en responder. Intenta nuevamente."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Match AI chat failed", e)
                _detailState.update { state ->
                    state.copy(
                        chatMessages = state.chatMessages.filterNot { it.id == assistantMsgId && it.text.isBlank() }
                            .map { if (it.id == assistantMsgId) it.copy(isStreaming = false) else it },
                        isChatLoading = false,
                        chatError = formatAiError(e)
                    )
                }
            }
        }
    }

    fun clearMatchChat() {
        matchChatJob?.cancel()
        _detailState.update {
            it.copy(
                chatMessages = emptyList(),
                isChatLoading = false,
                chatError = null
            )
        }
    }

    fun runWhatIfSimulation(scenario: String) {
        val trimmed = scenario.trim()
        if (trimmed.isEmpty()) return
        val match = _detailState.value.match ?: return
        whatIfJob?.cancel()
        whatIfJob = launchSafe {
            _detailState.update {
                it.copy(
                    whatIfState = WhatIfUiState.Loading,
                    activeWhatIfScenario = trimmed
                )
            }
            try {
                val result = aiRepository.simulateWhatIfScenario(match, trimmed)
                _detailState.update {
                    it.copy(
                        whatIfState = WhatIfUiState.Success(result),
                        activeWhatIfScenario = trimmed
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "What-if simulation timed out", e)
                _detailState.update {
                    it.copy(
                        whatIfState = WhatIfUiState.Error(
                            "El simulador tardó demasiado en recalcular. Toca 'Reintentar'."
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "What-if simulation failed", e)
                _detailState.update {
                    it.copy(whatIfState = WhatIfUiState.Error(formatAiError(e)))
                }
            }
        }
    }

    fun clearWhatIfSimulation() {
        whatIfJob?.cancel()
        _detailState.update {
            it.copy(
                whatIfState = WhatIfUiState.Idle,
                activeWhatIfScenario = ""
            )
        }
    }

    fun saveCurrentPoissonPrediction() {
        val match = _detailState.value.match ?: return
        launchSafe {
            runCatching { historyRepository.savePoissonPrediction(match) }
        }
    }

    fun toggleFavoriteTeam(team: LeagueTeamOption) {
        val wasFavorite = team.teamId in latestAlertPrefs.favoriteTeamIds
        launchSafe {
            favoritesRepository.toggleFavoriteTeam(team)
            val known = collectKnownMatches()
            val matching = known.filter {
                it.homeTeam.id == team.teamId || it.awayTeam.id == team.teamId
            }
            if (!wasFavorite) {
                scheduleOrActivateForMatchingMatches(matching)
            } else {
                val remainingFavTeams = latestAlertPrefs.favoriteTeamIds - team.teamId
                matching.forEach { m ->
                    val stillWatched = m.id in latestAlertPrefs.scheduledAlertMatchIds ||
                        m.homeTeam.id in remainingFavTeams ||
                        m.awayTeam.id in remainingFavTeams ||
                        m.leagueSlug in latestAlertPrefs.favoriteLeagueSlugs
                    if (!stillWatched) {
                        reminderScheduler.cancel(m.id)
                    }
                }
            }
            TactiQWidgetUpdateWorker.enqueueImmediateRefresh(getApplication())
        }
    }

    fun toggleTeamAlertGoals(teamId: String) {
        launchSafe {
            favoritesRepository.updateTeamAlertFilter(teamId) { it.copy(notifyGoals = !it.notifyGoals) }
        }
    }

    fun toggleTeamAlertLineup(teamId: String) {
        launchSafe {
            favoritesRepository.updateTeamAlertFilter(teamId) { it.copy(notifyLineup = !it.notifyLineup) }
        }
    }

    fun toggleTeamAlertStartEnd(teamId: String) {
        launchSafe {
            favoritesRepository.updateTeamAlertFilter(teamId) { it.copy(notifyStartEnd = !it.notifyStartEnd) }
        }
    }

    fun toggleFavoriteLeague(leagueSlug: String) {
        val wasFavorite = leagueSlug in latestAlertPrefs.favoriteLeagueSlugs
        launchSafe {
            favoritesRepository.toggleFavoriteLeague(leagueSlug)
            if (!wasFavorite) {
                val known = collectKnownMatches()
                val matching = known.filter { it.leagueSlug == leagueSlug }
                scheduleOrActivateForMatchingMatches(matching)
            }
            TactiQWidgetUpdateWorker.enqueueImmediateRefresh(getApplication())
        }
    }

    fun toggleMatchPreAlert(match: FootballMatch): ReminderActionResult {
        val alreadyScheduled = match.id in latestAlertPrefs.scheduledAlertMatchIds
        return if (alreadyScheduled) {
            val res = reminderScheduler.cancel(match.id)
            val updatedPrefs = latestAlertPrefs.copy(
                scheduledAlertMatchIds = latestAlertPrefs.scheduledAlertMatchIds - match.id,
                watchedMatchesMeta = latestAlertPrefs.watchedMatchesMeta.filterNot { it.matchId == match.id }
            )
            latestAlertPrefs = updatedPrefs
            launchSafe {
                favoritesRepository.setWatchedMatch(match, watched = false)
            }
            syncBackgroundAlertService(updatedPrefs)
            res
        } else {
            val res = reminderScheduler.scheduleOrActivateWatch(match)
            if (res.scheduled) {
                alertNotifier.seedMatchSnapshot(match)
                launchSafe {
                    favoritesRepository.setWatchedMatch(match, watched = true)
                }
                if (res.activateServiceNow &&
                    latestAlertPrefs.notificationsEnabled &&
                    latestAlertPrefs.backgroundInstantAlerts &&
                    alertNotifier.hasNotificationPermission()
                ) {
                    LiveAlertMonitorService.startIfEligible(getApplication())
                }
            }
            res
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        launchSafe {
            favoritesRepository.setNotificationsEnabled(enabled)
        }
    }

    fun setNotifyKickoff(enabled: Boolean) {
        launchSafe {
            favoritesRepository.setNotifyKickoff(enabled)
        }
    }

    fun setNotifyGoals(enabled: Boolean) {
        launchSafe {
            favoritesRepository.setNotifyGoals(enabled)
        }
    }

    fun setNotifyRedCards(enabled: Boolean) {
        launchSafe {
            favoritesRepository.setNotifyRedCards(enabled)
        }
    }

    fun setNotifyLivePressure(enabled: Boolean) {
        launchSafe {
            favoritesRepository.setNotifyLivePressure(enabled)
        }
    }

    fun setPressureScopeAllLive(enabled: Boolean) {
        launchSafe {
            favoritesRepository.setPressureScopeAllLive(enabled)
        }
    }

    fun setBackgroundInstantAlerts(enabled: Boolean) {
        launchSafe {
            favoritesRepository.setBackgroundInstantAlerts(enabled)
        }
    }

    val pinnedDynamicBarMatchId: StateFlow<String?> = LiveMatchDynamicBarService.pinnedMatchIdFlow

    fun togglePinMatchInDynamicBar(match: FootballMatch): String {
        val currentPinned = LiveMatchDynamicBarService.pinnedMatchIdFlow.value
        return if (currentPinned == match.id) {
            LiveMatchDynamicBarService.unpin(getApplication(), markDismissed = true)
            "Marcador fijo retirado de la barra."
        } else {
            val started = LiveMatchDynamicBarService.pinMatch(
                context = getApplication(),
                match = match,
                isAutoFavorite = false
            )
            if (started) {
                "📌 Marcador fijado en la barra · Actualizando cada 12s."
            } else {
                "Activa el permiso de notificaciones para fijar el marcador en la barra."
            }
        }
    }

    fun setAutoPinFavoriteLiveBar(enabled: Boolean) {
        launchSafe {
            favoritesRepository.setAutoPinFavoriteLiveBar(enabled)
            if (enabled) {
                val liveFav = collectKnownMatches().firstOrNull { m ->
                    m.status == MatchStatus.LIVE &&
                        (m.homeTeam.id in latestAlertPrefs.favoriteTeamIds ||
                            m.awayTeam.id in latestAlertPrefs.favoriteTeamIds)
                }
                if (liveFav != null) {
                    LiveMatchDynamicBarService.startAutoForFavoriteIfEligible(getApplication(), liveFav)
                }
            }
        }
    }

    fun addParlayLeg(match: FootballMatch, market: BettingMarketOption, odd: Double) {
        val probPct = match.prediction.probabilityFor(market).coerceIn(1, 99)
        val leg = ParlayLeg(
            id = "${match.id}_${market.name}",
            matchId = match.id,
            leagueSlug = match.leagueSlug,
            leagueName = match.leagueName,
            homeName = match.homeTeam.shortName,
            awayName = match.awayTeam.shortName,
            matchTimeDisplay = match.localTimeDisplay,
            market = market,
            modelProbPct = probPct,
            bookmakerOdd = odd.coerceIn(1.01, 100.0)
        )
        _parlayLegs.update { current ->
            val withoutSame = current.filterNot { it.id == leg.id }
            withoutSame + leg
        }
    }

    fun updateParlayLegOdd(legId: String, newOdd: Double) {
        _parlayLegs.update { current ->
            current.map { if (it.id == legId) it.copy(bookmakerOdd = newOdd.coerceIn(1.01, 100.0)) else it }
        }
    }

    fun removeParlayLeg(legId: String) {
        _parlayLegs.update { current -> current.filterNot { it.id == legId } }
    }

    fun clearParlayLegs() {
        _parlayLegs.value = emptyList()
    }

    fun replaceParlayLegs(newLegs: List<ParlayLeg>) {
        _parlayLegs.value = newLegs.distinctBy { it.id }
    }

    fun appendParlayLegs(newLegs: List<ParlayLeg>) {
        _parlayLegs.update { current ->
            val existingIds = current.map { it.id }.toSet()
            current + newLegs.filter { it.id !in existingIds }
        }
    }

    fun ensureParlayCandidatesLoaded(forceRefresh: Boolean = false) {
        val activeSport = _selectedSport.value
        val currentEligible = (_liveMatchesState.value.matches +
            _matchesState.value.matches +
            _parlayCandidatePool.value)
            .filter { it.sport == activeSport }
            .distinctBy { it.id }
            .count { it.status == MatchStatus.PRE || (it.status == MatchStatus.LIVE && it.currentMinute < 72) }
        if (!forceRefresh && (currentEligible >= 6 || _isLoadingParlayCandidates.value)) return

        launchSafe {
            _isLoadingParlayCandidates.value = true
            try {
                val upcoming = if (activeSport == SportMode.AMERICAN_FOOTBALL) {
                    americanRepository.fetchMatches("all_american", DateFilterOption.NEXT_DAYS)
                } else {
                    repository.fetchMatches("all", DateFilterOption.NEXT_DAYS)
                }
                if (_selectedSport.value == activeSport) {
                    _parlayCandidatePool.value = upcoming
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Error loading parlay candidate matches: ${e.message}")
            } finally {
                _isLoadingParlayCandidates.value = false
            }
        }
    }

    private fun collectKnownMatches(): List<FootballMatch> {
        return (_liveMatchesState.value.matches +
            _matchesState.value.matches +
            listOfNotNull(_detailState.value.match))
            .distinctBy { it.id }
    }

    private fun isMatchActiveOrImminent(match: FootballMatch, nowMs: Long = System.currentTimeMillis()): Boolean {
        val prefs = latestAlertPrefs
        val isFavOrBell = match.id in prefs.scheduledAlertMatchIds ||
            match.homeTeam.id in prefs.favoriteTeamIds ||
            match.awayTeam.id in prefs.favoriteTeamIds
        val preWindowMs = if (isFavOrBell) 75L * 60_000L else 15L * 60_000L
        return when (match.status) {
            MatchStatus.LIVE -> true
            MatchStatus.POST -> false
            MatchStatus.PRE -> {
                match.dateEpochMs > 0L &&
                    (match.dateEpochMs - nowMs) in (-4L * 3600_000L)..preWindowMs
            }
        }
    }

    private fun scheduleOrActivateForMatchingMatches(matches: List<FootballMatch>) {
        if (matches.isEmpty()) return
        val nowMs = System.currentTimeMillis()
        var activateNow = false
        for (m in matches) {
            if (m.status == MatchStatus.PRE && m.dateEpochMs > nowMs) {
                val res = reminderScheduler.scheduleOrActivateWatch(m)
                if (res.activateServiceNow) {
                    activateNow = true
                }
            }
            if (isMatchActiveOrImminent(m, nowMs)) {
                alertNotifier.seedMatchSnapshot(m)
                activateNow = true
            }
        }
        if (activateNow &&
            latestAlertPrefs.notificationsEnabled &&
            latestAlertPrefs.backgroundInstantAlerts &&
            alertNotifier.hasNotificationPermission()
        ) {
            LiveAlertMonitorService.startIfEligible(getApplication())
        }
    }

    private fun syncWatchedStatusesAndService(matches: List<FootballMatch>) {
        if (matches.isEmpty()) return
        alertNotifier.seedMatches(matches)
        val prefs = latestAlertPrefs
        val nowMs = System.currentTimeMillis()
        if (prefs.notificationsEnabled) {
            // Asegura OneTimeWorkRequest puntuales (55 min antes XI + inicio exacto) con KEEP para próximos favoritos
            for (m in matches) {
                val isFavOrBell = m.id in prefs.scheduledAlertMatchIds ||
                    m.homeTeam.id in prefs.favoriteTeamIds ||
                    m.awayTeam.id in prefs.favoriteTeamIds ||
                    m.leagueSlug in prefs.favoriteLeagueSlugs
                if (isFavOrBell && m.status == MatchStatus.PRE && m.dateEpochMs > nowMs) {
                    reminderScheduler.scheduleOrActivateWatch(m)
                }
            }
        }
        if (prefs.scheduledAlertMatchIds.isNotEmpty()) {
            val metaById = prefs.watchedMatchesMeta.associateBy { it.matchId }
            val updates = mutableMapOf<String, MatchStatus>()
            for (m in matches) {
                if (m.id in prefs.scheduledAlertMatchIds) {
                    val prevStatus = metaById[m.id]?.lastKnownStatus
                    if (m.status == MatchStatus.POST || (prevStatus != null && prevStatus != m.status)) {
                        updates[m.id] = m.status
                    }
                }
            }
            if (updates.isNotEmpty()) {
                launchSafe {
                    favoritesRepository.syncWatchedMatchStatuses(updates)
                }
            }
        }
        syncBackgroundAlertService(prefs)
    }

    fun syncBackgroundAlertService(prefs: AlertPreferences = latestAlertPrefs) {
        val ctx = getApplication<Application>()
        val hasAnyTargets = prefs.scheduledAlertMatchIds.isNotEmpty() ||
            prefs.watchedMatchesMeta.isNotEmpty() ||
            prefs.favoriteTeamIds.isNotEmpty() ||
            prefs.favoriteLeagueSlugs.isNotEmpty() ||
            (prefs.notifyLivePressure && prefs.pressureScopeAllLive)

        if (!prefs.notificationsEnabled ||
            !prefs.backgroundInstantAlerts ||
            !hasAnyTargets ||
            !alertNotifier.hasNotificationPermission()
        ) {
            LiveAlertMonitorService.stop(ctx)
            return
        }

        val nowMs = System.currentTimeMillis()
        val knownMatches = collectKnownMatches()
        val hasActiveBell = prefs.watchedMatchesMeta.any { it.isImminentOrLive(nowMs) || it.isInLineupWatchWindow(nowMs) } ||
            knownMatches.any { it.id in prefs.scheduledAlertMatchIds && isMatchActiveOrImminent(it, nowMs) }
        val hasActiveFav = knownMatches.any { m ->
            (m.homeTeam.id in prefs.favoriteTeamIds ||
                m.awayTeam.id in prefs.favoriteTeamIds ||
                m.leagueSlug in prefs.favoriteLeagueSlugs) && isMatchActiveOrImminent(m, nowMs)
        }
        val hasAllLive = prefs.notifyLivePressure && prefs.pressureScopeAllLive &&
            knownMatches.any { it.status == MatchStatus.LIVE }

        if (hasActiveBell || hasActiveFav || hasAllLive) {
            LiveAlertMonitorService.startIfEligible(ctx)
            return
        }

        // Si solo existen partidos marcados con campana y ninguno está en vivo o en ventana previa, detener de inmediato
        val hasTeamOrLeagueWatches = prefs.favoriteTeamIds.isNotEmpty() ||
            prefs.favoriteLeagueSlugs.isNotEmpty() ||
            (prefs.notifyLivePressure && prefs.pressureScopeAllLive)
        if (!hasTeamOrLeagueWatches) {
            LiveAlertMonitorService.stop(ctx)
            return
        }

        // Si hay equipos/ligas favoritas del deporte actual cargados y ninguno está activo o próximo, detener
        val activeSport = _selectedSport.value
        val hasTargetsOutsideActiveSport = prefs.favoriteLeagueSlugs.any {
            SupportedLeagues.sportOf(it) != activeSport
        } || prefs.favoriteTeamsMeta.any {
            it.leagueSlug.isNotBlank() && SupportedLeagues.sportOf(it.leagueSlug) != activeSport
        } || (prefs.notifyLivePressure && prefs.pressureScopeAllLive)

        if (!hasTargetsOutsideActiveSport && knownMatches.isNotEmpty()) {
            LiveAlertMonitorService.stop(ctx)
        }
    }

    private fun startInstantAlertsWatcherIfNeeded(targetSport: SportMode) {
        if (instantAlertsJob?.isActive == true) return
        if (!isForegroundResumed) return
        instantAlertsJob = launchSafe {
            while (isActive && isForegroundResumed && _selectedSport.value == targetSport) {
                try {
                    delay(LIVE_POLL_INTERVAL_MS)
                    if (!isForegroundResumed || _selectedSport.value != targetSport) break
                    val prefs = latestAlertPrefs
                    val hasTargets = prefs.scheduledAlertMatchIds.isNotEmpty() ||
                        prefs.watchedMatchesMeta.isNotEmpty() ||
                        prefs.favoriteTeamIds.isNotEmpty() ||
                        prefs.favoriteLeagueSlugs.isNotEmpty() ||
                        (prefs.notifyLivePressure && prefs.pressureScopeAllLive)
                    if (!prefs.notificationsEnabled || !hasTargets) break

                    val favTeamLeagues = prefs.favoriteTeamsMeta
                        .filter { it.leagueSlug.isNotBlank() }
                        .filter { (it.leagueSlug in SupportedLeagues.AMERICAN_SLUGS) == (targetSport == SportMode.AMERICAN_FOOTBALL) }
                        .map { it.leagueSlug }

                    // Solo consultar el deporte activo en este momento, nunca ambos al mismo tiempo
                    val watched = if (targetSport == SportMode.AMERICAN_FOOTBALL) {
                        val americanFavLeagues = (prefs.favoriteLeagueSlugs.filter { it in SupportedLeagues.AMERICAN_SLUGS } + favTeamLeagues).toSet()
                        if (prefs.notifyLivePressure && prefs.pressureScopeAllLive) {
                            val favs = americanRepository.fetchWatchedScoreboardsToday(americanFavLeagues)
                            val live = americanRepository.fetchLiveMatchesAllLeagues()
                            (favs + live).distinctBy { it.id }
                        } else {
                            val leagues = (americanFavLeagues +
                                prefs.watchedMatchesMeta.filter { it.sport == SportMode.AMERICAN_FOOTBALL }.map { it.leagueSlug }
                                ).filter { it.isNotBlank() }.toSet()
                            americanRepository.fetchWatchedScoreboardsToday(leagues)
                        }
                    } else {
                        val soccerFavLeagues = (prefs.favoriteLeagueSlugs.filter { it !in SupportedLeagues.AMERICAN_SLUGS } + favTeamLeagues).toSet()
                        if (prefs.notifyLivePressure && prefs.pressureScopeAllLive) {
                            val favs = repository.fetchWatchedScoreboardsToday(soccerFavLeagues)
                            val live = repository.fetchLiveMatchesAllLeagues()
                            (favs + live).distinctBy { it.id }
                        } else {
                            val leagues = (soccerFavLeagues +
                                prefs.watchedMatchesMeta.filter { it.sport == SportMode.SOCCER }.map { it.leagueSlug }
                                ).filter { it.isNotBlank() }.toSet()
                            val fallbackLeagues = if (leagues.isEmpty() && prefs.favoriteTeamIds.isNotEmpty()) setOf("all") else leagues
                            repository.fetchWatchedScoreboardsToday(fallbackLeagues)
                        }
                    }

                    // Detectar alineaciones confirmadas (~1h antes) para partidos favoritos o marcados con campana
                    val nowMs = System.currentTimeMillis()
                    val bellIds = prefs.scheduledAlertMatchIds + prefs.watchedMatchesMeta.map { it.matchId }
                    val candidatePool = (watched + collectKnownMatches().filter { it.sport == targetSport })
                        .distinctBy { it.id }
                    val lineupCandidates = candidatePool.filter { m ->
                        val isFavOrBell = m.id in bellIds ||
                            m.homeTeam.id in prefs.favoriteTeamIds ||
                            m.awayTeam.id in prefs.favoriteTeamIds
                        val inLineupWindow = m.dateEpochMs > 0L &&
                            (m.dateEpochMs - nowMs) in (-15L * 60_000L)..(75L * 60_000L)
                        val lastProbe = lastLineupProbeAt[m.id] ?: 0L
                        isFavOrBell &&
                            m.status == MatchStatus.PRE &&
                            inLineupWindow &&
                            !m.hasConfirmedLineups() &&
                            !alertNotifier.hasSentLineupAlert(m.id) &&
                            (nowMs - lastProbe) >= 60_000L
                    }.take(3)

                    val probedById = mutableMapOf<String, FootballMatch>()
                    for (cand in lineupCandidates) {
                        lastLineupProbeAt[cand.id] = nowMs
                        val detail = runCatching {
                            if (targetSport == SportMode.AMERICAN_FOOTBALL) {
                                americanRepository.fetchMatchDetail(cand.leagueSlug, cand.id, forceRefresh = true)
                            } else {
                                repository.fetchMatchDetail(cand.leagueSlug, cand.id, forceRefresh = true)
                            }
                        }.getOrNull()
                        if (detail != null) {
                            val merged = mergePreservingContext(cand, detail)
                            probedById[merged.id] = merged
                            prefetchedLiveDetails[merged.id] = System.currentTimeMillis() to merged
                            syncSingleMatchAcrossLists(merged)
                        }
                    }

                    val enrichedWatched = (watched.map { probedById[it.id] ?: it } +
                        probedById.values.filter { p -> watched.none { it.id == p.id } })
                        .distinctBy { it.id }

                    alertNotifier.evaluateLiveAlerts(enrichedWatched, prefs)
                    syncWatchedStatusesAndService(enrichedWatched)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Instant alert poll skipped: ${e.message}")
                }
            }
        }
    }

    fun sendTestNotification() {
        alertNotifier.sendTestAlert()
    }

    fun verifyPendingPredictionsNow() {
        launchSafe {
            _accuracyState.update { it.copy(isVerifying = true) }
            try {
                historyRepository.evaluateAgainstLoadedMatches(_matchesState.value.matches)
                historyRepository.evaluateAllPendingFromNetwork()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Pending predictions verification skipped: ${e.message}")
            } finally {
                _accuracyState.update { it.copy(isVerifying = false) }
            }
        }
    }

    fun deletePredictionRecord(id: String) {
        launchSafe {
            historyRepository.deleteRecord(id)
        }
    }

    fun clearPredictionHistory() {
        launchSafe {
            historyRepository.clearAll()
        }
    }

    private fun applyLiveStandingsVariation(
        leagueSlug: String,
        officialRows: List<StandingRow>
    ): Triple<List<StandingRow>, Boolean, Int> {
        if (officialRows.isEmpty()) return Triple(officialRows, false, 0)
        val livePool = (
            _liveMatchesState.value.matches +
                _matchesState.value.matches +
                _matchesState.value.matchesByDate[DateFilterOption.TODAY].orEmpty()
            )
            .distinctBy { it.id }
            .filter { it.status == MatchStatus.LIVE && it.leagueSlug == leagueSlug }
        if (livePool.isEmpty()) {
            return Triple(officialRows, false, 0)
        }

        val liveMatchByTeamId = mutableMapOf<String, Pair<FootballMatch, Boolean>>()
        val liveMatchByName = mutableMapOf<String, Pair<FootballMatch, Boolean>>()
        livePool.forEach { m ->
            if (m.homeTeam.id.isNotBlank()) liveMatchByTeamId[m.homeTeam.id] = m to true
            if (m.awayTeam.id.isNotBlank()) liveMatchByTeamId[m.awayTeam.id] = m to false
            val hNorm = normalizeSearchText(m.homeTeam.shortName.ifBlank { m.homeTeam.name })
            val aNorm = normalizeSearchText(m.awayTeam.shortName.ifBlank { m.awayTeam.name })
            if (hNorm.isNotBlank()) liveMatchByName[hNorm] = m to true
            if (aNorm.isNotBlank()) liveMatchByName[aNorm] = m to false
        }

        val adjusted = officialRows.map { row ->
            val matchPair = liveMatchByTeamId[row.teamId]
                ?: liveMatchByName[normalizeSearchText(row.shortName.ifBlank { row.teamName })]
            if (matchPair == null) {
                row.copy(isLivePlaying = false, liveMatchScoreBadge = "")
            } else {
                val (match, isHome) = matchPair
                val ownGoals = (if (isHome) match.homeTeam.score else match.awayTeam.score) ?: 0
                val oppGoals = (if (isHome) match.awayTeam.score else match.homeTeam.score) ?: 0
                val ptsDelta = when {
                    ownGoals > oppGoals -> 3
                    ownGoals == oppGoals -> 1
                    else -> 0
                }
                val winDelta = if (ownGoals > oppGoals) 1 else 0
                val drawDelta = if (ownGoals == oppGoals) 1 else 0
                val lossDelta = if (ownGoals < oppGoals) 1 else 0
                val scoreText = "${match.homeTeam.score ?: 0}-${match.awayTeam.score ?: 0}"
                val clockShort = match.clockDisplay.ifBlank { "EN VIVO" }.take(6)
                row.copy(
                    played = row.played + 1,
                    wins = row.wins + winDelta,
                    draws = row.draws + drawDelta,
                    losses = row.losses + lossDelta,
                    goalsFor = row.goalsFor + ownGoals,
                    goalsAgainst = row.goalsAgainst + oppGoals,
                    goalDiff = row.goalDiff + (ownGoals - oppGoals),
                    points = row.points + ptsDelta,
                    isLivePlaying = true,
                    liveMatchScoreBadge = "$scoreText $clockShort"
                )
            }
        }

        val hasAnyMatchedTeam = adjusted.any { it.isLivePlaying }
        if (!hasAnyMatchedTeam) return Triple(officialRows, false, 0)

        val officialRankByKey = officialRows.associate { row ->
            "${row.groupName}_${row.teamId.ifBlank { row.teamName }}" to row.rank
        }

        val groupOrder = officialRows.map { it.groupName }.distinct()
        val reRanked = groupOrder.flatMap { grp ->
            val grpRows = adjusted.filter { it.groupName == grp }
                .sortedWith(
                    compareByDescending<StandingRow> { it.points }
                        .thenByDescending { it.goalDiff }
                        .thenByDescending { it.goalsFor }
                        .thenBy { officialRankByKey["${it.groupName}_${it.teamId.ifBlank { it.teamName }}"] ?: it.rank }
                )
            grpRows.mapIndexed { idx, row ->
                val newRank = idx + 1
                val prevRank = officialRankByKey["${row.groupName}_${row.teamId.ifBlank { row.teamName }}"] ?: row.rank
                row.copy(
                    rank = newRank,
                    rankChange = prevRank - newRank
                )
            }
        }

        return Triple(reRanked, true, livePool.size)
    }

    private fun refreshStandingsLiveVariationIfActive() {
        val st = _standingsState.value
        val base = st.officialRows
        if (base.isEmpty()) return
        val (liveRows, hasLive, liveCount) = applyLiveStandingsVariation(st.selectedLeagueSlug, base)
        if (liveRows != st.rows || hasLive != st.hasLiveVariation || liveCount != st.liveMatchesCountInLeague) {
            _standingsState.update {
                it.copy(
                    rows = liveRows,
                    hasLiveVariation = hasLive,
                    liveMatchesCountInLeague = liveCount
                )
            }
        }
    }

    fun loadStandings(leagueSlug: String, forceRefresh: Boolean = false) {
        standingsJob?.cancel()
        val sport = SupportedLeagues.sportOf(leagueSlug)
        standingsJob = launchSafe {
            _standingsState.update {
                it.copy(
                    selectedSport = sport,
                    selectedLeagueSlug = leagueSlug,
                    isLoading = true,
                    errorMessage = null
                )
            }
            try {
                val rows = if (sport == SportMode.AMERICAN_FOOTBALL) {
                    americanRepository.fetchStandings(leagueSlug, forceRefresh)
                } else {
                    repository.fetchStandings(leagueSlug, forceRefresh)
                }
                val (adjustedRows, hasLive, liveCount) = applyLiveStandingsVariation(leagueSlug, rows)
                _standingsState.update {
                    it.copy(
                        rows = adjustedRows,
                        officialRows = rows,
                        hasLiveVariation = hasLive,
                        liveMatchesCountInLeague = liveCount,
                        isLoading = false,
                        errorMessage = null
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Standings load failed", e)
                _standingsState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = "No se pudo cargar la tabla de posiciones."
                    )
                }
            }
        }
    }

    fun loadPlayersLeague(leagueSlug: String, forceRefresh: Boolean = false) {
        playersJob?.cancel()
        standalonePlayerAiJobs.values.forEach { it.cancel() }
        standalonePlayerAiJobs.clear()
        val sport = SupportedLeagues.sportOf(leagueSlug)
        playersJob = launchSafe {
            _playersState.update {
                it.copy(
                    selectedSport = sport,
                    selectedLeagueSlug = leagueSlug,
                    isLoadingTeams = true,
                    isLoadingPlayers = true,
                    errorMessage = null,
                    playerAiStates = emptyMap()
                )
            }
            try {
                val teams = if (sport == SportMode.AMERICAN_FOOTBALL) {
                    americanRepository.fetchLeagueTeams(leagueSlug)
                } else {
                    repository.fetchLeagueTeams(leagueSlug)
                }
                val firstTeam = teams.firstOrNull()
                _playersState.update {
                    it.copy(
                        teams = teams,
                        selectedTeam = firstTeam,
                        overview = null,
                        isLoadingTeams = false,
                        isLoadingPlayers = firstTeam != null
                    )
                }
                if (firstTeam != null) {
                    val overview = if (sport == SportMode.AMERICAN_FOOTBALL) {
                        americanRepository.fetchTeamPlayersOverview(leagueSlug, firstTeam, forceRefresh)
                    } else {
                        repository.fetchTeamPlayersOverview(leagueSlug, firstTeam, forceRefresh)
                    }
                    _playersState.update {
                        it.copy(
                            overview = overview,
                            isLoadingPlayers = false,
                            errorMessage = null
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Players league load failed", e)
                _playersState.update {
                    it.copy(
                        isLoadingTeams = false,
                        isLoadingPlayers = false,
                        errorMessage = "No se pudieron cargar las estadísticas de jugadores."
                    )
                }
            }
        }
    }

    fun selectPlayersTeam(team: LeagueTeamOption, forceRefresh: Boolean = false) {
        playersJob?.cancel()
        standalonePlayerAiJobs.values.forEach { it.cancel() }
        standalonePlayerAiJobs.clear()
        val leagueSlug = _playersState.value.selectedLeagueSlug
        val sport = SupportedLeagues.sportOf(leagueSlug)
        playersJob = launchSafe {
            _playersState.update {
                it.copy(
                    selectedTeam = team,
                    isLoadingPlayers = true,
                    errorMessage = null,
                    playerAiStates = emptyMap()
                )
            }
            try {
                val overview = if (sport == SportMode.AMERICAN_FOOTBALL) {
                    americanRepository.fetchTeamPlayersOverview(leagueSlug, team, forceRefresh)
                } else {
                    repository.fetchTeamPlayersOverview(leagueSlug, team, forceRefresh)
                }
                _playersState.update {
                    it.copy(
                        overview = overview,
                        isLoadingPlayers = false,
                        errorMessage = null
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Players team load failed", e)
                _playersState.update {
                    it.copy(
                        isLoadingPlayers = false,
                        errorMessage = "No se pudieron cargar los jugadores de ${team.shortName}."
                    )
                }
            }
        }
    }

    fun selectPlayerPositionFilter(filter: PlayerPositionFilter) {
        _playersState.update { it.copy(positionFilter = filter) }
    }

    fun updatePlayerSearchQuery(query: String) {
        _playersState.update { it.copy(searchQuery = query) }
    }

    fun refreshPlayers() {
        val current = _playersState.value
        val team = current.selectedTeam
        if (team != null) {
            selectPlayersTeam(team, forceRefresh = true)
        } else {
            loadPlayersLeague(current.selectedLeagueSlug, forceRefresh = true)
        }
    }

    fun analyzeStandalonePlayerWithAi(player: FeaturedPlayerSummary) {
        val stateSnap = _playersState.value
        val leagueSlug = stateSnap.selectedLeagueSlug
        val sport = stateSnap.selectedSport
        val team = stateSnap.selectedTeam ?: LeagueTeamOption(
            teamId = player.teamId,
            name = player.teamName,
            shortName = player.teamName,
            logoUrl = "",
            leagueSlug = leagueSlug
        )
        val key = "${player.teamId}_${player.id}"
        standalonePlayerAiJobs[key]?.cancel()
        standalonePlayerAiJobs[key] = launchSafe {
            _playersState.update { st ->
                st.copy(playerAiStates = st.playerAiStates + (key to PlayerAiUiState.Loading))
            }
            try {
                val contextMatch = if (sport == SportMode.AMERICAN_FOOTBALL) {
                    americanRepository.buildTeamContextMatchForAi(leagueSlug, team)
                } else {
                    val existing = (_liveMatchesState.value.matches + _matchesState.value.matches)
                        .firstOrNull {
                            it.sport == SportMode.SOCCER &&
                                (it.homeTeam.id == team.teamId || it.awayTeam.id == team.teamId) &&
                                it.status != MatchStatus.POST
                        }
                    if (existing != null) {
                        existing
                    } else {
                        val cal = runCatching {
                            repository.fetchTeamCalendarOverview(team, _matchesState.value.matches)
                        }.getOrNull()
                        val nextFx = cal?.upcomingMatches?.firstOrNull()
                        if (nextFx != null) {
                            buildMatchSeedFromFixture(nextFx)
                        } else {
                            val tSum = TeamSummary(
                                id = team.teamId,
                                name = team.name,
                                shortName = team.shortName,
                                abbreviation = team.shortName.take(3).uppercase(),
                                logoUrl = team.logoUrl,
                                colorHex = "00E676"
                            )
                            val oppSum = TeamSummary(
                                id = "next_opp",
                                name = "Próximo Rival",
                                shortName = "Próximo Rival",
                                abbreviation = "RIV",
                                logoUrl = "",
                                colorHex = "00B0FF"
                            )
                            FootballMatch(
                                id = "ctx_${leagueSlug}_${team.teamId}",
                                leagueSlug = leagueSlug,
                                leagueName = SupportedLeagues.bySlug(leagueSlug).name,
                                dateIso = "",
                                localTimeDisplay = "Próximo Juego",
                                localDateDisplay = "Temporada",
                                status = MatchStatus.PRE,
                                statusDetail = "Proyección de temporada",
                                clockDisplay = "0'",
                                currentMinute = 0,
                                venue = "",
                                homeTeam = tSum,
                                awayTeam = oppSum,
                                prediction = PoissonPredictionEngine.calculatePrediction(
                                    homeTeam = tSum,
                                    awayTeam = oppSum,
                                    homeStanding = null,
                                    awayStanding = null,
                                    status = MatchStatus.PRE,
                                    currentMinute = 0,
                                    liveStats = emptyList()
                                ),
                                sport = SportMode.SOCCER
                            )
                        }
                    }
                }
                val alignedPlayer = player.copy(
                    isHome = contextMatch.homeTeam.id == player.teamId
                )
                val projection = aiRepository.analyzePlayerProjection(contextMatch, alignedPlayer)
                _playersState.update { st ->
                    st.copy(playerAiStates = st.playerAiStates + (key to PlayerAiUiState.Success(projection)))
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Standalone player AI timed out", e)
                _playersState.update { st ->
                    st.copy(
                        playerAiStates = st.playerAiStates + (key to PlayerAiUiState.Error(
                            "La proyección tardó demasiado en responder. Reintenta."
                        ))
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Standalone player AI failed", e)
                _playersState.update { st ->
                    st.copy(
                        playerAiStates = st.playerAiStates + (key to PlayerAiUiState.Error(formatAiError(e)))
                    )
                }
            }
        }
    }

    fun requestLiveTacticalReadingForDetail() {
        val currentMatch = _detailState.value.match ?: return
        liveTacticalJob?.cancel()
        liveTacticalJob = launchSafe {
            _detailState.update { it.copy(liveTacticalState = LiveTacticalUiState.Loading) }
            try {
                val reading = aiRepository.generateLiveTacticalReading(currentMatch)
                _detailState.update {
                    if (it.match?.id == currentMatch.id) {
                        it.copy(liveTacticalState = LiveTacticalUiState.Success(reading))
                    } else it
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Live tactical AI timed out", e)
                _detailState.update {
                    it.copy(
                        liveTacticalState = LiveTacticalUiState.Error(
                            "La lectura táctica tardó demasiado. Toca Reintentar."
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Live tactical AI failed", e)
                _detailState.update {
                    it.copy(liveTacticalState = LiveTacticalUiState.Error(formatAiError(e)))
                }
            }
        }
    }

    fun requestLiveTacticalReadingForMatch(match: FootballMatch) {
        val matchId = match.id
        liveCardTacticalJobs[matchId]?.cancel()
        liveCardTacticalJobs[matchId] = launchSafe {
            _liveMatchesState.update { st ->
                st.copy(liveCardTacticalStates = st.liveCardTacticalStates + (matchId to LiveTacticalUiState.Loading))
            }
            try {
                val hydrated = if (match.stats.isEmpty() || match.events.isEmpty()) {
                    val isAmerican = match.sport == SportMode.AMERICAN_FOOTBALL ||
                        SupportedLeagues.sportOf(match.leagueSlug) == SportMode.AMERICAN_FOOTBALL
                    val fetched = runCatching {
                        if (isAmerican) {
                            americanRepository.fetchLiveMatchSummary(match.leagueSlug, match.id, match)
                        } else {
                            repository.fetchLiveMatchSummary(match.leagueSlug, match.id, match)
                        }
                    }.getOrNull()
                    if (fetched != null) {
                        syncSingleMatchAcrossLists(fetched)
                        fetched
                    } else match
                } else match

                val reading = aiRepository.generateLiveTacticalReading(hydrated)
                _liveMatchesState.update { st ->
                    st.copy(
                        liveCardTacticalStates = st.liveCardTacticalStates + (matchId to LiveTacticalUiState.Success(reading))
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Live card tactical AI timed out", e)
                _liveMatchesState.update { st ->
                    st.copy(
                        liveCardTacticalStates = st.liveCardTacticalStates + (
                            matchId to LiveTacticalUiState.Error("Tiempo de espera agotado. Reintenta.")
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Live card tactical AI failed", e)
                _liveMatchesState.update { st ->
                    st.copy(
                        liveCardTacticalStates = st.liveCardTacticalStates + (
                            matchId to LiveTacticalUiState.Error(formatAiError(e))
                        )
                    )
                }
            }
        }
    }

    fun loadPredictorLeague(leagueSlug: String) {
        predictorJob?.cancel()
        val sport = SupportedLeagues.sportOf(leagueSlug)
        predictorJob = launchSafe {
            _predictorState.update {
                it.copy(
                    selectedSport = sport,
                    selectedLeagueSlug = leagueSlug,
                    isLoadingTeams = true,
                    errorMessage = null,
                    aiState = AiAnalysisUiState.Idle
                )
            }
            try {
                val rows = if (sport == SportMode.AMERICAN_FOOTBALL) {
                    americanRepository.fetchStandings(leagueSlug)
                } else {
                    repository.fetchStandings(leagueSlug)
                }
                val home = rows.getOrNull(0)
                val away = rows.getOrNull(1)
                val simulated = buildSimulatedMatch(leagueSlug, home, away)
                _predictorState.update {
                    it.copy(
                        teams = rows,
                        homeTeam = home,
                        awayTeam = away,
                        simulatedMatch = simulated,
                        isLoadingTeams = false
                    )
                }
                enrichPredictorRecentForm(leagueSlug, home, away)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Predictor league load failed", e)
                _predictorState.update {
                    it.copy(
                        isLoadingTeams = false,
                        errorMessage = "No se pudieron cargar los equipos de esta liga."
                    )
                }
            }
        }
    }

    fun selectPredictorHomeTeam(team: StandingRow) {
        val current = _predictorState.value
        val away = if (current.awayTeam?.teamId == team.teamId) {
            current.teams.firstOrNull { it.teamId != team.teamId }
        } else current.awayTeam
        val simulated = buildSimulatedMatch(current.selectedLeagueSlug, team, away)
        _predictorState.update {
            it.copy(
                homeTeam = team,
                awayTeam = away,
                simulatedMatch = simulated,
                aiState = AiAnalysisUiState.Idle
            )
        }
        enrichPredictorRecentForm(current.selectedLeagueSlug, team, away)
    }

    fun selectPredictorAwayTeam(team: StandingRow) {
        val current = _predictorState.value
        val home = if (current.homeTeam?.teamId == team.teamId) {
            current.teams.firstOrNull { it.teamId != team.teamId }
        } else current.homeTeam
        val simulated = buildSimulatedMatch(current.selectedLeagueSlug, home, team)
        _predictorState.update {
            it.copy(
                homeTeam = home,
                awayTeam = team,
                simulatedMatch = simulated,
                aiState = AiAnalysisUiState.Idle
            )
        }
        enrichPredictorRecentForm(current.selectedLeagueSlug, home, team)
    }

    fun swapPredictorTeams() {
        val current = _predictorState.value
        val newHome = current.awayTeam
        val newAway = current.homeTeam
        val simulated = buildSimulatedMatch(current.selectedLeagueSlug, newHome, newAway)
        _predictorState.update {
            it.copy(
                homeTeam = newHome,
                awayTeam = newAway,
                simulatedMatch = simulated,
                aiState = AiAnalysisUiState.Idle
            )
        }
        enrichPredictorRecentForm(current.selectedLeagueSlug, newHome, newAway)
    }

    private fun enrichPredictorRecentForm(
        leagueSlug: String,
        home: StandingRow?,
        away: StandingRow?
    ) {
        if (home == null || away == null) return
        val sport = SupportedLeagues.sportOf(leagueSlug)
        launchSafe {
            val homeForm = runCatching {
                if (sport == SportMode.AMERICAN_FOOTBALL) {
                    americanRepository.fetchTeamRecentForm(leagueSlug, home.teamId, home.shortName)
                } else {
                    repository.fetchTeamRecentForm(leagueSlug, home.teamId, home.shortName)
                }
            }.getOrNull()
            val awayForm = runCatching {
                if (sport == SportMode.AMERICAN_FOOTBALL) {
                    americanRepository.fetchTeamRecentForm(leagueSlug, away.teamId, away.shortName)
                } else {
                    repository.fetchTeamRecentForm(leagueSlug, away.teamId, away.shortName)
                }
            }.getOrNull()

            _predictorState.update { state ->
                val sim = state.simulatedMatch
                if (sim != null && sim.homeTeam.id == home.teamId && sim.awayTeam.id == away.teamId) {
                    state.copy(
                        simulatedMatch = sim.copy(
                            homeRecentForm = homeForm,
                            awayRecentForm = awayForm
                        )
                    )
                } else state
            }
        }
    }

    fun analyzeSimulatedMatchWithAi() {
        val match = _predictorState.value.simulatedMatch ?: return
        labAiJob?.cancel()
        labAiJob = launchSafe {
            _predictorState.update { it.copy(aiState = AiAnalysisUiState.Loading) }
            try {
                val analysis = aiRepository.analyzeMatch(match)
                _predictorState.update { it.copy(aiState = AiAnalysisUiState.Success(analysis)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Predictor Lab outer fallback local estadístico: ${e.message}")
                val localAnalysis = LocalStatisticalFallbackEngine.buildMatchAnalysis(match)
                _predictorState.update { it.copy(aiState = AiAnalysisUiState.Success(localAnalysis)) }
            }
        }
    }

    private fun formatAiError(e: Exception): String {
        return "${e.message} (${e.cause?.message ?: "sin detalle"})"
    }

    private fun buildSimulatedMatch(
        leagueSlug: String,
        home: StandingRow?,
        away: StandingRow?
    ): FootballMatch? {
        if (home == null || away == null) return null
        val sport = SupportedLeagues.sportOf(leagueSlug)
        val homeSummary = TeamSummary(
            id = home.teamId,
            name = home.teamName,
            shortName = home.shortName,
            abbreviation = home.shortName.take(3).uppercase(),
            logoUrl = home.logoUrl,
            colorHex = "00E676",
            recordSummary = "${home.wins}-${home.draws}-${home.losses}",
            form = home.form
        )
        val awaySummary = TeamSummary(
            id = away.teamId,
            name = away.teamName,
            shortName = away.shortName,
            abbreviation = away.shortName.take(3).uppercase(),
            logoUrl = away.logoUrl,
            colorHex = "00D4FF",
            recordSummary = "${away.wins}-${away.draws}-${away.losses}",
            form = away.form
        )
        val pred = if (sport == SportMode.AMERICAN_FOOTBALL) {
            AmericanFootballPredictionEngine.calculatePrediction(
                homeTeam = homeSummary,
                awayTeam = awaySummary,
                homeStanding = home,
                awayStanding = away,
                status = MatchStatus.PRE,
                elapsedMinutes = 0,
                liveStats = emptyList()
            )
        } else {
            PoissonPredictionEngine.calculatePrediction(
                homeTeam = homeSummary,
                awayTeam = awaySummary,
                homeStanding = home,
                awayStanding = away,
                status = MatchStatus.PRE,
                currentMinute = 0,
                liveStats = emptyList()
            )
        }
        return FootballMatch(
            id = "sim_${home.teamId}_${away.teamId}",
            leagueSlug = leagueSlug,
            leagueName = SupportedLeagues.bySlug(leagueSlug).name,
            dateIso = "",
            localTimeDisplay = "Simulación",
            localDateDisplay = "Comparativa",
            status = MatchStatus.PRE,
            statusDetail = "Simulación Estadística",
            clockDisplay = "0'",
            currentMinute = 0,
            venue = "Estadio de ${home.shortName}",
            homeTeam = homeSummary,
            awayTeam = awaySummary,
            prediction = pred,
            homeStanding = home,
            awayStanding = away,
            sport = sport
        )
    }

    private fun nowTimeString(): String = formatTimeString(System.currentTimeMillis())

    private fun formatTimeString(epochMs: Long): String {
        val fmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        return fmt.format(Date(epochMs))
    }
}
