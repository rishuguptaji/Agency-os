package com.example.ui.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firestore.AgencyFirestoreRepository
import com.example.data.firestore.ClientDocumentMetaDoc
import com.example.data.firestore.DiscussionCommentDoc
import com.example.data.firestore.ProjectDoc
import com.example.data.firestore.TaskChecklistItemDoc
import com.example.data.firestore.TaskDoc
import com.example.data.firestore.TaskStatus
import com.example.data.firestore.TasksFirestoreRepository
import com.example.data.firestore.TimeEntryDoc
import com.example.data.firestore.UserProfileDoc
import com.example.data.firestore.isTaskOverdue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class TaskViewMode { LIST, KANBAN }

data class TasksUiState(
    val viewMode: TaskViewMode = TaskViewMode.LIST,
    val searchQuery: String = "",
    val statusFilter: TaskStatus? = null,
    val overdueOnly: Boolean = false,
    val showArchived: Boolean = false,
    val isBusy: Boolean = false,
    val feedbackMessage: String? = null,
    val errorMessage: String? = null
)

class TasksViewModel(
    val currentUserId: String,
    val currentUserRole: String,
    private val tasksRepo: TasksFirestoreRepository,
    private val agencyRepo: AgencyFirestoreRepository
) : ViewModel() {

    val canCreateTasks: Boolean = currentUserRole in setOf(
        "owner", "administrator", "project_manager", "team_leader"
    )
    val canArchiveTasks: Boolean = currentUserRole in setOf(
        "owner", "administrator", "project_manager"
    )
    val isClientRole: Boolean = currentUserRole == "client"

    fun canReview(task: TaskDoc): Boolean =
        currentUserRole in setOf("owner", "administrator", "project_manager") ||
            (currentUserRole == "team_leader" && task.teamLeaderUid == currentUserId)

    fun canEditDetails(task: TaskDoc): Boolean = canReview(task)

    fun canUpdateProgress(task: TaskDoc): Boolean =
        canReview(task) || (!isClientRole && currentUserId in task.assigneeUids)

    fun canTrackTime(task: TaskDoc): Boolean =
        !isClientRole && (canReview(task) || currentUserId in task.assigneeUids)

    private val _uiState = MutableStateFlow(TasksUiState())
    val uiState: StateFlow<TasksUiState> = _uiState.asStateFlow()

    private val _tasksState = MutableStateFlow<CrmListState<TaskDoc>>(CrmListState.Loading)
    val tasksState: StateFlow<CrmListState<TaskDoc>> = _tasksState.asStateFlow()

    private val _projects = MutableStateFlow<List<ProjectDoc>>(emptyList())
    val projects: StateFlow<List<ProjectDoc>> = _projects.asStateFlow()

    private val _users = MutableStateFlow<List<UserProfileDoc>>(emptyList())
    val users: StateFlow<List<UserProfileDoc>> = _users.asStateFlow()

    private val _selectedTaskId = MutableStateFlow<String?>(null)
    val selectedTaskId: StateFlow<String?> = _selectedTaskId.asStateFlow()

    private val _checklist = MutableStateFlow<List<TaskChecklistItemDoc>>(emptyList())
    val checklist: StateFlow<List<TaskChecklistItemDoc>> = _checklist.asStateFlow()

    private val _files = MutableStateFlow<List<ClientDocumentMetaDoc>>(emptyList())
    val files: StateFlow<List<ClientDocumentMetaDoc>> = _files.asStateFlow()

    private val _comments = MutableStateFlow<List<DiscussionCommentDoc>>(emptyList())
    val comments: StateFlow<List<DiscussionCommentDoc>> = _comments.asStateFlow()

    private val _timeEntries = MutableStateFlow<List<TimeEntryDoc>>(emptyList())
    val timeEntries: StateFlow<List<TimeEntryDoc>> = _timeEntries.asStateFlow()

    private var detailJobs: List<Job> = emptyList()

    init {
        startObservers()
    }

    private fun startObservers() {
        viewModelScope.launch {
            tasksRepo.observeTasks(currentUserId, currentUserRole)
                .catch { e ->
                    if (e is CancellationException) throw e
                    _tasksState.value = CrmListState.Error(e.message ?: "Failed to load tasks.")
                }
                .collect { items ->
                    _tasksState.value = CrmListState.Ready(items)
                }
        }
        viewModelScope.launch {
            agencyRepo.observeProjects(currentUserId, currentUserRole)
                .catch { e -> if (e is CancellationException) throw e }
                .collect { _projects.value = it.filter { p -> !p.isArchived } }
        }
        if (currentUserRole == "owner" || currentUserRole == "administrator") {
            viewModelScope.launch {
                agencyRepo.observeAllUsers()
                    .catch { e -> if (e is CancellationException) throw e }
                    .collect { _users.value = it.filter { u -> u.status == "active" } }
            }
        }
    }

    fun setViewMode(mode: TaskViewMode) = _uiState.update { it.copy(viewMode = mode) }
    fun setSearch(query: String) = _uiState.update { it.copy(searchQuery = query) }
    fun setStatusFilter(status: TaskStatus?) = _uiState.update { it.copy(statusFilter = status) }
    fun setOverdueOnly(overdue: Boolean) = _uiState.update { it.copy(overdueOnly = overdue) }
    fun setShowArchived(show: Boolean) = _uiState.update { it.copy(showArchived = show) }
    fun clearMessages() = _uiState.update { it.copy(feedbackMessage = null, errorMessage = null) }

    fun openTask(task: TaskDoc) {
        _selectedTaskId.value = task.id
        detailJobs.forEach { it.cancel() }
        val jobs = mutableListOf<Job>()
        jobs += viewModelScope.launch {
            tasksRepo.observeChecklist(task.id)
                .catch { e -> if (e is CancellationException) throw e }
                .collect { _checklist.value = it }
        }
        jobs += viewModelScope.launch {
            tasksRepo.observeFiles(task.id)
                .catch { e -> if (e is CancellationException) throw e }
                .collect { _files.value = it }
        }
        jobs += viewModelScope.launch {
            tasksRepo.observeComments(task.id, currentUserRole)
                .catch { e -> if (e is CancellationException) throw e }
                .collect { _comments.value = it }
        }
        if (!isClientRole) {
            jobs += viewModelScope.launch {
                tasksRepo.observeTimeEntries(task.id)
                    .catch { e -> if (e is CancellationException) throw e }
                    .collect { _timeEntries.value = it }
            }
        } else {
            _timeEntries.value = emptyList()
        }
        detailJobs = jobs
    }

    fun closeTask() {
        detailJobs.forEach { it.cancel() }
        detailJobs = emptyList()
        _selectedTaskId.value = null
        _checklist.value = emptyList()
        _files.value = emptyList()
        _comments.value = emptyList()
        _timeEntries.value = emptyList()
    }

    fun createTask(task: TaskDoc, onSuccess: () -> Unit) = runAction("Task created.") {
        tasksRepo.createTask(task, currentUserRole).map { Unit }.also {
            if (it.isSuccess) onSuccess()
        }
    }

    fun updateTask(task: TaskDoc, onSuccess: () -> Unit) = runAction("Task updated.") {
        tasksRepo.updateTaskDetails(task).also {
            if (it.isSuccess) onSuccess()
        }
    }

    fun transitionStatus(task: TaskDoc, target: TaskStatus, progress: Long) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, feedbackMessage = null) }
            val result = tasksRepo.transitionTaskStatus(task, target, progress, canReview(task))
            _uiState.update {
                if (result.isSuccess) {
                    val spawned = result.getOrNull()
                    val msg = if (!spawned.isNullOrBlank()) {
                        "Task completed. Next recurring task created: $spawned"
                    } else {
                        "Status updated."
                    }
                    it.copy(isBusy = false, feedbackMessage = msg)
                } else {
                    it.copy(isBusy = false, errorMessage = result.exceptionOrNull()?.message ?: "Failed to update status.")
                }
            }
        }
    }

    fun saveProgress(taskId: String, progress: Long) = runAction("Progress saved.") {
        tasksRepo.updateProgress(taskId, progress)
    }

    fun toggleArchived(task: TaskDoc) = runAction(
        if (task.isArchived) "Task restored." else "Task archived."
    ) {
        tasksRepo.setTaskArchived(task.id, !task.isArchived)
    }

    fun addChecklistItem(taskId: String, title: String, onSuccess: () -> Unit) =
        runAction("Checklist item added.") {
            tasksRepo.addChecklistItem(taskId, title).also { if (it.isSuccess) onSuccess() }
        }

    fun toggleChecklistItem(taskId: String, item: TaskChecklistItemDoc) =
        runAction(null) {
            tasksRepo.toggleChecklistItem(taskId, item)
        }

    fun addFileLink(taskId: String, title: String, category: String, url: String, onSuccess: () -> Unit) =
        runAction("File link added.") {
            tasksRepo.addTaskFileLink(taskId, title, category, url).also { if (it.isSuccess) onSuccess() }
        }

    fun removeFileLink(taskId: String, fileId: String) =
        runAction("File link removed.") {
            tasksRepo.removeTaskFileLink(taskId, fileId)
        }

    fun postComment(taskId: String, body: String, isInternal: Boolean, onSuccess: () -> Unit) =
        runAction("Comment posted.") {
            tasksRepo.postTaskComment(taskId, body, isInternal, currentUserRole).also {
                if (it.isSuccess) onSuccess()
            }
        }

    fun startTimer(taskId: String) = runAction("Timer started.") {
        tasksRepo.startTimer(taskId)
    }

    fun stopTimer(task: TaskDoc, note: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, feedbackMessage = null) }
            val result = tasksRepo.stopTimerAndLog(task, note)
            _uiState.update {
                if (result.isSuccess) {
                    onSuccess()
                    it.copy(isBusy = false, feedbackMessage = "Logged ${result.getOrNull() ?: 1L}m from timer.")
                } else {
                    it.copy(isBusy = false, errorMessage = result.exceptionOrNull()?.message ?: "Failed to stop timer.")
                }
            }
        }
    }

    fun logManualTime(task: TaskDoc, minutes: Long, workDate: String, note: String, onSuccess: () -> Unit) =
        runAction("Logged ${minutes}m.") {
            tasksRepo.logManualTimeEntry(task, minutes, workDate, note).also {
                if (it.isSuccess) onSuccess()
            }
        }

    fun countOverdue(tasks: List<TaskDoc>): Int =
        tasks.count { !it.isArchived && isTaskOverdue(it.deadline, it.status) }

    private fun runAction(successMessage: String?, block: suspend () -> Result<Unit>) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, feedbackMessage = null) }
            val result = block()
            _uiState.update {
                if (result.isSuccess) {
                    it.copy(isBusy = false, feedbackMessage = successMessage)
                } else {
                    it.copy(isBusy = false, errorMessage = result.exceptionOrNull()?.message ?: "Operation failed.")
                }
            }
        }
    }
}
