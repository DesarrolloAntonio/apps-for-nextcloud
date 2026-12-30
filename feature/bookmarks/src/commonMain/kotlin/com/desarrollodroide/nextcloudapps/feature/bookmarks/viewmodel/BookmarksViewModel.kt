package com.desarrollodroide.nextcloudapps.feature.bookmarks.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.GetBookmarksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.ManageBookmarksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.ManageFoldersUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.ManageSharesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.ManageTagsUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.bookmarks.SyncPendingBookmarksUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkFilter
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkSortBy
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarkViewMode
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarksPlace
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.BookmarksUiState
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.canManage
import com.desarrollodroide.nextcloudapps.feature.bookmarks.ui.models.place
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.bookmarks.Bookmark
import com.desarrollodroide.nextcloudapps.model.bookmarks.Folder
import com.desarrollodroide.nextcloudapps.model.text.UiMessage
import com.desarrollodroide.nextcloudapps.model.text.UiText
import com.desarrollodroide.nextcloudapps.model.text.because
import com.desarrollodroide.nextcloudapps.model.text.count
import com.desarrollodroide.nextcloudapps.model.text.text
import com.desarrollodroide.nextcloudapps.model.text.uiText
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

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

    /** The download of the whole account, for the views that come from Room. One at a time. */
    private var fullSyncJob: Job? = null
    /** The request of a view that only the server can compute. It belongs to that view and goes away with it. */
    private var serverViewJob: Job? = null
    /** The request of the folder cards of the current view. */
    private var folderCardsJob: Job? = null
    private var observeBookmarksJob: Job? = null
    private var observeFoldersJob: Job? = null

    /**
     * The VISIBLE bookmarks in Room (excludes offline-deleted rows), from which [applyBookmarksFilter] derives the list
     * in the views that come from Room. Not in the UiState because no screen draws them.
     */
    private var allBookmarks: List<Bookmark> = emptyList()

    /** What the server answered for the current view, when only the server can compute it, before searching in it. */
    private var serverBookmarks: List<Bookmark> = emptyList()

    private val screen = BookmarksScreen(viewModelScope, _uiState)
    private val download = BookmarksDownload(getBookmarksUseCase, manageFoldersUseCase)
    private val sharedFolders = WritableFolders(screen, getBookmarksUseCase, manageSharesUseCase)
    private val sharing = FolderSharing(screen, manageSharesUseCase)
    private val tags = BookmarkTags(screen, manageTagsUseCase, reloadBookmarks = ::loadBookmarks)
    private val trash = BookmarkTrash(
        screen,
        getBookmarksUseCase,
        manageBookmarksUseCase,
        manageFoldersUseCase,
        reload = { withFolderTree ->
            loadBookmarks()
            loadFolderCards()
            if (withFolderTree) loadFolders()
        },
        awaitList = ::awaitList
    )

    init {
        observePushNotices()
        loadCurrentAccount()
    }

    private fun loadCurrentAccount() {
        viewModelScope.launch {
            screen.account = sessionUseCase.getCurrentSession()
            screen.account?.let { account ->
                // So the UI can tell own folders from ones shared WITH me (foreign folders get a limited
                // action set — no Share/Move/Rename/Delete).
                _uiState.update { it.copy(currentUserId = account.uid) }
                followUserId(account.id)
                // Which foreign folders I can actually edit. It goes here and not in `loadFolders` because
                // it doesn't depend on the tree: only the shared root is stored and its children inherit.
                sharedFolders.load()
                // The hash of the last full sync. Without it, every reopen would download the whole account again.
                download.restoreRootHash(account)
                // 1. Room is the source of the list, so what is changed offline shows up by itself.
                observeBookmarksFromRoom(account)
                // 1b. And also of the folder TREE.
                observeFoldersFromRoom(account)
                // 2. Seed the tags from the cache immediately (they still load via network below).
                loadCachedData(account)
                // 3. Keep the offline-sync badge live (consistent with Notes/News).
                observePendingSync(account)
                // 4. Drain mutations queued while offline, then refresh from the network into Room.
                syncPendingBookmarksUseCase.push(account)
                loadBookmarks()
                loadFolders()
                loadTags()
            } ?: run {
                _uiState.update { it.copy(error = UiMessage.NOT_SIGNED_IN.text()) }
            }
        }
    }

    /** The session may learn who the user is while this is open: only what depends on it is looked at again. */
    private fun followUserId(accountId: String) {
        viewModelScope.launch {
            sessionUseCase.sessionState.collect { account ->
                if (account?.id != accountId || account.uid == _uiState.value.currentUserId) return@collect
                screen.account = account
                _uiState.update { it.copy(currentUserId = account.uid) }
                sharedFolders.load()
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
                val openId = _uiState.value.selectedFolder?.id
                _uiState.update {
                    it.withFolders(folders).copy(writableSharedFolders = sharedFolders.writableIn(folders))
                }
                // The server has given its id to the open folder: what is in it is looked for with the new one.
                if (_uiState.value.selectedFolder?.id != openId) {
                    applyBookmarksFilter()
                    loadFolderCards()
                }
            }
        }
    }

    /**
     * Observes Room (source of truth) and re-derives the visible list on every change. The filter setters call
     * [applyBookmarksFilter] directly, so changing the filter, the sort or the search needs no network.
     */
    private fun observeBookmarksFromRoom(account: NextcloudAccount) {
        observeBookmarksJob?.cancel()
        observeBookmarksJob = viewModelScope.launch {
            getBookmarksUseCase.observeBookmarks(account).collect { cached ->
                logger.d { "Room emitted ${cached.size} bookmarks" }
                allBookmarks = cached
                applyBookmarksFilter()
                // The sidebar counts come from Room too, so they stay live with what is changed offline.
                _uiState.update { it.withCountsOf(cached) }
            }
        }
    }

    /** Puts on screen the part of the bookmarks that the current view shows. */
    private fun applyBookmarksFilter() = _uiState.update {
        it.copy(bookmarks = it.visibleBookmarks(all = allBookmarks, answered = serverBookmarks))
    }

    // region Bookmarks loading

    /**
     * Loads the list of the active filter.
     *
     * In the views that come from Room it is a background refresh that writes into Room, and the list follows from
     * there. The others cannot be derived from the local cache, so what the server answers goes straight to the list.
     */
    fun loadBookmarks() {
        val account = screen.account ?: return
        if (_uiState.value.activeFilter.comesFromRoom) {
            syncWholeAccount(account)
        } else {
            loadServerView(account)
        }
    }

    /**
     * The sync of the whole account, one for all the views that come from Room (see [BookmarksDownload]). Each one
     * derives its list LOCALLY from the whole set, so search, tags, folder and sort are NEVER sent to the server.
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
                runFullSync(account)
            } finally {
                // Also when it is cancelled, or the spinner would stay forever. Another view has its own loader.
                showInRoomView { it.copy(isLoading = false) }
            }
        }
    }

    /** Applies a change of state that only makes sense while the list on screen comes from Room. */
    private fun showInRoomView(change: (BookmarksUiState) -> BookmarksUiState) =
        _uiState.update { if (it.activeFilter.comesFromRoom) change(it) else it }

    private suspend fun runFullSync(account: NextcloudAccount) {
        when (val outcome = download.run(account, stored = { allBookmarks })) {
            BookmarksDownload.Outcome.NothingNew -> Unit
            is BookmarksDownload.Outcome.Downloaded -> _uiState.update { it.withCountsOf(outcome.bookmarks) }
            // The Room observer keeps on screen what is cached.
            is BookmarksDownload.Outcome.Failed ->
                if (allBookmarks.isEmpty()) {
                    showInRoomView { it.copy(error = outcome.error.uiText()) }
                } else {
                    screen.tell(UiMessage.SHOWING_SAVED_BOOKMARKS)
                }
        }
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

            result.onSuccess { bookmarks ->
                val truncated = bookmarks.size > SERVER_FILTER_LIMIT
                serverBookmarks = if (truncated) bookmarks.take(SERVER_FILTER_LIMIT) else bookmarks
                applyBookmarksFilter()
                _uiState.update { it.copy(isLoading = false) }
                if (truncated) screen.tell(UiMessage.SHOWING_FIRST_BOOKMARKS.text(SERVER_FILTER_LIMIT))
            }.onFailure { error ->
                if (serverBookmarks.isEmpty()) {
                    _uiState.update { it.copy(error = error.uiText(), isLoading = false) }
                } else {
                    logger.d { "Network failed, keeping current bookmarks" }
                    _uiState.update { it.copy(isLoading = false) }
                    screen.tell(UiMessage.SHOWING_SAVED_BOOKMARKS)
                }
            }
        }
    }

    fun refreshBookmarks() {
        val account = screen.account ?: return
        // Drain offline mutations first so the subsequent pull sees them on the server, then refresh.
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true) }
            val pendingBefore = _uiState.value.pendingSyncCount
            try {
                syncPendingBookmarksUseCase.push(account)
                // Single hash-gated sync (also refreshes counts); folders/tags hit their own endpoints.
                loadBookmarks()
                loadFolders()
                loadTags()
                // Keep the pull spinner up until the main list load actually finishes.
                awaitList()
                // If some changes are STILL pending after the push, say so: otherwise a failed one (e.g. a
                // 429 rate-limit) looks like "nothing happened". push() only returns how many went up, so
                // the rest is read from the queue.
                if (pendingBefore > 0) {
                    val stillPending = syncPendingBookmarksUseCase
                        .observePendingSyncCount(account).firstOrNull() ?: 0
                    if (stillPending > 0) {
                        screen.tell(UiMessage.CHANGES_WILL_RETRY.count(stillPending))
                    }
                }
            } finally {
                _uiState.update { it.copy(isRefreshing = false) }
            }
        }
    }

    /** Waits for the load of the list on screen. */
    private suspend fun awaitList() {
        (if (_uiState.value.activeFilter.comesFromRoom) fullSyncJob else serverViewJob)?.join()
    }

    // endregion

    // region Folders

    /** Tells the user what the server did not accept of what was waiting in the queue. */
    private fun observePushNotices() {
        viewModelScope.launch {
            syncPendingBookmarksUseCase.notices.filter { it.isNotEmpty() }.collect { notices ->
                screen.tell(notices.singleOrNull() ?: UiText.Lines(notices))
                syncPendingBookmarksUseCase.noticesShown(notices)
            }
        }
    }

    /** Asks the server for the folder tree. It is stored in Room and drawn by [observeFoldersFromRoom]. */
    fun loadFolders() {
        val account = screen.account ?: return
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
            next.copy(
                currentFolderChildren = next.selectedFolder?.let { state.folders.find(it.id) }?.children.orEmpty()
            )
        }
        applyBookmarksFilter()
        loadFolderCards()
        loadBookmarks()
    }

    /**
     * Jumps to a folder from the SIDEBAR, without stacking the current one.
     *
     * [navigateToFolder] models a descent: it pushes the current folder onto `folderStack` so that back returns to the
     * parent. The sidebar shows the whole tree, so a tap there is a JUMP: stacked, back would walk the visit history
     * instead of the real hierarchy.
     *
     * It is a separate function and not a parameter with a default because Kotlin defaults don't cross to Obj-C, and
     * Swift calls `navigateToFolder(folder:)`.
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

    /** Goes back to where the user was. The screen survives the system killing the app and this ViewModel does not. */
    fun restorePlace(place: BookmarksPlace) {
        val state = _uiState.value
        val isSomewhere = state.place != BookmarksPlace()
        if (isSomewhere || place == BookmarksPlace()) return
        // Without the ones that are no longer there.
        val path = place.folderIds.mapNotNull { state.folders.find(it) }
        openView {
            it.copy(
                activeFilter = if (path.isEmpty()) place.filter else BookmarkFilter.ALL,
                selectedFolder = path.lastOrNull(),
                folderStack = path.dropLast(1),
                folderEntryFilter = place.filter.takeIf { path.isNotEmpty() },
                selectedTags = place.tags
            )
        }
    }

    /**
     * The folders that the current view shows as cards: the ones inside a folder, the shared ones or the deleted ones.
     */
    private fun loadFolderCards() {
        folderCardsJob?.cancel()
        val account = screen.account ?: return
        val folder = _uiState.value.selectedFolder
        val filter = _uiState.value.activeFilter
        folderCardsJob = viewModelScope.launch {
            val result = when {
                folder != null -> manageFoldersUseCase.getFolderHierarchy(account, root = folder.id, layers = 1)
                filter == BookmarkFilter.SHARED_WITH_YOU -> getBookmarksUseCase.getSharedWithMeFolders(account)
                filter == BookmarkFilter.TRASH -> getBookmarksUseCase.getDeletedFolders(account)
                else -> return@launch
            }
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
        done: UiText,
        failure: UiMessage,
        onDone: () -> Unit = {},
        change: suspend (NextcloudAccount) -> Result<*>
    ) {
        val account = screen.account ?: return
        viewModelScope.launch {
            change(account)
                .onSuccess {
                    onDone()
                    reloadFolders()
                    screen.tell(done)
                }
                .onFailure { screen.tell(failure.because(it)) }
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
        val parent = open?.takeIf { _uiState.value.canManage(it) }
        changeFolders(
            done = if (open != null && parent == null) {
                UiMessage.FOLDER_CREATED_IN_ROOT.text(open.title)
            } else {
                UiMessage.FOLDER_CREATED.text()
            },
            failure = UiMessage.FOLDER_NOT_CREATED
        ) { manageFoldersUseCase.createFolder(it, title, parent?.id ?: ROOT_FOLDER_ID) }
    }

    fun renameFolder(folder: Folder, newTitle: String) {
        dismissEditFolder()
        changeFolders(done = UiMessage.FOLDER_RENAMED.text(), failure = UiMessage.FOLDER_NOT_RENAMED) {
            manageFoldersUseCase.updateFolder(it, folder.id, title = newTitle)
        }
    }

    fun deleteFolder(folder: Folder) {
        dismissDeleteFolder()
        val inside = _uiState.value.isInside(folder.id)
        changeFolders(
            done = UiMessage.FOLDER_DELETED.text(),
            failure = UiMessage.FOLDER_NOT_DELETED,
            onDone = { if (inside) navigateToRoot() }
        ) { manageFoldersUseCase.deleteFolder(it, folder.id) }
    }

    fun moveFolder(folder: Folder, targetFolderId: Int) {
        dismissMoveFolderPicker()
        changeFolders(done = UiMessage.FOLDER_MOVED.text(), failure = UiMessage.FOLDER_NOT_MOVED) {
            manageFoldersUseCase.moveFolder(it, folder.id, targetFolderId)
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
     * Ticks or unticks a folder for a batch.
     *
     * A read-only folder shared with me cannot be ticked: the server refuses to delete or move it, and the batch would
     * end half done. Unticking is ALWAYS allowed.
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
            if (state.folders.find(folderId)?.let { state.canManage(it) } == false) {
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

    fun clearFolderSelection() {
        _uiState.update { it.copy(selectedFolders = emptySet(), isFolderSelectionMode = false) }
    }

    fun deleteSelectedFolders() = changeSelectedFolders(FolderBatch.DELETE, deletes = true) { account, folderId ->
        manageFoldersUseCase.deleteFolder(account, folderId)
    }

    fun moveSelectedFolders(targetFolderId: Int) = changeSelectedFolders(FolderBatch.MOVE) { account, folderId ->
        manageFoldersUseCase.moveFolder(account, folderId, targetFolderId)
    }

    private fun changeSelectedFolders(
        texts: BatchTexts,
        deletes: Boolean = false,
        action: suspend (NextcloudAccount, Int) -> Result<*>
    ) {
        val selected = _uiState.value.selectedFolders
        clearFolderSelection()
        screen.launch { account ->
            var openIsGone = false
            val outcome = runBatch(selected, texts) { id ->
                // Before it goes: afterwards the open folder no longer has a path to it.
                val inside = deletes && _uiState.value.isInside(id)
                action(account, id).onSuccess { if (inside) openIsGone = true }
            }
            if (openIsGone) navigateToRoot()
            reloadFolders()
            screen.tell(outcome)
        }
    }

    // Folder sharing

    fun showShareFolder(folder: Folder) = sharing.open(folder)

    fun dismissShareFolder() = sharing.close()

    fun shareWithUser(username: String, canWrite: Boolean = false, canShare: Boolean = false) =
        sharing.shareWith(username, canWrite, canShare)

    fun updateSharePermissions(shareId: Int, canWrite: Boolean, canShare: Boolean) =
        sharing.updatePermissions(shareId, canWrite, canShare)

    fun deleteShare(shareId: Int) = sharing.delete(shareId)

    fun togglePublicLink() = sharing.togglePublicLink()

    // endregion

    // region Tags

    fun loadTags() = tags.load()

    fun renameTag(oldTag: String, newTag: String) = tags.rename(oldTag, newTag)

    fun deleteTag(tag: String) = tags.delete(tag)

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
        val account = screen.account ?: return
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
                onSuccess = { created ->
                    // The repository already inserted an optimistic PENDING_CREATE row in Room, so
                    // the Room observer surfaces the new bookmark at the top of the list without a
                    // network round-trip. Just kick a background refresh, and bump the scroll-to-top event.
                    loadBookmarks()
                    val lostFolder = folderId != ROOT_FOLDER_ID && created.folders == listOf(ROOT_FOLDER_ID)
                    screen.tell(
                        if (lostFolder) UiMessage.BOOKMARK_CREATED_WITHOUT_FOLDER else UiMessage.BOOKMARK_CREATED
                    )
                    _uiState.update { it.copy(scrollToTopEvent = it.scrollToTopEvent + 1) }
                },
                onFailure = { exception ->
                    // Not in `error`, which covers the list.
                    screen.tell(UiMessage.BOOKMARK_NOT_CREATED.because(exception))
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
        val account = screen.account ?: return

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
                    screen.tell(UiMessage.BOOKMARK_UPDATED)
                },
                onFailure = { screen.tell(UiMessage.BOOKMARK_NOT_UPDATED.because(it)) }
            )
        }
    }

    fun deleteBookmark(bookmarkId: Int) {
        val account = screen.account ?: return
        viewModelScope.launch {
            manageBookmarksUseCase.deleteBookmark(account = account, bookmarkId = bookmarkId)
                .onSuccess {
                    _uiState.update {
                        if (it.selectedBookmark?.id == bookmarkId) it.copy(selectedBookmark = null) else it
                    }
                    loadBookmarks()
                    screen.tell(UiMessage.BOOKMARK_IN_TRASH)
                }
                .onFailure { screen.tell(UiMessage.BOOKMARK_NOT_DELETED.because(it)) }
        }
    }

    fun moveBookmarkToFolder(bookmark: Bookmark, targetFolderId: Int) {
        val account = screen.account ?: return
        viewModelScope.launch {
            val result = manageBookmarksUseCase.updateBookmark(account, bookmark.id, folders = listOf(targetFolderId))
            loadBookmarks()
            screen.tell(
                result.fold(
                    onSuccess = { UiMessage.BOOKMARK_MOVED.text() },
                    onFailure = { UiMessage.BOOKMARK_NOT_MOVED.because(it) }
                )
            )
        }
    }

    // Trash

    /** Restore a bookmark from trash back to the folder it was in. */
    fun restoreBookmark(bookmark: Bookmark) = trash.restore(bookmark)

    /** Restore a folder from trash back to its original parent. */
    fun restoreTrashedFolder(folder: Folder) = trash.restore(folder)

    /** Permanently delete a bookmark already in trash — cannot be undone. */
    fun permanentlyDeleteBookmark(bookmark: Bookmark) = trash.deleteForever(bookmark)

    /** Permanently delete a folder already in trash — cannot be undone. */
    fun permanentlyDeleteFolder(folder: Folder) = trash.deleteForever(folder)

    /** Empty the trash: permanently deletes every bookmark and folder in it. Irreversible. */
    fun emptyTrash() = trash.empty()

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
     * Enters ONE tag from the sidebar: it **replaces** the selection, while the **chips** inside the list
     * accumulate it with [toggleTag].
     *
     * It clears the folder context for the same reason as [selectFilter]: entering through a tag means
     * you are not inside any folder.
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

    /** Counts the visit. The new count arrives through Room, if the server has recorded it. */
    fun clickBookmark(bookmark: Bookmark) {
        val account = screen.account ?: return
        viewModelScope.launch { manageBookmarksUseCase.clickBookmark(account = account, url = bookmark.url) }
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

    fun deleteSelectedBookmarks() = changeSelectedBookmarks(BookmarkBatch.DELETE) { account, bookmarkId ->
        manageBookmarksUseCase.deleteBookmark(account, bookmarkId)
    }

    fun moveSelectedToFolder(targetFolderId: Int) = changeSelectedBookmarks(BookmarkBatch.MOVE) { account, bookmarkId ->
        manageBookmarksUseCase.updateBookmark(account, bookmarkId, folders = listOf(targetFolderId))
    }

    fun addTagsToSelected(tags: List<String>) =
        changeSelectedBookmarks(BookmarkBatch.TAG, onDone = ::loadTags) { account, bookmarkId ->
            manageTagsUseCase.addTagsToBookmark(account, bookmarkId, tags)
        }

    private fun changeSelectedBookmarks(
        texts: BatchTexts,
        onDone: () -> Unit = {},
        action: suspend (NextcloudAccount, Int) -> Result<*>
    ) {
        val selected = _uiState.value.selectedBookmarks
        clearSelection()
        screen.launch { account ->
            val outcome = runBatch(selected, texts) { action(account, it) }
            loadBookmarks()
            onDone()
            screen.tell(outcome)
        }
    }

    // endregion

    // region Snackbar

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    /** The error has been read. Where it is an alert, every later change of state would bring it back. */
    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }

    // endregion

    companion object {
        /**
         * How many are shown in the views the server computes. They can't be paginated like the main list, so there is
         * a cap, and the user is told when it is reached.
         */
        private const val SERVER_FILTER_LIMIT = 100
    }
}
