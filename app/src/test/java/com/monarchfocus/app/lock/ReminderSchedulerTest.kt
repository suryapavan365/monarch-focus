package com.monarchfocus.app.lock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

class ReminderSchedulerTest {

    @Test
    fun requestCodeForTaskIsDeterministicPositiveAndCollisionFree() {
        val sampleIds = buildList {
            repeat(400) { idx -> add("task-$idx") }
            repeat(100) { add(UUID.randomUUID().toString()) }
        }

        val codes = mutableSetOf<Int>()
        for (id in sampleIds) {
            val code1 = ReminderScheduler.requestCodeForTask(id)
            val code2 = ReminderScheduler.requestCodeForTask(id)
            assertEquals("Request code must be deterministic for $id", code1, code2)
            assertTrue("Request code must be strictly positive: $code1", code1 > 0)
            assertNotEquals(
                "Task request code must not collide with digest code",
                ReminderScheduler.MORNING_DIGEST_REQUEST_CODE,
                code1,
            )
            assertTrue("Unexpected collision for $id -> $code1", codes.add(code1))
        }
    }

    @Test
    fun snoozeAndDeferralMathMatchExpectedOffsets() {
        val base = 1_766_947_200_000L
        assertEquals(base + 600_000L, ReminderScheduler.computeSnoozeTriggerMs(base))
        assertEquals(base + 15_000L, ReminderScheduler.computeDeferredTriggerMs(base))
    }

    @Test
    fun morningDigestSchedulesSameDayWhenUpcomingAndNextDayWhenPassed() {
        val utc = ZoneId.of("UTC")
        // 2026-12-28T07:30:00Z
        val morningNow = Instant.parse("2026-12-28T07:30:00Z").toEpochMilli()
        val expectedSameDay = Instant.parse("2026-12-28T08:00:00Z").toEpochMilli()
        assertEquals(
            expectedSameDay,
            ReminderScheduler.computeNextMorningDigestEpochMs(morningNow, 480, utc),
        )

        // Exact match rolls over to tomorrow so alarm never fires in the past
        val exactMatch = Instant.parse("2026-12-28T08:00:00Z").toEpochMilli()
        val expectedNextDay = Instant.parse("2026-12-29T08:00:00Z").toEpochMilli()
        assertEquals(
            expectedNextDay,
            ReminderScheduler.computeNextMorningDigestEpochMs(exactMatch, 480, utc),
        )

        // Late night rolls over to next morning
        val lateNight = Instant.parse("2026-12-28T23:59:00Z").toEpochMilli()
        assertEquals(
            expectedNextDay,
            ReminderScheduler.computeNextMorningDigestEpochMs(lateNight, 480, utc),
        )
    }

    @Test
    fun morningDigestClampsOutOfRangeMinuteOfDay() {
        val utc = ZoneId.of("UTC")
        val now = Instant.parse("2026-12-28T12:00:00Z").toEpochMilli()
        assertEquals(
            Instant.parse("2026-12-29T00:00:00Z").toEpochMilli(),
            ReminderScheduler.computeNextMorningDigestEpochMs(now, -30, utc),
        )
        assertEquals(
            Instant.parse("2026-12-28T23:59:00Z").toEpochMilli(),
            ReminderScheduler.computeNextMorningDigestEpochMs(now, 9_999, utc),
        )
    }
}
