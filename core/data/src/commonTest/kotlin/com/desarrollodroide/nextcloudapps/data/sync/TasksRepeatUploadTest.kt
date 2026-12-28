package com.desarrollodroide.nextcloudapps.data.sync

import com.desarrollodroide.nextcloudapps.data.repository.tasks.taskFile
import com.desarrollodroide.nextcloudapps.model.tasks.TaskChange
import com.desarrollodroide.nextcloudapps.model.tasks.TaskDate
import com.desarrollodroide.nextcloudapps.model.tasks.TaskDates
import com.desarrollodroide.nextcloudapps.model.tasks.TaskProblem
import com.desarrollodroide.nextcloudapps.model.tasks.TaskStatus
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

/** Tasks that repeat, done here while something happens to them on the server. */
class TasksRepeatUploadTest : TasksUploadScenario() {

    private suspend fun repeating(lines: String) {
        start()
        server.put("home", "a", taskFile("a", "a", lines))
        syncAll()
    }

    private fun lines() = server.files("home").getValue("a").split("\r\n")

    @Test
    fun `done here when somebody has just made it repeat goes on instead of ending`() = runTest {
        repeating("DUE;VALUE=DATE:20270115\r\n")
        repository.setDone(task("a").id, true).getOrThrow()
        server.put("home", "a", taskFile("a", "a", "DUE;VALUE=DATE:20270115\r\nRRULE:FREQ=WEEKLY;COUNT=3\r\n"))

        push()

        assertEquals(TaskStatus.NEEDS_ACTION, task("a").status)
        assertContains(lines(), "DUE;VALUE=DATE:20270122")
        assertContains(lines(), "RRULE:FREQ=WEEKLY;COUNT=2")
        assertAllSaved()
    }

    @Test
    fun `done here when somebody has made it repeat in an odd way stays open`() = runTest {
        repeating("DUE;VALUE=DATE:20270115\r\n")
        repository.setDone(task("a").id, true).getOrThrow()
        server.put("home", "a", taskFile("a", "a", "DUE;VALUE=DATE:20270115\r\nRRULE:FREQ=HOURLY\r\n"))

        push()

        assertEquals(TaskStatus.NEEDS_ACTION, task("a").status)
        assertContains(lines(), "DUE;VALUE=DATE:20270115")
        assertAllSaved()
    }

    @Test
    fun `done on both sides counts once`() = runTest {
        repeating("DUE;VALUE=DATE:20270115\r\nRRULE:FREQ=DAILY;COUNT=9\r\n")
        repository.setDone(task("a").id, true).getOrThrow()
        server.put("home", "a", taskFile("a", "a", "DUE;VALUE=DATE:20270116\r\nRRULE:FREQ=DAILY;COUNT=8\r\n"))

        push()

        assertContains(lines(), "DUE;VALUE=DATE:20270116")
        assertContains(lines(), "RRULE:FREQ=DAILY;COUNT=8")
        assertAllSaved()
    }

    @Test
    fun `done without an answer is not done twice`() = runTest {
        repeating("DUE;VALUE=DATE:20270115\r\nRRULE:FREQ=DAILY;COUNT=9\r\n")
        repository.setDone(task("a").id, true).getOrThrow()
        loseNextAnswer("save")
        push(expectSuccess = false)

        push()

        assertContains(lines(), "RRULE:FREQ=DAILY;COUNT=8")
        assertAllSaved()
    }

    @Test
    fun `one deleted elsewhere that was only done here goes without asking although it repeats`() = runTest {
        repeating("DUE;VALUE=DATE:20270115\r\nRRULE:FREQ=DAILY\r\n")
        repository.setDone(task("a").id, true).getOrThrow()
        server.delete("home", "a")

        push()

        assertEquals(emptyList(), dao.tasks.value)
    }

    private fun due(day: Int, rule: String, more: String = "") =
        "DUE;VALUE=DATE:202701$day\r\nRRULE:$rule\r\n" +
            more.lines().filter { it.isNotEmpty() }.joinToString("") { "$it\r\n" }

    /** Done here [times] while the server went from [before] to [there]. Gives back what is left in the end. */
    private suspend fun doneWhile(before: String, there: String, times: Int = 1): List<String> {
        repeating(before)
        repeat(times) { repository.setDone(task("a").id, true).getOrThrow() }
        server.put("home", "a", taskFile("a", "a", there))
        push()
        assertAllSaved()
        return lines().filter { line -> listOf("DUE", "RRULE", "STATUS", "EXDATE").any(line::startsWith) }
            .map { it.removePrefix("DUE;VALUE=DATE:202701").removePrefix("RRULE:FREQ=") }
    }

    @Test
    fun `done here when the series was made longer does not end it`() = runTest {
        assertEquals(
            listOf("11", "DAILY;COUNT=4"),
            doneWhile(due(10, "FREQ=DAILY;COUNT=1"), due(10, "FREQ=DAILY;COUNT=5"))
        )
    }

    @Test
    fun `done here when the end of the series was taken away or put`() = runTest {
        assertEquals(listOf("11", "DAILY"), doneWhile(due(10, "FREQ=DAILY;COUNT=2"), due(10, "FREQ=DAILY")))
    }

    @Test
    fun `done here when an end was put to the series`() = runTest {
        assertEquals(
            listOf("12", "DAILY;COUNT=1"),
            doneWhile(due(10, "FREQ=DAILY"), due(10, "FREQ=DAILY;COUNT=3"), times = 2)
        )
    }

    @Test
    fun `done here when some days were left out stays where the server says`() = runTest {
        val there = due(10, "FREQ=DAILY", "EXDATE;VALUE=DATE:20270111")

        assertEquals(listOf("10", "DAILY", "EXDATE;VALUE=DATE:20270111"), doneWhile(due(10, "FREQ=DAILY"), there))
    }

    @Test
    fun `done here when another rule was added does not remove it`() = runTest {
        val there = due(10, "FREQ=DAILY", "RRULE:FREQ=WEEKLY")

        assertEquals(listOf("10", "DAILY", "WEEKLY"), doneWhile(due(10, "FREQ=DAILY"), there))
    }

    @Test
    fun `a series ended elsewhere stays ended`() = runTest {
        val there = due(11, "FREQ=DAILY;COUNT=1", "STATUS:COMPLETED\nCOMPLETED:20270101T000000Z")

        assertEquals(listOf("11", "DAILY;COUNT=1", "STATUS:COMPLETED"), doneWhile(due(10, "FREQ=DAILY;COUNT=2"), there))
    }

    @Test
    fun `done here when the rule was written in another way`() = runTest {
        val before = due(15, "FREQ=WEEKLY;INTERVAL=1;BYDAY=FR")

        assertEquals(listOf("22", "WEEKLY;BYDAY=FR"), doneWhile(before, due(15, "FREQ=WEEKLY;BYDAY=FR")))
    }

    @Test
    fun `done here when it repeats in another way from the same day`() = runTest {
        assertEquals(listOf("17", "WEEKLY"), doneWhile(due(10, "FREQ=DAILY"), due(10, "FREQ=WEEKLY")))
    }

    @Test
    fun `done here when it was made to repeat and done there too counts once`() = runTest {
        assertEquals(
            listOf("22", "WEEKLY;COUNT=4"), doneWhile("DUE;VALUE=DATE:20270115\r\n", due(22, "FREQ=WEEKLY;COUNT=4"))
        )
    }

    @Test
    fun `done here more times than there`() = runTest {
        assertEquals(
            listOf("13", "DAILY;COUNT=6"),
            doneWhile(due(10, "FREQ=DAILY;COUNT=9"), due(12, "FREQ=DAILY;COUNT=7"), times = 3)
        )
    }

    @Test
    fun `done here when it was put off there is done on its new day`() = runTest {
        assertEquals(
            listOf("19", "WEEKLY;COUNT=4"),
            doneWhile(due(10, "FREQ=WEEKLY;COUNT=5"), due(12, "FREQ=WEEKLY;COUNT=5"))
        )
    }

    @Test
    fun `put off here and done there does not give another time`() = runTest {
        repeating(due(10, "FREQ=DAILY;COUNT=3"))
        val day = LocalDate(2027, 1, 15).toEpochDays()
        change("a", TaskChange.Dates(TaskDates(due = TaskDate(day))))
        server.put("home", "a", taskFile("a", "a", due(11, "FREQ=DAILY;COUNT=2")))

        push()

        assertContains(lines(), "DUE;VALUE=DATE:20270115")
        assertContains(lines(), "RRULE:FREQ=DAILY;COUNT=2")
        assertAllSaved()
    }

    @Test
    fun `put off here to the day it was ended there while it comes stays ended`() = runTest {
        repeating(due(10, "FREQ=WEEKLY;COUNT=3"))
        val ended = due(12, "FREQ=WEEKLY;COUNT=1", "STATUS:COMPLETED\nCOMPLETED:20270101T000000Z")
        server.put("home", "a", taskFile("a", "a", ended))
        val chosen = TaskDates(due = TaskDate(LocalDate(2027, 1, 12).toEpochDays()))
        server.before = {
            if (it.startsWith("tasks")) { server.before = {}; change("a", TaskChange.Dates(chosen)) }
        }

        syncAll()

        assertContains(lines(), "STATUS:COMPLETED")
        assertContains(lines(), "RRULE:FREQ=WEEKLY;COUNT=1")
        assertAllSaved()
    }

    @Test
    fun `a day chosen for one that repeats is asked about if it was deleted elsewhere`() = runTest {
        repeating(due(10, "FREQ=DAILY"))
        change("a", TaskChange.Dates(TaskDates(due = TaskDate(LocalDate(2027, 3, 1).toEpochDays()))))
        server.delete("home", "a")

        push()

        assertEquals(TaskProblem.Kind.DELETED_ELSEWHERE, problems().single().kind)
    }

    @Test
    fun `taking back does not undo what others did after`() = runTest {
        repeating(due(10, "FREQ=DAILY;COUNT=9"))
        val undo = repository.setDone(task("a").id, true).getOrThrow()
        server.put("home", "a", taskFile("a", "a", due(13, "FREQ=DAILY;COUNT=6")))
        push()

        repository.undo(undo).getOrThrow()
        push()

        assertContains(lines(), "DUE;VALUE=DATE:20270113")
        assertContains(lines(), "RRULE:FREQ=DAILY;COUNT=6")
    }

    @Test
    fun `taking back here when the series was ended there stays ended`() = runTest {
        repeating(due(10, "FREQ=DAILY;COUNT=2"))
        val undo = repository.setDone(task("a").id, true).getOrThrow()
        push()
        repository.undo(undo).getOrThrow()
        val ended = due(11, "FREQ=DAILY;COUNT=1", "STATUS:COMPLETED\nCOMPLETED:20270101T000000Z")
        server.put("home", "a", taskFile("a", "a", ended))

        push()

        assertContains(lines(), "DUE;VALUE=DATE:20270111")
        assertContains(lines(), "RRULE:FREQ=DAILY;COUNT=1")
        assertContains(lines(), "STATUS:COMPLETED")
        assertAllSaved()
    }

    @Test
    fun `taking back does not undo a day chosen after`() = runTest {
        repeating(due(10, "FREQ=DAILY;COUNT=9"))
        val undo = repository.setDone(task("a").id, true).getOrThrow()
        change("a", TaskChange.Dates(TaskDates(due = TaskDate(LocalDate(2027, 1, 20).toEpochDays()))))

        repository.undo(undo).getOrThrow()
        push()

        assertContains(lines(), "DUE;VALUE=DATE:20270120")
    }
}
