package com.monarchfocus.app.lock

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.monarchfocus.app.core.data.FocusRepository
import com.monarchfocus.app.core.model.TaskItem
import com.monarchfocus.app.core.planner.PlannerEngine
import java.time.Instant
import java.time.ZoneId

/**
 * Schedules and cancels Play-Store-compliant task reminders and the optional morning plan digest.
 *
 * Uses `SCHEDULE_EXACT_ALARM` when granted by the user and falls back gracefully to
 * [AlarmManager.setAndAllowWhileIdle] otherwise — never requires `USE_EXACT_ALARM` or
 * `USE_FULL_SCREEN_INTENT`.
 */
object ReminderScheduler {

    const val ACTION_TASK_REMINDER: String = "com.monarchfocus.app.action.TASK_REMINDER"
    const val ACTION_MORNING_DIGEST: String = "com.monarchfocus.app.action.MORNING_DIGEST"
    const val ACTION_REMINDER_SNOOZE: String = "com.monarchfocus.app.action.REMINDER_SNOOZE"
    const val ACTION_REMINDER_DONE: String = "com.monarchfocus.app.action.REMINDER_DONE"
    const val ACTION_STOP_RINGING: String = "com.monarchfocus.app.action.STOP_RINGING"

    const val EXTRA_TASK_ID: String = "extra_task_id"
    const val EXTRA_TASK_TITLE: String = "extra_task_title"
    const val EXTRA_DURATION_MIN: String = "extra_duration_min"
    const val EXTRA_RINGING: String = "extra_ringing"

    const val SNOOZE_DURATION_MS: Long = 10L * 60L * 1_000L
    const val FOCUS_LOCK_DEFER_BUFFER_MS: Long = 15_000L

    const val MORNING_DIGEST_REQUEST_CODE: Int = 8_900_001
    private const val TASK_REQUEST_CODE_BASE: Int = 10_000_000
    private const val TASK_REQUEST_CODE_SPAN: Int = 1_900_000_000

    /**
     * Pure deterministic FNV-1a 32-bit request code mapped into `[10_000_000, 1_910_000_000)`
     * so task reminder request codes and notification IDs stay positive and never collide with
     * reserved service/digest IDs.
     */
    fun requestCodeForTask(taskId: String): Int {
        var hash = 0x811c9dc5.toInt()
        for (ch in taskId) {
            hash = hash xor ch.code
            hash *= 0x01000193
        }
        val positive = hash and 0x7FFF_FFFF
        return TASK_REQUEST_CODE_BASE + (positive % TASK_REQUEST_CODE_SPAN)
    }

    /** Returns the snoozed trigger epoch timestamp (+10 minutes). */
    fun computeSnoozeTriggerMs(nowEpochMs: Long): Long = nowEpochMs + SNOOZE_DURATION_MS

    /** Returns the deferred trigger epoch timestamp after an active focus lock ends (+15 seconds). */
    fun computeDeferredTriggerMs(targetEndEpochMs: Long): Long =
        targetEndEpochMs + FOCUS_LOCK_DEFER_BUFFER_MS

    /**
     * Computes the next morning digest trigger epoch at [minuteOfDay] (`0..1439`) in [zoneId].
     * Advances to the following day when today's slot has already passed or equals [nowEpochMs].
     */
    fun computeNextMorningDigestEpochMs(
        nowEpochMs: Long,
        minuteOfDay: Int,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Long {
        val clamped = minuteOfDay.coerceIn(0, 1_439)
        val hour = clamped / 60
        val minute = clamped % 60
        val nowZdt = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId)
        var candidate = nowZdt
            .withHour(hour)
            .withMinute(minute)
            .withSecond(0)
            .withNano(0)
        if (candidate.toInstant().toEpochMilli() <= nowEpochMs) {
            candidate = candidate.plusDays(1)
        }
        return candidate.toInstant().toEpochMilli()
    }

    /**
     * Returns true when exact alarms may be scheduled (always true below API 31).
     */
    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return true
        }
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return false
        return try {
            alarmManager.canScheduleExactAlarms()
        } catch (_: SecurityException) {
            false
        }
    }

    /**
     * Opens system "Alarms & reminders" settings on API 31+, falling back safely to app details.
     */
    fun openExactAlarmSettings(context: Context) {
        val packageUri = Uri.fromParts("package", context.packageName, null)
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, packageUri)
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri)
        }.apply {
            if (context !is android.app.Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            openAppDetailsFallback(context, packageUri)
        } catch (_: SecurityException) {
            openAppDetailsFallback(context, packageUri)
        } catch (_: IllegalStateException) {
            // Context cannot launch activities in current state.
        }
    }

    /**
     * Schedules a single reminder alarm for [task] using [overrideTriggerMs] (for snoozing or
     * focus-lock deferral) or [PlannerEngine.computeTriggerEpochMs]. Falls back gracefully to
     * inexact `setAndAllowWhileIdle` if exact alarm permission is not granted.
     */
    fun scheduleTaskReminder(
        context: Context,
        task: TaskItem,
        overrideTriggerMs: Long? = null,
    ) {
        if (overrideTriggerMs == null && (task.completed || !task.reminderEnabled)) {
            cancelTaskReminder(context, task.id)
            return
        }
        val triggerMs = overrideTriggerMs ?: PlannerEngine.computeTriggerEpochMs(task)
        if (triggerMs == null) {
            cancelTaskReminder(context, task.id)
            return
        }
        if (triggerMs <= System.currentTimeMillis()) {
            if (overrideTriggerMs == null) {
                cancelTaskReminder(context, task.id)
            }
            return
        }

        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val pendingIntent = buildTaskReminderPendingIntent(
            context = context,
            taskId = task.id,
            taskTitle = task.title,
            durationMinutes = task.durationMinutes,
            ringingAlarm = task.ringingAlarm,
            flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        ) ?: return

        scheduleExactOrInexact(context, alarmManager, triggerMs, pendingIntent)
    }

    /**
     * Cancels any scheduled reminder alarm matching [taskId].
     */
    fun cancelTaskReminder(context: Context, taskId: String) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val pendingIntent = buildTaskReminderPendingIntent(
            context = context,
            taskId = taskId,
            taskTitle = "",
            durationMinutes = 0,
            ringingAlarm = false,
            flags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        ) ?: return

        try {
            alarmManager.cancel(pendingIntent)
        } catch (_: SecurityException) {
            // Ignore safely.
        }
        pendingIntent.cancel()
    }

    /**
     * Cancels any posted reminder notification for [taskId].
     */
    fun cancelTaskNotification(context: Context, taskId: String) {
        val notificationManager = context.getSystemService(NotificationManager::class.java) ?: return
        try {
            notificationManager.cancel(requestCodeForTask(taskId))
        } catch (_: SecurityException) {
            // Ignore safely.
        }
    }

    /**
     * Schedules or cancels the daily morning plan digest alarm at [minuteOfDay].
     */
    fun scheduleMorningDigest(
        context: Context,
        enabled: Boolean,
        minuteOfDay: Int,
        overrideTriggerMs: Long? = null,
    ) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val existingIntent = buildMorningDigestPendingIntent(
            context = context,
            flags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        if (existingIntent != null) {
            try {
                alarmManager.cancel(existingIntent)
            } catch (_: SecurityException) {
                // Ignore safely.
            }
            existingIntent.cancel()
        }

        if (!enabled) {
            return
        }
        val triggerMs = overrideTriggerMs
            ?: computeNextMorningDigestEpochMs(System.currentTimeMillis(), minuteOfDay)
        if (triggerMs <= System.currentTimeMillis()) {
            return
        }

        val pendingIntent = buildMorningDigestPendingIntent(
            context = context,
            flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        ) ?: return

        scheduleExactOrInexact(context, alarmManager, triggerMs, pendingIntent)
    }

    /**
     * Cancels stale alarms and re-schedules all incomplete reminder tasks and the morning digest
     * from persisted DataStore state.
     */
    suspend fun rescheduleAll(context: Context) {
        val appContext = context.applicationContext
        val repo = FocusRepository.getInstance(appContext)
        val planner = repo.getPlanner()
        val settings = repo.getSettings()

        planner.tasks.forEach { task ->
            if (!task.completed && task.reminderEnabled) {
                scheduleTaskReminder(appContext, task)
            } else {
                cancelTaskReminder(appContext, task.id)
            }
        }
        scheduleMorningDigest(
            context = appContext,
            enabled = settings.morningDigestEnabled,
            minuteOfDay = settings.morningDigestMinuteOfDay,
        )
    }

    private fun scheduleExactOrInexact(
        context: Context,
        alarmManager: AlarmManager,
        triggerMs: Long,
        pendingIntent: PendingIntent,
    ) {
        if (canScheduleExactAlarms(context)) {
            try {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerMs,
                    pendingIntent,
                )
                return
            } catch (_: SecurityException) {
                // Exact alarm access may have been revoked between check and call; fall back below.
            }
        }
        try {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerMs,
                pendingIntent,
            )
        } catch (_: SecurityException) {
            // Ignore safely if platform restricts scheduling in current state.
        }
    }

    private fun buildTaskReminderPendingIntent(
        context: Context,
        taskId: String,
        taskTitle: String,
        durationMinutes: Int,
        ringingAlarm: Boolean,
        flags: Int,
    ): PendingIntent? {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ACTION_TASK_REMINDER
            data = Uri.parse("monarchfocus://task/${Uri.encode(taskId)}")
            putExtra(EXTRA_TASK_ID, taskId)
            putExtra(EXTRA_TASK_TITLE, taskTitle)
            putExtra(EXTRA_DURATION_MIN, durationMinutes)
            putExtra(EXTRA_RINGING, ringingAlarm)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCodeForTask(taskId),
            intent,
            flags,
        )
    }

    private fun buildMorningDigestPendingIntent(
        context: Context,
        flags: Int,
    ): PendingIntent? {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ACTION_MORNING_DIGEST
            data = Uri.parse("monarchfocus://digest/morning")
        }
        return PendingIntent.getBroadcast(
            context,
            MORNING_DIGEST_REQUEST_CODE,
            intent,
            flags,
        )
    }

    private fun openAppDetailsFallback(context: Context, packageUri: Uri) {
        val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri).apply {
            if (context !is android.app.Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        try {
            context.startActivity(fallback)
        } catch (_: ActivityNotFoundException) {
            // Nothing else available to open.
        } catch (_: SecurityException) {
            // Ignore safely.
        } catch (_: IllegalStateException) {
            // Ignore safely.
        }
    }
}
