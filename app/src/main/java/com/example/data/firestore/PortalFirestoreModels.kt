package com.example.data.firestore

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp

enum class InvoiceStatus(val wire: String) {
    DRAFT("draft"),
    SENT("sent"),
    PARTIALLY_PAID("partially_paid"),
    PAID("paid"),
    OVERDUE("overdue"),
    CANCELLED("cancelled");

    companion object {
        fun fromWire(value: String?): InvoiceStatus =
            entries.firstOrNull { it.wire == value } ?: DRAFT
    }
}

enum class ConversationKind(val wire: String) {
    INTERNAL("internal"),
    PROJECT("project"),
    CLIENT("client");

    companion object {
        fun fromWire(value: String?): ConversationKind =
            entries.firstOrNull { it.wire == value } ?: CLIENT
    }
}

@Keep
@IgnoreExtraProperties
data class ProjectRequirementDoc(
    @DocumentId val id: String = "",
    val title: String = "",
    val details: String = "",
    val priority: String = "medium",
    val status: String = "open",
    val attachmentUrl: String = "",
    val submittedByUid: String = "",
    val submittedByEmail: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class InvoiceDoc(
    @DocumentId val id: String = "",
    val invoiceNumber: String = "",
    val clientId: String = "",
    val clientUserUid: String = "",
    val clientName: String = "",
    val projectId: String = "",
    val projectName: String = "",
    val status: String = InvoiceStatus.DRAFT.wire,
    val currency: String = "INR",
    val subtotalPaise: Long = 0L,
    val taxPaise: Long = 0L,
    val totalPaise: Long = 0L,
    val paidPaise: Long = 0L,
    val issueDate: String = "",
    val dueDate: String = "",
    val notes: String = "",
    val pdfUrl: String = "",
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PaymentReceiptDoc(
    @DocumentId val id: String = "",
    val receiptNumber: String = "",
    val invoiceId: String = "",
    val invoiceNumber: String = "",
    val clientId: String = "",
    val clientUserUid: String = "",
    val clientName: String = "",
    val amountPaise: Long = 0L,
    val currency: String = "INR",
    val paymentDate: String = "",
    val method: String = "bank_transfer",
    val reference: String = "",
    val notes: String = "",
    val receiptUrl: String = "",
    val recordedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ConversationDoc(
    @DocumentId val id: String = "",
    val kind: String = ConversationKind.CLIENT.wire,
    val title: String = "",
    val projectId: String = "",
    val clientId: String = "",
    val clientUserUid: String = "",
    val participantUids: List<String> = emptyList(),
    val lastMessagePreview: String = "",
    val lastMessageByUid: String = "",
    val lastMessageAt: Timestamp? = null,
    val readByUids: List<String> = emptyList(),
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ConversationMessageDoc(
    @DocumentId val id: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val senderRole: String = "",
    val body: String = "",
    @get:PropertyName("isInternal")
    @field:PropertyName("isInternal")
    val isInternal: Boolean = false,
    val attachmentTitle: String = "",
    val attachmentUrl: String = "",
    val readByUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

fun formatCurrencyPaise(paise: Long, currency: String): String {
    if (currency == "INR") return formatInrFromPaise(paise)
    val sym = when (currency) {
        "USD" -> "$"
        "EUR" -> "€"
        "GBP" -> "£"
        else -> "$currency "
    }
    val whole = paise / 100L
    val frac = (paise % 100L).let { if (it < 0) -it else it }
    return "$sym$whole.${frac.toString().padStart(2, '0')}"
}
