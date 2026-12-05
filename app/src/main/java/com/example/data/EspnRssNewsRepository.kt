package com.example.data

import android.util.Log
import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class RssNewsHeadline(
    val title: String,
    val description: String,
    val sourceLabel: String,
    val ageLabel: String,
    val publishedEpochMs: Long,
    val matchedTeam: String
)

/**
 * Silently reads free public ESPN RSS news feeds (espn.com.mx soccer/general and nfl/noticias)
 * and extracts team-relevant headlines published in the last 48 hours.
 */
class EspnRssNewsRepository {

    companion object {
        private const val TAG = "EspnRssNewsRepo"
        private const val FORTY_EIGHT_HOURS_MS = 48L * 60L * 60L * 1000L
        private const val FEED_CACHE_TTL_MS = 10L * 60L * 1000L

        private val SOCCER_FEEDS = listOf(
            "ESPN MX Fútbol" to "https://www.espn.com.mx/espn/rss/futbol/noticias",
            "ESPN MX Portada" to "https://www.espn.com.mx/espn/rss/noticias",
            "ESPN Deportes" to "https://espndeportes.espn.com/espn/rss/futbol/noticias"
        )

        private val AMERICAN_FEEDS = listOf(
            "ESPN MX NFL" to "https://www.espn.com.mx/espn/rss/nfl/noticias",
            "ESPN MX Portada" to "https://www.espn.com.mx/espn/rss/noticias",
            "ESPN NFL" to "https://www.espn.com/espn/rss/nfl/news"
        )

        private val GENERIC_TEAM_TOKENS = setOf(
            "fc", "cf", "sc", "ac", "cd", "ud", "rc", "rcd", "ca", "club", "atletico",
            "real", "deportivo", "sporting", "united", "city", "saint", "san", "santa",
            "los", "las", "del", "de", "la", "el", "the", "new", "state", "university"
        )
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    private val feedCache = ConcurrentHashMap<String, Pair<Long, List<ParsedRssItem>>>()

    private data class ParsedRssItem(
        val title: String,
        val description: String,
        val pubEpochMs: Long,
        val sourceLabel: String
    )

    suspend fun fetchRecentMatchHeadlines(match: FootballMatch): List<RssNewsHeadline> =
        withContext(Dispatchers.IO) {
            runCatching {
                val feeds = if (match.sport == SportMode.AMERICAN_FOOTBALL) {
                    AMERICAN_FEEDS
                } else {
                    SOCCER_FEEDS
                }
                val nowMs = System.currentTimeMillis()
                val cutoffMs = nowMs - FORTY_EIGHT_HOURS_MS

                val allItems = coroutineScope {
                    feeds.map { (sourceName, url) ->
                        async(Dispatchers.IO) {
                            runCatching { fetchFeedCached(sourceName, url, nowMs) }
                                .getOrDefault(emptyList())
                        }
                    }.awaitAll().flatten()
                }

                val homeTerms = buildTeamSearchTerms(match.homeTeam)
                val awayTerms = buildTeamSearchTerms(match.awayTeam)

                allItems
                    .filter { it.pubEpochMs in cutoffMs..(nowMs + 3_600_000L) || it.pubEpochMs == 0L }
                    .mapNotNull { item ->
                        val haystack = normalize("${item.title} ${item.description}")
                        val hitsHome = matchesAnyTerm(haystack, homeTerms)
                        val hitsAway = matchesAnyTerm(haystack, awayTerms)
                        if (!hitsHome && !hitsAway) return@mapNotNull null
                        val matchedLabel = when {
                            hitsHome && hitsAway -> "${match.homeTeam.shortName} / ${match.awayTeam.shortName}"
                            hitsHome -> match.homeTeam.shortName
                            else -> match.awayTeam.shortName
                        }
                        RssNewsHeadline(
                            title = item.title,
                            description = item.description.take(180),
                            sourceLabel = item.sourceLabel,
                            ageLabel = formatAgeLabel(item.pubEpochMs, nowMs),
                            publishedEpochMs = item.pubEpochMs,
                            matchedTeam = matchedLabel
                        )
                    }
                    .distinctBy { normalize(it.title).take(48) }
                    .sortedByDescending { it.publishedEpochMs }
                    .take(8)
            }.onFailure { err ->
                Log.w(TAG, "Silent RSS read skipped: ${err.message}")
            }.getOrDefault(emptyList())
        }

    private fun fetchFeedCached(
        sourceName: String,
        url: String,
        nowMs: Long
    ): List<ParsedRssItem> {
        val cached = feedCache[url]
        if (cached != null && nowMs - cached.first < FEED_CACHE_TTL_MS) {
            return cached.second
        }
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/rss+xml, application/xml, text/xml")
            .header("User-Agent", "TactiQAI/1.0")
            .build()
        val xmlBody = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            resp.body?.string().orEmpty()
        }
        if (xmlBody.isBlank()) return emptyList()
        val parsed = parseRssXml(xmlBody, sourceName)
        if (parsed.isNotEmpty()) {
            feedCache[url] = nowMs to parsed
        }
        return parsed
    }

    private fun parseRssXml(xmlBody: String, sourceName: String): List<ParsedRssItem> {
        val items = mutableListOf<ParsedRssItem>()
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(StringReader(xmlBody))

        var insideItem = false
        var currentTag = ""
        var title = ""
        var description = ""
        var pubDate = ""

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    val tagName = parser.name.orEmpty().lowercase(Locale.US)
                    if (tagName == "item" || tagName == "entry") {
                        insideItem = true
                        title = ""
                        description = ""
                        pubDate = ""
                    } else if (insideItem) {
                        currentTag = tagName
                    }
                }
                XmlPullParser.TEXT -> {
                    if (insideItem) {
                        val txt = parser.text.orEmpty()
                        when (currentTag) {
                            "title" -> title += txt
                            "description", "summary" -> description += txt
                            "pubdate", "published", "updated" -> pubDate += txt
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val tagName = parser.name.orEmpty().lowercase(Locale.US)
                    if (tagName == "item" || tagName == "entry") {
                        val cleanTitle = stripHtml(title).trim()
                        val cleanDesc = stripHtml(description).trim()
                        val epoch = parseRssDateMillis(pubDate.trim())
                        if (cleanTitle.isNotBlank()) {
                            items.add(
                                ParsedRssItem(
                                    title = cleanTitle,
                                    description = cleanDesc,
                                    pubEpochMs = epoch,
                                    sourceLabel = sourceName
                                )
                            )
                        }
                        insideItem = false
                    }
                    currentTag = ""
                }
            }
            eventType = parser.next()
        }
        return items
    }

    private fun parseRssDateMillis(raw: String): Long {
        if (raw.isBlank()) return 0L
        val patterns = listOf(
            "EEE, dd MMM yyyy HH:mm:ss Z",
            "EEE, dd MMM yyyy HH:mm:ss z",
            "dd MMM yyyy HH:mm:ss Z",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ssXXX"
        )
        for (p in patterns) {
            try {
                val fmt = SimpleDateFormat(p, Locale.US).apply {
                    if (p.endsWith("'Z'")) timeZone = TimeZone.getTimeZone("UTC")
                }
                val date = fmt.parse(raw)
                if (date != null) return date.time
            } catch (_: Exception) {
            }
        }
        return 0L
    }

    private fun buildTeamSearchTerms(team: TeamSummary): List<String> {
        val terms = linkedSetOf<String>()
        val normFull = normalize(team.name)
        val normShort = normalize(team.shortName)
        if (normFull.length >= 4) terms.add(normFull)
        if (normShort.length >= 4) terms.add(normShort)

        val splitTokens = (normFull.split(" ") + normShort.split(" "))
            .map { it.trim() }
            .filter { it.length >= 4 && it !in GENERIC_TEAM_TOKENS }
        terms.addAll(splitTokens)
        return terms.toList()
    }

    private fun matchesAnyTerm(haystack: String, terms: List<String>): Boolean {
        return terms.any { term ->
            Regex("\\b${Regex.escape(term)}\\b").containsMatchIn(haystack)
        }
    }

    private fun formatAgeLabel(pubEpochMs: Long, nowMs: Long): String {
        if (pubEpochMs <= 0L) return "Reciente"
        val diffHours = ((nowMs - pubEpochMs).coerceAtLeast(0L) / 3_600_000L).toInt()
        return when {
            diffHours < 1 -> "Hace <1h"
            diffHours < 24 -> "Hace ${diffHours}h"
            else -> "Hace ${diffHours / 24}d"
        }
    }

    private fun stripHtml(input: String): String =
        input.replace(Regex("<[^>]*>"), " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace(Regex("\\s+"), " ")

    private fun normalize(text: String): String {
        val decomposed = Normalizer.normalize(text.lowercase(Locale.US), Normalizer.Form.NFD)
        return decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
