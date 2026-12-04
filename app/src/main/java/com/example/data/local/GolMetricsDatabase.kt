package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.AccuracySummaryStats
import com.example.data.AiMatchAnalysis
import com.example.data.AmericanFootballRepository
import com.example.data.FootballMatch
import com.example.data.FootballRepository
import com.example.data.LeagueAccuracyStat
import com.example.data.MatchStatus
import com.example.data.PredictionSource
import com.example.data.SportMode
import com.example.data.SupportedLeagues
import kotlinx.coroutines.flow.Flow
import kotlin.math.roundToInt

@Entity(tableName = "prediction_records")
data class PredictionRecordEntity(
    @PrimaryKey val id: String,
    val matchId: String,
    val leagueSlug: String,
    val leagueName: String,
    val homeTeamName: String,
    val awayTeamName: String,
    val matchDateDisplay: String,
    val source: String, // "POISSON" or "GEMINI_AI"
    val predictedOutcome: String, // "HOME", "DRAW", "AWAY"
    val predictedScore: String,
    val recommendedMarket: String,
    val homeWinProb: Int,
    val drawProb: Int,
    val awayWinProb: Int,
    val over25Prob: Int,
    val bttsProb: Int,
    val confidenceLabel: String,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val isEvaluated: Boolean = false,
    val actualHomeScore: Int? = null,
    val actualAwayScore: Int? = null,
    val outcomeHit: Boolean? = null,
    val over25Hit: Boolean? = null,
    val bttsHit: Boolean? = null,
    val exactScoreHit: Boolean? = null
)

@Dao
interface PredictionRecordDao {
    @Query("SELECT * FROM prediction_records ORDER BY createdAtMillis DESC")
    fun observeAll(): Flow<List<PredictionRecordEntity>>

    @Query("SELECT * FROM prediction_records WHERE isEvaluated = 0")
    suspend fun getPendingRecords(): List<PredictionRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: PredictionRecordEntity)

    @Query("DELETE FROM prediction_records WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM prediction_records")
    suspend fun clearAll()
}

@Database(entities = [PredictionRecordEntity::class], version = 1, exportSchema = false)
abstract class GolMetricsDatabase : RoomDatabase() {
    abstract fun predictionRecordDao(): PredictionRecordDao

    companion object {
        @Volatile
        private var INSTANCE: GolMetricsDatabase? = null

        fun getInstance(context: Context): GolMetricsDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    GolMetricsDatabase::class.java,
                    "golmetrics_local.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

class PredictionHistoryRepository(
    private val dao: PredictionRecordDao,
    private val footballRepository: FootballRepository,
    private val americanFootballRepository: AmericanFootballRepository
) {
    val recordsFlow: Flow<List<PredictionRecordEntity>> = dao.observeAll()

    suspend fun savePoissonPrediction(match: FootballMatch) {
        if (match.id.startsWith("sim_")) return
        val pred = match.prediction
        val outcome = when {
            pred.homeWinProb >= pred.drawProb && pred.homeWinProb >= pred.awayWinProb -> "HOME"
            pred.awayWinProb >= pred.homeWinProb && pred.awayWinProb >= pred.drawProb -> "AWAY"
            else -> "DRAW"
        }
        var entity = PredictionRecordEntity(
            id = "${match.id}_${PredictionSource.POISSON.name}",
            matchId = match.id,
            leagueSlug = match.leagueSlug,
            leagueName = match.leagueName,
            homeTeamName = match.homeTeam.shortName,
            awayTeamName = match.awayTeam.shortName,
            matchDateDisplay = "${match.localDateDisplay} ${match.localTimeDisplay}".trim(),
            source = PredictionSource.POISSON.name,
            predictedOutcome = outcome,
            predictedScore = pred.topScoreline,
            recommendedMarket = pred.recommendedMarket,
            homeWinProb = pred.homeWinProb,
            drawProb = pred.drawProb,
            awayWinProb = pred.awayWinProb,
            over25Prob = pred.over25Prob,
            bttsProb = pred.bttsProb,
            confidenceLabel = pred.confidenceLabel
        )
        if (match.status == MatchStatus.POST && match.homeTeam.score != null && match.awayTeam.score != null) {
            entity = evaluateEntity(entity, match.homeTeam.score, match.awayTeam.score)
        }
        dao.upsert(entity)
    }

    suspend fun saveAiPrediction(match: FootballMatch, analysis: AiMatchAnalysis) {
        if (match.id.startsWith("sim_")) return
        val outcome = inferAiOutcome(analysis, match)
        val hasCalibrated1X2 = analysis.calibratedHomeWinProb + analysis.calibratedDrawProb + analysis.calibratedAwayWinProb > 0
        val homeProb = if (hasCalibrated1X2) analysis.calibratedHomeWinProb else match.prediction.homeWinProb
        val drawProb = if (hasCalibrated1X2) analysis.calibratedDrawProb else match.prediction.drawProb
        val awayProb = if (hasCalibrated1X2) analysis.calibratedAwayWinProb else match.prediction.awayWinProb
        val overProb = if (analysis.calibratedOver25Prob > 0) {
            analysis.calibratedOver25Prob
        } else if (analysis.marketSuggestions.any { it.contains("+2.5", true) || it.contains("Más de 2.5", true) || it.contains("Over 2.5", true) }) {
            maxOf(match.prediction.over25Prob, 62)
        } else {
            match.prediction.over25Prob
        }
        val bttsProb = if (analysis.calibratedBttsProb > 0) {
            analysis.calibratedBttsProb
        } else if (analysis.marketSuggestions.any { it.contains("Ambos marcan: Sí", true) || it.contains("BTTS", true) }) {
            maxOf(match.prediction.bttsProb, 62)
        } else {
            match.prediction.bttsProb
        }
        var entity = PredictionRecordEntity(
            id = "${match.id}_${PredictionSource.GEMINI_AI.name}",
            matchId = match.id,
            leagueSlug = match.leagueSlug,
            leagueName = match.leagueName,
            homeTeamName = match.homeTeam.shortName,
            awayTeamName = match.awayTeam.shortName,
            matchDateDisplay = "${match.localDateDisplay} ${match.localTimeDisplay}".trim(),
            source = PredictionSource.GEMINI_AI.name,
            predictedOutcome = outcome,
            predictedScore = analysis.projectedScore.ifBlank { match.prediction.topScoreline },
            recommendedMarket = analysis.recommendedPick,
            homeWinProb = homeProb,
            drawProb = drawProb,
            awayWinProb = awayProb,
            over25Prob = overProb,
            bttsProb = bttsProb,
            confidenceLabel = analysis.confidenceLevel
        )
        if (match.status == MatchStatus.POST && match.homeTeam.score != null && match.awayTeam.score != null) {
            entity = evaluateEntity(entity, match.homeTeam.score, match.awayTeam.score)
        }
        dao.upsert(entity)
    }

    suspend fun evaluateAgainstLoadedMatches(matches: List<FootballMatch>) {
        val finishedById = matches
            .filter { it.status == MatchStatus.POST && it.homeTeam.score != null && it.awayTeam.score != null }
            .associateBy { it.id }
        if (finishedById.isEmpty()) return

        val pending = dao.getPendingRecords()
        for (record in pending) {
            val match = finishedById[record.matchId] ?: continue
            val h = match.homeTeam.score ?: continue
            val a = match.awayTeam.score ?: continue
            dao.upsert(evaluateEntity(record, h, a))
        }
    }

    suspend fun evaluateAllPendingFromNetwork() {
        val pending = dao.getPendingRecords()
        if (pending.isEmpty()) return
        val distinctPairs = pending.map { it.matchId to it.leagueSlug }.distinct()
        val results = mutableMapOf<String, Pair<Int, Int>>()

        for ((matchId, slug) in distinctPairs) {
            val outcome = runCatching {
                if (SupportedLeagues.sportOf(slug) == SportMode.AMERICAN_FOOTBALL) {
                    americanFootballRepository.fetchMatchOutcomeForEvaluation(slug, matchId)
                } else {
                    footballRepository.fetchMatchOutcomeForEvaluation(slug, matchId)
                }
            }.getOrNull()
            if (outcome != null && outcome.first == MatchStatus.POST && outcome.second != null && outcome.third != null) {
                results[matchId] = outcome.second!! to outcome.third!!
            }
        }
        for (record in pending) {
            val scorePair = results[record.matchId] ?: continue
            dao.upsert(evaluateEntity(record, scorePair.first, scorePair.second))
        }
    }

    suspend fun deleteRecord(id: String) = dao.deleteById(id)

    suspend fun clearAll() = dao.clearAll()

    fun computeStats(records: List<PredictionRecordEntity>): AccuracySummaryStats {
        if (records.isEmpty()) return AccuracySummaryStats()
        val evaluated = records.filter { it.isEvaluated }
        val pendingCount = records.size - evaluated.size
        val overallHits = evaluated.count { it.outcomeHit == true }

        val poissonEval = evaluated.filter { it.source == PredictionSource.POISSON.name }
        val poissonHits = poissonEval.count { it.outcomeHit == true }

        val aiEval = evaluated.filter { it.source == PredictionSource.GEMINI_AI.name }
        val aiHits = aiEval.count { it.outcomeHit == true }

        val overEval = evaluated.filter { it.over25Hit != null }
        val overHits = overEval.count { it.over25Hit == true }

        val bttsEval = evaluated.filter { it.bttsHit != null }
        val bttsHits = bttsEval.count { it.bttsHit == true }

        val exactHits = evaluated.count { it.exactScoreHit == true }

        fun pct(hits: Int, total: Int): Int =
            if (total > 0) ((hits.toDouble() / total) * 100.0).roundToInt() else 0

        val byLeague = evaluated
            .groupBy { it.leagueName.ifBlank { it.leagueSlug.uppercase() } }
            .map { (league, list) ->
                val hits = list.count { it.outcomeHit == true }
                val lgPoisson = list.filter { it.source == PredictionSource.POISSON.name }
                val lgPoissonHits = lgPoisson.count { it.outcomeHit == true }
                val lgAi = list.filter { it.source == PredictionSource.GEMINI_AI.name }
                val lgAiHits = lgAi.count { it.outcomeHit == true }
                val lgOver = list.filter { it.over25Hit != null }
                val lgOverHits = lgOver.count { it.over25Hit == true }
                val lgBtts = list.filter { it.bttsHit != null }
                val lgBttsHits = lgBtts.count { it.bttsHit == true }
                LeagueAccuracyStat(
                    leagueName = league,
                    evaluatedCount = list.size,
                    hitsCount = hits,
                    hitRatePct = pct(hits, list.size),
                    poissonEvaluated = lgPoisson.size,
                    poissonHits = lgPoissonHits,
                    poissonHitRatePct = pct(lgPoissonHits, lgPoisson.size),
                    aiEvaluated = lgAi.size,
                    aiHits = lgAiHits,
                    aiHitRatePct = pct(lgAiHits, lgAi.size),
                    over25HitRatePct = pct(lgOverHits, lgOver.size),
                    bttsHitRatePct = pct(lgBttsHits, lgBtts.size)
                )
            }
            .sortedByDescending { it.evaluatedCount }

        return AccuracySummaryStats(
            totalSaved = records.size,
            pendingCount = pendingCount,
            evaluatedCount = evaluated.size,
            overallOutcomePct = pct(overallHits, evaluated.size),
            poissonEvaluated = poissonEval.size,
            poissonHits = poissonHits,
            poissonOutcomePct = pct(poissonHits, poissonEval.size),
            aiEvaluated = aiEval.size,
            aiHits = aiHits,
            aiOutcomePct = pct(aiHits, aiEval.size),
            over25Evaluated = overEval.size,
            over25HitPct = pct(overHits, overEval.size),
            bttsEvaluated = bttsEval.size,
            bttsHitPct = pct(bttsHits, bttsEval.size),
            exactScoreHits = exactHits,
            byLeague = byLeague
        )
    }

    private fun evaluateEntity(
        record: PredictionRecordEntity,
        actualHome: Int,
        actualAway: Int
    ): PredictionRecordEntity {
        val actualOutcome = when {
            actualHome > actualAway -> "HOME"
            actualAway > actualHome -> "AWAY"
            else -> "DRAW"
        }
        val outcomeHit = record.predictedOutcome == actualOutcome

        val isAmerican = SupportedLeagues.sportOf(record.leagueSlug) == SportMode.AMERICAN_FOOTBALL
        val totalGoals = actualHome + actualAway
        val over25Hit = if (isAmerican) {
            when {
                record.over25Prob >= 55 -> totalGoals >= 45
                record.over25Prob <= 45 -> totalGoals <= 44
                else -> null
            }
        } else {
            when {
                record.over25Prob >= 55 -> totalGoals >= 3
                record.over25Prob <= 45 -> totalGoals <= 2
                else -> null
            }
        }

        val bttsHit = if (isAmerican) {
            val bothFourteen = actualHome >= 14 && actualAway >= 14
            when {
                record.bttsProb >= 55 -> bothFourteen
                record.bttsProb <= 45 -> !bothFourteen
                else -> null
            }
        } else {
            val bothScored = actualHome > 0 && actualAway > 0
            when {
                record.bttsProb >= 55 -> bothScored
                record.bttsProb <= 45 -> !bothScored
                else -> null
            }
        }

        val projParts = Regex("\\d+").findAll(record.predictedScore).mapNotNull { it.value.toIntOrNull() }.toList()
        val exactHit = projParts.size >= 2 && projParts[0] == actualHome && projParts[1] == actualAway

        return record.copy(
            isEvaluated = true,
            actualHomeScore = actualHome,
            actualAwayScore = actualAway,
            outcomeHit = outcomeHit,
            over25Hit = over25Hit,
            bttsHit = bttsHit,
            exactScoreHit = exactHit
        )
    }

    private fun inferAiOutcome(analysis: AiMatchAnalysis, match: FootballMatch): String {
        val nums = Regex("\\d+").findAll(analysis.projectedScore).mapNotNull { it.value.toIntOrNull() }.toList()
        if (nums.size >= 2) {
            return when {
                nums[0] > nums[1] -> "HOME"
                nums[1] > nums[0] -> "AWAY"
                else -> "DRAW"
            }
        }
        if (analysis.calibratedHomeWinProb + analysis.calibratedDrawProb + analysis.calibratedAwayWinProb > 0) {
            return when {
                analysis.calibratedHomeWinProb >= analysis.calibratedAwayWinProb &&
                    analysis.calibratedHomeWinProb >= analysis.calibratedDrawProb -> "HOME"
                analysis.calibratedAwayWinProb >= analysis.calibratedHomeWinProb &&
                    analysis.calibratedAwayWinProb >= analysis.calibratedDrawProb -> "AWAY"
                else -> "DRAW"
            }
        }
        val pick = analysis.recommendedPick.lowercase()
        val homeShort = match.homeTeam.shortName.lowercase()
        val awayShort = match.awayTeam.shortName.lowercase()
        return when {
            "empate" in pick -> "DRAW"
            homeShort.isNotBlank() && homeShort in pick -> "HOME"
            awayShort.isNotBlank() && awayShort in pick -> "AWAY"
            match.prediction.homeWinProb >= match.prediction.awayWinProb -> "HOME"
            else -> "AWAY"
        }
    }
}
