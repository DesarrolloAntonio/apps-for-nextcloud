package com.desarrollodroide.nextcloudapps.data.sync

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * The rows that the repository is uploading **right now**.
 *
 * When creating with a connection, the repository inserts the row with its temporary id (so it
 * shows at once) and then does the POST. During those couple of seconds the row is
 * indistinguishable from one that was left without uploading, and if the queue drain runs just then
 * —`PendingSyncWorker` on Android, which WorkManager launches as soon as the network changes; the
 * upload on returning to the foreground— it POSTs it again. The server would end up with
 * two: in Notes, "Title" and "Title (2)". In Bookmarks the same goes for an edit, which can be more than one request.
 *
 * The repository marks the row for as long as its upload lasts ([track]) and the drains skip it
 * ([isInFlight]). If the upload fails, the mark is removed and the row is left for the drain as
 * usual. It lives in memory on purpose: if the process dies halfway, there is no mark on return and
 * the drain does what it always does (adopt the twin if the POST did go out).
 */
object InFlightUploads {

    /** How many uploads of each row there are: a second edit can start before the first one ends. */
    private val uploads = MutableStateFlow(emptyMap<String, Int>())

    private fun key(module: String, id: Int) = "$module:$id"

    fun isInFlight(module: String, id: Int): Boolean = key(module, id) in uploads.value

    /** Uploads [id] with the mark set, and removes it whatever happens. */
    suspend fun <T> track(module: String, id: Int, block: suspend () -> T): T {
        val key = key(module, id)
        uploads.update { it + (key to (it[key] ?: 0) + 1) }
        try {
            return block()
        } finally {
            uploads.update { all ->
                val left = (all[key] ?: 1) - 1
                if (left == 0) all - key else all + (key to left)
            }
        }
    }

    const val NOTES = "notes"
    const val DECK = "deck"
    const val BOOKMARKS = "bookmarks"
    /** Bookmarks folders: their own queue, so their own id space. */
    const val BOOKMARK_FOLDERS = "bookmark_folders"
}
