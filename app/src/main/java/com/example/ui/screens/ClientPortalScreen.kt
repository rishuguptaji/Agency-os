package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.firestore.DeliverableDoc
import com.example.data.firestore.InvoiceDoc
import com.example.data.firestore.MilestoneDoc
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
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    var selectedTab by remember(viewModel.isClient) { mutableIntStateOf(if (viewModel.isClient) 1 else 0) }
    var showEditContact by remember { mutableStateOf(false) }
    var showAddClientDoc by remember { mutableStateOf(false) }
    var showAddProjectDoc by remember { mutableStateOf(false) }
    var showAddRequirement by remember { mutableStateOf(false) }
    var previewTarget by remember { mutableStateOf<DeliverableDoc?>(null) }
    var revisionTarget by remember { mutableStateOf<DeliverableDoc?>(null) }
    var approveMilestoneTarget by remember { mutableStateOf<MilestoneDoc?>(null) }
    var showNewInvoice by remember { mutableStateOf(false) }
    var paymentTarget by remember { mutableStateOf<InvoiceDoc?>(null) }

    val pendingReviewCount = remember(deliverables) {
        deliverables.count { it.status == "submitted" }
    }
    val openMilestoneCount = remember(milestones) {
        milestones.count { it.status != "completed" }
    }
    val totalPendingSignOffs = pendingReviewCount + openMilestoneCount

    val defaultApprovedComment = stringResource(R.string.portal_approved_comment_default)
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
            add(R.string.portal_tab_deliverables)
            add(R.string.portal_tab_projects)
            if (viewModel.canViewBilling) add(R.string.portal_tab_billing)
        }
    }
    if (selectedTab >= tabs.size) selectedTab = 0

    Column(modifier = Modifier.fillMaxSize()) {
        PrimaryScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 12.dp) {
            tabs.forEachIndexed { idx, labelRes ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = {
                        if (labelRes == R.string.portal_tab_deliverables && totalPendingSignOffs > 0) {
                            BadgedBox(
                                badge = {
                                    Badge { Text(totalPendingSignOffs.toString()) }
                                }
                            ) {
                                Text(
                                    stringResource(labelRes),
                                    maxLines = 1,
                                    modifier = Modifier.padding(end = 8.dp)
                                )
                            }
                        } else {
                            Text(stringResource(labelRes), maxLines = 1)
                        }
                    },
                    modifier = Modifier.testTag("portal_tab_$idx")
                )
            }
        }

        if (viewModel.isClient && activeClient != null) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .testTag("portal_client_welcome_strip")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Verified,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${stringResource(R.string.portal_welcome_badge)} · ${activeClient!!.company.ifBlank { activeClient!!.name }}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1
                        )
                        Text(
                            text = if (totalPendingSignOffs > 0) {
                                stringResource(R.string.portal_welcome_action_fmt, pendingReviewCount, openMilestoneCount)
                            } else {
                                stringResource(R.string.portal_welcome_all_clear)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 2
                        )
                    }
                    if (selectedTab != 1 && totalPendingSignOffs > 0) {
                        TextButton(
                            onClick = { selectedTab = 1 },
                            modifier = Modifier.testTag("portal_welcome_review_btn")
                        ) {
                            Text(stringResource(R.string.portal_welcome_review_cta))
                        }
                    }
                }
            }
        }

        banner?.let { msg ->
            val resolvedText = msg.messageRes?.let { stringResource(it) } ?: msg.rawMessage.orEmpty()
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
                        text = resolvedText,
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
            1 -> PortalDeliverablesTab(
                projects = projects,
                activeProject = activeProject,
                deliverables = deliverables,
                milestones = milestones,
                approvals = approvals,
                isBusy = isBusy,
                onSelectProject = viewModel::selectProject,
                onPreviewDraft = { del -> previewTarget = del },
                onApproveDeliverable = { del ->
                    activeProject?.let { prj ->
                        viewModel.reviewDeliverable(prj.id, del, "approved", defaultApprovedComment)
                    }
                },
                onRequestRevision = { del -> revisionTarget = del },
                onApproveMilestone = { ms -> approveMilestoneTarget = ms },
                onOpenUrl = openHttps
            )
            2 -> PortalProjectsTab(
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
                        viewModel.reviewDeliverable(prj.id, del, "approved", defaultApprovedComment)
                    }
                },
                onRequestRevision = { del -> revisionTarget = del },
                onOpenUrl = openHttps
            )
            3 -> PortalBillingTab(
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
    previewTarget?.let { target ->
        DraftReviewDialog(
            deliverable = target,
            isBusy = isBusy,
            onDismiss = { previewTarget = null },
            onOpenUrl = openHttps,
            onApprove = { comment ->
                activeProject?.let { prj ->
                    viewModel.reviewDeliverable(prj.id, target, "approved", comment) {
                        previewTarget = null
                    }
                }
            },
            onRequestChanges = { comment ->
                activeProject?.let { prj ->
                    viewModel.reviewDeliverable(prj.id, target, "changes_requested", comment) {
                        previewTarget = null
                    }
                }
            }
        )
    }
    approveMilestoneTarget?.let { target ->
        ApproveMilestoneDialog(
            milestone = target,
            isBusy = isBusy,
            onDismiss = { approveMilestoneTarget = null },
            onConfirm = { comment ->
                activeProject?.let { prj ->
                    viewModel.approveMilestone(prj.id, target, comment) {
                        approveMilestoneTarget = null
                    }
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
