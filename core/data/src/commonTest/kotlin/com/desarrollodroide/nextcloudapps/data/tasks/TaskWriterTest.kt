package com.desarrollodroide.nextcloudapps.data.tasks

import com.desarrollodroide.nextcloudapps.model.tasks.TaskAccess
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
        val edits = TaskEdits.new(uid = "abc", title = "Milk").copy(tags = listOf("home"), parentUid = "p")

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

    /** Each part on its own: what is forgotten in one of the places it goes through is lost without a word. */
    private val changes: Map<String, (TaskEdits) -> TaskEdits> = mapOf(
        "title" to { it.copy(title = "other") },
        "notes" to { it.copy(notes = "other") },
        "due" to { it.copy(dates = it.dates.copy(due = IcsDate(LocalDate(2027, 2, 1)))) },
        "priority" to { it.copy(priority = 3) },
        "status" to { it.copy(progress = TaskEdits.Progress(TaskStatus.CANCELLED, 40, null)) },
        "tags" to { it.copy(tags = it.tags + "new") },
        "parent" to { it.copy(parentUid = "other") },
        "repeat" to { it.copy(repeat = "FREQ=MONTHLY") },
        "reminders" to { it.copy(reminders = it.reminders + "TRIGGER;RELATED=END:-PT10M") },
        "location" to { it.copy(location = "Calle Mayor, 1; bajo") },
        "url" to { it.copy(url = "https://example.com/a?b=1,2;c") },
        "access" to { it.copy(access = TaskAccess.CONFIDENTIAL) },
        "pinned" to { it.copy(pinned = true) },
        "subtasks" to { it.copy(hidesSubtasks = true) },
        "closed subtasks" to { it.copy(hidesClosedSubtasks = true) },
        "order" to { it.copy(order = 12) }
    )

    private val whole = file(
        "SUMMARY:a\nDUE;VALUE=DATE:20270101\nRRULE:FREQ=WEEKLY\nCATEGORIES:one\n" +
            "BEGIN:VALARM\nACTION:EMAIL\nTRIGGER:-PT5M\nX-MINE:1\nEND:VALARM"
    )

    @Test
    fun `each thing goes to the file and back alone`() {
        for ((name, change) in changes) {
            val edits = change(read(whole).edits)
            val written = read(writeTaskFile(whole, edits, now)).edits

            assertTrue(edits.saysTheSameAs(written), name)
            assertTrue(!edits.saysTheSameAs(read(whole).edits), "$name is not told apart")
        }
    }

    @Test
    fun `each thing changed here stays when the server changes any other`() {
        for ((name, change) in changes) for ((other, theirs) in changes) {
            // A day chosen here is of no use when it repeats in another way there.
            if (name == other || name == "due" && other == "repeat") continue
            val before = read(whole).edits
            val (mine, there) = change(before) to theirs(before)
            val moment = Moment(now, TimeZone.UTC)
            val ics = writeTaskFile(whole, there, now)
            val merged = mergeTask(before, mine, there, mergeCourse(before, mine, there, whole, ics, moment)).edits

            assertTrue(merged.saysTheSameAs(theirs(mine)), "$name here and $other there")
        }
    }

    @Test
    fun `what is taken away leaves no line behind`() {
        val lines = "LOCATION:x\nURL:y\nCLASS:PRIVATE\nX-PINNED:true\nX-OC-HIDESUBTASKS:1\n" +
            "X-OC-HIDECOMPLETEDSUBTASKS:1\nX-APPLE-SORT-ORDER:4"
        val ics = file("SUMMARY:a\n$lines\nRRULE:FREQ=DAILY\nEXDATE:20270101\nDUE;VALUE=DATE:20270101")
        val none = TaskEdits.new(uid = read(ics).uid, title = "a").copy(dates = read(ics).edits.dates)

        val written = writeTaskFile(ics, none, now)

        for (line in lines.split('\n') + "RRULE" + "EXDATE") assertTrue(line.substringBefore(':') !in written, line)
        assertTrue(none.saysTheSameAs(read(written).edits))
    }

    @Test
    fun `the reminders that stay keep what else they say`() {
        val edits = read(whole).edits

        val more = writeTaskFile(whole, edits.copy(reminders = edits.reminders + "TRIGGER:-PT1H"), now)
        assertTrue("ACTION:EMAIL\r\nTRIGGER:-PT5M\r\nX-MINE:1" in more, more)
        assertEquals(2, more.split("BEGIN:VALARM").size - 1)

        val less = writeTaskFile(more, read(more).edits.copy(reminders = listOf("TRIGGER:-PT1H")), now)
        assertTrue("X-MINE" !in less)
        assertEquals(listOf("TRIGGER:-PT1H"), read(less).reminders)
        assertEquals("a", read(less).title)
    }
}
