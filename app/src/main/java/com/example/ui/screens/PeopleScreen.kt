package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FreeBreakfast
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.firestore.AttendanceDoc
import com.example.data.firestore.EmployeeDoc
import com.example.data.firestore.EmployeeStatus
import com.example.data.firestore.LeaveRequestDoc
import com.example.data.firestore.LeaveStatus
import com.example.data.firestore.LeaveType
import com.example.data.firestore.formatIstTime
import com.example.data.firestore.formatMinutesCompact
import com.example.data.firestore.todayIsoDateIst
import com.example.ui.state.CrmListState
import com.example.ui.state.HrViewModel

@Composable
fun PeopleScreen(viewModel: HrViewModel) {
    if (viewModel.isClient) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Outlined.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(48.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.hr_client_blocked),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var showAddEmployee by remember { mutableStateOf(false) }
    var editingEmployee by remember { mutableStateOf<EmployeeDoc?>(null) }
    var viewingDocsEmployee by remember { mutableStateOf<EmployeeDoc?>(null) }
    var showLeaveDialog by remember { mutableStateOf(false) }

    val employeesState by viewModel.employeesState.collectAsStateWithLifecycle()
    val attendanceState by viewModel.attendanceState.collectAsStateWithLifecycle()
    val leaveState by viewModel.leaveState.collectAsStateWithLifecycle()
    val todayBreaks by viewModel.todayBreaks.collectAsStateWithLifecycle()
    val selectedMonth by viewModel.selectedMonth.collectAsStateWithLifecycle()
    val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()
    val actionError by viewModel.actionError.collectAsStateWithLifecycle()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            when {
                selectedTab == 0 && viewModel.canManageEmployees -> {
                    FloatingActionButton(
                        onClick = { showAddEmployee = true },
                        modifier = Modifier.testTag("hr_add_employee_fab")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.hr_new_employee))
                    }
                }
                selectedTab == 2 -> {
                    FloatingActionButton(
                        onClick = { showLeaveDialog = true },
                        modifier = Modifier.testTag("hr_apply_leave_fab")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.hr_leave_apply))
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text(stringResource(R.string.hr_tab_employees), maxLines = 1) },
                    modifier = Modifier.testTag("hr_tab_employees")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text(stringResource(R.string.hr_tab_attendance), maxLines = 1) },
                    modifier = Modifier.testTag("hr_tab_attendance")
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text(stringResource(R.string.hr_tab_leave), maxLines = 1) },
                    modifier = Modifier.testTag("hr_tab_leave")
                )
            }

            if (!actionMessage.isNullOrBlank() || !actionError.isNullOrBlank()) {
                val isErr = !actionError.isNullOrBlank()
                Surface(
                    color = if (isErr) MaterialTheme.colorScheme.errorContainer
                    else MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    shape = MaterialTheme.shapes.small
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = actionError ?: actionMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isErr) MaterialTheme.colorScheme.onErrorContainer
                            else MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = viewModel::clearMessages) {
                            Text("OK")
                        }
                    }
                }
            }

            when (selectedTab) {
                0 -> EmployeesTab(
                    state = employeesState,
                    viewModel = viewModel,
                    onEdit = { editingEmployee = it },
                    onOpenDocs = { emp ->
                        viewModel.selectEmployeeForDocs(emp.id)
                        viewingDocsEmployee = emp
                    }
                )
                1 -> AttendanceTab(
                    state = attendanceState,
                    todayBreaks = todayBreaks,
                    selectedMonth = selectedMonth,
                    viewModel = viewModel
                )
                2 -> LeaveTab(
                    state = leaveState,
                    viewModel = viewModel
                )
            }
        }
    }

    if (showAddEmployee || editingEmployee != null) {
        val dirUsers by viewModel.directoryUsers.collectAsStateWithLifecycle()
        val isNew = editingEmployee == null
        val target = editingEmployee ?: EmployeeDoc(joiningDate = todayIsoDateIst())
        if (viewModel.canManageEmployees || target.userUid == viewModel.currentUserId) {
            EmployeeFormDialog(
                initial = target,
                isNew = isNew,
                isAdmin = viewModel.canManageEmployees,
                directoryUserOptions = dirUsers.map { it.userId to (it.displayName.ifBlank { it.email }) },
                onDismiss = {
                    showAddEmployee = false
                    editingEmployee = null
                },
                onSaveAdmin = { updated ->
                    viewModel.saveEmployee(updated, isNew) {
                        showAddEmployee = false
                        editingEmployee = null
                    }
                },
                onSaveSelf = { phone, photo, emName, emPhone ->
                    viewModel.saveSelfContact(target.id, phone, photo, emName, emPhone) {
                        editingEmployee = null
                    }
                }
            )
        }
    }

    viewingDocsEmployee?.let { emp ->
        val docs by viewModel.selectedEmployeeDocs.collectAsStateWithLifecycle()
        EmployeeDocumentsDialog(
            employee = emp,
            docs = docs,
            canAdd = viewModel.canManageEmployees,
            onAddDoc = { title, cat, url -> viewModel.addEmployeeDocument(emp.id, title, cat, url) },
            onDismiss = {
                viewingDocsEmployee = null
                viewModel.selectEmployeeForDocs(null)
            }
        )
    }

    if (showLeaveDialog) {
        LeaveRequestDialog(
            onDismiss = { showLeaveDialog = false },
            onSubmit = { type, start, end, reason ->
                viewModel.submitLeave(type, start, end, reason) {
                    showLeaveDialog = false
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmployeesTab(
    state: CrmListState<EmployeeDoc>,
    viewModel: HrViewModel,
    onEdit: (EmployeeDoc) -> Unit,
    onOpenDocs: (EmployeeDoc) -> Unit
) {
    when (state) {
        is CrmListState.Loading -> Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) { CircularProgressIndicator() }

        is CrmListState.Error -> Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) { Text(state.message, color = MaterialTheme.colorScheme.error) }

        is CrmListState.Ready -> {
            if (state.items.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Filled.Badge,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        stringResource(R.string.hr_employees_empty),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(state.items, key = { it.id }) { emp ->
                        val workload = remember(emp.userUid) { viewModel.computeWorkloadFor(emp.userUid) }
                        val canEdit = viewModel.canManageEmployees || emp.userUid == viewModel.currentUserId
                        Card(
                            modifier = Modifier.fillMaxWidth().testTag("employee_card_${emp.employeeCode}"),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    if (emp.photoUrl.startsWith("https://")) {
                                        AsyncImage(
                                            model = emp.photoUrl,
                                            contentDescription = emp.fullName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.size(48.dp).clip(CircleShape)
                                        )
                                    } else {
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                Icons.Filled.Badge,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.padding(12.dp)
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = emp.fullName,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "${emp.employeeCode} · ${emp.designation.ifBlank { emp.department.ifBlank { emp.email } }}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    AssistChip(
                                        onClick = {},
                                        label = { Text(emp.status.replace('_', ' ')) }
                                    )
                                }

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (emp.department.isNotBlank()) {
                                        Text(emp.department, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    }
                                    Text(
                                        "Joined: ${emp.joiningDate}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        "${emp.scheduleStart}–${emp.scheduleEnd}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (emp.performanceRating > 0) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Outlined.Star, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.tertiary)
                                            Spacer(modifier = Modifier.width(2.dp))
                                            Text(
                                                stringResource(R.string.hr_performance_label, emp.performanceRating.toInt()),
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    }
                                }

                                if (emp.teams.isNotEmpty()) {
                                    Text(
                                        "Teams: ${emp.teams.joinToString(", ")}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (emp.emergencyContactName.isNotBlank() || emp.emergencyContactPhone.isNotBlank()) {
                                    Text(
                                        "Emergency: ${emp.emergencyContactName} ${emp.emergencyContactPhone}".trim(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = stringResource(
                                        R.string.hr_workload_label,
                                        workload.activeTasks,
                                        workload.overdueTasks,
                                        workload.activeProjects,
                                        formatMinutesCompact(workload.loggedMinutes)
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (canEdit) {
                                        OutlinedButton(
                                            onClick = { onEdit(emp) },
                                            modifier = Modifier.testTag("edit_employee_${emp.employeeCode}")
                                        ) {
                                            Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(stringResource(R.string.hr_edit_employee))
                                        }
                                    }
                                    if (viewModel.canManageEmployees || emp.userUid == viewModel.currentUserId) {
                                        OutlinedButton(
                                            onClick = { onOpenDocs(emp) },
                                            modifier = Modifier.testTag("docs_employee_${emp.employeeCode}")
                                        ) {
                                            Icon(Icons.Outlined.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(stringResource(R.string.hr_documents_title))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(modifier = Modifier.height(72.dp)) }
                }
            }
        }
    }
}

@Composable
private fun AttendanceTab(
    state: CrmListState<AttendanceDoc>,
    todayBreaks: List<com.example.data.firestore.BreakEntryDoc>,
    selectedMonth: String,
    viewModel: HrViewModel
) {
    val todayAtt = viewModel.getTodayAttendance()
    val openBreak = todayBreaks.firstOrNull { it.endedAt == null }
    val summary = viewModel.getMonthlySummary(selectedMonth)

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = "Today · ${todayIsoDateIst()}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = stringResource(R.string.hr_no_location_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    when {
                        todayAtt == null -> {
                            Button(
                                onClick = viewModel::checkIn,
                                modifier = Modifier.fillMaxWidth().testTag("hr_check_in_button")
                            ) {
                                Icon(Icons.Filled.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.hr_check_in))
                            }
                        }
                        todayAtt.status == "checked_in" -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    stringResource(R.string.hr_checked_in_at, formatIstTime(todayAtt.checkInAt)),
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                AssistChip(
                                    onClick = {},
                                    label = {
                                        Text(
                                            if (todayAtt.isLate) stringResource(R.string.hr_late_badge)
                                            else stringResource(R.string.hr_on_time_badge)
                                        )
                                    }
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                if (openBreak == null) {
                                    OutlinedButton(
                                        onClick = { viewModel.startBreak(todayAtt.id) },
                                        modifier = Modifier.weight(1f).testTag("hr_start_break_button")
                                    ) {
                                        Icon(Icons.Outlined.FreeBreakfast, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(stringResource(R.string.hr_start_break), maxLines = 1)
                                    }
                                } else {
                                    Button(
                                        onClick = { viewModel.endBreak(todayAtt.id, openBreak) },
                                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                                        modifier = Modifier.weight(1f).testTag("hr_end_break_button")
                                    ) {
                                        Text(stringResource(R.string.hr_end_break), maxLines = 1)
                                    }
                                }
                                Button(
                                    onClick = { viewModel.checkOut(todayAtt) },
                                    modifier = Modifier.weight(1f).testTag("hr_check_out_button")
                                ) {
                                    Icon(Icons.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.hr_check_out), maxLines = 1)
                                }
                            }
                        }
                        else -> {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text(
                                    "${stringResource(R.string.hr_checked_in_at, formatIstTime(todayAtt.checkInAt))} · ${stringResource(R.string.hr_checked_out_at, formatIstTime(todayAtt.checkOutAt))}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Text(
                                "${stringResource(R.string.hr_hours_worked)}: ${formatMinutesCompact(todayAtt.workedMinutes)} · ${stringResource(R.string.hr_break_time)}: ${formatMinutesCompact(todayAtt.totalBreakMinutes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { viewModel.shiftMonth(-1) }) {
                            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "Previous month")
                        }
                        Text(
                            text = stringResource(R.string.hr_monthly_report, selectedMonth),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { viewModel.shiftMonth(1) }) {
                            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = "Next month")
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        SummaryStat(stringResource(R.string.hr_days_present), summary.daysPresent.toString())
                        SummaryStat(stringResource(R.string.hr_late_arrivals), summary.lateDays.toString())
                        SummaryStat(stringResource(R.string.hr_hours_worked), formatMinutesCompact(summary.totalWorkedMinutes))
                        SummaryStat(stringResource(R.string.hr_break_time), formatMinutesCompact(summary.totalBreakMinutes))
                    }
                }
            }
        }

        when (state) {
            is CrmListState.Loading -> item { CircularProgressIndicator() }
            is CrmListState.Error -> item { Text(state.message, color = MaterialTheme.colorScheme.error) }
            is CrmListState.Ready -> {
                if (state.items.isEmpty()) {
                    item {
                        Text(
                            stringResource(R.string.hr_attendance_empty),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    }
                } else {
                    items(state.items, key = { it.id }) { rec ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${rec.employeeName} · ${rec.workDate}",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = "${formatIstTime(rec.checkInAt)} → ${formatIstTime(rec.checkOutAt)} · ${formatMinutesCompact(rec.workedMinutes)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                AssistChip(
                                    onClick = {},
                                    label = {
                                        Text(
                                            if (rec.isLate) stringResource(R.string.hr_late_badge)
                                            else stringResource(R.string.hr_on_time_badge)
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun LeaveTab(
    state: CrmListState<LeaveRequestDoc>,
    viewModel: HrViewModel
) {
    var rejectingLeave by remember { mutableStateOf<LeaveRequestDoc?>(null) }
    var reviewNote by remember { mutableStateOf("") }

    when (state) {
        is CrmListState.Loading -> Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) { CircularProgressIndicator() }

        is CrmListState.Error -> Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) { Text(state.message, color = MaterialTheme.colorScheme.error) }

        is CrmListState.Ready -> {
            if (state.items.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        stringResource(R.string.hr_leave_empty),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(state.items, key = { it.id }) { leave ->
                        val isSelf = leave.userUid == viewModel.currentUserId
                        val isPending = LeaveStatus.fromWire(leave.status) == LeaveStatus.PENDING
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "${leave.employeeName} · ${leave.leaveType.replaceFirstChar { it.uppercase() }}",
                                        style = MaterialTheme.typography.titleSmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                    AssistChip(onClick = {}, label = { Text(leave.status.replace('_', ' ')) })
                                }
                                Text(
                                    text = "${leave.startDate} → ${leave.endDate} (${leave.daysCount}d)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(leave.reason, style = MaterialTheme.typography.bodySmall)
                                if (leave.reviewedByName.isNotBlank()) {
                                    Text(
                                        "Reviewed by ${leave.reviewedByName}${if (leave.reviewNote.isNotBlank()) ": ${leave.reviewNote}" else ""}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                if (isPending) {
                                    if (isSelf && viewModel.canReviewLeave) {
                                        Text(
                                            text = stringResource(R.string.hr_leave_self_approval_blocked),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (viewModel.canReviewLeave && !isSelf) {
                                            Button(
                                                onClick = { viewModel.decideLeave(leave, true, "") },
                                                modifier = Modifier.testTag("hr_leave_approve_${leave.id}")
                                            ) { Text(stringResource(R.string.hr_leave_approve)) }
                                            OutlinedButton(
                                                onClick = {
                                                    reviewNote = ""
                                                    rejectingLeave = leave
                                                },
                                                modifier = Modifier.testTag("hr_leave_reject_${leave.id}")
                                            ) { Text(stringResource(R.string.hr_leave_reject)) }
                                        }
                                        if (isSelf) {
                                            OutlinedButton(
                                                onClick = { viewModel.cancelLeave(leave.id) },
                                                modifier = Modifier.testTag("hr_leave_cancel_${leave.id}")
                                            ) { Text(stringResource(R.string.hr_leave_cancel)) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(modifier = Modifier.height(72.dp)) }
                }
            }
        }
    }

    rejectingLeave?.let { target ->
        AlertDialog(
            onDismissRequest = { rejectingLeave = null },
            title = { Text(stringResource(R.string.hr_leave_reject)) },
            text = {
                OutlinedTextField(
                    value = reviewNote,
                    onValueChange = { reviewNote = it },
                    label = { Text("Reason (optional)") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.decideLeave(target, false, reviewNote)
                    rejectingLeave = null
                }) { Text(stringResource(R.string.hr_leave_reject)) }
            },
            dismissButton = {
                TextButton(onClick = { rejectingLeave = null }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmployeeFormDialog(
    initial: EmployeeDoc,
    isNew: Boolean,
    isAdmin: Boolean,
    directoryUserOptions: List<Pair<String, String>>,
    onDismiss: () -> Unit,
    onSaveAdmin: (EmployeeDoc) -> Unit,
    onSaveSelf: (String, String, String, String) -> Unit
) {
    var userUid by remember { mutableStateOf(initial.userUid) }
    var fullName by remember { mutableStateOf(initial.fullName) }
    var email by remember { mutableStateOf(initial.email) }
    var phone by remember { mutableStateOf(initial.phone) }
    var photoUrl by remember { mutableStateOf(initial.photoUrl) }
    var department by remember { mutableStateOf(initial.department) }
    var designation by remember { mutableStateOf(initial.designation) }
    var joiningDate by remember { mutableStateOf(initial.joiningDate) }
    var status by remember { mutableStateOf(initial.status) }
    var scheduleStart by remember { mutableStateOf(initial.scheduleStart) }
    var scheduleEnd by remember { mutableStateOf(initial.scheduleEnd) }
    var teamsText by remember { mutableStateOf(initial.teams.joinToString(", ")) }
    var emergencyName by remember { mutableStateOf(initial.emergencyContactName) }
    var emergencyPhone by remember { mutableStateOf(initial.emergencyContactPhone) }
    var ratingText by remember { mutableStateOf(initial.performanceRating.toString()) }
    var perfNotes by remember { mutableStateOf(initial.performanceNotes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (isNew) stringResource(R.string.hr_new_employee)
                else stringResource(R.string.hr_edit_employee)
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isAdmin) {
                    if (isNew && directoryUserOptions.isNotEmpty()) {
                        Text("Link user account:", style = MaterialTheme.typography.labelSmall)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            directoryUserOptions.forEach { (uid, label) ->
                                FilterChip(
                                    selected = userUid == uid,
                                    onClick = {
                                        userUid = uid
                                        if (fullName.isBlank()) fullName = label
                                    },
                                    label = { Text(label, maxLines = 1) }
                                )
                            }
                        }
                    }
                    OutlinedTextField(value = userUid, onValueChange = { userUid = it }, label = { Text("User UID *") }, singleLine = true, enabled = isNew, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = fullName, onValueChange = { fullName = it }, label = { Text("Full Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email *") }, singleLine = true, enabled = isNew, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = department, onValueChange = { department = it }, label = { Text("Department") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = designation, onValueChange = { designation = it }, label = { Text("Designation") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = joiningDate, onValueChange = { joiningDate = it }, label = { Text("Joining Date (YYYY-MM-DD) *") }, singleLine = true, enabled = isNew, modifier = Modifier.fillMaxWidth())
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        EmployeeStatus.entries.forEach { st ->
                            FilterChip(selected = status == st.wire, onClick = { status = st.wire }, label = { Text(st.wire.replace('_', ' ')) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = scheduleStart, onValueChange = { scheduleStart = it }, label = { Text("Start HH:MM") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = scheduleEnd, onValueChange = { scheduleEnd = it }, label = { Text("End HH:MM") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(value = teamsText, onValueChange = { teamsText = it }, label = { Text("Teams (comma separated)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = ratingText, onValueChange = { ratingText = it }, label = { Text("Performance Rating (0-5)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = perfNotes, onValueChange = { perfNotes = it }, label = { Text("Performance Notes") }, modifier = Modifier.fillMaxWidth())
                }
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = photoUrl, onValueChange = { photoUrl = it }, label = { Text("Photo HTTPS URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = emergencyName, onValueChange = { emergencyName = it }, label = { Text("Emergency Contact Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = emergencyPhone, onValueChange = { emergencyPhone = it }, label = { Text("Emergency Contact Phone") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (isAdmin) {
                        onSaveAdmin(
                            initial.copy(
                                userUid = userUid,
                                fullName = fullName,
                                email = email,
                                phone = phone,
                                photoUrl = photoUrl,
                                department = department,
                                designation = designation,
                                joiningDate = joiningDate,
                                status = status,
                                scheduleStart = scheduleStart,
                                scheduleEnd = scheduleEnd,
                                teams = teamsText.split(",").map { it.trim() }.filter { it.isNotEmpty() },
                                emergencyContactName = emergencyName,
                                emergencyContactPhone = emergencyPhone,
                                performanceRating = (ratingText.toLongOrNull() ?: 0L).coerceIn(0L, 5L),
                                performanceNotes = perfNotes
                            )
                        )
                    } else {
                        onSaveSelf(phone, photoUrl, emergencyName, emergencyPhone)
                    }
                },
                modifier = Modifier.testTag("hr_employee_save_button")
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun EmployeeDocumentsDialog(
    employee: EmployeeDoc,
    docs: List<com.example.data.firestore.ClientDocumentMetaDoc>,
    canAdd: Boolean,
    onAddDoc: (String, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("id_proof") }
    var url by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${employee.fullName} · ${stringResource(R.string.hr_documents_title)}") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (docs.isEmpty()) {
                    Text(stringResource(R.string.hr_documents_empty), style = MaterialTheme.typography.bodySmall)
                } else {
                    docs.forEach { d ->
                        Text("${d.title} (${d.category})\n${d.url}", style = MaterialTheme.typography.bodySmall)
                        HorizontalDivider()
                    }
                }
                if (canAdd) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Document Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Category") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("HTTPS Link") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = {
                            onAddDoc(title, category, url)
                            title = ""
                            url = ""
                        },
                        enabled = title.isNotBlank() && url.startsWith("https://")
                    ) { Text("Add Link") }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LeaveRequestDialog(
    onDismiss: () -> Unit,
    onSubmit: (LeaveType, String, String, String) -> Unit
) {
    var leaveType by remember { mutableStateOf(LeaveType.CASUAL) }
    var startDate by remember { mutableStateOf(todayIsoDateIst()) }
    var endDate by remember { mutableStateOf(todayIsoDateIst()) }
    var reason by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.hr_leave_apply)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LeaveType.entries.forEach { type ->
                        val labelRes = when (type) {
                            LeaveType.CASUAL -> R.string.hr_leave_casual
                            LeaveType.SICK -> R.string.hr_leave_sick
                            LeaveType.EARNED -> R.string.hr_leave_earned
                            LeaveType.UNPAID -> R.string.hr_leave_unpaid
                        }
                        FilterChip(
                            selected = leaveType == type,
                            onClick = { leaveType = type },
                            label = { Text(stringResource(labelRes)) }
                        )
                    }
                }
                OutlinedTextField(value = startDate, onValueChange = { startDate = it }, label = { Text("Start Date (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = endDate, onValueChange = { endDate = it }, label = { Text("End Date (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Reason *") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(leaveType, startDate, endDate, reason) },
                enabled = reason.isNotBlank(),
                modifier = Modifier.testTag("hr_leave_submit_button")
            ) { Text("Submit") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
