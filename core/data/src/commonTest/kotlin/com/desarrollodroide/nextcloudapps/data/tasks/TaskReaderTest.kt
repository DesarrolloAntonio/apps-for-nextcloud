package com.desarrollodroide.nextcloudapps.data.tasks

import com.desarrollodroide.nextcloudapps.model.tasks.TaskReminder
import com.desarrollodroide.nextcloudapps.model.tasks.TaskRepeat
import com.desarrollodroide.nextcloudapps.model.tasks.TaskStatus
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
        assertEquals(true, task.isPublic)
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
        fun repeat(rule: String) = read("RRULE:$rule").repeat?.let(::readRepeat)

        assertEquals(TaskRepeat(TaskRepeat.Frequency.WEEK), repeat("FREQ=WEEKLY;BYDAY=MO"))
        assertEquals(TaskRepeat(TaskRepeat.Frequency.MONTH, 3), repeat("INTERVAL=3;FREQ=MONTHLY"))
        assertEquals(TaskRepeat(TaskRepeat.Frequency.OTHER), repeat("FREQ=HOURLY"))
        assertNull(read("SUMMARY:a").repeat)
    }

    @Test
    fun `reminders are told in minutes or as a moment`() {
        fun reminder(trigger: String) = readReminder(
            read("BEGIN:VALARM\nACTION:DISPLAY\n$trigger\nEND:VALARM").reminders.single(), kotlinx.datetime.TimeZone.UTC
        )

        assertEquals(TaskReminder(minutesBefore = 15), reminder("TRIGGER:-PT15M"))
        assertEquals(TaskReminder(minutesBefore = 26 * 60), reminder("TRIGGER;RELATED=END:-P1DT2H"))
        assertEquals(TaskReminder(minutesBefore = 7 * 24 * 60), reminder("TRIGGER:-P1W"))
        assertEquals(TaskReminder(minutesBefore = 0), reminder("TRIGGER:PT0S"))
        assertEquals(TaskReminder(minutesBefore = -60), reminder("TRIGGER:PT1H"))
        assertEquals(9 * 60, reminder("TRIGGER;VALUE=DATE-TIME:20261224T090000Z")?.at?.minuteOfDay)
        assertNull(reminder("TRIGGER:whenever"))
    }

    @Test
    fun `a private task says so`() {
        assertEquals(false, read("CLASS:PRIVATE").isPublic)
        assertEquals(false, read("CLASS:CONFIDENTIAL").isPublic)
        assertEquals(true, read("CLASS:PUBLIC").isPublic)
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
