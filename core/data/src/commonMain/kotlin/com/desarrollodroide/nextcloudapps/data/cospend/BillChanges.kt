package com.desarrollodroide.nextcloudapps.data.cospend

import com.desarrollodroide.nextcloudapps.network.api.cospend.CospendBillFields
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/*
 * What can happen to an expense and its changes, for whoever does it: the user, the sync or an answer. All of it runs
 * inside a transaction, so an expense and its changes never disagree.
 */

/** Saves a new expense and leaves it ready to go up. Returns its id on this device. */
internal suspend fun CospendTx.addBill(projectId: String, fields: CospendBillFields): Long {
    val whole = fields.copy(timestamp = freeMoment(projectId, fields.timestamp))
    val id = putBill(BillRow(projectId = projectId, changed = whole))
    putEntry(BillEntry(projectId = projectId, billId = id, isCreate = true, fields = whole.toJson()))
    return id
}

/**
 * The first second from [wanted] on without an expense.
 *
 * The moment of an expense is what tells it from another one when the answer to its creation is lost: the server keeps
 * nothing else to recognise it.
 */
private suspend fun CospendTx.freeMoment(projectId: String, wanted: Long, exceptId: Long = 0): Long {
    val taken = bills(projectId).filter { it.id != exceptId }.map { it.shown.timestamp }.toSet()
    return generateSequence(wanted) { it + 1 }.first { it !in taken }
}

/**
 * Puts what the user has changed on top of what was already waiting.
 *
 * @param base what those fields had when the user started. It may not be what the server has now.
 */
internal suspend fun CospendTx.changeBill(bill: BillRow, fields: JsonObject, base: JsonObject) {
    if (fields.isEmpty()) return
    val entries = entriesOf(bill.id)
    val creation = entries.firstOrNull { it.isCreate }
    if (creation != null && creation.state != EntryState.SENT) {
        putEntry(withItsChanges(creation, fields).requeued())
        return redraw(bill)
    }
    val change = entries.firstOrNull { !it.isCreate && it.state != EntryState.CLASH }
        ?: BillEntry(projectId = bill.projectId, billId = bill.id, fields = NOTHING)
    val clash = entries.firstOrNull { it.state == EntryState.CLASH }
    // What each one had at first is what counts: it is what the server is compared with.
    val clashBase = clash?.baseFields.orEmpty().filterKeys { it in fields }
    val oldest = JsonObject(base.only(fields.keys) + clashBase + change.baseFields)
    putEntry(change.requeued().copy(fields = JsonObject(change.fields + fields), baseFields = oldest))
    clash?.let {
        val rest = JsonObject(it.fields - fields.keys)
        putOrRemove(it.copy(fields = rest, baseFields = it.baseFields.only(rest.keys)))
    }
    putOnTopOfServer(bill, isServerKnown = change.sentAt == 0L)
}

/**
 * A creation with everything that was changed since in it, and not in entries of their own: they would be drawn over
 * what is changed next, and they would never go up, because there is nothing on the server to change.
 */
private suspend fun CospendTx.withItsChanges(creation: BillEntry, more: JsonObject = NOTHING): BillEntry {
    val others = entriesOf(creation.billId).filter { !it.isCreate }
    others.forEach { removeEntry(it.seq) }
    val changes = others.flatMap { it.fields.entries }.associate { it.toPair() } + more
    if (changes.isEmpty()) return creation
    val whole = JsonObject(creation.fields + changes).toBillFields()
    val moment = freeMoment(creation.projectId, whole.timestamp, exceptId = creation.billId)
    return creation.copy(fields = whole.copy(timestamp = moment).toJson())
}

/**
 * It is known that the server did not make the expense of [entry], which is left in [state] with everything that was
 * changed while it was on its way. If there was something, it is not what the server saw, and it goes again.
 *
 * Returns it as it is now, or null if it is not waiting any more.
 */
internal suspend fun CospendTx.notCreated(entry: BillEntry, state: EntryState, reason: String? = null): BillEntry? {
    val creation = entriesOf(entry.billId).firstOrNull { it.seq == entry.seq } ?: return null
    val whole = withItsChanges(creation)
    val left = if (whole.fields == creation.fields) creation.copy(state = state, reason = reason) else whole.requeued()
    putEntry(left)
    bill(entry.billId)?.let { redraw(it) }
    return left
}

/** The user says that it goes up again as it is. */
internal suspend fun CospendTx.goAgain(entry: BillEntry) {
    putEntry((if (entry.isCreate) withItsChanges(entry) else entry).requeued())
    bill(entry.billId)?.let { redraw(it) }
}

/**
 * What was waiting for an expense that is gone goes in the one that takes its place. Asking about it too would add it
 * twice.
 */
internal suspend fun CospendTx.takePlaceOf(bill: BillRow) {
    entriesOf(bill.id).filter { it.state.needsUser }.forEach { removeEntry(it.seq) }
    redraw(bill)
}

/**
 * To the bin, which is on the server: from there it can be put back.
 *
 * What was waiting for an answer of the user is not asked any more.
 */
internal suspend fun CospendTx.binBill(bill: BillRow) {
    val entries = entriesOf(bill.id)
    // The server never took it: there is no bin for it.
    if (entries.any { it.isCreate && it.state.needsUser }) return removeBill(bill.id)
    entries.filter { it.state.needsUser }.forEach { removeEntry(it.seq) }
    changeBill(bill, deletedAs(isInBin = true), deletedAs(isInBin = false))
}

internal suspend fun CospendTx.takeOutOfBin(bill: BillRow) =
    changeBill(bill, deletedAs(isInBin = false), deletedAs(isInBin = true))

/**
 * Puts the changes of an expense on top of what the server has now, which may not be what they were made on.
 *
 * - The server already has it: there is nothing to send.
 * - Nobody else touched it: it goes up.
 * - It changed on both sides: it is asked if it is money or text, and otherwise what was done here wins.
 *
 * @param isServerKnown false if a change went out and nobody knows whether it got there: what the server has can be
 *   that one, so leaving the expense as it was is also something to send.
 */
internal suspend fun CospendTx.putOnTopOfServer(bill: BillRow, isServerKnown: Boolean) {
    val server = bill.server ?: return redraw(bill)
    val entries = entriesOf(bill.id).filter { !it.isCreate }
    if (entries.isEmpty()) return redraw(bill)
    val current = server.toJson()
    val mine = entries.flatMap { it.fields.entries }.associate { it.toPair() }
    val base = entries.flatMap { it.baseFields.entries }.associate { it.toPair() }

    val send = mutableMapOf<String, JsonElement>()
    val sendBase = mutableMapOf<String, JsonElement>()
    val ask = mutableMapOf<String, JsonElement>()
    mine.forEach { (field, value) ->
        val now = current.getValue(field)
        when {
            isServerKnown && sameValue(now, value) -> Unit
            field in ASK_FIELDS && !sameValue(now, base[field]) -> ask[field] = value
            else -> {
                send[field] = value
                sendBase[field] = now
            }
        }
    }

    val change = entries.firstOrNull { it.state != EntryState.CLASH }
    val clash = entries.firstOrNull { it.state == EntryState.CLASH }
    // In the bin because of someone else, and not because it was moved there from here.
    val isBinned = server.deleted == 1 && DELETED !in mine && bill.shown.deleted == 0
    val blank = BillEntry(projectId = bill.projectId, billId = bill.id, fields = NOTHING)
    if (isBinned || (change?.state == EntryState.IN_BIN && server.deleted == 1)) {
        // One question is enough: what to do with all of it.
        clash?.let { removeEntry(it.seq) }
        val all = JsonObject(send + ask)
        val question = (change ?: blank).copy(state = EntryState.IN_BIN)
        putOrRemove(question.copy(fields = all, baseFields = current.only(all.keys)))
    } else {
        val state = change?.state?.takeIf { it != EntryState.IN_BIN } ?: EntryState.QUEUED
        val left = (change ?: blank).copy(fields = JsonObject(send), baseFields = JsonObject(sendBase), state = state)
        putOrRemove(if (isServerKnown) left.copy(sentAt = 0) else left)
        putOrRemove(
            (clash ?: blank).copy(
                fields = JsonObject(ask),
                baseFields = JsonObject(base.filterKeys { it in ask }),
                state = EntryState.CLASH
            )
        )
    }
    redraw(bill)
}

/** What the server says of an expense, now or because it has just taken a change. */
internal suspend fun CospendTx.serverSays(bill: BillRow, server: CospendBillFields, serverId: Long? = bill.serverId) {
    val updated = bill.copy(serverId = serverId, server = server)
    putBill(updated)
    putOnTopOfServer(updated, isServerKnown = true)
}

/** The server has the expense with what went out in [entry], which may have been changed again since. */
internal suspend fun CospendTx.created(entry: BillEntry, serverId: Long, server: CospendBillFields) {
    val bill = bill(entry.billId) ?: return
    val creation = entriesOf(bill.id).firstOrNull { it.seq == entry.seq }
    creation?.let { removeEntry(it.seq) }
    // The server only creates outside the bin.
    if (creation != null && creation.fields.toBillFields().deleted == 1) {
        val change = entriesOf(bill.id).firstOrNull { !it.isCreate }
            ?: BillEntry(projectId = bill.projectId, billId = bill.id, fields = NOTHING)
        if (DELETED !in change.fields) {
            putEntry(
                change.copy(
                    fields = JsonObject(change.fields + deletedAs(isInBin = true)),
                    baseFields = JsonObject(change.baseFields + deletedAs(isInBin = false))
                )
            )
        }
    }
    serverSays(bill, server, serverId)
}

/** The server took [sent]. What was changed again meanwhile was made on top of it, and is still to go up. */
internal suspend fun CospendTx.changed(entry: BillEntry, sent: JsonObject) {
    val bill = bill(entry.billId) ?: return
    val server = bill.server ?: return
    entriesOf(bill.id).filter { !it.isCreate }.forEach { waiting ->
        val base = JsonObject(waiting.baseFields + sent.filterKeys { it in waiting.fields })
        putEntry(waiting.copy(baseFields = base, failures = 0))
    }
    serverSays(bill, server.with(sent))
}

/**
 * The server does not have the expense any more. If the user had changed it, it stays as one that was never there, with
 * everything they wrote, until they say what to do.
 */
internal suspend fun CospendTx.billIsErased(bill: BillRow) {
    val entries = entriesOf(bill.id)
    // Moving it to the bin is not something to be done again.
    val wasInBin = bill.shown.deleted == 1 && entries.none { it.state.needsUser }
    if (entries.isEmpty() || wasInBin) return removeBill(bill.id)
    val whole = bill.shown.copy(deleted = 0)
    entries.drop(1).forEach { removeEntry(it.seq) }
    putEntry(
        entries.first().copy(
            isCreate = true, fields = whole.toJson(), baseFields = NOTHING, state = EntryState.ERASED, reason = null
        )
    )
    redraw(bill.copy(serverId = null, server = null))
}

/** Works out again what is shown, after something changed below. */
internal suspend fun CospendTx.redraw(bill: BillRow) {
    val entries = entriesOf(bill.id)
    if (entries.isEmpty() && bill.server == null) return removeBill(bill.id)
    val creation = entries.firstOrNull { it.isCreate }
    val start = bill.server ?: creation?.fields?.toBillFields() ?: return
    // What clashed is still what the user wrote: it is shown until they say otherwise.
    val changes = entries.filter { !it.isCreate }.flatMap { it.fields.entries }.associate { it.toPair() }
    putBill(bill.copy(changed = if (entries.isEmpty()) null else start.with(JsonObject(changes))))
}

private suspend fun CospendTx.putOrRemove(entry: BillEntry) {
    if (entry.fields.isNotEmpty()) putEntry(entry) else if (entry.seq != 0L) removeEntry(entry.seq)
}

internal fun BillEntry.requeued() = copy(state = EntryState.QUEUED, reason = null, failures = 0, sentAfter = 0)
