package com.desarrollodroide.nextcloudapps.network.ktor.api.cospend

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.SessionInfo
import com.desarrollodroide.nextcloudapps.model.cospend.CospendLabel
import com.desarrollodroide.nextcloudapps.network.api.UnreadableAnswerException
import com.desarrollodroide.nextcloudapps.network.api.cospend.CospendApi
import com.desarrollodroide.nextcloudapps.network.api.cospend.CospendBillAnswer
import com.desarrollodroide.nextcloudapps.network.api.cospend.CospendBillFields
import com.desarrollodroide.nextcloudapps.network.api.cospend.CospendBillRow
import com.desarrollodroide.nextcloudapps.network.api.cospend.CospendBillsPage
import com.desarrollodroide.nextcloudapps.network.api.cospend.CospendProjectInfo
import com.desarrollodroide.nextcloudapps.network.api.cospend.CospendProjects
import com.desarrollodroide.nextcloudapps.network.api.cospend.CospendRefusedException
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudRequests
import com.desarrollodroide.nextcloudapps.network.ktor.OCS_BASE
import com.desarrollodroide.nextcloudapps.network.ktor.ocsData
import com.desarrollodroide.nextcloudapps.network.ktor.unauthorizedMeansNotAllowed
import io.ktor.client.HttpClient
import io.ktor.client.plugins.retry
import io.ktor.client.plugins.timeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.parameter
import io.ktor.client.request.setBody
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.encodeURLPathPart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

internal class KtorCospendApi(
    httpClient: HttpClient,
    sessionProvider: () -> SessionInfo,
) : CospendApi {

    private val logger = Logger.withTag("KtorCospendApi")
    private val requests = NextcloudRequests(httpClient, sessionProvider, OCS_BASE, logger, isOcs = true)

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        coerceInputValues = true
        explicitNulls = false
    }

    override suspend fun version(): String? {
        val data = requests.ocsData("ask what the server has", HttpMethod.Get, "/cloud/capabilities")
        val cospend = reading { (data.jsonObject["capabilities"] as? JsonObject)?.get("cospend") as? JsonObject }
        return cospend?.let { it.text("version").orEmpty() }
    }

    // The only one whose 401 is about the session: that is what it is asked for.
    override suspend fun userId(): String {
        val data = requests.ocsData("ask who the user is", HttpMethod.Get, "/cloud/user")
        return reading { data.jsonObject.getValue("id").jsonPrimitive.content }
    }

    override suspend fun projects(): CospendProjects {
        val data = cospend("fetch the projects", HttpMethod.Get, "/projects") { patiently() }
        return withContext(Dispatchers.Default) {
            val unreadable = mutableSetOf<String>()
            val projects = reading { data.values() }.mapNotNull { row ->
                row.readOrNull { it.toProject() } ?: null.also { row.idOrNull()?.let(unreadable::add) }
            }
            CospendProjects(projects, unreadable)
        }
    }

    override suspend fun project(projectId: String): CospendProjectInfo {
        val data = cospend("fetch a project", HttpMethod.Get, projectPath(projectId)) { patiently() }
        return reading { data.toProject() }
    }

    override suspend fun bills(projectId: String, changedAfter: Long?, inBin: Boolean): CospendBillsPage {
        val data = cospend("fetch the expenses", HttpMethod.Get, "${projectPath(projectId)}/bills") {
            changedAfter?.let { parameter("lastChanged", it) }
            if (inBin) parameter("deleted", 1)
            patiently()
        }
        // A project has thousands of them, and whoever asks may be the screen.
        return withContext(Dispatchers.Default) { reading { data.jsonObject.toPage() } }
    }

    override suspend fun bill(projectId: String, billId: Long): CospendBillAnswer {
        val data = try {
            cospend("fetch an expense", HttpMethod.Get, billPath(projectId, billId))
        } catch (e: HttpException) {
            if (e.statusCode == 404) return CospendBillAnswer.Gone else throw e
        }
        return data.readOrNull { it.toBill() }?.let { CospendBillAnswer.There(it) } ?: CospendBillAnswer.Unreadable
    }

    override suspend fun createBill(projectId: String, bill: CospendBillFields): Long {
        // Whole: up to 4.0.2 it refuses the ones that do not say whether they repeat.
        val fields = json.encodeToJsonElement(bill).jsonObject
            .filterKeys { it != "deleted" && (it != "repeatUntil" || bill.repeatUntil.isNotEmpty()) }
        val id = cospend("add an expense", HttpMethod.Post, "${projectPath(projectId)}/bills") {
            setBody(JsonObject(fields).toString())
        }
        return reading { id.jsonPrimitive.long }
    }

    override suspend fun editBill(projectId: String, billId: Long, fields: JsonObject) {
        cospend("change an expense", HttpMethod.Put, billPath(projectId, billId)) { setBody(fields.toString()) }
    }

    // One that has just been put back on another device would go to the bin the first time and away the second one.
    override suspend fun deleteBill(projectId: String, billId: Long) {
        cospend("delete an expense", HttpMethod.Delete, billPath(projectId, billId)) { retry { noRetry() } }
    }

    override suspend fun emptyBin(projectId: String) {
        cospend("empty the bin", HttpMethod.Delete, "${projectPath(projectId)}/trash-bin") { retry { noRetry() } }
    }

    private fun projectPath(projectId: String) = "/projects/${projectId.encodeURLPathPart()}"
    private fun billPath(projectId: String, billId: Long) = "${projectPath(projectId)}/bills/$billId"

    // ==================== Requests ====================

    /**
     * The server adds up every expense of every project each time: at home that can take a while. And a single time:
     * what the user has just written waits meanwhile, and it would wait for four of them.
     */
    private fun HttpRequestBuilder.patiently() {
        timeout {
            requestTimeoutMillis = LONG_TIMEOUT_MS
            socketTimeoutMillis = LONG_TIMEOUT_MS
        }
        retry { noRetry() }
    }

    private suspend fun cospend(
        what: String,
        method: HttpMethod,
        path: String,
        fill: HttpRequestBuilder.() -> Unit = {}
    ): JsonElement = requests.ocsData(what, method, "$COSPEND$path", ::refusalOf) {
        unauthorizedMeansNotAllowed()
        fill()
    }

    private fun refusalOf(status: HttpStatusCode, answer: String): Exception? =
        if (status == HttpStatusCode.BadRequest) CospendRefusedException(reasonIn(answer)) else null

    /** From 4.6 it is in the message; before, it was one of the values of the data, or nowhere. */
    private fun reasonIn(text: String): String? = try {
        val ocs = json.parseToJsonElement(text).jsonObject.getValue("ocs").jsonObject
        val message = (ocs["meta"] as? JsonObject)?.text("message")?.takeIf { it.isNotBlank() && it != "OK" }
        message ?: ocs.items("data")
            .firstNotNullOfOrNull { (it as? JsonPrimitive)?.contentOrNull }?.ifBlank { null }
    } catch (e: Exception) {
        null
    }

    // ==================== Reading ====================

    /** For what has to be there: without it nothing of the answer can be used. */
    private fun <T> reading(read: () -> T): T = try {
        read()
    } catch (e: IllegalArgumentException) {
        throw UnreadableAnswerException(e)
    } catch (e: NoSuchElementException) {
        throw UnreadableAnswerException(e)
    }

    /** For one of many: the others are as good without it. */
    private fun <T : Any> JsonElement.readOrNull(read: (JsonElement) -> T): T? = try {
        reading { read(this) }
    } catch (e: UnreadableAnswerException) {
        null.also { logger.w(e) { "Left out: it cannot be read" } }
    }

    private fun JsonElement.idOrNull(): String? = (this as? JsonObject)?.text("id")

    private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

    /** PHP writes an empty map as a list, and a list with a gap in it as a map. */
    private fun JsonElement.values(): Collection<JsonElement> = if (this is JsonObject) values else jsonArray

    private fun JsonObject.items(key: String): Collection<JsonElement> =
        this[key]?.takeIf { it !is JsonPrimitive }?.values().orEmpty()

    /** Which ones there are has to be there: without it all of them would seem deleted. */
    private fun JsonObject.toPage(): CospendBillsPage {
        val unreadable = mutableSetOf<Long>()
        val bills = items("bills").mapNotNull { row ->
            row.readOrNull { it.toBill() } ?: null.also { row.idOrNull()?.toLongOrNull()?.let(unreadable::add) }
        }
        return CospendBillsPage(
            bills = bills,
            allIds = getValue("allBillIds").values().map { it.jsonPrimitive.long }.toSet(),
            timestamp = getValue("timestamp").jsonPrimitive.long,
            unreadableIds = unreadable
        )
    }

    private fun JsonElement.toProject(): CospendProjectInfo {
        val dto = json.decodeFromJsonElement<ProjectDto>(this)
        val balance = (jsonObject["balance"] as? JsonObject)?.let { json.decodeFromJsonElement<Map<Long, Double>>(it) }
        return CospendProjectInfo(
            id = dto.id,
            name = dto.name,
            currency = dto.currencyname,
            lastChanged = dto.lastchanged,
            isDeletionDisabled = dto.deletiondisabled,
            isArchived = dto.archivedTs > 0,
            accessLevel = dto.myaccesslevel,
            members = dto.members.map { it.toMember() },
            categories = jsonObject.items("categories").toLabels(dto.categorysort),
            paymentModes = jsonObject.items("paymentmodes").toLabels(dto.paymentmodesort),
            balance = balance.orEmpty(),
            billCount = dto.billCount,
            binCount = dto.binCount,
            totalSpent = dto.totalSpent
        )
    }

    private fun Collection<JsonElement>.toLabels(sort: String): List<CospendLabel> {
        val labels = map { json.decodeFromJsonElement<LabelDto>(it) }.sortedBy { it.name.lowercase() }
        // Sorting keeps what is already in order among the ones that are the same.
        return (if (sort == SORT_BY_NAME) labels else labels.sortedBy { it.order }).map { it.toLabel() }
    }

    private fun JsonElement.toBill(): CospendBillRow = json.decodeFromJsonElement<BillDto>(this).toRow()

    private companion object {
        const val COSPEND = "/apps/cospend/api/v1"
        const val LONG_TIMEOUT_MS = 120_000L
        const val SORT_BY_NAME = "a"
    }
}
