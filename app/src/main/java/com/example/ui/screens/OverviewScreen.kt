package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material.icons.outlined.Work
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.example.R
import com.example.data.firestore.formatInrFromPaise
import com.example.ui.components.SectionHeader
import com.example.ui.reports.AgencyPdfReportGenerator
import com.example.ui.reports.PdfReportOptions
import com.example.ui.state.DashboardDeliverableItem
import com.example.ui.state.DashboardMilestoneItem
import com.example.ui.theme.LocalAgencyStatusColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class DashboardMetrics(
    val activeLeads: Int = 0,
    val wonLeads: Int = 0,
    val pipelineValuePaise: Long = 0L,
    val stageCounts: List<Pair<String, Int>> = emptyList(),
    val activeProjects: Int = 0,
    val avgProjectProgress: Int = 0,
    val projectStatusCounts: List<Pair<String, Int>> = emptyList(),
    val openTasks: Int = 0,
    val doneTasks: Int = 0,
    val overdueTasks: Int = 0,
    val todayPresent: Int = 0,
    val todayLate: Int = 0,
    val pendingLeaves: Int = 0,
    val totalInvoicedPaise: Long = 0L,
    val totalCollectedPaise: Long = 0L,
    val totalUnpaidPaise: Long = 0L,
    val overdueInvoices: Int = 0,
    val totalThreads: Int = 0,
    val unreadThreads: Int = 0,
    val activeDeliverables: List<DashboardDeliverableItem> = emptyList(),
    val agencyMilestones: List<DashboardMilestoneItem> = emptyList(),
    val teamWorkload: List<TeamWorkloadItem> = emptyList()
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OverviewScreen(
    userEmail: String?,
    userRole: String,
    metrics: DashboardMetrics,
    canSeeCrm: Boolean,
    canSeeProjects: Boolean,
    canSeeTasks: Boolean,
    canSeePeople: Boolean,
    canSeeBilling: Boolean,
    canSeePortal: Boolean,
    canSeeFinance: Boolean = false,
    canSeeAdvisor: Boolean,
    onOpenCrm: () -> Unit,
    onOpenProjects: () -> Unit,
    onOpenTasks: () -> Unit,
    onOpenPeople: () -> Unit,
    onOpenPortal: () -> Unit,
    onOpenFinance: () -> Unit = {},
    onOpenMessages: () -> Unit,
    onOpenAdvisor: () -> Unit,
    modifier: Modifier = Modifier
) {
    val statusColors = LocalAgencyStatusColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showExportDialog by remember { mutableStateOf(false) }
    var isExportingPdf by remember { mutableStateOf(false) }
    var pendingExportOptions by remember { mutableStateOf<PdfReportOptions?>(null) }
    var exportBanner by remember { mutableStateOf<Pair<Int, Boolean>?>(null) }

    val shareChooserTitle = stringResource(R.string.dash_export_share_chooser)
    val createPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val opts = pendingExportOptions
        pendingExportOptions = null
        if (uri == null || opts == null) return@rememberLauncherForActivityResult
        scope.launch {
            isExportingPdf = true
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        AgencyPdfReportGenerator.generateToStream(metrics, opts, out)
                    } ?: error("Output stream unavailable")
                }
            }
            isExportingPdf = false
            showExportDialog = false
            exportBanner = if (result.isSuccess) {
                R.string.dash_export_saved_ok to false
            } else {
                R.string.dash_export_save_err to true
            }
        }
    }

    val handleSharePdf: (PdfReportOptions) -> Unit = { opts ->
        scope.launch {
            isExportingPdf = true
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    AgencyPdfReportGenerator.generateToCacheFile(context, metrics, opts)
                }
            }
            isExportingPdf = false
            result.onSuccess { pdfFile ->
                val shareOk = runCatching {
                    val uri = FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        pdfFile
                    )
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/pdf"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(intent, shareChooserTitle))
                }.isSuccess
                showExportDialog = false
                if (!shareOk) {
                    exportBanner = R.string.dash_export_share_err to true
                }
            }.onFailure {
                showExportDialog = false
                exportBanner = R.string.dash_export_share_err to true
            }
        }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 880.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            exportBanner?.let { (msgRes, isError) ->
                item {
                    Surface(
                        color = if (isError) MaterialTheme.colorScheme.errorContainer
                        else statusColors.successContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dash_export_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(msgRes),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isError) MaterialTheme.colorScheme.onErrorContainer
                                else statusColors.success,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { exportBanner = null }) {
                                Text(stringResource(R.string.crm_close))
                            }
                        }
                    }
                }
            }

            // Hero welcome banner
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = CardDefaults.cardColors(containerColor = statusColors.heroScrimStart)
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Image(
                            painter = painterResource(R.drawable.hero_agency_blueprint_1798374697621),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize()
                        )
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(
                                            statusColors.heroScrimStart.copy(alpha = 0.96f),
                                            statusColors.heroScrimEnd.copy(alpha = 0.72f)
                                        )
                                    )
                                )
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.phase_badge),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = statusColors.onHero,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = statusColors.success.copy(alpha = 0.28f)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.auth_role_badge, userRole),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = statusColors.onHero,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = stringResource(R.string.dash_greeting),
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = statusColors.onHero
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = userEmail?.takeIf { it.isNotBlank() }?.let {
                                        "${stringResource(R.string.dash_subtitle)} ($it)"
                                    } ?: stringResource(R.string.dash_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = statusColors.onHero.copy(alpha = 0.86f)
                                )
                                if (canSeeProjects) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = statusColors.onHero.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                text = stringResource(R.string.dash_hero_deliverables_pill, metrics.activeDeliverables.size),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = statusColors.onHero,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = statusColors.onHero.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                text = stringResource(R.string.dash_hero_milestones_pill, metrics.agencyMilestones.size),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = statusColors.onHero,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            if (canSeeProjects) {
                                ProjectProgressRing(
                                    progressPercent = metrics.avgProjectProgress,
                                    label = stringResource(R.string.dash_hero_delivery_label),
                                    trackColor = statusColors.onHero.copy(alpha = 0.22f),
                                    progressColor = statusColors.success,
                                    contentColor = statusColors.onHero
                                )
                            }
                        }
                    }
                }
            }

            // Quick Actions
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.dash_section_quick),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (canSeeCrm) {
                            AssistChip(
                                onClick = onOpenCrm,
                                leadingIcon = { Icon(Icons.Outlined.Contacts, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                label = { Text(stringResource(R.string.dash_open_crm)) },
                                modifier = Modifier.testTag("dash_quick_crm")
                            )
                        }
                        if (canSeeProjects) {
                            AssistChip(
                                onClick = onOpenProjects,
                                leadingIcon = { Icon(Icons.Outlined.Work, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                label = { Text(stringResource(R.string.dash_open_projects)) },
                                modifier = Modifier.testTag("dash_quick_projects")
                            )
                        }
                        if (canSeeTasks) {
                            AssistChip(
                                onClick = onOpenTasks,
                                leadingIcon = { Icon(Icons.Outlined.TaskAlt, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                label = { Text(stringResource(R.string.dash_open_tasks)) },
                                modifier = Modifier.testTag("dash_quick_tasks")
                            )
                        }
                        if (canSeePeople) {
                            AssistChip(
                                onClick = onOpenPeople,
                                leadingIcon = { Icon(Icons.Outlined.Badge, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                label = { Text(stringResource(R.string.dash_open_people)) },
                                modifier = Modifier.testTag("dash_quick_people")
                            )
                        }
                        if (canSeePortal) {
                            AssistChip(
                                onClick = onOpenPortal,
                                leadingIcon = { Icon(Icons.Outlined.Storefront, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                label = { Text(stringResource(R.string.dash_open_portal)) },
                                modifier = Modifier.testTag("dash_quick_portal")
                            )
                        }
                        if (canSeeFinance) {
                            AssistChip(
                                onClick = onOpenFinance,
                                leadingIcon = { Icon(Icons.Outlined.AccountBalanceWallet, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                label = { Text(stringResource(R.string.dash_open_finance)) },
                                modifier = Modifier.testTag("dash_quick_finance")
                            )
                        }
                        AssistChip(
                            onClick = onOpenMessages,
                            leadingIcon = { Icon(Icons.Outlined.Forum, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            label = { Text(stringResource(R.string.dash_open_messages)) },
                            modifier = Modifier.testTag("dash_quick_messages")
                        )
                        if (canSeeAdvisor) {
                            AssistChip(
                                onClick = onOpenAdvisor,
                                leadingIcon = { Icon(Icons.Outlined.Psychology, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                label = { Text(stringResource(R.string.dash_open_advisor)) },
                                modifier = Modifier.testTag("dash_quick_advisor")
                            )
                        }
                        if (canSeeProjects || canSeePeople) {
                            AssistChip(
                                onClick = { showExportDialog = true },
                                leadingIcon = { Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                label = { Text(stringResource(R.string.dash_export_pdf)) },
                                modifier = Modifier.testTag("dash_quick_export_pdf")
                            )
                        }
                    }
                }
            }

            // Live KPI grid (2 columns via clean Rows)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (canSeeProjects) {
                            DashboardKpiCard(
                                icon = Icons.Outlined.Work,
                                title = stringResource(R.string.dash_kpi_projects),
                                value = metrics.activeProjects.toString(),
                                subtitle = stringResource(R.string.dash_kpi_projects_sub, metrics.avgProjectProgress),
                                accent = MaterialTheme.colorScheme.primary,
                                onClick = onOpenProjects,
                                modifier = Modifier.weight(1f).testTag("dash_kpi_projects")
                            )
                        }
                        if (canSeeTasks) {
                            DashboardKpiCard(
                                icon = Icons.Outlined.TaskAlt,
                                title = stringResource(R.string.dash_kpi_tasks_overdue),
                                value = metrics.overdueTasks.toString(),
                                subtitle = stringResource(R.string.dash_kpi_tasks_sub, metrics.openTasks, metrics.doneTasks),
                                accent = if (metrics.overdueTasks > 0) statusColors.error else statusColors.success,
                                onClick = onOpenTasks,
                                modifier = Modifier.weight(1f).testTag("dash_kpi_tasks")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (canSeeCrm) {
                            DashboardKpiCard(
                                icon = Icons.Outlined.TrendingUp,
                                title = stringResource(R.string.dash_kpi_pipeline),
                                value = formatInrFromPaise(metrics.pipelineValuePaise),
                                subtitle = stringResource(R.string.dash_kpi_leads_sub, metrics.activeLeads, metrics.wonLeads),
                                accent = MaterialTheme.colorScheme.primary,
                                onClick = onOpenCrm,
                                modifier = Modifier.weight(1f).testTag("dash_kpi_pipeline")
                            )
                        }
                        if (canSeePeople) {
                            DashboardKpiCard(
                                icon = Icons.Outlined.Badge,
                                title = stringResource(R.string.dash_kpi_attendance),
                                value = metrics.todayPresent.toString(),
                                subtitle = stringResource(R.string.dash_kpi_attendance_sub, metrics.todayPresent, metrics.todayLate, metrics.pendingLeaves),
                                accent = if (metrics.todayLate > 0) statusColors.warning else statusColors.success,
                                onClick = onOpenPeople,
                                modifier = Modifier.weight(1f).testTag("dash_kpi_attendance")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (canSeeBilling) {
                            DashboardKpiCard(
                                icon = Icons.Outlined.ReceiptLong,
                                title = stringResource(R.string.dash_kpi_billing),
                                value = formatInrFromPaise(metrics.totalUnpaidPaise),
                                subtitle = stringResource(
                                    R.string.dash_kpi_billing_sub,
                                    formatInrFromPaise(metrics.totalCollectedPaise),
                                    metrics.overdueInvoices
                                ),
                                accent = if (metrics.overdueInvoices > 0) statusColors.error else statusColors.warning,
                                onClick = onOpenPortal,
                                modifier = Modifier.weight(1f).testTag("dash_kpi_billing")
                            )
                        }
                        DashboardKpiCard(
                            icon = Icons.Outlined.Forum,
                            title = stringResource(R.string.dash_kpi_messages),
                            value = metrics.unreadThreads.toString(),
                            subtitle = stringResource(R.string.dash_kpi_messages_sub, metrics.totalThreads),
                            accent = if (metrics.unreadThreads > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                            onClick = onOpenMessages,
                            modifier = Modifier.weight(1f).testTag("dash_kpi_messages")
                        )
                    }
                }
            }

            // Active Client Deliverables
            if (canSeeProjects) {
                item {
                    ActiveDeliverablesSection(
                        deliverables = metrics.activeDeliverables,
                        onViewAll = onOpenProjects
                    )
                }
            }

            // Agency Milestones Timeline
            if (canSeeProjects) {
                item {
                    AgencyMilestonesTimelineSection(
                        milestones = metrics.agencyMilestones,
                        onViewAll = onOpenProjects
                    )
                }
            }

            // Team Workload Summary
            if (canSeePeople) {
                item {
                    TeamWorkloadSummarySection(
                        teamWorkload = metrics.teamWorkload,
                        onViewAll = onOpenPeople
                    )
                }
            }

            // Lead Conversion Funnel
            if (canSeeCrm) {
                item {
                    SectionHeader(title = stringResource(R.string.dash_section_funnel))
                }
                item {
                    DistributionCard(
                        entries = metrics.stageCounts,
                        emptyText = stringResource(R.string.dash_no_data),
                        accent = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // Project Health Summary
            if (canSeeProjects) {
                item {
                    SectionHeader(title = stringResource(R.string.dash_section_projects))
                }
                item {
                    DistributionCard(
                        entries = metrics.projectStatusCounts,
                        emptyText = stringResource(R.string.dash_no_data),
                        accent = statusColors.success
                    )
                }
            }

            // Invoice Aging Summary
            if (canSeeBilling) {
                item {
                    SectionHeader(title = stringResource(R.string.dash_section_billing))
                }
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val ratio = if (metrics.totalInvoicedPaise > 0L) {
                                (metrics.totalCollectedPaise.toFloat() / metrics.totalInvoicedPaise.toFloat()).coerceIn(0f, 1f)
                            } else 0f
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                BillingMiniStat(
                                    label = stringResource(R.string.dash_billing_invoiced),
                                    value = formatInrFromPaise(metrics.totalInvoicedPaise),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                BillingMiniStat(
                                    label = stringResource(R.string.dash_billing_collected),
                                    value = formatInrFromPaise(metrics.totalCollectedPaise),
                                    color = statusColors.success
                                )
                                BillingMiniStat(
                                    label = stringResource(R.string.dash_billing_unpaid),
                                    value = formatInrFromPaise(metrics.totalUnpaidPaise),
                                    color = if (metrics.overdueInvoices > 0) statusColors.error else statusColors.warning
                                )
                            }
                            LinearProgressIndicator(
                                progress = { ratio },
                                modifier = Modifier.fillMaxWidth().height(8.dp)
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (showExportDialog) {
        ExportReportDialog(
            metrics = metrics,
            canSeePeople = canSeePeople,
            canSeeProjects = canSeeProjects,
            userEmail = userEmail,
            userRole = userRole,
            isExporting = isExportingPdf,
            onDismiss = { showExportDialog = false },
            onSavePdf = { opts ->
                pendingExportOptions = opts
                createPdfLauncher.launch(AgencyPdfReportGenerator.defaultFilename())
            },
            onSharePdf = handleSharePdf
        )
    }
}

@Composable
private fun DashboardKpiCard(
    icon: ImageVector,
    title: String,
    value: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DistributionCard(
    entries: List<Pair<String, Int>>,
    emptyText: String,
    accent: Color
) {
    val total = entries.sumOf { it.second }.coerceAtLeast(1)
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (entries.isEmpty() || entries.all { it.second == 0 }) {
                Text(
                    text = emptyText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                entries.filter { it.second > 0 }.forEach { (label, count) ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = label.replace('_', ' ').replaceFirstChar { it.uppercase() },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = count.toString(),
                                style = MaterialTheme.typography.labelMedium,
                                color = accent
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (count.toFloat() / total.toFloat()).coerceIn(0f, 1f) },
                            color = accent,
                            modifier = Modifier.fillMaxWidth().height(6.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BillingMiniStat(label: String, value: String, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = color
        )
    }
}
