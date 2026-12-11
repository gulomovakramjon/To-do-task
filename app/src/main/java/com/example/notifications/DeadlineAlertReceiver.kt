package com.example.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.DateTimeFormatters

class DeadlineAlertReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val taskId = intent.getStringExtra(EXTRA_TASK_ID).orEmpty()
        val taskTitle = intent.getStringExtra(EXTRA_TASK_TITLE).orEmpty().ifBlank { "Upcoming deadline" }
        val priority = intent.getStringExtra(EXTRA_PRIORITY).orEmpty().ifBlank { "Urgent" }
        val dueMillis = intent.getLongExtra(EXTRA_DUE_MILLIS, 0L)
        val aiReason = intent.getStringExtra(EXTRA_AI_REASON).orEmpty()
        val notificationId = (taskId.hashCode() and 0x7FFFFFFF).coerceAtLeast(100)

        when (action) {
            ACTION_SNOOZE_30M -> {
                NotificationManagerCompat.from(context).cancel(notificationId)
                val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                val retryIntent = Intent(context, DeadlineAlertReceiver::class.java).apply {
                    this.action = ACTION_DEADLINE_ALERT
                    putExtra(EXTRA_TASK_ID, taskId)
                    putExtra(EXTRA_TASK_TITLE, taskTitle)
                    putExtra(EXTRA_PRIORITY, priority)
                    putExtra(EXTRA_DUE_MILLIS, dueMillis)
                    putExtra(EXTRA_AI_REASON, aiReason)
                }
                val retryPending = PendingIntent.getBroadcast(
                    context,
                    notificationId,
                    retryIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    System.currentTimeMillis() + 30 * 60_000L,
                    retryPending
                )
            }

            ACTION_DEADLINE_ALERT -> {
                val scheduler = SmartNotificationScheduler(context)
                scheduler.ensureNotificationChannel()

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) != PackageManager.PERMISSION_GRANTED
                ) {
                    return
                }

                val openIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(MainActivity.EXTRA_OPEN_TASK_ID, taskId)
                }
                val openPending = PendingIntent.getActivity(
                    context,
                    notificationId,
                    openIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                val snoozeIntent = Intent(context, DeadlineAlertReceiver::class.java).apply {
                    this.action = ACTION_SNOOZE_30M
                    putExtra(EXTRA_TASK_ID, taskId)
                    putExtra(EXTRA_TASK_TITLE, taskTitle)
                    putExtra(EXTRA_PRIORITY, priority)
                    putExtra(EXTRA_DUE_MILLIS, dueMillis)
                    putExtra(EXTRA_AI_REASON, aiReason)
                }
                val snoozePending = PendingIntent.getBroadcast(
                    context,
                    notificationId + 50_000,
                    snoozeIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                val dueBadge = if (dueMillis > 0L) {
                    DateTimeFormatters.formatDeadlineBadge(dueMillis)
                } else {
                    "Deadline approaching"
                }
                val body = if (aiReason.isNotBlank()) "$dueBadge · $aiReason" else dueBadge

                val notification = NotificationCompat.Builder(context, SmartNotificationScheduler.CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_stat_cadence)
                    .setContentTitle("[$priority] $taskTitle")
                    .setContentText(body)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setCategory(NotificationCompat.CATEGORY_REMINDER)
                    .setAutoCancel(true)
                    .setContentIntent(openPending)
                    .addAction(0, "Snooze 30m", snoozePending)
                    .build()

                NotificationManagerCompat.from(context).notify(notificationId, notification)
            }
        }
    }

    companion object {
        const val ACTION_DEADLINE_ALERT = "com.example.action.DEADLINE_ALERT"
        const val ACTION_SNOOZE_30M = "com.example.action.SNOOZE_30M"
        const val EXTRA_TASK_ID = "extra_task_id"
        const val EXTRA_TASK_TITLE = "extra_task_title"
        const val EXTRA_PRIORITY = "extra_priority"
        const val EXTRA_DUE_MILLIS = "extra_due_millis"
        const val EXTRA_AI_REASON = "extra_ai_reason"
    }
}
