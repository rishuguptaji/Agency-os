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
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Phase 9 Firestore repository for private per-recipient Notifications and
 * self-only notification preferences. Email and Push stay honestly marked
 * "not_configured" until SMTP/FCM server providers are provisioned.
 */
class NotificationsFirestoreRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) throw IllegalStateException("User must be signed in.")
        return uid
    }

    fun observeNotifications(userId: String): Flow<List<NotificationDoc>> =
        db.collection("notifications")
            .whereEqualTo("recipientUid", userId)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull {
                    it.toObject(NotificationDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.sortedByDescending { it.createdAt?.seconds ?: 0L }
            }

    fun observePreferences(userId: String): Flow<NotificationPreferencesDoc> =
        db.collection("notification_preferences").document(userId)
            .snapshots()
            .map { snap ->
                snap.toObject(NotificationPreferencesDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: NotificationPreferencesDoc()
            }

    suspend fun markRead(notificationId: String): Result<Unit> = try {
        requireUserId()
        db.collection("notifications").document(notificationId).update(
            mapOf(
                "isRead" to true,
                "inAppStatus" to "read",
                "readAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "notifications/$notificationId")
        Result.failure(e)
    }

    suspend fun markAllRead(unreadIds: List<String>): Result<Unit> = try {
        requireUserId()
        if (unreadIds.isEmpty()) return Result.success(Unit)
        val batch = db.batch()
        unreadIds.take(400).forEach { id ->
            batch.update(
                db.collection("notifications").document(id),
                mapOf(
                    "isRead" to true,
                    "inAppStatus" to "read",
                    "readAt" to FieldValue.serverTimestamp()
                )
            )
        }
        batch.commit().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "notifications")
        Result.failure(e)
    }

    suspend fun savePreferences(
        userId: String,
        inAppEnabled: Boolean,
        emailEnabled: Boolean,
        pushEnabled: Boolean,
        mutedEventTypes: List<String>,
        quietHoursStart: String,
        quietHoursEnd: String
    ): Result<Unit> = try {
        val uid = requireUserId()
        require(uid == userId) { "Cannot update another user's preferences." }
        val timeRegex = Regex("^([01][0-9]|2[0-3]):[0-5][0-9]$")
        val start = quietHoursStart.trim()
        val end = quietHoursEnd.trim()
        require(start.isEmpty() || timeRegex.matches(start)) { "Invalid start time (HH:MM)." }
        require(end.isEmpty() || timeRegex.matches(end)) { "Invalid end time (HH:MM)." }

        db.collection("notification_preferences").document(userId).set(
            mapOf(
                "inAppEnabled" to inAppEnabled,
                "emailEnabled" to emailEnabled,
                "pushEnabled" to pushEnabled,
                "mutedEventTypes" to mutedEventTypes.distinct().take(20),
                "quietHoursStart" to start,
                "quietHoursEnd" to end,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "notification_preferences/$userId")
        Result.failure(e)
    }

    /**
     * Emits an in-app notification using deterministic dedupeKey doc ID when safe,
     * preserving honest "not_configured" status for Email and Push channels.
     */
    suspend fun emitInAppNotification(
        recipientUid: String,
        eventType: NotificationEventType,
        title: String,
        body: String,
        entityType: String,
        entityId: String,
        dedupeKey: String
    ): Result<Unit> = try {
        requireUserId()
        val docId = dedupeKey.replace(Regex("[^A-Za-z0-9_-]"), "_").take(120)
        db.collection("notifications").document(docId).set(
            mapOf(
                "recipientUid" to recipientUid,
                "eventType" to eventType.wire,
                "title" to title.trim().take(160),
                "body" to body.trim().take(1000),
                "entityType" to entityType.trim().take(60),
                "entityId" to entityId.trim().take(128),
                "dedupeKey" to dedupeKey.trim().take(200),
                "inAppStatus" to "delivered",
                "emailStatus" to "not_configured",
                "pushStatus" to "not_configured",
                "isRead" to false,
                "readAt" to null,
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "notifications")
        Result.failure(e)
    }
}
