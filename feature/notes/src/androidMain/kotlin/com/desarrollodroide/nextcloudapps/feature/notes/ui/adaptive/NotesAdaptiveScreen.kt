package com.desarrollodroide.nextcloudapps.feature.notes.ui.adaptive

import android.os.Parcel
import android.os.Parcelable
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.PaneScaffoldDirective
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.navigation.BackNavigationBehavior
import androidx.compose.material3.adaptive.navigation.NavigableListDetailPaneScaffold
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.core.layout.WindowSizeClass
import com.desarrollodroide.nextcloudapps.model.notes.NotesListStyle
import com.desarrollodroide.nextcloudapps.feature.notes.ui.components.NoteEditor
import com.desarrollodroide.nextcloudapps.feature.notes.ui.dialogs.CategoryDialog
import com.desarrollodroide.nextcloudapps.feature.notes.ui.dialogs.DeleteNoteDialog
import com.desarrollodroide.nextcloudapps.feature.notes.ui.dialogs.NoteConflictSheet
import com.desarrollodroide.nextcloudapps.feature.notes.viewmodel.NotesViewModel
import com.desarrollodroide.nextcloudapps.feature.ui.components.ClearFocusOnEntry
import com.desarrollodroide.nextcloudapps.model.notes.Note
import kotlinx.coroutines.launch

/**
 * Represents the content shown in the detail pane.
 * Must be Parcelable to work with NavigableListDetailPaneScaffold's state saving.
 */
sealed class NotesDetailPaneContent : Parcelable {

    data class NotesList(
        val category: String? = null
    ) : NotesDetailPaneContent() {
        override fun writeToParcel(parcel: Parcel, flags: Int) {
            parcel.writeInt(0) // Type indicator for NotesList
            parcel.writeString(category)
        }

        override fun describeContents(): Int = 0
    }

    data class NoteDetail(
        val noteId: Int
    ) : NotesDetailPaneContent() {
        override fun writeToParcel(parcel: Parcel, flags: Int) {
            parcel.writeInt(1) // Type indicator for NoteDetail
            parcel.writeInt(noteId)
        }

        override fun describeContents(): Int = 0
    }

    companion object {
        @JvmField
        val CREATOR: Parcelable.Creator<NotesDetailPaneContent> =
            object : Parcelable.Creator<NotesDetailPaneContent> {
                override fun createFromParcel(parcel: Parcel): NotesDetailPaneContent {
                    return when (parcel.readInt()) {
                        0 -> {
                            val category = parcel.readString()
                            NotesList(category)
                        }
                        1 -> {
                            val noteId = parcel.readInt()
                            NoteDetail(noteId)
                        }
                        else -> throw IllegalArgumentException(
                            "Unknown NotesDetailPaneContent type"
                        )
                    }
                }

                override fun newArray(size: Int): Array<NotesDetailPaneContent?> =
                    arrayOfNulls(size)
            }
    }
}

/**
 * Adaptive screen for Notes that provides a list-detail layout on tablets.
 * - Left pane: Sidebar with categories
 * - Right pane: Notes list, or note editor when a note is selected
 *
 * On phones/compact screens, Material 3 Adaptive automatically handles
 * full-screen navigation.
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun NotesAdaptiveScreen(
    viewModel: NotesViewModel,
    onBackClick: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val windowAdaptiveInfo = currentWindowAdaptiveInfo()

    // EXPANDED (840dp): only tablet landscape / desktop go multi-pane; tablet
    // portrait (~800dp) stays single-pane (no 3-pane layout, no auto-jump to detail).
    val isExpanded = windowAdaptiveInfo.windowSizeClass.isWidthAtLeastBreakpoint(
        WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND
    )

    // 3-pane layout on tablet expanded: sidebar (categories) + list (notes) + extra (editor).
    // maxHorizontalPartitions = 3 matches iOS NavigationSplitView's three-column setup.
    // On compact / phone it stays at 1 partition and panes navigate forward like usual.
    val baseDirective = calculatePaneScaffoldDirective(windowAdaptiveInfo)
    val directive = if (isExpanded) {
        PaneScaffoldDirective(
            maxHorizontalPartitions = 3,
            horizontalPartitionSpacerSize = baseDirective.horizontalPartitionSpacerSize,
            maxVerticalPartitions = baseDirective.maxVerticalPartitions,
            verticalPartitionSpacerSize = baseDirective.verticalPartitionSpacerSize,
            defaultPanePreferredWidth = baseDirective.defaultPanePreferredWidth,
            excludedBounds = baseDirective.excludedBounds
        )
    } else {
        baseDirective
    }

    val navigator = rememberListDetailPaneScaffoldNavigator<NotesDetailPaneContent>(
        scaffoldDirective = directive
    )
    val scope = rememberCoroutineScope()

    // Keyboard guard: panes pre-compose on phones, so a pane-level clear fires
    // while still hidden and the search field grabs focus when the user
    // navigates into the pane. Re-clear on every pane change instead.
    ClearFocusOnEntry(key = navigator.currentDestination)

    // Auto-open on tablet 3-pane (expanded): show the notes list in the Detail
    // pane AND preselect the first note so the editor (Extra) pane isn't empty
    // on entry. One-shot per entry; won't override a real user selection.
    // Single-pane (phone / tablet portrait) stays list-first — no auto-open.
    var hasAutoOpenedNote by remember { mutableStateOf(false) }

    // AND-3: no navegar hacia atrás hasta que el guardado haya terminado BIEN.
    //
    // `saveNote()` lanza una corrutina y vuelve enseguida, así que antes se hacía `navigateBack()`
    // a ciegas: si el guardado fallaba (nota readonly, título vacío, servidor caído) el usuario ya
    // estaba fuera del editor y el borrador se había perdido. El error solo se escribía en
    // `snackbarMessage`, que hasta AND-4 tampoco se pintaba en Android: se perdía en silencio.
    //
    // El VM solo pone `isEditing = false` en la rama de éxito, así que esa transición es la señal
    // fiable de "guardado". En el camino de error `isEditing` sigue true y el editor se queda
    // abierto con lo escrito, que es justo lo que se quiere.
    var awaitingSaveResult by remember { mutableStateOf(false) }
    LaunchedEffect(uiState.isEditing) {
        if (awaitingSaveResult && !uiState.isEditing) {
            awaitingSaveResult = false
            if (!isExpanded) navigator.navigateBack()
        }
    }
    // AND-2: el scaffold guarda su destino, el ViewModel no.
    //
    // `NotesDetailPaneContent.NoteDetail` es Parcelable y el navigator lo restaura tal cual tras
    // una muerte del proceso (Android mata la app en cuanto pasa a segundo plano con poca RAM).
    // El ViewModel, en cambio, vuelve de cero con `isEditing = false`, así que el usuario aterrizaba
    // en el pane del editor SIN editor: un pane en blanco del que solo se salía con el botón atrás.
    // El `noteId` estaba ahí guardado desde el principio; simplemente nadie lo leía.
    //
    // Se hace una sola vez por composición (`remember`, NO `rememberSaveable`: tras la muerte del
    // proceso tiene que volver a valer `false` o no restauraría nada) y solo si NO se está editando,
    // para no pelearse con la vuelta atrás que dispara un guardado correcto.
    var hasRestoredEditor by remember { mutableStateOf(false) }
    LaunchedEffect(uiState.allNotes) {
        if (hasRestoredEditor) return@LaunchedEffect
        if (uiState.isEditing) {
            hasRestoredEditor = true
            return@LaunchedEffect
        }
        val restored = navigator.currentDestination?.contentKey as? NotesDetailPaneContent.NoteDetail
            ?: return@LaunchedEffect
        // Esperar a que Room haya emitido: con la lista vacía no se puede saber todavía si la nota
        // existe, y darla por perdida aquí cerraría el editor de una nota que sí está.
        if (uiState.allNotes.isEmpty()) return@LaunchedEffect
        hasRestoredEditor = true
        val note = uiState.allNotes.firstOrNull { it.id == restored.noteId }
        if (note != null) {
            viewModel.startEditing(note)
        } else if (!isExpanded) {
            // La nota ya no existe (borrada en otro sitio), o era una nota nueva sin guardar
            // (`noteId = -1`), cuyo borrador murió con el proceso. Volver a la lista.
            navigator.navigateBack()
        }
    }

    LaunchedEffect(isExpanded, uiState.notes) {
        if (!isExpanded) return@LaunchedEffect
        // Note: do NOT gate on uiState.isLoading — notes come from the Room
        // cache instantly, while isLoading stays true during the background
        // network sync (~2s). Waiting on it delays the auto-select noticeably.
        // Establish the notes-list pane once.
        if (navigator.currentDestination?.contentKey == null) {
            navigator.navigateTo(
                ListDetailPaneScaffoldRole.Detail,
                NotesDetailPaneContent.NotesList()
            )
        }
        // Preselect the first note (one-shot) once the list has content.
        if (!hasAutoOpenedNote && uiState.selectedNote == null) {
            uiState.notes.firstOrNull()?.let { firstNote ->
                hasAutoOpenedNote = true
                viewModel.startEditing(firstNote)
                navigator.navigateTo(
                    ListDetailPaneScaffoldRole.Extra,
                    NotesDetailPaneContent.NoteDetail(firstNote.id)
                )
            }
        }
    }

    // AND-752: al cambiar de categoría/filtro en tablet, reposicionar el editor en la primera
    // nota de la lista nueva.
    //
    // `selectCategory()` deja `selectedNote = null` pero NO toca el buffer del editor, así que el
    // panel derecho se quedaba con el texto de una nota que ya no está en la lista — y encima
    // rotulado "New Note", porque el editor deduce eso de `selectedNote == null`. El one-shot
    // `hasAutoOpenedNote` solo cubre la primera entrada, no los cambios posteriores.
    //
    // Se dispara por contador, no por observar el estado: `selectCategory` + `applyFilters` son
    // síncronos, así que cuando el efecto corre `viewModel.uiState.value` ya trae la lista nueva.
    // Observar `uiState.notes` en su lugar haría saltar el editor también al teclear en el
    // buscador, que no es un cambio de contexto.
    var filterChanges by remember { mutableStateOf(0) }
    LaunchedEffect(filterChanges) {
        if (filterChanges == 0 || !isExpanded) return@LaunchedEffect
        val first = viewModel.uiState.value.notes.firstOrNull()
        if (first != null) {
            viewModel.startEditing(first)
            navigator.navigateTo(
                ListDetailPaneScaffoldRole.Extra,
                NotesDetailPaneContent.NoteDetail(first.id)
            )
        } else {
            // Categoría vacía: vaciar el editor en vez de dejar el borrador anterior colgando.
            // `selectNote(null)` autoguarda antes de limpiar; `cancelEditing()` lo tiraría.
            viewModel.selectNote(null)
        }
    }

    // Dialog state
    var noteToDelete by remember { mutableStateOf<Note?>(null) }
    var showConflicts by remember { mutableStateOf(false) }

    // Close the conflict tray once every conflict has been resolved.
    LaunchedEffect(uiState.conflictCount) {
        if (uiState.conflictCount == 0) showConflicts = false
    }
    // The category dialog is shared by two triggers: from the editor it only
    // stages the category (persisted later by the editor's Save), from the list
    // it must save immediately — this flag records which flow opened it.
    var saveCategoryOnPick by remember { mutableStateOf(false) }

    // "Notes view style": on phone the user picks Compact (chips list, one screen) vs
    // Sidebar (categories screen → list); persisted in settings (uiState.listStyle,
    // default Compact). Tablet always uses the 3-pane sidebar layout, so the setting only
    // applies when NOT expanded. In Compact the editor lives in the Detail pane (one hop
    // from the list); on tablet it lives in the Extra pane (third column).
    val useCompactStyle = !isExpanded && uiState.listStyle == NotesListStyle.COMPACT

    // Flip the persisted style (phone only). The toggle lives in the Notes top bar, on
    // whichever screen is the entry point for the current style.
    val onToggleListStyle: () -> Unit = {
        viewModel.setNotesListStyle(
            if (uiState.listStyle == NotesListStyle.COMPACT) NotesListStyle.SIDEBAR
            else NotesListStyle.COMPACT
        )
    }
    val editorRole = if (useCompactStyle) {
        ListDetailPaneScaffoldRole.Detail
    } else {
        ListDetailPaneScaffoldRole.Extra
    }

    // Shared "new note" action — used by the top-bar button (Boards-style) and the
    // empty-state CTA. Starts a blank note and opens the editor pane.
    val startNewNote: () -> Unit = {
        viewModel.startNewNote()
        scope.launch {
            navigator.navigateTo(
                editorRole,
                NotesDetailPaneContent.NoteDetail(noteId = -1)
            )
        }
    }

    // The editor content, reused by the Detail pane (Compact) and the Extra pane (tablet).
    val editorPane: @Composable () -> Unit = {
        if (uiState.isEditing) {
            NoteEditor(
                title = uiState.editTitle,
                content = uiState.editContent,
                category = uiState.editCategory,
                isFavorite = uiState.selectedNote?.favorite ?: false,
                isNewNote = uiState.selectedNote == null,
                onTitleChange = viewModel::updateEditTitle,
                onContentChange = viewModel::updateEditContent,
                onCategoryClick = {
                    saveCategoryOnPick = false
                    viewModel.showCategoryDialog(true)
                },
                onSave = {
                    // AND-3: la vuelta atrás la dispara el LaunchedEffect de arriba, y SOLO si el
                    // guardado termina bien. En expanded el editor se queda visible y basta con
                    // que salga del modo edición.
                    awaitingSaveResult = true
                    viewModel.saveNote()
                },
                onCancel = {
                    viewModel.cancelEditing()
                    if (!isExpanded) {
                        scope.launch { navigator.navigateBack() }
                    }
                },
                onToggleFavorite = uiState.selectedNote?.let { note ->
                    { viewModel.toggleFavorite(note) }
                },
                onDelete = uiState.selectedNote?.let { note ->
                    { noteToDelete = note }
                },
                // In the 3-pane tablet layout the editor is always visible,
                // so there is nothing to navigate back from.
                showBackButton = !isExpanded
            )
        } else {
            // Red de seguridad de AND-2: si por lo que sea se llega aquí sin editor —el estado
            // llega un frame tarde, la nota se borró desde otro dispositivo, una restauración que
            // no cuadró— se pinta el estado vacío. Antes esta rama no existía fuera de tablet y el
            // pane se quedaba literalmente en blanco, que es indistinguible de una app rota.
            EmptyNotesDetailPane()
        }
    }

    // The notes list itself, reused by the List pane (Compact entry screen, with chips)
    // and the Detail pane (tablet 3-pane, no chips — the sidebar filters instead).
    val notesListPane: @Composable (showChips: Boolean, backHandler: (() -> Unit)?) -> Unit =
        { showChips, backHandler ->
            NotesContentPaneContent(
                notes = uiState.notes,
                selectedNote = uiState.selectedNote,
                searchQuery = uiState.searchQuery,
                selectedCategory = uiState.selectedCategory,
                showFavoritesOnly = uiState.showFavoritesOnly,
                isLoading = uiState.isLoading,
                isRefreshing = uiState.isRefreshing,
                error = uiState.error,
                categories = uiState.categories,
                sortBy = uiState.sortBy,
                viewMode = uiState.viewMode,
                isExpanded = isExpanded,
                onSearchQueryChange = viewModel::updateSearchQuery,
                onSortByChange = viewModel::updateSortBy,
                onViewModeChange = viewModel::updateViewMode,
                onNoteClick = { note ->
                    viewModel.startEditing(note)
                    scope.launch {
                        navigator.navigateTo(
                            editorRole,
                            NotesDetailPaneContent.NoteDetail(note.id)
                        )
                    }
                },
                onFavoriteClick = { viewModel.toggleFavorite(it) },
                onDeleteClick = { noteToDelete = it },
                onCategoryClick = { note ->
                    // Stage the note for editing so the picked category is
                    // persisted via saveNote (selectNote alone discarded it — A8).
                    viewModel.startEditing(note)
                    saveCategoryOnPick = true
                    viewModel.showCategoryDialog(true)
                },
                onNewNote = startNewNote,
                onRefresh = { viewModel.refresh() },
                onBackClick = backHandler,
                showCategoryChips = showChips,
                onSelectCategory = { viewModel.selectCategory(it) },
                onToggleFavorites = { viewModel.toggleFavoritesFilter() },
                pendingSyncCount = uiState.pendingSyncCount,
                conflictCount = uiState.conflictCount,
                onSyncClick = { viewModel.loadNotes() },
                onConflictsClick = { showConflicts = true },
                // In Compact this list is the entry screen → offer the "switch to Sidebar"
                // toggle. Null in the tablet Detail pane (showChips = false) so it hides.
                onToggleListStyle = if (showChips) onToggleListStyle else null,
                snackbarMessage = uiState.snackbarMessage,
                onSnackbarShown = { viewModel.clearSnackbar() }
            )
        }

    NavigableListDetailPaneScaffold(
        navigator = navigator,
        defaultBackBehavior = BackNavigationBehavior.PopLatest,
        listPane = {
            AnimatedPane {
                if (useCompactStyle) {
                    // Compact (phone / single-pane): the notes list + chips IS the entry
                    // screen. Back exits Notes to Home; there is no separate categories pane.
                    notesListPane(true, onBackClick)
                } else {
                    NotesSidebarPaneContent(
                        categories = uiState.categories,
                        selectedCategory = uiState.selectedCategory,
                        showFavoritesOnly = uiState.showFavoritesOnly,
                        notes = uiState.allNotes,
                        isExpanded = isExpanded,
                        onAllNotesClick = {
                            viewModel.selectCategory(null)
                            filterChanges++ // AND-752
                            scope.launch {
                                navigator.navigateTo(
                                    ListDetailPaneScaffoldRole.Detail,
                                    NotesDetailPaneContent.NotesList()
                                )
                            }
                        },
                        onFavoritesClick = {
                            viewModel.toggleFavoritesFilter()
                            filterChanges++ // AND-752
                            scope.launch {
                                navigator.navigateTo(
                                    ListDetailPaneScaffoldRole.Detail,
                                    NotesDetailPaneContent.NotesList()
                                )
                            }
                        },
                        onCategoryClick = { category ->
                            viewModel.selectCategory(category)
                            filterChanges++ // AND-752
                            scope.launch {
                                navigator.navigateTo(
                                    ListDetailPaneScaffoldRole.Detail,
                                    NotesDetailPaneContent.NotesList(category = category)
                                )
                            }
                        },
                        onNewNote = startNewNote,
                        onBackClick = onBackClick,
                        pendingSyncCount = uiState.pendingSyncCount,
                        conflictCount = uiState.conflictCount,
                        onSyncClick = { viewModel.loadNotes() },
                        onConflictsClick = { showConflicts = true },
                        isRefreshing = uiState.isRefreshing,
                        onRefresh = { viewModel.refresh() },
                        // Phone Sidebar entry → offer "switch to Compact". Hidden on tablet
                        // (the setting is phone-only; tablet is always 3-pane).
                        onToggleListStyle = if (!isExpanded) onToggleListStyle else null
                    )
                }
            }
        },
        detailPane = {
            AnimatedPane {
                if (useCompactStyle) {
                    // Compact: the editor lives here (one hop from the list).
                    editorPane()
                } else {
                    // Tablet: the notes list (filtered by the sidebar; no chips).
                    notesListPane(false, if (isExpanded) null else {
                        {
                            viewModel.selectCategory(null)
                            scope.launch { navigator.navigateBack() }
                        }
                    })
                }
            }
        },
        extraPane = {
            AnimatedPane {
                // Tablet only — Compact keeps the editor in the Detail pane.
                if (!useCompactStyle) {
                    editorPane()
                }
            }
        }
    )

    // Dialogs
    noteToDelete?.let { note ->
        DeleteNoteDialog(
            noteTitle = note.title,
            onConfirm = {
                viewModel.deleteNote(note.id)
                noteToDelete = null
            },
            onDismiss = { noteToDelete = null }
        )
    }

    if (uiState.showCategoryDialog) {
        CategoryDialog(
            currentCategory = uiState.editCategory,
            existingCategories = uiState.categories,
            onCategorySelected = { category ->
                viewModel.updateEditCategory(category)
                if (saveCategoryOnPick) {
                    viewModel.saveNote()
                }
                viewModel.showCategoryDialog(false)
            },
            onDismiss = { viewModel.showCategoryDialog(false) }
        )
    }

    // Conflict resolution tray (offline-first F2)
    if (showConflicts && uiState.conflicts.isNotEmpty()) {
        NoteConflictSheet(
            conflicts = uiState.conflicts,
            onResolve = viewModel::resolveConflict,
            onDismiss = { showConflicts = false }
        )
    }
}
