package com.desarrollodroide.nextcloudapps.data.sync

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * The id the server gave to what was created offline, by its temporary one.
 *
 * A screen that was open when the upload ended still has the temporary id. In memory only: after a restart nobody has
 * it any more.
 */
internal object UploadedIds {

    private val ids = MutableStateFlow(emptyMap<Pair<String, Int>, Int>())

    fun of(module: String, tempId: Int): Int? = ids.value[module to tempId]

    fun record(module: String, tempId: Int, realId: Int) = ids.update {
        // What once took the place of [realId] no longer does: a note restored on the server gets its id back.
        it - (module to realId) + ((module to tempId) to realId)
    }

    const val NOTES = InFlightUploads.NOTES
    const val DECK = InFlightUploads.DECK
    const val BOOKMARKS = InFlightUploads.BOOKMARKS
    const val BOOKMARK_FOLDERS = InFlightUploads.BOOKMARK_FOLDERS
}
