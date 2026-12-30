package com.desarrollodroide.nextcloudapps.data.cospend

import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.cospend.CospendBill
import com.desarrollodroide.nextcloudapps.model.cospend.CospendMember
import com.desarrollodroide.nextcloudapps.model.cospend.balancesOf
import com.desarrollodroide.nextcloudapps.network.api.cospend.CospendApi
import com.desarrollodroide.nextcloudapps.network.api.cospend.CospendBillAnswer
import com.desarrollodroide.nextcloudapps.network.api.cospend.CospendBillFields
import com.desarrollodroide.nextcloudapps.network.api.cospend.CospendBillRow
import com.desarrollodroide.nextcloudapps.network.api.cospend.CospendBillsPage
import com.desarrollodroide.nextcloudapps.network.api.cospend.CospendProjectInfo
import com.desarrollodroide.nextcloudapps.network.api.cospend.CospendProjects
import com.desarrollodroide.nextcloudapps.network.api.cospend.CospendRefusedException
import kotlinx.serialization.json.JsonObject

/** The connection was cut. */
internal class NoAnswerException : Exception("no answer")

/**
 * Does what Cospend 4.6.1 was seen doing, with its faults: it makes two of what is sent twice, overwrites without
 * saying so, and moving something to its bin does not change the date of the expense.
 */
internal class FakeCospendServer : CospendApi {

    class Bill(var fields: CospendBillFields, var lastChanged: Long)
    class Project(var info: CospendProjectInfo) {
        val bills = mutableMapOf<Long, Bill>()
    }

    /** In seconds. */
    var clock = 1_800_000_000L
    val projects = mutableMapOf<String, Project>()
    val calls = mutableListOf<String>()
    private var lastBillId = 100L

    var isSessionValid = true

    /** The projects of the account that it cannot write in or see any more. */
    val notAllowed = mutableSetOf<String>()
    var countsOnlyPast = false

    /** The names of the expenses that the user has deleted for good, whether they know it or not. */
    val erasedByUser = mutableListOf<String>()

    /** The projects that come in the list with something that cannot be read. */
    val unreadable = mutableSetOf<String>()
    var version: String? = "4.6.1"

    /** The expenses that say something that cannot be read. */
    val unreadableBills = mutableSetOf<Long>()

    /** Runs before answering the next call that starts like this. */
    private val before = mutableMapOf<String, suspend () -> Unit>()

    /** Runs with the next call that starts like this already done: what it throws is an answer that is lost. */
    private val after = mutableMapOf<String, suspend () -> Unit>()

    fun beforeNext(call: String, block: suspend () -> Unit) { before[call] = block }
    fun afterNext(call: String, block: suspend () -> Unit) { after[call] = block }

    /** The same with any call. */
    var afterwards: suspend () -> Unit = {}

    /** Nothing else is waiting to happen. */
    fun calm() {
        before.clear()
        after.clear()
    }

    private suspend fun <T> answer(call: String, projectId: String? = null, block: () -> T): T {
        calls += call
        before.keys.firstOrNull { call.startsWith(it) }?.let { before.remove(it)!!() }
        if (!isSessionValid || projectId in notAllowed) throw HttpException(401, call)
        if (projectId != null && projectId !in projects) throw HttpException(401, call)
        val result = block()
        after.keys.firstOrNull { call.startsWith(it) }?.let { after.remove(it)!!() }
        afterwards()
        return result
    }

    // ==================== What others do ====================

    fun addProject(id: String, vararg members: CospendMember) {
        projects[id] = Project(CospendProjectInfo(id, id, lastChanged = clock, accessLevel = 4, members = members.toList()))
    }

    private fun stored(id: String) = projects.getValue(id)

    fun fieldsOf(projectId: String, billId: Long) = stored(projectId).bills[billId]?.fields

    /** The ones that are not in the bin. */
    fun billsOf(projectId: String) = stored(projectId).bills.values.map { it.fields }.filter { it.deleted == 0 }

    fun add(projectId: String, fields: CospendBillFields): Long {
        stored(projectId).bills[++lastBillId] = Bill(fields, clock)
        touch(projectId)
        return lastBillId
    }

    fun change(projectId: String, billId: Long, change: (CospendBillFields) -> CospendBillFields) {
        val bill = stored(projectId).bills.getValue(billId)
        bill.fields = change(bill.fields)
        bill.lastChanged = clock
        touch(projectId)
    }

    /** As the web does it: the date of the expense stays as it was. */
    fun moveToBin(projectId: String, billId: Long) {
        val bill = stored(projectId).bills.getValue(billId)
        bill.fields = bill.fields.copy(deleted = 1)
        touch(projectId)
    }

    fun erase(projectId: String, billId: Long) {
        stored(projectId).bills.remove(billId)
        touch(projectId)
    }

    private fun touch(projectId: String) {
        stored(projectId).info = stored(projectId).info.copy(lastChanged = clock)
    }

    fun setInfo(projectId: String, change: (CospendProjectInfo) -> CospendProjectInfo) {
        stored(projectId).info = change(stored(projectId).info)
    }

    private fun Project.withSums(): CospendProjectInfo {
        val shown = bills.filterValues { it.fields.deleted == 0 }.map { (id, bill) ->
            val it = bill.fields
            CospendBill(id, info.id, it.what, it.amount, it.payer, it.owerIds, it.timestamp)
        }
        return info.copy(
            balance = balancesOf(
                info.members, shown, until = clock.takeIf { countsOnlyPast },
                zeroCountsAsOne = version?.let { !isAtLeast(it, 4, 6, 0) } ?: false
            ),
            billCount = shown.size,
            binCount = bills.size - shown.size,
            totalSpent = shown.sumOf { it.amount }
        )
    }

    // ==================== The API ====================

    override suspend fun version(): String? = answer("version") { version }

    override suspend fun userId(): String {
        calls += "user"
        if (!isSessionValid) throw HttpException(401, "user")
        return "me"
    }

    override suspend fun projects() = answer("projects") {
        val (broken, fine) = projects.values.filter { it.info.id !in notAllowed }.partition { it.info.id in unreadable }
        CospendProjects(fine.map { it.withSums() }, broken.map { it.info.id }.toSet())
    }

    override suspend fun project(projectId: String) = answer("project $projectId", projectId) { stored(projectId).withSums() }

    override suspend fun bills(projectId: String, changedAfter: Long?, inBin: Boolean): CospendBillsPage {
        val call = "${if (inBin) "bin" else "bills"} $projectId${changedAfter?.let { " $it" }.orEmpty()}"
        return answer(call, projectId) {
            val all = stored(projectId).bills.filterValues { it.fields.deleted == (if (inBin) 1 else 0) }
            val (broken, fine) = all.filterValues { changedAfter == null || it.lastChanged > changedAfter }
                .toList().partition { (id, _) -> id in unreadableBills }
            CospendBillsPage(
                bills = fine.map { (id, bill) -> CospendBillRow(id, bill.fields, bill.lastChanged) },
                allIds = all.keys.toSet(),
                timestamp = clock,
                unreadableIds = broken.map { it.first }.toSet()
            )
        }
    }

    override suspend fun bill(projectId: String, billId: Long) = answer("bill $billId", projectId) {
        val bill = stored(projectId).bills[billId]
        when {
            bill == null -> CospendBillAnswer.Gone
            billId in unreadableBills -> CospendBillAnswer.Unreadable
            else -> CospendBillAnswer.There(CospendBillRow(billId, bill.fields, bill.lastChanged))
        }
    }

    override suspend fun createBill(projectId: String, bill: CospendBillFields): Long = answer("create $projectId", projectId) {
        check(projectId, bill.payer, bill.owerIds)
        checkOnce(bill.owerIds)
        add(projectId, bill.copy(deleted = 0))
    }

    override suspend fun editBill(projectId: String, billId: Long, fields: JsonObject) = answer("edit $billId", projectId) {
        val bill = stored(projectId).bills[billId] ?: throw CospendRefusedException("There is no such bill")
        val edited = bill.fields.with(fields)
        check(projectId, edited.payer, edited.owerIds)
        if (PAYED_FOR in fields) checkOnce(edited.owerIds)
        change(projectId, billId) { edited }
    }

    private fun check(projectId: String, payer: Long, owers: List<Long>) {
        val members = stored(projectId).info.members.map { it.id }.toSet()
        if (payer !in members) throw CospendRefusedException("payer is not valid")
        if (owers.isEmpty() || owers.any { it !in members }) throw CospendRefusedException("payed_for is not valid")
    }

    /** Some old expenses have someone twice, and they can be changed in anything else. */
    private fun checkOnce(owers: List<Long>) {
        if (owers.distinct() != owers) throw CospendRefusedException("A member can only be listed once")
    }

    override suspend fun deleteBill(projectId: String, billId: Long) = answer("delete $billId", projectId) {
        val bill = stored(projectId).bills[billId] ?: throw HttpException(404, "delete")
        if (bill.fields.deleted == 1) {
            erasedByUser += bill.fields.what
            erase(projectId, billId)
        } else moveToBin(projectId, billId)
    }

    override suspend fun emptyBin(projectId: String) = answer("empty $projectId", projectId) {
        val binned = stored(projectId).bills.filterValues { it.fields.deleted == 1 }
        erasedByUser += binned.values.map { it.fields.what }
        stored(projectId).bills -= binned.keys
    }
}
