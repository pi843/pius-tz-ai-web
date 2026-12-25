package com.example.data.model

enum class CandidateFilter(val label: String) {
    TOP_RANKED("Top Ranked"),
    PASSED("Passed"),
    SKIPPED("Skipped"),
    HIDDEN_GEMS("Hidden Gems"),
    DAILY_24H("24h"),
    TWO_DAYS_48H("2 Days"),
    WEEKLY_7D("Weekly")
}

/**
 * Represents a single fixture inside the 100-match candidate funnel.
 * Strictly honors Market Lock (1X2, 1X/2X, Over 0.5/1.5, or SKIP / DATA NEEDED).
 */
data class CandidateMatch(
    val rank: Int,
    val matchId: String,
    val match: String,
    val league: String,
    val horizon: SlipHorizon,
    val isHiddenGem: Boolean,
    val isPopularFavorite: Boolean,
    val apiSource: String,
    val kickoffWindow: String,
    // Last 5 form profile
    val homeLast5: String,
    val awayLast5: String,
    val goalsScoredLast5: String,
    val goalsConcededLast5: String,
    val cleanSheetsLast5: String,
    val splitTrend: String,
    // Strength & ratings
    val attackStrength: Int, // 0..100, 0 if MISSING_API_FIELD
    val defenseStrength: Int, // 0..100, 0 if MISSING_API_FIELD
    val eloDiff: Int?, // null if MISSING_API_FIELD
    val h2hSummary: String,
    val rotationInjuryNote: String,
    val restTravelNote: String,
    val stakesLabel: String,
    // Market profile & scoring
    val assignedMarket: String,
    val estOdds: String,
    val winProbabilityPct: Int, // 0..99 model-estimated (never 100)
    val compositeScore: Int, // 0..100
    val passed: Boolean,
    val skipReason: String = "",
    val missingFields: List<String> = emptyList()
)

data class CandidatePoolSummary(
    val totalEvaluated: Int,
    val passedCount: Int,
    val skippedCount: Int,
    val hiddenGemsCount: Int,
    val popularCount: Int,
    val verifiedFeedCount: Int,
    val unverifiedSlotCount: Int,
    val sourceSummary: String,
    val generatedAtMillis: Long = System.currentTimeMillis(),
    val candidates: List<CandidateMatch>
) {
    val topRankings: List<CandidateMatch>
        get() = candidates.filter { it.passed }.sortedByDescending { it.compositeScore }.take(12)
}
