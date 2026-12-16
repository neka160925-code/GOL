package com.example.data

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.example.data.network.TactiQNetworkClient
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
         * Normaliza una cadena de versión eliminando la "v"/"V" inicial, espacios
         * y posibles sufijos de pre-release/metadata (-rc1, +build).
         * Ejemplo: "v1.0.25" -> "1.0.25".
         */
        fun normalizeVersion(version: String): String {
            return version.trim()
                .trimStart('v', 'V')
                .trim()
                .substringBefore('-')
                .substringBefore('+')
                .trim()
        }

        /**
         * Compara numéricamente por segmentos (major.minor.patch...) dos versiones normalizadas.
         * Devuelve > 0 solo si [remoteTag] es estrictamente mayor que [localVersionOrTag],
         * < 0 si es menor, y 0 si son iguales o si alguna cadena no es numéricamente válida.
         */
        fun compareVersions(remoteTag: String, localVersionOrTag: String): Int {
            val remoteParts = extractNumericParts(remoteTag)
            val localParts = extractNumericParts(localVersionOrTag)
            if (remoteParts.isEmpty() || localParts.isEmpty()) {
                return 0
            }
            val maxLen = maxOf(remoteParts.size, localParts.size)
            for (i in 0 until maxLen) {
                val r = remoteParts.getOrElse(i) { 0 }
                val l = localParts.getOrElse(i) { 0 }
                if (r != l) return r.compareTo(l)
            }
            return 0
        }

        /**
         * Devuelve true estrictamente cuando [remoteTag] es mayor que [installedVersionName].
         * Nunca devuelve true si son iguales, menores o inválidas.
         */
        fun isStrictlyNewerVersion(remoteTag: String, installedVersionName: String): Boolean {
            return compareVersions(remoteTag, installedVersionName) > 0
        }

        private fun extractNumericParts(version: String): List<Int> {
            val core = normalizeVersion(version)
            if (core.isBlank()) return emptyList()
            val segments = core.split('.')
            if (segments.isEmpty()) return emptyList()
            val parsed = ArrayList<Int>(segments.size)
            for (rawSeg in segments) {
                val seg = rawSeg.trim()
                if (seg.isEmpty() || !seg.all { it.isDigit() }) {
                    return emptyList()
                }
                val value = seg.toIntOrNull() ?: return emptyList()
                parsed.add(value)
            }
            return parsed
        }
    }

    private val client: OkHttpClient
        get() = TactiQNetworkClient.apiClient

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

                val newerThanInstalled = isStrictlyNewerVersion(
                    remoteTag = tagName,
                    installedVersionName = installedVersionName
                )
                if (!newerThanInstalled) {
                    return@runCatching UpdateCheckOutcome.UpToDate(tagName)
                }

                val newerThanDownloaded = lastDownloadedTag.isBlank() ||
                    isStrictlyNewerVersion(
                        remoteTag = tagName,
                        installedVersionName = lastDownloadedTag
                    )
                if (!newerThanDownloaded) {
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
