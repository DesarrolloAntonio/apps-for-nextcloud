package com.desarrollodroide.nextcloudapps.data.cospend

import com.desarrollodroide.nextcloudapps.model.cospend.CospendAnswer
import com.desarrollodroide.nextcloudapps.model.cospend.CospendMember
import com.desarrollodroide.nextcloudapps.network.api.cospend.CospendBillFields
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CospendAnswersTest {

    private val account = "me@server"
    private val server = FakeCospendServer()
    private val store = FakeCospendStore()
    private val engine = CospendSyncEngine(server, store, now = { server.clock * 1000 })
    private val answers = CospendAnswers(store)
    private val dinner = CospendBillFields(what = "Dinner", amount = 30.0, payer = 1, payedFor = "1,2", timestamp = 1_700_000_000)
    private var serverId = 0L

    @BeforeTest
    fun setUp() = runTest {
        server.addProject("trip", CospendMember(1, "Ana"), CospendMember(2, "Beto"))
        serverId = server.add("trip", dinner)
        sync()
    }

    private suspend fun sync() {
        server.clock += 100
        engine.sync(account).getOrThrow()
    }

    private suspend fun bill() = store.write(account) { bills("trip") }.single()
    private suspend fun entries() = store.write(account) { entries() }
    private suspend fun answer(answer: CospendAnswer) =
        answers.answer(account, entries().single { it.state.needsUser }.seq, answer)

    private suspend fun edit(change: (CospendBillFields) -> CospendBillFields) = store.write(account) {
        val bill = bills("trip").single()
        val fields = changesBetween(bill.shown, change(bill.shown))
        changeBill(bill, fields, bill.shown.toJson().only(fields.keys))
    }

    /** The amount and the comment changed on both sides. */
    private suspend fun clash() {
        edit { it.copy(amount = 50.0, comment = "mine") }
        server.change("trip", serverId) { it.copy(amount = 40.0, comment = "theirs") }
        sync()
    }

    @Test
    fun `mine goes over the one of the server`() = runTest {
        clash()
        answer(CospendAnswer.MINE)
        sync()
        assertEquals(dinner.copy(amount = 50.0, comment = "mine"), server.fieldsOf("trip", serverId))
        assertEquals(emptyList(), entries())
    }

    @Test
    fun `if it changes again after the answer it is asked again`() = runTest {
        clash()
        answer(CospendAnswer.MINE)
        server.change("trip", serverId) { it.copy(amount = 45.0) }
        sync()
        assertEquals(45.0, server.fieldsOf("trip", serverId)!!.amount)
        assertEquals(EntryState.CLASH, entries().single().state)
    }

    @Test
    fun `the one of the server leaves nothing of mine`() = runTest {
        clash()
        answer(CospendAnswer.SERVER)
        assertEquals(dinner.copy(amount = 40.0, comment = "theirs"), bill().shown)
        assertNull(bill().changed)
        sync()
        assertEquals(40.0, server.fieldsOf("trip", serverId)!!.amount)
    }

    @Test
    fun `two comments can go one after the other`() = runTest {
        edit { it.copy(comment = "mine") }
        server.change("trip", serverId) { it.copy(comment = "theirs") }
        sync()
        answer(CospendAnswer.BOTH)
        sync()
        assertEquals("theirs\nmine", server.fieldsOf("trip", serverId)!!.comment)
        assertEquals(emptyList(), entries())
    }

    @Test
    fun `what is written again over a clash is not asked twice`() = runTest {
        clash()
        edit { it.copy(amount = 40.0) }
        assertEquals(setOf(COMMENT), entries().single().fields.keys)
    }

    @Test
    fun `moving it to the bin answers the question`() = runTest {
        clash()
        store.write(account) { binBill(bills("trip").single()) }
        sync()
        assertEquals(dinner.copy(amount = 40.0, comment = "theirs", deleted = 1), server.fieldsOf("trip", serverId))
        assertEquals(emptyList(), entries())
    }

    @Test
    fun `it is put back with what the user had changed`() = runTest {
        edit { it.copy(amount = 50.0) }
        server.moveToBin("trip", serverId)
        sync()
        answer(CospendAnswer.PUT_BACK)
        assertEquals(0, bill().shown.deleted)
        sync()
        assertEquals(dinner.copy(amount = 50.0), server.fieldsOf("trip", serverId))
        assertEquals(emptyList(), entries())
    }

    @Test
    fun `it stays in the bin if the change is discarded`() = runTest {
        edit { it.copy(amount = 50.0) }
        server.moveToBin("trip", serverId)
        sync()
        answer(CospendAnswer.DISCARD)
        sync()
        assertEquals(dinner.copy(deleted = 1), server.fieldsOf("trip", serverId))
        assertEquals(emptyList(), entries())
    }

    @Test
    fun `what was erased is added again whole`() = runTest {
        edit { it.copy(amount = 50.0) }
        server.erase("trip", serverId)
        sync()
        answer(CospendAnswer.ADD_AGAIN)
        sync()
        assertEquals(listOf(dinner.copy(amount = 50.0)), server.billsOf("trip"))
        assertEquals(emptyList(), entries())
    }

    @Test
    fun `what was erased can be let go`() = runTest {
        edit { it.copy(amount = 50.0) }
        server.erase("trip", serverId)
        sync()
        answer(CospendAnswer.DISCARD)
        assertEquals(emptyList(), store.write(account) { bills("trip") })
        assertEquals(emptyList(), entries())
    }

    @Test
    fun `a refused change that is discarded leaves the expense as it was`() = runTest {
        edit { it.copy(payer = 77) }
        sync()
        assertEquals(EntryState.REFUSED, entries().single().state)
        answer(CospendAnswer.DISCARD)
        assertEquals(dinner, bill().shown)
    }

    @Test
    fun `changing what was refused sends it again`() = runTest {
        edit { it.copy(payer = 77) }
        sync()
        edit { it.copy(payer = 2) }
        sync()
        assertEquals(2, server.fieldsOf("trip", serverId)!!.payer)
        assertEquals(emptyList(), entries())
    }

    @Test
    fun `trying again sends it again`() = runTest {
        edit { it.copy(payer = 77) }
        sync()
        server.setInfo("trip") { it.copy(members = it.members + CospendMember(77, "Lena")) }
        answer(CospendAnswer.RETRY)
        sync()
        assertEquals(77, server.fieldsOf("trip", serverId)!!.payer)
    }

    @Test
    fun `the changes of a project that is gone are let go with it`() = runTest {
        answers.forgetProject(account, "trip")
        assertEquals(1, store.write(account) { projects() }.size, "it is there")
        edit { it.copy(amount = 50.0) }
        server.notAllowed += "trip"
        sync()
        answers.forgetProject(account, "trip")
        assertEquals(emptyList(), store.write(account) { projects() })
        assertEquals(emptyList(), entries())
    }
}
