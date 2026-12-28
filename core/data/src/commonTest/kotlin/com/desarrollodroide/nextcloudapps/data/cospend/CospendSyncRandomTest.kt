package com.desarrollodroide.nextcloudapps.data.cospend

import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.cospend.CospendAnswer
import com.desarrollodroide.nextcloudapps.model.cospend.CospendMember
import com.desarrollodroide.nextcloudapps.network.api.UnreadableAnswerException
import com.desarrollodroide.nextcloudapps.network.api.cospend.CospendBillFields
import com.desarrollodroide.nextcloudapps.network.api.cospend.CospendRefusedException
import kotlinx.coroutines.test.runTest
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

/**
 * Anything in any order, with a connection and a server that fail at any point. A failure says its seed, which repeats
 * it.
 */
class CospendSyncRandomTest {

    /** How many times each thing has really happened: what never does proves nothing. */
    private val seen = mutableMapOf<String, Int>()

    private fun saw(what: String) { seen[what] = (seen[what] ?: 0) + 1 }

    private inner class World(seed: Int, val hasOthers: Boolean) {
        val random = Random(seed)
        val server = FakeCospendServer()
        val store = FakeCospendStore()
        val engine = CospendSyncEngine(server, store, now = { server.clock * 1000 })
        val answers = CospendAnswers(store)
        val log = mutableListOf<String>()
        var made = 0

        /** The ones that someone deleted for good or the user let go: they can be missing. */
        val lettingGo = mutableSetOf<String>()

        /** The ones that have been deleted for good at some time, also if the user could not know it. */
        val deleted = mutableSetOf<String>()
        var isEmptying = false

        /** What the user is deleting for good right now. */
        val mayErase = mutableSetOf<String>()

        /** What the user last left of each of the expenses that they have not deleted for good. */
        val left = mutableMapOf<String, CospendBillFields>()

        suspend fun rows() = store.write(ACCOUNT) { bills("trip") }
        suspend fun entries() = store.write(ACCOUNT) { entries() }

        /** Each one in its own second, unless it says another one. */
        fun fields(name: String, timestamp: Long = 1_700_000_000L + made * 100) = CospendBillFields(
            what = name, amount = random.nextInt(1, 5) * 10.0, payer = random.nextLong(1, 4),
            payedFor = listOf("1", "1,2", "1,2,3").random(random), timestamp = timestamp
        )

        fun other(fields: CospendBillFields): CospendBillFields = when (random.nextInt(5)) {
            0 -> fields.copy(amount = random.nextInt(1, 5) * 10.0)
            1 -> fields.copy(payer = random.nextLong(1, 4))
            2 -> fields.copy(comment = "c${random.nextInt(3)}")
            3 -> fields.copy(categoryId = random.nextLong(3))
            else -> fields.copy(payedFor = listOf("1", "1,2", "1,2,3").random(random))
        }

        // ==================== The user ====================

        /** What is only written on the device, which they can do at any moment. */
        suspend fun userWrites() {
            // As the app does, which has no buttons for the rest.
            if (store.write(ACCOUNT) { project("trip") }?.isGone != false) return
            val erased = entries().filter { it.state == EntryState.ERASED }.map { it.billId }.toSet()
            val visible = rows().filter { it.id !in erased }
            val outOfBin = visible.filter { it.shown.deleted == 0 }.randomOrNull(random)
            when (random.nextInt(6)) {
                0, 1 -> "mine${made++}".let { name ->
                    log += "add $name"
                    // Sometimes in the same second as one that is in view.
                    val same = visible.randomOrNull(random)?.shown?.timestamp.takeIf { random.nextInt(3) == 0 }
                    val fields = if (same == null) fields(name) else fields(name, same)
                    store.write(ACCOUNT) { left[name] = bill(addBill("trip", fields))!!.shown }
                }
                2, 3 -> outOfBin?.let { row ->
                    val fields = changesBetween(row.shown, other(row.shown))
                    val name = row.shown.what
                    log += "edit $name: $fields"
                    store.write(ACCOUNT) {
                        changeBill(bill(row.id)!!, fields, row.shown.toJson().only(fields.keys))
                    }
                    left[name]?.let { left[name] = it.with(fields) }
                }
                4 -> outOfBin?.let { row ->
                    log += "bin ${row.shown.what}"
                    // With what the server has not taken left out. A new one that it has not taken has no bin to go to.
                    val binned = store.write(ACCOUNT) {
                        binBill(bill(row.id)!!)
                        bill(row.id)?.shown
                    }
                    if (binned != null) left[binned.what] = binned
                    // What the server does not have any more is not made again to move it to the bin.
                    if (binned == null || binned.what in deleted) letGo(row.shown.what)
                }
                else -> visible.filter { it.shown.deleted == 1 }.randomOrNull(random)?.let { userPutsBack(it) }
            }
        }

        private suspend fun userPutsBack(row: BillRow) {
            val name = row.shown.what
            log += "put back $name"
            val (now, isChange) = store.write(ACCOUNT) {
                takeOutOfBin(bill(row.id)!!)
                bill(row.id)!!.shown to entriesOf(row.id).isNotEmpty()
            }
            // Moved there and back before going up is nothing: if someone deleted it meanwhile, it is gone.
            if (name in lettingGo && !isChange) return
            left[name] = now
            lettingGo -= name
        }

        private fun letGo(name: String) {
            lettingGo += name
            left -= name
        }

        /** What is done at once on the server, and cannot be undone. */
        suspend fun userDeletes() {
            if (store.write(ACCOUNT) { project("trip") }?.isGone != false) return
            val binned = rows().filter { it.shown.deleted == 1 }
            if (random.nextInt(3) == 0) {
                val row = binned.randomOrNull(random) ?: return
                log += "delete ${row.shown.what}"
                mayErase += row.shown.what
                if (engine.deleteForGood(ACCOUNT, "trip", row.id).isSuccess) saw("deleted for good")
            } else {
                val row = binned.randomOrNull(random)
                val isErased = entries().any { it.billId == row?.id && it.state == EntryState.ERASED }
                if (row != null && !isErased && random.nextBoolean()) userPutsBack(row)
                log += "empty the bin"
                val putBack = rows().filter { it.shown.deleted == 0 && it.changed != null }.map { it.shown.what }
                val inBin = rows().filter { it.shown.deleted == 1 }.map { it.shown.what }
                val inBinThere = there().values.filter { it.deleted == 1 }.map { it.what }
                mayErase += inBin + inBinThere - putBack.toSet()
                isEmptying = true
                if (engine.emptyBin(ACCOUNT, "trip").isSuccess) {
                    saw("emptied")
                    if (putBack.any { it in inBinThere }) saw("emptied with something put back")
                }
            }
            isEmptying = false
            // Only what the server has really deleted can be missing, and only if it is what the user asked for.
            deleted += server.erasedByUser
            // One that was put back while the request was on its way has to come back.
            val putBack = rows().filter { it.shown.deleted == 0 && it.changed != null }.map { it.shown.what }
            server.erasedByUser.filter { it in mayErase && it !in putBack }.forEach(::letGo)
            server.erasedByUser.clear()
            mayErase.clear()
        }

        // ==================== The others ====================

        fun othersDo() {
            val bills = server.projects.getValue("trip").bills
            val id = bills.keys.randomOrNull(random)
            when (random.nextInt(6)) {
                0, 1 -> "theirs${made++}".let { name ->
                    log += "others add $name"
                    server.add("trip", fields(name))
                }
                2, 3 -> id?.let {
                    log += "others edit ${bills[id]!!.fields.what}"
                    server.change("trip", id) { fields -> other(fields) }
                }
                4 -> id?.let {
                    val name = bills[id]!!.fields.what
                    log += "others bin $name"
                    server.moveToBin("trip", id)
                    // Nobody can know it in time.
                    if (isEmptying) mayErase += name
                }
                else -> id?.let {
                    val name = bills[id]!!.fields.what
                    if (bills[id]!!.fields.deleted == 1 && random.nextBoolean()) {
                        log += "others put back $name"
                        server.change("trip", id) { fields -> fields.copy(deleted = 0) }
                    } else {
                        log += "others erase $name"
                        lettingGo += name
                        deleted += name
                        server.erase("trip", id)
                    }
                }
            }
        }

        // ==================== What goes wrong ====================

        /** The next request of one kind fails, with an answer of the server or without any. */
        fun somethingFails() {
            val call = CALLS.random(random)
            val isDone = random.nextBoolean()
            val name = failuresOf(call, isDone).random(random)
            val fail: () -> Unit = {
                log += "($name in $call)"
                saw("$name in $call")
                throw failureOf(name)
            }
            log += "$name ${if (isDone) "after" else "before"} the next $call"
            if (isDone) server.afterNext(call) { fail() } else server.beforeNext(call) { fail() }
        }

        /** The ones that make sense: with some of them the server says that it has not done it. */
        private fun failuresOf(call: String, isDone: Boolean): List<String> = when {
            isDone -> FAILURES - setOf("400", "401", "404", "429")
            call in WRITES -> FAILURES
            // That is how it says that there is no such expense.
            call == "bill " -> FAILURES - setOf("400", "404")
            else -> FAILURES - "400"
        }

        private fun failureOf(name: String): Exception = when (name) {
            "400" -> CospendRefusedException(null)
            "no answer" -> NoAnswerException()
            "a page" -> UnreadableAnswerException(NoAnswerException())
            else -> HttpException(name.toInt(), name)
        }

        /** Something happens with a request on its way. */
        fun somethingInTheMiddle() {
            val call = CALLS.random(random)
            val isUser = !hasOthers || random.nextBoolean()
            val act: suspend () -> Unit = {
                log += "(during $call)"
                server.clock += random.nextInt(0, 12)
                if (isUser) userWrites() else othersDo()
                saw("something during $call")
            }
            if (random.nextBoolean()) server.beforeNext(call, act) else server.afterNext(call, act)
        }

        suspend fun answerAll() {
            entries().filter { it.state.needsUser }.forEach { entry ->
                val name = rows().firstOrNull { it.id == entry.billId }?.shown?.what.orEmpty()
                val answer = when (entry.state) {
                    EntryState.CLASH -> listOf(CospendAnswer.MINE, CospendAnswer.SERVER)
                    EntryState.IN_BIN -> listOf(CospendAnswer.PUT_BACK, CospendAnswer.DISCARD)
                    EntryState.ERASED -> listOf(CospendAnswer.ADD_AGAIN, CospendAnswer.DISCARD)
                    else -> listOf(CospendAnswer.RETRY)
                }.let { if (hasOthers) it.random(random) else it.first() }
                saw(entry.state.name)
                log += "answer $name ${entry.state}: $answer"
                if (entry.state == EntryState.ERASED && answer == CospendAnswer.DISCARD) letGo(name)
                answers.answer(ACCOUNT, entry.seq, answer)
            }
        }

        suspend fun play(steps: Int) {
            server.addProject(
                "trip", CospendMember(1, "Ana"), CospendMember(2, "Beto", weight = 2.0),
                CospendMember(3, "Lena", weight = 0.0)
            )
            engine.sync(ACCOUNT).getOrThrow()
            repeat(steps) {
                when (random.nextInt(13)) {
                    0, 1, 2 -> userWrites()
                    3 -> if (random.nextInt(3) == 0) userDeletes()
                    4, 5 -> if (hasOthers) othersDo()
                    6, 7 -> somethingFails()
                    8 -> somethingInTheMiddle()
                    9 -> server.clock += random.nextInt(0, 200)
                    10 -> if (random.nextInt(3) == 0) answerAll()
                    11 -> { log += "push"; engine.push(ACCOUNT) }
                    else -> { log += "sync"; engine.sync(ACCOUNT) }
                }
                // Never twice in front of the user, not even for a moment.
                val names = rows().map { it.shown.what }
                assertEquals(names.distinct(), names, "shown twice")
                val written = left.filterKeys { it in names }
                if (!hasOthers) assertEquals(written, shownOf(left.keys), "it is not what they wrote")
            }
            // The connection comes back and the user answers everything.
            server.calm()
            repeat(12) {
                server.clock += 200
                engine.sync(ACCOUNT)
                answerAll()
            }
            server.clock += 200
            engine.sync(ACCOUNT).getOrThrow()
            engine.pullBin(ACCOUNT, "trip").getOrThrow()
        }

        private suspend fun shownOf(names: Set<String>) =
            rows().map { it.shown }.filter { it.what in names }.associateBy { it.what }

        fun there() = server.projects.getValue("trip").bills.mapValues { it.value.fields }

        suspend fun check() {
            assertEquals(emptyList(), entries(), "nothing is left waiting")
            val names = there().values.map { it.what }
            assertEquals(names.distinct().sorted(), names.sorted(), "every expense once")
            assertEquals(there(), rows().associate { it.serverId!! to it.shown }, "both sides say the same")
            val mine = (0 until made).map { "mine$it" }.filter { "add $it" in log }
            val missing = mine.filter { it !in names && it !in lettingGo }
            assertEquals(emptyList(), missing, "nothing is lost")
            assertTrue(store.write(ACCOUNT) { project("trip") }!!.corrections.isEmpty(), "the balances are the same")
        }
    }

    /** Of the seeds that fail it tells the one with the shortest story, which is the easiest to follow. */
    private suspend fun forEverySeed(hasOthers: Boolean, alsoCheck: suspend World.() -> Unit = {}) {
        val failures = mutableListOf<String>()
        repeat(SEEDS) { seed ->
            val world = World(seed, hasOthers)
            try {
                world.play(steps = 60)
                world.check()
                world.alsoCheck()
            } catch (e: Throwable) {
                failures += "seed $seed: ${e.message}\n${world.log.joinToString("\n")}"
            }
        }
        if (failures.isEmpty()) return
        val kinds = failures.groupingBy { it.substringAfter(": ").substringBefore(" expected") }.eachCount()
        throw AssertionError("${failures.size} fail: $kinds\n${failures.minBy { it.length }}")
    }

    /** That each of [things] has happened enough times to say something about it. */
    private fun assertSeen(things: List<String>) =
        assertEquals(emptyMap(), things.associateWith { seen[it] ?: 0 }.filterValues { it < ENOUGH }, "hardly happens")

    @Test
    fun `whatever happens both sides end up the same`() = runTest(timeout = 10.minutes) {
        forEverySeed(hasOthers = true)
        val failures = FAILURES.flatMap { name -> listOf("create", "edit").map { "$name in $it" } }
        val questions = listOf("CLASH", "IN_BIN", "ERASED", "REFUSED", "NOT_ALLOWED")
        assertSeen(failures + EVENTS + questions + "401 in bills" + "404 in bills" + "429 in bills")
    }

    @Test
    fun `with nobody else the server ends up exactly as the user left it`() = runTest(timeout = 10.minutes) {
        forEverySeed(hasOthers = false) {
            val onServer = there().values.filter { it.what in left }.associateBy { it.what }
            assertEquals<Map<String, CospendBillFields>>(left, onServer, "as it was left")
        }
        assertSeen(EVENTS)
    }

    private companion object {
        const val ACCOUNT = "me@server"
        const val SEEDS = 400
        const val ENOUGH = 10

        val CALLS = listOf(
            "projects", "bills", "bills", "bill ", "create", "create", "create", "edit", "edit", "edit", "project ",
            "bin", "delete", "empty"
        )
        val WRITES = setOf("create", "edit", "delete", "empty")
        val FAILURES = listOf("400", "401", "404", "429", "500", "503", "a page", "no answer")

        val EVENTS = listOf(
            "emptied", "emptied with something put back", "deleted for good", "something during create",
            "something during edit"
        )
    }
}
