package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.AssignmentTurnedIn
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.firestore.todayIsoDateIst
import com.example.ui.state.DashboardDeliverableItem
import com.example.ui.state.DashboardMilestoneItem
import com.example.ui.theme.LocalAgencyStatusColors
import java.util.Locale

data class TeamWorkloadItem(
    val userUid: String,
    val name: String,
    val subtitle: String,
    val activeTasks: Int,
    val overdueTasks: Int,
    val activeProjects: Int,
    val loggedMinutes: Long
)

@Composable
fun ProjectProgressRing(
    progressPercent: Int,
    label: String,
    ringSize: Dp = 84.dp,
    trackColor: Color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.2f),
    progressColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary,
    modifier: Modifier = Modifier
) {
    val targetFraction = (progressPercent.coerceIn(0, 100)) / 100f
    val animatedSweep by animateFloatAsState(
        targetValue = targetFraction * 360f,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "delivery_ring_sweep"
    )

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(modifier = Modifier.size(ringSize), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.size(ringSize)) {
                val strokeWidth = 8.dp.toPx()
                val inset = strokeWidth / 2f
                val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
                drawArc(
                    color = progressColor,
                    startAngle = -90f,
                    sweepAngle = animatedSweep,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
            }
            Text(
                text = "${progressPercent.coerceIn(0, 100)}%",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = contentColor
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor.copy(alpha = 0.85f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ActiveDeliverablesSection(
    deliverables: List<DashboardDeliverableItem>,
    onViewAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val statusColors = LocalAgencyStatusColors.current
    val today = remember { todayIsoDateIst() }
    var selectedStatus by remember { mutableStateOf<String?>(null) }

    val filtered = remember(deliverables, selectedStatus) {
        val base = if (selectedStatus == null) deliverables
        else deliverables.filter { it.deliverable.status == selectedStatus }
        base.take(6)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        DashboardSectionHeader(
            title = stringResource(R.string.dash_section_deliverables),
            subtitle = stringResource(R.string.dash_section_deliverables_sub),
            count = deliverables.size,
            onViewAll = onViewAll,
            viewAllTestTag = "dash_deliverables_view_all"
        )

        val filterOptions = listOf(
            null to R.string.dash_filter_all,
            "submitted" to R.string.dash_filter_in_review,
            "changes_requested" to R.string.dash_filter_revision,
            "draft" to R.string.dash_filter_draft,
            "approved" to R.string.dash_filter_approved
        )
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            filterOptions.forEach { (statusKey, labelRes) ->
                FilterChip(
                    selected = selectedStatus == statusKey,
                    onClick = { selectedStatus = statusKey },
                    label = { Text(stringResource(labelRes)) },
                    modifier = Modifier.testTag("dash_del_filter_${statusKey ?: "all"}")
                )
            }
        }

        if (filtered.isEmpty()) {
            DashboardEmptyCard(
                icon = Icons.Outlined.AssignmentTurnedIn,
                title = stringResource(R.string.dash_empty_deliverables_title),
                description = stringResource(R.string.dash_empty_deliverables_desc)
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                filtered.forEach { item ->
                    val del = item.deliverable
                    val isOverdue = del.dueDate.isNotBlank() && del.dueDate < today && del.status != "approved"
                    val (accent, badgeBg, labelText) = when (del.status) {
                        "approved" -> Triple(statusColors.success, statusColors.successContainer, stringResource(R.string.dash_filter_approved))
                        "changes_requested" -> Triple(statusColors.error, statusColors.errorContainer, stringResource(R.string.dash_filter_revision))
                        "submitted" -> Triple(statusColors.warning, statusColors.warningContainer, stringResource(R.string.dash_filter_in_review))
                        else -> Triple(statusColors.info, statusColors.infoContainer, stringResource(R.string.dash_filter_draft))
                    }

                    AnimatedVisibility(visible = true, enter = fadeIn()) {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onViewAll)
                                .testTag("dash_deliverable_card_${del.id}"),
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isOverdue) statusColors.error.copy(alpha = 0.45f)
                                else MaterialTheme.colorScheme.outlineVariant
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(4.dp)
                                        .fillMaxHeight()
                                        .background(if (isOverdue) statusColors.error else accent)
                                )
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = del.title,
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val meta = if (item.clientName.isNotBlank()) {
                                                stringResource(R.string.dash_deliverable_meta, item.projectName, item.clientName)
                                            } else {
                                                item.projectName.ifBlank { item.projectCode }
                                            }
                                            Text(
                                                text = meta,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        StatusPill(text = labelText, textColor = accent, containerColor = badgeBg)
                                    }

                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (item.projectCode.isNotBlank()) {
                                            MetaTag(text = item.projectCode, color = MaterialTheme.colorScheme.primary)
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isOverdue) Icons.Outlined.WarningAmber else Icons.Outlined.CalendarToday,
                                                contentDescription = null,
                                                modifier = Modifier.size(13.dp),
                                                tint = if (isOverdue) statusColors.error else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = when {
                                                    del.dueDate.isBlank() -> stringResource(R.string.dash_no_due_date)
                                                    isOverdue -> "${del.dueDate} · ${stringResource(R.string.dash_status_overdue)}"
                                                    else -> del.dueDate
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isOverdue) statusColors.error else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (del.clientVisible) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Visibility,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(13.dp),
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Text(
                                                    text = stringResource(R.string.dash_client_visible),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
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
}

@Composable
fun AgencyMilestonesTimelineSection(
    milestones: List<DashboardMilestoneItem>,
    onViewAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val statusColors = LocalAgencyStatusColors.current
    val today = remember { todayIsoDateIst() }
    val completedCount = remember(milestones) {
        milestones.count { it.milestone.status == "completed" || it.milestone.progressPercent >= 100L }
    }
    val visibleMilestones = remember(milestones) { milestones.take(6) }
    val overallRatio = if (milestones.isNotEmpty()) {
        (completedCount.toFloat() / milestones.size.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        DashboardSectionHeader(
            title = stringResource(R.string.dash_section_milestones),
            subtitle = stringResource(R.string.dash_section_milestones_sub),
            count = milestones.size,
            onViewAll = onViewAll,
            viewAllTestTag = "dash_milestones_view_all"
        )

        if (milestones.isEmpty()) {
            DashboardEmptyCard(
                icon = Icons.Outlined.Flag,
                title = stringResource(R.string.dash_empty_milestones_title),
                description = stringResource(R.string.dash_empty_milestones_desc)
            )
        } else {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.dash_milestones_done_ratio, completedCount, milestones.size),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${(overallRatio * 100).toInt()}%",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    LinearProgressIndicator(
                        progress = { overallRatio },
                        color = statusColors.success,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(999.dp))
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    val railColor = MaterialTheme.colorScheme.outlineVariant
                    Column(modifier = Modifier.fillMaxWidth()) {
                        visibleMilestones.forEachIndexed { index, item ->
                            val ms = item.milestone
                            val isDone = ms.status == "completed" || ms.progressPercent >= 100L
                            val isOverdue = !isDone && ms.dueDate.isNotBlank() && ms.dueDate < today
                            val dotColor = when {
                                isDone -> statusColors.success
                                isOverdue -> statusColors.error
                                ms.status == "in_progress" || ms.progressPercent > 0L -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.outline
                            }
                            val statusLabel = when {
                                isDone -> stringResource(R.string.dash_status_completed)
                                isOverdue -> stringResource(R.string.dash_status_overdue)
                                ms.status == "in_progress" || ms.progressPercent > 0L -> stringResource(R.string.dash_status_in_progress)
                                else -> stringResource(R.string.dash_status_pending)
                            }
                            val isLast = index == visibleMilestones.lastIndex

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min)
                                    .clickable(onClick = onViewAll)
                                    .testTag("dash_milestone_row_${ms.id}")
                            ) {
                                // Vertical timeline rail with status dot
                                Canvas(
                                    modifier = Modifier
                                        .width(24.dp)
                                        .fillMaxHeight()
                                ) {
                                    val centerX = size.width / 2f
                                    val dotY = 14.dp.toPx()
                                    if (index > 0) {
                                        drawLine(
                                            color = railColor,
                                            start = Offset(centerX, 0f),
                                            end = Offset(centerX, dotY - 6.dp.toPx()),
                                            strokeWidth = 2.dp.toPx()
                                        )
                                    }
                                    if (!isLast) {
                                        drawLine(
                                            color = railColor,
                                            start = Offset(centerX, dotY + 6.dp.toPx()),
                                            end = Offset(centerX, size.height),
                                            strokeWidth = 2.dp.toPx()
                                        )
                                    }
                                    drawCircle(
                                        color = dotColor.copy(alpha = 0.2f),
                                        radius = 8.dp.toPx(),
                                        center = Offset(centerX, dotY)
                                    )
                                    drawCircle(
                                        color = dotColor,
                                        radius = 4.5.dp.toPx(),
                                        center = Offset(centerX, dotY)
                                    )
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(top = 4.dp, bottom = if (isLast) 2.dp else 14.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = ms.title,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                                        )
                                        Text(
                                            text = ms.dueDate.ifBlank { stringResource(R.string.dash_no_due_date) },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isOverdue) statusColors.error else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (item.projectCode.isNotBlank()) "${item.projectCode} · ${item.projectName}" else item.projectName,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                                        )
                                        StatusPill(
                                            text = "$statusLabel · ${ms.progressPercent.coerceIn(0L, 100L)}%",
                                            textColor = dotColor,
                                            containerColor = dotColor.copy(alpha = 0.14f)
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { (ms.progressPercent.coerceIn(0L, 100L) / 100f) },
                                        color = dotColor,
                                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(999.dp))
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TeamWorkloadSummarySection(
    teamWorkload: List<TeamWorkloadItem>,
    onViewAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val statusColors = LocalAgencyStatusColors.current
    val totalOpenTasks = remember(teamWorkload) { teamWorkload.sumOf { it.activeTasks } }
    val totalLoggedHours = remember(teamWorkload) {
        val totalMins = teamWorkload.sumOf { it.loggedMinutes }
        String.format(Locale.US, "%.1f", totalMins / 60.0)
    }
    val visibleMembers = remember(teamWorkload) {
        teamWorkload.sortedByDescending { it.activeTasks + (it.overdueTasks * 2) }.take(6)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        DashboardSectionHeader(
            title = stringResource(R.string.dash_section_workload),
            subtitle = stringResource(R.string.dash_section_workload_sub),
            count = teamWorkload.size,
            onViewAll = onViewAll,
            viewAllTestTag = "dash_workload_view_all"
        )

        if (teamWorkload.isEmpty()) {
            DashboardEmptyCard(
                icon = Icons.Outlined.Groups,
                title = stringResource(R.string.dash_empty_workload_title),
                description = stringResource(R.string.dash_empty_workload_desc)
            )
        } else {
            WorkloadDistributionChartCard(
                teamWorkload = teamWorkload,
                onMemberClick = onViewAll
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Summary strip
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        WorkloadSummaryStat(
                            label = stringResource(R.string.dash_workload_members),
                            value = teamWorkload.size.toString(),
                            color = MaterialTheme.colorScheme.primary
                        )
                        WorkloadSummaryStat(
                            label = stringResource(R.string.dash_workload_active_tasks),
                            value = totalOpenTasks.toString(),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        WorkloadSummaryStat(
                            label = stringResource(R.string.dash_workload_logged),
                            value = totalLoggedHours,
                            color = statusColors.success
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        visibleMembers.forEach { member ->
                            val capacityRatio = (member.activeTasks.toFloat() / 8f).coerceIn(0f, 1f)
                            val (loadColor, loadBg, loadLabel) = when {
                                member.overdueTasks > 0 || member.activeTasks >= 7 ->
                                    Triple(statusColors.error, statusColors.errorContainer, stringResource(R.string.dash_workload_band_high))
                                member.activeTasks >= 4 ->
                                    Triple(statusColors.warning, statusColors.warningContainer, stringResource(R.string.dash_workload_band_balanced))
                                else ->
                                    Triple(statusColors.success, statusColors.successContainer, stringResource(R.string.dash_workload_band_light))
                            }
                            val initials = member.name.split(" ")
                                .filter { it.isNotBlank() }
                                .take(2)
                                .joinToString("") { it.first().uppercase() }
                                .ifBlank { "?" }
                            val hrsFormatted = String.format(Locale.US, "%.1f", member.loggedMinutes / 60.0)

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = onViewAll)
                                    .testTag("dash_workload_row_${member.userUid}"),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(loadBg),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = initials,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = loadColor
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = member.name,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (member.subtitle.isNotBlank()) {
                                            Text(
                                                text = member.subtitle,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    StatusPill(text = loadLabel, textColor = loadColor, containerColor = loadBg)
                                }

                                LinearProgressIndicator(
                                    progress = { capacityRatio },
                                    color = loadColor,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp))
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(R.string.dash_workload_tasks_fmt, member.activeTasks),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = stringResource(R.string.dash_workload_projects_fmt, member.activeProjects),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(
                                            Icons.Outlined.Schedule,
                                            contentDescription = null,
                                            modifier = Modifier.size(12.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = stringResource(R.string.dash_workload_hours_fmt, hrsFormatted),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (member.overdueTasks > 0) {
                                        Text(
                                            text = stringResource(R.string.dash_workload_overdue_fmt, member.overdueTasks),
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = statusColors.error
                                        )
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

@Composable
private fun DashboardSectionHeader(
    title: String,
    subtitle: String,
    count: Int,
    onViewAll: () -> Unit,
    viewAllTestTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = count.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        TextButton(
            onClick = onViewAll,
            modifier = Modifier.testTag(viewAllTestTag)
        ) {
            Text(stringResource(R.string.dash_view_all))
            Spacer(modifier = Modifier.width(2.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun StatusPill(text: String, textColor: Color, containerColor: Color) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = containerColor
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = textColor,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MetaTag(text: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = color.copy(alpha = 0.1f)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = color,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun WorkloadSummaryStat(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = color
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun DashboardEmptyCard(
    icon: ImageVector,
    title: String,
    description: String
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
