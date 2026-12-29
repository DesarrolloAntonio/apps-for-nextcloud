package com.desarrollodroide.nextcloudapps.feature.tripbook.ui.models

import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.toItem
import com.desarrollodroide.nextcloudapps.domain.usecase.tripbook.visitsTo
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.model.tripbook.CollectionItem
import com.desarrollodroide.nextcloudapps.model.tripbook.ImmichStatus
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceFilter
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceItem
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceLibrary
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceVisit
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDetails
import com.desarrollodroide.nextcloudapps.model.tripbook.TripDownload
import com.desarrollodroide.nextcloudapps.model.tripbook.TripFilter
import com.desarrollodroide.nextcloudapps.model.tripbook.TripItem
import com.desarrollodroide.nextcloudapps.model.tripbook.TripbookAttention
import com.desarrollodroide.nextcloudapps.model.tripbook.TripbookAvailability
import com.desarrollodroide.nextcloudapps.model.tripbook.TripStop

data class TripbookUiState(
    /** Null until the server says, or for as long as it does not answer. */
    val availability: TripbookAvailability? = null,
    /** Nothing to show yet and something on its way. */
    val isLoading: Boolean = true,
    /** The database has been read: what is not here is not on this device. */
    val isRead: Boolean = false,
    /** Only during a pull-to-refresh. */
    val isRefreshing: Boolean = false,
    /** Why there is nothing to show. With something saved it is a [snackbarMessage] instead. */
    val error: UiText? = null,
    val library: PlaceLibrary = PlaceLibrary(),
    /** The ones that pass [filter], in its order. */
    val places: List<PlaceItem> = emptyList(),
    /** The places whose covers take turns above the others. They do not change with [filter]. */
    val nextAdventures: List<PlaceItem> = emptyList(),
    val filter: PlaceFilter = PlaceFilter(),
    /** The one of all the places while a collection is open, which has its own. Null while there is none. */
    val filterOutside: PlaceFilter? = null,
    /** With a photo each, or one under the other with only their names. */
    val areCollectionsInGrid: Boolean = false,
    val allTrips: List<TripDetails> = emptyList(),
    /** The ones that pass [tripFilter] and [tripQuery]. */
    /** A file of a trip that is ready for the user to say where it goes. */
    val gpx: GpxFile? = null,
    /** Null until the settings ask for it. */
    val immich: ImmichStatus? = null,
    /** The one the map has to go to, until it does. */
    val placeOnMap: String? = null,
    val trips: List<TripItem> = emptyList(),
    val tripFilter: TripFilter = TripFilter.ALL,
    val tripQuery: String = "",
    /** Changes that are on their way to the server. Not the ones that wait for an answer, which are in [attention]. */
    val pendingCount: Int = 0,
    /** Changes that need an answer of the user. */
    val attention: List<TripbookAttention> = emptyList(),
    val answeringRef: Long? = null,
    /** Why the last answer could not be saved. It goes inside the sheet: a snackbar would be under it. */
    val answerError: UiText? = null,
    val images: ImageAccess? = null,
    /** The trips that are kept on this device, by their id. */
    val downloads: Map<String, TripDownload> = emptyMap(),
    /** The server is doing something that the user has to wait for. */
    val isWorking: Boolean = false,
    val snackbarMessage: UiText? = null,
) {
    /** The collection whose places are the only ones in [places]. */
    val openCollection: CollectionItem? get() = library.collections.firstOrNull { it.id == filter.collectionId }

    fun place(id: String): PlaceItem? = library.places.firstOrNull { it.id == id }

    fun trip(id: String): TripDetails? = allTrips.firstOrNull { it.trip.id == id }

    fun stop(id: String): TripStop? = allTrips.firstNotNullOfOrNull { trip -> trip.stops.firstOrNull { it.id == id } }

    fun visitsTo(placeId: String): List<PlaceVisit> = allTrips.visitsTo(placeId)

    fun tripCount(filter: TripFilter): Int = allTrips.count { it.toItem().passes(filter) }

    /** The server cannot be used. What was saved from it before is still there, but there is no way to go on with it. */
    val isUnavailable: Boolean get() = availability != null && availability != TripbookAvailability.AVAILABLE
}

/** An image the user has chosen, ready to be sent. */
class PickedImage(val bytes: ByteArray, val mime: String)

/** What the images of the server are asked with. */
data class ImageAccess(val baseUrl: String, val authHeader: String) {
    fun url(path: String): String = baseUrl + path
}

data class GpxFile(val name: String, val text: String)

internal fun TripItem.passes(filter: TripFilter): Boolean = when (filter) {
    TripFilter.ALL -> true
    TripFilter.PLANNED -> isPlanned
    TripFilter.WITH_PHOTOS -> !isPlanned
    TripFilter.SHARED -> isShared
}
