package com.desarrollodroide.nextcloudapps.model.tripbook

import kotlinx.serialization.Serializable

/** Dates are `YYYY-MM-DD`, and hours the ones of the camera: a photo does not say its time zone. */
@Serializable
data class Trip(
    val id: String = "",
    val name: String = "",
    /** Only what the user set: without them, the dates are the ones of the photos. */
    val startDate: String? = null,
    val endDate: String? = null,
    /** Markdown. */
    val notes: String? = null,
    val dayNotes: Map<String, String>? = null,
    val coverPhotoId: String? = null,
    /** Where its photos came from, to bring the ones that have been added there since. */
    val source: TripSource? = null,
    val createdAt: String = "",
    val updatedAt: String = "",
)

/** [kind] is `album`, `folder` or `immich`, and [ref] its name or its id there. */
@Serializable
data class TripSource(val kind: String = "", val ref: String = "")

@Serializable
data class Stop(
    val id: String = "",
    val tripId: String = "",
    val name: String? = null,
    val placeId: String? = null,
    /** `confirmed` (the stop was at [placeId]), `rejected` (it was not) or null (nobody has said). */
    val match: String? = null,
    val note: String? = null,
    val date: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val position: Int? = null,
) {
    val isConfirmed: Boolean get() = match == MATCH_CONFIRMED && placeId != null

    companion object {
        const val MATCH_CONFIRMED = "confirmed"
        const val MATCH_REJECTED = "rejected"
    }
}

/** A photo of a trip. The image stays in the user's Files, or in Immich. */
@Serializable
data class TripPhoto(
    val id: String = "",
    val version: Long = 0,
    val tripId: String = "",
    val fileId: Long? = null,
    val externalSource: String? = null,
    /** `YYYY-MM-DDTHH:MM:SS`. */
    val takenAt: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val stopId: String? = null,
    val hidden: Boolean = false,
    /** The image on this device, in a trip that has been downloaded. */
    val localPath: String? = null,
) {
    val day: String? get() = takenAt?.take(DATE_LENGTH)
    val hasPosition: Boolean get() = latitude != null && longitude != null

    /** Unlike the photos of a place, the image of one of these never changes. */
    fun previewPath(size: Int): String = "/ocs/v2.php/apps/tripbook/api/v1/trip-photos/$id/preview?x=$size&y=$size"

    private companion object {
        const val DATE_LENGTH = 10
    }
}

data class GeoPoint(val latitude: Double, val longitude: Double)

/** A stop as the trip shows it: where and when it was comes from its photos, if it has them. */
data class TripStop(
    val stop: Stop,
    /** Its place in the trip, from 1. */
    val number: Int,
    val photos: List<TripPhoto> = emptyList(),
    val position: GeoPoint? = null,
    val day: String? = null,
    /** The place it was at, if the user said so. */
    val place: Place? = null,
    /** A place of the user that is near, while they have not said whether it was there. */
    val suggestedPlace: Place? = null,
) {
    val id: String get() = stop.id

    /** `HH:MM`, or null without photos. */
    val firstHour: String? get() = photos.firstNotNullOfOrNull { it.takenAt }?.drop(HOUR_START)?.take(HOUR_LENGTH)
    val lastHour: String? get() = photos.mapNotNull { it.takenAt }.lastOrNull()?.drop(HOUR_START)?.take(HOUR_LENGTH)

    private companion object {
        const val HOUR_START = 11
        const val HOUR_LENGTH = 5
    }
}

/** The way from one stop to the next one. */
data class TripLeg(
    val fromStopId: String,
    val toStopId: String,
    val distanceM: Int,
    /** Null when it is a straight line. */
    val durationS: Int? = null,
    val onFoot: Boolean = false,
    /** As the crow flies: the route by road is not known. */
    val isEstimate: Boolean = true,
)

data class TripDay(
    /** Null for what has no date. */
    val date: String?,
    /** From 1. */
    val number: Int,
    val note: String? = null,
    val stops: List<TripStop> = emptyList(),
    /** The photos of the day that are in no stop. */
    val loosePhotos: List<TripPhoto> = emptyList(),
)

data class TripFigures(val days: Int, val stops: Int, val photos: Int, val distanceM: Int?, val isEstimate: Boolean)

data class TripDetails(
    val trip: Trip,
    val days: List<TripDay> = emptyList(),
    val stops: List<TripStop> = emptyList(),
    val legs: List<TripLeg> = emptyList(),
    val figures: TripFigures = TripFigures(0, 0, 0, null, true),
    val firstDate: String? = null,
    val lastDate: String? = null,
    val cover: TripPhoto? = null,
    val hiddenPhotos: List<TripPhoto> = emptyList(),
    /** Each part of the route by road, in order. Without it, straight lines from stop to stop. */
    val route: TripRoute? = null,
    val isShared: Boolean = false,
)

/** A trip in the list. */
data class TripItem(
    val trip: Trip,
    val firstDate: String? = null,
    val lastDate: String? = null,
    val dayCount: Int = 0,
    val stopCount: Int = 0,
    val photoCount: Int = 0,
    val cover: TripPhoto? = null,
    /** Where its stops are, in order: the sketch of a trip without photos. */
    val points: List<GeoPoint> = emptyList(),
    val isShared: Boolean = false,
) {
    val id: String get() = trip.id
    val isPlanned: Boolean get() = photoCount == 0
}

enum class TripFilter { ALL, PLANNED, WITH_PHOTOS, SHARED }

@Serializable
data class TripRoute(
    val distanceM: Int = 0,
    val segments: List<RouteSegment> = emptyList(),
    val legs: List<RouteLeg> = emptyList(),
)

/** [coordinates] are `[longitude, latitude]` pairs. */
@Serializable
data class RouteSegment(val kind: String = "straight", val coordinates: List<List<Double>> = emptyList())

@Serializable
data class RouteLeg(
    val fromStopId: String = "",
    val toStopId: String = "",
    val kind: String = "straight",
    val distanceM: Int = 0,
    val durationS: Int? = null,
)

/** What the form of a trip edits. */
@Serializable
data class TripDraft(
    val id: String? = null,
    val name: String = "",
    val startDate: String? = null,
    val endDate: String? = null,
)

/** What the form of a stop edits. */
@Serializable
data class StopDraft(
    val id: String? = null,
    val tripId: String = "",
    val name: String = "",
    val date: String? = null,
    val placeId: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val note: String = "",
)
