package com.desarrollodroide.nextcloudapps.feature.notes.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.desarrollodroide.nextcloudapps.model.notes.Note
import com.desarrollodroide.nextcloudapps.model.notes.NotesListStyle
import com.desarrollodroide.nextcloudapps.network.ktor.HttpException
import com.desarrollodroide.nextcloudapps.data.repository.nextcloud.SettingsRepository
import com.desarrollodroide.nextcloudapps.domain.usecase.notes.GetNotesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.notes.ManageNotesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.notes.ResolveNoteConflictUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.notes.SyncNotesUseCase
import com.desarrollodroide.nextcloudapps.domain.usecase.nextcloud.SessionUseCase
import com.desarrollodroide.nextcloudapps.feature.notes.ui.models.NoteSortBy
import com.desarrollodroide.nextcloudapps.feature.notes.ui.models.NoteViewMode
import com.desarrollodroide.nextcloudapps.feature.notes.ui.models.NotesUiState
import com.desarrollodroide.nextcloudapps.model.NextcloudAccount
import com.desarrollodroide.nextcloudapps.model.notes.NoteConflictResolution
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class NotesViewModel(
    private val getNotesUseCase: GetNotesUseCase,
    private val manageNotesUseCase: ManageNotesUseCase,
    private val syncNotesUseCase: SyncNotesUseCase,
    private val resolveNoteConflictUseCase: ResolveNoteConflictUseCase,
    private val sessionUseCase: SessionUseCase,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    private val logger = Logger.withTag("NotesViewModel")

    /** Serializa las operaciones del editor: guardar, autoguardar y cambiar de nota. */
    private val editorMutex = Mutex()

    /** Autoguardado por inactividad (COMMON-5). Se reprograma con cada tecla. */
    private var autosaveJob: Job? = null

    /**
     * El estilo de lista se siembra **de entrada**, no se espera a que emita el flujo.
     *
     * `getNotesListStyle()` es un `StateFlow` que ya nace con el valor leído del disco, así que
     * `.value` es correcto desde el primer instante. Arrancar en el `COMPACT` por defecto y dejar
     * que el colector lo corrigiera un fotograma después tenía un efecto muy visible en el iPhone:
     * quien tuviera guardado *Sidebar* veía **primero la pantalla Compact** y acto seguido el
     * cambio a Sidebar. Como cada estilo tiene su propia barra de botones, la barra de navegación
     * animaba el cambio de ancho — se estiraba y se encogía al entrar en la sección. Notes era la
     * única que lo hacía porque es la única cuya vista raíz la elige un ajuste persistido.
     */
    private val _uiState = MutableStateFlow(
        NotesUiState(listStyle = settingsRepository.getNotesListStyle().value)
    )
    val uiState: StateFlow<NotesUiState> = _uiState.asStateFlow()

    private var currentAccount: NextcloudAccount? = null
    private var loadNotesJob: Job? = null
    private var observeJob: Job? = null
    private var pendingCountJob: Job? = null
    private var pendingIdsJob: Job? = null
    private var conflictsJob: Job? = null

    /**
     * Lo que el editor tenía AL ABRIRSE (título, contenido, categoría).
     *
     * QA-A2-01: «¿hay cambios?» se calculaba comparando el búfer con la fila **actual** de Room. Si
     * mientras la nota está abierta entra un pull con una versión nueva del servidor, esa
     * comparación convierte el texto viejo del búfer en un «cambio» y, al salir, la app **sube el
     * texto viejo encima del nuevo** — sin conflicto y sin avisar, porque el `If-Match` viaja con
     * el etag recién llegado. Comparando contra lo que se abrió, no tocar nada no escribe nada.
     */
    private var borradorAlAbrir: Triple<String, String, String>? = null

    /** Serializa la resolución de la sesión: [init] y un pull-to-refresh temprano pueden pedirla a
     *  la vez, y sin esto cada uno registraría su propio juego de observadores de Room. */
    private val accountMutex = Mutex()

    init {
        observeListStyle()
        loadCurrentAccount()
    }

    /** Reflect the persisted phone list style (Compact/Sidebar) into the UI state. */
    private fun observeListStyle() {
        viewModelScope.launch {
            settingsRepository.getNotesListStyle().collect { style ->
                _uiState.update { it.copy(listStyle = style) }
            }
        }
    }

    /**
     * El estilo guardado, **sin esperar a ningún flujo**.
     *
     * Lo necesita el `init` del wrapper de Swift: hasta ahora construía a mano un `NotesUiState` de
     * maniquí con `COMPACT`, y sólo adoptaba el estado de Kotlin cuando disparaba el observador, un
     * fotograma después. Como `listStyle` **elige la pantalla**, quien tuviera guardado *Sidebar*
     * veía primero la Compact —6 botones en la barra— y acto seguido el cambio a Sidebar —3—: la
     * barra de navegación animaba el cambio de ancho y se veía estirarse y encogerse al entrar.
     *
     * Se expone como método y no leyendo `uiState.value` desde Swift a propósito: sin SKIE, un
     * `StateFlow` de Kotlin llega a Swift como un protocolo cuyo `value` no tipa, y ese intento
     * **rompió la compilación de Xcode** (2026-07-30). Un método que devuelve un enum exportado
     * cruza sin sorpresas.
     */
    fun currentListStyle(): NotesListStyle = _uiState.value.listStyle

    /** Persist the phone list style; the observer above updates the UI state. */
    fun setNotesListStyle(style: NotesListStyle) {
        viewModelScope.launch { settingsRepository.setNotesListStyle(style) }
    }

    private fun loadCurrentAccount() {
        // Set loading immediately so the UI shows a spinner instead of the empty
        // state while Room emits its first (possibly empty) snapshot and the
        // network sync hasn't started yet.
        _uiState.update { it.copy(isLoading = true) }
        viewModelScope.launch {
            if (ensureAccount() == null) {
                _uiState.update { it.copy(isLoading = false, error = "No active session found") }
            } else {
                syncFromNetwork()
            }
        }
    }

    /**
     * La cuenta activa, resolviéndola si aún no la teníamos, y arrancando los observadores de Room
     * la primera vez.
     *
     * Antes esto vivía sólo en el `init`, así que cualquier entrada que llegara antes de que la
     * sesión estuviera resuelta —el pull-to-refresh nada más abrir— se encontraba `currentAccount`
     * a null y **volvía sin hacer nada ni decir nada**: el gesto de tirar de la lista no arrancaba
     * ni el spinner.
     */
    private suspend fun ensureAccount(): NextcloudAccount? = accountMutex.withLock {
        currentAccount?.let { return@withLock it }
        val account = sessionUseCase.getCurrentSession() ?: return@withLock null
        currentAccount = account
        // 1. Start observing Room (SOT) - reactive updates
        observeNotesFromRoom(account)
        // 2. Observe offline-first sync state (pending + conflicts)
        observeSyncCounts(account)
        account
    }

    private fun observeNotesFromRoom(account: NextcloudAccount) {
        observeJob?.cancel()
        observeJob = viewModelScope.launch {
            getNotesUseCase.observeNotes(account).collect { cachedNotes ->
                logger.d { "Room emitted ${cachedNotes.size} notes" }
                val categories = cachedNotes.map { it.category }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .sorted()
                _uiState.update {
                    it.copy(
                        allNotes = cachedNotes,
                        categories = categories
                    )
                }
                cerrarEditorSiLaNotaYaNoExiste(cachedNotes)
                applyFilters()
            }
        }
    }

    /**
     * Autopass 2026-10-07 (AND-2, medido en el emulador): la nota abierta se borra en otro sitio
     * —la web, otro dispositivo— y la sincronización la quita de Room. El editor se quedaba abierto
     * sobre una nota que ya no existía (al volver de una muerte del proceso, por ejemplo).
     *
     * Sólo se cierra si no hay nada escrito sin guardar: con cambios, cerrar tiraría el texto; ahí
     * guardar la vuelve a crear, que es lo menos malo. Tampoco con `isLoading` (es el borrado
     * propio, que ya cierra el editor él), ni para ids temporales (se reconcilian, no desaparecen).
     */
    private fun cerrarEditorSiLaNotaYaNoExiste(notas: List<Note>) {
        val state = _uiState.value
        val id = state.editingNoteId ?: return
        if (!state.isEditing || id <= 0 || state.isLoading) return
        if (notas.any { it.id == id } || state.hasUnsavedChanges()) return
        autosaveJob?.cancel()
        borradorAlAbrir = null
        _uiState.update {
            it.copy(
                isEditing = false,
                editingNoteId = null,
                selectedNote = if (it.selectedNote?.id == id) null else it.selectedNote,
                editTitle = "",
                editContent = "",
                editCategory = "",
                snackbarMessage = NOTE_DELETED_ON_SERVER
            )
        }
    }

    private fun observeSyncCounts(account: NextcloudAccount) {
        // Cancelar antes de re-registrar, igual que observeNotesFromRoom: si algún día se vuelve a
        // llamar con otra cuenta, dos colectores vivos sobre el mismo estado se pisan.
        pendingCountJob?.cancel()
        pendingCountJob = viewModelScope.launch {
            syncNotesUseCase.observePendingSyncCount(account).collect { count ->
                _uiState.update { it.copy(pendingSyncCount = count) }
            }
        }
        pendingIdsJob?.cancel()
        pendingIdsJob = viewModelScope.launch {
            syncNotesUseCase.observePendingNoteIds(account).collect { ids ->
                _uiState.update { it.copy(pendingNoteIds = ids) }
            }
        }
        conflictsJob?.cancel()
        conflictsJob = viewModelScope.launch {
            resolveNoteConflictUseCase.observeConflicts(account).collect { conflicts ->
                _uiState.update { it.copy(conflicts = conflicts, conflictCount = conflicts.size) }
            }
        }
    }

    /**
     * Resolve a deferred 412 conflict on a note (offline-first F2). The conflict-resolution UI is
     * still pending, but the capability is wired so a tray can call this with the user's choice.
     */
    fun resolveConflict(noteId: Int, resolution: NoteConflictResolution) {
        val account = currentAccount ?: return
        viewModelScope.launch {
            // La app se estaba bloqueando a sí misma (2026-08-21). `saveNote` y el autoguardado
            // corren bajo `editorMutex`; esto **no lo tomaba**, así que resolver un conflicto podía
            // solaparse con un autoguardado de la MISMA nota: una escritura coge el cerrojo del
            // fichero en el servidor y la otra se lleva un **423 Locked**. El usuario lo vio como
            // una nota imposible de resolver durante horas, mientras la web la editaba sin
            // problema — o sea que el bloqueo no era del servidor, era nuestro.
            //
            // Y se cancela el autoguardado pendiente: si no, dos segundos después vuelve a escribir
            // la nota que se acaba de resolver y puede resucitar el conflicto.
            autosaveJob?.cancel()
            _uiState.update { it.copy(resolvingConflictId = noteId, resolveConflictError = null) }
            editorMutex.withLock {
                resolveNoteConflictUseCase(account, noteId, resolution)
                .onFailure { error ->
                    logger.e(error) { "Failed to resolve conflict for note $noteId" }
                    val mensaje = mensajeDeError(
                        error,
                        "Couldn't resolve the conflict",
                        esResolucionDeConflicto = true
                    )
                    // En los dos sitios: el snackbar para cuando la bandeja ya está cerrada, y el
                    // campo propio para pintarlo DENTRO de la hoja, que es donde está mirando el
                    // usuario cuando pulsa uno de los tres botones.
                    _uiState.update {
                        it.copy(snackbarMessage = mensaje, resolveConflictError = mensaje)
                    }
                }
            }
            // Pase lo que pase, la fila deja de girar. Si fue bien, el conflicto desaparece solo de
            // la lista; si fue mal, la fila sigue ahí pero con sus botones otra vez pulsables y el
            // snackbar contando lo que pasó.
            _uiState.update { it.copy(resolvingConflictId = null) }
            // Room observer + conflict flow reflect the resolved state automatically.
        }
    }

    fun loadNotes() {
        syncFromNetwork(isRefresh = false)
    }

    /** Pull-to-refresh entry point: drives [NotesUiState.isRefreshing] instead of
     *  [NotesUiState.isLoading], so the pull spinner (not the full-screen loader) shows. */
    fun refresh() {
        syncFromNetwork(isRefresh = true)
    }

    private fun syncFromNetwork(isRefresh: Boolean = false) {
        loadNotesJob?.cancel()
        loadNotesJob = viewModelScope.launch {
            _uiState.update {
                if (isRefresh) it.copy(isRefreshing = true, error = null)
                else it.copy(isLoading = true, error = null)
            }

            val account = ensureAccount() ?: run {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        error = if (it.allNotes.isEmpty()) "No active session found" else it.error,
                        snackbarMessage = if (it.allNotes.isEmpty()) it.snackbarMessage
                            else "No active session found"
                    )
                }
                return@launch
            }

            // Offline-first: drain any queued create/update/delete first so the server has our
            // local changes before we read back the merged state.
            syncNotesUseCase.push(account)

            getNotesUseCase(account = account).onSuccess {
                // Room observer will pick up the cached data automatically
                _uiState.update { it.copy(isLoading = false, isRefreshing = false) }
            }.onFailure { error ->
                val hasCachedData = _uiState.value.allNotes.isNotEmpty()
                if (hasCachedData) {
                    logger.d { "Network failed, showing cached notes" }
                } else {
                    logger.e(error) { "Failed to load notes" }
                }
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        error = if (hasCachedData) null
                            else (error.message ?: "Failed to load notes"),
                        // QA 2026-08-11: quedarse con la caché está bien; callárselo no. Sin esto,
                        // tirar de la lista sin red no decía absolutamente nada. Mismo criterio que
                        // Bookmarks y Deck (snackbar) y que News (banda): avisar sin tapar lo
                        // cacheado, que es lo que el usuario sigue queriendo leer.
                        snackbarMessage = if (hasCachedData) {
                            "Couldn't sync — showing saved notes"
                        } else {
                            it.snackbarMessage
                        }
                    )
                }
            }
        }
    }

    private fun applyFilters() {
        val state = _uiState.value
        var filtered = state.allNotes

        // selectedCategory: null = all notes, "" = uncategorized (notes with no
        // category), any other value = that exact category.
        when (state.selectedCategory) {
            null -> { /* all notes */ }
            "" -> filtered = filtered.filter { it.category.isBlank() }
            else -> filtered = filtered.filter { it.category == state.selectedCategory }
        }
        if (state.showFavoritesOnly) {
            filtered = filtered.filter { it.favorite }
        }
        if (state.searchQuery.isNotBlank()) {
            val query = state.searchQuery.lowercase()
            filtered = filtered.filter { note ->
                note.title.lowercase().contains(query) ||
                    note.content.lowercase().contains(query) ||
                    note.category.lowercase().contains(query)
            }
        }

        val sorted = when (state.sortBy) {
            NoteSortBy.LAST_MODIFIED -> filtered.sortedByDescending { it.modified }
            NoteSortBy.TITLE_ASC -> filtered.sortedBy { it.title.lowercase() }
            NoteSortBy.TITLE_DESC -> filtered.sortedByDescending { it.title.lowercase() }
        }
        _uiState.update { it.copy(notes = sorted) }
    }

    fun updateSortBy(sortBy: NoteSortBy) {
        _uiState.update { it.copy(sortBy = sortBy) }
        applyFilters()
    }

    fun updateViewMode(viewMode: NoteViewMode) {
        _uiState.update { it.copy(viewMode = viewMode) }
    }

    fun selectNote(note: Note?) {
        // IOS-2: con el editor ABIERTO, esto solo movía `selectedNote`. En el iPad las tres
        // columnas están vivas a la vez, así que tocar otra fila dejaba la lista marcando B, el
        // NavigationStack recreado para B y el editor mostrando el texto de A: el usuario creía
        // estar editando B. (Que además se GUARDARA sobre B ya lo cerró COMMON-6, que ramifica por
        // `editingNoteId`; esto es lo que quedaba, que la pantalla dijera la verdad.)
        //
        // Editando, cambiar de nota se comporta como en Android: autoguarda y lleva el editor a la
        // nota nueva. Sin editor abierto, es la selección de lectura de siempre.
        val editing = _uiState.value.isEditing
        when {
            !editing -> _uiState.update { it.copy(selectedNote = note) }
            note != null -> startEditing(note)
            else -> viewModelScope.launch {
                editorMutex.withLock {
                    commitDraftIfDirty()
                    _uiState.update {
                        it.copy(
                            isEditing = false,
                            selectedNote = null,
                            editingNoteId = null,
                            editTitle = "",
                            editContent = "",
                            editCategory = ""
                        )
                    }
                }
            }
        }
    }

    fun selectCategory(category: String?) {
        _uiState.update {
            it.copy(
                selectedCategory = category,
                showFavoritesOnly = false,
                selectedNote = null
            )
        }
        applyFilters()
    }

    fun toggleFavoritesFilter() {
        _uiState.update {
            it.copy(
                showFavoritesOnly = !it.showFavoritesOnly,
                selectedCategory = null,
                selectedNote = null
            )
        }
        applyFilters()
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        applyFilters()
    }

    /**
     * ¿El buffer del editor tiene cambios sin guardar?
     *
     * Para una nota existente, comparado con lo que hay en [allNotes]. Para una nota nueva, solo si
     * el usuario ha escrito algo: si no, no hay nada que guardar y además el servidor rechaza las
     * notas con título y contenido vacíos.
     */
    private fun NotesUiState.hasUnsavedChanges(): Boolean {
        if (!isEditing) return false
        val origen = borradorAlAbrir
        return if (origen == null) {
            // Nota nueva: sólo hay algo que guardar si el usuario escribió.
            editTitle.isNotBlank() || editContent.isNotBlank()
        } else {
            val (tituloOrigen, contenidoOrigen, categoriaOrigen) = origen
            editTitle != tituloOrigen ||
                editContent != contenidoOrigen ||
                editCategory != categoriaOrigen
        }
    }

    /**
     * AND-3: cambiar de nota AUTOGUARDA el borrador en vez de tirarlo.
     *
     * `startEditing` pisaba editTitle/editContent sin mirar si había una edición en curso, así que
     * tocar otra nota en la lista descartaba lo escrito sin avisar. Se decidió autoguardar (y no
     * preguntar) porque el repositorio ya es offline-first —guardar es barato y funciona sin red—,
     * es lo que hacen Nextcloud Notes y Apple Notes, y en el 3-pane de tablet la lista está siempre
     * visible: un diálogo por cada cambio de nota sería insufrible.
     *
     * El [editorMutex] serializa esto con el resto de operaciones del editor para que un cambio
     * rápido de nota no adelante al guardado que acaba de disparar.
     */
    private suspend fun commitDraftIfDirty() {
        val state = _uiState.value
        if (!state.hasUnsavedChanges()) return
        persistDraft(state).onSuccess {
            // Lo guardado pasa a ser el punto de partida: si no se toca nada más, salir no vuelve
            // a escribir.
            borradorAlAbrir = Triple(state.editTitle, state.editContent, state.editCategory)
        }.onFailure { error ->
            logger.w(error) { "No se pudo autoguardar el borrador al cambiar de nota" }
            _uiState.update {
                it.copy(snackbarMessage = "Couldn't save your changes: ${error.message}")
            }
        }
    }

    fun startEditing(note: Note) {
        autosaveJob?.cancel()
        viewModelScope.launch {
            editorMutex.withLock {
                val state = _uiState.value
                // Re-entrar en la MISMA nota no debe pisar lo que ya se estaba escribiendo.
                if (state.isEditing && state.editingNoteId == note.id) {
                    _uiState.update { it.copy(selectedNote = note) }
                    return@withLock
                }
                commitDraftIfDirty()
                borradorAlAbrir = Triple(note.title, note.content, note.category)
                _uiState.update {
                    it.copy(
                        isEditing = true,
                        selectedNote = note,
                        // COMMON-6: la identidad de lo que se edita se fija AQUÍ y no vuelve a
                        // deducirse de selectedNote, que cambia con la selección de la lista.
                        editingNoteId = note.id,
                        editTitle = note.title,
                        editContent = note.content,
                        editCategory = note.category
                    )
                }
            }
        }
    }

    fun startNewNote() {
        autosaveJob?.cancel()
        viewModelScope.launch {
            editorMutex.withLock {
                commitDraftIfDirty()
                borradorAlAbrir = null
                _uiState.update {
                    it.copy(
                        isEditing = true,
                        selectedNote = null,
                        editingNoteId = null,
                        editTitle = "",
                        editContent = "",
                        editCategory = it.selectedCategory ?: ""
                    )
                }
            }
        }
    }

    fun updateEditTitle(title: String) {
        _uiState.update { it.copy(editTitle = title) }
        scheduleAutosave()
    }

    fun updateEditContent(content: String) {
        _uiState.update { it.copy(editContent = content) }
        scheduleAutosave()
    }

    fun updateEditCategory(category: String) {
        _uiState.update { it.copy(editCategory = category) }
        scheduleAutosave()
    }

    /**
     * COMMON-5: autoguardar tras [AUTOSAVE_DEBOUNCE_MS] sin escribir.
     *
     * Hasta ahora el borrador solo existía en memoria: si el sistema mataba el proceso —y en
     * Android lo hace en cuanto la app pasa a segundo plano con poca RAM— se perdía todo lo escrito
     * desde la última pulsación de «guardar». El autoguardado al cambiar de nota (AND-3) no cubría
     * ese caso porque nadie cambiaba de nota.
     *
     * Escribir es barato y funciona sin red: el repositorio es offline-first, así que esto es un
     * `upsert` local + un push que ya se encola solo.
     */
    private fun scheduleAutosave() {
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            delay(AUTOSAVE_DEBOUNCE_MS)
            editorMutex.withLock { autosaveNow() }
        }
    }

    /**
     * Un ciclo de autoguardado. Corre bajo [editorMutex].
     *
     * Lo delicado es la nota NUEVA: el primer autoguardado la CREA, y si no adoptamos el id que
     * devuelve el servidor el siguiente ciclo volvería a crearla, y el siguiente otra vez — una nota
     * duplicada por cada pausa al escribir. Por eso el resultado se fija en `editingNoteId`, y solo
     * si el usuario sigue en esa misma nota nueva (si mientras tanto cambió de nota o cerró el
     * editor, el estado ya no es nuestro y no se toca).
     */
    private suspend fun autosaveNow() {
        val state = _uiState.value
        if (!state.hasUnsavedChanges()) return
        persistDraft(state).fold(
            onSuccess = { savedNote ->
                // QA-A2-08: lo guardado pasa a ser el punto de partida, igual que en
                // `commitDraftIfDirty`. Sin esto el origen se quedaba en la foto de cuando se ABRIÓ
                // la nota, así que volver a un valor anterior —quitar la categoría y devolverla,
                // borrar una frase y reescribirla— parecía «sin cambios» y NO se guardaba: el
                // editor enseñaba una cosa y el servidor tenía otra (medido en el emulador el
                // 2026-09-12 con la categoría).
                borradorAlAbrir = Triple(state.editTitle, state.editContent, state.editCategory)
                if (state.editingNoteId == null) {
                    _uiState.update {
                        if (it.isEditing && it.editingNoteId == null) {
                            it.copy(editingNoteId = savedNote.id, selectedNote = savedNote)
                        } else {
                            it
                        }
                    }
                }
            },
            onFailure = { error ->
                // En silencio: el autoguardado no debe interrumpir a quien está escribiendo. Lo que
                // no se pudo escribir sigue en el buffer y se reintenta al siguiente cambio, al
                // cambiar de nota o al pulsar guardar, que ahí sí avisa.
                logger.w(error) { "Autoguardado fallido; el borrador sigue en el editor" }
            }
        )
    }

    /**
     * IOS-33: salir del editor **guardando**, no descartando.
     *
     * En el iPhone el editor es una pantalla apilada, y la forma natural de volver es el gesto de
     * arrastrar desde el borde. Ese gesto descartaba el borrador, así que todo lo escrito se
     * tiraba a la basura sin preguntar y sin que nada avisara: el usuario volvía a la lista y su
     * nota estaba como antes. Nadie interpreta «volver atrás» como «descarta lo que he escrito» —
     * ni Apple Notes ni Nextcloud Notes lo hacen.
     *
     * **Es la ÚNICA salida del editor** (2026-09-02). Había además un `cancelEditing()` que
     * vaciaba el búfer sin guardar, colgado del botón «Cancel» de iOS y de la flecha de atrás de
     * Android; se borró porque con el autoguardado de 2 s no cancelaba nada —lo escrito ya estaba
     * en Room y en el servidor— y en cambio sí destruía una nota nueva escrita en menos de dos
     * segundos. Ni Apple Notes ni la web de Nextcloud tienen «Cancelar»: tienen deshacer.
     */
    fun closeEditorSaving() {
        autosaveJob?.cancel()
        viewModelScope.launch {
            editorMutex.withLock {
                commitDraftIfDirty()
                borradorAlAbrir = null
                _uiState.update {
                    it.copy(
                        isEditing = false,
                        editingNoteId = null,
                        editTitle = "",
                        editContent = "",
                        editCategory = ""
                    )
                }
            }
            // Fuera del mutex a posta: es una llamada de red y no debe bloquear al editor.
            empujarPendientes()
        }
    }

    /**
     * Sube al servidor lo que haya en la cola, **sin recargar la lista**.
     *
     * El único `push` que había vivía dentro de `loadNotes`, así que todo lo escrito —crear, editar,
     * borrar— se quedaba en Room hasta que algo volviera a cargar la lista. Medido el 2026-09-02:
     * borrar una nota desde el editor la dejaba `PENDING_DELETE` indefinidamente estando **online**,
     * y sólo se iba al hacer pull-to-refresh. No se perdía nada, pero si cierras la app después de
     * escribir, tu nota no está en el servidor —ni en tus otros dispositivos— hasta la próxima vez
     * que abras Notes.
     *
     * Se llama al **salir del editor** y al **borrar**, no en cada ciclo de autoguardado: subir cada
     * 2 s mientras se escribe es justo lo que provoca los `423 Locked` del servidor (2026-08-21).
     */
    private fun empujarPendientes() {
        val account = currentAccount ?: return
        viewModelScope.launch {
            syncNotesUseCase.push(account)
                .onFailure { logger.d(it) { "No se pudo empujar ahora; queda en la cola" } }
        }
    }


    /**
     * Escribe el buffer del editor en el repositorio. Es la ÚNICA ruta de escritura del editor: la
     * usan tanto el botón de guardar como el autoguardado al cambiar de nota, para que las dos se
     * comporten igual (COMMON-6: ramifica por `editingNoteId`, nunca por `selectedNote`).
     */
    private suspend fun persistDraft(state: NotesUiState): Result<Note> {
        val account = currentAccount
            ?: return Result.failure(IllegalStateException("No active session"))
        val editingId = state.editingNoteId
        return if (editingId != null) {
            manageNotesUseCase.updateNote(
                account = account,
                noteId = editingId,
                title = state.editTitle,
                content = state.editContent,
                category = state.editCategory
            )
        } else {
            manageNotesUseCase.createNote(
                account = account,
                title = state.editTitle,
                content = state.editContent,
                category = state.editCategory
            )
        }
    }

    fun saveNote() {
        if (currentAccount == null) return
        autosaveJob?.cancel()
        viewModelScope.launch {
            editorMutex.withLock {
                val state = _uiState.value
                // Sin nada que escribir, «guardar» es cerrar el editor. Importa en la nota NUEVA
                // vacía: createNote la rechaza ("Note must have a title or content"), así que
                // pulsar el botón que la propia pantalla ofrecía devolvía un error. iOS ya
                // deshabilitaba el botón en ese caso; Android no.
                if (!state.hasUnsavedChanges()) {
                    _uiState.update {
                        it.copy(
                            isEditing = false,
                            editingNoteId = null,
                            editTitle = "",
                            editContent = "",
                            editCategory = ""
                        )
                    }
                    return@withLock
                }
                _uiState.update { it.copy(isLoading = true, isSavingNote = true) }

                persistDraft(state).onSuccess { savedNote ->
                    borradorAlAbrir = null
                    // F9 (QA 2026-11-13): un 412 deja la edición guardada en el móvil y la nota en
                    // CONFLICT (el repositorio devuelve éxito a propósito para no perder el texto), y
                    // aun así se decía «Note updated». Se mira si ha quedado en conflicto.
                    val enConflicto = currentAccount?.let { cuenta ->
                        resolveNoteConflictUseCase.observeConflicts(cuenta).first()
                            .any { it.note.id == savedNote.id }
                    } ?: false
                    _uiState.update {
                        it.copy(
                            isEditing = false,
                            selectedNote = savedNote,
                            editingNoteId = null,
                            editTitle = "",
                            editContent = "",
                            editCategory = "",
                            isLoading = false,
                            isSavingNote = false,
                            snackbarMessage = when {
                                enConflicto -> NOTA_GUARDADA_EN_CONFLICTO
                                state.editingNoteId != null -> "Note updated"
                                else -> "Note created"
                            }
                        )
                    }
                    // Room observer will pick up the change automatically
                }.onFailure { error ->
                    logger.e(error) { "Failed to save note" }
                    // AND-3: isEditing se queda TRUE a propósito. La pantalla usa esa transición
                    // para decidir si navega atrás, así que en el camino de error el editor sigue
                    // abierto con lo escrito en vez de perderlo.
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isSavingNote = false,
                            snackbarMessage = mensajeDeError(error, "Couldn't save the note")
                        )
                    }
                }
            }
        }
    }

    fun deleteNote(noteId: Int) {
        val account = currentAccount ?: return
        // Mismo motivo que en resolveConflict: borrar mientras el editor tiene un autoguardado
        // pendiente sobre ESA nota son dos escrituras a la vez sobre el mismo fichero — una coge el
        // cerrojo en el servidor y la otra se lleva un 423 Locked — y además el update puede llegar
        // DESPUÉS del borrado. En la tablet la lista está al lado del editor, así que borrar la nota
        // que estás escribiendo es un gesto normal, no un caso raro.
        autosaveJob?.cancel()
        viewModelScope.launch {
            editorMutex.withLock {
                val editorAbierto = _uiState.value.editingNoteId == noteId
                _uiState.update { it.copy(isLoading = true, showDeleteDialog = false) }
                manageNotesUseCase.deleteNote(account, noteId)
                    .onSuccess {
                        // Optimistic soft-delete: observeVisibleNotes already hides PENDING_DELETE
                        // rows, so the Room observer drops it from the list — no manual list
                        // surgery, and no need to cancel the sync (anti-clobber protects non-SYNCED
                        // rows from the pull).
                        _uiState.update {
                            val base = it.copy(
                                selectedNote = if (it.selectedNote?.id == noteId) null
                                    else it.selectedNote,
                                isLoading = false,
                                snackbarMessage = "Note deleted"
                            )
                            // El editor sólo se cierra si lo borrado es lo que estaba abierto: en la
                            // tablet se borra desde la lista mientras se edita OTRA nota, y cerrar
                            // el editor ahí tiraba el borrador ajeno. Y cuando sí se cierra, se
                            // limpia el buffer entero: dejar editingNoteId/editTitle vivos con
                            // isEditing=false era un estado imposible del que dependía, por
                            // accidente, que el autoguardado no resucitara la nota.
                            if (editorAbierto) {
                                base.copy(
                                    isEditing = false,
                                    editingNoteId = null,
                                    editTitle = "",
                                    editContent = "",
                                    editCategory = ""
                                )
                            } else {
                                base
                            }
                        }
                    }
                    .onFailure { error ->
                        logger.e(error) { "Failed to delete note" }
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                snackbarMessage = mensajeDeError(error, "Couldn't delete the note")
                            )
                        }
                    }
            }
            // El borrado es optimista: la fila queda PENDING_DELETE y sin esto se quedaba así hasta
            // el siguiente pull-to-refresh, con la nota todavía viva en el servidor.
            empujarPendientes()
        }
    }

    /**
     * Un mensaje que se pueda leer, no el de la excepción.
     *
     * `HttpException` lleva el texto crudo del cliente —«Failed to update note 3413: 423 Locked»—
     * y eso es lo que le apareció al usuario el 2026-08-21. Un 423 es un bloqueo transitorio del
     * fichero en el servidor y ya se reintenta solo abajo; si aun así llega aquí, hay que decirlo
     * en cristiano y dejar claro que su cambio no se ha perdido.
     */
    private fun mensajeDeError(
        error: Throwable,
        porDefecto: String,
        esResolucionDeConflicto: Boolean = false
    ): String {
        // Sólo se traducen los códigos que el usuario no puede entender por sí solos. Para todo
        // lo demás se conserva el mensaje de origen: decir «no se pudo borrar» y tragarse el
        // motivo que daba el servidor es peor que el problema que se está arreglando.
        return when ((error as? HttpException)?.statusCode) {
            // Ojo con el matiz: en un guardado normal la nota queda PENDING_UPDATE y el
            // SyncManager la reintenta solo, así que «se sincronizará» es cierto. Al **resolver un
            // conflicto** no: la nota se queda en CONFLICT y nadie lo reintenta, o sea que hay que
            // pedirle al usuario que vuelva a intentarlo. Prometer que se sincroniza sería mentir.
            423 -> if (esResolucionDeConflicto) {
                "The note is locked on the server right now. Nothing was lost — try again in a moment."
            } else {
                "The note is locked on the server right now. Your change is saved here and will sync."
            }
            412 -> "The note changed on the server. Check the sync conflicts."
            // 403: no es un problema pasajero ni un choque de versiones — no tienes permiso para
            // escribir ese fichero (una nota que te han compartido en sólo lectura, por ejemplo).
            // Reintentar no va a servir nunca, así que hay que decirlo tal cual en vez de soltar el
            // «403 Forbidden» del servidor. Medido el 2026-09-03 con una nota compartida sólo
            // lectura: las tres opciones de la bandeja fallaban y el usuario no veía por qué.
            403 -> "You don't have permission to edit this note — it's shared with you as read-only."
            else -> error.message ?: porDefecto
        }
    }

    /**
     * Marcar/desmarcar favorito. Corre bajo [editorMutex] **sin cancelar el autoguardado**.
     *
     * `updateNote` en el repositorio lee la fila local, la copia con el campo nuevo y la escribe
     * entera: dos updates concurrentes sobre la misma nota leen la MISMA fila de partida y el
     * segundo devuelve el contenido al estado en que estaba — la estrella se comía lo recién
     * escrito. Tomar el cerrojo los pone en fila. Y no se cancela el autoguardado a posta: encolado
     * detrás del cerrojo se ejecuta igual, así que la estrella no cuesta el borrador.
     */
    fun toggleFavorite(note: Note) {
        val account = currentAccount ?: return
        viewModelScope.launch {
            editorMutex.withLock {
                manageNotesUseCase.toggleFavorite(account, note)
                    .onSuccess { updatedNote ->
                        if (_uiState.value.selectedNote?.id == note.id) {
                            _uiState.update { it.copy(selectedNote = updatedNote) }
                        }
                        // Room observer will pick up the change automatically
                    }
                    .onFailure { error ->
                        logger.e(error) { "Failed to toggle favorite" }
                        _uiState.update {
                            it.copy(
                                snackbarMessage = mensajeDeError(error, "Couldn't update the note")
                            )
                        }
                    }
            }
        }
    }

    fun showDeleteDialog(show: Boolean) {
        _uiState.update { it.copy(showDeleteDialog = show) }
    }

    fun showCategoryDialog(show: Boolean) {
        _uiState.update { it.copy(showCategoryDialog = show) }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    companion object {
        /** El aviso de [cerrarEditorSiLaNotaYaNoExiste]; la pantalla lo usa para volver a la lista. */
        const val NOTE_DELETED_ON_SERVER = "This note was deleted on the server"
        /** F9: guardado en el móvil, pero el servidor tenía otra versión. */
        const val NOTA_GUARDADA_EN_CONFLICTO = "Saved on this device — it also changed on the server. Resolve the conflict"

        /**
         * Pausa al escribir que dispara el autoguardado. 2 s es lo que usan Nextcloud Notes y
         * Google Keep: lo bastante corto para que una muerte del proceso pierda como mucho una
         * frase, lo bastante largo para no escribir en disco en cada tecla.
         */
        private const val AUTOSAVE_DEBOUNCE_MS = 2_000L
    }

}
