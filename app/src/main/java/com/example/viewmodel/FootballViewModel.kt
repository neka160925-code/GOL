package com.example.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.MatchAiRepository
import com.example.data.AccuracySummaryStats
import com.example.data.AiMatchAnalysis
import com.example.data.AiPlayerProjection
import com.example.data.AlertPreferences
import com.example.data.AmericanFootballPredictionEngine
import com.example.data.AmericanFootballRepository
import com.example.data.BettingMarketOption
import com.example.data.DateFilterOption
import com.example.data.FavoriteTeamAiSummary
import com.example.data.FavoriteTeamCalendarData
import com.example.data.FeaturedPlayerSummary
import com.example.data.FootballMatch
import com.example.data.FootballRepository
import com.example.data.LeagueCategory
import com.example.data.LeagueTeamOption
import com.example.data.MatchChatMessage
import com.example.data.MatchPrediction
import com.example.data.MatchStatus
import com.example.data.ParlayLeg
import com.example.data.PoissonPredictionEngine
import com.example.data.SportMode
import com.example.data.WhatIfSimulationResult
import com.example.data.StandingRow
import com.example.data.SupportedLeagues
import com.example.data.TeamPlayersOverview
import com.example.data.TeamScheduledFixture
import com.example.data.TeamSummary
import com.example.data.probabilityFor
import com.example.data.local.FavoritesPreferencesRepository
import com.example.data.local.GolMetricsDatabase
import com.example.data.local.PredictionHistoryRepository
import com.example.data.local.PredictionRecordEntity
import com.example.notifications.LiveAlertMonitorService
import com.example.notifications.MatchAlertNotifier
import com.example.notifications.MatchReminderScheduler
import com.example.notifications.ReminderActionResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class MatchStatusFilter(val label: String) {
    ALL("Todos"),
    FAVORITES("Favoritos"),
    LIVE("En Vivo"),
    FINISHED("Resultados"),
    KNOCKOUT("Eliminación"),
    UPCOMING("Próximos")
}

sealed interface AiAnalysisUiState {
    data object Idle : AiAnalysisUiState
    data object Loading : AiAnalysisUiState
    data class Success(val analysis: AiMatchAnalysis) : AiAnalysisUiState
    data class Error(val message: String) : AiAnalysisUiState
}

sealed interface PlayerAiUiState {
    data object Idle : PlayerAiUiState
    data object Loading : PlayerAiUiState
    data class Success(val projection: AiPlayerProjection) : PlayerAiUiState
    data class Error(val message: String) : PlayerAiUiState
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

data class FavoritesCalendarUiState(
    val favoriteTeams: List<LeagueTeamOption> = emptyList(),
    val calendarsByTeamId: Map<String, FavoriteTeamCalendarData> = emptyMap(),
    val aiSummariesByTeamId: Map<String, TeamAiSummaryUiState> = emptyMap(),
    val clubSearchQuery: String = "",
    val clubSearchResults: List<LeagueTeamOption> = emptyList(),
    val isSearchingClubs: Boolean = false,
    val isRefreshingAll: Boolean = false
)

data class MatchesUiState(
    val selectedSport: SportMode = SportMode.SOCCER,
    val selectedLeagueCategory: LeagueCategory = LeagueCategory.ALL,
    val selectedLeagueSlug: String = "all",
    val selectedDateOption: DateFilterOption = DateFilterOption.TODAY,
    val selectedStatusFilter: MatchStatusFilter = MatchStatusFilter.ALL,
    val searchQuery: String = "",
    val matches: List<FootballMatch> = emptyList(),
    val upcomingSearchMatches: List<FootballMatch> = emptyList(),
    val searchMatchedTeams: List<LeagueTeamOption> = emptyList(),
    val isSearchingMatchesAndTeams: Boolean = false,
    val favoriteTeamIds: Set<String> = emptySet(),
    val favoriteLeagueSlugs: Set<String> = emptySet(),
    val scheduledAlertMatchIds: Set<String> = emptySet(),
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val lastUpdatedText: String = ""
) {
    private fun isFavoriteMatch(match: FootballMatch): Boolean =
        match.homeTeam.id in favoriteTeamIds ||
            match.awayTeam.id in favoriteTeamIds ||
            match.leagueSlug in favoriteLeagueSlugs

    val filteredMatches: List<FootballMatch>
        get() = matches.filter { match ->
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
                MatchStatusFilter.KNOCKOUT -> match.isKnockoutStage
                MatchStatusFilter.UPCOMING -> match.status == MatchStatus.PRE
                MatchStatusFilter.FINISHED -> match.status == MatchStatus.POST
            }
            val q = searchQuery.trim()
            val matchesQuery = q.isEmpty() ||
                match.homeTeam.name.contains(q, ignoreCase = true) ||
                match.awayTeam.name.contains(q, ignoreCase = true) ||
                match.leagueName.contains(q, ignoreCase = true) ||
                match.stageLabel.contains(q, ignoreCase = true)
            matchesCategory && matchesStatus && matchesQuery
        }.sortedWith { a, b ->
            val timeA = a.dateEpochMs
            val timeB = b.dateEpochMs
            val favCmp = isFavoriteMatch(b).compareTo(isFavoriteMatch(a))
            when (selectedDateOption) {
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

    val extraSearchUpcomingMatches: List<FootballMatch>
        get() {
            val q = searchQuery.trim()
            if (q.length < 2) return emptyList()
            val shownIds = filteredMatches.map { it.id }.toSet()
            return upcomingSearchMatches.filter { match ->
                match.id !in shownIds && (
                    match.homeTeam.name.contains(q, ignoreCase = true) ||
                        match.homeTeam.shortName.contains(q, ignoreCase = true) ||
                        match.awayTeam.name.contains(q, ignoreCase = true) ||
                        match.awayTeam.shortName.contains(q, ignoreCase = true) ||
                        match.leagueName.contains(q, ignoreCase = true) ||
                        match.stageLabel.contains(q, ignoreCase = true)
                    )
            }
        }

    val liveCount: Int get() = matches.count { it.status == MatchStatus.LIVE }
    val finishedCount: Int get() = matches.count { it.status == MatchStatus.POST }
    val knockoutCount: Int get() = matches.count { it.isKnockoutStage }
    val favoriteCount: Int get() = matches.count { isFavoriteMatch(it) }
}

data class AccuracyHistoryUiState(
    val records: List<PredictionRecordEntity> = emptyList(),
    val stats: AccuracySummaryStats = AccuracySummaryStats(),
    val isVerifying: Boolean = false
)

data class MatchDetailUiState(
    val match: FootballMatch? = null,
    val isLoading: Boolean = false,
    val isLiveRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val lastUpdatedText: String = "",
    val aiState: AiAnalysisUiState = AiAnalysisUiState.Idle,
    val playerAiStates: Map<String, PlayerAiUiState> = emptyMap(),
    val chatMessages: List<MatchChatMessage> = emptyList(),
    val isChatLoading: Boolean = false,
    val chatError: String? = null,
    val whatIfState: WhatIfUiState = WhatIfUiState.Idle,
    val activeWhatIfScenario: String = ""
)

data class LiveMatchesUiState(
    val selectedSport: SportMode = SportMode.SOCCER,
    val matches: List<FootballMatch> = emptyList(),
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val lastUpdatedText: String = ""
)

data class StandingsUiState(
    val selectedSport: SportMode = SportMode.SOCCER,
    val selectedLeagueCategory: LeagueCategory = LeagueCategory.ALL,
    val selectedLeagueSlug: String = "esp.1",
    val rows: List<StandingRow> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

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
    val aiState: AiAnalysisUiState = AiAnalysisUiState.Idle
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
    DEF_K("DEF / K");

    companion object {
        fun entriesForSport(sport: SportMode): List<PlayerPositionFilter> = when (sport) {
            SportMode.SOCCER -> listOf(ALL, FEATURED, DEL, MED, DEF, POR)
            SportMode.AMERICAN_FOOTBALL -> listOf(ALL, FEATURED, QB, RB, WR_TE, DEF_K)
        }
    }
}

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
    val errorMessage: String? = null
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
                    PlayerPositionFilter.DEF_K -> posUpper in setOf(
                        "DEF", "DL", "DE", "DT", "NT", "LB", "ILB", "OLB", "MLB",
                        "DB", "CB", "S", "SS", "FS", "K", "PK", "P", "LS"
                    )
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
    private val historyRepository = PredictionHistoryRepository(
        dao = GolMetricsDatabase.getInstance(application).predictionRecordDao(),
        footballRepository = repository,
        americanFootballRepository = americanRepository
    )
    private val alertNotifier = MatchAlertNotifier.getInstance(application)
    private val reminderScheduler = MatchReminderScheduler(application)

    companion object {
        private const val TAG = "FootballViewModel"
        private const val LIVE_DETAIL_POLL_MS = 15_000L
        private const val LIVE_LIST_POLL_MS = 10_000L
        private const val LIVE_CENTER_POLL_MS = 10_000L
        private const val INSTANT_ALERTS_POLL_MS = 6_000L
    }

    val alertPreferences: StateFlow<AlertPreferences> = favoritesRepository.preferencesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = AlertPreferences()
        )

    private val _selectedSport = MutableStateFlow(SportMode.SOCCER)
    val selectedSport: StateFlow<SportMode> = _selectedSport.asStateFlow()

    private val _accuracyState = MutableStateFlow(AccuracyHistoryUiState())
    val accuracyState: StateFlow<AccuracyHistoryUiState> = _accuracyState.asStateFlow()

    private val _matchesState = MutableStateFlow(MatchesUiState())
    val matchesState: StateFlow<MatchesUiState> = _matchesState.asStateFlow()

    private val _liveMatchesState = MutableStateFlow(LiveMatchesUiState())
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

    private var matchesLoadJob: Job? = null
    private var matchesSearchJob: Job? = null
    private var favoritesSearchJob: Job? = null
    private val favoriteCalendarJobs = mutableMapOf<String, Job>()
    private val favoriteAiJobs = mutableMapOf<String, Job>()
    private var standingsJob: Job? = null
    private var predictorJob: Job? = null

    private var listPollingJob: Job? = null
    private var liveCenterPollingJob: Job? = null
    private var detailPollingJob: Job? = null
    private var detailAiJob: Job? = null
    private var matchChatJob: Job? = null
    private var whatIfJob: Job? = null
    private val playerAiJobs = mutableMapOf<String, Job>()
    private var labAiJob: Job? = null
    private var playersJob: Job? = null
    private var instantAlertsJob: Job? = null
    @Volatile
    private var latestAlertPrefs: AlertPreferences = AlertPreferences()

    init {
        viewModelScope.launch {
            favoritesRepository.preferencesFlow.collect { prefs ->
                latestAlertPrefs = prefs
                _matchesState.update {
                    it.copy(
                        favoriteTeamIds = prefs.favoriteTeamIds,
                        favoriteLeagueSlugs = prefs.favoriteLeagueSlugs,
                        scheduledAlertMatchIds = prefs.scheduledAlertMatchIds
                    )
                }
                syncFavoriteTeamsCalendars(prefs.favoriteTeamsMeta)
                syncBackgroundAlertService(prefs)
            }
        }
        viewModelScope.launch {
            historyRepository.recordsFlow.collect { records ->
                val stats = historyRepository.computeStats(records)
                _accuracyState.update {
                    it.copy(records = records, stats = stats)
                }
            }
        }
        startInstantAlertsWatcher()
        loadMatches(showFullLoader = true)
        loadLiveMatches(showFullLoader = true)
        loadStandings("esp.1")
        loadPredictorLeague("esp.1")
        loadPlayersLeague("esp.1")
    }

    fun selectSport(sport: SportMode) {
        if (_selectedSport.value == sport) return
        _selectedSport.value = sport
        val defaultAllSlug = SupportedLeagues.allChipFor(sport).slug
        val defaultLeagueSlug = if (sport == SportMode.AMERICAN_FOOTBALL) "nfl" else "esp.1"

        _matchesState.update {
            it.copy(
                selectedSport = sport,
                selectedLeagueCategory = LeagueCategory.ALL,
                selectedLeagueSlug = defaultAllSlug,
                selectedStatusFilter = MatchStatusFilter.ALL,
                searchQuery = "",
                matches = emptyList(),
                isLoading = true,
                errorMessage = null
            )
        }
        _liveMatchesState.update {
            it.copy(
                selectedSport = sport,
                matches = emptyList(),
                isLoading = true,
                errorMessage = null
            )
        }
        _standingsState.update {
            it.copy(
                selectedSport = sport,
                selectedLeagueCategory = LeagueCategory.ALL,
                selectedLeagueSlug = defaultLeagueSlug,
                rows = emptyList(),
                isLoading = true,
                errorMessage = null
            )
        }
        _predictorState.update {
            it.copy(
                selectedSport = sport,
                selectedLeagueCategory = LeagueCategory.ALL,
                selectedLeagueSlug = defaultLeagueSlug,
                teams = emptyList(),
                homeTeam = null,
                awayTeam = null,
                simulatedMatch = null,
                aiState = AiAnalysisUiState.Idle,
                isLoadingTeams = true,
                errorMessage = null
            )
        }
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
                isLoadingTeams = true,
                isLoadingPlayers = true,
                errorMessage = null
            )
        }
        _parlayCandidatePool.value = emptyList()

        loadMatches(showFullLoader = true)
        loadLiveMatches(showFullLoader = true)
        loadStandings(defaultLeagueSlug)
        loadPredictorLeague(defaultLeagueSlug)
        loadPlayersLeague(defaultLeagueSlug)
        ensureParlayCandidatesLoaded(forceRefresh = true)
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
            loadMatches(showFullLoader = true)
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
        _matchesState.update { it.copy(selectedLeagueSlug = slug) }
        loadMatches(showFullLoader = true)
    }

    fun selectDateOption(option: DateFilterOption) {
        if (_matchesState.value.selectedDateOption == option) return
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
            state.copy(
                selectedDateOption = option,
                selectedStatusFilter = adjustedStatus
            )
        }
        loadMatches(showFullLoader = true)
    }

    fun selectStatusFilter(filter: MatchStatusFilter) {
        val current = _matchesState.value
        val shouldLoadPastWeek = filter == MatchStatusFilter.FINISHED &&
            (current.selectedDateOption == DateFilterOption.TOMORROW ||
                current.selectedDateOption == DateFilterOption.NEXT_DAYS ||
                (current.selectedDateOption == DateFilterOption.TODAY && current.finishedCount == 0))
        val shouldLoadNextDays = filter == MatchStatusFilter.UPCOMING &&
            (current.selectedDateOption == DateFilterOption.PAST_WEEK ||
                current.selectedDateOption == DateFilterOption.YESTERDAY)

        when {
            shouldLoadPastWeek -> {
                _matchesState.update {
                    it.copy(
                        selectedStatusFilter = filter,
                        selectedDateOption = DateFilterOption.PAST_WEEK
                    )
                }
                loadMatches(showFullLoader = true)
            }
            shouldLoadNextDays -> {
                _matchesState.update {
                    it.copy(
                        selectedStatusFilter = filter,
                        selectedDateOption = DateFilterOption.NEXT_DAYS
                    )
                }
                loadMatches(showFullLoader = true)
            }
            else -> {
                _matchesState.update { it.copy(selectedStatusFilter = filter) }
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _matchesState.update { it.copy(searchQuery = query) }
        matchesSearchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            _matchesState.update {
                it.copy(
                    searchMatchedTeams = emptyList(),
                    isSearchingMatchesAndTeams = false
                )
            }
            return
        }
        if (_selectedSport.value != SportMode.SOCCER) return
        matchesSearchJob = viewModelScope.launch {
            _matchesState.update { it.copy(isSearchingMatchesAndTeams = true) }
            delay(280)
            try {
                val loadedPool = (_matchesState.value.matches + _liveMatchesState.value.matches).distinctBy { it.id }
                val teams = repository.searchTeamsWorldwide(trimmed, loadedPool)
                val upcomingPool = repository.fetchUpcomingPool14Days()
                _matchesState.update {
                    it.copy(
                        searchMatchedTeams = teams,
                        upcomingSearchMatches = upcomingPool,
                        isSearchingMatchesAndTeams = false
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Search expansion skipped: ${e.message}")
                _matchesState.update { it.copy(isSearchingMatchesAndTeams = false) }
            }
        }
    }

    private fun syncFavoriteTeamsCalendars(favoriteTeams: List<LeagueTeamOption>) {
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
        favoriteTeams.forEach { team ->
            val existing = _favoritesCalendarState.value.calendarsByTeamId[team.teamId]
            if (existing == null) {
                loadFavoriteTeamCalendar(team)
            }
        }
    }

    fun loadFavoriteTeamCalendar(team: LeagueTeamOption, forceRefresh: Boolean = false) {
        if (team.teamId.isBlank()) return
        favoriteCalendarJobs[team.teamId]?.cancel()
        favoriteCalendarJobs[team.teamId] = viewModelScope.launch {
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
        viewModelScope.launch {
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
        favoritesSearchJob = viewModelScope.launch {
            _favoritesCalendarState.update { it.copy(isSearchingClubs = true) }
            delay(280)
            try {
                val pool = (_matchesState.value.matches + _liveMatchesState.value.matches + _matchesState.value.upcomingSearchMatches)
                    .distinctBy { it.id }
                val results = repository.searchTeamsWorldwide(trimmed, pool)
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
        favoriteAiJobs[teamId] = viewModelScope.launch {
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
        loadMatches(showFullLoader = _matchesState.value.matches.isEmpty())
    }

    fun refreshLiveMatches() {
        loadLiveMatches(showFullLoader = _liveMatchesState.value.matches.isEmpty())
    }

    private fun loadLiveMatches(showFullLoader: Boolean) {
        liveCenterPollingJob?.cancel()
        val targetSport = _selectedSport.value
        liveCenterPollingJob = viewModelScope.launch {
            _liveMatchesState.update {
                it.copy(
                    selectedSport = targetSport,
                    isLoading = showFullLoader,
                    isRefreshing = !showFullLoader,
                    errorMessage = null
                )
            }
            try {
                val liveList = if (targetSport == SportMode.AMERICAN_FOOTBALL) {
                    americanRepository.fetchLiveMatchesAllLeagues()
                } else {
                    repository.fetchLiveMatchesAllLeagues()
                }
                if (_selectedSport.value == targetSport) {
                    alertNotifier.evaluateLiveAlerts(liveList, alertPreferences.value)
                    _liveMatchesState.update {
                        it.copy(
                            matches = liveList,
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = null,
                            lastUpdatedText = nowTimeString()
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Error loading live matches", e)
                if (_selectedSport.value == targetSport) {
                    _liveMatchesState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = "No pudimos actualizar los partidos en vivo."
                        )
                    }
                }
            }

            // Keep refreshing live center automatically every 10s
            while (isActive && _selectedSport.value == targetSport) {
                delay(LIVE_CENTER_POLL_MS)
                try {
                    _liveMatchesState.update { it.copy(isRefreshing = true) }
                    val liveList = if (targetSport == SportMode.AMERICAN_FOOTBALL) {
                        americanRepository.fetchLiveMatchesAllLeagues()
                    } else {
                        repository.fetchLiveMatchesAllLeagues()
                    }
                    if (_selectedSport.value == targetSport) {
                        alertNotifier.evaluateLiveAlerts(liveList, alertPreferences.value)
                        _liveMatchesState.update {
                            it.copy(
                                matches = liveList,
                                isRefreshing = false,
                                errorMessage = null,
                                lastUpdatedText = nowTimeString()
                            )
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Live center poll skipped: ${e.message}")
                    _liveMatchesState.update { it.copy(isRefreshing = false) }
                }
            }
        }
    }

    private fun loadMatches(showFullLoader: Boolean) {
        listPollingJob?.cancel()
        matchesLoadJob?.cancel()
        val targetSport = _selectedSport.value
        matchesLoadJob = viewModelScope.launch {
            _matchesState.update {
                it.copy(
                    selectedSport = targetSport,
                    isLoading = showFullLoader,
                    isRefreshing = !showFullLoader,
                    errorMessage = null
                )
            }
            try {
                val league = _matchesState.value.selectedLeagueSlug
                val dateOpt = _matchesState.value.selectedDateOption
                val fetched = if (targetSport == SportMode.AMERICAN_FOOTBALL) {
                    americanRepository.fetchMatches(league, dateOpt)
                } else {
                    repository.fetchMatches(league, dateOpt)
                }
                if (_selectedSport.value != targetSport) return@launch
                alertNotifier.evaluateLiveAlerts(fetched, alertPreferences.value)
                runCatching { historyRepository.evaluateAgainstLoadedMatches(fetched) }
                _matchesState.update {
                    it.copy(
                        matches = fetched,
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = null,
                        lastUpdatedText = nowTimeString()
                    )
                }
                startListPollingIfNeeded()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Error loading matches", e)
                if (_selectedSport.value == targetSport) {
                    _matchesState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = "No pudimos cargar los partidos. Verifica tu conexión."
                        )
                    }
                }
            }
        }
    }

    private fun startListPollingIfNeeded() {
        listPollingJob?.cancel()
        val hasLiveOrToday = _matchesState.value.selectedDateOption == DateFilterOption.TODAY
        if (!hasLiveOrToday) return
        val targetSport = _selectedSport.value

        listPollingJob = viewModelScope.launch {
            while (isActive && _selectedSport.value == targetSport) {
                delay(LIVE_LIST_POLL_MS)
                try {
                    val league = _matchesState.value.selectedLeagueSlug
                    val dateOpt = _matchesState.value.selectedDateOption
                    val fetched = if (targetSport == SportMode.AMERICAN_FOOTBALL) {
                        americanRepository.fetchMatches(league, dateOpt)
                    } else {
                        repository.fetchMatches(league, dateOpt)
                    }
                    if (fetched.isNotEmpty() && _selectedSport.value == targetSport) {
                        alertNotifier.evaluateLiveAlerts(fetched, alertPreferences.value)
                        runCatching { historyRepository.evaluateAgainstLoadedMatches(fetched) }
                        _matchesState.update {
                            it.copy(
                                matches = fetched,
                                lastUpdatedText = nowTimeString()
                            )
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Background list poll failed: ${e.message}")
                }
            }
        }
    }

    fun openMatchDetail(match: FootballMatch) {
        detailPollingJob?.cancel()
        detailAiJob?.cancel()
        matchChatJob?.cancel()
        whatIfJob?.cancel()
        playerAiJobs.values.forEach { it.cancel() }
        playerAiJobs.clear()
        _detailState.value = MatchDetailUiState(
            match = match,
            isLoading = true,
            lastUpdatedText = nowTimeString(),
            aiState = AiAnalysisUiState.Idle,
            playerAiStates = emptyMap(),
            chatMessages = emptyList(),
            isChatLoading = false,
            chatError = null,
            whatIfState = WhatIfUiState.Idle,
            activeWhatIfScenario = ""
        )
        fetchAndPollMatchDetail(match.leagueSlug, match.id)
    }

    fun refreshMatchDetailNow() {
        val current = _detailState.value.match ?: return
        val isAmerican = current.sport == SportMode.AMERICAN_FOOTBALL ||
            SupportedLeagues.sportOf(current.leagueSlug) == SportMode.AMERICAN_FOOTBALL
        viewModelScope.launch {
            _detailState.update { it.copy(isLiveRefreshing = true) }
            try {
                val updated = if (isAmerican) {
                    americanRepository.fetchMatchDetail(current.leagueSlug, current.id)
                } else {
                    repository.fetchMatchDetail(current.leagueSlug, current.id)
                }
                if (updated != null) {
                    alertNotifier.evaluateLiveAlerts(listOf(updated), alertPreferences.value)
                    runCatching { historyRepository.evaluateAgainstLoadedMatches(listOf(updated)) }
                    _detailState.update {
                        it.copy(
                            match = updated,
                            isLiveRefreshing = false,
                            errorMessage = null,
                            lastUpdatedText = nowTimeString()
                        )
                    }
                } else {
                    _detailState.update { it.copy(isLiveRefreshing = false) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Manual detail refresh error", e)
                _detailState.update { it.copy(isLiveRefreshing = false) }
            }
        }
    }

    fun stopMatchDetailPolling() {
        detailPollingJob?.cancel()
        detailPollingJob = null
    }

    private fun fetchAndPollMatchDetail(leagueSlug: String, matchId: String) {
        val isAmerican = SupportedLeagues.sportOf(leagueSlug) == SportMode.AMERICAN_FOOTBALL
        detailPollingJob = viewModelScope.launch {
            try {
                val detail = if (isAmerican) {
                    americanRepository.fetchMatchDetail(leagueSlug, matchId)
                } else {
                    repository.fetchMatchDetail(leagueSlug, matchId)
                }
                if (detail != null) {
                    alertNotifier.evaluateLiveAlerts(listOf(detail), alertPreferences.value)
                    runCatching { historyRepository.evaluateAgainstLoadedMatches(listOf(detail)) }
                }
                _detailState.update { state ->
                    state.copy(
                        match = detail ?: state.match,
                        isLoading = false,
                        lastUpdatedText = nowTimeString()
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Error fetching initial match detail", e)
                _detailState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = if (it.match == null) "Error al cargar estadísticas del partido." else null
                    )
                }
            }

            // Continuous live polling every 15 seconds while the match is LIVE (or PRE near kickoff)
            while (isActive) {
                val status = _detailState.value.match?.status
                if (status == MatchStatus.POST) break
                delay(LIVE_DETAIL_POLL_MS)
                _detailState.update { it.copy(isLiveRefreshing = true) }
                try {
                    val refreshed = if (isAmerican) {
                        americanRepository.fetchMatchDetail(leagueSlug, matchId)
                    } else {
                        repository.fetchMatchDetail(leagueSlug, matchId)
                    }
                    if (refreshed != null) {
                        alertNotifier.evaluateLiveAlerts(listOf(refreshed), alertPreferences.value)
                        runCatching { historyRepository.evaluateAgainstLoadedMatches(listOf(refreshed)) }
                        _detailState.update {
                            it.copy(
                                match = refreshed,
                                isLiveRefreshing = false,
                                lastUpdatedText = nowTimeString()
                            )
                        }
                    } else {
                        _detailState.update { it.copy(isLiveRefreshing = false) }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Live detail poll skipped: ${e.message}")
                    _detailState.update { it.copy(isLiveRefreshing = false) }
                }
            }
        }
    }

    fun analyzeCurrentMatchWithAi() {
        val initialMatch = _detailState.value.match ?: return
        detailAiJob?.cancel()
        detailAiJob = viewModelScope.launch {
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
                _detailState.update { it.copy(aiState = AiAnalysisUiState.Success(result)) }
                // Log both Gemini AI and Poisson forecast head-to-head in Accuracy History
                runCatching {
                    historyRepository.savePoissonPrediction(richMatch)
                    historyRepository.saveAiPrediction(richMatch, result)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini AI analysis timed out", e)
                _detailState.update {
                    it.copy(
                        aiState = AiAnalysisUiState.Error(
                            "El análisis tardó demasiado en responder. Toca 'Reintentar análisis'."
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini AI analysis failed", e)
                _detailState.update {
                    it.copy(aiState = AiAnalysisUiState.Error(formatAiError(e)))
                }
            }
        }
    }

    fun analyzePlayerWithAi(player: FeaturedPlayerSummary) {
        val match = _detailState.value.match ?: return
        val key = "${player.teamId}_${player.id}"
        playerAiJobs[key]?.cancel()
        playerAiJobs[key] = viewModelScope.launch {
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

        matchChatJob = viewModelScope.launch {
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
        whatIfJob = viewModelScope.launch {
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
        viewModelScope.launch {
            runCatching { historyRepository.savePoissonPrediction(match) }
        }
    }

    fun toggleFavoriteTeam(team: LeagueTeamOption) {
        viewModelScope.launch {
            favoritesRepository.toggleFavoriteTeam(team)
        }
    }

    fun toggleFavoriteLeague(leagueSlug: String) {
        viewModelScope.launch {
            favoritesRepository.toggleFavoriteLeague(leagueSlug)
        }
    }

    fun toggleMatchPreAlert(match: FootballMatch): ReminderActionResult {
        val alreadyScheduled = match.id in latestAlertPrefs.scheduledAlertMatchIds
        return if (alreadyScheduled) {
            val res = reminderScheduler.cancel(match.id)
            viewModelScope.launch {
                favoritesRepository.setMatchReminderScheduled(match.id, scheduled = false)
            }
            res
        } else {
            val res = reminderScheduler.schedule15MinBefore(match)
            if (res.scheduled) {
                viewModelScope.launch {
                    favoritesRepository.setMatchReminderScheduled(match.id, scheduled = true)
                }
            }
            res
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            favoritesRepository.setNotificationsEnabled(enabled)
        }
    }

    fun setNotifyKickoff(enabled: Boolean) {
        viewModelScope.launch {
            favoritesRepository.setNotifyKickoff(enabled)
        }
    }

    fun setNotifyGoals(enabled: Boolean) {
        viewModelScope.launch {
            favoritesRepository.setNotifyGoals(enabled)
        }
    }

    fun setNotifyRedCards(enabled: Boolean) {
        viewModelScope.launch {
            favoritesRepository.setNotifyRedCards(enabled)
        }
    }

    fun setNotifyLivePressure(enabled: Boolean) {
        viewModelScope.launch {
            favoritesRepository.setNotifyLivePressure(enabled)
        }
    }

    fun setPressureScopeAllLive(enabled: Boolean) {
        viewModelScope.launch {
            favoritesRepository.setPressureScopeAllLive(enabled)
        }
    }

    fun setBackgroundInstantAlerts(enabled: Boolean) {
        viewModelScope.launch {
            favoritesRepository.setBackgroundInstantAlerts(enabled)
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

        viewModelScope.launch {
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

    fun syncBackgroundAlertService(prefs: AlertPreferences = latestAlertPrefs) {
        val ctx = getApplication<Application>()
        val hasTargets = prefs.favoriteTeamIds.isNotEmpty() ||
            prefs.favoriteLeagueSlugs.isNotEmpty() ||
            (prefs.notifyLivePressure && prefs.pressureScopeAllLive)
        if (prefs.notificationsEnabled &&
            prefs.backgroundInstantAlerts &&
            hasTargets &&
            alertNotifier.hasNotificationPermission()
        ) {
            LiveAlertMonitorService.startIfEligible(ctx)
        } else {
            LiveAlertMonitorService.stop(ctx)
        }
    }

    private fun startInstantAlertsWatcher() {
        instantAlertsJob?.cancel()
        instantAlertsJob = viewModelScope.launch {
            while (isActive) {
                val prefs = latestAlertPrefs
                val hasTargets = prefs.favoriteTeamIds.isNotEmpty() ||
                    prefs.favoriteLeagueSlugs.isNotEmpty() ||
                    (prefs.notifyLivePressure && prefs.pressureScopeAllLive)
                if (prefs.notificationsEnabled && hasTargets) {
                    try {
                        val hasAmericanFav = prefs.favoriteLeagueSlugs.any { it in SupportedLeagues.AMERICAN_SLUGS }
                        val watchedSoccer = if (prefs.notifyLivePressure && prefs.pressureScopeAllLive) {
                            val favs = repository.fetchWatchedScoreboardsToday(prefs.favoriteLeagueSlugs)
                            val live = repository.fetchLiveMatchesAllLeagues()
                            (favs + live).distinctBy { it.id }
                        } else {
                            repository.fetchWatchedScoreboardsToday(prefs.favoriteLeagueSlugs)
                        }
                        val watchedAmerican = when {
                            prefs.notifyLivePressure && prefs.pressureScopeAllLive -> {
                                val favs = americanRepository.fetchWatchedScoreboardsToday(prefs.favoriteLeagueSlugs)
                                val live = americanRepository.fetchLiveMatchesAllLeagues()
                                (favs + live).distinctBy { it.id }
                            }
                            hasAmericanFav || _selectedSport.value == SportMode.AMERICAN_FOOTBALL || prefs.favoriteTeamIds.isNotEmpty() -> {
                                americanRepository.fetchWatchedScoreboardsToday(prefs.favoriteLeagueSlugs)
                            }
                            else -> emptyList()
                        }
                        alertNotifier.evaluateLiveAlerts((watchedSoccer + watchedAmerican).distinctBy { it.id }, prefs)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Instant alert poll skipped: ${e.message}")
                    }
                }
                delay(INSTANT_ALERTS_POLL_MS)
            }
        }
    }

    fun sendTestNotification() {
        alertNotifier.sendTestAlert()
    }

    fun verifyPendingPredictionsNow() {
        viewModelScope.launch {
            _accuracyState.update { it.copy(isVerifying = true) }
            try {
                historyRepository.evaluateAgainstLoadedMatches(_matchesState.value.matches)
                historyRepository.evaluateAllPendingFromNetwork()
            } finally {
                _accuracyState.update { it.copy(isVerifying = false) }
            }
        }
    }

    fun deletePredictionRecord(id: String) {
        viewModelScope.launch {
            historyRepository.deleteRecord(id)
        }
    }

    fun clearPredictionHistory() {
        viewModelScope.launch {
            historyRepository.clearAll()
        }
    }

    fun loadStandings(leagueSlug: String, forceRefresh: Boolean = false) {
        standingsJob?.cancel()
        val sport = SupportedLeagues.sportOf(leagueSlug)
        standingsJob = viewModelScope.launch {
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
                _standingsState.update {
                    it.copy(rows = rows, isLoading = false, errorMessage = null)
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
        val sport = SupportedLeagues.sportOf(leagueSlug)
        playersJob = viewModelScope.launch {
            _playersState.update {
                it.copy(
                    selectedSport = sport,
                    selectedLeagueSlug = leagueSlug,
                    isLoadingTeams = true,
                    isLoadingPlayers = true,
                    errorMessage = null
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
        val leagueSlug = _playersState.value.selectedLeagueSlug
        val sport = SupportedLeagues.sportOf(leagueSlug)
        playersJob = viewModelScope.launch {
            _playersState.update {
                it.copy(
                    selectedTeam = team,
                    isLoadingPlayers = true,
                    errorMessage = null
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

    fun loadPredictorLeague(leagueSlug: String) {
        predictorJob?.cancel()
        val sport = SupportedLeagues.sportOf(leagueSlug)
        predictorJob = viewModelScope.launch {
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
        viewModelScope.launch {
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
        labAiJob = viewModelScope.launch {
            _predictorState.update { it.copy(aiState = AiAnalysisUiState.Loading) }
            try {
                val analysis = aiRepository.analyzeMatch(match)
                _predictorState.update { it.copy(aiState = AiAnalysisUiState.Success(analysis)) }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Predictor Lab Gemini AI timed out", e)
                _predictorState.update {
                    it.copy(
                        aiState = AiAnalysisUiState.Error(
                            "La consulta de IA tardó demasiado. Toca 'Reintentar análisis'."
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Predictor Lab Gemini AI failed", e)
                _predictorState.update {
                    it.copy(aiState = AiAnalysisUiState.Error(formatAiError(e)))
                }
            }
        }
    }

    private fun formatAiError(e: Exception): String {
        val raw = e.localizedMessage.orEmpty()
        val lower = raw.lowercase()
        return when {
            "app check" in lower || "403" in lower ->
                "Error de verificación App Check (403): $raw. Si instalaste la app en tu teléfono, usa el APK Release generado desde el menú Settings de AI Studio."
            "network" in lower || "unable to resolve host" in lower || "timeout" in lower ->
                "Sin conexión estable para consultar la IA ($raw). Verifica tu internet e intenta de nuevo."
            raw.isNotBlank() -> raw
            else -> "No se pudo completar el análisis con IA."
        }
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

    private fun nowTimeString(): String {
        val fmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        return fmt.format(Date())
    }
}
