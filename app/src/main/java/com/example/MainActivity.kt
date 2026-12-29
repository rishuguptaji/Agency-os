package com.example

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.signOutUser
import com.example.data.firestore.AgencyFirestoreRepository
import com.example.data.firestore.DocumentsFirestoreRepository
import com.example.data.firestore.HrFirestoreRepository
import com.example.data.firestore.NotificationsFirestoreRepository
import com.example.data.firestore.PortalFirestoreRepository
import com.example.data.firestore.TasksFirestoreRepository
import com.example.data.preferences.ThemeMode
import com.example.data.remote.AgencyHealthService
import com.example.firebase.configureAppCheck
import com.example.ui.AgencyApp
import com.example.ui.screens.AccessDeniedScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.state.AccessGateState
import com.example.ui.state.AgencySettingsViewModel
import com.example.ui.state.AiAdvisorViewModel
import com.example.ui.state.CalendarViewModel
import com.example.ui.state.CrmViewModel
import com.example.ui.state.DocumentsViewModel
import com.example.ui.state.HrViewModel
import com.example.ui.state.MainViewModel
import com.example.ui.state.MessagesViewModel
import com.example.ui.state.NotificationsViewModel
import com.example.ui.state.PortalViewModel
import com.example.ui.state.ProjectsViewModel
import com.example.ui.state.SessionViewModel
import com.example.ui.state.TasksViewModel
import com.example.ui.state.TeamAdminViewModel
import com.example.ui.theme.AgencyOSTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()
    private var activeSessionCallback: (() -> Unit)? = null

    override fun onUserInteraction() {
        super.onUserInteraction()
        activeSessionCallback?.invoke()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Must execute before setContent, ViewModels, or any Firebase API call.
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        setContent {
            val preferences by viewModel.preferences.collectAsStateWithLifecycle()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val feedbackMessageRes by viewModel.feedbackMessageRes.collectAsStateWithLifecycle()

            val auth = remember { Firebase.auth }
            var currentUser by remember { mutableStateOf(auth.currentUser) }
            var wasSessionExpired by remember { mutableStateOf(false) }
            val credentialManager = remember { CredentialManager.create(this@MainActivity) }
            val appScope = rememberCoroutineScope()

            DisposableEffect(auth) {
                val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
                    currentUser = firebaseAuth.currentUser
                }
                auth.addAuthStateListener(listener)
                onDispose { auth.removeAuthStateListener(listener) }
            }

            val darkTheme = when (preferences.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            val baseContext = LocalContext.current
            val baseConfig = LocalConfiguration.current
            val (localizedContext, localizedConfig) = remember(
                baseContext,
                baseConfig,
                preferences.language.tag
            ) {
                buildLocalizedContext(baseContext, baseConfig, preferences.language.tag)
            }

            CompositionLocalProvider(
                LocalContext provides localizedContext,
                LocalConfiguration provides localizedConfig
            ) {
                AgencyOSTheme(darkTheme = darkTheme) {
                    val user = currentUser
                    if (user == null) {
                        activeSessionCallback = null
                        AuthScreen(
                            currentLanguage = preferences.language,
                            onLanguageChange = viewModel::setLanguage,
                            onAuthSuccess = {
                                wasSessionExpired = false
                                currentUser = auth.currentUser
                            },
                            sessionExpiredBanner = wasSessionExpired,
                            activityContext = this@MainActivity
                        )
                    } else {
                        val uid = user.uid
                        key(uid) {
                            val firestoreRepo = remember(uid) {
                                AgencyFirestoreRepository(applicationContext)
                            }
                            val healthService = remember(uid) { AgencyHealthService() }

                            val sessionViewModel: SessionViewModel = viewModel(
                                key = "session_$uid",
                                factory = viewModelFactory {
                                    initializer {
                                        SessionViewModel(
                                            userId = uid,
                                            firestoreRepo = firestoreRepo,
                                            healthService = healthService
                                        )
                                    }
                                }
                            )
                            val advisorViewModel: AiAdvisorViewModel = viewModel(
                                key = "advisor_$uid",
                                factory = viewModelFactory {
                                    initializer {
                                        AiAdvisorViewModel(
                                            userId = uid,
                                            firestoreRepo = firestoreRepo
                                        )
                                    }
                                }
                            )

                            DisposableEffect(sessionViewModel) {
                                activeSessionCallback = { sessionViewModel.recordUserActivity() }
                                onDispose { activeSessionCallback = null }
                            }

                            val gateState by sessionViewModel.gateState.collectAsStateWithLifecycle()
                            val sessionExpired by sessionViewModel.sessionExpired.collectAsStateWithLifecycle()
                            val sessionTimeoutMinutes by sessionViewModel.sessionTimeoutMinutes.collectAsStateWithLifecycle()
                            val remainingMinutes by sessionViewModel.remainingMinutes.collectAsStateWithLifecycle()
                            val requireMfaForAdmins by sessionViewModel.requireMfaForAdmins.collectAsStateWithLifecycle()
                            val mfaFactors by sessionViewModel.mfaFactors.collectAsStateWithLifecycle()

                            LaunchedEffect(uid, preferences.apiBaseUrl) {
                                sessionViewModel.verifyAccess(
                                    apiBaseUrl = preferences.apiBaseUrl,
                                    preferredLocale = preferences.language.tag
                                )
                            }

                            LaunchedEffect(sessionExpired) {
                                if (sessionExpired) {
                                    wasSessionExpired = true
                                    signOutUser(credentialManager = credentialManager, scope = appScope)
                                }
                            }

                            val performSignOut: () -> Unit = {
                                wasSessionExpired = false
                                signOutUser(credentialManager = credentialManager, scope = appScope)
                            }

                            when (val gate = gateState) {
                                is AccessGateState.Checking -> {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(MaterialTheme.colorScheme.background)
                                            .safeDrawingPadding(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Card(
                                            shape = MaterialTheme.shapes.large,
                                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(28.dp),
                                                verticalArrangement = Arrangement.spacedBy(14.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                CircularProgressIndicator(modifier = Modifier.size(32.dp))
                                                Text(
                                                    text = stringResource(R.string.auth_checking_access),
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                    }
                                }

                                is AccessGateState.Denied -> {
                                    AccessDeniedScreen(
                                        email = user.email.orEmpty(),
                                        reasonCode = gate.reasonCode,
                                        message = gate.message,
                                        serverUrlInput = uiState.urlInput,
                                        serverUrlErrorRes = uiState.urlErrorRes,
                                        onServerUrlChange = viewModel::onUrlInputChanged,
                                        onSaveServerAndRetry = {
                                            viewModel.saveAndTestConnection()
                                            sessionViewModel.verifyAccess(
                                                apiBaseUrl = uiState.urlInput.ifBlank { preferences.apiBaseUrl },
                                                preferredLocale = preferences.language.tag
                                            )
                                        },
                                        onRetry = {
                                            sessionViewModel.verifyAccess(
                                                apiBaseUrl = preferences.apiBaseUrl,
                                                preferredLocale = preferences.language.tag
                                            )
                                        },
                                        onSignOut = performSignOut
                                    )
                                }

                                is AccessGateState.Error -> {
                                    AccessDeniedScreen(
                                        email = user.email.orEmpty(),
                                        reasonCode = "VERIFICATION_ERROR",
                                        message = gate.message,
                                        serverUrlInput = uiState.urlInput,
                                        serverUrlErrorRes = uiState.urlErrorRes,
                                        onServerUrlChange = viewModel::onUrlInputChanged,
                                        onSaveServerAndRetry = {
                                            viewModel.saveAndTestConnection()
                                            sessionViewModel.verifyAccess(
                                                apiBaseUrl = uiState.urlInput.ifBlank { preferences.apiBaseUrl },
                                                preferredLocale = preferences.language.tag
                                            )
                                        },
                                        onRetry = {
                                            sessionViewModel.verifyAccess(
                                                apiBaseUrl = preferences.apiBaseUrl,
                                                preferredLocale = preferences.language.tag
                                            )
                                        },
                                        onSignOut = performSignOut
                                    )
                                }

                                is AccessGateState.Authorized -> {
                                    val roleKey = gate.profile?.role ?: "client"
                                    key("${uid}_$roleKey") {
                                        val crmViewModel: CrmViewModel = viewModel(
                                            key = "crm_${uid}_$roleKey",
                                            factory = viewModelFactory {
                                                initializer {
                                                    CrmViewModel(
                                                        currentUserId = uid,
                                                        currentUserRole = roleKey,
                                                        currentUserName = gate.profile?.displayName.orEmpty(),
                                                        firestoreRepo = firestoreRepo
                                                    )
                                                }
                                            }
                                        )
                                        val projectsViewModel: ProjectsViewModel = viewModel(
                                            key = "projects_${uid}_$roleKey",
                                            factory = viewModelFactory {
                                                initializer {
                                                    ProjectsViewModel(
                                                        currentUserId = uid,
                                                        currentUserRole = roleKey,
                                                        currentUserName = gate.profile?.displayName.orEmpty(),
                                                        firestoreRepo = firestoreRepo
                                                    )
                                                }
                                            }
                                        )
                                        val tasksRepo = remember(uid) {
                                            TasksFirestoreRepository(applicationContext)
                                        }
                                        val tasksViewModel: TasksViewModel = viewModel(
                                            key = "tasks_${uid}_$roleKey",
                                            factory = viewModelFactory {
                                                initializer {
                                                    TasksViewModel(
                                                        currentUserId = uid,
                                                        currentUserRole = roleKey,
                                                        tasksRepo = tasksRepo,
                                                        agencyRepo = firestoreRepo
                                                    )
                                                }
                                            }
                                        )
                                        val hrRepo = remember(uid) {
                                            HrFirestoreRepository(applicationContext)
                                        }
                                        val hrViewModel: HrViewModel = viewModel(
                                            key = "hr_${uid}_$roleKey",
                                            factory = viewModelFactory {
                                                initializer {
                                                    HrViewModel(
                                                        currentUserId = uid,
                                                        currentUserRole = roleKey,
                                                        currentUserName = gate.profile?.displayName.orEmpty(),
                                                        hrRepo = hrRepo,
                                                        agencyRepo = firestoreRepo,
                                                        tasksRepo = tasksRepo
                                                    )
                                                }
                                            }
                                        )
                                        val calendarViewModel: CalendarViewModel = viewModel(
                                            key = "calendar_${uid}_$roleKey",
                                            factory = viewModelFactory {
                                                initializer {
                                                    CalendarViewModel(
                                                        currentUserId = uid,
                                                        currentUserRole = roleKey,
                                                        hrRepo = hrRepo,
                                                        agencyRepo = firestoreRepo,
                                                        tasksRepo = tasksRepo
                                                    )
                                                }
                                            }
                                        )
                                        val portalRepo = remember(uid) {
                                            PortalFirestoreRepository(applicationContext)
                                        }
                                        val portalViewModel: PortalViewModel = viewModel(
                                            key = "portal_${uid}_$roleKey",
                                            factory = viewModelFactory {
                                                initializer {
                                                    PortalViewModel(
                                                        currentUserId = uid,
                                                        currentUserRole = roleKey,
                                                        portalRepo = portalRepo,
                                                        agencyRepo = firestoreRepo
                                                    )
                                                }
                                            }
                                        )
                                        val messagesViewModel: MessagesViewModel = viewModel(
                                            key = "messages_${uid}_$roleKey",
                                            factory = viewModelFactory {
                                                initializer {
                                                    MessagesViewModel(
                                                        currentUserId = uid,
                                                        currentUserRole = roleKey,
                                                        currentUserName = gate.profile?.displayName.orEmpty(),
                                                        portalRepo = portalRepo,
                                                        agencyRepo = firestoreRepo,
                                                        hrRepo = hrRepo
                                                    )
                                                }
                                            }
                                        )
                                        val docsRepo = remember(uid) {
                                            DocumentsFirestoreRepository(applicationContext)
                                        }
                                        val documentsViewModel: DocumentsViewModel = viewModel(
                                            key = "documents_${uid}_$roleKey",
                                            factory = viewModelFactory {
                                                initializer {
                                                    DocumentsViewModel(
                                                        currentUserId = uid,
                                                        currentUserRole = roleKey,
                                                        docsRepo = docsRepo
                                                    )
                                                }
                                            }
                                        )
                                        val notifRepo = remember(uid) {
                                            NotificationsFirestoreRepository(applicationContext)
                                        }
                                        val notificationsViewModel: NotificationsViewModel = viewModel(
                                            key = "notifications_${uid}_$roleKey",
                                            factory = viewModelFactory {
                                                initializer {
                                                    NotificationsViewModel(
                                                        currentUserId = uid,
                                                        notifRepo = notifRepo
                                                    )
                                                }
                                            }
                                        )
                                        val teamViewModel: TeamAdminViewModel = viewModel(
                                            key = "team_${uid}_$roleKey",
                                            factory = viewModelFactory {
                                                initializer {
                                                    TeamAdminViewModel(
                                                        currentUserId = uid,
                                                        currentUserRole = roleKey,
                                                        firestoreRepo = firestoreRepo
                                                    )
                                                }
                                            }
                                        )
                                        val agencySettingsViewModel: AgencySettingsViewModel = viewModel(
                                            key = "agency_settings_${uid}_$roleKey",
                                            factory = viewModelFactory {
                                                initializer {
                                                    AgencySettingsViewModel(
                                                        currentUserRole = roleKey,
                                                        firestoreRepo = firestoreRepo
                                                    )
                                                }
                                            }
                                        )

                                        AgencyApp(
                                            preferences = preferences,
                                            uiState = uiState,
                                            feedbackMessageRes = feedbackMessageRes,
                                            currentUserId = uid,
                                            userEmail = user.email,
                                            userProfile = gate.profile,
                                            backendAuthResult = gate.backendResult,
                                            sessionTimeoutMinutes = sessionTimeoutMinutes,
                                            remainingMinutes = remainingMinutes,
                                            requireMfaForAdmins = requireMfaForAdmins,
                                            mfaFactors = mfaFactors,
                                            advisorViewModel = advisorViewModel,
                                            crmViewModel = crmViewModel,
                                            projectsViewModel = projectsViewModel,
                                            tasksViewModel = tasksViewModel,
                                            hrViewModel = hrViewModel,
                                            calendarViewModel = calendarViewModel,
                                            portalViewModel = portalViewModel,
                                            messagesViewModel = messagesViewModel,
                                            documentsViewModel = documentsViewModel,
                                            notificationsViewModel = notificationsViewModel,
                                            teamViewModel = teamViewModel,
                                            agencySettingsViewModel = agencySettingsViewModel,
                                            onRefreshMfa = sessionViewModel::refreshMfaFactors,
                                            onRemoveMfaFactor = { factorUid ->
                                                sessionViewModel.removeMfaFactor(factorUid) {}
                                            },
                                            onClearFeedback = viewModel::clearFeedback,
                                            onLanguageChange = { lang ->
                                                viewModel.setLanguage(lang)
                                                sessionViewModel.syncPreferredLocale(lang.tag)
                                            },
                                            onThemeChange = viewModel::setThemeMode,
                                            onUrlChange = viewModel::onUrlInputChanged,
                                            onSaveAndTest = viewModel::saveAndTestConnection,
                                            onRunHealthCheck = viewModel::runHealthCheck,
                                            onClearUrl = viewModel::clearSavedServerUrl,
                                            onSelectRoleFilter = viewModel::selectRoleFilter,
                                            onSignOut = performSignOut
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun buildLocalizedContext(
        base: Context,
        baseConfig: Configuration,
        languageTag: String
    ): Pair<Context, Configuration> {
        val locale = Locale.forLanguageTag(languageTag)
        Locale.setDefault(locale)
        val config = Configuration(baseConfig).apply {
            setLocale(locale)
            setLayoutDirection(locale)
        }
        return base.createConfigurationContext(config) to config
    }
}
