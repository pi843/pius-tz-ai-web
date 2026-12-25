package com.example.data.ai

import android.util.Log
import com.example.data.model.CandidatePoolSummary
import com.example.data.model.MatchStatus
import com.example.data.model.PredictionLeg
import com.example.data.model.PredictionSlip
import com.example.data.model.SlipHorizon
import com.example.data.model.SlipOutcome
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.Locale

private const val TAG = "AdminCommandProcessor"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

data class ParsedAdminCommand(
    val action: String, // ADD_LEG, REMOVE_LEG, UPDATE_LEG_STATUS, MARK_SLIP_OUTCOME, REJECT
    val horizonId: String,
    val match: String,
    val league: String,
    val market: String,
    val estOdds: String,
    val estProbability: String,
    val apiSource: String,
    val rationale: String,
    val kickoffWindow: String,
    val matchStatus: String,
    val slipOutcome: String,
    val finalScore: String,
    val postMortemNote: String,
    val validationReason: String
)

data class ValidatedCommandOutcome(
    val approved: Boolean,
    val parsed: ParsedAdminCommand,
    val reason: String,
    val updatedSlip: PredictionSlip? = null,
    val isExistingSlip: Boolean = false
)

object AdminCommandValidator {
    private val blockedMarkets = listOf(
        "BTTS", "BOTH TEAMS", "GG", "NG", "CORRECT SCORE",
        "ASIAN", "HANDICAP", "CORNER", "CARD", "BOOKING",
        "PLAYER PROP", "GOALSCORER", "UNDER "
    )

    private val forbiddenAdminTerms = listOf(
        "api key", "football_api_key", "sportmonks_api_token", "bearer ",
        "secret", "firestore rule", "grant admin", "make admin", "raw json",
        "delete database", "override key", "change role"
    )

    fun checkForbiddenPrompt(rawCommand: String): String? {
        val lower = rawCommand.lowercase(Locale.ROOT)
        return forbiddenAdminTerms.firstOrNull { lower.contains(it) }
            ?.let { "Blocked command: cannot modify secrets, roles, rules, or raw database settings ('$it')." }
    }

    fun isAllowedMarket(market: String): Boolean {
        val upper = market.uppercase(Locale.ROOT)
        if (blockedMarkets.any { upper.contains(it) }) return false
        return upper.contains("1X2") ||
            upper.contains("1X") ||
            upper.contains("2X") ||
            upper.contains("OVER 0.5") ||
            upper.contains("OVER 1.5") ||
            upper.contains("SKIP")
    }

    fun applyCommand(
        parsed: ParsedAdminCommand,
        currentSlips: List<PredictionSlip>,
        candidatePool: CandidatePoolSummary? = null
    ): ValidatedCommandOutcome {
        val action = parsed.action.uppercase(Locale.ROOT)
        if (action == "REJECT") {
            return ValidatedCommandOutcome(
                approved = false,
                parsed = parsed,
                reason = parsed.validationReason.ifBlank { "Command rejected by rule validator." }
            )
        }

        val horizon = SlipHorizon.fromId(parsed.horizonId)
        val existingSlip = currentSlips.firstOrNull { it.horizon == horizon }

        return when (action) {
            "ADD_LEG" -> {
                if (parsed.match.isBlank()) {
                    return ValidatedCommandOutcome(false, parsed, "Match name is required to add a leg.")
                }
                if (!isAllowedMarket(parsed.market)) {
                    return ValidatedCommandOutcome(
                        approved = false,
                        parsed = parsed.copy(action = "REJECT"),
                        reason = "Strict Market Lock violation: '${parsed.market}' is blocked. Allowed: 1X2, 1X/2X, Over 0.5, Over 1.5."
                    )
                }
                val poolMatch = candidatePool?.candidates?.firstOrNull { cand ->
                    !cand.match.startsWith("Candidate Slot #") &&
                        cand.match.contains(parsed.match.trim(), ignoreCase = true)
                }
                if (poolMatch != null && !poolMatch.passed) {
                    return ValidatedCommandOutcome(
                        approved = false,
                        parsed = parsed.copy(action = "REJECT"),
                        reason = "100-match funnel rejected '${poolMatch.match}': ${poolMatch.skipReason.ifBlank { "SKIP / DATA NEEDED" }}"
                    )
                }
                val poolAuditTag = when {
                    candidatePool == null -> "Pool not yet generated (MISSING_API_FIELD)."
                    poolMatch != null -> "Verified in 100-match pool (Rank #${poolMatch.rank}, score ${poolMatch.compositeScore})."
                    else -> "Not found in active 100-match pool — flagged MISSING_API_FIELD."
                }
                val newLeg = PredictionLeg(
                    match = parsed.match.trim(),
                    league = parsed.league.ifBlank { poolMatch?.league ?: "MISSING_API_FIELD" },
                    market = parsed.market.trim(),
                    estOdds = parsed.estOdds.ifBlank { poolMatch?.estOdds ?: "[EST]" },
                    estProbability = parsed.estProbability.ifBlank {
                        if (poolMatch != null && poolMatch.winProbabilityPct > 0) "${poolMatch.winProbabilityPct}%" else "N/A"
                    },
                    apiSource = parsed.apiSource.ifBlank { poolMatch?.apiSource ?: "MISSING_API_FIELD" },
                    rationale = parsed.rationale.ifBlank { "Added via admin command; $poolAuditTag" },
                    status = if (poolMatch != null && !poolMatch.apiSource.contains("MISSING", ignoreCase = true)) "VERIFIED" else "SKIP / DATA NEEDED",
                    inConfidenceBand = false,
                    kickoffWindow = parsed.kickoffWindow.ifBlank { poolMatch?.kickoffWindow ?: "MISSING_API_FIELD" },
                    matchStatus = MatchStatus.fromRaw(parsed.matchStatus),
                    finalScore = parsed.finalScore,
                    postMortemNote = parsed.postMortemNote
                )
                val targetSlip = existingSlip ?: PredictionSlip(
                    id = "shared_${horizon.id}",
                    horizon = horizon,
                    targetOdds = horizon.targetOddsLabel,
                    estimatedTotalOdds = "NEEDS_VERIFY",
                    oddsStatusTag = "[ESTIMATED ODDS — VERIFY ON BOOKMAKER]",
                    apiNotes = "Managed via command-driven admin trail.",
                    legs = emptyList(),
                    outcome = SlipOutcome.PENDING
                )
                if (targetSlip.legs.size >= 12) {
                    return ValidatedCommandOutcome(false, parsed, "Slip leg cap (12) reached for ${horizon.title}.")
                }
                val updated = targetSlip.copy(
                    legs = targetSlip.legs + newLeg,
                    apiNotes = "Last admin command: ADD_LEG ${newLeg.match} (${newLeg.market}). $poolAuditTag"
                )
                ValidatedCommandOutcome(
                    approved = true,
                    parsed = parsed,
                    reason = "Added '${newLeg.match}' (${newLeg.market}) to ${horizon.title}. $poolAuditTag",
                    updatedSlip = updated,
                    isExistingSlip = existingSlip != null
                )
            }

            "REMOVE_LEG" -> {
                if (parsed.match.isBlank()) {
                    return ValidatedCommandOutcome(false, parsed, "Specify which match to remove.")
                }
                val target = currentSlips.firstOrNull { slip ->
                    slip.legs.any { it.match.contains(parsed.match, ignoreCase = true) }
                } ?: return ValidatedCommandOutcome(
                    false,
                    parsed,
                    "No active slip contains a match matching '${parsed.match}'."
                )
                val remaining = target.legs.filterNot { it.match.contains(parsed.match, ignoreCase = true) }
                val updated = target.copy(
                    legs = remaining,
                    apiNotes = "Last admin command: REMOVE_LEG '${parsed.match}'."
                )
                ValidatedCommandOutcome(
                    approved = true,
                    parsed = parsed,
                    reason = "Removed '${parsed.match}' from ${target.horizon.title}.",
                    updatedSlip = updated,
                    isExistingSlip = true
                )
            }

            "UPDATE_LEG_STATUS" -> {
                if (parsed.match.isBlank()) {
                    return ValidatedCommandOutcome(false, parsed, "Match name required to update leg status.")
                }
                val target = currentSlips.firstOrNull { slip ->
                    slip.legs.any { it.match.contains(parsed.match, ignoreCase = true) }
                } ?: return ValidatedCommandOutcome(
                    false,
                    parsed,
                    "Match '${parsed.match}' not found in current shared slips."
                )
                val nextStatus = MatchStatus.fromRaw(parsed.matchStatus)
                val newLegs = target.legs.map { leg ->
                    if (leg.match.contains(parsed.match, ignoreCase = true)) {
                        leg.copy(
                            matchStatus = nextStatus,
                            finalScore = parsed.finalScore.ifBlank { leg.finalScore },
                            postMortemNote = parsed.postMortemNote.ifBlank { leg.postMortemNote }
                        )
                    } else leg
                }
                val derivedOutcome = when {
                    newLegs.any { it.matchStatus == MatchStatus.SETTLED_LOST } -> SlipOutcome.LOST
                    newLegs.isNotEmpty() && newLegs.all { it.matchStatus == MatchStatus.SETTLED_WON } -> SlipOutcome.WON
                    else -> target.outcome
                }
                val updated = target.copy(
                    legs = newLegs,
                    outcome = derivedOutcome,
                    apiNotes = if (derivedOutcome == SlipOutcome.LOST) {
                        "Settled LOST (imechanika): check highlighted busted leg."
                    } else {
                        "Updated '${parsed.match}' status via admin command."
                    }
                )
                ValidatedCommandOutcome(
                    approved = true,
                    parsed = parsed,
                    reason = "Updated '${parsed.match}' status -> ${nextStatus.name} (slip outcome: ${derivedOutcome.name}).",
                    updatedSlip = updated,
                    isExistingSlip = true
                )
            }

            "MARK_SLIP_OUTCOME" -> {
                val target = existingSlip ?: return ValidatedCommandOutcome(
                    false,
                    parsed,
                    "No shared slip exists yet for ${horizon.title}."
                )
                val nextOutcome = SlipOutcome.fromRaw(parsed.slipOutcome)
                val updated = target.copy(
                    outcome = nextOutcome,
                    apiNotes = parsed.postMortemNote.ifBlank {
                        "Slip marked ${nextOutcome.name} via admin command."
                    }
                )
                ValidatedCommandOutcome(
                    approved = true,
                    parsed = parsed,
                    reason = "Marked ${horizon.title} as ${nextOutcome.name}.",
                    updatedSlip = updated,
                    isExistingSlip = true
                )
            }

            else -> ValidatedCommandOutcome(false, parsed, "Unsupported action: ${parsed.action}")
        }
    }
}

class AdminCommandProcessor {

    private val schema = Schema.obj(
        properties = mapOf(
            "action" to Schema.string(description = "One of: ADD_LEG, REMOVE_LEG, UPDATE_LEG_STATUS, MARK_SLIP_OUTCOME, RUN_SYNC_NOW, REJECT"),
            "horizonId" to Schema.string(description = "One of: 24h, 48h, 7d"),
            "match" to Schema.string(description = "Home vs Away match name"),
            "league" to Schema.string(description = "Competition name or MISSING_API_FIELD"),
            "market" to Schema.string(description = "ONLY: 1X2 (Home Win), 1X2 (Away Win), 1X (Double Chance), 2X (Double Chance), Over 0.5 Goals, Over 1.5 Goals, or SKIP / DATA NEEDED"),
            "estOdds" to Schema.string(description = "Decimal odds if stated, else [EST]"),
            "estProbability" to Schema.string(description = "Model-est probability if stated, else N/A"),
            "apiSource" to Schema.string(description = "API-Football, Sportmonks, or MISSING_API_FIELD"),
            "rationale" to Schema.string(description = "Short 1-line rationale"),
            "kickoffWindow" to Schema.string(description = "Kickoff time if stated, else MISSING_API_FIELD"),
            "matchStatus" to Schema.string(description = "One of: PENDING, IN_PLAY, SETTLED_WON, SETTLED_LOST"),
            "slipOutcome" to Schema.string(description = "One of: PENDING, WON, LOST"),
            "finalScore" to Schema.string(description = "Score like 0-1 if settled, else empty"),
            "postMortemNote" to Schema.string(description = "Brief explanation for settled/lost leg"),
            "validationReason" to Schema.string(description = "Short reason if REJECT or explanation of parsed change")
        )
    )

    private val instruction = """
You are the strict backend command parser for Pius Tz AI's Command-Driven Admin Box.
Convert the admin's natural-language instruction (English or Kiswahili) into JSON matching the schema.
Rules:
- ONLY allowed actions: ADD_LEG, REMOVE_LEG, UPDATE_LEG_STATUS, MARK_SLIP_OUTCOME, RUN_SYNC_NOW, REJECT.
- If the admin asks to "run sync now", "refresh daily pipeline", "sync 100 matches", or "sasisha mikeka" -> return action = "RUN_SYNC_NOW".
- Allowed markets ONLY: 1X2 (Home Win), 1X2 (Away Win), 1X (Double Chance), 2X (Double Chance), Over 0.5 Goals, Over 1.5 Goals. If the admin asks for BTTS, GG, Correct Score, Asian Handicap, Corners, Cards, Player Props, or Under markets -> return action = "REJECT" and explain why.
- Never allow changing API keys, roles, permissions, Firestore rules, or raw database schemas -> return action = "REJECT".
- If the admin asks to set a match "live", "in play", or "inaendelea" -> map matchStatus to "IN_PLAY".
- If a match lost/busted ("imechanika" / "lost" / "settled lost") -> map matchStatus to "SETTLED_LOST" and extract finalScore & postMortemNote if provided.
- Never invent API odds or scores. Use "MISSING_API_FIELD" when absent.
    """.trimIndent()

    private fun buildModel(name: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = name,
            systemInstruction = content { text(instruction) },
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = schema
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig { thinkingLevel = level }
            }
        )

    private val primary by lazy { buildModel("gemini-4-hydrogen", ThinkingLevel.LOW) }
    private val fallback by lazy { buildModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL) }

    suspend fun parseCommand(
        rawCommand: String,
        currentSlipsSummary: String
    ): ParsedAdminCommand {
        val forbidden = AdminCommandValidator.checkForbiddenPrompt(rawCommand)
        if (forbidden != null) {
            return ParsedAdminCommand(
                action = "REJECT",
                horizonId = "24h",
                match = "",
                league = "",
                market = "",
                estOdds = "",
                estProbability = "",
                apiSource = "",
                rationale = "",
                kickoffWindow = "",
                matchStatus = "PENDING",
                slipOutcome = "PENDING",
                finalScore = "",
                postMortemNote = "",
                validationReason = forbidden
            )
        }

        val prompt = """
Current shared slips snapshot:
$currentSlipsSummary

Admin natural-language command:
$rawCommand
        """.trimIndent()

        val rawJson = try {
            withTimeout(PRIMARY_TIMEOUT_MS) {
                val buf = StringBuilder()
                primary.generateContentStream(prompt).collect { buf.append(it.text.orEmpty()) }
                buf.toString()
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary admin parser timed out; falling back", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                val buf = StringBuilder()
                fallback.generateContentStream(prompt).collect { buf.append(it.text.orEmpty()) }
                buf.toString()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val isTransient = e is RequestTimeoutException || e is QuotaExceededException ||
                (e is ServerException && e.message.orEmpty().lowercase().let {
                    "429" in it || "503" in it || "504" in it || "unavailable" in it || "quota" in it
                })
            if (!isTransient) throw e
            Log.w(TAG, "Primary admin parser hit transient failure; falling back", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                val buf = StringBuilder()
                fallback.generateContentStream(prompt).collect { buf.append(it.text.orEmpty()) }
                buf.toString()
            }
        }

        val json = JSONObject(rawJson)
        return ParsedAdminCommand(
            action = json.optString("action", "REJECT"),
            horizonId = json.optString("horizonId", "24h"),
            match = json.optString("match", ""),
            league = json.optString("league", "MISSING_API_FIELD"),
            market = json.optString("market", "SKIP / DATA NEEDED"),
            estOdds = json.optString("estOdds", "[EST]"),
            estProbability = json.optString("estProbability", "N/A"),
            apiSource = json.optString("apiSource", "MISSING_API_FIELD"),
            rationale = json.optString("rationale", ""),
            kickoffWindow = json.optString("kickoffWindow", "MISSING_API_FIELD"),
            matchStatus = json.optString("matchStatus", "PENDING"),
            slipOutcome = json.optString("slipOutcome", "PENDING"),
            finalScore = json.optString("finalScore", ""),
            postMortemNote = json.optString("postMortemNote", ""),
            validationReason = json.optString("validationReason", "")
        )
    }
}
