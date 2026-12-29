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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.firestore.AgencyFinanceSettingsDoc
import com.example.data.firestore.AgencyGeneralSettingsDoc
import com.example.data.firestore.AgencySecuritySettingsDoc
import com.example.ui.components.SectionHeader
import com.example.ui.state.AgencySettingsUiState
import com.example.ui.theme.LocalAgencyStatusColors

private val WEEK_DAYS = listOf("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN")
private val CURRENCIES = listOf("INR", "USD", "EUR", "GBP")

@Composable
fun AgencySettingsScreen(
    currentUserRole: String,
    uiState: AgencySettingsUiState,
    canEditGeneral: Boolean,
    canEditFinance: Boolean,
    canEditSecurity: Boolean,
    onUpdateGeneral: ((AgencyGeneralSettingsDoc) -> AgencyGeneralSettingsDoc) -> Unit,
    onUpdateFinance: ((AgencyFinanceSettingsDoc) -> AgencyFinanceSettingsDoc) -> Unit,
    onUpdateSecurity: ((AgencySecuritySettingsDoc) -> AgencySecuritySettingsDoc) -> Unit,
    onSaveGeneral: () -> Unit,
    onSaveFinance: () -> Unit,
    onSaveSecurity: () -> Unit,
    modifier: Modifier = Modifier
) {
    val statusColors = LocalAgencyStatusColors.current
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf(
        R.string.agency_tab_general,
        R.string.agency_tab_finance,
        R.string.agency_tab_security
    )

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 800.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SectionHeader(
                    title = stringResource(R.string.agency_title),
                    subtitle = stringResource(R.string.agency_subtitle)
                )
            }

            item {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    tabs.forEachIndexed { index, labelRes ->
                        SegmentedButton(
                            selected = selectedTab == index,
                            onClick = { selectedTab = index },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = tabs.size),
                            modifier = Modifier.testTag("agency_tab_$index")
                        ) {
                            Text(stringResource(labelRes), maxLines = 1)
                        }
                    }
                }
            }

            if (!uiState.feedbackMessage.isNullOrBlank() || !uiState.errorMessage.isNullOrBlank()) {
                item {
                    val isErr = !uiState.errorMessage.isNullOrBlank()
                    Surface(
                        color = if (isErr) statusColors.errorContainer else statusColors.successContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = uiState.errorMessage ?: uiState.feedbackMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isErr) statusColors.error else statusColors.success,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            when (selectedTab) {
                0 -> item {
                    GeneralSettingsCard(
                        doc = uiState.general,
                        editable = canEditGeneral,
                        saving = uiState.isSavingGeneral,
                        roleLabel = currentUserRole,
                        onUpdate = onUpdateGeneral,
                        onSave = onSaveGeneral
                    )
                }

                1 -> item {
                    if (uiState.financeDenied || !canEditFinance) {
                        RestrictedCard(stringResource(R.string.agency_finance_restricted))
                    } else {
                        FinanceSettingsCard(
                            doc = uiState.finance,
                            saving = uiState.isSavingFinance,
                            onUpdate = onUpdateFinance,
                            onSave = onSaveFinance
                        )
                    }
                }

                else -> item {
                    SecuritySettingsCard(
                        doc = uiState.security,
                        editable = canEditSecurity,
                        saving = uiState.isSavingSecurity,
                        onUpdate = onUpdateSecurity,
                        onSave = onSaveSecurity
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun GeneralSettingsCard(
    doc: AgencyGeneralSettingsDoc,
    editable: Boolean,
    saving: Boolean,
    roleLabel: String,
    onUpdate: ((AgencyGeneralSettingsDoc) -> AgencyGeneralSettingsDoc) -> Unit,
    onSave: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!editable) {
                Text(
                    text = stringResource(R.string.agency_readonly_note, roleLabel),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedTextField(
                value = doc.agencyName,
                onValueChange = { v -> onUpdate { it.copy(agencyName = v) } },
                enabled = editable,
                label = { Text(stringResource(R.string.agency_name_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("agency_name_input")
            )
            OutlinedTextField(
                value = doc.logoUrl,
                onValueChange = { v -> onUpdate { it.copy(logoUrl = v) } },
                enabled = editable,
                label = { Text(stringResource(R.string.agency_logo_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("agency_logo_input")
            )
            OutlinedTextField(
                value = doc.address,
                onValueChange = { v -> onUpdate { it.copy(address = v) } },
                enabled = editable,
                label = { Text(stringResource(R.string.agency_address_label)) },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = doc.stateName,
                    onValueChange = { v -> onUpdate { it.copy(stateName = v) } },
                    enabled = editable,
                    label = { Text(stringResource(R.string.agency_state_name_label)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = doc.stateCode,
                    onValueChange = { v -> onUpdate { it.copy(stateCode = v.take(2)) } },
                    enabled = editable,
                    label = { Text(stringResource(R.string.agency_state_code_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            OutlinedTextField(
                value = doc.contactEmail,
                onValueChange = { v -> onUpdate { it.copy(contactEmail = v) } },
                enabled = editable,
                label = { Text(stringResource(R.string.agency_contact_email_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = doc.contactPhone,
                onValueChange = { v -> onUpdate { it.copy(contactPhone = v) } },
                enabled = editable,
                label = { Text(stringResource(R.string.agency_contact_phone_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = doc.website,
                onValueChange = { v -> onUpdate { it.copy(website = v) } },
                enabled = editable,
                label = { Text(stringResource(R.string.agency_website_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = doc.timezone,
                onValueChange = { v -> onUpdate { it.copy(timezone = v) } },
                enabled = editable,
                label = { Text(stringResource(R.string.agency_timezone_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = stringResource(R.string.agency_working_days_label),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                WEEK_DAYS.forEach { day ->
                    val selected = doc.workingDays.contains(day)
                    FilterChip(
                        selected = selected,
                        enabled = editable,
                        onClick = {
                            onUpdate {
                                val next = if (selected) it.workingDays - day else it.workingDays + day
                                it.copy(workingDays = next)
                            }
                        },
                        label = { Text(day) }
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = doc.workStartTime,
                    onValueChange = { v -> onUpdate { it.copy(workStartTime = v.take(5)) } },
                    enabled = editable,
                    label = { Text(stringResource(R.string.agency_work_start_label)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = doc.workEndTime,
                    onValueChange = { v -> onUpdate { it.copy(workEndTime = v.take(5)) } },
                    enabled = editable,
                    label = { Text(stringResource(R.string.agency_work_end_label)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            if (editable) {
                SaveButton(saving = saving, onClick = onSave, tag = "agency_save_general_button")
            }
        }
    }
}

@Composable
private fun FinanceSettingsCard(
    doc: AgencyFinanceSettingsDoc,
    saving: Boolean,
    onUpdate: ((AgencyFinanceSettingsDoc) -> AgencyFinanceSettingsDoc) -> Unit,
    onSave: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = stringResource(R.string.agency_currency_label),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CURRENCIES.forEach { code ->
                    FilterChip(
                        selected = doc.currency == code,
                        onClick = { onUpdate { it.copy(currency = code) } },
                        label = { Text(code) }
                    )
                }
            }
            OutlinedTextField(
                value = doc.gstin,
                onValueChange = { v -> onUpdate { it.copy(gstin = v.uppercase().take(20)) } },
                label = { Text(stringResource(R.string.agency_gstin_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("agency_gstin_input")
            )
            OutlinedTextField(
                value = doc.invoicePrefix,
                onValueChange = { v -> onUpdate { it.copy(invoicePrefix = v.uppercase().take(12)) } },
                label = { Text(stringResource(R.string.agency_prefix_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("agency_prefix_input")
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = doc.fiscalYearStartMonth.toString(),
                    onValueChange = { v -> v.toLongOrNull()?.let { m -> onUpdate { it.copy(fiscalYearStartMonth = m) } } },
                    label = { Text(stringResource(R.string.agency_fy_month_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = doc.paymentTermsDays.toString(),
                    onValueChange = { v -> v.toLongOrNull()?.let { d -> onUpdate { it.copy(paymentTermsDays = d) } } },
                    label = { Text(stringResource(R.string.agency_payment_terms_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            OutlinedTextField(
                value = doc.defaultGstRateBps.toString(),
                onValueChange = { v -> v.toLongOrNull()?.let { b -> onUpdate { it.copy(defaultGstRateBps = b) } } },
                label = { Text(stringResource(R.string.agency_gst_bps_label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = doc.bankDetailsNote,
                onValueChange = { v -> onUpdate { it.copy(bankDetailsNote = v.take(500)) } },
                label = { Text(stringResource(R.string.agency_bank_note_label)) },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            SaveButton(saving = saving, onClick = onSave, tag = "agency_save_finance_button")
        }
    }
}

@Composable
private fun SecuritySettingsCard(
    doc: AgencySecuritySettingsDoc,
    editable: Boolean,
    saving: Boolean,
    onUpdate: ((AgencySecuritySettingsDoc) -> AgencySecuritySettingsDoc) -> Unit,
    onSave: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!editable) {
                Text(
                    text = stringResource(R.string.agency_security_readonly),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedTextField(
                value = doc.sessionTimeoutMinutes.toString(),
                onValueChange = { v -> v.toLongOrNull()?.let { m -> onUpdate { it.copy(sessionTimeoutMinutes = m) } } },
                enabled = editable,
                label = { Text(stringResource(R.string.agency_session_timeout_label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("agency_session_timeout_input")
            )
            OutlinedTextField(
                value = doc.inviteExpiryDays.toString(),
                onValueChange = { v -> v.toLongOrNull()?.let { d -> onUpdate { it.copy(inviteExpiryDays = d) } } },
                enabled = editable,
                label = { Text(stringResource(R.string.agency_invite_expiry_label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = doc.passwordMinLength.toString(),
                onValueChange = { v -> v.toLongOrNull()?.let { p -> onUpdate { it.copy(passwordMinLength = p) } } },
                enabled = editable,
                label = { Text(stringResource(R.string.agency_password_min_label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.agency_require_mfa_label), modifier = Modifier.weight(1f))
                Switch(
                    checked = doc.requireMfaForAdmins,
                    enabled = editable,
                    onCheckedChange = { checked -> onUpdate { it.copy(requireMfaForAdmins = checked) } }
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.agency_enforce_verified_label), modifier = Modifier.weight(1f))
                Switch(
                    checked = doc.enforceVerifiedEmail,
                    enabled = editable,
                    onCheckedChange = { checked -> onUpdate { it.copy(enforceVerifiedEmail = checked) } }
                )
            }
            if (editable) {
                SaveButton(saving = saving, onClick = onSave, tag = "agency_save_security_button")
            }
        }
    }
}

@Composable
private fun RestrictedCard(message: String) {
    val statusColors = LocalAgencyStatusColors.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(Icons.Outlined.Lock, contentDescription = null, tint = statusColors.warning, modifier = Modifier.size(28.dp))
            Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SaveButton(saving: Boolean, onClick: () -> Unit, tag: String) {
    Button(
        onClick = onClick,
        enabled = !saving,
        modifier = Modifier.fillMaxWidth().testTag(tag)
    ) {
        if (saving) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(stringResource(R.string.agency_save))
    }
}
