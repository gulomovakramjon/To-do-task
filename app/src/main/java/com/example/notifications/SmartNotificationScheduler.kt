package com.example.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.AlertPreferences
import com.example.data.DateTimeFormatters
import com.example.data.TaskItem
import com.example.data.TaskPriority
import java.util.Calendar

class SmartNotificationScheduler(private val context: Context) {

    private val appContext = context.applicationContext

    fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                appContext.getString(R.string.notification_channel_urgent_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = appContext.getString(R.string.notification_channel_urgent_desc)
                enableVibration(true)
            }
            val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun syncScheduledAlerts(tasks: List<TaskItem>, prefs: AlertPreferences) {
        ensureNotificationChannel()
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val now = System.currentTimeMillis()

        tasks.forEach { task ->
            val requestCode = (task.id.hashCode() and 0x7FFFFFFF)
            val intent = Intent(appContext, DeadlineAlertReceiver::class.java).apply {
                action = DeadlineAlertReceiver.ACTION_DEADLINE_ALERT
                putExtra(DeadlineAlertReceiver.EXTRA_TASK_ID, task.id)
                putExtra(DeadlineAlertReceiver.EXTRA_TASK_TITLE, task.title)
                putExtra(DeadlineAlertReceiver.EXTRA_PRIORITY, task.priorityEnum().label)
                putExtra(DeadlineAlertReceiver.EXTRA_DUE_MILLIS, task.dueAtMillis)
                putExtra(
                    DeadlineAlertReceiver.EXTRA_AI_REASON,
                    task.aiReason.ifBlank { "Upcoming ${task.priorityEnum().label.lowercase()} priority deadline." }
                )
            }
            val pendingIntent = PendingIntent.getBroadcast(
                appContext,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            if (!prefs.smartAlertsEnabled || task.completed || !task.reminderEnabled || task.dueAtMillis <= now) {
                alarmManager.cancel(pendingIntent)
                return@forEach
            }

            val baseLeadMinutes = when (task.priorityEnum()) {
                TaskPriority.CRITICAL -> maxOf(prefs.urgentLeadMinutes, task.aiSuggestedLeadMinutes)
                TaskPriority.HIGH -> maxOf(prefs.highLeadMinutes, task.aiSuggestedLeadMinutes)
                TaskPriority.MEDIUM -> task.aiSuggestedLeadMinutes.coerceAtLeast(30)
                TaskPriority.LOW -> task.aiSuggestedLeadMinutes.coerceAtLeast(15)
            }
            var triggerAt = task.dueAtMillis - baseLeadMinutes * 60_000L
            if (triggerAt <= now) {
                // If lead time already passed, schedule 1 minute from now if due date is still upcoming
                triggerAt = now + 60_000L
            }
            triggerAt = adjustForQuietHours(triggerAt, task.dueAtMillis, prefs)

            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAt,
                pendingIntent
            )
        }
    }

    private fun adjustForQuietHours(
        triggerAtMillis: Long,
        dueAtMillis: Long,
        prefs: AlertPreferences
    ): Long {
        if (prefs.quietHoursStart == prefs.quietHoursEnd) return triggerAtMillis
        val cal = Calendar.getInstance().apply { timeInMillis = triggerAtMillis }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val inQuiet = if (prefs.quietHoursStart > prefs.quietHoursEnd) {
            hour >= prefs.quietHoursStart || hour < prefs.quietHoursEnd
        } else {
            hour in prefs.quietHoursStart until prefs.quietHoursEnd
        }
        if (!inQuiet) return triggerAtMillis

        // Move alert to end of quiet hours if still before deadline
        val shifted = Calendar.getInstance().apply {
            timeInMillis = triggerAtMillis
            if (prefs.quietHoursStart > prefs.quietHoursEnd && hour >= prefs.quietHoursStart) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
            set(Calendar.HOUR_OF_DAY, prefs.quietHoursEnd)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
        }.timeInMillis

        return if (shifted < dueAtMillis) shifted else triggerAtMillis
    }

    fun sendTestSmartAlert(sampleTask: TaskItem?): Boolean {
        ensureNotificationChannel()
        if (!hasNotificationPermission()) return false

        val title = sampleTask?.title ?: "Finalize Q4 Roadmap Presentation"
        val priority = sampleTask?.priorityEnum()?.label ?: "Critical"
        val dueText = if (sampleTask != null && sampleTask.dueAtMillis > 0L) {
            DateTimeFormatters.formatDeadlineBadge(sampleTask.dueAtMillis)
        } else {
            "Due in 45m"
        }
        val aiTip = sampleTask?.aiReason?.ifBlank { null }
            ?: "AI Priority 94/100 · High-impact deadline approaching soon."

        val openIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            appContext,
            9001,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_cadence)
            .setContentTitle("[$priority] $title")
            .setContentText("$dueText · $aiTip")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("$dueText\n$aiTip")
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(openPending)
            .build()

        NotificationManagerCompat.from(appContext).notify(9001, notification)
        return true
    }

    companion object {
        const val CHANNEL_ID = "cadence_urgent_deadlines"
    }
}
