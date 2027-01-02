package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.reports.PdfReportOptions

private val EXPORT_CAPACITY_BENCHMARKS = listOf(20, 32, 40)

@Composable
fun ExportReportDialog(
    metrics: DashboardMetrics,
    canSeePeople: Boolean,
    canSeeProjects: Boolean,
    userEmail: String?,
    userRole: String,
    isExporting: Boolean,
    onDismiss: () -> Unit,
    onSavePdf: (PdfReportOptions) -> Unit,
    onSharePdf: (PdfReportOptions) -> Unit
) {
    var includeWorkload by remember { mutableStateOf(canSeePeople) }
    var includeDeliverables by remember { mutableStateOf(canSeeProjects) }
    var includeMilestones by remember { mutableStateOf(canSeeProjects) }
    var capacityHours by remember { mutableIntStateOf(40) }

    val hasAnySection = includeWorkload || includeDeliverables || includeMilestones
    val buildOptions = {
        PdfReportOptions(
            capacityHours = capacityHours,
            includeWorkload = includeWorkload,
            includeDeliverables = includeDeliverables,
            includeMilestones = includeMilestones,
            generatedByEmail = userEmail.orEmpty(),
            generatedByRole = userRole
        )
    }

    AlertDialog(
        onDismissRequest = { if (!isExporting) onDismiss() },
        icon = {
            Icon(
                imageVector = Icons.Outlined.PictureAsPdf,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text(stringResource(R.string.dash_export_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.dash_export_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text(
                    text = stringResource(R.string.dash_export_sections_label),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                )

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (canSeePeople) {
                        SectionToggleRow(
                            checked = includeWorkload,
                            label = stringResource(R.string.dash_export_opt_workload, metrics.teamWorkload.size),
                            enabled = !isExporting,
                            testTag = "export_toggle_workload",
                            onToggle = { includeWorkload = it }
                        )
                    }
                    if (canSeeProjects) {
                        SectionToggleRow(
                            checked = includeDeliverables,
                            label = stringResource(R.string.dash_export_opt_deliverables, metrics.activeDeliverables.size),
                            enabled = !isExporting,
                            testTag = "export_toggle_deliverables",
                            onToggle = { includeDeliverables = it }
                        )
                        SectionToggleRow(
                            checked = includeMilestones,
                            label = stringResource(R.string.dash_export_opt_milestones, metrics.agencyMilestones.size),
                            enabled = !isExporting,
                            testTag = "export_toggle_milestones",
                            onToggle = { includeMilestones = it }
                        )
                    }
                }

                if (includeWorkload) {
                    HorizontalDivider()
                    Text(
                        text = stringResource(R.string.dash_export_capacity_label),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EXPORT_CAPACITY_BENCHMARKS.forEach { hrs ->
                            FilterChip(
                                selected = capacityHours == hrs,
                                onClick = { if (!isExporting) capacityHours = hrs },
                                label = { Text(stringResource(R.string.dash_chart_cap_chip, hrs)) },
                                modifier = Modifier.testTag("export_cap_$hrs")
                            )
                        }
                    }
                }

                if (!hasAnySection) {
                    Text(
                        text = stringResource(R.string.dash_export_select_one),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                if (isExporting) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(
                            text = stringResource(R.string.dash_export_generating),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { onSharePdf(buildOptions()) },
                    enabled = hasAnySection && !isExporting,
                    modifier = Modifier.testTag("export_pdf_share_btn")
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.dash_export_btn_share), maxLines = 1)
                }
                Button(
                    onClick = { onSavePdf(buildOptions()) },
                    enabled = hasAnySection && !isExporting,
                    modifier = Modifier.testTag("export_pdf_save_btn")
                ) {
                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.dash_export_btn_save), maxLines = 1)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isExporting) {
                Text(stringResource(R.string.crm_close))
            }
        }
    )
}

@Composable
private fun SectionToggleRow(
    checked: Boolean,
    label: String,
    enabled: Boolean,
    testTag: String,
    onToggle: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onToggle,
            enabled = enabled
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}
