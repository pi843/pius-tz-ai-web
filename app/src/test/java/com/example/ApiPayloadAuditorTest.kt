package com.example

import com.example.data.grounding.ApiPayloadAuditor
import com.example.data.model.PredictionLeg
import com.example.data.model.PredictionSlip
import com.example.data.model.SlipHorizon
import com.example.data.remote.ApiKeyValidator
import com.example.data.util.SlipFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApiPayloadAuditorTest {

    @Test
    fun emptyInputsReturnSkipDataNeededAndZeroReadiness() {
        val result = ApiPayloadAuditor.audit("", "", "")
        assertEquals(0, result.readinessPercent)
        assertEquals("SKIP / DATA NEEDED", result.recommendedVerdict)
        assertFalse(result.apiFootballDetected)
        assertFalse(result.sportmonksDetected)
        assertTrue(result.missingFields.isNotEmpty())
    }

    @Test
    fun blocksDisallowedMarketsAndFlagsSecondaryAiNotes() {
        val af = """{"fixture":{"id":101,"date":"2026-12-26T15:00"},"league":{"name":"Premier League"},"standings":[{"rank":1}],"h2h":[],"injuries":[],"goals":{"avg":2.1},"odds":{"1x2":1.42}}"""
        val note = "ChatGPT says BTTS and Over 8.5 corners plus Under 2.5 goals."
        val result = ApiPayloadAuditor.audit(af, "", note)

        assertTrue(result.apiFootballDetected)
        assertTrue(result.secondaryAiDetected)
        assertTrue(result.blockedMarketsFound.contains("BTTS"))
        assertTrue(result.blockedMarketsFound.contains("Corners"))
        assertTrue(result.blockedMarketsFound.contains("Under Markets"))
        assertEquals("STRIP BLOCKED MARKETS", result.recommendedVerdict)
    }

    @Test
    fun detectsKickoffConflictBetweenApiFootballAndSportmonks() {
        val af = """{"fixture":{"id":55,"date":"2026-12-26T14:00"},"league":"La Liga","standings":"ok","h2h":"ok","lineups":"ok","xg":1.9,"odds":1.50}"""
        val sm = """{"fixture":{"id":55,"starting_at":"2026-12-26 18:00"},"league":"La Liga","standings":"ok","h2h":"ok","lineups":"ok","xg":1.9,"odds":1.95}"""
        val result = ApiPayloadAuditor.audit(af, sm, "")

        assertTrue(result.apiFootballDetected)
        assertTrue(result.sportmonksDetected)
        assertTrue(result.conflicts.any { it.contains("Kickoff timestamp mismatch") })
        assertTrue(result.conflicts.any { it.contains("odds delta") })
    }

    @Test
    fun slipFormatterOutputsExactPipeDelimitedRow() {
        val slip = PredictionSlip(
            id = "s1",
            horizon = SlipHorizon.DAILY_24H,
            targetOdds = "~3.00",
            estimatedTotalOdds = "3.04 [EST]",
            oddsStatusTag = "[ESTIMATED ODDS — VERIFY ON BOOKMAKER]",
            apiNotes = "MISSING_API_FIELD: lineups",
            legs = listOf(
                PredictionLeg(
                    match = "Club A vs Club B",
                    league = "Premier League",
                    market = "1X2 (Home Win)",
                    estOdds = "1.32",
                    estProbability = "76%",
                    apiSource = "API-Football",
                    rationale = "Dominant home xG differential."
                )
            )
        )
        val formatted = SlipFormatter.formatSingleSlip(slip)
        assertTrue(formatted.contains("Match | League | Market | Est. Odds | Est. Prob. | API Source | 1-Line Rationale"))
        assertTrue(formatted.contains("Club A vs Club B | Premier League | 1X2 (Home Win) | 1.32 | 76% | API-Football | Dominant home xG differential."))
    }

    @Test
    fun apiKeyValidatorRejectsPlaceholdersAndRedactsSecrets() {
        assertEquals(null, ApiKeyValidator.resolveKeyOrNull(""))
        assertEquals(null, ApiKeyValidator.resolveKeyOrNull("YOUR_FOOTBALL_API_KEY_HERE"))
        assertEquals(null, ApiKeyValidator.resolveKeyOrNull("MY_TOKEN"))
        assertEquals("live_abc12345", ApiKeyValidator.resolveKeyOrNull("  live_abc12345  "))
        assertEquals(
            "Error using [REDACTED]",
            ApiKeyValidator.redactSecret("Error using supersecret999", "supersecret999")
        )
    }
}
