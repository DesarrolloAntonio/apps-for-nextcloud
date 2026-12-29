package com.desarrollodroide.nextcloudapps.model.tripbook

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * What only the server can do: it asks other services, or it works over the files of the user. None of this is saved on
 * the device, except the trips that are downloaded.
 */

/** A result of looking for an address. */
@Serializable
data class FoundLocation(val lat: Double = 0.0, val lon: Double = 0.0, val label: String = "") {
    /** The street, or whatever [label] starts with. */
    val title: String get() = label.substringBefore(", ")

    /** The rest of [label]: what tells two streets with the same name apart. */
    val area: String get() = label.substringAfter(", ", missingDelimiterValue = "")
}

@Serializable
enum class AutofillStatus {
    @SerialName("running")
    RUNNING,

    @SerialName("done")
    DONE,

    /** Nothing was found, or a service broke. */
    @SerialName("failed")
    FAILED
}

/** A place filled in from its name. The server makes it in the background: it has to be asked for again. */
@Serializable
data class PlaceAutofill(val status: AutofillStatus = AutofillStatus.RUNNING, val draft: AutofillDraft? = null)

@Serializable
data class AutofillDraft(
    val name: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val locationText: String? = null,
    val category: String = BuiltInCategory.GENERAL.key,
    val description: String? = null,
    val tags: List<String> = emptyList(),
    val link: String? = null,
    val photoSuggestions: List<PhotoSuggestion> = emptyList(),
)

/** A free photo of Wikimedia Commons. [thumbUrl] is theirs and not of the user's server. */
@Serializable
data class PhotoSuggestion(
    val thumbUrl: String = "",
    val fullUrl: String = "",
    val pageUrl: String = "",
    val author: String = "",
    val license: String = "",
)

/** An album of the Photos app of the server. */
data class PhotoAlbum(val name: String, val count: Int)

/** A folder of the user's files. [path] starts and ends without a slash; the root is empty. */
data class PhotoFolder(val fileId: Long, val name: String, val path: String)

@Serializable
data class ImmichStatus(val configured: Boolean = false, val connected: Boolean = false)

@Serializable
data class ImmichAlbum(
    val id: String = "",
    val name: String = "",
    val assetCount: Int = 0,
    val startDate: String? = null,
    val endDate: String? = null,
)

/** Where the photos of a trip come from. They stay where they are: the trip only points to them. */
sealed interface PhotoSource {
    data class Album(val name: String) : PhotoSource
    data class Folder(val folder: PhotoFolder) : PhotoSource
    data class Immich(val album: ImmichAlbum) : PhotoSource

    /** Everything in Immich between two days, both included. */
    data class ImmichDates(val from: String, val to: String) : PhotoSource
}

/** [restored] are the ones that were hidden, and [skipped] the ones the trip already had or that are not photos. */
@Serializable
data class PhotoImport(val added: Int = 0, val restored: Int = 0, val skipped: Int = 0)

/** The public link of a trip, and what whoever has it can see. The notes only if the user says so: they can be private. */
@Serializable
data class TripShare(
    val url: String = "",
    val showMap: Boolean = true,
    val showFigures: Boolean = true,
    val showDays: Boolean = true,
    val showNotes: Boolean = false,
    val showPhotos: Boolean = true,
)

enum class DownloadStatus {
    DOWNLOADING,
    READY,

    /** It stopped halfway, or the trip has new photos: what there is can be used. */
    INCOMPLETE
}

/** A trip kept on the device to use it without a connection: its photos and its maps. */
data class TripDownload(
    val tripId: String,
    val status: DownloadStatus,
    /** From 0 to 1, of the photos and the maps together. */
    val progress: Float = 0f,
    val bytes: Long = 0,
)
