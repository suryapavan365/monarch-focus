package com.monarchfocus.app.core.planner

import com.monarchfocus.app.core.model.FocusSessionRecord
import com.monarchfocus.app.core.model.LearningNote
import com.monarchfocus.app.core.model.RepeatRule
import com.monarchfocus.app.core.model.ReviewStage
import com.monarchfocus.app.core.model.SessionStatus
import com.monarchfocus.app.core.model.TaskItem
import com.monarchfocus.app.core.progression.ProgressionEngine
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale

/**
 * Pure JVM domain helper for day-by-day task scheduling, recurrence math,
 * reminder trigger timestamps, and spaced-repetition learning reviews.
 */
object PlannerEngine {
    const val TASK_COMPLETE_XP = 20
    const val REVIEW_COMPLETE_XP = 25

    const val DEFAULT_REMINDER_MINUTE_OF_DAY = 540
    private const val FIRST_CALENDAR_HOUR = 6
    private const val LAST_CALENDAR_HOUR = 23
    private const val MAX_MINUTE_OF_DAY = 1439

    /**
     * Returns today's ISO-8601 date string (`YYYY-MM-DD`) in [zoneId].
     */
    fun todayIso(zoneId: ZoneId = ZoneId.systemDefault()): String {
        return LocalDate.now(zoneId).toString()
    }

    /**
     * Formats [epochMs] as an ISO-8601 local date string (`YYYY-MM-DD`) in [zoneId].
     */
    fun dateIsoFor(epochMs: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        return Instant.ofEpochMilli(epochMs).atZone(zoneId).toLocalDate().toString()
    }

    /**
     * Returns tasks for [dateIso] sorted with incomplete tasks first, timed tasks before
     * untimed tasks (chronological by `startMinuteOfDay`), priority descending
     * (`CRITICAL` -> `LOW`), and creation timestamp ascending.
     */
    fun tasksForDate(tasks: List<TaskItem>, dateIso: String): List<TaskItem> {
        return tasks
            .filter { it.dateIso == dateIso }
            .sortedWith(
                compareBy<TaskItem>(
                    { it.completed },
                    { if (it.startMinuteOfDay != null) 0 else 1 },
                    { it.startMinuteOfDay ?: Int.MAX_VALUE },
                    { -it.priority.ordinal },
                    { it.createdEpochMs }
                )
            )
    }

    /**
     * Computes the next ISO date for a recurring task, or `null` for [RepeatRule.NONE]
     * or malformed date strings.
     */
    fun nextOccurrenceDateIso(dateIso: String, repeatRule: RepeatRule): String? {
        if (repeatRule == RepeatRule.NONE) {
            return null
        }
        val baseDate = parseLocalDate(dateIso) ?: return null
        return when (repeatRule) {
            RepeatRule.NONE -> null
            RepeatRule.DAILY -> baseDate.plusDays(1).toString()
            RepeatRule.WEEKLY -> baseDate.plusDays(7).toString()
        }
    }

    /**
     * Buckets timed tasks for [dateIso] into hour slots `6..23` derived from `startMinuteOfDay / 60`.
     */
    fun hourBucketsForDate(tasks: List<TaskItem>, dateIso: String): Map<Int, List<TaskItem>> {
        val grouped = tasksForDate(tasks, dateIso)
            .filter { task ->
                val minute = task.startMinuteOfDay
                minute != null && (minute / 60) in FIRST_CALENDAR_HOUR..LAST_CALENDAR_HOUR
            }
            .groupBy { task -> task.startMinuteOfDay!! / 60 }

        return (FIRST_CALENDAR_HOUR..LAST_CALENDAR_HOUR).associateWith { hour ->
            grouped[hour].orEmpty()
        }
    }

    /**
     * Returns non-mastered learning notes due on or before [todayEpochDay], ordered oldest due first.
     */
    fun dueReviews(notes: List<LearningNote>, todayEpochDay: Long): List<LearningNote> {
        return notes
            .filter { it.stage != ReviewStage.MASTERED && it.nextReviewEpochDay <= todayEpochDay }
            .sortedWith(
                compareBy<LearningNote>(
                    { it.nextReviewEpochDay },
                    { it.createdEpochDay },
                    { it.id }
                )
            )
    }

    /**
     * Advances a spaced-repetition note stage (`DAY_1 -> DAY_3 (+3) -> DAY_7 (+7) -> MASTERED`).
     */
    fun advanceReviewStage(current: ReviewStage, todayEpochDay: Long): Pair<ReviewStage, Long> {
        return when (current) {
            ReviewStage.DAY_1 -> ReviewStage.DAY_3 to (todayEpochDay + ReviewStage.DAY_3.intervalDays)
            ReviewStage.DAY_3 -> ReviewStage.DAY_7 to (todayEpochDay + ReviewStage.DAY_7.intervalDays)
            ReviewStage.DAY_7 -> ReviewStage.MASTERED to todayEpochDay
            ReviewStage.MASTERED -> ReviewStage.MASTERED to todayEpochDay
        }
    }

    /**
     * Computes the exact epoch millisecond trigger time for a task reminder, or `null` when
     * the task is completed, reminders are disabled, or `dateIso` is invalid.
     * Defaults untimed reminder tasks to `09:00` (`540` minutes past midnight).
     */
    fun computeTriggerEpochMs(
        task: TaskItem,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long? {
        if (task.completed || !task.reminderEnabled) {
            return null
        }
        val date = parseLocalDate(task.dateIso) ?: return null
        val minuteOfDay = (task.startMinuteOfDay ?: DEFAULT_REMINDER_MINUTE_OF_DAY)
            .coerceIn(0, MAX_MINUTE_OF_DAY)
        val localTime = LocalTime.of(minuteOfDay / 60, minuteOfDay % 60)
        return date.atTime(localTime).atZone(zoneId).toInstant().toEpochMilli()
    }

    /**
     * Sums completed focus session minutes linked to [topicId] on [todayEpochDay].
     */
    fun todayLearningMinutesForTopic(
        topicId: String,
        history: List<FocusSessionRecord>,
        todayEpochDay: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Int {
        return history
            .filter { record ->
                record.status == SessionStatus.COMPLETED &&
                    record.linkedTopicId == topicId &&
                    ProgressionEngine.epochDayFor(record.finishedEpochMs, zoneId) == todayEpochDay
            }
            .sumOf { it.durationMinutes.coerceAtLeast(0) }
    }

    /**
     * Formats minutes past midnight as zero-padded 24-hour `HH:mm` (e.g., `"09:30"`, `"21:00"`).
     */
    fun formatMinuteOfDay(minuteOfDay: Int): String {
        val clamped = minuteOfDay.coerceIn(0, MAX_MINUTE_OF_DAY)
        return String.format(Locale.US, "%02d:%02d", clamped / 60, clamped % 60)
    }

    private fun parseLocalDate(dateIso: String): LocalDate? {
        return runCatching { LocalDate.parse(dateIso.trim()) }.getOrNull()
    }
}
