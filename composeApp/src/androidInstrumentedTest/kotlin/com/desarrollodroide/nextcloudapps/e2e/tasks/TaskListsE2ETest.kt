package com.desarrollodroide.nextcloudapps.e2e.tasks

import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import com.desarrollodroide.nextcloudapps.e2e.deck.AuthHelper
import com.desarrollodroide.nextcloudapps.e2e.deck.E2ETestConfig
import com.desarrollodroide.nextcloudapps.e2e.deck.NetworkHelper
import com.desarrollodroide.nextcloudapps.e2e.tasks.TasksFixture.addElsewhere
import com.desarrollodroide.nextcloudapps.e2e.tasks.TasksFixture.by
import com.desarrollodroide.nextcloudapps.e2e.tasks.TasksFixture.createList
import com.desarrollodroide.nextcloudapps.e2e.tasks.TasksFixture.onServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/** What is done with the lists, with what is deleted, and with the ones that are of two people. */
class TaskListsE2ETest : TasksScreenTest() {

    private val other = E2ETestConfig.accountB

    @After
    fun deleteTheListsOfTheOthers() {
        for (account in listOf(other, E2ETestConfig.accountC)) {
            if (account.isConfigured) runCatching { by(account) { TasksFixture.clean() } }
        }
    }

    private fun listOfTheOther(name: String): String? =
        by(other) { TasksFixture.lists().entries.firstOrNull { it.value.startsWith(name) }?.key }

    /** Everything that can be said of who sees it, and what the other one can really do each time. */
    @Test
    fun aListIsSharedToReadAndThenToWriteAndThenNotAtAll() {
        assumeTrue(other.isConfigured)
        val list = createList("QA shared")
        addElsewhere(list, "Paint")
        openList("QA shared")
        find("tasks_list_menu").click()
        find("tasks_share_list").click()
        findText("Only you see it")

        find("tasks_share_search").text = other.username
        find("tasks_share_found_0").click()
        waitFor("the other one sees it") { listOfTheOther("QA shared") != null }
        assertNull("it does not look for them any more", waitFresh(By.text("Nobody with that name"), 2_000))
        val theirs = listOfTheOther("QA shared")!!
        assertEquals(setOf("Paint"), by(other) { onServer(theirs).keys })
        assertThrows("only to read", IllegalStateException::class.java) {
            by(other) { addElsewhere(theirs, "Sand") }
        }

        hideKeyboardIfShown()
        findAny(By.descContains("can edit")).click()
        waitFor("the other one can write") { runCatching { by(other) { addElsewhere(theirs, "Sand") } }.isSuccess }
        assertTrue("Sand" in onServer(list))

        findAny(By.descStartsWith("Stop sharing with")).click()
        waitFor("the other one does not see it") { listOfTheOther("QA shared") == null }
        findText("Only you see it")
    }

    @Test
    fun aListOfSomebodyElseIsOnlyReadAndIsLeft() {
        assumeTrue(other.isConfigured)
        val theirs = by(other) {
            createList("QA theirs").also {
                addElsewhere(it, "Paint")
                TasksFixture.shareElsewhere(it, E2ETestConfig.accountA)
            }
        }
        openPlaces()
        waitFor("it is on the device") { TasksFixture.task("Paint") != null }
        val list = TasksFixture.lists().entries.first { it.value.startsWith("QA theirs") }
        scrollTo("tasks_list_${TasksFixture.task("Paint")!!.listId}").click()
        findText("Paint")

        assertNull("nothing is added to it", waitFresh(By.res("tasks_new_task"), 2_000))
        find("tasks_list_menu").click()
        find("tasks_copy_address")
        for (tag in listOf("tasks_edit_list", "tasks_share_list", "tasks_delete_closed")) {
            assertNull("$tag is not for who only reads", waitFresh(By.res(tag), 500))
        }
        find("tasks_delete_list").click()
        findText("Its owner keeps it")
        find("tasks_confirm").click()

        waitFor("it is not seen any more") { list.key !in TasksFixture.lists() && TasksFixture.task("Paint") == null }
        assertEquals("its owner keeps it", setOf("Paint"), by(other) { onServer(theirs).keys })
    }

    @Test
    fun aDeletedTaskComesBackAndAnotherGoesForGood() {
        val list = createList("QA bin")
        listOf("QA bin back", "QA bin gone").forEach { addElsewhere(list, it) }
        openList("QA bin")
        for (title in listOf("QA bin back", "QA bin gone")) {
            chooseFor(title, "task_delete")
            waitFor("$title is in the bin") { title in TasksFixture.deletedTasks() }
        }

        device.pressBack()
        find("tasks_tab_lists")
        scrollTo("tasks_trash").click()
        findAny(By.desc("Restore QA bin back")).click()
        waitFor("it comes back") { "QA bin back" in onServer(list) && TasksFixture.task("QA bin back") != null }

        findAny(By.desc("Delete QA bin gone for good")).click()
        find("tasks_trash_confirm").click()
        waitFor("it goes for good") { "QA bin gone" !in TasksFixture.deletedTasks() }
        assertFalse("QA bin gone" in onServer(list))
    }

    /** With an account that has nothing else in its bin: what somebody else left there is not to be lost. */
    @Test
    fun theBinIsEmptied() {
        val account = E2ETestConfig.accountC
        assumeTrue(account.isConfigured)
        assumeTrue("the bin is empty", by(account) { TasksFixture.deletedTasks() }.isEmpty())
        AuthHelper.injectAuthenticatedSession(account)
        val list = by(account) {
            createList("QA empty").also { list -> listOf("Paint", "Sand").forEach { addElsewhere(list, it) } }
        }
        openList("QA empty")
        for (title in listOf("Paint", "Sand")) chooseFor(title, "task_delete")
        waitFor("both are in the bin") { by(account) { TasksFixture.deletedTasks() }.toSet() == setOf("Paint", "Sand") }

        device.pressBack()
        find("tasks_tab_lists")
        scrollTo("tasks_trash").click()
        find("tasks_trash_empty").click()
        findText("Nothing in it can be recovered afterwards")
        findAny(By.text("Delete")).click()

        waitFor("the bin is empty") { by(account) { TasksFixture.deletedTasks() }.isEmpty() }
        findText("Nothing deleted")
        assertEquals(emptySet<String>(), by(account) { onServer(list).keys })
    }

    @Test
    fun theListsArePutInOrder() {
        val names = listOf("QA first", "QA second")
        names.forEach { createList(it) }
        openPlaces()
        waitFor("both are on the device") { names.all { TasksFixture.list(it) != null } }
        val before = shownLists(names)

        scrollTo("tasks_order").click()
        findAny(By.desc("Move ${before.first()} down")).click()
        find("tasks_order_save").click()

        waitFor("the server has the new order") {
            TasksFixture.listsInOrder().filter { it in names } == before.reversed()
        }
        waitFor("and so has the screen") { shownLists(names) == before.reversed() }
    }

    private fun shownLists(names: List<String>): List<String> =
        names.sortedBy { scrollTo("tasks_list_${TasksFixture.list(it)!!.id}").visibleBounds.top }

    /** What is of the server cannot be done without it: it is said, and nothing is left half done. */
    @Test
    fun withoutAConnectionTheListsSayThatTheyCannot() {
        val list = createList("QA far")
        openList("QA far")
        NetworkHelper.goOffline()

        find("tasks_list_menu").click()
        find("tasks_edit_list").click()
        find("tasks_list_name").text = "QA nearer"
        find("tasks_create_list").click()
        waitFor("it says that it could not") { find("tasks_create_list").isEnabled }
        takeScreenshot("tasks_edit_offline")
        hideKeyboardIfShown()
        device.pressBack()
        if (device.wait(Until.gone(By.res("tasks_list_name")), 3_000) != true) device.pressBack()
        assertTrue("it is called as before", TasksFixture.list("QA far") != null)

        device.pressBack()
        find("tasks_tab_lists")
        scrollTo("tasks_trash").click()
        val again = findAny(By.text("Try again"))
        NetworkHelper.goOnline()
        assertEquals("QA far", TasksFixture.lists()[list])
        again.click()
        assertTrue("the bin opens", device.wait(Until.gone(By.text("Try again")), TIMEOUT) == true)
    }

    @Test
    fun newTasksGoToTheChosenListAndAViewIsHidden() {
        listOf("QA chosen", "QA not chosen").forEach { createList(it) }
        openPlaces()
        waitFor("both are on the device") { TasksFixture.list("QA chosen") != null }
        scrollTo("tasks_options").click()
        findText("The last one used").click()
        findText("QA chosen").click()
        waitFor(800)
        // The first of the views is the one of the important ones.
        findAny(By.text("Always")).click()
        findText("Never").click()
        device.pressBack()

        assertNull("the hidden view is not there", waitFresh(By.res("tasks_view_important"), 2_000))
        find("tasks_tab_today").click()
        find("tasks_new_task").click()
        find("tasks_new_task_title").text = "Goes to the chosen one"
        find("tasks_add").click()
        waitFor("it is in the chosen list") {
            TasksFixture.task("Goes to the chosen one")?.listId == TasksFixture.list("QA chosen")!!.id
        }
    }
}
