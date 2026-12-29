package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.firestore.DocumentFolderDoc
import com.example.data.firestore.DocumentVersionDoc
import com.example.data.firestore.FolderScope
import com.example.data.firestore.VaultDocType
import com.example.data.firestore.VaultDocumentDoc
import com.example.data.firestore.VaultVisibility
import com.example.data.firestore.formatByteSize
import com.example.data.firestore.isPreviewableImage

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CreateFolderDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, scope: FolderScope, visibility: VaultVisibility, clientUserUid: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var scope by remember { mutableStateOf(FolderScope.AGENCY) }
    var visibility by remember { mutableStateOf(VaultVisibility.INTERNAL) }
    var clientUserUid by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.vault_new_folder)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.vault_folder_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("vault_folder_name_input")
                )
                Text(
                    text = stringResource(R.string.vault_folder_scope_label),
                    style = MaterialTheme.typography.labelMedium
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FolderScope.entries.forEach { item ->
                        FilterChip(
                            selected = scope == item,
                            onClick = { scope = item },
                            label = { Text(stringResource(folderScopeLabelRes(item))) }
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.vault_visibility_label),
                    style = MaterialTheme.typography.labelMedium
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    VaultVisibility.entries.forEach { vis ->
                        FilterChip(
                            selected = visibility == vis,
                            onClick = { visibility = vis },
                            label = { Text(stringResource(visibilityLabelRes(vis))) }
                        )
                    }
                }
                if (visibility == VaultVisibility.CLIENT) {
                    OutlinedTextField(
                        value = clientUserUid,
                        onValueChange = { clientUserUid = it },
                        label = { Text(stringResource(R.string.vault_doc_client_uid_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(name, scope, visibility, clientUserUid) },
                modifier = Modifier.testTag("vault_folder_save_button")
            ) {
                Text(stringResource(R.string.vault_new_folder))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.vault_close))
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AddDocumentDialog(
    isClient: Boolean,
    folders: List<DocumentFolderDoc>,
    preselectedFolderId: String?,
    onDismiss: () -> Unit,
    onCreate: (
        title: String,
        docType: VaultDocType,
        folderId: String,
        visibility: VaultVisibility,
        fileUrl: String,
        mimeType: String,
        sizeKbText: String,
        clientUserUid: String,
        ownerUid: String,
        allowDownloadRoles: List<String>,
        changeNote: String
    ) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var docType by remember {
        mutableStateOf(if (isClient) VaultDocType.CLIENT_DOC else VaultDocType.GENERAL)
    }
    var folderId by remember { mutableStateOf(preselectedFolderId.orEmpty()) }
    var visibility by remember {
        mutableStateOf(if (isClient) VaultVisibility.CLIENT else VaultVisibility.INTERNAL)
    }
    var fileUrl by remember { mutableStateOf("") }
    var mimeType by remember { mutableStateOf("application/pdf") }
    var sizeKb by remember { mutableStateOf("") }
    var clientUserUid by remember { mutableStateOf("") }
    var ownerUid by remember { mutableStateOf("") }
    var changeNote by remember { mutableStateOf("") }

    val availableRoleCodes = listOf(
        "owner", "administrator", "project_manager", "team_leader", "employee", "accountant", "client"
    )
    val selectedRoles = remember {
        mutableStateListOf("owner", "administrator", "project_manager").apply {
            if (isClient) add("client")
        }
    }

    val allowedDocTypes = if (isClient) {
        listOf(VaultDocType.CLIENT_DOC, VaultDocType.PROJECT_DOC)
    } else {
        VaultDocType.entries
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.vault_add_document)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = stringResource(R.string.vault_never_public_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.vault_doc_title_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("vault_doc_title_input")
                )
                OutlinedTextField(
                    value = fileUrl,
                    onValueChange = { fileUrl = it },
                    label = { Text(stringResource(R.string.vault_doc_url_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("vault_doc_url_input")
                )
                Text(
                    text = stringResource(R.string.vault_doc_type_label),
                    style = MaterialTheme.typography.labelMedium
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    allowedDocTypes.forEach { type ->
                        FilterChip(
                            selected = docType == type,
                            onClick = { docType = type },
                            label = { Text(stringResource(docTypeLabelRes(type))) }
                        )
                    }
                }
                if (folders.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.vault_folders_title),
                        style = MaterialTheme.typography.labelMedium
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = folderId.isBlank(),
                            onClick = { folderId = "" },
                            label = { Text(stringResource(R.string.vault_all_folders)) }
                        )
                        folders.forEach { f ->
                            FilterChip(
                                selected = folderId == f.id,
                                onClick = { folderId = f.id },
                                label = { Text(f.name) }
                            )
                        }
                    }
                }
                if (!isClient) {
                    Text(
                        text = stringResource(R.string.vault_visibility_label),
                        style = MaterialTheme.typography.labelMedium
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        VaultVisibility.entries.forEach { vis ->
                            FilterChip(
                                selected = visibility == vis,
                                onClick = { visibility = vis },
                                label = { Text(stringResource(visibilityLabelRes(vis))) }
                            )
                        }
                    }
                    if (visibility == VaultVisibility.CLIENT || docType == VaultDocType.CLIENT_DOC) {
                        OutlinedTextField(
                            value = clientUserUid,
                            onValueChange = { clientUserUid = it },
                            label = { Text(stringResource(R.string.vault_doc_client_uid_label)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (docType == VaultDocType.EMPLOYEE_DOC) {
                        OutlinedTextField(
                            value = ownerUid,
                            onValueChange = { ownerUid = it },
                            label = { Text(stringResource(R.string.vault_doc_owner_uid_label)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Text(
                        text = stringResource(R.string.vault_doc_download_roles_label),
                        style = MaterialTheme.typography.labelMedium
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        availableRoleCodes.forEach { rc ->
                            val selected = rc in selectedRoles
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    if (selected && selectedRoles.size > 1) selectedRoles.remove(rc)
                                    else if (!selected) selectedRoles.add(rc)
                                },
                                label = { Text(rc.replace('_', ' ')) }
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = mimeType,
                        onValueChange = { mimeType = it },
                        label = { Text(stringResource(R.string.vault_doc_mime_label)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = sizeKb,
                        onValueChange = { sizeKb = it },
                        label = { Text(stringResource(R.string.vault_doc_size_kb_label)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = changeNote,
                    onValueChange = { changeNote = it },
                    label = { Text(stringResource(R.string.vault_doc_change_note_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onCreate(
                        title, docType, folderId, visibility, fileUrl, mimeType, sizeKb,
                        clientUserUid, ownerUid, selectedRoles.toList(), changeNote
                    )
                },
                modifier = Modifier.testTag("vault_doc_save_button")
            ) {
                Text(stringResource(R.string.vault_add_document))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.vault_close))
            }
        }
    )
}

@Composable
internal fun PreviewDocumentDialog(
    doc: VaultDocumentDoc,
    canDownload: Boolean,
    onOpenUrl: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(doc.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.vault_meta_size, doc.mimeType, formatByteSize(doc.sizeBytes)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (isPreviewableImage(doc.mimeType, doc.fileUrl)) {
                    AsyncImage(
                        model = doc.fileUrl,
                        contentDescription = doc.title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 160.dp, max = 320.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = stringResource(R.string.vault_preview_non_image),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.vault_storage_unconfigured),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            if (canDownload) {
                Button(onClick = { onOpenUrl(doc.fileUrl) }) {
                    Text(stringResource(R.string.vault_open_link))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.vault_close))
            }
        }
    )
}

@Composable
internal fun VersionHistoryDialog(
    doc: VaultDocumentDoc,
    versions: List<DocumentVersionDoc>,
    canUploadVersion: Boolean,
    canDownload: Boolean,
    onAddVersion: (url: String, mimeType: String, sizeKb: String, note: String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var showForm by remember { mutableStateOf(false) }
    var url by remember { mutableStateOf("") }
    var mime by remember { mutableStateOf(doc.mimeType) }
    var sizeKb by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${stringResource(R.string.vault_versions_title)} · ${doc.title}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (canUploadVersion) {
                    if (!showForm) {
                        Button(
                            onClick = { showForm = true },
                            modifier = Modifier.fillMaxWidth().testTag("vault_show_add_version")
                        ) {
                            Text(stringResource(R.string.vault_add_version))
                        }
                    } else {
                        OutlinedTextField(
                            value = url,
                            onValueChange = { url = it },
                            label = { Text(stringResource(R.string.vault_doc_url_label)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = note,
                            onValueChange = { note = it },
                            label = { Text(stringResource(R.string.vault_doc_change_note_label)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = mime,
                                onValueChange = { mime = it },
                                label = { Text(stringResource(R.string.vault_doc_mime_label)) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = sizeKb,
                                onValueChange = { sizeKb = it },
                                label = { Text(stringResource(R.string.vault_doc_size_kb_label)) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Button(
                            onClick = {
                                onAddVersion(url, mime, sizeKb, note)
                                showForm = false
                                url = ""
                                note = ""
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.vault_add_version))
                        }
                    }
                    HorizontalDivider()
                }
                if (versions.isEmpty()) {
                    Text(
                        text = stringResource(R.string.vault_versions_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    versions.forEach { ver ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = stringResource(R.string.vault_version_chip, ver.versionNumber),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = formatByteSize(ver.sizeBytes),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (ver.changeNote.isNotBlank()) {
                                    Text(ver.changeNote, style = MaterialTheme.typography.bodySmall)
                                }
                                if (ver.uploadedByEmail.isNotBlank()) {
                                    Text(
                                        ver.uploadedByEmail,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (canDownload) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    TextButton(onClick = { onOpenUrl(ver.fileUrl) }) {
                                        Text(stringResource(R.string.vault_open_link))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.vault_close))
            }
        }
    )
}

internal fun folderScopeLabelRes(scope: FolderScope): Int = when (scope) {
    FolderScope.AGENCY -> R.string.vault_scope_agency
    FolderScope.CLIENT -> R.string.vault_scope_client
    FolderScope.PROJECT -> R.string.vault_scope_project
    FolderScope.EMPLOYEE -> R.string.vault_scope_employee
    FolderScope.CONTRACT -> R.string.vault_scope_contract
    FolderScope.PROPOSAL -> R.string.vault_scope_proposal
    FolderScope.INVOICE -> R.string.vault_scope_invoice
}

internal fun docTypeLabelRes(type: VaultDocType): Int = when (type) {
    VaultDocType.GENERAL -> R.string.vault_doc_general
    VaultDocType.CONTRACT -> R.string.vault_doc_contract
    VaultDocType.PROPOSAL -> R.string.vault_doc_proposal
    VaultDocType.INVOICE_ATTACHMENT -> R.string.vault_doc_invoice_attachment
    VaultDocType.CLIENT_DOC -> R.string.vault_doc_client_doc
    VaultDocType.PROJECT_DOC -> R.string.vault_doc_project_doc
    VaultDocType.EMPLOYEE_DOC -> R.string.vault_doc_employee_doc
}

internal fun visibilityLabelRes(vis: VaultVisibility): Int = when (vis) {
    VaultVisibility.INTERNAL -> R.string.vault_vis_internal
    VaultVisibility.CLIENT -> R.string.vault_vis_client
    VaultVisibility.RESTRICTED -> R.string.vault_vis_restricted
}
