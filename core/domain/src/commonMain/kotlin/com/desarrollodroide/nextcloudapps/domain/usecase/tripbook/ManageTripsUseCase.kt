package com.desarrollodroide.nextcloudapps.domain.usecase.tripbook

import com.desarrollodroide.nextcloudapps.common.utils.suspendRunCatching
import com.desarrollodroide.nextcloudapps.domain.repository.tripbook.TripbookRepository
import com.desarrollodroide.nextcloudapps.domain.usecase.limit
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.text.InvalidInputException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceVisit
import com.desarrollodroide.nextcloudapps.model.tripbook.StopDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDetails
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.TripbookLimits
import kotlinx.coroutines.flow.Flow

/** The trips, their stops and their photos. */
class ManageTripsUseCase(private val repository: TripbookRepository) {

    fun observeTrips(account: NextcloudAccount): Flow<List<TripDetails>> = repository.observeTrips(account)

    suspend fun save(
        account: NextcloudAccount,
        draft: TripDraft,
        before: TripDraft? = null
    ): Result<String> = suspendRunCatching {
        val name = nameOf(draft.name, UiMessage.TRIP_NAME_REQUIRED)
        val start = draft.startDate
        val end = draft.endDate
        if (start != null && end != null && end < start) throw InvalidInputException(UiMessage.TRIP_DATES_NOT_VALID)
        repository.saveTrip(account, draft.copy(name = name), before)
    }

    suspend fun setNotes(
        account: NextcloudAccount,
        tripId: String,
        notes: String,
        before: String
    ): Result<Unit> = suspendRunCatching {
        limit(notes, TripbookLimits.TEXT)
        repository.setTripNotes(account, tripId, notes.trimEnd(), before.trimEnd())
    }

    suspend fun setDayNote(
        account: NextcloudAccount,
        tripId: String,
        date: String,
        note: String,
        before: String
    ): Result<Unit> = suspendRunCatching {
        limit(note, TripbookLimits.TEXT)
        repository.setDayNote(account, tripId, date, note.trimEnd(), before.trimEnd())
    }

    suspend fun setCover(account: NextcloudAccount, tripId: String, photoId: String?): Result<Unit> =
        suspendRunCatching { repository.setTripCover(account, tripId, photoId) }

    suspend fun delete(account: NextcloudAccount, tripId: String): Result<Unit> =
        suspendRunCatching { repository.deleteTrip(account, tripId) }

    suspend fun saveStop(
        account: NextcloudAccount,
        draft: StopDraft,
        before: StopDraft? = null
    ): Result<String> = suspendRunCatching {
        limit(draft.name, TripbookLimits.NAME)
        limit(draft.note, TripbookLimits.TEXT)
        repository.saveStop(account, draft.trimmed(), before?.trimmed())
    }

    private fun StopDraft.trimmed() = copy(name = name.trim(), note = note.trimEnd())

    suspend fun answerSuggestion(
        account: NextcloudAccount,
        stopId: String,
        placeId: String,
        wasThere: Boolean
    ): Result<Unit> = suspendRunCatching { repository.answerSuggestion(account, stopId, placeId, wasThere) }

    suspend fun forgetStopPlace(account: NextcloudAccount, stopId: String): Result<Unit> =
        suspendRunCatching { repository.forgetStopPlace(account, stopId) }

    suspend fun orderStops(account: NextcloudAccount, stopIds: List<String>): Result<Unit> =
        suspendRunCatching { repository.orderStops(account, stopIds) }

    suspend fun deleteStop(account: NextcloudAccount, stopId: String): Result<Unit> =
        suspendRunCatching { repository.deleteStop(account, stopId) }

    suspend fun refreshRoute(account: NextcloudAccount, tripId: String): Result<Unit> =
        suspendRunCatching { repository.refreshRoute(account, tripId) }

    suspend fun setPhotoHidden(account: NextcloudAccount, photoId: String, hidden: Boolean): Result<Unit> =
        suspendRunCatching { repository.setPhotoHidden(account, photoId, hidden) }

    suspend fun movePhoto(account: NextcloudAccount, photoId: String, stopId: String?): Result<Unit> =
        suspendRunCatching { repository.movePhoto(account, photoId, stopId) }
}

/** The stops where the user was at the place, the latest first and the ones without a date at the end. */
fun List<TripDetails>.visitsTo(placeId: String): List<PlaceVisit> = flatMap { trip ->
    trip.stops.filter { it.stop.isConfirmed && it.stop.placeId == placeId }
        .map { PlaceVisit(trip.trip.id, trip.trip.name, it.id, it.day) }
}.sortedWith(compareByDescending(nullsFirst()) { it.date })
