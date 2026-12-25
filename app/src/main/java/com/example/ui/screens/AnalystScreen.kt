package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AppLanguage
import com.example.data.model.AsyncUiState
import com.example.data.model.ChatMessage
import com.example.ui.components.ErrorBanner
import com.example.ui.components.StatusPill
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.ChampionshipGold
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.TelemetryCyan

@Composable
fun AnalystScreen(
    messages: List<ChatMessage>,
    input: String,
    appLanguage: AppLanguage,
    chatAiState: AsyncUiState<Unit>,
    onLanguageChange: (AppLanguage) -> Unit,
    onInputChange: (String) -> Unit,
    onSendClick: (String?) -> Unit,
    onClearChat: () -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val streamingText = (chatAiState as? AsyncUiState.Streaming)?.partialText

    LaunchedEffect(messages.size, streamingText?.length) {
        val total = messages.size + if (streamingText != null) 1 else 0
        if (total > 0) {
            listState.animateScrollToItem(total - 1)
        }
    }

    val quickPrompts = listOf(
        "3 Core Slips" to "Present the 3 core prediction options in English (24 Hours ~3.00 min 4 legs, 2 Days ~6.00, Weekly ~10.00) respecting strict market lock and labeling unverified odds as [ESTIMATED ODDS — VERIFY ON BOOKMAKER].",
        "Kiswahili" to "Habari Pius Tz AI! Nipe muhtasari wa sheria za masoko (1X2, 1X/2X, Over 0.5/1.5) na chaguo tatu za mikeka kwa Kiswahili na Kiingereza.",
        "Hidden Gems" to "Explain how to evaluate under-the-radar clubs worldwide using API-Football and Sportmonks before applying Double Chance (1X/2X) or Over 1.5.",
        "Audit Rule" to "What exact fields must I supply from API-Football and Sportmonks before you allow a leg into the 85%–99.9% confidence band?"
    )

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
        ) {
            // Header bar with language switch & clear
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Filled.Translate,
                                contentDescription = "Language",
                                tint = EmeraldPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Pius Tz AI Analyst",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(
                            onClick = onClearChat,
                            enabled = messages.isNotEmpty(),
                            modifier = Modifier.testTag("clear_chat_button")
                        ) {
                            Icon(
                                Icons.Filled.DeleteSweep,
                                contentDescription = "Clear conversation",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = appLanguage == lang,
                                onClick = { onLanguageChange(lang) },
                                label = { Text(lang.label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("lang_chip_${lang.code}"),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = EmeraldContainer,
                                    selectedLabelColor = EmeraldPrimary
                                )
                            )
                        }
                    }

                    // 3 Core Slip Options always immediately accessible on chat entry
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val slipShortcuts = listOf(
                            Triple("24 Hours", "~3.00 • 4+ legs", "Present the 24 Hours (Daily Slip) targeting ~3.00 total odds with 4+ matches using allowed markets only (1X2, 1X/2X, Over 0.5/1.5). Tag unverified odds as [ESTIMATED ODDS — VERIFY ON BOOKMAKER]."),
                            Triple("2 Days", "~6.00 • 48h", "Present the 2 Days (48-Hour Slip) targeting ~6.00 total odds using allowed markets only (1X2, 1X/2X, Over 0.5/1.5). Tag unverified odds as [ESTIMATED ODDS — VERIFY ON BOOKMAKER]."),
                            Triple("Weekly", "~10.00 • 7d", "Present the Weekly (7-Day Slip) targeting ~10.00 total odds using allowed markets only (1X2, 1X/2X, Over 0.5/1.5). Tag unverified odds as [ESTIMATED ODDS — VERIFY ON BOOKMAKER].")
                        )
                        slipShortcuts.forEach { (title, meta, prompt) ->
                            Surface(
                                onClick = { onSendClick(prompt) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("chat_slip_option_${title.lowercase().replace(" ", "_")}"),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.35f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(1.dp)
                                ) {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = EmeraldPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Messages list
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (messages.isEmpty() && streamingText == null) {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .background(EmeraldContainer, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Filled.AutoAwesome,
                                            contentDescription = null,
                                            tint = EmeraldPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = "Karibu! Welcome to Pius Tz AI",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "English • Kiswahili • Global scouting parser",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = EmeraldPrimary
                                        )
                                    }
                                }
                                Text(
                                    text = "Ask for the 3 core slips (24h ~3.00, 2d ~6.00, Weekly ~10.00), paste injury reports in any language, or drop ChatGPT/Gemini notes for cross-check flagging.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                items(items = messages, key = { it.id }) { msg ->
                    ChatBubble(message = msg)
                }

                if (chatAiState is AsyncUiState.Loading) {
                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(vertical = 4.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = EmeraldPrimary
                            )
                            Text(
                                text = "Analyzing with strict market lock...",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (streamingText != null) {
                    item {
                        ChatBubble(
                            message = ChatMessage(
                                id = "streaming_temp",
                                role = "model",
                                text = streamingText
                            )
                        )
                    }
                }

                if (chatAiState is AsyncUiState.Error) {
                    item {
                        ErrorBanner(message = chatAiState.message)
                    }
                }
            }

            // Quick prompts
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                quickPrompts.forEach { (label, prompt) ->
                    SuggestionChip(
                        onClick = { onSendClick(prompt) },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.heightIn(min = 48.dp),
                        colors = SuggestionChipDefaults.suggestionChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            labelColor = TelemetryCyan
                        ),
                        border = BorderStroke(1.dp, TelemetryCyan.copy(alpha = 0.35f))
                    )
                }
            }

            // Input bar
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = onInputChange,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_message_input"),
                        placeholder = {
                            Text(
                                "Ask in EN/SW or paste scouting notes...",
                                maxLines = 1
                            )
                        },
                        maxLines = 4,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = EmeraldPrimary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                            cursorColor = EmeraldPrimary
                        )
                    )
                    Surface(
                        color = if (input.isNotBlank() && chatAiState !is AsyncUiState.Loading) {
                            EmeraldPrimary
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        shape = CircleShape
                    ) {
                        IconButton(
                            onClick = { onSendClick(null) },
                            enabled = input.isNotBlank() && chatAiState !is AsyncUiState.Loading,
                            modifier = Modifier.testTag("chat_send_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send message",
                                tint = if (input.isNotBlank() && chatAiState !is AsyncUiState.Loading) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(message: ChatMessage) {
    val isUser = message.role == "user"
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 520.dp),
            color = if (isUser) EmeraldContainer else MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 6.dp,
                bottomEnd = if (isUser) 6.dp else 18.dp
            ),
            border = BorderStroke(
                1.dp,
                if (isUser) EmeraldPrimary.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outline
            )
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!isUser) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(
                            text = "PIUS TZ AI",
                            containerColor = CyanContainer,
                            contentColor = TelemetryCyan
                        )
                        StatusPill(
                            text = "STRICT MARKETS",
                            containerColor = GoldContainer,
                            contentColor = ChampionshipGold
                        )
                    }
                }
                if (message.hasUnverifiedAiTag) {
                    StatusPill(
                        text = "UNVERIFIED SECONDARY SIGNAL DETECTED",
                        containerColor = CoralContainer,
                        contentColor = AlertCoral,
                        leadingIcon = {
                            Icon(
                                Icons.Filled.Warning,
                                contentDescription = null,
                                tint = AlertCoral,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    )
                }
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}
