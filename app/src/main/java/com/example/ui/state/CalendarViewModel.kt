package com.example.ui.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firestore.AgencyFirestoreRepository
import com.example.data.firestore.CalendarEventDoc
import com.example.data.firestore.HrFirestoreRepository
import com.example.data.firestore.LeadDoc
import com.example.data.firestore.LeaveRequestDoc
import com.example.data.firestore.LeaveStatus
import com.example.data.firestore.ProjectDoc
import com.example.data.firestore.TaskDoc
import com.example.data.firestore.TaskStatus
import com.example.data.firestore.TasksFirestoreRepository
import com.example.data.firestore.UnifiedCalendarItem
import com.example.data.firestore.isValidIsoDateString
import com.example.data.firestore.shiftIsoDate
import com.example.data.firestore.todayIsoDateIst
import com.example.data.firestore.weekDatesAround
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class CalendarViewMode { DAY, WEEK, MONTH }

class CalendarViewModel(
    val currentUserId: String,
    val currentUserRole: String,
    private val hrRepo: HrFirestoreRepository,
    private val agencyRepo: AgencyFirestoreRepository,
    private val tasksRepo: TasksFirestoreRepository
) : ViewModel() {

    val canCreateEvents: Boolean = currentUserRole in setOf(
        "owner", "administrator", "project_manager", "team_leader", "accountant"
    )

    private val _viewMode = MutableStateFlow(CalendarViewMode.MONTH)
    val viewMode: StateFlow<CalendarViewMode> = _viewMode.asStateFlow()

    private val _anchorDate = MutableStateFlow(todayIsoDateIst())
    val anchorDate: StateFlow<String> = _anchorDate.asStateFlow()

    private val _events = MutableStateFlow<List<CalendarEventDoc>>(emptyList())
    private val _tasks = MutableStateFlow<List<TaskDoc>>(emptyList())
    private val _projects = MutableStateFlow<List<ProjectDoc>>(emptyList())
    private val _leads = MutableStateFlow<List<LeadDoc>>(emptyList())
    private val _leaves = MutableStateFlow<List<LeaveRequestDoc>>(emptyList())

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _actionError = MutableStateFlow<String?>(null)
    val actionError: StateFlow<String?> = _actionError.asStateFlow()

    val unifiedItems: StateFlow<List<UnifiedCalendarItem>> = combine(
        _events,
        _tasks,
        _projects,
        _leads,
        _leaves
    ) { events, tasks, projects, leads, leaves ->
        val out = mutableListOf<UnifiedCalendarItem>()

        events.forEach { ev ->
            if (isValidIsoDateString(ev.startDate)) {
                val timeLabel = listOf(ev.startTime, ev.endTime)
                    .filter { it.isNotBlank() }
                    .joinToString(" – ")
                out.add(
                    UnifiedCalendarItem(
                        id = "ev_${ev.id}",
                        title = ev.title,
                        subtitle = ev.description.ifBlank { ev.eventType.replace('_', ' ') },
                        date = ev.startDate,
                        endDate = ev.endDate.ifBlank { ev.startDate },
                        timeLabel = timeLabel,
                        category = ev.eventType
                    )
                )
            }
        }

        tasks.filter { !it.isArchived && TaskStatus.fromWire(it.status) != TaskStatus.CANCELLED }.forEach { t ->
            if (isValidIsoDateString(t.deadline)) {
                out.add(
                    UnifiedCalendarItem(
                        id = "tsk_${t.id}",
                        title = "${t.taskCode} · ${t.title}",
                        subtitle = t.projectName.ifBlank { t.status.replace('_', ' ') },
                        date = t.deadline,
                        category = "task"
                    )
                )
            }
        }

        projects.filter { !it.isArchived }.forEach { p ->
            if (isValidIsoDateString(p.deadline)) {
                out.add(
                    UnifiedCalendarItem(
                        id = "prj_${p.id}",
                        title = "${p.projectCode} · ${p.name}",
                        subtitle = p.clientName.ifBlank { p.status.replace('_', ' ') },
                        date = p.deadline,
                        category = "project"
                    )
                )
            }
        }

        if (currentUserRole != "client") {
            leads.filter { !it.isArchived }.forEach { l ->
                if (isValidIsoDateString(l.followUpDate)) {
                    out.add(
                        UnifiedCalendarItem(
                            id = "ld_${l.id}",
                            title = l.name,
                            subtitle = l.company.ifBlank { "Lead follow-up" },
                            date = l.followUpDate,
                            category = "follow_up"
                        )
                    )
                }
            }
            leaves.filter { LeaveStatus.fromWire(it.status) == LeaveStatus.APPROVED }.forEach { lv ->
                if (isValidIsoDateString(lv.startDate)) {
                    out.add(
                        UnifiedCalendarItem(
                            id = "lv_${lv.id}",
                            title = "${lv.employeeName} (${lv.leaveType})",
                            subtitle = "${lv.startDate} → ${lv.endDate}",
                            date = lv.startDate,
                            endDate = lv.endDate.ifBlank { lv.startDate },
                            category = "leave"
                        )
                    )
                }
            }
        }

        out.sortedWith(compareBy({ it.date }, { it.timeLabel }, { it.title }))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            hrRepo.observeCalendarEvents(currentUserRole)
                .catch { }
                .collect { _events.value = it }
        }
        viewModelScope.launch {
            tasksRepo.observeTasks(currentUserId, currentUserRole)
                .catch { }
                .collect { _tasks.value = it }
        }
        viewModelScope.launch {
            agencyRepo.observeProjects(currentUserId, currentUserRole)
                .catch { }
                .collect { _projects.value = it }
        }
        if (currentUserRole in setOf("owner", "administrator", "project_manager", "employee")) {
            viewModelScope.launch {
                agencyRepo.observeLeads(currentUserId, currentUserRole)
                    .catch { }
                    .collect { _leads.value = it }
            }
        }
        if (currentUserRole != "client") {
            viewModelScope.launch {
                hrRepo.observeLeaveRequests(currentUserId, currentUserRole)
                    .catch { }
                    .collect { _leaves.value = it }
            }
        }
    }

    fun setViewMode(mode: CalendarViewMode) {
        _viewMode.value = mode
    }

    fun setAnchorDate(iso: String) {
        if (isValidIsoDateString(iso)) _anchorDate.value = iso
    }

    fun stepPeriod(direction: Int) {
        _anchorDate.value = when (_viewMode.value) {
            CalendarViewMode.DAY -> shiftIsoDate(_anchorDate.value, direction)
            CalendarViewMode.WEEK -> shiftIsoDate(_anchorDate.value, direction * 7)
            CalendarViewMode.MONTH -> shiftIsoDate(_anchorDate.value, direction * 30)
        }
    }

    fun jumpToToday() {
        _anchorDate.value = todayIsoDateIst()
    }

    fun itemsForMode(
        allItems: List<UnifiedCalendarItem>,
        mode: CalendarViewMode,
        anchor: String
    ): List<UnifiedCalendarItem> {
        return when (mode) {
            CalendarViewMode.DAY -> allItems.filter { item ->
                anchor >= item.date && anchor <= item.endDate
            }
            CalendarViewMode.WEEK -> {
                val week = weekDatesAround(anchor)
                val start = week.first()
                val end = week.last()
                allItems.filter { item -> item.endDate >= start && item.date <= end }
            }
            CalendarViewMode.MONTH -> {
                val monthPrefix = anchor.take(7)
                allItems.filter { item ->
                    item.date.startsWith(monthPrefix) || item.endDate.startsWith(monthPrefix)
                }
            }
        }
    }

    fun clearMessages() {
        _actionMessage.value = null
        _actionError.value = null
    }

    fun createEvent(event: CalendarEventDoc, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            clearMessages()
            hrRepo.createCalendarEvent(event)
                .onSuccess {
                    _actionMessage.value = "Calendar event added."
                    onDone()
                }.onFailure { e ->
                    _actionError.value = e.message ?: "Failed to add event."
                }
        }
    }
}
