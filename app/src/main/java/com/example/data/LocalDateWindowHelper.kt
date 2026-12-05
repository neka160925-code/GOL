package com.example.data

import android.os.Build
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Converts UTC ISO timestamps from external APIs to the device's local timezone
 * (ZoneId.systemDefault()) and applies a flexible ±12 hour window so late-night
 * matches in the Americas never vanish when UTC rolls over to the next day.
 */
object LocalDateWindowHelper {

    private const val TWELVE_HOURS_MS: Long = 12L * 60L * 60L * 1000L
    private const val ONE_DAY_MS: Long = 24L * 60L * 60L * 1000L

    fun parseUtcIsoToEpochMillis(dateIso: String): Long? {
        val raw = dateIso.trim()
        if (raw.isBlank()) return null

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            // 1. Strict UTC Instant (e.g. "2026-12-06T20:00:00Z", "2026-12-06T20:00:00.000Z")
            runCatching { return Instant.parse(raw).toEpochMilli() }
            // 2. ISO instant without seconds or with offset (e.g. "2026-12-06T20:00Z", "2026-12-06T15:00:00-05:00")
            runCatching { return OffsetDateTime.parse(raw).toInstant().toEpochMilli() }
            // 3. Offset without colon (e.g. "2026-12-06T20:00:00+0000")
            runCatching {
                val fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm[:ss][.SSS]XX", Locale.US)
                return OffsetDateTime.parse(raw, fmt).toInstant().toEpochMilli()
            }
            // 4. Date-time without explicit zone -> strictly interpret as ZoneOffset.UTC
            val normalized = if (' ' in raw && 'T' !in raw) raw.replace(' ', 'T') else raw
            runCatching {
                return LocalDateTime.parse(normalized, DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                    .atZone(ZoneOffset.UTC)
                    .toInstant()
                    .toEpochMilli()
            }
        }

        val utcTz = TimeZone.getTimeZone("UTC")
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mmXXX",
            "yyyy-MM-dd'T'HH:mm:ssZ",
            "yyyy-MM-dd'T'HH:mmZ",
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd'T'HH:mm",
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd HH:mm"
        )
        for (p in patterns) {
            try {
                val parser = SimpleDateFormat(p, Locale.US).apply {
                    timeZone = utcTz
                    isLenient = false
                }
                val parsed = parser.parse(raw)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
            }
        }
        return null
    }

    fun formatEpochToLocal(epochMs: Long): Pair<String, String> {
        if (epochMs <= 0L) return "--:--" to ""
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val localZone = ZoneId.systemDefault()
            val zdt = Instant.ofEpochMilli(epochMs).atZone(localZone)
            val timeStr = zdt.format(DateTimeFormatter.ofPattern("HH:mm", Locale.US))
            val dateStr = zdt.format(DateTimeFormatter.ofPattern("dd MMM", Locale("es", "ES")))
            return timeStr to dateStr
        }
        val parsed = Date(epochMs)
        val localTz = TimeZone.getDefault()
        val timeFmt = SimpleDateFormat("HH:mm", Locale.US).apply {
            timeZone = localTz
        }
        val dateFmt = SimpleDateFormat("dd MMM", Locale("es", "ES")).apply {
            timeZone = localTz
        }
        return timeFmt.format(parsed) to dateFmt.format(parsed)
    }

    fun espnYyyyMmDdOffset(nowMs: Long, daysOffset: Int): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val zone = ZoneId.systemDefault()
            val targetDate = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate().plusDays(daysOffset.toLong())
            return targetDate.format(DateTimeFormatter.BASIC_ISO_DATE)
        }
        val cal = Calendar.getInstance(TimeZone.getDefault()).apply {
            timeInMillis = nowMs
            add(Calendar.DAY_OF_YEAR, daysOffset)
        }
        return SimpleDateFormat("yyyyMMdd", Locale.US).apply {
            timeZone = TimeZone.getDefault()
        }.format(cal.time)
    }

    fun espnYyyyMmOffset(nowMs: Long, monthsOffset: Int): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val zone = ZoneId.systemDefault()
            val targetDate = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate().plusMonths(monthsOffset.toLong())
            return targetDate.format(DateTimeFormatter.ofPattern("yyyyMM", Locale.US))
        }
        val cal = Calendar.getInstance(TimeZone.getDefault()).apply {
            timeInMillis = nowMs
            add(Calendar.MONTH, monthsOffset)
        }
        return SimpleDateFormat("yyyyMM", Locale.US).apply {
            timeZone = TimeZone.getDefault()
        }.format(cal.time)
    }

    /**
     * Includes adjacent ±1 UTC/ESPN calendar days so late-night Americas matches
     * (whose UTC date is already tomorrow) are always retrieved from ESPN.
     */
    fun buildQueryDateParams(
        leagueSlug: String,
        option: DateFilterOption,
        nowMs: Long
    ): List<String?> {
        return when (option) {
            DateFilterOption.PAST_WEEK -> (1 downTo -7).map { espnYyyyMmDdOffset(nowMs, it) }
            DateFilterOption.YESTERDAY -> listOf(
                espnYyyyMmDdOffset(nowMs, -2),
                espnYyyyMmDdOffset(nowMs, -1),
                espnYyyyMmDdOffset(nowMs, 0)
            )
            DateFilterOption.TODAY -> listOf(
                null,
                espnYyyyMmDdOffset(nowMs, -1),
                espnYyyyMmDdOffset(nowMs, 0),
                espnYyyyMmDdOffset(nowMs, 1)
            )
            DateFilterOption.TOMORROW -> listOf(
                espnYyyyMmDdOffset(nowMs, 0),
                espnYyyyMmDdOffset(nowMs, 1),
                espnYyyyMmDdOffset(nowMs, 2)
            )
            DateFilterOption.NEXT_DAYS -> (-1..15).map { espnYyyyMmDdOffset(nowMs, it) }
        }.let { list ->
            if (leagueSlug == "all" && option == DateFilterOption.NEXT_DAYS) {
                (listOf(null) + (-1..10).map { espnYyyyMmDdOffset(nowMs, it) }).distinct()
            } else {
                list.distinct()
            }
        }
    }

    /**
     * Evaluates match timestamps converted to ZoneId.systemDefault() with a flexible ±12h
     * window around the target local day/range boundaries.
     */
    fun filterMatchesForDateOption(
        matches: List<FootballMatch>,
        option: DateFilterOption,
        nowMs: Long
    ): List<FootballMatch> {
        val (todayStartMs, todayEndMs) = localDayBoundsMs(nowMs, 0)
        val (yesterdayStartMs, yesterdayEndMs) = localDayBoundsMs(nowMs, -1)
        val (tomorrowStartMs, tomorrowEndMs) = localDayBoundsMs(nowMs, 1)
        val (pastWeekStartMs, _) = localDayBoundsMs(nowMs, -7)
        val (_, next14EndMs) = localDayBoundsMs(nowMs, 14)

        val todayKey = localDayKeyOffset(nowMs, 0)
        val yesterdayKey = localDayKeyOffset(nowMs, -1)
        val tomorrowKey = localDayKeyOffset(nowMs, 1)

        return matches.filter { match ->
            val matchEpoch = match.dateIso.takeIf { it.isNotBlank() }?.let { parseUtcIsoToEpochMillis(it) }
                ?: match.dateEpochMs.takeIf { it > 0L }
            if (matchEpoch == null || matchEpoch <= 0L) {
                return@filter when (option) {
                    DateFilterOption.TODAY -> true
                    DateFilterOption.NEXT_DAYS -> match.status != MatchStatus.POST
                    DateFilterOption.PAST_WEEK -> match.status == MatchStatus.POST
                    else -> false
                }
            }

            val matchLocalDayKey = localDayKey(matchEpoch)

            when (option) {
                DateFilterOption.PAST_WEEK -> {
                    match.status == MatchStatus.POST &&
                        matchEpoch in (pastWeekStartMs - TWELVE_HOURS_MS)..(todayEndMs + TWELVE_HOURS_MS)
                }

                DateFilterOption.YESTERDAY -> {
                    if (matchLocalDayKey == yesterdayKey) {
                        true
                    } else {
                        matchEpoch in (yesterdayStartMs - TWELVE_HOURS_MS)..(yesterdayEndMs + TWELVE_HOURS_MS) &&
                            matchLocalDayKey != tomorrowKey &&
                            (match.status == MatchStatus.POST || matchEpoch <= yesterdayEndMs + TWELVE_HOURS_MS)
                    }
                }

                DateFilterOption.TODAY -> {
                    when {
                        match.status == MatchStatus.LIVE -> true
                        matchLocalDayKey == todayKey -> true
                        matchEpoch in (todayStartMs - TWELVE_HOURS_MS)..(todayEndMs + TWELVE_HOURS_MS) -> {
                            // Keep upcoming games near midnight/next morning and recent evening results within ±12h
                            match.status != MatchStatus.POST || matchEpoch >= (todayStartMs - TWELVE_HOURS_MS)
                        }
                        else -> false
                    }
                }

                DateFilterOption.TOMORROW -> {
                    match.status != MatchStatus.POST && (
                        matchLocalDayKey == tomorrowKey ||
                            (matchEpoch in (tomorrowStartMs - TWELVE_HOURS_MS)..(tomorrowEndMs + TWELVE_HOURS_MS) &&
                                matchEpoch >= todayStartMs)
                        )
                }

                DateFilterOption.NEXT_DAYS -> {
                    match.status != MatchStatus.POST &&
                        matchEpoch in (todayStartMs - TWELVE_HOURS_MS)..(next14EndMs + TWELVE_HOURS_MS)
                }
            }
        }
    }

    private fun localDayBoundsMs(nowMs: Long, daysOffset: Int): Pair<Long, Long> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val zone = ZoneId.systemDefault()
            val localDate: LocalDate = Instant.ofEpochMilli(nowMs)
                .atZone(zone)
                .toLocalDate()
                .plusDays(daysOffset.toLong())
            val startMs = localDate.atStartOfDay(zone).toInstant().toEpochMilli()
            val endMs = localDate.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L
            return startMs to endMs
        }
        val cal = Calendar.getInstance(TimeZone.getDefault()).apply {
            timeInMillis = nowMs
            add(Calendar.DAY_OF_YEAR, daysOffset)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startMs = cal.timeInMillis
        val endMs = startMs + ONE_DAY_MS - 1L
        return startMs to endMs
    }

    fun localDayKey(epochMs: Long): String = localDayKeyOffset(epochMs, 0)

    fun localDayKeyOffset(epochMs: Long, daysOffset: Int): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            return Instant.ofEpochMilli(epochMs)
                .atZone(ZoneId.systemDefault())
                .toLocalDate()
                .plusDays(daysOffset.toLong())
                .format(DateTimeFormatter.ISO_LOCAL_DATE)
        }
        val cal = Calendar.getInstance(TimeZone.getDefault()).apply {
            timeInMillis = epochMs
            add(Calendar.DAY_OF_YEAR, daysOffset)
        }
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getDefault()
        }.format(cal.time)
    }
}
