package com.desarrollodroide.nextcloudapps.data.cospend

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.common.utils.suspendRunCatching
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.cospend.CospendAccess
import com.desarrollodroide.nextcloudapps.model.cospend.balancesOf
import com.desarrollodroide.nextcloudapps.model.text.NotPossibleException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.network.api.UnreadableAnswerException
import com.desarrollodroide.nextcloudapps.network.api.cospend.CospendApi
import com.desarrollodroide.nextcloudapps.network.api.cospend.CospendBillAnswer
import com.desarrollodroide.nextcloudapps.network.api.cospend.CospendBillRow
import com.desarrollodroide.nextcloudapps.network.api.cospend.CospendProjectInfo
import com.desarrollodroide.nextcloudapps.network.api.cospend.CospendRefusedException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlin.math.abs
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * Keeps the expenses of this device and the ones of the server the same.
 *
 * Cospend does nothing to help with it: a new expense has no id until the server gives it one, so sending it twice
 * makes two, and an edit overwrites whatever is there without saying so. That is why:
 *
 * - It downloads **before** uploading, one project after another. What the user changed is compared with what the
 *   server has now, and what would overwrite the work of someone else is asked.
 * - A new expense is marked as sent before it goes. If there is no answer it is looked for among the ones that come
 *   from the server, and it only goes again if it is not there after a while.
 */
internal class CospendSyncEngine(
    private val api: CospendApi,
    private val store: CospendStore,
    private val now: () -> Long = ::currentMillis,
) {
    private val logger = Logger.withTag("CospendSyncEngine")
    private val mutex = Mutex()

    /** Downloads everything and uploads what is waiting. Returns how many changes the server took. */
    suspend fun sync(accountId: String): Result<Int> = running {
        val problems = Problems()
        val sent = pullProjects(accountId).sumOf { syncProject(accountId, it, problems) }
        problems.throwFirst()
        sent
    }

    /** Uploads what is waiting, only asking for the projects it is in. */
    suspend fun push(accountId: String): Result<Int> = running {
        val problems = Problems()
        val projects = write(accountId) { sendable().map { it.projectId }.distinct() }
        val sent = projects.sumOf { syncProject(accountId, it, problems) }
        problems.throwFirst()
        sent
    }

    /**
     * Downloads the expenses of a project, if they have changed, and uploads what is waiting in it. The next project
     * waits: the less time between the two, the less anyone can change meanwhile.
     */
    private suspend fun syncProject(accountId: String, projectId: String, problems: Problems): Int {
        val startedAt = now()
        val unreadable = problems.inside {
            if (needsBills(accountId, projectId)) pullBills(accountId, projectId) else emptySet()
        }
        // To one that could not be looked at nothing is sent: it could be there already.
        return if (unreadable == null) 0 else upload(accountId, projectId, Look(startedAt, unreadable), problems)
    }

    /** What is only on this device goes up first, for what is done at once on the server. */
    private suspend fun uploadFirst(accountId: String, projectId: String) {
        if (write(accountId) { sendable() }.none { it.projectId == projectId }) return
        val problems = Problems()
        syncProject(accountId, projectId, problems)
        problems.throwFirst()
    }

    /** The expenses in the bin of a project. The server does not say when it changes, so they are all asked for. */
    suspend fun pullBin(accountId: String, projectId: String): Result<Unit> = running {
        val page = api.bills(projectId, inBin = true)
        write(accountId) {
            if (project(projectId) == null) return@write
            putFromServer(projectId, page.bills)
            // Put back or deleted for good somewhere else. The ones that were put back come with the others.
            bills(projectId)
                .filter { it.server?.deleted == 1 && it.serverId !in page.allIds && entriesOf(it.id).isEmpty() }
                .forEach { removeBill(it.id) }
        }
    }

    /**
     * Deletes for good an expense of the bin.
     *
     * The server deletes one that is in the bin, and moves to the bin one that is not: so it is looked at first, in
     * case someone has put it back.
     */
    suspend fun deleteForGood(accountId: String, projectId: String, billId: Long): Result<Unit> = running {
        val isLeft = write(accountId) { bill(billId) }?.let { isInBinOfServer(accountId, it) } ?: return@running
        if (!isLeft) throw NotPossibleException(UiMessage.EXPENSE_NOT_IN_BIN)
        val serverId = write(accountId) { bill(billId) }?.serverId ?: return@running
        allowed { api.deleteBill(projectId, serverId) }
        // If it was put back meanwhile it is not thrown away: the user says whether to add it again.
        write(accountId) { bill(billId)?.let { billIsErased(it) } }
    }

    /** Whether it can be deleted for good. Null if there is nothing left to delete. */
    private suspend fun isInBinOfServer(accountId: String, bill: BillRow): Boolean? {
        // What is only here goes up first: to the server it can still be out of the bin, or not exist.
        if (write(accountId) { entriesOf(bill.id).isNotEmpty() }) uploadFirst(accountId, bill.projectId)
        val latest = write(accountId) { bill(bill.id) } ?: return null
        val serverId = latest.serverId ?: return false
        return when (val there = allowed { api.bill(bill.projectId, serverId) }) {
            is CospendBillAnswer.There -> {
                write(accountId) { serverSays(latest, there.row.fields) }
                there.row.fields.deleted == 1
            }
            CospendBillAnswer.Gone -> null.also { write(accountId) { removeBill(bill.id) } }
            // With what it says, it could be out of the bin.
            CospendBillAnswer.Unreadable -> throw cannotRead(serverId)
        }
    }

    /**
     * Deletes for good everything there is in the bin of the server, which cannot be told what: so not if it has
     * something that the user does not see in it. One that has just been put back is still there until the change goes
     * up, and another one may be on its way to it.
     */
    suspend fun emptyBin(accountId: String, projectId: String): Result<Unit> {
        // Before waiting for a sync that is going on: until it ends the user can move something else there.
        val seen = suspendRunCatching {
            store.write(accountId) { bills(projectId).filter { it.shown.deleted == 1 }.map { it.id }.toSet() }
        }.getOrElse { return Result.failure(it) }
        return running { emptyBinWith(seen, accountId, projectId) }
    }

    private suspend fun emptyBinWith(seen: Set<Long>, accountId: String, projectId: String) {
        uploadFirst(accountId, projectId)
        val (isHere, isAsSeen) = write(accountId) {
            val isHere = project(projectId)?.isGone == false
            isHere to bills(projectId).none { it.server?.deleted == 1 && (it.id !in seen || it.shown.deleted == 0) }
        }
        // It went away meanwhile, and with it what was known of its bin.
        if (!isHere) throw NotPossibleException(UiMessage.PROJECT_NOT_ALLOWED)
        if (!isAsSeen) throw NotPossibleException(UiMessage.BIN_HAS_CHANGED)
        allowed { api.emptyBin(projectId) }
        // The ones that are only in the bin here stay: they have not got there yet.
        write(accountId) {
            bills(projectId).filter { it.server?.deleted == 1 && entriesOf(it.id).isEmpty() }
                .forEach { removeBill(it.id) }
        }
    }

    // ==================== Running ====================

    /** The one of the store when this sync started. */
    private var epoch = 0

    private suspend fun <T> running(block: suspend () -> T): Result<T> = mutex.withLock {
        suspendRunCatching {
            epoch = store.epoch
            // Reading and writing thousands of rows is not for the thread of the screen.
            withContext(Dispatchers.Default) { block() }
        }.onFailure { logger.w(it) { "Sync interrupted" } }
    }

    /** The session can be closed while an answer is on its way. Its data would come back after being deleted. */
    private suspend fun <T> write(accountId: String, block: suspend CospendTx.() -> T): T = store.write(accountId) {
        if (store.epoch != epoch) throw SessionClosedException()
        block()
    }

    /**
     * A project or an expense that the server fails with does not stop the others. Not having a connection or a session
     * does, and so does a server that asks for time: insisting with the next one would only make it worse.
     */
    private class Problems {
        private var first: Exception? = null

        suspend fun <T> inside(block: suspend () -> T): T? = try {
            block()
        } catch (e: HttpException) {
            if (e.statusCode in STOP) throw e
            left(e)
        } catch (e: CospendRefusedException) {
            left(e)
        } catch (e: UnreadableAnswerException) {
            left(e)
        }

        private fun left(e: Exception): Nothing? {
            if (first == null) first = e
            return null
        }

        fun throwFirst() {
            first?.let { throw it }
        }
    }

    // ==================== Download ====================

    /** Returns the ids of the projects there are now. */
    private suspend fun pullProjects(accountId: String): List<String> {
        val answer = notClosing { api.projects() }
        return write(accountId) {
            val ids = answer.projects.map { it.id }.toSet()
            answer.projects.forEach { putInfo(it) }
            projects().filter { it.id !in ids && it.id !in answer.unreadableIds }.forEach { projectIsGone(it) }
            answer.projects.map { it.id }
        }
    }

    private suspend fun CospendTx.putInfo(info: CospendProjectInfo) {
        val known = project(info.id)
        if (known != null && known.info == info && !known.isGone) return
        val row = known?.copy(info = info, isGone = false) ?: ProjectRow(info)
        // With expenses to come the two would not be of the same moment.
        putProject(if (hasAllBills(row)) corrected(row) else row)
    }

    private suspend fun CospendTx.projectIsGone(project: ProjectRow) {
        if (entries().none { it.projectId == project.id }) removeProject(project.id)
        else if (!project.isGone) putProject(project.copy(isGone = true))
    }

    /**
     * Two changes in the same second leave the same date in the project: the second one could have come after the
     * expenses were read. So they are only taken for read a while after the last change.
     */
    private fun hasAllBills(project: ProjectRow): Boolean =
        project.cursor > project.info.lastChanged + MARGIN_S && project.readLastChanged == project.info.lastChanged

    private suspend fun needsBills(accountId: String, projectId: String): Boolean = write(accountId) {
        val project = project(projectId) ?: return@write false
        !hasAllBills(project) || entries().any { it.projectId == projectId }
    }

    /**
     * Returns the expenses that are there but cannot be read, by the id of the server.
     *
     * @param info the project as the server has just given it, to save both at once.
     */
    private suspend fun pullBills(
        accountId: String,
        projectId: String,
        info: CospendProjectInfo? = null
    ): Set<Long> {
        val project = write(accountId) { project(projectId) }?.takeIf { !it.isGone } ?: return emptySet()
        val since = project.cursor.takeIf { it > 0 }?.minus(MARGIN_S)
        val answer = whileAllowed(accountId, projectId) {
            var page = api.bills(projectId, changedAfter = since)
            val known = write(accountId) { bills(projectId).filter { it.serverId != null } }
            val listed = known.filter { it.server?.deleted != 1 }.mapNotNull { it.serverId }.toSet()
            var missing = page.allIds - listed - page.bills.map { it.id }.toSet() - page.unreadableIds
            if (missing.size > MAX_ONE_BY_ONE) {
                page = api.bills(projectId)
                missing = emptySet()
            }
            // One that is not in the list any more can be in the bin or nowhere: with changes waiting, it matters.
            val changed = write(accountId) { entries().filter { it.projectId == projectId }.map { it.billId }.toSet() }
            val absent = known.filter { it.id in changed && it.serverId !in page.allIds }.mapNotNull { it.serverId }
            val asked = (missing + absent).associateWith { id -> api.bill(projectId, id) }
            Triple(page, asked, known.map { it.id }.toSet())
        } ?: return emptySet()
        val (page, asked, known) = answer
        write(accountId) {
            if (project(projectId) == null) return@write
            putFromServer(projectId, page.bills + asked.values.mapNotNull { (it as? CospendBillAnswer.There)?.row })
            val erased = asked.filterValues { it == CospendBillAnswer.Gone }.keys
            bills(projectId).filter { it.id in known && it.serverId !in page.allIds }.forEach { bill ->
                when {
                    bill.serverId in erased -> billIsErased(bill)
                    bill.server?.deleted == 1 -> Unit
                    // Changed since it was asked for: the next time it will be known where it is.
                    entriesOf(bill.id).isNotEmpty() -> Unit
                    else -> removeBill(bill.id)
                }
            }
            val current = project(projectId) ?: return@write
            val latest = info ?: current.info
            val read = current.copy(info = latest, cursor = page.timestamp, readLastChanged = latest.lastChanged)
            // An expense that changed after the project was asked for is not in its balances yet.
            val isSameMoment = page.bills.none { it.lastChanged > latest.lastChanged }
            putProject(if (isSameMoment) corrected(read) else read)
        }
        return page.unreadableIds + asked.filterValues { it == CospendBillAnswer.Unreadable }.keys
    }

    private suspend fun CospendTx.putFromServer(projectId: String, rows: List<CospendBillRow>) {
        val known = bills(projectId).filter { it.serverId != null }.associateBy { it.serverId }
        val creations = entries().filter { it.projectId == projectId && it.isCreate }.toMutableList()
        rows.forEach { row ->
            val bill = known[row.id]
            val creation = if (bill == null) creations.firstOrNull { it.isTwinOf(row) } else null
            when {
                bill != null -> if (bill.server != row.fields) serverSays(bill, row.fields)
                creation != null -> {
                    creations -= creation
                    created(creation, row.id, row.fields)
                }
                else -> putBill(BillRow(projectId = projectId, serverId = row.id, server = row.fields))
            }
        }
    }

    /**
     * It is the one that went out and had no answer: of the same second, and with the same name or the same money.
     * Someone may have changed one of the two since.
     *
     * One that is marked as never sent can be there too, if the data of this device is an old copy that was put back.
     * As it is not expected to be there, it has to be the same in everything.
     */
    private fun BillEntry.isTwinOf(row: CospendBillRow): Boolean {
        if (!isCreate || state.needsUser || row.lastChanged < sentAfter) return false
        val sent = fields.toBillFields()
        val other = row.fields
        if (sent.timestamp != other.timestamp) return false
        val isSameName = sent.what == other.what
        val isSameMoney = sent.payer == other.payer && abs(sent.amount - other.amount) < CENT
        return if (state == EntryState.SENT) (isSameName && sent.what.isNotBlank()) || isSameMoney
            else isSameName && isSameMoney && sent.payedFor == other.payedFor
    }

    /**
     * Compares the balances of the server with the ones that come out of the expenses it has confirmed.
     *
     * They are the same unless the server has been told not to count the expenses to come, which it does not say, or if
     * it does something that is not known here: then the difference is kept, because the server is right.
     */
    private suspend fun CospendTx.corrected(project: ProjectRow): ProjectRow {
        val zeroCountsAsOne = account()?.zeroCountsAsOne ?: false
        val confirmed = bills(project.id).filter { it.server?.deleted == 0 }.map { it.toBill(it.server!!) }
        val balance = project.info.balance
        fun differences(until: Long?) = balancesOf(project.info.members, confirmed, until, zeroCountsAsOne)
            .mapNotNull { (id, value) -> balance[id]?.let { id to it - value } }
            .filter { (_, difference) -> abs(difference) >= CENT }.toMap()

        val all = differences(null)
        if (all.isEmpty()) return project.copy(onlyPast = false, corrections = emptyMap())
        val past = differences(now() / 1000)
        if (past.isEmpty()) return project.copy(onlyPast = true, corrections = emptyMap())
        logger.w { "The balances of the server are not the ones of its expenses" }
        return project.copy(onlyPast = false, corrections = all)
    }

    // ==================== Upload ====================

    private suspend fun CospendTx.sendable(): List<BillEntry> = entries().sendable(projects())

    /**
     * When the expenses of a project were last asked for, by the clock of the device, and the ones that could not be
     * read, by the id of the server.
     */
    private class Look(val at: Long, val unreadable: Set<Long>)

    /**
     * Sends what is waiting in a project. Returns how many changes the server took.
     *
     * The queue is read again after each one: making an expense can leave in it that the expense goes to the bin, and
     * the user goes on meanwhile. The same change is only sent once, however it ends.
     */
    private suspend fun upload(accountId: String, projectId: String, look: Look, problems: Problems): Int {
        val tried = mutableSetOf<Pair<Long, JsonObject>>()
        var taken = 0
        while (true) {
            val next = write(accountId) { sendable() }
                .firstOrNull { it.projectId == projectId && tried.add(it.seq to it.fields) } ?: break
            if (problems.inside { send(accountId, next.seq, look) } == true) taken++
        }
        // What the server did with them, and the balances with them in.
        if (taken > 0) problems.inside { refresh(accountId, projectId) }
        return taken
    }

    private suspend fun refresh(accountId: String, projectId: String) {
        val info = whileAllowed(accountId, projectId) { api.project(projectId) } ?: return
        pullBills(accountId, projectId, info)
    }

    /**
     * True if the server took it.
     *
     * What has gone out is finished even if whoever asked for it is gone: cut halfway, the server would have the change
     * and the device would not know.
     */
    private suspend fun send(accountId: String, seq: Long, look: Look): Boolean = withContext(NonCancellable) {
        val entry = write(accountId) { waiting(seq) }
        when {
            entry == null -> false
            entry.isCreate -> create(accountId, entry)
            else -> edit(accountId, entry, look)
        }
    }

    /** The change as it is now, or null if there is nothing to send of it any more. */
    private suspend fun CospendTx.waiting(seq: Long): BillEntry? =
        entries().firstOrNull { it.seq == seq }?.takeIf { !it.state.needsUser }

    private suspend fun create(accountId: String, waiting: BillEntry): Boolean {
        val isInDoubt = waiting.state == EntryState.SENT
        if (isInDoubt) {
            // The answer may still be on its way, or the server doing it. The clock may have been put back.
            if (abs(now() - waiting.sentAt) < RESEND_AFTER_MS) return false
            // It has not come with the others. The last place where it can be is the bin.
            val known = write(accountId) { bills(waiting.projectId).mapNotNull { it.serverId }.toSet() }
            val bin = api.bills(waiting.projectId, inBin = true).bills.filter { it.id !in known }
            bin.firstOrNull { waiting.isTwinOf(it) }?.let { twin ->
                write(accountId) { created(waiting, twin.id, twin.fields) }
                return true
            }
            if (waiting.failures >= MAX_FAILURES) {
                write(accountId) { notCreated(waiting, EntryState.STUCK) }
                return false
            }
        }
        // Read and marked at once: what the user changes from now on goes in another entry.
        val entry = write(accountId) {
            val latest = if (isInDoubt) notCreated(waiting, EntryState.QUEUED)
                else entries().firstOrNull { it.seq == waiting.seq }
            val sentAfter = if (isInDoubt) waiting.sentAfter else project(waiting.projectId)?.cursor ?: 0
            latest?.copy(state = EntryState.SENT, sentAt = now(), sentAfter = sentAfter)?.also { putEntry(it) }
        } ?: return false
        val fields = entry.fields.toBillFields()
        return answered(accountId, entry) {
            val id = api.createBill(entry.projectId, fields)
            write(accountId) { created(entry, id, fields.copy(deleted = 0)) }
        }
    }

    private suspend fun edit(accountId: String, entry: BillEntry, look: Look): Boolean {
        val (bill, project) = write(accountId) { bill(entry.billId) to project(entry.projectId) }
        // Its creation goes first, and may still be without an answer.
        val serverId = bill?.serverId ?: return false
        val access = project?.info ?: return false
        // The server only looks at this in another way of deleting.
        val isForbidden = access.isDeletionDisabled && entry.fields[DELETED] == deletedAs(isInBin = true)[DELETED]
        if (isForbidden || access.accessLevel < CospendAccess.PARTICIPANT.level) {
            write(accountId) { notTaken(entry, EntryState.NOT_ALLOWED) }
            return false
        }
        val isOverwriting = entry.fields.keys.any { it in ASK_FIELDS }
        val isSeen = abs(now() - look.at) < LOOK_AGAIN_AFTER_MS && entry.failures == 0 && serverId !in look.unreadable
        if (isOverwriting && !isSeen) {
            val isLooked = answered(accountId, entry) { lookAgain(accountId, entry, serverId) }
            if (!isLooked) return false
        }
        // Marked before it goes: without an answer, what the server has is not known until it is downloaded again.
        val latest = write(accountId) {
            waiting(entry.seq)?.copy(sentAt = now())?.also { putEntry(it) }
        } ?: return false
        return answered(accountId, latest) {
            api.editBill(latest.projectId, serverId, latest.fields)
            write(accountId) { changed(latest, latest.fields) }
        }
    }

    /** Someone may have changed the same since it was downloaded, and the edit would go over it without saying so. */
    private suspend fun lookAgain(accountId: String, entry: BillEntry, serverId: Long) {
        val there = api.bill(entry.projectId, serverId)
        if (there == CospendBillAnswer.Unreadable) throw cannotRead(serverId)
        write(accountId) {
            val bill = bill(entry.billId) ?: return@write
            if (there is CospendBillAnswer.There) serverSays(bill, there.row.fields) else billIsErased(bill)
        }
    }

    private fun cannotRead(serverId: Long) =
        UnreadableAnswerException(IllegalStateException("The expense $serverId cannot be read"))

    /** True if [block] goes well. If the server does not take it, [entry] waits for the user to say what to do. */
    private suspend fun answered(accountId: String, entry: BillEntry, block: suspend () -> Unit): Boolean {
        try {
            block()
            return true
        } catch (e: CospendRefusedException) {
            val bill = write(accountId) { bill(entry.billId) }
            // It answers the same for an expense that is not there any more.
            val isErased = bill?.serverId != null &&
                api.bill(entry.projectId, bill.serverId) == CospendBillAnswer.Gone
            write(accountId) { if (isErased) billIsErased(bill) else notTaken(entry, EntryState.REFUSED, e.reason) }
        } catch (e: UnreadableAnswerException) {
            write(accountId) { failed(entry) }
            throw e
        } catch (e: HttpException) {
            when (e.statusCode) {
                401 -> {
                    write(accountId) { notTaken(entry, EntryState.QUEUED) }
                    checkSession()
                    write(accountId) { notTaken(entry, EntryState.NOT_ALLOWED) }
                }
                429 -> {
                    write(accountId) { notTaken(entry, EntryState.QUEUED) }
                    throw e
                }
                // The whole server is busy or being updated: it is not about this one.
                503 -> throw e
                in 500..599 -> {
                    write(accountId) { failed(entry) }
                    throw e
                }
                else -> write(accountId) { notTaken(entry, EntryState.REFUSED) }
            }
        }
        return false
    }

    /** With what it has now: the user may have changed it again meanwhile. */
    private suspend fun CospendTx.update(entry: BillEntry, change: (BillEntry) -> BillEntry) {
        entries().firstOrNull { it.seq == entry.seq }?.let { putEntry(change(it)) }
    }

    /**
     * It is known that the server did nothing with it. If it has changed since it went out it is something else, which
     * may be taken: it goes on waiting.
     */
    private suspend fun CospendTx.notTaken(entry: BillEntry, state: EntryState, reason: String? = null) {
        if (entry.isCreate) notCreated(entry, state, reason) else update(entry) {
            if (it.fields == entry.fields) it.copy(state = state, reason = reason, sentAt = 0) else it.copy(sentAt = 0)
        }
    }

    /**
     * The project downloads well, so it is about this one. After several times it is for the user to say, except a new
     * expense: before that, it has to be known that it is not there.
     */
    private suspend fun CospendTx.failed(entry: BillEntry) = update(entry) {
        val failures = it.failures + 1
        it.copy(failures = failures, state = if (it.isCreate || failures < MAX_FAILURES) it.state else EntryState.STUCK)
    }

    // ==================== Permissions ====================

    /** Not being allowed and not having a session are the same answer. Fails if it is the second one. */
    private suspend fun checkSession() {
        api.userId()
    }

    /** For what the user does at once and waits for. */
    private suspend fun <T> allowed(block: suspend () -> T): T = try {
        block()
    } catch (e: HttpException) {
        if (e.statusCode == 401) checkSession()
        if (e.statusCode == 401 || e.statusCode == 403) throw NotPossibleException(UiMessage.PROJECT_NOT_ALLOWED)
        throw e
    }

    /** For what does not need any permission. */
    private suspend fun <T> notClosing(block: suspend () -> T): T = try {
        block()
    } catch (e: HttpException) {
        if (e.statusCode == 401) checkSession()
        throw e
    }

    /**
     * Null if the project is not for the user any more. The server says 401 also for one that does not exist: a 404 is
     * not about the project, but about something between the two that does not know the address.
     */
    private suspend fun <T : Any> whileAllowed(accountId: String, projectId: String, block: suspend () -> T): T? = try {
        block()
    } catch (e: HttpException) {
        if (e.statusCode != 401) throw e
        checkSession()
        write(accountId) { project(projectId)?.let { projectIsGone(it) } }
        null
    }

    internal companion object {
        /** The clock of the server goes by seconds, and an expense can be saved a while after its date is set. */
        const val MARGIN_S = 60L
        const val RESEND_AFTER_MS = 120_000L
        const val MAX_ONE_BY_ONE = 20
        const val MAX_FAILURES = 5
        const val CENT = 0.01

        /** What is a moment for whoever is changing the same expense somewhere else. */
        const val LOOK_AGAIN_AFTER_MS = 5_000L

        /** No session, too many requests and a server that is not available. */
        val STOP = setOf(401, 429, 503)
    }
}

/** The session was closed in the middle of a sync. */
internal class SessionClosedException : Exception("The session was closed")

@OptIn(ExperimentalTime::class)
internal fun currentMillis(): Long = Clock.System.now().toEpochMilliseconds()
