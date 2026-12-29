package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.firestore.TaskDoc
import com.example.data.firestore.TaskRecurrenceRule
import com.example.data.firestore.TaskStatus
import com.example.data.firestore.formatMinutesCompact
import com.example.data.firestore.isTaskOverdue
import com.example.data.firestore.isValidIsoDateString
import com.example.data.firestore.todayIsoDateIst
import com.example.ui.state.TasksViewModel
import com.example.ui.theme.LocalAgencyStatusColors
import kotlinx.coroutines.delay
import kotlin.math.roundToLong

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskDetailDialog(
    task: TaskDoc,
    viewModel: TasksViewModel,
    onDismiss: () -> Unit,
    onEdit: () -> Unit
) {
    val statusColors = LocalAgencyStatusColors.current
    val checklist by viewModel.checklist.collectAsStateWithLifecycle()
    val files by viewModel.files.collectAsStateWithLifecycle()
    val comments by viewModel.comments.collectAsStateWithLifecycle()
    val timeEntries by viewModel.timeEntries.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val canReview = viewModel.canReview(task)
    val canUpdateProgress = viewModel.canUpdateProgress(task)
    val canTrackTime = viewModel.canTrackTime(task)
    val overdue = isTaskOverdue(task.deadline, task.status)

    val tabs = buildList {
        add(stringResource(R.string.tsk_tab_overview) to "overview")
        add(stringResource(R.string.tsk_tab_checklist) to "checklist")
        if (!viewModel.isClientRole) {
            add(stringResource(R.string.tsk_tab_time) to "time")
        }
        add(stringResource(R.string.tsk_tab_files) to "files")
        add(stringResource(R.string.tsk_tab_comments) to "comments")
    }
    var selectedTab by remember { mutableIntStateOf(0) }
    val safeTab = selectedTab.coerceIn(0, tabs.lastIndex)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 20.dp)
                .heightIn(min = 420.dp, max = 760.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 6.dp, top = 12.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = task.taskCode,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (overdue) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = statusColors.errorContainer
                                ) {
                                    Text(
                                        text = stringResource(R.string.tsk_overdue_badge),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = statusColors.error,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            if (task.clientVisible) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = stringResource(R.string.tsk_client_visible),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = task.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (viewModel.canEditDetails(task)) {
                        IconButton(
                            onClick = onEdit,
                            modifier = Modifier.testTag("task_edit_button")
                        ) {
                            Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.crm_edit))
                        }
                    }
                    if (viewModel.canArchiveTasks) {
                        IconButton(
                            onClick = { viewModel.toggleArchived(task) },
                            modifier = Modifier.testTag("task_archive_button")
                        ) {
                            Icon(
                                if (task.isArchived) Icons.Outlined.Unarchive else Icons.Outlined.Archive,
                                contentDescription = stringResource(
                                    if (task.isArchived) R.string.crm_restore else R.string.crm_archive
                                )
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.crm_close))
                    }
                }

                PrimaryScrollableTabRow(
                    selectedTabIndex = safeTab,
                    edgePadding = 12.dp
                ) {
                    tabs.forEachIndexed { idx, (label, _) ->
                        Tab(
                            selected = safeTab == idx,
                            onClick = { selectedTab = idx },
                            text = { Text(label, maxLines = 1) }
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                when (tabs[safeTab].second) {
                    "overview" -> TaskOverviewTab(
                        task = task,
                        canReview = canReview,
                        canUpdateProgress = canUpdateProgress,
                        isBusy = uiState.isBusy,
                        onStatusChange = { status, progress ->
                            viewModel.transitionStatus(task, status, progress)
                        },
                        onSaveProgress = { progress -> viewModel.saveProgress(task.id, progress) }
                    )

                    "checklist" -> TaskChecklistTab(
                        items = checklist,
                        canModify = canUpdateProgress,
                        onAdd = { title, done -> viewModel.addChecklistItem(task.id, title, done) },
                        onToggle = { item -> viewModel.toggleChecklistItem(task.id, item) }
                    )

                    "time" -> TaskTimeTab(
                        task = task,
                        entries = timeEntries,
                        canTrack = canTrackTime,
                        isBusy = uiState.isBusy,
                        onStartTimer = { viewModel.startTimer(task.id) },
                        onStopTimer = { note, done -> viewModel.stopTimer(task, note, done) },
                        onLogManual = { mins, date, note, done ->
                            viewModel.logManualTime(task, mins, date, note, done)
                        }
                    )

                    "files" -> TaskFilesTab(
                        files = files,
                        canAdd = canUpdateProgress,
                        canRemove = canReview,
                        onAdd = { t, c, u, done -> viewModel.addFileLink(task.id, t, c, u, done) },
                        onRemove = { id -> viewModel.removeFileLink(task.id, id) }
                    )

                    "comments" -> TaskCommentsTab(
                        comments = comments,
                        isClientRole = viewModel.isClientRole,
                        onSend = { body, internal, done ->
                            viewModel.postComment(task.id, body, internal, done)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun TaskOverviewTab(
    task: TaskDoc,
    canReview: Boolean,
    canUpdateProgress: Boolean,
    isBusy: Boolean,
    onStatusChange: (TaskStatus, Long) -> Unit,
    onSaveProgress: (Long) -> Unit
) {
    val currentStatus = TaskStatus.fromWire(task.status)
    var sliderValue by remember(task.progressPercent) { mutableFloatStateOf(task.progressPercent.toFloat()) }
    val recurrence = TaskRecurrenceRule.fromWire(task.recurrenceRule)

    LazyColumn(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (task.projectName.isNotBlank()) {
                        Text("Project: ${task.projectName}", style = MaterialTheme.typography.bodySmall)
                    }
                    Text("Deadline: ${task.deadline}", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold))
                    Text("Priority: ${taskPriorityLabel(task.priority)}", style = MaterialTheme.typography.bodySmall)
                    Text("Recurrence: ${taskRecurrenceLabel(recurrence)}", style = MaterialTheme.typography.bodySmall)
                    if (task.teamLeaderName.isNotBlank()) {
                        Text("Reviewer: ${task.teamLeaderName}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (task.assigneeNames.isNotEmpty()) {
                        Text("Assignees: ${task.assigneeNames.joinToString(", ")}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (task.description.isNotBlank()) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
                        Text(task.description, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        item {
            Text(stringResource(R.string.crm_field_status), style = MaterialTheme.typography.titleSmall)
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TaskStatus.boardOrder.forEach { st ->
                    val reviewerRequired = st == TaskStatus.COMPLETED ||
                        st == TaskStatus.REVISION_REQUIRED ||
                        st == TaskStatus.CANCELLED ||
                        (currentStatus == TaskStatus.IN_REVIEW && st != TaskStatus.IN_REVIEW)
                    val allowed = if (reviewerRequired) canReview else canUpdateProgress && currentStatus != TaskStatus.COMPLETED && currentStatus != TaskStatus.CANCELLED
                    FilterChip(
                        selected = currentStatus == st,
                        enabled = allowed && !isBusy,
                        onClick = { if (st != currentStatus) onStatusChange(st, sliderValue.roundToLong()) },
                        label = { Text(taskStatusLabel(st), maxLines = 1) },
                        modifier = Modifier.testTag("task_status_chip_${st.wire}")
                    )
                }
            }
            if (!canReview) {
                Text(
                    text = stringResource(R.string.tsk_reviewer_only_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }

        item {
            Text(
                text = stringResource(R.string.prj_field_progress, sliderValue.roundToLong().toInt()),
                style = MaterialTheme.typography.titleSmall
            )
            Slider(
                value = sliderValue,
                onValueChange = { sliderValue = it },
                valueRange = 0f..100f,
                enabled = canUpdateProgress && !isBusy
            )
            if (canUpdateProgress && sliderValue.roundToLong() != task.progressPercent) {
                Button(
                    onClick = { onSaveProgress(sliderValue.roundToLong()) },
                    enabled = !isBusy,
                    modifier = Modifier.testTag("task_save_progress_button")
                ) {
                    Text(stringResource(R.string.crm_save))
                }
            }
        }
    }
}

@Composable
private fun TaskChecklistTab(
    items: List<com.example.data.firestore.TaskChecklistItemDoc>,
    canModify: Boolean,
    onAdd: (String, () -> Unit) -> Unit,
    onToggle: (com.example.data.firestore.TaskChecklistItemDoc) -> Unit
) {
    var input by remember { mutableStateOf("") }
    LazyColumn(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (canModify) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        placeholder = { Text(stringResource(R.string.tsk_checklist_add_hint)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("task_checklist_input")
                    )
                    Button(
                        onClick = {
                            if (input.isNotBlank()) {
                                onAdd(input) { input = "" }
                            }
                        },
                        modifier = Modifier.testTag("task_checklist_add_button")
                    ) {
                        Text(stringResource(R.string.crm_activity_add))
                    }
                }
            }
        }
        if (items.isEmpty()) {
            item {
                Text(
                    stringResource(R.string.tsk_checklist_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(items, key = { it.id }) { item ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = item.isDone,
                        enabled = canModify,
                        onCheckedChange = { onToggle(item) }
                    )
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            textDecoration = if (item.isDone) TextDecoration.LineThrough else TextDecoration.None
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun TaskTimeTab(
    task: TaskDoc,
    entries: List<com.example.data.firestore.TimeEntryDoc>,
    canTrack: Boolean,
    isBusy: Boolean,
    onStartTimer: () -> Unit,
    onStopTimer: (String, () -> Unit) -> Unit,
    onLogManual: (Long, String, String, () -> Unit) -> Unit
) {
    val isRunning = task.activeTimerStartedAt != null
    var elapsedSec by remember(task.activeTimerStartedAt) { mutableStateOf(0L) }
    var timerNote by remember { mutableStateOf("") }
    var manualMinutes by remember { mutableStateOf("") }
    var manualDate by remember { mutableStateOf(todayIsoDateIst()) }
    var manualNote by remember { mutableStateOf("") }
    var manualError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(task.activeTimerStartedAt) {
        val startedAt = task.activeTimerStartedAt ?: return@LaunchedEffect
        while (true) {
            elapsedSec = ((System.currentTimeMillis() - startedAt.toDate().time) / 1000L).coerceAtLeast(0L)
            delay(1000L)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.tsk_time_total, formatMinutesCompact(task.totalMinutesLogged)),
                        style = MaterialTheme.typography.titleSmall
                    )
                    if (canTrack) {
                        if (isRunning) {
                            val hh = elapsedSec / 3600
                            val mm = (elapsedSec % 3600) / 60
                            val ss = elapsedSec % 60
                            Text(
                                text = "${stringResource(R.string.tsk_timer_running)} · %02d:%02d:%02d".format(hh, mm, ss),
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.primary
                            )
                            OutlinedTextField(
                                value = timerNote,
                                onValueChange = { timerNote = it },
                                label = { Text(stringResource(R.string.tsk_manual_note)) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = { onStopTimer(timerNote) { timerNote = "" } },
                                enabled = !isBusy,
                                modifier = Modifier.testTag("task_timer_stop_button")
                            ) {
                                Icon(Icons.Outlined.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.tsk_timer_stop))
                            }
                        } else {
                            OutlinedButton(
                                onClick = onStartTimer,
                                enabled = !isBusy,
                                modifier = Modifier.testTag("task_timer_start_button")
                            ) {
                                Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.tsk_timer_start))
                            }
                        }
                    }
                }
            }
        }

        if (canTrack) {
            item {
                Card(shape = RoundedCornerShape(14.dp)) {
                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.tsk_manual_time_title), style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = manualMinutes,
                                onValueChange = { manualMinutes = it; manualError = null },
                                label = { Text(stringResource(R.string.tsk_manual_minutes)) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("task_manual_minutes_input")
                            )
                            OutlinedTextField(
                                value = manualDate,
                                onValueChange = { manualDate = it; manualError = null },
                                label = { Text(stringResource(R.string.tsk_manual_date)) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        OutlinedTextField(
                            value = manualNote,
                            onValueChange = { manualNote = it },
                            label = { Text(stringResource(R.string.tsk_manual_note)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (manualError != null) {
                            Text(manualError!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                        Button(
                            onClick = {
                                val mins = manualMinutes.trim().toLongOrNull()
                                when {
                                    mins == null || mins !in 1L..1440L -> manualError = "Enter 1 to 1440 minutes."
                                    !isValidIsoDateString(manualDate) -> manualError = "Use YYYY-MM-DD."
                                    else -> onLogManual(mins, manualDate.trim(), manualNote) {
                                        manualMinutes = ""
                                        manualNote = ""
                                    }
                                }
                            },
                            enabled = !isBusy,
                            modifier = Modifier.testTag("task_manual_log_button")
                        ) {
                            Text(stringResource(R.string.tsk_manual_add))
                        }
                    }
                }
            }
        }

        if (entries.isEmpty()) {
            item {
                Text(
                    stringResource(R.string.tsk_time_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(entries, key = { it.id }) { e ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${formatMinutesCompact(e.minutes)} · ${e.mode.uppercase()} · ${e.workDate}",
                                style = MaterialTheme.typography.labelMedium
                            )
                            Text(
                                if (e.note.isNotBlank()) e.note else e.userEmail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TaskFilesTab(
    files: List<com.example.data.firestore.ClientDocumentMetaDoc>,
    canAdd: Boolean,
    canRemove: Boolean,
    onAdd: (String, String, String, () -> Unit) -> Unit,
    onRemove: (String) -> Unit
) {
    val context = LocalContext.current
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Asset") }
    var url by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text(
                stringResource(R.string.crm_docs_gcs_notice),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (canAdd) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it; err = null },
                        label = { Text(stringResource(R.string.crm_docs_title_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = category,
                        onValueChange = { category = it },
                        label = { Text(stringResource(R.string.crm_docs_category_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it; err = null },
                        label = { Text(stringResource(R.string.crm_docs_url_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (err != null) {
                        Text(err!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    Button(onClick = {
                        when {
                            title.isBlank() -> err = "Title is required."
                            !url.trim().startsWith("https://") -> err = "URL must start with https://"
                            else -> onAdd(title, category, url) { title = ""; url = "" }
                        }
                    }) {
                        Text(stringResource(R.string.crm_docs_add))
                    }
                }
            }
        }
        if (files.isEmpty()) {
            item {
                Text(stringResource(R.string.tsk_files_empty), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            items(files, key = { it.id }) { doc ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(doc.title, style = MaterialTheme.typography.bodyMedium)
                        Text(doc.category, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = {
                        if (doc.url.startsWith("https://")) {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(doc.url)))
                        }
                    }) {
                        Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = stringResource(R.string.crm_docs_open))
                    }
                    if (canRemove) {
                        IconButton(onClick = { onRemove(doc.id) }) {
                            Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.crm_docs_remove))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TaskCommentsTab(
    comments: List<com.example.data.firestore.DiscussionCommentDoc>,
    isClientRole: Boolean,
    onSend: (String, Boolean, () -> Unit) -> Unit
) {
    var body by remember { mutableStateOf("") }
    var internal by remember { mutableStateOf(!isClientRole) }

    LazyColumn(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it },
                    placeholder = { Text(stringResource(R.string.prj_discuss_placeholder)) },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!isClientRole) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Switch(checked = internal, onCheckedChange = { internal = it })
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                stringResource(if (internal) R.string.prj_discuss_internal else R.string.prj_discuss_client_visible),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }
                    Button(onClick = {
                        if (body.isNotBlank()) onSend(body, internal) { body = "" }
                    }) {
                        Text(stringResource(R.string.prj_discuss_send))
                    }
                }
            }
        }
        if (comments.isEmpty()) {
            item {
                Text(stringResource(R.string.tsk_comments_empty), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            items(comments, key = { it.id }) { c ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("${c.authorEmail} · ${c.authorRole}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            Text(
                                stringResource(if (c.isInternal) R.string.tsk_internal_only else R.string.tsk_client_visible),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(c.body, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}
