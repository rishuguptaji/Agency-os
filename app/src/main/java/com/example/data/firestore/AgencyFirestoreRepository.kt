package com.example.data.firestore

import android.content.Context
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest
import java.util.Date

const val BOOTSTRAP_OWNER_EMAIL = "rishuguptaji876@gmail.com"

fun sha256EmailKey(email: String): String {
    val digest = MessageDigest.getInstance("SHA-256")
        .digest(email.trim().lowercase().toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
}

class AgencyFirestoreRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        }
        return uid
    }

    private fun requireActorEmail(): String =
        auth.currentUser?.email?.trim()?.lowercase().orEmpty().ifBlank { "unknown@agency.local" }

    private suspend fun writeAuditLogBestEffort(
        action: String,
        targetType: String,
        targetId: String,
        summary: String
    ) {
        try {
            val uid = auth.currentUser?.uid ?: return
            val docRef = db.collection("audit_logs").document()
            docRef.set(
                mapOf(
                    "actorUid" to uid,
                    "actorEmail" to requireActorEmail(),
                    "action" to action.take(80),
                    "targetType" to targetType.take(60),
                    "targetId" to targetId.take(128),
                    "summary" to summary.take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "audit_logs")
        }
    }

    /**
     * Fetches /users/{uid}. If absent:
     * 1. Bootstraps the single Owner doc when verified email matches BOOTSTRAP_OWNER_EMAIL.
     * 2. Otherwise checks /invitations/{sha256(email)} and atomically claims a pending invite.
     * Never self-creates accounts for arbitrary uninvited users.
     */
    suspend fun fetchOrBootstrapOwnerProfile(defaultLocale: String): Result<UserProfileDoc?> {
        var docPath = "users/unknown"
        return try {
            val user = auth.currentUser
                ?: return Result.failure(IllegalStateException("User is not signed in."))
            val uid = user.uid
            val email = user.email?.trim()?.lowercase().orEmpty()
            docPath = "users/$uid"
            val docRef = db.collection("users").document(uid)

            val snapshot = docRef.get().await()
            if (snapshot.exists()) {
                return Result.success(
                    snapshot.toObject(
                        UserProfileDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                )
            }

            val safeLocale = if (defaultLocale == "hi") "hi" else "en"
            val displayName = user.displayName?.trim().takeUnless { it.isNullOrBlank() }
                ?: email.substringBefore("@").ifBlank { "Agency User" }

            if (user.isEmailVerified && email == BOOTSTRAP_OWNER_EMAIL) {
                val payload = mapOf(
                    "userId" to uid,
                    "email" to email,
                    "displayName" to displayName.take(120),
                    "preferredLocale" to safeLocale,
                    "role" to "owner",
                    "status" to "active",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                val created = docRef.get().await()
                return Result.success(
                    created.toObject(
                        UserProfileDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                )
            }

            // Try claiming a matching verified pending invitation (zero email enumeration).
            if (user.isEmailVerified && email.isNotBlank()) {
                val inviteId = sha256EmailKey(email)
                val inviteRef = db.collection("invitations").document(inviteId)
                val inviteSnap = try {
                    inviteRef.get().await()
                } catch (e: FirebaseFirestoreException) {
                    if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) null else throw e
                }
                if (inviteSnap != null && inviteSnap.exists()) {
                    val invite = inviteSnap.toObject(InvitationDoc::class.java)
                    val notExpired = invite?.expiresAt?.toDate()?.after(Date()) == true
                    if (invite != null && invite.status == "pending" && invite.role != "owner" && notExpired) {
                        val batch = db.batch()
                        batch.set(
                            docRef,
                            mapOf(
                                "userId" to uid,
                                "email" to email,
                                "displayName" to (invite.displayName.ifBlank { displayName }).take(120),
                                "preferredLocale" to safeLocale,
                                "role" to invite.role,
                                "status" to "active",
                                "inviteId" to inviteId,
                                "invitedByUid" to invite.invitedByUid,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        batch.update(
                            inviteRef,
                            mapOf(
                                "status" to "accepted",
                                "acceptedByUid" to uid,
                                "acceptedAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        batch.commit().await()
                        val claimed = docRef.get().await()
                        return Result.success(
                            claimed.toObject(
                                UserProfileDoc::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                            )
                        )
                    }
                }
            }

            Result.success(null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docPath)
            Result.failure(e)
        }
    }

    /** Real-time listener on /users/{uid} for instant account deactivation lockout. */
    fun observeUserProfile(uid: String): Flow<UserProfileDoc?> = flow {
        require(uid.isNotBlank())
        emitAll(
            db.collection("users").document(uid).snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(
                        UserProfileDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    emit(null)
                }
        )
    }

    suspend fun updatePreferredLocale(locale: String): Result<Unit> {
        var docPath = "users/unknown"
        return try {
            val uid = requireUserId()
            val safeLocale = if (locale == "hi") "hi" else "en"
            docPath = "users/$uid"
            db.collection("users").document(uid)
                .update(
                    mapOf(
                        "preferredLocale" to safeLocale,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // ------------------------------------------------------------------
    // Phase 1: Users, Invitations, Role Assignment, Deactivation, Audit
    // ------------------------------------------------------------------
    fun observeAllUsers(): Flow<List<UserProfileDoc>> = flow {
        emitAll(
            db.collection("users")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(UserProfileDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        )
    }

    fun observeInvitations(): Flow<List<InvitationDoc>> = flow {
        emitAll(
            db.collection("invitations")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(InvitationDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        )
    }

    fun observeAuditLogs(limit: Long = 50L): Flow<List<AuditLogDoc>> = flow {
        emitAll(
            db.collection("audit_logs")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(limit)
                .snapshots()
                .map { it.toObjects(AuditLogDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        )
    }

    suspend fun createInvitation(
        email: String,
        displayName: String,
        role: String,
        expiryDays: Int
    ): Result<Unit> {
        val normalized = email.trim().lowercase()
        val inviteId = sha256EmailKey(normalized)
        return try {
            val actorUid = requireUserId()
            val actorEmail = requireActorEmail()
            val safeExpiry = expiryDays.coerceIn(1, 30)
            val expiresAt = Timestamp(Date(System.currentTimeMillis() + safeExpiry * 86_400_000L))
            val docRef = db.collection("invitations").document(inviteId)
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "displayName" to displayName.trim().take(120),
                        "role" to role,
                        "status" to "pending",
                        "invitedByUid" to actorUid,
                        "invitedByEmail" to actorEmail,
                        "expiresAt" to expiresAt,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "email" to normalized,
                        "displayName" to displayName.trim().take(120),
                        "role" to role,
                        "status" to "pending",
                        "invitedByUid" to actorUid,
                        "invitedByEmail" to actorEmail,
                        "expiresAt" to expiresAt,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            writeAuditLogBestEffort(
                action = "USER_INVITED",
                targetType = "invitation",
                targetId = inviteId,
                summary = "Invited $normalized as $role"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "invitations/$inviteId")
            Result.failure(e)
        }
    }

    suspend fun revokeInvitation(inviteId: String, email: String): Result<Unit> = try {
        requireUserId()
        db.collection("invitations").document(inviteId)
            .update(
                mapOf(
                    "status" to "revoked",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
        writeAuditLogBestEffort(
            action = "INVITATION_REVOKED",
            targetType = "invitation",
            targetId = inviteId,
            summary = "Revoked invitation for $email"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "invitations/$inviteId")
        Result.failure(e)
    }

    suspend fun updateUserRole(
        targetUserId: String,
        targetEmail: String,
        oldRole: String,
        newRole: String
    ): Result<Unit> = try {
        requireUserId()
        db.collection("users").document(targetUserId)
            .update(
                mapOf(
                    "role" to newRole,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            .await()
        writeAuditLogBestEffort(
            action = "USER_ROLE_CHANGED",
            targetType = "user_profile",
            targetId = targetUserId,
            summary = "Changed $targetEmail role from $oldRole to $newRole"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "users/$targetUserId")
        Result.failure(e)
    }

    suspend fun setUserActiveStatus(
        targetUserId: String,
        targetEmail: String,
        active: Boolean
    ): Result<Unit> = try {
        requireUserId()
        val newStatus = if (active) "active" else "suspended"
        val updates = mapOf(
            "status" to newStatus,
            "deactivatedAt" to if (active) null else FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        db.collection("users").document(targetUserId).update(updates).await()
        writeAuditLogBestEffort(
            action = if (active) "USER_REACTIVATED" else "USER_DEACTIVATED",
            targetType = "user_profile",
            targetId = targetUserId,
            summary = "${if (active) "Reactivated" else "Deactivated"} $targetEmail"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "users/$targetUserId")
        Result.failure(e)
    }

    // ------------------------------------------------------------------
    // Phase 1: Role-segregated Agency Settings (general / finance / security)
    // ------------------------------------------------------------------
    fun observeGeneralSettings(): Flow<AgencyGeneralSettingsDoc?> = flow {
        emitAll(
            db.collection("agency_settings").document("general").snapshots()
                .map { if (!it.exists()) null else it.toObject(AgencyGeneralSettingsDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        )
    }

    fun observeFinanceSettings(): Flow<AgencyFinanceSettingsDoc?> = flow {
        emitAll(
            db.collection("agency_settings").document("finance").snapshots()
                .map { if (!it.exists()) null else it.toObject(AgencyFinanceSettingsDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        )
    }

    fun observeSecuritySettings(): Flow<AgencySecuritySettingsDoc?> = flow {
        emitAll(
            db.collection("agency_settings").document("security").snapshots()
                .map { if (!it.exists()) null else it.toObject(AgencySecuritySettingsDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        )
    }

    suspend fun saveGeneralSettings(doc: AgencyGeneralSettingsDoc): Result<Unit> = try {
        val uid = requireUserId()
        val payload = mapOf(
            "agencyName" to doc.agencyName.trim().take(120),
            "logoUrl" to doc.logoUrl.trim().take(512),
            "address" to doc.address.trim().take(400),
            "stateName" to doc.stateName.trim().take(80),
            "stateCode" to doc.stateCode.trim().take(2),
            "contactEmail" to doc.contactEmail.trim().take(254),
            "contactPhone" to doc.contactPhone.trim().take(32),
            "website" to doc.website.trim().take(512),
            "timezone" to doc.timezone.trim().ifBlank { "Asia/Kolkata" }.take(64),
            "defaultLanguage" to if (doc.defaultLanguage == "hi") "hi" else "en",
            "workingDays" to doc.workingDays.distinct().take(7),
            "workStartTime" to doc.workStartTime.trim(),
            "workEndTime" to doc.workEndTime.trim(),
            "updatedByUid" to uid,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        db.collection("agency_settings").document("general").set(payload).await()
        writeAuditLogBestEffort(
            action = "AGENCY_SETTINGS_UPDATED",
            targetType = "agency_settings",
            targetId = "general",
            summary = "Updated general agency settings for ${doc.agencyName.trim()}"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "agency_settings/general")
        Result.failure(e)
    }

    suspend fun saveFinanceSettings(doc: AgencyFinanceSettingsDoc): Result<Unit> = try {
        val uid = requireUserId()
        val payload = mapOf(
            "currency" to doc.currency.trim().uppercase(),
            "gstin" to doc.gstin.trim().uppercase().take(20),
            "invoicePrefix" to doc.invoicePrefix.trim().uppercase().take(12),
            "fiscalYearStartMonth" to doc.fiscalYearStartMonth.coerceIn(1L, 12L),
            "defaultGstRateBps" to doc.defaultGstRateBps.coerceIn(0L, 10000L),
            "paymentTermsDays" to doc.paymentTermsDays.coerceIn(0L, 365L),
            "bankDetailsNote" to doc.bankDetailsNote.trim().take(500),
            "updatedByUid" to uid,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        db.collection("agency_settings").document("finance").set(payload).await()
        writeAuditLogBestEffort(
            action = "FINANCE_SETTINGS_UPDATED",
            targetType = "finance_settings",
            targetId = "finance",
            summary = "Updated finance settings (${doc.currency}, prefix ${doc.invoicePrefix})"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "agency_settings/finance")
        Result.failure(e)
    }

    suspend fun saveSecuritySettings(doc: AgencySecuritySettingsDoc): Result<Unit> = try {
        val uid = requireUserId()
        val payload = mapOf(
            "sessionTimeoutMinutes" to doc.sessionTimeoutMinutes.coerceIn(5L, 1440L),
            "requireMfaForAdmins" to doc.requireMfaForAdmins,
            "passwordMinLength" to doc.passwordMinLength.coerceIn(8L, 64L),
            "inviteExpiryDays" to doc.inviteExpiryDays.coerceIn(1L, 30L),
            "enforceVerifiedEmail" to doc.enforceVerifiedEmail,
            "updatedByUid" to uid,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        db.collection("agency_settings").document("security").set(payload).await()
        writeAuditLogBestEffort(
            action = "SECURITY_SETTINGS_UPDATED",
            targetType = "security_settings",
            targetId = "security",
            summary = "Updated security settings (timeout ${doc.sessionTimeoutMinutes}m, MFA=${doc.requireMfaForAdmins})"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "agency_settings/security")
        Result.failure(e)
    }

    // ------------------------------------------------------------------
    // AI High-Thinking Advisor Sessions (per-user isolated)
    // ------------------------------------------------------------------
    fun observeAiSessions(uid: String): Flow<List<AiSessionDoc>> = flow {
        require(uid.isNotBlank()) { "Authenticated UID required to observe AI sessions." }
        val path = "users/$uid/ai_sessions"
        emitAll(
            db.collection("users")
                .document(uid)
                .collection("ai_sessions")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AiSessionDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveAiSession(
        prompt: String,
        response: String,
        modelName: String,
        thinkingLevel: String
    ): Result<Unit> {
        var docPath = "users/unknown/ai_sessions"
        return try {
            val uid = requireUserId()
            val trimmedPrompt = prompt.trim().take(4000)
            val trimmedResponse = response.trim().take(32000)
            require(trimmedPrompt.isNotEmpty()) { "Prompt cannot be empty." }
            require(trimmedResponse.isNotEmpty()) { "Response cannot be empty." }

            val validThinking = if (thinkingLevel in setOf("HIGH", "LOW", "MINIMAL")) {
                thinkingLevel
            } else {
                "HIGH"
            }

            val docRef = db.collection("users")
                .document(uid)
                .collection("ai_sessions")
                .document()
            docPath = docRef.path

            val payload = mapOf(
                "userId" to uid,
                "prompt" to trimmedPrompt,
                "response" to trimmedResponse,
                "modelName" to modelName.take(80),
                "thinkingLevel" to validThinking,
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

    suspend fun deleteAiSession(sessionId: String): Result<Unit> {
        var docPath = "users/unknown/ai_sessions/$sessionId"
        return try {
            val uid = requireUserId()
            require(sessionId.isNotBlank()) { "Session ID must not be blank." }
            val docRef = db.collection("users")
                .document(uid)
                .collection("ai_sessions")
                .document(sessionId)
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

    // ------------------------------------------------------------------
    // Phase 2: Leads, Pipeline, Atomic Won-Lead Conversion, Clients
    // ------------------------------------------------------------------
    private fun normalizePhoneDigits(raw: String): String =
        raw.filter { it.isDigit() }.let { digits ->
            if (digits.length > 10 && digits.startsWith("91")) digits.takeLast(10) else digits
        }

    private fun isValidHttpsUrl(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.length > 512) return false
        return trimmed.matches(Regex("^https://\\S+$", RegexOption.IGNORE_CASE))
    }

    private fun formatClientCode(num: Long): String =
        "CLT-${num.toString().padStart(4, '0')}"

    fun observeLeads(currentUserId: String, currentUserRole: String): Flow<List<LeadDoc>> = flow {
        val query = when (currentUserRole) {
            "employee" -> db.collection("leads").whereEqualTo("assigneeUid", currentUserId)
            "owner", "administrator", "project_manager" -> db.collection("leads")
            else -> {
                emit(emptyList())
                return@flow
            }
        }
        emitAll(
            query.snapshots().map { snap ->
                snap.toObjects(LeadDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt?.toDate()?.time ?: it.createdAt?.toDate()?.time ?: 0L }
            }
        )
    }

    fun observeClients(currentUserId: String, currentUserRole: String): Flow<List<ClientDoc>> = flow {
        val query = when (currentUserRole) {
            "employee" -> db.collection("clients").whereEqualTo("accountManagerUid", currentUserId)
            "owner", "administrator", "project_manager", "accountant" -> db.collection("clients")
            else -> {
                emit(emptyList())
                return@flow
            }
        }
        emitAll(
            query.snapshots().map { snap ->
                snap.toObjects(ClientDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt?.toDate()?.time ?: it.createdAt?.toDate()?.time ?: 0L }
            }
        )
    }

    fun observeLeadActivities(leadId: String): Flow<List<CrmActivityDoc>> = flow {
        emitAll(
            db.collection("leads").document(leadId).collection("activities")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(CrmActivityDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        )
    }

    fun observeClientActivities(clientId: String): Flow<List<CrmActivityDoc>> = flow {
        emitAll(
            db.collection("clients").document(clientId).collection("activities")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(CrmActivityDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        )
    }

    fun observeClientDocuments(clientId: String): Flow<List<ClientDocumentMetaDoc>> = flow {
        emitAll(
            db.collection("clients").document(clientId).collection("documents")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(ClientDocumentMetaDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        )
    }

    suspend fun createLead(
        lead: LeadDoc,
        currentUserRole: String,
        currentUserName: String
    ): Result<String> = try {
        val uid = requireUserId()
        val name = lead.name.trim().take(120)
        require(name.isNotEmpty()) { "Lead name is required." }
        require(lead.estimatedValuePaise >= 0L) { "Estimated value cannot be negative." }
        val stage = LeadStage.fromWire(lead.stage)
        val lostReason = lead.lostReason.trim().take(500)
        require(stage != LeadStage.LOST || lostReason.isNotEmpty()) {
            "A lost reason is required when marking a lead as Lost."
        }
        val effectiveAssigneeUid = if (currentUserRole == "employee") uid else lead.assigneeUid.trim().take(128)
        val effectiveAssigneeName = if (currentUserRole == "employee") {
            currentUserName.ifBlank { requireActorEmail() }.take(120)
        } else {
            lead.assigneeName.trim().take(120)
        }

        val docRef = db.collection("leads").document()
        docRef.set(
            mapOf(
                "name" to name,
                "company" to lead.company.trim().take(120),
                "phone" to lead.phone.trim().take(32),
                "email" to lead.email.trim().lowercase().take(254),
                "source" to lead.source.trim().take(60),
                "service" to lead.service.trim().take(100),
                "estimatedValuePaise" to lead.estimatedValuePaise,
                "assigneeUid" to effectiveAssigneeUid,
                "assigneeName" to effectiveAssigneeName,
                "followUpDate" to lead.followUpDate.trim().take(32),
                "notes" to lead.notes.trim().take(4000),
                "stage" to stage.wire,
                "lostReason" to if (stage == LeadStage.LOST) lostReason else "",
                "convertedClientId" to "",
                "isArchived" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        addLeadActivity(docRef.id, "lead_created", "Created lead $name (${stage.wire})")
        if (currentUserRole == "owner" || currentUserRole == "administrator") {
            writeAuditLogBestEffort("LEAD_CREATED", "lead", docRef.id, "Created lead $name")
        }
        Result.success(docRef.id)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "leads")
        Result.failure(e)
    }

    suspend fun updateLead(lead: LeadDoc, currentUserRole: String): Result<Unit> = try {
        requireUserId()
        require(lead.id.isNotBlank()) { "Lead ID is required." }
        val name = lead.name.trim().take(120)
        require(name.isNotEmpty()) { "Lead name is required." }
        require(lead.estimatedValuePaise >= 0L) { "Estimated value cannot be negative." }
        val stage = LeadStage.fromWire(lead.stage)
        val lostReason = lead.lostReason.trim().take(500)
        require(stage != LeadStage.LOST || lostReason.isNotEmpty()) {
            "A lost reason is required when marking a lead as Lost."
        }
        val updates = mutableMapOf<String, Any>(
            "name" to name,
            "company" to lead.company.trim().take(120),
            "phone" to lead.phone.trim().take(32),
            "email" to lead.email.trim().lowercase().take(254),
            "source" to lead.source.trim().take(60),
            "service" to lead.service.trim().take(100),
            "estimatedValuePaise" to lead.estimatedValuePaise,
            "followUpDate" to lead.followUpDate.trim().take(32),
            "notes" to lead.notes.trim().take(4000),
            "stage" to stage.wire,
            "lostReason" to if (stage == LeadStage.LOST) lostReason else "",
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (currentUserRole == "owner" || currentUserRole == "administrator") {
            updates["assigneeUid"] = lead.assigneeUid.trim().take(128)
            updates["assigneeName"] = lead.assigneeName.trim().take(120)
        }
        db.collection("leads").document(lead.id).update(updates).await()
        addLeadActivity(lead.id, "lead_updated", "Updated lead details")
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "leads/${lead.id}")
        Result.failure(e)
    }

    suspend fun changeLeadStage(
        leadId: String,
        newStage: LeadStage,
        lostReason: String,
        leadName: String
    ): Result<Unit> = try {
        requireUserId()
        val reason = lostReason.trim().take(500)
        require(newStage != LeadStage.LOST || reason.isNotEmpty()) {
            "A lost reason is required when marking a lead as Lost."
        }
        db.collection("leads").document(leadId).update(
            mapOf(
                "stage" to newStage.wire,
                "lostReason" to if (newStage == LeadStage.LOST) reason else "",
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        val note = if (newStage == LeadStage.LOST) {
            "Moved $leadName to Lost: $reason"
        } else {
            "Moved $leadName to ${newStage.wire}"
        }
        addLeadActivity(leadId, "stage_changed", note)
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "leads/$leadId")
        Result.failure(e)
    }

    suspend fun setLeadArchived(leadId: String, archived: Boolean, leadName: String): Result<Unit> = try {
        requireUserId()
        db.collection("leads").document(leadId).update(
            mapOf(
                "isArchived" to archived,
                "archivedAt" to if (archived) FieldValue.serverTimestamp() else null,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        addLeadActivity(
            leadId,
            if (archived) "lead_archived" else "lead_restored",
            "${if (archived) "Archived" else "Restored"} lead $leadName"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "leads/$leadId")
        Result.failure(e)
    }

    suspend fun addLeadActivity(leadId: String, type: String, note: String): Result<Unit> = try {
        val uid = requireUserId()
        val trimmed = note.trim().take(1000)
        require(trimmed.isNotEmpty()) { "Activity note cannot be empty." }
        db.collection("leads").document(leadId).collection("activities").document()
            .set(
                mapOf(
                    "actorUid" to uid,
                    "actorEmail" to requireActorEmail(),
                    "type" to type.trim().ifBlank { "note" }.take(60),
                    "note" to trimmed,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "leads/$leadId/activities")
        Result.failure(e)
    }

    /**
     * Atomically converts a Won lead into a Client in a single Firestore transaction.
     * - Converting the same lead twice returns the existing client (alreadyConverted = true).
     * - Matching normalized email or phone reuses/links the existing client (reusedExisting = true).
     * - Otherwise allocates the next sequential CLT-XXXX code from /counters/client_code.
     */
    suspend fun convertWonLeadToClient(leadId: String): Result<LeadConversionOutcome> = try {
        requireUserId()
        val leadRef = db.collection("leads").document(leadId)
        val counterRef = db.collection("counters").document("client_code")

        val outcome = db.runTransaction { tx ->
            val leadSnap = tx.get(leadRef)
            if (!leadSnap.exists()) {
                throw IllegalStateException("Lead no longer exists.")
            }
            val lead = leadSnap.toObject(LeadDoc::class.java)
                ?: throw IllegalStateException("Could not read lead data.")

            if (lead.convertedClientId.isNotBlank()) {
                val existingClient = tx.get(db.collection("clients").document(lead.convertedClientId))
                val code = existingClient.getString("clientCode").orEmpty()
                return@runTransaction LeadConversionOutcome(
                    clientId = lead.convertedClientId,
                    clientCode = code,
                    reusedExisting = true,
                    alreadyConverted = true
                )
            }

            if (lead.stage != LeadStage.WON.wire) {
                throw IllegalStateException("Only leads in the Won stage can be converted to clients.")
            }

            val normEmail = lead.email.trim().lowercase()
            val phoneDigits = normalizePhoneDigits(lead.phone)
            val emailKeyRef = if (normEmail.isNotEmpty()) {
                db.collection("client_keys").document("email_${sha256EmailKey(normEmail)}")
            } else null
            val phoneKeyRef = if (phoneDigits.length >= 7) {
                db.collection("client_keys").document("phone_${sha256EmailKey(phoneDigits)}")
            } else null

            // All reads MUST happen before any writes in a Firestore transaction.
            val emailKeySnap = emailKeyRef?.let { tx.get(it) }
            val phoneKeySnap = phoneKeyRef?.let { tx.get(it) }
            val matchedClientId = emailKeySnap?.takeIf { it.exists() }?.getString("clientId")
                ?: phoneKeySnap?.takeIf { it.exists() }?.getString("clientId")

            if (!matchedClientId.isNullOrBlank()) {
                val existingClientRef = db.collection("clients").document(matchedClientId)
                val existingClientSnap = tx.get(existingClientRef)
                val existingCode = existingClientSnap.getString("clientCode").orEmpty()

                if (emailKeyRef != null && emailKeySnap?.exists() != true) {
                    tx.set(
                        emailKeyRef,
                        mapOf(
                            "clientId" to matchedClientId,
                            "kind" to "email",
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                if (phoneKeyRef != null && phoneKeySnap?.exists() != true) {
                    tx.set(
                        phoneKeyRef,
                        mapOf(
                            "clientId" to matchedClientId,
                            "kind" to "phone",
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                tx.update(
                    leadRef,
                    mapOf(
                        "convertedClientId" to matchedClientId,
                        "convertedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                return@runTransaction LeadConversionOutcome(
                    clientId = matchedClientId,
                    clientCode = existingCode,
                    reusedExisting = true,
                    alreadyConverted = false
                )
            }

            val counterSnap = tx.get(counterRef)
            val currentNext = if (counterSnap.exists()) counterSnap.getLong("nextValue") ?: 1L else 1L
            val clientCode = formatClientCode(currentNext)
            val newClientRef = db.collection("clients").document()

            if (counterSnap.exists()) {
                tx.update(
                    counterRef,
                    mapOf(
                        "nextValue" to (currentNext + 1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                tx.set(
                    counterRef,
                    mapOf(
                        "nextValue" to (currentNext + 1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            tx.set(
                newClientRef,
                mapOf(
                    "clientCode" to clientCode,
                    "name" to lead.name.trim().take(120),
                    "company" to lead.company.trim().take(120),
                    "email" to normEmail.take(254),
                    "phone" to lead.phone.trim().take(32),
                    "address" to "",
                    "state" to "",
                    "gstin" to "",
                    "category" to lead.service.trim().take(60),
                    "accountManagerUid" to lead.assigneeUid.trim().take(128),
                    "accountManagerName" to lead.assigneeName.trim().take(120),
                    "status" to "active",
                    "notes" to lead.notes.trim().take(4000),
                    "sourceLeadId" to leadId,
                    "isArchived" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            emailKeyRef?.let {
                tx.set(
                    it,
                    mapOf(
                        "clientId" to newClientRef.id,
                        "kind" to "email",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            phoneKeyRef?.let {
                tx.set(
                    it,
                    mapOf(
                        "clientId" to newClientRef.id,
                        "kind" to "phone",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            tx.update(
                leadRef,
                mapOf(
                    "convertedClientId" to newClientRef.id,
                    "convertedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            LeadConversionOutcome(
                clientId = newClientRef.id,
                clientCode = clientCode,
                reusedExisting = false,
                alreadyConverted = false
            )
        }.await()

        if (!outcome.alreadyConverted) {
            val message = if (outcome.reusedExisting) {
                "Linked won lead to existing client ${outcome.clientCode.ifBlank { outcome.clientId }}"
            } else {
                "Converted won lead to new client ${outcome.clientCode}"
            }
            addLeadActivity(leadId, "lead_converted", message)
            addClientActivity(outcome.clientId, "lead_linked", message)
            writeAuditLogBestEffort("LEAD_CONVERTED", "client", outcome.clientId, message)
        }
        Result.success(outcome)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "leads/$leadId/convert")
        Result.failure(e)
    }

    suspend fun createClient(client: ClientDoc): Result<String> = try {
        requireUserId()
        val name = client.name.trim().take(120)
        require(name.isNotEmpty()) { "Client name is required." }
        val normEmail = client.email.trim().lowercase().take(254)
        val phoneDigits = normalizePhoneDigits(client.phone)
        val counterRef = db.collection("counters").document("client_code")
        val emailKeyRef = if (normEmail.isNotEmpty()) {
            db.collection("client_keys").document("email_${sha256EmailKey(normEmail)}")
        } else null
        val phoneKeyRef = if (phoneDigits.length >= 7) {
            db.collection("client_keys").document("phone_${sha256EmailKey(phoneDigits)}")
        } else null

        val newId = db.runTransaction { tx ->
            val emailSnap = emailKeyRef?.let { tx.get(it) }
            val phoneSnap = phoneKeyRef?.let { tx.get(it) }
            if (emailSnap?.exists() == true || phoneSnap?.exists() == true) {
                throw IllegalStateException("A client with this email or phone already exists.")
            }
            val counterSnap = tx.get(counterRef)
            val nextNum = if (counterSnap.exists()) counterSnap.getLong("nextValue") ?: 1L else 1L
            val clientCode = formatClientCode(nextNum)
            val clientRef = db.collection("clients").document()

            if (counterSnap.exists()) {
                tx.update(counterRef, mapOf("nextValue" to (nextNum + 1L), "updatedAt" to FieldValue.serverTimestamp()))
            } else {
                tx.set(counterRef, mapOf("nextValue" to (nextNum + 1L), "updatedAt" to FieldValue.serverTimestamp()))
            }

            tx.set(
                clientRef,
                mapOf(
                    "clientCode" to clientCode,
                    "name" to name,
                    "company" to client.company.trim().take(120),
                    "email" to normEmail,
                    "phone" to client.phone.trim().take(32),
                    "address" to client.address.trim().take(400),
                    "state" to client.state.trim().take(80),
                    "gstin" to client.gstin.trim().uppercase().take(20),
                    "category" to client.category.trim().take(60),
                    "accountManagerUid" to client.accountManagerUid.trim().take(128),
                    "accountManagerName" to client.accountManagerName.trim().take(120),
                    "status" to if (client.status in setOf("active", "inactive", "archived")) client.status else "active",
                    "notes" to client.notes.trim().take(4000),
                    "sourceLeadId" to "",
                    "isArchived" to (client.status == "archived"),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            emailKeyRef?.let {
                tx.set(it, mapOf("clientId" to clientRef.id, "kind" to "email", "createdAt" to FieldValue.serverTimestamp()))
            }
            phoneKeyRef?.let {
                tx.set(it, mapOf("clientId" to clientRef.id, "kind" to "phone", "createdAt" to FieldValue.serverTimestamp()))
            }
            clientRef.id
        }.await()

        addClientActivity(newId, "client_created", "Created client $name")
        writeAuditLogBestEffort("CLIENT_CREATED", "client", newId, "Created client $name")
        Result.success(newId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "clients")
        Result.failure(e)
    }

    suspend fun updateClient(client: ClientDoc): Result<Unit> = try {
        requireUserId()
        require(client.id.isNotBlank()) { "Client ID is required." }
        val name = client.name.trim().take(120)
        require(name.isNotEmpty()) { "Client name is required." }
        val safeStatus = if (client.status in setOf("active", "inactive", "archived")) client.status else "active"
        db.collection("clients").document(client.id).update(
            mapOf(
                "name" to name,
                "company" to client.company.trim().take(120),
                "email" to client.email.trim().lowercase().take(254),
                "phone" to client.phone.trim().take(32),
                "address" to client.address.trim().take(400),
                "state" to client.state.trim().take(80),
                "gstin" to client.gstin.trim().uppercase().take(20),
                "category" to client.category.trim().take(60),
                "accountManagerUid" to client.accountManagerUid.trim().take(128),
                "accountManagerName" to client.accountManagerName.trim().take(120),
                "status" to safeStatus,
                "notes" to client.notes.trim().take(4000),
                "isArchived" to (safeStatus == "archived" || client.isArchived),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        addClientActivity(client.id, "client_updated", "Updated client profile")
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "clients/${client.id}")
        Result.failure(e)
    }

    suspend fun setClientArchived(clientId: String, archived: Boolean, clientName: String): Result<Unit> = try {
        requireUserId()
        db.collection("clients").document(clientId).update(
            mapOf(
                "status" to if (archived) "archived" else "active",
                "isArchived" to archived,
                "archivedAt" to if (archived) FieldValue.serverTimestamp() else null,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        addClientActivity(
            clientId,
            if (archived) "client_archived" else "client_restored",
            "${if (archived) "Archived" else "Restored"} client $clientName"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "clients/$clientId")
        Result.failure(e)
    }

    suspend fun addClientActivity(clientId: String, type: String, note: String): Result<Unit> = try {
        val uid = requireUserId()
        val trimmed = note.trim().take(1000)
        require(trimmed.isNotEmpty()) { "Activity note cannot be empty." }
        db.collection("clients").document(clientId).collection("activities").document()
            .set(
                mapOf(
                    "actorUid" to uid,
                    "actorEmail" to requireActorEmail(),
                    "type" to type.trim().ifBlank { "note" }.take(60),
                    "note" to trimmed,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "clients/$clientId/activities")
        Result.failure(e)
    }

    suspend fun addClientDocument(
        clientId: String,
        title: String,
        category: String,
        url: String
    ): Result<Unit> = try {
        val uid = requireUserId()
        val cleanTitle = title.trim().take(160)
        require(cleanTitle.isNotEmpty()) { "Document title is required." }
        val cleanUrl = url.trim()
        require(isValidHttpsUrl(cleanUrl)) { "Document URL must start with https://" }
        db.collection("clients").document(clientId).collection("documents").document()
            .set(
                mapOf(
                    "title" to cleanTitle,
                    "category" to category.trim().ifBlank { "Agreement" }.take(60),
                    "url" to cleanUrl,
                    "uploadedByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        addClientActivity(clientId, "document_added", "Linked document: $cleanTitle")
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "clients/$clientId/documents")
        Result.failure(e)
    }

    suspend fun deleteClientDocument(clientId: String, docId: String): Result<Unit> = try {
        requireUserId()
        db.collection("clients").document(clientId).collection("documents").document(docId)
            .delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "clients/$clientId/documents/$docId")
        Result.failure(e)
    }

    // ------------------------------------------------------------------
    // Phase 3: Projects, Segregated Budget, Milestones, Deliverables,
    // Approvals, Discussions, Attachments, Activity History
    // ------------------------------------------------------------------
    private fun formatProjectCode(num: Long): String =
        "PRJ-${num.toString().padStart(4, '0')}"

    fun observeProjects(currentUserId: String, currentUserRole: String): Flow<List<ProjectDoc>> = flow {
        val query = when (currentUserRole) {
            "owner", "administrator", "accountant" -> db.collection("projects")
            "project_manager" -> db.collection("projects").whereEqualTo("managerUid", currentUserId)
            "team_leader", "employee" -> db.collection("projects").whereArrayContains("teamMemberUids", currentUserId)
            "client" -> db.collection("projects").whereEqualTo("clientUserUid", currentUserId)
            else -> {
                emit(emptyList())
                return@flow
            }
        }
        emitAll(
            query.snapshots().map { snap ->
                snap.toObjects(ProjectDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt?.toDate()?.time ?: it.createdAt?.toDate()?.time ?: 0L }
            }
        )
    }

    fun observeProjectBudget(projectId: String): Flow<ProjectBudgetDoc?> = flow {
        emitAll(
            db.collection("projects").document(projectId)
                .collection("finance").document("budget")
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(ProjectBudgetDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        )
    }

    fun observeProjectMilestones(projectId: String, isClient: Boolean): Flow<List<MilestoneDoc>> = flow {
        val base = db.collection("projects").document(projectId).collection("milestones")
        val query = if (isClient) base.whereEqualTo("clientVisible", true) else base
        emitAll(
            query.snapshots().map { snap ->
                snap.toObjects(MilestoneDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.dueDate }
            }
        )
    }

    fun observeProjectDeliverables(projectId: String, isClient: Boolean): Flow<List<DeliverableDoc>> = flow {
        val base = db.collection("projects").document(projectId).collection("deliverables")
        val query = if (isClient) base.whereEqualTo("clientVisible", true) else base
        emitAll(
            query.snapshots().map { snap ->
                snap.toObjects(DeliverableDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
            }
        )
    }

    fun observeProjectApprovals(projectId: String): Flow<List<ApprovalRecordDoc>> = flow {
        emitAll(
            db.collection("projects").document(projectId).collection("approvals")
                .orderBy("decidedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(ApprovalRecordDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        )
    }

    fun observeProjectDiscussions(projectId: String, isClient: Boolean): Flow<List<DiscussionCommentDoc>> = flow {
        val base = db.collection("projects").document(projectId).collection("discussions")
        val query = if (isClient) base.whereEqualTo("isInternal", false) else base
        emitAll(
            query.snapshots().map { snap ->
                snap.toObjects(DiscussionCommentDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
        )
    }

    fun observeProjectAttachments(projectId: String): Flow<List<ClientDocumentMetaDoc>> = flow {
        emitAll(
            db.collection("projects").document(projectId).collection("attachments")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(ClientDocumentMetaDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        )
    }

    fun observeProjectActivities(projectId: String): Flow<List<CrmActivityDoc>> = flow {
        emitAll(
            db.collection("projects").document(projectId).collection("activities")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(CrmActivityDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        )
    }

    suspend fun createProject(
        project: ProjectDoc,
        currentUserRole: String,
        currentUserName: String,
        initialBudgetPaise: Long? = null
    ): Result<String> = try {
        val uid = requireUserId()
        val name = project.name.trim().take(140)
        require(name.isNotEmpty()) { "Project name is required." }
        require(isValidIsoDateString(project.startDate)) { "Start date must be a valid YYYY-MM-DD date." }
        require(isValidIsoDateString(project.deadline)) { "Deadline must be a valid YYYY-MM-DD date." }
        require(project.deadline >= project.startDate) { "Deadline cannot be earlier than start date." }

        val managerUid = if (currentUserRole == "project_manager") uid else project.managerUid.trim().take(128)
        val managerName = if (currentUserRole == "project_manager") {
            currentUserName.ifBlank { requireActorEmail() }.take(120)
        } else {
            project.managerName.trim().take(120)
        }
        val status = ProjectStatus.fromWire(project.status)
        val priority = ProjectPriority.fromWire(project.priority)
        val progress = project.progressPercent.coerceIn(0L, 100L)
        val counterRef = db.collection("counters").document("project_code")

        val newId = db.runTransaction { tx ->
            val counterSnap = tx.get(counterRef)
            val nextNum = if (counterSnap.exists()) counterSnap.getLong("nextValue") ?: 1L else 1L
            val code = formatProjectCode(nextNum)
            val projectRef = db.collection("projects").document()

            if (counterSnap.exists()) {
                tx.update(counterRef, mapOf("nextValue" to (nextNum + 1L), "updatedAt" to FieldValue.serverTimestamp()))
            } else {
                tx.set(counterRef, mapOf("nextValue" to (nextNum + 1L), "updatedAt" to FieldValue.serverTimestamp()))
            }

            tx.set(
                projectRef,
                mapOf(
                    "projectCode" to code,
                    "name" to name,
                    "clientId" to project.clientId.trim().take(128),
                    "clientName" to project.clientName.trim().take(140),
                    "clientUserUid" to project.clientUserUid.trim().take(128),
                    "category" to project.category.trim().take(60),
                    "description" to project.description.trim().take(4000),
                    "managerUid" to managerUid,
                    "managerName" to managerName,
                    "teamMemberUids" to project.teamMemberUids.distinct().take(50),
                    "teamMemberNames" to project.teamMemberNames.take(50),
                    "startDate" to project.startDate.trim(),
                    "deadline" to project.deadline.trim(),
                    "priority" to priority.wire,
                    "status" to status.wire,
                    "progressPercent" to progress,
                    "isArchived" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val actRef = projectRef.collection("activities").document()
            tx.set(
                actRef,
                mapOf(
                    "actorUid" to uid,
                    "actorEmail" to requireActorEmail(),
                    "type" to "project_created",
                    "note" to "Created project $code (${status.wire})",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            projectRef.id
        }.await()

        if (initialBudgetPaise != null && initialBudgetPaise >= 0L &&
            currentUserRole in setOf("owner", "administrator", "accountant")
        ) {
            saveProjectBudget(newId, initialBudgetPaise, 0L, "INR", "Initial budget")
        }
        if (currentUserRole == "owner" || currentUserRole == "administrator") {
            writeAuditLogBestEffort("PROJECT_CREATED", "project", newId, "Created project $name")
        }
        Result.success(newId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "projects")
        Result.failure(e)
    }

    suspend fun updateProject(project: ProjectDoc, currentUserRole: String): Result<Unit> = try {
        val uid = requireUserId()
        require(project.id.isNotBlank()) { "Project ID is required." }
        val name = project.name.trim().take(140)
        require(name.isNotEmpty()) { "Project name is required." }
        require(isValidIsoDateString(project.startDate)) { "Start date must be a valid YYYY-MM-DD date." }
        require(isValidIsoDateString(project.deadline)) { "Deadline must be a valid YYYY-MM-DD date." }
        require(project.deadline >= project.startDate) { "Deadline cannot be earlier than start date." }

        val updates = mutableMapOf<String, Any>(
            "name" to name,
            "clientId" to project.clientId.trim().take(128),
            "clientName" to project.clientName.trim().take(140),
            "clientUserUid" to project.clientUserUid.trim().take(128),
            "category" to project.category.trim().take(60),
            "description" to project.description.trim().take(4000),
            "teamMemberUids" to project.teamMemberUids.distinct().take(50),
            "teamMemberNames" to project.teamMemberNames.take(50),
            "startDate" to project.startDate.trim(),
            "deadline" to project.deadline.trim(),
            "priority" to ProjectPriority.fromWire(project.priority).wire,
            "status" to ProjectStatus.fromWire(project.status).wire,
            "progressPercent" to project.progressPercent.coerceIn(0L, 100L),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (currentUserRole == "owner" || currentUserRole == "administrator") {
            updates["managerUid"] = project.managerUid.trim().take(128)
            updates["managerName"] = project.managerName.trim().take(120)
        }
        val batch = db.batch()
        val projectRef = db.collection("projects").document(project.id)
        batch.update(projectRef, updates)
        batch.set(
            projectRef.collection("activities").document(),
            mapOf(
                "actorUid" to uid,
                "actorEmail" to requireActorEmail(),
                "type" to "project_updated",
                "note" to "Updated project details for $name",
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "projects/${project.id}")
        Result.failure(e)
    }

    /** Atomically updates project status/progress AND appends an immutable status_changed activity. */
    suspend fun changeProjectStatus(
        projectId: String,
        oldStatus: ProjectStatus,
        newStatus: ProjectStatus,
        progressPercent: Long
    ): Result<Unit> = try {
        val uid = requireUserId()
        val batch = db.batch()
        val projectRef = db.collection("projects").document(projectId)
        batch.update(
            projectRef,
            mapOf(
                "status" to newStatus.wire,
                "progressPercent" to progressPercent.coerceIn(0L, 100L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            projectRef.collection("activities").document(),
            mapOf(
                "actorUid" to uid,
                "actorEmail" to requireActorEmail(),
                "type" to "status_changed",
                "note" to "Status changed from ${oldStatus.wire} to ${newStatus.wire} (${progressPercent.coerceIn(0L, 100L)}%)",
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "projects/$projectId")
        Result.failure(e)
    }

    suspend fun setProjectArchived(projectId: String, archived: Boolean, projectName: String): Result<Unit> = try {
        val uid = requireUserId()
        val batch = db.batch()
        val projectRef = db.collection("projects").document(projectId)
        batch.update(
            projectRef,
            mapOf(
                "isArchived" to archived,
                "archivedAt" to if (archived) FieldValue.serverTimestamp() else null,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            projectRef.collection("activities").document(),
            mapOf(
                "actorUid" to uid,
                "actorEmail" to requireActorEmail(),
                "type" to if (archived) "project_archived" else "project_restored",
                "note" to "${if (archived) "Archived" else "Restored"} project $projectName",
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "projects/$projectId")
        Result.failure(e)
    }

    suspend fun saveProjectBudget(
        projectId: String,
        budgetPaise: Long,
        spentPaise: Long,
        currency: String,
        notes: String
    ): Result<Unit> = try {
        val uid = requireUserId()
        require(budgetPaise >= 0L && spentPaise >= 0L) { "Budget values cannot be negative." }
        val safeCurrency = if (currency in setOf("INR", "USD", "EUR", "GBP")) currency else "INR"
        db.collection("projects").document(projectId)
            .collection("finance").document("budget")
            .set(
                mapOf(
                    "budgetPaise" to budgetPaise,
                    "spentPaise" to spentPaise,
                    "currency" to safeCurrency,
                    "notes" to notes.trim().take(1000),
                    "updatedByUid" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "projects/$projectId/finance/budget")
        Result.failure(e)
    }

    suspend fun saveMilestone(projectId: String, milestone: MilestoneDoc): Result<Unit> = try {
        requireUserId()
        val title = milestone.title.trim().take(160)
        require(title.isNotEmpty()) { "Milestone title is required." }
        require(isValidIsoDateString(milestone.dueDate)) { "Milestone due date must be YYYY-MM-DD." }
        val col = db.collection("projects").document(projectId).collection("milestones")
        val docRef = if (milestone.id.isBlank()) col.document() else col.document(milestone.id)
        val payload = mapOf(
            "title" to title,
            "description" to milestone.description.trim().take(1000),
            "dueDate" to milestone.dueDate.trim(),
            "status" to if (milestone.status in setOf("pending", "in_progress", "completed", "blocked")) milestone.status else "pending",
            "progressPercent" to milestone.progressPercent.coerceIn(0L, 100L),
            "clientVisible" to milestone.clientVisible,
            "createdAt" to (milestone.createdAt ?: FieldValue.serverTimestamp()),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        docRef.set(payload).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "projects/$projectId/milestones")
        Result.failure(e)
    }

    suspend fun createDeliverable(projectId: String, deliverable: DeliverableDoc): Result<Unit> = try {
        val uid = requireUserId()
        val title = deliverable.title.trim().take(160)
        require(title.isNotEmpty()) { "Deliverable title is required." }
        val cleanUrl = deliverable.url.trim()
        require(cleanUrl.isEmpty() || isValidHttpsUrl(cleanUrl)) { "Deliverable link must start with https://" }
        require(deliverable.dueDate.isBlank() || isValidIsoDateString(deliverable.dueDate)) { "Due date must be YYYY-MM-DD." }
        db.collection("projects").document(projectId).collection("deliverables").document()
            .set(
                mapOf(
                    "title" to title,
                    "description" to deliverable.description.trim().take(2000),
                    "milestoneId" to deliverable.milestoneId.trim().take(128),
                    "url" to cleanUrl,
                    "status" to "submitted",
                    "dueDate" to deliverable.dueDate.trim(),
                    "clientVisible" to deliverable.clientVisible,
                    "createdByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "projects/$projectId/deliverables")
        Result.failure(e)
    }

    /** Atomically updates deliverable status AND appends an immutable approval record. */
    suspend fun recordDeliverableApproval(
        projectId: String,
        deliverable: DeliverableDoc,
        decision: String,
        comment: String,
        actorRole: String
    ): Result<Unit> = try {
        val uid = requireUserId()
        require(decision in setOf("approved", "changes_requested")) { "Invalid approval decision." }
        val batch = db.batch()
        val projectRef = db.collection("projects").document(projectId)
        val delRef = projectRef.collection("deliverables").document(deliverable.id)
        batch.update(
            delRef,
            mapOf(
                "status" to decision,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            projectRef.collection("approvals").document(),
            mapOf(
                "deliverableId" to deliverable.id,
                "deliverableTitle" to deliverable.title.take(160),
                "decision" to decision,
                "comment" to comment.trim().take(1000),
                "decidedByUid" to uid,
                "decidedByEmail" to requireActorEmail(),
                "decidedByRole" to actorRole,
                "decidedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            projectRef.collection("activities").document(),
            mapOf(
                "actorUid" to uid,
                "actorEmail" to requireActorEmail(),
                "type" to "approval_recorded",
                "note" to "${if (decision == "approved") "Approved" else "Requested changes on"} ${deliverable.title}",
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "projects/$projectId/approvals")
        Result.failure(e)
    }

    suspend fun recordMilestoneApproval(
        projectId: String,
        milestone: MilestoneDoc,
        comment: String,
        actorRole: String
    ): Result<Unit> = try {
        val uid = requireUserId()
        val email = requireActorEmail()
        val batch = db.batch()
        val projectRef = db.collection("projects").document(projectId)
        val msRef = projectRef.collection("milestones").document(milestone.id)
        batch.update(
            msRef,
            mapOf(
                "status" to "completed",
                "progressPercent" to 100L,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            projectRef.collection("approvals").document(),
            mapOf(
                "deliverableId" to "ms_${milestone.id}".take(128),
                "deliverableTitle" to "[Milestone] ${milestone.title}".take(160),
                "decision" to "approved",
                "comment" to comment.trim().take(1000),
                "decidedByUid" to uid,
                "decidedByEmail" to email,
                "decidedByRole" to actorRole,
                "decidedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            projectRef.collection("activities").document(),
            mapOf(
                "actorUid" to uid,
                "actorEmail" to email,
                "type" to "approval_recorded",
                "note" to "Approved milestone ${milestone.title}".take(500),
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "projects/$projectId/milestones/${milestone.id}")
        Result.failure(e)
    }

    suspend fun postProjectDiscussion(
        projectId: String,
        body: String,
        isInternal: Boolean,
        actorRole: String
    ): Result<Unit> = try {
        val uid = requireUserId()
        val trimmed = body.trim().take(2000)
        require(trimmed.isNotEmpty()) { "Message cannot be empty." }
        val effectiveInternal = if (actorRole == "client") false else isInternal
        db.collection("projects").document(projectId).collection("discussions").document()
            .set(
                mapOf(
                    "authorUid" to uid,
                    "authorEmail" to requireActorEmail(),
                    "authorRole" to actorRole,
                    "body" to trimmed,
                    "isInternal" to effectiveInternal,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "projects/$projectId/discussions")
        Result.failure(e)
    }

    suspend fun addProjectAttachment(
        projectId: String,
        title: String,
        category: String,
        url: String
    ): Result<Unit> = try {
        val uid = requireUserId()
        val cleanTitle = title.trim().take(160)
        require(cleanTitle.isNotEmpty()) { "Attachment title is required." }
        val cleanUrl = url.trim()
        require(isValidHttpsUrl(cleanUrl)) { "Attachment URL must start with https://" }
        db.collection("projects").document(projectId).collection("attachments").document()
            .set(
                mapOf(
                    "title" to cleanTitle,
                    "category" to category.trim().ifBlank { "Brief" }.take(60),
                    "url" to cleanUrl,
                    "uploadedByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "projects/$projectId/attachments")
        Result.failure(e)
    }

    suspend fun removeProjectAttachment(projectId: String, docId: String): Result<Unit> = try {
        requireUserId()
        db.collection("projects").document(projectId).collection("attachments").document(docId)
            .delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "projects/$projectId/attachments/$docId")
        Result.failure(e)
    }
}
