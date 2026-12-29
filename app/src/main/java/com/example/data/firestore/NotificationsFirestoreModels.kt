package com.example.data.firestore

import androidx.annotation.StringRes
import com.example.R
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.PropertyName

enum class NotificationEventType(
    val wire: String,
    @StringRes val labelRes: Int
) {
    TASK_ASSIGNED("task_assigned", R.string.notif_ev_task_assigned),
    TASK_DUE("task_due", R.string.notif_ev_task_due),
    TASK_OVERDUE("task_overdue", R.string.notif_ev_task_overdue),
    PROJECT_CREATED("project_created", R.string.notif_ev_project_created),
    PROJECT_STATUS_CHANGED("project_status_changed", R.string.notif_ev_project_status_changed),
    CLIENT_MESSAGE("client_message", R.string.notif_ev_client_message),
    CLIENT_APPROVAL("client_approval", R.string.notif_ev_client_approval),
    INVOICE_GENERATED("invoice_generated", R.string.notif_ev_invoice_generated),
    INVOICE_OVERDUE("invoice_overdue", R.string.notif_ev_invoice_overdue),
    PAYMENT_RECEIVED("payment_received", R.string.notif_ev_payment_received),
    LEAVE_REQUESTED("leave_requested", R.string.notif_ev_leave_requested),
    LEAVE_DECIDED("leave_decided", R.string.notif_ev_leave_decided);

    companion object {
        fun fromWire(value: String): NotificationEventType =
            entries.firstOrNull { it.wire == value } ?: TASK_ASSIGNED
    }
}

data class NotificationDoc(
    @DocumentId val id: String = "",
    val recipientUid: String = "",
    val eventType: String = NotificationEventType.TASK_ASSIGNED.wire,
    val title: String = "",
    val body: String = "",
    val entityType: String = "",
    val entityId: String = "",
    val dedupeKey: String = "",
    val inAppStatus: String = "delivered",
    val emailStatus: String = "not_configured",
    val pushStatus: String = "not_configured",
    @get:PropertyName("isRead") @field:PropertyName("isRead") val isRead: Boolean = false,
    val readAt: Timestamp? = null,
    val createdAt: Timestamp? = null
)

data class NotificationPreferencesDoc(
    val inAppEnabled: Boolean = true,
    val emailEnabled: Boolean = false,
    val pushEnabled: Boolean = false,
    val mutedEventTypes: List<String> = emptyList(),
    val quietHoursStart: String = "",
    val quietHoursEnd: String = "",
    val updatedAt: Timestamp? = null
)
