package com.example.data.firestore

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class EmployeeStatus(val wire: String) {
    ACTIVE("active"),
    ON_LEAVE("on_leave"),
    INACTIVE("inactive");

    companion object {
        fun fromWire(value: String?): EmployeeStatus =
            entries.firstOrNull { it.wire == value } ?: ACTIVE
    }
}

enum class LeaveType(val wire: String) {
    CASUAL("casual"),
    SICK("sick"),
    EARNED("earned"),
    UNPAID("unpaid");

    companion object {
        fun fromWire(value: String?): LeaveType =
            entries.firstOrNull { it.wire == value } ?: CASUAL
    }
}

enum class LeaveStatus(val wire: String) {
    PENDING("pending"),
    APPROVED("approved"),
    REJECTED("rejected"),
    CANCELLED("cancelled");

    companion object {
        fun fromWire(value: String?): LeaveStatus =
            entries.firstOrNull { it.wire == value } ?: PENDING
    }
}

enum class CalendarEventType(val wire: String) {
    MEETING("meeting"),
    EVENT("event"),
    FOLLOW_UP("follow_up"),
    PAYMENT_DUE("payment_due"),
    DEADLINE("deadline");

    companion object {
        fun fromWire(value: String?): CalendarEventType =
            entries.firstOrNull { it.wire == value } ?: MEETING
    }
}

@Keep
@IgnoreExtraProperties
data class EmployeeDoc(
    @DocumentId val id: String = "",
    val employeeCode: String = "",
    val userUid: String = "",
    val fullName: String = "",
    val email: String = "",
    val phone: String = "",
    val photoUrl: String = "",
    val department: String = "",
    val designation: String = "",
    val joiningDate: String = "",
    val status: String = EmployeeStatus.ACTIVE.wire,
    val managerUid: String = "",
    val managerName: String = "",
    val scheduleDays: List<String> = listOf("Mon", "Tue", "Wed", "Thu", "Fri"),
    val scheduleStart: String = "09:30",
    val scheduleEnd: String = "18:30",
    val emergencyContactName: String = "",
    val emergencyContactPhone: String = "",
    val teams: List<String> = emptyList(),
    val performanceRating: Long = 0L,
    val performanceNotes: String = "",
    @get:PropertyName("isArchived")
    @field:PropertyName("isArchived")
    val isArchived: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AttendanceDoc(
    @DocumentId val id: String = "",
    val userUid: String = "",
    val employeeName: String = "",
    val workDate: String = "",
    val checkInAt: Timestamp? = null,
    val checkOutAt: Timestamp? = null,
    val status: String = "checked_in",
    val scheduledStart: String = "09:30",
    @get:PropertyName("isLate")
    @field:PropertyName("isLate")
    val isLate: Boolean = false,
    val workedMinutes: Long = 0L,
    val totalBreakMinutes: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BreakEntryDoc(
    @DocumentId val id: String = "",
    val userUid: String = "",
    val startedAt: Timestamp? = null,
    val endedAt: Timestamp? = null,
    val breakMinutes: Long = 0L
)

@Keep
@IgnoreExtraProperties
data class LeaveRequestDoc(
    @DocumentId val id: String = "",
    val userUid: String = "",
    val employeeName: String = "",
    val leaveType: String = LeaveType.CASUAL.wire,
    val startDate: String = "",
    val endDate: String = "",
    val daysCount: Long = 1L,
    val reason: String = "",
    val status: String = LeaveStatus.PENDING.wire,
    val reviewedByUid: String = "",
    val reviewedByName: String = "",
    val reviewNote: String = "",
    val reviewedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CalendarEventDoc(
    @DocumentId val id: String = "",
    val title: String = "",
    val eventType: String = CalendarEventType.MEETING.wire,
    val startDate: String = "",
    val endDate: String = "",
    val startTime: String = "",
    val endTime: String = "",
    val description: String = "",
    val clientVisible: Boolean = false,
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class MonthlyAttendanceSummary(
    val month: String,
    val daysPresent: Int,
    val lateDays: Int,
    val totalWorkedMinutes: Long,
    val totalBreakMinutes: Long
)

data class EmployeeWorkload(
    val activeTasks: Int = 0,
    val overdueTasks: Int = 0,
    val activeProjects: Int = 0,
    val loggedMinutes: Long = 0L
)

data class UnifiedCalendarItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val date: String,
    val endDate: String = date,
    val timeLabel: String = "",
    val category: String // "task", "project", "follow_up", "leave", "meeting", "event", "payment_due", "deadline"
)

private val HH_MM_REGEX = Regex("^([01]\\d|2[0-3]):[0-5]\\d$")

fun isValidHhMm(value: String): Boolean = HH_MM_REGEX.matches(value.trim())

/** Returns current HH:MM in Asia/Kolkata (IST) for late arrival evaluation. */
fun currentIstMonth(): String {
    val sdf = SimpleDateFormat("yyyy-MM", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("Asia/Kolkata")
    }
    return sdf.format(Date())
}

/** Determines whether check-in instant is strictly past scheduledStart HH:MM (IST). */
fun isAttendanceLate(checkInMillis: Long, scheduledStart: String): Boolean {
    if (!isValidHhMm(scheduledStart)) return false
    val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata")).apply {
        timeInMillis = checkInMillis
    }
    val actual = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    val parts = scheduledStart.trim().split(":")
    val scheduled = parts[0].toInt() * 60 + parts[1].toInt()
    return actual > scheduled
}

/** Inclusive day count between two validated ISO YYYY-MM-DD dates. */
fun computeDaysInclusive(startDate: String, endDate: String): Long {
    if (!isValidIsoDateString(startDate) || !isValidIsoDateString(endDate)) return 0L
    if (endDate < startDate) return 0L
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
    val startMs = sdf.parse(startDate)?.time ?: return 0L
    val endMs = sdf.parse(endDate)?.time ?: return 0L
    return ((endMs - startMs) / 86_400_000L) + 1L
}

fun computeWorkedMinutes(checkInAt: Timestamp?, checkOutAt: Timestamp?, breakMinutes: Long): Long {
    if (checkInAt == null || checkOutAt == null) return 0L
    val gross = ((checkOutAt.seconds - checkInAt.seconds) / 60L).coerceAtLeast(0L)
    return (gross - breakMinutes.coerceAtLeast(0L)).coerceAtLeast(0L)
}

fun computeMonthSummary(month: String, records: List<AttendanceDoc>): MonthlyAttendanceSummary {
    val inMonth = records.filter { it.workDate.startsWith(month) }
    return MonthlyAttendanceSummary(
        month = month,
        daysPresent = inMonth.size,
        lateDays = inMonth.count { it.isLate },
        totalWorkedMinutes = inMonth.sumOf { it.workedMinutes.coerceAtLeast(0L) },
        totalBreakMinutes = inMonth.sumOf { it.totalBreakMinutes.coerceAtLeast(0L) }
    )
}

fun formatIstTime(timestamp: Timestamp?): String {
    if (timestamp == null) return "—"
    val sdf = SimpleDateFormat("hh:mm a", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("Asia/Kolkata")
    }
    return sdf.format(timestamp.toDate())
}

/** Computes Mon..Sun week dates containing the anchor ISO YYYY-MM-DD date. */
fun weekDatesAround(anchorIso: String): List<String> {
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
    val date = if (isValidIsoDateString(anchorIso)) sdf.parse(anchorIso) ?: Date() else Date()
    val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        time = date
        firstDayOfWeek = Calendar.MONDAY
        val dayOfWeek = get(Calendar.DAY_OF_WEEK)
        val delta = if (dayOfWeek == Calendar.SUNDAY) -6 else Calendar.MONDAY - dayOfWeek
        add(Calendar.DAY_OF_MONTH, delta)
    }
    return List(7) {
        val out = sdf.format(cal.time)
        cal.add(Calendar.DAY_OF_MONTH, 1)
        out
    }
}

/** Returns ISO YYYY-MM-DD date shifted by deltaDays. */
fun shiftIsoDate(iso: String, deltaDays: Int): String {
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
    val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        time = if (isValidIsoDateString(iso)) sdf.parse(iso) ?: Date() else Date()
        add(Calendar.DAY_OF_MONTH, deltaDays)
    }
    return sdf.format(cal.time)
}

/** Returns ISO YYYY-MM shifted by deltaMonths. */
fun shiftIsoMonth(monthIso: String, deltaMonths: Int): String {
    val parts = monthIso.split("-")
    val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(parts.getOrNull(0)?.toIntOrNull() ?: 2026, (parts.getOrNull(1)?.toIntOrNull() ?: 1) - 1, 1)
        add(Calendar.MONTH, deltaMonths)
    }
    val sdf = SimpleDateFormat("yyyy-MM", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
    return sdf.format(cal.time)
}
