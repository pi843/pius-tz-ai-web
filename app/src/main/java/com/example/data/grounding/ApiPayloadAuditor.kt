package com.example.data.grounding

import com.example.data.model.AuditFinding
import com.example.data.model.FindingSeverity
import com.example.data.model.PayloadAuditResult
import org.json.JSONObject

object ApiPayloadAuditor {

    private val blockedMarketPatterns = listOf(
        "BTTS" to Regex("\\bbtts\\b|both\\s+teams\\s+to\\s+score|\\bgg/ng\\b|\\bgg\\b", RegexOption.IGNORE_CASE),
        "Correct Score" to Regex("correct\\s+score|exact\\s+score", RegexOption.IGNORE_CASE),
        "Asian Handicap" to Regex("asian\\s+handicap|\\bah\\s*[+-]?\\d", RegexOption.IGNORE_CASE),
        "Corners" to Regex("\\bcorners?\\b", RegexOption.IGNORE_CASE),
        "Cards" to Regex("\\byellow\\s+cards?\\b|\\bred\\s+cards?\\b|\\bcards?\\s+over\\b|\\bbookings?\\b", RegexOption.IGNORE_CASE),
        "Player Props" to Regex("anytime\\s+scorer|player\\s+shots?|player\\s+props?|first\\s+goalscorer", RegexOption.IGNORE_CASE),
        "Under Markets" to Regex("\\bunder\\s+(?:0\\.5|1\\.5|2\\.5|3\\.5|4\\.5)\\b", RegexOption.IGNORE_CASE)
    )

    private val aiMentionRegex = Regex(
        "chatgpt|gpt-?4|gpt-?5|gemini|claude|deepseek|grok|perplexity|copilot|other\\s+ai",
        RegexOption.IGNORE_CASE
    )

    private val secretLeakRegex = Regex(
        "(x-rapidapi-key|api[_-]?key|bearer\\s+[a-z0-9\\-_\\.]{12,}|sk-[a-z0-9]{12,})",
        RegexOption.IGNORE_CASE
    )

    private val kickoffRegex = Regex("\\b(\\d{4}-\\d{2}-\\d{2}[t\\s]\\d{2}:\\d{2})", RegexOption.IGNORE_CASE)
    private val oddsRegex = Regex("\\b(1\\.[0-9]{2}|[2-9]\\.[0-9]{2})\\b")

    private val requiredSignals = listOf(
        "Fixture / Match ID" to listOf("fixture", "id", "match_id", "starting_at", " vs "),
        "Kickoff Timestamp" to listOf("date", "timestamp", "starting_at", "kickoff", "utc"),
        "League / Country" to listOf("league", "competition", "country", "stage"),
        "Standings / Form" to listOf("standings", "rank", "form", "points", "table"),
        "H2H History" to listOf("h2h", "head", "meetings"),
        "Injuries / Lineups" to listOf("injur", "lineup", "sidelined", "absent", "squad", "xi"),
        "xG / Goal Stats" to listOf("xg", "expected", "goals", "conceded", "clean_sheet", "avg"),
        "Market Odds" to listOf("odds", "bookmaker", "price", "1x2", "double_chance", "over 1.5", "over 0.5")
    )

    fun detectsSecondaryAiMention(text: String): Boolean = aiMentionRegex.containsMatchIn(text)

    fun audit(
        apiFootballPayload: String,
        sportmonksPayload: String,
        secondaryAiNotes: String
    ): PayloadAuditResult {
        val af = apiFootballPayload.trim()
        val sm = sportmonksPayload.trim()
        val ai = secondaryAiNotes.trim()

        val apiFootballDetected = af.isNotEmpty()
        val sportmonksDetected = sm.isNotEmpty()
        val secondaryAiDetected = ai.isNotEmpty() || detectsSecondaryAiMention(af + " " + sm)

        val primaryCombined = (af + "\n" + sm).lowercase()
        val allCombined = "$af\n$sm\n$ai"

        val findings = mutableListOf<AuditFinding>()
        val missingFields = mutableListOf<String>()
        val conflicts = mutableListOf<String>()
        val blockedFound = mutableListOf<String>()

        if (!apiFootballDetected && !sportmonksDetected) {
            findings.add(
                AuditFinding(
                    FindingSeverity.MISSING,
                    "MISSING_API_FIELD: Primary API Payloads",
                    "Neither API-Football nor Sportmonks payload supplied. Apply SKIP / DATA NEEDED on unverified legs."
                )
            )
        } else {
            if (apiFootballDetected) {
                val jsonValid = looksLikeJson(af)
                findings.add(
                    AuditFinding(
                        FindingSeverity.OK,
                        "API-Football Ground Truth",
                        if (jsonValid) "Valid JSON structure detected (${af.length} chars)."
                        else "Structured table/text payload received (${af.length} chars)."
                    )
                )
            }
            if (sportmonksDetected) {
                val jsonValid = looksLikeJson(sm)
                findings.add(
                    AuditFinding(
                        FindingSeverity.OK,
                        "Sportmonks Ground Truth",
                        if (jsonValid) "Valid JSON structure detected (${sm.length} chars)."
                        else "Structured table/text payload received (${sm.length} chars)."
                    )
                )
            }
        }

        if (secondaryAiDetected) {
            findings.add(
                AuditFinding(
                    FindingSeverity.UNVERIFIED_SIGNAL,
                    "UNVERIFIED SECONDARY SIGNAL",
                    "External AI notes (Gemini/ChatGPT/other) are never primary truth — cross-check against API-Football or Sportmonks."
                )
            )
        }

        if (secretLeakRegex.containsMatchIn(allCombined)) {
            findings.add(
                AuditFinding(
                    FindingSeverity.CONFLICT,
                    "Secret Exposure Guard",
                    "Possible API key or bearer token detected in pasted text. Remove credentials before analyzing."
                )
            )
        }

        // Check required verification fields against primary API payloads only
        var presentCount = 0
        requiredSignals.forEach { (label, tokens) ->
            val found = (apiFootballDetected || sportmonksDetected) &&
                tokens.any { primaryCombined.contains(it) }
            if (found) {
                presentCount++
            } else {
                missingFields.add(label)
                findings.add(
                    AuditFinding(
                        FindingSeverity.MISSING,
                        "MISSING_API_FIELD: $label",
                        "Not detected in primary API-Football/Sportmonks payload."
                    )
                )
            }
        }

        // Reconcile simple cross-API conflicts when both payloads are provided
        if (apiFootballDetected && sportmonksDetected) {
            val afTimes = kickoffRegex.findAll(af).map { it.value.replace('T', ' ').uppercase() }.toSet()
            val smTimes = kickoffRegex.findAll(sm).map { it.value.replace('T', ' ').uppercase() }.toSet()
            if (afTimes.isNotEmpty() && smTimes.isNotEmpty() && afTimes.intersect(smTimes).isEmpty()) {
                val msg = "Kickoff timestamp mismatch: API-Football=$afTimes vs Sportmonks=$smTimes"
                conflicts.add(msg)
                findings.add(AuditFinding(FindingSeverity.CONFLICT, "Timestamp Conflict", msg))
            }

            val afOdds = oddsRegex.findAll(af).mapNotNull { it.value.toDoubleOrNull() }.toList()
            val smOdds = oddsRegex.findAll(sm).mapNotNull { it.value.toDoubleOrNull() }.toList()
            if (afOdds.isNotEmpty() && smOdds.isNotEmpty()) {
                val delta = kotlin.math.abs(afOdds.first() - smOdds.first())
                if (delta >= 0.15) {
                    val msg = "Opening/quoted odds delta %.2f (AF=%.2f vs SM=%.2f). Prefer closing/current verified odds.".format(
                        delta, afOdds.first(), smOdds.first()
                    )
                    conflicts.add(msg)
                    findings.add(AuditFinding(FindingSeverity.CONFLICT, "Odds Discrepancy", msg))
                }
            }
        }

        // Strict Market Lock scan across ALL pasted inputs
        blockedMarketPatterns.forEach { (marketName, regex) ->
            if (regex.containsMatchIn(allCombined)) {
                blockedFound.add(marketName)
                findings.add(
                    AuditFinding(
                        FindingSeverity.BLOCKED_MARKET,
                        "Blocked Market: $marketName",
                        "Strict Market Lock allows ONLY 1X2, 1X/2X, and Over 0.5 / Over 1.5."
                    )
                )
            }
        }

        val readiness = if (!apiFootballDetected && !sportmonksDetected) {
            0
        } else {
            val base = (presentCount * 100) / requiredSignals.size
            (base - (conflicts.size * 10) - (blockedFound.size * 5)).coerceIn(0, 100)
        }

        val verdict = when {
            !apiFootballDetected && !sportmonksDetected -> "SKIP / DATA NEEDED"
            blockedFound.isNotEmpty() -> "STRIP BLOCKED MARKETS"
            conflicts.isNotEmpty() -> "RECONCILE CONFLICTS FIRST"
            readiness >= 85 -> "READY FOR 85%–99.9% CHECK"
            else -> "PARTIAL DATA — SKIP WEAK LEGS"
        }

        val summary = buildString {
            append("Verdict: $verdict | Readiness: $readiness%")
            if (missingFields.isNotEmpty()) append(" | Missing (${missingFields.size}): ${missingFields.joinToString(", ")}")
            if (conflicts.isNotEmpty()) append(" | Conflicts: ${conflicts.size}")
            if (blockedFound.isNotEmpty()) append(" | Blocked Markets: ${blockedFound.joinToString(", ")}")
            if (secondaryAiDetected) append(" | Secondary AI Notes Flagged: UNVERIFIED")
        }

        return PayloadAuditResult(
            apiFootballDetected = apiFootballDetected,
            sportmonksDetected = sportmonksDetected,
            secondaryAiDetected = secondaryAiDetected,
            readinessPercent = readiness,
            missingFields = missingFields,
            conflicts = conflicts,
            blockedMarketsFound = blockedFound,
            findings = findings,
            recommendedVerdict = verdict,
            summaryLine = summary
        )
    }

    private fun looksLikeJson(raw: String): Boolean {
        val trimmed = raw.trim()
        return try {
            if (trimmed.startsWith("{")) {
                JSONObject(trimmed)
                true
            } else if (trimmed.startsWith("[")) {
                org.json.JSONArray(trimmed)
                true
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }
}
