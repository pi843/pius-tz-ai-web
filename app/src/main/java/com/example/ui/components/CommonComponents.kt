package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.MatchStatus
import com.example.data.model.PredictionLeg
import com.example.data.util.EatTime
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.ChampionshipGold
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.TelemetryCyan

@Composable
fun StatusPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null
) {
    Surface(
        modifier = modifier,
        color = containerColor,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, contentColor.copy(alpha = 0.30f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (leadingIcon != null) {
                leadingIcon()
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Directional animated pulse arrow indicating an in-play fixture.
 * Intentionally contains NO text label.
 */
@Composable
fun InPlayArrowIndicator(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "in_play_arrow")
    val shiftX by transition.animateFloat(
        initialValue = -2f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 750, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "arrow_shift"
    )
    val pulseAlpha by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 750, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "arrow_alpha"
    )

    Surface(
        modifier = modifier,
        color = EmeraldContainer,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.55f))
    ) {
        Box(
            modifier = Modifier
                .padding(horizontal = 7.dp, vertical = 4.dp)
                .alpha(pulseAlpha),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = "In-play match indicator",
                tint = EmeraldPrimary,
                modifier = Modifier
                    .size(14.dp)
                    .offset(x = shiftX.dp)
            )
        }
    }
}

@Composable
fun MarketLockStrip(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = "Strict Market Lock",
                    tint = EmeraldPrimary,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "STRICT MARKET LOCK ACTIVE",
                    style = MaterialTheme.typography.labelMedium,
                    color = EmeraldPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusPill("1X2", EmeraldContainer, EmeraldPrimary)
                StatusPill("1X / 2X", CyanContainer, TelemetryCyan)
                StatusPill("Over 0.5 / 1.5", GoldContainer, ChampionshipGold)
            }
            Text(
                text = "Blocked: BTTS, Correct Score, Asian Handicap, Corners, Cards, Props, Unders.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun OddsVerificationBanner(
    tagText: String,
    modifier: Modifier = Modifier
) {
    val isEstimated = tagText.contains("ESTIMATED", ignoreCase = true) ||
        tagText.contains("VERIFY", ignoreCase = true)
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = if (isEstimated) GoldContainer else EmeraldContainer,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            1.dp,
            (if (isEstimated) ChampionshipGold else EmeraldPrimary).copy(alpha = 0.35f)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (isEstimated) Icons.Filled.Warning else Icons.Filled.Verified,
                contentDescription = if (isEstimated) "Estimated odds warning" else "Verified odds",
                tint = if (isEstimated) ChampionshipGold else EmeraldPrimary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = tagText,
                style = MaterialTheme.typography.labelMedium,
                color = if (isEstimated) ChampionshipGold else EmeraldPrimary,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun PredictionLegCard(
    leg: PredictionLeg,
    index: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isBusted = leg.matchStatus == MatchStatus.SETTLED_LOST
    val isWon = leg.matchStatus == MatchStatus.SETTLED_WON
    val isInPlay = leg.matchStatus == MatchStatus.IN_PLAY

    val accent = when {
        isBusted -> AlertCoral
        isWon -> EmeraldPrimary
        leg.isSkipped -> ChampionshipGold
        isInPlay -> EmeraldPrimary
        leg.inConfidenceBand -> ChampionshipGold
        else -> EmeraldPrimary
    }
    val containerTint = when {
        isBusted -> CoralContainer.copy(alpha = 0.78f)
        leg.isSkipped -> GoldContainer.copy(alpha = 0.25f)
        else -> MaterialTheme.colorScheme.surfaceContainer
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        color = containerTint,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = if (isBusted) 1.6.dp else 1.dp,
            color = accent.copy(alpha = if (isBusted || leg.isSkipped || isInPlay) 0.55f else 0.22f)
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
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
                            .background(accent.copy(alpha = 0.16f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = index.toString(),
                            style = MaterialTheme.typography.labelMedium,
                            color = accent,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = leg.match,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (isInPlay) {
                                InPlayArrowIndicator()
                            }
                        }
                        Text(
                            text = leg.league,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = leg.estOdds,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = MaterialTheme.typography.labelMedium.fontFamily
                        ),
                        color = accent,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (leg.finalScore.isNotBlank()) "FT ${leg.finalScore}" else leg.estProbability,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isBusted) AlertCoral else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (leg.finalScore.isNotBlank()) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusPill(
                    text = leg.market,
                    containerColor = if (isBusted) CoralContainer else EmeraldContainer,
                    contentColor = if (isBusted) AlertCoral else EmeraldPrimary,
                    leadingIcon = {
                        Icon(
                            imageVector = when {
                                isBusted -> Icons.Filled.Cancel
                                isWon -> Icons.Filled.CheckCircle
                                leg.isSkipped -> Icons.Filled.Warning
                                else -> Icons.Filled.SportsSoccer
                            },
                            contentDescription = null,
                            tint = if (isBusted) AlertCoral else EmeraldPrimary,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                )
                StatusPill(
                    text = leg.apiSource,
                    containerColor = CyanContainer,
                    contentColor = TelemetryCyan
                )
                when (leg.matchStatus) {
                    MatchStatus.PENDING -> {
                        if (leg.kickoffWindow.isNotBlank() && !leg.kickoffWindow.contains("MISSING")) {
                            StatusPill(
                                text = EatTime.formatCountdownOrKickoffEat(leg.kickoffWindow),
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                leadingIcon = {
                                    Icon(Icons.Filled.Schedule, contentDescription = null, tint = TelemetryCyan, modifier = Modifier.size(11.dp))
                                }
                            )
                        }
                    }
                    MatchStatus.SETTLED_WON -> StatusPill("WON", EmeraldContainer, EmeraldPrimary)
                    MatchStatus.SETTLED_LOST -> StatusPill("BUSTED • ILICHANA", CoralContainer, AlertCoral)
                    MatchStatus.IN_PLAY -> Unit // Arrow icon next to match title only — no text label.
                }
            }

            if (leg.postMortemNote.isNotBlank() && isBusted) {
                Text(
                    text = "Post-mortem: ${leg.postMortemNote}",
                    style = MaterialTheme.typography.bodySmall,
                    color = AlertCoral,
                    fontWeight = FontWeight.Medium
                )
            } else {
                Text(
                    text = leg.rationale,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun ErrorBanner(
    message: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = CoralContainer,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, AlertCoral.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = "Error",
                tint = AlertCoral,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun ResearchDisclaimerRow(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = Icons.Outlined.Info,
            contentDescription = "Probability disclaimer",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(top = 1.dp)
                .size(14.dp)
        )
        Text(
            text = "Probabilities are model-estimated research figures (never 100% certainty). Always confirm live odds, lineups, and kickoff times against official bookmakers.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
