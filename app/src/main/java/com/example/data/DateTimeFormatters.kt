package com.example.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

data class DailyCompletionPoint(
    val dayLabel: String,
    val count: Int,
    val isToday: Boolean
)

data class WeeklyMetrics(
    val weekLabel: String,
    val totalTasks: Int,
    val completedTasks: Int,
    val completionRatePercent: Int,
    val urgentOnTimeCount: Int,
    val overdueCount: Int,
    val completedMinutes: Int,
    val dailyCompletions: List<DailyCompletionPoint>,
    val categoryTotals: Map<TaskCategory, Int>,
    val categoryCompleted: Map<TaskCategory, Int>
)

object DateTimeFormatters {

    fun formatDeadlineBadge(dueAtMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
        if (dueAtMillis <= 0L) return "No due date"
        val diffMs = dueAtMillis - nowMillis
        val absMinutes = abs(diffMs) / 60_000L
        val absHours = absMinutes / 60L

        return when {
            diffMs < -86_400_000L -> {
                val days = absHours / 24L
                "Overdue ${days}d"
            }
            diffMs < -3_600_000L -> "Overdue ${absHours}h"
            diffMs < 0L -> "Overdue ${absMinutes.coerceAtLeast(1)}m"
            diffMs < 3_600_000L -> "Due in ${absMinutes.coerceAtLeast(1)}m"
            diffMs < 24 * 3_600_000L -> {
                val timeFmt = SimpleDateFormat("h:mm a", Locale.getDefault())
                if (isSameDay(dueAtMillis, nowMillis)) {
                    "Today ${timeFmt.format(Date(dueAtMillis))}"
                } else {
                    "In ${absHours}h"
                }
            }
            diffMs < 48 * 3_600_000L -> {
                val timeFmt = SimpleDateFormat("h:mm a", Locale.getDefault())
                "Tomorrow ${timeFmt.format(Date(dueAtMillis))}"
            }
            else -> {
                val fmt = SimpleDateFormat("EEE, MMM d · h:mm a", Locale.getDefault())
                fmt.format(Date(dueAtMillis))
            }
        }
    }

    fun formatShortDateTime(millis: Long): String {
        if (millis <= 0L) return "Not scheduled"
        val fmt = SimpleDateFormat("EEE, MMM d 'at' h:mm a", Locale.getDefault())
        return fmt.format(Date(millis))
    }

    fun isUrgentDeadline(task: TaskItem, nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (task.completed) return false
        if (task.priorityEnum() == TaskPriority.CRITICAL) return true
        if (task.dueAtMillis > 0L && task.dueAtMillis - nowMillis <= 12 * 3_600_000L) return true
        return false
    }

    fun isOverdue(task: TaskItem, nowMillis: Long = System.currentTimeMillis()): Boolean {
        return !task.completed && task.dueAtMillis > 0L && task.dueAtMillis < nowMillis
    }

    fun isDueToday(dueAtMillis: Long, nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (dueAtMillis <= 0L) return false
        return isSameDay(dueAtMillis, nowMillis)
    }

    fun isSameDay(millisA: Long, millisB: Long): Boolean {
        val calA = Calendar.getInstance().apply { timeInMillis = millisA }
        val calB = Calendar.getInstance().apply { timeInMillis = millisB }
        return calA.get(Calendar.YEAR) == calB.get(Calendar.YEAR) &&
            calA.get(Calendar.DAY_OF_YEAR) == calB.get(Calendar.DAY_OF_YEAR)
    }

    fun currentWeekLabel(nowMillis: Long = System.currentTimeMillis()): String {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            firstDayOfWeek = Calendar.MONDAY
            set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
        }
        val start = cal.time
        cal.add(Calendar.DAY_OF_YEAR, 6)
        val end = cal.time
        val fmt = SimpleDateFormat("MMM d", Locale.getDefault())
        return "${fmt.format(start)} – ${fmt.format(end)}"
    }

    fun computeWeeklyMetrics(
        tasks: List<TaskItem>,
        nowMillis: Long = System.currentTimeMillis()
    ): WeeklyMetrics {
        val weekStartCal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            firstDayOfWeek = Calendar.MONDAY
            set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val dayLabels = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
        val dayPoints = dayLabels.mapIndexed { index, label ->
            val dayStart = (weekStartCal.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, index)
            }.timeInMillis
            val dayEnd = dayStart + 86_400_000L
            val count = tasks.count { task ->
                task.completed && (
                    (task.completedAtMillis in dayStart until dayEnd) ||
                        (task.completedAtMillis == 0L && (task.updatedAt?.toDate()?.time ?: 0L) in dayStart until dayEnd)
                    )
            }
            DailyCompletionPoint(
                dayLabel = label,
                count = count,
                isToday = isSameDay(dayStart, nowMillis)
            )
        }

        val total = tasks.size
        val completed = tasks.count { it.completed }
        val rate = if (total == 0) 0 else ((completed * 100.0) / total).toInt().coerceIn(0, 100)
        val urgentOnTime = tasks.count { task ->
            task.completed &&
                (task.priorityEnum() == TaskPriority.CRITICAL || task.priorityEnum() == TaskPriority.HIGH) &&
                (task.dueAtMillis == 0L || task.completedAtMillis <= task.dueAtMillis)
        }
        val overdue = tasks.count { isOverdue(it, nowMillis) }
        val completedMins = tasks.filter { it.completed }.sumOf { it.estimatedMinutes }

        val catTotals = TaskCategory.entries.associateWith { cat ->
            tasks.count { it.categoryEnum() == cat }
        }
        val catDone = TaskCategory.entries.associateWith { cat ->
            tasks.count { it.categoryEnum() == cat && it.completed }
        }

        return WeeklyMetrics(
            weekLabel = currentWeekLabel(nowMillis),
            totalTasks = total,
            completedTasks = completed,
            completionRatePercent = rate,
            urgentOnTimeCount = urgentOnTime,
            overdueCount = overdue,
            completedMinutes = completedMins,
            dailyCompletions = dayPoints,
            categoryTotals = catTotals,
            categoryCompleted = catDone
        )
    }

    fun formatLeadMinutes(minutes: Int): String = when {
        minutes < 60 -> "${minutes}m before"
        minutes % 60 == 0 -> "${minutes / 60}h before"
        else -> "${minutes / 60}h ${minutes % 60}m before"
    }
}
