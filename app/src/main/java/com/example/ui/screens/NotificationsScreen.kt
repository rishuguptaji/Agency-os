package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.firestore.NotificationDoc
import com.example.data.firestore.NotificationEventType
import com.example.data.firestore.NotificationPreferencesDoc
import com.example.ui.state.NotificationsViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NotificationsScreen(viewModel: NotificationsViewModel) {
    val notifications by viewModel.filteredNotifications.collectAsStateWithLifecycle()
    val unreadOnly by viewModel.unreadOnly.collectAsStateWithLifecycle()
    val unreadCount by viewModel.unreadCount.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val banner by viewModel.banner.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.notif_title),
                style = MaterialTheme.typography.headlineSmall
            )
            Text(
                text = stringResource(R.string.notif_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ChannelBadge(
                    icon = Icons.Outlined.NotificationsActive,
                    text = stringResource(R.string.notif_channel_in_app),
                    isConfigured = true
                )
                ChannelBadge(
                    icon = Icons.Outlined.Email,
                    text = stringResource(R.string.notif_channel_email_off),
                    isConfigured = false
                )
                ChannelBadge(
                    icon = Icons.Outlined.NotificationsOff,
                    text = stringResource(R.string.notif_channel_push_off),
                    isConfigured = false
                )
            }
        }

        PrimaryTabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text(stringResource(R.string.notif_tab_inbox)) },
                modifier = Modifier.testTag("notif_tab_inbox")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text(stringResource(R.string.notif_tab_preferences)) },
                modifier = Modifier.testTag("notif_tab_preferences")
            )
        }

        banner?.let { b ->
            val msg = b.rawMessage?.takeIf { b.isError && b.messageRes == null }
                ?: b.messageRes?.let { stringResource(it) }.orEmpty()
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (b.isError) MaterialTheme.colorScheme.errorContainer
                else MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = msg,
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

        if (selectedTab == 0) {
            InboxTab(
                notifications = notifications,
                unreadOnly = unreadOnly,
                unreadCount = unreadCount,
                onToggleUnread = viewModel::toggleUnreadOnly,
                onMarkAllRead = viewModel::markAllRead,
                onMarkRead = viewModel::markRead
            )
        } else {
            PreferencesTab(
                prefs = prefs,
                onSave = viewModel::savePreferences
            )
        }
    }
}

@Composable
private fun ChannelBadge(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    isConfigured: Boolean
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (isConfigured) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceVariant
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = if (isConfigured) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = if (isConfigured) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun InboxTab(
    notifications: List<NotificationDoc>,
    unreadOnly: Boolean,
    unreadCount: Int,
    onToggleUnread: () -> Unit,
    onMarkAllRead: () -> Unit,
    onMarkRead: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = unreadOnly,
                    onClick = onToggleUnread,
                    label = { Text("${stringResource(R.string.notif_unread_only)} ($unreadCount)") },
                    modifier = Modifier.testTag("notif_unread_filter")
                )
                if (unreadCount > 0) {
                    TextButton(
                        onClick = onMarkAllRead,
                        modifier = Modifier.testTag("notif_mark_all_read")
                    ) {
                        Text(stringResource(R.string.notif_mark_all_read))
                    }
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Schedule,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(R.string.notif_scheduler_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (notifications.isEmpty()) {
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
                            Icons.Outlined.NotificationsNone,
                            contentDescription = null,
                            modifier = Modifier.size(32.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = stringResource(R.string.notif_empty_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = stringResource(R.string.notif_empty_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(notifications, key = { it.id }) { item ->
                NotificationCard(item = item, onMarkRead = { onMarkRead(item.id) })
            }
        }
        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NotificationCard(
    item: NotificationDoc,
    onMarkRead: () -> Unit
) {
    val eventType = NotificationEventType.fromWire(item.eventType)
    Card(
        modifier = Modifier.fillMaxWidth().testTag("notif_card_${item.id}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (item.isRead) MaterialTheme.colorScheme.surface
            else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
        )
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(eventType.labelRes),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (item.isRead) MaterialTheme.colorScheme.surfaceVariant
                    else MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = stringResource(
                            if (item.isRead) R.string.notif_read_badge else R.string.notif_new_badge
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
            Text(text = item.title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = item.body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = stringResource(R.string.notif_status_in_app, deliveryStatusLabel(item.inAppStatus)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(R.string.notif_status_email, deliveryStatusLabel(item.emailStatus)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(R.string.notif_status_push, deliveryStatusLabel(item.pushStatus)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!item.isRead) {
                TextButton(
                    onClick = onMarkRead,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(
                        text = stringResource(R.string.notif_mark_read),
                        modifier = Modifier.padding(start = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun deliveryStatusLabel(status: String): String = stringResource(
    when (status) {
        "not_configured" -> R.string.notif_delivery_not_configured
        "disabled_by_user" -> R.string.notif_delivery_disabled
        "delivered" -> R.string.notif_delivery_delivered
        "read" -> R.string.notif_delivery_read
        "queued" -> R.string.notif_delivery_queued
        "sent" -> R.string.notif_delivery_sent
        "failed" -> R.string.notif_delivery_failed
        else -> R.string.notif_delivery_not_configured
    }
)

@Composable
private fun PreferencesTab(
    prefs: NotificationPreferencesDoc,
    onSave: (
        inAppEnabled: Boolean,
        emailEnabled: Boolean,
        pushEnabled: Boolean,
        mutedEventTypes: List<String>,
        quietHoursStart: String,
        quietHoursEnd: String
    ) -> Unit
) {
    var inAppEnabled by remember { mutableStateOf(prefs.inAppEnabled) }
    var emailEnabled by remember { mutableStateOf(prefs.emailEnabled) }
    var pushEnabled by remember { mutableStateOf(prefs.pushEnabled) }
    var quietStart by remember { mutableStateOf(prefs.quietHoursStart) }
    var quietEnd by remember { mutableStateOf(prefs.quietHoursEnd) }
    val mutedEvents = remember { mutableStateListOf<String>().apply { addAll(prefs.mutedEventTypes) } }

    LaunchedEffect(prefs) {
        inAppEnabled = prefs.inAppEnabled
        emailEnabled = prefs.emailEnabled
        pushEnabled = prefs.pushEnabled
        quietStart = prefs.quietHoursStart
        quietEnd = prefs.quietHoursEnd
        mutedEvents.clear()
        mutedEvents.addAll(prefs.mutedEventTypes)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(shape = RoundedCornerShape(14.dp)) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.notif_pref_channels_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    PrefToggleRow(
                        label = stringResource(R.string.notif_pref_in_app),
                        checked = inAppEnabled,
                        onCheckedChange = { inAppEnabled = it }
                    )
                    PrefToggleRow(
                        label = stringResource(R.string.notif_pref_email),
                        checked = emailEnabled,
                        onCheckedChange = { emailEnabled = it }
                    )
                    PrefToggleRow(
                        label = stringResource(R.string.notif_pref_push),
                        checked = pushEnabled,
                        onCheckedChange = { pushEnabled = it }
                    )
                }
            }
        }

        item {
            Card(shape = RoundedCornerShape(14.dp)) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.notif_pref_quiet_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = quietStart,
                            onValueChange = { quietStart = it },
                            label = { Text(stringResource(R.string.notif_pref_quiet_start)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = quietEnd,
                            onValueChange = { quietEnd = it },
                            label = { Text(stringResource(R.string.notif_pref_quiet_end)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        item {
            Card(shape = RoundedCornerShape(14.dp)) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.notif_pref_events_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = stringResource(R.string.notif_pref_events_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    NotificationEventType.entries.forEachIndexed { idx, ev ->
                        val enabled = ev.wire !in mutedEvents
                        PrefToggleRow(
                            label = stringResource(ev.labelRes),
                            checked = enabled,
                            onCheckedChange = { checked ->
                                if (checked) mutedEvents.remove(ev.wire)
                                else if (ev.wire !in mutedEvents) mutedEvents.add(ev.wire)
                            }
                        )
                        if (idx < NotificationEventType.entries.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        }

        item {
            Button(
                onClick = {
                    onSave(inAppEnabled, emailEnabled, pushEnabled, mutedEvents.toList(), quietStart, quietEnd)
                },
                modifier = Modifier.fillMaxWidth().testTag("notif_pref_save_button")
            ) {
                Text(stringResource(R.string.notif_pref_save))
            }
        }
        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun PrefToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f).padding(end = 8.dp)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
