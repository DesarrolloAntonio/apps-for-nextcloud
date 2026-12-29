package com.desarrollodroide.nextcloudapps.network.ktor.api.tripbook

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.model.SessionInfo
import com.desarrollodroide.nextcloudapps.model.tripbook.FoundLocation
import com.desarrollodroide.nextcloudapps.model.tripbook.HomePoint
import com.desarrollodroide.nextcloudapps.model.tripbook.ImmichAlbum
import com.desarrollodroide.nextcloudapps.model.tripbook.ImmichStatus
import com.desarrollodroide.nextcloudapps.model.tripbook.PhotoAlbum
import com.desarrollodroide.nextcloudapps.model.tripbook.PhotoFolder
import com.desarrollodroide.nextcloudapps.model.tripbook.PhotoImport
import com.desarrollodroide.nextcloudapps.model.tripbook.PhotoSuggestion
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceAutofill
import com.desarrollodroide.nextcloudapps.model.tripbook.TripShare
import com.desarrollodroide.nextcloudapps.network.api.tripbook.PhotoImportRequest
import com.desarrollodroide.nextcloudapps.network.api.tripbook.TripbookOnlineApi
import com.desarrollodroide.nextcloudapps.network.dav.DavEntry
import com.desarrollodroide.nextcloudapps.network.dav.DavRequests
import com.desarrollodroide.nextcloudapps.network.dav.toListing
import com.desarrollodroide.nextcloudapps.network.ktor.NextcloudRequests
import com.desarrollodroide.nextcloudapps.network.ktor.OCS_BASE
import com.desarrollodroide.nextcloudapps.network.ktor.ocsData
import io.ktor.client.HttpClient
import io.ktor.client.plugins.timeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.parameter
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpMethod
import io.ktor.http.encodeURLPathPart
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

internal class KtorTripbookOnlineApi(
    httpClient: HttpClient,
    private val dav: DavRequests,
    private val sessionProvider: () -> SessionInfo,
) : TripbookOnlineApi {

    private val requests =
        NextcloudRequests(httpClient, sessionProvider, OCS_BASE, Logger.withTag("KtorTripbookOnlineApi"), isOcs = true)

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        explicitNulls = false
        encodeDefaults = false
    }

    override suspend fun geocode(query: String): List<FoundLocation> =
        json.decodeFromJsonElement(ocs("find an address", HttpMethod.Get, "/geocode", query = mapOf("q" to query)))

    override suspend fun startAutofill(query: String): String =
        ocs("look for a place", HttpMethod.Post, "/autofill", JsonObject(mapOf("query" to JsonPrimitive(query))))
            .jsonObject.getValue("id").jsonPrimitive.content

    override suspend fun autofill(id: String): PlaceAutofill =
        json.decodeFromJsonElement(ocs("look for a place", HttpMethod.Get, "/autofill/$id"))

    override suspend fun importSuggestion(placeId: String, photo: PhotoSuggestion) {
        val body = mapOf(
            "fullUrl" to photo.fullUrl, "pageUrl" to photo.pageUrl, "author" to photo.author,
            "license" to photo.license
        )
        val sent = JsonObject(body.mapValues { JsonPrimitive(it.value) })
        ocs("bring a suggested photo", HttpMethod.Post, "/places/$placeId/photos/import", sent)
    }

    override suspend fun addTripPhoto(placeId: String, tripPhotoId: String) {
        val sent = JsonObject(mapOf("tripPhotoId" to JsonPrimitive(tripPhotoId)))
        ocs("copy a photo of a trip", HttpMethod.Post, "/places/$placeId/photos/from-trip", sent)
    }

    // Photos has no other API for its albums: they are folders of WebDAV.
    override suspend fun albums(): List<PhotoAlbum> = list("photos", "albums", "<nc:nbItems/>")
        .map { PhotoAlbum(it.name, it.properties["nbItems"]?.toIntOrNull() ?: 0) }.sortedBy { it.name.lowercase() }

    override suspend fun albumFileIds(album: String): List<Long> =
        list("photos", "albums/$album", "<oc:fileid/>").mapNotNull { it.properties["fileid"]?.toLongOrNull() }

    override suspend fun folders(path: String): List<PhotoFolder> =
        list("files", path, "<oc:fileid/><d:resourcetype/>").filter { it.isFolder }.mapNotNull { entry ->
            val id = entry.properties["fileid"]?.toLongOrNull() ?: return@mapNotNull null
            PhotoFolder(id, entry.name, if (path.isEmpty()) entry.name else "$path/${entry.name}")
        }.sortedBy { it.name.lowercase() }

    override suspend fun immichStatus(): ImmichStatus =
        json.decodeFromJsonElement(ocs("ask for Immich", HttpMethod.Get, "/immich/status"))

    override suspend fun immichAlbums(): List<ImmichAlbum> =
        json.decodeFromJsonElement(ocs("fetch the albums", HttpMethod.Get, "/immich/albums"))

    override suspend fun importPhotos(tripId: String, request: PhotoImportRequest): PhotoImport =
        json.decodeFromJsonElement(
            ocs("import photos", HttpMethod.Post, "/trips/$tripId/photos", json.encodeToJsonElement(request))
        )

    override suspend fun refreshPhotos(tripId: String): Int =
        ocs("read the photos again", HttpMethod.Post, "/trips/$tripId/photos/refresh")
            .jsonObject["updated"]?.jsonPrimitive?.intOrNull ?: 0

    // The file as it is, and not inside an answer of the API.
    override suspend fun gpx(tripId: String): String =
        requests.send("export the trip", HttpMethod.Get, "$TRIPBOOK/trips/$tripId/gpx") { longTimeout() }.bodyAsText()

    override suspend fun importGpx(tripId: String, xml: String): Int =
        ocs("import the file", HttpMethod.Post, "/trips/$tripId/gpx", JsonObject(mapOf("xml" to JsonPrimitive(xml))))
            .jsonObject["added"]?.jsonPrimitive?.intOrNull ?: 0

    override suspend fun mergeStop(stopId: String, intoId: String) {
        val sent = JsonObject(mapOf("intoId" to JsonPrimitive(intoId)))
        ocs("join two stops", HttpMethod.Post, "/stops/$stopId/merge", sent)
    }

    override suspend fun splitStop(stopId: String, fromPhotoId: String) {
        val sent = JsonObject(mapOf("fromPhotoId" to JsonPrimitive(fromPhotoId)))
        ocs("split a stop", HttpMethod.Post, "/stops/$stopId/split", sent)
    }

    override suspend fun share(tripId: String): TripShare? =
        ocs("ask for the link", HttpMethod.Get, "/trips/$tripId/share").takeIf { it is JsonObject }
            ?.let { json.decodeFromJsonElement(it) }

    override suspend fun saveShare(tripId: String, share: TripShare): TripShare {
        val options = mapOf(
            "showMap" to share.showMap, "showFigures" to share.showFigures, "showDays" to share.showDays,
            "showNotes" to share.showNotes, "showPhotos" to share.showPhotos
        )
        val body = JsonObject(options.mapValues { JsonPrimitive(it.value) })
        return json.decodeFromJsonElement(ocs("share a trip", HttpMethod.Post, "/trips/$tripId/share", body))
    }

    override suspend fun renewShare(tripId: String): TripShare {
        val body = JsonObject(mapOf("regenerate" to JsonPrimitive(true)))
        return json.decodeFromJsonElement(ocs("make another link", HttpMethod.Put, "/trips/$tripId/share", body))
    }

    override suspend fun deleteShare(tripId: String) {
        ocs("stop sharing a trip", HttpMethod.Delete, "/trips/$tripId/share")
    }

    override suspend fun setHome(home: HomePoint?) {
        val sent = JsonObject(mapOf("home" to (home?.let { json.encodeToJsonElement(it) } ?: JsonNull)))
        ocs("save the home", HttpMethod.Put, "/settings", sent)
    }

    override suspend fun setPhotoFolder(folder: String) {
        val sent = JsonObject(mapOf("photoFolder" to JsonPrimitive(folder)))
        ocs("save the folder of the photos", HttpMethod.Put, "/settings", sent)
    }

    override suspend fun setMatchRadius(metres: Int) {
        val sent = JsonObject(mapOf("matchRadiusM" to JsonPrimitive(metres)))
        ocs("save the distance", HttpMethod.Put, "/settings", sent)
    }

    override suspend fun setImmichKey(apiKey: String) {
        ocs("connect Immich", HttpMethod.Put, "/immich/credentials", JsonObject(mapOf("apiKey" to JsonPrimitive(apiKey))))
    }

    override suspend fun deleteImmichKey() {
        ocs("disconnect Immich", HttpMethod.Delete, "/immich/credentials")
    }

    private suspend fun ocs(
        what: String,
        method: HttpMethod,
        path: String,
        body: JsonElement? = null,
        query: Map<String, String> = emptyMap(),
    ): JsonElement = requests.ocsData(what, method, "$TRIPBOOK$path") {
        query.forEach { (key, value) -> parameter(key, value) }
        body?.let { setBody(it.toString()) }
        longTimeout()
    }

    /** Importing a folder or an album reads every photo, and a trip can wait for its way by road. */
    private fun HttpRequestBuilder.longTimeout() = timeout {
        requestTimeoutMillis = TIMEOUT_MS
        socketTimeoutMillis = TIMEOUT_MS
    }

    /**
     * The id of the user, which is what WebDAV names their folders with. It is not always what they sign in with: that
     * can be their e-mail, or the name of a company directory.
     */
    private suspend fun userId(session: SessionInfo): String {
        session.userId?.let { return it }
        val key = session.baseUrl to session.username
        knownUser?.takeIf { it.first == key }?.let { return it.second }
        val data = requests.ocsData("ask who the user is", HttpMethod.Get, "/cloud/user").jsonObject
        return data.getValue("id").jsonPrimitive.content.also { knownUser = key to it }
    }

    private var knownUser: Pair<Pair<String, String>, String>? = null

    /** What is inside a folder of the user, without the folder itself. [root] is `files` or `photos`. */
    private suspend fun list(root: String, path: String, properties: String): List<DavEntry> {
        val folder = listOf(root, userId(sessionProvider())) + path.split('/').filter { it.isNotEmpty() }
        val url = "${dav.root}/remote.php/dav/" + folder.joinToString("/") { it.encodeURLPathPart() } + "/"
        val body = "$PROPFIND_START$properties$PROPFIND_END"
        val answer = dav.ask("read a folder", "PROPFIND", url, body, depth = "1") {
            // A folder with thousands of photos takes the server a while.
            timeout {
                requestTimeoutMillis = LISTING_TIMEOUT_MS
                socketTimeoutMillis = LISTING_TIMEOUT_MS
            }
        }
        val own = "/dav/" + folder.joinToString("/")
        return answer.toListing().filterNot { it.path.endsWith(own) }
    }

    private companion object {
        const val TIMEOUT_MS = 120_000L
        const val LISTING_TIMEOUT_MS = 60_000L
        const val PROPFIND_START = """<d:propfind xmlns:d="DAV:" xmlns:oc="http://owncloud.org/ns" """ +
            """xmlns:nc="http://nextcloud.org/ns"><d:prop>"""
        const val PROPFIND_END = "</d:prop></d:propfind>"
    }
}
