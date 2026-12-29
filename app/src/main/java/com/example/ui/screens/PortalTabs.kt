package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Payment
import androidx.compose.material.icons.outlined.RateReview
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.firestore.ApprovalRecordDoc
import com.example.data.firestore.ClientDoc
import com.example.data.firestore.ClientDocumentMetaDoc
import com.example.data.firestore.DeliverableDoc
import com.example.data.firestore.InvoiceDoc
import com.example.data.firestore.InvoiceStatus
import com.example.data.firestore.MilestoneDoc
import com.example.data.firestore.PaymentReceiptDoc
import com.example.data.firestore.ProjectDoc
import com.example.data.firestore.ProjectRequirementDoc
import com.example.data.firestore.formatCurrencyPaise

@Composable
internal fun PortalProfileTab(
    client: ClientDoc?,
    documents: List<ClientDocumentMetaDoc>,
    canEditContact: Boolean,
    onEditContact: () -> Unit,
    onAddDocument: () -> Unit,
    onOpenUrl: (String) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        if (client == null) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.portal_profile_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
            return@LazyColumn
        }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(client.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            if (client.company.isNotBlank()) {
                                Text(client.company, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (client.clientCode.isNotBlank()) {
                            AssistChip(onClick = {}, label = { Text(client.clientCode) })
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    if (client.email.isNotBlank()) Text(stringResource(R.string.portal_label_email, client.email), style = MaterialTheme.typography.bodySmall)
                    if (client.phone.isNotBlank()) Text(stringResource(R.string.portal_label_phone, client.phone), style = MaterialTheme.typography.bodySmall)
                    if (client.address.isNotBlank()) Text(stringResource(R.string.portal_label_address, client.address), style = MaterialTheme.typography.bodySmall)
                    if (client.state.isNotBlank()) Text(stringResource(R.string.portal_label_state, client.state), style = MaterialTheme.typography.bodySmall)
                    if (client.gstin.isNotBlank()) Text(stringResource(R.string.portal_label_gstin, client.gstin), style = MaterialTheme.typography.bodySmall)
                    if (client.accountManagerName.isNotBlank()) {
                        Text(stringResource(R.string.portal_label_account_manager, client.accountManagerName), style = MaterialTheme.typography.bodySmall)
                    }
                    if (canEditContact) {
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = onEditContact,
                            modifier = Modifier.testTag("portal_edit_contact_button")
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.portal_profile_edit))
                        }
                    }
                }
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.portal_uploads_title), style = MaterialTheme.typography.titleMedium)
                TextButton(
                    onClick = onAddDocument,
                    modifier = Modifier.testTag("portal_add_client_doc_button")
                ) {
                    Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.portal_upload_add))
                }
            }
            Text(
                text = stringResource(R.string.portal_upload_https_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (documents.isEmpty()) {
            item {
                Text(
                    stringResource(R.string.portal_uploads_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(documents, key = { it.id }) { doc ->
                FileMetaCard(doc = doc, onOpenUrl = onOpenUrl)
            }
        }
    }
}

@Composable
internal fun PortalProjectsTab(
    projects: List<ProjectDoc>,
    activeProject: ProjectDoc?,
    milestones: List<MilestoneDoc>,
    requirements: List<ProjectRequirementDoc>,
    attachments: List<ClientDocumentMetaDoc>,
    deliverables: List<DeliverableDoc>,
    approvals: List<ApprovalRecordDoc>,
    onSelectProject: (String) -> Unit,
    onAddRequirement: () -> Unit,
    onAddAttachment: () -> Unit,
    onApproveDeliverable: (DeliverableDoc) -> Unit,
    onRequestRevision: (DeliverableDoc) -> Unit,
    onOpenUrl: (String) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        if (projects.isEmpty() || activeProject == null) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.portal_projects_empty), modifier = Modifier.padding(16.dp))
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
                            label = { Text(p.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }
            }
        }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(activeProject.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        AssistChip(onClick = {}, label = { Text(activeProject.status.replace('_', ' ')) })
                    }
                    if (activeProject.deadline.isNotBlank()) {
                        Text(
                            stringResource(R.string.portal_label_deadline, activeProject.deadline),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        stringResource(R.string.portal_progress_label, activeProject.progressPercent.toInt()),
                        style = MaterialTheme.typography.labelMedium
                    )
                    LinearProgressIndicator(
                        progress = { (activeProject.progressPercent.coerceIn(0L, 100L) / 100f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        item { Text(stringResource(R.string.portal_milestones_title), style = MaterialTheme.typography.titleMedium) }
        if (milestones.isEmpty()) {
            item { Text(stringResource(R.string.portal_milestones_empty), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            items(milestones, key = { it.id }) { m ->
                Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(m.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            if (m.dueDate.isNotBlank()) {
                                Text(stringResource(R.string.portal_label_due, m.dueDate), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Text("${m.progressPercent}%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.portal_requirements_title), style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = onAddRequirement, modifier = Modifier.testTag("portal_add_requirement_button")) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.portal_requirement_add))
                }
            }
        }
        if (requirements.isEmpty()) {
            item { Text(stringResource(R.string.portal_requirements_empty), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            items(requirements, key = { it.id }) { req ->
                Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(req.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                            Text(req.status.replace('_', ' ').uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                        if (req.details.isNotBlank()) Text(req.details, style = MaterialTheme.typography.bodySmall)
                        if (req.attachmentUrl.startsWith("https://")) {
                            TextButton(onClick = { onOpenUrl(req.attachmentUrl) }) {
                                Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.msg_open_file))
                            }
                        }
                    }
                }
            }
        }
        item { Text(stringResource(R.string.portal_deliverables_title), style = MaterialTheme.typography.titleMedium) }
        if (deliverables.isEmpty()) {
            item { Text(stringResource(R.string.portal_deliverables_empty), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            items(deliverables, key = { it.id }) { d ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(d.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            AssistChip(onClick = {}, label = { Text(d.status.replace('_', ' ')) })
                        }
                        if (d.description.isNotBlank()) Text(d.description, style = MaterialTheme.typography.bodySmall)
                        if (d.url.startsWith("https://")) {
                            TextButton(onClick = { onOpenUrl(d.url) }) {
                                Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.msg_open_file))
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onApproveDeliverable(d) },
                                modifier = Modifier.testTag("portal_approve_del_${d.id}")
                            ) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.portal_approve))
                            }
                            OutlinedButton(
                                onClick = { onRequestRevision(d) },
                                modifier = Modifier.testTag("portal_revise_del_${d.id}")
                            ) {
                                Icon(Icons.Outlined.RateReview, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.portal_request_revision))
                            }
                        }
                    }
                }
            }
        }
        if (approvals.isNotEmpty()) {
            item { Text(stringResource(R.string.prj_approvals_title), style = MaterialTheme.typography.titleSmall) }
            items(approvals.take(5), key = { it.id }) { app ->
                Text(
                    "• ${app.deliverableTitle}: ${app.decision.replace('_', ' ')}${if (app.comment.isNotBlank()) " — ${app.comment}" else ""}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.portal_uploads_title), style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = onAddAttachment, modifier = Modifier.testTag("portal_add_project_doc_button")) {
                    Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.portal_upload_add))
                }
            }
        }
        if (attachments.isEmpty()) {
            item { Text(stringResource(R.string.portal_uploads_empty), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            items(attachments, key = { it.id }) { doc ->
                FileMetaCard(doc = doc, onOpenUrl = onOpenUrl)
            }
        }
    }
}

@Composable
internal fun PortalBillingTab(
    invoices: List<InvoiceDoc>,
    payments: List<PaymentReceiptDoc>,
    canManageBilling: Boolean,
    onNewInvoice: () -> Unit,
    onRecordPayment: (InvoiceDoc) -> Unit,
    onOpenUrl: (String) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.portal_invoices_title), style = MaterialTheme.typography.titleMedium)
                if (canManageBilling) {
                    Button(onClick = onNewInvoice, modifier = Modifier.testTag("portal_new_invoice_button")) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.portal_invoice_new))
                    }
                }
            }
        }
        if (invoices.isEmpty()) {
            item { Text(stringResource(R.string.portal_invoices_empty), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            items(invoices, key = { it.id }) { inv ->
                val balance = (inv.totalPaise - inv.paidPaise).coerceAtLeast(0L)
                val statusLabel = when (InvoiceStatus.fromWire(inv.status)) {
                    InvoiceStatus.DRAFT -> R.string.portal_inv_status_draft
                    InvoiceStatus.SENT -> R.string.portal_inv_status_sent
                    InvoiceStatus.PARTIALLY_PAID -> R.string.portal_inv_status_partially_paid
                    InvoiceStatus.PAID -> R.string.portal_inv_status_paid
                    InvoiceStatus.OVERDUE -> R.string.portal_inv_status_overdue
                    InvoiceStatus.CANCELLED -> R.string.portal_inv_status_cancelled
                }
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Filled.ReceiptLong, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text(inv.invoiceNumber, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            }
                            AssistChip(onClick = {}, label = { Text(stringResource(statusLabel)) })
                        }
                        if (inv.clientName.isNotBlank()) Text(inv.clientName, style = MaterialTheme.typography.bodySmall)
                        Text(
                            stringResource(R.string.portal_label_issued_due, inv.dueDate, inv.issueDate),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(stringResource(R.string.portal_invoice_total, formatCurrencyPaise(inv.totalPaise, inv.currency)), style = MaterialTheme.typography.labelMedium)
                            Text(stringResource(R.string.portal_invoice_paid, formatCurrencyPaise(inv.paidPaise, inv.currency)), style = MaterialTheme.typography.labelMedium)
                            Text(stringResource(R.string.portal_invoice_balance, formatCurrencyPaise(balance, inv.currency)), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (inv.pdfUrl.startsWith("https://")) {
                                OutlinedButton(onClick = { onOpenUrl(inv.pdfUrl) }) {
                                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.portal_pdf_label))
                                }
                            }
                            if (canManageBilling && balance > 0L && inv.status != "cancelled") {
                                Button(
                                    onClick = { onRecordPayment(inv) },
                                    modifier = Modifier.testTag("portal_pay_inv_${inv.id}")
                                ) {
                                    Icon(Icons.Outlined.Payment, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.portal_record_payment))
                                }
                            }
                        }
                    }
                }
            }
        }
        item {
            Spacer(modifier = Modifier.height(6.dp))
            Text(stringResource(R.string.portal_receipts_title), style = MaterialTheme.typography.titleMedium)
        }
        if (payments.isEmpty()) {
            item { Text(stringResource(R.string.portal_receipts_empty), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            items(payments, key = { it.id }) { p ->
                Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${p.receiptNumber} · ${p.invoiceNumber}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text("${p.paymentDate} · ${p.method.replace('_', ' ')}${if (p.reference.isNotBlank()) " · ${p.reference}" else ""}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(formatCurrencyPaise(p.amountPaise, p.currency), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                            if (p.receiptUrl.startsWith("https://")) {
                                IconButton(onClick = { onOpenUrl(p.receiptUrl) }) {
                                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = stringResource(R.string.msg_open_file))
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
internal fun FileMetaCard(doc: ClientDocumentMetaDoc, onOpenUrl: (String) -> Unit) {
    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                Icon(Icons.Outlined.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column {
                    Text(doc.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(doc.category, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (doc.url.startsWith("https://")) {
                IconButton(onClick = { onOpenUrl(doc.url) }) {
                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = stringResource(R.string.msg_open_file))
                }
            } else {
                Box(modifier = Modifier.size(24.dp)) {
                    Icon(Icons.Outlined.FolderOpen, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
