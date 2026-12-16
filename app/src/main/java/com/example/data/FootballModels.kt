package com.example.data

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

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

enum class SportMode(val label: String, val shortLabel: String) {
    SOCCER("Fútbol", "Fútbol"),
    AMERICAN_FOOTBALL("Fútbol Americano", "NFL / NCAA")
}

enum class LeagueCategory(val label: String) {
    ALL("Todas"),
    NATIONAL("Nacionales"),
    INTERNATIONAL("Copas Int."),
    NATIONAL_TEAMS("Selecciones")
}

@Immutable
data class LeagueInfo(
    val slug: String,
    val name: String,
    val shortName: String,
    val region: String,
    val category: LeagueCategory = LeagueCategory.NATIONAL,
    val sport: SportMode = SportMode.SOCCER
)

object SupportedLeagues {
    val ALL = LeagueInfo("all", "Todas las Ligas", "Todas", "Global", LeagueCategory.ALL)
    val ALL_AMERICAN = LeagueInfo("all_american", "Todas (NFL y NCAAF)", "Todas", "EE. UU.", LeagueCategory.ALL, SportMode.AMERICAN_FOOTBALL)

    val LEAGUES = listOf(
        // Ligas Nacionales y Copas Locales (Europa, América y Mundo)
        LeagueInfo("esp.1", "LaLiga", "LaLiga", "España", LeagueCategory.NATIONAL),
        LeagueInfo("esp.2", "LaLiga Hypermotion", "LaLiga 2", "España", LeagueCategory.NATIONAL),
        LeagueInfo("esp.copa_del_rey", "Copa del Rey", "Copa Rey", "España", LeagueCategory.NATIONAL),
        LeagueInfo("eng.1", "Premier League", "Premier", "Inglaterra", LeagueCategory.NATIONAL),
        LeagueInfo("eng.2", "EFL Championship", "Championship", "Inglaterra", LeagueCategory.NATIONAL),
        LeagueInfo("eng.fa", "FA Cup", "FA Cup", "Inglaterra", LeagueCategory.NATIONAL),
        LeagueInfo("ita.1", "Serie A", "Serie A", "Italia", LeagueCategory.NATIONAL),
        LeagueInfo("ita.coppa_italia", "Coppa Italia", "Coppa Italia", "Italia", LeagueCategory.NATIONAL),
        LeagueInfo("ger.1", "Bundesliga", "Bundesliga", "Alemania", LeagueCategory.NATIONAL),
        LeagueInfo("ger.2", "2. Bundesliga", "2. Bundesliga", "Alemania", LeagueCategory.NATIONAL),
        LeagueInfo("ger.dfb_pokal", "DFB-Pokal", "DFB-Pokal", "Alemania", LeagueCategory.NATIONAL),
        LeagueInfo("fra.1", "Ligue 1", "Ligue 1", "Francia", LeagueCategory.NATIONAL),
        LeagueInfo("ned.1", "Eredivisie", "Eredivisie", "Países Bajos", LeagueCategory.NATIONAL),
        LeagueInfo("por.1", "Primeira Liga", "Portugal", "Portugal", LeagueCategory.NATIONAL),
        LeagueInfo("tur.1", "Süper Lig", "Turquía", "Turquía", LeagueCategory.NATIONAL),
        LeagueInfo("bel.1", "Pro League", "Bélgica", "Bélgica", LeagueCategory.NATIONAL),
        LeagueInfo("sco.1", "Premiership Escocia", "Escocia", "Escocia", LeagueCategory.NATIONAL),
        LeagueInfo("mex.1", "Liga MX", "Liga MX", "México", LeagueCategory.NATIONAL),
        LeagueInfo("mex.2", "Liga de Expansión MX", "Expansión MX", "México", LeagueCategory.NATIONAL),
        LeagueInfo("usa.1", "MLS", "MLS", "EE. UU.", LeagueCategory.NATIONAL),
        LeagueInfo("arg.1", "Liga Profesional", "Argentina", "Argentina", LeagueCategory.NATIONAL),
        LeagueInfo("bra.1", "Brasileirão Serie A", "Brasil", "Brasil", LeagueCategory.NATIONAL),
        LeagueInfo("col.1", "Liga BetPlay", "Colombia", "Colombia", LeagueCategory.NATIONAL),
        LeagueInfo("chi.1", "Primera División Chile", "Chile", "Chile", LeagueCategory.NATIONAL),
        LeagueInfo("ecu.1", "LigaPro Ecuador", "Ecuador", "Ecuador", LeagueCategory.NATIONAL),
        LeagueInfo("per.1", "Liga 1 Perú", "Perú", "Perú", LeagueCategory.NATIONAL),
        LeagueInfo("uru.1", "Primera División Uruguay", "Uruguay", "Uruguay", LeagueCategory.NATIONAL),
        LeagueInfo("ksa.1", "Saudi Pro League", "Arabia", "Arabia Saudita", LeagueCategory.NATIONAL),
        LeagueInfo("jpn.1", "J1 League", "Japón", "Japón", LeagueCategory.NATIONAL),

        // Torneos Internacionales de Clubes
        LeagueInfo("uefa.champions", "Champions League", "UCL", "Europa", LeagueCategory.INTERNATIONAL),
        LeagueInfo("uefa.europa", "UEFA Europa League", "Europa L.", "Europa", LeagueCategory.INTERNATIONAL),
        LeagueInfo("uefa.europa.conf", "Conference League", "Conference", "Europa", LeagueCategory.INTERNATIONAL),
        LeagueInfo("conmebol.libertadores", "Copa Libertadores", "Libertadores", "Sudamérica", LeagueCategory.INTERNATIONAL),
        LeagueInfo("conmebol.sudamericana", "Copa Sudamericana", "Sudamericana", "Sudamérica", LeagueCategory.INTERNATIONAL),
        LeagueInfo("concacaf.champions", "Concacaf Champions Cup", "Concachampions", "Norteamérica", LeagueCategory.INTERNATIONAL),
        LeagueInfo("concacaf.leagues.cup", "Leagues Cup", "Leagues Cup", "Norteamérica", LeagueCategory.INTERNATIONAL),
        LeagueInfo("fifa.cwc", "Mundial de Clubes FIFA", "Mundial Clubes", "Global", LeagueCategory.INTERNATIONAL),
        LeagueInfo("fifa.intercontinental", "Copa Intercontinental FIFA", "Intercontinental", "Global", LeagueCategory.INTERNATIONAL),
        LeagueInfo("fifa.derby_americas", "Derbi de las Américas", "Derbi Américas", "América / FIFA", LeagueCategory.INTERNATIONAL),
        LeagueInfo("afc.champions", "AFC Champions League", "AFC Champions", "Asia", LeagueCategory.INTERNATIONAL),

        // Selecciones Nacionales
        LeagueInfo("fifa.world", "Copa del Mundo FIFA", "Mundial FIFA", "Selecciones", LeagueCategory.NATIONAL_TEAMS),
        LeagueInfo("fifa.friendly", "Amistosos Internacionales", "Amistosos Sel.", "Selecciones", LeagueCategory.NATIONAL_TEAMS),
        LeagueInfo("fifa.worldq.conmebol", "Eliminatorias CONMEBOL", "Elim. CONMEBOL", "Sudamérica", LeagueCategory.NATIONAL_TEAMS),
        LeagueInfo("fifa.worldq.uefa", "Eliminatorias UEFA", "Elim. UEFA", "Europa", LeagueCategory.NATIONAL_TEAMS),
        LeagueInfo("fifa.worldq.concacaf", "Eliminatorias CONCACAF", "Elim. CONCACAF", "Norteamérica", LeagueCategory.NATIONAL_TEAMS),
        LeagueInfo("fifa.worldq.afc", "Eliminatorias AFC", "Elim. AFC", "Asia", LeagueCategory.NATIONAL_TEAMS),
        LeagueInfo("fifa.worldq.caf", "Eliminatorias CAF", "Elim. CAF", "África", LeagueCategory.NATIONAL_TEAMS),
        LeagueInfo("conmebol.america", "Copa América", "Copa América", "Sudamérica", LeagueCategory.NATIONAL_TEAMS),
        LeagueInfo("uefa.euro", "Eurocopa UEFA", "Eurocopa", "Europa", LeagueCategory.NATIONAL_TEAMS),
        LeagueInfo("uefa.nations", "UEFA Nations League", "Nations League", "Europa", LeagueCategory.NATIONAL_TEAMS),
        LeagueInfo("concacaf.gold", "Copa Oro CONCACAF", "Copa Oro", "Norteamérica", LeagueCategory.NATIONAL_TEAMS),
        LeagueInfo("concacaf.nations.league", "Concacaf Nations League", "Concacaf NL", "Norteamérica", LeagueCategory.NATIONAL_TEAMS),
        LeagueInfo("caf.nations", "Copa Africana (AFCON)", "Copa África", "África", LeagueCategory.NATIONAL_TEAMS),
        LeagueInfo("afc.cup", "Copa Asiática AFC", "Copa Asia", "Asia", LeagueCategory.NATIONAL_TEAMS),
        LeagueInfo("fifa.wwc", "Mundial Femenino FIFA", "Mundial Fem.", "Selecciones", LeagueCategory.NATIONAL_TEAMS)
    )

    val AMERICAN_LEAGUES = listOf(
        LeagueInfo("nfl", "NFL", "NFL", "EE. UU.", LeagueCategory.NATIONAL, SportMode.AMERICAN_FOOTBALL),
        LeagueInfo("college-football", "NCAA College Football", "NCAA Football", "EE. UU.", LeagueCategory.NATIONAL, SportMode.AMERICAN_FOOTBALL)
    )

    val TOP_GLOBAL_SLUGS = listOf(
        "fifa.intercontinental",
        "fifa.derby_americas",
        "fifa.cwc",
        "uefa.champions",
        "mex.1",
        "esp.1",
        "eng.1",
        "ita.1",
        "ger.1",
        "fra.1",
        "uefa.europa",
        "uefa.europa.conf",
        "conmebol.libertadores",
        "conmebol.sudamericana",
        "concacaf.champions",
        "concacaf.leagues.cup",
        "arg.1",
        "bra.1",
        "col.1",
        "usa.1",
        "esp.copa_del_rey",
        "eng.fa",
        "ita.coppa_italia",
        "ger.dfb_pokal",
        "ned.1",
        "por.1",
        "tur.1",
        "chi.1",
        "ecu.1",
        "ksa.1",
        "afc.champions",
        "fifa.world",
        "fifa.friendly",
        "fifa.worldq.conmebol",
        "fifa.worldq.uefa",
        "fifa.worldq.concacaf",
        "conmebol.america",
        "uefa.euro",
        "uefa.nations",
        "concacaf.gold",
        "concacaf.nations.league"
    )

    /** Las 8 ligas principales de carga inmediata (Fase 1 < 1 s): 7 de fútbol + NFL. */
    val PRIMARY_FAST_SOCCER_SLUGS = listOf(
        "mex.1",
        "uefa.champions",
        "esp.1",
        "eng.1",
        "ita.1",
        "ger.1",
        "fra.1"
    )

    val PRIMARY_FAST_AMERICAN_SLUGS = listOf("nfl")

    val AMERICAN_SLUGS = AMERICAN_LEAGUES.map { it.slug }

    fun secondarySoccerSlugsExcluding(primarySlugs: Set<String>): List<String> {
        return (TOP_GLOBAL_SLUGS + LEAGUES.map { it.slug })
            .distinct()
            .filter { it.isNotBlank() && it != "all" && it !in primarySlugs }
    }

    fun allLeaguesFor(sport: SportMode): List<LeagueInfo> = when (sport) {
        SportMode.SOCCER -> LEAGUES
        SportMode.AMERICAN_FOOTBALL -> AMERICAN_LEAGUES
    }

    fun leaguesFor(sport: SportMode, category: LeagueCategory): List<LeagueInfo> {
        val base = allLeaguesFor(sport)
        return if (category == LeagueCategory.ALL || sport == SportMode.AMERICAN_FOOTBALL) {
            base
        } else {
            base.filter { it.category == category }
        }
    }

    fun allChipFor(sport: SportMode): LeagueInfo = when (sport) {
        SportMode.SOCCER -> ALL
        SportMode.AMERICAN_FOOTBALL -> ALL_AMERICAN
    }

    fun sportOf(slug: String): SportMode =
        if (slug == "nfl" || slug == "college-football" || slug == "all_american") {
            SportMode.AMERICAN_FOOTBALL
        } else {
            SportMode.SOCCER
        }

    fun byCategory(category: LeagueCategory): List<LeagueInfo> =
        if (category == LeagueCategory.ALL) LEAGUES else LEAGUES.filter { it.category == category }

    fun categoryOf(slug: String): LeagueCategory =
        (LEAGUES + AMERICAN_LEAGUES).firstOrNull { it.slug == slug }?.category ?: when {
            "intercontinental" in slug || "cwc" in slug || "derby_americas" in slug -> LeagueCategory.INTERNATIONAL
            slug.startsWith("fifa.") || slug.startsWith("conmebol.america") ||
                slug.startsWith("uefa.euro") || slug.startsWith("uefa.nations") ||
                slug.startsWith("concacaf.gold") || slug.startsWith("concacaf.nations") ||
                slug.startsWith("caf.") || slug.startsWith("afc.cup") -> LeagueCategory.NATIONAL_TEAMS
            slug.startsWith("uefa.") || slug.startsWith("conmebol.") ||
                slug.startsWith("concacaf.") || slug == "afc.champions" -> LeagueCategory.INTERNATIONAL
            else -> LeagueCategory.NATIONAL
        }

    fun bySlug(slug: String): LeagueInfo =
        when (slug) {
            "all" -> ALL
            "all_american" -> ALL_AMERICAN
            else -> (LEAGUES + AMERICAN_LEAGUES).firstOrNull { it.slug == slug }
                ?: LeagueInfo(slug, slug.uppercase(), slug.uppercase(), "", categoryOf(slug), sportOf(slug))
        }
}

@Immutable
data class TeamSummary(
    val id: String,
    val name: String,
    val shortName: String,
    val abbreviation: String,
    val logoUrl: String,
    val colorHex: String,
    val recordSummary: String = "",
    val form: String = "",
    val score: Int? = null,
    val quarterScores: List<Int> = emptyList()
)

@Immutable
data class MatchStatItem(
    val key: String,
    val label: String,
    val homeDisplay: String,
    val awayDisplay: String,
    val homeValue: Float,
    val awayValue: Float
)

@Immutable
data class MatchEvent(
    val id: String,
    val minuteDisplay: String,
    val minuteValue: Int,
    val kind: EventKind,
    val teamId: String,
    val isHome: Boolean,
    val playerName: String,
    val detailText: String,
    val isKeyEvent: Boolean = false,
    val secondaryPlayerName: String = ""
)

@Immutable
data class LineupPlayer(
    val name: String,
    val jersey: String,
    val position: String,
    val isStarter: Boolean,
    val athleteId: String = "",
    val formationPlace: Int = 0,
    val subbedIn: Boolean = false,
    val subbedOut: Boolean = false,
    val matchGoals: Int = 0,
    val matchAssists: Int = 0,
    val matchShots: Int = 0,
    val matchShotsOnTarget: Int = 0,
    val matchSaves: Int = 0,
    val matchYellowCards: Int = 0,
    val matchRedCards: Int = 0,
    val matchFoulsCommitted: Int = 0,
    val matchFoulsSuffered: Int = 0
)

@Immutable
data class TeamLineup(
    val teamId: String,
    val teamName: String,
    val formation: String,
    val players: List<LineupPlayer>,
    val isConfirmedOfficial: Boolean = false
)

@Immutable
data class ExpandedMarkets(
    val over05Prob: Int = 92,
    val over15Prob: Int = 72,
    val over35Prob: Int = 26,
    val under25Prob: Int = 52,
    val htOver05Prob: Int = 68,
    val htOver15Prob: Int = 28,
    val htHomeWinProb: Int = 34,
    val htDrawProb: Int = 41,
    val htAwayWinProb: Int = 25,
    val ahHomeMinus05Prob: Int = 45,
    val ahHomeMinus15Prob: Int = 22,
    val ahHomePlus05Prob: Int = 75,
    val ahHomeDnbProb: Int = 60,
    val ahAwayDnbProb: Int = 40,
    val ahAwayMinus05Prob: Int = 25,
    val ahAwayPlus05Prob: Int = 55,
    val ahAwayMinus15Prob: Int = 11,
    val expectedHomeCorners: Double = 5.1,
    val expectedAwayCorners: Double = 4.3,
    val cornersOver85Prob: Int = 58,
    val cornersOver95Prob: Int = 46,
    val cornersOver105Prob: Int = 34,
    // American Football (NFL & NCAAF) expanded markets
    val nflSpreadHomeMinus35Prob: Int = 42,
    val nflSpreadAwayMinus35Prob: Int = 36,
    val nflSpreadHomePlus35Prob: Int = 64,
    val nflSpreadAwayPlus35Prob: Int = 58,
    val nflTotalOver415Prob: Int = 58,
    val nflTotalOver445Prob: Int = 49,
    val nflTotalUnder445Prob: Int = 51,
    val nflTotalOver485Prob: Int = 37,
    val nflFirstHalfOver215Prob: Int = 52
)

@Immutable
data class GridironSituation(
    val quarter: Int = 1,
    val down: Int = 0,
    val distance: Int = 10,
    val yardLineFromHomeGoal: Int = 50, // 0..100 scale (0 = home end zone, 100 = away end zone)
    val possessionTeamId: String = "",
    val possessionIsHome: Boolean = true,
    val isRedZone: Boolean = false,
    val downDistanceText: String = "",
    val lastPlayText: String = "",
    val yardLineDisplay: String = ""
)

@Immutable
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
    val isLiveAdjusted: Boolean = false,
    val expandedMarkets: ExpandedMarkets = ExpandedMarkets()
)

@Immutable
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
    val groupName: String = "",
    val noteDescription: String = "",
    val noteColorHex: String = "",
    val rankChange: Int = 0,
    val isLivePlaying: Boolean = false,
    val liveMatchScoreBadge: String = ""
) {
    val goalsForPerGame: Double get() = if (played > 0) goalsFor.toDouble() / played else 1.35
    val goalsAgainstPerGame: Double get() = if (played > 0) goalsAgainst.toDouble() / played else 1.25
    val pointsPerGame: Double get() = if (played > 0) points.toDouble() / played else 1.35
}

@Immutable
data class RecentTeamMatch(
    val eventId: String,
    val dateDisplay: String,
    val opponentName: String,
    val opponentLogo: String,
    val isHome: Boolean,
    val teamGoals: Int,
    val opponentGoals: Int,
    val resultLetter: String,
    val competitionName: String,
    val dateIso: String = "",
    val shotsOnTargetFor: Int? = null,
    val shotsOnTargetAgainst: Int? = null,
    val cornersFor: Int? = null
) {
    val vedLetter: String
        get() = when (resultLetter.trim().uppercase()) {
            "G", "V", "W" -> "V"
            "E", "D", "T" -> if (teamGoals == opponentGoals) "E" else "D"
            else -> "D"
        }
}

@Immutable
data class VenueSplitStats(
    val matchCount: Int,
    val wins: Int,
    val draws: Int,
    val losses: Int,
    val avgGoalsFor: Double,
    val avgGoalsAgainst: Double,
    val over15RatePct: Int,
    val over25RatePct: Int,
    val bttsRatePct: Int,
    val cleanSheetRatePct: Int,
    val scoredOver05RatePct: Int,
    val avgShotsOnTargetFor: Double? = null,
    val avgShotsOnTargetAgainst: Double? = null,
    val avgCornersFor: Double? = null
)

@Immutable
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
    val formString: String,
    val cleanSheetRatePct: Int = 0,
    val homeSplit: VenueSplitStats? = null,
    val awaySplit: VenueSplitStats? = null,
    val avgShotsOnTargetFor: Double? = null,
    val avgShotsOnTargetAgainst: Double? = null,
    val avgCornersFor: Double? = null,
    val recentHomeMatches: List<RecentTeamMatch> = emptyList(),
    val recentAwayMatches: List<RecentTeamMatch> = emptyList()
) {
    val recentPointsEarned: Int
        get() = matches.sumOf { m ->
            when {
                m.teamGoals > m.opponentGoals -> 3L
                m.teamGoals == m.opponentGoals -> 1L
                else -> 0L
            }.toInt()
        }

    val recentMaxPoints: Int
        get() = matches.size * 3

    val vedFormString: String
        get() = if (matches.isNotEmpty()) {
            matches.reversed().joinToString("-") { it.vedLetter }
        } else {
            formString.map { ch ->
                when (ch.uppercaseChar()) {
                    'G', 'V', 'W' -> 'V'
                    'E', 'T' -> 'E'
                    else -> 'D'
                }
            }.joinToString("-")
        }
}

@Immutable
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
    val goalsConceded: Int = 0,
    val passingYards: Int = 0,
    val rushingYards: Int = 0,
    val receivingYards: Int = 0,
    val touchdowns: Int = 0,
    val interceptions: Int = 0,
    val sacks: Double = 0.0,
    val receptions: Int = 0,
    val sport: SportMode = SportMode.SOCCER,
    val minutesPlayed: Int = 0,
    val expectedGoals: Double? = null,
    val matchRating: Double? = null,
    val savesInsideBox: Int = 0,
    val shotsFacedInsideBox: Int = 0,
    val crossesOrCorners: Int = 0,
    val penaltyGoals: Int = 0,
    val completions: Int = 0,
    val passAttempts: Int = 0,
    val passingTouchdowns: Int = 0,
    val rushingAttempts: Int = 0,
    val targets: Int = 0
) {
    val completionPct: Double
        get() = if (passAttempts > 0) ((completions * 1000.0 / passAttempts).toInt() / 10.0) else 0.0

    val effectiveMinutes: Int
        get() = when {
            minutesPlayed > 0 -> minutesPlayed.coerceIn(1, 120)
            starter -> 84
            subbedIn -> 26
            goals > 0 || assists > 0 || shots > 0 || saves > 0 || totalPasses > 0 -> 45
            else -> 0
        }

    val effectiveXg: Double
        get() {
            expectedGoals?.let { if (it >= 0.0) return it }
            if (sport == SportMode.AMERICAN_FOOTBALL) {
                val raw = touchdowns * 0.85 + rushingYards * 0.005 + receivingYards * 0.005
                return (raw * 100.0).toInt() / 100.0
            }
            val offTarget = (shots - shotsOnTarget).coerceAtLeast(0)
            val penBonus = penaltyGoals * 0.48
            val nonPenSot = (shotsOnTarget - penaltyGoals).coerceAtLeast(0)
            val raw = penBonus + nonPenSot * 0.29 + offTarget * 0.06
            return (raw * 100.0).toInt() / 100.0
        }

    val computedRating: Double
        get() = computedRatingFor("")

    fun computedRatingFor(position: String): Double {
        matchRating?.let { if (it in 4.0..10.0) return (it * 10.0).toInt() / 10.0 }
        if (sport == SportMode.AMERICAN_FOOTBALL) {
            val isDefense = position.trim().uppercase() in AMERICAN_DEFENSE_POSITIONS ||
                (passingYards == 0 && rushingYards == 0 && receivingYards == 0 && (tackles > 0 || sacks > 0.0))
            val raw = if (isDefense) {
                6.2 + tackles * 0.16 + sacks * 0.95 + interceptions * 1.15 + touchdowns * 0.9
            } else {
                val compBonus = if (passAttempts >= 10) ((completionPct - 58.0) * 0.025) else 0.0
                6.2 + touchdowns * 0.72 + passingYards * 0.003 + compBonus +
                    (rushingYards + receivingYards) * 0.009 + receptions * 0.08 +
                    tackles * 0.14 + sacks * 0.45 - interceptions * 0.65
            }
            return ((raw.coerceIn(4.8, 9.8)) * 10.0).toInt() / 10.0
        }
        val isGk = saves > 0 && shots == 0
        val raw = if (isGk) {
            6.3 + saves * 0.32 + (if (isCleanSheet) 0.75 else -goalsConceded * 0.28) -
                yellowCards * 0.25 - redCards * 1.4
        } else {
            6.1 +
                goals * 1.05 +
                assists * 0.75 +
                shotsOnTarget * 0.24 +
                (shots - shotsOnTarget).coerceAtLeast(0) * 0.07 +
                accuratePasses * 0.009 +
                tackles * 0.14 +
                (if (starter) 0.25 else if (subbedIn) 0.1 else 0.0) -
                foulsCommitted * 0.06 -
                yellowCards * 0.3 -
                redCards * 1.4
        }
        return ((raw.coerceIn(4.8, 9.8)) * 10.0).toInt() / 10.0
    }

    val impactScore: Double
        get() = impactScoreFor("")

    fun impactScoreFor(position: String): Double {
        if (sport == SportMode.AMERICAN_FOOTBALL) {
            val isDefense = position.trim().uppercase() in AMERICAN_DEFENSE_POSITIONS ||
                (passingYards == 0 && rushingYards == 0 && receivingYards == 0 && (tackles > 0 || sacks > 0.0))
            return if (isDefense) {
                tackles * 1.4 +
                    sacks * 5.0 +
                    interceptions * 6.5 +
                    touchdowns * 6.0 +
                    if (starter) 1.0 else 0.0
            } else {
                touchdowns * 6.0 +
                    passingYards * 0.04 +
                    (if (passAttempts >= 10 && completionPct >= 62.0) 1.5 else 0.0) +
                    rushingYards * 0.1 +
                    receivingYards * 0.1 +
                    receptions * 0.55 +
                    tackles * 1.0 +
                    sacks * 2.5 -
                    interceptions * 2.0 +
                    if (starter) 1.0 else 0.0
            }
        }
        return goals * 6.0 +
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
    val isCleanSheet: Boolean
        get() {
            if (goalsConceded > 0) return false
            val parts = matchScoreDisplay.split("-").mapNotNull { it.trim().toIntOrNull() }
            if (parts.size == 2) {
                return parts[1] == 0
            }
            return goalsConceded == 0 && (starter || saves > 0)
        }
}

@Immutable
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
    val impactRankScore: Double = 0.0,
    val sport: SportMode = SportMode.SOCCER,
    val seasonPassingYards: Int = 0,
    val seasonRushingYards: Int = 0,
    val seasonReceivingYards: Int = 0,
    val seasonTouchdowns: Int = 0,
    val seasonTackles: Int = 0,
    val seasonSacks: Double = 0.0,
    val avgMinutesPerGame: Int = 0,
    val recentExpectedGoals: Double = 0.0,
    val seasonExpectedGoals: Double = 0.0,
    val goalkeeperInsideBoxSavePct: Int = 0,
    val penaltyTakerBadge: Boolean = false,
    val cornerTakerBadge: Boolean = false,
    val suspensionRiskBadge: Boolean = false,
    val fitnessDoubtLabel: String = "",
    val heatmapZoneLabel: String = "",
    val seasonCompletions: Int = 0,
    val seasonPassAttempts: Int = 0,
    val seasonPassingTouchdowns: Int = 0,
    val seasonReceptions: Int = 0,
    val seasonInterceptions: Int = 0,
    val seasonRushingAttempts: Int = 0,
    val seasonTargets: Int = 0
) {
    val seasonCompletionPct: Double
        get() = if (seasonPassAttempts > 0) {
            ((seasonCompletions * 1000.0 / seasonPassAttempts).toInt() / 10.0)
        } else 0.0
}

val AMERICAN_DEFENSE_POSITIONS = setOf(
    "DEF", "DL", "DE", "DT", "NT",
    "LB", "ILB", "OLB", "MLB",
    "DB", "CB", "S", "SS", "FS", "SAF"
)

val AMERICAN_SKILL_OFFENSE_POSITIONS = setOf("RB", "HB", "FB", "WR", "TE")

enum class AmericanFootballPosGroup(val label: String) {
    QB("Quarterback (QB)"),
    SKILL_OFFENSE("Ataque (RB / WR / TE)"),
    DEFENSE("Defensiva"),
    SPECIAL_OTHER("Equipos Especiales")
}

fun FeaturedPlayerSummary.americanPosGroup(): AmericanFootballPosGroup {
    val pos = position.trim().uppercase()
    return when {
        pos == "QB" -> AmericanFootballPosGroup.QB
        pos in AMERICAN_SKILL_OFFENSE_POSITIONS -> AmericanFootballPosGroup.SKILL_OFFENSE
        pos in AMERICAN_DEFENSE_POSITIONS -> AmericanFootballPosGroup.DEFENSE
        else -> {
            val allGames = recentMatches + listOfNotNull(currentMatchStats)
            val hasPass = seasonPassingYards > 0 || seasonPassAttempts > 0 ||
                allGames.any { it.passingYards > 0 || it.passAttempts > 0 }
            val hasSkill = seasonRushingYards > 0 || seasonReceivingYards > 0 || seasonReceptions > 0 ||
                allGames.any { it.rushingYards > 0 || it.receivingYards > 0 || it.receptions > 0 }
            val hasDef = seasonTackles > 0 || seasonSacks > 0.0 || seasonInterceptions > 0 ||
                allGames.any { it.tackles > 0 || it.sacks > 0.0 || it.interceptions > 0 }
            when {
                hasPass -> AmericanFootballPosGroup.QB
                hasSkill -> AmericanFootballPosGroup.SKILL_OFFENSE
                hasDef -> AmericanFootballPosGroup.DEFENSE
                else -> AmericanFootballPosGroup.SPECIAL_OTHER
            }
        }
    }
}

fun resolveAmericanPosGroup(
    position: String,
    line: PlayerMatchStatLine
): AmericanFootballPosGroup {
    val pos = position.trim().uppercase()
    return when {
        pos == "QB" -> AmericanFootballPosGroup.QB
        pos in AMERICAN_SKILL_OFFENSE_POSITIONS -> AmericanFootballPosGroup.SKILL_OFFENSE
        pos in AMERICAN_DEFENSE_POSITIONS -> AmericanFootballPosGroup.DEFENSE
        line.passingYards > 0 || line.passAttempts > 0 -> AmericanFootballPosGroup.QB
        line.rushingYards > 0 || line.receivingYards > 0 || line.receptions > 0 -> AmericanFootballPosGroup.SKILL_OFFENSE
        line.tackles > 0 || line.sacks > 0.0 || line.interceptions > 0 -> AmericanFootballPosGroup.DEFENSE
        else -> AmericanFootballPosGroup.SPECIAL_OTHER
    }
}

data class Top3DuelAiInsight(
    val duelIndex: Int,
    val homePlayerId: String = "",
    val awayPlayerId: String = "",
    val homeImpactProb: Int = 50,
    val awayImpactProb: Int = 50,
    val standoutBadge: String = "",
    val winningSide: String = "EVEN",
    val rationale: String = ""
)

data class Top3ComparisonAiResult(
    val summaryHeadline: String,
    val duels: List<Top3DuelAiInsight>,
    val isAiGenerated: Boolean = false
)

data class Top3PlayerPair(
    val duelIndex: Int,
    val homePlayer: FeaturedPlayerSummary,
    val awayPlayer: FeaturedPlayerSummary,
    val baselineInsight: Top3DuelAiInsight
)

@Immutable
data class LeagueTeamOption(
    val teamId: String,
    val name: String,
    val shortName: String,
    val logoUrl: String,
    val rank: Int = 0,
    val leagueSlug: String = ""
)

@Immutable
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

data class WatchedMatchTarget(
    val matchId: String,
    val leagueSlug: String,
    val sport: SportMode = SportMode.SOCCER,
    val homeName: String = "",
    val awayName: String = "",
    val dateEpochMs: Long = 0L,
    val localTimeDisplay: String = "",
    val lastKnownStatus: MatchStatus = MatchStatus.PRE
) {
    fun isImminentOrLive(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (lastKnownStatus == MatchStatus.POST) return false
        if (lastKnownStatus == MatchStatus.LIVE) return true
        if (dateEpochMs <= 0L) return false
        val msUntilStart = dateEpochMs - nowMs
        return msUntilStart <= 15L * 60L * 1000L && msUntilStart >= -4L * 60L * 60L * 1000L
    }

    fun isInLineupWatchWindow(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (lastKnownStatus != MatchStatus.PRE || dateEpochMs <= 0L) return false
        val msUntilStart = dateEpochMs - nowMs
        return msUntilStart in (-10L * 60L * 1000L)..(75L * 60L * 1000L)
    }
}

data class TeamAlertFilter(
    val notifyGoals: Boolean = true,
    val notifyLineup: Boolean = true,
    val notifyStartEnd: Boolean = true
)

@Immutable
data class AlertPreferences(
    val notificationsEnabled: Boolean = true,
    val notifyKickoff: Boolean = true,
    val notifyGoals: Boolean = true,
    val notifyRedCards: Boolean = true,
    val notifyLivePressure: Boolean = true,
    val pressureScopeAllLive: Boolean = false,
    val backgroundInstantAlerts: Boolean = true,
    val autoPinFavoriteLiveBar: Boolean = true,
    val favoriteTeamIds: Set<String> = emptySet(),
    val favoriteLeagueSlugs: Set<String> = emptySet(),
    val favoriteTeamsMeta: List<LeagueTeamOption> = emptyList(),
    val scheduledAlertMatchIds: Set<String> = emptySet(),
    val watchedMatchesMeta: List<WatchedMatchTarget> = emptyList(),
    val teamAlertFilters: Map<String, TeamAlertFilter> = emptyMap()
) {
    fun filterForTeam(teamId: String): TeamAlertFilter =
        teamAlertFilters[teamId] ?: TeamAlertFilter()
}

enum class PredictionSource(val label: String) {
    POISSON("Modelo Poisson"),
    GEMINI_AI("Análisis Gemini IA")
}

data class LeagueAccuracyStat(
    val leagueName: String,
    val evaluatedCount: Int,
    val hitsCount: Int,
    val hitRatePct: Int,
    val poissonEvaluated: Int = 0,
    val poissonHits: Int = 0,
    val poissonHitRatePct: Int = 0,
    val aiEvaluated: Int = 0,
    val aiHits: Int = 0,
    val aiHitRatePct: Int = 0,
    val over25HitRatePct: Int = 0,
    val bttsHitRatePct: Int = 0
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

@Immutable
data class MatchMarketOdds(
    val providerName: String = "",
    val homeMoneyline: String = "",
    val drawMoneyline: String = "",
    val awayMoneyline: String = "",
    val homeImpliedProbPct: Int? = null,
    val drawImpliedProbPct: Int? = null,
    val awayImpliedProbPct: Int? = null,
    val overUnderLine: Double? = null,
    val overOdds: String = "",
    val underOdds: String = "",
    val overImpliedProbPct: Int? = null,
    val underImpliedProbPct: Int? = null,
    val spreadDetails: String = "",
    val spreadValue: Double? = null,
    val homeSpreadOdds: String = "",
    val awaySpreadOdds: String = "",
    val homeSpreadImpliedProbPct: Int? = null,
    val awaySpreadImpliedProbPct: Int? = null
) {
    val has1X2Odds: Boolean
        get() = homeImpliedProbPct != null && awayImpliedProbPct != null

    val hasAnyData: Boolean
        get() = has1X2Odds || overUnderLine != null || spreadDetails.isNotBlank() || spreadValue != null
}

data class PenaltyShootoutKick(
    val round: Int,
    val teamId: String,
    val isHome: Boolean,
    val playerName: String,
    val scored: Boolean
)

@Immutable
data class PenaltyShootoutData(
    val homeScore: Int,
    val awayScore: Int,
    val homeKicks: List<PenaltyShootoutKick> = emptyList(),
    val awayKicks: List<PenaltyShootoutKick> = emptyList()
)

@Immutable
data class FootballMatch(
    val id: String,
    val leagueSlug: String,
    val leagueName: String,
    val dateIso: String,
    val dateEpochMs: Long = 0L,
    val localTimeDisplay: String,
    val localDateDisplay: String,
    val status: MatchStatus,
    val statusDetail: String,
    val clockDisplay: String,
    val currentMinute: Int,
    val venue: String,
    val isNeutralSite: Boolean = false,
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
    val spreadLine: String = "",
    val overUnderLine: String = "",
    val marketOdds: MatchMarketOdds? = null,
    val stageLabel: String = "",
    val isKnockoutStage: Boolean = false,
    val broadcastChannels: List<String> = emptyList(),
    val sport: SportMode = SportMode.SOCCER,
    val gridironSituation: GridironSituation? = null,
    val penaltyShootout: PenaltyShootoutData? = null
)

fun FootballMatch.formatBroadcastLabel(): String {
    val channels = broadcastChannels
        .map { it.trim() }
        .filter { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
        .distinct()
        .take(3)
    return if (channels.isEmpty()) "" else "📺 ${channels.joinToString(" / ")}"
}

fun FootballMatch.formatVenueWithOwnership(): String {
    val cleanVenue = venue.trim()
    val homeLabel = homeTeam.shortName.ifBlank { homeTeam.name }.trim()
    return when {
        cleanVenue.isNotBlank() && isNeutralSite -> "🏟️ $cleanVenue · Sede Neutral"
        cleanVenue.isNotBlank() && homeLabel.isNotBlank() -> "🏟️ $cleanVenue · Casa de $homeLabel"
        cleanVenue.isNotBlank() -> "🏟️ $cleanVenue"
        isNeutralSite -> "🏟️ Sede Neutral"
        else -> ""
    }
}

fun FootballMatch.formatVenueContextForAi(): String {
    val cleanVenue = venue.trim()
    val homeFull = homeTeam.name.ifBlank { homeTeam.shortName }.trim()
    val awayFull = awayTeam.name.ifBlank { awayTeam.shortName }.trim()
    return if (isNeutralSite) {
        val stadiumPart = if (cleanVenue.isNotBlank()) "$cleanVenue · " else ""
        "Estadio y localía: ${stadiumPart}SEDE NEUTRAL (ninguno de los dos equipos juega en su propia cancha; no hay ventaja tradicional de localía, aunque $homeFull figura administrativamente como local y $awayFull como visitante)."
    } else {
        val stadiumPart = if (cleanVenue.isNotBlank()) "$cleanVenue · Casa de $homeFull" else "Casa de $homeFull"
        "Estadio y localía: $stadiumPart ($homeFull juega en su propio estadio como local con factor cancha; $awayFull viaja como visitante)."
    }
}

fun TeamLineup?.hasConfirmedStarters(): Boolean =
    this != null && isConfirmedOfficial && players.any { it.isStarter }

fun FootballMatch.hasConfirmedLineups(): Boolean =
    homeLineup.hasConfirmedStarters() || awayLineup.hasConfirmedStarters()

fun FootballMatch.isInPreMatchLineupWindow(nowMs: Long = System.currentTimeMillis()): Boolean {
    if (status != MatchStatus.PRE || dateEpochMs <= 0L) return false
    val msUntilKickoff = dateEpochMs - nowMs
    return msUntilKickoff in (-45L * 60_000L)..(90L * 60_000L)
}

data class TeamRestInfo(
    val daysSinceLastMatch: Int,
    val isShortRest: Boolean,
    val lastMatchDateDisplay: String,
    val lastOpponentName: String,
    val lastCompetitionName: String
) {
    val badgeLabel: String
        get() = if (isShortRest) {
            "⚠️ Descanso corto (< 4 días)"
        } else {
            "Descanso: $daysSinceLastMatch días"
        }

    val detailLabel: String
        get() {
            val vsPart = if (lastOpponentName.isNotBlank()) " vs $lastOpponentName" else ""
            val datePart = if (lastMatchDateDisplay.isNotBlank()) " ($lastMatchDateDisplay)" else ""
            return if (isShortRest) {
                "$daysSinceLastMatch días desde último partido$vsPart$datePart · ⚠️ Descanso corto (< 4 días)"
            } else {
                "$daysSinceLastMatch días desde último partido$vsPart$datePart"
            }
        }
}

private fun localMidnightMillis(epochMs: Long): Long {
    val cal = Calendar.getInstance(TimeZone.getDefault()).apply {
        timeInMillis = epochMs
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return cal.timeInMillis
}

fun FootballMatch.computeRestInfo(isHome: Boolean): TeamRestInfo? {
    val form = if (isHome) homeRecentForm else awayRecentForm
    if (form == null) return null

    val targetEpochMs = dateEpochMs.takeIf { it > 0L }
        ?: LocalDateWindowHelper.parseUtcIsoToEpochMillis(dateIso)
        ?: return null

    val candidates = (form.matches + form.recentHomeMatches + form.recentAwayMatches)
        .distinctBy { it.eventId.ifBlank { "${it.dateIso}_${it.opponentName}" } }
        .mapNotNull { rm ->
            val epoch = LocalDateWindowHelper.parseUtcIsoToEpochMillis(rm.dateIso)
                ?: return@mapNotNull null
            if (epoch <= 0L || rm.eventId == id) return@mapNotNull null
            // Excluir el mismo encuentro u otros con menos de 6 horas de diferencia
            if (epoch >= targetEpochMs - 6L * 60L * 60L * 1000L) return@mapNotNull null
            epoch to rm
        }
        .sortedByDescending { it.first }

    val (lastEpochMs, lastMatch) = candidates.firstOrNull() ?: return null
    val targetMidnight = localMidnightMillis(targetEpochMs)
    val lastMidnight = localMidnightMillis(lastEpochMs)
    val diffDays = ((targetMidnight - lastMidnight).toDouble() / 86_400_000.0).roundToInt().coerceAtLeast(0)

    return TeamRestInfo(
        daysSinceLastMatch = diffDays,
        isShortRest = diffDays < 4,
        lastMatchDateDisplay = lastMatch.dateDisplay,
        lastOpponentName = lastMatch.opponentName,
        lastCompetitionName = lastMatch.competitionName
    )
}

fun FootballMatch.formatRestContextForAi(): String {
    val hName = homeTeam.shortName.ifBlank { homeTeam.name }
    val aName = awayTeam.shortName.ifBlank { awayTeam.name }
    val hRest = computeRestInfo(isHome = true)
    val aRest = computeRestInfo(isHome = false)
    if (hRest == null && aRest == null) return ""

    fun describe(name: String, info: TeamRestInfo?): String {
        if (info == null) return "$name: días de descanso previos no disponibles en el calendario reciente"
        val alert = if (info.isShortRest) {
            " ⚠️ DESCANSO CORTO (< 4 días: posible desgaste físico o rotación por doble jornada)"
        } else ""
        return "$name: ${info.daysSinceLastMatch} días de descanso (último juego vs ${info.lastOpponentName} el ${info.lastMatchDateDisplay.ifBlank { "N/D" }})$alert"
    }

    return "Días de descanso desde su último partido oficial -> ${describe(hName, hRest)} | ${describe(aName, aRest)}"
}

data class ConfirmedKeyStarter(
    val playerId: String,
    val playerName: String,
    val teamShortName: String,
    val isHome: Boolean,
    val position: String,
    val jersey: String,
    val headshotUrl: String,
    val seasonGoals: Int,
    val seasonAssists: Int,
    val seasonTouchdowns: Int,
    val passingYards: Int,
    val rushingYards: Int,
    val receivingYards: Int,
    val isAmericanFootball: Boolean,
    val isConfirmedStarter: Boolean = true
) {
    val statSummaryBadge: String
        get() = if (isAmericanFootball) {
            buildList {
                if (seasonTouchdowns > 0) add("$seasonTouchdowns TD")
                if (passingYards > 0) add("$passingYards Yd Pas")
                if (rushingYards > 0) add("$rushingYards Yd Terr")
                if (receivingYards > 0) add("$receivingYards Yd Rec")
            }.take(2).joinToString(" • ").ifBlank { if (isConfirmedStarter) "Titular" else "Líder" }
        } else {
            buildList {
                if (seasonGoals > 0) add("⚽ $seasonGoals G")
                if (seasonAssists > 0) add("🅰️ $seasonAssists A")
            }.joinToString(" • ").ifBlank { if (isConfirmedStarter) "Titular" else "Líder" }
        }
}

private fun normalizePersonName(raw: String): String {
    val decomposed = Normalizer.normalize(raw.trim().lowercase(Locale.US), Normalizer.Form.NFD)
    return decomposed
        .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        .replace(Regex("[^a-z0-9 ]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
}

fun FootballMatch.confirmedKeyStartersToWatch(maxPerTeam: Int = 3): List<ConfirmedKeyStarter> {
    val isAmerican = sport == SportMode.AMERICAN_FOOTBALL

    fun extractForSide(
        isHomeSide: Boolean,
        lineup: TeamLineup?,
        teamPlayers: List<FeaturedPlayerSummary>,
        teamShortName: String
    ): List<ConfirmedKeyStarter> {
        val pool = (teamPlayers + featuredPlayers.filter { it.isHome == isHomeSide })
            .distinctBy { it.id.ifBlank { normalizePersonName(it.name) } }

        val hasOfficialStarters = lineup.hasConfirmedStarters()
        if (hasOfficialStarters) {
            val starters = lineup!!.players.filter { it.isStarter }
            if (starters.isEmpty()) return emptyList()

            fun findMatchingPlayer(lp: LineupPlayer): FeaturedPlayerSummary? {
                val lpNorm = normalizePersonName(lp.name)
                val lpLast = lpNorm.split(" ").lastOrNull().orEmpty()
                val lpJersey = lp.jersey.trim()

                return pool.firstOrNull { fp ->
                    normalizePersonName(fp.name) == lpNorm ||
                        normalizePersonName(fp.shortName) == lpNorm
                } ?: pool.firstOrNull { fp ->
                    lpJersey.isNotBlank() && fp.jersey.trim() == lpJersey &&
                        lpLast.length >= 3 &&
                        (lpLast in normalizePersonName(fp.name) || lpLast in normalizePersonName(fp.shortName))
                } ?: pool.firstOrNull { fp ->
                    val fpNorm = normalizePersonName(fp.name)
                    lpLast.length >= 4 && lpNorm.length >= 4 &&
                        (fpNorm.endsWith(" $lpLast") || lpNorm in fpNorm || fpNorm in lpNorm)
                }
            }

            val enriched = starters.mapNotNull { lp ->
                val fp = findMatchingPlayer(lp)
                val recentGoals = fp?.recentMatches?.sumOf { it.goals } ?: 0
                val recentAssists = fp?.recentMatches?.sumOf { it.assists } ?: 0
                val recentTds = fp?.recentMatches?.sumOf { it.touchdowns } ?: 0

                val goals = maxOf(fp?.seasonGoals ?: 0, recentGoals)
                val assists = maxOf(fp?.seasonAssists ?: 0, recentAssists)
                val tds = maxOf(fp?.seasonTouchdowns ?: 0, recentTds)
                val passYds = fp?.seasonPassingYards ?: 0
                val rushYds = fp?.seasonRushingYards ?: 0
                val recYds = fp?.seasonReceivingYards ?: 0

                val hasProduction = if (isAmerican) {
                    tds > 0 || passYds > 0 || rushYds > 0 || recYds > 0
                } else {
                    goals > 0 || assists > 0
                }
                if (!hasProduction) return@mapNotNull null

                val scoreWeight = if (isAmerican) {
                    tds * 100.0 + passYds * 0.08 + rushYds * 0.14 + recYds * 0.14
                } else {
                    goals * 3.0 + assists * 2.0 + (fp?.seasonShotsOnTarget ?: 0) * 0.15
                }

                scoreWeight to ConfirmedKeyStarter(
                    playerId = fp?.id?.takeIf { it.isNotBlank() } ?: "${teamShortName}_${lp.name}",
                    playerName = fp?.shortName?.takeIf { it.isNotBlank() } ?: lp.name,
                    teamShortName = teamShortName,
                    isHome = isHomeSide,
                    position = fp?.position?.takeIf { it.isNotBlank() } ?: lp.position,
                    jersey = lp.jersey.ifBlank { fp?.jersey.orEmpty() },
                    headshotUrl = fp?.headshotUrl.orEmpty(),
                    seasonGoals = goals,
                    seasonAssists = assists,
                    seasonTouchdowns = tds,
                    passingYards = passYds,
                    rushingYards = rushYds,
                    receivingYards = recYds,
                    isAmericanFootball = isAmerican,
                    isConfirmedStarter = true
                )
            }

            return enriched
                .sortedByDescending { it.first }
                .distinctBy { normalizePersonName(it.second.playerName) }
                .take(maxPerTeam)
                .map { it.second }
        }

        // Pre-partido antes de confirmarse el XI: mostrar líderes reales de goleo/asistencias/yardas de ESPN
        val fallbackLeaders = pool.mapNotNull { fp ->
            val recentGoals = fp.recentMatches.sumOf { it.goals }
            val recentAssists = fp.recentMatches.sumOf { it.assists }
            val recentTds = fp.recentMatches.sumOf { it.touchdowns }

            val goals = maxOf(fp.seasonGoals, recentGoals)
            val assists = maxOf(fp.seasonAssists, recentAssists)
            val tds = maxOf(fp.seasonTouchdowns, recentTds)
            val passYds = fp.seasonPassingYards
            val rushYds = fp.seasonRushingYards
            val recYds = fp.seasonReceivingYards

            val hasProduction = if (isAmerican) {
                tds > 0 || passYds > 0 || rushYds > 0 || recYds > 0
            } else {
                goals > 0 || assists > 0
            }
            if (!hasProduction) return@mapNotNull null

            val scoreWeight = if (isAmerican) {
                tds * 100.0 + passYds * 0.08 + rushYds * 0.14 + recYds * 0.14
            } else {
                goals * 3.0 + assists * 2.0 + fp.seasonShotsOnTarget * 0.15
            }

            scoreWeight to ConfirmedKeyStarter(
                playerId = fp.id.ifBlank { "${teamShortName}_${fp.name}" },
                playerName = fp.shortName.ifBlank { fp.name },
                teamShortName = teamShortName,
                isHome = isHomeSide,
                position = fp.position,
                jersey = fp.jersey,
                headshotUrl = fp.headshotUrl,
                seasonGoals = goals,
                seasonAssists = assists,
                seasonTouchdowns = tds,
                passingYards = passYds,
                rushingYards = rushYds,
                receivingYards = recYds,
                isAmericanFootball = isAmerican,
                isConfirmedStarter = false
            )
        }

        return fallbackLeaders
            .sortedByDescending { it.first }
            .distinctBy { normalizePersonName(it.second.playerName) }
            .take(maxPerTeam)
            .map { it.second }
    }

    val homeKey = extractForSide(
        isHomeSide = true,
        lineup = homeLineup,
        teamPlayers = homePlayers,
        teamShortName = homeTeam.shortName.ifBlank { homeTeam.name }
    )
    val awayKey = extractForSide(
        isHomeSide = false,
        lineup = awayLineup,
        teamPlayers = awayPlayers,
        teamShortName = awayTeam.shortName.ifBlank { awayTeam.name }
    )

    // Intercalar local y visita para mostrar figuras de ambos equipos en la fila horizontal
    val merged = mutableListOf<ConfirmedKeyStarter>()
    val maxLen = maxOf(homeKey.size, awayKey.size)
    for (i in 0 until maxLen) {
        homeKey.getOrNull(i)?.let { merged.add(it) }
        awayKey.getOrNull(i)?.let { merged.add(it) }
    }
    return merged
}

fun FootballMatch.formatKeyStartersForAi(): String {
    val starters = confirmedKeyStartersToWatch(maxPerTeam = 3)
    if (starters.isEmpty()) return ""
    val headerLabel = if (starters.any { it.isConfirmedStarter }) {
        "Jugadores clave titulares confirmados (líderes de goleo/asistencias)"
    } else {
        "Líderes estadísticos de ESPN (XI titular aún por confirmar)"
    }
    return "$headerLabel: " +
        starters.joinToString("; ") { s ->
            val statusTag = if (s.isConfirmedStarter) "Titular" else "Líder"
            "${s.playerName} [${s.teamShortName} · ${s.position.ifBlank { "JUG" }} · $statusTag]: ${s.statSummaryBadge}"
        }
}

@Immutable
data class MatchCardKeyEvent(
    val displayText: String,
    val isRedCard: Boolean,
    val isHome: Boolean,
    val minuteValue: Int
)

fun FootballMatch.latestLiveGoalHighlight(): String? {
    if (sport == SportMode.AMERICAN_FOOTBALL || events.isEmpty()) return null
    val goalKinds = setOf(
        EventKind.GOAL,
        EventKind.PENALTY_GOAL,
        EventKind.OWN_GOAL
    )
    val latestGoal = events
        .asSequence()
        .filter { it.kind in goalKinds }
        .sortedWith(
            compareBy<MatchEvent>(
                { it.minuteValue },
                { it.id.substringAfter("det_").substringBefore("_").toIntOrNull() ?: Int.MAX_VALUE }
            )
        )
        .lastOrNull()
        ?: return null

    val shortPlayer = formatCompactEventPlayerName(
        rawName = latestGoal.playerName,
        fallback = "Gol"
    )
    val minLabel = latestGoal.minuteDisplay.trim().let { rawMin ->
        when {
            rawMin.isNotBlank() && rawMin.contains("'") -> rawMin
            rawMin.isNotBlank() && rawMin.all { it.isDigit() || it == '+' } -> "$rawMin'"
            rawMin.isNotBlank() -> rawMin
            latestGoal.minuteValue > 0 -> "${latestGoal.minuteValue}'"
            else -> ""
        }
    }
    val suffix = when (latestGoal.kind) {
        EventKind.PENALTY_GOAL -> " (P)"
        EventKind.OWN_GOAL -> " (AG)"
        else -> ""
    }
    val isHomeSide = when {
        latestGoal.teamId.isNotBlank() && homeTeam.id.isNotBlank() && latestGoal.teamId == homeTeam.id -> true
        latestGoal.teamId.isNotBlank() && awayTeam.id.isNotBlank() && latestGoal.teamId == awayTeam.id -> false
        else -> latestGoal.isHome
    }
    val sideTeam = if (isHomeSide) homeTeam else awayTeam
    val teamAbbr = sideTeam.abbreviation
        .trim()
        .ifBlank {
            sideTeam.shortName
                .trim()
                .replace(Regex("[^A-Za-z0-9]"), "")
                .take(3)
                .uppercase(Locale.US)
        }
        .ifBlank { if (isHomeSide) "LOC" else "VIS" }

    return buildString {
        append("⚡ Gol: ")
        append(shortPlayer)
        if (minLabel.isNotBlank()) {
            append(" ")
            append(minLabel)
        }
        append(suffix)
        append(" (")
        append(teamAbbr)
        append(")")
    }
}

@Immutable
data class TeamSeparatedCardHighlights(
    val homeLineText: String = "",
    val homeHasRedCard: Boolean = false,
    val awayLineText: String = "",
    val awayHasRedCard: Boolean = false
) {
    val hasAny: Boolean
        get() = homeLineText.isNotBlank() || awayLineText.isNotBlank()
}

private data class RawCardEventItem(
    val playerShort: String,
    val minLabel: String,
    val suffix: String,
    val isRedCard: Boolean,
    val isHomeSide: Boolean,
    val minuteValue: Int
)

fun FootballMatch.separatedCardHighlights(): TeamSeparatedCardHighlights {
    if (sport == SportMode.AMERICAN_FOOTBALL || events.isEmpty()) {
        return TeamSeparatedCardHighlights()
    }
    val relevantKinds = setOf(
        EventKind.GOAL,
        EventKind.PENALTY_GOAL,
        EventKind.OWN_GOAL,
        EventKind.RED_CARD
    )
    val items = events
        .asSequence()
        .filter { it.kind in relevantKinds }
        .sortedWith(compareBy<MatchEvent> { it.minuteValue }.thenBy { it.id })
        .distinctBy { ev ->
            Triple(
                ev.kind == EventKind.RED_CARD,
                ev.minuteValue,
                (if (ev.teamId.isNotBlank()) ev.teamId else ev.isHome.toString()) to ev.playerName.trim().lowercase()
            )
        }
        .map { ev ->
            val shortPlayer = formatCompactEventPlayerName(
                rawName = ev.playerName,
                fallback = if (ev.kind == EventKind.RED_CARD) "Expulsión" else "Gol"
            )
            val minLabel = ev.minuteDisplay.trim().let { rawMin ->
                when {
                    rawMin.isNotBlank() && rawMin.contains("'") -> rawMin
                    rawMin.isNotBlank() && rawMin.all { it.isDigit() || it == '+' } -> "$rawMin'"
                    rawMin.isNotBlank() -> rawMin
                    ev.minuteValue > 0 -> "${ev.minuteValue}'"
                    else -> ""
                }
            }
            val suffix = when (ev.kind) {
                EventKind.PENALTY_GOAL -> " (P)"
                EventKind.OWN_GOAL -> " (AG)"
                else -> ""
            }
            val isHomeSide = when {
                ev.teamId.isNotBlank() && homeTeam.id.isNotBlank() && ev.teamId == homeTeam.id -> true
                ev.teamId.isNotBlank() && awayTeam.id.isNotBlank() && ev.teamId == awayTeam.id -> false
                else -> ev.isHome
            }
            RawCardEventItem(
                playerShort = shortPlayer,
                minLabel = minLabel,
                suffix = suffix,
                isRedCard = ev.kind == EventKind.RED_CARD,
                isHomeSide = isHomeSide,
                minuteValue = ev.minuteValue
            )
        }
        .toList()

    fun formatTeamLine(teamLabel: String, teamItems: List<RawCardEventItem>): Pair<String, Boolean> {
        if (teamItems.isEmpty()) return "" to false
        val goalItems = teamItems.filter { !it.isRedCard }
        val redItems = teamItems.filter { it.isRedCard }

        // Agrupar goles del mismo jugador para ahorrar espacio sin cortar apellidos (ej. Mbappé 14', 68')
        val groupedGoals = linkedMapOf<String, MutableList<String>>()
        goalItems.forEach { g ->
            val timePart = buildString {
                if (g.minLabel.isNotBlank()) append(g.minLabel)
                append(g.suffix)
            }
            groupedGoals.getOrPut(g.playerShort) { mutableListOf() }.apply {
                if (timePart.isNotBlank()) add(timePart)
            }
        }
        val goalEntries = groupedGoals.entries.map { (player, mins) ->
            if (mins.isNotEmpty()) "$player ${mins.joinToString(", ")}" else player
        }
        val maxScorers = 3
        val visibleGoals = goalEntries.take(maxScorers)
        val extraGoalsCount = (goalEntries.size - maxScorers).coerceAtLeast(0)
        val goalsText = buildString {
            append(visibleGoals.joinToString(" · "))
            if (extraGoalsCount > 0) append(" (+$extraGoalsCount)")
        }

        val redText = redItems.take(2).joinToString(" · ") { r ->
            if (r.minLabel.isNotBlank()) "${r.playerShort} ${r.minLabel}" else r.playerShort
        }

        val line = buildString {
            when {
                goalsText.isNotBlank() && redText.isNotBlank() -> {
                    append("⚽ ")
                    append(teamLabel)
                    append(": ")
                    append(goalsText)
                    append("  🟥 ")
                    append(redText)
                }
                goalsText.isNotBlank() -> {
                    append("⚽ ")
                    append(teamLabel)
                    append(": ")
                    append(goalsText)
                }
                else -> {
                    append("🟥 ")
                    append(teamLabel)
                    append(": ")
                    append(redText)
                }
            }
        }
        return line to redItems.isNotEmpty()
    }

    val homeLabel = homeTeam.shortName.ifBlank { homeTeam.abbreviation.ifBlank { "Local" } }
    val awayLabel = awayTeam.shortName.ifBlank { awayTeam.abbreviation.ifBlank { "Visita" } }
    val (homeLine, homeHasRed) = formatTeamLine(homeLabel, items.filter { it.isHomeSide })
    val (awayLine, awayHasRed) = formatTeamLine(awayLabel, items.filter { !it.isHomeSide })

    return TeamSeparatedCardHighlights(
        homeLineText = homeLine,
        homeHasRedCard = homeHasRed,
        awayLineText = awayLine,
        awayHasRedCard = awayHasRed
    )
}

fun FootballMatch.cardGoalAndRedCardHighlights(): List<MatchCardKeyEvent> {
    if (sport == SportMode.AMERICAN_FOOTBALL || events.isEmpty()) return emptyList()
    val relevantKinds = setOf(
        EventKind.GOAL,
        EventKind.PENALTY_GOAL,
        EventKind.OWN_GOAL,
        EventKind.RED_CARD
    )
    return events
        .asSequence()
        .filter { it.kind in relevantKinds }
        .sortedWith(compareBy<MatchEvent> { it.minuteValue }.thenBy { it.id })
        .distinctBy { ev ->
            Triple(
                ev.kind == EventKind.RED_CARD,
                ev.minuteValue,
                ev.isHome to ev.playerName.trim().lowercase()
            )
        }
        .map { ev ->
            val shortPlayer = formatCompactEventPlayerName(
                rawName = ev.playerName,
                fallback = if (ev.kind == EventKind.RED_CARD) "Expulsión" else "Gol"
            )
            val minLabel = ev.minuteDisplay.trim().let { rawMin ->
                when {
                    rawMin.isNotBlank() && rawMin.contains("'") -> rawMin
                    rawMin.isNotBlank() && rawMin.all { it.isDigit() || it == '+' } -> "$rawMin'"
                    rawMin.isNotBlank() -> rawMin
                    ev.minuteValue > 0 -> "${ev.minuteValue}'"
                    else -> ""
                }
            }
            val suffix = when (ev.kind) {
                EventKind.PENALTY_GOAL -> " (P)"
                EventKind.OWN_GOAL -> " (AG)"
                else -> ""
            }
            val icon = if (ev.kind == EventKind.RED_CARD) "🟥" else "⚽"
            val isHomeSide = when {
                ev.teamId.isNotBlank() && homeTeam.id.isNotBlank() && ev.teamId == homeTeam.id -> true
                ev.teamId.isNotBlank() && awayTeam.id.isNotBlank() && ev.teamId == awayTeam.id -> false
                else -> ev.isHome
            }
            val label = buildString {
                append(icon)
                append(" ")
                append(shortPlayer)
                if (minLabel.isNotBlank()) {
                    append(" ")
                    append(minLabel)
                }
                append(suffix)
            }
            MatchCardKeyEvent(
                displayText = label,
                isRedCard = ev.kind == EventKind.RED_CARD,
                isHome = isHomeSide,
                minuteValue = ev.minuteValue
            )
        }
        .toList()
}

private fun formatCompactEventPlayerName(rawName: String, fallback: String): String {
    val clean = rawName.trim()
    if (clean.isBlank()) return fallback
    val parts = clean.split(Regex("\\s+")).filter { it.isNotBlank() }
    if (parts.size <= 1) return clean

    val last = parts.last()
    val prev = parts[parts.lastIndex - 1]
    val prevLower = prev.lowercase(Locale.US).trimEnd('.')
    val surnameParticles = setOf(
        "de", "del", "da", "do", "dos", "das", "di", "van", "von",
        "la", "le", "el", "al", "ben", "mc", "mac", "st", "san"
    )
    return when {
        parts.first().endsWith(".") || parts.first().length <= 2 -> {
            if (parts.size >= 3 && prevLower in surnameParticles) "$prev $last" else last
        }
        last.equals("Jr.", ignoreCase = true) ||
            last.equals("Jr", ignoreCase = true) ||
            last.equals("Sr.", ignoreCase = true) ||
            last.equals("Sr", ignoreCase = true) ||
            last.equals("II", ignoreCase = true) ||
            last.equals("III", ignoreCase = true) -> "$prev $last"
        prevLower in surnameParticles -> "$prev $last"
        else -> last
    }
}

data class AiMatchAnalysis(
    val headline: String,
    val recommendedPick: String,
    val confidenceLevel: String,
    val confidenceJustification: String = "",
    val calibratedHomeWinProb: Int = 0,
    val calibratedDrawProb: Int = 0,
    val calibratedAwayWinProb: Int = 0,
    val calibratedOver25Prob: Int = 0,
    val calibratedUnder25Prob: Int = 0,
    val calibratedBttsProb: Int = 0,
    val offensiveDefensiveDiff: String = "",
    val injuriesImpactNote: String = "",
    val goalsCornersTrendNote: String = "",
    val projectedScore: String,
    val expectedCorners: String = "",
    val expectedFouls: String = "",
    val tacticalSummary: String,
    val keyFactors: List<String>,
    val detectedKeyNewsFactors: List<String> = emptyList(),
    val marketSuggestions: List<String>,
    val riskWarning: String,
    val liveMomentumNote: String,
    val isPostMatchReview: Boolean = false,
    val postMatchExecutivePoints: List<String> = emptyList()
)

data class AiPlayerProjection(
    val headline: String,
    val projectedStatLine: String,
    val propSuggestion: String,
    val confidenceLevel: String,
    val analysisSummary: String,
    val keySignals: List<String>,
    val riskNote: String
)

enum class BettingMarketOption(
    val label: String,
    val shortLabel: String,
    val sportScope: SportMode? = null
) {
    HOME_WIN("Gana Local (1)", "1 (Local)"),
    DRAW("Empate (X)", "X (Empate)", SportMode.SOCCER),
    AWAY_WIN("Gana Visita (2)", "2 (Visita)"),
    DOUBLE_1X("Doble Oportunidad 1X", "1X", SportMode.SOCCER),
    DOUBLE_X2("Doble Oportunidad X2", "X2", SportMode.SOCCER),
    DNB_HOME("Local Sin Empate (DNB)", "DNB Local", SportMode.SOCCER),
    DNB_AWAY("Visita Sin Empate (DNB)", "DNB Visita", SportMode.SOCCER),
    OVER_15("Más de 1.5 Goles", "+1.5 Goles", SportMode.SOCCER),
    OVER_25("Más de 2.5 Goles", "+2.5 Goles", SportMode.SOCCER),
    UNDER_25("Menos de 2.5 Goles", "-2.5 Goles", SportMode.SOCCER),
    OVER_35("Más de 3.5 Goles", "+3.5 Goles", SportMode.SOCCER),
    BTTS_YES("Ambos Equipos Marcan (Sí)", "BTTS Sí", SportMode.SOCCER),
    HT_OVER_05("1.ª Mitad +0.5 Goles", "1T +0.5", SportMode.SOCCER),
    AH_HOME_MINUS_15("Hándicap Local -1.5", "AH Loc -1.5", SportMode.SOCCER),
    AH_AWAY_MINUS_15("Hándicap Visita -1.5", "AH Vis -1.5", SportMode.SOCCER),
    CORNERS_OVER_85("Más de 8.5 Córners", "+8.5 Córners", SportMode.SOCCER),
    CORNERS_OVER_95("Más de 9.5 Córners", "+9.5 Córners", SportMode.SOCCER),
    NFL_SPREAD_HOME_35("Spread Local -3.5 Pts", "Loc -3.5", SportMode.AMERICAN_FOOTBALL),
    NFL_SPREAD_AWAY_35("Spread Visita -3.5 Pts", "Vis -3.5", SportMode.AMERICAN_FOOTBALL),
    NFL_SPREAD_HOME_PLUS_35("Hándicap Local +3.5 Pts", "Loc +3.5", SportMode.AMERICAN_FOOTBALL),
    NFL_SPREAD_AWAY_PLUS_35("Hándicap Visita +3.5 Pts", "Vis +3.5", SportMode.AMERICAN_FOOTBALL),
    NFL_TOTAL_OVER_415("Más de 41.5 Puntos", "+41.5 Pts", SportMode.AMERICAN_FOOTBALL),
    NFL_TOTAL_OVER_445("Más de 44.5 Puntos", "+44.5 Pts", SportMode.AMERICAN_FOOTBALL),
    NFL_TOTAL_UNDER_445("Menos de 44.5 Puntos", "-44.5 Pts", SportMode.AMERICAN_FOOTBALL),
    NFL_TOTAL_OVER_485("Más de 48.5 Puntos", "+48.5 Pts", SportMode.AMERICAN_FOOTBALL),
    NFL_1H_OVER_215("1.ª Mitad +21.5 Puntos", "1T +21.5", SportMode.AMERICAN_FOOTBALL);

    companion object {
        fun optionsForSport(sport: SportMode): List<BettingMarketOption> =
            entries.filter { it.sportScope == null || it.sportScope == sport }
    }
}

fun MatchPrediction.probabilityFor(market: BettingMarketOption): Int = when (market) {
    BettingMarketOption.HOME_WIN -> homeWinProb
    BettingMarketOption.DRAW -> drawProb
    BettingMarketOption.AWAY_WIN -> awayWinProb
    BettingMarketOption.DOUBLE_1X -> doubleChance1X
    BettingMarketOption.DOUBLE_X2 -> doubleChanceX2
    BettingMarketOption.DNB_HOME -> expandedMarkets.ahHomeDnbProb
    BettingMarketOption.DNB_AWAY -> expandedMarkets.ahAwayDnbProb
    BettingMarketOption.OVER_15 -> expandedMarkets.over15Prob
    BettingMarketOption.OVER_25 -> over25Prob
    BettingMarketOption.UNDER_25 -> expandedMarkets.under25Prob
    BettingMarketOption.OVER_35 -> expandedMarkets.over35Prob
    BettingMarketOption.BTTS_YES -> bttsProb
    BettingMarketOption.HT_OVER_05 -> expandedMarkets.htOver05Prob
    BettingMarketOption.AH_HOME_MINUS_15 -> expandedMarkets.ahHomeMinus15Prob
    BettingMarketOption.AH_AWAY_MINUS_15 -> expandedMarkets.ahAwayMinus15Prob
    BettingMarketOption.CORNERS_OVER_85 -> expandedMarkets.cornersOver85Prob
    BettingMarketOption.CORNERS_OVER_95 -> expandedMarkets.cornersOver95Prob
    BettingMarketOption.NFL_SPREAD_HOME_35 -> expandedMarkets.nflSpreadHomeMinus35Prob
    BettingMarketOption.NFL_SPREAD_AWAY_35 -> expandedMarkets.nflSpreadAwayMinus35Prob
    BettingMarketOption.NFL_SPREAD_HOME_PLUS_35 -> expandedMarkets.nflSpreadHomePlus35Prob
    BettingMarketOption.NFL_SPREAD_AWAY_PLUS_35 -> expandedMarkets.nflSpreadAwayPlus35Prob
    BettingMarketOption.NFL_TOTAL_OVER_415 -> expandedMarkets.nflTotalOver415Prob
    BettingMarketOption.NFL_TOTAL_OVER_445 -> expandedMarkets.nflTotalOver445Prob
    BettingMarketOption.NFL_TOTAL_UNDER_445 -> expandedMarkets.nflTotalUnder445Prob
    BettingMarketOption.NFL_TOTAL_OVER_485 -> expandedMarkets.nflTotalOver485Prob
    BettingMarketOption.NFL_1H_OVER_215 -> expandedMarkets.nflFirstHalfOver215Prob
}

data class ParlayLeg(
    val id: String,
    val matchId: String,
    val leagueSlug: String,
    val leagueName: String,
    val homeName: String,
    val awayName: String,
    val matchTimeDisplay: String,
    val market: BettingMarketOption,
    val modelProbPct: Int,
    val bookmakerOdd: Double
)

data class MatchChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val timestampDisplay: String = "",
    val isStreaming: Boolean = false
)

data class WhatIfSimulationResult(
    val scenarioTitle: String,
    val scenarioDescription: String,
    val homeWinProb: Int,
    val drawProb: Int,
    val awayWinProb: Int,
    val expectedHomeScore: Double,
    val expectedAwayScore: Double,
    val overProb: Int,
    val secondaryMarketProb: Int,
    val adjustedScoreline: String,
    val adjustedPick: String,
    val confidenceLabel: String,
    val impactSummary: String,
    val keyShifts: List<String>
)

data class TeamScheduledFixture(
    val eventId: String,
    val leagueSlug: String,
    val leagueName: String,
    val dateIso: String,
    val dateEpochMs: Long,
    val localDateDisplay: String,
    val localTimeDisplay: String,
    val homeTeamId: String,
    val homeTeamName: String,
    val homeTeamLogo: String,
    val awayTeamId: String,
    val awayTeamName: String,
    val awayTeamLogo: String,
    val isHome: Boolean,
    val isLive: Boolean = false,
    val liveScoreDisplay: String = "",
    val stageLabel: String = "",
    val matchRef: FootballMatch? = null
)

data class FavoriteTeamCalendarData(
    val team: LeagueTeamOption,
    val upcomingMatches: List<TeamScheduledFixture> = emptyList(),
    val recentMatches: List<RecentTeamMatch> = emptyList(),
    val streakDisplay: String = "",
    val avgGoalsFor: Double = 0.0,
    val avgGoalsAgainst: Double = 0.0,
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

data class FavoriteTeamAiSummary(
    val headline: String,
    val formMomentumBadge: String,
    val summary: String,
    val nextMatchOutlook: String,
    val keyDataPoint: String
)

data class LiveTacticalPulseResult(
    val headline: String,
    val bullets: List<String>,
    val generatedAtMinute: String = "",
    val generatedAtTime: String = ""
)

@Immutable
data class LiveMomentumMetrics(
    val homePushPct: Int,
    val awayPushPct: Int,
    val isHomeHighPressure: Boolean,
    val isAwayHighPressure: Boolean,
    val dominantAbbr: String,
    val dominantShortName: String = dominantAbbr,
    val homePossessionPct: Int,
    val awayPossessionPct: Int,
    val homeShotsOnTarget: Int,
    val awayShotsOnTarget: Int,
    val homeCorners: Int,
    val awayCorners: Int,
    val homeRecentAttacks: Int = 0,
    val awayRecentAttacks: Int = 0,
    val homeTotalYards: Int = 0,
    val awayTotalYards: Int = 0,
    val homeFirstDowns: Int = 0,
    val awayFirstDowns: Int = 0,
    val isAmericanFootball: Boolean = false,
    val hasLiveTelemetry: Boolean = false
) {
    val hasHighPressure: Boolean get() = isHomeHighPressure || isAwayHighPressure
}

object LiveMomentumCalculator {
    fun calculate(match: FootballMatch): LiveMomentumMetrics {
        val homeDisplay = match.homeTeam.shortName.ifBlank { match.homeTeam.abbreviation }
        val awayDisplay = match.awayTeam.shortName.ifBlank { match.awayTeam.abbreviation }

        if (match.sport == SportMode.AMERICAN_FOOTBALL) {
            val hYds = match.stats.firstOrNull { it.key == "totalYards" }?.homeValue ?: 0f
            val aYds = match.stats.firstOrNull { it.key == "totalYards" }?.awayValue ?: 0f
            val hFd = match.stats.firstOrNull { it.key == "firstDowns" }?.homeValue ?: 0f
            val aFd = match.stats.firstOrNull { it.key == "firstDowns" }?.awayValue ?: 0f
            val possStat = match.stats.firstOrNull { it.key == "possessionTime" || it.key == "possessionPct" }
            val hPossRaw = possStat?.homeValue ?: 50f
            val aPossRaw = possStat?.awayValue ?: 50f
            val redZoneBoost = when {
                match.gridironSituation?.isRedZone == true && match.gridironSituation.possessionIsHome -> 0.12f
                match.gridironSituation?.isRedZone == true && !match.gridironSituation.possessionIsHome -> -0.12f
                else -> 0f
            }

            val hasTelemetry = (hYds + aYds > 0f || hFd + aFd > 0f || possStat != null || match.gridironSituation?.isRedZone == true)
            val totalYds = hYds + aYds
            val totalFd = hFd + aFd
            val totalPoss = hPossRaw + aPossRaw
            val ydsShare = if (totalYds > 0f) hYds / totalYds else 0.5f
            val fdShare = if (totalFd > 0f) hFd / totalFd else ydsShare
            val possShare = if (totalPoss > 0f) hPossRaw / totalPoss else ydsShare

            val weighted = (0.45f * ydsShare + 0.35f * fdShare + 0.20f * possShare + redZoneBoost).coerceIn(0.08f, 0.92f)
            val homePush = kotlin.math.round(weighted * 100f).toInt().coerceIn(8, 92)
            val awayPush = 100 - homePush
            val homePossPct = if (totalPoss > 0f) kotlin.math.round((hPossRaw / totalPoss) * 100f).toInt().coerceIn(1, 99) else 50
            val awayPossPct = 100 - homePossPct
            val homeHigh = hasTelemetry && homePush >= 64
            val awayHigh = hasTelemetry && awayPush >= 64

            return LiveMomentumMetrics(
                homePushPct = homePush,
                awayPushPct = awayPush,
                isHomeHighPressure = homeHigh,
                isAwayHighPressure = awayHigh,
                dominantAbbr = if (homePush >= awayPush) match.homeTeam.abbreviation else match.awayTeam.abbreviation,
                dominantShortName = if (homePush >= awayPush) homeDisplay else awayDisplay,
                homePossessionPct = homePossPct,
                awayPossessionPct = awayPossPct,
                homeShotsOnTarget = 0,
                awayShotsOnTarget = 0,
                homeCorners = 0,
                awayCorners = 0,
                homeTotalYards = hYds.toInt(),
                awayTotalYards = aYds.toInt(),
                homeFirstDowns = hFd.toInt(),
                awayFirstDowns = aFd.toInt(),
                isAmericanFootball = true,
                hasLiveTelemetry = hasTelemetry
            )
        }

        val possStat = match.stats.firstOrNull { it.key == "possessionPct" }
        val hPoss = possStat?.homeValue ?: 50f
        val aPoss = possStat?.awayValue ?: 50f
        val sotStat = match.stats.firstOrNull { it.key == "shotsOnTarget" }
            ?: match.stats.firstOrNull { it.key == "totalShots" }
        val hSot = sotStat?.homeValue ?: 0f
        val aSot = sotStat?.awayValue ?: 0f
        val cornersStat = match.stats.firstOrNull { it.key == "wonCorners" }
        val hCorners = cornersStat?.homeValue ?: 0f
        val aCorners = cornersStat?.awayValue ?: 0f

        // Compare recent attacking plays (shots, corners, goals within last ~15' or last 6 attacking events)
        val attackKinds = setOf(EventKind.SHOT, EventKind.CORNER, EventKind.GOAL, EventKind.PENALTY_GOAL)
        val attackEvents = match.events.filter { it.kind in attackKinds }
        val windowStartMin = (match.currentMinute - 15).coerceAtLeast(0)
        val recentWindowEvents = if (match.currentMinute > 0) {
            attackEvents.filter { it.minuteValue >= windowStartMin }.ifEmpty { attackEvents.take(6) }
        } else {
            attackEvents.take(6)
        }
        val homeRecentAttacks = recentWindowEvents.count { it.isHome }
        val awayRecentAttacks = recentWindowEvents.count { !it.isHome }
        val totalRecentAttacks = homeRecentAttacks + awayRecentAttacks

        val hasTelemetry = (possStat != null || hSot + aSot > 0f || hCorners + aCorners > 0f || totalRecentAttacks > 0)
        val totalPoss = (hPoss + aPoss).coerceAtLeast(1f)
        val possShare = (hPoss / totalPoss).coerceIn(0f, 1f)
        val totalSot = hSot + aSot
        val sotShare = if (totalSot > 0f) (hSot / totalSot).coerceIn(0f, 1f) else possShare
        val totalCorners = hCorners + aCorners
        val cornerShare = if (totalCorners > 0f) (hCorners / totalCorners).coerceIn(0f, 1f) else sotShare
        val recentAttackShare = if (totalRecentAttacks > 0) {
            (homeRecentAttacks.toFloat() / totalRecentAttacks.toFloat()).coerceIn(0f, 1f)
        } else {
            sotShare
        }

        val rawHome = (
            0.40f * sotShare +
                0.25f * recentAttackShare +
                0.20f * possShare +
                0.15f * cornerShare
            ).coerceIn(0.08f, 0.92f)
        val homePush = kotlin.math.round(rawHome * 100f).toInt().coerceIn(8, 92)
        val awayPush = 100 - homePush

        val sotDiff = hSot - aSot
        val recentDiff = homeRecentAttacks - awayRecentAttacks
        val homeHigh = hasTelemetry && (
            homePush >= 64 || (homePush >= 59 && (sotDiff >= 2f || recentDiff >= 2))
            )
        val awayHigh = hasTelemetry && !homeHigh && (
            awayPush >= 64 || (awayPush >= 59 && (-sotDiff >= 2f || -recentDiff >= 2))
            )

        val (unifiedHomePoss, unifiedAwayPoss) = match.unifiedPossessionPct()
        return LiveMomentumMetrics(
            homePushPct = homePush,
            awayPushPct = awayPush,
            isHomeHighPressure = homeHigh,
            isAwayHighPressure = awayHigh,
            dominantAbbr = if (homePush >= awayPush) match.homeTeam.abbreviation else match.awayTeam.abbreviation,
            dominantShortName = if (homePush >= awayPush) homeDisplay else awayDisplay,
            homePossessionPct = unifiedHomePoss,
            awayPossessionPct = unifiedAwayPoss,
            homeShotsOnTarget = hSot.toInt(),
            awayShotsOnTarget = aSot.toInt(),
            homeCorners = hCorners.toInt(),
            awayCorners = aCorners.toInt(),
            homeRecentAttacks = homeRecentAttacks,
            awayRecentAttacks = awayRecentAttacks,
            isAmericanFootball = false,
            hasLiveTelemetry = hasTelemetry
        )
    }
}

/**
 * Fuente única de verdad para el porcentaje de posesión (enteros que siempre suman 100%)
 * compartida por RADAR EN VIVO, barra de MOMENTUM y tarjetas en vivo.
 */
fun FootballMatch.unifiedPossessionPct(): Pair<Int, Int> {
    val possStat = stats.firstOrNull { it.key == "possessionPct" }
    val rawHome = possStat?.homeValue ?: 50f
    val rawAway = possStat?.awayValue ?: 50f
    val total = rawHome + rawAway
    if (total <= 0f) return 50 to 50
    val homePct = kotlin.math.round((rawHome / total) * 100f).toInt().coerceIn(0, 100)
    val awayPct = (100 - homePct).coerceIn(0, 100)
    return homePct to awayPct
}

object EspnBroadcastParser {

    fun parse(comp: JSONObject?, root: JSONObject? = null): List<String> {
        val result = linkedMapOf<String, String>()

        fun addChannel(raw: String?) {
            val clean = raw?.trim().orEmpty()
            if (clean.isBlank() ||
                clean.equals("null", ignoreCase = true) ||
                clean.equals("TBD", ignoreCase = true) ||
                clean.equals("N/A", ignoreCase = true)
            ) return
            val key = clean.lowercase(Locale.ROOT)
            if (!result.containsKey(key)) {
                result[key] = clean
            }
        }

        fun scanArray(arr: JSONArray?) {
            if (arr == null) return
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val namesArr = obj.optJSONArray("names")
                if (namesArr != null) {
                    for (j in 0 until namesArr.length()) {
                        addChannel(namesArr.optString(j))
                    }
                }
                val media = obj.optJSONObject("media")
                if (media != null) {
                    addChannel(media.optString("shortName").ifBlank { media.optString("name") })
                }
                addChannel(obj.optString("shortName").ifBlank { obj.optString("name") })
            }
        }

        scanArray(comp?.optJSONArray("broadcasts"))
        scanArray(comp?.optJSONArray("geoBroadcasts"))
        scanArray(root?.optJSONArray("broadcasts"))
        scanArray(root?.optJSONArray("geoBroadcasts"))
        return result.values.take(4)
    }
}

data class ResolvedMarketContext(
    val isAmericanFootball: Boolean,
    val homeWinProbPct: Int,
    val drawProbPct: Int?,
    val awayWinProbPct: Int,
    val hasRealMoneylineOdds: Boolean,
    val homeMoneyline: String,
    val drawMoneyline: String,
    val awayMoneyline: String,
    val homeSpread: Double,
    val awaySpread: Double,
    val spreadMagnitude: Double,
    val favoriteIsHome: Boolean,
    val favoriteName: String,
    val favoriteAbbr: String,
    val underdogName: String,
    val underdogAbbr: String,
    val homeSpreadFormatted: String,
    val awaySpreadFormatted: String,
    val favoriteSpreadFormatted: String,
    val underdogSpreadFormatted: String,
    val spreadMagnitudeFormatted: String,
    val homeSpreadCoverProbPct: Int,
    val awaySpreadCoverProbPct: Int,
    val favoriteSpreadCoverProbPct: Int,
    val underdogSpreadCoverProbPct: Int,
    val homeSpreadOdds: String,
    val awaySpreadOdds: String,
    val hasRealSpreadFromEspn: Boolean,
    val overUnderLine: Double,
    val overUnderLineFormatted: String,
    val overProbPct: Int,
    val underProbPct: Int,
    val overOdds: String,
    val underOdds: String,
    val hasRealOverUnderFromEspn: Boolean,
    val unitLabelPlural: String,
    val unitLabelShort: String
) {
    val isPickEm: Boolean
        get() = spreadMagnitude < 0.05

    val favoriteSpreadRuleText: String
        get() = if (isPickEm) {
            "• Línea PK ($favoriteAbbr 0): Gana el encuentro directo."
        } else {
            "• Favorito ($favoriteAbbr $favoriteSpreadFormatted): Gana por más de $spreadMagnitudeFormatted $unitLabelPlural."
        }

    val underdogSpreadRuleText: String
        get() = if (isPickEm) {
            "• No Favorito ($underdogAbbr 0): Gana el encuentro directo."
        } else {
            "• No Favorito ($underdogAbbr $underdogSpreadFormatted): Gana o pierde por menos de $spreadMagnitudeFormatted $unitLabelPlural."
        }

    val spreadSummaryPair: String
        get() = if (isPickEm) {
            "$favoriteAbbr PK (0) / $underdogAbbr PK (0)"
        } else {
            "$favoriteAbbr $favoriteSpreadFormatted / $underdogAbbr $underdogSpreadFormatted"
        }

    val overLabel: String
        get() = "Más de $overUnderLineFormatted $unitLabelShort"

    val underLabel: String
        get() = "Menos de $overUnderLineFormatted $unitLabelShort"
}

private fun formatSpreadMagnitude(value: Double): String {
    val absVal = kotlin.math.abs(value)
    val roundedHalf = (absVal * 2.0).roundToInt() / 2.0
    return if (kotlin.math.abs(roundedHalf - roundedHalf.toInt()) < 0.05) {
        roundedHalf.toInt().toString()
    } else {
        String.format(Locale.US, "%.1f", roundedHalf)
    }
}

private fun formatSignedSpread(value: Double): String {
    if (kotlin.math.abs(value) < 0.05) return "0"
    val mag = formatSpreadMagnitude(value)
    return if (value < 0.0) "-$mag" else "+$mag"
}

private fun formatOverUnderNumber(value: Double): String {
    val roundedHalf = (value * 2.0).roundToInt() / 2.0
    return if (kotlin.math.abs(roundedHalf - roundedHalf.toInt()) < 0.05) {
        "${roundedHalf.toInt()}.0"
    } else {
        String.format(Locale.US, "%.1f", roundedHalf)
    }
}

private fun marketNormalCdf(z: Double): Double {
    val sign = if (z < 0) -1.0 else 1.0
    val x = kotlin.math.abs(z) / kotlin.math.sqrt(2.0)
    val t = 1.0 / (1.0 + 0.3275911 * x)
    val y = 1.0 - (((((1.061405429 * t - 1.453152027) * t) + 1.421413741) * t - 0.284496736) * t + 0.254829592) * t * kotlin.math.exp(-x * x)
    return 0.5 * (1.0 + sign * y)
}

private fun poissonCoverProbs(
    lambdaHome: Double,
    lambdaAway: Double,
    homeSpread: Double,
    totalLine: Double
): Pair<Int, Int> {
    val lH = lambdaHome.coerceIn(0.15, 5.5)
    val lA = lambdaAway.coerceIn(0.15, 5.5)
    val maxGoals = 10
    val pH = DoubleArray(maxGoals + 1)
    val pA = DoubleArray(maxGoals + 1)
    pH[0] = kotlin.math.exp(-lH)
    pA[0] = kotlin.math.exp(-lA)
    for (k in 1..maxGoals) {
        pH[k] = pH[k - 1] * lH / k
        pA[k] = pA[k - 1] * lA / k
    }
    var homeCoverMass = 0.0
    var awayCoverMass = 0.0
    var overMass = 0.0
    var totalMass = 0.0
    for (h in 0..maxGoals) {
        for (a in 0..maxGoals) {
            val prob = pH[h] * pA[a]
            totalMass += prob
            val diffWithSpread = h + homeSpread - a
            when {
                diffWithSpread > 0.01 -> homeCoverMass += prob
                diffWithSpread < -0.01 -> awayCoverMass += prob
            }
            if ((h + a) > totalLine + 0.01) {
                overMass += prob
            }
        }
    }
    val nonPush = homeCoverMass + awayCoverMass
    val homeCoverPct = if (nonPush > 1e-6) {
        ((homeCoverMass / nonPush) * 100.0).roundToInt().coerceIn(3, 97)
    } else 50
    val overPct = if (totalMass > 1e-6) {
        ((overMass / totalMass) * 100.0).roundToInt().coerceIn(3, 97)
    } else 50
    return homeCoverPct to overPct
}

private fun parseSignedHomeSpreadFromText(
    rawDetails: String,
    homeTeam: TeamSummary,
    awayTeam: TeamSummary,
    homeIsProbableFav: Boolean
): Double? {
    val clean = rawDetails.trim()
    if (clean.isBlank()) return null
    if (clean.equals("EVEN", ignoreCase = true) || clean.equals("EV", ignoreCase = true) || clean.startsWith("PK", ignoreCase = true)) {
        return 0.0
    }
    val match = Regex("""([A-Za-z0-9.&'-]+)?\s*([+-]?\d+(?:\.\d+)?)""").find(clean) ?: return null
    val teamToken = match.groupValues.getOrNull(1).orEmpty().trim()
    val num = match.groupValues.getOrNull(2)?.toDoubleOrNull() ?: return null
    val mag = kotlin.math.abs(num)
    if (mag < 0.05) return 0.0
    if (teamToken.isNotBlank()) {
        val homeKeys = listOf(homeTeam.abbreviation, homeTeam.shortName, homeTeam.name)
            .map { it.trim().lowercase(Locale.US) }.filter { it.isNotBlank() }
        val awayKeys = listOf(awayTeam.abbreviation, awayTeam.shortName, awayTeam.name)
            .map { it.trim().lowercase(Locale.US) }.filter { it.isNotBlank() }
        val tok = teamToken.lowercase(Locale.US)
        val matchesHome = homeKeys.any { it == tok || tok.contains(it) || it.contains(tok) }
        val matchesAway = awayKeys.any { it == tok || tok.contains(it) || it.contains(tok) }
        if (matchesAway && !matchesHome) {
            return if (num <= 0.0) mag else -mag
        }
        if (matchesHome && !matchesAway) {
            return if (num <= 0.0) -mag else mag
        }
    }
    return if (clean.startsWith("-") || clean.startsWith("+")) {
        num
    } else {
        if (homeIsProbableFav) -mag else mag
    }
}

fun FootballMatch.resolveMarketContext(): ResolvedMarketContext {
    val isAmerican = sport == SportMode.AMERICAN_FOOTBALL
    val mo = marketOdds
    val pred = prediction

    val hasRealMoneyline = mo?.has1X2Odds == true
    var hw = mo?.homeImpliedProbPct ?: pred.homeWinProb
    var dr = if (isAmerican) 0 else (mo?.drawImpliedProbPct ?: pred.drawProb)
    var aw = mo?.awayImpliedProbPct ?: pred.awayWinProb
    val sum1x2 = hw + dr + aw
    if (sum1x2 != 100 && sum1x2 > 0) {
        hw = ((hw * 100.0) / sum1x2).roundToInt().coerceIn(1, 98)
        dr = if (isAmerican) 0 else ((dr * 100.0) / sum1x2).roundToInt().coerceIn(1, 98 - hw)
        aw = (100 - hw - dr).coerceIn(1, 98)
    }

    val espnSpread = mo?.spreadValue
        ?: parseSignedHomeSpreadFromText(
            rawDetails = mo?.spreadDetails?.takeIf { it.isNotBlank() } ?: spreadLine,
            homeTeam = homeTeam,
            awayTeam = awayTeam,
            homeIsProbableFav = hw >= aw
        )
    val hasRealSpread = espnSpread != null

    val expDiff = pred.expectedHomeGoals - pred.expectedAwayGoals
    val homeSpread = espnSpread ?: run {
        if (isAmerican) {
            val mag = ((kotlin.math.abs(expDiff) * 2.0).roundToInt() / 2.0).coerceAtLeast(0.5)
            if (expDiff >= 0.0) -mag else mag
        } else {
            val mag = ((kotlin.math.abs(expDiff) * 2.0).roundToInt() / 2.0).coerceIn(0.5, 2.5)
            if (expDiff >= 0.0) -mag else mag
        }
    }
    val awaySpread = if (kotlin.math.abs(homeSpread) < 0.05) 0.0 else -homeSpread
    val spreadMag = kotlin.math.abs(homeSpread)
    val favIsHome = when {
        homeSpread < -0.05 -> true
        homeSpread > 0.05 -> false
        else -> hw >= aw
    }

    val homeShort = homeTeam.shortName.ifBlank { homeTeam.name }
    val awayShort = awayTeam.shortName.ifBlank { awayTeam.name }
    val homeAbbrClean = homeTeam.abbreviation.ifBlank { homeShort.take(3).uppercase(Locale.US) }
    val awayAbbrClean = awayTeam.abbreviation.ifBlank { awayShort.take(3).uppercase(Locale.US) }

    val favName = if (favIsHome) homeShort else awayShort
    val favAbbr = if (favIsHome) homeAbbrClean else awayAbbrClean
    val dogName = if (favIsHome) awayShort else homeShort
    val dogAbbr = if (favIsHome) awayAbbrClean else homeAbbrClean

    val espnOu = mo?.overUnderLine ?: Regex("""(\d+(?:\.\d+)?)""")
        .find(overUnderLine)
        ?.groupValues
        ?.getOrNull(1)
        ?.toDoubleOrNull()
        ?.takeIf { it > 0.0 }
    val hasRealOu = espnOu != null
    val ouLine = espnOu ?: if (isAmerican) {
        val raw = pred.expectedHomeGoals + pred.expectedAwayGoals
        ((raw * 2.0).roundToInt() / 2.0).coerceIn(28.5, 72.5)
    } else {
        2.5
    }

    val (homeSpreadCover, overPctComputed) = if (isAmerican) {
        val remFrac = if (status == MatchStatus.LIVE) {
            kotlin.math.max(0.05, (60.0 - currentMinute.coerceIn(0, 59)) / 60.0)
        } else 1.0
        val sigmaDiff = (13.4 * kotlin.math.sqrt(remFrac)).coerceAtLeast(2.4)
        val sigmaTotal = (13.8 * kotlin.math.sqrt(remFrac)).coerceAtLeast(2.6)
        val hCover = (marketNormalCdf((expDiff + homeSpread) / sigmaDiff) * 100.0).roundToInt().coerceIn(3, 97)
        val oProb = (marketNormalCdf(((pred.expectedHomeGoals + pred.expectedAwayGoals) - ouLine) / sigmaTotal) * 100.0)
            .roundToInt().coerceIn(3, 97)
        hCover to oProb
    } else {
        poissonCoverProbs(
            lambdaHome = pred.expectedHomeGoals,
            lambdaAway = pred.expectedAwayGoals,
            homeSpread = homeSpread,
            totalLine = ouLine
        )
    }

    val finalHomeSpreadCover = if (hasRealSpread && mo?.homeSpreadImpliedProbPct != null) {
        mo.homeSpreadImpliedProbPct
    } else {
        homeSpreadCover
    }
    val finalAwaySpreadCover = if (hasRealSpread && mo?.awaySpreadImpliedProbPct != null) {
        mo.awaySpreadImpliedProbPct
    } else {
        (100 - finalHomeSpreadCover).coerceIn(3, 97)
    }
    val favSpreadCover = if (favIsHome) finalHomeSpreadCover else finalAwaySpreadCover
    val dogSpreadCover = if (favIsHome) finalAwaySpreadCover else finalHomeSpreadCover

    val finalOverPct = mo?.overImpliedProbPct ?: if (!isAmerican && kotlin.math.abs(ouLine - 2.5) < 0.05) {
        pred.over25Prob.coerceIn(3, 97)
    } else {
        overPctComputed
    }
    val finalUnderPct = mo?.underImpliedProbPct ?: (100 - finalOverPct).coerceIn(3, 97)

    val homeSpreadFmt = formatSignedSpread(homeSpread)
    val awaySpreadFmt = formatSignedSpread(awaySpread)
    val favSpreadFmt = if (favIsHome) homeSpreadFmt else awaySpreadFmt
    val dogSpreadFmt = if (favIsHome) awaySpreadFmt else homeSpreadFmt

    return ResolvedMarketContext(
        isAmericanFootball = isAmerican,
        homeWinProbPct = hw,
        drawProbPct = if (isAmerican) null else dr,
        awayWinProbPct = aw,
        hasRealMoneylineOdds = hasRealMoneyline,
        homeMoneyline = mo?.homeMoneyline.orEmpty(),
        drawMoneyline = mo?.drawMoneyline.orEmpty(),
        awayMoneyline = mo?.awayMoneyline.orEmpty(),
        homeSpread = homeSpread,
        awaySpread = awaySpread,
        spreadMagnitude = spreadMag,
        favoriteIsHome = favIsHome,
        favoriteName = favName,
        favoriteAbbr = favAbbr,
        underdogName = dogName,
        underdogAbbr = dogAbbr,
        homeSpreadFormatted = homeSpreadFmt,
        awaySpreadFormatted = awaySpreadFmt,
        favoriteSpreadFormatted = favSpreadFmt,
        underdogSpreadFormatted = dogSpreadFmt,
        spreadMagnitudeFormatted = formatSpreadMagnitude(spreadMag),
        homeSpreadCoverProbPct = finalHomeSpreadCover,
        awaySpreadCoverProbPct = finalAwaySpreadCover,
        favoriteSpreadCoverProbPct = favSpreadCover,
        underdogSpreadCoverProbPct = dogSpreadCover,
        homeSpreadOdds = mo?.homeSpreadOdds.orEmpty(),
        awaySpreadOdds = mo?.awaySpreadOdds.orEmpty(),
        hasRealSpreadFromEspn = hasRealSpread,
        overUnderLine = ouLine,
        overUnderLineFormatted = formatOverUnderNumber(ouLine),
        overProbPct = finalOverPct,
        underProbPct = finalUnderPct,
        overOdds = mo?.overOdds.orEmpty(),
        underOdds = mo?.underOdds.orEmpty(),
        hasRealOverUnderFromEspn = hasRealOu,
        unitLabelPlural = if (isAmerican) "puntos" else "goles",
        unitLabelShort = if (isAmerican) "pts" else "goles"
    )
}

/**
 * Normalización ligera para filtrado instantáneo sin acentos ni mayúsculas.
 * Evita expresiones regulares para cero asignaciones extra por tecla.
 */
fun normalizeSearchText(raw: String): String {
    if (raw.isBlank()) return ""
    val decomposed = Normalizer.normalize(raw.trim().lowercase(Locale.ROOT), Normalizer.Form.NFD)
    val sb = StringBuilder(decomposed.length)
    for (i in 0 until decomposed.length) {
        val ch = decomposed[i]
        if (Character.getType(ch) != Character.NON_SPACING_MARK.toInt()) {
            sb.append(ch)
        }
    }
    return sb.toString()
}

/**
 * Indica si ESPN reportó oficialmente la métrica xG (Expected Goals) para este encuentro.
 * Si es falso, la UI no debe mostrar etiquetas de "xG" estimado.
 */
fun FootballMatch.hasOfficialEspnXg(): Boolean =
    stats.any { s ->
        val k = s.key.lowercase(Locale.ROOT)
        val l = s.label.lowercase(Locale.ROOT)
        (k == "expectedgoals" || k == "xg" || l.contains("expected goals") || l == "xg") &&
            (s.homeValue > 0f || s.awayValue > 0f)
    }




