package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.CreditCardOff
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.FolderSpecial
import androidx.compose.material.icons.outlined.HistoryEdu
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.remote.BackendAuthResult
import com.example.data.remote.HealthCheckResult
import com.example.ui.components.BadgeTone
import com.example.ui.components.InfoBulletRow
import com.example.ui.components.InfraStatusCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.LocalAgencyStatusColors

@Composable
fun OverviewScreen(
    healthResult: HealthCheckResult,
    backendAuthResult: BackendAuthResult,
    userEmail: String?,
    userRole: String?,
    onConfigureServer: () -> Unit,
    onViewAccessMatrix: () -> Unit,
    onOpenAdvisor: () -> Unit,
    modifier: Modifier = Modifier
) {
    val statusColors = LocalAgencyStatusColors.current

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

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = CardDefaults.cardColors(containerColor = statusColors.heroScrimStart)
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Image(
                            painter = painterResource(R.drawable.hero_agency_blueprint_1798374697621),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize()
                        )
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(
                                            statusColors.heroScrimStart.copy(alpha = 0.96f),
                                            statusColors.heroScrimEnd.copy(alpha = 0.72f)
                                        )
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                                ) {
                                    Text(
                                        text = stringResource(R.string.phase_badge),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = statusColors.onHero,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                                if (!userRole.isNullOrBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = statusColors.success.copy(alpha = 0.28f)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.auth_role_badge, userRole),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = statusColors.onHero,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = stringResource(R.string.overview_hero_title),
                                style = MaterialTheme.typography.headlineLarge,
                                color = statusColors.onHero
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.overview_hero_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = statusColors.onHero.copy(alpha = 0.86f)
                            )
                            Spacer(modifier = Modifier.height(18.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = onConfigureServer,
                                    modifier = Modifier.testTag("overview_configure_server_button"),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    )
                                ) {
                                    Text(
                                        text = stringResource(R.string.overview_cta_configure),
                                        maxLines = 1
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                OutlinedButton(
                                    onClick = onViewAccessMatrix,
                                    modifier = Modifier.testTag("overview_view_roles_button"),
                                    border = BorderStroke(1.dp, statusColors.onHero.copy(alpha = 0.45f)),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = statusColors.onHero
                                    )
                                ) {
                                    Text(
                                        text = stringResource(R.string.overview_cta_access),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                SectionHeader(
                    title = stringResource(R.string.overview_section_infra),
                    subtitle = stringResource(R.string.overview_section_infra_desc),
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    InfraStatusCard(
                        icon = Icons.Outlined.Public,
                        title = stringResource(R.string.infra_api_title),
                        description = apiDesc,
                        statusLabel = apiStatusLabel,
                        tone = apiTone,
                        modifier = Modifier.testTag("infra_api_card"),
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
                        tone = BadgeTone.SUCCESS,
                        modifier = Modifier.testTag("infra_auth_card")
                    )
                    InfraStatusCard(
                        icon = Icons.Outlined.Storage,
                        title = "Cloud Firestore",
                        description = stringResource(R.string.infra_firestore_ok),
                        statusLabel = stringResource(R.string.status_connected),
                        tone = BadgeTone.SUCCESS,
                        modifier = Modifier.testTag("infra_firestore_card")
                    )
                    InfraStatusCard(
                        icon = Icons.Outlined.Psychology,
                        title = stringResource(R.string.infra_ai_title),
                        description = stringResource(R.string.infra_ai_ready),
                        statusLabel = stringResource(R.string.status_ready),
                        tone = BadgeTone.READY,
                        modifier = Modifier.testTag("infra_ai_card"),
                        onClick = onOpenAdvisor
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
                }
            }

            item {
                SectionHeader(
                    title = stringResource(R.string.overview_section_migration),
                    subtitle = stringResource(R.string.overview_section_migration_desc),
                    modifier = Modifier.padding(top = 8.dp)
                )
            }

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
                        SqlArtifactRow(stringResource(R.string.sql_migration_001))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SqlArtifactRow(stringResource(R.string.sql_migration_002))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SqlArtifactRow(stringResource(R.string.sql_doc_rbac))
                    }
                }
            }

            item {
                SectionHeader(
                    title = stringResource(R.string.overview_section_scope),
                    modifier = Modifier.padding(top = 8.dp)
                )
            }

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
                            icon = Icons.Outlined.VerifiedUser,
                            iconTint = statusColors.success,
                            title = stringResource(R.string.guarantee_no_mock_title),
                            subtitle = stringResource(R.string.guarantee_no_mock_desc)
                        )
                        InfoBulletRow(
                            icon = Icons.Outlined.Schedule,
                            iconTint = MaterialTheme.colorScheme.primary,
                            title = stringResource(R.string.guarantee_utc_inr_title),
                            subtitle = stringResource(R.string.guarantee_utc_inr_desc)
                        )
                        InfoBulletRow(
                            icon = Icons.Outlined.HistoryEdu,
                            iconTint = statusColors.warning,
                            title = stringResource(R.string.guarantee_soft_archive_title),
                            subtitle = stringResource(R.string.guarantee_soft_archive_desc)
                        )
                        InfoBulletRow(
                            icon = Icons.Outlined.Security,
                            iconTint = MaterialTheme.colorScheme.primary,
                            title = stringResource(R.string.guarantee_client_iso_title),
                            subtitle = stringResource(R.string.guarantee_client_iso_desc)
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun SqlArtifactRow(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.Code,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}
