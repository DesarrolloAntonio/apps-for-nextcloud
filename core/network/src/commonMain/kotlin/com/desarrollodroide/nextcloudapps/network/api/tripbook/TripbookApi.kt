package com.desarrollodroide.nextcloudapps.network.api.tripbook

import com.desarrollodroide.nextcloudapps.model.tripbook.TripRoute
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * The sync channel of Tripbook (`docs/sync-protocol.md` in its repository).
 *
 * Rows travel as plain JSON objects on purpose: the server may add fields and entity types without changing the
 * protocol, and what this version of the app does not know has to be kept, not dropped.
 */
interface TripbookApi {

    /** What the server says about Tripbook, or null if it does not have it. */
    suspend fun capabilities(): TripbookCapabilities?

    /** [purgedVersion] is the one of the page that gave [cursor]: they go together. */
    suspend fun pull(cursor: Long, limit: Int, purgedVersion: Long? = null): TripbookPullPage

    suspend fun push(clientId: String, mutations: List<TripbookMutation>): TripbookPushResponse

    /** The ids of the trips that have a public link. The sync does not say it. */
    suspend fun sharedTripIds(): Set<String>

    /** The way by road between the stops of a trip. It can take a while: the server asks a routing service. */
    suspend fun route(tripId: String): TripRoute

    /** An image of the server, from the path the photos give. */
    suspend fun image(path: String): ByteArray

    /** The image of a photo of a place, whose row the server already has. */
    suspend fun uploadPhoto(photoId: String, bytes: ByteArray, mime: String)
}

@Serializable
data class TripbookCapabilities(
    val apiVersion: String = "",
    val syncProtocol: Int = 0,
    val trips: Boolean = false,
)

@Serializable
data class TripbookPullPage(
    val cursor: Long,
    val hasMore: Boolean = false,
    val reset: Boolean = false,
    /** The newest deletion the server has forgotten. The servers before 0.8.3 do not say it. */
    val purgedVersion: Long? = null,
    /** By plural name (`places`, `trips`…): a list of rows, except `settings`, which is one object or null. */
    val changes: Map<String, JsonElement> = emptyMap(),
    val deleted: Map<String, JsonElement> = emptyMap(),
)

@Serializable
data class TripbookMutation(
    val mutationId: Long,
    val type: String,
    val id: String,
    val op: String,
    val baseVersion: Long?,
    val fields: JsonObject,
)

@Serializable
data class TripbookPushResponse(
    val results: List<TripbookPushResult> = emptyList(),
    val lastMutationId: Long = 0,
)

@Serializable
data class TripbookPushResult(
    val mutationId: Long,
    val status: String,
    val version: Long? = null,
    val reason: String? = null,
    val conflictFields: List<String> = emptyList(),
    /** The row after the change, or `{"errors": {...}}` when it is not valid. */
    val server: JsonObject? = null,
    val replayed: Boolean = false,
)
