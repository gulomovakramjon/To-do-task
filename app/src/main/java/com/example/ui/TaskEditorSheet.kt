package com.example.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AiTaskPriorityResult
import com.example.data.DateTimeFormatters
import com.example.data.TaskCategory
import com.example.data.TaskDraft
import com.example.data.TaskItem
import com.example.data.TaskPriority
import java.util.Calendar

fun TaskItem.toDraft(): TaskDraft = TaskDraft(
    editingTaskId = id,
    title = title,
    notes = notes,
    category = categoryEnum(),
    priority = priorityEnum(),
    dueAtMillis = dueAtMillis,
    estimatedMinutes = estimatedMinutes,
    reminderEnabled = reminderEnabled,
    aiScore = aiScore,
    aiReason = aiReason,
    aiSuggestedLeadMinutes = aiSuggestedLeadMinutes
)

@Composable
fun TaskEditorContent(
    initialDraft: TaskDraft,
    aiSuggestionLoading: Boolean,
    onRequestAiSuggestion: (TaskDraft, (AiTaskPriorityResult) -> Unit) -> Unit,
    onSave: (TaskDraft) -> Unit,
    onDelete: (() -> Unit)? = null,
    onClose: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isEditing = !initialDraft.editingTaskId.isNullOrBlank()

    var title by remember(initialDraft.editingTaskId, initialDraft.title) { mutableStateOf(initialDraft.title) }
    var notes by remember(initialDraft.editingTaskId, initialDraft.notes) { mutableStateOf(initialDraft.notes) }
    var category by remember(initialDraft.editingTaskId, initialDraft.category) { mutableStateOf(initialDraft.category) }
    var priority by remember(initialDraft.editingTaskId, initialDraft.priority) { mutableStateOf(initialDraft.priority) }
    var dueAtMillis by remember(initialDraft.editingTaskId, initialDraft.dueAtMillis) { mutableLongStateOf(initialDraft.dueAtMillis) }
    var estimatedMinutes by remember(initialDraft.editingTaskId, initialDraft.estimatedMinutes) { mutableIntStateOf(initialDraft.estimatedMinutes) }
    var reminderEnabled by remember(initialDraft.editingTaskId, initialDraft.reminderEnabled) { mutableStateOf(initialDraft.reminderEnabled) }
    var aiScore by remember(initialDraft.editingTaskId, initialDraft.aiScore) { mutableIntStateOf(initialDraft.aiScore) }
    var aiReason by remember(initialDraft.editingTaskId, initialDraft.aiReason) { mutableStateOf(initialDraft.aiReason) }
    var aiLeadMinutes by remember(initialDraft.editingTaskId, initialDraft.aiSuggestedLeadMinutes) { mutableIntStateOf(initialDraft.aiSuggestedLeadMinutes) }

    fun currentDraft() = TaskDraft(
        editingTaskId = initialDraft.editingTaskId,
        title = title,
        notes = notes,
        category = category,
        priority = priority,
        dueAtMillis = dueAtMillis,
        estimatedMinutes = estimatedMinutes,
        reminderEnabled = reminderEnabled,
        aiScore = aiScore,
        aiReason = aiReason,
        aiSuggestedLeadMinutes = aiLeadMinutes
    )

    fun openCustomDateTimePicker() {
        val cal = Calendar.getInstance().apply {
            timeInMillis = if (dueAtMillis > 0L) dueAtMillis else System.currentTimeMillis() + 3_600_000L
        }
        DatePickerDialog(
            context,
            { _, year, month, day ->
                val picked = Calendar.getInstance().apply {
                    set(Calendar.YEAR, year)
                    set(Calendar.MONTH, month)
                    set(Calendar.DAY_OF_MONTH, day)
                    set(Calendar.HOUR_OF_DAY, cal.get(Calendar.HOUR_OF_DAY))
                    set(Calendar.MINUTE, cal.get(Calendar.MINUTE))
                    set(Calendar.SECOND, 0)
                }
                TimePickerDialog(
                    context,
                    { _, hour, minute ->
                        picked.set(Calendar.HOUR_OF_DAY, hour)
                        picked.set(Calendar.MINUTE, minute)
                        dueAtMillis = picked.timeInMillis
                    },
                    cal.get(Calendar.HOUR_OF_DAY),
                    cal.get(Calendar.MINUTE),
                    false
                ).show()
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (isEditing) "Task Details" else "New Task",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isEditing && onDelete != null) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("editor_delete_task_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = "Delete task",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
                if (onClose != null) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("editor_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close editor"
                        )
                    }
                }
            }
        }

        OutlinedTextField(
            value = title,
            onValueChange = { if (it.length <= 140) title = it },
            label = { Text("Task title") },
            placeholder = { Text("e.g., Ship quarterly investor update") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("task_title_input")
        )

        OutlinedTextField(
            value = notes,
            onValueChange = { if (it.length <= 1000) notes = it },
            label = { Text("Notes & context") },
            placeholder = { Text("Key milestones, blockers, or links") },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("task_notes_input")
        )

        // Inline AI Priority Advisor
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "AI Priority Advisor · Score $aiScore/100",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    TextButton(
                        onClick = {
                            onRequestAiSuggestion(currentDraft()) { result ->
                                priority = result.priority
                                aiScore = result.aiScore
                                aiReason = result.reason
                                aiLeadMinutes = result.suggestedLeadMinutes
                            }
                        },
                        enabled = !aiSuggestionLoading && title.isNotBlank(),
                        modifier = Modifier.testTag("editor_ai_suggest_button")
                    ) {
                        if (aiSuggestionLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text("Suggest")
                        }
                    }
                }
                if (aiReason.isNotBlank()) {
                    Text(
                        text = aiReason,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Priority selector
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Priority",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TaskPriority.entries.forEach { p ->
                    FilterChip(
                        selected = priority == p,
                        onClick = { priority = p },
                        label = { Text(p.label) },
                        modifier = Modifier.testTag("priority_chip_${p.name}")
                    )
                }
            }
        }

        // Category selector
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Category",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TaskCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        label = { Text(cat.label) },
                        modifier = Modifier.testTag("category_chip_${cat.name}")
                    )
                }
            }
        }

        // Deadline presets + Custom Picker
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Deadline",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = DateTimeFormatters.formatShortDateTime(dueAtMillis),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = false,
                    onClick = { dueAtMillis = System.currentTimeMillis() + 2 * 3_600_000L },
                    label = { Text("In 2h") }
                )
                FilterChip(
                    selected = false,
                    onClick = {
                        val cal = Calendar.getInstance().apply {
                            set(Calendar.HOUR_OF_DAY, 18)
                            set(Calendar.MINUTE, 0)
                            set(Calendar.SECOND, 0)
                            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
                        }
                        dueAtMillis = cal.timeInMillis
                    },
                    label = { Text("Today 6 PM") }
                )
                FilterChip(
                    selected = false,
                    onClick = {
                        val cal = Calendar.getInstance().apply {
                            add(Calendar.DAY_OF_YEAR, 1)
                            set(Calendar.HOUR_OF_DAY, 10)
                            set(Calendar.MINUTE, 0)
                            set(Calendar.SECOND, 0)
                        }
                        dueAtMillis = cal.timeInMillis
                    },
                    label = { Text("Tomorrow 10 AM") }
                )
                FilterChip(
                    selected = dueAtMillis == 0L,
                    onClick = { dueAtMillis = 0L },
                    label = { Text("None") }
                )
            }
            OutlinedButton(
                onClick = { openCustomDateTimePicker() },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pick_custom_deadline_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.CalendarToday,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text("Choose custom date & time")
            }
        }

        // Estimated effort
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Estimated effort",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(15, 30, 45, 60, 90, 120).forEach { mins ->
                    FilterChip(
                        selected = estimatedMinutes == mins,
                        onClick = { estimatedMinutes = mins },
                        label = { Text(if (mins < 60) "${mins}m" else "${mins / 60}h${if (mins % 60 > 0) " ${mins % 60}m" else ""}") }
                    )
                }
            }
        }

        // Smart reminder toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Smart deadline alert",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Notify ${DateTimeFormatters.formatLeadMinutes(aiLeadMinutes)} deadline",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = reminderEnabled,
                onCheckedChange = { reminderEnabled = it },
                modifier = Modifier.testTag("task_reminder_switch")
            )
        }

        HorizontalDivider()

        Button(
            onClick = { onSave(currentDraft()) },
            enabled = title.isNotBlank(),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("save_task_button"),
            shape = MaterialTheme.shapes.medium
        ) {
            Text(
                text = if (isEditing) "Save changes" else "Create task",
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
