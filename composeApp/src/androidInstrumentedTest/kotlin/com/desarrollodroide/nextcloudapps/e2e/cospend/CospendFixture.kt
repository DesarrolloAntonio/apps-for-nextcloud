package com.desarrollodroide.nextcloudapps.e2e.cospend

import android.util.Base64
import com.desarrollodroide.nextcloudapps.domain.repository.cospend.CospendRepository
import com.desarrollodroide.nextcloudapps.domain.repository.nextcloud.AuthRepository
import com.desarrollodroide.nextcloudapps.domain.sync.CospendSyncManagerContract
import com.desarrollodroide.nextcloudapps.e2e.deck.E2ETestConfig
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.cospend.CospendBill
import com.desarrollodroide.nextcloudapps.model.cospend.CospendProject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.koin.core.context.GlobalContext
import java.util.concurrent.TimeUnit

/**
 * What the Cospend tests work with. It is made and looked at **without the app**, as another device of the user would,
 * and it only touches the projects that start with [PREFIX]: the rest of the account is not of the tests.
 */
object CospendFixture {

    const val PREFIX = "QA_cospend_"

    private val koin get() = GlobalContext.get()
    private val repository: CospendRepository get() = koin.get()
    private val sync: CospendSyncManagerContract get() = koin.get()

    // ==================== What the app has ====================

    private fun <T> withAccount(block: suspend (NextcloudAccount) -> T): T = runBlocking {
        block(checkNotNull(koin.get<AuthRepository>().getCurrentSession()) { "There is no session open" })
    }

    fun sync() = withAccount { sync.sync(it).getOrThrow() }

    fun forgetEverythingHere() = runBlocking { repository.clearLocalCache() }

    fun pending(): Int = withAccount { sync.observePendingSyncCount(it).first() }

    fun project(id: String): CospendProject? =
        withAccount { account -> repository.observeProjects(account).first().firstOrNull { it.id == id } }

    fun bills(projectId: String): List<CospendBill> = withAccount { repository.observeBills(it, projectId).first() }

    fun bill(projectId: String, what: String): CospendBill =
        checkNotNull(bills(projectId).firstOrNull { it.what == what }) { "There is no $what on the device" }

    // ==================== What the server has ====================

    private val client = OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS).build()

    /** The data of the answer, or null if it does not go well. */
    private fun ask(method: String, path: String, body: Map<String, Any?>? = null): JsonElement? {
        val account = E2ETestConfig.accountA
        val basic = Base64.encodeToString("${account.username}:${account.appPassword}".toByteArray(), Base64.NO_WRAP)
        val json = body?.let { fields -> JsonObject(fields.mapValues { it.value.toJson() }).toString() }
        val request = Request.Builder().url("${E2ETestConfig.serverUrl}/ocs/v2.php/$path")
            .header("Authorization", "Basic $basic")
            .header("OCS-APIRequest", "true")
            .header("Accept", "application/json")
            .method(method, json?.toRequestBody("application/json".toMediaType()))
            .build()
        // A connection each time: the ones from before the network was taken away look alive, and nobody answers in them.
        // A pool that keeps none would close it with the last byte, sometimes before the answer has been read.
        val pool = ConnectionPool()
        return try {
            client.newBuilder().connectionPool(pool).build().newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                Json.parseToJsonElement(response.body!!.string()).jsonObject.getValue("ocs").jsonObject["data"]
            }
        } finally {
            pool.evictAll()
        }
    }

    private fun Any?.toJson(): JsonElement = when (this) {
        null -> JsonNull
        is Number -> JsonPrimitive(this)
        is Boolean -> JsonPrimitive(this)
        else -> JsonPrimitive(toString())
    }

    private const val API = "apps/cospend/api/v1"

    private fun must(method: String, path: String, body: Map<String, Any?>? = null): JsonElement =
        checkNotNull(ask(method, path, body)) { "The server did not take $method $path" }

    /** The id of the account the tests sign in with. */
    fun userId(): String = must("GET", "cloud/user").jsonObject.getValue("id").jsonPrimitive.content

    /** A project where the user is Ana. Returns its id, and the ones of [members] by their names. */
    fun createProject(name: String, vararg members: String): Pair<String, Map<String, Long>> {
        val id = must("POST", "$API/projects", mapOf("id" to PREFIX + name, "name" to PREFIX + name))
            .jsonObject.getValue("id").jsonPrimitive.content
        check(id.startsWith(PREFIX))
        val ids = (listOf("Ana") + members).associateWith { member ->
            val user = if (member == "Ana") mapOf("userId" to userId()) else emptyMap()
            must("POST", "$API/projects/$id/members", mapOf("name" to member) + user)
                .jsonObject.getValue("id").jsonPrimitive.long
        }
        return id to ids
    }

    fun setWeight(projectId: String, memberId: Long, weight: Double) {
        must("PUT", "$API/projects/$projectId/members/$memberId", mapOf("weight" to weight))
    }

    fun addElsewhere(
        projectId: String, what: String, amount: Double, payer: Long, owers: Collection<Long>, daysAgo: Int = 0
    ): Long =
        must(
            "POST", "$API/projects/$projectId/bills",
            mapOf(
                "what" to what, "amount" to amount, "payer" to payer, "payedFor" to owers.joinToString(","),
                "repeat" to "n",
                "timestamp" to System.currentTimeMillis() / 1000 - daysAgo * 86_400L
            )
        ).jsonPrimitive.long

    fun changeElsewhere(projectId: String, billId: Long, vararg fields: Pair<String, Any>) {
        must("PUT", "$API/projects/$projectId/bills/$billId", fields.toMap())
    }

    /** The first time it goes to the bin, and the second one it is gone. */
    fun deleteElsewhere(projectId: String, billId: Long) {
        must("DELETE", "$API/projects/$projectId/bills/$billId")
    }

    /** The expenses that are not in the bin, or the ones that are. */
    fun onServer(projectId: String, inBin: Boolean = false): List<ServerBill> =
        must("GET", "$API/projects/$projectId/bills" + if (inBin) "?deleted=1" else "")
            .jsonObject.getValue("bills").jsonArray
            .map { it.jsonObject }.map { bill ->
                ServerBill(
                    id = bill.getValue("id").jsonPrimitive.long,
                    what = bill.getValue("what").jsonPrimitive.content,
                    amount = bill.getValue("amount").jsonPrimitive.double,
                    payer = bill.getValue("payer_id").jsonPrimitive.long,
                    owers = bill.getValue("owerIds").jsonArray.map { it.jsonPrimitive.long }.toSet(),
                    comment = bill["comment"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    categoryId = bill.getValue("categoryid").jsonPrimitive.long
                )
            }

    data class ServerBill(
        val id: Long, val what: String, val amount: Double, val payer: Long, val owers: Set<Long>, val comment: String,
        val categoryId: Long
    )

    /** What each member gets back or owes, as the web shows it. */
    fun balancesOnServer(projectId: String): Map<Long, Double> =
        must("GET", "$API/projects/$projectId").jsonObject.getValue("balance").jsonObject
            .map { (id, balance) -> id.toLong() to balance.jsonPrimitive.double }.toMap()

    /** @param level 1 to look, 2 to write expenses. */
    fun shareWithB(projectId: String, level: Int): Int {
        val share = must(
            "POST", "$API/projects/$projectId/user-share",
            mapOf("userId" to E2ETestConfig.accountB.username, "accessLevel" to level)
        ).jsonObject
        return share.getValue("id").jsonPrimitive.int
    }

    fun stopSharing(projectId: String, shareId: Int) {
        must("DELETE", "$API/projects/$projectId/user-share/$shareId")
    }

    /** Deletes every project of the tests. */
    fun clean() {
        val projects = ask("GET", "$API/projects") as? JsonArray ?: return
        projects.map { it.jsonObject.getValue("id").jsonPrimitive.content }.filter { it.startsWith(PREFIX) }
            .forEach { ask("DELETE", "$API/projects/$it") }
    }
}
