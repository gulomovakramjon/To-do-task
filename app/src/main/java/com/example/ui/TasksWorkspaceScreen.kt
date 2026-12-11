package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AiTaskPriorityResult
import com.example.data.AsyncActionState
import com.example.data.DateTimeFormatters
import com.example.data.TaskCategory
import com.example.data.TaskDraft
import com.example.data.TaskItem
import com.example.data.UiState
import com.example.ui.components.EmptyTasksPlaceholder
import com.example.ui.components.ScoreProgressRing
import com.example.ui.components.TaskItemCard

@Composable
fun TasksWorkspaceScreen(
    tasksState: UiState<List<TaskItem>>,
    filterTab: TaskFilterTab,
    selectedCategory: TaskCategory?,
    sortMode: TaskSortMode,
    searchQuery: String,
    selectedTaskId: String?,
    aiPrioritizeState: AsyncActionState,
    aiSuggestionLoading: Boolean,
    isExpandedLayout: Boolean,
    isCreatingInPane: Boolean,
    onFilterTabChange: (TaskFilterTab) -> Unit,
    onCategoryChange: (TaskCategory?) -> Unit,
    onSortModeChange: (TaskSortMode) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectTask: (TaskItem) -> Unit,
    onOpenNewTask: () -> Unit,
    onToggleComplete: (TaskItem) -> Unit,
    onRunAiPrioritize: () -> Unit,
    onDismissAiStatus: () -> Unit,
    onRequestAiSuggestion: (TaskDraft, (AiTaskPriorityResult) -> Unit) -> Unit,
    onSaveTask: (TaskDraft) -> Unit,
    onDeleteTask: (String) -> Unit,
    onCloseSidePane: () -> Unit,
    modifier: Modifier = Modifier
) {
    when (tasksState) {
        is UiState.Loading -> {
            Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator()
                    Text(
                        text = "Syncing your tasks…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        is UiState.Error -> {
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Unable to sync tasks",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.error
                        )
                        Text(
                            text = tasksState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        is UiState.Success -> {
            val allTasks = tasksState.data
            val filteredTasks = remember(allTasks, filterTab, selectedCategory, sortMode, searchQuery) {
                val now = System.currentTimeMillis()
                val q = searchQuery.trim().lowercase()
                allTasks
                    .filter { task ->
                        val matchesTab = when (filterTab) {
                            TaskFilterTab.ALL -> !task.completed
                            TaskFilterTab.URGENT -> DateTimeFormatters.isUrgentDeadline(task, now)
                            TaskFilterTab.TODAY -> !task.completed && DateTimeFormatters.isDueToday(task.dueAtMillis, now)
                            TaskFilterTab.COMPLETED -> task.completed
                        }
                        val matchesCat = selectedCategory == null || task.categoryEnum() == selectedCategory
                        val matchesSearch = q.isEmpty() ||
                            task.title.lowercase().contains(q) ||
                            task.notes.lowercase().contains(q) ||
                            task.aiReason.lowercase().contains(q)
                        matchesTab && matchesCat && matchesSearch
                    }
                    .let { list ->
                        when (sortMode) {
                            TaskSortMode.AI_PRIORITY -> list.sortedWith(
                                compareByDescending<TaskItem> { it.aiScore }
                                    .thenBy { it.priorityEnum().sortRank }
                                    .thenBy { if (it.dueAtMillis > 0L) it.dueAtMillis else Long.MAX_VALUE }
                            )
                            TaskSortMode.DEADLINE -> list.sortedWith(
                                compareBy<TaskItem> { if (it.dueAtMillis > 0L) it.dueAtMillis else Long.MAX_VALUE }
                                    .thenByDescending { it.aiScore }
                            )
                            TaskSortMode.EFFORT -> list.sortedWith(
                                compareBy<TaskItem> { it.estimatedMinutes }
                                    .thenByDescending { it.aiScore }
                            )
                        }
                    }
            }

            if (isExpandedLayout) {
                Row(
                    modifier = modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    TaskListPane(
                        allTasks = allTasks,
                        filteredTasks = filteredTasks,
                        filterTab = filterTab,
                        selectedCategory = selectedCategory,
                        sortMode = sortMode,
                        searchQuery = searchQuery,
                        selectedTaskId = selectedTaskId,
                        aiPrioritizeState = aiPrioritizeState,
                        onFilterTabChange = onFilterTabChange,
                        onCategoryChange = onCategoryChange,
                        onSortModeChange = onSortModeChange,
                        onSearchQueryChange = onSearchQueryChange,
                        onSelectTask = onSelectTask,
                        onOpenNewTask = onOpenNewTask,
                        onToggleComplete = onToggleComplete,
                        onRunAiPrioritize = onRunAiPrioritize,
                        onDismissAiStatus = onDismissAiStatus,
                        modifier = Modifier
                            .weight(1.15f)
                            .fillMaxHeight()
                    )

                    // Canonical Split-Pane Right Inspector / Editor for Tablet & Desktop
                    val selectedTask = allTasks.firstOrNull { it.id == selectedTaskId }
                    Surface(
                        modifier = Modifier
                            .weight(0.85f)
                            .fillMaxHeight(),
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        when {
                            isCreatingInPane -> {
                                TaskEditorContent(
                                    initialDraft = TaskDraft(),
                                    aiSuggestionLoading = aiSuggestionLoading,
                                    onRequestAiSuggestion = onRequestAiSuggestion,
                                    onSave = onSaveTask,
                                    onClose = onCloseSidePane
                                )
                            }
                            selectedTask != null -> {
                                TaskEditorContent(
                                    initialDraft = selectedTask.toDraft(),
                                    aiSuggestionLoading = aiSuggestionLoading,
                                    onRequestAiSuggestion = onRequestAiSuggestion,
                                    onSave = onSaveTask,
                                    onDelete = { onDeleteTask(selectedTask.id) },
                                    onClose = onCloseSidePane
                                )
                            }
                            else -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(28.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Text(
                                            text = "Task Inspector",
                                            style = MaterialTheme.typography.headlineMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Select any task on the left to inspect AI reasoning, adjust deadlines, or create a new task side-by-side.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Button(
                                            onClick = onOpenNewTask,
                                            modifier = Modifier.testTag("split_pane_new_task_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Add,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text("New Task")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                Box(
                    modifier = modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    TaskListPane(
                        allTasks = allTasks,
                        filteredTasks = filteredTasks,
                        filterTab = filterTab,
                        selectedCategory = selectedCategory,
                        sortMode = sortMode,
                        searchQuery = searchQuery,
                        selectedTaskId = selectedTaskId,
                        aiPrioritizeState = aiPrioritizeState,
                        onFilterTabChange = onFilterTabChange,
                        onCategoryChange = onCategoryChange,
                        onSortModeChange = onSortModeChange,
                        onSearchQueryChange = onSearchQueryChange,
                        onSelectTask = onSelectTask,
                        onOpenNewTask = onOpenNewTask,
                        onToggleComplete = onToggleComplete,
                        onRunAiPrioritize = onRunAiPrioritize,
                        onDismissAiStatus = onDismissAiStatus,
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 720.dp)
                            .padding(horizontal = 16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TaskListPane(
    allTasks: List<TaskItem>,
    filteredTasks: List<TaskItem>,
    filterTab: TaskFilterTab,
    selectedCategory: TaskCategory?,
    sortMode: TaskSortMode,
    searchQuery: String,
    selectedTaskId: String?,
    aiPrioritizeState: AsyncActionState,
    onFilterTabChange: (TaskFilterTab) -> Unit,
    onCategoryChange: (TaskCategory?) -> Unit,
    onSortModeChange: (TaskSortMode) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectTask: (TaskItem) -> Unit,
    onOpenNewTask: () -> Unit,
    onToggleComplete: (TaskItem) -> Unit,
    onRunAiPrioritize: () -> Unit,
    onDismissAiStatus: () -> Unit,
    modifier: Modifier = Modifier
) {
    val now = System.currentTimeMillis()
    val completedCount = allTasks.count { it.completed }
    val activeCount = allTasks.size - completedCount
    val urgentCount = allTasks.count { DateTimeFormatters.isUrgentDeadline(it, now) }
    val completionPct = if (allTasks.isEmpty()) 0 else (completedCount * 100) / allTasks.size

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Editorial Rhythm Summary Header Card
        item(key = "rhythm_header") {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    ScoreProgressRing(
                        score = completionPct,
                        size = 72.dp,
                        strokeWidth = 7.dp,
                        accentColor = MaterialTheme.colorScheme.primary,
                        label = "DONE%"
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (urgentCount > 0) "$urgentCount urgent deadline${if (urgentCount == 1) "" else "s"}" else "On rhythm today",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = "$activeCount active · $completedCount completed",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = onRunAiPrioritize,
                            enabled = aiPrioritizeState !is AsyncActionState.Loading && activeCount > 0,
                            modifier = Modifier.testTag("ai_prioritize_tasks_button"),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            if (aiPrioritizeState is AsyncActionState.Loading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Prioritizing…")
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("AI Prioritize")
                            }
                        }
                    }
                }
            }
        }

        // AI Status Banner (Success / Error)
        item(key = "ai_status_banner") {
            AnimatedVisibility(
                visible = aiPrioritizeState is AsyncActionState.Success || aiPrioritizeState is AsyncActionState.Error
            ) {
                val isError = aiPrioritizeState is AsyncActionState.Error
                val message = when (aiPrioritizeState) {
                    is AsyncActionState.Success -> aiPrioritizeState.message
                    is AsyncActionState.Error -> aiPrioritizeState.message
                    else -> ""
                }
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = if (isError) {
                        MaterialTheme.colorScheme.error.copy(alpha = 0.12f)
                    } else {
                        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (isError) MaterialTheme.colorScheme.error.copy(alpha = 0.4f) else MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onDismissAiStatus) {
                            Text("Dismiss")
                        }
                    }
                }
            }
        }

        // Search Bar
        item(key = "search_bar") {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = { Text("Search tasks, notes, or AI rationale…") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search") },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("task_search_input")
            )
        }

        // Filter & Sort Chips
        item(key = "filters_row") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TaskFilterTab.entries.forEach { tab ->
                        FilterChip(
                            selected = filterTab == tab,
                            onClick = { onFilterTabChange(tab) },
                            label = {
                                val countSuffix = when (tab) {
                                    TaskFilterTab.ALL -> " ($activeCount)"
                                    TaskFilterTab.URGENT -> if (urgentCount > 0) " ($urgentCount)" else ""
                                    TaskFilterTab.COMPLETED -> if (completedCount > 0) " ($completedCount)" else ""
                                    TaskFilterTab.TODAY -> ""
                                }
                                Text("${tab.label}$countSuffix")
                            },
                            modifier = Modifier.testTag("filter_tab_${tab.name}")
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Sort:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TaskSortMode.entries.forEach { mode ->
                        FilterChip(
                            selected = sortMode == mode,
                            onClick = { onSortModeChange(mode) },
                            label = { Text(mode.label) }
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { onCategoryChange(null) },
                        label = { Text("All Areas") }
                    )
                    TaskCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { onCategoryChange(if (selectedCategory == cat) null else cat) },
                            label = { Text(cat.label) }
                        )
                    }
                }
            }
        }

        // Tasks or Empty State
        if (filteredTasks.isEmpty()) {
            item(key = "empty_tasks") {
                val (emptyTitle, emptySub) = if (allTasks.isEmpty()) {
                    "Your slate is clear" to "Add your first daily task and let Cadence AI rank your deadlines and schedule smart alerts."
                } else {
                    "No matching tasks" to "Try clearing your active filter or add a new task to this view."
                }
                EmptyTasksPlaceholder(
                    title = emptyTitle,
                    subtitle = emptySub,
                    actionLabel = "Add Task",
                    onAction = onOpenNewTask
                )
            }
        } else {
            items(filteredTasks, key = { it.id }) { task ->
                TaskItemCard(
                    task = task,
                    isSelected = task.id == selectedTaskId,
                    onToggleComplete = { onToggleComplete(task) },
                    onClick = { onSelectTask(task) }
                )
            }
        }
    }
}
