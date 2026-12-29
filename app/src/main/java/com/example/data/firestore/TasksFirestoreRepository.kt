package com.example.data.firestore

import android.content.Context
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.math.max

/**
 * Phase 4 Firestore repository for Tasks, Checklists, Files (HTTPS metadata),
 * Comments (internal/client-visible), Timer & Manual Time Entries, and
 * transactional idempotent Recurrence locks.
 */
class TasksFirestoreRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("User must be signed in before accessing tasks.")
        }
        return uid
    }

    private fun requireActorEmail(): String =
        auth.currentUser?.email?.trim()?.lowercase().orEmpty().ifBlank { "unknown@agency.local" }

    private fun isValidHttpsUrl(url: String): Boolean =
        url.matches(Regex("^https://[^\\s]+$")) && url.length <= 512

    private fun formatTaskCode(seq: Long): String =
        "TSK-${seq.toString().padStart(4, '0')}"

    private fun DocumentSnapshot.toTaskOrNull(): TaskDoc? =
        toObject(TaskDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

    /** Role-scoped real-time listener aligned 1:1 with firestore.rules allow list. */
    fun observeTasks(userId: String, role: String): Flow<List<TaskDoc>> {
        if (userId.isBlank()) throw IllegalStateException("User ID required.")
        val col = db.collection("tasks")
        return when (role) {
            "owner", "administrator", "project_manager" ->
                col.orderBy("deadline", Query.Direction.ASCENDING)
                    .snapshots()
                    .map { snap -> snap.documents.mapNotNull { it.toTaskOrNull() } }

            "team_leader" -> {
                val ledFlow = col.whereEqualTo("teamLeaderUid", userId)
                    .snapshots()
                    .map { snap -> snap.documents.mapNotNull { it.toTaskOrNull() } }
                val assignedFlow = col.whereArrayContains("assigneeUids", userId)
                    .snapshots()
                    .map { snap -> snap.documents.mapNotNull { it.toTaskOrNull() } }
                combine(ledFlow, assignedFlow) { led, assigned ->
                    (led + assigned).distinctBy { it.id }.sortedBy { it.deadline }
                }
            }

            "client" ->
                col.whereEqualTo("clientUserUid", userId)
                    .whereEqualTo("clientVisible", true)
                    .snapshots()
                    .map { snap ->
                        snap.documents.mapNotNull { it.toTaskOrNull() }.sortedBy { it.deadline }
                    }

            else -> // employee, accountant
                col.whereArrayContains("assigneeUids", userId)
                    .snapshots()
                    .map { snap ->
                        snap.documents.mapNotNull { it.toTaskOrNull() }.sortedBy { it.deadline }
                    }
        }
    }

    fun observeChecklist(taskId: String): Flow<List<TaskChecklistItemDoc>> =
        db.collection("tasks").document(taskId).collection("checklist")
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull {
                    it.toObject(TaskChecklistItemDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
            }

    fun observeFiles(taskId: String): Flow<List<ClientDocumentMetaDoc>> =
        db.collection("tasks").document(taskId).collection("files")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull {
                    it.toObject(ClientDocumentMetaDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
            }

    fun observeComments(taskId: String, role: String): Flow<List<DiscussionCommentDoc>> {
        val base = db.collection("tasks").document(taskId).collection("comments")
        val q = if (role == "client") {
            base.whereEqualTo("isInternal", false)
        } else {
            base.orderBy("createdAt", Query.Direction.ASCENDING)
        }
        return q.snapshots().map { snap ->
            snap.documents.mapNotNull {
                it.toObject(DiscussionCommentDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
        }
    }

    fun observeTimeEntries(taskId: String): Flow<List<TimeEntryDoc>> =
        db.collection("tasks").document(taskId).collection("time_entries")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull {
                    it.toObject(TimeEntryDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
            }

    suspend fun createTask(task: TaskDoc, currentUserRole: String): Result<String> = try {
        val uid = requireUserId()
        val title = task.title.trim().take(160)
        require(title.isNotEmpty()) { "Task title is required." }
        require(isValidIsoDateString(task.deadline)) { "Deadline must be a valid YYYY-MM-DD date." }

        val recurrence = TaskRecurrenceRule.fromWire(task.recurrenceRule)
        val priority = ProjectPriority.fromWire(task.priority)
        val status = TaskStatus.fromWire(task.status)
        val effectiveTeamLeaderUid =
            if (currentUserRole == "team_leader" && task.teamLeaderUid.isBlank()) uid
            else task.teamLeaderUid.trim().take(128)

        val counterRef = db.collection("counters").document("task_code")
        val taskRef = db.collection("tasks").document()

        val createdId = db.runTransaction { tx ->
            val counterSnap = tx.get(counterRef)
            val nextSeq = if (counterSnap.exists()) {
                (counterSnap.getLong("nextValue") ?: 0L) + 1L
            } else {
                1L
            }
            val code = formatTaskCode(nextSeq)
            val seriesId = if (recurrence != TaskRecurrenceRule.NONE) taskRef.id else ""
            val occurrenceKey = if (recurrence != TaskRecurrenceRule.NONE) "${seriesId}_${task.deadline.trim()}" else ""

            tx.set(
                counterRef,
                mapOf(
                    "nextValue" to nextSeq,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            tx.set(
                taskRef,
                mapOf(
                    "taskCode" to code,
                    "title" to title,
                    "projectId" to task.projectId.trim().take(128),
                    "projectName" to task.projectName.trim().take(140),
                    "clientUserUid" to task.clientUserUid.trim().take(128),
                    "assigneeUids" to task.assigneeUids.distinct().take(30),
                    "assigneeNames" to task.assigneeNames.take(30),
                    "teamLeaderUid" to effectiveTeamLeaderUid,
                    "teamLeaderName" to task.teamLeaderName.trim().take(120),
                    "priority" to priority.wire,
                    "status" to status.wire,
                    "description" to task.description.trim().take(4000),
                    "deadline" to task.deadline.trim(),
                    "progressPercent" to task.progressPercent.coerceIn(0L, 100L),
                    "clientVisible" to task.clientVisible,
                    "recurrenceRule" to recurrence.wire,
                    "recurrenceSeriesId" to seriesId,
                    "occurrenceKey" to occurrenceKey,
                    "nextOccurrenceCreated" to false,
                    "activeTimerByUid" to "",
                    "totalMinutesLogged" to 0L,
                    "completedByUid" to "",
                    "isArchived" to false,
                    "createdByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            taskRef.id
        }.await()

        Result.success(createdId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "tasks")
        Result.failure(e)
    }

    suspend fun updateTaskDetails(task: TaskDoc): Result<Unit> = try {
        requireUserId()
        require(task.id.isNotBlank()) { "Task ID is required." }
        val title = task.title.trim().take(160)
        require(title.isNotEmpty()) { "Task title is required." }
        require(isValidIsoDateString(task.deadline)) { "Deadline must be a valid YYYY-MM-DD date." }

        val recurrence = TaskRecurrenceRule.fromWire(task.recurrenceRule)
        val seriesId = when {
            recurrence == TaskRecurrenceRule.NONE -> ""
            task.recurrenceSeriesId.isNotBlank() -> task.recurrenceSeriesId
            else -> task.id
        }
        val occurrenceKey = if (recurrence != TaskRecurrenceRule.NONE) "${seriesId}_${task.deadline.trim()}" else ""

        db.collection("tasks").document(task.id).update(
            mapOf(
                "title" to title,
                "projectId" to task.projectId.trim().take(128),
                "projectName" to task.projectName.trim().take(140),
                "clientUserUid" to task.clientUserUid.trim().take(128),
                "assigneeUids" to task.assigneeUids.distinct().take(30),
                "assigneeNames" to task.assigneeNames.take(30),
                "teamLeaderUid" to task.teamLeaderUid.trim().take(128),
                "teamLeaderName" to task.teamLeaderName.trim().take(120),
                "priority" to ProjectPriority.fromWire(task.priority).wire,
                "description" to task.description.trim().take(4000),
                "deadline" to task.deadline.trim(),
                "progressPercent" to task.progressPercent.coerceIn(0L, 100L),
                "clientVisible" to task.clientVisible,
                "recurrenceRule" to recurrence.wire,
                "recurrenceSeriesId" to seriesId,
                "occurrenceKey" to occurrenceKey,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "tasks/${task.id}")
        Result.failure(e)
    }

    /**
     * Transitions task status. When moving a recurring task to COMPLETED, atomically checks
     * and creates /task_recurrence_keys/{seriesId}_{nextDeadline} inside a Firestore transaction
     * so duplicate occurrences can NEVER be created even under concurrent reviewers/retries.
     */
    suspend fun transitionTaskStatus(
        task: TaskDoc,
        targetStatus: TaskStatus,
        progressPercent: Long,
        canReview: Boolean
    ): Result<String?> = try {
        val uid = requireUserId()
        if ((targetStatus == TaskStatus.COMPLETED ||
                targetStatus == TaskStatus.REVISION_REQUIRED ||
                targetStatus == TaskStatus.CANCELLED ||
                (TaskStatus.fromWire(task.status) == TaskStatus.IN_REVIEW && targetStatus != TaskStatus.IN_REVIEW)) &&
            !canReview
        ) {
            return Result.failure(
                SecurityException("Only an authorised reviewer can complete, revise, or cancel this task.")
            )
        }

        val clampedProgress = if (targetStatus == TaskStatus.COMPLETED) 100L else progressPercent.coerceIn(0L, 100L)
        val taskRef = db.collection("tasks").document(task.id)
        val rule = TaskRecurrenceRule.fromWire(task.recurrenceRule)

        if (targetStatus != TaskStatus.COMPLETED || rule == TaskRecurrenceRule.NONE) {
            val updates = mutableMapOf<String, Any?>(
                "status" to targetStatus.wire,
                "progressPercent" to clampedProgress,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (targetStatus == TaskStatus.COMPLETED) {
                updates["completedByUid"] = uid
                updates["completedAt"] = FieldValue.serverTimestamp()
            }
            taskRef.update(updates.filterValues { it != null }).await()
            return Result.success(null)
        }

        val nextDeadline = computeNextTaskDeadline(task.deadline, rule)
            ?: return Result.failure(IllegalArgumentException("Cannot compute next recurring deadline."))
        val seriesId = task.recurrenceSeriesId.ifBlank { task.id }
        val lockKey = "${seriesId}_$nextDeadline"
        val lockRef = db.collection("task_recurrence_keys").document(lockKey)
        val counterRef = db.collection("counters").document("task_code")
        val nextTaskRef = db.collection("tasks").document()

        val spawnedCode = db.runTransaction { tx ->
            val currentSnap = tx.get(taskRef)
            val lockSnap = tx.get(lockRef)
            val counterSnap = tx.get(counterRef)

            tx.update(
                taskRef,
                mapOf(
                    "status" to TaskStatus.COMPLETED.wire,
                    "progressPercent" to 100L,
                    "completedByUid" to uid,
                    "completedAt" to FieldValue.serverTimestamp(),
                    "nextOccurrenceCreated" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val alreadyCreated = currentSnap.getBoolean("nextOccurrenceCreated") == true || lockSnap.exists()
            if (alreadyCreated) {
                null
            } else {
                val nextSeq = if (counterSnap.exists()) (counterSnap.getLong("nextValue") ?: 0L) + 1L else 1L
                val code = formatTaskCode(nextSeq)
                tx.set(
                    counterRef,
                    mapOf("nextValue" to nextSeq, "updatedAt" to FieldValue.serverTimestamp())
                )
                tx.set(
                    lockRef,
                    mapOf(
                        "seriesId" to seriesId,
                        "dueDate" to nextDeadline,
                        "taskId" to nextTaskRef.id,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    nextTaskRef,
                    mapOf(
                        "taskCode" to code,
                        "title" to task.title.take(160),
                        "projectId" to task.projectId.take(128),
                        "projectName" to task.projectName.take(140),
                        "clientUserUid" to task.clientUserUid.take(128),
                        "assigneeUids" to task.assigneeUids.distinct().take(30),
                        "assigneeNames" to task.assigneeNames.take(30),
                        "teamLeaderUid" to task.teamLeaderUid.take(128),
                        "teamLeaderName" to task.teamLeaderName.take(120),
                        "priority" to ProjectPriority.fromWire(task.priority).wire,
                        "status" to TaskStatus.TO_DO.wire,
                        "description" to task.description.take(4000),
                        "deadline" to nextDeadline,
                        "progressPercent" to 0L,
                        "clientVisible" to task.clientVisible,
                        "recurrenceRule" to rule.wire,
                        "recurrenceSeriesId" to seriesId,
                        "occurrenceKey" to lockKey,
                        "nextOccurrenceCreated" to false,
                        "activeTimerByUid" to "",
                        "totalMinutesLogged" to 0L,
                        "completedByUid" to "",
                        "isArchived" to false,
                        "createdByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                code
            }
        }.await()

        Result.success(spawnedCode)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "tasks/${task.id}")
        Result.failure(e)
    }

    suspend fun updateProgress(taskId: String, progressPercent: Long): Result<Unit> = try {
        requireUserId()
        db.collection("tasks").document(taskId).update(
            mapOf(
                "progressPercent" to progressPercent.coerceIn(0L, 100L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "tasks/$taskId")
        Result.failure(e)
    }

    suspend fun setTaskArchived(taskId: String, archived: Boolean): Result<Unit> = try {
        requireUserId()
        db.collection("tasks").document(taskId).update(
            mapOf(
                "isArchived" to archived,
                "archivedAt" to if (archived) FieldValue.serverTimestamp() else null,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "tasks/$taskId")
        Result.failure(e)
    }

    suspend fun addChecklistItem(taskId: String, title: String): Result<Unit> = try {
        val uid = requireUserId()
        val clean = title.trim().take(200)
        require(clean.isNotEmpty()) { "Checklist item title is required." }
        db.collection("tasks").document(taskId).collection("checklist").document()
            .set(
                mapOf(
                    "title" to clean,
                    "isDone" to false,
                    "createdByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "tasks/$taskId/checklist")
        Result.failure(e)
    }

    suspend fun toggleChecklistItem(taskId: String, item: TaskChecklistItemDoc): Result<Unit> = try {
        requireUserId()
        db.collection("tasks").document(taskId).collection("checklist").document(item.id)
            .update(
                mapOf(
                    "isDone" to !item.isDone,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "tasks/$taskId/checklist/${item.id}")
        Result.failure(e)
    }

    suspend fun addTaskFileLink(
        taskId: String,
        title: String,
        category: String,
        url: String
    ): Result<Unit> = try {
        val uid = requireUserId()
        val cleanTitle = title.trim().take(160)
        require(cleanTitle.isNotEmpty()) { "File title is required." }
        val cleanUrl = url.trim()
        require(isValidHttpsUrl(cleanUrl)) { "File link must start with https://" }
        db.collection("tasks").document(taskId).collection("files").document()
            .set(
                mapOf(
                    "title" to cleanTitle,
                    "category" to category.trim().ifBlank { "Asset" }.take(60),
                    "url" to cleanUrl,
                    "uploadedByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "tasks/$taskId/files")
        Result.failure(e)
    }

    suspend fun removeTaskFileLink(taskId: String, fileId: String): Result<Unit> = try {
        requireUserId()
        db.collection("tasks").document(taskId).collection("files").document(fileId)
            .delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "tasks/$taskId/files/$fileId")
        Result.failure(e)
    }

    suspend fun postTaskComment(
        taskId: String,
        body: String,
        isInternal: Boolean,
        actorRole: String
    ): Result<Unit> = try {
        val uid = requireUserId()
        val clean = body.trim().take(2000)
        require(clean.isNotEmpty()) { "Comment cannot be empty." }
        val effectiveInternal = if (actorRole == "client") false else isInternal
        db.collection("tasks").document(taskId).collection("comments").document()
            .set(
                mapOf(
                    "authorUid" to uid,
                    "authorEmail" to requireActorEmail(),
                    "authorRole" to actorRole,
                    "body" to clean,
                    "isInternal" to effectiveInternal,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "tasks/$taskId/comments")
        Result.failure(e)
    }

    suspend fun startTimer(taskId: String): Result<Unit> = try {
        val uid = requireUserId()
        db.collection("tasks").document(taskId).update(
            mapOf(
                "activeTimerStartedAt" to FieldValue.serverTimestamp(),
                "activeTimerByUid" to uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "tasks/$taskId")
        Result.failure(e)
    }

    /** Stops an active timer, writes an immutable time_entry (min 1m), and updates totalMinutesLogged atomically. */
    suspend fun stopTimerAndLog(task: TaskDoc, note: String): Result<Long> = try {
        val uid = requireUserId()
        val started = task.activeTimerStartedAt
            ?: return Result.failure(IllegalStateException("No active timer running."))
        val elapsedMs = max(60_000L, System.currentTimeMillis() - started.toDate().time)
        val loggedMinutes = (elapsedMs / 60_000L).coerceIn(1L, 1440L)

        val taskRef = db.collection("tasks").document(task.id)
        val entryRef = taskRef.collection("time_entries").document()
        val batch = db.batch()
        batch.set(
            entryRef,
            mapOf(
                "userUid" to uid,
                "userEmail" to requireActorEmail(),
                "minutes" to loggedMinutes,
                "mode" to "timer",
                "note" to note.trim().ifBlank { "Timer session" }.take(500),
                "workDate" to todayIsoDateIst(),
                "startedAt" to started,
                "endedAt" to FieldValue.serverTimestamp(),
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        batch.update(
            taskRef,
            mapOf(
                "activeTimerStartedAt" to null,
                "activeTimerByUid" to "",
                "totalMinutesLogged" to (task.totalMinutesLogged + loggedMinutes),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
        Result.success(loggedMinutes)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "tasks/${task.id}/time_entries")
        Result.failure(e)
    }

    suspend fun logManualTimeEntry(
        task: TaskDoc,
        minutes: Long,
        workDate: String,
        note: String
    ): Result<Unit> = try {
        val uid = requireUserId()
        require(minutes in 1L..1440L) { "Minutes must be between 1 and 1440." }
        require(isValidIsoDateString(workDate)) { "Work date must be a valid YYYY-MM-DD date." }

        val taskRef = db.collection("tasks").document(task.id)
        val entryRef = taskRef.collection("time_entries").document()
        val batch = db.batch()
        batch.set(
            entryRef,
            mapOf(
                "userUid" to uid,
                "userEmail" to requireActorEmail(),
                "minutes" to minutes,
                "mode" to "manual",
                "note" to note.trim().take(500),
                "workDate" to workDate.trim(),
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        batch.update(
            taskRef,
            mapOf(
                "totalMinutesLogged" to (task.totalMinutesLogged + minutes),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "tasks/${task.id}/time_entries")
        Result.failure(e)
    }
}
