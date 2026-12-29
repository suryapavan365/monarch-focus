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
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Play-Store-compliant foreground `specialUse` service that rings a user-scheduled task alarm
 * with looping alarm audio and vibration, automatically stopping after 60 seconds so it never
 * drains battery indefinitely.
 *
 * Uses a high-priority heads-up notification with Dismiss, Snooze 10m, and Start Focus actions —
 * deliberately does NOT use `USE_FULL_SCREEN_INTENT`.
 */
class RingingAlertService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var autoStopJob: Job? = null
    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var currentTaskId: String = ""
    private var currentTaskTitle: String = "Task Reminder"
    private var currentDurationMinutes: Int = 25

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isRinging = true
        ensureRingingChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ReminderScheduler.ACTION_STOP_RINGING) {
            stopRingingAndSelf()
            return START_NOT_STICKY
        }

        currentTaskId = intent?.getStringExtra(ReminderScheduler.EXTRA_TASK_ID).orEmpty()
        currentTaskTitle = intent?.getStringExtra(ReminderScheduler.EXTRA_TASK_TITLE)
            ?.takeIf { it.isNotBlank() }
            ?: "Task Reminder"
        currentDurationMinutes = intent?.getIntExtra(ReminderScheduler.EXTRA_DURATION_MIN, 25) ?: 25

        promoteToForeground(buildRingingNotification())
        startAlarmAudio()
        startVibration()
        scheduleAutoStop()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        isRinging = false
        autoStopJob?.cancel()
        autoStopJob = null
        releaseAlarmAudio()
        stopVibration()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun promoteToForeground(notification: Notification) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID_RINGING,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
                )
            } else {
                startForeground(NOTIFICATION_ID_RINGING, notification)
            }
        } catch (_: SecurityException) {
            stopSelf()
        } catch (_: IllegalStateException) {
            stopSelf()
        }
    }

    private fun buildRingingNotification(): Notification {
        val taskUri = Uri.parse("monarchfocus://ringing/${Uri.encode(currentTaskId)}")

        val dismissIntent = Intent(this, ReminderReceiver::class.java).apply {
            action = ReminderScheduler.ACTION_STOP_RINGING
            data = taskUri
            putExtra(ReminderScheduler.EXTRA_TASK_ID, currentTaskId)
        }
        val dismissPendingIntent = PendingIntent.getBroadcast(
            this,
            REQUEST_CODE_DISMISS,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val snoozeIntent = Intent(this, ReminderReceiver::class.java).apply {
            action = ReminderScheduler.ACTION_REMINDER_SNOOZE
            data = taskUri
            putExtra(ReminderScheduler.EXTRA_TASK_ID, currentTaskId)
            putExtra(ReminderScheduler.EXTRA_TASK_TITLE, currentTaskTitle)
            putExtra(ReminderScheduler.EXTRA_DURATION_MIN, currentDurationMinutes)
            putExtra(ReminderScheduler.EXTRA_RINGING, true)
        }
        val snoozePendingIntent = PendingIntent.getBroadcast(
            this,
            REQUEST_CODE_SNOOZE,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val startFocusIntent = Intent()
            .setClassName(packageName, MAIN_ACTIVITY_CLASS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .apply {
                putExtra(ReminderScheduler.EXTRA_TASK_ID, currentTaskId)
                putExtra(ReminderScheduler.EXTRA_TASK_TITLE, currentTaskTitle)
                putExtra(ReminderScheduler.EXTRA_DURATION_MIN, currentDurationMinutes)
            }
        val startFocusPendingIntent = PendingIntent.getActivity(
            this,
            REQUEST_CODE_START_FOCUS,
            startFocusIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, CHANNEL_RINGING_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(currentTaskTitle)
            .setContentText("Scheduled task alarm · $currentDurationMinutes min focus")
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(startFocusPendingIntent)
            .addAction(0, "Dismiss", dismissPendingIntent)
            .addAction(0, "Snooze 10m", snoozePendingIntent)
            .addAction(0, "Start Focus", startFocusPendingIntent)
            .build()
    }

    private fun startAlarmAudio() {
        releaseAlarmAudio()
        val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: return

        val fallbackUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        if (!tryPrepareMediaPlayer(alarmUri) && fallbackUri != null && fallbackUri != alarmUri) {
            tryPrepareMediaPlayer(fallbackUri)
        }
    }

    private fun tryPrepareMediaPlayer(uri: Uri): Boolean {
        return try {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                isLooping = true
                setDataSource(this@RingingAlertService, uri)
                setOnPreparedListener { prepared ->
                    try {
                        prepared.start()
                    } catch (_: IllegalStateException) {
                        stopRingingAndSelf()
                    }
                }
                setOnErrorListener { _, _, _ ->
                    releaseAlarmAudio()
                    true
                }
                prepareAsync()
            }
            mediaPlayer = player
            true
        } catch (_: Exception) {
            releaseAlarmAudio()
            false
        }
    }

    private fun releaseAlarmAudio() {
        val player = mediaPlayer ?: return
        mediaPlayer = null
        try {
            if (player.isPlaying) {
                player.stop()
            }
        } catch (_: IllegalStateException) {
            // Player was not in a stoppable state.
        }
        try {
            player.reset()
        } catch (_: IllegalStateException) {
            // Ignore safely.
        }
        try {
            player.release()
        } catch (_: RuntimeException) {
            // Ignore safely.
        }
    }

    private fun startVibration() {
        stopVibration()
        val resolvedVibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Vibrator::class.java)
        } ?: return

        if (!resolvedVibrator.hasVibrator()) {
            return
        }
        vibrator = resolvedVibrator
        try {
            val effect = VibrationEffect.createWaveform(VIBRATION_PATTERN, 0)
            resolvedVibrator.vibrate(effect)
        } catch (_: RuntimeException) {
            // Vibration may be restricted by OEM/user settings.
        }
    }

    private fun stopVibration() {
        val activeVibrator = vibrator ?: return
        vibrator = null
        try {
            activeVibrator.cancel()
        } catch (_: RuntimeException) {
            // Ignore safely.
        }
    }

    private fun scheduleAutoStop() {
        autoStopJob?.cancel()
        autoStopJob = serviceScope.launch {
            delay(AUTO_STOP_TIMEOUT_MS)
            if (currentTaskId.isNotBlank()) {
                ReminderReceiver.postTaskReminderNotification(
                    context = applicationContext,
                    taskId = currentTaskId,
                    taskTitle = currentTaskTitle,
                    durationMinutes = currentDurationMinutes,
                    ringingAlarm = false,
                )
            }
            stopRingingAndSelf()
        }
    }

    private fun stopRingingAndSelf() {
        autoStopJob?.cancel()
        autoStopJob = null
        releaseAlarmAudio()
        stopVibration()
        isRinging = false
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    companion object {
        const val CHANNEL_RINGING_ID: String = "monarch_focus_ringing"
        const val NOTIFICATION_ID_RINGING: Int = 4301

        private const val AUTO_STOP_TIMEOUT_MS: Long = 60_000L
        private const val REQUEST_CODE_DISMISS: Int = 4401
        private const val REQUEST_CODE_SNOOZE: Int = 4402
        private const val REQUEST_CODE_START_FOCUS: Int = 4403
        private const val MAIN_ACTIVITY_CLASS: String = "com.monarchfocus.app.MainActivity"
        private val VIBRATION_PATTERN: LongArray = longArrayOf(0L, 450L, 350L, 450L, 700L)

        @Volatile
        var isRinging: Boolean = false

        /** Starts the ringing foreground service for a scheduled task alarm. */
        fun start(
            context: Context,
            taskId: String,
            taskTitle: String,
            durationMinutes: Int,
        ) {
            val intent = Intent(context, RingingAlertService::class.java).apply {
                putExtra(ReminderScheduler.EXTRA_TASK_ID, taskId)
                putExtra(ReminderScheduler.EXTRA_TASK_TITLE, taskTitle)
                putExtra(ReminderScheduler.EXTRA_DURATION_MIN, durationMinutes)
            }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: IllegalStateException) {
                // Fall back to standard reminder notification if FGS start is blocked.
                ReminderReceiver.postTaskReminderNotification(
                    context = context,
                    taskId = taskId,
                    taskTitle = taskTitle,
                    durationMinutes = durationMinutes,
                    ringingAlarm = true,
                )
            } catch (_: SecurityException) {
                ReminderReceiver.postTaskReminderNotification(
                    context = context,
                    taskId = taskId,
                    taskTitle = taskTitle,
                    durationMinutes = durationMinutes,
                    ringingAlarm = true,
                )
            }
        }

        /** Stops any active ringing alert safely without starting a foreground service. */
        fun stop(context: Context) {
            val intent = Intent(context, RingingAlertService::class.java)
            try {
                context.stopService(intent)
            } catch (_: SecurityException) {
                // Ignore safely.
            } catch (_: IllegalStateException) {
                // Ignore safely.
            }
        }

        internal fun ensureRingingChannel(context: Context) {
            val notificationManager = context.getSystemService(NotificationManager::class.java)
                ?: return
            val channel = NotificationChannel(
                CHANNEL_RINGING_ID,
                "Ringing Task Alarms",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Displays active controls for user-scheduled ringing task alarms."
                // Audio and vibration are managed directly by RingingAlertService for clean looping.
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            notificationManager.createNotificationChannel(channel)
        }
    }
}
