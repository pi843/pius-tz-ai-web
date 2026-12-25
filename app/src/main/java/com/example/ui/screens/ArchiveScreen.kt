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
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.HistoryEdu
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.MatchStatus
import com.example.data.model.PredictionSlip
import com.example.data.model.SlipHorizon
import com.example.data.model.SlipOutcome
import com.example.data.util.SlipFormatter
import com.example.ui.components.InPlayArrowIndicator
import com.example.ui.components.OddsVerificationBanner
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

private enum class ArchiveViewMode { SAVED_SLIPS, RESULTS_ARCHIVE }

@Composable
fun ArchiveScreen(
    savedSlips: List<PredictionSlip>,
    sharedSlips: List<PredictionSlip>,
    isSignedIn: Boolean = false,
    isSigningIn: Boolean = false,
    userEmail: String,
    isAdmin: Boolean,
    filterHorizon: SlipHorizon?,
    onFilterChange: (SlipHorizon?) -> Unit,
    onDeleteSlip: (String) -> Unit,
    onSignInClick: () -> Unit = {},
    onSignOut: () -> Unit,
    onCopiedFeedback: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    var mode by remember { mutableStateOf(ArchiveViewMode.SAVED_SLIPS) }

    val filteredSaved = if (filterHorizon == null) savedSlips else savedSlips.filter { it.horizon == filterHorizon }
    val settledResults = (sharedSlips + savedSlips)
        .distinctBy { it.id }
        .filter { slip ->
            slip.outcome != SlipOutcome.PENDING ||
                slip.legs.any { it.matchStatus == MatchStatus.SETTLED_LOST || it.matchStatus == MatchStatus.SETTLED_WON }
        }
        .let { list ->
            if (filterHorizon == null) list else list.filter { it.horizon == filterHorizon }
        }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "Archive & Results",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = if (isSignedIn) userEmail.ifBlank { "Signed in" } else "Guest mode • Local saves",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (isSignedIn && isAdmin) {
                                StatusPill("ADMIN", EmeraldContainer, EmeraldPrimary)
                            }
                        }
                    }
                    if (isSignedIn) {
                        OutlinedButton(
                            onClick = onSignOut,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("sign_out_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Logout,
                                contentDescription = "Sign out",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Exit")
                        }
                    }
                }
            }

            if (!isSignedIn) {
                item {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("archive_inline_signin_card"),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = "Sync across devices (Optional)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Keep browsing public slips & results signed out, or sign in with Google to sync saved slips and chats.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            androidx.compose.material3.Button(
                                onClick = onSignInClick,
                                enabled = !isSigningIn,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("archive_google_sign_in_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                    containerColor = EmeraldPrimary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                if (isSigningIn) {
                                    androidx.compose.material3.CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                } else {
                                    Text("Sign in", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            // Mode toggle: Saved Slips vs Results Archive
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = mode == ArchiveViewMode.SAVED_SLIPS,
                        onClick = { mode = ArchiveViewMode.SAVED_SLIPS },
                        label = { Text("Saved Slips (${savedSlips.size})") },
                        leadingIcon = {
                            Icon(Icons.Filled.Bookmarks, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("archive_mode_saved"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = EmeraldContainer,
                            selectedLabelColor = EmeraldPrimary
                        )
                    )
                    FilterChip(
                        selected = mode == ArchiveViewMode.RESULTS_ARCHIVE,
                        onClick = { mode = ArchiveViewMode.RESULTS_ARCHIVE },
                        label = { Text("Results Archive (${settledResults.size})") },
                        leadingIcon = {
                            Icon(Icons.Filled.HistoryEdu, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("archive_mode_results"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CoralContainer,
                            selectedLabelColor = AlertCoral
                        )
                    )
                }
            }

            // Horizon Filter Chips
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = filterHorizon == null,
                        onClick = { onFilterChange(null) },
                        label = { Text("All") },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("archive_filter_all"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = EmeraldContainer,
                            selectedLabelColor = EmeraldPrimary
                        )
                    )
                    SlipHorizon.entries.forEach { horizon ->
                        FilterChip(
                            selected = filterHorizon == horizon,
                            onClick = { onFilterChange(horizon) },
                            label = {
                                Text(
                                    when (horizon) {
                                        SlipHorizon.DAILY_24H -> "24 Hours"
                                        SlipHorizon.TWO_DAYS_48H -> "2 Days"
                                        SlipHorizon.WEEKLY_7D -> "Weekly"
                                    }
                                )
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("archive_filter_${horizon.id}"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = EmeraldContainer,
                                selectedLabelColor = EmeraldPrimary
                            )
                        )
                    }
                }
            }

            if (mode == ArchiveViewMode.SAVED_SLIPS) {
                if (filteredSaved.isEmpty()) {
                    item {
                        EmptyArchiveCard(
                            title = "No saved slips yet",
                            body = "Generate slips on the Slips tab and tap Save to persist them to Firestore & your local archive."
                        )
                    }
                } else {
                    items(items = filteredSaved, key = { it.id }) { slip ->
                        SavedSlipCard(
                            slip = slip,
                            isResultsMode = false,
                            onCopy = {
                                clipboard.setText(AnnotatedString(SlipFormatter.formatSingleSlip(slip)))
                                onCopiedFeedback("Copied ${slip.horizon.title}.")
                            },
                            onDelete = { onDeleteSlip(slip.id) }
                        )
                    }
                }
            } else {
                if (settledResults.isEmpty()) {
                    item {
                        EmptyArchiveCard(
                            title = "No settled results logged yet",
                            body = "When matches settle Won or Lost (imechanika), slips appear here with the exact busted leg (mechi iliyochana), final score, and post-mortem note highlighted."
                        )
                    }
                } else {
                    items(items = settledResults, key = { "res_${it.id}" }) { slip ->
                        SavedSlipCard(
                            slip = slip,
                            isResultsMode = true,
                            onCopy = {
                                clipboard.setText(AnnotatedString(SlipFormatter.formatSingleSlip(slip)))
                                onCopiedFeedback("Copied ${slip.horizon.title} result.")
                            },
                            onDelete = null
                        )
                    }
                }
            }

            // Guardrail Reference Cards
            item {
                Spacer(modifier = Modifier.heightIn(min = 4.dp))
                GuardrailCard(
                    title = "Strict Market Lock Rules",
                    icon = Icons.Filled.Lock,
                    accent = EmeraldPrimary,
                    lines = listOf(
                        "1X2 (Straight Win): Popular, high-strength favorites with dominant matchup control.",
                        "1X / 2X (Double Chance): Strong defensive records, low goal concession, frequent draws.",
                        "Over 0.5 & Over 1.5 (Goals): Well-known teams/leagues with proven attacking output & tempo.",
                        "Blocked ALWAYS: BTTS/GG, Correct Score, Asian Handicaps, Corners, Cards, Player Props, Unders."
                    )
                )
            }

            item {
                GuardrailCard(
                    title = "Probability & Calibration Band",
                    icon = Icons.Filled.VerifiedUser,
                    accent = ChampionshipGold,
                    lines = listOf(
                        "85%–99.9% confidence label is allowed ONLY when supplied API-Football or Sportmonks data genuinely supports it.",
                        "If math, odds, or API sources conflict — or fields are missing — output SKIP / DATA NEEDED.",
                        "Unverified external odds are always tagged [ESTIMATED ODDS — VERIFY ON BOOKMAKER]."
                    )
                )
            }

            item {
                GuardrailCard(
                    title = "Zero-Secret & Role Hygiene",
                    icon = Icons.Filled.Security,
                    accent = TelemetryCyan,
                    lines = listOf(
                        "Pasted notes from Gemini, ChatGPT, or other AIs are treated strictly as UNVERIFIED SECONDARY SIGNALS.",
                        "Admin updates execute only via natural-language commands (no raw CRUD forms or key-override panels).",
                        "Every admin command is validated and recorded in an immutable Firestore audit trail."
                    )
                )
            }
        }
    }
}

@Composable
private fun EmptyArchiveCard(title: String, body: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                Icons.Filled.Bookmarks,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(32.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SavedSlipCard(
    slip: PredictionSlip,
    isResultsMode: Boolean,
    onCopy: () -> Unit,
    onDelete: (() -> Unit)?
) {
    val dateLabel = EatTime.formatDateTimeEat(slip.createdAtMillis)

    val isLost = slip.outcome == SlipOutcome.LOST || slip.bustedLegsCount > 0
    val isWon = slip.outcome == SlipOutcome.WON && !isLost
    val cardBorderColor = when {
        isLost -> AlertCoral.copy(alpha = 0.65f)
        isWon -> EmeraldPrimary.copy(alpha = 0.55f)
        else -> MaterialTheme.colorScheme.outline
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = if (isLost && isResultsMode) CoralContainer.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(if (isLost) 1.5.dp else 1.dp, cardBorderColor)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = slip.horizon.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        when {
                            isLost -> StatusPill(
                                text = "LOST • IMECHANIKA",
                                containerColor = CoralContainer,
                                contentColor = AlertCoral,
                                leadingIcon = {
                                    Icon(Icons.Filled.Cancel, contentDescription = null, tint = AlertCoral, modifier = Modifier.size(12.dp))
                                }
                            )
                            isWon -> StatusPill(
                                text = "WON",
                                containerColor = EmeraldContainer,
                                contentColor = EmeraldPrimary,
                                leadingIcon = {
                                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(12.dp))
                                }
                            )
                            else -> StatusPill(
                                text = "PENDING",
                                containerColor = CyanContainer,
                                contentColor = TelemetryCyan
                            )
                        }
                        Text(
                            text = "$dateLabel • Est. ${slip.estimatedTotalOdds}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row {
                    IconButton(
                        onClick = onCopy,
                        modifier = Modifier.testTag("copy_saved_slip_${slip.id}")
                    ) {
                        Icon(
                            Icons.Filled.ContentCopy,
                            contentDescription = "Copy slip",
                            tint = TelemetryCyan,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    if (onDelete != null) {
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.testTag("delete_saved_slip_${slip.id}")
                        ) {
                            Icon(
                                Icons.Filled.DeleteOutline,
                                contentDescription = "Delete slip",
                                tint = AlertCoral,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            OddsVerificationBanner(tagText = slip.oddsStatusTag)

            slip.legs.forEach { leg ->
                val legBusted = leg.matchStatus == MatchStatus.SETTLED_LOST
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = if (legBusted) CoralContainer.copy(alpha = 0.72f) else MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(12.dp),
                    border = if (legBusted) BorderStroke(1.dp, AlertCoral.copy(alpha = 0.7f)) else null
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = leg.match,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (legBusted) AlertCoral else MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (leg.matchStatus == MatchStatus.IN_PLAY) {
                                    InPlayArrowIndicator()
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (leg.finalScore.isNotBlank()) "FT ${leg.finalScore}" else leg.estOdds,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (legBusted) AlertCoral else EmeraldPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StatusPill(
                                text = leg.market,
                                containerColor = if (legBusted) CoralContainer else EmeraldContainer,
                                contentColor = if (legBusted) AlertCoral else EmeraldPrimary
                            )
                            if (legBusted) {
                                StatusPill(
                                    text = "MECHI ILIYOCHANA",
                                    containerColor = AlertCoral.copy(alpha = 0.22f),
                                    contentColor = AlertCoral
                                )
                            } else if (leg.matchStatus == MatchStatus.SETTLED_WON) {
                                StatusPill("WON", EmeraldContainer, EmeraldPrimary)
                            }
                        }
                        if (leg.postMortemNote.isNotBlank()) {
                            Text(
                                text = "Post-mortem: ${leg.postMortemNote}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (legBusted) AlertCoral else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
            }
        }
    }
}

@Composable
private fun GuardrailCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: androidx.compose.ui.graphics.Color,
    lines: List<String>
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.30f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = accent,
                    fontWeight = FontWeight.Bold
                )
            }
            lines.forEach { line ->
                Text(
                    text = "• $line",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
