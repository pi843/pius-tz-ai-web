package com.example.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AdminCommandProcessor
import com.example.data.ai.AdminCommandValidator
import com.example.data.ai.PiusAiRepository
import com.example.data.firebase.FirestoreRepository
import com.example.data.grounding.ApiPayloadAuditor
import com.example.data.grounding.CandidatePoolScorer
import com.example.data.local.LocalArchiveRepository
import com.example.data.local.PiusDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.model.AdminAuditEntry
import com.example.data.model.ApiConnectionState
import com.example.data.model.ApiFetchResult
import com.example.data.model.ApiProvider
import com.example.data.model.ApiProviderStatus
import com.example.data.model.AppLanguage
import com.example.data.model.AppTab
import com.example.data.model.AsyncUiState
import com.example.data.model.CandidatePoolSummary
import com.example.data.model.ChatMessage
import com.example.data.model.PayloadAuditResult
import com.example.data.model.PredictionLeg
import com.example.data.model.PredictionSlip
import com.example.data.model.SlipHorizon
import com.example.data.model.SyncRunStatus
import com.example.data.remote.FootballDataClient
import com.example.data.remote.OkHttpFootballDataClient
import com.example.data.util.EatTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

private const val TAG = "PiusViewModel"
private const val AUTO_POLL_INTERVAL_MS = 5 * 60 * 1000L // 5 minutes

@OptIn(ExperimentalCoroutinesApi::class)
class PiusViewModel(
    application: Application,
    private val userId: String?,
    private val userEmail: String,
    private val userDisplayName: String,
    private val emailVerified: Boolean,
    private val firestoreRepository: FirestoreRepository
) : ViewModel() {

    val isSignedIn: Boolean
        get() = !userId.isNullOrBlank()

    private val database = PiusDatabase.getInstance(application)
    private val archiveRepository = LocalArchiveRepository(database.dao())
    private val preferencesRepository = PreferencesRepository(application)
    private val aiRepository = PiusAiRepository()
    private val adminCommandProcessor = AdminCommandProcessor()
    private val footballDataClient: FootballDataClient = OkHttpFootballDataClient()

    val appLanguage: StateFlow<AppLanguage> = preferencesRepository.languageFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppLanguage.BILINGUAL)

    val strictApiOnly: StateFlow<Boolean> = preferencesRepository.strictApiOnlyFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    private val _isAdmin = MutableStateFlow(false)
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    val sharedSlips: StateFlow<List<PredictionSlip>> = firestoreRepository.observePublicSlips()
        .catch { e ->
            if (e is CancellationException) throw e
            Log.e(TAG, "Error observing shared slips", e)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val syncStatus: StateFlow<SyncRunStatus> = firestoreRepository.observeSyncStatus()
        .catch { e ->
            if (e is CancellationException) throw e
            Log.w(TAG, "Sync status unavailable; falling back to read-only view", e)
            emit(
                SyncRunStatus(
                    status = "READ_ONLY",
                    scheduleLabel = "06:00 EAT (Africa/Dar_es_Salaam)",
                    summaryNote = "Read-only cached/status view — cloud cron sync not active yet.",
                    isFallbackReadOnly = true
                )
            )
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            SyncRunStatus(
                status = "READ_ONLY",
                scheduleLabel = "06:00 EAT (Africa/Dar_es_Salaam)",
                summaryNote = "Read-only cached/status view — awaiting daily sync status.",
                isFallbackReadOnly = true
            )
        )

    val savedSlips: StateFlow<List<PredictionSlip>> = (
        if (!userId.isNullOrBlank()) {
            firestoreRepository.observeUserSavedSlips(userId)
        } else {
            archiveRepository.observeSavedSlips()
        }
    )
        .catch { e ->
            if (e is CancellationException) throw e
            Log.e(TAG, "Error observing saved slips", e)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val chatMessages: StateFlow<List<ChatMessage>> = (
        if (!userId.isNullOrBlank()) {
            firestoreRepository.observeUserChatMessages(userId)
        } else {
            archiveRepository.observeChatMessages()
        }
    )
        .catch { e ->
            if (e is CancellationException) throw e
            Log.e(TAG, "Error observing chat messages", e)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // Only subscribe to admin_audit when verified role === 'admin' to avoid PERMISSION_DENIED listeners.
    val auditLogs: StateFlow<List<AdminAuditEntry>> = _isAdmin
        .flatMapLatest { admin ->
            if (admin) {
                firestoreRepository.observeAdminAuditLogs()
                    .catch { e ->
                        if (e is CancellationException) throw e
                        Log.e(TAG, "Error observing admin audit logs", e)
                        emit(emptyList())
                    }
            } else {
                flowOf(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _selectedTab = MutableStateFlow(AppTab.SLIPS)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _selectedHorizon = MutableStateFlow(SlipHorizon.DAILY_24H)
    val selectedHorizon: StateFlow<SlipHorizon> = _selectedHorizon.asStateFlow()

    private val _focusNote = MutableStateFlow("")
    val focusNote: StateFlow<String> = _focusNote.asStateFlow()

    private val _slipsState = MutableStateFlow<AsyncUiState<List<PredictionSlip>>>(AsyncUiState.Idle)
    val slipsState: StateFlow<AsyncUiState<List<PredictionSlip>>> = _slipsState.asStateFlow()

    private val _candidatePool = MutableStateFlow<CandidatePoolSummary?>(null)
    val candidatePool: StateFlow<CandidatePoolSummary?> = _candidatePool.asStateFlow()

    private val _selectedLegForDetail = MutableStateFlow<PredictionLeg?>(null)
    val selectedLegForDetail: StateFlow<PredictionLeg?> = _selectedLegForDetail.asStateFlow()

    // Chat state
    private val _chatInput = MutableStateFlow("")
    val chatInput: StateFlow<String> = _chatInput.asStateFlow()

    private val _chatAiState = MutableStateFlow<AsyncUiState<Unit>>(AsyncUiState.Idle)
    val chatAiState: StateFlow<AsyncUiState<Unit>> = _chatAiState.asStateFlow()

    // Admin Command Box state (natural language only — no manual CRUD editors)
    private val _commandInput = MutableStateFlow("")
    val commandInput: StateFlow<String> = _commandInput.asStateFlow()

    private val _commandState = MutableStateFlow<AsyncUiState<String>>(AsyncUiState.Idle)
    val commandState: StateFlow<AsyncUiState<String>> = _commandState.asStateFlow()

    // Verify / Grounding state
    private val _apiFootballPayload = MutableStateFlow("")
    val apiFootballPayload: StateFlow<String> = _apiFootballPayload.asStateFlow()

    private val _sportmonksPayload = MutableStateFlow("")
    val sportmonksPayload: StateFlow<String> = _sportmonksPayload.asStateFlow()

    private val _secondaryAiNotes = MutableStateFlow("")
    val secondaryAiNotes: StateFlow<String> = _secondaryAiNotes.asStateFlow()

    private val _auditResult = MutableStateFlow<PayloadAuditResult?>(null)
    val auditResult: StateFlow<PayloadAuditResult?> = _auditResult.asStateFlow()

    private val _reconcileState = MutableStateFlow<AsyncUiState<String>>(AsyncUiState.Idle)
    val reconcileState: StateFlow<AsyncUiState<String>> = _reconcileState.asStateFlow()

    // External API connection status (API-Football & Sportmonks)
    private val _apiFootballStatus = MutableStateFlow(
        footballDataClient.initialStatus(ApiProvider.API_FOOTBALL)
    )
    val apiFootballStatus: StateFlow<ApiProviderStatus> = _apiFootballStatus.asStateFlow()

    private val _sportmonksStatus = MutableStateFlow(
        footballDataClient.initialStatus(ApiProvider.SPORTMONKS)
    )
    val sportmonksStatus: StateFlow<ApiProviderStatus> = _sportmonksStatus.asStateFlow()

    // Archive filter
    private val _archiveFilter = MutableStateFlow<SlipHorizon?>(null)
    val archiveFilter: StateFlow<SlipHorizon?> = _archiveFilter.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>()
    val snackbarEvents = _snackbarEvents.asSharedFlow()

    private var autoPollJob: Job? = null
    private var isAutoSyncRunning = false
    private var lastAutoPayloadHash: Int = 0

    init {
        val activeUid = userId
        if (!activeUid.isNullOrBlank()) {
            viewModelScope.launch {
                val admin = firestoreRepository.checkIsAdmin(activeUid, userEmail, emailVerified)
                _isAdmin.value = admin
                if (!admin && _selectedTab.value == AppTab.ADMIN) {
                    _selectedTab.value = AppTab.SLIPS
                }
                firestoreRepository.syncUserProfile(
                    uid = activeUid,
                    email = userEmail,
                    displayName = userDisplayName,
                    isAdmin = admin
                )
            }
        }
        startAutoPolling()
    }

    fun setAppActive(active: Boolean) {
        if (active) {
            startAutoPolling()
        } else {
            autoPollJob?.cancel()
            autoPollJob = null
        }
    }

    private fun startAutoPolling() {
        if (autoPollJob?.isActive == true) return
        autoPollJob = viewModelScope.launch {
            while (isActive) {
                runAutoPollCycle()
                delay(AUTO_POLL_INTERVAL_MS)
            }
        }
    }

    private suspend fun runAutoPollCycle() {
        if (isAutoSyncRunning) return
        isAutoSyncRunning = true
        try {
            val nowMs = System.currentTimeMillis()
            if (!footballDataClient.isProxyConfigured()) {
                // Silent non-blocking read-only fallback; retries automatically on next 5-minute tick.
                _apiFootballStatus.value = _apiFootballStatus.value.copy(
                    state = ApiConnectionState.UNAVAILABLE,
                    summary = "Unavailable",
                    detail = "Read-only standby — auto-retrying every 5 min (EAT).",
                    checkedAtMillis = nowMs,
                    isFetchingFixtures = false
                )
                _sportmonksStatus.value = _sportmonksStatus.value.copy(
                    state = ApiConnectionState.UNAVAILABLE,
                    summary = "Unavailable",
                    detail = "Read-only standby — auto-retrying every 5 min (EAT).",
                    checkedAtMillis = nowMs,
                    isFetchingFixtures = false
                )
                return
            }

            var anyFixturesSynced = false
            val todayEat = EatTime.todayDateIso(nowMillis = nowMs)

            for (provider in ApiProvider.entries) {
                val targetFlow = when (provider) {
                    ApiProvider.API_FOOTBALL -> _apiFootballStatus
                    ApiProvider.SPORTMONKS -> _sportmonksStatus
                }
                if (targetFlow.value.state == ApiConnectionState.CHECKING || targetFlow.value.isFetchingFixtures) {
                    continue
                }
                targetFlow.value = targetFlow.value.copy(
                    state = ApiConnectionState.CHECKING,
                    summary = "Checking...",
                    detail = "Auto-checking status (EAT)..."
                )
                val probe = try {
                    footballDataClient.testConnection(provider)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Silent auto-check failed for ${provider.id}", e)
                    ApiProviderStatus(
                        provider = provider,
                        state = ApiConnectionState.UNAVAILABLE,
                        summary = "Unavailable",
                        detail = "Read-only fallback — retrying in 5 min.",
                        checkedAtMillis = System.currentTimeMillis()
                    )
                }

                if (probe.state != ApiConnectionState.ACTIVE) {
                    targetFlow.value = probe.copy(isFetchingFixtures = false)
                    continue
                }

                targetFlow.value = probe.copy(isFetchingFixtures = true)
                val fetchResult = try {
                    footballDataClient.fetchFixturesForDate(provider, todayEat)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Silent auto-sync failed for ${provider.id}", e)
                    ApiFetchResult.Failure(
                        state = ApiConnectionState.UNAVAILABLE,
                        message = "Read-only fallback — retrying in 5 min."
                    )
                }

                when (fetchResult) {
                    is ApiFetchResult.Success -> {
                        when (provider) {
                            ApiProvider.API_FOOTBALL -> _apiFootballPayload.value = fetchResult.compactPayload
                            ApiProvider.SPORTMONKS -> _sportmonksPayload.value = fetchResult.compactPayload
                        }
                        targetFlow.value = probe.copy(
                            state = ApiConnectionState.ACTIVE,
                            summary = "Active",
                            detail = "Auto-synced ${fetchResult.fixtureCount} fixtures into 100-match pool.",
                            checkedAtMillis = System.currentTimeMillis(),
                            isFetchingFixtures = false
                        )
                        anyFixturesSynced = true
                    }
                    is ApiFetchResult.Failure -> {
                        // Preserve any existing cached payload silently and retry on the next tick.
                        targetFlow.value = probe.copy(
                            state = fetchResult.state,
                            summary = fetchResult.state.label,
                            detail = fetchResult.message,
                            checkedAtMillis = System.currentTimeMillis(),
                            isFetchingFixtures = false
                        )
                    }
                }
            }

            if (anyFixturesSynced) {
                val updatedPool = CandidatePoolScorer.buildPoolFromPayloads(
                    apiFootballPayload = _apiFootballPayload.value,
                    sportmonksPayload = _sportmonksPayload.value,
                    focusNote = _focusNote.value
                )
                _candidatePool.value = updatedPool
                runDeterministicAudit()

                val payloadHash = (_apiFootballPayload.value + "|" + _sportmonksPayload.value).hashCode()
                val shouldRegenerateSlips =
                    payloadHash != lastAutoPayloadHash || _slipsState.value !is AsyncUiState.Success

                if (shouldRegenerateSlips && _slipsState.value !is AsyncUiState.Loading) {
                    try {
                        val generated = aiRepository.generateFunnelAndThreeCoreSlips(
                            apiFootballPayload = _apiFootballPayload.value,
                            sportmonksPayload = _sportmonksPayload.value,
                            secondaryAiNotes = _secondaryAiNotes.value,
                            focusNote = _focusNote.value,
                            strictApiOnly = strictApiOnly.value,
                            language = appLanguage.value
                        )
                        _candidatePool.value = generated.candidatePool
                        _slipsState.value = AsyncUiState.Success(generated.slips)
                        lastAutoPayloadHash = payloadHash
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        // Silent non-blocking fallback: keep cached slips and retry on next 5-minute poll.
                        Log.w(TAG, "Silent auto slip refresh skipped; keeping cached state", e)
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Auto-poll cycle failed safely; will retry in 5 minutes", e)
        } finally {
            isAutoSyncRunning = false
        }
    }

    fun selectTab(tab: AppTab) {
        if (tab == AppTab.ADMIN && !_isAdmin.value) {
            emitMessage("Admin access restricted.")
            return
        }
        _selectedTab.value = tab
    }

    fun selectHorizon(horizon: SlipHorizon) {
        _selectedHorizon.value = horizon
    }

    fun updateFocusNote(value: String) {
        _focusNote.value = value
    }

    fun openLegDetail(leg: PredictionLeg?) {
        _selectedLegForDetail.value = leg
    }

    fun setArchiveFilter(horizon: SlipHorizon?) {
        _archiveFilter.value = horizon
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            preferencesRepository.setLanguage(language)
        }
    }

    fun setStrictApiOnly(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setStrictApiOnly(enabled)
        }
    }

    fun updateApiFootballPayload(value: String) {
        _apiFootballPayload.value = value
    }

    fun updateSportmonksPayload(value: String) {
        _sportmonksPayload.value = value
    }

    fun updateSecondaryAiNotes(value: String) {
        _secondaryAiNotes.value = value
    }

    fun updateChatInput(value: String) {
        _chatInput.value = value
    }

    fun updateCommandInput(value: String) {
        _commandInput.value = value
    }

    fun clearVerifyInputs() {
        _apiFootballPayload.value = ""
        _sportmonksPayload.value = ""
        _secondaryAiNotes.value = ""
        _auditResult.value = null
        _reconcileState.value = AsyncUiState.Idle
    }

    fun submitAdminCommand(overrideCmd: String? = null) {
        val activeUid = userId
        if (activeUid.isNullOrBlank() || !_isAdmin.value) {
            _commandState.value = AsyncUiState.Error("Restricted: role === 'admin' required.")
            return
        }
        val raw = (overrideCmd ?: _commandInput.value).trim()
        if (raw.isEmpty() || _commandState.value is AsyncUiState.Loading) return

        viewModelScope.launch {
            _commandState.value = AsyncUiState.Loading
            try {
                val current = sharedSlips.value
                val summary = if (current.isEmpty()) {
                    "No shared slips published yet."
                } else {
                    current.joinToString("\n") { slip ->
                        val legsSummary = slip.legs.joinToString("; ") { leg ->
                            "${leg.match} [${leg.market}] (${leg.matchStatus.name})"
                        }
                        "${slip.horizon.id} (${slip.outcome.name}): $legsSummary"
                    }
                }

                val parsed = adminCommandProcessor.parseCommand(raw, summary)
                if (parsed.action.equals("RUN_SYNC_NOW", ignoreCase = true)) {
                    runSyncNowViaAdmin(commandLabel = raw)
                    return@launch
                }
                val outcome = AdminCommandValidator.applyCommand(
                    parsed = parsed,
                    currentSlips = current,
                    candidatePool = _candidatePool.value
                )

                val executionOk = if (outcome.approved && outcome.updatedSlip != null) {
                    val writeResult = firestoreRepository.upsertSharedSlipByAdmin(
                        slip = outcome.updatedSlip,
                        isExisting = outcome.isExistingSlip
                    )
                    if (writeResult.isFailure) {
                        val errMsg = writeResult.exceptionOrNull()?.localizedMessage
                            ?: "Firestore rejected the slip update."
                        val audit = AdminAuditEntry(
                            id = UUID.randomUUID().toString(),
                            actorUid = activeUid,
                            commandText = raw,
                            parsedAction = parsed.action,
                            targetHorizon = parsed.horizonId,
                            targetMatch = parsed.match,
                            status = "REJECTED",
                            reason = errMsg
                        )
                        firestoreRepository.appendAdminAudit(audit)
                        _commandState.value = AsyncUiState.Error(errMsg)
                        return@launch
                    }
                    true
                } else {
                    false
                }

                val audit = AdminAuditEntry(
                    id = UUID.randomUUID().toString(),
                    actorUid = activeUid,
                    commandText = raw,
                    parsedAction = outcome.parsed.action,
                    targetHorizon = outcome.parsed.horizonId,
                    targetMatch = outcome.parsed.match,
                    status = if (executionOk) "EXECUTED" else "REJECTED",
                    reason = outcome.reason
                )
                firestoreRepository.appendAdminAudit(audit)

                if (executionOk) {
                    if (overrideCmd == null) _commandInput.value = ""
                    _commandState.value = AsyncUiState.Success(outcome.reason)
                    _snackbarEvents.emit("Command executed: ${outcome.parsed.action}")
                } else {
                    _commandState.value = AsyncUiState.Error("Rejected: ${outcome.reason}")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Admin command timed out", e)
                _commandState.value = AsyncUiState.Error("Command parser timed out. Please retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Admin command failed", e)
                _commandState.value = AsyncUiState.Error(
                    e.localizedMessage ?: "Failed to process admin command."
                )
            }
        }
    }

    fun runSyncNowViaAdmin(commandLabel: String = "Run Sync Now") {
        val activeUid = userId
        if (activeUid.isNullOrBlank() || !_isAdmin.value) {
            _commandState.value = AsyncUiState.Error("Restricted: role === 'admin' required.")
            return
        }
        viewModelScope.launch {
            _commandState.value = AsyncUiState.Loading
            try {
                val runningMeta = SyncRunStatus(
                    status = "RUNNING",
                    matchesProcessed = 0,
                    passedCount = 0,
                    skippedCount = 0,
                    triggerSource = "ADMIN_RUN_SYNC_NOW",
                    summaryNote = "Running 100-match candidate funnel & slip refresh..."
                )
                firestoreRepository.writeSyncStatusByAdmin(runningMeta)

                val pool = CandidatePoolScorer.buildPoolFromPayloads(
                    apiFootballPayload = _apiFootballPayload.value,
                    sportmonksPayload = _sportmonksPayload.value,
                    focusNote = _focusNote.value
                )
                _candidatePool.value = pool

                val result = aiRepository.generateFunnelAndThreeCoreSlips(
                    apiFootballPayload = _apiFootballPayload.value,
                    sportmonksPayload = _sportmonksPayload.value,
                    secondaryAiNotes = _secondaryAiNotes.value,
                    focusNote = _focusNote.value,
                    strictApiOnly = strictApiOnly.value,
                    language = appLanguage.value
                )
                _candidatePool.value = result.candidatePool
                _slipsState.value = AsyncUiState.Success(result.slips)

                val existingMap = sharedSlips.value.associateBy { it.horizon }
                result.slips.forEach { slip ->
                    val existing = existingMap[slip.horizon]
                    val target = if (existing != null) {
                        slip.copy(id = existing.id)
                    } else {
                        slip.copy(id = "shared_${slip.horizon.id}")
                    }
                    firestoreRepository.upsertSharedSlipByAdmin(
                        slip = target,
                        isExisting = existing != null
                    )
                }

                val proxyActive = footballDataClient.isProxyConfigured()
                val nextStatus = when {
                    result.candidatePool.verifiedFeedCount > 0 -> "SUCCESS"
                    !proxyActive -> "READ_ONLY"
                    else -> "MISSING_FEED_KEYS"
                }
                val summary = if (!proxyActive && result.candidatePool.verifiedFeedCount == 0) {
                    "Read-only refresh completed (EAT): ${result.candidatePool.totalEvaluated} evaluated, " +
                        "${result.candidatePool.passedCount} passed, ${result.candidatePool.skippedCount} skipped. " +
                        "Live feed proxy is in standby."
                } else {
                    "Sync completed (EAT): ${result.candidatePool.totalEvaluated} evaluated, " +
                        "${result.candidatePool.passedCount} passed, ${result.candidatePool.skippedCount} skipped."
                }
                firestoreRepository.writeSyncStatusByAdmin(
                    SyncRunStatus(
                        status = nextStatus,
                        matchesProcessed = result.candidatePool.totalEvaluated,
                        passedCount = result.candidatePool.passedCount,
                        skippedCount = result.candidatePool.skippedCount,
                        triggerSource = "ADMIN_RUN_SYNC_NOW",
                        scheduleLabel = "06:00 EAT (Africa/Dar_es_Salaam)",
                        summaryNote = summary,
                        isFallbackReadOnly = nextStatus != "SUCCESS"
                    )
                )
                firestoreRepository.appendAdminAudit(
                    AdminAuditEntry(
                        id = UUID.randomUUID().toString(),
                        actorUid = activeUid,
                        commandText = commandLabel,
                        parsedAction = "RUN_SYNC_NOW",
                        targetHorizon = "all",
                        targetMatch = "",
                        status = "EXECUTED",
                        reason = summary
                    )
                )
                _commandState.value = AsyncUiState.Success(summary)
                _snackbarEvents.emit("Daily sync metadata updated in Firestore.")
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Admin sync timed out", e)
                firestoreRepository.writeSyncStatusByAdmin(
                    SyncRunStatus(
                        status = "ERROR",
                        triggerSource = "ADMIN_RUN_SYNC_NOW",
                        summaryNote = "Sync timed out before completion."
                    )
                )
                _commandState.value = AsyncUiState.Error("Sync timed out. Please retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Admin sync failed", e)
                firestoreRepository.writeSyncStatusByAdmin(
                    SyncRunStatus(
                        status = "ERROR",
                        triggerSource = "ADMIN_RUN_SYNC_NOW",
                        summaryNote = e.localizedMessage ?: "Sync error."
                    )
                )
                _commandState.value = AsyncUiState.Error(e.localizedMessage ?: "Sync failed.")
            }
        }
    }

    fun testApiConnection(provider: ApiProvider) {
        val targetFlow = when (provider) {
            ApiProvider.API_FOOTBALL -> _apiFootballStatus
            ApiProvider.SPORTMONKS -> _sportmonksStatus
        }
        if (targetFlow.value.state == ApiConnectionState.CHECKING) return
        targetFlow.value = targetFlow.value.copy(
            state = ApiConnectionState.CHECKING,
            summary = "Checking...",
            detail = "Verifying feed availability..."
        )
        viewModelScope.launch {
            val result = footballDataClient.testConnection(provider)
            targetFlow.value = result
            _snackbarEvents.emit("${provider.displayName}: ${result.state.label}")
        }
    }

    fun fetchLiveFixtures(provider: ApiProvider) {
        val targetFlow = when (provider) {
            ApiProvider.API_FOOTBALL -> _apiFootballStatus
            ApiProvider.SPORTMONKS -> _sportmonksStatus
        }
        if (targetFlow.value.isFetchingFixtures || targetFlow.value.state == ApiConnectionState.CHECKING) return
        targetFlow.value = targetFlow.value.copy(isFetchingFixtures = true)
        viewModelScope.launch {
            if (targetFlow.value.state != ApiConnectionState.ACTIVE) {
                val probe = footballDataClient.testConnection(provider)
                if (probe.state != ApiConnectionState.ACTIVE) {
                    targetFlow.value = probe.copy(isFetchingFixtures = false)
                    _snackbarEvents.emit("${provider.displayName}: ${probe.detail}")
                    return@launch
                }
                targetFlow.value = probe.copy(isFetchingFixtures = true)
            }
            when (val res = footballDataClient.fetchFixturesForDate(provider)) {
                is ApiFetchResult.Success -> {
                    when (provider) {
                        ApiProvider.API_FOOTBALL -> _apiFootballPayload.value = res.compactPayload
                        ApiProvider.SPORTMONKS -> _sportmonksPayload.value = res.compactPayload
                    }
                    targetFlow.value = targetFlow.value.copy(
                        state = ApiConnectionState.ACTIVE,
                        summary = "Active",
                        detail = "Synced ${res.fixtureCount} fixtures into the 100-match candidate pool.",
                        checkedAtMillis = System.currentTimeMillis(),
                        isFetchingFixtures = false
                    )
                    _candidatePool.value = CandidatePoolScorer.buildPoolFromPayloads(
                        apiFootballPayload = _apiFootballPayload.value,
                        sportmonksPayload = _sportmonksPayload.value,
                        focusNote = _focusNote.value
                    )
                    runDeterministicAudit()
                    _snackbarEvents.emit("Synced ${res.fixtureCount} fixtures into the 100-match pool.")
                }
                is ApiFetchResult.Failure -> {
                    targetFlow.value = targetFlow.value.copy(
                        state = res.state,
                        summary = res.state.label,
                        detail = res.message,
                        checkedAtMillis = System.currentTimeMillis(),
                        isFetchingFixtures = false
                    )
                    _snackbarEvents.emit("${provider.displayName}: ${res.message}")
                }
            }
        }
    }

    fun runDeterministicAudit(): PayloadAuditResult {
        val result = ApiPayloadAuditor.audit(
            apiFootballPayload = _apiFootballPayload.value,
            sportmonksPayload = _sportmonksPayload.value,
            secondaryAiNotes = _secondaryAiNotes.value
        )
        _auditResult.value = result
        return result
    }

    fun generateThreeCoreSlips() {
        if (_slipsState.value is AsyncUiState.Loading) return
        viewModelScope.launch {
            _slipsState.value = AsyncUiState.Loading
            try {
                // Immediately build deterministic 100-match candidate funnel scaffold before AI scoring.
                _candidatePool.value = CandidatePoolScorer.buildPoolFromPayloads(
                    apiFootballPayload = _apiFootballPayload.value,
                    sportmonksPayload = _sportmonksPayload.value,
                    focusNote = _focusNote.value
                )
                val result = aiRepository.generateFunnelAndThreeCoreSlips(
                    apiFootballPayload = _apiFootballPayload.value,
                    sportmonksPayload = _sportmonksPayload.value,
                    secondaryAiNotes = _secondaryAiNotes.value,
                    focusNote = _focusNote.value,
                    strictApiOnly = strictApiOnly.value,
                    language = appLanguage.value
                )
                _candidatePool.value = result.candidatePool
                _slipsState.value = AsyncUiState.Success(result.slips)
                _snackbarEvents.emit(
                    "Funnel complete: ${result.candidatePool.passedCount}/${result.candidatePool.totalEvaluated} passed • ${result.slips.size} slips built."
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Slip generation timed out", e)
                _slipsState.value = AsyncUiState.Error(
                    "Analysis timed out. Please retry with shorter payloads."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to generate core slips", e)
                _slipsState.value = AsyncUiState.Error(
                    e.localizedMessage ?: "Failed to generate slips."
                )
            }
        }
    }

    fun saveSlip(slip: PredictionSlip) {
        viewModelScope.launch {
            val saved = slip.copy(isSaved = true)
            if (!userId.isNullOrBlank()) {
                val result = firestoreRepository.saveUserSlip(saved)
                if (result.isFailure) {
                    _snackbarEvents.emit(
                        result.exceptionOrNull()?.localizedMessage ?: "Failed to save slip to Firestore."
                    )
                    return@launch
                }
            }
            // Persist locally in Room for instant guest access and offline mirror.
            try {
                archiveRepository.saveSlip(saved)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Local archive save failed", e)
            }
            val current = _slipsState.value
            if (current is AsyncUiState.Success) {
                _slipsState.value = AsyncUiState.Success(
                    current.data.map { if (it.id == slip.id) it.copy(isSaved = true) else it }
                )
            }
            _snackbarEvents.emit(
                if (!userId.isNullOrBlank()) {
                    "Saved ${slip.horizon.title} to Firestore & Archive."
                } else {
                    "Saved locally. Sign in with Google to sync across devices."
                }
            )
        }
    }

    fun deleteSavedSlip(slipId: String) {
        viewModelScope.launch {
            if (!userId.isNullOrBlank()) {
                val result = firestoreRepository.deleteUserSlip(slipId)
                if (result.isFailure) {
                    _snackbarEvents.emit(
                        result.exceptionOrNull()?.localizedMessage ?: "Failed to remove slip."
                    )
                    return@launch
                }
            }
            try {
                archiveRepository.deleteSlip(slipId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Local archive delete failed", e)
            }
            _snackbarEvents.emit("Removed slip from Archive.")
        }
    }

    fun sendChatMessage(overridePrompt: String? = null) {
        val text = (overridePrompt ?: _chatInput.value).trim()
        if (text.isEmpty() || _chatAiState.value is AsyncUiState.Loading) return

        val hasAiTag = ApiPayloadAuditor.detectsSecondaryAiMention(text)
        val userMsg = ChatMessage(
            id = UUID.randomUUID().toString(),
            role = "user",
            text = text,
            hasUnverifiedAiTag = hasAiTag
        )
        if (overridePrompt == null) {
            _chatInput.value = ""
        }

        val previousHistory = chatMessages.value

        viewModelScope.launch {
            if (!userId.isNullOrBlank()) {
                val writeUser = firestoreRepository.addChatMessage(userMsg)
                if (writeUser.isFailure) {
                    _snackbarEvents.emit(
                        writeUser.exceptionOrNull()?.localizedMessage ?: "Failed to save chat message."
                    )
                }
            }
            try {
                archiveRepository.addMessage(userMsg)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Local chat save failed", e)
            }

            _chatAiState.value = AsyncUiState.Loading
            try {
                val reply = aiRepository.streamChatReply(
                    historyMessages = previousHistory,
                    userMessage = if (hasAiTag) {
                        "$text\n\n[SYSTEM NOTE: The user referenced another AI tool. Treat those notes strictly as UNVERIFIED SECONDARY SIGNALS and cross-check before weighting.]"
                    } else {
                        text
                    },
                    language = appLanguage.value,
                    onPartial = { partial ->
                        _chatAiState.value = AsyncUiState.Streaming(partial)
                    }
                )
                if (reply.isNotBlank()) {
                    val modelMsg = ChatMessage(
                        id = UUID.randomUUID().toString(),
                        role = "model",
                        text = reply
                    )
                    if (!userId.isNullOrBlank()) {
                        val writeModel = firestoreRepository.addChatMessage(modelMsg)
                        if (writeModel.isFailure) {
                            _snackbarEvents.emit(
                                writeModel.exceptionOrNull()?.localizedMessage ?: "Failed to persist reply."
                            )
                        }
                    }
                    try {
                        archiveRepository.addMessage(modelMsg)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Local model chat save failed", e)
                    }
                    _chatAiState.value = AsyncUiState.Idle
                } else {
                    _chatAiState.value = AsyncUiState.Error("Analyst returned an empty response.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Chat timed out", e)
                _chatAiState.value = AsyncUiState.Error("Response timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chat request failed", e)
                _chatAiState.value = AsyncUiState.Error(
                    e.localizedMessage ?: "Unable to reach Pius Tz AI."
                )
            }
        }
    }

    fun clearChat() {
        viewModelScope.launch {
            val activeUid = userId
            if (!activeUid.isNullOrBlank()) {
                val result = firestoreRepository.clearUserChatMessages(activeUid)
                if (result.isFailure) {
                    _snackbarEvents.emit(
                        result.exceptionOrNull()?.localizedMessage ?: "Failed to clear chat history."
                    )
                    return@launch
                }
            }
            try {
                archiveRepository.clearChat()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Local clear chat failed", e)
            }
            _chatAiState.value = AsyncUiState.Idle
            _snackbarEvents.emit("Chat history cleared.")
        }
    }

    fun reconcileWithAi() {
        val preAudit = runDeterministicAudit()
        if (_apiFootballPayload.value.isBlank() &&
            _sportmonksPayload.value.isBlank() &&
            _secondaryAiNotes.value.isBlank()
        ) {
            _reconcileState.value = AsyncUiState.Error(
                "Paste an API-Football payload, Sportmonks payload, or secondary AI note first."
            )
            return
        }

        viewModelScope.launch {
            _reconcileState.value = AsyncUiState.Loading
            try {
                val report = aiRepository.streamReconciliationAnalysis(
                    apiFootballPayload = _apiFootballPayload.value,
                    sportmonksPayload = _sportmonksPayload.value,
                    secondaryAiNotes = _secondaryAiNotes.value,
                    auditSummary = preAudit.summaryLine,
                    language = appLanguage.value,
                    onPartial = { partial ->
                        _reconcileState.value = AsyncUiState.Streaming(partial)
                    }
                )
                if (report.isNotBlank()) {
                    _reconcileState.value = AsyncUiState.Success(report)
                } else {
                    _reconcileState.value = AsyncUiState.Error("Reconciliation returned an empty report.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Reconciliation timed out", e)
                _reconcileState.value = AsyncUiState.Error("Reconciliation timed out. Please retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Reconciliation failed", e)
                _reconcileState.value = AsyncUiState.Error(
                    e.localizedMessage ?: "Failed to reconcile payloads."
                )
            }
        }
    }

    fun emitMessage(message: String) {
        viewModelScope.launch {
            _snackbarEvents.emit(message)
        }
    }
}
