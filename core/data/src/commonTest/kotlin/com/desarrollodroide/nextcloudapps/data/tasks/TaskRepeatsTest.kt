package com.desarrollodroide.nextcloudapps.data.tasks

import com.desarrollodroide.nextcloudapps.model.tasks.TaskStatus
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TaskRepeatsTest {

    private val at = IcsDate(LocalDate(2027, 1, 15), LocalTime(9, 30), IcsDate.UTC)
    private var device = TimeZone.of("Europe/Berlin")

    private fun file(lines: String) =
        "BEGIN:VCALENDAR\nBEGIN:VTODO\nUID:1\n${lines.trim()}\nEND:VTODO\nEND:VCALENDAR\n".replace("\n", "\r\n")

    private fun read(ics: String) = assertIs<TaskFile.Readable>(readTaskFile(ics)).fields

    private fun done(ics: String): TaskEdits? = read(ics).edits.done(ics, Moment(at, device))

    /** The lines of the task that change by doing it once, with what they say then. */
    private fun changed(lines: String): List<String> {
        val ics = file(lines)
        val written = writeTaskFile(ics, assertNotNull(done(ics)), at)
        return (written.split("\r\n") - ics.split("\r\n").toSet())
            .filterNot { it.startsWith("LAST-MODIFIED") || it.startsWith("DTSTAMP") }
    }

    private fun isClosedBy(lines: String) = assertNotNull(done(file(lines))).progress.status == TaskStatus.COMPLETED

    @Test
    fun `only its dates change`() {
        assertEquals(
            listOf("DTSTART;VALUE=DATE:20270120", "DUE;VALUE=DATE:20270122"),
            changed("DTSTART;VALUE=DATE:20270113\nDUE;VALUE=DATE:20270115\nRRULE:FREQ=WEEKLY\nSUMMARY:Water the plants")
        )
    }

    @Test
    fun `what was half done starts again`() {
        val half = file("DUE;VALUE=DATE:20270115\nRRULE:FREQ=DAILY\nSTATUS:IN-PROCESS\nPERCENT-COMPLETE:40")
        val task = assertNotNull(done(half))

        assertEquals(TaskEdits.Progress(TaskStatus.NEEDS_ACTION, 0, null), task.progress)
    }

    @Test
    fun `the time stays the same when the clocks change`() {
        assertEquals(
            listOf("DUE;TZID=Europe/Berlin:20270402T180000"),
            changed("DUE;TZID=Europe/Berlin:20270326T180000\nRRULE:FREQ=WEEKLY")
        )
        // Six in the evening in Berlin, before and after.
        assertEquals(listOf("DUE:20270402T160000Z"), changed("DUE:20270326T170000Z\nRRULE:FREQ=WEEKLY"))
        assertEquals(listOf("DUE:20270402T180000"), changed("DUE:20270326T180000\nRRULE:FREQ=WEEKLY"))
    }

    @Test
    fun `the day of one in universal time is the one of the device`() {
        // In Berlin it is already Saturday the 2nd.
        assertEquals(listOf("DUE:20270108T233000Z"), changed("DUE:20270101T233000Z\nRRULE:FREQ=WEEKLY;BYDAY=SA"))
        assertEquals(listOf("DUE:20270131T233000Z"), changed("DUE:20261231T233000Z\nRRULE:FREQ=MONTHLY;BYMONTHDAY=1"))
        // And in its own zone, wherever the device is.
        device = TimeZone.of("Asia/Tokyo")
        assertEquals(
            listOf("DUE;TZID=Europe/Berlin:20270109T003000"),
            changed("DUE;TZID=Europe/Berlin:20270102T003000\nRRULE:FREQ=WEEKLY;BYDAY=SA")
        )
    }

    @Test
    fun `the start keeps its distance with its own time`() {
        assertEquals(
            listOf("DTSTART:20270226T080000Z", "DUE:20270228T170000Z"),
            changed("DTSTART:20270129T080000Z\nDUE:20270131T170000Z\nRRULE:FREQ=MONTHLY;BYMONTHDAY=-1")
        )
    }

    @Test
    fun `with only a start it is the one that moves and how long it takes stays`() {
        assertEquals(
            listOf("DTSTART;VALUE=DATE:20270116"),
            changed("DTSTART;VALUE=DATE:20270115\nDURATION:P2D\nRRULE:FREQ=DAILY")
        )
    }

    @Test
    fun `one less is left each time and the last one closes it`() {
        assertEquals(
            listOf("DUE;VALUE=DATE:20270116", "RRULE:FREQ=DAILY;count=2;INTERVAL=1"),
            changed("DUE;VALUE=DATE:20270115\nRRULE:FREQ=DAILY;count=3;INTERVAL=1")
        )
        assertTrue(isClosedBy("DUE;VALUE=DATE:20270115\nRRULE:FREQ=DAILY;COUNT=1"))
        assertEquals(
            listOf("STATUS:COMPLETED", "PERCENT-COMPLETE:100", "COMPLETED:20270115T093000Z"),
            changed("DUE;VALUE=DATE:20270115\nRRULE:FREQ=DAILY;COUNT=1")
        )
    }

    @Test
    fun `it ends where it says`() {
        assertTrue(!isClosedBy("DUE;VALUE=DATE:20270115\nRRULE:FREQ=DAILY;UNTIL=20270116"))
        assertTrue(isClosedBy("DUE;VALUE=DATE:20270115\nRRULE:FREQ=DAILY;UNTIL=20270115"))
        assertTrue(!isClosedBy("DUE;VALUE=DATE:20270115\nRRULE:FREQ=DAILY;UNTIL=20270116T000000Z"))
        assertTrue(!isClosedBy("DUE:20270115T170000Z\nRRULE:FREQ=DAILY;UNTIL=20270116T170000Z"))
        assertTrue(isClosedBy("DUE:20270115T170000Z\nRRULE:FREQ=DAILY;UNTIL=20270116T165959Z"))
        // Five in the afternoon in Berlin is four in universal time.
        assertTrue(!isClosedBy("DUE;TZID=Europe/Berlin:20270115T170000\nRRULE:FREQ=DAILY;UNTIL=20270116T160000Z"))
        assertTrue(isClosedBy("DUE;TZID=Europe/Berlin:20270115T170000\nRRULE:FREQ=DAILY;UNTIL=20270116T155959Z"))
        assertTrue(!isClosedBy("DUE;TZID=Europe/Berlin:20270115T170000\nRRULE:FREQ=DAILY;UNTIL=20270116T170000"))
        assertTrue(!isClosedBy("DUE:20270115T170000Z\nRRULE:FREQ=DAILY;UNTIL=20270116"))
    }

    @Test
    fun `a whole day ends on the day the end is for whoever set it`() {
        // Midnight of the 16th in Berlin, as the web writes it.
        assertTrue(!isClosedBy("DUE;VALUE=DATE:20270115\nRRULE:FREQ=DAILY;UNTIL=20270115T230000Z"))
        device = TimeZone.of("America/New_York")
        assertTrue(isClosedBy("DUE;VALUE=DATE:20270116\nRRULE:FREQ=DAILY;UNTIL=20270117T045959Z"))
        assertTrue(!isClosedBy("DUE;VALUE=DATE:20270115\nRRULE:FREQ=DAILY;UNTIL=20270116T050000Z"))
        // Others write the day with a zero hour, wherever they are.
        assertTrue(!isClosedBy("DUE;VALUE=DATE:20270115\nRRULE:FREQ=DAILY;UNTIL=20270116T000000Z"))
    }

    @Test
    fun `in the night the clocks change the end does not go before the start`() {
        // Half past two and a quarter past three in Berlin. The night of the 28th there is no half past two.
        val task = assertNotNull(done(file("DTSTART:20270327T013000Z\nDUE:20270327T021500Z\nRRULE:FREQ=DAILY")))

        assertEquals(task.dates.start, task.dates.due)
    }

    @Test
    fun `without a date there is nothing to count from`() {
        assertTrue(isClosedBy("SUMMARY:a\nRRULE:FREQ=DAILY"))
    }

    @Test
    fun `what is not understood is not touched`() {
        val due = "DUE;VALUE=DATE:20270115"
        val odd = listOf(
            "$due\nRRULE:FREQ=DAILY\nEXDATE;VALUE=DATE:20270116", "$due\nRRULE:FREQ=DAILY\nRDATE;VALUE=DATE:20270116",
            "$due\nRDATE:20270116", "$due\nRRULE:FREQ=DAILY\nRRULE:FREQ=WEEKLY", "$due\nRRULE:FREQ=HOURLY",
            "$due\nRRULE:FREQ=DAILY\nEXRULE:FREQ=WEEKLY"
        )
        for (lines in odd) assertNull(done(file(lines)), lines)

        val changedApart = "BEGIN:VTODO\r\nUID:1\r\nRECURRENCE-ID;VALUE=DATE:20270116\r\nEND:VTODO\r\n"
        assertNull(done(file("$due\nRRULE:FREQ=DAILY").replace("END:VCALENDAR", changedApart + "END:VCALENDAR")))
    }

    @Test
    fun `one that does not repeat is just closed`() {
        assertTrue(isClosedBy("DUE;VALUE=DATE:20270115"))
    }

    @Test
    fun `two rules are the same whatever is left of them`() {
        assertTrue(repeatsTheSame("FREQ=DAILY;COUNT=3", "count=2;freq=DAILY;"))
        assertTrue(!repeatsTheSame("FREQ=DAILY", "FREQ=DAILY;INTERVAL=2"))
        assertTrue(!repeatsTheSame(null, "FREQ=DAILY"))
        assertTrue(repeatsTheSame(null, null))
        assertTrue(repeatsTheSame("FREQ=WEEKLY;INTERVAL=1;WKST=MO;BYDAY=MO,WE", "BYDAY=WE,MO;FREQ=WEEKLY"))
        assertTrue(repeatsTheSame("FREQ=DAILY;WKST=SU", "FREQ=DAILY"))
        assertTrue(!repeatsTheSame("FREQ=WEEKLY;INTERVAL=2;WKST=SU", "FREQ=WEEKLY;INTERVAL=2"))
        assertTrue(!repeatsTheSame("FREQ=DAILY;UNTIL=20270101", "FREQ=DAILY"))
        assertTrue(!repeatsTheSame("FREQ=HOURLY", "FREQ=HOURLY;INTERVAL=2"))
    }
}
