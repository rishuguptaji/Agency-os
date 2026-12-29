package com.example.ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.firestore.CalendarEventDoc
import com.example.data.firestore.CalendarEventType
import com.example.data.firestore.todayIsoDateIst
import com.example.data.firestore.weekDatesAround
import com.example.ui.state.CalendarViewMode
import com.example.ui.state.CalendarViewModel

@Composable
fun CalendarScreen(viewModel: CalendarViewModel) {
    val viewMode by viewModel.viewMode.collectAsStateWithLifecycle()
    val anchorDate by viewModel.anchorDate.collectAsStateWithLifecycle()
    val allItems by viewModel.unifiedItems.collectAsStateWithLifecycle()
    val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()
    val actionError by viewModel.actionError.collectAsStateWithLifecycle()

    var showAddEvent by remember { mutableStateOf(false) }

    val visibleItems = remember(allItems, viewMode, anchorDate) {
        viewModel.itemsForMode(allItems, viewMode, anchorDate)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            if (viewModel.canCreateEvents) {
                FloatingActionButton(
                    onClick = { showAddEvent = true },
                    modifier = Modifier.testTag("cal_add_event_fab")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.cal_add_event))
                }
            }
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    val modes = listOf(
                        CalendarViewMode.DAY to R.string.cal_view_day,
                        CalendarViewMode.WEEK to R.string.cal_view_week,
                        CalendarViewMode.MONTH to R.string.cal_view_month
                    )
                    modes.forEachIndexed { index, (mode, labelRes) ->
                        SegmentedButton(
                            selected = viewMode == mode,
                            onClick = { viewModel.setViewMode(mode) },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
                            modifier = Modifier.testTag("cal_mode_${mode.name.lowercase()}")
                        ) {
                            Text(stringResource(labelRes), maxLines = 1)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { viewModel.stepPeriod(-1) }) {
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "Previous")
                    }
                    Text(
                        text = when (viewMode) {
                            CalendarViewMode.DAY -> anchorDate
                            CalendarViewMode.WEEK -> {
                                val w = weekDatesAround(anchorDate)
                                "${w.first()} → ${w.last()}"
                            }
                            CalendarViewMode.MONTH -> anchorDate.take(7)
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = viewModel::jumpToToday) {
                        Icon(Icons.Filled.Today, contentDescription = "Today")
                    }
                    IconButton(onClick = { viewModel.stepPeriod(1) }) {
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = "Next")
                    }
                }

                if (viewMode == CalendarViewMode.WEEK) {
                    val week = remember(anchorDate) { weekDatesAround(anchorDate) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        week.forEach { day ->
                            val hasItem = allItems.any { day >= it.date && day <= it.endDate }
                            val selected = day == anchorDate
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = when {
                                    selected -> MaterialTheme.colorScheme.primary
                                    hasItem -> MaterialTheme.colorScheme.primaryContainer
                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        viewModel.setAnchorDate(day)
                                        viewModel.setViewMode(CalendarViewMode.DAY)
                                    }
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = day.takeLast(2),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimary
                                        else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (!actionMessage.isNullOrBlank() || !actionError.isNullOrBlank()) {
                val isErr = !actionError.isNullOrBlank()
                Surface(
                    color = if (isErr) MaterialTheme.colorScheme.errorContainer
                    else MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    shape = MaterialTheme.shapes.small
                ) {
                    Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = actionError ?: actionMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = viewModel::clearMessages) { Text("OK") }
                    }
                }
            }

            if (visibleItems.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Filled.CalendarMonth,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        stringResource(R.string.cal_empty),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(visibleItems, key = { it.id }) { item ->
                        val badgeLabel = when (item.category) {
                            "meeting" -> stringResource(R.string.cal_type_meeting)
                            "event" -> stringResource(R.string.cal_type_event)
                            "follow_up" -> stringResource(R.string.cal_type_follow_up)
                            "payment_due" -> stringResource(R.string.cal_type_payment_due)
                            "deadline" -> stringResource(R.string.cal_type_deadline)
                            "leave" -> stringResource(R.string.cal_type_leave)
                            "task" -> stringResource(R.string.cal_type_task)
                            "project" -> stringResource(R.string.cal_type_project)
                            else -> item.category
                        }
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = item.date.takeLast(2),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = item.date.take(7),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(item.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(item.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    if (item.timeLabel.isNotBlank()) {
                                        Text(item.timeLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                                AssistChip(onClick = {}, label = { Text(badgeLabel, maxLines = 1) })
                            }
                        }
                    }
                    item { Spacer(modifier = Modifier.height(72.dp)) }
                }
            }
        }
    }

    if (showAddEvent) {
        AddCalendarEventDialog(
            initialDate = anchorDate.ifBlank { todayIsoDateIst() },
            onDismiss = { showAddEvent = false },
            onSave = { ev ->
                viewModel.createEvent(ev) {
                    showAddEvent = false
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddCalendarEventDialog(
    initialDate: String,
    onDismiss: () -> Unit,
    onSave: (CalendarEventDoc) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var eventType by remember { mutableStateOf(CalendarEventType.MEETING) }
    var startDate by remember { mutableStateOf(initialDate) }
    var endDate by remember { mutableStateOf(initialDate) }
    var startTime by remember { mutableStateOf("10:00") }
    var endTime by remember { mutableStateOf("11:00") }
    var description by remember { mutableStateOf("") }
    var clientVisible by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.cal_add_event)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CalendarEventType.entries.forEach { t ->
                        val res = when (t) {
                            CalendarEventType.MEETING -> R.string.cal_type_meeting
                            CalendarEventType.EVENT -> R.string.cal_type_event
                            CalendarEventType.FOLLOW_UP -> R.string.cal_type_follow_up
                            CalendarEventType.PAYMENT_DUE -> R.string.cal_type_payment_due
                            CalendarEventType.DEADLINE -> R.string.cal_type_deadline
                        }
                        FilterChip(
                            selected = eventType == t,
                            onClick = { eventType = t },
                            label = { Text(stringResource(res)) }
                        )
                    }
                }
                OutlinedTextField(value = startDate, onValueChange = { startDate = it }, label = { Text("Start Date (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = endDate, onValueChange = { endDate = it }, label = { Text("End Date (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = startTime, onValueChange = { startTime = it }, label = { Text("Start HH:MM") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = endTime, onValueChange = { endTime = it }, label = { Text("End HH:MM") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = clientVisible, onCheckedChange = { clientVisible = it })
                    Text("Client visible", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        CalendarEventDoc(
                            title = title,
                            eventType = eventType.wire,
                            startDate = startDate,
                            endDate = endDate,
                            startTime = startTime,
                            endTime = endTime,
                            description = description,
                            clientVisible = clientVisible
                        )
                    )
                },
                enabled = title.isNotBlank(),
                modifier = Modifier.testTag("cal_save_event_button")
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
