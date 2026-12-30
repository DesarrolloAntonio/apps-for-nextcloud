package com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel

import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.GetBookmarksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.ManageFoldersUseCase
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark

/**
 * The download of the WHOLE account, one for all the views that come from Room.
 *
 * 1. If the root folder hash is the one of the last full download, and what is in Room is what came in it, nothing has
 *    changed and it is skipped.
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
     * The last complete download: the root folder hash (`/folder/-1/hash`) and the fingerprint of what came in it.
     *
     * The hash alone does not tell of something added here and deleted on the web before the next download: the server
     * is again as it was, and it would stay here for ever.
     *
     * After a partial one, it would mark Room as fully synced when it isn't. It is kept on disk per account, so that
     * reopening an unchanged account skips the download too.
     */
    private var lastSeal: String? = null

    suspend fun restoreRootHash(account: NextcloudAccount) {
        lastSeal = manageFolders.getPersistedRootHash(account)
    }

    private fun sealOf(rootHash: String, bookmarks: List<Bookmark>): String {
        // Without the ones that are only here, waiting to be created.
        val content = bookmarks.filter { it.id > 0 }.sortedBy { it.id }
            .joinToString("\n") { "${it.id} ${it.url} ${it.title} ${it.description} ${it.tags} ${it.folders}" }
        return "$rootHash ${content.length} ${content.hashCode()}"
    }

    private suspend fun rootHash(account: NextcloudAccount): String? =
        manageFolders.getFolderHash(account, folderId = ROOT_FOLDER_ID).getOrNull()

    /** @param stored the bookmarks in Room at each moment: some may be created while the pages arrive. */
    suspend fun run(account: NextcloudAccount, stored: () -> List<Bookmark>): Outcome {
        val here = stored()
        val before = here.map { it.id }.toSet()
        val rootHash = rootHash(account)
        if (before.isNotEmpty() && rootHash != null && sealOf(rootHash, here) == lastSeal) {
            logger.d { "Root hash unchanged ($rootHash) — skipping bookmark download" }
            return Outcome.NothingNew
        }

        val downloaded = mutableListOf<Bookmark>()
        // The only sign that the walk reached the END is a short page. Leaving because the pages ran out means there
        // were bookmarks left to download.
        var reachedEnd = false
        for (page in 0 until MAX_PAGES) {
            // By the date they were added, which does not change. By the one of their last change, one edited between
            // two pages would jump to the one already read, and it would be taken for deleted.
            val bookmarks = getBookmarks(account = account, page = page, limit = PAGE_SIZE, sortBy = "added")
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
        // Null = the hash request failed: the one that was on disk stays. If it is not the same any more, the list can
        // have some of what has changed meanwhile, and there would be no way to know that it is not up to date.
        if (rootHash != null && rootHash == rootHash(account)) {
            sealOf(rootHash, downloaded).let {
                lastSeal = it
                manageFolders.setPersistedRootHash(account, it)
            }
        }
        return Outcome.Downloaded(downloaded)
    }

    private companion object {
        const val PAGE_SIZE = 200

        /** A guard against a server that ignores the pagination: some 10,000 bookmarks. */
        const val MAX_PAGES = 50
    }
}
