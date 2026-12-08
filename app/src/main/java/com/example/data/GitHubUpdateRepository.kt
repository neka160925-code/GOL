package com.example.data

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

data class GitHubAppUpdateInfo(
    val tagName: String,
    val releaseTitle: String,
    val releaseNotes: String,
    val apkDownloadUrl: String,
    val apkFileName: String,
    val apkSizeBytes: Long,
    val htmlUrl: String
) {
    val apkSizeMbDisplay: String
        get() = if (apkSizeBytes > 0L) {
            String.format(Locale.US, "%.1f MB", apkSizeBytes / (1024.0 * 1024.0))
        } else ""
}

sealed interface UpdateCheckOutcome {
    data class UpdateAvailable(val info: GitHubAppUpdateInfo) : UpdateCheckOutcome
    data class UpToDate(val latestTag: String) : UpdateCheckOutcome
    data object NotConfigured : UpdateCheckOutcome
    data class Failed(val reason: String) : UpdateCheckOutcome
}

class GitHubUpdateRepository {

    companion object {
        private const val TAG = "GitHubUpdateRepository"
        const val DEFAULT_GITHUB_BASE_URL = "https://github.com"
        const val DEFAULT_GITHUB_OWNER = "neka160925-code"
        const val DEFAULT_GITHUB_REPO = "GOL"
        const val DEFAULT_GITHUB_REPO_URL =
            "$DEFAULT_GITHUB_BASE_URL/$DEFAULT_GITHUB_OWNER/$DEFAULT_GITHUB_REPO"

        /**
         * Normalizes "owner/repo", "https://github.com/owner/repo", or full GitHub API URLs
         * into "https://api.github.com/repos/owner/repo/releases/latest".
         * If only "https://github.com" is passed, falls back to neka160925-code/GOL.
         */
        fun resolveLatestReleaseEndpoint(rawRepoOrUrl: String): String? {
            val trimmed = rawRepoOrUrl.trim().trimEnd('/')
            if (trimmed.isBlank()) return null

            if (trimmed.equals(DEFAULT_GITHUB_BASE_URL, ignoreCase = true) ||
                trimmed.equals("http://github.com", ignoreCase = true)
            ) {
                return "https://api.github.com/repos/$DEFAULT_GITHUB_OWNER/$DEFAULT_GITHUB_REPO/releases/latest"
            }

            if (trimmed.startsWith("https://api.github.com/repos/", ignoreCase = true)) {
                return if (trimmed.endsWith("/releases/latest", ignoreCase = true)) {
                    trimmed
                } else {
                    "$trimmed/releases/latest"
                }
            }

            val withoutScheme = trimmed
                .removePrefix("https://github.com/")
                .removePrefix("http://github.com/")
                .removePrefix("github.com/")
                .trimStart('/')

            val parts = withoutScheme.split('/').filter { it.isNotBlank() }
            if (parts.size < 2) return null
            val owner = parts[0]
            val repo = parts[1].removeSuffix(".git")
            if (owner.isBlank() || repo.isBlank()) return null
            return "https://api.github.com/repos/$owner/$repo/releases/latest"
        }

        fun normalizeRepoDisplay(rawRepoOrUrl: String): String {
            val trimmed = rawRepoOrUrl.trim().trimEnd('/')
            if (trimmed.isBlank()) return ""
            if (trimmed.equals(DEFAULT_GITHUB_BASE_URL, ignoreCase = true) ||
                trimmed.equals("http://github.com", ignoreCase = true)
            ) {
                return DEFAULT_GITHUB_BASE_URL
            }
            val clean = trimmed
                .removePrefix("https://api.github.com/repos/")
                .removePrefix("https://github.com/")
                .removePrefix("http://github.com/")
                .removePrefix("github.com/")
                .trimStart('/')
            val parts = clean.split('/').filter { it.isNotBlank() }
            return if (parts.size >= 2) {
                "$DEFAULT_GITHUB_BASE_URL/${parts[0]}/${parts[1].removeSuffix(".git")}"
            } else {
                trimmed
            }
        }

        /**
         * Returns > 0 if [remoteTag] represents a strictly newer version than [localVersionOrTag].
         */
        fun compareVersions(remoteTag: String, localVersionOrTag: String): Int {
            val remoteParts = extractNumericParts(remoteTag)
            val localParts = extractNumericParts(localVersionOrTag)
            if (remoteParts.isNotEmpty() && localParts.isNotEmpty()) {
                val maxLen = maxOf(remoteParts.size, localParts.size)
                for (i in 0 until maxLen) {
                    val r = remoteParts.getOrElse(i) { 0 }
                    val l = localParts.getOrElse(i) { 0 }
                    if (r != l) return r.compareTo(l)
                }
                return 0
            }
            val rClean = remoteTag.trim().removePrefix("v").removePrefix("V")
            val lClean = localVersionOrTag.trim().removePrefix("v").removePrefix("V")
            return if (rClean.equals(lClean, ignoreCase = true)) 0 else 1
        }

        private fun extractNumericParts(version: String): List<Int> {
            val core = version.trim()
                .removePrefix("v")
                .removePrefix("V")
                .substringBefore('-')
                .substringBefore('+')
            if (core.isBlank()) return emptyList()
            val segments = core.split('.')
            val parsed = segments.mapNotNull { seg ->
                seg.trim().takeWhile { it.isDigit() }.toIntOrNull()
            }
            return if (parsed.size == segments.size) parsed else emptyList()
        }
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    suspend fun checkForUpdate(
        repoOrUrl: String,
        installedVersionName: String,
        lastDownloadedTag: String
    ): UpdateCheckOutcome = withContext(Dispatchers.IO) {
        val endpoint = resolveLatestReleaseEndpoint(repoOrUrl)
            ?: return@withContext UpdateCheckOutcome.NotConfigured

        runCatching {
            val sep = if ('?' in endpoint) '&' else '?'
            val request = Request.Builder()
                .url("${endpoint}${sep}_t=${System.currentTimeMillis()}")
                .cacheControl(okhttp3.CacheControl.FORCE_NETWORK)
                .header("Cache-Control", "no-cache")
                .header("Pragma", "no-cache")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "TactiQ-AI-Android")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (response.code == 404) {
                    return@runCatching UpdateCheckOutcome.Failed(
                        "Aún no hay Releases publicados en este repositorio (404)"
                    )
                }
                if (!response.isSuccessful) {
                    return@runCatching UpdateCheckOutcome.Failed("HTTP ${response.code}")
                }
                val body = response.body?.string().orEmpty().trim()
                if (body.isBlank()) {
                    return@runCatching UpdateCheckOutcome.Failed("Respuesta vacía")
                }
                if (!body.startsWith("{")) {
                    return@runCatching UpdateCheckOutcome.NotConfigured
                }
                val json = JSONObject(body)
                if (json.optBoolean("draft", false)) {
                    return@runCatching UpdateCheckOutcome.UpToDate(installedVersionName)
                }

                val tagName = json.optString("tag_name").trim()
                if (tagName.isBlank()) {
                    return@runCatching UpdateCheckOutcome.Failed("Sin tag_name en el Release")
                }

                val newerThanInstalled = compareVersions(tagName, installedVersionName) > 0
                val newerThanDownloaded = lastDownloadedTag.isBlank() ||
                    compareVersions(tagName, lastDownloadedTag) > 0

                if (!newerThanInstalled || !newerThanDownloaded) {
                    return@runCatching UpdateCheckOutcome.UpToDate(tagName)
                }

                val assets = json.optJSONArray("assets") ?: JSONArray()
                var apkUrl = ""
                var apkName = ""
                var apkSize = 0L

                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name")
                    val downloadUrl = asset.optString("browser_download_url")
                    val contentType = asset.optString("content_type")
                    val isApk = name.endsWith(".apk", ignoreCase = true) ||
                        downloadUrl.endsWith(".apk", ignoreCase = true) ||
                        contentType.equals("application/vnd.android.package-archive", ignoreCase = true)
                    if (isApk && downloadUrl.isNotBlank()) {
                        val isPreferredDebugApk = name.equals("app-debug.apk", ignoreCase = true)
                        if (apkUrl.isBlank() || isPreferredDebugApk) {
                            apkUrl = downloadUrl
                            apkName = name
                            apkSize = asset.optLong("size", 0L)
                            if (isPreferredDebugApk) break
                        }
                    }
                }

                if (apkUrl.isBlank()) {
                    return@runCatching UpdateCheckOutcome.Failed(
                        "Release $tagName encontrado sin archivo .apk adjunto"
                    )
                }

                val title = json.optString("name").ifBlank { "TactiQ AI $tagName" }
                val notes = json.optString("body").trim()
                val htmlUrl = json.optString("html_url")

                UpdateCheckOutcome.UpdateAvailable(
                    GitHubAppUpdateInfo(
                        tagName = tagName,
                        releaseTitle = title,
                        releaseNotes = notes,
                        apkDownloadUrl = apkUrl,
                        apkFileName = apkName,
                        apkSizeBytes = apkSize,
                        htmlUrl = htmlUrl
                    )
                )
            }
        }.getOrElse { e ->
            Log.w(TAG, "GitHub release check failed: ${e.message}")
            UpdateCheckOutcome.Failed(e.localizedMessage ?: "Error de red")
        }
    }
}
