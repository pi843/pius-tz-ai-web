package com.example.data.model

enum class ApiProvider(
    val id: String,
    val displayName: String,
    val subtitle: String
) {
    API_FOOTBALL(
        id = "api_football",
        displayName = "API-Football Feed",
        subtitle = "Primary fixtures, form, standings & odds source"
    ),
    SPORTMONKS(
        id = "sportmonks",
        displayName = "Sportmonks Feed",
        subtitle = "Secondary reconciliation, xG & lineup source"
    )
}

enum class ApiConnectionState(val label: String) {
    ACTIVE("Active"),
    UNAVAILABLE("Unavailable"),
    CHECKING("Checking...")
}

data class ApiProviderStatus(
    val provider: ApiProvider,
    val state: ApiConnectionState,
    val summary: String,
    val detail: String = "",
    val checkedAtMillis: Long? = null,
    val isFetchingFixtures: Boolean = false
)

sealed interface ApiFetchResult {
    data class Success(val compactPayload: String, val fixtureCount: Int, val dateIso: String) : ApiFetchResult
    data class Failure(val state: ApiConnectionState, val message: String) : ApiFetchResult
}
