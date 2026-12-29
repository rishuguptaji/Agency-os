package com.example.ui.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firestore.AgencyFinanceSettingsDoc
import com.example.data.firestore.AgencyFirestoreRepository
import com.example.data.firestore.AgencyGeneralSettingsDoc
import com.example.data.firestore.AgencySecuritySettingsDoc
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AgencySettingsUiState(
    val general: AgencyGeneralSettingsDoc = AgencyGeneralSettingsDoc(),
    val finance: AgencyFinanceSettingsDoc = AgencyFinanceSettingsDoc(),
    val security: AgencySecuritySettingsDoc = AgencySecuritySettingsDoc(),
    val financeDenied: Boolean = false,
    val isSavingGeneral: Boolean = false,
    val isSavingFinance: Boolean = false,
    val isSavingSecurity: Boolean = false,
    val feedbackMessage: String? = null,
    val errorMessage: String? = null
)

class AgencySettingsViewModel(
    private val currentUserRole: String,
    private val firestoreRepo: AgencyFirestoreRepository
) : ViewModel() {

    val canEditGeneral: Boolean
        get() = currentUserRole == "owner" || currentUserRole == "administrator"

    val canEditFinance: Boolean
        get() = currentUserRole == "owner" || currentUserRole == "accountant"

    val canEditSecurity: Boolean
        get() = currentUserRole == "owner"

    private val _state = MutableStateFlow(AgencySettingsUiState())
    val state: StateFlow<AgencySettingsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                firestoreRepo.observeGeneralSettings().collect { doc ->
                    if (doc != null) _state.update { it.copy(general = doc) }
                }
            } catch (_: Exception) {
            }
        }
        if (canEditFinance) {
            viewModelScope.launch {
                try {
                    firestoreRepo.observeFinanceSettings().collect { doc ->
                        if (doc != null) _state.update { it.copy(finance = doc, financeDenied = false) }
                    }
                } catch (e: Exception) {
                    val denied = e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
                    if (denied) _state.update { it.copy(financeDenied = true) }
                }
            }
        } else {
            _state.update { it.copy(financeDenied = true) }
        }
        viewModelScope.launch {
            try {
                firestoreRepo.observeSecuritySettings().collect { doc ->
                    if (doc != null) _state.update { it.copy(security = doc) }
                }
            } catch (_: Exception) {
            }
        }
    }

    fun clearBanner() = _state.update { it.copy(feedbackMessage = null, errorMessage = null) }

    fun updateGeneral(transform: (AgencyGeneralSettingsDoc) -> AgencyGeneralSettingsDoc) =
        _state.update { it.copy(general = transform(it.general), feedbackMessage = null, errorMessage = null) }

    fun updateFinance(transform: (AgencyFinanceSettingsDoc) -> AgencyFinanceSettingsDoc) =
        _state.update { it.copy(finance = transform(it.finance), feedbackMessage = null, errorMessage = null) }

    fun updateSecurity(transform: (AgencySecuritySettingsDoc) -> AgencySecuritySettingsDoc) =
        _state.update { it.copy(security = transform(it.security), feedbackMessage = null, errorMessage = null) }

    fun saveGeneral() {
        val g = _state.value.general
        if (g.agencyName.isBlank()) {
            _state.update { it.copy(errorMessage = "Agency name is required.") }
            return
        }
        if (!Regex("^\\d{2}$").matches(g.stateCode.trim())) {
            _state.update { it.copy(errorMessage = "State code must be a 2-digit GST code (e.g. 27).") }
            return
        }
        if (g.logoUrl.isNotBlank() && !g.logoUrl.trim().startsWith("https://")) {
            _state.update { it.copy(errorMessage = "Logo URL must start with https://.") }
            return
        }
        if (g.website.isNotBlank() && !g.website.trim().startsWith("https://")) {
            _state.update { it.copy(errorMessage = "Website URL must start with https://.") }
            return
        }
        if (g.workingDays.isEmpty()) {
            _state.update { it.copy(errorMessage = "Select at least one working day.") }
            return
        }
        val timeRegex = Regex("^([01][0-9]|2[0-3]):[0-5][0-9]$")
        if (!timeRegex.matches(g.workStartTime.trim()) || !timeRegex.matches(g.workEndTime.trim())) {
            _state.update { it.copy(errorMessage = "Working hours must use HH:mm format (e.g. 09:30).") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isSavingGeneral = true, errorMessage = null, feedbackMessage = null) }
            val res = firestoreRepo.saveGeneralSettings(g)
            _state.update {
                it.copy(
                    isSavingGeneral = false,
                    feedbackMessage = if (res.isSuccess) "Agency profile saved." else null,
                    errorMessage = res.exceptionOrNull()?.toSafeMessage("Failed to save agency settings.")
                )
            }
        }
    }

    fun saveFinance() {
        val f = _state.value.finance
        if (f.invoicePrefix.isBlank() || f.invoicePrefix.length > 12) {
            _state.update { it.copy(errorMessage = "Invoice prefix must be 1–12 characters.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isSavingFinance = true, errorMessage = null, feedbackMessage = null) }
            val res = firestoreRepo.saveFinanceSettings(f)
            _state.update {
                it.copy(
                    isSavingFinance = false,
                    feedbackMessage = if (res.isSuccess) "Financial settings saved." else null,
                    errorMessage = res.exceptionOrNull()?.toSafeMessage("Failed to save financial settings.")
                )
            }
        }
    }

    fun saveSecurity() {
        val s = _state.value.security
        viewModelScope.launch {
            _state.update { it.copy(isSavingSecurity = true, errorMessage = null, feedbackMessage = null) }
            val res = firestoreRepo.saveSecuritySettings(s)
            _state.update {
                it.copy(
                    isSavingSecurity = false,
                    feedbackMessage = if (res.isSuccess) "Security settings saved." else null,
                    errorMessage = res.exceptionOrNull()?.toSafeMessage("Failed to save security settings.")
                )
            }
        }
    }

    private fun Throwable.toSafeMessage(fallback: String): String {
        if (this is CancellationException) throw this
        val fs = generateSequence(this) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
        return if (fs?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
            "Rejected by server security rules."
        } else {
            localizedMessage ?: fallback
        }
    }
}
