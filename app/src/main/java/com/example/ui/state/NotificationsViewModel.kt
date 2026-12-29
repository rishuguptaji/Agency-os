package com.example.ui.state

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.firestore.NotificationDoc
import com.example.data.firestore.NotificationPreferencesDoc
import com.example.data.firestore.NotificationsFirestoreRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class NotifBanner(
    @StringRes val messageRes: Int? = null,
    val rawMessage: String? = null,
    val isError: Boolean = false
)

class NotificationsViewModel(
    val currentUserId: String,
    private val notifRepo: NotificationsFirestoreRepository
) : ViewModel() {

    private val _unreadOnly = MutableStateFlow(false)
    val unreadOnly: StateFlow<Boolean> = _unreadOnly.asStateFlow()

    private val _banner = MutableStateFlow<NotifBanner?>(null)
    val banner: StateFlow<NotifBanner?> = _banner.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    val notifications: StateFlow<List<NotificationDoc>> =
        notifRepo.observeNotifications(currentUserId)
            .catch { emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val filteredNotifications: StateFlow<List<NotificationDoc>> =
        combine(notifications, _unreadOnly) { list, onlyUnread ->
            if (onlyUnread) list.filterNot { it.isRead } else list
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val unreadCount: StateFlow<Int> =
        notifications.map { list -> list.count { !it.isRead } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val preferences: StateFlow<NotificationPreferencesDoc> =
        notifRepo.observePreferences(currentUserId)
            .catch { emit(NotificationPreferencesDoc()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NotificationPreferencesDoc())

    fun toggleUnreadOnly() {
        _unreadOnly.value = !_unreadOnly.value
    }

    fun clearBanner() {
        _banner.value = null
    }

    fun markRead(notificationId: String) {
        viewModelScope.launch {
            notifRepo.markRead(notificationId)
        }
    }

    fun markAllRead() {
        val unreadIds = notifications.value.filterNot { it.isRead }.map { it.id }
        if (unreadIds.isEmpty()) return
        viewModelScope.launch {
            _isBusy.value = true
            notifRepo.markAllRead(unreadIds)
            _isBusy.value = false
        }
    }

    fun savePreferences(
        inAppEnabled: Boolean,
        emailEnabled: Boolean,
        pushEnabled: Boolean,
        mutedEventTypes: List<String>,
        quietHoursStart: String,
        quietHoursEnd: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = notifRepo.savePreferences(
                userId = currentUserId,
                inAppEnabled = inAppEnabled,
                emailEnabled = emailEnabled,
                pushEnabled = pushEnabled,
                mutedEventTypes = mutedEventTypes,
                quietHoursStart = quietHoursStart,
                quietHoursEnd = quietHoursEnd
            )
            _isBusy.value = false
            _banner.value = res.fold(
                onSuccess = { NotifBanner(messageRes = R.string.notif_pref_saved) },
                onFailure = { NotifBanner(rawMessage = it.localizedMessage, messageRes = R.string.notif_pref_error, isError = true) }
            )
        }
    }
}
