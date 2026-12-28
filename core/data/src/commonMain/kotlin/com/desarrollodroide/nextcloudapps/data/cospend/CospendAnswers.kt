package com.desarrollodroide.nextcloudapps.data.cospend

import com.desarrollodroide.nextcloudapps.model.cospend.CospendAnswer
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** What the user says about a change that could not go up on its own. */
internal class CospendAnswers(private val store: CospendStore) {

    /** @param seq the one of the entry. If it is not waiting any more there is nothing to do. */
    suspend fun answer(accountId: String, seq: Long, answer: CospendAnswer) = store.write(accountId) {
        val entry = entries().firstOrNull { it.seq == seq && it.state.needsUser } ?: return@write
        val bill = bill(entry.billId) ?: return@write
        when (answer) {
            CospendAnswer.MINE, CospendAnswer.BOTH -> if (entry.state == EntryState.CLASH) {
                sendOver(bill, entry, if (answer == CospendAnswer.BOTH) entry.withBothComments(bill) else entry.fields)
            }
            CospendAnswer.PUT_BACK -> if (entry.state == EntryState.IN_BIN) {
                removeEntry(entry.seq)
                val base = JsonObject(entry.baseFields + deletedAs(isInBin = true))
                changeBill(bill, JsonObject(entry.fields + deletedAs(isInBin = false)), base)
            }
            CospendAnswer.ADD_AGAIN, CospendAnswer.RETRY -> goAgain(entry)
            CospendAnswer.SERVER, CospendAnswer.DISCARD ->
                if (entry.isCreate) {
                    removeBill(bill.id)
                } else {
                    removeEntry(entry.seq)
                    redraw(bill)
                }
        }
    }

    /** The changes that were waiting in a project that is not there any more. */
    suspend fun forgetProject(accountId: String, projectId: String) = store.write(accountId) {
        if (project(projectId)?.isGone == true) removeProject(projectId)
    }

    /** On top of what the server has now, which the user has just seen. */
    private suspend fun CospendTx.sendOver(bill: BillRow, clash: BillEntry, fields: JsonObject) {
        removeEntry(clash.seq)
        val current = bill.server?.toJson() ?: return
        changeBill(bill, fields, current.only(fields.keys))
    }

    private fun BillEntry.withBothComments(bill: BillRow): JsonObject {
        val mine = fields.toBillFields().comment
        val both = listOf(bill.server?.comment.orEmpty(), mine).filter { it.isNotBlank() }.joinToString("\n")
        return JsonObject(fields + (COMMENT to JsonPrimitive(both)))
    }
}
