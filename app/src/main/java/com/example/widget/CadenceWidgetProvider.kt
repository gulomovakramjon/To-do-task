package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.TaskPriority

class CadenceWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val snapshot = WidgetCacheStore(context).readSnapshot()
        appWidgetIds.forEach { appWidgetId ->
            updateSingleWidget(context, appWidgetManager, appWidgetId, snapshot)
        }
    }

    companion object {
        fun requestUpdate(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, CadenceWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return
            val snapshot = WidgetCacheStore(context).readSnapshot()
            ids.forEach { id ->
                updateSingleWidget(context, manager, id, snapshot)
            }
        }

        private fun updateSingleWidget(
            context: Context,
            manager: AppWidgetManager,
            widgetId: Int,
            snapshot: WidgetSnapshot
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_cadence_focus)

            val summaryText = if (snapshot.totalCount == 0) {
                "Ready to plan"
            } else {
                "${snapshot.completedCount}/${snapshot.totalCount} done" +
                    if (snapshot.urgentCount > 0) " · ${snapshot.urgentCount} urgent" else ""
            }
            views.setTextViewText(R.id.widget_summary_badge, summaryText)

            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openAppPending = PendingIntent.getActivity(
                context,
                1001,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, openAppPending)

            val addTaskIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_OPEN_ADD_TASK, true)
            }
            val addTaskPending = PendingIntent.getActivity(
                context,
                1002,
                addTaskIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_add_button, addTaskPending)

            val rowIds = listOf(
                Triple(R.id.widget_row_1, R.id.widget_row_1_title, R.id.widget_row_1_due),
                Triple(R.id.widget_row_2, R.id.widget_row_2_title, R.id.widget_row_2_due),
                Triple(R.id.widget_row_3, R.id.widget_row_3_title, R.id.widget_row_3_due),
                Triple(R.id.widget_row_4, R.id.widget_row_4_title, R.id.widget_row_4_due)
            )
            val dotIds = listOf(
                R.id.widget_row_1_dot,
                R.id.widget_row_2_dot,
                R.id.widget_row_3_dot,
                R.id.widget_row_4_dot
            )

            if (snapshot.topTasks.isEmpty()) {
                views.setViewVisibility(R.id.widget_empty_text, View.VISIBLE)
                rowIds.forEach { (containerId, _, _) ->
                    views.setViewVisibility(containerId, View.GONE)
                }
            } else {
                views.setViewVisibility(R.id.widget_empty_text, View.GONE)
                rowIds.forEachIndexed { index, (containerId, titleId, dueId) ->
                    val item = snapshot.topTasks.getOrNull(index)
                    if (item == null) {
                        views.setViewVisibility(containerId, View.GONE)
                    } else {
                        views.setViewVisibility(containerId, View.VISIBLE)
                        views.setTextViewText(titleId, item.title)
                        views.setTextViewText(dueId, "${item.dueLabel} · AI ${item.aiScore}")
                        val dotDrawable = when (item.priority) {
                            TaskPriority.CRITICAL -> R.drawable.widget_dot_critical
                            TaskPriority.HIGH -> R.drawable.widget_dot_high
                            TaskPriority.MEDIUM -> R.drawable.widget_dot_medium
                            TaskPriority.LOW -> R.drawable.widget_dot_low
                        }
                        views.setImageViewResource(dotIds[index], dotDrawable)

                        val taskIntent = Intent(context, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                            putExtra(MainActivity.EXTRA_OPEN_TASK_ID, item.id)
                        }
                        val taskPending = PendingIntent.getActivity(
                            context,
                            2000 + index,
                            taskIntent,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                        views.setOnClickPendingIntent(containerId, taskPending)
                    }
                }
            }

            manager.updateAppWidget(widgetId, views)
        }
    }
}
