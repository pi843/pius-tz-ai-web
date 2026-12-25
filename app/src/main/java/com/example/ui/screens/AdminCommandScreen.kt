package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AdminAuditEntry
import com.example.data.model.AsyncUiState
import com.example.data.model.SyncRunStatus
import com.example.ui.components.ErrorBanner
import com.example.ui.components.StatusPill
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.ChampionshipGold
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldContainer
import com.example.data.util.EatTime
import com.example.ui.theme.TelemetryCyan

@Composable
fun AdminCommandScreen(
    isAdmin: Boolean,
    commandInput: String,
    commandState: AsyncUiState<String>,
    auditLogs: List<AdminAuditEntry>,
    syncStatus: SyncRunStatus = SyncRunStatus(),
    onCommandInputChange: (String) -> Unit,
    onSubmitCommand: (String?) -> Unit,
    onRunSyncNow: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (!isAdmin) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier.widthIn(max = 460.dp),
                color = CoralContainer.copy(alpha = 0.6f),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, AlertCoral.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        Icons.Filled.Shield,
                        contentDescription = "Restricted",
                        tint = AlertCoral,
                        modifier = Modifier.size(34.dp)
                    )
                    Text(
                        text = "Admin Access Restricted",
                        style = MaterialTheme.typography.titleLarge,
                        color = AlertCoral,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Command execution requires verified role === 'admin'. Contact the system owner if you need access.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
        return
    }

    val exampleCommands = listOf(
        "Run Sync" to "Run sync now for today's 100-match pipeline",
        "Add to 24h" to "Add Arsenal vs Everton Over 1.5 Goals to 24h slip",
        "Set In-Play" to "Mark Arsenal vs Everton as in play",
        "Log Lost Leg" to "Mark Arsenal vs Everton settled Lost 0-0 — late miss broke Over 1.5",
        "Remove Leg" to "Remove Everton from current slips"
    )

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.35f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Filled.AdminPanelSettings,
                                contentDescription = "Admin Command Box",
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = "Admin Command Box",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StatusPill(
                                text = "ROLE: ADMIN",
                                containerColor = EmeraldContainer,
                                contentColor = EmeraldPrimary
                            )
                            StatusPill(
                                text = "NO DIRECT CRUD",
                                containerColor = GoldContainer,
                                contentColor = ChampionshipGold
                            )
                        }
                        Text(
                            text = "Send natural-language instructions only. No manual edit forms, raw database editors, or key-override panels exist. Every instruction is parsed, validated against Strict Market Lock, logged immutably, and executed automatically.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        OutlinedTextField(
                            value = commandInput,
                            onValueChange = onCommandInputChange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 96.dp)
                                .testTag("admin_command_input"),
                            label = { Text("Natural-language command (EN or SW)") },
                            placeholder = {
                                Text("e.g. Add Simba SC vs Azam 1X to 24h slip...")
                            },
                            maxLines = 4,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = EmeraldPrimary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline
                            )
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            exampleCommands.forEach { (label, cmd) ->
                                SuggestionChip(
                                    onClick = { onCommandInputChange(cmd) },
                                    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                    colors = SuggestionChipDefaults.suggestionChipColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                        labelColor = TelemetryCyan
                                    ),
                                    border = BorderStroke(1.dp, TelemetryCyan.copy(alpha = 0.35f))
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { onSubmitCommand(null) },
                                enabled = commandInput.isNotBlank() && commandState !is AsyncUiState.Loading,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 50.dp)
                                    .testTag("admin_command_submit_button"),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmeraldPrimary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                if (commandState is AsyncUiState.Loading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Running...")
                                } else {
                                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Run Command", fontWeight = FontWeight.Bold)
                                }
                            }

                            androidx.compose.material3.OutlinedButton(
                                onClick = onRunSyncNow,
                                enabled = commandState !is AsyncUiState.Loading,
                                modifier = Modifier
                                    .heightIn(min = 50.dp)
                                    .testTag("admin_run_sync_now_button"),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, TelemetryCyan.copy(alpha = 0.6f))
                            ) {
                                Icon(
                                    Icons.Filled.Sync,
                                    contentDescription = "Run Sync Now",
                                    tint = TelemetryCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Run Sync Now", color = TelemetryCyan, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        val lastRunLabel = syncStatus.lastSyncAtMillis?.let {
                            EatTime.formatDateTimeEat(it)
                        } ?: "Read-only standby"
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, TelemetryCyan.copy(alpha = 0.25f))
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Daily Job: ${syncStatus.scheduleLabel} • Status: ${syncStatus.status}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TelemetryCyan,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Last sync: $lastRunLabel • ${syncStatus.matchesProcessed} processed • ${syncStatus.skippedCount} skipped",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (syncStatus.isFallbackReadOnly && syncStatus.summaryNote.isNotBlank()) {
                                    Text(
                                        text = syncStatus.summaryNote,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ChampionshipGold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            when (commandState) {
                is AsyncUiState.Error -> item { ErrorBanner(message = commandState.message) }
                is AsyncUiState.Success -> item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = EmeraldContainer,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(18.dp))
                            Text(
                                text = commandState.data,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
                else -> Unit
            }

            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Filled.History, contentDescription = null, tint = TelemetryCyan, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Immutable Audit Trail (${auditLogs.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            if (auditLogs.isEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Text(
                            text = "No admin commands logged yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(items = auditLogs, key = { it.id }) { entry ->
                    AuditLogRow(entry = entry)
                }
            }
        }
    }
}

@Composable
private fun AuditLogRow(entry: AdminAuditEntry) {
    val approved = entry.status == "EXECUTED"
    val accent = if (approved) EmeraldPrimary else AlertCoral
    val bg = if (approved) EmeraldContainer.copy(alpha = 0.45f) else CoralContainer.copy(alpha = 0.5f)
    val timeText = EatTime.formatDateTimeSecondsEat(entry.createdAtMillis)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = bg,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusPill(
                        text = entry.status,
                        containerColor = if (approved) EmeraldContainer else CoralContainer,
                        contentColor = accent,
                        leadingIcon = {
                            Icon(
                                if (approved) Icons.Filled.CheckCircle else Icons.Filled.Block,
                                contentDescription = entry.status,
                                tint = accent,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    )
                    StatusPill(
                        text = entry.parsedAction,
                        containerColor = CyanContainer,
                        contentColor = TelemetryCyan
                    )
                }
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "\"${entry.commandText}\"",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = entry.reason,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
