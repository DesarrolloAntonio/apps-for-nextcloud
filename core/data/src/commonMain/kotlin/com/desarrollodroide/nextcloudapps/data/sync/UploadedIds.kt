package com.desarrollodroide.nextcloudapps.data.sync

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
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

    /**
     * The id that something of Deck has now. The temporary ones are never given twice, so they are all together: the
     * ones of the server are repeated, one for each kind of thing.
     */
    fun deck(id: Int): Int = if (id > 0) id else of(DECK, id) ?: id

    /** For who goes on observing it while it goes up. */
    fun followDeck(id: Int): Flow<Int> =
        if (id > 0) flowOf(id) else ids.map { it[DECK to id] ?: id }.distinctUntilChanged()

    fun record(module: String, tempId: Int, realId: Int) = ids.update {
        // What once took the place of [realId] no longer does: a note restored on the server gets its id back.
        it - (module to realId) + ((module to tempId) to realId)
    }

    /** The ones of an account that has left. */
    fun forget(vararg modules: String) = ids.update { all -> all.filterKeys { (module, _) -> module !in modules } }

    const val NOTES = InFlightUploads.NOTES
    const val DECK = InFlightUploads.DECK
    const val BOOKMARKS = InFlightUploads.BOOKMARKS
    const val BOOKMARK_FOLDERS = InFlightUploads.BOOKMARK_FOLDERS
}
