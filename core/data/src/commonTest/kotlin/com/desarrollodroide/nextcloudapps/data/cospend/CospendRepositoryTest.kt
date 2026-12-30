package com.desarrollodroide.nextcloudapps.data.cospend

import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.cospend.CospendBill
import com.desarrollodroide.nextcloudapps.model.cospend.CospendBillDraft
import com.desarrollodroide.nextcloudapps.model.cospend.CospendMember
import com.desarrollodroide.nextcloudapps.model.cospend.myBalanceIn
import com.desarrollodroide.nextcloudapps.model.cospend.toDraft
import com.desarrollodroide.nextcloudapps.model.text.NotPossibleException
import com.desarrollodroide.nextcloudapps.network.api.cospend.CospendBillFields
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CospendRepositoryTest {

    private val account = NextcloudAccount("1", "https://cloud.example.org", "ana@example.org", appPassword = "x")
    private val server = FakeCospendServer()
    private val store = FakeCospendStore()
    private val clock = { server.clock * 1000 }
    private val sync = CospendSyncManager(server, store, CospendSyncEngine(server, store, clock))
    private val repository = CospendRepositoryImpl(store, clock)
    private val dinner = CospendBillFields(what = "Dinner", amount = 30.0, payer = 1, payedFor = "1,2", timestamp = 1_700_000_000)

    @BeforeTest
    fun setUp() {
        server.addProject("trip", CospendMember(1, "Ana", userId = "me"), CospendMember(2, "Beto"))
        server.clock += 100
    }

    private suspend fun sync() {
        server.clock += 100
        sync.sync(account).getOrThrow()
    }

    private suspend fun project() = repository.observeProjects(account).first().single()
    private suspend fun bills(): List<CospendBill> = repository.observeBills(account, "trip").first()
    private val taxi = CospendBillDraft(what = "Taxi", amount = 10.0, payerId = 2, owerIds = listOf(2, 1), timestamp = 1_700_000_500)

    @Test
    fun `the user is the member with their account and not with the name they sign in with`() = runTest {
        server.add("trip", dinner)
        sync()
        assertEquals(1L to 15.0, project().myMemberId to project().myBalance)
    }

    @Test
    fun `what has not gone up counts in the balances and the total`() = runTest {
        server.add("trip", dinner)
        sync()
        repository.addBill(account, "trip", taxi)
        assertEquals(mapOf(1L to 10.0, 2L to -10.0), project().balances)
        assertEquals(40.0 to 2, project().totalSpent to project().billCount)
        assertEquals(listOf("Taxi" to true, "Dinner" to false), bills().map { it.what to it.isPending }, "the latest first")
    }

    @Test
    fun `a project whose expenses have not come yet has the balances of the server`() = runTest {
        server.add("trip", dinner)
        server.beforeNext("bills") { throw NoAnswerException() }
        server.clock += 100
        sync.sync(account)
        assertFalse(project().isRead)
        assertEquals(15.0, project().myBalance)
        assertEquals(30.0 to 1, project().totalSpent to project().billCount)
    }

    @Test
    fun `the expenses to come are left out if the server does`() = runTest {
        server.countsOnlyPast = true
        server.add("trip", dinner)
        server.add("trip", dinner.copy(what = "Hotel", amount = 100.0, timestamp = server.clock + 1_000_000))
        sync()
        assertEquals(15.0, project().myBalance)
        repository.addBill(account, "trip", taxi.copy(timestamp = server.clock + 2_000_000))
        assertEquals(15.0, project().myBalance, "neither the ones that are only here")
    }

    @Test
    fun `a new expense without a date is of now`() = runTest {
        sync()
        repository.addBill(account, "trip", taxi.copy(timestamp = null))
        assertEquals(server.clock, bills().single().timestamp)
    }

    @Test
    fun `what the server changed while the form was open is not put back`() = runTest {
        val serverId = server.add("trip", dinner)
        sync()
        val before = bills().single().toDraft()
        server.change("trip", serverId) { it.copy(comment = "by the lake", amount = 33.0) }
        sync()
        repository.changeBill(account, before.copy(categoryId = 7), before)
        sync()
        assertEquals(dinner.copy(comment = "by the lake", amount = 33.0, categoryId = 7), server.fieldsOf("trip", serverId))
    }

    @Test
    fun `the amount that changed on both sides while the form was open is asked`() = runTest {
        val serverId = server.add("trip", dinner)
        sync()
        val before = bills().single().toDraft()
        server.change("trip", serverId) { it.copy(amount = 33.0) }
        sync()
        repository.changeBill(account, before.copy(amount = 50.0), before)
        assertTrue(bills().single().needsAnswer)
        sync()
        assertEquals(33.0, server.fieldsOf("trip", serverId)!!.amount)
    }

    @Test
    fun `saving without touching anything sends nothing`() = runTest {
        // In old projects someone can be there twice, and in any order.
        server.add("trip", dinner.copy(payedFor = "1,2,2", repeat = "m"))
        sync()
        val before = bills().single().toDraft()
        repository.changeBill(account, before, before)
        repository.changeBill(account, before.copy(owerIds = before.owerIds.reversed()), before)
        assertFalse(bills().single().isPending)
    }

    @Test
    fun `an expense that is gone cannot be saved over`() = runTest {
        val serverId = server.add("trip", dinner)
        sync()
        val before = bills().single().toDraft()
        server.moveToBin("trip", serverId)
        sync()
        assertFailsWith<NotPossibleException> { repository.changeBill(account, before.copy(amount = 1.0), before) }
        sync.refreshBin(account, "trip").getOrThrow()
        val binned = bills().single().toDraft()
        assertFailsWith<NotPossibleException>("in the bin nobody would see it") {
            repository.changeBill(account, binned.copy(amount = 1.0), binned)
        }
    }

    @Test
    fun `one that someone erased is asked about and not shown`() = runTest {
        val serverId = server.add("trip", dinner)
        sync()
        val before = bills().single().toDraft()
        repository.changeBill(account, before.copy(amount = 50.0), before)
        server.erase("trip", serverId)
        sync()
        assertEquals(emptyList(), bills())
        assertEquals(0.0, project().myBalance, "nor counted")
        assertEquals(50.0, sync.observeAttention(account).first().single().mine?.amount)
    }

    /** The form was open over an expense with a change of the user that had not gone up yet. */
    private suspend fun savedOverOneThatIsGone(goes: (Long) -> Unit) {
        val serverId = server.add("trip", dinner)
        sync()
        val before = bills().single().toDraft()
        repository.changeBill(account, before.copy(amount = 50.0), before)
        goes(serverId)
        sync()
        assertEquals(1, sync.observeAttention(account).first().size)
        repository.addBill(account, "trip", before.copy(id = null, amount = 60.0), insteadOf = before.id)
        assertEquals(emptyList(), sync.observeAttention(account).first(), "it would add it again")
        sync()
        assertEquals(listOf(60.0), server.billsOf("trip").map { it.amount })
        assertEquals(listOf(60.0), bills().filter { !it.isInBin }.map { it.amount })
    }

    @Test
    fun `saving over one that someone erased leaves nothing to ask`() = runTest {
        savedOverOneThatIsGone { server.erase("trip", it) }
    }

    @Test
    fun `saving over one that someone moved to the bin leaves nothing to ask`() = runTest {
        savedOverOneThatIsGone { server.moveToBin("trip", it) }
        assertEquals(30.0, server.projects.getValue("trip").bills.values.single { it.fields.deleted == 1 }.fields.amount)
    }

    @Test
    fun `the parts say the same as the balances whatever the version of the server`() = runTest {
        listOf("4.4.0", "4.6.1").forEach { version ->
            server.version = version
            server.addProject(version, CospendMember(1, "Ana", userId = "me"), CospendMember(2, "Bank", weight = 0.0))
            server.add(version, dinner.copy(payer = 2))
            val account = NextcloudAccount(version, "https://$version", "me", appPassword = "x")
            val store = FakeCospendStore()
            server.clock += 100
            CospendSyncManager(server, store, CospendSyncEngine(server, store, clock)).sync(account).getOrThrow()
            val repository = CospendRepositoryImpl(store, clock)

            val project = repository.observeProjects(account).first().single { it.id == version }
            val bill = repository.observeBills(account, version).first().single()

            assertEquals(server.project(version).balance[1], project.myBalanceIn(bill), version)
            assertEquals(project.myBalance, project.myBalanceIn(bill), version)
        }
    }

    @Test
    fun `someone who is there twice can be taken out`() = runTest {
        val serverId = server.add("trip", dinner.copy(payedFor = "1,2,2"))
        sync()
        val before = bills().single().toDraft()
        repository.changeBill(account, before.copy(owerIds = listOf(1), what = "Lunch"), before)
        assertEquals(listOf(1L), bills().single().owerIds)
        sync()
        assertEquals(dinner.copy(payedFor = "1", what = "Lunch"), server.fieldsOf("trip", serverId), "nobody else touched it")
        assertFalse(bills().single().isPending)
    }

    @Test
    fun `the bin has what is moved there before it goes up`() = runTest {
        server.add("trip", dinner)
        sync()
        val id = bills().single().id
        repository.moveToBin(account, id)
        assertTrue(bills().single().let { it.isInBin && it.isPending })
        assertEquals(1 to 0.0, project().binCount to project().myBalance)
        repository.putBack(account, id)
        assertFalse(bills().single().let { it.isInBin || it.isPending })
    }

    @Test
    fun `how long a comment can be depends on the server`() = runTest {
        sync()
        assertEquals(10_000, project().maxComment)
        store.write("ana@example.org@https://cloud.example.org") { putAccount(AccountRow("me", "4.5.9")) }
        assertEquals(300, project().maxComment)
    }

    @Test
    fun `nothing of an account is seen by another`() = runTest {
        server.add("trip", dinner)
        sync()
        repository.clearLocalCache()
        assertEquals(emptyList(), repository.observeProjects(account).first())
        assertNull(store.observeAccount("ana@example.org@https://cloud.example.org").first())
    }
}
