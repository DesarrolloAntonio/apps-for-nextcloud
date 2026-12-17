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

    fun record(module: String, tempId: Int, realId: Int) = ids.update { it + ((module to tempId) to realId) }

    const val NOTES = InFlightCreates.NOTES
    const val DECK = InFlightCreates.DECK
    const val BOOKMARKS = InFlightCreates.BOOKMARKS
    const val BOOKMARK_FOLDERS = InFlightCreates.BOOKMARK_FOLDERS
}
