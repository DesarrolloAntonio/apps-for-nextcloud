package com.desarrollodroide.nextcloudapps.feature.news.viewmodel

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
import com.desarrollodroide.nextcloudapps.feature.news.data.CommitResult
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

    /** Prevents repeated auto-selection after the first successful attempt.
     *  Reset on account change / data wipe to allow re-selection. */
    private var hasAutoSelected = false

    /**
     * DiffHolder for managing read state changes with debounced Room persistence.
     * Provides immediate UI updates and batched Room writes (which then trigger Flow emissions).
     * Since Room writes never fail (unlike API calls), onRevertUi is a no-op.
     */
    private val readStateDiffHolder = NewsReadStateDiffHolder(
        applicationScope = viewModelScope,
        ioDispatcher = Dispatchers.Default,
        onCommitToApi = { readIds, unreadIds -> commitReadStateToRoom(readIds, unreadIds) },
        onRevertUi = { _, _ -> /* Room writes don't fail — no revert needed */ }
    )

    init {
        loadCurrentAccount()
        loadSettingsFromPreferences()
        observeSessionChanges()
    }

    /**
     * The ViewModel is a singleton (see NewsFeatureModule). Without this observer,
     * the DiffHolder's _committedReadIds/_committedUnreadIds survive logout and
     * silently swallow future scroll-mark-as-read events whose item IDs reappear
     * (same Nextcloud account → same item IDs after re-sync).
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
        viewModelScope.launch {
            currentAccount = sessionUseCase.getCurrentSession()
            currentAccount?.let { account ->
                // Clear any stale error from previous failed attempts
                _uiState.update { it.copy(error = null) }

                // Start observing Room Flows immediately (show cached data)
                loadData()

                // Sync in background (isLoading is already true from default state)
                newsSyncManager.performFullSync(account.id).fold(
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
                                            error = aviso("Failed to sync", exception),
                                            isLoading = false,
                                            initialSyncProgress = null
                                        )
                                    }
                                }
                            )
                        } else {
                            autoSelectFirstUnreadFeed()
                            _uiState.update { it.copy(isLoading = false) }
                            // QA17-02-06: si la primera sincronización se cortó, aquí se completa
                            // (de fondo: hay datos en pantalla).
                            viewModelScope.launch { syncNewsUseCase.fetchOlderItems(account) }
                        }
                    },
                    onFailure = { exception ->
                        // Delta sync failed (probably network) — UI still shows cached data
                        logger.w(exception) { "Background sync failed, showing cached data" }
                        autoSelectFirstUnreadFeed()
                        _uiState.update { it.copy(isLoading = false) }
                    }
                )
            } ?: run {
                _uiState.update { it.copy(error = "No active session found", isLoading = false) }
            }
            initialLoadComplete = true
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
            is NewsUiAction.ClearSelection -> clearSelection()
            is NewsUiAction.UpdateSettings -> updateSettings(action.settings)
            is NewsUiAction.MarkItemsAsReadOnScroll -> markItemsAsReadOnScroll(action.itemIds)
            is NewsUiAction.SyncPendingChanges -> syncPendingChanges()
            is NewsUiAction.OnScreenResumed -> onScreenResumed()
        }
    }

    private fun loadData() {
        observeFolders()
        observeFeeds()
        observeStarredCount()
        observePendingSyncCount()
    }

    /**
     * Finds and selects the first feed with unread articles.
     * Priority: feeds inside folders (by folder order, then feed order), then feeds without folder.
     * Only acts if nothing is currently selected.
     */
    fun autoSelectFirstUnreadFeed(): NewsFeed? {
        val state = _uiState.value
        // Don't override an existing selection
        if (state.selectedFeed != null || state.selectedFolder != null) {
            logger.d { "autoSelectFirstUnreadFeed: skipping — already selected feed=${state.selectedFeed?.title} folder=${state.selectedFolder?.name}" }
            return state.selectedFeed
        }

        val folders = state.folders
        val feeds = state.feeds
        logger.d { "autoSelectFirstUnreadFeed: ${folders.size} folders, ${feeds.size} feeds" }

        // Mark as attempted once feeds are available (even if none have unread)
        if (feeds.isNotEmpty()) {
            hasAutoSelected = true
        }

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
            // Clear sticky IDs on refresh so marked items disappear
            //
            // Y con el filtro «sin leer» hay que soltar además los artículos repuestos: lo que se
            // acaba de leer se mantiene en pantalla a partir de la lista anterior (ver
            // `observeItems`), así que vaciar sólo el sticky los dejaría ahí para siempre.
            //
            // Se filtran, NO se vacía la lista: Room sólo reemite si algo cambia en la tabla, así
            // que un refresh que no trae nada nuevo dejaría la pantalla en blanco hasta el
            // siguiente cambio.
            _uiState.update {
                it.copy(
                    isRefreshing = true,
                    error = null,
                    items = if (it.currentFilter == NewsFilter.UNREAD) {
                        it.items.filter { item -> item.unread }
                    } else {
                        it.items
                    },
                    stickyUnreadIds = emptySet(),
                    stickyStarredIds = emptySet()
                )
            }

            // Reset DiffHolder tracking on refresh — full sync will reconcile state
            readStateDiffHolder.clearDiffs()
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
                                        error = aviso("Failed to sync", exception),
                                        isRefreshing = false,
                                        initialSyncProgress = null
                                    )
                                }
                            }
                        )
                    } else {
                        // QA17-02-06: completa una primera sincronización cortada; el spinner
                        // del pull la cubre.
                        syncNewsUseCase.fetchOlderItems(account)
                        _uiState.update { it.copy(isRefreshing = false) }
                    }
                },
                onFailure = { exception ->
                    _uiState.update {
                        it.copy(
                            error = aviso("Failed to sync", exception),
                            isRefreshing = false
                        )
                    }
                }
            )
        }
    }

    private fun observeFolders() {
        val account = currentAccount ?: return

        manageNewsFoldersUseCase.observeFolders(account)
            .onEach { folders ->
                _uiState.update { it.copy(folders = folders) }
            }
            .launchIn(viewModelScope)
    }

    private fun observeFeeds() {
        val account = currentAccount ?: return

        manageNewsFeedsUseCase.observeFeeds(account)
            .onEach { feeds ->
                val totalUnread = feeds.sumOf { it.unreadCount }
                _uiState.update {
                    it.copy(
                        feeds = feeds,
                        totalUnreadCount = totalUnread
                    )
                }
                // Note: auto-selection is deferred until sync completes
                // to avoid selecting a feed with stale unread counts from cache.
            }
            .launchIn(viewModelScope)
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
            // Search: load all items (paginate in future iteration)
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
            // La consulta devuelve SÓLO lo no leído, así que al marcar un artículo como leído el
            // Flow reemite sin él y la lista encoge bajo el dedo (iPad, filtro «solo sin leer»: al
            // volver del detalle el scroll se iba al principio). Eso se arregla más abajo,
            // reponiendo en memoria lo que acaba de desaparecer, y NO cargándolo todo como hace
            // STARRED: en la cuenta de Antonio son 9.470 artículos con 50 MB de `body` frente a los
            // 4.337 sin leer, y este es el filtro que más se usa.
            currentFilter == NewsFilter.UNREAD -> getNewsItemsUseCase.observeUnreadItems(account)
            // Load all items and filter in memory so unstarred items remain visible via stickyStarredIds
            currentFilter == NewsFilter.STARRED -> getNewsItemsUseCase.observeItems(account)
            // QA-A4-05: sin feed ni carpeta, el filtro «All» caía en el `else` de abajo y **vaciaba
            // la lista**: la pantalla decía «No articles yet» con «2001 unread» en la cabecera
            // (medido en el emulador el 2026-09-12). Es el filtro de la vista global, no una
            // ausencia de filtro: se carga la cuenta entera, igual que STARRED.
            currentFilter == NewsFilter.ALL && _uiState.value.articlesPaneVisible ->
                getNewsItemsUseCase.observeItems(account)
            // Sin selección y sin filtro → sólo la lista de feeds, no hacen falta artículos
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
                    // Lo que estaba en pantalla y ya no llega es que se acaba de leer: se repone,
                    // marcado como leído, para que la lista no encoja bajo el dedo mientras lees.
                    //
                    // El `sticky` de `updateFilter` no cubría esto: se siembra de los items YA
                    // cargados, y entrando por el filtro rápido no hay ninguno (sin feed ni carpeta
                    // el `else` de arriba deja `items` vacío), así que quedaba vacío. Y aunque no lo
                    // estuviera, filtrar no sirve de nada cuando el artículo ni siquiera llega
                    // desde Room.
                    //
                    // Desaparecen de verdad al cambiar de filtro, de feed o al refrescar, que es
                    // cuando `items` se vacía y esta reposición no tiene de dónde tirar.
                    NewsFilter.UNREAD -> {
                        val llegan = items.mapTo(HashSet()) { it.id }
                        val reciénLeídos = state.items
                            .filter { it.id !in llegan }
                            .map { it.copy(unread = false) }
                        (items + reciénLeídos).sortedByDescending { it.pubDate ?: 0L }
                    }
                    NewsFilter.STARRED -> items.filter {
                        it.starred || state.stickyStarredIds.contains(it.id)
                    }
                }
                val filteredItems = filterItems(filteredByType)

                // Calculate search result counts when searching
                val isSearching = searchQuery.isNotBlank()
                val searchResultCountByFeed = if (isSearching) {
                    filteredItems.groupBy { it.feedId }.mapValues { it.value.size }
                } else {
                    emptyMap()
                }
                val searchResultTotalCount = if (isSearching) filteredItems.size else 0
                val searchResultUnreadCount = if (isSearching) filteredItems.count { it.unread } else 0
                val searchResultStarredCount = if (isSearching) filteredItems.count { it.starred } else 0

                // Keep selectedItem in sync with latest data from Room.
                //
                // QA17-02-03: las listas de toda la cuenta (Starred, Unread, All, búsqueda) traen el
                // cuerpo cortado a 500 caracteres. Si el artículo abierto ya tiene el cuerpo entero
                // (`selectItem` lo completa), de la fila sólo se toma lo que cambia —leído, estrella—:
                // antes la fila cortada lo pisaba y el artículo se quedaba en tres líneas.
                val updatedSelectedItem = state.selectedItem?.let { selected ->
                    val fila = items.find { it.id == selected.id } ?: return@let selected
                    if ((fila.body?.length ?: 0) < (selected.body?.length ?: 0)) fila.copy(body = selected.body) else fila
                }

                _uiState.update {
                    it.copy(
                        items = filteredItems,
                        selectedItem = updatedSelectedItem,
                        searchResultCountByFeed = searchResultCountByFeed,
                        searchResultTotalCount = searchResultTotalCount,
                        searchResultUnreadCount = searchResultUnreadCount,
                        searchResultStarredCount = searchResultStarredCount
                    )
                }
            }
            .launchIn(viewModelScope)
    }

    private fun filterItems(items: List<NewsItem>): List<NewsItem> {
        val searchQuery = _uiState.value.searchQuery
        return if (searchQuery.isBlank()) {
            items
        } else {
            // NOTE: searching `body` was causing OutOfMemoryError. Article
            // bodies can be huge HTML blobs (5-50 KB each). With thousands of
            // items, lowercasing every body on every keystroke duplicates a
            // few hundred MB of strings — game over. Title + author covers
            // the common case; for body search we'll move to a DB-side
            // LIKE/FTS query in the repository.
            //
            // Using `contains(..., ignoreCase = true)` avoids creating a
            // lowercase copy per field per item.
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
                stickyUnreadIds = emptySet(),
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
                stickyUnreadIds = emptySet(),
                stickyStarredIds = emptySet()
            )
        }
        observeItems()
        pushPendingSilently()
    }

    private fun selectItem(item: NewsItem) {
        // Se pinta ya con lo que trae la lista —el título y la vista previa son correctos— y se
        // completa con el cuerpo entero en cuanto Room lo devuelve (QA-A13-04): las listas de toda
        // la cuenta traen el cuerpo recortado para no cargar ~50 MB de texto que nadie lee.
        _uiState.update { it.copy(selectedItem = item) }
        viewModelScope.launch {
            val account = sessionUseCase.getCurrentSession() ?: return@launch
            val completo = getNewsItemsUseCase.getFullItem(account, item.id) ?: return@launch
            _uiState.update { estado ->
                if (estado.selectedItem?.id == item.id) estado.copy(selectedItem = completo) else estado
            }
        }
        // Mark as read on open unless the user disabled it in News settings.
        // Read from the preference flow (not uiState.settings, which is only
        // refreshed when the settings sheet loads).
        if (item.unread && newsPreferencesUseCase.getMarkReadOnOpen().value) {
            toggleItemRead(item.id, false)
        }
    }

    private fun clearSelection() {
        _uiState.update {
            it.copy(
                selectedFeed = null,
                selectedFolder = null,
                selectedItem = null
            )
        }
        observeItems()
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
                        it.copy(error = aviso("Failed to update item", exception))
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

        // La estrella se pinta ya, sin esperar a Room. Desde Unread, el artículo abierto se marca
        // leído y sale de la consulta, así que Room no vuelve a emitirlo y `selectedItem` se quedaba
        // con la estrella vieja: el icono no cambiaba y cada toque volvía a mandar «destacar»
        // (prueba interna de Play, 2026-11-11).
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
                        it.copy(error = aviso("Failed to update item", exception))
                    }
                }
            )
        }
    }

    private fun setStarredLocally(itemId: Long, starred: Boolean) {
        _uiState.update { estado ->
            estado.copy(
                selectedItem = estado.selectedItem?.let { if (it.id == itemId) it.copy(starred = starred) else it },
                items = estado.items.map { if (it.id == itemId) it.copy(starred = starred) else it }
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
                        it.copy(error = aviso("Failed to mark all as read", exception))
                    }
                }
            )
        }
    }

    /**
     * Un aviso sin el prefijo repetido (QA-A13-03).
     *
     * La capa de red ya dice «Failed to create feed: 404 Not Found» y aquí se volvía a anteponer lo
     * mismo: en pantalla salía **«Failed to create feed: Failed to create feed: 404 Not Found»**.
     */
    private fun aviso(queFallo: String, error: Throwable): String {
        val detalle = error.message?.takeIf { it.isNotBlank() } ?: return queFallo
        return if (detalle.startsWith(queFallo, ignoreCase = true)) detalle else "$queFallo: $detalle"
    }

    private fun setArticlesPaneVisible(visible: Boolean) {
        if (_uiState.value.articlesPaneVisible == visible) return
        _uiState.update { it.copy(articlesPaneVisible = visible) }
        // Con «All» el observador depende de esto: al abrir la lista hay que empezar a mirar, y al
        // cerrarla, dejar de cargar la cuenta entera.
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
                        it.copy(error = aviso("Failed to mark as read", exception))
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
                        it.copy(error = aviso("Failed to mark feed as read", exception))
                    }
                }
            )
        }
    }

    /**
     * IOS-9: marcar leída UNA carpeta. La cadena `markFolderRead` estaba completa de la API al
     * repositorio (`NewsRepositoryImpl:393`) y no la llamaba nadie: las dos plataformas caían en
     * `markAllRead`, que corta por id sobre toda la cuenta. Pulsar «mark all as read» dentro de una
     * carpeta dejaba leída la cuenta entera, sin deshacer.
     */
    private fun markFolderRead(folderId: Long, newestItemId: Long) {
        val account = currentAccount ?: return

        viewModelScope.launch {
            manageNewsFoldersUseCase.markFolderRead(account, folderId, newestItemId).fold(
                onSuccess = { pushPendingSilently() },
                onFailure = { exception ->
                    _uiState.update {
                        it.copy(error = aviso("Failed to mark folder as read", exception))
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
        val newStickyUnreadIds = when (filter) {
            NewsFilter.UNREAD -> currentItems.filter { it.unread }.map { it.id }.toSet()
            else -> emptySet()
        }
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
                // Se empieza limpio, como en selectFeed/selectFolder: si no, los artículos repuestos
                // por el filtro «sin leer» sobrevivirían al cambio de filtro.
                items = emptyList(),
                stickyUnreadIds = newStickyUnreadIds,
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
                    // Room Flows emit automatically after API + DB persist
                    _uiState.update { it.copy(isLoading = false) }
                },
                onFailure = { exception ->
                    _uiState.update {
                        it.copy(
                            error = aviso("Failed to create feed", exception),
                            isLoading = false
                        )
                    }
                }
            )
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
                            error = aviso("Failed to delete feed", exception),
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
                        it.copy(error = aviso("Failed to rename feed", exception))
                    }
                }
            )
        }
    }

    /**
     * Mueve un feed a otra carpeta (o lo saca a la raíz con `folderId = null`).
     *
     * La ruta existía entera —API, repositorio y caso de uso— y **no la llamaba nadie**: no había
     * ni acción ni UI. Sin ella, un feed metido en la carpeta equivocada al darlo de alta se
     * quedaba ahí para siempre desde la app.
     */
    private fun moveFeed(feedId: Long, folderId: Long?) {
        val account = currentAccount ?: return

        viewModelScope.launch {
            manageNewsFeedsUseCase.moveFeed(account, feedId, folderId).fold(
                onSuccess = {
                    // Los Flow de Room reemiten solos tras persistir.
                },
                onFailure = { exception ->
                    _uiState.update {
                        it.copy(error = aviso("Failed to move feed", exception))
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
                            error = aviso("Failed to create folder", exception),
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
                            error = aviso("Failed to delete folder", exception),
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
                        it.copy(error = aviso("Failed to rename folder", exception))
                    }
                }
            )
        }
    }

    private fun clearError() {
        _uiState.update { it.copy(error = null) }
    }

    private fun loadSettingsFromPreferences() {
        viewModelScope.launch {
            // Collect all settings from preferences and build NewsSettings
            val settings = NewsSettings(
                showThumbnails = newsPreferencesUseCase.getShowThumbnails().value,
                dimReadArticles = newsPreferencesUseCase.getDimReadArticles().value,
                // COMMON-31: faltaba aquí y en updateSettings, así que el interruptor funcionaba
                // hasta que cerrabas la app y volvía solo a su sitio.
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
                sortNewestFirst = newsPreferencesUseCase.getSortNewestFirst().value,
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
            if (newSettings.sortNewestFirst != currentSettings.sortNewestFirst) {
                newsPreferencesUseCase.setSortNewestFirst(newSettings.sortNewestFirst)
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

    // ==================== Counts ====================

    /**
     * Observe total starred count via SQL COUNT(*) — no items loaded into memory.
     */
    private fun observeStarredCount() {
        val account = currentAccount ?: return
        getNewsItemsUseCase.observeStarredCount(account)
            .onEach { count ->
                _uiState.update { it.copy(totalStarredCount = count) }
            }
            .launchIn(viewModelScope)
    }

    // ==================== Sync ====================

    /**
     * Observe pending sync count from Room to show badge in UI.
     */
    private fun observePendingSyncCount() {
        val account = currentAccount ?: return
        newsSyncManager.observePendingSyncCount(account.id)
            .onEach { count ->
                _uiState.update { it.copy(pendingSyncCount = count) }
            }
            .launchIn(viewModelScope)
    }

    /**
     * Cuántos pushes hay en vuelo ahora mismo.
     *
     * AND-727: `isSyncing` era un booleano que escribían **dos caminos independientes** —el push
     * silencioso de cambiar de feed y el botón—, y el segundo en terminar lo apagaba aunque el
     * primero siguiera subiendo. Cambiar de feed a mitad de una sincronización dejaba justo eso: la
     * rueda parada, la cola llena y el botón ahí plantado. Con un contador, el indicador se apaga
     * cuando no queda **ninguno** en vuelo.
     *
     * No hace falta que sea atómico: `viewModelScope` despacha en el hilo principal, así que estas
     * dos líneas nunca se solapan.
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
            // El `finally` no es adorno: si esto se cancela (salir de la pantalla a mitad) o algo
            // revienta fuera del `fold`, el indicador se quedaba girando para siempre.
            try {
                // AND-727: `waitForInFlight` — si hay un push de fondo corriendo, el toque espera
                // su turno en vez de volver con un `success(0)` inmediato que no sube nada.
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
                // AND-759: empujar dos o tres cambios tarda menos de lo que el ojo registra, así
                // que el indicador aparecía y desaparecía en el mismo parpadeo — de ahí el «no
                // parece que se anime al pulsar». Se le deja un mínimo visible: si ha ido rápido,
                // se completa hasta [MIN_SYNC_FEEDBACK]. No retrasa nada real, sólo el momento en
                // que la rueda deja de girar.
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
        if (!initialLoadComplete) {
            logger.d { "Skipping onScreenResumed — initial load still in progress" }
            return
        }

        viewModelScope.launch {
            val newAccount = sessionUseCase.getCurrentSession()

            // If no session available, skip all processing — don't reset state.
            // This prevents a transient null from triggering a false "account changed"
            // that would wipe the UI and set "No active session found" error.
            if (newAccount == null) {
                logger.d { "onScreenResumed: no session available, skipping" }
                return@launch
            }

            // Clear stale errors (e.g. "No active session" from a previous failed load)
            if (_uiState.value.error != null) {
                logger.d { "Clearing stale error on screen resume — session now available" }
                _uiState.update { it.copy(error = null) }
            }

            val accountChanged = newAccount.id != currentAccount?.id
            // Detect logout→re-login with same user: account ID matches but Room was
            // cleared during logout, so feeds are empty and need a full reload.
            // No throttle here — if feeds are empty we always need to reload,
            // otherwise the first entry after logout shows "No Feeds".
            val dataCleared = !accountChanged && currentAccount != null
                    && _uiState.value.feeds.isEmpty()

            if (accountChanged || dataCleared) {
                // Account changed OR data was wiped (logout+re-login same user) — full reload
                logger.d { "Reloading News: ${if (accountChanged) "account changed" else "data cleared (same user re-login)"}" }
                initialLoadComplete = false
                hasAutoSelected = false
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
                    },
                    onFailure = { exception ->
                        logger.w(exception) { "Refresh on open: sync failed" }
                    }
                )
            } else {
                // No refresh on open: just push pending changes silently
                pushPendingSilently()
            }
        }
    }

    /**
     * Silent background push when changing feed/folder.
     * Fires and forgets — doesn't block navigation or show errors.
     */
    private var pushPendingSoonJob: Job? = null

    /**
     * F4 (QA 2026-11-13): leído y destacado de UN artículo se quedaban sólo en Room hasta la
     * siguiente sincronización — en otro dispositivo, o en la web, la estrella no aparecía (medido:
     * más de 30 s en Android e iOS, hasta tirar de «refrescar»). El resto de acciones de News ya
     * subían al momento. Se espera un poco y se agrupa: leer bajando por la lista marca decenas
     * seguidas y no hace falta una petición por artículo.
     */
    private fun pushPendingSoon() {
        pushPendingSoonJob?.cancel()
        pushPendingSoonJob = viewModelScope.launch {
            delay(PUSH_PENDING_DEBOUNCE_MS)
            pushPendingSilently()
        }
    }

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

    /**
     * Handle scroll-based marking of items as read.
     * DiffHolder provides immediate visual feedback via diffMap.
     * After debounce, commits to Room (PENDING_READ) which triggers Flow emission.
     */
    private fun markItemsAsReadOnScroll(itemIds: List<Long>) {
        if (itemIds.isEmpty()) return

        logger.d { "Marking ${itemIds.size} items as read on scroll" }

        // Update diffMap immediately — provides instant visual feedback in UI
        // After debounce, DiffHolder calls commitReadStateToRoom() which writes to Room
        // Room Flow then emits updated items → UI refreshes automatically
        readStateDiffHolder.markAsRead(*itemIds.toLongArray())
    }

    /**
     * Callback invoked by DiffHolder after debounce to commit changes to Room.
     * Room writes are local and don't fail, so all items succeed.
     * The SyncManager will push these changes to the API later.
     */
    private suspend fun commitReadStateToRoom(readIds: Set<Long>, unreadIds: Set<Long>): CommitResult {
        val account = currentAccount ?: return CommitResult(
            successfulReadIds = readIds,
            successfulUnreadIds = unreadIds
        )

        logger.d { "Committing read state to Room - Read: ${readIds.size}, Unread: ${unreadIds.size}" }

        // Write to Room (sets syncStatus=PENDING_READ/PENDING_UNREAD)
        // These are local operations that don't fail
        if (readIds.isNotEmpty()) {
            manageNewsItemsUseCase.markMultipleItemsRead(account, readIds.toList())
        }
        if (unreadIds.isNotEmpty()) {
            manageNewsItemsUseCase.markMultipleItemsUnread(account, unreadIds.toList())
        }

        // Room Flows emit automatically — UI updates reactively

        return CommitResult(
            successfulReadIds = readIds,
            successfulUnreadIds = unreadIds
        )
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

        /** Ver [pushPendingSoon]: agrupa una ráfaga de leídos/destacados en una sola subida. */
        const val PUSH_PENDING_DEBOUNCE_MS = 1_500L
    }
}

/** AND-759: lo que dura como mínimo la rueda girando, para que dé tiempo a verla. */
private val MIN_SYNC_FEEDBACK = 600.milliseconds
