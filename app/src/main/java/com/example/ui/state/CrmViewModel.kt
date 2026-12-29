package com.example.ui.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firestore.AgencyFirestoreRepository
import com.example.data.firestore.ClientDoc
import com.example.data.firestore.ClientDocumentMetaDoc
import com.example.data.firestore.CrmActivityDoc
import com.example.data.firestore.LeadConversionOutcome
import com.example.data.firestore.LeadDoc
import com.example.data.firestore.LeadStage
import com.example.data.firestore.UserProfileDoc
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface CrmListState<out T> {
    data object Loading : CrmListState<Nothing>
    data class Ready<T>(val items: List<T>) : CrmListState<T>
    data class Error(val message: String) : CrmListState<Nothing>
}

data class CrmUiState(
    val leadSearch: String = "",
    val selectedStageFilter: LeadStage? = null,
    val showArchivedLeads: Boolean = false,
    val clientSearch: String = "",
    val clientStatusFilter: String? = null,
    val clientCategoryFilter: String? = null,
    val showArchivedClients: Boolean = false,
    val isBusy: Boolean = false,
    val feedbackMessage: String? = null,
    val errorMessage: String? = null,
    val lastConversion: LeadConversionOutcome? = null
)

class CrmViewModel(
    val currentUserId: String,
    val currentUserRole: String,
    private val currentUserName: String,
    private val firestoreRepo: AgencyFirestoreRepository
) : ViewModel() {

    val canAccessLeads: Boolean = currentUserRole in setOf("owner", "administrator", "project_manager", "employee")
    val canAccessClients: Boolean = currentUserRole in setOf("owner", "administrator", "project_manager", "accountant", "employee")
    val canCreateOrEditLeads: Boolean = currentUserRole in setOf("owner", "administrator", "employee")
    val canArchiveOrConvertLeads: Boolean = currentUserRole in setOf("owner", "administrator")
    val canManageClients: Boolean = currentUserRole in setOf("owner", "administrator")
    val isEmployeeScoped: Boolean = currentUserRole == "employee"

    private val _uiState = MutableStateFlow(CrmUiState())
    val uiState: StateFlow<CrmUiState> = _uiState.asStateFlow()

    private val _leadsState = MutableStateFlow<CrmListState<LeadDoc>>(CrmListState.Loading)
    val leadsState: StateFlow<CrmListState<LeadDoc>> = _leadsState.asStateFlow()

    private val _clientsState = MutableStateFlow<CrmListState<ClientDoc>>(CrmListState.Loading)
    val clientsState: StateFlow<CrmListState<ClientDoc>> = _clientsState.asStateFlow()

    private val _teamMembers = MutableStateFlow<List<UserProfileDoc>>(emptyList())
    val teamMembers: StateFlow<List<UserProfileDoc>> = _teamMembers.asStateFlow()

    private val _selectedLeadActivities = MutableStateFlow<List<CrmActivityDoc>>(emptyList())
    val selectedLeadActivities: StateFlow<List<CrmActivityDoc>> = _selectedLeadActivities.asStateFlow()

    private val _selectedClientActivities = MutableStateFlow<List<CrmActivityDoc>>(emptyList())
    val selectedClientActivities: StateFlow<List<CrmActivityDoc>> = _selectedClientActivities.asStateFlow()

    private val _selectedClientDocs = MutableStateFlow<List<ClientDocumentMetaDoc>>(emptyList())
    val selectedClientDocs: StateFlow<List<ClientDocumentMetaDoc>> = _selectedClientDocs.asStateFlow()

    private var leadActJob: Job? = null
    private var clientActJob: Job? = null
    private var clientDocJob: Job? = null

    init {
        if (canAccessLeads) {
            viewModelScope.launch {
                firestoreRepo.observeLeads(currentUserId, currentUserRole)
                    .catch { err ->
                        if (err is CancellationException) throw err
                        _leadsState.value = CrmListState.Error(err.localizedMessage ?: "Failed to load leads.")
                    }
                    .collect { _leadsState.value = CrmListState.Ready(it) }
            }
        } else {
            _leadsState.value = CrmListState.Ready(emptyList())
        }

        if (canAccessClients) {
            viewModelScope.launch {
                firestoreRepo.observeClients(currentUserId, currentUserRole)
                    .catch { err ->
                        if (err is CancellationException) throw err
                        _clientsState.value = CrmListState.Error(err.localizedMessage ?: "Failed to load clients.")
                    }
                    .collect { _clientsState.value = CrmListState.Ready(it) }
            }
        } else {
            _clientsState.value = CrmListState.Ready(emptyList())
        }

        if (canManageClients) {
            viewModelScope.launch {
                firestoreRepo.observeAllUsers()
                    .catch { err -> if (err is CancellationException) throw err }
                    .collect { users ->
                        _teamMembers.value = users.filter { it.status == "active" && it.role != "client" }
                    }
            }
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(feedbackMessage = null, errorMessage = null, lastConversion = null) }
    }

    fun setLeadSearch(value: String) = _uiState.update { it.copy(leadSearch = value) }
    fun setLeadStageFilter(stage: LeadStage?) = _uiState.update { it.copy(selectedStageFilter = stage) }
    fun setShowArchivedLeads(show: Boolean) = _uiState.update { it.copy(showArchivedLeads = show) }

    fun setClientSearch(value: String) = _uiState.update { it.copy(clientSearch = value) }
    fun setClientStatusFilter(status: String?) = _uiState.update { it.copy(clientStatusFilter = status) }
    fun setClientCategoryFilter(category: String?) = _uiState.update { it.copy(clientCategoryFilter = category) }
    fun setShowArchivedClients(show: Boolean) = _uiState.update { it.copy(showArchivedClients = show) }

    fun watchLeadDetails(leadId: String?) {
        leadActJob?.cancel()
        if (leadId.isNullOrBlank()) {
            _selectedLeadActivities.value = emptyList()
            return
        }
        leadActJob = viewModelScope.launch {
            firestoreRepo.observeLeadActivities(leadId)
                .catch { err -> if (err is CancellationException) throw err }
                .collect { _selectedLeadActivities.value = it }
        }
    }

    fun watchClientDetails(clientId: String?) {
        clientActJob?.cancel()
        clientDocJob?.cancel()
        if (clientId.isNullOrBlank()) {
            _selectedClientActivities.value = emptyList()
            _selectedClientDocs.value = emptyList()
            return
        }
        clientActJob = viewModelScope.launch {
            firestoreRepo.observeClientActivities(clientId)
                .catch { err -> if (err is CancellationException) throw err }
                .collect { _selectedClientActivities.value = it }
        }
        clientDocJob = viewModelScope.launch {
            firestoreRepo.observeClientDocuments(clientId)
                .catch { err -> if (err is CancellationException) throw err }
                .collect { _selectedClientDocs.value = it }
        }
    }

    fun saveLead(lead: LeadDoc, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, feedbackMessage = null) }
            val result = if (lead.id.isBlank()) {
                firestoreRepo.createLead(lead, currentUserRole, currentUserName).map { Unit }
            } else {
                firestoreRepo.updateLead(lead, currentUserRole)
            }
            result.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            feedbackMessage = if (lead.id.isBlank()) "Lead created." else "Lead updated."
                        )
                    }
                    onSuccess()
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(isBusy = false, errorMessage = err.localizedMessage ?: "Could not save lead.")
                    }
                }
            )
        }
    }

    fun moveLeadStage(lead: LeadDoc, targetStage: LeadStage, lostReason: String = "") {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, feedbackMessage = null) }
            firestoreRepo.changeLeadStage(lead.id, targetStage, lostReason, lead.name).fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(isBusy = false, feedbackMessage = "Stage updated to ${targetStage.wire.replace('_', ' ')}.")
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(isBusy = false, errorMessage = err.localizedMessage ?: "Stage update failed.")
                    }
                }
            )
        }
    }

    fun toggleLeadArchive(lead: LeadDoc) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, feedbackMessage = null) }
            val next = !lead.isArchived
            firestoreRepo.setLeadArchived(lead.id, next, lead.name).fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            feedbackMessage = if (next) "Lead archived." else "Lead restored."
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(isBusy = false, errorMessage = err.localizedMessage ?: "Could not update archive state.")
                    }
                }
            )
        }
    }

    fun addLeadNote(leadId: String, note: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            firestoreRepo.addLeadActivity(leadId, "note", note).fold(
                onSuccess = {
                    _uiState.update { it.copy(isBusy = false, feedbackMessage = "Activity logged.") }
                    onSuccess()
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isBusy = false, errorMessage = err.localizedMessage ?: "Could not log note.") }
                }
            )
        }
    }

    fun convertWonLead(lead: LeadDoc) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, feedbackMessage = null, lastConversion = null) }
            firestoreRepo.convertWonLeadToClient(lead.id).fold(
                onSuccess = { outcome ->
                    val msg = when {
                        outcome.alreadyConverted -> "Already converted to client ${outcome.clientCode.ifBlank { outcome.clientId }} (no duplicate created)."
                        outcome.reusedExisting -> "Linked to existing client ${outcome.clientCode.ifBlank { outcome.clientId }} matching email/phone."
                        else -> "Converted to new client ${outcome.clientCode}."
                    }
                    _uiState.update {
                        it.copy(isBusy = false, feedbackMessage = msg, lastConversion = outcome)
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(isBusy = false, errorMessage = err.localizedMessage ?: "Lead conversion failed.")
                    }
                }
            )
        }
    }

    fun saveClient(client: ClientDoc, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, feedbackMessage = null) }
            val result = if (client.id.isBlank()) {
                firestoreRepo.createClient(client).map { Unit }
            } else {
                firestoreRepo.updateClient(client)
            }
            result.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            feedbackMessage = if (client.id.isBlank()) "Client created." else "Client updated."
                        )
                    }
                    onSuccess()
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(isBusy = false, errorMessage = err.localizedMessage ?: "Could not save client.")
                    }
                }
            )
        }
    }

    fun toggleClientArchive(client: ClientDoc) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, feedbackMessage = null) }
            val next = !client.isArchived
            firestoreRepo.setClientArchived(client.id, next, client.name).fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            feedbackMessage = if (next) "Client archived." else "Client restored."
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(isBusy = false, errorMessage = err.localizedMessage ?: "Could not update archive state.")
                    }
                }
            )
        }
    }

    fun addClientNote(clientId: String, note: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            firestoreRepo.addClientActivity(clientId, "note", note).fold(
                onSuccess = {
                    _uiState.update { it.copy(isBusy = false, feedbackMessage = "Activity logged.") }
                    onSuccess()
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isBusy = false, errorMessage = err.localizedMessage ?: "Could not log note.") }
                }
            )
        }
    }

    fun addClientDocument(
        clientId: String,
        title: String,
        category: String,
        url: String,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            firestoreRepo.addClientDocument(clientId, title, category, url).fold(
                onSuccess = {
                    _uiState.update { it.copy(isBusy = false, feedbackMessage = "Document link saved.") }
                    onSuccess()
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isBusy = false, errorMessage = err.localizedMessage ?: "Could not save document.") }
                }
            )
        }
    }

    fun removeClientDocument(clientId: String, docId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            firestoreRepo.deleteClientDocument(clientId, docId).fold(
                onSuccess = { _uiState.update { it.copy(isBusy = false, feedbackMessage = "Document link removed.") } },
                onFailure = { err ->
                    _uiState.update { it.copy(isBusy = false, errorMessage = err.localizedMessage ?: "Could not remove document.") }
                }
            )
        }
    }
}
