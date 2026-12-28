package com.desarrollodroide.nextcloudapps.data.tasks

import com.desarrollodroide.nextcloudapps.model.tasks.TaskDate
import com.desarrollodroide.nextcloudapps.model.tasks.TaskStatus
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class TaskWriterTest {

    private val now = IcsDate(LocalDate(2026, 12, 24), LocalTime(9, 30, 5), IcsDate.UTC)

    private fun file(lines: String, inside: String = "") = (
        "BEGIN:VCALENDAR\nVERSION:2.0\nBEGIN:VTIMEZONE\nTZID:Europe/Berlin\nEND:VTIMEZONE\n" +
            "BEGIN:VTODO\nUID:1\n$lines\n${inside}END:VTODO\nEND:VCALENDAR\n"
        ).replace("\n", "\r\n")

    private fun read(ics: String) = assertIs<TaskFile.Readable>(readTaskFile(ics)).fields

    /** Writes [change] and gives back the lines of the task that are not the ones there were, without its dates. */
    private fun changed(ics: String, change: (TaskEdits) -> TaskEdits): List<String> {
        val written = writeTaskFile(ics, change(read(ics).edits), now)
        assertEquals(change(read(ics).edits), read(written).edits, "It does not say what was asked for")
        assertEquals(now, read(written).modifiedAt)
        val before = ics.split("\r\n").toMutableList()
        val after = written.split("\r\n").toMutableList()
        val added = after.filterNot { before.remove(it) }.map { "+$it" }
        return (before.map { "-$it" } + added).filterNot { "LAST-MODIFIED" in it || "DTSTAMP" in it }
    }

    @Test
    fun `only the line of what is changed is another one`() {
        val reminder = "BEGIN:VALARM\nACTION:DISPLAY\nDESCRIPTION:Reminder\nTRIGGER:-PT15M\nEND:VALARM\n"
        val odd = "X-ODD;P=\"a:b\":c\\,d"
        val ics = file("SUMMARY;LANGUAGE=en:Milk\n$odd\nRRULE:FREQ=WEEKLY\nDUE:20261224T170000Z", reminder)

        assertEquals(
            listOf("-SUMMARY;LANGUAGE=en:Milk", "+SUMMARY;LANGUAGE=en:Bread\\, butter\\; and \\\\ jam"),
            changed(ics) { it.copy(title = "Bread, butter; and \\ jam") }
        )
    }

    @Test
    fun `what the task did not have goes before what it has inside`() {
        val ics = file("SUMMARY:a", "BEGIN:VALARM\nDESCRIPTION:Reminder\nEND:VALARM\n")

        val written = writeTaskFile(ics, read(ics).edits.copy(notes = "One\nTwo", priority = 1), now)

        assertTrue(written.indexOf("DESCRIPTION:One\\nTwo") in 0 until written.indexOf("BEGIN:VALARM"))
        assertTrue("DESCRIPTION:Reminder" in written)
        assertEquals("One\nTwo", read(written).notes)
    }

    @Test
    fun `the notes in another format go when the notes change`() {
        val ics = file("DESCRIPTION;ALTREP=\"cid:1\":old\nX-ALT-DESC;FMTTYPE=text/html:<b>old</b>")

        assertEquals(
            listOf("-DESCRIPTION;ALTREP=\"cid:1\":old", "-X-ALT-DESC;FMTTYPE=text/html:<b>old</b>", "+DESCRIPTION:new"),
            changed(ics) { it.copy(notes = "new") }
        )
        assertEquals(2, changed(ics) { it.copy(notes = "") }.count { it.startsWith("-") })
    }

    @Test
    fun `what is emptied is removed`() {
        val ics = file("DTSTART;VALUE=DATE:20261220\nDUE;VALUE=DATE:20261224\nPRIORITY:3\nCATEGORIES:a\nRELATED-TO:9")

        val lines = changed(ics) {
            it.copy(dates = TaskEdits.Dates(null, null), priority = 0, tags = emptyList(), parentUid = null)
        }

        assertEquals(5, lines.size)
        assertTrue(lines.all { it.startsWith("-") })
    }

    @Test
    fun `completing and opening again`() {
        val ics = file("STATUS:IN-PROCESS\nPERCENT-COMPLETE:40")
        val done = TaskEdits.Progress(TaskStatus.COMPLETED, 100, now)

        assertEquals(
            listOf(
                "-STATUS:IN-PROCESS", "-PERCENT-COMPLETE:40",
                "+STATUS:COMPLETED", "+PERCENT-COMPLETE:100", "+COMPLETED:20261224T093005Z"
            ),
            changed(ics) { it.copy(progress = done) }
        )
        assertEquals(
            listOf("-STATUS:COMPLETED", "-PERCENT-COMPLETE:100", "-COMPLETED:20261224T093005Z", "+STATUS:NEEDS-ACTION"),
            changed(file("STATUS:COMPLETED\nPERCENT-COMPLETE:100\nCOMPLETED:20261224T093005Z")) {
                it.copy(progress = TaskEdits.Progress(TaskStatus.NEEDS_ACTION, 0, null))
            }
        )
    }

    @Test
    fun `a date keeps the zone it was told in`() {
        val berlin = TimeZone.of("Europe/Berlin")
        val canary = TimeZone.of("Atlantic/Canary")
        val ics = file("DUE;TZID=Europe/Berlin;X-A=b:20261224T180000")
        val six = TaskDate(LocalDate(2026, 12, 25).toEpochDays(), 18 * 60)
        val sixInTheCanaries = IcsDate.chosen(six, canary, read(ics).due)

        assertEquals(
            listOf("-DUE;TZID=Europe/Berlin;X-A=b:20261224T180000", "+DUE;TZID=Europe/Berlin;X-A=b:20261225T190000"),
            changed(ics) { it.copy(dates = TaskEdits.Dates(null, sixInTheCanaries)) }
        )
        assertEquals(19 * 60, sixInTheCanaries.inZone(berlin).minuteOfDay)
    }

    @Test
    fun `a new time is told in universal time and one without a zone goes on without it`() {
        val berlin = TimeZone.of("Europe/Berlin")
        val evening = TaskDate(LocalDate(2026, 7, 1).toEpochDays(), 30)
        val anyDay = IcsDate(LocalDate(2026, 1, 1))
        val floating = IcsDate(LocalDate(2026, 1, 1), LocalTime(8, 0))

        assertEquals("20260630T223000Z", IcsDate.chosen(evening, berlin, null).toIcs())
        assertEquals("20260630T223000Z", IcsDate.chosen(evening, berlin, anyDay).toIcs())
        assertEquals("20260701T003000", IcsDate.chosen(evening, berlin, floating).toIcs())
        val day = TaskDate(evening.epochDay)
        assertEquals(day, IcsDate.chosen(day, berlin, null).inZone(berlin))
    }

    @Test
    fun `a zone nobody knows stays with the time of the device`() {
        val berlin = TimeZone.of("Europe/Berlin")
        val odd = IcsDate(LocalDate(2026, 1, 1), LocalTime(8, 0), "Office time")
        val nine = IcsDate.chosen(TaskDate(20_000, 9 * 60), berlin, odd)

        assertEquals(TaskDate(20_000, 9 * 60), nine.inZone(berlin))
        assertEquals("Office time", nine.zone)
    }

    @Test
    fun `from a day to an hour and back`() {
        val day = file("DUE;VALUE=DATE:20261224")
        val five = IcsDate(LocalDate(2026, 12, 24), LocalTime(17, 0), IcsDate.UTC)

        assertEquals(
            listOf("-DUE;VALUE=DATE:20261224", "+DUE:20261224T170000Z"),
            changed(day) { it.copy(dates = TaskEdits.Dates(null, five)) }
        )
        assertEquals(
            listOf("-DUE:20261224T170000Z", "+DUE;VALUE=DATE:20261224"),
            changed(file("DUE:20261224T170000Z")) {
                it.copy(dates = TaskEdits.Dates(null, IcsDate(LocalDate(2026, 12, 24))))
            }
        )
    }

    @Test
    fun `how long it takes does not go with a due date`() {
        val ics = file("DTSTART;VALUE=DATE:20261220\nDURATION:P2D")
        val day = IcsDate(LocalDate(2026, 12, 24))

        assertEquals(
            listOf("-DURATION:P2D", "+DUE;VALUE=DATE:20261224"),
            changed(ics) { it.copy(dates = it.dates.copy(due = day)) }
        )
        assertEquals(2, changed(ics) { it.copy(dates = TaskEdits.Dates(null, null)) }.size)
        assertEquals(2, changed(ics) { it.copy(dates = TaskEdits.Dates(day, null)) }.size)
    }

    @Test
    fun `only the line of the tag that changes is touched`() {
        val ics = file("CATEGORIES;LANGUAGE=en:home,big\\, red\nCATEGORIES:work\nCATEGORIES:later")

        assertEquals(
            listOf("-CATEGORIES:work"),
            changed(ics) { it.copy(tags = it.tags - "work") }
        )
        assertEquals(
            listOf("-CATEGORIES;LANGUAGE=en:home,big\\, red", "+CATEGORIES;LANGUAGE=en:big\\, red"),
            changed(ics) { it.copy(tags = it.tags - "home") }
        )
        assertEquals(
            listOf("-CATEGORIES:later", "+CATEGORIES:later,a\\,b"),
            changed(ics) { it.copy(tags = it.tags + "a,b") }
        )
        assertEquals(listOf("+CATEGORIES:x"), changed(file("SUMMARY:a")) { it.copy(tags = listOf("x")) })
    }

    @Test
    fun `other relations of the task are left alone`() {
        val ics = file("RELATED-TO;RELTYPE=CHILD:7\nRELATED-TO;RELTYPE=PARENT:8")

        assertEquals(
            listOf("-RELATED-TO;RELTYPE=PARENT:8", "+RELATED-TO:9"), changed(ics) { it.copy(parentUid = "9") }
        )
    }

    @Test
    fun `the days changed apart are not touched`() {
        val apart = "BEGIN:VTODO\r\nUID:1\r\nRECURRENCE-ID:20261224\r\nSUMMARY:Only that day\r\nEND:VTODO\r\n"
        val ics = file("SUMMARY:Always\nRRULE:FREQ=DAILY").replace("BEGIN:VTODO", apart + "BEGIN:VTODO")

        assertEquals(listOf("-SUMMARY:Always", "+SUMMARY:Ever"), changed(ics) { it.copy(title = "Ever") })
    }

    @Test
    fun `long lines are cut without parting a character`() {
        for (letter in listOf("a", "ñ", "€", "😀", "a😀")) {
            val title = letter.repeat(200)
            val written = writeTaskFile(file("SUMMARY:x"), read(file("SUMMARY:x")).edits.copy(title = title), now)

            assertEquals(title, read(written).title)
            for (line in written.split("\r\n")) {
                assertTrue(line.encodeToByteArray().size <= 75, "$letter: ${line.encodeToByteArray().size}")
                assertEquals(line, line.encodeToByteArray().decodeToString(), "A character was parted")
            }
        }
    }

    @Test
    fun `the ends of line are the ones of the file`() {
        val ics = file("SUMMARY:a").replace("\r\n", "\n")

        assertTrue('\r' !in writeTaskFile(ics, read(ics).edits.copy(title = "b", notes = "c".repeat(100)), now))
    }

    @Test
    fun `what the server would refuse is not written`() {
        val ics = file("SUMMARY:a")

        val written = writeTaskFile(ics, read(ics).edits.copy(notes = "a\u0000b\u001Bc\td\r\ne"), now)

        assertEquals("abc\td\ne", read(written).notes)
    }

    @Test
    fun `a new task`() {
        val edits = TaskEdits(
            uid = "abc", title = "Milk", notes = "", dates = TaskEdits.Dates(null, null), priority = 0,
            progress = TaskEdits.Progress(TaskStatus.NEEDS_ACTION, 0, null), tags = listOf("home"), parentUid = "p"
        )

        val task = read(writeTaskFile(null, edits, now))

        assertEquals(edits, task.edits)
        assertEquals(now, task.createdAt)
        assertEquals(now, task.modifiedAt)
    }

    @Test
    fun `the same file cut in another way says the same`() {
        val one = IcsDocument.parse(file("SUMMARY:Milk and bread"))
        val other = IcsDocument.parse(file("SUMMARY:Milk a\n nd bread").replace("\r\n", "\n"))

        assertTrue(one.saysTheSameAs(other))
        assertTrue(!one.saysTheSameAs(IcsDocument.parse(file("SUMMARY:Milk and  bread"))))
    }
}
