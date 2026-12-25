package com.example

import com.example.data.ai.AdminCommandValidator
import com.example.data.ai.ParsedAdminCommand
import com.example.data.grounding.CandidatePoolScorer
import com.example.data.model.CandidateMatch
import com.example.data.model.SlipHorizon
import com.example.data.util.EatTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CandidatePoolScorerTest {

    @Test
    fun `empty payloads produce honest 100-slot skipped funnel`() {
        val pool = CandidatePoolScorer.buildPoolFromPayloads("", "")
        assertEquals(100, pool.totalEvaluated)
        assertEquals(0, pool.passedCount)
        assertEquals(100, pool.skippedCount)
        assertEquals(100, pool.unverifiedSlotCount)
        assertTrue(pool.candidates.all { it.assignedMarket == "SKIP / DATA NEEDED" })
    }

    @Test
    fun `reconciles api-football and sportmonks payloads into 100-match pool`() {
        val apiFootball = """
            {
              "fixtures": [
                { "fixture_id": 101, "home": "Arsenal", "away": "Everton", "league": "Premier League", "date": "2026-12-25T15:00Z", "form": "WWWDW", "standings": 1, "xg": 2.4, "odds": 1.32, "h2h": "4W-1D", "injuries": "none" }
              ]
            }
        """.trimIndent()
        val sportmonks = """
            {
              "fixtures": [
                { "fixture_id": 5001, "name": "Arsenal vs Everton", "starting_at": "2026-12-25 15:00:00", "league": "Premier League", "form": "WWWDW", "xg": 2.3 }
              ]
            }
        """.trimIndent()

        val fixedNow = EatTime.parseKickoffMillis("2026-12-25T02:00:00Z")!!
        val pool = CandidatePoolScorer.buildPoolFromPayloads(apiFootball, sportmonks, nowMillis = fixedNow)
        assertEquals(100, pool.totalEvaluated)
        assertEquals(1, pool.verifiedFeedCount)
        val top = pool.candidates.first()
        assertEquals("Arsenal vs Everton", top.match)
        assertEquals("Both (Reconciled)", top.apiSource)
        assertEquals(SlipHorizon.DAILY_24H, top.horizon)
        assertEquals("25 Dec • 18:00 EAT", top.kickoffWindow)
        assertTrue(top.passed)
        assertTrue(top.winProbabilityPct in 55..99)
    }

    @Test
    fun `mergeAiCandidates sanitizes disallowed markets to skip`() {
        val base = CandidatePoolScorer.buildPoolFromPayloads("", "")
        val ai = listOf(
            CandidateMatch(
                rank = 1,
                matchId = "ai_1",
                match = "Real Madrid vs Getafe",
                league = "La Liga",
                horizon = SlipHorizon.DAILY_24H,
                isHiddenGem = false,
                isPopularFavorite = true,
                apiSource = "MISSING_API_FIELD",
                kickoffWindow = "MISSING_API_FIELD",
                homeLast5 = "WWWWW",
                awayLast5 = "LDLLL",
                goalsScoredLast5 = "12",
                goalsConcededLast5 = "2",
                cleanSheetsLast5 = "3",
                splitTrend = "Strong home",
                attackStrength = 91,
                defenseStrength = 84,
                eloDiff = 240,
                h2hSummary = "Dominant",
                rotationInjuryNote = "MISSING_API_FIELD",
                restTravelNote = "Normal",
                stakesLabel = "Title race",
                assignedMarket = "BTTS Yes",
                estOdds = "1.80",
                winProbabilityPct = 70,
                compositeScore = 88,
                passed = true
            )
        )

        val merged = CandidatePoolScorer.mergeAiCandidates(base, ai)
        val found = merged.candidates.first { it.match == "Real Madrid vs Getafe" }
        assertFalse(found.passed)
        assertEquals("SKIP / DATA NEEDED", found.assignedMarket)
    }

    @Test
    fun `admin command rejects match that failed 100-match funnel`() {
        val pool = CandidatePoolScorer.buildPoolFromPayloads("", "")
        val rejectedPool = CandidatePoolScorer.mergeAiCandidates(
            pool,
            listOf(
                CandidateMatch(
                    rank = 1,
                    matchId = "rej_1",
                    match = "Club A vs Club B",
                    league = "League X",
                    horizon = SlipHorizon.DAILY_24H,
                    isHiddenGem = true,
                    isPopularFavorite = false,
                    apiSource = "MISSING_API_FIELD",
                    kickoffWindow = "MISSING_API_FIELD",
                    homeLast5 = "LLLLL",
                    awayLast5 = "LLLLL",
                    goalsScoredLast5 = "1",
                    goalsConcededLast5 = "9",
                    cleanSheetsLast5 = "0",
                    splitTrend = "Weak",
                    attackStrength = 25,
                    defenseStrength = 22,
                    eloDiff = 0,
                    h2hSummary = "MISSING_API_FIELD",
                    rotationInjuryNote = "MISSING_API_FIELD",
                    restTravelNote = "Heavy",
                    stakesLabel = "Low",
                    assignedMarket = "SKIP / DATA NEEDED",
                    estOdds = "N/A",
                    winProbabilityPct = 0,
                    compositeScore = 20,
                    passed = false,
                    skipReason = "Missing verified lineup & odds."
                )
            )
        )

        val outcome = AdminCommandValidator.applyCommand(
            parsed = ParsedAdminCommand(
                action = "ADD_LEG",
                horizonId = "24h",
                match = "Club A vs Club B",
                league = "League X",
                market = "Over 1.5 Goals",
                estOdds = "1.40",
                estProbability = "70%",
                apiSource = "MISSING_API_FIELD",
                rationale = "",
                kickoffWindow = "",
                matchStatus = "PENDING",
                slipOutcome = "PENDING",
                finalScore = "",
                postMortemNote = "",
                validationReason = ""
            ),
            currentSlips = emptyList(),
            candidatePool = rejectedPool
        )

        assertFalse(outcome.approved)
        assertEquals("REJECT", outcome.parsed.action)
    }

    @Test
    fun `excludes finished, stale past, missing kickoff, and beyond-7d fixtures from pending pools`() {
        val fixedNow = EatTime.parseKickoffMillis("2026-12-25T06:00:00+03:00")!!
        val apiFootball = """
            {
              "fixtures": [
                { "fixture_id": 1, "home": "Simba", "away": "Yanga", "league": "NBC Premier", "date": "2026-12-25T16:00:00+03:00", "status": "NS", "form": "WWWDW", "standings": 1, "xg": 2.1, "odds": 1.65, "h2h": "2W-2D", "injuries": "none" },
                { "fixture_id": 2, "home": "Chelsea", "away": "Fulham", "league": "Premier League", "date": "2026-12-26T20:00:00+03:00", "status": "NS", "form": "WDWWW", "standings": 4, "xg": 1.9, "odds": 1.55, "h2h": "3W-1D", "injuries": "none" },
                { "fixture_id": 3, "home": "Bayern", "away": "Bremen", "league": "Bundesliga", "date": "2026-12-30T19:30:00+03:00", "status": "NS", "form": "WWWWW", "standings": 1, "xg": 2.8, "odds": 1.25, "h2h": "5W", "injuries": "none" },
                { "fixture_id": 4, "home": "Milan", "away": "Lazio", "league": "Serie A", "date": "2026-12-25T18:00:00+03:00", "status": "FT", "form": "WWWDW", "standings": 2, "xg": 1.8, "odds": 1.70, "h2h": "2W-1D", "injuries": "none" },
                { "fixture_id": 5, "home": "Napoli", "away": "Roma", "league": "Serie A", "date": "2026-12-24T22:00:00+03:00", "status": "NS", "form": "WWWDW", "standings": 3, "xg": 1.9, "odds": 1.80, "h2h": "2W-2D", "injuries": "none" },
                { "fixture_id": 6, "home": "Porto", "away": "Benfica", "league": "Primeira Liga", "date": "", "status": "NS", "form": "WWWWW", "standings": 1, "xg": 2.0, "odds": 1.90, "h2h": "3W", "injuries": "none" },
                { "fixture_id": 7, "home": "Ajax", "away": "PSV", "league": "Eredivisie", "date": "2027-01-05T19:00:00+03:00", "status": "NS", "form": "WWWDW", "standings": 2, "xg": 2.5, "odds": 1.75, "h2h": "2W-2D", "injuries": "none" }
              ]
            }
        """.trimIndent()

        val pool = CandidatePoolScorer.buildPoolFromPayloads(apiFootball, "", nowMillis = fixedNow)
        val byName = pool.candidates.associateBy { it.match }

        val simba = byName.getValue("Simba vs Yanga")
        assertTrue(simba.passed)
        assertEquals(SlipHorizon.DAILY_24H, simba.horizon)
        assertEquals("25 Dec • 16:00 EAT", simba.kickoffWindow)

        val chelsea = byName.getValue("Chelsea vs Fulham")
        assertTrue(chelsea.passed)
        assertEquals(SlipHorizon.TWO_DAYS_48H, chelsea.horizon)

        val bayern = byName.getValue("Bayern vs Bremen")
        assertTrue(bayern.passed)
        assertEquals(SlipHorizon.WEEKLY_7D, bayern.horizon)

        val finished = byName.getValue("Milan vs Lazio")
        assertFalse(finished.passed)
        assertEquals("SKIP / DATA NEEDED", finished.assignedMarket)
        assertTrue(finished.skipReason.contains("finished/void", ignoreCase = true))

        val stale = byName.getValue("Napoli vs Roma")
        assertFalse(stale.passed)
        assertEquals("SKIP / DATA NEEDED", stale.assignedMarket)
        assertTrue(stale.skipReason.contains("stale/past", ignoreCase = true))

        val missing = byName.getValue("Porto vs Benfica")
        assertFalse(missing.passed)
        assertEquals("SKIP / DATA NEEDED", missing.assignedMarket)
        assertEquals("MISSING_API_FIELD", missing.kickoffWindow)

        val tooFar = byName.getValue("Ajax vs PSV")
        assertFalse(tooFar.passed)
        assertEquals("SKIP / DATA NEEDED", tooFar.assignedMarket)
        assertTrue(tooFar.skipReason.contains("7-day", ignoreCase = true))
    }

    @Test
    fun `mergeAiCandidates rejects past or missing kickoffs and aligns valid future EAT horizon`() {
        val fixedNow = EatTime.parseKickoffMillis("2026-12-25T06:00:00+03:00")!!
        val base = CandidatePoolScorer.buildPoolFromPayloads("", "", nowMillis = fixedNow)
        fun mk(match: String, kickoff: String, market: String = "Over 1.5 Goals") = CandidateMatch(
            rank = 1,
            matchId = match,
            match = match,
            league = "Premier League",
            horizon = SlipHorizon.DAILY_24H,
            isHiddenGem = false,
            isPopularFavorite = true,
            apiSource = "API-Football",
            kickoffWindow = kickoff,
            homeLast5 = "WWWWW",
            awayLast5 = "LDLLL",
            goalsScoredLast5 = "10",
            goalsConcededLast5 = "3",
            cleanSheetsLast5 = "2",
            splitTrend = "Strong home",
            attackStrength = 85,
            defenseStrength = 80,
            eloDiff = 150,
            h2hSummary = "Strong",
            rotationInjuryNote = "Clean",
            restTravelNote = "Normal",
            stakesLabel = "Title race",
            assignedMarket = market,
            estOdds = "1.45",
            winProbabilityPct = 78,
            compositeScore = 84,
            passed = true
        )

        val merged = CandidatePoolScorer.mergeAiCandidates(
            basePool = base,
            aiMatches = listOf(
                mk("Past FC vs Old FC", "2026-12-24T12:00:00Z"),
                mk("NoDate FC vs Void FC", "MISSING_API_FIELD"),
                mk("Future FC vs Next FC", "2026-12-27T15:00:00Z")
            ),
            nowMillis = fixedNow
        )

        val byName = merged.candidates.associateBy { it.match }
        assertFalse(byName.getValue("Past FC vs Old FC").passed)
        assertEquals("SKIP / DATA NEEDED", byName.getValue("Past FC vs Old FC").assignedMarket)
        assertFalse(byName.getValue("NoDate FC vs Void FC").passed)
        assertEquals("MISSING_API_FIELD", byName.getValue("NoDate FC vs Void FC").kickoffWindow)

        val future = byName.getValue("Future FC vs Next FC")
        assertTrue(future.passed)
        assertEquals(SlipHorizon.WEEKLY_7D, future.horizon)
        assertEquals("27 Dec • 18:00 EAT", future.kickoffWindow)
    }
}
