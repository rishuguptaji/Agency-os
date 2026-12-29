package com.example.ui.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firestore.AgencyFirestoreRepository
import com.example.data.firestore.AttendanceDoc
import com.example.data.firestore.BreakEntryDoc
import com.example.data.firestore.ClientDocumentMetaDoc
import com.example.data.firestore.EmployeeDoc
import com.example.data.firestore.EmployeeWorkload
import com.example.data.firestore.HrFirestoreRepository
import com.example.data.firestore.LeaveRequestDoc
import com.example.data.firestore.LeaveType
import com.example.data.firestore.MonthlyAttendanceSummary
import com.example.data.firestore.ProjectDoc
import com.example.data.firestore.TaskDoc
import com.example.data.firestore.TaskStatus
import com.example.data.firestore.TasksFirestoreRepository
import com.example.data.firestore.UserProfileDoc
import com.example.data.firestore.computeMonthSummary
import com.example.data.firestore.currentIstMonth
import com.example.data.firestore.isTaskOverdue
import com.example.data.firestore.shiftIsoMonth
import com.example.data.firestore.todayIsoDateIst
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

class HrViewModel(
    val currentUserId: String,
    val currentUserRole: String,
    val currentUserName: String,
    private val hrRepo: HrFirestoreRepository,
    private val agencyRepo: AgencyFirestoreRepository,
    private val tasksRepo: TasksFirestoreRepository
) : ViewModel() {

    val isClient: Boolean = currentUserRole == "client"
    val canManageEmployees: Boolean = currentUserRole in setOf("owner", "administrator")
    val canViewAllStaff: Boolean = currentUserRole in setOf(
        "owner", "administrator", "project_manager", "team_leader", "accountant"
    )
    val canReviewLeave: Boolean = currentUserRole in setOf(
        "owner", "administrator", "project_manager", "team_leader"
    )

    private val _employeesState = MutableStateFlow<CrmListState<EmployeeDoc>>(CrmListState.Loading)
    val employeesState: StateFlow<CrmListState<EmployeeDoc>> = _employeesState.asStateFlow()

    private val _attendanceState = MutableStateFlow<CrmListState<AttendanceDoc>>(CrmListState.Loading)
    val attendanceState: StateFlow<CrmListState<AttendanceDoc>> = _attendanceState.asStateFlow()

    private val _leaveState = MutableStateFlow<CrmListState<LeaveRequestDoc>>(CrmListState.Loading)
    val leaveState: StateFlow<CrmListState<LeaveRequestDoc>> = _leaveState.asStateFlow()

    private val _todayBreaks = MutableStateFlow<List<BreakEntryDoc>>(emptyList())
    val todayBreaks: StateFlow<List<BreakEntryDoc>> = _todayBreaks.asStateFlow()

    private val _selectedEmployeeDocs = MutableStateFlow<List<ClientDocumentMetaDoc>>(emptyList())
    val selectedEmployeeDocs: StateFlow<List<ClientDocumentMetaDoc>> = _selectedEmployeeDocs.asStateFlow()

    private val _directoryUsers = MutableStateFlow<List<UserProfileDoc>>(emptyList())
    val directoryUsers: StateFlow<List<UserProfileDoc>> = _directoryUsers.asStateFlow()

    private val _tasksSnapshot = MutableStateFlow<List<TaskDoc>>(emptyList())
    private val _projectsSnapshot = MutableStateFlow<List<ProjectDoc>>(emptyList())

    private val _selectedMonth = MutableStateFlow(currentIstMonth())
    val selectedMonth: StateFlow<String> = _selectedMonth.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _actionError = MutableStateFlow<String?>(null)
    val actionError: StateFlow<String?> = _actionError.asStateFlow()

    private var breaksJob: Job? = null
    private var empDocsJob: Job? = null
    private var observedTodayAttId: String? = null

    init {
        if (isClient) {
            _employeesState.value = CrmListState.Ready(emptyList())
            _attendanceState.value = CrmListState.Ready(emptyList())
            _leaveState.value = CrmListState.Ready(emptyList())
        } else {
            viewModelScope.launch {
                hrRepo.observeEmployees(currentUserId, currentUserRole)
                    .catch { e -> _employeesState.value = CrmListState.Error(e.message ?: "Failed to load employees.") }
                    .collect { _employeesState.value = CrmListState.Ready(it) }
            }
            viewModelScope.launch {
                hrRepo.observeAttendance(currentUserId, currentUserRole)
                    .catch { e -> _attendanceState.value = CrmListState.Error(e.message ?: "Failed to load attendance.") }
                    .collect { list ->
                        _attendanceState.value = CrmListState.Ready(list)
                        val todayId = "${currentUserId}_${todayIsoDateIst()}"
                        val todayRec = list.firstOrNull { it.id == todayId }
                        if (todayRec != null && observedTodayAttId != todayRec.id) {
                            observeBreaksFor(todayRec.id)
                        }
                    }
            }
            viewModelScope.launch {
                hrRepo.observeLeaveRequests(currentUserId, currentUserRole)
                    .catch { e -> _leaveState.value = CrmListState.Error(e.message ?: "Failed to load leave requests.") }
                    .collect { _leaveState.value = CrmListState.Ready(it) }
            }
            viewModelScope.launch {
                tasksRepo.observeTasks(currentUserId, currentUserRole)
                    .catch { }
                    .collect { _tasksSnapshot.value = it }
            }
            viewModelScope.launch {
                agencyRepo.observeProjects(currentUserId, currentUserRole)
                    .catch { }
                    .collect { _projectsSnapshot.value = it }
            }
            if (canManageEmployees) {
                viewModelScope.launch {
                    agencyRepo.observeAllUsers()
                        .catch { }
                        .collect { _directoryUsers.value = it }
                }
            }
        }
    }

    private fun observeBreaksFor(attId: String) {
        observedTodayAttId = attId
        breaksJob?.cancel()
        breaksJob = viewModelScope.launch {
            hrRepo.observeBreaks(attId)
                .catch { }
                .collect { _todayBreaks.value = it }
        }
    }

    fun selectEmployeeForDocs(employeeId: String?) {
        empDocsJob?.cancel()
        if (employeeId.isNullOrBlank()) {
            _selectedEmployeeDocs.value = emptyList()
            return
        }
        empDocsJob = viewModelScope.launch {
            hrRepo.observeEmployeeDocuments(employeeId)
                .catch { }
                .collect { _selectedEmployeeDocs.value = it }
        }
    }

    fun computeWorkloadFor(userUid: String): EmployeeWorkload {
        val tasks = _tasksSnapshot.value.filter { !it.isArchived && userUid in it.assigneeUids }
        val activeTasks = tasks.count {
            val st = TaskStatus.fromWire(it.status)
            st != TaskStatus.COMPLETED && st != TaskStatus.CANCELLED
        }
        val overdueTasks = tasks.count { isTaskOverdue(it.deadline, it.status) }
        val activeProjects = _projectsSnapshot.value.count {
            !it.isArchived && (it.managerUid == userUid || userUid in it.teamMemberUids)
        }
        val loggedMinutes = tasks.sumOf { it.totalMinutesLogged.coerceAtLeast(0L) }
        return EmployeeWorkload(
            activeTasks = activeTasks,
            overdueTasks = overdueTasks,
            activeProjects = activeProjects,
            loggedMinutes = loggedMinutes
        )
    }

    fun getTodayAttendance(): AttendanceDoc? {
        val list = (_attendanceState.value as? CrmListState.Ready)?.items ?: return null
        val todayId = "${currentUserId}_${todayIsoDateIst()}"
        return list.firstOrNull { it.id == todayId }
    }

    fun getMonthlySummary(month: String = _selectedMonth.value, targetUid: String? = null): MonthlyAttendanceSummary {
        val list = (_attendanceState.value as? CrmListState.Ready)?.items.orEmpty()
        val scoped = if (targetUid.isNullOrBlank()) {
            list.filter { it.userUid == currentUserId }
        } else {
            list.filter { it.userUid == targetUid }
        }
        return computeMonthSummary(month, scoped)
    }

    fun shiftMonth(delta: Int) {
        _selectedMonth.value = shiftIsoMonth(_selectedMonth.value, delta)
    }

    fun clearMessages() {
        _actionMessage.value = null
        _actionError.value = null
    }

    fun saveEmployee(emp: EmployeeDoc, isNew: Boolean, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            clearMessages()
            val result = if (isNew) hrRepo.createEmployee(emp) else hrRepo.updateEmployeeAdmin(emp)
            result.onSuccess {
                _actionMessage.value = if (isNew) "Employee profile created." else "Employee profile updated."
                onDone()
            }.onFailure { e ->
                _actionError.value = e.message ?: "Failed to save employee."
            }
        }
    }

    fun saveSelfContact(
        employeeId: String,
        phone: String,
        photoUrl: String,
        emergencyName: String,
        emergencyPhone: String,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            clearMessages()
            hrRepo.updateEmployeeSelfContact(employeeId, phone, photoUrl, emergencyName, emergencyPhone)
                .onSuccess {
                    _actionMessage.value = "Contact details updated."
                    onDone()
                }.onFailure { e ->
                    _actionError.value = e.message ?: "Failed to update contact details."
                }
        }
    }

    fun addEmployeeDocument(employeeId: String, title: String, category: String, url: String) {
        viewModelScope.launch {
            clearMessages()
            hrRepo.addEmployeeDocument(employeeId, title, category, url)
                .onSuccess { _actionMessage.value = "Document link added." }
                .onFailure { e -> _actionError.value = e.message ?: "Failed to add document." }
        }
    }

    fun checkIn() {
        viewModelScope.launch {
            clearMessages()
            val myEmp = (_employeesState.value as? CrmListState.Ready)?.items
                ?.firstOrNull { it.userUid == currentUserId }
            val scheduled = myEmp?.scheduleStart?.ifBlank { "09:30" } ?: "09:30"
            val name = myEmp?.fullName?.ifBlank { currentUserName } ?: currentUserName.ifBlank { "Team Member" }
            hrRepo.checkIn(name, scheduled)
                .onSuccess { attId ->
                    observeBreaksFor(attId)
                    _actionMessage.value = "Checked in using server time."
                }.onFailure { e ->
                    _actionError.value = e.message ?: "Check-in failed."
                }
        }
    }

    fun startBreak(attendanceId: String) {
        viewModelScope.launch {
            clearMessages()
            hrRepo.startBreak(attendanceId)
                .onSuccess { _actionMessage.value = "Break started." }
                .onFailure { e -> _actionError.value = e.message ?: "Could not start break." }
        }
    }

    fun endBreak(attendanceId: String, openBreak: BreakEntryDoc) {
        viewModelScope.launch {
            clearMessages()
            hrRepo.endBreak(attendanceId, openBreak, _todayBreaks.value)
                .onSuccess { _actionMessage.value = "Break ended." }
                .onFailure { e -> _actionError.value = e.message ?: "Could not end break." }
        }
    }

    fun checkOut(attendance: AttendanceDoc) {
        viewModelScope.launch {
            clearMessages()
            hrRepo.checkOut(attendance, _todayBreaks.value)
                .onSuccess { _actionMessage.value = "Checked out using server time." }
                .onFailure { e -> _actionError.value = e.message ?: "Check-out failed." }
        }
    }

    fun submitLeave(type: LeaveType, startDate: String, endDate: String, reason: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            clearMessages()
            val myEmp = (_employeesState.value as? CrmListState.Ready)?.items
                ?.firstOrNull { it.userUid == currentUserId }
            val name = myEmp?.fullName?.ifBlank { currentUserName } ?: currentUserName.ifBlank { "Team Member" }
            hrRepo.submitLeaveRequest(name, type, startDate, endDate, reason)
                .onSuccess {
                    _actionMessage.value = "Leave request submitted."
                    onDone()
                }.onFailure { e ->
                    _actionError.value = e.message ?: "Failed to submit leave request."
                }
        }
    }

    fun decideLeave(leave: LeaveRequestDoc, approve: Boolean, note: String) {
        viewModelScope.launch {
            clearMessages()
            hrRepo.decideLeaveRequest(leave, approve, currentUserName.ifBlank { currentUserRole }, note)
                .onSuccess {
                    _actionMessage.value = if (approve) "Leave request approved." else "Leave request rejected."
                }.onFailure { e ->
                    _actionError.value = e.message ?: "Could not update leave request."
                }
        }
    }

    fun cancelLeave(leaveId: String) {
        viewModelScope.launch {
            clearMessages()
            hrRepo.cancelLeaveRequest(leaveId)
                .onSuccess { _actionMessage.value = "Leave request cancelled." }
                .onFailure { e -> _actionError.value = e.message ?: "Could not cancel leave request." }
        }
    }
}
