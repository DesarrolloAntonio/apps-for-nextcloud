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
                // Qué carpetas ajenas puedo tocar de verdad. Va aquí y no en `loadFolders` porque
                // no depende del árbol: se guarda la raíz compartida y las hijas heredan.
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
                // 1b. DATA-9: y Room es también la fuente del ÁRBOL de carpetas, de forma
                //     permanente. Antes se sembraba una vez y se congelaba en cuanto navegabas
                //     dentro de una carpeta.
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
            // DATA-9: `folders` ya NO se siembra aquí — lo lleva [observeFoldersFromRoom], que se
            // queda escuchando. Lo que sí se siembra de una vez es `currentFolderChildren`, que es
            // la lista de la pantalla actual y tiene dueños distintos según el filtro.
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
     * DATA-9: el árbol de carpetas sigue a Room de forma PERMANENTE.
     *
     * Antes `uiState.folders` se sembraba una sola vez en el arranque (`firstOrNull()`) y luego solo
     * se reescribía desde `loadFolders()`, que además **solo lo toca estando en la raíz**
     * (`rootId == -1`). Dos consecuencias, las dos vistas en device:
     *
     *  - Estando dentro de una carpeta el árbol nunca se repoblaba, así que el selector de
     *    «Move to folder» —que lee justo este campo— **solo ofrecía «Root folder»**. Mover un
     *    bookmark a otra carpeta era imposible salvo a la raíz.
     *  - Sin red, la escritura optimista que el repositorio SÍ hace en Room no llegaba nunca a la
     *    pantalla: salía el snackbar de éxito, la barra lateral no cambiaba, el usuario repetía la
     *    operación y encolaba duplicados.
     *
     * Con el colector, cualquier cosa que toque Room —el refresco de red, que hace upsert, o una
     * creación/renombrado/borrado offline— se ve en el acto. `loadFolders()` deja de escribir este
     * campo: sigue existiendo para pedir la jerarquía al servidor, pero quien la pinta es Room.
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
        // QA-20, segunda parte (2026-08-20). Este sync es de CUENTA ENTERA: da igual desde qué
        // vista se pida, baja lo mismo. Cancelar el que ya estaba corriendo para empezar otro
        // idéntico no adelanta nada — y con una descarga grande y una red lenta, **nunca termina
        // ninguno**: `loadBookmarks()` se llama desde ~20 sitios y cada llamada mataba a la
        // anterior.
        //
        // Medido en el emulador: **68 peticiones a `/bookmark` y UNA sola respuesta completa**,
        // mientras `/folder` (pequeño) contestaba siempre. El usuario ve «Couldn't sync — showing
        // saved bookmarks» para siempre y su marcador recién creado no aparece.
        //
        // Así que si ya hay uno en marcha, se le deja acabar.
        if (loadBookmarksJob?.isActive == true) {
            logger.d { "Ya hay un sync completo en marcha: no se relanza" }
            return
        }
        loadBookmarksJob?.cancel()
        // QA-20 (2026-08-13): `cancel()` es necesario —protege de la race de `loadBookmarks`, que se
        // llama desde ~20 sitios— pero deja un cabo suelto: **una corrutina cancelada no ejecuta
        // ninguna de sus salidas**, y todas las salidas de aquí abajo son las que apagan
        // `isLoading`. Con la caché vacía y dos cargas pisándose, `isLoading` se quedaba en `true`
        // para siempre: spinner eterno, sin respuesta y sin excepción, porque no fallaba nada.
        //
        // Se arregla apagando el loader al COMPLETAR (pase lo que pase), no en cada `return@launch`.
        // `LAZY` + arrancar a mano garantiza que `loadBookmarksJob` ya está asignado cuando el
        // cuerpo empieza, así que la comparación de abajo es fiable.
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
            // COMMON-4: la única señal de que el recorrido llegó al FINAL es una página corta.
            // Salir por agotar `maxPages` significa que quedaban bookmarks sin descargar.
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
                    // QA 2026-08-11: guardar la caché está bien, callárselo no. El usuario acaba
                    // de tirar de la lista para refrescar y no se enteraba de que había fallado.
                    // El snackbar avisa sin quitar de en medio lo cacheado, que es justo lo que
                    // sigue queriendo ver. (Deck ya lo hacía así; News ahora lleva una banda.)
                    showSnackbar("Couldn't sync — showing saved bookmarks")
                }
                return@launch
            }

            // COMMON-4: si el bucle salió por el tope de páginas y no por una página corta, el
            // recorrido está INCOMPLETO. Podar con esa lista borraría de Room todo lo que hay más
            // allá del tope (>10k bookmarks), y sellar el hash haría que el siguiente arranque se
            // saltara la descarga por "no ha cambiado nada": la pérdida quedaría congelada.
            //
            // `pruneBookmarksNotIn` ya documenta esta precondición ("callers MUST pass the id set
            // from a full, successful paged fetch"); simplemente no se estaba comprobando.
            if (!reachedEnd) {
                logger.w {
                    "Paginado incompleto: se alcanzó el tope de $maxPages páginas. " +
                        "No se poda ni se sella el hash para no perder lo que falta por descargar."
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
        // Red de seguridad de QA-20: `invokeOnCompletion` corre SIEMPRE — final normal, error y
        // también **cancelación**, que es el caso que dejaba el spinner colgado.
        //
        // El guard importa: si a este job lo canceló otro más nuevo, mandar el estado le toca a ESE
        // (que acaba de poner `isLoading = true` a propósito). Sin el guard, el job moribundo
        // apagaría el loader de la carga que sí está en marcha.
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
                    // Las carpetas compartidas se pintan como tarjetas; la lista de marcadores se
                    // queda vacía a propósito — se entra en una carpeta para ver lo que tiene.
                    //
                    // QA-A13-10: la carga va AQUÍ, no en un `loadSharedFolders()` suelto. Suelta,
                    // corría fuera de `isLoading`, así que esta rama devolvía «lista vacía» al
                    // instante, `isLoading` pasaba a false y la pantalla enseñaba **«Nothing shared
                    // yet»** durante los ~30 s que tardaba en traerse las carpetas (medido con la
                    // cuenta B: 21 carpetas compartidas). El usuario leía que no tenía nada.
                    cargarCarpetasCompartidas(account)
                    Result.success(emptyList())
                }
                // COMMON-27: se piden SERVER_FILTER_LIMIT + 1 a propósito. Estos tres filtros los
                // calcula el servidor y no se pueden paginar como la lista principal, así que
                // había un tope duro de 100 y **nadie lo decía**: con 350 archivados veías 100 y
                // te quedabas convencido de que eso era todo. Pidiendo uno de más sabemos si hay
                // más y podemos avisar en vez de mentir por omisión.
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
                    // COMMON-27: si vino el elemento de más, hay más de los que caben.
                    val truncated = bookmarks.size > SERVER_FILTER_LIMIT
                    val shown = if (truncated) bookmarks.take(SERVER_FILTER_LIMIT) else bookmarks
                    marcadoresDeRed = shown
                    _uiState.update { it.copy(bookmarks = buscarEn(shown), isLoading = false) }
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
                // happened" (reported 2026-07-16). push() logs per-item failures but returns the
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
     * Cuenta lo que el servidor RECHAZÓ al drenar la cola.
     *
     * `push()` devuelve cuántos elementos subieron y los que fallan solo dejaban un `logger.e`. El
     * caso que lo destapó: una subcarpeta creada dentro de una carpeta compartida por otro usuario
     * — la API responde 400 «Could not find parent folder», el reintento en cada arranque nunca va
     * a funcionar, y el usuario se queda con una carpeta que solo existe en su móvil sin saberlo.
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
                        // DATA-9: el árbol de la barra lateral ya NO se escribe aquí. La respuesta
                        // de red se ha guardado en Room y [observeFoldersFromRoom] la pinta; hacerlo
                        // también desde aquí volvería a dejar `folders` congelado en cuanto se
                        // navega dentro de una carpeta (`rootId != -1`), que es el bug original.
                        val next = state
                        // `currentFolderChildren` es un campo SOBRECARGADO: bajo TRASH it
                        // holds the deleted folders and under SHARED_WITH_YOU the shared ones
                        // (see loadDeletedFolders / loadSharedFolders). Writing the LIVE
                        // hierarchy into it while one of those filters is active is how a
                        // destructive action could end up aimed at folders that were never in
                        // the trash — both "Empty trash" and the per-row "delete permanently"
                        // act on whatever this list contains. Never clobber it from here.
                        // (O5/COMMON-1, auditoría 2026-07-27.)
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
     * AND-750: saltar a una carpeta desde la BARRA LATERAL, sin apilarla en el camino de vuelta.
     *
     * [navigateToFolder] modela un descenso: empuja la carpeta actual a `folderStack` para que
     * atrás vuelva a la padre. Desde la barra lateral eso es mentira — el árbol de allí muestra
     * rutas absolutas, así que tocar una carpeta es un SALTO, no un descenso. En tablet, donde la
     * barra y la lista conviven, cambiar de carpeta A → B → C dejaba `[A, B]` apilado y el atrás
     * recorría el historial de visitas en vez de la jerarquía real. En el teléfono no se notaba:
     * allí la barra lateral es la raíz, `selectedFolder` es null y la pila ya salía vacía.
     *
     * Se deja como función aparte en lugar de un parámetro con default a propósito: los defaults de
     * Kotlin no cruzan a Obj-C, y `navigateToFolder(folder:)` lo llama Swift en tres sitios.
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
                // QA17-06-05: la selección múltiple es de la carpeta que se deja atrás. Sin limpiarla,
                // la barra seguía contando marcadores que ya no se ven —y mover o borrar en lote
                // actuaba sobre ellos— (medido en tablet, donde la barra lateral y la lista conviven).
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
                // QA17-06-05: la selección múltiple es de la vista que se deja atrás. Sin limpiarla,
                // la barra seguía contando marcadores que ya no se ven —y mover o borrar en lote
                // actuaba sobre ellos— (medido en tablet, donde la barra lateral y la lista conviven).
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
            cargarCarpetasCompartidas(account)
        }
    }

    /**
     * Trae las carpetas que otros han compartido conmigo. **Suspende**: quien la llama decide si
     * eso ocurre dentro de un `isLoading` (QA-A13-10) o en su propia corrutina.
     */
    private suspend fun cargarCarpetasCompartidas(account: NextcloudAccount) {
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
     * AND-22: en modo selección no se pueden marcar carpetas de otro.
     *
     * Una carpeta compartida CONTIGO no es tuya: el servidor rechaza borrarla o moverla. Pero el
     * modo selección dejaba marcarla igual, así que metías cinco carpetas en la selección, dabas a
     * borrar, y dos fallaban — con la mitad del lote hecho y sin manera de saber cuál era cuál. El
     * menú de la fila ya ocultaba esas acciones para las carpetas ajenas; la casilla se había
     * quedado fuera de esa regla.
     *
     * Deseleccionar SIEMPRE se permite: si algo ya está en la selección, quitarlo no puede fallar.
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
                logger.d { "Carpeta $folderId es de otro usuario y sin permiso de escritura: fuera del lote" }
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
     * ¿Se puede **gestionar** esta carpeta (renombrar, mover, borrar, compartir)?
     *
     * Ser el dueño no es la única forma. Nextcloud comparte cada carpeta con un `canWrite` propio,
     * y en la web una carpeta compartida **con escritura** se toca igual que una tuya. La app
     * comparaba `folder.userId` con el nombre de la sesión y punto, así que dejaba en *sólo
     * lectura* carpetas que el servidor sí permitía tocar. [writableSharedFolders] trae la
     * respuesta del servidor; ver [loadSharedFolderPermissions].
     *
     * `userId == null` es una carpeta propia que el servidor no anota. Y si la carpeta no aparece
     * en el árbol no se bloquea: no saber de quién es no es saber que es ajena.
     */
    private fun BookmarksUiState.canManageFolder(folderId: Int): Boolean {
        val folder = findFolder(folderId) ?: return true
        if (folder.userId == null || folder.userId == currentUserId) return true
        // El permiso se concede sobre la RAÍZ del subárbol compartido, así que para una hija hay
        // que subir. Se guarda sólo la raíz a posta: así el permiso no depende de que el árbol ya
        // estuviera cargado cuando llegó la respuesta del servidor.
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
     * Pregunta al servidor por cuáles de las carpetas compartidas CONMIGO puedo escribir.
     *
     * `GET /folder/shared` da los ids; `GET /folder/{id}/shares` da, para cada uno, la compartición
     * en la que yo soy el participante, con su `canWrite`. El permiso se hereda hacia abajo: la
     * compartición se hace sobre la raíz del subárbol; las hijas heredan al subir por el árbol
     * en [canManageFolder].
     *
     * Si esto falla se deja el conjunto como está: quedarse sin respuesta no es lo mismo que
     * recibir un «no», y bloquear por no haber podido preguntar es el fallo que se está arreglando.
     */
    private fun loadSharedFolderPermissions() {
        val account = currentAccount ?: return
        viewModelScope.launch {
            val me = _uiState.value.currentUserId ?: return@launch
            // Sólo los IDS. Pedir el detalle de cada carpeta era una petición en serie por carpeta
            // (~1,4 s en el emulador): con cinco compartidas, el menú se pasaba casi diez segundos
            // enseñando «sólo lectura» antes de corregirse. Para decidir permisos no hace falta el
            // detalle. (Medido el 2026-08-20; era por lo que fallaba el test de `canWrite`.)
            val sharedIds = getBookmarksUseCase.getSharedWithMeFolderIds(account).getOrElse {
                logger.w(it) { "No se pudieron leer las carpetas compartidas conmigo" }
                return@launch
            }
            // En PARALELO a posta. Una llamada por carpeta compartida, en serie, tardaba ~1 s
            // cada una: con cinco carpetas el menú se pasaba cinco segundos enseñando «sólo
            // lectura» antes de corregirse. Son independientes entre sí, así que no hay razón
            // para encadenarlas. (Medido en el emulador el 2026-08-20: era la razón por la que
            // el test de `canWrite` fallaba aunque el arreglo estuviera bien.)
            val writableRoots = sharedIds.map { id ->
                async {
                    val puedeEscribir = manageSharesUseCase.getFolderShares(account, id)
                        .getOrElse { emptyList() }
                        .any { it.participant == me && it.canWrite }
                    id.takeIf { puedeEscribir }
                }
            }.awaitAll().filterNotNull().toSet()

            logger.d {
                "Permisos de carpetas compartidas: yo=$me, compartidas conmigo=" +
                    "$sharedIds, con escritura=$writableRoots"
            }
            _uiState.update { it.copy(writableSharedFolders = writableRoots) }
        }
    }


    fun clearFolderSelection() {
        _uiState.update { it.copy(selectedFolders = emptySet(), isFolderSelectionMode = false) }
    }

    // COMMON-25: un lote informa de lo que FALLÓ, no sólo de lo que salió bien.
    //
    // Con `onFailure = { }` y un mensaje que sólo contaba aciertos, seleccionar cinco y que el
    // servidor rechazara dos se anunciaba como «3 borrados» — cierto y engañoso a la vez: los otros
    // dos seguían ahí y el usuario no tenía forma de saberlo. Pasa de verdad con contenido de otro
    // usuario en carpetas compartidas. Mismo formato que `moveSelectedFolders`.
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
                        logger.w(e) { "No se pudo borrar la carpeta $folderId" }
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
            // owner's tree and the server refuses to move them out (reported 2026-07-16).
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
            // Sólo -1 es la raíz («No folder»). Cualquier otro negativo es una carpeta creada sin
            // red (id temporal): antes `< 0` la tomaba por raíz y el marcador acababa fuera de la
            // carpeta (autopass 2026-10-07).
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

            // QA17-05-01: sólo viaja lo que el usuario cambió respecto a lo que el diálogo abrió.
            // Antes se mandaba TODO, con los valores de cuando se abrió el diálogo, y lo que la web
            // u otro dispositivo había escrito entretanto se perdía sin aviso (medido: cambiar el
            // título borró la descripción escrita en el servidor). El PUT de Bookmarks admite campos
            // sueltos: lo que no se manda, el servidor lo deja como está.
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
     * MUEVE un bookmark a [targetFolderId]: lo añade al destino y lo quita de sus carpetas actuales.
     *
     * COMMON-2: antes solo hacía el "añadir". En Bookmarks un marcador puede pertenecer a VARIAS
     * carpetas, así que añadir no es mover: el bookmark se quedaba también en el origen y el usuario
     * veía un duplicado, con el agravante de que la UI decía "Bookmark moved".
     *
     * El orden importa: primero añadir y solo después quitar. Si se quitase antes y fallara el
     * añadido, el bookmark se quedaría sin carpeta. Si falla el quitado, acaba en las dos —
     * molesto pero no destructivo— y se avisa.
     */
    fun moveBookmarkToFolder(bookmark: Bookmark, targetFolderId: Int) {
        val account = currentAccount ?: return
        viewModelScope.launch {
            // F13 (QA 2026-11-13): quitar un marcador de una carpeta lo deja en la PAPELERA del
            // servidor (medido: aparece en /bookmark/deleted aunque siga vivo en el destino), así que
            // cada «mover» llenaba la papelera de copias. Cambiar sus carpetas de una vez con un
            // PUT `folders` lo mueve sin entrada en la papelera. Si eso falla (p. ej. una carpeta
            // compartida que el PUT no acepta) se sigue con añadir + quitar, como antes.
            val movido = manageBookmarksUseCase.updateBookmark(account, bookmark.id, folders = listOf(targetFolderId))
            if (movido.isSuccess) {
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
     * Quita [bookmark] de todas sus carpetas menos [keepFolderId]. Devuelve cuántas fallaron.
     * La raíz (-1) también cuenta: si no, mover un bookmark de raíz a una carpeta lo dejaría
     * visible en "No folder" además de en el destino.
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
                    logger.w(e) { "No se pudo quitar el bookmark ${bookmark.id} de la carpeta $sourceId" }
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
        // KNOWN GAP — purgar un bookmark que YA está en la papelera no funciona hoy.
        //
        // `GET /bookmark/deleted` no devuelve los `folders` de un bookmark borrado, así que para
        // cualquier cosa de la papelera el bucle de arriba solo llega a probar raíz (-1), y el
        // servidor la rechaza porque el bookmark ya no está en raíz. Verificado en device
        // 2026-07-27: `DELETE /folder/-1/bookmarks/8?hardDelete=true` → 400 Bad request. Ese es el
        // motivo de que "Empty trash" purgue las carpetas y deje TODOS los bookmarks.
        //
        // Se probó `DELETE /bookmark/{id}` como último recurso (KtorBookmarksApi.kt:159, hoy sin
        // llamadores): responde **200 OK pero NO purga** — tras refrescar contra el servidor el
        // bookmark sigue en la papelera. Se revirtió a propósito: un 200 mentiroso convertiría este
        // fallo visible en un no-op silencioso y "Empty trash" diría que ha vaciado sin hacerlo.
        // Falta averiguar qué endpoint espera realmente la API (los docs no cubren la papelera).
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
     * Una sola llamada al servidor (`DELETE /folder/deleted`), que es exactamente lo que hace el
     * cliente web de Nextcloud Bookmarks en su acción `EMPTY_TRASHBIN`.
     *
     * O5/COMMON-1 (auditoría 2026-07-27) — por qué NO se itera en el cliente:
     *  1. Antes esto recorría `_uiState.value.bookmarks` y `currentFolderChildren`, dos campos
     *     sobrecargados que, según qué se hubiera cargado por última vez, podían contener
     *     elementos VIVOS: "vaciar la papelera" llegaba a **destruir carpetas que nunca estuvieron
     *     borradas**. Delegando en el servidor, el cliente ya no elige el objetivo y esa clase de
     *     fallo desaparece entera.
     *  2. Cierra el truncado histórico (P1-45): se vacía la papelera COMPLETA, no solo lo que la UI
     *     tuviera cargado.
     *  3. El purgado item a item de un bookmark en papelera **no funciona**: `GET /bookmark/deleted`
     *     no devuelve sus `folders`, así que `DELETE /folder/{id}/bookmarks/{id}?hardDelete=true`
     *     no tiene padre válido al que apuntar y el servidor responde 400 (verificado en device
     *     2026-07-27; ver el KNOWN GAP en [tryHardDeleteBookmark]).
     *
     * No pasa por [scheduleTrashRefresh]: la llamada ya ha terminado, así que el refresco es
     * inmediato en vez de esperar al debounce.
     */
    fun emptyTrash() {
        val account = currentAccount ?: return
        // Cancel any pending debounced refresh — the explicit refresh below supersedes it.
        trashRefreshJob?.cancel()
        viewModelScope.launch {
            val error = manageBookmarksUseCase.emptyTrash(account)
                .onFailure { logger.w(it) { "emptyTrash failed" } }
                .exceptionOrNull()
            // Refresca en ambos casos: si el servidor falló a medias, la UI debe reflejar lo que
            // realmente quedó en la papelera, no lo que había antes de intentarlo.
            loadBookmarks()
            loadDeletedFolders()
            loadFolders()

            if (error != null) {
                // Que termine antes la recarga: sin red falla también y su «Couldn't sync —
                // showing saved bookmarks» llegaba DESPUÉS y tapaba este aviso (autopass 2026-10-07).
                loadBookmarksJob?.join()
                showSnackbar("Failed to empty trash: ${error.message}")
                return@launch
            }

            // NO dar por bueno el 200: verificar que la papelera quedó vacía DE VERDAD.
            //
            // Verificado contra un NAS real el 2026-07-27: `DELETE /folder/deleted` responde
            // 200 OK y **no purga nada** — los items siguen ahí al releer. Lo mismo con
            // `DELETE /bookmark/{id}` y con el propio botón "Vaciar la papelera" de la web de
            // Nextcloud, así que es una limitación del servidor, no del cliente (el aviso de la
            // web dice que el borrado real ocurre "después de dos meses", vía cron).
            //
            // Sin esta comprobación la app diría "Trash emptied" y el usuario volvería a ver
            // todo intacto al refrescar, que es exactamente la confusión que provoca la web.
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
            // Los filtros que vienen de red (Trash, Duplicated, Broken links, Shared with you,
            // Archived, Untagged) **sí** enseñan el buscador —comprobado en el teléfono el
            // 2026-09-02, escribiendo dentro de *Trash*—, y hasta ahora escribir en él no hacía
            // absolutamente nada: `applyBookmarksFilter` se auto-descarta para ellos. Un control a
            // la vista que no responde es peor que no tenerlo. Se filtra sobre lo ya descargado.
            _uiState.update { it.copy(bookmarks = buscarEn(marcadoresDeRed)) }
        }
    }

    /**
     * La lista que trajo el servidor para un filtro de red, sin el término de búsqueda aplicado.
     *
     * Hace falta guardarla aparte porque `uiState.bookmarks` ES la lista ya filtrada: sin el
     * original, borrar una letra del buscador no podría devolver los que había quitado.
     */
    private var marcadoresDeRed: List<Bookmark> = emptyList()

    /** El mismo criterio que la búsqueda local de [applyBookmarksFilter]: título o URL. */
    private fun buscarEn(lista: List<Bookmark>): List<Bookmark> {
        val query = _uiState.value.searchQuery
        if (query.isBlank()) return lista
        return lista.filter {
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
     * Entrar en UNA etiqueta desde la barra lateral: **sustituye** la selección, no la acumula.
     *
     * La fila de la barra lateral llamaba a [toggleTag] y navegaba, y como `toggleTag` es un toggle
     * sobre un `Set` que nadie limpia, entrar en cuatro etiquetas seguidas dejaba las cuatro
     * encendidas y filtrando a la vez (reportado con captura el 2026-08-10). Los **chips** de
     * dentro de la lista sí son multi-selección de verdad y siguen usando [toggleTag].
     *
     * Limpia el contexto de carpeta por el mismo motivo que [selectFilter]: al entrar por una
     * etiqueta no se está dentro de ninguna carpeta.
     */
    fun selectTag(tag: String) {
        _uiState.update {
            it.copy(
                selectedTags = setOf(tag),
                selectedFolder = null,
                folderStack = emptyList(),
                // QA17-06-05: la selección múltiple es de la vista que se deja atrás. Sin limpiarla,
                // la barra seguía contando marcadores que ya no se ven —y mover o borrar en lote
                // actuaba sobre ellos— (medido en tablet, donde la barra lateral y la lista conviven).
                selectedBookmarks = emptySet(),
                isBulkMode = false,
                // Vuelta a ALL, igual que [navigateToFolder]. Sin esto, tocar una etiqueta estando
                // en «Trash» o «Archived» dejaba el filtro puesto y la etiqueta se aplicaba ENCIMA:
                // salían los borrados de esa etiqueta, y en iOS ni se veía qué pasaba porque los
                // chips sólo se pintan con el filtro en ALL. Un filtro invisible es peor que uno
                // molesto.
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
                // QA17-06-05: la selección múltiple es de la vista que se deja atrás. Sin limpiarla,
                // la barra seguía contando marcadores que ya no se ven —y mover o borrar en lote
                // actuaba sobre ellos— (medido en tablet, donde la barra lateral y la lista conviven).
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
            // COMMON-25: ver la nota en `deleteSelectedFolders`.
            var successCount = 0
            var lastError: String? = null
            selected.forEach { bookmarkId ->
                manageBookmarksUseCase.deleteBookmark(account, bookmarkId).fold(
                    onSuccess = { successCount++ },
                    onFailure = { e ->
                        lastError = e.message
                        logger.w(e) { "No se pudo borrar el bookmark $bookmarkId" }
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

    /** Versión masiva de [moveBookmarkToFolder]. Mismas reglas: añadir primero, quitar después. */
    fun moveSelectedToFolder(targetFolderId: Int) {
        val account = currentAccount ?: return
        val selected = _uiState.value.selectedBookmarks.toList()
        // Se necesita el bookmark completo, no solo el id: sus `folders` son el origen del que hay
        // que sacarlo. Los que no estén en el estado se omiten en vez de moverse a medias.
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
                    // COMMON-2: antes esto era `onFailure = { }` y el mensaje decía siempre
                    // "N bookmarks moved" contando solo los éxitos, así que un fallo total se
                    // anunciaba como "0 bookmarks moved" y pasaba por normal.
                    onFailure = { e ->
                        failed++
                        logger.w(e) { "No se pudo mover el bookmark $bookmarkId" }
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
            // COMMON-25: ver la nota en `deleteSelectedFolders`.
            var successCount = 0
            var lastError: String? = null
            selected.forEach { bookmarkId ->
                manageTagsUseCase.addTagsToBookmark(account, bookmarkId, tags).fold(
                    onSuccess = { successCount++ },
                    onFailure = { e ->
                        lastError = e.message
                        logger.w(e) { "No se pudieron añadir las etiquetas al bookmark $bookmarkId" }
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
         * COMMON-27: cuántos se enseñan en los filtros que calcula el servidor (Archived,
         * Duplicated, Broken links). No se pueden paginar como la lista principal, así que hay un
         * tope — pero cuando se alcanza, se dice.
         */
        private const val SERVER_FILTER_LIMIT = 100

        /** La carpeta raíz de Bookmarks («No folder»). Los ids temporales son otros negativos. */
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
