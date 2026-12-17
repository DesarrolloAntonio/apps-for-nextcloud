package com.desarrollodroide.nextcloudapps.feature.news.viewmodel

import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.CoroutineScope
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.domain.sync.NewsSyncManagerContract
import com.desarrollodroide.nextcloudapps.domain.usecase.news.*
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.FolderTapBehavior
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.ImagePosition
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.ImageSize
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsFilter
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsSettings
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsSortOption
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsSwipeAction
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsUiAction
import com.desarrollodroide.nextcloudapps.feature.news.ui.models.NewsUiState
import com.desarrollodroide.nextcloudapps.feature.news.data.NewsReadStateDiffHolder
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import com.desarrollodroide.nextcloudapps.model.news.NewsFeed
import com.desarrollodroide.nextcloudapps.model.news.NewsFolder
import com.desarrollodroide.nextcloudapps.model.news.NewsItem
import com.desarrollodroide.nextcloudapps.model.news.NewsItemType
import kotlin.time.ExperimentalTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource
import kotlinx.coroutines.launch

@OptIn(ExperimentalTime::class)
class NewsViewModel(
    private val getNewsItemsUseCase: GetNewsItemsUseCase,
    private val manageNewsItemsUseCase: ManageNewsItemsUseCase,
    private val manageNewsFeedsUseCase: ManageNewsFeedsUseCase,
    private val manageNewsFoldersUseCase: ManageNewsFoldersUseCase,
    private val syncNewsUseCase: SyncNewsUseCase,
    private val sessionUseCase: SessionUseCase,
    private val newsPreferencesUseCase: NewsPreferencesUseCase,
    private val newsSyncManager: NewsSyncManagerContract
) : ViewModel() {

    private val logger = Logger.withTag("NewsViewModel")

    private val _uiState = MutableStateFlow(NewsUiState())
    val uiState: StateFlow<NewsUiState> = _uiState.asStateFlow()

    private var currentAccount: NextcloudAccount? = null

    /** Active Flow observation jobs — cancelled and re-launched when context changes */
    private var observeItemsJob: Job? = null

    /** Debounces search-query reloads so we don't tear down and rebuild the
     *  items Flow on every keystroke. */
    private var searchDebounceJob: Job? = null

    /** Tracks whether the initial load from init{} is still in progress.
     *  Prevents onScreenResumed from triggering a duplicate reload while init is running. */
    private var initialLoadComplete = false

    /** Everything that belongs to [currentAccount]: its observers and its first load. Another account replaces it. */
    private var accountJob: Job? = null

    /** Groups the articles marked as read on scroll and writes them to Room in batches, which then trigger Flow emissions. */
    private val readStateDiffHolder = NewsReadStateDiffHolder(
        applicationScope = viewModelScope,
        ioDispatcher = Dispatchers.Default,
        onCommit = ::commitReadStateToRoom
    )

    init {
        loadCurrentAccount()
        loadSettingsFromPreferences()
        observeSessionChanges()
    }

    /**
     * The ViewModel is a singleton (see NewsFeatureModule). Without this observer, the DiffHolder's committed ids
     * survive logout and silently swallow future scroll-mark-as-read events whose item IDs reappear (same Nextcloud
     * account → same item IDs after re-sync).
     *
     * On any account change — including logout (null) and account swap — we drop
     * pending diffs and committed-ID tracking so the next session starts clean.
     */
    private fun observeSessionChanges() {
        var lastAccountId: String? = currentAccount?.id
        sessionUseCase.sessionState
            .onEach { account ->
                val newId = account?.id
                if (newId != lastAccountId) {
                    logger.d { "Session changed (was=$lastAccountId, now=$newId) — clearing DiffHolder state" }
                    readStateDiffHolder.clearDiffs()
                    readStateDiffHolder.clearCommittedTracking()
                    lastAccountId = newId
                }
            }
            .launchIn(viewModelScope)
    }

    private fun loadCurrentAccount() {
        accountJob?.cancel()
        accountJob = viewModelScope.launch {
            currentAccount = sessionUseCase.getCurrentSession()
            currentAccount?.let { account ->
                // Clear any stale error from previous failed attempts
                _uiState.update { it.copy(error = null) }

                // Start observing Room Flows immediately (show cached data)
                observeAccount(account)

                // Sync in background (isLoading is already true from default state)
                val synced = newsSyncManager.performFullSync(account.id)
                // It returns the cancellation as one more failure: another account is being loaded.
                ensureActive()
                synced.fold(
                    onSuccess = {
                        // If no data after full sync, perform initial sync (DB was empty)
                        if (_uiState.value.items.isEmpty() && _uiState.value.feeds.isEmpty()) {
                            logger.d { "No data after delta sync — performing initial sync" }
                            syncNewsUseCase.performInitialSync(account) { itemsSynced ->
                                _uiState.update { it.copy(initialSyncProgress = itemsSynced) }
                            }.fold(
                                onSuccess = {
                                    autoSelectFirstUnreadFeed()
                                    _uiState.update { it.copy(isLoading = false, initialSyncProgress = null) }
                                },
                                onFailure = { exception ->
                                    _uiState.update {
                                        it.copy(
                                            error = notice("Failed to sync", exception),
                                            isLoading = false,
                                            initialSyncProgress = null
                                        )
                                    }
                                }
                            )
                        } else {
                            autoSelectFirstUnreadFeed()
                            _uiState.update { it.copy(isLoading = false) }
                            // If the first sync was interrupted, it is completed here (in the
                            // background: there is data on screen).
                            launch { syncNewsUseCase.fetchOlderItems(account) }
                        }
                    },
                    onFailure = { exception ->
                        // Delta sync failed (probably network) — UI still shows cached data
                        logger.w(exception) { "Background sync failed, showing cached data" }
                        autoSelectFirstUnreadFeed()
                        tellSyncFailed(account, exception)
                        _uiState.update { it.copy(isLoading = false) }
                    }
                )
            } ?: run {
                _uiState.update { it.copy(error = "No active session found", isLoading = false) }
            }
            initialLoadComplete = true
        }
    }

    /**
     * A sync that the user has not asked for has failed. What there is can be read, but not without saying that it may be
     * old; and with nothing to read, the reason is all there is to show.
     */
    private suspend fun tellSyncFailed(account: NextcloudAccount, exception: Throwable) {
        // Asked to the database: without a connection the sync fails before the first feeds reach the state.
        val nothingStored = manageNewsFeedsUseCase.observeFeeds(account).first().isEmpty()
        _uiState.update {
            if (nothingStored) it.copy(error = notice("Failed to sync", exception)) else it.copy(showingSavedArticles = true)
        }
    }

    fun onAction(action: NewsUiAction) {
        when (action) {
            is NewsUiAction.Refresh -> refresh()
            is NewsUiAction.ClearError -> clearError()
            is NewsUiAction.SelectFeed -> selectFeed(action.feed)
            is NewsUiAction.SelectFolder -> selectFolder(action.folder)
            is NewsUiAction.SelectItem -> selectItem(action.item)
            is NewsUiAction.ToggleItemRead -> toggleItemRead(action.itemId, action.isCurrentlyRead)
            is NewsUiAction.ToggleItemStarred -> toggleItemStarred(action.itemId, action.isCurrentlyStarred)
            is NewsUiAction.MarkAllRead -> markAllRead(action.newestItemId)
            is NewsUiAction.MarkFeedRead -> markFeedRead(action.feedId, action.newestItemId)
            is NewsUiAction.MarkFolderRead -> markFolderRead(action.folderId, action.newestItemId)
            is NewsUiAction.MarkItemsRead -> markItemsRead(action.itemIds)
            is NewsUiAction.SetArticlesPaneVisible -> setArticlesPaneVisible(action.visible)
            is NewsUiAction.UpdateSearchQuery -> updateSearchQuery(action.query)
            is NewsUiAction.UpdateFilter -> updateFilter(action.filter)
            is NewsUiAction.CreateFeed -> createFeed(action.url, action.folderId)
            is NewsUiAction.DeleteFeed -> deleteFeed(action.feedId)
            is NewsUiAction.RenameFeed -> renameFeed(action.feedId, action.newTitle)
            is NewsUiAction.MoveFeed -> moveFeed(action.feedId, action.folderId)
            is NewsUiAction.CreateFolder -> createFolder(action.name)
            is NewsUiAction.DeleteFolder -> deleteFolder(action.folderId)
            is NewsUiAction.RenameFolder -> renameFolder(action.folderId, action.newName)
            is NewsUiAction.UpdateSettings -> updateSettings(action.settings)
            is NewsUiAction.MarkItemsAsReadOnScroll -> markItemsAsReadOnScroll(action.itemIds)
            is NewsUiAction.SyncPendingChanges -> syncPendingChanges()
            is NewsUiAction.OnScreenResumed -> onScreenResumed()
            is NewsUiAction.RestorePlace -> restorePlace(action)
        }
    }

    /** What is drawn from Room for [account]. It lives as long as the coroutine that calls it. */
    private fun CoroutineScope.observeAccount(account: NextcloudAccount) {
        manageNewsFoldersUseCase.observeFolders(account)
            .onEach { folders -> _uiState.update { it.copy(folders = folders) } }
            .launchIn(this)
        // Auto-selection waits for the sync: from the cache it would pick a feed with stale unread counts.
        manageNewsFeedsUseCase.observeFeeds(account)
            .onEach { feeds ->
                _uiState.update { it.copy(feeds = feeds, totalUnreadCount = feeds.sumOf { feed -> feed.unreadCount }) }
            }
            .launchIn(this)
        // A COUNT(*) in SQL: no items loaded into memory.
        getNewsItemsUseCase.observeStarredCount(account)
            .onEach { count -> _uiState.update { it.copy(totalStarredCount = count) } }
            .launchIn(this)
        newsSyncManager.observePendingSyncCount(account.id)
            .onEach { count -> _uiState.update { it.copy(pendingSyncCount = count) } }
            .launchIn(this)
    }

    /**
     * Finds and selects the first feed with unread articles.
     * Priority: feeds inside folders (by folder order, then feed order), then feeds without folder.
     * Only acts while the user has not gone anywhere: there can be cached articles to read before the sync ends.
     */
    fun autoSelectFirstUnreadFeed(): NewsFeed? {
        val state = _uiState.value
        // Don't override an existing selection
        if (state.selectedFeed != null || state.selectedFolder != null) {
            logger.d { "autoSelectFirstUnreadFeed: skipping — already selected feed=${state.selectedFeed?.title} folder=${state.selectedFolder?.name}" }
            return state.selectedFeed
        }
        if (state.currentFilter != NewsFilter.ALL || state.selectedItem != null || state.searchQuery.isNotBlank()) {
            return null
        }

        val folders = state.folders
        val feeds = state.feeds
        logger.d { "autoSelectFirstUnreadFeed: ${folders.size} folders, ${feeds.size} feeds" }

        // First: look in folders (ordered by folder list order)
        for (folder in folders) {
            val feedInFolder = feeds
                .filter { it.folderId == folder.id && it.unreadCount > 0 }
                .firstOrNull()
            if (feedInFolder != null) {
                logger.d { "autoSelectFirstUnreadFeed: selected '${feedInFolder.title}' (unread=${feedInFolder.unreadCount}) in folder '${folder.name}'" }
                selectFeed(feedInFolder)
                return feedInFolder
            }
        }

        // Then: feeds without folder
        val feedWithoutFolder = feeds
            .filter { it.folderId == null && it.unreadCount > 0 }
            .firstOrNull()
        if (feedWithoutFolder != null) {
            logger.d { "autoSelectFirstUnreadFeed: selected root feed '${feedWithoutFolder.title}' (unread=${feedWithoutFolder.unreadCount})" }
            selectFeed(feedWithoutFolder)
            return feedWithoutFolder
        }

        logger.d { "autoSelectFirstUnreadFeed: no feed with unread found" }
        return null
    }

    private fun refresh() {
        val account = currentAccount ?: return

        viewModelScope.launch {
            // What was just read must go away on refresh: the sticky ids and, with the "unread" filter, the articles
            // that `observeItems` keeps on screen from the previous list.
            //
            // They are filtered, the list is NOT emptied: Room only re-emits if something changes in the table, so a
            // refresh that brings nothing new would leave the screen blank until the next change.
            _uiState.update {
                it.copy(
                    isRefreshing = true,
                    error = null,
                    showingSavedArticles = false,
                    items = if (it.currentFilter == NewsFilter.UNREAD) {
                        it.items.filter { item -> item.unread }
                    } else {
                        it.items
                    },
                    stickyStarredIds = emptySet()
                )
            }

            // Reset DiffHolder tracking on refresh — full sync will reconcile state
            readStateDiffHolder.commitPending()
            readStateDiffHolder.clearCommittedTracking()

            // Use SyncManager: push pending local changes first, then pull delta updates
            newsSyncManager.performFullSync(account.id).fold(
                onSuccess = {
                    // If no data after full sync, perform initial sync (DB was empty/wiped)
                    if (_uiState.value.items.isEmpty() && _uiState.value.feeds.isEmpty()) {
                        logger.d { "No data after delta sync on refresh — performing initial sync" }
                        syncNewsUseCase.performInitialSync(account) { itemsSynced ->
                            _uiState.update { it.copy(initialSyncProgress = itemsSynced) }
                        }.fold(
                            onSuccess = {
                                _uiState.update { it.copy(isRefreshing = false, initialSyncProgress = null) }
                            },
                            onFailure = { exception ->
                                _uiState.update {
                                    it.copy(
                                        error = notice("Failed to sync", exception),
                                        isRefreshing = false,
                                        initialSyncProgress = null
                                    )
                                }
                            }
                        )
                    } else {
                        // Completes an interrupted first sync; the pull spinner covers it.
                        syncNewsUseCase.fetchOlderItems(account)
                        _uiState.update { it.copy(isRefreshing = false) }
                    }
                },
                onFailure = { exception ->
                    _uiState.update {
                        it.copy(
                            error = notice("Failed to sync", exception),
                            isRefreshing = false
                        )
                    }
                }
            )
        }
    }

    /**
     * Observe items from Room reactively.
     * Re-launches the observation whenever feed/folder/filter/search context changes.
     */
    private fun observeItems() {
        val account = currentAccount ?: return

        // Cancel previous observation
        observeItemsJob?.cancel()

        val selectedFeed = _uiState.value.selectedFeed
        val selectedFolder = _uiState.value.selectedFolder
        val currentFilter = _uiState.value.currentFilter

        // Choose the right Flow based on context
        val itemsFlow = when {
            // Search: load all items, also inside a feed, because the sidebar says how many results each one has.
            _uiState.value.searchQuery.isNotBlank() -> getNewsItemsUseCase.observeItems(account)
            // Specific feed selected
            selectedFeed != null -> getNewsItemsUseCase.observeItems(
                account, type = NewsItemType.FEED, id = selectedFeed.id
            )
            // Specific folder selected
            selectedFolder != null -> getNewsItemsUseCase.observeItems(
                account, type = NewsItemType.FOLDER, id = selectedFolder.id
            )
            // Quick filter without feed/folder: load only matching items from Room.
            //
            // The query returns ONLY unread items, so when an article is marked read the Flow re-emits without
            // it and the list would shrink under the finger. What has just disappeared is restored in memory
            // below, and NOT by loading everything as STARRED does: a big account can have thousands of
            // articles, and this is the most used filter.
            currentFilter == NewsFilter.UNREAD -> getNewsItemsUseCase.observeUnreadItems(account)
            // Load all items and filter in memory so unstarred items remain visible via stickyStarredIds
            currentFilter == NewsFilter.STARRED -> getNewsItemsUseCase.observeItems(account)
            // "All" is the filter of the global view, not the absence of a filter: load the whole account, like
            // STARRED.
            currentFilter == NewsFilter.ALL && _uiState.value.articlesPaneVisible ->
                getNewsItemsUseCase.observeItems(account)
            // No selection and no filter: only the feed list, no articles needed
            else -> {
                observeItemsJob = null
                _uiState.update { it.copy(items = emptyList()) }
                return
            }
        }

        observeItemsJob = itemsFlow
            .onEach { items ->
                val state = _uiState.value
                val searchQuery = state.searchQuery

                // Apply in-memory filter for sticky IDs (items stay visible until refresh)
                val filteredByType = when (state.currentFilter) {
                    NewsFilter.ALL -> items
                    // Whatever was on screen and is no longer unread has just been read: it is kept, marked as read, so
                    // the list does not shrink under the finger. It goes away on refresh, or when the filter or the
                    // feed changes. A search looks in every article, so here they are told apart.
                    NewsFilter.UNREAD -> {
                        val unread = items.filter { it.unread }
                        val unreadIds = unread.mapTo(HashSet()) { it.id }
                        val noLongerUnread = state.items.filter { it.id !in unreadIds }
                        // The ones of a deleted feed are not read: they are gone.
                        val stored = getNewsItemsUseCase.getStoredIds(account, noLongerUnread.map { it.id })
                        val justRead = noLongerUnread.filter { it.id in stored }.map { it.copy(unread = false) }
                        (unread + justRead).sortedByDescending { it.pubDate ?: 0L }
                    }
                    NewsFilter.STARRED -> items.filter {
                        it.starred || state.stickyStarredIds.contains(it.id)
                    }
                }
                val found = filterItems(filteredByType)

                // The counts are of the whole account, and the list of the feed or folder that is open.
                val isSearching = searchQuery.isNotBlank()
                val searchResultCountByFeed = if (isSearching) {
                    found.groupBy { it.feedId }.mapValues { it.value.size }
                } else {
                    emptyMap()
                }
                val searchResultUnreadCount = if (isSearching) found.count { it.unread } else 0
                val searchResultStarredCount = if (isSearching) found.count { it.starred } else 0
                val filteredItems = if (isSearching) found.inOpenFeedOrFolder(state) else found

                // Keep selectedItem in sync with latest data from Room.
                //
                // Account-wide lists (Starred, Unread, All, search) carry the body cut to 500 characters. If the
                // open article already has its full body (`selectItem` completes it), only what changes is taken
                // from the row (read, star); otherwise the truncated row would overwrite it and the article would
                // shrink to three lines.
                val updatedSelectedItem = state.selectedItem?.let { selected ->
                    val row = items.find { it.id == selected.id } ?: return@let selected
                    if ((row.body?.length ?: 0) < (selected.body?.length ?: 0)) row.copy(body = selected.body) else row
                }

                _uiState.update {
                    it.copy(
                        items = filteredItems,
                        selectedItem = updatedSelectedItem,
                        searchResultCountByFeed = searchResultCountByFeed,
                        searchResultUnreadCount = searchResultUnreadCount,
                        searchResultStarredCount = searchResultStarredCount
                    )
                }
            }
            .launchIn(viewModelScope)
    }

    private fun List<NewsItem>.inOpenFeedOrFolder(state: NewsUiState): List<NewsItem> {
        val feedIds = when {
            state.selectedFeed != null -> setOf(state.selectedFeed.id)
            state.selectedFolder != null ->
                state.feeds.filter { it.folderId == state.selectedFolder.id }.map { it.id }.toSet()
            else -> return this
        }
        return filter { it.feedId in feedIds }
    }

    private fun filterItems(items: List<NewsItem>): List<NewsItem> {
        val searchQuery = _uiState.value.searchQuery
        return if (searchQuery.isBlank()) {
            items
        } else {
            // Only title and author. Article bodies can be huge HTML blobs, and going through thousands of them on
            // every keystroke can end in an OutOfMemoryError.
            //
            // `contains(..., ignoreCase = true)` avoids creating a lowercase copy per field per item.
            items.filter { item ->
                item.title?.contains(searchQuery, ignoreCase = true) == true ||
                        item.author?.contains(searchQuery, ignoreCase = true) == true
            }
        }
    }

    private fun selectFeed(feed: NewsFeed) {
        _uiState.update {
            it.copy(
                selectedFeed = feed,
                selectedFolder = null,
                selectedItem = null,
                items = emptyList(),
                currentFilter = NewsFilter.ALL,
                stickyStarredIds = emptySet()
            )
        }
        observeItems()
        pushPendingSilently()
    }

    private fun selectFolder(folder: NewsFolder) {
        _uiState.update {
            it.copy(
                selectedFolder = folder,
                selectedFeed = null,
                selectedItem = null,
                items = emptyList(),
                currentFilter = NewsFilter.ALL,
                stickyStarredIds = emptySet()
            )
        }
        observeItems()
        pushPendingSilently()
    }

    private fun selectItem(item: NewsItem) {
        // Draw right away with what the list carries (title and preview are correct) and complete it with the full body
        // as soon as Room returns it: account-wide lists carry a truncated body to save memory.
        _uiState.update { it.copy(selectedItem = item) }
        viewModelScope.launch {
            val account = sessionUseCase.getCurrentSession() ?: return@launch
            val fullItem = getNewsItemsUseCase.getFullItem(account, item.id) ?: return@launch
            _uiState.update { state ->
                if (state.selectedItem?.id == item.id) state.copy(selectedItem = fullItem) else state
            }
        }
        // Mark as read on open unless the user disabled it in News settings.
        // Read from the preference flow (not uiState.settings, which is only
        // refreshed when the settings sheet loads).
        if (item.unread && newsPreferencesUseCase.getMarkReadOnOpen().value) {
            toggleItemRead(item.id, false)
        }
    }

    /** Goes back to where the user was. The screen survives the system killing the app and this ViewModel does not. */
    private fun restorePlace(place: NewsUiAction.RestorePlace) {
        val state = _uiState.value
        val isSomewhere = state.selectedFeed != null || state.selectedFolder != null || state.selectedItem != null ||
            state.currentFilter != NewsFilter.ALL
        if (isSomewhere) return
        val feed = state.feeds.find { it.id == place.feedId }
        val folder = state.folders.find { it.id == place.folderId }
        when {
            feed != null -> selectFeed(feed)
            folder != null -> selectFolder(folder)
            place.filter != NewsFilter.ALL -> updateFilter(place.filter)
        }
        val account = currentAccount ?: return
        val itemId = place.itemId ?: return
        viewModelScope.launch {
            val item = getNewsItemsUseCase.getFullItem(account, itemId) ?: return@launch
            _uiState.update { if (it.selectedItem == null) it.copy(selectedItem = item) else it }
        }
    }

    private fun toggleItemRead(itemId: Long, isCurrentlyRead: Boolean) {
        val account = currentAccount ?: return

        viewModelScope.launch {
            manageNewsItemsUseCase.toggleItemRead(account, itemId, isCurrentlyRead).fold(
                onSuccess = {
                    // Room Flow will emit updated items automatically — no manual UI update needed
                    pushPendingSoon()
                },
                onFailure = { exception ->
                    _uiState.update {
                        it.copy(error = notice("Failed to update item", exception))
                    }
                }
            )
        }
    }

    private fun toggleItemStarred(itemId: Long, isCurrentlyStarred: Boolean) {
        val account = currentAccount ?: return

        // Keep unstarred items visible in STARRED filter via sticky IDs
        if (isCurrentlyStarred && _uiState.value.currentFilter == NewsFilter.STARRED) {
            _uiState.update {
                it.copy(stickyStarredIds = it.stickyStarredIds + itemId)
            }
        }
        // Remove from sticky set when re-starring (it's now genuinely starred again)
        if (!isCurrentlyStarred && _uiState.value.stickyStarredIds.contains(itemId)) {
            _uiState.update {
                it.copy(stickyStarredIds = it.stickyStarredIds - itemId)
            }
        }

        // The star is drawn right away, without waiting for Room. From Unread, the open article is marked read
        // and leaves the query, so Room does not emit it again: `selectedItem` would keep the old star and
        // every tap would send "star" again.
        setStarredLocally(itemId, starred = !isCurrentlyStarred)

        viewModelScope.launch {
            manageNewsItemsUseCase.toggleItemStarred(account, itemId, isCurrentlyStarred).fold(
                onSuccess = {
                    // Room Flow will emit updated items automatically — no manual UI update needed
                    pushPendingSoon()
                },
                onFailure = { exception ->
                    setStarredLocally(itemId, starred = isCurrentlyStarred)
                    _uiState.update {
                        it.copy(error = notice("Failed to update item", exception))
                    }
                }
            )
        }
    }

    private fun setStarredLocally(itemId: Long, starred: Boolean) {
        _uiState.update { state ->
            state.copy(
                selectedItem = state.selectedItem?.let { if (it.id == itemId) it.copy(starred = starred) else it },
                items = state.items.map { if (it.id == itemId) it.copy(starred = starred) else it }
            )
        }
    }

    private fun markAllRead(newestItemId: Long) {
        val account = currentAccount ?: return

        viewModelScope.launch {
            manageNewsItemsUseCase.markAllItemsRead(account, newestItemId).fold(
                onSuccess = {
                    // Push the batch of PENDING_READ changes to the server immediately
                    pushPendingSilently()
                },
                onFailure = { exception ->
                    _uiState.update {
                        it.copy(error = notice("Failed to mark all as read", exception))
                    }
                }
            )
        }
    }

    /**
     * The text of an error. The network layer's messages may already start with [whatFailed] ("Failed to create feed:
     * 404 Not Found"), and then it is not repeated.
     */
    private fun notice(whatFailed: String, error: Throwable): String {
        val detail = error.message?.takeIf { it.isNotBlank() } ?: return whatFailed
        return if (detail.startsWith(whatFailed, ignoreCase = true)) detail else "$whatFailed: $detail"
    }

    private fun setArticlesPaneVisible(visible: Boolean) {
        if (_uiState.value.articlesPaneVisible == visible) return
        _uiState.update { it.copy(articlesPaneVisible = visible) }
        // With "All" the observer depends on this: when the list opens we must start watching, and when
        // it closes, stop loading the whole account.
        observeItems()
    }

    private fun markItemsRead(itemIds: List<Long>) {
        val account = currentAccount ?: return
        if (itemIds.isEmpty()) return

        viewModelScope.launch {
            manageNewsItemsUseCase.markItemsRead(account, itemIds).fold(
                onSuccess = { pushPendingSilently() },
                onFailure = { exception ->
                    _uiState.update {
                        it.copy(error = notice("Failed to mark as read", exception))
                    }
                }
            )
        }
    }

    private fun markFeedRead(feedId: Long, newestItemId: Long) {
        val account = currentAccount ?: return

        viewModelScope.launch {
            manageNewsFeedsUseCase.markFeedRead(account, feedId, newestItemId).fold(
                onSuccess = {
                    // Push the batch of PENDING_READ changes to the server immediately
                    pushPendingSilently()
                },
                onFailure = { exception ->
                    _uiState.update {
                        it.copy(error = notice("Failed to mark feed as read", exception))
                    }
                }
            )
        }
    }

    /** Marks ONE folder as read. `markAllRead` cuts by id over the whole account, with no undo. */
    private fun markFolderRead(folderId: Long, newestItemId: Long) {
        val account = currentAccount ?: return

        viewModelScope.launch {
            manageNewsFoldersUseCase.markFolderRead(account, folderId, newestItemId).fold(
                onSuccess = { pushPendingSilently() },
                onFailure = { exception ->
                    _uiState.update {
                        it.copy(error = notice("Failed to mark folder as read", exception))
                    }
                }
            )
        }
    }

    private fun updateSearchQuery(query: String) {
        // Update the UI state immediately so the text field stays responsive
        // as the user types — only the heavy `observeItems` reload (which
        // can switch the underlying Flow between filtered / all-items DB
        // queries) is debounced.
        _uiState.update { it.copy(searchQuery = query) }
        searchDebounceJob?.cancel()
        searchDebounceJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            observeItems()
        }
    }

    private fun updateFilter(filter: NewsFilter) {
        // Capture sticky IDs when applying a filter (items stay visible until refresh)
        val currentItems = _uiState.value.items
        val newStickyStarredIds = when (filter) {
            NewsFilter.STARRED -> currentItems.filter { it.starred }.map { it.id }.toSet()
            else -> emptySet()
        }

        _uiState.update {
            it.copy(
                currentFilter = filter,
                selectedFeed = null,
                selectedFolder = null,
                selectedItem = null,
                // Start clean, as in selectFeed/selectFolder: otherwise the articles restored by the
                // "unread only" filter would survive the filter change.
                items = emptyList(),
                stickyStarredIds = newStickyStarredIds
            )
        }
        // Re-trigger observation — the filter logic in onEach will apply the new filter
        observeItems()
    }

    private fun createFeed(url: String, folderId: Long?) {
        val account = currentAccount ?: return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }

            manageNewsFeedsUseCase.createFeed(account, url, folderId).fold(
                onSuccess = {
                    _uiState.update { it.copy(isLoading = false) }
                    downloadArticlesOfNewFeed(account)
                },
                onFailure = { exception ->
                    _uiState.update {
                        it.copy(
                            error = notice("Failed to create feed", exception),
                            isLoading = false
                        )
                    }
                }
            )
        }
    }

    /** The server answers with the feed and nothing else: without this it would look empty until the next sync. */
    private fun downloadArticlesOfNewFeed(account: NextcloudAccount) {
        viewModelScope.launch {
            beginSync()
            try {
                // A sync that was already running may have asked for the articles before the feed had any.
                newsSyncManager.performFullSync(account.id, waitForInFlight = true)
                    // With the very first feed there is nothing to update yet, and they are all "older".
                    .onSuccess { syncNewsUseCase.fetchOlderItems(account) }
                    .onFailure { exception -> tellSyncFailed(account, exception) }
            } finally {
                endSync()
            }
        }
    }

    private fun deleteFeed(feedId: Long) {
        val account = currentAccount ?: return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }

            manageNewsFeedsUseCase.deleteFeed(account, feedId).fold(
                onSuccess = {
                    if (_uiState.value.selectedFeed?.id == feedId) {
                        _uiState.update { it.copy(selectedFeed = null) }
                        observeItems() // Re-observe since context changed
                    }
                    // Room Flows emit automatically after API + DB persist
                    _uiState.update { it.copy(isLoading = false) }
                },
                onFailure = { exception ->
                    _uiState.update {
                        it.copy(
                            error = notice("Failed to delete feed", exception),
                            isLoading = false
                        )
                    }
                }
            )
        }
    }

    private fun renameFeed(feedId: Long, newTitle: String) {
        val account = currentAccount ?: return

        viewModelScope.launch {
            manageNewsFeedsUseCase.renameFeed(account, feedId, newTitle).fold(
                onSuccess = {
                    // Room Flows emit automatically after API + DB persist
                },
                onFailure = { exception ->
                    _uiState.update {
                        it.copy(error = notice("Failed to rename feed", exception))
                    }
                }
            )
        }
    }

    /** Moves a feed to another folder (or to the root with `folderId = null`). */
    private fun moveFeed(feedId: Long, folderId: Long?) {
        val account = currentAccount ?: return

        viewModelScope.launch {
            manageNewsFeedsUseCase.moveFeed(account, feedId, folderId).fold(
                onSuccess = {
                    // Room's Flows re-emit by themselves after persisting.
                },
                onFailure = { exception ->
                    _uiState.update {
                        it.copy(error = notice("Failed to move feed", exception))
                    }
                }
            )
        }
    }

    private fun createFolder(name: String) {
        val account = currentAccount ?: return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }

            manageNewsFoldersUseCase.createFolder(account, name).fold(
                onSuccess = {
                    // Room Flows emit automatically after API + DB persist
                    _uiState.update { it.copy(isLoading = false) }
                },
                onFailure = { exception ->
                    _uiState.update {
                        it.copy(
                            error = notice("Failed to create folder", exception),
                            isLoading = false
                        )
                    }
                }
            )
        }
    }

    private fun deleteFolder(folderId: Long) {
        val account = currentAccount ?: return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }

            manageNewsFoldersUseCase.deleteFolder(account, folderId).fold(
                onSuccess = {
                    if (_uiState.value.selectedFolder?.id == folderId) {
                        _uiState.update { it.copy(selectedFolder = null) }
                        observeItems() // Re-observe since context changed
                    }
                    // Room Flows emit automatically after API + DB persist
                    _uiState.update { it.copy(isLoading = false) }
                },
                onFailure = { exception ->
                    _uiState.update {
                        it.copy(
                            error = notice("Failed to delete folder", exception),
                            isLoading = false
                        )
                    }
                }
            )
        }
    }

    private fun renameFolder(folderId: Long, newName: String) {
        val account = currentAccount ?: return

        viewModelScope.launch {
            manageNewsFoldersUseCase.renameFolder(account, folderId, newName).fold(
                onSuccess = {
                    // Room Flows emit automatically after API + DB persist
                },
                onFailure = { exception ->
                    _uiState.update {
                        it.copy(error = notice("Failed to rename folder", exception))
                    }
                }
            )
        }
    }

    private fun clearError() {
        _uiState.update { it.copy(error = null, showingSavedArticles = false) }
    }

    private fun loadSettingsFromPreferences() {
        viewModelScope.launch {
            // Collect all settings from preferences and build NewsSettings
            val settings = NewsSettings(
                showThumbnails = newsPreferencesUseCase.getShowThumbnails().value,
                dimReadArticles = newsPreferencesUseCase.getDimReadArticles().value,
                hideEmptyFolders = newsPreferencesUseCase.getHideEmptyFolders().value,
                imagePosition = ImagePosition.entries.find {
                    it.name == newsPreferencesUseCase.getImagePosition().value
                } ?: ImagePosition.RIGHT,
                imageSize = ImageSize.entries.find {
                    it.name == newsPreferencesUseCase.getImageSize().value
                } ?: ImageSize.COMPACT,
                folderTapBehavior = FolderTapBehavior.entries.find {
                    it.name == newsPreferencesUseCase.getFolderTapBehavior().value
                } ?: FolderTapBehavior.ENTIRE_ROW,
                markReadOnOpen = newsPreferencesUseCase.getMarkReadOnOpen().value,
                markReadOnScroll = newsPreferencesUseCase.getMarkReadOnScroll().value,
                openInExternalBrowser = newsPreferencesUseCase.getOpenInExternalBrowser().value,
                refreshOnOpen = newsPreferencesUseCase.getRefreshOnOpen().value,
                sortOption = NewsSortOption.entries.find {
                    it.name == newsPreferencesUseCase.getSortOption().value
                } ?: NewsSortOption.NEWEST_FIRST,
                swipeLeftAction = NewsSwipeAction.entries.find {
                    it.name == newsPreferencesUseCase.getSwipeLeftAction().value
                } ?: NewsSwipeAction.STAR,
                swipeRightAction = NewsSwipeAction.entries.find {
                    it.name == newsPreferencesUseCase.getSwipeRightAction().value
                } ?: NewsSwipeAction.MARK_READ
            )
            _uiState.update { it.copy(settings = settings) }
        }
    }

    private fun updateSettings(newSettings: NewsSettings) {
        viewModelScope.launch {
            val currentSettings = _uiState.value.settings

            // Only persist changed settings
            if (newSettings.showThumbnails != currentSettings.showThumbnails) {
                newsPreferencesUseCase.setShowThumbnails(newSettings.showThumbnails)
            }
            if (newSettings.dimReadArticles != currentSettings.dimReadArticles) {
                newsPreferencesUseCase.setDimReadArticles(newSettings.dimReadArticles)
            }
            if (newSettings.hideEmptyFolders != currentSettings.hideEmptyFolders) {
                newsPreferencesUseCase.setHideEmptyFolders(newSettings.hideEmptyFolders)
            }
            if (newSettings.imagePosition != currentSettings.imagePosition) {
                newsPreferencesUseCase.setImagePosition(newSettings.imagePosition.name)
            }
            if (newSettings.imageSize != currentSettings.imageSize) {
                newsPreferencesUseCase.setImageSize(newSettings.imageSize.name)
            }
            if (newSettings.folderTapBehavior != currentSettings.folderTapBehavior) {
                newsPreferencesUseCase.setFolderTapBehavior(newSettings.folderTapBehavior.name)
            }
            if (newSettings.markReadOnOpen != currentSettings.markReadOnOpen) {
                newsPreferencesUseCase.setMarkReadOnOpen(newSettings.markReadOnOpen)
            }
            if (newSettings.markReadOnScroll != currentSettings.markReadOnScroll) {
                newsPreferencesUseCase.setMarkReadOnScroll(newSettings.markReadOnScroll)
            }
            if (newSettings.openInExternalBrowser != currentSettings.openInExternalBrowser) {
                newsPreferencesUseCase.setOpenInExternalBrowser(newSettings.openInExternalBrowser)
            }
            if (newSettings.refreshOnOpen != currentSettings.refreshOnOpen) {
                newsPreferencesUseCase.setRefreshOnOpen(newSettings.refreshOnOpen)
            }
            if (newSettings.sortOption != currentSettings.sortOption) {
                newsPreferencesUseCase.setSortOption(newSettings.sortOption.name)
            }
            if (newSettings.swipeLeftAction != currentSettings.swipeLeftAction) {
                newsPreferencesUseCase.setSwipeLeftAction(newSettings.swipeLeftAction.name)
            }
            if (newSettings.swipeRightAction != currentSettings.swipeRightAction) {
                newsPreferencesUseCase.setSwipeRightAction(newSettings.swipeRightAction.name)
            }

            // Update UI state
            _uiState.update { it.copy(settings = newSettings) }
        }
    }

    // ==================== Sync ====================

    /**
     * How many pushes are in flight right now. The silent push and the one of the button can overlap: with a boolean,
     * whichever finished first would switch the indicator off while the other is still uploading.
     *
     * It does not need to be atomic: `viewModelScope` dispatches on the main thread.
     */
    private var syncsInFlight = 0

    private fun beginSync() {
        syncsInFlight++
        _uiState.update { it.copy(isSyncing = true) }
    }

    private fun endSync() {
        syncsInFlight = (syncsInFlight - 1).coerceAtLeast(0)
        if (syncsInFlight == 0) {
            _uiState.update { it.copy(isSyncing = false) }
        }
    }

    /**
     * Manual sync triggered by the user pressing the CloudSync button.
     * Pushes all pending changes to the API.
     */
    private fun syncPendingChanges() {
        val account = currentAccount ?: return
        viewModelScope.launch {
            val startedAt = TimeSource.Monotonic.markNow()
            beginSync()
            // `finally`, because if this is cancelled or something blows up outside the `fold`, the
            // indicator would keep spinning forever.
            try {
                // `waitForInFlight`: if a background push is running, the tap waits its turn instead of
                // returning an immediate `success(0)` that uploads nothing.
                newsSyncManager.pushPendingChanges(account.id, waitForInFlight = true).fold(
                    onSuccess = { count ->
                        logger.d { "Manual sync pushed $count items" }
                        // Clear committed tracking so items won't be re-written to PENDING_READ
                        readStateDiffHolder.clearCommittedTracking()
                    },
                    onFailure = { exception ->
                        logger.w(exception) { "Manual sync failed" }
                        _uiState.update {
                            it.copy(error = "Sync failed: ${exception.message}")
                        }
                    }
                )
            } finally {
                // Pushing two or three changes takes less than the eye can register, so the indicator is kept visible
                // for at least [MIN_SYNC_FEEDBACK].
                val elapsed = startedAt.elapsedNow()
                if (elapsed < MIN_SYNC_FEEDBACK) {
                    delay(MIN_SYNC_FEEDBACK - elapsed)
                }
                endSync()
            }
        }
    }

    /**
     * Called when the News screen becomes visible again (e.g., returning from Home).
     * Since the ViewModel is a singleton, init {} only runs once. This method
     * handles the "re-entry" case: detects account changes (logout→login) and
     * reloads everything, or just pushes pending changes silently.
     */
    private fun onScreenResumed() {
        viewModelScope.launch {
            val newAccount = sessionUseCase.getCurrentSession()

            // If no session available, skip all processing — don't reset state.
            // This prevents a transient null from triggering a false "account changed"
            // that would wipe the UI and set "No active session found" error.
            if (newAccount == null) {
                logger.d { "onScreenResumed: no session available, skipping" }
                return@launch
            }

            // Unless it is loading the account that is no longer there.
            val loading = currentAccount
            if (!initialLoadComplete && (loading == null || loading.id == newAccount.id)) {
                logger.d { "Skipping onScreenResumed — initial load still in progress" }
                return@launch
            }

            // Clear stale errors (e.g. "No active session" from a previous failed load)
            if (_uiState.value.error != null) {
                logger.d { "Clearing stale error on screen resume — session now available" }
                _uiState.update { it.copy(error = null) }
            }

            val accountChanged = newAccount.id != currentAccount?.id
            // Detect logout→re-login with same user: account ID matches but Room was cleared during logout, so feeds
            // are empty and need a full reload. Otherwise the first entry after logout shows "No Feeds".
            val dataCleared = !accountChanged && currentAccount != null
                    && _uiState.value.feeds.isEmpty()

            if (accountChanged || dataCleared) {
                // Account changed OR data was wiped (logout+re-login same user) — full reload
                logger.d { "Reloading News: ${if (accountChanged) "account changed" else "data cleared (same user re-login)"}" }
                initialLoadComplete = false
                observeItemsJob?.cancel()
                _uiState.value = NewsUiState()
                currentAccount = null
                loadCurrentAccount()
                loadSettingsFromPreferences()
            } else if (_uiState.value.settings.refreshOnOpen) {
                // Refresh on open: push local changes + pull server updates
                val account = currentAccount ?: return@launch
                newsSyncManager.performFullSync(account.id).fold(
                    onSuccess = {
                        logger.d { "Refresh on open: sync complete" }
                        _uiState.update { it.copy(showingSavedArticles = false) }
                        // Completes a first sync that was cut off: the pull above skips it.
                        syncNewsUseCase.fetchOlderItems(account)
                    },
                    onFailure = { exception ->
                        logger.w(exception) { "Refresh on open: sync failed" }
                        tellSyncFailed(account, exception)
                    }
                )
            } else {
                // No refresh on open: just push pending changes silently
                pushPendingSilently()
            }
        }
    }

    private var pushPendingSoonJob: Job? = null

    /**
     * Uploads the read and starred changes of single articles, so that the web and other devices see them without
     * waiting for the next sync. It waits a little to batch them: reading down the list marks dozens in a row, and one
     * request per article is not needed.
     */
    private fun pushPendingSoon() {
        pushPendingSoonJob?.cancel()
        pushPendingSoonJob = viewModelScope.launch {
            delay(PUSH_PENDING_DEBOUNCE_MS)
            pushPendingSilently()
        }
    }

    /** Background push. It doesn't block navigation or show errors: what fails stays in Room until the next one. */
    private fun pushPendingSilently() {
        val account = currentAccount ?: return
        viewModelScope.launch {
            beginSync()
            try {
                newsSyncManager.pushPendingChanges(account.id).fold(
                    onSuccess = { count ->
                        if (count > 0) {
                            logger.d { "Silent push synced $count items" }
                            readStateDiffHolder.clearCommittedTracking()
                        }
                    },
                    onFailure = { exception ->
                        logger.w(exception) { "Silent push failed, changes remain in Room" }
                    }
                )
            } finally {
                endSync()
            }
        }
    }

    // ==================== Scroll Mark as Read ====================

    /** Marks as read the items the user has scrolled past. */
    private fun markItemsAsReadOnScroll(itemIds: List<Long>) {
        if (itemIds.isEmpty()) return

        logger.d { "Marking ${itemIds.size} items as read on scroll" }

        // After its debounce, DiffHolder calls commitReadStateToRoom(), and the Room Flow then emits the updated items.
        readStateDiffHolder.markAsRead(*itemIds.toLongArray())
    }

    /** What the [readStateDiffHolder] has gathered. The SyncManager uploads it later. */
    private suspend fun commitReadStateToRoom(readIds: Set<Long>) {
        val account = currentAccount ?: return
        manageNewsItemsUseCase.markMultipleItemsRead(account, readIds.toList()).getOrThrow()
    }

    override fun onCleared() {
        super.onCleared()
        // Force commit any pending read state changes when ViewModel is cleared
        readStateDiffHolder.dispose()
    }

    private companion object {
        /** Wait this long after the last keystroke before re-observing the
         *  items Flow. 300 ms feels responsive while collapsing fast typing
         *  into a single reload. */
        const val SEARCH_DEBOUNCE_MS = 300L

        /** See [pushPendingSoon]: groups a burst of read/starred changes into a single upload. */
        const val PUSH_PENDING_DEBOUNCE_MS = 1_500L
    }
}

/** Minimum time the spinner keeps turning, so it is visible. */
private val MIN_SYNC_FEEDBACK = 600.milliseconds
