package com.example.data.util

import com.example.data.model.SlipHorizon
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Single default timezone helper for Pius Tz AI:
 * Dar es Salaam time (Africa/Dar_es_Salaam, EAT / UTC+3).
 *
 * Uses java.text.SimpleDateFormat + java.util.TimeZone so it works cleanly on minSdk 24+
 * without requiring core library desugaring.
 */
object EatTime {

    const val ZONE_ID = "Africa/Dar_es_Salaam"
    const val LABEL = "EAT"
    const val DISPLAY_NAME = "Africa/Dar_es_Salaam (EAT / UTC+3)"

    private val eatTimeZone: TimeZone
        get() = TimeZone.getTimeZone(ZONE_ID)

    private val utcTimeZone: TimeZone
        get() = TimeZone.getTimeZone("UTC")

    fun todayDateIso(offsetDays: Int = 0, nowMillis: Long = System.currentTimeMillis()): String {
        val cal = Calendar.getInstance(eatTimeZone).apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_YEAR, offsetDays)
        }
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = eatTimeZone
        }.format(cal.time)
    }

    fun formatTimeEat(millis: Long): String =
        SimpleDateFormat("HH:mm", Locale.US).apply {
            timeZone = eatTimeZone
        }.format(Date(millis)) + " $LABEL"

    fun formatDateTimeEat(millis: Long): String =
        SimpleDateFormat("dd MMM • HH:mm", Locale.US).apply {
            timeZone = eatTimeZone
        }.format(Date(millis)) + " $LABEL"

    fun formatDateTimeSecondsEat(millis: Long): String =
        SimpleDateFormat("dd MMM • HH:mm:ss", Locale.US).apply {
            timeZone = eatTimeZone
        }.format(Date(millis)) + " $LABEL"

    fun currentReferenceEat(nowMillis: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply {
            timeZone = eatTimeZone
        }.format(Date(nowMillis)) + " $LABEL (UTC+3)"

    fun horizonWindowRangeEat(
        horizon: SlipHorizon,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val hours = when (horizon) {
            SlipHorizon.DAILY_24H -> 24
            SlipHorizon.TWO_DAYS_48H -> 48
            SlipHorizon.WEEKLY_7D -> 168
        }
        val endMillis = nowMillis + hours * 3_600_000L
        val fmt = SimpleDateFormat("dd MMM HH:mm", Locale.US).apply {
            timeZone = eatTimeZone
        }
        return "${fmt.format(Date(nowMillis))} – ${fmt.format(Date(endMillis))} $LABEL"
    }

    /**
     * Parses common API-Football / Sportmonks ISO-8601 kickoff strings into epoch millis.
     * Naive date-times without an offset are treated as UTC (API standard) before conversion to EAT.
     */
    fun parseKickoffMillis(raw: String?): Long? {
        val cleaned = raw?.trim().orEmpty()
        if (cleaned.isEmpty() || cleaned.contains("MISSING", ignoreCase = true)) return null

        val normalized = cleaned
            .replace(" ", "T")
            .replace(Regex("(\\.\\d{3})\\d+"), "$1")
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX" to utcTimeZone,
            "yyyy-MM-dd'T'HH:mm:ssXXX" to utcTimeZone,
            "yyyy-MM-dd'T'HH:mmXXX" to utcTimeZone,
            "yyyy-MM-dd'T'HH:mm:ss.SSSX" to utcTimeZone,
            "yyyy-MM-dd'T'HH:mm:ssX" to utcTimeZone,
            "yyyy-MM-dd'T'HH:mmX" to utcTimeZone,
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'" to utcTimeZone,
            "yyyy-MM-dd'T'HH:mm:ss'Z'" to utcTimeZone,
            "yyyy-MM-dd'T'HH:mm'Z'" to utcTimeZone,
            "yyyy-MM-dd'T'HH:mm:ss" to utcTimeZone,
            "yyyy-MM-dd'T'HH:mm" to utcTimeZone
        )

        for ((pattern, defaultTz) in patterns) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                    isLenient = false
                    timeZone = defaultTz
                }
                val parsed = sdf.parse(normalized)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
                // Try next format
            }
        }
        return null
    }

    /**
     * Formats any kickoff timestamp string into Africa/Dar_es_Salaam (e.g., "25 Dec • 18:00 EAT").
     * Leaves missing or free-text labels intact without inventing times.
     */
    fun formatKickoffEat(raw: String?): String {
        val cleaned = raw?.trim().orEmpty()
        if (cleaned.isEmpty()) return "MISSING_API_FIELD"
        if (cleaned.contains("MISSING", ignoreCase = true)) return "MISSING_API_FIELD"
        val millis = parseKickoffMillis(cleaned) ?: return cleaned
        return formatDateTimeEat(millis)
    }

    /**
     * Formats kickoff in EAT alongside a short relative countdown for pending fixtures.
     */
    fun formatCountdownOrKickoffEat(
        raw: String?,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val cleaned = raw?.trim().orEmpty()
        if (cleaned.isEmpty() || cleaned.contains("MISSING", ignoreCase = true)) {
            return "MISSING_API_FIELD"
        }
        val kickoffMillis = parseKickoffMillis(cleaned) ?: return cleaned
        val base = formatDateTimeEat(kickoffMillis)
        val deltaMinutes = (kickoffMillis - nowMillis) / 60_000L
        return when {
            deltaMinutes < 0 -> base
            deltaMinutes < 60 -> "$base (${deltaMinutes}m)"
            deltaMinutes < 48 * 60 -> {
                val h = deltaMinutes / 60
                val m = deltaMinutes % 60
                if (m == 0L) "$base (${h}h)" else "$base (${h}h ${m}m)"
            }
            else -> {
                val d = deltaMinutes / (60 * 24)
                val h = (deltaMinutes % (60 * 24)) / 60
                if (h == 0L) "$base (${d}d)" else "$base (${d}d ${h}h)"
            }
        }
    }

    /**
     * Evaluates 24 Hours, 2 Days, and Weekly slip windows strictly against Africa/Dar_es_Salaam time.
     */
    fun evaluateHorizonFromKickoff(
        raw: String?,
        nowMillis: Long = System.currentTimeMillis()
    ): SlipHorizon? {
        val kickoffMillis = parseKickoffMillis(raw) ?: return null
        val diffMs = kickoffMillis - nowMillis
        if (diffMs < 0L) return null
        val hours = diffMs.toDouble() / 3_600_000.0
        return when {
            hours <= 24.0 -> SlipHorizon.DAILY_24H
            hours <= 48.0 -> SlipHorizon.TWO_DAYS_48H
            hours <= 168.0 -> SlipHorizon.WEEKLY_7D
            else -> null
        }
    }
}
