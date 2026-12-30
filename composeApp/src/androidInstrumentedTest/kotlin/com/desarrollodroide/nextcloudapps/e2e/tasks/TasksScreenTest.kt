package com.desarrollodroide.nextcloudapps.e2e.tasks

import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import com.desarrollodroide.nextcloudapps.e2e.deck.AuthHelper
import com.desarrollodroide.nextcloudapps.e2e.deck.BaseE2ETest
import com.desarrollodroide.nextcloudapps.e2e.tasks.TasksFixture.fileOf
import org.junit.AfterClass

/**
 * Tasks against a real server. Each test makes its own lists, and looks at three things: the screen, the database of
 * the device and the server, which is asked without going through the app.
 */
abstract class TasksScreenTest : BaseE2ETest() {

    override fun setUp() {
        super.setUp()
        AuthHelper.injectAuthenticatedSession()
        TasksFixture.startTest()
        TasksFixture.forgetEverythingHere()
    }

    override fun tearDown() {
        super.tearDown()
        runCatching { TasksFixture.forgetEverythingHere() }
        TasksFixture.forgetPreferences()
    }

    protected fun find(tag: String): UiObject2 =
        waitFresh(By.res(tag), TIMEOUT) ?: run {
            takeScreenshot("tasks_not_found")
            throw AssertionError("There is no $tag on screen")
        }

    protected fun findText(text: String): UiObject2 = findAny(By.textContains(text))

    protected fun findAny(what: BySelector): UiObject2 = waitFresh(what, TIMEOUT) ?: run {
        takeScreenshot("tasks_not_said")
        throw AssertionError("There is no $what on screen")
    }

    protected fun waitFor(what: String, condition: () -> Boolean) {
        val limit = System.currentTimeMillis() + TIMEOUT
        while (!runCatching(condition).getOrDefault(false)) {
            if (System.currentTimeMillis() > limit) throw AssertionError("It did not happen: $what")
            waitFor(500)
        }
    }

    /** The screen with all the lists. */
    protected fun openPlaces() {
        launchApp()
        val tile = findScrolling(By.res("home_tile_tasks")) ?: throw AssertionError("There is no tile of Tasks")
        tile.click()
        find("tasks_tab_lists").click()
    }

    protected fun openList(name: String) {
        openPlaces()
        waitFor("$name is on the device") { TasksFixture.list(name) != null }
        val tag = "tasks_list_${TasksFixture.list(name)!!.id}"
        val list = findScrolling(By.res(tag)) ?: throw AssertionError("There is no $name on screen")
        list.click()
        waitFor(1_000)
    }

    protected fun openTask(title: String) {
        waitFor("$title is on the device") { TasksFixture.task(title) != null }
        find("task_${TasksFixture.task(title)!!.id}").click()
        find("task_detail")
        waitFor(800)
    }

    protected fun rename(title: String, newTitle: String) {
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

    protected fun openProblems() {
        // The tab with the lists does not say that there are any.
        waitFresh(By.res("tasks_tab_today"), 2_000)?.click()
        find("tasks_problems").click()
    }

    protected fun assertNothingWaits() = waitFor("everything goes up") { TasksFixture.pending() == 0 }

    /** Holds the row of a task and touches one of the things of its menu. */
    protected fun chooseFor(title: String, action: String) {
        waitFor("$title is on the device") { TasksFixture.task(title) != null }
        still("task_${TasksFixture.task(title)!!.id}").longClick()
        find(action).click()
        waitFor(600)
    }

    /** Once it does not move: with the rows changing places, the one that is touched may be another. */
    private fun still(tag: String): UiObject2 {
        var before = find(tag).visibleBounds
        while (true) {
            waitFor(400)
            val now = find(tag)
            if (now.visibleBounds == before) return now
            before = now.visibleBounds
        }
    }

    protected fun scrollTo(tag: String): UiObject2 =
        findScrolling(By.res(tag)) ?: throw AssertionError("There is no $tag on screen")

    protected fun lineOnServer(list: String, title: String, line: String) =
        waitFor("the server has $line") { fileOf(list, title)!!.lines().any { it.startsWith(line) } }

    /** From another one: the one there is already would only be turned around. */
    protected fun sortBy(order: String) {
        find("tasks_sort").click()
        find("tasks_sort_$order").click()
        waitFor(600)
    }

    companion object {
        /** Only a test that fails waits for all of it, and a busy computer makes the emulator very slow. */
        const val TIMEOUT = 60_000L

        @AfterClass
        @JvmStatic
        fun deleteTheLists() = TasksFixture.clean()
    }
}
