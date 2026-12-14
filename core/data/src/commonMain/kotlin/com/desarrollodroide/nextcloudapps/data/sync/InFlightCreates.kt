package com.desarrollodroide.nextcloudapps.data.sync

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * The `PENDING_CREATE` rows whose POST is going out **right now** from the repository.
 *
 * When creating with a connection, the repository inserts the row with its temporary id (so it
 * shows at once) and then does the POST. During those couple of seconds the row is
 * indistinguishable from one that was left without uploading, and if the queue drain runs just then
 * —`PendingSyncWorker` on Android, which WorkManager launches as soon as the network changes; the
 * upload on returning to the foreground— it POSTs it again. The server ends up with two: in Notes
 * "Title" and "Title (2)" (seen when sharing from the Notes sheet with the worker running; the
 * repository's note and the drain's note came out three seconds apart).
 *
 * The repository marks the row for the duration of its POST ([track]) and the drains skip it
 * ([isInFlight]). If the POST fails, the mark is removed and the row is left for the drain as
 * usual. It lives in memory on purpose: if the process dies halfway, there is no mark on return and
 * the drain does what it always does (adopt the twin if the POST did go out).
 */
object InFlightCreates {

    private val ids = MutableStateFlow(emptySet<String>())

    private fun key(module: String, tempId: Int) = "$module:$tempId"

    fun isInFlight(module: String, tempId: Int): Boolean = key(module, tempId) in ids.value

    /** Runs the POST of [tempId] with the mark set, and removes it whatever happens. */
    suspend fun <T> track(module: String, tempId: Int, block: suspend () -> T): T {
        val key = key(module, tempId)
        ids.update { it + key }
        try {
            return block()
        } finally {
            ids.update { it - key }
        }
    }

    const val NOTES = "notes"
    const val DECK = "deck"
    const val BOOKMARKS = "bookmarks"
    /** Bookmarks folders: their own queue, so their own id space. */
    const val BOOKMARK_FOLDERS = "bookmark_folders"
}
