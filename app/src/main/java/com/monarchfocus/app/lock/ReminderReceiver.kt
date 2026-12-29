package com.monarchfocus.app.lock

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import androidx.core.app.NotificationCompat
import com.monarchfocus.app.core.data.FocusRepository
import com.monarchfocus.app.core.model.RepeatRule
import com.monarchfocus.app.core.planner.PlannerEngine
import com.monarchfocus.app.core.progression.ProgressionEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Handles task reminder alarms, optional morning plan digests, snooze/done notification actions,
 * and stopping active ringing alerts.
 *
 * During an active focus lock session, only phone calls are allowed to interrupt — scheduled
 * task reminders and digests are silently deferred until `targetEndEpochMs + 15s`.
 */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action !in HANDLED_ACTIONS) {
            return
        }

        val appContext = context.applicationContext
        val taskId = intent.getStringExtra(ReminderScheduler.EXTRA_TASK_ID).orEmpty()
        val taskTitle = intent.getStringExtra(ReminderScheduler.EXTRA_TASK_TITLE).orEmpty()
        val durationMin = intent.getIntExtra(ReminderScheduler.EXTRA_DURATION_MIN, 25)
        val ringing = intent.getBooleanExtra(ReminderScheduler.EXTRA_RINGING, false)

        if (action == ReminderScheduler.ACTION_STOP_RINGING) {
            RingingAlertService.stop(appContext)
            if (taskId.isNotBlank()) {
                ReminderScheduler.cancelTaskNotification(appContext, taskId)
            }
            return
        }

        val pendingResult = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        scope.launch {
            try {
                withTimeoutOrNull(BROADCAST_TIMEOUT_MS) {
                    val repo = FocusRepository.getInstance(appContext)
                    val now = System.currentTimeMillis()
                    when (action) {
                        ReminderScheduler.ACTION_TASK_REMINDER -> handleTaskReminder(
                            context = appContext,
                            repo = repo,
                            nowEpochMs = now,
                            taskId = taskId,
                            fallbackTitle = taskTitle,
                            fallbackDurationMin = durationMin,
                            fallbackRinging = ringing,
                        )

                        ReminderScheduler.ACTION_MORNING_DIGEST -> handleMorningDigest(
                            context = appContext,
                            repo = repo,
                            nowEpochMs = now,
                        )

                        ReminderScheduler.ACTION_REMINDER_SNOOZE -> handleSnooze(
                            context = appContext,
                            repo = repo,
                            nowEpochMs = now,
                            taskId = taskId,
                        )

                        ReminderScheduler.ACTION_REMINDER_DONE -> handleDone(
                            context = appContext,
                            repo = repo,
                            nowEpochMs = now,
                            taskId = taskId,
                        )
                    }
                }
            } catch (_: IllegalStateException) {
                // Storage unavailable during boot/lock transition.
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun handleTaskReminder(
        context: Context,
        repo: FocusRepository,
        nowEpochMs: Long,
        taskId: String,
        fallbackTitle: String,
        fallbackDurationMin: Int,
        fallbackRinging: Boolean,
    ) {
        if (taskId.isBlank()) {
            return
        }
        val task = repo.getPlanner().tasks.firstOrNull { it.id == taskId }
        if (task == null || task.completed) {
            return
        }

        // Suppress reminder while a Focus Lock session is active; only phone calls interrupt.
        val activeSession = repo.getActiveSession()
        if (activeSession != null && activeSession.targetEndEpochMs > nowEpochMs) {
            ReminderScheduler.scheduleTaskReminder(
                context = context,
                task = task,
                overrideTriggerMs = ReminderScheduler.computeDeferredTriggerMs(
                    activeSession.targetEndEpochMs,
                ),
            )
            return
        }

        val resolvedTitle = task.title.ifBlank { fallbackTitle.ifBlank { "Task Reminder" } }
        val resolvedDuration = task.durationMinutes.takeIf { it > 0 } ?: fallbackDurationMin
        val shouldRing = task.ringingAlarm || fallbackRinging

        if (shouldRing) {
            RingingAlertService.start(
                context = context,
                taskId = task.id,
                taskTitle = resolvedTitle,
                durationMinutes = resolvedDuration,
            )
        } else {
            postTaskReminderNotification(
                context = context,
                taskId = task.id,
                taskTitle = resolvedTitle,
                durationMinutes = resolvedDuration,
                ringingAlarm = false,
            )
        }
    }

    private suspend fun handleMorningDigest(
        context: Context,
        repo: FocusRepository,
        nowEpochMs: Long,
    ) {
        val settings = repo.getSettings()
        if (!settings.morningDigestEnabled) {
            return
        }

        val activeSession = repo.getActiveSession()
        if (activeSession != null && activeSession.targetEndEpochMs > nowEpochMs) {
            // Defer digest until after the active focus session ends.
            ReminderScheduler.scheduleMorningDigest(
                context = context,
                enabled = true,
                minuteOfDay = settings.morningDigestMinuteOfDay,
                overrideTriggerMs = ReminderScheduler.computeDeferredTriggerMs(
                    activeSession.targetEndEpochMs,
                ),
            )
            return
        }

        val planner = repo.getPlanner()
        val todayIso = PlannerEngine.todayIso()
        val todayEpochDay = ProgressionEngine.epochDayFor(nowEpochMs)
        val todayTaskCount = PlannerEngine.tasksForDate(planner.tasks, todayIso).count { !it.completed }
        val dueReviewCount = PlannerEngine.dueReviews(planner.learningNotes, todayEpochDay).size

        postMorningDigestNotification(
            context = context,
            todayTaskCount = todayTaskCount,
            dueReviewCount = dueReviewCount,
        )

        ReminderScheduler.scheduleMorningDigest(
            context = context,
            enabled = true,
            minuteOfDay = settings.morningDigestMinuteOfDay,
        )
    }

    private suspend fun handleSnooze(
        context: Context,
        repo: FocusRepository,
        nowEpochMs: Long,
        taskId: String,
    ) {
        RingingAlertService.stop(context)
        if (taskId.isBlank()) {
            return
        }
        ReminderScheduler.cancelTaskNotification(context, taskId)
        val task = repo.getPlanner().tasks.firstOrNull { it.id == taskId } ?: return
        if (task.completed) {
            return
        }
        ReminderScheduler.scheduleTaskReminder(
            context = context,
            task = task,
            overrideTriggerMs = ReminderScheduler.computeSnoozeTriggerMs(nowEpochMs),
        )
    }

    private suspend fun handleDone(
        context: Context,
        repo: FocusRepository,
        nowEpochMs: Long,
        taskId: String,
    ) {
        RingingAlertService.stop(context)
        if (taskId.isBlank()) {
            return
        }
        ReminderScheduler.cancelTaskNotification(context, taskId)
        ReminderScheduler.cancelTaskReminder(context, taskId)

        val task = repo.getPlanner().tasks.firstOrNull { it.id == taskId } ?: return
        if (!task.completed) {
            repo.toggleTaskCompleted(taskId, nowEpochMs)
            // Schedule next occurrence automatically when completing a repeating task.
            if (task.repeatRule != RepeatRule.NONE) {
                ReminderScheduler.rescheduleAll(context)
            }
        }
    }

    companion object {
        const val CHANNEL_REMINDERS_ID: String = "monarch_focus_reminders"
        private const val NOTIFICATION_ID_DIGEST: Int = 4302
        private const val REQUEST_CODE_DIGEST_OPEN: Int = 4501
        private const val BROADCAST_TIMEOUT_MS: Long = 8_000L
        private const val MAIN_ACTIVITY_CLASS: String = "com.monarchfocus.app.MainActivity"

        private val HANDLED_ACTIONS: Set<String> = setOf(
            ReminderScheduler.ACTION_TASK_REMINDER,
            ReminderScheduler.ACTION_MORNING_DIGEST,
            ReminderScheduler.ACTION_REMINDER_SNOOZE,
            ReminderScheduler.ACTION_REMINDER_DONE,
            ReminderScheduler.ACTION_STOP_RINGING,
        )

        internal fun ensureRemindersChannel(context: Context) {
            val notificationManager = context.getSystemService(NotificationManager::class.java)
                ?: return
            val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            val channel = NotificationChannel(
                CHANNEL_REMINDERS_ID,
                "Task Reminders",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Alerts for scheduled tasks, deferred reminders, and morning plan digests."
                enableVibration(true)
                if (soundUri != null) {
                    setSound(soundUri, audioAttributes)
                }
            }
            notificationManager.createNotificationChannel(channel)
        }

        internal fun postTaskReminderNotification(
            context: Context,
            taskId: String,
            taskTitle: String,
            durationMinutes: Int,
            ringingAlarm: Boolean,
        ) {
            ensureRemindersChannel(context)
            val notificationManager = context.getSystemService(NotificationManager::class.java)
                ?: return
            val requestCode = ReminderScheduler.requestCodeForTask(taskId)
            val taskUri = Uri.parse("monarchfocus://task-action/${Uri.encode(taskId)}")

            val doneIntent = Intent(context, ReminderReceiver::class.java).apply {
                action = ReminderScheduler.ACTION_REMINDER_DONE
                data = taskUri
                putExtra(ReminderScheduler.EXTRA_TASK_ID, taskId)
            }
            val donePendingIntent = PendingIntent.getBroadcast(
                context,
                requestCode,
                doneIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val snoozeIntent = Intent(context, ReminderReceiver::class.java).apply {
                action = ReminderScheduler.ACTION_REMINDER_SNOOZE
                data = taskUri
                putExtra(ReminderScheduler.EXTRA_TASK_ID, taskId)
                putExtra(ReminderScheduler.EXTRA_TASK_TITLE, taskTitle)
                putExtra(ReminderScheduler.EXTRA_DURATION_MIN, durationMinutes)
                putExtra(ReminderScheduler.EXTRA_RINGING, ringingAlarm)
            }
            val snoozePendingIntent = PendingIntent.getBroadcast(
                context,
                requestCode + 1,
                snoozeIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val startFocusIntent = Intent()
                .setClassName(context.packageName, MAIN_ACTIVITY_CLASS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .apply {
                    putExtra(ReminderScheduler.EXTRA_TASK_ID, taskId)
                    putExtra(ReminderScheduler.EXTRA_TASK_TITLE, taskTitle)
                    putExtra(ReminderScheduler.EXTRA_DURATION_MIN, durationMinutes)
                }
            val startFocusPendingIntent = PendingIntent.getActivity(
                context,
                requestCode,
                startFocusIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_REMINDERS_ID)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(taskTitle)
                .setContentText("Scheduled reminder · $durationMinutes min focus")
                .setAutoCancel(true)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setContentIntent(startFocusPendingIntent)
                .addAction(0, "Done", donePendingIntent)
                .addAction(0, "Snooze 10m", snoozePendingIntent)
                .addAction(0, "Start Focus", startFocusPendingIntent)
                .build()

            try {
                notificationManager.notify(requestCode, notification)
            } catch (_: SecurityException) {
                // POST_NOTIFICATIONS may be denied on API 33+; fail softly.
            }
        }

        private fun postMorningDigestNotification(
            context: Context,
            todayTaskCount: Int,
            dueReviewCount: Int,
        ) {
            ensureRemindersChannel(context)
            val notificationManager = context.getSystemService(NotificationManager::class.java)
                ?: return

            val taskWord = if (todayTaskCount == 1) "task" else "tasks"
            val reviewWord = if (dueReviewCount == 1) "review" else "reviews"
            val body = "$todayTaskCount $taskWord scheduled today · $dueReviewCount $reviewWord due"

            val launchIntent = Intent()
                .setClassName(context.packageName, MAIN_ACTIVITY_CLASS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val openPendingIntent = PendingIntent.getActivity(
                context,
                REQUEST_CODE_DIGEST_OPEN,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_REMINDERS_ID)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("Morning Plan Digest")
                .setContentText(body)
                .setAutoCancel(true)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(openPendingIntent)
                .build()

            try {
                notificationManager.notify(NOTIFICATION_ID_DIGEST, notification)
            } catch (_: SecurityException) {
                // POST_NOTIFICATIONS may be denied on API 33+; fail softly.
            }
        }
    }
}
