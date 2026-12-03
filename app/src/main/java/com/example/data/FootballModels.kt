package com.example.data

enum class MatchStatus {
    PRE,
    LIVE,
    POST
}

enum class EventKind {
    GOAL,
    PENALTY_GOAL,
    OWN_GOAL,
    SHOT,
    CORNER,
    YELLOW_CARD,
    RED_CARD,
    SUBSTITUTION,
    FOUL,
    OFFSIDE,
    VAR,
    KICKOFF_OR_STATUS,
    OTHER
}

data class LeagueInfo(
    val slug: String,
    val name: String,
    val shortName: String,
    val region: String
)

object SupportedLeagues {
    val ALL = LeagueInfo("all", "Todas las Ligas", "Todas", "Global")

    val LEAGUES = listOf(
        LeagueInfo("esp.1", "LaLiga", "LaLiga", "España"),
        LeagueInfo("eng.1", "Premier League", "Premier", "Inglaterra"),
        LeagueInfo("uefa.champions", "Champions League", "UCL", "Europa"),
        LeagueInfo("ita.1", "Serie A", "Serie A", "Italia"),
        LeagueInfo("ger.1", "Bundesliga", "Bundesliga", "Alemania"),
        LeagueInfo("fra.1", "Ligue 1", "Ligue 1", "Francia"),
        LeagueInfo("mex.1", "Liga MX", "Liga MX", "México"),
        LeagueInfo("arg.1", "Liga Profesional", "Argentina", "Argentina"),
        LeagueInfo("bra.1", "Brasileirão", "Brasil", "Brasil"),
        LeagueInfo("usa.1", "MLS", "MLS", "EE. UU."),
        LeagueInfo("conmebol.libertadores", "Copa Libertadores", "Libertadores", "Sudamérica")
    )

    val TOP_GLOBAL_SLUGS = listOf(
        "esp.1", "eng.1", "uefa.champions", "ita.1", "ger.1", "fra.1", "mex.1", "arg.1"
    )

    fun bySlug(slug: String): LeagueInfo =
        if (slug == "all") ALL else LEAGUES.firstOrNull { it.slug == slug }
            ?: LeagueInfo(slug, slug.uppercase(), slug.uppercase(), "")
}

data class TeamSummary(
    val id: String,
    val name: String,
    val shortName: String,
    val abbreviation: String,
    val logoUrl: String,
    val colorHex: String,
    val recordSummary: String = "",
    val form: String = "",
    val score: Int? = null
)

data class MatchStatItem(
    val key: String,
    val label: String,
    val homeDisplay: String,
    val awayDisplay: String,
    val homeValue: Float,
    val awayValue: Float
)

data class MatchEvent(
    val id: String,
    val minuteDisplay: String,
    val minuteValue: Int,
    val kind: EventKind,
    val teamId: String,
    val isHome: Boolean,
    val playerName: String,
    val detailText: String
)

data class LineupPlayer(
    val name: String,
    val jersey: String,
    val position: String,
    val isStarter: Boolean
)

data class TeamLineup(
    val teamId: String,
    val teamName: String,
    val formation: String,
    val players: List<LineupPlayer>
)

data class MatchPrediction(
    val homeWinProb: Int,
    val drawProb: Int,
    val awayWinProb: Int,
    val expectedHomeGoals: Double,
    val expectedAwayGoals: Double,
    val over25Prob: Int,
    val bttsProb: Int,
    val topScoreline: String,
    val topScorelineProb: Int,
    val doubleChance1X: Int,
    val doubleChanceX2: Int,
    val recommendedMarket: String,
    val confidenceLabel: String,
    val isLiveAdjusted: Boolean = false
)

data class StandingRow(
    val rank: Int,
    val teamId: String,
    val teamName: String,
    val shortName: String,
    val logoUrl: String,
    val played: Int,
    val wins: Int,
    val draws: Int,
    val losses: Int,
    val goalsFor: Int,
    val goalsAgainst: Int,
    val goalDiff: Int,
    val points: Int,
    val form: String = "",
    val groupName: String = ""
) {
    val goalsForPerGame: Double get() = if (played > 0) goalsFor.toDouble() / played else 1.35
    val goalsAgainstPerGame: Double get() = if (played > 0) goalsAgainst.toDouble() / played else 1.25
    val pointsPerGame: Double get() = if (played > 0) points.toDouble() / played else 1.35
}

data class RecentTeamMatch(
    val eventId: String,
    val dateDisplay: String,
    val opponentName: String,
    val opponentLogo: String,
    val isHome: Boolean,
    val teamGoals: Int,
    val opponentGoals: Int,
    val resultLetter: String,
    val competitionName: String
)

data class TeamRecentFormSummary(
    val teamId: String,
    val teamName: String,
    val matches: List<RecentTeamMatch>,
    val totalGoalsScored: Int,
    val totalGoalsConceded: Int,
    val avgGoalsScored: Double,
    val avgGoalsConceded: Double,
    val over25RatePct: Int,
    val bttsRatePct: Int,
    val formString: String
)

data class PlayerMatchStatLine(
    val eventId: String,
    val dateDisplay: String,
    val opponentName: String,
    val matchScoreDisplay: String,
    val isHomeMatch: Boolean,
    val starter: Boolean,
    val subbedIn: Boolean,
    val goals: Int = 0,
    val assists: Int = 0,
    val shots: Int = 0,
    val shotsOnTarget: Int = 0,
    val accuratePasses: Int = 0,
    val totalPasses: Int = 0,
    val tackles: Int = 0,
    val foulsCommitted: Int = 0,
    val yellowCards: Int = 0,
    val redCards: Int = 0,
    val saves: Int = 0,
    val goalsConceded: Int = 0
) {
    val impactScore: Double
        get() = goals * 6.0 +
            assists * 4.0 +
            shotsOnTarget * 1.5 +
            shots * 0.5 +
            saves * 1.2 +
            accuratePasses * 0.04 +
            tackles * 0.6 -
            yellowCards * 1.0 -
            redCards * 4.0 +
            if (starter) 1.5 else if (subbedIn) 0.5 else 0.0
}

data class FeaturedPlayerSummary(
    val id: String,
    val name: String,
    val shortName: String,
    val jersey: String,
    val position: String,
    val headshotUrl: String,
    val teamId: String,
    val teamName: String,
    val teamAbbr: String,
    val isHome: Boolean,
    val age: Int = 0,
    val seasonAppearances: Int = 0,
    val seasonGoals: Int = 0,
    val seasonAssists: Int = 0,
    val seasonShots: Int = 0,
    val seasonShotsOnTarget: Int = 0,
    val seasonFouls: Int = 0,
    val seasonYellowCards: Int = 0,
    val seasonRedCards: Int = 0,
    val seasonSaves: Int = 0,
    val currentMatchStats: PlayerMatchStatLine? = null,
    val recentMatches: List<PlayerMatchStatLine> = emptyList(),
    val highlightTag: String = "",
    val impactRankScore: Double = 0.0
)

data class LeagueTeamOption(
    val teamId: String,
    val name: String,
    val shortName: String,
    val logoUrl: String,
    val rank: Int = 0
)

data class TeamPlayersOverview(
    val team: LeagueTeamOption,
    val featuredPlayers: List<FeaturedPlayerSummary>,
    val allPlayers: List<FeaturedPlayerSummary>
)

data class HeadToHeadMatch(
    val eventId: String,
    val dateDisplay: String,
    val dateIso: String,
    val competitionName: String,
    val homeTeamId: String,
    val homeTeamName: String,
    val awayTeamId: String,
    val awayTeamName: String,
    val homeScore: Int,
    val awayScore: Int,
    val winnerTeamId: String? = null
)

data class HeadToHeadSummary(
    val matches: List<HeadToHeadMatch>,
    val homeWins: Int,
    val draws: Int,
    val awayWins: Int,
    val avgTotalGoals: Double,
    val over25RatePct: Int,
    val bttsRatePct: Int
)

enum class PlayerInjuryStatus(val label: String) {
    OUT("Lesionado / Baja"),
    SUSPENDED("Suspendido"),
    DOUBTFUL("En Duda"),
    DAY_TO_DAY("Evaluación Diaria")
}

data class InjuredPlayerInfo(
    val athleteId: String,
    val playerName: String,
    val jersey: String,
    val position: String,
    val headshotUrl: String,
    val teamId: String,
    val teamName: String,
    val isHome: Boolean,
    val status: PlayerInjuryStatus,
    val reason: String,
    val returnDateDisplay: String = ""
)

data class AlertPreferences(
    val notificationsEnabled: Boolean = true,
    val notifyKickoff: Boolean = true,
    val notifyGoals: Boolean = true,
    val notifyRedCards: Boolean = true,
    val favoriteTeamIds: Set<String> = emptySet(),
    val favoriteLeagueSlugs: Set<String> = emptySet(),
    val favoriteTeamsMeta: List<LeagueTeamOption> = emptyList()
)

enum class PredictionSource(val label: String) {
    POISSON("Modelo Poisson"),
    GEMINI_AI("Análisis Gemini IA")
}

data class LeagueAccuracyStat(
    val leagueName: String,
    val evaluatedCount: Int,
    val hitsCount: Int,
    val hitRatePct: Int
)

data class AccuracySummaryStats(
    val totalSaved: Int = 0,
    val pendingCount: Int = 0,
    val evaluatedCount: Int = 0,
    val overallOutcomePct: Int = 0,
    val poissonEvaluated: Int = 0,
    val poissonHits: Int = 0,
    val poissonOutcomePct: Int = 0,
    val aiEvaluated: Int = 0,
    val aiHits: Int = 0,
    val aiOutcomePct: Int = 0,
    val over25Evaluated: Int = 0,
    val over25HitPct: Int = 0,
    val bttsEvaluated: Int = 0,
    val bttsHitPct: Int = 0,
    val exactScoreHits: Int = 0,
    val byLeague: List<LeagueAccuracyStat> = emptyList()
)

data class FootballMatch(
    val id: String,
    val leagueSlug: String,
    val leagueName: String,
    val dateIso: String,
    val localTimeDisplay: String,
    val localDateDisplay: String,
    val status: MatchStatus,
    val statusDetail: String,
    val clockDisplay: String,
    val currentMinute: Int,
    val venue: String,
    val homeTeam: TeamSummary,
    val awayTeam: TeamSummary,
    val stats: List<MatchStatItem> = emptyList(),
    val events: List<MatchEvent> = emptyList(),
    val prediction: MatchPrediction,
    val homeStanding: StandingRow? = null,
    val awayStanding: StandingRow? = null,
    val homeRecentForm: TeamRecentFormSummary? = null,
    val awayRecentForm: TeamRecentFormSummary? = null,
    val homeLineup: TeamLineup? = null,
    val awayLineup: TeamLineup? = null,
    val homePlayers: List<FeaturedPlayerSummary> = emptyList(),
    val awayPlayers: List<FeaturedPlayerSummary> = emptyList(),
    val featuredPlayers: List<FeaturedPlayerSummary> = emptyList(),
    val headToHead: HeadToHeadSummary? = null,
    val homeInjuries: List<InjuredPlayerInfo> = emptyList(),
    val awayInjuries: List<InjuredPlayerInfo> = emptyList(),
    val referee: String = "",
    val attendance: Int = 0,
    val espnHomeProjection: Double? = null,
    val espnAwayProjection: Double? = null,
    val oddsDetails: String = "",
    val stageLabel: String = "",
    val isKnockoutStage: Boolean = false
)

data class AiMatchAnalysis(
    val headline: String,
    val recommendedPick: String,
    val confidenceLevel: String,
    val projectedScore: String,
    val expectedCorners: String = "",
    val expectedFouls: String = "",
    val tacticalSummary: String,
    val keyFactors: List<String>,
    val marketSuggestions: List<String>,
    val riskWarning: String,
    val liveMomentumNote: String
)
