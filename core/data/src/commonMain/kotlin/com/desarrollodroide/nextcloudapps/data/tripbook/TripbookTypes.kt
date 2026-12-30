package com.desarrollodroide.nextcloudapps.data.tripbook

/**
 * The entity types of the sync protocol.
 *
 * @property wire the name in a mutation; the read-only ones are never sent.
 * @property plural the key in the `changes` and `deleted` of a pull.
 * @property parentField the field with the id of the row it hangs from: it is deleted with it.
 */
internal enum class TripbookType(val wire: String, val plural: String, val parentField: String? = null) {
    PLACE("place", "places"),
    COLLECTION("collection", "collections"),
    CATEGORY("category", "categories"),
    TRIP("trip", "trips"),
    MEMBERSHIP("membership", "memberships", "placeId"),
    PHOTO("photo", "photos", "placeId"),
    STOP("stop", "stops", "tripId"),
    TRIP_PHOTO("tripPhoto", "tripPhotos", "tripId"),
    TRAVEL("travel", "travel"),
    SETTINGS("settings", "settings"),

    /** Not from the sync: the trips that have a public link. */
    SHARE("share", "");

    /** The type that [field] points to, or null if it is not a reference. */
    fun referenceOf(field: String): TripbookType? = when (field) {
        "placeId" -> PLACE
        "collectionId" -> COLLECTION
        "tripId" -> TRIP
        "stopId" -> STOP
        "category" -> CATEGORY
        "coverPhotoId" -> if (this == TRIP) TRIP_PHOTO else PHOTO
        else -> null
    }

    /** Without them the row cannot exist. */
    val requiredFields: Set<String>
        get() = when (this) {
            PLACE, COLLECTION, CATEGORY, TRIP -> setOf("name")
            MEMBERSHIP -> setOf("placeId", "collectionId")
            PHOTO -> setOf("placeId")
            STOP -> setOf("tripId")
            else -> emptySet()
        }

    /** What the app may send. The rest is the server's. */
    val writableFields: Set<String>
        get() = when (this) {
            PLACE -> setOf(
                "name", "description", "latitude", "longitude", "locationText", "category", "status", "rating", "link",
                "sourceUrl", "tags", "coverPhotoId"
            )
            COLLECTION -> setOf("name", "description")
            CATEGORY -> setOf("name", "icon", "color")
            MEMBERSHIP -> setOf("placeId", "collectionId")
            PHOTO -> setOf("placeId", "position", "caption", "attribution", "sourceUrl")
            TRIP -> setOf("name", "startDate", "endDate", "notes", "dayNotes", "coverPhotoId")
            STOP -> setOf("tripId", "name", "placeId", "match", "note", "date", "latitude", "longitude", "position")
            TRIP_PHOTO -> setOf("stopId", "hidden")
            else -> emptySet()
        }

    /** The types whose rows are deleted with a row of this one. */
    val children: List<TripbookType>
        get() = when (this) {
            PLACE -> listOf(MEMBERSHIP, PHOTO)
            COLLECTION -> listOf(MEMBERSHIP)
            TRIP -> listOf(STOP, TRIP_PHOTO)
            else -> emptyList()
        }

    companion object {
        /** Parents first: a pull applies them in this order. */
        val synced = listOf(CATEGORY, COLLECTION, PLACE, TRIP, STOP, MEMBERSHIP, PHOTO, TRIP_PHOTO, TRAVEL)
    }
}

/** Fields that only make sense together: the server takes a conflict in one as a conflict in all. */
internal val COUPLED_FIELDS = listOf(
    setOf("latitude", "longitude"),
    setOf("startDate", "endDate"),
    setOf("placeId", "match"),
)

/**
 * Rows the user never sees as such: that a place is in a collection, and where a photo of a trip goes. If the server does
 * not take one of their changes there is nothing to ask, and it would wait for ever: what the server has comes back.
 */
internal val SILENT_TYPES = setOf(TripbookType.MEMBERSHIP, TripbookType.TRIP_PHOTO)

/** Long texts: both versions can be kept, one after the other. */
internal val LONG_TEXT_FIELDS = setOf("description", "notes", "note")

/** Fields where nobody but the user can choose. In the others what was done on the phone wins. */
internal val ASK_FIELDS = LONG_TEXT_FIELDS + setOf("name", "caption")

/** What a change can have inside and says nothing to the user. */
internal val UNREADABLE_FIELDS = setOf("match", "position", "hidden", "icon", "color", "attribution")

internal const val DAY_NOTES = "dayNotes"
internal const val TAGS = "tags"

/** The note of one day waiting for an answer: `dayNotes/2026-07-10`. */
internal const val DAY_NOTE_PREFIX = "$DAY_NOTES/"
