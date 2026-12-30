package com.desarrollodroide.nextcloudapps.data.cospend

import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.cospend.CospendAnswer
import com.desarrollodroide.nextcloudapps.model.cospend.CospendAvailability
import com.desarrollodroide.nextcloudapps.model.cospend.CospendBillDraft
import com.desarrollodroide.nextcloudapps.model.cospend.CospendField
import com.desarrollodroide.nextcloudapps.model.cospend.CospendMember
import com.desarrollodroide.nextcloudapps.model.cospend.CospendProblem
import com.desarrollodroide.nextcloudapps.model.cospend.toDraft
import com.desarrollodroide.nextcloudapps.model.text.NotPossibleException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.text
import com.desarrollodroide.nextcloudapps.network.api.cospend.CospendBillFields
import com.desarrollodroide.nextcloudapps.network.api.cospend.CospendRefusedException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CospendSyncManagerTest {

    private val account = NextcloudAccount("1", "https://cloud.example.org", "ana", appPassword = "x")
    private val server = FakeCospendServer()
    private val store = FakeCospendStore()
    private val clock = { server.clock * 1000 }
    private val manager = CospendSyncManager(server, store, CospendSyncEngine(server, store, clock))
    private val repository = CospendRepositoryImpl(store, clock)
    private val dinner = CospendBillFields(what = "Dinner", amount = 30.0, payer = 1, payedFor = "1,2", timestamp = 1_700_000_000)

    @BeforeTest
    fun setUp() {
        server.addProject("trip", CospendMember(1, "Ana", userId = "me"), CospendMember(2, "Beto"))
        server.clock += 100
    }

    private suspend fun sync(): CospendAvailability {
        server.clock += 100
        return manager.sync(account).getOrThrow()
    }

    private suspend fun bills() = repository.observeBills(account, "trip").first()
    private suspend fun attention() = manager.observeAttention(account).first()

    /** Changes the amount of the only expense there is. */
    private suspend fun setAmount(amount: Double) {
        val before = bills().single().toDraft()
        repository.changeBill(account, before.copy(amount = amount), before)
    }

    // ==================== Whether it can be used ====================

    @Test
    fun `without Cospend nothing else is asked for`() = runTest {
        server.version = null
        assertEquals(CospendAvailability.NOT_INSTALLED, sync())
        server.version = "3.0.3"
        assertEquals(CospendAvailability.SERVER_TOO_OLD, sync())
        assertEquals(listOf("version", "version"), server.calls)
        server.version = "3.0.4"
        assertEquals(CospendAvailability.AVAILABLE, sync())
    }

    @Test
    fun `the versions are compared by their numbers`() {
        assertTrue(isAtLeast("3.0.4", 3, 0, 4))
        assertTrue(isAtLeast("3.0.10", 3, 0, 4))
        assertTrue(isAtLeast("4.0", 3, 0, 4))
        assertTrue(isAtLeast("5.0.0-beta.1", 4, 6, 0))
        assertFalse(isAtLeast("3.0", 3, 0, 4))
        assertFalse(isAtLeast("2.99.9", 3, 0, 4))
        assertTrue(isAtLeast("", 3, 0, 4), "what cannot be read is not old")
    }

    @Test
    fun `it is asked once and again after a failure`() = runTest {
        sync()
        sync()
        assertEquals(1, server.calls.count { it == "version" })
        server.beforeNext("projects") { throw HttpException(404, "") }
        assertTrue(manager.sync(account).isFailure)
        sync()
        assertEquals(2, server.calls.count { it == "version" }, "it may have been taken away")
        assertEquals(1, server.calls.count { it == "user" }, "who the user is does not change")
    }

    @Test
    fun `closing the session while it is asked leaves nothing behind`() = runTest {
        server.afterNext("version") { store.clear() }
        manager.sync(account)
        assertNull(store.observeAccount("ana@https://cloud.example.org").first())
    }

    // ==================== What is waiting ====================

    @Test
    fun `without anything to upload the server is left alone`() = runTest {
        sync()
        server.calls.clear()
        assertEquals(0, manager.pushPending(account).getOrThrow())
        assertEquals(emptyList(), server.calls)
    }

    @Test
    fun `an expense without an answer has to be tried again later`() = runTest {
        sync()
        repository.addBill(account, "trip", CospendBillDraft(what = "Taxi", amount = 9.0, payerId = 1, owerIds = listOf(1)))
        server.beforeNext("create") { throw NoAnswerException() }
        assertTrue(manager.pushPending(account).isFailure)
        assertEquals(0, manager.pushPending(account).getOrThrow())
        assertEquals(1, manager.observeUploadCount(account).first(), "nothing fails now, but it is still to be known")
        server.clock += 121
        assertEquals(1, manager.pushPending(account).getOrThrow())
        assertEquals(0, manager.observeUploadCount(account).first())
    }

    @Test
    fun `an expense is one thing that waits however many changes it has`() = runTest {
        val serverId = server.add("trip", dinner)
        sync()
        val before = bills().single().toDraft()
        repository.changeBill(account, before.copy(amount = 50.0, categoryId = 3), before)
        server.change("trip", serverId) { it.copy(amount = 40.0) }
        server.beforeNext("edit") { throw HttpException(500, "") }
        server.clock += 100
        manager.sync(account)
        assertEquals(1, manager.observePendingSyncCount(account).first())
    }

    @Test
    fun `a clash shows what each side has`() = runTest {
        val serverId = server.add("trip", dinner)
        sync()
        setAmount(50.0)
        server.change("trip", serverId) { it.copy(amount = 40.0) }
        sync()
        val clash = attention().single()
        assertEquals(CospendProblem.CLASH to setOf(CospendField.AMOUNT), clash.problem to clash.fields)
        assertEquals(50.0 to 40.0, clash.mine?.amount to clash.server?.amount)
        assertFalse(clash.canKeepBoth)

        manager.answer(account, clash, CospendAnswer.MINE)
        sync()
        assertEquals(50.0, server.fieldsOf("trip", serverId)!!.amount)
        assertEquals(emptyList(), attention())
    }

    @Test
    fun `the changes of a project that is gone are one question`() = runTest {
        val serverId = server.add("trip", dinner)
        sync()
        setAmount(50.0)
        server.change("trip", serverId) { it.copy(amount = 40.0) }
        sync()
        assertEquals(CospendProblem.CLASH, attention().single().problem)
        repository.addBill(account, "trip", bills().single().toDraft().copy(id = null, what = "Taxi"))
        server.notAllowed += "trip"
        sync()
        val gone = attention().single()
        assertEquals(CospendProblem.PROJECT_GONE to 2, gone.problem to gone.count)
        manager.answer(account, gone, CospendAnswer.DISCARD)
        assertEquals(emptyList(), attention())
        assertEquals(0, manager.observePendingSyncCount(account).first())
    }

    // ==================== The bin ====================

    @Test
    fun `an expense of the bin is deleted for good`() = runTest {
        val serverId = server.add("trip", dinner.copy(deleted = 1))
        sync()
        manager.refreshBin(account, "trip").getOrThrow()
        manager.deleteForGood(account, "trip", bills().single().id).getOrThrow()
        assertNull(server.fieldsOf("trip", serverId))
        assertEquals(emptyList(), bills())
    }

    @Test
    fun `one that is put back while it is being deleted is asked about`() = runTest {
        server.add("trip", dinner.copy(deleted = 1))
        sync()
        manager.refreshBin(account, "trip").getOrThrow()
        val id = bills().single().id
        server.beforeNext("delete") { repository.putBack(account, id) }
        manager.deleteForGood(account, "trip", id).getOrThrow()
        assertEquals(CospendProblem.ERASED, attention().single().problem)
        manager.answer(account, attention().single(), CospendAnswer.ADD_AGAIN)
        sync()
        assertEquals(listOf(dinner), server.billsOf("trip"))
    }

    @Test
    fun `one that someone put back is not deleted`() = runTest {
        val serverId = server.add("trip", dinner.copy(deleted = 1))
        sync()
        manager.refreshBin(account, "trip").getOrThrow()
        server.change("trip", serverId) { it.copy(deleted = 0) }
        val result = manager.deleteForGood(account, "trip", bills().single().id)
        assertIs<NotPossibleException>(result.exceptionOrNull())
        assertEquals(0, server.fieldsOf("trip", serverId)?.deleted, "the server would have moved it to the bin again")
        assertFalse(bills().single().isInBin)
    }

    @Test
    fun `one that is only in the bin here goes there first`() = runTest {
        val serverId = server.add("trip", dinner)
        sync()
        val id = bills().single().id
        repository.moveToBin(account, id)
        manager.deleteForGood(account, "trip", id).getOrThrow()
        assertNull(server.fieldsOf("trip", serverId))
        assertEquals(1, server.calls.count { it.startsWith("delete") })
    }

    @Test
    fun `without a connection nothing is deleted`() = runTest {
        server.add("trip", dinner.copy(deleted = 1))
        sync()
        manager.refreshBin(account, "trip").getOrThrow()
        server.beforeNext("bill ") { throw NoAnswerException() }
        assertTrue(manager.deleteForGood(account, "trip", bills().single().id).isFailure)
        server.beforeNext("empty") { throw NoAnswerException() }
        assertTrue(manager.emptyBin(account, "trip").isFailure)
        assertEquals(1, bills().size)
    }

    @Test
    fun `emptying the bin takes everything that is seen in it`() = runTest {
        // One of them has not got to the bin of the server yet.
        server.add("trip", dinner.copy(deleted = 1))
        server.add("trip", dinner.copy(what = "Taxi"))
        server.add("trip", dinner.copy(what = "Hotel"))
        sync()
        manager.refreshBin(account, "trip").getOrThrow()
        repository.moveToBin(account, bills().single { it.what == "Taxi" }.id)
        manager.emptyBin(account, "trip").getOrThrow()
        assertEquals(listOf("Hotel"), bills().map { it.what })
        assertEquals(listOf("Hotel"), server.projects.getValue("trip").bills.values.map { it.fields.what })
    }

    /** One in the bin of the server that the user has just put back, and another one that stays there. */
    private suspend fun putBackOne(): Long {
        val serverId = server.add("trip", dinner.copy(deleted = 1))
        server.add("trip", dinner.copy(what = "Taxi", deleted = 1))
        sync()
        manager.refreshBin(account, "trip").getOrThrow()
        repository.putBack(account, bills().single { it.what == "Dinner" }.id)
        return serverId
    }

    @Test
    fun `emptying the bin leaves what has just been put back`() = runTest {
        val serverId = putBackOne()
        manager.emptyBin(account, "trip").getOrThrow()
        assertEquals(0, server.fieldsOf("trip", serverId)?.deleted, "it had not gone up yet")
        assertEquals(1, server.projects.getValue("trip").bills.size)
        assertEquals(listOf("Dinner" to false), bills().map { it.what to it.isPending })
    }

    @Test
    fun `the bin is not emptied while something that was put back cannot go up`() = runTest {
        val serverId = putBackOne()
        server.beforeNext("edit") { throw NoAnswerException() }
        assertTrue(manager.emptyBin(account, "trip").isFailure)
        // Refused, it waits for the user and nothing sends it.
        server.beforeNext("edit") { throw CospendRefusedException(null) }
        val failure = assertIs<NotPossibleException>(manager.emptyBin(account, "trip").exceptionOrNull())
        assertEquals(UiMessage.BIN_HAS_CHANGED.text(), failure.text)
        assertTrue(server.calls.none { it.startsWith("empty") })
        assertEquals(1, server.fieldsOf("trip", serverId)?.deleted)
    }

    @Test
    fun `what is moved to the bin while it is being emptied is not deleted`() = runTest {
        // The user had not seen it there when they said yes.
        server.add("trip", dinner)
        val taxiId = server.add("trip", dinner.copy(what = "Taxi"))
        sync()
        suspend fun moveToBin(what: String) = repository.moveToBin(account, bills().single { it.what == what }.id)
        moveToBin("Dinner")
        server.afterNext("edit") { moveToBin("Taxi") }
        val failure = assertIs<NotPossibleException>(manager.emptyBin(account, "trip").exceptionOrNull())
        assertEquals(UiMessage.BIN_HAS_CHANGED.text(), failure.text)
        assertEquals(1, server.fieldsOf("trip", taxiId)?.deleted)

        manager.emptyBin(account, "trip").getOrThrow()
        assertEquals(emptyMap(), server.projects.getValue("trip").bills, "now they have")
    }

    @Test
    fun `the bin of a project that goes away meanwhile is not emptied`() = runTest {
        // Nothing is known of what it has: there may be something that has just got there.
        server.add("trip", dinner)
        val taxiId = server.add("trip", dinner.copy(what = "Taxi"))
        sync()
        suspend fun moveToBin(what: String) = repository.moveToBin(account, bills().single { it.what == what }.id)
        moveToBin("Dinner")
        server.afterNext("edit") { moveToBin("Taxi") }
        server.beforeNext("project trip") { throw HttpException(401, "") }
        assertIs<NotPossibleException>(manager.emptyBin(account, "trip").exceptionOrNull())
        assertEquals(1, server.fieldsOf("trip", taxiId)?.deleted)
    }

    @Test
    fun `what cannot be read is not deleted for good`() = runTest {
        val serverId = server.add("trip", dinner.copy(deleted = 1))
        sync()
        manager.refreshBin(account, "trip").getOrThrow()
        server.unreadableBills += serverId
        assertTrue(manager.deleteForGood(account, "trip", bills().single().id).isFailure)
        assertTrue(server.calls.none { it.startsWith("delete") }, "it may be out of the bin by now")
    }

    @Test
    fun `not being allowed to is said and does not take the project away`() = runTest {
        server.add("trip", dinner.copy(deleted = 1))
        sync()
        manager.refreshBin(account, "trip").getOrThrow()
        server.beforeNext("delete") { throw HttpException(401, "") }
        assertIs<NotPossibleException>(manager.deleteForGood(account, "trip", bills().single().id).exceptionOrNull())
        server.beforeNext("empty") { throw HttpException(401, "") }
        assertIs<NotPossibleException>(manager.emptyBin(account, "trip").exceptionOrNull())
        assertEquals(1, bills().size)
    }
}
