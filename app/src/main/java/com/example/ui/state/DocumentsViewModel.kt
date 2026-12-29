package com.example.ui.state

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.firestore.DocumentFolderDoc
import com.example.data.firestore.DocumentVersionDoc
import com.example.data.firestore.DocumentsFirestoreRepository
import com.example.data.firestore.FolderScope
import com.example.data.firestore.VaultDocType
import com.example.data.firestore.VaultDocumentDoc
import com.example.data.firestore.VaultVisibility
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class VaultBanner(
    @StringRes val messageRes: Int? = null,
    val rawMessage: String? = null,
    val isError: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class DocumentsViewModel(
    val currentUserId: String,
    val currentUserRole: String,
    private val docsRepo: DocumentsFirestoreRepository
) : ViewModel() {

    val isClient: Boolean = currentUserRole == "client"
    val canCreateFolder: Boolean = currentUserRole in setOf("owner", "administrator", "project_manager", "accountant")
    val canArchiveDoc: Boolean = currentUserRole in setOf("owner", "administrator", "project_manager", "accountant")

    private val _selectedScope = MutableStateFlow<String?>(null)
    val selectedScope: StateFlow<String?> = _selectedScope.asStateFlow()

    private val _selectedFolderId = MutableStateFlow<String?>(null)
    val selectedFolderId: StateFlow<String?> = _selectedFolderId.asStateFlow()

    private val _activeDocForVersions = MutableStateFlow<VaultDocumentDoc?>(null)
    val activeDocForVersions: StateFlow<VaultDocumentDoc?> = _activeDocForVersions.asStateFlow()

    private val _banner = MutableStateFlow<VaultBanner?>(null)
    val banner: StateFlow<VaultBanner?> = _banner.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    val folders: StateFlow<List<DocumentFolderDoc>> =
        docsRepo.observeFolders(currentUserId, currentUserRole)
            .catch { emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allDocuments: StateFlow<List<VaultDocumentDoc>> =
        docsRepo.observeDocuments(currentUserId, currentUserRole)
            .catch { emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val filteredFolders: StateFlow<List<DocumentFolderDoc>> =
        combine(folders, _selectedScope) { list, scope ->
            if (scope == null) list else list.filter { it.scope == scope }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val filteredDocuments: StateFlow<List<VaultDocumentDoc>> =
        combine(allDocuments, _selectedScope, _selectedFolderId) { docs, scope, folderId ->
            docs.filter { doc ->
                val matchFolder = folderId == null || doc.folderId == folderId
                val matchScope = when (scope) {
                    null -> true
                    FolderScope.CONTRACT.wire -> doc.docType == VaultDocType.CONTRACT.wire
                    FolderScope.PROPOSAL.wire -> doc.docType == VaultDocType.PROPOSAL.wire
                    FolderScope.INVOICE.wire -> doc.docType == VaultDocType.INVOICE_ATTACHMENT.wire
                    FolderScope.CLIENT.wire -> doc.docType == VaultDocType.CLIENT_DOC.wire
                    FolderScope.PROJECT.wire -> doc.docType == VaultDocType.PROJECT_DOC.wire
                    FolderScope.EMPLOYEE.wire -> doc.docType == VaultDocType.EMPLOYEE_DOC.wire
                    FolderScope.AGENCY.wire -> doc.docType == VaultDocType.GENERAL.wire
                    else -> true
                }
                matchFolder && matchScope
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val versionsForActiveDoc: StateFlow<List<DocumentVersionDoc>> =
        _activeDocForVersions.flatMapLatest { doc ->
            if (doc == null || doc.id.isBlank()) flowOf(emptyList())
            else docsRepo.observeVersions(doc.id).catch { emit(emptyList()) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun selectScope(scope: String?) {
        _selectedScope.value = scope
        _selectedFolderId.value = null
    }

    fun selectFolder(folderId: String?) {
        _selectedFolderId.value = if (_selectedFolderId.value == folderId) null else folderId
    }

    fun openVersions(doc: VaultDocumentDoc?) {
        _activeDocForVersions.value = doc
    }

    fun canDownload(doc: VaultDocumentDoc): Boolean = docsRepo.canDownload(doc, currentUserRole)

    fun canUploadVersion(doc: VaultDocumentDoc): Boolean =
        currentUserRole in setOf("owner", "administrator", "project_manager", "accountant") ||
            doc.createdByUid == currentUserId ||
            (isClient && doc.clientUserUid == currentUserId && doc.visibility == VaultVisibility.CLIENT.wire)

    fun clearBanner() {
        _banner.value = null
    }

    fun createFolder(
        name: String,
        scope: FolderScope,
        visibility: VaultVisibility,
        clientUserUid: String
    ) {
        if (name.trim().isEmpty()) {
            _banner.value = VaultBanner(messageRes = R.string.vault_msg_name_required, isError = true)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val res = docsRepo.createFolder(
                name = name,
                scope = scope,
                visibility = visibility,
                clientUserUid = clientUserUid
            )
            _isBusy.value = false
            _banner.value = res.fold(
                onSuccess = { VaultBanner(messageRes = R.string.vault_msg_folder_created) },
                onFailure = { VaultBanner(rawMessage = it.localizedMessage, messageRes = R.string.vault_msg_action_failed, isError = true) }
            )
        }
    }

    fun createDocument(
        title: String,
        docType: VaultDocType,
        folderId: String,
        visibility: VaultVisibility,
        fileUrl: String,
        mimeType: String,
        sizeKbText: String,
        clientUserUid: String,
        ownerUid: String,
        allowDownloadRoleCodes: List<String>,
        changeNote: String
    ) {
        if (title.trim().isEmpty()) {
            _banner.value = VaultBanner(messageRes = R.string.vault_msg_name_required, isError = true)
            return
        }
        if (!fileUrl.trim().startsWith("https://")) {
            _banner.value = VaultBanner(messageRes = R.string.vault_msg_invalid_url, isError = true)
            return
        }
        val sizeBytes = (sizeKbText.trim().toLongOrNull() ?: 0L).coerceAtLeast(0L) * 1024L
        val effectiveVisibility = if (isClient) VaultVisibility.CLIENT else visibility
        val effectiveClientUid = if (isClient) currentUserId else clientUserUid
        val effectiveDocType = if (isClient && docType !in setOf(VaultDocType.CLIENT_DOC, VaultDocType.PROJECT_DOC)) {
            VaultDocType.CLIENT_DOC
        } else docType

        viewModelScope.launch {
            _isBusy.value = true
            val res = docsRepo.createDocument(
                title = title,
                docType = effectiveDocType,
                folderId = folderId,
                visibility = effectiveVisibility,
                fileUrl = fileUrl,
                mimeType = mimeType,
                sizeBytes = sizeBytes,
                clientUserUid = effectiveClientUid,
                ownerUid = ownerUid,
                allowDownloadRoleCodes = allowDownloadRoleCodes,
                changeNote = changeNote
            )
            _isBusy.value = false
            _banner.value = res.fold(
                onSuccess = { VaultBanner(messageRes = R.string.vault_msg_doc_created) },
                onFailure = { VaultBanner(rawMessage = it.localizedMessage, messageRes = R.string.vault_msg_action_failed, isError = true) }
            )
        }
    }

    fun addVersion(
        doc: VaultDocumentDoc,
        fileUrl: String,
        mimeType: String,
        sizeKbText: String,
        changeNote: String
    ) {
        if (!fileUrl.trim().startsWith("https://")) {
            _banner.value = VaultBanner(messageRes = R.string.vault_msg_invalid_url, isError = true)
            return
        }
        val sizeBytes = (sizeKbText.trim().toLongOrNull() ?: (doc.sizeBytes / 1024L)).coerceAtLeast(0L) * 1024L
        viewModelScope.launch {
            _isBusy.value = true
            val res = docsRepo.addVersion(
                doc = doc,
                fileUrl = fileUrl,
                mimeType = mimeType,
                sizeBytes = sizeBytes,
                changeNote = changeNote
            )
            _isBusy.value = false
            _banner.value = res.fold(
                onSuccess = { nextVer ->
                    _activeDocForVersions.value = doc.copy(currentVersion = nextVer, fileUrl = fileUrl.trim())
                    VaultBanner(messageRes = R.string.vault_msg_version_added)
                },
                onFailure = { VaultBanner(rawMessage = it.localizedMessage, messageRes = R.string.vault_msg_action_failed, isError = true) }
            )
        }
    }

    fun archiveDocument(docId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = docsRepo.archiveDocument(docId)
            _isBusy.value = false
            _banner.value = res.fold(
                onSuccess = { VaultBanner(messageRes = R.string.vault_msg_archived) },
                onFailure = { VaultBanner(rawMessage = it.localizedMessage, messageRes = R.string.vault_msg_action_failed, isError = true) }
            )
        }
    }
}
