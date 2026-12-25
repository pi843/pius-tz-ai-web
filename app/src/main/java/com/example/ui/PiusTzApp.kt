package com.example.ui

import android.app.Application
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.SportsSoccer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.firebase.FirestoreRepository
import com.example.data.model.AppTab
import com.example.ui.screens.AdminCommandScreen
import com.example.ui.screens.AnalystScreen
import com.example.ui.screens.ArchiveScreen
import com.example.ui.screens.SlipsScreen
import com.example.ui.screens.VerifyScreen
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldPrimary

@Composable
fun PiusTzApp(
    currentUserId: String?,
    userEmail: String,
    userDisplayName: String,
    emailVerified: Boolean,
    isSigningIn: Boolean,
    authErrorMessage: String? = null,
    onDismissAuthError: () -> Unit = {},
    onSignInClick: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val application = context.applicationContext as Application
    val firestoreRepo = remember(application) { FirestoreRepository(application) }
    val isSignedIn = !currentUserId.isNullOrBlank()
    val vmKey = currentUserId ?: "guest"

    val viewModel: PiusViewModel = viewModel(
        key = vmKey,
        factory = viewModelFactory {
            initializer {
                PiusViewModel(
                    application = application,
                    userId = currentUserId,
                    userEmail = userEmail,
                    userDisplayName = userDisplayName,
                    emailVerified = emailVerified,
                    firestoreRepository = firestoreRepo
                )
            }
        }
    )

    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val selectedHorizon by viewModel.selectedHorizon.collectAsStateWithLifecycle()
    val focusNote by viewModel.focusNote.collectAsStateWithLifecycle()
    val strictApiOnly by viewModel.strictApiOnly.collectAsStateWithLifecycle()
    val slipsState by viewModel.slipsState.collectAsStateWithLifecycle()
    val candidatePool by viewModel.candidatePool.collectAsStateWithLifecycle()
    val sharedSlips by viewModel.sharedSlips.collectAsStateWithLifecycle()
    val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()
    val selectedLegForDetail by viewModel.selectedLegForDetail.collectAsStateWithLifecycle()
    val appLanguage by viewModel.appLanguage.collectAsStateWithLifecycle()
    val chatMessages by viewModel.chatMessages.collectAsStateWithLifecycle()
    val chatInput by viewModel.chatInput.collectAsStateWithLifecycle()
    val chatAiState by viewModel.chatAiState.collectAsStateWithLifecycle()
    val apiFootballPayload by viewModel.apiFootballPayload.collectAsStateWithLifecycle()
    val sportmonksPayload by viewModel.sportmonksPayload.collectAsStateWithLifecycle()
    val secondaryAiNotes by viewModel.secondaryAiNotes.collectAsStateWithLifecycle()
    val auditResult by viewModel.auditResult.collectAsStateWithLifecycle()
    val reconcileState by viewModel.reconcileState.collectAsStateWithLifecycle()
    val savedSlips by viewModel.savedSlips.collectAsStateWithLifecycle()
    val archiveFilter by viewModel.archiveFilter.collectAsStateWithLifecycle()
    val apiFootballStatus by viewModel.apiFootballStatus.collectAsStateWithLifecycle()
    val sportmonksStatus by viewModel.sportmonksStatus.collectAsStateWithLifecycle()
    val commandInput by viewModel.commandInput.collectAsStateWithLifecycle()
    val commandState by viewModel.commandState.collectAsStateWithLifecycle()
    val auditLogs by viewModel.auditLogs.collectAsStateWithLifecycle()

    val hasPrimaryApiData = apiFootballPayload.isNotBlank() || sportmonksPayload.isNotBlank()
    val snackbarHostState = remember { SnackbarHostState() }

    val visibleTabs = remember(isSignedIn, isAdmin) {
        if (isSignedIn && isAdmin) AppTab.entries else AppTab.entries.filterNot { it == AppTab.ADMIN }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.setAppActive(true)
                Lifecycle.Event.ON_STOP -> viewModel.setAppActive(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(authErrorMessage) {
        if (!authErrorMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(authErrorMessage)
            onDismissAuthError()
        }
    }

    // Back gesture from secondary tabs returns to Slips tab.
    BackHandler(enabled = selectedTab != AppTab.SLIPS) {
        viewModel.selectTab(AppTab.SLIPS)
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val useRail = maxWidth >= 600.dp

        val navItemColors = NavigationBarItemDefaults.colors(
            selectedIconColor = EmeraldPrimary,
            selectedTextColor = EmeraldPrimary,
            indicatorColor = EmeraldContainer,
            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
        )
        val railItemColors = NavigationRailItemDefaults.colors(
            selectedIconColor = EmeraldPrimary,
            selectedTextColor = EmeraldPrimary,
            indicatorColor = EmeraldContainer,
            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                InlineAccountTopBar(
                    isSignedIn = isSignedIn,
                    isSigningIn = isSigningIn,
                    isAdmin = isAdmin,
                    userDisplayName = userDisplayName,
                    userEmail = userEmail,
                    onSignInClick = onSignInClick,
                    onOpenAccountClick = { viewModel.selectTab(AppTab.ARCHIVE) }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        windowInsets = WindowInsets.navigationBars,
                        tonalElevation = 0.dp
                    ) {
                        visibleTabs.forEach { tab ->
                            val isSelected = selectedTab == tab
                            NavigationBarItem(
                                selected = isSelected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = { TabIcon(tab = tab, selected = isSelected) },
                                label = {
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = navItemColors,
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
                    ) {
                        visibleTabs.forEach { tab ->
                            val isSelected = selectedTab == tab
                            NavigationRailItem(
                                selected = isSelected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = { TabIcon(tab = tab, selected = isSelected) },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                colors = railItemColors,
                                modifier = Modifier.testTag("rail_${tab.name.lowercase()}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (selectedTab) {
                        AppTab.SLIPS -> SlipsScreen(
                            selectedHorizon = selectedHorizon,
                            focusNote = focusNote,
                            strictApiOnly = strictApiOnly,
                            hasPrimaryApiData = hasPrimaryApiData,
                            slipsState = slipsState,
                            candidatePool = candidatePool,
                            sharedSlips = sharedSlips,
                            syncStatus = syncStatus,
                            selectedLegForDetail = selectedLegForDetail,
                            onSelectHorizon = viewModel::selectHorizon,
                            onFocusNoteChange = viewModel::updateFocusNote,
                            onStrictApiToggle = viewModel::setStrictApiOnly,
                            onGenerateClick = viewModel::generateThreeCoreSlips,
                            onSaveSlip = viewModel::saveSlip,
                            onOpenVerifyTab = { viewModel.selectTab(AppTab.VERIFY) },
                            onLegClick = viewModel::openLegDetail,
                            onCopiedFeedback = viewModel::emitMessage
                        )
                        AppTab.ANALYST -> AnalystScreen(
                            messages = chatMessages,
                            input = chatInput,
                            appLanguage = appLanguage,
                            chatAiState = chatAiState,
                            onLanguageChange = viewModel::setLanguage,
                            onInputChange = viewModel::updateChatInput,
                            onSendClick = viewModel::sendChatMessage,
                            onClearChat = viewModel::clearChat
                        )
                        AppTab.VERIFY -> VerifyScreen(
                            apiFootballPayload = apiFootballPayload,
                            sportmonksPayload = sportmonksPayload,
                            secondaryAiNotes = secondaryAiNotes,
                            auditResult = auditResult,
                            reconcileState = reconcileState,
                            apiFootballStatus = apiFootballStatus,
                            sportmonksStatus = sportmonksStatus,
                            onTestConnection = viewModel::testApiConnection,
                            onFetchFixtures = viewModel::fetchLiveFixtures,
                            onApiFootballChange = viewModel::updateApiFootballPayload,
                            onSportmonksChange = viewModel::updateSportmonksPayload,
                            onSecondaryAiChange = viewModel::updateSecondaryAiNotes,
                            onRunAudit = { viewModel.runDeterministicAudit() },
                            onReconcileWithAi = viewModel::reconcileWithAi,
                            onClearAll = viewModel::clearVerifyInputs
                        )
                        AppTab.ARCHIVE -> ArchiveScreen(
                            savedSlips = savedSlips,
                            sharedSlips = sharedSlips,
                            isSignedIn = isSignedIn,
                            isSigningIn = isSigningIn,
                            userEmail = userEmail,
                            isAdmin = isAdmin,
                            filterHorizon = archiveFilter,
                            onFilterChange = viewModel::setArchiveFilter,
                            onDeleteSlip = viewModel::deleteSavedSlip,
                            onSignInClick = onSignInClick,
                            onSignOut = onSignOut,
                            onCopiedFeedback = viewModel::emitMessage
                        )
                        AppTab.ADMIN -> AdminCommandScreen(
                            isAdmin = isSignedIn && isAdmin,
                            commandInput = commandInput,
                            commandState = commandState,
                            auditLogs = auditLogs,
                            syncStatus = syncStatus,
                            onCommandInputChange = viewModel::updateCommandInput,
                            onSubmitCommand = viewModel::submitAdminCommand,
                            onRunSyncNow = { viewModel.runSyncNowViaAdmin() }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InlineAccountTopBar(
    isSignedIn: Boolean,
    isSigningIn: Boolean,
    isAdmin: Boolean,
    userDisplayName: String,
    userEmail: String,
    onSignInClick: () -> Unit,
    onOpenAccountClick: () -> Unit
) {
    androidx.compose.material3.Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.SportsSoccer,
                    contentDescription = "Pius Tz AI",
                    tint = EmeraldPrimary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Pius Tz AI",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                )
            }

            if (isSignedIn) {
                androidx.compose.material3.OutlinedButton(
                    onClick = onOpenAccountClick,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("top_bar_account_button"),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                ) {
                    Icon(
                        imageVector = androidx.compose.material.icons.Icons.Filled.AccountCircle,
                        contentDescription = "Signed-in account",
                        tint = EmeraldPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    androidx.compose.foundation.layout.Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isAdmin) "Admin" else userDisplayName.ifBlank { userEmail.substringBefore("@").ifBlank { "Account" } },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                }
            } else {
                androidx.compose.material3.Button(
                    onClick = onSignInClick,
                    enabled = !isSigningIn,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("top_bar_sign_in_button"),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = EmeraldContainer,
                        contentColor = EmeraldPrimary
                    ),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                ) {
                    if (isSigningIn) {
                        androidx.compose.material3.CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = EmeraldPrimary
                        )
                    } else {
                        Icon(
                            imageVector = androidx.compose.material.icons.Icons.Filled.AccountCircle,
                            contentDescription = "Sign in with Google",
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    androidx.compose.foundation.layout.Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isSigningIn) "Signing in..." else "Sign in with Google",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun TabIcon(tab: AppTab, selected: Boolean) {
    val icon = when (tab) {
        AppTab.SLIPS -> if (selected) Icons.Filled.SportsSoccer else Icons.Outlined.SportsSoccer
        AppTab.ANALYST -> if (selected) Icons.Filled.Chat else Icons.Outlined.ChatBubbleOutline
        AppTab.VERIFY -> if (selected) Icons.Filled.FactCheck else Icons.Outlined.FactCheck
        AppTab.ARCHIVE -> if (selected) Icons.Filled.Bookmarks else Icons.Outlined.Bookmarks
        AppTab.ADMIN -> if (selected) Icons.Filled.AdminPanelSettings else Icons.Outlined.AdminPanelSettings
    }
    Icon(
        imageVector = icon,
        contentDescription = tab.label,
        modifier = Modifier.size(22.dp)
    )
}
