package com.desarrollodroide.nextcloudapps.data.tripbook

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.data.database.dao.TripbookDao
import com.desarrollodroide.nextcloudapps.data.database.entities.TripbookPhotoUploadEntity
import com.desarrollodroide.nextcloudapps.data.database.entities.TripbookRouteEntity
import com.desarrollodroide.nextcloudapps.data.sync.key
import com.desarrollodroide.nextcloudapps.domain.repository.tripbook.OfflineMaps
import com.desarrollodroide.nextcloudapps.domain.repository.tripbook.TripbookRepository
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.buildTrip
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.deck.toggleTaskAt
import com.desarrollodroide.nextcloudapps.model.text.NotPossibleException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.tripbook.BuiltInCategory
import com.desarrollodroide.nextcloudapps.model.tripbook.CategoryLook
import com.desarrollodroide.nextcloudapps.model.tripbook.CollectionItem
import com.desarrollodroide.nextcloudapps.model.tripbook.Place
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceCategory
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceCollection
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceItem
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceLibrary
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceMembership
import com.desarrollodroide.nextcloudapps.model.tripbook.PlacePhoto
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceStatus
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceTravel
import com.desarrollodroide.nextcloudapps.model.tripbook.Stop
import com.desarrollodroide.nextcloudapps.model.tripbook.StopDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.Trip
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDetails
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.TripPhoto
import com.desarrollodroide.nextcloudapps.model.tripbook.TripRoute
import com.desarrollodroide.nextcloudapps.model.tripbook.TripbookSettings
import com.desarrollodroide.nextcloudapps.model.tripbook.coverPlace
import com.desarrollodroide.nextcloudapps.model.tripbook.foldForSearch
import com.desarrollodroide.nextcloudapps.model.tripbook.tagKey
import com.desarrollodroide.nextcloudapps.network.api.tripbook.TripbookApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

internal class TripbookRepositoryImpl(
    private val store: TripbookStore,
    private val dao: TripbookDao,
    private val api: TripbookApi,
    private val files: TripbookFiles,
    /** Null where there are no maps to keep. */
    private val maps: OfflineMaps? = null,
    private val stopDownloads: suspend () -> Unit = {},
    private val edits: TripbookEdits = TripbookEdits(store),
    private val today: () -> String = ::deviceToday,
) : TripbookRepository {

    // ==================== What is shown ====================

    override fun observeLibrary(account: NextcloudAccount): Flow<PlaceLibrary> {
        val places = combine(
            rows<Place>(account, TripbookType.PLACE),
            rows<PlaceTravel>(account, TripbookType.TRAVEL),
            observePhotos(account),
        ) { places, travel, photos -> Triple(places, travel.associateBy { it.placeId }, photos.groupBy { it.placeId }) }
        val groups = combine(
            rows<PlaceCollection>(account, TripbookType.COLLECTION),
            rows<PlaceMembership>(account, TripbookType.MEMBERSHIP),
            rows<PlaceCategory>(account, TripbookType.CATEGORY),
        ) { collections, memberships, categories -> Triple(collections, memberships, categories) }

        return combine(places, groups, settings(account), store.observeState(account.key)) { content, sorted, config, state ->
            val (all, travel, photos) = content
            val (collections, memberships, categories) = sorted
            val known = collections.map { it.id }.toSet()
            val placeIds = all.map { it.id }.toSet()
            // The server can send a membership before its place or its collection.
            val inCollections = memberships.filter { it.collectionId in known && it.placeId in placeIds }
            val byPlace = inCollections.groupBy({ it.placeId }, { it.collectionId })
            val byCollection = inCollections.groupBy { it.collectionId }
            val own = categories.associateBy { it.id }
            val items = all.map { place ->
                PlaceItem(
                    place = place,
                    travel = travel[place.id],
                    photos = photos[place.id].orEmpty().sortedWith(PHOTO_ORDER),
                    collectionIds = byPlace[place.id].orEmpty().distinct(),
                    category = own[place.category]?.let { CategoryLook(null, it) }
                        ?: CategoryLook(BuiltInCategory.of(place.category) ?: BuiltInCategory.GENERAL, null)
                )
            }
            val itemOf = items.associateBy { it.id }
            PlaceLibrary(
                places = items,
                collections = collections.sortedBy { it.name.foldForSearch() }.map { collection ->
                    val inside = byCollection[collection.id].orEmpty().map { it.placeId }.distinct().mapNotNull(itemOf::get)
                    CollectionItem(collection, inside.size, inside.coverPlace())
                },
                categories = categories.sortedBy { it.name.lowercase() },
                settings = config,
                isLoaded = all.isNotEmpty() || (state?.lastSyncAt ?: 0) > 0
            )
        }.distinctUntilChanged().flowOn(Dispatchers.Default)
    }

    /** With the image on this device for the ones that are not uploaded. */
    private fun observePhotos(account: NextcloudAccount): Flow<List<PlacePhoto>> =
        combine(rows<PlacePhoto>(account, TripbookType.PHOTO), dao.observeUploads(account.key)) { photos, uploads ->
            val local = uploads.associate { it.photoId to files.absolute(it.path) }
            photos.map { photo -> local[photo.id]?.let { photo.copy(localPath = it) } ?: photo }
        }

    override fun observeTrips(account: NextcloudAccount): Flow<List<TripDetails>> {
        val trips = combine(
            rows<Trip>(account, TripbookType.TRIP),
            rows<Stop>(account, TripbookType.STOP),
            observeTripPhotos(account),
        ) { trips, stops, photos -> Triple(trips, stops.groupBy { it.tripId }, photos.groupBy { it.tripId }) }
        val routes = dao.observeRoutes(account.key).map { all ->
            all.mapNotNull { row -> decode<TripRoute>(Json.parseToJsonElement(row.route))?.let { row.tripId to it } }.toMap()
        }
        return combine(
            trips,
            rows<Place>(account, TripbookType.PLACE),
            settings(account).map { it.matchRadiusM },
            routes,
            store.observeRows(account.key, TripbookType.SHARE).map { rows -> rows.map { it.id }.toSet() },
        ) { (all, stops, photos), places, radius, routeOf, shared ->
            all.map { trip ->
                buildTrip(
                    trip = trip,
                    stops = stops[trip.id].orEmpty(),
                    photos = photos[trip.id].orEmpty(),
                    places = places,
                    matchRadiusM = radius,
                    route = routeOf[trip.id],
                    isShared = trip.id in shared,
                    today = today()
                )
            }.sortedWith(
                compareByDescending<TripDetails, String?>(nullsLast()) { it.firstDate }.thenByDescending { it.trip.createdAt }
            )
        }.distinctUntilChanged().flowOn(Dispatchers.Default)
    }

    private fun settings(account: NextcloudAccount): Flow<TripbookSettings> =
        rows<TripbookSettings>(account, TripbookType.SETTINGS).map { it.firstOrNull() ?: TripbookSettings() }

    /** With the image on this device in the trips that are downloaded. */
    private fun observeTripPhotos(account: NextcloudAccount): Flow<List<TripPhoto>> =
        combine(rows<TripPhoto>(account, TripbookType.TRIP_PHOTO), dao.observeOfflinePhotos(account.key)) { photos, here ->
            if (here.isEmpty()) return@combine photos
            val local = here.filter { it.path.isNotEmpty() }.associate { it.photoId to files.absolute(it.path) }
            photos.map { photo -> local[photo.id]?.let { photo.copy(localPath = it) } ?: photo }
        }

    private inline fun <reified T> rows(account: NextcloudAccount, type: TripbookType): Flow<List<T>> =
        store.observeRows(account.key, type).map { rows ->
            rows.filter { it.visibility == RowVisibility.SHOWN }.mapNotNull { decode<T>(it.fields) }
        }

    // ==================== Places ====================

    override suspend fun savePlace(account: NextcloudAccount, draft: PlaceDraft, before: PlaceDraft?): String =
        edits.change(account.key) {
            val known = draft.id?.takeIf { update(TripbookType.PLACE, it, draft.fields(), before?.fields()) }
            // One that has been deleted elsewhere meanwhile is made again: what is in the form is all there is of it.
            val id = known ?: create(TripbookType.PLACE, draft.fields())
            // With the place or not at all: without it, the user would be asked whether the stop was there.
            if (known == null) draft.fromStopId?.let { stopId ->
                update(TripbookType.STOP, stopId, matchOf(id, true))
                visited(id)
            }
            val wanted = draft.collectionIds.toSet()
            val current = rows(TripbookType.MEMBERSHIP).filter { it.parentId == id }
            val present = current.mapNotNull { it.fields.string("collectionId") }.toSet()
            val seen = before?.collectionIds?.toSet() ?: present
            // Only what was added or taken away in the form: the others may have arrived while it was open.
            current.filter { it.fields.string("collectionId") in seen - wanted }
                .forEach { delete(TripbookType.MEMBERSHIP, it.id) }
            val added = if (known == null) wanted else wanted - seen
            (added - present).forEach { collection ->
                create(
                    TripbookType.MEMBERSHIP,
                    mapOf("placeId" to JsonPrimitive(id), "collectionId" to JsonPrimitive(collection))
                )
            }
            id
        }

    private fun PlaceDraft.fields(): Map<String, JsonElement> = mapOf(
        "name" to JsonPrimitive(name),
        "description" to textOrNull(description),
        "latitude" to coordinate(latitude),
        "longitude" to coordinate(longitude),
        "locationText" to textOrNull(locationText),
        "category" to JsonPrimitive(category),
        "status" to JsonPrimitive(status.wire),
        "rating" to number(rating),
        "link" to textOrNull(link),
        "sourceUrl" to textOrNull(sourceUrl),
        "tags" to JsonArray(tags.map { JsonPrimitive(it) })
    )

    override suspend fun setPlaceDescription(
        account: NextcloudAccount,
        placeId: String,
        description: String,
        before: String
    ) = write(account, TripbookType.PLACE, placeId, "description", description, before)

    override suspend fun setPlaceStatus(account: NextcloudAccount, placeId: String, status: PlaceStatus) =
        update(account, TripbookType.PLACE, placeId, "status" to JsonPrimitive(status.wire))

    override suspend fun ratePlace(account: NextcloudAccount, placeId: String, rating: Int?) =
        update(account, TripbookType.PLACE, placeId, "rating" to number(rating))

    override suspend fun deletePlace(account: NextcloudAccount, placeId: String) =
        delete(account, TripbookType.PLACE, placeId)

    override suspend fun addPlacePhoto(account: NextcloudAccount, placeId: String, bytes: ByteArray, mime: String): String {
        val id = uuidV7()
        val path = PlacePhotoUploader.pathOf(id, mime)
        withContext(Dispatchers.IO) { files.write(path, bytes) }
        val isAdded = edits.change(account.key) {
            // Deleted meanwhile, or the session closed: with several photos, the others come after that.
            if (row(TripbookType.PLACE, placeId) == null) return@change false
            val last = rows(TripbookType.PHOTO).filter { it.parentId == placeId }
                .maxOfOrNull { it.fields.string("position")?.toIntOrNull() ?: 0 }
            val fields = mapOf("placeId" to JsonPrimitive(placeId), "position" to JsonPrimitive(last?.plus(1) ?: 0))
            create(TripbookType.PHOTO, fields, id)
            // With the row or not at all: a row without its image would be a photo that never arrives.
            dao.putUpload(TripbookPhotoUploadEntity(account.key, id, path, mime, failures = 0))
            true
        }
        if (!isAdded) {
            withContext(Dispatchers.IO) { files.delete(path) }
            throw gone()
        }
        return id
    }

    override suspend fun setPlaceCover(account: NextcloudAccount, placeId: String, photoId: String?) =
        update(account, TripbookType.PLACE, placeId, "coverPhotoId" to textOrNull(photoId))

    override suspend fun setPhotoCaption(account: NextcloudAccount, photoId: String, caption: String, before: String) =
        write(account, TripbookType.PHOTO, photoId, "caption", caption, before)

    override suspend fun changeTag(account: NextcloudAccount, key: String, to: String?) = edits.change(account.key) {
        rows(TripbookType.PLACE).forEach { place ->
            val tags = (place.fields[TAGS] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()
            if (tags.none { it.tagKey() == key }) return@forEach
            // In its place among the others, and once: the place may already have the other one.
            val changed = tags.mapNotNull { if (it.tagKey() == key) to else it }.distinctBy { it.lowercase() }
            if (changed != tags) {
                update(TripbookType.PLACE, place.id, mapOf(TAGS to JsonArray(changed.map { JsonPrimitive(it) })))
            }
        }
    }

    override suspend fun orderPlacePhotos(account: NextcloudAccount, photoIds: List<String>) =
        edits.change(account.key) {
            photoIds.forEachIndexed { index, id ->
                val isThere = row(TripbookType.PHOTO, id)?.fields?.string("position")?.toIntOrNull() == index
                if (!isThere) update(TripbookType.PHOTO, id, mapOf("position" to JsonPrimitive(index)))
            }
        }

    override suspend fun setInCollection(
        account: NextcloudAccount,
        placeId: String,
        collectionId: String,
        isIn: Boolean
    ) = edits.change(account.key) {
        val current = rows(TripbookType.MEMBERSHIP)
            .filter { it.parentId == placeId && it.fields.string("collectionId") == collectionId }
        if (!isIn) {
            current.forEach { delete(TripbookType.MEMBERSHIP, it.id) }
        } else if (current.isEmpty() && row(TripbookType.PLACE, placeId) != null) {
            val fields = mapOf("placeId" to JsonPrimitive(placeId), "collectionId" to JsonPrimitive(collectionId))
            create(TripbookType.MEMBERSHIP, fields)
        }
    }

    override suspend fun deletePlacePhoto(account: NextcloudAccount, photoId: String) {
        delete(account, TripbookType.PHOTO, photoId)
        dao.uploads(account.key).firstOrNull { it.photoId == photoId }?.let {
            dao.removeUpload(account.key, photoId)
            files.delete(it.path)
        }
    }

    override suspend fun saveCollection(
        account: NextcloudAccount,
        collection: PlaceCollection,
        before: PlaceCollection?
    ): String = save(account, TripbookType.COLLECTION, collection.id, collection.fields(), before?.fields())

    private fun PlaceCollection.fields(): Map<String, JsonElement> =
        mapOf("name" to JsonPrimitive(name), "description" to textOrNull(description))

    override suspend fun deleteCollection(account: NextcloudAccount, collectionId: String) =
        delete(account, TripbookType.COLLECTION, collectionId)

    override suspend fun saveCategory(
        account: NextcloudAccount,
        category: PlaceCategory,
        before: PlaceCategory?
    ): String = save(account, TripbookType.CATEGORY, category.id, category.fields(), before?.fields())

    private fun PlaceCategory.fields(): Map<String, JsonElement> =
        mapOf("name" to JsonPrimitive(name), "icon" to JsonPrimitive(icon), "color" to JsonPrimitive(color))

    override suspend fun deleteCategory(account: NextcloudAccount, categoryId: String) =
        delete(account, TripbookType.CATEGORY, categoryId)

    // ==================== Trips ====================

    override suspend fun saveTrip(account: NextcloudAccount, draft: TripDraft, before: TripDraft?): String =
        edits.change(account.key) {
            val id = draft.id ?: return@change create(TripbookType.TRIP, draft.fields())
            if (!update(TripbookType.TRIP, id, draft.fields(), before?.fields())) throw gone()
            id
        }

    private fun TripDraft.fields(): Map<String, JsonElement> = mapOf(
        "name" to JsonPrimitive(name), "startDate" to textOrNull(startDate), "endDate" to textOrNull(endDate)
    )

    override suspend fun setTripNotes(account: NextcloudAccount, tripId: String, notes: String, before: String) =
        write(account, TripbookType.TRIP, tripId, "notes", notes, before)

    override suspend fun setDayNote(
        account: NextcloudAccount,
        tripId: String,
        date: String,
        note: String,
        before: String
    ) = edits.change(account.key) {
        if (!updateDayNote(tripId, date, textOrNull(note), textOrNull(before))) throw gone()
    }

    /**
     * A text of the user, who has to know if there is nowhere to write it any more.
     *
     * If all they did is touch a box, it is touched in the text there is now: with two in a row, the second one comes
     * with the text from before the first one.
     */
    private suspend fun write(
        account: NextcloudAccount,
        type: TripbookType,
        id: String,
        field: String,
        text: String,
        before: String
    ) = edits.change(account.key) {
        val now = row(type, id)?.fields?.string(field).orEmpty()
        val ticked = tickedIn(now, before, text)
        val (written, seen) = if (ticked == null) text to before else ticked to now
        if (!update(type, id, mapOf(field to textOrNull(written)), mapOf(field to textOrNull(seen)))) throw gone()
    }

    private fun gone() = NotPossibleException(UiMessage.DELETED_ON_ANOTHER_DEVICE)

    override suspend fun setTripCover(account: NextcloudAccount, tripId: String, photoId: String?) =
        update(account, TripbookType.TRIP, tripId, "coverPhotoId" to textOrNull(photoId))

    override suspend fun deleteTrip(account: NextcloudAccount, tripId: String) =
        delete(account, TripbookType.TRIP, tripId)

    override suspend fun saveStop(account: NextcloudAccount, draft: StopDraft, before: StopDraft?): String =
        edits.change(account.key) {
            val stop = draft.id?.let { row(TripbookType.STOP, it) }
            if (stop == null && row(TripbookType.TRIP, draft.tripId) == null) throw gone()
            val fields = draft.fields().toMutableMap()
            // Taking the place away is not saying that the stop was not there: a "no" is only an answer to a suggestion.
            val placeBefore = stop?.fields?.takeIf { it.string("match") == Stop.MATCH_CONFIRMED }?.string("placeId")
            // One that was deleted elsewhere meanwhile is made again whole, with its place too.
            val isPlaceTouched = stop == null || before == null || draft.placeId != before.placeId
            val hasNewPlace = draft.placeId != placeBefore && isPlaceTouched
            if (hasNewPlace) fields += matchOf(draft.placeId, true)
            val id = if (stop != null) {
                val placeSeen = if (hasNewPlace) stop.fields.only(setOf("placeId", "match")) else emptyMap()
                val seen = before?.fields()?.plus(placeSeen)
                stop.id.also { update(TripbookType.STOP, it, fields, seen) }
            } else {
                create(TripbookType.STOP, fields + ("tripId" to JsonPrimitive(draft.tripId)))
            }
            // Only when it is said here: the user may have put the place back among the planned ones since.
            if (hasNewPlace) draft.placeId?.let { visited(it) }
            id
        }

    private fun StopDraft.fields(): Map<String, JsonElement> = mapOf(
        "name" to textOrNull(name),
        "date" to textOrNull(date),
        "note" to textOrNull(note),
        "latitude" to coordinate(latitude),
        "longitude" to coordinate(longitude)
    )

    override suspend fun answerSuggestion(
        account: NextcloudAccount,
        stopId: String,
        placeId: String,
        wasThere: Boolean
    ) = edits.change(account.key) {
        update(TripbookType.STOP, stopId, matchOf(placeId, wasThere))
        if (wasThere) visited(placeId)
    }

    override suspend fun forgetStopPlace(account: NextcloudAccount, stopId: String) = edits.change(account.key) {
        update(TripbookType.STOP, stopId, matchOf(null, false))
        Unit
    }

    private fun matchOf(placeId: String?, wasThere: Boolean): Map<String, JsonElement> = mapOf(
        "placeId" to textOrNull(placeId),
        "match" to when {
            placeId == null -> JsonNull
            wasThere -> JsonPrimitive(Stop.MATCH_CONFIRMED)
            else -> JsonPrimitive(Stop.MATCH_REJECTED)
        }
    )

    private suspend fun Changes.visited(placeId: String) =
        update(TripbookType.PLACE, placeId, mapOf("status" to JsonPrimitive(PlaceStatus.VISITED.wire)))

    override suspend fun orderStops(account: NextcloudAccount, stopIds: List<String>) = edits.change(account.key) {
        stopIds.forEachIndexed { index, id -> update(TripbookType.STOP, id, mapOf("position" to JsonPrimitive(index))) }
    }

    override suspend fun deleteStop(account: NextcloudAccount, stopId: String) =
        delete(account, TripbookType.STOP, stopId)

    override suspend fun setPhotoHidden(account: NextcloudAccount, photoId: String, hidden: Boolean) =
        update(account, TripbookType.TRIP_PHOTO, photoId, "hidden" to JsonPrimitive(hidden))

    override suspend fun movePhoto(account: NextcloudAccount, photoId: String, stopId: String?) =
        update(account, TripbookType.TRIP_PHOTO, photoId, "stopId" to textOrNull(stopId))

    override suspend fun refreshRoute(account: NextcloudAccount, tripId: String) {
        val route = Json.encodeToString(api.route(tripId))
        store.write(account.key) {
            // It can take a while, and the trip, or the whole session, can have gone meanwhile.
            if (row(TripbookType.TRIP, tripId) != null) dao.putRoute(TripbookRouteEntity(account.key, tripId, route))
        }
    }

    override suspend fun clearLocalCache() {
        // Before the files and the maps go: a download that is alive would write them again, or wait for ever for a map.
        stopDownloads()
        store.clear()
        // The one that a sync has started in between.
        stopDownloads()
        withContext(Dispatchers.IO) { files.deleteAll() }
        maps?.deleteAll()
    }

    private suspend fun save(
        account: NextcloudAccount,
        type: TripbookType,
        id: String,
        fields: Map<String, JsonElement>,
        before: Map<String, JsonElement>?
    ): String = edits.change(account.key) {
        if (id.isEmpty()) return@change create(type, fields)
        if (!update(type, id, fields, before)) throw gone()
        id
    }

    private suspend fun update(
        account: NextcloudAccount,
        type: TripbookType,
        id: String,
        change: Pair<String, JsonElement>
    ) {
        edits.change(account.key) { update(type, id, mapOf(change)) }
    }

    private suspend fun delete(account: NextcloudAccount, type: TripbookType, id: String) =
        edits.change(account.key) { delete(type, id) }

    private companion object {
        val PHOTO_ORDER = compareBy<PlacePhoto> { it.position }.thenBy { it.id }
    }
}

/** What touching one box of [before] left, done in [now]. Null if something else was done, or the box is not there. */
internal fun tickedIn(now: String, before: String, after: String): String? {
    val (old, new) = before.split("\n") to after.split("\n")
    val line = old.indices.singleOrNull { old[it] != new.getOrNull(it) }?.takeIf { old.size == new.size } ?: return null
    if (toggleTaskAt(before, line) != after) return null
    return when (now.split("\n").getOrNull(line)) {
        old[line] -> toggleTaskAt(now, line)
        new[line] -> now
        else -> null
    }
}

private val PlaceStatus.wire: String get() = if (this == PlaceStatus.VISITED) "visited" else "planned"

private fun textOrNull(value: String?): JsonElement = if (value.isNullOrBlank()) JsonNull else JsonPrimitive(value)
private fun number(value: Int?): JsonElement = value?.let { JsonPrimitive(it) } ?: JsonNull
private fun coordinate(value: Double?): JsonElement = value?.let { JsonPrimitive(roundCoordinate(it)) } ?: JsonNull

private val reader = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
}
private val logger = Logger.withTag("TripbookRepository")

/**
 * A row this version of the app cannot read is left out and does not take the others with it. It stays in the database
 * as it came: a later version may understand it, and the server does not send it again.
 */
private inline fun <reified T> decode(fields: JsonElement): T? = try {
    reader.decodeFromJsonElement<T>(fields)
} catch (e: IllegalArgumentException) {
    logger.w(e) { "A ${T::class.simpleName} could not be read" }
    null
}

@OptIn(ExperimentalTime::class)
private fun deviceToday(): String = Clock.System.todayIn(TimeZone.currentSystemDefault()).toString()
