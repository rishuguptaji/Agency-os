package com.example.ui.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.auth.MfaFactorInfo
import com.example.auth.getEnrolledMfaFactors
import com.example.auth.getFreshFirebaseIdToken
import com.example.auth.unenrollMfaFactor
import com.example.data.firestore.AgencyFirestoreRepository
import com.example.data.firestore.UserProfileDoc
import com.example.data.remote.AgencyHealthService
import com.example.data.remote.BackendAuthResult
import com.example.data.remote.BackendUserPayload
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface AccessGateState {
    data object Checking : AccessGateState
    data class Authorized(
        val profile: UserProfileDoc?,
        val backendResult: BackendAuthResult
    ) : AccessGateState
    data class Denied(
        val reasonCode: String,
        val message: String,
        val backendResult: BackendAuthResult
    ) : AccessGateState
    data class Error(val message: String) : AccessGateState
}

class SessionViewModel(
    private val userId: String,
    private val firestoreRepo: AgencyFirestoreRepository,
    private val healthService: AgencyHealthService
) : ViewModel() {

    private val _gateState = MutableStateFlow<AccessGateState>(AccessGateState.Checking)
    val gateState: StateFlow<AccessGateState> = _gateState.asStateFlow()

    private val _sessionTimeoutMinutes = MutableStateFlow(480L)
    val sessionTimeoutMinutes: StateFlow<Long> = _sessionTimeoutMinutes.asStateFlow()

    private val _remainingMinutes = MutableStateFlow(480L)
    val remainingMinutes: StateFlow<Long> = _remainingMinutes.asStateFlow()

    private val _sessionExpired = MutableStateFlow(false)
    val sessionExpired: StateFlow<Boolean> = _sessionExpired.asStateFlow()

    private val _requireMfaForAdmins = MutableStateFlow(false)
    val requireMfaForAdmins: StateFlow<Boolean> = _requireMfaForAdmins.asStateFlow()

    private val _mfaFactors = MutableStateFlow<List<MfaFactorInfo>>(emptyList())
    val mfaFactors: StateFlow<List<MfaFactorInfo>> = _mfaFactors.asStateFlow()

    private var lastActivityMs: Long = System.currentTimeMillis()
    private var profileObserverJob: Job? = null
    private var securityObserverJob: Job? = null
    private var expiryTimerJob: Job? = null
    private var latestBackendResult: BackendAuthResult = BackendAuthResult.NotConfigured

    init {
        refreshMfaFactors()
    }

    fun recordUserActivity() {
        lastActivityMs = System.currentTimeMillis()
    }

    fun refreshMfaFactors() {
        _mfaFactors.value = getEnrolledMfaFactors()
    }

    fun removeMfaFactor(factorUid: String, onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val res = unenrollMfaFactor(factorUid)
            if (res.isSuccess) refreshMfaFactors()
            onResult(res)
        }
    }

    fun verifyAccess(apiBaseUrl: String, preferredLocale: String) {
        viewModelScope.launch {
            _gateState.value = AccessGateState.Checking
            _sessionExpired.value = false
            lastActivityMs = System.currentTimeMillis()
            try {
                // 1. Check existing profile, bootstrap verified owner, or atomically claim pending invite.
                val profileResult = firestoreRepo.fetchOrBootstrapOwnerProfile(preferredLocale)
                val profile = profileResult.getOrNull()

                // 2. Verify Firebase ID token via GET /api/v1/auth/me if backend URL is configured.
                val backendResult = if (apiBaseUrl.isNotBlank()) {
                    val tokenRes = getFreshFirebaseIdToken(forceRefresh = false)
                    val token = tokenRes.getOrNull()
                    if (token != null) {
                        healthService.verifyBackendAuth(apiBaseUrl, token)
                    } else {
                        BackendAuthResult.Error(
                            httpCode = null,
                            message = tokenRes.exceptionOrNull()?.localizedMessage
                                ?: "Unable to fetch Firebase ID token."
                        )
                    }
                } else {
                    BackendAuthResult.NotConfigured
                }
                latestBackendResult = backendResult

                if (backendResult is BackendAuthResult.AccessDenied) {
                    _gateState.value = AccessGateState.Denied(
                        reasonCode = backendResult.code,
                        message = backendResult.message,
                        backendResult = backendResult
                    )
                    return@launch
                }

                if (profile != null && profile.status == "suspended") {
                    _gateState.value = AccessGateState.Denied(
                        reasonCode = "ACCOUNT_DEACTIVATED",
                        message = "Your account has been deactivated by an administrator.",
                        backendResult = backendResult
                    )
                    return@launch
                }

                if (profile != null && profile.status == "active") {
                    _gateState.value = AccessGateState.Authorized(
                        profile = profile,
                        backendResult = backendResult
                    )
                    startLiveGuards()
                    return@launch
                }

                if (backendResult is BackendAuthResult.Verified) {
                    _gateState.value = AccessGateState.Authorized(
                        profile = profileFromBackend(userId, backendResult.user),
                        backendResult = backendResult
                    )
                    startLiveGuards()
                    return@launch
                }

                if (profileResult.isFailure) {
                    _gateState.value = AccessGateState.Error(
                        profileResult.exceptionOrNull()?.localizedMessage
                            ?: "Unable to verify account status."
                    )
                    return@launch
                }

                _gateState.value = AccessGateState.Denied(
                    reasonCode = "NO_PUBLIC_SIGNUP",
                    message = "This Google account is not yet invited to AgencyOS.",
                    backendResult = backendResult
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _gateState.value = AccessGateState.Error(
                    e.localizedMessage ?: "Failed to verify access."
                )
            }
        }
    }

    /** Attaches live Firestore listeners for instant deactivation & dynamic session expiry. */
    private fun startLiveGuards() {
        profileObserverJob?.cancel()
        profileObserverJob = viewModelScope.launch {
            firestoreRepo.observeUserProfile(userId).collect { liveProfile ->
                if (liveProfile != null) {
                    if (liveProfile.status == "suspended") {
                        stopLiveGuards()
                        _gateState.value = AccessGateState.Denied(
                            reasonCode = "ACCOUNT_DEACTIVATED",
                            message = "Your account has been deactivated and access was revoked immediately.",
                            backendResult = latestBackendResult
                        )
                    } else if (liveProfile.status == "active") {
                        _gateState.value = AccessGateState.Authorized(
                            profile = liveProfile,
                            backendResult = latestBackendResult
                        )
                    }
                }
            }
        }

        securityObserverJob?.cancel()
        securityObserverJob = viewModelScope.launch {
            try {
                firestoreRepo.observeSecuritySettings().collect { sec ->
                    if (sec != null) {
                        _sessionTimeoutMinutes.value = sec.sessionTimeoutMinutes.coerceIn(5L, 1440L)
                        _requireMfaForAdmins.value = sec.requireMfaForAdmins
                    }
                }
            } catch (_: Exception) {
                // Keep default safe timeout if user cannot yet read security doc.
            }
        }

        expiryTimerJob?.cancel()
        expiryTimerJob = viewModelScope.launch {
            while (true) {
                val timeoutMs = _sessionTimeoutMinutes.value * 60_000L
                val elapsedMs = System.currentTimeMillis() - lastActivityMs
                val remainMin = ((timeoutMs - elapsedMs) / 60_000L).coerceAtLeast(0L)
                _remainingMinutes.value = remainMin
                if (elapsedMs >= timeoutMs) {
                    _sessionExpired.value = true
                    break
                }
                delay(15_000L)
            }
        }
    }

    private fun stopLiveGuards() {
        securityObserverJob?.cancel()
        expiryTimerJob?.cancel()
    }

    fun syncPreferredLocale(locale: String) {
        viewModelScope.launch {
            firestoreRepo.updatePreferredLocale(locale)
        }
    }

    private fun profileFromBackend(uid: String, payload: BackendUserPayload): UserProfileDoc =
        UserProfileDoc(
            userId = uid,
            email = payload.email,
            displayName = payload.fullName,
            preferredLocale = payload.preferredLocale,
            role = payload.roles.firstOrNull() ?: "client",
            status = "active"
        )
}
