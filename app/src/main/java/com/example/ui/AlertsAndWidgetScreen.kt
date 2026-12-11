package com.example.ui

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.AlertPreferences
import com.example.data.DateTimeFormatters
import com.example.data.TaskItem
import com.example.data.TaskPriority
import com.example.data.UiState
import com.example.widget.CadenceWidgetProvider

@Composable
fun AlertsAndWidgetScreen(
    tasksState: UiState<List<TaskItem>>,
    preferences: AlertPreferences,
    userEmail: String,
    deviceFormFactorLabel: String,
    isWideLayout: Boolean,
    onUpdatePreferences: (AlertPreferences) -> Unit,
    onSendTestAlert: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val tasks = (tasksState as? UiState.Success)?.data.orEmpty()

    var hasNotifPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }

    var widgetFeedback by remember { mutableStateOf<String?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
    }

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
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "alerts_and_widget_grid") {
                if (isWideLayout) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        SmartAlertsCard(
                            preferences = preferences,
                            hasNotifPermission = hasNotifPermission,
                            onRequestPermission = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            onUpdatePreferences = onUpdatePreferences,
                            onSendTestAlert = onSendTestAlert,
                            modifier = Modifier.weight(1f)
                        )
                        HomeWidgetStudioCard(
                            tasks = tasks,
                            widgetFeedback = widgetFeedback,
                            onPinWidget = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    val manager = AppWidgetManager.getInstance(context)
                                    val provider = ComponentName(context, CadenceWidgetProvider::class.java)
                                    if (manager.isRequestPinAppWidgetSupported) {
                                        manager.requestPinAppWidget(provider, null, null)
                                        widgetFeedback = "Pin prompt requested from your launcher."
                                    } else {
                                        widgetFeedback = "Long-press your home screen -> Widgets -> Cadence Focus."
                                    }
                                } else {
                                    widgetFeedback = "Long-press your home screen -> Widgets -> Cadence Focus."
                                }
                            },
                            onRefreshWidget = {
                                CadenceWidgetProvider.requestUpdate(context)
                                widgetFeedback = "Widget refreshed with latest cloud tasks."
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        SmartAlertsCard(
                            preferences = preferences,
                            hasNotifPermission = hasNotifPermission,
                            onRequestPermission = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            onUpdatePreferences = onUpdatePreferences,
                            onSendTestAlert = onSendTestAlert
                        )
                        HomeWidgetStudioCard(
                            tasks = tasks,
                            widgetFeedback = widgetFeedback,
                            onPinWidget = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    val manager = AppWidgetManager.getInstance(context)
                                    val provider = ComponentName(context, CadenceWidgetProvider::class.java)
                                    if (manager.isRequestPinAppWidgetSupported) {
                                        manager.requestPinAppWidget(provider, null, null)
                                        widgetFeedback = "Pin prompt requested from your launcher."
                                    } else {
                                        widgetFeedback = "Long-press your home screen -> Widgets -> Cadence Focus."
                                    }
                                } else {
                                    widgetFeedback = "Long-press your home screen -> Widgets -> Cadence Focus."
                                }
                            },
                            onRefreshWidget = {
                                CadenceWidgetProvider.requestUpdate(context)
                                widgetFeedback = "Widget refreshed with latest cloud tasks."
                            }
                        )
                    }
                }
            }

            // Cross-device Sync & Account Card
            item(key = "sync_account_card") {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Devices,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Cross-Device Cloud Sync",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Signed in as $userEmail · Active layout: $deviceFormFactorLabel",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        HorizontalDivider()

                        OutlinedButton(
                            onClick = onSignOut,
                            modifier = Modifier.testTag("sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Sign out")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SmartAlertsCard(
    preferences: AlertPreferences,
    hasNotifPermission: Boolean,
    onRequestPermission: () -> Unit,
    onUpdatePreferences: (AlertPreferences) -> Unit,
    onSendTestAlert: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.NotificationsActive,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary
                )
                Text(
                    text = "Smart Deadline Alerts",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (!hasNotifPermission) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Allow notifications so Cadence can alert you before urgent deadlines.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Button(
                            onClick = onRequestPermission,
                            modifier = Modifier.testTag("request_notifications_button")
                        ) {
                            Text("Enable Notifications")
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Adaptive Urgent Reminders",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Automatically schedule quiet-hours-safe alerts for open deadlines",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = preferences.smartAlertsEnabled,
                    onCheckedChange = { enabled ->
                        onUpdatePreferences(preferences.copy(smartAlertsEnabled = enabled))
                    },
                    modifier = Modifier.testTag("master_alerts_switch")
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Critical deadline lead time",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(30, 60, 120, 240).forEach { mins ->
                        FilterChip(
                            selected = preferences.urgentLeadMinutes == mins,
                            onClick = { onUpdatePreferences(preferences.copy(urgentLeadMinutes = mins)) },
                            label = { Text(DateTimeFormatters.formatLeadMinutes(mins)) }
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Quiet hours window",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        Triple("10 PM – 7 AM", 22, 7),
                        Triple("11 PM – 7 AM", 23, 7),
                        Triple("9 PM – 6 AM", 21, 6),
                        Triple("Off", 0, 0)
                    ).forEach { (label, start, end) ->
                        FilterChip(
                            selected = preferences.quietHoursStart == start && preferences.quietHoursEnd == end,
                            onClick = {
                                onUpdatePreferences(
                                    preferences.copy(quietHoursStart = start, quietHoursEnd = end)
                                )
                            },
                            label = { Text(label) }
                        )
                    }
                }
            }

            FilledTonalButton(
                onClick = onSendTestAlert,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("send_test_alert_button")
            ) {
                Text("Send Test Urgent Alert")
            }
        }
    }
}

@Composable
private fun HomeWidgetStudioCard(
    tasks: List<TaskItem>,
    widgetFeedback: String?,
    onPinWidget: () -> Unit,
    onRefreshWidget: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeTop = tasks
        .filter { !it.completed }
        .sortedByDescending { it.aiScore }
        .take(3)
    val doneCount = tasks.count { it.completed }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Widgets,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Home Screen Widget",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Text(
                text = "Live preview of your Cadence Focus widget. It updates automatically whenever tasks sync.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Live Widget Preview
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFF141A26),
                border = BorderStroke(1.dp, Color(0xFF2D374B))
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
                        Column {
                            Text(
                                text = "Cadence Focus",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color(0xFFF0F2F7),
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "$doneCount/${tasks.size} done",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFA0A9BC)
                            )
                        }
                        Surface(
                            color = Color(0xFF234CF5),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.size(32.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    if (activeTop.isEmpty()) {
                        Text(
                            text = "All caught up! Add a task to display it here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFA0A9BC)
                        )
                    } else {
                        activeTop.forEach { task ->
                            val dotColor = when (task.priorityEnum()) {
                                TaskPriority.CRITICAL -> Color(0xFFFF6B4A)
                                TaskPriority.HIGH -> Color(0xFFFBBF24)
                                TaskPriority.MEDIUM -> Color(0xFF7B9BFF)
                                TaskPriority.LOW -> Color(0xFF5FE0AA)
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(dotColor)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = task.title,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFFF0F2F7),
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${DateTimeFormatters.formatDeadlineBadge(task.dueAtMillis)} · AI ${task.aiScore}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF90A0BE)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (!widgetFeedback.isNullOrBlank()) {
                Text(
                    text = widgetFeedback,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onPinWidget,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("pin_widget_button")
                ) {
                    Text("Pin to Home")
                }
                OutlinedButton(
                    onClick = onRefreshWidget,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Refresh")
                }
            }
        }
    }
}
