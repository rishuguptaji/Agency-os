package com.example.data.firestore

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfileDoc(
    val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val preferredLocale: String = "en",
    val role: String = "client",
    val status: String = "invited",
    val inviteId: String = "",
    val invitedByUid: String = "",
    val deactivatedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class InvitationDoc(
    @DocumentId val id: String = "",
    val email: String = "",
    val displayName: String = "",
    val role: String = "employee",
    val status: String = "pending",
    val invitedByUid: String = "",
    val invitedByEmail: String = "",
    val acceptedByUid: String = "",
    val expiresAt: Timestamp? = null,
    val acceptedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AiSessionDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val prompt: String = "",
    val response: String = "",
    val modelName: String = "gemini-4-carbon",
    val thinkingLevel: String = "HIGH",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AgencyGeneralSettingsDoc(
    val agencyName: String = "AgencyOS",
    val logoUrl: String = "",
    val address: String = "",
    val stateName: String = "",
    val stateCode: String = "27",
    val contactEmail: String = "",
    val contactPhone: String = "",
    val website: String = "",
    val timezone: String = "Asia/Kolkata",
    val defaultLanguage: String = "en",
    val workingDays: List<String> = listOf("MON", "TUE", "WED", "THU", "FRI"),
    val workStartTime: String = "09:30",
    val workEndTime: String = "18:30",
    val updatedByUid: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AgencyFinanceSettingsDoc(
    val currency: String = "INR",
    val gstin: String = "",
    val invoicePrefix: String = "AOS",
    val fiscalYearStartMonth: Long = 4L,
    val defaultGstRateBps: Long = 1800L,
    val paymentTermsDays: Long = 30L,
    val bankDetailsNote: String = "",
    val updatedByUid: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AgencySecuritySettingsDoc(
    val sessionTimeoutMinutes: Long = 480L,
    val requireMfaForAdmins: Boolean = false,
    val passwordMinLength: Long = 10L,
    val inviteExpiryDays: Long = 7L,
    val enforceVerifiedEmail: Boolean = true,
    val updatedByUid: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AuditLogDoc(
    @DocumentId val id: String = "",
    val actorUid: String = "",
    val actorEmail: String = "",
    val action: String = "",
    val targetType: String = "",
    val targetId: String = "",
    val summary: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

// ------------------------------------------------------------------
// Phase 2: Leads, Pipeline Stages, Clients, Timeline, Documents
// ------------------------------------------------------------------
enum class LeadStage(val wire: String) {
    NEW("new"),
    CONTACTED("contacted"),
    QUALIFIED("qualified"),
    PROPOSAL_SENT("proposal_sent"),
    NEGOTIATION("negotiation"),
    WON("won"),
    LOST("lost");

    val isClosed: Boolean get() = this == WON || this == LOST

    companion object {
        val pipelineOrder: List<LeadStage> = entries.toList()
        fun fromWire(value: String): LeadStage =
            entries.firstOrNull { it.wire == value.trim().lowercase() } ?: NEW
    }
}

@Keep
@IgnoreExtraProperties
data class LeadDoc(
    @DocumentId val id: String = "",
    val name: String = "",
    val company: String = "",
    val phone: String = "",
    val email: String = "",
    val source: String = "",
    val service: String = "",
    val estimatedValuePaise: Long = 0L,
    val assigneeUid: String = "",
    val assigneeName: String = "",
    val followUpDate: String = "",
    val notes: String = "",
    val stage: String = LeadStage.NEW.wire,
    val lostReason: String = "",
    val convertedClientId: String = "",
    val convertedAt: Timestamp? = null,
    val isArchived: Boolean = false,
    val archivedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ClientDoc(
    @DocumentId val id: String = "",
    val clientCode: String = "",
    val name: String = "",
    val company: String = "",
    val email: String = "",
    val phone: String = "",
    val address: String = "",
    val state: String = "",
    val gstin: String = "",
    val category: String = "",
    val accountManagerUid: String = "",
    val accountManagerName: String = "",
    val clientUserUid: String = "",
    val status: String = "active",
    val notes: String = "",
    val sourceLeadId: String = "",
    val isArchived: Boolean = false,
    val archivedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CrmActivityDoc(
    @DocumentId val id: String = "",
    val actorUid: String = "",
    val actorEmail: String = "",
    val type: String = "note",
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ClientDocumentMetaDoc(
    @DocumentId val id: String = "",
    val title: String = "",
    val category: String = "Agreement",
    val url: String = "",
    val uploadedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class LeadConversionOutcome(
    val clientId: String,
    val clientCode: String,
    val reusedExisting: Boolean,
    val alreadyConverted: Boolean
)

/**
 * Formats integer paise into Indian-grouped INR string without floating-point rounding.
 */
fun formatInrFromPaise(paise: Long): String {
    val negative = paise < 0L
    val abs = if (negative) -paise else paise
    val rupees = abs / 100L
    val remPaise = abs % 100L
    val digits = rupees.toString()
    val grouped = if (digits.length <= 3) {
        digits
    } else {
        val lastThree = digits.takeLast(3)
        val rest = digits.dropLast(3)
        val sb = StringBuilder()
        var count = 0
        for (i in rest.length - 1 downTo 0) {
            sb.append(rest[i])
            count++
            if (count == 2 && i != 0) {
                sb.append(',')
                count = 0
            }
        }
        sb.reverse().append(',').append(lastThree).toString()
    }
    val prefix = if (negative) "-₹" else "₹"
    return if (remPaise == 0L) "$prefix$grouped" else "$prefix$grouped.${remPaise.toString().padStart(2, '0')}"
}

/**
 * Parses a decimal rupee input (e.g. "250000" or "2500.50") strictly into integer paise.
 */
fun parseRupeesToPaise(raw: String): Long? {
    val cleaned = raw.trim().replace(",", "").replace("₹", "")
    if (cleaned.isEmpty()) return 0L
    val match = Regex("^(\\d+)(?:\\.(\\d{1,2}))?$").matchEntire(cleaned) ?: return null
    val rupees = match.groupValues[1].toLongOrNull() ?: return null
    val fracRaw = match.groupValues[2]
    val paisePart = when (fracRaw.length) {
        0 -> 0L
        1 -> fracRaw.toLong() * 10L
        else -> fracRaw.toLong()
    }
    return try {
        Math.addExact(Math.multiplyExact(rupees, 100L), paisePart)
    } catch (_: ArithmeticException) {
        null
    }
}

// ------------------------------------------------------------------
// Phase 3: Projects, Segregated Budget, Milestones, Deliverables,
// Approvals, Discussions, Attachments, Activity History
// ------------------------------------------------------------------
enum class ProjectStatus(val wire: String) {
    PLANNING("planning"),
    NOT_STARTED("not_started"),
    IN_PROGRESS("in_progress"),
    ON_HOLD("on_hold"),
    IN_REVIEW("in_review"),
    COMPLETED("completed"),
    CANCELLED("cancelled");

    companion object {
        val boardOrder: List<ProjectStatus> = entries.toList()
        fun fromWire(value: String): ProjectStatus =
            entries.firstOrNull { it.wire == value.trim().lowercase() } ?: PLANNING
    }
}

enum class ProjectPriority(val wire: String) {
    LOW("low"),
    MEDIUM("medium"),
    HIGH("high"),
    URGENT("urgent");

    companion object {
        fun fromWire(value: String): ProjectPriority =
            entries.firstOrNull { it.wire == value.trim().lowercase() } ?: MEDIUM
    }
}

@Keep
@IgnoreExtraProperties
data class ProjectDoc(
    @DocumentId val id: String = "",
    val projectCode: String = "",
    val name: String = "",
    val clientId: String = "",
    val clientName: String = "",
    val clientUserUid: String = "",
    val category: String = "",
    val description: String = "",
    val managerUid: String = "",
    val managerName: String = "",
    val teamMemberUids: List<String> = emptyList(),
    val teamMemberNames: List<String> = emptyList(),
    val startDate: String = "",
    val deadline: String = "",
    val priority: String = ProjectPriority.MEDIUM.wire,
    val status: String = ProjectStatus.PLANNING.wire,
    val progressPercent: Long = 0L,
    val isArchived: Boolean = false,
    val archivedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ProjectBudgetDoc(
    val budgetPaise: Long = 0L,
    val spentPaise: Long = 0L,
    val currency: String = "INR",
    val notes: String = "",
    val updatedByUid: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MilestoneDoc(
    @DocumentId val id: String = "",
    val title: String = "",
    val description: String = "",
    val dueDate: String = "",
    val status: String = "pending",
    val progressPercent: Long = 0L,
    val clientVisible: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DeliverableDoc(
    @DocumentId val id: String = "",
    val title: String = "",
    val description: String = "",
    val milestoneId: String = "",
    val url: String = "",
    val status: String = "draft",
    val dueDate: String = "",
    val clientVisible: Boolean = true,
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ApprovalRecordDoc(
    @DocumentId val id: String = "",
    val deliverableId: String = "",
    val deliverableTitle: String = "",
    val decision: String = "approved",
    val comment: String = "",
    val decidedByUid: String = "",
    val decidedByEmail: String = "",
    val decidedByRole: String = "",
    @ServerTimestamp val decidedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DiscussionCommentDoc(
    @DocumentId val id: String = "",
    val authorUid: String = "",
    val authorEmail: String = "",
    val authorRole: String = "",
    val body: String = "",
    val isInternal: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null
)

/**
 * Validates strict real calendar YYYY-MM-DD dates (rejects e.g. 2026-02-31).
 */
fun isValidIsoDateString(raw: String): Boolean {
    val trimmed = raw.trim()
    if (!Regex("^\\d{4}-(0[1-9]|1[0-2])-(0[1-9]|[12]\\d|3[01])$").matches(trimmed)) return false
    return try {
        val sdf = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).apply {
            isLenient = false
        }
        sdf.parse(trimmed) != null
    } catch (_: Exception) {
        false
    }
}

// ------------------------------------------------------------------
// Phase 4: Tasks, Checklist, Files, Comments, Time Tracking, Recurrence
// ------------------------------------------------------------------
enum class TaskStatus(val wire: String) {
    TO_DO("to_do"),
    IN_PROGRESS("in_progress"),
    IN_REVIEW("in_review"),
    REVISION_REQUIRED("revision_required"),
    COMPLETED("completed"),
    CANCELLED("cancelled");

    companion object {
        val boardOrder: List<TaskStatus> = entries.toList()
        fun fromWire(value: String): TaskStatus =
            entries.firstOrNull { it.wire == value.trim().lowercase() } ?: TO_DO
    }
}

enum class TaskRecurrenceRule(val wire: String) {
    NONE("none"),
    DAILY("daily"),
    WEEKLY("weekly"),
    MONTHLY("monthly");

    companion object {
        fun fromWire(value: String): TaskRecurrenceRule =
            entries.firstOrNull { it.wire == value.trim().lowercase() } ?: NONE
    }
}

@Keep
@IgnoreExtraProperties
data class TaskDoc(
    @DocumentId val id: String = "",
    val taskCode: String = "",
    val title: String = "",
    val projectId: String = "",
    val projectName: String = "",
    val clientUserUid: String = "",
    val assigneeUids: List<String> = emptyList(),
    val assigneeNames: List<String> = emptyList(),
    val teamLeaderUid: String = "",
    val teamLeaderName: String = "",
    val priority: String = ProjectPriority.MEDIUM.wire,
    val status: String = TaskStatus.TO_DO.wire,
    val description: String = "",
    val deadline: String = "",
    val progressPercent: Long = 0L,
    val clientVisible: Boolean = false,
    val recurrenceRule: String = TaskRecurrenceRule.NONE.wire,
    val recurrenceSeriesId: String = "",
    val occurrenceKey: String = "",
    val nextOccurrenceCreated: Boolean = false,
    val activeTimerStartedAt: Timestamp? = null,
    val activeTimerByUid: String = "",
    val totalMinutesLogged: Long = 0L,
    val completedAt: Timestamp? = null,
    val completedByUid: String = "",
    @get:com.google.firebase.firestore.PropertyName("isArchived")
    @field:com.google.firebase.firestore.PropertyName("isArchived")
    val isArchived: Boolean = false,
    val archivedAt: Timestamp? = null,
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TaskChecklistItemDoc(
    @DocumentId val id: String = "",
    val title: String = "",
    @get:com.google.firebase.firestore.PropertyName("isDone")
    @field:com.google.firebase.firestore.PropertyName("isDone")
    val isDone: Boolean = false,
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TimeEntryDoc(
    @DocumentId val id: String = "",
    val userUid: String = "",
    val userEmail: String = "",
    val minutes: Long = 0L,
    val mode: String = "manual",
    val note: String = "",
    val workDate: String = "",
    val startedAt: Timestamp? = null,
    val endedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

/** Returns today's ISO YYYY-MM-DD date in Asia/Kolkata (IST). */
fun todayIsoDateIst(): String {
    val sdf = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).apply {
        timeZone = java.util.TimeZone.getTimeZone("Asia/Kolkata")
    }
    return sdf.format(java.util.Date())
}

/** Pure overdue calculation derived strictly from deadline and status. */
fun isTaskOverdue(
    deadline: String,
    statusWire: String,
    todayIso: String = todayIsoDateIst()
): Boolean {
    val status = TaskStatus.fromWire(statusWire)
    if (status == TaskStatus.COMPLETED || status == TaskStatus.CANCELLED) return false
    if (!isValidIsoDateString(deadline) || !isValidIsoDateString(todayIso)) return false
    return deadline < todayIso
}

/** Advances a valid YYYY-MM-DD date by daily, weekly, or monthly recurrence with month-end clamping. */
fun computeNextTaskDeadline(currentDeadline: String, rule: TaskRecurrenceRule): String? {
    if (rule == TaskRecurrenceRule.NONE || !isValidIsoDateString(currentDeadline)) return null
    val parts = currentDeadline.split("-")
    val cal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(parts[0].toInt(), parts[1].toInt() - 1, parts[2].toInt())
    }
    when (rule) {
        TaskRecurrenceRule.NONE -> return null
        TaskRecurrenceRule.DAILY -> cal.add(java.util.Calendar.DAY_OF_MONTH, 1)
        TaskRecurrenceRule.WEEKLY -> cal.add(java.util.Calendar.DAY_OF_MONTH, 7)
        TaskRecurrenceRule.MONTHLY -> {
            val day = cal.get(java.util.Calendar.DAY_OF_MONTH)
            cal.set(java.util.Calendar.DAY_OF_MONTH, 1)
            cal.add(java.util.Calendar.MONTH, 1)
            val maxDay = cal.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)
            cal.set(java.util.Calendar.DAY_OF_MONTH, minOf(day, maxDay))
        }
    }
    val sdf = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).apply {
        timeZone = java.util.TimeZone.getTimeZone("UTC")
    }
    return sdf.format(cal.time)
}

fun formatMinutesCompact(totalMinutes: Long): String {
    if (totalMinutes <= 0L) return "0m"
    val h = totalMinutes / 60L
    val m = totalMinutes % 60L
    return when {
        h == 0L -> "${m}m"
        m == 0L -> "${h}h"
        else -> "${h}h ${m}m"
    }
}


