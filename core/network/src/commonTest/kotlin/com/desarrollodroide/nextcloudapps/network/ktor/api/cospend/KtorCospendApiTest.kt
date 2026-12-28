package com.desarrollodroide.nextcloudapps.network.ktor.api.cospend

import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.cospend.CospendLabel
import com.desarrollodroide.nextcloudapps.model.cospend.CospendMember
import com.desarrollodroide.nextcloudapps.network.api.UnreadableAnswerException
import com.desarrollodroide.nextcloudapps.network.api.cospend.CospendBillAnswer
import com.desarrollodroide.nextcloudapps.network.api.cospend.CospendBillFields
import com.desarrollodroide.nextcloudapps.network.api.cospend.CospendRefusedException
import com.desarrollodroide.nextcloudapps.network.di.nextcloud.configureCommonPlugins
import com.desarrollodroide.nextcloudapps.network.di.nextcloud.reportRejectedSessionTo
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudNetworkSession
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class KtorCospendApiTest {

    private val requests = mutableListOf<HttpRequestData>()
    private val session = NextcloudNetworkSession().apply { initializeSession("https://cloud.example.org", "qa", "app-pw") }

    /** With the plugins of the app: what is repeated on its own matters here. */
    private fun apiAnswering(body: String, status: HttpStatusCode = HttpStatusCode.OK): KtorCospendApi {
        val engine = MockEngine { request ->
            requests += request
            respond(body, status)
        }
        val client = HttpClient(engine) { configureCommonPlugins(Json) }.reportRejectedSessionTo(session)
        return KtorCospendApi(client) { session.getSessionInfo() }
    }

    private fun api(data: String, status: HttpStatusCode = HttpStatusCode.OK, message: String = "OK") =
        apiAnswering("""{"ocs":{"meta":{"status":"ok","statuscode":200,"message":"$message"},"data":$data}}""", status)

    private suspend fun sentBody(): JsonObject =
        Json.parseToJsonElement(requests.single().body.toByteArray().decodeToString()).jsonObject

    private val project = """
        {"id":"trip","name":"Alpine Lakes","email":null,"autoexport":"n","lastchanged":1783929845,
         "deletiondisabled":false,"categorysort":"m","paymentmodesort":"a","currencyname":"€","archived_ts":null,
         "active_members":[],
         "members":[
           {"activated":true,"userid":"qa","name":"Ana","id":3,"weight":1,"color":{"r":255,"g":128,"b":0},"lastchanged":1},
           {"activated":false,"userid":null,"name":"Beto","id":4,"weight":2.5,"color":{"r":0,"g":0,"b":1},"lastchanged":1}],
         "balance":{"3":12.5,"4":-12.5},"nb_bills":7,"total_spent":340.25,"nb_trashbin_bills":2,"shares":[],
         "currencies":[],
         "categories":{
           "9":{"id":9,"projectid":"trip","name":"Food","color":"#ff0000","icon":"🍕","order":2},
           "8":{"id":8,"projectid":"trip","name":"Bed","color":null,"icon":null,"order":1}},
         "paymentmodes":{
           "5":{"id":5,"projectid":"trip","name":"cash","color":"#00ff00","icon":"💵","order":0,"old_id":"c"},
           "6":{"id":6,"projectid":"trip","name":"Card","color":"#0000ff","icon":"💳","order":0,"old_id":""}},
         "myaccesslevel":4}
    """.trimIndent()

    private fun bill(id: Int = 21, amount: String = "30.3") = """
        {"id":$id,"amount":$amount,"what":"Dinner","comment":"by the lake","timestamp":1783929845,"date":"2026-07-13",
         "payer_id":3,"owers":[{"id":4,"weight":1,"name":"Beto","activated":true}],"owerIds":[4,3],"repeat":"n",
         "paymentmode":"c","paymentmodeid":5,"categoryid":9,"lastchanged":1783929900,"repeatallactive":0,
         "repeatuntil":null,"repeatfreq":1,"deleted":0}
    """.trimIndent()

    // ==================== What the server has ====================

    @Test
    fun `a server without Cospend says nothing of it`() = runTest {
        assertNull(api("""{"version":{},"capabilities":{"notes":{"api_version":["1.3"]}}}""").version())
        assertEquals("4.6.1", api("""{"capabilities":{"cospend":{"version":"4.6.1"}}}""").version())
    }

    @Test
    fun `the user is who the server says and not who signs in`() = runTest {
        assertEquals("u-77", api("""{"id":"u-77","email":"qa@example.org"}""").userId())
        assertEquals("/ocs/v2.php/cloud/user", requests.single().url.encodedPath)
    }

    // ==================== Projects ====================

    @Test
    fun `a project comes with its members and its balance`() = runTest {
        val trip = api("[$project]").projects().projects.single()

        assertEquals("trip" to "Alpine Lakes", trip.id to trip.name)
        assertEquals("€", trip.currency)
        assertEquals(
            listOf(CospendMember(3, "Ana", "qa", 1.0, true, 0xFF8000), CospendMember(4, "Beto", null, 2.5, false, 1)),
            trip.members
        )
        assertEquals(mapOf(3L to 12.5, 4L to -12.5), trip.balance)
        assertEquals(listOf(7, 2, 4), listOf(trip.billCount, trip.binCount, trip.accessLevel))
        assertEquals(340.25, trip.totalSpent)
        assertEquals(1783929845, trip.lastChanged)
        assertFalse(trip.isArchived || trip.isDeletionDisabled)
        assertEquals("/ocs/v2.php/apps/cospend/api/v1/projects", requests.single().url.encodedPath)
        assertEquals("true", requests.single().headers["OCS-APIRequest"])
    }

    @Test
    fun `the categories come in the order that the project says`() = runTest {
        val trip = api(project).project("trip")
        assertEquals(listOf(CospendLabel(8, "Bed"), CospendLabel(9, "Food", "🍕", 0xFF0000)), trip.categories, "by hand")
        assertEquals(listOf("Card", "cash"), trip.paymentModes.map { it.name }, "by name")
    }

    @Test
    fun `a project with nothing yet is read too`() = runTest {
        // An empty map leaves the server as an empty list.
        val empty = """{"id":"new","name":"New","lastchanged":1,"deletiondisabled":true,"archived_ts":1783929845,
            "members":[],"balance":[],"categories":[],"paymentmodes":[],"myaccesslevel":1}"""
        val new = api("[$empty]").projects().projects.single()
        assertTrue(new.balance.isEmpty() && new.categories.isEmpty() && new.paymentModes.isEmpty())
        assertTrue(new.isDeletionDisabled && new.isArchived)
    }

    @Test
    fun `a project that cannot be read does not take the others with it`() = runTest {
        val answer = api("""[{"id":"odd","members":"what"},$project]""").projects()
        assertEquals(listOf("trip"), answer.projects.map { it.id })
        assertEquals(setOf("odd"), answer.unreadableIds, "it is there: it has not been deleted")
    }

    @Test
    fun `the id of a project goes whole in the address`() = runTest {
        api(project).project("a b/c")
        assertEquals("/ocs/v2.php/apps/cospend/api/v1/projects/a%20b%2Fc", requests.single().url.encodedPath)
    }

    // ==================== Expenses ====================

    @Test
    fun `an expense has the names it is written with`() = runTest {
        val page = api("""{"nb_bills":2,"bills":[${bill()}],"allBillIds":[21,22],"timestamp":1783930000}""").bills("trip")
        val dinner = page.bills.single()
        assertEquals(21L to 1783929900L, dinner.id to dinner.lastChanged)
        assertEquals(
            CospendBillFields(
                what = "Dinner", comment = "by the lake", amount = 30.3, payer = 3, payedFor = "3,4",
                timestamp = 1783929845, categoryId = 9, paymentModeId = 5
            ),
            dinner.fields
        )
        assertEquals(setOf(21L, 22L) to 1783930000L, page.allIds to page.timestamp)
        assertNull(requests.single().url.parameters["lastChanged"])
    }

    @Test
    fun `only what changed is asked for`() = runTest {
        val api = api("""{"nb_bills":0,"bills":[],"allBillIds":[],"timestamp":5}""")
        api.bills("trip", changedAfter = 1234)
        api.bills("trip", inBin = true)
        assertEquals("1234" to null, requests[0].url.parameters.let { it["lastChanged"] to it["deleted"] })
        assertEquals(null to "1", requests[1].url.parameters.let { it["lastChanged"] to it["deleted"] })
    }

    @Test
    fun `an expense that cannot be read does not take the others with it`() = runTest {
        val page = api("""{"bills":[${bill(id = 20, amount = "[]")},${bill()}],"allBillIds":[20,21],"timestamp":5}""").bills("trip")
        assertEquals(listOf(21L), page.bills.map { it.id })
        assertEquals(setOf(20L), page.unreadableIds)
    }

    @Test
    fun `an expense is there or not or cannot be read`() = runTest {
        assertEquals(CospendBillAnswer.Gone, api("[]", HttpStatusCode.NotFound).bill("trip", 21))
        assertEquals("Dinner", assertIs<CospendBillAnswer.There>(api(bill()).bill("trip", 21)).row.fields.what)
        assertEquals(CospendBillAnswer.Unreadable, api(bill(amount = "null")).bill("trip", 21), "it is not gone")
        assertEquals(CospendBillAnswer.Unreadable, api("[]").bill("trip", 21))
    }

    @Test
    fun `a list with a gap in it comes as a map and is read the same`() = runTest {
        assertEquals(listOf("trip"), api("""{"1":$project}""").projects().projects.map { it.id })
        val page = api("""{"bills":{"3":${bill()}},"allBillIds":{"3":21},"timestamp":5}""").bills("trip")
        assertEquals(listOf(21L) to setOf(21L), page.bills.map { it.id } to page.allIds)
    }

    @Test
    fun `an answer that is something else is not an empty one`() = runTest {
        // Taken for empty, every project and every expense would be deleted from the device.
        val page = apiAnswering("<html>Welcome to the hotel</html>")
        val calls = listOf<suspend () -> Any?>(
            { page.projects() }, { page.project("p") }, { page.bills("p") }, { page.bill("p", 1) },
            { page.createBill("p", CospendBillFields()) }, { page.version() }, { page.userId() },
            { api("null").projects() }, { api("\"soon\"").projects() }, { api("null").project("p") },
            { api("""{"bills":[],"timestamp":5}""").bills("p") }, { api("""{"bills":[],"allBillIds":[]}""").bills("p") },
            { api("null").createBill("p", CospendBillFields()) }
        )
        calls.forEachIndexed { index, call -> assertFailsWith<UnreadableAnswerException>("call $index") { call() } }
    }

    @Test
    fun `without the app nothing is taken for deleted`() = runTest {
        // It is off because an update of the server does not support it yet. The server says it with the 404 of anything.
        val off = apiAnswering(
            """{"ocs":{"meta":{"status":"failure","statuscode":998,"message":"Invalid query"},"data":[]}}""",
            HttpStatusCode.NotFound
        )
        val calls = listOf<suspend () -> Any?>({ off.projects() }, { off.bills("p") }, { off.bill("p", 1) })
        calls.forEachIndexed { index, call ->
            assertEquals(503, assertFailsWith<HttpException>("call $index") { call() }.statusCode)
        }
    }

    @Test
    fun `a new expense goes with everything that old servers ask for`() = runTest {
        val id = api("345").createBill("trip", CospendBillFields(what = "Taxi", amount = 12.0, payer = 3, payedFor = "3,4", timestamp = 9))
        assertEquals(345, id)
        val request = requests.single()
        assertEquals(HttpMethod.Post to "/ocs/v2.php/apps/cospend/api/v1/projects/trip/bills", request.method to request.url.encodedPath)
        val sent = sentBody()
        assertEquals("n", sent["repeat"]?.jsonPrimitive?.content)
        assertEquals(listOf("Taxi", "", "3", "3,4", "9", "0", "0", "0", "1"),
            listOf("what", "comment", "payer", "payedFor", "timestamp", "categoryId", "paymentModeId", "repeatAllActive", "repeatFreq")
                .map { sent[it]?.jsonPrimitive?.content })
        assertEquals(12.0, sent["amount"]?.jsonPrimitive?.doubleOrNull)
        assertFalse("deleted" in sent, "it is not something that a new one takes")
        assertFalse("repeatUntil" in sent, "nothing to say")
    }

    @Test
    fun `an edit only says what it changes`() = runTest {
        api("21").editBill("trip", 21, JsonObject(mapOf("comment" to JsonPrimitive(""), "deleted" to JsonPrimitive(1))))
        assertEquals(HttpMethod.Put, requests.single().method)
        assertEquals("/ocs/v2.php/apps/cospend/api/v1/projects/trip/bills/21", requests.single().url.encodedPath)
        assertEquals(setOf("comment", "deleted"), sentBody().keys)
    }

    @Test
    fun `what the server refuses says why in the versions that tell`() = runTest {
        suspend fun reasonOf(data: String, message: String) = assertFailsWith<CospendRefusedException> {
            api(data, HttpStatusCode.BadRequest, message).editBill("trip", 1, JsonObject(emptyMap()))
        }.reason
        assertEquals("Payer is not valid", reasonOf("[]", "Payer is not valid"), "from 4.6")
        assertEquals("Not a valid choice", reasonOf("""{"payer":"Not a valid choice"}""", ""), "before")
        assertNull(reasonOf("[]", ""))
    }

    @Test
    fun `any other failure keeps its code`() = runTest {
        val error = assertFailsWith<HttpException> { api("[]", HttpStatusCode.Forbidden).deleteBill("trip", 1) }
        assertEquals(403, error.statusCode)
    }

    // ==================== Asking twice ====================

    @Test
    fun `deleting is never repeated on its own`() = runTest {
        // The first one could have moved it to the bin, and the second one would delete it for good.
        assertFailsWith<HttpException> { api("[]", HttpStatusCode.InternalServerError).deleteBill("trip", 1) }
        assertEquals(1, requests.size)
        assertEquals("/ocs/v2.php/apps/cospend/api/v1/projects/trip/bills/1", requests.single().url.encodedPath)
    }

    @Test
    fun `creating is never repeated on its own`() = runTest {
        assertFailsWith<HttpException> { api("[]", HttpStatusCode.InternalServerError).createBill("trip", CospendBillFields()) }
        assertEquals(1, requests.size)
    }

    @Test
    fun `what takes long is asked for a single time`() = runTest {
        // Whoever has just written an expense waits behind it.
        val failing = api("[]", HttpStatusCode.InternalServerError)
        val calls = listOf<suspend () -> Any?>({ failing.projects() }, { failing.project("p") }, { failing.bills("p") })
        calls.forEachIndexed { index, call ->
            requests.clear()
            assertFailsWith<HttpException> { call() }
            assertEquals(1, requests.size, "call $index")
        }
        requests.clear()
        assertFailsWith<HttpException> { failing.bill("p", 1) }
        assertEquals(4, requests.size, "one expense is nothing")
    }

    // ==================== 401 ====================

    @Test
    fun `not being allowed in a project does not close the session`() = runTest {
        val api = apiAnswering("""{"message":"Insufficient access level"}""", HttpStatusCode.Unauthorized)
        val calls = listOf<suspend () -> Any?>(
            { api.projects() }, { api.project("p") }, { api.bills("p") }, { api.bill("p", 1) },
            { api.createBill("p", CospendBillFields()) }, { api.editBill("p", 1, JsonObject(emptyMap())) },
            { api.deleteBill("p", 1) }, { api.emptyBin("p") }
        )
        calls.forEachIndexed { index, call ->
            assertEquals(401, assertFailsWith<HttpException>("call $index") { call() }.statusCode)
            assertFalse(session.rejected.value, "call $index")
        }
    }

    @Test
    fun `not being the user any more closes it`() = runTest {
        assertFailsWith<HttpException> { api("[]", HttpStatusCode.Unauthorized).userId() }
        assertTrue(session.rejected.value)
    }
}
