package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.PersonOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.firestore.AuditLogDoc
import com.example.data.firestore.InvitationDoc
import com.example.data.firestore.UserProfileDoc
import com.example.ui.components.BadgeTone
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.state.AdminListState
import com.example.ui.state.InviteFormState
import com.example.ui.theme.LocalAgencyStatusColors

private val ALL_ROLE_OPTIONS = listOf(
    "administrator",
    "project_manager",
    "team_leader",
    "employee",
    "accountant",
    "client"
)

@Composable
fun TeamAdminScreen(
    currentUserId: String,
    currentUserRole: String,
    canManageTeam: Boolean,
    isOwner: Boolean,
    inviteForm: InviteFormState,
    usersState: AdminListState<UserProfileDoc>,
    invitationsState: AdminListState<InvitationDoc>,
    auditLogsState: AdminListState<AuditLogDoc>,
    actionFeedback: String?,
    actionError: String?,
    onEmailChanged: (String) -> Unit,
    onNameChanged: (String) -> Unit,
    onRoleChanged: (String) -> Unit,
    onSendInvite: () -> Unit,
    onRevokeInvite: (InvitationDoc) -> Unit,
    onChangeRole: (UserProfileDoc, String) -> Unit,
    onToggleStatus: (UserProfileDoc) -> Unit,
    modifier: Modifier = Modifier
) {
    val statusColors = LocalAgencyStatusColors.current
    val assignableRoles = if (isOwner) listOf("owner") + ALL_ROLE_OPTIONS else ALL_ROLE_OPTIONS

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        if (!canManageTeam) {
            Card(
                modifier = Modifier
                    .padding(20.dp)
                    .widthIn(max = 520.dp),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Block,
                        contentDescription = null,
                        tint = statusColors.warning,
                        modifier = Modifier.size(32.dp)
                    )
                    Text(
                        text = stringResource(R.string.team_restricted_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = stringResource(R.string.team_restricted_desc, currentUserRole),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            return@Box
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SectionHeader(
                    title = stringResource(R.string.team_title),
                    subtitle = stringResource(R.string.team_subtitle)
                )
            }

            if (!actionFeedback.isNullOrBlank() || !actionError.isNullOrBlank()) {
                item {
                    val isErr = !actionError.isNullOrBlank()
                    Surface(
                        color = if (isErr) statusColors.errorContainer else statusColors.successContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = actionError ?: actionFeedback.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isErr) statusColors.error else statusColors.success,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            // Invite Form Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.PersonAdd, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                text = stringResource(R.string.team_invite_card_title),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        OutlinedTextField(
                            value = inviteForm.email,
                            onValueChange = onEmailChanged,
                            label = { Text(stringResource(R.string.team_invite_email)) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("team_invite_email_input")
                        )
                        OutlinedTextField(
                            value = inviteForm.displayName,
                            onValueChange = onNameChanged,
                            label = { Text(stringResource(R.string.team_invite_name)) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("team_invite_name_input")
                        )
                        Text(
                            text = stringResource(R.string.team_invite_role),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            assignableRoles.forEach { roleCode ->
                                FilterChip(
                                    selected = inviteForm.role == roleCode,
                                    onClick = { onRoleChanged(roleCode) },
                                    label = { Text(roleCode.replace('_', ' ')) },
                                    modifier = Modifier.testTag("team_invite_role_$roleCode")
                                )
                            }
                        }
                        if (!inviteForm.error.isNullOrBlank()) {
                            Text(
                                text = inviteForm.error,
                                style = MaterialTheme.typography.bodySmall,
                                color = statusColors.error
                            )
                        }
                        if (!inviteForm.successMessage.isNullOrBlank()) {
                            Text(
                                text = inviteForm.successMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = statusColors.success
                            )
                        }
                        Button(
                            onClick = onSendInvite,
                            enabled = !inviteForm.isSubmitting,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("team_invite_submit_button")
                        ) {
                            if (inviteForm.isSubmitting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Text(stringResource(R.string.team_invite_submit))
                        }
                    }
                }
            }

            // Accounts Section
            item {
                SectionHeader(title = stringResource(R.string.team_users_section))
            }
            when (usersState) {
                is AdminListState.Loading -> item { CircularProgressIndicator(modifier = Modifier.padding(8.dp)) }
                is AdminListState.Error -> item {
                    Text(usersState.message, color = statusColors.error, style = MaterialTheme.typography.bodySmall)
                }
                is AdminListState.Success -> {
                    items(usersState.items, key = { it.userId }) { account ->
                        val isSelf = account.userId == currentUserId
                        val canEditTarget = !isSelf && (isOwner || account.role != "owner")
                        UserAccountRow(
                            account = account,
                            canEdit = canEditTarget,
                            assignableRoles = assignableRoles,
                            onChangeRole = { role -> onChangeRole(account, role) },
                            onToggleStatus = { onToggleStatus(account) }
                        )
                    }
                }
            }

            // Invitations Section
            item {
                SectionHeader(title = stringResource(R.string.team_invitations_section))
            }
            when (invitationsState) {
                is AdminListState.Loading -> item { CircularProgressIndicator(modifier = Modifier.padding(8.dp)) }
                is AdminListState.Error -> item {
                    Text(invitationsState.message, color = statusColors.error, style = MaterialTheme.typography.bodySmall)
                }
                is AdminListState.Success -> {
                    if (invitationsState.items.isEmpty()) {
                        item {
                            Text(
                                text = stringResource(R.string.team_invitations_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        items(invitationsState.items, key = { it.id }) { invite ->
                            InvitationRow(
                                invite = invite,
                                canRevoke = invite.status == "pending" && (isOwner || invite.role != "owner"),
                                onRevoke = { onRevokeInvite(invite) }
                            )
                        }
                    }
                }
            }

            // Audit Trail Section
            item {
                SectionHeader(title = stringResource(R.string.team_audit_section))
            }
            when (auditLogsState) {
                is AdminListState.Loading -> item { CircularProgressIndicator(modifier = Modifier.padding(8.dp)) }
                is AdminListState.Error -> item {
                    Text(auditLogsState.message, color = statusColors.error, style = MaterialTheme.typography.bodySmall)
                }
                is AdminListState.Success -> {
                    if (auditLogsState.items.isEmpty()) {
                        item {
                            Text(
                                text = stringResource(R.string.team_audit_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        items(auditLogsState.items.take(15), key = { it.id }) { entry ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.History,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = entry.summary,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "${entry.action} · ${entry.actorEmail}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun UserAccountRow(
    account: UserProfileDoc,
    canEdit: Boolean,
    assignableRoles: List<String>,
    onChangeRole: (String) -> Unit,
    onToggleStatus: () -> Unit
) {
    var roleMenuExpanded by remember { mutableStateOf(false) }
    val isActive = account.status == "active"

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(account.displayName, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = account.email,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                StatusPill(
                    label = if (isActive) {
                        stringResource(R.string.team_status_active)
                    } else {
                        stringResource(R.string.team_status_suspended)
                    },
                    tone = if (isActive) BadgeTone.SUCCESS else BadgeTone.ERROR
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
                    OutlinedButton(
                        onClick = { if (canEdit) roleMenuExpanded = true },
                        enabled = canEdit,
                        modifier = Modifier.testTag("user_role_btn_${account.userId}")
                    ) {
                        Text(account.role.replace('_', ' '), maxLines = 1)
                    }
                    DropdownMenu(
                        expanded = roleMenuExpanded,
                        onDismissRequest = { roleMenuExpanded = false }
                    ) {
                        assignableRoles.forEach { role ->
                            DropdownMenuItem(
                                text = { Text(role.replace('_', ' ')) },
                                onClick = {
                                    roleMenuExpanded = false
                                    onChangeRole(role)
                                }
                            )
                        }
                    }
                }
                if (canEdit) {
                    TextButton(
                        onClick = onToggleStatus,
                        modifier = Modifier.testTag("user_toggle_status_${account.userId}")
                    ) {
                        Icon(
                            imageVector = if (isActive) Icons.Outlined.PersonOff else Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            if (isActive) stringResource(R.string.team_deactivate)
                            else stringResource(R.string.team_reactivate)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InvitationRow(
    invite: InvitationDoc,
    canRevoke: Boolean,
    onRevoke: () -> Unit
) {
    val (labelRes, tone) = when (invite.status) {
        "pending" -> R.string.team_status_pending to BadgeTone.WARNING
        "accepted" -> R.string.team_status_accepted to BadgeTone.SUCCESS
        else -> R.string.team_status_revoked to BadgeTone.INFO
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(invite.displayName, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "${invite.email} · ${invite.role.replace('_', ' ')}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                StatusPill(label = stringResource(labelRes), tone = tone)
                if (canRevoke) {
                    TextButton(
                        onClick = onRevoke,
                        modifier = Modifier.testTag("invite_revoke_${invite.id}")
                    ) {
                        Text(stringResource(R.string.team_revoke))
                    }
                }
            }
        }
    }
}
