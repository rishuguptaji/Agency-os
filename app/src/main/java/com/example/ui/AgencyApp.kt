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
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SpaceDashboard
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.Work
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.LockClock
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SpaceDashboard
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.Work
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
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
import com.example.data.firestore.TaskStatus
import com.example.data.firestore.UserProfileDoc
import com.example.data.firestore.isTaskOverdue
import com.example.data.firestore.todayIsoDateIst
import com.example.data.preferences.AppLanguage
import com.example.data.preferences.ClientPreferences
import com.example.data.preferences.ThemeMode
import com.example.data.remote.BackendAuthResult
import com.example.domain.model.RoleCatalog
import com.example.ui.components.LanguageQuickToggle
import com.example.ui.screens.DashboardMetrics
import com.example.ui.screens.TeamWorkloadItem
import com.example.ui.screens.AccessMatrixScreen
import com.example.ui.screens.AgencySettingsScreen
import com.example.ui.screens.AiAdvisorScreen
import com.example.ui.screens.CalendarScreen
import com.example.ui.screens.ClientPortalScreen
import com.example.ui.screens.CrmHubScreen
import com.example.ui.screens.DocumentsScreen
import com.example.ui.screens.FinanceMetricsScreen
import com.example.ui.screens.MessagesScreen
import com.example.ui.screens.NotificationsScreen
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
import com.example.ui.state.CrmListState
import com.example.ui.state.CrmViewModel
import com.example.ui.state.DocumentsViewModel
import com.example.ui.state.HrViewModel
import com.example.ui.state.MessagesViewModel
import com.example.ui.state.NotificationsViewModel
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
    FINANCE(
        route = "finance",
        labelRes = R.string.nav_finance,
        selectedIcon = Icons.Filled.AccountBalanceWallet,
        unselectedIcon = Icons.Outlined.AccountBalanceWallet,
        testTag = "nav_finance",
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
    DOCUMENTS(
        route = "documents",
        labelRes = R.string.nav_documents,
        selectedIcon = Icons.Filled.FolderCopy,
        unselectedIcon = Icons.Outlined.FolderCopy,
        testTag = "nav_documents",
        showInBottomBar = false
    ),
    NOTIFICATIONS(
        route = "notifications",
        labelRes = R.string.nav_notifications,
        selectedIcon = Icons.Filled.Notifications,
        unselectedIcon = Icons.Outlined.Notifications,
        testTag = "nav_notifications",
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

internal fun isRouteVisibleForRole(route: AgencyRoute, role: String): Boolean = when (route) {
    AgencyRoute.OVERVIEW -> role != "client"
    AgencyRoute.CRM -> role in setOf("owner", "administrator", "project_manager", "employee")
    AgencyRoute.PROJECTS -> role != "client"
    AgencyRoute.TASKS -> true
    AgencyRoute.PEOPLE -> role != "client"
    AgencyRoute.CALENDAR -> role != "client"
    AgencyRoute.PORTAL -> role in setOf("owner", "administrator", "project_manager", "accountant", "client")
    AgencyRoute.FINANCE -> role in setOf("owner", "administrator", "accountant", "project_manager")
    AgencyRoute.MESSAGES -> true
    AgencyRoute.DOCUMENTS -> true
    AgencyRoute.NOTIFICATIONS -> true
    AgencyRoute.TEAM -> role in setOf("owner", "administrator")
    AgencyRoute.ADVISOR -> role in setOf("owner", "administrator", "project_manager", "accountant")
    AgencyRoute.AGENCY_SETTINGS -> role in setOf("owner", "administrator", "accountant")
    AgencyRoute.SERVER -> role in setOf("owner", "administrator")
    AgencyRoute.ACCESS -> role in setOf("owner", "administrator")
    AgencyRoute.SETTINGS -> true
}

internal fun bottomBarRoutesForRole(role: String): List<AgencyRoute> = when (role) {
    "client" -> listOf(
        AgencyRoute.PORTAL,
        AgencyRoute.TASKS,
        AgencyRoute.MESSAGES,
        AgencyRoute.SETTINGS
    )
    "team_leader", "employee" -> listOf(
        AgencyRoute.OVERVIEW,
        AgencyRoute.TASKS,
        AgencyRoute.CALENDAR,
        AgencyRoute.MESSAGES,
        AgencyRoute.SETTINGS
    )
    else -> listOf(
        AgencyRoute.OVERVIEW,
        AgencyRoute.TASKS,
        AgencyRoute.PEOPLE,
        AgencyRoute.MESSAGES,
        AgencyRoute.SETTINGS
    )
}

internal fun startRouteForRole(role: String): AgencyRoute =
    if (role == "client") AgencyRoute.PORTAL else AgencyRoute.OVERVIEW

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
    documentsViewModel: DocumentsViewModel,
    notificationsViewModel: NotificationsViewModel,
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
    val visibleDrawerRoutes = remember(userRole) {
        AgencyRoute.entries.filter { isRouteVisibleForRole(it, userRole) }
    }
    val bottomBarRoutes = remember(userRole) {
        bottomBarRoutesForRole(userRole)
    }
    val startDestination = remember(userRole) {
        startRouteForRole(userRole).route
    }

    val resolvedFeedback = feedbackMessageRes?.let { stringResource(it) }
    LaunchedEffect(feedbackMessageRes, resolvedFeedback) {
        if (resolvedFeedback != null) {
            snackbarHostState.showSnackbar(resolvedFeedback)
            onClearFeedback()
        }
    }

    val navigateTo: (AgencyRoute) -> Unit = { target ->
        if (isRouteVisibleForRole(target, userRole)) {
            navController.navigate(target.route) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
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
                            val unreadNotifCount by notificationsViewModel.unreadCount.collectAsStateWithLifecycle()
                            IconButton(
                                onClick = { navigateTo(AgencyRoute.NOTIFICATIONS) },
                                modifier = Modifier.testTag("topbar_notifications_button")
                            ) {
                                BadgedBox(
                                    badge = {
                                        if (unreadNotifCount > 0) {
                                            Badge {
                                                Text(if (unreadNotifCount > 99) "99+" else unreadNotifCount.toString())
                                            }
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Notifications,
                                        contentDescription = stringResource(R.string.nav_notifications)
                                    )
                                }
                            }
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
                            bottomBarRoutes.forEach { dest ->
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
                    startDestination = startDestination,
                    modifier = Modifier.fillMaxSize().padding(innerPadding)
                ) {
                    composable(AgencyRoute.OVERVIEW.route) {
                        val leadsState by crmViewModel.leadsState.collectAsStateWithLifecycle()
                        val projectsState by projectsViewModel.projectsState.collectAsStateWithLifecycle()
                        val dashboardDeliverables by projectsViewModel.dashboardDeliverables.collectAsStateWithLifecycle()
                        val dashboardMilestones by projectsViewModel.dashboardMilestones.collectAsStateWithLifecycle()
                        val tasksState by tasksViewModel.tasksState.collectAsStateWithLifecycle()
                        val employeesState by hrViewModel.employeesState.collectAsStateWithLifecycle()
                        val attendanceState by hrViewModel.attendanceState.collectAsStateWithLifecycle()
                        val leaveState by hrViewModel.leaveState.collectAsStateWithLifecycle()
                        val invoices by portalViewModel.invoices.collectAsStateWithLifecycle()
                        val conversations by messagesViewModel.conversations.collectAsStateWithLifecycle()
                        val unreadThreads by messagesViewModel.unreadThreadCount.collectAsStateWithLifecycle()

                        val metrics = remember(
                            leadsState, projectsState, dashboardDeliverables, dashboardMilestones,
                            tasksState, employeesState, attendanceState, leaveState, invoices,
                            conversations, unreadThreads
                        ) {
                            val today = todayIsoDateIst()
                            val leads = (leadsState as? CrmListState.Ready)?.items.orEmpty().filterNot { it.isArchived }
                            val projects = (projectsState as? CrmListState.Ready)?.items.orEmpty().filterNot { it.isArchived }
                            val tasks = (tasksState as? CrmListState.Ready)?.items.orEmpty().filterNot { it.isArchived }
                            val employees = (employeesState as? CrmListState.Ready)?.items.orEmpty().filterNot { it.isArchived }
                            val attendance = (attendanceState as? CrmListState.Ready)?.items.orEmpty()
                            val leaves = (leaveState as? CrmListState.Ready)?.items.orEmpty()

                            val activeLeads = leads.filter { it.stage != "won" && it.stage != "lost" }
                            val activeProjects = projects.filter { it.status != "completed" && it.status != "cancelled" }
                            val openTasks = tasks.filter {
                                val st = TaskStatus.fromWire(it.status)
                                st != TaskStatus.COMPLETED && st != TaskStatus.CANCELLED
                            }
                            val doneTasks = tasks.count { TaskStatus.fromWire(it.status) == TaskStatus.COMPLETED }
                            val overdueTasks = tasks.count { isTaskOverdue(it.deadline, it.status, today) }
                            val todayAtt = attendance.filter { it.workDate == today }
                            val validInvoices = invoices.filter { it.status != "cancelled" && it.status != "draft" }
                            val totalInvoiced = validInvoices.sumOf { it.totalPaise }
                            val totalCollected = validInvoices.sumOf { it.paidPaise }
                            val totalUnpaid = (totalInvoiced - totalCollected).coerceAtLeast(0L)
                            val overdueInvoices = validInvoices.count {
                                it.dueDate.isNotBlank() && it.dueDate < today && it.paidPaise < it.totalPaise
                            }

                            val teamWorkload = employees
                                .filter { it.userUid.isNotBlank() }
                                .map { emp ->
                                    val empTasks = tasks.filter { emp.userUid in it.assigneeUids }
                                    val empActive = empTasks.count {
                                        val st = TaskStatus.fromWire(it.status)
                                        st != TaskStatus.COMPLETED && st != TaskStatus.CANCELLED
                                    }
                                    val empOverdue = empTasks.count { isTaskOverdue(it.deadline, it.status, today) }
                                    val empProjects = activeProjects.count {
                                        it.managerUid == emp.userUid || emp.userUid in it.teamMemberUids
                                    }
                                    val loggedMins = empTasks.sumOf { it.totalMinutesLogged.coerceAtLeast(0L) }
                                    val sub = listOf(emp.designation, emp.department)
                                        .filter { it.isNotBlank() }
                                        .joinToString(" · ")
                                    TeamWorkloadItem(
                                        userUid = emp.userUid,
                                        name = emp.fullName.ifBlank { emp.email },
                                        subtitle = sub,
                                        activeTasks = empActive,
                                        overdueTasks = empOverdue,
                                        activeProjects = empProjects,
                                        loggedMinutes = loggedMins
                                    )
                                }

                            DashboardMetrics(
                                activeLeads = activeLeads.size,
                                wonLeads = leads.count { it.stage == "won" },
                                pipelineValuePaise = activeLeads.sumOf { it.estimatedValuePaise },
                                stageCounts = leads.groupingBy { it.stage }.eachCount().entries.sortedByDescending { it.value }.map { it.key to it.value },
                                activeProjects = activeProjects.size,
                                avgProjectProgress = if (activeProjects.isNotEmpty()) {
                                    (activeProjects.sumOf { it.progressPercent } / activeProjects.size).toInt()
                                } else 0,
                                projectStatusCounts = projects.groupingBy { it.status }.eachCount().entries.sortedByDescending { it.value }.map { it.key to it.value },
                                openTasks = openTasks.size,
                                doneTasks = doneTasks,
                                overdueTasks = overdueTasks,
                                todayPresent = todayAtt.size,
                                todayLate = todayAtt.count { it.isLate },
                                pendingLeaves = leaves.count { it.status == "pending" },
                                totalInvoicedPaise = totalInvoiced,
                                totalCollectedPaise = totalCollected,
                                totalUnpaidPaise = totalUnpaid,
                                overdueInvoices = overdueInvoices,
                                totalThreads = conversations.size,
                                unreadThreads = unreadThreads,
                                activeDeliverables = dashboardDeliverables,
                                agencyMilestones = dashboardMilestones,
                                teamWorkload = teamWorkload
                            )
                        }

                        OverviewScreen(
                            userEmail = userEmail,
                            userRole = userRole,
                            metrics = metrics,
                            canSeeCrm = isRouteVisibleForRole(AgencyRoute.CRM, userRole),
                            canSeeProjects = isRouteVisibleForRole(AgencyRoute.PROJECTS, userRole),
                            canSeeTasks = isRouteVisibleForRole(AgencyRoute.TASKS, userRole),
                            canSeePeople = isRouteVisibleForRole(AgencyRoute.PEOPLE, userRole),
                            canSeeBilling = portalViewModel.canViewBilling,
                            canSeePortal = isRouteVisibleForRole(AgencyRoute.PORTAL, userRole),
                            canSeeFinance = isRouteVisibleForRole(AgencyRoute.FINANCE, userRole),
                            canSeeAdvisor = isRouteVisibleForRole(AgencyRoute.ADVISOR, userRole),
                            onOpenCrm = { navigateTo(AgencyRoute.CRM) },
                            onOpenProjects = { navigateTo(AgencyRoute.PROJECTS) },
                            onOpenTasks = { navigateTo(AgencyRoute.TASKS) },
                            onOpenPeople = { navigateTo(AgencyRoute.PEOPLE) },
                            onOpenPortal = { navigateTo(AgencyRoute.PORTAL) },
                            onOpenFinance = { navigateTo(AgencyRoute.FINANCE) },
                            onOpenMessages = { navigateTo(AgencyRoute.MESSAGES) },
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
                    composable(AgencyRoute.FINANCE.route) {
                        val projectsState by projectsViewModel.projectsState.collectAsStateWithLifecycle()
                        val projectBudgets by projectsViewModel.projectBudgets.collectAsStateWithLifecycle()
                        val tasksState by tasksViewModel.tasksState.collectAsStateWithLifecycle()
                        val invoices by portalViewModel.invoices.collectAsStateWithLifecycle()
                        FinanceMetricsScreen(
                            projects = (projectsState as? CrmListState.Ready)?.items.orEmpty(),
                            projectBudgets = projectBudgets,
                            tasks = (tasksState as? CrmListState.Ready)?.items.orEmpty(),
                            invoices = invoices,
                            canViewInvoices = portalViewModel.canManageBilling
                        )
                    }
                    composable(AgencyRoute.MESSAGES.route) {
                        MessagesScreen(viewModel = messagesViewModel)
                    }
                    composable(AgencyRoute.DOCUMENTS.route) {
                        DocumentsScreen(viewModel = documentsViewModel)
                    }
                    composable(AgencyRoute.NOTIFICATIONS.route) {
                        NotificationsScreen(viewModel = notificationsViewModel)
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
                            healthResult = uiState.healthResult,
                            sessionTimeoutMinutes = sessionTimeoutMinutes,
                            remainingMinutes = remainingMinutes,
                            requireMfaForAdmins = requireMfaForAdmins,
                            mfaFactors = mfaFactors,
                            onRefreshMfa = onRefreshMfa,
                            onRemoveMfaFactor = onRemoveMfaFactor,
                            onOpenAgencySettings = { navigateTo(AgencyRoute.AGENCY_SETTINGS) },
                            onOpenTeamAdmin = { navigateTo(AgencyRoute.TEAM) },
                            onConfigureServer = { navigateTo(AgencyRoute.SERVER) },
                            onViewAccessMatrix = { navigateTo(AgencyRoute.ACCESS) },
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
                            routes = visibleDrawerRoutes,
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
                            routes = visibleDrawerRoutes,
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
    routes: List<AgencyRoute>,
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

        routes.forEach { dest ->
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

        if ((userRole == "owner" || userRole == "administrator") && RoleCatalog.upcomingModules.isNotEmpty()) {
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
