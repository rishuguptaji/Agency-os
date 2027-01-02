package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.DesignServices
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Preview
import androidx.compose.material.icons.outlined.RateReview
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.firestore.ApprovalRecordDoc
import com.example.data.firestore.DeliverableDoc
import com.example.data.firestore.MilestoneDoc
import com.example.data.firestore.ProjectDoc
import com.example.data.firestore.isPreviewableImage
import com.example.ui.theme.LocalAgencyStatusColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class DeliverableFilter(val wire: String, val labelRes: Int) {
    ALL("all", R.string.portal_del_filter_all),
    SUBMITTED("submitted", R.string.portal_del_filter_submitted),
    CHANGES("changes_requested", R.string.portal_del_filter_changes),
    DRAFT("draft", R.string.portal_del_filter_draft),
    APPROVED("approved", R.string.portal_del_filter_approved)
}

@Composable
internal fun PortalDeliverablesTab(
    projects: List<ProjectDoc>,
    activeProject: ProjectDoc?,
    deliverables: List<DeliverableDoc>,
    milestones: List<MilestoneDoc>,
    approvals: List<ApprovalRecordDoc>,
    isBusy: Boolean,
    onSelectProject: (String) -> Unit,
    onPreviewDraft: (DeliverableDoc) -> Unit,
    onApproveDeliverable: (DeliverableDoc) -> Unit,
    onRequestRevision: (DeliverableDoc) -> Unit,
    onApproveMilestone: (MilestoneDoc) -> Unit,
    onOpenUrl: (String) -> Unit
) {
    var selectedFilter by rememberSaveable { mutableStateOf(DeliverableFilter.ALL) }
    val today = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    val milestonesById = remember(milestones) { milestones.associateBy { it.id } }

    val filteredDeliverables = remember(deliverables, selectedFilter) {
        val base = when (selectedFilter) {
            DeliverableFilter.ALL -> deliverables
            else -> deliverables.filter { it.status == selectedFilter.wire }
        }
        base.sortedWith(
            compareBy<DeliverableDoc>(
                { deliverableSortRank(it.status) },
                { it.dueDate.ifBlank { "9999-12-31" } }
            )
        )
    }

    val awaitingReviewCount = remember(deliverables) {
        deliverables.count { it.status == "submitted" }
    }
    val approvedCount = remember(deliverables) {
        deliverables.count { it.status == "approved" }
    }
    val openMilestonesCount = remember(milestones) {
        milestones.count { it.status != "completed" }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("portal_deliverables_list")
    ) {
        if (projects.isEmpty() || activeProject == null) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            stringResource(R.string.portal_del_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            stringResource(R.string.portal_del_empty_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            return@LazyColumn
        }

        if (projects.size > 1) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(projects, key = { it.id }) { p ->
                        FilterChip(
                            selected = p.id == activeProject.id,
                            onClick = { onSelectProject(p.id) },
                            label = { Text(p.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            modifier = Modifier.testTag("portal_del_project_${p.id}")
                        )
                    }
                }
            }
        }

        item {
            DeliverablesSummaryCard(
                project = activeProject,
                awaitingReviewCount = awaitingReviewCount,
                approvedCount = approvedCount,
                openMilestonesCount = openMilestonesCount
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.portal_del_section_drafts),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(R.string.portal_del_section_drafts_sub),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(DeliverableFilter.entries, key = { it.wire }) { filter ->
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { selectedFilter = filter },
                        label = { Text(stringResource(filter.labelRes), maxLines = 1) },
                        modifier = Modifier.testTag("portal_del_filter_${filter.wire}")
                    )
                }
            }
        }

        if (deliverables.isEmpty()) {
            item {
                EmptyDeliverablesCard(
                    title = stringResource(R.string.portal_del_empty_title),
                    description = stringResource(R.string.portal_del_empty_desc)
                )
            }
        } else if (filteredDeliverables.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.portal_del_no_match),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(filteredDeliverables, key = { it.id }) { deliverable ->
                val isOverdue = deliverable.status != "approved" &&
                    deliverable.dueDate.isNotBlank() &&
                    deliverable.dueDate < today
                val linkedMilestone = milestonesById[deliverable.milestoneId]
                DesignDraftCard(
                    deliverable = deliverable,
                    linkedMilestoneTitle = linkedMilestone?.title.orEmpty(),
                    isOverdue = isOverdue,
                    isBusy = isBusy,
                    onPreview = { onPreviewDraft(deliverable) },
                    onOpenUrl = { onOpenUrl(deliverable.url) },
                    onApprove = { onApproveDeliverable(deliverable) },
                    onRequestRevision = { onRequestRevision(deliverable) }
                )
            }
        }

        item {
            Spacer(modifier = Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.portal_del_section_milestones),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(R.string.portal_del_section_milestones_sub),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (milestones.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.portal_milestones_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(milestones, key = { it.id }) { milestone ->
                val linkedCount = deliverables.count { it.milestoneId == milestone.id }
                val isOverdue = milestone.status != "completed" &&
                    milestone.dueDate.isNotBlank() &&
                    milestone.dueDate < today
                MilestoneApprovalCard(
                    milestone = milestone,
                    linkedDeliverableCount = linkedCount,
                    isOverdue = isOverdue,
                    isBusy = isBusy,
                    onApproveMilestone = { onApproveMilestone(milestone) }
                )
            }
        }

        if (approvals.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Outlined.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.portal_del_section_history),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            items(approvals.take(10), key = { it.id }) { record ->
                SignOffHistoryRow(record = record)
            }
        }
    }
}

@Composable
private fun DeliverablesSummaryCard(
    project: ProjectDoc,
    awaitingReviewCount: Int,
    approvedCount: Int,
    openMilestonesCount: Int
) {
    val statusColors = LocalAgencyStatusColors.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("portal_del_summary_card"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.portal_del_summary_title),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = project.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.Outlined.DesignServices,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SummaryStatTile(
                    label = stringResource(R.string.portal_del_awaiting_review),
                    value = awaitingReviewCount.toString(),
                    tint = statusColors.warning,
                    container = statusColors.warningContainer,
                    modifier = Modifier.weight(1f)
                )
                SummaryStatTile(
                    label = stringResource(R.string.portal_del_approved_count),
                    value = approvedCount.toString(),
                    tint = statusColors.success,
                    container = statusColors.successContainer,
                    modifier = Modifier.weight(1f)
                )
                SummaryStatTile(
                    label = stringResource(R.string.portal_del_milestones_open),
                    value = openMilestonesCount.toString(),
                    tint = MaterialTheme.colorScheme.primary,
                    container = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.weight(1f)
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(
                        R.string.portal_del_progress_fmt,
                        project.progressPercent.toInt().coerceIn(0, 100)
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LinearProgressIndicator(
                    progress = { project.progressPercent.coerceIn(0L, 100L) / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
            }
        }
    }
}

@Composable
private fun SummaryStatTile(
    label: String,
    value: String,
    tint: Color,
    container: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = container,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = tint
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DesignDraftCard(
    deliverable: DeliverableDoc,
    linkedMilestoneTitle: String,
    isOverdue: Boolean,
    isBusy: Boolean,
    onPreview: () -> Unit,
    onOpenUrl: () -> Unit,
    onApprove: () -> Unit,
    onRequestRevision: () -> Unit
) {
    val statusColors = LocalAgencyStatusColors.current
    val (accent, badgeContainer, statusLabel) = when (deliverable.status) {
        "approved" -> Triple(statusColors.success, statusColors.successContainer, stringResource(R.string.portal_del_status_approved))
        "changes_requested" -> Triple(statusColors.error, statusColors.errorContainer, stringResource(R.string.portal_del_status_changes))
        "submitted" -> Triple(statusColors.warning, statusColors.warningContainer, stringResource(R.string.portal_del_status_submitted))
        else -> Triple(statusColors.info, statusColors.infoContainer, stringResource(R.string.portal_del_status_draft))
    }
    val hasHttpsUrl = deliverable.url.startsWith("https://")
    val showImagePreview = hasHttpsUrl && isPreviewableImage("", deliverable.url)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("portal_draft_card_${deliverable.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(modifier = Modifier.height(IntrinsicSize.Min)) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(if (isOverdue) statusColors.error else accent)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = deliverable.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    Surface(
                        color = badgeContainer,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            maxLines = 1
                        )
                    }
                }

                if (deliverable.description.isNotBlank()) {
                    Text(
                        text = deliverable.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (showImagePreview) {
                    AsyncImage(
                        model = deliverable.url,
                        contentDescription = stringResource(R.string.portal_draft_image_cd, deliverable.title),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(176.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable(onClick = onPreview)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (deliverable.dueDate.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                if (isOverdue) Icons.Outlined.WarningAmber else Icons.Outlined.CalendarToday,
                                contentDescription = null,
                                tint = if (isOverdue) statusColors.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (isOverdue) {
                                    "${deliverable.dueDate} · ${stringResource(R.string.portal_del_status_overdue)}"
                                } else {
                                    stringResource(R.string.portal_label_due, deliverable.dueDate)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isOverdue) statusColors.error else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (linkedMilestoneTitle.isNotBlank()) {
                        Text(
                            text = stringResource(R.string.portal_del_linked_ms, linkedMilestoneTitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onPreview,
                        modifier = Modifier.testTag("portal_preview_del_${deliverable.id}")
                    ) {
                        Icon(Icons.Outlined.Preview, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.portal_del_preview_btn))
                    }
                    if (hasHttpsUrl) {
                        TextButton(onClick = onOpenUrl) {
                            Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.msg_open_file))
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onApprove,
                        enabled = !isBusy && deliverable.status != "approved",
                        modifier = Modifier
                            .weight(1f)
                            .testTag("portal_del_approve_${deliverable.id}")
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (deliverable.status == "approved") {
                                stringResource(R.string.portal_del_status_approved)
                            } else {
                                stringResource(R.string.portal_del_approve_short)
                            },
                            maxLines = 1
                        )
                    }
                    OutlinedButton(
                        onClick = onRequestRevision,
                        enabled = !isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("portal_del_revise_${deliverable.id}")
                    ) {
                        Icon(Icons.Outlined.RateReview, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.portal_del_changes_short), maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun MilestoneApprovalCard(
    milestone: MilestoneDoc,
    linkedDeliverableCount: Int,
    isOverdue: Boolean,
    isBusy: Boolean,
    onApproveMilestone: () -> Unit
) {
    val statusColors = LocalAgencyStatusColors.current
    val isCompleted = milestone.status == "completed"
    val (accent, container, statusLabel) = when (milestone.status) {
        "completed" -> Triple(statusColors.success, statusColors.successContainer, stringResource(R.string.portal_ms_status_completed))
        "in_progress" -> Triple(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primaryContainer, stringResource(R.string.portal_ms_status_in_progress))
        "blocked" -> Triple(statusColors.error, statusColors.errorContainer, stringResource(R.string.portal_ms_status_blocked))
        else -> Triple(statusColors.info, statusColors.infoContainer, stringResource(R.string.portal_ms_status_pending))
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("portal_ms_card_${milestone.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (isCompleted) Icons.Outlined.Verified else Icons.Filled.Flag,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = milestone.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(color = container, shape = RoundedCornerShape(8.dp)) {
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        maxLines = 1
                    )
                }
            }

            if (milestone.description.isNotBlank()) {
                Text(
                    text = milestone.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = buildString {
                        if (milestone.dueDate.isNotBlank()) {
                            append(stringResource(R.string.portal_label_due, milestone.dueDate))
                            if (isOverdue) append(" · ${stringResource(R.string.portal_del_status_overdue)}")
                        }
                        if (linkedDeliverableCount > 0) {
                            if (isNotEmpty()) append(" · ")
                            append(stringResource(R.string.portal_del_linked_count, linkedDeliverableCount))
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isOverdue) statusColors.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${milestone.progressPercent.coerceIn(0L, 100L)}%",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = accent
                )
            }

            LinearProgressIndicator(
                progress = { milestone.progressPercent.coerceIn(0L, 100L) / 100f },
                color = accent,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(4.dp))
            )

            if (isCompleted) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 2.dp)
                ) {
                    Icon(
                        Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = statusColors.success,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.portal_ms_approved_badge),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = statusColors.success
                    )
                }
            } else {
                Button(
                    onClick = onApproveMilestone,
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("portal_approve_ms_${milestone.id}")
                ) {
                    Icon(Icons.Outlined.Verified, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.portal_ms_approve_btn))
                }
            }
        }
    }
}

@Composable
private fun SignOffHistoryRow(record: ApprovalRecordDoc) {
    val statusColors = LocalAgencyStatusColors.current
    val isApproved = record.decision == "approved"
    val tint = if (isApproved) statusColors.success else statusColors.error
    val label = if (isApproved) {
        stringResource(R.string.portal_del_decision_approved)
    } else {
        stringResource(R.string.portal_del_decision_changes)
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = record.deliverableTitle,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = tint
                )
            }
            if (record.comment.isNotBlank()) {
                Text(
                    text = record.comment,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (record.decidedByEmail.isNotBlank()) {
                Text(
                    text = stringResource(R.string.portal_del_history_by, record.decidedByEmail),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun EmptyDeliverablesCard(title: String, description: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                Icons.Outlined.DesignServices,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp)
            )
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
internal fun DraftReviewDialog(
    deliverable: DeliverableDoc,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onApprove: (String) -> Unit,
    onRequestChanges: (String) -> Unit
) {
    var feedback by remember { mutableStateOf("") }
    var showFeedbackError by remember { mutableStateOf(false) }
    val hasHttpsUrl = deliverable.url.startsWith("https://")
    val showImagePreview = hasHttpsUrl && isPreviewableImage("", deliverable.url)
    val defaultApproved = stringResource(R.string.portal_approved_comment_default)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.portal_draft_dialog_title), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Text(deliverable.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (deliverable.description.isNotBlank()) {
                    Text(
                        text = deliverable.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (showImagePreview) {
                    AsyncImage(
                        model = deliverable.url,
                        contentDescription = stringResource(R.string.portal_draft_image_cd, deliverable.title),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 160.dp, max = 260.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    )
                } else if (hasHttpsUrl) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.portal_draft_preview_unavailable),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(onClick = { onOpenUrl(deliverable.url) }) {
                                Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.portal_del_open_link))
                            }
                        }
                    }
                } else {
                    Text(
                        text = stringResource(R.string.portal_draft_no_file),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                HorizontalDivider()

                OutlinedTextField(
                    value = feedback,
                    onValueChange = {
                        feedback = it
                        if (showFeedbackError && it.isNotBlank()) showFeedbackError = false
                    },
                    label = { Text(stringResource(R.string.portal_draft_dialog_feedback)) },
                    isError = showFeedbackError,
                    supportingText = if (showFeedbackError) {
                        { Text(stringResource(R.string.portal_del_feedback_required)) }
                    } else null,
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("portal_draft_feedback_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            if (feedback.isBlank()) {
                                showFeedbackError = true
                            } else {
                                onRequestChanges(feedback.trim())
                            }
                        },
                        enabled = !isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("portal_draft_request_changes_btn")
                    ) {
                        Text(stringResource(R.string.portal_draft_dialog_changes), maxLines = 1)
                    }
                    Button(
                        onClick = {
                            onApprove(feedback.trim().ifBlank { defaultApproved })
                        },
                        enabled = !isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("portal_draft_approve_btn")
                    ) {
                        Text(stringResource(R.string.portal_draft_dialog_approve), maxLines = 1)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.crm_close))
            }
        }
    )
}

@Composable
internal fun ApproveMilestoneDialog(
    milestone: MilestoneDoc,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var signerName by remember { mutableStateOf("") }
    var comment by remember { mutableStateOf("") }
    var acknowledged by remember { mutableStateOf(false) }
    val defaultComment = stringResource(R.string.portal_ms_approved_default)
    val signedByText = if (signerName.isNotBlank()) {
        stringResource(R.string.portal_ms_signed_by_fmt, signerName.trim(), comment.trim().ifBlank { defaultComment })
    } else {
        comment.trim().ifBlank { defaultComment }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.portal_ms_dialog_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.portal_ms_dialog_desc, milestone.title),
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = signerName,
                    onValueChange = { signerName = it },
                    label = { Text(stringResource(R.string.portal_ms_signer_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("portal_ms_signer_input")
                )
                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it },
                    label = { Text(stringResource(R.string.portal_ms_comment_label)) },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("portal_ms_comment_input")
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { acknowledged = !acknowledged }
                        .testTag("portal_ms_ack_row"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = acknowledged,
                        onCheckedChange = { acknowledged = it },
                        modifier = Modifier.testTag("portal_ms_ack_checkbox")
                    )
                    Text(
                        text = stringResource(R.string.portal_ms_ack_label),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(signedByText) },
                enabled = !isBusy && acknowledged,
                modifier = Modifier.testTag("portal_ms_confirm_btn")
            ) {
                Text(stringResource(R.string.portal_ms_confirm_btn))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.crm_close))
            }
        }
    )
}

private fun deliverableSortRank(status: String): Int = when (status) {
    "submitted" -> 0
    "changes_requested" -> 1
    "draft" -> 2
    "approved" -> 3
    else -> 4
}
