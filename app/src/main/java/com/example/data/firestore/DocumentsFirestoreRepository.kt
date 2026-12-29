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
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Phase 9 Firestore repository for Document Vault folders, private documents
 * (isPublic strictly false), immutable version history, and download RBAC checks.
 */
class DocumentsFirestoreRepository(private val db: FirebaseFirestore) {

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

    fun canDownload(doc: VaultDocumentDoc, role: String): Boolean {
        if (role == "owner" || role == "administrator") return true
        return role in doc.allowDownloadRoleCodes
    }

    fun observeFolders(userId: String, role: String): Flow<List<DocumentFolderDoc>> {
        val col = db.collection("document_folders")
        val staffScopes = listOf("agency", "client", "project", "contract", "proposal", "invoice")
        val clientScopes = listOf("client", "project", "contract", "proposal", "invoice")

        val baseFlow: Flow<List<DocumentFolderDoc>> = when (role) {
            "owner", "administrator" ->
                col.snapshots().map { snap -> snap.toFolderList() }

            "accountant" ->
                col.whereIn("scope", listOf("agency", "client", "contract", "invoice", "proposal"))
                    .snapshots().map { snap -> snap.toFolderList() }

            "client" ->
                col.whereEqualTo("visibility", "client")
                    .whereEqualTo("clientUserUid", userId)
                    .whereIn("scope", clientScopes)
                    .snapshots().map { snap -> snap.toFolderList() }

            else -> {
                val internalFlow = col.whereEqualTo("visibility", "internal")
                    .whereIn("scope", staffScopes)
                    .snapshots().map { snap -> snap.toFolderList() }
                val clientFlow = col.whereEqualTo("visibility", "client")
                    .whereIn("scope", staffScopes)
                    .snapshots().map { snap -> snap.toFolderList() }
                combine(internalFlow, clientFlow) { a, b -> (a + b).distinctBy { it.id } }
            }
        }
        return baseFlow.map { list ->
            list.filterNot { it.isArchived }.sortedBy { it.name.lowercase() }
        }
    }

    fun observeDocuments(userId: String, role: String): Flow<List<VaultDocumentDoc>> {
        val col = db.collection("documents")
        val nonEmpTypes = listOf(
            "general", "contract", "proposal", "invoice_attachment", "client_doc", "project_doc"
        )

        val baseFlow: Flow<List<VaultDocumentDoc>> = when (role) {
            "owner", "administrator" ->
                col.snapshots().map { snap -> snap.toVaultDocList() }

            "accountant" ->
                col.whereIn("docType", listOf("general", "contract", "proposal", "invoice_attachment", "client_doc"))
                    .snapshots().map { snap -> snap.toVaultDocList() }

            "project_manager", "team_leader" -> {
                val internalFlow = col.whereEqualTo("visibility", "internal")
                    .whereIn("docType", nonEmpTypes)
                    .snapshots().map { snap -> snap.toVaultDocList() }
                val clientFlow = col.whereEqualTo("visibility", "client")
                    .whereIn("docType", nonEmpTypes)
                    .snapshots().map { snap -> snap.toVaultDocList() }
                combine(internalFlow, clientFlow) { a, b -> (a + b).distinctBy { it.id } }
            }

            "employee" -> {
                val ownEmpFlow = col.whereEqualTo("docType", "employee_doc")
                    .whereEqualTo("ownerUid", userId)
                    .snapshots().map { snap -> snap.toVaultDocList() }
                val createdFlow = col.whereEqualTo("visibility", "internal")
                    .whereEqualTo("createdByUid", userId)
                    .whereIn("docType", nonEmpTypes)
                    .snapshots().map { snap -> snap.toVaultDocList() }
                val sharedInternalFlow = col.whereEqualTo("visibility", "internal")
                    .whereIn("docType", listOf("project_doc", "proposal", "general"))
                    .snapshots().map { snap -> snap.toVaultDocList() }
                combine(ownEmpFlow, createdFlow, sharedInternalFlow) { a, b, c ->
                    (a + b + c).distinctBy { it.id }
                }
            }

            else ->
                col.whereEqualTo("visibility", "client")
                    .whereEqualTo("clientUserUid", userId)
                    .whereIn("docType", nonEmpTypes)
                    .snapshots().map { snap -> snap.toVaultDocList() }
        }
        return baseFlow.map { list ->
            list.filterNot { it.isArchived }
                .sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
        }
    }

    fun observeVersions(docId: String): Flow<List<DocumentVersionDoc>> =
        db.collection("documents").document(docId).collection("versions")
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull {
                    it.toObject(DocumentVersionDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.versionNumber }
            }

    suspend fun createFolder(
        name: String,
        scope: FolderScope,
        visibility: VaultVisibility,
        clientUserUid: String = "",
        linkedEntityId: String = ""
    ): Result<String> = try {
        val uid = requireUserId()
        val trimmed = name.trim()
        require(trimmed.isNotEmpty() && trimmed.length <= 120) { "Folder name is required." }
        val ref = db.collection("document_folders").document()
        ref.set(
            mapOf(
                "name" to trimmed,
                "scope" to scope.wire,
                "parentFolderId" to "",
                "linkedEntityId" to linkedEntityId.trim().take(128),
                "clientUserUid" to clientUserUid.trim().take(128),
                "visibility" to visibility.wire,
                "isArchived" to false,
                "createdByUid" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(ref.id)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "document_folders")
        Result.failure(e)
    }

    suspend fun createDocument(
        title: String,
        docType: VaultDocType,
        folderId: String,
        visibility: VaultVisibility,
        fileUrl: String,
        mimeType: String,
        sizeBytes: Long,
        clientUserUid: String,
        ownerUid: String,
        allowDownloadRoleCodes: List<String>,
        changeNote: String
    ): Result<String> = try {
        val uid = requireUserId()
        val email = requireActorEmail()
        val trimmedTitle = title.trim()
        val trimmedUrl = fileUrl.trim()
        require(trimmedTitle.isNotEmpty() && trimmedTitle.length <= 160) { "Document title is required." }
        require(isValidHttpsUrl(trimmedUrl)) { "HTTPS URL is required." }
        val safeMime = mimeType.trim().ifBlank { "application/pdf" }.take(120)
        val safeSize = sizeBytes.coerceIn(0L, 524_288_000L)
        val roles = allowDownloadRoleCodes.distinct().ifEmpty { listOf("owner", "administrator") }.take(10)
        val linkedType = when (docType) {
            VaultDocType.CLIENT_DOC -> "client"
            VaultDocType.PROJECT_DOC -> "project"
            VaultDocType.EMPLOYEE_DOC -> "employee"
            VaultDocType.INVOICE_ATTACHMENT -> "invoice"
            else -> "none"
        }

        val docRef = db.collection("documents").document()
        val verRef = docRef.collection("versions").document()
        val batch = db.batch()
        batch.set(
            docRef,
            mapOf(
                "title" to trimmedTitle,
                "docType" to docType.wire,
                "folderId" to folderId.trim().take(128),
                "linkedEntityType" to linkedType,
                "linkedEntityId" to "",
                "clientUserUid" to clientUserUid.trim().take(128),
                "ownerUid" to ownerUid.trim().take(128),
                "mimeType" to safeMime,
                "sizeBytes" to safeSize,
                "fileUrl" to trimmedUrl,
                "storagePath" to "",
                "isPublic" to false, // Strictly enforced never public
                "visibility" to visibility.wire,
                "allowDownloadRoleCodes" to roles,
                "currentVersion" to 1,
                "isArchived" to false,
                "createdByUid" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            verRef,
            mapOf(
                "versionNumber" to 1,
                "fileUrl" to trimmedUrl,
                "storagePath" to "",
                "mimeType" to safeMime,
                "sizeBytes" to safeSize,
                "changeNote" to changeNote.trim().ifBlank { "v1" }.take(500),
                "uploadedByUid" to uid,
                "uploadedByEmail" to email,
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
        Result.success(docRef.id)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "documents")
        Result.failure(e)
    }

    suspend fun addVersion(
        doc: VaultDocumentDoc,
        fileUrl: String,
        mimeType: String,
        sizeBytes: Long,
        changeNote: String
    ): Result<Int> = try {
        val uid = requireUserId()
        val email = requireActorEmail()
        val trimmedUrl = fileUrl.trim()
        require(isValidHttpsUrl(trimmedUrl)) { "HTTPS URL is required." }
        val nextVersion = doc.currentVersion + 1
        val safeMime = mimeType.trim().ifBlank { doc.mimeType }.take(120)
        val safeSize = sizeBytes.coerceIn(0L, 524_288_000L)

        val docRef = db.collection("documents").document(doc.id)
        val verRef = docRef.collection("versions").document()
        val batch = db.batch()
        batch.set(
            verRef,
            mapOf(
                "versionNumber" to nextVersion,
                "fileUrl" to trimmedUrl,
                "storagePath" to doc.storagePath,
                "mimeType" to safeMime,
                "sizeBytes" to safeSize,
                "changeNote" to changeNote.trim().ifBlank { "v$nextVersion" }.take(500),
                "uploadedByUid" to uid,
                "uploadedByEmail" to email,
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        batch.update(
            docRef,
            mapOf(
                "fileUrl" to trimmedUrl,
                "mimeType" to safeMime,
                "sizeBytes" to safeSize,
                "currentVersion" to nextVersion,
                "isPublic" to false,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
        Result.success(nextVersion)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "documents/${doc.id}/versions")
        Result.failure(e)
    }

    suspend fun archiveDocument(docId: String): Result<Unit> = try {
        requireUserId()
        db.collection("documents").document(docId).update(
            mapOf(
                "isArchived" to true,
                "isPublic" to false,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "documents/$docId")
        Result.failure(e)
    }

    private fun com.google.firebase.firestore.QuerySnapshot.toFolderList(): List<DocumentFolderDoc> =
        documents.mapNotNull {
            it.toObject(DocumentFolderDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }

    private fun com.google.firebase.firestore.QuerySnapshot.toVaultDocList(): List<VaultDocumentDoc> =
        documents.mapNotNull {
            it.toObject(VaultDocumentDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }
}
