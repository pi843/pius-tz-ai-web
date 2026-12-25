package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.ApiConnectionState
import com.example.data.model.ApiProvider
import com.example.data.model.ApiProviderStatus
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.data.util.EatTime
import com.example.ui.theme.TelemetryCyan

/**
 * Displays strictly non-sensitive Active / Unavailable status indicators.
 * Never reveals keys, tokens, secret names, headers, or backend endpoints.
 */
@Composable
fun ApiSettingsPanel(
    apiFootballStatus: ApiProviderStatus,
    sportmonksStatus: ApiProviderStatus,
    onTestConnection: (ApiProvider) -> Unit,
    onFetchFixtures: (ApiProvider) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Shield,
                        contentDescription = "Data Feed Status",
                        tint = EmeraldPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Service Status",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold
                    )
                }
                StatusPill(
                    text = "PROTECTED",
                    containerColor = EmeraldContainer,
                    contentColor = EmeraldPrimary
                )
            }

            // Gemini Analysis Engine (non-sensitive indicator only)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.30f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Gemini Analysis Engine",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "100-match funnel scoring & EN/SW analyst",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusPill(
                        text = "Active",
                        containerColor = EmeraldContainer,
                        contentColor = EmeraldPrimary,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "Active",
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    )
                }
            }

            ApiProviderStatusCard(
                status = apiFootballStatus,
                onTestClick = { onTestConnection(ApiProvider.API_FOOTBALL) },
                onFetchClick = { onFetchFixtures(ApiProvider.API_FOOTBALL) }
            )

            ApiProviderStatusCard(
                status = sportmonksStatus,
                onTestClick = { onTestConnection(ApiProvider.SPORTMONKS) },
                onFetchClick = { onFetchFixtures(ApiProvider.SPORTMONKS) }
            )

            Text(
                text = "Auto-checks status and syncs the 100-match pool every 5 min while open (Africa/Dar_es_Salaam, EAT / UTC+3). Credentials and proxy URLs remain hidden; unavailable feeds stay in read-only fallback and retry automatically.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ApiProviderStatusCard(
    status: ApiProviderStatus,
    onTestClick: () -> Unit,
    onFetchClick: () -> Unit
) {
    val (accent, badgeBg, icon) = when (status.state) {
        ApiConnectionState.ACTIVE -> Triple(EmeraldPrimary, EmeraldContainer, Icons.Filled.CheckCircle)
        ApiConnectionState.UNAVAILABLE -> Triple(AlertCoral, CoralContainer, Icons.Filled.CloudOff)
        ApiConnectionState.CHECKING -> Triple(TelemetryCyan, CyanContainer, Icons.Filled.Sync)
    }

    val checkedLabel = status.checkedAtMillis?.let { EatTime.formatTimeEat(it) }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.30f))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = status.provider.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = status.provider.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                StatusPill(
                    text = status.state.label,
                    containerColor = badgeBg,
                    contentColor = accent,
                    leadingIcon = {
                        if (status.state == ApiConnectionState.CHECKING) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(11.dp),
                                strokeWidth = 1.5.dp,
                                color = accent
                            )
                        } else {
                            Icon(
                                imageVector = icon,
                                contentDescription = status.state.label,
                                tint = accent,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                )
            }

            if (status.detail.isNotBlank() || checkedLabel != null) {
                val isError = status.state == ApiConnectionState.UNAVAILABLE
                val info = buildString {
                    if (status.detail.isNotBlank()) append(status.detail)
                    if (checkedLabel != null) {
                        if (isNotEmpty()) append(" • ")
                        append("Checked $checkedLabel")
                    }
                }
                if (isError) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("status_error_${status.provider.id}"),
                        color = CoralContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, AlertCoral.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = info,
                            style = MaterialTheme.typography.labelSmall,
                            color = AlertCoral,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                        )
                    }
                } else {
                    Text(
                        text = info,
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldPrimary
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onTestClick,
                    enabled = status.state != ApiConnectionState.CHECKING && !status.isFetchingFixtures,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("test_connection_${status.provider.id}"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (status.state == ApiConnectionState.ACTIVE) EmeraldPrimary else MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = if (status.state == ApiConnectionState.ACTIVE) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                    )
                ) {
                    if (status.state == ApiConnectionState.CHECKING) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = TelemetryCyan
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Checking...")
                    } else {
                        Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Check Status", style = MaterialTheme.typography.labelLarge)
                    }
                }

                OutlinedButton(
                    onClick = onFetchClick,
                    enabled = status.state != ApiConnectionState.CHECKING && !status.isFetchingFixtures,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("fetch_fixtures_${status.provider.id}"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        1.dp,
                        if (status.state == ApiConnectionState.ACTIVE) {
                            TelemetryCyan.copy(alpha = 0.7f)
                        } else {
                            MaterialTheme.colorScheme.outline
                        }
                    )
                ) {
                    if (status.isFetchingFixtures) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = TelemetryCyan
                        )
                    } else {
                        Icon(
                            Icons.Filled.CloudDownload,
                            contentDescription = "Sync 100-match candidate feed",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Sync Pool")
                    }
                }
            }
        }
    }
}
