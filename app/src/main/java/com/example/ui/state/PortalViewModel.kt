package com.example.ui.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firestore.AgencyFirestoreRepository
import com.example.data.firestore.ApprovalRecordDoc
import com.example.data.firestore.ClientDoc
import com.example.data.firestore.ClientDocumentMetaDoc
import com.example.data.firestore.DeliverableDoc
import com.example.data.firestore.InvoiceDoc
import com.example.data.firestore.MilestoneDoc
import com.example.data.firestore.PaymentReceiptDoc
import com.example.data.firestore.PortalFirestoreRepository
import com.example.data.firestore.ProjectDoc
import com.example.data.firestore.ProjectRequirementDoc
import com.example.data.firestore.parseRupeesToPaise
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

data class PortalBanner(
    val message: String,
    val isError: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class PortalViewModel(
    val currentUserId: String,
    val currentUserRole: String,
    private val portalRepo: PortalFirestoreRepository,
    private val agencyRepo: AgencyFirestoreRepository
) : ViewModel() {

    val isClient: Boolean = currentUserRole == "client"
    val canManageBilling: Boolean = currentUserRole in setOf("owner", "administrator", "accountant")
    val canViewBilling: Boolean = canManageBilling || isClient
    val isStaff: Boolean = !isClient

    private val _selectedClientId = MutableStateFlow<String?>(null)
    val selectedClientId: StateFlow<String?> = _selectedClientId.asStateFlow()

    private val _selectedProjectId = MutableStateFlow<String?>(null)
    val selectedProjectId: StateFlow<String?> = _selectedProjectId.asStateFlow()

    private val _banner = MutableStateFlow<PortalBanner?>(null)
    val banner: StateFlow<PortalBanner?> = _banner.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    val clients: StateFlow<List<ClientDoc>> =
        portalRepo.observePortalClients(currentUserId, currentUserRole)
            .catch { emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val activeClient: StateFlow<ClientDoc?> = combine(clients, _selectedClientId) { list, selId ->
        list.firstOrNull { it.id == selId } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val clientDocuments: StateFlow<List<ClientDocumentMetaDoc>> =
        activeClient.flatMapLatest { client ->
            if (client == null || client.id.isBlank()) flowOf(emptyList())
            else portalRepo.observeClientDocuments(client.id).catch { emit(emptyList()) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val projects: StateFlow<List<ProjectDoc>> =
        agencyRepo.observeProjects(currentUserId, currentUserRole)
            .catch { emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val scopedProjects: StateFlow<List<ProjectDoc>> =
        combine(projects, activeClient) { list, client ->
            if (isClient || client == null) list
            else list.filter { it.clientId == client.id }.ifEmpty { list }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val activeProject: StateFlow<ProjectDoc?> =
        combine(scopedProjects, _selectedProjectId) { list, selId ->
            list.firstOrNull { it.id == selId } ?: list.firstOrNull()
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val milestones: StateFlow<List<MilestoneDoc>> =
        activeProject.flatMapLatest { prj ->
            if (prj == null || prj.id.isBlank()) flowOf(emptyList())
            else agencyRepo.observeProjectMilestones(prj.id, isClient).catch { emit(emptyList()) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val deliverables: StateFlow<List<DeliverableDoc>> =
        activeProject.flatMapLatest { prj ->
            if (prj == null || prj.id.isBlank()) flowOf(emptyList())
            else agencyRepo.observeProjectDeliverables(prj.id, isClient).catch { emit(emptyList()) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val approvals: StateFlow<List<ApprovalRecordDoc>> =
        activeProject.flatMapLatest { prj ->
            if (prj == null || prj.id.isBlank()) flowOf(emptyList())
            else agencyRepo.observeProjectApprovals(prj.id).catch { emit(emptyList()) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val projectAttachments: StateFlow<List<ClientDocumentMetaDoc>> =
        activeProject.flatMapLatest { prj ->
            if (prj == null || prj.id.isBlank()) flowOf(emptyList())
            else agencyRepo.observeProjectAttachments(prj.id).catch { emit(emptyList()) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val requirements: StateFlow<List<ProjectRequirementDoc>> =
        activeProject.flatMapLatest { prj ->
            if (prj == null || prj.id.isBlank()) flowOf(emptyList())
            else portalRepo.observeRequirements(prj.id).catch { emit(emptyList()) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val invoices: StateFlow<List<InvoiceDoc>> =
        portalRepo.observeInvoices(currentUserId, currentUserRole)
            .catch { emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val payments: StateFlow<List<PaymentReceiptDoc>> =
        portalRepo.observePayments(currentUserId, currentUserRole)
            .catch { emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun selectClient(clientId: String) {
        _selectedClientId.value = clientId
    }

    fun selectProject(projectId: String) {
        _selectedProjectId.value = projectId
    }

    fun clearBanner() {
        _banner.value = null
    }

    fun updateOwnClientContact(
        clientId: String,
        phone: String,
        address: String,
        state: String,
        gstin: String,
        onDone: () -> Unit = {}
    ) = runAction(
        successMessage = "Contact details updated.",
        onDone = onDone
    ) {
        portalRepo.updateOwnClientContact(clientId, phone, address, state, gstin)
    }

    fun addClientDocument(
        clientId: String,
        title: String,
        category: String,
        url: String,
        onDone: () -> Unit = {}
    ) = runAction(
        successMessage = "File link added.",
        onDone = onDone
    ) {
        portalRepo.addClientDocument(clientId, title, category, url)
    }

    fun submitRequirement(
        projectId: String,
        title: String,
        details: String,
        priority: String,
        attachmentUrl: String,
        onDone: () -> Unit = {}
    ) = runAction(
        successMessage = "Requirement submitted.",
        onDone = onDone
    ) {
        portalRepo.submitRequirement(projectId, title, details, priority, attachmentUrl)
    }

    fun uploadProjectAttachment(
        projectId: String,
        title: String,
        category: String,
        url: String,
        onDone: () -> Unit = {}
    ) = runAction(
        successMessage = "Project file link uploaded.",
        onDone = onDone
    ) {
        portalRepo.uploadProjectAttachment(projectId, title, category, url)
    }

    fun reviewDeliverable(
        projectId: String,
        deliverable: DeliverableDoc,
        decision: String,
        comment: String,
        onDone: () -> Unit = {}
    ) = runAction(
        successMessage = if (decision == "approved") "Deliverable approved." else "Revision requested.",
        onDone = onDone
    ) {
        agencyRepo.recordDeliverableApproval(projectId, deliverable, decision, comment, currentUserRole)
    }

    fun createInvoice(
        client: ClientDoc,
        project: ProjectDoc?,
        status: String,
        currency: String,
        subtotalRaw: String,
        taxRaw: String,
        issueDate: String,
        dueDate: String,
        notes: String,
        pdfUrl: String,
        onDone: () -> Unit = {}
    ) {
        val subtotalPaise = parseRupeesToPaise(subtotalRaw)
        if (subtotalPaise == null || subtotalPaise <= 0L) {
            _banner.value = PortalBanner("Enter a valid positive subtotal.", isError = true)
            return
        }
        val taxPaise = if (taxRaw.isBlank()) 0L else parseRupeesToPaise(taxRaw)
        if (taxPaise == null || taxPaise < 0L) {
            _banner.value = PortalBanner("Enter a valid tax amount.", isError = true)
            return
        }
        val doc = InvoiceDoc(
            clientId = client.id,
            clientUserUid = client.clientUserUid,
            clientName = client.name.ifBlank { client.company },
            projectId = project?.id.orEmpty(),
            projectName = project?.name.orEmpty(),
            status = status,
            currency = currency,
            subtotalPaise = subtotalPaise,
            taxPaise = taxPaise,
            issueDate = issueDate,
            dueDate = dueDate,
            notes = notes,
            pdfUrl = pdfUrl
        )
        runAction(
            successMessage = "Invoice issued.",
            onDone = onDone
        ) {
            portalRepo.createInvoice(doc).map { Unit }
        }
    }

    fun recordPayment(
        invoice: InvoiceDoc,
        amountRaw: String,
        method: String,
        reference: String,
        receiptUrl: String,
        onDone: () -> Unit = {}
    ) {
        val amountPaise = parseRupeesToPaise(amountRaw)
        if (amountPaise == null || amountPaise <= 0L) {
            _banner.value = PortalBanner("Enter a valid payment amount.", isError = true)
            return
        }
        runAction(
            successMessage = "Payment receipt recorded.",
            onDone = onDone
        ) {
            portalRepo.recordPayment(invoice, amountPaise, method, reference, receiptUrl).map { Unit }
        }
    }

    private fun runAction(
        successMessage: String,
        onDone: () -> Unit,
        block: suspend () -> Result<Unit>
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            _banner.value = null
            val res = block()
            _isBusy.value = false
            res.onSuccess {
                _banner.value = PortalBanner(successMessage, isError = false)
                onDone()
            }.onFailure { err ->
                _banner.value = PortalBanner(
                    err.localizedMessage ?: "Action failed.",
                    isError = true
                )
            }
        }
    }
}
