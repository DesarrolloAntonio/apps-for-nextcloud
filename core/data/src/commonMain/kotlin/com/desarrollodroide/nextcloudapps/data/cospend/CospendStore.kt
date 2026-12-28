package com.desarrollodroide.nextcloudapps.data.cospend

import com.desarrollodroide.nextcloudapps.network.api.cospend.CospendBillFields
import com.desarrollodroide.nextcloudapps.network.api.cospend.CospendProjectInfo
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.JsonObject

/**
 * @property userId who the server says the user is. It is what the members of a project are linked to.
 * @property version the one of Cospend.
 */
internal data class AccountRow(val userId: String, val version: String)

/**
 * A project and how far its expenses have been downloaded.
 *
 * @property cursor the clock of the server when its expenses were last downloaded, or 0 if they never were.
 * @property readLastChanged the [CospendProjectInfo.lastChanged] it had then.
 * @property isGone the server does not show it any more. It stays only while there are changes of the user in it.
 * @property onlyPast this server does not count the expenses to come. It does not say so: its balances do.
 * @property corrections what the balances of the server have on top of the ones that come out of its expenses. Nothing,
 * unless it adds them up in a way that is not known here.
 */
internal data class ProjectRow(
    val info: CospendProjectInfo,
    val cursor: Long = 0,
    val readLastChanged: Long = 0,
    val isGone: Boolean = false,
    val onlyPast: Boolean = false,
    val corrections: Map<Long, Double> = emptyMap(),
) {
    val id: String get() = info.id
}

/**
 * An expense.
 *
 * @property id the one on this device, which never changes. 0 for one that is not saved yet.
 * @property serverId null until the server confirms it.
 * @property server what the server last said of it. It is what is left when a change is discarded.
 * @property changed [server] with the changes that are not confirmed on top, or null if there are none.
 */
internal data class BillRow(
    val id: Long = 0,
    val projectId: String,
    val serverId: Long? = null,
    val server: CospendBillFields? = null,
    val changed: CospendBillFields? = null,
) {
    val shown: CospendBillFields get() = changed ?: server ?: CospendBillFields()
}

internal enum class EntryState {
    QUEUED,

    /** Only for a new expense: it went out and there is no answer, so it may be on the server or not. */
    SENT,

    /** The same was also changed on the server, and it is not something to overwrite without asking. */
    CLASH,

    /** Someone moved the expense to the bin. */
    IN_BIN,

    /** Someone deleted the expense for good. */
    ERASED,

    /** The server does not take it. */
    REFUSED,

    /** The user cannot write in the project any more. */
    NOT_ALLOWED,

    /** The server fails every time. */
    STUCK;

    /** Waiting for the user, not for the network. */
    val needsUser: Boolean get() = this != QUEUED && this != SENT
}

/**
 * A change of the user on its way to the server. Nothing the user wrote leaves here without being confirmed by the
 * server or discarded by the user.
 *
 * An expense has one at most of each kind: the one that creates it, the one that changes it, and the one with what
 * clashed ([EntryState.CLASH]).
 *
 * @property seq the order in which they were made; 0 for one that is not saved yet.
 * @property fields the changes, named as in [CospendBillFields]. All of them for a new expense.
 * @property baseFields what each of [fields] had before.
 * @property reason what the server said, if it did.
 * @property sentAt when it last went out, in milliseconds. In a change it is 0 as soon as the server says what it did
 * with it.
 * @property sentAfter the clock of the server the last time it was looked at before it went out: what was there and
 * has not changed since is not this one.
 */
internal data class BillEntry(
    val seq: Long = 0,
    val projectId: String,
    val billId: Long,
    val isCreate: Boolean = false,
    val fields: JsonObject,
    val baseFields: JsonObject = NOTHING,
    val state: EntryState = EntryState.QUEUED,
    val reason: String? = null,
    val sentAt: Long = 0,
    val sentAfter: Long = 0,
    val failures: Int = 0,
)

/** What trying again can take to the server. The rest waits for the user, or for its project to be shared again. */
internal fun List<BillEntry>.sendable(projects: List<ProjectRow>): List<BillEntry> {
    val gone = projects.filter { it.isGone }.map { it.id }.toSet()
    return filter { !it.state.needsUser && it.projectId !in gone }
}

/** Where Cospend keeps its data. Room in the app and memory in the tests. */
internal interface CospendStore {
    /** Changes when everything is deleted: what was started before that must not write any more. */
    val epoch: Int

    /** All or nothing. */
    suspend fun <T> write(accountId: String, block: suspend CospendTx.() -> T): T

    fun observeAccount(accountId: String): Flow<AccountRow?>
    fun observeProjects(accountId: String): Flow<List<ProjectRow>>
    fun observeBills(accountId: String): Flow<List<BillRow>>
    fun observeEntries(accountId: String): Flow<List<BillEntry>>

    /** Everything, of every account. */
    suspend fun clear()
}

internal interface CospendTx {
    suspend fun account(): AccountRow?
    suspend fun putAccount(account: AccountRow)

    suspend fun projects(): List<ProjectRow>
    suspend fun project(id: String): ProjectRow?
    suspend fun putProject(project: ProjectRow)

    /** With its expenses and their entries. */
    suspend fun removeProject(id: String)

    suspend fun bills(projectId: String): List<BillRow>
    suspend fun bill(id: Long): BillRow?

    /** Adds it, or replaces the one with its [BillRow.id]. Returns that id. */
    suspend fun putBill(bill: BillRow): Long

    /** With its entries. */
    suspend fun removeBill(id: Long)

    /** In the order they were made. */
    suspend fun entries(): List<BillEntry>
    suspend fun entriesOf(billId: Long): List<BillEntry>

    /** Adds it, or replaces the one with its [BillEntry.seq]. */
    suspend fun putEntry(entry: BillEntry)
    suspend fun removeEntry(seq: Long)
}
