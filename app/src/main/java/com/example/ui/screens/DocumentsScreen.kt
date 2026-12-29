package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NoteAdd
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.firestore.FolderScope
import com.example.data.firestore.VaultDocType
import com.example.data.firestore.VaultDocumentDoc
import com.example.data.firestore.VaultVisibility
import com.example.data.firestore.formatByteSize
import com.example.ui.state.DocumentsViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DocumentsScreen(viewModel: DocumentsViewModel) {
    val context = LocalContext.current
    val selectedScope by viewModel.selectedScope.collectAsStateWithLifecycle()
    val selectedFolderId by viewModel.selectedFolderId.collectAsStateWithLifecycle()
    val folders by viewModel.filteredFolders.collectAsStateWithLifecycle()
    val allFolders by viewModel.folders.collectAsStateWithLifecycle()
    val documents by viewModel.filteredDocuments.collectAsStateWithLifecycle()
    val activeDocForVersions by viewModel.activeDocForVersions.collectAsStateWithLifecycle()
    val versions by viewModel.versionsForActiveDoc.collectAsStateWithLifecycle()
    val banner by viewModel.banner.collectAsStateWithLifecycle()

    var showCreateFolder by remember { mutableStateOf(false) }
    var showAddDoc by remember { mutableStateOf(false) }
    var previewDoc by remember { mutableStateOf<VaultDocumentDoc?>(null) }

    val openHttpsUrl: (String) -> Unit = { url ->
        if (url.startsWith("https://")) {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.vault_title),
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = stringResource(R.string.vault_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = stringResource(R.string.vault_private_badge),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(R.string.vault_storage_unconfigured),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.vault_never_public_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            banner?.let { b ->
                item {
                    val text = b.rawMessage?.takeIf { b.isError && b.messageRes == null }
                        ?: b.messageRes?.let { stringResource(it) }.orEmpty()
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (b.isError) MaterialTheme.colorScheme.errorContainer
                        else MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = text,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (b.isError) MaterialTheme.colorScheme.onErrorContainer
                                else MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = viewModel::clearBanner) {
                                Text(stringResource(R.string.vault_close))
                            }
                        }
                    }
                }
            }

            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { showAddDoc = true },
                        modifier = Modifier.testTag("vault_add_doc_button")
                    ) {
                        Icon(Icons.Outlined.NoteAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.vault_add_document))
                    }
                    if (viewModel.canCreateFolder) {
                        OutlinedButton(
                            onClick = { showCreateFolder = true },
                            modifier = Modifier.testTag("vault_add_folder_button")
                        ) {
                            Icon(Icons.Outlined.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.vault_new_folder))
                        }
                    }
                }
            }

            // Scope filters
            item {
                val visibleScopes = if (viewModel.isClient) {
                    listOf(FolderScope.CLIENT, FolderScope.PROJECT, FolderScope.CONTRACT, FolderScope.PROPOSAL, FolderScope.INVOICE)
                } else {
                    FolderScope.entries
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedScope == null,
                        onClick = { viewModel.selectScope(null) },
                        label = { Text(stringResource(R.string.vault_scope_all)) }
                    )
                    visibleScopes.forEach { scope ->
                        FilterChip(
                            selected = selectedScope == scope.wire,
                            onClick = { viewModel.selectScope(scope.wire) },
                            label = { Text(stringResource(folderScopeLabelRes(scope))) }
                        )
                    }
                }
            }

            // Folders strip
            if (folders.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.vault_folders_title),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            folders.forEach { folder ->
                                val selected = selectedFolderId == folder.id
                                FilterChip(
                                    selected = selected,
                                    onClick = { viewModel.selectFolder(folder.id) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Outlined.Folder,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = { Text(folder.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                )
                            }
                        }
                    }
                }
            }

            if (documents.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Outlined.Description,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(32.dp)
                            )
                            Text(
                                text = stringResource(R.string.vault_empty_title),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = stringResource(R.string.vault_empty_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(documents, key = { it.id }) { doc ->
                    val canDownload = viewModel.canDownload(doc)
                    VaultDocumentCard(
                        doc = doc,
                        canDownload = canDownload,
                        canArchive = viewModel.canArchiveDoc,
                        onPreview = { previewDoc = doc },
                        onVersions = { viewModel.openVersions(doc) },
                        onOpenLink = { openHttpsUrl(doc.fileUrl) },
                        onArchive = { viewModel.archiveDocument(doc.id) }
                    )
                }
            }
            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (showCreateFolder) {
        CreateFolderDialog(
            onDismiss = { showCreateFolder = false },
            onCreate = { name, scope, vis, clientUid ->
                viewModel.createFolder(name, scope, vis, clientUid)
                showCreateFolder = false
            }
        )
    }

    if (showAddDoc) {
        AddDocumentDialog(
            isClient = viewModel.isClient,
            folders = allFolders,
            preselectedFolderId = selectedFolderId,
            onDismiss = { showAddDoc = false },
            onCreate = { title, docType, folderId, vis, url, mime, sizeKb, clientUid, ownerUid, roles, note ->
                viewModel.createDocument(title, docType, folderId, vis, url, mime, sizeKb, clientUid, ownerUid, roles, note)
                showAddDoc = false
            }
        )
    }

    previewDoc?.let { doc ->
        PreviewDocumentDialog(
            doc = doc,
            canDownload = viewModel.canDownload(doc),
            onOpenUrl = openHttpsUrl,
            onDismiss = { previewDoc = null }
        )
    }

    activeDocForVersions?.let { doc ->
        VersionHistoryDialog(
            doc = doc,
            versions = versions,
            canUploadVersion = viewModel.canUploadVersion(doc),
            canDownload = viewModel.canDownload(doc),
            onAddVersion = { url, mime, sizeKb, note ->
                viewModel.addVersion(doc, url, mime, sizeKb, note)
            },
            onOpenUrl = openHttpsUrl,
            onDismiss = { viewModel.openVersions(null) }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VaultDocumentCard(
    doc: VaultDocumentDoc,
    canDownload: Boolean,
    canArchive: Boolean,
    onPreview: () -> Unit,
    onVersions: () -> Unit,
    onOpenLink: () -> Unit,
    onArchive: () -> Unit
) {
    val typeEnum = VaultDocType.fromWire(doc.docType)
    val visEnum = VaultVisibility.fromWire(doc.visibility)

    Card(
        modifier = Modifier.fillMaxWidth().testTag("vault_doc_card_${doc.id}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = doc.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.vault_meta_size, doc.mimeType, formatByteSize(doc.sizeBytes)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (canArchive) {
                    IconButton(onClick = onArchive) {
                        Icon(
                            imageVector = Icons.Outlined.Archive,
                            contentDescription = stringResource(R.string.vault_archive)
                        )
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(12.dp),
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = stringResource(R.string.vault_private_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
                AssistChip(
                    onClick = {},
                    label = { Text(stringResource(docTypeLabelRes(typeEnum))) }
                )
                AssistChip(
                    onClick = {},
                    label = { Text(stringResource(visibilityLabelRes(visEnum))) }
                )
                AssistChip(
                    onClick = onVersions,
                    label = { Text(stringResource(R.string.vault_version_chip, doc.currentVersion)) }
                )
                AssistChip(
                    onClick = {},
                    leadingIcon = {
                        Icon(
                            if (canDownload) Icons.Outlined.Download else Icons.Outlined.Visibility,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                    },
                    label = {
                        Text(
                            stringResource(
                                if (canDownload) R.string.vault_download_allowed
                                else R.string.vault_download_restricted
                            )
                        )
                    }
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                TextButton(onClick = onPreview) {
                    Icon(Icons.Outlined.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.vault_preview))
                }
                TextButton(onClick = onVersions) {
                    Icon(Icons.Outlined.History, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.vault_versions))
                }
                if (canDownload) {
                    TextButton(onClick = onOpenLink) {
                        Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.vault_open_link))
                    }
                }
            }
        }
    }
}
