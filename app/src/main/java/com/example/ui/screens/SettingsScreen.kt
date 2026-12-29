package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.CreditCardOff
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockReset
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Policy
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.auth.MfaFactorInfo
import com.example.auth.sendPasswordReset
import com.example.data.preferences.AppLanguage
import com.example.data.preferences.ClientPreferences
import com.example.data.preferences.ThemeMode
import com.example.data.remote.BackendAuthResult
import com.example.data.remote.HealthCheckResult
import com.example.ui.components.BadgeTone
import com.example.ui.components.InfoBulletRow
import com.example.ui.components.InfraStatusCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalAgencyStatusColors
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    preferences: ClientPreferences,
    userEmail: String?,
    userRole: String?,
    backendAuthResult: BackendAuthResult,
    healthResult: HealthCheckResult,
    sessionTimeoutMinutes: Long,
    remainingMinutes: Long,
    requireMfaForAdmins: Boolean,
    mfaFactors: List<MfaFactorInfo>,
    onRefreshMfa: () -> Unit,
    onRemoveMfaFactor: (String) -> Unit,
    onOpenAgencySettings: () -> Unit,
    onOpenTeamAdmin: () -> Unit,
    onConfigureServer: () -> Unit,
    onViewAccessMatrix: () -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val statusColors = LocalAgencyStatusColors.current
    val scope = rememberCoroutineScope()
    var resetFeedback by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var showChecklist by remember { mutableStateOf(false) }
    val resetFailedMsg = stringResource(R.string.settings_reset_failed)
    val isPrivilegedAdmin = userRole == "owner" || userRole == "administrator"

    val backendStatusText = when (backendAuthResult) {
        is BackendAuthResult.Verified -> stringResource(R.string.auth_backend_verified)
        is BackendAuthResult.NotConfigured -> stringResource(R.string.auth_backend_not_configured)
        is BackendAuthResult.Checking -> stringResource(R.string.status_checking)
        is BackendAuthResult.AccessDenied -> backendAuthResult.message
        is BackendAuthResult.Error -> stringResource(R.string.auth_backend_error, backendAuthResult.message)
    }
    val backendBadgeTone = when (backendAuthResult) {
        is BackendAuthResult.Verified -> BadgeTone.SUCCESS
        is BackendAuthResult.NotConfigured -> BadgeTone.WARNING
        is BackendAuthResult.Checking -> BadgeTone.READY
        is BackendAuthResult.AccessDenied, is BackendAuthResult.Error -> BadgeTone.ERROR
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                SectionHeader(
                    title = stringResource(R.string.settings_title),
                    subtitle = stringResource(R.string.settings_subtitle)
                )
            }

            // Account card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        InfoBulletRow(
                            icon = Icons.Outlined.AccountCircle,
                            iconTint = MaterialTheme.colorScheme.primary,
                            title = stringResource(
                                R.string.auth_signed_in_as,
                                userEmail ?: stringResource(R.string.server_result_unknown)
                            ),
                            subtitle = backendStatusText
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (!userRole.isNullOrBlank()) {
                                StatusPill(
                                    label = stringResource(R.string.auth_role_badge, userRole),
                                    tone = BadgeTone.READY
                                )
                            }
                            StatusPill(
                                label = when (backendAuthResult) {
                                    is BackendAuthResult.Verified -> stringResource(R.string.status_connected)
                                    is BackendAuthResult.NotConfigured -> stringResource(R.string.status_not_configured)
                                    is BackendAuthResult.Checking -> stringResource(R.string.status_checking)
                                    else -> stringResource(R.string.status_error)
                                },
                                tone = backendBadgeTone
                            )
                        }
                        if (userRole == "owner" || userRole == "administrator" || userRole == "accountant") {
                            OutlinedButton(
                                onClick = onOpenAgencySettings,
                                modifier = Modifier.fillMaxWidth().testTag("settings_open_agency_button")
                            ) {
                                Icon(Icons.Outlined.Business, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.settings_open_agency))
                            }
                        }
                        if (userRole == "owner" || userRole == "administrator") {
                            OutlinedButton(
                                onClick = onOpenTeamAdmin,
                                modifier = Modifier.fillMaxWidth().testTag("settings_open_team_button")
                            ) {
                                Icon(Icons.Outlined.Group, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.settings_open_team))
                            }
                        }
                        OutlinedButton(
                            onClick = onSignOut,
                            modifier = Modifier.fillMaxWidth().testTag("settings_sign_out_button")
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.auth_sign_out))
                        }
                    }
                }
            }

            // Session expiry, password reset & MFA card
            item {
                val sentMsg = userEmail?.let { stringResource(R.string.auth_reset_sent, it) }.orEmpty()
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
                        InfoBulletRow(
                            icon = Icons.Outlined.Security,
                            iconTint = statusColors.success,
                            title = stringResource(R.string.settings_security_title),
                            subtitle = stringResource(
                                R.string.settings_session_remaining,
                                remainingMinutes,
                                sessionTimeoutMinutes
                            )
                        )
                        Text(
                            text = stringResource(R.string.settings_mfa_title),
                            style = MaterialTheme.typography.labelLarge
                        )
                        if (requireMfaForAdmins && (userRole == "owner" || userRole == "administrator")) {
                            Text(
                                text = stringResource(R.string.settings_mfa_required_notice),
                                style = MaterialTheme.typography.bodySmall,
                                color = statusColors.warning
                            )
                        }
                        if (mfaFactors.isEmpty()) {
                            Text(
                                text = stringResource(R.string.settings_mfa_none),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.settings_mfa_enrolled, mfaFactors.size),
                                style = MaterialTheme.typography.bodySmall,
                                color = statusColors.success
                            )
                            mfaFactors.forEach { factor ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("${factor.displayName} (${factor.factorId})", style = MaterialTheme.typography.bodySmall)
                                    TextButton(onClick = { onRemoveMfaFactor(factor.uid) }) {
                                        Text(stringResource(R.string.settings_mfa_unenroll))
                                    }
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = onRefreshMfa,
                                modifier = Modifier.weight(1f).testTag("settings_mfa_refresh_button")
                            ) {
                                Text(stringResource(R.string.settings_mfa_refresh), maxLines = 1)
                            }
                            if (!userEmail.isNullOrBlank()) {
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            val res = sendPasswordReset(userEmail)
                                            resetFeedback = if (res.isSuccess) {
                                                true to sentMsg
                                            } else {
                                                false to (res.exceptionOrNull()?.localizedMessage ?: resetFailedMsg)
                                            }
                                        }
                                    },
                                    modifier = Modifier.weight(1f).testTag("settings_password_reset_button")
                                ) {
                                    Icon(Icons.Outlined.LockReset, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(stringResource(R.string.auth_forgot_password), maxLines = 1)
                                }
                            }
                        }
                        resetFeedback?.let { (ok, msg) ->
                            Surface(
                                color = if (ok) statusColors.successContainer else statusColors.errorContainer,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (ok) statusColors.success else statusColors.error,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Language card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        InfoBulletRow(
                            icon = Icons.Outlined.Language,
                            iconTint = MaterialTheme.colorScheme.primary,
                            title = stringResource(R.string.settings_language_title),
                            subtitle = stringResource(R.string.settings_language_desc)
                        )
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            val options = listOf(
                                AppLanguage.ENGLISH to R.string.lang_english,
                                AppLanguage.HINDI to R.string.lang_hindi
                            )
                            options.forEachIndexed { index, (lang, labelRes) ->
                                SegmentedButton(
                                    selected = preferences.language == lang,
                                    onClick = { onLanguageChange(lang) },
                                    shape = SegmentedButtonDefaults.itemShape(
                                        index = index,
                                        count = options.size
                                    ),
                                    modifier = Modifier.testTag("settings_lang_${lang.tag}")
                                ) {
                                    Text(stringResource(labelRes), maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }

            // Theme card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        InfoBulletRow(
                            icon = Icons.Outlined.DarkMode,
                            iconTint = MaterialTheme.colorScheme.primary,
                            title = stringResource(R.string.settings_theme_title),
                            subtitle = stringResource(R.string.settings_theme_desc)
                        )
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            val modes = listOf(
                                ThemeMode.SYSTEM to R.string.theme_system,
                                ThemeMode.LIGHT to R.string.theme_light,
                                ThemeMode.DARK to R.string.theme_dark
                            )
                            modes.forEachIndexed { index, (mode, labelRes) ->
                                SegmentedButton(
                                    selected = preferences.themeMode == mode,
                                    onClick = { onThemeChange(mode) },
                                    shape = SegmentedButtonDefaults.itemShape(
                                        index = index,
                                        count = modes.size
                                    ),
                                    modifier = Modifier.testTag("settings_theme_${mode.key}")
                                ) {
                                    Text(stringResource(labelRes), maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }

            // Regional & policy card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        InfoBulletRow(
                            icon = Icons.Outlined.Public,
                            iconTint = statusColors.success,
                            title = stringResource(R.string.settings_locale_info_title),
                            subtitle = stringResource(R.string.settings_locale_info_desc)
                        )
                        InfoBulletRow(
                            icon = Icons.Outlined.Policy,
                            iconTint = statusColors.warning,
                            title = stringResource(R.string.settings_storage_notice_title),
                            subtitle = stringResource(R.string.settings_storage_notice_desc)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.settings_version_label),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = stringResource(R.string.settings_version_value),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // System & Deployment Checklist (Owner & Administrator only)
            if (isPrivilegedAdmin) {
                item {
                    val (apiStatusLabel, apiTone, apiDesc) = when {
                        backendAuthResult is BackendAuthResult.Verified -> Triple(
                            stringResource(R.string.status_connected),
                            BadgeTone.SUCCESS,
                            stringResource(R.string.auth_backend_verified)
                        )
                        backendAuthResult is BackendAuthResult.Error -> Triple(
                            stringResource(R.string.status_error),
                            BadgeTone.ERROR,
                            stringResource(R.string.auth_backend_error, backendAuthResult.message)
                        )
                        healthResult is HealthCheckResult.Checking -> Triple(
                            stringResource(R.string.status_checking),
                            BadgeTone.READY,
                            stringResource(R.string.infra_api_desc_none)
                        )
                        healthResult is HealthCheckResult.Connected -> Triple(
                            stringResource(R.string.status_connected),
                            BadgeTone.SUCCESS,
                            stringResource(R.string.infra_api_desc_ok, healthResult.latencyMs)
                        )
                        healthResult is HealthCheckResult.Error -> Triple(
                            stringResource(R.string.status_error),
                            BadgeTone.ERROR,
                            stringResource(R.string.infra_api_desc_err, healthResult.url)
                        )
                        else -> Triple(
                            stringResource(R.string.status_not_configured),
                            BadgeTone.WARNING,
                            stringResource(R.string.auth_backend_not_configured)
                        )
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            InfoBulletRow(
                                icon = Icons.Outlined.Code,
                                iconTint = MaterialTheme.colorScheme.primary,
                                title = stringResource(R.string.settings_system_title),
                                subtitle = stringResource(R.string.settings_system_desc)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = onConfigureServer,
                                    modifier = Modifier.weight(1f).testTag("settings_open_server_button")
                                ) {
                                    Icon(Icons.Outlined.Dns, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.settings_system_open_server), maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = onViewAccessMatrix,
                                    modifier = Modifier.weight(1f).testTag("settings_open_access_button")
                                ) {
                                    Icon(Icons.Outlined.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.settings_system_open_access), maxLines = 1)
                                }
                            }
                            TextButton(
                                onClick = { showChecklist = !showChecklist },
                                modifier = Modifier.testTag("settings_toggle_checklist_button")
                            ) {
                                Text(
                                    stringResource(
                                        if (showChecklist) R.string.settings_system_hide
                                        else R.string.settings_system_show
                                    )
                                )
                            }
                            if (showChecklist) {
                                InfraStatusCard(
                                    icon = Icons.Outlined.Public,
                                    title = stringResource(R.string.infra_api_title),
                                    description = apiDesc,
                                    statusLabel = apiStatusLabel,
                                    tone = apiTone,
                                    onClick = onConfigureServer
                                )
                                InfraStatusCard(
                                    icon = Icons.Outlined.Lock,
                                    title = stringResource(R.string.infra_auth_title),
                                    description = stringResource(
                                        R.string.infra_firebase_auth_ok,
                                        userEmail ?: stringResource(R.string.server_result_unknown)
                                    ),
                                    statusLabel = stringResource(R.string.status_connected),
                                    tone = BadgeTone.SUCCESS
                                )
                                InfraStatusCard(
                                    icon = Icons.Outlined.Storage,
                                    title = stringResource(R.string.infra_sql_title),
                                    description = stringResource(R.string.infra_sql_desc),
                                    statusLabel = stringResource(R.string.status_blocked_env),
                                    tone = BadgeTone.INFO
                                )
                                InfraStatusCard(
                                    icon = Icons.Outlined.CloudOff,
                                    title = stringResource(R.string.infra_storage_title),
                                    description = stringResource(R.string.infra_storage_desc),
                                    statusLabel = stringResource(R.string.status_not_configured),
                                    tone = BadgeTone.WARNING
                                )
                                InfraStatusCard(
                                    icon = Icons.Outlined.Email,
                                    title = stringResource(R.string.infra_email_title),
                                    description = stringResource(R.string.infra_email_desc),
                                    statusLabel = stringResource(R.string.status_not_configured),
                                    tone = BadgeTone.INFO
                                )
                                InfraStatusCard(
                                    icon = Icons.Outlined.CreditCardOff,
                                    title = stringResource(R.string.infra_payments_title),
                                    description = stringResource(R.string.infra_payments_desc),
                                    statusLabel = stringResource(R.string.status_not_configured),
                                    tone = BadgeTone.INFO
                                )
                                InfraStatusCard(
                                    icon = Icons.Outlined.NotificationsOff,
                                    title = stringResource(R.string.infra_fcm_title),
                                    description = stringResource(R.string.infra_fcm_desc),
                                    statusLabel = stringResource(R.string.status_not_configured),
                                    tone = BadgeTone.INFO
                                )
                                InfraStatusCard(
                                    icon = Icons.Outlined.Psychology,
                                    title = stringResource(R.string.infra_ai_title),
                                    description = stringResource(R.string.infra_ai_ready),
                                    statusLabel = stringResource(R.string.status_ready),
                                    tone = BadgeTone.READY
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Text(stringResource(R.string.sql_migration_001), style = MaterialTheme.typography.bodySmall)
                                Text(stringResource(R.string.sql_migration_002), style = MaterialTheme.typography.bodySmall)
                                Text(stringResource(R.string.sql_doc_rbac), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}
