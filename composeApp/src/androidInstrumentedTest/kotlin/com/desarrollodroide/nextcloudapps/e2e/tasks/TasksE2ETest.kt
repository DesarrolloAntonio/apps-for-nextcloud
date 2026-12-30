package com.desarrollodroide.nextcloudapps.e2e.tasks

import androidx.test.uiautomator.By
import com.desarrollodroide.nextcloudapps.e2e.deck.NetworkHelper
import com.desarrollodroide.nextcloudapps.e2e.tasks.TasksFixture.addElsewhere
import com.desarrollodroide.nextcloudapps.e2e.tasks.TasksFixture.createList
import com.desarrollodroide.nextcloudapps.e2e.tasks.TasksFixture.fileOf
import com.desarrollodroide.nextcloudapps.e2e.tasks.TasksFixture.onServer
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.tasks.NewTaskList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

/** What is done with the tasks. See [TasksScreenTest]. */
class TasksE2ETest : TasksScreenTest() {

    @Test
    fun whatIsDoneWithoutAConnectionGoesUpByItself() {
        val list = createList("QA offline")
        listOf("Buy milk", "Bake bread").forEach { addElsewhere(list, it) }
        openList("QA offline")
        findText("Buy milk")
        findText("Bake bread")
        NetworkHelper.goOffline()

        find("tasks_new_task").click()
        find("tasks_new_task_title").text = "Call home"
        find("tasks_add").click()
        findText("Call home")
        find("task_mark_${TasksFixture.task("Buy milk")!!.id}").click()
        openTask("Bake bread")
        find("task_more").click()
        find("task_delete").click()
        waitFor("the bread leaves the list") { TasksFixture.task("Bake bread") == null }
        waitFor("the three changes wait") { TasksFixture.pending() == 3 }

        NetworkHelper.goOnline()
        waitFor("the server has the three changes") {
            onServer(list) == mapOf("Call home" to false, "Buy milk" to true)
        }
        assertNothingWaits()
        assertEquals("nothing twice", 2, onServer(list).size)
    }

    @Test
    fun theTitleThatChangedOnBothSidesIsAsked() {
        val list = createList("QA clash")
        addElsewhere(list, "Paint")
        openList("QA clash")
        findText("Paint")
        // The app does not know of it until it looks at the server again.
        TasksFixture.renameElsewhere(list, "Paint", "Paint the door")
        NetworkHelper.goOffline()
        rename("Paint", "Paint the wall")
        NetworkHelper.goOnline()

        openProblems()
        findText("Paint the door")
        assertEquals("it is not overwritten without asking", setOf("Paint the door"), onServer(list).keys)
        findText("Mine").click()
        waitFor("mine goes up") { onServer(list).keys == setOf("Paint the wall") }
        assertNothingWaits()
    }

    @Test
    fun whatSomeoneDeletedWhileItChangedIsAsked() {
        val list = createList("QA deleted")
        addElsewhere(list, "Water the plants")
        openList("QA deleted")
        findText("Water the plants")
        TasksFixture.deleteElsewhere(list, "Water the plants")
        NetworkHelper.goOffline()
        rename("Water the plants", "Water the garden")
        NetworkHelper.goOnline()

        openProblems()
        assertEquals("nothing is made again without asking", emptySet<String>(), onServer(list).keys)
        findText("Create it again").click()
        waitFor("it comes back with the change") { onServer(list).keys == setOf("Water the garden") }
        assertNothingWaits()
    }

    @Test
    fun aTaskGoesToAnotherList() {
        val from = createList("QA from")
        val to = createList("QA to")
        addElsewhere(from, "Tidy up")
        TasksFixture.sync()
        TasksFixture.move("Tidy up", toList = "QA to")
        TasksFixture.sync()
        assertEquals(emptySet<String>(), onServer(from).keys)
        assertEquals(setOf("Tidy up"), onServer(to).keys)
        assertEquals(0, TasksFixture.pending())
    }

    /**
     * A page of whoever is in between does not count as something deleted, and it is told apart because it is not XML.
     * If the proxy of the server changed its answers too, what is deleted elsewhere would wait forever.
     */
    @Test
    fun aListThatDoesNotExistIsSaidByTheServerItself() {
        val missing = runBlocking { TasksFixture.api.findHome() }.trimEnd('/') + "/${TasksFixture.PREFIX}missing/"
        val refusal = assertThrows(HttpException::class.java) {
            runBlocking { TasksFixture.api.getTasks(missing, listOf(missing + "a.ics")) }
        }
        assertEquals(404, refusal.statusCode)
    }

    @Test
    fun askingForTheSameListTwiceMakesOne() = runBlocking {
        val home = TasksFixture.api.findHome()
        val list = NewTaskList("${TasksFixture.PREFIX}twice", "QA once", "#3366CC")
        TasksFixture.listsApi.createList(home, list)
        TasksFixture.listsApi.createList(home, list.copy(name = "QA twice"))
        assertEquals(listOf("QA twice"), TasksFixture.lists().filterKeys { "${list.id}/" in it }.values.toList())
    }

    /** One by one, as somebody who has just found them would do, and each one is looked for in the file of the task. */
    @Test
    fun everythingATaskHasIsChangedFromItsScreen() {
        val list = createList("QA whole")
        addElsewhere(list, "Paint")
        openList("QA whole")
        openTask("Paint")

        scrollTo("task_add_due").click()
        findText("Tomorrow").click()
        find("tasks_save_dates").click()
        lineOnServer(list, "Paint", "DUE")

        scrollTo("task_add_repeat").click()
        find("tasks_repeat_month").click()
        find("tasks_repeat_on_the").click()
        find("tasks_repeat_save").click()
        lineOnServer(list, "Paint", "RRULE:FREQ=MONTHLY;BYDAY=")

        scrollTo("task_add_reminder").click()
        find("tasks_reminder_${24 * 60 - 9 * 60}").click()
        find("tasks_reminders_save").click()
        lineOnServer(list, "Paint", "TRIGGER;RELATED=END:-PT15H")

        scrollTo("task_add_location").click()
        find("tasks_line").text = "Calle Mayor 1"
        find("tasks_line_save").click()
        lineOnServer(list, "Paint", "LOCATION:Calle Mayor 1")

        scrollTo("task_add_url").click()
        find("tasks_line").text = "example.com/paint"
        find("tasks_line_save").click()
        lineOnServer(list, "Paint", "URL:example.com/paint")

        scrollTo("task_add_status").click()
        find("task_status_in_process").click()
        lineOnServer(list, "Paint", "STATUS:IN-PROCESS")

        scrollTo("task_add_access").click()
        find("task_access_confidential").click()
        lineOnServer(list, "Paint", "CLASS:CONFIDENTIAL")
        assertNothingWaits()
    }

    /** The same things, now to leave the task without them. */
    @Test
    fun whatATaskHasIsTakenAwayFromItsScreen() {
        val list = createList("QA less")
        addElsewhere(
            list, "Paint", "DTSTART;VALUE=DATE:20270104", "DUE;VALUE=DATE:20270105", "RRULE:FREQ=WEEKLY",
            "LOCATION:Calle Mayor 1", "URL:https://example.com", "CATEGORIES:home", "PRIORITY:1", "X-OTHER-APP:keep me",
            "BEGIN:VALARM", "ACTION:DISPLAY", "DESCRIPTION:x", "TRIGGER;RELATED=END:-PT15H", "END:VALARM"
        )
        openList("QA less")
        openTask("Paint")

        edit("Repeats", alone = true)
        find("tasks_repeat_stop").click()
        goneFromServer(list, "Paint", "RRULE")
        edit("Reminders", alone = true)
        findAny(By.descStartsWith("Remove ")).click()
        find("tasks_reminders_save").click()
        goneFromServer(list, "Paint", "VALARM")
        for ((name, line) in listOf("Location" to "LOCATION", "Link" to "URL")) {
            edit(name, alone = false)
            find("tasks_line").text = ""
            find("tasks_line_save").click()
            goneFromServer(list, "Paint", line)
        }
        edit("Due", alone = true)
        findText("Remove date").click()
        find("tasks_save_dates").click()
        goneFromServer(list, "Paint", "DUE")

        assertEquals("what is of another app stays", true, "X-OTHER-APP:keep me" in fileOf(list, "Paint")!!)
        assertNothingWaits()
    }

    /** @param alone whether touching it anywhere changes it, because it does not open anything else. */
    private fun edit(name: String, alone: Boolean) {
        val selector = if (alone) By.text(name) else By.desc("Edit $name")
        (findScrolling(selector) ?: throw AssertionError("The task does not say $name")).click()
        waitFor(500)
    }

    private fun goneFromServer(list: String, title: String, line: String) =
        waitFor("the server has no $line") {
            fileOf(list, title)!!.lines().none { it.startsWith(line) || it == "BEGIN:$line" }
        }

    @Test
    fun theProgressAndTheStatusGoTogether() {
        val list = createList("QA progress")
        addElsewhere(list, "Paint")
        openList("QA progress")
        openTask("Paint")

        scrollTo("task_add_progress").click()
        // In the middle of it.
        find("tasks_progress_slider").click()
        find("tasks_progress_save").click()
        lineOnServer(list, "Paint", "PERCENT-COMPLETE:")
        lineOnServer(list, "Paint", "STATUS:IN-PROCESS")

        edit("Status", alone = true)
        find("task_status_cancelled").click()
        lineOnServer(list, "Paint", "STATUS:CANCELLED")
        find("task_done").click()
        lineOnServer(list, "Paint", "STATUS:COMPLETED")
        lineOnServer(list, "Paint", "PERCENT-COMPLETE:100")
        find("task_done").click()
        waitFor("it is to be done again") { "STATUS:COMPLETED" !in fileOf(list, "Paint")!! }
        assertNothingWaits()
    }

    @Test
    fun theTagsAreWrittenAndTheListIsFilteredByThem() {
        val list = createList("QA tags")
        addElsewhere(list, "Paint")
        addElsewhere(list, "Sand", "CATEGORIES:workshop")
        openList("QA tags")
        openTask("Paint")
        scrollTo("task_add_tags").click()
        find("tasks_new_tag").text = "home"
        find("tasks_save_tags").click()
        lineOnServer(list, "Paint", "CATEGORIES:home")
        hideKeyboardIfShown()
        device.pressBack()

        find("tasks_sort").click()
        find("tasks_filter").click()
        find("tasks_filter_home").click()
        find("tasks_filter_close").click()
        findText("Paint")
        assertNull("only the ones with the tag are seen", waitFresh(By.text("Sand"), 2_000))
        find("tasks_sort").click()
        find("tasks_filter").click()
        findText("Clear filter").click()
        find("tasks_filter_close").click()
        findText("Sand")
    }

    @Test
    fun aTaskGoesToAnotherListWithItsSubtasksFromItsMenu() {
        val from = createList("QA here")
        val to = createList("QA there")
        addElsewhere(from, "Move house")
        openList("QA here")
        chooseFor("Move house", "task_menu_subtask")
        find("tasks_new_task_title").text = "Find boxes"
        find("tasks_add").click()
        lineOnServer(from, "Find boxes", "RELATED-TO:")

        chooseFor("Move house", "task_move")
        findText("QA there").click()
        waitFor("both go to the other list") {
            onServer(from).isEmpty() && onServer(to).keys == setOf("Move house", "Find boxes")
        }
        assertNothingWaits()
    }

    @Test
    fun theDoneSubtasksAreHiddenAndTheOneThatRepeatsGoesOn() {
        val list = createList("QA again")
        addElsewhere(list, "Water the plants", "DUE;VALUE=DATE:20270105", "RRULE:FREQ=WEEKLY")
        addElsewhere(list, "Move house")
        openList("QA again")
        chooseFor("Move house", "task_menu_subtask")
        find("tasks_new_task_title").text = "Find boxes"
        find("tasks_add").click()
        lineOnServer(list, "Find boxes", "RELATED-TO:")

        find("task_mark_${TasksFixture.task("Find boxes")!!.id}").click()
        lineOnServer(list, "Find boxes", "STATUS:COMPLETED")
        chooseFor("Move house", "task_hide_closed")
        lineOnServer(list, "Move house", "X-OC-HIDECOMPLETEDSUBTASKS:1")

        find("task_mark_${TasksFixture.task("Water the plants")!!.id}").click()
        lineOnServer(list, "Water the plants", "DUE;VALUE=DATE:20270112")
        assertEquals("it is still to be done", false, onServer(list)["Water the plants"])
        assertNothingWaits()
    }

    /** All that is new in a task is done without a connection as well as the rest. */
    @Test
    fun whatIsDoneFromTheMenusWaitsForTheConnection() {
        val list = createList("QA waits")
        listOf("Paint", "Sand", "Clean").forEach { addElsewhere(list, it) }
        openList("QA waits")
        findText("Paint")
        NetworkHelper.goOffline()

        find("task_star_${TasksFixture.task("Paint")!!.id}").click()
        chooseFor("Paint", "task_pin")
        chooseFor("Sand", "task_put_inside")
        find("tasks_parent_${TasksFixture.task("Paint")!!.id}").click()
        chooseFor("Clean", "task_duplicate")
        openTask("Sand")
        scrollTo("task_add_location").click()
        find("tasks_line").text = "Garage"
        find("tasks_line_save").click()
        waitFor("everything is on the device") { TasksFixture.task("Sand")?.location == "Garage" }
        assertEquals("the two and the copy wait", 3, TasksFixture.pending())

        NetworkHelper.goOnline()
        lineOnServer(list, "Sand", "LOCATION:Garage")
        lineOnServer(list, "Sand", "RELATED-TO:")
        waitFor("the copy goes up once") { onServer(list).keys.count { it.startsWith("Clean") } == 2 }
        assertNothingWaits()
        assertEquals("nothing twice", 2, onServer(list).keys.count { it.startsWith("Clean") })
    }

    @Test
    fun aTaskIsPinnedStarredAndDuplicatedFromTheList() {
        val list = createList("QA menu")
        addElsewhere(list, "Paint")
        openList("QA menu")

        waitFor("it is on the device") { TasksFixture.task("Paint") != null }
        find("task_star_${TasksFixture.task("Paint")!!.id}").click()
        lineOnServer(list, "Paint", "PRIORITY:1")
        chooseFor("Paint", "task_pin")
        lineOnServer(list, "Paint", "X-PINNED:true")
        chooseFor("Paint", "task_duplicate")

        // Told apart by its number, because they are called the same.
        waitFor("there are two") { onServer(list).keys == setOf("Paint", "Paint (2)") }
        assertNothingWaits()
    }

    @Test
    fun aTaskGoesInsideAnotherOneAndComesOut() {
        val list = createList("QA inside")
        addElsewhere(list, "Move house")
        addElsewhere(list, "Find boxes")
        openList("QA inside")

        chooseFor("Find boxes", "task_put_inside")
        find("tasks_parent_${TasksFixture.task("Move house")!!.id}").click()
        lineOnServer(list, "Find boxes", "RELATED-TO:")

        chooseFor("Find boxes", "task_take_out")
        waitFor("it is out") { "RELATED-TO" !in fileOf(list, "Find boxes")!! }
    }

    @Test
    fun severalLinesAreSeveralTasks() {
        val list = createList("QA lines")
        openList("QA lines")

        find("tasks_new_task").click()
        find("tasks_new_task_title").text = "- Trip\n    - Tickets\n- Garden"
        find("tasks_add").click()

        waitFor("the three go up") { onServer(list).keys == setOf("Trip", "Tickets", "Garden") }
        lineOnServer(list, "Tickets", "RELATED-TO:")
    }

    @Test
    fun aListIsEditedAndDeletedAndComesBack() {
        val list = createList("QA edit")
        addElsewhere(list, "Paint")
        openList("QA edit")

        find("tasks_list_menu").click()
        find("tasks_edit_list").click()
        find("tasks_list_name").text = "QA edited"
        find("tasks_create_list").click()
        waitFor("the server has the new name") { TasksFixture.lists()[list] == "QA edited" }

        find("tasks_list_menu").click()
        find("tasks_delete_list").click()
        find("tasks_confirm").click()
        waitFor("it goes") { list !in TasksFixture.lists() && TasksFixture.list("QA edited") == null }

        find("tasks_tab_lists").click()
        scrollTo("tasks_trash").click()
        val restore = waitFresh(By.descStartsWith("Restore QA edited"), TIMEOUT)
        (restore ?: throw AssertionError("It is not in the bin")).click()
        waitFor("it comes back with its task") {
            TasksFixture.lists()[list] == "QA edited" && TasksFixture.task("Paint") != null
        }
    }

    @Test
    fun theCompletedOnesOfAListGoAtOnce() {
        val list = createList("QA closed")
        listOf("Paint", "Sand", "Clean").forEach { addElsewhere(list, it) }
        openList("QA closed")
        findText("Paint")
        for (title in listOf("Paint", "Sand")) find("task_mark_${TasksFixture.task(title)!!.id}").click()
        waitFor("they are done") { onServer(list).values.count { it } == 2 }

        find("tasks_list_menu").click()
        find("tasks_delete_closed").click()
        find("tasks_confirm").click()

        waitFor("only one is left") { onServer(list).keys == setOf("Clean") }
    }

    /** The order by hand is kept in the tasks, so any other device sees it too. */
    @Test
    fun theOrderByHandGoesUp() {
        val list = createList("QA order")
        listOf("One", "Two", "Three").forEach { addElsewhere(list, it) }
        openList("QA order")
        findText("Three")
        sortBy("due")
        sortBy("manual")
        fun shown() = listOf("One", "Two", "Three").sortedBy { title -> findText(title).visibleBounds.top }
        val before = shown()

        chooseFor(before.first(), "task_down")

        val after = listOf(before[1], before[0], before[2])
        waitFor("it goes below the next one") { shown() == after }
        waitFor("the server has their places") {
            val places = after.map { title ->
                fileOf(list, title)!!.lines().firstOrNull { it.startsWith("X-APPLE-SORT-ORDER:") }?.substringAfter(':')
            }
            // The one that nobody has touched goes by when it was created.
            places[1] != null && places[1]!!.toLong() > (places[0]?.toLong() ?: CREATED)
        }
        sortBy("smart")
    }

    companion object {
        /** When the fixture says that its tasks were created, as their place: in seconds since 2001. */
        private const val CREATED = 788_947_200L
    }
}
