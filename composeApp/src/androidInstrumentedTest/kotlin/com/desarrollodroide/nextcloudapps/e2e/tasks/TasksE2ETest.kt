package com.desarrollodroide.nextcloudapps.e2e.tasks

import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import com.desarrollodroide.nextcloudapps.e2e.deck.AuthHelper
import com.desarrollodroide.nextcloudapps.e2e.deck.BaseE2ETest
import com.desarrollodroide.nextcloudapps.e2e.deck.NetworkHelper
import com.desarrollodroide.nextcloudapps.e2e.tasks.TasksFixture.addElsewhere
import com.desarrollodroide.nextcloudapps.e2e.tasks.TasksFixture.createList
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
        TasksFixture.api.createList(home, list)
        TasksFixture.api.createList(home, list.copy(name = "QA twice"))
        assertEquals(listOf("QA twice"), TasksFixture.lists().filterKeys { "${list.id}/" in it }.values.toList())
    }

    companion object {
        /** Only a test that fails waits for all of it, and a busy computer makes the emulator very slow. */
        private const val TIMEOUT = 60_000L

        @AfterClass
        @JvmStatic
        fun deleteTheLists() = TasksFixture.clean()
    }
}
