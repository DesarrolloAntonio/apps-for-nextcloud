package com.desarrollodroide.nextcloudapps.data.tasks

import com.desarrollodroide.nextcloudapps.model.tasks.TaskStatus
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class TaskMergeTest {

    private fun file(lines: String) = "BEGIN:VCALENDAR\nBEGIN:VTODO\nUID:1\n$lines\nEND:VTODO\nEND:VCALENDAR\n"

    private fun read(lines: String) = assertIs<TaskFile.Readable>(readTaskFile(file(lines))).fields

    private fun merge(base: String, mine: String, server: String): TaskMerge {
        val (before, here, there) = listOf(base, mine, server).map { read(it).edits }
        val now = Moment(IcsDate(LocalDate(2027, 1, 1), LocalTime(0, 0), IcsDate.UTC), TimeZone.UTC)
        return mergeTask(before, here, there, mergeCourse(before, here, there, file(base), file(server), now))
    }

    @Test
    fun `what changed on one side only is taken from it`() {
        val merged = merge(
            base = "SUMMARY:a\nDESCRIPTION:n\nPRIORITY:1",
            mine = "SUMMARY:mine\nDESCRIPTION:n\nPRIORITY:1",
            server = "SUMMARY:a\nDESCRIPTION:theirs\nPRIORITY:5"
        )

        assertFalse(merged.asks)
        assertEquals("mine", merged.edits.title)
        assertEquals("theirs", merged.edits.notes)
        assertEquals(5, merged.edits.priority)
    }

    @Test
    fun `the title and the notes changed on both sides are asked about`() {
        assertTrue(merge("SUMMARY:a", "SUMMARY:b", "SUMMARY:c").asksTitle)
        assertTrue(merge("DESCRIPTION:a", "DESCRIPTION:b", "DESCRIPTION:c").asksNotes)
        assertTrue(merge("DESCRIPTION:a", "SUMMARY:x", "DESCRIPTION:c").asksNotes)
    }

    @Test
    fun `the same change on both sides is not a question`() {
        assertFalse(merge("SUMMARY:a", "SUMMARY:b", "SUMMARY:b").asks)
    }

    @Test
    fun `for the rest what was done here wins`() {
        val merged = merge(
            base = "PRIORITY:1\nDUE;VALUE=DATE:20261224",
            mine = "PRIORITY:5\nDUE;VALUE=DATE:20261225",
            server = "PRIORITY:9\nDUE;VALUE=DATE:20261226\nSTATUS:COMPLETED\nCOMPLETED:20261224T100000Z"
        )

        assertFalse(merged.asks)
        assertEquals(5, merged.edits.priority)
        assertEquals("2026-12-25", merged.edits.dates.due?.toStored())
        assertEquals(TaskStatus.COMPLETED, merged.edits.progress.status)
    }

    @Test
    fun `tags put and removed on each side add up`() {
        val merged = merge("CATEGORIES:a,b,c", "CATEGORIES:b,c,mine", "CATEGORIES:a,b,theirs")

        assertEquals(listOf("b", "theirs", "mine"), merged.edits.tags)
    }

    @Test
    fun `in one that repeats the side that got further wins`() {
        val base = "RRULE:FREQ=DAILY\nDUE;VALUE=DATE:20261224"
        fun due(mine: Int, server: Int) = merge(
            base, base.replace("20261224", "202612$mine"), base.replace("20261224", "202612$server")
        ).edits.dates.due?.day?.day

        assertEquals(27, due(mine = 25, server = 27))
        assertEquals(27, due(mine = 27, server = 25))
    }

    @Test
    fun `a task done here that repeats now on the server is not closed`() {
        val merged = merge(
            base = "DUE;VALUE=DATE:20261224",
            mine = "DUE;VALUE=DATE:20261224\nSTATUS:COMPLETED\nCOMPLETED:20261224T100000Z",
            server = "DUE;VALUE=DATE:20261224\nRRULE:FREQ=DAILY"
        )

        assertEquals(TaskStatus.NEEDS_ACTION, merged.edits.progress.status)
    }

    @Test
    fun `notes one after the other`() {
        assertEquals("mine\n\ntheirs", joinNotes("mine\n", "\ntheirs"))
        assertEquals("all of it", joinNotes("all of it", "all"))
        assertEquals("all of it", joinNotes("all", "all of it"))
    }

    @Test
    fun `how far it has got goes with how many times are left`() {
        fun course(day: Int, left: Int) = "RRULE:FREQ=DAILY;COUNT=$left\nDUE;VALUE=DATE:202701$day"
        fun merged(mine: String, server: String) =
            merge(course(10, 9), mine, server).edits.let { it.dates.due?.day?.day to it.repeat }

        assertEquals(13 to "FREQ=DAILY;COUNT=6", merged(mine = course(13, 6), server = course(11, 8)))
        assertEquals(13 to "FREQ=DAILY;COUNT=6", merged(mine = course(11, 8), server = course(13, 6)))
        assertEquals(11 to "FREQ=DAILY;COUNT=8", merged(mine = course(11, 8), server = course(11, 8)))
        assertEquals(11 to "FREQ=DAILY;COUNT=8", merged(mine = course(10, 9), server = course(11, 8)))
    }

    @Test
    fun `a day chosen here does not count when it repeats in another way there`() {
        val merged = merge(
            base = "RRULE:FREQ=WEEKLY\nDUE;VALUE=DATE:20270110",
            mine = "RRULE:FREQ=WEEKLY\nDUE;VALUE=DATE:20270112",
            server = "RRULE:FREQ=MONTHLY\nDUE;VALUE=DATE:20270111"
        )

        assertEquals("FREQ=MONTHLY" to "2027-01-11", merged.edits.let { it.repeat to it.dates.due?.toStored() })
    }

    private fun TaskMerge.course() = edits.let { Triple(it.dates.due?.toStored(), it.repeat, it.progress.status) }

    @Test
    fun `how it repeats when it is chosen here stays whatever is done there`() {
        val base = "RRULE:FREQ=WEEKLY\nDUE;VALUE=DATE:20270104"

        val done = merge(base, base.replace("WEEKLY", "MONTHLY"), base.replace("20270104", "20270111"))
        assertEquals(Triple("2027-01-11", "FREQ=MONTHLY", TaskStatus.NEEDS_ACTION), done.course())

        fun course(day: String, left: Int) = "RRULE:FREQ=WEEKLY;COUNT=$left\nDUE;VALUE=DATE:$day"
        val longer = merge(course("20270104", 3), mine = course("20270104", 9), server = course("20270111", 2))
        assertEquals(Triple("2027-01-11", "FREQ=WEEKLY;COUNT=9", TaskStatus.NEEDS_ACTION), longer.course())

        val ended = merge(base, mine = course("20270104", 2), server = base.replace("20270104", "20270111"))
        assertEquals("FREQ=WEEKLY;COUNT=2", ended.edits.repeat)
    }

    @Test
    fun `one that is told not to repeat any more does not`() {
        val merged = merge(
            base = "RRULE:FREQ=WEEKLY\nDUE;VALUE=DATE:20270104",
            mine = "DUE;VALUE=DATE:20270104",
            server = "RRULE:FREQ=WEEKLY\nDUE;VALUE=DATE:20270111"
        )

        assertEquals(Triple("2027-01-11", null, TaskStatus.NEEDS_ACTION), merged.course())
    }

    @Test
    fun `one that was done there and is told to repeat here goes on to the next time`() {
        val merged = merge(
            base = "DUE;VALUE=DATE:20270104",
            mine = "RRULE:FREQ=WEEKLY\nDUE;VALUE=DATE:20270104",
            server = "DUE;VALUE=DATE:20270104\nSTATUS:COMPLETED\nCOMPLETED:20270104T100000Z"
        )

        assertEquals(Triple("2027-01-11", "FREQ=WEEKLY", TaskStatus.NEEDS_ACTION), merged.course())
    }

    @Test
    fun `how far it has got here is not for the next time`() {
        val base = "RRULE:FREQ=WEEKLY\nDUE;VALUE=DATE:20270104"
        val next = base.replace("20270104", "20270111")
        val half = "$base\nSTATUS:IN-PROCESS\nPERCENT-COMPLETE:50"

        assertEquals(0, merge(base, half, next).edits.progress.percent)
        assertEquals(50, merge(base, half, base.replace("20270104", "20270106")).edits.progress.percent)
        val cancelled = merge(base, "$base\nSTATUS:CANCELLED", next)
        assertEquals(Triple("2027-01-11", "FREQ=WEEKLY", TaskStatus.CANCELLED), cancelled.course())
    }

    @Test
    fun `one cancelled there while another day was chosen here is still cancelled`() {
        val base = "RRULE:FREQ=WEEKLY\nDUE;VALUE=DATE:20270104"

        val merged = merge(base, base.replace("20270104", "20270106"), "$base\nSTATUS:CANCELLED")

        assertEquals(Triple("2027-01-06", "FREQ=WEEKLY", TaskStatus.CANCELLED), merged.course())
    }

    @Test
    fun `reminders put and removed on each side add up`() {
        fun alarms(vararg minutes: Int) =
            minutes.joinToString("\n") { "BEGIN:VALARM\nACTION:DISPLAY\nTRIGGER:-PT${it}M\nEND:VALARM" }

        val merged = merge(alarms(1, 2, 3), alarms(2, 3, 40), alarms(1, 2, 50))

        assertEquals(listOf(2, 50, 40).map { "TRIGGER:-PT${it}M" }, merged.edits.reminders)
    }
}
