package com.monarchfocus.app.lock

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.UserManager
import com.monarchfocus.app.core.data.FocusRepository
import com.monarchfocus.app.core.model.ExitMethod
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Restores active focus timers or finalizes expired sessions after device reboot or app update.
 */
class BootCompletedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action !in HANDLED_ACTIONS) {
            return
        }

        // DataStore resides in credential-encrypted storage; wait until the user unlocks.
        if (!isUserUnlocked(context)) {
            return
        }

        val appContext = context.applicationContext
        val pendingResult = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        scope.launch {
            try {
                withTimeoutOrNull(BROADCAST_TIMEOUT_MS) {
                    handleBootOrUpgrade(appContext, isLockedBoot = action == Intent.ACTION_LOCKED_BOOT_COMPLETED)
                }
            } catch (_: IllegalStateException) {
                // Storage unavailable during boot transition.
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun handleBootOrUpgrade(
        context: Context,
        isLockedBoot: Boolean,
    ) {
        try {
            ReminderScheduler.rescheduleAll(context)
        } catch (_: IllegalStateException) {
            // Storage may still be transitioning during boot.
        }

        val repo = FocusRepository.getInstance(context)
        val activeSession = repo.getActiveSession() ?: return
        val now = System.currentTimeMillis()

        if (activeSession.targetEndEpochMs > now) {
            // Do not force-launch any Activity over the lock screen on locked boot.
            FocusTimerService.sync(context)
            if (!isLockedBoot) {
                FocusGuardService.notifySessionChanged(activeSession)
            }
        } else {
            val result = repo.completeActiveSession(now, ExitMethod.REBOOT_EXPIRED)
            if (activeSession.dndApplied) {
                DndController.restoreFilter(context, activeSession.priorInterruptionFilter)
            }
            if (result != null) {
                val (record, totalXpAwarded) = result
                FocusTimerService.postCompletionNotification(
                    context = context,
                    xpAwarded = totalXpAwarded,
                    durationMinutes = record.durationMinutes,
                )
            }
        }
    }

    private fun isUserUnlocked(context: Context): Boolean {
        val userManager = context.getSystemService(UserManager::class.java) ?: return true
        return try {
            userManager.isUserUnlocked
        } catch (_: RuntimeException) {
            false
        }
    }

    companion object {
        private const val BROADCAST_TIMEOUT_MS: Long = 8_000L

        private val HANDLED_ACTIONS: Set<String> = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
        )
    }
}
