package com.example.data.firestore

import android.content.Context
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.math.max

/**
 * Phase 5 Firestore repository for Employees, Server-Time Attendance & Breaks
 * (zero location tracking), Leave Requests (no self-approval), and Calendar Events.
 */
class HrFirestoreRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("User must be signed in before accessing HR records.")
        }
        return uid
    }

    private fun isValidHttpsUrl(url: String): Boolean =
        url.matches(Regex("^https://[^\\s]+$")) && url.length <= 512

    private fun formatEmployeeCode(seq: Long): String =
        "EMP-${seq.toString().padStart(4, '0')}"

    private fun isClient(role: String): Boolean = role == "client"

    // ---- Employees ----

    fun observeEmployees(userId: String, role: String): Flow<List<EmployeeDoc>> {
        if (isClient(role)) return flowOf(emptyList())
        val col = db.collection("employees")
        val q = when (role) {
            "owner", "administrator", "project_manager", "team_leader", "accountant" ->
                col.orderBy("fullName", Query.Direction.ASCENDING)
            else ->
                col.whereEqualTo("userUid", userId)
        }
        return q.snapshots().map { snap ->
            snap.documents.mapNotNull {
                it.toObject(EmployeeDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.filterNot { it.isArchived }
        }
    }

    fun observeEmployeeDocuments(employeeId: String): Flow<List<ClientDocumentMetaDoc>> =
        db.collection("employees").document(employeeId).collection("documents")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull {
                    it.toObject(ClientDocumentMetaDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
            }

    suspend fun createEmployee(emp: EmployeeDoc): Result<String> = try {
        requireUserId()
        val fullName = emp.fullName.trim().take(120)
        val email = emp.email.trim().lowercase().take(254)
        require(emp.userUid.isNotBlank()) { "Linked user account is required." }
        require(fullName.isNotEmpty()) { "Full name is required." }
        require(email.isNotEmpty()) { "Email is required." }
        require(isValidIsoDateString(emp.joiningDate)) { "Joining date must be YYYY-MM-DD." }
        require(isValidHhMm(emp.scheduleStart) && isValidHhMm(emp.scheduleEnd)) {
            "Schedule start and end must use HH:MM."
        }
        if (emp.photoUrl.isNotBlank()) require(isValidHttpsUrl(emp.photoUrl.trim())) {
            "Photo URL must be HTTPS."
        }

        val counterRef = db.collection("counters").document("employee_code")
        val empRef = db.collection("employees").document()
        val createdId = db.runTransaction { tx ->
            val counterSnap = tx.get(counterRef)
            val nextSeq = if (counterSnap.exists()) (counterSnap.getLong("nextValue") ?: 0L) + 1L else 1L
            tx.set(
                counterRef,
                mapOf("nextValue" to nextSeq, "updatedAt" to FieldValue.serverTimestamp())
            )
            tx.set(
                empRef,
                mapOf(
                    "employeeCode" to formatEmployeeCode(nextSeq),
                    "userUid" to emp.userUid.trim(),
                    "fullName" to fullName,
                    "email" to email,
                    "phone" to emp.phone.trim().take(32),
                    "photoUrl" to emp.photoUrl.trim().take(512),
                    "department" to emp.department.trim().take(80),
                    "designation" to emp.designation.trim().take(80),
                    "joiningDate" to emp.joiningDate.trim(),
                    "status" to EmployeeStatus.fromWire(emp.status).wire,
                    "managerUid" to emp.managerUid.trim().take(128),
                    "managerName" to emp.managerName.trim().take(120),
                    "scheduleDays" to emp.scheduleDays.ifEmpty { listOf("Mon", "Tue", "Wed", "Thu", "Fri") }.take(7),
                    "scheduleStart" to emp.scheduleStart.trim(),
                    "scheduleEnd" to emp.scheduleEnd.trim(),
                    "emergencyContactName" to emp.emergencyContactName.trim().take(120),
                    "emergencyContactPhone" to emp.emergencyContactPhone.trim().take(32),
                    "teams" to emp.teams.filter { it.isNotBlank() }.distinct().take(20),
                    "performanceRating" to emp.performanceRating.coerceIn(0L, 5L),
                    "performanceNotes" to emp.performanceNotes.trim().take(1000),
                    "isArchived" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            empRef.id
        }.await()
        Result.success(createdId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "employees")
        Result.failure(e)
    }

    suspend fun updateEmployeeAdmin(emp: EmployeeDoc): Result<Unit> = try {
        requireUserId()
        require(emp.id.isNotBlank())
        if (emp.photoUrl.isNotBlank()) require(isValidHttpsUrl(emp.photoUrl.trim())) {
            "Photo URL must be HTTPS."
        }
        require(isValidHhMm(emp.scheduleStart) && isValidHhMm(emp.scheduleEnd)) {
            "Schedule start and end must use HH:MM."
        }
        db.collection("employees").document(emp.id).update(
            mapOf(
                "fullName" to emp.fullName.trim().take(120),
                "phone" to emp.phone.trim().take(32),
                "photoUrl" to emp.photoUrl.trim().take(512),
                "department" to emp.department.trim().take(80),
                "designation" to emp.designation.trim().take(80),
                "status" to EmployeeStatus.fromWire(emp.status).wire,
                "managerUid" to emp.managerUid.trim().take(128),
                "managerName" to emp.managerName.trim().take(120),
                "scheduleDays" to emp.scheduleDays.ifEmpty { listOf("Mon", "Tue", "Wed", "Thu", "Fri") }.take(7),
                "scheduleStart" to emp.scheduleStart.trim(),
                "scheduleEnd" to emp.scheduleEnd.trim(),
                "emergencyContactName" to emp.emergencyContactName.trim().take(120),
                "emergencyContactPhone" to emp.emergencyContactPhone.trim().take(32),
                "teams" to emp.teams.filter { it.isNotBlank() }.distinct().take(20),
                "performanceRating" to emp.performanceRating.coerceIn(0L, 5L),
                "performanceNotes" to emp.performanceNotes.trim().take(1000),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "employees/${emp.id}")
        Result.failure(e)
    }

    suspend fun updateEmployeeSelfContact(
        employeeId: String,
        phone: String,
        photoUrl: String,
        emergencyContactName: String,
        emergencyContactPhone: String
    ): Result<Unit> = try {
        requireUserId()
        if (photoUrl.isNotBlank()) require(isValidHttpsUrl(photoUrl.trim())) {
            "Photo URL must be HTTPS."
        }
        db.collection("employees").document(employeeId).update(
            mapOf(
                "phone" to phone.trim().take(32),
                "photoUrl" to photoUrl.trim().take(512),
                "emergencyContactName" to emergencyContactName.trim().take(120),
                "emergencyContactPhone" to emergencyContactPhone.trim().take(32),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "employees/$employeeId")
        Result.failure(e)
    }

    suspend fun addEmployeeDocument(employeeId: String, title: String, category: String, fileUrl: String): Result<Unit> = try {
        val uid = requireUserId()
        val cleanTitle = title.trim().take(120)
        val cleanUrl = fileUrl.trim()
        require(cleanTitle.isNotEmpty()) { "Document title is required." }
        require(isValidHttpsUrl(cleanUrl)) { "Document URL must be HTTPS." }
        db.collection("employees").document(employeeId).collection("documents").add(
            mapOf(
                "title" to cleanTitle,
                "category" to category.trim().ifBlank { "other" }.take(40),
                "url" to cleanUrl,
                "uploadedByUid" to uid,
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "employees/$employeeId/documents")
        Result.failure(e)
    }

    // ---- Attendance & Breaks (Server Time ONLY, NO location tracking) ----

    fun observeAttendance(userId: String, role: String): Flow<List<AttendanceDoc>> {
        if (isClient(role)) return flowOf(emptyList())
        val col = db.collection("attendance")
        val q = when (role) {
            "owner", "administrator", "project_manager", "team_leader", "accountant" ->
                col.orderBy("workDate", Query.Direction.DESCENDING)
            else ->
                col.whereEqualTo("userUid", userId)
        }
        return q.snapshots().map { snap ->
            snap.documents.mapNotNull {
                it.toObject(AttendanceDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.sortedByDescending { it.workDate }
        }
    }

    fun observeBreaks(attendanceId: String): Flow<List<BreakEntryDoc>> =
        db.collection("attendance").document(attendanceId).collection("breaks")
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull {
                    it.toObject(BreakEntryDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedBy { it.startedAt?.seconds ?: Long.MAX_VALUE }
            }

    /** Deterministic doc ID {uid}_{YYYY-MM-DD} + serverTimestamp() guarantees no double check-in and server time only. */
    suspend fun checkIn(employeeName: String, scheduledStart: String): Result<String> = try {
        val uid = requireUserId()
        val workDate = todayIsoDateIst()
        val attId = "${uid}_$workDate"
        val attRef = db.collection("attendance").document(attId)
        val safeSchedule = if (isValidHhMm(scheduledStart)) scheduledStart.trim() else "09:30"
        val lateNow = isAttendanceLate(System.currentTimeMillis(), safeSchedule)

        db.runTransaction { tx ->
            val snap = tx.get(attRef)
            if (snap.exists()) {
                throw IllegalStateException("Already checked in for today.")
            }
            tx.set(
                attRef,
                mapOf(
                    "userUid" to uid,
                    "employeeName" to employeeName.trim().ifBlank { "Team Member" }.take(120),
                    "workDate" to workDate,
                    "checkInAt" to FieldValue.serverTimestamp(),
                    "checkOutAt" to null,
                    "status" to "checked_in",
                    "scheduledStart" to safeSchedule,
                    "isLate" to lateNow,
                    "workedMinutes" to 0L,
                    "totalBreakMinutes" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            attId
        }.await()
        Result.success(attId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "attendance")
        Result.failure(e)
    }

    suspend fun startBreak(attendanceId: String): Result<String> = try {
        val uid = requireUserId()
        val ref = db.collection("attendance").document(attendanceId).collection("breaks").document()
        ref.set(
            mapOf(
                "userUid" to uid,
                "startedAt" to FieldValue.serverTimestamp(),
                "endedAt" to null,
                "breakMinutes" to 0L
            )
        ).await()
        Result.success(ref.id)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "attendance/$attendanceId/breaks")
        Result.failure(e)
    }

    suspend fun endBreak(
        attendanceId: String,
        breakEntry: BreakEntryDoc,
        existingBreaks: List<BreakEntryDoc>
    ): Result<Unit> = try {
        requireUserId()
        val startSec = breakEntry.startedAt?.seconds ?: (System.currentTimeMillis() / 1000L)
        val nowSec = System.currentTimeMillis() / 1000L
        val mins = max(0L, (nowSec - startSec) / 60L).coerceAtMost(1440L)

        val breakRef = db.collection("attendance").document(attendanceId)
            .collection("breaks").document(breakEntry.id)
        val attRef = db.collection("attendance").document(attendanceId)
        val totalBreak = existingBreaks.sumOf { if (it.id == breakEntry.id) mins else it.breakMinutes }
            .coerceAtMost(1440L)

        db.runBatch { batch ->
            batch.update(
                breakRef,
                mapOf(
                    "endedAt" to FieldValue.serverTimestamp(),
                    "breakMinutes" to mins
                )
            )
            batch.update(
                attRef,
                mapOf(
                    "totalBreakMinutes" to totalBreak,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }.await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "attendance/$attendanceId/breaks/${breakEntry.id}")
        Result.failure(e)
    }

    suspend fun checkOut(attendance: AttendanceDoc, breaks: List<BreakEntryDoc>): Result<Unit> = try {
        requireUserId()
        val nowSec = System.currentTimeMillis() / 1000L
        val batch = db.batch()
        var totalBreakMinutes = 0L
        breaks.forEach { b ->
            if (b.endedAt == null && b.id.isNotBlank()) {
                val mins = max(0L, (nowSec - (b.startedAt?.seconds ?: nowSec)) / 60L).coerceAtMost(1440L)
                totalBreakMinutes += mins
                val bRef = db.collection("attendance").document(attendance.id).collection("breaks").document(b.id)
                batch.update(
                    bRef,
                    mapOf("endedAt" to FieldValue.serverTimestamp(), "breakMinutes" to mins)
                )
            } else {
                totalBreakMinutes += b.breakMinutes
            }
        }
        val clampedBreak = totalBreakMinutes.coerceAtMost(1440L)
        val worked = computeWorkedMinutes(attendance.checkInAt, Timestamp(nowSec, 0), clampedBreak)
            .coerceAtMost(1440L)

        val attRef = db.collection("attendance").document(attendance.id)
        batch.update(
            attRef,
            mapOf(
                "status" to "checked_out",
                "checkOutAt" to FieldValue.serverTimestamp(),
                "totalBreakMinutes" to clampedBreak,
                "workedMinutes" to worked,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "attendance/${attendance.id}")
        Result.failure(e)
    }

    // ---- Leave Requests (Strictly NO self-approval) ----

    fun observeLeaveRequests(userId: String, role: String): Flow<List<LeaveRequestDoc>> {
        if (isClient(role)) return flowOf(emptyList())
        val col = db.collection("leave_requests")
        val q = when (role) {
            "owner", "administrator", "project_manager", "team_leader" ->
                col.orderBy("createdAt", Query.Direction.DESCENDING)
            else ->
                col.whereEqualTo("userUid", userId)
        }
        return q.snapshots().map { snap ->
            snap.documents.mapNotNull {
                it.toObject(LeaveRequestDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.sortedByDescending { it.startDate }
        }
    }

    suspend fun submitLeaveRequest(
        employeeName: String,
        leaveType: LeaveType,
        startDate: String,
        endDate: String,
        reason: String
    ): Result<String> = try {
        val uid = requireUserId()
        require(isValidIsoDateString(startDate) && isValidIsoDateString(endDate)) {
            "Dates must use valid YYYY-MM-DD format."
        }
        require(endDate >= startDate) { "End date cannot be before start date." }
        val cleanReason = reason.trim().take(1000)
        require(cleanReason.isNotEmpty()) { "Reason is required." }

        val days = computeDaysInclusive(startDate, endDate).coerceIn(1L, 365L)
        val ref = db.collection("leave_requests").document()
        ref.set(
            mapOf(
                "userUid" to uid,
                "employeeName" to employeeName.trim().ifBlank { "Team Member" }.take(120),
                "leaveType" to leaveType.wire,
                "startDate" to startDate.trim(),
                "endDate" to endDate.trim(),
                "daysCount" to days,
                "reason" to cleanReason,
                "status" to LeaveStatus.PENDING.wire,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(ref.id)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "leave_requests")
        Result.failure(e)
    }

    suspend fun decideLeaveRequest(
        leave: LeaveRequestDoc,
        approve: Boolean,
        reviewerName: String,
        reviewNote: String
    ): Result<Unit> = try {
        val uid = requireUserId()
        if (leave.userUid == uid) {
            throw SecurityException("Nobody can approve or reject their own leave request.")
        }
        db.collection("leave_requests").document(leave.id).update(
            mapOf(
                "status" to if (approve) LeaveStatus.APPROVED.wire else LeaveStatus.REJECTED.wire,
                "reviewedByUid" to uid,
                "reviewedByName" to reviewerName.trim().ifBlank { "Reviewer" }.take(120),
                "reviewNote" to reviewNote.trim().take(500),
                "reviewedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "leave_requests/${leave.id}")
        Result.failure(e)
    }

    suspend fun cancelLeaveRequest(leaveId: String): Result<Unit> = try {
        requireUserId()
        db.collection("leave_requests").document(leaveId).update(
            mapOf(
                "status" to LeaveStatus.CANCELLED.wire,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "leave_requests/$leaveId")
        Result.failure(e)
    }

    // ---- Calendar Events ----

    fun observeCalendarEvents(role: String): Flow<List<CalendarEventDoc>> {
        val col = db.collection("calendar_events")
        val q = if (isClient(role)) {
            col.whereEqualTo("clientVisible", true)
        } else {
            col.orderBy("startDate", Query.Direction.ASCENDING)
        }
        return q.snapshots().map { snap ->
            snap.documents.mapNotNull {
                it.toObject(CalendarEventDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.sortedBy { it.startDate }
        }
    }

    suspend fun createCalendarEvent(event: CalendarEventDoc): Result<String> = try {
        val uid = requireUserId()
        val title = event.title.trim().take(160)
        require(title.isNotEmpty()) { "Event title is required." }
        require(isValidIsoDateString(event.startDate) && isValidIsoDateString(event.endDate)) {
            "Dates must use valid YYYY-MM-DD format."
        }
        require(event.endDate >= event.startDate) { "End date cannot be before start date." }
        val startTime = event.startTime.trim().takeIf { isValidHhMm(it) }.orEmpty()
        val endTime = event.endTime.trim().takeIf { isValidHhMm(it) }.orEmpty()

        val ref = db.collection("calendar_events").document()
        ref.set(
            mapOf(
                "title" to title,
                "eventType" to CalendarEventType.fromWire(event.eventType).wire,
                "startDate" to event.startDate.trim(),
                "endDate" to event.endDate.trim(),
                "startTime" to startTime,
                "endTime" to endTime,
                "description" to event.description.trim().take(2000),
                "clientVisible" to event.clientVisible,
                "createdByUid" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(ref.id)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "calendar_events")
        Result.failure(e)
    }
}
