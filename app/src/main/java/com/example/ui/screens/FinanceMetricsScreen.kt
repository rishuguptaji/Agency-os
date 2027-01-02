package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.firestore.InvoiceDoc
import com.example.data.firestore.ProjectBudgetDoc
import com.example.data.firestore.ProjectDoc
import com.example.data.firestore.TaskDoc
import com.example.data.firestore.formatInrFromPaise
import com.example.ui.theme.LocalAgencyStatusColors
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.roundToLong

data class ProjectFinancialRow(
    val projectId: String,
    val projectCode: String,
    val projectName: String,
    val budgetPaise: Long,
    val spentPaise: Long,
    val invoicedPaise: Long,
    val loggedMinutes: Long,
    val marginPercent: Int?,
    val budgetUsedPercent: Int
)

data class ClientFinancialSummary(
    val clientKey: String,
    val clientName: String,
    val projectCount: Int,
    val totalBudgetPaise: Long,
    val totalSpentPaise: Long,
    val totalInvoicedPaise: Long,
    val totalCollectedPaise: Long,
    val totalLoggedMinutes: Long,
    val revenueBasisPaise: Long,
    val usedInvoicedBasis: Boolean,
    val netProfitPaise: Long,
    val marginPercent: Int?,
    val budgetUsedPercent: Int,
    val effectiveRatePaisePerHr: Long?,
    val projects: List<ProjectFinancialRow>
)

private enum class FinFilter(val labelRes: Int) {
    ALL(R.string.fin_filter_all),
    HEALTHY(R.string.fin_filter_profitable),
    AT_RISK(R.string.fin_filter_at_risk)
}

private enum class FinSort(val labelRes: Int) {
    MARGIN(R.string.fin_sort_margin),
    REVENUE(R.string.fin_sort_revenue),
    HOURS(R.string.fin_sort_hours),
    BUDGET_USED(R.string.fin_sort_budget_used)
}

/** Pure aggregation joining live projects, segregated budgets, tasks, and invoices per client. */
fun computeClientFinancialSummaries(
    projects: List<ProjectDoc>,
    budgets: Map<String, ProjectBudgetDoc>,
    tasks: List<TaskDoc>,
    invoices: List<InvoiceDoc>,
    unassignedLabel: String
): List<ClientFinancialSummary> {
    val activeProjects = projects.filterNot { it.isArchived }
    val validInvoices = invoices.filter { it.status != "draft" && it.status != "cancelled" }
    val activeTasks = tasks.filterNot { it.isArchived }

    val minutesByProject = activeTasks
        .filter { it.projectId.isNotBlank() }
        .groupBy { it.projectId }
        .mapValues { (_, list) -> list.sumOf { it.totalMinutesLogged.coerceAtLeast(0L) } }

    val invoicedByProject = validInvoices
        .filter { it.projectId.isNotBlank() }
        .groupBy { it.projectId }
        .mapValues { (_, list) -> list.sumOf { it.totalPaise.coerceAtLeast(0L) } }

    data class ClientKey(val key: String, val displayName: String)

    val projectsByClient = activeProjects.groupBy { proj ->
        val key = proj.clientId.ifBlank { proj.clientName.lowercase(Locale.US).ifBlank { "unassigned" } }
        val name = proj.clientName.ifBlank { unassignedLabel }
        ClientKey(key, name)
    }

    val invoicesByClient = validInvoices.groupBy { inv ->
        val key = inv.clientId.ifBlank { inv.clientName.lowercase(Locale.US).ifBlank { "unassigned" } }
        val name = inv.clientName.ifBlank { unassignedLabel }
        ClientKey(key, name)
    }

    val allKeys = (projectsByClient.keys.map { it.key } + invoicesByClient.keys.map { it.key }).distinct()
    val namesByKey = mutableMapOf<String, String>()
    projectsByClient.keys.forEach { namesByKey[it.key] = it.displayName }
    invoicesByClient.keys.forEach { namesByKey.putIfAbsent(it.key, it.displayName) }

    return allKeys.mapNotNull { key ->
        val cProjects = projectsByClient.entries.filter { it.key.key == key }.flatMap { it.value }
        val cInvoices = invoicesByClient.entries.filter { it.key.key == key }.flatMap { it.value }
        if (cProjects.isEmpty() && cInvoices.isEmpty()) return@mapNotNull null

        val projRows = cProjects.map { p ->
            val b = budgets[p.id]
            val budgetPaise = b?.budgetPaise?.coerceAtLeast(0L) ?: 0L
            val spentPaise = b?.spentPaise?.coerceAtLeast(0L) ?: 0L
            val invPaise = invoicedByProject[p.id] ?: 0L
            val mins = minutesByProject[p.id] ?: 0L
            val revBasis = if (invPaise > 0L) invPaise else budgetPaise
            val margin = if (revBasis > 0L) (((revBasis - spentPaise).toDouble() / revBasis) * 100.0).roundToInt() else null
            val usedPct = if (budgetPaise > 0L) ((spentPaise.toDouble() / budgetPaise) * 100.0).roundToInt() else 0
            ProjectFinancialRow(
                projectId = p.id,
                projectCode = p.projectCode,
                projectName = p.name,
                budgetPaise = budgetPaise,
                spentPaise = spentPaise,
                invoicedPaise = invPaise,
                loggedMinutes = mins,
                marginPercent = margin,
                budgetUsedPercent = usedPct
            )
        }

        val totalBudget = projRows.sumOf { it.budgetPaise }
        val totalSpent = projRows.sumOf { it.spentPaise }
        val totalInvoiced = cInvoices.sumOf { it.totalPaise.coerceAtLeast(0L) }
        val totalCollected = cInvoices.sumOf { it.paidPaise.coerceAtLeast(0L) }
        val totalMinutes = projRows.sumOf { it.loggedMinutes }
        val usedInvoiced = totalInvoiced > 0L
        val revenueBasis = if (usedInvoiced) totalInvoiced else totalBudget
        val netProfit = revenueBasis - totalSpent
        val marginPct = if (revenueBasis > 0L) {
            ((netProfit.toDouble() / revenueBasis.toDouble()) * 100.0).roundToInt()
        } else null
        val budgetUsedPct = if (totalBudget > 0L) {
            ((totalSpent.toDouble() / totalBudget.toDouble()) * 100.0).roundToInt()
        } else 0
        val effRate = if (totalMinutes > 0L && revenueBasis > 0L) {
            (revenueBasis / (totalMinutes / 60.0)).roundToLong()
        } else null

        ClientFinancialSummary(
            clientKey = key,
            clientName = namesByKey[key].orEmpty().ifBlank { unassignedLabel },
            projectCount = cProjects.size,
            totalBudgetPaise = totalBudget,
            totalSpentPaise = totalSpent,
            totalInvoicedPaise = totalInvoiced,
            totalCollectedPaise = totalCollected,
            totalLoggedMinutes = totalMinutes,
            revenueBasisPaise = revenueBasis,
            usedInvoicedBasis = usedInvoiced,
            netProfitPaise = netProfit,
            marginPercent = marginPct,
            budgetUsedPercent = budgetUsedPct,
            effectiveRatePaisePerHr = effRate,
            projects = projRows.sortedByDescending { it.invoicedPaise + it.budgetPaise }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FinanceMetricsScreen(
    projects: List<ProjectDoc>,
    projectBudgets: Map<String, ProjectBudgetDoc>,
    tasks: List<TaskDoc>,
    invoices: List<InvoiceDoc>,
    canViewInvoices: Boolean,
    modifier: Modifier = Modifier
) {
    val statusColors = LocalAgencyStatusColors.current
    val unassignedLabel = stringResource(R.string.fin_client_unassigned)

    var selectedFilter by remember { mutableStateOf(FinFilter.ALL) }
    var selectedSort by remember { mutableStateOf(FinSort.REVENUE) }
    var expandedClientKey by remember { mutableStateOf<String?>(null) }

    val summaries = remember(projects, projectBudgets, tasks, invoices, unassignedLabel) {
        computeClientFinancialSummaries(projects, projectBudgets, tasks, invoices, unassignedLabel)
    }

    val totalBudget = remember(summaries) { summaries.sumOf { it.totalBudgetPaise } }
    val totalSpent = remember(summaries) { summaries.sumOf { it.totalSpentPaise } }
    val totalInvoiced = remember(summaries) { summaries.sumOf { it.totalInvoicedPaise } }
    val totalCollected = remember(summaries) { summaries.sumOf { it.totalCollectedPaise } }
    val totalLoggedMinutes = remember(summaries) { summaries.sumOf { it.totalLoggedMinutes } }
    val overallRevenueBasis = if (totalInvoiced > 0L) totalInvoiced else totalBudget
    val overallMarginPct = if (overallRevenueBasis > 0L) {
        (((overallRevenueBasis - totalSpent).toDouble() / overallRevenueBasis.toDouble()) * 100.0).roundToInt()
    } else 0
    val overallEffRate = if (totalLoggedMinutes > 0L && overallRevenueBasis > 0L) {
        (overallRevenueBasis / (totalLoggedMinutes / 60.0)).roundToLong()
    } else null

    val filtered = remember(summaries, selectedFilter, selectedSort) {
        val base = when (selectedFilter) {
            FinFilter.ALL -> summaries
            FinFilter.HEALTHY -> summaries.filter { (it.marginPercent ?: 0) >= 20 && it.budgetUsedPercent <= 100 }
            FinFilter.AT_RISK -> summaries.filter { (it.marginPercent != null && it.marginPercent < 20) || it.budgetUsedPercent > 100 }
        }
        when (selectedSort) {
            FinSort.MARGIN -> base.sortedByDescending { it.marginPercent ?: Int.MIN_VALUE }
            FinSort.REVENUE -> base.sortedByDescending { it.revenueBasisPaise }
            FinSort.HOURS -> base.sortedByDescending { it.totalLoggedMinutes }
            FinSort.BUDGET_USED -> base.sortedByDescending { it.budgetUsedPercent }
        }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 880.dp)
                .testTag("finance_metrics_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Executive Hero Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = CardDefaults.cardColors(containerColor = statusColors.heroScrimStart)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(statusColors.heroScrimStart, statusColors.heroScrimEnd)
                                )
                            )
                            .padding(20.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = statusColors.success.copy(alpha = 0.25f)
                                ) {
                                    Text(
                                        text = stringResource(R.string.fin_hero_badge),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = statusColors.onHero,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.fin_hero_title),
                                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                    color = statusColors.onHero
                                )
                                Text(
                                    text = stringResource(
                                        if (canViewInvoices) R.string.fin_hero_subtitle_full else R.string.fin_hero_subtitle_pm
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = statusColors.onHero.copy(alpha = 0.85f)
                                )
                            }
                            ProjectProgressRing(
                                progressPercent = overallMarginPct.coerceIn(0, 100),
                                label = stringResource(R.string.fin_hero_margin_label),
                                trackColor = statusColors.onHero.copy(alpha = 0.22f),
                                progressColor = when {
                                    overallMarginPct >= 25 -> statusColors.success
                                    overallMarginPct >= 10 -> statusColors.warning
                                    else -> statusColors.error
                                },
                                contentColor = statusColors.onHero
                            )
                        }
                    }
                }
            }

            if (!canViewInvoices) {
                item {
                    Surface(
                        color = statusColors.infoContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Outlined.Info, contentDescription = null, tint = statusColors.info, modifier = Modifier.size(18.dp))
                            Text(
                                text = stringResource(R.string.fin_pm_notice),
                                style = MaterialTheme.typography.bodySmall,
                                color = statusColors.info
                            )
                        }
                    }
                }
            }

            // KPI grid
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FinanceKpiTile(
                            label = stringResource(R.string.fin_kpi_budget),
                            value = formatInrFromPaise(totalBudget),
                            icon = Icons.Outlined.AccountBalanceWallet,
                            accent = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        FinanceKpiTile(
                            label = stringResource(R.string.fin_kpi_spent),
                            value = formatInrFromPaise(totalSpent),
                            icon = Icons.Outlined.TrendingUp,
                            accent = if (totalBudget > 0 && totalSpent > totalBudget) statusColors.error else statusColors.warning,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (canViewInvoices) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            FinanceKpiTile(
                                label = stringResource(R.string.fin_kpi_invoiced),
                                value = formatInrFromPaise(totalInvoiced),
                                icon = Icons.Outlined.ReceiptLong,
                                accent = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            FinanceKpiTile(
                                label = stringResource(R.string.fin_kpi_collected),
                                value = formatInrFromPaise(totalCollected),
                                icon = Icons.Outlined.AccountBalanceWallet,
                                accent = statusColors.success,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val hrsStr = String.format(Locale.US, "%.1fh", totalLoggedMinutes / 60.0)
                        FinanceKpiTile(
                            label = stringResource(R.string.fin_kpi_hours),
                            value = hrsStr,
                            icon = Icons.Outlined.Schedule,
                            accent = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        FinanceKpiTile(
                            label = stringResource(R.string.fin_kpi_eff_rate),
                            value = overallEffRate?.let { "${formatInrFromPaise(it)}/h" } ?: "—",
                            icon = Icons.Outlined.TrendingUp,
                            accent = statusColors.success,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (summaries.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Outlined.AccountBalanceWallet, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                            Text(stringResource(R.string.fin_empty_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(stringResource(R.string.fin_empty_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                        }
                    }
                }
            } else {
                // Revenue vs Cost grouped bar chart
                item {
                    ClientProfitabilityChartCard(summaries = summaries)
                }

                // Filter & Sort header
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.fin_section_clients),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FinFilter.entries.forEach { f ->
                                FilterChip(
                                    selected = selectedFilter == f,
                                    onClick = { selectedFilter = f },
                                    label = { Text(stringResource(f.labelRes)) },
                                    modifier = Modifier.testTag("fin_filter_${f.name.lowercase(Locale.US)}")
                                )
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FinSort.entries.forEach { s ->
                                FilterChip(
                                    selected = selectedSort == s,
                                    onClick = { selectedSort = s },
                                    label = { Text(stringResource(s.labelRes)) },
                                    modifier = Modifier.testTag("fin_sort_${s.name.lowercase(Locale.US)}")
                                )
                            }
                        }
                    }
                }

                if (filtered.isEmpty()) {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = stringResource(R.string.fin_no_match),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(filtered, key = { it.clientKey }) { summary ->
                        ClientFinancialCard(
                            summary = summary,
                            expanded = expandedClientKey == summary.clientKey,
                            onToggleExpand = {
                                expandedClientKey = if (expandedClientKey == summary.clientKey) null else summary.clientKey
                            }
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun FinanceKpiTile(
    label: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
            }
            Text(value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ClientProfitabilityChartCard(summaries: List<ClientFinancialSummary>) {
    val statusColors = LocalAgencyStatusColors.current
    val chartItems = remember(summaries) { summaries.sortedByDescending { max(it.revenueBasisPaise, it.totalSpentPaise) }.take(10) }
    var selectedKey by remember { mutableStateOf<String?>(null) }
    val selected = remember(chartItems, selectedKey) { chartItems.firstOrNull { it.clientKey == selectedKey } ?: chartItems.firstOrNull() }
    val peak = remember(chartItems) {
        chartItems.maxOfOrNull { max(it.revenueBasisPaise, it.totalSpentPaise) }?.coerceAtLeast(1L) ?: 1L
    }

    Card(
        modifier = Modifier.fillMaxWidth().testTag("fin_profitability_chart"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.fin_chart_title), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                Text(stringResource(R.string.fin_chart_subtitle), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                FinLegendDot(MaterialTheme.colorScheme.primary, stringResource(R.string.fin_chart_legend_rev))
                FinLegendDot(statusColors.warning, stringResource(R.string.fin_chart_legend_cost))
            }

            val chartH = 156.dp
            val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            val revColor = MaterialTheme.colorScheme.primary
            val costColor = statusColors.warning
            val overColor = statusColors.error

            Box(modifier = Modifier.fillMaxWidth().height(chartH + 28.dp)) {
                Canvas(modifier = Modifier.fillMaxWidth().height(chartH)) {
                    listOf(0f, 0.33f, 0.66f, 1f).forEach { f ->
                        val gy = size.height * f
                        drawLine(gridColor, Offset(0f, gy), Offset(size.width, gy), 1.dp.toPx())
                    }
                }
                Row(
                    modifier = Modifier.fillMaxSize().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    chartItems.forEach { item ->
                        val isSel = selected?.clientKey == item.clientKey
                        val cd = stringResource(
                            R.string.fin_chart_bar_cd,
                            item.clientName,
                            formatInrFromPaise(item.revenueBasisPaise),
                            formatInrFromPaise(item.totalSpentPaise)
                        )
                        val isOver = item.totalSpentPaise > item.revenueBasisPaise && item.revenueBasisPaise > 0L
                        Column(
                            modifier = Modifier
                                .width(60.dp)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSel) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f) else Color.Transparent)
                                .clickable { selectedKey = item.clientKey }
                                .semantics { contentDescription = cd }
                                .testTag("fin_chart_bar_${item.clientKey}"),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(modifier = Modifier.fillMaxWidth().height(chartH).padding(horizontal = 8.dp)) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val gap = 4.dp.toPx()
                                    val barW = ((size.width - gap) / 2f).coerceAtLeast(8.dp.toPx())
                                    val r = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                                    val revH = ((item.revenueBasisPaise.toFloat() / peak.toFloat()) * size.height).coerceAtLeast(2.dp.toPx())
                                    val costH = ((item.totalSpentPaise.toFloat() / peak.toFloat()) * size.height).coerceAtLeast(2.dp.toPx())
                                    drawRoundRect(revColor, Offset(0f, size.height - revH), Size(barW, revH), r)
                                    drawRoundRect(if (isOver) overColor else costColor, Offset(barW + gap, size.height - costH), Size(barW, costH), r)
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = item.clientName.trim().split(" ").firstOrNull().orEmpty().take(8),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium),
                                color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            selected?.let { item ->
                val marginText = item.marginPercent?.let { "$it%" } ?: "—"
                val rateText = item.effectiveRatePaisePerHr?.let { "${formatInrFromPaise(it)}/hr" } ?: "—"
                val isLoss = item.netProfitPaise < 0L
                val tint = if (isLoss) statusColors.error else statusColors.success
                val bg = if (isLoss) statusColors.errorContainer else statusColors.successContainer
                Surface(color = bg, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.clientName, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                stringResource(R.string.fin_chart_tooltip_margin, formatInrFromPaise(item.netProfitPaise), marginText),
                                style = MaterialTheme.typography.bodySmall,
                                color = tint
                            )
                        }
                        Text(rateText, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = tint)
                    }
                }
            }
        }
    }
}

@Composable
private fun ClientFinancialCard(
    summary: ClientFinancialSummary,
    expanded: Boolean,
    onToggleExpand: () -> Unit
) {
    val statusColors = LocalAgencyStatusColors.current
    val margin = summary.marginPercent
    val (tint, bg, badgeLabel) = when {
        margin == null -> Triple(statusColors.info, statusColors.infoContainer, stringResource(R.string.fin_client_no_budget))
        margin < 0 || summary.budgetUsedPercent > 100 -> Triple(statusColors.error, statusColors.errorContainer, stringResource(R.string.fin_client_margin_loss))
        margin < 20 -> Triple(statusColors.warning, statusColors.warningContainer, stringResource(R.string.fin_client_margin_watch))
        else -> Triple(statusColors.success, statusColors.successContainer, stringResource(R.string.fin_client_margin_healthy))
    }
    val hrsFormatted = String.format(Locale.US, "%.1f", summary.totalLoggedMinutes / 60.0)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggleExpand)
            .testTag("fin_client_card_${summary.clientKey}"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(summary.clientName, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        stringResource(R.string.fin_client_projects_fmt, summary.projectCount, hrsFormatted),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(color = bg, shape = RoundedCornerShape(999.dp)) {
                    Text(
                        text = if (margin != null) "$badgeLabel · $margin%" else badgeLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = tint,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text(stringResource(R.string.fin_kpi_budget), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(formatInrFromPaise(summary.totalBudgetPaise), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                }
                Column {
                    Text(stringResource(R.string.fin_kpi_spent), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(formatInrFromPaise(summary.totalSpentPaise), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(stringResource(R.string.fin_client_profit_label), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(formatInrFromPaise(summary.netProfitPaise), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = tint)
                }
            }

            if (summary.totalBudgetPaise > 0L) {
                LinearProgressIndicator(
                    progress = { (summary.budgetUsedPercent / 100f).coerceIn(0f, 1f) },
                    color = tint,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp))
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = buildString {
                        append(stringResource(if (summary.usedInvoicedBasis) R.string.fin_client_basis_invoiced else R.string.fin_client_basis_budget))
                        append(" · ")
                        append(
                            summary.effectiveRatePaisePerHr?.let {
                                stringResource(R.string.fin_client_rate_fmt, formatInrFromPaise(it))
                            } ?: stringResource(R.string.fin_client_no_hours)
                        )
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (summary.projects.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.fin_expand_projects, summary.projects.size), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Icon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    }
                }
            }

            AnimatedVisibility(visible = expanded, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                Column(modifier = Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HorizontalDivider()
                    summary.projects.forEach { proj ->
                        val pHrs = String.format(Locale.US, "%.1f", proj.loggedMinutes / 60.0)
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(
                                        text = if (proj.projectCode.isNotBlank()) "${proj.projectCode} · ${proj.projectName}" else proj.projectName,
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                                    )
                                    proj.marginPercent?.let { m ->
                                        Text(
                                            text = "$m%",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = if (m < 0) statusColors.error else if (m < 20) statusColors.warning else statusColors.success
                                        )
                                    }
                                }
                                Text(
                                    text = stringResource(R.string.fin_row_budget_spent, formatInrFromPaise(proj.budgetPaise), formatInrFromPaise(proj.spentPaise)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = stringResource(R.string.fin_row_inv_hrs, formatInrFromPaise(proj.invoicedPaise), pHrs),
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

@Composable
private fun FinLegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
