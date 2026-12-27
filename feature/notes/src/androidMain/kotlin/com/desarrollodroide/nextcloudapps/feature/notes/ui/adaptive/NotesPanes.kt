package com.desarrollodroide.nextcloudapps.feature.notes.ui.adaptive

import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.navigation.BackNavigationBehavior
import androidx.compose.material3.adaptive.navigation.ThreePaneScaffoldNavigator
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.window.core.layout.WindowSizeClass
import com.desarrollodroide.nextcloudapps.model.notes.Note
import com.desarrollodroide.nextcloudapps.model.notes.NotesListStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** How Notes fits in the window. */
internal enum class NotesLayout {
    /** A tablet: the sidebar beside the list, and the editor on top of the list. */
    TWO_PANES,

    /** A phone: the list is the entry screen, with the categories as chips. */
    COMPACT,

    /** A phone: the categories are the entry screen, and the list opens on top. */
    SIDEBAR
}

/** On a phone the user picks the style, and it is saved in the settings. A tablet always has the sidebar. */
internal fun notesLayout(isExpanded: Boolean, listStyle: NotesListStyle): NotesLayout = when {
    isExpanded -> NotesLayout.TWO_PANES
    listStyle == NotesListStyle.COMPACT -> NotesLayout.COMPACT
    else -> NotesLayout.SIDEBAR
}

/** What moves when a filter of the sidebar is tapped. */
internal enum class FilterStep { OPEN_LIST, LEAVE_EDITOR, STAY }

/**
 * With two panes the list is always beside the sidebar: one more destination for it would be a Back that does nothing
 * and, when turning to a single pane, "Select a note" full screen. So the editor leaves, if it is there, and otherwise
 * there is nowhere to go.
 */
internal fun stepOnFilter(layout: NotesLayout, isInEditor: Boolean): FilterStep = when {
    layout != NotesLayout.TWO_PANES -> FilterStep.OPEN_LIST
    isInEditor -> FilterStep.LEAVE_EDITOR
    else -> FilterStep.STAY
}

/**
 * Where one is in Notes and how one moves: the only place that knows which pane each thing goes in.
 *
 * It always goes back with `PopLatest`. The default is `PopUntilScaffoldValueChange`, and with two panes the list and
 * the editor have the same scaffold value: it would find nothing to pop and empty the history, leaving the pane without
 * a destination when the window goes back to a single pane.
 *
 * @param isEditing whether the ViewModel has a note in the editor when the screen starts.
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Stable
internal class NotesPanes(
    val navigator: ThreePaneScaffoldNavigator<NotesDetailPaneContent>,
    private val scope: CoroutineScope,
    layout: NotesLayout,
    isEditing: Boolean
) {
    var layout by mutableStateOf(layout)

    private val openNoteId: Int?
        get() = (navigator.currentDestination?.contentKey as? NotesDetailPaneContent.NoteDetail)?.noteId

    val isInEditor: Boolean get() = openNoteId != null

    private var wasEditing = isEditing

    /**
     * The navigator restores its destination after a process death, but the ViewModel comes back with nothing in the
     * editor: this is the note it has to open again.
     */
    private var noteToRestore: Int? = openNoteId.takeIf { !isEditing }

    /** @param noteId null for a new note. */
    fun openEditor(noteId: Int?) {
        scope.launch {
            navigator.navigateTo(editorRole, NotesDetailPaneContent.NoteDetail(noteId ?: NEW_NOTE_ID))
        }
    }

    /**
     * On a tablet and in Compact the editor goes in `Detail`.
     *
     * In the Sidebar style it has to be `Extra`: with a single pane in view, navigating to `Detail` while already in
     * `Detail` does not stack, it REPLACES, and the editor's back would skip the list and land on the sidebar. With
     * distinct roles (List → Detail → Extra) each step is a real history entry.
     */
    private val editorRole
        get() = when (layout) {
            NotesLayout.SIDEBAR -> ListDetailPaneScaffoldRole.Extra
            NotesLayout.TWO_PANES, NotesLayout.COMPACT -> ListDetailPaneScaffoldRole.Detail
        }

    /** A filter of the sidebar has been tapped. */
    fun showList(category: String? = null) {
        scope.launch {
            when (stepOnFilter(layout, isInEditor)) {
                FilterStep.OPEN_LIST ->
                    navigator.navigateTo(ListDetailPaneScaffoldRole.Detail, NotesDetailPaneContent.NotesList(category))
                FilterStep.LEAVE_EDITOR -> leaveEditor()
                FilterStep.STAY -> Unit
            }
        }
    }

    fun back() {
        scope.launch { pop() }
    }

    /** Leaves the editor at once, without waiting for the ViewModel to be done with it. */
    fun closeEditor() {
        scope.launch { leaveEditor() }
    }

    /**
     * When the ViewModel closes the editor, its pane goes too, or it would stay empty. It closes it when a save has
     * **worked** (with a failure the editor stays with what was typed) and when the note was deleted from another
     * device. Whoever has left the editor already does not move again.
     */
    suspend fun onEditingChange(isEditing: Boolean) {
        val hasJustClosed = wasEditing && !isEditing
        wasEditing = isEditing
        if (hasJustClosed) leaveEditor()
    }

    /** The note that has to be opened again after a process death, once [notes] have arrived. Only the first time. */
    suspend fun noteToReopen(notes: List<Note>): Note? {
        val noteId = noteToRestore ?: return null
        // Wait for Room to have emitted: with an empty list we cannot yet know whether the note exists, and giving it
        // up for lost here would close the editor of a note that does exist.
        if (notes.isEmpty()) return null
        noteToRestore = null
        // The user has not waited, and is somewhere else.
        if (openNoteId != noteId) return null
        val note = notes.firstOrNull { it.id == noteId }
        // The note no longer exists (deleted elsewhere), or it was a new one whose draft died with the process.
        if (note == null) leaveEditor()
        return note
    }

    /**
     * Takes away the destination of the list where the list is in view without one. In Compact the detail pane is the
     * EDITOR, and leaving it set would draw "Select a note" full screen on top of the list.
     */
    suspend fun dropList() {
        if (navigator.currentDestination?.contentKey is NotesDetailPaneContent.NotesList) pop()
    }

    private suspend fun leaveEditor() {
        if (isInEditor) pop()
    }

    private suspend fun pop() {
        navigator.navigateBack(BackNavigationBehavior.PopLatest)
    }

    private companion object {
        const val NEW_NOTE_ID = -1
    }
}

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
internal fun rememberNotesPanes(listStyle: NotesListStyle, isEditing: Boolean): NotesPanes {
    val window = currentWindowAdaptiveInfo()
    // EXPANDED (840dp): only a tablet in landscape or a desktop show two panes; a tablet in portrait (~800dp) stays
    // in one.
    val isExpanded = window.windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND)
    val layout = notesLayout(isExpanded, listStyle)
    // The default directive is what is wanted: one pane in compact and two in expanded (sidebar + list, with the
    // editor pushed on top of the list, like iOS's `NotesSplitView`).
    val navigator = rememberListDetailPaneScaffoldNavigator<NotesDetailPaneContent>(
        scaffoldDirective = calculatePaneScaffoldDirective(window)
    )
    val scope = rememberCoroutineScope()
    return remember(navigator, scope) { NotesPanes(navigator, scope, layout, isEditing) }.also { it.layout = layout }
}
