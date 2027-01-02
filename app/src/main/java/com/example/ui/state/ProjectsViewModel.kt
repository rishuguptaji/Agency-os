package com.example.ui.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firestore.AgencyFirestoreRepository
import com.example.data.firestore.ApprovalRecordDoc
import com.example.data.firestore.ClientDoc
import com.example.data.firestore.ClientDocumentMetaDoc
import com.example.data.firestore.CrmActivityDoc
import com.example.data.firestore.DeliverableDoc
import com.example.data.firestore.DiscussionCommentDoc
import com.example.data.firestore.MilestoneDoc
import com.example.data.firestore.ProjectBudgetDoc
import com.example.data.firestore.ProjectDoc
import com.example.data.firestore.ProjectPriority
import com.example.data.firestore.ProjectStatus
import com.example.data.firestore.UserProfileDoc
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ProjectViewMode { LIST, KANBAN, CALENDAR }

data class ProjectsUiState(
    val viewMode: ProjectViewMode = ProjectViewMode.LIST,
    val searchQuery: String = "",
    val statusFilter: ProjectStatus? = null,
    val priorityFilter: ProjectPriority? = null,
    val showArchived: Boolean = false,
    val isBusy: Boolean = false,
    val feedbackMessage: String? = null,
    val errorMessage: String? = null
)

data class DashboardDeliverableItem(
    val projectId: String,
    val projectCode: String,
    val projectName: String,
    val clientName: String,
    val deliverable: DeliverableDoc
)

data class DashboardMilestoneItem(
    val projectId: String,
    val projectCode: String,
    val projectName: String,
    val clientName: String,
    val milestone: MilestoneDoc
)

class ProjectsViewModel(
    val currentUserId: String,
    val currentUserRole: String,
    private val currentUserName: String,
    private val firestoreRepo: AgencyFirestoreRepository
) : ViewModel() {

    val canAccessProjects: Boolean = currentUserRole in setOf(
        "owner", "administrator", "project_manager", "team_leader", "employee", "accountant", "client"
    )
    val canCreateProjects: Boolean = currentUserRole in setOf("owner", "administrator", "project_manager")
    val canManageAllProjects: Boolean = currentUserRole in setOf("owner", "administrator")
    val canWriteBudget: Boolean = currentUserRole in setOf("owner", "administrator", "accountant")
    val isClientRole: Boolean = currentUserRole == "client"

    /** Determines whether current user may view segregated /finance/budget for this specific project. */
    fun canReadBudgetFor(project: ProjectDoc): Boolean =
        currentUserRole in setOf("owner", "administrator", "accountant") ||
            (currentUserRole == "project_manager" && project.managerUid == currentUserId)

    fun canManageProject(project: ProjectDoc): Boolean =
        currentUserRole in setOf("owner", "administrator") ||
            (currentUserRole == "project_manager" && project.managerUid == currentUserId)

    fun canContributeDeliverable(project: ProjectDoc): Boolean =
        canManageProject(project) ||
            (currentUserRole in setOf("team_leader", "employee") && currentUserId in project.teamMemberUids)

    fun canApproveDeliverable(project: ProjectDoc): Boolean =
        canManageProject(project) ||
            (currentUserRole == "client" && project.clientUserUid == currentUserId)

    private val _uiState = MutableStateFlow(ProjectsUiState())
    val uiState: StateFlow<ProjectsUiState> = _uiState.asStateFlow()

    private val _projectsState = MutableStateFlow<CrmListState<ProjectDoc>>(CrmListState.Loading)
    val projectsState: StateFlow<CrmListState<ProjectDoc>> = _projectsState.asStateFlow()

    private val _teamMembers = MutableStateFlow<List<UserProfileDoc>>(emptyList())
    val teamMembers: StateFlow<List<UserProfileDoc>> = _teamMembers.asStateFlow()

    private val _clientsList = MutableStateFlow<List<ClientDoc>>(emptyList())
    val clientsList: StateFlow<List<ClientDoc>> = _clientsList.asStateFlow()

    private val _selectedBudget = MutableStateFlow<ProjectBudgetDoc?>(null)
    val selectedBudget: StateFlow<ProjectBudgetDoc?> = _selectedBudget.asStateFlow()

    private val _selectedMilestones = MutableStateFlow<List<MilestoneDoc>>(emptyList())
    val selectedMilestones: StateFlow<List<MilestoneDoc>> = _selectedMilestones.asStateFlow()

    private val _selectedDeliverables = MutableStateFlow<List<DeliverableDoc>>(emptyList())
    val selectedDeliverables: StateFlow<List<DeliverableDoc>> = _selectedDeliverables.asStateFlow()

    private val _selectedApprovals = MutableStateFlow<List<ApprovalRecordDoc>>(emptyList())
    val selectedApprovals: StateFlow<List<ApprovalRecordDoc>> = _selectedApprovals.asStateFlow()

    private val _selectedDiscussions = MutableStateFlow<List<DiscussionCommentDoc>>(emptyList())
    val selectedDiscussions: StateFlow<List<DiscussionCommentDoc>> = _selectedDiscussions.asStateFlow()

    private val _selectedAttachments = MutableStateFlow<List<ClientDocumentMetaDoc>>(emptyList())
    val selectedAttachments: StateFlow<List<ClientDocumentMetaDoc>> = _selectedAttachments.asStateFlow()

    private val _selectedActivities = MutableStateFlow<List<CrmActivityDoc>>(emptyList())
    val selectedActivities: StateFlow<List<CrmActivityDoc>> = _selectedActivities.asStateFlow()

    private val _dashboardDeliverables = MutableStateFlow<List<DashboardDeliverableItem>>(emptyList())
    val dashboardDeliverables: StateFlow<List<DashboardDeliverableItem>> = _dashboardDeliverables.asStateFlow()

    private val _dashboardMilestones = MutableStateFlow<List<DashboardMilestoneItem>>(emptyList())
    val dashboardMilestones: StateFlow<List<DashboardMilestoneItem>> = _dashboardMilestones.asStateFlow()

    private val _projectBudgets = MutableStateFlow<Map<String, ProjectBudgetDoc>>(emptyMap())
    val projectBudgets: StateFlow<Map<String, ProjectBudgetDoc>> = _projectBudgets.asStateFlow()

    private var detailJobs: List<Job> = emptyList()
    private var dashboardJobs: List<Job> = emptyList()
    private val deliverablesByProject = mutableMapOf<String, List<DashboardDeliverableItem>>()
    private val milestonesByProject = mutableMapOf<String, List<DashboardMilestoneItem>>()
    private val budgetsByProject = mutableMapOf<String, ProjectBudgetDoc>()

    init {
        viewModelScope.launch {
            firestoreRepo.observeProjects(currentUserId, currentUserRole)
                .catch { err ->
                    if (err is CancellationException) throw err
                    _projectsState.value = CrmListState.Error(err.localizedMessage ?: "Failed to load projects.")
                }
                .collect { projects ->
                    _projectsState.value = CrmListState.Ready(projects)
                    syncDashboardProjectFeeds(projects)
                }
        }

        if (canManageAllProjects) {
            viewModelScope.launch {
                firestoreRepo.observeAllUsers()
                    .catch { err -> if (err is CancellationException) throw err }
                    .collect { users -> _teamMembers.value = users.filter { it.status == "active" } }
            }
        }

        if (canCreateProjects) {
            viewModelScope.launch {
                firestoreRepo.observeClients(currentUserId, currentUserRole)
                    .catch { err -> if (err is CancellationException) throw err }
                    .collect { clients -> _clientsList.value = clients.filter { !it.isArchived } }
            }
        }
    }

    fun clearMessages() = _uiState.update { it.copy(feedbackMessage = null, errorMessage = null) }
    fun setViewMode(mode: ProjectViewMode) = _uiState.update { it.copy(viewMode = mode) }
    fun setSearch(value: String) = _uiState.update { it.copy(searchQuery = value) }
    fun setStatusFilter(status: ProjectStatus?) = _uiState.update { it.copy(statusFilter = status) }
    fun setPriorityFilter(priority: ProjectPriority?) = _uiState.update { it.copy(priorityFilter = priority) }
    fun setShowArchived(show: Boolean) = _uiState.update { it.copy(showArchived = show) }

    private fun syncDashboardProjectFeeds(allProjects: List<ProjectDoc>) {
        dashboardJobs.forEach { it.cancel() }
        dashboardJobs = emptyList()
        deliverablesByProject.clear()
        milestonesByProject.clear()
        budgetsByProject.clear()

        val budgetEligibleProjects = allProjects
            .filter { !it.isArchived && it.id.isNotBlank() && canReadBudgetFor(it) }
            .take(16)
        val activeProjects = allProjects
            .filter { !it.isArchived && it.status != "completed" && it.status != "cancelled" && it.id.isNotBlank() }
            .take(12)

        if (activeProjects.isEmpty() && budgetEligibleProjects.isEmpty()) {
            _dashboardDeliverables.value = emptyList()
            _dashboardMilestones.value = emptyList()
            _projectBudgets.value = emptyMap()
            return
        }

        val jobs = mutableListOf<Job>()
        budgetEligibleProjects.forEach { proj ->
            jobs += viewModelScope.launch {
                firestoreRepo.observeProjectBudget(proj.id)
                    .catch { err -> if (err is CancellationException) throw err }
                    .collect { budget ->
                        if (budget != null) {
                            budgetsByProject[proj.id] = budget
                        } else {
                            budgetsByProject.remove(proj.id)
                        }
                        _projectBudgets.value = budgetsByProject.toMap()
                    }
            }
        }
        activeProjects.forEach { proj ->
            jobs += viewModelScope.launch {
                firestoreRepo.observeProjectDeliverables(proj.id, isClientRole)
                    .catch { err -> if (err is CancellationException) throw err }
                    .collect { list ->
                        deliverablesByProject[proj.id] = list.map { del ->
                            DashboardDeliverableItem(
                                projectId = proj.id,
                                projectCode = proj.projectCode,
                                projectName = proj.name,
                                clientName = proj.clientName,
                                deliverable = del
                            )
                        }
                        _dashboardDeliverables.value = deliverablesByProject.values.flatten()
                            .sortedWith(
                                compareBy<DashboardDeliverableItem> {
                                    when (it.deliverable.status) {
                                        "changes_requested" -> 0
                                        "submitted" -> 1
                                        "draft" -> 2
                                        "approved" -> 3
                                        else -> 4
                                    }
                                }.thenBy { it.deliverable.dueDate.ifBlank { "9999-12-31" } }
                            )
                    }
            }
            jobs += viewModelScope.launch {
                firestoreRepo.observeProjectMilestones(proj.id, isClientRole)
                    .catch { err -> if (err is CancellationException) throw err }
                    .collect { list ->
                        milestonesByProject[proj.id] = list.map { ms ->
                            DashboardMilestoneItem(
                                projectId = proj.id,
                                projectCode = proj.projectCode,
                                projectName = proj.name,
                                clientName = proj.clientName,
                                milestone = ms
                            )
                        }
                        _dashboardMilestones.value = milestonesByProject.values.flatten()
                            .sortedBy { it.milestone.dueDate.ifBlank { "9999-12-31" } }
                    }
            }
        }
        dashboardJobs = jobs
    }

    fun watchProjectDetails(project: ProjectDoc?) {
        detailJobs.forEach { it.cancel() }
        detailJobs = emptyList()
        _selectedBudget.value = null
        _selectedMilestones.value = emptyList()
        _selectedDeliverables.value = emptyList()
        _selectedApprovals.value = emptyList()
        _selectedDiscussions.value = emptyList()
        _selectedAttachments.value = emptyList()
        _selectedActivities.value = emptyList()
        if (project == null) return

        val pid = project.id
        val jobs = mutableListOf<Job>()

        // Strictly only fetch segregated /finance/budget when caller has finance/project authority.
        if (canReadBudgetFor(project)) {
            jobs += viewModelScope.launch {
                firestoreRepo.observeProjectBudget(pid)
                    .catch { err -> if (err is CancellationException) throw err; _selectedBudget.value = null }
                    .collect { _selectedBudget.value = it }
            }
        }

        jobs += viewModelScope.launch {
            firestoreRepo.observeProjectMilestones(pid, isClientRole)
                .catch { err -> if (err is CancellationException) throw err }
                .collect { _selectedMilestones.value = it }
        }
        jobs += viewModelScope.launch {
            firestoreRepo.observeProjectDeliverables(pid, isClientRole)
                .catch { err -> if (err is CancellationException) throw err }
                .collect { _selectedDeliverables.value = it }
        }
        jobs += viewModelScope.launch {
            firestoreRepo.observeProjectApprovals(pid)
                .catch { err -> if (err is CancellationException) throw err }
                .collect { _selectedApprovals.value = it }
        }
        jobs += viewModelScope.launch {
            firestoreRepo.observeProjectDiscussions(pid, isClientRole)
                .catch { err -> if (err is CancellationException) throw err }
                .collect { _selectedDiscussions.value = it }
        }
        jobs += viewModelScope.launch {
            firestoreRepo.observeProjectAttachments(pid)
                .catch { err -> if (err is CancellationException) throw err }
                .collect { _selectedAttachments.value = it }
        }
        jobs += viewModelScope.launch {
            firestoreRepo.observeProjectActivities(pid)
                .catch { err -> if (err is CancellationException) throw err }
                .collect { _selectedActivities.value = it }
        }
        detailJobs = jobs
    }

    fun saveProject(project: ProjectDoc, initialBudgetPaise: Long?, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, feedbackMessage = null) }
            val result = if (project.id.isBlank()) {
                firestoreRepo.createProject(project, currentUserRole, currentUserName, initialBudgetPaise).map { Unit }
            } else {
                firestoreRepo.updateProject(project, currentUserRole)
            }
            result.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            feedbackMessage = if (project.id.isBlank()) "Project created." else "Project updated."
                        )
                    }
                    onSuccess()
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isBusy = false, errorMessage = err.localizedMessage ?: "Could not save project.") }
                }
            )
        }
    }

    fun changeStatus(project: ProjectDoc, nextStatus: ProjectStatus, nextProgress: Long = project.progressPercent) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            val oldStatus = ProjectStatus.fromWire(project.status)
            firestoreRepo.changeProjectStatus(project.id, oldStatus, nextStatus, nextProgress).fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(isBusy = false, feedbackMessage = "Status updated & logged: ${nextStatus.wire.replace('_', ' ')}.")
                    }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isBusy = false, errorMessage = err.localizedMessage ?: "Status update failed.") }
                }
            )
        }
    }

    fun toggleArchive(project: ProjectDoc) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            val next = !project.isArchived
            firestoreRepo.setProjectArchived(project.id, next, project.name).fold(
                onSuccess = {
                    _uiState.update { it.copy(isBusy = false, feedbackMessage = if (next) "Project archived." else "Project restored.") }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isBusy = false, errorMessage = err.localizedMessage ?: "Could not update archive status.") }
                }
            )
        }
    }

    fun saveBudget(projectId: String, budgetPaise: Long, spentPaise: Long, currency: String, notes: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            firestoreRepo.saveProjectBudget(projectId, budgetPaise, spentPaise, currency, notes).fold(
                onSuccess = {
                    _uiState.update { it.copy(isBusy = false, feedbackMessage = "Budget saved.") }
                    onSuccess()
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isBusy = false, errorMessage = err.localizedMessage ?: "Could not save budget.") }
                }
            )
        }
    }

    fun saveMilestone(projectId: String, milestone: MilestoneDoc, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            firestoreRepo.saveMilestone(projectId, milestone).fold(
                onSuccess = {
                    _uiState.update { it.copy(isBusy = false, feedbackMessage = "Milestone saved.") }
                    onSuccess()
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isBusy = false, errorMessage = err.localizedMessage ?: "Could not save milestone.") }
                }
            )
        }
    }

    fun createDeliverable(projectId: String, deliverable: DeliverableDoc, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            firestoreRepo.createDeliverable(projectId, deliverable).fold(
                onSuccess = {
                    _uiState.update { it.copy(isBusy = false, feedbackMessage = "Deliverable submitted.") }
                    onSuccess()
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isBusy = false, errorMessage = err.localizedMessage ?: "Could not add deliverable.") }
                }
            )
        }
    }

    fun recordApproval(projectId: String, deliverable: DeliverableDoc, decision: String, comment: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            firestoreRepo.recordDeliverableApproval(projectId, deliverable, decision, comment, currentUserRole).fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            feedbackMessage = if (decision == "approved") "Deliverable approved." else "Changes requested & logged."
                        )
                    }
                    onSuccess()
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isBusy = false, errorMessage = err.localizedMessage ?: "Approval action failed.") }
                }
            )
        }
    }

    fun postDiscussion(projectId: String, body: String, isInternal: Boolean, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            firestoreRepo.postProjectDiscussion(projectId, body, isInternal, currentUserRole).fold(
                onSuccess = {
                    _uiState.update { it.copy(isBusy = false, feedbackMessage = "Comment posted.") }
                    onSuccess()
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isBusy = false, errorMessage = err.localizedMessage ?: "Could not post comment.") }
                }
            )
        }
    }

    fun addAttachment(projectId: String, title: String, category: String, url: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            firestoreRepo.addProjectAttachment(projectId, title, category, url).fold(
                onSuccess = {
                    _uiState.update { it.copy(isBusy = false, feedbackMessage = "Attachment link saved.") }
                    onSuccess()
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isBusy = false, errorMessage = err.localizedMessage ?: "Could not save attachment.") }
                }
            )
        }
    }

    fun removeAttachment(projectId: String, docId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            firestoreRepo.removeProjectAttachment(projectId, docId).fold(
                onSuccess = { _uiState.update { it.copy(isBusy = false, feedbackMessage = "Attachment removed.") } },
                onFailure = { err ->
                    _uiState.update { it.copy(isBusy = false, errorMessage = err.localizedMessage ?: "Could not remove attachment.") }
                }
            )
        }
    }
}
