package com.desarrollodroide.nextcloudapps.feature.notes.ui.adaptive

import android.os.Parcel
import androidx.activity.compose.BackHandler
import android.os.Parcelable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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

    // AND-755: DOS paneles en tablet — barra lateral + lista —, con el editor EMPUJADO encima de
    // la lista, igual que el `NotesSplitView` de iOS.
    //
    // Antes esto forzaba `maxHorizontalPartitions = 3` para imitar un split view de tres columnas
    // que en iOS ya no existe: allí se quitó en IOS-64/IOS-65 porque en el iPad vertical no caben
    // tres columnas en 820 pt y el sistema escondía la barra lateral por su cuenta. El resto de la
    // app (Deck, News, Bookmarks) siempre fue de dos, así que Notes era la única distinta en las
    // dos plataformas. Sin el override, `calculatePaneScaffoldDirective` ya da 2 particiones en
    // expanded y 1 en compacto, que es justo lo que se quiere.
    val directive = calculatePaneScaffoldDirective(windowAdaptiveInfo)

    val navigator = rememberListDetailPaneScaffoldNavigator<NotesDetailPaneContent>(
        scaffoldDirective = directive
    )
    val scope = rememberCoroutineScope()

    // AND-755: ya NO se preselecciona la primera nota al entrar en tablet.
    //
    // Aquello existía porque con tres columnas la tercera (el editor) se quedaba en blanco nada
    // más entrar, y un panel vacío parece una app rota. Con dos columnas no hay tercera: el detalle
    // ES la lista, y el editor sólo aparece cuando eliges una nota — igual que en iOS, donde el
    // `detail` del split view arranca en `NotesListView` sin abrir nada.
    //
    // Esto deja sin sentido a AND-752 ("al cambiar de categoría, posicionarse en la primera nota"):
    // ya no hay editor que reposicionar, cambiar de categoría simplemente cambia la lista.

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
            // AND-755: el editor se empuja también en tablet, así que guardar siempre vuelve atrás
            // (antes en expanded se quedaba fijo en la tercera columna y no había de dónde volver).
            // QA17-06-03: `PopLatest`, por lo mismo que en `closeEditor`.
            navigator.navigateBack(BackNavigationBehavior.PopLatest)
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
        } else {
            // La nota ya no existe (borrada en otro sitio), o era una nota nueva sin guardar
            // (`noteId = -1`), cuyo borrador murió con el proceso. Volver a la lista.
            // AND-755: ahora también en tablet, donde el editor ya no es una columna fija.
            navigator.navigateBack()
        }
    }

    // Autopass 2026-10-07: si el ViewModel cierra el editor porque la nota se borró en el servidor,
    // el scaffold seguía en el destino NoteDetail (panel vacío). Se vuelve a la lista. El borrado
    // propio ya navega en `onConfirm`, así que para entonces el destino ya no es NoteDetail.
    // Sólo en la transición editando → no editando (la restauración de AND-2 ya vuelve ella sola
    // cuando la nota no existe, y no queremos dos «atrás»), y nunca tras un guardado (lo lleva
    // `awaitingSaveResult`).
    var editabaAntes by remember { mutableStateOf(uiState.isEditing) }
    LaunchedEffect(uiState.isEditing, uiState.allNotes) {
        val acabaDeCerrarse = editabaAntes && !uiState.isEditing
        editabaAntes = uiState.isEditing
        if (!acabaDeCerrarse || awaitingSaveResult) return@LaunchedEffect
        // Y sólo cuando lo ha cerrado ESTO: el borrado propio ya navega en `onConfirm`.
        if (uiState.snackbarMessage != NotesViewModel.NOTE_DELETED_ON_SERVER) return@LaunchedEffect
        val abierta = navigator.currentDestination?.contentKey as? NotesDetailPaneContent.NoteDetail
            ?: return@LaunchedEffect
        if (abierta.noteId > 0 && uiState.allNotes.isNotEmpty() &&
            uiState.allNotes.none { it.id == abierta.noteId }
        ) {
            navigator.navigateBack(BackNavigationBehavior.PopLatest)
        }
    }

    // En tablet el panel de detalle arranca SIEMPRE en la lista de notas, nunca en un editor
    // (AND-755). Sin esto el detalle sale vacío hasta que tocas algo en la barra lateral.
    LaunchedEffect(isExpanded) {
        if (!isExpanded) {
            // QA17-06-03: al volver a un panel ese destino sobra —en estilo Compact el panel de
            // detalle es el EDITOR—, y dejarlo puesto pintaba «Select a note» a pantalla completa
            // encima de la lista (medido).
            if (navigator.currentDestination?.contentKey is NotesDetailPaneContent.NotesList) {
                navigator.navigateBack(BackNavigationBehavior.PopLatest)
            }
            return@LaunchedEffect
        }
        if (navigator.currentDestination?.contentKey == null) {
            navigator.navigateTo(
                ListDetailPaneScaffoldRole.Detail,
                NotesDetailPaneContent.NotesList()
            )
        }
    }

    // AND-4, la mitad que faltaba: el SnackbarHost vive AQUÍ, no dentro de un panel.
    //
    // Estaba sólo en `NotesContentPaneContent`, o sea en el panel de la LISTA. En el teléfono el
    // scaffold compone un panel cada vez, así que con el editor abierto ese host no existe: los
    // mensajes de `saveNote` en su rama de error —justo los que motivaron `mensajeDeError`, el
    // «423 Locked» que reportaste el 2026-08-21— no se pintaban. Y como nadie llamaba a
    // `onSnackbarShown`, el mensaje se quedaba en el estado y saltaba MÁS TARDE, al volver a la
    // lista, descolgado de lo que lo provocó.
    //
    // Guardar falla dejando `isEditing = true` a propósito (AND-3), o sea que el usuario se
    // quedaba en el editor mirando una pantalla que no decía absolutamente nada.
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(uiState.snackbarMessage) {
        uiState.snackbarMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.clearSnackbar()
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
    // from the list); en tablet se empuja sobre la lista (AND-755).
    val useCompactStyle = !isExpanded && uiState.listStyle == NotesListStyle.COMPACT

    // Flip the persisted style (phone only). The toggle lives in the Notes top bar, on
    // whichever screen is the entry point for the current style.
    val onToggleListStyle: () -> Unit = {
        viewModel.setNotesListStyle(
            if (uiState.listStyle == NotesListStyle.COMPACT) NotesListStyle.SIDEBAR
            else NotesListStyle.COMPACT
        )
    }
    // AND-755: dónde vive el editor.
    //
    // En tablet (dos paneles a la vista) y en Compact va en `Detail`. En el estilo Sidebar de
    // TELÉFONO tiene que seguir en `Extra`, y esto no es capricho: con un solo panel a la vista,
    // navegar a `Detail` estando YA en `Detail` no apila, SUSTITUYE. El resultado era que el
    // atrás del editor se saltaba la lista de la categoría y aterrizaba en la barra lateral.
    // Con roles distintos (List → Detail → Extra) cada paso es una entrada real del historial.
    val editorInDetail = isExpanded || useCompactStyle
    val editorRole = if (editorInDetail) {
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

    // Salir del editor guardando. Lo comparten la flecha de la barra y el atrás del sistema, que
    // antes hacían cosas distintas: la flecha llamaba a `cancelEditing()` (tiraba el borrador) y el
    // gesto lo capturaba el scaffold sin avisar al ViewModel (lo conservaba). Una sola ruta.
    val closeEditor: () -> Unit = {
        awaitingSaveResult = false
        viewModel.closeEditorSaving()
        // QA17-06-03: `PopLatest`. El `navigateBack()` por defecto es `PopUntilScaffoldValueChange` y
        // en dos paneles la lista y el editor valen lo mismo, así que no encontraba nada que sacar y
        // vaciaba el historial, dejando el panel sin destino al volver a un panel.
        scope.launch { navigator.navigateBack(BackNavigationBehavior.PopLatest) }
    }

    // The editor content. Siempre en el panel de detalle (AND-755).
    val editorPane: @Composable () -> Unit = {
        if (uiState.isEditing) {
            // El atrás del sistema tiene que guardar igual que la flecha; si no, el mismo gesto
            // hace una cosa u otra según dónde lo hagas.
            BackHandler { closeEditor() }
            // COMMON-6, la otra mitad: quién se está editando lo dice `editingNoteId`, no
            // `selectedNote`. `selectedNote` es además "qué fila va resaltada en la lista", y
            // selectCategory/toggleFavoritesFilter lo ponen a null — clics normales en la tablet,
            // donde la barra lateral está a la vista A LA VEZ que el editor. Con eso el editor de
            // una nota existente pasaba a anunciarse como «New Note» y **perdía los botones de
            // estrella y papelera** a media escritura. El guardado ya ramificaba bien; lo que
            // faltaba era que la pantalla contase lo mismo.
            val editedNote = uiState.editingNoteId?.let { id ->
                uiState.allNotes.firstOrNull { it.id == id }
            }
            NoteEditor(
                title = uiState.editTitle,
                content = uiState.editContent,
                category = uiState.editCategory,
                modified = editedNote?.modified ?: 0L,
                isFavorite = editedNote?.favorite ?: false,
                isNewNote = uiState.editingNoteId == null,
                readOnly = editedNote?.readonly == true,
                onTitleChange = viewModel::updateEditTitle,
                onContentChange = viewModel::updateEditContent,
                onCategoryClick = {
                    saveCategoryOnPick = false
                    viewModel.showCategoryDialog(true)
                },
                onSave = {
                    // AND-3: la vuelta atrás la dispara el LaunchedEffect de arriba, y SOLO si el
                    // guardado termina bien.
                    awaitingSaveResult = true
                    viewModel.saveNote()
                },
                // La flecha de atrás GUARDA (`closeEditorSaving`), no descarta. Ver el KDoc de
                // `NoteEditor.onClose`.
                onClose = closeEditor,
                onToggleFavorite = editedNote?.let { note ->
                    { viewModel.toggleFavorite(note) }
                },
                onDelete = editedNote?.let { note ->
                    { noteToDelete = note }
                },
                // AND-755: el editor siempre se empuja, también en tablet, así que siempre hay
                // de dónde volver. Antes en expanded era una columna fija y la flecha sobraba.
                showBackButton = true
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
                conflictNoteIds = remember(uiState.conflicts) {
                    uiState.conflicts.map { it.id }.toSet()
                },
                pendingNoteIds = uiState.pendingNoteIds,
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
                uncategorizedCount = uiState.allNotes.count { it.category.isBlank() },
                onSelectCategory = { viewModel.selectCategory(it) },
                onToggleFavorites = { viewModel.toggleFavoritesFilter() },
                pendingSyncCount = uiState.pendingSyncCount,
                conflictCount = uiState.conflictCount,
                onSyncClick = { viewModel.loadNotes() },
                onConflictsClick = { showConflicts = true },
                // In Compact this list is the entry screen → offer the "switch to Sidebar"
                // toggle. Null in the tablet Detail pane (showChips = false) so it hides.
                onToggleListStyle = if (showChips) onToggleListStyle else null
            )
        }

    Box(modifier = Modifier.fillMaxSize()) {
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
                        // Tocar un filtro con el editor abierto SUSTITUYE el panel de detalle por
                        // la lista (con AND-755 son dos paneles, no tres: el editor no se queda
                        // al lado). Si no se cierra el editor, el ViewModel se queda con
                        // `isEditing = true` y un borrador colgando de una pantalla que ya no está.
                        // Se cierra GUARDANDO, igual que el atrás.
                        onAllNotesClick = {
                            if (uiState.isEditing) viewModel.closeEditorSaving()
                            viewModel.selectCategory(null)
                            scope.launch {
                                navigator.navigateTo(
                                    ListDetailPaneScaffoldRole.Detail,
                                    NotesDetailPaneContent.NotesList()
                                )
                            }
                        },
                        onFavoritesClick = {
                            if (uiState.isEditing) viewModel.closeEditorSaving()
                            viewModel.toggleFavoritesFilter()
                            scope.launch {
                                navigator.navigateTo(
                                    ListDetailPaneScaffoldRole.Detail,
                                    NotesDetailPaneContent.NotesList()
                                )
                            }
                        },
                        onCategoryClick = { category ->
                            if (uiState.isEditing) viewModel.closeEditorSaving()
                            viewModel.selectCategory(category)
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
                        // (the setting is phone-only; tablet siempre va en dos paneles).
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
                    // AND-755: en TABLET este panel es la lista O el editor, según a dónde haya
                    // navegado el scaffold: es lo que hace que el editor se empuje encima de la
                    // lista en vez de ocupar una tercera columna — el gemelo del `NavigationStack`
                    // que iOS mete en el `detail` de su split view. En el teléfono no, que ahí el
                    // editor va en `Extra` (ver `editorRole`).
                    val onDetail = isExpanded &&
                        navigator.currentDestination?.contentKey is NotesDetailPaneContent.NoteDetail
                    if (onDetail) {
                        editorPane()
                    } else {
                        // La lista filtrada por la barra lateral (sin chips). En tablet los dos
                        // paneles conviven, así que no hay atrás; en el teléfono sí.
                        notesListPane(false, if (isExpanded) null else {
                            {
                                viewModel.selectCategory(null)
                                scope.launch { navigator.navigateBack() }
                            }
                        })
                    }
                }
            }
        },
        extraPane = {
            AnimatedPane {
                // Sólo el estilo Sidebar de teléfono: ahí el editor necesita su propio rol para
                // que el atrás vuelva a la lista de la categoría y no a la barra lateral.
                if (!editorInDetail) editorPane()
            }
        }
    )

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

    // Dialogs
    noteToDelete?.let { note ->
        DeleteNoteDialog(
            noteTitle = note.title,
            onConfirm = {
                // Borrar desde DENTRO del editor cierra el editor en el ViewModel, pero el scaffold
                // seguía plantado en el destino NoteDetail: quedaba el panel vacío de la red de
                // seguridad de AND-2, indistinguible de una app rota, y había que darle al atrás a
                // mano. Sólo se vuelve si lo borrado era lo que estaba abierto — desde la lista de
                // la tablet se borra OTRA nota y ahí no hay que mover nada.
                val cerrabaElEditor = uiState.editingNoteId == note.id
                viewModel.deleteNote(note.id)
                noteToDelete = null
                if (cerrabaElEditor) scope.launch { navigator.navigateBack() }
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
            resolvingId = uiState.resolvingConflictId,
            resolveError = uiState.resolveConflictError,
            onDismiss = { showConflicts = false }
        )
    }
}
