package com.example.ui.state

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.preferences.AppLanguage
import com.example.data.preferences.ClientPreferences
import com.example.data.preferences.ClientPreferencesRepository
import com.example.data.preferences.ThemeMode
import com.example.data.remote.AgencyHealthService
import com.example.data.remote.HealthCheckResult
import com.example.data.remote.UrlValidator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ServerFormState(
    val urlInput: String = "",
    val urlErrorRes: Int? = null,
    val healthResult: HealthCheckResult = HealthCheckResult.NotConfigured,
    val selectedRoleFilter: String? = null
)

class MainViewModel(
    application: Application
) : AndroidViewModel(application) {
    private val prefsRepo = ClientPreferencesRepository(application)
    private val healthService = AgencyHealthService()

    val preferences: StateFlow<ClientPreferences> = prefsRepo.preferencesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ClientPreferences()
        )

    private val _uiState = MutableStateFlow(ServerFormState())
    val uiState: StateFlow<ServerFormState> = _uiState.asStateFlow()

    private val _feedbackMessageRes = MutableStateFlow<Int?>(null)
    val feedbackMessageRes: StateFlow<Int?> = _feedbackMessageRes.asStateFlow()

    init {
        viewModelScope.launch {
            prefsRepo.preferencesFlow.collect { prefs ->
                if (_uiState.value.urlInput.isEmpty() && prefs.apiBaseUrl.isNotEmpty()) {
                    _uiState.update { it.copy(urlInput = prefs.apiBaseUrl) }
                }
            }
        }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { prefsRepo.setLanguage(language) }
    }

    fun setThemeMode(themeMode: ThemeMode) {
        viewModelScope.launch { prefsRepo.setThemeMode(themeMode) }
    }

    fun onUrlInputChanged(value: String) {
        _uiState.update { it.copy(urlInput = value, urlErrorRes = null) }
    }

    fun selectRoleFilter(roleCode: String?) {
        _uiState.update { it.copy(selectedRoleFilter = roleCode) }
    }

    fun clearFeedback() {
        _feedbackMessageRes.value = null
    }

    fun saveAndTestConnection() {
        val raw = _uiState.value.urlInput
        if (raw.isBlank()) {
            _uiState.update { it.copy(urlErrorRes = R.string.server_url_error_empty) }
            return
        }
        if (!UrlValidator.isValidBaseUrl(raw)) {
            _uiState.update { it.copy(urlErrorRes = R.string.server_url_error_invalid) }
            return
        }
        val normalized = UrlValidator.normalize(raw)
        viewModelScope.launch {
            prefsRepo.setApiBaseUrl(normalized)
            _uiState.update {
                it.copy(
                    urlInput = normalized,
                    urlErrorRes = null,
                    healthResult = HealthCheckResult.Checking
                )
            }
            _feedbackMessageRes.value = R.string.server_toast_saved
            val result = healthService.checkHealth(normalized)
            _uiState.update { it.copy(healthResult = result) }
        }
    }

    fun runHealthCheck() {
        val targetUrl = _uiState.value.urlInput.ifBlank { preferences.value.apiBaseUrl }
        if (targetUrl.isBlank()) {
            _uiState.update {
                it.copy(
                    urlErrorRes = R.string.server_url_error_empty,
                    healthResult = HealthCheckResult.NotConfigured
                )
            }
            return
        }
        if (!UrlValidator.isValidBaseUrl(targetUrl)) {
            _uiState.update { it.copy(urlErrorRes = R.string.server_url_error_invalid) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(urlErrorRes = null, healthResult = HealthCheckResult.Checking) }
            val result = healthService.checkHealth(targetUrl)
            _uiState.update { it.copy(healthResult = result) }
        }
    }

    fun clearSavedServerUrl() {
        viewModelScope.launch {
            prefsRepo.clearApiBaseUrl()
            _uiState.update {
                it.copy(
                    urlInput = "",
                    urlErrorRes = null,
                    healthResult = HealthCheckResult.NotConfigured
                )
            }
            _feedbackMessageRes.value = R.string.server_toast_cleared
        }
    }
}
