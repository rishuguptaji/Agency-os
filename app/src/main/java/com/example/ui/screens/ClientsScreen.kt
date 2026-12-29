package com.example.ui.screens

import android.content.Intent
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
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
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
import com.example.data.firestore.ClientDoc
import com.example.data.firestore.ClientDocumentMetaDoc
import com.example.data.firestore.CrmActivityDoc
import com.example.data.firestore.UserProfileDoc
import com.example.ui.state.CrmListState
import com.example.ui.state.CrmUiState

@Composable
fun ClientsTabContent(
    uiState: CrmUiState,
    clientsState: CrmListState<ClientDoc>,
    activities: List<CrmActivityDoc>,
    documents: List<ClientDocumentMetaDoc>,
    teamMembers: List<UserProfileDoc>,
    canManageClients: Boolean,
    canLogActivity: Boolean,
    isEmployeeScoped: Boolean,
    onSearchChange: (String) -> Unit,
    onStatusFilterChange: (String?) -> Unit,
    onCategoryFilterChange: (String?) -> Unit,
    onWatchClient: (String?) -> Unit,
    onSaveClient: (ClientDoc, () -> Unit) -> Unit,
    onToggleArchive: (ClientDoc) -> Unit,
    onAddNote: (String, String, () -> Unit) -> Unit,
    onAddDocument: (String, String, String, String, () -> Unit) -> Unit,
    onRemoveDocument: (String, String) -> Unit
) {
    var editingClient by remember { mutableStateOf<ClientDoc?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var selectedClientId by remember { mutableStateOf<String?>(null) }

    val allClients = (clientsState as? CrmListState.Ready)?.items.orEmpty()
    val selectedClient = remember(allClients, selectedClientId) {
        allClients.firstOrNull { it.id == selectedClientId }
    }
    val availableCategories = remember(allClients) {
        allClients.map { it.category.trim() }.filter { it.isNotEmpty() }.distinct().sorted()
    }

    LaunchedEffect(selectedClientId) {
        onWatchClient(selectedClientId)
    }

    val filteredClients = remember(
        allClients,
        uiState.clientSearch,
        uiState.clientStatusFilter,
        uiState.clientCategoryFilter
    ) {
        val q = uiState.clientSearch.trim().lowercase()
        allClients.filter { client ->
            val statusMatch = when (uiState.clientStatusFilter) {
                null -> !client.isArchived
                "archived" -> client.isArchived || client.status == "archived"
                else -> client.status == uiState.clientStatusFilter && !client.isArchived
            }
            val categoryMatch = uiState.clientCategoryFilter == null ||
                client.category.equals(uiState.clientCategoryFilter, ignoreCase = true)
            val searchMatch = q.isEmpty() ||
                client.clientCode.lowercase().contains(q) ||
                client.name.lowercase().contains(q) ||
                client.company.lowercase().contains(q) ||
                client.email.lowercase().contains(q) ||
                client.phone.lowercase().contains(q) ||
                client.gstin.lowercase().contains(q)
            statusMatch && categoryMatch && searchMatch
        }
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
                                text = stringResource(R.string.crm_employee_scope_clients),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = uiState.clientSearch,
                    onValueChange = onSearchChange,
                    placeholder = { Text(stringResource(R.string.crm_search_clients)) },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    trailingIcon = {
                        if (uiState.clientSearch.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.crm_close))
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("client_search_input")
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = uiState.clientStatusFilter == null,
                        onClick = { onStatusFilterChange(null) },
                        label = { Text(stringResource(R.string.crm_filter_all)) },
                        modifier = Modifier.testTag("client_filter_all")
                    )
                    FilterChip(
                        selected = uiState.clientStatusFilter == "active",
                        onClick = { onStatusFilterChange(if (uiState.clientStatusFilter == "active") null else "active") },
                        label = { Text(stringResource(R.string.crm_status_active)) },
                        modifier = Modifier.testTag("client_filter_active")
                    )
                    FilterChip(
                        selected = uiState.clientStatusFilter == "inactive",
                        onClick = { onStatusFilterChange(if (uiState.clientStatusFilter == "inactive") null else "inactive") },
                        label = { Text(stringResource(R.string.crm_status_inactive)) },
                        modifier = Modifier.testTag("client_filter_inactive")
                    )
                    FilterChip(
                        selected = uiState.clientStatusFilter == "archived",
                        onClick = { onStatusFilterChange(if (uiState.clientStatusFilter == "archived") null else "archived") },
                        label = { Text(stringResource(R.string.crm_filter_archived)) },
                        modifier = Modifier.testTag("client_filter_archived")
                    )
                    availableCategories.forEach { cat ->
                        FilterChip(
                            selected = uiState.clientCategoryFilter == cat,
                            onClick = { onCategoryFilterChange(if (uiState.clientCategoryFilter == cat) null else cat) },
                            label = { Text(cat) }
                        )
                    }
                }
            }

            item {
                Text(
                    text = stringResource(R.string.crm_clients_count, filteredClients.size),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            when (clientsState) {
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
                                text = clientsState.message,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }
                is CrmListState.Ready -> {
                    if (filteredClients.isEmpty()) {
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
                                    Text(stringResource(R.string.crm_clients_empty_title), style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        stringResource(R.string.crm_clients_empty_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        items(filteredClients, key = { it.id }) { client ->
                            ClientSummaryCard(client = client, onClick = { selectedClientId = client.id })
                        }
                    }
                }
            }
        }

        if (canManageClients) {
            FloatingActionButton(
                onClick = {
                    editingClient = null
                    showEditor = true
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .testTag("add_client_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.crm_new_client))
            }
        }
    }

    if (showEditor) {
        ClientEditorDialog(
            initial = editingClient,
            teamMembers = teamMembers,
            isBusy = uiState.isBusy,
            onDismiss = { showEditor = false },
            onSave = { updated -> onSaveClient(updated) { showEditor = false } }
        )
    }

    if (selectedClient != null) {
        ClientDetailDialog(
            client = selectedClient,
            activities = activities,
            documents = documents,
            canManageClients = canManageClients,
            canLogActivity = canLogActivity,
            isBusy = uiState.isBusy,
            onDismiss = { selectedClientId = null },
            onEdit = {
                editingClient = selectedClient
                showEditor = true
            },
            onToggleArchive = { onToggleArchive(selectedClient) },
            onAddNote = { note, clear -> onAddNote(selectedClient.id, note, clear) },
            onAddDocument = { title, cat, url, clear -> onAddDocument(selectedClient.id, title, cat, url, clear) },
            onRemoveDocument = { docId -> onRemoveDocument(selectedClient.id, docId) }
        )
    }
}

@Composable
private fun ClientSummaryCard(client: ClientDoc, onClick: () -> Unit) {
    val statusBg = when {
        client.isArchived || client.status == "archived" -> MaterialTheme.colorScheme.surfaceVariant
        client.status == "inactive" -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val statusFg = when {
        client.isArchived || client.status == "archived" -> MaterialTheme.colorScheme.onSurfaceVariant
        client.status == "inactive" -> MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.onPrimaryContainer
    }
    val statusLabel = when {
        client.isArchived || client.status == "archived" -> stringResource(R.string.crm_status_archived)
        client.status == "inactive" -> stringResource(R.string.crm_status_inactive)
        else -> stringResource(R.string.crm_status_active)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("client_card_${client.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                    Text(
                        text = client.clientCode,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Surface(shape = RoundedCornerShape(999.dp), color = statusBg) {
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = statusFg,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
            }

            Text(
                text = client.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (client.company.isNotBlank() || client.category.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Outlined.Business, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = listOf(client.company, client.category).filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = listOf(client.phone, client.email).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (client.gstin.isNotBlank()) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = client.gstin,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun ClientDetailDialog(
    client: ClientDoc,
    activities: List<CrmActivityDoc>,
    documents: List<ClientDocumentMetaDoc>,
    canManageClients: Boolean,
    canLogActivity: Boolean,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onToggleArchive: () -> Unit,
    onAddNote: (String, () -> Unit) -> Unit,
    onAddDocument: (String, String, String, () -> Unit) -> Unit,
    onRemoveDocument: (String) -> Unit
) {
    val context = LocalContext.current
    var noteInput by remember { mutableStateOf("") }
    var showAddDocDialog by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.94f).widthIn(max = 640.dp).heightIn(max = 780.dp),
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
                        Text(client.clientCode, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.primary)
                        Text(client.name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (client.company.isNotBlank()) {
                            Text(client.company, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("client_detail_close")) {
                        Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.crm_close))
                    }
                }

                Spacer(Modifier.height(8.dp))
                Column(
                    modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)) {
                        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (client.email.isNotBlank()) Text("${stringResource(R.string.crm_field_email)}: ${client.email}", style = MaterialTheme.typography.bodySmall)
                            if (client.phone.isNotBlank()) Text("${stringResource(R.string.crm_field_phone)}: ${client.phone}", style = MaterialTheme.typography.bodySmall)
                            if (client.address.isNotBlank()) Text("${stringResource(R.string.crm_field_address)}: ${client.address}", style = MaterialTheme.typography.bodySmall)
                            if (client.state.isNotBlank()) Text("${stringResource(R.string.crm_field_state)}: ${client.state}", style = MaterialTheme.typography.bodySmall)
                            if (client.gstin.isNotBlank()) Text("${stringResource(R.string.crm_field_gstin)}: ${client.gstin}", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                            if (client.category.isNotBlank()) Text("${stringResource(R.string.crm_field_category)}: ${client.category}", style = MaterialTheme.typography.bodySmall)
                            Text("${stringResource(R.string.crm_field_account_manager)}: ${client.accountManagerName.ifBlank { stringResource(R.string.crm_unassigned) }}", style = MaterialTheme.typography.bodySmall)
                            if (client.notes.isNotBlank()) Text(client.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    if (canManageClients) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onEdit, modifier = Modifier.testTag("edit_client_button")) {
                                Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.crm_edit))
                            }
                            OutlinedButton(onClick = onToggleArchive, enabled = !isBusy, modifier = Modifier.testTag("archive_client_button")) {
                                Icon(
                                    if (client.isArchived) Icons.Outlined.Unarchive else Icons.Outlined.Archive,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(if (client.isArchived) R.string.crm_restore else R.string.crm_archive))
                            }
                        }
                        Text(stringResource(R.string.crm_soft_archive_note), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }

                    HorizontalDivider()

                    // Documents section
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Outlined.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text(stringResource(R.string.crm_docs_title), style = MaterialTheme.typography.titleSmall)
                        }
                        if (canManageClients) {
                            TextButton(onClick = { showAddDocDialog = true }, modifier = Modifier.testTag("add_client_doc_button")) {
                                Text(stringResource(R.string.crm_docs_add))
                            }
                        }
                    }
                    Text(
                        stringResource(R.string.crm_docs_gcs_notice),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (documents.isEmpty()) {
                        Text(stringResource(R.string.crm_docs_empty), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        documents.forEach { doc ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(doc.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(doc.category, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    IconButton(
                                        onClick = {
                                            if (doc.url.startsWith("https://", ignoreCase = true)) {
                                                runCatching {
                                                    context.startActivity(Intent(Intent.ACTION_VIEW, doc.url.toUri()))
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(Icons.Outlined.OpenInNew, contentDescription = stringResource(R.string.crm_docs_open))
                                    }
                                    if (canManageClients) {
                                        IconButton(onClick = { onRemoveDocument(doc.id) }) {
                                            Icon(Icons.Outlined.DeleteOutline, contentDescription = stringResource(R.string.crm_docs_remove))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider()

                    // Activity timeline
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Outlined.History, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(stringResource(R.string.crm_activity_title), style = MaterialTheme.typography.titleSmall)
                    }
                    if (canLogActivity) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = noteInput,
                                onValueChange = { noteInput = it },
                                placeholder = { Text(stringResource(R.string.crm_activity_placeholder)) },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("client_note_input")
                            )
                            Button(
                                enabled = noteInput.isNotBlank() && !isBusy,
                                onClick = { onAddNote(noteInput) { noteInput = "" } },
                                modifier = Modifier.testTag("client_note_submit")
                            ) {
                                Text(stringResource(R.string.crm_activity_add))
                            }
                        }
                    }
                    if (activities.isEmpty()) {
                        Text(stringResource(R.string.crm_activity_empty), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        activities.forEach { act -> CrmActivityRow(act) }
                    }
                }
            }
        }
    }

    if (showAddDocDialog) {
        AddClientDocDialog(
            onDismiss = { showAddDocDialog = false },
            onSave = { title, cat, url ->
                onAddDocument(title, cat, url) { showAddDocDialog = false }
            }
        )
    }
}

@Composable
private fun ClientEditorDialog(
    initial: ClientDoc?,
    teamMembers: List<UserProfileDoc>,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (ClientDoc) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var company by remember { mutableStateOf(initial?.company.orEmpty()) }
    var email by remember { mutableStateOf(initial?.email.orEmpty()) }
    var phone by remember { mutableStateOf(initial?.phone.orEmpty()) }
    var address by remember { mutableStateOf(initial?.address.orEmpty()) }
    var state by remember { mutableStateOf(initial?.state.orEmpty()) }
    var gstin by remember { mutableStateOf(initial?.gstin.orEmpty()) }
    var category by remember { mutableStateOf(initial?.category.orEmpty()) }
    var status by remember { mutableStateOf(initial?.status ?: "active") }
    var notes by remember { mutableStateOf(initial?.notes.orEmpty()) }
    var managerUid by remember { mutableStateOf(initial?.accountManagerUid.orEmpty()) }
    var managerName by remember { mutableStateOf(initial?.accountManagerName.orEmpty()) }
    var showManagerMenu by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.94f).widthIn(max = 560.dp).heightIn(max = 780.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    stringResource(if (initial == null) R.string.crm_new_client else R.string.crm_edit_client),
                    style = MaterialTheme.typography.titleLarge
                )
                Column(
                    modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(stringResource(R.string.crm_field_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("client_name_input"))
                    OutlinedTextField(value = company, onValueChange = { company = it }, label = { Text(stringResource(R.string.crm_field_company)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text(stringResource(R.string.crm_field_email)) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text(stringResource(R.string.crm_field_phone)) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text(stringResource(R.string.crm_field_address)) }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = state, onValueChange = { state = it }, label = { Text(stringResource(R.string.crm_field_state)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = gstin, onValueChange = { gstin = it.uppercase() }, label = { Text(stringResource(R.string.crm_field_gstin)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text(stringResource(R.string.crm_field_category)) }, singleLine = true, modifier = Modifier.fillMaxWidth())

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("active" to R.string.crm_status_active, "inactive" to R.string.crm_status_inactive).forEach { (key, labelRes) ->
                            FilterChip(
                                selected = status == key,
                                onClick = { status = key },
                                label = { Text(stringResource(labelRes)) }
                            )
                        }
                    }

                    if (teamMembers.isNotEmpty()) {
                        Box {
                            OutlinedButton(onClick = { showManagerMenu = true }, modifier = Modifier.fillMaxWidth()) {
                                Text("${stringResource(R.string.crm_field_account_manager)}: ${managerName.ifBlank { stringResource(R.string.crm_unassigned) }}")
                            }
                            DropdownMenu(expanded = showManagerMenu, onDismissRequest = { showManagerMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.crm_unassigned)) },
                                    onClick = {
                                        managerUid = ""
                                        managerName = ""
                                        showManagerMenu = false
                                    }
                                )
                                teamMembers.forEach { member ->
                                    DropdownMenuItem(
                                        text = { Text("${member.displayName} (${member.role})") },
                                        onClick = {
                                            managerUid = member.userId
                                            managerName = member.displayName
                                            showManagerMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text(stringResource(R.string.crm_field_notes)) }, minLines = 2, maxLines = 4, modifier = Modifier.fillMaxWidth())
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.crm_cancel)) }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        enabled = !isBusy && name.isNotBlank(),
                        onClick = {
                            onSave(
                                (initial ?: ClientDoc()).copy(
                                    name = name.trim(),
                                    company = company.trim(),
                                    email = email.trim(),
                                    phone = phone.trim(),
                                    address = address.trim(),
                                    state = state.trim(),
                                    gstin = gstin.trim().uppercase(),
                                    category = category.trim(),
                                    status = status,
                                    notes = notes.trim(),
                                    accountManagerUid = managerUid,
                                    accountManagerName = managerName
                                )
                            )
                        },
                        modifier = Modifier.testTag("save_client_button")
                    ) { Text(stringResource(R.string.crm_save)) }
                }
            }
        }
    }
}

@Composable
private fun AddClientDocDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Agreement") }
    var url by remember { mutableStateOf("") }
    var urlError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.crm_docs_add)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text(stringResource(R.string.crm_docs_title_label)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text(stringResource(R.string.crm_docs_category_label)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    value = url,
                    onValueChange = {
                        url = it
                        urlError = false
                    },
                    label = { Text(stringResource(R.string.crm_docs_url_label)) },
                    isError = urlError,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth()
                )
                if (urlError) {
                    Text(stringResource(R.string.crm_docs_url_error), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = title.isNotBlank() && url.isNotBlank(),
                onClick = {
                    if (!url.trim().startsWith("https://", ignoreCase = true)) {
                        urlError = true
                    } else {
                        onSave(title.trim(), category.trim().ifBlank { "Agreement" }, url.trim())
                    }
                }
            ) { Text(stringResource(R.string.crm_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.crm_cancel)) }
        }
    )
}
