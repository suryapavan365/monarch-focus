package com.monarchfocus.app.core.planner

import com.monarchfocus.app.core.model.RepeatRule
import com.monarchfocus.app.core.model.SubTask
import com.monarchfocus.app.core.model.TaskItem
import com.monarchfocus.app.core.model.TaskPriority
import com.monarchfocus.app.core.model.defaultLearningTopics
import com.monarchfocus.app.core.remote.RemoteConfigValidator
import com.monarchfocus.app.core.theme.BuiltInThemes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZoneOffset

class IcsCalendarCodecTest {

    private val utc: ZoneId = ZoneOffset.UTC
    private val fixedNowMs = 1_798_416_000_000L

    @Test
    fun exportAndImport_roundTripsTimedAllDayRecurringAndEscapedTasks() {
        val original = listOf(
            TaskItem(
                id = "task-timed-1",
                title = "System Design, Review; Deep Dive\\v2",
                notes = "Line 1, comma; semi\nLine 2 \\ slash",
                dateIso = "2026-12-29",
                startMinuteOfDay = 9 * 60 + 30,
                durationMinutes = 50,
                priority = TaskPriority.CRITICAL,
                repeatRule = RepeatRule.DAILY,
                completed = true,
                subtasks = listOf(
                    SubTask("s1", "Read RFC", completed = true),
                    SubTask("s2", "Draft notes", completed = false)
                ),
                listName = "Study",
                linkedTopicId = "dsa"
            ),
            TaskItem(
                id = "task-allday-2",
                title = "Weekly Sprint Retro",
                notes = "Prep highlights before Monday review.",
                dateIso = "2027-01-04",
                startMinuteOfDay = null,
                durationMinutes = 45,
                priority = TaskPriority.HIGH,
                repeatRule = RepeatRule.WEEKLY,
                completed = false,
                listName = "Work"
            )
        )

        val ics = IcsCalendarCodec.exportToIcs(
            tasks = original,
            topics = defaultLearningTopics(),
            nowEpochMs = fixedNowMs,
            zoneId = utc
        )

        assertTrue(ics.startsWith("BEGIN:VCALENDAR\r\n"))
        assertTrue(ics.contains("VERSION:2.0\r\n"))
        assertTrue(ics.contains("PRODID:-//Monarch Focus//Task Calendar//EN\r\n"))
        assertTrue(ics.contains("CALSCALE:GREGORIAN\r\n"))
        assertTrue(ics.contains("METHOD:PUBLISH\r\n"))
        assertTrue(ics.contains("UID:task-timed-1@monarchfocus.app\r\n"))
        assertTrue(ics.contains("DTSTART:20261229T093000\r\n"))
        assertTrue(ics.contains("DTEND:20261229T102000\r\n"))
        assertTrue(ics.contains("DTSTART;VALUE=DATE:20270104\r\n"))
        assertTrue(ics.contains("DTEND;VALUE=DATE:20270105\r\n"))
        assertTrue(ics.contains("RRULE:FREQ=DAILY\r\n"))
        assertTrue(ics.contains("RRULE:FREQ=WEEKLY\r\n"))
        assertTrue(ics.contains("X-MONARCH-COMPLETED:TRUE\r\n"))
        assertTrue(ics.endsWith("END:VCALENDAR\r\n"))

        // Verify RFC 5545 75-octet folding on every physical line.
        for (physicalLine in ics.split("\r\n")) {
            assertTrue(
                "Line exceeded 75 UTF-8 octets: ${physicalLine.toByteArray(Charsets.UTF_8).size}",
                physicalLine.toByteArray(Charsets.UTF_8).size <= 75
            )
        }

        val parsed = IcsCalendarCodec.importFromIcs(ics, zoneId = utc)
        assertEquals(2, parsed.size)

        val t1 = parsed[0]
        assertEquals("task-timed-1", t1.id)
        assertEquals("System Design, Review; Deep Dive\\v2", t1.title)
        assertEquals("Line 1, comma; semi\nLine 2 \\ slash", t1.notes)
        assertEquals("2026-12-29", t1.dateIso)
        assertEquals(9 * 60 + 30, t1.startMinuteOfDay)
        assertEquals(50, t1.durationMinutes)
        assertEquals(TaskPriority.CRITICAL, t1.priority)
        assertEquals(RepeatRule.DAILY, t1.repeatRule)
        assertTrue(t1.completed)
        assertEquals("Study", t1.listName)
        assertEquals("dsa", t1.linkedTopicId)
        assertEquals(2, t1.subtasks.size)
        assertTrue(t1.subtasks[0].completed)
        assertEquals("Read RFC", t1.subtasks[0].title)
        assertEquals("Draft notes", t1.subtasks[1].title)

        val t2 = parsed[1]
        assertEquals("task-allday-2", t2.id)
        assertEquals("Weekly Sprint Retro", t2.title)
        assertEquals("2027-01-04", t2.dateIso)
        assertNull(t2.startMinuteOfDay)
        assertEquals(45, t2.durationMinutes)
        assertEquals(TaskPriority.HIGH, t2.priority)
        assertEquals(RepeatRule.WEEKLY, t2.repeatRule)
        assertEquals("Work", t2.listName)
    }

    @Test
    fun importFromIcs_parsesGoogleUtcTzidDurationVtodoValarmAndSkipsMalformed() {
        val sampleIcs = listOf(
            "BEGIN:VCALENDAR",
            "VERSION:2.0",
            "PRODID:-//Google Inc//Google Calendar 70.9054//EN",
            "BEGIN:VEVENT",
            "UID:gcal-utc-1@google.com",
            "DTSTART:20261229T140000Z",
            "DURATION:PT1H30M",
            "SUMMARY:Long Folded Google Calendar Event Title With",
            "  Continuation Line",
            "DESCRIPTION:Bring notes\\, slides\\; and water\\nRoom 402",
            "PRIORITY:3",
            "BEGIN:VALARM",
            "ACTION:DISPLAY",
            "SUMMARY:Alarm Should Not Overwrite",
            "DESCRIPTION:Alarm Desc Should Not Overwrite",
            "TRIGGER:-PT10M",
            "END:VALARM",
            "END:VEVENT",
            "BEGIN:VEVENT",
            "UID:gcal-tzid-2@google.com",
            "DTSTART;TZID=America/New_York:20261229T090000",
            "DTEND;TZID=America/New_York:20261229T094500",
            "SUMMARY:NY Morning Standup",
            "PRIORITY:9",
            "END:VEVENT",
            "BEGIN:VTODO",
            "DUE;VALUE=DATE:20261230",
            "SUMMARY:Submit Draft Report",
            "PRIORITY:1",
            "STATUS:COMPLETED",
            "END:VTODO",
            "BEGIN:VEVENT",
            "UID:broken-missing-dtstart",
            "SUMMARY:No Date Event",
            "END:VEVENT",
            "BEGIN:VEVENT",
            "DTSTART:NOT-A-DATE",
            "SUMMARY:Bad Date Event",
            "END:VEVENT",
            "END:VCALENDAR"
        ).joinToString("\r\n")

        val tasks = IcsCalendarCodec.importFromIcs(sampleIcs, zoneId = utc)
        assertEquals(3, tasks.size)

        val utcTask = tasks[0]
        assertEquals("gcal-utc-1@google.com", utcTask.id)
        assertEquals("2026-12-29", utcTask.dateIso)
        assertEquals(14 * 60, utcTask.startMinuteOfDay)
        assertEquals(90, utcTask.durationMinutes)
        assertEquals(
            "Long Folded Google Calendar Event Title With Continuation Line",
            utcTask.title
        )
        assertEquals("Bring notes, slides; and water\nRoom 402", utcTask.notes)
        assertEquals(TaskPriority.HIGH, utcTask.priority)

        val tzidTask = tasks[1]
        assertEquals("gcal-tzid-2@google.com", tzidTask.id)
        assertEquals("2026-12-29", tzidTask.dateIso)
        // 09:00 EST (UTC-5) in December == 14:00 UTC.
        assertEquals(14 * 60, tzidTask.startMinuteOfDay)
        assertEquals(45, tzidTask.durationMinutes)
        assertEquals(TaskPriority.LOW, tzidTask.priority)

        val todoTask = tasks[2]
        assertTrue(todoTask.id.isNotBlank())
        assertEquals("Submit Draft Report", todoTask.title)
        assertEquals("2026-12-30", todoTask.dateIso)
        assertNull(todoTask.startMinuteOfDay)
        assertEquals(TaskPriority.CRITICAL, todoTask.priority)
        assertTrue(todoTask.completed)
    }

    @Test
    fun importFromIcs_capsAt500TasksAndRejectsOversizedPayload() {
        val manyEvents = buildString {
            append("BEGIN:VCALENDAR\r\nVERSION:2.0\r\n")
            repeat(520) { idx ->
                append("BEGIN:VEVENT\r\n")
                append("UID:ev-$idx\r\n")
                append("DTSTART:20261229T080000\r\n")
                append("SUMMARY:Event $idx\r\n")
                append("END:VEVENT\r\n")
            }
            append("END:VCALENDAR\r\n")
        }

        val capped = IcsCalendarCodec.importFromIcs(manyEvents, zoneId = utc)
        assertEquals(IcsCalendarCodec.MAX_IMPORTED_TASKS, capped.size)

        val oversized = "BEGIN:VCALENDAR\r\n" + "X".repeat(IcsCalendarCodec.MAX_IMPORT_BYTES + 100)
        assertTrue(IcsCalendarCodec.importFromIcs(oversized, zoneId = utc).isEmpty())
    }

    @Test
    fun foldLineUtf8_preservesMultiByteCharacters() {
        val line = "SUMMARY:" + "focus · ".repeat(20)
        val folded = IcsCalendarCodec.foldLineUtf8(line)
        for (segment in folded.split("\r\n")) {
            assertTrue(segment.toByteArray(Charsets.UTF_8).size <= 75)
        }
        val unfolded = folded.replace("\r\n ", "")
        assertEquals(line, unfolded)
    }

    @Test
    fun builtInThemes_allSevenAreUniqueValidAndComplete() {
        val all = BuiltInThemes.ALL
        assertEquals(7, all.size)
        assertEquals(7, all.map { it.id }.toSet().size)

        val expectedIds = setOf(
            "shadow_monarch",
            "shinobi_ember",
            "cursed_violet",
            "breath_of_dawn",
            "titan_emerald",
            "solar_horizon",
            "minimal_oled"
        )
        assertEquals(expectedIds, all.map { it.id }.toSet())

        for (theme in all) {
            assertEquals(7, theme.rankTitles.size)
            assertTrue(theme.rankTitles.all { it.isNotBlank() })
            assertEquals(4, theme.quotes.size)
            assertTrue(theme.quotes.all { it.isNotBlank() })
            assertNotNull(RemoteConfigValidator.normalizeHexColor(theme.bgHex))
            assertNotNull(RemoteConfigValidator.normalizeHexColor(theme.surfaceHex))
            assertNotNull(RemoteConfigValidator.normalizeHexColor(theme.surfaceElevatedHex))
            assertNotNull(RemoteConfigValidator.normalizeHexColor(theme.primaryHex))
            assertNotNull(RemoteConfigValidator.normalizeHexColor(theme.secondaryHex))
            assertNotNull(RemoteConfigValidator.normalizeHexColor(theme.accentHex))
            assertNotNull(RemoteConfigValidator.normalizeHexColor(theme.textPrimaryHex))
            assertNotNull(RemoteConfigValidator.normalizeHexColor(theme.textMutedHex))
            assertEquals(theme, BuiltInThemes.byId(theme.id))
        }
    }
}
