package com.example.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SpaceDashboard
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.Work
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.LockClock
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SpaceDashboard
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.Work
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PermanentDrawerSheet
import androidx.compose.material3.PermanentNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.auth.MfaFactorInfo
import com.example.data.firestore.UserProfileDoc
import com.example.data.preferences.AppLanguage
import com.example.data.preferences.ClientPreferences
import com.example.data.preferences.ThemeMode
import com.example.data.remote.BackendAuthResult
import com.example.domain.model.RoleCatalog
import com.example.ui.components.LanguageQuickToggle
import com.example.ui.screens.AccessMatrixScreen
import com.example.ui.screens.AgencySettingsScreen
import com.example.ui.screens.AiAdvisorScreen
import com.example.ui.screens.CalendarScreen
import com.example.ui.screens.ClientPortalScreen
import com.example.ui.screens.CrmHubScreen
import com.example.ui.screens.MessagesScreen
import com.example.ui.screens.OverviewScreen
import com.example.ui.screens.PeopleScreen
import com.example.ui.screens.ProjectsScreen
import com.example.ui.screens.ServerSetupScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TasksScreen
import com.example.ui.screens.TeamAdminScreen
import com.example.ui.state.AgencySettingsViewModel
import com.example.ui.state.AiAdvisorViewModel
import com.example.ui.state.CalendarViewModel
import com.example.ui.state.CrmViewModel
import com.example.ui.state.HrViewModel
import com.example.ui.state.MessagesViewModel
import com.example.ui.state.PortalViewModel
import com.example.ui.state.ProjectsViewModel
import com.example.ui.state.ServerFormState
import com.example.ui.state.TasksViewModel
import com.example.ui.state.TeamAdminViewModel
import kotlinx.coroutines.launch

enum class AgencyRoute(
    val route: String,
    @StringRes val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
    val showInBottomBar: Boolean = false
) {
    OVERVIEW(
        route = "overview",
        labelRes = R.string.nav_overview,
        selectedIcon = Icons.Filled.SpaceDashboard,
        unselectedIcon = Icons.Outlined.SpaceDashboard,
        testTag = "nav_overview",
        showInBottomBar = true
    ),
    CRM(
        route = "crm",
        labelRes = R.string.nav_crm,
        selectedIcon = Icons.Filled.Contacts,
        unselectedIcon = Icons.Outlined.Contacts,
        testTag = "nav_crm",
        showInBottomBar = false
    ),
    PROJECTS(
        route = "projects",
        labelRes = R.string.nav_projects,
        selectedIcon = Icons.Filled.Work,
        unselectedIcon = Icons.Outlined.Work,
        testTag = "nav_projects",
        showInBottomBar = false
    ),
    TASKS(
        route = "tasks",
        labelRes = R.string.nav_tasks,
        selectedIcon = Icons.Filled.TaskAlt,
        unselectedIcon = Icons.Outlined.TaskAlt,
        testTag = "nav_tasks",
        showInBottomBar = true
    ),
    PEOPLE(
        route = "people",
        labelRes = R.string.nav_people,
        selectedIcon = Icons.Filled.Badge,
        unselectedIcon = Icons.Outlined.Badge,
        testTag = "nav_people",
        showInBottomBar = true
    ),
    CALENDAR(
        route = "calendar",
        labelRes = R.string.nav_calendar,
        selectedIcon = Icons.Filled.CalendarMonth,
        unselectedIcon = Icons.Outlined.CalendarMonth,
        testTag = "nav_calendar",
        showInBottomBar = true
    ),
    PORTAL(
        route = "portal",
        labelRes = R.string.nav_portal,
        selectedIcon = Icons.Filled.Storefront,
        unselectedIcon = Icons.Outlined.Storefront,
        testTag = "nav_portal",
        showInBottomBar = false
    ),
    MESSAGES(
        route = "messages",
        labelRes = R.string.nav_messages,
        selectedIcon = Icons.Filled.Forum,
        unselectedIcon = Icons.Outlined.Forum,
        testTag = "nav_messages",
        showInBottomBar = false
    ),
    TEAM(
        route = "team",
        labelRes = R.string.nav_team,
        selectedIcon = Icons.Filled.Group,
        unselectedIcon = Icons.Outlined.Group,
        testTag = "nav_team",
        showInBottomBar = false
    ),
    ADVISOR(
        route = "advisor",
        labelRes = R.string.nav_advisor,
        selectedIcon = Icons.Filled.Psychology,
        unselectedIcon = Icons.Outlined.Psychology,
        testTag = "nav_advisor",
        showInBottomBar = false
    ),
    AGENCY_SETTINGS(
        route = "agency_settings",
        labelRes = R.string.nav_agency_settings,
        selectedIcon = Icons.Filled.Business,
        unselectedIcon = Icons.Outlined.Business,
        testTag = "nav_agency_settings",
        showInBottomBar = false
    ),
    SERVER(
        route = "server",
        labelRes = R.string.nav_server,
        selectedIcon = Icons.Filled.Dns,
        unselectedIcon = Icons.Outlined.Dns,
        testTag = "nav_server",
        showInBottomBar = false
    ),
    ACCESS(
        route = "access",
        labelRes = R.string.nav_permissions,
        selectedIcon = Icons.Filled.AdminPanelSettings,
        unselectedIcon = Icons.Outlined.AdminPanelSettings,
        testTag = "nav_access",
        showInBottomBar = false
    ),
    SETTINGS(
        route = "settings",
        labelRes = R.string.nav_settings,
        selectedIcon = Icons.Filled.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        testTag = "nav_settings",
        showInBottomBar = true
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AgencyApp(
    preferences: ClientPreferences,
    uiState: ServerFormState,
    feedbackMessageRes: Int?,
    currentUserId: String,
    userEmail: String?,
    userProfile: UserProfileDoc?,
    backendAuthResult: BackendAuthResult,
    sessionTimeoutMinutes: Long,
    remainingMinutes: Long,
    requireMfaForAdmins: Boolean,
    mfaFactors: List<MfaFactorInfo>,
    advisorViewModel: AiAdvisorViewModel,
    crmViewModel: CrmViewModel,
    projectsViewModel: ProjectsViewModel,
    tasksViewModel: TasksViewModel,
    hrViewModel: HrViewModel,
    calendarViewModel: CalendarViewModel,
    portalViewModel: PortalViewModel,
    messagesViewModel: MessagesViewModel,
    teamViewModel: TeamAdminViewModel,
    agencySettingsViewModel: AgencySettingsViewModel,
    onRefreshMfa: () -> Unit,
    onRemoveMfaFactor: (String) -> Unit,
    onClearFeedback: () -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onUrlChange: (String) -> Unit,
    onSaveAndTest: () -> Unit,
    onRunHealthCheck: () -> Unit,
    onClearUrl: () -> Unit,
    onSelectRoleFilter: (String?) -> Unit,
    onSignOut: () -> Unit
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val userRole = userProfile?.role ?: "client"

    val resolvedFeedback = feedbackMessageRes?.let { stringResource(it) }
    LaunchedEffect(feedbackMessageRes, resolvedFeedback) {
        if (resolvedFeedback != null) {
            snackbarHostState.showSnackbar(resolvedFeedback)
            onClearFeedback()
        }
    }

    val navigateTo: (AgencyRoute) -> Unit = { target ->
        navController.navigate(target.route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
        scope.launch { drawerState.close() }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 600.dp

        val mainScaffold: @Composable () -> Unit = {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            titleContentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        navigationIcon = {
                            if (!isExpanded) {
                                IconButton(
                                    onClick = { scope.launch { drawerState.open() } },
                                    modifier = Modifier.testTag("open_drawer_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Menu,
                                        contentDescription = stringResource(R.string.nav_drawer_open)
                                    )
                                }
                            }
                        },
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (!isExpanded) {
                                    Image(
                                        painter = painterResource(R.drawable.ic_agencyos_mark_1798374697146),
                                        contentDescription = stringResource(R.string.app_name),
                                        modifier = Modifier.size(28.dp).clip(RoundedCornerShape(7.dp))
                                    )
                                }
                                Column {
                                    Text(
                                        text = stringResource(R.string.app_name),
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = stringResource(R.string.brand_tagline),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                        },
                        actions = {
                            LanguageQuickToggle(
                                currentLanguage = preferences.language,
                                onToggle = onLanguageChange,
                                modifier = Modifier.padding(end = 12.dp)
                            )
                        }
                    )
                },
                bottomBar = {
                    if (!isExpanded) {
                        NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                            AgencyRoute.entries.filter { it.showInBottomBar }.forEach { dest ->
                                val selected = currentDestination?.hierarchy?.any {
                                    it.route == dest.route
                                } == true
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTo(dest) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = stringResource(dest.labelRes)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(dest.labelRes),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier.testTag(dest.testTag)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                NavHost(
                    navController = navController,
                    startDestination = AgencyRoute.OVERVIEW.route,
                    modifier = Modifier.fillMaxSize().padding(innerPadding)
                ) {
                    composable(AgencyRoute.OVERVIEW.route) {
                        OverviewScreen(
                            healthResult = uiState.healthResult,
                            backendAuthResult = backendAuthResult,
                            userEmail = userEmail,
                            userRole = userRole,
                            onConfigureServer = { navigateTo(AgencyRoute.SERVER) },
                            onViewAccessMatrix = { navigateTo(AgencyRoute.ACCESS) },
                            onOpenAdvisor = { navigateTo(AgencyRoute.ADVISOR) }
                        )
                    }
                    composable(AgencyRoute.CRM.route) {
                        CrmHubScreen(viewModel = crmViewModel)
                    }
                    composable(AgencyRoute.PROJECTS.route) {
                        ProjectsScreen(viewModel = projectsViewModel)
                    }
                    composable(AgencyRoute.TASKS.route) {
                        TasksScreen(viewModel = tasksViewModel)
                    }
                    composable(AgencyRoute.PEOPLE.route) {
                        PeopleScreen(viewModel = hrViewModel)
                    }
                    composable(AgencyRoute.CALENDAR.route) {
                        CalendarScreen(viewModel = calendarViewModel)
                    }
                    composable(AgencyRoute.PORTAL.route) {
                        ClientPortalScreen(viewModel = portalViewModel)
                    }
                    composable(AgencyRoute.MESSAGES.route) {
                        MessagesScreen(viewModel = messagesViewModel)
                    }
                    composable(AgencyRoute.TEAM.route) {
                        val inviteForm by teamViewModel.inviteForm.collectAsStateWithLifecycle()
                        val usersState by teamViewModel.usersState.collectAsStateWithLifecycle()
                        val invitesState by teamViewModel.invitationsState.collectAsStateWithLifecycle()
                        val auditState by teamViewModel.auditLogsState.collectAsStateWithLifecycle()
                        val actionFeedback by teamViewModel.actionFeedback.collectAsStateWithLifecycle()
                        val actionError by teamViewModel.actionError.collectAsStateWithLifecycle()
                        TeamAdminScreen(
                            currentUserId = currentUserId,
                            currentUserRole = userRole,
                            canManageTeam = teamViewModel.canManageTeam,
                            isOwner = teamViewModel.isOwner,
                            inviteForm = inviteForm,
                            usersState = usersState,
                            invitationsState = invitesState,
                            auditLogsState = auditState,
                            actionFeedback = actionFeedback,
                            actionError = actionError,
                            onEmailChanged = teamViewModel::onEmailChanged,
                            onNameChanged = teamViewModel::onDisplayNameChanged,
                            onRoleChanged = teamViewModel::onRoleChanged,
                            onSendInvite = teamViewModel::sendInvite,
                            onRevokeInvite = teamViewModel::revokeInvite,
                            onChangeRole = teamViewModel::changeRole,
                            onToggleStatus = teamViewModel::toggleUserStatus
                        )
                    }
                    composable(AgencyRoute.ADVISOR.route) {
                        val promptInput by advisorViewModel.promptInput.collectAsStateWithLifecycle()
                        val genState by advisorViewModel.genState.collectAsStateWithLifecycle()
                        val sessionsState by advisorViewModel.sessionsState.collectAsStateWithLifecycle()
                        AiAdvisorScreen(
                            promptInput = promptInput,
                            genState = genState,
                            sessionsState = sessionsState,
                            onPromptChange = advisorViewModel::onPromptChanged,
                            onSubmit = advisorViewModel::submitPrompt,
                            onDeleteSession = advisorViewModel::deleteSession
                        )
                    }
                    composable(AgencyRoute.AGENCY_SETTINGS.route) {
                        val settingsState by agencySettingsViewModel.state.collectAsStateWithLifecycle()
                        AgencySettingsScreen(
                            currentUserRole = userRole,
                            uiState = settingsState,
                            canEditGeneral = agencySettingsViewModel.canEditGeneral,
                            canEditFinance = agencySettingsViewModel.canEditFinance,
                            canEditSecurity = agencySettingsViewModel.canEditSecurity,
                            onUpdateGeneral = agencySettingsViewModel::updateGeneral,
                            onUpdateFinance = agencySettingsViewModel::updateFinance,
                            onUpdateSecurity = agencySettingsViewModel::updateSecurity,
                            onSaveGeneral = agencySettingsViewModel::saveGeneral,
                            onSaveFinance = agencySettingsViewModel::saveFinance,
                            onSaveSecurity = agencySettingsViewModel::saveSecurity
                        )
                    }
                    composable(AgencyRoute.SERVER.route) {
                        ServerSetupScreen(
                            uiState = uiState,
                            savedUrl = preferences.apiBaseUrl,
                            onUrlChange = onUrlChange,
                            onSaveAndTest = onSaveAndTest,
                            onRunHealthCheck = onRunHealthCheck,
                            onClearUrl = onClearUrl
                        )
                    }
                    composable(AgencyRoute.ACCESS.route) {
                        AccessMatrixScreen(
                            selectedRoleCode = uiState.selectedRoleFilter,
                            onSelectRole = onSelectRoleFilter
                        )
                    }
                    composable(AgencyRoute.SETTINGS.route) {
                        SettingsScreen(
                            preferences = preferences,
                            userEmail = userEmail,
                            userRole = userRole,
                            backendAuthResult = backendAuthResult,
                            sessionTimeoutMinutes = sessionTimeoutMinutes,
                            remainingMinutes = remainingMinutes,
                            requireMfaForAdmins = requireMfaForAdmins,
                            mfaFactors = mfaFactors,
                            onRefreshMfa = onRefreshMfa,
                            onRemoveMfaFactor = onRemoveMfaFactor,
                            onOpenAgencySettings = { navigateTo(AgencyRoute.AGENCY_SETTINGS) },
                            onOpenTeamAdmin = { navigateTo(AgencyRoute.TEAM) },
                            onLanguageChange = onLanguageChange,
                            onThemeChange = onThemeChange,
                            onSignOut = onSignOut
                        )
                    }
                }
            }
        }

        if (isExpanded) {
            PermanentNavigationDrawer(
                drawerContent = {
                    PermanentDrawerSheet(
                        modifier = Modifier.width(268.dp),
                        drawerContainerColor = MaterialTheme.colorScheme.surface
                    ) {
                        DrawerContent(
                            currentRoute = currentDestination?.route,
                            userEmail = userEmail,
                            userRole = userRole,
                            onNavigate = navigateTo,
                            onSignOut = onSignOut
                        )
                    }
                },
                content = mainScaffold
            )
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(
                        modifier = Modifier.width(288.dp),
                        drawerContainerColor = MaterialTheme.colorScheme.surface
                    ) {
                        DrawerContent(
                            currentRoute = currentDestination?.route,
                            userEmail = userEmail,
                            userRole = userRole,
                            onNavigate = navigateTo,
                            onSignOut = {
                                scope.launch { drawerState.close() }
                                onSignOut()
                            }
                        )
                    }
                },
                content = mainScaffold
            )
        }
    }
}

@Composable
private fun DrawerContent(
    currentRoute: String?,
    userEmail: String?,
    userRole: String?,
    onNavigate: (AgencyRoute) -> Unit,
    onSignOut: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxHeight()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Image(
                painter = painterResource(R.drawable.ic_agencyos_mark_1798374697146),
                contentDescription = stringResource(R.string.app_name),
                modifier = Modifier.size(36.dp).clip(RoundedCornerShape(9.dp))
            )
            Column {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.phase_badge),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        AgencyRoute.entries.forEach { dest ->
            val selected = currentRoute == dest.route
            NavigationDrawerItem(
                label = { Text(stringResource(dest.labelRes)) },
                selected = selected,
                onClick = { onNavigate(dest) },
                icon = {
                    Icon(
                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                        contentDescription = null
                    )
                },
                modifier = Modifier
                    .padding(NavigationDrawerItemDefaults.ItemPadding)
                    .testTag("drawer_${dest.testTag}")
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 12.dp),
            color = MaterialTheme.colorScheme.outlineVariant
        )
        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = stringResource(R.string.nav_upcoming_label),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp)
        )
        Spacer(modifier = Modifier.height(4.dp))
        RoleCatalog.upcomingModules.forEach { modRes ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.LockClock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(modRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 12.dp),
            color = MaterialTheme.colorScheme.outlineVariant
        )
        Spacer(modifier = Modifier.height(12.dp))

        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (!userEmail.isNullOrBlank()) {
                Text(
                    text = userEmail,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!userRole.isNullOrBlank()) {
                Text(
                    text = stringResource(R.string.auth_role_badge, userRole),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            OutlinedButton(
                onClick = onSignOut,
                modifier = Modifier.fillMaxWidth().testTag("drawer_sign_out_button")
            ) {
                Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.auth_sign_out))
            }
        }
    }
}
