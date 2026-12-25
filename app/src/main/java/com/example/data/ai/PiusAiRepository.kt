package com.example.data.ai

import android.util.Log
import com.example.data.grounding.CandidatePoolScorer
import com.example.data.model.AppLanguage
import com.example.data.model.CandidateMatch
import com.example.data.model.CandidatePoolSummary
import com.example.data.model.ChatMessage
import com.example.data.model.PredictionLeg
import com.example.data.model.PredictionSlip
import com.example.data.model.SlipHorizon
import com.example.data.util.EatTime
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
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
import java.util.UUID

private const val TAG = "PiusAiRepository"
private const val PRIMARY_TIMEOUT_MS = 30_000L
private const val FALLBACK_TIMEOUT_MS = 40_000L
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class FunnelAndSlipsResult(
    val candidatePool: CandidatePoolSummary,
    val slips: List<PredictionSlip>
)

class PiusAiRepository {

    private val candidateSchema = Schema.obj(
        properties = mapOf(
            "match" to Schema.string(description = "Home Team vs Away Team"),
            "league" to Schema.string(description = "Competition and country"),
            "horizonId" to Schema.string(description = "24h, 48h, or 7d"),
            "isHiddenGem" to Schema.boolean(description = "True if lesser-known / under-the-radar high-performing club"),
            "isPopularFavorite" to Schema.boolean(description = "True if popular dominant favorite"),
            "apiSource" to Schema.string(description = "API-Football, Sportmonks, Both (Reconciled), or MISSING_API_FIELD"),
            "kickoffWindow" to Schema.string(description = "Kickoff window if supplied, else MISSING_API_FIELD"),
            "homeLast5" to Schema.string(description = "Last 5 form e.g. WWWDW, or MISSING_API_FIELD"),
            "awayLast5" to Schema.string(description = "Last 5 form e.g. LDWLL, or MISSING_API_FIELD"),
            "goalsScoredLast5" to Schema.string(description = "Goals scored summary or MISSING_API_FIELD"),
            "goalsConcededLast5" to Schema.string(description = "Goals conceded summary or MISSING_API_FIELD"),
            "cleanSheetsLast5" to Schema.string(description = "Clean sheets count or MISSING_API_FIELD"),
            "splitTrend" to Schema.string(description = "Home/away split trend or MISSING_API_FIELD"),
            "attackStrength" to Schema.integer(description = "0-100 rating or 0 if missing"),
            "defenseStrength" to Schema.integer(description = "0-100 rating or 0 if missing"),
            "eloDiff" to Schema.integer(description = "Approximate rating differential (0 if missing)"),
            "h2hSummary" to Schema.string(description = "Short H2H note or MISSING_API_FIELD"),
            "rotationInjuryNote" to Schema.string(description = "Rotation/injuries/suspensions or MISSING_API_FIELD"),
            "restTravelNote" to Schema.string(description = "Rest days/travel fatigue or MISSING_API_FIELD"),
            "stakesLabel" to Schema.string(description = "Title/top-4/relegation/neutral or MISSING_API_FIELD"),
            "assignedMarket" to Schema.string(description = "ONLY: 1X2 (Home Win), 1X2 (Away Win), 1X (Double Chance), 2X (Double Chance), Over 0.5 Goals, Over 1.5 Goals, or SKIP / DATA NEEDED"),
            "estOdds" to Schema.string(description = "Odds tagged [EST] if unverified, or N/A"),
            "winProbabilityPct" to Schema.integer(description = "Model-estimated probability 0-99 (never 100)"),
            "compositeScore" to Schema.integer(description = "0-100 deep scoring pipeline rank"),
            "passed" to Schema.boolean(description = "True if passed funnel checks, false if SKIP / DATA NEEDED"),
            "skipReason" to Schema.string(description = "Reason if skipped, else empty")
        )
    )

    private val legSchema = Schema.obj(
        properties = mapOf(
            "match" to Schema.string(description = "Home Team vs Away Team"),
            "league" to Schema.string(description = "Competition and country"),
            "market" to Schema.string(description = "ONLY: 1X2 (Home Win), 1X2 (Away Win), 1X (Double Chance), 2X (Double Chance), Over 0.5 Goals, Over 1.5 Goals, or SKIP / DATA NEEDED"),
            "estOdds" to Schema.string(description = "Estimated or supplied decimal odds, tagged [EST] if unverified"),
            "estProbability" to Schema.string(description = "Model-estimated probability e.g. 78% (never 100%)"),
            "apiSource" to Schema.string(description = "API-Football, Sportmonks, Both (Reconciled), or MISSING_API_FIELD"),
            "rationale" to Schema.string(description = "Concise 1-line analytical rationale covering last-5 form/strength/tempo/data status"),
            "status" to Schema.string(description = "VERIFIED or SKIP / DATA NEEDED"),
            "inConfidenceBand" to Schema.boolean(description = "True ONLY if supplied API data genuinely supports 85%-99.9% confidence"),
            "kickoffWindow" to Schema.string(description = "Kickoff time/date if supplied, else MISSING_API_FIELD")
        )
    )

    private val slipSchema = Schema.obj(
        properties = mapOf(
            "horizonId" to Schema.string(description = "Must be 24h, 48h, or 7d"),
            "targetOdds" to Schema.string(description = "~3.00, ~6.00, or ~10.00"),
            "estimatedTotalOdds" to Schema.string(description = "Calculated product of leg odds or NEEDS_API_DATA"),
            "oddsStatusTag" to Schema.string(description = "[ESTIMATED ODDS — VERIFY ON BOOKMAKER] unless live API odds supplied"),
            "apiNotes" to Schema.string(description = "Source reconciliation notes, 100-match funnel summary, conflicts, MISSING_API_FIELD flags, and secondary AI note warnings"),
            "legs" to Schema.array(
                items = legSchema,
                description = "Strict market-locked legs selected from top-ranked passed candidates"
            )
        )
    )

    private val funnelAndSlipsSchema = Schema.obj(
        properties = mapOf(
            "candidatePoolSummaryNote" to Schema.string(
                description = "Concise summary of the 100-match funnel evaluation, hidden gems scanned, passed vs skipped, and key caveats"
            ),
            "topCandidates" to Schema.array(
                items = candidateSchema,
                description = "Top 12-16 scored candidates from the 100-match funnel including both passed top rankings and notable SKIP / DATA NEEDED rejections (mix of popular leagues and hidden gems)"
            ),
            "slips" to Schema.array(
                items = slipSchema,
                description = "Exactly three core prediction slips: 24h, 48h, and 7d assembled AFTER scoring the 100-match funnel"
            )
        )
    )

    private fun structuredModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = content { text(PiusSystemPrompt.STRUCTURED_SLIPS_INSTRUCTION) },
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = funnelAndSlipsSchema
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primarySlipsModel by lazy {
        structuredModel(PRIMARY_MODEL, ThinkingLevel.LOW)
    }

    private val fallbackSlipsModel by lazy {
        structuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)
    }

    private fun chatModel(
        modelName: String,
        level: ThinkingLevel,
        language: AppLanguage
    ): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = content { text(PiusSystemPrompt.buildChatInstruction(language)) },
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun generateFunnelAndThreeCoreSlips(
        apiFootballPayload: String,
        sportmonksPayload: String,
        secondaryAiNotes: String,
        focusNote: String,
        strictApiOnly: Boolean,
        language: AppLanguage
    ): FunnelAndSlipsResult {
        val nowMs = System.currentTimeMillis()
        // Step 1: Deterministic 100-match candidate funnel scaffold from supplied feeds.
        val basePool = CandidatePoolScorer.buildPoolFromPayloads(
            apiFootballPayload = apiFootballPayload,
            sportmonksPayload = sportmonksPayload,
            focusNote = focusNote,
            nowMillis = nowMs
        )

        val feedSeedSummary = basePool.candidates
            .take(25)
            .filter { !it.match.startsWith("Candidate Slot #") }
            .joinToString("\n") { c ->
                "${c.match} | ${c.league} | ${c.apiSource} | score=${c.compositeScore} | missing=${c.missingFields.joinToString(",")}"
            }

        val userPrompt = buildString {
            appendLine("TIMEZONE: ${EatTime.DISPLAY_NAME} — Current reference: ${EatTime.currentReferenceEat(nowMs)}")
            appendLine("Evaluate slip windows strictly against Africa/Dar_es_Salaam (EAT):")
            appendLine("- 24h window: ${EatTime.horizonWindowRangeEat(SlipHorizon.DAILY_24H, nowMs)}")
            appendLine("- 48h window: ${EatTime.horizonWindowRangeEat(SlipHorizon.TWO_DAYS_48H, nowMs)}")
            appendLine("- 7d window: ${EatTime.horizonWindowRangeEat(SlipHorizon.WEEKLY_7D, nowMs)}")
            appendLine("STEP 1: Run the 100-Match Candidate Funnel & Deep Scoring Pipeline across popular leagues AND lesser-known hidden-gem clubs worldwide.")
            appendLine("Score candidates using: Last 5 matches (goals scored/conceded, clean sheets, home/away splits, trends), team strength/ratings (attack/defense, Elo differential, rotation/injuries/suspensions, H2H, rest days/travel fatigue, stakes), and popularity/market profile (1X2 for dominant popular favorites, 1X/2X for strong defensive/draw-prone teams, Over 0.5/1.5 for proven high-scoring teams/leagues).")
            appendLine("Output 12-16 representative topCandidates (including passed top win-probability rankings AND notable SKIP / DATA NEEDED entries).")
            appendLine("STEP 2: Assemble the 3 core prediction slips (24h ~3.00 min 4 legs, 48h ~6.00, 7d ~10.00) strictly from the passed candidates.")
            appendLine("Preferred rationale language context: ${language.label} (keep slip titles and headers in English).")
            appendLine("Strict API Verification Mode: ${if (strictApiOnly) "ON — mark legs without verified API payload fields as SKIP / DATA NEEDED and MISSING_API_FIELD." else "OFF — allow structured research rankings while strictly tagging [ESTIMATED ODDS — VERIFY ON BOOKMAKER] and MISSING_API_FIELD for absent live API metrics."}")
            if (focusNote.isNotBlank()) {
                appendLine("\nUSER FOCUS / LEAGUES / HIDDEN GEMS:\n$focusNote")
            }
            if (feedSeedSummary.isNotBlank()) {
                appendLine("\nDETERMINISTIC FEED SEEDS (${basePool.verifiedFeedCount} parsed from feeds / 100 funnel):\n$feedSeedSummary")
            }
            if (apiFootballPayload.isNotBlank()) {
                appendLine("\n--- PRIMARY FEED PAYLOAD (API-Football) ---\n${apiFootballPayload.take(6000)}")
            } else {
                appendLine("\nPRIMARY FEED PAYLOAD: MISSING_API_FIELD (not supplied)")
            }
            if (sportmonksPayload.isNotBlank()) {
                appendLine("\n--- SECONDARY FEED PAYLOAD (Sportmonks) ---\n${sportmonksPayload.take(6000)}")
            } else {
                appendLine("\nSECONDARY FEED PAYLOAD: MISSING_API_FIELD (not supplied)")
            }
            if (secondaryAiNotes.isNotBlank()) {
                appendLine("\n--- OTHER AI NOTES (UNVERIFIED — CROSS-CHECK ONLY) ---\n$secondaryAiNotes")
            }
        }

        val jsonText = runWithFallback(primarySlipsModel, fallbackSlipsModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(userPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("Model returned an empty response.")
        }

        val root = JSONObject(jsonText)
        val aiCandidates = parseAiCandidates(root)
        val now = System.currentTimeMillis()
        val mergedPool = CandidatePoolScorer.mergeAiCandidates(basePool, aiCandidates, nowMillis = now)
        val slipsArray = root.getJSONArray("slips")
        val parsed = mutableListOf<PredictionSlip>()
        for (i in 0 until slipsArray.length()) {
            val sObj = slipsArray.getJSONObject(i)
            val horizon = SlipHorizon.fromId(sObj.optString("horizonId", "24h"))
            val legsArray = sObj.optJSONArray("legs")
            val legs = buildList {
                if (legsArray != null) {
                    for (j in 0 until legsArray.length()) {
                        val lObj = legsArray.getJSONObject(j)
                        val rawKickoff = lObj.optString("kickoffWindow", "MISSING_API_FIELD").trim()
                        val kickoffMissing = rawKickoff.isBlank() || rawKickoff.contains("MISSING", ignoreCase = true)
                        val parsedKickoffMs = EatTime.parseKickoffMillis(rawKickoff)
                        val isPastOrOutside = parsedKickoffMs != null &&
                            (parsedKickoffMs < now || EatTime.evaluateHorizonFromKickoff(rawKickoff, now) == null)
                        val rawMarket = sanitizeMarket(lObj.optString("market", "SKIP / DATA NEEDED"))
                        val rawStatus = lObj.optString("status", "SKIP / DATA NEEDED")
                        val forceSkipLeg = kickoffMissing || isPastOrOutside || rawMarket == "SKIP / DATA NEEDED"
                        add(
                            PredictionLeg(
                                match = lObj.optString("match", "Match TBD"),
                                league = lObj.optString("league", "MISSING_API_FIELD"),
                                market = if (forceSkipLeg) "SKIP / DATA NEEDED" else rawMarket,
                                estOdds = lObj.optString("estOdds", "N/A"),
                                estProbability = lObj.optString("estProbability", "N/A"),
                                apiSource = lObj.optString("apiSource", "MISSING_API_FIELD"),
                                rationale = when {
                                    kickoffMissing -> "SKIP / DATA NEEDED — missing kickoff timestamp (EAT)."
                                    parsedKickoffMs != null && parsedKickoffMs < now ->
                                        "SKIP / DATA NEEDED — stale/past fixture excluded from pending slips (EAT)."
                                    isPastOrOutside -> "SKIP / DATA NEEDED — kickoff outside the 7-day EAT slip window."
                                    else -> lObj.optString("rationale", "Insufficient verified API data.")
                                },
                                status = if (forceSkipLeg) "SKIP / DATA NEEDED" else rawStatus,
                                inConfidenceBand = !forceSkipLeg && lObj.optBoolean("inConfidenceBand", false),
                                kickoffWindow = if (kickoffMissing) "MISSING_API_FIELD" else EatTime.formatKickoffEat(rawKickoff)
                            )
                        )
                    }
                }
            }
            parsed.add(
                PredictionSlip(
                    id = UUID.randomUUID().toString(),
                    horizon = horizon,
                    targetOdds = sObj.optString("targetOdds", horizon.targetOddsLabel),
                    estimatedTotalOdds = sObj.optString("estimatedTotalOdds", "NEEDS_VERIFY"),
                    oddsStatusTag = sObj.optString(
                        "oddsStatusTag",
                        "[ESTIMATED ODDS — VERIFY ON BOOKMAKER]"
                    ),
                    apiNotes = sObj.optString("apiNotes", root.optString("candidatePoolSummaryNote", "Verify odds & lineups against official feeds.")),
                    legs = legs,
                    createdAtMillis = now + i
                )
            )
        }
        val orderedSlips = parsed.sortedBy {
            when (it.horizon) {
                SlipHorizon.DAILY_24H -> 0
                SlipHorizon.TWO_DAYS_48H -> 1
                SlipHorizon.WEEKLY_7D -> 2
            }
        }
        return FunnelAndSlipsResult(candidatePool = mergedPool, slips = orderedSlips)
    }

    private fun parseAiCandidates(root: JSONObject): List<CandidateMatch> {
        val arr = root.optJSONArray("topCandidates") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val match = obj.optString("match").trim()
                if (match.isBlank()) continue
                val apiSrc = obj.optString("apiSource", "MISSING_API_FIELD")
                val eloRaw = if (obj.has("eloDiff")) obj.optInt("eloDiff", 0) else 0
                val missingList = buildList {
                    if (apiSrc.contains("MISSING", ignoreCase = true)) add("api_feed")
                    if (obj.optString("homeLast5").contains("MISSING", ignoreCase = true)) add("last_5_form")
                    if (obj.optString("h2hSummary").contains("MISSING", ignoreCase = true)) add("h2h")
                    if (obj.optString("rotationInjuryNote").contains("MISSING", ignoreCase = true)) add("injuries")
                }
                add(
                    CandidateMatch(
                        rank = i + 1,
                        matchId = "ai_cand_${i + 1}",
                        match = match,
                        league = obj.optString("league", "MISSING_API_FIELD"),
                        horizon = SlipHorizon.fromId(obj.optString("horizonId", "24h")),
                        isHiddenGem = obj.optBoolean("isHiddenGem", false),
                        isPopularFavorite = obj.optBoolean("isPopularFavorite", false),
                        apiSource = apiSrc,
                        kickoffWindow = obj.optString("kickoffWindow", "MISSING_API_FIELD").trim(),
                        homeLast5 = obj.optString("homeLast5", "MISSING_API_FIELD"),
                        awayLast5 = obj.optString("awayLast5", "MISSING_API_FIELD"),
                        goalsScoredLast5 = obj.optString("goalsScoredLast5", "MISSING_API_FIELD"),
                        goalsConcededLast5 = obj.optString("goalsConcededLast5", "MISSING_API_FIELD"),
                        cleanSheetsLast5 = obj.optString("cleanSheetsLast5", "MISSING_API_FIELD"),
                        splitTrend = obj.optString("splitTrend", "MISSING_API_FIELD"),
                        attackStrength = obj.optInt("attackStrength", 0).coerceIn(0, 100),
                        defenseStrength = obj.optInt("defenseStrength", 0).coerceIn(0, 100),
                        eloDiff = if (eloRaw != 0) eloRaw else null,
                        h2hSummary = obj.optString("h2hSummary", "MISSING_API_FIELD"),
                        rotationInjuryNote = obj.optString("rotationInjuryNote", "MISSING_API_FIELD"),
                        restTravelNote = obj.optString("restTravelNote", "MISSING_API_FIELD"),
                        stakesLabel = obj.optString("stakesLabel", "MISSING_API_FIELD"),
                        assignedMarket = sanitizeMarket(obj.optString("assignedMarket", "SKIP / DATA NEEDED")),
                        estOdds = obj.optString("estOdds", "[EST]"),
                        winProbabilityPct = obj.optInt("winProbabilityPct", 0).coerceIn(0, 99),
                        compositeScore = obj.optInt("compositeScore", 0).coerceIn(0, 100),
                        passed = obj.optBoolean("passed", false),
                        skipReason = obj.optString("skipReason", ""),
                        missingFields = missingList
                    )
                )
            }
        }
    }

    suspend fun streamChatReply(
        historyMessages: List<ChatMessage>,
        userMessage: String,
        language: AppLanguage,
        onPartial: (String) -> Unit
    ): String {
        val primary = chatModel(PRIMARY_MODEL, ThinkingLevel.LOW, language)
        val fallback = chatModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, language)
        val sdkHistory: List<Content> = historyMessages.takeLast(14).map { msg ->
            content(role = if (msg.role == "user") "user" else "model") {
                text(msg.text)
            }
        }

        return runWithFallback(primary, fallback) { model ->
            val chat = model.startChat(history = sdkHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(userMessage).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onPartial(buffer.toString())
                }
            }
            buffer.toString()
        }
    }

    suspend fun streamReconciliationAnalysis(
        apiFootballPayload: String,
        sportmonksPayload: String,
        secondaryAiNotes: String,
        auditSummary: String,
        language: AppLanguage,
        onPartial: (String) -> Unit
    ): String {
        val primary = chatModel(PRIMARY_MODEL, ThinkingLevel.LOW, language)
        val fallback = chatModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, language)
        val prompt = buildString {
            appendLine("Perform a strict API-Football vs Sportmonks reconciliation and cross-AI audit.")
            appendLine("Local deterministic pre-audit summary:\n$auditSummary")
            appendLine("\n1) Explicitly reconcile conflicts (timestamps, odds, lineups, injuries).")
            appendLine("2) Flag every missing metric as MISSING_API_FIELD and apply SKIP / DATA NEEDED where verification fails.")
            appendLine("3) Treat secondary AI notes strictly as UNVERIFIED SECONDARY SIGNALS and highlight contradictions or blocked markets.")
            appendLine("4) Output strict market-locked legs ONLY (1X2, 1X, 2X, Over 0.5, Over 1.5) in pipe format:")
            appendLine("Match | League | Market | Est. Odds | Est. Prob. | API Source | 1-Line Rationale")
            if (apiFootballPayload.isNotBlank()) {
                appendLine("\n--- API-FOOTBALL ---\n${apiFootballPayload.take(6000)}")
            }
            if (sportmonksPayload.isNotBlank()) {
                appendLine("\n--- SPORTMONKS ---\n${sportmonksPayload.take(6000)}")
            }
            if (secondaryAiNotes.isNotBlank()) {
                appendLine("\n--- SECONDARY AI NOTES (UNVERIFIED) ---\n$secondaryAiNotes")
            }
        }
        return runWithFallback(primary, fallback) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onPartial(buffer.toString())
                }
            }
            buffer.toString()
        }
    }

    private fun sanitizeMarket(raw: String): String {
        val upper = raw.uppercase()
        val blocked = listOf("BTTS", "BOTH TEAMS", "GG", "NG", "CORRECT SCORE", "ASIAN", "HANDICAP", "CORNER", "CARD", "BOOKING", "PROP", "UNDER")
        if (blocked.any { upper.contains(it) }) {
            return "SKIP / DATA NEEDED"
        }
        return when {
            upper.contains("1X2") || upper.contains("1X") || upper.contains("2X") ||
                upper.contains("OVER 0.5") || upper.contains("OVER 1.5") -> raw.trim()
            else -> "SKIP / DATA NEEDED"
        }
    }
}
