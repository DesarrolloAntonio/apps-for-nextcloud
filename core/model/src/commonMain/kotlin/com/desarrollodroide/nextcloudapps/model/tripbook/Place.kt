package com.desarrollodroide.nextcloudapps.model.tripbook

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class PlaceStatus {
    @SerialName("planned")
    PLANNED,

    @SerialName("visited")
    VISITED
}

/** A place to visit, or already visited. */
@Serializable
data class Place(
    val id: String = "",
    val name: String = "",
    /** Markdown. */
    val description: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val locationText: String? = null,
    /** The key of a [BuiltInCategory] or the id of a [PlaceCategory]. */
    val category: String = BuiltInCategory.GENERAL.key,
    val status: PlaceStatus = PlaceStatus.PLANNED,
    /** 1 to 5. */
    val rating: Int? = null,
    val link: String? = null,
    val sourceUrl: String? = null,
    val tags: List<String> = emptyList(),
    val coverPhotoId: String? = null,
    val createdAt: String = "",
    val updatedAt: String = "",
) {
    val isVisited: Boolean get() = status == PlaceStatus.VISITED
    val hasPosition: Boolean get() = latitude != null && longitude != null
}

/** The categories every Tripbook has. The names and icons are of each platform. */
enum class BuiltInCategory(val key: String) {
    GENERAL("general"),
    PLACE("place"),
    HOTEL("hotel"),
    TOUR("tour"),
    ROUTE("route");

    companion object {
        /** The one of [key], or null if it is one of the user's. */
        fun of(key: String): BuiltInCategory? = entries.firstOrNull { it.key == key }
    }
}

/** A category of the user's own. [icon] is a Material Design Icons name or an emoji, and [color] a word. */
@Serializable
data class PlaceCategory(
    val id: String = "",
    val name: String = "",
    val icon: String = "",
    val color: String = "",
)

@Serializable
data class PlaceCollection(
    val id: String = "",
    val name: String = "",
    val description: String? = null,
)

/** That a place is in a collection. */
@Serializable
data class PlaceMembership(
    val id: String = "",
    val placeId: String = "",
    val collectionId: String = "",
)

@Serializable
data class PlacePhoto(
    val id: String = "",
    val version: Long = 0,
    val placeId: String = "",
    val position: Int = 0,
    val caption: String? = null,
    /** Who made it and with what licence. */
    val attribution: String? = null,
    val sourceUrl: String? = null,
    /** Null while the server does not have the image. */
    val fileId: Long? = null,
    val mime: String? = null,
    /** The image on this device, while it is not uploaded. */
    val localPath: String? = null,
) {
    val hasImage: Boolean get() = fileId != null || localPath != null

    /** Where the server gives the image, to fit in [size] pixels. The version changes it when the image does. */
    fun previewPath(size: Int): String? =
        if (fileId == null) null else "/ocs/v2.php/apps/tripbook/api/v1/photos/$id/preview?x=$size&y=$size&v=$version"
}

/** How long it takes to drive there from home. The server works it out. */
@Serializable
data class PlaceTravel(
    val placeId: String = "",
    val durationS: Int? = null,
    val distanceM: Int? = null,
    val status: String = "none",
) {
    val isKnown: Boolean get() = status == "ok" && durationS != null && distanceM != null
    val isPending: Boolean get() = status == "pending"
}

@Serializable
data class HomePoint(
    val lat: Double = 0.0,
    val lon: Double = 0.0,
    val label: String? = null,
)

@Serializable
data class TripbookSettings(
    val home: HomePoint? = null,
    val photoFolder: String = "Tripbook",
    /** How near a place has to be to be suggested as the place of a stop. */
    val matchRadiusM: Int = 300,
)

/** A stop that says the user was at a place. [date] is null when it is not known. */
data class PlaceVisit(
    val tripId: String,
    val tripName: String,
    val stopId: String,
    val date: String?,
)
