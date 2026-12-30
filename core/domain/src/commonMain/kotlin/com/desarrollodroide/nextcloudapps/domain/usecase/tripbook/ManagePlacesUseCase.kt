package com.desarrollodroide.nextcloudapps.domain.usecase.tripbook

import com.desarrollodroide.nextcloudapps.common.utils.suspendRunCatching
import com.desarrollodroide.nextcloudapps.domain.repository.tripbook.TripbookRepository
import com.desarrollodroide.nextcloudapps.domain.usecase.limit
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.text.InvalidInputException
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.text
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceCategory
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceCollection
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceDraft
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceLibrary
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceStatus
import com.desarrollodroide.nextcloudapps.model.tripbook.PlaceTag
import com.desarrollodroide.nextcloudapps.model.tripbook.TripbookLimits
import kotlinx.coroutines.flow.Flow

/**
 * The places, their collections and their categories.
 *
 * What the server would refuse is said here, while the form is still open. Without a connection it would only be known
 * hours later.
 */
class ManagePlacesUseCase(private val repository: TripbookRepository) {

    fun observeLibrary(account: NextcloudAccount): Flow<PlaceLibrary> = repository.observeLibrary(account)

    /** Returns the id of the place. */
    suspend fun save(
        account: NextcloudAccount,
        draft: PlaceDraft,
        before: PlaceDraft? = null
    ): Result<String> = suspendRunCatching {
        repository.savePlace(
            account,
            draft.copy(
                name = nameOf(draft.name, UiMessage.PLACE_NAME_REQUIRED),
                link = linkOf(draft.link),
                locationText = draft.locationText.trim().also { limit(it, TripbookLimits.NAME) },
                description = draft.description.trimEnd().also { limit(it, TripbookLimits.TEXT) },
                tags = tagsOf(draft.tags)
            ),
            // As it goes itself: a space at the end that the form takes away is not something the user has written.
            before?.let { it.copy(locationText = it.locationText.trim(), description = it.description.trimEnd()) }
        )
    }

    suspend fun setDescription(
        account: NextcloudAccount,
        placeId: String,
        description: String,
        before: String
    ): Result<Unit> = suspendRunCatching {
        limit(description, TripbookLimits.TEXT)
        repository.setPlaceDescription(account, placeId, description.trimEnd(), before.trimEnd())
    }

    suspend fun setStatus(account: NextcloudAccount, placeId: String, status: PlaceStatus): Result<Unit> =
        suspendRunCatching { repository.setPlaceStatus(account, placeId, status) }

    suspend fun rate(account: NextcloudAccount, placeId: String, rating: Int?): Result<Unit> =
        suspendRunCatching { repository.ratePlace(account, placeId, rating?.coerceIn(1, MAX_RATING)) }

    suspend fun delete(account: NextcloudAccount, placeId: String): Result<Unit> =
        suspendRunCatching { repository.deletePlace(account, placeId) }

    suspend fun addPhoto(account: NextcloudAccount, placeId: String, bytes: ByteArray, mime: String): Result<String> =
        suspendRunCatching {
            if (bytes.size > MAX_PHOTO_BYTES) throw InvalidInputException(UiMessage.PHOTO_TOO_LARGE)
            repository.addPlacePhoto(account, placeId, bytes, mime)
        }

    suspend fun setCover(account: NextcloudAccount, placeId: String, photoId: String?): Result<Unit> =
        suspendRunCatching { repository.setPlaceCover(account, placeId, photoId) }

    suspend fun setCaption(account: NextcloudAccount, photoId: String, caption: String, before: String): Result<Unit> =
        suspendRunCatching {
            val text = caption.trim().also { limit(it, TripbookLimits.CAPTION) }
            repository.setPhotoCaption(account, photoId, text, before.trim())
        }

    /** With the name of another tag, the two are one from then on. */
    suspend fun renameTag(account: NextcloudAccount, tag: PlaceTag, name: String): Result<Unit> = suspendRunCatching {
        val written = tagsOf(listOf(name)).singleOrNull() ?: throw InvalidInputException(UiMessage.TAG_NAME_REQUIRED)
        repository.changeTag(account, tag.key, written)
    }

    suspend fun removeTag(account: NextcloudAccount, tag: PlaceTag): Result<Unit> =
        suspendRunCatching { repository.changeTag(account, tag.key, null) }

    suspend fun orderPhotos(account: NextcloudAccount, photoIds: List<String>): Result<Unit> =
        suspendRunCatching { repository.orderPlacePhotos(account, photoIds) }

    suspend fun setInCollection(
        account: NextcloudAccount,
        placeId: String,
        collectionId: String,
        isIn: Boolean
    ): Result<Unit> = suspendRunCatching { repository.setInCollection(account, placeId, collectionId, isIn) }

    suspend fun deletePhoto(account: NextcloudAccount, photoId: String): Result<Unit> =
        suspendRunCatching { repository.deletePlacePhoto(account, photoId) }

    suspend fun saveCollection(
        account: NextcloudAccount,
        collection: PlaceCollection,
        before: PlaceCollection? = null
    ): Result<String> = suspendRunCatching {
        val name = nameOf(collection.name, UiMessage.COLLECTION_NAME_REQUIRED)
        repository.saveCollection(account, collection.copy(name = name), before)
    }

    suspend fun deleteCollection(account: NextcloudAccount, collectionId: String): Result<Unit> =
        suspendRunCatching { repository.deleteCollection(account, collectionId) }

    suspend fun saveCategory(
        account: NextcloudAccount,
        category: PlaceCategory,
        before: PlaceCategory? = null
    ): Result<String> = suspendRunCatching {
        val name = nameOf(category.name, UiMessage.CATEGORY_NAME_REQUIRED, TripbookLimits.SHORT_NAME)
        repository.saveCategory(account, category.copy(name = name), before)
    }

    suspend fun deleteCategory(account: NextcloudAccount, categoryId: String): Result<Unit> =
        suspendRunCatching { repository.deleteCategory(account, categoryId) }

    /** `hallstatt.net` is what people write; the server wants the whole address. */
    private fun linkOf(written: String): String {
        val link = written.trim()
        if (link.isEmpty()) return ""
        val whole = if ("://" in link) link else "https://$link"
        if (!LINK.matches(whole) || whole.length > MAX_LINK) throw InvalidInputException(UiMessage.PLACE_LINK_NOT_VALID)
        return whole
    }

    /** Tags that differ only in case are the same one, and the server refuses the repeated ones. */
    private fun tagsOf(written: List<String>): List<String> =
        written.map { it.trim() }.filter { it.isNotEmpty() }.onEach { limit(it, TripbookLimits.SHORT_NAME) }
            .distinctBy { it.lowercase() }.take(MAX_TAGS)

    private companion object {
        const val MAX_RATING = 5
        const val MAX_PHOTO_BYTES = 25 * 1024 * 1024
        const val MAX_LINK = 2048
        const val MAX_TAGS = 50
        val LINK = Regex("""^https?://[^\s\\/?#]+\.?[^\s\\]*$""", RegexOption.IGNORE_CASE)
    }
}

internal fun nameOf(written: String, required: UiMessage, max: Int = TripbookLimits.NAME): String {
    val name = written.trim()
    if (name.isEmpty()) throw InvalidInputException(required)
    limit(name, max)
    return name
}
