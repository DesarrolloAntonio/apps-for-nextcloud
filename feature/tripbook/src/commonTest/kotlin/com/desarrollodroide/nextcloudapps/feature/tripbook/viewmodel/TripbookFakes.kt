package com.desarrollodroide.nextcloudapps.feature.tripbook.viewmodel

import com.desarrollodroide.nextcloudapps.domain.repository.tripbook.TripbookPreferencesRepository
import com.desarrollodroide.nextcloudapps.domain.repository.tripbook.TripbookRepository
import com.desarrollodroide.nextcloudapps.domain.sync.TripbookSyncManagerContract
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.tripbook.AttentionAnswer
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceCategory
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceCollection
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceLibrary
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceSort
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceStatus
import com.desarrollodroide.nextcloudapps.model.tripbook.StopDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDetails
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.TripbookAttention
import com.desarrollodroide.nextcloudapps.model.tripbook.TripbookAvailability
import kotlinx.coroutines.flow.MutableStateFlow

class FakeTripbookRepository : TripbookRepository {
    val library = MutableStateFlow(PlaceLibrary())
    val trips = MutableStateFlow<List<TripDetails>>(emptyList())
    val saved = mutableListOf<PlaceDraft>()
    val calls = mutableListOf<String>()
    var failure: Exception? = null

    private fun call(what: String) {
        failure?.let { throw it }
        calls += what
    }

    override fun observeLibrary(account: NextcloudAccount) = library
    override fun observeTrips(account: NextcloudAccount) = trips
    /** What the user had in front in each save. */
    val before = mutableListOf<PlaceDraft?>()

    override suspend fun savePlace(account: NextcloudAccount, draft: PlaceDraft, before: PlaceDraft?): String {
        call("savePlace")
        saved += draft
        this.before += before
        return draft.id ?: "new-id"
    }

    override suspend fun setPlaceStatus(account: NextcloudAccount, placeId: String, status: PlaceStatus) = call("status $placeId $status")
    override suspend fun ratePlace(account: NextcloudAccount, placeId: String, rating: Int?) = call("rate $placeId $rating")
    override suspend fun deletePlace(account: NextcloudAccount, placeId: String) = call("deletePlace $placeId")
    override suspend fun addPlacePhoto(account: NextcloudAccount, placeId: String, bytes: ByteArray, mime: String): String =
        "p".also { call("photo $placeId ${bytes.size} $mime") }
    override suspend fun setPlaceCover(account: NextcloudAccount, placeId: String, photoId: String?) = call("cover $placeId $photoId")
    override suspend fun setPhotoCaption(account: NextcloudAccount, photoId: String, caption: String, before: String) = call("caption $photoId $caption")
    override suspend fun deletePlacePhoto(account: NextcloudAccount, photoId: String) = call("deletePhoto $photoId")
    override suspend fun saveCollection(account: NextcloudAccount, collection: PlaceCollection, before: PlaceCollection?): String = "c".also { call("collection ${collection.name}") }
    override suspend fun deleteCollection(account: NextcloudAccount, collectionId: String) = call("deleteCollection $collectionId")
    override suspend fun saveCategory(account: NextcloudAccount, category: PlaceCategory, before: PlaceCategory?): String = "k".also { call("category ${category.name}") }
    override suspend fun deleteCategory(account: NextcloudAccount, categoryId: String) = call("deleteCategory $categoryId")
    override suspend fun setPlaceDescription(account: NextcloudAccount, placeId: String, description: String, before: String) =
        call("description $placeId $before > $description")
    override suspend fun saveTrip(account: NextcloudAccount, draft: TripDraft, before: TripDraft?): String = "t".also { call("trip ${draft.name}") }
    override suspend fun setTripNotes(account: NextcloudAccount, tripId: String, notes: String, before: String) = call("notes $tripId $notes")
    override suspend fun setDayNote(account: NextcloudAccount, tripId: String, date: String, note: String, before: String) = call("dayNote $tripId $date $note")
    override suspend fun setTripCover(account: NextcloudAccount, tripId: String, photoId: String?) = call("tripCover $tripId $photoId")
    override suspend fun deleteTrip(account: NextcloudAccount, tripId: String) = call("deleteTrip $tripId")
    override suspend fun saveStop(account: NextcloudAccount, draft: StopDraft, before: StopDraft?): String = "s".also { call("stop ${draft.name}") }
    override suspend fun answerSuggestion(account: NextcloudAccount, stopId: String, placeId: String, wasThere: Boolean) = call("suggestion $stopId $placeId $wasThere")
    override suspend fun changeTag(account: NextcloudAccount, key: String, to: String?) = call("tag $key $to")
    override suspend fun orderPlacePhotos(account: NextcloudAccount, photoIds: List<String>) = call("photos $photoIds")
    override suspend fun setInCollection(account: NextcloudAccount, placeId: String, collectionId: String, isIn: Boolean) = call("collection $placeId $collectionId $isIn")
    override suspend fun forgetStopPlace(account: NextcloudAccount, stopId: String) = call("forgetPlace $stopId")
    override suspend fun orderStops(account: NextcloudAccount, stopIds: List<String>) = call("order $stopIds")
    override suspend fun deleteStop(account: NextcloudAccount, stopId: String) = call("deleteStop $stopId")
    override suspend fun setPhotoHidden(account: NextcloudAccount, photoId: String, hidden: Boolean) = call("hidden $photoId $hidden")
    override suspend fun refreshRoute(account: NextcloudAccount, tripId: String) = call("route $tripId")
    override suspend fun movePhoto(account: NextcloudAccount, photoId: String, stopId: String?) = call("move $photoId $stopId")
    override suspend fun clearLocalCache() = call("clear")
}

class FakeTripbookSyncManager : TripbookSyncManagerContract {
    var result: Result<TripbookAvailability> = Result.success(TripbookAvailability.AVAILABLE)
    var syncs = 0

    /** What can go up, and with it what waits for the user. */
    val pending = MutableStateFlow(0)
    val onlyHere = MutableStateFlow(0)
    val attention = MutableStateFlow<List<TripbookAttention>>(emptyList())
    val answers = mutableListOf<AttentionAnswer>()
    var answerFailure: Exception? = null

    override suspend fun sync(account: NextcloudAccount) = result.also { syncs++ }
    override suspend fun pushPending(account: NextcloudAccount) = Result.success(0)
    override suspend fun pushChanges(account: NextcloudAccount) = Result.success(0)
    override suspend fun syncChanges(account: NextcloudAccount) = Result.success(0)
    override fun observeUploadCount(account: NextcloudAccount) = pending
    override fun observePendingSyncCount(account: NextcloudAccount) = onlyHere
    override fun observeAttention(account: NextcloudAccount) = attention
    override suspend fun answer(account: NextcloudAccount, attention: TripbookAttention, answer: AttentionAnswer): String? {
        answerFailure?.let { throw it }
        answers += answer
        return null
    }
}

class FakeTripbookPreferences : TripbookPreferencesRepository {
    override var sort = PlaceSort.DRIVE_TIME
    override var isAscending = true
    override var areCollectionsInGrid = false
}
