package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.CadenceAiService
import com.example.data.CadenceRepository
import com.example.firebase.authStateFlow
import com.example.firebase.configureAppCheck
import com.example.notifications.SmartNotificationScheduler
import com.example.ui.AdaptiveAppShell
import com.example.ui.AuthScreen
import com.example.ui.CadenceViewModel
import com.example.ui.theme.CadenceTheme
import com.example.widget.WidgetCacheStore
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {

    private var pendingOpenAddTask by mutableStateOf(false)
    private var pendingOpenTaskId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent BEFORE UI, ViewModels, or Firebase calls.
        configureAppCheck(this, intent)

        handleLaunchIntent(intent)
        enableEdgeToEdge()

        setContent {
            CadenceTheme {
                CadenceRoot(
                    initialOpenAddTask = pendingOpenAddTask,
                    initialOpenTaskId = pendingOpenTaskId,
                    onConsumeLaunchExtras = {
                        pendingOpenAddTask = false
                        pendingOpenTaskId = null
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchIntent(intent)
    }

    private fun handleLaunchIntent(launchIntent: Intent?) {
        if (launchIntent == null) return
        if (launchIntent.getBooleanExtra(EXTRA_OPEN_ADD_TASK, false)) {
            pendingOpenAddTask = true
        }
        val taskId = launchIntent.getStringExtra(EXTRA_OPEN_TASK_ID)
        if (!taskId.isNullOrBlank()) {
            pendingOpenTaskId = taskId
        }
    }

    companion object {
        const val EXTRA_OPEN_ADD_TASK = "com.example.extra.OPEN_ADD_TASK"
        const val EXTRA_OPEN_TASK_ID = "com.example.extra.OPEN_TASK_ID"
    }
}

@Composable
private fun CadenceRoot(
    initialOpenAddTask: Boolean,
    initialOpenTaskId: String?,
    onConsumeLaunchExtras: () -> Unit
) {
    val auth = Firebase.auth
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = { /* AuthStateListener updates currentUser reactively */ })
    } else {
        val uid = user.uid
        key(uid) {
            val viewModel: CadenceViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        CadenceViewModel(
                            repository = CadenceRepository(db),
                            aiService = CadenceAiService(),
                            notificationScheduler = SmartNotificationScheduler(app),
                            widgetCacheStore = WidgetCacheStore(app),
                            currentUserId = uid
                        )
                    }
                }
            )
            AdaptiveAppShell(
                viewModel = viewModel,
                userEmail = user.email ?: user.displayName ?: "Signed in",
                initialOpenAddTask = initialOpenAddTask,
                initialOpenTaskId = initialOpenTaskId,
                onConsumeLaunchExtras = onConsumeLaunchExtras
            )
        }
    }
}
