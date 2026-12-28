package com.desarrollodroide.nextcloudapps.data.tasks

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class IcsDocumentTest {

    private fun ics(todo: String, before: String = "", after: String = "") =
        ("BEGIN:VCALENDAR\nVERSION:2.0\n${before}BEGIN:VTODO\nUID:1\n$todo\nEND:VTODO\n${after}END:VCALENDAR\n")
            .replace("\n", "\r\n")

    private fun todo(lines: String) = assertNotNull(IcsDocument.parse(ics(lines)).todo)

    @Test
    fun `a document that is not changed comes out the same`() {
        val documents = listOf(
            ics("SUMMARY:A long title that some\n  app has folded\nX-ODD;A=\"b:c\":d"),
            ics("SUMMARY:a").replace("\r\n", "\n"),
            ics("SUMMARY:a").trimEnd(),
            ics("BEGIN:VALARM\nTRIGGER:-PT15M\nEND:VALARM", before = "BEGIN:VTIMEZONE\nTZID:X\nEND:VTIMEZONE\n")
        )

        for (document in documents) assertEquals(document, IcsDocument.parse(document).toString())
    }

    @Test
    fun `a folded line is one line`() {
        assertEquals("One two three", todo("SUMMARY:One t\n wo\n\t three").text("SUMMARY"))
    }

    @Test
    fun `what is escaped is read as it was written`() {
        assertEquals("a, b; c\\n\nd", todo("DESCRIPTION:a\\, b\\; c\\\\n\\nd").text("DESCRIPTION"))
    }

    @Test
    fun `a parameter in quotes may hold the signs that end it`() {
        val line = assertNotNull(todo("X-A;P=\"a:b;c,d\";Q=e:value:with colons").line("X-A"))

        assertEquals("a:b;c,d", line.parameter("P"))
        assertEquals("e", line.parameter("Q"))
        assertEquals("value:with colons", line.value)
    }

    @Test
    fun `names do not mind the case`() {
        assertEquals("a", todo("summary:a").text("SUMMARY"))
        assertEquals("DATE", todo("due;value=DATE:20261224").line("DUE")?.parameter("VALUE"))
    }

    @Test
    fun `the lines of a reminder are not the ones of the task`() {
        val todo = todo("SUMMARY:Task\nBEGIN:VALARM\nDESCRIPTION:Reminder\nTRIGGER:-PT15M\nEND:VALARM")

        assertNull(todo.text("DESCRIPTION"))
        assertEquals("-PT15M", todo.inside("VALARM").single().line("TRIGGER")?.value)
    }

    @Test
    fun `the exceptions of a task that repeats are not the task`() {
        val changedOnce = "BEGIN:VTODO\nUID:1\nRECURRENCE-ID:20261224\nSUMMARY:Only that day\nEND:VTODO\n"

        assertEquals("Always", IcsDocument.parse(ics("SUMMARY:Always", before = changedOnce)).todo?.text("SUMMARY"))
        assertEquals("Always", IcsDocument.parse(ics("SUMMARY:Always", after = changedOnce)).todo?.text("SUMMARY"))
    }

    @Test
    fun `an event is not a task`() {
        assertNull(IcsDocument.parse("BEGIN:VCALENDAR\nBEGIN:VEVENT\nUID:1\nEND:VEVENT\nEND:VCALENDAR").todo)
    }

    @Test
    fun `what cannot be read is an error`() {
        val open = "BEGIN:VCALENDAR\nBEGIN:VTODO"
        for (broken in listOf("", "hello", "$open\nEND:VCALENDAR", open))
            assertFailsWith<IcsFormatException>(broken) { IcsDocument.parse(broken) }
    }

    @Test
    fun `a line without a value is let through`() {
        // Some apps leave one, and the rest of the task is fine.
        assertEquals("a", todo("X-NOTHING\nSUMMARY:a").text("SUMMARY"))
    }
}
