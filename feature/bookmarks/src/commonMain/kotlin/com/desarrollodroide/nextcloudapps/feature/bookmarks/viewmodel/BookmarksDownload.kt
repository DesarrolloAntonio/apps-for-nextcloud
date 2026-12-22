package com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.GetBookmarksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.ManageFoldersUseCase
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark

/**
 * The download of the WHOLE account, one for all the views that come from Room.
 *
 * 1. If the root folder hash is the one of the last full download and there is a cache, nothing has changed and it is
 *    skipped.
 * 2. Otherwise the account is paged (folder=-1 returns every bookmark). The repository stores each page in Room, and
 *    the list follows from there.
 * 3. Only after a COMPLETE paging are the bookmarks deleted on the server pruned and the hash saved.
 */
internal class BookmarksDownload(
    private val getBookmarks: GetBookmarksUseCase,
    private val manageFolders: ManageFoldersUseCase
) {
    sealed interface Outcome {
        data object NothingNew : Outcome
        data class Downloaded(val bookmarks: List<Bookmark>) : Outcome
        data class Failed(val error: Throwable) : Outcome
    }

    private val logger = Logger.withTag("BookmarksDownload")

    /**
     * The root folder hash (`/folder/-1/hash`) as of the last complete download. If the server's is the same, nothing
     * has changed anywhere.
     *
     * After a partial one, it would mark Room as fully synced when it isn't. It is kept on disk per account, so that
     * reopening an unchanged account skips the download too.
     */
    private var lastRootHash: String? = null

    suspend fun restoreRootHash(account: NextcloudAccount) {
        lastRootHash = manageFolders.getPersistedRootHash(account)
    }

    /** @param stored the bookmarks in Room at each moment: some may be created while the pages arrive. */
    suspend fun run(account: NextcloudAccount, stored: () -> List<Bookmark>): Outcome {
        val before = stored().map { it.id }.toSet()
        val rootHash = manageFolders.getFolderHash(account, folderId = ROOT_FOLDER_ID).getOrNull()
        if (before.isNotEmpty() && rootHash != null && rootHash == lastRootHash) {
            logger.d { "Root hash unchanged ($rootHash) — skipping bookmark download" }
            return Outcome.NothingNew
        }

        val downloaded = mutableListOf<Bookmark>()
        // The only sign that the walk reached the END is a short page. Leaving because the pages ran out means there
        // were bookmarks left to download.
        var reachedEnd = false
        for (page in 0 until MAX_PAGES) {
            val bookmarks = getBookmarks(account = account, page = page, limit = PAGE_SIZE)
                .getOrElse { return Outcome.Failed(it) }
            downloaded += bookmarks
            if (bookmarks.size < PAGE_SIZE) {
                reachedEnd = true
                break
            }
        }
        // Pruning with an INCOMPLETE list would delete from Room everything beyond the cap, and saving the hash would
        // make the next start skip the download: the loss would be permanent.
        if (!reachedEnd) {
            logger.w { "The page cap of $MAX_PAGES pages was reached. Not pruning and not saving the hash" }
            return Outcome.Downloaded(downloaded)
        }

        // A SYNCED row that is not in a complete download has been removed on the server and must be dropped here, or
        // it would linger as a "ghost". Rows pending to be uploaded are never pruned, and neither are the ones created
        // while the pages were downloading.
        val createdMeanwhile = stored().map { it.id } - before
        getBookmarks.pruneBookmarksNotIn(account, downloaded.map { it.id } + createdMeanwhile)
        lastRootHash = rootHash
        // Null = the hash request failed: the one that was on disk stays.
        rootHash?.let { manageFolders.setPersistedRootHash(account, it) }
        return Outcome.Downloaded(downloaded)
    }

    private companion object {
        const val PAGE_SIZE = 200

        /** A guard against a server that ignores the pagination: some 10,000 bookmarks. */
        const val MAX_PAGES = 50
    }
}
