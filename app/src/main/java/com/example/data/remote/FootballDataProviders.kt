package com.example.data.remote

import android.util.Log
import com.example.BuildConfig
import com.example.data.model.ApiConnectionState
import com.example.data.model.ApiFetchResult
import com.example.data.model.ApiProvider
import com.example.data.model.ApiProviderStatus
import com.example.data.util.EatTime
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit

private const val TAG = "FootballDataClient"
private const val MAX_FIXTURES_IN_PAYLOAD = 100

interface FootballDataClient {
    fun isProxyConfigured(): Boolean
    fun initialStatus(provider: ApiProvider): ApiProviderStatus
    suspend fun testConnection(provider: ApiProvider): ApiProviderStatus
    suspend fun fetchFixturesForDate(
        provider: ApiProvider,
        dateIso: String = EatTime.todayDateIso()
    ): ApiFetchResult
}

internal object ApiKeyValidator {
    private val placeholderPrefixes = listOf("YOUR_", "MY_", "REPLACE_", "CHANGEME", "PLACEHOLDER")

    fun resolveKeyOrNull(raw: String?): String? {
        val cleaned = raw?.trim().orEmpty()
        if (cleaned.isEmpty()) return null
        val upper = cleaned.uppercase(Locale.ROOT)
        if (placeholderPrefixes.any { upper.startsWith(it) }) return null
        return cleaned
    }

    fun redactSecret(message: String, vararg secrets: String?): String {
        var sanitized = message
        secrets.forEach { secret ->
            val value = secret?.trim()
            if (!value.isNullOrEmpty() && value.length >= 6) {
                sanitized = sanitized.replace(value, "[REDACTED]")
            }
        }
        return sanitized
    }
}

internal object ProxyConfigValidator {
    fun resolveProxyUrlOrNull(raw: String?): HttpUrl? {
        val unquoted = raw
            ?.trim()
            ?.removeSurrounding("\"")
            ?.removeSurrounding("'")
            ?.trim()
        val cleaned = ApiKeyValidator.resolveKeyOrNull(unquoted)?.trimEnd('/') ?: return null

        // Explicitly reject insecure cleartext http:// URLs.
        if (cleaned.startsWith("http://", ignoreCase = true)) return null

        val withScheme = when {
            cleaned.startsWith("https://", ignoreCase = true) -> cleaned
            cleaned.startsWith("//") -> "https:$cleaned"
            cleaned.contains("://") -> return null // Reject non-HTTPS schemes (ftp://, etc.)
            else -> "https://$cleaned"
        }

        val normalized = if (withScheme.endsWith("/api", ignoreCase = true)) {
            withScheme.dropLast(4).trimEnd('/')
        } else {
            withScheme
        }
        val parsed = normalized.toHttpUrlOrNull() ?: return null
        if (!parsed.isHttps) return null
        if (!parsed.host.contains('.')) return null
        if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) return null
        return parsed
    }

    internal fun sanitizeReason(raw: String?, proxyHost: String?): String {
        val cleaned = raw?.trim().orEmpty()
        if (cleaned.isEmpty()) return ""
        val withoutUrls = cleaned.replace(Regex("https?://\\S+", RegexOption.IGNORE_CASE), "[proxy]")
        val withoutHost = if (!proxyHost.isNullOrBlank()) {
            withoutUrls.replace(proxyHost, "[proxy]", ignoreCase = true)
        } else {
            withoutUrls
        }
        return withoutHost.take(140)
    }

    internal fun parseStatusPayload(
        provider: ApiProvider,
        httpCode: Int,
        bodyText: String,
        proxyHost: String? = null
    ): Pair<ApiConnectionState, String> {
        val json = runCatching { JSONObject(bodyText) }.getOrNull()
        val serverReason = sanitizeReason(
            json?.optString("reason")?.ifBlank { json.optString("error") }?.ifBlank { json.optString("message") },
            proxyHost
        )

        if (httpCode !in 200..299) {
            val detail = when {
                serverReason.isNotBlank() -> "HTTP $httpCode — $serverReason"
                httpCode == 401 || httpCode == 403 -> "HTTP $httpCode — blocked by CORS or authorization policy."
                httpCode == 404 -> "HTTP 404 — health/status endpoint not found on proxy."
                httpCode == 503 -> "HTTP 503 — provider secret not configured on backend proxy."
                httpCode == 502 || httpCode == 504 -> "HTTP $httpCode — upstream provider unreachable from proxy."
                else -> "HTTP $httpCode — backend proxy returned an error."
            }
            return ApiConnectionState.UNAVAILABLE to detail
        }

        if (json == null) {
            return ApiConnectionState.UNAVAILABLE to
                "HTTP $httpCode — invalid JSON response; secret not confirmed."
        }

        // Support both /api/<provider>/status and unified /api/health payloads.
        val providerObj = json.optJSONObject("providers")?.optJSONObject(provider.id)
        val explicitConfigured: Boolean? = when {
            providerObj?.has("configured") == true -> providerObj.optBoolean("configured", false)
            json.has("configured") -> json.optBoolean("configured", false)
            provider == ApiProvider.API_FOOTBALL && json.has("footballConfigured") ->
                json.optBoolean("footballConfigured", false)
            provider == ApiProvider.SPORTMONKS && json.has("sportmonksConfigured") ->
                json.optBoolean("sportmonksConfigured", false)
            else -> null
        }

        val statusText = (providerObj?.optString("status") ?: json.optString("status"))
            .trim()
            .lowercase(Locale.ROOT)
        val activeFlag = when {
            providerObj?.has("active") == true -> providerObj.optBoolean("active", false)
            json.has("active") -> json.optBoolean("active", false)
            else -> explicitConfigured == true
        }

        return when {
            explicitConfigured == false || statusText == "missing_secret" -> {
                ApiConnectionState.UNAVAILABLE to (
                    serverReason.ifBlank { "Provider secret is not configured on backend proxy." }
                    )
            }
            explicitConfigured == null -> {
                ApiConnectionState.UNAVAILABLE to
                    "HTTP $httpCode — proxy did not confirm provider secret status."
            }
            !activeFlag || statusText == "unavailable" || statusText == "error" -> {
                ApiConnectionState.UNAVAILABLE to (
                    serverReason.ifBlank { "Provider secret present, but upstream check failed." }
                    )
            }
            else -> {
                ApiConnectionState.ACTIVE to "Provider secret confirmed via backend proxy (EAT)."
            }
        }
    }
}

/**
 * Routes API-Football and Sportmonks requests exclusively through a single configurable
 * HTTPS backend proxy URL read from BuildConfig.BACKEND_PROXY_URL.
 *
 * Zero provider API keys, tokens, or third-party endpoints exist in the Android client.
 * Never logs or displays the proxy URL in UI or error messages.
 */
class OkHttpFootballDataClient(
    private val httpClient: OkHttpClient = defaultClient(),
    private val proxyUrlProvider: () -> String? = { BuildConfig.BACKEND_PROXY_URL },
    private val authTokenProvider: suspend () -> String? = {
        try {
            Firebase.auth.currentUser?.getIdToken(false)?.await()?.token
        } catch (_: Exception) {
            null
        }
    }
) : FootballDataClient {

    private fun resolveProxyBase(): HttpUrl? =
        ProxyConfigValidator.resolveProxyUrlOrNull(proxyUrlProvider())

    override fun isProxyConfigured(): Boolean = resolveProxyBase() != null

    override fun initialStatus(provider: ApiProvider): ApiProviderStatus {
        return if (isProxyConfigured()) {
            // Never assume green Active until the proxy confirms the provider secret is configured.
            ApiProviderStatus(
                provider = provider,
                state = ApiConnectionState.UNAVAILABLE,
                summary = "Unavailable",
                detail = "Awaiting check — tap Check Status to confirm provider secret."
            )
        } else {
            ApiProviderStatus(
                provider = provider,
                state = ApiConnectionState.UNAVAILABLE,
                summary = "Unavailable",
                detail = "Backend proxy URL not configured in build secrets."
            )
        }
    }

    override suspend fun testConnection(provider: ApiProvider): ApiProviderStatus =
        withContext(Dispatchers.IO) {
            val base = resolveProxyBase() ?: return@withContext ApiProviderStatus(
                provider = provider,
                state = ApiConnectionState.UNAVAILABLE,
                summary = "Unavailable",
                detail = "Backend proxy URL not configured in build secrets.",
                checkedAtMillis = System.currentTimeMillis()
            )

            val segment = when (provider) {
                ApiProvider.API_FOOTBALL -> "football"
                ApiProvider.SPORTMONKS -> "sportmonks"
            }

            val token = authTokenProvider()?.takeIf { it.isNotBlank() }
            val probePaths = listOf(
                "api/$segment/status",
                "api/health",
                "health",
                ""
            )

            try {
                var code = 404
                var bodyText = ""
                for (path in probePaths) {
                    val builder = base.newBuilder()
                    if (path.isNotEmpty()) {
                        builder.addPathSegments(path)
                    }
                    httpClient.newCall(buildGetRequest(builder.build(), token)).execute().use { response ->
                        code = response.code
                        bodyText = response.body?.string().orEmpty()
                    }
                    if (code != 404) break
                }

                val (state, detail) = ProxyConfigValidator.parseStatusPayload(
                    provider = provider,
                    httpCode = code,
                    bodyText = bodyText,
                    proxyHost = base.host
                )
                ApiProviderStatus(
                    provider = provider,
                    state = state,
                    summary = state.label,
                    detail = detail,
                    checkedAtMillis = System.currentTimeMillis()
                )
            } catch (e: java.net.SocketTimeoutException) {
                Log.w(TAG, "Proxy status check timed out for ${provider.id}")
                ApiProviderStatus(
                    provider = provider,
                    state = ApiConnectionState.UNAVAILABLE,
                    summary = "Unavailable",
                    detail = "Timeout error reaching backend proxy.",
                    checkedAtMillis = System.currentTimeMillis()
                )
            } catch (e: java.net.UnknownHostException) {
                Log.w(TAG, "Proxy DNS error for ${provider.id}")
                ApiProviderStatus(
                    provider = provider,
                    state = ApiConnectionState.UNAVAILABLE,
                    summary = "Unavailable",
                    detail = "Network/DNS error reaching backend proxy.",
                    checkedAtMillis = System.currentTimeMillis()
                )
            } catch (e: javax.net.ssl.SSLException) {
                Log.w(TAG, "Proxy TLS error for ${provider.id}")
                ApiProviderStatus(
                    provider = provider,
                    state = ApiConnectionState.UNAVAILABLE,
                    summary = "Unavailable",
                    detail = "TLS/SSL handshake failed reaching backend proxy.",
                    checkedAtMillis = System.currentTimeMillis()
                )
            } catch (_: IOException) {
                Log.w(TAG, "Backend proxy status check unreachable for ${provider.id}")
                ApiProviderStatus(
                    provider = provider,
                    state = ApiConnectionState.UNAVAILABLE,
                    summary = "Unavailable",
                    detail = "Network/CORS error reaching backend proxy.",
                    checkedAtMillis = System.currentTimeMillis()
                )
            } catch (_: Exception) {
                Log.w(TAG, "Backend proxy status parse error for ${provider.id}")
                ApiProviderStatus(
                    provider = provider,
                    state = ApiConnectionState.UNAVAILABLE,
                    summary = "Unavailable",
                    detail = "Unexpected response from backend proxy.",
                    checkedAtMillis = System.currentTimeMillis()
                )
            }
        }

    override suspend fun fetchFixturesForDate(
        provider: ApiProvider,
        dateIso: String
    ): ApiFetchResult = withContext(Dispatchers.IO) {
        val base = resolveProxyBase() ?: return@withContext ApiFetchResult.Failure(
            state = ApiConnectionState.UNAVAILABLE,
            message = "Backend proxy URL not configured in build secrets."
        )

        val segment = when (provider) {
            ApiProvider.API_FOOTBALL -> "football"
            ApiProvider.SPORTMONKS -> "sportmonks"
        }
        val url = base.newBuilder()
            .addPathSegments("api/$segment/fixtures")
            .addQueryParameter("date", dateIso)
            .addQueryParameter("timezone", EatTime.ZONE_ID)
            .build()

        val token = authTokenProvider()?.takeIf { it.isNotBlank() }

        try {
            httpClient.newCall(buildGetRequest(url, token)).execute().use { response ->
                val bodyText = response.body?.string().orEmpty()
                if (!response.isSuccessful || bodyText.isBlank()) {
                    val json = runCatching { JSONObject(bodyText) }.getOrNull()
                    val serverReason = ProxyConfigValidator.sanitizeReason(
                        json?.optString("reason")?.ifBlank { json.optString("error") },
                        base.host
                    )
                    val msg = if (serverReason.isNotBlank()) {
                        "HTTP ${response.code} — $serverReason"
                    } else {
                        "HTTP ${response.code} — fixture sync failed on backend proxy."
                    }
                    return@withContext ApiFetchResult.Failure(
                        state = ApiConnectionState.UNAVAILABLE,
                        message = msg
                    )
                }

                val root = JSONObject(bodyText)
                val arr = root.optJSONArray("fixtures")
                    ?: root.optJSONArray("response")
                    ?: root.optJSONArray("data")
                    ?: JSONArray()

                val compact = JSONArray()
                val count = minOf(arr.length(), MAX_FIXTURES_IN_PAYLOAD)
                for (i in 0 until count) {
                    val item = arr.optJSONObject(i) ?: continue
                    val rawKickoff = item.optString("starting_at")
                        .ifBlank { item.optString("date") }
                        .ifBlank { item.optJSONObject("fixture")?.optString("date").orEmpty() }
                    val formattedKickoff = if (rawKickoff.isNotBlank()) EatTime.formatKickoffEat(rawKickoff) else "MISSING_API_FIELD"

                    compact.put(
                        JSONObject().apply {
                            put("fixture_id", item.optString("fixture_id").ifBlank { item.optString("id") })
                            if (item.has("name")) {
                                put("name", item.optString("name"))
                            } else {
                                val teams = item.optJSONObject("teams")
                                put("home", item.optString("home").ifBlank { teams?.optJSONObject("home")?.optString("name").orEmpty() })
                                put("away", item.optString("away").ifBlank { teams?.optJSONObject("away")?.optString("name").orEmpty() })
                            }
                            put("league", item.optString("league").ifBlank { item.optJSONObject("league")?.optString("name").orEmpty() })
                            put("date", rawKickoff)
                            put("kickoff_eat", formattedKickoff)
                            if (item.has("status")) put("status", item.optString("status"))
                        }
                    )
                }

                val envelope = JSONObject().apply {
                    put("provider", if (provider == ApiProvider.API_FOOTBALL) "API-Football" else "Sportmonks v3")
                    put("date_eat", dateIso)
                    put("timezone", EatTime.ZONE_ID)
                    put("total_returned", arr.length())
                    put("fixtures", compact)
                }

                ApiFetchResult.Success(
                    compactPayload = envelope.toString(2),
                    fixtureCount = count,
                    dateIso = dateIso
                )
            }
        } catch (_: java.net.SocketTimeoutException) {
            Log.w(TAG, "Backend proxy fixture sync timed out for ${provider.id}")
            ApiFetchResult.Failure(
                state = ApiConnectionState.UNAVAILABLE,
                message = "Timeout error reaching backend proxy."
            )
        } catch (_: java.net.UnknownHostException) {
            Log.w(TAG, "Backend proxy DNS error for ${provider.id}")
            ApiFetchResult.Failure(
                state = ApiConnectionState.UNAVAILABLE,
                message = "Network/DNS error reaching backend proxy."
            )
        } catch (_: IOException) {
            Log.w(TAG, "Backend proxy fixture sync network/CORS error for ${provider.id}")
            ApiFetchResult.Failure(
                state = ApiConnectionState.UNAVAILABLE,
                message = "Network/CORS error reaching backend proxy."
            )
        } catch (_: Exception) {
            Log.w(TAG, "Backend proxy fixture sync parse error for ${provider.id}")
            ApiFetchResult.Failure(
                state = ApiConnectionState.UNAVAILABLE,
                message = "Unexpected response from backend proxy."
            )
        }
    }

    private fun buildGetRequest(url: HttpUrl, bearerToken: String?): Request {
        val builder = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("X-Timezone", EatTime.ZONE_ID)
            .get()
        if (!bearerToken.isNullOrBlank()) {
            builder.header("Authorization", "Bearer $bearerToken")
        }
        return builder.build()
    }

    companion object {
        private fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .callTimeout(18, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }
}
