package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.firestore.CrmActivityDoc
import com.example.data.firestore.LeadDoc
import com.example.data.firestore.LeadStage
import com.example.data.firestore.UserProfileDoc
import com.example.data.firestore.formatInrFromPaise
import com.example.data.firestore.parseRupeesToPaise
import com.example.ui.state.CrmListState
import com.example.ui.state.CrmUiState
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

@Composable
fun leadStageLabel(stage: LeadStage): String = when (stage) {
    LeadStage.NEW -> stringResource(R.string.crm_stage_new)
    LeadStage.CONTACTED -> stringResource(R.string.crm_stage_contacted)
    LeadStage.QUALIFIED -> stringResource(R.string.crm_stage_qualified)
    LeadStage.PROPOSAL_SENT -> stringResource(R.string.crm_stage_proposal_sent)
    LeadStage.NEGOTIATION -> stringResource(R.string.crm_stage_negotiation)
    LeadStage.WON -> stringResource(R.string.crm_stage_won)
    LeadStage.LOST -> stringResource(R.string.crm_stage_lost)
}

@Composable
fun LeadsTabContent(
    uiState: CrmUiState,
    leadsState: CrmListState<LeadDoc>,
    activities: List<CrmActivityDoc>,
    teamMembers: List<UserProfileDoc>,
    canCreateOrEdit: Boolean,
    canArchiveOrConvert: Boolean,
    isEmployeeScoped: Boolean,
    onSearchChange: (String) -> Unit,
    onStageFilterChange: (LeadStage?) -> Unit,
    onShowArchivedChange: (Boolean) -> Unit,
    onWatchLead: (String?) -> Unit,
    onSaveLead: (LeadDoc, () -> Unit) -> Unit,
    onMoveStage: (LeadDoc, LeadStage, String) -> Unit,
    onToggleArchive: (LeadDoc) -> Unit,
    onAddNote: (String, String, () -> Unit) -> Unit,
    onConvertWonLead: (LeadDoc) -> Unit
) {
    var editingLead by remember { mutableStateOf<LeadDoc?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var selectedLeadId by remember { mutableStateOf<String?>(null) }
    var lostReasonTarget by remember { mutableStateOf<LeadDoc?>(null) }

    val allLeads = (leadsState as? CrmListState.Ready)?.items.orEmpty()
    val selectedLead = remember(allLeads, selectedLeadId) {
        allLeads.firstOrNull { it.id == selectedLeadId }
    }

    LaunchedEffect(selectedLeadId) {
        onWatchLead(selectedLeadId)
    }

    val filteredLeads = remember(allLeads, uiState.leadSearch, uiState.selectedStageFilter, uiState.showArchivedLeads) {
        val q = uiState.leadSearch.trim().lowercase()
        allLeads.filter { lead ->
            val archiveMatch = if (uiState.showArchivedLeads) lead.isArchived else !lead.isArchived
            val stageMatch = uiState.selectedStageFilter == null ||
                LeadStage.fromWire(lead.stage) == uiState.selectedStageFilter
            val searchMatch = q.isEmpty() ||
                lead.name.lowercase().contains(q) ||
                lead.company.lowercase().contains(q) ||
                lead.email.lowercase().contains(q) ||
                lead.phone.lowercase().contains(q) ||
                lead.service.lowercase().contains(q)
            archiveMatch && stageMatch && searchMatch
        }
    }

    val totalPipelinePaise = remember(filteredLeads) {
        filteredLeads.filter { LeadStage.fromWire(it.stage) != LeadStage.LOST }
            .sumOf { it.estimatedValuePaise }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (isEmployeeScoped) {
                item {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.Person, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text(
                                text = stringResource(R.string.crm_employee_scope_leads),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = uiState.leadSearch,
                    onValueChange = onSearchChange,
                    placeholder = { Text(stringResource(R.string.crm_search_leads)) },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    trailingIcon = {
                        if (uiState.leadSearch.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.crm_close))
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("lead_search_input")
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = uiState.selectedStageFilter == null && !uiState.showArchivedLeads,
                        onClick = {
                            onStageFilterChange(null)
                            onShowArchivedChange(false)
                        },
                        label = { Text(stringResource(R.string.crm_filter_all)) },
                        modifier = Modifier.testTag("lead_filter_all")
                    )
                    LeadStage.pipelineOrder.forEach { stage ->
                        FilterChip(
                            selected = uiState.selectedStageFilter == stage,
                            onClick = {
                                onShowArchivedChange(false)
                                onStageFilterChange(if (uiState.selectedStageFilter == stage) null else stage)
                            },
                            label = { Text(leadStageLabel(stage)) },
                            modifier = Modifier.testTag("lead_filter_${stage.wire}")
                        )
                    }
                    FilterChip(
                        selected = uiState.showArchivedLeads,
                        onClick = {
                            onStageFilterChange(null)
                            onShowArchivedChange(!uiState.showArchivedLeads)
                        },
                        label = { Text(stringResource(R.string.crm_filter_archived)) },
                        modifier = Modifier.testTag("lead_filter_archived")
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.crm_pipeline_count, filteredLeads.size),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(R.string.crm_pipeline_value, formatInrFromPaise(totalPipelinePaise)),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            when (leadsState) {
                is CrmListState.Loading -> {
                    item {
                        Box(modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                }
                is CrmListState.Error -> {
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                            Text(
                                text = leadsState.message,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }
                is CrmListState.Ready -> {
                    if (filteredLeads.isEmpty()) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.crm_leads_empty_title),
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = stringResource(R.string.crm_leads_empty_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        items(filteredLeads, key = { it.id }) { lead ->
                            LeadSummaryCard(
                                lead = lead,
                                onClick = { selectedLeadId = lead.id }
                            )
                        }
                    }
                }
            }
        }

        if (canCreateOrEdit) {
            FloatingActionButton(
                onClick = {
                    editingLead = null
                    showEditor = true
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .testTag("add_lead_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.crm_new_lead))
            }
        }
    }

    if (showEditor) {
        LeadEditorDialog(
            initial = editingLead,
            teamMembers = teamMembers,
            canAssign = canArchiveOrConvert,
            isBusy = uiState.isBusy,
            onDismiss = { showEditor = false },
            onSave = { updated ->
                onSaveLead(updated) { showEditor = false }
            }
        )
    }

    if (selectedLead != null) {
        LeadDetailDialog(
            lead = selectedLead,
            activities = activities,
            canEdit = canCreateOrEdit,
            canArchiveOrConvert = canArchiveOrConvert,
            isBusy = uiState.isBusy,
            onDismiss = { selectedLeadId = null },
            onEdit = {
                editingLead = selectedLead
                showEditor = true
            },
            onStageSelected = { target ->
                if (target == LeadStage.LOST) {
                    lostReasonTarget = selectedLead
                } else {
                    onMoveStage(selectedLead, target, "")
                }
            },
            onConvert = { onConvertWonLead(selectedLead) },
            onToggleArchive = { onToggleArchive(selectedLead) },
            onAddNote = { note, clear -> onAddNote(selectedLead.id, note, clear) }
        )
    }

    lostReasonTarget?.let { target ->
        LostReasonDialog(
            leadName = target.name,
            initialReason = target.lostReason,
            onDismiss = { lostReasonTarget = null },
            onConfirm = { reason ->
                lostReasonTarget = null
                onMoveStage(target, LeadStage.LOST, reason)
            }
        )
    }
}

@Composable
private fun LeadSummaryCard(lead: LeadDoc, onClick: () -> Unit) {
    val stage = LeadStage.fromWire(lead.stage)
    val badgeBg = when (stage) {
        LeadStage.WON -> MaterialTheme.colorScheme.primaryContainer
        LeadStage.LOST -> MaterialTheme.colorScheme.errorContainer
        LeadStage.PROPOSAL_SENT, LeadStage.NEGOTIATION -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.secondaryContainer
    }
    val badgeFg = when (stage) {
        LeadStage.WON -> MaterialTheme.colorScheme.onPrimaryContainer
        LeadStage.LOST -> MaterialTheme.colorScheme.onErrorContainer
        LeadStage.PROPOSAL_SENT, LeadStage.NEGOTIATION -> MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.onSecondaryContainer
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("lead_card_${lead.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = lead.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Surface(shape = RoundedCornerShape(999.dp), color = badgeBg) {
                    Text(
                        text = leadStageLabel(stage),
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeFg,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            if (lead.company.isNotBlank() || lead.service.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Outlined.Business, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = listOf(lead.company, lead.service).filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formatInrFromPaise(lead.estimatedValuePaise),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (lead.convertedClientId.isNotBlank()) {
                        Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                                Text(stringResource(R.string.crm_converted_badge), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                        }
                    }
                    if (lead.followUpDate.isNotBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Outlined.CalendarToday, contentDescription = null, modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(lead.followUpDate, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            if (stage == LeadStage.LOST && lead.lostReason.isNotBlank()) {
                Text(
                    text = lead.lostReason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun LeadDetailDialog(
    lead: LeadDoc,
    activities: List<CrmActivityDoc>,
    canEdit: Boolean,
    canArchiveOrConvert: Boolean,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onStageSelected: (LeadStage) -> Unit,
    onConvert: () -> Unit,
    onToggleArchive: () -> Unit,
    onAddNote: (String, () -> Unit) -> Unit
) {
    val stage = LeadStage.fromWire(lead.stage)
    var noteInput by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 640.dp)
                .heightIn(max = 760.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(lead.name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (lead.company.isNotBlank()) {
                            Text(lead.company, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("lead_detail_close")) {
                        Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.crm_close))
                    }
                }

                Spacer(Modifier.height(8.dp))
                Column(
                    modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Key metadata
                    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)) {
                        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(formatInrFromPaise(lead.estimatedValuePaise), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                            if (lead.service.isNotBlank()) Text("${stringResource(R.string.crm_field_service)}: ${lead.service}", style = MaterialTheme.typography.bodySmall)
                            if (lead.source.isNotBlank()) Text("${stringResource(R.string.crm_field_source)}: ${lead.source}", style = MaterialTheme.typography.bodySmall)
                            if (lead.phone.isNotBlank()) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Outlined.Phone, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Text(lead.phone, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            if (lead.email.isNotBlank()) Text(lead.email, style = MaterialTheme.typography.bodySmall)
                            Text("${stringResource(R.string.crm_field_assignee)}: ${lead.assigneeName.ifBlank { stringResource(R.string.crm_unassigned) }}", style = MaterialTheme.typography.bodySmall)
                            if (lead.followUpDate.isNotBlank()) Text("${stringResource(R.string.crm_field_followup)}: ${lead.followUpDate}", style = MaterialTheme.typography.bodySmall)
                            if (lead.notes.isNotBlank()) Text(lead.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    // Pipeline stage switcher
                    if (canEdit && !lead.isArchived) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            LeadStage.pipelineOrder.forEach { option ->
                                FilterChip(
                                    selected = stage == option,
                                    enabled = !isBusy && stage != option,
                                    onClick = { onStageSelected(option) },
                                    label = { Text(leadStageLabel(option)) },
                                    modifier = Modifier.testTag("lead_stage_btn_${option.wire}")
                                )
                            }
                        }
                    }

                    // Transactional conversion card when Won
                    if (stage == LeadStage.WON && canArchiveOrConvert) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (lead.convertedClientId.isNotBlank()) {
                                    Text(
                                        text = stringResource(R.string.crm_already_converted_hint, lead.convertedClientId),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                Button(
                                    onClick = onConvert,
                                    enabled = !isBusy,
                                    modifier = Modifier.fillMaxWidth().testTag("convert_won_lead_button")
                                ) {
                                    Icon(Icons.Outlined.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.crm_convert_to_client))
                                }
                            }
                        }
                    }

                    // Actions
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (canEdit) {
                            OutlinedButton(onClick = onEdit, modifier = Modifier.testTag("edit_lead_button")) {
                                Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.crm_edit))
                            }
                        }
                        if (canArchiveOrConvert) {
                            OutlinedButton(onClick = onToggleArchive, enabled = !isBusy, modifier = Modifier.testTag("archive_lead_button")) {
                                Icon(
                                    if (lead.isArchived) Icons.Outlined.Unarchive else Icons.Outlined.Archive,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(if (lead.isArchived) R.string.crm_restore else R.string.crm_archive))
                            }
                        }
                    }
                    Text(
                        text = stringResource(R.string.crm_soft_archive_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    HorizontalDivider()

                    // Activity timeline
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Outlined.History, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(stringResource(R.string.crm_activity_title), style = MaterialTheme.typography.titleSmall)
                    }
                    if (canEdit) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = noteInput,
                                onValueChange = { noteInput = it },
                                placeholder = { Text(stringResource(R.string.crm_activity_placeholder)) },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("lead_note_input")
                            )
                            Button(
                                enabled = noteInput.isNotBlank() && !isBusy,
                                onClick = { onAddNote(noteInput) { noteInput = "" } },
                                modifier = Modifier.testTag("lead_note_submit")
                            ) {
                                Text(stringResource(R.string.crm_activity_add))
                            }
                        }
                    }
                    if (activities.isEmpty()) {
                        Text(stringResource(R.string.crm_activity_empty), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        activities.forEach { act ->
                            CrmActivityRow(act)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LeadEditorDialog(
    initial: LeadDoc?,
    teamMembers: List<UserProfileDoc>,
    canAssign: Boolean,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (LeadDoc) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var company by remember { mutableStateOf(initial?.company.orEmpty()) }
    var phone by remember { mutableStateOf(initial?.phone.orEmpty()) }
    var email by remember { mutableStateOf(initial?.email.orEmpty()) }
    var source by remember { mutableStateOf(initial?.source.orEmpty()) }
    var service by remember { mutableStateOf(initial?.service.orEmpty()) }
    var valueText by remember {
        mutableStateOf(
            if (initial == null || initial.estimatedValuePaise == 0L) ""
            else if (initial.estimatedValuePaise % 100L == 0L) (initial.estimatedValuePaise / 100L).toString()
            else "${initial.estimatedValuePaise / 100L}.${(initial.estimatedValuePaise % 100L).toString().padStart(2, '0')}"
        )
    }
    var followUpDate by remember { mutableStateOf(initial?.followUpDate.orEmpty()) }
    var notes by remember { mutableStateOf(initial?.notes.orEmpty()) }
    var assigneeUid by remember { mutableStateOf(initial?.assigneeUid.orEmpty()) }
    var assigneeName by remember { mutableStateOf(initial?.assigneeName.orEmpty()) }
    var showAssigneeMenu by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.94f).widthIn(max = 560.dp).heightIn(max = 760.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(if (initial == null) R.string.crm_new_lead else R.string.crm_edit_lead),
                    style = MaterialTheme.typography.titleLarge
                )
                Column(
                    modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(stringResource(R.string.crm_field_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("lead_name_input"))
                    OutlinedTextField(value = company, onValueChange = { company = it }, label = { Text(stringResource(R.string.crm_field_company)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text(stringResource(R.string.crm_field_phone)) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text(stringResource(R.string.crm_field_email)) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = source, onValueChange = { source = it }, label = { Text(stringResource(R.string.crm_field_source)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = service, onValueChange = { service = it }, label = { Text(stringResource(R.string.crm_field_service)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = valueText, onValueChange = { valueText = it }, label = { Text(stringResource(R.string.crm_field_value_inr)) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = followUpDate, onValueChange = { followUpDate = it }, label = { Text(stringResource(R.string.crm_field_followup)) }, singleLine = true, modifier = Modifier.fillMaxWidth())

                    if (canAssign && teamMembers.isNotEmpty()) {
                        Box {
                            OutlinedButton(
                                onClick = { showAssigneeMenu = true },
                                modifier = Modifier.fillMaxWidth().testTag("lead_assignee_picker")
                            ) {
                                Text("${stringResource(R.string.crm_field_assignee)}: ${assigneeName.ifBlank { stringResource(R.string.crm_unassigned) }}")
                            }
                            DropdownMenu(expanded = showAssigneeMenu, onDismissRequest = { showAssigneeMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.crm_unassigned)) },
                                    onClick = {
                                        assigneeUid = ""
                                        assigneeName = ""
                                        showAssigneeMenu = false
                                    }
                                )
                                teamMembers.forEach { member ->
                                    DropdownMenuItem(
                                        text = { Text("${member.displayName} (${member.role})") },
                                        onClick = {
                                            assigneeUid = member.userId
                                            assigneeName = member.displayName
                                            showAssigneeMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text(stringResource(R.string.crm_field_notes)) }, minLines = 2, maxLines = 4, modifier = Modifier.fillMaxWidth())
                    errorMsg?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }

                val invalidValueErr = stringResource(R.string.crm_field_value_error)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.crm_cancel)) }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        enabled = !isBusy && name.isNotBlank(),
                        onClick = {
                            val paise = parseRupeesToPaise(valueText)
                            if (paise == null) {
                                errorMsg = invalidValueErr
                                return@Button
                            }
                            errorMsg = null
                            onSave(
                                (initial ?: LeadDoc()).copy(
                                    name = name.trim(),
                                    company = company.trim(),
                                    phone = phone.trim(),
                                    email = email.trim(),
                                    source = source.trim(),
                                    service = service.trim(),
                                    estimatedValuePaise = paise,
                                    followUpDate = followUpDate.trim(),
                                    notes = notes.trim(),
                                    assigneeUid = assigneeUid,
                                    assigneeName = assigneeName
                                )
                            )
                        },
                        modifier = Modifier.testTag("save_lead_button")
                    ) { Text(stringResource(R.string.crm_save)) }
                }
            }
        }
    }
}

@Composable
private fun LostReasonDialog(
    leadName: String,
    initialReason: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var reason by remember { mutableStateOf(initialReason) }
    var showError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.crm_lost_reason_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(leadName, style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(
                    value = reason,
                    onValueChange = {
                        reason = it
                        if (it.isNotBlank()) showError = false
                    },
                    label = { Text(stringResource(R.string.crm_lost_reason_label)) },
                    isError = showError,
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("lost_reason_input")
                )
                if (showError) {
                    Text(
                        stringResource(R.string.crm_lost_reason_error),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (reason.isBlank()) showError = true else onConfirm(reason.trim())
                },
                modifier = Modifier.testTag("lost_reason_confirm")
            ) { Text(stringResource(R.string.crm_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.crm_cancel)) }
        }
    )
}

@Composable
fun CrmActivityRow(activity: CrmActivityDoc) {
    val formattedTime = remember(activity.createdAt) {
        val date = activity.createdAt?.toDate() ?: return@remember "—"
        SimpleDateFormat("dd MMM, HH:mm 'IST'", Locale.ENGLISH).apply {
            timeZone = TimeZone.getTimeZone("Asia/Kolkata")
        }.format(date)
    }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(activity.actorEmail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(formattedTime, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(activity.note, style = MaterialTheme.typography.bodySmall)
        }
    }
}
