package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.firestore.ClientDoc
import com.example.data.firestore.ConversationDoc
import com.example.data.firestore.ConversationKind
import com.example.data.firestore.ConversationMessageDoc
import com.example.data.firestore.ProjectDoc
import com.example.ui.state.MessagesViewModel
import com.example.ui.state.StaffParticipantOption

@Composable
fun MessagesScreen(viewModel: MessagesViewModel) {
    val context = LocalContext.current
    val conversations by viewModel.filteredConversations.collectAsStateWithLifecycle()
    val activeConv by viewModel.activeConversation.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val filter by viewModel.kindFilter.collectAsStateWithLifecycle()
    val clients by viewModel.clients.collectAsStateWithLifecycle()
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val staffOptions by viewModel.staffParticipants.collectAsStateWithLifecycle()
    val banner by viewModel.banner.collectAsStateWithLifecycle()
    val isSending by viewModel.isSending.collectAsStateWithLifecycle()

    var showNewRoom by remember { mutableStateOf(false) }

    val openHttps: (String) -> Unit = { rawUrl ->
        if (rawUrl.startsWith("https://")) {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(rawUrl)))
            }
        }
    }

    val resolvedBanner = banner?.let { b ->
        (b.messageRes?.let { stringResource(it) } ?: b.rawMessage.orEmpty()) to b.isError
    }

    if (activeConv != null) {
        BackHandler { viewModel.closeConversation() }
        ConversationDetailPane(
            conversation = activeConv!!,
            messages = messages,
            currentUserId = viewModel.currentUserId,
            isClient = viewModel.isClient,
            isSending = isSending,
            bannerMessage = resolvedBanner?.first,
            bannerIsError = resolvedBanner?.second == true,
            onDismissBanner = viewModel::clearBanner,
            onBack = viewModel::closeConversation,
            onSend = { body, isInternal, fileTitle, fileUrl, onSent ->
                viewModel.sendMessage(body, isInternal, fileTitle, fileUrl, onSent)
            },
            onOpenUrl = openHttps
        )
        return
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = filter == null,
                        onClick = { viewModel.setFilter(null) },
                        label = { Text(stringResource(R.string.msg_filter_all)) },
                        modifier = Modifier.testTag("msg_filter_all")
                    )
                }
                if (!viewModel.isClient) {
                    item {
                        FilterChip(
                            selected = filter == ConversationKind.INTERNAL,
                            onClick = { viewModel.setFilter(ConversationKind.INTERNAL) },
                            label = { Text(stringResource(R.string.msg_filter_internal)) },
                            modifier = Modifier.testTag("msg_filter_internal")
                        )
                    }
                }
                item {
                    FilterChip(
                        selected = filter == ConversationKind.PROJECT,
                        onClick = { viewModel.setFilter(ConversationKind.PROJECT) },
                        label = { Text(stringResource(R.string.msg_filter_project)) },
                        modifier = Modifier.testTag("msg_filter_project")
                    )
                }
                item {
                    FilterChip(
                        selected = filter == ConversationKind.CLIENT,
                        onClick = { viewModel.setFilter(ConversationKind.CLIENT) },
                        label = { Text(stringResource(R.string.msg_filter_client)) },
                        modifier = Modifier.testTag("msg_filter_client")
                    )
                }
            }

            resolvedBanner?.let { (text, isErr) ->
                Surface(
                    color = if (isErr) MaterialTheme.colorScheme.errorContainer
                    else MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = viewModel::clearBanner) { Text(stringResource(R.string.crm_close)) }
                    }
                }
            }

            if (conversations.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.Forum, contentDescription = null, modifier = Modifier.size(44.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(stringResource(R.string.msg_empty_title), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.msg_empty_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(conversations, key = { it.id }) { conv ->
                        val isUnread = viewModel.currentUserId !in conv.readByUids && conv.lastMessagePreview.isNotBlank()
                        ConversationListCard(
                            conversation = conv,
                            isUnread = isUnread,
                            onClick = { viewModel.openConversation(conv.id) }
                        )
                    }
                }
            }
        }

        if (viewModel.canCreateRoom) {
            FloatingActionButton(
                onClick = { showNewRoom = true },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .testTag("msg_new_room_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.msg_new_room))
            }
        }
    }

    if (showNewRoom) {
        CreateConversationDialog(
            projects = projects,
            clients = clients,
            staffOptions = staffOptions,
            onDismiss = { showNewRoom = false },
            onCreate = { kind, title, project, client, extraParticipants ->
                viewModel.createConversation(kind, title, project, client, extraParticipants) {
                    showNewRoom = false
                }
            }
        )
    }
}

@Composable
private fun kindLabel(kind: ConversationKind): String = when (kind) {
    ConversationKind.INTERNAL -> stringResource(R.string.msg_kind_internal)
    ConversationKind.PROJECT -> stringResource(R.string.msg_kind_project)
    ConversationKind.CLIENT -> stringResource(R.string.msg_kind_client)
}

@Composable
private fun ConversationListCard(
    conversation: ConversationDoc,
    isUnread: Boolean,
    onClick: () -> Unit
) {
    val label = kindLabel(ConversationKind.fromWire(conversation.kind))
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("msg_room_${conversation.id}"),
        colors = CardDefaults.cardColors(
            containerColor = if (isUnread) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
            else MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (conversation.kind == ConversationKind.INTERNAL.wire) Icons.Outlined.Lock else Icons.Outlined.Forum,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = conversation.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (isUnread) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (conversation.lastMessagePreview.isNotBlank()) {
                    Text(
                        text = conversation.lastMessagePreview,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (isUnread) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
        }
    }
}

@Composable
private fun ConversationDetailPane(
    conversation: ConversationDoc,
    messages: List<ConversationMessageDoc>,
    currentUserId: String,
    isClient: Boolean,
    isSending: Boolean,
    bannerMessage: String?,
    bannerIsError: Boolean,
    onDismissBanner: () -> Unit,
    onBack: () -> Unit,
    onSend: (String, Boolean, String, String, () -> Unit) -> Unit,
    onOpenUrl: (String) -> Unit
) {
    var draft by remember { mutableStateOf("") }
    var isInternal by remember { mutableStateOf(conversation.kind == ConversationKind.INTERNAL.wire) }
    var showAttach by remember { mutableStateOf(false) }
    var fileTitle by remember { mutableStateOf("") }
    var fileUrl by remember { mutableStateOf("") }
    val convKindLabel = kindLabel(ConversationKind.fromWire(conversation.kind))

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("msg_back_button")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.msg_back))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(conversation.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "$convKindLabel · ${stringResource(R.string.msg_participants_count, conversation.participantUids.size)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        HorizontalDivider()

        if (!bannerMessage.isNullOrBlank()) {
            Surface(
                color = if (bannerIsError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth().padding(8.dp),
                shape = MaterialTheme.shapes.small
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(bannerMessage, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    TextButton(onClick = onDismissBanner) { Text(stringResource(R.string.crm_close)) }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (messages.isEmpty()) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.msg_thread_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                items(messages, key = { it.id }) { msg ->
                    val mine = msg.senderUid == currentUserId
                    MessageBubble(msg = msg, isMine = mine, onOpenUrl = onOpenUrl)
                }
            }
        }

        HorizontalDivider()
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!isClient && conversation.kind != ConversationKind.INTERNAL.wire) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.msg_internal_flag), style = MaterialTheme.typography.bodySmall)
                    Switch(checked = isInternal, onCheckedChange = { isInternal = it })
                }
            }
            if (showAttach) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = fileTitle,
                        onValueChange = { fileTitle = it },
                        label = { Text(stringResource(R.string.msg_attach_title_label)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = fileUrl,
                        onValueChange = { fileUrl = it },
                        label = { Text(stringResource(R.string.msg_attach_url_label)) },
                        singleLine = true,
                        modifier = Modifier.weight(1.4f)
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IconButton(
                    onClick = { showAttach = !showAttach },
                    modifier = Modifier.testTag("msg_attach_toggle_button")
                ) {
                    Icon(
                        Icons.Outlined.AttachFile,
                        contentDescription = stringResource(R.string.msg_attach_toggle),
                        tint = if (showAttach) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = { Text(stringResource(R.string.msg_composer_hint)) },
                    modifier = Modifier.weight(1f).testTag("msg_composer_input"),
                    maxLines = 3
                )
                IconButton(
                    enabled = !isSending && draft.isNotBlank(),
                    onClick = {
                        onSend(draft, isInternal, fileTitle, fileUrl) {
                            draft = ""
                            fileTitle = ""
                            fileUrl = ""
                            showAttach = false
                        }
                    },
                    modifier = Modifier.testTag("msg_send_button")
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Send,
                        contentDescription = stringResource(R.string.msg_send),
                        tint = if (draft.isNotBlank() && !isSending) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun MessageBubble(msg: ConversationMessageDoc, isMine: Boolean, onOpenUrl: (String) -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = when {
                msg.isInternal -> MaterialTheme.colorScheme.tertiaryContainer
                isMine -> MaterialTheme.colorScheme.primaryContainer
                else -> MaterialTheme.colorScheme.surfaceContainerHigh
            },
            modifier = Modifier.widthIn(max = 300.dp)
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = msg.senderName.ifBlank { msg.senderRole },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (msg.isInternal) {
                        AssistChip(
                            onClick = {},
                            label = { Text(stringResource(R.string.msg_internal_badge), style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Text(text = msg.body, style = MaterialTheme.typography.bodyMedium)
                if (msg.attachmentUrl.startsWith("https://")) {
                    TextButton(onClick = { onOpenUrl(msg.attachmentUrl) }) {
                        Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(msg.attachmentTitle.ifBlank { stringResource(R.string.msg_open_file) }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Icon(
                        imageVector = if (msg.readByUids.size > 1) Icons.Filled.DoneAll else Icons.Filled.Done,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(R.string.msg_read_count, msg.readByUids.size),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateConversationDialog(
    projects: List<ProjectDoc>,
    clients: List<ClientDoc>,
    staffOptions: List<StaffParticipantOption>,
    onDismiss: () -> Unit,
    onCreate: (ConversationKind, String, ProjectDoc?, ClientDoc?, Set<String>) -> Unit
) {
    var kind by remember { mutableStateOf(ConversationKind.INTERNAL) }
    var title by remember { mutableStateOf("") }
    var selectedProject by remember { mutableStateOf<ProjectDoc?>(projects.firstOrNull()) }
    var selectedClient by remember { mutableStateOf<ClientDoc?>(clients.firstOrNull()) }
    var selectedStaffUids by remember { mutableStateOf(setOf<String>()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.msg_new_room)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(stringResource(R.string.msg_room_kind_label), style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ConversationKind.entries) { k ->
                        FilterChip(
                            selected = kind == k,
                            onClick = { kind = k },
                            label = { Text(kindLabel(k)) }
                        )
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.msg_room_title_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("msg_room_title_input")
                )
                if (kind == ConversationKind.PROJECT && projects.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(projects, key = { it.id }) { p ->
                            FilterChip(
                                selected = selectedProject?.id == p.id,
                                onClick = { selectedProject = p },
                                label = { Text(p.name, maxLines = 1) }
                            )
                        }
                    }
                }
                if (kind == ConversationKind.CLIENT && clients.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(clients, key = { it.id }) { c ->
                            FilterChip(
                                selected = selectedClient?.id == c.id,
                                onClick = { selectedClient = c },
                                label = { Text(c.name.ifBlank { c.company }, maxLines = 1) }
                            )
                        }
                    }
                }
                Text(stringResource(R.string.msg_participants_label), style = MaterialTheme.typography.labelMedium)
                if (staffOptions.isEmpty()) {
                    Text(
                        stringResource(R.string.msg_participants_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        staffOptions.forEach { staff ->
                            val picked = staff.uid in selectedStaffUids
                            FilterChip(
                                selected = picked,
                                onClick = {
                                    selectedStaffUids = if (picked) selectedStaffUids - staff.uid
                                    else selectedStaffUids + staff.uid
                                },
                                label = {
                                    Text(
                                        text = staff.name,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag("msg_pick_staff_${staff.uid}")
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
            }
        },
        confirmButton = {
            Button(
                enabled = title.isNotBlank(),
                onClick = { onCreate(kind, title, selectedProject, selectedClient, selectedStaffUids) },
                modifier = Modifier.testTag("msg_create_room_confirm")
            ) { Text(stringResource(R.string.crm_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.crm_cancel)) } }
    )
}
