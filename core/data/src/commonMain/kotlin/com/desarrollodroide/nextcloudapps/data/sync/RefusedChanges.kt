package com.desarrollodroide.nextcloudapps.data.sync

/** What somebody has changed in a row: how it was, how it was left, and which fields have been touched. */
internal class RowChange<Row>(val before: Row, val written: Row, val fields: Set<String>)

/**
 * Undoes the changes that the server refuses, without taking away what came later nor what was already waiting.
 *
 * With two changes of the same row on their way, the second one was made over the first. If the first one is refused,
 * the second one stays. And if that one is refused too, the row does not go back to the first, but to how it was
 * before both.
 *
 * It is only used with the row in a transaction, so nobody else is here at the same time.
 *
 * @param taking the row with some of its fields as another one has them.
 * @param changed the fields that are different in two rows.
 * @param waiting the fields of a row that the server does not have yet.
 */
internal class RefusedChanges<Row>(
    private val taking: (row: Row, fields: Set<String>, from: Row) -> Row,
    private val changed: (Row, Row) -> Set<String>,
    private val waiting: (Row) -> Set<String>
) {
    private class Under<Row>(val change: RowChange<Row>, val waitingBefore: Set<String>)

    private val underAnother = mutableMapOf<Int, Under<Row>>()

    /** Another change is going to be made over this one, and it is that one that the server will answer to. */
    fun goesUnderAnother(id: Int, change: RowChange<Row>) {
        underAnother[id] = Under(change, waiting(change.before))
    }

    /** The server has the row as it is here: whatever comes now is over that. */
    fun forget(id: Int) {
        underAnother.remove(id)
    }

    /** @return the row [now] without [change], and what is still waiting in it. */
    fun undo(id: Int, now: Row, change: RowChange<Row>): Pair<Row, Set<String>> {
        var before = change.before
        var waitingBefore = waiting(before)
        underAnother.remove(id)?.let { under ->
            val ofTheOther = under.change.fields - changed(before, under.change.written)
            before = taking(before, ofTheOther, under.change.before)
            waitingBefore = waitingBefore - ofTheOther + (under.waitingBefore intersect ofTheOther)
        }
        val changedAgain = change.fields intersect changed(now, change.written)
        if (changedAgain.isNotEmpty()) {
            underAnother[id] = Under(RowChange(before, change.written, change.fields), waitingBefore)
        }
        val undone = change.fields - changedAgain
        return taking(now, undone, before) to waiting(now) - undone + (waitingBefore intersect undone)
    }
}
