package com.example.data.firestore

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.PropertyName

enum class FolderScope(val wire: String) {
    AGENCY("agency"),
    CLIENT("client"),
    PROJECT("project"),
    EMPLOYEE("employee"),
    CONTRACT("contract"),
    PROPOSAL("proposal"),
    INVOICE("invoice");

    companion object {
        fun fromWire(value: String): FolderScope = entries.firstOrNull { it.wire == value } ?: AGENCY
    }
}

enum class VaultDocType(val wire: String) {
    GENERAL("general"),
    CONTRACT("contract"),
    PROPOSAL("proposal"),
    INVOICE_ATTACHMENT("invoice_attachment"),
    CLIENT_DOC("client_doc"),
    PROJECT_DOC("project_doc"),
    EMPLOYEE_DOC("employee_doc");

    companion object {
        fun fromWire(value: String): VaultDocType = entries.firstOrNull { it.wire == value } ?: GENERAL
    }
}

enum class VaultVisibility(val wire: String) {
    INTERNAL("internal"),
    CLIENT("client"),
    RESTRICTED("restricted");

    companion object {
        fun fromWire(value: String): VaultVisibility = entries.firstOrNull { it.wire == value } ?: INTERNAL
    }
}

data class DocumentFolderDoc(
    @DocumentId val id: String = "",
    val name: String = "",
    val scope: String = FolderScope.AGENCY.wire,
    val parentFolderId: String = "",
    val linkedEntityId: String = "",
    val clientUserUid: String = "",
    val visibility: String = VaultVisibility.INTERNAL.wire,
    @get:PropertyName("isArchived") @field:PropertyName("isArchived") val isArchived: Boolean = false,
    val createdByUid: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

data class VaultDocumentDoc(
    @DocumentId val id: String = "",
    val title: String = "",
    val docType: String = VaultDocType.GENERAL.wire,
    val folderId: String = "",
    val linkedEntityType: String = "none",
    val linkedEntityId: String = "",
    val clientUserUid: String = "",
    val ownerUid: String = "",
    val mimeType: String = "application/pdf",
    val sizeBytes: Long = 0L,
    val fileUrl: String = "",
    val storagePath: String = "",
    @get:PropertyName("isPublic") @field:PropertyName("isPublic") val isPublic: Boolean = false,
    val visibility: String = VaultVisibility.INTERNAL.wire,
    val allowDownloadRoleCodes: List<String> = emptyList(),
    val currentVersion: Int = 1,
    @get:PropertyName("isArchived") @field:PropertyName("isArchived") val isArchived: Boolean = false,
    val createdByUid: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

data class DocumentVersionDoc(
    @DocumentId val id: String = "",
    val versionNumber: Int = 1,
    val fileUrl: String = "",
    val storagePath: String = "",
    val mimeType: String = "application/pdf",
    val sizeBytes: Long = 0L,
    val changeNote: String = "",
    val uploadedByUid: String = "",
    val uploadedByEmail: String = "",
    val createdAt: Timestamp? = null
)

fun formatByteSize(bytes: Long): String = when {
    bytes <= 0L -> "0 KB"
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
    else -> String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
}

fun isPreviewableImage(mimeType: String, url: String): Boolean {
    val mime = mimeType.lowercase()
    val lowerUrl = url.lowercase().substringBefore('?')
    return mime.startsWith("image/") ||
        lowerUrl.endsWith(".png") ||
        lowerUrl.endsWith(".jpg") ||
        lowerUrl.endsWith(".jpeg") ||
        lowerUrl.endsWith(".webp") ||
        lowerUrl.endsWith(".gif")
}
