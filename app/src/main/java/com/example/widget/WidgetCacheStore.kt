package com.example.widget

import android.content.Context
import com.example.data.DateTimeFormatters
import com.example.data.TaskItem
import com.example.data.TaskPriority
import org.json.JSONArray
import org.json.JSONObject

data class WidgetTaskSummary(
    val id: String,
    val title: String,
    val priority: TaskPriority,
    val dueLabel: String,
    val aiScore: Int
)

data class WidgetSnapshot(
    val completedCount: Int,
    val totalCount: Int,
    val urgentCount: Int,
    val topTasks: List<WidgetTaskSummary>
)

class WidgetCacheStore(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun saveAndRefresh(tasks: List<TaskItem>) {
        val now = System.currentTimeMillis()
        val completed = tasks.count { it.completed }
        val total = tasks.size
        val urgent = tasks.count { DateTimeFormatters.isUrgentDeadline(it, now) }

        val topActive = tasks
            .filter { !it.completed }
            .sortedWith(
                compareByDescending<TaskItem> { it.aiScore }
                    .thenBy { it.priorityEnum().sortRank }
                    .thenBy { if (it.dueAtMillis > 0L) it.dueAtMillis else Long.MAX_VALUE }
            )
            .take(4)

        val arr = JSONArray()
        topActive.forEach { task ->
            arr.put(
                JSONObject().apply {
                    put("id", task.id)
                    put("title", task.title)
                    put("priority", task.priorityEnum().name)
                    put("dueLabel", DateTimeFormatters.formatDeadlineBadge(task.dueAtMillis, now))
                    put("aiScore", task.aiScore)
                }
            )
        }

        prefs.edit()
            .putInt(KEY_COMPLETED, completed)
            .putInt(KEY_TOTAL, total)
            .putInt(KEY_URGENT, urgent)
            .putString(KEY_TOP_TASKS, arr.toString())
            .apply()

        CadenceWidgetProvider.requestUpdate(appContext)
    }

    fun clearAndRefresh() {
        prefs.edit().clear().apply()
        CadenceWidgetProvider.requestUpdate(appContext)
    }

    fun readSnapshot(): WidgetSnapshot {
        val completed = prefs.getInt(KEY_COMPLETED, 0)
        val total = prefs.getInt(KEY_TOTAL, 0)
        val urgent = prefs.getInt(KEY_URGENT, 0)
        val raw = prefs.getString(KEY_TOP_TASKS, null)
        val items = buildList {
            if (!raw.isNullOrBlank()) {
                try {
                    val arr = JSONArray(raw)
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        add(
                            WidgetTaskSummary(
                                id = obj.optString("id"),
                                title = obj.optString("title"),
                                priority = TaskPriority.fromRaw(obj.optString("priority")),
                                dueLabel = obj.optString("dueLabel", "No due date"),
                                aiScore = obj.optInt("aiScore", 50)
                            )
                        )
                    }
                } catch (_: Exception) {
                    // Ignore malformed cache
                }
            }
        }
        return WidgetSnapshot(
            completedCount = completed,
            totalCount = total,
            urgentCount = urgent,
            topTasks = items
        )
    }

    companion object {
        private const val PREFS_NAME = "cadence_widget_cache"
        private const val KEY_COMPLETED = "completed_count"
        private const val KEY_TOTAL = "total_count"
        private const val KEY_URGENT = "urgent_count"
        private const val KEY_TOP_TASKS = "top_tasks_json"
    }
}
