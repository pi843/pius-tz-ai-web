package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.GppBad
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.ApiProvider
import com.example.data.model.ApiProviderStatus
import com.example.data.model.AsyncUiState
import com.example.data.model.AuditFinding
import com.example.data.model.FindingSeverity
import com.example.data.model.PayloadAuditResult
import com.example.ui.components.ApiSettingsPanel
import com.example.ui.components.ErrorBanner
import com.example.ui.components.StatusPill
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.ChampionshipGold
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.PitchVoid
import com.example.ui.theme.TelemetryCyan

@Composable
fun VerifyScreen(
    apiFootballPayload: String,
    sportmonksPayload: String,
    secondaryAiNotes: String,
    auditResult: PayloadAuditResult?,
    reconcileState: AsyncUiState<String>,
    apiFootballStatus: ApiProviderStatus,
    sportmonksStatus: ApiProviderStatus,
    onTestConnection: (ApiProvider) -> Unit,
    onFetchFixtures: (ApiProvider) -> Unit,
    onApiFootballChange: (String) -> Unit,
    onSportmonksChange: (String) -> Unit,
    onSecondaryAiChange: (String) -> Unit,
    onRunAudit: () -> Unit,
    onReconcileWithAi: () -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val previewRadar = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_verify_radar_1798157393172)
    } else null

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Telemetry Header Artwork
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 7f)
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    AsyncImage(
                        model = R.drawable.img_verify_radar_1798157393172,
                        contentDescription = "Data verification radar",
                        placeholder = previewRadar,
                        error = previewRadar,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        PitchVoid.copy(alpha = 0.2f),
                                        PitchVoid.copy(alpha = 0.88f)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        StatusPill(
                            text = "GROUNDING & RECONCILIATION",
                            containerColor = CyanContainer.copy(alpha = 0.9f),
                            contentColor = TelemetryCyan
                        )
                        Text(
                            text = "API-Football & Sportmonks Audit",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Backend feed status only — credentials and endpoints stay hidden.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // API Settings Panel (Live Status + Test Connection + Fetch Fixtures)
            item {
                ApiSettingsPanel(
                    apiFootballStatus = apiFootballStatus,
                    sportmonksStatus = sportmonksStatus,
                    onTestConnection = onTestConnection,
                    onFetchFixtures = onFetchFixtures,
                    modifier = Modifier.testTag("api_settings_panel")
                )
            }

            // Inputs Card
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Payload Inputs",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            TextButton(
                                onClick = onClearAll,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("verify_clear_button")
                            ) {
                                Icon(Icons.Filled.ClearAll, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Clear")
                            }
                        }

                        OutlinedTextField(
                            value = apiFootballPayload,
                            onValueChange = onApiFootballChange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 96.dp)
                                .testTag("api_football_input"),
                            label = { Text("API-Football JSON / Table (Primary)") },
                            placeholder = { Text("Paste fixture, standings, H2H, lineups, injuries, odds...") },
                            maxLines = 6,
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = EmeraldPrimary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline
                            )
                        )

                        OutlinedTextField(
                            value = sportmonksPayload,
                            onValueChange = onSportmonksChange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 96.dp)
                                .testTag("sportmonks_input"),
                            label = { Text("Sportmonks JSON / Table (Primary)") },
                            placeholder = { Text("Paste Sportmonks fixtures, xG stats, odds for reconciliation...") },
                            maxLines = 6,
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = TelemetryCyan,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline
                            )
                        )

                        OutlinedTextField(
                            value = secondaryAiNotes,
                            onValueChange = onSecondaryAiChange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 84.dp)
                                .testTag("secondary_ai_input"),
                            label = { Text("Other AI Notes — Gemini / ChatGPT (Unverified)") },
                            placeholder = { Text("Tagged as UNVERIFIED SECONDARY SIGNAL and cross-checked...") },
                            maxLines = 5,
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ChampionshipGold,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline
                            )
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onRunAudit,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 50.dp)
                                    .testTag("run_audit_button"),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, TelemetryCyan.copy(alpha = 0.6f))
                            ) {
                                Icon(
                                    Icons.Filled.FactCheck,
                                    contentDescription = null,
                                    tint = TelemetryCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Audit Fields", color = TelemetryCyan)
                            }

                            Button(
                                onClick = onReconcileWithAi,
                                enabled = reconcileState !is AsyncUiState.Loading,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 50.dp)
                                    .testTag("reconcile_ai_button"),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmeraldPrimary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                if (reconcileState is AsyncUiState.Loading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                } else {
                                    Icon(
                                        Icons.Filled.AutoAwesome,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Reconcile AI", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            // Deterministic Audit Verdict
            if (auditResult != null) {
                item {
                    val readinessColor = when {
                        auditResult.readinessPercent >= 85 && auditResult.conflicts.isEmpty() -> EmeraldPrimary
                        auditResult.readinessPercent >= 50 -> ChampionshipGold
                        else -> AlertCoral
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, readinessColor.copy(alpha = 0.45f))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = auditResult.recommendedVerdict,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = readinessColor,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${auditResult.readinessPercent}%",
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontFamily = MaterialTheme.typography.labelMedium.fontFamily
                                    ),
                                    color = readinessColor,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            LinearProgressIndicator(
                                progress = { auditResult.readinessPercent / 100f },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp)),
                                color = readinessColor,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            )
                            Text(
                                text = "Readiness score reflects presence of Fixture ID, Kickoff, League, Standings, H2H, Injuries/Lineups, xG/Goals, and Market Odds.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                items(items = auditResult.findings) { finding ->
                    FindingRowCard(finding = finding)
                }
            }

            // Streaming / Final AI Reconciliation Output
            when (reconcileState) {
                is AsyncUiState.Error -> item { ErrorBanner(message = reconcileState.message) }
                is AsyncUiState.Streaming -> item {
                    ReportCard(title = "Reconciling with Pius Tz AI...", body = reconcileState.partialText)
                }
                is AsyncUiState.Success -> item {
                    ReportCard(title = "Reconciled Analysis & Market-Locked Legs", body = reconcileState.data)
                }
                else -> Unit
            }
        }
    }
}

@Composable
private fun FindingRowCard(finding: AuditFinding) {
    val (color, bg, icon) = when (finding.severity) {
        FindingSeverity.OK -> Triple(EmeraldPrimary, EmeraldContainer, Icons.Filled.CheckCircle)
        FindingSeverity.MISSING -> Triple(ChampionshipGold, GoldContainer, Icons.Filled.Warning)
        FindingSeverity.CONFLICT -> Triple(AlertCoral, CoralContainer, Icons.Filled.Warning)
        FindingSeverity.BLOCKED_MARKET -> Triple(AlertCoral, CoralContainer, Icons.Filled.GppBad)
        FindingSeverity.UNVERIFIED_SIGNAL -> Triple(TelemetryCyan, CyanContainer, Icons.Filled.FactCheck)
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = bg.copy(alpha = 0.55f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = finding.severity.name,
                tint = color,
                modifier = Modifier
                    .padding(top = 1.dp)
                    .size(18.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = finding.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = color,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = finding.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun ReportCard(title: String, body: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = EmeraldPrimary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
