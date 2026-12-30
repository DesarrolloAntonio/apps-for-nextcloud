package com.desarrollodroide.nextcloudapps.e2e.cospend

import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiObject2
import com.desarrollodroide.nextcloudapps.e2e.cospend.CospendFixture.addElsewhere
import com.desarrollodroide.nextcloudapps.e2e.cospend.CospendFixture.changeElsewhere
import com.desarrollodroide.nextcloudapps.e2e.cospend.CospendFixture.createProject
import com.desarrollodroide.nextcloudapps.e2e.cospend.CospendFixture.onServer
import com.desarrollodroide.nextcloudapps.e2e.deck.AuthHelper
import com.desarrollodroide.nextcloudapps.e2e.deck.BaseE2ETest
import com.desarrollodroide.nextcloudapps.e2e.deck.E2ETestConfig
import com.desarrollodroide.nextcloudapps.e2e.deck.NetworkHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assume.assumeTrue
import org.junit.Ignore
import org.junit.Test

/**
 * Cospend against a real server. Each test makes its own project, and looks at three things: the screen, the database
 * of the device and the server, which is asked without going through the app.
 */
@Ignore("Cospend cannot be opened from the home yet")
class CospendE2ETest : BaseE2ETest() {

    override fun setUp() {
        super.setUp()
        AuthHelper.injectAuthenticatedSession()
        CospendFixture.clean()
        CospendFixture.forgetEverythingHere()
    }

    override fun tearDown() {
        super.tearDown()
        runCatching { CospendFixture.clean() }
        runCatching { CospendFixture.forgetEverythingHere() }
        AuthHelper.injectAuthenticatedSession()
    }

    private fun find(tag: String): UiObject2 =
        waitFresh(By.res(tag), TIMEOUT) ?: throw AssertionError("There is no $tag on screen")

    private fun findText(text: String): UiObject2 =
        waitFresh(By.textContains(text), TIMEOUT) ?: throw AssertionError("It does not say $text")

    private fun waitUntilGone(what: BySelector) = waitFor("$what goes away") { !device.hasObject(what) }

    private fun waitFor(what: String, condition: () -> Boolean) {
        val limit = System.currentTimeMillis() + TIMEOUT
        while (!runCatching(condition).getOrDefault(false)) {
            if (System.currentTimeMillis() > limit) throw AssertionError("It did not happen: $what")
            waitFor(500)
        }
    }

    /** With only one project it opens by itself. */
    private fun openCospend() {
        launchApp()
        find("home_tile_cospend").click()
        find("co_bills")
        waitFor(1_000)
    }

    private fun openBill(projectId: String, what: String) {
        waitFor("$what is on the device") { CospendFixture.bills(projectId).any { it.what == what } }
        find("co_bill_${CospendFixture.bill(projectId, what).id}").click()
        find("co_bill")
        waitFor(800)
    }

    private fun setAmount(text: String) {
        find("co_edit_bill").click()
        find("co_amount").text = text
        find("co_save").click()
        find("co_bill")
    }

    private fun assertNothingWaits() = waitFor("everything goes up") { CospendFixture.pending() == 0 }

    @Test
    fun anExpenseIsWrittenWithTheAmountAndLittleElse() {
        val (project, members) = createProject("New", "Marta", "Jonas")
        openCospend()
        find("co_new_bill").click()
        find("co_amount").text = "30,60"
        find("co_what").text = "Dinner"
        find("co_ower_${members.getValue("Jonas")}").click()
        find("co_save").click()
        findText("Dinner")
        waitFor("it is on the server") { onServer(project).isNotEmpty() }
        val bill = onServer(project).single()
        assertEquals("Dinner" to 30.6, bill.what to bill.amount)
        assertEquals("the user pays", members.getValue("Ana"), bill.payer)
        assertEquals(setOf(members.getValue("Ana"), members.getValue("Marta")), bill.owers)
        assertNothingWaits()
        assertEquals("only one", 1, onServer(project).size)
        findText("15.30")
    }

    @Test
    fun whatIsDoneWithoutAConnectionGoesUpByItself() {
        val (project, members) = createProject("Offline", "Marta")
        val all = members.values
        addElsewhere(project, "Boat", 40.0, members.getValue("Marta"), all)
        addElsewhere(project, "Museum", 10.0, members.getValue("Marta"), all, daysAgo = 1)
        openCospend()
        findText("Museum")
        NetworkHelper.goOffline()

        find("co_new_bill").click()
        find("co_amount").text = "100"
        find("co_what").text = "Hotel"
        find("co_save").click()
        findText("Waiting to upload")
        openBill(project, "Boat")
        setAmount("50")
        device.pressBack()
        openBill(project, "Museum")
        find("co_move_to_bin").click()
        find("co_bills")
        waitFor("the museum leaves the list") { !device.hasObject(By.text("Museum")) }
        // 100 paid by Ana for two, and 50 by Marta for two.
        assertEquals(25.0, CospendFixture.project(project)!!.myBalance!!, 0.001)
        assertEquals(3, CospendFixture.pending())

        NetworkHelper.goOnline()
        waitFor("the server has the three changes") {
            onServer(project).map { it.what to it.amount }.toSet() == setOf("Hotel" to 100.0, "Boat" to 50.0) &&
                onServer(project, inBin = true).map { it.what } == listOf("Museum")
        }
        assertNothingWaits()
        assertEquals("nothing twice", 2, onServer(project).size)
        assertEquals(25.0, CospendFixture.balancesOnServer(project).getValue(members.getValue("Ana")), 0.001)
    }

    @Test
    fun theAmountThatChangedOnBothSidesIsAsked() {
        val (project, members) = createProject("Clash", "Marta")
        val dinner = addElsewhere(project, "Dinner", 30.0, members.getValue("Marta"), members.values)
        openCospend()
        openBill(project, "Dinner")
        // The app does not know of it until it looks at the server again.
        changeElsewhere(project, dinner, "amount" to 40.0, "comment" to "by the lake")
        NetworkHelper.goOffline()
        setAmount("50")
        assertEquals(50.0, CospendFixture.bill(project, "Dinner").amount, 0.001)
        NetworkHelper.goOnline()
        find("co_attention")
        assertEquals("it is money: it is not overwritten", 40.0, onServer(project).single().amount, 0.001)
        assertEquals("by the lake", CospendFixture.bill(project, "Dinner").comment)

        findText("See them").click()
        find("co_attention_clash")
        findText("50.00")
        findText("40.00")
        findText("Keep mine").click()
        findText("Delete server version").click()
        waitFor("mine goes up") { onServer(project).single().amount == 50.0 }
        assertEquals("the comment stays", "by the lake", onServer(project).single().comment)
        assertNothingWaits()
        waitUntilGone(By.res("co_attention"))
    }

    @Test
    fun whatSomeoneDeletedWhileItChangedIsAsked() {
        val (project, members) = createProject("Deleted", "Marta")
        val binned = addElsewhere(project, "Boat", 30.0, members.getValue("Marta"), members.values)
        val erased = addElsewhere(project, "Museum", 10.0, members.getValue("Marta"), members.values, daysAgo = 1)
        openCospend()
        findText("Museum")
        // The app does not know of it until it looks at the server again.
        CospendFixture.deleteElsewhere(project, binned)
        repeat(2) { CospendFixture.deleteElsewhere(project, erased) }
        NetworkHelper.goOffline()
        openBill(project, "Boat")
        setAmount("35")
        device.pressBack()
        openBill(project, "Museum")
        setAmount("15")
        device.pressBack()

        NetworkHelper.goOnline()
        find("co_attention")
        waitFor("the two are known") { CospendFixture.bills(project).none { !it.isInBin } }
        assertEquals("nothing is made again without asking", 0, onServer(project).size)
        findText("See them").click()
        findText("Put back with my change").click()
        findText("Add it again").click()
        waitFor("the two come back with the changes") {
            onServer(project).map { it.what to it.amount }.toSet() == setOf("Boat" to 35.0, "Museum" to 15.0)
        }
        assertNothingWaits()
        assertEquals(2, onServer(project).size)
    }

    @Test
    fun theBinGivesBackAndDeletesForGood() {
        val (project, members) = createProject("Bin", "Marta")
        addElsewhere(project, "Boat", 30.0, members.getValue("Ana"), members.values)
        addElsewhere(project, "Museum", 10.0, members.getValue("Ana"), members.values, daysAgo = 1)
        openCospend()
        openBill(project, "Boat")
        find("co_move_to_bin").click()
        find("co_bills")
        waitFor("the boat is in the bin of the server") { onServer(project, inBin = true).map { it.what } == listOf("Boat") }

        find("co_project_menu").click()
        find("co_open_bin").click()
        findText("Boat")
        find("co_put_back").click()
        waitFor("the boat comes back") { onServer(project).size == 2 }
        findText("The bin is empty")

        CospendFixture.deleteElsewhere(project, onServer(project).single { it.what == "Museum" }.id)
        device.pressBack()
        find("co_project_menu").click()
        find("co_open_bin").click()
        findText("Museum")
        waitFor("the bin has been read") { find("co_delete_for_good").isEnabled }
        find("co_delete_for_good").click()
        find("co_confirm_delete").click()
        waitFor("the museum is nowhere") { onServer(project, inBin = true).isEmpty() }
        assertEquals("and the boat is still there", listOf("Boat"), onServer(project).map { it.what })
        findText("The bin is empty")
    }

    @Test
    fun whoOnlyLooksCannotWrite() {
        assumeTrue("It needs a second account", E2ETestConfig.accountB.isConfigured)
        val (project, members) = createProject("Shared", "Marta")
        addElsewhere(project, "Boat", 30.0, members.getValue("Ana"), members.values)
        val share = CospendFixture.shareWithB(project, level = 1)
        AuthHelper.injectAuthenticatedSession(E2ETestConfig.accountB)
        launchApp()
        find("home_tile_cospend").click()
        // The other account may have projects of its own, and then this one does not open by itself.
        waitFor("the project is on screen") { device.hasObject(By.textContains("Shared")) }
        if (!device.hasObject(By.res("co_bills"))) findText("Shared").click()
        find("co_bills")
        waitFor(1_000)
        openBill(project, "Boat")
        assertNull(device.findObject(By.res("co_edit_bill")))
        assertNull(device.findObject(By.res("co_move_to_bin")))
        device.pressBack()
        find("co_bills")
        assertNull(device.findObject(By.res("co_new_bill")))

        // Losing the project is not losing the session.
        CospendFixture.stopSharing(project, share)
        CospendFixture.sync()
        assertNull(CospendFixture.project(project))
        waitUntilGone(By.textContains("Shared"))
        assertFalse(showsHttp401())
    }

    @Test
    fun theBalancesAreTheOnesOfTheServer() {
        val (project, members) = createProject("Balances", "Marta", "Jonas", "Caja")
        val (ana, marta, jonas, box) = listOf("Ana", "Marta", "Jonas", "Caja").map(members::getValue)
        CospendFixture.setWeight(project, marta, 2.0)
        CospendFixture.setWeight(project, box, 0.0)
        addElsewhere(project, "All", 100.0, ana, members.values)
        addElsewhere(project, "Only the box", 33.33, marta, listOf(box))
        addElsewhere(project, "Two", 10.01, jonas, listOf(ana, marta))
        addElsewhere(project, "To come", 45.0, box, members.values, daysAgo = -30)
        CospendFixture.deleteElsewhere(project, addElsewhere(project, "Binned", 500.0, ana, members.values))
        CospendFixture.sync()
        val here = CospendFixture.project(project)!!.balances
        val there = CospendFixture.balancesOnServer(project)
        assertEquals(there.keys, here.keys)
        there.forEach { (id, balance) -> assertEquals("member $id", balance, here.getValue(id), 0.001) }
        openCospend()
        find("co_tab_balances").click()
        find("co_balance_$box")
    }

    private companion object {
        /** Only a test that fails waits for all of it, and a busy computer makes the emulator very slow. */
        const val TIMEOUT = 60_000L
    }
}
