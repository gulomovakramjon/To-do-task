package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class TaskPriority(val label: String, val sortRank: Int) {
    CRITICAL("Critical", 0),
    HIGH("High", 1),
    MEDIUM("Medium", 2),
    LOW("Low", 3);

    companion object {
        fun fromRaw(raw: String?): TaskPriority =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MEDIUM
    }
}

enum class TaskCategory(val label: String) {
    WORK("Work"),
    PERSONAL("Personal"),
    HEALTH("Health"),
    LEARNING("Learning"),
    ERRANDS("Errands");

    companion object {
        fun fromRaw(raw: String?): TaskCategory =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: WORK
    }
}

@Keep
@IgnoreExtraProperties
data class TaskItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val notes: String = "",
    val category: String = TaskCategory.WORK.name,
    val priority: String = TaskPriority.MEDIUM.name,
    val completed: Boolean = false,
    val dueAtMillis: Long = 0L,
    val estimatedMinutes: Int = 30,
    val aiScore: Int = 50,
    val aiReason: String = "",
    val aiSuggestedLeadMinutes: Int = 60,
    val reminderEnabled: Boolean = true,
    val completedAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun priorityEnum(): TaskPriority = TaskPriority.fromRaw(priority)
    fun categoryEnum(): TaskCategory = TaskCategory.fromRaw(category)
    fun hasDeadline(): Boolean = dueAtMillis > 0L
}

@Keep
@IgnoreExtraProperties
data class WeeklyReport(
    @DocumentId val id: String = "",
    val userId: String = "",
    val weekLabel: String = "",
    val productivityScore: Int = 0,
    val completedCount: Int = 0,
    val totalCount: Int = 0,
    val urgentOnTimeCount: Int = 0,
    val headline: String = "",
    val summary: String = "",
    val strengths: List<String> = emptyList(),
    val recommendations: List<String> = emptyList(),
    val nextWeekFocus: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AlertPreferences(
    @DocumentId val id: String = "smart_alerts",
    val userId: String = "",
    val smartAlertsEnabled: Boolean = true,
    val urgentLeadMinutes: Int = 60,
    val highLeadMinutes: Int = 120,
    val quietHoursStart: Int = 22,
    val quietHoursEnd: Int = 7,
    val autoAiPrioritize: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class TaskDraft(
    val editingTaskId: String? = null,
    val title: String = "",
    val notes: String = "",
    val category: TaskCategory = TaskCategory.WORK,
    val priority: TaskPriority = TaskPriority.MEDIUM,
    val dueAtMillis: Long = 0L,
    val estimatedMinutes: Int = 30,
    val reminderEnabled: Boolean = true,
    val aiScore: Int = 50,
    val aiReason: String = "",
    val aiSuggestedLeadMinutes: Int = 60
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface AsyncActionState {
    data object Idle : AsyncActionState
    data object Loading : AsyncActionState
    data class Success(val message: String) : AsyncActionState
    data class Error(val message: String) : AsyncActionState
}
