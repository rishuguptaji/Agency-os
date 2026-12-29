package com.example.data.firestore

import android.content.Context
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Phase 7 Firestore repository for Client Portal (profile, documents, requirements,
 * deliverables, invoices, payments/receipts) and Messaging (internal, project, client
 * conversations, HTTPS file sharing, and read status).
 */
class PortalFirestoreRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) throw IllegalStateException("User must be signed in.")
        return uid
    }

    private fun requireActorEmail(): String =
        auth.currentUser?.email?.trim()?.lowercase().orEmpty()

    private fun isValidHttpsUrl(url: String): Boolean =
        url.matches(Regex("^https://[^\\s]+$")) && url.length <= 512

    // ---- Client Profile & Documents ----

    fun observePortalClients(userId: String, role: String): Flow<List<ClientDoc>> {
        val col = db.collection("clients")
        val q = when (role) {
            "owner", "administrator", "project_manager", "accountant" ->
                col.orderBy("name", Query.Direction.ASCENDING)
            "employee" -> col.whereEqualTo("accountManagerUid", userId)
            else -> col.whereEqualTo("clientUserUid", userId)
        }
        return q.snapshots().map { snap ->
            snap.documents.mapNotNull {
                it.toObject(ClientDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.filterNot { it.isArchived }
        }
    }

    suspend fun updateOwnClientContact(
        clientId: String,
        phone: String,
        address: String,
        state: String,
        gstin: String
    ): Result<Unit> = try {
        requireUserId()
        db.collection("clients").document(clientId).update(
            mapOf(
                "phone" to phone.trim().take(32),
                "address" to address.trim().take(400),
                "state" to state.trim().take(80),
                "gstin" to gstin.trim().uppercase().take(20),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "clients/$clientId")
        Result.failure(e)
    }

    fun observeClientDocuments(clientId: String): Flow<List<ClientDocumentMetaDoc>> =
        db.collection("clients").document(clientId).collection("documents")
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull {
                    it.toObject(ClientDocumentMetaDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.createdAt?.seconds ?: 0L }
            }

    suspend fun addClientDocument(clientId: String, title: String, category: String, url: String): Result<Unit> = try {
        val uid = requireUserId()
        require(title.trim().isNotEmpty()) { "Title is required." }
        require(isValidHttpsUrl(url.trim())) { "HTTPS URL is required." }
        db.collection("clients").document(clientId).collection("documents").add(
            mapOf(
                "title" to title.trim().take(160),
                "category" to category.trim().ifBlank { "Upload" }.take(60),
                "url" to url.trim(),
                "uploadedByUid" to uid,
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "clients/$clientId/documents")
        Result.failure(e)
    }

    // ---- Project Requirements & Client Attachments ----

    fun observeRequirements(projectId: String): Flow<List<ProjectRequirementDoc>> =
        db.collection("projects").document(projectId).collection("requirements")
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull {
                    it.toObject(ProjectRequirementDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.createdAt?.seconds ?: 0L }
            }

    suspend fun submitRequirement(
        projectId: String,
        title: String,
        details: String,
        priority: String,
        attachmentUrl: String
    ): Result<Unit> = try {
        val uid = requireUserId()
        require(title.trim().isNotEmpty()) { "Title is required." }
        val cleanUrl = attachmentUrl.trim()
        if (cleanUrl.isNotEmpty()) require(isValidHttpsUrl(cleanUrl)) { "Attachment URL must be HTTPS." }
        db.collection("projects").document(projectId).collection("requirements").add(
            mapOf(
                "title" to title.trim().take(160),
                "details" to details.trim().take(3000),
                "priority" to if (priority in setOf("low", "medium", "high", "urgent")) priority else "medium",
                "status" to "open",
                "attachmentUrl" to cleanUrl,
                "submittedByUid" to uid,
                "submittedByEmail" to requireActorEmail(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "projects/$projectId/requirements")
        Result.failure(e)
    }

    suspend fun uploadProjectAttachment(projectId: String, title: String, category: String, url: String): Result<Unit> = try {
        val uid = requireUserId()
        require(title.trim().isNotEmpty()) { "Title is required." }
        require(isValidHttpsUrl(url.trim())) { "HTTPS URL is required." }
        db.collection("projects").document(projectId).collection("attachments").add(
            mapOf(
                "title" to title.trim().take(160),
                "category" to category.trim().ifBlank { "Client Upload" }.take(60),
                "url" to url.trim(),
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

    // ---- Invoices & Payments / Receipts ----

    fun observeInvoices(userId: String, role: String): Flow<List<InvoiceDoc>> {
        val col = db.collection("invoices")
        val q = when (role) {
            "owner", "administrator", "accountant" ->
                col.orderBy("issueDate", Query.Direction.DESCENDING)
            "client" ->
                col.whereEqualTo("clientUserUid", userId)
                    .whereIn("status", listOf("sent", "partially_paid", "paid", "overdue", "cancelled"))
            else -> return flowOf(emptyList())
        }
        return q.snapshots().map { snap ->
            snap.documents.mapNotNull {
                it.toObject(InvoiceDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.sortedByDescending { it.issueDate }
        }
    }

    fun observePayments(userId: String, role: String): Flow<List<PaymentReceiptDoc>> {
        val col = db.collection("payments")
        val q = when (role) {
            "owner", "administrator", "accountant" ->
                col.orderBy("paymentDate", Query.Direction.DESCENDING)
            "client" ->
                col.whereEqualTo("clientUserUid", userId)
            else -> return flowOf(emptyList())
        }
        return q.snapshots().map { snap ->
            snap.documents.mapNotNull {
                it.toObject(PaymentReceiptDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.sortedByDescending { it.paymentDate }
        }
    }

    suspend fun createInvoice(invoice: InvoiceDoc): Result<String> = try {
        val uid = requireUserId()
        require(invoice.clientId.isNotBlank()) { "Client is required." }
        require(isValidIsoDateString(invoice.issueDate) && isValidIsoDateString(invoice.dueDate)) {
            "Issue and due dates must use YYYY-MM-DD."
        }
        require(invoice.dueDate >= invoice.issueDate) { "Due date cannot be before issue date." }
        val cleanPdf = invoice.pdfUrl.trim()
        if (cleanPdf.isNotEmpty()) require(isValidHttpsUrl(cleanPdf)) { "PDF URL must be HTTPS." }

        val counterRef = db.collection("counters").document("invoice_number")
        val invRef = db.collection("invoices").document()
        val total = invoice.subtotalPaise.coerceAtLeast(0L) + invoice.taxPaise.coerceAtLeast(0L)

        val id = db.runTransaction { tx ->
            val snap = tx.get(counterRef)
            val seq = if (snap.exists()) (snap.getLong("nextValue") ?: 0L) + 1L else 1L
            tx.set(counterRef, mapOf("nextValue" to seq, "updatedAt" to FieldValue.serverTimestamp()))
            tx.set(
                invRef,
                mapOf(
                    "invoiceNumber" to "INV-${seq.toString().padStart(4, '0')}",
                    "clientId" to invoice.clientId.trim(),
                    "clientUserUid" to invoice.clientUserUid.trim(),
                    "clientName" to invoice.clientName.trim().take(140),
                    "projectId" to invoice.projectId.trim().take(128),
                    "projectName" to invoice.projectName.trim().take(140),
                    "status" to InvoiceStatus.fromWire(invoice.status).wire,
                    "currency" to if (invoice.currency in setOf("INR", "USD", "EUR", "GBP")) invoice.currency else "INR",
                    "subtotalPaise" to invoice.subtotalPaise.coerceAtLeast(0L),
                    "taxPaise" to invoice.taxPaise.coerceAtLeast(0L),
                    "totalPaise" to total,
                    "paidPaise" to 0L,
                    "issueDate" to invoice.issueDate.trim(),
                    "dueDate" to invoice.dueDate.trim(),
                    "notes" to invoice.notes.trim().take(2000),
                    "pdfUrl" to cleanPdf,
                    "createdByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            invRef.id
        }.await()
        Result.success(id)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "invoices")
        Result.failure(e)
    }

    suspend fun recordPayment(invoice: InvoiceDoc, amountPaise: Long, method: String, reference: String, receiptUrl: String): Result<String> = try {
        val uid = requireUserId()
        require(amountPaise > 0L) { "Amount must be greater than zero." }
        require(invoice.paidPaise + amountPaise <= invoice.totalPaise) { "Payment exceeds invoice balance." }
        val cleanReceipt = receiptUrl.trim()
        if (cleanReceipt.isNotEmpty()) require(isValidHttpsUrl(cleanReceipt)) { "Receipt URL must be HTTPS." }

        val counterRef = db.collection("counters").document("receipt_number")
        val invRef = db.collection("invoices").document(invoice.id)
        val payRef = db.collection("payments").document()
        val newPaid = invoice.paidPaise + amountPaise
        val newStatus = if (newPaid >= invoice.totalPaise) "paid" else "partially_paid"

        val id = db.runTransaction { tx ->
            val snap = tx.get(counterRef)
            val seq = if (snap.exists()) (snap.getLong("nextValue") ?: 0L) + 1L else 1L
            tx.set(counterRef, mapOf("nextValue" to seq, "updatedAt" to FieldValue.serverTimestamp()))
            tx.set(
                payRef,
                mapOf(
                    "receiptNumber" to "RCP-${seq.toString().padStart(4, '0')}",
                    "invoiceId" to invoice.id,
                    "invoiceNumber" to invoice.invoiceNumber,
                    "clientId" to invoice.clientId,
                    "clientUserUid" to invoice.clientUserUid,
                    "clientName" to invoice.clientName,
                    "amountPaise" to amountPaise,
                    "currency" to invoice.currency,
                    "paymentDate" to todayIsoDateIst(),
                    "method" to if (method in setOf("bank_transfer", "upi", "card", "cash", "cheque", "other")) method else "bank_transfer",
                    "reference" to reference.trim().take(120),
                    "notes" to "",
                    "receiptUrl" to cleanReceipt,
                    "recordedByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            tx.update(
                invRef,
                mapOf(
                    "paidPaise" to newPaid,
                    "status" to newStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            payRef.id
        }.await()
        Result.success(id)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "payments")
        Result.failure(e)
    }

    // ---- Conversations & Messages (Internal, Project, Client, File sharing, Read status) ----

    fun observeConversations(userId: String, role: String): Flow<List<ConversationDoc>> {
        val col = db.collection("conversations")
        return when (role) {
            "owner", "administrator", "project_manager" ->
                col.orderBy("updatedAt", Query.Direction.DESCENDING)
                    .snapshots()
                    .map { snap ->
                        snap.documents.mapNotNull {
                            it.toObject(ConversationDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        }
                    }

            "client" ->
                col.whereEqualTo("clientUserUid", userId)
                    .whereArrayContains("participantUids", userId)
                    .snapshots()
                    .map { snap ->
                        snap.documents.mapNotNull {
                            it.toObject(ConversationDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        }.filter { it.kind != ConversationKind.INTERNAL.wire }
                            .sortedByDescending { it.updatedAt?.seconds ?: 0L }
                    }

            else -> {
                val internalFlow = col.whereEqualTo("kind", ConversationKind.INTERNAL.wire)
                    .snapshots()
                    .map { snap ->
                        snap.documents.mapNotNull {
                            it.toObject(ConversationDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        }
                    }
                val partFlow = col.whereArrayContains("participantUids", userId)
                    .snapshots()
                    .map { snap ->
                        snap.documents.mapNotNull {
                            it.toObject(ConversationDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        }
                    }
                combine(internalFlow, partFlow) { internal, part ->
                    (internal + part).distinctBy { it.id }.sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
            }
        }
    }

    fun observeMessages(conversationId: String, role: String): Flow<List<ConversationMessageDoc>> {
        val base = db.collection("conversations").document(conversationId).collection("messages")
        val q = if (role == "client") base.whereEqualTo("isInternal", false) else base
        return q.snapshots().map { snap ->
            snap.documents.mapNotNull {
                it.toObject(ConversationMessageDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
        }
    }

    suspend fun createConversation(
        kind: ConversationKind,
        title: String,
        projectId: String,
        clientId: String,
        clientUserUid: String,
        participantUids: List<String>
    ): Result<String> = try {
        val uid = requireUserId()
        require(title.trim().isNotEmpty()) { "Title is required." }
        val participants = (participantUids + uid + listOfNotNull(clientUserUid.takeIf { it.isNotBlank() }))
            .filter { it.isNotBlank() }
            .distinct()
            .take(50)
        val ref = db.collection("conversations").document()
        ref.set(
            mapOf(
                "kind" to kind.wire,
                "title" to title.trim().take(140),
                "projectId" to projectId.trim().take(128),
                "clientId" to clientId.trim().take(128),
                "clientUserUid" to clientUserUid.trim().take(128),
                "participantUids" to participants,
                "lastMessagePreview" to "",
                "lastMessageByUid" to uid,
                "lastMessageAt" to null,
                "readByUids" to listOf(uid),
                "createdByUid" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(ref.id)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "conversations")
        Result.failure(e)
    }

    suspend fun sendMessage(
        conversationId: String,
        senderName: String,
        senderRole: String,
        body: String,
        isInternal: Boolean,
        attachmentTitle: String,
        attachmentUrl: String
    ): Result<Unit> = try {
        val uid = requireUserId()
        val cleanBody = body.trim().take(4000)
        require(cleanBody.isNotEmpty()) { "Message text is required." }
        val cleanUrl = attachmentUrl.trim()
        if (cleanUrl.isNotEmpty()) require(isValidHttpsUrl(cleanUrl)) { "Attachment URL must be HTTPS." }
        val effectiveInternal = if (senderRole == "client") false else isInternal

        val convRef = db.collection("conversations").document(conversationId)
        val msgRef = convRef.collection("messages").document()
        db.runBatch { batch ->
            batch.set(
                msgRef,
                mapOf(
                    "senderUid" to uid,
                    "senderName" to senderName.trim().ifBlank { senderRole }.take(120),
                    "senderRole" to senderRole.take(40),
                    "body" to cleanBody,
                    "isInternal" to effectiveInternal,
                    "attachmentTitle" to attachmentTitle.trim().take(160),
                    "attachmentUrl" to cleanUrl,
                    "readByUids" to listOf(uid),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                convRef,
                mapOf(
                    "lastMessagePreview" to if (effectiveInternal) "Internal update" else cleanBody.take(120),
                    "lastMessageByUid" to uid,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "readByUids" to listOf(uid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }.await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "conversations/$conversationId/messages")
        Result.failure(e)
    }

    suspend fun markMessagesRead(
        conversationId: String,
        messages: List<ConversationMessageDoc>,
        userId: String
    ) {
        val unread = messages.filter { userId !in it.readByUids && it.id.isNotBlank() }
        if (unread.isEmpty()) return
        try {
            val batch = db.batch()
            unread.take(25).forEach { msg ->
                val ref = db.collection("conversations").document(conversationId)
                    .collection("messages").document(msg.id)
                batch.update(ref, "readByUids", (msg.readByUids + userId).distinct().take(50))
            }
            batch.commit().await()
        } catch (_: Exception) {
            // Non-fatal read receipt failure
        }
    }
}
