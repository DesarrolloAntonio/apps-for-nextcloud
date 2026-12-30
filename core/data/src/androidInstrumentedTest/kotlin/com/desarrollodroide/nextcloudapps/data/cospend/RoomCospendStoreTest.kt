package com.desarrollodroide.nextcloudapps.data.cospend

import android.content.Context
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.desarrollodroide.nextcloudapps.data.database.CospendDatabase
import com.desarrollodroide.nextcloudapps.model.cospend.CospendLabel
import com.desarrollodroide.nextcloudapps.model.cospend.CospendMember
import com.desarrollodroide.nextcloudapps.network.api.cospend.CospendBillFields
import com.desarrollodroide.nextcloudapps.network.api.cospend.CospendProjectInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** What the engine takes for granted of its store, with the real database. */
@RunWith(AndroidJUnit4::class)
class RoomCospendStoreTest {

    private val database = Room.inMemoryDatabaseBuilder<CospendDatabase>(ApplicationProvider.getApplicationContext<Context>())
        .setDriver(BundledSQLiteDriver()).setQueryCoroutineContext(Dispatchers.IO).build()
    private val store = RoomCospendStore(database)

    private val project = ProjectRow(
        info = CospendProjectInfo(
            id = "trip", name = "Ávila “26”", currency = "€", lastChanged = 5, isArchived = true, accessLevel = 4,
            members = listOf(CospendMember(1, "Ana", "me", 1.5, false, 0xFF8000)),
            categories = listOf(CospendLabel(2, "Food", "🍕", 3)), balance = mapOf(1L to -12.34), totalSpent = 0.1
        ),
        cursor = 7, readLastChanged = 5, isGone = true, onlyPast = true, corrections = mapOf(1L to 0.5)
    )
    private val fields = CospendBillFields(what = "“Cena”", amount = 30.3, payer = 1, payedFor = "1,2", timestamp = 9, deleted = 1)
    private val bill = BillRow(projectId = "trip", serverId = 21, server = fields, changed = fields.copy(amount = 0.1 + 0.2))
    private fun entry(billId: Long) = BillEntry(projectId = "trip", billId = billId, fields = fields.toJson())

    @After
    fun tearDown() = database.close()

    @Test
    fun everythingComesBackAsItWas() = runBlocking {
        val account = AccountRow("me", "4.6.1")
        val id = store.write("me") {
            putAccount(account)
            putProject(project)
            putBill(bill)
        }
        val waiting = entry(id).copy(
            isCreate = true, baseFields = deletedAs(true), state = EntryState.REFUSED, reason = "¿?", sentAt = 1, sentAfter = 2,
            failures = 3
        )
        store.write("me") {
            putEntry(waiting)
            assertEquals(account, account())
            assertEquals(project, project("trip"))
            assertEquals(bill.copy(id = id), bill(id))
            assertEquals(waiting, entriesOf(id).single().copy(seq = 0))
        }
    }

    @Test
    fun anExpenseKeepsItsIdWhenItChanges() = runBlocking {
        val first = store.write("me") { putBill(bill.copy(serverId = null)) }
        val second = store.write("me") { putBill(bill.copy(serverId = null)) }
        assertTrue(first != second)
        assertEquals(first, store.write("me") { putBill(bill.copy(id = first)) })
        val serverIds = store.write("me") { bills("trip") }.associate { it.id to it.serverId }
        assertEquals(mapOf(first to 21L, second to null), serverIds)
    }

    @Test
    fun whatFailsHalfwayLeavesNothing() = runBlocking {
        runCatching {
            store.write("me") {
                putProject(project)
                putEntry(entry(putBill(bill)))
                error("the app is killed here")
            }
        }
        store.write("me") {
            assertTrue(projects().isEmpty() && bills("trip").isEmpty() && entries().isEmpty())
        }
    }

    @Test
    fun theOrderOfTheChangesIsNeverUsedAgain() = runBlocking {
        val first = store.write("me") {
            putEntry(entry(1))
            entries().single().seq
        }
        val second = store.write("me") {
            removeEntry(first)
            putEntry(entry(1))
            entries().single().seq
        }
        assertTrue("$second is not after $first", second > first)
    }

    @Test
    fun removingAnExpenseOrAProjectTakesWhatIsInside() = runBlocking {
        store.write("me") {
            putProject(project)
            val one = putBill(bill)
            val two = putBill(bill.copy(serverId = 22))
            putEntry(entry(one))
            putEntry(entry(two))
            removeBill(one)
            assertEquals(listOf(two), entries().map { it.billId })
            removeProject("trip")
            assertTrue(projects().isEmpty() && bills("trip").isEmpty() && entries().isEmpty())
        }
    }

    @Test
    fun anAccountDoesNotSeeTheOther() = runBlocking {
        val id = store.write("me") {
            putProject(project)
            putBill(bill).also { putEntry(entry(it)) }
        }
        store.write("other") {
            assertTrue(projects().isEmpty() && bills("trip").isEmpty() && entries().isEmpty())
            assertNull(bill(id))
            putProject(project)
            putBill(bill)
            removeProject("trip")
        }
        assertEquals(1, store.observeBills("me").first().size)
        assertEquals(1, store.observeProjects("me").first().size)
        assertEquals(1, store.observeEntries("me").first().size)
    }

    @Test
    fun theScreensHearAboutEveryChange() = runBlocking {
        val bills = store.observeBills("me")
        assertTrue(bills.first().isEmpty())
        store.write("me") { putBill(bill) }
        withTimeout(5_000) { bills.first { it.size == 1 } }
        store.clear()
        withTimeout(5_000) { bills.first { it.isEmpty() } }
        assertNull(store.observeAccount("me").first())
    }
}
