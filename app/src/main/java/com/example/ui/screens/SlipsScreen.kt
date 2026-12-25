package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.AsyncUiState
import com.example.data.model.CandidatePoolSummary
import com.example.data.model.PredictionLeg
import com.example.data.model.PredictionSlip
import com.example.data.model.SlipHorizon
import com.example.data.model.SyncRunStatus
import com.example.data.util.EatTime
import com.example.data.util.SlipFormatter
import com.example.ui.components.CandidatePoolSummaryCard
import com.example.ui.components.ErrorBanner
import com.example.ui.components.MarketLockStrip
import com.example.ui.components.OddsVerificationBanner
import com.example.ui.components.PredictionLegCard
import com.example.ui.components.ResearchDisclaimerRow
import com.example.ui.components.StatusPill
import com.example.ui.theme.ChampionshipGold
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.PitchVoid
import com.example.ui.theme.TelemetryCyan

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SlipsScreen(
    selectedHorizon: SlipHorizon,
    focusNote: String,
    strictApiOnly: Boolean,
    hasPrimaryApiData: Boolean,
    slipsState: AsyncUiState<List<PredictionSlip>>,
    candidatePool: CandidatePoolSummary? = null,
    sharedSlips: List<PredictionSlip> = emptyList(),
    syncStatus: SyncRunStatus = SyncRunStatus(),
    selectedLegForDetail: PredictionLeg?,
    onSelectHorizon: (SlipHorizon) -> Unit,
    onFocusNoteChange: (String) -> Unit,
    onStrictApiToggle: (Boolean) -> Unit,
    onGenerateClick: () -> Unit,
    onSaveSlip: (PredictionSlip) -> Unit,
    onOpenVerifyTab: () -> Unit,
    onLegClick: (PredictionLeg?) -> Unit,
    onCopiedFeedback: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    val previewHero = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_pitch_hero_1798157394111)
    } else null

    val slipsList = (slipsState as? AsyncUiState.Success)?.data.orEmpty()
    val activeSlip = slipsList.firstOrNull { it.horizon == selectedHorizon } ?: slipsList.firstOrNull()
    val activeSharedSlip = sharedSlips.firstOrNull { it.horizon == selectedHorizon }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Hero Banner
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(22.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    AsyncImage(
                        model = R.drawable.img_pitch_hero_1798157394111,
                        contentDescription = "Night stadium football pitch",
                        placeholder = previewHero,
                        error = previewHero,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        PitchVoid.copy(alpha = 0.94f),
                                        PitchVoid.copy(alpha = 0.72f),
                                        Color.Transparent
                                    )
                                )
                            )
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, PitchVoid.copy(alpha = 0.75f))
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusPill(
                                text = "PIUS TZ AI",
                                containerColor = EmeraldContainer.copy(alpha = 0.9f),
                                contentColor = EmeraldPrimary,
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.SportsSoccer,
                                        contentDescription = null,
                                        tint = EmeraldPrimary,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            )
                            StatusPill(
                                text = "EN • SW",
                                containerColor = GoldContainer.copy(alpha = 0.9f),
                                contentColor = ChampionshipGold
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Football Match\nResearch & Slips",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Strict market lock • API-Football & Sportmonks grounding",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Daily Automation & Ingestion Status Strip (EAT / UTC+3)
            item {
                val lastRunText = syncStatus.lastSyncAtMillis?.let {
                    EatTime.formatDateTimeEat(it)
                } ?: "Read-only standby"
                val statusAccent = when (syncStatus.status) {
                    "SUCCESS" -> EmeraldPrimary
                    "RUNNING" -> TelemetryCyan
                    "MISSING_FEED_KEYS", "READ_ONLY", "STANDBY" -> ChampionshipGold
                    "ERROR" -> com.example.ui.theme.AlertCoral
                    else -> TelemetryCyan
                }
                val statusBg = when (syncStatus.status) {
                    "SUCCESS" -> EmeraldContainer
                    "RUNNING" -> CyanContainer
                    "MISSING_FEED_KEYS", "READ_ONLY", "STANDBY" -> GoldContainer
                    "ERROR" -> com.example.ui.theme.CoralContainer
                    else -> CyanContainer
                }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("daily_sync_status_card"),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, statusAccent.copy(alpha = 0.35f))
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Daily Auto-Sync • ${syncStatus.scheduleLabel}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Last: $lastRunText • ${syncStatus.matchesProcessed} processed • ${syncStatus.skippedCount} skipped",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            StatusPill(
                                text = syncStatus.status,
                                containerColor = statusBg,
                                contentColor = statusAccent
                            )
                        }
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

            // Three Core Prediction Options
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "3 Core Prediction Options",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        StatusPill(
                            text = if (hasPrimaryApiData) "API LOADED" else "NO API YET",
                            containerColor = if (hasPrimaryApiData) EmeraldContainer else CyanContainer,
                            contentColor = if (hasPrimaryApiData) EmeraldPrimary else TelemetryCyan
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SlipHorizon.entries.forEach { horizon ->
                            HorizonSelectorCard(
                                horizon = horizon,
                                selected = selectedHorizon == horizon,
                                onClick = { onSelectHorizon(horizon) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("horizon_card_${horizon.id}")
                            )
                        }
                    }
                    Text(
                        text = "Active window: ${EatTime.horizonWindowRangeEat(selectedHorizon)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TelemetryCyan
                    )
                }
            }

            // Strict Market Lock Strip
            item {
                MarketLockStrip()
            }

            // Controls Card (Focus + Strict API Mode + Generate CTA)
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
                        OutlinedTextField(
                            value = focusNote,
                            onValueChange = onFocusNoteChange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("focus_leagues_input"),
                            label = { Text("Focus leagues, clubs, or hidden gems (optional)") },
                            placeholder = {
                                Text("e.g. EPL, NBC Premier League TZ, J-League, Eredivisie...")
                            },
                            singleLine = false,
                            maxLines = 3,
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = EmeraldPrimary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                                cursorColor = EmeraldPrimary
                            )
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Strict API Verification Gate",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Forces SKIP / DATA NEEDED without API-Football or Sportmonks payloads.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = strictApiOnly,
                                onCheckedChange = onStrictApiToggle,
                                modifier = Modifier.testTag("strict_api_switch"),
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                    checkedTrackColor = EmeraldPrimary
                                )
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onGenerateClick,
                                enabled = slipsState !is AsyncUiState.Loading,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 50.dp)
                                    .testTag("generate_slips_button"),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmeraldPrimary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                if (slipsState is AsyncUiState.Loading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Scoring 100 Matches...")
                                } else {
                                    Icon(
                                        Icons.Filled.AutoAwesome,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Run 100-Match Funnel", fontWeight = FontWeight.Bold)
                                }
                            }

                            OutlinedButton(
                                onClick = onOpenVerifyTab,
                                modifier = Modifier
                                    .heightIn(min = 50.dp)
                                    .testTag("open_verify_button"),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, TelemetryCyan.copy(alpha = 0.55f))
                            ) {
                                Icon(
                                    Icons.Filled.FactCheck,
                                    contentDescription = "Paste API payloads",
                                    tint = TelemetryCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("API", color = TelemetryCyan)
                            }
                        }
                    }
                }
            }

            // 100-Match Candidate Funnel Summary (shown BEFORE the final 3 slips)
            if (candidatePool != null) {
                item {
                    CandidatePoolSummaryCard(
                        pool = candidatePool,
                        modifier = Modifier.testTag("candidate_pool_summary_card")
                    )
                }
            }

            // State Output
            when (slipsState) {
                is AsyncUiState.Error -> {
                    item {
                        ErrorBanner(message = slipsState.message)
                    }
                }
                is AsyncUiState.Idle -> {
                    if (activeSharedSlip != null && activeSharedSlip.legs.isNotEmpty()) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OddsVerificationBanner(tagText = activeSharedSlip.oddsStatusTag)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = activeSharedSlip.horizon.title,
                                                style = MaterialTheme.typography.titleLarge,
                                                color = MaterialTheme.colorScheme.onBackground
                                            )
                                            StatusPill(
                                                text = "SHARED",
                                                containerColor = CyanContainer,
                                                contentColor = TelemetryCyan
                                            )
                                        }
                                        Text(
                                            text = "Target ${activeSharedSlip.targetOdds}  •  Est. Total: ${activeSharedSlip.estimatedTotalOdds}  •  ${activeSharedSlip.legs.size} legs",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = EmeraldPrimary
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { onSaveSlip(activeSharedSlip) },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("save_shared_slip_button"),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(
                                            Icons.Outlined.BookmarkBorder,
                                            contentDescription = "Save shared slip",
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Save")
                                    }
                                }
                            }
                        }
                        itemsIndexed(
                            items = activeSharedSlip.legs,
                            key = { idx, leg -> "shared_${activeSharedSlip.id}_${idx}_${leg.match}" }
                        ) { index, leg ->
                            PredictionLegCard(
                                leg = leg,
                                index = index + 1,
                                onClick = { onLegClick(leg) },
                                modifier = Modifier.testTag("shared_leg_card_$index")
                            )
                        }
                    } else {
                        item {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = RoundedCornerShape(18.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(22.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.Schedule,
                                        contentDescription = null,
                                        tint = EmeraldPrimary,
                                        modifier = Modifier.size(34.dp)
                                    )
                                    Text(
                                        text = "Ready to Structure 3 Core Slips",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Paste verified API-Football or Sportmonks payloads in Verify for grounded analysis, or tap Generate 3 Slips above. Missing live odds are always tagged [ESTIMATED ODDS — VERIFY ON BOOKMAKER].",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
                is AsyncUiState.Loading -> {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(18.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(color = EmeraldPrimary)
                                Text(
                                    text = "Checking strict market lock & calibration guardrails...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                is AsyncUiState.Streaming -> Unit
                is AsyncUiState.Success -> {
                    if (activeSlip != null) {
                        item {
                            AnimatedVisibility(
                                visible = true,
                                enter = fadeIn() + expandVertically()
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OddsVerificationBanner(tagText = activeSlip.oddsStatusTag)

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = activeSlip.horizon.title,
                                                style = MaterialTheme.typography.titleLarge,
                                                color = MaterialTheme.colorScheme.onBackground
                                            )
                                            Text(
                                                text = "Target ${activeSlip.targetOdds}  •  Est. Total: ${activeSlip.estimatedTotalOdds}  •  ${activeSlip.legs.size} legs",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = EmeraldPrimary
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            TextButton(
                                                onClick = {
                                                    clipboard.setText(
                                                        AnnotatedString(
                                                            SlipFormatter.formatAllSlips(slipsList)
                                                        )
                                                    )
                                                    onCopiedFeedback("Copied all 3 slips to clipboard.")
                                                },
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("copy_all_slips_button")
                                            ) {
                                                Icon(
                                                    Icons.Filled.ContentCopy,
                                                    contentDescription = "Copy all slips",
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("All")
                                            }
                                            OutlinedButton(
                                                onClick = { onSaveSlip(activeSlip) },
                                                enabled = !activeSlip.isSaved,
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("save_active_slip_button"),
                                                shape = RoundedCornerShape(12.dp)
                                            ) {
                                                Icon(
                                                    if (activeSlip.isSaved) Icons.Filled.BookmarkAdded
                                                    else Icons.Outlined.BookmarkBorder,
                                                    contentDescription = "Save slip",
                                                    modifier = Modifier.size(16.dp),
                                                    tint = if (activeSlip.isSaved) EmeraldPrimary else MaterialTheme.colorScheme.onSurface
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(if (activeSlip.isSaved) "Saved" else "Save")
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        itemsIndexed(
                            items = activeSlip.legs,
                            key = { idx, leg -> "${activeSlip.id}_${idx}_${leg.match}" }
                        ) { index, leg ->
                            PredictionLegCard(
                                leg = leg,
                                index = index + 1,
                                onClick = { onLegClick(leg) },
                                modifier = Modifier.testTag("leg_card_$index")
                            )
                        }

                        item {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "API Notes & Calibration",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TelemetryCyan,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = activeSlip.apiNotes,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                ResearchDisclaimerRow()
            }
        }
    }

    if (selectedLegForDetail != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { onLegClick(null) },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ) {
            LegDetailSheetContent(
                leg = selectedLegForDetail,
                onCopyRow = {
                    clipboard.setText(AnnotatedString(selectedLegForDetail.toPipeRow()))
                    onCopiedFeedback("Copied leg row.")
                },
                onClose = { onLegClick(null) }
            )
        }
    }
}

@Composable
private fun HorizonSelectorCard(
    horizon: SlipHorizon,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val icon = when (horizon) {
        SlipHorizon.DAILY_24H -> Icons.Outlined.Today
        SlipHorizon.TWO_DAYS_48H -> Icons.Outlined.DateRange
        SlipHorizon.WEEKLY_7D -> Icons.Outlined.CalendarMonth
    }
    val shortTitle = when (horizon) {
        SlipHorizon.DAILY_24H -> "24 Hours"
        SlipHorizon.TWO_DAYS_48H -> "2 Days"
        SlipHorizon.WEEKLY_7D -> "Weekly"
    }
    val subTag = when (horizon) {
        SlipHorizon.DAILY_24H -> "4+ legs"
        SlipHorizon.TWO_DAYS_48H -> "48h slate"
        SlipHorizon.WEEKLY_7D -> "7d slate"
    }
    val borderColor = if (selected) EmeraldPrimary else MaterialTheme.colorScheme.outline
    val bgColor = if (selected) EmeraldContainer else MaterialTheme.colorScheme.surfaceContainer

    Surface(
        modifier = modifier
            .heightIn(min = 96.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        color = bgColor,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = horizon.title,
                tint = if (selected) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = shortTitle,
                style = MaterialTheme.typography.titleSmall,
                color = if (selected) EmeraldPrimary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = horizon.targetOddsLabel,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = MaterialTheme.typography.labelMedium.fontFamily
                ),
                color = if (selected) ChampionshipGold else MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = subTag,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun LegDetailSheetContent(
    leg: PredictionLeg,
    onCopyRow: () -> Unit,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = leg.match,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = leg.league,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        DetailKV("Allowed Market", leg.market)
        DetailKV("Est. Odds", leg.estOdds)
        DetailKV("Model-Est. Probability", leg.estProbability)
        DetailKV("API Source", leg.apiSource)
        DetailKV("Kickoff Window (EAT)", EatTime.formatCountdownOrKickoffEat(leg.kickoffWindow))
        DetailKV("Verification", leg.status)
        if (leg.finalScore.isNotBlank()) {
            DetailKV("Final Score", "FT ${leg.finalScore}")
        }
        if (leg.postMortemNote.isNotBlank()) {
            DetailKV("Post-mortem", leg.postMortemNote)
        }
        DetailKV("1-Line Rationale", leg.rationale)

        Surface(
            color = MaterialTheme.colorScheme.background,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Text(
                text = leg.toPipeRow(),
                style = MaterialTheme.typography.labelSmall,
                color = TelemetryCyan,
                modifier = Modifier.padding(10.dp)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onCopyRow,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
            ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Copy Row")
            }
            Button(
                onClick = onClose,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
            ) {
                Text("Done", color = MaterialTheme.colorScheme.onPrimary)
            }
        }
    }
}

@Composable
private fun DetailKV(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.42f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(0.58f)
        )
    }
}
