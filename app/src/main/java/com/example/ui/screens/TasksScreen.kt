package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.firestore.ProjectDoc
import com.example.data.firestore.ProjectPriority
import com.example.data.firestore.TaskDoc
import com.example.data.firestore.TaskRecurrenceRule
import com.example.data.firestore.TaskStatus
import com.example.data.firestore.UserProfileDoc
import com.example.data.firestore.formatMinutesCompact
import com.example.data.firestore.isTaskOverdue
import com.example.data.firestore.isValidIsoDateString
import com.example.data.firestore.todayIsoDateIst
import com.example.ui.state.CrmListState
import com.example.ui.state.TaskViewMode
import com.example.ui.state.TasksViewModel
import com.example.ui.theme.LocalAgencyStatusColors

@Composable
fun taskStatusLabel(status: TaskStatus): String = when (status) {
    TaskStatus.TO_DO -> stringResource(R.string.tsk_status_to_do)
    TaskStatus.IN_PROGRESS -> stringResource(R.string.tsk_status_in_progress)
    TaskStatus.IN_REVIEW -> stringResource(R.string.tsk_status_in_review)
    TaskStatus.REVISION_REQUIRED -> stringResource(R.string.tsk_status_revision_required)
    TaskStatus.COMPLETED -> stringResource(R.string.tsk_status_completed)
    TaskStatus.CANCELLED -> stringResource(R.string.tsk_status_cancelled)
}

@Composable
fun taskPriorityLabel(wire: String): String = when (ProjectPriority.fromWire(wire)) {
    ProjectPriority.LOW -> stringResource(R.string.prj_priority_low)
    ProjectPriority.MEDIUM -> stringResource(R.string.prj_priority_medium)
    ProjectPriority.HIGH -> stringResource(R.string.prj_priority_high)
    ProjectPriority.URGENT -> stringResource(R.string.prj_priority_urgent)
}

@Composable
fun taskRecurrenceLabel(rule: TaskRecurrenceRule): String = when (rule) {
    TaskRecurrenceRule.NONE -> stringResource(R.string.tsk_recur_none)
    TaskRecurrenceRule.DAILY -> stringResource(R.string.tsk_recur_daily)
    TaskRecurrenceRule.WEEKLY -> stringResource(R.string.tsk_recur_weekly)
    TaskRecurrenceRule.MONTHLY -> stringResource(R.string.tsk_recur_monthly)
}

@Composable
fun TasksScreen(
    viewModel: TasksViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val tasksState by viewModel.tasksState.collectAsStateWithLifecycle()
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val users by viewModel.users.collectAsStateWithLifecycle()
    val selectedTaskId by viewModel.selectedTaskId.collectAsStateWithLifecycle()

    var showCreateDialog by remember { mutableStateOf(false) }
    var editingTask by remember { mutableStateOf<TaskDoc?>(null) }

    val allTasks = (tasksState as? CrmListState.Ready)?.items.orEmpty()
    val selectedTask = allTasks.firstOrNull { it.id == selectedTaskId }

    val filteredTasks = remember(allTasks, uiState) {
        val q = uiState.searchQuery.trim().lowercase()
        allTasks.filter { t ->
            (uiState.showArchived || !t.isArchived) &&
                (uiState.statusFilter == null || TaskStatus.fromWire(t.status) == uiState.statusFilter) &&
                (!uiState.overdueOnly || isTaskOverdue(t.deadline, t.status)) &&
                (q.isEmpty() ||
                    t.taskCode.lowercase().contains(q) ||
                    t.title.lowercase().contains(q) ||
                    t.projectName.lowercase().contains(q) ||
                    t.teamLeaderName.lowercase().contains(q))
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 1040.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!uiState.feedbackMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(uiState.feedbackMessage!!, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        IconButton(onClick = viewModel::clearMessages) {
                            Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.crm_close), modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
            if (!uiState.errorMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            uiState.errorMessage!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = viewModel::clearMessages) {
                            Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.crm_close), modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            // View toggle + count
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SingleChoiceSegmentedButtonRow {
                    listOf(
                        TaskViewMode.LIST to R.string.prj_view_list,
                        TaskViewMode.KANBAN to R.string.prj_view_kanban
                    ).forEachIndexed { idx, (mode, labelRes) ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = 2),
                            onClick = { viewModel.setViewMode(mode) },
                            selected = uiState.viewMode == mode,
                            label = { Text(stringResource(labelRes), maxLines = 1) },
                            modifier = Modifier.testTag("task_view_${mode.name.lowercase()}")
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.tsk_count, filteredTasks.size),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = viewModel::setSearch,
                placeholder = { Text(stringResource(R.string.tsk_search_hint)) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("task_search_input")
            )

            // Filter chips (Overdue, Archived, Statuses)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = uiState.statusFilter == null && !uiState.overdueOnly,
                    onClick = {
                        viewModel.setStatusFilter(null)
                        viewModel.setOverdueOnly(false)
                    },
                    label = { Text(stringResource(R.string.crm_filter_all)) }
                )
                FilterChip(
                    selected = uiState.overdueOnly,
                    onClick = { viewModel.setOverdueOnly(!uiState.overdueOnly) },
                    label = {
                        val cnt = viewModel.countOverdue(allTasks)
                        Text("${stringResource(R.string.tsk_overdue_filter)} ($cnt)")
                    },
                    modifier = Modifier.testTag("task_filter_overdue")
                )
                FilterChip(
                    selected = uiState.showArchived,
                    onClick = { viewModel.setShowArchived(!uiState.showArchived) },
                    label = { Text(stringResource(R.string.crm_filter_archived)) }
                )
                TaskStatus.boardOrder.forEach { st ->
                    FilterChip(
                        selected = uiState.statusFilter == st,
                        onClick = { viewModel.setStatusFilter(if (uiState.statusFilter == st) null else st) },
                        label = { Text(taskStatusLabel(st), maxLines = 1) }
                    )
                }
            }

            when (tasksState) {
                is CrmListState.Loading -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                is CrmListState.Error -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        (tasksState as CrmListState.Error).message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                is CrmListState.Ready -> {
                    if (filteredTasks.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(stringResource(R.string.tsk_empty_title), style = MaterialTheme.typography.titleMedium)
                                Text(
                                    stringResource(R.string.tsk_empty_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else if (uiState.viewMode == TaskViewMode.LIST) {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 88.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(filteredTasks, key = { it.id }) { task ->
                                TaskCard(task = task, isClientRole = viewModel.isClientRole) {
                                    viewModel.openTask(task)
                                }
                            }
                        }
                    } else {
                        // Kanban board
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .horizontalScroll(rememberScrollState())
                                .padding(bottom = 88.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            TaskStatus.boardOrder.forEach { st ->
                                val colTasks = filteredTasks.filter { TaskStatus.fromWire(it.status) == st }
                                Surface(
                                    modifier = Modifier.width(268.dp).fillMaxSize(),
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(taskStatusLabel(st), style = MaterialTheme.typography.titleSmall)
                                            Surface(shape = RoundedCornerShape(999.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                                                Text(
                                                    colTasks.size.toString(),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            items(colTasks, key = { it.id }) { t ->
                                                TaskCard(task = t, isClientRole = viewModel.isClientRole) {
                                                    viewModel.openTask(t)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (viewModel.canCreateTasks) {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .testTag("new_task_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.tsk_new_task))
            }
        }
    }

    if (selectedTask != null) {
        TaskDetailDialog(
            task = selectedTask,
            viewModel = viewModel,
            onDismiss = { viewModel.closeTask() },
            onEdit = { editingTask = selectedTask }
        )
    }

    if (showCreateDialog) {
        TaskEditorDialog(
            initial = null,
            projects = projects,
            users = users,
            currentUserId = viewModel.currentUserId,
            onDismiss = { showCreateDialog = false },
            onSave = { doc -> viewModel.createTask(doc) { showCreateDialog = false } }
        )
    }

    if (editingTask != null) {
        TaskEditorDialog(
            initial = editingTask,
            projects = projects,
            users = users,
            currentUserId = viewModel.currentUserId,
            onDismiss = { editingTask = null },
            onSave = { doc -> viewModel.updateTask(doc) { editingTask = null } }
        )
    }
}

@Composable
private fun TaskCard(
    task: TaskDoc,
    isClientRole: Boolean,
    onClick: () -> Unit
) {
    val statusColors = LocalAgencyStatusColors.current
    val overdue = isTaskOverdue(task.deadline, task.status)
    val recurrence = TaskRecurrenceRule.fromWire(task.recurrenceRule)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("task_card_${task.taskCode}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = task.taskCode,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.primary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (overdue) {
                        Surface(shape = RoundedCornerShape(6.dp), color = statusColors.errorContainer) {
                            Text(
                                text = stringResource(R.string.tsk_overdue_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = statusColors.error,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                        Text(
                            text = taskPriorityLabel(task.priority),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Text(
                text = task.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (task.projectName.isNotBlank()) {
                Text(
                    text = task.projectName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            LinearProgressIndicator(
                progress = { (task.progressPercent / 100f).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Outlined.CalendarToday,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp),
                        tint = if (overdue) statusColors.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = task.deadline,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (overdue) statusColors.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (recurrence != TaskRecurrenceRule.NONE) {
                        Icon(
                            Icons.Outlined.Repeat,
                            contentDescription = taskRecurrenceLabel(recurrence),
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (!isClientRole && task.totalMinutesLogged > 0L) {
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(formatMinutesCompact(task.totalMinutesLogged), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (task.clientVisible) {
                        Text(
                            stringResource(R.string.tsk_client_visible),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TaskEditorDialog(
    initial: TaskDoc?,
    projects: List<ProjectDoc>,
    users: List<UserProfileDoc>,
    currentUserId: String,
    onDismiss: () -> Unit,
    onSave: (TaskDoc) -> Unit
) {
    var title by remember { mutableStateOf(initial?.title.orEmpty()) }
    var description by remember { mutableStateOf(initial?.description.orEmpty()) }
    var deadline by remember { mutableStateOf(initial?.deadline ?: todayIsoDateIst()) }
    var priority by remember { mutableStateOf(ProjectPriority.fromWire(initial?.priority ?: "medium")) }
    var recurrence by remember { mutableStateOf(TaskRecurrenceRule.fromWire(initial?.recurrenceRule ?: "none")) }
    var clientVisible by remember { mutableStateOf(initial?.clientVisible ?: false) }

    var selectedProjectId by remember { mutableStateOf(initial?.projectId.orEmpty()) }
    var selectedProjectName by remember { mutableStateOf(initial?.projectName.orEmpty()) }
    var selectedClientUserUid by remember { mutableStateOf(initial?.clientUserUid.orEmpty()) }
    var projectMenuOpen by remember { mutableStateOf(false) }

    var teamLeaderUid by remember { mutableStateOf(initial?.teamLeaderUid ?: currentUserId) }
    var teamLeaderName by remember { mutableStateOf(initial?.teamLeaderName.orEmpty()) }
    var leaderMenuOpen by remember { mutableStateOf(false) }

    val selectedAssigneeUids = remember {
        mutableStateListOf<String>().apply { addAll(initial?.assigneeUids.orEmpty()) }
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .heightIn(max = 720.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    stringResource(if (initial == null) R.string.tsk_new_task else R.string.tsk_edit_task),
                    style = MaterialTheme.typography.titleLarge
                )

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; errorMsg = null },
                    label = { Text(stringResource(R.string.tsk_field_title)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("task_title_input")
                )

                OutlinedTextField(
                    value = deadline,
                    onValueChange = { deadline = it; errorMsg = null },
                    label = { Text(stringResource(R.string.tsk_field_deadline)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("task_deadline_input")
                )

                // Priority chips
                Text(stringResource(R.string.prj_field_priority), style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ProjectPriority.entries.forEach { p ->
                        FilterChip(
                            selected = priority == p,
                            onClick = { priority = p },
                            label = { Text(taskPriorityLabel(p.wire)) }
                        )
                    }
                }

                // Recurrence chips
                Text(stringResource(R.string.tsk_field_recurrence), style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TaskRecurrenceRule.entries.forEach { r ->
                        FilterChip(
                            selected = recurrence == r,
                            onClick = { recurrence = r },
                            label = { Text(taskRecurrenceLabel(r)) }
                        )
                    }
                }

                // Linked project dropdown
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { projectMenuOpen = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            if (selectedProjectName.isBlank()) stringResource(R.string.tsk_field_no_project)
                            else selectedProjectName,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    DropdownMenu(expanded = projectMenuOpen, onDismissRequest = { projectMenuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.tsk_field_no_project)) },
                            onClick = {
                                selectedProjectId = ""
                                selectedProjectName = ""
                                selectedClientUserUid = ""
                                projectMenuOpen = false
                            }
                        )
                        projects.forEach { p ->
                            DropdownMenuItem(
                                text = { Text("${p.projectCode} · ${p.name}") },
                                onClick = {
                                    selectedProjectId = p.id
                                    selectedProjectName = p.name
                                    selectedClientUserUid = p.clientUserUid
                                    projectMenuOpen = false
                                }
                            )
                        }
                    }
                }

                // Team leader dropdown (when user directory available to Owner/Admin)
                if (users.isNotEmpty()) {
                    val leaders = users.filter { it.role in setOf("owner", "administrator", "project_manager", "team_leader") }
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = { leaderMenuOpen = true }, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                "${stringResource(R.string.tsk_field_team_leader)}: ${teamLeaderName.ifBlank { leaders.firstOrNull { it.userId == teamLeaderUid }?.displayName ?: "—" }}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        DropdownMenu(expanded = leaderMenuOpen, onDismissRequest = { leaderMenuOpen = false }) {
                            leaders.forEach { u ->
                                DropdownMenuItem(
                                    text = { Text("${u.displayName} (${u.role})") },
                                    onClick = {
                                        teamLeaderUid = u.userId
                                        teamLeaderName = u.displayName
                                        leaderMenuOpen = false
                                    }
                                )
                            }
                        }
                    }

                    Text(stringResource(R.string.tsk_field_assignees), style = MaterialTheme.typography.labelLarge)
                    users.filter { it.role != "client" }.forEach { u ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = u.userId in selectedAssigneeUids,
                                onCheckedChange = { checked ->
                                    if (checked) selectedAssigneeUids.add(u.userId)
                                    else selectedAssigneeUids.remove(u.userId)
                                }
                            )
                            Text("${u.displayName} · ${u.role}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(stringResource(R.string.tsk_field_description)) },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.tsk_client_visible), style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = clientVisible, onCheckedChange = { clientVisible = it })
                }

                if (errorMsg != null) {
                    Text(errorMsg!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.crm_cancel)) }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            when {
                                title.isBlank() -> errorMsg = "Task title is required."
                                !isValidIsoDateString(deadline) -> errorMsg = "Enter a valid YYYY-MM-DD deadline."
                                else -> {
                                    val assigneeNames = selectedAssigneeUids.mapNotNull { uid ->
                                        users.firstOrNull { it.userId == uid }?.displayName
                                    }
                                    val resolvedLeaderName = teamLeaderName.ifBlank {
                                        users.firstOrNull { it.userId == teamLeaderUid }?.displayName.orEmpty()
                                    }
                                    onSave(
                                        (initial ?: TaskDoc()).copy(
                                            title = title.trim(),
                                            description = description.trim(),
                                            deadline = deadline.trim(),
                                            priority = priority.wire,
                                            recurrenceRule = recurrence.wire,
                                            clientVisible = clientVisible,
                                            projectId = selectedProjectId,
                                            projectName = selectedProjectName,
                                            clientUserUid = selectedClientUserUid,
                                            teamLeaderUid = teamLeaderUid,
                                            teamLeaderName = resolvedLeaderName,
                                            assigneeUids = selectedAssigneeUids.toList(),
                                            assigneeNames = if (assigneeNames.isNotEmpty()) assigneeNames else initial?.assigneeNames.orEmpty()
                                        )
                                    )
                                }
                            }
                        },
                        modifier = Modifier.testTag("task_save_button")
                    ) {
                        Text(stringResource(R.string.crm_save))
                    }
                }
            }
        }
    }
}
