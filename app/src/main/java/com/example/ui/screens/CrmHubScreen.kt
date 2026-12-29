package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.state.CrmViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CrmHubScreen(
    viewModel: CrmViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val leadsState by viewModel.leadsState.collectAsStateWithLifecycle()
    val clientsState by viewModel.clientsState.collectAsStateWithLifecycle()
    val teamMembers by viewModel.teamMembers.collectAsStateWithLifecycle()
    val leadActivities by viewModel.selectedLeadActivities.collectAsStateWithLifecycle()
    val clientActivities by viewModel.selectedClientActivities.collectAsStateWithLifecycle()
    val clientDocs by viewModel.selectedClientDocs.collectAsStateWithLifecycle()

    if (!viewModel.canAccessLeads && !viewModel.canAccessClients) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Card(
                modifier = Modifier.widthIn(max = 520.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.crm_restricted_title), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.crm_restricted_desc, viewModel.currentUserRole),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        return
    }

    val defaultTab = if (viewModel.canAccessLeads) 0 else 1
    var selectedTab by remember(defaultTab) { mutableIntStateOf(defaultTab) }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(modifier = Modifier.fillMaxSize().widthIn(max = 920.dp)) {
            if (viewModel.canAccessLeads && viewModel.canAccessClients) {
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    SegmentedButton(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        modifier = Modifier.testTag("crm_tab_leads")
                    ) {
                        Text(stringResource(R.string.crm_tab_leads))
                    }
                    SegmentedButton(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        modifier = Modifier.testTag("crm_tab_clients")
                    ) {
                        Text(stringResource(R.string.crm_tab_clients))
                    }
                }
            }

            // Inline feedback / error banner
            val bannerMsg = uiState.errorMessage ?: uiState.feedbackMessage
            if (bannerMsg != null) {
                val isError = uiState.errorMessage != null
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = bannerMsg,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = viewModel::clearMessages) {
                            Text(stringResource(R.string.crm_close))
                        }
                    }
                }
            }

            if (selectedTab == 0 && viewModel.canAccessLeads) {
                LeadsTabContent(
                    uiState = uiState,
                    leadsState = leadsState,
                    activities = leadActivities,
                    teamMembers = teamMembers,
                    canCreateOrEdit = viewModel.canCreateOrEditLeads,
                    canArchiveOrConvert = viewModel.canArchiveOrConvertLeads,
                    isEmployeeScoped = viewModel.isEmployeeScoped,
                    onSearchChange = viewModel::setLeadSearch,
                    onStageFilterChange = viewModel::setLeadStageFilter,
                    onShowArchivedChange = viewModel::setShowArchivedLeads,
                    onWatchLead = viewModel::watchLeadDetails,
                    onSaveLead = viewModel::saveLead,
                    onMoveStage = viewModel::moveLeadStage,
                    onToggleArchive = viewModel::toggleLeadArchive,
                    onAddNote = viewModel::addLeadNote,
                    onConvertWonLead = viewModel::convertWonLead
                )
            } else {
                ClientsTabContent(
                    uiState = uiState,
                    clientsState = clientsState,
                    activities = clientActivities,
                    documents = clientDocs,
                    teamMembers = teamMembers,
                    canManageClients = viewModel.canManageClients,
                    canLogActivity = viewModel.canManageClients || viewModel.isEmployeeScoped,
                    isEmployeeScoped = viewModel.isEmployeeScoped,
                    onSearchChange = viewModel::setClientSearch,
                    onStatusFilterChange = viewModel::setClientStatusFilter,
                    onCategoryFilterChange = viewModel::setClientCategoryFilter,
                    onWatchClient = viewModel::watchClientDetails,
                    onSaveClient = viewModel::saveClient,
                    onToggleArchive = viewModel::toggleClientArchive,
                    onAddNote = viewModel::addClientNote,
                    onAddDocument = viewModel::addClientDocument,
                    onRemoveDocument = viewModel::removeClientDocument
                )
            }
        }
    }
}
