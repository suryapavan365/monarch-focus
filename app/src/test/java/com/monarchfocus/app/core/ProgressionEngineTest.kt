package com.monarchfocus.app.core.progression

import com.monarchfocus.app.core.model.ExitMethod
import com.monarchfocus.app.core.model.FocusSessionRecord
import com.monarchfocus.app.core.model.SessionStatus
import com.monarchfocus.app.core.model.UserProgress
import com.monarchfocus.app.core.theme.BuiltInThemes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class ProgressionEngineTest {

    private val utc: ZoneId = ZoneOffset.UTC
    private val day1 = LocalDate.of(2026, 12, 28).toEpochDay()
    private val day2 = day1 + 1L
    private val day4 = day1 + 3L

    @Test
    fun computeSessionXp_appliesBonusesAndCappedStreakMultiplier() {
        assertEquals(0, ProgressionEngine.computeSessionXp(25, 0, SessionStatus.ABANDONED))
        assertEquals(0, ProgressionEngine.computeSessionXp(25, 3, SessionStatus.ACTIVE))
        assertEquals(0, ProgressionEngine.computeSessionXp(0, 2, SessionStatus.COMPLETED))

        assertEquals(150, ProgressionEngine.computeSessionXp(15, 0, SessionStatus.COMPLETED))
        assertEquals(300, ProgressionEngine.computeSessionXp(25, 0, SessionStatus.COMPLETED))
        assertEquals(600, ProgressionEngine.computeSessionXp(50, 0, SessionStatus.COMPLETED))

        // Streak multiplier: +10% per streak day, capped at 5 (1.5x).
        assertEquals(330, ProgressionEngine.computeSessionXp(25, 1, SessionStatus.COMPLETED))
        assertEquals(780, ProgressionEngine.computeSessionXp(50, 3, SessionStatus.COMPLETED))
        assertEquals(900, ProgressionEngine.computeSessionXp(50, 5, SessionStatus.COMPLETED))
        assertEquals(900, ProgressionEngine.computeSessionXp(50, 12, SessionStatus.COMPLETED))
    }

    @Test
    fun computeRank_respectsThresholdsAndMaxRank() {
        val shadow = BuiltInThemes.SHADOW_MONARCH
        val ember = BuiltInThemes.SHINOBI_EMBER

        val negative = ProgressionEngine.computeRank(-50, shadow)
        assertEquals(0, negative.levelIndex)
        assertEquals("E-Rank", negative.title)
        assertEquals(0f, negative.progressFraction, 0.0001f)
        assertFalse(negative.isMaxRank)

        val mid = ProgressionEngine.computeRank(150, shadow)
        assertEquals(0, mid.levelIndex)
        assertEquals(0.5f, mid.progressFraction, 0.0001f)

        val rankD = ProgressionEngine.computeRank(300, shadow)
        assertEquals(1, rankD.levelIndex)
        assertEquals("D-Rank", rankD.title)
        assertEquals(300, rankD.currentThreshold)
        assertEquals(800, rankD.nextThreshold)

        val rankS = ProgressionEngine.computeRank(4500, ember)
        assertEquals(5, rankS.levelIndex)
        assertEquals("Sage", rankS.title)
        assertFalse(rankS.isMaxRank)

        val maxRank = ProgressionEngine.computeRank(9500, shadow)
        assertEquals(6, maxRank.levelIndex)
        assertEquals("Shadow Monarch", maxRank.title)
        assertEquals(1f, maxRank.progressFraction, 0.0001f)
        assertTrue(maxRank.isMaxRank)
        assertEquals(7000, maxRank.currentThreshold)
        assertEquals(7000, maxRank.nextThreshold)
    }

    @Test
    fun applyCompletion_updatesStreaksAndClaimsDailyQuestsIdempotently() {
        val initial = UserProgress()

        val firstRecord = makeRecord("s1", day1, hour = 9, durationMinutes = 25, xpAwarded = 300)
        val (afterFirst, awardedFirst) = ProgressionEngine.applyCompletion(initial, firstRecord, day1, utc)
        // Session XP (300) + first_trial (100)
        assertEquals(400, awardedFirst)
        assertEquals(400, afterFirst.totalXp)
        assertEquals(1, afterFirst.currentStreak)
        assertEquals(1, afterFirst.bestStreak)
        assertEquals(1, afterFirst.totalCompletedSessions)
        assertEquals(25, afterFirst.totalFocusedMinutes)
        assertTrue("$day1:${ProgressionEngine.QUEST_FIRST_TRIAL}" in afterFirst.claimedQuestKeys)

        val secondRecord = makeRecord("s2", day1, hour = 14, durationMinutes = 35, xpAwarded = 400)
        val (afterSecond, awardedSecond) = ProgressionEngine.applyCompletion(afterFirst, secondRecord, day1, utc)
        // Session XP (400) + iron_will (200) + unbroken_seal (150); first_trial NOT double-claimed
        assertEquals(750, awardedSecond)
        assertEquals(1150, afterSecond.totalXp)
        assertEquals(1, afterSecond.currentStreak)
        assertEquals(2, afterSecond.totalCompletedSessions)
        assertEquals(60, afterSecond.totalFocusedMinutes)

        val thirdRecord = makeRecord("s3", day1, hour = 19, durationMinutes = 15, xpAwarded = 150)
        val (afterThird, awardedThird) = ProgressionEngine.applyCompletion(afterSecond, thirdRecord, day1, utc)
        assertEquals(150, awardedThird)
        assertEquals(1300, afterThird.totalXp)

        // Consecutive day increments streak and unlocks a fresh daily quest cycle.
        val day2Record = makeRecord("s4", day2, hour = 10, durationMinutes = 25, xpAwarded = 330)
        val (afterDay2, awardedDay2) = ProgressionEngine.applyCompletion(afterThird, day2Record, day2, utc)
        assertEquals(430, awardedDay2)
        assertEquals(2, afterDay2.currentStreak)
        assertEquals(2, afterDay2.bestStreak)
        assertEquals(day2, afterDay2.lastCompletedEpochDay)

        // Skipping days resets streak back to 1 while preserving bestStreak.
        val day4Record = makeRecord("s5", day4, hour = 10, durationMinutes = 15, xpAwarded = 150)
        val (afterGap, awardedGap) = ProgressionEngine.applyCompletion(afterDay2, day4Record, day4, utc)
        assertEquals(250, awardedGap)
        assertEquals(1, afterGap.currentStreak)
        assertEquals(2, afterGap.bestStreak)
    }

    @Test
    fun applyCompletion_blocksUnbrokenSealWhenSessionAbandonedSameDay() {
        val abandoned = makeRecord(
            id = "a1",
            epochDay = day1,
            hour = 8,
            durationMinutes = 25,
            xpAwarded = 0,
            status = SessionStatus.ABANDONED,
            exitMethod = ExitMethod.EMERGENCY_HOLD_PIN
        )
        val start = ProgressionEngine.applyAbandonment(UserProgress(), abandoned)

        val c1 = makeRecord("c1", day1, hour = 10, durationMinutes = 30, xpAwarded = 350)
        val (afterC1, awardedC1) = ProgressionEngine.applyCompletion(start, c1, day1, utc)
        assertEquals(450, awardedC1)

        val c2 = makeRecord("c2", day1, hour = 12, durationMinutes = 30, xpAwarded = 350)
        val (afterC2, awardedC2) = ProgressionEngine.applyCompletion(afterC1, c2, day1, utc)
        // iron_will (+200) triggers at 60m, but unbroken_seal (+150) is blocked by earlier abandonment.
        assertEquals(550, awardedC2)

        val quests = ProgressionEngine.computeDailyQuests(day1, afterC2.history, utc)
        val unbroken = quests.first { it.id == ProgressionEngine.QUEST_UNBROKEN_SEAL }
        assertFalse(unbroken.completed)
        assertEquals(0, unbroken.currentValue)
    }

    @Test
    fun applyAbandonment_resetsStreakAndCapsHistoryAt100() {
        val seedHistory = (1..100).map { idx ->
            makeRecord("h$idx", day1, hour = 9, durationMinutes = 15, xpAwarded = 150)
        }
        val initial = UserProgress(
            totalXp = 5000,
            currentStreak = 4,
            bestStreak = 6,
            totalCompletedSessions = 100,
            totalAbandonedSessions = 0,
            history = seedHistory
        )
        val abandonedRecord = makeRecord(
            id = "new_abandon",
            epochDay = day1,
            hour = 15,
            durationMinutes = 25,
            xpAwarded = 999,
            status = SessionStatus.COMPLETED,
            exitMethod = ExitMethod.EMERGENCY_HOLD_PIN
        )

        val updated = ProgressionEngine.applyAbandonment(initial, abandonedRecord)
        assertEquals(0, updated.currentStreak)
        assertEquals(6, updated.bestStreak)
        assertEquals(1, updated.totalAbandonedSessions)
        assertEquals(ProgressionEngine.MAX_HISTORY_ENTRIES, updated.history.size)
        assertEquals("new_abandon", updated.history.first().id)
        assertEquals(SessionStatus.ABANDONED, updated.history.first().status)
        assertEquals(0, updated.history.first().xpAwarded)
    }

    @Test
    fun computeCompletionRate_andEpochDayFor() {
        assertEquals(0, ProgressionEngine.computeCompletionRate(UserProgress()))
        assertEquals(
            75,
            ProgressionEngine.computeCompletionRate(
                UserProgress(totalCompletedSessions = 3, totalAbandonedSessions = 1)
            )
        )
        assertEquals(
            100,
            ProgressionEngine.computeCompletionRate(
                UserProgress(totalCompletedSessions = 5, totalAbandonedSessions = 0)
            )
        )

        val utcMidnightMs = LocalDate.of(2026, 12, 28)
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()
        assertEquals(day1, ProgressionEngine.epochDayFor(utcMidnightMs, ZoneOffset.UTC))
        assertEquals(day1 - 1L, ProgressionEngine.epochDayFor(utcMidnightMs, ZoneId.of("America/Los_Angeles")))
    }

    private fun makeRecord(
        id: String,
        epochDay: Long,
        hour: Int,
        durationMinutes: Int,
        xpAwarded: Int,
        status: SessionStatus = SessionStatus.COMPLETED,
        exitMethod: ExitMethod = ExitMethod.TIMER_COMPLETE
    ): FocusSessionRecord {
        val finishedMs = LocalDate.ofEpochDay(epochDay)
            .atTime(hour, 0)
            .toInstant(ZoneOffset.UTC)
            .toEpochMilli()
        val startMs = finishedMs - durationMinutes * 60_000L
        return FocusSessionRecord(
            id = id,
            startEpochMs = startMs,
            targetEndEpochMs = finishedMs,
            finishedEpochMs = finishedMs,
            durationMinutes = durationMinutes,
            themeId = BuiltInThemes.DEFAULT_THEME_ID,
            label = "Deep Focus",
            status = status,
            xpAwarded = xpAwarded,
            exitMethod = exitMethod
        )
    }
}
