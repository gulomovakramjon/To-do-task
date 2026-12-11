package com.example.data

import android.content.Context
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class CadenceRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireSignedInUser(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        check(uid == expectedUserId) { "Signed-in user changed; refusing cross-user operation." }
        return uid
    }

    fun observeTasks(userId: String): Flow<List<TaskItem>> = flow {
        val uid = requireSignedInUser(userId)
        val path = "users/$uid/tasks"
        emitAll(
            db.collection("users")
                .document(uid)
                .collection("tasks")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        TaskItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeWeeklyReports(userId: String): Flow<List<WeeklyReport>> = flow {
        val uid = requireSignedInUser(userId)
        val path = "users/$uid/weekly_reports"
        emitAll(
            db.collection("users")
                .document(uid)
                .collection("weekly_reports")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        WeeklyReport::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeAlertPreferences(userId: String): Flow<AlertPreferences> = flow {
        val uid = requireSignedInUser(userId)
        val path = "users/$uid/preferences/$PREF_DOC_ID"
        emitAll(
            db.collection("users")
                .document(uid)
                .collection("preferences")
                .document(PREF_DOC_ID)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            AlertPreferences::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ) ?: AlertPreferences(userId = uid)
                    } else {
                        AlertPreferences(userId = uid)
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createTask(userId: String, draft: TaskDraft): Result<String> {
        var docPath = "users/$userId/tasks"
        return try {
            val uid = requireSignedInUser(userId)
            val cleanTitle = draft.title.trim().take(140)
            require(cleanTitle.isNotEmpty()) { "Task title cannot be empty." }
            val cleanNotes = draft.notes.trim().take(1000)
            val cleanMinutes = draft.estimatedMinutes.coerceIn(5, 480)
            val cleanDue = draft.dueAtMillis.coerceAtLeast(0L)
            val cleanAiScore = draft.aiScore.coerceIn(0, 100)
            val cleanAiReason = draft.aiReason.trim().take(240)
            val cleanLead = draft.aiSuggestedLeadMinutes.coerceIn(0, 1440)

            val docRef = db.collection("users").document(uid).collection("tasks").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "title" to cleanTitle,
                "notes" to cleanNotes,
                "category" to draft.category.name,
                "priority" to draft.priority.name,
                "completed" to false,
                "dueAtMillis" to cleanDue,
                "estimatedMinutes" to cleanMinutes,
                "aiScore" to cleanAiScore,
                "aiReason" to cleanAiReason,
                "aiSuggestedLeadMinutes" to cleanLead,
                "reminderEnabled" to draft.reminderEnabled,
                "completedAtMillis" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateTask(userId: String, taskId: String, draft: TaskDraft, existingCompleted: Boolean, existingCompletedAt: Long): Result<Unit> {
        val docPath = "users/$userId/tasks/$taskId"
        return try {
            val uid = requireSignedInUser(userId)
            require(taskId.isNotBlank()) { "Task ID must not be blank." }
            val cleanTitle = draft.title.trim().take(140)
            require(cleanTitle.isNotEmpty()) { "Task title cannot be empty." }

            val docRef = db.collection("users").document(uid).collection("tasks").document(taskId)
            val updates = mapOf(
                "title" to cleanTitle,
                "notes" to draft.notes.trim().take(1000),
                "category" to draft.category.name,
                "priority" to draft.priority.name,
                "completed" to existingCompleted,
                "dueAtMillis" to draft.dueAtMillis.coerceAtLeast(0L),
                "estimatedMinutes" to draft.estimatedMinutes.coerceIn(5, 480),
                "aiScore" to draft.aiScore.coerceIn(0, 100),
                "aiReason" to draft.aiReason.trim().take(240),
                "aiSuggestedLeadMinutes" to draft.aiSuggestedLeadMinutes.coerceIn(0, 1440),
                "reminderEnabled" to draft.reminderEnabled,
                "completedAtMillis" to existingCompletedAt.coerceAtLeast(0L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleTaskCompleted(userId: String, taskId: String, completed: Boolean): Result<Unit> {
        val docPath = "users/$userId/tasks/$taskId"
        return try {
            val uid = requireSignedInUser(userId)
            require(taskId.isNotBlank()) { "Task ID must not be blank." }
            val docRef = db.collection("users").document(uid).collection("tasks").document(taskId)
            val completedMillis = if (completed) System.currentTimeMillis() else 0L
            docRef.update(
                mapOf(
                    "completed" to completed,
                    "completedAtMillis" to completedMillis,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun applyAiPrioritizationBatch(
        userId: String,
        results: List<AiTaskPriorityResult>
    ): Result<Int> {
        val basePath = "users/$userId/tasks"
        return try {
            val uid = requireSignedInUser(userId)
            if (results.isEmpty()) return Result.success(0)
            val batch = db.batch()
            var count = 0
            results.forEach { item ->
                if (item.taskId.isNotBlank()) {
                    val docRef = db.collection("users")
                        .document(uid)
                        .collection("tasks")
                        .document(item.taskId)
                    batch.update(
                        docRef,
                        mapOf(
                            "priority" to item.priority.name,
                            "aiScore" to item.aiScore.coerceIn(0, 100),
                            "aiReason" to item.reason.trim().take(240),
                            "aiSuggestedLeadMinutes" to item.suggestedLeadMinutes.coerceIn(0, 1440),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    count++
                }
            }
            if (count > 0) {
                batch.commit().await()
            }
            Result.success(count)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, basePath)
            Result.failure(e)
        }
    }

    suspend fun deleteTask(userId: String, taskId: String): Result<Unit> {
        val docPath = "users/$userId/tasks/$taskId"
        return try {
            val uid = requireSignedInUser(userId)
            require(taskId.isNotBlank()) { "Task ID must not be blank." }
            db.collection("users").document(uid).collection("tasks").document(taskId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveWeeklyReport(
        userId: String,
        weekLabel: String,
        completedCount: Int,
        totalCount: Int,
        urgentOnTimeCount: Int,
        aiReport: AiWeeklyReportResult
    ): Result<String> {
        var docPath = "users/$userId/weekly_reports"
        return try {
            val uid = requireSignedInUser(userId)
            val docRef = db.collection("users").document(uid).collection("weekly_reports").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "weekLabel" to weekLabel.trim().take(60).ifEmpty { "This Week" },
                "productivityScore" to aiReport.productivityScore.coerceIn(0, 100),
                "completedCount" to completedCount.coerceIn(0, 10000),
                "totalCount" to totalCount.coerceIn(0, 10000),
                "urgentOnTimeCount" to urgentOnTimeCount.coerceIn(0, 10000),
                "headline" to aiReport.headline.trim().take(160).ifEmpty { "Weekly Rhythm Summary" },
                "summary" to aiReport.summary.trim().take(1000).ifEmpty { "Review of your tasks this week." },
                "strengths" to aiReport.strengths.take(6).map { it.trim().take(160) }.filter { it.isNotEmpty() },
                "recommendations" to aiReport.recommendations.take(6).map { it.trim().take(160) }.filter { it.isNotEmpty() },
                "nextWeekFocus" to aiReport.nextWeekFocus.trim().take(300),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveAlertPreferences(userId: String, prefs: AlertPreferences): Result<Unit> {
        val docPath = "users/$userId/preferences/$PREF_DOC_ID"
        return try {
            val uid = requireSignedInUser(userId)
            val docRef = db.collection("users")
                .document(uid)
                .collection("preferences")
                .document(PREF_DOC_ID)

            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "smartAlertsEnabled" to prefs.smartAlertsEnabled,
                        "urgentLeadMinutes" to prefs.urgentLeadMinutes.coerceIn(5, 1440),
                        "highLeadMinutes" to prefs.highLeadMinutes.coerceIn(5, 1440),
                        "quietHoursStart" to prefs.quietHoursStart.coerceIn(0, 23),
                        "quietHoursEnd" to prefs.quietHoursEnd.coerceIn(0, 23),
                        "autoAiPrioritize" to prefs.autoAiPrioritize,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "smartAlertsEnabled" to prefs.smartAlertsEnabled,
                        "urgentLeadMinutes" to prefs.urgentLeadMinutes.coerceIn(5, 1440),
                        "highLeadMinutes" to prefs.highLeadMinutes.coerceIn(5, 1440),
                        "quietHoursStart" to prefs.quietHoursStart.coerceIn(0, 23),
                        "quietHoursEnd" to prefs.quietHoursEnd.coerceIn(0, 23),
                        "autoAiPrioritize" to prefs.autoAiPrioritize,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    companion object {
        const val PREF_DOC_ID = "smart_alerts"
    }
}
