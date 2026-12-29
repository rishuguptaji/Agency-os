package com.example.ui.screens

import android.content.Intent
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import com.example.R
import com.example.data.firestore.ApprovalRecordDoc
import com.example.data.firestore.ClientDocumentMetaDoc
import com.example.data.firestore.CrmActivityDoc
import com.example.data.firestore.DeliverableDoc
import com.example.data.firestore.DiscussionCommentDoc
import com.example.data.firestore.MilestoneDoc
import com.example.data.firestore.ProjectBudgetDoc
import com.example.data.firestore.ProjectDoc
import com.example.data.firestore.ProjectStatus
import com.example.data.firestore.formatInrFromPaise
import com.example.data.firestore.isValidIsoDateString
import com.example.data.firestore.parseRupeesToPaise
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

@Composable
fun ProjectDetailDialog(
    project: ProjectDoc,
    budget: ProjectBudgetDoc?,
    milestones: List<MilestoneDoc>,
    deliverables: List<DeliverableDoc>,
    approvals: List<ApprovalRecordDoc>,
    discussions: List<DiscussionCommentDoc>,
    attachments: List<ClientDocumentMetaDoc>,
    activities: List<CrmActivityDoc>,
    canReadBudget: Boolean,
    canWriteBudget: Boolean,
    canManage: Boolean,
    canManageAll: Boolean,
    canContributeDeliverable: Boolean,
    canApproveDeliverable: Boolean,
    isClientRole: Boolean,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onChangeStatus: (ProjectStatus, Long) -> Unit,
    onToggleArchive: () -> Unit,
    onSaveBudget: (Long, Long, String, String, () -> Unit) -> Unit,
    onSaveMilestone: (MilestoneDoc, () -> Unit) -> Unit,
    onCreateDeliverable: (DeliverableDoc, () -> Unit) -> Unit,
    onRecordApproval: (DeliverableDoc, String, String, () -> Unit) -> Unit,
    onPostDiscussion: (String, Boolean, () -> Unit) -> Unit,
    onAddAttachment: (String, String, String, () -> Unit) -> Unit,
    onRemoveAttachment: (String) -> Unit
) {
    val context = LocalContext.current
    var tabIndex by remember { mutableIntStateOf(0) }
    var showBudgetDialog by remember { mutableStateOf(false) }
    var showMilestoneDialog by remember { mutableStateOf(false) }
    var showDeliverableDialog by remember { mutableStateOf(false) }
    var showAttachmentDialog by remember { mutableStateOf(false) }
    var approvalTarget by remember { mutableStateOf<Pair<DeliverableDoc, String>?>(null) }

    val tabs = listOf(
        R.string.prj_tab_overview,
        R.string.prj_tab_milestones,
        R.string.prj_tab_deliverables,
        R.string.prj_tab_discussions,
        R.string.prj_tab_activity
    )

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.95f).widthIn(max = 720.dp).heightIn(max = 820.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            project.projectCode,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            project.name,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (project.clientName.isNotBlank()) {
                            Text(project.clientName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("project_detail_close")) {
                        Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.crm_close))
                    }
                }

                PrimaryScrollableTabRow(selectedTabIndex = tabIndex, edgePadding = 0.dp) {
                    tabs.forEachIndexed { idx, labelRes ->
                        Tab(
                            selected = tabIndex == idx,
                            onClick = { tabIndex = idx },
                            text = { Text(stringResource(labelRes), maxLines = 1) },
                            modifier = Modifier.testTag("project_tab_$idx")
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))

                Column(
                    modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    when (tabIndex) {
                        0 -> {
                            OverviewSection(
                                project = project,
                                budget = budget,
                                attachments = attachments,
                                canReadBudget = canReadBudget,
                                canWriteBudget = canWriteBudget,
                                canManage = canManage,
                                canManageAll = canManageAll,
                                canContributeAttachment = canContributeDeliverable,
                                isBusy = isBusy,
                                onEdit = onEdit,
                                onEditBudget = { showBudgetDialog = true },
                                onChangeStatus = onChangeStatus,
                                onToggleArchive = onToggleArchive,
                                onAddAttachment = { showAttachmentDialog = true },
                                onOpenAttachment = { url ->
                                    if (url.startsWith("https://", ignoreCase = true)) {
                                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
                                    }
                                },
                                onRemoveAttachment = onRemoveAttachment
                            )
                        }
                        1 -> {
                            MilestonesSection(
                                milestones = milestones,
                                canManage = canManage,
                                onAddClick = { showMilestoneDialog = true },
                                onToggleComplete = { ms ->
                                    val done = ms.status == "completed"
                                    onSaveMilestone(
                                        ms.copy(
                                            status = if (done) "in_progress" else "completed",
                                            progressPercent = if (done) 50L else 100L
                                        )
                                    ) {}
                                }
                            )
                        }
                        2 -> {
                            DeliverablesAndApprovalsSection(
                                deliverables = deliverables,
                                approvals = approvals,
                                canContribute = canContributeDeliverable,
                                canApprove = canApproveDeliverable,
                                onAddClick = { showDeliverableDialog = true },
                                onDecide = { del, decision -> approvalTarget = del to decision },
                                onOpenUrl = { url ->
                                    if (url.startsWith("https://", ignoreCase = true)) {
                                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
                                    }
                                }
                            )
                        }
                        3 -> {
                            DiscussionsSection(
                                discussions = discussions,
                                isClientRole = isClientRole,
                                isBusy = isBusy,
                                onPost = onPostDiscussion
                            )
                        }
                        4 -> {
                            if (activities.isEmpty()) {
                                Text(stringResource(R.string.crm_activity_empty), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                activities.forEach { CrmActivityRow(it) }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showBudgetDialog) {
        BudgetEditorDialog(
            initial = budget,
            isBusy = isBusy,
            onDismiss = { showBudgetDialog = false },
            onSave = { budgetP, spentP, curr, notes ->
                onSaveBudget(budgetP, spentP, curr, notes) { showBudgetDialog = false }
            }
        )
    }

    if (showMilestoneDialog) {
        MilestoneEditorDialog(
            defaultDate = project.deadline,
            isBusy = isBusy,
            onDismiss = { showMilestoneDialog = false },
            onSave = { ms -> onSaveMilestone(ms) { showMilestoneDialog = false } }
        )
    }

    if (showDeliverableDialog) {
        DeliverableEditorDialog(
            defaultDate = project.deadline,
            isBusy = isBusy,
            onDismiss = { showDeliverableDialog = false },
            onSave = { del -> onCreateDeliverable(del) { showDeliverableDialog = false } }
        )
    }

    if (showAttachmentDialog) {
        SimpleLinkDialog(
            title = stringResource(R.string.prj_attachments_title),
            onDismiss = { showAttachmentDialog = false },
            onSave = { t, c, u -> onAddAttachment(t, c, u) { showAttachmentDialog = false } }
        )
    }

    approvalTarget?.let { (del, decision) ->
        ApprovalDecisionDialog(
            deliverable = del,
            decision = decision,
            isBusy = isBusy,
            onDismiss = { approvalTarget = null },
            onConfirm = { comment ->
                onRecordApproval(del, decision, comment) { approvalTarget = null }
            }
        )
    }
}

@Composable
private fun OverviewSection(
    project: ProjectDoc,
    budget: ProjectBudgetDoc?,
    attachments: List<ClientDocumentMetaDoc>,
    canReadBudget: Boolean,
    canWriteBudget: Boolean,
    canManage: Boolean,
    canManageAll: Boolean,
    canContributeAttachment: Boolean,
    isBusy: Boolean,
    onEdit: () -> Unit,
    onEditBudget: () -> Unit,
    onChangeStatus: (ProjectStatus, Long) -> Unit,
    onToggleArchive: () -> Unit,
    onAddAttachment: () -> Unit,
    onOpenAttachment: (String) -> Unit,
    onRemoveAttachment: (String) -> Unit
) {
    val currentStatus = ProjectStatus.fromWire(project.status)
    var sliderVal by remember(project.id, project.progressPercent) {
        mutableFloatStateOf(project.progressPercent.toFloat())
    }

    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("${project.startDate} → ${project.deadline}", style = MaterialTheme.typography.titleSmall, fontFamily = FontFamily.Monospace)
            if (project.category.isNotBlank()) Text("${stringResource(R.string.prj_field_category)}: ${project.category}", style = MaterialTheme.typography.bodySmall)
            Text("${stringResource(R.string.prj_field_manager)}: ${project.managerName.ifBlank { stringResource(R.string.crm_unassigned) }}", style = MaterialTheme.typography.bodySmall)
            if (project.teamMemberNames.isNotEmpty()) {
                Text("${stringResource(R.string.prj_field_team)}: ${project.teamMemberNames.joinToString(", ")}", style = MaterialTheme.typography.bodySmall)
            }
            if (project.description.isNotBlank()) {
                Text(project.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.prj_field_progress, sliderVal.toInt()), style = MaterialTheme.typography.labelMedium)
            LinearProgressIndicator(progress = { (sliderVal / 100f).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
            if (canManage && !project.isArchived) {
                Slider(
                    value = sliderVal,
                    onValueChange = { sliderVal = it },
                    valueRange = 0f..100f,
                    onValueChangeFinished = { onChangeStatus(currentStatus, sliderVal.toLong()) }
                )
            }
        }
    }

    // Status switcher (logs activity atomically!)
    if (canManage && !project.isArchived) {
        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ProjectStatus.boardOrder.forEach { st ->
                FilterChip(
                    selected = currentStatus == st,
                    enabled = !isBusy && currentStatus != st,
                    onClick = { onChangeStatus(st, sliderVal.toLong()) },
                    label = { Text(projectStatusLabel(st)) },
                    modifier = Modifier.testTag("project_status_btn_${st.wire}")
                )
            }
        }
    }

    // Segregated Budget Tracking card — rendered ONLY when caller has finance or project authority
    if (canReadBudget) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
            modifier = Modifier.fillMaxWidth().testTag("project_budget_card")
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.prj_budget_title), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
                    if (canWriteBudget) {
                        TextButton(onClick = onEditBudget, modifier = Modifier.testTag("edit_budget_button")) {
                            Text(stringResource(R.string.prj_budget_edit))
                        }
                    }
                }
                if (budget == null) {
                    Text(stringResource(R.string.prj_budget_not_set), style = MaterialTheme.typography.bodySmall)
                } else {
                    val remaining = budget.budgetPaise - budget.spentPaise
                    val ratio = if (budget.budgetPaise > 0L) (budget.spentPaise.toFloat() / budget.budgetPaise.toFloat()).coerceIn(0f, 1f) else 0f
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text(stringResource(R.string.prj_budget_allocated), style = MaterialTheme.typography.labelSmall)
                            Text(formatInrFromPaise(budget.budgetPaise), fontWeight = FontWeight.Bold)
                        }
                        Column {
                            Text(stringResource(R.string.prj_budget_spent), style = MaterialTheme.typography.labelSmall)
                            Text(formatInrFromPaise(budget.spentPaise), fontWeight = FontWeight.SemiBold)
                        }
                        Column {
                            Text(stringResource(R.string.prj_budget_remaining), style = MaterialTheme.typography.labelSmall)
                            Text(
                                formatInrFromPaise(remaining),
                                fontWeight = FontWeight.SemiBold,
                                color = if (remaining < 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                    LinearProgressIndicator(progress = { ratio }, modifier = Modifier.fillMaxWidth())
                    if (budget.notes.isNotBlank()) {
                        Text(budget.notes, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }

    // Actions
    if (canManage) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onEdit, modifier = Modifier.testTag("edit_project_button")) {
                Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.crm_edit))
            }
            if (canManageAll) {
                OutlinedButton(onClick = onToggleArchive, enabled = !isBusy, modifier = Modifier.testTag("archive_project_button")) {
                    Icon(if (project.isArchived) Icons.Outlined.Unarchive else Icons.Outlined.Archive, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(if (project.isArchived) R.string.crm_restore else R.string.crm_archive))
                }
            }
        }
    }

    HorizontalDivider()
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.prj_attachments_title), style = MaterialTheme.typography.titleSmall)
        if (canContributeAttachment) {
            TextButton(onClick = onAddAttachment) { Text(stringResource(R.string.crm_docs_add)) }
        }
    }
    Text(stringResource(R.string.crm_docs_gcs_notice), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (attachments.isEmpty()) {
        Text(stringResource(R.string.prj_attachments_empty), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else {
        attachments.forEach { att ->
            Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f), modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(att.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(att.category, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { onOpenAttachment(att.url) }) {
                        Icon(Icons.Outlined.OpenInNew, contentDescription = stringResource(R.string.crm_docs_open))
                    }
                    if (canManage) {
                        IconButton(onClick = { onRemoveAttachment(att.id) }) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = stringResource(R.string.crm_docs_remove))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MilestonesSection(
    milestones: List<MilestoneDoc>,
    canManage: Boolean,
    onAddClick: () -> Unit,
    onToggleComplete: (MilestoneDoc) -> Unit
) {
    if (canManage) {
        OutlinedButton(onClick = onAddClick, modifier = Modifier.fillMaxWidth().testTag("add_milestone_button")) {
            Text(stringResource(R.string.prj_milestones_add))
        }
    }
    if (milestones.isEmpty()) {
        Text(stringResource(R.string.prj_milestones_empty), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else {
        milestones.forEach { ms ->
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(ms.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        Text(ms.dueDate, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
                    }
                    if (ms.description.isNotBlank()) Text(ms.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LinearProgressIndicator(progress = { (ms.progressPercent / 100f).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("${ms.status.replace('_', ' ')} · ${ms.progressPercent}%", style = MaterialTheme.typography.labelSmall)
                        if (canManage) {
                            TextButton(onClick = { onToggleComplete(ms) }) {
                                Text(if (ms.status == "completed") "Reopen" else "Mark Done")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeliverablesAndApprovalsSection(
    deliverables: List<DeliverableDoc>,
    approvals: List<ApprovalRecordDoc>,
    canContribute: Boolean,
    canApprove: Boolean,
    onAddClick: () -> Unit,
    onDecide: (DeliverableDoc, String) -> Unit,
    onOpenUrl: (String) -> Unit
) {
    if (canContribute) {
        OutlinedButton(onClick = onAddClick, modifier = Modifier.fillMaxWidth().testTag("add_deliverable_button")) {
            Text(stringResource(R.string.prj_deliverables_add))
        }
    }
    if (deliverables.isEmpty()) {
        Text(stringResource(R.string.prj_deliverables_empty), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else {
        deliverables.forEach { del ->
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(del.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = when (del.status) {
                                "approved" -> MaterialTheme.colorScheme.primaryContainer
                                "changes_requested" -> MaterialTheme.colorScheme.errorContainer
                                else -> MaterialTheme.colorScheme.secondaryContainer
                            }
                        ) {
                            Text(del.status.replace('_', ' '), style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                        }
                    }
                    if (del.description.isNotBlank()) Text(del.description, style = MaterialTheme.typography.bodySmall)
                    if (del.url.isNotBlank()) {
                        TextButton(onClick = { onOpenUrl(del.url) }) {
                            Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.crm_docs_open))
                        }
                    }
                    if (canApprove) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { onDecide(del, "approved") }, modifier = Modifier.testTag("approve_del_${del.id}")) {
                                Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.prj_deliverable_approve))
                            }
                            OutlinedButton(onClick = { onDecide(del, "changes_requested") }) {
                                Text(stringResource(R.string.prj_deliverable_request_changes))
                            }
                        }
                    }
                }
            }
        }
    }

    HorizontalDivider()
    Text(stringResource(R.string.prj_approvals_title), style = MaterialTheme.typography.titleSmall)
    if (approvals.isEmpty()) {
        Text(stringResource(R.string.prj_approvals_empty), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else {
        approvals.forEach { apr ->
            val ts = remember(apr.decidedAt) {
                val date = apr.decidedAt?.toDate() ?: return@remember "—"
                SimpleDateFormat("dd MMM, HH:mm 'IST'", Locale.ENGLISH).apply {
                    timeZone = TimeZone.getTimeZone("Asia/Kolkata")
                }.format(date)
            }
            Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${apr.deliverableTitle} · ${apr.decision.replace('_', ' ')}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        Text(ts, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("${apr.decidedByEmail} (${apr.decidedByRole})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    if (apr.comment.isNotBlank()) Text(apr.comment, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun DiscussionsSection(
    discussions: List<DiscussionCommentDoc>,
    isClientRole: Boolean,
    isBusy: Boolean,
    onPost: (String, Boolean, () -> Unit) -> Unit
) {
    var body by remember { mutableStateOf("") }
    var isInternal by remember { mutableStateOf(!isClientRole) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = body,
            onValueChange = { body = it },
            placeholder = { Text(stringResource(R.string.prj_discuss_placeholder)) },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth().testTag("project_discuss_input")
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            if (!isClientRole) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Switch(checked = isInternal, onCheckedChange = { isInternal = it })
                    Text(
                        stringResource(if (isInternal) R.string.prj_discuss_internal else R.string.prj_discuss_client_visible),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            } else {
                Spacer(Modifier.width(1.dp))
            }
            Button(
                enabled = body.isNotBlank() && !isBusy,
                onClick = { onPost(body, isInternal) { body = "" } },
                modifier = Modifier.testTag("project_discuss_send")
            ) {
                Text(stringResource(R.string.prj_discuss_send))
            }
        }
    }

    if (discussions.isEmpty()) {
        Text(stringResource(R.string.prj_discuss_empty), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else {
        discussions.forEach { c ->
            Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("${c.authorEmail} (${c.authorRole})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        if (c.isInternal) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(12.dp))
                                Text(stringResource(R.string.prj_discuss_internal), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    Text(c.body, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun BudgetEditorDialog(
    initial: ProjectBudgetDoc?,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (Long, Long, String, String) -> Unit
) {
    var budgetStr by remember { mutableStateOf(initial?.let { (it.budgetPaise / 100L).toString() }.orEmpty()) }
    var spentStr by remember { mutableStateOf(initial?.let { (it.spentPaise / 100L).toString() }.orEmpty()) }
    var notes by remember { mutableStateOf(initial?.notes.orEmpty()) }
    var err by remember { mutableStateOf<String?>(null) }
    val errInvalid = stringResource(R.string.crm_field_value_error)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.prj_budget_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = budgetStr, onValueChange = { budgetStr = it }, label = { Text("${stringResource(R.string.prj_budget_allocated)} (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                OutlinedTextField(value = spentStr, onValueChange = { spentStr = it }, label = { Text("${stringResource(R.string.prj_budget_spent)} (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text(stringResource(R.string.prj_budget_notes)) }, minLines = 2)
                err?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy,
                onClick = {
                    val b = parseRupeesToPaise(budgetStr)
                    val s = parseRupeesToPaise(spentStr)
                    if (b == null || s == null) err = errInvalid
                    else onSave(b, s, initial?.currency ?: "INR", notes)
                }
            ) { Text(stringResource(R.string.crm_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.crm_cancel)) } }
    )
}

@Composable
private fun MilestoneEditorDialog(
    defaultDate: String,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (MilestoneDoc) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var dueDate by remember { mutableStateOf(defaultDate) }
    var desc by remember { mutableStateOf("") }
    var clientVisible by remember { mutableStateOf(true) }
    var err by remember { mutableStateOf<String?>(null) }
    val dateErr = stringResource(R.string.prj_date_error_format)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.prj_milestones_add)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text(stringResource(R.string.crm_field_name)) }, singleLine = true)
                OutlinedTextField(value = dueDate, onValueChange = { dueDate = it }, label = { Text(stringResource(R.string.prj_field_deadline)) }, singleLine = true)
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text(stringResource(R.string.prj_field_desc)) }, minLines = 2)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Switch(checked = clientVisible, onCheckedChange = { clientVisible = it })
                    Text(stringResource(R.string.prj_discuss_client_visible), style = MaterialTheme.typography.bodySmall)
                }
                err?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy && title.isNotBlank(),
                onClick = {
                    if (!isValidIsoDateString(dueDate)) err = dateErr
                    else onSave(MilestoneDoc(title = title.trim(), dueDate = dueDate.trim(), description = desc.trim(), clientVisible = clientVisible))
                }
            ) { Text(stringResource(R.string.crm_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.crm_cancel)) } }
    )
}

@Composable
private fun DeliverableEditorDialog(
    defaultDate: String,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (DeliverableDoc) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var dueDate by remember { mutableStateOf(defaultDate) }
    var clientVisible by remember { mutableStateOf(true) }
    var err by remember { mutableStateOf<String?>(null) }
    val urlErr = stringResource(R.string.crm_docs_url_error)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.prj_deliverables_add)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text(stringResource(R.string.crm_docs_title_label)) }, singleLine = true)
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text(stringResource(R.string.prj_field_desc)) }, minLines = 2)
                OutlinedTextField(value = url, onValueChange = { url = it; err = null }, label = { Text(stringResource(R.string.crm_docs_url_label)) }, singleLine = true)
                OutlinedTextField(value = dueDate, onValueChange = { dueDate = it }, label = { Text(stringResource(R.string.prj_field_deadline)) }, singleLine = true)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Switch(checked = clientVisible, onCheckedChange = { clientVisible = it })
                    Text(stringResource(R.string.prj_discuss_client_visible), style = MaterialTheme.typography.bodySmall)
                }
                err?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy && title.isNotBlank(),
                onClick = {
                    if (url.isNotBlank() && !url.trim().startsWith("https://", ignoreCase = true)) err = urlErr
                    else onSave(DeliverableDoc(title = title.trim(), description = desc.trim(), url = url.trim(), dueDate = dueDate.trim(), clientVisible = clientVisible))
                }
            ) { Text(stringResource(R.string.crm_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.crm_cancel)) } }
    )
}

@Composable
private fun SimpleLinkDialog(
    title: String,
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> Unit
) {
    var docTitle by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Brief") }
    var url by remember { mutableStateOf("") }
    var err by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = docTitle, onValueChange = { docTitle = it }, label = { Text(stringResource(R.string.crm_docs_title_label)) }, singleLine = true)
                OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text(stringResource(R.string.crm_docs_category_label)) }, singleLine = true)
                OutlinedTextField(value = url, onValueChange = { url = it; err = false }, label = { Text(stringResource(R.string.crm_docs_url_label)) }, isError = err, singleLine = true)
                if (err) Text(stringResource(R.string.crm_docs_url_error), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(
                enabled = docTitle.isNotBlank() && url.isNotBlank(),
                onClick = {
                    if (!url.trim().startsWith("https://", ignoreCase = true)) err = true
                    else onSave(docTitle.trim(), category.trim().ifBlank { "Brief" }, url.trim())
                }
            ) { Text(stringResource(R.string.crm_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.crm_cancel)) } }
    )
}

@Composable
private fun ApprovalDecisionDialog(
    deliverable: DeliverableDoc,
    decision: String,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var comment by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (decision == "approved") R.string.prj_deliverable_approve
                    else R.string.prj_deliverable_request_changes
                )
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(deliverable.title, style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it },
                    label = { Text(stringResource(R.string.prj_approval_comment_hint)) },
                    minLines = 2
                )
            }
        },
        confirmButton = {
            Button(enabled = !isBusy, onClick = { onConfirm(comment.trim()) }) {
                Text(stringResource(R.string.crm_confirm))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.crm_cancel)) } }
    )
}
