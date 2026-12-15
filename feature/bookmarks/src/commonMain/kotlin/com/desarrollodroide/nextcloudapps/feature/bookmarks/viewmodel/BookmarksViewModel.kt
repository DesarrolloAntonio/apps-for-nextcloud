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
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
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
    /** The download of the whole account, for the views that come from Room. One at a time. */
    private var fullSyncJob: Job? = null
    /** The request of a view that only the server can compute. It belongs to that view and goes away with it. */
    private var serverViewJob: Job? = null
    /** The request of the folder cards of the current view. */
    private var folderCardsJob: Job? = null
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

    /** What the server answered for the current view, when only the server can compute it, before searching in it. */
    private var serverBookmarks: List<Bookmark> = emptyList()

    /** Ids of the folders shared with me with write access. */
    private var writableRoots: Set<Int> = emptySet()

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
                // 2. Seed the tags from the cache immediately (they still load via network below).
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

    /** Seeds the tags from the Room cache, so the sidebar is drawn at once. The rest comes from the observers. */
    private suspend fun loadCachedData(account: NextcloudAccount) {
        val cachedTags = runCatching { manageTagsUseCase.observeTags(account).firstOrNull() }.getOrNull().orEmpty()
        if (cachedTags.isNotEmpty()) _uiState.update { it.copy(tags = cachedTags) }
    }

    /**
     * The folder tree follows Room permanently, so what is changed offline shows up too. [loadFolders] only asks the
     * server for it: what arrives is stored, and drawn from here.
     */
    private fun observeFoldersFromRoom(account: NextcloudAccount) {
        observeFoldersJob?.cancel()
        observeFoldersJob = viewModelScope.launch {
            manageFoldersUseCase.observeFolders(account).collect { folders ->
                _uiState.update { it.copy(folders = folders).withWritableFolders() }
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
     * The views of [ROOM_SOT_FILTERS] start from [allBookmarks]; the others, from what the server answered
     * ([serverBookmarks]), so a Room emission never puts live bookmarks in, say, the trash.
     *
     * Folder scoping / tags / search / sort are all applied LOCALLY here.
     */
    private fun applyBookmarksFilter() {
        val state = _uiState.value
        val query = state.searchQuery
        if (state.activeFilter !in ROOM_SOT_FILTERS) {
            val found = serverBookmarks.filter { it.matches(query) }
            val list = if (state.activeFilter.supportsSorting) sortedForCache(found, state.sortBy) else found
            _uiState.update { it.copy(bookmarks = list) }
            return
        }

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

        list = list.filter { it.matches(query) }

        // Sort. RECENT/FREQUENTLY_CLICKED are fixed-order views; the rest honour the sort picker.
        val sorted = when (state.activeFilter) {
            BookmarkFilter.RECENT -> list.sortedByDescending { it.added }
            BookmarkFilter.FREQUENTLY_CLICKED -> list.sortedByDescending { it.clickcount }
            else -> sortedForCache(list, state.sortBy)
        }
        _uiState.update { it.copy(bookmarks = sorted) }
    }

    private fun Bookmark.matches(query: String) =
        title.contains(query, ignoreCase = true) || url.contains(query, ignoreCase = true)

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
            syncWholeAccount(account)
        } else {
            loadServerView(account)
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
    private fun syncWholeAccount(account: NextcloudAccount) {
        val hadCache = allBookmarks.isNotEmpty()
        // The full-screen loader, only when there is nothing to show yet.
        _uiState.update { it.copy(isLoading = !hadCache, error = null) }
        // It downloads the same whichever view asks for it, and this is called from many places: cancelling the one
        // that is running to start an identical one would mean that on a slow network none of them ever finishes.
        if (fullSyncJob?.isActive == true) return

        fullSyncJob = viewModelScope.launch {
            try {
                runFullSync(account, hadCache)
            } finally {
                // Also when it is cancelled, or the spinner would stay forever. Another view has its own loader.
                showInRoomView { it.copy(isLoading = false) }
            }
        }
    }

    /** Applies a change of state that only makes sense while the list on screen comes from Room. */
    private fun showInRoomView(change: (BookmarksUiState) -> BookmarksUiState) =
        _uiState.update { if (it.activeFilter in ROOM_SOT_FILTERS) change(it) else it }

    private suspend fun runFullSync(account: NextcloudAccount, hadCache: Boolean) {
        val idsBefore = allBookmarks.map { it.id }.toSet()
        // Change-detection gate (applies to ALL Room-SOT views now that they all derive from the
        // full Room set). If the fingerprint is unchanged and we have a populated cache, skip the
        // network entirely — the sidebar counts already reflect Room via the observer.
        val rootHash = manageFoldersUseCase.getFolderHash(account, folderId = -1).getOrNull()
        if (hadCache && rootHash != null && rootHash == lastRootHash) {
            logger.d { "Root hash unchanged ($rootHash) — skipping bookmark download" }
            return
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
            // The Room observer keeps on screen what is cached. The hash is not saved: Room is not fully synced.
            if (allBookmarks.isEmpty()) {
                showInRoomView { it.copy(error = errorMessage) }
            } else {
                logger.d { "Network failed, keeping ${allBookmarks.size} cached bookmarks" }
                showSnackbar("Couldn't sync — showing saved bookmarks")
            }
            return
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
            return
        }

        // Successful FULL sync: a SYNCED row that is not in it was removed on the server and must be dropped here, or it
        // would linger as a "ghost". Rows pending to be uploaded are never pruned, and the ones created while the pages
        // were downloading are not in them.
        val createdMeanwhile = allBookmarks.map { it.id } - idsBefore
        getBookmarksUseCase.pruneBookmarksNotIn(account, pagedBookmarks.map { it.id } + createdMeanwhile)
        // Recompute counts from the fetched set (authoritative for accounts >100) and remember the
        // fingerprint so unchanged re-syncs can skip the download.
        applyBookmarkCounts(pagedBookmarks)
        lastRootHash = rootHash
        // Persist the fingerprint so a later ViewModel (reopen) can skip the download when the
        // account is unchanged. Only when the hash was actually fetched (null = hash call failed,
        // sync still succeeded → keep whatever baseline was on disk).
        rootHash?.let { manageFoldersUseCase.setPersistedRootHash(account, it) }
    }

    /** The views that only the server can compute: what it answers goes straight to the list. */
    private fun loadServerView(account: NextcloudAccount) {
        val filter = _uiState.value.activeFilter
        // One more than fits is asked for: these views cannot be paginated, and if it comes there are more.
        val limit = SERVER_FILTER_LIMIT + 1
        serverViewJob?.cancel()
        _uiState.update { it.copy(isLoading = true, error = null) }
        serverViewJob = viewModelScope.launch {
            val result = when (filter) {
                BookmarkFilter.ARCHIVED -> getBookmarksUseCase.getArchivedBookmarks(account = account, limit = limit)
                BookmarkFilter.DUPLICATED -> getBookmarksUseCase.getDuplicatedBookmarks(account = account, limit = limit)
                BookmarkFilter.BROKEN_LINKS ->
                    getBookmarksUseCase.getUnavailableBookmarks(account = account, limit = limit)
                BookmarkFilter.UNTAGGED -> getBookmarksUseCase.getUntaggedBookmarks(account = account, limit = limit)
                BookmarkFilter.TRASH -> getBookmarksUseCase.getDeletedBookmarks(account)
                // SHARED_WITH_YOU: only the folder cards; you enter one to see what it holds.
                else -> Result.success(emptyList())
            }
            // The cards are part of the view: without waiting for them, it would say "Nothing shared yet" meanwhile.
            folderCardsJob?.join()
            // The repository returns the cancellation as one more failure: the view is no longer on screen.
            ensureActive()

            result.onSuccess { bookmarks ->
                val truncated = bookmarks.size > SERVER_FILTER_LIMIT
                serverBookmarks = if (truncated) bookmarks.take(SERVER_FILTER_LIMIT) else bookmarks
                applyBookmarksFilter()
                _uiState.update { it.copy(isLoading = false) }
                if (truncated) showSnackbar("Showing the first $SERVER_FILTER_LIMIT — there are more")
            }.onFailure { error ->
                if (serverBookmarks.isEmpty()) {
                    _uiState.update { it.copy(error = error.message, isLoading = false) }
                } else {
                    logger.d { "Network failed, keeping current bookmarks" }
                    _uiState.update { it.copy(isLoading = false) }
                    showSnackbar("Couldn't sync — showing saved bookmarks")
                }
            }
        }
    }

    fun refreshBookmarks() {
        val account = currentAccount ?: return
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
                awaitList()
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

    /** Waits for the load of the list on screen. */
    private suspend fun awaitList() {
        (if (_uiState.value.activeFilter in ROOM_SOT_FILTERS) fullSyncJob else serverViewJob)?.join()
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

    /** Asks the server for the folder tree. It is stored in Room and drawn by [observeFoldersFromRoom]. */
    fun loadFolders() {
        val account = currentAccount ?: return
        viewModelScope.launch {
            manageFoldersUseCase.getFolderHierarchy(account, root = ROOT_FOLDER_ID)
                .onFailure { logger.d { "Network failed for folders, using cached data" } }
        }
    }

    /**
     * Puts another view on screen. Everything that belonged to the previous one goes away: what it had on the list,
     * the requests still on their way (they would write into this one), the search and the selection, which would
     * act on bookmarks that are no longer visible.
     */
    private fun openView(change: (BookmarksUiState) -> BookmarksUiState) {
        serverViewJob?.cancel()
        serverBookmarks = emptyList()
        _uiState.update { state ->
            val next = change(
                state.copy(
                    bookmarks = emptyList(),
                    selectedTags = emptySet(),
                    searchQuery = "",
                    selectedBookmarks = emptySet(),
                    isBulkMode = false,
                    isLoading = false,
                    error = null
                )
            )
            // Instant, and the only thing there is offline.
            next.copy(currentFolderChildren = next.selectedFolder?.let { state.findFolder(it.id) }?.children.orEmpty())
        }
        applyBookmarksFilter()
        loadFolderCards()
        loadBookmarks()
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

    fun navigateToFolder(folder: Folder) = openView { state ->
        state.copy(
            selectedFolder = folder,
            folderStack = state.selectedFolder?.let { state.folderStack + it }.orEmpty(),
            activeFilter = BookmarkFilter.ALL,
            // Where the first folder was entered from, to go back there (e.g. "Shared with you").
            folderEntryFilter = state.folderEntryFilter ?: state.activeFilter
        )
    }

    /** @return `false` when there is nowhere to go up to and the screen has to leave the list. */
    fun navigateUp(): Boolean {
        val state = _uiState.value
        val parent = state.folderStack.lastOrNull()
        val entryFilter = state.folderEntryFilter ?: BookmarkFilter.ALL
        when {
            state.selectedFolder == null -> return false
            parent != null -> openView { it.copy(selectedFolder = parent, folderStack = it.folderStack.dropLast(1)) }
            entryFilter != BookmarkFilter.ALL -> selectFilter(entryFilter)
            else -> return false
        }
        return true
    }

    fun navigateToRoot() = selectFilter(BookmarkFilter.ALL)

    /** The folders that the current view shows as cards: the ones inside a folder, the shared ones or the deleted ones. */
    private fun loadFolderCards() {
        folderCardsJob?.cancel()
        val account = currentAccount ?: return
        val folder = _uiState.value.selectedFolder
        val filter = _uiState.value.activeFilter
        folderCardsJob = viewModelScope.launch {
            val result = when {
                folder != null -> manageFoldersUseCase.getFolderHierarchy(account, root = folder.id, layers = 1)
                filter == BookmarkFilter.SHARED_WITH_YOU -> getBookmarksUseCase.getSharedWithMeFolders(account)
                filter == BookmarkFilter.TRASH -> getBookmarksUseCase.getDeletedFolders(account)
                else -> return@launch
            }
            ensureActive()
            result.onSuccess { folders ->
                // The server returns a deleted folder twice when its parent is deleted too, and a repeated key
                // crashes the list.
                _uiState.update { it.copy(currentFolderChildren = folders.distinctBy { folder -> folder.id }) }
            }.onFailure { logger.w(it) { "Failed to load the folder cards" } }
        }
    }

    /**
     * Runs a change on the folders and asks for them again. Its dialog is closed before calling this: waiting for the
     * answer with it open allows pressing twice.
     */
    private fun changeFolders(
        done: String,
        failure: String,
        onDone: () -> Unit = {},
        change: suspend (NextcloudAccount) -> Result<*>
    ) {
        val account = currentAccount ?: return
        viewModelScope.launch {
            change(account)
                .onSuccess {
                    onDone()
                    reloadFolders()
                    showSnackbar(done)
                }
                .onFailure { showSnackbar("$failure: ${it.message}") }
        }
    }

    private fun reloadFolders() {
        loadFolders()
        loadFolderCards()
    }

    /** Creates it in the open folder, or in the root if there is none or it is read-only. */
    fun createFolder(title: String) {
        dismissCreateFolderDialog()
        val open = _uiState.value.selectedFolder
        val parent = open?.takeIf { _uiState.value.canManageFolder(it) }
        changeFolders(
            done = if (open != null && parent == null) "\"${open.title}\" is read-only: folder created in the root"
            else "Folder created",
            failure = "Failed to create folder"
        ) { manageFoldersUseCase.createFolder(it, title, parent?.id ?: ROOT_FOLDER_ID) }
    }

    fun renameFolder(folder: Folder, newTitle: String) {
        dismissEditFolder()
        changeFolders(done = "Folder renamed", failure = "Failed to rename folder") {
            manageFoldersUseCase.updateFolder(it, folder.id, title = newTitle)
        }
    }

    fun deleteFolder(folder: Folder) {
        dismissDeleteFolder()
        val inside = isInsideAny(setOf(folder.id))
        changeFolders(
            done = "Folder deleted",
            failure = "Failed to delete folder",
            onDone = { if (inside) navigateToRoot() }
        ) { manageFoldersUseCase.deleteFolder(it, folder.id) }
    }

    fun moveFolder(folder: Folder, targetFolderId: Int) {
        dismissMoveFolderPicker()
        changeFolders(done = "Folder moved", failure = "Failed to move folder") {
            manageFoldersUseCase.moveFolder(it, folder.id, targetFolderId)
        }
    }

    /** Is the open folder one of [folderIds], or inside one of them? */
    private fun isInsideAny(folderIds: Set<Int>): Boolean {
        val state = _uiState.value
        return generateSequence(state.selectedFolder) { state.findFolder(it.parentFolder) }
            .take(MAX_FOLDER_DEPTH)
            .any { it.id in folderIds }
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
            if (state.findFolder(folderId)?.let { state.canManageFolder(it) } == false) {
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
     * Can this folder be **managed** (rename, move, delete, share)? The own ones, and the ones shared with write
     * access, as on the web.
     */
    private fun BookmarksUiState.canManageFolder(folder: Folder): Boolean =
        folder.userId == null || folder.userId == currentUserId || folder.id in writableSharedFolders

    /** The permission is granted on the root of what is shared, and the folders inside inherit it. */
    private fun BookmarksUiState.withWritableFolders(): BookmarksUiState {
        val writable = writableRoots.toMutableSet()
        fun visit(list: List<Folder>, inherited: Boolean) {
            for (folder in list) {
                val canWrite = inherited || folder.id in writableRoots
                if (canWrite) writable += folder.id
                visit(folder.children.orEmpty(), canWrite)
            }
        }
        visit(folders, inherited = false)
        return copy(writableSharedFolders = writable)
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
     * in which I am the participant, with its `canWrite`.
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
            writableRoots = sharedIds.map { id ->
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
            _uiState.update { it.withWritableFolders() }
        }
    }


    fun clearFolderSelection() {
        _uiState.update { it.copy(selectedFolders = emptySet(), isFolderSelectionMode = false) }
    }

    /**
     * Runs [action] on each of [ids] and says how it went. It counts what FAILED, not only what went well: the server
     * can reject part of a batch, for example what belongs to another user in a shared folder.
     */
    private suspend fun runBatch(
        ids: Collection<Int>,
        noun: String,
        done: String,
        action: suspend (Int) -> Result<*>
    ): String {
        var lastError: String? = null
        val failed = ids.count { id ->
            val error = action(id).exceptionOrNull()
            if (error != null) {
                lastError = error.message
                logger.w(error) { "$noun $id could not be $done" }
            }
            error != null
        }
        return if (failed == 0) "${countOf(ids.size, noun)} $done"
        else "${ids.size - failed} $done, $failed failed" + (lastError?.let { ": $it" } ?: "")
    }

    fun deleteSelectedFolders() = changeSelectedFolders(done = "deleted", deletes = true) { account, folderId ->
        manageFoldersUseCase.deleteFolder(account, folderId)
    }

    fun moveSelectedFolders(targetFolderId: Int) = changeSelectedFolders(done = "moved") { account, folderId ->
        manageFoldersUseCase.moveFolder(account, folderId, targetFolderId)
    }

    private fun changeSelectedFolders(
        done: String,
        deletes: Boolean = false,
        action: suspend (NextcloudAccount, Int) -> Result<*>
    ) {
        val account = currentAccount ?: return
        val selected = _uiState.value.selectedFolders
        clearFolderSelection()
        viewModelScope.launch {
            val deleted = mutableSetOf<Int>()
            val message = runBatch(selected, "folder", done) { id ->
                // Before it goes: afterwards the open folder no longer has a path to it.
                val inside = deletes && isInsideAny(setOf(id))
                action(account, id).onSuccess { if (inside) deleted += id }
            }
            if (deleted.isNotEmpty()) navigateToRoot()
            reloadFolders()
            showSnackbar(message)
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

    /** @param folderId `-1` is the root ("No folder"); any other negative is a folder created offline. */
    fun createBookmark(
        url: String,
        title: String,
        description: String = "",
        tags: List<String> = emptyList(),
        folderId: Int = ROOT_FOLDER_ID
    ) {
        val account = currentAccount ?: return
        val folders = if (folderId == ROOT_FOLDER_ID) emptyList() else listOf(folderId)

        viewModelScope.launch {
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
                    // network round-trip. Just kick a background refresh, and bump the scroll-to-top event.
                    loadBookmarks()
                    showSnackbar("Bookmark created")
                    _uiState.update { it.copy(scrollToTopEvent = it.scrollToTopEvent + 1) }
                },
                onFailure = { exception ->
                    // Not in `error`, which covers the list.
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
            // Only what the user changed relative to what the dialog opened with, so that what the web or another
            // device has written meanwhile stays. The server leaves as they are the fields that are not sent.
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
                onFailure = { showSnackbar("Failed to update bookmark: ${it.message}") }
            )
        }
    }

    fun deleteBookmark(bookmarkId: Int) {
        val account = currentAccount ?: return
        viewModelScope.launch {
            manageBookmarksUseCase.deleteBookmark(account = account, bookmarkId = bookmarkId)
                .onSuccess {
                    _uiState.update {
                        if (it.selectedBookmark?.id == bookmarkId) it.copy(selectedBookmark = null) else it
                    }
                    loadBookmarks()
                    showSnackbar("Moved to trash")
                }
                .onFailure { showSnackbar("Failed to delete bookmark: ${it.message}") }
        }
    }

    fun moveBookmarkToFolder(bookmark: Bookmark, targetFolderId: Int) {
        val account = currentAccount ?: return
        viewModelScope.launch {
            val result = moveBookmark(account, bookmark, targetFolderId)
            loadBookmarks()
            showSnackbar(
                result.fold(
                    onSuccess = { leftBehind ->
                        if (leftBehind == 0) "Bookmark moved"
                        else "Copied, but couldn't remove it from ${countOf(leftBehind, "folder")}"
                    },
                    onFailure = { "Failed to move bookmark: ${it.message}" }
                )
            )
        }
    }

    /**
     * Moves a bookmark: it is added to the target and leaves the folders it was in (it can be in several).
     *
     * In one go, changing its `folders`: removing it from a folder would leave a copy in the server's trash. Where the
     * server does not accept that (a shared folder, for example), it is added first and removed afterwards, so that it
     * is never left without a folder.
     *
     * @return from how many folders it could not be removed.
     */
    private suspend fun moveBookmark(account: NextcloudAccount, bookmark: Bookmark, targetFolderId: Int): Result<Int> {
        if (manageBookmarksUseCase.updateBookmark(account, bookmark.id, folders = listOf(targetFolderId)).isSuccess) {
            return Result.success(0)
        }
        return manageBookmarksUseCase.addBookmarkToFolder(account, bookmark.id, targetFolderId)
            .map { removeFromOtherFolders(account, bookmark, targetFolderId) }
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
            loadFolderCards()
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
            reloadFolders()

            if (error != null) {
                // Let the reload finish first: offline it fails too, and its "Couldn't sync —
                // showing saved bookmarks" arrived AFTER and covered this message.
                awaitList()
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
        // A local filter over what there is: instant and without network.
        applyBookmarksFilter()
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
        openView {
            it.copy(
                selectedTags = setOf(tag),
                selectedFolder = null,
                folderStack = emptyList(),
                folderEntryFilter = null,
                activeFilter = BookmarkFilter.ALL
            )
        }
    }

    fun selectFilter(filter: BookmarkFilter) = openView {
        it.copy(
            activeFilter = filter,
            selectedFolder = null,
            folderStack = emptyList(),
            folderEntryFilter = null
        )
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

    fun deleteSelectedBookmarks() = changeSelectedBookmarks("deleted") { account, bookmarkId ->
        manageBookmarksUseCase.deleteBookmark(account, bookmarkId)
    }

    fun moveSelectedToFolder(targetFolderId: Int) {
        val byId = _uiState.value.bookmarks.associateBy { it.id }
        changeSelectedBookmarks("moved") { account, bookmarkId ->
            // Its folders are needed, not only its id: they are the ones it has to leave.
            byId[bookmarkId]?.let { moveBookmark(account, it, targetFolderId) }
                ?: Result.failure<Int>(NoSuchElementException("Bookmark $bookmarkId is not on the list"))
        }
    }

    fun addTagsToSelected(tags: List<String>) = changeSelectedBookmarks("tagged", onDone = ::loadTags) { account, id ->
        manageTagsUseCase.addTagsToBookmark(account, id, tags)
    }

    private fun changeSelectedBookmarks(
        done: String,
        onDone: () -> Unit = {},
        action: suspend (NextcloudAccount, Int) -> Result<*>
    ) {
        val account = currentAccount ?: return
        val selected = _uiState.value.selectedBookmarks
        clearSelection()
        viewModelScope.launch {
            val message = runBatch(selected, "bookmark", done) { action(account, it) }
            loadBookmarks()
            onDone()
            showSnackbar(message)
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

        /** A guard against a cycle in the tree, not a limit anybody reaches. */
        private const val MAX_FOLDER_DEPTH = 100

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
