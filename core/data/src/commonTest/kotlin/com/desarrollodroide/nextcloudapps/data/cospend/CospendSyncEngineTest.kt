package com.desarrollodroide.nextcloudapps.data.cospend

import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.cospend.CospendMember
import com.desarrollodroide.nextcloudapps.network.api.UnreadableAnswerException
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

class CospendSyncEngineTest {

    private val account = "me@server"
    private val server = FakeCospendServer()
    private val store = FakeCospendStore()

    /** The clock of the device, some way off the one of the server. */
    private var skewMs = 5_000L
    private val engine = CospendSyncEngine(server, store, now = { server.clock * 1000 + skewMs })

    private val dinner = CospendBillFields(what = "Dinner", amount = 30.0, payer = 1, payedFor = "1,2", timestamp = 1_700_000_000)

    @BeforeTest
    fun setUp() {
        server.addProject("trip", CospendMember(1, "Ana", userId = "me"), CospendMember(2, "Beto"))
        later()
    }

    private fun later(seconds: Long = 100) { server.clock += seconds }

    private suspend fun sync() = engine.sync(account)
    private suspend fun rows(projectId: String = "trip") = store.write(account) { bills(projectId) }
    private suspend fun entries() = store.write(account) { entries() }
    private suspend fun project(id: String = "trip") = store.write(account) { project(id) }

    /** What the user sees in the list. */
    private suspend fun names(projectId: String = "trip") =
        rows(projectId).filter { it.shown.deleted == 0 }.map { it.shown.what }.sorted()

    private suspend fun add(fields: CospendBillFields = dinner, projectId: String = "trip") =
        store.write(account) { addBill(projectId, fields) }

    /** The user changes what they have in front. */
    private suspend fun edit(id: Long, change: (CospendBillFields) -> CospendBillFields) = store.write(account) {
        val bill = bill(id)!!
        val fields = changesBetween(bill.shown, change(bill.shown))
        changeBill(bill, fields, bill.shown.toJson().only(fields.keys))
    }

    private suspend fun moveToBin(id: Long) = store.write(account) { binBill(bill(id)!!) }

    /** One that is on both sides. Returns its id here and there. */
    private suspend fun shared(fields: CospendBillFields = dinner): Pair<Long, Long> {
        val serverId = server.add("trip", fields)
        later()
        sync().getOrThrow()
        return rows().single { it.serverId == serverId }.id to serverId
    }

    // ==================== Download ====================

    @Test
    fun `what others add change and delete arrives`() = runTest {
        val (id, serverId) = shared()
        assertEquals(listOf("Dinner"), names())

        server.change("trip", serverId) { it.copy(amount = 45.0) }
        server.add("trip", dinner.copy(what = "Taxi"))
        later()
        sync().getOrThrow()
        assertEquals(listOf("Dinner", "Taxi"), names())
        assertEquals(45.0, rows().single { it.id == id }.shown.amount, "it is still the same one here")

        server.moveToBin("trip", serverId)
        later()
        sync().getOrThrow()
        assertEquals(listOf("Taxi"), names(), "its date does not change, so only its absence tells")
    }

    @Test
    fun `without changes only the projects are asked for`() = runTest {
        shared()
        later()
        sync().getOrThrow()
        server.calls.clear()
        sync().getOrThrow()
        assertEquals(listOf("projects"), server.calls)
    }

    @Test
    fun `a change in the same second as the last download is not missed`() = runTest {
        server.add("trip", dinner)
        sync().getOrThrow()
        server.add("trip", dinner.copy(what = "Taxi"))
        later(1)
        sync().getOrThrow()
        assertEquals(listOf("Dinner", "Taxi"), names())
    }

    @Test
    fun `an expense that comes back from the bin of the server is shown again`() = runTest {
        val (_, serverId) = shared()
        server.moveToBin("trip", serverId)
        later()
        sync().getOrThrow()
        assertEquals(emptyList(), names())
        server.projects.getValue("trip").bills.getValue(serverId).let { it.fields = it.fields.copy(deleted = 0) }
        server.setInfo("trip") { it.copy(lastChanged = server.clock) }
        later()
        sync().getOrThrow()
        assertEquals(listOf("Dinner"), names(), "it is in the list and not among the changed ones")
    }

    @Test
    fun `many that are not here are asked for at once`() = runTest {
        sync().getOrThrow()
        repeat(30) { server.add("trip", dinner.copy(what = "n$it")) }
        server.projects.getValue("trip").bills.values.forEach { it.lastChanged = 1 }
        later()
        server.calls.clear()
        sync().getOrThrow()
        assertEquals(30, names().size)
        assertTrue(server.calls.none { it.startsWith("bill ") }, server.calls.toString())
    }

    @Test
    fun `a project that fails does not stop the others`() = runTest {
        server.addProject("flat", CospendMember(5, "Lena"))
        server.add("flat", dinner.copy(payer = 5, payedFor = "5"))
        server.add("trip", dinner)
        later()
        server.beforeNext("bills trip") { throw HttpException(500, "") }
        assertTrue(sync().isFailure, "it is told")
        assertEquals(listOf("Dinner"), names("flat"))
        server.beforeNext("bills trip") { throw CospendRefusedException(null) }
        server.add("flat", dinner.copy(what = "Rent", payer = 5, payedFor = "5"))
        later()
        assertTrue(sync().isFailure)
        assertEquals(listOf("Dinner", "Rent"), names("flat"))
    }

    // ==================== New expenses ====================

    @Test
    fun `a new expense goes up once`() = runTest {
        sync().getOrThrow()
        val id = add()
        assertEquals(1, sync().getOrThrow())
        assertEquals(0, sync().getOrThrow())
        assertEquals(1, server.billsOf("trip").size)
        assertEquals(listOf(id), rows().map { it.id })
        assertEquals(emptyList(), entries())
        assertNull(rows().single().changed)
    }

    @Test
    fun `two expenses of the same second are told apart`() = runTest {
        sync().getOrThrow()
        add()
        add()
        sync().getOrThrow()
        assertEquals(2, server.billsOf("trip").map { it.timestamp }.toSet().size)
        assertEquals(2, rows().size)
    }

    @Test
    fun `an answer that is lost does not make a second one`() = runTest {
        sync().getOrThrow()
        val id = add()
        server.afterNext("create") { throw NoAnswerException() }
        assertTrue(sync().isFailure)
        assertEquals(listOf(EntryState.SENT), entries().map { it.state })

        later(1)
        sync().getOrThrow()
        assertEquals(1, server.billsOf("trip").size)
        assertEquals(listOf(id), rows().map { it.id }, "the one that came is the one of here")
        assertEquals(emptyList(), entries())
    }

    @Test
    fun `an expense that never arrived goes again only after a while`() = runTest {
        sync().getOrThrow()
        add()
        server.beforeNext("create") { throw NoAnswerException() }
        sync()
        assertEquals(0, server.billsOf("trip").size)

        later(119)
        sync().getOrThrow()
        assertEquals(0, server.billsOf("trip").size, "it could still be on its way")
        assertEquals(listOf("Dinner"), names(), "and it is shown meanwhile")

        later(2)
        assertEquals(1, sync().getOrThrow())
        assertEquals(1, server.billsOf("trip").size)
        assertEquals(1, rows().size)
    }

    @Test
    fun `one without an answer that someone has already corrected is still the same one`() = runTest {
        sync().getOrThrow()
        add()
        server.afterNext("create") { throw NoAnswerException() }
        sync()
        server.change("trip", server.projects.getValue("trip").bills.keys.single()) { it.copy(amount = 35.0, payer = 2) }
        later(1)
        sync().getOrThrow()
        assertEquals(35.0 to 2L, rows().single().shown.let { it.amount to it.payer }, "with what they put")
        assertEquals(emptyList(), entries())
    }

    @Test
    fun `one without an answer that someone has already renamed is still the same one`() = runTest {
        sync().getOrThrow()
        add()
        server.afterNext("create") { throw NoAnswerException() }
        sync()
        server.change("trip", server.projects.getValue("trip").bills.keys.single()) { it.copy(what = "Dinner by the lake") }
        later(1)
        sync().getOrThrow()
        assertEquals(listOf("Dinner by the lake"), names())
        assertEquals(emptyList(), entries())
    }

    @Test
    fun `nothing is sent to a project that could not be looked at`() = runTest {
        sync().getOrThrow()
        add()
        server.afterNext("create") { throw NoAnswerException() }
        sync()
        later(500)
        server.beforeNext("bills") { throw HttpException(500, "") }
        assertTrue(sync().isFailure)
        assertEquals(1, server.billsOf("trip").size, "it was there, and nobody had seen it")
    }

    @Test
    fun `refreshing while there is no answer never shows it twice`() = runTest {
        sync().getOrThrow()
        add()
        server.afterNext("create") { throw NoAnswerException() }
        sync()
        repeat(4) {
            later(20)
            sync()
            assertEquals(listOf("Dinner"), names())
        }
    }

    @Test
    fun `one without an answer that someone moved to the bin is not made again`() = runTest {
        sync().getOrThrow()
        add()
        server.afterNext("create") { throw NoAnswerException() }
        sync()
        server.moveToBin("trip", server.projects.getValue("trip").bills.keys.single())
        later(500)
        sync().getOrThrow()
        assertEquals(1, server.projects.getValue("trip").bills.size)
        assertEquals(emptyList(), names())
        assertEquals(emptyList(), entries())
    }

    @Test
    fun `an old one of the bin is not taken for the one without an answer`() = runTest {
        server.moveToBin("trip", server.add("trip", dinner.copy(what = "Last year")))
        later()
        sync().getOrThrow()
        val id = add()
        server.beforeNext("create") { throw NoAnswerException() }
        sync()
        later(500)
        sync().getOrThrow()
        assertEquals(listOf("Dinner"), server.billsOf("trip").map { it.what })
        assertEquals(listOf(id), rows().map { it.id })
    }

    @Test
    fun `an old copy of the database does not send again what went up`() = runTest {
        sync().getOrThrow()
        add()
        server.add("trip", dinner)
        later()
        sync().getOrThrow()
        assertEquals(1, server.billsOf("trip").size)
        assertEquals(1, rows().size)
    }

    @Test
    fun `another expense of the same amount is another expense`() = runTest {
        sync().getOrThrow()
        add()
        server.add("trip", dinner.copy(timestamp = dinner.timestamp + 1))
        server.add("trip", dinner.copy(payer = 2))
        server.add("trip", dinner.copy(what = "Dinner of the others"))
        later()
        sync().getOrThrow()
        assertEquals(4, server.billsOf("trip").size)
        assertEquals(4, rows().size)
    }

    @Test
    fun `what is changed while it goes up is not lost`() = runTest {
        sync().getOrThrow()
        val id = add()
        server.afterNext("create") { edit(id) { it.copy(amount = 99.0, comment = "with wine") } }
        sync().getOrThrow()
        assertEquals(99.0, rows().single().shown.amount)
        assertEquals(dinner.copy(amount = 99.0, comment = "with wine"), server.billsOf("trip").single())
        assertEquals(emptyList(), entries())
    }

    @Test
    fun `one that is moved to the bin before going up ends in the bin at once`() = runTest {
        sync().getOrThrow()
        moveToBin(add())
        assertEquals(emptyList(), names())
        // Until the next time, which can be hours later, everyone would see it.
        sync().getOrThrow()
        assertEquals(1, server.projects.getValue("trip").bills.values.single().fields.deleted)
        assertEquals(emptyList(), entries())
    }

    @Test
    fun `one that is moved to the bin while it goes up ends in the bin`() = runTest {
        sync().getOrThrow()
        val id = add()
        server.afterNext("create") { moveToBin(id) }
        sync().getOrThrow()
        assertEquals(1, server.projects.getValue("trip").bills.values.single().fields.deleted)
        assertEquals(emptyList(), names())
    }

    @Test
    fun `a refused one waits for the user and keeps what they wrote`() = runTest {
        sync().getOrThrow()
        val id = add(dinner.copy(payer = 77))
        sync().getOrThrow()
        assertEquals(EntryState.REFUSED to "payer is not valid", entries().single().let { it.state to it.reason })
        assertEquals(listOf("Dinner"), names())
        sync().getOrThrow()
        assertEquals(1, server.calls.count { it.startsWith("create") }, "it is not sent again as it was")

        edit(id) { it.copy(payer = 2) }
        sync().getOrThrow()
        assertEquals(2, server.billsOf("trip").single().payer)
        assertEquals(emptyList(), entries())
    }

    @Test
    fun `being asked to slow down leaves it as it was`() = runTest {
        sync().getOrThrow()
        add()
        server.beforeNext("create") { throw HttpException(429, "") }
        assertTrue(sync().isFailure)
        assertEquals(EntryState.QUEUED, entries().single().state, "it did not go in: there is nothing to wait for")
        sync().getOrThrow()
        assertEquals(1, server.billsOf("trip").size)
    }

    @Test
    fun `being asked to slow down leaves the others for later too`() = runTest {
        sync().getOrThrow()
        repeat(3) { add(dinner.copy(what = "n$it")) }
        listOf(429, 503).forEach { status ->
            server.calls.clear()
            server.beforeNext("create") { throw HttpException(status, "") }
            assertEquals(status, assertIs<HttpException>(sync().exceptionOrNull()).statusCode)
            assertEquals(1, server.calls.count { it.startsWith("create") }, "with $status")
            assertTrue(entries().none { it.state.needsUser })
            later(500)
        }
        sync().getOrThrow()
        assertEquals(3, server.billsOf("trip").size)
    }

    /** One that was sent without an answer and corrected since, whose next try ends with [failure] each time. */
    private suspend fun correctedWhileSent(failure: () -> Exception, times: Int = 1): Long {
        sync().getOrThrow()
        val id = add(dinner.copy(amount = 10.0))
        server.beforeNext("create") { throw NoAnswerException() }
        sync()
        edit(id) { it.copy(amount = 20.0) }
        repeat(times) {
            later(500)
            server.beforeNext("create") { throw failure() }
            sync()
        }
        return id
    }

    @Test
    fun `the last correction counts whatever happens to the first try`() = runTest {
        val failures = mapOf<String, Pair<Int, () -> Exception>>(
            "400" to (1 to { CospendRefusedException(null) }), "401" to (1 to { HttpException(401, "") }),
            "404" to (1 to { HttpException(404, "") }), "429" to (1 to { HttpException(429, "") }),
            "500 five times" to (6 to { HttpException(500, "") }), "no answer" to (1 to { NoAnswerException() })
        )
        failures.forEach { (name, failure) ->
            val id = correctedWhileSent(failure.second, times = failure.first)
            server.calm()
            assertEquals(20.0, rows().single().shown.amount, name)
            edit(id) { it.copy(amount = 30.0) }
            assertEquals(30.0, rows().single().shown.amount, "it is what they have just written: $name")

            repeat(2) {
                later(500)
                sync().getOrThrow()
            }
            assertEquals(listOf(30.0), server.billsOf("trip").map { it.amount }, name)
            assertEquals(emptyList(), entries(), name)
            server.projects.getValue("trip").bills.clear()
            store.clear()
            later()
        }
    }

    @Test
    fun `moved to the bin while it was going up it can be put back`() = runTest {
        sync().getOrThrow()
        val id = add()
        server.beforeNext("create") { moveToBin(id); throw HttpException(429, "") }
        sync()
        assertEquals(emptyList(), names())
        store.write(account) { takeOutOfBin(bill(id)!!) }
        assertEquals(listOf("Dinner"), names())
        later()
        sync().getOrThrow()
        assertEquals(listOf(dinner), server.billsOf("trip"))
    }

    @Test
    fun `what was refused and has been corrected since goes again without asking`() = runTest {
        sync().getOrThrow()
        val id = add(dinner.copy(payer = 77))
        server.beforeNext("create") { edit(id) { it.copy(payer = 2) } }
        sync().getOrThrow()
        assertEquals(listOf(2L), server.billsOf("trip").map { it.payer })
        assertEquals(emptyList(), entries())
    }

    @Test
    fun `a new one that always fails is asked only when it is known that it is not there`() = runTest {
        sync().getOrThrow()
        add()
        repeat(4) {
            server.beforeNext("create") { throw HttpException(500, "") }
            sync()
            later(500)
        }
        // The fifth time the server makes it, and fails when it was about to say so.
        server.afterNext("create") { throw HttpException(500, "") }
        sync()
        assertFalse(entries().single().state.needsUser)
        later(500)
        sync().getOrThrow()
        assertEquals(1, server.billsOf("trip").size)
        assertEquals(1 to emptyList(), rows().size to entries())
    }

    @Test
    fun `a new one that always fails ends up in front of the user`() = runTest {
        sync().getOrThrow()
        add()
        repeat(5) {
            server.beforeNext("create") { throw HttpException(500, "") }
            sync()
            assertFalse(entries().single().state.needsUser)
            later(500)
        }
        sync().getOrThrow()
        assertEquals(EntryState.STUCK, entries().single().state)
        assertEquals(5, server.calls.count { it.startsWith("create") })
    }

    // ==================== What cannot be read ====================

    @Test
    fun `an expense that cannot be read does not stop anything`() = runTest {
        server.addProject("flat", CospendMember(5, "Lena"))
        server.unreadableBills += server.add("trip", dinner.copy(what = "From the future"))
        later()
        sync().getOrThrow()
        // Now it is not among the ones that changed, and it is asked for on its own.
        val id = add(dinner.copy(what = "Taxi", timestamp = 5))
        later()
        sync().getOrThrow()
        assertEquals(listOf("From the future", "Taxi"), server.billsOf("trip").map { it.what }.sorted())
        assertEquals(listOf(id), rows().map { it.id })
        server.add("flat", dinner.copy(what = "Rent", payer = 5, payedFor = "5"))
        later()
        sync().getOrThrow()
        assertEquals(listOf("Rent"), names("flat"))
    }

    @Test
    fun `one that is here is not deleted for not being read`() = runTest {
        val (id, serverId) = shared()
        server.unreadableBills += serverId
        server.change("trip", serverId) { it.copy(comment = "from the future") }
        later()
        sync().getOrThrow()
        assertEquals(listOf(id), rows().map { it.id })
    }

    @Test
    fun `nothing is written over what cannot be read`() = runTest {
        val (id, serverId) = shared()
        server.unreadableBills += serverId
        server.change("trip", serverId) { it.copy(amount = 40.0) }
        edit(id) { it.copy(amount = 50.0) }
        repeat(5) {
            later()
            assertIs<UnreadableAnswerException>(sync().exceptionOrNull())
        }
        assertEquals(40.0, server.fieldsOf("trip", serverId)!!.amount)
        assertEquals(EntryState.STUCK, entries().single().state, "it does not go on trying for ever")
    }

    @Test
    fun `a project that cannot be read does not stop the others nor sends anything to it`() = runTest {
        server.addProject("flat", CospendMember(5, "Lena"))
        sync().getOrThrow()
        add()
        server.add("flat", dinner.copy(payer = 5, payedFor = "5"))
        later()
        server.beforeNext("bills trip") { throw UnreadableAnswerException(Exception("a page")) }
        assertTrue(sync().isFailure, "it is told")
        assertEquals(listOf("Dinner"), names("flat"))
        assertEquals(0, server.billsOf("trip").size)
        sync().getOrThrow()
        assertEquals(1, server.billsOf("trip").size)
    }

    @Test
    fun `a new one with an answer that cannot be read is not made twice`() = runTest {
        sync().getOrThrow()
        add()
        server.afterNext("create") { throw UnreadableAnswerException(Exception("a page")) }
        assertTrue(sync().isFailure)
        later(500)
        sync().getOrThrow()
        assertEquals(1, server.billsOf("trip").size)
        assertEquals(emptyList(), entries())
    }

    // ==================== Changes ====================

    @Test
    fun `only what the user touched is sent`() = runTest {
        val (id, serverId) = shared()
        edit(id) { it.copy(amount = 50.0) }
        server.change("trip", serverId) { it.copy(comment = "by the lake") }
        later()
        sync().getOrThrow()
        assertEquals(dinner.copy(amount = 50.0, comment = "by the lake"), server.fieldsOf("trip", serverId))
        assertEquals(dinner.copy(amount = 50.0, comment = "by the lake"), rows().single().shown)
    }

    @Test
    fun `the amount is asked when it changed on both sides`() = runTest {
        val (id, serverId) = shared()
        edit(id) { it.copy(amount = 50.0, categoryId = 9) }
        server.change("trip", serverId) { it.copy(amount = 40.0, categoryId = 4) }
        later()
        sync().getOrThrow()
        assertEquals(40.0, server.fieldsOf("trip", serverId)!!.amount, "it is money: it is not overwritten")
        assertEquals(9, server.fieldsOf("trip", serverId)!!.categoryId, "the rest goes up")
        val clash = entries().single()
        assertEquals(EntryState.CLASH to setOf(AMOUNT), clash.state to clash.fields.keys)
        assertEquals(50.0, rows().single().shown.amount, "what the user wrote is still in view")
    }

    @Test
    fun `the same change on both sides is not asked`() = runTest {
        val (id, serverId) = shared()
        edit(id) { it.copy(amount = 40.0) }
        server.change("trip", serverId) { it.copy(amount = 40.0) }
        later()
        sync().getOrThrow()
        assertEquals(emptyList(), entries())
    }

    @Test
    fun `an answer to an edit that is lost is found out on the next download`() = runTest {
        val (id, serverId) = shared()
        edit(id) { it.copy(amount = 50.0) }
        server.afterNext("edit") { throw NoAnswerException() }
        sync()
        assertEquals(1, entries().size)
        later()
        server.calls.clear()
        sync().getOrThrow()
        assertEquals(emptyList(), entries())
        assertTrue(server.calls.none { it.startsWith("edit") })
        assertEquals(50.0, server.fieldsOf("trip", serverId)!!.amount)
    }

    @Test
    fun `what is changed again while an edit goes up is not lost nor asked`() = runTest {
        val (id, serverId) = shared()
        edit(id) { it.copy(amount = 50.0) }
        server.afterNext("edit") { edit(id) { it.copy(amount = 60.0) } }
        sync().getOrThrow()
        assertEquals(60.0, rows().single().shown.amount)
        assertEquals(60.0, server.fieldsOf("trip", serverId)!!.amount)
        assertEquals(emptyList(), entries())
    }

    @Test
    fun `what is changed twice is compared with what there was at first`() = runTest {
        val (id, serverId) = shared()
        edit(id) { it.copy(amount = 50.0) }
        edit(id) { it.copy(amount = 60.0) }
        sync().getOrThrow()
        assertEquals(60.0, server.fieldsOf("trip", serverId)!!.amount, "nobody else touched it")
        edit(id) { it.copy(amount = 70.0) }
        server.change("trip", serverId) { it.copy(amount = 50.0) }
        edit(id) { it.copy(amount = 80.0) }
        later()
        sync().getOrThrow()
        assertEquals(EntryState.CLASH, entries().single().state)
    }

    @Test
    fun `leaving it as it was sends nothing`() = runTest {
        val (id, _) = shared()
        edit(id) { it.copy(amount = 50.0) }
        edit(id) { it.copy(amount = 30.0) }
        assertEquals(emptyList(), entries())
        assertNull(rows().single().changed)
    }

    @Test
    fun `leaving it as it was while the change goes up is a change too`() = runTest {
        val (id, serverId) = shared()
        edit(id) { it.copy(amount = 50.0) }
        server.afterNext("edit") { edit(id) { it.copy(amount = 30.0) } }
        sync().getOrThrow()
        assertEquals(30.0, server.fieldsOf("trip", serverId)!!.amount)
        assertEquals(30.0 to emptyList(), rows().single().shown.amount to entries())
    }

    @Test
    fun `leaving it as it was after a change without an answer is a change too`() = runTest {
        // The server may have the 50, and it would come back as if someone else had written it.
        val (id, serverId) = shared()
        edit(id) { it.copy(categoryId = 5) }
        server.afterNext("edit") { throw NoAnswerException() }
        sync()
        edit(id) { it.copy(categoryId = 0) }
        later()
        sync().getOrThrow()
        assertEquals(0, server.fieldsOf("trip", serverId)!!.categoryId)

        edit(id) { it.copy(amount = 50.0) }
        server.afterNext("edit") { throw NoAnswerException() }
        sync()
        edit(id) { it.copy(amount = 30.0) }
        later()
        sync()
        assertEquals(30.0, rows().single().shown.amount, "it is money: at most it is asked")
    }

    @Test
    fun `putting it back after moving it to the bin without an answer is not lost`() = runTest {
        val (id, serverId) = shared()
        moveToBin(id)
        server.afterNext("edit") { throw NoAnswerException() }
        sync()
        store.write(account) { takeOutOfBin(bill(id)!!) }
        later()
        sync().getOrThrow()
        assertEquals(0, server.fieldsOf("trip", serverId)?.deleted)
        assertEquals(listOf("Dinner"), names())
    }

    /** Two expenses that are waiting, and what the others do while the first one goes up. */
    private suspend fun whileTheFirstGoesUp(othersDo: suspend (secondServerId: Long) -> Unit): Long {
        val (first, _) = shared()
        val (second, secondServerId) = shared(dinner.copy(what = "Taxi", timestamp = 9))
        edit(first) { it.copy(amount = 50.0) }
        edit(second) { it.copy(amount = 60.0) }
        later()
        server.afterNext("edit") { othersDo(secondServerId) }
        return secondServerId
    }

    @Test
    fun `what someone changed while others were going up is not overwritten`() = runTest {
        val serverId = whileTheFirstGoesUp { id ->
            later(10)
            server.change("trip", id) { it.copy(amount = 40.0) }
        }
        sync().getOrThrow()
        assertEquals(40.0, server.fieldsOf("trip", serverId)!!.amount)
        assertEquals(EntryState.CLASH, entries().single().state)
    }

    @Test
    fun `what someone erased while others were going up is asked`() = runTest {
        val serverId = whileTheFirstGoesUp { id ->
            later(10)
            server.erase("trip", id)
        }
        sync().getOrThrow()
        assertNull(server.fieldsOf("trip", serverId))
        assertEquals(EntryState.ERASED, entries().single().state)
    }

    @Test
    fun `a moment after the download it is not looked at again`() = runTest {
        val serverId = whileTheFirstGoesUp { later(2) }
        server.calls.clear()
        sync().getOrThrow()
        assertEquals(60.0, server.fieldsOf("trip", serverId)!!.amount)
        assertTrue(server.calls.none { it.startsWith("bill ") }, server.calls.toString())
    }

    @Test
    fun `a project goes up before the next one is downloaded`() = runTest {
        server.addProject("flat", CospendMember(5, "Lena"))
        val rentId = server.add("flat", dinner.copy(what = "Rent", payer = 5, payedFor = "5"))
        val (id, _) = shared()
        val rent = rows("flat").single()
        edit(id) { it.copy(amount = 50.0) }
        edit(rent.id) { it.copy(amount = 500.0) }
        later()
        // While the other one was being looked at they changed this one.
        server.afterNext("edit") { server.change("flat", rentId) { it.copy(amount = 450.0) } }
        server.calls.clear()
        sync().getOrThrow()
        val first = server.calls.indexOfFirst { it.startsWith("edit") }
        assertTrue(first < server.calls.indexOfLast { it.startsWith("bills flat") }, server.calls.toString())
        assertEquals(450.0, server.fieldsOf("flat", rentId)!!.amount)
    }

    @Test
    fun `an expense nobody can edit any more is not sent`() = runTest {
        val (id, serverId) = shared()
        edit(id) { it.copy(amount = 50.0) }
        server.setInfo("trip") { it.copy(accessLevel = 1) }
        later()
        sync().getOrThrow()
        assertEquals(EntryState.NOT_ALLOWED, entries().single().state)
        assertEquals(30.0, server.fieldsOf("trip", serverId)!!.amount)
    }

    @Test
    fun `an edit that always fails ends up in front of the user`() = runTest {
        val (id, _) = shared()
        edit(id) { it.copy(amount = 50.0) }
        repeat(5) {
            assertEquals(EntryState.QUEUED, entries().single().state)
            server.beforeNext("edit") { throw HttpException(500, "") }
            later()
            sync()
        }
        assertEquals(EntryState.STUCK, entries().single().state)
    }

    // ==================== The bin ====================

    @Test
    fun `moving to the bin is never a deletion`() = runTest {
        val (id, serverId) = shared()
        moveToBin(id)
        server.afterNext("edit") { throw NoAnswerException() }
        sync()
        later()
        sync().getOrThrow()
        assertEquals(1, server.fieldsOf("trip", serverId)?.deleted, "it is still there to be put back")
        assertTrue(server.calls.none { it.startsWith("delete") })
        assertEquals(emptyList(), entries())
    }

    @Test
    fun `putting it back before going up leaves nothing to do`() = runTest {
        val (id, _) = shared()
        moveToBin(id)
        store.write(account) { takeOutOfBin(bill(id)!!) }
        assertEquals(emptyList(), entries())
        assertEquals(listOf("Dinner"), names())
    }

    @Test
    fun `one of the bin is put back`() = runTest {
        val (id, serverId) = shared()
        moveToBin(id)
        sync().getOrThrow()
        later()
        store.write(account) { takeOutOfBin(bill(id)!!) }
        sync().getOrThrow()
        assertEquals(0, server.fieldsOf("trip", serverId)?.deleted)
        assertEquals(listOf("Dinner"), names())
    }

    @Test
    fun `the bin has what others moved there and loses what they erased`() = runTest {
        val (id, serverId) = shared()
        server.moveToBin("trip", serverId)
        later()
        sync().getOrThrow()
        engine.pullBin(account, "trip").getOrThrow()
        assertEquals(1, rows().single().shown.deleted)

        server.erase("trip", serverId)
        engine.pullBin(account, "trip").getOrThrow()
        assertEquals(emptyList(), rows())
        assertFalse(rows().any { it.id == id })
    }

    @Test
    fun `what someone moved to the bin is not changed without asking`() = runTest {
        val (id, serverId) = shared()
        edit(id) { it.copy(amount = 50.0) }
        server.moveToBin("trip", serverId)
        later()
        sync().getOrThrow()
        assertEquals(30.0, server.fieldsOf("trip", serverId)!!.amount, "the server would take it and say nothing")
        assertEquals(EntryState.IN_BIN, entries().single().state)
        assertEquals(emptyList(), names())

        later()
        sync().getOrThrow()
        assertEquals(EntryState.IN_BIN, entries().single().state, "it goes on waiting")
        assertEquals(30.0, server.fieldsOf("trip", serverId)!!.amount)
    }

    @Test
    fun `it goes on waiting if they change it in the bin`() = runTest {
        val (id, serverId) = shared()
        edit(id) { it.copy(amount = 50.0) }
        server.moveToBin("trip", serverId)
        later()
        sync().getOrThrow()
        server.change("trip", serverId) { it.copy(comment = "twice") }
        later()
        sync().getOrThrow()
        assertEquals(EntryState.IN_BIN, entries().single().state)
        assertEquals(30.0, server.fieldsOf("trip", serverId)!!.amount)
    }

    @Test
    fun `if they put it back what was waiting goes up`() = runTest {
        val (id, serverId) = shared()
        edit(id) { it.copy(categoryId = 5) }
        server.moveToBin("trip", serverId)
        later()
        sync().getOrThrow()
        server.change("trip", serverId) { it.copy(deleted = 0) }
        later()
        sync().getOrThrow()
        assertEquals(5, server.fieldsOf("trip", serverId)!!.categoryId)
        assertEquals(emptyList(), entries())
    }

    @Test
    fun `what someone erased waits with everything the user wrote`() = runTest {
        val (id, serverId) = shared()
        edit(id) { it.copy(amount = 50.0) }
        server.erase("trip", serverId)
        later()
        sync().getOrThrow()
        val entry = entries().single()
        assertEquals(EntryState.ERASED, entry.state)
        assertEquals(dinner.copy(amount = 50.0), entry.fields.toBillFields())
        assertEquals(0, server.billsOf("trip").size, "it is not made again without asking")
        later()
        sync().getOrThrow()
        assertEquals(EntryState.ERASED, entries().single().state)
    }

    @Test
    fun `one that is erased while it is being sent is found out`() = runTest {
        val (id, serverId) = shared()
        edit(id) { it.copy(amount = 50.0) }
        server.beforeNext("edit") { server.erase("trip", serverId) }
        sync().getOrThrow()
        assertEquals(EntryState.ERASED, entries().single().state)
    }

    @Test
    fun `moving to the bin what someone erased asks nothing`() = runTest {
        val (id, serverId) = shared()
        moveToBin(id)
        server.erase("trip", serverId)
        later()
        sync().getOrThrow()
        assertEquals(emptyList(), entries())
        assertEquals(emptyList(), rows())
    }

    @Test
    fun `a project that forbids deleting is respected`() = runTest {
        val (id, serverId) = shared()
        moveToBin(id)
        server.setInfo("trip") { it.copy(isDeletionDisabled = true) }
        later()
        sync().getOrThrow()
        assertEquals(0, server.fieldsOf("trip", serverId)!!.deleted, "the server would let it through")
        assertEquals(EntryState.NOT_ALLOWED, entries().single().state)
    }

    // ==================== Permissions ====================

    @Test
    fun `a project that is taken away goes with its expenses`() = runTest {
        shared()
        server.notAllowed += "trip"
        sync().getOrThrow()
        assertNull(project())
        assertEquals(emptyList(), rows())
    }

    @Test
    fun `a project that cannot be read is not one that is taken away`() = runTest {
        shared()
        server.unreadable += "trip"
        sync().getOrThrow()
        assertEquals(listOf("Dinner"), names())
        assertFalse(project()!!.isGone)
    }

    @Test
    fun `a project that is taken away stays while it has something of the user`() = runTest {
        shared()
        add(dinner.copy(what = "Taxi", timestamp = 5))
        server.notAllowed += "trip"
        sync().getOrThrow()
        assertTrue(project()!!.isGone)
        assertEquals(listOf("Taxi"), entries().map { it.fields.toBillFields().what })
        assertTrue(engine.push(account).isSuccess, "and it is not asked for again")

        server.notAllowed.clear()
        sync().getOrThrow()
        assertFalse(project()!!.isGone)
        assertEquals(2, server.billsOf("trip").size)
    }

    @Test
    fun `losing the project in the middle of a sync is not an error`() = runTest {
        shared()
        server.add("trip", dinner.copy(what = "Taxi"))
        server.beforeNext("bills trip") { server.notAllowed += "trip" }
        sync().getOrThrow()
        assertNull(project())
        assertTrue("user" in server.calls, "it makes sure that it is not the session")
    }

    @Test
    fun `a server without Cospend does not take the projects away`() = runTest {
        // Off after an update of the server: what the user wrote waits, and it is not theirs to throw away.
        shared()
        val id = add(dinner.copy(what = "Taxi", timestamp = 5))
        listOf(404, 503).forEach { status ->
            later()
            server.beforeNext("bills trip") { throw HttpException(status, "") }
            assertEquals(status, assertIs<HttpException>(engine.push(account).exceptionOrNull()).statusCode)
            assertFalse(project()!!.isGone, "with $status")
            assertEquals(EntryState.QUEUED, entries().single { it.billId == id }.state)
        }
        assertEquals(1, engine.push(account).getOrThrow(), "it goes up as soon as it is back")
    }

    @Test
    fun `an expired session does not take anything away`() = runTest {
        shared()
        val id = add(dinner.copy(what = "Taxi", timestamp = 5))
        server.isSessionValid = false
        assertIs<HttpException>(sync().exceptionOrNull())
        assertIs<HttpException>(engine.push(account).exceptionOrNull())
        assertEquals(listOf("Dinner", "Taxi"), names())
        assertEquals(EntryState.QUEUED, entries().single { it.billId == id }.state)
    }

    @Test
    fun `a session that expires while sending does not blame the expense`() = runTest {
        shared()
        add(dinner.copy(what = "Taxi", timestamp = 5))
        server.beforeNext("create") { server.isSessionValid = false }
        assertTrue(sync().isFailure)
        assertFalse(entries().single().state.needsUser)
    }

    // ==================== Balances ====================

    /** What the server says has to come out on its own, without correcting anything. */
    private suspend fun assertNothingToCorrect() = assertEquals(emptyMap(), project()!!.corrections)

    @Test
    fun `the balances come out like the ones of the server`() = runTest {
        shared()
        shared(dinner.copy(amount = 11.11, payer = 2, payedFor = "1", timestamp = 9))
        assertNothingToCorrect()
        assertFalse(project()!!.onlyPast)
    }

    @Test
    fun `what is waiting to go up is not taken for a difference`() = runTest {
        val (id, _) = shared()
        add(dinner.copy(amount = 500.0, timestamp = 9))
        edit(id) { it.copy(amount = 7.0) }
        server.beforeNext("create") { throw NoAnswerException() }
        server.add("trip", dinner.copy(what = "Taxi"))
        later()
        sync()
        assertNothingToCorrect()
    }

    @Test
    fun `an expense that arrives between two questions is not taken for a difference`() = runTest {
        shared()
        server.add("trip", dinner.copy(what = "Taxi", amount = 10.0, timestamp = 9))
        later()
        server.afterNext("projects") {
            server.clock += 1
            server.add("trip", dinner.copy(what = "Hotel", amount = 80.0, timestamp = 10))
        }
        sync().getOrThrow()
        assertEquals(listOf("Dinner", "Hotel", "Taxi"), names())
        assertNothingToCorrect()
        later()
        sync().getOrThrow()
        assertNothingToCorrect()
    }

    @Test
    fun `a server that leaves out the expenses to come is found out`() = runTest {
        server.countsOnlyPast = true
        shared()
        shared(dinner.copy(what = "Hotel", amount = 100.0, timestamp = server.clock + 1_000_000))
        assertTrue(project()!!.onlyPast)
        assertNothingToCorrect()
    }

    @Test
    fun `a balance that cannot be explained is the one of the server`() = runTest {
        shared()
        // The members can weigh something else since, and it does not change the date of the project.
        server.setInfo("trip") { info -> info.copy(members = info.members.map { it.copy(weight = it.id.toDouble()) }) }
        sync().getOrThrow()
        assertNothingToCorrect()
        assertEquals(2.0, project()!!.info.members.last().weight)
    }

    // ==================== Session ====================

    @Test
    fun `closing the session in the middle leaves nothing behind`() = runTest {
        server.add("trip", dinner)
        server.afterNext("bills trip") { store.clear() }
        assertIs<SessionClosedException>(sync().exceptionOrNull())
        assertEquals(emptyList(), store.observeProjects(account).first())
        assertEquals(emptyList(), store.observeBills(account).first())
    }

    @Test
    fun `uploading does not ask for everything`() = runTest {
        server.addProject("flat", CospendMember(5, "Lena"))
        sync().getOrThrow()
        server.calls.clear()
        engine.push(account).getOrThrow()
        assertEquals(emptyList(), server.calls, "there is nothing to upload")
        add()
        assertEquals(1, engine.push(account).getOrThrow())
        assertTrue(server.calls.none { it == "projects" || "flat" in it }, server.calls.toString())
        assertNothingToCorrect()
    }
}
