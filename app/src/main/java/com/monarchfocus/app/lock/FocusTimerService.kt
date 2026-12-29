package com.monarchfocus.app.lock

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.monarchfocus.app.core.data.FocusRepository
import com.monarchfocus.app.core.model.ActiveSessionState
import com.monarchfocus.app.core.model.ExitMethod
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Foreground `specialUse` service that tracks the active focus session from wall-clock epoch time,
 * updates the silent ongoing notification once per second, and finalizes session completion
 * reliably even when the screen turns off.
 */
class FocusTimerService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val completionMutex = Mutex()

    private var tickerJob: Job? = null
    private var lastRenderedText: String? = null
    private var lastObservedSession: ActiveSessionState? = null
    private var lastCompletedSessionId: String? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        ensureNotificationChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_FOR_ABANDON -> {
                handleStopForAbandon()
                return START_NOT_STICKY
            }

            ACTION_COMPLETE_NOW -> {
                promoteToForeground(buildTimerNotification("Finalizing focus session…", null))
                serviceScope.launch {
                    handleCompleteNow()
                }
                return START_NOT_STICKY
            }

            ACTION_START, ACTION_SYNC, null -> {
                // Promote immediately so Android never times out waiting for startForeground().
                val initialSession = lastObservedSession
                val initialRemaining = initialSession?.let {
                    LockHelper.formatRemaining(it.targetEndEpochMs - System.currentTimeMillis())
                }
                val initialTitle = formatSessionNotificationTitle(initialSession)
                val initialBody = formatSessionNotificationBody(initialRemaining, initialSession)
                    ?: "Syncing timer…"
                promoteToForeground(buildTimerNotification(initialBody, initialTitle))
                lastRenderedText = initialBody
                syncAndStartTicker()
                return START_STICKY
            }

            else -> {
                stopSelf()
                return START_NOT_STICKY
            }
        }
    }

    override fun onDestroy() {
        isRunning = false
        tickerJob?.cancel()
        tickerJob = null
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun syncAndStartTicker() {
        tickerJob?.cancel()
        tickerJob = serviceScope.launch {
            val repo = FocusRepository.getInstance(applicationContext)
            val session = repo.getActiveSession()
            if (session == null) {
                lastObservedSession = null
                FocusGuardService.notifySessionChanged(null)
                stopForegroundAndSelf()
                return@launch
            }

            lastObservedSession = session
            FocusGuardService.notifySessionChanged(session)

            val title = formatSessionNotificationTitle(session)
            val initialRemainingMs = session.targetEndEpochMs - System.currentTimeMillis()
            if (initialRemainingMs <= 0L) {
                finalizeCompletion(session, ExitMethod.TIMER_COMPLETE)
                return@launch
            }

            while (isActive) {
                val remainingMs = session.targetEndEpochMs - System.currentTimeMillis()
                if (remainingMs <= 0L) {
                    finalizeCompletion(session, ExitMethod.TIMER_COMPLETE)
                    return@launch
                }

                val formatted = LockHelper.formatRemaining(remainingMs)
                val body = formatSessionNotificationBody(formatted, session) ?: "$formatted remaining"
                if (body != lastRenderedText) {
                    lastRenderedText = body
                    updateOngoingNotification(body, title)
                }

                // Wake close to the next whole-second boundary without busy-looping.
                val delayMs = if (remainingMs <= 1_000L) {
                    remainingMs.coerceAtLeast(25L)
                } else {
                    (((remainingMs - 1L) % 1_000L) + 1L).coerceIn(25L, 1_000L)
                }
                delay(delayMs)
            }
        }
    }

    private fun handleStopForAbandon() {
        tickerJob?.cancel()
        tickerJob = null
        val sessionToRestore = lastObservedSession
        lastObservedSession = null
        FocusGuardService.notifySessionChanged(null)
        if (sessionToRestore?.dndApplied == true) {
            DndController.restoreFilter(applicationContext, sessionToRestore.priorInterruptionFilter)
        }
        stopForegroundAndSelf()
    }

    private suspend fun handleCompleteNow() {
        val repo = FocusRepository.getInstance(applicationContext)
        val session = repo.getActiveSession() ?: lastObservedSession
        if (session == null) {
            stopForegroundAndSelf()
            return
        }
        finalizeCompletion(session, ExitMethod.TIMER_COMPLETE)
    }

    private suspend fun finalizeCompletion(
        session: ActiveSessionState,
        exitMethod: ExitMethod,
    ) {
        completionMutex.withLock {
            if (lastCompletedSessionId == session.sessionId) {
                stopForegroundAndSelf()
                return
            }

            val powerManager = getSystemService(PowerManager::class.java)
            val wakeLock = try {
                powerManager?.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    COMPLETION_WAKELOCK_TAG,
                )?.apply {
                    setReferenceCounted(false)
                    acquire(COMPLETION_WAKELOCK_TIMEOUT_MS)
                }
            } catch (_: SecurityException) {
                null
            } catch (_: RuntimeException) {
                null
            }

            try {
                lastCompletedSessionId = session.sessionId
                lastObservedSession = null
                FocusGuardService.notifySessionChanged(null)

                val repo = FocusRepository.getInstance(applicationContext)
                val now = System.currentTimeMillis()
                val result = repo.completeActiveSession(now, exitMethod)

                if (session.dndApplied) {
                    DndController.restoreFilter(applicationContext, session.priorInterruptionFilter)
                }

                if (result != null) {
                    val (record, totalXpAwarded) = result
                    postCompletionNotification(
                        context = applicationContext,
                        xpAwarded = totalXpAwarded,
                        durationMinutes = record.durationMinutes,
                    )
                    sendSessionCompletedBroadcast(
                        xpAwarded = totalXpAwarded,
                        durationMinutes = record.durationMinutes,
                        themeId = record.themeId,
                    )
                }

                if (!isLockScreenVisible) {
                    LockHelper.openLockScreen(applicationContext)
                }
            } finally {
                try {
                    if (wakeLock?.isHeld == true) {
                        wakeLock.release()
                    }
                } catch (_: RuntimeException) {
                    // Ignore already-released wake locks.
                }
                stopForegroundAndSelf()
            }
        }
    }

    private fun sendSessionCompletedBroadcast(
        xpAwarded: Int,
        durationMinutes: Int,
        themeId: String,
    ) {
        val broadcastIntent = Intent(ACTION_SESSION_COMPLETED).apply {
            setPackage(packageName)
            putExtra(EXTRA_XP_AWARDED, xpAwarded)
            putExtra(EXTRA_DURATION_MIN, durationMinutes)
            putExtra(EXTRA_THEME_ID, themeId)
        }
        sendBroadcast(broadcastIntent)
    }

    private fun promoteToForeground(notification: Notification) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID_TIMER,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
                )
            } else {
                startForeground(NOTIFICATION_ID_TIMER, notification)
            }
        } catch (_: SecurityException) {
            stopSelf()
        } catch (_: IllegalStateException) {
            stopSelf()
        }
    }

    private fun updateOngoingNotification(body: String, title: String) {
        val notificationManager = getSystemService(NotificationManager::class.java) ?: return
        try {
            notificationManager.notify(
                NOTIFICATION_ID_TIMER,
                buildTimerNotification(body, title),
            )
        } catch (_: SecurityException) {
            // Notifications may be denied on API 33+; continue timer tracking safely.
        }
    }

    private fun formatSessionNotificationTitle(session: ActiveSessionState?): String {
        if (session?.strictNoExit == true) {
            return "Strict Focus Lock · Calls & 112 only"
        }
        return session?.label?.takeIf { it.isNotBlank() } ?: "Focus Session Active"
    }

    private fun formatSessionNotificationBody(
        formattedRemaining: String?,
        session: ActiveSessionState?,
    ): String? {
        if (formattedRemaining == null) {
            return null
        }
        if (session?.strictNoExit == true) {
            val label = session.label.takeIf { it.isNotBlank() }
            return if (label != null) "$formattedRemaining remaining · $label" else "$formattedRemaining remaining"
        }
        return "$formattedRemaining remaining"
    }

    private fun buildTimerNotification(body: String, title: String?): Notification {
        val openLockIntent = Intent()
            .setClassName(packageName, LockHelper.LOCK_SCREEN_ACTIVITY_CLASS)
            .addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT,
            )
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            REQUEST_CODE_OPEN_LOCK,
            openLockIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, CHANNEL_TIMER_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setContentTitle(title ?: "Focus Session Active")
            .setContentText(body)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(contentPendingIntent)
            .build()
    }

    private fun stopForegroundAndSelf() {
        tickerJob?.cancel()
        tickerJob = null
        isRunning = false
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    companion object {
        const val CHANNEL_TIMER_ID: String = "monarch_focus_timer"
        const val CHANNEL_COMPLETE_ID: String = "monarch_focus_complete"

        const val NOTIFICATION_ID_TIMER: Int = 4101
        const val NOTIFICATION_ID_COMPLETE: Int = 4102

        const val ACTION_START: String = "com.monarchfocus.app.action.START_TIMER"
        const val ACTION_SYNC: String = "com.monarchfocus.app.action.SYNC_TIMER"
        const val ACTION_STOP_FOR_ABANDON: String = "com.monarchfocus.app.action.STOP_FOR_ABANDON"
        const val ACTION_COMPLETE_NOW: String = "com.monarchfocus.app.action.COMPLETE_NOW"

        const val ACTION_SESSION_COMPLETED: String = "com.monarchfocus.app.ACTION_SESSION_COMPLETED"
        const val EXTRA_XP_AWARDED: String = "extra_xp_awarded"
        const val EXTRA_DURATION_MIN: String = "extra_duration_min"
        const val EXTRA_THEME_ID: String = "extra_theme_id"

        private const val REQUEST_CODE_OPEN_LOCK: Int = 4201
        private const val REQUEST_CODE_OPEN_MAIN: Int = 4202
        private const val COMPLETION_WAKELOCK_TAG: String = "MonarchFocus:CompletionPulse"
        private const val COMPLETION_WAKELOCK_TIMEOUT_MS: Long = 5_000L
        private const val MAIN_ACTIVITY_CLASS: String = "com.monarchfocus.app.MainActivity"

        @Volatile
        var isLockScreenVisible: Boolean = false

        @Volatile
        var isRunning: Boolean = false

        /** Starts the foreground timer service for a newly created active session. */
        fun start(context: Context) {
            startForegroundAction(context, ACTION_START)
        }

        /** Re-syncs the foreground timer service with persisted DataStore state. */
        fun sync(context: Context) {
            startForegroundAction(context, ACTION_SYNC)
        }

        /** Stops the running timer service after an emergency abandon flow. */
        fun stopForAbandon(context: Context) {
            FocusGuardService.notifySessionChanged(null)
            if (!isRunning) {
                return
            }
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_STOP_FOR_ABANDON
            }
            try {
                context.startService(intent)
            } catch (_: IllegalStateException) {
                // Service is not allowed to start in current background state.
            } catch (_: SecurityException) {
                // Ignore safely.
            }
        }

        /** Requests immediate completion of the active session (e.g., manual finish flow). */
        fun completeNow(context: Context) {
            startForegroundAction(context, ACTION_COMPLETE_NOW)
        }

        internal fun ensureNotificationChannels(context: Context) {
            val notificationManager = context.getSystemService(NotificationManager::class.java)
                ?: return

            val timerChannel = NotificationChannel(
                CHANNEL_TIMER_ID,
                "Active Focus Timer",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Displays the ongoing countdown while a Monarch Focus session is locked."
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
            }

            val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            val completeChannel = NotificationChannel(
                CHANNEL_COMPLETE_ID,
                "Focus Session Complete",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Alerts you when a focus session finishes and XP is awarded."
                enableVibration(true)
                vibrationPattern = longArrayOf(0L, 180L, 90L, 220L)
                if (soundUri != null) {
                    setSound(soundUri, audioAttributes)
                }
            }

            notificationManager.createNotificationChannels(listOf(timerChannel, completeChannel))
        }

        internal fun postCompletionNotification(
            context: Context,
            xpAwarded: Int,
            durationMinutes: Int,
        ) {
            ensureNotificationChannels(context)
            val notificationManager = context.getSystemService(NotificationManager::class.java)
                ?: return

            val launchIntent = Intent()
                .setClassName(context.packageName, MAIN_ACTIVITY_CLASS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val contentPendingIntent = PendingIntent.getActivity(
                context,
                REQUEST_CODE_OPEN_MAIN,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_COMPLETE_ID)
                .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
                .setContentTitle("Focus Session Complete")
                .setContentText("Completed $durationMinutes min • +$xpAwarded XP awarded")
                .setAutoCancel(true)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setContentIntent(contentPendingIntent)
                .build()

            try {
                notificationManager.notify(NOTIFICATION_ID_COMPLETE, notification)
            } catch (_: SecurityException) {
                // POST_NOTIFICATIONS may not be granted on API 33+; fail softly.
            }
        }

        private fun startForegroundAction(context: Context, action: String) {
            val intent = Intent(context, FocusTimerService::class.java).apply {
                this.action = action
            }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: IllegalStateException) {
                // Android 12+ may restrict background FGS starts in rare edge cases.
            } catch (_: SecurityException) {
                // Ignore safely.
            }
        }
    }
}
