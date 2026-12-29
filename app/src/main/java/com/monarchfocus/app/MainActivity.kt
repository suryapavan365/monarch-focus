package com.monarchfocus.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.monarchfocus.app.core.data.FocusRepository
import com.monarchfocus.app.lock.FocusTimerService
import com.monarchfocus.app.lock.LockHelper
import com.monarchfocus.app.lock.ReminderScheduler
import com.monarchfocus.app.ui.MonarchApp
import com.monarchfocus.app.ui.MonarchViewModel
import com.monarchfocus.app.ui.theme.MonarchTheme
import kotlinx.coroutines.launch

/**
 * Entry Activity for Monarch Focus v2.0. Forwards notification "Start Focus" extras
 * into [MonarchViewModel] and immediately enters [com.monarchfocus.app.ui.LockScreenActivity]
 * whenever an active focus session is already persisted.
 */
class MainActivity : ComponentActivity() {

    private val viewModel: MonarchViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        consumeFocusIntentExtras(intent)

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            MonarchTheme(themeSpec = uiState.currentTheme) {
                MonarchApp(
                    viewModel = viewModel,
                    uiState = uiState
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeFocusIntentExtras(intent)
    }

    override fun onResume() {
        super.onResume()
        redirectIfSessionActive()
    }

    private fun consumeFocusIntentExtras(sourceIntent: Intent?) {
        if (sourceIntent == null) return
        val taskId = sourceIntent.getStringExtra(ReminderScheduler.EXTRA_TASK_ID)
        val taskTitle = sourceIntent.getStringExtra(ReminderScheduler.EXTRA_TASK_TITLE)
        val durationMinutes = sourceIntent.getIntExtra(ReminderScheduler.EXTRA_DURATION_MIN, 25)
        if (!taskId.isNullOrBlank() || !taskTitle.isNullOrBlank()) {
            viewModel.applyNotificationFocusIntent(
                taskId = taskId,
                taskTitle = taskTitle,
                durationMinutes = durationMinutes
            )
            // Clear extras so configuration changes do not re-trigger the handoff
            sourceIntent.removeExtra(ReminderScheduler.EXTRA_TASK_ID)
            sourceIntent.removeExtra(ReminderScheduler.EXTRA_TASK_TITLE)
            sourceIntent.removeExtra(ReminderScheduler.EXTRA_DURATION_MIN)
        }
    }

    private fun redirectIfSessionActive() {
        lifecycleScope.launch {
            val activeSession = FocusRepository.getInstance(applicationContext).getActiveSession()
            if (activeSession != null) {
                if (activeSession.targetEndEpochMs > System.currentTimeMillis()) {
                    if (!FocusTimerService.isRunning) {
                        FocusTimerService.sync(applicationContext)
                    }
                    LockHelper.openLockScreen(this@MainActivity)
                } else {
                    FocusTimerService.completeNow(applicationContext)
                    LockHelper.openLockScreen(this@MainActivity)
                }
            }
        }
    }
}
