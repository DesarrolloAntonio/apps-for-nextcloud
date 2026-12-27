package com.desarrollodroide.nextcloudapps.network.ktor.api.tripbook

import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.SessionInfo
import com.desarrollodroide.nextcloudapps.network.api.tripbook.TripbookMutation
import com.desarrollodroide.nextcloudapps.network.di.nextcloud.configureCommonPlugins
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.HttpTimeoutCapability
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class KtorTripbookApiTest {

    private val requests = mutableListOf<HttpRequestData>()

    private fun api(data: String, status: HttpStatusCode = HttpStatusCode.OK): KtorTripbookApi {
        val engine = MockEngine { request ->
            requests += request
            respond("""{"ocs":{"meta":{"status":"ok"},"data":$data}}""", status)
        }
        return KtorTripbookApi(HttpClient(engine) { install(HttpTimeout) }) {
            SessionInfo("https://cloud.example.com", "user", "password", "Basic abc")
        }
    }

    @Test
    fun `a server without Tripbook says nothing of it`() = runTest {
        assertNull(api("""{"version":{},"capabilities":{"notes":{"api_version":["1.3"]}}}""").capabilities())
        val installed = api("""{"capabilities":{"tripbook":{"apiVersion":"1.2","syncProtocol":1,"trips":true,"new":3}}}""")
        assertEquals(1 to true, installed.capabilities()!!.let { it.syncProtocol to it.trips })
    }

    @Test
    fun `a page keeps the types it does not know`() = runTest {
        val page = api("""{"cursor":42,"hasMore":true,"changes":{"places":[{"id":"a"}],"boats":[{"id":"b"}]},"deleted":{}}""")
            .pull(cursor = 7, limit = 500)
        assertEquals(42 to true, page.cursor.toInt() to page.hasMore)
        assertEquals(setOf("places", "boats"), page.changes.keys)
        val url = requests.single().url
        assertEquals("/ocs/v2.php/apps/tripbook/api/v1/sync/pull", url.encodedPath)
        assertEquals(listOf("7", "500", "json"), listOf("cursor", "limit", "format").map { url.parameters[it] })
        assertEquals("true", requests.single().headers["OCS-APIRequest"])
    }

    @Test
    fun `what the server has forgotten is sent back with the cursor and only if it said it`() = runTest {
        val page = api("""{"cursor":42,"hasMore":true,"purgedVersion":30}""").pull(cursor = 0, limit = 500)
        assertEquals(30L, page.purgedVersion)
        assertNull(requests.single().url.parameters["purgedVersion"])

        val old = api("""{"cursor":43}""").pull(page.cursor, limit = 500, purgedVersion = page.purgedVersion)
        assertEquals("30", requests.last().url.parameters["purgedVersion"])
        assertNull(old.purgedVersion)
    }

    @Test
    fun `a change says null when a field is emptied and when there is no version`() = runTest {
        val fields = JsonObject(mapOf("rating" to JsonNull, "name" to JsonPrimitive("Bled")))
        api("""{"results":[],"lastMutationId":3}""").push("client", listOf(TripbookMutation(3, "place", "id", "upsert", null, fields)))
        val sent = Json.parseToJsonElement(requests.single().body.toByteArray().decodeToString()).jsonObject
        val mutation = sent.getValue("mutations").jsonArray.single().jsonObject
        assertEquals("client", sent.getValue("clientId").jsonPrimitive.content)
        assertEquals(JsonNull, mutation["baseVersion"])
        assertEquals(fields, mutation["fields"])
    }

    @Test
    fun `only the trips with a link are shared`() = runTest {
        val trips = """[{"id":"a","shared":true},{"id":"b","shared":false},{"id":"c"}]"""
        assertEquals(setOf("a"), api(trips).sharedTripIds())
    }

    @Test
    fun `an image goes with its type and its length`() = runTest {
        val image = byteArrayOf(1, 2, 3, 4)
        api("""{"id":"p"}""").uploadPhoto("p", image, "image/webp")
        val request = requests.single()
        assertEquals(HttpMethod.Put, request.method)
        assertEquals("/ocs/v2.php/apps/tripbook/api/v1/photos/p/content", request.url.encodedPath)
        assertEquals(4L, request.body.contentLength)
        assertContentEquals(image, request.body.toByteArray())
        val types = listOfNotNull(request.body.contentType?.toString()) +
            request.headers.getAll(HttpHeaders.ContentType).orEmpty()
        assertTrue(types.isNotEmpty() && types.all { it == "image/webp" }, "the server refuses any other type: $types")
    }

    /** Of 8 MB, with less than half a megabit to send it. */
    @Test
    fun `a large photo is given the time it needs`() = runTest {
        api("""{"id":"p"}""").uploadPhoto("p", ByteArray(8_000_000), "image/jpeg")

        val timeout = requests.single().getCapabilityOrNull(HttpTimeoutCapability)?.requestTimeoutMillis ?: 0

        assertTrue(timeout >= 8_000_000 / 10, "it is cut after ${timeout / 1_000} s")
    }

    /** With the real configuration of the client, which asks again up to three times. */
    @Test
    fun `a photo that is cut is not sent again from the start`() = runTest {
        var sent = 0
        val engine = MockEngine {
            sent++
            throw IllegalStateException("cut").let { SocketTimeoutException("timeout", it) }
        }
        val client = HttpClient(engine) { configureCommonPlugins(Json) }
        val api = KtorTripbookApi(client) { SessionInfo("https://cloud.example.com", "user", "password", "Basic abc") }

        assertFailsWith<Exception> { api.uploadPhoto("p", byteArrayOf(1), "image/jpeg") }

        assertEquals(1, sent)
    }

    @Test
    fun `an error of the server keeps its code`() = runTest {
        val error = assertFailsWith<HttpException> { api("[]", HttpStatusCode.PayloadTooLarge).pull(0, 1) }
        assertEquals(413, error.statusCode)
    }
}
