package com.example.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import com.example.data.firestore.todayIsoDateIst
import com.example.ui.state.PortalViewModel

@Composable
fun ClientPortalScreen(viewModel: PortalViewModel) {
    val context = LocalContext.current
    val clients by viewModel.clients.collectAsStateWithLifecycle()
    val activeClient by viewModel.activeClient.collectAsStateWithLifecycle()
    val clientDocs by viewModel.clientDocuments.collectAsStateWithLifecycle()
    val projects by viewModel.scopedProjects.collectAsStateWithLifecycle()
    val activeProject by viewModel.activeProject.collectAsStateWithLifecycle()
    val milestones by viewModel.milestones.collectAsStateWithLifecycle()
    val deliverables by viewModel.deliverables.collectAsStateWithLifecycle()
    val approvals by viewModel.approvals.collectAsStateWithLifecycle()
    val projectAttachments by viewModel.projectAttachments.collectAsStateWithLifecycle()
    val requirements by viewModel.requirements.collectAsStateWithLifecycle()
    val invoices by viewModel.invoices.collectAsStateWithLifecycle()
    val payments by viewModel.payments.collectAsStateWithLifecycle()
    val banner by viewModel.banner.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }
    var showEditContact by remember { mutableStateOf(false) }
    var showAddClientDoc by remember { mutableStateOf(false) }
    var showAddProjectDoc by remember { mutableStateOf(false) }
    var showAddRequirement by remember { mutableStateOf(false) }
    var revisionTarget by remember { mutableStateOf<DeliverableDoc?>(null) }
    var showNewInvoice by remember { mutableStateOf(false) }
    var paymentTarget by remember { mutableStateOf<InvoiceDoc?>(null) }

    val openHttps: (String) -> Unit = { rawUrl ->
        if (rawUrl.startsWith("https://")) {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(rawUrl)))
            }
        }
    }

    val tabs = remember(viewModel.canViewBilling) {
        buildList {
            add(R.string.portal_tab_profile)
            add(R.string.portal_tab_projects)
            if (viewModel.canViewBilling) add(R.string.portal_tab_billing)
        }
    }
    if (selectedTab >= tabs.size) selectedTab = 0

    Column(modifier = Modifier.fillMaxSize()) {
        PrimaryTabRow(selectedTabIndex = selectedTab) {
            tabs.forEachIndexed { idx, labelRes ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(stringResource(labelRes), maxLines = 1) },
                    modifier = Modifier.testTag("portal_tab_$idx")
                )
            }
        }

        banner?.let { msg ->
            Surface(
                color = if (msg.isError) MaterialTheme.colorScheme.errorContainer
                else MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                shape = MaterialTheme.shapes.medium
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = msg.message,
                        color = if (msg.isError) MaterialTheme.colorScheme.onErrorContainer
                        else MaterialTheme.colorScheme.onPrimaryContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = viewModel::clearBanner) {
                        Text(stringResource(R.string.crm_close))
                    }
                }
            }
        }

        if (clients.size > 1) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(clients, key = { it.id }) { c ->
                    FilterChip(
                        selected = activeClient?.id == c.id,
                        onClick = { viewModel.selectClient(c.id) },
                        label = { Text(c.name.ifBlank { c.company }, maxLines = 1) }
                    )
                }
            }
        }

        when (selectedTab) {
            0 -> PortalProfileTab(
                client = activeClient,
                documents = clientDocs,
                canEditContact = activeClient != null && (viewModel.isClient || viewModel.isStaff),
                onEditContact = { showEditContact = true },
                onAddDocument = { showAddClientDoc = true },
                onOpenUrl = openHttps
            )
            1 -> PortalProjectsTab(
                projects = projects,
                activeProject = activeProject,
                milestones = milestones,
                requirements = requirements,
                attachments = projectAttachments,
                deliverables = deliverables,
                approvals = approvals,
                onSelectProject = viewModel::selectProject,
                onAddRequirement = { showAddRequirement = true },
                onAddAttachment = { showAddProjectDoc = true },
                onApproveDeliverable = { del ->
                    activeProject?.let { prj ->
                        viewModel.reviewDeliverable(prj.id, del, "approved", "Approved via portal")
                    }
                },
                onRequestRevision = { del -> revisionTarget = del },
                onOpenUrl = openHttps
            )
            2 -> PortalBillingTab(
                invoices = invoices,
                payments = payments,
                canManageBilling = viewModel.canManageBilling,
                onNewInvoice = { showNewInvoice = true },
                onRecordPayment = { inv -> paymentTarget = inv },
                onOpenUrl = openHttps
            )
        }
    }

    if (showEditContact && activeClient != null) {
        val c = activeClient!!
        EditContactDialog(
            client = c,
            onDismiss = { showEditContact = false },
            onSave = { phone, addr, st, gst ->
                viewModel.updateOwnClientContact(c.id, phone, addr, st, gst) {
                    showEditContact = false
                }
            }
        )
    }
    if (showAddClientDoc && activeClient != null) {
        AddHttpsFileDialog(
            title = stringResource(R.string.portal_upload_add),
            onDismiss = { showAddClientDoc = false },
            onSave = { docTitle, cat, url ->
                viewModel.addClientDocument(activeClient!!.id, docTitle, cat, url) {
                    showAddClientDoc = false
                }
            }
        )
    }
    if (showAddProjectDoc && activeProject != null) {
        AddHttpsFileDialog(
            title = stringResource(R.string.portal_upload_add),
            onDismiss = { showAddProjectDoc = false },
            onSave = { docTitle, cat, url ->
                viewModel.uploadProjectAttachment(activeProject!!.id, docTitle, cat, url) {
                    showAddProjectDoc = false
                }
            }
        )
    }
    if (showAddRequirement && activeProject != null) {
        AddRequirementDialog(
            onDismiss = { showAddRequirement = false },
            onSave = { reqTitle, details, priority, url ->
                viewModel.submitRequirement(activeProject!!.id, reqTitle, details, priority, url) {
                    showAddRequirement = false
                }
            }
        )
    }
    revisionTarget?.let { target ->
        RevisionDialog(
            deliverableTitle = target.title,
            onDismiss = { revisionTarget = null },
            onConfirm = { comment ->
                activeProject?.let { prj ->
                    viewModel.reviewDeliverable(prj.id, target, "changes_requested", comment) {
                        revisionTarget = null
                    }
                }
            }
        )
    }
    if (showNewInvoice && activeClient != null) {
        CreateInvoiceDialog(
            client = activeClient!!,
            onDismiss = { showNewInvoice = false },
            onCreate = { status, subtotal, tax, issueDate, dueDate, notes, pdfUrl ->
                viewModel.createInvoice(
                    client = activeClient!!,
                    project = activeProject,
                    status = status,
                    currency = "INR",
                    subtotalRaw = subtotal,
                    taxRaw = tax,
                    issueDate = issueDate,
                    dueDate = dueDate,
                    notes = notes,
                    pdfUrl = pdfUrl
                ) { showNewInvoice = false }
            }
        )
    }
    paymentTarget?.let { inv ->
        RecordPaymentDialog(
            invoice = inv,
            onDismiss = { paymentTarget = null },
            onSave = { amount, method, ref, receiptUrl ->
                viewModel.recordPayment(inv, amount, method, ref, receiptUrl) {
                    paymentTarget = null
                }
            }
        )
    }
}

@Composable
private fun PortalProfileTab(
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
                    if (client.email.isNotBlank()) Text("Email: ${client.email}", style = MaterialTheme.typography.bodySmall)
                    if (client.phone.isNotBlank()) Text("Phone: ${client.phone}", style = MaterialTheme.typography.bodySmall)
                    if (client.address.isNotBlank()) Text("Address: ${client.address}", style = MaterialTheme.typography.bodySmall)
                    if (client.state.isNotBlank()) Text("State: ${client.state}", style = MaterialTheme.typography.bodySmall)
                    if (client.gstin.isNotBlank()) Text("GSTIN: ${client.gstin}", style = MaterialTheme.typography.bodySmall)
                    if (client.accountManagerName.isNotBlank()) {
                        Text("Account Manager: ${client.accountManagerName}", style = MaterialTheme.typography.bodySmall)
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
private fun PortalProjectsTab(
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
                        Text("Deadline: ${activeProject.deadline}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
        // Milestones
        item {
            Text(stringResource(R.string.portal_milestones_title), style = MaterialTheme.typography.titleMedium)
        }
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
                            if (m.dueDate.isNotBlank()) Text("Due: ${m.dueDate}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("${m.progressPercent}%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
        // Requirements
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
        // Deliverables & Approvals
        item {
            Text(stringResource(R.string.portal_deliverables_title), style = MaterialTheme.typography.titleMedium)
        }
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
        // Project Uploads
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
private fun PortalBillingTab(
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
                        Text("Due: ${inv.dueDate} · Issued: ${inv.issueDate}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                                    Text("PDF")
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
private fun FileMetaCard(doc: ClientDocumentMetaDoc, onOpenUrl: (String) -> Unit) {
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

@Composable
private fun EditContactDialog(client: ClientDoc, onDismiss: () -> Unit, onSave: (String, String, String, String) -> Unit) {
    var phone by remember { mutableStateOf(client.phone) }
    var address by remember { mutableStateOf(client.address) }
    var state by remember { mutableStateOf(client.state) }
    var gstin by remember { mutableStateOf(client.gstin) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.portal_profile_edit)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(phone, { phone = it }, label = { Text(stringResource(R.string.crm_field_phone)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(address, { address = it }, label = { Text(stringResource(R.string.crm_field_address)) }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(state, { state = it }, label = { Text(stringResource(R.string.crm_field_state)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(gstin, { gstin = it }, label = { Text(stringResource(R.string.crm_field_gstin)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { Button(onClick = { onSave(phone, address, state, gstin) }) { Text(stringResource(R.string.portal_profile_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.crm_cancel)) } }
    )
}

@Composable
private fun AddHttpsFileDialog(title: String, onDismiss: () -> Unit, onSave: (String, String, String) -> Unit) {
    var docTitle by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Upload") }
    var url by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(docTitle, { docTitle = it }, label = { Text(stringResource(R.string.crm_docs_title_label)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(category, { category = it }, label = { Text(stringResource(R.string.crm_docs_category_label)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(url, { url = it }, label = { Text(stringResource(R.string.crm_docs_url_label)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { Button(onClick = { onSave(docTitle, category, url) }) { Text(stringResource(R.string.crm_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.crm_cancel)) } }
    )
}

@Composable
private fun AddRequirementDialog(onDismiss: () -> Unit, onSave: (String, String, String, String) -> Unit) {
    var reqTitle by remember { mutableStateOf("") }
    var details by remember { mutableStateOf("") }
    var priority by remember { mutableStateOf("medium") }
    var url by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.portal_requirement_add)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(reqTitle, { reqTitle = it }, label = { Text(stringResource(R.string.portal_requirement_title_label)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(details, { details = it }, label = { Text(stringResource(R.string.portal_requirement_details_label)) }, modifier = Modifier.fillMaxWidth())
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf("low", "medium", "high", "urgent")) { p ->
                        FilterChip(selected = priority == p, onClick = { priority = p }, label = { Text(p.uppercase()) })
                    }
                }
                OutlinedTextField(url, { url = it }, label = { Text(stringResource(R.string.msg_attach_url_label)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { Button(onClick = { onSave(reqTitle, details, priority, url) }) { Text(stringResource(R.string.crm_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.crm_cancel)) } }
    )
}

@Composable
private fun RevisionDialog(deliverableTitle: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var comment by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${stringResource(R.string.portal_request_revision)}: $deliverableTitle") },
        text = {
            OutlinedTextField(comment, { comment = it }, label = { Text(stringResource(R.string.portal_revision_comment_label)) }, modifier = Modifier.fillMaxWidth())
        },
        confirmButton = { Button(onClick = { onConfirm(comment) }) { Text(stringResource(R.string.crm_confirm)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.crm_cancel)) } }
    )
}

@Composable
private fun CreateInvoiceDialog(
    client: ClientDoc,
    onDismiss: () -> Unit,
    onCreate: (String, String, String, String, String, String, String) -> Unit
) {
    var status by remember { mutableStateOf("sent") }
    var subtotal by remember { mutableStateOf("") }
    var tax by remember { mutableStateOf("0") }
    var issueDate by remember { mutableStateOf(todayIsoDateIst()) }
    var dueDate by remember { mutableStateOf(todayIsoDateIst()) }
    var notes by remember { mutableStateOf("") }
    var pdfUrl by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${stringResource(R.string.portal_invoice_new)} · ${client.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf("sent", "draft")) { st ->
                        FilterChip(selected = status == st, onClick = { status = st }, label = { Text(st.uppercase()) })
                    }
                }
                OutlinedTextField(subtotal, { subtotal = it }, label = { Text(stringResource(R.string.portal_invoice_subtotal)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(tax, { tax = it }, label = { Text(stringResource(R.string.portal_invoice_tax)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(issueDate, { issueDate = it }, label = { Text(stringResource(R.string.portal_invoice_issue_date)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(dueDate, { dueDate = it }, label = { Text(stringResource(R.string.portal_invoice_due_date)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(pdfUrl, { pdfUrl = it }, label = { Text(stringResource(R.string.portal_invoice_pdf_url)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(notes, { notes = it }, label = { Text(stringResource(R.string.crm_field_notes)) }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { Button(onClick = { onCreate(status, subtotal, tax, issueDate, dueDate, notes, pdfUrl) }) { Text(stringResource(R.string.crm_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.crm_cancel)) } }
    )
}

@Composable
private fun RecordPaymentDialog(
    invoice: InvoiceDoc,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String) -> Unit
) {
    val balanceRupees = ((invoice.totalPaise - invoice.paidPaise).coerceAtLeast(0L) / 100L).toString()
    var amount by remember { mutableStateOf(balanceRupees) }
    var method by remember { mutableStateOf("bank_transfer") }
    var reference by remember { mutableStateOf("") }
    var receiptUrl by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${stringResource(R.string.portal_record_payment)} · ${invoice.invoiceNumber}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(amount, { amount = it }, label = { Text(stringResource(R.string.portal_payment_amount)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf("bank_transfer", "upi", "card", "cash")) { m ->
                        FilterChip(selected = method == m, onClick = { method = m }, label = { Text(m.replace('_', ' ')) })
                    }
                }
                OutlinedTextField(reference, { reference = it }, label = { Text(stringResource(R.string.portal_payment_reference)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(receiptUrl, { receiptUrl = it }, label = { Text(stringResource(R.string.portal_payment_receipt_url)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { Button(onClick = { onSave(amount, method, reference, receiptUrl) }) { Text(stringResource(R.string.crm_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.crm_cancel)) } }
    )
}
