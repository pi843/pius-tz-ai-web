package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CandidateFilter
import com.example.data.model.CandidateMatch
import com.example.data.model.CandidatePoolSummary
import com.example.data.model.SlipHorizon
import com.example.data.util.EatTime
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.ChampionshipGold
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.TelemetryCyan

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CandidatePoolSummaryCard(
    pool: CandidatePoolSummary,
    modifier: Modifier = Modifier
) {
    var selectedFilter by remember { mutableStateOf(CandidateFilter.TOP_RANKED) }
    var inspectedCandidate by remember { mutableStateOf<CandidateMatch?>(null) }

    val displayedMatches = remember(pool, selectedFilter) {
        val base = when (selectedFilter) {
            CandidateFilter.TOP_RANKED -> pool.candidates.filter { it.passed }.sortedByDescending { it.compositeScore }
            CandidateFilter.PASSED -> pool.candidates.filter { it.passed }
            CandidateFilter.SKIPPED -> pool.candidates.filter { !it.passed && !it.match.startsWith("Candidate Slot #") }
                .ifEmpty { pool.candidates.filter { !it.passed } }
            CandidateFilter.HIDDEN_GEMS -> pool.candidates.filter { it.isHiddenGem && !it.match.startsWith("Candidate Slot #") }
                .ifEmpty { pool.candidates.filter { it.isHiddenGem } }
            CandidateFilter.DAILY_24H -> pool.candidates.filter { it.horizon == SlipHorizon.DAILY_24H }
            CandidateFilter.TWO_DAYS_48H -> pool.candidates.filter { it.horizon == SlipHorizon.TWO_DAYS_48H }
            CandidateFilter.WEEKLY_7D -> pool.candidates.filter { it.horizon == SlipHorizon.WEEKLY_7D }
        }
        base.take(8)
    }

    val passFraction = if (pool.totalEvaluated > 0) {
        (pool.passedCount.toFloat() / pool.totalEvaluated.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, TelemetryCyan.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.FilterAlt,
                        contentDescription = "100-Match Candidate Funnel",
                        tint = TelemetryCyan,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "100-Match Candidate Funnel",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Last-5 form • Attack/Defense • Elo • H2H • Fatigue",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                StatusPill(
                    text = "${pool.totalEvaluated} POOL",
                    containerColor = CyanContainer,
                    contentColor = TelemetryCyan
                )
            }

            // Funnel Metric Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FunnelMetricTile(
                    label = "Passed",
                    value = pool.passedCount.toString(),
                    accent = EmeraldPrimary,
                    bg = EmeraldContainer,
                    modifier = Modifier.weight(1f)
                )
                FunnelMetricTile(
                    label = "Skipped",
                    value = pool.skippedCount.toString(),
                    accent = ChampionshipGold,
                    bg = GoldContainer,
                    modifier = Modifier.weight(1f)
                )
                FunnelMetricTile(
                    label = "Hidden Gems",
                    value = pool.hiddenGemsCount.toString(),
                    accent = TelemetryCyan,
                    bg = CyanContainer,
                    modifier = Modifier.weight(1f)
                )
                FunnelMetricTile(
                    label = "Feed Hit",
                    value = pool.verifiedFeedCount.toString(),
                    accent = MaterialTheme.colorScheme.onSurface,
                    bg = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.weight(1f)
                )
            }

            // Visual funnel bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(GoldContainer)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(passFraction.coerceAtLeast(if (pool.passedCount > 0) 0.04f else 0f))
                        .fillMaxHeight()
                        .background(EmeraldPrimary)
                )
            }

            Text(
                text = pool.sourceSummary,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Filter chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CandidateFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { selectedFilter = filter },
                        label = { Text(filter.label, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("funnel_filter_${filter.name.lowercase()}"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = EmeraldContainer,
                            selectedLabelColor = EmeraldPrimary
                        )
                    )
                }
            }

            if (displayedMatches.isEmpty()) {
                Text(
                    text = "No matches in this funnel filter yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    displayedMatches.forEach { candidate ->
                        CandidateRowCard(
                            candidate = candidate,
                            onClick = { inspectedCandidate = candidate }
                        )
                    }
                }
            }
        }
    }

    val activeDetail = inspectedCandidate
    if (activeDetail != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { inspectedCandidate = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ) {
            CandidateDetailSheet(
                candidate = activeDetail,
                onClose = { inspectedCandidate = null }
            )
        }
    }
}

@Composable
private fun FunnelMetricTile(
    label: String,
    value: String,
    accent: Color,
    bg: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = bg.copy(alpha = 0.72f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.30f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = accent,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CandidateRowCard(
    candidate: CandidateMatch,
    onClick: () -> Unit
) {
    val accent = if (candidate.passed) EmeraldPrimary else ChampionshipGold
    val bg = if (candidate.passed) MaterialTheme.colorScheme.surfaceContainerLow else GoldContainer.copy(alpha = 0.18f)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("funnel_candidate_${candidate.rank}"),
        color = bg,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.25f))
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .background(accent.copy(alpha = 0.18f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = candidate.rank.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = candidate.match,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${candidate.league} • ${candidate.horizon.id}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.width(6.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = if (candidate.winProbabilityPct > 0) "${candidate.winProbabilityPct}%" else "SKIP",
                        style = MaterialTheme.typography.labelLarge,
                        color = accent,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Score ${candidate.compositeScore}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusPill(
                    text = candidate.assignedMarket,
                    containerColor = if (candidate.passed) EmeraldContainer else GoldContainer,
                    contentColor = accent
                )
                if (candidate.isHiddenGem) {
                    StatusPill(
                        text = "GEM",
                        containerColor = CyanContainer,
                        contentColor = TelemetryCyan,
                        leadingIcon = {
                            Icon(Icons.Filled.Diamond, contentDescription = null, tint = TelemetryCyan, modifier = Modifier.size(11.dp))
                        }
                    )
                }
                if (candidate.homeLast5.matches(Regex("[WDLwdl]{3,6}"))) {
                    Last5DotsStrip(form = candidate.homeLast5)
                }
            }

            if (!candidate.passed && candidate.skipReason.isNotBlank()) {
                Text(
                    text = candidate.skipReason,
                    style = MaterialTheme.typography.labelSmall,
                    color = ChampionshipGold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun Last5DotsStrip(form: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        form.uppercase().take(5).forEach { ch ->
            val (bg, fg) = when (ch) {
                'W' -> EmeraldContainer to EmeraldPrimary
                'D' -> CyanContainer to TelemetryCyan
                else -> CoralContainer to AlertCoral
            }
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .background(bg, RoundedCornerShape(4.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = ch.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = fg,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun CandidateDetailSheet(
    candidate: CandidateMatch,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.AutoGraph, contentDescription = null, tint = TelemetryCyan, modifier = Modifier.size(20.dp))
            Text(
                text = "Rank #${candidate.rank} Deep Scoring Profile",
                style = MaterialTheme.typography.titleMedium,
                color = TelemetryCyan,
                fontWeight = FontWeight.Bold
            )
        }
        Text(
            text = candidate.match,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = "${candidate.league} • ${candidate.horizon.title} • ${candidate.apiSource}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        CandidateKV("Assigned Market", candidate.assignedMarket)
        CandidateKV("Model-Est. Probability", if (candidate.winProbabilityPct > 0) "${candidate.winProbabilityPct}% (never 100%)" else "SKIP / DATA NEEDED")
        CandidateKV("Composite Score", "${candidate.compositeScore} / 100")
        CandidateKV("Est. Odds", candidate.estOdds)
        CandidateKV("Last 5 Form (H / A)", "${candidate.homeLast5} / ${candidate.awayLast5}")
        CandidateKV("Goals (For / Against)", "${candidate.goalsScoredLast5} / ${candidate.goalsConcededLast5}")
        CandidateKV("Clean Sheets (Last 5)", candidate.cleanSheetsLast5)
        CandidateKV("Home / Away Split", candidate.splitTrend)
        CandidateKV("Attack / Defense", "${candidate.attackStrength} / ${candidate.defenseStrength}")
        CandidateKV("Elo Differential", candidate.eloDiff?.toString() ?: "MISSING_API_FIELD")
        CandidateKV("H2H Summary", candidate.h2hSummary)
        CandidateKV("Rotation / Injuries", candidate.rotationInjuryNote)
        CandidateKV("Rest & Travel Fatigue", candidate.restTravelNote)
        CandidateKV("Match Stakes", candidate.stakesLabel)
        CandidateKV("Kickoff Window (EAT)", EatTime.formatCountdownOrKickoffEat(candidate.kickoffWindow))

        if (candidate.missingFields.isNotEmpty() || candidate.skipReason.isNotBlank()) {
            Surface(
                color = GoldContainer.copy(alpha = 0.55f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, ChampionshipGold.copy(alpha = 0.4f))
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(Icons.Filled.Warning, contentDescription = null, tint = ChampionshipGold, modifier = Modifier.size(16.dp))
                    Text(
                        text = candidate.skipReason.ifBlank {
                            "MISSING_API_FIELD: ${candidate.missingFields.joinToString(", ")}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        Button(
            onClick = onClose,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
        ) {
            Text("Close", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun CandidateKV(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.45f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(0.55f)
        )
    }
}
