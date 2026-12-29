package com.example.ui.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firestore.AgencyFirestoreRepository
import com.example.data.firestore.AuditLogDoc
import com.example.data.firestore.InvitationDoc
import com.example.data.firestore.UserProfileDoc
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class InviteFormState(
    val email: String = "",
    val displayName: String = "",
    val role: String = "employee",
    val isSubmitting: Boolean = false,
    val error: String? = null,
    val successMessage: String? = null
)

sealed interface AdminListState<out T> {
    data object Loading : AdminListState<Nothing>
    data class Success<T>(val items: List<T>) : AdminListState<T>
    data class Error(val message: String) : AdminListState<Nothing>
}

class TeamAdminViewModel(
    private val currentUserId: String,
    private val currentUserRole: String,
    private val firestoreRepo: AgencyFirestoreRepository
) : ViewModel() {

    private val _inviteForm = MutableStateFlow(InviteFormState())
    val inviteForm: StateFlow<InviteFormState> = _inviteForm.asStateFlow()

    private val _actionFeedback = MutableStateFlow<String?>(null)
    val actionFeedback: StateFlow<String?> = _actionFeedback.asStateFlow()

    private val _actionError = MutableStateFlow<String?>(null)
    val actionError: StateFlow<String?> = _actionError.asStateFlow()

    private val _inviteExpiryDays = MutableStateFlow(7)

    val canManageTeam: Boolean
        get() = currentUserRole == "owner" || currentUserRole == "administrator"

    val isOwner: Boolean
        get() = currentUserRole == "owner"

    val usersState: StateFlow<AdminListState<UserProfileDoc>> = if (canManageTeam) {
        firestoreRepo.observeAllUsers()
            .map<List<UserProfileDoc>, AdminListState<UserProfileDoc>> { AdminListState.Success(it) }
            .catch { emit(AdminListState.Error(it.toUserMessage("Failed to load users."))) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), AdminListState.Loading)
    } else {
        MutableStateFlow(AdminListState.Error("Only Owner or Administrator can manage team accounts."))
    }

    val invitationsState: StateFlow<AdminListState<InvitationDoc>> = if (canManageTeam) {
        firestoreRepo.observeInvitations()
            .map<List<InvitationDoc>, AdminListState<InvitationDoc>> { AdminListState.Success(it) }
            .catch { emit(AdminListState.Error(it.toUserMessage("Failed to load invitations."))) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), AdminListState.Loading)
    } else {
        MutableStateFlow(AdminListState.Error("Only Owner or Administrator can manage invitations."))
    }

    val auditLogsState: StateFlow<AdminListState<AuditLogDoc>> = if (canManageTeam) {
        firestoreRepo.observeAuditLogs(40L)
            .map<List<AuditLogDoc>, AdminListState<AuditLogDoc>> { AdminListState.Success(it) }
            .catch { emit(AdminListState.Error(it.toUserMessage("Failed to load audit logs."))) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), AdminListState.Loading)
    } else {
        MutableStateFlow(AdminListState.Error("Audit logs require Owner or Administrator role."))
    }

    init {
        viewModelScope.launch {
            try {
                firestoreRepo.observeSecuritySettings().collect { sec ->
                    if (sec != null) _inviteExpiryDays.value = sec.inviteExpiryDays.toInt().coerceIn(1, 30)
                }
            } catch (_: Exception) {
            }
        }
    }

    fun onEmailChanged(value: String) = _inviteForm.update { it.copy(email = value, error = null, successMessage = null) }
    fun onDisplayNameChanged(value: String) = _inviteForm.update { it.copy(displayName = value, error = null, successMessage = null) }
    fun onRoleChanged(value: String) = _inviteForm.update { it.copy(role = value, error = null, successMessage = null) }
    fun clearMessages() {
        _actionFeedback.value = null
        _actionError.value = null
    }

    fun sendInvite() {
        val state = _inviteForm.value
        val email = state.email.trim().lowercase()
        val name = state.displayName.trim()
        if (email.isBlank() || !email.contains("@") || !email.contains(".")) {
            _inviteForm.update { it.copy(error = "Enter a valid email address.") }
            return
        }
        if (name.isBlank()) {
            _inviteForm.update { it.copy(error = "Enter the person's full name.") }
            return
        }
        if (state.role == "owner" && !isOwner) {
            _inviteForm.update { it.copy(error = "Only the Owner can invite another Owner.") }
            return
        }
        viewModelScope.launch {
            _inviteForm.update { it.copy(isSubmitting = true, error = null, successMessage = null) }
            val result = firestoreRepo.createInvitation(email, name, state.role, _inviteExpiryDays.value)
            if (result.isSuccess) {
                _inviteForm.value = InviteFormState(successMessage = "Invitation created for $email (${state.role}).")
            } else {
                _inviteForm.update {
                    it.copy(
                        isSubmitting = false,
                        error = result.exceptionOrNull()?.toUserMessage("Failed to create invitation.")
                    )
                }
            }
        }
    }

    fun revokeInvite(invite: InvitationDoc) {
        viewModelScope.launch {
            val res = firestoreRepo.revokeInvitation(invite.id, invite.email)
            if (res.isSuccess) {
                _actionFeedback.value = "Revoked invitation for ${invite.email}."
            } else {
                _actionError.value = res.exceptionOrNull()?.toUserMessage("Unable to revoke invitation.")
            }
        }
    }

    fun changeRole(user: UserProfileDoc, newRole: String) {
        if (user.userId == currentUserId) {
            _actionError.value = "You cannot change your own role."
            return
        }
        if (user.role == newRole) return
        viewModelScope.launch {
            val res = firestoreRepo.updateUserRole(user.userId, user.email, user.role, newRole)
            if (res.isSuccess) {
                _actionFeedback.value = "Updated ${user.email} to $newRole."
            } else {
                _actionError.value = res.exceptionOrNull()?.toUserMessage("Unable to change role.")
            }
        }
    }

    fun toggleUserStatus(user: UserProfileDoc) {
        if (user.userId == currentUserId) {
            _actionError.value = "You cannot deactivate your own account."
            return
        }
        val activate = user.status != "active"
        viewModelScope.launch {
            val res = firestoreRepo.setUserActiveStatus(user.userId, user.email, activate)
            if (res.isSuccess) {
                _actionFeedback.value = if (activate) {
                    "Reactivated ${user.email}."
                } else {
                    "Deactivated ${user.email}. Access is revoked immediately."
                }
            } else {
                _actionError.value = res.exceptionOrNull()?.toUserMessage("Unable to update account status.")
            }
        }
    }

    private fun Throwable.toUserMessage(fallback: String): String {
        if (this is CancellationException) throw this
        val fs = generateSequence(this) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
        return if (fs?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
            "Permission denied by server security rules."
        } else {
            localizedMessage ?: fallback
        }
    }
}
