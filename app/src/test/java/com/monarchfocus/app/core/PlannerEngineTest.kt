package com.monarchfocus.app.core.planner

import com.monarchfocus.app.core.model.ExitMethod
import com.monarchfocus.app.core.model.FocusSessionRecord
import com.monarchfocus.app.core.model.LearningNote
import com.monarchfocus.app.core.model.RepeatRule
import com.monarchfocus.app.core.model.ReviewStage
import com.monarchfocus.app.core.model.SessionStatus
import com.monarchfocus.app.core.model.TaskItem
import com.monarchfocus.app.core.model.TaskPriority
import com.monarchfocus.app.core.model.defaultLearningTopics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

class PlannerEngineTest {

    private val utc: ZoneId = ZoneOffset.UTC
    private val date = "2026-12-28"
    private val epochDay = LocalDate.parse(date).toEpochDay()

    @Test
    fun tasksForDate_sortsIncompleteTimedPriorityAndCreation() {
        val tasks = listOf(
            TaskItem(id = "done", title = "Completed", dateIso = date, startMinuteOfDay = 480, completed = true, createdEpochMs = 1L),
            TaskItem(id = "untimed_low", title = "Low Untimed", dateIso = date, priority = TaskPriority.LOW, createdEpochMs = 2L),
            TaskItem(id = "untimed_crit", title = "Critical Untimed", dateIso = date, priority = TaskPriority.CRITICAL, createdEpochMs = 3L),
            TaskItem(id = "timed_late", title = "Late", dateIso = date, startMinuteOfDay = 600, priority = TaskPriority.CRITICAL, createdEpochMs = 4L),
            TaskItem(id = "timed_early_low", title = "Early Low", dateIso = date, startMinuteOfDay = 540, priority = TaskPriority.LOW, createdEpochMs = 5L),
            TaskItem(id = "timed_early_high", title = "Early High", dateIso = date, startMinuteOfDay = 540, priority = TaskPriority.HIGH, createdEpochMs = 6L),
            TaskItem(id = "other_day", title = "Tomorrow", dateIso = "2026-12-29", startMinuteOfDay = 480, createdEpochMs = 0L)
        )

        val ordered = PlannerEngine.tasksForDate(tasks, date).map { it.id }
        assertEquals(
            listOf(
                "timed_early_high",
                "timed_early_low",
                "timed_late",
                "untimed_crit",
                "untimed_low",
                "done"
            ),
            ordered
        )
    }

    @Test
    fun nextOccurrenceDateIso_handlesNoneDailyWeeklyAndInvalid() {
        assertNull(PlannerEngine.nextOccurrenceDateIso(date, RepeatRule.NONE))
        assertEquals("2026-12-29", PlannerEngine.nextOccurrenceDateIso(date, RepeatRule.DAILY))
        assertEquals("2027-01-04", PlannerEngine.nextOccurrenceDateIso(date, RepeatRule.WEEKLY))
        assertNull(PlannerEngine.nextOccurrenceDateIso("not-a-date", RepeatRule.DAILY))
    }

    @Test
    fun hourBucketsForDate_bucketsHours6To23Only() {
        val tasks = listOf(
            TaskItem(id = "too_early", title = "Early", dateIso = date, startMinuteOfDay = 300),
            TaskItem(id = "h9a", title = "Morning A", dateIso = date, startMinuteOfDay = 540, priority = TaskPriority.NORMAL),
            TaskItem(id = "h9b", title = "Morning B", dateIso = date, startMinuteOfDay = 585, priority = TaskPriority.HIGH),
            TaskItem(id = "h23", title = "Night", dateIso = date, startMinuteOfDay = 1410),
            TaskItem(id = "untimed", title = "Untimed", dateIso = date, startMinuteOfDay = null)
        )

        val buckets = PlannerEngine.hourBucketsForDate(tasks, date)
        assertEquals((6..23).toSet(), buckets.keys)
        assertEquals(listOf("h9a", "h9b"), buckets[9]?.map { it.id })
        assertEquals(listOf("h23"), buckets[23]?.map { it.id })
        assertTrue(buckets[10].orEmpty().isEmpty())
    }

    @Test
    fun advanceReviewStage_andDueReviews_progressesSpacedRepetition() {
        assertEquals(ReviewStage.DAY_3 to (epochDay + 3), PlannerEngine.advanceReviewStage(ReviewStage.DAY_1, epochDay))
        assertEquals(ReviewStage.DAY_7 to (epochDay + 7), PlannerEngine.advanceReviewStage(ReviewStage.DAY_3, epochDay))
        assertEquals(ReviewStage.MASTERED to epochDay, PlannerEngine.advanceReviewStage(ReviewStage.DAY_7, epochDay))
        assertEquals(ReviewStage.MASTERED to epochDay, PlannerEngine.advanceReviewStage(ReviewStage.MASTERED, epochDay))

        val notes = listOf(
            LearningNote(id = "overdue", topicId = "dsa", title = "Graphs", takeaway = "BFS vs DFS", createdEpochDay = epochDay - 2, nextReviewEpochDay = epochDay - 1, stage = ReviewStage.DAY_1),
            LearningNote(id = "due_today", topicId = "english", title = "Tone", takeaway = "Concise openings", createdEpochDay = epochDay - 1, nextReviewEpochDay = epochDay, stage = ReviewStage.DAY_3),
            LearningNote(id = "future", topicId = "craft", title = "Systems", takeaway = "Isolate state", createdEpochDay = epochDay, nextReviewEpochDay = epochDay + 1, stage = ReviewStage.DAY_1),
            LearningNote(id = "mastered", topicId = "dsa", title = "Arrays", takeaway = "Two pointers", createdEpochDay = epochDay - 10, nextReviewEpochDay = epochDay - 3, stage = ReviewStage.MASTERED)
        )

        assertEquals(listOf("overdue", "due_today"), PlannerEngine.dueReviews(notes, epochDay).map { it.id })
        assertEquals(listOf("dsa", "english", "craft"), defaultLearningTopics().map { it.id })
    }

    @Test
    fun computeTriggerEpochMs_respectsCompletedReminderAndDefault0900() {
        val completed = TaskItem(id = "t1", title = "Done", dateIso = date, reminderEnabled = true, completed = true)
        assertNull(PlannerEngine.computeTriggerEpochMs(completed, utc))

        val noReminder = TaskItem(id = "t2", title = "No bell", dateIso = date, reminderEnabled = false)
        assertNull(PlannerEngine.computeTriggerEpochMs(noReminder, utc))

        val untimed = TaskItem(id = "t3", title = "Morning", dateIso = date, startMinuteOfDay = null, reminderEnabled = true)
        val expected0900 = LocalDate.parse(date).atTime(LocalTime.of(9, 0)).atZone(utc).toInstant().toEpochMilli()
        assertEquals(expected0900, PlannerEngine.computeTriggerEpochMs(untimed, utc))

        val timed = TaskItem(id = "t4", title = "Evening", dateIso = date, startMinuteOfDay = 21 * 60 + 30, reminderEnabled = true)
        val expected2130 = LocalDate.parse(date).atTime(LocalTime.of(21, 30)).atZone(utc).toInstant().toEpochMilli()
        assertEquals(expected2130, PlannerEngine.computeTriggerEpochMs(timed, utc))

        val badDate = TaskItem(id = "t5", title = "Bad", dateIso = "invalid", reminderEnabled = true)
        assertNull(PlannerEngine.computeTriggerEpochMs(badDate, utc))
    }

    @Test
    fun todayLearningMinutes_dateIsoFor_andFormatMinuteOfDay() {
        val noonMs = LocalDate.parse(date).atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        val yesterdayMs = LocalDate.parse("2026-12-27").atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

        val history = listOf(
            FocusSessionRecord("s1", noonMs - 1_500_000, noonMs, noonMs, 25, "shadow_monarch", "Algo", SessionStatus.COMPLETED, 300, ExitMethod.TIMER_COMPLETE, linkedTopicId = "dsa"),
            FocusSessionRecord("s2", noonMs - 1_200_000, noonMs, noonMs, 20, "shadow_monarch", "Algo 2", SessionStatus.COMPLETED, 200, ExitMethod.TIMER_COMPLETE, linkedTopicId = "dsa"),
            FocusSessionRecord("s3", noonMs - 900_000, noonMs, noonMs, 30, "shadow_monarch", "Abandoned", SessionStatus.ABANDONED, 0, ExitMethod.EMERGENCY_HOLD_PIN, linkedTopicId = "dsa"),
            FocusSessionRecord("s4", noonMs - 900_000, noonMs, noonMs, 15, "shadow_monarch", "English", SessionStatus.COMPLETED, 150, ExitMethod.TIMER_COMPLETE, linkedTopicId = "english"),
            FocusSessionRecord("s5", yesterdayMs - 900_000, yesterdayMs, yesterdayMs, 40, "shadow_monarch", "Old", SessionStatus.COMPLETED, 450, ExitMethod.TIMER_COMPLETE, linkedTopicId = "dsa")
        )

        assertEquals(45, PlannerEngine.todayLearningMinutesForTopic("dsa", history, epochDay, utc))
        assertEquals(15, PlannerEngine.todayLearningMinutesForTopic("english", history, epochDay, utc))
        assertEquals(date, PlannerEngine.dateIsoFor(noonMs, utc))
        assertEquals("09:30", PlannerEngine.formatMinuteOfDay(9 * 60 + 30))
        assertEquals("21:00", PlannerEngine.formatMinuteOfDay(21 * 60))
        assertEquals("00:00", PlannerEngine.formatMinuteOfDay(-10))
        assertEquals("23:59", PlannerEngine.formatMinuteOfDay(2000))
    }
}
