package com.example

import com.example.data.model.SlipHorizon
import com.example.data.remote.ProxyConfigValidator
import com.example.data.util.EatTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EatTimeAndProxyTest {

    @Test
    fun formatsUtcTimestampIntoDarEsSalaamEatPlus3() {
        // 2026-12-24T22:15:00Z == 2026-12-25 01:15 EAT (crosses midnight in UTC+3)
        val formatted = EatTime.formatKickoffEat("2026-12-24T22:15:00Z")
        assertTrue("Expected EAT suffix, got: $formatted", formatted.endsWith("EAT"))
        assertTrue("Expected 25 Dec rollover, got: $formatted", formatted.contains("25 Dec"))
        assertTrue("Expected 01:15 EAT, got: $formatted", formatted.contains("01:15"))
    }

    @Test
    fun formatsMissingKickoffHonestly() {
        assertEquals("MISSING_API_FIELD", EatTime.formatKickoffEat(""))
        assertEquals("MISSING_API_FIELD", EatTime.formatKickoffEat("MISSING_API_FIELD"))
        assertEquals("MISSING_API_FIELD", EatTime.formatCountdownOrKickoffEat("MISSING_API_FIELD"))
    }

    @Test
    fun evaluatesSlipWindowsStrictlyAgainstEatReference() {
        val nowMs = EatTime.parseKickoffMillis("2026-12-25T09:00:00+03:00")!!
        // +10h -> 24h
        assertEquals(
            SlipHorizon.DAILY_24H,
            EatTime.evaluateHorizonFromKickoff("2026-12-25T16:00:00Z", nowMs) // 19:00 EAT
        )
        // +30h -> 48h
        assertEquals(
            SlipHorizon.TWO_DAYS_48H,
            EatTime.evaluateHorizonFromKickoff("2026-12-26T12:00:00Z", nowMs) // 15:00 EAT
        )
        // +96h -> 7d
        assertEquals(
            SlipHorizon.WEEKLY_7D,
            EatTime.evaluateHorizonFromKickoff("2026-12-29T06:00:00Z", nowMs) // 09:00 EAT
        )
        // Past match -> null
        assertNull(
            EatTime.evaluateHorizonFromKickoff("2026-12-25T05:00:00Z", nowMs) // 08:00 EAT
        )
    }

    @Test
    fun formatsCountdownWithEatTime() {
        val nowMs = EatTime.parseKickoffMillis("2026-12-25T12:00:00+03:00")!!
        val label = EatTime.formatCountdownOrKickoffEat("2026-12-25T12:30:00Z", nowMs) // 15:30 EAT (+3h 30m)
        assertTrue("Expected 15:30 EAT, got: $label", label.contains("15:30 EAT"))
        assertTrue("Expected (3h 30m), got: $label", label.contains("(3h 30m)"))
    }

    @Test
    fun proxyConfigValidatorAcceptsHttpsOnlyAndRejectsPlaceholdersOrCredentials() {
        assertNull(ProxyConfigValidator.resolveProxyUrlOrNull(""))
        assertNull(ProxyConfigValidator.resolveProxyUrlOrNull("YOUR_BACKEND_PROXY_URL_HERE"))
        assertNull(ProxyConfigValidator.resolveProxyUrlOrNull("http://insecure.example.com"))
        assertNull(ProxyConfigValidator.resolveProxyUrlOrNull("https://user:pass@example.com"))
        val valid = ProxyConfigValidator.resolveProxyUrlOrNull("  https://proxy.example.com/  ")
        assertNotNull(valid)
        assertEquals("https://proxy.example.com/", valid.toString())
        val normalizedApi = ProxyConfigValidator.resolveProxyUrlOrNull("https://proxy.example.com/api/")
        assertNotNull(normalizedApi)
        assertEquals("https://proxy.example.com/", normalizedApi.toString())
        val bareHost = ProxyConfigValidator.resolveProxyUrlOrNull("worker.example.workers.dev")
        assertNotNull(bareHost)
        assertEquals("https://worker.example.workers.dev/", bareHost.toString())
        val bareHostWithApi = ProxyConfigValidator.resolveProxyUrlOrNull("  \"worker.example.workers.dev/api/\"  ")
        assertNotNull(bareHostWithApi)
        assertEquals("https://worker.example.workers.dev/", bareHostWithApi.toString())
        val protoRelative = ProxyConfigValidator.resolveProxyUrlOrNull("//worker.example.workers.dev")
        assertNotNull(protoRelative)
        assertEquals("https://worker.example.workers.dev/", protoRelative.toString())
        assertNull(ProxyConfigValidator.resolveProxyUrlOrNull("not-a-domain"))
        assertNull(ProxyConfigValidator.resolveProxyUrlOrNull("ftp://proxy.example.com"))
    }

    @Test
    fun sanitizeReasonRedactsProxyUrlsAndHosts() {
        val redacted = ProxyConfigValidator.sanitizeReason(
            "Failed reaching https://secret-proxy.example.com/api/football/status on secret-proxy.example.com",
            "secret-proxy.example.com"
        )
        assertTrue("Expected proxy URL stripped, got: $redacted", !redacted.contains("https://"))
        assertTrue("Expected host stripped, got: $redacted", !redacted.contains("secret-proxy.example.com"))
    }
}
