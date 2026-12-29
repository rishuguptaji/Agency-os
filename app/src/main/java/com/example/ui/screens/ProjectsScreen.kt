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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.firestore.ClientDoc
import com.example.data.firestore.ProjectDoc
import com.example.data.firestore.ProjectPriority
import com.example.data.firestore.ProjectStatus
import com.example.data.firestore.UserProfileDoc
import com.example.data.firestore.isValidIsoDateString
import com.example.data.firestore.parseRupeesToPaise
import com.example.ui.state.CrmListState
import com.example.ui.state.ProjectViewMode
import com.example.ui.state.ProjectsViewModel

@Composable
fun projectStatusLabel(status: ProjectStatus): String = when (status) {
    ProjectStatus.PLANNING -> stringResource(R.string.prj_status_planning)
    ProjectStatus.NOT_STARTED -> stringResource(R.string.prj_status_not_started)
    ProjectStatus.IN_PROGRESS -> stringResource(R.string.prj_status_in_progress)
    ProjectStatus.ON_HOLD -> stringResource(R.string.prj_status_on_hold)
    ProjectStatus.IN_REVIEW -> stringResource(R.string.prj_status_in_review)
    ProjectStatus.COMPLETED -> stringResource(R.string.prj_status_completed)
    ProjectStatus.CANCELLED -> stringResource(R.string.prj_status_cancelled)
}

@Composable
fun projectPriorityLabel(priority: ProjectPriority): String = when (priority) {
    ProjectPriority.LOW -> stringResource(R.string.prj_priority_low)
    ProjectPriority.MEDIUM -> stringResource(R.string.prj_priority_medium)
    ProjectPriority.HIGH -> stringResource(R.string.prj_priority_high)
    ProjectPriority.URGENT -> stringResource(R.string.prj_priority_urgent)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectsScreen(viewModel: ProjectsViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val projectsState by viewModel.projectsState.collectAsStateWithLifecycle()
    val teamMembers by viewModel.teamMembers.collectAsStateWithLifecycle()
    val clients by viewModel.clientsList.collectAsStateWithLifecycle()
    val budget by viewModel.selectedBudget.collectAsStateWithLifecycle()
    val milestones by viewModel.selectedMilestones.collectAsStateWithLifecycle()
    val deliverables by viewModel.selectedDeliverables.collectAsStateWithLifecycle()
    val approvals by viewModel.selectedApprovals.collectAsStateWithLifecycle()
    val discussions by viewModel.selectedDiscussions.collectAsStateWithLifecycle()
    val attachments by viewModel.selectedAttachments.collectAsStateWithLifecycle()
    val activities by viewModel.selectedActivities.collectAsStateWithLifecycle()

    var selectedProjectId by remember { mutableStateOf<String?>(null) }
    var editingProject by remember { mutableStateOf<ProjectDoc?>(null) }
    var showEditor by remember { mutableStateOf(false) }

    val allProjects = (projectsState as? CrmListState.Ready)?.items.orEmpty()
    val selectedProject = remember(allProjects, selectedProjectId) {
        allProjects.firstOrNull { it.id == selectedProjectId }
    }

    LaunchedEffect(selectedProject?.id) {
        viewModel.watchProjectDetails(selectedProject)
    }

    val filtered = remember(allProjects, uiState.searchQuery, uiState.statusFilter, uiState.priorityFilter, uiState.showArchived) {
        val q = uiState.searchQuery.trim().lowercase()
        allProjects.filter { p ->
            val archiveMatch = if (uiState.showArchived) p.isArchived else !p.isArchived
            val statusMatch = uiState.statusFilter == null || ProjectStatus.fromWire(p.status) == uiState.statusFilter
            val prioMatch = uiState.priorityFilter == null || ProjectPriority.fromWire(p.priority) == uiState.priorityFilter
            val searchMatch = q.isEmpty() ||
                p.projectCode.lowercase().contains(q) ||
                p.name.lowercase().contains(q) ||
                p.clientName.lowercase().contains(q) ||
                p.category.lowercase().contains(q)
            archiveMatch && statusMatch && prioMatch && searchMatch
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(modifier = Modifier.fillMaxSize().widthIn(max = 1040.dp)) {
            // View mode selector: List | Kanban | Calendar
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                listOf(
                    ProjectViewMode.LIST to R.string.prj_view_list,
                    ProjectViewMode.KANBAN to R.string.prj_view_kanban,
                    ProjectViewMode.CALENDAR to R.string.prj_view_calendar
                ).forEachIndexed { idx, (mode, labelRes) ->
                    SegmentedButton(
                        selected = uiState.viewMode == mode,
                        onClick = { viewModel.setViewMode(mode) },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = 3),
                        modifier = Modifier.testTag("prj_mode_${mode.name.lowercase()}")
                    ) {
                        Text(stringResource(labelRes))
                    }
                }
            }

            // Inline feedback banner
            val banner = uiState.errorMessage ?: uiState.feedbackMessage
            if (banner != null) {
                val isErr = uiState.errorMessage != null
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isErr) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(banner, style = MaterialTheme.typography.bodySmall, color = if (isErr) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.weight(1f))
                        TextButton(onClick = viewModel::clearMessages) { Text(stringResource(R.string.crm_close)) }
                    }
                }
            }

            // Search + filters
            Column(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = viewModel::setSearch,
                    placeholder = { Text(stringResource(R.string.prj_search_hint)) },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    trailingIcon = {
                        if (uiState.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { viewModel.setSearch("") }) {
                                Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.crm_close))
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("project_search_input")
                )
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = uiState.statusFilter == null && !uiState.showArchived,
                        onClick = { viewModel.setStatusFilter(null); viewModel.setShowArchived(false) },
                        label = { Text(stringResource(R.string.crm_filter_all)) }
                    )
                    if (uiState.viewMode != ProjectViewMode.KANBAN) {
                        ProjectStatus.boardOrder.forEach { st ->
                            FilterChip(
                                selected = uiState.statusFilter == st,
                                onClick = { viewModel.setShowArchived(false); viewModel.setStatusFilter(if (uiState.statusFilter == st) null else st) },
                                label = { Text(projectStatusLabel(st)) }
                            )
                        }
                    }
                    FilterChip(
                        selected = uiState.showArchived,
                        onClick = { viewModel.setStatusFilter(null); viewModel.setShowArchived(!uiState.showArchived) },
                        label = { Text(stringResource(R.string.crm_filter_archived)) }
                    )
                }
            }

            Spacer(Modifier.height(4.dp))

            when (projectsState) {
                is CrmListState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                }
                is CrmListState.Error -> {
                    Text(
                        (projectsState as CrmListState.Error).message,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(16.dp)
                    )
                }
                is CrmListState.Ready -> {
                    when (uiState.viewMode) {
                        ProjectViewMode.LIST -> ProjectsListView(filtered, onSelect = { selectedProjectId = it.id })
                        ProjectViewMode.KANBAN -> ProjectsKanbanView(filtered, onSelect = { selectedProjectId = it.id })
                        ProjectViewMode.CALENDAR -> ProjectsCalendarView(filtered, onSelect = { selectedProjectId = it.id })
                    }
                }
            }
        }

        if (viewModel.canCreateProjects) {
            FloatingActionButton(
                onClick = { editingProject = null; showEditor = true },
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp).testTag("add_project_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.prj_new_project))
            }
        }
    }

    if (showEditor) {
        ProjectEditorDialog(
            initial = editingProject,
            clients = clients,
            teamMembers = teamMembers,
            canAssignManager = viewModel.canManageAllProjects,
            canWriteInitialBudget = editingProject == null && viewModel.canWriteBudget,
            isBusy = uiState.isBusy,
            onDismiss = { showEditor = false },
            onSave = { prj, initBudgetPaise ->
                viewModel.saveProject(prj, initBudgetPaise) { showEditor = false }
            }
        )
    }

    if (selectedProject != null) {
        ProjectDetailDialog(
            project = selectedProject,
            budget = budget,
            milestones = milestones,
            deliverables = deliverables,
            approvals = approvals,
            discussions = discussions,
            attachments = attachments,
            activities = activities,
            canReadBudget = viewModel.canReadBudgetFor(selectedProject),
            canWriteBudget = viewModel.canWriteBudget,
            canManage = viewModel.canManageProject(selectedProject),
            canManageAll = viewModel.canManageAllProjects,
            canContributeDeliverable = viewModel.canContributeDeliverable(selectedProject),
            canApproveDeliverable = viewModel.canApproveDeliverable(selectedProject),
            isClientRole = viewModel.isClientRole,
            isBusy = uiState.isBusy,
            onDismiss = { selectedProjectId = null },
            onEdit = { editingProject = selectedProject; showEditor = true },
            onChangeStatus = { st, prog -> viewModel.changeStatus(selectedProject, st, prog) },
            onToggleArchive = { viewModel.toggleArchive(selectedProject) },
            onSaveBudget = { b, s, c, n, ok -> viewModel.saveBudget(selectedProject.id, b, s, c, n, ok) },
            onSaveMilestone = { ms, ok -> viewModel.saveMilestone(selectedProject.id, ms, ok) },
            onCreateDeliverable = { del, ok -> viewModel.createDeliverable(selectedProject.id, del, ok) },
            onRecordApproval = { del, dec, com, ok -> viewModel.recordApproval(selectedProject.id, del, dec, com, ok) },
            onPostDiscussion = { body, internal, ok -> viewModel.postDiscussion(selectedProject.id, body, internal, ok) },
            onAddAttachment = { t, c, u, ok -> viewModel.addAttachment(selectedProject.id, t, c, u, ok) },
            onRemoveAttachment = { docId -> viewModel.removeAttachment(selectedProject.id, docId) }
        )
    }
}

@Composable
private fun ProjectsListView(projects: List<ProjectDoc>, onSelect: (ProjectDoc) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text(stringResource(R.string.prj_count, projects.size), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (projects.isEmpty()) {
            item {
                Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))) {
                    Column(modifier = Modifier.fillMaxWidth().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(stringResource(R.string.prj_empty_title), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.prj_empty_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        } else {
            items(projects, key = { it.id }) { prj ->
                ProjectSummaryCard(prj = prj, onClick = { onSelect(prj) })
            }
        }
    }
}

@Composable
private fun ProjectsKanbanView(projects: List<ProjectDoc>, onSelect: (ProjectDoc) -> Unit) {
    Row(
        modifier = Modifier.fillMaxSize().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ProjectStatus.boardOrder.forEach { stage ->
            val colItems = projects.filter { ProjectStatus.fromWire(it.status) == stage }
            Surface(
                modifier = Modifier.width(268.dp),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            ) {
                Column(modifier = Modifier.padding(12.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(projectStatusLabel(stage), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Surface(shape = RoundedCornerShape(999.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                            Text("${colItems.size}", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                        }
                    }
                    colItems.forEach { prj ->
                        ProjectSummaryCard(prj = prj, onClick = { onSelect(prj) })
                    }
                    Spacer(Modifier.height(64.dp))
                }
            }
        }
    }
}

@Composable
private fun ProjectsCalendarView(projects: List<ProjectDoc>, onSelect: (ProjectDoc) -> Unit) {
    data class CalEntry(val date: String, val kindRes: Int, val project: ProjectDoc)
    val entries = remember(projects) {
        projects.flatMap { p ->
            listOf(
                CalEntry(p.startDate, R.string.prj_calendar_start, p),
                CalEntry(p.deadline, R.string.prj_calendar_deadline, p)
            )
        }.sortedBy { it.date }
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (entries.isEmpty()) {
            item {
                Text(stringResource(R.string.prj_calendar_empty), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
            }
        } else {
            items(entries) { entry ->
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { onSelect(entry.project) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (entry.kindRes == R.string.prj_calendar_deadline) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(Icons.Outlined.CalendarToday, contentDescription = null, modifier = Modifier.size(14.dp))
                                Text(entry.date, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(entry.project.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${stringResource(entry.kindRes)} · ${projectStatusLabel(ProjectStatus.fromWire(entry.project.status))}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProjectSummaryCard(prj: ProjectDoc, onClick: () -> Unit) {
    val status = ProjectStatus.fromWire(prj.status)
    val priority = ProjectPriority.fromWire(prj.priority)
    val prioBg = when (priority) {
        ProjectPriority.URGENT -> MaterialTheme.colorScheme.errorContainer
        ProjectPriority.HIGH -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.secondaryContainer
    }
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).testTag("project_card_${prj.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(prj.projectCode, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.primary)
                Surface(shape = RoundedCornerShape(999.dp), color = prioBg) {
                    Text(projectPriorityLabel(priority), style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                }
            }
            Text(prj.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (prj.clientName.isNotBlank() || prj.category.isNotBlank()) {
                Text(listOf(prj.clientName, prj.category).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            LinearProgressIndicator(progress = { (prj.progressPercent / 100f).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("${projectStatusLabel(status)} · ${prj.progressPercent}%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(prj.deadline, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ProjectEditorDialog(
    initial: ProjectDoc?,
    clients: List<ClientDoc>,
    teamMembers: List<UserProfileDoc>,
    canAssignManager: Boolean,
    canWriteInitialBudget: Boolean,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (ProjectDoc, Long?) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var clientId by remember { mutableStateOf(initial?.clientId.orEmpty()) }
    var clientName by remember { mutableStateOf(initial?.clientName.orEmpty()) }
    var category by remember { mutableStateOf(initial?.category.orEmpty()) }
    var description by remember { mutableStateOf(initial?.description.orEmpty()) }
    var managerUid by remember { mutableStateOf(initial?.managerUid.orEmpty()) }
    var managerName by remember { mutableStateOf(initial?.managerName.orEmpty()) }
    var startDate by remember { mutableStateOf(initial?.startDate.orEmpty().ifBlank { "2026-12-27" }) }
    var deadline by remember { mutableStateOf(initial?.deadline.orEmpty().ifBlank { "2027-01-31" }) }
    var priority by remember { mutableStateOf(ProjectPriority.fromWire(initial?.priority ?: "medium")) }
    var budgetText by remember { mutableStateOf("") }
    val selectedTeamUids = remember { mutableStateListOf<String>().apply { addAll(initial?.teamMemberUids.orEmpty()) } }

    var showClientMenu by remember { mutableStateOf(false) }
    var showManagerMenu by remember { mutableStateOf(false) }
    var errMsg by remember { mutableStateOf<String?>(null) }

    val dateFormatErr = stringResource(R.string.prj_date_error_format)
    val dateOrderErr = stringResource(R.string.prj_date_error_order)
    val valErr = stringResource(R.string.crm_field_value_error)

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.95f).widthIn(max = 580.dp).heightIn(max = 800.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(if (initial == null) R.string.prj_new_project else R.string.prj_edit_project), style = MaterialTheme.typography.titleLarge)
                Column(modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(stringResource(R.string.prj_field_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("project_name_input"))
                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text(stringResource(R.string.prj_field_category)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text(stringResource(R.string.prj_field_desc)) }, minLines = 2, maxLines = 4, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = startDate, onValueChange = { startDate = it; errMsg = null }, label = { Text(stringResource(R.string.prj_field_start_date)) }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("project_start_input"))
                    OutlinedTextField(value = deadline, onValueChange = { deadline = it; errMsg = null }, label = { Text(stringResource(R.string.prj_field_deadline)) }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("project_deadline_input"))

                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ProjectPriority.entries.forEach { p ->
                            FilterChip(selected = priority == p, onClick = { priority = p }, label = { Text(projectPriorityLabel(p)) })
                        }
                    }

                    if (canWriteInitialBudget) {
                        OutlinedTextField(value = budgetText, onValueChange = { budgetText = it }, label = { Text(stringResource(R.string.prj_field_initial_budget)) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                    }

                    if (clients.isNotEmpty()) {
                        Box {
                            OutlinedButton(onClick = { showClientMenu = true }, modifier = Modifier.fillMaxWidth()) {
                                Text("${stringResource(R.string.prj_field_client)}: ${clientName.ifBlank { "None" }}")
                            }
                            DropdownMenu(expanded = showClientMenu, onDismissRequest = { showClientMenu = false }) {
                                DropdownMenuItem(text = { Text("None") }, onClick = { clientId = ""; clientName = ""; showClientMenu = false })
                                clients.forEach { cli ->
                                    DropdownMenuItem(text = { Text("${cli.clientCode} · ${cli.name}") }, onClick = { clientId = cli.id; clientName = cli.name; showClientMenu = false })
                                }
                            }
                        }
                    }

                    if (canAssignManager && teamMembers.isNotEmpty()) {
                        Box {
                            OutlinedButton(onClick = { showManagerMenu = true }, modifier = Modifier.fillMaxWidth()) {
                                Text("${stringResource(R.string.prj_field_manager)}: ${managerName.ifBlank { stringResource(R.string.crm_unassigned) }}")
                            }
                            DropdownMenu(expanded = showManagerMenu, onDismissRequest = { showManagerMenu = false }) {
                                DropdownMenuItem(text = { Text(stringResource(R.string.crm_unassigned)) }, onClick = { managerUid = ""; managerName = ""; showManagerMenu = false })
                                teamMembers.filter { it.role != "client" }.forEach { m ->
                                    DropdownMenuItem(text = { Text("${m.displayName} (${m.role})") }, onClick = { managerUid = m.userId; managerName = m.displayName; showManagerMenu = false })
                                }
                            }
                        }

                        Text(stringResource(R.string.prj_field_team), style = MaterialTheme.typography.labelMedium)
                        teamMembers.filter { it.role != "client" }.forEach { m ->
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable {
                                    if (selectedTeamUids.contains(m.userId)) selectedTeamUids.remove(m.userId)
                                    else selectedTeamUids.add(m.userId)
                                },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = selectedTeamUids.contains(m.userId),
                                    onCheckedChange = { checked ->
                                        if (checked && !selectedTeamUids.contains(m.userId)) selectedTeamUids.add(m.userId)
                                        else if (!checked) selectedTeamUids.remove(m.userId)
                                    }
                                )
                                Text("${m.displayName} (${m.role})", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    errMsg?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.crm_cancel)) }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        enabled = !isBusy && name.isNotBlank(),
                        onClick = {
                            if (!isValidIsoDateString(startDate) || !isValidIsoDateString(deadline)) {
                                errMsg = dateFormatErr
                                return@Button
                            }
                            if (deadline.trim() < startDate.trim()) {
                                errMsg = dateOrderErr
                                return@Button
                            }
                            val initBudget = if (canWriteInitialBudget && budgetText.isNotBlank()) {
                                val parsed = parseRupeesToPaise(budgetText)
                                if (parsed == null) { errMsg = valErr; return@Button }
                                parsed
                            } else null
                            val teamNames = selectedTeamUids.mapNotNull { uid -> teamMembers.firstOrNull { it.userId == uid }?.displayName }
                            onSave(
                                (initial ?: ProjectDoc()).copy(
                                    name = name.trim(),
                                    clientId = clientId,
                                    clientName = clientName,
                                    category = category.trim(),
                                    description = description.trim(),
                                    managerUid = managerUid,
                                    managerName = managerName,
                                    teamMemberUids = selectedTeamUids.toList(),
                                    teamMemberNames = teamNames,
                                    startDate = startDate.trim(),
                                    deadline = deadline.trim(),
                                    priority = priority.wire
                                ),
                                initBudget
                            )
                        },
                        modifier = Modifier.testTag("save_project_button")
                    ) { Text(stringResource(R.string.crm_save)) }
                }
            }
        }
    }
}
