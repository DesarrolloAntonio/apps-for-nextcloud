package com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.*
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarksUiState
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkSortBy
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkViewMode
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkFilter
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark
import com.desarrollodroide.nextcloudapps.model.bookmarks.Folder
import com.desarrollodroide.nextcloudapps.model.bookmarks.UpdateBookmarkRequest
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.desarrollodroide.nextcloudapps.common.utils.countOf

class BookmarksViewModel(
    private val getBookmarksUseCase: GetBookmarksUseCase,
    private val manageBookmarksUseCase: ManageBookmarksUseCase,
    private val manageFoldersUseCase: ManageFoldersUseCase,
    private val manageTagsUseCase: ManageTagsUseCase,
    private val manageSharesUseCase: ManageSharesUseCase,
    private val syncPendingBookmarksUseCase: SyncPendingBookmarksUseCase,
    private val sessionUseCase: SessionUseCase
) : ViewModel() {

    private val logger = Logger.withTag("BookmarksViewModel")

    private val _uiState = MutableStateFlow(BookmarksUiState())
    val uiState: StateFlow<BookmarksUiState> = _uiState.asStateFlow()

    private var currentAccount: NextcloudAccount? = null
    private var loadBookmarksJob: Job? = null
    private var loadFolderChildrenJob: Job? = null
    private var observeBookmarksJob: Job? = null
    private var observeFoldersJob: Job? = null

    /**
     * Latest full snapshot of the VISIBLE bookmarks in Room (excludes offline-deleted rows).
     * This is the single source of truth for the list on Room-SOT filters — the UI's
     * [BookmarksUiState.bookmarks] is derived from it by [applyBookmarksFilter]. Not exposed in
     * the UiState (that would change the shared data class shape and break Swift initializers);
     * kept as internal VM plumbing, mirroring Notes' `allNotes` (which lives in its own UiState).
     */
    private var allBookmarks: List<Bookmark> = emptyList()

    /**
     * Option A change-detection: the root folder hash (`/folder/-1/hash`) as of the last successful
     * FULL-account sync. Every Room-SOT view (ALL / folder / ROOT / RECENT / FREQUENTLY_CLICKED)
     * derives its list LOCALLY from the full Room set, so one full sync serves them all — and if the
     * server's current root hash matches this, nothing changed anywhere, so the sync skips the entire
     * `/bookmark` listing download (Room drives the UI). Only ever written after a full paged sync
     * succeeds (never after a partial/failed fetch), so the gate can never mark Room "fully synced"
     * when it isn't. Seeded from disk on account load (persisted per account via
     * ManageFoldersUseCase.getPersistedRootHash) so the baseline survives ViewModel recreation — a
     * reopen of an unchanged account skips the /bookmark download, not just an in-session refresh.
     */
    private var lastRootHash: String? = null

    /**
     * Debounces the post-trash refresh burst. Each trash action (restore,
     * permanently-delete) used to fire 2–3 independent `loadX()` calls in a
     * row; rapid-tapping Restore on several items turned into a network
     * storm. Cancelling and rescheduling a single Job coalesces consecutive
     * actions into one refresh ~[TRASH_REFRESH_DEBOUNCE_MS] after the last tap.
     */
    private var trashRefreshJob: Job? = null

    init {
        loadCurrentAccount()
    }

    private fun loadCurrentAccount() {
        viewModelScope.launch {
            currentAccount = sessionUseCase.getCurrentSession()
            currentAccount?.let { account ->
                // Expose the logged-in username so the UI can tell own folders from ones shared
                // WITH me (foreign folders get a limited action set — no Share/Move/Rename/Delete).
                _uiState.update { it.copy(currentUserId = account.username) }
                // Which foreign folders I can actually edit. It goes here and not in `loadFolders` because
                // it doesn't depend on the tree: only the shared root is stored and its children inherit.
                loadSharedFolderPermissions()
                // Seed the change-detection baseline from disk (persisted per account). This is what
                // lets a reopen of an unchanged account skip the /bookmark download entirely — without
                // it the in-memory hash would reset to null on every ViewModel recreation and the gate
                // could never fire across entries.
                lastRootHash = manageFoldersUseCase.getPersistedRootHash(account)
                // 1. Observe Room (SOT) for the list — reactive; drives uiState.bookmarks via the
                //    current view's filter (applyBookmarksFilter). Optimistic offline writes surface
                //    here automatically, exactly like Notes/News.
                observeBookmarksFromRoom(account)
                // 1b. Room is also the permanent source of the folder TREE. It used to be seeded
                //     once and frozen as soon as you navigated into a folder.
                observeFoldersFromRoom(account)
                // 2. Seed folders/tags from the cache immediately (those still load via network below).
                loadCachedData(account)
                // 3. Keep the offline-sync badge live (consistent with Notes/News).
                observePendingSync(account)
                // 4. Drain mutations queued while offline, then refresh from the network into Room.
                //    loadBookmarks() runs the single hash-gated full-account sync (which also feeds
                //    the sidebar counts via the Room observer); folders/tags hit their own endpoints.
                syncPendingBookmarksUseCase.push(account)
                surfacePushErrors()
                loadBookmarks()
                loadFolders()
                loadTags()
            } ?: run {
                _uiState.update { it.copy(error = "No active session found") }
            }
        }
    }

    /** Mirrors the offline-sync pending count into the UI for the sync badge. */
    private fun observePendingSync(account: NextcloudAccount) {
        viewModelScope.launch {
            syncPendingBookmarksUseCase.observePendingSyncCount(account).collect { count ->
                _uiState.update { it.copy(pendingSyncCount = count) }
            }
        }
        viewModelScope.launch {
            syncPendingBookmarksUseCase.observePendingBookmarkIds(account).collect { ids ->
                _uiState.update { it.copy(pendingBookmarkIds = ids) }
            }
        }
    }

    /**
     * Seeds folders/tags from the Room cache so the sidebar renders instantly on launch.
     * Bookmarks are intentionally NOT seeded here — [observeBookmarksFromRoom] is the SOT for the
     * list and emits the first snapshot on its own.
     */
    private suspend fun loadCachedData(account: NextcloudAccount) {
        try {
            // `folders` is NOT seeded here: [observeFoldersFromRoom] owns it and keeps listening.
            // What is seeded once is `currentFolderChildren`, the list of the current screen, which
            // has different owners depending on the filter.
            val cachedFolders = manageFoldersUseCase.observeFolders(account)
                .firstOrNull() ?: emptyList()
            val cachedTags = manageTagsUseCase.observeTags(account)
                .firstOrNull() ?: emptyList()

            if (cachedFolders.isNotEmpty() || cachedTags.isNotEmpty()) {
                logger.d { "Loaded cached sidebar data: ${cachedFolders.size} folders, ${cachedTags.size} tags" }
                _uiState.update {
                    it.copy(
                        currentFolderChildren = cachedFolders,
                        tags = cachedTags
                    )
                }
            }
        } catch (e: Exception) {
            logger.w(e) { "Failed to load cached data" }
        }
    }

    /**
     * The folder tree follows Room PERMANENTLY.
     *
     * `uiState.folders` used to be seeded once at startup (`firstOrNull()`) and then only rewritten
     * from `loadFolders()`, which **only touches it while at the root** (`rootId == -1`). Two
     * consequences:
     *
     *  - Inside a folder the tree was never repopulated, so the "Move to folder" picker (which reads
     *    this field) **only offered "Root folder"**. Moving a bookmark to another folder was
     *    impossible except to the root.
     *  - Offline, the optimistic write the repository DOES make in Room never reached the screen:
     *    the success snackbar showed, the sidebar did not change, the user repeated the operation
     *    and queued duplicates.
     *
     * With the collector, anything that touches Room (the network refresh, which upserts, or an
     * offline create/rename/delete) shows up immediately. `loadFolders()` no longer writes this
     * field: it still exists to ask the server for the hierarchy, but Room is what paints it.
     */
    private fun observeFoldersFromRoom(account: NextcloudAccount) {
        observeFoldersJob?.cancel()
        observeFoldersJob = viewModelScope.launch {
            manageFoldersUseCase.observeFolders(account).collect { folders ->
                _uiState.update { it.copy(folders = folders) }
            }
        }
    }

    /**
     * Observes Room (source of truth) and re-derives the visible list on every change.
     * Mirrors NotesViewModel.observeNotesFromRoom: the collected snapshot is stored in
     * [allBookmarks] and [applyBookmarksFilter] projects the CURRENT view's filter/folder/tags/
     * search/sort onto it. Re-runs on every Room emission; the filter setters call
     * [applyBookmarksFilter] directly so a filter/sort/search change re-derives without a network
     * round-trip.
     */
    private fun observeBookmarksFromRoom(account: NextcloudAccount) {
        observeBookmarksJob?.cancel()
        observeBookmarksJob = viewModelScope.launch {
            getBookmarksUseCase.observeBookmarks(account).collect { cached ->
                logger.d { "Room emitted ${cached.size} bookmarks" }
                allBookmarks = cached
                applyBookmarksFilter()
                // Sidebar counts are derived from the Room set (NOT a dedicated network paging), so
                // they stay live on optimistic offline writes (create/delete surface here at once).
                applyBookmarkCounts(cached)
            }
        }
    }

    /**
     * Projects the current view onto [allBookmarks] to produce [BookmarksUiState.bookmarks].
     *
     * Only runs for Room-SOT filters ([ROOM_SOT_FILTERS]). Direct-network filters
     * (SHARED_WITH_YOU, DUPLICATED, BROKEN_LINKS, TRASH) manage `uiState.bookmarks` themselves via
     * [loadDirectNetworkFilter]; this self-guards and returns early so a Room emission from an
     * unrelated upsert never clobbers, say, the trash list.
     *
     * Folder scoping / tags / search / sort are all applied LOCALLY here.
     */
    private fun applyBookmarksFilter() {
        val state = _uiState.value
        if (state.activeFilter !in ROOM_SOT_FILTERS) return

        var list = allBookmarks

        // Folder scoping.
        val folder = state.selectedFolder
        when {
            folder != null -> list = list.filter { folder.id in it.folders }
            // ROOT ("No folder"): root bookmarks carry `folders: [-1]` per the Bookmarks API.
            state.activeFilter == BookmarkFilter.ROOT -> list = list.filter { -1 in it.folders }
            // ALL / RECENT / FREQUENTLY_CLICKED with no folder selected → the whole set.
        }

        // Tag selection (AND semantics: a bookmark must carry all selected tags).
        if (state.selectedTags.isNotEmpty()) {
            list = list.filter { bm -> state.selectedTags.all { it in bm.tags } }
        }

        // Local search over title + url.
        val query = state.searchQuery
        if (query.isNotBlank()) {
            list = list.filter {
                it.title.contains(query, ignoreCase = true) || it.url.contains(query, ignoreCase = true)
            }
        }

        // Sort. RECENT/FREQUENTLY_CLICKED are fixed-order views; the rest honour the sort picker.
        val sorted = when (state.activeFilter) {
            BookmarkFilter.RECENT -> list.sortedByDescending { it.added }
            BookmarkFilter.FREQUENTLY_CLICKED -> list.sortedByDescending { it.clickcount }
            else -> sortedForCache(list, state.sortBy)
        }
        _uiState.update { it.copy(bookmarks = sorted) }
    }

    // region Bookmarks loading

    /**
     * Triggers the appropriate list load for the active filter.
     *
     * Room-SOT filters ([ROOM_SOT_FILTERS]) → a BACKGROUND network refresh that writes into Room;
     * the Room observer + [applyBookmarksFilter] drive `uiState.bookmarks` (the network result is
     * NOT written into the UI state directly anymore). Direct-network filters (SHARED_WITH_YOU,
     * DUPLICATED, BROKEN_LINKS, TRASH) are server-computed and not derivable from the local cache,
     * so they still fetch straight into `uiState.bookmarks`.
     */
    fun loadBookmarks() {
        val account = currentAccount ?: return
        if (_uiState.value.activeFilter in ROOM_SOT_FILTERS) {
            refreshRoomBackedBookmarks(account)
        } else {
            loadDirectNetworkFilter(account)
        }
    }

    /**
     * The single, hash-gated FULL-account sync for every Room-SOT view (ALL / folder / ROOT /
     * RECENT / FREQUENTLY_CLICKED). Each of those views derives its list LOCALLY from the full Room
     * set ([applyBookmarksFilter]), so one full sync serves them all — there is no per-view subset
     * fetch anymore, and this loop also replaces the old dedicated count-only paging.
     *
     * Flow:
     *  1. Fingerprint the account with the root folder hash (`/folder/-1/hash`). If it matches the
     *     last successful full sync AND we already have a populated cache → nothing changed anywhere
     *     → skip the entire `/bookmark` download (Room drives the list, the observer keeps counts).
     *  2. Otherwise page the WHOLE account (folder=-1 returns every bookmark; the repository upserts
     *     each page into Room, so the Room observer surfaces the merged set and re-derives the list).
     *  3. On success, recompute counts from the fetched set and remember the fingerprint. The hash is
     *     saved ONLY here — after a complete paged sync — so it can never mark Room "fully synced"
     *     off a partial/failed fetch.
     *
     * Search/tags/folder/sort are NEVER sent to the server; they are applied locally by
     * [applyBookmarksFilter]. Never writes the fetched list into `uiState.bookmarks` directly.
     */
    private fun refreshRoomBackedBookmarks(account: NextcloudAccount) {
        // This sync covers the WHOLE ACCOUNT: it downloads the same thing whichever view asks for
        // it. Cancelling the one already running to start an identical one gains nothing, and with
        // a big download on a slow network **none of them ever finishes**: `loadBookmarks()` is
        // called from ~20 places and each call used to kill the previous one.
        //
        // Measured on the emulator: **68 requests to `/bookmark` and only ONE complete response**,
        // while `/folder` (small) always answered. The user kept seeing "Couldn't sync — showing
        // saved bookmarks" and the bookmark they had just created never appeared.
        //
        // So if one is already running, let it finish.
        if (loadBookmarksJob?.isActive == true) {
            logger.d { "A full sync is already running: not starting another" }
            return
        }
        loadBookmarksJob?.cancel()
        // `cancel()` is needed (it protects against the `loadBookmarks` race, since it is called
        // from ~20 places) but it leaves a loose end: **a cancelled coroutine runs none of its
        // exits**, and the exits below are what turn `isLoading` off. With an empty cache and two
        // loads stepping on each other, `isLoading` stayed `true` forever: endless spinner, no
        // response and no exception, because nothing failed.
        //
        // The fix is to turn the loader off on COMPLETION (whatever happens), not on every
        // `return@launch`. `LAZY` plus a manual start guarantees `loadBookmarksJob` is already
        // assigned when the body starts, so the comparison below is reliable.
        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            // Only show the full-screen loader when we have nothing to show yet.
            val hasCache = allBookmarks.isNotEmpty() || _uiState.value.bookmarks.isNotEmpty()
            _uiState.update { it.copy(isLoading = !hasCache, error = null) }

            // Change-detection gate (applies to ALL Room-SOT views now that they all derive from the
            // full Room set). If the fingerprint is unchanged and we have a populated cache, skip the
            // network entirely — the sidebar counts already reflect Room via the observer.
            val rootHash = manageFoldersUseCase.getFolderHash(account, folderId = -1).getOrNull()
            if (hasCache && rootHash != null && rootHash == lastRootHash) {
                logger.d { "Root hash unchanged ($rootHash) — skipping bookmark download" }
                _uiState.update { it.copy(isLoading = false, error = null) }
                return@launch
            }

            // Page through the ENTIRE account. The hard page cap guards against a server that ignores
            // pagination; the short-page check ends the loop as soon as a page comes back under-full.
            val pageSize = 200
            val maxPages = 50 // ~10k bookmarks ceiling
            val pagedBookmarks = mutableListOf<Bookmark>()
            var page = 0
            var errorMessage: String? = null
            var errored = false
            // The only sign that the walk reached the END is a short page. Leaving because
            // `maxPages` ran out means there were bookmarks left to download.
            var reachedEnd = false
            while (page < maxPages) {
                val result = getBookmarksUseCase(account = account, page = page, limit = pageSize)
                val pageItems = result.getOrNull()
                if (pageItems == null) {
                    errorMessage = result.exceptionOrNull()?.message
                    errored = true
                    break
                }
                pagedBookmarks += pageItems
                if (pageItems.size < pageSize) {
                    reachedEnd = true
                    break
                }
                page++
            }

            if (errored) {
                // Offline / server error: the Room observer keeps whatever is cached on screen (and
                // has already recomputed counts from it). Only surface an error when there is
                // genuinely nothing to show; do NOT save the hash (Room is not fully synced).
                val hasData = allBookmarks.isNotEmpty() || _uiState.value.bookmarks.isNotEmpty()
                _uiState.update {
                    it.copy(isLoading = false, error = if (hasData) null else errorMessage)
                }
                if (hasData) {
                    logger.d { "Network failed, keeping ${allBookmarks.size} cached bookmarks" }
                    // Keeping the cache is fine, staying silent about it is not. The user has just
                    // pulled the list to refresh and would not know it failed. The snackbar warns
                    // without removing the cached items, which is what they still want to see.
                    showSnackbar("Couldn't sync — showing saved bookmarks")
                }
                return@launch
            }

            // If the loop ended because of the page cap and not because of a short page, the walk
            // is INCOMPLETE. Pruning with that list would delete from Room everything beyond the
            // cap (>10k bookmarks), and sealing the hash would make the next start skip the
            // download because "nothing changed": the loss would be frozen in place.
            //
            // `pruneBookmarksNotIn` already documents this precondition ("callers MUST pass the id
            // set from a full, successful paged fetch"); it just wasn't being checked.
            if (!reachedEnd) {
                logger.w {
                    "Incomplete pagination: the page cap of $maxPages pages was reached. " +
                        "Not pruning and not sealing the hash, so what is still missing is not lost."
                }
                applyBookmarkCounts(pagedBookmarks)
                _uiState.update { it.copy(isLoading = false, error = null) }
                return@launch
            }

            // Successful FULL sync. Prune first: this was a complete paged fetch, so any SYNCED row
            // NOT in it was removed on the server (web / another device) and must be dropped locally —
            // otherwise it lingers as a "ghost" now that Room is the SOT. Offline-pending rows are
            // never pruned. The delete re-emits through the Room observer, so the list self-corrects.
            getBookmarksUseCase.pruneBookmarksNotIn(account, pagedBookmarks.map { it.id })
            // Recompute counts from the fetched set (authoritative for accounts >100) and remember the
            // fingerprint so unchanged re-syncs can skip the download.
            applyBookmarkCounts(pagedBookmarks)
            lastRootHash = rootHash
            // Persist the fingerprint so a later ViewModel (reopen) can skip the download when the
            // account is unchanged. Only when the hash was actually fetched (null = hash call failed,
            // sync still succeeded → keep whatever baseline was on disk).
            rootHash?.let { manageFoldersUseCase.setPersistedRootHash(account, it) }
            _uiState.update { it.copy(isLoading = false, error = null) }
        }

        loadBookmarksJob = job
        // Safety net: `invokeOnCompletion` ALWAYS runs: normal end, error and also
        // **cancellation**, which is the case that left the spinner hanging.
        //
        // The guard matters: if a newer job cancelled this one, sending the state is THAT job's
        // business (it has just set `isLoading = true` on purpose). Without the guard, the dying
        // job would turn off the loader of the load that is actually running.
        job.invokeOnCompletion {
            if (loadBookmarksJob === job) {
                _uiState.update { it.copy(isLoading = false) }
            }
        }
        job.start()
    }

    /**
     * Direct network fetch for server-computed filters that can't be derived from Room. Writes the
     * result straight into `uiState.bookmarks` (unchanged from the pre-Room-SOT behaviour).
     */
    private fun loadDirectNetworkFilter(account: NextcloudAccount) {
        loadBookmarksJob?.cancel()
        loadBookmarksJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }

            val result = when (_uiState.value.activeFilter) {
                BookmarkFilter.SHARED_WITH_YOU -> {
                    // Shared folders are painted as cards; the bookmark list stays empty on
                    // purpose — you enter a folder to see what it holds.
                    //
                    // The load goes HERE, not in a loose `loadSharedFolders()`. On its own it ran
                    // outside `isLoading`, so this branch returned an "empty list" at once,
                    // `isLoading` went to false and the screen showed **"Nothing shared yet"** for the
                    // ~30 s it took to fetch the folders (measured with 21 shared folders). The user
                    // read that as having nothing.
                    fetchSharedFolders(account)
                    Result.success(emptyList())
                }
                // SERVER_FILTER_LIMIT + 1 is requested on purpose. The server computes these three
                // filters and they can't be paginated like the main list, so there was a hard cap of
                // 100 and **nobody said so**: with 350 archived you saw 100 and assumed that was all
                // of them. Asking for one extra tells us whether there are more, so we can say so
                // instead of lying by omission.
                BookmarkFilter.ARCHIVED -> getBookmarksUseCase.getArchivedBookmarks(
                    account = account,
                    limit = SERVER_FILTER_LIMIT + 1
                )
                BookmarkFilter.DUPLICATED -> getBookmarksUseCase.getDuplicatedBookmarks(
                    account = account,
                    limit = SERVER_FILTER_LIMIT + 1
                )
                BookmarkFilter.BROKEN_LINKS -> getBookmarksUseCase.getUnavailableBookmarks(
                    account = account,
                    limit = SERVER_FILTER_LIMIT + 1
                )
                BookmarkFilter.UNTAGGED -> getBookmarksUseCase.getUntaggedBookmarks(
                    account = account,
                    limit = SERVER_FILTER_LIMIT + 1
                )
                BookmarkFilter.TRASH -> getBookmarksUseCase.getDeletedBookmarks(account)
                else -> Result.success(emptyList()) // unreachable: Room-SOT filters route elsewhere
            }

            result.fold(
                onSuccess = { bookmarks ->
                    // If the extra element came back, there are more than fit.
                    val truncated = bookmarks.size > SERVER_FILTER_LIMIT
                    val shown = if (truncated) bookmarks.take(SERVER_FILTER_LIMIT) else bookmarks
                    networkBookmarks = shown
                    _uiState.update { it.copy(bookmarks = applyLocalSearch(shown), isLoading = false) }
                    if (truncated) {
                        showSnackbar("Showing the first $SERVER_FILTER_LIMIT — there are more")
                    }
                },
                onFailure = { exception ->
                    if (_uiState.value.bookmarks.isNotEmpty()) {
                        _uiState.update { it.copy(error = null, isLoading = false) }
                        logger.d { "Network failed, keeping current bookmarks" }
                        showSnackbar("Couldn't sync — showing saved bookmarks")
                    } else {
                        _uiState.update { it.copy(error = exception.message, isLoading = false) }
                    }
                }
            )
        }
    }

    fun refreshBookmarks() {
        val account = currentAccount
        if (account == null) {
            loadBookmarks()
            loadFolders()
            loadTags()
            return
        }
        // Drain offline mutations first so the subsequent pull sees them on the server, then refresh.
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true) }
            val pendingBefore = _uiState.value.pendingSyncCount
            try {
                syncPendingBookmarksUseCase.push(account)
                surfacePushErrors()
                // Single hash-gated sync (also refreshes counts); folders/tags hit their own endpoints.
                loadBookmarks()
                loadFolders()
                loadTags()
                // Keep the pull spinner up until the main list load actually finishes.
                loadBookmarksJob?.join()
                // If the user had queued changes and some are STILL pending after a manual drain,
                // tell them — otherwise a failed push (e.g. a 429 rate-limit) looks like "nothing
                // happened". push() logs per-item failures but returns the
                // success count, so we read the residual count instead.
                if (pendingBefore > 0) {
                    val stillPending = syncPendingBookmarksUseCase
                        .observePendingSyncCount(account).firstOrNull() ?: 0
                    if (stillPending > 0) {
                        showSnackbar("${countOf(stillPending, "change")} couldn't sync yet — will retry")
                    }
                }
            } finally {
                _uiState.update { it.copy(isRefreshing = false) }
            }
        }
    }

    /** Recomputes the sidebar tag/folder/total counts from a bookmark list. */
    private fun applyBookmarkCounts(bookmarks: List<Bookmark>) {
        val tagCountsMap = mutableMapOf<String, Int>()
        val folderCountsMap = mutableMapOf<Int, Int>()
        bookmarks.forEach { bookmark ->
            bookmark.tags.forEach { tag ->
                tagCountsMap[tag] = (tagCountsMap[tag] ?: 0) + 1
            }
            bookmark.folders.forEach { folderId ->
                folderCountsMap[folderId] = (folderCountsMap[folderId] ?: 0) + 1
            }
        }
        _uiState.update {
            it.copy(
                totalBookmarkCount = bookmarks.size,
                tagCounts = tagCountsMap,
                folderCounts = folderCountsMap
            )
        }
    }

    private fun sortedForCache(list: List<Bookmark>, sortBy: BookmarkSortBy): List<Bookmark> = when (sortBy) {
        BookmarkSortBy.LAST_MODIFIED -> list.sortedByDescending { it.lastmodified ?: it.added }
        BookmarkSortBy.TITLE -> list.sortedBy { it.title.lowercase() }
        BookmarkSortBy.URL -> list.sortedBy { it.url.lowercase() }
        BookmarkSortBy.CLICK_COUNT -> list.sortedByDescending { it.clickcount }
        BookmarkSortBy.ADDED -> list.sortedByDescending { it.added }
    }

    // endregion

    // region Folders

    /**
     * Counts what the server REJECTED when draining the queue.
     *
     * `push()` returns how many items were uploaded, and the ones that failed only left a
     * `logger.e`. The case that exposed it: a subfolder created inside a folder shared by another
     * user. The API answers 400 "Could not find parent folder", the retry on every start will
     * never work, and the user ends up with a folder that only exists on their phone without
     * knowing.
     */
    private fun surfacePushErrors() {
        val errors = syncPendingBookmarksUseCase.lastPushErrors
        if (errors.isEmpty()) return
        showSnackbar(
            if (errors.size == 1) errors.first()
            else "${errors.size} pending changes were rejected by the server. ${errors.first()}"
        )
    }

    fun loadFolders() {
        val account = currentAccount ?: return

        viewModelScope.launch {
            val rootId = _uiState.value.selectedFolder?.id ?: -1
            manageFoldersUseCase.getFolderHierarchy(account, root = rootId).fold(
                onSuccess = { folders ->
                    _uiState.update { state ->
                        // The sidebar tree is NOT written here any more. The network response has
                        // been saved in Room and [observeFoldersFromRoom] paints it; writing it from
                        // here too would leave `folders` frozen again as soon as you navigate into a
                        // folder (`rootId != -1`), which was the original bug.
                        val next = state
                        // `currentFolderChildren` is an OVERLOADED field: under TRASH it
                        // holds the deleted folders and under SHARED_WITH_YOU the shared ones
                        // (see loadDeletedFolders / loadSharedFolders). Writing the LIVE
                        // hierarchy into it while one of those filters is active is how a
                        // destructive action could end up aimed at folders that were never in
                        // the trash — both "Empty trash" and the per-row "delete permanently"
                        // act on whatever this list contains. Never clobber it from here.
                        val filterOwnsTheList = next.activeFilter == BookmarkFilter.TRASH ||
                            next.activeFilter == BookmarkFilter.SHARED_WITH_YOU
                        if (filterOwnsTheList) next else next.copy(currentFolderChildren = folders)
                    }
                },
                onFailure = { error ->
                    logger.d { "Network failed for folders, using cached data" }
                }
            )
        }
    }

    /**
     * Jumps to a folder from the SIDEBAR, without stacking it on the way back.
     *
     * [navigateToFolder] models a descent: it pushes the current folder onto `folderStack` so that
     * back returns to the parent. From the sidebar that is wrong: the tree there shows absolute
     * paths, so tapping a folder is a JUMP, not a descent. On a tablet, where the sidebar and the
     * list coexist, going from folder A to B to C left `[A, B]` stacked and back walked the visit
     * history instead of the real hierarchy. On a phone it went unnoticed: there the sidebar is
     * the root, `selectedFolder` is null and the stack already came out empty.
     *
     * It is a separate function and not a parameter with a default on purpose: Kotlin defaults
     * don't cross to Obj-C, and Swift calls `navigateToFolder(folder:)` in three places.
     */
    fun jumpToFolder(folder: Folder) {
        _uiState.update { it.copy(selectedFolder = null, folderStack = emptyList()) }
        navigateToFolder(folder)
    }

    fun navigateToFolder(folder: Folder) {
        val currentFolder = _uiState.value.selectedFolder
        _uiState.update { state ->
            val newStack = if (currentFolder != null) {
                state.folderStack + currentFolder
            } else {
                emptyList()
            }
            // When we enter the first folder of a navigation session, remember the filter
            // we came from so that backing out can restore it (e.g. "Shared with you").
            val entryFilter = state.folderEntryFilter ?: state.activeFilter
            state.copy(
                selectedFolder = folder,
                folderStack = newStack,
                activeFilter = BookmarkFilter.ALL,
                folderEntryFilter = entryFilter,
                selectedTags = emptySet(),
                searchQuery = "",
                // Multi-selection belongs to the folder being left behind. Without clearing it,
                // the bar kept counting bookmarks that are no longer visible, and a bulk move or
                // delete would act on them (seen on tablet, where sidebar and list coexist).
                selectedBookmarks = emptySet(),
                isBulkMode = false,
                // Clear previous folder's contents so the user isn't shown
                // the wrong bookmarks/subfolders while the new fetch is in flight.
                bookmarks = emptyList(),
                currentFolderChildren = emptyList()
            )
        }
        // Instant: project the folder scope onto the cached set, then refresh in the background.
        applyBookmarksFilter()
        loadBookmarks()
        loadFolderChildren(folder.id)
    }

    fun navigateUp(): Boolean {
        val state = _uiState.value
        if (state.selectedFolder == null) return false

        val stack = state.folderStack
        // If there is no parent on the stack, we're at the top of the folder stack
        // (the user came from the sidebar/home).
        if (stack.isEmpty()) {
            // If we entered from a non-ALL filter (e.g. "Shared with you"), restore it
            // so the user sees the filter they came from instead of exiting to home.
            val entryFilter = state.folderEntryFilter
            if (entryFilter != null && entryFilter != BookmarkFilter.ALL) {
                _uiState.update {
                    it.copy(
                        selectedFolder = null,
                        folderStack = emptyList(),
                        folderEntryFilter = null,
                        activeFilter = entryFilter,
                        bookmarks = emptyList(),
                        currentFolderChildren = emptyList()
                    )
                }
                applyBookmarksFilter()
                loadBookmarks()
                if (entryFilter == BookmarkFilter.SHARED_WITH_YOU) {
                    loadSharedFolders()
                }
                return true
            }
            // Entry was ALL (or no entry filter tracked) → pop out to the sidebar.
            return false
        }

        val parentFolder = stack.last()
        _uiState.update {
            it.copy(
                selectedFolder = parentFolder,
                folderStack = stack.dropLast(1),
                // Clear contents while the parent's data loads.
                bookmarks = emptyList(),
                currentFolderChildren = emptyList()
            )
        }
        applyBookmarksFilter()
        loadBookmarks()
        loadFolderChildren(parentFolder.id)
        return true
    }

    fun navigateToRoot() {
        _uiState.update {
            it.copy(
                selectedFolder = null,
                folderStack = emptyList(),
                folderEntryFilter = null,
                activeFilter = BookmarkFilter.ALL,
                // Multi-selection belongs to the view being left behind. Without clearing it,
                // the bar kept counting bookmarks that are no longer visible, and a bulk move or
                // delete would act on them (seen on tablet, where sidebar and list coexist).
                selectedBookmarks = emptySet(),
                isBulkMode = false
            )
        }
        applyBookmarksFilter()
        loadBookmarks()
        loadFolderChildren(-1)
    }

    /** Loads the folders shared with the current user into `currentFolderChildren`. */
    private fun loadSharedFolders() {
        val account = currentAccount ?: return
        loadFolderChildrenJob?.cancel()
        loadFolderChildrenJob = viewModelScope.launch {
            fetchSharedFolders(account)
        }
    }

    /**
     * Fetches the folders others have shared with me. **Suspends**: the caller decides whether
     * that happens inside an `isLoading` or in its own coroutine.
     */
    private suspend fun fetchSharedFolders(account: NextcloudAccount) {
        getBookmarksUseCase.getSharedWithMeFolders(account).fold(
            onSuccess = { folders ->
                _uiState.update { it.copy(currentFolderChildren = folders.distinctById()) }
            },
            onFailure = { error ->
                logger.w(error) { "Failed to load shared folders" }
                _uiState.update { it.copy(currentFolderChildren = emptyList()) }
            }
        )
    }

    /** Loads folders currently in trash into `currentFolderChildren`. */
    private fun loadDeletedFolders() {
        val account = currentAccount ?: return
        loadFolderChildrenJob?.cancel()
        loadFolderChildrenJob = viewModelScope.launch {
            getBookmarksUseCase.getDeletedFolders(account).fold(
                onSuccess = { folders ->
                    _uiState.update { it.copy(currentFolderChildren = folders.distinctById()) }
                },
                onFailure = { error ->
                    logger.w(error) { "Failed to load deleted folders" }
                    _uiState.update { it.copy(currentFolderChildren = emptyList()) }
                }
            )
        }
    }

    /**
     * Deduplicates a folder list by `id`, keeping first occurrence order.
     *
     * Defensive: Nextcloud's `/folder/deleted` endpoint sometimes returns the
     * same folder twice when a deleted folder also appears as a child of
     * another deleted folder (the server flattens the tree). If we hand those
     * duplicates to `LazyColumn` it throws `IllegalArgumentException: Key
     * "folder_N" was already used`. Apply this filter at the state-write edge
     * so every consumer (grid, list, tablet sidebar) sees a clean list.
     */
    private fun List<Folder>.distinctById(): List<Folder> =
        distinctBy { it.id }

    private fun loadFolderChildren(folderId: Int) {
        val account = currentAccount ?: return
        // Cancel any in-flight folder-children fetch so a slower previous response
        // cannot overwrite newer state (fixes race where entering a folder and
        // pressing back quickly leaves currentFolderChildren = []).
        loadFolderChildrenJob?.cancel()
        loadFolderChildrenJob = viewModelScope.launch {
            manageFoldersUseCase.getFolderHierarchy(account, root = folderId, layers = 1).fold(
                onSuccess = { children ->
                    _uiState.update { it.copy(currentFolderChildren = children) }
                },
                onFailure = { error ->
                    logger.w(error) { "Failed to load folder children" }
                    _uiState.update { it.copy(currentFolderChildren = emptyList()) }
                }
            )
        }
    }

    fun createFolder(title: String, parentFolder: Int? = null) {
        val account = currentAccount ?: return
        viewModelScope.launch {
            val parent = parentFolder ?: _uiState.value.selectedFolder?.id ?: -1
            manageFoldersUseCase.createFolder(account, title, parent).fold(
                onSuccess = {
                    _uiState.update { it.copy(showCreateFolderDialog = false) }
                    loadFolders()
                    loadFolderChildren(_uiState.value.selectedFolder?.id ?: -1)
                    showSnackbar("Folder created")
                },
                onFailure = { e ->
                    showSnackbar("Failed to create folder: ${e.message}")
                }
            )
        }
    }

    fun renameFolder(folder: Folder, newTitle: String) {
        val account = currentAccount ?: return
        viewModelScope.launch {
            manageFoldersUseCase.updateFolder(account, folder.id, title = newTitle).fold(
                onSuccess = {
                    _uiState.update { it.copy(editingFolder = null) }
                    loadFolders()
                    loadFolderChildren(_uiState.value.selectedFolder?.id ?: -1)
                    showSnackbar("Folder renamed")
                },
                onFailure = { e ->
                    showSnackbar("Failed to rename folder: ${e.message}")
                }
            )
        }
    }

    fun deleteFolder(folder: Folder) {
        val account = currentAccount ?: return
        viewModelScope.launch {
            manageFoldersUseCase.deleteFolder(account, folder.id).fold(
                onSuccess = {
                    _uiState.update { it.copy(folderToDelete = null) }
                    // If we're inside the deleted folder, navigate up
                    if (_uiState.value.selectedFolder?.id == folder.id) {
                        navigateUp()
                    }
                    loadFolders()
                    loadFolderChildren(_uiState.value.selectedFolder?.id ?: -1)
                    showSnackbar("Folder deleted")
                },
                onFailure = { e ->
                    showSnackbar("Failed to delete folder: ${e.message}")
                }
            )
        }
    }

    fun moveFolder(folder: Folder, targetFolderId: Int) {
        val account = currentAccount ?: return
        viewModelScope.launch {
            manageFoldersUseCase.moveFolder(account, folder.id, targetFolderId).fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(showMoveFolderPicker = false, movingFolder = null)
                    }
                    loadFolders()
                    loadFolderChildren(_uiState.value.selectedFolder?.id ?: -1)
                    showSnackbar("Folder moved")
                },
                onFailure = { e ->
                    showSnackbar("Failed to move folder: ${e.message}")
                }
            )
        }
    }

    fun showCreateFolderDialog() {
        _uiState.update { it.copy(showCreateFolderDialog = true) }
    }

    fun dismissCreateFolderDialog() {
        _uiState.update { it.copy(showCreateFolderDialog = false) }
    }

    fun showEditFolder(folder: Folder) {
        _uiState.update { it.copy(editingFolder = folder) }
    }

    fun dismissEditFolder() {
        _uiState.update { it.copy(editingFolder = null) }
    }

    fun showDeleteFolder(folder: Folder) {
        _uiState.update { it.copy(folderToDelete = folder) }
    }

    fun dismissDeleteFolder() {
        _uiState.update { it.copy(folderToDelete = null) }
    }

    fun showMoveFolderPicker(folder: Folder) {
        _uiState.update { it.copy(showMoveFolderPicker = true, movingFolder = folder) }
    }

    fun dismissMoveFolderPicker() {
        _uiState.update { it.copy(showMoveFolderPicker = false, movingFolder = null) }
    }

    // Folder details
    fun showFolderDetails(folder: Folder) {
        _uiState.update { it.copy(folderToShowDetails = folder) }
    }

    fun dismissFolderDetails() {
        _uiState.update { it.copy(folderToShowDetails = null) }
    }

    // Folder selection (bulk)

    /**
     * In selection mode, folders owned by someone else cannot be ticked.
     *
     * A folder shared WITH you is not yours: the server refuses to delete or move it. But
     * selection mode used to let you tick it anyway, so you put five folders in the selection,
     * tapped delete, and two failed, with half the batch done and no way to tell which was which.
     * The row menu already hid those actions for foreign folders; the checkbox had been left out
     * of that rule.
     *
     * Deselecting is ALWAYS allowed: if something is already selected, removing it cannot fail.
     */
    fun toggleFolderSelection(folderId: Int) {
        _uiState.update { state ->
            if (state.selectedFolders.contains(folderId)) {
                val newSelection = state.selectedFolders - folderId
                return@update state.copy(
                    selectedFolders = newSelection,
                    isFolderSelectionMode = newSelection.isNotEmpty()
                )
            }
            if (!state.canManageFolder(folderId)) {
                logger.d { "Folder $folderId belongs to another user and is not writable: left out of the batch" }
                return@update state
            }
            val newSelection = state.selectedFolders + folderId
            state.copy(
                selectedFolders = newSelection,
                isFolderSelectionMode = newSelection.isNotEmpty()
            )
        }
    }

    /**
     * Can this folder be **managed** (rename, move, delete, share)?
     *
     * Being the owner is not the only way. Nextcloud shares each folder with its own `canWrite`,
     * and on the web a shared folder **with write access** can be edited just like your own. The
     * app used to compare `folder.userId` with the session username and nothing else, so it left
     * folders as *read only* that the server did allow you to edit. [writableSharedFolders] holds
     * the server's answer; see [loadSharedFolderPermissions].
     *
     * `userId == null` is an own folder that the server doesn't annotate. And if the folder is not
     * in the tree it is not blocked: not knowing whose it is does not mean it is someone else's.
     */
    private fun BookmarksUiState.canManageFolder(folderId: Int): Boolean {
        val folder = findFolder(folderId) ?: return true
        if (folder.userId == null || folder.userId == currentUserId) return true
        // The permission is granted on the ROOT of the shared subtree, so for a child we have to
        // walk up. Only the root is stored, on purpose: that way the permission doesn't depend on
        // the tree having been loaded when the server's answer arrived.
        var current: Folder? = folder
        val visited = mutableSetOf<Int>()
        while (current != null && visited.add(current.id)) {
            if (current.id in writableSharedFolders) return true
            current = current.parentFolder.takeIf { it != -1 }?.let { findFolder(it) }
        }
        return false
    }

    private fun BookmarksUiState.findFolder(folderId: Int): Folder? {
        fun find(list: List<Folder>): Folder? {
            for (folder in list) {
                if (folder.id == folderId) return folder
                folder.children?.let { children -> find(children)?.let { return it } }
            }
            return null
        }
        return find(folders)
    }

    /**
     * Asks the server which of the folders shared WITH me I can write to.
     *
     * `GET /folder/shared` gives the ids; `GET /folder/{id}/shares` gives, for each one, the share
     * in which I am the participant, with its `canWrite`. The permission is inherited downwards:
     * the share is made on the root of the subtree, and children inherit it by walking up the tree
     * in [canManageFolder].
     *
     * If this fails the set is left as it is: getting no answer is not the same as getting a
     * "no", and blocking because we couldn't ask is the failure being fixed here.
     */
    private fun loadSharedFolderPermissions() {
        val account = currentAccount ?: return
        viewModelScope.launch {
            val me = _uiState.value.currentUserId ?: return@launch
            // Only the IDs. Asking for the detail of each folder was one serial request per folder
            // (~1.4 s on the emulator): with five shared folders the menu spent almost ten seconds
            // showing "read only" before correcting itself. Deciding permissions doesn't need the
            // detail.
            val sharedIds = getBookmarksUseCase.getSharedWithMeFolderIds(account).getOrElse {
                logger.w(it) { "Could not read the folders shared with me" }
                return@launch
            }
            // In PARALLEL, on purpose. One call per shared folder, in series, took ~1 s each: with
            // five folders the menu spent five seconds showing "read only" before correcting
            // itself. They are independent of each other, so there is no reason to chain them.
            val writableRoots = sharedIds.map { id ->
                async {
                    val canWrite = manageSharesUseCase.getFolderShares(account, id)
                        .getOrElse { emptyList() }
                        .any { it.participant == me && it.canWrite }
                    id.takeIf { canWrite }
                }
            }.awaitAll().filterNotNull().toSet()

            logger.d {
                "Shared folder permissions: me=$me, shared with me=" +
                    "$sharedIds, writable=$writableRoots"
            }
            _uiState.update { it.copy(writableSharedFolders = writableRoots) }
        }
    }


    fun clearFolderSelection() {
        _uiState.update { it.copy(selectedFolders = emptySet(), isFolderSelectionMode = false) }
    }

    // A batch reports what FAILED, not only what went well.
    //
    // With `onFailure = { }` and a message that only counted successes, selecting five and having
    // the server reject two was announced as "3 deleted": true and misleading at once, since the
    // other two were still there and the user had no way to know. It really happens with another
    // user's content in shared folders. Same format as `moveSelectedFolders`.
    fun deleteSelectedFolders() {
        val account = currentAccount ?: return
        val selected = _uiState.value.selectedFolders.toList()
        viewModelScope.launch {
            var successCount = 0
            var lastError: String? = null
            selected.forEach { folderId ->
                manageFoldersUseCase.deleteFolder(account, folderId)
                    .onSuccess { successCount++ }
                    .onFailure { e ->
                        lastError = e.message
                        logger.w(e) { "Could not delete folder $folderId" }
                    }
            }
            clearFolderSelection()
            loadFolders()
            loadFolderChildren(_uiState.value.selectedFolder?.id ?: -1)
            val failed = selected.size - successCount
            showSnackbar(
                if (failed == 0) countOf(successCount, "folder") + " deleted"
                else "$successCount deleted, $failed failed" + (lastError?.let { ": $it" } ?: "")
            )
        }
    }

    fun moveSelectedFolders(targetFolderId: Int) {
        val account = currentAccount ?: return
        val selected = _uiState.value.selectedFolders.toList()
        viewModelScope.launch {
            var successCount = 0
            var lastError: String? = null
            selected.forEach { folderId ->
                manageFoldersUseCase.moveFolder(account, folderId, targetFolderId)
                    .onSuccess { successCount++ }
                    .onFailure { lastError = it.message }
            }
            clearFolderSelection()
            loadFolders()
            loadFolderChildren(_uiState.value.selectedFolder?.id ?: -1)
            val failed = selected.size - successCount
            // Surface failures — e.g. folders inside a folder SHARED WITH you belong to the
            // owner's tree and the server refuses to move them out.
            showSnackbar(
                if (failed == 0) countOf(successCount, "folder") + " moved"
                else "$successCount moved, $failed failed" + (lastError?.let { ": $it" } ?: "")
            )
        }
    }

    // Folder sharing
    fun showShareFolder(folder: Folder) {
        _uiState.update { it.copy(sharingFolder = folder, isLoadingShares = true) }
        loadFolderShares(folder.id)
        loadPublicLink(folder.id)
    }

    fun dismissShareFolder() {
        _uiState.update {
            it.copy(
                sharingFolder = null,
                folderShares = emptyList(),
                folderPublicLink = null,
                isLoadingShares = false
            )
        }
    }

    private fun loadFolderShares(folderId: Int) {
        val account = currentAccount ?: return
        viewModelScope.launch {
            manageSharesUseCase.getFolderShares(account, folderId)
                .onSuccess { shares ->
                    _uiState.update { it.copy(folderShares = shares, isLoadingShares = false) }
                }
                .onFailure {
                    _uiState.update { it.copy(isLoadingShares = false) }
                }
        }
    }

    private fun loadPublicLink(folderId: Int) {
        val account = currentAccount ?: return
        viewModelScope.launch {
            manageSharesUseCase.getPublicLink(account, folderId)
                .onSuccess { url -> _uiState.update { it.copy(folderPublicLink = url) } }
                .onFailure { _uiState.update { it.copy(folderPublicLink = null) } }
        }
    }

    fun shareWithUser(username: String, canWrite: Boolean = false, canShare: Boolean = false) {
        val account = currentAccount ?: return
        val folderId = _uiState.value.sharingFolder?.id ?: return
        viewModelScope.launch {
            manageSharesUseCase.shareWithUser(account, folderId, username, canWrite, canShare)
                .onSuccess { loadFolderShares(folderId); showSnackbar("Shared with $username") }
                .onFailure { e -> showSnackbar(e.message ?: "Failed to share") }
        }
    }

    fun updateSharePermissions(shareId: Int, canWrite: Boolean, canShare: Boolean) {
        val account = currentAccount ?: return
        viewModelScope.launch {
            manageSharesUseCase.updateSharePermissions(account, shareId, canWrite, canShare)
                .onSuccess { share ->
                    _uiState.update { state ->
                        state.copy(folderShares = state.folderShares.map {
                            if (it.id == shareId) share else it
                        })
                    }
                }
                .onFailure { e -> showSnackbar(e.message ?: "Failed to update permissions") }
        }
    }

    fun deleteShare(shareId: Int) {
        val account = currentAccount ?: return
        val folderId = _uiState.value.sharingFolder?.id ?: return
        viewModelScope.launch {
            manageSharesUseCase.deleteShare(account, shareId)
                .onSuccess { loadFolderShares(folderId); showSnackbar("Share removed") }
                .onFailure { e -> showSnackbar(e.message ?: "Failed to remove share") }
        }
    }

    fun togglePublicLink() {
        val account = currentAccount ?: return
        val folderId = _uiState.value.sharingFolder?.id ?: return
        viewModelScope.launch {
            if (_uiState.value.folderPublicLink != null) {
                manageSharesUseCase.deletePublicLink(account, folderId)
                    .onSuccess {
                        _uiState.update { it.copy(folderPublicLink = null) }
                        showSnackbar("Public link removed")
                    }
                    .onFailure { e -> showSnackbar(e.message ?: "Failed") }
            } else {
                manageSharesUseCase.createPublicLink(account, folderId)
                    .onSuccess { url ->
                        _uiState.update { it.copy(folderPublicLink = url) }
                        showSnackbar("Public link created")
                    }
                    .onFailure { e -> showSnackbar(e.message ?: "Failed") }
            }
        }
    }

    // endregion

    // region Tags

    fun loadTags() {
        val account = currentAccount ?: return

        viewModelScope.launch {
            manageTagsUseCase.getTags(account).fold(
                onSuccess = { tags ->
                    _uiState.update { it.copy(tags = tags) }
                },
                onFailure = { error ->
                    logger.d { "Network failed for tags, using cached data" }
                }
            )
        }
    }

    fun renameTag(oldTag: String, newTag: String) {
        val account = currentAccount ?: return
        viewModelScope.launch {
            manageTagsUseCase.renameTag(account, oldTag, newTag).fold(
                onSuccess = {
                    _uiState.update { state ->
                        state.copy(
                            editingTag = null,
                            selectedTags = state.selectedTags.map {
                                if (it == oldTag) newTag else it
                            }.toSet()
                        )
                    }
                    loadTags()
                    loadBookmarks()
                    showSnackbar("Tag renamed")
                },
                onFailure = { e ->
                    showSnackbar("Failed to rename tag: ${e.message}")
                }
            )
        }
    }

    fun deleteTag(tag: String) {
        val account = currentAccount ?: return
        viewModelScope.launch {
            manageTagsUseCase.deleteTag(account, tag).fold(
                onSuccess = {
                    _uiState.update { state ->
                        state.copy(
                            selectedTags = state.selectedTags - tag
                        )
                    }
                    loadTags()
                    loadBookmarks()
                    showSnackbar("Tag deleted")
                },
                onFailure = { e ->
                    showSnackbar("Failed to delete tag: ${e.message}")
                }
            )
        }
    }

    fun showEditTag(tag: String) {
        _uiState.update { it.copy(editingTag = tag) }
    }

    fun dismissEditTag() {
        _uiState.update { it.copy(editingTag = null) }
    }

    // endregion

    // region Bookmark CRUD

    /**
     * @param folderIdOverride explicit destination folder chosen by the user.
     *   `null` = keep the legacy behaviour (create in the currently-selected folder,
     *   or root if none). `-1` = force root ("No folder"). `>= 0` = that folder id.
     */
    fun createBookmark(
        url: String,
        title: String,
        description: String = "",
        tags: List<String> = emptyList(),
        folderIdOverride: Int? = null
    ) {
        val account = currentAccount ?: return

        val folders: List<Int> = when {
            folderIdOverride == null ->
                _uiState.value.selectedFolder?.let { listOf(it.id) } ?: emptyList()
            // Only -1 is the root ("No folder"). Any other negative is a folder created offline
            // (temporary id): `< 0` used to take it for the root and the bookmark ended up outside
            // the folder.
            folderIdOverride == ROOT_FOLDER_ID -> emptyList()
            else -> listOf(folderIdOverride)
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }

            manageBookmarksUseCase.createBookmark(
                account = account,
                url = url,
                title = title,
                description = description,
                tags = tags,
                folders = folders
            ).fold(
                onSuccess = {
                    // The repository already inserted an optimistic PENDING_CREATE row in Room, so
                    // the Room observer surfaces the new bookmark at the top of the list without a
                    // network round-trip. Just clear the loader, kick a background refresh, and
                    // bump the scroll-to-top event.
                    _uiState.update { it.copy(isLoading = false) }
                    loadBookmarks()
                    showSnackbar("Bookmark created")
                    _uiState.update { it.copy(scrollToTopEvent = it.scrollToTopEvent + 1) }
                },
                onFailure = { exception ->
                    _uiState.update { it.copy(isLoading = false) }
                    // Prefer a snackbar over the full-screen error banner here — the
                    // list stays visible and the user can retry without losing context.
                    showSnackbar("Failed to create bookmark: ${exception.message ?: "unknown error"}")
                }
            )
        }
    }

    fun updateBookmark(
        bookmark: Bookmark,
        title: String? = null,
        description: String? = null,
        tags: List<String>? = null,
        url: String? = null,
        folders: List<Int>? = null
    ) {
        val account = currentAccount ?: return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }

            // Only what the user changed relative to what the dialog opened with is sent. It used
            // to send EVERYTHING, with the values from when the dialog opened, and whatever the web
            // or another device had written meanwhile was lost silently (changing the title wiped
            // the description written on the server). The Bookmarks PUT accepts individual fields:
            // whatever is not sent, the server leaves as it is.
            manageBookmarksUseCase.updateBookmark(
                account = account,
                bookmarkId = bookmark.id,
                url = url?.takeIf { it != bookmark.url },
                title = title?.takeIf { it != bookmark.title },
                description = description?.takeIf { it != bookmark.description },
                tags = tags?.takeIf { it != bookmark.tags },
                folders = folders
            ).fold(
                onSuccess = { updatedBookmark ->
                    // Update selected bookmark if it's the same one
                    _uiState.update { state ->
                        state.copy(
                            selectedBookmark = if (state.selectedBookmark?.id == bookmark.id)
                                updatedBookmark else state.selectedBookmark
                        )
                    }
                    loadBookmarks()
                    showSnackbar("Bookmark updated")
                },
                onFailure = { exception ->
                    _uiState.update {
                        it.copy(
                            error = "Failed to update bookmark: ${exception.message}",
                            isLoading = false
                        )
                    }
                }
            )
        }
    }

    fun deleteBookmark(bookmarkId: Int) {
        val account = currentAccount ?: return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }

            manageBookmarksUseCase.deleteBookmark(
                account = account,
                bookmarkId = bookmarkId
            ).fold(
                onSuccess = {
                    _uiState.update { state ->
                        state.copy(
                            selectedBookmark = if (state.selectedBookmark?.id == bookmarkId)
                                null else state.selectedBookmark
                        )
                    }
                    loadBookmarks()
                    showSnackbar("Moved to trash")
                },
                onFailure = { exception ->
                    _uiState.update {
                        it.copy(
                            error = "Failed to delete bookmark: ${exception.message}",
                            isLoading = false
                        )
                    }
                }
            )
        }
    }

    /**
     * MOVES a bookmark to [targetFolderId]: adds it to the target and removes it from its current
     * folders.
     *
     * It used to only do the "add". In Bookmarks a bookmark can belong to SEVERAL folders, so
     * adding is not moving: the bookmark also stayed in the source and the user saw a duplicate,
     * while the UI said "Bookmark moved".
     *
     * Order matters: add first and remove only afterwards. If it were removed first and the add
     * failed, the bookmark would be left without a folder. If the removal fails, it ends up in
     * both, which is annoying but not destructive, and the user is told.
     */
    fun moveBookmarkToFolder(bookmark: Bookmark, targetFolderId: Int) {
        val account = currentAccount ?: return
        viewModelScope.launch {
            // Removing a bookmark from a folder puts it in the server's TRASH (it shows up in
            // /bookmark/deleted even though it is still alive in the target), so every "move" filled
            // the trash with copies. Changing its folders in one go with a PUT `folders` moves it
            // without a trash entry. If that fails (e.g. a shared folder the PUT doesn't accept) we
            // carry on with add + remove, as before.
            val moved = manageBookmarksUseCase.updateBookmark(account, bookmark.id, folders = listOf(targetFolderId))
            if (moved.isSuccess) {
                loadBookmarks()
                showSnackbar("Bookmark moved")
                return@launch
            }
            val added = manageBookmarksUseCase.addBookmarkToFolder(account, bookmark.id, targetFolderId)
            if (added.isFailure) {
                showSnackbar("Failed to move bookmark: ${added.exceptionOrNull()?.message}")
                return@launch
            }
            val leftBehind = removeFromOtherFolders(account, bookmark, targetFolderId)
            loadBookmarks()
            if (leftBehind == 0) {
                showSnackbar("Bookmark moved")
            } else {
                showSnackbar("Copied, but couldn't remove it from $leftBehind folder(s)")
            }
        }
    }

    /**
     * Removes [bookmark] from all its folders except [keepFolderId]. Returns how many failed.
     * The root (-1) counts too: otherwise moving a bookmark from the root to a folder would leave
     * it visible in "No folder" as well as in the target.
     */
    private suspend fun removeFromOtherFolders(
        account: NextcloudAccount,
        bookmark: Bookmark,
        keepFolderId: Int
    ): Int {
        val sources = (bookmark.folders.ifEmpty { listOf(-1) }).distinct().filter { it != keepFolderId }
        var failed = 0
        sources.forEach { sourceId ->
            manageBookmarksUseCase.removeBookmarkFromFolder(account, bookmark.id, sourceId)
                .onFailure { e ->
                    failed++
                    logger.w(e) { "Could not remove bookmark ${bookmark.id} from folder $sourceId" }
                }
        }
        return failed
    }

    // Trash operations ---------------------------------------------------

    /**
     * Coalesces the post-trash refresh.
     *
     * Cancels any previously-scheduled refresh, waits [TRASH_REFRESH_DEBOUNCE_MS],
     * then reloads the affected lists. If the user taps Restore / Delete-Permanently
     * several times in rapid succession, only the last call's refresh actually runs,
     * collapsing what used to be 2–3 network calls per tap into a single burst.
     *
     * @param refreshFolders true when the action mutates the folder tree (restore or
     *        permanent-delete of a folder). Root bookmark ops can skip it.
     */
    private fun scheduleTrashRefresh(refreshFolders: Boolean = false) {
        trashRefreshJob?.cancel()
        trashRefreshJob = viewModelScope.launch {
            delay(TRASH_REFRESH_DEBOUNCE_MS)
            // loadBookmarks() re-syncs the account (counts follow via the Room observer).
            loadBookmarks()
            loadDeletedFolders()
            if (refreshFolders) loadFolders()
        }
    }

    /** Restore a bookmark from trash back to the folder it was in. */
    fun restoreBookmark(bookmark: Bookmark) {
        val account = currentAccount ?: return
        // Nextcloud's /folder/{folderId}/bookmarks/{bookmarkId}/undelete needs the parent
        // folder id the bookmark belonged to. Bookmarks payloads expose `folders` with
        // that info. T1.2: validate that parent against the live (non-trashed) folder tree
        // so a bookmark whose original parent was also trashed restores to root (-1) instead
        // of to a folder that no longer exists. Falls back to the raw first parent when the
        // folder tree isn't loaded yet (preserves prior behavior in that case).
        val liveFolderIds = flattenFolderIds(_uiState.value.folders)
        val folderId = if (liveFolderIds.isEmpty()) {
            bookmark.folders.firstOrNull() ?: -1
        } else {
            bookmark.folders.firstOrNull { it in liveFolderIds } ?: -1
        }
        viewModelScope.launch {
            manageBookmarksUseCase.restoreBookmark(account, folderId, bookmark.id).fold(
                onSuccess = {
                    scheduleTrashRefresh()
                    showSnackbar("Bookmark restored")
                },
                onFailure = { e -> showSnackbar("Failed to restore bookmark: ${e.message}") }
            )
        }
    }

    /** Collect every folder id in the (possibly nested) live folder tree. */
    private fun flattenFolderIds(folders: List<Folder>): Set<Int> {
        val ids = mutableSetOf<Int>()
        fun visit(list: List<Folder>) {
            for (folder in list) {
                ids.add(folder.id)
                folder.children?.let { visit(it) }
            }
        }
        visit(folders)
        return ids
    }

    /** Restore a folder from trash back to its original parent. */
    fun restoreTrashedFolder(folder: Folder) {
        val account = currentAccount ?: return
        viewModelScope.launch {
            manageFoldersUseCase.restoreFolder(account, folder.id).fold(
                onSuccess = {
                    scheduleTrashRefresh(refreshFolders = true)
                    showSnackbar("Folder restored")
                },
                onFailure = { e -> showSnackbar("Failed to restore folder: ${e.message}") }
            )
        }
    }

    /**
     * Permanently delete a bookmark already in trash — cannot be undone.
     *
     * Nextcloud's `DELETE /folder/{folderId}/bookmarks/{bookmarkId}?hardDelete=true`
     * requires a parent-folder context. For bookmarks that belonged to multiple
     * folders before soft-delete, picking the first one (`folders.firstOrNull()`)
     * was non-deterministic: depending on which folder we guessed the server could
     * return 404. Iterate every known parent plus root (-1) as a fallback and
     * succeed as soon as any one call does.
     */
    fun permanentlyDeleteBookmark(bookmark: Bookmark) {
        val account = currentAccount ?: return
        val folderIds = (bookmark.folders + listOf(-1)).distinct()
        viewModelScope.launch {
            val lastError = tryHardDeleteBookmark(account, bookmark.id, folderIds)
            if (lastError == null) {
                scheduleTrashRefresh()
                showSnackbar("Bookmark permanently deleted")
            } else {
                showSnackbar("Failed to delete bookmark: ${lastError.message}")
            }
        }
    }

    /**
     * Attempts [manageBookmarksUseCase.permanentlyDeleteBookmark] against each
     * candidate `folderId` in order. Returns `null` on the first success, or the
     * last failure's exception if every attempt fails.
     *
     * Only one parent needs to accept the delete for the bookmark to be purged.
     */
    private suspend fun tryHardDeleteBookmark(
        account: NextcloudAccount,
        bookmarkId: Int,
        folderIds: List<Int>
    ): Throwable? {
        var lastError: Throwable? = null
        for (folderId in folderIds) {
            manageBookmarksUseCase.permanentlyDeleteBookmark(account, folderId, bookmarkId)
                .onSuccess { return null }
                .onFailure { lastError = it }
        }
        // KNOWN GAP: purging a bookmark that is ALREADY in the trash does not work today.
        //
        // `GET /bookmark/deleted` does not return the `folders` of a deleted bookmark, so for
        // anything in the trash the loop above only gets to try the root (-1), and the server
        // rejects it because the bookmark is no longer in the root. Verified on a device:
        // `DELETE /folder/-1/bookmarks/8?hardDelete=true` gives 400 Bad request. That is why
        // "Empty trash" purges the folders and leaves ALL the bookmarks.
        //
        // `DELETE /bookmark/{id}` was tried as a last resort (KtorBookmarksApi.kt:159, currently
        // without callers): it answers **200 OK but does NOT purge**; after refreshing against the
        // server the bookmark is still in the trash. It was reverted on purpose: a lying 200 would
        // turn this visible failure into a silent no-op and "Empty trash" would claim to have
        // emptied it without doing so. What is missing is finding out which endpoint the API
        // really expects (the docs don't cover the trash).
        return lastError ?: IllegalStateException("No folder candidates to delete from")
    }

    /** Permanently delete a folder already in trash — cannot be undone. */
    fun permanentlyDeleteFolder(folder: Folder) {
        val account = currentAccount ?: return
        viewModelScope.launch {
            manageFoldersUseCase.permanentlyDeleteFolder(account, folder.id).fold(
                onSuccess = {
                    scheduleTrashRefresh(refreshFolders = true)
                    showSnackbar("Folder permanently deleted")
                },
                onFailure = { e -> showSnackbar("Failed to delete folder: ${e.message}") }
            )
        }
    }

    /**
     * Empty the trash: permanently deletes every bookmark and folder in it. Irreversible.
     *
     * A single call to the server (`DELETE /folder/deleted`), which is exactly what the Nextcloud
     * Bookmarks web client does in its `EMPTY_TRASHBIN` action.
     *
     * Why it does NOT iterate on the client:
     *  1. It used to walk `_uiState.value.bookmarks` and `currentFolderChildren`, two overloaded
     *     fields that, depending on what had been loaded last, could contain LIVE items: "empty
     *     trash" could end up **destroying folders that were never deleted**. By delegating to the
     *     server, the client no longer chooses the target and that whole class of failure is gone.
     *  2. It fixes the old truncation: the COMPLETE trash is emptied, not just what the UI had
     *     loaded.
     *  3. Purging a trashed bookmark item by item **does not work**: `GET /bookmark/deleted`
     *     does not return its `folders`, so `DELETE /folder/{id}/bookmarks/{id}?hardDelete=true`
     *     has no valid parent to point at and the server answers 400 (verified on a device; see
     *     the KNOWN GAP in [tryHardDeleteBookmark]).
     *
     * It does not go through [scheduleTrashRefresh]: the call has already finished, so the refresh
     * is immediate instead of waiting for the debounce.
     */
    fun emptyTrash() {
        val account = currentAccount ?: return
        // Cancel any pending debounced refresh — the explicit refresh below supersedes it.
        trashRefreshJob?.cancel()
        viewModelScope.launch {
            val error = manageBookmarksUseCase.emptyTrash(account)
                .onFailure { logger.w(it) { "emptyTrash failed" } }
                .exceptionOrNull()
            // Refresh in both cases: if the server failed halfway, the UI must reflect what really
            // remained in the trash, not what was there before trying.
            loadBookmarks()
            loadDeletedFolders()
            loadFolders()

            if (error != null) {
                // Let the reload finish first: offline it fails too, and its "Couldn't sync —
                // showing saved bookmarks" arrived AFTER and covered this message.
                loadBookmarksJob?.join()
                showSnackbar("Failed to empty trash: ${error.message}")
                return@launch
            }

            // Do NOT trust the 200: verify that the trash is REALLY empty.
            //
            // Verified against a real server: `DELETE /folder/deleted` answers 200 OK and
            // **purges nothing**; the items are still there when read again. The same happens with
            // `DELETE /bookmark/{id}` and with the "Empty trash" button of the Nextcloud web UI
            // itself, so it is a server limitation, not a client one (the web notice says the real
            // deletion happens "after two months", via cron).
            //
            // Without this check the app would say "Trash emptied" and the user would see
            // everything intact on refresh, which is exactly the confusion the web causes.
            val leftovers = getBookmarksUseCase.getDeletedBookmarks(account).getOrNull()?.size ?: 0
            if (leftovers > 0) {
                showSnackbar("The server kept $leftovers item(s) in the trash")
            } else {
                showSnackbar("Trash emptied")
            }
        }
    }

    // endregion

    // region Bookmark detail

    fun selectBookmark(bookmark: Bookmark?) {
        _uiState.update { it.copy(selectedBookmark = bookmark) }
    }

    // endregion

    // region Filters & sorting

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        // Room-SOT: search is now a LOCAL filter over the cached set — instant, no network,
        // no debounce (the per-keystroke request storm this used to cause is gone).
        if (_uiState.value.activeFilter in ROOM_SOT_FILTERS) {
            applyBookmarksFilter()
        } else {
            // The filters that come from the network (Trash, Duplicated, Broken links, Shared with
            // you, Archived, Untagged) **do** show the search box, and until now typing in it did
            // absolutely nothing: `applyBookmarksFilter` discards itself for them. A visible
            // control that doesn't respond is worse than not having one. It filters what has
            // already been downloaded.
            _uiState.update { it.copy(bookmarks = applyLocalSearch(networkBookmarks)) }
        }
    }

    /**
     * The list the server returned for a network filter, without the search term applied.
     *
     * It has to be kept apart because `uiState.bookmarks` IS the already filtered list: without
     * the original, deleting a letter in the search box could not bring back the ones it removed.
     */
    private var networkBookmarks: List<Bookmark> = emptyList()

    /** The same criterion as the local search in [applyBookmarksFilter]: title or URL. */
    private fun applyLocalSearch(items: List<Bookmark>): List<Bookmark> {
        val query = _uiState.value.searchQuery
        if (query.isBlank()) return items
        return items.filter {
            it.title.contains(query, ignoreCase = true) || it.url.contains(query, ignoreCase = true)
        }
    }

    fun toggleTag(tag: String) {
        _uiState.update { state ->
            val newTags = if (state.selectedTags.contains(tag)) {
                state.selectedTags - tag
            } else {
                state.selectedTags + tag
            }
            state.copy(selectedTags = newTags)
        }
        // Local recompute over the Room cache — instant.
        applyBookmarksFilter()
    }

    /**
     * Enters ONE tag from the sidebar: it **replaces** the selection, it does not accumulate it.
     *
     * The sidebar row used to call [toggleTag] and navigate, and since `toggleTag` is a toggle
     * over a `Set` that nobody clears, entering four tags in a row left all four on and
     * filtering at once. The **chips** inside the list really are multi-select and still use
     * [toggleTag].
     *
     * It clears the folder context for the same reason as [selectFilter]: entering through a tag
     * means you are not inside any folder.
     */
    fun selectTag(tag: String) {
        _uiState.update {
            it.copy(
                selectedTags = setOf(tag),
                selectedFolder = null,
                folderStack = emptyList(),
                // Multi-selection belongs to the view being left behind. Without clearing it,
                // the bar kept counting bookmarks that are no longer visible, and a bulk move or
                // delete would act on them (seen on tablet, where sidebar and list coexist).
                selectedBookmarks = emptySet(),
                isBulkMode = false,
                // Back to ALL, like [navigateToFolder]. Without this, tapping a tag while in
                // "Trash" or "Archived" left the filter on and the tag was applied ON TOP of it:
                // the deleted items of that tag showed up, and on iOS you couldn't even see what
                // was happening because the chips are only drawn with the filter on ALL. An
                // invisible filter is worse than an annoying one.
                activeFilter = BookmarkFilter.ALL,
                folderEntryFilter = null,
                searchQuery = ""
            )
        }
        applyBookmarksFilter()
    }

    fun selectFilter(filter: BookmarkFilter) {
        _uiState.update {
            it.copy(
                activeFilter = filter,
                selectedFolder = if (filter != BookmarkFilter.ALL) null else it.selectedFolder,
                folderStack = if (filter != BookmarkFilter.ALL) emptyList() else it.folderStack,
                folderEntryFilter = null,
                selectedTags = emptySet(),
                searchQuery = "",
                // Multi-selection belongs to the view being left behind. Without clearing it,
                // the bar kept counting bookmarks that are no longer visible, and a bulk move or
                // delete would act on them (seen on tablet, where sidebar and list coexist).
                selectedBookmarks = emptySet(),
                isBulkMode = false,
                // Clear lists to avoid showing the previous filter's items mid-transition.
                bookmarks = emptyList(),
                currentFolderChildren = emptyList()
            )
        }
        // Room-SOT filters repopulate instantly from the cache; then loadBookmarks() refreshes
        // in the background. Direct-network filters wait on loadBookmarks() (applyBookmarksFilter
        // is a no-op for them).
        applyBookmarksFilter()
        loadBookmarks()
        // For filters other than ALL the sidebar/quick-access entries don't show folders,
        // except SHARED_WITH_YOU (folders shared with me) and TRASH (deleted folders) which
        // show folders as part of the primary content.
        when (filter) {
            BookmarkFilter.SHARED_WITH_YOU -> loadSharedFolders()
            BookmarkFilter.TRASH -> loadDeletedFolders()
            else -> Unit
        }
    }

    fun changeSortBy(sortBy: BookmarkSortBy) {
        _uiState.update { it.copy(sortBy = sortBy) }
        // Sort is applied locally over the Room cache — instant, no re-fetch.
        applyBookmarksFilter()
    }

    fun changeViewMode(viewMode: BookmarkViewMode) {
        _uiState.update { it.copy(viewMode = viewMode) }
    }

    // endregion

    // region Bookmark actions

    fun clickBookmark(bookmark: Bookmark) {
        val account = currentAccount ?: return

        viewModelScope.launch {
            // N9: only reflect the click locally if the server actually recorded it,
            // otherwise the local clickcount drifts from the server on network failure.
            val result = manageBookmarksUseCase.clickBookmark(
                account = account,
                url = bookmark.url
            )
            if (result.isSuccess) {
                _uiState.update { state ->
                    state.copy(
                        bookmarks = state.bookmarks.map {
                            if (it.id == bookmark.id) {
                                it.copy(clickcount = it.clickcount + 1)
                            } else it
                        }
                    )
                }
            }
        }
    }

    // endregion

    // region Bulk operations

    fun toggleBulkMode() {
        _uiState.update {
            it.copy(
                isBulkMode = !it.isBulkMode,
                selectedBookmarks = emptySet()
            )
        }
    }

    fun toggleBookmarkSelection(bookmarkId: Int) {
        _uiState.update { state ->
            val newSelection = if (state.selectedBookmarks.contains(bookmarkId)) {
                state.selectedBookmarks - bookmarkId
            } else {
                state.selectedBookmarks + bookmarkId
            }
            state.copy(
                selectedBookmarks = newSelection,
                isBulkMode = newSelection.isNotEmpty()
            )
        }
    }

    fun selectAllBookmarks() {
        _uiState.update { state ->
            state.copy(selectedBookmarks = state.bookmarks.map { it.id }.toSet())
        }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selectedBookmarks = emptySet(), isBulkMode = false) }
    }

    fun deleteSelectedBookmarks() {
        val account = currentAccount ?: return
        val selected = _uiState.value.selectedBookmarks.toList()
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            // See the note in `deleteSelectedFolders`.
            var successCount = 0
            var lastError: String? = null
            selected.forEach { bookmarkId ->
                manageBookmarksUseCase.deleteBookmark(account, bookmarkId).fold(
                    onSuccess = { successCount++ },
                    onFailure = { e ->
                        lastError = e.message
                        logger.w(e) { "Could not delete bookmark $bookmarkId" }
                    }
                )
            }
            clearSelection()
            loadBookmarks()
            val failed = selected.size - successCount
            showSnackbar(
                if (failed == 0) countOf(successCount, "bookmark") + " deleted"
                else "$successCount deleted, $failed failed" + (lastError?.let { ": $it" } ?: "")
            )
        }
    }

    /** Bulk version of [moveBookmarkToFolder]. Same rules: add first, remove afterwards. */
    fun moveSelectedToFolder(targetFolderId: Int) {
        val account = currentAccount ?: return
        val selected = _uiState.value.selectedBookmarks.toList()
        // The full bookmark is needed, not just the id: its `folders` are the source it has to be
        // taken out of. Those not in the state are skipped instead of being half moved.
        val byId = _uiState.value.bookmarks.associateBy { it.id }
        viewModelScope.launch {
            var moved = 0
            var failed = 0
            var leftBehind = 0
            selected.forEach { bookmarkId ->
                val bookmark = byId[bookmarkId]
                if (bookmark == null) {
                    failed++
                    return@forEach
                }
                manageBookmarksUseCase.addBookmarkToFolder(account, bookmarkId, targetFolderId).fold(
                    onSuccess = {
                        moved++
                        leftBehind += removeFromOtherFolders(account, bookmark, targetFolderId)
                    },
                    // This used to be `onFailure = { }` and the message always said
                    // "N bookmarks moved" counting only the successes, so a total failure was
                    // announced as "0 bookmarks moved" and passed as normal.
                    onFailure = { e ->
                        failed++
                        logger.w(e) { "Could not move bookmark $bookmarkId" }
                    }
                )
            }
            clearSelection()
            loadBookmarks()
            showSnackbar(
                when {
                    failed > 0 -> "$moved moved, $failed failed"
                    leftBehind > 0 -> "$moved moved, but $leftBehind folder link(s) couldn't be removed"
                    else -> "$moved bookmark(s) moved"
                }
            )
        }
    }

    fun addTagsToSelected(tags: List<String>) {
        val account = currentAccount ?: return
        val selected = _uiState.value.selectedBookmarks.toList()
        viewModelScope.launch {
            // See the note in `deleteSelectedFolders`.
            var successCount = 0
            var lastError: String? = null
            selected.forEach { bookmarkId ->
                manageTagsUseCase.addTagsToBookmark(account, bookmarkId, tags).fold(
                    onSuccess = { successCount++ },
                    onFailure = { e ->
                        lastError = e.message
                        logger.w(e) { "Could not add the tags to bookmark $bookmarkId" }
                    }
                )
            }
            clearSelection()
            loadBookmarks()
            loadTags()
            val failed = selected.size - successCount
            showSnackbar(
                if (failed == 0) "Tags added to " + countOf(successCount, "bookmark")
                else "Tagged $successCount, $failed failed" + (lastError?.let { ": $it" } ?: "")
            )
        }
    }

    // endregion

    // region Snackbar

    private fun showSnackbar(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    // endregion

    companion object {
        /**
         * How many are shown in the filters the server computes (Archived, Duplicated, Broken
         * links). They can't be paginated like the main list, so there is a cap, but when it is
         * reached, the user is told.
         */
        private const val SERVER_FILTER_LIMIT = 100

        /** The Bookmarks root folder ("No folder"). Temporary ids are other negative numbers. */
        private const val ROOT_FOLDER_ID = -1

        /**
         * How long [scheduleTrashRefresh] waits before reloading after a trash
         * action. Short enough that the UI feels responsive (user sees the item
         * disappear from the list almost immediately because the underlying API
         * call already succeeded), long enough that rapid-tapping Restore /
         * Delete-Permanently on multiple items collapses into a single refresh.
         */
        private const val TRASH_REFRESH_DEBOUNCE_MS = 300L

        /**
         * Filters whose list is derived from Room (the SOT). The network is only a background
         * refresh for these. Every other filter (SHARED_WITH_YOU, DUPLICATED, BROKEN_LINKS, TRASH)
         * is server-computed and fetched directly into the UI state.
         */
        private val ROOM_SOT_FILTERS = setOf(
            BookmarkFilter.ALL,
            BookmarkFilter.ROOT,
            BookmarkFilter.RECENT,
            BookmarkFilter.FREQUENTLY_CLICKED
        )
    }
}
