package com.desarrollodroide.nextcloudapps.feature.notes.ui.models

import com.desarrollodroide.nextcloudapps.model.notes.NotesListStyle
import com.desarrollodroide.nextcloudapps.model.notes.Note
import com.desarrollodroide.nextcloudapps.model.notes.NoteConflict

data class NotesUiState(
    val notes: List<Note> = emptyList(),
    val allNotes: List<Note> = emptyList(),
    val categories: List<String> = emptyList(),
    val selectedNote: Note? = null,
    val selectedCategory: String? = null,
    val searchQuery: String = "",
    val isLoading: Boolean = false,
    /**
     * Guardando la nota abierta ahora mismo.
     *
     * Aparte de [isLoading] a posta: ése también se enciende al recargar la lista de fondo, así que
     * usarlo en el editor pondría «Saving…» cuando no se está guardando nada. Y guardar puede
     * tardar de verdad — el servidor bloquea el fichero y hemos visto esperas de 20-30 s (2026-08-21).
     */
    val isSavingNote: Boolean = false,
    /** True only during a pull-to-refresh, so the pull spinner is reliably
     *  driven by the VM (separate from [isLoading], which shows the full-screen
     *  loader on the initial/empty load). */
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val showFavoritesOnly: Boolean = false,
    val sortBy: NoteSortBy = NoteSortBy.LAST_MODIFIED,
    val viewMode: NoteViewMode = NoteViewMode.LIST,
    val isEditing: Boolean = false,
    /**
     * Id de la nota que el editor está editando, o null si es una nota nueva.
     *
     * COMMON-6: antes esto se deducía de [selectedNote], que además hace de "qué fila está
     * resaltada en la lista". Cualquier cosa que limpiase la selección —tocar una categoría en la
     * sidebar, el filtro de favoritos— dejaba `isEditing` y el buffer del editor intactos pero
     * `selectedNote` a null, y al guardar se creaba una nota NUEVA mientras la original conservaba
     * el contenido viejo. En el 3-pane de tablet la sidebar está visible A LA VEZ que el editor,
     * así que era un clic normal, no un caso raro.
     *
     * Separar las dos cosas hace que el guardado sea correcto venga de donde venga la limpieza de
     * la selección.
     */
    val editingNoteId: Int? = null,
    val editTitle: String = "",
    val editContent: String = "",
    val editCategory: String = "",
    val showDeleteDialog: Boolean = false,
    val showCategoryDialog: Boolean = false,
    val snackbarMessage: String? = null,
    // Offline-first (F2): notes queued for sync, and notes parked in a deferred 412 conflict.
    val pendingSyncCount: Int = 0,
    /** Cuáles son: la fila de cada una lleva la marca «Pending», como los tableros de Deck. */
    val pendingNoteIds: Set<Int> = emptySet(),
    val conflictCount: Int = 0,
    /** Con las dos versiones de cada nota: sin ellas la bandeja se elige a ciegas. */
    val conflicts: List<NoteConflict> = emptyList(),
    /**
     * Qué nota se está resolviendo ahora mismo en la bandeja de conflictos, o `null`.
     *
     * Lo lleva el ViewModel y no la hoja porque la hoja **no puede saber cuándo termina**: sólo ve
     * la lista de conflictos, y una resolución que falla no la cambia. Con el estado en la hoja, el
     * «Resolving…» se quedaba girando **para siempre** en cuanto la resolución fallaba — medido con
     * una nota compartida en sólo lectura el 2026-09-03, donde ninguna de las tres opciones puede
     * funcionar.
     */
    val resolvingConflictId: Int? = null,
    /**
     * Por qué falló la última resolución, para pintarlo **dentro de la bandeja**.
     *
     * El `snackbarMessage` no sirve aquí: la bandeja es un `ModalBottomSheet` y el snackbar sale
     * debajo, así que el usuario veía fallar los tres botones sin una sola explicación.
     */
    val resolveConflictError: String? = null,
    // Phone list style (Compact chips vs Sidebar categories); ignored on tablet.
    val listStyle: NotesListStyle = NotesListStyle.COMPACT
)

enum class NoteSortBy {
    LAST_MODIFIED,
    TITLE_ASC,
    TITLE_DESC
}

enum class NoteViewMode {
    GRID,
    LIST
}
