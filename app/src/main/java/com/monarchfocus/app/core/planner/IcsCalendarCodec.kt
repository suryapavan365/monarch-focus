package com.monarchfocus.app.core.planner

import com.monarchfocus.app.core.model.LearningTopic
import com.monarchfocus.app.core.model.RepeatRule
import com.monarchfocus.app.core.model.SubTask
import com.monarchfocus.app.core.model.TaskItem
import com.monarchfocus.app.core.model.TaskPriority
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

/**
 * Pure JVM RFC 5545 iCalendar (`.ics`) exporter and importer for Google Calendar
 * interoperability without requiring any Android calendar or storage permissions.
 */
object IcsCalendarCodec {
    const val MAX_IMPORT_BYTES = 2 * 1024 * 1024
    const val MAX_IMPORTED_TASKS = 500

    private const val MAX_LINE_OCTETS = 75
    private const val CRLF = "\r\n"
    private const val DEFAULT_DURATION_MINUTES = 25
    private const val MIN_DURATION_MINUTES = 5
    private const val MAX_DURATION_MINUTES = 240
    private const val MAX_TITLE_LENGTH = 120
    private const val MAX_NOTES_LENGTH = 500
    private const val MAX_LIST_LENGTH = 32
    private const val MAX_UID_LENGTH = 128
    private const val UID_SUFFIX = "@monarchfocus.app"
    private const val SUBTASKS_HEADER = "[Subtasks]"

    private val UTC_DATE_TIME_FORMAT: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC)
    private val LOCAL_DATE_TIME_FORMAT: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")
    private val LOCAL_DATE_TIME_SHORT_FORMAT: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmm")
    private val LOCAL_DATE_FORMAT: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyyMMdd")

    private val BASIC_DATE_REGEX = Regex("^\\d{8}$")
    private val RRULE_FREQ_REGEX = Regex("(?i)\\bFREQ=(DAILY|WEEKLY)\\b")
    private val DURATION_REGEX = Regex(
        "^([+-]?)P(?:(\\d+)W)?(?:(\\d+)D)?(?:T(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+)S)?)?$",
        RegexOption.IGNORE_CASE
    )
    private val SUBTASK_LINE_REGEX = Regex("^-\\s*\\[([ xX])]\\s*(.+)$")

    /**
     * Exports [tasks] into a valid RFC 5545 `VCALENDAR` string with CRLF line endings
     * and 75-octet UTF-8 line folding.
     */
    fun exportToIcs(
        tasks: List<TaskItem>,
        topics: List<LearningTopic> = emptyList(),
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val dtStamp = UTC_DATE_TIME_FORMAT.format(Instant.ofEpochMilli(nowEpochMs))
        val topicNames = topics.associate { it.id to it.name }
        val lines = mutableListOf(
            "BEGIN:VCALENDAR",
            "VERSION:2.0",
            "PRODID:-//Monarch Focus//Task Calendar//EN",
            "CALSCALE:GREGORIAN",
            "METHOD:PUBLISH"
        )

        for (task in tasks) {
            val baseDate = runCatching { LocalDate.parse(task.dateIso.trim()) }.getOrNull() ?: continue
            val cleanTitle = task.title.trim()
            if (cleanTitle.isEmpty()) {
                continue
            }
            val safeDuration = task.durationMinutes.coerceIn(MIN_DURATION_MINUTES, MAX_DURATION_MINUTES)
            val safeUid = sanitizeUidForExport(task.id)

            lines.add("BEGIN:VEVENT")
            lines.add("UID:$safeUid$UID_SUFFIX")
            lines.add("DTSTAMP:$dtStamp")

            val startMinute = task.startMinuteOfDay
            if (startMinute != null) {
                val clamped = startMinute.coerceIn(0, 1439)
                val startLocal = baseDate.atTime(LocalTime.of(clamped / 60, clamped % 60))
                val endLocal = startLocal.plusMinutes(safeDuration.toLong())
                lines.add("DTSTART:${LOCAL_DATE_TIME_FORMAT.format(startLocal)}")
                lines.add("DTEND:${LOCAL_DATE_TIME_FORMAT.format(endLocal)}")
            } else {
                lines.add("DTSTART;VALUE=DATE:${LOCAL_DATE_FORMAT.format(baseDate)}")
                lines.add("DTEND;VALUE=DATE:${LOCAL_DATE_FORMAT.format(baseDate.plusDays(1))}")
            }

            lines.add("SUMMARY:${escapeText(cleanTitle)}")

            val description = buildDescription(task, topicNames)
            if (description.isNotEmpty()) {
                lines.add("DESCRIPTION:${escapeText(description)}")
            }

            when (task.repeatRule) {
                RepeatRule.DAILY -> lines.add("RRULE:FREQ=DAILY")
                RepeatRule.WEEKLY -> lines.add("RRULE:FREQ=WEEKLY")
                RepeatRule.NONE -> Unit
            }

            lines.add("PRIORITY:${priorityToRfc(task.priority)}")
            lines.add("STATUS:CONFIRMED")
            lines.add("X-MONARCH-LIST:${escapeText(task.listName.trim().ifBlank { "My Tasks" })}")
            lines.add("X-MONARCH-DURATION:$safeDuration")
            lines.add("X-MONARCH-PRIORITY:${task.priority.name}")
            lines.add("X-MONARCH-COMPLETED:${if (task.completed) "TRUE" else "FALSE"}")
            if (!task.linkedTopicId.isNullOrBlank()) {
                lines.add("X-MONARCH-TOPIC-ID:${escapeText(task.linkedTopicId.trim())}")
            }

            lines.add("END:VEVENT")
        }

        lines.add("END:VCALENDAR")
        return lines.joinToString(separator = CRLF, postfix = CRLF) { line ->
            foldLineUtf8(line)
        }
    }

    /**
     * Parses RFC 5545 `VEVENT` and `VTODO` components into [TaskItem] entries.
     *
     * Safely ignores malformed components, nested `VALARM` blocks, and payloads over
     * [MAX_IMPORT_BYTES], and caps output to [MAX_IMPORTED_TASKS].
     */
    fun importFromIcs(
        icsContent: String,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<TaskItem> {
        if (icsContent.isBlank()) {
            return emptyList()
        }
        if (icsContent.toByteArray(Charsets.UTF_8).size > MAX_IMPORT_BYTES) {
            return emptyList()
        }

        val unfoldedLines = unfoldLines(icsContent)
        val imported = mutableListOf<TaskItem>()
        var currentKind: String? = null
        var alarmDepth = 0
        var props: MutableMap<String, ParsedProperty>? = null
        val nowMs = System.currentTimeMillis()

        for (line in unfoldedLines) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) {
                continue
            }
            val upper = trimmed.uppercase(Locale.ROOT)
            if (upper == "BEGIN:VEVENT" || upper == "BEGIN:VTODO") {
                currentKind = upper.substringAfter("BEGIN:")
                alarmDepth = 0
                props = linkedMapOf()
                continue
            }
            if (currentKind == null) {
                continue
            }
            if (upper == "BEGIN:VALARM") {
                alarmDepth += 1
                continue
            }
            if (upper == "END:VALARM") {
                alarmDepth = (alarmDepth - 1).coerceAtLeast(0)
                continue
            }
            if (upper == "END:$currentKind") {
                val collected = props
                val kind = currentKind
                currentKind = null
                alarmDepth = 0
                props = null
                if (collected != null && imported.size < MAX_IMPORTED_TASKS) {
                    val task = runCatching {
                        buildTaskFromProperties(kind, collected, zoneId, nowMs)
                    }.getOrNull()
                    if (task != null) {
                        imported.add(task)
                    }
                }
                continue
            }
            if (alarmDepth > 0) {
                continue
            }
            val parsed = parsePropertyLine(line) ?: continue
            props?.put(parsed.name, parsed)
        }

        return imported
    }

    private fun buildTaskFromProperties(
        kind: String,
        props: Map<String, ParsedProperty>,
        zoneId: ZoneId,
        nowMs: Long
    ): TaskItem? {
        val rawSummary = props["SUMMARY"]?.value ?: return null
        val title = unescapeText(rawSummary).trim().take(MAX_TITLE_LENGTH)
        if (title.isEmpty()) {
            return null
        }

        val startProp = props["DTSTART"] ?: if (kind == "VTODO") props["DUE"] else null
        val parsedStart = when {
            startProp != null -> parseDateTime(startProp, zoneId)
            kind == "VTODO" -> LocalDate.now(zoneId) to null
            else -> null
        } ?: return null

        val (startDate, startMinuteOfDay) = parsedStart
        val durationMinutes = resolveDurationMinutes(props, startProp, startDate, startMinuteOfDay, zoneId)
        val priority = resolvePriority(props)
        val repeatRule = resolveRepeatRule(props["RRULE"]?.value)
        val completed = props["X-MONARCH-COMPLETED"]?.value?.trim().equals("TRUE", ignoreCase = true) ||
            props["STATUS"]?.value?.trim().equals("COMPLETED", ignoreCase = true)

        val rawDescription = props["DESCRIPTION"]?.value?.let { unescapeText(it) }.orEmpty()
        val (notes, subtasks) = parseDescriptionAndSubtasks(rawDescription)

        val listName = props["X-MONARCH-LIST"]?.value
            ?.let { unescapeText(it).trim().take(MAX_LIST_LENGTH) }
            ?.takeIf { it.isNotEmpty() }
            ?: "My Tasks"

        val topicId = props["X-MONARCH-TOPIC-ID"]?.value
            ?.let { unescapeText(it).trim() }
            ?.takeIf { it.isNotEmpty() }

        val id = props["UID"]?.value
            ?.trim()
            ?.removeSuffix(UID_SUFFIX)
            ?.takeIf { it.isNotEmpty() && it.length <= MAX_UID_LENGTH }
            ?: UUID.randomUUID().toString()

        return TaskItem(
            id = id,
            title = title,
            notes = notes.trim().take(MAX_NOTES_LENGTH),
            dateIso = startDate.toString(),
            startMinuteOfDay = startMinuteOfDay,
            durationMinutes = durationMinutes,
            priority = priority,
            repeatRule = repeatRule,
            reminderEnabled = false,
            ringingAlarm = false,
            completed = completed,
            completedEpochMs = if (completed) nowMs else null,
            subtasks = subtasks,
            listName = listName,
            linkedTopicId = topicId,
            createdEpochMs = nowMs
        )
    }

    private fun resolveDurationMinutes(
        props: Map<String, ParsedProperty>,
        startProp: ParsedProperty?,
        startDate: LocalDate,
        startMinuteOfDay: Int?,
        zoneId: ZoneId
    ): Int {
        val monarchDuration = props["X-MONARCH-DURATION"]?.value?.trim()?.toIntOrNull()
        if (monarchDuration != null && monarchDuration > 0) {
            return monarchDuration.coerceIn(MIN_DURATION_MINUTES, MAX_DURATION_MINUTES)
        }

        val rfcDuration = props["DURATION"]?.value?.trim()?.let { parseRfcDurationMinutes(it) }
        if (rfcDuration != null && rfcDuration > 0) {
            return rfcDuration.coerceIn(MIN_DURATION_MINUTES, MAX_DURATION_MINUTES)
        }

        val endProp = props["DTEND"] ?: props["DUE"]
        if (startProp != null && endProp != null && startMinuteOfDay != null) {
            val startInstant = parseInstant(startProp, zoneId)
            val endInstant = parseInstant(endProp, zoneId)
            if (startInstant != null && endInstant != null) {
                val mins = Duration.between(startInstant, endInstant).toMinutes()
                if (mins > 0) {
                    return mins.toInt().coerceIn(MIN_DURATION_MINUTES, MAX_DURATION_MINUTES)
                }
            } else {
                val endParsed = parseDateTime(endProp, zoneId)
                if (endParsed != null && endParsed.second != null) {
                    val startLdt = startDate.atTime(startMinuteOfDay / 60, startMinuteOfDay % 60)
                    val endLdt = endParsed.first.atTime(endParsed.second!! / 60, endParsed.second!! % 60)
                    val mins = Duration.between(startLdt, endLdt).toMinutes()
                    if (mins > 0) {
                        return mins.toInt().coerceIn(MIN_DURATION_MINUTES, MAX_DURATION_MINUTES)
                    }
                }
            }
        }

        return DEFAULT_DURATION_MINUTES
    }

    private fun parseRfcDurationMinutes(raw: String): Int? {
        val match = DURATION_REGEX.matchEntire(raw) ?: return null
        if (match.groupValues[1] == "-") {
            return null
        }
        val weeks = match.groupValues[2].toLongOrNull() ?: 0L
        val days = match.groupValues[3].toLongOrNull() ?: 0L
        val hours = match.groupValues[4].toLongOrNull() ?: 0L
        val minutes = match.groupValues[5].toLongOrNull() ?: 0L
        val seconds = match.groupValues[6].toLongOrNull() ?: 0L
        val totalMinutes = weeks * 7L * 24L * 60L +
            days * 24L * 60L +
            hours * 60L +
            minutes +
            (if (seconds >= 30L) 1L else 0L)
        if (totalMinutes <= 0L) {
            return null
        }
        return totalMinutes.coerceAtMost(MAX_DURATION_MINUTES.toLong()).toInt()
    }

    private fun resolvePriority(props: Map<String, ParsedProperty>): TaskPriority {
        val custom = props["X-MONARCH-PRIORITY"]?.value?.trim()?.uppercase(Locale.ROOT)
        if (custom != null) {
            TaskPriority.entries.firstOrNull { it.name == custom }?.let { return it }
        }
        val numeric = props["PRIORITY"]?.value?.trim()?.toIntOrNull() ?: return TaskPriority.NORMAL
        return when (numeric) {
            1, 2 -> TaskPriority.CRITICAL
            3, 4 -> TaskPriority.HIGH
            5, 6 -> TaskPriority.NORMAL
            7, 8, 9 -> TaskPriority.LOW
            else -> TaskPriority.NORMAL
        }
    }

    private fun resolveRepeatRule(rawRrule: String?): RepeatRule {
        if (rawRrule.isNullOrBlank()) {
            return RepeatRule.NONE
        }
        val freq = RRULE_FREQ_REGEX.find(rawRrule)?.groupValues?.getOrNull(1)?.uppercase(Locale.ROOT)
        return when (freq) {
            "DAILY" -> RepeatRule.DAILY
            "WEEKLY" -> RepeatRule.WEEKLY
            else -> RepeatRule.NONE
        }
    }

    private fun parseDateTime(prop: ParsedProperty, targetZone: ZoneId): Pair<LocalDate, Int?>? {
        val raw = prop.value.trim()
        if (raw.isEmpty()) {
            return null
        }
        val isDateOnly = prop.params["VALUE"].equals("DATE", ignoreCase = true) ||
            BASIC_DATE_REGEX.matches(raw)
        if (isDateOnly) {
            val date = runCatching { LocalDate.parse(raw.take(8), LOCAL_DATE_FORMAT) }.getOrNull()
                ?: return null
            return date to null
        }

        if (raw.endsWith("Z", ignoreCase = true)) {
            val ldt = parseLocalDateTime(raw.dropLast(1)) ?: return null
            val zoned = ldt.atZone(ZoneOffset.UTC).withZoneSameInstant(targetZone)
            return zoned.toLocalDate() to (zoned.hour * 60 + zoned.minute)
        }

        val tzid = prop.params["TZID"]
        if (!tzid.isNullOrBlank()) {
            val ldt = parseLocalDateTime(raw) ?: return null
            val sourceZone = runCatching { ZoneId.of(tzid) }.getOrNull() ?: targetZone
            val zoned = ldt.atZone(sourceZone).withZoneSameInstant(targetZone)
            return zoned.toLocalDate() to (zoned.hour * 60 + zoned.minute)
        }

        val ldt = parseLocalDateTime(raw) ?: return null
        return ldt.toLocalDate() to (ldt.hour * 60 + ldt.minute)
    }

    private fun parseInstant(prop: ParsedProperty, targetZone: ZoneId): Instant? {
        val raw = prop.value.trim()
        if (raw.isEmpty() || prop.params["VALUE"].equals("DATE", ignoreCase = true) || BASIC_DATE_REGEX.matches(raw)) {
            return null
        }
        if (raw.endsWith("Z", ignoreCase = true)) {
            val ldt = parseLocalDateTime(raw.dropLast(1)) ?: return null
            return ldt.toInstant(ZoneOffset.UTC)
        }
        val ldt = parseLocalDateTime(raw) ?: return null
        val tzid = prop.params["TZID"]
        val zone = if (!tzid.isNullOrBlank()) {
            runCatching { ZoneId.of(tzid) }.getOrNull() ?: targetZone
        } else {
            targetZone
        }
        return ldt.atZone(zone).toInstant()
    }

    private fun parseLocalDateTime(raw: String): LocalDateTime? {
        return runCatching { LocalDateTime.parse(raw, LOCAL_DATE_TIME_FORMAT) }.getOrNull()
            ?: runCatching { LocalDateTime.parse(raw, LOCAL_DATE_TIME_SHORT_FORMAT) }.getOrNull()
    }

    private fun buildDescription(task: TaskItem, topicNames: Map<String, String>): String {
        val parts = mutableListOf<String>()
        val cleanNotes = task.notes.trim()
        if (cleanNotes.isNotEmpty()) {
            parts.add(cleanNotes)
        }
        val topicLabel = task.linkedTopicId?.let { topicNames[it] }
        if (!topicLabel.isNullOrBlank() && cleanNotes.isEmpty()) {
            parts.add("Topic: $topicLabel")
        }
        if (task.subtasks.isNotEmpty()) {
            val block = buildString {
                append(SUBTASKS_HEADER)
                for (sub in task.subtasks) {
                    val mark = if (sub.completed) "x" else " "
                    append('\n')
                    append("- [$mark] ")
                    append(sub.title.trim())
                }
            }
            parts.add(block)
        }
        return parts.joinToString("\n\n")
    }

    private fun parseDescriptionAndSubtasks(description: String): Pair<String, List<SubTask>> {
        if (description.isEmpty()) {
            return "" to emptyList()
        }
        val markerIndex = description.indexOf(SUBTASKS_HEADER)
        if (markerIndex == -1) {
            return description to emptyList()
        }
        val before = description.substring(0, markerIndex).trimEnd()
        val after = description.substring(markerIndex + SUBTASKS_HEADER.length)
        val subtasks = mutableListOf<SubTask>()
        for (line in after.lines()) {
            val match = SUBTASK_LINE_REGEX.matchEntire(line.trim()) ?: continue
            val done = match.groupValues[1].equals("x", ignoreCase = true)
            val title = match.groupValues[2].trim().take(MAX_TITLE_LENGTH)
            if (title.isNotEmpty()) {
                subtasks.add(
                    SubTask(
                        id = UUID.randomUUID().toString(),
                        title = title,
                        completed = done
                    )
                )
            }
        }
        return before to subtasks
    }

    private fun priorityToRfc(priority: TaskPriority): Int = when (priority) {
        TaskPriority.CRITICAL -> 1
        TaskPriority.HIGH -> 3
        TaskPriority.NORMAL -> 5
        TaskPriority.LOW -> 9
    }

    private fun sanitizeUidForExport(rawId: String): String {
        val cleaned = rawId.trim().replace(Regex("[^A-Za-z0-9._-]"), "-")
        return cleaned.ifBlank { UUID.randomUUID().toString() }
    }

    private fun unfoldLines(raw: String): List<String> {
        val normalized = raw.replace("\r\n", "\n").replace("\r", "\n")
        val unfolded = mutableListOf<String>()
        for (line in normalized.split('\n')) {
            if ((line.startsWith(' ') || line.startsWith('\t')) && unfolded.isNotEmpty()) {
                unfolded[unfolded.lastIndex] = unfolded.last() + line.substring(1)
            } else {
                unfolded.add(line)
            }
        }
        return unfolded
    }

    private fun parsePropertyLine(line: String): ParsedProperty? {
        var inQuotes = false
        var colonIndex = -1
        for (i in line.indices) {
            val c = line[i]
            if (c == '"') {
                inQuotes = !inQuotes
            } else if (c == ':' && !inQuotes) {
                colonIndex = i
                break
            }
        }
        if (colonIndex <= 0) {
            return null
        }

        val header = line.substring(0, colonIndex)
        val value = line.substring(colonIndex + 1)
        val segments = splitOutsideQuotes(header, ';')
        if (segments.isEmpty()) {
            return null
        }

        val name = segments[0].trim().uppercase(Locale.ROOT)
        if (name.isEmpty()) {
            return null
        }
        val params = linkedMapOf<String, String>()
        for (i in 1 until segments.size) {
            val eqIndex = segments[i].indexOf('=')
            if (eqIndex <= 0) {
                continue
            }
            val key = segments[i].substring(0, eqIndex).trim().uppercase(Locale.ROOT)
            val paramVal = segments[i].substring(eqIndex + 1).trim().trim('"')
            if (key.isNotEmpty()) {
                params[key] = paramVal
            }
        }
        return ParsedProperty(name = name, params = params, value = value)
    }

    private fun splitOutsideQuotes(input: String, delimiter: Char): List<String> {
        val parts = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        for (c in input) {
            if (c == '"') {
                inQuotes = !inQuotes
                current.append(c)
            } else if (c == delimiter && !inQuotes) {
                parts.add(current.toString())
                current.setLength(0)
            } else {
                current.append(c)
            }
        }
        parts.add(current.toString())
        return parts
    }

    internal fun escapeText(value: String): String {
        val normalized = value.replace("\r\n", "\n").replace("\r", "\n")
        val builder = StringBuilder(normalized.length + 16)
        for (c in normalized) {
            when (c) {
                '\\' -> builder.append("\\\\")
                ';' -> builder.append("\\;")
                ',' -> builder.append("\\,")
                '\n' -> builder.append("\\n")
                else -> builder.append(c)
            }
        }
        return builder.toString()
    }

    internal fun unescapeText(value: String): String {
        val builder = StringBuilder(value.length)
        var i = 0
        while (i < value.length) {
            val c = value[i]
            if (c == '\\' && i + 1 < value.length) {
                val next = value[i + 1]
                when (next) {
                    'n', 'N' -> builder.append('\n')
                    ',' -> builder.append(',')
                    ';' -> builder.append(';')
                    '\\' -> builder.append('\\')
                    else -> builder.append(next)
                }
                i += 2
            } else {
                builder.append(c)
                i += 1
            }
        }
        return builder.toString()
    }

    /**
     * Folds a single content line at [MAX_LINE_OCTETS] UTF-8 bytes without splitting
     * multi-byte code points or UTF-16 surrogate pairs.
     */
    internal fun foldLineUtf8(line: String): String {
        val bytes = line.toByteArray(Charsets.UTF_8)
        if (bytes.size <= MAX_LINE_OCTETS) {
            return line
        }
        val out = StringBuilder(line.length + 16)
        var currentOctets = 0
        var index = 0
        while (index < line.length) {
            val codePoint = line.codePointAt(index)
            val charCount = Character.charCount(codePoint)
            val fragment = line.substring(index, index + charCount)
            val fragmentOctets = fragment.toByteArray(Charsets.UTF_8).size
            if (currentOctets + fragmentOctets > MAX_LINE_OCTETS && currentOctets > 0) {
                out.append(CRLF).append(' ')
                currentOctets = 1
            }
            out.append(fragment)
            currentOctets += fragmentOctets
            index += charCount
        }
        return out.toString()
    }

    private data class ParsedProperty(
        val name: String,
        val params: Map<String, String>,
        val value: String
    )
}
