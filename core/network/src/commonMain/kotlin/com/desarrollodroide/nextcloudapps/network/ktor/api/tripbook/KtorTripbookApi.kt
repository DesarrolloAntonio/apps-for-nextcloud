package com.desarrollodroide.nextcloudapps.network.ktor.api.tripbook

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.model.SessionInfo
import com.desarrollodroide.nextcloudapps.model.tripbook.TripRoute
import com.desarrollodroide.nextcloudapps.network.api.tripbook.TripbookApi
import com.desarrollodroide.nextcloudapps.network.api.tripbook.TripbookCapabilities
import com.desarrollodroide.nextcloudapps.network.api.tripbook.TripbookMutation
import com.desarrollodroide.nextcloudapps.network.api.tripbook.TripbookPullPage
import com.desarrollodroide.nextcloudapps.network.api.tripbook.TripbookPushResponse
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudRequests
import com.desarrollodroide.nextcloudapps.network.ktor.OCS_BASE
import com.desarrollodroide.nextcloudapps.network.ktor.ocsData
import io.ktor.client.HttpClient
import io.ktor.client.plugins.retry
import io.ktor.client.plugins.timeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.parameter
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsBytes
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.content.ByteArrayContent
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

internal class KtorTripbookApi(httpClient: HttpClient, sessionProvider: () -> SessionInfo) : TripbookApi {

    private val logger = Logger.withTag("KtorTripbookApi")
    private val requests = NextcloudRequests(httpClient, sessionProvider, OCS_BASE, logger, isOcs = true)

    /** The images say their whole path. */
    private val images = NextcloudRequests(httpClient, sessionProvider, basePath = "", logger, isOcs = true)

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        coerceInputValues = true
    }

    override suspend fun capabilities(): TripbookCapabilities? {
        val data = requests.ocsData("ask what the server has", HttpMethod.Get, "/cloud/capabilities").jsonObject
        val tripbook = (data["capabilities"] as? JsonObject)?.get("tripbook") as? JsonObject ?: return null
        return json.decodeFromJsonElement(tripbook)
    }

    override suspend fun pull(cursor: Long, limit: Int, purgedVersion: Long?): TripbookPullPage =
        json.decodeFromJsonElement(
            requests.ocsData("fetch the changes", HttpMethod.Get, "$TRIPBOOK/sync/pull") {
                parameter("cursor", cursor)
                parameter("limit", limit)
                parameter("purgedVersion", purgedVersion)
                patiently()
            }
        )

    override suspend fun push(clientId: String, mutations: List<TripbookMutation>): TripbookPushResponse =
        json.decodeFromJsonElement(
            requests.ocsData("send the changes", HttpMethod.Post, "$TRIPBOOK/sync/push") {
                setBody(json.encodeToString(PushRequest(clientId, mutations)))
                patiently()
            }
        )

    override suspend fun sharedTripIds(): Set<String> =
        (requests.ocsData("fetch the shared trips", HttpMethod.Get, "$TRIPBOOK/trips") as? JsonArray).orEmpty()
            .map { it.jsonObject }
            .filter { it["shared"]?.jsonPrimitive?.booleanOrNull == true }
            .mapNotNull { it["id"]?.jsonPrimitive?.contentOrNull }
            .toSet()

    override suspend fun route(tripId: String): TripRoute = json.decodeFromJsonElement(
        requests.ocsData("fetch the route", HttpMethod.Get, "$TRIPBOOK/trips/$tripId/route") { patiently() }
    )

    override suspend fun image(path: String): ByteArray =
        images.send("fetch a photo", HttpMethod.Get, path) { patiently() }.bodyAsBytes()

    // Whole and not as a stream: without a length known beforehand the server refuses it. And a single time: one that is
    // cut would start from nothing again and again, with the data of the user, while the others wait behind it.
    override suspend fun uploadPhoto(photoId: String, bytes: ByteArray, mime: String) {
        requests.ocsData("upload a photo", HttpMethod.Put, "$TRIPBOOK/photos/$photoId/content") {
            setBody(ByteArrayContent(bytes, ContentType.parse(mime)))
            patiently(more = bytes.size / SLOWEST_BYTES_PER_MS)
            retry { noRetry() }
        }
    }

    /** A batch is up to 200 changes, each in its own transaction: a home server can take a while. */
    private fun HttpRequestBuilder.patiently(more: Long = 0) = timeout {
        requestTimeoutMillis = SYNC_TIMEOUT_MS + more
        socketTimeoutMillis = SYNC_TIMEOUT_MS
    }

    @Serializable
    private data class PushRequest(val clientId: String, val mutations: List<TripbookMutation>)

    private companion object {
        const val SYNC_TIMEOUT_MS = 120_000L

        /** 10 KB/s: a connection that can still be used. */
        const val SLOWEST_BYTES_PER_MS = 10L
    }
}
