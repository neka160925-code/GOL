package com.example.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

internal object EspnMarketOddsParser {

    fun parse(
        pickcenter: JSONArray? = null,
        odds: JSONArray? = null,
        isAmericanFootball: Boolean = false,
        homeAbbr: String = "",
        awayAbbr: String = "",
        homeName: String = "",
        awayName: String = ""
    ): MatchMarketOdds? {
        val candidates = buildList {
            if (pickcenter != null) {
                for (i in 0 until pickcenter.length()) {
                    pickcenter.optJSONObject(i)?.let(::add)
                }
            }
            if (odds != null) {
                for (i in 0 until odds.length()) {
                    odds.optJSONObject(i)?.let(::add)
                }
            }
        }
        if (candidates.isEmpty()) return null

        var best: MatchMarketOdds? = null
        var bestScore = -1
        for (obj in candidates) {
            val parsed = parseSingleObject(
                obj = obj,
                isAmericanFootball = isAmericanFootball,
                homeAbbr = homeAbbr,
                awayAbbr = awayAbbr,
                homeName = homeName,
                awayName = awayName
            ) ?: continue
            val richness = (if (parsed.has1X2Odds) 4 else 0) +
                (if (parsed.drawImpliedProbPct != null) 2 else 0) +
                (if (parsed.overUnderLine != null) 2 else 0) +
                (if (parsed.spreadValue != null) 2 else 0) +
                (if (parsed.spreadDetails.isNotBlank()) 1 else 0)
            if (richness > bestScore) {
                best = parsed
                bestScore = richness
            }
        }
        return best?.takeIf { it.hasAnyData }
    }

    private fun parseSingleObject(
        obj: JSONObject,
        isAmericanFootball: Boolean,
        homeAbbr: String,
        awayAbbr: String,
        homeName: String,
        awayName: String
    ): MatchMarketOdds? {
        val providerName = obj.optJSONObject("provider")?.optString("name").orEmpty().trim()
        val spreadDetails = obj.optString("details").orEmpty().trim()

        val moneylineObj = obj.optJSONObject("moneyline")
        val homeTeamOdds = obj.optJSONObject("homeTeamOdds")
        val awayTeamOdds = obj.optJSONObject("awayTeamOdds")
        val drawOddsObj = obj.optJSONObject("drawOdds")

        val homeMlRaw = extractOddsValue(moneylineObj?.optJSONObject("home"))
            .ifBlank { extractMoneyLineField(homeTeamOdds) }
        val awayMlRaw = extractOddsValue(moneylineObj?.optJSONObject("away"))
            .ifBlank { extractMoneyLineField(awayTeamOdds) }
        val drawMlRaw = if (isAmericanFootball) {
            ""
        } else {
            extractOddsValue(moneylineObj?.optJSONObject("draw"))
                .ifBlank { extractMoneyLineField(drawOddsObj) }
        }

        val homeRawProb = oddsToRawImpliedProb(homeMlRaw)
        val drawRawProb = if (isAmericanFootball) null else oddsToRawImpliedProb(drawMlRaw)
        val awayRawProb = oddsToRawImpliedProb(awayMlRaw)

        var homePct: Int? = null
        var drawPct: Int? = null
        var awayPct: Int? = null

        if (homeRawProb != null && awayRawProb != null) {
            if (!isAmericanFootball && drawRawProb != null) {
                val sum = homeRawProb + drawRawProb + awayRawProb
                if (sum > 0.0) {
                    val h = ((homeRawProb / sum) * 100.0).roundToInt().coerceIn(1, 98)
                    val d = ((drawRawProb / sum) * 100.0).roundToInt().coerceIn(1, 98)
                    val a = (100 - h - d).coerceIn(1, 98)
                    homePct = h
                    drawPct = d
                    awayPct = a
                }
            } else {
                val sum = homeRawProb + awayRawProb
                if (sum > 0.0) {
                    val h = ((homeRawProb / sum) * 100.0).roundToInt().coerceIn(1, 99)
                    homePct = h
                    awayPct = (100 - h).coerceIn(1, 99)
                }
            }
        }

        val pointSpreadObj = obj.optJSONObject("pointSpread")
        val homePointSpreadObj = pointSpreadObj?.optJSONObject("home")
        val awayPointSpreadObj = pointSpreadObj?.optJSONObject("away")

        val spreadFromHomePoint = extractSignedLineDouble(homePointSpreadObj)
        val spreadFromAwayPoint = extractSignedLineDouble(awayPointSpreadObj)?.let { -it }
        val spreadFromDetails = parseSpreadDetailsSignedHome(
            details = spreadDetails,
            homeAbbr = homeAbbr,
            awayAbbr = awayAbbr,
            homeName = homeName,
            awayName = awayName
        )
        val rawEspnSpread = obj.optDouble("spread", Double.NaN).takeIf { !it.isNaN() }
        val homeFavoriteFlag = if (homeTeamOdds?.has("favorite") == true) {
            homeTeamOdds.optBoolean("favorite", false)
        } else null
        val awayFavoriteFlag = if (awayTeamOdds?.has("favorite") == true) {
            awayTeamOdds.optBoolean("favorite", false)
        } else null

        val spreadValue = spreadFromHomePoint
            ?: spreadFromAwayPoint
            ?: spreadFromDetails
            ?: rawEspnSpread?.let { raw ->
                val mag = abs(raw)
                when {
                    mag < 0.05 -> 0.0
                    homeFavoriteFlag == true && awayFavoriteFlag == false -> -mag
                    awayFavoriteFlag == true && homeFavoriteFlag == false -> mag
                    else -> raw
                }
            }

        val homeSpreadOddsRaw = extractOddsValue(homePointSpreadObj)
            .ifBlank { formatNumericOdds(homeTeamOdds?.opt("spreadOdds")) }
        val awaySpreadOddsRaw = extractOddsValue(awayPointSpreadObj)
            .ifBlank { formatNumericOdds(awayTeamOdds?.opt("spreadOdds")) }
        val homeSpreadRawProb = oddsToRawImpliedProb(homeSpreadOddsRaw)
        val awaySpreadRawProb = oddsToRawImpliedProb(awaySpreadOddsRaw)
        var homeSpreadPct: Int? = null
        var awaySpreadPct: Int? = null
        if (homeSpreadRawProb != null && awaySpreadRawProb != null) {
            val sum = homeSpreadRawProb + awaySpreadRawProb
            if (sum > 0.0) {
                val hSp = ((homeSpreadRawProb / sum) * 100.0).roundToInt().coerceIn(3, 97)
                homeSpreadPct = hSp
                awaySpreadPct = (100 - hSp).coerceIn(3, 97)
            }
        }

        val totalObj = obj.optJSONObject("total")
        val overUnderDirect = obj.optDouble("overUnder", Double.NaN).takeIf { !it.isNaN() && it > 0.0 }
        val overUnderFromTotal = extractLineDouble(totalObj?.optJSONObject("over"))
            ?: extractLineDouble(totalObj?.optJSONObject("under"))
        val overUnderLine = overUnderDirect ?: overUnderFromTotal

        val overOddsRaw = extractOddsValue(totalObj?.optJSONObject("over"))
            .ifBlank { formatNumericOdds(obj.opt("overOdds")) }
        val underOddsRaw = extractOddsValue(totalObj?.optJSONObject("under"))
            .ifBlank { formatNumericOdds(obj.opt("underOdds")) }

        val overRawProb = oddsToRawImpliedProb(overOddsRaw)
        val underRawProb = oddsToRawImpliedProb(underOddsRaw)
        var overPct: Int? = null
        var underPct: Int? = null
        if (overRawProb != null && underRawProb != null) {
            val sum = overRawProb + underRawProb
            if (sum > 0.0) {
                val o = ((overRawProb / sum) * 100.0).roundToInt().coerceIn(1, 99)
                overPct = o
                underPct = (100 - o).coerceIn(1, 99)
            }
        } else if (overRawProb != null) {
            val o = (overRawProb * 100.0).roundToInt().coerceIn(5, 95)
            overPct = o
            underPct = 100 - o
        } else if (underRawProb != null) {
            val u = (underRawProb * 100.0).roundToInt().coerceIn(5, 95)
            underPct = u
            overPct = 100 - u
        }

        val result = MatchMarketOdds(
            providerName = providerName,
            homeMoneyline = normalizeDisplayOdds(homeMlRaw),
            drawMoneyline = normalizeDisplayOdds(drawMlRaw),
            awayMoneyline = normalizeDisplayOdds(awayMlRaw),
            homeImpliedProbPct = homePct,
            drawImpliedProbPct = drawPct,
            awayImpliedProbPct = awayPct,
            overUnderLine = overUnderLine,
            overOdds = normalizeDisplayOdds(overOddsRaw),
            underOdds = normalizeDisplayOdds(underOddsRaw),
            overImpliedProbPct = overPct,
            underImpliedProbPct = underPct,
            spreadDetails = spreadDetails,
            spreadValue = spreadValue,
            homeSpreadOdds = normalizeDisplayOdds(homeSpreadOddsRaw),
            awaySpreadOdds = normalizeDisplayOdds(awaySpreadOddsRaw),
            homeSpreadImpliedProbPct = homeSpreadPct,
            awaySpreadImpliedProbPct = awaySpreadPct
        )
        return result.takeIf { it.hasAnyData }
    }

    private fun extractOddsValue(sideObj: JSONObject?): String {
        if (sideObj == null) return ""
        val close = sideObj.optJSONObject("close")
        val open = sideObj.optJSONObject("open")
        val candidates = listOf(
            close?.opt("odds"),
            close?.opt("american"),
            sideObj.opt("odds"),
            sideObj.opt("moneyLine"),
            open?.opt("odds"),
            open?.opt("american")
        )
        for (c in candidates) {
            val formatted = formatNumericOdds(c)
            if (formatted.isNotBlank()) return formatted
        }
        return ""
    }

    private fun extractMoneyLineField(teamOddsObj: JSONObject?): String {
        if (teamOddsObj == null) return ""
        val direct = formatNumericOdds(teamOddsObj.opt("moneyLine"))
        if (direct.isNotBlank()) return direct
        val current = teamOddsObj.optJSONObject("current")?.optJSONObject("moneyLine")
        val currentAlt = formatNumericOdds(current?.opt("american"))
            .ifBlank { formatNumericOdds(current?.opt("decimal")) }
        if (currentAlt.isNotBlank()) return currentAlt
        return formatNumericOdds(teamOddsObj.opt("american"))
    }

    private fun extractLineDouble(sideObj: JSONObject?): Double? {
        if (sideObj == null) return null
        val raw = sideObj.optJSONObject("close")?.optString("line").orEmpty()
            .ifBlank { sideObj.optJSONObject("open")?.optString("line").orEmpty() }
            .ifBlank { sideObj.optString("line").orEmpty() }
            .trim()
        if (raw.isBlank()) return null
        val match = Regex("""(\d+(?:\.\d+)?)""").find(raw) ?: return null
        return match.groupValues.getOrNull(1)?.toDoubleOrNull()?.takeIf { it > 0.0 }
    }

    private fun extractSignedLineDouble(sideObj: JSONObject?): Double? {
        if (sideObj == null) return null
        val raw = sideObj.optJSONObject("close")?.optString("line").orEmpty()
            .ifBlank { sideObj.optJSONObject("open")?.optString("line").orEmpty() }
            .ifBlank { sideObj.optString("line").orEmpty() }
            .trim()
        if (raw.isBlank()) return null
        if (raw.equals("PK", ignoreCase = true) || raw.equals("EVEN", ignoreCase = true) || raw.equals("EV", ignoreCase = true)) {
            return 0.0
        }
        val match = Regex("""([+-]?\d+(?:\.\d+)?)""").find(raw) ?: return null
        return match.groupValues.getOrNull(1)?.toDoubleOrNull()
    }

    private fun parseSpreadDetailsSignedHome(
        details: String,
        homeAbbr: String,
        awayAbbr: String,
        homeName: String,
        awayName: String
    ): Double? {
        val clean = details.trim()
        if (clean.isBlank()) return null
        if (clean.equals("EVEN", ignoreCase = true) || clean.equals("EV", ignoreCase = true) || clean.startsWith("PK", ignoreCase = true)) {
            return 0.0
        }
        val m = Regex("""([A-Za-z0-9.&'-]+)\s+([+-]?\d+(?:\.\d+)?)""").find(clean) ?: return null
        val tok = m.groupValues.getOrNull(1)?.trim()?.lowercase(Locale.US).orEmpty()
        val num = m.groupValues.getOrNull(2)?.toDoubleOrNull() ?: return null
        val mag = abs(num)
        if (mag < 0.05) return 0.0
        val homeKeys = listOf(homeAbbr, homeName).map { it.trim().lowercase(Locale.US) }.filter { it.isNotBlank() }
        val awayKeys = listOf(awayAbbr, awayName).map { it.trim().lowercase(Locale.US) }.filter { it.isNotBlank() }
        val isHome = homeKeys.any { it == tok || it.contains(tok) || tok.contains(it) }
        val isAway = awayKeys.any { it == tok || it.contains(tok) || tok.contains(it) }
        return when {
            isAway && !isHome -> if (num <= 0.0) mag else -mag
            isHome && !isAway -> if (num <= 0.0) -mag else mag
            else -> null
        }
    }

    private fun formatNumericOdds(raw: Any?): String {
        if (raw == null || raw == JSONObject.NULL) return ""
        return when (raw) {
            is Int -> if (raw == 0) "" else if (raw > 0) "+$raw" else "$raw"
            is Long -> if (raw == 0L) "" else if (raw > 0L) "+$raw" else "$raw"
            is Double -> {
                if (raw.isNaN() || raw == 0.0) ""
                else if (abs(raw) >= 100.0) {
                    val i = raw.roundToInt()
                    if (i > 0) "+$i" else "$i"
                } else if (raw > 1.0 && raw < 99.0) {
                    String.format(Locale.US, "%.2f", raw)
                } else ""
            }
            is String -> {
                val trimmed = raw.trim()
                if (trimmed.isBlank() || trimmed.equals("null", true) || trimmed.equals("off", true)) ""
                else trimmed
            }
            else -> ""
        }
    }

    private fun normalizeDisplayOdds(raw: String): String {
        val t = raw.trim()
        if (t.isBlank()) return ""
        if (t.equals("EVEN", ignoreCase = true) || t.equals("EV", ignoreCase = true)) return "+100"
        val asInt = t.toIntOrNull()
        if (asInt != null && abs(asInt) >= 100) {
            return if (asInt > 0 && !t.startsWith("+")) "+$asInt" else t
        }
        return t
    }

    internal fun oddsToRawImpliedProb(raw: String): Double? {
        val clean = raw.trim().uppercase(Locale.US)
        if (clean.isBlank()) return null
        if (clean == "EVEN" || clean == "EV" || clean == "PK") return 0.50

        // American format (+150, -135)
        val americanInt = clean.toIntOrNull()
        if (americanInt != null && abs(americanInt) >= 100) {
            return if (americanInt < 0) {
                abs(americanInt).toDouble() / (abs(americanInt).toDouble() + 100.0)
            } else {
                100.0 / (americanInt.toDouble() + 100.0)
            }
        }

        // Decimal format (e.g. 1.85, 3.20)
        val decimal = clean.toDoubleOrNull()
        if (decimal != null && decimal > 1.01 && decimal < 100.0 && !clean.startsWith("+") && !clean.startsWith("-")) {
            return 1.0 / decimal
        }
        return null
    }
}
