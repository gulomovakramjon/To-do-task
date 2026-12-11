package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiTaskPriorityResult
import com.example.data.AlertPreferences
import com.example.data.AsyncActionState
import com.example.data.CadenceAiService
import com.example.data.CadenceRepository
import com.example.data.DateTimeFormatters
import com.example.data.TaskCategory
import com.example.data.TaskDraft
import com.example.data.TaskItem
import com.example.data.UiState
import com.example.data.WeeklyReport
import com.example.notifications.SmartNotificationScheduler
import com.example.widget.WidgetCacheStore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class TaskFilterTab(val label: String) {
    ALL("All"),
    URGENT("Urgent"),
    TODAY("Today"),
    COMPLETED("Done")
}

enum class TaskSortMode(val label: String) {
    AI_PRIORITY("AI Priority"),
    DEADLINE("Deadline"),
    EFFORT("Duration")
}

class CadenceViewModel(
    private val repository: CadenceRepository,
    private val aiService: CadenceAiService,
    private val notificationScheduler: SmartNotificationScheduler,
    private val widgetCacheStore: WidgetCacheStore,
    val currentUserId: String
) : ViewModel() {

    val tasksState: StateFlow<UiState<List<TaskItem>>> = repository.observeTasks(currentUserId)
        .map<List<TaskItem>, UiState<List<TaskItem>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            Log.w(TAG, "Error observing tasks", root)
            emit(UiState.Error(root.message ?: "Failed to sync tasks"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    val reportsState: StateFlow<UiState<List<WeeklyReport>>> = repository.observeWeeklyReports(currentUserId)
        .map<List<WeeklyReport>, UiState<List<WeeklyReport>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            Log.w(TAG, "Error observing weekly reports", root)
            emit(UiState.Error(root.message ?: "Failed to load weekly reports"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    val preferencesState: StateFlow<AlertPreferences> = repository.observeAlertPreferences(currentUserId)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing alert preferences", firestoreError ?: error)
            emit(AlertPreferences(userId = currentUserId))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = AlertPreferences(userId = currentUserId)
        )

    private val _filterTab = MutableStateFlow(TaskFilterTab.ALL)
    val filterTab: StateFlow<TaskFilterTab> = _filterTab.asStateFlow()

    private val _selectedCategory = MutableStateFlow<TaskCategory?>(null)
    val selectedCategory: StateFlow<TaskCategory?> = _selectedCategory.asStateFlow()

    private val _sortMode = MutableStateFlow(TaskSortMode.AI_PRIORITY)
    val sortMode: StateFlow<TaskSortMode> = _sortMode.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedTaskId = MutableStateFlow<String?>(null)
    val selectedTaskId: StateFlow<String?> = _selectedTaskId.asStateFlow()

    private val _aiPrioritizeState = MutableStateFlow<AsyncActionState>(AsyncActionState.Idle)
    val aiPrioritizeState: StateFlow<AsyncActionState> = _aiPrioritizeState.asStateFlow()

    private val _aiReportState = MutableStateFlow<AsyncActionState>(AsyncActionState.Idle)
    val aiReportState: StateFlow<AsyncActionState> = _aiReportState.asStateFlow()

    private val _aiSuggestionLoading = MutableStateFlow(false)
    val aiSuggestionLoading: StateFlow<Boolean> = _aiSuggestionLoading.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    init {
        viewModelScope.launch {
            combine(tasksState, preferencesState) { taskUi, prefs ->
                (taskUi as? UiState.Success)?.data to prefs
            }.collect { (tasks, prefs) ->
                if (tasks != null) {
                    widgetCacheStore.saveAndRefresh(tasks)
                    notificationScheduler.syncScheduledAlerts(tasks, prefs)
                }
            }
        }
    }

    fun setFilterTab(tab: TaskFilterTab) {
        _filterTab.value = tab
    }

    fun setCategoryFilter(category: TaskCategory?) {
        _selectedCategory.value = category
    }

    fun setSortMode(mode: TaskSortMode) {
        _sortMode.value = mode
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectTask(taskId: String?) {
        _selectedTaskId.value = taskId
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun dismissAiPrioritizeStatus() {
        _aiPrioritizeState.value = AsyncActionState.Idle
    }

    fun dismissAiReportStatus() {
        _aiReportState.value = AsyncActionState.Idle
    }

    fun saveTask(draft: TaskDraft, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            val result = if (draft.editingTaskId.isNullOrBlank()) {
                repository.createTask(currentUserId, draft).map { }
            } else {
                val existing = (tasksState.value as? UiState.Success)?.data
                    ?.firstOrNull { it.id == draft.editingTaskId }
                repository.updateTask(
                    userId = currentUserId,
                    taskId = draft.editingTaskId,
                    draft = draft,
                    existingCompleted = existing?.completed ?: false,
                    existingCompletedAt = existing?.completedAtMillis ?: 0L
                )
            }
            result.onSuccess {
                _snackbarMessage.value = if (draft.editingTaskId.isNullOrBlank()) {
                    "Task added & synced"
                } else {
                    "Task updated"
                }
                onSuccess()
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Failed to save task"
            }
        }
    }

    fun toggleTaskCompleted(task: TaskItem) {
        viewModelScope.launch {
            val next = !task.completed
            repository.toggleTaskCompleted(currentUserId, task.id, next)
                .onSuccess {
                    _snackbarMessage.value = if (next) "Completed: ${task.title}" else "Reopened: ${task.title}"
                }
                .onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Could not update task"
                }
        }
    }

    fun deleteTask(taskId: String) {
        viewModelScope.launch {
            repository.deleteTask(currentUserId, taskId)
                .onSuccess {
                    if (_selectedTaskId.value == taskId) {
                        _selectedTaskId.value = null
                    }
                    _snackbarMessage.value = "Task deleted"
                }
                .onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Could not delete task"
                }
        }
    }

    fun runAiPrioritization() {
        val currentTasks = (tasksState.value as? UiState.Success)?.data.orEmpty()
        val activeTasks = currentTasks.filter { !it.completed }
        if (activeTasks.isEmpty()) {
            _snackbarMessage.value = "Add at least one active task to run AI prioritization."
            return
        }

        viewModelScope.launch {
            _aiPrioritizeState.value = AsyncActionState.Loading
            try {
                val decisions = aiService.prioritizeTasks(activeTasks)
                if (decisions.isEmpty()) {
                    _aiPrioritizeState.value = AsyncActionState.Error("AI did not return task updates. Try again.")
                    return@launch
                }
                repository.applyAiPrioritizationBatch(currentUserId, decisions)
                    .onSuccess { count ->
                        _aiPrioritizeState.value = AsyncActionState.Success(
                            "AI prioritized $count active task${if (count == 1) "" else "s"} and optimized alert timing."
                        )
                        _snackbarMessage.value = "AI prioritized $count tasks"
                    }
                    .onFailure { err ->
                        _aiPrioritizeState.value = AsyncActionState.Error(
                            err.localizedMessage ?: "Failed to save AI priorities."
                        )
                    }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI prioritization timed out", e)
                _aiPrioritizeState.value = AsyncActionState.Error("AI request timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI prioritization failed", e)
                _aiPrioritizeState.value = AsyncActionState.Error(
                    e.localizedMessage ?: "AI prioritization failed."
                )
            }
        }
    }

    fun suggestSingleTaskPriority(
        draft: TaskDraft,
        onResult: (AiTaskPriorityResult) -> Unit
    ) {
        if (draft.title.isBlank()) {
            _snackbarMessage.value = "Enter a task title first for AI priority suggestion."
            return
        }
        viewModelScope.launch {
            _aiSuggestionLoading.value = true
            try {
                val result = aiService.analyzeSingleTask(
                    title = draft.title,
                    notes = draft.notes,
                    category = draft.category,
                    dueAtMillis = draft.dueAtMillis,
                    estimatedMinutes = draft.estimatedMinutes
                )
                onResult(result)
                _snackbarMessage.value = "AI suggested ${result.priority.label} (${result.aiScore}/100)"
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Single task AI suggestion timed out", e)
                _snackbarMessage.value = "AI suggestion timed out. Try again."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Single task AI suggestion failed", e)
                _snackbarMessage.value = e.localizedMessage ?: "AI suggestion failed."
            } finally {
                _aiSuggestionLoading.value = false
            }
        }
    }

    fun generateWeeklyReport() {
        val currentTasks = (tasksState.value as? UiState.Success)?.data.orEmpty()
        if (currentTasks.isEmpty()) {
            _snackbarMessage.value = "Create and track a few tasks first to generate a weekly report."
            return
        }

        viewModelScope.launch {
            _aiReportState.value = AsyncActionState.Loading
            try {
                val metrics = DateTimeFormatters.computeWeeklyMetrics(currentTasks)
                val aiReport = aiService.generateWeeklyProductivityReport(
                    tasks = currentTasks,
                    weekLabel = metrics.weekLabel,
                    metrics = metrics
                )
                repository.saveWeeklyReport(
                    userId = currentUserId,
                    weekLabel = metrics.weekLabel,
                    completedCount = metrics.completedTasks,
                    totalCount = metrics.totalTasks,
                    urgentOnTimeCount = metrics.urgentOnTimeCount,
                    aiReport = aiReport
                ).onSuccess {
                    _aiReportState.value = AsyncActionState.Success("Weekly AI report generated & synced.")
                    _snackbarMessage.value = "Weekly report saved"
                }.onFailure { err ->
                    _aiReportState.value = AsyncActionState.Error(
                        err.localizedMessage ?: "Failed to save weekly report."
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Weekly report AI generation timed out", e)
                _aiReportState.value = AsyncActionState.Error("Report generation timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Weekly report AI generation failed", e)
                _aiReportState.value = AsyncActionState.Error(
                    e.localizedMessage ?: "Weekly report generation failed."
                )
            }
        }
    }

    fun updateAlertPreferences(updated: AlertPreferences) {
        viewModelScope.launch {
            repository.saveAlertPreferences(currentUserId, updated)
                .onSuccess {
                    _snackbarMessage.value = "Smart alert settings synced"
                }
                .onFailure { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Failed to save alert settings"
                }
        }
    }

    fun sendTestSmartAlert() {
        val tasks = (tasksState.value as? UiState.Success)?.data.orEmpty()
        val topUrgent = tasks.filter { !it.completed }.maxByOrNull { it.aiScore }
        val sent = notificationScheduler.sendTestSmartAlert(topUrgent)
        _snackbarMessage.value = if (sent) {
            "Test urgent deadline alert sent!"
        } else {
            "Enable notification permission above to receive alerts."
        }
    }

    fun clearWidgetOnSignOut() {
        widgetCacheStore.clearAndRefresh()
    }

    companion object {
        private const val TAG = "CadenceViewModel"
        private const val STOP_TIMEOUT_MS = 5000L
    }
}
