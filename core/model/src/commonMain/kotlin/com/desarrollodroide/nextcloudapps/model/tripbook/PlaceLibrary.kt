package com.desarrollodroide.nextcloudapps.model.tripbook

import kotlinx.serialization.Serializable

/** A place with everything the list shows of it. */
data class PlaceItem(
    val place: Place,
    val travel: PlaceTravel? = null,
    /** In their order, also the ones whose image has not arrived. */
    val photos: List<PlacePhoto> = emptyList(),
    val collectionIds: List<String> = emptyList(),
    val category: CategoryLook = CategoryLook(BuiltInCategory.GENERAL, null),
) {
    val id: String get() = place.id

    /** The chosen one, or the first that has an image. */
    val cover: PlacePhoto?
        get() = photos.firstOrNull { it.id == place.coverPhotoId && it.hasImage } ?: photos.firstOrNull { it.hasImage }
}

/** What a place is drawn with: one of the two is always there. */
data class CategoryLook(val builtIn: BuiltInCategory?, val custom: PlaceCategory?) {
    val key: String get() = custom?.id ?: (builtIn ?: BuiltInCategory.GENERAL).key
}

data class CollectionItem(val collection: PlaceCollection, val placeCount: Int) {
    val id: String get() = collection.id
}

/** All the places of the account. */
data class PlaceLibrary(
    val places: List<PlaceItem> = emptyList(),
    val collections: List<CollectionItem> = emptyList(),
    val categories: List<PlaceCategory> = emptyList(),
    val settings: TripbookSettings = TripbookSettings(),
    /** False until the first download ends: an empty library is not the same as one that has not arrived. */
    val isLoaded: Boolean = false,
) {
    val plannedCount: Int get() = places.count { !it.place.isVisited }
    val visitedCount: Int get() = places.count { it.place.isVisited }

    /** Every tag once, the most used first. */
    val tags: List<String>
        get() = places.flatMap { it.place.tags }.groupBy { it.lowercase() }.values
            .sortedWith(compareByDescending<List<String>> { it.size }.thenBy { it.first().lowercase() })
            .map { it.first() }
}

enum class PlaceSort { NAME, UPDATED, RATING, DRIVE_TIME }

data class PlaceFilter(
    val query: String = "",
    val status: PlaceStatus? = null,
    /** Keys of categories; none is all. */
    val categories: Set<String> = emptySet(),
    val collectionId: String? = null,
    val tags: Set<String> = emptySet(),
    val minRating: Int? = null,
    val maxDriveMinutes: Int? = null,
    val sort: PlaceSort = PlaceSort.DRIVE_TIME,
) {
    /** The ones of the filter sheet, which are not in view. */
    val hiddenCount: Int
        get() = listOf(categories.isNotEmpty(), tags.isNotEmpty(), minRating != null, maxDriveMinutes != null).count { it }

    val isActive: Boolean get() = query.isNotBlank() || status != null || collectionId != null || hiddenCount > 0
}

/** What the form of a place edits. */
@Serializable
data class PlaceDraft(
    val id: String? = null,
    val name: String = "",
    val description: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val locationText: String = "",
    val category: String = BuiltInCategory.GENERAL.key,
    val status: PlaceStatus = PlaceStatus.PLANNED,
    val rating: Int? = null,
    val link: String = "",
    val sourceUrl: String? = null,
    val tags: List<String> = emptyList(),
    val collectionIds: List<String> = emptyList(),
)

fun PlaceItem.toDraft() = PlaceDraft(
    id = place.id,
    name = place.name,
    description = place.description.orEmpty(),
    latitude = place.latitude,
    longitude = place.longitude,
    locationText = place.locationText.orEmpty(),
    category = place.category,
    status = place.status,
    rating = place.rating,
    link = place.link.orEmpty(),
    sourceUrl = place.sourceUrl,
    tags = place.tags,
    collectionIds = collectionIds,
)
