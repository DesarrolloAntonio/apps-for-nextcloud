package com.desarrollodroide.nextcloudapps.e2e.tasks

import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import com.desarrollodroide.nextcloudapps.e2e.deck.AuthHelper
import com.desarrollodroide.nextcloudapps.e2e.deck.BaseE2ETest
import com.desarrollodroide.nextcloudapps.e2e.deck.NetworkHelper
import com.desarrollodroide.nextcloudapps.e2e.tasks.TasksFixture.addElsewhere
import com.desarrollodroide.nextcloudapps.e2e.tasks.TasksFixture.createList
import com.desarrollodroide.nextcloudapps.e2e.tasks.TasksFixture.fileOf
import com.desarrollodroide.nextcloudapps.e2e.tasks.TasksFixture.onServer
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.tasks.NewTaskList
import kotlinx.coroutines.runBlocking
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * Tasks against a real server. Each test makes its own lists, and looks at three things: the screen, the database of
 * the device and the server, which is asked without going through the app.
 */
class TasksE2ETest : BaseE2ETest() {

    override fun setUp() {
        super.setUp()
        AuthHelper.injectAuthenticatedSession()
        TasksFixture.startTest()
        TasksFixture.forgetEverythingHere()
    }

    override fun tearDown() {
        super.tearDown()
        runCatching { TasksFixture.forgetEverythingHere() }
    }

    private fun find(tag: String): UiObject2 =
        waitFresh(By.res(tag), TIMEOUT) ?: run {
            takeScreenshot("tasks_not_found")
            throw AssertionError("There is no $tag on screen")
        }

    private fun findText(text: String): UiObject2 =
        waitFresh(By.textContains(text), TIMEOUT) ?: throw AssertionError("It does not say $text")

    private fun waitFor(what: String, condition: () -> Boolean) {
        val limit = System.currentTimeMillis() + TIMEOUT
        while (!runCatching(condition).getOrDefault(false)) {
            if (System.currentTimeMillis() > limit) throw AssertionError("It did not happen: $what")
            waitFor(500)
        }
    }

    private fun openList(name: String) {
        launchApp()
        val tile = findScrolling(By.res("home_tile_tasks")) ?: throw AssertionError("There is no tile of Tasks")
        tile.click()
        find("tasks_tab_lists").click()
        waitFor("$name is on the device") { TasksFixture.list(name) != null }
        val tag = "tasks_list_${TasksFixture.list(name)!!.id}"
        val list = findScrolling(By.res(tag)) ?: throw AssertionError("There is no $name on screen")
        list.click()
        waitFor(1_000)
    }

    private fun openTask(title: String) {
        waitFor("$title is on the device") { TasksFixture.task(title) != null }
        find("task_${TasksFixture.task(title)!!.id}").click()
        find("task_detail")
        waitFor(800)
    }

    private fun rename(title: String, newTitle: String) {
        openTask(title)
        find("task_title").click()
        find("task_title").text = newTitle
        // It has no lines: with the key for a new one it is finished.
        device.pressEnter()
        waitFor("it is called $newTitle") { TasksFixture.task(newTitle) != null }
        hideKeyboardIfShown()
        device.pressBack()
        // The first one may have been for the keyboard.
        if (device.wait(Until.gone(By.res("task_detail")), 5_000) != true) device.pressBack()
    }

    private fun openProblems() {
        // The tab with the lists does not say that there are any.
        waitFresh(By.res("tasks_tab_today"), 2_000)?.click()
        find("tasks_problems").click()
    }

    private fun assertNothingWaits() = waitFor("everything goes up") { TasksFixture.pending() == 0 }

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

    /** Holds the row of a task and touches one of the things of its menu. */
    private fun chooseFor(title: String, action: String) {
        waitFor("$title is on the device") { TasksFixture.task(title) != null }
        find("task_${TasksFixture.task(title)!!.id}").longClick()
        find(action).click()
        waitFor(600)
    }

    private fun scrollTo(tag: String): UiObject2 =
        findScrolling(By.res(tag)) ?: throw AssertionError("There is no $tag on screen")

    private fun lineOnServer(list: String, title: String, line: String) =
        waitFor("the server has $line") { fileOf(list, title)!!.lines().any { it.startsWith(line) } }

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

    /** From another one: the one there is already would only be turned around. */
    private fun sortBy(order: String) {
        find("tasks_sort").click()
        find("tasks_sort_$order").click()
        waitFor(600)
    }

    companion object {
        /** Only a test that fails waits for all of it, and a busy computer makes the emulator very slow. */
        private const val TIMEOUT = 60_000L

        /** When the fixture says that its tasks were created, as their place: in seconds since 2001. */
        private const val CREATED = 788_947_200L

        @AfterClass
        @JvmStatic
        fun deleteTheLists() = TasksFixture.clean()
    }
}
