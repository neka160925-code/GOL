package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.appUpdateDataStore: DataStore<Preferences> by preferencesDataStore(name = "tactiq_app_update")

data class AppUpdatePrefs(
    val installedVersionName: String = "",
    val lastDownloadedTag: String = "",
    val githubRepoSlug: String = "",
    val activeDownloadTag: String = "",
    val activeDownloadId: Long = -1L,
    val downloadedApkPath: String = ""
)

class AppUpdatePreferencesRepository(private val context: Context) {

    private object Keys {
        val INSTALLED_VERSION_NAME = stringPreferencesKey("installed_version_name")
        val LAST_DOWNLOADED_TAG = stringPreferencesKey("last_downloaded_tag")
        val GITHUB_REPO_SLUG = stringPreferencesKey("github_repo_slug")
        val ACTIVE_DOWNLOAD_TAG = stringPreferencesKey("active_download_tag")
        val ACTIVE_DOWNLOAD_ID = longPreferencesKey("active_download_id")
        val DOWNLOADED_APK_PATH = stringPreferencesKey("downloaded_apk_path")
    }

    val prefsFlow: Flow<AppUpdatePrefs> = context.appUpdateDataStore.data.map { prefs ->
        AppUpdatePrefs(
            installedVersionName = prefs[Keys.INSTALLED_VERSION_NAME].orEmpty(),
            lastDownloadedTag = prefs[Keys.LAST_DOWNLOADED_TAG].orEmpty(),
            githubRepoSlug = prefs[Keys.GITHUB_REPO_SLUG].orEmpty(),
            activeDownloadTag = prefs[Keys.ACTIVE_DOWNLOAD_TAG].orEmpty(),
            activeDownloadId = prefs[Keys.ACTIVE_DOWNLOAD_ID] ?: -1L,
            downloadedApkPath = prefs[Keys.DOWNLOADED_APK_PATH].orEmpty()
        )
    }

    suspend fun getSnapshot(): AppUpdatePrefs {
        return runCatching { prefsFlow.first() }.getOrDefault(AppUpdatePrefs())
    }

    suspend fun syncInstalledVersion(currentVersionName: String): String {
        val clean = currentVersionName.trim()
        if (clean.isBlank()) return getSnapshot().installedVersionName
        context.appUpdateDataStore.edit { prefs ->
            prefs[Keys.INSTALLED_VERSION_NAME] = clean
        }
        return clean
    }

    suspend fun saveActiveDownload(tagName: String, downloadId: Long) {
        val cleanTag = tagName.trim()
        if (cleanTag.isBlank() || downloadId <= 0L) return
        context.appUpdateDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_DOWNLOAD_TAG] = cleanTag
            prefs[Keys.ACTIVE_DOWNLOAD_ID] = downloadId
        }
    }

    suspend fun clearActiveDownload() {
        context.appUpdateDataStore.edit { prefs ->
            prefs.remove(Keys.ACTIVE_DOWNLOAD_TAG)
            prefs.remove(Keys.ACTIVE_DOWNLOAD_ID)
        }
    }

    suspend fun saveCompletedDownload(tagName: String, apkPath: String) {
        val cleanTag = tagName.trim()
        context.appUpdateDataStore.edit { prefs ->
            if (cleanTag.isNotBlank()) {
                prefs[Keys.LAST_DOWNLOADED_TAG] = cleanTag
            }
            if (apkPath.isNotBlank()) {
                prefs[Keys.DOWNLOADED_APK_PATH] = apkPath
            }
            prefs.remove(Keys.ACTIVE_DOWNLOAD_TAG)
            prefs.remove(Keys.ACTIVE_DOWNLOAD_ID)
        }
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
