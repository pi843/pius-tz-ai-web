package com.example.data.firebase

import android.content.Context
import androidx.annotation.Keep
import com.example.R
import com.example.data.model.AdminAuditEntry
import com.example.data.model.ChatMessage
import com.example.data.model.MatchStatus
import com.example.data.model.PredictionLeg
import com.example.data.model.PredictionSlip
import com.example.data.model.SlipHorizon
import com.example.data.model.SlipOutcome
import com.example.data.model.SyncRunStatus
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

const val BOOTSTRAPPED_ADMIN_EMAIL = "kaphizimethodi@gmail.com"

@Keep
@IgnoreExtraProperties
data class FirestoreSlipDoc(
    @DocumentId val id: String = "",
    val visibility: String = "public",
    val userId: String = "",
    val horizonId: String = "24h",
    val targetOdds: String = "~3.00",
    val estimatedTotalOdds: String = "NEEDS_VERIFY",
    val oddsStatusTag: String = "[ESTIMATED ODDS — VERIFY ON BOOKMAKER]",
    val apiNotes: String = "",
    val outcome: String = "PENDING",
    val legs: List<Map<String, Any?>> = emptyList(),
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreAuditDoc(
    @DocumentId val id: String = "",
    val actorUid: String = "",
    val commandText: String = "",
    val parsedAction: String = "",
    val targetHorizon: String? = null,
    val targetMatch: String? = null,
    val status: String = "REJECTED",
    val reason: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreChatDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = "user",
    val text: String = "",
    val unverifiedAiTag: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreSyncStatusDoc(
    @DocumentId val id: String = "",
    val status: String = "IDLE",
    @ServerTimestamp val lastSyncAt: Timestamp? = null,
    val matchesProcessed: Long = 0L,
    val passedCount: Long = 0L,
    val skippedCount: Long = 0L,
    val triggerSource: String = "SCHEDULED_0600_EAT",
    val scheduleLabel: String = "06:00 EAT (Africa/Dar_es_Salaam)",
    val summaryNote: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

class FirestoreRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Google Sign-In required before accessing Firestore.")

    suspend fun checkIsAdmin(uid: String, email: String?, emailVerified: Boolean): Boolean {
        if (uid.isBlank()) return false
        if (emailVerified && email.equals(BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true)) {
            return true
        }
        return try {
            val snap = db.collection("admins").document(uid).get().await()
            snap.exists() && snap.getString("role") == "admin"
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "admins/$uid")
            false
        }
    }

    suspend fun syncUserProfile(
        uid: String,
        email: String,
        displayName: String,
        isAdmin: Boolean
    ): Result<Unit> {
        val docPath = "users/$uid"
        return try {
            val activeUid = requireUserId()
            require(activeUid == uid) { "UID mismatch" }
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "email" to email.take(200),
                        "displayName" to displayName.take(120).ifBlank { "Analyst" },
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val safeRole = if (isAdmin) "admin" else "user"
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "email" to email.take(200),
                        "displayName" to displayName.take(120).ifBlank { "Analyst" },
                        "role" to safeRole,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    fun observeSyncStatus(): Flow<SyncRunStatus> = flow {
        val path = "sync_status/daily"
        emitAll(
            db.collection("sync_status").document("daily")
                .snapshots()
                .map { snapshot ->
                    val doc = snapshot.toObject(
                        FirestoreSyncStatusDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    if (doc == null) {
                        SyncRunStatus(
                            status = "READ_ONLY",
                            scheduleLabel = "06:00 EAT (Africa/Dar_es_Salaam)",
                            summaryNote = "Scheduled daily cloud sync not deployed yet — showing read-only cached/status view.",
                            isFallbackReadOnly = true
                        )
                    } else {
                        SyncRunStatus(
                            status = doc.status.ifBlank { "READ_ONLY" },
                            lastSyncAtMillis = doc.lastSyncAt?.toDate()?.time,
                            matchesProcessed = doc.matchesProcessed.toInt(),
                            passedCount = doc.passedCount.toInt(),
                            skippedCount = doc.skippedCount.toInt(),
                            triggerSource = doc.triggerSource.ifBlank { "SCHEDULED_0600_EAT" },
                            scheduleLabel = doc.scheduleLabel.ifBlank { "06:00 EAT (Africa/Dar_es_Salaam)" },
                            summaryNote = doc.summaryNote,
                            isFallbackReadOnly = doc.status.equals("MISSING_FEED_KEYS", ignoreCase = true) ||
                                doc.status.equals("READ_ONLY", ignoreCase = true) ||
                                doc.status.equals("STANDBY", ignoreCase = true)
                        )
                    }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    handleFirestoreError(fsErr ?: error, OperationType.GET, path)
                    throw error
                }
        )
    }

    suspend fun writeSyncStatusByAdmin(meta: SyncRunStatus): Result<Unit> {
        val docRef = db.collection("sync_status").document("daily")
        return try {
            requireUserId()
            val payload = mapOf(
                "status" to meta.status,
                "lastSyncAt" to FieldValue.serverTimestamp(),
                "matchesProcessed" to meta.matchesProcessed.coerceIn(0, 1000).toLong(),
                "passedCount" to meta.passedCount.coerceIn(0, 1000).toLong(),
                "skippedCount" to meta.skippedCount.coerceIn(0, 1000).toLong(),
                "triggerSource" to meta.triggerSource.take(80),
                "scheduleLabel" to meta.scheduleLabel.take(100),
                "summaryNote" to meta.summaryNote.take(600),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    fun observePublicSlips(): Flow<List<PredictionSlip>> = flow {
        val path = "slips"
        emitAll(
            db.collection(path)
                .whereEqualTo("visibility", "public")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreSlipDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { it.toDomain(isSavedFlag = false) }
                        .sortedByDescending { it.createdAtMillis }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeUserSavedSlips(userId: String): Flow<List<PredictionSlip>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "users/$userId/saved_slips"
        emitAll(
            db.collection("users").document(userId).collection("saved_slips")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreSlipDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { it.toDomain(isSavedFlag = true) }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeUserChatMessages(userId: String): Flow<List<ChatMessage>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "users/$userId/chat_messages"
        emitAll(
            db.collection("users").document(userId).collection("chat_messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreChatDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map {
                        ChatMessage(
                            id = it.id,
                            role = it.role,
                            text = it.text,
                            timestampMillis = it.createdAt?.toDate()?.time ?: System.currentTimeMillis(),
                            hasUnverifiedAiTag = it.unverifiedAiTag
                        )
                    }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeAdminAuditLogs(): Flow<List<AdminAuditEntry>> = flow {
        val uid = requireUserId()
        val path = "admin_audit"
        emitAll(
            db.collection(path)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(50)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreAuditDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map {
                        AdminAuditEntry(
                            id = it.id,
                            actorUid = it.actorUid,
                            commandText = it.commandText,
                            parsedAction = it.parsedAction,
                            targetHorizon = it.targetHorizon.orEmpty(),
                            targetMatch = it.targetMatch.orEmpty(),
                            status = it.status,
                            reason = it.reason,
                            createdAtMillis = it.createdAt?.toDate()?.time ?: System.currentTimeMillis()
                        )
                    }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveUserSlip(slip: PredictionSlip): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/saved_slips"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeDocId(slip.id)
            val docRef = db.collection("users").document(uid).collection("saved_slips").document(safeId)
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "horizonId" to slip.horizon.id,
                "targetOdds" to slip.targetOdds.take(20).ifBlank { slip.horizon.targetOddsLabel },
                "estimatedTotalOdds" to slip.estimatedTotalOdds.take(40).ifBlank { "NEEDS_VERIFY" },
                "oddsStatusTag" to slip.oddsStatusTag.take(120).ifBlank { "[ESTIMATED ODDS — VERIFY ON BOOKMAKER]" },
                "apiNotes" to slip.apiNotes.take(2000),
                "outcome" to slip.outcome.name,
                "legs" to slip.legs.take(12).map { it.toFirestoreMap() },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteUserSlip(slipId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/saved_slips/$slipId"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeDocId(slipId)
            val docRef = db.collection("users").document(uid).collection("saved_slips").document(safeId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addChatMessage(message: ChatMessage): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/chat_messages"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeDocId(message.id)
            val docRef = db.collection("users").document(uid).collection("chat_messages").document(safeId)
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "role" to if (message.role == "model") "model" else "user",
                "text" to message.text.take(12000).ifBlank { "." },
                "unverifiedAiTag" to message.hasUnverifiedAiTag,
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun clearUserChatMessages(userId: String): Result<Unit> {
        val path = "users/$userId/chat_messages"
        return try {
            val uid = requireUserId()
            require(uid == userId) { "UID mismatch" }
            val snap = db.collection("users").document(uid).collection("chat_messages").get().await()
            val batch = db.batch()
            snap.documents.forEach { batch.delete(it.reference) }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // Admin-command-only mutation on /slips/{slipId}
    suspend fun upsertSharedSlipByAdmin(slip: PredictionSlip, isExisting: Boolean): Result<Unit> {
        val safeId = sanitizeDocId(slip.id)
        val docRef = db.collection("slips").document(safeId)
        return try {
            val uid = requireUserId()
            if (isExisting) {
                val updatePayload = mapOf(
                    "horizonId" to slip.horizon.id,
                    "targetOdds" to slip.targetOdds.take(20).ifBlank { slip.horizon.targetOddsLabel },
                    "estimatedTotalOdds" to slip.estimatedTotalOdds.take(40).ifBlank { "NEEDS_VERIFY" },
                    "oddsStatusTag" to slip.oddsStatusTag.take(120).ifBlank { "[ESTIMATED ODDS — VERIFY ON BOOKMAKER]" },
                    "apiNotes" to slip.apiNotes.take(2000),
                    "outcome" to slip.outcome.name,
                    "legs" to slip.legs.take(12).map { it.toFirestoreMap() },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updatePayload).await()
            } else {
                val createPayload = mapOf(
                    "visibility" to "public",
                    "horizonId" to slip.horizon.id,
                    "targetOdds" to slip.targetOdds.take(20).ifBlank { slip.horizon.targetOddsLabel },
                    "estimatedTotalOdds" to slip.estimatedTotalOdds.take(40).ifBlank { "NEEDS_VERIFY" },
                    "oddsStatusTag" to slip.oddsStatusTag.take(120).ifBlank { "[ESTIMATED ODDS — VERIFY ON BOOKMAKER]" },
                    "apiNotes" to slip.apiNotes.take(2000),
                    "outcome" to slip.outcome.name,
                    "legs" to slip.legs.take(12).map { it.toFirestoreMap() },
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(createPayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isExisting) OperationType.UPDATE else OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun appendAdminAudit(entry: AdminAuditEntry): Result<Unit> {
        val safeId = sanitizeDocId(entry.id)
        val docRef = db.collection("admin_audit").document(safeId)
        return try {
            val uid = requireUserId()
            val rawMap = mutableMapOf<String, Any?>(
                "actorUid" to uid,
                "commandText" to entry.commandText.take(1000).ifBlank { "empty" },
                "parsedAction" to entry.parsedAction.take(60).ifBlank { "REJECT" },
                "status" to if (entry.status == "EXECUTED") "EXECUTED" else "REJECTED",
                "reason" to entry.reason.take(600).ifBlank { "Processed" },
                "createdAt" to FieldValue.serverTimestamp()
            )
            if (entry.targetHorizon.isNotBlank()) rawMap["targetHorizon"] = entry.targetHorizon.take(20)
            if (entry.targetMatch.isNotBlank()) rawMap["targetMatch"] = entry.targetMatch.take(160)

            docRef.set(rawMap.filterValues { it != null }).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    private fun sanitizeDocId(raw: String): String {
        val cleaned = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "").take(100)
        return cleaned.ifBlank { UUID.randomUUID().toString() }
    }

    private fun PredictionLeg.toFirestoreMap(): Map<String, Any> = mapOf(
        "match" to match.take(160),
        "league" to league.take(120),
        "market" to market.take(80),
        "estOdds" to estOdds.take(24),
        "estProbability" to estProbability.take(24),
        "apiSource" to apiSource.take(80),
        "rationale" to rationale.take(400),
        "status" to status.take(40),
        "matchStatus" to matchStatus.name,
        "inConfidenceBand" to inConfidenceBand,
        "kickoffWindow" to kickoffWindow.take(80),
        "finalScore" to finalScore.take(24),
        "postMortemNote" to postMortemNote.take(300)
    )

    private fun FirestoreSlipDoc.toDomain(isSavedFlag: Boolean): PredictionSlip = PredictionSlip(
        id = id,
        horizon = SlipHorizon.fromId(horizonId),
        targetOdds = targetOdds,
        estimatedTotalOdds = estimatedTotalOdds,
        oddsStatusTag = oddsStatusTag,
        apiNotes = apiNotes,
        legs = legs.map { raw ->
            PredictionLeg(
                match = raw["match"] as? String ?: "Match TBD",
                league = raw["league"] as? String ?: "MISSING_API_FIELD",
                market = raw["market"] as? String ?: "SKIP / DATA NEEDED",
                estOdds = raw["estOdds"] as? String ?: "N/A",
                estProbability = raw["estProbability"] as? String ?: "N/A",
                apiSource = raw["apiSource"] as? String ?: "MISSING_API_FIELD",
                rationale = raw["rationale"] as? String ?: "",
                status = raw["status"] as? String ?: "VERIFIED",
                inConfidenceBand = raw["inConfidenceBand"] as? Boolean ?: false,
                kickoffWindow = raw["kickoffWindow"] as? String ?: "MISSING_API_FIELD",
                matchStatus = MatchStatus.fromRaw(raw["matchStatus"] as? String),
                finalScore = raw["finalScore"] as? String ?: "",
                postMortemNote = raw["postMortemNote"] as? String ?: ""
            )
        },
        createdAtMillis = createdAt?.toDate()?.time ?: System.currentTimeMillis(),
        isSaved = isSavedFlag,
        outcome = SlipOutcome.fromRaw(outcome)
    )
}
