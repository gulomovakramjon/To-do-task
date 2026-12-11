package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.TaskDraft
import com.example.data.UiState
import com.example.firebase.signOutUser

enum class CadenceDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    TASKS("tasks", R.string.nav_tasks, Icons.Filled.CheckCircle, Icons.Outlined.CheckCircle),
    AI_FOCUS("ai_focus", R.string.nav_ai_focus, Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
    WEEKLY("weekly", R.string.nav_report, Icons.Filled.BarChart, Icons.Outlined.BarChart),
    ALERTS("alerts", R.string.nav_alerts, Icons.Filled.NotificationsActive, Icons.Outlined.NotificationsActive)
}

private enum class LayoutClass(val label: String) {
    COMPACT("Phone"),
    MEDIUM("Tablet"),
    EXPANDED("Desktop / Large Tablet")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdaptiveAppShell(
    viewModel: CadenceViewModel,
    userEmail: String,
    initialOpenAddTask: Boolean,
    initialOpenTaskId: String?,
    onConsumeLaunchExtras: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val tasksState by viewModel.tasksState.collectAsStateWithLifecycle()
    val reportsState by viewModel.reportsState.collectAsStateWithLifecycle()
    val preferences by viewModel.preferencesState.collectAsStateWithLifecycle()
    val filterTab by viewModel.filterTab.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val sortMode by viewModel.sortMode.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedTaskId by viewModel.selectedTaskId.collectAsStateWithLifecycle()
    val aiPrioritizeState by viewModel.aiPrioritizeState.collectAsStateWithLifecycle()
    val aiReportState by viewModel.aiReportState.collectAsStateWithLifecycle()
    val aiSuggestionLoading by viewModel.aiSuggestionLoading.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    var currentDestination by remember { mutableStateOf(CadenceDestination.TASKS) }
    var modalEditorDraft by remember { mutableStateOf<TaskDraft?>(null) }
    var isCreatingInSidePane by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    LaunchedEffect(initialOpenAddTask, initialOpenTaskId) {
        if (initialOpenAddTask) {
            currentDestination = CadenceDestination.TASKS
            modalEditorDraft = TaskDraft()
            isCreatingInSidePane = true
            onConsumeLaunchExtras()
        } else if (!initialOpenTaskId.isNullOrBlank()) {
            currentDestination = CadenceDestination.TASKS
            viewModel.selectTask(initialOpenTaskId)
            onConsumeLaunchExtras()
        }
    }

    // Back handling for secondary tabs & open editors
    BackHandler(enabled = currentDestination != CadenceDestination.TASKS || modalEditorDraft != null) {
        when {
            modalEditorDraft != null -> modalEditorDraft = null
            currentDestination != CadenceDestination.TASKS -> currentDestination = CadenceDestination.TASKS
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val layoutClass = when {
            maxWidth >= 840.dp -> LayoutClass.EXPANDED
            maxWidth >= 600.dp -> LayoutClass.MEDIUM
            else -> LayoutClass.COMPACT
        }
        val isExpanded = layoutClass == LayoutClass.EXPANDED
        val isWide = layoutClass != LayoutClass.COMPACT

        fun openNewTask() {
            currentDestination = CadenceDestination.TASKS
            if (isExpanded) {
                viewModel.selectTask(null)
                isCreatingInSidePane = true
            } else {
                modalEditorDraft = TaskDraft()
            }
        }

        fun openEditTask(taskId: String) {
            val task = (tasksState as? UiState.Success)?.data?.firstOrNull { it.id == taskId } ?: return
            currentDestination = CadenceDestination.TASKS
            isCreatingInSidePane = false
            viewModel.selectTask(task.id)
            if (!isExpanded) {
                modalEditorDraft = task.toDraft()
            }
        }

        val activeTaskCount = (tasksState as? UiState.Success)?.data?.count { !it.completed } ?: 0

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                if (!isExpanded) {
                    TopAppBar(
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = MaterialTheme.shapes.small
                                ) {
                                    Text(
                                        text = stringResource(currentDestination.labelRes),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background
                        )
                    )
                }
            },
            bottomBar = {
                if (layoutClass == LayoutClass.COMPACT) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        CadenceDestination.entries.forEach { dest ->
                            val selected = currentDestination == dest
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentDestination = dest },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag("nav_bar_${dest.route}")
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                if (layoutClass == LayoutClass.COMPACT &&
                    (currentDestination == CadenceDestination.TASKS || currentDestination == CadenceDestination.AI_FOCUS)
                ) {
                    FloatingActionButton(
                        onClick = { openNewTask() },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("add_task_fab")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = stringResource(R.string.add_task)
                        )
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                // NavigationRail on Medium Tablets / Foldables
                if (layoutClass == LayoutClass.MEDIUM) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        header = {
                            FloatingActionButton(
                                onClick = { openNewTask() },
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier
                                    .padding(top = 8.dp, bottom = 12.dp)
                                    .testTag("rail_add_task_fab")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.add_task))
                            }
                        }
                    ) {
                        CadenceDestination.entries.forEach { dest ->
                            val selected = currentDestination == dest
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentDestination = dest },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag("nav_rail_${dest.route}")
                            )
                        }
                    }
                }

                // Permanent Editorial Sidebar on Expanded Tablets & Desktops
                if (layoutClass == LayoutClass.EXPANDED) {
                    Surface(
                        modifier = Modifier
                            .width(248.dp)
                            .fillMaxHeight(),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .statusBarsPadding()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.headlineLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "$activeTaskCount active tasks synced",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.height(6.dp))
                            Button(
                                onClick = { openNewTask() },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("sidebar_add_task_button"),
                                shape = MaterialTheme.shapes.medium
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("New Task")
                            }
                            Spacer(Modifier.height(8.dp))
                            CadenceDestination.entries.forEach { dest ->
                                val selected = currentDestination == dest
                                NavigationDrawerItem(
                                    selected = selected,
                                    onClick = { currentDestination = dest },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = null
                                        )
                                    },
                                    label = { Text(stringResource(dest.labelRes)) },
                                    modifier = Modifier.testTag("nav_drawer_${dest.route}")
                                )
                            }
                            Spacer(Modifier.weight(1f))
                            HorizontalDivider()
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = userEmail,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                            Text(
                                text = "Desktop & Tablet Mode",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                    }
                }

                // Active Destination Content
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (currentDestination) {
                        CadenceDestination.TASKS -> {
                            TasksWorkspaceScreen(
                                tasksState = tasksState,
                                filterTab = filterTab,
                                selectedCategory = selectedCategory,
                                sortMode = sortMode,
                                searchQuery = searchQuery,
                                selectedTaskId = selectedTaskId,
                                aiPrioritizeState = aiPrioritizeState,
                                aiSuggestionLoading = aiSuggestionLoading,
                                isExpandedLayout = isExpanded,
                                isCreatingInPane = isCreatingInSidePane,
                                onFilterTabChange = viewModel::setFilterTab,
                                onCategoryChange = viewModel::setCategoryFilter,
                                onSortModeChange = viewModel::setSortMode,
                                onSearchQueryChange = viewModel::setSearchQuery,
                                onSelectTask = { openEditTask(it.id) },
                                onOpenNewTask = { openNewTask() },
                                onToggleComplete = viewModel::toggleTaskCompleted,
                                onRunAiPrioritize = viewModel::runAiPrioritization,
                                onDismissAiStatus = viewModel::dismissAiPrioritizeStatus,
                                onRequestAiSuggestion = viewModel::suggestSingleTaskPriority,
                                onSaveTask = { draft ->
                                    viewModel.saveTask(draft) {
                                        isCreatingInSidePane = false
                                    }
                                },
                                onDeleteTask = { id ->
                                    viewModel.deleteTask(id)
                                    isCreatingInSidePane = false
                                },
                                onCloseSidePane = {
                                    isCreatingInSidePane = false
                                    viewModel.selectTask(null)
                                }
                            )
                        }

                        CadenceDestination.AI_FOCUS -> {
                            AiFocusScreen(
                                tasksState = tasksState,
                                aiPrioritizeState = aiPrioritizeState,
                                isWideLayout = isWide,
                                onRunAiPrioritize = viewModel::runAiPrioritization,
                                onToggleComplete = viewModel::toggleTaskCompleted,
                                onInspectTask = { openEditTask(it.id) },
                                onOpenNewTask = { openNewTask() }
                            )
                        }

                        CadenceDestination.WEEKLY -> {
                            WeeklyReportScreen(
                                tasksState = tasksState,
                                reportsState = reportsState,
                                aiReportState = aiReportState,
                                isWideLayout = isWide,
                                onGenerateReport = viewModel::generateWeeklyReport
                            )
                        }

                        CadenceDestination.ALERTS -> {
                            AlertsAndWidgetScreen(
                                tasksState = tasksState,
                                preferences = preferences,
                                userEmail = userEmail,
                                deviceFormFactorLabel = layoutClass.label,
                                isWideLayout = isWide,
                                onUpdatePreferences = viewModel::updateAlertPreferences,
                                onSendTestAlert = viewModel::sendTestSmartAlert,
                                onSignOut = {
                                    viewModel.clearWidgetOnSignOut()
                                    signOutUser(credentialManager, scope)
                                }
                            )
                        }
                    }
                }
            }
        }

        // Modal Bottom Sheet Editor for Compact & Medium screens
        val activeDraft = modalEditorDraft
        if (!isExpanded && activeDraft != null) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { modalEditorDraft = null },
                sheetState = sheetState,
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                TaskEditorContent(
                    initialDraft = activeDraft,
                    aiSuggestionLoading = aiSuggestionLoading,
                    onRequestAiSuggestion = viewModel::suggestSingleTaskPriority,
                    onSave = { draft ->
                        viewModel.saveTask(draft) {
                            modalEditorDraft = null
                        }
                    },
                    onDelete = activeDraft.editingTaskId?.let { id ->
                        {
                            viewModel.deleteTask(id)
                            modalEditorDraft = null
                        }
                    },
                    onClose = { modalEditorDraft = null }
                )
            }
        }
    }
}
