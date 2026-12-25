package com.example.data.model

enum class AppTab(val label: String) {
    SLIPS("Slips"),
    ANALYST("Analyst"),
    VERIFY("Verify"),
    ARCHIVE("Archive"),
    ADMIN("Command")
}

enum class AppLanguage(val code: String, val label: String, val shortLabel: String) {
    BILINGUAL("en-sw", "EN + SW", "EN/SW"),
    ENGLISH("en", "English", "EN"),
    KISWAHILI("sw", "Kiswahili", "SW")
}

enum class SlipHorizon(
    val id: String,
    val title: String,
    val subtitle: String,
    val targetOddsLabel: String,
    val targetOddsNumeric: Double,
    val minLegs: Int
) {
    DAILY_24H(
        id = "24h",
        title = "24 Hours (Daily Slip)",
        subtitle = "Minimum 4 legs • High-control matchups",
        targetOddsLabel = "~3.00",
        targetOddsNumeric = 3.00,
        minLegs = 4
    ),
    TWO_DAYS_48H(
        id = "48h",
        title = "2 Days (48-Hour Slip)",
        subtitle = "Multi-slate balance across 48 hours",
        targetOddsLabel = "~6.00",
        targetOddsNumeric = 6.00,
        minLegs = 4
    ),
    WEEKLY_7D(
        id = "7d",
        title = "Weekly (7-Day Slip)",
        subtitle = "Extended slate with strict verification",
        targetOddsLabel = "~10.00",
        targetOddsNumeric = 10.00,
        minLegs = 5
    );

    companion object {
        fun fromId(id: String): SlipHorizon =
            entries.firstOrNull { it.id == id } ?: DAILY_24H
    }
}

enum class MatchStatus {
    PENDING,
    IN_PLAY,
    SETTLED_WON,
    SETTLED_LOST;

    companion object {
        fun fromRaw(raw: String?): MatchStatus = when (raw?.uppercase()?.trim()) {
            "IN_PLAY", "LIVE", "PLAYING" -> IN_PLAY
            "SETTLED_WON", "WON" -> SETTLED_WON
            "SETTLED_LOST", "LOST", "BUSTED" -> SETTLED_LOST
            else -> PENDING
        }
    }
}

enum class SlipOutcome {
    PENDING,
    WON,
    LOST;

    companion object {
        fun fromRaw(raw: String?): SlipOutcome = when (raw?.uppercase()?.trim()) {
            "WON" -> WON
            "LOST", "BUSTED", "IMECHANIKA" -> LOST
            else -> PENDING
        }
    }
}

data class PredictionLeg(
    val match: String,
    val league: String,
    val market: String,
    val estOdds: String,
    val estProbability: String,
    val apiSource: String,
    val rationale: String,
    val status: String = "VERIFIED",
    val inConfidenceBand: Boolean = false,
    val kickoffWindow: String = "",
    val matchStatus: MatchStatus = MatchStatus.PENDING,
    val finalScore: String = "",
    val postMortemNote: String = ""
) {
    val isSkipped: Boolean
        get() = status.contains("SKIP", ignoreCase = true) ||
            market.contains("SKIP", ignoreCase = true) ||
            apiSource.contains("MISSING", ignoreCase = true)

    fun toPipeRow(): String =
        "$match | $league | $market | $estOdds | $estProbability | $apiSource | $rationale"
}

data class PredictionSlip(
    val id: String,
    val horizon: SlipHorizon,
    val targetOdds: String,
    val estimatedTotalOdds: String,
    val oddsStatusTag: String,
    val apiNotes: String,
    val legs: List<PredictionLeg>,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val isSaved: Boolean = false,
    val outcome: SlipOutcome = SlipOutcome.PENDING
) {
    val bustedLegsCount: Int
        get() = legs.count { it.matchStatus == MatchStatus.SETTLED_LOST }
}

data class ChatMessage(
    val id: String,
    val role: String, // "user" or "model"
    val text: String,
    val timestampMillis: Long = System.currentTimeMillis(),
    val hasUnverifiedAiTag: Boolean = false
)

data class AdminAuditEntry(
    val id: String,
    val actorUid: String,
    val commandText: String,
    val parsedAction: String,
    val targetHorizon: String,
    val targetMatch: String,
    val status: String, // EXECUTED or REJECTED
    val reason: String,
    val createdAtMillis: Long = System.currentTimeMillis()
)

data class SyncRunStatus(
    val status: String = "STANDBY", // STANDBY, READ_ONLY, RUNNING, SUCCESS, MISSING_FEED_KEYS, ERROR
    val lastSyncAtMillis: Long? = null,
    val matchesProcessed: Int = 0,
    val passedCount: Int = 0,
    val skippedCount: Int = 0,
    val triggerSource: String = "SCHEDULED_0600_EAT",
    val scheduleLabel: String = "06:00 EAT (Africa/Dar_es_Salaam)",
    val summaryNote: String = "Read-only cached/status view — awaiting next scheduled daily run.",
    val isFallbackReadOnly: Boolean = false
)

enum class FindingSeverity {
    OK,
    MISSING,
    CONFLICT,
    BLOCKED_MARKET,
    UNVERIFIED_SIGNAL
}

data class AuditFinding(
    val severity: FindingSeverity,
    val label: String,
    val detail: String
)

data class PayloadAuditResult(
    val apiFootballDetected: Boolean,
    val sportmonksDetected: Boolean,
    val secondaryAiDetected: Boolean,
    val readinessPercent: Int,
    val missingFields: List<String>,
    val conflicts: List<String>,
    val blockedMarketsFound: List<String>,
    val findings: List<AuditFinding>,
    val recommendedVerdict: String,
    val summaryLine: String
)

sealed interface AsyncUiState<out T> {
    data object Idle : AsyncUiState<Nothing>
    data object Loading : AsyncUiState<Nothing>
    data class Streaming(val partialText: String) : AsyncUiState<Nothing>
    data class Success<T>(val data: T) : AsyncUiState<T>
    data class Error(val message: String) : AsyncUiState<Nothing>
}
