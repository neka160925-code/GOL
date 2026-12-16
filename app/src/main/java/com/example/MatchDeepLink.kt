package com.example

import android.content.Context
import android.content.Intent
import com.example.data.SportMode

object MatchDeepLink {
    const val EXTRA_OPEN_MATCH_ID = "com.example.EXTRA_OPEN_MATCH_ID"
    const val EXTRA_OPEN_LEAGUE_SLUG = "com.example.EXTRA_OPEN_LEAGUE_SLUG"
    const val EXTRA_OPEN_SPORT = "com.example.EXTRA_OPEN_SPORT"
    const val EXTRA_OPEN_HOME_NAME = "com.example.EXTRA_OPEN_HOME_NAME"
    const val EXTRA_OPEN_AWAY_NAME = "com.example.EXTRA_OPEN_AWAY_NAME"
    const val EXTRA_OPEN_LEAGUE_NAME = "com.example.EXTRA_OPEN_LEAGUE_NAME"

    fun createOpenMatchIntent(
        context: Context,
        matchId: String,
        leagueSlug: String,
        sport: SportMode = SportMode.SOCCER,
        homeName: String = "",
        awayName: String = "",
        leagueName: String = ""
    ): Intent {
        return Intent(context, MainActivity::class.java).apply {
            action = "com.example.ACTION_OPEN_MATCH_$matchId"
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (matchId.isNotBlank()) {
                putExtra(EXTRA_OPEN_MATCH_ID, matchId)
                putExtra(EXTRA_OPEN_LEAGUE_SLUG, leagueSlug.ifBlank { "all" })
                putExtra(EXTRA_OPEN_SPORT, sport.name)
                if (homeName.isNotBlank()) putExtra(EXTRA_OPEN_HOME_NAME, homeName)
                if (awayName.isNotBlank()) putExtra(EXTRA_OPEN_AWAY_NAME, awayName)
                if (leagueName.isNotBlank()) putExtra(EXTRA_OPEN_LEAGUE_NAME, leagueName)
            }
        }
    }
}
