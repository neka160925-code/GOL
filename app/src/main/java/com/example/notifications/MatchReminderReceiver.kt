package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.local.FavoritesPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MatchReminderReceiver : BroadcastReceiver() {

    companion object {
        const val EXTRA_MATCH_ID = "extra_match_id"
        const val EXTRA_LEAGUE_NAME = "extra_league_name"
        const val EXTRA_HOME_NAME = "extra_home_name"
        const val EXTRA_AWAY_NAME = "extra_away_name"
        const val EXTRA_KICKOFF_TIME = "extra_kickoff_time"
        const val EXTRA_PICK = "extra_pick"
        const val EXTRA_SCORE = "extra_score"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val matchId = intent.getStringExtra(EXTRA_MATCH_ID).orEmpty()
        val leagueName = intent.getStringExtra(EXTRA_LEAGUE_NAME).orEmpty()
        val homeName = intent.getStringExtra(EXTRA_HOME_NAME).orEmpty().ifBlank { "Local" }
        val awayName = intent.getStringExtra(EXTRA_AWAY_NAME).orEmpty().ifBlank { "Visita" }
        val kickoffTime = intent.getStringExtra(EXTRA_KICKOFF_TIME).orEmpty()
        val pick = intent.getStringExtra(EXTRA_PICK).orEmpty()
        val score = intent.getStringExtra(EXTRA_SCORE).orEmpty()

        val title = buildString {
            append("⏰ En 15 min: $homeName vs $awayName")
            if (leagueName.isNotBlank()) append(" • $leagueName")
        }
        val body = buildString {
            if (kickoffTime.isNotBlank()) {
                append("Inicio programado: $kickoffTime. ")
            }
            if (pick.isNotBlank()) {
                append("Pronóstico TactiQ AI: $pick")
                if (score.isNotBlank()) append(" ($score)")
            } else {
                append("Abre TactiQ AI para seguir el radar táctico en vivo.")
            }
        }

        val notifId = if (matchId.isNotBlank()) (matchId.hashCode() * 31) + 15 else 15001
        MatchAlertNotifier.getInstance(context).postPreMatchReminder(
            notificationId = notifId,
            title = title,
            body = body
        )

        if (matchId.isNotBlank()) {
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    FavoritesPreferencesRepository(context.applicationContext)
                        .setMatchReminderScheduled(matchId, scheduled = false)
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}
