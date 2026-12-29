package com.desarrollodroide.nextcloudapps.data.tasks

import com.desarrollodroide.nextcloudapps.model.tasks.TaskAccess
import com.desarrollodroide.nextcloudapps.model.tasks.TaskDate
import com.desarrollodroide.nextcloudapps.model.tasks.TaskReminder
import com.desarrollodroide.nextcloudapps.model.tasks.TaskRepeat
import com.desarrollodroide.nextcloudapps.model.tasks.TaskRepeat.Frequency
import com.desarrollodroide.nextcloudapps.model.tasks.TaskStatus
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class TaskReaderTest {

    private fun file(lines: String) =
        "BEGIN:VCALENDAR\nVERSION:2.0\nBEGIN:VTODO\nUID:1\n$lines\nEND:VTODO\nEND:VCALENDAR\n"

    private fun read(lines: String) = assertIs<TaskFile.Readable>(readTaskFile(file(lines))).fields

    /** What the web app of Nextcloud writes. */
    @Test
    fun `a task of the web is read whole`() {
        val task = read(
            """
            CREATED:20261220T100000Z
            LAST-MODIFIED:20261221T100000Z
            DTSTAMP:20261221T100000Z
            SUMMARY:Update Nextcloud
            DESCRIPTION:From 34 to **35**\, tonight
            PRIORITY:1
            PERCENT-COMPLETE:40
            STATUS:IN-PROCESS
            DTSTART:20261224T080000Z
            DUE:20261224T170000Z
            CATEGORIES:server,home lab
            RELATED-TO:parent
            X-PINNED:true
            LOCATION:Basement
            URL:https://nextcloud.com
            """.trimIndent()
        )

        assertEquals("1", task.uid)
        assertEquals("Update Nextcloud", task.title)
        assertEquals("From 34 to **35**, tonight", task.notes)
        assertEquals(1, task.priority)
        assertEquals(40, task.percent)
        assertEquals(TaskStatus.IN_PROCESS, task.status)
        assertEquals("2026-12-24T08:00 UTC", task.start?.toStored())
        assertEquals("2026-12-24T17:00 UTC", task.due?.toStored())
        assertEquals(listOf("server", "home lab"), task.tags)
        assertEquals("parent", task.parentUid)
        assertEquals(true, task.pinned)
        assertEquals("Basement", task.location)
        assertEquals("https://nextcloud.com", task.url)
        assertEquals("2026-12-20T10:00 UTC", task.createdAt?.toStored())
        assertEquals("2026-12-21T10:00 UTC", task.modifiedAt?.toStored())
    }

    @Test
    fun `a task with only its name is enough`() {
        val task = read("SUMMARY:Milk")

        assertEquals("Milk", task.title)
        assertEquals(TaskStatus.NEEDS_ACTION, task.status)
        assertEquals(0, task.priority)
        assertNull(task.due)
        assertEquals(TaskAccess.PUBLIC, task.access)
    }

    @Test
    fun `a task with the date it was done is done whatever its status says`() {
        assertEquals(TaskStatus.COMPLETED, read("STATUS:COMPLETED").status)
        assertEquals(TaskStatus.COMPLETED, read("COMPLETED:20261224T100000Z\nSTATUS:NEEDS-ACTION").status)
        assertEquals(TaskStatus.CANCELLED, read("STATUS:CANCELLED").status)
        assertEquals(TaskStatus.NEEDS_ACTION, read("STATUS:SOMETHING").status)
    }

    @Test
    fun `tags may come in several lines`() {
        assertEquals(listOf("a", "b,c", "d"), read("CATEGORIES:a,b\\,c\nCATEGORIES:d,a").tags)
    }

    @Test
    fun `only the parent is the parent`() {
        assertEquals("p", read("RELATED-TO;RELTYPE=CHILD:c\nRELATED-TO;RELTYPE=PARENT:p").parentUid)
        assertNull(read("RELATED-TO;RELTYPE=SIBLING:s").parentUid)
        // Nobody is its own parent, and it would hide the task inside itself.
        assertNull(read("RELATED-TO:1").parentUid)
    }

    @Test
    fun `numbers out of place do not break the task`() {
        assertEquals(0, read("PRIORITY:high").priority)
        assertEquals(9, read("PRIORITY:12").priority)
        assertEquals(100, read("PERCENT-COMPLETE:250").percent)
    }

    @Test
    fun `how often it repeats is told`() {
        fun repeat(rule: String) = read("RRULE:$rule").repeat?.let { readRepeat(it, TimeZone.UTC) }

        assertEquals(TaskRepeat(Frequency.WEEK, weekDays = listOf(1)), repeat("FREQ=WEEKLY;BYDAY=MO"))
        assertEquals(TaskRepeat(Frequency.MONTH, 3), repeat("INTERVAL=3;FREQ=MONTHLY"))
        assertEquals(TaskRepeat(Frequency.OTHER, isWhole = false), repeat("FREQ=HOURLY"))
        assertEquals(TaskRepeat(Frequency.MONTH, 2, isWhole = false), repeat("FREQ=MONTHLY;INTERVAL=2;BYHOUR=9"))
        assertNull(read("SUMMARY:a").repeat)
    }

    @Test
    fun `on which days it repeats and until when is told`() {
        fun repeat(rule: String) = readRepeat(rule, TimeZone.of("Europe/Berlin"))

        assertEquals(
            TaskRepeat(Frequency.MONTH, weekDays = listOf(5), position = -1), repeat("FREQ=MONTHLY;BYDAY=-1FR")
        )
        assertEquals(
            TaskRepeat(Frequency.MONTH, weekDays = listOf(6, 7), position = 2),
            repeat("FREQ=MONTHLY;BYDAY=SA,SU;BYSETPOS=2")
        )
        assertEquals(
            TaskRepeat(Frequency.YEAR, months = listOf(3, 9), monthDays = listOf(1, 15), count = 4),
            repeat("FREQ=YEARLY;BYMONTH=9,3;BYMONTHDAY=15,1;COUNT=4")
        )
        val day = LocalDate(2027, 3, 1).toEpochDays()
        assertEquals(day, repeat("FREQ=DAILY;UNTIL=20270301").until)
        assertEquals(day, repeat("FREQ=DAILY;UNTIL=20270301T000000Z").until)
        // The last minute of that day in Berlin.
        assertEquals(day, repeat("FREQ=DAILY;UNTIL=20270301T225900Z").until)
    }

    @Test
    fun `a way of repeating that cannot be shown whole says so`() {
        val rules = listOf(
            "FREQ=DAILY;BYMONTH=3", "FREQ=WEEKLY;BYMONTH=3", "FREQ=MONTHLY;BYDAY=1MO,2TU", "FREQ=MONTHLY;BYDAY=MO",
            "FREQ=MONTHLY;BYMONTHDAY=-1", "FREQ=YEARLY;BYDAY=1MO", "FREQ=MONTHLY;BYDAY=MO;BYSETPOS=1,2",
            "FREQ=MONTHLY;BYDAY=MO;BYMONTHDAY=3"
        )
        for (rule in rules) assertEquals(false, readRepeat(rule, TimeZone.UTC).isWhole, rule)
    }

    @Test
    fun `what is chosen is written so that it is read the same`() {
        val zone = TimeZone.of("America/Bogota")
        val until = LocalDate(2027, 3, 1).toEpochDays()
        val chosen = listOf(
            TaskRepeat(Frequency.DAY, 3, until = until), TaskRepeat(Frequency.DAY),
            TaskRepeat(Frequency.WEEK, weekDays = listOf(1, 3, 7), count = 10),
            TaskRepeat(Frequency.MONTH, monthDays = listOf(1, 31)),
            TaskRepeat(Frequency.MONTH, weekDays = listOf(4), position = 3),
            TaskRepeat(Frequency.MONTH, weekDays = listOf(1, 2, 3, 4, 5), position = -2),
            TaskRepeat(Frequency.YEAR, months = listOf(2, 7), weekDays = listOf(1), position = 1),
            TaskRepeat(Frequency.YEAR)
        )
        for (repeat in chosen) for (hasTime in listOf(true, false)) {
            assertEquals(repeat, readRepeat(RepeatRule.textOf(repeat, hasTime, zone), zone))
        }
        assertEquals("FREQ=YEARLY;BYMONTH=2,7;BYDAY=1MO", RepeatRule.textOf(chosen[6], true, zone))
        assertEquals("FREQ=DAILY;INTERVAL=3;UNTIL=20270301", RepeatRule.textOf(chosen[0], false, zone))
        assertEquals("FREQ=DAILY;INTERVAL=3;UNTIL=20270302T045900Z", RepeatRule.textOf(chosen[0], true, zone))
    }

    @Test
    fun `reminders are told in minutes or as a moment`() {
        fun reminder(trigger: String) = readReminder(
            read("BEGIN:VALARM\nACTION:DISPLAY\n$trigger\nEND:VALARM").reminders.single(), TimeZone.UTC
        )

        assertEquals(TaskReminder(minutesBefore = 15), reminder("TRIGGER:-PT15M"))
        assertEquals(TaskReminder(26 * 60, isFromStart = false), reminder("TRIGGER;RELATED=END:-P1DT2H"))
        assertEquals(TaskReminder(minutesBefore = 7 * 24 * 60), reminder("TRIGGER:-P1W"))
        assertEquals(TaskReminder(minutesBefore = 0), reminder("TRIGGER:PT0S"))
        assertEquals(TaskReminder(minutesBefore = -60), reminder("TRIGGER:PT1H"))
        assertEquals(9 * 60, reminder("TRIGGER;VALUE=DATE-TIME:20261224T090000Z")?.at?.minuteOfDay)
        assertNull(reminder("TRIGGER:whenever"))
    }

    @Test
    fun `a reminder is written so that it is read the same`() {
        val zone = TimeZone.of("Europe/Berlin")
        val lines = mapOf(
            TaskReminder(minutesBefore = 0) to "TRIGGER;RELATED=START:PT0S",
            TaskReminder(minutesBefore = 10, isFromStart = false) to "TRIGGER;RELATED=END:-PT10M",
            TaskReminder(minutesBefore = 15 * 60) to "TRIGGER;RELATED=START:-PT15H",
            TaskReminder(minutesBefore = 39 * 60) to "TRIGGER;RELATED=START:-P1DT15H",
            TaskReminder(minutesBefore = 7 * 24 * 60) to "TRIGGER;RELATED=START:-P1W",
            TaskReminder(minutesBefore = -9 * 60) to "TRIGGER;RELATED=START:PT9H",
            TaskReminder(at = TaskDate(LocalDate(2026, 12, 24).toEpochDays(), 9 * 60)) to
                "TRIGGER;VALUE=DATE-TIME:20261224T080000Z"
        )
        for ((reminder, line) in lines) {
            assertEquals(line, reminder.toTrigger(zone))
            assertEquals(reminder, readReminder(line, zone))
        }
    }

    @Test
    fun `a private task says so`() {
        assertEquals(TaskAccess.PRIVATE, read("CLASS:PRIVATE").access)
        assertEquals(TaskAccess.PRIVATE, read("CLASS:X-SOMETHING").access)
        assertEquals(TaskAccess.CONFIDENTIAL, read("CLASS:CONFIDENTIAL").access)
        assertEquals(TaskAccess.PUBLIC, read("CLASS:PUBLIC").access)
    }

    @Test
    fun `an event is told apart from a file that cannot be read`() {
        assertEquals(TaskFile.NotATask, readTaskFile("BEGIN:VCALENDAR\nBEGIN:VEVENT\nUID:1\nEND:VEVENT\nEND:VCALENDAR"))
        assertEquals(TaskFile.Unreadable, readTaskFile("BEGIN:VCALENDAR\nBEGIN:VTODO\nUID:1"))
        assertEquals(
            TaskFile.Unreadable,
            readTaskFile("BEGIN:VCALENDAR\nBEGIN:VTODO\nSUMMARY:No uid\nEND:VTODO\nEND:VCALENDAR")
        )
    }
}
