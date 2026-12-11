package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AsyncActionState
import com.example.data.DateTimeFormatters
import com.example.data.TaskItem
import com.example.data.UiState
import com.example.ui.components.EmptyTasksPlaceholder
import com.example.ui.components.PriorityPill
import com.example.ui.components.ScoreProgressRing
import com.example.ui.components.priorityAccentColor

@Composable
fun AiFocusScreen(
    tasksState: UiState<List<TaskItem>>,
    aiPrioritizeState: AsyncActionState,
    isWideLayout: Boolean,
    onRunAiPrioritize: () -> Unit,
    onToggleComplete: (TaskItem) -> Unit,
    onInspectTask: (TaskItem) -> Unit,
    onOpenNewTask: () -> Unit,
    modifier: Modifier = Modifier
) {
    val allTasks = (tasksState as? UiState.Success)?.data.orEmpty()
    val rankedActive = allTasks
        .filter { !it.completed }
        .sortedWith(
            compareByDescending<TaskItem> { it.aiScore }
                .thenBy { it.priorityEnum().sortRank }
                .thenBy { if (it.dueAtMillis > 0L) it.dueAtMillis else Long.MAX_VALUE }
        )

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 1040.dp)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // AI Command Hero Card
            item(key = "ai_command_hero") {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "AI Focus Engine",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "Gemini evaluates every open deadline, task effort, and category to rank your highest-leverage work and tune smart alert lead times.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (aiPrioritizeState is AsyncActionState.Error) {
                            Surface(
                                color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                                shape = MaterialTheme.shapes.small
                            ) {
                                Text(
                                    text = aiPrioritizeState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        } else if (aiPrioritizeState is AsyncActionState.Success) {
                            Surface(
                                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                                shape = MaterialTheme.shapes.small
                            ) {
                                Text(
                                    text = aiPrioritizeState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        Button(
                            onClick = onRunAiPrioritize,
                            enabled = aiPrioritizeState !is AsyncActionState.Loading && rankedActive.isNotEmpty(),
                            modifier = Modifier.testTag("ai_focus_recalculate_button")
                        ) {
                            if (aiPrioritizeState is AsyncActionState.Loading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(10.dp))
                                Text("Analyzing ${rankedActive.size} tasks…")
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Re-prioritize ${rankedActive.size} Active Tasks")
                            }
                        }
                    }
                }
            }

            if (rankedActive.isEmpty()) {
                item(key = "ai_focus_empty") {
                    EmptyTasksPlaceholder(
                        title = "No active tasks to rank",
                        subtitle = "Add your upcoming tasks and deadlines to build an AI-prioritized focus queue.",
                        actionLabel = "Add Task",
                        onAction = onOpenNewTask
                    )
                }
            } else {
                val topThree = rankedActive.take(3)
                val remaining = rankedActive.drop(3)

                item(key = "top_focus_heading") {
                    Text(
                        text = "Top Focus Queue",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                if (isWideLayout) {
                    item(key = "top_focus_grid") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            topThree.forEachIndexed { idx, task ->
                                FocusSpotlightCard(
                                    rank = idx + 1,
                                    task = task,
                                    onComplete = { onToggleComplete(task) },
                                    onInspect = { onInspectTask(task) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                } else {
                    items(topThree.mapIndexed { i, t -> i to t }, key = { (_, t) -> "spot_${t.id}" }) { (idx, task) ->
                        FocusSpotlightCard(
                            rank = idx + 1,
                            task = task,
                            onComplete = { onToggleComplete(task) },
                            onInspect = { onInspectTask(task) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                if (remaining.isNotEmpty()) {
                    item(key = "next_up_heading") {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Up Next in Queue (${remaining.size})",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    items(remaining, key = { "next_${it.id}" }) { task ->
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            onClick = { onInspectTask(task) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                ScoreProgressRing(
                                    score = task.aiScore,
                                    size = 48.dp,
                                    strokeWidth = 5.dp,
                                    accentColor = priorityAccentColor(task.priorityEnum())
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = task.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = task.aiReason.ifBlank {
                                            "${task.categoryEnum().label} · ${DateTimeFormatters.formatDeadlineBadge(task.dueAtMillis)}"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                PriorityPill(priority = task.priorityEnum())
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FocusSpotlightCard(
    rank: Int,
    task: TaskItem,
    onComplete: () -> Unit,
    onInspect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = priorityAccentColor(task.priorityEnum())
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.5.dp, accent.copy(alpha = 0.45f)),
        onClick = onInspect
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    color = accent.copy(alpha = 0.14f),
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = "#$rank FOCUS",
                        style = MaterialTheme.typography.labelMedium,
                        color = accent,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                ScoreProgressRing(
                    score = task.aiScore,
                    size = 54.dp,
                    strokeWidth = 5.dp,
                    accentColor = accent
                )
            }

            Text(
                text = task.title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PriorityPill(priority = task.priorityEnum())
                Text(
                    text = "${task.estimatedMinutes}m · ${DateTimeFormatters.formatDeadlineBadge(task.dueAtMillis)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (task.aiReason.isNotBlank()) {
                Text(
                    text = task.aiReason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (task.hasDeadline() && task.reminderEnabled) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.NotificationsActive,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Smart alert ${DateTimeFormatters.formatLeadMinutes(task.aiSuggestedLeadMinutes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            FilledTonalButton(
                onClick = onComplete,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("Mark Complete")
            }
        }
    }
}
