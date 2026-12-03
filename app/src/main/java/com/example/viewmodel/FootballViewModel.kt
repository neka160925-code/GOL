package com.example.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.MatchAiRepository
import com.example.data.AccuracySummaryStats
import com.example.data.AiMatchAnalysis
import com.example.data.AlertPreferences
import com.example.data.BettingMarketOption
import com.example.data.DateFilterOption
import com.example.data.FeaturedPlayerSummary
import com.example.data.FootballMatch
import com.example.data.FootballRepository
import com.example.data.LeagueCategory
import com.example.data.LeagueTeamOption
import com.example.data.MatchStatus
import com.example.data.ParlayLeg
import com.example.data.PoissonPredictionEngine
import com.example.data.StandingRow
import com.example.data.SupportedLeagues
import com.example.data.TeamPlayersOverview
import com.example.data.TeamSummary
import com.example.data.probabilityFor
import com.example.data.local.FavoritesPreferencesRepository
import com.example.data.local.GolMetricsDatabase
import com.example.data.local.PredictionHistoryRepository
import com.example.data.local.PredictionRecordEntity
import com.example.notifications.LiveAlertMonitorService
import com.example.notifications.MatchAlertNotifier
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

data class MatchesUiState(
    val selectedLeagueCategory: LeagueCategory = LeagueCategory.ALL,
    val selectedLeagueSlug: String = "all",
    val selectedDateOption: DateFilterOption = DateFilterOption.TODAY,
    val selectedStatusFilter: MatchStatusFilter = MatchStatusFilter.ALL,
    val searchQuery: String = "",
    val matches: List<FootballMatch> = emptyList(),
    val favoriteTeamIds: Set<String> = emptySet(),
    val favoriteLeagueSlugs: Set<String> = emptySet(),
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
            val matchesCategory = if (selectedLeagueSlug == "all" && selectedLeagueCategory != LeagueCategory.ALL) {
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
    val aiState: AiAnalysisUiState = AiAnalysisUiState.Idle
)

data class LiveMatchesUiState(
    val matches: List<FootballMatch> = emptyList(),
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val lastUpdatedText: String = ""
)

data class StandingsUiState(
    val selectedLeagueCategory: LeagueCategory = LeagueCategory.ALL,
    val selectedLeagueSlug: String = "esp.1",
    val rows: List<StandingRow> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

data class PredictorLabUiState(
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
    POR("Porteros")
}

data class PlayersUiState(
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
                val matchesPos = when (positionFilter) {
                    PlayerPositionFilter.ALL, PlayerPositionFilter.FEATURED -> true
                    PlayerPositionFilter.DEL -> player.position == "DEL"
                    PlayerPositionFilter.MED -> player.position == "MED"
                    PlayerPositionFilter.DEF -> player.position == "DEF"
                    PlayerPositionFilter.POR -> player.position == "POR"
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
    private val aiRepository: MatchAiRepository = MatchAiRepository()
    private val favoritesRepository = FavoritesPreferencesRepository(application)
    private val historyRepository = PredictionHistoryRepository(
        dao = GolMetricsDatabase.getInstance(application).predictionRecordDao(),
        footballRepository = repository
    )
    private val alertNotifier = MatchAlertNotifier.getInstance(application)

    companion object {
        private const val TAG = "FootballViewModel"
        private const val LIVE_DETAIL_POLL_MS = 10_000L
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

    private var listPollingJob: Job? = null
    private var liveCenterPollingJob: Job? = null
    private var detailPollingJob: Job? = null
    private var detailAiJob: Job? = null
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
                        favoriteLeagueSlugs = prefs.favoriteLeagueSlugs
                    )
                }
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

    fun selectMatchesLeagueCategory(category: LeagueCategory) {
        val current = _matchesState.value
        if (current.selectedLeagueCategory == category) return
        val slugStillMatches = current.selectedLeagueSlug == "all" ||
            category == LeagueCategory.ALL ||
            SupportedLeagues.categoryOf(current.selectedLeagueSlug) == category
        val nextSlug = if (slugStillMatches) current.selectedLeagueSlug else "all"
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
        _standingsState.update { it.copy(selectedLeagueCategory = category) }
        val currentSlug = _standingsState.value.selectedLeagueSlug
        if (category != LeagueCategory.ALL && SupportedLeagues.categoryOf(currentSlug) != category) {
            SupportedLeagues.byCategory(category).firstOrNull()?.let { first ->
                loadStandings(first.slug)
            }
        }
    }

    fun selectPlayersLeagueCategory(category: LeagueCategory) {
        _playersState.update { it.copy(selectedLeagueCategory = category) }
        val currentSlug = _playersState.value.selectedLeagueSlug
        if (category != LeagueCategory.ALL && SupportedLeagues.categoryOf(currentSlug) != category) {
            SupportedLeagues.byCategory(category).firstOrNull()?.let { first ->
                loadPlayersLeague(first.slug)
            }
        }
    }

    fun selectPredictorLeagueCategory(category: LeagueCategory) {
        _predictorState.update { it.copy(selectedLeagueCategory = category) }
        val currentSlug = _predictorState.value.selectedLeagueSlug
        if (category != LeagueCategory.ALL && SupportedLeagues.categoryOf(currentSlug) != category) {
            SupportedLeagues.byCategory(category).firstOrNull()?.let { first ->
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
    }

    fun refreshMatches() {
        loadMatches(showFullLoader = _matchesState.value.matches.isEmpty())
    }

    fun refreshLiveMatches() {
        loadLiveMatches(showFullLoader = _liveMatchesState.value.matches.isEmpty())
    }

    private fun loadLiveMatches(showFullLoader: Boolean) {
        liveCenterPollingJob?.cancel()
        liveCenterPollingJob = viewModelScope.launch {
            _liveMatchesState.update {
                it.copy(
                    isLoading = showFullLoader,
                    isRefreshing = !showFullLoader,
                    errorMessage = null
                )
            }
            try {
                val liveList = repository.fetchLiveMatchesAllLeagues()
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
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Error loading live matches", e)
                _liveMatchesState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = "No pudimos actualizar los partidos en vivo."
                    )
                }
            }

            // Keep refreshing live center automatically every 15s
            while (isActive) {
                delay(LIVE_CENTER_POLL_MS)
                try {
                    _liveMatchesState.update { it.copy(isRefreshing = true) }
                    val liveList = repository.fetchLiveMatchesAllLeagues()
                    alertNotifier.evaluateLiveAlerts(liveList, alertPreferences.value)
                    _liveMatchesState.update {
                        it.copy(
                            matches = liveList,
                            isRefreshing = false,
                            errorMessage = null,
                            lastUpdatedText = nowTimeString()
                        )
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
        viewModelScope.launch {
            _matchesState.update {
                it.copy(
                    isLoading = showFullLoader,
                    isRefreshing = !showFullLoader,
                    errorMessage = null
                )
            }
            try {
                val league = _matchesState.value.selectedLeagueSlug
                val dateOpt = _matchesState.value.selectedDateOption
                val fetched = repository.fetchMatches(league, dateOpt)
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

    private fun startListPollingIfNeeded() {
        listPollingJob?.cancel()
        val hasLiveOrToday = _matchesState.value.selectedDateOption == DateFilterOption.TODAY
        if (!hasLiveOrToday) return

        listPollingJob = viewModelScope.launch {
            while (isActive) {
                delay(LIVE_LIST_POLL_MS)
                try {
                    val league = _matchesState.value.selectedLeagueSlug
                    val dateOpt = _matchesState.value.selectedDateOption
                    val fetched = repository.fetchMatches(league, dateOpt)
                    if (fetched.isNotEmpty()) {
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
        _detailState.value = MatchDetailUiState(
            match = match,
            isLoading = true,
            lastUpdatedText = nowTimeString(),
            aiState = AiAnalysisUiState.Idle
        )
        fetchAndPollMatchDetail(match.leagueSlug, match.id)
    }

    fun refreshMatchDetailNow() {
        val current = _detailState.value.match ?: return
        viewModelScope.launch {
            _detailState.update { it.copy(isLiveRefreshing = true) }
            try {
                val updated = repository.fetchMatchDetail(current.leagueSlug, current.id)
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
        detailPollingJob = viewModelScope.launch {
            try {
                val detail = repository.fetchMatchDetail(leagueSlug, matchId)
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
                    val refreshed = repository.fetchMatchDetail(leagueSlug, matchId)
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
        val match = _detailState.value.match ?: return
        detailAiJob?.cancel()
        detailAiJob = viewModelScope.launch {
            _detailState.update { it.copy(aiState = AiAnalysisUiState.Loading) }
            try {
                val result = aiRepository.analyzeMatch(match)
                _detailState.update { it.copy(aiState = AiAnalysisUiState.Success(result)) }
                // Log both Gemini AI and Poisson forecast head-to-head in Accuracy History
                runCatching {
                    historyRepository.savePoissonPrediction(match)
                    historyRepository.saveAiPrediction(match, result)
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
        val currentEligible = (_liveMatchesState.value.matches +
            _matchesState.value.matches +
            _parlayCandidatePool.value)
            .distinctBy { it.id }
            .count { it.status == MatchStatus.PRE || (it.status == MatchStatus.LIVE && it.currentMinute < 72) }
        if (!forceRefresh && (currentEligible >= 6 || _isLoadingParlayCandidates.value)) return

        viewModelScope.launch {
            _isLoadingParlayCandidates.value = true
            try {
                val upcoming = repository.fetchMatches("all", DateFilterOption.NEXT_DAYS)
                _parlayCandidatePool.value = upcoming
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
                        val watched = if (prefs.notifyLivePressure && prefs.pressureScopeAllLive) {
                            val favs = repository.fetchWatchedScoreboardsToday(prefs.favoriteLeagueSlugs)
                            val live = repository.fetchLiveMatchesAllLeagues()
                            (favs + live).distinctBy { it.id }
                        } else {
                            repository.fetchWatchedScoreboardsToday(prefs.favoriteLeagueSlugs)
                        }
                        alertNotifier.evaluateLiveAlerts(watched, prefs)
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
        viewModelScope.launch {
            _standingsState.update {
                it.copy(selectedLeagueSlug = leagueSlug, isLoading = true, errorMessage = null)
            }
            try {
                val rows = repository.fetchStandings(leagueSlug, forceRefresh)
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
        playersJob = viewModelScope.launch {
            _playersState.update {
                it.copy(
                    selectedLeagueSlug = leagueSlug,
                    isLoadingTeams = true,
                    isLoadingPlayers = true,
                    errorMessage = null
                )
            }
            try {
                val teams = repository.fetchLeagueTeams(leagueSlug)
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
                    val overview = repository.fetchTeamPlayersOverview(leagueSlug, firstTeam, forceRefresh)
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
        playersJob = viewModelScope.launch {
            _playersState.update {
                it.copy(
                    selectedTeam = team,
                    isLoadingPlayers = true,
                    errorMessage = null
                )
            }
            try {
                val overview = repository.fetchTeamPlayersOverview(leagueSlug, team, forceRefresh)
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
        viewModelScope.launch {
            _predictorState.update {
                it.copy(
                    selectedLeagueSlug = leagueSlug,
                    isLoadingTeams = true,
                    errorMessage = null,
                    aiState = AiAnalysisUiState.Idle
                )
            }
            try {
                val rows = repository.fetchStandings(leagueSlug)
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
        viewModelScope.launch {
            val homeForm = runCatching {
                repository.fetchTeamRecentForm(leagueSlug, home.teamId, home.shortName)
            }.getOrNull()
            val awayForm = runCatching {
                repository.fetchTeamRecentForm(leagueSlug, away.teamId, away.shortName)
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
        val pred = PoissonPredictionEngine.calculatePrediction(
            homeTeam = homeSummary,
            awayTeam = awaySummary,
            homeStanding = home,
            awayStanding = away,
            status = MatchStatus.PRE,
            currentMinute = 0,
            liveStats = emptyList()
        )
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
            awayStanding = away
        )
    }

    private fun nowTimeString(): String {
        val fmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        return fmt.format(Date())
    }
}
