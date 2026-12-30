package com.desarrollodroide.nextcloudapps.data.tripbook

import com.desarrollodroide.nextcloudapps.model.HttpException
import com.desarrollodroide.nextcloudapps.model.tripbook.TripRoute
import com.desarrollodroide.nextcloudapps.network.api.tripbook.TripbookApi
import com.desarrollodroide.nextcloudapps.network.api.tripbook.TripbookCapabilities
import com.desarrollodroide.nextcloudapps.network.api.tripbook.TripbookMutation
import com.desarrollodroide.nextcloudapps.network.api.tripbook.TripbookPullPage
import com.desarrollodroide.nextcloudapps.network.api.tripbook.TripbookPushResponse
import com.desarrollodroide.nextcloudapps.network.api.tripbook.TripbookPushResult
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * A server that follows the protocol: the rules of `PushService`, `EntityWriter` and `PullService` of Tripbook, with
 * just the validation the tests need.
 */
internal class FakeTripbookServer : TripbookApi {

    class Row(val type: TripbookType, var fields: JsonObject, var version: Long, val fieldVersions: MutableMap<String, Long>, var deleted: Boolean = false)

    val rows = linkedMapOf<Pair<TripbookType, String>, Row>()
    var clock = 0L
    val clients = mutableMapOf<String, Long>()
    private val results = mutableMapOf<Pair<String, Long>, TripbookPushResult>()
    val received = mutableListOf<List<TripbookMutation>>()
    var shared = emptySet<String>()

    /** Runs when a request arrives, before anything is applied. */
    var onPush: suspend (List<TripbookMutation>) -> Unit = {}

    /** The changes are applied and the answer does not arrive. */
    var loseNextAnswer = false
    var stopAt: (TripbookMutation) -> Boolean = { false }
    var malformed: (TripbookMutation) -> Boolean = { false }
    var maxBytes = 2 * 1024 * 1024
    var resetBelow = -1L

    /** As the ones before 0.8.3: it does not say what it has forgotten, nor listens to what the phone knew of it. */
    var isOld = false
    var forgetResults = false

    /** The answer to something sent again comes without its row, as the real one does with the long ones. */
    var repeatsWithoutRow = false

    override suspend fun capabilities() = TripbookCapabilities("1.0", 1, true)
    /** What the routing service would say, by trip. */
    val routes = mutableMapOf<String, TripRoute>()

    override suspend fun route(tripId: String): TripRoute {
        onRoute()
        return routes[tripId] ?: throw HttpException(404, "no trip")
    }

    val images = mutableMapOf<String, ByteArray>()

    override suspend fun uploadPhoto(photoId: String, bytes: ByteArray, mime: String) {
        onUpload(photoId)
        uploadFailure?.let { throw it }
        if (row(TripbookType.PHOTO, photoId) == null) throw HttpException(404, "Failed to upload a photo: 404 Not Found")
        images[photoId] = bytes
        edit(TripbookType.PHOTO, photoId, "fileId" to JsonPrimitive(images.size), "mime" to JsonPrimitive(mime))
    }

    /** What the next images are answered with, or null if they are taken. */
    var uploadFailure: Exception? = null

    /** Run when each request arrives: one that throws here has not done anything. */
    var onUpload: suspend (photoId: String) -> Unit = {}
    var onRoute: suspend () -> Unit = {}
    var onPull: suspend () -> Unit = {}

    /** The previews it has been asked for. */
    val previews = mutableListOf<String>()
    var previewFailure: (String) -> Exception? = { null }

    override suspend fun image(path: String): ByteArray {
        previews += path
        previewFailure(path)?.let { throw it }
        return ByteArray(100)
    }

    override suspend fun sharedTripIds() = shared

    fun row(type: TripbookType, id: String): JsonObject? = rows[type to id]?.takeIf { !it.deleted }?.fields

    /** Somebody changes it on the web. */
    fun edit(type: TripbookType, id: String, vararg changes: Pair<String, JsonElement>) {
        write(rows.getValue(type to id), mapOf(*changes), ++clock)
    }

    fun add(type: TripbookType, id: String, vararg fields: Pair<String, JsonElement>) {
        val version = ++clock
        rows[type to id] = Row(type, JsonObject(mapOf(*fields) + identity(id, version)), version, fields.associate { it.first to version }.toMutableMap())
    }

    fun delete(type: TripbookType, id: String) = tombstone(type, id, ++clock)

    private fun identity(id: String, version: Long) = mapOf(
        "id" to JsonPrimitive(id), "version" to JsonPrimitive(version), "deleted" to JsonPrimitive(false),
        "createdAt" to JsonPrimitive("2026-07-01T00:00:00+00:00"), "updatedAt" to JsonPrimitive("2026-07-01T00:00:00+00:00")
    )

    private fun write(row: Row, changes: Map<String, JsonElement>, version: Long) {
        row.fields = JsonObject(row.fields + changes + ("version" to JsonPrimitive(version)))
        row.version = version
        changes.keys.forEach { row.fieldVersions[it] = version }
        // A hidden photo is not the cover of anything.
        if (row.type == TripbookType.TRIP_PHOTO && row.fields.string("hidden") == "true") rows.values
            .filter { it.type == TripbookType.TRIP && !it.deleted && it.fields.string("coverPhotoId") == row.fields.string("id") }
            .forEach { write(it, mapOf("coverPhotoId" to JsonNull), version) }
    }

    private fun tombstone(type: TripbookType, id: String, version: Long) {
        val row = rows.getValue(type to id)
        row.deleted = true
        row.version = version
        rows.values.filter { !it.deleted }.forEach { other ->
            val refs = other.type.referencesIn(other.fields).filterValues { it == (type to id) }.keys
            when {
                refs.any { it in other.type.requiredFields || it == other.type.parentField } -> { other.deleted = true; other.version = version }
                refs.isNotEmpty() -> write(other, withCoupled(refs, other.fields.keys).associateWith { if (it == "category") JsonPrimitive("general") else JsonNull }, version)
            }
        }
    }

    override suspend fun pull(cursor: Long, limit: Int, purgedVersion: Long?): TripbookPullPage {
        onPull()
        val purged = resetBelow + 1
        val knowsOfIt = !isOld && purgedVersion != null && purgedVersion >= purged
        if (cursor in 1..resetBelow && !knowsOfIt || cursor > clock) return TripbookPullPage(cursor = 0, reset = true)
        val changed = rows.values.filter { it.version > cursor }.sortedBy { it.version }
        // A page never splits a version, so it can bring more than the limit.
        val last = changed.getOrNull(limit - 1)?.version ?: Long.MAX_VALUE
        val page = changed.filter { it.version <= last }
        val hasMore = page.size < changed.size
        fun of(deleted: Boolean) = TripbookType.synced.associate { type ->
            type.plural to JsonArray(page.filter { it.type == type && it.deleted == deleted }.map { if (deleted) it.fields.getValue("id") else it.fields })
        }
        return TripbookPullPage(
            cursor = if (hasMore) page.last().version else maxOf(clock, cursor),
            hasMore = hasMore,
            purgedVersion = purged.takeIf { !isOld },
            changes = of(deleted = false) + ("futureThings" to JsonArray(listOf(JsonObject(mapOf("id" to JsonPrimitive("x")))))),
            deleted = of(deleted = true)
        )
    }

    override suspend fun push(clientId: String, mutations: List<TripbookMutation>): TripbookPushResponse {
        received += mutations
        check(mutations.size <= 200) { "too many" }
        check(mutations.zipWithNext().all { (a, b) -> a.mutationId < b.mutationId }) { "ids out of order" }
        if (mutations.sumOf { it.fields.toString().length + 200 } > maxBytes) throw HttpException(413, "too large")
        if (mutations.any(malformed)) throw HttpException(400, "malformed")
        onPush(mutations)
        val answers = mutableListOf<TripbookPushResult>()
        for (mutation in mutations) {
            val last = clients[clientId] ?: 0
            if (mutation.mutationId <= last) {
                answers += results[clientId to mutation.mutationId]?.takeIf { !forgetResults }
                    ?.let { if (repeatsWithoutRow && it.status == "applied") it.copy(server = null) else it }?.copy(replayed = true)
                    ?: TripbookPushResult(mutation.mutationId, "expired", reason = "result_purged", replayed = true)
                continue
            }
            if (stopAt(mutation)) break
            val result = apply(mutation)
            results[clientId to mutation.mutationId] = result
            clients[clientId] = mutation.mutationId
            answers += result
        }
        if (loseNextAnswer) {
            loseNextAnswer = false
            throw IllegalStateException("connection lost")
        }
        return TripbookPushResponse(answers, clients[clientId] ?: 0)
    }

    private fun apply(m: TripbookMutation): TripbookPushResult {
        val type = TripbookType.entries.first { it.wire == m.type }
        val current = rows[type to m.id]
        fun rejected(reason: String, server: JsonObject? = null) = TripbookPushResult(m.mutationId, "rejected", reason = reason, server = server)
        fun applied(row: Row, conflicts: List<String> = emptyList()) =
            TripbookPushResult(m.mutationId, if (conflicts.isEmpty()) "applied" else "conflict", row.version, conflictFields = conflicts, server = row.fields)

        if (m.op == "delete") {
            if (current == null) return rejected("not_found")
            if (!current.deleted) tombstone(type, m.id, ++clock)
            return applied(current)
        }
        if (current == null && m.baseVersion != null) return rejected("deleted")
        if (current?.deleted == true) return rejected("deleted", current.fields)

        val errors = buildMap {
            if (current == null) type.requiredFields.filter { it !in m.fields && it != "placeId" }.forEach { put(it, "required") }
            if ("name" in m.fields && type != TripbookType.STOP && m.fields.string("name").isNullOrBlank()) put("name", "must be 1-255 characters")
            m.fields.string("link")?.let { if (!it.startsWith("http")) put("link", "must be a URL") }
            m.fields.string("category")?.let { if (it.length == 36 && row(TripbookType.CATEGORY, it) == null) put("category", "unknown") }
            m.fields.string("coverPhotoId")?.let { cover ->
                val photo = row(if (type == TripbookType.TRIP) TripbookType.TRIP_PHOTO else TripbookType.PHOTO, cover)
                if (photo == null || photo.string("hidden") == "true") put("coverPhotoId", "must be a live photo")
            }
            if (type == TripbookType.TRIP_PHOTO) m.fields.string("stopId")
                ?.let { if (row(TripbookType.STOP, it) == null) put("stopId", "must be a stop of the same trip") }
            m.fields.keys.filter { it !in type.writableFields }.forEach { put(it, "unknown field") }
        }
        if (errors.isNotEmpty()) return rejected("validation", JsonObject(mapOf("errors" to JsonObject(errors.mapValues { JsonPrimitive(it.value) }))))
        val checked = setOf("category", "coverPhotoId", "stopId")
        val lost = type.referencesIn(m.fields).any { (field, target) -> field !in checked && row(target.first, target.second) == null }
        if (lost) return rejected("not_found")
        if (type == TripbookType.MEMBERSHIP && current == null) {
            rows.values.firstOrNull { !it.deleted && it.type == type && it.fields.string("placeId") == m.fields.string("placeId") && it.fields.string("collectionId") == m.fields.string("collectionId") }
                ?.let { return rejected("duplicate", it.fields) }
        }

        if (current == null) {
            add(type, m.id, *m.fields.map { it.key to it.value }.toTypedArray())
            return applied(rows.getValue(type to m.id))
        }
        val clash = m.fields.filter { (field, value) ->
            !sameValue(current.fields[field], value) && (m.baseVersion == null || (current.fieldVersions[field] ?: 0) > m.baseVersion!!)
        }.keys
        val conflicts = withCoupled(clash, m.fields.keys)
        val changes = m.fields.filter { (field, value) -> field !in conflicts && !sameValue(current.fields[field], value) }
        if (changes.isNotEmpty()) write(current, changes, ++clock)
        return applied(current, m.fields.keys.filter { it in conflicts })
    }
}
