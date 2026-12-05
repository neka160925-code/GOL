package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.appUpdateDataStore: DataStore<Preferences> by preferencesDataStore(name = "tactiq_app_update")

data class AppUpdatePrefs(
    val lastDownloadedTag: String = "",
    val githubRepoSlug: String = ""
)

class AppUpdatePreferencesRepository(private val context: Context) {

    private object Keys {
        val LAST_DOWNLOADED_TAG = stringPreferencesKey("last_downloaded_tag")
        val GITHUB_REPO_SLUG = stringPreferencesKey("github_repo_slug")
    }

    val prefsFlow: Flow<AppUpdatePrefs> = context.appUpdateDataStore.data.map { prefs ->
        AppUpdatePrefs(
            lastDownloadedTag = prefs[Keys.LAST_DOWNLOADED_TAG].orEmpty(),
            githubRepoSlug = prefs[Keys.GITHUB_REPO_SLUG].orEmpty()
        )
    }

    suspend fun getSnapshot(): AppUpdatePrefs {
        return runCatching { prefsFlow.first() }.getOrDefault(AppUpdatePrefs())
    }

    suspend fun saveLastDownloadedTag(tagName: String) {
        val clean = tagName.trim()
        if (clean.isBlank()) return
        context.appUpdateDataStore.edit { prefs ->
            prefs[Keys.LAST_DOWNLOADED_TAG] = clean
        }
    }

    suspend fun saveGithubRepoSlug(repoInput: String) {
        context.appUpdateDataStore.edit { prefs ->
            prefs[Keys.GITHUB_REPO_SLUG] = repoInput.trim()
        }
    }
}
